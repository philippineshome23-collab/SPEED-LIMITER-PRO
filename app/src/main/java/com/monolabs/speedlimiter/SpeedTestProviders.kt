package com.monolabs.speedlimiter

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.Buffer
import okio.BufferedSink
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToLong

internal enum class SpeedTestProvider(val label: String, val description: String) {
    CLOUDFLARE("Cloudflare", "Cloudflare speed.cloudflare.com endpoints"),
    MLAB("M-Lab", "M-Lab NDT7 nearest-server test"),
    LIBRESPEED("LibreSpeed", "Choose the fastest responding public LibreSpeed server"),
}

internal data class MlabSpeedTestResult(
    val pingMs: Long?,
    val downloadMbps: Double?,
    val uploadMbps: Double?,
    val serverLabel: String,
)

internal data class LibreSpeedResult(
    val pingMs: Long?,
    val jitterMs: Long?,
    val downloadMbps: Double?,
    val uploadMbps: Double?,
    val serverLabel: String,
)

internal data class LibreSpeedServer(
    val name: String,
    val server: String,
    val pingUrl: String,
    val downloadUrl: String,
    val uploadUrl: String,
)

internal fun speedMbpsFromBytes(bytes: Long, durationNanos: Long): Double? {
    if (bytes <= 0L || durationNanos <= 0L) return null
    return bytes * 8.0 / (durationNanos / 1_000_000_000.0) / 1_000_000.0
}

internal fun parseLibreSpeedServers(json: String): List<LibreSpeedServer> {
    val entries = JSONArray(json)
    return buildList {
        for (index in 0 until entries.length()) {
            val item = entries.optJSONObject(index) ?: continue
            val server = item.optString("server").takeIf(String::isNotBlank) ?: continue
            val ping = item.optString("pingURL").takeIf(String::isNotBlank) ?: continue
            val download = item.optString("dlURL").takeIf(String::isNotBlank) ?: continue
            val upload = item.optString("ulURL").takeIf(String::isNotBlank) ?: continue
            add(
                LibreSpeedServer(
                    name = item.optString("name").ifBlank { "LibreSpeed server ${item.optInt("id", index)}" },
                    server = server,
                    pingUrl = ping,
                    downloadUrl = download,
                    uploadUrl = upload,
                ),
            )
        }
    }
}

private val providerHttpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(10, TimeUnit.SECONDS)
    .writeTimeout(15, TimeUnit.SECONDS)
    .build()

private const val MLAB_LOCATE_URL =
    "https://locate.measurementlab.net/v2/nearest/ndt/ndt7?client_name=MONOLABS&client_version=1.0"
private const val MLAB_SUBPROTOCOL = "net.measurementlab.ndt.v7"
internal const val MLAB_DATA_POLICY_URL = "https://www.measurementlab.net/privacy/"
private const val MLAB_TEST_TIMEOUT_MS = 15_000L
private const val LIBRESPEED_SERVERS_URL = "https://librespeed.org/backend-servers/servers.php"
private const val LIBRESPEED_DOWNLOAD_BYTES = 10L * 1024L * 1024L
private const val LIBRESPEED_MAX_DOWNLOAD_MS = 18_000L

private data class MlabEndpoints(
    val hostname: String,
    val serverLabel: String,
    val downloadUrl: String,
    val uploadUrl: String,
)

internal suspend fun runMlabNdt7Test(
    onPhase: (String) -> Unit,
    onProgress: (Double) -> Unit,
): MlabSpeedTestResult = withContext(Dispatchers.IO) {
    onPhase("DISCOVERING M-LAB")
    val endpoints = discoverMlabEndpoints()
    val ping = measureTcpPingMs(endpoints.hostname)
    onPhase("DOWNLOAD")
    val download = runNdt7SocketTest(endpoints.downloadUrl, isUpload = false, onProgress = onProgress)
    onPhase("UPLOAD")
    val upload = runNdt7SocketTest(endpoints.uploadUrl, isUpload = true, onProgress = onProgress)
    MlabSpeedTestResult(ping, download, upload, endpoints.serverLabel)
}

private fun discoverMlabEndpoints(): MlabEndpoints {
    val request = Request.Builder()
        .url(MLAB_LOCATE_URL)
        .header("User-Agent", "MONOLABS-Speed-Limiter/1.0")
        .build()
    val call = providerHttpClient.newCall(request)
    call.timeout().timeout(10, TimeUnit.SECONDS)
    val jsonText = call.execute().use { response ->
        if (!response.isSuccessful) throw IOException("M-Lab server discovery failed (${response.code}).")
        response.body?.string() ?: throw IOException("M-Lab returned an empty server list.")
    }
    val results = JSONObject(jsonText).optJSONArray("results")
        ?: throw IOException("M-Lab returned an invalid server list.")
    if (results.length() == 0) throw IOException("M-Lab did not return a nearby test server.")
    val first = results.getJSONObject(0)
    val urls = first.optJSONObject("urls") ?: throw IOException("M-Lab server URLs are missing.")
    val download = urls.optString("wss:///ndt/v7/download")
    val upload = urls.optString("wss:///ndt/v7/upload")
    if (!download.startsWith("wss://") || !upload.startsWith("wss://")) {
        throw IOException("M-Lab did not return secure NDT7 WebSocket URLs.")
    }
    val location = first.optJSONObject("location") ?: JSONObject()
    val city = location.optString("city")
    val country = location.optString("country")
    val serverLabel = listOf(city, country).filter(String::isNotBlank).joinToString(", ")
        .ifBlank { first.optString("machine").ifBlank { "Nearby M-Lab server" } }
    val hostname = first.optString("hostname").ifBlank { first.optString("machine") }
        .substringBefore(':')
    if (hostname.isBlank()) throw IOException("M-Lab server hostname is missing.")
    return MlabEndpoints(
        hostname = hostname,
        serverLabel = serverLabel,
        downloadUrl = addMlabClientMetadata(download),
        uploadUrl = addMlabClientMetadata(upload),
    )
}

private fun addMlabClientMetadata(url: String): String =
    url.toHttpUrl().newBuilder()
        .addQueryParameter("client_name", "MONOLABS")
        .addQueryParameter("client_version", "1.0")
        .build()
        .toString()

private suspend fun runNdt7SocketTest(
    url: String,
    isUpload: Boolean,
    onProgress: (Double) -> Unit,
): Double? = withTimeoutOrNull(MLAB_TEST_TIMEOUT_MS) {
    suspendCancellableCoroutine { continuation ->
        val startedAt = AtomicLong(0L)
        val receivedBytes = AtomicLong(0L)
        val sentBytes = AtomicLong(0L)
        val serverRateMbps = AtomicReference<Double?>(null)
        val lastProgressAt = AtomicLong(0L)
        val socketRef = AtomicReference<WebSocket?>(null)
        val senderJob = AtomicReference<Job?>(null)
        val finished = AtomicBoolean(false)

        fun publishRate(force: Boolean = false) {
            val start = startedAt.get()
            if (start == 0L) return
            val now = System.nanoTime()
            val previous = lastProgressAt.get()
            if (!force && now - previous < 250_000_000L) return
            lastProgressAt.set(now)
            val bytes = if (isUpload) {
                val queued = socketRef.get()?.queueSize() ?: 0L
                maxOf(0L, sentBytes.get() - queued)
            } else {
                receivedBytes.get()
            }
            val localRate = speedMbpsFromBytes(bytes, now - start)
            val rate = if (isUpload) serverRateMbps.get() ?: localRate else localRate
            if (rate != null && rate.isFinite() && rate > 0.0) onProgress(rate)
        }

        fun finish() {
            if (!finished.compareAndSet(false, true)) return
            senderJob.get()?.cancel()
            val start = startedAt.get()
            val elapsed = if (start == 0L) 0L else System.nanoTime() - start
            val bytes = if (isUpload) {
                val queued = socketRef.get()?.queueSize() ?: 0L
                maxOf(0L, sentBytes.get() - queued)
            } else {
                receivedBytes.get()
            }
            val measured = serverRateMbps.get() ?: speedMbpsFromBytes(bytes, elapsed)
            if (continuation.isActive) {
                runCatching { continuation.resume(measured?.takeIf { it.isFinite() && it > 0.0 }) }
            }
        }

        val request = Request.Builder()
            .url(url)
            .header("Sec-WebSocket-Protocol", MLAB_SUBPROTOCOL)
            .header("User-Agent", "MONOLABS-Speed-Limiter/1.0 (M-Lab NDT7 client)")
            .build()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                socketRef.set(webSocket)
                if (response.header("Sec-WebSocket-Protocol") != MLAB_SUBPROTOCOL) {
                    webSocket.cancel()
                    finish()
                    return
                }
                startedAt.set(System.nanoTime())
                if (!isUpload) return
                senderJob.set(CoroutineScope(continuation.context + Dispatchers.IO).launch {
                    val random = SecureRandom()
                    var messageSize = 8 * 1024
                    var lastSample = System.nanoTime()
                    while (kotlinx.coroutines.currentCoroutineContext().isActive &&
                        !finished.get() && System.nanoTime() - startedAt.get() < 10_000_000_000L
                    ) {
                        val socket = socketRef.get() ?: break
                        val desiredBuffered = (messageSize.toLong() * 7L).coerceAtMost(7L * 1024L * 1024L)
                        if (socket.queueSize() < desiredBuffered) {
                            val data = ByteArray(messageSize)
                            random.nextBytes(data)
                            if (!socket.send(ByteString.of(*data))) break
                            sentBytes.addAndGet(messageSize.toLong())
                            val actuallyQueued = maxOf(0L, sentBytes.get() - socket.queueSize())
                            if (actuallyQueued > messageSize * 16L && messageSize < 1024 * 1024) {
                                messageSize = (messageSize * 2).coerceAtMost(1024 * 1024)
                            }
                        }
                        val now = System.nanoTime()
                        if (now - lastSample >= 250_000_000L) {
                            publishRate(force = true)
                            lastSample = now
                        }
                        delay(1)
                    }
                    socketRef.get()?.close(1000, "NDT7 upload complete")
                })
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                if (!isUpload) {
                    receivedBytes.addAndGet(bytes.size.toLong())
                    publishRate()
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val root = runCatching { JSONObject(text) }.getOrNull() ?: return
                val appInfo = root.optJSONObject("AppInfo")
                val tcpInfo = root.optJSONObject("TCPInfo")
                val count = appInfo?.optLong("NumBytes", 0L)?.takeIf { it > 0L }
                    ?: tcpInfo?.optLong(if (isUpload) "BytesReceived" else "BytesSent", 0L)?.takeIf { it > 0L }
                val elapsedMicros = appInfo?.optLong("ElapsedTime", 0L)?.takeIf { it > 0L }
                    ?: tcpInfo?.optLong("ElapsedTime", 0L)?.takeIf { it > 0L }
                if (isUpload && count != null && elapsedMicros != null) {
                    val rate = count * 8.0 / elapsedMicros.toDouble()
                    if (rate.isFinite() && rate > 0.0) serverRateMbps.set(rate)
                }
                publishRate()
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = finish()

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = finish()
        }
        val webSocket = providerHttpClient.newWebSocket(request, listener)
        socketRef.compareAndSet(null, webSocket)
        continuation.invokeOnCancellation {
            senderJob.get()?.cancel()
            socketRef.get()?.cancel()
        }
    }
}

private fun measureTcpPingMs(hostname: String): Long? {
    val samples = buildList {
        repeat(3) {
            val started = System.nanoTime()
            try {
                Socket().use { it.connect(InetSocketAddress(hostname, 443), 1_800) }
                add((System.nanoTime() - started) / 1_000_000L)
            } catch (_: IOException) {
                // Retain successful samples; a blocked sample does not fail the bandwidth test.
            }
        }
    }
    return samples.takeIf { it.isNotEmpty() }?.average()?.roundToLong()
}

internal suspend fun runLibreSpeedTest(
    onPhase: (String) -> Unit,
    onProgress: (Double) -> Unit,
): LibreSpeedResult = withContext(Dispatchers.IO) {
    onPhase("FINDING NEAREST SERVER")
    val serverListJson = executeTextGet(LIBRESPEED_SERVERS_URL, timeoutMs = 12_000)
    val servers = parseLibreSpeedServers(serverListJson)
    if (servers.isEmpty()) throw IOException("LibreSpeed did not return any usable test servers.")
    val server = findFastestLibreSpeedServer(servers)

    onPhase("PING / JITTER")
    val pingSamples = buildList {
        repeat(5) { pingLibreSpeedOnce(server)?.let(::add) }
    }
    val ping = pingSamples.takeIf { it.isNotEmpty() }?.average()?.roundToLong()
    val jitter = pingSamples.zipWithNext { left, right -> abs(right - left).toDouble() }
        .takeIf { it.isNotEmpty() }?.average()?.roundToLong()

    onPhase("DOWNLOAD")
    val download = measureLibreSpeedDownload(server, onProgress)
    onPhase("UPLOAD")
    val upload = measureLibreSpeedUpload(server, onProgress)
    LibreSpeedResult(ping, jitter, download, upload, server.name)
}

private suspend fun findFastestLibreSpeedServer(servers: List<LibreSpeedServer>): LibreSpeedServer = coroutineScope {
    val semaphore = Semaphore(6)
    val measured = servers.map { server ->
        async(Dispatchers.IO) {
            semaphore.withPermit { server to pingLibreSpeedOnce(server, timeoutMs = 2_500) }
        }
    }.awaitAll()
    measured.filter { it.second != null }.minByOrNull { it.second!! }?.first
        ?: throw IOException("No LibreSpeed server responded to the ping check.")
}

private fun pingLibreSpeedOnce(server: LibreSpeedServer, timeoutMs: Long = 4_000): Long? {
    val request = Request.Builder()
        .url(buildLibreSpeedEndpoint(server.server, server.pingUrl).newBuilder()
            .addQueryParameter("monolabs_ping", System.nanoTime().toString())
            .build())
        .header("Cache-Control", "no-cache")
        .get()
        .build()
    val call = providerHttpClient.newCall(request)
    call.timeout().timeout(timeoutMs, TimeUnit.MILLISECONDS)
    val started = System.nanoTime()
    return runCatching {
        call.execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.close()
            ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
        }
    }.getOrNull()
}

private suspend fun measureLibreSpeedDownload(
    server: LibreSpeedServer,
    onProgress: (Double) -> Unit,
): Double? = withContext(Dispatchers.IO) {
    val url = buildLibreSpeedEndpoint(server.server, server.downloadUrl)
        .newBuilder()
        .addQueryParameter("ckSize", "10")
        .addQueryParameter("monolabs_cache", System.nanoTime().toString())
        .build()
    val request = Request.Builder().url(url).header("Cache-Control", "no-cache").get().build()
    val call = providerHttpClient.newCall(request)
    call.timeout().timeout(LIBRESPEED_MAX_DOWNLOAD_MS + 5_000L, TimeUnit.MILLISECONDS)
    val started = System.nanoTime()
    var bytes = 0L
    try {
        call.execute().use { response ->
            if (!response.isSuccessful) throw IOException("LibreSpeed download failed (${response.code}).")
            val source = response.body?.source() ?: throw IOException("LibreSpeed download was empty.")
            val buffer = Buffer()
            var lastUpdate = started
            while (System.nanoTime() - started < LIBRESPEED_MAX_DOWNLOAD_MS * 1_000_000L) {
                val count = source.read(buffer, 64L * 1024L)
                if (count < 0L) break
                bytes += count
                buffer.clear()
                val now = System.nanoTime()
                if (now - lastUpdate >= 250_000_000L) {
                    speedMbpsFromBytes(bytes, now - started)?.let(onProgress)
                    lastUpdate = now
                }
            }
        }
    } catch (failure: IOException) {
        if (bytes < 128L * 1024L) throw failure
    }
    speedMbpsFromBytes(bytes, System.nanoTime() - started)?.also(onProgress)
}

private suspend fun measureLibreSpeedUpload(
    server: LibreSpeedServer,
    onProgress: (Double) -> Unit,
): Double? = withContext(Dispatchers.IO) {
    val startedAt = System.nanoTime()
    val sentBytes = AtomicLong(0L)
    val random = SecureRandom()
    val chunk = ByteArray(64 * 1024).also(random::nextBytes)
    val body = object : okhttp3.RequestBody() {
        override fun contentType() = "application/octet-stream".toMediaType()

        override fun contentLength() = LIBRESPEED_DOWNLOAD_BYTES

        override fun writeTo(sink: BufferedSink) {
            var lastUpdate = System.nanoTime()
            while (sentBytes.get() < LIBRESPEED_DOWNLOAD_BYTES) {
                val remaining = LIBRESPEED_DOWNLOAD_BYTES - sentBytes.get()
                val count = minOf(chunk.size.toLong(), remaining).toInt()
                sink.write(chunk, 0, count)
                val total = sentBytes.addAndGet(count.toLong())
                val now = System.nanoTime()
                if (now - lastUpdate >= 250_000_000L) {
                    speedMbpsFromBytes(total, now - startedAt)?.let(onProgress)
                    lastUpdate = now
                }
            }
        }
    }
    val request = Request.Builder()
        .url(buildLibreSpeedEndpoint(server.server, server.uploadUrl))
        .header("Cache-Control", "no-store")
        .post(body)
        .build()
    val call = providerHttpClient.newCall(request)
    call.timeout().timeout(45, TimeUnit.SECONDS)
    try {
        call.execute().use { response ->
            if (!response.isSuccessful) throw IOException("LibreSpeed upload failed (${response.code}).")
        }
    } catch (failure: IOException) {
        if (sentBytes.get() < 128L * 1024L) throw failure
    }
    speedMbpsFromBytes(sentBytes.get(), System.nanoTime() - startedAt)?.also(onProgress)
}

private fun buildLibreSpeedEndpoint(server: String, endpoint: String): HttpUrl {
    val base = server.toHttpUrl()
    return base.newBuilder()
        .addPathSegments(endpoint.trimStart('/'))
        .build()
}

private fun executeTextGet(url: String, timeoutMs: Long): String {
    val request = Request.Builder().url(url).header("Cache-Control", "no-cache").get().build()
    val call = providerHttpClient.newCall(request)
    call.timeout().timeout(timeoutMs, TimeUnit.MILLISECONDS)
    return call.execute().use { response ->
        if (!response.isSuccessful) throw IOException("Server list request failed (${response.code}).")
        response.body?.string() ?: throw IOException("Server list response was empty.")
    }
}
