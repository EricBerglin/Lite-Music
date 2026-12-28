import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react'
import { hasValidRelease, release } from '../../config'
import type {
  DownloadEditionInfo,
  DownloadLineDescriptor,
  DownloadPreferenceCache,
  DownloadSelectionMode,
  EditionId,
  LineScoreBreakdown,
  ProbeResult,
  ResolvedDownloadTarget,
} from './downloadTypes'
import { getAvailableEditions, getDownloadLinesForEdition } from './downloadSources'
import { probeDownloadLines } from './downloadProbe'
import {
  createIdleProbe,
  isProbeCacheFresh,
  loadDownloadPrefs,
  resolveDownloadTarget,
  saveDownloadPrefs,
  updateHistoryFromProbe,
} from './downloadSelector'

const REPROBE_COOLDOWN_MS = 3000

export interface DownloadFeedbackState {
  visible: boolean
  lineId: string
  lineName: string
  editionLabel: string
  triggeredAt: number
}

interface DownloadContextValue {
  hasRelease: boolean
  editions: DownloadEditionInfo[]
  editionId: EditionId
  activeEdition: DownloadEditionInfo | null
  lines: DownloadLineDescriptor[]
  mode: DownloadSelectionMode
  manualLineId: string | null
  recommendedLineId: string
  activeTarget: ResolvedDownloadTarget | null
  probes: Record<string, ProbeResult>
  scores: Record<string, LineScoreBreakdown>
  isProbing: boolean
  lastProbedAt: number | null
  downloadFeedback: DownloadFeedbackState | null
  setEditionId: (id: EditionId) => void
  selectAutoMode: () => void
  selectManualLine: (lineId: string) => void
  triggerLazyProbe: () => void
  reprobe: (force?: boolean) => Promise<void>
  notifyDownloadTriggered: () => void
  dismissFeedback: () => void
}

const DownloadContext = createContext<DownloadContextValue | null>(null)

export function DownloadProvider({ children }: { children: ReactNode }) {
  const releaseTag = release.tagName || release.versionName || 'unknown'
  const editions = useMemo(() => getAvailableEditions(), [])

  const [cache, setCache] = useState<DownloadPreferenceCache>(() => {
    const loaded = loadDownloadPrefs(releaseTag)
    // Ensure saved edition actually exists
    if (loaded.edition === 'lite' && !editions.some((e) => e.id === 'lite')) {
      return { ...loaded, edition: 'full' }
    }
    return loaded
  })

  const [isProbing, setIsProbing] = useState(false)
  const [downloadFeedback, setDownloadFeedback] = useState<DownloadFeedbackState | null>(null)

  const abortRef = useRef<AbortController | null>(null)
  const lastProbeStartRef = useRef<number>(0)
  const mountedRef = useRef(true)

  const editionId: EditionId =
    cache.edition === 'lite' && editions.some((e) => e.id === 'lite') ? 'lite' : 'full'

  const activeEdition = useMemo(
    () => editions.find((e) => e.id === editionId) ?? editions[0] ?? null,
    [editions, editionId],
  )

  const lines = useMemo(
    () => (activeEdition ? getDownloadLinesForEdition(activeEdition) : []),
    [activeEdition],
  )

  const currentProbes = useMemo<Record<string, ProbeResult>>(() => {
    const stored = cache.probesByEdition[editionId] ?? {}
    const merged: Record<string, ProbeResult> = {}
    for (const line of lines) {
      merged[line.id] = stored[line.id] ?? createIdleProbe(line.id)
    }
    return merged
  }, [cache.probesByEdition, editionId, lines])

  const lastProbedAt = cache.probesTimestampByEdition[editionId] ?? null

  const { target: activeTarget, scores, recommendedLineId } = useMemo(() => {
    if (!activeEdition) {
      return { target: null, scores: {}, recommendedLineId: 'github-official' }
    }
    return resolveDownloadTarget({
      edition: activeEdition,
      lines,
      probes: currentProbes,
      history: cache.history,
      mode: cache.mode,
      manualLineId: cache.manualLineId,
    })
  }, [activeEdition, lines, currentProbes, cache.history, cache.mode, cache.manualLineId])

  // Persist preference cache whenever it updates
  useEffect(() => {
    saveDownloadPrefs(cache)
  }, [cache])

  // Cancel any in-flight probes on unmount or page leave
  useEffect(() => {
    mountedRef.current = true
    const cancelAll = () => {
      abortRef.current?.abort()
      abortRef.current = null
    }
    window.addEventListener('pagehide', cancelAll)
    return () => {
      mountedRef.current = false
      window.removeEventListener('pagehide', cancelAll)
      cancelAll()
    }
  }, [])

  // Invalidate stale probe timestamps when network reconnects
  useEffect(() => {
    const onOnline = () => {
      setCache((prev) => ({
        ...prev,
        probesTimestampByEdition: {},
      }))
    }
    window.addEventListener('online', onOnline)
    return () => window.removeEventListener('online', onOnline)
  }, [])

  const runProbeForEdition = useCallback(
    async (targetEditionId: EditionId, targetLines: DownloadLineDescriptor[], force: boolean) => {
      if (!hasValidRelease || targetLines.length === 0) return

      const now = Date.now()
      if (!force && now - lastProbeStartRef.current < REPROBE_COOLDOWN_MS) {
        return
      }
      if (force && now - lastProbeStartRef.current < 1000 && abortRef.current) {
        return
      }

      abortRef.current?.abort()
      const controller = new AbortController()
      abortRef.current = controller
      lastProbeStartRef.current = now
      setIsProbing(true)

      // Mark probeable lines as probing in UI immediately
      setCache((prev) => {
        const nextEditionProbes: Record<string, ProbeResult> = {
          ...(prev.probesByEdition[targetEditionId] ?? {}),
        }
        for (const line of targetLines) {
          nextEditionProbes[line.id] = {
            ...(nextEditionProbes[line.id] ?? createIdleProbe(line.id)),
            lineId: line.id,
            status: line.probeable ? 'probing' : 'cors_blocked',
            reason: line.probeable
              ? '正在测速…'
              : '官方源受浏览器跨域策略限制，无法网页测速，但可直接下载',
          }
        }
        return {
          ...prev,
          probesByEdition: {
            ...prev.probesByEdition,
            [targetEditionId]: nextEditionProbes,
          },
        }
      })

      try {
        await probeDownloadLines(targetLines, {
          rangeBytes: 131_072, // 128 KB
          timeoutMs: 5000,
          maxConcurrency: 3,
          signal: controller.signal,
          onLineUpdate: (result) => {
            if (!mountedRef.current || controller.signal.aborted) return
            setCache((prev) => ({
              ...prev,
              probesByEdition: {
                ...prev.probesByEdition,
                [targetEditionId]: {
                  ...(prev.probesByEdition[targetEditionId] ?? {}),
                  [result.lineId]: result,
                },
              },
              history: updateHistoryFromProbe(prev.history, result),
            }))
          },
        })

        if (mountedRef.current && !controller.signal.aborted) {
          setCache((prev) => ({
            ...prev,
            probesTimestampByEdition: {
              ...prev.probesTimestampByEdition,
              [targetEditionId]: Date.now(),
            },
          }))
        }
      } finally {
        if (mountedRef.current && abortRef.current === controller) {
          abortRef.current = null
          setIsProbing(false)
        }
      }
    },
    [],
  )

  const triggerLazyProbe = useCallback(() => {
    if (!hasValidRelease || !activeEdition || lines.length === 0) return
    if (isProbing) return
    if (isProbeCacheFresh(cache, editionId)) return
    void runProbeForEdition(editionId, lines, false)
  }, [activeEdition, cache, editionId, isProbing, lines, runProbeForEdition])

  // Quietly warm up line probing after initial paint so Hero download CTA also gets real speed ranking
  useEffect(() => {
    if (!hasValidRelease || !activeEdition || lines.length === 0) return
    if (isProbeCacheFresh(cache, editionId)) return
    const timer = window.setTimeout(() => {
      triggerLazyProbe()
    }, 900)
    return () => window.clearTimeout(timer)
  }, [activeEdition, cache, editionId, lines.length, triggerLazyProbe])

  const reprobe = useCallback(
    async (force = true) => {
      if (!hasValidRelease || !activeEdition || lines.length === 0) return
      await runProbeForEdition(editionId, lines, force)
    },
    [activeEdition, editionId, lines, runProbeForEdition],
  )

  const setEditionId = useCallback(
    (nextId: EditionId) => {
      if (nextId === editionId) return
      if (!editions.some((e) => e.id === nextId)) return
      abortRef.current?.abort()
      abortRef.current = null
      setIsProbing(false)
      setDownloadFeedback(null)
      setCache((prev) => ({ ...prev, edition: nextId }))
    },
    [editionId, editions],
  )

  const selectAutoMode = useCallback(() => {
    setCache((prev) => ({ ...prev, mode: 'auto', manualLineId: null }))
  }, [])

  const selectManualLine = useCallback((lineId: string) => {
    setCache((prev) => ({ ...prev, mode: 'manual', manualLineId: lineId }))
  }, [])

  const notifyDownloadTriggered = useCallback(() => {
    if (!activeTarget) return
    setDownloadFeedback({
      visible: true,
      lineId: activeTarget.line.id,
      lineName: activeTarget.line.name,
      editionLabel: activeTarget.edition.label,
      triggeredAt: Date.now(),
    })
  }, [activeTarget])

  const dismissFeedback = useCallback(() => {
    setDownloadFeedback(null)
  }, [])

  const value = useMemo<DownloadContextValue>(
    () => ({
      hasRelease: hasValidRelease,
      editions,
      editionId,
      activeEdition,
      lines,
      mode: cache.mode,
      manualLineId: cache.manualLineId,
      recommendedLineId,
      activeTarget,
      probes: currentProbes,
      scores,
      isProbing,
      lastProbedAt,
      downloadFeedback,
      setEditionId,
      selectAutoMode,
      selectManualLine,
      triggerLazyProbe,
      reprobe,
      notifyDownloadTriggered,
      dismissFeedback,
    }),
    [
      editions,
      editionId,
      activeEdition,
      lines,
      cache.mode,
      cache.manualLineId,
      recommendedLineId,
      activeTarget,
      currentProbes,
      scores,
      isProbing,
      lastProbedAt,
      downloadFeedback,
      setEditionId,
      selectAutoMode,
      selectManualLine,
      triggerLazyProbe,
      reprobe,
      notifyDownloadTriggered,
      dismissFeedback,
    ],
  )

  return <DownloadContext.Provider value={value}>{children}</DownloadContext.Provider>
}

export function useDownload(): DownloadContextValue {
  const ctx = useContext(DownloadContext)
  if (!ctx) {
    throw new Error('useDownload must be used within a DownloadProvider')
  }
  return ctx
}
