import siteJson from '../../config/site.json'
import releaseJson from '../../config/release.json'
import featuresJson from '../../config/features.json'
import changelogJson from '../../config/changelog.json'
import { isSafeDownloadUrl, isSafeReleasePageUrl } from '../utils/url'
import type { ReleaseMirrorEntry } from '../services/download/downloadTypes'

export interface ReleaseEdition {
  apkName: string
  apkSize: number
  downloadUrl: string
  sha256: string
  note?: string
}

export interface ReleaseHistoryItem {
  tagName: string
  name: string
  publishedAt: string
  releaseUrl: string
  prerelease: boolean
  assets: { name: string; sizeBytes: number; downloadUrl: string }[]
}

export interface ReleaseConfig {
  published: boolean
  versionName: string
  versionCode: number
  tagName: string
  packageName: string
  publishedAt: string
  apkName: string
  apkSize: number
  downloadUrl: string
  sha256: string
  minSdk: number
  supportedAbis: string[]
  releaseNotes: string
  releaseUrl: string
  lite: ReleaseEdition | null
  backupUrls: { label: string; url: string; id?: string; edition?: 'full' | 'lite' }[]
  downloadMirrors?: ReleaseMirrorEntry[]
  history: ReleaseHistoryItem[]
  source: string
  syncedAt: string
}

export interface FeatureConfigItem {
  id: string
  name: string
  status: 'available' | 'preview' | 'developing'
  statusNote: string
  summary: string
  anchor: string
}

export interface ChangelogGroup {
  type: 'new' | 'improve' | 'fix' | 'perf' | 'experimental'
  items: string[]
}

export interface ChangelogRelease {
  version: string
  versionName: string
  versionCode?: number
  date: string
  title: string
  summary: string
  latest: boolean
  released: boolean
  experimental: boolean
  releaseUrl: string
  groups: ChangelogGroup[]
}

export const site = siteJson
export const featuresConfig = featuresJson as {
  updatedAt: string
  legend: Record<string, string>
  items: FeatureConfigItem[]
}
export const changelogConfig = changelogJson as {
  updatedAt: string
  sourceNote: string
  tagTypes: Record<string, { label: string; color: string }>
  releases: ChangelogRelease[]
  experimental: ChangelogRelease[]
}

export const release = releaseJson as ReleaseConfig

/** 部署时优先读取 VITE_SITE_URL，其次读取 config/site.json；mikumiku.example 为保留示例域名。 */
export const siteUrl = (
  (import.meta.env.VITE_SITE_URL as string | undefined)?.trim() ||
  site.siteUrl ||
  ''
).replace(/\/+$/, '')

export const hasSiteUrl = Boolean(siteUrl) && !siteUrl.includes('mikumiku.example')

/** 只有配置完整、链接通过 HTTPS 白名单校验且 SHA-256 合法时才视为可下载。 */
export const hasValidRelease = Boolean(
  release.published &&
    release.versionName &&
    release.downloadUrl &&
    isSafeDownloadUrl(release.downloadUrl) &&
    /^[a-f0-9]{64}$/i.test(release.sha256) &&
    release.apkSize > 0,
)

export const hasValidLiteRelease = Boolean(
  hasValidRelease &&
    release.lite &&
    isSafeDownloadUrl(release.lite.downloadUrl) &&
    /^[a-f0-9]{64}$/i.test(release.lite.sha256) &&
    release.lite.apkSize > 0,
)

export const hasValidReleasePage = isSafeReleasePageUrl(release.releaseUrl)

export const featureItems = featuresConfig.items

export const latestChangelog = changelogConfig.releases[0]
