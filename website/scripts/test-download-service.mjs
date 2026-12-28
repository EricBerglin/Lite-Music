#!/usr/bin/env node
/**
 * Unit tests for the multi-line APK download service modules.
 * Compiles TS modules on the fly with Vite's bundled esbuild (zero extra dependencies)
 * and tests all critical edge cases:
 * - Official & mirror URL allowlist validation & full/lite separation
 * - Probe timeout, CORS TypeError, HTML error page, non-APK magic bytes
 * - HTTP 200 (Range unsupported) early ReadableStream cancellation
 * - Weighted scoring with and without history
 * - Auto-selection fallback to GitHub Official when all mirrors fail or are CORS-blocked
 * - Isolation of failed/unverified mirrors from auto-recommendation
 * - localStorage preference persistence & releaseTag invalidation
 */
import assert from 'node:assert/strict'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { build } from 'esbuild'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const websiteDir = path.resolve(__dirname, '..')
const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'mikumiku-dl-test-'))

async function compileModule(relPath, outName) {
  const outfile = path.join(tmpDir, outName)
  await build({
    entryPoints: [path.join(websiteDir, relPath)],
    outfile,
    bundle: true,
    format: 'esm',
    platform: 'node',
    target: 'node20',
    define: { 'import.meta.env': '{}' },
  })
  return import(pathToFileURL(outfile).href)
}

function makeApkBytes(size) {
  const buf = new Uint8Array(size)
  buf[0] = 0x50 // P
  buf[1] = 0x4b // K
  buf[2] = 0x03
  buf[3] = 0x04
  return buf
}

function makeLine(overrides = {}) {
  return {
    id: 'cdn-gh-proxy',
    name: 'CDN 加速',
    shortName: 'CDN 加速',
    kind: 'mirror',
    host: 'cdn.gh-proxy.org',
    region: 'CDN 镜像',
    description: 'test',
    url: 'https://cdn.gh-proxy.org/https://github.com/EricBerglin/Lite-Music/releases/download/v1.4.0/Lite-Music-v1.4.0-arm64-v8a.apk',
    probeable: true,
    enabled: true,
    verified: true,
    autoRecommendEligible: true,
    ...overrides,
  }
}

let passed = 0
let failed = 0

async function test(name, fn) {
  try {
    await fn()
    passed += 1
    console.log(`  ✓ ${name}`)
  } catch (err) {
    failed += 1
    console.error(`  ✗ ${name}\n    ${err.message}`)
  }
}

async function main() {
  console.log('=== MikuMiku 多线路下载服务单元测试 ===')
  const validator = await compileModule('src/services/download/downloadValidator.ts', 'validator.mjs')
  const probeMod = await compileModule('src/services/download/downloadProbe.ts', 'probe.mjs')
  const selector = await compileModule('src/services/download/downloadSelector.ts', 'selector.mjs')

  const OFFICIAL_FULL =
    'https://github.com/EricBerglin/Lite-Music/releases/download/v1.4.0/Lite-Music-v1.4.0-arm64-v8a.apk'
  const OFFICIAL_LITE =
    'https://github.com/EricBerglin/Lite-Music/releases/download/v1.4.0/Lite-Music-v1.4.0-arm64-v8a-lite.apk'

  await test('白名单校验：合法官方链接与镜像链接通过，非法域名/HTTP/错包被拦截', async () => {
    assert.equal(validator.isValidOfficialApkUrl(OFFICIAL_FULL), true)
    assert.equal(validator.isValidOfficialApkUrl(OFFICIAL_LITE), true)
    assert.equal(validator.isValidOfficialApkUrl('http://github.com/EricBerglin/Lite-Music/releases/download/v1.4.0/a.apk'), false)
    assert.equal(validator.isValidOfficialApkUrl('https://github.com/OtherUser/Lite-Music/releases/download/v1.4.0/a.apk'), false)
    assert.equal(validator.isValidMirrorApkUrl(`https://cdn.gh-proxy.org/${OFFICIAL_FULL}`, OFFICIAL_FULL, 'cdn.gh-proxy.org', 'mirror'), true)
    assert.equal(validator.isValidMirrorApkUrl(`https://cdn.gh-proxy.org/${OFFICIAL_LITE}`, OFFICIAL_FULL, 'cdn.gh-proxy.org', 'mirror'), false)
    assert.equal(validator.isValidMirrorApkUrl(`https://evil.example/${OFFICIAL_FULL}`, OFFICIAL_FULL, 'evil.example', 'mirror'), false)
  })

  await test('探针：HTTP 206 + APK 魔数正常返回速度和延迟', async () => {
    let t = 1000
    const fakeFetch = async () => {
      t += 120 // 120ms TTFB
      const chunk = makeApkBytes(131_072)
      let sent = false
      const stream = new ReadableStream(
        {
          pull(controller) {
            if (!sent) {
              sent = true
              t += 64 // 64ms read -> ~2 MB/s
              controller.enqueue(chunk)
            } else {
              controller.close()
            }
          },
        },
        { highWaterMark: 0 },
      )
      return new Response(stream, {
        status: 206,
        headers: { 'content-type': 'application/vnd.android.package-archive' },
      })
    }
    const res = await probeMod.probeDownloadLine(makeLine(), {
      fetchImpl: fakeFetch,
      nowMs: () => t,
      rangeBytes: 131_072,
    })
    assert.equal(res.status, 'ok')
    assert.equal(res.rangeSupported, true)
    assert.equal(res.ttfbMs, 120)
    assert.ok(res.speedBytesPerSec > 1_000_000)
  })

  await test('探针：超时被 AbortController 中止并标记 unavailable', async () => {
    const fakeFetch = (_url, init) =>
      new Promise((_resolve, reject) => {
        init.signal.addEventListener('abort', () => {
          reject(new DOMException('Aborted', 'AbortError'))
        })
      })
    const res = await probeMod.probeDownloadLine(makeLine(), {
      fetchImpl: fakeFetch,
      timeoutMs: 60,
    })
    assert.equal(res.status, 'unavailable')
    assert.ok(res.reason.includes('超时'))
  })

  await test('探针：CORS 拦截（TypeError）标记为 cors_blocked，绝不误判为失效', async () => {
    const fakeFetch = async () => {
      throw new TypeError('Failed to fetch')
    }
    const res = await probeMod.probeDownloadLine(makeLine(), { fetchImpl: fakeFetch })
    assert.equal(res.status, 'cors_blocked')
    assert.equal(res.speedBytesPerSec, null)
    assert.equal(res.ttfbMs, null)
  })

  await test('探针：镜像返回 HTML 错误页被立即拒绝为 unavailable', async () => {
    const fakeFetch = async () =>
      new Response('<html><body>502 Bad Gateway</body></html>', {
        status: 200,
        headers: { 'content-type': 'text/html; charset=utf-8' },
      })
    const res = await probeMod.probeDownloadLine(makeLine(), { fetchImpl: fakeFetch })
    assert.equal(res.status, 'unavailable')
    assert.ok(res.reason.includes('网页或错误内容'))
  })

  await test('探针：HTTP 200 不支持 Range 时读满探测分片即刻取消流，绝不下载完整 APK', async () => {
    let chunksPulled = 0
    let cancelled = false
    let t = 0
    const fakeFetch = async () => {
      t += 80
      const stream = new ReadableStream(
        {
          pull(controller) {
            chunksPulled += 1
            t += 10
            controller.enqueue(makeApkBytes(32_768)) // 32 KB per chunk
          },
          cancel() {
            cancelled = true
          },
        },
        { highWaterMark: 0 },
      )
      return new Response(stream, {
        status: 200,
        headers: { 'content-type': 'application/octet-stream' },
      })
    }
    const res = await probeMod.probeDownloadLine(makeLine(), {
      fetchImpl: fakeFetch,
      nowMs: () => t,
      rangeBytes: 65_536, // should stop after 2 chunks (64 KB)
    })
    assert.equal(res.rangeSupported, false)
    assert.equal(cancelled, true)
    assert.equal(chunksPulled, 2)
    assert.equal(res.status, 'ok')
  })

  await test('评分与选路：新用户无历史数据动态重分配权重，有历史数据纳入 20% 成功率与 10% 稳定性', async () => {
    const probeFast = {
      lineId: 'cdn-gh-proxy',
      status: 'ok',
      ttfbMs: 180,
      speedBytesPerSec: 4 * 1024 * 1024,
      bytesRead: 131_072,
      rangeSupported: true,
      checkedAt: Date.now(),
    }
    const noHistoryScore = selector.scoreDownloadLine(probeFast)
    assert.equal(noHistoryScore.usedHistory, false)
    assert.ok(noHistoryScore.totalScore >= 80)

    const poorHistoryScore = selector.scoreDownloadLine(probeFast, {
      attempts: 10,
      successes: 2,
      failures: 8,
      recentSpeeds: [4_000_000, 100_000, 3_000_000],
      lastUpdatedAt: Date.now(),
    })
    assert.equal(poorHistoryScore.usedHistory, true)
    assert.ok(poorHistoryScore.totalScore < noHistoryScore.totalScore)
  })

  await test('故障隔离与兜底：所有镜像不可用或未校验通过时，智能选择回退至 GitHub 官方源', async () => {
    const edition = {
      id: 'full',
      label: '完整版',
      apkName: 'Lite-Music-v1.4.0-arm64-v8a.apk',
      apkSize: 39_510_969,
      sha256: 'c'.repeat(64),
      officialUrl: OFFICIAL_FULL,
      note: 'full',
    }
    const official = makeLine({
      id: 'github-official',
      name: 'GitHub 官方源',
      kind: 'official',
      host: 'github.com',
      url: OFFICIAL_FULL,
      probeable: false,
      verified: true,
      autoRecommendEligible: true,
    })
    const failedMirror = makeLine({
      id: 'cdn-gh-proxy',
      verified: false,
      autoRecommendEligible: false, // isolated after SHA-256 verification failure!
    })
    const downMirror = makeLine({
      id: 'hk-gh-proxy',
      host: 'hk.gh-proxy.org',
      url: `https://hk.gh-proxy.org/${OFFICIAL_FULL}`,
      verified: true,
      autoRecommendEligible: true,
    })

    const resolved = selector.resolveDownloadTarget({
      edition,
      lines: [official, failedMirror, downMirror],
      probes: {
        'github-official': { lineId: 'github-official', status: 'cors_blocked', ttfbMs: null, speedBytesPerSec: null, bytesRead: 0, rangeSupported: false, checkedAt: Date.now() },
        'cdn-gh-proxy': { lineId: 'cdn-gh-proxy', status: 'ok', ttfbMs: 100, speedBytesPerSec: 9_000_000, bytesRead: 131_072, rangeSupported: true, checkedAt: Date.now() },
        'hk-gh-proxy': { lineId: 'hk-gh-proxy', status: 'unavailable', ttfbMs: null, speedBytesPerSec: null, bytesRead: 0, rangeSupported: false, checkedAt: Date.now() },
      },
      history: {},
      mode: 'auto',
      manualLineId: null,
    })

    assert.equal(resolved.recommendedLineId, 'github-official')
    assert.equal(resolved.target.line.id, 'github-official')
  })

  await test('首屏未测速前：自动模式优先指向已校验的 CDN 加速镜像而非直接跳转 GitHub', async () => {
    const edition = {
      id: 'full',
      label: '完整版',
      apkName: 'Lite-Music-v1.4.0-arm64-v8a.apk',
      apkSize: 39_510_969,
      sha256: 'c'.repeat(64),
      officialUrl: OFFICIAL_FULL,
      note: 'full',
    }
    const official = makeLine({
      id: 'github-official',
      name: 'GitHub 官方源',
      kind: 'official',
      host: 'github.com',
      url: OFFICIAL_FULL,
      probeable: false,
      verified: true,
      autoRecommendEligible: true,
    })
    const cdnMirror = makeLine({
      id: 'cdn-gh-proxy',
      verified: true,
      autoRecommendEligible: true,
    })
    const resolved = selector.resolveDownloadTarget({
      edition,
      lines: [official, cdnMirror],
      probes: {},
      history: {},
      mode: 'auto',
      manualLineId: null,
    })
    assert.equal(resolved.recommendedLineId, 'cdn-gh-proxy')
    assert.equal(resolved.target.line.id, 'cdn-gh-proxy')
  })

  await test('本地缓存：保存/恢复线路偏好，版本升级时自动清空旧探针缓存但保留手动偏好', async () => {
    const map = new Map()
    const storage = {
      getItem: (k) => (map.has(k) ? map.get(k) : null),
      setItem: (k, v) => map.set(k, v),
    }
    const saved = {
      version: 1,
      releaseTag: 'v1.4.0',
      mode: 'manual',
      manualLineId: 'hk-gh-proxy',
      edition: 'lite',
      probesByEdition: {
        lite: {
          'hk-gh-proxy': {
            lineId: 'hk-gh-proxy',
            status: 'ok',
            ttfbMs: 220,
            speedBytesPerSec: 2_000_000,
            bytesRead: 131_072,
            rangeSupported: true,
            checkedAt: Date.now(),
          },
        },
      },
      probesTimestampByEdition: { lite: Date.now() },
      history: {},
    }
    selector.saveDownloadPrefs(saved, storage)

    const sameVer = selector.loadDownloadPrefs('v1.4.0', storage)
    assert.equal(sameVer.mode, 'manual')
    assert.equal(sameVer.manualLineId, 'hk-gh-proxy')
    assert.equal(sameVer.edition, 'lite')
    assert.equal(selector.isProbeCacheFresh(sameVer, 'lite'), true)

    const upgradedVer = selector.loadDownloadPrefs('v1.5.0', storage)
    assert.equal(upgradedVer.mode, 'manual')
    assert.equal(upgradedVer.manualLineId, 'hk-gh-proxy')
    assert.equal(selector.isProbeCacheFresh(upgradedVer, 'lite'), false)
  })

  fs.rmSync(tmpDir, { recursive: true, force: true })
  console.log(`\n单元测试结果：${passed} 项通过，${failed} 项失败`)
  if (failed > 0) process.exit(1)
}

main().catch((err) => {
  fs.rmSync(tmpDir, { recursive: true, force: true })
  console.error(err)
  process.exit(1)
})
