package com.example

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.example.data.alert.PriceAlertManager
import com.example.data.api.GoldChartApiClient
import com.example.data.api.NetworkClientProvider
import com.example.data.api.SingleFlightGroup
import com.example.data.db.AppDatabase
import com.example.data.db.BankCalculatorEntity
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.MarketPriceEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.YieldCalculatorEntity
import com.example.data.model.PriceStatus
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.StartupState
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.File
import java.io.RandomAccessFile
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * مجموعه آزمون‌های تکمیلی و سخت‌گیرانه مرحله ششم (۱۰۰٪ آفلاین روی سرور Loopback محلی):
 * 1. تازگی قیمت هشدارها (عدم فعال شدن با کش قدیمی/آفلاین/خطای API/HTTP 200 قدیمی/بدون Timestamp/STALE/SAMPLE)
 * 2. لغو جزئی و کامل SingleFlightGroup + تفکیک کلید fast=true/false + ایزولاسیون Fallback در GoldChartApiClient
 * 3. ریست قطعی isMarketUpdating هنگام لغو + تفکیک lastSuccessful و lastAttempt + ادغام کلیک‌های متوالی Refresh
 * 4. هم‌پوشانی AlarmManager و WorkManager در حالت Non-Triggering + Timeout محدود Receiver + تاب‌آوری خطای موقت 429/5xx/Connection
 * 5. محافظت کامل تمامی متدهای باقی‌مانده DAO در GoldCalculatorViewModel و سخت‌سازی AppDatabase.getInstanceIfCompatible
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarPhase6HardeningTest {

    private lateinit var app: Application
    private lateinit var localServer: LocalLoopbackServer
    private var defaultActiveNetwork: android.net.Network? = null
    private val createdViewModels = mutableListOf<GoldCalculatorViewModel>()

    private fun createTrackedViewModel(): GoldCalculatorViewModel {
        val vm = GoldCalculatorViewModel(app)
        createdViewModels.add(vm)
        return vm
    }

    private fun clearViewModel(vm: GoldCalculatorViewModel) {
        try {
            vm.onAppForegroundChanged(false)
        } catch (_: Exception) {
        }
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

    private class LocalLoopbackServer {
        private val server: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 64)
        val port: Int get() = server.address.port
        val baseUrl: String get() = "http://127.0.0.1:$port"

        val totalRequests = AtomicInteger(0)
        val requestsBySymbol = ConcurrentHashMap<String, AtomicInteger>()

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
                val query = exchange.requestURI.rawQuery.orEmpty()
                val sym = query.split("&")
                    .firstOrNull { it.startsWith("symbol=") }
                    ?.substringAfter("symbol=")
                    .orEmpty()
                if (sym.isNotEmpty()) {
                    requestsBySymbol.computeIfAbsent(sym) { AtomicInteger(0) }.incrementAndGet()
                }
                try {
                    val spec = handler(exchange)
                    if (spec.delayMs > 0L) {
                        try {
                            Thread.sleep(spec.delayMs)
                        } catch (_: InterruptedException) {
                            return@createContext
                        }
                    }
                    val bytes = spec.body.toByteArray(Charsets.UTF_8)
                    spec.headers.forEach { (k, v) -> exchange.responseHeaders.add(k, v) }
                    exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                    exchange.sendResponseHeaders(spec.statusCode, bytes.size.toLong())
                    exchange.responseBody.use { os ->
                        os.write(bytes)
                    }
                } catch (_: Exception) {
                    // طبیعی است هنگام لغو سوکت توسط کلاینت
                } finally {
                    exchange.close()
                }
            }
        }

        fun start() = server.start()
        fun stop() = server.stop(0)

        fun resetCounts() {
            totalRequests.set(0)
            requestsBySymbol.clear()
        }
    }

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        resetAppDatabaseSingleton()
        deleteDatabaseFiles()

        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        defaultActiveNetwork = cm.activeNetwork
        setNetworkOnline(true)

        initWorkManagerForTest()

        localServer = LocalLoopbackServer()
        localServer.start()

        GoldChartApiClient.baseUrlOverride = "${localServer.baseUrl}/chart"
        NetworkClientProvider.resetForTests()
        PriceAlertManager.resetTelemetryForTest()
        GoldCalculatorViewModel.startupPhaseGateForTest = null
    }

    @After
    fun tearDown() {
        createdViewModels.forEach { clearViewModel(it) }
        createdViewModels.clear()
        GoldCalculatorViewModel.startupPhaseGateForTest = null
        GoldChartApiClient.baseUrlOverride = null
        NetworkClientProvider.resetForTests()
        PriceAlertManager.resetTelemetryForTest()
        setNetworkOnline(true)
        try {
            localServer.stop()
        } catch (_: Exception) {
        }
        resetAppDatabaseSingleton()
        deleteDatabaseFiles()
    }

    private fun initWorkManagerForTest() {
        try {
            WorkManager.getInstance(app)
        } catch (_: IllegalStateException) {
            val config = Configuration.Builder()
                .setMinimumLoggingLevel(Log.ERROR)
                .setExecutor(Executors.newFixedThreadPool(2))
                .setTaskExecutor(Executors.newFixedThreadPool(2))
                .build()
            WorkManager.initialize(app, config)
        }
    }

    private fun setNetworkOnline(online: Boolean) {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = Shadows.shadowOf(cm)
        val net = cm.activeNetwork ?: defaultActiveNetwork ?: return
        if (online) {
            val caps = ShadowNetworkCapabilities.newInstance()
            val shadowCaps = Shadows.shadowOf(caps)
            shadowCaps.addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowCaps.addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            shadowCaps.addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            shadowCm.setNetworkCapabilities(net, caps)
        } else {
            shadowCm.setNetworkCapabilities(net, null)
        }
    }

    private fun resetAppDatabaseSingleton() {
        try {
            val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
            field.isAccessible = true
            val existing = field.get(null) as? AppDatabase
            existing?.close()
            field.set(null, null)
        } catch (_: Exception) {
        }
        try {
            val verifiedField = AppDatabase::class.java.getDeclaredField("isVerifiedOpen")
            verifiedField.isAccessible = true
            verifiedField.setBoolean(null, false)
        } catch (_: Exception) {
        }
    }

    private fun getAppDatabaseSingletonOrNull(): AppDatabase? {
        return try {
            val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
            field.isAccessible = true
            field.get(null) as? AppDatabase
        } catch (_: Exception) {
            null
        }
    }

    private fun deleteDatabaseFiles() {
        val dbFile = app.getDatabasePath(AppDatabase.DATABASE_NAME)
        dbFile.delete()
        File(dbFile.absolutePath + "-wal").delete()
        File(dbFile.absolutePath + "-shm").delete()
        File(dbFile.absolutePath + "-journal").delete()
    }

    private fun buildChartJson(symbol: String, price: Double, timestampMs: Long?): String {
        val prev = (price * 0.99).toLong()
        val curr = price.toLong()
        return if (timestampMs != null) {
            val t0 = timestampMs - 60_000L
            """{"ok":true,"symbol":"$symbol","title":"$symbol","points":[{"p":$prev,"t":$t0},{"p":$curr,"t":$timestampMs}],"latest":{"p":$curr,"t":$timestampMs}}"""
        } else {
            """{"ok":true,"symbol":"$symbol","title":"$symbol","points":[{"p":$prev},{"p":$curr}],"latest":{"p":$curr}}"""
        }
    }

    private suspend fun awaitViewModelReady(vm: GoldCalculatorViewModel) {
        withTimeout(10_000L) {
            vm.startupState.first { it !is StartupState.Initializing }
        }
    }

    // =========================================================================
    // 1. Alert Price Freshness: کش قدیمی / آفلاین / شکست API هرگز هشدار را Trigger نمی‌کند
    // =========================================================================
    @Test
    fun test01_alertFreshness_oldCachedDbPrice_offlineAndApiFailure_neverTriggerAlert() = runBlocking {
        val db = AppDatabase.getInstanceIfCompatible(app)!!
        val now = System.currentTimeMillis()
        val fiveHoursAgo = now - (5L * 60L * 60L * 1000L)

        // کش قدیمی در دیتابیس که از آستانه هشدار عبور کرده است (۸.۵ میلیون > ۷ میلیون)
        db.marketPriceDao().insertOrUpdatePrice(
            MarketPriceEntity(
                symbolKey = "gold18",
                title = "طلای ۱۸ عیار",
                price = 8_500_000.0,
                priceFormatted = "8,500,000",
                changePercent = 1.2,
                sparklinePoints = "8400000,8500000",
                currency = "تومان",
                lastUpdatedTimestamp = fiveHoursAgo,
                sourceTimestamp = fiveHoursAgo,
                fetchTimestamp = fiveHoursAgo
            )
        )

        val alertId = db.priceAlertDao().insertAlert(
            PriceAlertEntity(
                symbolKey = "gold18",
                symbolTitle = "طلای ۱۸ عیار",
                targetPrice = 7_000_000.0,
                conditionType = "ABOVE",
                isEnabled = true,
                isTriggered = false,
                createdAt = now
            )
        )

        // الف) حالت آفلاین: صفر درخواست شبکه، صفر WakeLock، هشدار فعال بماند و کش آفلاین حفظ شود
        setNetworkOnline(false)
        val remainingOffline = PriceAlertManager.checkAlertsInternal(app)
        assertEquals("Offline check must keep 1 active alert", 1, remainingOffline)
        assertEquals("Offline check must make 0 HTTP requests", 0, localServer.totalRequests.get())
        assertEquals("Offline check must acquire 0 WakeLocks", 0, PriceAlertManager.getWakeLockAcquireCount())
        assertEquals("Offline stale DB price must NOT trigger alert", 0, PriceAlertManager.getTriggeredNotificationsCount())
        val afterOffline = db.priceAlertDao().getAllAlertsList().first { it.id == alertId }
        assertFalse("Alert must remain untriggered offline", afterOffline.isTriggered)
        assertTrue("Alert must remain enabled offline", afterOffline.isEnabled)
        assertEquals(8_500_000.0, db.marketPriceDao().getPriceBySymbol("gold18")!!.price, 0.01)

        // ب) حالت آنلاین با خطای سرور (HTTP 500): نباید به کش قدیمی DB تکیه کند و هشدار را Trigger کند
        setNetworkOnline(true)
        localServer.handler = { LocalLoopbackServer.ResponseSpec(500, """{"error":"server_down"}""") }
        val remainingOn500 = PriceAlertManager.checkAlertsInternal(app)
        assertEquals("API 500 failure must keep alert active", 1, remainingOn500)
        assertEquals("API 500 must NOT trigger alert from old DB cache", 0, PriceAlertManager.getTriggeredNotificationsCount())
        val after500 = db.priceAlertDao().getAllAlertsList().first { it.id == alertId }
        assertFalse("Alert must remain untriggered on HTTP 500", after500.isTriggered)
        assertTrue("Alert must remain enabled on HTTP 500", after500.isEnabled)
        // کش آفلاین در دیتابیس همچنان برای نمایش آفلاین دست‌نخورده باقی مانده است
        assertEquals(8_500_000.0, db.marketPriceDao().getPriceBySymbol("gold18")!!.price, 0.01)
    }

    // =========================================================================
    // 2. HTTP 200 با Timestamp قدیمی یا بدون Timestamp هرگز هشدار را Trigger نمی‌کند،
    //    و پس از بازگشت نرخ تازه دقیقاً یک‌بار Trigger می‌شود
    // =========================================================================
    @Test
    fun test02_alertFreshness_http200StaleOrMissingTimestamp_blockedUntilFreshQuoteArrives() = runBlocking {
        val db = AppDatabase.getInstanceIfCompatible(app)!!
        val now = System.currentTimeMillis()
        val alertId = db.priceAlertDao().insertAlert(
            PriceAlertEntity(
                symbolKey = "gold18",
                symbolTitle = "طلای ۱۸ عیار",
                targetPrice = 7_000_000.0,
                conditionType = "ABOVE",
                isEnabled = true,
                isTriggered = false,
                createdAt = now
            )
        )

        // الف) HTTP 200 با Timestamp قدیمی (۴ ساعت قبل)
        val fourHoursAgo = now - (4L * 60L * 60L * 1000L)
        localServer.handler = {
            LocalLoopbackServer.ResponseSpec(200, buildChartJson("gold18", 9_000_000.0, fourHoursAgo))
        }
        val remStale = PriceAlertManager.checkAlertsInternal(app)
        assertEquals(1, remStale)
        assertEquals(0, PriceAlertManager.getTriggeredNotificationsCount())
        val afterStale = db.priceAlertDao().getAllAlertsList().first { it.id == alertId }
        assertFalse("HTTP 200 with 4h-old timestamp must NOT trigger alert", afterStale.isTriggered)
        assertTrue("Alert must remain active after stale HTTP 200", afterStale.isEnabled)

        // ب) HTTP 200 بدون هیچ Timestamp معتبر (latestQuoteTimestamp == null)
        localServer.handler = {
            LocalLoopbackServer.ResponseSpec(200, buildChartJson("gold18", 9_200_000.0, null))
        }
        val remNoTs = PriceAlertManager.checkAlertsInternal(app)
        assertEquals(1, remNoTs)
        assertEquals(0, PriceAlertManager.getTriggeredNotificationsCount())
        val afterNoTs = db.priceAlertDao().getAllAlertsList().first { it.id == alertId }
        assertFalse("HTTP 200 without timestamp must NOT trigger alert", afterNoTs.isTriggered)
        assertTrue("Alert must remain active after timestamp-less HTTP 200", afterNoTs.isEnabled)

        // ج) بازگشت نرخ زنده و تازه (۳۰ ثانیه قبل) -> دقیقاً یک‌بار Trigger شود
        val freshTs = System.currentTimeMillis() - 30_000L
        localServer.handler = {
            LocalLoopbackServer.ResponseSpec(200, buildChartJson("gold18", 9_500_000.0, freshTs))
        }
        val remFresh = PriceAlertManager.checkAlertsInternal(app)
        assertEquals("Alert must trigger on fresh live quote leaving 0 active", 0, remFresh)
        assertEquals("Exactly one notification must fire", 1, PriceAlertManager.getTriggeredNotificationsCount())
        val afterFresh = db.priceAlertDao().getAllAlertsList().first { it.id == alertId }
        assertTrue("Alert must be marked triggered", afterFresh.isTriggered)
        assertFalse("Alert must be disabled after triggering once", afterFresh.isEnabled)

        // بررسی مجدد -> دیگر نباید Trigger شود
        PriceAlertManager.checkAlertsInternal(app)
        assertEquals("Alert must not trigger twice", 1, PriceAlertManager.getTriggeredNotificationsCount())
    }

    // =========================================================================
    // 3. ViewModel فقط نمادهای VALID و تازه را به سیستم هشدار می‌فرستد (نه STALE و SAMPLE)
    // =========================================================================
    @Test
    fun test03_viewModel_forwardsOnlyValidFreshPricesToAlerts_notStaleOrSample() = runBlocking {
        val db = AppDatabase.getInstanceIfCompatible(app)!!
        val now = System.currentTimeMillis()
        val staleTs = now - (4L * 60L * 60L * 1000L)
        val freshTs = now - 20_000L

        val goldAlertId = db.priceAlertDao().insertAlert(
            PriceAlertEntity(
                symbolKey = "gold18",
                symbolTitle = "طلای ۱۸ عیار",
                targetPrice = 20_000_000.0,
                conditionType = "ABOVE",
                isEnabled = true,
                isTriggered = false,
                createdAt = now
            )
        )
        val dollarAlertId = db.priceAlertDao().insertAlert(
            PriceAlertEntity(
                symbolKey = "dollar",
                symbolTitle = "دلار آزاد",
                targetPrice = 50_000.0,
                conditionType = "ABOVE",
                isEnabled = true,
                isTriggered = false,
                createdAt = now
            )
        )
        val eurAlertId = db.priceAlertDao().insertAlert(
            PriceAlertEntity(
                symbolKey = "eur",
                symbolTitle = "یورو",
                targetPrice = 50_000.0,
                conditionType = "ABOVE",
                isEnabled = true,
                isTriggered = false,
                createdAt = now
            )
        )

        localServer.handler = { exchange ->
            val q = exchange.requestURI.rawQuery.orEmpty()
            val sym = q.split("&").firstOrNull { it.startsWith("symbol=") }?.substringAfter("symbol=").orEmpty()
            when (sym) {
                "gold18" -> LocalLoopbackServer.ResponseSpec(200, buildChartJson("gold18", 25_000_000.0, freshTs))
                "dollar" -> LocalLoopbackServer.ResponseSpec(200, buildChartJson("dollar", 120_000.0, staleTs))
                "eur" -> LocalLoopbackServer.ResponseSpec(500, """{"error":"fail"}""")
                else -> LocalLoopbackServer.ResponseSpec(200, buildChartJson(sym, 100_000.0, freshTs))
            }
        }

        val vm = createTrackedViewModel()
        awaitViewModelReady(vm)
        val fetched = vm.fetchLivePricesFromServer()
        assertTrue("fetchLivePricesFromServer must succeed with VALID symbols", fetched)

        // صبر کوتاه برای اتمام checkAlertsNow پس‌زمینه
        withTimeout(5_000L) {
            while (db.priceAlertDao().getAllAlertsList().first { it.id == goldAlertId }.isTriggered.not()) {
                delay(40L)
            }
        }
        delay(150L)

        val items = vm.uiState.value.marketItems.associateBy { it.symbolKey }
        assertEquals(PriceStatus.VALID, items["gold18"]?.status)
        assertEquals(PriceStatus.STALE, items["dollar"]?.status)
        assertTrue(
            "eur must be SAMPLE or UNAVAILABLE on HTTP 500 without cache",
            items["eur"]?.status == PriceStatus.SAMPLE || items["eur"]?.status == PriceStatus.UNAVAILABLE
        )

        val alertsById = db.priceAlertDao().getAllAlertsList().associateBy { it.id }
        assertTrue("VALID gold18 alert MUST trigger", alertsById[goldAlertId]!!.isTriggered)
        assertFalse("STALE dollar alert MUST NOT trigger", alertsById[dollarAlertId]!!.isTriggered)
        assertTrue("STALE dollar alert MUST remain active", alertsById[dollarAlertId]!!.isEnabled)
        assertFalse("SAMPLE/failed eur alert MUST NOT trigger", alertsById[eurAlertId]!!.isTriggered)
        assertTrue("SAMPLE/failed eur alert MUST remain active", alertsById[eurAlertId]!!.isEnabled)
    }

    // =========================================================================
    // 4. SingleFlightGroup: لغو جزئی و لغو کامل + پاک‌سازی قطعی inFlight و Job
    // =========================================================================
    @Test
    fun test04_singleFlightGroup_partialCancelAndFullCancel_deterministicCleanup() = runBlocking {
        val group = SingleFlightGroup<String, String>()
        val executionCount = AtomicInteger(0)

        // الف) لغو جزئی: ۳ مصرف‌کننده هم‌زمان -> لغو یکی -> ۲ نفر دیگر با ۱ اجرا موفق می‌شوند
        val startedLatch = CompletableDeferred<Unit>()
        val releaseBlock = CompletableDeferred<Unit>()

        val job1 = launch(Dispatchers.IO) {
            group.execute("k1") {
                executionCount.incrementAndGet()
                startedLatch.complete(Unit)
                releaseBlock.await()
                "RESULT_K1"
            }
        }
        startedLatch.await()
        val d2 = async(Dispatchers.IO) {
            group.execute("k1") {
                executionCount.incrementAndGet()
                "SHOULD_NOT_RUN"
            }
        }
        val d3 = async(Dispatchers.IO) {
            group.execute("k1") {
                executionCount.incrementAndGet()
                "SHOULD_NOT_RUN"
            }
        }
        // صبر تا هر سه Waiter ثبت شوند
        withTimeout(3_000L) {
            while (group.getActiveWaitersCount("k1") < 3) delay(10L)
        }
        assertEquals(3, group.getActiveWaitersCount("k1"))

        // لغو مصرف‌کننده اول
        job1.cancelAndJoin()
        assertEquals(2, group.getActiveWaitersCount("k1"))
        assertEquals(1, group.getInFlightCount())

        // آزادسازی پاسخ -> دو مصرف‌کننده دیگر بدون مشکل نتیجه را دریافت می‌کنند
        releaseBlock.complete(Unit)
        assertEquals("RESULT_K1", d2.await())
        assertEquals("RESULT_K1", d3.await())
        assertEquals(1, executionCount.get())
        assertEquals(0, group.getInFlightCount())
        assertEquals(0, group.getActiveWaitersCount("k1"))

        // ب) لغو کامل: هر ۲ مصرف‌کننده لغو می‌شوند -> Job زیربنایی سریعاً لغو و inFlight پاک می‌شود
        val slowCancelled = AtomicBoolean(false)
        val slowStarted = CompletableDeferred<Unit>()
        val c1 = launch(Dispatchers.IO) {
            group.execute("k2") {
                slowStarted.complete(Unit)
                try {
                    delay(10_000L)
                    "TOO_LATE"
                } catch (e: CancellationException) {
                    slowCancelled.set(true)
                    throw e
                }
            }
        }
        slowStarted.await()
        val c2 = launch(Dispatchers.IO) {
            group.execute("k2") { "UNUSED" }
        }
        withTimeout(3_000L) {
            while (group.getActiveWaitersCount("k2") < 2) delay(10L)
        }

        val cancelStartMs = System.currentTimeMillis()
        c1.cancelAndJoin()
        assertFalse("Underlying job must still run while 1 waiter remains", slowCancelled.get())
        c2.cancelAndJoin()

        withTimeout(2_000L) {
            while (!slowCancelled.get()) delay(15L)
        }
        val cancelElapsedMs = System.currentTimeMillis() - cancelStartMs
        assertTrue("Cancelling last waiter must abort underlying job quickly (${cancelElapsedMs}ms)", cancelElapsedMs < 1_500L)
        assertEquals("inFlight must be empty immediately after last waiter cancels", 0, group.getInFlightCount())
        assertEquals(0, group.getActiveWaitersCount("k2"))

        // درخواست جدید روی همان کلید بلافاصله و بدون تداخل موفق می‌شود
        val nextResult = group.execute("k2") { "FRESH_AFTER_CANCEL" }
        assertEquals("FRESH_AFTER_CANCEL", nextResult)
        assertEquals(0, group.getInFlightCount())
    }

    // =========================================================================
    // 5. GoldChartApiClient: تفکیک کلید fast=true/false و ایزولاسیون کامل Fallback
    // =========================================================================
    @Test
    fun test05_goldChartApiClient_fastKeySeparation_andFallbackIsolation() = runBlocking {
        val freshTs = System.currentTimeMillis() - 10_000L
        val reqSeq = AtomicInteger(0)

        // الف) fast=false با تأخیر ۶۰۰ میلی‌ثانیه نباید جلوی fast=true را بگیرد
        localServer.handler = {
            val n = reqSeq.incrementAndGet()
            if (n == 1) {
                LocalLoopbackServer.ResponseSpec(200, buildChartJson("gold18", 24_000_000.0, freshTs), delayMs = 600L)
            } else {
                LocalLoopbackServer.ResponseSpec(200, buildChartJson("gold18", 24_000_000.0, freshTs), delayMs = 0L)
            }
        }

        val slowDeferred = async(Dispatchers.IO) {
            GoldChartApiClient.fetchChartData("gold18", "24h", fallbackBasePrice = 0.0, fast = false)
        }
        // صبر تا درخواست اول (fast=false) به سرور برسد
        withTimeout(2_000L) {
            while (reqSeq.get() < 1) delay(10L)
        }

        val fastStartMs = System.currentTimeMillis()
        val fastRes = GoldChartApiClient.fetchChartData("gold18", "24h", fallbackBasePrice = 0.0, fast = true)
        val fastElapsedMs = System.currentTimeMillis() - fastStartMs
        val slowRes = slowDeferred.await()

        assertTrue(fastRes.isSuccess)
        assertTrue(slowRes.isSuccess)
        assertEquals("fast=true and fast=false must use distinct SingleFlight keys", 2, localServer.totalRequests.get())
        assertTrue("fast=true must not be blocked behind slow fast=false (${fastElapsedMs}ms)", fastElapsedMs < 400L)

        // ب) ایزولاسیون Fallback بین دو تماس‌گیرنده هم‌زمان هنگام خطای سرور (HTTP 500)
        localServer.resetCounts()
        NetworkClientProvider.resetForTests()
        localServer.handler = {
            LocalLoopbackServer.ResponseSpec(500, """{"error":"boom"}""", delayMs = 150L)
        }

        val callerA = async(Dispatchers.IO) {
            GoldChartApiClient.fetchChartData("gold24", "24h", fallbackBasePrice = 1_111_000.0, fast = true)
        }
        val callerB = async(Dispatchers.IO) {
            GoldChartApiClient.fetchChartData("gold24", "24h", fallbackBasePrice = 2_222_000.0, fast = true)
        }
        val resA = callerA.await()
        val resB = callerB.await()

        assertFalse("Caller A must see failure", resA.isSuccess)
        assertFalse("Caller B must see failure", resB.isSuccess)
        assertEquals("Caller A must receive ONLY its own fallbackBasePrice", 1_111_000.0, resA.latestPrice, 0.01)
        assertEquals("Caller B must receive ONLY its own fallbackBasePrice", 2_222_000.0, resB.latestPrice, 0.01)
        assertEquals("Coalesced failing flight must issue only 1 HTTP call (fast=true maxAttempts=1)", 1, localServer.totalRequests.get())
    }

    // =========================================================================
    // 6. لغو Polling در ViewModel همیشه isMarketUpdating را false می‌کند،
    //    درخواست جدیدتر را خراب نمی‌کند و lastSuccessful را با خطا بازنویسی نمی‌کند
    // =========================================================================
    @Test
    fun test06_viewModelPolling_cancellationClearsSpinner_tokenSafe_andSeparatesSuccessVsAttempt() = runBlocking {
        val freshTs = System.currentTimeMillis() - 10_000L
        localServer.handler = { exchange ->
            val sym = exchange.requestURI.rawQuery.orEmpty().substringAfter("symbol=").substringBefore("&")
            LocalLoopbackServer.ResponseSpec(200, buildChartJson(sym, 23_500_000.0, freshTs), delayMs = 450L)
        }

        val vm = createTrackedViewModel()
        awaitViewModelReady(vm)
        vm.onAppForegroundChanged(false)
        // صبر تا استعلام اولیه loadCachedPricesFromDb به‌طور کامل اجرا و تمام شود، و توقف پولینگ خودکار
        withTimeout(8_000L) {
            while (vm.getLastSuccessfulMarketFetchEpochMs() == 0L || vm.uiState.value.isMarketUpdating) delay(20L)
        }
        assertFalse("Initial fetch must leave isMarketUpdating == false", vm.uiState.value.isMarketUpdating)

        // الف) لغو میان‌راه fetchLivePricesFromServer -> isMarketUpdating باید فوراً false شود
        val firstJob = launch(Dispatchers.IO) {
            vm.fetchLivePricesFromServer()
        }
        withTimeout(3_000L) {
            while (!vm.uiState.value.isMarketUpdating) delay(10L)
        }
        firstJob.cancelAndJoin()
        assertFalse("Cancelled fetch MUST reset isMarketUpdating to false", vm.uiState.value.isMarketUpdating)

        // ب) توکن‌محور بودن: درخواست ۱ لغو می‌شود و بلافاصله درخواست ۲ شروع می‌شود؛
        //    درخواست ۱ نباید isMarketUpdating درخواست ۲ را پاک کند
        val req1 = launch(Dispatchers.IO) { vm.fetchLivePricesFromServer() }
        withTimeout(3_000L) {
            while (!vm.uiState.value.isMarketUpdating) delay(10L)
        }
        req1.cancel()
        val req2 = async(Dispatchers.IO) { vm.fetchLivePricesFromServer() }
        withTimeout(3_000L) {
            while (!vm.uiState.value.isMarketUpdating) delay(10L)
        }
        assertTrue("Newer active request must keep isMarketUpdating == true", vm.uiState.value.isMarketUpdating)
        val req2Ok = req2.await()
        assertTrue(req2Ok)
        assertFalse("Completed newer request must reset isMarketUpdating == false", vm.uiState.value.isMarketUpdating)
        val successTsAfterReq2 = vm.getLastSuccessfulMarketFetchEpochMs()
        assertTrue("Successful fetch must record lastSuccessfulMarketFetchEpochMs", successTsAfterReq2 > 0L)

        // ج) شکست شبکه: lastMarketAttemptEpochMs به‌روز می‌شود اما lastSuccessfulMarketFetchEpochMs دست‌نخورده می‌ماند
        NetworkClientProvider.resetForTests()
        localServer.handler = { LocalLoopbackServer.ResponseSpec(500, """{"error":"down"}""") }
        delay(20L)
        val failedOk = vm.fetchLivePricesFromServer()
        assertFalse("All-500 response must return false", failedOk)
        assertFalse("Failed fetch must reset isMarketUpdating == false", vm.uiState.value.isMarketUpdating)
        assertEquals(
            "Failed fetch must NOT overwrite lastSuccessfulMarketFetchEpochMs",
            successTsAfterReq2,
            vm.getLastSuccessfulMarketFetchEpochMs()
        )
        assertTrue(
            "Failed fetch MUST advance lastMarketAttemptEpochMs to avoid tight retry loop",
            vm.getLastMarketAttemptEpochMs() >= successTsAfterReq2
        )
    }

    // =========================================================================
    // 7. ادغام کلیک‌های متوالی و سریع refreshMarketPricesManual() (عدم صف بی‌پایان)
    // =========================================================================
    @Test
    fun test07_viewModelManualRefresh_coalescesRapidClicks() = runBlocking {
        val freshTs = System.currentTimeMillis() - 10_000L
        val gold18Hits = AtomicInteger(0)
        localServer.handler = { exchange ->
            val sym = exchange.requestURI.rawQuery.orEmpty().substringAfter("symbol=").substringBefore("&")
            if (sym == "gold18") gold18Hits.incrementAndGet()
            LocalLoopbackServer.ResponseSpec(200, buildChartJson(sym, 23_800_000.0, freshTs), delayMs = 200L)
        }

        val vm = createTrackedViewModel()
        awaitViewModelReady(vm)
        vm.onAppForegroundChanged(false)
        // صبر تا fetch اولیه loadCachedPricesFromDb به‌طور کامل شروع و تمام شود
        withTimeout(8_000L) {
            while (vm.getLastSuccessfulMarketFetchEpochMs() == 0L || vm.uiState.value.isMarketUpdating) delay(20L)
        }
        gold18Hits.set(0)
        localServer.resetCounts()

        // ۶ کلیک سریع و متوالی کاربر روی دکمه بروزرسانی دستی
        repeat(6) {
            vm.refreshMarketPricesManual()
        }

        withTimeout(5_000L) {
            while (!vm.uiState.value.isMarketUpdating && gold18Hits.get() == 0) delay(15L)
        }
        withTimeout(8_000L) {
            while (vm.uiState.value.isMarketUpdating) delay(25L)
        }
        delay(100L)

        assertEquals(
            "6 rapid manual refresh clicks must coalesce into 1 fetch cycle (1 gold18 HTTP request)",
            1,
            gold18Hits.get()
        )
    }

    // =========================================================================
    // 8. هم‌پوشانی AlarmManager و WorkManager حتی در حالت Non-Triggering ->
    //    دقیقاً ۱ درخواست HTTP به ازای هر نماد و ۱ WakeLock متوازن
    // =========================================================================
    @Test
    fun test08_overlappingAlarmAndWorker_nonTriggeringAlerts_singleHttpPerSymbolAndBalancedWakeLock() = runBlocking {
        val db = AppDatabase.getInstanceIfCompatible(app)!!
        val now = System.currentTimeMillis()

        // ۵ هشدار فعال روی ۲ نماد که هیچ‌کدام Trigger نمی‌شوند (هدف بسیار بالا)
        repeat(3) { idx ->
            db.priceAlertDao().insertAlert(
                PriceAlertEntity(
                    symbolKey = "gold18",
                    symbolTitle = "طلای ۱۸ عیار $idx",
                    targetPrice = 999_999_999.0,
                    conditionType = "ABOVE",
                    isEnabled = true,
                    isTriggered = false,
                    createdAt = now
                )
            )
        }
        repeat(2) { idx ->
            db.priceAlertDao().insertAlert(
                PriceAlertEntity(
                    symbolKey = "dollar",
                    symbolTitle = "دلار $idx",
                    targetPrice = 999_999_999.0,
                    conditionType = "ABOVE",
                    isEnabled = true,
                    isTriggered = false,
                    createdAt = now
                )
            )
        }

        val freshTs = now - 15_000L
        localServer.handler = { exchange ->
            val sym = exchange.requestURI.rawQuery.orEmpty().substringAfter("symbol=").substringBefore("&")
            LocalLoopbackServer.ResponseSpec(200, buildChartJson(sym, 23_000_000.0, freshTs), delayMs = 200L)
        }

        // اجرای هم‌زمان Alarm و WorkManager
        val results = listOf(
            async(Dispatchers.IO) { PriceAlertManager.checkAlertsInternal(app) },
            async(Dispatchers.IO) { PriceAlertManager.checkAlertsInternal(app) }
        ).awaitAll()

        assertEquals(listOf(5, 5), results)
        assertEquals("gold18 must be fetched EXACTLY once across overlapping Alarm+Worker", 1, localServer.requestsBySymbol["gold18"]?.get() ?: 0)
        assertEquals("dollar must be fetched EXACTLY once across overlapping Alarm+Worker", 1, localServer.requestsBySymbol["dollar"]?.get() ?: 0)
        assertEquals("Total HTTP requests must be 2 (1 per distinct symbol)", 2, localServer.totalRequests.get())
        assertEquals("WakeLock must be acquired once for coalesced background check", 1, PriceAlertManager.getWakeLockAcquireCount())
        assertEquals("WakeLock acquire/release must be strictly balanced", 1, PriceAlertManager.getWakeLockReleaseCount())
        assertEquals(0, PriceAlertManager.getTriggeredNotificationsCount())
    }

    // =========================================================================
    // 9. Timeout محدود Receiver در شبکه بسیار کند + تاب‌آوری خطای 429/503/Connection
    // =========================================================================
    @Test
    fun test09_receiverBoundedTimeout_andTransientErrorsNeverDisableAlerts() = runBlocking {
        val db = AppDatabase.getInstanceIfCompatible(app)!!
        val now = System.currentTimeMillis()
        val alertId = db.priceAlertDao().insertAlert(
            PriceAlertEntity(
                symbolKey = "gold18",
                symbolTitle = "طلای ۱۸ عیار",
                targetPrice = 20_000_000.0,
                conditionType = "ABOVE",
                isEnabled = true,
                isTriggered = false,
                createdAt = now
            )
        )

        // الف) سرور بسیار کند (۲.۵ ثانیه) با Timeout محدود ۱۸۰ms -> onComplete سریعاً صدا زده شود و Alarm بعدی زمان‌بندی بماند
        localServer.handler = {
            LocalLoopbackServer.ResponseSpec(200, buildChartJson("gold18", 25_000_000.0, now), delayMs = 2_500L)
        }
        val latch = CountDownLatch(1)
        val t0 = System.currentTimeMillis()
        PriceAlertManager.checkAlertsNow(
            context = app,
            timeoutMs = 180L,
            onComplete = { latch.countDown() }
        )
        assertTrue("Receiver checkAlertsNow callback must complete within bounded timeout", latch.await(2_000L, TimeUnit.MILLISECONDS))
        val elapsedMs = System.currentTimeMillis() - t0
        assertTrue("Bounded timeout must finish well before 2500ms server delay (${elapsedMs}ms)", elapsedMs < 1_500L)

        // صبر کوتاه برای اتمام finally و آزادسازی WakeLock پس از لغو
        withTimeout(2_000L) {
            while (PriceAlertManager.getWakeLockAcquireCount() != PriceAlertManager.getWakeLockReleaseCount()) {
                delay(20L)
            }
        }
        assertEquals(
            "WakeLock acquire == release after timeout cancellation",
            PriceAlertManager.getWakeLockAcquireCount(),
            PriceAlertManager.getWakeLockReleaseCount()
        )
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        assertTrue(
            "Next AlarmManager check must remain scheduled after timeout",
            Shadows.shadowOf(alarmManager).scheduledAlarms.isNotEmpty()
        )

        // ب) خطاهای موقت: HTTP 429 + Retry-After، HTTP 503، و پورت غیرقابل دسترس (Connection Failure)
        localServer.handler = {
            LocalLoopbackServer.ResponseSpec(
                statusCode = 429,
                body = """{"error":"rate_limited"}""",
                headers = mapOf("Retry-After" to "1")
            )
        }
        assertEquals(1, PriceAlertManager.checkAlertsInternal(app))
        assertTrue("Alert must stay active after HTTP 429", db.priceAlertDao().getAllAlertsList().first { it.id == alertId }.isEnabled)

        NetworkClientProvider.resetForTests()
        localServer.handler = { LocalLoopbackServer.ResponseSpec(503, """{"error":"unavailable"}""") }
        assertEquals(1, PriceAlertManager.checkAlertsInternal(app))
        assertTrue("Alert must stay active after HTTP 503", db.priceAlertDao().getAllAlertsList().first { it.id == alertId }.isEnabled)

        // خطای اتصال به پورت بسته (شبیه‌سازی قطع/تایم‌اوت سرور)
        NetworkClientProvider.resetForTests()
        val deadServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 1)
        val deadPort = deadServer.address.port
        deadServer.stop(0)
        GoldChartApiClient.baseUrlOverride = "http://127.0.0.1:$deadPort/chart"
        assertEquals(1, PriceAlertManager.checkAlertsInternal(app))
        assertTrue("Alert must stay active after connection failure", db.priceAlertDao().getAllAlertsList().first { it.id == alertId }.isEnabled)

        // ج) بازگشت سرور سالم با نرخ زنده و تازه -> هشدار بدون هیچ ازکارافتادگی دائمی Trigger می‌شود
        NetworkClientProvider.resetForTests()
        GoldChartApiClient.baseUrlOverride = "${localServer.baseUrl}/chart"
        val freshTs = System.currentTimeMillis() - 10_000L
        localServer.handler = {
            LocalLoopbackServer.ResponseSpec(200, buildChartJson("gold18", 26_000_000.0, freshTs))
        }
        val remAfterRecovery = PriceAlertManager.checkAlertsInternal(app)
        assertEquals(0, remAfterRecovery)
        val finalAlert = db.priceAlertDao().getAllAlertsList().first { it.id == alertId }
        assertTrue("Alert must trigger cleanly once transient errors recover", finalAlert.isTriggered)
    }

    // =========================================================================
    // 10. محافظت کامل متدهای باقی‌مانده DAO در ViewModel در حالت‌های:
    //     Initializing، DowngradeBlocked (نسخه ۹۹) و Error (خرابی عمیق SQLite)
    //     + سخت‌سازی AppDatabase.getInstanceIfCompatible
    // =========================================================================
    @Test
    fun test10_remainingViewModelDaoGuards_andDeepCorruptDbProtection() = runBlocking {
        val sampleItem = GoldItemEntity(
            id = 10L,
            barcode = "ZG-TEST-10",
            title = "انگشتر تست",
            goldType = "GOLD_18K",
            weight = 3.5,
            carat = 750,
            stoneWeight = 0.0,
            netWeight = 3.5,
            wagePercent = 8.0,
            wageAmount = 0L,
            purchasePricePerGram = 23_000_000L,
            status = GoldItemEntity.STATUS_AVAILABLE
        )
        val sampleCustomer = CustomerEntity(id = 20L, name = "مشتری تست", phone = "09120000000")
        val sampleCheque = ChequeEntity(
            id = 30L,
            type = ChequeEntity.TYPE_RECEIVABLE,
            chequeNumber = "123456",
            bankName = "ملی",
            accountHolder = "تست",
            amount = 10_000_000L,
            issueDateShamsi = "1404/01/01",
            dueDateShamsi = "1404/02/01",
            dueTimestamp = System.currentTimeMillis() + 86_400_000L,
            status = ChequeEntity.STATUS_IN_PROGRESS
        )
        val sampleAlert = PriceAlertEntity(
            id = 40L,
            symbolKey = "gold18",
            symbolTitle = "طلای ۱۸ عیار",
            targetPrice = 25_000_000.0,
            conditionType = "ABOVE"
        )

        fun invokeAllRemainingViewModelDaoMethods(vm: GoldCalculatorViewModel) {
            vm.updateInventoryItem(sampleItem)
            vm.updateInventoryItemLocation(10L, GoldItemEntity.LOCATION_SAFE)
            vm.updateMultipleItemsLocation(listOf(10L, 11L), GoldItemEntity.LOCATION_SAFE)
            vm.cancelMeltingBatch(10L)
            vm.returnItemToManufacturer(10L, "سازنده", "علت", 3.5, 0.0)
            vm.sendReturnedItemToWorkshop(10L, "کارگاه", "تعمیر", 3.5, 0.0)
            vm.completeWorkshopRepair(10L, 3.5, 0.0, GoldItemEntity.LOCATION_SHOWCASE, "")
            vm.deleteCustomer(sampleCustomer)
            vm.updateCustomerCreditNotes(50L, "یادداشت")
            vm.cancelManualCustomerCredit(50L)
            vm.settleAndCloseCustomerCredit(50L, "CASH", "")
            vm.updateCheque(sampleCheque)
            vm.deleteCheque(sampleCheque)
            vm.updateChequeStatus(sampleCheque, ChequeEntity.STATUS_PASSED)
            vm.toggleChequeAlarm(sampleCheque, false)
            vm.togglePriceAlert(40L, true)
            vm.deletePriceAlert(sampleAlert)
            vm.saveBankSettings(BankCalculatorEntity())
            vm.saveYieldSettings(YieldCalculatorEntity())
        }

        // الف) در حالت StartupState.Initializing (متوقف قبل از BEFORE_DB_OPEN):
        //      هیچ‌یک از متدهای باقی‌مانده نباید Room را زودهنگام باز کنند!
        val beforeDbOpenReached = CompletableDeferred<Unit>()
        val releaseDbOpen = CompletableDeferred<Unit>()
        GoldCalculatorViewModel.startupPhaseGateForTest = { phase ->
            if (phase == "BEFORE_DB_OPEN") {
                beforeDbOpenReached.complete(Unit)
                releaseDbOpen.await()
            }
        }

        val vmInit = createTrackedViewModel()
        withTimeout(5_000L) { beforeDbOpenReached.await() }
        assertTrue(vmInit.startupState.value is StartupState.Initializing)
        assertNull("AppDatabase INSTANCE must be null before BEFORE_DB_OPEN", getAppDatabaseSingletonOrNull())

        invokeAllRemainingViewModelDaoMethods(vmInit)
        delay(150L)
        assertNull(
            "Remaining ViewModel DAO methods MUST NOT open Room before StartupState.Ready",
            getAppDatabaseSingletonOrNull()
        )

        // آزادسازی startup -> باید بدون مشکل Ready شود
        releaseDbOpen.complete(Unit)
        awaitViewModelReady(vmInit)
        assertTrue("ViewModel must reach StartupState.Ready after gate release", vmInit.startupState.value is StartupState.Ready)
        clearViewModel(vmInit)
        createdViewModels.remove(vmInit)
        GoldCalculatorViewModel.startupPhaseGateForTest = null

        // ب) در حالت DowngradeBlocked (نسخه ۹۹):
        resetAppDatabaseSingleton()
        deleteDatabaseFiles()
        val dbFile = app.getDatabasePath(AppDatabase.DATABASE_NAME)
        dbFile.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
            sqlite.execSQL("PRAGMA user_version = 99")
            sqlite.execSQL("CREATE TABLE IF NOT EXISTS keep_me (id INTEGER PRIMARY KEY, val TEXT)")
            sqlite.execSQL("INSERT INTO keep_me (val) VALUES ('downgrade_protected')")
        }
        val downgradeBytesBefore = dbFile.readBytes()

        val vmDowngrade = createTrackedViewModel()
        awaitViewModelReady(vmDowngrade)
        assertTrue(
            "Schema 99 must produce DowngradeBlocked, got ${vmDowngrade.startupState.value}",
            vmDowngrade.startupState.value is StartupState.DowngradeBlocked
        )
        invokeAllRemainingViewModelDaoMethods(vmDowngrade)
        assertFalse(vmDowngrade.hasBackupableData())
        assertTrue(vmDowngrade.getAllDataForBackup().inventory.isEmpty())
        assertTrue(vmDowngrade.captureConsistentBackupSnapshot("test_op").inventory.isEmpty())
        assertTrue(vmDowngrade.getAllCustomersAndInvoicesForBackup().first.isEmpty())
        assertTrue(vmDowngrade.getInventoryReportData(null).allItems.isEmpty())
        assertEquals(0, vmDowngrade.estimateCurrentBackup().uniqueImagesCount)
        delay(150L)

        assertNull("DowngradeBlocked must NEVER create AppDatabase INSTANCE", getAppDatabaseSingletonOrNull())
        assertNull("getInstanceIfCompatible must return null on schema 99", AppDatabase.getInstanceIfCompatible(app))
        assertArrayEquals("Downgrade DB file must remain byte-for-byte untouched", downgradeBytesBefore, dbFile.readBytes())
        clearViewModel(vmDowngrade)
        createdViewModels.remove(vmDowngrade)

        // ج) خرابی عمیق SQLite (هدر ۱۰۰ بایتی سالم اما صفحات B-tree آسیب‌دیده):
        //    checkVersionCompatibility با PRAGMA quick_check(1) آن را کشف می‌کند،
        //    getInstanceIfCompatible مقدار null می‌دهد، Singleton ناموفق کش نمی‌شود و فایل خراب حفظ می‌گردد
        resetAppDatabaseSingleton()
        deleteDatabaseFiles()
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
            sqlite.execSQL("PRAGMA user_version = ${AppDatabase.DATABASE_VERSION}")
            sqlite.execSQL("CREATE TABLE test_corrupt (id INTEGER PRIMARY KEY, payload TEXT)")
            for (i in 1..60) {
                sqlite.execSQL("INSERT INTO test_corrupt (payload) VALUES ('${"X".repeat(200)}_$i')")
            }
        }
        // تخریب صفحات داده پس از هدر ۱۰۰ بایتی SQLite (بایت ۴۰۹۶ به بعد) درحالی‌که ۱۶ بایت هدر کاملاً سالم است
        RandomAccessFile(dbFile, "rw").use { raf ->
            val len = raf.length()
            assertTrue("Test DB file must span multiple pages (len=$len)", len >= 8192L)
            raf.seek(4096L)
            val garbage = ByteArray(4096) { 0x5A.toByte() }
            raf.write(garbage)
        }
        val deepCorruptBytesBefore = dbFile.readBytes()

        val compat = AppDatabase.checkVersionCompatibility(app)
        assertTrue(
            "Deep B-tree corruption must be detected by PRAGMA quick_check(1), got $compat",
            compat is AppDatabase.DatabaseCompatibility.UnreadableOrCorrupted
        )
        assertNull(
            "getInstanceIfCompatible must return null on deep corrupt DB",
            AppDatabase.getInstanceIfCompatible(app)
        )
        assertNull(
            "Failed open must NEVER cache a broken AppDatabase INSTANCE",
            getAppDatabaseSingletonOrNull()
        )
        assertArrayEquals(
            "Deep corrupt DB file must NEVER be deleted or modified",
            deepCorruptBytesBefore,
            dbFile.readBytes()
        )

        val vmCorrupt = createTrackedViewModel()
        awaitViewModelReady(vmCorrupt)
        assertTrue(
            "Deep corrupt DB must put ViewModel in StartupState.Error, got ${vmCorrupt.startupState.value}",
            vmCorrupt.startupState.value is StartupState.Error
        )
        invokeAllRemainingViewModelDaoMethods(vmCorrupt)
        assertFalse(vmCorrupt.hasBackupableData())
        assertTrue(vmCorrupt.getInventoryReportData(null).allItems.isEmpty())
        delay(150L)

        assertNull("StartupState.Error must NEVER cache AppDatabase INSTANCE", getAppDatabaseSingletonOrNull())
        assertArrayEquals(
            "Corrupt DB file must remain byte-for-byte intact after ViewModel calls",
            deepCorruptBytesBefore,
            dbFile.readBytes()
        )
    }

    // =========================================================================
    // 11. تست اختصاصی knownPriceTimestamps=null با قیمت عبورکرده از آستانه،
    //     تازگی در زمان واقعی ارزیابی هشدار، و قطع اینترنت در addPriceAlert/toggle
    // =========================================================================
    @Test
    fun test11_knownPriceTimestampsNull_crossedThreshold_blocksWithoutTimestampAndReEvaluatesAtEvalTime() = runBlocking {
        val db = AppDatabase.getInstanceIfCompatible(app)!!
        val alertDao = db.priceAlertDao()
        val marketDao = db.marketPriceDao()
        val baseTime = System.currentTimeMillis()
        var simulatedClock = baseTime
        PriceAlertManager.clockMsProvider = { simulatedClock }

        val alertId = alertDao.insertAlert(
            PriceAlertEntity(
                symbolKey = "gold18",
                symbolTitle = "طلای ۱۸ عیار",
                targetPrice = 7_000_000.0,
                conditionType = "ABOVE",
                isEnabled = true,
                isTriggered = false,
                createdAt = baseTime
            )
        )

        // الف) قیمت عبورکرده از آستانه با knownPriceTimestamps=null و بدون اجازه شبکه -> هرگز Trigger نشود
        localServer.totalRequests.set(0)
        localServer.requestsBySymbol.clear()
        val remNoNet = PriceAlertManager.checkAlertsInternal(
            context = app,
            knownPrices = mapOf("gold18" to 9_500_000.0),
            knownPriceTimestamps = null,
            allowNetworkFetchForMissingSymbols = false
        )
        assertEquals("Alert must remain active when knownPriceTimestamps is null and network disabled", 1, remNoNet)
        assertEquals(0, localServer.totalRequests.get())
        assertEquals(0, PriceAlertManager.getWakeLockAcquireCount())
        assertEquals(0, PriceAlertManager.getTriggeredNotificationsCount())
        assertFalse(alertDao.getAllAlertsList().first { it.id == alertId }.isTriggered)

        // ب) حالت آفلاین با کش قدیمی در DB و knownPriceTimestamps=null (حتی با allowNetworkFetch=true) -> هرگز Trigger نشود
        marketDao.insertOrUpdatePrice(
            MarketPriceEntity(
                symbolKey = "gold18",
                title = "طلای ۱۸ عیار",
                price = 9_500_000.0,
                priceFormatted = "9,500,000",
                changePercent = 1.0,
                sparklinePoints = "9400000,9500000",
                currency = "تومان",
                lastUpdatedTimestamp = baseTime - 3_600_000L,
                sourceTimestamp = baseTime - 3_600_000L,
                fetchTimestamp = baseTime - 3_600_000L
            )
        )
        setNetworkOnline(false)
        val remOfflineNullTs = PriceAlertManager.checkAlertsInternal(
            context = app,
            knownPrices = mapOf("gold18" to 9_500_000.0),
            knownPriceTimestamps = null,
            allowNetworkFetchForMissingSymbols = true
        )
        assertEquals(1, remOfflineNullTs)
        assertEquals(0, localServer.totalRequests.get())
        assertEquals(0, PriceAlertManager.getTriggeredNotificationsCount())
        assertFalse(alertDao.getAllAlertsList().first { it.id == alertId }.isTriggered)

        // ج) آنلاین با knownPriceTimestamps=null و allowNetworkFetch=true:
        //    ۱) پاسخ HTTP 200 بدون Timestamp نباید Trigger کند
        //    ۲) پاسخ تازه بعدی باید از شبکه دریافت شده و دقیقاً یک‌بار Trigger کند
        setNetworkOnline(true)
        localServer.handler = { LocalLoopbackServer.ResponseSpec(200, buildChartJson("gold18", 9_600_000.0, null)) }
        val remHttpNoTs = PriceAlertManager.checkAlertsInternal(
            context = app,
            knownPrices = mapOf("gold18" to 9_500_000.0),
            knownPriceTimestamps = null,
            allowNetworkFetchForMissingSymbols = true
        )
        assertEquals(1, remHttpNoTs)
        assertEquals(1, localServer.totalRequests.get())
        assertEquals(0, PriceAlertManager.getTriggeredNotificationsCount())
        assertFalse(alertDao.getAllAlertsList().first { it.id == alertId }.isTriggered)

        localServer.handler = { LocalLoopbackServer.ResponseSpec(200, buildChartJson("gold18", 9_700_000.0, simulatedClock - 15_000L)) }
        val remFreshNet = PriceAlertManager.checkAlertsInternal(
            context = app,
            knownPrices = mapOf("gold18" to 9_500_000.0),
            knownPriceTimestamps = null,
            allowNetworkFetchForMissingSymbols = true
        )
        assertEquals(0, remFreshNet)
        assertEquals(2, localServer.totalRequests.get())
        assertEquals(1, PriceAlertManager.getTriggeredNotificationsCount())
        assertTrue(alertDao.getAllAlertsList().first { it.id == alertId }.isTriggered)

        // د) بررسی تازگی قیمت در زمان واقعی ارزیابی هشدار:
        //    gold18 در لحظه شروع بررسی فقط ۵ ثانیه تا انقضای ۲ ساعته فاصله دارد؛ حین استعلام شبکه برای dollar
        //    ساعت ۲۰ ثانیه جلو می‌رود؛ بنابراین هنگام ارزیابی واقعی gold18 منقضی شده و Trigger نمی‌شود،
        //    اما dollar با نرخ تازه Trigger می‌شود.
        alertDao.getAllAlertsList().forEach { alertDao.deleteAlert(it) }
        PriceAlertManager.resetTelemetryForTest()
        simulatedClock = baseTime
        PriceAlertManager.clockMsProvider = { simulatedClock }

        val goldExpId = alertDao.insertAlert(
            PriceAlertEntity(
                symbolKey = "gold18",
                symbolTitle = "طلای ۱۸ عیار",
                targetPrice = 7_000_000.0,
                conditionType = "ABOVE",
                isEnabled = true,
                isTriggered = false,
                createdAt = simulatedClock
            )
        )
        val dollarFreshId = alertDao.insertAlert(
            PriceAlertEntity(
                symbolKey = "dollar",
                symbolTitle = "دلار",
                targetPrice = 70_000.0,
                conditionType = "ABOVE",
                isEnabled = true,
                isTriggered = false,
                createdAt = simulatedClock
            )
        )
        val goldBoundaryTs = simulatedClock - (GoldCalculatorViewModel.FRESHNESS_LIMIT_MS - 5_000L)
        localServer.totalRequests.set(0)
        localServer.requestsBySymbol.clear()
        localServer.handler = {
            simulatedClock += 20_000L
            LocalLoopbackServer.ResponseSpec(200, buildChartJson("dollar", 85_000.0, simulatedClock - 1_000L))
        }
        val remEvalTime = PriceAlertManager.checkAlertsInternal(
            context = app,
            knownPrices = mapOf("gold18" to 9_800_000.0),
            knownPriceTimestamps = mapOf("gold18" to goldBoundaryTs),
            allowNetworkFetchForMissingSymbols = true
        )
        assertEquals("gold18 expired before eval time so 1 active alert must remain", 1, remEvalTime)
        val finalAlerts = alertDao.getAllAlertsList().associateBy { it.id }
        assertFalse("gold18 aged past 2h before evaluation time must NOT trigger", finalAlerts[goldExpId]!!.isTriggered)
        assertTrue("gold18 must remain active", finalAlerts[goldExpId]!!.isEnabled)
        assertTrue("dollar with fresh timestamp at evaluation time MUST trigger", finalAlerts[dollarFreshId]!!.isTriggered)

        // هـ) در ViewModel: پس از دریافت قیمت معتبر، اگر اینترنت قطع شود، addPriceAlert و togglePriceAlert نباید با قیمت قبلی هشدار بدهند
        alertDao.getAllAlertsList().forEach { alertDao.deleteAlert(it) }
        PriceAlertManager.resetTelemetryForTest()
        localServer.handler = { exchange ->
            val q = exchange.requestURI.rawQuery.orEmpty()
            val sym = q.split("&").firstOrNull { it.startsWith("symbol=") }?.substringAfter("symbol=").orEmpty()
            LocalLoopbackServer.ResponseSpec(200, buildChartJson(sym, 15_000_000.0, System.currentTimeMillis() - 10_000L))
        }
        val vm = createTrackedViewModel()
        awaitViewModelReady(vm)
        vm.onAppForegroundChanged(false)
        withTimeout(8_000L) {
            while (vm.getLastSuccessfulMarketFetchEpochMs() == 0L || vm.uiState.value.isMarketUpdating) delay(20L)
        }
        assertTrue(vm.fetchLivePricesFromServer())
        assertEquals(
            PriceStatus.VALID,
            vm.uiState.value.marketItems.first { it.symbolKey == "gold18" || it.id == "gold18" }.status
        )

        setNetworkOnline(false)
        localServer.resetCounts()
        vm.addPriceAlert(
            symbolKey = "gold18",
            symbolTitle = "طلای ۱۸ عیار",
            targetPrice = 7_000_000.0,
            conditionType = "ABOVE",
            validityDurationHours = 24,
            note = ""
        )
        withTimeout(5_000L) {
            while (db.priceAlertDao().getActiveAlerts().isEmpty()) delay(20L)
        }
        delay(200L)
        assertEquals("Offline addPriceAlert must make 0 HTTP calls", 0, localServer.totalRequests.get())
        assertEquals("Offline addPriceAlert must NOT trigger on cached UI price", 0, PriceAlertManager.getTriggeredNotificationsCount())
        val addedOffline = db.priceAlertDao().getActiveAlerts()
        assertEquals("Added offline alert must remain active", 1, addedOffline.size)
        assertFalse(addedOffline.first().isTriggered)

        vm.togglePriceAlert(addedOffline.first().id, true)
        delay(200L)
        assertEquals("Offline togglePriceAlert must make 0 HTTP calls", 0, localServer.totalRequests.get())
        assertEquals("Offline togglePriceAlert must NOT trigger on cached UI price", 0, PriceAlertManager.getTriggeredNotificationsCount())
        assertEquals(1, db.priceAlertDao().getActiveAlerts().size)
    }

    // =========================================================================
    // 12. اندازه‌گیری و گزارش هزینه PRAGMA quick_check(1) در Startup دیتابیس سنگین
    // =========================================================================
    @Test
    fun test12_measurePragmaQuickCheckCost_onHeavyDatabaseStartup() = runBlocking {
        resetAppDatabaseSingleton()
        deleteDatabaseFiles()

        // ساخت دیتابیس سنگین مطابق پروفایل HEAVY (۱۰هزار کالا، ۵۰هزار فاکتور، ۵هزار مشتری، ۱۰هزار اعتبار، ۵هزار چک، ۲هزار تاریخچه)
        val db = AppDatabase.getInstance(app)
        val sqlite = db.openHelper.writableDatabase
        val baseTs = 1_745_000_000_000L
        sqlite.beginTransaction()
        try {
            val invStmt = sqlite.compileStatement(
                "INSERT INTO inventory (id, parentId, barcode, title, goldType, weight, carat, stoneWeight, netWeight, wagePercent, wageAmount, purchasePricePerGram, status, createdAt, soldTimestamp, soldInvoiceNumber, notes, imageUri, profitPercent, quantity, accessories, location, meltingFee, burnedExpense, assayNumber, isActive, serialBarcodes, soldSerialBarcodes) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
            )
            for (i in 1..10_000) {
                invStmt.clearBindings()
                invStmt.bindLong(1, i.toLong())
                invStmt.bindLong(2, 0L)
                invStmt.bindString(3, "ZN-QC-$i")
                invStmt.bindString(4, "مدل طلا $i")
                invStmt.bindString(5, "طلای ۱۸ عیار")
                invStmt.bindDouble(6, 4.5)
                invStmt.bindLong(7, 750L)
                invStmt.bindDouble(8, 0.0)
                invStmt.bindDouble(9, 4.5)
                invStmt.bindDouble(10, 12.0)
                invStmt.bindLong(11, 0L)
                invStmt.bindLong(12, 6_000_000L)
                invStmt.bindString(13, GoldItemEntity.STATUS_AVAILABLE)
                invStmt.bindLong(14, baseTs + i)
                invStmt.bindLong(15, 0L)
                invStmt.bindString(16, "")
                invStmt.bindString(17, "")
                invStmt.bindString(18, "")
                invStmt.bindDouble(19, 7.0)
                invStmt.bindLong(20, 1L)
                invStmt.bindString(21, "")
                invStmt.bindString(22, GoldItemEntity.LOCATION_SHOWCASE)
                invStmt.bindLong(23, 0L)
                invStmt.bindLong(24, 0L)
                invStmt.bindString(25, "")
                invStmt.bindLong(26, 1L)
                invStmt.bindString(27, "")
                invStmt.bindString(28, "")
                invStmt.executeInsert()
            }

            val custStmt = sqlite.compileStatement(
                "INSERT INTO customers (id, name, phone, createdAt, totalPurchasesCount, totalPurchasesAmount, bankAccountsJson) VALUES (?,?,?,?,?,?,?)"
            )
            for (i in 1..5_000) {
                custStmt.clearBindings()
                custStmt.bindLong(1, i.toLong())
                custStmt.bindString(2, "مشتری $i")
                custStmt.bindString(3, String.format(java.util.Locale.US, "0912%07d", i))
                custStmt.bindLong(4, baseTs + i)
                custStmt.bindLong(5, 0L)
                custStmt.bindLong(6, 0L)
                custStmt.bindString(7, "")
                custStmt.executeInsert()
            }

            val invcStmt = sqlite.compileStatement(
                "INSERT INTO sales_invoices (id, invoiceNumber, dateShamsi, timestamp, customerId, customerName, customerPhone, itemTitle, goldType, carat, grossWeight, stoneDeductionWeight, netGoldWeight, pricePerGram, mesghalPrice, wagePercent, wageAmount, profitPercent, profitAmount, taxPercent, taxAmount, accessoriesPrice, discountAmount, finalPrice, notes, paymentMethod, installmentPrepaymentMethod, paidAmount, remainingAmount, isSettled, dueDateShamsi, dueTimestamp, hasDueReminder, bankAccountInfo, itemsJson, installmentsJson, invoiceType, isVoided, voidReason, voidTimestamp, returnedItemsJson, refundReceiptJson, appliedCreditId, appliedCreditAmount, appliedCreditDetailsJson, creditRefundToCustomerAmount, creditRefundToCustomerMethod, creditRefundToCustomerInfo, replacedByInvoiceNumber, replacesInvoiceNumber) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
            )
            for (i in 1..50_000) {
                invcStmt.clearBindings()
                invcStmt.bindLong(1, i.toLong())
                invcStmt.bindString(2, "INV-$i")
                invcStmt.bindString(3, "1404/02/15")
                invcStmt.bindLong(4, baseTs + i)
                invcStmt.bindLong(5, ((i - 1) % 5_000 + 1).toLong())
                invcStmt.bindString(6, "مشتری")
                invcStmt.bindString(7, "09120000000")
                invcStmt.bindString(8, "انگشتر")
                invcStmt.bindString(9, "طلای ۱۸ عیار")
                invcStmt.bindLong(10, 750L)
                invcStmt.bindDouble(11, 4.0)
                invcStmt.bindDouble(12, 0.0)
                invcStmt.bindDouble(13, 4.0)
                invcStmt.bindLong(14, 6_500_000L)
                invcStmt.bindLong(15, 0L)
                invcStmt.bindDouble(16, 10.0)
                invcStmt.bindLong(17, 2_600_000L)
                invcStmt.bindDouble(18, 7.0)
                invcStmt.bindLong(19, 2_000_000L)
                invcStmt.bindDouble(20, 0.0)
                invcStmt.bindLong(21, 0L)
                invcStmt.bindLong(22, 0L)
                invcStmt.bindLong(23, 0L)
                invcStmt.bindLong(24, 30_000_000L)
                invcStmt.bindString(25, "")
                invcStmt.bindString(26, "CASH")
                invcStmt.bindString(27, "POS")
                invcStmt.bindLong(28, 30_000_000L)
                invcStmt.bindLong(29, 0L)
                invcStmt.bindLong(30, 1L)
                invcStmt.bindString(31, "")
                invcStmt.bindLong(32, 0L)
                invcStmt.bindLong(33, 0L)
                invcStmt.bindString(34, "")
                invcStmt.bindString(35, "")
                invcStmt.bindString(36, "")
                invcStmt.bindString(37, "SELL")
                invcStmt.bindLong(38, 0L)
                invcStmt.bindString(39, "")
                invcStmt.bindLong(40, 0L)
                invcStmt.bindString(41, "")
                invcStmt.bindString(42, "")
                invcStmt.bindLong(43, 0L)
                invcStmt.bindLong(44, 0L)
                invcStmt.bindString(45, "")
                invcStmt.bindLong(46, 0L)
                invcStmt.bindString(47, "")
                invcStmt.bindString(48, "")
                invcStmt.bindString(49, "")
                invcStmt.bindString(50, "")
                invcStmt.executeInsert()
            }

            val credStmt = sqlite.compileStatement(
                "INSERT INTO customer_credits (id, customerId, customerName, customerPhone, sourceInvoiceId, sourceInvoiceNumber, sourceDateShamsi, sourceTimestamp, returnedItemsJson, originalAmount, usedAmount, originalNetWeight, originalPricePerGram, notes, status, consumedInvoiceId, consumedInvoiceNumber, consumedTimestamp, consumedDateShamsi, todayGoldPrice18kUsed, revaluedCreditAmount, newInvoiceFinalPrice, settlementDirection, netDifferenceAmount, refundToCustomerMethod, refundToCustomerInfo, creditKind, originType, manualPaymentMethod, createdAt) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
            )
            for (i in 1..10_000) {
                credStmt.clearBindings()
                credStmt.bindLong(1, i.toLong())
                credStmt.bindLong(2, ((i - 1) % 5_000 + 1).toLong())
                credStmt.bindString(3, "مشتری")
                credStmt.bindString(4, "09120000000")
                credStmt.bindLong(5, 0L)
                credStmt.bindString(6, "")
                credStmt.bindString(7, "")
                credStmt.bindLong(8, 0L)
                credStmt.bindString(9, "")
                credStmt.bindLong(10, 1_000_000L)
                credStmt.bindLong(11, 0L)
                credStmt.bindDouble(12, 0.0)
                credStmt.bindLong(13, 0L)
                credStmt.bindString(14, "")
                credStmt.bindString(15, "ACTIVE")
                credStmt.bindLong(16, 0L)
                credStmt.bindString(17, "")
                credStmt.bindLong(18, 0L)
                credStmt.bindString(19, "")
                credStmt.bindLong(20, 0L)
                credStmt.bindLong(21, 0L)
                credStmt.bindLong(22, 0L)
                credStmt.bindString(23, "")
                credStmt.bindLong(24, 0L)
                credStmt.bindString(25, "")
                credStmt.bindString(26, "")
                credStmt.bindString(27, "FIXED_TOMAN")
                credStmt.bindString(28, "MANUAL_DEPOSIT")
                credStmt.bindString(29, "CASH")
                credStmt.bindLong(30, baseTs + i)
                credStmt.executeInsert()
            }

            val chqStmt = sqlite.compileStatement(
                "INSERT INTO cheques (id, type, chequeNumber, bankName, accountHolder, amount, issueDateShamsi, dueDateShamsi, dueTimestamp, status, hasAlarm, alarmDaysBefore, description, registeredDateShamsi, createdAt) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
            )
            for (i in 1..5_000) {
                chqStmt.clearBindings()
                chqStmt.bindLong(1, i.toLong())
                chqStmt.bindString(2, ChequeEntity.TYPE_RECEIVABLE)
                chqStmt.bindString(3, "CHQ-$i")
                chqStmt.bindString(4, "ملت")
                chqStmt.bindString(5, "صاحب $i")
                chqStmt.bindLong(6, 5_000_000L)
                chqStmt.bindString(7, "1404/02/01")
                chqStmt.bindString(8, "1404/03/10")
                chqStmt.bindLong(9, baseTs + 86_400_000L)
                chqStmt.bindString(10, ChequeEntity.STATUS_PASSED)
                chqStmt.bindLong(11, 0L)
                chqStmt.bindLong(12, 1L)
                chqStmt.bindString(13, "")
                chqStmt.bindString(14, "1404/02/01")
                chqStmt.bindLong(15, baseTs + i)
                chqStmt.executeInsert()
            }

            val histStmt = sqlite.compileStatement(
                "INSERT INTO calculation_history (id, goldType, goldPricePerGram, weight, carat, wagePercent, profitPercent, taxPercent, finalSellPrice, finalBuyPrice, profitAmount, wageAmount, rawGoldValue, taxAmount, timestamp, note, wageFixed, goldTypeKey, coinTypeKey) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
            )
            for (i in 1..2_000) {
                histStmt.clearBindings()
                histStmt.bindLong(1, i.toLong())
                histStmt.bindString(2, "طلای ۱۸ عیار")
                histStmt.bindLong(3, 6_500_000L)
                histStmt.bindDouble(4, 5.0)
                histStmt.bindLong(5, 750L)
                histStmt.bindDouble(6, 10.0)
                histStmt.bindDouble(7, 7.0)
                histStmt.bindDouble(8, 0.0)
                histStmt.bindLong(9, 45_000_000L)
                histStmt.bindLong(10, 32_500_000L)
                histStmt.bindLong(11, 2_500_000L)
                histStmt.bindLong(12, 3_500_000L)
                histStmt.bindLong(13, 32_500_000L)
                histStmt.bindLong(14, 0L)
                histStmt.bindLong(15, baseTs + i)
                histStmt.bindString(16, "H-$i")
                histStmt.bindLong(17, 0L)
                histStmt.bindString(18, "GOLD_18K")
                histStmt.bindString(19, "EMAMI")
                histStmt.executeInsert()
            }
            sqlite.setTransactionSuccessful()
        } finally {
            sqlite.endTransaction()
        }
        sqlite.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        resetAppDatabaseSingleton()

        val dbFile = app.getDatabasePath(AppDatabase.DATABASE_NAME)
        val dbSizeMb = dbFile.length() / (1024.0 * 1024.0)
        val noOpHandler = android.database.DatabaseErrorHandler { }

        val openUserVerColdNs = System.nanoTime()
        val coldUserVer = SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
            noOpHandler
        ).use { s -> s.rawQuery("PRAGMA user_version", null).use { c -> if (c.moveToFirst()) c.getInt(0) else -1 } }
        val openUserVerColdMs = (System.nanoTime() - openUserVerColdNs) / 1_000_000.0

        val openQuickCheckColdNs = System.nanoTime()
        val quickCheckColdRes = SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
            noOpHandler
        ).use { s -> s.rawQuery("PRAGMA quick_check(1)", null).use { c -> if (c.moveToFirst()) c.getString(0) else "" } }
        val openQuickCheckColdMs = (System.nanoTime() - openQuickCheckColdNs) / 1_000_000.0

        val fullCompatColdNs = System.nanoTime()
        val compatCold = AppDatabase.checkVersionCompatibility(app)
        val fullCompatColdMs = (System.nanoTime() - fullCompatColdNs) / 1_000_000.0

        val quickCheckWarmSamples = DoubleArray(3)
        val compatWarmSamples = DoubleArray(3)
        SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
            noOpHandler
        ).use { s ->
            for (i in 0 until 3) {
                val t0 = System.nanoTime()
                val res = s.rawQuery("PRAGMA quick_check(1)", null).use { c -> if (c.moveToFirst()) c.getString(0) else "" }
                quickCheckWarmSamples[i] = (System.nanoTime() - t0) / 1_000_000.0
                assertEquals("ok", res)
            }
        }
        for (i in 0 until 3) {
            val t0 = System.nanoTime()
            val cRes = AppDatabase.checkVersionCompatibility(app)
            compatWarmSamples[i] = (System.nanoTime() - t0) / 1_000_000.0
            assertTrue(cRes is AppDatabase.DatabaseCompatibility.Compatible.ExistingValid)
        }

        assertEquals(AppDatabase.DATABASE_VERSION, coldUserVer)
        assertEquals("ok", quickCheckColdRes)
        assertTrue(compatCold is AppDatabase.DatabaseCompatibility.Compatible.ExistingValid)

        println(
            String.format(
                java.util.Locale.US,
                "HEAVY_DB_QUICK_CHECK_BENCH | dbSize=%.2fMB (10k_inv+50k_invoices+5k_cust+10k_cred+5k_chq+2k_hist) | userVersionCold=%.2fms | quickCheckCold=%.2fms | fullCompatCold=%.2fms | quickCheckWarmAvg=%.2fms | fullCompatWarmAvg=%.2fms",
                dbSizeMb,
                openUserVerColdMs,
                openQuickCheckColdMs,
                fullCompatColdMs,
                quickCheckWarmSamples.average(),
                compatWarmSamples.average()
            )
        )
    }
}

