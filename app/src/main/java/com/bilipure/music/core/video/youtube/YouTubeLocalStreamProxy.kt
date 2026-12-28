package com.bilipure.music.core.video.youtube

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Localhost-only (127.0.0.1) bounded Range HTTP streaming proxy for YouTube `googlevideo.com` URLs.
 * - Strictly binds to `127.0.0.1:0` (never exposed to LAN)
 * - 96-bit random hex tokens with 4-hour TTL expiration
 * - Clamps upstream requests to 4MB chunks for video (1.5MB for audio) to avoid 403 throttling
 *   while cutting TCP/HTTPS round-trips by 4x for smooth 1080p/4K playback
 * - Reuses upstream TLS/HTTP2 connections via shared ConnectionPool & 64KB copy buffers
 * - Follows up to 5 upstream redirects internally so custom `User-Agent` is preserved
 * - Cancels upstream OkHttp call immediately when ExoPlayer closes the socket (seek/switch)
 */
object YouTubeLocalStreamProxy {

    private const val VIDEO_CHUNK_SIZE_BYTES: Long = 4L * 1024L * 1024L      // 4 MB bounded window for smooth video
    private const val AUDIO_CHUNK_SIZE_BYTES: Long = 1536L * 1024L           // 1.5 MB bounded window for audio
    private const val STREAM_TTL_MS: Long = 4L * 3600L * 1000L
    private const val MAX_REDIRECTS = 5

    private data class ProxyEntry(
        val url: String,
        val headers: Map<String, String>,
        val mimeType: String,
        val totalSize: Long,
        val chunkSize: Long,
        val expiresAtMs: Long,
    )

    private val entries = ConcurrentHashMap<String, ProxyEntry>()
    private val secureRandom = SecureRandom()
    private val executor = Executors.newCachedThreadPool { r ->
        Thread(r, "yt-loopback-proxy").apply { isDaemon = true }
    }

    val sharedUpstreamClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(16, 3, TimeUnit.MINUTES))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var boundPort: Int = 0

    private val startLock = Any()

    fun registerStream(
        upstreamUrl: String,
        headers: Map<String, String>,
        mimeType: String,
        totalSize: Long,
    ): String {
        val port = ensureStarted()
        pruneExpired()
        val tokenBytes = ByteArray(12)
        secureRandom.nextBytes(tokenBytes)
        val token = tokenBytes.joinToString("") { "%02x".format(it) }
        val cleanMime = mimeType.substringBefore(';').trim().ifBlank { "video/mp4" }
        val chunkSize = if (cleanMime.startsWith("audio/")) AUDIO_CHUNK_SIZE_BYTES else VIDEO_CHUNK_SIZE_BYTES
        entries[token] = ProxyEntry(
            url = upstreamUrl,
            headers = headers,
            mimeType = cleanMime,
            totalSize = totalSize,
            chunkSize = chunkSize,
            expiresAtMs = System.currentTimeMillis() + STREAM_TTL_MS,
        )
        return "http://127.0.0.1:$port/yt-stream/$token"
    }

    private fun pruneExpired() {
        val now = System.currentTimeMillis()
        entries.entries.removeIf { it.value.expiresAtMs <= now }
    }

    private fun ensureStarted(): Int {
        if (boundPort > 0 && serverSocket?.isClosed == false) return boundPort
        synchronized(startLock) {
            if (boundPort > 0 && serverSocket?.isClosed == false) return boundPort
            val ss = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
            serverSocket = ss
            boundPort = ss.localPort
            executor.execute { acceptLoop(ss) }
            return boundPort
        }
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (!ss.isClosed) {
            val client = runCatching { ss.accept() }.getOrNull() ?: continue
            executor.execute { handleClient(client) }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.soTimeout = 20_000
        runCatching {
            socket.tcpNoDelay = true
            socket.sendBufferSize = 256 * 1024
        }
        try {
            val input = BufferedInputStream(socket.getInputStream(), 16 * 1024)
            val output = BufferedOutputStream(socket.getOutputStream(), 64 * 1024)
            val requestLine = readHttpLine(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) {
                writeSimpleResponse(output, 400, "Bad Request")
                return
            }
            val method = parts[0].uppercase()
            val path = parts[1].substringBefore('?')
            var rangeHeader = ""
            while (true) {
                val line = readHttpLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val name = line.substring(0, colon).trim()
                    val value = line.substring(colon + 1).trim()
                    if (name.equals("Range", ignoreCase = true)) {
                        rangeHeader = value
                    }
                }
            }

            if (method != "GET" && method != "HEAD") {
                writeSimpleResponse(output, 405, "Method Not Allowed")
                return
            }

            val tokenMatch = Regex("^/yt-stream/([a-f0-9]{24})$").matchEntire(path)
            if (tokenMatch == null) {
                writeSimpleResponse(output, 404, "Not Found")
                return
            }
            pruneExpired()
            val entry = entries[tokenMatch.groupValues[1]]
            if (entry == null) {
                writeSimpleResponse(output, 404, "Stream Expired")
                return
            }

            val chunkSize = entry.chunkSize
            var start = 0L
            var end = if (entry.totalSize > 0L) {
                min(chunkSize - 1L, entry.totalSize - 1L)
            } else {
                chunkSize - 1L
            }
            if (rangeHeader.isNotBlank()) {
                val rm = Regex("bytes=(\\d+)-(\\d*)").find(rangeHeader)
                if (rm != null) {
                    start = rm.groupValues[1].toLongOrNull() ?: 0L
                    val reqEnd = rm.groupValues[2].toLongOrNull() ?: -1L
                    end = if (reqEnd >= start) {
                        min(reqEnd, start + chunkSize - 1L)
                    } else {
                        start + chunkSize - 1L
                    }
                    if (entry.totalSize > 0L) {
                        if (start >= entry.totalSize) {
                            val hdr = "HTTP/1.1 416 Range Not Satisfiable\r\n" +
                                "Content-Range: bytes */${entry.totalSize}\r\n" +
                                "Content-Length: 0\r\nConnection: close\r\n\r\n"
                            output.write(hdr.toByteArray(Charsets.US_ASCII))
                            output.flush()
                            return
                        }
                        end = min(end, entry.totalSize - 1L)
                    }
                }
            }

            forwardUpstream(
                targetUrl = entry.url,
                baseHeaders = entry.headers,
                mimeType = entry.mimeType,
                start = start,
                end = end,
                totalSize = entry.totalSize,
                isHead = method == "HEAD",
                output = output,
                redirectsLeft = MAX_REDIRECTS,
            )
        } catch (_: Throwable) {
            // Client closed or timed out; ignore cleanly
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun forwardUpstream(
        targetUrl: String,
        baseHeaders: Map<String, String>,
        mimeType: String,
        start: Long,
        end: Long,
        totalSize: Long,
        isHead: Boolean,
        output: BufferedOutputStream,
        redirectsLeft: Int,
    ) {
        val reqBuilder = Request.Builder().url(targetUrl)
        baseHeaders.forEach { (k, v) ->
            if (!k.equals("Range", ignoreCase = true) && !k.equals("Host", ignoreCase = true)) {
                reqBuilder.header(k, v)
            }
        }
        reqBuilder.header("Range", "bytes=$start-$end")
        val call = sharedUpstreamClient.newCall(reqBuilder.build())
        try {
            call.execute().use { resp ->
                val code = resp.code
                val location = resp.header("Location")
                if (code in listOf(301, 302, 303, 307, 308) && !location.isNullOrBlank() && redirectsLeft > 0) {
                    val nextUrl = runCatching { URI(targetUrl).resolve(location).toString() }.getOrDefault(location)
                    forwardUpstream(nextUrl, baseHeaders, mimeType, start, end, totalSize, isHead, output, redirectsLeft - 1)
                    return
                }

                val upstreamContentType = resp.header("Content-Type")?.takeIf { it.isNotBlank() } ?: mimeType
                val upstreamContentRange = resp.header("Content-Range")
                val upstreamContentLength = resp.header("Content-Length")?.toLongOrNull()
                val finalStatus = if (code == 200) 206 else code
                val statusText = when (finalStatus) {
                    206 -> "Partial Content"
                    200 -> "OK"
                    403 -> "Forbidden"
                    404 -> "Not Found"
                    else -> "Upstream Response"
                }

                val computedContentRange = upstreamContentRange ?: if (totalSize > 0L && (code == 200 || code == 206)) {
                    "bytes $start-$end/$totalSize"
                } else null
                val computedLength = upstreamContentLength ?: if (totalSize > 0L && (code == 200 || code == 206)) {
                    (end - start + 1L).coerceAtLeast(0L)
                } else null

                val headerSb = StringBuilder()
                headerSb.append("HTTP/1.1 ").append(finalStatus).append(' ').append(statusText).append("\r\n")
                headerSb.append("Accept-Ranges: bytes\r\n")
                headerSb.append("Content-Type: ").append(upstreamContentType).append("\r\n")
                if (computedContentRange != null) {
                    headerSb.append("Content-Range: ").append(computedContentRange).append("\r\n")
                }
                if (computedLength != null) {
                    headerSb.append("Content-Length: ").append(computedLength).append("\r\n")
                }
                headerSb.append("Connection: close\r\n\r\n")
                output.write(headerSb.toString().toByteArray(Charsets.US_ASCII))
                output.flush()

                if (isHead || finalStatus >= 400) return

                val bodyStream = resp.body?.byteStream() ?: return
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = bodyStream.read(buf)
                    if (read <= 0) break
                    output.write(buf, 0, read)
                }
                output.flush()
            }
        } catch (e: IOException) {
            call.cancel()
            throw e
        }
    }

    private fun readHttpLine(input: BufferedInputStream): String? {
        val baos = ByteArrayOutputStream(128)
        while (true) {
            val b = input.read()
            if (b == -1) return if (baos.size() == 0) null else baos.toString("UTF-8")
            if (b == '\n'.code) {
                val arr = baos.toByteArray()
                val len = if (arr.isNotEmpty() && arr.last() == '\r'.code.toByte()) arr.size - 1 else arr.size
                return String(arr, 0, len, Charsets.UTF_8)
            }
            if (baos.size() < 8192) baos.write(b)
        }
    }

    private fun writeSimpleResponse(output: BufferedOutputStream, code: Int, message: String) {
        val body = message.toByteArray(Charsets.UTF_8)
        val hdr = "HTTP/1.1 $code $message\r\nContent-Type: text/plain\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        output.write(hdr.toByteArray(Charsets.US_ASCII))
        output.write(body)
        output.flush()
    }
}
