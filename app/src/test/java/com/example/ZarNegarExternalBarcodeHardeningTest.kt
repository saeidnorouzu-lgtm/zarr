package com.example

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.Looper
import android.view.KeyCharacterMap
import android.view.KeyEvent
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.window.Dialog
import androidx.test.core.app.ApplicationProvider
import com.example.data.barcode.ExternalBarcodeBlockReason
import com.example.data.barcode.ExternalBarcodeConfig
import com.example.data.barcode.ExternalBarcodeManager
import com.example.data.barcode.ExternalBarcodePrefix
import com.example.data.barcode.ExternalBarcodeRoutingContext
import com.example.data.barcode.ExternalBarcodeScanEvent
import com.example.data.barcode.ExternalBarcodeSuffix
import com.example.data.barcode.ExternalScanDestination
import com.example.data.barcode.ExternalScanDeviceInfo
import com.example.data.barcode.ExternalScanFailureReason
import com.example.data.barcode.ScanTimeoutScheduler
import com.example.data.db.AppDatabase
import com.example.data.db.GoldItemEntity
import com.example.data.preferences.ExternalBarcodePreferences
import com.example.data.preferences.SellerProfilePreferences
import com.example.data.util.GoldBarcodeUtil
import com.example.ui.components.BarcodeScannerModal
import com.example.ui.components.ExternalBarcodeDialogWindowHook
import com.example.ui.components.LocalExternalBarcodeManager
import com.example.ui.components.UnifiedBackupRestoreModalDialog
import com.example.ui.components.WalletPinDialog
import com.example.ui.components.WalletPinDialogMode
import com.example.ui.components.countExternalBarcodeWindowHookDepth
import com.example.ui.components.isExternalBarcodeWindowHookInstalled
import com.example.ui.screens.InventoryBottomSheet
import com.example.ui.screens.SettingsBottomSheet
import com.example.ui.screens.StocktakingAuditDialog
import com.example.ui.screens.WelcomePreferences
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.InvoiceMode
import com.example.ui.viewmodel.StartupState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
import org.robolectric.shadows.ShadowDialog
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * مجموعه تست‌های اختصاصی ممیزی تکمیلی ایمنی بارکدخوان خارجی HID (HID-01 تا HID-07):
 * - HID-01: ایزوله‌سازی کامل دو دستگاه سخت‌افزاری هم‌زمان + Virtual Keyboard در تمام انواع KeyEvent
 * - HID-02: عدم نشت باقی‌مانده اسکن ناقص/نامعتبر/Timeout/تغییر Context به فیلد مالی دارای Focus
 * - HID-03: رد قطعی نتایج قدیمی Lookup هنگام تغییر حالت، دیالوگ، قفل، بکاپ، چرخش، ON_PAUSE/ON_STOP، دوربین، ورود دستی و financialMutex
 * - HID-04: تست مستقل ON_PAUSE (بدون ON_STOP) و ON_RESUME و پاکسازی Listener/Destination
 * - HID-05: تطبیق سخت‌گیرانه Descriptor (رد VID/PID همسان با Descriptor متفاوت) و رد دستگاه مجازی در تست
 * - HID-06: تست پنجره‌های واقعی Compose Dialog و نصب/بازیابی بدون تکرار Window.Callback
 * - HID-07: تطابق دقیق ثابت‌های سورس و سازگاری با تمام فرمت‌های بارکد و سریال GoldBarcodeUtil
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarExternalBarcodeHardeningTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application

    private class FakeTimeoutScheduler : ScanTimeoutScheduler {
        var scheduledAction: (() -> Unit)? = null
        var lastDelayMs: Long = -1L

        override fun schedule(delayMs: Long, action: () -> Unit) {
            lastDelayMs = delayMs
            scheduledAction = action
        }

        override fun cancel() {
            scheduledAction = null
        }

        fun fireNow() {
            val action = scheduledAction
            scheduledAction = null
            action?.invoke()
        }
    }

    private val scannerA = ExternalScanDeviceInfo(
        deviceId = 42,
        name = "Netum BT HID Scanner #A",
        descriptor = "bt:hid:netum:scanner-A-001122",
        vendorId = 0x05E0,
        productId = 0x1200,
        isVirtual = false,
        isExternal = true
    )

    // دستگاه دوم با همان VID/PID دقیقاً برابر مدل دستگاه اول اما Descriptor متفاوت (HID-05)
    private val scannerBSameModelDifferentDescriptor = ExternalScanDeviceInfo(
        deviceId = 58,
        name = "Netum BT HID Scanner #B",
        descriptor = "bt:hid:netum:scanner-B-998877",
        vendorId = 0x05E0,
        productId = 0x1200,
        isVirtual = false,
        isExternal = true
    )

    private val externalKeyboard = ExternalScanDeviceInfo(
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
            Thread.sleep(50L)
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
            map["ext_bc_hardening_test"] = vm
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
            Thread.sleep(10L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun waitUntil(timeoutMs: Long = 3500L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(10L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun keyDown(
        keyCode: Int,
        deviceId: Int = scannerA.deviceId,
        metaState: Int = 0,
        repeat: Int = 0
    ): KeyEvent = KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, repeat, metaState, deviceId, 0)

    private fun keyUp(
        keyCode: Int,
        deviceId: Int = scannerA.deviceId,
        metaState: Int = 0
    ): KeyEvent = KeyEvent(0L, 0L, KeyEvent.ACTION_UP, keyCode, 0, metaState, deviceId, 0)

    @Suppress("DEPRECATION")
    private fun keyMultiple(
        characters: String,
        deviceId: Int = scannerA.deviceId
    ): KeyEvent = KeyEvent(0L, characters, deviceId, 0)

    private fun charToKeyPair(ch: Char): Pair<Int, Int> = when (ch) {
        in '0'..'9' -> (KeyEvent.KEYCODE_0 + (ch - '0')) to 0
        in 'a'..'z' -> (KeyEvent.KEYCODE_A + (ch - 'a')) to 0
        in 'A'..'Z' -> (KeyEvent.KEYCODE_A + (ch - 'A')) to KeyEvent.META_SHIFT_ON
        '-' -> KeyEvent.KEYCODE_MINUS to 0
        '_' -> KeyEvent.KEYCODE_MINUS to KeyEvent.META_SHIFT_ON
        '.' -> KeyEvent.KEYCODE_PERIOD to 0
        '/' -> KeyEvent.KEYCODE_SLASH to 0
        '+' -> KeyEvent.KEYCODE_EQUALS to KeyEvent.META_SHIFT_ON
        '#' -> KeyEvent.KEYCODE_3 to KeyEvent.META_SHIFT_ON
        else -> KeyEvent.KEYCODE_SPACE to 0
    }

    private fun sendScan(
        manager: ExternalBarcodeManager,
        clock: AtomicLong,
        payload: String,
        deviceId: Int = scannerA.deviceId,
        prefixKeyCode: Int? = ExternalBarcodePrefix.F9.keyCode,
        suffixKeyCode: Int? = KeyEvent.KEYCODE_ENTER,
        stepMs: Long = 8L
    ): List<Boolean> {
        val consumed = mutableListOf<Boolean>()
        if (prefixKeyCode != null) {
            consumed += manager.onKeyEvent(keyDown(prefixKeyCode, deviceId = deviceId))
            consumed += manager.onKeyEvent(keyUp(prefixKeyCode, deviceId = deviceId))
            clock.addAndGet(stepMs)
        }
        for (ch in payload) {
            val (kc, meta) = charToKeyPair(ch)
            consumed += manager.onKeyEvent(keyDown(kc, deviceId = deviceId, metaState = meta))
            consumed += manager.onKeyEvent(keyUp(kc, deviceId = deviceId, metaState = meta))
            clock.addAndGet(stepMs)
        }
        if (suffixKeyCode != null) {
            consumed += manager.onKeyEvent(keyDown(suffixKeyCode, deviceId = deviceId))
            consumed += manager.onKeyEvent(keyUp(suffixKeyCode, deviceId = deviceId))
        }
        return consumed
    }

    private fun createArmedManager(
        clock: AtomicLong,
        scheduler: FakeTimeoutScheduler = FakeTimeoutScheduler(),
        devices: Map<Int, ExternalScanDeviceInfo?> = mapOf(
            scannerA.deviceId to scannerA,
            scannerBSameModelDifferentDescriptor.deviceId to scannerBSameModelDifferentDescriptor,
            externalKeyboard.deviceId to externalKeyboard,
            virtualKeyboard.deviceId to virtualKeyboard
        ),
        requireDevice: Boolean = true,
        received: MutableList<ExternalBarcodeScanEvent> = CopyOnWriteArrayList()
    ): ExternalBarcodeManager {
        ExternalBarcodePreferences.saveConfig(
            app,
            ExternalBarcodeConfig(
                enabled = true,
                isVerified = true,
                prefix = ExternalBarcodePrefix.F9,
                suffix = ExternalBarcodeSuffix.ENTER,
                registeredDeviceDescriptor = scannerA.descriptor,
                registeredDeviceName = scannerA.name,
                registeredVendorId = scannerA.vendorId,
                registeredProductId = scannerA.productId,
                requireRegisteredDevice = requireDevice
            )
        )
        return ExternalBarcodeManager(
            appContext = app,
            elapsedRealtimeProvider = { clock.get() },
            timeoutScheduler = scheduler,
            deviceInfoResolver = { ev -> devices[ev.deviceId] },
            onValidScan = { received.add(it) }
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
    }

    // =========================================================================
    // HID-01: ایزوله‌سازی کامل رویدادهای دو دستگاه هم‌زمان + Virtual Keyboard
    // =========================================================================
    @Test
    fun h01_hid01_concurrentTwoDevicesAndVirtualKeyboardFullKeyEventIsolation() {
        val clock = AtomicLong(10_000L)
        val received = CopyOnWriteArrayList<ExternalBarcodeScanEvent>()
        val manager = createArmedManager(clock, received = received)
        try {
            // دستگاه ۱ (اسکنر) فریم را با F9 آغاز می‌کند
            assertTrue(manager.onKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            // KeyUp برای F9 از دستگاه ۲ نباید مصرف شود؛ ولی KeyUp از دستگاه ۱ باید مصرف شود
            assertFalse(manager.onKeyEvent(keyUp(ExternalBarcodePrefix.F9.keyCode, deviceId = externalKeyboard.deviceId)))
            assertTrue(manager.onKeyEvent(keyUp(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))

            clock.addAndGet(10L)
            assertTrue(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_R, deviceId = scannerA.deviceId, metaState = KeyEvent.META_SHIFT_ON)))
            assertTrue(manager.onKeyEvent(keyUp(KeyEvent.KEYCODE_R, deviceId = scannerA.deviceId, metaState = KeyEvent.META_SHIFT_ON)))

            // در میانه CAPTURING دستگاه ۱، ارسال تمام انواع KeyEvent از دستگاه ۲ و Virtual Keyboard:
            // ACTION_DOWN، ACTION_UP، KeyRepeat، ACTION_MULTIPLE، Modifier و حتی F9 (Prefix) و Enter (Suffix)
            assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_5, deviceId = externalKeyboard.deviceId)))
            assertFalse(manager.onKeyEvent(keyUp(KeyEvent.KEYCODE_5, deviceId = externalKeyboard.deviceId)))
            assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_5, deviceId = externalKeyboard.deviceId, repeat = 2)))
            assertFalse(manager.onKeyEvent(keyMultiple("789", deviceId = externalKeyboard.deviceId)))
            assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_SHIFT_LEFT, deviceId = externalKeyboard.deviceId)))
            assertFalse(manager.onKeyEvent(keyUp(KeyEvent.KEYCODE_SHIFT_LEFT, deviceId = externalKeyboard.deviceId)))
            // دریافت Prefix (F9) از دستگاه دوم هرگز نباید فریم دستگاه اول را بازنویسی کند
            assertFalse(manager.onKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = externalKeyboard.deviceId)))
            assertFalse(manager.onKeyEvent(keyUp(ExternalBarcodePrefix.F9.keyCode, deviceId = externalKeyboard.deviceId)))
            // دریافت Suffix (Enter) از دستگاه دوم نباید فریم دستگاه اول را ببندد
            assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = externalKeyboard.deviceId)))
            assertFalse(manager.onKeyEvent(keyUp(KeyEvent.KEYCODE_ENTER, deviceId = externalKeyboard.deviceId)))

            // ورودی Virtual Keyboard در میانه اسکنر واقعی نباید مصرف یا با فریم ترکیب شود
            assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_9, deviceId = KeyCharacterMap.VIRTUAL_KEYBOARD)))
            assertFalse(manager.onKeyEvent(keyUp(KeyEvent.KEYCODE_9, deviceId = KeyCharacterMap.VIRTUAL_KEYBOARD)))
            assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_9, deviceId = KeyCharacterMap.VIRTUAL_KEYBOARD, repeat = 1)))
            assertFalse(manager.onKeyEvent(keyMultiple("45", deviceId = KeyCharacterMap.VIRTUAL_KEYBOARD)))
            assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = KeyCharacterMap.VIRTUAL_KEYBOARD)))

            // ادامه و پایان سالم فریم دستگاه ۱
            clock.addAndGet(10L)
            assertTrue(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_G, deviceId = scannerA.deviceId, metaState = KeyEvent.META_SHIFT_ON)))
            assertTrue(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_1, deviceId = scannerA.deviceId)))
            assertTrue(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))

            assertEquals(1, received.size)
            assertEquals("RG1", received[0].barcode)

            // پس از پایان فریم دستگاه ۱: Enter ACTION_UP از دستگاه ۲ نباید مصرف شود؛ اما Enter ACTION_UP از دستگاه ۱ مصرف شود
            assertFalse(manager.onKeyEvent(keyUp(KeyEvent.KEYCODE_ENTER, deviceId = externalKeyboard.deviceId)))
            assertTrue(manager.onKeyEvent(keyUp(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))

            // ورود F9 از Virtual Keyboard در حالت عملیاتی هرگز نباید فریم اسکنر آغاز کند
            clock.addAndGet(300L)
            assertFalse(manager.onKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = KeyCharacterMap.VIRTUAL_KEYBOARD)))
            assertTrue(manager.isBufferEmpty())

            // در حالت SUPPRESSING_TAIL دستگاه ۱ نیز هیچ رویدادی از دستگاه ۲ مصرف نمی‌شود
            clock.addAndGet(300L)
            assertTrue(manager.onKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_F5, deviceId = scannerA.deviceId))) // نامعتبر -> SUPPRESSING_TAIL
            assertTrue(manager.isSuppressingTail())
            assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_7, deviceId = externalKeyboard.deviceId)))
            assertFalse(manager.onKeyEvent(keyUp(KeyEvent.KEYCODE_7, deviceId = externalKeyboard.deviceId)))
            assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_7, deviceId = externalKeyboard.deviceId, repeat = 2)))
            assertFalse(manager.onKeyEvent(keyMultiple("12", deviceId = externalKeyboard.deviceId)))
            assertTrue(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            assertTrue(manager.isBufferEmpty())
        } finally {
            manager.release()
        }
    }

    // =========================================================================
    // HID-02: عدم نشت باقی‌مانده اسکن ناقص/نامعتبر/Timeout/تغییر Context به فیلد مالی دارای Focus
    // =========================================================================
    @Test
    fun h02_hid02_incompleteInvalidTimeoutAndInterruptionsNeverLeakIntoFocusedFinancialField() {
        val clock = AtomicLong(20_000L)
        val scheduler = FakeTimeoutScheduler()
        val received = CopyOnWriteArrayList<ExternalBarcodeScanEvent>()
        val manager = createArmedManager(clock, scheduler = scheduler, received = received)

        var weightFieldValue by mutableStateOf("5.50")
        val focusRequester = FocusRequester()

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                OutlinedTextField(
                    value = weightFieldValue,
                    onValueChange = { weightFieldValue = it },
                    modifier = Modifier
                        .focusRequester(focusRequester)
                        .testTag("focused_weight_field")
                )
            }
        }
        composeTestRule.runOnIdle { focusRequester.requestFocus() }
        composeTestRule.waitForIdle()

        // شبیه‌ساز مسیر واقعی Activity.dispatchKeyEvent -> فقط رویداد مصرف‌نشده (false) به TextField فوکوس‌شده می‌رسد
        fun dispatchToFocusedFinancialField(event: KeyEvent) {
            val consumed = manager.onKeyEvent(event)
            if (!consumed && event.action == KeyEvent.ACTION_DOWN) {
                val ch = ExternalBarcodeManager.extractPrintableAsciiChar(event)
                if (ch != null) {
                    weightFieldValue += ch
                }
            }
        }

        try {
            // ۱. خطای کاراکتر نامعتبر (F9 -> ZN -> F5 نامعتبر -> 12500 -> Enter) نباید «12500» را وارد فیلد وزن کند
            dispatchToFocusedFinancialField(keyDown(ExternalBarcodePrefix.F9.keyCode))
            dispatchToFocusedFinancialField(keyDown(KeyEvent.KEYCODE_Z, metaState = KeyEvent.META_SHIFT_ON))
            dispatchToFocusedFinancialField(keyDown(KeyEvent.KEYCODE_N, metaState = KeyEvent.META_SHIFT_ON))
            dispatchToFocusedFinancialField(keyDown(KeyEvent.KEYCODE_F5)) // کاراکتر نامعتبر -> SUPPRESSING_TAIL
            assertTrue(manager.isSuppressingTail())
            for (ch in "12500") {
                val (kc, meta) = charToKeyPair(ch)
                dispatchToFocusedFinancialField(keyDown(kc, metaState = meta))
            }
            dispatchToFocusedFinancialField(keyDown(KeyEvent.KEYCODE_ENTER))
            assertEquals("5.50", weightFieldValue)
            assertTrue(manager.isBufferEmpty())

            // ۲. خطای appendCapturedChar با ACTION_MULTIPLE حاوی کاراکتر کنترلی + ادامه 12500 + Enter
            clock.addAndGet(300L)
            dispatchToFocusedFinancialField(keyDown(ExternalBarcodePrefix.F9.keyCode))
            dispatchToFocusedFinancialField(keyMultiple("ZN\u000799"))
            assertTrue(manager.isSuppressingTail())
            for (ch in "12500") {
                val (kc, meta) = charToKeyPair(ch)
                dispatchToFocusedFinancialField(keyDown(kc, metaState = meta))
            }
            dispatchToFocusedFinancialField(keyDown(KeyEvent.KEYCODE_ENTER))
            assertEquals("5.50", weightFieldValue)
            assertTrue(manager.isBufferEmpty())

            // ۳. طول بیش از حد (> ۶۴ کاراکتر) + ادامه اعداد + Enter
            clock.addAndGet(300L)
            dispatchToFocusedFinancialField(keyDown(ExternalBarcodePrefix.F9.keyCode))
            repeat(ExternalBarcodeManager.MAX_BARCODE_LENGTH + 5) {
                dispatchToFocusedFinancialField(keyDown(KeyEvent.KEYCODE_1))
            }
            assertTrue(manager.isSuppressingTail())
            for (ch in "8899") {
                val (kc, meta) = charToKeyPair(ch)
                dispatchToFocusedFinancialField(keyDown(kc, metaState = meta))
            }
            dispatchToFocusedFinancialField(keyDown(KeyEvent.KEYCODE_ENTER))
            assertEquals("5.50", weightFieldValue)
            assertTrue(manager.isBufferEmpty())

            // ۴. عبور از TOTAL_SCAN_TIMEOUT_MS (2500ms) در میانه اسکن -> ادامه 12500 + Enter نباید نشت کند
            clock.addAndGet(300L)
            dispatchToFocusedFinancialField(keyDown(ExternalBarcodePrefix.F9.keyCode))
            repeat(10) {
                clock.addAndGet(260L) // هر گام زیر 450ms اما جمع 2600ms > 2500ms
                dispatchToFocusedFinancialField(keyDown(KeyEvent.KEYCODE_1))
            }
            assertTrue(manager.isSuppressingTail())
            for (ch in "12500") {
                clock.addAndGet(10L)
                val (kc, meta) = charToKeyPair(ch)
                dispatchToFocusedFinancialField(keyDown(kc, metaState = meta))
            }
            dispatchToFocusedFinancialField(keyDown(KeyEvent.KEYCODE_ENTER))
            assertEquals("5.50", weightFieldValue)
            assertTrue(manager.isBufferEmpty())

            // ۵. قطع فریم میانه اسکن با BACK / ESCAPE / setEnabled(false) / setPrefix / setSuffix / onActivityPaused -> عدم نشت باقی‌مانده
            val interruptions: List<() -> Unit> = listOf(
                { manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_BACK)) },
                { manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_ESCAPE)) },
                { manager.setEnabled(false) },
                { manager.setPrefix(ExternalBarcodePrefix.F10) },
                { manager.setSuffix(ExternalBarcodeSuffix.TAB) },
                { manager.onActivityPaused() }
            )
            interruptions.forEach { interruptAction ->
                // بازگرداندن تنظیمات مسلح پیش از هر سناریو
                manager.setEnabled(true)
                manager.setPrefix(ExternalBarcodePrefix.F9)
                manager.setSuffix(ExternalBarcodeSuffix.ENTER)
                ExternalBarcodePreferences.saveConfig(
                    app,
                    manager.getCurrentConfig().copy(enabled = true, isVerified = true)
                )
                manager.reloadConfigFromPreferences()
                manager.onActivityResumed()
                manager.updateRoutingContext(
                    ExternalBarcodeRoutingContext(
                        destination = ExternalScanDestination.HOME_SELL_CALCULATOR,
                        blockReason = ExternalBarcodeBlockReason.ALLOWED,
                        isSensitiveContext = false
                    )
                )

                clock.addAndGet(500L)
                dispatchToFocusedFinancialField(keyDown(ExternalBarcodePrefix.F9.keyCode))
                dispatchToFocusedFinancialField(keyDown(KeyEvent.KEYCODE_A, metaState = KeyEvent.META_SHIFT_ON))
                interruptAction()
                assertTrue("Expected SUPPRESSING_TAIL after mid-scan interruption", manager.isSuppressingTail())
                for (ch in "12500") {
                    val (kc, meta) = charToKeyPair(ch)
                    dispatchToFocusedFinancialField(keyDown(kc, metaState = meta))
                }
                // پایان ایمن با Timeout (حتی اگر Suffix عوض شده باشد، پس از 450ms صفحه‌کلید هرگز قفل نمی‌ماند)
                clock.addAndGet(ExternalBarcodeManager.INTER_KEY_TIMEOUT_MS + 50L)
                scheduler.fireNow()
                assertTrue(manager.isBufferEmpty())
                assertEquals("5.50", weightFieldValue)
            }

            // ۶. اثبات اینکه پس از تمام مهارها، تایپ عادی کاربر از کیبورد عادی کاملاً آزاد و بدون قفل است
            dispatchToFocusedFinancialField(keyDown(KeyEvent.KEYCODE_8, deviceId = externalKeyboard.deviceId))
            assertEquals("5.508", weightFieldValue)
            assertEquals(0, received.size)
        } finally {
            manager.release()
        }
    }

    // =========================================================================
    // HID-03: رد قطعی نتایج قدیمی اسکن هنگام تغییر حالت، دیالوگ، قفل، بکاپ، جهت، Lifecycle و هم‌زمانی
    // =========================================================================
    @Test
    fun h03_hid03_staleExternalScanDroppedAcrossAllContextChangesAndConcurrency() {
        SellerProfilePreferences.setSellerMode(app, true)
        WelcomePreferences.markWelcomeAsSeen(app)
        ExternalBarcodePreferences.saveConfig(
            app,
            ExternalBarcodeConfig(
                enabled = true,
                isVerified = true,
                prefix = ExternalBarcodePrefix.F9,
                suffix = ExternalBarcodeSuffix.ENTER,
                registeredDeviceDescriptor = scannerA.descriptor,
                registeredDeviceName = scannerA.name,
                registeredVendorId = scannerA.vendorId,
                registeredProductId = scannerA.productId,
                requireRegisteredDevice = true
            )
        )

        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            val db = AppDatabase.getInstance(app)
            runBlocking {
                db.inventoryDao().insertItems(
                    listOf(
                        GoldItemEntity(
                            barcode = "RG00101",
                            title = "انگشتر تست اسکن مستقیم",
                            goldType = "GOLD_18K",
                            weight = 4.25,
                            carat = 750,
                            wagePercent = 14.0,
                            quantity = 1,
                            status = GoldItemEntity.STATUS_AVAILABLE,
                            isActive = true
                        ),
                        GoldItemEntity(
                            barcode = "BG00202",
                            title = "النگو اسکن دوربین",
                            goldType = "GOLD_18K",
                            weight = 8.60,
                            carat = 750,
                            wagePercent = 10.0,
                            quantity = 1,
                            status = GoldItemEntity.STATUS_AVAILABLE,
                            isActive = true
                        )
                    )
                )
            }

            fun resetReadyHomeState() {
                vm.onAppForegroundChanged(true)
                vm.onExternalBarcodeActivityResumed()
                vm.toggleSellerMode(true)
                vm.setInvoiceMode(InvoiceMode.SELL)
                vm.dismissWelcomeDialog()
                vm.setHistorySheetOpen(false)
                vm.updateHomeLocalBarcodeBlocking(false)
                vm.clearScannedBarcode()
                vm.onWeightChanged("2.00")
                vm.syncExternalBarcodeRouting()
                Shadows.shadowOf(Looper.getMainLooper()).idle()
            }

            fun assertStaleLookupDropped(
                label: String,
                mutateMidLookup: () -> Unit,
                cleanupAfter: () -> Unit = {}
            ) {
                resetReadyHomeState()
                val droppedBefore = vm.externalBarcodeStaleResultDroppedCount.get()
                vm.externalBarcodeLookupDelayForTestMs = 120L
                vm.handleExternalBarcodeScanForHome("RG00101")
                Thread.sleep(25L)
                mutateMidLookup()
                waitUntil(2500L) {
                    vm.externalBarcodeStaleResultDroppedCount.get() > droppedBefore
                }
                Thread.sleep(160L)
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                assertTrue("Expected stale drop for $label", vm.externalBarcodeStaleResultDroppedCount.get() > droppedBefore)
                assertNull("Stale scan must not set scannedBarcode ($label)", vm.uiState.value.scannedBarcode)
                assertNull("Stale scan must not set matched item ($label)", vm.matchedScannedInventoryItem.value)
                cleanupAfter()
            }

            // ۱. تغییر حالت فروش به خرید در میانه Lookup
            assertStaleLookupDropped(
                label = "SELL->BUY",
                mutateMidLookup = { vm.setInvoiceMode(InvoiceMode.BUY) },
                cleanupAfter = { vm.setInvoiceMode(InvoiceMode.SELL) }
            )

            // ۲. باز شدن دیالوگ/شیت نامرتبط در میانه Lookup
            assertStaleLookupDropped(
                label = "UnrelatedDialog",
                mutateMidLookup = { vm.updateHomeLocalBarcodeBlocking(true) },
                cleanupAfter = { vm.updateHomeLocalBarcodeBlocking(false) }
            )

            // ۳. ورود به صفحه قفل/PIN در میانه Lookup
            assertStaleLookupDropped(
                label = "SensitivePinLock",
                mutateMidLookup = { vm.onSensitiveContextVisibilityChanged(true) },
                cleanupAfter = { vm.onSensitiveContextVisibilityChanged(false) }
            )

            // ۴. شروع بازیابی بکاپ در میانه Lookup
            assertStaleLookupDropped(
                label = "BackupRestoreStart",
                mutateMidLookup = { vm.onBackupRestoreVisibilityChanged(true) },
                cleanupAfter = { vm.onBackupRestoreVisibilityChanged(false) }
            )

            // ۵. تغییر جهت دستگاه در میانه Lookup
            vm.onExternalBarcodeOrientationChanged(Configuration.ORIENTATION_PORTRAIT)
            assertStaleLookupDropped(
                label = "OrientationChange",
                mutateMidLookup = { vm.onExternalBarcodeOrientationChanged(Configuration.ORIENTATION_LANDSCAPE) }
            )

            // ۶. ON_PAUSE و ON_STOP در میانه Lookup
            assertStaleLookupDropped(
                label = "ON_PAUSE",
                mutateMidLookup = { vm.onExternalBarcodeActivityPaused() },
                cleanupAfter = { vm.onExternalBarcodeActivityResumed() }
            )
            assertStaleLookupDropped(
                label = "ON_STOP",
                mutateMidLookup = {
                    vm.onExternalBarcodeActivityStopped()
                    vm.onAppForegroundChanged(false)
                },
                cleanupAfter = {
                    vm.onAppForegroundChanged(true)
                    vm.onExternalBarcodeActivityResumed()
                }
            )

            // ۷. اسکن مجدد از مسیر دوربین در میانه Lookup خارجی -> نتیجه دوربین برنده است و اسکن خارجی قدیمی آن را بازنویسی نمی‌کند
            resetReadyHomeState()
            vm.externalBarcodeLookupDelayForTestMs = 150L
            val droppedBeforeCam = vm.externalBarcodeStaleResultDroppedCount.get()
            vm.handleExternalBarcodeScanForHome("RG00101")
            Thread.sleep(25L)
            vm.populateFieldsFromBarcode("BG00202")
            waitUntil(3000L) {
                vm.uiState.value.scannedBarcode == "BG00202" &&
                    vm.externalBarcodeStaleResultDroppedCount.get() > droppedBeforeCam
            }
            assertEquals("BG00202", vm.uiState.value.scannedBarcode)
            assertEquals("النگو اسکن دوربین", vm.uiState.value.invoiceItemTitleInput)

            // ۸. ورود دستی کاربر (تغییر وزن) در میانه Lookup خارجی -> ورودی دستی کاربر حفظ می‌شود
            resetReadyHomeState()
            vm.externalBarcodeLookupDelayForTestMs = 150L
            val droppedBeforeManual = vm.externalBarcodeStaleResultDroppedCount.get()
            vm.handleExternalBarcodeScanForHome("RG00101")
            Thread.sleep(25L)
            vm.onWeightChanged("9.25")
            waitUntil(3000L) { vm.externalBarcodeStaleResultDroppedCount.get() > droppedBeforeManual }
            Thread.sleep(160L)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertEquals("9.25", vm.uiState.value.weightInput)
            assertNull(vm.uiState.value.scannedBarcode)

            // ۹. قفل شدن financialMutex در میانه Lookup -> نتیجه پیش از اعمال روی Main رد می‌شود
            resetReadyHomeState()
            val finMutexField = GoldCalculatorViewModel::class.java.getDeclaredField("financialMutex")
            finMutexField.isAccessible = true
            val finMutex = finMutexField.get(vm) as Mutex
            vm.externalBarcodeLookupDelayForTestMs = 150L
            val droppedBeforeFin = vm.externalBarcodeStaleResultDroppedCount.get()
            vm.handleExternalBarcodeScanForHome("RG00101")
            runBlocking {
                delay(25L)
                finMutex.lock()
                try {
                    delay(200L)
                    Shadows.shadowOf(Looper.getMainLooper()).idle()
                } finally {
                    finMutex.unlock()
                }
            }
            waitUntil(2000L) { vm.externalBarcodeStaleResultDroppedCount.get() > droppedBeforeFin }
            assertNull(vm.uiState.value.scannedBarcode)
            vm.externalBarcodeLookupDelayForTestMs = 0L
        } finally {
            clearViewModel(vm)
        }
    }

    // =========================================================================
    // HID-04: تست مستقل ON_PAUSE (بدون ON_STOP) و ON_RESUME و عدم نگهداری مقصد قدیمی
    // =========================================================================
    @Test
    fun h04_hid04_independentOnPauseBlocksWithoutOnStopAndOnResumeRestoresOnlyWhenReady() {
        SellerProfilePreferences.setSellerMode(app, true)
        WelcomePreferences.markWelcomeAsSeen(app)
        ExternalBarcodePreferences.saveConfig(
            app,
            ExternalBarcodeConfig(
                enabled = true,
                isVerified = true,
                prefix = ExternalBarcodePrefix.F9,
                suffix = ExternalBarcodeSuffix.ENTER
            )
        )
        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            vm.onAppForegroundChanged(true)
            vm.onExternalBarcodeActivityStarted()
            vm.onExternalBarcodeActivityResumed()
            vm.toggleSellerMode(true)
            vm.setInvoiceMode(InvoiceMode.SELL)
            vm.dismissWelcomeDialog()
            vm.syncExternalBarcodeRouting()

            val manager = vm.externalBarcodeManager
            assertTrue(manager.isForegroundActive())
            assertEquals(ExternalScanDestination.HOME_SELL_CALCULATOR, manager.getCurrentRoutingContext().destination)

            // اجرای صرفاً ON_PAUSE (بدون ON_STOP!)
            vm.onExternalBarcodeActivityPaused()
            assertFalse("ON_PAUSE must immediately disable foreground scanning", manager.isForegroundActive())
            assertFalse("ON_PAUSE must unregister InputDeviceListener", manager.isInputDeviceListenerActive())
            assertEquals(ExternalScanDestination.NONE, manager.getCurrentRoutingContext().destination)
            assertEquals(ExternalBarcodeBlockReason.NOT_FOREGROUND, manager.getCurrentRoutingContext().blockReason)

            // اسکن در حالت Pause باید مسدود شده و هیچ Lookup اجرا نشود
            val lookupsBefore = vm.externalBarcodeLookupCount.get()
            val clock = AtomicLong(40_000L)
            sendScan(manager, clock, "RG00101")
            Thread.sleep(80L)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertEquals(lookupsBefore, vm.externalBarcodeLookupCount.get())

            // تغییر حالت به خرید در زمان Pause، سپس ON_RESUME -> نباید مقصد قدیمی HOME_SELL_CALCULATOR بازگردد!
            vm.setInvoiceMode(InvoiceMode.BUY)
            vm.onExternalBarcodeActivityResumed()
            assertTrue(manager.isForegroundActive())
            assertEquals(ExternalScanDestination.NONE, manager.getCurrentRoutingContext().destination)
            assertEquals(ExternalBarcodeBlockReason.UNSUPPORTED_SCREEN, manager.getCurrentRoutingContext().blockReason)

            // بازگشت به حالت فروش -> اکنون مقصد مجدداً HOME_SELL_CALCULATOR و ALLOWED است
            vm.setInvoiceMode(InvoiceMode.SELL)
            vm.syncExternalBarcodeRouting()
            assertEquals(ExternalScanDestination.HOME_SELL_CALCULATOR, manager.getCurrentRoutingContext().destination)
            assertEquals(ExternalBarcodeBlockReason.ALLOWED, manager.getCurrentRoutingContext().blockReason)
        } finally {
            clearViewModel(vm)
        }
    }

    // =========================================================================
    // HID-05: شناسایی سخت‌گیرانه دستگاه (رد VID/PID همسان با Descriptor متفاوت + رد دستگاه مجازی)
    // =========================================================================
    @Test
    fun h05_hid05_strictDeviceIdentityRejectsSameVidPidDifferentDescriptorAndVirtualDevice() {
        val clock = AtomicLong(50_000L)
        val devices = mutableMapOf<Int, ExternalScanDeviceInfo?>(
            scannerA.deviceId to scannerA,
            scannerBSameModelDifferentDescriptor.deviceId to scannerBSameModelDifferentDescriptor,
            virtualKeyboard.deviceId to virtualKeyboard
        )
        val received = CopyOnWriteArrayList<ExternalBarcodeScanEvent>()
        val manager = ExternalBarcodeManager(
            appContext = app,
            elapsedRealtimeProvider = { clock.get() },
            deviceInfoResolver = { ev -> devices[ev.deviceId] },
            onValidScan = { received.add(it) }
        )

        try {
            manager.start()
            manager.setEnabled(true)
            manager.setTestListening(true)

            // ۱. ارسال فریم F9+Enter از Virtual Keyboard در محیط تست -> ساختار Prefix/Suffix معتبر اما ثبت دستگاه رد می‌شود!
            sendScan(manager, clock, "RG00101", deviceId = KeyCharacterMap.VIRTUAL_KEYBOARD)
            val virtualTestRes = manager.uiStatus.value.lastTestResult
            assertNotNull(virtualTestRes)
            assertFalse(virtualTestRes!!.success)
            assertTrue(virtualTestRes.prefixValid)
            assertTrue(virtualTestRes.suffixValid)
            assertFalse(virtualTestRes.isHardwareDeviceRegistered)
            assertEquals(ExternalScanFailureReason.VIRTUAL_OR_UNKNOWN_DEVICE, virtualTestRes.failureReason)
            assertFalse("Virtual device must NOT verify or arm direct scanning", manager.getCurrentConfig().isVerified)
            assertFalse(manager.getCurrentConfig().isArmed)

            // ۲. ارسال فریم معتبر از دستگاه سخت‌افزاری واقعی Scanner A -> تأیید، ثبت Descriptor و فعال شدن پیش‌فرض قفل دستگاه
            clock.addAndGet(400L)
            sendScan(manager, clock, "RG00101", deviceId = scannerA.deviceId)
            val realTestRes = manager.uiStatus.value.lastTestResult
            assertNotNull(realTestRes)
            assertTrue(realTestRes!!.success)
            assertTrue(realTestRes.isHardwareDeviceRegistered)
            assertTrue(manager.getCurrentConfig().isVerified)
            assertTrue(manager.getCurrentConfig().isArmed)
            assertTrue("Registered device lock must be ON by default", manager.getCurrentConfig().requireRegisteredDevice)
            assertEquals(scannerA.descriptor, manager.getCurrentConfig().registeredDeviceDescriptor)

            // خروج از محیط تست و فعال‌سازی مقصد صفحه فروش
            manager.setTestListening(false)
            manager.updateRoutingContext(
                ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.HOME_SELL_CALCULATOR,
                    blockReason = ExternalBarcodeBlockReason.ALLOWED,
                    isSensitiveContext = false
                )
            )

            // ۳. دستگاه دوم با VID/PID دقیقاً یکسان اما Descriptor متفاوت -> باید صریحاً رد شود!
            assertFalse(
                ExternalBarcodeManager.matchesRegisteredDevice(
                    manager.getCurrentConfig(),
                    scannerBSameModelDifferentDescriptor
                )
            )
            clock.addAndGet(400L)
            sendScan(manager, clock, "RG00202", deviceId = scannerBSameModelDifferentDescriptor.deviceId)
            assertEquals("Same VID/PID with different descriptor must be rejected", 0, received.size)

            // ۴. قطع و اتصال مجدد همان دستگاه A (با deviceId جدید 99 اما همان Descriptor واقعی) -> سازگاری کامل!
            val scannerAReconnected = scannerA.copy(deviceId = 99)
            devices[99] = scannerAReconnected
            manager.onDeviceDisconnected(scannerA.deviceId)
            clock.addAndGet(400L)
            sendScan(manager, clock, "RG00101", deviceId = 99)
            assertEquals(1, received.size)
            assertEquals("RG00101", received[0].barcode)

            // ۵. تأیید مجدد شفاف دستگاه جدید B در محیط آزمایشی -> جایگزینی شفاف هویت دستگاه
            manager.setTestListening(true)
            clock.addAndGet(400L)
            sendScan(manager, clock, "RG00303", deviceId = scannerBSameModelDifferentDescriptor.deviceId)
            assertEquals(scannerBSameModelDifferentDescriptor.descriptor, manager.getCurrentConfig().registeredDeviceDescriptor)
            assertTrue(manager.uiStatus.value.lastTestResult?.guidanceMessage?.contains("تغییر کرده بود") == true)
        } finally {
            manager.release()
        }
    }

    // =========================================================================
    // HID-06: تست پنجره‌های واقعی Compose Dialog، بازیابی Window.Callback و حفظ اسکن قبلی
    // =========================================================================
    @Test
    fun h06_hid06_realComposeDialogWindowsHookInstallRestoreNoDuplicateAndProtection() {
        val clock = AtomicLong(60_000L)
        val devices = mapOf(
            scannerA.deviceId to scannerA,
            externalKeyboard.deviceId to externalKeyboard
        )
        val manager = ExternalBarcodeManager(
            appContext = app,
            elapsedRealtimeProvider = { clock.get() },
            deviceInfoResolver = { ev -> devices[ev.deviceId] }
        )
        ExternalBarcodePreferences.saveConfig(
            app,
            ExternalBarcodeConfig(
                enabled = true,
                isVerified = true,
                prefix = ExternalBarcodePrefix.F9,
                suffix = ExternalBarcodeSuffix.ENTER,
                registeredDeviceDescriptor = scannerA.descriptor,
                registeredDeviceName = scannerA.name,
                registeredVendorId = scannerA.vendorId,
                registeredProductId = scannerA.productId,
                requireRegisteredDevice = true
            )
        )
        manager.reloadConfigFromPreferences()
        manager.start()

        // تک‌فراخوانی setContent با تغییر مرحله برای تست واقعی تمام پنجره‌های Compose Dialog
        var activeStep by mutableStateOf(1)
        val pinConfirmed = AtomicBoolean(false)
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                CompositionLocalProvider(LocalExternalBarcodeManager provides manager) {
                    when (activeStep) {
                        1 -> {
                            Dialog(onDismissRequest = { activeStep = 0 }) {
                                // دو بار نصب هم‌زمان نباید زنجیره تکراری بسازد
                                ExternalBarcodeDialogWindowHook(enabled = true)
                                ExternalBarcodeDialogWindowHook(enabled = true)
                            }
                        }
                        2 -> {
                            WalletPinDialog(
                                mode = WalletPinDialogMode.UNLOCK,
                                onSuccess = { pinConfirmed.set(true) },
                                onDismiss = { activeStep = 0 }
                            )
                        }
                        3 -> {
                            SettingsBottomSheet(
                                isDarkTheme = false,
                                isGlassCardsEnabled = false,
                                selectedWallpaperPresetId = "default",
                                customWallpaperUri = null,
                                onToggleDarkTheme = {},
                                onToggleGlassCards = {},
                                onSelectWallpaperPreset = {},
                                onSelectCustomWallpaper = {},
                                externalBarcodeManager = manager,
                                onDismiss = { activeStep = 0 }
                            )
                        }
                    }
                }
            }
        }

        // ۱. بررسی عدم تکرار Callback (Depth == 1) و بازیابی دقیق Window.Callback پس از بسته شدن Dialog
        composeTestRule.waitForIdle()
        val doubleHookDialog = ShadowDialog.getLatestDialog()
        assertNotNull(doubleHookDialog)
        val doubleHookWindow = doubleHookDialog.window
        assertTrue(isExternalBarcodeWindowHookInstalled(doubleHookWindow))
        assertEquals(1, countExternalBarcodeWindowHookDepth(doubleHookWindow))

        activeStep = 0
        composeTestRule.waitForIdle()
        assertFalse(
            "Window.Callback must be restored cleanly on Dialog dispose",
            isExternalBarcodeWindowHookInstalled(doubleHookWindow)
        )

        // ۲. تست پنجره واقعی WalletPinDialog: اسکنر ثبت‌شده و فریم F9+Enter مهار می‌شوند و دیالوگ را تأیید نمی‌کنند
        manager.updateRoutingContext(
            ExternalBarcodeRoutingContext(
                destination = ExternalScanDestination.NONE,
                blockReason = ExternalBarcodeBlockReason.SENSITIVE_CONTEXT,
                isSensitiveContext = true
            )
        )
        activeStep = 2
        composeTestRule.waitForIdle()
        val pinDialog = ShadowDialog.getLatestDialog()
        assertNotNull(pinDialog)
        val pinWindow = pinDialog.window!!
        assertTrue(isExternalBarcodeWindowHookInstalled(pinWindow))
        assertEquals(1, countExternalBarcodeWindowHookDepth(pinWindow))

        // ارسال اسکن از اسکنر ثبت‌شده مستقیماً به Window.Callback واقعی پنجره WalletPinDialog
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_1, deviceId = scannerA.deviceId)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_2, deviceId = scannerA.deviceId)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_3, deviceId = scannerA.deviceId)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_4, deviceId = scannerA.deviceId)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
        assertFalse("Scanner Enter must not confirm PIN dialog", pinConfirmed.get())

        // کلید صفحه‌کلید عادی از پنجره WalletPinDialog عبور می‌کند (توسط manager مصرف نمی‌شود)
        assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_5, deviceId = externalKeyboard.deviceId)))

        activeStep = 0
        composeTestRule.waitForIdle()
        assertFalse(isExternalBarcodeWindowHookInstalled(pinWindow))

        // ۳. تست پنجره واقعی SettingsBottomSheet: نصب قلاب و اجرای تست آزمایشی از طریق Window.Callback واقعی
        manager.updateRoutingContext(
            ExternalBarcodeRoutingContext(
                destination = ExternalScanDestination.SETTINGS_TEST,
                blockReason = ExternalBarcodeBlockReason.ALLOWED,
                isSensitiveContext = false
            )
        )
        manager.setTestListening(true)
        activeStep = 3
        composeTestRule.waitForIdle()
        val settingsDialog = ShadowDialog.getLatestDialog()
        assertNotNull(settingsDialog)
        val settingsWindow = settingsDialog.window!!
        assertTrue(isExternalBarcodeWindowHookInstalled(settingsWindow))
        assertEquals(1, countExternalBarcodeWindowHookDepth(settingsWindow))
        clock.addAndGet(500L)
        assertTrue(settingsWindow.callback.dispatchKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
        assertTrue(settingsWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_R, deviceId = scannerA.deviceId, metaState = KeyEvent.META_SHIFT_ON)))
        assertTrue(settingsWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_G, deviceId = scannerA.deviceId, metaState = KeyEvent.META_SHIFT_ON)))
        assertTrue(settingsWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_7, deviceId = scannerA.deviceId)))
        assertTrue(settingsWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
        assertEquals("RG7", manager.uiStatus.value.lastTestResult?.barcode)
        assertTrue(manager.uiStatus.value.lastTestResult?.success == true)
        activeStep = 0
        composeTestRule.waitForIdle()
        assertFalse(isExternalBarcodeWindowHookInstalled(settingsWindow))
        manager.release()
    }

    @Test
    fun h07_hid06_realInventoryStocktakingBackupAndCameraModalWindows() {
        SellerProfilePreferences.setSellerMode(app, true)
        WelcomePreferences.markWelcomeAsSeen(app)
        ExternalBarcodePreferences.saveConfig(
            app,
            ExternalBarcodeConfig(
                enabled = true,
                isVerified = true,
                prefix = ExternalBarcodePrefix.F9,
                suffix = ExternalBarcodeSuffix.ENTER
            )
        )

        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            val db = AppDatabase.getInstance(app)
            val seededItem = GoldItemEntity(
                id = 101L,
                barcode = "RG55001",
                title = "گردنبند تست پنجره واقعی",
                goldType = "GOLD_18K",
                weight = 6.10,
                carat = 750,
                wagePercent = 12.0,
                quantity = 1,
                status = GoldItemEntity.STATUS_AVAILABLE,
                isActive = true
            )
            runBlocking { db.inventoryDao().insertItems(listOf(seededItem)) }

            vm.onAppForegroundChanged(true)
            vm.onExternalBarcodeActivityStarted()
            vm.onExternalBarcodeActivityResumed()
            vm.toggleSellerMode(true)
            vm.setInvoiceMode(InvoiceMode.SELL)
            vm.dismissWelcomeDialog()
            vm.syncExternalBarcodeRouting()

            var activeStep by mutableStateOf(1)
            val cameraCallbacks = AtomicInteger(0)
            var lastCameraScanned: String? = null
            vm.setInventorySheetOpen(true)

            composeTestRule.setContent {
                MyApplicationTheme(darkTheme = false) {
                    CompositionLocalProvider(LocalExternalBarcodeManager provides vm.externalBarcodeManager) {
                        when (activeStep) {
                            1 -> {
                                InventoryBottomSheet(
                                    viewModel = vm,
                                    onDismiss = { activeStep = 0 }
                                )
                            }
                            2 -> {
                                StocktakingAuditDialog(
                                    viewModel = vm,
                                    allInventory = listOf(seededItem),
                                    onDismiss = { activeStep = 0 }
                                )
                            }
                            3 -> {
                                UnifiedBackupRestoreModalDialog(
                                    viewModel = vm,
                                    allInvoices = emptyList(),
                                    allCustomers = emptyList(),
                                    onDismiss = { activeStep = 0 }
                                )
                            }
                            4 -> {
                                BarcodeScannerModal(
                                    onBarcodeScanned = { code ->
                                        cameraCallbacks.incrementAndGet()
                                        lastCameraScanned = code
                                    },
                                    onDismiss = { activeStep = 0 }
                                )
                            }
                        }
                    }
                }
            }

            // ۱. پنجره واقعی InventoryBottomSheet: نصب قلاب + اسکن مستقیم جستجو از Window.Callback واقعی
            composeTestRule.waitForIdle()
            val invDialog = ShadowDialog.getLatestDialog()
            assertNotNull(invDialog)
            val invWindow = invDialog.window!!
            assertTrue(isExternalBarcodeWindowHookInstalled(invWindow))
            assertEquals(1, countExternalBarcodeWindowHookDepth(invWindow))
            assertEquals(ExternalScanDestination.INVENTORY_LOOKUP, vm.externalBarcodeManager.getCurrentRoutingContext().destination)

            assertTrue(invWindow.callback.dispatchKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            for (ch in "RG55001") {
                val (kc, meta) = charToKeyPair(ch)
                assertTrue(invWindow.callback.dispatchKeyEvent(keyDown(kc, deviceId = scannerA.deviceId, metaState = meta)))
            }
            assertTrue(invWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            waitUntil(2500L) { vm.uiState.value.inventorySearchQuery == "RG55001" }
            assertEquals("RG55001", vm.uiState.value.inventorySearchQuery)

            activeStep = 0
            composeTestRule.waitForIdle()
            assertFalse(isExternalBarcodeWindowHookInstalled(invWindow))

            // ۲. پنجره واقعی StocktakingAuditDialog: اسکن مستقیم و اسکن عمدی مجدد پس از ۱۸۰ms
            activeStep = 2
            composeTestRule.waitForIdle()
            val stockDialog = ShadowDialog.getLatestDialog()
            assertNotNull(stockDialog)
            val stockWindow = stockDialog.window!!
            assertTrue(isExternalBarcodeWindowHookInstalled(stockWindow))
            assertEquals(1, countExternalBarcodeWindowHookDepth(stockWindow))
            assertEquals(ExternalScanDestination.INVENTORY_STOCKTAKING, vm.externalBarcodeManager.getCurrentRoutingContext().destination)

            assertTrue(stockWindow.callback.dispatchKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            for (ch in "RG55001") {
                val (kc, meta) = charToKeyPair(ch)
                assertTrue(stockWindow.callback.dispatchKeyEvent(keyDown(kc, deviceId = scannerA.deviceId, metaState = meta)))
            }
            assertTrue(stockWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            composeTestRule.waitForIdle()

            // اسکن عمدی مجدد پس از 220ms نباید به اشتباه به‌عنوان Bounce سخت‌افزاری حذف شود
            Thread.sleep(220L)
            assertTrue(stockWindow.callback.dispatchKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            for (ch in "RG55001") {
                val (kc, meta) = charToKeyPair(ch)
                assertTrue(stockWindow.callback.dispatchKeyEvent(keyDown(kc, deviceId = scannerA.deviceId, metaState = meta)))
            }
            assertTrue(stockWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            composeTestRule.waitForIdle()
            activeStep = 0
            vm.setInventorySheetOpen(false)
            composeTestRule.waitForIdle()
            assertFalse(isExternalBarcodeWindowHookInstalled(stockWindow))

            // ۳. پنجره واقعی UnifiedBackupRestoreModalDialog: نصب قلاب و مهار فریم بارکدخوان بدون تأیید ناخواسته دیالوگ
            activeStep = 3
            composeTestRule.waitForIdle()
            val backupDialog = ShadowDialog.getLatestDialog()
            assertNotNull(backupDialog)
            val backupWindow = backupDialog.window!!
            assertTrue(isExternalBarcodeWindowHookInstalled(backupWindow))
            assertEquals(1, countExternalBarcodeWindowHookDepth(backupWindow))
            assertTrue(vm.externalBarcodeManager.getCurrentRoutingContext().isSensitiveContext)
            val lookupsBeforeBackupScan = vm.externalBarcodeLookupCount.get()
            assertTrue(backupWindow.callback.dispatchKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(backupWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_1, deviceId = scannerA.deviceId)))
            assertTrue(backupWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            assertEquals(lookupsBeforeBackupScan, vm.externalBarcodeLookupCount.get())
            activeStep = 0
            composeTestRule.waitForIdle()
            assertFalse(isExternalBarcodeWindowHookInstalled(backupWindow))

            // ۴. پنجره واقعی BarcodeScannerModal: باز بودن دوربین مسیر مستقیم را مسدود می‌کند، قلاب اضافی نصب نمی‌شود و مسیر دوربین/ورود دستی بدون تداخل کار می‌کند
            Shadows.shadowOf(app).denyPermissions(android.Manifest.permission.CAMERA)
            vm.onCameraScannerVisibilityChanged(true)
            activeStep = 4
            composeTestRule.waitForIdle()
            val cameraDialog = ShadowDialog.getLatestDialog()
            assertNotNull(cameraDialog)
            val cameraWindow = cameraDialog.window!!
            assertFalse(
                "BarcodeScannerModal must not install ExternalBarcodeDialogWindowHook so camera/manual input stays completely isolated",
                isExternalBarcodeWindowHookInstalled(cameraWindow)
            )
            assertEquals(
                ExternalBarcodeBlockReason.CAMERA_SCANNER_OPEN,
                vm.externalBarcodeManager.getCurrentRoutingContext().blockReason
            )
            composeTestRule.onNodeWithText("ورود دستی یا با بارکدخوان فیزیکی").assertIsDisplayed()

            // هنگام باز بودن BarcodeScannerModal، بارکدخوان خارجی مسیر مستقیم را تحریک نمی‌کند و کلید عادی برای ورود دستی آزاد است
            val lookupsBeforeCam = vm.externalBarcodeLookupCount.get()
            vm.externalBarcodeManager.onKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId))
            for (ch in "RG55001") {
                val (kc, meta) = charToKeyPair(ch)
                vm.externalBarcodeManager.onKeyEvent(keyDown(kc, deviceId = scannerA.deviceId, metaState = meta))
            }
            vm.externalBarcodeManager.onKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId))
            assertEquals(lookupsBeforeCam, vm.externalBarcodeLookupCount.get())
            assertFalse(
                "Normal keyboard key must pass through untouched for manual barcode input in BarcodeScannerModal",
                vm.externalBarcodeManager.onKeyEvent(keyDown(KeyEvent.KEYCODE_R, deviceId = externalKeyboard.deviceId))
            )

            // مسیر فعلی دوربین/ورود دستی (populateFieldsFromBarcode) همچنان بدون افت و بدون تداخل کار می‌کند
            activeStep = 0
            vm.onCameraScannerVisibilityChanged(false)
            composeTestRule.waitForIdle()
            vm.populateFieldsFromBarcode("RG55001")
            waitUntil(2500L) { vm.matchedScannedInventoryItem.value?.barcode == "RG55001" }
            assertEquals("RG55001", vm.matchedScannedInventoryItem.value?.barcode)
            assertEquals("6.1", vm.uiState.value.weightInput)
            assertEquals(lookupsBeforeCam, vm.externalBarcodeLookupCount.get())
        } finally {
            clearViewModel(vm)
        }
    }

    // =========================================================================
    // HID-07: تطابق دقیق ثابت‌های سورس و سازگاری با تمام بارکدها و سریال‌های GoldBarcodeUtil
    // =========================================================================
    @Test
    fun h08_hid07_constantsAndGoldBarcodeUtilCompatibility() {
        // اثبات مقادیر دقیق فعلی در سورس (تطبیق کامل گزارش با سورس)
        assertEquals(2, ExternalBarcodeManager.MIN_BARCODE_LENGTH)
        assertEquals(64, ExternalBarcodeManager.MAX_BARCODE_LENGTH)
        assertEquals(450L, ExternalBarcodeManager.INTER_KEY_TIMEOUT_MS)
        assertEquals(2500L, ExternalBarcodeManager.TOTAL_SCAN_TIMEOUT_MS)
        assertEquals(180L, ExternalBarcodeManager.DUPLICATE_HARDWARE_DEBOUNCE_MS)

        val clock = AtomicLong(80_000L)
        val received = CopyOnWriteArrayList<ExternalBarcodeScanEvent>()
        val manager = createArmedManager(clock, received = received)
        try {
            val generatedSamples = listOf(
                GoldBarcodeUtil.generateStructuredBarcode("انگشتر", "انگشتر ۱۸ عیار", parentId = 1L, partNumber = 1),
                GoldBarcodeUtil.generateStructuredBarcode("سکه پارسیان", "پارسیان ۱ گرمی", parentId = 15L, partNumber = 3),
                GoldBarcodeUtil.generateStructuredBarcode("شمش", "شمش ۵ گرمی", parentId = 1250L, partNumber = 12),
                GoldBarcodeUtil.generateStructuredBarcode("آبشده", "آبشده نقدی", parentId = 42L, partNumber = 105),
                GoldBarcodeUtil.generateUniqueBarcode("النگو", "النگو تراش"),
                "01", // حداقل طول مجاز ۲ کاراکتر با صفر ابتدایی
                "000RG-12/34_A.5+6#7", // حفظ دقیق صفر ابتدایی و علائم مجاز Code128
                "A".repeat(ExternalBarcodeManager.MAX_BARCODE_LENGTH) // حداکثر طول ۶۴ کاراکتر
            )
            generatedSamples.forEach { sample ->
                clock.addAndGet(300L)
                sendScan(manager, clock, sample, stepMs = 5L)
            }
            assertEquals(generatedSamples.size, received.size)
            generatedSamples.forEachIndexed { idx, expected ->
                assertEquals(expected, received[idx].barcode)
            }
        } finally {
            manager.release()
        }
    }

    @Test
    fun h09_hid04_mainActivityRealLifecycleOnResumeOnPauseWithoutOnStop() {
        SellerProfilePreferences.setSellerMode(app, true)
        WelcomePreferences.markWelcomeAsSeen(app)
        ExternalBarcodePreferences.saveConfig(
            app,
            ExternalBarcodeConfig(
                enabled = true,
                isVerified = true,
                prefix = ExternalBarcodePrefix.F9,
                suffix = ExternalBarcodeSuffix.ENTER
            )
        )
        val controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        try {
            val activity = controller.get()
            val vmField = MainActivity::class.java.getDeclaredField("viewModel\$delegate")
            vmField.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            val vm = (vmField.get(activity) as Lazy<GoldCalculatorViewModel>).value
            waitForViewModelReady(vm)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.dismissWelcomeDialog()
            vm.setInvoiceMode(InvoiceMode.SELL)
            vm.syncExternalBarcodeRouting()

            assertTrue(vm.externalBarcodeManager.isForegroundActive())
            assertEquals(
                ExternalScanDestination.HOME_SELL_CALCULATOR,
                vm.externalBarcodeManager.getCurrentRoutingContext().destination
            )

            // فقط onPause بدون onStop روی MainActivity واقعی
            controller.pause()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertFalse(vm.externalBarcodeManager.isForegroundActive())
            assertEquals(
                ExternalBarcodeBlockReason.NOT_FOREGROUND,
                vm.externalBarcodeManager.getCurrentRoutingContext().blockReason
            )

            // بازگشت با onResume روی MainActivity واقعی
            controller.resume()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertTrue(vm.externalBarcodeManager.isForegroundActive())
            assertEquals(
                ExternalScanDestination.HOME_SELL_CALCULATOR,
                vm.externalBarcodeManager.getCurrentRoutingContext().destination
            )
        } finally {
            controller.pause().stop().destroy()
        }
    }

    // =========================================================================
    // کمک‌کننده مشترک برای رندر TextField مالی واقعی دارای Focus و شبیه‌سازی دقیق dispatchKeyEvent
    // =========================================================================
    private fun mountFocusedFinancialField(
        initialValue: String,
        manager: ExternalBarcodeManager,
        onUnconsumedKeyUp: (KeyEvent) -> Unit = {}
    ): Pair<() -> String, (KeyEvent) -> Boolean> {
        var fieldValue by mutableStateOf(initialValue)
        val focusRequester = FocusRequester()
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                OutlinedTextField(
                    value = fieldValue,
                    onValueChange = { fieldValue = it },
                    modifier = Modifier
                        .focusRequester(focusRequester)
                        .testTag("focused_financial_field")
                )
            }
        }
        composeTestRule.runOnIdle { focusRequester.requestFocus() }
        composeTestRule.waitForIdle()

        val dispatch: (KeyEvent) -> Boolean = { event ->
            val consumed = manager.onKeyEvent(event)
            if (!consumed) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    val ch = ExternalBarcodeManager.extractPrintableAsciiChar(event)
                    if (ch != null) {
                        fieldValue += ch
                    }
                } else if (event.action == KeyEvent.ACTION_UP) {
                    onUnconsumedKeyUp(event)
                }
            }
            consumed
        }
        return ({ fieldValue }) to dispatch
    }

    // =========================================================================
    // HID-02 تکمیلی — تست ۱: Timeout زمان‌بندی‌شده (Callback واقعی پس از 450ms) + رسیدن اعداد باقی‌مانده و Enter
    // =========================================================================
    @Test
    fun h10_hid02_scheduledTimeoutCallbackBlocksRemainingDigitsAndEnterFromFocusedFinancialField() {
        val clock = AtomicLong(100_000L)
        val scheduler = FakeTimeoutScheduler()
        val received = CopyOnWriteArrayList<ExternalBarcodeScanEvent>()
        val manager = createArmedManager(clock, scheduler = scheduler, received = received)
        val leakedKeyUps = mutableListOf<Int>()
        val (getFieldValue, dispatch) = mountFocusedFinancialField("12.50", manager) { ev ->
            leakedKeyUps += ev.keyCode
        }

        try {
            val valueBefore = getFieldValue()
            assertEquals("12.50", valueBefore)

            // شروع اسکن با F9 و دریافت چند کاراکتر
            assertTrue(dispatch(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            clock.addAndGet(15L)
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_R, metaState = KeyEvent.META_SHIFT_ON, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(KeyEvent.KEYCODE_R, metaState = KeyEvent.META_SHIFT_ON, deviceId = scannerA.deviceId)))
            clock.addAndGet(15L)
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_G, metaState = KeyEvent.META_SHIFT_ON, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(KeyEvent.KEYCODE_G, metaState = KeyEvent.META_SHIFT_ON, deviceId = scannerA.deviceId)))
            assertNotNull(scheduler.scheduledAction)

            // اجرای واقعی Callback مربوط به Timeout پس از 450ms
            clock.addAndGet(ExternalBarcodeManager.INTER_KEY_TIMEOUT_MS + 10L)
            scheduler.fireNow()
            assertTrue(manager.isBufferEmpty())
            assertTrue("Post-timeout guard must stay active for registered scanner", manager.hasPostTimeoutTailGuard())
            assertEquals(0, received.size)

            // رسیدن اعداد باقی‌مانده همان اسکن و Enter پس از Timeout
            for (ch in "98765") {
                clock.addAndGet(10L)
                val (kc, meta) = charToKeyPair(ch)
                assertTrue("Remaining char '$ch' after scheduled timeout must be consumed", dispatch(keyDown(kc, metaState = meta, deviceId = scannerA.deviceId)))
                assertTrue(dispatch(keyUp(kc, metaState = meta, deviceId = scannerA.deviceId)))
            }
            clock.addAndGet(10L)
            assertTrue("Trailing Enter after scheduled timeout must be consumed", dispatch(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            assertTrue("Trailing Enter ACTION_UP must be consumed", dispatch(keyUp(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))

            composeTestRule.waitForIdle()
            assertEquals("Financial TextField must not change after scheduled timeout tail", valueBefore, getFieldValue())
            assertTrue("No scanner KeyUp should leak to UI", leakedKeyUps.isEmpty())
            assertEquals(0, received.size)
            assertTrue(manager.isBufferEmpty())
            assertFalse("Suffix must cleanly clear post-timeout guard", manager.hasPostTimeoutTailGuard())
        } finally {
            manager.release()
        }
    }

    // =========================================================================
    // HID-02 تکمیلی — تست ۲: Timeout با تشخیص interGap بدون اجرای Callback زمان‌بندی‌شده
    // =========================================================================
    @Test
    fun h11_hid02_interGapTimeoutWithoutScheduledCallbackBlocksRemainingDigitsAndEnter() {
        val clock = AtomicLong(110_000L)
        val scheduler = FakeTimeoutScheduler()
        val received = CopyOnWriteArrayList<ExternalBarcodeScanEvent>()
        val manager = createArmedManager(clock, scheduler = scheduler, received = received)
        val leakedKeyUps = mutableListOf<Int>()
        val (getFieldValue, dispatch) = mountFocusedFinancialField("12.50", manager) { ev ->
            leakedKeyUps += ev.keyCode
        }

        try {
            val valueBefore = getFieldValue()

            assertTrue(dispatch(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            clock.addAndGet(12L)
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_C, metaState = KeyEvent.META_SHIFT_ON, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(KeyEvent.KEYCODE_C, metaState = KeyEvent.META_SHIFT_ON, deviceId = scannerA.deviceId)))

            // بدون اجرای scheduler.fireNow()! صرفاً فاصله interGap > 450ms هنگام رسیدن کاراکتر بعدی
            clock.addAndGet(ExternalBarcodeManager.INTER_KEY_TIMEOUT_MS + 35L)
            for (ch in "43210") {
                val (kc, meta) = charToKeyPair(ch)
                assertTrue("Late char '$ch' detected via interGap must be consumed", dispatch(keyDown(kc, metaState = meta, deviceId = scannerA.deviceId)))
                assertTrue(dispatch(keyUp(kc, metaState = meta, deviceId = scannerA.deviceId)))
                clock.addAndGet(10L)
            }
            assertTrue(manager.isSuppressingTail())
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))

            composeTestRule.waitForIdle()
            assertEquals("Financial TextField must stay unchanged on interGap timeout", valueBefore, getFieldValue())
            assertTrue(leakedKeyUps.isEmpty())
            assertEquals(0, received.size)
            assertTrue(manager.isBufferEmpty())
            assertFalse(manager.hasPostTimeoutTailGuard())
        } finally {
            manager.release()
        }
    }

    // =========================================================================
    // HID-02 تکمیلی — تست ۳: رسیدن کاراکترهای دیررس پس از ورود به SUPPRESSING_TAIL و انقضای Timeout آن
    // =========================================================================
    @Test
    fun h12_hid02_lateCharsAfterSuppressingTailTimeoutExpiresNeverLeakToFinancialField() {
        val clock = AtomicLong(120_000L)
        val scheduler = FakeTimeoutScheduler()
        val received = CopyOnWriteArrayList<ExternalBarcodeScanEvent>()
        val manager = createArmedManager(clock, scheduler = scheduler, received = received)
        val leakedKeyUps = mutableListOf<Int>()
        val (getFieldValue, dispatch) = mountFocusedFinancialField("12.50", manager) { ev ->
            leakedKeyUps += ev.keyCode
        }

        try {
            val valueBefore = getFieldValue()

            // ورود به SUPPRESSING_TAIL بر اثر کاراکتر نامعتبر در میانه اسکن
            assertTrue(dispatch(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_1, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_F5, deviceId = scannerA.deviceId))) // نامعتبر -> SUPPRESSING_TAIL
            assertTrue(manager.isSuppressingTail())

            // انقضای Timeout مربوط به SUPPRESSING_TAIL پس از 450ms
            clock.addAndGet(ExternalBarcodeManager.INTER_KEY_TIMEOUT_MS + 20L)
            scheduler.fireNow()
            assertTrue(manager.isBufferEmpty())
            assertFalse(manager.isSuppressingTail())
            assertTrue("Registered scanner post-timeout guard must survive SUPPRESSING_TAIL timeout", manager.hasPostTimeoutTailGuard())

            // رسیدن کاراکترهای بسیار دیررس (700ms پس از انقضای SUPPRESSING_TAIL) از همان بارکدخوان ثبت‌شده
            clock.addAndGet(700L)
            for (ch in "99887") {
                val (kc, meta) = charToKeyPair(ch)
                assertTrue("Late char '$ch' after SUPPRESSING_TAIL expiry must not leak", dispatch(keyDown(kc, metaState = meta, deviceId = scannerA.deviceId)))
                assertTrue(dispatch(keyUp(kc, metaState = meta, deviceId = scannerA.deviceId)))
                clock.addAndGet(15L)
            }
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))

            composeTestRule.waitForIdle()
            assertEquals("Financial TextField must stay completely unchanged", valueBefore, getFieldValue())
            assertTrue(leakedKeyUps.isEmpty())
            assertEquals(0, received.size)
            assertTrue(manager.isBufferEmpty())
            assertFalse(manager.hasPostTimeoutTailGuard())
        } finally {
            manager.release()
        }
    }

    // =========================================================================
    // HID-02 تکمیلی — تست ۴: گذارهای متوالی ON_PAUSE -> ON_STOP، تغییر Context/Prefix/Suffix و عدم نشت KeyUp
    // =========================================================================
    @Test
    fun h13_hid02_onPauseThenOnStopAndSequentialTransitionsPreserveTailSuppressionAndAbsorbKeyUps() {
        val clock = AtomicLong(130_000L)
        val scheduler = FakeTimeoutScheduler()
        val received = CopyOnWriteArrayList<ExternalBarcodeScanEvent>()
        val manager = createArmedManager(clock, scheduler = scheduler, received = received)
        val leakedKeyUps = mutableListOf<Int>()
        val (getFieldValue, dispatch) = mountFocusedFinancialField("12.50", manager) { ev ->
            leakedKeyUps += ev.keyCode
        }

        try {
            val valueBefore = getFieldValue()

            // ۱. شروع اسکن و سپس گذار متوالی ON_PAUSE -> ON_STOP پیش از رسیدن F9 ACTION_UP و بقیه کاراکترها
            assertTrue(dispatch(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            clock.addAndGet(10L)
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_R, metaState = KeyEvent.META_SHIFT_ON, deviceId = scannerA.deviceId)))

            manager.onActivityPaused()
            assertTrue("ON_PAUSE mid-scan must enter SUPPRESSING_TAIL", manager.isSuppressingTail())

            // فراخوانی بلافاصله ON_STOP نباید SUPPRESSING_TAIL را زودهنگام پاک کند!
            manager.stop()
            assertTrue("ON_STOP immediately after ON_PAUSE must preserve SUPPRESSING_TAIL", manager.isSuppressingTail())
            assertTrue("F9 ACTION_UP after ON_PAUSE->ON_STOP must be absorbed", dispatch(keyUp(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))

            // گذارهای متوالی اضافی (تغییر Context، تغییر Suffix به TAB، غیرفعال‌سازی) نیز نباید محافظت را حذف کنند
            manager.updateRoutingContext(
                ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.NONE,
                    blockReason = ExternalBarcodeBlockReason.NOT_FOREGROUND,
                    isSensitiveContext = false
                )
            )
            manager.setSuffix(ExternalBarcodeSuffix.TAB)
            manager.setPrefix(ExternalBarcodePrefix.F10)
            manager.setEnabled(false)
            assertTrue("Sequential transitions must keep SUPPRESSING_TAIL intact", manager.isSuppressingTail())

            // باقی‌مانده اسکن (با پسوند قدیمی ENTER که هنگام شروع اسکن فعال بود!) باید کاملاً مهار شود
            for (ch in "54321") {
                clock.addAndGet(10L)
                val (kc, meta) = charToKeyPair(ch)
                assertTrue(dispatch(keyDown(kc, metaState = meta, deviceId = scannerA.deviceId)))
                assertTrue(dispatch(keyUp(kc, metaState = meta, deviceId = scannerA.deviceId)))
            }
            clock.addAndGet(10L)
            assertTrue("Original ENTER suffix must terminate suppressed tail even after suffix changed to TAB", dispatch(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            assertTrue("ENTER ACTION_UP must still be absorbed even while disabled", dispatch(keyUp(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))

            composeTestRule.waitForIdle()
            assertEquals("Financial TextField must be untouched across ON_PAUSE->ON_STOP transitions", valueBefore, getFieldValue())
            assertTrue("No Prefix/Suffix KeyUp may leak across transitions", leakedKeyUps.isEmpty())
            assertEquals(0, received.size)
            assertTrue(manager.isBufferEmpty())
            assertFalse(manager.hasPostTimeoutTailGuard())
        } finally {
            manager.release()
        }
    }

    // =========================================================================
    // HID-02 تکمیلی — تست ۵: شروع بدون گیرکردن اسکن معتبر جدید پس از Timeout و حین SUPPRESSING_TAIL
    // =========================================================================
    @Test
    fun h14_hid02_validNewScanStartsCleanlyAfterTimeoutAndDuringSuppressingTail() {
        val clock = AtomicLong(140_000L)
        val scheduler = FakeTimeoutScheduler()
        val received = CopyOnWriteArrayList<ExternalBarcodeScanEvent>()
        val manager = createArmedManager(clock, scheduler = scheduler, received = received)
        val (getFieldValue, dispatch) = mountFocusedFinancialField("12.50", manager)

        try {
            val valueBefore = getFieldValue()

            // الف) Timeout با Callback زمان‌بندی‌شده -> سپس اسکن معتبر جدید با F9 بلافاصله پذیرفته شود
            assertTrue(dispatch(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_1, deviceId = scannerA.deviceId)))
            clock.addAndGet(ExternalBarcodeManager.INTER_KEY_TIMEOUT_MS + 25L)
            scheduler.fireNow()
            assertTrue(manager.hasPostTimeoutTailGuard())

            clock.addAndGet(20L)
            assertTrue(dispatch(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            for (ch in "RG10001") {
                clock.addAndGet(8L)
                val (kc, meta) = charToKeyPair(ch)
                assertTrue(dispatch(keyDown(kc, metaState = meta, deviceId = scannerA.deviceId)))
                assertTrue(dispatch(keyUp(kc, metaState = meta, deviceId = scannerA.deviceId)))
            }
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            assertEquals(1, received.size)
            assertEquals("RG10001", received[0].barcode)

            // ب) ورود به SUPPRESSING_TAIL (بدون رسیدن Enter و بدون انتظار Timeout) -> اسکن معتبر جدید با F9 در آن گیر نکند!
            clock.addAndGet(300L)
            assertTrue(dispatch(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_F5, deviceId = scannerA.deviceId))) // نامعتبر -> SUPPRESSING_TAIL
            assertTrue(manager.isSuppressingTail())
            clock.addAndGet(30L)
            assertTrue(dispatch(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            for (ch in "CP20002") {
                clock.addAndGet(8L)
                val (kc, meta) = charToKeyPair(ch)
                assertTrue(dispatch(keyDown(kc, metaState = meta, deviceId = scannerA.deviceId)))
                assertTrue(dispatch(keyUp(kc, metaState = meta, deviceId = scannerA.deviceId)))
            }
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            assertEquals(2, received.size)
            assertEquals("CP20002", received[1].barcode)

            // ج) تشخیص interGap > 450ms روی Prefix جدید بدون اجرای Callback زمان‌بندی‌شده -> اسکن جدید سالم دریافت شود
            clock.addAndGet(300L)
            assertTrue(dispatch(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_9, deviceId = scannerA.deviceId)))
            clock.addAndGet(ExternalBarcodeManager.INTER_KEY_TIMEOUT_MS + 40L) // بدون scheduler.fireNow()
            assertTrue(dispatch(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            for (ch in "RG30003") {
                clock.addAndGet(8L)
                val (kc, meta) = charToKeyPair(ch)
                assertTrue(dispatch(keyDown(kc, metaState = meta, deviceId = scannerA.deviceId)))
                assertTrue(dispatch(keyUp(kc, metaState = meta, deviceId = scannerA.deviceId)))
            }
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))

            composeTestRule.waitForIdle()
            assertEquals(3, received.size)
            assertEquals("RG30003", received[2].barcode)
            assertEquals("Financial TextField must remain untouched across all recoveries", valueBefore, getFieldValue())
            assertTrue(manager.isBufferEmpty())
            assertFalse(manager.hasPostTimeoutTailGuard())
        } finally {
            manager.release()
        }
    }

    // =========================================================================
    // HID-02 تکمیلی — تست ۶: تایپ هم‌زمان با کیبورد عادی و بارکدخوان ثبت‌شده (عدم قفل کیبورد و عدم نشت اسکنر)
    // =========================================================================
    @Test
    fun h15_hid02_concurrentNormalKeyboardTypingAndRegisteredScannerTimeoutNeverLockOrLeak() {
        val clock = AtomicLong(150_000L)
        val scheduler = FakeTimeoutScheduler()
        val received = CopyOnWriteArrayList<ExternalBarcodeScanEvent>()
        val manager = createArmedManager(clock, scheduler = scheduler, received = received)
        val (getFieldValue, dispatch) = mountFocusedFinancialField("12.", manager)

        try {
            // شروع اسکن ناقص از بارکدخوان ثبت‌شده
            assertTrue(dispatch(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(ExternalBarcodePrefix.F9.keyCode, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_R, metaState = KeyEvent.META_SHIFT_ON, deviceId = scannerA.deviceId)))

            // تایپ هم‌زمان کاراکتر '5' از کیبورد عادی حین CAPTURING -> باید آزاد عبور کند
            assertFalse(dispatch(keyDown(KeyEvent.KEYCODE_5, deviceId = externalKeyboard.deviceId)))
            assertFalse(dispatch(keyUp(KeyEvent.KEYCODE_5, deviceId = externalKeyboard.deviceId)))
            assertEquals("12.5", getFieldValue())

            // انقضای Timeout بارکدخوان ثبت‌شده و تایپ هم‌زمان کاراکتر '7' از کیبورد عادی حین postTimeoutTailGuard
            clock.addAndGet(ExternalBarcodeManager.INTER_KEY_TIMEOUT_MS + 20L)
            scheduler.fireNow()
            assertTrue(manager.hasPostTimeoutTailGuard())
            assertFalse("Normal keyboard must never be locked by post-timeout guard", dispatch(keyDown(KeyEvent.KEYCODE_7, deviceId = externalKeyboard.deviceId)))
            assertFalse(dispatch(keyUp(KeyEvent.KEYCODE_7, deviceId = externalKeyboard.deviceId)))
            assertEquals("12.57", getFieldValue())

            // رسیدن باقیمانده دیررس از بارکدخوان ثبت‌شده در میانه تایپ کاربر -> باید مهار شود و به TextField نشت نکند
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_9, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(KeyEvent.KEYCODE_9, deviceId = scannerA.deviceId)))
            assertTrue(manager.isSuppressingTail())

            // تایپ کاراکتر '3' از کیبورد عادی دقیقاً در حین SUPPRESSING_TAIL -> باید آزاد عبور کند
            assertFalse("Normal keyboard must never be locked during SUPPRESSING_TAIL", dispatch(keyDown(KeyEvent.KEYCODE_3, deviceId = externalKeyboard.deviceId)))
            assertFalse(dispatch(keyUp(KeyEvent.KEYCODE_3, deviceId = externalKeyboard.deviceId)))
            assertEquals("12.573", getFieldValue())

            // پایان باقیمانده اسکنر ثبت‌شده با Enter -> مهار شود و هیچ تأثیری روی TextField نگذارد
            assertTrue(dispatch(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))
            assertTrue(dispatch(keyUp(KeyEvent.KEYCODE_ENTER, deviceId = scannerA.deviceId)))

            composeTestRule.waitForIdle()
            assertEquals("Only normal keyboard digits (5,7,3) may appear in financial TextField", "12.573", getFieldValue())
            assertEquals(0, received.size)
            assertTrue(manager.isBufferEmpty())
            assertFalse(manager.hasPostTimeoutTailGuard())
        } finally {
            manager.release()
        }
    }
}
