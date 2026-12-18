package com.example

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import com.example.data.alert.PriceAlertManager
import com.example.data.api.GoldChartApiClient
import com.example.data.api.NetworkClientProvider
import com.example.data.db.AppDatabase
import com.example.data.db.GoldItemEntity
import com.example.data.db.IncomingMarketQuoteRequest
import com.example.data.db.MarketPriceAtomicWriter
import com.example.data.db.MarketPriceEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.model.MarketItem
import com.example.data.model.PriceStatus
import com.example.data.util.InventoryHistoryUtil
import com.example.data.util.InventoryValuationUtil.IncomingQuoteDecisionReason
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.LocationTransferResult
import com.example.widget.WidgetDataSyncHelper
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarMarketPriceAtomicityTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var server: HttpServer
    private var serverPort: Int = 0
    private val createdViewModels = mutableListOf<GoldCalculatorViewModel>()

    @Volatile
    private var responseProvider: (symbol: String) -> Pair<Int, String> = { sym ->
        200 to """{"success":false,"error":"not configured for $sym"}"""
    }

    private fun createViewModel(): GoldCalculatorViewModel {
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
            val m = androidx.lifecycle.ViewModel::class.java.getDeclaredMethod("clear\$lifecycle_viewmodel_release")
            m.isAccessible = true
            m.invoke(vm)
        } catch (_: Exception) {
            try {
                val m = androidx.lifecycle.ViewModel::class.java.getDeclaredMethod("clear")
                m.isAccessible = true
                m.invoke(vm)
            } catch (_: Exception) {
            }
        }
    }

    private fun resetDbSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        (field.get(null) as? AppDatabase)?.let { existing ->
            runCatching { existing.close() }
            field.set(null, null)
        }
        runCatching {
            val verifiedField = AppDatabase::class.java.getDeclaredField("isVerifiedOpen")
            verifiedField.isAccessible = true
            verifiedField.setBoolean(null, false)
        }
    }

    private fun awaitLatch(latch: CountDownLatch, timeoutMs: Long = 10_000L): Boolean {
        val mainShadow = Shadows.shadowOf(android.os.Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + timeoutMs
        while (latch.count > 0 && System.currentTimeMillis() < deadline) {
            mainShadow.idle()
            latch.await(20, TimeUnit.MILLISECONDS)
        }
        mainShadow.idle()
        return latch.count == 0L
    }

    private fun setOnline(online: Boolean) {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return
        val caps = ShadowNetworkCapabilities.newInstance()
        val shadowCaps = Shadows.shadowOf(caps)
        if (online) {
            shadowCaps.addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            shadowCaps.addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowCaps.addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
        Shadows.shadowOf(cm).setNetworkCapabilities(network, caps)
    }

    private fun quoteJson(
        symbol: String,
        price: Double,
        tsMs: Long,
        changePercent: Double = 1.5,
        title: String = symbol,
        symbolIdInPayload: String? = symbol
    ): String {
        val idPart = if (symbolIdInPayload != null) """"id":"$symbolIdInPayload",""" else ""
        val prev = price / (1.0 + changePercent / 100.0)
        return """
            {
              "success": true,
              "data": {
                "symbol": { $idPart "title": "$title" },
                "latest": { "price": $price, "change": $changePercent, "t": $tsMs },
                "points": [
                  { "p": $prev, "t": ${tsMs - 60_000L} },
                  { "p": $price, "t": $tsMs }
                ]
              }
            }
        """.trimIndent()
    }

    @Before
    fun setUp() {
        MarketPriceAtomicWriter.onBeforeAtomicWriteForTest = null
        PriceAlertManager.resetTelemetryForTest()
        NetworkClientProvider.resetForTests()

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 32)
        serverPort = server.address.port
        server.executor = Executors.newFixedThreadPool(8)
        server.createContext("/chart") { exchange ->
            val query = exchange.requestURI.rawQuery.orEmpty()
            val sym = query.split("&")
                .firstOrNull { it.startsWith("symbol=") }
                ?.substringAfter("symbol=")
                .orEmpty()
            val (code, body) = responseProvider(sym)
            val bytes = body.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json; charset=UTF-8")
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
            exchange.close()
        }
        server.start()
        GoldChartApiClient.baseUrlOverride = "http://127.0.0.1:$serverPort/chart"

        app = ApplicationProvider.getApplicationContext()
        resetDbSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        db = AppDatabase.getInstance(app)
        runBlocking { withContext(Dispatchers.IO) { db.clearAllTables() } }
        setOnline(true)
    }

    @After
    fun tearDown() {
        MarketPriceAtomicWriter.onBeforeAtomicWriteForTest = null
        PriceAlertManager.resetTelemetryForTest()
        createdViewModels.forEach { clearViewModel(it) }
        createdViewModels.clear()
        GoldChartApiClient.baseUrlOverride = null
        NetworkClientProvider.resetForTests()
        runCatching { server.stop(0) }
        runBlocking {
            if (::db.isInitialized) {
                runCatching { withContext(Dispatchers.IO) { db.clearAllTables() } }
            }
        }
        resetDbSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    @Test
    fun t01_appVsWidget_deterministicLatchRace_preservesNewer1200PriceInRoom() = runBlocking {
        val now = System.currentTimeMillis()
        val ts10 = now - 2 * 3_600_000L
        val ts11 = now - 3_600_000L
        val ts12 = now - 60_000L

        db.marketPriceDao().insertOrUpdatePrice(
            MarketPriceEntity(
                symbolKey = "gold18",
                title = "طلای ۱۸ عیار",
                price = 20_000_000.0,
                priceFormatted = "۲۰,۰۰۰,۰۰۰",
                changePercent = 0.0,
                sparklinePoints = "20000000",
                currency = "تومان",
                lastUpdatedTimestamp = ts10,
                sourceTimestamp = ts10,
                fetchTimestamp = ts10
            )
        )

        val widgetPausedBeforeCommit = CountDownLatch(1)
        val allowWidgetCommit = CountDownLatch(1)
        val widgetIntercepted = AtomicBoolean(false)

        MarketPriceAtomicWriter.onBeforeAtomicWriteForTest = { sym ->
            if (sym == "gold18" && widgetIntercepted.compareAndSet(false, true)) {
                widgetPausedBeforeCommit.countDown()
                allowWidgetCommit.await(5, TimeUnit.SECONDS)
            }
        }

        responseProvider = { sym ->
            if (sym == "gold18") 200 to quoteJson("gold18", 21_000_000.0, ts11, 1.0, "طلای ۱۸ عیار")
            else 404 to """{"success":false,"error":"unknown"}"""
        }

        val widgetJob = async(Dispatchers.IO) {
            WidgetDataSyncHelper.syncSymbolsFromNetwork(
                context = app,
                symbols = listOf(Triple("gold18", "طلای ۱۸ عیار", "تومان")),
                timeoutMs = 10_000L
            )
        }

        assertTrue("Widget must reach atomic writer hook", widgetPausedBeforeCommit.await(5, TimeUnit.SECONDS))

        // هم‌زمان برنامه اصلی قیمت جدیدتر ساعت ۱۲ را اتمیک ذخیره می‌کند
        val appWrite = MarketPriceAtomicWriter.upsertQuoteAtomically(
            db = db,
            request = IncomingMarketQuoteRequest(
                expectedSymbolKey = "gold18",
                responseSymbol = "gold18",
                isSuccess = true,
                incomingPrice = 25_000_000.0,
                incomingChangePercent = 3.2,
                incomingPoints = listOf(24_200_000f, 25_000_000f),
                incomingSourceTimestamp = ts12,
                fetchTimestamp = now,
                fallbackTitle = "طلای ۱۸ عیار",
                fallbackCurrency = "تومان"
            )
        )
        assertTrue(appWrite.wasWritten)

        // اکنون پاسخ قدیمی ساعت ۱۱ ویجت اجازه ورود به تراکنش را می‌گیرد
        allowWidgetCommit.countDown()
        val widgetUpdated = widgetJob.await()
        assertFalse("Widget must reject stale 11:00 quote after 12:00 commit", widgetUpdated)

        val finalRow = db.marketPriceDao().getPriceBySymbol("gold18")
        assertNotNull(finalRow)
        assertEquals(25_000_000.0, finalRow!!.price, 0.01)
        assertEquals(ts12, finalRow.sourceTimestamp)
        assertEquals(3.2, finalRow.changePercent, 0.001)
    }

    @Test
    fun t02_appVsPriceAlertManager_staleIncomingQuoteRejectedAndNeverTriggersAlert() = runBlocking {
        val now = System.currentTimeMillis()
        val ts10 = now - 7_200_000L
        val ts11 = now - 3_600_000L
        val ts12 = now - 30_000L
        PriceAlertManager.clockMsProvider = { now }

        db.marketPriceDao().insertOrUpdatePrice(
            MarketPriceEntity(
                symbolKey = "gold18",
                title = "طلای ۱۸ عیار",
                price = 90_000.0,
                priceFormatted = "۹۰,۰۰۰",
                changePercent = 0.0,
                sparklinePoints = "90000",
                currency = "تومان",
                lastUpdatedTimestamp = ts10,
                sourceTimestamp = ts10,
                fetchTimestamp = ts10
            )
        )
        db.priceAlertDao().insertAlert(
            PriceAlertEntity(
                symbolKey = "gold18",
                symbolTitle = "طلای ۱۸ عیار",
                targetPrice = 100_000.0,
                conditionType = "ABOVE",
                isEnabled = true
            )
        )

        val alertPaused = CountDownLatch(1)
        val allowAlertCommit = CountDownLatch(1)
        val intercepted = AtomicBoolean(false)

        MarketPriceAtomicWriter.onBeforeAtomicWriteForTest = { sym ->
            if (sym == "gold18" && intercepted.compareAndSet(false, true)) {
                alertPaused.countDown()
                allowAlertCommit.await(5, TimeUnit.SECONDS)
            }
        }

        // سرور برای PriceAlertManager پاسخ قدیمی ساعت ۱۱ با قیمت ۱۵۰ هزار (عبور کاذب از هدف ۱۰۰ هزار) برمی‌گرداند
        responseProvider = { sym ->
            if (sym == "gold18") 200 to quoteJson("gold18", 150_000.0, ts11, 5.0, "طلای ۱۸ عیار")
            else 404 to """{"success":false,"error":"unknown"}"""
        }

        val alertJob = async(Dispatchers.IO) {
            PriceAlertManager.checkAlertsNow(
                context = app,
                allowNetworkFetchForMissingSymbols = true
            )
        }

        assertTrue("PriceAlertManager must pause before atomic write", alertPaused.await(5, TimeUnit.SECONDS))

        // برنامه اصلی قیمت تازه ساعت ۱۲ (۹۵ هزار - زیر هدف ۱۰۰ هزار) را ذخیره می‌کند
        MarketPriceAtomicWriter.upsertQuoteAtomically(
            db = db,
            request = IncomingMarketQuoteRequest(
                expectedSymbolKey = "gold18",
                responseSymbol = "gold18",
                isSuccess = true,
                incomingPrice = 95_000.0,
                incomingChangePercent = 0.5,
                incomingPoints = listOf(94_500f, 95_000f),
                incomingSourceTimestamp = ts12,
                fetchTimestamp = now,
                fallbackTitle = "طلای ۱۸ عیار"
            )
        )

        allowAlertCommit.countDown()
        alertJob.await()

        val finalRow = db.marketPriceDao().getPriceBySymbol("gold18")
        assertNotNull(finalRow)
        assertEquals(95_000.0, finalRow!!.price, 0.01)
        assertEquals(ts12, finalRow.sourceTimestamp)
        assertEquals("Alert MUST NOT trigger on rejected stale 150k quote", 0, PriceAlertManager.getTriggeredNotificationsCount())
        assertEquals(1, db.priceAlertDao().getActiveAlerts().size)
    }

    @Test
    fun t03_threeWayConcurrentWriters_appWidgetAlert_keepsStrictNewestTimestamp() = runBlocking {
        val now = System.currentTimeMillis()
        val ts11 = now - 3_600_000L
        val ts1130 = now - 1_800_000L
        val ts12 = now - 15_000L
        val startGate = CountDownLatch(1)

        val jobs = listOf(
            async(Dispatchers.IO) {
                startGate.await(5, TimeUnit.SECONDS)
                MarketPriceAtomicWriter.upsertQuoteAtomically(
                    db,
                    IncomingMarketQuoteRequest(
                        expectedSymbolKey = "coin",
                        responseSymbol = "coin",
                        isSuccess = true,
                        incomingPrice = 240_000_000.0,
                        incomingChangePercent = 1.0,
                        incomingPoints = listOf(238_000_000f, 240_000_000f),
                        incomingSourceTimestamp = ts11,
                        fetchTimestamp = now,
                        fallbackTitle = "سکه امامی"
                    )
                )
            },
            async(Dispatchers.IO) {
                startGate.await(5, TimeUnit.SECONDS)
                MarketPriceAtomicWriter.upsertQuoteAtomically(
                    db,
                    IncomingMarketQuoteRequest(
                        expectedSymbolKey = "coin",
                        responseSymbol = "coin",
                        isSuccess = true,
                        incomingPrice = 252_000_000.0,
                        incomingChangePercent = 2.4,
                        incomingPoints = listOf(246_000_000f, 252_000_000f),
                        incomingSourceTimestamp = ts12,
                        fetchTimestamp = now - 5_000L, // عمداً fetchTimestamp قدیمی‌تر تا فقط sourceTimestamp تعیین‌کننده باشد
                        fallbackTitle = "سکه امامی"
                    )
                )
            },
            async(Dispatchers.IO) {
                startGate.await(5, TimeUnit.SECONDS)
                MarketPriceAtomicWriter.upsertQuoteAtomically(
                    db,
                    IncomingMarketQuoteRequest(
                        expectedSymbolKey = "coin",
                        responseSymbol = "coin",
                        isSuccess = true,
                        incomingPrice = 246_000_000.0,
                        incomingChangePercent = 1.7,
                        incomingPoints = listOf(242_000_000f, 246_000_000f),
                        incomingSourceTimestamp = ts1130,
                        fetchTimestamp = now,
                        fallbackTitle = "سکه امامی"
                    )
                )
            }
        )
        startGate.countDown()
        jobs.awaitAll()

        val finalRow = db.marketPriceDao().getPriceBySymbol("coin")
        assertNotNull(finalRow)
        assertEquals(252_000_000.0, finalRow!!.price, 0.01)
        assertEquals(ts12, finalRow.sourceTimestamp)
    }

    @Test
    fun t04_batchWrite_invalidSymbolsIsolated_corruptedTimestampRecovered_andSameTimestampPolicy() = runBlocking {
        val now = System.currentTimeMillis()
        val validTs = now - 120_000L
        val futureTs = now + 3_600_000L

        // رکورد قبلی با Timestamp خراب در آینده نباید جلوی دریافت قیمت صحیح را بگیرد
        db.marketPriceDao().insertOrUpdatePrice(
            MarketPriceEntity(
                symbolKey = "mesghal",
                title = "مثقال طلا",
                price = 99_000_000.0,
                priceFormatted = "۹۹,۰۰۰,۰۰۰",
                changePercent = 0.0,
                sparklinePoints = "",
                currency = "تومان",
                lastUpdatedTimestamp = futureTs * 2,
                sourceTimestamp = futureTs * 2,
                fetchTimestamp = futureTs * 2
            )
        )
        // رکورد قبلی با Timestamp یکسان برای بررسی سیاست هم‌زمان بودن
        db.marketPriceDao().insertOrUpdatePrice(
            MarketPriceEntity(
                symbolKey = "dollar",
                title = "دلار آزاد",
                price = 80_000.0,
                priceFormatted = "۸۰,۰۰۰",
                changePercent = 0.5,
                sparklinePoints = "79600,80000",
                currency = "تومان",
                lastUpdatedTimestamp = validTs,
                sourceTimestamp = validTs,
                fetchTimestamp = validTs
            )
        )

        val requests = listOf(
            IncomingMarketQuoteRequest("gold18", "gold18", true, 25_000_000.0, 2.0, listOf(24_500_000f, 25_000_000f), validTs, now, "طلای ۱۸ عیار"),
            IncomingMarketQuoteRequest("coin", "coin", true, Double.NaN, 1.0, emptyList(), validTs, now, "سکه امامی"),
            IncomingMarketQuoteRequest("bahar", "bahar", true, -500.0, 1.0, emptyList(), validTs, now, "بهار آزادی"),
            IncomingMarketQuoteRequest("nim", "nim", true, 130_000_000.0, 1.0, emptyList(), futureTs, now, "نیم سکه"),
            IncomingMarketQuoteRequest("rob", "gold18", true, 70_000_000.0, 1.0, emptyList(), validTs, now, "ربع سکه"),
            IncomingMarketQuoteRequest("mesghal", "mesghal", true, 108_000_000.0, 1.2, listOf(107_000_000f, 108_000_000f), validTs, now, "مثقال طلا"),
            IncomingMarketQuoteRequest("dollar", "dollar", true, 80_500.0, 1.1, listOf(79_600f, 80_500f), validTs, now, "دلار آزاد")
        )

        val results = MarketPriceAtomicWriter.upsertQuotesAtomically(db, requests).associateBy { it.symbolKey }
        assertTrue(results["gold18"]!!.wasWritten)
        assertEquals(IncomingQuoteDecisionReason.REJECTED_INVALID_PRICE, results["coin"]!!.decision.reason)
        assertEquals(IncomingQuoteDecisionReason.REJECTED_INVALID_PRICE, results["bahar"]!!.decision.reason)
        assertEquals(IncomingQuoteDecisionReason.REJECTED_FUTURE_TIMESTAMP, results["nim"]!!.decision.reason)
        assertEquals(IncomingQuoteDecisionReason.REJECTED_SYMBOL_MISMATCH, results["rob"]!!.decision.reason)
        assertTrue("Corrupted existing future timestamp must not block valid incoming quote", results["mesghal"]!!.wasWritten)
        assertTrue("Same-timestamp policy accepts updated intraday payload", results["dollar"]!!.wasWritten)

        assertEquals(25_000_000.0, db.marketPriceDao().getPriceBySymbol("gold18")!!.price, 0.01)
        assertEquals(108_000_000.0, db.marketPriceDao().getPriceBySymbol("mesghal")!!.price, 0.01)
        assertEquals(80_500.0, db.marketPriceDao().getPriceBySymbol("dollar")!!.price, 0.01)
        assertEquals(null, db.marketPriceDao().getPriceBySymbol("coin"))
        assertEquals(null, db.marketPriceDao().getPriceBySymbol("bahar"))
        assertEquals(null, db.marketPriceDao().getPriceBySymbol("nim"))
        assertEquals(null, db.marketPriceDao().getPriceBySymbol("rob"))
    }

    @Test
    fun t05_goldChartApiClient_detectsSymbolIdMismatch() = runBlocking {
        val now = System.currentTimeMillis()
        responseProvider = { _ ->
            // درخواست gold18 است ولی سرور اشتباهاً coin برمی‌گرداند
            200 to quoteJson(
                symbol = "gold18",
                price = 250_000_000.0,
                tsMs = now - 30_000L,
                title = "سکه امامی",
                symbolIdInPayload = "coin"
            )
        }

        val parsed = GoldChartApiClient.fetchChartData("gold18", "24h", 0.0)
        assertEquals("coin", parsed.symbol)

        val result = MarketPriceAtomicWriter.upsertQuoteAtomically(
            db,
            IncomingMarketQuoteRequest(
                expectedSymbolKey = "gold18",
                responseSymbol = parsed.symbol,
                isSuccess = parsed.isSuccess,
                incomingPrice = parsed.latestPrice,
                incomingChangePercent = parsed.changePercent,
                incomingPoints = parsed.points,
                incomingSourceTimestamp = parsed.latestQuoteTimestamp,
                fetchTimestamp = now,
                fallbackTitle = "طلای ۱۸ عیار"
            )
        )
        assertFalse(result.wasWritten)
        assertEquals(IncomingQuoteDecisionReason.REJECTED_SYMBOL_MISMATCH, result.decision.reason)
        assertEquals(null, db.marketPriceDao().getPriceBySymbol("gold18"))
        assertEquals(null, db.marketPriceDao().getPriceBySymbol("coin"))
    }

    @Test
    fun t06_loadCachedPricesFromDb_doesNotOverwriteFresherInMemoryQuote() = runBlocking {
        val now = System.currentTimeMillis()
        val ts10 = now - 7_200_000L
        val ts12 = now - 15_000L

        db.marketPriceDao().insertOrUpdatePrice(
            MarketPriceEntity(
                symbolKey = "gold18",
                title = "طلای ۱۸ عیار",
                price = 21_000_000.0,
                priceFormatted = "۲۱,۰۰۰,۰۰۰",
                changePercent = -1.0,
                sparklinePoints = "21200000,21000000",
                currency = "تومان",
                lastUpdatedTimestamp = ts10,
                sourceTimestamp = ts10,
                fetchTimestamp = ts10
            )
        )

        val vm = createViewModel()
        val uiStateField = GoldCalculatorViewModel::class.java.getDeclaredField("_uiState")
        uiStateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val stateFlow = uiStateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.example.ui.viewmodel.CalculatorUiState>
        val freshItem = MarketItem(
            id = "gold18",
            title = "طلای ۱۸ عیار",
            price = 26_000_000.0,
            priceFormatted = "۲۶,۰۰۰,۰۰۰",
            changePercent = 3.5,
            changeAmount = 879_227.0,
            sparklinePoints = listOf(25_120_773f, 26_000_000f),
            iconType = com.example.data.model.MarketIconType.GOLD_BAR,
            currency = "تومان",
            symbolKey = "gold18",
            status = PriceStatus.VALID,
            sourceTimestamp = ts12,
            fetchTimestamp = now
        )
        stateFlow.value = stateFlow.value.copy(
            marketItems = listOf(freshItem),
            isMarketLive = true,
            lastMarketUpdateTime = "۱۲:۰۰:۰۰"
        )

        val loadMethod = GoldCalculatorViewModel::class.java.getDeclaredMethod("loadCachedPricesFromDb")
        loadMethod.isAccessible = true
        loadMethod.invoke(vm)
        kotlinx.coroutines.delay(250L)

        val kept = vm.uiState.value.marketItems.first { it.symbolKey == "gold18" }
        assertEquals(26_000_000.0, kept.price, 0.01)
        assertEquals(ts12, kept.sourceTimestamp)
        assertEquals(PriceStatus.VALID, kept.status)
        assertEquals(3.5, kept.changePercent, 0.001)
    }

    @Test
    fun t07_rejectedOlderQuoteInViewModel_reconcilesChangeAmountAndPreservesNewerDbState() = runBlocking {
        val now = System.currentTimeMillis()
        val ts11 = now - 3_600_000L
        val ts12 = now - 20_000L

        db.marketPriceDao().insertOrUpdatePrice(
            MarketPriceEntity(
                symbolKey = "gold18",
                title = "طلای ۱۸ عیار",
                price = 25_000_000.0,
                priceFormatted = "۲۵,۰۰۰,۰۰۰",
                changePercent = 2.0,
                sparklinePoints = "24509804,25000000",
                currency = "تومان",
                lastUpdatedTimestamp = ts12,
                sourceTimestamp = ts12,
                fetchTimestamp = now - 5_000L
            )
        )

        responseProvider = { sym ->
            if (sym == "gold18") 200 to quoteJson("gold18", 22_000_000.0, ts11, -8.0, "طلای ۱۸ عیار")
            else 404 to """{"success":false,"error":"unknown"}"""
        }

        val vm = createViewModel()
        val uiStateField = GoldCalculatorViewModel::class.java.getDeclaredField("_uiState")
        uiStateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val stateFlow = uiStateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.example.ui.viewmodel.CalculatorUiState>
        stateFlow.value = stateFlow.value.copy(
            marketItems = listOf(
                MarketItem(
                    id = "gold18",
                    title = "طلای ۱۸ عیار",
                    price = 21_000_000.0,
                    priceFormatted = "۲۱,۰۰۰,۰۰۰",
                    changePercent = -5.0,
                    changeAmount = -1_100_000.0,
                    sparklinePoints = listOf(22_100_000f, 21_000_000f),
                    iconType = com.example.data.model.MarketIconType.GOLD_BAR,
                    currency = "تومان",
                    symbolKey = "gold18",
                    status = PriceStatus.STALE,
                    sourceTimestamp = ts11 - 60_000L,
                    fetchTimestamp = ts11 - 60_000L
                )
            )
        )

        vm.fetchLivePricesFromServer()

        val afterItem = vm.uiState.value.marketItems.first { it.symbolKey == "gold18" }
        assertEquals(25_000_000.0, afterItem.price, 0.01)
        assertEquals(ts12, afterItem.sourceTimestamp)
        assertEquals(2.0, afterItem.changePercent, 0.001)
        val expectedChangeAmount = 25_000_000.0 - (25_000_000.0 / 1.02)
        assertTrue(
            "changeAmount must match authoritative DB price & changePercent (expected=$expectedChangeAmount, actual=${afterItem.changeAmount})",
            abs(afterItem.changeAmount - expectedChangeAmount) < 1.0
        )
        assertEquals(PriceStatus.VALID, afterItem.status)
    }

    @Test
    fun t08_atomicPersistedPricesSurviveRoomCloseAndReopen() = runBlocking {
        val now = System.currentTimeMillis()
        val ts = now - 45_000L
        val writeRes = MarketPriceAtomicWriter.upsertQuoteAtomically(
            db,
            IncomingMarketQuoteRequest(
                expectedSymbolKey = "bahar",
                responseSymbol = "bahar",
                isSuccess = true,
                incomingPrice = 245_500_000.0,
                incomingChangePercent = 1.85,
                incomingPoints = listOf(241_000_000f, 245_500_000f),
                incomingSourceTimestamp = ts,
                fetchTimestamp = now,
                fallbackTitle = "سکه بهار آزادی"
            )
        )
        assertTrue(writeRes.wasWritten)

        resetDbSingleton()
        db = AppDatabase.getInstance(app)
        val reloaded = db.marketPriceDao().getPriceBySymbol("bahar")
        assertNotNull(reloaded)
        assertEquals(245_500_000.0, reloaded!!.price, 0.01)
        assertEquals(ts, reloaded.sourceTimestamp)
        assertEquals(1.85, reloaded.changePercent, 0.001)
        val reloadedPts = reloaded.sparklinePoints.split(",").mapNotNull { it.trim().toFloatOrNull() }
        assertEquals(2, reloadedPts.size)
        assertTrue(abs(reloadedPts.last() - 245_500_000f) < 100f)
    }

    @Test
    fun t09_effectiveWeightUnification_deductsStoneWeightInUtilAndLocationTransfers() = runBlocking {
        val item1 = GoldItemEntity(
            barcode = "RING-STONE-1",
            title = "انگشتر نگین‌دار",
            goldType = "مصنوع طلا",
            weight = 10.0,
            stoneWeight = 2.0,
            netWeight = 0.0,
            carat = 750,
            location = "ویترین",
            status = GoldItemEntity.STATUS_AVAILABLE,
            isActive = true,
            quantity = 1
        )
        val item2 = item1.copy(barcode = "RING-STONE-2", title = "انگشتر نگین‌دار ۲", location = "گاوصندوق")

        assertEquals(8.0, InventoryHistoryUtil.resolveEffectiveWeight(item1), 0.0001)
        assertEquals(
            8.0,
            InventoryHistoryUtil.resolveEffectiveWeight(
                title = item1.title,
                goldType = item1.goldType,
                netWeight = item1.netWeight,
                weight = item1.weight,
                stoneWeight = item1.stoneWeight
            ),
            0.0001
        )

        val id1 = db.inventoryDao().insertItem(item1)
        val id2 = db.inventoryDao().insertItem(item2)
        val vm = createViewModel()

        val singleLatch = CountDownLatch(1)
        val singleRef = AtomicReference<LocationTransferResult>()
        vm.updateInventoryItemLocation(id1, "گاوصندوق") {
            singleRef.set(it)
            singleLatch.countDown()
        }
        assertTrue(awaitLatch(singleLatch))
        assertTrue(singleRef.get().succeeded)

        val batchLatch = CountDownLatch(1)
        val batchRef = AtomicReference<LocationTransferResult>()
        vm.updateMultipleItemsLocation(listOf(id1, id2), "ویترین") {
            batchRef.set(it)
            batchLatch.countDown()
        }
        assertTrue(awaitLatch(batchLatch))
        assertTrue(batchRef.get().succeeded)

        val events1 = db.inventoryPartEventDao().getEventsForItemSync(id1)
        assertTrue(events1.isNotEmpty())
        events1.forEach { ev ->
            assertEquals("Single/batch transfer must record net weight after stoneWeight deduction", 8.0, ev.weightBefore, 0.0001)
            assertEquals(8.0, ev.weightAfter, 0.0001)
        }
        val events2 = db.inventoryPartEventDao().getEventsForItemSync(id2)
        assertEquals(1, events2.size)
        assertEquals(8.0, events2.first().weightBefore, 0.0001)
        assertEquals(8.0, events2.first().weightAfter, 0.0001)
    }
}
