package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.barcode.ExternalBarcodeBlockReason
import com.example.data.barcode.ExternalBarcodeConfig
import com.example.data.barcode.ExternalBarcodeManager
import com.example.data.barcode.ExternalBarcodePrefix
import com.example.data.barcode.ExternalBarcodeRoutingContext
import com.example.data.barcode.ExternalBarcodeScanEvent
import com.example.data.barcode.ExternalBarcodeSuffix
import com.example.data.barcode.ExternalScanDestination
import com.example.data.db.AppDatabase
import com.example.data.db.DatabaseTargetedQueries
import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryLookupResult
import com.example.data.preferences.ExternalBarcodePreferences
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.InvoiceMode
import com.example.ui.viewmodel.StartupState
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * بنچمارک واقعی عملکرد بارکدخوان خارجی HID روی دیتاست‌های Light (100)، Medium (1,000) و Heavy (10,000):
 * - زمان پردازش KeyEvent (میانگین و P95)
 * - زمان دریافت بارکد کامل تا شروع جستجو
 * - زمان جستجوی کالا در دیتابیس و تعداد کوئری‌های هر اسکن در برابر Idle (0 کوئری)
 * - زمان تکمیل State مربوط به مشخصات کالا
 * - مصرف حافظه پس از ۱۰۰، ۵۰۰ و ۱۰۰۰ اسکن شبیه‌سازی‌شده
 * - تعداد Jobهای فعال قبل و بعد از تست
 * - تعداد Recompositionهای مرتبط و نامرتبط در HomeScreen
 * - تأثیر بر زمان Startup
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarExternalBarcodeBenchmarkTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        clearAllPrefs()
    }

    @After
    fun tearDown() {
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        clearAllPrefs()
    }

    private fun clearAllPrefs() {
        ExternalBarcodePreferences.clearAll(app)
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
            Thread.sleep(60L)
            val companionField = AppDatabase::class.java.getDeclaredField("INSTANCE")
            companionField.isAccessible = true
            val existing = companionField.get(null) as? AppDatabase
            existing?.close()
            companionField.set(null, null)
        } catch (_: Exception) {
        }
    }

    private fun clearViewModel(vm: GoldCalculatorViewModel) {
        try {
            val store = androidx.lifecycle.ViewModelStore()
            val mapField = androidx.lifecycle.ViewModelStore::class.java.getDeclaredField("map")
            mapField.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            val map = mapField.get(store) as MutableMap<String, androidx.lifecycle.ViewModel>
            map["ext_bc_bench"] = vm
            store.clear()
        } catch (_: Throwable) {
        }
    }

    private fun forceGcAndUsedHeapMb(): Double {
        System.gc()
        Thread.sleep(30L)
        System.gc()
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)
    }

    private fun waitForViewModelReady(vm: GoldCalculatorViewModel, timeoutMs: Long = 6000L) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val s = vm.startupState.value
            if (s is StartupState.Ready || s is StartupState.DowngradeBlocked || s is StartupState.Error) {
                return
            }
            Thread.sleep(5L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun countActiveViewModelJobs(vm: GoldCalculatorViewModel): Int {
        val rootJob = vm.viewModelScope.coroutineContext[Job] ?: return 0
        return rootJob.children.count { it.isActive }
    }

    private fun seedInventoryItems(db: AppDatabase, count: Int) {
        val sqlite = db.openHelper.writableDatabase
        sqlite.beginTransaction()
        try {
            val stmt = sqlite.compileStatement(
                """
                INSERT INTO inventory (
                    id, parentId, barcode, title, goldType, weight, carat, stoneWeight, netWeight,
                    wagePercent, wageAmount, purchasePricePerGram, status, createdAt, soldTimestamp,
                    soldInvoiceNumber, notes, imageUri, profitPercent, quantity, accessories, location,
                    meltingFee, burnedExpense, assayNumber, isActive, serialBarcodes, soldSerialBarcodes
                ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """.trimIndent()
            )
            val now = System.currentTimeMillis()
            for (i in 1..count) {
                val bc = String.format(Locale.US, "RG%05d", i)
                stmt.clearBindings()
                stmt.bindLong(1, i.toLong())
                stmt.bindLong(2, 0L)
                stmt.bindString(3, bc)
                stmt.bindString(4, "انگشتر نمونه $i")
                stmt.bindString(5, "GOLD_18K")
                stmt.bindDouble(6, 3.5 + (i % 10) * 0.25)
                stmt.bindLong(7, 750L)
                stmt.bindDouble(8, 0.0)
                stmt.bindDouble(9, 3.5 + (i % 10) * 0.25)
                stmt.bindDouble(10, 12.0)
                stmt.bindLong(11, 0L)
                stmt.bindLong(12, 0L)
                stmt.bindString(13, GoldItemEntity.STATUS_AVAILABLE)
                stmt.bindLong(14, now - i * 1000L)
                stmt.bindLong(15, 0L)
                stmt.bindString(16, "")
                stmt.bindString(17, "")
                stmt.bindString(18, "")
                stmt.bindDouble(19, 7.0)
                stmt.bindLong(20, 1L)
                stmt.bindString(21, "")
                stmt.bindString(22, GoldItemEntity.LOCATION_SHOWCASE)
                stmt.bindLong(23, 0L)
                stmt.bindLong(24, 0L)
                stmt.bindString(25, "")
                stmt.bindLong(26, 1L)
                stmt.bindString(27, "")
                stmt.bindString(28, "")
                stmt.executeInsert()
            }
            sqlite.setTransactionSuccessful()
        } finally {
            sqlite.endTransaction()
        }
    }

    private fun dispatchScan(manager: ExternalBarcodeManager, clock: AtomicLong, barcode: String): Long {
        val startNs = System.nanoTime()
        manager.onKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, ExternalBarcodePrefix.F9.keyCode, 0, 0, 42, 0))
        manager.onKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_UP, ExternalBarcodePrefix.F9.keyCode, 0, 0, 42, 0))
        clock.addAndGet(4L)
        for (ch in barcode) {
            val (code, meta) = when (ch) {
                in '0'..'9' -> (KeyEvent.KEYCODE_0 + (ch - '0')) to 0
                in 'A'..'Z' -> (KeyEvent.KEYCODE_A + (ch - 'A')) to KeyEvent.META_SHIFT_ON
                '-' -> KeyEvent.KEYCODE_MINUS to 0
                else -> KeyEvent.KEYCODE_0 to 0
            }
            manager.onKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, code, 0, meta, 42, 0))
            manager.onKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_UP, code, 0, meta, 42, 0))
            clock.addAndGet(4L)
        }
        manager.onKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 0, 0, 42, 0))
        manager.onKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER, 0, 0, 42, 0))
        return System.nanoTime() - startNs
    }

    @Test
    fun b01_benchmarkKeyEventLookupQueriesMemoryAndDatasets() {
        val clock = AtomicLong(1_000L)
        var lastCallbackNs = 0L
        var acceptedCount = 0

        ExternalBarcodePreferences.saveConfig(
            app,
            ExternalBarcodeConfig(
                enabled = true,
                isVerified = true,
                prefix = ExternalBarcodePrefix.F9,
                suffix = ExternalBarcodeSuffix.ENTER,
                requireRegisteredDevice = false
            )
        )

        val manager = ExternalBarcodeManager(
            appContext = app,
            elapsedRealtimeProvider = { clock.get() },
            onValidScan = {
                lastCallbackNs = System.nanoTime()
                acceptedCount++
            }
        ).apply {
            start()
            updateRoutingContext(
                ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.HOME_SELL_CALCULATOR,
                    blockReason = ExternalBarcodeBlockReason.ALLOWED,
                    isSensitiveContext = false
                )
            )
        }

        // ۱. اندازه‌گیری زمان KeyEvent و مصرف حافظه در ۱۰۰، ۵۰۰ و ۱۰۰۰ اسکن شبیه‌سازی‌شده
        val keyLatenciesNs = LongArray(1000)
        val scanToCallbackNs = LongArray(1000)
        val memBaselineMb = forceGcAndUsedHeapMb()
        var memAfter100Mb = 0.0
        var memAfter500Mb = 0.0

        for (i in 1..1000) {
            val code = String.format(Locale.US, "RG%05d", i)
            val t0 = System.nanoTime()
            val totalScanNs = dispatchScan(manager, clock, code)
            scanToCallbackNs[i - 1] = (lastCallbackNs - t0).coerceAtLeast(0L)
            keyLatenciesNs[i - 1] = totalScanNs / ((code.length + 2) * 2)
            clock.addAndGet(250L)
            if (i == 100) memAfter100Mb = forceGcAndUsedHeapMb()
            if (i == 500) memAfter500Mb = forceGcAndUsedHeapMb()
        }
        val memAfter1000Mb = forceGcAndUsedHeapMb()
        assertEquals(1000, acceptedCount)

        keyLatenciesNs.sort()
        scanToCallbackNs.sort()
        val avgKeyUs = keyLatenciesNs.average() / 1_000.0
        val p95KeyUs = keyLatenciesNs[(keyLatenciesNs.size * 0.95).toInt()] / 1_000.0
        val avgFrameToLookupUs = scanToCallbackNs.average() / 1_000.0
        val p95FrameToLookupUs = scanToCallbackNs[(scanToCallbackNs.size * 0.95).toInt()] / 1_000.0

        println(
            String.format(
                Locale.US,
                "EXT_BC_BENCH_KEYEVENT: avgKeyUs=%.2f p95KeyUs=%.2f avgFrameToLookupStartUs=%.2f p95FrameToLookupStartUs=%.2f",
                avgKeyUs, p95KeyUs, avgFrameToLookupUs, p95FrameToLookupUs
            )
        )
        println(
            String.format(
                Locale.US,
                "EXT_BC_BENCH_MEMORY: baseMb=%.2f after100Mb=%.2f after500Mb=%.2f after1000Mb=%.2f delta1000Mb=%.2f",
                memBaselineMb, memAfter100Mb, memAfter500Mb, memAfter1000Mb, memAfter1000Mb - memBaselineMb
            )
        )

        // ۲. اندازه‌گیری جستجوی دیتابیس و تعداد دقیق SQLite Query روی دیتاست‌های Light (100)، Medium (1,000) و Heavy (10,000)
        val datasets = listOf("Light" to 100, "Medium" to 1_000, "Heavy" to 10_000)
        val queryExecutor = Executors.newSingleThreadExecutor()
        try {
            for ((label, itemCount) in datasets) {
                val queryCount = AtomicInteger(0)
                val fullScanDetected = AtomicInteger(0)
                val testDb = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
                    .allowMainThreadQueries()
                    .setQueryCallback(
                        RoomDatabase.QueryCallback { sql, _ ->
                            val upper = sql.trim().uppercase(Locale.US)
                            if (upper.startsWith("SELECT")) {
                                queryCount.incrementAndGet()
                                if (upper.contains("FROM INVENTORY") && !upper.contains("WHERE")) {
                                    fullScanDetected.incrementAndGet()
                                }
                            }
                        },
                        queryExecutor
                    )
                    .build()

                try {
                    seedInventoryItems(testDb, itemCount)
                    queryExecutor.submit {}.get()
                    queryCount.set(0)
                    fullScanDetected.set(0)

                    // Idle: هیچ کوئری دیتابیسی نباید اجرا شود
                    Thread.sleep(60L)
                    queryExecutor.submit {}.get()
                    val idleQueries = queryCount.get()
                    assertEquals("Idle queries must be 0", 0, idleQueries)

                    // ۱۰ جستجوی هدفمند در نقاط میانی و انتهایی دیتاست
                    val lookupSamplesMs = mutableListOf<Double>()
                    val targetBarcodes = listOf(
                        String.format(Locale.US, "RG%05d", 1),
                        String.format(Locale.US, "RG%05d", itemCount / 2),
                        String.format(Locale.US, "RG%05d", itemCount - 1),
                        String.format(Locale.US, "RG%05d", itemCount),
                        String.format(Locale.US, "RG%05d", (itemCount * 3) / 4)
                    )
                    var queriesForOneScan = 0
                    runBlocking {
                        for ((idx, bc) in targetBarcodes.withIndex()) {
                            queryExecutor.submit {}.get()
                            val qBefore = queryCount.get()
                            val t0 = System.nanoTime()
                            val res = DatabaseTargetedQueries.resolveInventoryByBarcodeOrSerialStrict(
                                testDb.inventoryDao(),
                                bc
                            )
                            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
                            queryExecutor.submit {}.get()
                            val qDelta = queryCount.get() - qBefore
                            if (idx == 0) queriesForOneScan = qDelta
                            assertTrue(res is InventoryLookupResult.Found)
                            lookupSamplesMs.add(elapsedMs)
                        }
                    }

                    assertEquals("No SELECT * full table scan allowed", 0, fullScanDetected.get())
                    val avgLookupMs = lookupSamplesMs.average()
                    val maxLookupMs = lookupSamplesMs.maxOrNull() ?: 0.0
                    println(
                        String.format(
                            Locale.US,
                            "EXT_BC_BENCH_DB_%s: items=%d avgLookupMs=%.3f maxLookupMs=%.3f queriesPerScan=%d idleQueries=%d fullScans=%d",
                            label, itemCount, avgLookupMs, maxLookupMs, queriesForOneScan, idleQueries, fullScanDetected.get()
                        )
                    )
                } finally {
                    testDb.close()
                }
            }
        } finally {
            queryExecutor.shutdownNow()
            manager.release()
        }
    }

    @Test
    fun b02_benchmarkStatePopulationJobsRecompositionAndStartupImpact() {
        // ۱. مقایسه منصفانه Startup در شرایط کاملاً یکسان (گرم در برابر گرم، پس از یک Warmup مشترک JVM/Room)
        ExternalBarcodePreferences.saveConfig(app, ExternalBarcodeConfig(enabled = false, isVerified = false))
        val warmupVm = GoldCalculatorViewModel(app)
        waitForViewModelReady(warmupVm)
        clearViewModel(warmupVm)
        resetAppDatabaseSingleton()

        val offSamples = mutableListOf<Double>()
        repeat(3) {
            ExternalBarcodePreferences.saveConfig(app, ExternalBarcodeConfig(enabled = false, isVerified = false))
            val tStart = System.nanoTime()
            val vmOff = GoldCalculatorViewModel(app)
            waitForViewModelReady(vmOff)
            offSamples.add((System.nanoTime() - tStart) / 1_000_000.0)
            clearViewModel(vmOff)
            resetAppDatabaseSingleton()
        }
        val startupOffMs = offSamples.average()

        val onSamples = mutableListOf<Double>()
        var vmOnRef: GoldCalculatorViewModel? = null
        repeat(3) { idx ->
            ExternalBarcodePreferences.saveConfig(
                app,
                ExternalBarcodeConfig(enabled = true, isVerified = true)
            )
            val tStart = System.nanoTime()
            val vmCandidate = GoldCalculatorViewModel(app)
            waitForViewModelReady(vmCandidate)
            onSamples.add((System.nanoTime() - tStart) / 1_000_000.0)
            if (idx < 2) {
                clearViewModel(vmCandidate)
                resetAppDatabaseSingleton()
            } else {
                vmOnRef = vmCandidate
            }
        }
        val startupOnMs = onSamples.average()
        val vmOn = vmOnRef!!

        try {
            val db = AppDatabase.getInstance(app)
            runBlocking {
                db.inventoryDao().insertItems(
                    listOf(
                        GoldItemEntity(
                            barcode = "RG90001",
                            title = "دستبند لوکس ۱۸ عیار",
                            goldType = "GOLD_18K",
                            weight = 7.85,
                            carat = 750,
                            wagePercent = 15.0,
                            quantity = 1,
                            status = GoldItemEntity.STATUS_AVAILABLE,
                            isActive = true
                        ),
                        GoldItemEntity(
                            barcode = "RG90002",
                            title = "مدال ظریف ۱۸ عیار",
                            goldType = "GOLD_18K",
                            weight = 2.40,
                            carat = 750,
                            wagePercent = 12.0,
                            quantity = 1,
                            status = GoldItemEntity.STATUS_AVAILABLE,
                            isActive = true
                        )
                    )
                )
            }

            vmOn.toggleSellerMode(true)
            vmOn.setInvoiceMode(InvoiceMode.SELL)
            vmOn.dismissWelcomeDialog()
            vmOn.onAppForegroundChanged(true)
            vmOn.onExternalBarcodeActivityStarted()
            vmOn.syncExternalBarcodeRouting()

            // اندازه‌گیری Recomposition در HomeScreen هنگام تغییر وضعیت بارکدخوان و انجام اسکن
            val homeRootRecompositions = AtomicInteger(0)
            composeTestRule.setContent {
                MyApplicationTheme(darkTheme = false) {
                    SideEffect { homeRootRecompositions.incrementAndGet() }
                    HomeScreen(viewModel = vmOn)
                }
            }
            composeTestRule.waitForIdle()
            val recompsBeforeToggle = homeRootRecompositions.get()

            // تغییر وضعیت مسلح/غیرمسلح بارکدخوان نباید باعث Recomposition ریشه HomeScreen شود
            vmOn.externalBarcodeManager.setEnabled(false)
            composeTestRule.waitForIdle()
            vmOn.externalBarcodeManager.setEnabled(true)
            composeTestRule.waitForIdle()
            val recompsAfterToggle = homeRootRecompositions.get()
            val unrelatedToggleRecomps = recompsAfterToggle - recompsBeforeToggle

            // شمارش Jobهای فعال پس از استقرار HomeScreen و دقیقاً پیش از اسکن مستقیم
            val jobsBefore = countActiveViewModelJobs(vmOn)

            // اندازه‌گیری زمان تکمیل State مشخصات کالا پس از اسکن مستقیم
            val clock = AtomicLong(50_000L)
            val tPopStart = System.nanoTime()
            dispatchScan(vmOn.externalBarcodeManager, clock, "RG90001")
            val deadline = System.currentTimeMillis() + 3000L
            while (System.currentTimeMillis() < deadline && vmOn.uiState.value.scannedBarcode != "RG90001") {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(2L)
            }
            val statePopMs = (System.nanoTime() - tPopStart) / 1_000_000.0
            composeTestRule.waitForIdle()
            assertEquals("RG90001", vmOn.uiState.value.scannedBarcode)
            assertEquals("دستبند لوکس ۱۸ عیار", vmOn.uiState.value.invoiceItemTitleInput)

            // صبر برای پایان Job جستجو و Debounce ذخیره ۲۵۰ میلی‌ثانیه‌ای calculateNow()
            Thread.sleep(350L)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val jobsAfter = countActiveViewModelJobs(vmOn)

            println(
                String.format(
                    Locale.US,
                    "EXT_BC_BENCH_RUNTIME: startupOffMs=%.2f startupOnMs=%.2f statePopulateMs=%.2f jobsBefore=%d jobsAfter=%d unrelatedRootRecompsOnToggle=%d",
                    startupOffMs, startupOnMs, statePopMs, jobsBefore, jobsAfter, unrelatedToggleRecomps
                )
            )
            assertEquals(
                "Toggling external barcode enabled must cause 0 unrelated root recompositions",
                0,
                unrelatedToggleRecomps
            )
            assertTrue("No leaked coroutine Jobs after scan", jobsAfter <= jobsBefore)
        } finally {
            clearViewModel(vmOn)
        }
    }
}
