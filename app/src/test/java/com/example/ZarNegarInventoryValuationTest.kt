package com.example

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import com.example.widget.WidgetDataSyncHelper
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import org.robolectric.shadows.ShadowNetworkCapabilities
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import com.example.data.barcode.ExternalBarcodeManager
import com.example.data.db.AppDatabase
import com.example.data.db.GoldItemEntity
import com.example.data.db.MarketPriceEntity
import com.example.data.model.CoinType
import com.example.data.model.GoldType
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.model.MarketIconType
import com.example.data.model.MarketItem
import com.example.data.model.MarketSymbols
import com.example.data.model.PriceStatus
import com.example.data.util.InventoryListProcessor
import com.example.data.util.InventoryStockChecker
import com.example.data.util.InventoryValuationGenerationGuard
import com.example.data.util.InventoryValuationResult
import com.example.data.util.InventoryValuationStatus
import com.example.data.util.InventoryValuationUtil
import com.example.data.util.MoneyMath
import com.example.data.util.NetworkUtils
import com.example.ui.components.LocalExternalBarcodeManager
import com.example.ui.components.PersianFormatters
import com.example.ui.screens.InventoryBottomSheet
import com.example.ui.screens.InventoryStatsSummaryBanner
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.StartupState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToLong

/**
 * مجموعه تست‌های اختصاصی و جامع INV-02:
 * اصلاح و ایمن‌سازی ارزش‌گذاری تخمینی موجودی انبار زرنگار.
 *
 * پوشش ۳۰ سناریوی اجباری (§14) + بنچمارک عملکردی ۴ مقیاسی (§15: 100 / 1,000 / 5,000 / 10,000 قلم).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarInventoryValuationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private val createdViewModels = mutableListOf<GoldCalculatorViewModel>()

    // مبنای زمانی ثابت و قطعی (۲۰۲۶-۰۵-۱۰ ۱۲:۰۰:۰۰ UTC) برای جلوگیری از تکیه بر ساعت زنده
    private val baseNowMs: Long = 1_778_414_400_000L
    private val freshSourceTs: Long = baseNowMs - 10 * 60 * 1000L          // ۱۰ دقیقه قبل (VALID)
    private val staleSourceTs: Long = baseNowMs - 5 * 3600 * 1000L         // ۵ ساعت قبل (STALE)
    private val olderSourceTs: Long = baseNowMs - 8 * 3600 * 1000L         // ۸ ساعت قبل
    private val tehranTz: TimeZone = TimeZone.getTimeZone("Asia/Tehran")

    @Before
    fun setUp() {
        com.example.data.api.GoldChartApiClient.baseUrlOverride = "http://127.0.0.1:1/chart"
        com.example.data.api.NetworkClientProvider.resetForTests()
        runBlocking {
            app = ApplicationProvider.getApplicationContext()
            resetAppDatabaseSingleton()
            app.deleteDatabase(AppDatabase.DATABASE_NAME)
            db = AppDatabase.getInstance(app)
            clearDatabase()
        }
    }

    @After
    fun tearDown() {
        createdViewModels.forEach { clearViewModel(it) }
        createdViewModels.clear()
        com.example.data.api.GoldChartApiClient.baseUrlOverride = null
        com.example.data.api.NetworkClientProvider.resetForTests()
        runBlocking {
            clearDatabase()
        }
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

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
            val clearMethod = androidx.lifecycle.ViewModel::class.java
                .getDeclaredMethod("clear\$lifecycle_viewmodel_release")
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

    private fun resetAppDatabaseSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        val existing = field.get(null) as? AppDatabase
        if (existing != null) {
            try {
                existing.close()
            } catch (_: Exception) {
            }
            field.set(null, null)
        }
        try {
            val verifiedField = AppDatabase::class.java.getDeclaredField("isVerifiedOpen")
            verifiedField.isAccessible = true
            verifiedField.setBoolean(null, false)
        } catch (_: Exception) {
        }
    }

    private suspend fun clearDatabase() {
        db.inventoryDao().deleteAllInventory()
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            db.clearAllTables()
        }
    }

    private fun setOfflineNetwork() {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork
        if (active != null) {
            Shadows.shadowOf(cm).setNetworkCapabilities(active, null)
        }
        assertFalse("شبکه باید در حالت تست آفلاین قطع باشد", NetworkUtils.isNetworkAvailable(app))
    }

    private fun setOnlineNetwork() {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork
        assertNotNull("شبکه فعال Robolectric باید موجود باشد", active)
        val caps = ShadowNetworkCapabilities.newInstance()
        Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        Shadows.shadowOf(caps).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        Shadows.shadowOf(cm).setNetworkCapabilities(active!!, caps)
        assertTrue("شبکه باید در حالت تست آنلاین متصل باشد", NetworkUtils.isNetworkAvailable(app))
    }

    private fun startLocalChartServer(
        handler: (symbol: String, period: String) -> Pair<Int, String>
    ): HttpServer {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 32)
        server.executor = Executors.newFixedThreadPool(8)
        server.createContext("/ap.php") { exchange ->
            try {
                val query = exchange.requestURI.rawQuery.orEmpty()
                val params = query.split("&").mapNotNull { part ->
                    val idx = part.indexOf('=')
                    if (idx > 0) part.substring(0, idx) to part.substring(idx + 1) else null
                }.toMap()
                val sym = params["symbol"].orEmpty()
                val period = params["period"].orEmpty()
                val (code, body) = handler(sym, period)
                val bytes = body.toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                exchange.sendResponseHeaders(code, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            } catch (_: Exception) {
            } finally {
                try {
                    exchange.close()
                } catch (_: Exception) {
                }
            }
        }
        server.start()
        return server
    }

    private fun waitUntil(timeoutMs: Long = 8_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(20)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition timed out after ${timeoutMs}ms", condition())
    }

    private fun marketItem(
        key: String,
        price: Double,
        status: PriceStatus = PriceStatus.VALID,
        sourceTimestamp: Long = freshSourceTs,
        fetchTimestamp: Long = baseNowMs - 60_000L,
        id: String = key,
        title: String = key
    ) = MarketItem(
        id = id,
        title = title,
        price = price,
        priceFormatted = PersianFormatters.formatCurrency(price),
        changePercent = 0.0,
        sparklinePoints = emptyList(),
        iconType = MarketIconType.GOLD_BAR,
        symbolKey = key,
        status = status,
        sourceTimestamp = sourceTimestamp,
        fetchTimestamp = fetchTimestamp
    )

    private fun goldItem(
        id: Long = 1L,
        barcode: String = "GLD-$id",
        title: String = "انگشتر طلا ۱۸ عیار",
        goldType: String = "انگشتر",
        weight: Double = 10.0,
        stoneWeight: Double = 0.0,
        netWeight: Double = weight - stoneWeight,
        carat: Int = 750,
        quantity: Int = 1,
        status: String = GoldItemEntity.STATUS_AVAILABLE,
        isActive: Boolean = true,
        purchasePricePerGram: Long = 0L,
        serialBarcodes: String = ""
    ) = GoldItemEntity(
        id = id,
        barcode = barcode,
        title = title,
        goldType = goldType,
        weight = weight,
        stoneWeight = stoneWeight,
        netWeight = netWeight,
        carat = carat,
        quantity = quantity,
        status = status,
        isActive = isActive,
        purchasePricePerGram = purchasePricePerGram,
        serialBarcodes = serialBarcodes
    )

    private fun bankCoinItem(
        id: Long = 100L,
        barcode: String = "CM-$id",
        title: String = "سکه امامی",
        goldType: String = "سکه",
        quantity: Int = 2,
        carat: Int = 900,
        purchasePricePerGram: Long = 0L,
        serialBarcodes: String = ""
    ) = GoldItemEntity(
        id = id,
        barcode = barcode,
        title = title,
        goldType = goldType,
        weight = 0.0,
        stoneWeight = 0.0,
        netWeight = 0.0,
        carat = carat,
        quantity = quantity,
        status = GoldItemEntity.STATUS_AVAILABLE,
        isActive = true,
        purchasePricePerGram = purchasePricePerGram,
        serialBarcodes = serialBarcodes
    )

    // =========================================================================
    // سناریو ۱: طلای ۱۸ عیار با قیمت VALID نماد gold18 و کلید جایگزین gold_18k
    // =========================================================================
    @Test
    fun t01_onlineValid18kGoldValuation() {
        val items = listOf(
            goldItem(id = 1L, title = "النگو طلا", weight = 12.5, netWeight = 12.5, carat = 750)
        )
        val market = listOf(
            marketItem(key = "gold18", price = 7_200_000.0, status = PriceStatus.VALID)
        )

        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = items,
            marketItems = market,
            nowMs = baseNowMs
        )

        assertEquals(InventoryValuationStatus.COMPLETE, res.status)
        assertEquals(90_000_000L, res.totalValueToman)
        assertFalse(res.usesStalePrice)
        assertEquals(1, res.pricedItemCount)
        assertEquals(0, res.unpricedItemCount)
        assertEquals(freshSourceTs, res.oldestEffectiveTimestampMs)

        // بررسی کلید جایگزین gold_18k
        val altMarket = listOf(
            marketItem(key = "gold_18k", id = "gold_18k", price = 7_200_000.0, status = PriceStatus.VALID)
        )
        val altRes = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = items,
            marketItems = altMarket,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.COMPLETE, altRes.status)
        assertEquals(90_000_000L, altRes.totalValueToman)
    }

    // =========================================================================
    // سناریو ۲: طلای ۲۴ عیار و شمش (قیمت مستقیم ۲۴ عیار و اشتقاق از ۱۸ عیار واقعی)
    // =========================================================================
    @Test
    fun t02_24kAndIngotDirectPriceAnd18kDerivedFallback() {
        val ingot = goldItem(
            id = 1L,
            title = "شمش ۲۴ عیار",
            goldType = "GOLD_INGOT",
            weight = 5.0,
            netWeight = 5.0,
            carat = 999
        )

        // الف) قیمت مستقیم gold24 موجود باشد -> دقیقاً از gold24 محاسبه شود
        val directMarket = listOf(
            marketItem(key = "gold18", price = 7_500_000.0, status = PriceStatus.VALID, sourceTimestamp = freshSourceTs),
            marketItem(key = "gold24", price = 10_200_000.0, status = PriceStatus.VALID, sourceTimestamp = freshSourceTs)
        )
        val directRes = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = listOf(ingot),
            marketItems = directMarket,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.COMPLETE, directRes.status)
        assertEquals(51_000_000L, directRes.totalValueToman)
        assertFalse(directRes.usesStalePrice)

        // ب) قیمت مستقیم ۲۴ عیار نباشد یا SAMPLE باشد -> اشتقاق از ۱۸ عیار واقعی (999/750) و ارث‌بردن وضعیت و timestamp
        val derivedMarket = listOf(
            marketItem(key = "gold18", price = 7_500_000.0, status = PriceStatus.STALE, sourceTimestamp = staleSourceTs),
            marketItem(key = "gold24", price = 99_999_999.0, status = PriceStatus.SAMPLE, sourceTimestamp = freshSourceTs)
        )
        val derivedRes = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = listOf(ingot),
            marketItems = derivedMarket,
            nowMs = baseNowMs
        )
        // 7_500_000 * 999 / 750 = 9_990_000 -> * 5g = 49_950_000
        assertEquals(InventoryValuationStatus.COMPLETE, derivedRes.status)
        assertEquals(49_950_000L, derivedRes.totalValueToman)
        assertTrue("نرخ مشتق‌شده ۲۴ عیار باید وضعیت STALE را از ۱۸ عیار به ارث ببرد", derivedRes.usesStalePrice)
        assertEquals(staleSourceTs, derivedRes.oldestEffectiveTimestampMs)

        // ج) کلید geram24 مستقیم، حتی وقتی gold18 ناموجود است
        val geram24Only = listOf(
            marketItem(key = "geram24", id = "geram24", price = 10_000_000.0, status = PriceStatus.VALID)
        )
        val geram24Res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = listOf(ingot),
            marketItems = geram24Only,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.COMPLETE, geram24Res.status)
        assertEquals(50_000_000L, geram24Res.totalValueToman)
    }

    // =========================================================================
    // سناریو ۳: سایر عیارها (۲۱، ۱۴، آبشده ۷۴۰)، کسر سنگ و فرمول‌های موجود MoneyMath
    // =========================================================================
    @Test
    fun t03_otherCaratsStoneDeductionAndExistingFormulas() {
        val item21kWithStone = goldItem(
            id = 1L,
            title = "دستبند ۲۱ عیار نگین‌دار",
            goldType = "دستبند",
            weight = 12.0,
            stoneWeight = 2.0,
            netWeight = 0.0, // باید weight - stoneWeight = 10.0 محاسبه شود
            carat = 875
        )
        val itemMelted740 = goldItem(
            id = 2L,
            title = "آبشده ۷۴۰",
            goldType = "آبشده",
            weight = 10.0,
            stoneWeight = 0.0,
            netWeight = 10.0,
            carat = 740
        )
        val market = listOf(
            marketItem(key = "gold18", price = 7_500_000.0, status = PriceStatus.VALID)
        )

        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = listOf(item21kWithStone, itemMelted740),
            marketItems = market,
            nowMs = baseNowMs
        )

        // 21K: 10.0 * (7_500_000 * 875 / 750) = 10.0 * 8_750_000 = 87_500_000
        // Melted 740: 10.0 * (7_500_000 * 740 / 750) = 10.0 * 7_400_000 = 74_000_000
        assertEquals(InventoryValuationStatus.COMPLETE, res.status)
        assertEquals(161_500_000L, res.totalValueToman)
    }

    // =========================================================================
    // سناریو ۴: تمام سکه‌های بانکی (امامی، بهار، نیم، ربع، گرمی) با تطبیق دقیق نوع و تعداد
    // =========================================================================
    @Test
    fun t04_bankCoinsExactMatchAndQuantityMultiplication() {
        val items = listOf(
            bankCoinItem(id = 1L, title = "سکه امامی", quantity = 2),
            bankCoinItem(id = 2L, title = "سکه بهار آزادی", quantity = 1),
            bankCoinItem(id = 3L, title = "نیم سکه", quantity = 3),
            bankCoinItem(id = 4L, title = "ربع سکه", quantity = 4),
            bankCoinItem(id = 5L, title = "سکه گرمی", quantity = 5)
        )
        val market = listOf(
            marketItem(key = "coin", price = 80_000_000.0, status = PriceStatus.VALID),
            marketItem(key = "bahar", price = 75_000_000.0, status = PriceStatus.VALID),
            marketItem(key = "nim", price = 45_000_000.0, status = PriceStatus.VALID),
            marketItem(key = "rob", price = 25_000_000.0, status = PriceStatus.VALID),
            marketItem(key = "geram", price = 14_000_000.0, status = PriceStatus.VALID, title = "سکه گرمی")
        )

        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = items,
            marketItems = market,
            nowMs = baseNowMs
        )

        // 2*80M + 1*75M + 3*45M + 4*25M + 5*14M = 160M + 75M + 135M + 100M + 70M = 540M
        assertEquals(InventoryValuationStatus.COMPLETE, res.status)
        assertEquals(540_000_000L, res.totalValueToman)
        assertEquals(5, res.pricedItemCount)
        assertEquals(15, res.pricedUnitCount)

        // نبود قیمت نیم سکه نباید از قیمت سکه امامی یا بهار استفاده کند
        val marketWithoutNim = market.filterNot { it.symbolKey == "nim" }
        val partialRes = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = items,
            marketItems = marketWithoutNim,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.PARTIAL, partialRes.status)
        assertEquals(540_000_000L - 135_000_000L, partialRes.totalValueToman)
        assertEquals(4, partialRes.pricedItemCount)
        assertEquals(1, partialRes.unpricedItemCount)
        assertEquals(3, partialRes.unpricedUnitCount)
    }

    // =========================================================================
    // سناریو ۵: تفکیک دقیق سکه پارسیان (وزنی از طلای ۱۸ عیار) از سکه بانکی (عددی)
    // =========================================================================
    @Test
    fun t05_parsianVsBankCoinDistinction() {
        val parsian = goldItem(
            id = 1L,
            title = "سکه پارسیان ۵۰۰ سوتی",
            goldType = "سکه پارسیان",
            weight = 0.5,
            netWeight = 0.5,
            carat = 750,
            quantity = 1
        )
        val emami = bankCoinItem(id = 2L, title = "سکه امامی", quantity = 1)

        assertFalse(InventoryStockChecker.isStandardBankCoin(parsian))
        assertTrue(InventoryStockChecker.isStandardBankCoin(emami))

        // فقط قیمت طلای ۱۸ عیار موجود است (بدون قیمت سکه امامی)
        val marketOnly18k = listOf(
            marketItem(key = "gold18", price = 8_000_000.0, status = PriceStatus.VALID)
        )
        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = listOf(parsian, emami),
            marketItems = marketOnly18k,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.PARTIAL, res.status)
        assertEquals(4_000_000L, res.totalValueToman) // پارسیان = 0.5g * 8M
        assertEquals(1, res.pricedItemCount)
        assertEquals(1, res.unpricedItemCount)
    }

    // =========================================================================
    // سناریو ۶: رد قطعی قیمت SAMPLE حتی با مقدار مثبت و timestamp معتبر
    // =========================================================================
    @Test
    fun t06_rejectsSamplePricesEvenWhenPositive() {
        val items = listOf(
            goldItem(id = 1L, weight = 10.0, netWeight = 10.0, carat = 750),
            bankCoinItem(id = 2L, title = "سکه امامی", quantity = 1)
        )
        val sampleMarket = listOf(
            marketItem(key = "gold18", price = 11_500_000.0, status = PriceStatus.SAMPLE, sourceTimestamp = freshSourceTs),
            marketItem(key = "gold24", price = 15_330_000.0, status = PriceStatus.SAMPLE, sourceTimestamp = freshSourceTs),
            marketItem(key = "coin", price = 112_000_000.0, status = PriceStatus.SAMPLE, sourceTimestamp = freshSourceTs)
        )

        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = items,
            marketItems = sampleMarket,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.UNAVAILABLE, res.status)
        assertNull(res.totalValueToman)
        assertEquals(0, res.pricedItemCount)
        assertEquals(2, res.unpricedItemCount)
    }

    // =========================================================================
    // سناریو ۷: رد ۲۳٬۱۰۰٬۰۰۰، defaultPrice، purchasePricePerGram و ورودی دستی ماشین‌حساب
    // =========================================================================
    @Test
    fun t07_rejectsDefaultAndHardcodedFallbacksAndManualCalculatorInput() {
        val goldWithPurchaseCost = goldItem(
            id = 1L,
            weight = 10.0,
            netWeight = 10.0,
            carat = 750,
            purchasePricePerGram = 6_500_000L
        )
        val coinWithPurchaseCost = bankCoinItem(
            id = 2L,
            title = "سکه امامی",
            quantity = 2,
            purchasePricePerGram = 70_000_000L
        )

        // لیست نماد خالی -> نباید از 23_100_000L، CoinType.defaultPrice یا purchasePricePerGram استفاده شود
        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = listOf(goldWithPurchaseCost, coinWithPurchaseCost),
            marketItems = emptyList(),
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.UNAVAILABLE, res.status)
        assertNull(res.totalValueToman)
        assertNotEquals(231_000_000L, res.totalValueToman)
        assertNotEquals(CoinType.EMAMI.defaultPrice * 2L, res.totalValueToman)
    }

    // =========================================================================
    // سناریو ۸: رد قیمت‌های صفر، منفی، NaN، Infinity و UNAVAILABLE
    // =========================================================================
    @Test
    fun t08_rejectsZeroNegativeNaNInfinityAndUnavailable() {
        assertNull(InventoryValuationUtil.parseValidTomanPrice(0.0))
        assertNull(InventoryValuationUtil.parseValidTomanPrice(-5_000_000.0))
        assertNull(InventoryValuationUtil.parseValidTomanPrice(Double.NaN))
        assertNull(InventoryValuationUtil.parseValidTomanPrice(Double.POSITIVE_INFINITY))
        assertNull(InventoryValuationUtil.parseValidTomanPrice(Double.NEGATIVE_INFINITY))

        val items = listOf(goldItem(id = 1L, weight = 5.0, netWeight = 5.0, carat = 750))
        val invalidCandidates = listOf(
            marketItem(key = "gold18", price = 0.0, status = PriceStatus.VALID),
            marketItem(key = "gold18", price = -1_000_000.0, status = PriceStatus.VALID),
            marketItem(key = "gold18", price = Double.NaN, status = PriceStatus.VALID),
            marketItem(key = "gold18", price = Double.POSITIVE_INFINITY, status = PriceStatus.VALID),
            marketItem(key = "gold18", price = Double.NEGATIVE_INFINITY, status = PriceStatus.STALE),
            marketItem(key = "gold18", price = 7_000_000.0, status = PriceStatus.UNAVAILABLE)
        )

        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = items,
            marketItems = invalidCandidates,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.UNAVAILABLE, res.status)
        assertNull(res.totalValueToman)
    }

    // =========================================================================
    // سناریو ۹: سکه بانکی نامشخص هرگز نباید به سکه امامی یا پارسیان Fallback کند
    // =========================================================================
    @Test
    fun t09_unknownBankCoinNeverDefaultsToEmami() {
        val unknownCoinCarat750 = bankCoinItem(
            id = 1L,
            barcode = "CK-999",
            title = "سکه بانکی خاص",
            goldType = "سکه",
            quantity = 3,
            carat = 750 // حتی با عیار پیش‌فرض ۷۵۰ نباید به PARSIAN یا EMAMI نگاشت شود
        )
        assertTrue(InventoryStockChecker.isStandardBankCoin(unknownCoinCarat750))
        assertNull(InventoryValuationUtil.resolveBankCoinType(unknownCoinCarat750))

        val market = listOf(
            marketItem(key = "gold18", price = 7_500_000.0, status = PriceStatus.VALID),
            marketItem(key = "coin", price = 85_000_000.0, status = PriceStatus.VALID)
        )
        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = listOf(unknownCoinCarat750),
            marketItems = market,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.UNAVAILABLE, res.status)
        assertNull(res.totalValueToman)
        assertEquals(1, res.unpricedItemCount)
        assertEquals(3, res.unpricedUnitCount)
    }

    // =========================================================================
    // سناریو ۱۰: حالت آفلاین با قیمت‌های واقعی ذخیره‌شده (STALE + timestamp واقعی)
    // =========================================================================
    @Test
    fun t10_offlineValidCachedPricesAndStaleTimestamp() {
        val items = listOf(goldItem(id = 1L, weight = 10.0, netWeight = 10.0, carat = 750))
        val cachedMarket = listOf(
            marketItem(
                key = "gold18",
                price = 7_100_000.0,
                status = PriceStatus.STALE,
                sourceTimestamp = staleSourceTs,
                fetchTimestamp = staleSourceTs + 60_000L
            )
        )

        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = items,
            marketItems = cachedMarket,
            nowMs = baseNowMs
        )

        assertEquals(InventoryValuationStatus.COMPLETE, res.status)
        assertEquals(71_000_000L, res.totalValueToman)
        assertTrue(res.usesStalePrice)
        assertEquals(staleSourceTs, res.oldestEffectiveTimestampMs)

        val notice = InventoryValuationUtil.formatStaleNotice(res, tehranTz)
        assertTrue(notice.contains(InventoryValuationUtil.MESSAGE_STALE_PREFIX))
        assertTrue(notice.contains("/"))
        assertTrue(notice.contains(":"))
    }

    // =========================================================================
    // سناریو ۱۱: پس از بستن و باز کردن مجدد برنامه (بازیابی واقعی از Room بدون اینترنت)
    // =========================================================================
    @Test
    fun t11_afterAppRestartRestoresFromRoomDbWithoutInternet() = runBlocking {
        // ۱. ذخیره قیمت‌های واقعی در جدول market_prices روی دیتابیس فایل‌محور Room
        val persistedSourceTs = baseNowMs - 4 * 3600 * 1000L
        val persistedFetchTs = baseNowMs - 3 * 3600 * 1000L
        db.marketPriceDao().insertOrUpdatePrices(
            listOf(
                MarketPriceEntity(
                    symbolKey = "gold18",
                    title = "طلای ۱۸ عیار",
                    price = 7_400_000.0,
                    priceFormatted = "۷,۴۰۰,۰۰۰",
                    changePercent = 1.2,
                    sparklinePoints = "",
                    currency = "تومان",
                    lastUpdatedTimestamp = persistedSourceTs,
                    sourceTimestamp = persistedSourceTs,
                    fetchTimestamp = persistedFetchTs
                ),
                MarketPriceEntity(
                    symbolKey = "coin",
                    title = "سکه امامی",
                    price = 82_000_000.0,
                    priceFormatted = "۸۲,۰۰۰,۰۰۰",
                    changePercent = 0.8,
                    sparklinePoints = "",
                    currency = "تومان",
                    lastUpdatedTimestamp = persistedSourceTs,
                    sourceTimestamp = persistedSourceTs,
                    fetchTimestamp = persistedFetchTs
                )
            )
        )

        // ۲. شبیه‌سازی کامل بستن برنامه و راه‌اندازی مجدد در حالت آفلاین (قطع شبکه)
        resetAppDatabaseSingleton()
        db = AppDatabase.getInstance(app)
        setOfflineNetwork()

        val restartedVm = createTrackedViewModel()
        waitUntil {
            restartedVm.startupState.value is StartupState.Ready &&
                restartedVm.uiState.value.isMarketPricesLoadedFromDb
        }

        val state = restartedVm.uiState.value
        assertTrue(state.isMarketPricesLoadedFromDb)
        assertTrue(state.hasCachedMarketPrices)
        assertFalse(state.isMarketLive)

        val items = listOf(
            goldItem(id = 1L, weight = 10.0, netWeight = 10.0, carat = 750),
            bankCoinItem(id = 2L, title = "سکه امامی", quantity = 1)
        )
        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = items,
            marketItems = state.marketItems,
            isMarketPricesLoaded = state.isMarketPricesLoadedFromDb,
            nowMs = baseNowMs
        )

        // 10 * 7_400_000 + 82_000_000 = 156_000_000
        assertEquals(InventoryValuationStatus.COMPLETE, res.status)
        assertEquals(156_000_000L, res.totalValueToman)
        assertTrue(res.usesStalePrice)
        // timestamp واقعی ذخیره‌شده باید حفظ شود نه زمان بازگردانی
        assertEquals(persistedSourceTs, res.oldestEffectiveTimestampMs)
    }

    // =========================================================================
    // سناریو ۱۲: نصب اولیه بدون هیچ قیمت ذخیره‌شده (عدم نمایش ۰ یا قیمت فرضی)
    // =========================================================================
    @Test
    fun t12_firstInstallNoSavedPricesShowsUnavailableNeverZeroOrFake() = runBlocking {
        setOfflineNetwork()
        assertTrue(db.marketPriceDao().getAllPrices().isEmpty())

        val freshVm = createTrackedViewModel()
        waitUntil {
            freshVm.startupState.value is StartupState.Ready &&
                freshVm.uiState.value.isMarketPricesLoadedFromDb
        }

        val state = freshVm.uiState.value
        assertTrue(state.isMarketPricesLoadedFromDb)
        assertFalse(state.hasCachedMarketPrices)

        val items = listOf(
            goldItem(id = 1L, weight = 10.0, netWeight = 10.0, carat = 750),
            bankCoinItem(id = 2L, title = "سکه امامی", quantity = 1)
        )
        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = items,
            marketItems = state.marketItems,
            isMarketPricesLoaded = state.isMarketPricesLoadedFromDb,
            nowMs = baseNowMs
        )

        assertEquals(InventoryValuationStatus.UNAVAILABLE, res.status)
        assertNull(res.totalValueToman)
        assertEquals(0, res.pricedItemCount)
        assertEquals(2, res.unpricedItemCount)
    }

    // =========================================================================
    // سناریو ۱۳: جلوگیری از نمایش پیام اشتباه یا قیمت فرضی پیش از تکمیل بارگذاری اولیه
    // =========================================================================
    @Test
    fun t13_loadingStateBeforeInitialDbRestorePreventsPrematureUnavailableFlash() {
        val items = listOf(goldItem(id = 1L, weight = 5.0, netWeight = 5.0, carat = 750))

        // پیش از اتمام بارگذاری DB
        val beforeDbLoaded = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = items,
            marketItems = emptyList(),
            isMarketPricesLoaded = false,
            isInventoryStatsReady = true,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.LOADING, beforeDbLoaded.status)
        assertNull(beforeDbLoaded.totalValueToman)

        // پیش از اتمام محاسبه statsSnapshot
        val beforeStatsReady = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = emptyList(),
            marketItems = emptyList(),
            isMarketPricesLoaded = true,
            isInventoryStatsReady = false,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.LOADING, beforeStatsReady.status)
        assertNull(beforeStatsReady.totalValueToman)
    }

    // =========================================================================
    // سناریو ۱۴: خطای سرور آخرین قیمت واقعی ذخیره‌شده را حفظ می‌کند (بدون بازنویسی با SAMPLE/0)
    // =========================================================================
    @Test
    fun t14_serverFetchFailurePreservesLastSavedRealPriceInDb() = runBlocking {
        val savedTs = baseNowMs - 2 * 3600 * 1000L
        db.marketPriceDao().insertOrUpdatePrice(
            MarketPriceEntity(
                symbolKey = "gold18",
                title = "طلای ۱۸ عیار",
                price = 7_650_000.0,
                priceFormatted = "۷,۶۵۰,۰۰۰",
                changePercent = 0.5,
                sparklinePoints = "",
                currency = "تومان",
                lastUpdatedTimestamp = savedTs,
                sourceTimestamp = savedTs,
                fetchTimestamp = savedTs
            )
        )

        // سرور روی پورت بسته‌ی 127.0.0.1:1 خطا می‌دهد؛ قیمت واقعی نباید بازنویسی شود
        val vm = createTrackedViewModel()
        waitUntil {
            vm.startupState.value is StartupState.Ready &&
                vm.uiState.value.isMarketPricesLoadedFromDb &&
                !vm.uiState.value.isMarketUpdating
        }

        val dbRow = db.marketPriceDao().getPriceBySymbol("gold18")
        assertNotNull(dbRow)
        assertEquals(7_650_000.0, dbRow!!.price, 0.01)

        val stateItem = vm.uiState.value.marketItems.first { it.symbolKey == "gold18" }
        assertEquals(7_650_000.0, stateItem.price, 0.01)
        assertEquals(PriceStatus.STALE, stateItem.status)

        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = listOf(goldItem(id = 1L, weight = 2.0, netWeight = 2.0)),
            marketItems = vm.uiState.value.marketItems,
            isMarketPricesLoaded = true,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.COMPLETE, res.status)
        assertEquals(15_300_000L, res.totalValueToman)
        assertTrue(res.usesStalePrice)
    }

    // =========================================================================
    // سناریو ۱۵: ارزش‌گذاری ناقص (۸۰ از ۱۰۰ قلم + شفافیت تعداد اقلام و واحدها)
    // =========================================================================
    @Test
    fun t15_partialValuationMixedPricedAndUnpricedItemsAndCounts() {
        val pricedGoldItems = (1..80).map { i ->
            goldItem(id = i.toLong(), weight = 1.0, netWeight = 1.0, carat = 750)
        }
        val unpricedCoinItems = (81..100).map { i ->
            bankCoinItem(id = i.toLong(), title = "سکه گرمی", quantity = 1)
        }
        val market = listOf(
            marketItem(key = "gold18", price = 7_000_000.0, status = PriceStatus.VALID)
        )

        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = pricedGoldItems + unpricedCoinItems,
            marketItems = market,
            nowMs = baseNowMs
        )

        assertEquals(InventoryValuationStatus.PARTIAL, res.status)
        assertEquals(80L * 7_000_000L, res.totalValueToman)
        assertEquals(80, res.pricedItemCount)
        assertEquals(20, res.unpricedItemCount)
        assertEquals(100, res.totalItemCount)
        assertEquals(80, res.pricedUnitCount)
        assertEquals(20, res.unpricedUnitCount)
        assertEquals(100, res.totalUnitCount)

        val warning = InventoryValuationUtil.formatPartialValuationWarning(res)
        assertEquals(
            "ارزش‌گذاری ناقص است. قیمت ۲۰ قلم از ۱۰۰ قلم موجودی در دسترس نیست.",
            warning
        )

        // در حالت پارت چندعددی (تعداد کل واحد != تعداد اقلام)، هر دو عدد بدون ابهام بیان می‌شوند
        val batchItems = listOf(
            goldItem(id = 1L, weight = 5.0, netWeight = 5.0, quantity = 2),
            bankCoinItem(id = 2L, title = "سکه گرمی", quantity = 4)
        )
        val batchRes = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = batchItems,
            marketItems = market,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.PARTIAL, batchRes.status)
        val batchWarning = InventoryValuationUtil.formatPartialValuationWarning(batchRes)
        assertTrue(batchWarning.contains("۱ قلم (۴ عدد)"))
        assertTrue(batchWarning.contains("۲ قلم (۶ عدد)"))
    }

    // =========================================================================
    // سناریو ۱۶: انبار واقعاً خالی -> وضعیت EMPTY_INVENTORY و مقدار معتبر ۰
    // =========================================================================
    @Test
    fun t16_trulyEmptyInventoryReturnsValidZero() {
        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = emptyList(),
            marketItems = emptyList(),
            isMarketPricesLoaded = true,
            isInventoryStatsReady = true,
            nowMs = baseNowMs
        )

        assertEquals(InventoryValuationStatus.EMPTY_INVENTORY, res.status)
        assertEquals(0L, res.totalValueToman)
        assertTrue(res.hasPricedValue)
        assertFalse(res.usesStalePrice)
    }

    // =========================================================================
    // سناریو ۱۷: انبار غیرخالی بدون هیچ قلم قابل قیمت‌گذاری -> هرگز ۰ برنگرداند
    // =========================================================================
    @Test
    fun t17_nonEmptyInventoryWithNoPriceableItemsNeverShowsZero() {
        val items = listOf(
            goldItem(id = 1L, weight = 3.5, netWeight = 3.5, carat = 750)
        )
        // تنها نماد سکه موجود است ولی کالای انبار طلای ۱۸ عیار است
        val market = listOf(
            marketItem(key = "coin", price = 80_000_000.0, status = PriceStatus.VALID)
        )
        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = items,
            marketItems = market,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.UNAVAILABLE, res.status)
        assertNull(res.totalValueToman)
        assertFalse(res.hasPricedValue)
    }

    // =========================================================================
    // سناریو ۱۸: اولویت sourceTimestamp بر fetchTimestamp، رد زمان نامعتبر و عدم جعل زمان بازگردانی
    // =========================================================================
    @Test
    fun t18_timestampPrioritySourceOverFetchAndNeverRestoreTime() {
        val item = goldItem(id = 1L, weight = 1.0, netWeight = 1.0, carat = 750)

        // الف) هر دو معتبر -> sourceTimestamp اولویت دارد
        val bothValid = listOf(
            marketItem(
                key = "gold18",
                price = 7_000_000.0,
                status = PriceStatus.STALE,
                sourceTimestamp = olderSourceTs,
                fetchTimestamp = staleSourceTs
            )
        )
        val resBoth = InventoryValuationUtil.calculateValuation(listOf(item), bothValid, nowMs = baseNowMs)
        assertEquals(olderSourceTs, resBoth.oldestEffectiveTimestampMs)

        // ب) sourceTimestamp=0 و fetchTimestamp معتبر -> از fetchTimestamp استفاده و STALE تلقی می‌شود
        val fetchOnly = listOf(
            marketItem(
                key = "gold18",
                price = 7_000_000.0,
                status = PriceStatus.VALID,
                sourceTimestamp = 0L,
                fetchTimestamp = staleSourceTs
            )
        )
        val resFetchOnly = InventoryValuationUtil.calculateValuation(listOf(item), fetchOnly, nowMs = baseNowMs)
        assertEquals(InventoryValuationStatus.COMPLETE, resFetchOnly.status)
        assertTrue(resFetchOnly.usesStalePrice)
        assertEquals(staleSourceTs, resFetchOnly.oldestEffectiveTimestampMs)

        // ج) هر دو timestamp نامعتبر (صفر یا قبل از ۲۰۲۰ یا آینده غیرمنطقی) -> نرخ رد می‌شود
        val invalidTsMarket = listOf(
            marketItem(key = "gold18", price = 7_000_000.0, status = PriceStatus.STALE, sourceTimestamp = 0L, fetchTimestamp = 0L),
            marketItem(key = "gold18", price = 7_000_000.0, status = PriceStatus.VALID, sourceTimestamp = 1_000_000L, fetchTimestamp = 1_000_000L),
            marketItem(key = "gold18", price = 7_000_000.0, status = PriceStatus.VALID, sourceTimestamp = baseNowMs + 3600_000L, fetchTimestamp = baseNowMs + 3600_000L)
        )
        val resInvalidTs = InventoryValuationUtil.calculateValuation(listOf(item), invalidTsMarket, nowMs = baseNowMs)
        assertEquals(InventoryValuationStatus.UNAVAILABLE, resInvalidTs.status)
        assertNull(resInvalidTs.totalValueToman)

        // د) نگاشت از MarketPriceEntity نباید timestamp واقعی را با زمان فعلی جایگزین کند
        val entity = MarketPriceEntity(
            symbolKey = "gold18",
            title = "طلای ۱۸ عیار",
            price = 7_000_000.0,
            priceFormatted = "۷,۰۰۰,۰۰۰",
            changePercent = 0.0,
            sparklinePoints = "",
            currency = "تومان",
            lastUpdatedTimestamp = baseNowMs,
            sourceTimestamp = olderSourceTs,
            fetchTimestamp = staleSourceTs
        )
        val mapped = InventoryValuationUtil.marketItemsFromEntities(listOf(entity))
        assertEquals(1, mapped.size)
        assertEquals(olderSourceTs, mapped.first().sourceTimestamp)
        assertEquals(staleSourceTs, mapped.first().fetchTimestamp)
        assertEquals(PriceStatus.STALE, mapped.first().status)
    }

    // =========================================================================
    // سناریو ۱۹: چند نماد با زمان‌های متفاوت -> نمایش قدیمی‌ترین / بازه و عدم تاثیر نمادهای مصرف‌نشده
    // =========================================================================
    @Test
    fun t19_multipleSymbolsDifferentTimestampsShowsOldestAndRange() {
        val tsOlder = baseNowMs - 5 * 3600 * 1000L
        val tsNewer = baseNowMs - 10 * 60 * 1000L

        val gold = goldItem(id = 1L, weight = 2.0, netWeight = 2.0)
        val coin = bankCoinItem(id = 2L, title = "سکه امامی", quantity = 1)

        val market = listOf(
            marketItem(key = "gold18", price = 7_000_000.0, status = PriceStatus.VALID, sourceTimestamp = tsNewer),
            marketItem(key = "coin", price = 80_000_000.0, status = PriceStatus.STALE, sourceTimestamp = tsOlder)
        )

        // وقتی هر دو کالا موجودند -> هر دو نرخ مصرف می‌شوند؛ oldest=tsOlder و newest=tsNewer
        val bothRes = InventoryValuationUtil.calculateValuation(listOf(gold, coin), market, nowMs = baseNowMs)
        assertEquals(InventoryValuationStatus.COMPLETE, bothRes.status)
        assertTrue(bothRes.usesStalePrice)
        assertEquals(tsOlder, bothRes.oldestEffectiveTimestampMs)
        assertEquals(tsNewer, bothRes.newestEffectiveTimestampMs)

        val label = InventoryValuationUtil.formatValuationTimestampLabel(bothRes, tehranTz)
        assertTrue("برچسب باید بازه قدیمی‌ترین تا جدیدترین را نشان دهد: $label", label.contains("تا"))

        // وقتی فقط طلا موجود است -> سکه مصرف‌نشده نباید وضعیت را STALE کند یا timestamp را قدیمی کند
        val goldOnlyRes = InventoryValuationUtil.calculateValuation(listOf(gold), market, nowMs = baseNowMs)
        assertFalse(goldOnlyRes.usesStalePrice)
        assertEquals(tsNewer, goldOnlyRes.oldestEffectiveTimestampMs)
        assertEquals(tsNewer, goldOnlyRes.newestEffectiveTimestampMs)
    }

    // =========================================================================
    // سناریو ۲۰: گذر نرخ VALID از مرز تازگی ۲ ساعته (FRESHNESS_LIMIT_MS)
    // =========================================================================
    @Test
    fun t20_freshnessAgingCrosses2HourBoundary() {
        val quoteTs = baseNowMs
        val item = goldItem(id = 1L, weight = 1.0, netWeight = 1.0)
        val market = listOf(
            marketItem(key = "gold18", price = 7_500_000.0, status = PriceStatus.VALID, sourceTimestamp = quoteTs)
        )

        // ۱ ساعت و ۵۹ دقیقه بعد -> همچنان زنده (VALID)
        val stillFreshRes = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = listOf(item),
            marketItems = market,
            nowMs = quoteTs + GoldCalculatorViewModel.FRESHNESS_LIMIT_MS - 60_000L
        )
        assertFalse(stillFreshRes.usesStalePrice)

        // ۲ ساعت و ۱ دقیقه بعد -> خودکار به STALE تنزل می‌یابد
        val expiredRes = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = listOf(item),
            marketItems = market,
            nowMs = quoteTs + GoldCalculatorViewModel.FRESHNESS_LIMIT_MS + 60_000L
        )
        assertEquals(InventoryValuationStatus.COMPLETE, expiredRes.status)
        assertTrue("پس از عبور از مرز ۲ ساعته، وضعیت باید به STALE تنزل یابد", expiredRes.usesStalePrice)
        assertEquals(quoteTs, expiredRes.oldestEffectiveTimestampMs)
    }

    // =========================================================================
    // سناریو ۲۱: تعدد و تعارض نمادها -> اولویت VALID بر STALE و جدیدتر بر قدیمی‌تر و رد SAMPLE
    // =========================================================================
    @Test
    fun t21_duplicateAndConflictingMarketSymbolsPreferValidThenNewer() {
        val item = goldItem(id = 1L, weight = 1.0, netWeight = 1.0)
        val conflictingMarket = listOf(
            marketItem(key = "gold18", price = 99_000_000.0, status = PriceStatus.SAMPLE, sourceTimestamp = baseNowMs),
            marketItem(key = "gold_18k", price = 6_800_000.0, status = PriceStatus.STALE, sourceTimestamp = olderSourceTs),
            marketItem(key = "gold18", price = 7_100_000.0, status = PriceStatus.STALE, sourceTimestamp = staleSourceTs),
            marketItem(key = "gold18", price = 7_300_000.0, status = PriceStatus.VALID, sourceTimestamp = freshSourceTs)
        )
        val res = InventoryValuationUtil.calculateValuation(listOf(item), conflictingMarket, nowMs = baseNowMs)
        assertEquals(InventoryValuationStatus.COMPLETE, res.status)
        assertEquals(7_300_000L, res.totalValueToman)
        assertFalse(res.usesStalePrice)

        // وقتی فقط دو STALE هست -> جدیدتر انتخاب شود
        val onlyStales = conflictingMarket.filter { it.status == PriceStatus.STALE }
        val resStale = InventoryValuationUtil.calculateValuation(listOf(item), onlyStales, nowMs = baseNowMs)
        assertEquals(7_100_000L, resStale.totalValueToman)
        assertTrue(resStale.usesStalePrice)
        assertEquals(staleSourceTs, resStale.oldestEffectiveTimestampMs)
    }

    // =========================================================================
    // سناریو ۲۲: حفظ کامل قواعد physicallyPresentItems / InventoryStockChecker
    // =========================================================================
    @Test
    fun t22_excludesNonPhysicallyPresentItemsPreservingStockCheckerRules() {
        val allItems = listOf(
            goldItem(id = 1L, weight = 5.0, netWeight = 5.0, status = GoldItemEntity.STATUS_AVAILABLE, isActive = true),
            goldItem(id = 2L, weight = 5.0, netWeight = 5.0, status = GoldItemEntity.STATUS_SOLD, isActive = true),
            goldItem(id = 3L, weight = 5.0, netWeight = 5.0, status = GoldItemEntity.STATUS_AVAILABLE, isActive = false),
            goldItem(id = 4L, weight = 5.0, netWeight = 5.0, status = GoldItemEntity.STATUS_RETURNED, isActive = true),
            goldItem(id = 5L, weight = 5.0, netWeight = 5.0, status = GoldItemEntity.STATUS_IN_MELTING, isActive = true),
            goldItem(id = 6L, weight = 5.0, netWeight = 5.0, status = GoldItemEntity.STATUS_MELTED, isActive = true),
            goldItem(id = 7L, weight = 5.0, netWeight = 5.0, status = GoldItemEntity.STATUS_IN_REPAIR, isActive = true),
            goldItem(id = 8L, weight = 5.0, netWeight = 5.0, status = GoldItemEntity.STATUS_IN_SALE, isActive = true),
            goldItem(id = 9L, weight = 0.0, netWeight = 0.0, status = GoldItemEntity.STATUS_AVAILABLE, isActive = true),
            goldItem(id = 10L, weight = 5.0, netWeight = 5.0, quantity = 0, status = GoldItemEntity.STATUS_AVAILABLE, isActive = true)
        )

        val stats = InventoryListProcessor.computeStats(
            allInventory = allItems,
            statusFilter = "موجود",
            locationFilter = "همه",
            categories = listOf("انگشتر")
        )
        assertEquals(1, stats.physicallyPresentItems.size)
        assertEquals(1L, stats.physicallyPresentItems.first().id)

        val market = listOf(marketItem(key = "gold18", price = 7_000_000.0, status = PriceStatus.VALID))
        val res = InventoryValuationUtil.calculateValuation(stats.physicallyPresentItems, market, nowMs = baseNowMs)
        assertEquals(InventoryValuationStatus.COMPLETE, res.status)
        assertEquals(35_000_000L, res.totalValueToman)
        assertEquals(1, res.totalItemCount)
    }

    // =========================================================================
    // سناریو ۲۳: حفظ دقیق قواعد اقلام چندعددی و پارت‌ها (طلا با وزن کل پارت، سکه بانکی با تعداد سریال/عدد)
    // =========================================================================
    @Test
    fun t23_batchMultiUnitGoldAndBankCoinRulesUnchanged() {
        // پارت طلا با ۵ عدد و وزن کل ۲۵ گرم -> ارزش بر اساس وزن کل پارت (۲۵ گرم) بدون ضرب مجدد در ۵
        val goldBatch = goldItem(
            id = 1L,
            title = "النگو پارت ۵ تایی",
            goldType = "النگو",
            weight = 25.0,
            netWeight = 25.0,
            carat = 750,
            quantity = 5
        )
        // پارت سکه بانکی با ۴ عدد و ۴ سریال فعال
        val coinBatch = bankCoinItem(
            id = 2L,
            barcode = "CM-BATCH-1",
            title = "سکه امامی",
            quantity = 4,
            serialBarcodes = "CM-1,CM-2,CM-3,CM-4"
        )
        assertEquals(4, InventoryStockChecker.resolveInventoryUnitCount(coinBatch))

        val market = listOf(
            marketItem(key = "gold18", price = 7_000_000.0, status = PriceStatus.VALID),
            marketItem(key = "coin", price = 80_000_000.0, status = PriceStatus.VALID)
        )
        val res = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = listOf(goldBatch, coinBatch),
            marketItems = market,
            nowMs = baseNowMs
        )
        // 25 * 7M + 4 * 80M = 175M + 320M = 495M
        assertEquals(InventoryValuationStatus.COMPLETE, res.status)
        assertEquals(495_000_000L, res.totalValueToman)
        assertEquals(2, res.totalItemCount)
        assertEquals(9, res.totalUnitCount)
    }

    // =========================================================================
    // سناریو ۲۴: دقت مالی BigDecimal / MoneyMath و ایمنی در برابر Overflow
    // =========================================================================
    @Test
    fun t24_bigDecimalPrecisionAndOverflowSafety() {
        // تست گرد کردن دقیق HALF_UP (بدون خطای Double مثل 0.1 + 0.2)
        val precisionItem = goldItem(id = 1L, weight = 0.333, netWeight = 0.333, carat = 750)
        val market = listOf(marketItem(key = "gold18", price = 7_000_001.0, status = PriceStatus.VALID))
        val expected = MoneyMath.toToman(
            BigDecimal("0.333").multiply(BigDecimal("7000001"))
        )
        val res = InventoryValuationUtil.calculateValuation(listOf(precisionItem), market, nowMs = baseNowMs)
        assertEquals(InventoryValuationStatus.COMPLETE, res.status)
        assertEquals(expected, res.totalValueToman)

        // تست ایمنی در برابر سرریز Long.MAX_VALUE: دو سکه با قیمت نزدیک به Long.MAX_VALUE / 2
        val hugeCoinItems = listOf(
            bankCoinItem(id = 1L, title = "سکه امامی", quantity = 1_000_000),
            bankCoinItem(id = 2L, title = "سکه امامی", quantity = 1_000_000)
        )
        val hugeMarket = listOf(
            marketItem(key = "coin", price = 9_000_000_000_000.0, status = PriceStatus.VALID)
        )
        val overflowRes = InventoryValuationUtil.calculateValuation(hugeCoinItems, hugeMarket, nowMs = baseNowMs)
        assertTrue("سرریز Long باید شناسایی شود و هرگز عدد منفی یا wrap‌شده برنگردد", overflowRes.hasPrecisionOverflow)
        assertEquals(InventoryValuationStatus.UNAVAILABLE, overflowRes.status)
        assertNull(overflowRes.totalValueToman)
    }

    // =========================================================================
    // سناریو ۲۵: محافظت در برابر بازنویسی نتیجه جدیدتر توسط محاسبه async قدیمی‌تر (Stale Result)
    // =========================================================================
    @Test
    fun t25_asyncGenerationGuardPreventsStaleResultOverwrite() = runBlocking {
        val guard = InventoryValuationGenerationGuard()
        val committedValue = AtomicReference<InventoryValuationResult?>(null)
        val slowStarted = CompletableDeferred<Unit>()
        val releaseSlow = CompletableDeferred<Unit>()

        val items = listOf(goldItem(id = 1L, weight = 10.0, netWeight = 10.0))
        val oldMarket = listOf(marketItem(key = "gold18", price = 6_000_000.0, status = PriceStatus.VALID))
        val newMarket = listOf(marketItem(key = "gold18", price = 8_000_000.0, status = PriceStatus.VALID))

        val slowJob = async(Dispatchers.Default) {
            guard.computeIfLatest(
                dispatcher = Dispatchers.Default,
                compute = {
                    slowStarted.complete(Unit)
                    releaseSlow.await()
                    InventoryValuationUtil.calculateValuation(items, oldMarket, nowMs = baseNowMs)
                },
                onCommit = { committedValue.set(it) }
            )
        }

        slowStarted.await()

        // محاسبه جدیدتر سریع‌تر تمام می‌شود و commit می‌گردد
        val fastCommitted = guard.computeIfLatest(
            dispatcher = Dispatchers.Default,
            compute = {
                InventoryValuationUtil.calculateValuation(items, newMarket, nowMs = baseNowMs)
            },
            onCommit = { committedValue.set(it) }
        )
        assertTrue(fastCommitted)
        assertEquals(80_000_000L, committedValue.get()?.totalValueToman)

        // اکنون محاسبه قدیمی‌تر آزاد و تمام می‌شود -> باید رد شود و 80M دست‌نخورده بماند
        releaseSlow.complete(Unit)
        val slowCommitted = slowJob.await()
        assertFalse("نتیجه قدیمی‌تر هرگز نباید جایگزین نتیجه جدیدتر شود", slowCommitted)
        assertEquals(80_000_000L, committedValue.get()?.totalValueToman)
    }

    // =========================================================================
    // سناریو ۲۶: اجرای واقعی محاسبه خارج از Main Thread (روی Dispatchers.Default)
    // =========================================================================
    @Test
    fun t26_asyncExecutionRunsOffMainThread() = runBlocking {
        val mainThreadName = Looper.getMainLooper().thread.name
        val workerThreadName = AtomicReference<String>("")
        val guard = InventoryValuationGenerationGuard()

        val items = listOf(goldItem(id = 1L, weight = 3.0, netWeight = 3.0))
        val market = listOf(marketItem(key = "gold18", price = 7_000_000.0, status = PriceStatus.VALID))

        val resultRef = AtomicReference<InventoryValuationResult?>(null)
        guard.computeIfLatest(
            dispatcher = Dispatchers.Default,
            compute = {
                workerThreadName.set(Thread.currentThread().name)
                InventoryValuationUtil.calculateValuation(items, market, nowMs = baseNowMs)
            },
            onCommit = { resultRef.set(it) }
        )

        assertNotEquals("محاسبه ارزش‌گذاری باید خارج از Main Thread اجرا شود", mainThreadName, workerThreadName.get())
        assertEquals(21_000_000L, resultRef.get()?.totalValueToman)
    }

    // =========================================================================
    // سناریو ۲۷: تست Compose UI — حالت کامل زنده و حالت آفلاین/قدیمی همراه با تاریخ و ساعت
    // =========================================================================
    @Test
    fun t27_composeUiRendersCompleteAndStaleTimestampBanner() {
        val staleResult = InventoryValuationResult(
            status = InventoryValuationStatus.COMPLETE,
            totalValueToman = 75_000_000L,
            pricedItemCount = 1,
            unpricedItemCount = 0,
            totalItemCount = 1,
            pricedUnitCount = 1,
            unpricedUnitCount = 0,
            totalUnitCount = 1,
            usesStalePrice = true,
            oldestEffectiveTimestampMs = staleSourceTs,
            newestEffectiveTimestampMs = staleSourceTs
        )

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                InventoryStatsSummaryBanner(
                    availableCount = 1,
                    availableWeight = 10.0,
                    valuation = staleResult,
                    timeZone = tehranTz
                )
            }
        }

        composeTestRule.onNodeWithTag("inventory_valuation_label_text")
            .assertIsDisplayed()
            .assertTextContains("ارزش تخمینی:", substring = true)
        composeTestRule.onNodeWithTag("inventory_valuation_value_text")
            .assertIsDisplayed()
            .assertTextContains(PersianFormatters.formatCurrency(75_000_000L), substring = true)
        composeTestRule.onNodeWithTag("inventory_valuation_stale_notice")
            .assertIsDisplayed()
            .assertTextContains(InventoryValuationUtil.MESSAGE_STALE_PREFIX, substring = true)
        composeTestRule.onNodeWithTag("inventory_valuation_unavailable_notice").assertDoesNotExist()
        composeTestRule.onNodeWithTag("inventory_valuation_partial_notice").assertDoesNotExist()
    }

    // =========================================================================
    // سناریو ۲۸: تست Compose UI — حالات PARTIAL، UNAVAILABLE، LOADING و EMPTY_INVENTORY
    // =========================================================================
    @Test
    fun t28_composeUiRendersPartialUnavailableLoadingAndEmptyStates() {
        val stateHolder = androidx.compose.runtime.mutableStateOf(
            InventoryValuationResult(
                status = InventoryValuationStatus.LOADING,
                totalValueToman = null,
                pricedItemCount = 0,
                unpricedItemCount = 0,
                totalItemCount = 2,
                pricedUnitCount = 0,
                unpricedUnitCount = 0,
                totalUnitCount = 2,
                usesStalePrice = false,
                oldestEffectiveTimestampMs = null,
                newestEffectiveTimestampMs = null
            )
        )

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                InventoryStatsSummaryBanner(
                    availableCount = 2,
                    availableWeight = 10.0,
                    valuation = stateHolder.value,
                    timeZone = tehranTz
                )
            }
        }

        // ۱. LOADING (بدون پیام خطای زودهنگام یا قیمت فرضی)
        composeTestRule.onNodeWithTag("inventory_valuation_value_text")
            .assertTextContains(InventoryValuationUtil.MESSAGE_LOADING, substring = true)
        composeTestRule.onNodeWithTag("inventory_valuation_unavailable_notice").assertDoesNotExist()

        // ۲. PARTIAL
        stateHolder.value = InventoryValuationResult(
            status = InventoryValuationStatus.PARTIAL,
            totalValueToman = 70_000_000L,
            pricedItemCount = 80,
            unpricedItemCount = 20,
            totalItemCount = 100,
            pricedUnitCount = 80,
            unpricedUnitCount = 20,
            totalUnitCount = 100,
            usesStalePrice = false,
            oldestEffectiveTimestampMs = freshSourceTs,
            newestEffectiveTimestampMs = freshSourceTs
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("inventory_valuation_label_text")
            .assertTextContains("ارزش اقلام قیمت‌گذاری‌شده:", substring = true)
        composeTestRule.onNodeWithTag("inventory_valuation_value_text")
            .assertTextContains(PersianFormatters.formatCurrency(70_000_000L), substring = true)
        composeTestRule.onNodeWithTag("inventory_valuation_partial_notice")
            .assertIsDisplayed()
            .assertTextContains("ارزش‌گذاری ناقص است. قیمت ۲۰ قلم از ۱۰۰ قلم موجودی در دسترس نیست.", substring = true)

        // ۳. UNAVAILABLE (انبار غیرخالی بدون قیمت -> هرگز «۰ ت» / «0 ت» نشان داده نشود)
        stateHolder.value = InventoryValuationResult(
            status = InventoryValuationStatus.UNAVAILABLE,
            totalValueToman = null,
            pricedItemCount = 0,
            unpricedItemCount = 2,
            totalItemCount = 2,
            pricedUnitCount = 0,
            unpricedUnitCount = 2,
            totalUnitCount = 2,
            usesStalePrice = false,
            oldestEffectiveTimestampMs = null,
            newestEffectiveTimestampMs = null
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("inventory_valuation_value_text")
            .assertTextContains("نامشخص", substring = true)
        composeTestRule.onNodeWithTag("inventory_valuation_unavailable_notice")
            .assertIsDisplayed()
            .assertTextContains(InventoryValuationUtil.MESSAGE_UNAVAILABLE, substring = true)
        composeTestRule.onNodeWithText("${PersianFormatters.formatCurrency(0L)} ت").assertDoesNotExist()
        composeTestRule.onNodeWithText("۰ ت").assertDoesNotExist()

        // ۴. EMPTY_INVENTORY (انبار واقعاً خالی -> «0 ت» معتبر است)
        stateHolder.value = InventoryValuationResult(
            status = InventoryValuationStatus.EMPTY_INVENTORY,
            totalValueToman = 0L,
            pricedItemCount = 0,
            unpricedItemCount = 0,
            totalItemCount = 0,
            pricedUnitCount = 0,
            unpricedUnitCount = 0,
            totalUnitCount = 0,
            usesStalePrice = false,
            oldestEffectiveTimestampMs = null,
            newestEffectiveTimestampMs = null
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("inventory_valuation_value_text")
            .assertTextContains("${PersianFormatters.formatCurrency(0L)} ت", substring = true)
        composeTestRule.onNodeWithTag("inventory_valuation_unavailable_notice").assertDoesNotExist()
    }

    // =========================================================================
    // سناریو ۲۹: تست یکپارچه InventoryBottomSheet — بی‌تأثیری قیمت دستی ماشین‌حساب
    // =========================================================================
    @Test
    fun t29_inventoryBottomSheetIgnoresManualCalculatorPriceChanges() {
        // ذخیره قیمت واقعی ۱۸ عیار و یک قلم ۱۰ گرمی در Room
        val savedTs = baseNowMs - 3 * 3600 * 1000L
        runBlocking {
            db.marketPriceDao().insertOrUpdatePrice(
                MarketPriceEntity(
                    symbolKey = "gold18",
                    title = "طلای ۱۸ عیار",
                    price = 7_000_000.0,
                    priceFormatted = "۷,۰۰۰,۰۰۰",
                    changePercent = 0.0,
                    sparklinePoints = "",
                    currency = "تومان",
                    lastUpdatedTimestamp = savedTs,
                    sourceTimestamp = savedTs,
                    fetchTimestamp = savedTs
                )
            )
            db.inventoryDao().insertItem(
                goldItem(id = 0L, barcode = "GLD-UI-1", title = "انگشتر تست", weight = 10.0, netWeight = 10.0, carat = 750)
            )
        }

        setOfflineNetwork()
        val vm = createTrackedViewModel()
        waitUntil {
            vm.startupState.value is StartupState.Ready &&
                vm.uiState.value.isMarketPricesLoadedFromDb
        }

        // تغییر شدید ورودی دستی ماشین‌حساب (مثلاً ۹۹٬۰۰۰٬۰۰۰ تومان و نوع سکه)
        vm.onGoldPriceChanged("99000000")
        vm.onGoldTypeSelected(GoldType.COIN)

        val barcodeManager = ExternalBarcodeManager(app)
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                CompositionLocalProvider(LocalExternalBarcodeManager provides barcodeManager) {
                    InventoryBottomSheet(
                        viewModel = vm,
                        onDismiss = {}
                    )
                }
            }
        }

        // باید ارزش دقیق ۷۰٬۰۰۰٬۰۰۰ ت (از gold18 ذخیره‌شده) نشان داده شود، نه ۹۹۰٬۰۰۰٬۰۰۰ ت یا ۲۳۱٬۰۰۰٬۰۰۰ ت
        val expected70mText = PersianFormatters.formatCurrency(70_000_000L)
        composeTestRule.waitUntil(timeoutMillis = 8_000L) {
            runCatching {
                composeTestRule.onNodeWithTag("inventory_valuation_value_text")
                    .assertTextContains(expected70mText, substring = true)
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("inventory_valuation_stale_notice")
            .assertIsDisplayed()
            .assertTextContains(InventoryValuationUtil.MESSAGE_STALE_PREFIX, substring = true)

        // تغییر مجدد ورودی دستی ماشین‌حساب نباید هیچ تغییری در ارزش انبار ایجاد کند
        vm.onGoldTypeSelected(GoldType.GOLD_18K)
        vm.onGoldPriceChanged("12345678")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("inventory_valuation_value_text")
            .assertTextContains(expected70mText, substring = true)
    }

    // =========================================================================
    // سناریو ۳۰: گذار زنده از UNAVAILABLE -> PARTIAL -> COMPLETE با دریافت قیمت‌های واقعی
    // =========================================================================
    @Test
    fun t30_endToEndLiveUpdateFromUnavailableToComplete() {
        val items = listOf(
            goldItem(id = 1L, weight = 10.0, netWeight = 10.0, carat = 750),
            bankCoinItem(id = 2L, title = "سکه امامی", quantity = 1)
        )

        // گام ۱: نصب اولیه (فقط SAMPLE) -> UNAVAILABLE
        val step1Market = listOf(
            marketItem(key = "gold18", price = 11_500_000.0, status = PriceStatus.SAMPLE),
            marketItem(key = "coin", price = 112_000_000.0, status = PriceStatus.SAMPLE)
        )
        val res1 = InventoryValuationUtil.calculateValuation(items, step1Market, nowMs = baseNowMs)
        assertEquals(InventoryValuationStatus.UNAVAILABLE, res1.status)
        assertNull(res1.totalValueToman)

        // گام ۲: دریافت قیمت واقعی ۱۸ عیار (سکه هنوز SAMPLE) -> PARTIAL
        val step2Market = listOf(
            marketItem(key = "gold18", price = 7_500_000.0, status = PriceStatus.VALID, sourceTimestamp = freshSourceTs),
            marketItem(key = "coin", price = 112_000_000.0, status = PriceStatus.SAMPLE)
        )
        val res2 = InventoryValuationUtil.calculateValuation(items, step2Market, nowMs = baseNowMs)
        assertEquals(InventoryValuationStatus.PARTIAL, res2.status)
        assertEquals(75_000_000L, res2.totalValueToman)
        assertEquals(1, res2.pricedItemCount)
        assertEquals(1, res2.unpricedItemCount)

        // گام ۳: دریافت قیمت واقعی سکه امامی -> COMPLETE
        val step3Market = listOf(
            marketItem(key = "gold18", price = 7_500_000.0, status = PriceStatus.VALID, sourceTimestamp = freshSourceTs),
            marketItem(key = "coin", price = 85_000_000.0, status = PriceStatus.VALID, sourceTimestamp = freshSourceTs)
        )
        val res3 = InventoryValuationUtil.calculateValuation(items, step3Market, nowMs = baseNowMs)
        assertEquals(InventoryValuationStatus.COMPLETE, res3.status)
        assertEquals(160_000_000L, res3.totalValueToman)
        assertFalse(res3.usesStalePrice)
    }

    // =========================================================================
    // §15: بنچمارک واقعی عملکرد برای 100 / 1,000 / 5,000 / 10,000 قلم ترکیبی
    //      + مقایسه مستقیم با پیاده‌سازی قبلی روی داده‌های معتبر یکسان
    // =========================================================================
    @Test
    fun t31_performanceBenchmark_100_1000_5000_10000_mixedItems() {
        val scales = listOf(100, 1_000, 5_000, 10_000)
        val warmups = 3
        val runs = 10

        val validMarketAllPriced = listOf(
            marketItem(key = "gold18", price = 7_500_000.0, status = PriceStatus.VALID, sourceTimestamp = freshSourceTs),
            marketItem(key = "gold24", price = 10_000_000.0, status = PriceStatus.VALID, sourceTimestamp = freshSourceTs),
            marketItem(key = "coin", price = 85_000_000.0, status = PriceStatus.VALID, sourceTimestamp = freshSourceTs),
            marketItem(key = "bahar", price = 80_000_000.0, status = PriceStatus.VALID, sourceTimestamp = freshSourceTs),
            marketItem(key = "nim", price = 48_000_000.0, status = PriceStatus.VALID, sourceTimestamp = freshSourceTs),
            marketItem(key = "rob", price = 27_000_000.0, status = PriceStatus.VALID, sourceTimestamp = freshSourceTs),
            marketItem(key = "geram", price = 15_000_000.0, status = PriceStatus.VALID, sourceTimestamp = freshSourceTs, title = "سکه گرمی")
        )
        // مجموعه بازار بدون «geram» جهت تست حالت واقعی ترکیبی (شامل اقلام بدون قیمت)
        val mixedPartialMarket = validMarketAllPriced.filterNot { it.symbolKey == "geram" }

        println("=== INV-02 PERFORMANCE BENCHMARK (JVM/Robolectric; compute only, data prep excluded) ===")

        for (n in scales) {
            // آماده‌سازی داده‌ها کاملاً خارج از تایمینگ
            val dataset = buildMixedInventoryDataset(n)
            assertEquals(n, dataset.size)

            // ۱. بنچمارک موتور جدید روی مجموعه کامل معتبر (همه اقلام دارای قیمت معتبر)
            repeat(warmups) {
                InventoryValuationUtil.calculateValuation(dataset, validMarketAllPriced, nowMs = baseNowMs)
            }
            val newCompleteSamplesMs = DoubleArray(runs)
            var lastNewTotal: Long? = null
            for (r in 0 until runs) {
                val t0 = System.nanoTime()
                val res = InventoryValuationUtil.calculateValuation(dataset, validMarketAllPriced, nowMs = baseNowMs)
                val t1 = System.nanoTime()
                newCompleteSamplesMs[r] = (t1 - t0) / 1_000_000.0
                lastNewTotal = res.totalValueToman
                assertEquals(InventoryValuationStatus.COMPLETE, res.status)
            }

            // ۲. بنچمارک موتور جدید روی مجموعه ترکیبی با اقلام بدون قیمت (PARTIAL)
            repeat(warmups) {
                InventoryValuationUtil.calculateValuation(dataset, mixedPartialMarket, nowMs = baseNowMs)
            }
            val newPartialSamplesMs = DoubleArray(runs)
            for (r in 0 until runs) {
                val t0 = System.nanoTime()
                val res = InventoryValuationUtil.calculateValuation(dataset, mixedPartialMarket, nowMs = baseNowMs)
                val t1 = System.nanoTime()
                newPartialSamplesMs[r] = (t1 - t0) / 1_000_000.0
                assertEquals(InventoryValuationStatus.PARTIAL, res.status)
            }

            // ۳. بنچمارک منطق قبلی (InventoryBottomSheet legacy logic) روی همان داده معتبر جهت مقایسه عادلانه
            repeat(warmups) {
                legacyCalculateEstimatedInventoryValue(dataset, validMarketAllPriced)
            }
            val legacySamplesMs = DoubleArray(runs)
            var lastLegacyTotal = 0L
            for (r in 0 until runs) {
                val t0 = System.nanoTime()
                lastLegacyTotal = legacyCalculateEstimatedInventoryValue(dataset, validMarketAllPriced)
                val t1 = System.nanoTime()
                legacySamplesMs[r] = (t1 - t0) / 1_000_000.0
            }

            // روی داده‌های کاملاً معتبر، مجموع جدید و قدیمی باید ۱۰۰٪ برابر باشد (اثبات عدم تغییر فرمول‌ها)
            assertEquals(
                "روی داده‌های کاملاً معتبر، خروجی مالی موتور جدید باید با فرمول قبلی دقیقاً برابر باشد (n=$n)",
                lastLegacyTotal,
                lastNewTotal
            )

            val newCompleteStats = summarizeMs(newCompleteSamplesMs)
            val newPartialStats = summarizeMs(newPartialSamplesMs)
            val legacyStats = summarizeMs(legacySamplesMs)

            println(
                (
                    "BENCH_ROW n=%d | " +
                        "new_complete(min=%.3f, med=%.3f, max=%.3f) ms | " +
                        "new_partial(min=%.3f, med=%.3f, max=%.3f) ms | " +
                        "legacy_valid(min=%.3f, med=%.3f, max=%.3f) ms | " +
                        "total=%d"
                    ).format(
                    java.util.Locale.US,
                    n,
                    newCompleteStats.first, newCompleteStats.second, newCompleteStats.third,
                    newPartialStats.first, newPartialStats.second, newPartialStats.third,
                    legacyStats.first, legacyStats.second, legacyStats.third,
                    lastNewTotal ?: -1L
                )
            )
        }
    }

    // =========================================================================
    // سناریو ۳۲: وجود نماد «geram» در MarketSymbols.ALL_SYMBOLS، بازیابی آفلاین از Room
    //             (هم کلید اصلی و هم alias) و ارزش‌گذاری کامل سکه گرمی
    // =========================================================================
    @Test
    fun t32_gramCoinInMarketSymbolsRestoresFromRoomAndValuesComplete() {
        val geramInfo = MarketSymbols.ALL_SYMBOLS.firstOrNull { it.key == "geram" }
        assertNotNull("نماد «geram» (سکه گرمی) باید در MarketSymbols.ALL_SYMBOLS ثبت شده باشد", geramInfo)
        assertEquals(0.0, geramInfo!!.defaultPrice, 0.0)
        assertTrue("نماد سکه گرمی تا پیش از دریافت قیمت واقعی باید isHiddenUntilLive = true باشد", geramInfo.isHiddenUntilLive)

        val gramCoinItems = listOf(
            bankCoinItem(id = 1L, barcode = "CG-100", title = "سکه گرمی", quantity = 2)
        )

        // ۱. نصب اولیه (دیتابیس خالی، آفلاین): قیمت سکه گرمی باید ۰ و SAMPLE باشد و ارزش‌گذاری UNAVAILABLE شود
        setOfflineNetwork()
        val freshVm = createTrackedViewModel()
        waitUntil {
            freshVm.startupState.value is StartupState.Ready &&
                freshVm.uiState.value.isMarketPricesLoadedFromDb
        }
        val initialGeram = freshVm.uiState.value.marketItems.firstOrNull { it.symbolKey == "geram" }
        assertNotNull(initialGeram)
        assertEquals(0.0, initialGeram!!.price, 0.0)
        assertEquals(PriceStatus.SAMPLE, initialGeram.status)

        val initialValuation = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = gramCoinItems,
            marketItems = freshVm.uiState.value.marketItems,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.UNAVAILABLE, initialValuation.status)
        assertNull(initialValuation.totalValueToman)

        // ۲. ذخیره قیمت واقعی «geram» در Room و اجرای مجدد آفلاین -> بازیابی STALE و ارزش‌گذاری COMPLETE
        val savedTs = baseNowMs - 4 * 3600 * 1000L
        runBlocking {
            db.marketPriceDao().insertOrUpdatePrice(
                MarketPriceEntity(
                    symbolKey = "geram",
                    title = "سکه گرمی",
                    price = 15_500_000.0,
                    priceFormatted = "۱۵,۵۰۰,۰۰۰",
                    changePercent = 0.0,
                    sparklinePoints = "",
                    currency = "تومان",
                    lastUpdatedTimestamp = savedTs,
                    sourceTimestamp = savedTs,
                    fetchTimestamp = savedTs
                )
            )
        }

        val restartedVm = createTrackedViewModel()
        waitUntil {
            restartedVm.startupState.value is StartupState.Ready &&
                restartedVm.uiState.value.isMarketPricesLoadedFromDb
        }
        val restoredGeram = restartedVm.uiState.value.marketItems.firstOrNull { it.symbolKey == "geram" }
        assertNotNull(restoredGeram)
        assertEquals(15_500_000.0, restoredGeram!!.price, 0.0)
        assertEquals(PriceStatus.STALE, restoredGeram.status)
        assertEquals(savedTs, restoredGeram.sourceTimestamp)

        val restoredValuation = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = gramCoinItems,
            marketItems = restartedVm.uiState.value.marketItems,
            nowMs = baseNowMs
        )
        assertEquals(InventoryValuationStatus.COMPLETE, restoredValuation.status)
        assertEquals(31_000_000L, restoredValuation.totalValueToman)
        assertTrue(restoredValuation.usesStalePrice)
        assertEquals(savedTs, restoredValuation.oldestEffectiveTimestampMs)

        // ۳. بازیابی از کلید جایگزین قدیمی «gerami» در صورت نبود کلید «geram» در دیتابیس
        runBlocking {
            clearDatabase()
            db.marketPriceDao().insertOrUpdatePrice(
                MarketPriceEntity(
                    symbolKey = "gerami",
                    title = "سکه گرمی",
                    price = 16_000_000.0,
                    priceFormatted = "۱۶,۰۰۰,۰۰۰",
                    changePercent = 0.0,
                    sparklinePoints = "",
                    currency = "تومان",
                    lastUpdatedTimestamp = savedTs,
                    sourceTimestamp = savedTs,
                    fetchTimestamp = savedTs
                )
            )
        }
        val aliasVm = createTrackedViewModel()
        waitUntil {
            aliasVm.startupState.value is StartupState.Ready &&
                aliasVm.uiState.value.isMarketPricesLoadedFromDb
        }
        val aliasRestored = aliasVm.uiState.value.marketItems.firstOrNull { it.symbolKey == "geram" }
        assertNotNull(aliasRestored)
        assertEquals(16_000_000.0, aliasRestored!!.price, 0.0)
        assertEquals(PriceStatus.STALE, aliasRestored.status)
    }

    // =========================================================================
    // سناریو ۳۳: چیدمان دو‌ردیفه بنر روی صفحه باریک ۳۶۰dp بدون فشردگی یا بریدگی مبلغ میلیاردی
    // =========================================================================
    @Test
    fun t33_summaryBannerTwoRowLayoutPreventsNarrowScreenClipping() {
        val stateHolder = androidx.compose.runtime.mutableStateOf(
            InventoryValuationResult(
                status = InventoryValuationStatus.PARTIAL,
                totalValueToman = 605_862_500_000L,
                pricedItemCount = 900,
                unpricedItemCount = 100,
                totalItemCount = 1_000,
                pricedUnitCount = 900,
                unpricedUnitCount = 100,
                totalUnitCount = 1_000,
                usesStalePrice = true,
                oldestEffectiveTimestampMs = staleSourceTs,
                newestEffectiveTimestampMs = staleSourceTs
            )
        )

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                Box(modifier = Modifier.width(360.dp)) {
                    InventoryStatsSummaryBanner(
                        availableCount = 1_000,
                        availableWeight = 2_450.75,
                        valuation = stateHolder.value,
                        timeZone = tehranTz
                    )
                }
            }
        }

        fun assertNoVisualOverflow(tag: String, requireSingleLine: Boolean) {
            val node = composeTestRule.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode()
            val results = mutableListOf<TextLayoutResult>()
            val action = node.config[SemanticsActions.GetTextLayoutResult].action
            assertNotNull("Semantics action GetTextLayoutResult برای $tag باید موجود باشد", action)
            assertTrue(action!!.invoke(results))
            assertTrue("حداقل یک TextLayoutResult برای $tag انتظار می‌رفت", results.isNotEmpty())
            val layout = results.first()
            val lastLine = layout.lineCount - 1
            assertTrue("حداقل یک خط برای $tag باید چیدمان شده باشد", layout.lineCount >= 1)
            assertFalse(
                "متن $tag نباید با سه نقطه (…) بریده شود (lineCount=${layout.lineCount}, size=${layout.size})",
                layout.isLineEllipsized(lastLine)
            )
            assertEquals(
                "تمام کاراکترهای متن $tag باید به‌صورت کامل و بدون حذف در چیدمان دیده شوند",
                layout.layoutInput.text.length,
                layout.getLineEnd(lastLine, visibleEnd = true)
            )
            if (requireSingleLine) {
                assertEquals("مبلغ $tag باید در یک خط کامل نمایش داده شود", 1, layout.lineCount)
            }
        }

        // ۱. حالت PARTIAL با برچسب طولانی و مبلغ ۶۰۵ میلیاردی
        val partialRowBounds = composeTestRule.onNodeWithTag("inventory_valuation_value_row")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val partialLabelBounds = composeTestRule.onNodeWithTag("inventory_valuation_label_text")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val partialValueBounds = composeTestRule.onNodeWithTag("inventory_valuation_value_text")
            .assertIsDisplayed()
            .assertTextContains(PersianFormatters.formatCurrency(605_862_500_000L), substring = true)
            .fetchSemanticsNode().boundsInRoot

        assertNoVisualOverflow("inventory_valuation_value_text", requireSingleLine = true)
        assertNoVisualOverflow("inventory_valuation_label_text", requireSingleLine = false)
        assertTrue(
            "مبلغ و برچسب باید کاملاً درون ردیف دوم قرار گیرند و همپوشانی نداشته باشند " +
                "(row=$partialRowBounds, label=$partialLabelBounds, value=$partialValueBounds)",
            partialValueBounds.width > 0f &&
                partialLabelBounds.width > 0f &&
                partialValueBounds.left >= partialRowBounds.left - 1f &&
                partialValueBounds.right <= partialRowBounds.right + 1f &&
                (partialLabelBounds.right <= partialValueBounds.left + 1f ||
                    partialValueBounds.right <= partialLabelBounds.left + 1f)
        )

        // ۲. حالت COMPLETE با مبلغ میلیاردی
        stateHolder.value = stateHolder.value.copy(
            status = InventoryValuationStatus.COMPLETE,
            pricedItemCount = 1_000,
            unpricedItemCount = 0,
            pricedUnitCount = 1_000,
            unpricedUnitCount = 0
        )
        composeTestRule.waitForIdle()

        val completeRowBounds = composeTestRule.onNodeWithTag("inventory_valuation_value_row")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val completeLabelBounds = composeTestRule.onNodeWithTag("inventory_valuation_label_text")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val completeValueBounds = composeTestRule.onNodeWithTag("inventory_valuation_value_text")
            .assertIsDisplayed()
            .assertTextContains(PersianFormatters.formatCurrency(605_862_500_000L), substring = true)
            .fetchSemanticsNode().boundsInRoot

        assertNoVisualOverflow("inventory_valuation_value_text", requireSingleLine = true)
        assertNoVisualOverflow("inventory_valuation_label_text", requireSingleLine = false)
        assertTrue(
            "مبلغ و برچسب در حالت COMPLETE باید بدون همپوشانی درون ردیف دوم قرار گیرند",
            completeValueBounds.width > 0f &&
                completeLabelBounds.width > 0f &&
                completeValueBounds.left >= completeRowBounds.left - 1f &&
                completeValueBounds.right <= completeRowBounds.right + 1f &&
                (completeLabelBounds.right <= completeValueBounds.left + 1f ||
                    completeValueBounds.right <= completeLabelBounds.left + 1f)
        )
    }

    // =========================================================================
    // سناریو ۳۴: جلوگیری از جایگزینی قیمت جدیدتر با قیمت قدیمی‌تر یا بدون timestamp سرور
    //             در منطق مشترک و مسیر یکپارچه ViewModel + Room
    // =========================================================================
    @Test
    fun t34_olderServerQuoteNeverOverwritesNewerSavedPriceInViewModelAndRoom() {
        val nowMs = System.currentTimeMillis()
        val newerTs = nowMs - 5 * 60 * 1000L
        val olderTs = nowMs - 45 * 60 * 1000L
        val futureTs = nowMs + 60 * 60 * 1000L

        // ۱. آزمون واحد قواعد validateIncomingMarketQuote
        val olderDecision = InventoryValuationUtil.validateIncomingMarketQuote(
            expectedSymbolKey = "gold18",
            responseSymbol = "gold18",
            isSuccess = true,
            incomingPrice = 6_500_000.0,
            incomingChangePercent = -1.5,
            incomingPoints = listOf(6_500_000f),
            incomingSourceTimestamp = olderTs,
            existingPrice = 7_900_000.0,
            existingSourceTimestamp = newerTs,
            existingFetchTimestamp = nowMs,
            nowMs = nowMs
        )
        assertFalse(olderDecision.accepted)
        assertEquals(
            InventoryValuationUtil.IncomingQuoteDecisionReason.REJECTED_OLDER_THAN_EXISTING,
            olderDecision.reason
        )

        val missingTsDecision = InventoryValuationUtil.validateIncomingMarketQuote(
            expectedSymbolKey = "coin",
            responseSymbol = "coin",
            isSuccess = true,
            incomingPrice = 70_000_000.0,
            incomingChangePercent = 0.0,
            incomingPoints = emptyList(),
            incomingSourceTimestamp = 0L,
            existingPrice = 88_000_000.0,
            existingSourceTimestamp = newerTs,
            existingFetchTimestamp = nowMs,
            nowMs = nowMs
        )
        assertFalse(missingTsDecision.accepted)
        assertEquals(
            InventoryValuationUtil.IncomingQuoteDecisionReason.REJECTED_MISSING_TIMESTAMP_VS_EXISTING,
            missingTsDecision.reason
        )

        val futureDecision = InventoryValuationUtil.validateIncomingMarketQuote(
            expectedSymbolKey = "gold18",
            responseSymbol = "gold18",
            isSuccess = true,
            incomingPrice = 9_900_000.0,
            incomingChangePercent = 0.0,
            incomingPoints = emptyList(),
            incomingSourceTimestamp = futureTs,
            nowMs = nowMs
        )
        assertFalse(futureDecision.accepted)
        assertEquals(
            InventoryValuationUtil.IncomingQuoteDecisionReason.REJECTED_FUTURE_TIMESTAMP,
            futureDecision.reason
        )

        val infinityDecision = InventoryValuationUtil.validateIncomingMarketQuote(
            expectedSymbolKey = "gold18",
            responseSymbol = "gold18",
            isSuccess = true,
            incomingPrice = Double.POSITIVE_INFINITY,
            incomingChangePercent = Double.NaN,
            incomingPoints = listOf(Float.NaN, -1f),
            incomingSourceTimestamp = newerTs,
            nowMs = nowMs
        )
        assertFalse(infinityDecision.accepted)
        assertEquals(
            InventoryValuationUtil.IncomingQuoteDecisionReason.REJECTED_INVALID_PRICE,
            infinityDecision.reason
        )

        val mismatchDecision = InventoryValuationUtil.validateIncomingMarketQuote(
            expectedSymbolKey = "gold18",
            responseSymbol = "dollar",
            isSuccess = true,
            incomingPrice = 90_000.0,
            incomingChangePercent = 0.0,
            incomingPoints = emptyList(),
            incomingSourceTimestamp = newerTs,
            nowMs = nowMs
        )
        assertFalse(mismatchDecision.accepted)
        assertEquals(
            InventoryValuationUtil.IncomingQuoteDecisionReason.REJECTED_SYMBOL_MISMATCH,
            mismatchDecision.reason
        )

        // ۲. آزمون یکپارچه ViewModel + Room با سرور Loopback محلی
        runBlocking {
            db.marketPriceDao().insertOrUpdatePrices(
                listOf(
                    MarketPriceEntity(
                        symbolKey = "gold18",
                        title = "طلای ۱۸ عیار",
                        price = 7_900_000.0,
                        priceFormatted = "7,900,000",
                        changePercent = 0.5,
                        sparklinePoints = "7850000,7900000",
                        currency = "تومان / گرم",
                        lastUpdatedTimestamp = newerTs,
                        sourceTimestamp = newerTs,
                        fetchTimestamp = newerTs
                    ),
                    MarketPriceEntity(
                        symbolKey = "coin",
                        title = "سکه امامی",
                        price = 88_000_000.0,
                        priceFormatted = "88,000,000",
                        changePercent = 0.4,
                        sparklinePoints = "87500000,88000000",
                        currency = "تومان",
                        lastUpdatedTimestamp = newerTs,
                        sourceTimestamp = newerTs,
                        fetchTimestamp = newerTs
                    )
                )
            )
        }

        val serveNewerGold18 = java.util.concurrent.atomic.AtomicBoolean(false)
        val newestTsSec = (nowMs - 60_000L) / 1000L
        val olderTsSec = olderTs / 1000L

        val server = startLocalChartServer { sym, _ ->
            when (sym) {
                "gold18" -> {
                    if (!serveNewerGold18.get()) {
                        200 to """{"success":true,"data":{"latest":{"price":6500000,"change":-2.0,"t":$olderTsSec},"points":[{"p":6500000,"t":$olderTsSec}]}}"""
                    } else {
                        200 to """{"success":true,"data":{"latest":{"price":8100000,"change":1.1,"t":$newestTsSec},"points":[{"p":8100000,"t":$newestTsSec}]}}"""
                    }
                }
                "coin" -> {
                    // پاسخ بدون timestamp (t=0) نباید قیمت timestampدار جدیدتر را بازنویسی کند
                    200 to """{"success":true,"data":{"latest":{"price":71000000,"change":0.0},"points":[{"p":71000000}]}}"""
                }
                else -> 404 to """{"success":false,"error":"not found"}"""
            }
        }

        try {
            com.example.data.api.GoldChartApiClient.baseUrlOverride = "http://127.0.0.1:${server.address.port}/ap.php"
            com.example.data.api.NetworkClientProvider.resetForTests()
            setOnlineNetwork()

            val vm = createTrackedViewModel()
            waitUntil {
                vm.startupState.value is StartupState.Ready &&
                    vm.uiState.value.isMarketPricesLoadedFromDb
            }
            runBlocking {
                vm.fetchLivePricesFromServer()
            }

            // قیمت جدیدتر در Room و UI باید کاملاً حفظ شده باشد
            val goldDbAfterOld = runBlocking { db.marketPriceDao().getPriceBySymbol("gold18") }
            val coinDbAfterNoTs = runBlocking { db.marketPriceDao().getPriceBySymbol("coin") }
            assertEquals(7_900_000.0, goldDbAfterOld!!.price, 0.0)
            assertEquals(newerTs, goldDbAfterOld.sourceTimestamp)
            assertEquals(88_000_000.0, coinDbAfterNoTs!!.price, 0.0)
            assertEquals(newerTs, coinDbAfterNoTs.sourceTimestamp)

            val goldUiAfterOld = vm.uiState.value.marketItems.first { it.symbolKey == "gold18" }
            assertEquals(7_900_000.0, goldUiAfterOld.price, 0.0)
            assertEquals(newerTs, goldUiAfterOld.sourceTimestamp)

            // اکنون سرور قیمت جدیدتر ارسال می‌کند -> باید به‌درستی جایگزین و ذخیره شود
            serveNewerGold18.set(true)
            runBlocking {
                vm.fetchLivePricesFromServer()
            }
            val goldDbAfterNew = runBlocking { db.marketPriceDao().getPriceBySymbol("gold18") }
            assertEquals(8_100_000.0, goldDbAfterNew!!.price, 0.0)
            assertEquals(newestTsSec * 1000L, goldDbAfterNew.sourceTimestamp)
            val goldUiAfterNew = vm.uiState.value.marketItems.first { it.symbolKey == "gold18" }
            assertEquals(8_100_000.0, goldUiAfterNew.price, 0.0)
            assertEquals(PriceStatus.VALID, goldUiAfterNew.status)
        } finally {
            server.stop(0)
        }
    }

    // =========================================================================
    // سناریو ۳۵: اعتبارسنجی کامل قیمت‌های دریافتی ویجت (رد قیمت نامعتبر، زمان آینده
    //             و قیمت قدیمی‌تر سرور، و حفظ timestamp صادقانه در Room)
    // =========================================================================
    @Test
    fun t35_widgetSyncRejectsInvalidFutureAndOlderQuotesPreservingNewerRoomCache() {
        val nowMs = System.currentTimeMillis()
        val existingTs = nowMs - 5 * 60 * 1000L
        val olderTsSec = (nowMs - 60 * 60 * 1000L) / 1000L
        val futureTsSec = (nowMs + 2 * 60 * 60 * 1000L) / 1000L
        val freshTsSec = (nowMs - 2 * 60 * 1000L) / 1000L

        runBlocking {
            db.marketPriceDao().insertOrUpdatePrices(
                listOf(
                    MarketPriceEntity(
                        symbolKey = "gold18",
                        title = "طلای ۱۸ عیار",
                        price = 8_200_000.0,
                        priceFormatted = "8,200,000",
                        changePercent = 0.8,
                        sparklinePoints = "8150000,8200000",
                        currency = "تومان",
                        lastUpdatedTimestamp = existingTs,
                        sourceTimestamp = existingTs,
                        fetchTimestamp = existingTs
                    ),
                    MarketPriceEntity(
                        symbolKey = "coin",
                        title = "سکه امامی",
                        price = 90_000_000.0,
                        priceFormatted = "90,000,000",
                        changePercent = 0.5,
                        sparklinePoints = "89500000,90000000",
                        currency = "تومان",
                        lastUpdatedTimestamp = existingTs,
                        sourceTimestamp = existingTs,
                        fetchTimestamp = existingTs
                    )
                )
            )
        }

        val server = startLocalChartServer { sym, _ ->
            when (sym) {
                // قیمت قدیمی‌تر سرور -> باید رد شود
                "gold18" -> 200 to """{"success":true,"data":{"latest":{"price":7000000,"change":-1.0,"t":$olderTsSec},"points":[{"p":7000000,"t":$olderTsSec}]}}"""
                // زمان آینده غیرمنطقی -> باید رد شود
                "coin" -> 200 to """{"success":true,"data":{"latest":{"price":95000000,"change":2.0,"t":$futureTsSec},"points":[{"p":95000000,"t":$futureTsSec}]}}"""
                // قیمت صفر/نامعتبر -> باید رد شود
                "rob" -> 200 to """{"success":true,"data":{"latest":{"price":0,"change":0.0,"t":$freshTsSec},"points":[]}}"""
                // قیمت معتبر و تازه -> باید پذیرفته و ذخیره شود
                "mesghal" -> 200 to """{"success":true,"data":{"latest":{"price":35000000,"change":1.3,"t":$freshTsSec},"points":[{"p":34800000,"t":$freshTsSec},{"p":35000000,"t":$freshTsSec}]}}"""
                else -> 404 to """{"success":false,"error":"not found"}"""
            }
        }

        try {
            com.example.data.api.GoldChartApiClient.baseUrlOverride = "http://127.0.0.1:${server.address.port}/ap.php"
            com.example.data.api.NetworkClientProvider.resetForTests()
            setOnlineNetwork()

            val testSymbols = listOf(
                Triple("gold18", "طلای ۱۸ عیار", "تومان"),
                Triple("coin", "سکه امامی", "تومان"),
                Triple("rob", "ربع سکه", "تومان"),
                Triple("mesghal", "مثقال طلا", "تومان")
            )
            val synced = runBlocking {
                WidgetDataSyncHelper.syncSymbolsFromNetwork(
                    context = app,
                    symbols = testSymbols,
                    timeoutMs = 10_000L
                )
            }
            assertTrue("حداقل نماد معتبر mesghal باید همگام‌سازی شود", synced)

            val goldAfter = runBlocking { db.marketPriceDao().getPriceBySymbol("gold18") }
            val coinAfter = runBlocking { db.marketPriceDao().getPriceBySymbol("coin") }
            val robAfter = runBlocking { db.marketPriceDao().getPriceBySymbol("rob") }
            val mesghalAfter = runBlocking { db.marketPriceDao().getPriceBySymbol("mesghal") }

            assertEquals("قیمت جدیدتر gold18 نباید با پاسخ قدیمی‌تر ویجت بازنویسی شود", 8_200_000.0, goldAfter!!.price, 0.0)
            assertEquals(existingTs, goldAfter.sourceTimestamp)

            assertEquals("قیمت coin نباید با پاسخ دارای timestamp آینده بازنویسی شود", 90_000_000.0, coinAfter!!.price, 0.0)
            assertEquals(existingTs, coinAfter.sourceTimestamp)

            assertNull("پاسخ نامعتبر rob با قیمت ۰ هرگز نباید در Room ذخیره شود", robAfter)

            assertNotNull("پاسخ معتبر mesghal باید در Room ذخیره شود", mesghalAfter)
            assertEquals(35_000_000.0, mesghalAfter!!.price, 0.0)
            assertEquals(freshTsSec * 1000L, mesghalAfter.sourceTimestamp)
            assertEquals(freshTsSec * 1000L, mesghalAfter.lastUpdatedTimestamp)
        } finally {
            server.stop(0)
        }
    }

    // =========================================================================
    // سناریو ۳۶: تأیید کامل مسیر HTTP دریافت قیمت سکه گرمی (symbol=geram)،
    //             ذخیره در Room و ارزش‌گذاری کامل موجودی سکه گرمی
    // =========================================================================
    @Test
    fun t36_gramCoinEndToEndHttpFetchPersistsToRoomAndValuesComplete() {
        val nowMs = System.currentTimeMillis()
        val freshTsSec = (nowMs - 3 * 60 * 1000L) / 1000L
        val requestedSymbols = CopyOnWriteArrayList<String>()

        val server = startLocalChartServer { sym, _ ->
            requestedSymbols.add(sym)
            when (sym) {
                "geram" -> 200 to """
                    {
                      "success": true,
                      "data": {
                        "symbol": {"title": "سکه گرمی"},
                        "latest": {"price": 15800000, "change": 1.25, "t": $freshTsSec},
                        "points": [
                          {"p": 15600000, "t": ${freshTsSec - 3600}},
                          {"p": 15800000, "t": $freshTsSec}
                        ]
                      }
                    }
                """.trimIndent()
                else -> 404 to """{"success":false,"error":"not found"}"""
            }
        }

        try {
            com.example.data.api.GoldChartApiClient.baseUrlOverride = "http://127.0.0.1:${server.address.port}/ap.php"
            com.example.data.api.NetworkClientProvider.resetForTests()
            setOnlineNetwork()

            val vm = createTrackedViewModel()
            waitUntil {
                vm.startupState.value is StartupState.Ready &&
                    vm.uiState.value.isMarketPricesLoadedFromDb
            }
            val fetchOk = runBlocking { vm.fetchLivePricesFromServer() }
            assertTrue("دریافت قیمت زنده سکه گرمی از سرور باید موفق باشد", fetchOk)
            assertTrue("درخواست HTTP برای symbol=geram باید واقعاً ارسال شده باشد", "geram" in requestedSymbols)

            val savedGeram = runBlocking { db.marketPriceDao().getPriceBySymbol("geram") }
            assertNotNull("قیمت سکه گرمی باید در جدول market_prices ذخیره شود", savedGeram)
            assertEquals(15_800_000.0, savedGeram!!.price, 0.0)
            assertEquals(freshTsSec * 1000L, savedGeram.sourceTimestamp)
            assertEquals(freshTsSec * 1000L, savedGeram.lastUpdatedTimestamp)

            val uiGeram = vm.uiState.value.marketItems.firstOrNull { it.symbolKey == "geram" }
            assertNotNull(uiGeram)
            assertEquals(15_800_000.0, uiGeram!!.price, 0.0)
            assertEquals(PriceStatus.VALID, uiGeram.status)
            assertEquals(freshTsSec * 1000L, uiGeram.sourceTimestamp)

            val gramInventory = listOf(
                bankCoinItem(id = 10L, barcode = "CG-LIVE-1", title = "سکه گرمی", quantity = 3)
            )
            val valuation = InventoryValuationUtil.calculateValuation(
                physicallyPresentItems = gramInventory,
                marketItems = vm.uiState.value.marketItems,
                nowMs = nowMs
            )
            assertEquals(InventoryValuationStatus.COMPLETE, valuation.status)
            assertEquals(47_400_000L, valuation.totalValueToman)
            assertFalse(valuation.usesStalePrice)
            assertEquals(freshTsSec * 1000L, valuation.oldestEffectiveTimestampMs)
        } finally {
            server.stop(0)
        }
    }

    private fun summarizeMs(samples: DoubleArray): Triple<Double, Double, Double> {
        val sorted = samples.sortedArray()
        val min = sorted.first()
        val max = sorted.last()
        val median = if (sorted.size % 2 == 1) {
            sorted[sorted.size / 2]
        } else {
            (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
        }
        return Triple(min, median, max)
    }

    private fun buildMixedInventoryDataset(count: Int): List<GoldItemEntity> {
        val list = ArrayList<GoldItemEntity>(count)
        for (i in 0 until count) {
            val id = (i + 1).toLong()
            val item = when (i % 10) {
                0, 1, 2 -> goldItem(
                    id = id,
                    title = "انگشتر ۱۸ عیار #$id",
                    goldType = "انگشتر",
                    weight = 3.25 + (i % 7) * 0.5,
                    stoneWeight = 0.25,
                    netWeight = 3.0 + (i % 7) * 0.5,
                    carat = 750
                )
                3 -> goldItem(
                    id = id,
                    title = "شمش ۲۴ عیار #$id",
                    goldType = "GOLD_INGOT",
                    weight = 5.0,
                    netWeight = 5.0,
                    carat = 999
                )
                4 -> goldItem(
                    id = id,
                    title = "آبشده ۷۴۰ #$id",
                    goldType = "آبشده",
                    weight = 12.4,
                    netWeight = 12.4,
                    carat = 740
                )
                5 -> goldItem(
                    id = id,
                    title = "دستبند ۲۱ عیار #$id",
                    goldType = "دستبند",
                    weight = 8.5,
                    netWeight = 8.5,
                    carat = 875
                )
                6 -> goldItem(
                    id = id,
                    title = "سکه پارسیان ۱ گرمی #$id",
                    goldType = "سکه پارسیان",
                    weight = 1.0,
                    netWeight = 1.0,
                    carat = 750
                )
                7 -> bankCoinItem(
                    id = id,
                    barcode = "CM-$id",
                    title = "سکه امامی",
                    quantity = 1 + (i % 3)
                )
                8 -> bankCoinItem(
                    id = id,
                    barcode = "CH-$id",
                    title = "نیم سکه",
                    quantity = 2
                )
                else -> bankCoinItem(
                    id = id,
                    barcode = "CG-$id",
                    title = "سکه گرمی",
                    quantity = 1
                )
            }
            list.add(item)
        }
        return list
    }

    /**
     * بازتولید دقیق منطق قبلی InventoryBottomSheet.kt (پیش از INV-02) صرفاً برای مقایسه عادلانه عملکرد
     * و تطابق ریاضی روی داده‌های کاملاً معتبر.
     */
    private fun legacyCalculateEstimatedInventoryValue(
        physicallyPresentItems: List<GoldItemEntity>,
        marketItems: List<MarketItem>
    ): Long {
        val gold18kPerGram = marketItems.firstOrNull {
            it.id == "gold18" || it.id == "gold_18k" || it.symbolKey == "gold18" || it.symbolKey == "gold_18k"
        }?.price?.takeIf { it > 0.0 }?.let { MoneyMath.tomanFromDoubleOrZero(it) } ?: 23_100_000L

        val live24kFromMarket = marketItems.firstOrNull {
            it.id == "geram24" || it.id == "gold24" || it.id == "gold_24k" || it.symbolKey == "geram24" || it.symbolKey == "gold24"
        }?.price?.takeIf { it > 0.0 }?.let { MoneyMath.tomanFromDoubleOrZero(it) }
            ?: MoneyMath.toToman(
                MoneyMath.bd(gold18kPerGram)
                    .multiply(MoneyMath.CARAT_999_BD)
                    .divide(MoneyMath.CARAT_750_BD, MoneyMath.DIVISION_SCALE, MoneyMath.ROUNDING_MODE)
            )

        fun resolveLiveCoinUnitPrice(item: GoldItemEntity): Long {
            val coinType = CoinType.resolve(title = item.title, carat = item.carat) ?: CoinType.EMAMI
            val marketCoinPrice = CoinType.findMarketItem(coinType, marketItems)
                ?.price
                ?.takeIf { it > 0.0 }
                ?.let { MoneyMath.tomanFromDoubleOrZero(it) }
            return marketCoinPrice
                ?: item.purchasePricePerGram.takeIf { it > 0L }
                ?: coinType.defaultPrice
        }

        return physicallyPresentItems.sumOf { item ->
            if (InventoryStockChecker.isStandardBankCoin(item)) {
                val qty = InventoryStockChecker.resolveInventoryUnitCount(item)
                resolveLiveCoinUnitPrice(item) * qty.toLong()
            } else {
                val itemNetWeight = InventoryStockChecker.resolveEffectiveNetWeight(item)
                val defaultCarat = when {
                    item.goldType.equals("GOLD_24K", ignoreCase = true) ||
                        item.goldType.equals("GOLD_INGOT", ignoreCase = true) ||
                        item.goldType.contains("۲۴") ||
                        item.goldType.contains("شمش") ||
                        item.title.contains("۲۴") ||
                        item.title.contains("شمش") -> 999
                    else -> 750
                }
                val effectiveCarat = if (item.carat > 0) item.carat else defaultCarat
                val ratePerGramBd = if (effectiveCarat >= 990) {
                    MoneyMath.bd(live24kFromMarket)
                        .multiply(MoneyMath.bd(effectiveCarat))
                        .divide(MoneyMath.CARAT_999_BD, MoneyMath.DIVISION_SCALE, MoneyMath.ROUNDING_MODE)
                } else {
                    MoneyMath.bd(gold18kPerGram)
                        .multiply(MoneyMath.bd(effectiveCarat))
                        .divide(MoneyMath.CARAT_750_BD, MoneyMath.DIVISION_SCALE, MoneyMath.ROUNDING_MODE)
                }
                MoneyMath.toToman(
                    MoneyMath.bdStrict(itemNetWeight, "وزن خالص کالا").multiply(ratePerGramBd)
                )
            }
        }
    }
}
