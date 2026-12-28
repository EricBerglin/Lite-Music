import { site } from '../config'

/**
 * 校验真实下载链接：
 * - 必须 HTTPS
 * - 必须位于 GitHub 官方下载主机与仓库 Releases 下载路径白名单内
 * - 禁止用户名密码、javascript: 等注入形式
 */
export function isSafeDownloadUrl(url: string): boolean {
  if (typeof url !== 'string' || !url.trim()) return false
  try {
    const parsed = new URL(url)
    const allowedHosts = site.downloadHostWhitelist
    const prefix = `/${site.repo.owner}/${site.repo.name}${site.downloadPathPrefix}`
    return (
      parsed.protocol === 'https:' &&
      allowedHosts.includes(parsed.hostname) &&
      parsed.pathname.startsWith(prefix) &&
      !parsed.username &&
      !parsed.password &&
      !parsed.port
    )
  } catch {
    return false
  }
}

/** 校验 GitHub Release 页面地址（含 /releases/latest 与 /releases/tag/...）。 */
export function isSafeReleasePageUrl(url: string): boolean {
  if (typeof url !== 'string' || !url.trim()) return false
  try {
    const parsed = new URL(url)
    const allowedHosts = site.releasePageHostWhitelist
    const prefix = `/${site.repo.owner}/${site.repo.name}${site.releasePagePathPrefix}`
    return (
      parsed.protocol === 'https:' &&
      allowedHosts.includes(parsed.hostname) &&
      (parsed.pathname === prefix || parsed.pathname.startsWith(`${prefix}/`)) &&
      !parsed.username &&
      !parsed.password &&
      !parsed.port
    )
  } catch {
    return false
  }
}

/** 外链安全属性 */
export const EXTERNAL_LINK_PROPS = {
  target: '_blank',
  rel: 'noopener noreferrer',
} as const
