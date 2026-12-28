import { writeFile, readFile } from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const root = path.resolve(__dirname, '..')

const OWNER = 'EricBerglin'
const REPO = 'Lite-Music'
const API = `https://api.github.com/repos/${OWNER}/${REPO}`
const DOWNLOAD_PREFIX = `https://github.com/${OWNER}/${REPO}/releases/download/`
const RELEASE_PREFIX = `https://github.com/${OWNER}/${REPO}/releases`

function assertHttps(url, prefix, label) {
  if (typeof url !== 'string' || !url.startsWith('https://')) {
    throw new Error(`${label} 不是 HTTPS 地址: ${url}`)
  }
  if (!url.startsWith(prefix)) {
    throw new Error(`${label} 不在白名单路径内: ${url}`)
  }
}

async function githubFetch(url, accept = 'application/vnd.github+json') {
  const headers = {
    Accept: accept,
    'User-Agent': 'MikuMiku-Website-Release-Sync',
  }
  if (process.env.GITHUB_TOKEN && url.startsWith(API + '/')) {
    headers.Authorization = `Bearer ${process.env.GITHUB_TOKEN}`
  }
  const res = await fetch(url, { headers })
  if (!res.ok) {
    throw new Error(`GitHub API ${res.status} ${res.statusText}: ${url}`)
  }
  return res
}

function sanitizePlainText(input, max = 600) {
  return String(input ?? '')
    .replace(/<[^>]*>/g, '')
    .replace(/[\u0000-\u0008\u000b\u000c\u000e-\u001f]/g, '')
    .trim()
    .slice(0, max)
}

function pickAsset(assets, name) {
  return assets.find((a) => a.name === name)
}

function assetInfo(asset) {
  if (!asset) return null
  assertHttps(asset.browser_download_url, DOWNLOAD_PREFIX, `asset ${asset.name}`)
  const digest = typeof asset.digest === 'string' && asset.digest.startsWith('sha256:')
    ? asset.digest.slice(7).toLowerCase()
    : ''
  return {
    apkName: asset.name,
    sizeBytes: asset.size,
    downloadUrl: asset.browser_download_url,
    sha256: digest,
    updatedAt: asset.updated_at,
  }
}

async function main() {
  const releasesRes = await githubFetch(`${API}/releases?per_page=15`)
  const releases = await releasesRes.json()
  if (!Array.isArray(releases)) throw new Error('GitHub Releases 返回格式异常')

  const published = releases.filter((r) => !r.draft && !r.prerelease)
  if (published.length === 0) {
    throw Error('No stable releases')
  }
  const latest = await (await githubFetch(API + '/releases/latest')).json()
  if (latest.draft || latest.prerelease || !latest.published_at) throw Error('Invalid release')
  if (!published.some(r=>r.id===latest.id)) published.unshift(latest)
  const assets = Array.isArray(latest.assets) ? latest.assets : []

  // update.json is produced by the Android release workflow and is the authoritative source
  // for versionCode, variant mapping, sizeBytes and sha256.
  const updateAsset = pickAsset(assets, 'update.json')
  let update = null
  if (updateAsset) {
    assertHttps(updateAsset.browser_download_url, DOWNLOAD_PREFIX, 'update.json')
    const updateRes = await githubFetch(updateAsset.browser_download_url, 'application/octet-stream')
    update = await updateRes.json()
  }

  const fullAsset = update?.assets?.find((a) => a.variant === 'full')
  const liteAsset = update?.assets?.find((a) => a.variant === 'lite')
  const fullName = fullAsset?.apkFileName || assets.find((a) => /arm64-v8a\.apk$/.test(a.name))?.name
  const liteName = liteAsset?.apkFileName || assets.find((a) => /arm64-v8a-lite\.apk$/.test(a.name))?.name
  const full = pickAsset(assets, fullName)
  const lite = pickAsset(assets, liteName)
  if (!full) throw new Error('最新正式 Release 中未找到完整版 arm64-v8a APK')

  const fullInfo = assetInfo(full)
  const liteInfo = lite ? assetInfo(lite) : null

  // Cross-check update.json against GitHub asset digest/size so the website never shows stale metadata.
  const fullSha = (fullAsset?.sha256 || fullInfo.sha256 || '').toLowerCase()
  const liteSha = (liteAsset?.sha256 || liteInfo?.sha256 || '').toLowerCase()
  if (!fullSha) throw new Error('完整版 APK 缺少 SHA-256 校验值')
  if (fullAsset && fullAsset.sizeBytes !== full.size) {
    throw new Error('完整版 APK 大小与 update.json 不一致')
  }
  if (lite && liteAsset && liteAsset.sizeBytes !== lite.size) {
    throw new Error('轻量版 APK 大小与 update.json 不一致')
  }
  assertHttps(latest.html_url, RELEASE_PREFIX, 'release page')

  if(!update || !fullAsset || !liteAsset || !lite || 'v'+update.versionName !== latest.tag_name) throw Error('Missing assets or version mismatch')
  for (const [asset, info, sha] of [[full,fullInfo,fullSha],[lite,liteInfo,liteSha]]) {
    if (!/^[a-f0-9]{64}$/.test(sha) || sha!==info.sha256 || !info.downloadUrl.startsWith(DOWNLOAD_PREFIX+latest.tag_name+'/')) throw Error('Digest or path mismatch: '+asset.name)
  }
  const history = published.map((r) => {
    assertHttps(r.html_url, RELEASE_PREFIX, `release ${r.tag_name}`)
    return {
      tagName: r.tag_name,
      name: sanitizePlainText(r.name, 120),
      publishedAt: r.published_at,
      releaseUrl: r.html_url,
      prerelease: Boolean(r.prerelease),
      assets: (r.assets || [])
        .filter((a) => a.name.endsWith('.apk'))
        .map((a) => ({
          name: a.name,
          sizeBytes: a.size,
          downloadUrl: a.browser_download_url,
        })),
    }
  })

  const config = {
    published: true,
    versionName: update?.versionName || latest.tag_name.replace(/^v/i, ''),
    versionCode: Number(update?.versionCode || 0),
    tagName: latest.tag_name,
    packageName: update?.packageName || 'com.bilipure.music',
    publishedAt: latest.published_at,
    apkName: full.name,
    apkSize: full.size,
    downloadUrl: fullInfo.downloadUrl,
    sha256: fullSha,
    minSdk: 26,
    supportedAbis: ['arm64-v8a'],
    releaseNotes: sanitizePlainText(update?.releaseNotes || latest.body || '', 600),
    releaseUrl: latest.html_url,
    lite: lite
      ? {
          apkName: lite.name,
          apkSize: lite.size,
          downloadUrl: liteInfo.downloadUrl,
          sha256: liteSha,
          note: '轻量版不随包附带 Kazumi 安装包，可通过 Kazumi 官方 Releases 单独安装。',
        }
      : null,
    backupUrls: [],
    history,
    source: 'GitHub Releases API + update.json',
    syncedAt: latest.updated_at,
  }

  const out = path.join(root, 'config/release.json')
  await writeFile(out, JSON.stringify(config, null, 2) + '\n', 'utf8')
  console.log(`已同步 ${config.tagName}（versionCode ${config.versionCode}）`)
  console.log(`完整版: ${config.apkName} · ${config.apkSize} bytes · ${config.sha256}`)
  if (config.lite) console.log(`轻量版: ${config.lite.apkName} · ${config.lite.apkSize} bytes`)
}

main().catch((err) => {
  console.error('同步 Release 失败：', err.message)
  process.exitCode = 1
})
