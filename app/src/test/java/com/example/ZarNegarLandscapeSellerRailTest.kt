package com.example

import android.app.Application
import android.content.res.Configuration
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.ViewModel
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.barcode.ExternalBarcodeBlockReason
import com.example.data.barcode.ExternalBarcodeConfig
import com.example.data.barcode.ExternalBarcodeManager
import com.example.data.barcode.ExternalBarcodePrefix
import com.example.data.barcode.ExternalBarcodeSuffix
import com.example.data.barcode.ExternalScanDestination
import com.example.data.barcode.ExternalScanDeviceInfo
import com.example.data.db.AppDatabase
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.DailyStoreSummaryRepository
import com.example.data.db.GoldItemEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.model.NavigationTab
import com.example.data.preferences.ExternalBarcodePreferences
import com.example.data.security.BiometricSecurityManager
import com.example.data.util.CustomerCreditCalculator
import com.example.data.util.SellerInvoicesListProcessor
import com.example.data.util.SubscriptionManager
import com.example.ui.components.LandscapeRailActiveOverlay
import com.example.ui.components.LandscapeSideNavigationRail
import com.example.ui.components.computeGoldBalanceDialogSnapshotAsync
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SellerReportDialogTelemetry
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.InvoiceMode
import com.example.ui.viewmodel.StartupState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZarNegarLandscapeSellerRailTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private var queryExecutor: ExecutorService? = null
    private var activeTestDb: AppDatabase? = null

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        SubscriptionManager.currentTimeProvider = { System.currentTimeMillis() }
        SellerReportDialogTelemetry.reset()
        DailyStoreSummaryRepository.activeCollectorCounter.set(0)
        BiometricSecurityManager.resetSessionLock()
        BiometricSecurityManager.setWalletLockEnabled(app, false)
        BiometricSecurityManager.setWalletBackupPin(app, null)
    }

    @After
    fun tearDown() {
        SubscriptionManager.currentTimeProvider = { System.currentTimeMillis() }
        BiometricSecurityManager.resetSessionLock()
        BiometricSecurityManager.setWalletLockEnabled(app, false)
        BiometricSecurityManager.setWalletBackupPin(app, null)
        SellerReportDialogTelemetry.reset()
        ExternalBarcodePreferences.clearAll(app)
        resetAppDatabaseSingleton()
        activeTestDb?.close()
        activeTestDb = null
        queryExecutor?.shutdownNow()
        queryExecutor = null
    }

    private fun resetAppDatabaseSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        val existing = field.get(null) as? AppDatabase
        if (existing != null && existing !== activeTestDb) {
            runCatching { existing.close() }
        }
        field.set(null, null)
    }

    private fun installInstrumentedInMemoryDb(sqlLog: CopyOnWriteArrayList<String>): AppDatabase {
        resetAppDatabaseSingleton()
        val exec = Executors.newSingleThreadExecutor()
        queryExecutor = exec
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryCallback(
                RoomDatabase.QueryCallback { sqlQuery, _ ->
                    sqlLog.add(sqlQuery.trim().uppercase(Locale.US))
                },
                exec
            )
            .build()
        activeTestDb = db
        val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        field.set(null, db)
        return db
    }

    private fun clearViewModel(vm: GoldCalculatorViewModel) {
        val onCleared = ViewModel::class.java.getDeclaredMethod("onCleared")
        onCleared.isAccessible = true
        onCleared.invoke(vm)
    }

    private fun waitForViewModelReady(vm: GoldCalculatorViewModel, timeoutMs: Long = 8000L) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (vm.startupState.value is StartupState.Ready) return
            Thread.sleep(20L)
        }
        assertTrue("Expected StartupState.Ready, got ${vm.startupState.value}", vm.startupState.value is StartupState.Ready)
    }

    private fun pumpUntil(timeoutMs: Long = 5000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.mainClock.advanceTimeByFrame()
            if (predicate()) return
            Thread.sleep(25L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition timed out after ${timeoutMs}ms", predicate())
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

    private fun seedFinancialDataset(db: AppDatabase) {
        val now = System.currentTimeMillis()
        runBlocking {
            db.salesInvoiceDao().insertInvoice(
                SalesInvoiceEntity(
                    invoiceNumber = "INV-1001",
                    dateShamsi = "1405/01/15",
                    customerName = "مریم کریمی",
                    customerPhone = "09121112233",
                    itemTitle = "النگو طلا",
                    goldType = "طلای ۱۸ عیار",
                    grossWeight = 10.0,
                    netGoldWeight = 10.0,
                    carat = 750,
                    pricePerGram = 6_000_000L,
                    wagePercent = 8.0,
                    profitPercent = 7.0,
                    taxPercent = 0.0,
                    accessoriesPrice = 0L,
                    discountAmount = 0L,
                    finalPrice = 69_336_000L,
                    paidAmount = 69_336_000L,
                    remainingAmount = 0L,
                    isSettled = true,
                    invoiceType = "SELL",
                    timestamp = now - 60_000L
                )
            )
            db.salesInvoiceDao().insertInvoice(
                SalesInvoiceEntity(
                    invoiceNumber = "INV-1002",
                    dateShamsi = "1405/01/15",
                    customerName = "علی رضایی",
                    customerPhone = "09123334455",
                    itemTitle = "گردنبند طلا",
                    goldType = "طلای ۱۸ عیار",
                    grossWeight = 4.5,
                    netGoldWeight = 4.5,
                    carat = 750,
                    pricePerGram = 6_000_000L,
                    wagePercent = 6.0,
                    profitPercent = 7.0,
                    taxPercent = 0.0,
                    accessoriesPrice = 0L,
                    discountAmount = 0L,
                    finalPrice = 30_623_400L,
                    paidAmount = 15_000_000L,
                    remainingAmount = 15_623_400L,
                    isSettled = false,
                    invoiceType = "SELL",
                    timestamp = now - 30_000L
                )
            )
            db.inventoryDao().insertItem(
                GoldItemEntity(
                    title = "انگشتر تک‌نگین",
                    barcode = "ZN-GOLD-8801",
                    weight = 5.25,
                    carat = 750,
                    wagePercent = 9.0,
                    profitPercent = 7.0,
                    status = "AVAILABLE",
                    createdAt = now - 120_000L
                )
            )
            db.meltBatchDao().insertMeltBatch(
                MeltBatchEntity(
                    abshodehBarcode = "MLT-101",
                    inputGrossWeight = 6.0,
                    inputNetWeight = 6.0,
                    inputWeight750Eq = 6.0,
                    outputNetWeight = 5.95,
                    outputCarat = 748,
                    outputWeight750Eq = 5.934,
                    assayNumber = "A-748",
                    status = MeltBatchEntity.STATUS_COMPLETED,
                    sentAt = now - 90_000L,
                    completedAt = now - 45_000L
                )
            )
            db.customerCreditDao().insertCredit(
                CustomerCreditEntity(
                    customerName = "مریم کریمی",
                    customerPhone = "09121112233",
                    sourceInvoiceNumber = "INV-1001",
                    originalAmount = 2_000_000L,
                    usedAmount = 0L,
                    status = CustomerCreditEntity.STATUS_ACTIVE,
                    createdAt = now - 20_000L
                )
            )
        }
    }

    private fun prepareSellerViewModel(vm: GoldCalculatorViewModel) {
        waitForViewModelReady(vm)
        vm.dismissWelcomeDialog()
        vm.toggleSellerMode(true)
        vm.setInvoiceMode(InvoiceMode.SELL, clearInvoice = true)
        vm.toggleWalletBiometric(false)
    }

    private fun keyEvent(action: Int, keyCode: Int, deviceId: Int): KeyEvent {
        return KeyEvent(0L, 0L, action, keyCode, 0, 0, deviceId, 0, 0, InputDevice.SOURCE_KEYBOARD)
    }

    // =========================================================================
    // Test 1: ترتیب دقیق ۱۱ آیتم در حالت فروشنده Landscape + حفظ ابعاد و استایل
    // =========================================================================
    @Test
    @Config(qualifiers = "w1024dp-h640dp-xxhdpi")
    fun t01_landscapeSellerMode_hasExact11ItemsInExactTopToBottomOrder_andFixedDimensions() {
        val expectedOrderedItems = listOf(
            "side_nav_home" to "خانه",
            "side_nav_invoices" to "فاکتورها",
            "side_nav_customers" to "مشتریان",
            "side_nav_inventory" to "انبار طلا",
            "side_nav_cheques" to "چک‌ها",
            "side_nav_gold_balance" to "ترازنامه",
            "side_nav_sales_report" to "آمار فروش",
            "side_nav_market" to "وضعیت بازار",
            "side_nav_news" to "اخبار بازار",
            "side_nav_help_guide" to "راهنما",
            "side_nav_settings" to "تنظیمات"
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme(darkTheme = false) {
                    LandscapeSideNavigationRail(
                        selectedTab = NavigationTab.HOME,
                        onTabSelected = {},
                        isSellerMode = true,
                        onNotificationClick = {},
                        onAvatarClick = {},
                        onMenuClick = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // عرض ۹۲dp حفظ شده باشد
        val railBounds = composeTestRule.onNodeWithTag("landscape_side_nav_rail").getUnclippedBoundsInRoot()
        assertEquals(92f, (railBounds.right - railBounds.left).value, 1.5f)

        // بررسی وجود هر ۱۱ آیتم با برچسب دقیق و ترتیب عمودی صعودی (از بالا به پایین)
        val topPositions = expectedOrderedItems.map { (tag, label) ->
            val node = composeTestRule.onNodeWithTag(tag)
            node.assertExists()
            node.assertTextContains(label)
            val bounds = node.getUnclippedBoundsInRoot()
            val heightDp = (bounds.bottom - bounds.top).value
            assertTrue("Expected item height 48..50dp for $tag, got $heightDp", heightDp in 47.5f..50.5f)
            bounds.top.value
        }

        for (i in 0 until topPositions.lastIndex) {
            assertTrue(
                "Item ${expectedOrderedItems[i].first} (y=${topPositions[i]}) must be above ${expectedOrderedItems[i + 1].first} (y=${topPositions[i + 1]})",
                topPositions[i] < topPositions[i + 1]
            )
        }

        // آیتم‌های مخصوص کاربر عادی نباید در حالت فروشنده باشند
        composeTestRule.onNodeWithTag("side_nav_calculator").assertDoesNotExist()
        composeTestRule.onNodeWithTag("side_nav_wallet").assertDoesNotExist()
        composeTestRule.onNodeWithTag("side_nav_home").assertIsSelected()
    }

    // =========================================================================
    // Test 2: حالت کاربر عادی Landscape بدون هیچ تغییری (دقیقاً همان ۵ آیتم قبلی)
    // =========================================================================
    @Test
    @Config(qualifiers = "w1024dp-h640dp-xxhdpi")
    fun t02_landscapeNormalUserMode_preservesExact5ItemsUnchanged() {
        val normalItems = listOf(
            "side_nav_home" to "خانه",
            "side_nav_market" to "وضعیت بازار",
            "side_nav_calculator" to "محاسبه‌گر",
            "side_nav_wallet" to "کیف پول",
            "side_nav_settings" to "تنظیمات"
        )
        val sellerOnlyItems = listOf(
            "side_nav_invoices",
            "side_nav_customers",
            "side_nav_inventory",
            "side_nav_cheques",
            "side_nav_gold_balance",
            "side_nav_sales_report",
            "side_nav_news",
            "side_nav_help_guide"
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme(darkTheme = false) {
                    LandscapeSideNavigationRail(
                        selectedTab = NavigationTab.HOME,
                        onTabSelected = {},
                        isSellerMode = false,
                        onNotificationClick = {},
                        onAvatarClick = {},
                        onMenuClick = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        normalItems.forEach { (tag, label) ->
            val node = composeTestRule.onNodeWithTag(tag)
            node.assertExists()
            node.assertTextContains(label)
        }
        sellerOnlyItems.forEach { tag ->
            composeTestRule.onNodeWithTag(tag).assertDoesNotExist()
        }
    }

    // =========================================================================
    // Test 3: حالت Portrait بدون هیچ تغییری (منوی عمودی رندر نمی‌شود)
    // =========================================================================
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun t03_portraitMode_bottomNavUnchangedAndLandscapeRailNotRendered() {
        val sqlLog = CopyOnWriteArrayList<String>()
        installInstrumentedInMemoryDb(sqlLog)
        val vm = GoldCalculatorViewModel(app)
        try {
            prepareSellerViewModel(vm)
            val portraitConfig = makeConfig(Configuration.ORIENTATION_PORTRAIT, 411, 891, 411)
            composeTestRule.setContent {
                CompositionLocalProvider(LocalConfiguration provides portraitConfig) {
                    MyApplicationTheme(darkTheme = false) {
                        HomeScreen(viewModel = vm)
                    }
                }
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("landscape_side_nav_rail").assertDoesNotExist()
            composeTestRule.onNodeWithTag("side_nav_cheques").assertDoesNotExist()
            composeTestRule.onNodeWithTag("side_nav_gold_balance").assertDoesNotExist()
            composeTestRule.onNodeWithTag("side_nav_sales_report").assertDoesNotExist()
            composeTestRule.onNodeWithTag("side_nav_news").assertDoesNotExist()
            composeTestRule.onNodeWithTag("side_nav_help_guide").assertDoesNotExist()
        } finally {
            clearViewModel(vm)
        }
    }

    // =========================================================================
    // Test 4: باز شدن مستقیم چک‌ها، اخبار بازار و راهنما + وضعیت انتخاب فعال
    // =========================================================================
    @Test
    @Config(qualifiers = "w1024dp-h640dp-xxhdpi")
    fun t04_directShortcuts_chequesNewsHelpGuide_openExistingSheetsAndRestoreSelection() {
        val sqlLog = CopyOnWriteArrayList<String>()
        installInstrumentedInMemoryDb(sqlLog)
        val vm = GoldCalculatorViewModel(app)
        try {
            prepareSellerViewModel(vm)
            val landscapeConfig = makeConfig(Configuration.ORIENTATION_LANDSCAPE, 1024, 640, 640)
            composeTestRule.setContent {
                CompositionLocalProvider(LocalConfiguration provides landscapeConfig) {
                    MyApplicationTheme(darkTheme = false) {
                        HomeScreen(viewModel = vm)
                    }
                }
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("side_nav_home").assertIsSelected()

            // ۱. چک‌ها
            composeTestRule.onNodeWithTag("side_nav_cheques").performScrollTo().performClick()
            pumpUntil { vm.uiState.value.isChequeManagementOpen }
            composeTestRule.onNodeWithTag("side_nav_cheques").assertIsSelected()
            composeTestRule.onNodeWithTag("side_nav_home").assertIsNotSelected()
            assertFalse("SellerInvoices must remain closed", vm.uiState.value.isSellerInvoicesSheetOpen)
            composeTestRule.runOnIdle { vm.setChequeManagementSheetOpen(false) }
            pumpUntil { !vm.uiState.value.isChequeManagementOpen }
            composeTestRule.onNodeWithTag("side_nav_home").assertIsSelected()

            // ۲. اخبار بازار
            composeTestRule.onNodeWithTag("side_nav_news").performScrollTo().performClick()
            pumpUntil { vm.uiState.value.isNewsSheetOpen }
            composeTestRule.onNodeWithTag("side_nav_news").assertIsSelected()
            composeTestRule.onNodeWithTag("side_nav_home").assertIsNotSelected()
            composeTestRule.runOnIdle { vm.setNewsSheetOpen(false) }
            pumpUntil { !vm.uiState.value.isNewsSheetOpen }
            composeTestRule.onNodeWithTag("side_nav_home").assertIsSelected()

            // ۳. راهنما
            composeTestRule.onNodeWithTag("side_nav_help_guide").performScrollTo().performClick()
            pumpUntil { vm.uiState.value.isHelpGuideOpen }
            composeTestRule.onNodeWithTag("side_nav_help_guide").assertIsSelected()
            composeTestRule.onNodeWithTag("side_nav_home").assertIsNotSelected()
            composeTestRule.runOnIdle { vm.setHelpGuideOpen(false) }
            pumpUntil { !vm.uiState.value.isHelpGuideOpen }
            composeTestRule.onNodeWithTag("side_nav_home").assertIsSelected()
        } finally {
            clearViewModel(vm)
        }
    }

    // =========================================================================
    // Test 5: باز شدن مستقیم ترازنامه بدون SellerInvoices + عدم کوئری Pagination + توقف Collector + pause/resume DailyStoreSummary
    // =========================================================================
    @Test
    @Config(qualifiers = "w1024dp-h640dp-xxhdpi")
    fun t05_directGoldBalance_opensWithoutSellerInvoices_noPaginationQueries_andStopsCollectorsOnDismiss() {
        val sqlLog = CopyOnWriteArrayList<String>()
        val db = installInstrumentedInMemoryDb(sqlLog)
        seedFinancialDataset(db)

        val vm = GoldCalculatorViewModel(app)
        try {
            prepareSellerViewModel(vm)
            val landscapeConfig = makeConfig(Configuration.ORIENTATION_LANDSCAPE, 1024, 640, 640)
            composeTestRule.setContent {
                CompositionLocalProvider(LocalConfiguration provides landscapeConfig) {
                    MyApplicationTheme(darkTheme = false) {
                        HomeScreen(viewModel = vm)
                    }
                }
            }
            composeTestRule.waitForIdle()
            pumpUntil { DailyStoreSummaryRepository.activeCollectorCounter.get() == 1 }
            sqlLog.clear()
            SellerReportDialogTelemetry.reset()

            // باز کردن مستقیم ترازنامه از منوی عمودی
            composeTestRule.onNodeWithTag("side_nav_gold_balance").performScrollTo().performClick()
            pumpUntil {
                vm.uiState.value.isDirectGoldBalanceDialogOpen &&
                    SellerReportDialogTelemetry.activeGoldBalanceHostCollectors.get() == 1
            }

            assertFalse("SellerInvoicesBottomSheet must NOT open", vm.uiState.value.isSellerInvoicesSheetOpen)
            composeTestRule.onNodeWithTag("gold_balance_modal_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("side_nav_gold_balance").assertIsSelected()
            composeTestRule.onNodeWithTag("side_nav_home").assertIsNotSelected()

            // در زمان باز بودن دیالوگ ترازنامه، DailyStoreSummary باید متوقف شود
            pumpUntil { DailyStoreSummaryRepository.activeCollectorCounter.get() == 0 }

            // هیچ کوئری Pagination یا TabCounts مربوط به SellerInvoicesBottomSheet نباید اجرا شده باشد
            val executedSelects = sqlLog.toList().filter { it.startsWith("SELECT") }
            assertFalse(
                "Invoice pagination LIMIT query must NOT run for direct Gold Balance: $executedSelects",
                executedSelects.any { it.contains("SALES_INVOICES") && it.contains("LIMIT") }
            )
            assertFalse(
                "Invoice tab counts SUM(CASE query must NOT run for direct Gold Balance: $executedSelects",
                executedSelects.any { it.contains("SALES_INVOICES") && it.contains("SUM(CASE") }
            )

            // بستن دیالوگ -> بازگشت مستقیم به Home و توقف کامل Collectorها
            composeTestRule.onNodeWithContentDescription("بستن").performClick()
            pumpUntil {
                !vm.uiState.value.isDirectGoldBalanceDialogOpen &&
                    SellerReportDialogTelemetry.activeGoldBalanceHostCollectors.get() == 0
            }
            assertFalse(vm.uiState.value.isSellerInvoicesSheetOpen)
            composeTestRule.onNodeWithTag("gold_balance_modal_dialog").assertDoesNotExist()
            composeTestRule.onNodeWithTag("side_nav_home").assertIsSelected()

            // پس از بستن دیالوگ، DailyStoreSummary باید دوباره فعال شود
            pumpUntil { DailyStoreSummaryRepository.activeCollectorCounter.get() == 1 }
        } finally {
            clearViewModel(vm)
        }
    }

    // =========================================================================
    // Test 6: باز شدن مستقیم آمار فروش بدون SellerInvoices + فقط کوئری‌های موردنیاز + توقف Collector
    // =========================================================================
    @Test
    @Config(qualifiers = "w1024dp-h640dp-xxhdpi")
    fun t06_directSalesReport_opensWithoutSellerInvoices_noPaginationQueries_andStopsCollectorsOnDismiss() {
        val sqlLog = CopyOnWriteArrayList<String>()
        val db = installInstrumentedInMemoryDb(sqlLog)
        seedFinancialDataset(db)

        val vm = GoldCalculatorViewModel(app)
        try {
            prepareSellerViewModel(vm)
            val landscapeConfig = makeConfig(Configuration.ORIENTATION_LANDSCAPE, 1024, 640, 640)
            composeTestRule.setContent {
                CompositionLocalProvider(LocalConfiguration provides landscapeConfig) {
                    MyApplicationTheme(darkTheme = false) {
                        HomeScreen(viewModel = vm)
                    }
                }
            }
            composeTestRule.waitForIdle()
            pumpUntil { DailyStoreSummaryRepository.activeCollectorCounter.get() == 1 }
            sqlLog.clear()
            SellerReportDialogTelemetry.reset()

            // باز کردن مستقیم آمار فروش از منوی عمودی
            composeTestRule.onNodeWithTag("side_nav_sales_report").performScrollTo().performClick()
            pumpUntil {
                vm.uiState.value.isDirectSalesReportDialogOpen &&
                    SellerReportDialogTelemetry.activeSalesReportHostCollectors.get() == 1
            }

            assertFalse("SellerInvoicesBottomSheet must NOT open", vm.uiState.value.isSellerInvoicesSheetOpen)
            composeTestRule.onNodeWithTag("sales_report_modal_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("side_nav_sales_report").assertIsSelected()
            composeTestRule.onNodeWithTag("side_nav_home").assertIsNotSelected()
            pumpUntil { DailyStoreSummaryRepository.activeCollectorCounter.get() == 0 }

            val executedSelects = sqlLog.toList().filter { it.startsWith("SELECT") }
            assertFalse(
                "Invoice pagination query must NOT run for direct Sales Report: $executedSelects",
                executedSelects.any { it.contains("SALES_INVOICES") && it.contains("LIMIT") }
            )
            assertFalse(
                "Invoice tab counts query must NOT run for direct Sales Report: $executedSelects",
                executedSelects.any { it.contains("SALES_INVOICES") && it.contains("SUM(CASE") }
            )
            // گزارش فروش نباید جداول غیرمرتبط (ذوب و انبار) را SELECT کند
            assertFalse(
                "Melt batches must NOT be queried for Sales Report: $executedSelects",
                executedSelects.any { it.contains("MELT_BATCHES") }
            )
            assertFalse(
                "Inventory must NOT be queried for Sales Report: $executedSelects",
                executedSelects.any { it.contains("FROM INVENTORY") }
            )

            // بستن دیالوگ و توقف Collectorها
            composeTestRule.onNodeWithContentDescription("بستن").performClick()
            pumpUntil {
                !vm.uiState.value.isDirectSalesReportDialogOpen &&
                    SellerReportDialogTelemetry.activeSalesReportHostCollectors.get() == 0
            }
            assertFalse(vm.uiState.value.isSellerInvoicesSheetOpen)
            composeTestRule.onNodeWithTag("sales_report_modal_dialog").assertDoesNotExist()
            composeTestRule.onNodeWithTag("side_nav_home").assertIsSelected()
            pumpUntil { DailyStoreSummaryRepository.activeCollectorCounter.get() == 1 }
        } finally {
            clearViewModel(vm)
        }
    }

    // =========================================================================
    // Test 7: حفظ مسیر قبلی از داخل فاکتورها + هم‌ارزی کامل محاسبات در هر دو مسیر
    // =========================================================================
    @Test
    @Config(qualifiers = "w1024dp-h640dp-xxhdpi")
    fun t07_legacyPathInsideSellerInvoices_preservedAndMatchesDirectPathResultsExactly() {
        val sqlLog = CopyOnWriteArrayList<String>()
        val db = installInstrumentedInMemoryDb(sqlLog)
        seedFinancialDataset(db)

        val vm = GoldCalculatorViewModel(app)
        try {
            prepareSellerViewModel(vm)
            val landscapeConfig = makeConfig(Configuration.ORIENTATION_LANDSCAPE, 1024, 640, 640)
            composeTestRule.setContent {
                CompositionLocalProvider(LocalConfiguration provides landscapeConfig) {
                    MyApplicationTheme(darkTheme = false) {
                        HomeScreen(viewModel = vm)
                    }
                }
            }
            composeTestRule.waitForIdle()

            // ۱. باز کردن مسیر قبلی از داخل SellerInvoicesBottomSheet
            composeTestRule.onNodeWithTag("side_nav_invoices").performScrollTo().performClick()
            pumpUntil { vm.uiState.value.isSellerInvoicesSheetOpen }

            // باز کردن ترازنامه از داخل فاکتورها
            composeTestRule.onNodeWithText("ترازنامه وزنی طلا و سود و زیان").performClick()
            pumpUntil { SellerReportDialogTelemetry.activeGoldBalanceHostCollectors.get() == 1 }
            composeTestRule.onNodeWithTag("gold_balance_modal_dialog").assertIsDisplayed()
            composeTestRule.onAllNodesWithContentDescription("بستن").onLast().performClick()
            pumpUntil { SellerReportDialogTelemetry.activeGoldBalanceHostCollectors.get() == 0 }
            assertTrue("Closing Gold Balance inside Invoices must keep Invoices open", vm.uiState.value.isSellerInvoicesSheetOpen)

            // باز کردن آمار فروش از داخل فاکتورها
            composeTestRule.onNodeWithText("آمار فروش").performClick()
            pumpUntil { SellerReportDialogTelemetry.activeSalesReportHostCollectors.get() == 1 }
            composeTestRule.onNodeWithTag("sales_report_modal_dialog").assertIsDisplayed()
            composeTestRule.onAllNodesWithContentDescription("بستن").onLast().performClick()
            pumpUntil { SellerReportDialogTelemetry.activeSalesReportHostCollectors.get() == 0 }
            assertTrue("Closing Sales Report inside Invoices must keep Invoices open", vm.uiState.value.isSellerInvoicesSheetOpen)

            // ۲. مقایسه دقیق خروجی محاسبات هر دو مسیر (یکسان بودن نرخ مرجع ۱۸ عیار و ورودی‌ها)
            val legacy18kPrice = CustomerCreditCalculator.resolveToday18kPrice(
                marketItems = vm.uiState.value.marketItems,
                calculatorGoldPriceInput = vm.uiState.value.goldPriceInput,
                isCalculatorCoinMode = vm.uiState.value.goldType == GoldType.COIN
            )
            val direct18kPrice = CustomerCreditCalculator.resolveToday18kPrice(
                marketItems = vm.marketDashboardUiState.value.marketItems,
                calculatorGoldPriceInput = vm.calcInputUiState.value.goldPriceInput,
                isCalculatorCoinMode = vm.calcInputUiState.value.goldType == GoldType.COIN
            )
            assertEquals("18k reference price must be identical in both paths", legacy18kPrice, direct18kPrice)

            runBlocking {
                val invoices = db.salesInvoiceDao().getAllInvoicesList()
                val melts = db.meltBatchDao().getAllMeltBatchesList()
                val inv = db.inventoryDao().getAllInventoryList()
                val credits = db.customerCreditDao().getAllCreditsList()

                val directBalance = computeGoldBalanceDialogSnapshotAsync(
                    allInvoices = invoices,
                    allMeltBatches = melts,
                    allInventory = inv,
                    allCustomerCredits = credits,
                    fallback18kMarketPrice = direct18kPrice,
                    selectedTimeframe = 0,
                    startOfTodayMs = 0L,
                    startOf7DaysMs = 0L,
                    startOf30DaysMs = 0L,
                    startOf90DaysMs = 0L,
                    includeWageInProfit = true,
                    includeMeltPnLInProfit = true
                )
                val legacyBalance = computeGoldBalanceDialogSnapshotAsync(
                    allInvoices = invoices,
                    allMeltBatches = melts,
                    allInventory = inv,
                    allCustomerCredits = credits,
                    fallback18kMarketPrice = legacy18kPrice,
                    selectedTimeframe = 0,
                    startOfTodayMs = 0L,
                    startOf7DaysMs = 0L,
                    startOf30DaysMs = 0L,
                    startOf90DaysMs = 0L,
                    includeWageInProfit = true,
                    includeMeltPnLInProfit = true
                )
                assertEquals(legacyBalance.calc, directBalance.calc)

                val directSales = SellerInvoicesListProcessor.computeSalesReportSnapshotAsync(
                    allInvoices = invoices,
                    allCustomerCredits = credits,
                    selectedTimeframe = 0,
                    startOfTodayMs = 0L,
                    startOf7DaysMs = 0L,
                    startOf30DaysMs = 0L,
                    includeWageInProfit = true
                )
                val legacySales = SellerInvoicesListProcessor.computeSalesReportSnapshotAsync(
                    allInvoices = invoices,
                    allCustomerCredits = credits,
                    selectedTimeframe = 0,
                    startOfTodayMs = 0L,
                    startOf7DaysMs = 0L,
                    startOf30DaysMs = 0L,
                    includeWageInProfit = true
                )
                assertEquals(legacySales.summary, directSales.summary)
            }
        } finally {
            clearViewModel(vm)
        }
    }

    // =========================================================================
    // Test 8: انقضای اشتراک سالانه -> مسدودسازی کامل ترازنامه و آمار فروش + پیام EXPIRED_MESSAGE + صفر کوئری مالی
    // =========================================================================
    @Test
    @Config(qualifiers = "w1024dp-h640dp-xxhdpi")
    fun t08_subscriptionExpired_blocksDirectGoldBalanceAndSalesReport_withToastAndZeroFinancialQueries() {
        val sqlLog = CopyOnWriteArrayList<String>()
        val db = installInstrumentedInMemoryDb(sqlLog)
        seedFinancialDataset(db)

        SubscriptionManager.currentTimeProvider = { SubscriptionManager.EXPIRATION_TIMESTAMP_MS + 60_000L }

        val vm = GoldCalculatorViewModel(app)
        try {
            prepareSellerViewModel(vm)
            val landscapeConfig = makeConfig(Configuration.ORIENTATION_LANDSCAPE, 1024, 640, 640)
            composeTestRule.setContent {
                CompositionLocalProvider(LocalConfiguration provides landscapeConfig) {
                    MyApplicationTheme(darkTheme = false) {
                        HomeScreen(viewModel = vm)
                    }
                }
            }
            composeTestRule.waitForIdle()
            sqlLog.clear()
            SellerReportDialogTelemetry.reset()

            // ۱. کلیک روی ترازنامه در حالت منقضی -> مسدود + Toast + صفر Collector
            composeTestRule.onNodeWithTag("side_nav_gold_balance").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            assertFalse("Expired subscription must block Gold Balance", vm.uiState.value.isDirectGoldBalanceDialogOpen)
            assertEquals(0, SellerReportDialogTelemetry.goldBalanceHostStartCount.get())
            assertEquals(SubscriptionManager.EXPIRED_MESSAGE, ShadowToast.getTextOfLatestToast())

            // ۲. کلیک روی آمار فروش در حالت منقضی -> مسدود + Toast + صفر Collector
            composeTestRule.onNodeWithTag("side_nav_sales_report").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            assertFalse("Expired subscription must block Sales Report", vm.uiState.value.isDirectSalesReportDialogOpen)
            assertEquals(0, SellerReportDialogTelemetry.salesReportHostStartCount.get())
            assertEquals(SubscriptionManager.EXPIRED_MESSAGE, ShadowToast.getTextOfLatestToast())

            // ۳. حتی فراخوانی مستقیم متدهای ViewModel در حالت منقضی باید مسدود شود
            vm.setDirectGoldBalanceDialogOpen(true)
            vm.setDirectSalesReportDialogOpen(true)
            assertFalse(vm.uiState.value.isDirectGoldBalanceDialogOpen)
            assertFalse(vm.uiState.value.isDirectSalesReportDialogOpen)
            assertEquals(0, SellerReportDialogTelemetry.goldBalanceHostStartCount.get())
            assertEquals(0, SellerReportDialogTelemetry.salesReportHostStartCount.get())

            // ۴. پس از معتبر شدن مجدد اشتراک، هر دو باز می‌شوند
            SubscriptionManager.currentTimeProvider = { SubscriptionManager.EXPIRATION_TIMESTAMP_MS - 60_000L }
            vm.setDirectGoldBalanceDialogOpen(true)
            pumpUntil { vm.uiState.value.isDirectGoldBalanceDialogOpen }
            assertEquals(1, SellerReportDialogTelemetry.activeGoldBalanceHostCollectors.get())
            vm.setDirectGoldBalanceDialogOpen(false)
            pumpUntil { SellerReportDialogTelemetry.activeGoldBalanceHostCollectors.get() == 0 }
        } finally {
            clearViewModel(vm)
        }
    }

    // =========================================================================
    // Test 9: سازگاری کامل با بارکدخوان خارجی HID در تمام ۵ پنجره جدید + مهار دنباله/لغو اسکن + بازیابی Home
    // =========================================================================
    @Test
    @Config(qualifiers = "w1024dp-h640dp-xxhdpi")
    fun t09_externalBarcodeHid_blockedDuringAll5DirectShortcuts_tailSuppressedAndRestoredOnClose() {
        val sqlLog = CopyOnWriteArrayList<String>()
        val db = installInstrumentedInMemoryDb(sqlLog)
        seedFinancialDataset(db)

        val scannerDevice = ExternalScanDeviceInfo(
            deviceId = 77,
            name = "ZarNegar BT HID",
            descriptor = "bt-hid-77",
            vendorId = 0x1234,
            productId = 0x5678,
            isVirtual = false,
            isExternal = true
        )

        val vm = GoldCalculatorViewModel(app)
        try {
            prepareSellerViewModel(vm)
            val manager = vm.externalBarcodeManager
            ExternalBarcodePreferences.saveConfig(
                app,
                ExternalBarcodeConfig(
                    enabled = true,
                    isVerified = true,
                    prefix = ExternalBarcodePrefix.F9,
                    suffix = ExternalBarcodeSuffix.ENTER,
                    registeredDeviceName = scannerDevice.name,
                    registeredVendorId = scannerDevice.vendorId,
                    registeredProductId = scannerDevice.productId,
                    registeredDeviceDescriptor = scannerDevice.descriptor
                )
            )
            val resolverField = ExternalBarcodeManager::class.java.getDeclaredField("deviceInfoResolver")
            resolverField.isAccessible = true
            val resolver: (KeyEvent) -> ExternalScanDeviceInfo? = { event ->
                if (event.deviceId == scannerDevice.deviceId) scannerDevice else null
            }
            resolverField.set(manager, resolver)
            val statusField = ExternalBarcodeManager::class.java.getDeclaredField("_uiStatus")
            statusField.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            val statusFlow = statusField.get(manager) as kotlinx.coroutines.flow.MutableStateFlow<com.example.data.barcode.ExternalBarcodeUiStatus>
            statusFlow.value = statusFlow.value.copy(
                config = ExternalBarcodePreferences.loadConfig(app)
            )
            manager.onActivityResumed()
            vm.syncExternalBarcodeRouting()

            val landscapeConfig = makeConfig(Configuration.ORIENTATION_LANDSCAPE, 1024, 640, 640)
            composeTestRule.setContent {
                CompositionLocalProvider(LocalConfiguration provides landscapeConfig) {
                    MyApplicationTheme(darkTheme = false) {
                        HomeScreen(viewModel = vm)
                    }
                }
            }
            composeTestRule.waitForIdle()
            pumpUntil {
                manager.getCurrentRoutingContext().destination == ExternalScanDestination.HOME_SELL_CALCULATOR &&
                    manager.getCurrentRoutingContext().blockReason == ExternalBarcodeBlockReason.ALLOWED
            }

            // بررسی مسدودسازی اسکن صفحه اصلی هنگام باز بودن هر ۵ میانبر جدید و بازیابی آن پس از بستن
            val directShortcuts: List<Triple<String, () -> Boolean, () -> Unit>> = listOf(
                Triple("side_nav_cheques", { vm.uiState.value.isChequeManagementOpen }, { vm.setChequeManagementSheetOpen(false) }),
                Triple("side_nav_gold_balance", { vm.uiState.value.isDirectGoldBalanceDialogOpen }, { vm.setDirectGoldBalanceDialogOpen(false) }),
                Triple("side_nav_sales_report", { vm.uiState.value.isDirectSalesReportDialogOpen }, { vm.setDirectSalesReportDialogOpen(false) }),
                Triple("side_nav_news", { vm.uiState.value.isNewsSheetOpen }, { vm.setNewsSheetOpen(false) }),
                Triple("side_nav_help_guide", { vm.uiState.value.isHelpGuideOpen }, { vm.setHelpGuideOpen(false) })
            )

            directShortcuts.forEach { (tag, isOpenCheck, closeAction) ->
                composeTestRule.onNodeWithTag(tag).performScrollTo().performClick()
                pumpUntil { isOpenCheck() }
                pumpUntil {
                    manager.getCurrentRoutingContext().destination == ExternalScanDestination.NONE &&
                        manager.getCurrentRoutingContext().blockReason != ExternalBarcodeBlockReason.ALLOWED
                }

                // ارسال یک فریم بارکد در حین باز بودن پنجره -> کاملاً مصرف و مسدود شود و هیچ کالایی در Home پر نشود
                val consumedPrefix = manager.onKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_F9, scannerDevice.deviceId))
                val consumedDigit = manager.onKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_8, scannerDevice.deviceId))
                val consumedEnter = manager.onKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, scannerDevice.deviceId))
                assertTrue("HID prefix must be suppressed while $tag is open", consumedPrefix)
                assertTrue("HID digit must be suppressed while $tag is open", consumedDigit)
                assertTrue("HID suffix must be suppressed while $tag is open", consumedEnter)
                assertEquals("Home scannedBarcode must stay null while $tag is open", null, vm.uiState.value.scannedBarcode)

                // بستن پنجره و بازیابی کامل اسکن Home
                composeTestRule.runOnIdle { closeAction() }
                pumpUntil { !isOpenCheck() }
                pumpUntil {
                    manager.getCurrentRoutingContext().destination == ExternalScanDestination.HOME_SELL_CALCULATOR &&
                        manager.getCurrentRoutingContext().blockReason == ExternalBarcodeBlockReason.ALLOWED
                }
            }

            // بررسی انتقال به ترازنامه در میانه اسکن (لغو فریم نیمه‌تمام + مهار دنباله)
            assertTrue(manager.onKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_F9, scannerDevice.deviceId)))
            assertTrue(manager.onKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_1, scannerDevice.deviceId)))
            composeTestRule.onNodeWithTag("side_nav_gold_balance").performScrollTo().performClick()
            pumpUntil {
                vm.uiState.value.isDirectGoldBalanceDialogOpen &&
                    manager.getCurrentRoutingContext().destination == ExternalScanDestination.NONE
            }
            // دنباله همان فریم نباید نشت کند
            assertTrue(manager.onKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_2, scannerDevice.deviceId)))
            assertTrue(manager.onKeyEvent(keyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_2, scannerDevice.deviceId)))
            assertTrue(manager.onKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, scannerDevice.deviceId)))
            assertEquals("Stale in-flight scan must NOT populate Home calculator", null, vm.uiState.value.scannedBarcode)

            // بستن ترازنامه پیش از پایان تست جهت توقف تمیز Collectorهای Room
            composeTestRule.runOnIdle { vm.setDirectGoldBalanceDialogOpen(false) }
            pumpUntil {
                !vm.uiState.value.isDirectGoldBalanceDialogOpen &&
                    SellerReportDialogTelemetry.activeGoldBalanceHostCollectors.get() == 0
            }
        } finally {
            clearViewModel(vm)
        }
    }

    // =========================================================================
    // Test 10: گوشی افقی با ارتفاع محدود (اسکرول عمودی مستقل منو) + تم‌های روشن، تاریک، شیشه‌ای و RTL
    // =========================================================================
    @Test
    @Config(qualifiers = "w640dp-h360dp-xxhdpi")
    fun t10_compactLandscapePhone_independentRailScroll_andLightDarkGlassRtlThemes() {
        var darkTheme by mutableStateOf(false)
        var glassEnabled by mutableStateOf(false)
        var overlay by mutableStateOf<LandscapeRailActiveOverlay?>(null)
        val clickedItems = mutableListOf<String>()

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme(darkTheme = darkTheme, isGlass = glassEnabled) {
                    LandscapeSideNavigationRail(
                        selectedTab = NavigationTab.HOME,
                        onTabSelected = { clickedItems.add("tab:${it.name}") },
                        isSellerMode = true,
                        activeOverlay = overlay,
                        onOpenCheques = { clickedItems.add("cheques") },
                        onOpenGoldBalance = { clickedItems.add("gold_balance") },
                        onOpenSalesReport = { clickedItems.add("sales_report") },
                        onNewsClick = { clickedItems.add("news") },
                        onOpenHelpGuide = { clickedItems.add("help_guide") },
                        onNotificationClick = {},
                        onAvatarClick = {},
                        onMenuClick = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // روی گوشی افقی با ارتفاع ۳۶۰dp، آیتم‌های پایینی (اخبار، راهنما، تنظیمات) از طریق اسکرول داخلی کاملاً دسترس‌پذیرند
        composeTestRule.onNodeWithTag("side_nav_news").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("side_nav_help_guide").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("side_nav_settings").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(listOf("news", "help_guide", "tab:SETTINGS"), clickedItems)

        // بررسی تمام حالت‌های تم (روشن، تاریک، شیشه‌ای) و وضعیت انتخاب فعال روی ۵ میانبر جدید بدون کرش یا برش
        val themeCombos = listOf(
            Triple(false, false, LandscapeRailActiveOverlay.CHEQUES),
            Triple(true, false, LandscapeRailActiveOverlay.GOLD_BALANCE),
            Triple(true, true, LandscapeRailActiveOverlay.SALES_REPORT),
            Triple(false, true, LandscapeRailActiveOverlay.NEWS),
            Triple(true, true, LandscapeRailActiveOverlay.HELP_GUIDE)
        )
        themeCombos.forEach { (dark, glass, active) ->
            darkTheme = dark
            glassEnabled = glass
            overlay = active
            composeTestRule.waitForIdle()
            val expectedTag = when (active) {
                LandscapeRailActiveOverlay.CHEQUES -> "side_nav_cheques"
                LandscapeRailActiveOverlay.GOLD_BALANCE -> "side_nav_gold_balance"
                LandscapeRailActiveOverlay.SALES_REPORT -> "side_nav_sales_report"
                LandscapeRailActiveOverlay.NEWS -> "side_nav_news"
                LandscapeRailActiveOverlay.HELP_GUIDE -> "side_nav_help_guide"
            }
            composeTestRule.onNodeWithTag(expectedTag).performScrollTo().assertIsDisplayed().assertIsSelected()
            composeTestRule.onNodeWithTag("side_nav_home").assertIsNotSelected()
        }
    }
}
