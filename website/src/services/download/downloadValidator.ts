import { site } from '../../config'
import type { DownloadLineKind } from './downloadTypes'

const ALLOWED_MIRROR_HOSTS = new Set<string>(
  ((site as { mirrorDownloadProviders?: { host?: string }[] }).mirrorDownloadProviders ?? [])
    .map((p) => p.host)
    .filter((h): h is string => typeof h === 'string' && h.length > 0),
)

const OFFICIAL_DOWNLOAD_PREFIX = `/${site.repo.owner}/${site.repo.name}${site.downloadPathPrefix}`

/**
 * Strict allowlist validator for official GitHub Release APK URLs.
 */
export function isValidOfficialApkUrl(url: string): boolean {
  if (typeof url !== 'string' || !url.trim()) return false
  try {
    const parsed = new URL(url)
    return (
      parsed.protocol === 'https:' &&
      site.downloadHostWhitelist.includes(parsed.hostname) &&
      parsed.pathname.startsWith(OFFICIAL_DOWNLOAD_PREFIX) &&
      parsed.pathname.endsWith('.apk') &&
      !parsed.pathname.includes('..') &&
      !parsed.username &&
      !parsed.password &&
      !parsed.port
    )
  } catch {
    return false
  }
}

/**
 * Strict allowlist validator for third-party mirror / self-hosted APK URLs.
 * - Must be HTTPS with no embedded credentials or non-standard port.
 * - For public proxy mirrors, hostname must be in `site.mirrorDownloadProviders`
 *   and pathname must strictly equal `/${officialUrl}` (preventing open-redirect or path injection).
 */
export function isValidMirrorApkUrl(
  mirrorUrl: string,
  expectedOfficialUrl: string,
  expectedHost: string,
  kind: DownloadLineKind = 'mirror',
): boolean {
  if (!isValidOfficialApkUrl(expectedOfficialUrl)) return false
  if (typeof mirrorUrl !== 'string' || !mirrorUrl.trim()) return false
  try {
    const parsed = new URL(mirrorUrl)
    if (parsed.protocol !== 'https:' || parsed.username || parsed.password || parsed.port) {
      return false
    }
    if (parsed.hostname !== expectedHost) return false
    if (kind === 'mirror') {
      if (!ALLOWED_MIRROR_HOSTS.has(parsed.hostname)) return false
      return parsed.pathname === `/${expectedOfficialUrl}`
    }
    // Reserved for future self-hosted / R2 / COS / OSS endpoints (must end with the same APK filename)
    const apkFileName = expectedOfficialUrl.split('/').pop() || ''
    return apkFileName.endsWith('.apk') && parsed.pathname.endsWith(`/${apkFileName}`) && !parsed.pathname.includes('..')
  } catch {
    return false
  }
}

/**
 * Validates that the first 4 bytes of a downloaded chunk are ZIP/APK magic (`PK\x03\x04`).
 */
export function hasApkZipMagic(bytes: Uint8Array): boolean {
  return (
    bytes.byteLength >= 4 &&
    bytes[0] === 0x50 &&
    bytes[1] === 0x4b &&
    bytes[2] === 0x03 &&
    bytes[3] === 0x04
  )
}

/**
 * Rejects HTML error pages or JSON error payloads masquerading as APK downloads.
 */
export function isLikelyHtmlOrErrorContentType(contentType: string | null): boolean {
  if (!contentType) return false
  const ct = contentType.toLowerCase()
  return (
    ct.includes('text/html') ||
    ct.includes('application/xhtml') ||
    ct.includes('application/json') ||
    ct.includes('text/plain')
  )
}

export function isValidSha256Hex(sha: string | undefined | null): boolean {
  return typeof sha === 'string' && /^[a-f0-9]{64}$/i.test(sha)
}
