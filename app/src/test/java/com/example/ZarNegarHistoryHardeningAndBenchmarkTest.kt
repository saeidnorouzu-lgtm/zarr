package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import android.view.KeyCharacterMap
import android.view.KeyEvent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.barcode.ExternalBarcodeConfig
import com.example.data.barcode.ExternalBarcodeManager
import com.example.data.barcode.ExternalBarcodePrefix
import com.example.data.barcode.ExternalBarcodeSuffix
import com.example.data.barcode.ExternalScanDeviceInfo
import com.example.data.db.AppDatabase
import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryPartEventEntity
import com.example.data.preferences.ExternalBarcodePreferences
import com.example.data.util.InventoryHistoryUtil
import com.example.ui.components.InventoryGlobalHistoryDialogContent
import com.example.ui.components.InventoryPartHistoryDialogContent
import com.example.ui.components.LocalExternalBarcodeManager
import com.example.ui.components.countExternalBarcodeWindowHookDepth
import com.example.ui.components.isExternalBarcodeWindowHookInstalled
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.LocationTransferResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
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
import org.robolectric.shadows.ShadowDialog
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarHistoryHardeningAndBenchmarkTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private val createdViewModels = mutableListOf<GoldCalculatorViewModel>()

    private val registeredScanner = ExternalScanDeviceInfo(
        deviceId = 42,
        name = "Netum BT HID Scanner",
        descriptor = "bt:hid:netum:history-guard-01",
        vendorId = 0x05E0,
        productId = 0x1200,
        isVirtual = false,
        isExternal = true
    )

    private val normalPhysicalKeyboard = ExternalScanDeviceInfo(
        deviceId = 77,
        name = "Logitech Bluetooth Keyboard",
        descriptor = "bt:hid:logitech:k380",
        vendorId = 0x046D,
        productId = 0xB342,
        isVirtual = false,
        isExternal = true
    )

    private val virtualKeyboard = ExternalScanDeviceInfo(
        deviceId = KeyCharacterMap.VIRTUAL_KEYBOARD,
        name = "Virtual Keyboard",
        descriptor = null,
        vendorId = 0,
        productId = 0,
        isVirtual = true,
        isExternal = false
    )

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

    private fun pumpFrames(frames: Int = 15) {
        repeat(frames) {
            composeTestRule.mainClock.advanceTimeByFrame()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun awaitLatch(latch: CountDownLatch, timeoutMs: Long = 10_000L): Boolean {
        val mainShadow = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + timeoutMs
        while (latch.count > 0 && System.currentTimeMillis() < deadline) {
            mainShadow.idle()
            latch.await(20, TimeUnit.MILLISECONDS)
        }
        mainShadow.idle()
        return latch.count == 0L
    }

    private fun keyDown(keyCode: Int, deviceId: Int, metaState: Int = 0) =
        KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, 0, metaState, deviceId, 0)

    private fun keyUp(keyCode: Int, deviceId: Int, metaState: Int = 0) =
        KeyEvent(0L, 0L, KeyEvent.ACTION_UP, keyCode, 0, metaState, deviceId, 0)

    private fun prepareManager(enabled: Boolean = true): ExternalBarcodeManager {
        ExternalBarcodePreferences.saveConfig(
            app,
            ExternalBarcodeConfig(
                enabled = enabled,
                isVerified = enabled,
                prefix = ExternalBarcodePrefix.F9,
                suffix = ExternalBarcodeSuffix.ENTER,
                registeredDeviceDescriptor = registeredScanner.descriptor,
                registeredDeviceName = registeredScanner.name,
                registeredVendorId = registeredScanner.vendorId,
                registeredProductId = registeredScanner.productId,
                requireRegisteredDevice = true
            )
        )
        val manager = ExternalBarcodeManager(app)
        val resolverField = ExternalBarcodeManager::class.java.getDeclaredField("deviceInfoResolver")
        resolverField.isAccessible = true
        val resolver: (KeyEvent) -> ExternalScanDeviceInfo? = { event ->
            when (event.deviceId) {
                registeredScanner.deviceId -> registeredScanner
                normalPhysicalKeyboard.deviceId -> normalPhysicalKeyboard
                KeyCharacterMap.VIRTUAL_KEYBOARD -> virtualKeyboard
                else -> null
            }
        }
        resolverField.set(manager, resolver)
        manager.start()
        return manager
    }

    private fun dispatchScan(window: android.view.Window, code: String, completeWithEnter: Boolean): Boolean {
        var lastHandled = false
        window.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_F9, registeredScanner.deviceId))
        window.callback.dispatchKeyEvent(keyUp(KeyEvent.KEYCODE_F9, registeredScanner.deviceId))
        for (ch in code) {
            val (kc, meta) = when (ch) {
                in '0'..'9' -> (KeyEvent.KEYCODE_0 + (ch - '0')) to 0
                in 'A'..'Z' -> (KeyEvent.KEYCODE_A + (ch - 'A')) to KeyEvent.META_SHIFT_ON
                '-' -> KeyEvent.KEYCODE_MINUS to 0
                else -> KeyEvent.KEYCODE_A to 0
            }
            lastHandled = window.callback.dispatchKeyEvent(keyDown(kc, registeredScanner.deviceId, meta))
            window.callback.dispatchKeyEvent(keyUp(kc, registeredScanner.deviceId, meta))
        }
        if (completeWithEnter) {
            lastHandled = window.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, registeredScanner.deviceId))
            window.callback.dispatchKeyEvent(keyUp(KeyEvent.KEYCODE_ENTER, registeredScanner.deviceId))
        }
        return lastHandled
    }

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        com.example.data.api.GoldChartApiClient.baseUrlOverride = "http://127.0.0.1:1/chart"
        ExternalBarcodePreferences.clearAll(app)
        resetDbSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        db = AppDatabase.getInstance(app)
        runBlocking { withContext(Dispatchers.IO) { db.clearAllTables() } }
    }

    @After
    fun tearDown() {
        createdViewModels.forEach { clearViewModel(it) }
        createdViewModels.clear()
        ExternalBarcodePreferences.clearAll(app)
        com.example.data.api.GoldChartApiClient.baseUrlOverride = null
        runBlocking {
            if (::db.isInitialized) {
                runCatching { withContext(Dispatchers.IO) { db.clearAllTables() } }
            }
        }
        resetDbSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    @Test
    fun t01_partHistoryDialog_hidWindowCallbackHook_blocksScannerAndRestoresOnClose() {
        val manager = prepareManager(enabled = true)
        var scannedCount = 0
        manager.setOnValidScanListener { scannedCount++ }
        manager.updateRoutingContext(
            com.example.data.barcode.ExternalBarcodeRoutingContext(
                destination = com.example.data.barcode.ExternalScanDestination.NONE,
                blockReason = com.example.data.barcode.ExternalBarcodeBlockReason.NO_ACTIVE_TARGET,
                isSensitiveContext = true
            )
        )

        var showDialog by mutableStateOf(true)
        val batch = GoldItemEntity(
            id = 10L,
            barcode = "G-101",
            title = "انگشتر تست",
            goldType = "مصنوع طلا",
            weight = 5.0,
            netWeight = 5.0,
            carat = 750,
            location = "ویترین"
        )
        val events = listOf(
            InventoryPartEventEntity(
                id = 1L,
                itemId = 10L,
                familyId = 10L,
                barcode = "G-101",
                itemTitle = "انگشتر تست",
                goldType = "مصنوع طلا",
                eventType = InventoryPartEventEntity.EVENT_CREATED,
                timestamp = System.currentTimeMillis(),
                toLocation = "ویترین",
                toStatus = GoldItemEntity.STATUS_AVAILABLE,
                weightAfter = 5.0
            )
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalExternalBarcodeManager provides manager) {
                    if (showDialog) {
                        InventoryPartHistoryDialogContent(
                            batch = batch,
                            partNumber = 1,
                            events = events,
                            onDismiss = { showDialog = false }
                        )
                    }
                }
            }
        }
        pumpFrames()
        composeTestRule.onNodeWithTag("part_history_dialog").assertIsDisplayed()

        val dialogWindow = ShadowDialog.getLatestDialog()?.window
        assertNotNull(dialogWindow)
        assertTrue("Part history dialog must install HID window hook", isExternalBarcodeWindowHookInstalled(dialogWindow))
        assertEquals("HID hook depth must be strictly 1", 1, countExternalBarcodeWindowHookDepth(dialogWindow))

        // اسکن کامل با Enter باید مهار شود
        val completeHandled = dispatchScan(dialogWindow!!, "ABC123", completeWithEnter = true)
        assertTrue("Registered HID scan+Enter must be consumed by hook", completeHandled)
        assertEquals("Blocked history dialog must not accept navigation scan", 0, scannedCount)

        // اسکن ناقص نیز نباید باعث بروز نشت یا کرش شود
        dispatchScan(dialogWindow, "AB", completeWithEnter = false)
        assertEquals(0, scannedCount)

        // بستن دیالوگ باید Callback اصلی پنجره را بازیابی کند
        showDialog = false
        pumpFrames()
        assertFalse("Closing dialog must restore original Window.Callback", isExternalBarcodeWindowHookInstalled(dialogWindow))

        // بازگشایی مجدد باید دقیقاً با عمق ۱ مجدداً Hook نصب کند
        showDialog = true
        pumpFrames()
        val reopenedWindow = ShadowDialog.getLatestDialog()?.window
        assertNotNull(reopenedWindow)
        assertTrue(isExternalBarcodeWindowHookInstalled(reopenedWindow))
        assertEquals(1, countExternalBarcodeWindowHookDepth(reopenedWindow))
        manager.stop()
    }

    @Test
    fun t02_globalHistoryDialog_hidProtectionAndSearchFocusTypingAndDisabledScanner() {
        val manager = prepareManager(enabled = true)
        var scannedCount = 0
        manager.setOnValidScanListener { scannedCount++ }
        manager.updateRoutingContext(
            com.example.data.barcode.ExternalBarcodeRoutingContext(
                destination = com.example.data.barcode.ExternalScanDestination.NONE,
                blockReason = com.example.data.barcode.ExternalBarcodeBlockReason.NO_ACTIVE_TARGET,
                isSensitiveContext = true
            )
        )

        var searchText by mutableStateOf("")
        var showDialog by mutableStateOf(true)

        composeTestRule.setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalExternalBarcodeManager provides manager) {
                    if (showDialog) {
                        InventoryGlobalHistoryDialogContent(
                            events = emptyList(),
                            totalCount = 0,
                            searchQuery = searchText,
                            onSearchQueryChange = { searchText = it },
                            onDismiss = { showDialog = false }
                        )
                    }
                }
            }
        }
        pumpFrames()
        composeTestRule.onNodeWithTag("global_history_dialog").assertIsDisplayed()

        val dialogWindow = ShadowDialog.getLatestDialog()?.window
        assertNotNull(dialogWindow)
        assertTrue("Global history dialog must install HID window hook", isExternalBarcodeWindowHookInstalled(dialogWindow))
        assertEquals(1, countExternalBarcodeWindowHookDepth(dialogWindow))

        // تایپ عادی در کادر جستجو باید بدون اختلال کار کند
        composeTestRule.onNodeWithTag("global_history_search_input").performClick()
        composeTestRule.onNodeWithTag("global_history_search_input").performTextInput("1025")
        pumpFrames()
        assertEquals("1025", searchText)

        // کلید عادی صفحه‌کلید فیزیکی نباید توسط ExternalBarcodeManager به‌عنوان اسکن مصرف شود
        val normalDown = keyDown(KeyEvent.KEYCODE_A, normalPhysicalKeyboard.deviceId)
        val normalUp = keyUp(KeyEvent.KEYCODE_A, normalPhysicalKeyboard.deviceId)
        assertFalse("Normal keyboard input must not be swallowed by ExternalBarcodeManager", manager.onKeyEvent(normalDown))
        assertFalse(manager.onKeyEvent(normalUp))
        dialogWindow!!.callback.dispatchKeyEvent(normalDown)
        dialogWindow.callback.dispatchKeyEvent(normalUp)
        pumpFrames()
        assertEquals("Normal keyboard char must reach focused search box", "1025a", searchText)

        // اسکن بارکدخوان ثبت‌شده باید مهار شود و متن جستجو را خراب نکند
        assertTrue(dispatchScan(dialogWindow, "G-999", completeWithEnter = true))
        assertEquals(0, scannedCount)
        assertEquals("1025a", searchText)

        // در حالت غیرفعال شدن دستگاه در کانتکست حساس، پیشوند F9 اسکنر ثبت‌شده مهار می‌شود تا نشت نکند و کیبورد عادی آزاد می‌ماند
        manager.setEnabled(false)
        assertTrue(dispatchScan(dialogWindow, "Z9", completeWithEnter = true))
        assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_B, normalPhysicalKeyboard.deviceId)))
        assertEquals(0, scannedCount)
        assertEquals("1025a", searchText)

        showDialog = false
        pumpFrames()
        assertFalse(isExternalBarcodeWindowHookInstalled(dialogWindow))
        manager.stop()
    }

    @Test
    fun t03_forcedEventInsertFailure_rollsBackSingleAndBatchLocationTransfersAndReleasesMutex() = runBlocking {
        val id1 = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "ROLL-1",
                title = "گردنبند اول",
                goldType = "مصنوع طلا",
                weight = 6.0,
                netWeight = 6.0,
                location = "ویترین",
                status = GoldItemEntity.STATUS_AVAILABLE,
                isActive = true,
                quantity = 1
            )
        )
        val id2 = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "ROLL-2",
                title = "گردنبند دوم",
                goldType = "مصنوع طلا",
                weight = 4.0,
                netWeight = 4.0,
                location = "ویترین",
                status = GoldItemEntity.STATUS_AVAILABLE,
                isActive = true,
                quantity = 1
            )
        )

        // نصب تریگر موقت SQLite برای شبیه‌سازی شکست اجباری درج رویداد تاریخچه
        db.openHelper.writableDatabase.execSQL(
            """
            CREATE TRIGGER fail_event_insert
            BEFORE INSERT ON inventory_part_events
            BEGIN
                SELECT RAISE(ABORT, 'FORCED_EVENT_INSERT_FAILURE');
            END
            """.trimIndent()
        )

        val vm = createViewModel()
        val singleFailLatch = CountDownLatch(1)
        val singleFailRef = AtomicReference<LocationTransferResult>()
        vm.updateInventoryItemLocation(id1, "گاوصندوق") {
            singleFailRef.set(it)
            singleFailLatch.countDown()
        }
        assertTrue(awaitLatch(singleFailLatch))
        assertFalse("Single transfer must fail when history event insert fails", singleFailRef.get().succeeded)
        assertEquals("ویترین", db.inventoryDao().getItemById(id1)!!.location)
        assertEquals(0, db.inventoryPartEventDao().getEventsCount())

        val batchFailLatch = CountDownLatch(1)
        val batchFailRef = AtomicReference<LocationTransferResult>()
        vm.updateMultipleItemsLocation(listOf(id1, id2), "گاوصندوق") {
            batchFailRef.set(it)
            batchFailLatch.countDown()
        }
        assertTrue(awaitLatch(batchFailLatch))
        assertFalse("Batch transfer must fail atomically when history event insert fails", batchFailRef.get().succeeded)
        assertEquals("ویترین", db.inventoryDao().getItemById(id1)!!.location)
        assertEquals("ویترین", db.inventoryDao().getItemById(id2)!!.location)
        assertEquals(0, db.inventoryPartEventDao().getEventsCount())

        // حذف تریگر: قفل financialMutex باید کاملاً آزاد باشد و عملیات بعدی موفق شود
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_event_insert")
        val recoveryLatch = CountDownLatch(1)
        val recoveryRef = AtomicReference<LocationTransferResult>()
        vm.updateInventoryItemLocation(id1, "گاوصندوق") {
            recoveryRef.set(it)
            recoveryLatch.countDown()
        }
        assertTrue(awaitLatch(recoveryLatch))
        assertTrue("Operation after rolled-back failure must succeed cleanly", recoveryRef.get().succeeded)
        assertEquals("گاوصندوق", db.inventoryDao().getItemById(id1)!!.location)
        assertEquals(1, db.inventoryPartEventDao().getEventsForItemSync(id1).size)
    }

    @Test
    fun t04_roomFileBackedBenchmark_1000_10000_50000Events() = runBlocking {
        val tiers = listOf(1_000, 10_000, 50_000)
        val baseTs = 1_750_000_000_000L
        val eventTypes = listOf(
            InventoryPartEventEntity.EVENT_CREATED,
            InventoryPartEventEntity.EVENT_LOCATION_TRANSFER,
            InventoryPartEventEntity.EVENT_EDITED,
            InventoryPartEventEntity.EVENT_SOLD
        )
        var currentInserted = 0
        val reportLines = mutableListOf<String>()

        for (target in tiers) {
            // آماده‌سازی داده‌ها کاملاً خارج از زمان‌سنجی
            val toAdd = target - currentInserted
            val chunk = ArrayList<InventoryPartEventEntity>(1_000)
            for (i in 0 until toAdd) {
                val idx = currentInserted + i
                val partId = (idx % 200L) + 1L
                chunk.add(
                    InventoryPartEventEntity(
                        itemId = partId,
                        familyId = (idx % 50L) + 1L,
                        barcode = "BC-${partId}",
                        itemTitle = "کالای تستی $partId",
                        goldType = "مصنوع طلا",
                        eventType = eventTypes[idx % eventTypes.size],
                        timestamp = baseTs + idx * 1_000L,
                        fromLocation = "ویترین",
                        toLocation = "گاوصندوق",
                        fromStatus = GoldItemEntity.STATUS_AVAILABLE,
                        toStatus = GoldItemEntity.STATUS_AVAILABLE,
                        weightBefore = 5.25,
                        weightAfter = 5.25,
                        invoiceNumber = if (idx % 4 == 3) "INV-${1000 + idx}" else "",
                        changeSummary = "رویداد بنچمارک شماره $idx"
                    )
                )
                if (chunk.size == 1_000) {
                    db.inventoryPartEventDao().insertEvents(chunk)
                    chunk.clear()
                }
            }
            if (chunk.isNotEmpty()) {
                db.inventoryPartEventDao().insertEvents(chunk)
            }
            currentInserted = target
            assertEquals(target, db.inventoryPartEventDao().getEventsCount())

            // زمان‌سنجی خالص کوئری‌ها (بدون زمان آماده‌سازی)
            val partStartNs = System.nanoTime()
            val partEvents = db.inventoryPartEventDao().getEventsForItemSync(itemId = 1L)
            val partMs = (System.nanoTime() - partStartNs) / 1_000_000.0

            val page1StartNs = System.nanoTime()
            val page1 = db.inventoryPartEventDao().getGlobalEventsPaged(limit = 50, offset = 0)
            val page1Ms = (System.nanoTime() - page1StartNs) / 1_000_000.0

            val countStartNs = System.nanoTime()
            val totalCount = db.inventoryPartEventDao().countGlobalEvents()
            val countMs = (System.nanoTime() - countStartNs) / 1_000_000.0

            val (primaryQ, altQ) = InventoryHistoryUtil.buildSearchQueryPair("۱۰۵۱")
            val searchStartNs = System.nanoTime()
            val searchRes = db.inventoryPartEventDao().getGlobalEventsPaged(
                searchQuery = primaryQ,
                searchQueryAlt = altQ,
                limit = 50,
                offset = 0
            )
            val searchMs = (System.nanoTime() - searchStartNs) / 1_000_000.0

            assertEquals(target, totalCount)
            assertEquals(50, page1.size)
            assertTrue(partEvents.isNotEmpty())
            assertTrue(searchRes.isNotEmpty())

            val line = String.format(
                "BENCHMARK[%d]: partHistory=%.2fms (%d rows) | globalPage1=%.2fms | count=%.2fms | faSearch=%.2fms (%d rows)",
                target, partMs, partEvents.size, page1Ms, countMs, searchMs, searchRes.size
            )
            reportLines.add(line)
            println(line)
        }
        assertEquals(3, reportLines.size)
    }
}
