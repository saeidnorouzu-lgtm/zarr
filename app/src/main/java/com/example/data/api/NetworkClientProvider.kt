package com.example.data.api

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * لایه متمرکز مدیریت کلاینت‌های شبکه، ConnectionPool و Dispatcher مشترک (PERF-13)
 * به همراه کنترل هم‌زمانی Single-Flight، پشتیبانی از HTTP 304 (ETag/If-Modified-Since)
 * و مدیریت پس‌نشینی (Backoff) برای خطاهای 429 / 5xx.
 *
 * اصول امنیتی و پایداری:
 * - تمام کلاینت‌های برنامه از یک ConnectionPool و یک Dispatcher مشترک استفاده می‌کنند
 *   و با newBuilder() از کلاینت پایه مشتق می‌شوند.
 * - هیچ هدر احراز هویت (Authorization)، کوکی یا توکن بین سرویس‌های مختلف به اشتراک گذاشته نمی‌شود.
 * - کش شرطی HTTP 304 هرگز برای جعل وضعیت LIVE قیمت بازار استفاده نمی‌شود.
 */
object NetworkClientProvider {

    private const val TAG = "NetworkClientProvider"

    private const val MAX_IDLE_CONNECTIONS = 8
    private const val KEEP_ALIVE_MINUTES = 5L
    private const val MAX_REQUESTS = 32
    private const val MAX_REQUESTS_PER_HOST = 6

    private const val MAX_CONDITIONAL_CACHE_ENTRIES = 32
    private const val MAX_CONDITIONAL_BODY_BYTES = 512 * 1024 // 512 KB
    private const val MAX_RETRY_AFTER_MS = 60_000L

    /**
     * تنها ConnectionPool مشترک در کل اپلیکیشن
     */
    val sharedConnectionPool: ConnectionPool = ConnectionPool(
        maxIdleConnections = MAX_IDLE_CONNECTIONS,
        keepAliveDuration = KEEP_ALIVE_MINUTES,
        timeUnit = TimeUnit.MINUTES
    )

    /**
     * تنها Dispatcher مشترک با سقف هم‌زمانی برای جلوگیری از اشباع سوکت و رشته
     */
    val sharedDispatcher: Dispatcher = Dispatcher().apply {
        maxRequests = MAX_REQUESTS
        maxRequestsPerHost = MAX_REQUESTS_PER_HOST
    }

    /**
     * کلاینت پایه مشترک — بدون کوکی مشترک و بدون Interceptor احراز هویت سراسری
     */
    val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(sharedConnectionPool)
        .dispatcher(sharedDispatcher)
        .cookieJar(CookieJar.NO_COOKIES)
        .retryOnConnectionFailure(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    /**
     * کلاینت HTTP/1.1 استاندارد (GoldChartApiClient)
     */
    val http1MarketClient: OkHttpClient by lazy {
        deriveClient(
            connectTimeoutSec = 10,
            readTimeoutSec = 10,
            writeTimeoutSec = 10,
            http1Only = true
        )
    }

    /**
     * کلاینت HTTP/1.1 سریع با CallTimeout محدود (برای ویجت‌ها و درخواست‌های سریع)
     */
    val fastHttp1MarketClient: OkHttpClient by lazy {
        deriveClient(
            connectTimeoutSec = 6,
            readTimeoutSec = 6,
            writeTimeoutSec = 6,
            callTimeoutMs = 7_500L,
            http1Only = true
        )
    }

    /**
     * کلاینت HTTP/1.1 اختصاصی اخبار (پایداری در برابر LiteSpeed HTTP/2)
     */
    val newsClient: OkHttpClient by lazy {
        deriveClient(
            connectTimeoutSec = 25,
            readTimeoutSec = 30,
            writeTimeoutSec = 25,
            http1Only = true
        )
    }

    /**
     * کلاینت تقویم اقتصادی (دریافت معمولی)
     */
    val calendarClient: OkHttpClient by lazy {
        deriveClient(
            connectTimeoutSec = 15,
            readTimeoutSec = 20,
            writeTimeoutSec = 15,
            http1Only = false
        )
    }

    /**
     * کلاینت پس‌زمینه تقویم اقتصادی با زمان انتظار بیشتر
     */
    val calendarBackgroundClient: OkHttpClient by lazy {
        deriveClient(
            connectTimeoutSec = 20,
            readTimeoutSec = 60,
            writeTimeoutSec = 20,
            callTimeoutMs = 75_000L,
            http1Only = false
        )
    }

    /**
     * کلاینت عمومی با مهلت ۱۰ ثانیه (تبلیغات و بررسی نسخه برنامه)
     */
    val shortTimeoutClient: OkHttpClient by lazy {
        deriveClient(
            connectTimeoutSec = 10,
            readTimeoutSec = 10,
            writeTimeoutSec = 10,
            http1Only = false,
            followRedirects = true
        )
    }

    /**
     * کلاینت استاندارد ۱۵/۲۰ ثانیه (TradingView، ترجمه، پیش‌بینی)
     */
    val standardClient: OkHttpClient by lazy {
        deriveClient(
            connectTimeoutSec = 15,
            readTimeoutSec = 20,
            writeTimeoutSec = 15,
            http1Only = false
        )
    }

    /**
     * کلاینت ایزوله برای احراز هویت کافه‌بازار (OAuth) — بدون کوکی و بدون کش مشترک
     */
    val bazaarAuthClient: OkHttpClient by lazy {
        deriveClient(
            connectTimeoutSec = 10,
            readTimeoutSec = 10,
            writeTimeoutSec = 10,
            http1Only = false,
            followRedirects = false
        )
    }

    /**
     * کلاینت ایزوله برای چت (ChatApiClient) — بدون اشتراک توکن با سایر سرویس‌ها
     */
    val chatIsolatedClient: OkHttpClient by lazy {
        deriveClient(
            connectTimeoutSec = 25,
            readTimeoutSec = 25,
            writeTimeoutSec = 25,
            http1Only = true
        )
    }

    /**
     * کلاینت ایزوله برای پشتیبان‌گیری ابری دارایی‌های زرافزار (ZarAfzarAssetsApiClient)
     */
    val assetsIsolatedClient: OkHttpClient by lazy {
        deriveClient(
            connectTimeoutSec = 25,
            readTimeoutSec = 30,
            writeTimeoutSec = 25,
            http1Only = true
        )
    }

    /**
     * کلاینت اشتراکی برای بارگذاری تصاویر Coil بدون ساخت ConnectionPool جداگانه
     */
    val imageClient: OkHttpClient by lazy {
        deriveClient(
            connectTimeoutSec = 15,
            readTimeoutSec = 20,
            writeTimeoutSec = 15,
            http1Only = false
        )
    }

    private fun deriveClient(
        connectTimeoutSec: Long,
        readTimeoutSec: Long,
        writeTimeoutSec: Long,
        callTimeoutMs: Long = 0L,
        http1Only: Boolean = false,
        followRedirects: Boolean = true
    ): OkHttpClient {
        val builder = baseClient.newBuilder()
            .cookieJar(CookieJar.NO_COOKIES)
            .connectTimeout(connectTimeoutSec, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
            .writeTimeout(writeTimeoutSec, TimeUnit.SECONDS)
            .followRedirects(followRedirects)
            .retryOnConnectionFailure(true)

        if (callTimeoutMs > 0L) {
            builder.callTimeout(callTimeoutMs, TimeUnit.MILLISECONDS)
        }
        if (http1Only) {
            builder.protocols(listOf(Protocol.HTTP_1_1))
        }
        return builder.build()
    }

    // ==================== مدیریت Backoff برای HTTP 429 و 5xx ====================

    private val endpointCooldownUntilMs = ConcurrentHashMap<String, Long>()
    private val consecutive5xxCount = ConcurrentHashMap<String, AtomicInteger>()

    @Volatile
    internal var clockMsProvider: () -> Long = { System.currentTimeMillis() }

    /**
     * بررسی اینکه آیا برای یک کلید سرویس (مثلاً "gold_chart" یا host) پنجره انتظار فعال است یا خیر
     */
    fun getRemainingCooldownMs(bucketKey: String): Long {
        val until = endpointCooldownUntilMs[bucketKey] ?: return 0L
        val remaining = until - clockMsProvider()
        return if (remaining > 0L) remaining else 0L
    }

    /**
     * ثبت پاسخ موفق و صفر کردن شمارنده خطاهای متوالی 5xx
     */
    fun recordSuccess(bucketKey: String) {
        endpointCooldownUntilMs.remove(bucketKey)
        consecutive5xxCount.remove(bucketKey)
    }

    /**
     * ثبت پاسخ HTTP 429 با احترام به هدر Retry-After (در صورت وجود) یا Backoff پیش‌فرض
     */
    fun recordRateLimited(bucketKey: String, retryAfterHeader: String?): Long {
        val parsedMs = parseRetryAfterMs(retryAfterHeader)
        val cooldownMs = (parsedMs ?: 15_000L).coerceIn(100L, MAX_RETRY_AFTER_MS)
        val until = clockMsProvider() + cooldownMs
        endpointCooldownUntilMs[bucketKey] = until
        return cooldownMs
    }

    /**
     * ثبت خطای سرور 5xx با Backoff نمایی کنترل‌شده (سقف ۲۰ ثانیه)
     */
    fun recordServerError(bucketKey: String): Long {
        val count = consecutive5xxCount.computeIfAbsent(bucketKey) { AtomicInteger(0) }.incrementAndGet()
        val backoffMs = (1_000L shl (count - 1).coerceAtMost(4)).coerceAtMost(20_000L)
        if (count >= 2) {
            endpointCooldownUntilMs[bucketKey] = clockMsProvider() + backoffMs
        }
        return backoffMs
    }

    fun parseRetryAfterMs(headerValue: String?): Long? {
        if (headerValue.isNullOrBlank()) return null
        val trimmed = headerValue.trim()
        trimmed.toLongOrNull()?.let { seconds ->
            return (seconds.coerceAtLeast(0L) * 1_000L).coerceAtMost(MAX_RETRY_AFTER_MS)
        }
        return try {
            val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("GMT")
            }
            val parsedDate = fmt.parse(trimmed) ?: return null
            val delta = parsedDate.time - clockMsProvider()
            delta.coerceIn(0L, MAX_RETRY_AFTER_MS)
        } catch (_: Exception) {
            null
        }
    }

    // ==================== کش شرطی HTTP 304 (ETag / Last-Modified) ====================

    data class ConditionalCacheEntry(
        val body: String,
        val etag: String?,
        val lastModified: String?,
        val storedAtMs: Long
    )

    data class ConditionalHttpResult(
        val isSuccess: Boolean,
        val statusCode: Int,
        val body: String?,
        val fromNotModifiedCache: Boolean = false,
        val rateLimitedRetryAfterMs: Long? = null
    )

    private val conditionalCacheLock = Any()
    private val conditionalCache = object : LinkedHashMap<String, ConditionalCacheEntry>(
        MAX_CONDITIONAL_CACHE_ENTRIES + 1,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ConditionalCacheEntry>?): Boolean {
            return size > MAX_CONDITIONAL_CACHE_ENTRIES
        }
    }

    private val conditional304HitCount = AtomicLong(0L)

    fun getConditional304HitCount(): Long = conditional304HitCount.get()

    /**
     * اجرای درخواست GET با پشتیبانی از ETag / If-Modified-Since و HTTP 304،
     * مدیریت ایمن بستن Response، لغو Coroutine و احترام به HTTP 429 / 5xx.
     * توجه: فقط برای سرویس‌های محتوایی غیرقیمتی (اخبار، تقویم، تبلیغات، ایده‌ها، نسخه برنامه) استفاده شود.
     */
    suspend fun executeConditionalGet(
        client: OkHttpClient,
        url: String,
        bucketKey: String,
        headers: Map<String, String> = emptyMap(),
        respectCooldown: Boolean = true,
        maxRetriesOn5xx: Int = 1
    ): ConditionalHttpResult {
        if (respectCooldown) {
            val remaining = getRemainingCooldownMs(bucketKey)
            if (remaining > 0L) {
                return ConditionalHttpResult(
                    isSuccess = false,
                    statusCode = 429,
                    body = null,
                    rateLimitedRetryAfterMs = remaining
                )
            }
        }

        val cached = synchronized(conditionalCacheLock) { conditionalCache[url] }
        var attempt = 0
        while (true) {
            val reqBuilder = Request.Builder().url(url).get()
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            if (cached != null) {
                if (!cached.etag.isNullOrBlank()) {
                    reqBuilder.header("If-None-Match", cached.etag)
                }
                if (!cached.lastModified.isNullOrBlank()) {
                    reqBuilder.header("If-Modified-Since", cached.lastModified)
                }
            }
            val request = reqBuilder.build()

            try {
                val result = executeCancellable(client, request) { response ->
                    val code = response.code
                    when {
                        code == 304 && cached != null -> {
                            recordSuccess(bucketKey)
                            conditional304HitCount.incrementAndGet()
                            ConditionalHttpResult(
                                isSuccess = true,
                                statusCode = 304,
                                body = cached.body,
                                fromNotModifiedCache = true
                            )
                        }
                        response.isSuccessful -> {
                            val bodyStr = response.body?.string() ?: ""
                            recordSuccess(bucketKey)
                            val etag = response.header("ETag")
                            val lastMod = response.header("Last-Modified")
                            if ((!etag.isNullOrBlank() || !lastMod.isNullOrBlank()) &&
                                bodyStr.length <= MAX_CONDITIONAL_BODY_BYTES
                            ) {
                                synchronized(conditionalCacheLock) {
                                    conditionalCache[url] = ConditionalCacheEntry(
                                        body = bodyStr,
                                        etag = etag,
                                        lastModified = lastMod,
                                        storedAtMs = clockMsProvider()
                                    )
                                }
                            }
                            ConditionalHttpResult(
                                isSuccess = true,
                                statusCode = code,
                                body = bodyStr,
                                fromNotModifiedCache = false
                            )
                        }
                        code == 429 -> {
                            val waitMs = recordRateLimited(bucketKey, response.header("Retry-After"))
                            ConditionalHttpResult(
                                isSuccess = false,
                                statusCode = 429,
                                body = null,
                                rateLimitedRetryAfterMs = waitMs
                            )
                        }
                        code in 500..599 -> {
                            recordServerError(bucketKey)
                            ConditionalHttpResult(
                                isSuccess = false,
                                statusCode = code,
                                body = null
                            )
                        }
                        else -> {
                            ConditionalHttpResult(
                                isSuccess = false,
                                statusCode = code,
                                body = response.body?.string()
                            )
                        }
                    }
                }

                if (result.statusCode in 500..599 && attempt < maxRetriesOn5xx) {
                    attempt++
                    delay(250L * attempt)
                    continue
                }
                return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                if (attempt < maxRetriesOn5xx) {
                    attempt++
                    delay(250L * attempt)
                    continue
                }
                throw e
            }
        }
    }

    /**
     * اجرای Call شبکه با پشتیبانی واقعی از لغو Coroutine (لغو فوری OkHttp Call روی cancel)
     * و بستن قطعی Response با use {}.
     */
    suspend fun <T> executeCancellable(
        client: OkHttpClient,
        request: Request,
        handler: (Response) -> T
    ): T {
        val call: Call = client.newCall(request)
        return kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation {
                try {
                    call.cancel()
                } catch (_: Exception) {
                }
            }
            call.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) {
                        cont.resumeWith(Result.failure(e))
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val mapped = response.use { handler(it) }
                        if (cont.isActive) {
                            cont.resumeWith(Result.success(mapped))
                        }
                    } catch (t: Throwable) {
                        if (cont.isActive) {
                            cont.resumeWith(Result.failure(t))
                        }
                    }
                }
            })
        }
    }

    /**
     * بررسی سریع وضعیت شبکه بدون ایجاد اتصال
     */
    fun isNetworkConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * آزادسازی اتصالات بیکار و پاک‌سازی وضعیت‌های تست
     */
    @VisibleForTesting
    fun resetForTests() {
        endpointCooldownUntilMs.clear()
        consecutive5xxCount.clear()
        synchronized(conditionalCacheLock) {
            conditionalCache.clear()
        }
        conditional304HitCount.set(0L)
        clockMsProvider = { System.currentTimeMillis() }
        try {
            sharedConnectionPool.evictAll()
        } catch (_: Exception) {
        }
    }

    fun evictIdleConnections() {
        try {
            sharedConnectionPool.evictAll()
        } catch (e: Exception) {
            Log.w(TAG, "Failed evicting idle connections: ${e.message}")
        }
    }
}

/**
 * هماهنگ‌کننده Single-Flight برای ادغام درخواست‌های هم‌زمان یکسان (PERF-07):
 * اگر چند تماس‌گیرنده به‌طور هم‌زمان کلید یکسان K را درخواست کنند،
 * فقط یک عملیات واقعی block اجرا می‌شود و تمام تماس‌گیرندگان نتیجه همان عملیات را دریافت می‌کنند.
 *
 * ایمن و قطعی در برابر لغو:
 * - مدیریت نقشه inFlight و شمارنده Waiterها با قفل هم‌زمان غیرمعلق‌شونده (synchronized) انجام می‌شود تا
 *   حتی درون Coroutine لغوشده (بدون خطر پرتاب CancellationException وسط پاک‌سازی) به‌صورت قطعی اجرا شود.
 * - لغو یکی از تماس‌گیرندگان باعث لغو سایر تماس‌گیرندگان منتظر نمی‌شود.
 * - به محض لغو آخرین تماس‌گیرنده، ورودی بلافاصله از inFlight حذف و Job شبکه زیربنایی لغو می‌شود تا
 *   درخواست بعدی بدون هیچ تداخلی آغاز گردد.
 */
class SingleFlightGroup<K : Any, V> {

    private class Flight<V>(
        val deferred: CompletableDeferred<V> = CompletableDeferred()
    ) {
        var activeWaiters: Int = 0
        var job: kotlinx.coroutines.Job? = null
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val inFlight = HashMap<K, Flight<V>>()

    private val totalCalls = AtomicLong(0L)
    private val leaderExecutions = AtomicLong(0L)
    private val coalescedWaiters = AtomicLong(0L)

    suspend fun execute(key: K, block: suspend () -> V): V {
        totalCalls.incrementAndGet()
        val flight: Flight<V>
        var jobToStart: kotlinx.coroutines.Job? = null

        synchronized(lock) {
            val existing = inFlight[key]
            if (existing != null && !existing.deferred.isCompleted && existing.activeWaiters > 0) {
                existing.activeWaiters += 1
                coalescedWaiters.incrementAndGet()
                flight = existing
            } else {
                val created = Flight<V>()
                created.activeWaiters = 1
                inFlight[key] = created
                leaderExecutions.incrementAndGet()
                val lazyJob = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                    try {
                        val value = block()
                        synchronized(lock) {
                            if (inFlight[key] === created) {
                                inFlight.remove(key)
                            }
                        }
                        created.deferred.complete(value)
                    } catch (e: CancellationException) {
                        synchronized(lock) {
                            if (inFlight[key] === created) {
                                inFlight.remove(key)
                            }
                        }
                        created.deferred.cancel(e)
                    } catch (t: Throwable) {
                        synchronized(lock) {
                            if (inFlight[key] === created) {
                                inFlight.remove(key)
                            }
                        }
                        created.deferred.completeExceptionally(t)
                    } finally {
                        synchronized(lock) {
                            if (inFlight[key] === created) {
                                inFlight.remove(key)
                            }
                        }
                    }
                }
                created.job = lazyJob
                jobToStart = lazyJob
                flight = created
            }
        }

        // شروع Job خارج از قفل اما پس از ثبت قطعی در flight.job
        jobToStart?.start()

        try {
            return flight.deferred.await()
        } finally {
            var jobToCancel: kotlinx.coroutines.Job? = null
            synchronized(lock) {
                if (flight.activeWaiters > 0) {
                    flight.activeWaiters -= 1
                }
                if (flight.activeWaiters == 0 && !flight.deferred.isCompleted) {
                    if (inFlight[key] === flight) {
                        inFlight.remove(key)
                    }
                    jobToCancel = flight.job
                }
            }
            if (jobToCancel != null) {
                try {
                    jobToCancel?.cancel()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun getTotalCalls(): Long = totalCalls.get()
    fun getLeaderExecutions(): Long = leaderExecutions.get()
    fun getCoalescedWaiters(): Long = coalescedWaiters.get()

    internal fun getInFlightCount(): Int = synchronized(lock) { inFlight.size }

    internal fun getActiveWaitersCount(key: K): Int = synchronized(lock) { inFlight[key]?.activeWaiters ?: 0 }

    fun resetMetrics() {
        totalCalls.set(0L)
        leaderExecutions.set(0L)
        coalescedWaiters.set(0L)
    }
}
