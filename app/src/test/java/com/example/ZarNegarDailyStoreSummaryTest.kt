package com.example

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.ChequeEntity
import com.example.data.db.DailyStoreSummaryRepository
import com.example.data.db.GoldItemEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.SalesDetailedReportSummary
import com.example.data.util.MoneyMath
import com.example.ui.components.DailyStoreSummaryFormatter
import com.example.ui.components.DailyStoreSummaryStrip
import com.example.ui.components.computeDailySummaryStripFontSizeSp
import com.example.ui.components.computeGoldBalanceDialogSnapshot
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.DailyStoreSummaryLoadState
import com.example.ui.viewmodel.DailyStoreSummaryUiState
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.StartupState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar
import java.util.TimeZone
import android.content.Intent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.example.data.backup.DataBackupManager
import com.example.data.backup.StreamingBackupRestoreEngine
import com.example.data.model.CoinType
import com.example.ui.components.DAILY_SUMMARY_MIN_READABLE_FONT_SP
import com.example.ui.components.DailySummaryLayoutProbe
import com.example.ui.components.DailySummaryPlacement
import com.example.ui.components.DailySummarySpacingTier
import com.example.ui.components.DailySummaryStripLayoutMetrics
import com.example.ui.components.LocalDailySummaryLayoutProbe
import com.example.ui.components.calculateGoldBalance
import com.example.ui.components.computeDailySummaryAdaptivePlacement
import com.example.ui.components.computeDailySummaryStripLayout
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeout
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * تست‌های اختصاصی جامع برای نوار خلاصه روزانه فروشگاه (فقط Landscape):
 * - نمایش/عدم نمایش در Landscape و Portrait + صفر بودن کوئری در Portrait و ON_STOP
 * - تغییر جهت بدون نشت Collector یا Job
 * - تطابق ۱۰۰٪ فروش، خرید، سود و زیان (با مرجوعی کامل/جزئی، ابطال، ذوب و آبشده دستی) و چک‌های ۷ روز آینده
 * - مرز نیمه‌شب، دیتابیس خالی، مبالغ بزرگ بدون Ellipsis/برش، تم روشن و تاریک،
 *   عدم اجرای کوئری در تغییرات نامرتبط ماشین‌حساب/بازار، و احترام کامل به DowngradeBlocked / Error.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarDailyStoreSummaryTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        clearAppPrefs()
        com.example.ui.screens.WelcomePreferences.markWelcomeAsSeen(app)
        DailyStoreSummaryRepository.resetDiagnosticCounters()
    }

    @After
    fun tearDown() {
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        clearAppPrefs()
        DailyStoreSummaryRepository.resetDiagnosticCounters()
    }

    private fun clearAppPrefs() {
        listOf(
            "gold_appearance_settings_prefs",
            "zarringar_security_prefs",
            "seller_profile_prefs",
            "inventory_prefs",
            "store_detection_prefs",
            "gold_rating_prefs",
            "gold_welcome_prefs",
            "gold_news_bookmarks_prefs",
            "news_alert_prefs"
        ).forEach { name ->
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    private fun resetAppDatabaseSingleton() {
        try {
            Thread.sleep(100L)
            val companionField = AppDatabase::class.java.getDeclaredField("INSTANCE")
            companionField.isAccessible = true
            val existing = companionField.get(null) as? AppDatabase
            existing?.close()
            companionField.set(null, null)
        } catch (_: Exception) {
        }
    }

    private fun peekAppDatabaseInstance(): AppDatabase? {
        return try {
            val companionField = AppDatabase::class.java.getDeclaredField("INSTANCE")
            companionField.isAccessible = true
            companionField.get(null) as? AppDatabase
        } catch (_: Throwable) {
            null
        }
    }

    private fun clearViewModel(vm: GoldCalculatorViewModel) {
        try {
            val store = androidx.lifecycle.ViewModelStore()
            val mapField = androidx.lifecycle.ViewModelStore::class.java.getDeclaredField("map")
            mapField.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            val map = mapField.get(store) as MutableMap<String, androidx.lifecycle.ViewModel>
            map["daily_summary_test"] = vm
            store.clear()
        } catch (_: Throwable) {
        }
    }

    private fun waitForViewModelReady(vm: GoldCalculatorViewModel, timeoutMs: Long = 5000L) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val s = vm.startupState.value
            if (s is StartupState.Ready || s is StartupState.DowngradeBlocked || s is StartupState.Error) {
                return
            }
            Thread.sleep(15L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun pumpUntil(timeoutMs: Long = 3000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.waitForIdle()
            if (predicate()) return
            Thread.sleep(20L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeTestRule.waitForIdle()
    }

    private fun makeConfig(
        orientation: Int,
        screenWidthDp: Int,
        screenHeightDp: Int,
        smallestWidthDp: Int
    ): Configuration {
        return Configuration(app.resources.configuration).apply {
            this.orientation = orientation
            this.screenWidthDp = screenWidthDp
            this.screenHeightDp = screenHeightDp
            this.smallestScreenWidthDp = smallestWidthDp
        }
    }

    private fun makeSellItem(
        id: String,
        title: String,
        netWeight: Double,
        pricePerGram: Long,
        wageAmount: Long,
        profitAmount: Long,
        accessoriesPrice: Long = 0L,
        discountAmount: Long = 0L,
        finalPrice: Long
    ): InvoiceGoldItem {
        return InvoiceGoldItem(
            id = id,
            title = title,
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = netWeight,
            stoneDeduction = 0.0,
            netWeight = netWeight,
            pricePerGram = pricePerGram,
            wageAmount = wageAmount,
            profitAmount = profitAmount,
            taxAmount = 0L,
            accessoriesPrice = accessoriesPrice,
            discountAmount = discountAmount,
            finalPrice = finalPrice
        )
    }

    private fun makeSellInvoice(
        number: String,
        timestamp: Long,
        items: List<InvoiceGoldItem>,
        isVoided: Boolean = false,
        returnedItems: List<InvoiceGoldItem> = emptyList(),
        replacedBy: String = ""
    ): SalesInvoiceEntity {
        val netW = MoneyMath.sumWeights(items.map { it.netWeight })
        return SalesInvoiceEntity(
            invoiceNumber = number,
            dateShamsi = "1405/09/24",
            timestamp = timestamp,
            customerName = "مشتری نمونه",
            customerPhone = "09120000001",
            itemTitle = items.firstOrNull()?.title ?: "طلا",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = netW,
            stoneDeductionWeight = 0.0,
            netGoldWeight = netW,
            pricePerGram = items.firstOrNull()?.pricePerGram ?: 10_000_000L,
            wageAmount = items.sumOf { it.wageAmount },
            profitAmount = items.sumOf { it.profitAmount },
            accessoriesPrice = items.sumOf { it.accessoriesPrice },
            discountAmount = items.sumOf { it.discountAmount },
            finalPrice = items.sumOf { it.finalPrice },
            itemsJson = InvoiceGoldItem.listToJson(items),
            invoiceType = "SELL",
            isVoided = isVoided,
            returnedItemsJson = if (returnedItems.isEmpty()) "" else InvoiceGoldItem.listToJson(returnedItems),
            replacedByInvoiceNumber = replacedBy
        )
    }

    private fun makeBuyInvoice(
        number: String,
        timestamp: Long,
        netWeight: Double,
        finalPrice: Long,
        isVoided: Boolean = false
    ): SalesInvoiceEntity {
        return SalesInvoiceEntity(
            invoiceNumber = number,
            dateShamsi = "1405/09/24",
            timestamp = timestamp,
            customerName = "فروشنده نمونه",
            customerPhone = "09120000002",
            itemTitle = "طلای خریداری‌شده",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = netWeight,
            stoneDeductionWeight = 0.0,
            netGoldWeight = netWeight,
            pricePerGram = 10_000_000L,
            finalPrice = finalPrice,
            invoiceType = "BUY",
            isVoided = isVoided
        )
    }

    private fun buildLifecycleOwner(initialState: Lifecycle.State = Lifecycle.State.RESUMED): Pair<LifecycleOwner, LifecycleRegistry> {
        lateinit var registry: LifecycleRegistry
        val owner = object : LifecycleOwner {
            override val lifecycle: Lifecycle
                get() = registry
        }
        registry = LifecycleRegistry(owner)
        registry.currentState = initialState
        return owner to registry
    }

    @Test
    @Config(sdk = [36], qualifiers = "w1024dp-h640dp-xxhdpi")
    fun t01_landscapeShowsFourNonInteractiveLabelsAndPrivacyToggle() {
        val db = AppDatabase.getInstance(app)
        val now = System.currentTimeMillis()
        val window = DailyStoreSummaryRepository.computeTimeWindow(now)
        val todayTs = window.startOfTodayMs + 3_600_000L

        runBlocking {
            val sellItem = makeSellItem(
                id = "S1",
                title = "النگو ۱۸ عیار",
                netWeight = 12.5,
                pricePerGram = 10_000_000L,
                wageAmount = 10_000_000L,
                profitAmount = 9_450_000L,
                accessoriesPrice = 500_000L,
                discountAmount = 450_000L,
                finalPrice = 144_500_000L
            )
            db.salesInvoiceDao().insertInvoice(makeSellInvoice("INV-101", todayTs, listOf(sellItem)))
            db.salesInvoiceDao().insertInvoice(makeBuyInvoice("BUY-101", todayTs, 5.25, 51_800_000L))
            db.chequeDao().insertCheque(
                ChequeEntity(
                    type = ChequeEntity.TYPE_RECEIVABLE,
                    chequeNumber = "123456",
                    bankName = "ملت",
                    accountHolder = "احمدی",
                    amount = 20_000_000L,
                    issueDateShamsi = "1405/09/20",
                    dueDateShamsi = "1405/09/26",
                    dueTimestamp = window.startOfTodayMs + 2 * 86_400_000L + 36_000_000L,
                    status = ChequeEntity.STATUS_IN_PROGRESS
                )
            )
        }

        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            val landscapeConfig = makeConfig(Configuration.ORIENTATION_LANDSCAPE, 1200, 720, 720)
            composeTestRule.setContent {
                CompositionLocalProvider(LocalConfiguration provides landscapeConfig) {
                    MyApplicationTheme(darkTheme = false) {
                        HomeScreen(viewModel = vm)
                    }
                }
            }

            pumpUntil { DailyStoreSummaryRepository.refreshInvocationCounter.get() >= 1 }

            composeTestRule.onNodeWithTag("daily_store_summary_strip", useUnmergedTree = true)
                .assertIsDisplayed()
            composeTestRule.onNodeWithTag("daily_summary_sales_label", useUnmergedTree = true)
                .assertIsDisplayed()
                .assertTextContains("فروش امروز:", substring = true)
                .assertTextContains("۱۲٫۵ گرم / ۱۴۴٬۵۰۰٬۰۰۰ تومان", substring = true)
            composeTestRule.onNodeWithTag("daily_summary_purchase_label", useUnmergedTree = true)
                .assertIsDisplayed()
                .assertTextContains("خرید امروز:", substring = true)
                .assertTextContains("۵٫۲۵ گرم / ۵۱٬۸۰۰٬۰۰۰ تومان", substring = true)
            composeTestRule.onNodeWithTag("daily_summary_profit_label", useUnmergedTree = true)
                .assertIsDisplayed()
                .assertTextContains("سود و زیان امروز:", substring = true)
                .assertTextContains("۱۹٬۵۰۰٬۰۰۰ تومان", substring = true)
            composeTestRule.onNodeWithTag("daily_summary_cheques_label", useUnmergedTree = true)
                .assertIsDisplayed()
                .assertTextContains("سررسید چک‌ها:", substring = true)
                .assertTextContains("۱ فقره", substring = true)

            // لیبل‌ها غیرتعاملی هستند (هیچ‌کدام ClickAction ندارند)
            assertFalse(
                hasClickAction().matches(
                    composeTestRule.onNodeWithTag("daily_summary_sales_label", useUnmergedTree = true).fetchSemanticsNode()
                )
            )
            assertFalse(
                hasClickAction().matches(
                    composeTestRule.onNodeWithTag("daily_summary_purchase_label", useUnmergedTree = true).fetchSemanticsNode()
                )
            )
            assertFalse(
                hasClickAction().matches(
                    composeTestRule.onNodeWithTag("daily_summary_profit_label", useUnmergedTree = true).fetchSemanticsNode()
                )
            )
            assertFalse(
                hasClickAction().matches(
                    composeTestRule.onNodeWithTag("daily_summary_cheques_label", useUnmergedTree = true).fetchSemanticsNode()
                )
            )

            // دکمه مخفی/نمایش اعداد کار می‌کند
            composeTestRule.onNodeWithTag("daily_summary_privacy_toggle").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("daily_summary_sales_label", useUnmergedTree = true)
                .assertTextContains(DailyStoreSummaryFormatter.MASKED_PLACEHOLDER, substring = true)
            composeTestRule.onNodeWithTag("daily_summary_profit_label", useUnmergedTree = true)
                .assertTextContains(DailyStoreSummaryFormatter.MASKED_PLACEHOLDER, substring = true)

            composeTestRule.onNodeWithTag("daily_summary_privacy_toggle").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("daily_summary_sales_label", useUnmergedTree = true)
                .assertTextContains("۱۴۴٬۵۰۰٬۰۰۰ تومان", substring = true)
        } finally {
            clearViewModel(vm)
        }
    }

    @Test
    fun t02_portraitHidesStripAndExecutesZeroDailySummaryQueries() {
        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            DailyStoreSummaryRepository.resetDiagnosticCounters()

            val portraitConfig = makeConfig(Configuration.ORIENTATION_PORTRAIT, 411, 915, 411)
            composeTestRule.setContent {
                CompositionLocalProvider(LocalConfiguration provides portraitConfig) {
                    MyApplicationTheme(darkTheme = false) {
                        HomeScreen(viewModel = vm)
                    }
                }
            }
            composeTestRule.waitForIdle()
            Thread.sleep(150L)
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("daily_store_summary_strip", useUnmergedTree = true).assertDoesNotExist()
            assertEquals(0, DailyStoreSummaryRepository.refreshInvocationCounter.get())
            assertEquals(0, DailyStoreSummaryRepository.sqlQueryExecutionCounter.get())
            assertEquals(0, DailyStoreSummaryRepository.activeCollectorCounter.get())
        } finally {
            clearViewModel(vm)
        }
    }

    @Test
    fun t03_orientationToggleAndOnStopDoNotLeakCollectorsOrJobs() {
        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            val (owner, registry) = buildLifecycleOwner(Lifecycle.State.RESUMED)
            val portraitConfig = makeConfig(Configuration.ORIENTATION_PORTRAIT, 411, 915, 411)
            val landscapeConfig = makeConfig(Configuration.ORIENTATION_LANDSCAPE, 1200, 720, 720)
            var currentConfig by mutableStateOf(portraitConfig)

            composeTestRule.setContent {
                CompositionLocalProvider(
                    LocalConfiguration provides currentConfig,
                    LocalLifecycleOwner provides owner
                ) {
                    MyApplicationTheme(darkTheme = false) {
                        HomeScreen(viewModel = vm)
                    }
                }
            }

            composeTestRule.waitForIdle()
            assertEquals(0, DailyStoreSummaryRepository.activeCollectorCounter.get())

            // ۵ چرخه تغییر جهت Portrait <-> Landscape بدون ایجاد Collector تکراری
            repeat(5) {
                currentConfig = landscapeConfig
                pumpUntil { DailyStoreSummaryRepository.activeCollectorCounter.get() == 1 }
                assertEquals(1, DailyStoreSummaryRepository.activeCollectorCounter.get())

                currentConfig = portraitConfig
                pumpUntil { DailyStoreSummaryRepository.activeCollectorCounter.get() == 0 }
                assertEquals(0, DailyStoreSummaryRepository.activeCollectorCounter.get())
            }

            // ورود مجدد به Landscape و بررسی توقف کامل در ON_STOP
            currentConfig = landscapeConfig
            pumpUntil { DailyStoreSummaryRepository.activeCollectorCounter.get() == 1 }
            val queriesBeforeStop = DailyStoreSummaryRepository.sqlQueryExecutionCounter.get()

            composeTestRule.runOnIdle {
                registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            }
            pumpUntil { DailyStoreSummaryRepository.activeCollectorCounter.get() == 0 }
            assertEquals(0, DailyStoreSummaryRepository.activeCollectorCounter.get())

            // درج فاکتور در زمان ON_STOP نباید باعث اجرای کوئری خلاصه شود
            val now = System.currentTimeMillis()
            runBlocking {
                val db = AppDatabase.getInstance(app)
                db.salesInvoiceDao().insertInvoice(makeBuyInvoice("BUY-STOP", now, 1.0, 10_000_000L))
            }
            Thread.sleep(150L)
            composeTestRule.waitForIdle()
            assertEquals(queriesBeforeStop, DailyStoreSummaryRepository.sqlQueryExecutionCounter.get())
        } finally {
            clearViewModel(vm)
        }
    }

    @Test
    fun t04_todaySalesPurchasesProfitAndVoidReturnsMatchBalanceSheetAndSalesReport() = runBlocking {
        val db = AppDatabase.getInstance(app)
        val tz = TimeZone.getTimeZone("Asia/Tehran")
        val now = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 15, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val window = DailyStoreSummaryRepository.computeTimeWindow(now, tz)
        val todayTs = window.startOfTodayMs + 4 * 3_600_000L
        val yesterdayTs = window.startOfTodayMs - 3_600_000L

        // ۱. فاکتور فروش فعال عادی امروز (شامل سود، اجرت، متعلقات و تخفیف)
        val inv1Item1 = makeSellItem("I1", "انگشتر", 4.5, 10_000_000L, 4_500_000L, 3_465_000L, 300_000L, 265_000L, 53_000_000L)
        val inv1Item2 = makeSellItem("I2", "گوشواره", 3.25, 10_000_000L, 3_250_000L, 2_502_500L, 0L, 0L, 38_252_500L)
        val invActive = makeSellInvoice("INV-ACT-1", todayTs, listOf(inv1Item1, inv1Item2))

        // ۲. فاکتور فروش کاملاً ابطال‌شده امروز (باید ۱۰۰٪ حذف شود)
        val invVoidedItem = makeSellItem("V1", "زنجیر باطل", 10.0, 10_000_000L, 10_000_000L, 7_700_000L, 0L, 0L, 117_700_000L)
        val invFullyVoided = makeSellInvoice("INV-VOID-1", todayTs + 1000L, listOf(invVoidedItem), isVoided = true)

        // ۳. مرجوعی جزئی مدرن (فاکتور اصلی ابطال با replacedBy + فاکتور جایگزین فعال)
        val origPartialA = makeSellItem("M1", "دستبند A", 6.0, 10_000_000L, 6_000_000L, 4_620_000L, 0L, 0L, 70_620_000L)
        val origPartialB = makeSellItem("M2", "مدال B", 2.0, 10_000_000L, 2_000_000L, 1_540_000L, 0L, 0L, 23_540_000L)
        val invOrigReplaced = makeSellInvoice(
            number = "INV-PART-ORIG",
            timestamp = todayTs + 2000L,
            items = listOf(origPartialA, origPartialB),
            isVoided = true,
            returnedItems = listOf(origPartialA),
            replacedBy = "INV-PART-REPL"
        )
        val invReplacement = makeSellInvoice("INV-PART-REPL", todayTs + 3000L, listOf(origPartialB))

        // ۴. مرجوعی جزئی قدیمی روی همان فاکتور (بدون replacedBy، یک قلم از دو قلم مرجوع شده)
        val legA = makeSellItem("L1", "پابند L1", 5.0, 10_000_000L, 5_000_000L, 3_850_000L, 0L, 0L, 58_850_000L)
        val legB = makeSellItem("L2", "سرویس L2", 8.0, 10_000_000L, 8_000_000L, 6_160_000L, 500_000L, 160_000L, 94_500_000L)
        val invLegacyPartial = makeSellInvoice(
            number = "INV-LEG-PART",
            timestamp = todayTs + 4000L,
            items = listOf(legA, legB),
            isVoided = false,
            returnedItems = listOf(legA),
            replacedBy = ""
        )

        // ۵. مرجوعی کامل قدیمی (تمام اقلام در returnedItemsJson)
        val legFull = makeSellItem("LF1", "گردنبند LF1", 7.0, 10_000_000L, 7_000_000L, 5_390_000L, 0L, 0L, 82_390_000L)
        val invLegacyFullReturn = makeSellInvoice(
            number = "INV-LEG-FULL",
            timestamp = todayTs + 5000L,
            items = listOf(legFull),
            isVoided = true,
            returnedItems = listOf(legFull),
            replacedBy = ""
        )

        // ۶. فاکتور فروش دیروز (نباید در آمار امروز بیاید)
        val invYesterday = makeSellInvoice(
            "INV-YEST",
            yesterdayTs,
            listOf(makeSellItem("Y1", "دیروز", 20.0, 10_000_000L, 10_000_000L, 10_000_000L, 0L, 0L, 220_000_000L))
        )

        // ۷. فاکتورهای خرید امروز و دیروز و باطل‌شده
        val buyToday1 = makeBuyInvoice("BUY-1", todayTs + 6000L, 6.4, 63_000_000L)
        val buyToday2 = makeBuyInvoice("BUY-2", todayTs + 7000L, 3.6, 35_500_000L)
        val buyTodayVoided = makeBuyInvoice("BUY-VOID", todayTs + 8000L, 9.0, 88_000_000L, isVoided = true)
        val buyYesterday = makeBuyInvoice("BUY-YEST", yesterdayTs, 15.0, 145_000_000L)

        // ۸. بوته ذوب تکمیل‌شده امروز (با زیان خالص ذوب) + یک بوته در حال ذوب (نباید در سود لحاظ شود) + بوته دیروز
        val meltCompletedToday = MeltBatchEntity(
            abshodehFamilyId = 500L,
            abshodehBarcode = "MELT-TODAY",
            status = MeltBatchEntity.STATUS_COMPLETED,
            inputWeight750Eq = 10.0,
            outputWeight750Eq = 9.8,
            weightDiff750Eq = -0.2,
            weightedAvgPurchasePricePerGram = 10_000_000L, // diff = -2,000,000
            totalValueDropToman = 1_500_000L, // net melt PnL = -3,500,000
            netMeltProfitOrLoss = -3_500_000L,
            sentAt = todayTs - 1000L,
            completedAt = todayTs + 9000L
        )
        val meltInProgressToday = MeltBatchEntity(
            abshodehFamilyId = 501L,
            abshodehBarcode = "MELT-PROG",
            status = MeltBatchEntity.STATUS_IN_MELTING,
            weightDiff750Eq = -1.0,
            weightedAvgPurchasePricePerGram = 10_000_000L,
            totalValueDropToman = 5_000_000L,
            sentAt = todayTs + 9500L,
            completedAt = 0L
        )
        val meltYesterday = MeltBatchEntity(
            abshodehFamilyId = 502L,
            abshodehBarcode = "MELT-YEST",
            status = MeltBatchEntity.STATUS_COMPLETED,
            weightDiff750Eq = -0.5,
            weightedAvgPurchasePricePerGram = 10_000_000L,
            totalValueDropToman = 2_000_000L,
            sentAt = yesterdayTs,
            completedAt = yesterdayTs
        )

        // ۹. آبشده دستی امروز (هزینه ذوب + هزینه سوخت‌شده) + آبشده حاصل از بوته ذوب ۵۰۰ (نباید دوباره‌شماری شود)
        val manualAbshodehToday = GoldItemEntity(
            id = 600L,
            barcode = "AB-MANUAL-1",
            title = "آبشده ورود دستی",
            goldType = "GOLD_MELTED",
            weight = 15.0,
            netWeight = 15.0,
            meltingFee = 400_000L,
            burnedExpense = 600_000L,
            createdAt = todayTs + 10_000L
        )
        val fromMeltBatchAbshodeh = GoldItemEntity(
            id = 500L,
            barcode = "MELT-TODAY",
            title = "طلای آبشده (ذوب مرجوعی)",
            goldType = "GOLD_MELTED",
            weight = 9.8,
            netWeight = 9.8,
            meltingFee = 1_500_000L,
            burnedExpense = 0L,
            createdAt = todayTs + 11_000L
        )

        val allInvoices = listOf(
            invActive, invFullyVoided, invOrigReplaced, invReplacement,
            invLegacyPartial, invLegacyFullReturn, invYesterday,
            buyToday1, buyToday2, buyTodayVoided, buyYesterday
        )
        val allMelts = listOf(meltCompletedToday, meltInProgressToday, meltYesterday)
        val allInventory = listOf(manualAbshodehToday, fromMeltBatchAbshodeh)

        db.salesInvoiceDao().insertInvoices(allInvoices)
        db.meltBatchDao().insertMeltBatches(allMelts)
        db.inventoryDao().insertItems(allInventory)

        // محاسبه مرجع از گزارش فروش موجود و ترازنامه رسمی (selectedTimeframe = 1 -> امروز)
        val todayInvoicesOnly = allInvoices.filter { it.timestamp in window.startOfTodayMs until window.startOfTomorrowMs }
        val expectedSalesReport = SalesDetailedReportSummary.calculate(
            invoices = todayInvoicesOnly,
            includeWageInProfit = true
        )
        val expectedBalanceSnapshot = computeGoldBalanceDialogSnapshot(
            allInvoices = allInvoices,
            allMeltBatches = allMelts,
            allInventory = allInventory,
            allCustomerCredits = emptyList(),
            selectedTimeframe = 1,
            startOfTodayMs = window.startOfTodayMs,
            startOf7DaysMs = window.startOfTodayMs - 6 * 86_400_000L,
            startOf30DaysMs = window.startOfTodayMs - 29 * 86_400_000L,
            startOf90DaysMs = window.startOfTodayMs - 89 * 86_400_000L,
            includeWageInProfit = true,
            includeMeltPnLInProfit = true,
            fallback18kMarketPrice = 0L
        )

        // محاسبه از نوار خلاصه روزانه
        val actual = DailyStoreSummaryRepository.loadDailySummarySnapshot(db = db, nowMs = now, timeZone = tz)

        // تطابق ۱۰۰٪ فروش امروز با گزارش فروش و ترازنامه
        assertEquals(expectedSalesReport.totalSales, actual.salesAmountToman)
        assertEquals(expectedBalanceSnapshot.calc.totalRevenue, actual.salesAmountToman)
        assertEquals(expectedSalesReport.totalNetWeightAll, actual.salesWeightGrams, 0.0001)
        assertEquals(expectedBalanceSnapshot.calc.netGoldWeightTotal, actual.salesWeightGrams, 0.0001)

        // تطابق ۱۰۰٪ خرید امروز (فقط خریدهای غیرباطل امروز: 6.4 + 3.6 = 10.0 گرم، 63M + 35.5M = 98.5M)
        assertEquals(10.0, actual.purchaseWeightGrams, 0.0001)
        assertEquals(98_500_000L, actual.purchaseAmountToman)

        // تطابق ۱۰۰٪ سود و زیان امروز با ترازنامه رسمی (و عدم برابری با تفاضل ساده فروش - خرید)
        assertEquals(expectedBalanceSnapshot.calc.netOperatingProfit, actual.netProfitOrLossToman)
        assertTrue(actual.netProfitOrLossToman != (actual.salesAmountToman - actual.purchaseAmountToman))
    }

    @Test
    fun t05_upcomingChequesCountsOnlyInProgressDueTodayThroughNext7Days() = runBlocking {
        val db = AppDatabase.getInstance(app)
        val tz = TimeZone.getTimeZone("Asia/Tehran")
        val now = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 15, 11, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val window = DailyStoreSummaryRepository.computeTimeWindow(now, tz)

        fun dayNoon(dayOffset: Int): Long = Calendar.getInstance(tz).apply {
            timeInMillis = window.startOfTodayMs
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, 10)
        }.timeInMillis

        val cheques = listOf(
            // باید شمارش شوند (در جریان، روز ۰، روز ۳، روز ۷)
            ChequeEntity(type = ChequeEntity.TYPE_RECEIVABLE, chequeNumber = "C0", bankName = "ملی", accountHolder = "الف", amount = 10_000_000L, issueDateShamsi = "1405/09/01", dueDateShamsi = "1405/09/24", dueTimestamp = dayNoon(0), status = ChequeEntity.STATUS_IN_PROGRESS),
            ChequeEntity(type = ChequeEntity.TYPE_PAYABLE, chequeNumber = "C3", bankName = "ملت", accountHolder = "ب", amount = 20_000_000L, issueDateShamsi = "1405/09/01", dueDateShamsi = "1405/09/27", dueTimestamp = dayNoon(3), status = ChequeEntity.STATUS_IN_PROGRESS),
            ChequeEntity(type = ChequeEntity.TYPE_RECEIVABLE, chequeNumber = "C7", bankName = "صادرات", accountHolder = "ج", amount = 30_000_000L, issueDateShamsi = "1405/09/01", dueDateShamsi = "1405/10/01", dueTimestamp = dayNoon(7), status = ChequeEntity.STATUS_IN_PROGRESS),
            // نباید شمارش شوند (دیروز، روز ۸، پاس شده، برگشتی، خرج شده)
            ChequeEntity(type = ChequeEntity.TYPE_RECEIVABLE, chequeNumber = "C-1", bankName = "ملی", accountHolder = "د", amount = 10_000_000L, issueDateShamsi = "1405/09/01", dueDateShamsi = "1405/09/23", dueTimestamp = dayNoon(-1), status = ChequeEntity.STATUS_IN_PROGRESS),
            ChequeEntity(type = ChequeEntity.TYPE_RECEIVABLE, chequeNumber = "C8", bankName = "ملی", accountHolder = "ه", amount = 10_000_000L, issueDateShamsi = "1405/09/01", dueDateShamsi = "1405/10/02", dueTimestamp = dayNoon(8), status = ChequeEntity.STATUS_IN_PROGRESS),
            ChequeEntity(type = ChequeEntity.TYPE_RECEIVABLE, chequeNumber = "CP", bankName = "ملی", accountHolder = "و", amount = 10_000_000L, issueDateShamsi = "1405/09/01", dueDateShamsi = "1405/09/25", dueTimestamp = dayNoon(1), status = ChequeEntity.STATUS_PASSED),
            ChequeEntity(type = ChequeEntity.TYPE_RECEIVABLE, chequeNumber = "CB", bankName = "ملی", accountHolder = "ز", amount = 10_000_000L, issueDateShamsi = "1405/09/01", dueDateShamsi = "1405/09/25", dueTimestamp = dayNoon(2), status = ChequeEntity.STATUS_BOUNCED),
            ChequeEntity(type = ChequeEntity.TYPE_PAYABLE, chequeNumber = "CS", bankName = "ملی", accountHolder = "ح", amount = 10_000_000L, issueDateShamsi = "1405/09/01", dueDateShamsi = "1405/09/25", dueTimestamp = dayNoon(4), status = ChequeEntity.STATUS_SPENT)
        )
        db.chequeDao().insertCheques(cheques)

        val summary = DailyStoreSummaryRepository.loadDailySummarySnapshot(db = db, nowMs = now, timeZone = tz)
        assertEquals(3, summary.upcomingChequesCount)
    }

    @Test
    fun t06_midnightRolloverResetsTodayMetricsAtExactBoundary() = runBlocking {
        val db = AppDatabase.getInstance(app)
        val tz = TimeZone.getTimeZone("Asia/Tehran")
        val beforeMidnight = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 15, 23, 59, 59)
            set(Calendar.MILLISECOND, 850)
        }.timeInMillis
        val afterMidnight = beforeMidnight + 250L // 00:00:00.100 روز بعد

        val item = makeSellItem("MID-1", "انگشتر نیمه‌شب", 3.0, 10_000_000L, 3_000_000L, 2_310_000L, 0L, 0L, 35_310_000L)
        db.salesInvoiceDao().insertInvoice(makeSellInvoice("INV-MID", beforeMidnight - 5000L, listOf(item)))

        // تست مرز دقیق با snapshot قبل و بعد از نیمه‌شب
        val snapDay1 = DailyStoreSummaryRepository.loadDailySummarySnapshot(db, nowMs = beforeMidnight, timeZone = tz)
        assertEquals(35_310_000L, snapDay1.salesAmountToman)
        assertEquals(3.0, snapDay1.salesWeightGrams, 0.0001)

        val snapDay2 = DailyStoreSummaryRepository.loadDailySummarySnapshot(db, nowMs = afterMidnight, timeZone = tz)
        assertEquals(0L, snapDay2.salesAmountToman)
        assertEquals(0.0, snapDay2.salesWeightGrams, 0.0001)
        assertTrue(snapDay2.dayStartMillis > snapDay1.dayStartMillis)

        // تست واکنش خودکار Flow در گذر از نیمه‌شب (با ساعت تزریقی ۱۰۰ میلی‌ثانیه مانده به نیمه‌شب)
        val clockMs = AtomicLong(beforeMidnight)
        val emitted = mutableListOf<DailyStoreSummaryLoadState>()
        val collectJob = launch {
            DailyStoreSummaryRepository.observeDailySummary(
                appContext = app,
                ensureDbCompatible = { true },
                dbProvider = { db },
                nowMillisProvider = { clockMs.get() },
                timeZoneProvider = { tz }
            ).collect { emitted.add(it) }
        }
        try {
            val waitStart = System.currentTimeMillis()
            while (emitted.none { it is DailyStoreSummaryLoadState.Ready } && System.currentTimeMillis() - waitStart < 3000L) {
                delay(20L)
            }
            val firstReady = emitted.filterIsInstance<DailyStoreSummaryLoadState.Ready>().first()
            assertEquals(35_310_000L, firstReady.salesAmountToman)

            // عبور ساعت از نیمه‌شب و بیدار شدن خودکار تعلیق نیمه‌شب
            clockMs.set(afterMidnight)
            val rolloverDeadline = System.currentTimeMillis() + 3000L
            while (emitted.filterIsInstance<DailyStoreSummaryLoadState.Ready>().last().salesAmountToman != 0L &&
                System.currentTimeMillis() < rolloverDeadline
            ) {
                delay(30L)
            }
            val afterRollover = emitted.filterIsInstance<DailyStoreSummaryLoadState.Ready>().last()
            assertEquals(0L, afterRollover.salesAmountToman)
            assertEquals(snapDay2.dayStartMillis, afterRollover.dayStartMillis)
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun t07_emptyDatabaseShowsZeroesOnlyWhenReadyNeverDuringLoadingOrError(): Unit = runBlocking {
        val db = AppDatabase.getInstance(app)
        val emptyReady = DailyStoreSummaryRepository.loadDailySummarySnapshot(db)
        assertEquals(0.0, emptyReady.salesWeightGrams, 0.0001)
        assertEquals(0L, emptyReady.salesAmountToman)
        assertEquals(0.0, emptyReady.purchaseWeightGrams, 0.0001)
        assertEquals(0L, emptyReady.purchaseAmountToman)
        assertEquals(0L, emptyReady.netProfitOrLossToman)
        assertEquals(0, emptyReady.upcomingChequesCount)

        var state by mutableStateOf<DailyStoreSummaryLoadState>(DailyStoreSummaryLoadState.Loading)
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme(darkTheme = false) {
                    DailyStoreSummaryStrip(
                        uiState = DailyStoreSummaryUiState(loadState = state),
                        onToggleHideNumbers = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        // در حالت Loading نباید صفر نمایش داده شود
        composeTestRule.onNodeWithTag("daily_summary_sales_label")
            .assertTextContains(DailyStoreSummaryFormatter.LOADING_PLACEHOLDER, substring = true)

        // در حالت Error نباید صفر نمایش داده شود
        state = DailyStoreSummaryLoadState.Error("خطای دیتابیس")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_summary_sales_label")
            .assertTextContains(DailyStoreSummaryFormatter.ERROR_PLACEHOLDER, substring = true)

        // در حالت Ready با دیتابیس خالی، صفر واقعی نمایش داده می‌شود
        state = emptyReady
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_summary_sales_label")
            .assertTextContains("۰ گرم / ۰ تومان", substring = true)
        composeTestRule.onNodeWithTag("daily_summary_cheques_label")
            .assertTextContains("۰ فقره", substring = true)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w1024dp-h640dp-xxhdpi")
    fun t08_hugeAmountsAutoFitSingleLineWithoutEllipsisOrClipping() {
        // تست مستقیم الگوریتم تنظیم داینامیک با اولویت فشرده‌سازی فاصله‌ها و کف خوانایی 8.5sp
        val fittedLayout = computeDailySummaryStripLayout(
            stripTotalWidthPx = 680f,
            densityPxPerDp = 1f,
            baseSp = 11.5f,
            minSp = DAILY_SUMMARY_MIN_READABLE_FONT_SP,
            stepSp = 0.25f,
            measureTotalWidthAtSp = { sp -> sp * 58f } // در 11.5sp -> 667px > TIGHT avail (~625px) -> کاهش فونت تا ~10.75sp
        )
        assertEquals(DailySummarySpacingTier.TIGHT, fittedLayout.spacingTier)
        assertTrue("Expected font size to shrink below baseSp", fittedLayout.fontSizeSp < 11.5f)
        assertTrue("Expected font size >= readable floor 8.5sp", fittedLayout.fontSizeSp >= DAILY_SUMMARY_MIN_READABLE_FONT_SP)
        assertTrue("Expected content to fit within stripTotalWidthPx", fittedLayout.fitsWithoutOverflow)

        val hugeReady = DailyStoreSummaryLoadState.Ready(
            salesWeightGrams = 9_876.543,
            salesAmountToman = 98_765_432_100L,
            purchaseWeightGrams = 4_321.987,
            purchaseAmountToman = 43_219_876_500L,
            netProfitOrLossToman = -12_345_678_900L,
            upcomingChequesCount = 128,
            dayStartMillis = 1_700_000_000_000L
        )

        val capturedMetrics = AtomicReference<DailySummaryStripLayoutMetrics?>(null)
        val capturedTextLayouts = ConcurrentHashMap<String, TextLayoutResult>()
        val probe = object : DailySummaryLayoutProbe {
            override fun onLayoutComputed(metrics: DailySummaryStripLayoutMetrics) {
                capturedMetrics.set(metrics)
            }
            override fun onLabelTextLayout(labelTag: String, result: TextLayoutResult) {
                capturedTextLayouts[labelTag] = result
            }
        }

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDailySummaryLayoutProbe provides probe
            ) {
                MyApplicationTheme(darkTheme = true) {
                    Box(modifier = Modifier.width(860.dp)) {
                        DailyStoreSummaryStrip(
                            uiState = DailyStoreSummaryUiState(loadState = hugeReady),
                            onToggleHideNumbers = {}
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        val metrics = capturedMetrics.get()
        assertTrue("Expected layout metrics from probe", metrics != null)
        assertTrue(
            "Expected fontSize >= ${DAILY_SUMMARY_MIN_READABLE_FONT_SP}sp, was ${metrics!!.fontSizeSp}sp",
            metrics.fontSizeSp >= DAILY_SUMMARY_MIN_READABLE_FONT_SP
        )

        val stripBounds = composeTestRule.onNodeWithTag("daily_store_summary_strip").fetchSemanticsNode().boundsInRoot
        val labelTags = listOf(
            "daily_summary_sales_label",
            "daily_summary_purchase_label",
            "daily_summary_profit_label",
            "daily_summary_cheques_label"
        )
        for (tag in labelTags) {
            val node = composeTestRule.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode()
            val textLayout = capturedTextLayouts[tag]
            assertTrue("Expected real TextLayoutResult for $tag", textLayout != null)
            assertEquals("Label $tag must be single line", 1, textLayout!!.lineCount)
            assertFalse("Label $tag must NOT visually overflow on 860dp strip", textLayout.hasVisualOverflow)
            assertTrue("Label $tag right edge overflows strip", node.boundsInRoot.right <= stripBounds.right + 2f)
            assertTrue("Label $tag left edge overflows strip", node.boundsInRoot.left >= stripBounds.left - 2f)
        }
        composeTestRule.onNodeWithTag("daily_summary_sales_label")
            .assertTextContains("۹٬۸۷۶٫۵۴۳ گرم / ۹۸٬۷۶۵٬۴۳۲٬۱۰۰ تومان", substring = true)
        composeTestRule.onNodeWithTag("daily_summary_profit_label")
            .assertTextContains("۱۲٬۳۴۵٬۶۷۸٬۹۰۰", substring = true)
    }

    @Test
    fun t09_lightAndDarkThemesRenderAllFourLabelsCleanly() {
        val sampleReady = DailyStoreSummaryLoadState.Ready(
            salesWeightGrams = 24.85,
            salesAmountToman = 298_200_000L,
            purchaseWeightGrams = 12.3,
            purchaseAmountToman = 147_600_000L,
            netProfitOrLossToman = 8_500_000L,
            upcomingChequesCount = 3,
            dayStartMillis = 1_700_000_000_000L
        )
        var isDark by mutableStateOf(false)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme(darkTheme = isDark) {
                    Box(modifier = Modifier.width(960.dp)) {
                        DailyStoreSummaryStrip(
                            uiState = DailyStoreSummaryUiState(loadState = sampleReady),
                            onToggleHideNumbers = {}
                        )
                    }
                }
            }
        }

        // تم روشن
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_store_summary_strip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_summary_profit_label").assertTextContains("۸٬۵۰۰٬۰۰۰ تومان", substring = true)

        // تم تاریک
        isDark = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("daily_store_summary_strip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_summary_cheques_label").assertTextContains("۳ فقره", substring = true)
    }

    @Test
    fun t10_unrelatedCalculatorWeightAndMarketPriceChangesTriggerZeroSummaryQueries() {
        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            val landscapeConfig = makeConfig(Configuration.ORIENTATION_LANDSCAPE, 1200, 720, 720)
            composeTestRule.setContent {
                CompositionLocalProvider(LocalConfiguration provides landscapeConfig) {
                    MyApplicationTheme(darkTheme = false) {
                        HomeScreen(viewModel = vm)
                    }
                }
            }
            pumpUntil { DailyStoreSummaryRepository.refreshInvocationCounter.get() >= 1 }
            val refreshesAfterLoad = DailyStoreSummaryRepository.refreshInvocationCounter.get()
            val sqlQueriesAfterLoad = DailyStoreSummaryRepository.sqlQueryExecutionCounter.get()

            // تغییر وزن ماشین‌حساب، نرخ طلا، اجرت، سود، عیار و جستجوی بازار نباید کوئری خلاصه را دوباره اجرا کند
            composeTestRule.runOnIdle {
                vm.onWeightChanged("25.75")
                vm.onGoldPriceChanged("24500000")
                vm.onWagePercentChanged("12")
                vm.onProfitPercentChanged("7")
                vm.onCaratChanged("916")
                vm.onMarketSearchQueryChanged("طلا")
                vm.onMarketSearchQueryChanged("")
            }
            Thread.sleep(200L)
            composeTestRule.waitForIdle()

            assertEquals(refreshesAfterLoad, DailyStoreSummaryRepository.refreshInvocationCounter.get())
            assertEquals(sqlQueriesAfterLoad, DailyStoreSummaryRepository.sqlQueryExecutionCounter.get())
        } finally {
            clearViewModel(vm)
        }
    }

    @Test
    fun t11_downgradeBlockedAndErrorStatesNeverAccessDbOrShowFakeZero() {
        // ایجاد دیتابیس نسخه آینده (v38 > 35) برای شبیه‌سازی وضعیت DowngradeBlocked
        val helper = object : SQLiteOpenHelper(app, AppDatabase.DATABASE_NAME, null, 38) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS future_table (id INTEGER PRIMARY KEY)")
            }
            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        helper.writableDatabase.close()
        helper.close()

        DailyStoreSummaryRepository.resetDiagnosticCounters()
        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            assertTrue(
                "Expected StartupState.DowngradeBlocked, got ${vm.startupState.value}",
                vm.startupState.value is StartupState.DowngradeBlocked
            )

            // جمع‌آوری dailyStoreSummaryFlow در وضعیت DowngradeBlocked باید Error برگرداند و هیچ دسترسی به Room نداشته باشد
            val emitted = runBlocking {
                val list = mutableListOf<DailyStoreSummaryLoadState>()
                vm.dailyStoreSummaryFlow.collect { list.add(it) }
                list
            }
            assertTrue(emitted.last() is DailyStoreSummaryLoadState.Error)
            assertEquals(0, DailyStoreSummaryRepository.refreshInvocationCounter.get())
            assertEquals(0, DailyStoreSummaryRepository.sqlQueryExecutionCounter.get())
            assertNull("AppDatabase must NEVER be opened in DowngradeBlocked", peekAppDatabaseInstance())
        } finally {
            clearViewModel(vm)
        }
    }

    @Test
    fun t12_recompositionIsolationForDailyStoreSummaryStrip() {
        val recompositions = AtomicInteger(0)
        var summaryState by mutableStateOf(
            DailyStoreSummaryUiState(
                loadState = DailyStoreSummaryLoadState.Ready(
                    salesWeightGrams = 10.0,
                    salesAmountToman = 100_000_000L,
                    purchaseWeightGrams = 4.0,
                    purchaseAmountToman = 39_000_000L,
                    netProfitOrLossToman = 5_000_000L,
                    upcomingChequesCount = 2,
                    dayStartMillis = 1_700_000_000_000L
                )
            )
        )
        var unrelatedCounter by mutableStateOf(0)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme(darkTheme = false) {
                    // خواندن متغیر نامرتبط در والد بدون تغییر summaryState
                    val tick = unrelatedCounter
                    Box(modifier = Modifier.width(if (tick >= 0) 900.dp else 900.dp)) {
                        DailyStoreSummaryStrip(
                            uiState = summaryState,
                            onToggleHideNumbers = {},
                            onRecomposition = { recompositions.incrementAndGet() }
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        val initialCount = recompositions.get()

        // ۱۰ تغییر نامرتبط در والد نباید DailyStoreSummaryStrip را Recompose کند
        repeat(10) {
            unrelatedCounter++
            composeTestRule.waitForIdle()
        }
        assertEquals(initialCount, recompositions.get())

        // تغییر واقعی در summaryState باید دقیقاً ۱ Recomposition ایجاد کند
        summaryState = summaryState.copy(isNumbersHidden = true)
        composeTestRule.waitForIdle()
        assertEquals(initialCount + 1, recompositions.get())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w1280dp-h800dp-xxhdpi")
    fun t13_realAppHeaderReadabilityAndTextLayoutOverflowMatrix() {
        // درج داده واقعی امروز در دیتابیس تا HomeScreen واقعی با AppHeader، منوی کناری، ۴ آیکون هدر
        // و فونت واقعی Vazirmatn روی نمایشگرهای 640 تا 1280dp و FontScaleهای 1.0 تا 1.30 اندازه‌گیری شود.
        runBlocking {
            val db = AppDatabase.getInstance(app)
            val now = System.currentTimeMillis()
            val sellItem = makeSellItem("MAT-1", "سرویس ۱۸ عیار", 12.5, 10_000_000L, 12_500_000L, 8_750_000L, 0L, 0L, 146_250_000L)
            db.salesInvoiceDao().insertInvoice(makeSellInvoice("INV-MAT-1", now, listOf(sellItem)))
            db.salesInvoiceDao().insertInvoice(
                SalesInvoiceEntity(
                    invoiceNumber = "BUY-MAT-1",
                    dateShamsi = "1405/09/24",
                    timestamp = now,
                    customerName = "فروشنده",
                    customerPhone = "09120000010",
                    itemTitle = "طلای متفرقه",
                    goldType = "GOLD_NO_WAGE",
                    carat = 750,
                    grossWeight = 4.2,
                    netGoldWeight = 4.2,
                    pricePerGram = 9_800_000L,
                    finalPrice = 41_160_000L,
                    invoiceType = "BUY"
                )
            )
            db.chequeDao().insertCheque(
                ChequeEntity(
                    type = ChequeEntity.TYPE_RECEIVABLE,
                    chequeNumber = "CHQ-MAT-1",
                    bankName = "ملی",
                    accountHolder = "مشتری",
                    amount = 20_000_000L,
                    issueDateShamsi = "1405/09/01",
                    dueDateShamsi = "1405/09/25",
                    dueTimestamp = now + 86_400_000L,
                    status = ChequeEntity.STATUS_IN_PROGRESS
                )
            )
        }

        // ۱. تست اولویت فشرده‌سازی فاصله‌ها پیش از کوچک‌شدن فونت
        val spacingFirstLayout = computeDailySummaryStripLayout(
            stripTotalWidthPx = 600f,
            densityPxPerDp = 1f,
            baseSp = 11.5f,
            minSp = DAILY_SUMMARY_MIN_READABLE_FONT_SP,
            stepSp = 0.25f,
            measureTotalWidthAtSp = { sp -> (sp / 11.5f) * 520f }
        )
        assertEquals(DailySummarySpacingTier.COMPACT, spacingFirstLayout.spacingTier)
        assertEquals(11.5f, spacingFirstLayout.fontSizeSp, 0.001f)
        assertTrue(spacingFirstLayout.fitsWithoutOverflow)

        // ۲. تست واحد تصمیم تطبیقی مبتنی بر اندازه‌گیری واقعی (بدون Breakpoint ثابت عرض نمایشگر):
        // همان عرض 500px هدر با متن کوتاه -> INLINE_IN_HEADER؛ با متن بلندتر -> BELOW_HEADER؛ با متن خیلی بلند -> BELOW_HEADER_SCROLLABLE
        val adaptiveInline = computeDailySummaryAdaptivePlacement(
            inlineStripWidthPx = 500f,
            belowHeaderStripWidthPx = 680f,
            densityPxPerDp = 1f,
            measurePlacementWidthAtSp = { sp -> (sp / 8.5f) * 400f }
        )
        assertEquals(DailySummaryPlacement.INLINE_IN_HEADER, adaptiveInline.placement)
        assertFalse(adaptiveInline.isHorizontallyScrollable)

        val adaptiveBelow = computeDailySummaryAdaptivePlacement(
            inlineStripWidthPx = 500f,
            belowHeaderStripWidthPx = 680f,
            densityPxPerDp = 1f,
            measurePlacementWidthAtSp = { sp -> (sp / 8.5f) * 500f }
        )
        assertEquals(DailySummaryPlacement.BELOW_HEADER, adaptiveBelow.placement)
        assertFalse(adaptiveBelow.isHorizontallyScrollable)
        assertTrue(adaptiveBelow.fitsWithoutOverflow)

        val adaptiveScrollable = computeDailySummaryAdaptivePlacement(
            inlineStripWidthPx = 500f,
            belowHeaderStripWidthPx = 680f,
            densityPxPerDp = 1f,
            measurePlacementWidthAtSp = { sp -> (sp / 8.5f) * 700f }
        )
        assertEquals(DailySummaryPlacement.BELOW_HEADER_SCROLLABLE, adaptiveScrollable.placement)
        assertTrue(adaptiveScrollable.isHorizontallyScrollable)
        assertEquals(DAILY_SUMMARY_MIN_READABLE_FONT_SP, adaptiveScrollable.fontSizeSp, 0.001f)

        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)

            data class ViewportSpec(val label: String, val widthDp: Int, val heightDp: Int, val fontScale: Float)

            val viewports = listOf(
                ViewportSpec("Small-640dp", 640, 360, 1.0f),
                ViewportSpec("Small-640dp-FS1.15", 640, 360, 1.15f),
                ViewportSpec("Small-640dp-FS1.30", 640, 360, 1.30f),
                ViewportSpec("Small-720dp", 720, 411, 1.0f),
                ViewportSpec("Small-720dp-FS1.15", 720, 411, 1.15f),
                ViewportSpec("Small-720dp-FS1.30", 720, 411, 1.30f),
                ViewportSpec("Medium-840dp", 840, 411, 1.0f),
                ViewportSpec("Medium-840dp-FS1.15", 840, 411, 1.15f),
                ViewportSpec("Medium-840dp-FS1.30", 840, 411, 1.30f),
                ViewportSpec("Medium-915dp", 915, 411, 1.0f),
                ViewportSpec("Medium-915dp-FS1.15", 915, 411, 1.15f),
                ViewportSpec("Medium-915dp-FS1.30", 915, 411, 1.30f),
                ViewportSpec("Large-1024dp", 1024, 640, 1.0f),
                ViewportSpec("Large-1024dp-FS1.15", 1024, 640, 1.15f),
                ViewportSpec("Large-1024dp-FS1.30", 1024, 640, 1.30f),
                ViewportSpec("Large-1280dp", 1280, 800, 1.0f),
                ViewportSpec("Large-1280dp-FS1.30", 1280, 800, 1.30f)
            )

            var activeViewport by mutableStateOf(viewports.first())
            val metricsRef = AtomicReference<DailySummaryStripLayoutMetrics?>(null)
            val textLayouts = ConcurrentHashMap<String, TextLayoutResult>()
            val scrollMaxRef = AtomicInteger(0)
            val probe = object : DailySummaryLayoutProbe {
                override fun onLayoutComputed(metrics: DailySummaryStripLayoutMetrics) {
                    metricsRef.set(metrics)
                }
                override fun onLabelTextLayout(labelTag: String, result: TextLayoutResult) {
                    textLayouts[labelTag] = result
                }
                override fun onHorizontalScrollBounds(maxScrollPx: Int, currentScrollPx: Int) {
                    scrollMaxRef.set(maxScrollPx)
                }
            }

            // بدون key(pass): همان HomeScreen زنده باقی می‌ماند تا جابه‌جایی بین ردیف هدر و زیر هدر
            // بدون ایجاد Collector تکراری یا کوئری SQL اضافه اثبات شود!
            composeTestRule.setContent {
                val vp = activeViewport
                val cfg = makeConfig(Configuration.ORIENTATION_LANDSCAPE, vp.widthDp, vp.heightDp, vp.heightDp).apply {
                    fontScale = vp.fontScale
                }
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalConfiguration provides cfg,
                    LocalDensity provides Density(baseDensity.density, fontScale = vp.fontScale),
                    LocalDailySummaryLayoutProbe provides probe
                ) {
                    Box(modifier = Modifier.width(vp.widthDp.dp)) {
                        MyApplicationTheme(darkTheme = false) {
                            HomeScreen(viewModel = vm)
                        }
                    }
                }
            }

            pumpUntil(timeoutMs = 5000L) {
                val salesTl = textLayouts["daily_summary_sales_label"]
                DailyStoreSummaryRepository.activeCollectorCounter.get() == 1 &&
                    DailyStoreSummaryRepository.refreshInvocationCounter.get() >= 1 &&
                    metricsRef.get() != null &&
                    salesTl != null &&
                    salesTl.layoutInput.text.text.contains("۱۴۶٬۲۵۰٬۰۰۰")
            }
            composeTestRule.waitForIdle()

            val baselineSqlQueriesAfterInitialLoad = DailyStoreSummaryRepository.sqlQueryExecutionCounter.get()
            val labelTags = listOf(
                "daily_summary_sales_label",
                "daily_summary_purchase_label",
                "daily_summary_profit_label",
                "daily_summary_cheques_label"
            )
            var observedInlinePlacement = false
            var observedBelowHeaderPlacement = false
            var observedScrollableFallback = false
            var placementAt840Fs100: DailySummaryPlacement? = null
            var placementAt840Fs115: DailySummaryPlacement? = null

            println("=== DAILY_SUMMARY_READABILITY_MATRIX_START ===")
            for (vp in viewports) {
                scrollMaxRef.set(0)
                composeTestRule.runOnIdle {
                    activeViewport = vp
                }
                val densityPx = app.resources.displayMetrics.density
                val expectedContentWidthDp = vp.widthDp - 106f // پس از کسر عرض منوی کناری 106dp
                pumpUntil(timeoutMs = 3000L) {
                    val m = metricsRef.get() ?: return@pumpUntil false
                    val actualStripDp = m.stripTotalWidthPx / densityPx
                    val expectedStripDp = if (m.placement == DailySummaryPlacement.INLINE_IN_HEADER) {
                        expectedContentWidthDp - 206f
                    } else {
                        expectedContentWidthDp - 24f
                    }
                    val widthMatches = kotlin.math.abs(actualStripDp - expectedStripDp) <= 6f
                    val allTextsUpdated = labelTags.all { tag ->
                        val tl = textLayouts[tag] ?: return@all false
                        kotlin.math.abs(tl.layoutInput.density.fontScale - vp.fontScale) < 0.01f &&
                            kotlin.math.abs(tl.layoutInput.style.fontSize.value - m.fontSizeSp) < 0.01f
                    }
                    val salesReady = textLayouts["daily_summary_sales_label"]
                        ?.layoutInput?.text?.text?.contains("۱۴۶٬۲۵۰٬۰۰۰") == true
                    widthMatches && allTextsUpdated && salesReady
                }
                composeTestRule.waitForIdle()

                val m = metricsRef.get()!!
                val stripWidthDp = m.stripTotalWidthPx / densityPx
                val inlineAvailDp = m.inlineAvailableWidthPx / densityPx
                val labelsWidthDp = m.availableTextWidthPx / densityPx
                val requiredAtSelectedDp = m.requiredTextWidthPx / densityPx

                var anyVisualOverflow = false
                var allSingleLine = true
                var totalChars = 0
                val labelWidthsSummary = labelTags.joinToString(", ") { tag ->
                    val tl = textLayouts[tag]
                    val ov = tl?.hasVisualOverflow ?: true
                    val lines = tl?.lineCount ?: 0
                    val chars = tl?.layoutInput?.text?.text?.length ?: 0
                    totalChars += chars
                    if (ov) anyVisualOverflow = true
                    if (lines != 1) allSingleLine = false
                    val wDp = (tl?.size?.width ?: 0) / densityPx
                    "${tag.removePrefix("daily_summary_")}:ch=$chars/w=${String.format(Locale.US, "%.1f", wDp)}dp/ov=$ov/l=$lines"
                }

                println(
                    String.format(
                        Locale.US,
                        "READABILITY_MATRIX[%s | %dx%ddp | fs=%.2f]: placement=%s scroll=%b(max=%dpx) chars=%d inlineAvail=%.1fdp strip=%.1fdp labelsArea=%.1fdp req=%.1fdp tier=%s fontSp=%.2f fits=%b anyVisualOverflow=%b allSingleLine=%b | %s",
                        vp.label,
                        vp.widthDp,
                        vp.heightDp,
                        vp.fontScale,
                        m.placement.name,
                        m.isHorizontallyScrollable,
                        scrollMaxRef.get(),
                        totalChars,
                        inlineAvailDp,
                        stripWidthDp,
                        labelsWidthDp,
                        requiredAtSelectedDp,
                        m.spacingTier.name,
                        m.fontSizeSp,
                        m.fitsWithoutOverflow,
                        anyVisualOverflow,
                        allSingleLine,
                        labelWidthsSummary
                    )
                )

                // ۱. کف خوانایی 8.5sp و تک‌خطی بودن و صفر برش متنی واقعی در تمام نمایشگرها و FontScaleها
                assertTrue(
                    "Viewport ${vp.label}: fontSizeSp=${m.fontSizeSp} dropped below readable floor $DAILY_SUMMARY_MIN_READABLE_FONT_SP",
                    m.fontSizeSp >= DAILY_SUMMARY_MIN_READABLE_FONT_SP
                )
                assertTrue("Viewport ${vp.label}: all labels must remain single line", allSingleLine)
                assertFalse(
                    "Viewport ${vp.label} (${m.placement}): must have ZERO internal TextLayoutResult.hasVisualOverflow",
                    anyVisualOverflow
                )

                // ۲. تأیید هندسه واقعی در صفحه (کنار آیکون‌های هدر یا در ردیف مستقل بلافاصله زیر هدر)
                val bellBounds = composeTestRule.onNodeWithContentDescription("مدیریت هشدارها", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                val stripBounds = composeTestRule.onNodeWithTag("daily_store_summary_strip", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot

                when (m.placement) {
                    DailySummaryPlacement.INLINE_IN_HEADER -> {
                        observedInlinePlacement = true
                        val stripCenterY = (stripBounds.top + stripBounds.bottom) / 2f
                        assertTrue(
                            "Viewport ${vp.label}: INLINE strip centerY=$stripCenterY must align with AppHeader bell [${bellBounds.top}..${bellBounds.bottom}]",
                            stripCenterY in (bellBounds.top - 6f)..(bellBounds.bottom + 6f)
                        )
                        assertFalse(m.isHorizontallyScrollable)
                    }
                    DailySummaryPlacement.BELOW_HEADER -> {
                        observedBelowHeaderPlacement = true
                        assertTrue(
                            "Viewport ${vp.label}: BELOW_HEADER strip top=${stripBounds.top} must be below AppHeader bell bottom=${bellBounds.bottom}",
                            stripBounds.top >= bellBounds.bottom - 1f
                        )
                        assertTrue(
                            "Viewport ${vp.label}: BELOW_HEADER strip width=${stripBounds.width} must exceed inline width=${m.inlineAvailableWidthPx}",
                            stripBounds.width > m.inlineAvailableWidthPx + 40f
                        )
                        assertFalse(m.isHorizontallyScrollable)
                    }
                    DailySummaryPlacement.BELOW_HEADER_SCROLLABLE -> {
                        observedScrollableFallback = true
                        assertTrue(
                            "Viewport ${vp.label}: BELOW_HEADER_SCROLLABLE strip top=${stripBounds.top} must be below AppHeader bell bottom=${bellBounds.bottom}",
                            stripBounds.top >= bellBounds.bottom - 1f
                        )
                        assertTrue(m.isHorizontallyScrollable)
                        assertTrue("Viewport ${vp.label}: scroll maxValue must be > 0", scrollMaxRef.get() > 0)
                        // اسکرول دستی به سمت لیبل چهارم (سررسید چک‌ها) و اثبات دسترسی کامل بدون برش
                        composeTestRule.onNodeWithTag("daily_summary_horizontal_scroll", useUnmergedTree = true)
                            .performScrollToNode(hasTestTag("daily_summary_cheques_label"))
                        composeTestRule.waitForIdle()
                        composeTestRule.onNodeWithTag("daily_summary_cheques_label", useUnmergedTree = true)
                            .assertIsDisplayed()
                            .assertTextContains("۱ فقره", substring = true)
                    }
                }

                if (vp.label == "Medium-840dp") placementAt840Fs100 = m.placement
                if (vp.label == "Medium-840dp-FS1.15") placementAt840Fs115 = m.placement

                // ۳. هر چهار لیبل غیرقابل کلیک باقی می‌مانند و دکمه مخفی‌سازی همیشه در دسترس است
                for (tag in labelTags) {
                    val node = composeTestRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
                    assertFalse("Label $tag must remain non-clickable", hasClickAction().matches(node))
                }
                composeTestRule.onNodeWithTag("daily_summary_privacy_toggle", useUnmergedTree = true)
                    .assertIsDisplayed()

                // ۴. هیچ Collector تکراری یا کوئری SQL اضافه‌ای هنگام تغییر جایگاه نباید رخ دهد
                assertEquals(
                    "Viewport ${vp.label}: activeCollectorCounter must stay strictly 1 across placement transitions",
                    1,
                    DailyStoreSummaryRepository.activeCollectorCounter.get()
                )
                assertEquals(
                    "Viewport ${vp.label}: switching placement must execute ZERO extra SQL queries",
                    baselineSqlQueriesAfterInitialLoad,
                    DailyStoreSummaryRepository.sqlQueryExecutionCounter.get()
                )
            }
            println("=== DAILY_SUMMARY_READABILITY_MATRIX_END ===")

            // اثبات پوشش کامل هر ۳ حالت واقعی + تصمیم‌گیری مبتنی بر FontScale روی عرض ثابت 840dp (نه Breakpoint ثابت)
            assertTrue("Expected INLINE_IN_HEADER to be exercised on larger viewports", observedInlinePlacement)
            assertTrue("Expected BELOW_HEADER to be exercised on smaller viewports", observedBelowHeaderPlacement)
            assertTrue("Expected BELOW_HEADER_SCROLLABLE fallback to be exercised on tight small+high-fontScale viewports", observedScrollableFallback)
            assertEquals(
                "At 840dp fs=1.00, strip must stay INLINE_IN_HEADER",
                DailySummaryPlacement.INLINE_IN_HEADER,
                placementAt840Fs100
            )
            assertEquals(
                "At same 840dp width with fs=1.15, real measurement must move strip to BELOW_HEADER (not a fixed width breakpoint)",
                DailySummaryPlacement.BELOW_HEADER,
                placementAt840Fs115
            )

            // ۵. ثبات جایگاه هنگام مخفی/نمایش کردن اعداد در گوشی کوچک (640dp): دکمه زیر انگشت کاربر نپرد
            composeTestRule.runOnIdle { activeViewport = viewports.first() } // Small-640dp (BELOW_HEADER)
            pumpUntil(timeoutMs = 3000L) {
                metricsRef.get()?.placement == DailySummaryPlacement.BELOW_HEADER &&
                    metricsRef.get()?.stripTotalWidthPx?.let { kotlin.math.abs(it / app.resources.displayMetrics.density - (640f - 106f - 24f)) <= 6f } == true
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("daily_summary_privacy_toggle", useUnmergedTree = true).performClick()
            composeTestRule.waitForIdle()
            assertEquals(
                "Hiding numbers on 640dp must keep strip stably in BELOW_HEADER without jumping",
                DailySummaryPlacement.BELOW_HEADER,
                metricsRef.get()?.placement
            )
            composeTestRule.onNodeWithTag("daily_summary_sales_label", useUnmergedTree = true)
                .assertTextContains("••••", substring = true)
            composeTestRule.onNodeWithTag("daily_summary_privacy_toggle", useUnmergedTree = true).performClick()
            composeTestRule.waitForIdle()
            assertEquals(DailySummaryPlacement.BELOW_HEADER, metricsRef.get()?.placement)
            composeTestRule.onNodeWithTag("daily_summary_sales_label", useUnmergedTree = true)
                .assertTextContains("۱۴۶٬۲۵۰٬۰۰۰", substring = true)
            assertEquals(baselineSqlQueriesAfterInitialLoad, DailyStoreSummaryRepository.sqlQueryExecutionCounter.get())
        } finally {
            clearViewModel(vm)
        }
    }

    @Test
    fun t14_consistentReadOnlyRoomSnapshotWithConcurrentInvoiceAndChequeWrite() = runBlocking {
        // استفاده از دیتابیس واقعی فایل‌محور با WAL دقیقاً مشابه محیط تولید برای اثبات MVCC Read Snapshot بدون قفل نوشتن
        val walDbName = "daily_summary_wal_concurrency_test.db"
        app.deleteDatabase(walDbName)
        val walDb = Room.databaseBuilder(app, AppDatabase::class.java, walDbName)
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .build()
        try {
            val now = System.currentTimeMillis()
            val initialItem = makeSellItem("CON-1", "دستبند اولیه", 2.0, 10_000_000L, 2_000_000L, 1_500_000L, 0L, 0L, 23_500_000L)
            walDb.salesInvoiceDao().insertInvoice(makeSellInvoice("INV-CON-1", now, listOf(initialItem)))
            walDb.chequeDao().insertCheque(
                ChequeEntity(
                    type = ChequeEntity.TYPE_RECEIVABLE,
                    chequeNumber = "CHQ-CON-1",
                    bankName = "ملت",
                    accountHolder = "مشتری ۱",
                    amount = 10_000_000L,
                    issueDateShamsi = "1405/09/01",
                    dueDateShamsi = "1405/09/25",
                    dueTimestamp = now + 86_400_000L,
                    status = ChequeEntity.STATUS_IN_PROGRESS
                )
            )

            val readerReachedMidSnapshot = CompletableDeferred<Unit>()
            val writerCommittedLatch = CountDownLatch(1)

            DailyStoreSummaryRepository.onAfterInvoiceQueryInsideSnapshotForTesting = {
                readerReachedMidSnapshot.complete(Unit)
                // منتظر می‌مانیم تا نویسنده همزمان تراکنش خود را روی همان دیتابیس WAL کامیت کند؛
                // اگر Snapshot خواندنی قفل نوشتن گرفته بود، اینجا Timeout/Deadlock رخ می‌داد!
                assertTrue(
                    "Concurrent writer must commit without being blocked by read-only snapshot",
                    writerCommittedLatch.await(5L, TimeUnit.SECONDS)
                )
            }

            val readerDeferred = async(Dispatchers.IO) {
                DailyStoreSummaryRepository.loadDailySummarySnapshot(walDb, nowMs = now)
            }

            // صبر تا پایان کوئری ۱ درون deferredTransaction
            withTimeout(5000L) { readerReachedMidSnapshot.await() }

            // اجرای همزمان نوشتن اتمیک فاکتور جدید + چک جدید در میانه خواندن Snapshot
            val writerJob = async(Dispatchers.IO) {
                walDb.withTransaction {
                    val concurrentItem = makeSellItem("CON-2", "گردنبند همزمان", 5.0, 10_000_000L, 5_000_000L, 3_500_000L, 0L, 0L, 58_500_000L)
                    walDb.salesInvoiceDao().insertInvoice(makeSellInvoice("INV-CON-2", now + 1000L, listOf(concurrentItem)))
                    walDb.chequeDao().insertCheque(
                        ChequeEntity(
                            type = ChequeEntity.TYPE_RECEIVABLE,
                            chequeNumber = "CHQ-CON-2",
                            bankName = "صادرات",
                            accountHolder = "مشتری ۲",
                            amount = 30_000_000L,
                            issueDateShamsi = "1405/09/01",
                            dueDateShamsi = "1405/09/26",
                            dueTimestamp = now + 2 * 86_400_000L,
                            status = ChequeEntity.STATUS_IN_PROGRESS
                        )
                    )
                }
                writerCommittedLatch.countDown()
            }

            withTimeout(5000L) { writerJob.await() }
            val midReadSnapshot = withTimeout(5000L) { readerDeferred.await() }

            // اثبات ۱: کوئری‌ها واقعاً درون تراکنش خواندنی Room اجرا شده‌اند
            assertTrue(
                "loadDailySummarySnapshot must execute inside a Room read-only transaction",
                DailyStoreSummaryRepository.lastSnapshotRanInsideReadTransaction.get()
            )
            // اثبات ۲: هیچ Torn Read رخ نداده است (هم فاکتور و هم چک مربوط به Snapshot پیش از Commit هستند)
            assertEquals(23_500_000L, midReadSnapshot.salesAmountToman)
            assertEquals(2.0, midReadSnapshot.salesWeightGrams, 0.0001)
            assertEquals(1, midReadSnapshot.upcomingChequesCount)

            // خواندن بعدی پس از Commit باید هر دو تغییر را به‌صورت کامل ببیند
            DailyStoreSummaryRepository.onAfterInvoiceQueryInsideSnapshotForTesting = null
            val postCommitSnapshot = DailyStoreSummaryRepository.loadDailySummarySnapshot(walDb, nowMs = now)
            assertEquals(82_000_000L, postCommitSnapshot.salesAmountToman)
            assertEquals(7.0, postCommitSnapshot.salesWeightGrams, 0.0001)
            assertEquals(2, postCommitSnapshot.upcomingChequesCount)
        } finally {
            DailyStoreSummaryRepository.onAfterInvoiceQueryInsideSnapshotForTesting = null
            walDb.close()
            app.deleteDatabase(walDbName)
        }
    }

    @Test
    fun t15_concurrentBackupRestoreAndSummarySnapshotHasNoErrorsOrTornReads() = runBlocking {
        val walDbName = "daily_summary_wal_restore_test.db"
        app.deleteDatabase(walDbName)
        val walDb = Room.databaseBuilder(app, AppDatabase::class.java, walDbName)
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .build()
        try {
            val now = System.currentTimeMillis()
            // وضعیت A پیش از بازیابی: فروش ۱۰۰ میلیون تومان + ۱ چک
            val itemA = makeSellItem("RST-A", "طلای وضعیت A", 10.0, 9_000_000L, 6_000_000L, 4_000_000L, 0L, 0L, 100_000_000L)
            walDb.salesInvoiceDao().insertInvoice(makeSellInvoice("INV-RST-A", now, listOf(itemA)))
            walDb.chequeDao().insertCheque(
                ChequeEntity(
                    type = ChequeEntity.TYPE_RECEIVABLE,
                    chequeNumber = "CHQ-RST-A",
                    bankName = "ملی",
                    accountHolder = "حساب A",
                    amount = 15_000_000L,
                    issueDateShamsi = "1405/09/01",
                    dueDateShamsi = "1405/09/25",
                    dueTimestamp = now + 86_400_000L,
                    status = ChequeEntity.STATUS_IN_PROGRESS
                )
            )

            // وضعیت B درون بکاپ: فروش ۳۵۰ میلیون تومان + ۴ چک
            val itemB = makeSellItem("RST-B", "طلای وضعیت B", 35.0, 9_000_000L, 20_000_000L, 15_000_000L, 0L, 0L, 350_000_000L)
            val restorePayload = DataBackupManager.BackupPayload(
                version = 3,
                createdAtShamsi = "1405/09/24",
                timestamp = now,
                customers = emptyList(),
                invoices = listOf(makeSellInvoice("INV-RST-B", now, listOf(itemB))),
                cheques = (1..4).map { idx ->
                    ChequeEntity(
                        type = ChequeEntity.TYPE_RECEIVABLE,
                        chequeNumber = "CHQ-RST-B-$idx",
                        bankName = "تجارت",
                        accountHolder = "حساب B-$idx",
                        amount = 20_000_000L,
                        issueDateShamsi = "1405/09/01",
                        dueDateShamsi = "1405/09/26",
                        dueTimestamp = now + idx * 86_400_000L,
                        status = ChequeEntity.STATUS_IN_PROGRESS
                    )
                }
            )

            val keepReading = AtomicBoolean(true)
            val observedSnapshots = mutableListOf<DailyStoreSummaryLoadState.Ready>()
            val readerError = AtomicReference<Throwable?>(null)

            val readerJob = launch(Dispatchers.IO) {
                try {
                    while (keepReading.get()) {
                        val snap = DailyStoreSummaryRepository.loadDailySummarySnapshot(walDb, nowMs = now)
                        synchronized(observedSnapshots) { observedSnapshots.add(snap) }
                    }
                } catch (t: Throwable) {
                    readerError.set(t)
                }
            }

            // اجرای همزمان Restore واقعی با وقفه کوچک پیش از Commit تا خواننده چندین بار در میانه تراکنش Restore اجرا شود
            val restoreCommitSummary = StreamingBackupRestoreEngine.executeRestoreTransaction(
                db = walDb,
                replaceExisting = true,
                stagedBackupJsonFile = null,
                payloadFallback = restorePayload,
                expectedTotalRecords = 5,
                restoreCoroutineJob = null,
                onJustBeforeCommit = { delay(80L) }
            )
            assertEquals(1, restoreCommitSummary.restoredInvoicesCount)
            assertEquals(4, restoreCommitSummary.restoredChequesCount)

            // اجازه به چند خواندن پس از Commit
            delay(80L)
            keepReading.set(false)
            readerJob.join()

            assertNull("Reader must throw ZERO exceptions during concurrent backup restore", readerError.get())
            assertTrue("Expected multiple concurrent snapshot reads", observedSnapshots.size >= 3)

            var sawStateA = false
            var sawStateB = false
            for (snap in observedSnapshots) {
                val isStateA = snap.salesAmountToman == 100_000_000L && snap.upcomingChequesCount == 1
                val isStateB = snap.salesAmountToman == 350_000_000L && snap.upcomingChequesCount == 4
                assertTrue(
                    "TORN READ DETECTED during backup restore: sales=${snap.salesAmountToman}, cheques=${snap.upcomingChequesCount}",
                    isStateA || isStateB
                )
                if (isStateA) sawStateA = true
                if (isStateB) sawStateB = true
            }
            assertTrue("Expected to observe post-restore State B", sawStateB)
            // ثبت تعداد خواندن‌های سازگار برای شفافیت گزارش
            println("CONCURRENT_RESTORE_SNAPSHOTS: total=${observedSnapshots.size}, stateA=$sawStateA, stateB=$sawStateB")
        } finally {
            walDb.close()
            app.deleteDatabase(walDbName)
        }
    }

    @Test
    fun t16_exactAccountingParityWithGoldBalanceAndDetailedReportEdgeCases() = runBlocking {
        val db = AppDatabase.getInstance(app)
        val tz = TimeZone.getTimeZone("Asia/Tehran")
        val todayNoon = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 15, 13, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val yesterdayNoon = todayNoon - 86_400_000L

        // ۱. فاکتور ترکیبی طلا + سکه استاندارد (سکه نباید به وزن طلا اضافه شود، حتی با netWeight=0.00005، اما مبلغ و سود لحاظ می‌شوند)
        val mixedRing = makeSellItem("MIX-1", "انگشتر ۱۸ عیار", 2.500, 10_000_000L, 2_500_000L, 1_925_000L, 200_000L, 100_000L, 29_525_000L)
        val mixedStdCoin = InvoiceGoldItem(
            id = "MIX-2",
            title = "سکه تمام بهار آزادی امامی",
            goldType = GoldType.COIN,
            coinTypeKey = CoinType.EMAMI.name,
            carat = 900,
            grossWeight = 2.0,
            netWeight = 0.00005, // <= 0.0001 -> استاندارد است و نباید به وزن خالص طلا اضافه شود
            pricePerGram = 65_000_000L,
            profitAmount = 1_000_000L,
            finalPrice = 131_000_000L,
            count = 2
        )
        val invMixedSell = SalesInvoiceEntity(
            invoiceNumber = "PAR-MIX-SELL",
            dateShamsi = "1405/09/24",
            timestamp = todayNoon,
            customerName = "مشتری ترکیبی",
            customerPhone = "09120001001",
            itemTitle = "ترکیبی",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 4.5,
            netGoldWeight = 2.500,
            pricePerGram = 10_000_000L,
            wageAmount = 2_500_000L,
            profitAmount = 2_925_000L,
            accessoriesPrice = 200_000L,
            discountAmount = 100_000L,
            finalPrice = 160_525_000L,
            itemsJson = InvoiceGoldItem.listToJson(listOf(mixedRing, mixedStdCoin))
        )

        // ۲. فاکتور سکه پارسیان (باید در وزن طلای فروش محاسبه شود!)
        val parsianItem = InvoiceGoldItem(
            id = "PRS-1",
            title = "سکه پارسیان ۵۰۰ سوتی",
            goldType = GoldType.COIN,
            coinTypeKey = CoinType.PARSIAN.name,
            carat = 750,
            grossWeight = 0.500,
            netWeight = 0.500,
            pricePerGram = 10_000_000L,
            wageAmount = 150_000L,
            profitAmount = 250_000L,
            finalPrice = 5_400_000L,
            count = 1
        )
        val invParsian = makeSellInvoice("PAR-PARSIAN", todayNoon + 1000L, listOf(parsianItem))

        // ۳. فاکتور چندقلمی با مرزهای گردکردن وزن (1.0004 + 1.0004 + 0.1235 = 2.1243 -> 2.124 و جمع با 0.0005 + 0.0005)
        val multiA = makeSellItem("MUL-1", "گوشواره A", 1.0004, 10_000_000L, 1_000_000L, 700_000L, 0L, 0L, 11_700_000L)
        val multiB = makeSellItem("MUL-2", "گوشواره B", 1.0004, 10_000_000L, 1_000_000L, 700_000L, 0L, 0L, 11_700_000L)
        val multiC = makeSellItem("MUL-3", "آویز C", 0.1235, 10_000_000L, 200_000L, 100_000L, 50_000L, 50_000L, 1_535_000L)
        val invMulti = makeSellInvoice("PAR-MULTI", todayNoon + 2000L, listOf(multiA, multiB, multiC))

        // ۴. فاکتورهای قدیمی با itemsJson خالی (طلای قدیمی + سکه استاندارد قدیمی + returnedItemsJson = "[]")
        val invLegacyGold = SalesInvoiceEntity(
            invoiceNumber = "PAR-LEG-GOLD",
            dateShamsi = "1405/09/24",
            timestamp = todayNoon + 3000L,
            customerName = "مشتری قدیمی",
            customerPhone = "09120001002",
            itemTitle = "النگو قدیمی ۱۸ عیار",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 3.1254,
            netGoldWeight = 3.1254, // با 2.1243 قبلی می‌شود 5.2497 -> تست عدم خطای Double/پیش‌گردکردن!
            pricePerGram = 10_000_000L,
            wageAmount = 1_500_000L,
            profitAmount = 1_000_000L,
            finalPrice = 33_754_000L,
            itemsJson = "",
            returnedItemsJson = "[]" // رشته غیرخالی اما آرایه خالی -> باید فعال محسوب شود
        )
        val invLegacyStdCoin = SalesInvoiceEntity(
            invoiceNumber = "PAR-LEG-COIN",
            dateShamsi = "1405/09/24",
            timestamp = todayNoon + 4000L,
            customerName = "مشتری سکه قدیمی",
            customerPhone = "09120001003",
            itemTitle = "سکه امامی",
            goldType = "COIN",
            carat = 900,
            grossWeight = 1.0,
            netGoldWeight = 0.00005, // سکه استاندارد قدیمی -> نباید در وزن خالص طلا بیاید
            pricePerGram = 65_000_000L,
            profitAmount = 500_000L,
            finalPrice = 65_500_000L,
            itemsJson = ""
        )

        // ۵. مرجوعی کامل (باطل‌شده) + مرجوعی جزئی قدیمی
        val fullVoidItem = makeSellItem("VOID-1", "سرویس باطلی", 10.0, 10_000_000L, 8_000_000L, 6_000_000L, 0L, 0L, 114_000_000L)
        val invFullVoid = makeSellInvoice("PAR-VOID", todayNoon + 5000L, listOf(fullVoidItem), isVoided = true)

        val partKeep = makeSellItem("PRT-KEEP", "پلاک سالم", 1.500, 10_000_000L, 1_500_000L, 1_000_000L, 100_000L, 50_000L, 17_550_000L)
        val partRet = makeSellItem("PRT-RET", "زنجیر مرجوعی", 2.000, 10_000_000L, 2_000_000L, 1_400_000L, 0L, 0L, 23_400_000L)
        val invLegacyPartial = makeSellInvoice(
            number = "PAR-PARTIAL",
            timestamp = todayNoon + 6000L,
            items = listOf(partKeep, partRet),
            isVoided = false,
            returnedItems = listOf(partRet)
        )

        // ۶. جفت فاکتور جایگزین (اصل باطل‌شده با replacedBy + فاکتور جایگزین فعال با replaces)
        val replKeep = makeSellItem("RPL-1", "دستبند جایگزین", 4.0005, 10_000_000L, 4_000_000L, 2_800_000L, 0L, 200_000L, 46_605_000L)
        val replRet = makeSellItem("RPL-2", "انگشتر مرجوعی جایگزین", 3.000, 10_000_000L, 3_000_000L, 2_100_000L, 0L, 0L, 35_100_000L)
        val invOrigReplaced = makeSellInvoice(
            number = "PAR-ORIG",
            timestamp = todayNoon + 7000L,
            items = listOf(replKeep, replRet),
            isVoided = true,
            returnedItems = listOf(replRet),
            replacedBy = "PAR-REPL"
        )
        val invReplacement = makeSellInvoice(
            number = "PAR-REPL",
            timestamp = todayNoon + 8000L,
            items = listOf(replKeep)
        ).copy(replacesInvoiceNumber = "PAR-ORIG")

        // ۷. فاکتورهای خرید (ترکیبی طلا + سکه استاندارد + خرید باطل‌شده)
        val buyGoldItem = makeSellItem("BG-1", "طلای دست‌دوم", 1.2504, 9_500_000L, 0L, 0L, 0L, 0L, 11_878_800L)
        val buyStdCoin = InvoiceGoldItem(
            id = "BC-1",
            title = "نیم سکه بهار آزادی",
            goldType = GoldType.COIN,
            coinTypeKey = CoinType.HALF_COIN.name,
            carat = 900,
            grossWeight = 1.0,
            netWeight = 0.0,
            pricePerGram = 35_000_000L,
            finalPrice = 35_000_000L,
            count = 1
        )
        val invBuyMixed = SalesInvoiceEntity(
            invoiceNumber = "PAR-BUY-MIX",
            dateShamsi = "1405/09/24",
            timestamp = todayNoon + 9000L,
            customerName = "فروشنده ترکیبی",
            customerPhone = "09120001004",
            itemTitle = "خرید ترکیبی",
            goldType = "GOLD_NO_WAGE",
            carat = 750,
            grossWeight = 2.2504,
            netGoldWeight = 1.2504,
            pricePerGram = 9_500_000L,
            finalPrice = 46_878_800L,
            itemsJson = InvoiceGoldItem.listToJson(listOf(buyGoldItem, buyStdCoin)),
            invoiceType = "BUY"
        )
        val invBuyRound2 = SalesInvoiceEntity(
            invoiceNumber = "PAR-BUY-2",
            dateShamsi = "1405/09/24",
            timestamp = todayNoon + 9500L,
            customerName = "فروشنده دوم",
            customerPhone = "09120001005",
            itemTitle = "طلای متفرقه",
            goldType = "GOLD_NO_WAGE",
            carat = 750,
            grossWeight = 1.2504,
            netGoldWeight = 1.2504, // جمع با 1.2504 -> 2.5008 -> گردشده 2.501 (برخلاف 1.250 + 1.250 = 2.500!)
            pricePerGram = 9_500_000L,
            finalPrice = 11_878_800L,
            invoiceType = "BUY"
        )
        val invBuyVoided = invBuyRound2.copy(invoiceNumber = "PAR-BUY-VOID", isVoided = true)

        val todayInvoices = listOf(
            invMixedSell, invParsian, invMulti, invLegacyGold, invLegacyStdCoin,
            invFullVoid, invLegacyPartial, invOrigReplaced, invReplacement,
            invBuyMixed, invBuyRound2, invBuyVoided
        )
        db.salesInvoiceDao().insertInvoices(todayInvoices)

        // ۸. بوته‌های ذوب (تکمیل‌شده امروز با میانگین خرید > 0، تکمیل‌شده امروز با fallback=0، در حال ذوب امروز، تکمیل‌شده دیروز)
        val meltTodayCalc = MeltBatchEntity(
            abshodehFamilyId = 500L,
            abshodehBarcode = "ZN-MLT-P1",
            title = "بوته ۱",
            status = MeltBatchEntity.STATUS_COMPLETED,
            weightedAvgPurchasePricePerGram = 10_000_000L,
            weightDiff750Eq = -0.125, // -1,250,000
            totalValueDropToman = 350_000L, // -> net = -1,600,000
            netMeltProfitOrLoss = -999_999L, // باید از فرمول weightedAvg حساب شود نه این فیلد
            sentAt = todayNoon - 10_000L,
            completedAt = todayNoon
        )
        val meltTodayFallback = MeltBatchEntity(
            abshodehFamilyId = 501L,
            abshodehBarcode = "ZN-MLT-P2",
            title = "بوته ۲",
            status = MeltBatchEntity.STATUS_COMPLETED,
            weightedAvgPurchasePricePerGram = 0L,
            netMeltProfitOrLoss = 450_000L,
            sentAt = todayNoon,
            completedAt = 0L // تاریخ fallback = sentAt
        )
        val meltInProgress = MeltBatchEntity(
            abshodehFamilyId = 0L,
            abshodehBarcode = "ZN-MLT-INP",
            title = "بوته در حال ذوب",
            status = MeltBatchEntity.STATUS_IN_MELTING,
            weightedAvgPurchasePricePerGram = 10_000_000L,
            weightDiff750Eq = -1.0,
            totalValueDropToman = 5_000_000L,
            sentAt = todayNoon
        )
        val meltYesterday = meltTodayCalc.copy(
            abshodehFamilyId = 0L,
            abshodehBarcode = "ZN-MLT-YEST",
            sentAt = yesterdayNoon,
            completedAt = yesterdayNoon
        )
        db.meltBatchDao().insertMeltBatches(listOf(meltTodayCalc, meltTodayFallback, meltInProgress, meltYesterday))

        // ۹. آبشده دستی امروز (شامل) vs آبشده ناشی از بوته ذوب (حذف) vs شمش (حذف) vs دیروز (حذف)
        val invManualToday = GoldItemEntity(
            id = 600L,
            barcode = "ZN-AB-MAN",
            title = "آبشده دستی امروز",
            goldType = "GOLD_MELTED",
            weight = 10.0,
            netWeight = 10.0,
            meltingFee = 320_000L,
            burnedExpense = 180_000L,
            createdAt = todayNoon
        )
        val invMeltFamilyChild = GoldItemEntity(
            id = 601L,
            parentId = 500L, // عضو خانواده بوته ذوب -> نباید دوباره کسر شود
            barcode = "ZN-AB-CHILD",
            title = "آبشده بوته ذوب",
            goldType = "GOLD_MELTED",
            weight = 10.0,
            netWeight = 10.0,
            meltingFee = 900_000L,
            burnedExpense = 400_000L,
            createdAt = todayNoon
        )
        val invIngot = GoldItemEntity(
            id = 602L,
            barcode = "ZN-INGOT",
            title = "شمش ۲۴ عیار",
            goldType = "شمش",
            weight = 5.0,
            netWeight = 5.0,
            meltingFee = 700_000L,
            createdAt = todayNoon
        )
        val invManualYesterday = invManualToday.copy(id = 603L, barcode = "ZN-AB-YEST", createdAt = yesterdayNoon)
        db.inventoryDao().insertItems(listOf(invManualToday, invMeltFamilyChild, invIngot, invManualYesterday))

        val summary = DailyStoreSummaryRepository.loadDailySummarySnapshot(db = db, nowMs = todayNoon, timeZone = tz)

        // مقایسه بیت‌به‌بیت با منابع رسمی ترازنامه و گزارش تفصیلی فروش
        val window = DailyStoreSummaryRepository.computeTimeWindow(todayNoon, tz)
        val goldBalance = computeGoldBalanceDialogSnapshot(
            allInvoices = db.salesInvoiceDao().getAllInvoicesList(),
            allMeltBatches = db.meltBatchDao().getAllMeltBatchesList(),
            allInventory = db.inventoryDao().getAllInventoryList(),
            allCustomerCredits = emptyList(),
            selectedTimeframe = 1,
            startOfTodayMs = window.startOfTodayMs,
            startOf7DaysMs = window.startOfTodayMs - 7 * 86_400_000L,
            startOf30DaysMs = window.startOfTodayMs - 30 * 86_400_000L,
            startOf90DaysMs = window.startOfTodayMs - 90 * 86_400_000L,
            includeWageInProfit = true,
            includeMeltPnLInProfit = true,
            fallback18kMarketPrice = 0L
        ).calc

        val todaySellInvoices = db.salesInvoiceDao().getAllInvoicesList()
            .filter { it.timestamp >= window.startOfTodayMs && it.timestamp < window.startOfTomorrowMs }
        val detailedReport = SalesDetailedReportSummary.calculate(
            invoices = todaySellInvoices,
            includeWageInProfit = true
        )

        assertEquals("Sales amount parity vs GoldBalance", goldBalance.totalRevenue, summary.salesAmountToman)
        assertEquals("Sales amount parity vs DetailedReport", detailedReport.totalSales, summary.salesAmountToman)
        assertEquals("Sales net weight parity vs GoldBalance", goldBalance.netGoldWeightTotal, summary.salesWeightGrams, 0.000001)
        assertEquals("Sales net weight parity vs DetailedReport", detailedReport.totalNetWeightAll, summary.salesWeightGrams, 0.000001)
        assertEquals("Net Profit/Loss parity vs GoldBalance", goldBalance.netOperatingProfit, summary.netProfitOrLossToman)

        // بررسی دقیق خرید (1.2504 + 1.2504 = 2.5008 -> 2.501 گرم، بدون سکه استاندارد و بدون خرید باطلی)
        assertEquals(2.501, summary.purchaseWeightGrams, 0.000001)
        assertEquals(46_878_800L + 11_878_800L, summary.purchaseAmountToman)
    }

    @Test
    fun t17_clockAndTimezoneBroadcastCancelsAndReschedulesMidnightRolloverImmediately() = runBlocking {
        val db = AppDatabase.getInstance(app)
        val tehranTz = TimeZone.getTimeZone("Asia/Tehran")
        val utcTz = TimeZone.getTimeZone("UTC")

        // ساعت اولیه: ۱۰:۰۰ صبح روز ۱۵ دسامبر (حدود ۱۴ ساعت تا نیمه‌شب!)
        val morningMs = Calendar.getInstance(tehranTz).apply {
            set(2026, Calendar.DECEMBER, 15, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val justBeforeMidnightMs = Calendar.getInstance(tehranTz).apply {
            set(2026, Calendar.DECEMBER, 15, 23, 59, 59)
            set(Calendar.MILLISECOND, 850)
        }.timeInMillis
        val justAfterMidnightMs = justBeforeMidnightMs + 250L

        val item = makeSellItem("CLK-1", "انگشتر تست ساعت", 2.0, 10_000_000L, 2_000_000L, 1_500_000L, 0L, 0L, 23_500_000L)
        db.salesInvoiceDao().insertInvoice(makeSellInvoice("INV-CLK-1", morningMs + 1000L, listOf(item)))

        val clockMs = AtomicLong(morningMs)
        val activeTz = AtomicReference(tehranTz)
        val emitted = mutableListOf<DailyStoreSummaryLoadState>()

        DailyStoreSummaryRepository.resetDiagnosticCounters()
        val collectJob = launch {
            DailyStoreSummaryRepository.observeDailySummary(
                appContext = app,
                ensureDbCompatible = { true },
                dbProvider = { db },
                nowMillisProvider = { clockMs.get() },
                timeZoneProvider = { activeTz.get() }
            ).collect { synchronized(emitted) { emitted.add(it) } }
        }

        try {
            // ۱. صبر برای بارگذاری اولیه و زمان‌بندی نیمه‌شب ~۱۴ ساعته
            val startDeadline = System.currentTimeMillis() + 3000L
            while (System.currentTimeMillis() < startDeadline) {
                val hasReady = synchronized(emitted) { emitted.any { it is DailyStoreSummaryLoadState.Ready } }
                if (hasReady && DailyStoreSummaryRepository.midnightScheduleCounter.get() >= 1) break
                delay(20L)
            }
            val initialScheduleCount = DailyStoreSummaryRepository.midnightScheduleCounter.get()
            val initialWaitMs = DailyStoreSummaryRepository.lastScheduledMidnightWaitMs.get()
            assertTrue("Expected initial midnight wait > 13h, was ${initialWaitMs}ms", initialWaitMs > 13L * 3_600_000L)
            val initialReady = synchronized(emitted) { emitted.filterIsInstance<DailyStoreSummaryLoadState.Ready>().last() }
            assertEquals(23_500_000L, initialReady.salesAmountToman)

            // ۲. تغییر دستی ساعت گوشی به ۲۳:۵۹:۵۹.۸۵۰ و ارسال Broadcast رسمی ACTION_TIME_CHANGED
            clockMs.set(justBeforeMidnightMs)
            app.sendBroadcast(Intent(Intent.ACTION_TIME_CHANGED))
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            // باید delay ۱۴ ساعته قبلی فوراً لغو و روی ~۲۰۰ms زمان‌بندی مجدد شود!
            val rescheduleDeadline = System.currentTimeMillis() + 3000L
            while (System.currentTimeMillis() < rescheduleDeadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                if (DailyStoreSummaryRepository.midnightScheduleCounter.get() > initialScheduleCount &&
                    DailyStoreSummaryRepository.lastScheduledMidnightWaitMs.get() < 1000L
                ) {
                    break
                }
                delay(20L)
            }
            assertTrue(
                "Expected midnight delay to reschedule on ACTION_TIME_CHANGED",
                DailyStoreSummaryRepository.midnightScheduleCounter.get() > initialScheduleCount
            )
            assertTrue(
                "Expected new midnight wait < 1000ms after clock jump, was ${DailyStoreSummaryRepository.lastScheduledMidnightWaitMs.get()}ms",
                DailyStoreSummaryRepository.lastScheduledMidnightWaitMs.get() < 1000L
            )

            // عبور ساعت از نیمه‌شب جدید -> باید بدون انتظار ۱۴ ساعته، بلافاصله Rollover انجام شود
            clockMs.set(justAfterMidnightMs)
            val rolloverDeadline = System.currentTimeMillis() + 3000L
            while (System.currentTimeMillis() < rolloverDeadline) {
                val lastReady = synchronized(emitted) { emitted.filterIsInstance<DailyStoreSummaryLoadState.Ready>().lastOrNull() }
                if (lastReady != null && lastReady.salesAmountToman == 0L) break
                delay(25L)
            }
            val afterClockRollover = synchronized(emitted) { emitted.filterIsInstance<DailyStoreSummaryLoadState.Ready>().last() }
            assertEquals(0L, afterClockRollover.salesAmountToman)

            // ۳. تست تغییر منطقه زمانی (UTC 21:00 = ۱۵ دسامبر -> Asia/Tehran +03:30 = ۰۰:۳۰ روز ۱۶ دسامبر!)
            val dec15Utc21 = Calendar.getInstance(utcTz).apply {
                set(2026, Calendar.DECEMBER, 15, 21, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            clockMs.set(dec15Utc21)
            activeTz.set(utcTz)
            val countBeforeTzChange = DailyStoreSummaryRepository.midnightScheduleCounter.get()
            app.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED))
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            val utcDeadline = System.currentTimeMillis() + 3000L
            while (System.currentTimeMillis() < utcDeadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                val lastReady = synchronized(emitted) { emitted.filterIsInstance<DailyStoreSummaryLoadState.Ready>().lastOrNull() }
                if (DailyStoreSummaryRepository.midnightScheduleCounter.get() > countBeforeTzChange &&
                    lastReady != null && lastReady.salesAmountToman == 23_500_000L
                ) break
                delay(20L)
            }
            val readyInUtc = synchronized(emitted) { emitted.filterIsInstance<DailyStoreSummaryLoadState.Ready>().last() }
            assertEquals(23_500_000L, readyInUtc.salesAmountToman)

            // اکنون تغییر منطقه زمانی به Asia/Tehran (در همان لحظه UTC 21:00، در تهران ۰۰:۳۰ بامداد ۱۶ دسامبر است!)
            val countBeforeTehran = DailyStoreSummaryRepository.midnightScheduleCounter.get()
            activeTz.set(tehranTz)
            app.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED))
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            val tehranDeadline = System.currentTimeMillis() + 3000L
            while (System.currentTimeMillis() < tehranDeadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                val lastReady = synchronized(emitted) { emitted.filterIsInstance<DailyStoreSummaryLoadState.Ready>().lastOrNull() }
                if (DailyStoreSummaryRepository.midnightScheduleCounter.get() > countBeforeTehran &&
                    lastReady != null && lastReady.salesAmountToman == 0L
                ) break
                delay(20L)
            }
            val readyInTehran = synchronized(emitted) { emitted.filterIsInstance<DailyStoreSummaryLoadState.Ready>().last() }
            assertEquals(0L, readyInTehran.salesAmountToman)
            assertTrue(DailyStoreSummaryRepository.midnightScheduleCounter.get() > countBeforeTehran)
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    @Config(qualifiers = "w1024dp-h640dp-xxhdpi")
    fun t18_sheetOpenPausesCollectionAndSheetCloseRefreshesImmediately() {
        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            val landscapeConfig = makeConfig(Configuration.ORIENTATION_LANDSCAPE, 1024, 640, 640)

            composeTestRule.setContent {
                CompositionLocalProvider(LocalConfiguration provides landscapeConfig) {
                    MyApplicationTheme(darkTheme = false) {
                        HomeScreen(viewModel = vm)
                    }
                }
            }

            pumpUntil {
                DailyStoreSummaryRepository.activeCollectorCounter.get() == 1 &&
                    DailyStoreSummaryRepository.refreshInvocationCounter.get() >= 1
            }
            composeTestRule.onNodeWithTag("daily_summary_sales_label", useUnmergedTree = true)
                .assertTextContains("۰ گرم / ۰ تومان", substring = true)

            // باز کردن Sheet روی صفحه اصلی -> Collector باید فوراً متوقف شود
            composeTestRule.runOnIdle { vm.setSellerInvoicesSheetOpen(true) }
            pumpUntil { DailyStoreSummaryRepository.activeCollectorCounter.get() == 0 }
            val queriesWhileSheetOpenStart = DailyStoreSummaryRepository.sqlQueryExecutionCounter.get()

            // ثبت فاکتور جدید هنگام باز بودن Sheet -> نباید هیچ کوئری برای نوار خلاصه اجرا شود
            runBlocking {
                val db = AppDatabase.getInstance(app)
                val item = makeSellItem("SH-1", "انگشتر داخل شیت", 6.0, 10_000_000L, 6_000_000L, 4_200_000L, 0L, 0L, 70_200_000L)
                db.salesInvoiceDao().insertInvoice(makeSellInvoice("INV-SH-1", System.currentTimeMillis(), listOf(item)))
            }
            Thread.sleep(200L)
            composeTestRule.waitForIdle()
            assertEquals(
                "No summary queries should run while a Sheet is open",
                queriesWhileSheetOpenStart,
                DailyStoreSummaryRepository.sqlQueryExecutionCounter.get()
            )

            // بستن Sheet -> Collector باید مجدداً فعال و نوار بلافاصله با عدد جدید به‌روزرسانی شود
            composeTestRule.runOnIdle { vm.setSellerInvoicesSheetOpen(false) }
            pumpUntil {
                DailyStoreSummaryRepository.activeCollectorCounter.get() == 1 &&
                    DailyStoreSummaryRepository.sqlQueryExecutionCounter.get() >= queriesWhileSheetOpenStart + 4 &&
                    runCatching {
                        composeTestRule.onNodeWithTag("daily_summary_sales_label", useUnmergedTree = true)
                            .assertTextContains("۷۰٬۲۰۰٬۰۰۰", substring = true)
                        true
                    }.getOrDefault(false)
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("daily_summary_sales_label", useUnmergedTree = true)
                .assertTextContains("۶ گرم / ۷۰٬۲۰۰٬۰۰۰ تومان", substring = true)
        } finally {
            clearViewModel(vm)
        }
    }

    @Test
    @Config(qualifiers = "w1024dp-h640dp-xxhdpi")
    fun t19_onStopPausesCollectionAndOnStartRefreshesAfterDbChange() {
        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            val landscapeConfig = makeConfig(Configuration.ORIENTATION_LANDSCAPE, 1024, 640, 640)
            val testOwner = object : LifecycleOwner {
                val registry = LifecycleRegistry(this)
                override val lifecycle: Lifecycle get() = registry
            }
            composeTestRule.runOnIdle { testOwner.registry.currentState = Lifecycle.State.RESUMED }

            composeTestRule.setContent {
                CompositionLocalProvider(
                    LocalConfiguration provides landscapeConfig,
                    LocalLifecycleOwner provides testOwner
                ) {
                    MyApplicationTheme(darkTheme = false) {
                        HomeScreen(viewModel = vm)
                    }
                }
            }

            pumpUntil {
                DailyStoreSummaryRepository.activeCollectorCounter.get() == 1 &&
                    DailyStoreSummaryRepository.refreshInvocationCounter.get() >= 1
            }

            // ورود به ON_STOP -> Collector متوقف می‌شود
            composeTestRule.runOnIdle { testOwner.registry.currentState = Lifecycle.State.CREATED }
            pumpUntil { DailyStoreSummaryRepository.activeCollectorCounter.get() == 0 }
            val queriesAtStop = DailyStoreSummaryRepository.sqlQueryExecutionCounter.get()

            // تغییر دیتابیس در پس‌زمینه (ON_STOP) -> صفر کوئری
            runBlocking {
                val db = AppDatabase.getInstance(app)
                val now = System.currentTimeMillis()
                val item = makeSellItem("BG-1", "سرویس پس‌زمینه", 8.0, 10_000_000L, 8_000_000L, 5_600_000L, 0L, 0L, 93_600_000L)
                db.salesInvoiceDao().insertInvoice(makeSellInvoice("INV-BG-1", now, listOf(item)))
                db.chequeDao().insertCheque(
                    ChequeEntity(
                        type = ChequeEntity.TYPE_RECEIVABLE,
                        chequeNumber = "CHQ-BG-1",
                        bankName = "پارسیان",
                        accountHolder = "مشتری",
                        amount = 15_000_000L,
                        issueDateShamsi = "1405/09/01",
                        dueDateShamsi = "1405/09/25",
                        dueTimestamp = now + 86_400_000L,
                        status = ChequeEntity.STATUS_IN_PROGRESS
                    )
                )
            }
            Thread.sleep(200L)
            composeTestRule.waitForIdle()
            assertEquals(queriesAtStop, DailyStoreSummaryRepository.sqlQueryExecutionCounter.get())

            // بازگشت به ON_START -> نوار بلافاصله تازه‌سازی می‌شود
            composeTestRule.runOnIdle { testOwner.registry.currentState = Lifecycle.State.RESUMED }
            pumpUntil {
                DailyStoreSummaryRepository.activeCollectorCounter.get() == 1 &&
                    DailyStoreSummaryRepository.sqlQueryExecutionCounter.get() >= queriesAtStop + 4 &&
                    runCatching {
                        composeTestRule.onNodeWithTag("daily_summary_sales_label", useUnmergedTree = true)
                            .assertTextContains("۹۳٬۶۰۰٬۰۰۰", substring = true)
                        true
                    }.getOrDefault(false)
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("daily_summary_sales_label", useUnmergedTree = true)
                .assertTextContains("۸ گرم / ۹۳٬۶۰۰٬۰۰۰ تومان", substring = true)
            composeTestRule.onNodeWithTag("daily_summary_cheques_label", useUnmergedTree = true)
                .assertTextContains("۱ فقره", substring = true)
        } finally {
            clearViewModel(vm)
        }
    }
}
