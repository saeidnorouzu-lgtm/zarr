package com.example

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.DailyStoreSummaryRepository
import com.example.data.db.GoldItemEntity
import com.example.data.model.CoinType
import com.example.data.model.GoldType
import com.example.ui.components.CALC_INPUT_PORTRAIT_SPACING_DP
import com.example.ui.components.CalcInputAdaptiveGrid
import com.example.ui.components.CalcInputFieldItem
import com.example.ui.components.CalcInputGridLayoutMetrics
import com.example.ui.components.CalcInputGridLayoutProbe
import com.example.ui.components.LocalCalcInputGridLayoutProbe
import com.example.ui.components.computeCalcInputGridColumns
import com.example.ui.components.computeCalcInputMinFieldWidthDp
import com.example.ui.screens.CalculationInputCardSection
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.InvoiceMode
import com.example.ui.viewmodel.StartupState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarPortraitTabletCalcInputGridTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        resetAppState()
    }

    @After
    fun tearDown() {
        resetAppState()
    }

    private fun resetAppDatabaseSingleton() {
        try {
            Thread.sleep(60L)
            val companionField = AppDatabase::class.java.getDeclaredField("INSTANCE")
            companionField.isAccessible = true
            val existing = companionField.get(null) as? AppDatabase
            existing?.close()
            companionField.set(null, null)
        } catch (_: Exception) {
        }
    }

    private fun resetAppState() {
        DailyStoreSummaryRepository.resetDiagnosticCounters()
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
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
        com.example.ui.screens.WelcomePreferences.markWelcomeAsSeen(app)
    }

    private fun waitForViewModelReady(vm: GoldCalculatorViewModel) {
        val deadline = System.currentTimeMillis() + 10_000L
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (vm.startupState.value is StartupState.Ready) return
            Thread.sleep(25L)
        }
        assertTrue("Expected ViewModel StartupState.Ready", vm.startupState.value is StartupState.Ready)
    }

    private fun clearViewModel(vm: GoldCalculatorViewModel) {
        try {
            val store = androidx.lifecycle.ViewModelStore()
            val mapField = androidx.lifecycle.ViewModelStore::class.java.getDeclaredField("map")
            mapField.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            val map = mapField.get(store) as MutableMap<String, androidx.lifecycle.ViewModel>
            map["test_vm"] = vm
            store.clear()
        } catch (_: Exception) {
        }
    }

    private fun makeConfig(
        orientation: Int,
        screenWidthDp: Int,
        screenHeightDp: Int,
        smallestScreenWidthDp: Int,
        fontScale: Float = 1.0f
    ): Configuration {
        return Configuration(app.resources.configuration).apply {
            this.orientation = orientation
            this.screenWidthDp = screenWidthDp
            this.screenHeightDp = screenHeightDp
            this.smallestScreenWidthDp = smallestScreenWidthDp
            this.fontScale = fontScale
        }
    }

    private fun pumpUntil(timeoutMs: Long = 4000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.waitForIdle()
            if (condition()) return
            Thread.sleep(25L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeTestRule.waitForIdle()
        assertTrue("Condition not met within ${timeoutMs}ms", condition())
    }

    @Test
    fun t01_pureColumnSelectionAcrossPhoneTabletLandscapeAndFontScales() {
        // گوشی Portrait (360, 393, 411dp): همیشه ۲ ستون بدون تغییر
        for (phoneUsable in listOf(304f, 337f, 355f, 520f)) {
            for (fs in listOf(1.0f, 1.15f, 1.30f)) {
                assertEquals(
                    "Phone Portrait must stay 2 columns",
                    2,
                    computeCalcInputGridColumns(phoneUsable, isTabletPortrait = false, isLandscapeTablet = false, fontScale = fs)
                )
            }
        }

        // Landscape تبلت: همیشه ۴ ستون بدون تغییر؛ Landscape گوشی: همیشه ۲ ستون بدون تغییر
        for (fs in listOf(1.0f, 1.15f, 1.30f)) {
            assertEquals(4, computeCalcInputGridColumns(450f, isTabletPortrait = false, isLandscapeTablet = true, fontScale = fs))
            assertEquals(4, computeCalcInputGridColumns(700f, isTabletPortrait = false, isLandscapeTablet = true, fontScale = fs))
            assertEquals(2, computeCalcInputGridColumns(520f, isTabletPortrait = false, isLandscapeTablet = false, fontScale = fs))
        }

        // تبلت Portrait با FontScale=1.0: <500dp -> 2، 500..639dp -> 3، >=640dp -> 4
        assertEquals(152.5f, computeCalcInputMinFieldWidthDp(1.0f), 0.01f)
        assertEquals(2, computeCalcInputGridColumns(420f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.0f))
        assertEquals(2, computeCalcInputGridColumns(499.9f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.0f))
        assertEquals(3, computeCalcInputGridColumns(500.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.0f))
        assertEquals(3, computeCalcInputGridColumns(544.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.0f))
        assertEquals(3, computeCalcInputGridColumns(584.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.0f))
        assertEquals(3, computeCalcInputGridColumns(639.9f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.0f))
        assertEquals(4, computeCalcInputGridColumns(640.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.0f))
        assertEquals(4, computeCalcInputGridColumns(664.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.0f))
        assertEquals(4, computeCalcInputGridColumns(744.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.0f))
        assertEquals(4, computeCalcInputGridColumns(968.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.0f))

        // تبلت Portrait با FontScale=1.15 و 1.30: کاهش هوشمند ستون در صورت کمبود فضای خوانا
        assertEquals(3, computeCalcInputGridColumns(544.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.15f))
        assertEquals(3, computeCalcInputGridColumns(664.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.15f))
        assertEquals(4, computeCalcInputGridColumns(744.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.15f))

        assertEquals(2, computeCalcInputGridColumns(544.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.30f))
        assertEquals(3, computeCalcInputGridColumns(584.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.30f))
        assertEquals(3, computeCalcInputGridColumns(664.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.30f))
        assertEquals(3, computeCalcInputGridColumns(744.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.30f))
        assertEquals(4, computeCalcInputGridColumns(844.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.30f))
        assertEquals(4, computeCalcInputGridColumns(968.0f, isTabletPortrait = true, isLandscapeTablet = false, fontScale = 1.30f))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w1024dp-h1280dp-xxhdpi")
    fun t02_realHomeScreenMatrixPhoneAndTabletPortraitAndLandscapeWithFontScales() {
        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            vm.toggleSellerMode(true)
            vm.onGoldTypeSelected(GoldType.GOLD_18K)
            vm.setInvoiceMode(InvoiceMode.SELL)
            vm.onWeightChanged("12.5")
            vm.onWagePercentChanged("12")
            vm.onProfitPercentChanged("7")
            vm.onTaxPercentChanged("10")
            vm.onStoneDeductionChanged("0.25")
            vm.onAccessoriesPriceChanged("1500000")
            vm.onDiscountAmountChanged("500000")
            vm.calculateNow()

            data class ViewportCase(
                val label: String,
                val orientation: Int,
                val widthDp: Int,
                val heightDp: Int,
                val smallestWidthDp: Int,
                val fontScale: Float,
                val expectedColumns: Int,
                val expectedRowSizes: List<Int>,
                val expectedSpacingDp: Float
            )

            val cases = listOf(
                // گوشی Portrait (360, 393, 411dp): حفظ کامل ۲ ستون
                ViewportCase("Phone-P-360dp", Configuration.ORIENTATION_PORTRAIT, 360, 800, 360, 1.0f, 2, listOf(2, 2, 2, 2), 10f),
                ViewportCase("Phone-P-393dp", Configuration.ORIENTATION_PORTRAIT, 393, 851, 393, 1.0f, 2, listOf(2, 2, 2, 2), 10f),
                ViewportCase("Phone-P-411dp", Configuration.ORIENTATION_PORTRAIT, 411, 915, 411, 1.0f, 2, listOf(2, 2, 2, 2), 10f),

                // تبلت Portrait (600, 640, 720, 800, 900, 1024dp) در FontScale=1.0
                ViewportCase("Tablet-P-600dp-FS1.00", Configuration.ORIENTATION_PORTRAIT, 600, 960, 600, 1.0f, 3, listOf(3, 3, 2), 10f),
                ViewportCase("Tablet-P-640dp-FS1.00", Configuration.ORIENTATION_PORTRAIT, 640, 1024, 640, 1.0f, 3, listOf(3, 3, 2), 10f),
                ViewportCase("Tablet-P-720dp-FS1.00", Configuration.ORIENTATION_PORTRAIT, 720, 1120, 720, 1.0f, 4, listOf(4, 4), 10f),
                ViewportCase("Tablet-P-800dp-FS1.00", Configuration.ORIENTATION_PORTRAIT, 800, 1280, 800, 1.0f, 4, listOf(4, 4), 10f),
                ViewportCase("Tablet-P-900dp-FS1.00", Configuration.ORIENTATION_PORTRAIT, 900, 1280, 900, 1.0f, 4, listOf(4, 4), 10f),
                ViewportCase("Tablet-P-1024dp-FS1.00", Configuration.ORIENTATION_PORTRAIT, 1024, 1366, 1024, 1.0f, 4, listOf(4, 4), 10f),

                // تبلت Portrait در FontScale=1.15
                ViewportCase("Tablet-P-600dp-FS1.15", Configuration.ORIENTATION_PORTRAIT, 600, 960, 600, 1.15f, 3, listOf(3, 3, 2), 10f),
                ViewportCase("Tablet-P-720dp-FS1.15", Configuration.ORIENTATION_PORTRAIT, 720, 1120, 720, 1.15f, 3, listOf(3, 3, 2), 10f),
                ViewportCase("Tablet-P-800dp-FS1.15", Configuration.ORIENTATION_PORTRAIT, 800, 1280, 800, 1.15f, 4, listOf(4, 4), 10f),

                // تبلت Portrait در FontScale=1.30
                ViewportCase("Tablet-P-600dp-FS1.30", Configuration.ORIENTATION_PORTRAIT, 600, 960, 600, 1.30f, 2, listOf(2, 2, 2, 2), 10f),
                ViewportCase("Tablet-P-640dp-FS1.30", Configuration.ORIENTATION_PORTRAIT, 640, 1024, 640, 1.30f, 3, listOf(3, 3, 2), 10f),
                ViewportCase("Tablet-P-720dp-FS1.30", Configuration.ORIENTATION_PORTRAIT, 720, 1120, 720, 1.30f, 3, listOf(3, 3, 2), 10f),
                ViewportCase("Tablet-P-800dp-FS1.30", Configuration.ORIENTATION_PORTRAIT, 800, 1280, 800, 1.30f, 3, listOf(3, 3, 2), 10f),
                ViewportCase("Tablet-P-900dp-FS1.30", Configuration.ORIENTATION_PORTRAIT, 900, 1280, 900, 1.30f, 4, listOf(4, 4), 10f),

                // حالت Split-Screen / پنجره باریک روی تبلت Portrait (smallestWidthDp=600 ولی عرض پنجره 480dp -> مفید 424dp < 500dp)
                ViewportCase("Tablet-P-Split480dp", Configuration.ORIENTATION_PORTRAIT, 480, 960, 600, 1.0f, 2, listOf(2, 2, 2, 2), 10f),

                // Landscape گوشی و تبلت: دقیقاً بدون تغییر
                ViewportCase("Phone-L-540dp", Configuration.ORIENTATION_LANDSCAPE, 540, 360, 360, 1.0f, 2, listOf(2, 2, 2, 2), 10f),
                ViewportCase("Tablet-L-1024dp", Configuration.ORIENTATION_LANDSCAPE, 1024, 640, 640, 1.0f, 4, listOf(4, 4), 8f)
            )

            var activeCase by mutableStateOf(cases.first())
            val metricsRef = AtomicReference<CalcInputGridLayoutMetrics?>(null)
            val probe = object : CalcInputGridLayoutProbe {
                override fun onLayoutComputed(metrics: CalcInputGridLayoutMetrics) {
                    metricsRef.set(metrics)
                }
            }

            composeTestRule.setContent {
                val c = activeCase
                val cfg = makeConfig(c.orientation, c.widthDp, c.heightDp, c.smallestWidthDp, c.fontScale)
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalConfiguration provides cfg,
                    LocalDensity provides Density(baseDensity.density, fontScale = c.fontScale),
                    LocalCalcInputGridLayoutProbe provides probe
                ) {
                    Box(modifier = Modifier.width(c.widthDp.dp)) {
                        MyApplicationTheme(darkTheme = false) {
                            HomeScreen(viewModel = vm)
                        }
                    }
                }
            }

            val expectedOrderedSlotIds = listOf(
                "weight",
                "quantity",
                "wage",
                "profit",
                "tax",
                "stone_deduction",
                "accessories",
                "discount"
            )
            val densityPx = app.resources.displayMetrics.density

            println("=== PORTRAIT_TABLET_CALC_INPUT_MATRIX_START ===")
            for (c in cases) {
                composeTestRule.runOnIdle { activeCase = c }
                pumpUntil {
                    val m = metricsRef.get() ?: return@pumpUntil false
                    val isExpectedPortrait = c.orientation == Configuration.ORIENTATION_PORTRAIT
                    val isExpectedTabletP = isExpectedPortrait && c.smallestWidthDp >= 600
                    val isExpectedLandT = !isExpectedPortrait && c.widthDp >= 600
                    m.isTabletPortrait == isExpectedTabletP &&
                        m.isLandscapeTablet == isExpectedLandT &&
                        abs(m.fontScale - c.fontScale) < 0.01f &&
                        m.columnCount == c.expectedColumns &&
                        m.itemCount == 8 &&
                        if (isExpectedPortrait) abs(m.usableWidthDp - (c.widthDp - 56f)) <= 4f else true
                }
                composeTestRule.waitForIdle()

                val m = metricsRef.get()!!
                assertEquals("Case ${c.label}: columnCount mismatch", c.expectedColumns, m.columnCount)
                assertEquals("Case ${c.label}: rowSizes mismatch", c.expectedRowSizes, m.rowSizes)
                assertEquals("Case ${c.label}: spacingDp mismatch", c.expectedSpacingDp, m.spacingDp, 0.01f)

                // در تمام حالات Portrait هیچ Collector/Query از DailyStoreSummary اجرا نشود
                if (c.orientation == Configuration.ORIENTATION_PORTRAIT) {
                    assertEquals(
                        "Case ${c.label}: Portrait must keep 0 DailyStoreSummary collectors",
                        0,
                        DailyStoreSummaryRepository.activeCollectorCounter.get()
                    )
                    assertEquals(
                        "Case ${c.label}: Portrait must execute 0 DailyStoreSummary SQL queries",
                        0,
                        DailyStoreSummaryRepository.sqlQueryExecutionCounter.get()
                    )
                }

                // اندازه‌گیری هندسه واقعی تکست‌باکس‌ها (عرض واقعی، ترتیب RTL، عدم هم‌پوشانی، تقسیم مساوی ردیف آخر)
                val slotRects = expectedOrderedSlotIds.map { id ->
                    id to composeTestRule.onNodeWithTag("calc_input_slot_$id", useUnmergedTree = true)
                        .fetchSemanticsNode().boundsInRoot
                }

                // عدم هم‌پوشانی بین هیچ دو فیلدی در گرید
                for (i in slotRects.indices) {
                    for (j in i + 1 until slotRects.size) {
                        val (idA, rectA) = slotRects[i]
                        val (idB, rectB) = slotRects[j]
                        val horizontalOverlap = minOf(rectA.right, rectB.right) - maxOf(rectA.left, rectB.left)
                        val verticalOverlap = minOf(rectA.bottom, rectB.bottom) - maxOf(rectA.top, rectB.top)
                        assertFalse(
                            "Case ${c.label}: slots $idA and $idB overlap! h=$horizontalOverlap v=$verticalOverlap",
                            horizontalOverlap > 1f && verticalOverlap > 1f
                        )
                    }
                }

                // بررسی ردیف‌بندی، ترتیب RTL و تقسیم مساوی ردیف آخر
                val chunkedSlots = slotRects.chunked(c.expectedColumns)
                chunkedSlots.forEachIndexed { rowIdx, row ->
                    val rowBounds = composeTestRule.onNodeWithTag("calc_input_row_$rowIdx", useUnmergedTree = true)
                        .fetchSemanticsNode().boundsInRoot
                    val expectedItemWidthPx = (rowBounds.width - (row.size - 1) * (c.expectedSpacingDp * densityPx)) / row.size
                    row.forEachIndexed { colIdx, (id, rect) ->
                        // در Portrait تبلت (از جمله ردیف آخر ۳+۳+۲)، عرض فیلدها دقیقاً مساوی است
                        if (c.orientation == Configuration.ORIENTATION_PORTRAIT) {
                            assertTrue(
                                "Case ${c.label} row=$rowIdx slot=$id width=${rect.width} expected≈$expectedItemWidthPx",
                                abs(rect.width - expectedItemWidthPx) <= 3f
                            )
                        }
                        // ترتیب RTL: آیتم اول سمت راست‌تر از آیتم دوم است
                        if (colIdx > 0) {
                            val prevRect = row[colIdx - 1].second
                            assertTrue(
                                "Case ${c.label} row=$rowIdx RTL order broken: prev.left=${prevRect.left} <= curr.right=${rect.right}",
                                prevRect.left >= rect.right - 1f
                            )
                        }
                    }
                }

                // دکمه‌های + و - کنترل تعداد نباید هم‌پوشانی داشته باشند و فضای وسط برای عدد باقی بماند
                val plusBounds = composeTestRule.onNodeWithContentDescription("افزایش تعداد", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                val minusBounds = composeTestRule.onNodeWithContentDescription("کاهش تعداد", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                assertTrue(
                    "Case ${c.label}: quantity + and - buttons overlap or lack center room! plus.left=${plusBounds.left}, minus.right=${minusBounds.right}",
                    plusBounds.left - minusBounds.right >= 24f * densityPx
                )

                val firstRowFieldWidthDp = slotRects.first().second.width / densityPx
                val lastRowFieldWidthDp = slotRects.last().second.width / densityPx
                if (m.isTabletPortrait) {
                    assertTrue(
                        "Case ${c.label}: field width ${firstRowFieldWidthDp}dp is below 150dp readable minimum",
                        firstRowFieldWidthDp >= 150f
                    )
                }

                println(
                    String.format(
                        Locale.US,
                        "CALC_GRID_MATRIX[%s | %dx%ddp | sw=%ddp | fs=%.2f]: usable=%.1fdp cols=%d rows=%s spacing=%.0fdp fieldW=%.1fdp lastRowFieldW=%.1fdp",
                        c.label,
                        c.widthDp,
                        c.heightDp,
                        c.smallestWidthDp,
                        c.fontScale,
                        m.usableWidthDp,
                        m.columnCount,
                        m.rowSizes.toString(),
                        m.spacingDp,
                        firstRowFieldWidthDp,
                        lastRowFieldWidthDp
                    )
                )
            }
            println("=== PORTRAIT_TABLET_CALC_INPUT_MATRIX_END ===")

            // بررسی عدم محاسبه مجدد تعداد ستون‌ها هنگام تغییر وزن/نرخ/اجرت/تخفیف روی عرض ثابت
            composeTestRule.runOnIdle { activeCase = cases.first { it.label == "Tablet-P-800dp-FS1.00" } }
            pumpUntil { metricsRef.get()?.columnCount == 4 && abs((metricsRef.get()?.usableWidthDp ?: 0f) - 744f) <= 4f }
            val computeCountBeforeValueEdits = metricsRef.get()!!.columnComputeCount

            composeTestRule.runOnIdle {
                vm.onWeightChanged("25.75")
                vm.onGoldPriceChanged("11500000")
                vm.onWagePercentChanged("15")
                vm.onProfitPercentChanged("8")
                vm.onDiscountAmountChanged("750000")
                vm.calculateNow()
            }
            composeTestRule.waitForIdle()
            assertEquals(
                "Changing weight/price/wage/profit/discount must NOT recompute grid column count",
                computeCountBeforeValueEdits,
                metricsRef.get()!!.columnComputeCount
            )
        } finally {
            clearViewModel(vm)
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-xxhdpi")
    fun t03_allGoldTypesBuySellSellerUserModesAndActiveFieldCounts1To8() {
        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            val metricsRef = AtomicReference<CalcInputGridLayoutMetrics?>(null)
            val probe = object : CalcInputGridLayoutProbe {
                override fun onLayoutComputed(metrics: CalcInputGridLayoutMetrics) {
                    metricsRef.set(metrics)
                }
            }
            var cardWidthDp by mutableStateOf(800)

            composeTestRule.setContent {
                val cfg = makeConfig(Configuration.ORIENTATION_PORTRAIT, cardWidthDp, 1280, cardWidthDp)
                CompositionLocalProvider(
                    LocalConfiguration provides cfg,
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    LocalCalcInputGridLayoutProbe provides probe
                ) {
                    MyApplicationTheme(darkTheme = false) {
                        Box(
                            modifier = Modifier
                                .width(cardWidthDp.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            CalculationInputCardSection(
                                viewModel = vm,
                                isTabletPortrait = true,
                                isLandscapeTablet = false
                            )
                        }
                    }
                }
            }

            fun verifyMode(
                name: String,
                setup: () -> Unit,
                expectedSlotIds: List<String>,
                forbiddenSlotIds: List<String>
            ) {
                composeTestRule.runOnIdle { setup() }
                pumpUntil {
                    metricsRef.get()?.itemCount == expectedSlotIds.size
                }
                composeTestRule.waitForIdle()
                val m = metricsRef.get()!!
                assertEquals("Mode $name: active field count mismatch", expectedSlotIds.size, m.itemCount)
                for (id in expectedSlotIds) {
                    composeTestRule.onNodeWithTag("calc_input_slot_$id", useUnmergedTree = true).assertIsDisplayed()
                }
                for (id in forbiddenSlotIds) {
                    assertEquals(
                        "Mode $name: hidden field $id must NOT appear",
                        0,
                        composeTestRule.onAllNodesWithTag("calc_input_slot_$id", useUnmergedTree = true)
                            .fetchSemanticsNodes().size
                    )
                }
                // تقسیم مساوی ردیف آخر در Portrait تبلت
                val lastRowIdx = m.rowSizes.lastIndex
                val lastRowIds = expectedSlotIds.takeLast(m.rowSizes.last())
                val lastRowBounds = composeTestRule.onNodeWithTag("calc_input_row_$lastRowIdx", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                val densityPx = app.resources.displayMetrics.density
                val expectedW = (lastRowBounds.width - (lastRowIds.size - 1) * (CALC_INPUT_PORTRAIT_SPACING_DP * densityPx)) / lastRowIds.size
                for (id in lastRowIds) {
                    val rect = composeTestRule.onNodeWithTag("calc_input_slot_$id", useUnmergedTree = true)
                        .fetchSemanticsNode().boundsInRoot
                    assertTrue(
                        "Mode $name: last-row slot $id width=${rect.width} must equally fill row (expected≈$expectedW)",
                        abs(rect.width - expectedW) <= 3f
                    )
                }
            }

            // بررسی در هر دو حالت ۴ ستونی (800dp) و ۳ ستونی (600dp)
            for (width in listOf(800, 600)) {
                composeTestRule.runOnIdle { cardWidthDp = width }
                val expectedCols = if (width == 800) 4 else 3
                pumpUntil { metricsRef.get()?.columnCount == expectedCols }

                // ۱. طلای معمولی (فروش، فروشنده) -> ۸ فیلد
                verifyMode(
                    "GOLD_18K_SELL_SELLER_${width}dp",
                    setup = {
                        vm.toggleSellerMode(true)
                        vm.setInvoiceMode(InvoiceMode.SELL)
                        vm.onGoldTypeSelected(GoldType.GOLD_18K)
                    },
                    expectedSlotIds = listOf("weight", "quantity", "wage", "profit", "tax", "stone_deduction", "accessories", "discount"),
                    forbiddenSlotIds = listOf("unit_weight", "total_weight")
                )

                // ۲. طلای معمولی (خرید) -> بدون ارزش افزوده و تخفیف مشتری (با حفظ اجرت، سود، کسر سنگ، متعلقات)
                verifyMode(
                    "GOLD_18K_BUY_${width}dp",
                    setup = {
                        vm.toggleSellerMode(true)
                        vm.setInvoiceMode(InvoiceMode.BUY)
                        vm.onGoldTypeSelected(GoldType.GOLD_18K)
                    },
                    expectedSlotIds = listOf("weight", "quantity", "wage", "profit", "stone_deduction", "accessories"),
                    forbiddenSlotIds = listOf("tax", "discount", "unit_weight", "total_weight")
                )

                // ۳. طلای بدون اجرت (فروش) -> بدون اجرت و بدون ارزش افزوده
                verifyMode(
                    "GOLD_NO_WAGE_SELL_${width}dp",
                    setup = {
                        vm.toggleSellerMode(true)
                        vm.setInvoiceMode(InvoiceMode.SELL)
                        vm.onGoldTypeSelected(GoldType.GOLD_NO_WAGE)
                    },
                    expectedSlotIds = listOf("weight", "quantity", "profit", "stone_deduction", "accessories", "discount"),
                    forbiddenSlotIds = listOf("wage", "tax", "unit_weight", "total_weight")
                )

                // ۴. طلای آبشده (فروش) -> بدون تعداد و بدون اجرت/مالیات/سنگ/متعلقات
                verifyMode(
                    "GOLD_MELTED_SELL_${width}dp",
                    setup = {
                        vm.toggleSellerMode(true)
                        vm.setInvoiceMode(InvoiceMode.SELL)
                        vm.onGoldTypeSelected(GoldType.GOLD_MELTED)
                    },
                    expectedSlotIds = listOf("weight", "profit", "discount"),
                    forbiddenSlotIds = listOf("quantity", "wage", "tax", "stone_deduction", "accessories")
                )

                // ۵. شمش طلا (فروش) -> وزن واحد، تعداد، وزن کل، اجرت، سود، مالیات، تخفیف
                verifyMode(
                    "GOLD_INGOT_SELL_${width}dp",
                    setup = {
                        vm.toggleSellerMode(true)
                        vm.setInvoiceMode(InvoiceMode.SELL)
                        vm.onGoldTypeSelected(GoldType.GOLD_INGOT)
                    },
                    expectedSlotIds = listOf("unit_weight", "quantity", "total_weight", "wage", "profit", "tax", "discount"),
                    forbiddenSlotIds = listOf("weight", "stone_deduction", "accessories")
                )

                // ۶. سکه استاندارد امامی (فروش) -> بدون وزن گرم
                verifyMode(
                    "COIN_EMAMI_SELL_${width}dp",
                    setup = {
                        vm.toggleSellerMode(true)
                        vm.setInvoiceMode(InvoiceMode.SELL)
                        vm.onGoldTypeSelected(GoldType.COIN)
                        vm.onCoinTypeSelected(CoinType.EMAMI)
                    },
                    expectedSlotIds = listOf("quantity", "profit", "tax", "discount"),
                    forbiddenSlotIds = listOf("weight", "unit_weight", "total_weight", "wage", "stone_deduction", "accessories")
                )

                // ۷. سکه پارسیان (فروش) -> وزن واحد، تعداد، وزن کل، سود، مالیات، تخفیف
                verifyMode(
                    "COIN_PARSIAN_SELL_${width}dp",
                    setup = {
                        vm.toggleSellerMode(true)
                        vm.setInvoiceMode(InvoiceMode.SELL)
                        vm.onGoldTypeSelected(GoldType.COIN)
                        vm.onCoinTypeSelected(CoinType.PARSIAN)
                    },
                    expectedSlotIds = listOf("unit_weight", "quantity", "total_weight", "profit", "tax", "discount"),
                    forbiddenSlotIds = listOf("weight", "wage", "stone_deduction", "accessories")
                )

                // ۸. حالت کاربر عادی (غیرفروشنده) روی سکه امامی خرید -> تعداد، سود، مالیات (بدون تخفیف)
                verifyMode(
                    "COIN_EMAMI_BUY_NORMAL_USER_${width}dp",
                    setup = {
                        vm.toggleSellerMode(false)
                        vm.setInvoiceMode(InvoiceMode.BUY)
                        vm.onGoldTypeSelected(GoldType.COIN)
                        vm.onCoinTypeSelected(CoinType.EMAMI)
                    },
                    expectedSlotIds = listOf("quantity", "profit", "tax"),
                    forbiddenSlotIds = listOf("weight", "wage", "stone_deduction", "accessories", "discount")
                )
            }
        } finally {
            clearViewModel(vm)
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-xxhdpi")
    fun t04_activeItemCountsOneThroughEightEqualLastRowFillInPortraitTablet() {
        var count by mutableStateOf(1)
        var gridWidthDp by mutableStateOf(744) // 4 cols
        val metricsRef = AtomicReference<CalcInputGridLayoutMetrics?>(null)
        val probe = object : CalcInputGridLayoutProbe {
            override fun onLayoutComputed(metrics: CalcInputGridLayoutMetrics) {
                metricsRef.set(metrics)
            }
        }

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalCalcInputGridLayoutProbe provides probe
            ) {
                val items = (1..count).map { idx ->
                    CalcInputFieldItem("f$idx") { mod ->
                        Box(modifier = mod.height(48.dp))
                    }
                }
                Box(modifier = Modifier.width(gridWidthDp.dp)) {
                    CalcInputAdaptiveGrid(
                        items = items,
                        isTabletPortrait = true,
                        isLandscapeTablet = false
                    )
                }
            }
        }

        val densityPx = app.resources.displayMetrics.density
        for ((w, expectedCols) in listOf(544 to 3, 744 to 4)) {
            composeTestRule.runOnIdle { gridWidthDp = w }
            for (n in 1..8) {
                composeTestRule.runOnIdle { count = n }
                pumpUntil {
                    metricsRef.get()?.itemCount == n && metricsRef.get()?.columnCount == expectedCols
                }
                composeTestRule.waitForIdle()
                val m = metricsRef.get()!!
                assertEquals(n, m.rowSizes.sum())
                val lastRowIdx = m.rowSizes.lastIndex
                val lastRowCount = m.rowSizes.last()
                val rowBounds = composeTestRule.onNodeWithTag("calc_input_row_$lastRowIdx", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                val expectedItemW = (rowBounds.width - (lastRowCount - 1) * (CALC_INPUT_PORTRAIT_SPACING_DP * densityPx)) / lastRowCount
                for (idx in (n - lastRowCount + 1)..n) {
                    val slotRect = composeTestRule.onNodeWithTag("calc_input_slot_f$idx", useUnmergedTree = true)
                        .fetchSemanticsNode().boundsInRoot
                    assertTrue(
                        "Width=$w n=$n slot=f$idx width=${slotRect.width} expected≈$expectedItemW",
                        abs(slotRect.width - expectedItemW) <= 2.5f
                    )
                }
            }
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w800dp-h1280dp-xxhdpi")
    fun t05_lightAndDarkThemesAndStateAndCalculationParityAcrossRotationsAndWidths() {
        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            vm.toggleSellerMode(true)
            vm.setInvoiceMode(InvoiceMode.SELL)
            vm.onGoldTypeSelected(GoldType.GOLD_18K)
            vm.onGoldPriceChanged("10500000")
            vm.onWeightChanged("15.25")
            vm.onQuantityInputChanged("2")
            vm.onWagePercentChanged("14")
            vm.onProfitPercentChanged("7")
            vm.onTaxPercentChanged("10")
            vm.onStoneDeductionChanged("0.35")
            vm.onAccessoriesPriceChanged("2400000")
            vm.onDiscountAmountChanged("500000")
            vm.calculateNow()

            val baselineCalc = vm.uiState.value.result
            assertNotNull("Expected valid calculation result", baselineCalc)
            assertTrue("Expected positive finalSellPrice", baselineCalc!!.finalSellPrice > 0L)

            var darkTheme by mutableStateOf(false)
            var orientation by mutableStateOf(Configuration.ORIENTATION_PORTRAIT)
            var widthDp by mutableStateOf(800)
            var heightDp by mutableStateOf(1280)
            var smallestWidthDp by mutableStateOf(800)
            val metricsRef = AtomicReference<CalcInputGridLayoutMetrics?>(null)
            val probe = object : CalcInputGridLayoutProbe {
                override fun onLayoutComputed(metrics: CalcInputGridLayoutMetrics) {
                    metricsRef.set(metrics)
                }
            }

            composeTestRule.setContent {
                val cfg = makeConfig(orientation, widthDp, heightDp, smallestWidthDp)
                CompositionLocalProvider(
                    LocalConfiguration provides cfg,
                    LocalCalcInputGridLayoutProbe provides probe
                ) {
                    Box(modifier = Modifier.width(widthDp.dp)) {
                        MyApplicationTheme(darkTheme = darkTheme) {
                            HomeScreen(viewModel = vm)
                        }
                    }
                }
            }

            // تم روشن و تاریک در Portrait تبلت ۸۰۰dp (۴ ستون) و ۶۰۰dp (۳ ستون)
            for (dark in listOf(false, true)) {
                for ((w, expectedCols) in listOf(800 to 4, 600 to 3)) {
                    composeTestRule.runOnIdle {
                        darkTheme = dark
                        orientation = Configuration.ORIENTATION_PORTRAIT
                        widthDp = w
                        heightDp = 1280
                        smallestWidthDp = w
                    }
                    pumpUntil { metricsRef.get()?.columnCount == expectedCols }
                    composeTestRule.waitForIdle()
                    composeTestRule.onNodeWithTag("calc_input_slot_weight", useUnmergedTree = true).assertIsDisplayed()
                    composeTestRule.onNodeWithTag("calc_input_slot_discount", useUnmergedTree = true).assertIsDisplayed()
                }
            }

            // تغییر به گوشی Portrait و سپس Landscape تبلت و بازگشت به Portrait تبلت
            composeTestRule.runOnIdle {
                orientation = Configuration.ORIENTATION_PORTRAIT
                widthDp = 393
                heightDp = 851
                smallestWidthDp = 393
            }
            pumpUntil { metricsRef.get()?.columnCount == 2 }

            composeTestRule.runOnIdle {
                orientation = Configuration.ORIENTATION_LANDSCAPE
                widthDp = 1024
                heightDp = 640
                smallestWidthDp = 640
            }
            pumpUntil { metricsRef.get()?.isLandscapeTablet == true && metricsRef.get()?.columnCount == 4 }

            composeTestRule.runOnIdle {
                orientation = Configuration.ORIENTATION_PORTRAIT
                widthDp = 800
                heightDp = 1280
                smallestWidthDp = 800
            }
            pumpUntil { metricsRef.get()?.isTabletPortrait == true && metricsRef.get()?.columnCount == 4 }
            composeTestRule.waitForIdle()

            // تمام مقادیر ورودی و نتیجه محاسبات مالی باید بدون کوچک‌ترین تغییر حفظ شده باشند
            val afterState = vm.uiState.value
            assertEquals("15.25", afterState.weightInput)
            assertEquals("2", afterState.quantityInput)
            assertEquals("14", afterState.wagePercentInput)
            assertEquals("7", afterState.profitPercentInput)
            assertEquals("10", afterState.taxPercentInput)
            assertEquals("0.35", afterState.stoneDeductionInput)
            assertEquals("2400000", afterState.accessoriesPriceInput)
            assertEquals("500000", afterState.discountAmountInput)
            assertEquals(baselineCalc, afterState.result)

            // عملکرد واقعی کنترل تعداد (+ و -) روی تبلت Portrait
            composeTestRule.onNodeWithContentDescription("افزایش تعداد", useUnmergedTree = true).performClick()
            composeTestRule.waitForIdle()
            assertEquals("3", vm.uiState.value.quantityInput)
            composeTestRule.onNodeWithContentDescription("کاهش تعداد", useUnmergedTree = true).performClick()
            composeTestRule.waitForIdle()
            assertEquals("2", vm.uiState.value.quantityInput)
        } finally {
            clearViewModel(vm)
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-xxhdpi")
    fun t06_inventoryReadOnlyLocksPackagedSerialAndStockWarningBelowFirstRow() {
        runBlocking {
            val db = AppDatabase.getInstance(app)
            // کالای بسته‌بندی سکه پارسیان (قفل تعداد روی ۱ هنگام اسکن بارکد)
            db.inventoryDao().insertItem(
                GoldItemEntity(
                    barcode = "SER-PAR-101",
                    title = "سکه پارسیان ۱ گرمی",
                    goldType = GoldType.COIN.name,
                    weight = 1.0,
                    carat = 750,
                    netWeight = 1.0,
                    quantity = 3,
                    status = GoldItemEntity.STATUS_AVAILABLE,
                    serialBarcodes = "SER-PAR-101",
                    notes = "PARSIAN"
                )
            )
            // کالای طلای ۱۸ عیار با موجودی محدود ۲ عدد برای تست هشدار کسری موجودی
            db.inventoryDao().insertItem(
                GoldItemEntity(
                    barcode = "GOLD-STK-02",
                    title = "دستبند ۱۸ عیار",
                    goldType = GoldType.GOLD_18K.name,
                    weight = 8.0,
                    carat = 750,
                    netWeight = 8.0,
                    wagePercent = 12.0,
                    profitPercent = 7.0,
                    quantity = 2,
                    status = GoldItemEntity.STATUS_AVAILABLE
                )
            )
        }

        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            vm.toggleSellerMode(true)
            vm.setInvoiceMode(InvoiceMode.SELL)

            var widthDp by mutableStateOf(800)
            val metricsRef = AtomicReference<CalcInputGridLayoutMetrics?>(null)
            val probe = object : CalcInputGridLayoutProbe {
                override fun onLayoutComputed(metrics: CalcInputGridLayoutMetrics) {
                    metricsRef.set(metrics)
                }
            }

            composeTestRule.setContent {
                val cfg = makeConfig(Configuration.ORIENTATION_PORTRAIT, widthDp, 1280, widthDp)
                CompositionLocalProvider(
                    LocalConfiguration provides cfg,
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    LocalCalcInputGridLayoutProbe provides probe
                ) {
                    MyApplicationTheme(darkTheme = false) {
                        Box(
                            modifier = Modifier
                                .width(widthDp.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            CalculationInputCardSection(
                                viewModel = vm,
                                isTabletPortrait = true,
                                isLandscapeTablet = false
                            )
                        }
                    }
                }
            }

            // ۱. اسکن بارکد سریالی پارسیان -> تعداد روی ۱ قفل می‌شود و با کلیک روی + تغییر نمی‌کند
            composeTestRule.runOnIdle { vm.populateFieldsFromBarcode("SER-PAR-101") }
            pumpUntil { vm.uiState.value.scannedBarcode == "SER-PAR-101" }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("تعداد (قفل روی ۱)", useUnmergedTree = true).assertIsDisplayed()
            composeTestRule.onNodeWithContentDescription("افزایش تعداد", useUnmergedTree = true).performClick()
            composeTestRule.waitForIdle()
            assertEquals("1", vm.uiState.value.quantityInput)

            // ۲. اسکن کالای ۱۸ عیار با موجودی ۲ و وارد کردن تعداد ۵ -> هشدار کسری موجودی زیر ردیف اول و تمام‌عرض
            composeTestRule.runOnIdle {
                vm.clearScannedBarcode()
                vm.populateFieldsFromBarcode("GOLD-STK-02")
            }
            pumpUntil { vm.uiState.value.scannedBarcode == "GOLD-STK-02" }
            composeTestRule.runOnIdle {
                vm.onQuantityInputChanged("5")
            }

            for ((w, expectedCols) in listOf(800 to 4, 600 to 3)) {
                composeTestRule.runOnIdle { widthDp = w }
                pumpUntil {
                    metricsRef.get()?.columnCount == expectedCols &&
                        composeTestRule.onAllNodesWithTag("calc_input_stock_warning", useUnmergedTree = true)
                            .fetchSemanticsNodes().isNotEmpty()
                }
                composeTestRule.waitForIdle()

                val row0Bounds = composeTestRule.onNodeWithTag("calc_input_row_0", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                val row1Bounds = composeTestRule.onNodeWithTag("calc_input_row_1", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                val warnBounds = composeTestRule.onNodeWithTag("calc_input_stock_warning", useUnmergedTree = true)
                    .assertIsDisplayed()
                    .fetchSemanticsNode().boundsInRoot

                assertTrue(
                    "Width=$w: stock warning top=${warnBounds.top} must be below row0 bottom=${row0Bounds.bottom}",
                    warnBounds.top >= row0Bounds.bottom - 1f
                )
                assertTrue(
                    "Width=$w: stock warning bottom=${warnBounds.bottom} must be above row1 top=${row1Bounds.top}",
                    warnBounds.bottom <= row1Bounds.top + 1f
                )
                assertTrue(
                    "Width=$w: stock warning width=${warnBounds.width} must span full row width=${row0Bounds.width}",
                    abs(warnBounds.width - row0Bounds.width) <= 4f
                )
                assertNotNull(metricsRef.get())
            }
        } finally {
            clearViewModel(vm)
        }
    }
}
