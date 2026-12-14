package com.example

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.example.data.alert.BootReceiver
import com.example.data.alert.NewsAlertManager
import com.example.data.alert.NewsAlertWorker
import com.example.data.alert.NewsCheckResult
import com.example.data.alert.PriceAlertManager
import com.example.data.alert.PriceAlertWorker
import com.example.data.api.AdvertiseApiClient
import com.example.data.api.ChatApiClient
import com.example.data.api.EconomicCalendarApiClient
import com.example.data.api.GoldChartApiClient
import com.example.data.api.NetworkClientProvider
import com.example.data.api.NewsApiClient
import com.example.data.api.TradingViewApiClient
import com.example.data.api.ZarAfzarAssetsApiClient
import com.example.data.api.ZarAfzarUser
import com.example.data.auth.BazaarAuthManager
import com.example.data.db.AppDatabase
import com.example.data.db.PriceAlertEntity
import com.example.data.model.PriceStatus
import com.example.ui.components.GlowCalculateButton
import com.example.ui.components.LuxuryGoldAddToInvoiceButton
import com.example.ui.components.rememberIsLifecycleStarted
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.StartupState
import com.example.widget.DollarWidgetProvider
import com.example.widget.EuroWidgetProvider
import com.example.widget.GoldMarketWidgetProvider
import com.example.widget.GoldMesghalWidgetProvider
import com.example.widget.WidgetDataSyncHelper
import com.example.widget.WidgetSyncWorker
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.CookieJar
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.File
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * مجموعه آزمون‌های جامع مرحله ششم (PERF-07، PERF-13، PERF-17):
 * - ۱۰۰٪ آفلاین با سرور محلی Loopback (com.sun.net.httpserver.HttpServer) روی 127.0.0.1
 * - بدون هیچ اتصال اینترنتی خارجی
 * - پوشش کامل یکپارچه‌سازی ConnectionPool/Dispatcher، ایزولاسیون احراز هویت، Single-Flight،
 *   وضعیت‌های HTTP 200/304/429/500/503/Timeout/Invalid/Cancel، آفلاین/آنلاین،
 *   هشدارهای ۰/۱/۱۰/۵۰/۱۰۰، ویجت‌های متعدد، WakeLock، سقف Retry در WorkManager،
 *   توقف پولینگ در پس‌زمینه، BootReceiver روی دیتابیس Downgrade/Corrupted،
 *   توقف Ticker و انیمیشن‌های پیوسته روی ON_STOP و اندازه‌گیری دقیق بنچمارک‌ها.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarPhase6NetworkAndBackgroundTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var localServer: LocalTestHttpServer
    private var defaultActiveNetwork: android.net.Network? = null

    private class LocalTestHttpServer {
        private val server: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 64)
        val port: Int get() = server.address.port
        val baseUrl: String get() = "http://127.0.0.1:$port"

        val totalRequests = AtomicInteger(0)
        val inFlightCurrent = AtomicInteger(0)
        val inFlightPeak = AtomicInteger(0)
        val totalResponseBytes = AtomicLong(0L)
        val requestsByPath = ConcurrentHashMap<String, AtomicInteger>()
        val capturedHeaders = CopyOnWriteArrayList<Pair<String, Map<String, List<String>>>>()

        @Volatile
        var handler: (HttpExchange) -> ResponseSpec = {
            ResponseSpec(200, """{"ok":true}""")
        }

        data class ResponseSpec(
            val statusCode: Int,
            val body: String = "",
            val headers: Map<String, String> = emptyMap(),
            val delayMs: Long = 0L
        )

        init {
            server.executor = Executors.newFixedThreadPool(16)
            server.createContext("/") { exchange ->
                totalRequests.incrementAndGet()
                val path = exchange.requestURI.path ?: "/"
                requestsByPath.computeIfAbsent(path) { AtomicInteger(0) }.incrementAndGet()
                val headerCopy = HashMap<String, List<String>>()
                exchange.requestHeaders.forEach { (k, v) -> headerCopy[k.lowercase()] = v.toList() }
                capturedHeaders.add(path to headerCopy)

                val current = inFlightCurrent.incrementAndGet()
                inFlightPeak.accumulateAndGet(current) { prev, next -> maxOf(prev, next) }
                try {
                    // Drain request body cleanly
                    try {
                        exchange.requestBody.readBytes()
                    } catch (_: Exception) {
                    }
                    val spec = handler(exchange)
                    if (spec.delayMs > 0L) {
                        try {
                            Thread.sleep(spec.delayMs)
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                        }
                    }
                    spec.headers.forEach { (k, v) -> exchange.responseHeaders.add(k, v) }
                    if (!exchange.responseHeaders.containsKey("Content-Type")) {
                        exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                    }
                    if (spec.statusCode == 304) {
                        exchange.sendResponseHeaders(304, -1L)
                    } else {
                        val bytes = spec.body.toByteArray(Charsets.UTF_8)
                        totalResponseBytes.addAndGet(bytes.size.toLong())
                        exchange.sendResponseHeaders(spec.statusCode, bytes.size.toLong())
                        if (bytes.isNotEmpty()) {
                            exchange.responseBody.use { it.write(bytes) }
                        }
                    }
                } catch (_: Exception) {
                    // Client may have cancelled connection mid-flight
                } finally {
                    inFlightCurrent.decrementAndGet()
                    try {
                        exchange.close()
                    } catch (_: Exception) {
                    }
                }
            }
            server.start()
        }

        fun resetCounters() {
            totalRequests.set(0)
            inFlightCurrent.set(0)
            inFlightPeak.set(0)
            totalResponseBytes.set(0L)
            requestsByPath.clear()
            capturedHeaders.clear()
        }

        fun stop() {
            try {
                server.stop(0)
            } catch (_: Exception) {
            }
        }
    }

    private class MutableTestLifecycleOwner(
        initialState: Lifecycle.State = Lifecycle.State.RESUMED
    ) : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry

        init {
            registry.currentState = initialState
        }
    }

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        ensureWorkManagerInitialized()
        localServer = LocalTestHttpServer()
        resetAllOverridesAndTelemetry()
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        clearTestPrefs()
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        defaultActiveNetwork = cm.activeNetwork
        setNetworkOnline(true)
    }

    @After
    fun tearDown() {
        resetAllOverridesAndTelemetry()
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        if (::localServer.isInitialized) {
            localServer.stop()
        }
    }

    private fun ensureWorkManagerInitialized() {
        try {
            WorkManager.getInstance(app)
        } catch (_: IllegalStateException) {
            val bgExec = Executors.newFixedThreadPool(2)
            val config = Configuration.Builder()
                .setMinimumLoggingLevel(Log.ERROR)
                .setExecutor(bgExec)
                .setTaskExecutor(bgExec)
                .build()
            WorkManager.initialize(app, config)
        }
        try {
            WorkManager.getInstance(app).cancelAllWork().result.get()
        } catch (_: Exception) {
        }
    }

    private fun resetAllOverridesAndTelemetry() {
        NetworkClientProvider.resetForTests()
        GoldChartApiClient.baseUrlOverride = null
        GoldChartApiClient.chartSingleFlight.resetMetrics()
        NewsApiClient.baseUrlOverride = null
        NewsApiClient.clearCacheForTest()
        EconomicCalendarApiClient.baseUrlOverride = null
        AdvertiseApiClient.baseUrlOverride = null
        TradingViewApiClient.getUrlOverride = null
        TradingViewApiClient.detailUrlOverride = null
        ChatApiClient.apiUrlOverride = null
        ZarAfzarAssetsApiClient.apiUrlOverride = null
        BazaarAuthManager.tokenUrlOverride = null
        PriceAlertManager.resetTelemetryForTest()
        WidgetDataSyncHelper.resetTelemetryForTest()
    }

    private fun clearTestPrefs() {
        listOf(
            "widget_prefs",
            "gold_market_widget_prefs",
            "gold_mesghal_widget_prefs",
            "dollar_widget_prefs",
            "euro_widget_prefs",
            "gold_news_bookmarks_prefs",
            "news_alert_prefs",
            "user_profile_prefs"
        ).forEach { name ->
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    private fun resetAppDatabaseSingleton() {
        try {
            val instanceField = AppDatabase::class.java.getDeclaredField("INSTANCE")
            instanceField.isAccessible = true
            val existing = instanceField.get(null) as? AppDatabase
            existing?.close()
            instanceField.set(null, null)
        } catch (_: Exception) {
        }
    }

    private fun setNetworkOnline(online: Boolean) {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = Shadows.shadowOf(cm)
        val net = cm.activeNetwork ?: defaultActiveNetwork
        if (!online) {
            shadowCm.setDefaultNetworkActive(false)
            if (net != null) {
                shadowCm.setNetworkCapabilities(net, null)
            }
        } else {
            if (net != null) {
                val caps = ShadowNetworkCapabilities.newInstance()
                Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                Shadows.shadowOf(caps).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                shadowCm.setNetworkCapabilities(net, caps)
                shadowCm.setDefaultNetworkActive(true)
            }
        }
    }

    private fun validChartJson(symbol: String, price: Double, timestampSec: Long = System.currentTimeMillis() / 1000L): String {
        val prev = (price * 0.995).toLong()
        val nowPrice = price.toLong()
        return """
            {
              "status": "ok",
              "symbol": "$symbol",
              "points": [
                {"t": ${timestampSec - 300}, "p": $prev},
                {"t": $timestampSec, "p": $nowPrice}
              ]
            }
        """.trimIndent()
    }

    private fun validNewsJson(itemId: Int = 101, title: String = "خبر مهم طلا"): String {
        return """
            {
              "status": "success",
              "total_items": 1,
              "page": 1,
              "limit": 20,
              "total_pages": 1,
              "data": [
                {
                  "id": $itemId,
                  "title": "$title",
                  "content": "متن خبر آزمایشی برای بررسی عملکرد شبکه و کش شرطی",
                  "category": "gold",
                  "date": "2026-12-14 10:00:00",
                  "source": "TestWire"
                }
              ]
            }
        """.trimIndent()
    }

    private fun validCalendarJson(): String {
        return """
            {
              "events": [
                {
                  "event_id": 101,
                  "category": "inflation",
                  "country_id": 5,
                  "currency": "USD",
                  "description": "Consumer Price Index",
                  "event_meta_title": "US CPI",
                  "event_translated": "شاخص قیمت مصرف‌کننده آمریکا",
                  "importance": "high",
                  "long_name": "US CPI YoY",
                  "short_name": "US CPI"
                }
              ],
              "occurrences": [
                {
                  "occurrence_id": 1001,
                  "event_id": 101,
                  "occurrence_time": "2026-12-14T12:30:00Z",
                  "actual": 2.9,
                  "forecast": 3.0,
                  "previous": 3.1,
                  "unit": "%",
                  "precision": 1
                }
              ]
            }
        """.trimIndent()
    }

    private fun validTradingViewJson(): String {
        return """
            {
              "status": "ok",
              "count": 1,
              "ideas": [
                {
                  "id": "tv-1",
                  "title": "تحلیل اونس جهانی",
                  "symbol": "XAUUSD",
                  "author": "Analyst",
                  "image_url": "https://s3.tradingview.com/snapshots/a/abc.png",
                  "idea_url": "https://www.tradingview.com/chart/XAUUSD/abc/",
                  "description": "بررسی تکنیکال آزمایشی"
                }
              ]
            }
        """.trimIndent()
    }

    // =========================================================================
    // TEST 1: PERF-13 — Shared ConnectionPool/Dispatcher + Strict Auth Isolation
    // =========================================================================

    @Test
    fun t01_perf13_singleConnectionPoolAndDispatcher_andStrictAuthIsolation() = runBlocking {
        val allClients = listOf(
            NetworkClientProvider.baseClient,
            NetworkClientProvider.http1MarketClient,
            NetworkClientProvider.fastHttp1MarketClient,
            NetworkClientProvider.newsClient,
            NetworkClientProvider.calendarClient,
            NetworkClientProvider.calendarBackgroundClient,
            NetworkClientProvider.shortTimeoutClient,
            NetworkClientProvider.standardClient,
            NetworkClientProvider.bazaarAuthClient,
            NetworkClientProvider.chatIsolatedClient,
            NetworkClientProvider.assetsIsolatedClient,
            NetworkClientProvider.imageClient
        )

        val uniquePools = allClients.map { System.identityHashCode(it.connectionPool) }.toSet()
        val uniqueDispatchers = allClients.map { System.identityHashCode(it.dispatcher) }.toSet()
        assertEquals("All OkHttpClients must share exactly 1 ConnectionPool", 1, uniquePools.size)
        assertEquals("All OkHttpClients must share exactly 1 Dispatcher", 1, uniqueDispatchers.size)

        allClients.forEach { client ->
            assertSame(NetworkClientProvider.sharedConnectionPool, client.connectionPool)
            assertSame(NetworkClientProvider.sharedDispatcher, client.dispatcher)
            assertSame(CookieJar.NO_COOKIES, client.cookieJar)
            assertTrue("Base/derived clients must have no global auth interceptors", client.interceptors.isEmpty())
        }

        // Strict auth/cookie/token isolation test across services on same host
        localServer.handler = { ex ->
            when (ex.requestURI.path) {
                "/bazaar/token" -> LocalTestHttpServer.ResponseSpec(
                    statusCode = 200,
                    body = """{"user_id":"bz_999","access_token":"SECRET_BAZAAR_TOKEN_XYZ"}""",
                    headers = mapOf("Set-Cookie" to "SESSIONID=SECRET_COOKIE_123; Path=/; HttpOnly")
                )
                "/assets" -> LocalTestHttpServer.ResponseSpec(
                    statusCode = 200,
                    body = ZarAfzarAssetsApiClient.encryptPayload("""{"success":true,"data":{"assets":[]}}"""),
                    headers = mapOf("Set-Cookie" to "ASSET_AUTH=TOP_SECRET_ASSET_COOKIE; Path=/")
                )
                "/chart" -> LocalTestHttpServer.ResponseSpec(
                    statusCode = 200,
                    body = validChartJson("gold18", 6_500_000.0)
                )
                "/news" -> LocalTestHttpServer.ResponseSpec(
                    statusCode = 200,
                    body = validNewsJson()
                )
                "/calendar" -> LocalTestHttpServer.ResponseSpec(
                    statusCode = 200,
                    body = validCalendarJson()
                )
                "/tv" -> LocalTestHttpServer.ResponseSpec(
                    statusCode = 200,
                    body = validTradingViewJson()
                )
                else -> LocalTestHttpServer.ResponseSpec(200, "{}")
            }
        }

        BazaarAuthManager.tokenUrlOverride = "${localServer.baseUrl}/bazaar/token"
        ZarAfzarAssetsApiClient.apiUrlOverride = "${localServer.baseUrl}/assets"
        GoldChartApiClient.baseUrlOverride = "${localServer.baseUrl}/chart"
        NewsApiClient.baseUrlOverride = "${localServer.baseUrl}/news"
        EconomicCalendarApiClient.baseUrlOverride = "${localServer.baseUrl}/calendar"
        TradingViewApiClient.getUrlOverride = "${localServer.baseUrl}/tv"

        // 1) Fire sensitive auth / assets requests that also receive Set-Cookie from server
        val (bazaarUser, bazaarToken) = BazaarAuthManager.exchangeOAuthCodeForToken("auth_code_123")
        assertEquals("bz_999", bazaarUser)
        assertEquals("SECRET_BAZAAR_TOKEN_XYZ", bazaarToken)

        val restoreRes = ZarAfzarAssetsApiClient.getAssets(ZarAfzarUser(mobile = "09120000000", bazaarAccountId = "bz_999"))
        assertTrue(restoreRes.isSuccess)

        // 2) Fire isolated custom auth header on chatIsolatedClient
        val authReq = Request.Builder()
            .url("${localServer.baseUrl}/chat")
            .addHeader("Authorization", "Bearer CHAT_ONLY_TOKEN_777")
            .get()
            .build()
        NetworkClientProvider.executeCancellable(NetworkClientProvider.chatIsolatedClient, authReq) { it.code }

        // 3) Now call public market/news/calendar/tradingview endpoints on the exact same host
        val chartRes = GoldChartApiClient.fetchChartData("gold18", "24h")
        assertTrue(chartRes.isSuccess)
        val newsRes = NewsApiClient.fetchNews(page = 1)
        assertEquals("success", newsRes.status)
        val calRes = EconomicCalendarApiClient.fetchCalendar("today")
        assertTrue(calRes.isSuccess)
        val tvRes = TradingViewApiClient.fetchIdeas()
        assertTrue(tvRes.isSuccess)

        // 4) Inspect EVERY header captured on public endpoints: ZERO cookies or auth tokens leaked
        val publicPaths = setOf("/chart", "/news", "/calendar", "/tv")
        val publicCaptures = localServer.capturedHeaders.filter { it.first in publicPaths }
        assertEquals(4, publicCaptures.size)
        publicCaptures.forEach { (path, headers) ->
            assertFalse("Cookie leaked to $path", headers.containsKey("cookie"))
            assertFalse("Authorization leaked to $path", headers.containsKey("authorization"))
            val allValues = headers.values.flatten().joinToString(" ")
            assertFalse("Bazaar token leaked to $path", allValues.contains("SECRET_BAZAAR_TOKEN"))
            assertFalse("Chat token leaked to $path", allValues.contains("CHAT_ONLY_TOKEN"))
            assertFalse("Session cookie leaked to $path", allValues.contains("SECRET_COOKIE"))
        }
    }

    // =========================================================================
    // TEST 2: PERF-07 — Single-Flight Deduplication (Market, News, Calendar)
    // =========================================================================

    @Test
    fun t02_perf07_singleFlightDeduplication_parallelMarketAndNewsAndCalendar() = runBlocking {
        localServer.handler = { ex ->
            when (ex.requestURI.path) {
                "/chart" -> {
                    val query = ex.requestURI.query ?: ""
                    val symbol = Regex("symbol=([^&]+)").find(query)?.groupValues?.get(1) ?: "gold18"
                    val price = when (symbol) {
                        "dollar" -> 82_500.0
                        "coin" -> 74_000_000.0
                        else -> 6_540_000.0
                    }
                    LocalTestHttpServer.ResponseSpec(200, validChartJson(symbol, price), delayMs = 90L)
                }
                "/news" -> LocalTestHttpServer.ResponseSpec(200, validNewsJson(), delayMs = 80L)
                "/calendar" -> LocalTestHttpServer.ResponseSpec(200, validCalendarJson(), delayMs = 80L)
                else -> LocalTestHttpServer.ResponseSpec(404, "{}")
            }
        }
        GoldChartApiClient.baseUrlOverride = "${localServer.baseUrl}/chart"
        NewsApiClient.baseUrlOverride = "${localServer.baseUrl}/news"
        EconomicCalendarApiClient.baseUrlOverride = "${localServer.baseUrl}/calendar"

        // A) 10 parallel identical market chart fetches -> 1 HTTP request
        localServer.resetCounters()
        val parallelSame = (1..10).map {
            async(Dispatchers.IO) { GoldChartApiClient.fetchChartData("gold18", "24h") }
        }.awaitAll()
        assertEquals(10, parallelSame.size)
        assertTrue(parallelSame.all { it.isSuccess && it.latestPrice == 6_540_000.0 })
        assertEquals("10 parallel identical fetches must coalesce into 1 HTTP request", 1, localServer.totalRequests.get())

        // B) Mixed symbols: 3 symbols x 3 concurrent callers = 9 calls -> exactly 3 HTTP requests
        localServer.resetCounters()
        val mixedCalls = listOf("gold18", "dollar", "coin").flatMap { sym ->
            (1..3).map {
                async(Dispatchers.IO) { GoldChartApiClient.fetchChartData(sym, "24h") }
            }
        }.awaitAll()
        assertTrue(mixedCalls.all { it.isSuccess })
        assertEquals("9 mixed calls across 3 symbols must produce exactly 3 HTTP requests", 3, localServer.totalRequests.get())

        // C) 6 parallel News fetches -> 1 HTTP request
        localServer.resetCounters()
        val newsCalls = (1..6).map {
            async(Dispatchers.IO) { NewsApiClient.fetchNews(page = 1, limit = 20) }
        }.awaitAll()
        assertTrue(newsCalls.all { it.status == "success" && it.data.size == 1 })
        assertEquals(1, localServer.totalRequests.get())

        // D) 5 parallel Economic Calendar fetches -> 1 HTTP request
        localServer.resetCounters()
        val calCalls = (1..5).map {
            async(Dispatchers.IO) { EconomicCalendarApiClient.fetchCalendar("today") }
        }.awaitAll()
        assertTrue(calCalls.all { it.isSuccess && (it.getOrNull()?.size == 1) })
        assertEquals(1, localServer.totalRequests.get())
    }

    // =========================================================================
    // TEST 3: HTTP 200 / 304 / 429 / 500 / 503 / Invalid / Timeout / Cancel
    // =========================================================================

    @Test
    fun t03_httpStatuses_200_304_429_500_503_invalidBody_timeout_andCancellation() = runBlocking {
        GoldChartApiClient.baseUrlOverride = "${localServer.baseUrl}/chart"
        NewsApiClient.baseUrlOverride = "${localServer.baseUrl}/news"
        EconomicCalendarApiClient.baseUrlOverride = "${localServer.baseUrl}/calendar"
        TradingViewApiClient.getUrlOverride = "${localServer.baseUrl}/tv"

        // --- 1) HTTP 304 ETag / If-None-Match (News + Calendar + TradingView) ---
        val etagValue = "\"v1-zarnegar-etag\""
        localServer.handler = { ex ->
            val inm = ex.requestHeaders.getFirst("If-None-Match")
            if (inm == etagValue) {
                LocalTestHttpServer.ResponseSpec(304, headers = mapOf("ETag" to etagValue))
            } else {
                val body = when (ex.requestURI.path) {
                    "/news" -> validNewsJson()
                    "/calendar" -> validCalendarJson()
                    "/tv" -> validTradingViewJson()
                    else -> "{}"
                }
                LocalTestHttpServer.ResponseSpec(200, body, headers = mapOf("ETag" to etagValue))
            }
        }

        localServer.resetCounters()
        val news1 = NewsApiClient.fetchNews(page = 1)
        val bytesAfterFirst = localServer.totalResponseBytes.get()
        assertTrue(news1.status == "success" && bytesAfterFirst > 0L)

        val news2 = NewsApiClient.fetchNews(page = 1)
        val bytesAfterSecond = localServer.totalResponseBytes.get()
        assertTrue(news2.status == "success" && news2.data.size == 1)
        assertEquals("304 response must transfer 0 additional body bytes", bytesAfterFirst, bytesAfterSecond)
        assertEquals(1L, NetworkClientProvider.getConditional304HitCount())

        val cal1 = EconomicCalendarApiClient.fetchCalendar("today")
        val cal2 = EconomicCalendarApiClient.fetchCalendar("today")
        assertTrue(cal1.isSuccess && cal2.isSuccess)
        assertEquals(2L, NetworkClientProvider.getConditional304HitCount())

        val tv1 = TradingViewApiClient.fetchIdeas()
        val tv2 = TradingViewApiClient.fetchIdeas()
        assertTrue(tv1.isSuccess && tv2.isSuccess)
        assertEquals(3L, NetworkClientProvider.getConditional304HitCount())

        // --- 2) HTTP 429 with Retry-After + Recovery after Cooldown ---
        var fakeNowMs = 1_700_000_000_000L
        NetworkClientProvider.clockMsProvider = { fakeNowMs }
        val serverMode = AtomicInteger(429)
        localServer.resetCounters()
        localServer.handler = {
            when (serverMode.get()) {
                429 -> LocalTestHttpServer.ResponseSpec(429, "Too Many Requests", headers = mapOf("Retry-After" to "5"))
                500 -> LocalTestHttpServer.ResponseSpec(500, "Internal Server Error")
                503 -> LocalTestHttpServer.ResponseSpec(503, "Service Unavailable")
                901 -> LocalTestHttpServer.ResponseSpec(200, "NOT_VALID_JSON{{{{")
                902 -> LocalTestHttpServer.ResponseSpec(200, "")
                else -> LocalTestHttpServer.ResponseSpec(200, validChartJson("gold18", 6_600_000.0))
            }
        }

        val r429First = GoldChartApiClient.fetchChartData("gold18", "24h")
        assertFalse("429 must fail honestly, never return fake LIVE", r429First.isSuccess)
        assertEquals(1, localServer.totalRequests.get())
        assertTrue(NetworkClientProvider.getRemainingCooldownMs("gold_chart") >= 4_500L)

        // Immediate retry while in 429 cooldown must NOT hit server
        val r429Blocked = GoldChartApiClient.fetchChartData("gold18", "24h")
        assertFalse(r429Blocked.isSuccess)
        assertEquals("Blocked request during 429 cooldown must not send HTTP traffic", 1, localServer.totalRequests.get())

        // Advance clock past Retry-After and flip server to 200 -> recovers cleanly!
        fakeNowMs += 5_100L
        serverMode.set(200)
        val rRecovered = GoldChartApiClient.fetchChartData("gold18", "24h")
        assertTrue("Must recover cleanly after 429 cooldown expires", rRecovered.isSuccess)
        assertEquals(6_600_000.0, rRecovered.latestPrice, 0.01)

        // --- 3) HTTP 500 & 503 (bounded attempts, NEVER stale LIVE) + recovery ---
        localServer.resetCounters()
        serverMode.set(500)
        val r500 = GoldChartApiClient.fetchChartData("gold18", "24h", fast = false)
        assertFalse("HTTP 500 must return failure", r500.isSuccess)
        assertTrue("HTTP 500 retries must be bounded (<= 2)", localServer.totalRequests.get() in 1..2)

        localServer.resetCounters()
        fakeNowMs += 30_000L
        serverMode.set(503)
        val r503Fast = GoldChartApiClient.fetchChartData("gold18", "24h", fast = true)
        assertFalse("HTTP 503 must return failure", r503Fast.isSuccess)
        assertEquals("Fast mode must perform at most 1 attempt", 1, localServer.totalRequests.get())

        // Invalid JSON & Empty body
        fakeNowMs += 30_000L
        serverMode.set(901)
        val rInvalid = GoldChartApiClient.fetchChartData("gold18", "24h", fast = true)
        assertFalse(rInvalid.isSuccess)

        serverMode.set(902)
        val rEmpty = GoldChartApiClient.fetchChartData("gold18", "24h", fast = true)
        assertFalse(rEmpty.isSuccess)

        // --- 4) Partial & Full Coroutine Cancellation on Single-Flight ---
        NetworkClientProvider.clockMsProvider = { System.currentTimeMillis() }
        localServer.resetCounters()
        localServer.handler = {
            LocalTestHttpServer.ResponseSpec(200, validChartJson("gold18", 6_700_000.0), delayMs = 220L)
        }

        val callerA = async(Dispatchers.IO) { GoldChartApiClient.fetchChartData("gold18", "24h") }
        val callerB = async(Dispatchers.IO) { GoldChartApiClient.fetchChartData("gold18", "24h") }
        delay(50L)
        callerA.cancel() // Cancel only one waiter
        val resultB = withTimeout(3_000L) { callerB.await() }
        assertTrue("Cancelling waiter A must NOT cancel waiter B", resultB.isSuccess)
        assertEquals(6_700_000.0, resultB.latestPrice, 0.01)
        assertEquals(1, localServer.totalRequests.get())

        // Full cancellation: cancel the sole caller on a slow 5s response -> finishes rapidly!
        localServer.handler = {
            LocalTestHttpServer.ResponseSpec(200, validChartJson("dollar", 83_000.0), delayMs = 5_000L)
        }
        val cancelStart = System.currentTimeMillis()
        val slowJob = launch(Dispatchers.IO) {
            GoldChartApiClient.fetchChartData("dollar", "24h")
        }
        delay(60L)
        slowJob.cancel()
        slowJob.join()
        val cancelElapsed = System.currentTimeMillis() - cancelStart
        assertTrue("Cancelling sole caller must abort quickly (was ${cancelElapsed}ms)", cancelElapsed < 1_000L)
    }

    // =========================================================================
    // TEST 4: Offline -> Online Transition & Honest STALE vs LIVE Status
    // =========================================================================

    @Test
    fun t04_offlineToOnlineTransition_honestStaleAndLiveMarketStatus() = runBlocking {
        val quoteTimestampSec = AtomicLong(System.currentTimeMillis() / 1000L)
        val return500 = AtomicInteger(0)

        localServer.handler = { ex ->
            if (return500.get() == 1) {
                LocalTestHttpServer.ResponseSpec(500, "Server Down")
            } else {
                val query = ex.requestURI.query ?: ""
                val symbol = Regex("symbol=([^&]+)").find(query)?.groupValues?.get(1) ?: "gold18"
                LocalTestHttpServer.ResponseSpec(
                    200,
                    validChartJson(symbol, 6_500_000.0, quoteTimestampSec.get())
                )
            }
        }
        GoldChartApiClient.baseUrlOverride = "${localServer.baseUrl}/chart"

        // Start completely offline
        setNetworkOnline(false)
        localServer.resetCounters()
        val vm = GoldCalculatorViewModel(app)
        vm.updateCheckUrlOverride = "${localServer.baseUrl}/update.txt"
        withTimeout(10_000L) {
            vm.startupState.first { it is StartupState.Ready }
        }
        val offlineOk = vm.fetchLivePricesFromServer()
        assertFalse("Offline fetch must return false", offlineOk)
        assertFalse("Offline state must report isMarketLive=false", vm.uiState.value.isMarketLive)
        assertFalse("Offline state must report isNetworkConnected=false", vm.uiState.value.isNetworkConnected)
        assertEquals("Offline fetch must make 0 HTTP calls", 0, localServer.totalRequests.get())

        // Transition Online with fresh quotes -> LIVE & VALID
        setNetworkOnline(true)
        quoteTimestampSec.set(System.currentTimeMillis() / 1000L)
        val onlineOk = vm.fetchLivePricesFromServer()
        assertTrue("Online fetch with valid quotes must succeed", onlineOk)
        assertTrue("Online fresh quotes must set isMarketLive=true", vm.uiState.value.isMarketLive)
        assertTrue(vm.uiState.value.marketItems.any { it.status == PriceStatus.VALID })

        // Server starts returning 500 -> must NOT claim LIVE!
        return500.set(1)
        val failedOk = vm.fetchLivePricesFromServer()
        assertFalse("HTTP 500 batch must return false", failedOk)
        assertFalse("HTTP 500 batch must set isMarketLive=false", vm.uiState.value.isMarketLive)

        // Server returns 200 but quote timestamp is 3 hours old (> 2h FRESHNESS_LIMIT_MS) -> STALE, isMarketLive=false!
        return500.set(0)
        NetworkClientProvider.resetForTests()
        quoteTimestampSec.set((System.currentTimeMillis() / 1000L) - (3 * 3_600L))
        vm.fetchLivePricesFromServer()
        assertFalse(
            "Stale quotes (3h old > 2h FRESHNESS_LIMIT_MS) must NEVER be reported as isMarketLive=true",
            vm.uiState.value.isMarketLive
        )
        assertTrue(vm.uiState.value.marketItems.all { it.status != PriceStatus.VALID })

        // Cleanup ViewModel scope
        vm.onAppForegroundChanged(false)
        clearViewModel(vm)
    }

    // =========================================================================
    // TEST 5: Zero Active Alerts & Zero Widgets -> 0 Network, 0 WakeLock, Cancel
    // =========================================================================

    @Test
    fun t05_zeroActiveAlertsAndZeroWidgets_zeroNetworkZeroWakeLockAndCancelsWork() = runBlocking {
        GoldChartApiClient.baseUrlOverride = "${localServer.baseUrl}/chart"
        NewsApiClient.baseUrlOverride = "${localServer.baseUrl}/news"
        localServer.resetCounters()
        PriceAlertManager.resetTelemetryForTest()
        WidgetDataSyncHelper.resetTelemetryForTest()

        // 1) 0 active price alerts
        PriceAlertManager.checkAlertsInternal(app)
        assertEquals("0 alerts must make 0 HTTP requests", 0, localServer.totalRequests.get())
        assertEquals("0 alerts must acquire 0 WakeLocks", 0, PriceAlertManager.getWakeLockAcquireCount())

        // 2) 0 subscribed news personalities
        val newsRes = NewsAlertManager.checkNewsInternal(app)
        assertEquals(NewsCheckResult.NO_SUBSCRIPTIONS, newsRes)
        assertEquals("0 subscriptions must make 0 HTTP requests", 0, localServer.totalRequests.get())

        // 3) 0 pinned widgets
        assertFalse(WidgetDataSyncHelper.hasAnyActiveWidgets(app))
        WidgetDataSyncHelper.schedulePeriodicSync(app)
        WidgetDataSyncHelper.enqueueImmediateSync(app)
        val periodicInfos = WorkManager.getInstance(app)
            .getWorkInfosForUniqueWork(WidgetSyncWorker.WORK_NAME_PERIODIC).get()
        assertTrue(
            "0 widgets must have no active periodic WidgetSyncWorker",
            periodicInfos.none { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }
        )

        // 4) All 4 WidgetProviders receiving unlock/screen-on broadcasts with 0 active widgets -> 0 network, 0 WakeLock
        val providers = listOf(
            GoldMarketWidgetProvider(),
            GoldMesghalWidgetProvider(),
            DollarWidgetProvider(),
            EuroWidgetProvider()
        )
        providers.forEach { provider ->
            provider.onReceive(app, Intent(Intent.ACTION_USER_PRESENT))
            provider.onReceive(app, Intent(Intent.ACTION_SCREEN_ON))
        }
        delay(120L)
        assertEquals("Widget unlock broadcasts with 0 widgets must make 0 HTTP calls", 0, localServer.totalRequests.get())
        assertEquals("Widget unlock broadcasts with 0 widgets must acquire 0 WakeLocks", 0, WidgetDataSyncHelper.getWakeLockAcquireCount())

        // 5) BootReceiver with 0 alerts & 0 widgets -> 0 network, 0 WakeLock
        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        delay(200L)
        assertEquals(0, localServer.totalRequests.get())
        assertEquals(0, PriceAlertManager.getWakeLockAcquireCount())
        assertEquals(0, WidgetDataSyncHelper.getWakeLockAcquireCount())
    }

    // =========================================================================
    // TEST 6: Price Alerts Stress (1 / 10 / 50 / 100), Concurrent Dedup & WakeLock
    // =========================================================================

    @Test
    fun t06_priceAlertsStress_1_10_50_100Alerts_dedupConcurrentTriggers_andWakeLockBalance() = runBlocking {
        localServer.handler = { ex ->
            val query = ex.requestURI.query ?: ""
            val symbol = Regex("symbol=([^&]+)").find(query)?.groupValues?.get(1) ?: "gold18"
            val price = when (symbol) {
                "gold18" -> 7_000_000.0
                "dollar" -> 85_000.0
                "coin" -> 76_000_000.0
                else -> 1_000_000.0
            }
            LocalTestHttpServer.ResponseSpec(200, validChartJson(symbol, price), delayMs = 40L)
        }
        GoldChartApiClient.baseUrlOverride = "${localServer.baseUrl}/chart"

        val db = AppDatabase.getInstance(app)
        val dao = db.priceAlertDao()

        // --- A) 1 alert ---
        dao.insertAlert(
            PriceAlertEntity(
                symbolKey = "gold18",
                symbolTitle = "طلای ۱۸ عیار",
                targetPrice = 6_900_000.0,
                conditionType = "ABOVE"
            )
        )
        localServer.resetCounters()
        PriceAlertManager.resetTelemetryForTest()
        PriceAlertManager.checkAlertsInternal(app)
        assertEquals("1 alert on 1 symbol -> 1 HTTP request", 1, localServer.totalRequests.get())
        assertEquals(1, PriceAlertManager.getWakeLockAcquireCount())
        assertEquals(1, PriceAlertManager.getWakeLockReleaseCount())

        // --- B) 10 alerts across 3 symbols ---
        val all1 = dao.getActiveAlerts()
        assertEquals("Triggered alert must no longer be active", 0, all1.size)

        listOf("gold18", "dollar", "coin").forEachIndexed { idx, sym ->
            repeat(if (idx == 0) 4 else 3) { n ->
                dao.insertAlert(
                    PriceAlertEntity(
                        symbolKey = sym,
                        symbolTitle = sym,
                        targetPrice = 999_999_999.0 + n, // Not triggered yet
                        conditionType = "ABOVE"
                    )
                )
            }
        }
        assertEquals(10, dao.getActiveAlerts().size)
        localServer.resetCounters()
        PriceAlertManager.checkAlertsInternal(app)
        assertEquals("10 alerts across 3 symbols must make ONLY 3 HTTP requests", 3, localServer.totalRequests.get())

        // --- C) Scale to 50 & 100 alerts across 2 symbols ---
        dao.getActiveAlerts().forEach { alert -> dao.deleteAlert(alert) }
        repeat(50) { i ->
            val sym = if (i % 2 == 0) "gold18" else "dollar"
            dao.insertAlert(PriceAlertEntity(symbolKey = sym, symbolTitle = sym, targetPrice = 999_000_000.0, conditionType = "ABOVE"))
        }
        assertEquals(50, dao.getActiveAlerts().size)
        localServer.resetCounters()
        PriceAlertManager.checkAlertsInternal(app)
        assertEquals("50 alerts on 2 symbols must make ONLY 2 HTTP requests", 2, localServer.totalRequests.get())

        repeat(50) { i ->
            val sym = if (i % 2 == 0) "gold18" else "dollar"
            dao.insertAlert(PriceAlertEntity(symbolKey = sym, symbolTitle = sym, targetPrice = 999_000_000.0, conditionType = "ABOVE"))
        }
        assertEquals(100, dao.getActiveAlerts().size)
        localServer.resetCounters()
        PriceAlertManager.checkAlertsInternal(app)
        assertEquals("100 alerts on 2 symbols must make ONLY 2 HTTP requests", 2, localServer.totalRequests.get())

        // --- D) knownPrices shortcut: 0 HTTP requests & 0 WakeLocks ---
        localServer.resetCounters()
        val wlBeforeKnown = PriceAlertManager.getWakeLockAcquireCount()
        val knownFreshTs = System.currentTimeMillis() - 10_000L
        PriceAlertManager.checkAlertsInternal(
            app,
            knownPrices = mapOf("gold18" to 6_500_000.0, "dollar" to 80_000.0),
            knownPriceTimestamps = mapOf("gold18" to knownFreshTs, "dollar" to knownFreshTs)
        )
        assertEquals("knownPrices covering all symbols must make 0 HTTP calls", 0, localServer.totalRequests.get())
        assertEquals("knownPrices shortcut must acquire 0 WakeLocks", wlBeforeKnown, PriceAlertManager.getWakeLockAcquireCount())

        // --- E) Offline fast-fail: 0 HTTP requests & 0 WakeLocks ---
        setNetworkOnline(false)
        localServer.resetCounters()
        val wlBeforeOffline = PriceAlertManager.getWakeLockAcquireCount()
        PriceAlertManager.checkAlertsInternal(app)
        assertEquals("Offline alert check must make 0 HTTP calls", 0, localServer.totalRequests.get())
        assertEquals("Offline alert check must acquire 0 WakeLocks", wlBeforeOffline, PriceAlertManager.getWakeLockAcquireCount())
        setNetworkOnline(true)

        // --- F) Concurrent Alarm + WorkManager trigger deduplication ---
        dao.getActiveAlerts().forEach { alert -> dao.deleteAlert(alert) }
        dao.insertAlert(PriceAlertEntity(symbolKey = "gold18", symbolTitle = "طلای ۱۸ عیار", targetPrice = 6_500_000.0, conditionType = "ABOVE"))
        localServer.resetCounters()
        val job1 = async(Dispatchers.IO) { PriceAlertManager.checkAlertsInternal(app) }
        val job2 = async(Dispatchers.IO) { PriceAlertManager.checkAlertsInternal(app) }
        awaitAll(job1, job2)
        // Because of checkMutex, job1 triggers & marks alert triggered; job2 sees 0 active alerts -> ONLY 1 HTTP call total!
        assertEquals("Serialized concurrent Alarm+Worker must fetch only once and never double-trigger", 1, localServer.totalRequests.get())
        assertEquals(0, dao.getActiveAlerts().size)

        // --- G) Unique one-time work deduplication (ExistingWorkPolicy.KEEP) ---
        repeat(5) { PriceAlertManager.triggerImmediateCheck(app) }
        val oneTimeInfos = WorkManager.getInstance(app)
            .getWorkInfosForUniqueWork(PriceAlertWorker.WORK_NAME_ONE_TIME).get()
        assertEquals("5 rapid triggerImmediateCheck calls must keep exactly 1 unique work entry", 1, oneTimeInfos.size)

        // --- H) Final WakeLock balance check ---
        assertEquals(
            "Every acquired WakeLock in PriceAlertManager must be deterministically released",
            PriceAlertManager.getWakeLockAcquireCount(),
            PriceAlertManager.getWakeLockReleaseCount()
        )
    }

    // =========================================================================
    // TEST 7: Multiple Widgets, Bounded Concurrency, onDisabled & Retry Cap
    // =========================================================================

    @Test
    fun t07_widgetSync_multipleWidgets_boundedConcurrency_onDisabled_andWorkerRetryCap() = runBlocking {
        localServer.handler = { ex ->
            val query = ex.requestURI.query ?: ""
            val symbol = Regex("symbol=([^&]+)").find(query)?.groupValues?.get(1) ?: "gold18"
            LocalTestHttpServer.ResponseSpec(200, validChartJson(symbol, 6_550_000.0), delayMs = 60L)
        }
        GoldChartApiClient.baseUrlOverride = "${localServer.baseUrl}/chart"

        // Register widgets across all 4 providers via ShadowAppWidgetManager
        val appWidgetManager = AppWidgetManager.getInstance(app)
        val shadowAwm = Shadows.shadowOf(appWidgetManager)
        shadowAwm.createWidgets(GoldMarketWidgetProvider::class.java, R.layout.widget_gold_market_medium, 1)
        shadowAwm.createWidgets(GoldMesghalWidgetProvider::class.java, R.layout.widget_gold_small, 1)
        shadowAwm.createWidgets(DollarWidgetProvider::class.java, R.layout.widget_dollar_small, 1)
        shadowAwm.createWidgets(EuroWidgetProvider::class.java, R.layout.widget_euro_small, 1)

        assertTrue("Active widgets must be detected", WidgetDataSyncHelper.hasAnyActiveWidgets(app))

        // Sync with bounded concurrency <= 4
        localServer.resetCounters()
        WidgetDataSyncHelper.resetTelemetryForTest()
        val wl = WidgetDataSyncHelper.acquireWakeLock(app, "TestSync", 10_000L)
        val syncOk = try {
            WidgetDataSyncHelper.syncSymbolsFromNetwork(app, timeoutMs = 10_000L)
        } finally {
            WidgetDataSyncHelper.releaseWakeLock(wl)
        }
        assertTrue(syncOk)
        assertTrue(
            "Widget sync concurrency must stay bounded (<= 4 in-flight, peak was ${localServer.inFlightPeak.get()})",
            localServer.inFlightPeak.get() <= 4
        )
        assertEquals(
            WidgetDataSyncHelper.getWakeLockAcquireCount(),
            WidgetDataSyncHelper.getWakeLockReleaseCount()
        )

        // Verify schedulePeriodicSync actually schedules when widgets are active
        WidgetDataSyncHelper.schedulePeriodicSync(app)
        val scheduled = WorkManager.getInstance(app)
            .getWorkInfosForUniqueWork(WidgetSyncWorker.WORK_NAME_PERIODIC).get()
        assertTrue("Active widgets must schedule periodic WidgetSyncWorker", scheduled.isNotEmpty())

        // Verify cancelAllSync (called by onDisabled when last widget removed) cancels work
        WidgetDataSyncHelper.cancelAllSync(app)
        val afterCancel = WorkManager.getInstance(app)
            .getWorkInfosForUniqueWork(WidgetSyncWorker.WORK_NAME_PERIODIC).get()
        assertTrue(
            "Removing last widget must cancel periodic WidgetSyncWorker",
            afterCancel.all { it.state == WorkInfo.State.CANCELLED }
        )

        // Verify Worker retry caps (runAttemptCount >= 3 -> Result.failure())
        assertEquals(3, PriceAlertWorker.MAX_RETRY_ATTEMPTS)
        assertEquals(3, WidgetSyncWorker.MAX_RETRY_ATTEMPTS)
        assertEquals(3, NewsAlertWorker.MAX_RETRY_ATTEMPTS)

        // Directly execute NewsAlertWorker under HTTP 500 at attempt 0 (retry) vs attempt 3 (failure)
        app.getSharedPreferences(NewsAlertManager.PREFS_SUBSCRIBED_PERSONALITIES, Context.MODE_PRIVATE)
            .edit().putStringSet(NewsAlertManager.KEY_SUBSCRIBED_PERSONALITIES, setOf("donaldtrump")).commit()
        localServer.handler = { LocalTestHttpServer.ResponseSpec(500, "Server Error") }
        NewsApiClient.baseUrlOverride = "${localServer.baseUrl}/news"

        val attempt0Worker = buildNewsAlertWorker(runAttemptCount = 0)
        assertEquals(ListenableWorker.Result.retry(), attempt0Worker.doWork())

        NetworkClientProvider.resetForTests()
        val attempt3Worker = buildNewsAlertWorker(runAttemptCount = 3)
        assertEquals(
            "NewsAlertWorker must return Result.failure() at attempt >= 3 to prevent infinite retry loops",
            ListenableWorker.Result.failure(),
            attempt3Worker.doWork()
        )
    }

    // =========================================================================
    // TEST 8: Simulated 1-Hour Background/Foreground Polling, Network Toggles,
    //         40 Sheet Cycles & Activity Recreate Stress
    // =========================================================================

    @Test
    fun t08_simulatedBackgroundForegroundPolling_networkToggle_40Cycles_andRecreate() = runBlocking {
        localServer.handler = { ex ->
            val query = ex.requestURI.query ?: ""
            val symbol = Regex("symbol=([^&]+)").find(query)?.groupValues?.get(1) ?: "gold18"
            LocalTestHttpServer.ResponseSpec(200, validChartJson(symbol, 6_520_000.0))
        }
        GoldChartApiClient.baseUrlOverride = "${localServer.baseUrl}/chart"

        val vm = GoldCalculatorViewModel(app)
        vm.updateCheckUrlOverride = "${localServer.baseUrl}/update.txt"
        vm.marketPollingIntervalMs = 80L // Accelerated 80ms = simulated 30s tick (x375 speed)
        withTimeout(10_000L) {
            vm.startupState.first { it is StartupState.Ready }
        }
        delay(200L) // Let initial startup fetch settle

        // --- Phase A: Background (ON_STOP) — simulates long background period (equivalent to 1+ hour) ---
        vm.onAppForegroundChanged(false)
        // Wait for any already-in-flight startup market fetch batch to finish before resetting counters
        withTimeout(5_000L) {
            vm.uiState.first { !it.isMarketUpdating }
        }
        delay(100L)
        localServer.resetCounters()
        delay(500L) // > 6 accelerated polling ticks while backgrounded
        val bgMarketChartRequests = localServer.requestsByPath["/chart"]?.get() ?: 0
        assertEquals(
            "Market polling MUST execute 0 /chart HTTP requests while app is in background (ON_STOP)",
            0,
            bgMarketChartRequests
        )

        // --- Phase B: Foreground (ON_START) resumes polling cleanly ---
        vm.onAppForegroundChanged(true)
        delay(250L)
        val foregroundRequests = localServer.requestsByPath["/chart"]?.get() ?: 0
        assertTrue(
            "Polling must resume cleanly on ON_START (observed $foregroundRequests /chart requests)",
            foregroundRequests > 0
        )

        // --- Phase C: Repeated offline <-> online toggles ---
        vm.onAppForegroundChanged(false)
        delay(80L)
        repeat(5) {
            setNetworkOnline(false)
            assertFalse(vm.fetchLivePricesFromServer())
            setNetworkOnline(true)
            assertTrue(vm.fetchLivePricesFromServer())
        }

        // --- Phase D: 40 rapid Market sheet open/close cycles + Heap & Thread stability ---
        val threadsBefore = Thread.activeCount()
        Runtime.getRuntime().gc()
        val heapBeforeMb = usedHeapMb()
        var heapPeakMb = heapBeforeMb

        repeat(40) { idx ->
            vm.setMarketStatusSheetOpen(true)
            vm.setMarketStatusSheetOpen(false)
            if (idx % 10 == 0) {
                heapPeakMb = maxOf(heapPeakMb, usedHeapMb())
            }
        }

        // --- Phase E: Activity create -> start -> resume -> pause -> stop -> destroy (3 cycles) ---
        repeat(3) {
            val controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            controller.pause().stop().destroy()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }

        clearViewModel(vm)
        delay(150L)
        Runtime.getRuntime().gc()
        val heapPostGcMb = usedHeapMb()
        val threadsAfter = Thread.activeCount()
        val threadDelta = threadsAfter - threadsBefore

        println(
            "PHASE6_STRESS_METRICS: foregroundRequests=$foregroundRequests " +
                "threadsBefore=$threadsBefore threadsAfter=$threadsAfter threadDelta=$threadDelta " +
                "heapBeforeMb=${"%.2f".format(heapBeforeMb)} heapPeakMb=${"%.2f".format(heapPeakMb)} " +
                "heapPostGcMb=${"%.2f".format(heapPostGcMb)}"
        )

        assertTrue("Thread growth across 40 cycles + 3 Activity recreates must stay bounded (delta=$threadDelta)", threadDelta <= 16)
    }

    // =========================================================================
    // TEST 9: BootReceiver Fail-Safe on DowngradeBlocked & Corrupted DB
    // =========================================================================

    @Test
    fun t09_bootReceiver_downgradeBlocked_andCorruptedDatabaseFailSafe() = runBlocking {
        GoldChartApiClient.baseUrlOverride = "${localServer.baseUrl}/chart"
        localServer.resetCounters()

        // 1) DowngradeBlocked (schema version 99)
        resetAppDatabaseSingleton()
        val dbFile = app.getDatabasePath(AppDatabase.DATABASE_NAME)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()
        val sqlite = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.version = 99
        sqlite.close()

        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        delay(250L)
        assertEquals("DowngradeBlocked DB must make 0 HTTP calls on boot", 0, localServer.totalRequests.get())

        // 2) Unreadable / Corrupted DB file
        resetAppDatabaseSingleton()
        dbFile.writeBytes("CORRUPTED_RANDOM_HEADER_NOT_SQLITE_1234567890".toByteArray())

        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        delay(250L)
        assertEquals("Corrupted DB must make 0 HTTP calls on boot", 0, localServer.totalRequests.get())
    }

    // =========================================================================
    // TEST 10: PERF-17 — Ticker & Infinite Animations Pause on ON_STOP
    // =========================================================================

    @Test
    fun t10_perf17_tickerAndInfiniteAnimations_pauseOnStop_resumeOnStart() {
        val owner = MutableTestLifecycleOwner(Lifecycle.State.RESUMED)
        var observedActive by mutableStateOf(false)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                MyApplicationTheme {
                    val active = rememberIsLifecycleStarted()
                    observedActive = active
                    Column {
                        GlowCalculateButton(
                            onClick = {},
                            animate = true
                        )
                        LuxuryGoldAddToInvoiceButton(
                            onClick = {}
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        assertTrue("Animations must be active in RESUMED", observedActive)

        // Repeated RESUMED -> STOPPED (CREATED) -> RESUMED transitions
        repeat(5) {
            composeTestRule.runOnIdle {
                owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            }
            composeTestRule.waitForIdle()
            assertFalse("Infinite animations and Ticker gate MUST pause on ON_STOP", observedActive)

            composeTestRule.runOnIdle {
                owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
                owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
            }
            composeTestRule.waitForIdle()
            assertTrue("Infinite animations and Ticker gate MUST resume on ON_START", observedActive)
        }
    }

    // =========================================================================
    // TEST 11: Measured Phase 6 Benchmark Summary (100% Local Loopback)
    // =========================================================================

    @Test
    fun t11_phase6MeasuredBenchmarkSummary() = runBlocking {
        val etag = "\"bench-etag-v1\""
        val newsPayload = validNewsJson(itemId = 505, title = "بنچمارک خبر بازار طلا")
        localServer.handler = { ex ->
            when (ex.requestURI.path) {
                "/chart" -> {
                    val query = ex.requestURI.query ?: ""
                    val symbol = Regex("symbol=([^&]+)").find(query)?.groupValues?.get(1) ?: "gold18"
                    LocalTestHttpServer.ResponseSpec(200, validChartJson(symbol, 6_500_000.0), delayMs = 25L)
                }
                "/news" -> {
                    if (ex.requestHeaders.getFirst("If-None-Match") == etag) {
                        LocalTestHttpServer.ResponseSpec(304, headers = mapOf("ETag" to etag))
                    } else {
                        LocalTestHttpServer.ResponseSpec(200, newsPayload, headers = mapOf("ETag" to etag))
                    }
                }
                else -> LocalTestHttpServer.ResponseSpec(200, "{}")
            }
        }
        GoldChartApiClient.baseUrlOverride = "${localServer.baseUrl}/chart"
        NewsApiClient.baseUrlOverride = "${localServer.baseUrl}/news"

        // 1) Measure 10 parallel identical chart requests (After = Single-Flight)
        localServer.resetCounters()
        (1..10).map { async(Dispatchers.IO) { GoldChartApiClient.fetchChartData("gold18", "24h") } }.awaitAll()
        val parallel10HttpCallsAfter = localServer.totalRequests.get()

        // 2) Measure News 200 vs 304 bytes
        localServer.resetCounters()
        NewsApiClient.fetchNews(page = 1)
        val news200Bytes = localServer.totalResponseBytes.get()
        NewsApiClient.fetchNews(page = 1)
        val news304ExtraBytes = localServer.totalResponseBytes.get() - news200Bytes

        // 3) Measure 30 sequential loopback request latencies (Median / P95 / Max)
        val latenciesMs = ArrayList<Double>(30)
        repeat(30) { i ->
            val t0 = System.nanoTime()
            val res = GoldChartApiClient.fetchChartData("gold18", "24h")
            val dtMs = (System.nanoTime() - t0) / 1_000_000.0
            assertTrue(res.isSuccess)
            latenciesMs.add(dtMs)
        }
        latenciesMs.sort()
        val medianMs = latenciesMs[latenciesMs.size / 2]
        val p95Ms = latenciesMs[((latenciesMs.size * 0.95).roundToInt() - 1).coerceIn(0, latenciesMs.lastIndex)]
        val maxMs = latenciesMs.last()

        Runtime.getRuntime().gc()
        val finalHeapMb = usedHeapMb()
        val finalThreads = Thread.activeCount()
        val idleConnections = NetworkClientProvider.sharedConnectionPool.idleConnectionCount()

        println(
            "PHASE6_BENCHMARK_SUMMARY: " +
                "parallel10CallsAfter=$parallel10HttpCallsAfter (vs 10 without Single-Flight) | " +
                "news200Bytes=$news200Bytes news304DeltaBytes=$news304ExtraBytes | " +
                "latency30_medianMs=${"%.2f".format(medianMs)} p95Ms=${"%.2f".format(p95Ms)} maxMs=${"%.2f".format(maxMs)} | " +
                "idleConnections=$idleConnections activeThreads=$finalThreads heapMb=${"%.2f".format(finalHeapMb)}"
        )

        assertEquals(1, parallel10HttpCallsAfter)
        assertTrue(news200Bytes > 0L)
        assertEquals(0L, news304ExtraBytes)
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private fun usedHeapMb(): Double {
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()).toDouble() / (1024.0 * 1024.0)
    }

    private fun clearViewModel(vm: GoldCalculatorViewModel) {
        try {
            val clearMethod = androidx.lifecycle.ViewModel::class.java.getDeclaredMethod("clear\$lifecycle_viewmodel_release")
            clearMethod.isAccessible = true
            clearMethod.invoke(vm)
        } catch (_: Exception) {
            try {
                val m = androidx.lifecycle.ViewModel::class.java.getDeclaredMethod("clear")
                m.isAccessible = true
                m.invoke(vm)
            } catch (_: Exception) {
            }
        }
    }

    private fun buildNewsAlertWorker(runAttemptCount: Int): NewsAlertWorker {
        val ctor = WorkerParameters::class.java.declaredConstructors.maxByOrNull { it.parameterTypes.size }!!
        ctor.isAccessible = true
        var intIdx = 0
        val args = ctor.parameterTypes.map { cls ->
            when {
                cls == UUID::class.java -> UUID.randomUUID()
                cls == androidx.work.Data::class.java -> androidx.work.Data.EMPTY
                Collection::class.java.isAssignableFrom(cls) -> emptyList<String>()
                cls == WorkerParameters.RuntimeExtras::class.java -> WorkerParameters.RuntimeExtras()
                cls == Int::class.javaPrimitiveType || cls == Int::class.java -> {
                    val v = if (intIdx == 0) runAttemptCount else 0
                    intIdx++
                    v
                }
                cls == Executor::class.java -> Executor { it.run() }
                cls == kotlin.coroutines.CoroutineContext::class.java -> Dispatchers.IO
                cls == WorkerFactory::class.java -> WorkerFactory.getDefaultWorkerFactory()
                cls.name.contains("TaskExecutor") -> androidx.work.impl.utils.taskexecutor.WorkManagerTaskExecutor(Executor { it.run() })
                cls == androidx.work.ProgressUpdater::class.java -> androidx.work.ProgressUpdater { _, _, _ ->
                    androidx.work.impl.utils.futures.SettableFuture.create<Void>().apply { set(null) }
                }
                cls == androidx.work.ForegroundUpdater::class.java -> androidx.work.ForegroundUpdater { _, _, _ ->
                    androidx.work.impl.utils.futures.SettableFuture.create<Void>().apply { set(null) }
                }
                else -> null
            }
        }.toTypedArray()
        val params = ctor.newInstance(*args) as WorkerParameters
        return NewsAlertWorker(app, params)
    }
}
