import { createHash } from 'node:crypto'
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

// Run full streaming SHA-256 + APK magic verification on mirrors when --verify-mirrors is passed (default in CI)
const VERIFY_MIRRORS = process.argv.includes('--verify-mirrors')
const SKIP_MIRROR_VERIFY = process.argv.includes('--skip-mirror-verify')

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
  // Security boundary: ONLY send GITHUB_TOKEN to api.github.com, NEVER to mirrors or third-party hosts!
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

function buildMirrorUrl(provider, officialUrl) {
  if (!provider || typeof provider.prefix !== 'string' || !provider.prefix.startsWith('https://')) {
    throw new Error(`镜像配置前缀非法: ${provider?.id}`)
  }
  const prefix = provider.prefix.endsWith('/') ? provider.prefix : `${provider.prefix}/`
  const candidate = `${prefix}${officialUrl}`
  const parsed = new URL(candidate)
  if (parsed.protocol !== 'https:' || parsed.hostname !== provider.host || parsed.username || parsed.password) {
    throw new Error(`镜像生成地址未通过白名单校验: ${candidate}`)
  }
  return candidate
}

/**
 * Verifies a mirror asset URL against the authoritative GitHub official metadata:
 * - Never sends GitHub Token / Cookie / Authorization headers
 * - Checks Range + CORS support via a lightweight 64KB probe
 * - When fullVerify=true, streams the complete file to verify exact byte size, APK magic (PK\x03\x04),
 *   and full SHA-256 against the official GitHub Release hash.
 * - Mirror failure NEVER throws; it returns verified=false with a clear reason so official deploy continues.
 */
async function verifyMirrorAsset(provider, editionLabel, officialUrl, expectedSize, expectedSha, fullVerify) {
  const mirrorUrl = buildMirrorUrl(provider, officialUrl)
  const baseResult = {
    url: mirrorUrl,
    verified: false,
    autoRecommendEligible: false,
    status: 'unverified',
    rangeSupported: false,
    corsAllowed: false,
    reason: '',
  }

  // Step 1: 64KB Range + CORS + APK magic probe (never sends credentials)
  const probeAc = new AbortController()
  const probeTimer = setTimeout(() => probeAc.abort(), 12000)
  try {
    const probeRes = await fetch(mirrorUrl, {
      method: 'GET',
      headers: {
        Range: 'bytes=0-65535',
        Origin: 'https://mikumiku-app.pages.dev',
        'User-Agent': 'MikuMiku-Website-Mirror-Check',
      },
      redirect: 'follow',
      signal: probeAc.signal,
    })

    if (!probeRes.ok && probeRes.status !== 206) {
      clearTimeout(probeTimer)
      return { ...baseResult, status: 'failed', reason: `HTTP ${probeRes.status}` }
    }

    const ct = (probeRes.headers.get('content-type') || '').toLowerCase()
    if (ct.includes('text/html') || ct.includes('application/json')) {
      clearTimeout(probeTimer)
      return { ...baseResult, status: 'failed', reason: `返回非二进制内容 (${ct})` }
    }

    const acao = probeRes.headers.get('access-control-allow-origin') || ''
    const corsAllowed = acao === '*' || acao === 'https://mikumiku-app.pages.dev'
    const rangeSupported = probeRes.status === 206

    // Read only up to 64KB even if server ignored Range and returned 200
    const reader = probeRes.body?.getReader()
    const chunks = []
    let readBytes = 0
    if (reader) {
      try {
        while (readBytes < 65536) {
          const { done, value } = await reader.read()
          if (done || !value) break
          chunks.push(value)
          readBytes += value.byteLength
        }
      } finally {
        await reader.cancel().catch(() => {})
      }
    }
    clearTimeout(probeTimer)

    const head = Buffer.concat(chunks.map((c) => Buffer.from(c)))
    if (head.length < 4 || head[0] !== 0x50 || head[1] !== 0x4b || head[2] !== 0x03 || head[3] !== 0x04) {
      return {
        ...baseResult,
        status: 'failed',
        rangeSupported,
        corsAllowed,
        reason: '文件头不是合法 APK (ZIP) 格式',
      }
    }

    if (!fullVerify) {
      return {
        ...baseResult,
        status: 'unverified',
        rangeSupported,
        corsAllowed,
        reason: '仅完成分片探测，未执行全量 SHA-256 校验',
      }
    }

    // Step 2: Full streaming SHA-256 + exact size verification (timeout 120s)
    const fullAc = new AbortController()
    const fullTimer = setTimeout(() => fullAc.abort(), 120000)
    try {
      const fullRes = await fetch(mirrorUrl, {
        method: 'GET',
        headers: { 'User-Agent': 'MikuMiku-Website-Mirror-Verify' },
        redirect: 'follow',
        signal: fullAc.signal,
      })
      if (!fullRes.ok || !fullRes.body) {
        clearTimeout(fullTimer)
        return { ...baseResult, status: 'failed', rangeSupported, corsAllowed, reason: `全量下载失败 HTTP ${fullRes.status}` }
      }
      const fullCt = (fullRes.headers.get('content-type') || '').toLowerCase()
      if (fullCt.includes('text/html')) {
        clearTimeout(fullTimer)
        return { ...baseResult, status: 'failed', rangeSupported, corsAllowed, reason: '全量下载返回 HTML 错误页' }
      }
      const hash = createHash('sha256')
      let totalBytes = 0
      let magicChecked = false
      let magicOk = false
      const prefixBytes = []
      for await (const chunk of fullRes.body) {
        const buf = Buffer.from(chunk)
        totalBytes += buf.length
        hash.update(buf)
        if (!magicChecked) {
          for (let i = 0; i < buf.length && prefixBytes.length < 4; i++) prefixBytes.push(buf[i])
          if (prefixBytes.length === 4) {
            magicChecked = true
            magicOk = prefixBytes[0] === 0x50 && prefixBytes[1] === 0x4b && prefixBytes[2] === 0x03 && prefixBytes[3] === 0x04
          }
        }
        if (totalBytes > expectedSize + 1024 * 1024) {
          fullAc.abort()
          clearTimeout(fullTimer)
          return { ...baseResult, status: 'failed', rangeSupported, corsAllowed, reason: '镜像文件大小超过官方文件' }
        }
      }
      clearTimeout(fullTimer)

      const actualSha = hash.digest('hex').toLowerCase()
      if (!magicOk) {
        return { ...baseResult, status: 'failed', rangeSupported, corsAllowed, reason: 'APK 格式校验失败' }
      }
      if (totalBytes !== expectedSize) {
        return {
          ...baseResult,
          status: 'failed',
          rangeSupported,
          corsAllowed,
          reason: `文件大小不一致 (${totalBytes} != ${expectedSize})`,
        }
      }
      if (actualSha !== expectedSha) {
        return {
          ...baseResult,
          status: 'failed',
          rangeSupported,
          corsAllowed,
          reason: 'SHA-256 校验不一致，已隔离该镜像',
        }
      }

      console.log(`  ✓ 镜像校验通过 [${provider.id}/${editionLabel}]: ${totalBytes} bytes · SHA-256 匹配 · Range=${rangeSupported} · CORS=${corsAllowed}`)
      return {
        url: mirrorUrl,
        verified: true,
        autoRecommendEligible: true,
        status: 'verified',
        rangeSupported,
        corsAllowed,
        reason: '',
      }
    } catch (err) {
      clearTimeout(fullTimer)
      return {
        ...baseResult,
        status: 'unverified',
        rangeSupported,
        corsAllowed,
        reason: `全量校验超时或网络中断 (${err?.name === 'AbortError' ? 'timeout' : err?.message || 'error'})`,
      }
    }
  } catch (err) {
    clearTimeout(probeTimer)
    return {
      ...baseResult,
      status: 'failed',
      reason: `镜像探测失败 (${err?.name === 'AbortError' ? 'timeout' : err?.message || 'network'})`,
    }
  }
}

async function main() {
  const site = JSON.parse(await readFile(path.join(root, 'config/site.json'), 'utf8'))
  const mirrorProviders = Array.isArray(site.mirrorDownloadProviders)
    ? site.mirrorDownloadProviders.filter((p) => p && p.enabled !== false)
    : []

  const releasesRes = await githubFetch(`${API}/releases?per_page=15`)
  const releases = await releasesRes.json()
  if (!Array.isArray(releases)) throw new Error('GitHub Releases 返回格式异常')

  const published = releases.filter((r) => !r.draft && !r.prerelease)
  if (published.length === 0) {
    throw Error('No stable releases')
  }
  const latest = await (await githubFetch(API + '/releases/latest')).json()
  if (latest.draft || latest.prerelease || !latest.published_at) throw Error('Invalid release')
  if (!published.some((r) => r.id === latest.id)) published.unshift(latest)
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

  if (!update || !fullAsset || !liteAsset || !lite || 'v' + update.versionName !== latest.tag_name) {
    throw Error('Missing assets or version mismatch')
  }
  for (const [asset, info, sha] of [
    [full, fullInfo, fullSha],
    [lite, liteInfo, liteSha],
  ]) {
    if (!/^[a-f0-9]{64}$/.test(sha) || sha !== info.sha256 || !info.downloadUrl.startsWith(DOWNLOAD_PREFIX + latest.tag_name + '/')) {
      throw Error('Digest or path mismatch: ' + asset.name)
    }
  }

  // Dynamically generate and verify mirror candidates for BOTH full and lite editions independently.
  // Deterministic output (no volatile timestamp) so scheduled CI only redeploys if version or mirror verification state changes.
  const doFullMirrorVerify = VERIFY_MIRRORS && !SKIP_MIRROR_VERIFY
  const downloadMirrors = []
  for (const provider of mirrorProviders) {
    const fullCheck = SKIP_MIRROR_VERIFY
      ? {
          url: buildMirrorUrl(provider, fullInfo.downloadUrl),
          verified: false,
          autoRecommendEligible: false,
          status: 'unverified',
          rangeSupported: false,
          corsAllowed: false,
          reason: '已跳过本地镜像校验',
        }
      : await verifyMirrorAsset(provider, 'full', fullInfo.downloadUrl, full.size, fullSha, doFullMirrorVerify)

    const liteCheck = SKIP_MIRROR_VERIFY
      ? {
          url: buildMirrorUrl(provider, liteInfo.downloadUrl),
          verified: false,
          autoRecommendEligible: false,
          status: 'unverified',
          rangeSupported: false,
          corsAllowed: false,
          reason: '已跳过本地镜像校验',
        }
      : await verifyMirrorAsset(provider, 'lite', liteInfo.downloadUrl, lite.size, liteSha, doFullMirrorVerify)

    // Strict isolation: if SHA-256 mismatch or invalid APK header occurred, disable the mirror completely.
    const integrityFailed =
      fullCheck.reason.includes('SHA-256') ||
      liteCheck.reason.includes('SHA-256') ||
      fullCheck.reason.includes('APK 格式') ||
      liteCheck.reason.includes('APK 格式') ||
      fullCheck.reason.includes('文件头') ||
      liteCheck.reason.includes('文件头')

    const verifiedBoth = fullCheck.verified && liteCheck.verified
    const status = integrityFailed
      ? 'failed'
      : verifiedBoth
        ? 'verified'
        : fullCheck.status === 'failed' && liteCheck.status === 'failed'
          ? 'failed'
          : 'unverified'

    if (!verifiedBoth) {
      console.warn(
        `  ! 镜像 [${provider.id}] 未全部通过校验: full=${fullCheck.status}(${fullCheck.reason || 'ok'}), lite=${liteCheck.status}(${liteCheck.reason || 'ok'})`,
      )
    }

    downloadMirrors.push({
      id: provider.id,
      name: provider.name,
      shortName: provider.shortName || provider.name,
      kind: 'mirror',
      host: provider.host,
      region: provider.region || '',
      enabled: !integrityFailed,
      verified: verifiedBoth,
      autoRecommendEligible: verifiedBoth && !integrityFailed,
      status,
      rangeSupported: fullCheck.rangeSupported && liteCheck.rangeSupported,
      corsAllowed: fullCheck.corsAllowed && liteCheck.corsAllowed,
      reason: verifiedBoth ? '' : (fullCheck.reason || liteCheck.reason || ''),
      editions: {
        full: {
          url: fullCheck.url,
          verified: fullCheck.verified,
          status: fullCheck.status,
          reason: fullCheck.reason,
        },
        lite: {
          url: liteCheck.url,
          verified: liteCheck.verified,
          status: liteCheck.status,
          reason: liteCheck.reason,
        },
      },
    })
  }

  // Populate backupUrls with verified mirrors for full edition (backward compatible with existing schema)
  const backupUrls = downloadMirrors
    .filter((m) => m.enabled && m.editions.full.verified)
    .map((m) => ({
      id: m.id,
      label: m.name,
      url: m.editions.full.url,
      liteUrl: m.editions.lite.url,
      kind: 'mirror',
      verified: m.verified,
    }))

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
    backupUrls,
    downloadMirrors,
    history,
    source: 'GitHub Releases API + update.json',
    syncedAt: latest.updated_at,
  }

  const out = path.join(root, 'config/release.json')
  await writeFile(out, JSON.stringify(config, null, 2) + '\n', 'utf8')
  console.log(`已同步 ${config.tagName}（versionCode ${config.versionCode}）`)
  console.log(`完整版: ${config.apkName} · ${config.apkSize} bytes · ${config.sha256}`)
  if (config.lite) console.log(`轻量版: ${config.lite.apkName} · ${config.lite.apkSize} bytes`)
  console.log(
    `下载镜像: ${downloadMirrors.map((m) => `${m.id}=${m.status}`).join(', ') || '无'}`,
  )
}

main().catch((err) => {
  console.error('同步 Release 失败：', err.message)
  process.exitCode = 1
})
