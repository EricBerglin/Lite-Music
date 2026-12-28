export type EditionId = 'full' | 'lite'

export type DownloadLineKind = 'official' | 'mirror' | 'self_hosted'

export type DownloadSelectionMode = 'auto' | 'manual'

export type ProbeStatus =
  | 'idle'
  | 'probing'
  | 'ok'
  | 'slow'
  | 'cors_blocked'
  | 'unavailable'

export interface MirrorEditionCheck {
  url: string
  verified: boolean
  status: 'verified' | 'unverified' | 'failed'
  reason?: string
}

export interface ReleaseMirrorEntry {
  id: string
  name: string
  shortName: string
  kind: 'mirror' | 'self_hosted'
  host: string
  region: string
  enabled: boolean
  verified: boolean
  autoRecommendEligible: boolean
  status: 'verified' | 'unverified' | 'failed'
  rangeSupported: boolean
  corsAllowed: boolean
  reason?: string
  editions: {
    full: MirrorEditionCheck
    lite: MirrorEditionCheck
  }
}

export interface MirrorProviderMeta {
  id: string
  name: string
  shortName?: string
  kind: 'mirror' | 'self_hosted'
  host: string
  prefix: string
  region?: string
  probeable?: boolean
  enabled?: boolean
  description?: string
}

export interface DownloadEditionInfo {
  id: EditionId
  label: string
  apkName: string
  apkSize: number
  sha256: string
  officialUrl: string
  note: string
}

/**
 * Extensible adapter interface so future self-hosted HK server, Cloudflare R2,
 * Tencent COS, Aliyun OSS, or domestic CDN can be plugged in without rewriting UI.
 */
export interface DownloadSourceAdapter {
  readonly id: string
  readonly name: string
  readonly shortName: string
  readonly kind: DownloadLineKind
  readonly host: string
  readonly region: string
  readonly description: string
  readonly probeable: boolean
  readonly enabled: boolean
  readonly verified: boolean
  readonly autoRecommendEligible: boolean
  readonly verificationReason?: string
  buildUrl(edition: DownloadEditionInfo): string | null
}

export interface DownloadLineDescriptor {
  id: string
  name: string
  shortName: string
  kind: DownloadLineKind
  host: string
  region: string
  description: string
  url: string
  probeable: boolean
  enabled: boolean
  verified: boolean
  autoRecommendEligible: boolean
  verificationReason?: string
}

export interface ProbeResult {
  lineId: string
  status: ProbeStatus
  ttfbMs: number | null
  speedBytesPerSec: number | null
  bytesRead: number
  rangeSupported: boolean
  checkedAt: number
  reason?: string
}

export interface LineHistoryStats {
  attempts: number
  successes: number
  failures: number
  recentSpeeds: number[]
  lastOutcome?: 'success' | 'failure'
  lastUpdatedAt: number
}

export interface LineScoreBreakdown {
  lineId: string
  totalScore: number
  speedScore: number
  ttfbScore: number
  historyScore: number | null
  stabilityScore: number | null
  usedHistory: boolean
}

export interface DownloadPreferenceCache {
  version: number
  releaseTag: string
  mode: DownloadSelectionMode
  manualLineId: string | null
  edition: EditionId
  probesByEdition: Partial<Record<EditionId, Record<string, ProbeResult>>>
  probesTimestampByEdition: Partial<Record<EditionId, number>>
  history: Record<string, LineHistoryStats>
}

export interface ResolvedDownloadTarget {
  edition: DownloadEditionInfo
  line: DownloadLineDescriptor
  mode: DownloadSelectionMode
  recommendedLineId: string
  probe: ProbeResult
  score: LineScoreBreakdown | null
}
