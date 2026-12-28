import type {
  DownloadLineDescriptor,
  DownloadPreferenceCache,
  DownloadSelectionMode,
  EditionId,
  LineHistoryStats,
  LineScoreBreakdown,
  ProbeResult,
  ResolvedDownloadTarget,
  DownloadEditionInfo,
} from './downloadTypes'
import { OFFICIAL_LINE_ID } from './downloadSources'

export const DOWNLOAD_PREFS_STORAGE_KEY = 'mikumiku-download-prefs-v1'
export const PROBE_CACHE_TTL_MS = 30 * 60 * 1000 // 30 minutes
const CACHE_SCHEMA_VERSION = 1

const WEIGHT_SPEED = 0.45
const WEIGHT_TTFB = 0.25
const WEIGHT_HISTORY = 0.20
const WEIGHT_STABILITY = 0.10

function clamp(n: number, min: number, max: number): number {
  return Math.max(min, Math.min(max, n))
}

/**
 * Normalizes chunk download speed (bytes/sec) to a 0–100 score.
 * Uses log scaling so 100 KB/s (~25), 500 KB/s (~52), 2 MB/s (~76), 8+ MB/s (~100).
 */
export function normalizeSpeedScore(bytesPerSec: number): number {
  if (!Number.isFinite(bytesPerSec) || bytesPerSec <= 0) return 0
  const kbPerSec = bytesPerSec / 1024
  const minLog = Math.log10(32) // 32 KB/s -> 0
  const maxLog = Math.log10(8192) // 8 MB/s -> 100
  const ratio = (Math.log10(Math.max(1, kbPerSec)) - minLog) / (maxLog - minLog)
  return Math.round(clamp(ratio * 100, 0, 100))
}

/**
 * Normalizes TTFB (ms) to a 0–100 score.
 * <= 150ms -> 100, >= 5000ms -> 0.
 */
export function normalizeTtfbScore(ttfbMs: number): number {
  if (!Number.isFinite(ttfbMs) || ttfbMs <= 0) return 0
  if (ttfbMs <= 150) return 100
  if (ttfbMs >= 5000) return 0
  const ratio = 1 - (ttfbMs - 150) / (5000 - 150)
  return Math.round(clamp(ratio * 100, 0, 100))
}

/**
 * Computes stability score (0–100) from recent measured speeds (lower variance = higher stability).
 */
export function computeStabilityScore(recentSpeeds: number[]): number | null {
  const valid = recentSpeeds.filter((s) => Number.isFinite(s) && s > 0)
  if (valid.length === 0) return null
  if (valid.length === 1) return 80
  const mean = valid.reduce((a, b) => a + b, 0) / valid.length
  if (mean <= 0) return 0
  const variance = valid.reduce((sum, s) => sum + (s - mean) ** 2, 0) / valid.length
  const cv = Math.sqrt(variance) / mean // coefficient of variation
  // cv = 0 -> 100, cv >= 1.0 -> 20
  return Math.round(clamp(100 - cv * 80, 20, 100))
}

/**
 * Scores a probed download line using weighted metrics:
 * - Speed: 45%
 * - TTFB: 25%
 * - History success rate: 20%
 * - Stability: 10%
 * When a new user has no history yet, weights dynamically redistribute across speed & TTFB.
 */
export function scoreDownloadLine(
  probe: ProbeResult,
  history?: LineHistoryStats,
): LineScoreBreakdown | null {
  if ((probe.status !== 'ok' && probe.status !== 'slow') || probe.speedBytesPerSec === null || probe.ttfbMs === null) {
    return null
  }

  const speedScore = normalizeSpeedScore(probe.speedBytesPerSec)
  const ttfbScore = normalizeTtfbScore(probe.ttfbMs)

  const hasHistory = Boolean(history && history.attempts > 0)
  if (!hasHistory || !history) {
    const baseTotal = WEIGHT_SPEED + WEIGHT_TTFB
    const totalScore = Math.round(
      (speedScore * WEIGHT_SPEED + ttfbScore * WEIGHT_TTFB) / baseTotal,
    )
    return {
      lineId: probe.lineId,
      totalScore,
      speedScore,
      ttfbScore,
      historyScore: null,
      stabilityScore: null,
      usedHistory: false,
    }
  }

  const historyScore = Math.round(clamp((history.successes / Math.max(1, history.attempts)) * 100, 0, 100))
  const stabilityScore = computeStabilityScore(history.recentSpeeds)

  if (stabilityScore === null) {
    const baseTotal = WEIGHT_SPEED + WEIGHT_TTFB + WEIGHT_HISTORY
    const totalScore = Math.round(
      (speedScore * WEIGHT_SPEED + ttfbScore * WEIGHT_TTFB + historyScore * WEIGHT_HISTORY) / baseTotal,
    )
    return {
      lineId: probe.lineId,
      totalScore,
      speedScore,
      ttfbScore,
      historyScore,
      stabilityScore: null,
      usedHistory: true,
    }
  }

  const totalScore = Math.round(
    speedScore * WEIGHT_SPEED +
      ttfbScore * WEIGHT_TTFB +
      historyScore * WEIGHT_HISTORY +
      stabilityScore * WEIGHT_STABILITY,
  )

  return {
    lineId: probe.lineId,
    totalScore,
    speedScore,
    ttfbScore,
    historyScore,
    stabilityScore,
    usedHistory: true,
  }
}

export function createIdleProbe(lineId: string): ProbeResult {
  return {
    lineId,
    status: 'idle',
    ttfbMs: null,
    speedBytesPerSec: null,
    bytesRead: 0,
    rangeSupported: false,
    checkedAt: 0,
  }
}

/**
 * Selects the recommended line and active download target:
 * - Honors manual user choice whenever that line is enabled.
 * - In auto mode, picks the highest-scoring `autoRecommendEligible` line with `ok`/`slow` probe.
 * - If all lines are CORS-blocked, unprobed, or unavailable, falls back to official GitHub Releases.
 */
export function resolveDownloadTarget(params: {
  edition: DownloadEditionInfo
  lines: DownloadLineDescriptor[]
  probes: Record<string, ProbeResult>
  history: Record<string, LineHistoryStats>
  mode: DownloadSelectionMode
  manualLineId: string | null
}): {
  target: ResolvedDownloadTarget | null
  scores: Record<string, LineScoreBreakdown>
  recommendedLineId: string
} {
  const { edition, lines, probes, history, mode, manualLineId } = params
  if (lines.length === 0) {
    return { target: null, scores: {}, recommendedLineId: OFFICIAL_LINE_ID }
  }

  const scores: Record<string, LineScoreBreakdown> = {}
  for (const line of lines) {
    const probe = probes[line.id]
    if (!probe) continue
    const score = scoreDownloadLine(probe, history[line.id])
    if (score) scores[line.id] = score
  }

  const officialLine = lines.find((l) => l.id === OFFICIAL_LINE_ID) ?? lines[0]

  // 1. Highest priority: verified & autoRecommendEligible lines with real ok/slow probe results.
  const rankedCandidates = lines
    .filter((line) => line.enabled && line.autoRecommendEligible && Boolean(scores[line.id]))
    .sort((a, b) => {
      const scoreDiff = (scores[b.id]?.totalScore ?? 0) - (scores[a.id]?.totalScore ?? 0)
      if (scoreDiff !== 0) return scoreDiff
      const speedDiff = (probes[b.id]?.speedBytesPerSec ?? 0) - (probes[a.id]?.speedBytesPerSec ?? 0)
      return speedDiff
    })

  // 2. Before probes finish (idle / probing), prefer the first CI-verified acceleration mirror
  //    so Mainland China users clicking immediately (e.g. Hero CTA) do not get sent straight to github.com.
  //    If all mirrors have finished probing and failed or are CORS-blocked, fall back safely to officialLine.
  const pendingVerifiedMirror = lines.find((line) => {
    if (line.kind === 'official' || !line.enabled || !line.verified || !line.autoRecommendEligible) {
      return false
    }
    const st = probes[line.id]?.status ?? 'idle'
    return st === 'idle' || st === 'probing'
  })

  const recommendedLine = rankedCandidates[0] ?? pendingVerifiedMirror ?? officialLine

  let activeLine = recommendedLine
  if (mode === 'manual' && manualLineId) {
    const manualMatch = lines.find((l) => l.id === manualLineId && l.enabled)
    if (manualMatch) {
      activeLine = manualMatch
    }
  }

  const activeProbe = probes[activeLine.id] ?? createIdleProbe(activeLine.id)
  const activeScore = scores[activeLine.id] ?? null

  return {
    target: {
      edition,
      line: activeLine,
      mode,
      recommendedLineId: recommendedLine.id,
      probe: activeProbe,
      score: activeScore,
    },
    scores,
    recommendedLineId: recommendedLine.id,
  }
}

export function updateHistoryFromProbe(
  prev: Record<string, LineHistoryStats>,
  probe: ProbeResult,
): Record<string, LineHistoryStats> {
  // Only record actual probe outcomes (skip idle, probing, cors_blocked).
  if (probe.status !== 'ok' && probe.status !== 'slow' && probe.status !== 'unavailable') {
    return prev
  }
  const existing = prev[probe.lineId] ?? {
    attempts: 0,
    successes: 0,
    failures: 0,
    recentSpeeds: [],
    lastUpdatedAt: 0,
  }
  const isSuccess = probe.status === 'ok' || probe.status === 'slow'
  const recentSpeeds =
    isSuccess && probe.speedBytesPerSec !== null
      ? [...existing.recentSpeeds, probe.speedBytesPerSec].slice(-5)
      : existing.recentSpeeds

  return {
    ...prev,
    [probe.lineId]: {
      attempts: Math.min(50, existing.attempts + 1),
      successes: Math.min(50, existing.successes + (isSuccess ? 1 : 0)),
      failures: Math.min(50, existing.failures + (isSuccess ? 0 : 1)),
      recentSpeeds,
      lastOutcome: isSuccess ? 'success' : 'failure',
      lastUpdatedAt: probe.checkedAt || Date.now(),
    },
  }
}

export function createDefaultCache(releaseTag: string): DownloadPreferenceCache {
  return {
    version: CACHE_SCHEMA_VERSION,
    releaseTag,
    mode: 'auto',
    manualLineId: null,
    edition: 'full',
    probesByEdition: {},
    probesTimestampByEdition: {},
    history: {},
  }
}

export function loadDownloadPrefs(
  releaseTag: string,
  storage?: Pick<Storage, 'getItem'> | null,
): DownloadPreferenceCache {
  const store = storage === undefined ? (typeof window !== 'undefined' ? window.localStorage : null) : storage
  if (!store) return createDefaultCache(releaseTag)

  try {
    const raw = store.getItem(DOWNLOAD_PREFS_STORAGE_KEY)
    if (!raw) return createDefaultCache(releaseTag)
    const parsed = JSON.parse(raw) as Partial<DownloadPreferenceCache>
    if (parsed.version !== CACHE_SCHEMA_VERSION) {
      return createDefaultCache(releaseTag)
    }

    const mode: DownloadSelectionMode = parsed.mode === 'manual' ? 'manual' : 'auto'
    const manualLineId = typeof parsed.manualLineId === 'string' ? parsed.manualLineId : null
    const edition: EditionId = parsed.edition === 'lite' ? 'lite' : 'full'
    const history =
      parsed.history && typeof parsed.history === 'object' ? parsed.history : {}

    // If APP release version changed, drop stale probe cache so new APKs get probed cleanly,
    // while keeping user's preferred selection mode & edition.
    if (parsed.releaseTag !== releaseTag) {
      return {
        version: CACHE_SCHEMA_VERSION,
        releaseTag,
        mode,
        manualLineId,
        edition,
        probesByEdition: {},
        probesTimestampByEdition: {},
        history,
      }
    }

    return {
      version: CACHE_SCHEMA_VERSION,
      releaseTag,
      mode,
      manualLineId,
      edition,
      probesByEdition: parsed.probesByEdition ?? {},
      probesTimestampByEdition: parsed.probesTimestampByEdition ?? {},
      history,
    }
  } catch {
    return createDefaultCache(releaseTag)
  }
}

export function saveDownloadPrefs(
  cache: DownloadPreferenceCache,
  storage?: Pick<Storage, 'setItem'> | null,
): void {
  const store = storage === undefined ? (typeof window !== 'undefined' ? window.localStorage : null) : storage
  if (!store) return
  try {
    store.setItem(DOWNLOAD_PREFS_STORAGE_KEY, JSON.stringify(cache))
  } catch {
    // Ignore quota or private-mode errors
  }
}

export function isProbeCacheFresh(
  cache: DownloadPreferenceCache,
  edition: EditionId,
  nowMs: number = Date.now(),
): boolean {
  const ts = cache.probesTimestampByEdition[edition]
  if (!ts || !Number.isFinite(ts)) return false
  const probes = cache.probesByEdition[edition]
  if (!probes || Object.keys(probes).length === 0) return false
  return nowMs - ts < PROBE_CACHE_TTL_MS
}

export function formatProbeSpeed(bytesPerSec: number | null): string {
  if (bytesPerSec === null || !Number.isFinite(bytesPerSec) || bytesPerSec <= 0) return ''
  const mb = bytesPerSec / (1024 * 1024)
  if (mb >= 1) return `${mb.toFixed(mb >= 10 ? 1 : 2)} MB/s`
  const kb = bytesPerSec / 1024
  return `${Math.round(kb)} KB/s`
}

export function formatProbeLatency(ttfbMs: number | null): string {
  if (ttfbMs === null || !Number.isFinite(ttfbMs) || ttfbMs <= 0) return ''
  if (ttfbMs >= 1000) return `${(ttfbMs / 1000).toFixed(1)}s`
  return `${Math.round(ttfbMs)}ms`
}
