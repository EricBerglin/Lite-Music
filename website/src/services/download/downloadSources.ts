import { hasValidLiteRelease, hasValidRelease, release, site } from '../../config'
import type {
  DownloadEditionInfo,
  DownloadLineDescriptor,
  DownloadSourceAdapter,
  EditionId,
  MirrorProviderMeta,
  ReleaseMirrorEntry,
} from './downloadTypes'
import { isValidMirrorApkUrl, isValidOfficialApkUrl, isValidSha256Hex } from './downloadValidator'

export const OFFICIAL_LINE_ID = 'github-official'

/**
 * Builds the authoritative list of available APK editions from GitHub Release metadata.
 */
export function getAvailableEditions(): DownloadEditionInfo[] {
  if (!hasValidRelease) return []
  const list: DownloadEditionInfo[] = [
    {
      id: 'full',
      label: '完整版',
      apkName: release.apkName,
      apkSize: release.apkSize,
      sha256: release.sha256,
      officialUrl: release.downloadUrl,
      note: '完整版随包附带未经修改的官方原版 Kazumi 2.5.0 安装包，首次使用追番时由你确认安装。',
    },
  ]
  if (hasValidLiteRelease && release.lite) {
    list.push({
      id: 'lite',
      label: '轻量版',
      apkName: release.lite.apkName,
      apkSize: release.lite.apkSize,
      sha256: release.lite.sha256,
      officialUrl: release.lite.downloadUrl,
      note: '轻量版体积更小，不附带 Kazumi 安装包；首次使用追番时会引导前往 Kazumi 官方 Releases 下载。',
    })
  }
  return list
}

export function getEditionById(id: EditionId): DownloadEditionInfo | null {
  const editions = getAvailableEditions()
  return editions.find((e) => e.id === id) ?? editions[0] ?? null
}

/**
 * Creates the official GitHub Releases source adapter (always available, always authoritative).
 */
function createOfficialAdapter(): DownloadSourceAdapter {
  return {
    id: OFFICIAL_LINE_ID,
    name: 'GitHub 官方源',
    shortName: 'GitHub 官方',
    kind: 'official',
    host: 'github.com',
    region: '全球直连',
    description: 'GitHub Releases 官方发布源，始终可信',
    // GitHub redirects to release-assets.githubusercontent.com without Access-Control-Allow-Origin,
    // so browser fetch() probing is CORS-blocked; we still attempt or report honestly without faking.
    probeable: false,
    enabled: true,
    verified: true,
    autoRecommendEligible: true,
    buildUrl(edition: DownloadEditionInfo): string | null {
      if (!isValidOfficialApkUrl(edition.officialUrl) || !isValidSha256Hex(edition.sha256)) {
        return null
      }
      return edition.officialUrl
    },
  }
}

/**
 * Creates a third-party mirror adapter from `site.json` + verified `release.json` mirror metadata.
 * Future self-hosted HK / Cloudflare R2 / Tencent COS / Aliyun OSS adapters follow this exact interface.
 */
function createMirrorAdapter(
  meta: MirrorProviderMeta,
  releaseMirror: ReleaseMirrorEntry | undefined,
  editionId: EditionId,
): DownloadSourceAdapter {
  const editionCheck = releaseMirror?.editions?.[editionId]
  const isEnabled = meta.enabled !== false && (releaseMirror ? releaseMirror.enabled : true)
  const isVerified = Boolean(releaseMirror?.verified && editionCheck?.verified)
  const autoEligible = Boolean(isEnabled && isVerified && releaseMirror?.autoRecommendEligible)
  const reason = editionCheck?.reason || releaseMirror?.reason || undefined

  return {
    id: meta.id,
    name: meta.name,
    shortName: meta.shortName || meta.name,
    kind: meta.kind,
    host: meta.host,
    region: meta.region || '公共节点',
    description: meta.description || '第三方公共加速镜像（独立服务，不保证持续可用）',
    probeable: meta.probeable !== false && (releaseMirror ? releaseMirror.corsAllowed !== false : true),
    enabled: isEnabled,
    verified: isVerified,
    autoRecommendEligible: autoEligible,
    verificationReason: reason,
    buildUrl(edition: DownloadEditionInfo): string | null {
      if (!isEnabled) return null
      const prefix = meta.prefix.endsWith('/') ? meta.prefix : `${meta.prefix}/`
      const candidate = editionCheck?.url || `${prefix}${edition.officialUrl}`
      if (!isValidMirrorApkUrl(candidate, edition.officialUrl, meta.host, meta.kind)) {
        return null
      }
      return candidate
    },
  }
}

/**
 * Resolves all strictly validated download lines for a specific edition (`full` or `lite`).
 * Guarantees complete separation between full and lite APK URLs.
 */
export function getDownloadLinesForEdition(edition: DownloadEditionInfo): DownloadLineDescriptor[] {
  const mirrorMetas = (site.mirrorDownloadProviders ?? []) as MirrorProviderMeta[]
  const releaseMirrors = (release.downloadMirrors ?? []) as ReleaseMirrorEntry[]
  const mirrorById = new Map(releaseMirrors.map((m) => [m.id, m]))

  const adapters: DownloadSourceAdapter[] = [
    createOfficialAdapter(),
    ...mirrorMetas.map((meta) => createMirrorAdapter(meta, mirrorById.get(meta.id), edition.id)),
  ]

  const lines: DownloadLineDescriptor[] = []
  for (const adapter of adapters) {
    if (!adapter.enabled) continue
    const url = adapter.buildUrl(edition)
    if (!url) continue
    lines.push({
      id: adapter.id,
      name: adapter.name,
      shortName: adapter.shortName,
      kind: adapter.kind,
      host: adapter.host,
      region: adapter.region,
      description: adapter.description,
      url,
      probeable: adapter.probeable,
      enabled: adapter.enabled,
      verified: adapter.verified,
      autoRecommendEligible: adapter.autoRecommendEligible,
      verificationReason: adapter.verificationReason,
    })
  }
  return lines
}
