import type { DownloadLineDescriptor, ProbeResult } from './downloadTypes'
import { hasApkZipMagic, isLikelyHtmlOrErrorContentType } from './downloadValidator'

export interface ProbeOptions {
  /** Probe chunk size in bytes (64KB–256KB recommended; default 128KB). */
  rangeBytes?: number
  /** Per-line timeout in ms (default 5000ms). */
  timeoutMs?: number
  /** Max concurrent probes (default 3). */
  maxConcurrency?: number
  /** External abort signal (e.g. when user leaves page). */
  signal?: AbortSignal
  /** Injectable fetch for unit testing edge cases (timeout, CORS, HTML error, HTTP 200). */
  fetchImpl?: typeof fetch
  /** Injectable high-res clock for deterministic tests. */
  nowMs?: () => number
}

const DEFAULT_RANGE_BYTES = 131_072 // 128 KB
const DEFAULT_TIMEOUT_MS = 5000
const DEFAULT_MAX_CONCURRENCY = 3
const SLOW_SPEED_THRESHOLD_BPS = 250 * 1024 // < 250 KB/s considered slow
const SLOW_TTFB_THRESHOLD_MS = 2200

/**
 * Probes a single download line using an HTTP Range small-chunk GET request.
 * - Strictly avoids downloading full APKs: cancels ReadableStream as soon as `rangeBytes`
 *   are read (even if the server ignores Range and responds with HTTP 200).
 * - Never uses `mode: 'no-cors'` or fakes speed/latency.
 * - Distinguishes CORS restriction (`cors_blocked`) from confirmed server failure (`unavailable`).
 */
export async function probeDownloadLine(
  line: DownloadLineDescriptor,
  options: ProbeOptions = {},
): Promise<ProbeResult> {
  const rangeBytes = Math.min(262_144, Math.max(65_536, options.rangeBytes ?? DEFAULT_RANGE_BYTES))
  const timeoutMs = options.timeoutMs ?? DEFAULT_TIMEOUT_MS
  const fetchFn = options.fetchImpl ?? globalThis.fetch
  const now = options.nowMs ?? (() => performance.now())
  const checkedAt = Date.now()

  // Known non-CORS endpoints (e.g. GitHub Releases redirecting to release-assets.githubusercontent.com)
  // are reported honestly as CORS-blocked without throwing noisy console errors or faking data.
  if (!line.probeable) {
    return {
      lineId: line.id,
      status: 'cors_blocked',
      ttfbMs: null,
      speedBytesPerSec: null,
      bytesRead: 0,
      rangeSupported: false,
      checkedAt,
      reason: '官方源受浏览器跨域策略限制，无法网页测速，但可直接下载',
    }
  }

  const controller = new AbortController()
  let timedOut = false
  const timeoutId = setTimeout(() => {
    timedOut = true
    controller.abort()
  }, timeoutMs)

  const onParentAbort = () => controller.abort()
  if (options.signal) {
    if (options.signal.aborted) {
      clearTimeout(timeoutId)
      return {
        lineId: line.id,
        status: 'idle',
        ttfbMs: null,
        speedBytesPerSec: null,
        bytesRead: 0,
        rangeSupported: false,
        checkedAt,
        reason: '测速已取消',
      }
    }
    options.signal.addEventListener('abort', onParentAbort, { once: true })
  }

  const startTime = now()
  try {
    const res = await fetchFn(line.url, {
      method: 'GET',
      mode: 'cors',
      credentials: 'omit',
      cache: 'no-store',
      redirect: 'follow',
      headers: {
        Range: `bytes=0-${rangeBytes - 1}`,
      },
      signal: controller.signal,
    })

    const ttfbMs = Math.max(1, Math.round(now() - startTime))

    if (!res.ok && res.status !== 206) {
      await res.body?.cancel().catch(() => {})
      return {
        lineId: line.id,
        status: 'unavailable',
        ttfbMs,
        speedBytesPerSec: null,
        bytesRead: 0,
        rangeSupported: false,
        checkedAt,
        reason: `服务返回 HTTP ${res.status}`,
      }
    }

    const contentType = res.headers.get('content-type')
    if (isLikelyHtmlOrErrorContentType(contentType)) {
      await res.body?.cancel().catch(() => {})
      return {
        lineId: line.id,
        status: 'unavailable',
        ttfbMs,
        speedBytesPerSec: null,
        bytesRead: 0,
        rangeSupported: false,
        checkedAt,
        reason: '返回网页或错误内容而非 APK 文件',
      }
    }

    const rangeSupported = res.status === 206
    const readStart = now()
    let bytesRead = 0
    const magicPrefix = new Uint8Array(4)
    let magicFilled = 0

    if (res.body && typeof res.body.getReader === 'function') {
      const reader = res.body.getReader()
      try {
        while (bytesRead < rangeBytes) {
          const { done, value } = await reader.read()
          if (done || !value) break
          for (let i = 0; i < value.byteLength && magicFilled < 4; i++) {
            magicPrefix[magicFilled++] = value[i]
          }
          bytesRead += value.byteLength
        }
      } finally {
        // Always cancel remaining body so HTTP 200 responses never download the full APK!
        await reader.cancel().catch(() => {})
        if (!rangeSupported && !controller.signal.aborted) {
          controller.abort()
        }
      }
    } else {
      const buf = new Uint8Array(await res.arrayBuffer())
      bytesRead = Math.min(buf.byteLength, rangeBytes)
      magicPrefix.set(buf.subarray(0, Math.min(4, buf.byteLength)))
      magicFilled = Math.min(4, buf.byteLength)
    }

    const readElapsedMs = Math.max(1, now() - readStart)
    if (magicFilled < 4 || !hasApkZipMagic(magicPrefix)) {
      return {
        lineId: line.id,
        status: 'unavailable',
        ttfbMs,
        speedBytesPerSec: null,
        bytesRead,
        rangeSupported,
        checkedAt,
        reason: '响应内容不是合法的 APK 安装包',
      }
    }

    const speedBytesPerSec = Math.round((bytesRead * 1000) / readElapsedMs)
    const isSlow = speedBytesPerSec < SLOW_SPEED_THRESHOLD_BPS || ttfbMs > SLOW_TTFB_THRESHOLD_MS

    return {
      lineId: line.id,
      status: isSlow ? 'slow' : 'ok',
      ttfbMs,
      speedBytesPerSec,
      bytesRead,
      rangeSupported,
      checkedAt,
      reason: rangeSupported ? undefined : '不支持分片，已提前中止大文件读取',
    }
  } catch (err) {
    if (options.signal?.aborted && !timedOut) {
      return {
        lineId: line.id,
        status: 'idle',
        ttfbMs: null,
        speedBytesPerSec: null,
        bytesRead: 0,
        rangeSupported: false,
        checkedAt,
        reason: '测速已取消',
      }
    }
    if (timedOut || (err instanceof DOMException && err.name === 'AbortError')) {
      return {
        lineId: line.id,
        status: 'unavailable',
        ttfbMs: null,
        speedBytesPerSec: null,
        bytesRead: 0,
        rangeSupported: false,
        checkedAt,
        reason: `连接超时（>${Math.round(timeoutMs / 1000)}s）`,
      }
    }
    // Browser CORS failures surface as TypeError('Failed to fetch') / NetworkError without status.
    // Never falsely mark a CORS-blocked line as permanently dead; keep it manually selectable.
    const isCorsOrOpaqueTypeError = err instanceof TypeError
    return {
      lineId: line.id,
      status: isCorsOrOpaqueTypeError ? 'cors_blocked' : 'unavailable',
      ttfbMs: null,
      speedBytesPerSec: null,
      bytesRead: 0,
      rangeSupported: false,
      checkedAt,
      reason: isCorsOrOpaqueTypeError ? '受浏览器跨域或网络限制，无法测速' : '线路探测异常',
    }
  } finally {
    clearTimeout(timeoutId)
    if (options.signal) {
      options.signal.removeEventListener('abort', onParentAbort)
    }
  }
}

/**
 * Probes all provided download lines with bounded concurrency (default 3)
 * and emits per-line progress updates via `onLineUpdate`.
 */
export async function probeDownloadLines(
  lines: DownloadLineDescriptor[],
  options: ProbeOptions & { onLineUpdate?: (result: ProbeResult) => void } = {},
): Promise<Record<string, ProbeResult>> {
  const maxConcurrency = Math.max(1, Math.min(3, options.maxConcurrency ?? DEFAULT_MAX_CONCURRENCY))
  const results: Record<string, ProbeResult> = {}
  const queue = [...lines]

  async function worker() {
    while (queue.length > 0) {
      if (options.signal?.aborted) break
      const line = queue.shift()
      if (!line) break
      const result = await probeDownloadLine(line, options)
      results[line.id] = result
      options.onLineUpdate?.(result)
    }
  }

  const workers = Array.from({ length: Math.min(maxConcurrency, lines.length) }, () => worker())
  await Promise.all(workers)
  return results
}
