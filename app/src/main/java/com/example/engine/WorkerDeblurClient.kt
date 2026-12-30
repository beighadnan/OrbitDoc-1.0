package com.example.engine

import android.graphics.Bitmap
import android.util.Base64
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min
import kotlin.random.Random

/**
 * Snapshot of edge worker resilience metrics surfaced in Settings -> Backend Scale & Health.
 */
data class WorkerHealthSnapshot(
    val circuitState: String,
    val cacheHits: Int,
    val totalRequests: Int,
    val consecutiveFailures: Int,
    val retryPolicy: String = "3x exp-backoff + jitter (Retry-After)"
)

/**
 * High-concurrency client for the user's optional Cloudflare Worker deblur edge proxy.
 * Hardened for 1 lakh+ (100,000+) user fleets:
 * - Pooled HTTP/2 keep-alive connections & bounded dispatcher concurrency
 * - Exponential backoff with full jitter on 429/502/503/504 (+ Retry-After header support)
 * - Client-side circuit breaker to prevent thundering-herd retries during upstream degradation
 * - SHA-256 LRU cache to eliminate duplicate uploads of identical images
 */
object WorkerDeblurClient {

    private const val MAX_ATTEMPTS = 3
    private const val BASE_BACKOFF_MS = 400L
    private const val MAX_BACKOFF_MS = 8_000L
    private const val CIRCUIT_FAILURE_THRESHOLD = 4
    private const val CIRCUIT_OPEN_DURATION_MS = 30_000L
    private const val MAX_PAYLOAD_BYTES = 240L * 1024L

    private val consecutiveFailures = AtomicInteger(0)
    private val circuitOpenUntilMs = AtomicLong(0L)
    private val cacheHits = AtomicInteger(0)
    private val totalRequests = AtomicInteger(0)

    // Store compact JPEG bytes (max ~8 MB cached) keyed by SHA-256 of upload bytes
    private val resultCache = object : LruCache<String, ByteArray>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size
    }

    private val client by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 32
            maxRequestsPerHost = 12
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun healthSnapshot(): WorkerHealthSnapshot {
        val now = System.currentTimeMillis()
        val openUntil = circuitOpenUntilMs.get()
        val state = when {
            openUntil > now -> "OPEN (${((openUntil - now) / 1000L).coerceAtLeast(1L)}s cooldown)"
            consecutiveFailures.get() > 0 -> "HALF-OPEN"
            else -> "CLOSED (Healthy)"
        }
        return WorkerHealthSnapshot(
            circuitState = state,
            cacheHits = cacheHits.get(),
            totalRequests = totalRequests.get(),
            consecutiveFailures = consecutiveFailures.get()
        )
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return buildString(digest.size * 2) {
            for (b in digest) append("%02x".format(b))
        }
    }

    private fun parseRetryAfterMs(header: String?): Long? {
        val seconds = header?.trim()?.toLongOrNull() ?: return null
        return (seconds * 1000L).coerceIn(200L, MAX_BACKOFF_MS)
    }

    private fun recordFailure() {
        val count = consecutiveFailures.incrementAndGet()
        if (count >= CIRCUIT_FAILURE_THRESHOLD) {
            circuitOpenUntilMs.set(System.currentTimeMillis() + CIRCUIT_OPEN_DURATION_MS)
        }
    }

    private fun recordSuccess() {
        consecutiveFailures.set(0)
        circuitOpenUntilMs.set(0L)
    }

    suspend fun deblurViaWorker(workerUrl: String, bitmap: Bitmap): Result<Bitmap> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = workerUrl.trim()
                require(url.isNotEmpty() && !url.contains("YOUR-WORKER-SUBDOMAIN")) {
                    "Add your deployed Cloudflare Worker URL in Me → Deblur Worker Setup first."
                }
                require(url.startsWith("https://")) {
                    "Worker URL must start with https://"
                }

                val now = System.currentTimeMillis()
                val openUntil = circuitOpenUntilMs.get()
                if (openUntil > now) {
                    val waitSec = ((openUntil - now) / 1000L).coerceAtLeast(1L)
                    error("Edge worker cooling down after transient errors. Retry in ${waitSec}s or use offline Sharpen.")
                }

                totalRequests.incrementAndGet()

                // Compact before hashing & uploading
                val compact = ImageEngine.compressToTargetBytes(bitmap, MAX_PAYLOAD_BYTES)
                val cacheKey = sha256Hex(compact.bytes)
                resultCache.get(cacheKey)?.let { cachedBytes ->
                    cacheHits.incrementAndGet()
                    return@runCatching ImageEngine.decodeBytes(cachedBytes)
                }

                val b64 = Base64.encodeToString(compact.bytes, Base64.NO_WRAP)
                val payload = JSONObject().apply {
                    put("image", "data:image/jpeg;base64,$b64")
                    put("scale", 2)
                    put("face_enhance", false)
                }.toString()

                var lastError: Throwable? = null
                var outputUrl: String? = null

                for (attempt in 0 until MAX_ATTEMPTS) {
                    try {
                        val req = Request.Builder()
                            .url(url)
                            .header("X-OrbitScan-Hash", cacheKey.take(16))
                            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                            .build()

                        val (code, body, retryAfter) = client.newCall(req).execute().use { resp ->
                            Triple(
                                resp.code,
                                resp.body?.string().orEmpty(),
                                parseRetryAfterMs(resp.header("Retry-After"))
                            )
                        }

                        if (code in 200..299) {
                            val json = JSONObject(body)
                            val candidate = json.optString("outputUrl")
                                .takeIf { it.startsWith("https://") }
                                ?: error("Worker response missing valid https outputUrl")
                            outputUrl = candidate
                            recordSuccess()
                            break
                        }

                        val retryable = code == 429 || code == 502 || code == 503 || code == 504
                        lastError = IllegalStateException("Worker returned HTTP $code: ${body.take(120)}")
                        recordFailure()
                        if (!retryable || attempt == MAX_ATTEMPTS - 1) throw lastError

                        val exp = min(MAX_BACKOFF_MS, BASE_BACKOFF_MS shl attempt)
                        val backoff = retryAfter ?: Random.nextLong(BASE_BACKOFF_MS / 2, exp.coerceAtLeast(BASE_BACKOFF_MS))
                        delay(backoff)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        lastError = e
                        recordFailure()
                        if (attempt == MAX_ATTEMPTS - 1) throw e
                        val exp = min(MAX_BACKOFF_MS, BASE_BACKOFF_MS shl attempt)
                        delay(Random.nextLong(BASE_BACKOFF_MS / 2, exp.coerceAtLeast(BASE_BACKOFF_MS)))
                    }
                }

                val finalUrl = outputUrl ?: throw (lastError ?: IllegalStateException("Worker request failed"))
                val imgReq = Request.Builder().url(finalUrl).get().build()
                val enhancedBytes = client.newCall(imgReq).execute().use { resp ->
                    if (!resp.isSuccessful) error("Failed to download enhanced image (${resp.code})")
                    resp.body?.bytes() ?: error("Empty image response")
                }

                if (enhancedBytes.size <= 4 * 1024 * 1024) {
                    resultCache.put(cacheKey, enhancedBytes)
                }
                ImageEngine.decodeBytes(enhancedBytes)
            }
        }
}
