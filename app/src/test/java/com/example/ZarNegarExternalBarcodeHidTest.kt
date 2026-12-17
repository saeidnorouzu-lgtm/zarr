package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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
import com.example.ui.components.ExternalBarcodeSettingsSection
import com.example.ui.screens.HomeScreen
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

/**
 * مجموعه تست‌های جامع و اختصاصی پشتیبانی بارکدخوان خارجی HID Keyboard (بخش ۱۳):
 * - دریافت بارکد (Prefix/Suffix، صفر ابتدایی، علائم، ناقص، Timeout، KeyRepeat، طول اضافی، قطع اتصال، تکراری/عمدی، دستگاه ثبت‌شده/ناشناس)
 * - عدم تداخل با صفحه‌کلید عادی (وزن، قیمت، تعداد، اجرت، سود، مالیات، تخفیف، شرح، رمز، تایپ سریع، Enter، Backspace، کلیدهای جهت)
 * - حفظ کامل سیستم اسکن فعلی (دوربین، ورود دستی، نامعتبر، ناموجود، مبهم، سریال فروخته‌شده، فاقد موجودی، قفل تعداد و وزن)
 * - Lifecycle و Context (Portrait/Landscape، گوشی/تبلت، Sheetها، قفل/PIN، ON_PAUSE/ON_STOP، تغییر Context میانه اسکن، قبل از StartupState.Ready)
 * - ایمنی مالی (تکمیل صحیح مشخصات، عدم صدور خودکار فاکتور، عدم تغییر موجودی، حفظ financialMutex، نبود Race Condition)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarExternalBarcodeHidTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application

    private class FakeTimeoutScheduler : ScanTimeoutScheduler {
        var scheduledAction: (() -> Unit)? = null
        var lastDelayMs: Long = -1L
        var cancelCount: Int = 0

        override fun schedule(delayMs: Long, action: () -> Unit) {
            lastDelayMs = delayMs
            scheduledAction = action
        }

        override fun cancel() {
            scheduledAction = null
            cancelCount++
        }

        fun fireNow() {
            val action = scheduledAction
            scheduledAction = null
            action?.invoke()
        }
    }

    private val registeredScanner = ExternalScanDeviceInfo(
        deviceId = 42,
        name = "Netum Bluetooth HID Scanner",
        descriptor = "bt:hid:netum:001122334455",
        vendorId = 0x05E0,
        productId = 0x1200,
        isVirtual = false,
        isExternal = true
    )

    private val otherExternalKeyboard = ExternalScanDeviceInfo(
        deviceId = 77,
        name = "Logitech Bluetooth Keyboard",
        descriptor = "bt:hid:logitech:aabbccddeeff",
        vendorId = 0x046D,
        productId = 0xB342,
        isVirtual = false,
        isExternal = true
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
            map["ext_bc_test"] = vm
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

    private fun waitUntil(timeoutMs: Long = 3000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(10L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun keyDown(keyCode: Int, metaState: Int = 0, deviceId: Int = 42, repeat: Int = 0): KeyEvent {
        return KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, repeat, metaState, deviceId, 0)
    }

    private fun keyUp(keyCode: Int, metaState: Int = 0, deviceId: Int = 42): KeyEvent {
        return KeyEvent(0L, 0L, KeyEvent.ACTION_UP, keyCode, 0, metaState, deviceId, 0)
    }

    private fun charToKeySpec(ch: Char): Pair<Int, Int> = when (ch) {
        in '0'..'9' -> (KeyEvent.KEYCODE_0 + (ch - '0')) to 0
        in 'a'..'z' -> (KeyEvent.KEYCODE_A + (ch - 'a')) to 0
        in 'A'..'Z' -> (KeyEvent.KEYCODE_A + (ch - 'A')) to KeyEvent.META_SHIFT_ON
        '-' -> KeyEvent.KEYCODE_MINUS to 0
        '_' -> KeyEvent.KEYCODE_MINUS to KeyEvent.META_SHIFT_ON
        '.' -> KeyEvent.KEYCODE_PERIOD to 0
        '/' -> KeyEvent.KEYCODE_SLASH to 0
        '+' -> KeyEvent.KEYCODE_EQUALS to KeyEvent.META_SHIFT_ON
        '=' -> KeyEvent.KEYCODE_EQUALS to 0
        ':' -> KeyEvent.KEYCODE_SEMICOLON to KeyEvent.META_SHIFT_ON
        '#' -> KeyEvent.KEYCODE_POUND to 0
        '*' -> KeyEvent.KEYCODE_STAR to 0
        ' ' -> KeyEvent.KEYCODE_SPACE to 0
        else -> KeyEvent.KEYCODE_UNKNOWN to 0
    }

    private fun sendBarcodeScan(
        manager: ExternalBarcodeManager,
        clock: AtomicLong,
        payload: String,
        prefixKeyCode: Int? = ExternalBarcodePrefix.F9.keyCode,
        suffixKeyCode: Int? = KeyEvent.KEYCODE_ENTER,
        deviceId: Int = 42,
        stepMs: Long = 6L
    ): List<Boolean> {
        val consumed = mutableListOf<Boolean>()
        if (prefixKeyCode != null) {
            consumed += manager.onKeyEvent(keyDown(prefixKeyCode, deviceId = deviceId))
            consumed += manager.onKeyEvent(keyUp(prefixKeyCode, deviceId = deviceId))
            clock.addAndGet(stepMs)
        }
        for (ch in payload) {
            val (code, meta) = charToKeySpec(ch)
            consumed += manager.onKeyEvent(keyDown(code, metaState = meta, deviceId = deviceId))
            consumed += manager.onKeyEvent(keyUp(code, metaState = meta, deviceId = deviceId))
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
        requireDevice: Boolean = true,
        prefix: ExternalBarcodePrefix = ExternalBarcodePrefix.F9,
        suffix: ExternalBarcodeSuffix = ExternalBarcodeSuffix.ENTER,
        destination: ExternalScanDestination = ExternalScanDestination.HOME_SELL_CALCULATOR,
        received: MutableList<ExternalBarcodeScanEvent> = CopyOnWriteArrayList()
    ): ExternalBarcodeManager {
        ExternalBarcodePreferences.saveConfig(
            app,
            ExternalBarcodeConfig(
                enabled = true,
                isVerified = true,
                prefix = prefix,
                suffix = suffix,
                registeredDeviceDescriptor = registeredScanner.descriptor,
                registeredDeviceName = registeredScanner.name,
                registeredVendorId = registeredScanner.vendorId,
                registeredProductId = registeredScanner.productId,
                requireRegisteredDevice = requireDevice
            )
        )
        val devices = mapOf(
            registeredScanner.deviceId to registeredScanner,
            otherExternalKeyboard.deviceId to otherExternalKeyboard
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
                    destination = destination,
                    blockReason = ExternalBarcodeBlockReason.ALLOWED,
                    isSensitiveContext = false
                )
            )
        }
    }

    // -------------------------------------------------------------------------
    // ۱. تست‌های دریافت بارکد (Prefix/Suffix، صفر ابتدایی، علائم، Timeout، Repeat، طول اضافی، قطع اتصال، دستگاه ثبت‌شده)
    // -------------------------------------------------------------------------

    @Test
    fun t01_validPrefixSuffixLeadingZerosSymbolsAndAlternatePrefixTab() {
        val clock = AtomicLong(1_000L)
        val received = mutableListOf<ExternalBarcodeScanEvent>()
        val manager = createArmedManager(clock, received = received)

        // بارکد دارای صفرهای ابتدایی، حروف بزرگ و کوچک و علائم معتبر
        sendBarcodeScan(manager, clock, "00042-CP_01/a.9")
        assertEquals(1, received.size)
        assertEquals("00042-CP_01/a.9", received[0].barcode)
        assertEquals(ExternalScanDestination.HOME_SELL_CALCULATOR, received[0].destination)
        assertTrue(manager.isBufferEmpty())

        // حفظ صفرهای ابتدایی صرفاً عددی
        clock.addAndGet(500L)
        sendBarcodeScan(manager, clock, "000012345")
        assertEquals(2, received.size)
        assertEquals("000012345", received[1].barcode)

        // تغییر Prefix به F10 و Suffix به Tab -> تا پیش از تست مجدد نباید مسلح باشد
        manager.setPrefix(ExternalBarcodePrefix.F10)
        manager.setSuffix(ExternalBarcodeSuffix.TAB)
        assertFalse(manager.getCurrentConfig().isVerified)
        assertFalse(manager.getCurrentConfig().isArmed)

        // تأیید در محیط تست تنظیمات
        manager.setTestListening(true)
        clock.addAndGet(500L)
        sendBarcodeScan(
            manager,
            clock,
            "RG00901-2",
            prefixKeyCode = ExternalBarcodePrefix.F10.keyCode,
            suffixKeyCode = KeyEvent.KEYCODE_TAB
        )
        assertTrue(manager.getCurrentConfig().isVerified)
        assertTrue(manager.getCurrentConfig().isArmed)
        assertEquals(true, manager.uiStatus.value.lastTestResult?.success)
        assertEquals(true, manager.uiStatus.value.lastTestResult?.prefixValid)
        assertEquals(true, manager.uiStatus.value.lastTestResult?.suffixValid)
        assertEquals("RG00901-2", manager.uiStatus.value.lastTestResult?.barcode)
        // در حالت تست هیچ رویدادی به صفحه مالی تحویل نمی‌شود
        assertEquals(2, received.size)

        // خروج از تست و دریافت موفق با F10 + Tab
        manager.setTestListening(false)
        clock.addAndGet(500L)
        sendBarcodeScan(
            manager,
            clock,
            "CP01502",
            prefixKeyCode = ExternalBarcodePrefix.F10.keyCode,
            suffixKeyCode = KeyEvent.KEYCODE_TAB
        )
        assertEquals(3, received.size)
        assertEquals("CP01502", received[2].barcode)
        manager.release()
    }

    @Test
    fun t02_incompleteMissingPrefixMissingSuffixTimeoutKeyRepeatOverlongDisconnect() {
        val clock = AtomicLong(2_000L)
        val scheduler = FakeTimeoutScheduler()
        val received = mutableListOf<ExternalBarcodeScanEvent>()
        val manager = createArmedManager(clock, scheduler = scheduler, received = received)

        // ۱. نبود Prefix -> هرگز به‌عنوان بارکد پذیرفته نمی‌شود و هیچ کلیدی مصرف نمی‌شود
        val consumedNoPrefix = sendBarcodeScan(manager, clock, "RG00101", prefixKeyCode = null)
        assertTrue(consumedNoPrefix.all { !it })
        assertEquals(0, received.size)

        // ۲. نبود Suffix + Timeout -> بافر پاک می‌شود و هیچ رشته ناقصی تحویل نمی‌شود
        clock.addAndGet(500L)
        sendBarcodeScan(manager, clock, "RG0010", suffixKeyCode = null)
        assertFalse(manager.isBufferEmpty())
        assertNotNull(scheduler.scheduledAction)
        clock.addAndGet(ExternalBarcodeManager.INTER_KEY_TIMEOUT_MS + 50L)
        scheduler.fireNow()
        assertTrue(manager.isBufferEmpty())
        assertEquals(0, received.size)

        // ۳. KeyRepeat (repeatCount > 0) -> باعث تکرار کاراکتر نمی‌شود
        clock.addAndGet(500L)
        manager.onKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode))
        manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_A, metaState = KeyEvent.META_SHIFT_ON))
        manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_A, metaState = KeyEvent.META_SHIFT_ON, repeat = 1))
        manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_A, metaState = KeyEvent.META_SHIFT_ON, repeat = 2))
        manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_1))
        manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_1, repeat = 1))
        manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER))
        assertEquals(1, received.size)
        assertEquals("A1", received[0].barcode)

        // ۴. ورودی بیش‌ازحد طولانی (> ۶۴ کاراکتر) -> رد شده و باقیمانده تا Enter مهار می‌شود
        clock.addAndGet(500L)
        val overlong = "0".repeat(ExternalBarcodeManager.MAX_BARCODE_LENGTH + 15)
        sendBarcodeScan(manager, clock, overlong)
        assertEquals(1, received.size)
        assertTrue(manager.isBufferEmpty())

        // ۵. قطع اتصال در میانه اسکن -> بافر فوراً پاک می‌شود
        clock.addAndGet(500L)
        sendBarcodeScan(manager, clock, "CP008", suffixKeyCode = null)
        assertFalse(manager.isBufferEmpty())
        manager.onDeviceDisconnected(registeredScanner.deviceId)
        assertTrue(manager.isBufferEmpty())
        // Enter پس از قطع اتصال نباید رشته ناقص قبلی را تحویل دهد
        manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER))
        assertEquals(1, received.size)

        // ۶. طول کمتر از حداقل (۱ کاراکتر)
        clock.addAndGet(500L)
        sendBarcodeScan(manager, clock, "7")
        assertEquals(1, received.size)
        manager.release()
    }

    @Test
    fun t03_consecutiveScansIntentionalRescanHardwareBounceAndDeviceFiltering() {
        val clock = AtomicLong(3_000L)
        val received = mutableListOf<ExternalBarcodeScanEvent>()
        val manager = createArmedManager(clock, requireDevice = true, received = received)

        // اسکن پشت‌سرهم چند بارکد متفاوت
        sendBarcodeScan(manager, clock, "RG00101")
        clock.addAndGet(50L)
        sendBarcodeScan(manager, clock, "RG00102")
        clock.addAndGet(50L)
        sendBarcodeScan(manager, clock, "RG00103")
        assertEquals(listOf("RG00101", "RG00102", "RG00103"), received.map { it.barcode })

        // دریافت تکراری یک رویداد سخت‌افزاری زیر ۱۸۰ms -> مهار می‌شود
        clock.addAndGet(30L)
        sendBarcodeScan(manager, clock, "RG00103")
        assertEquals(3, received.size)
        assertEquals(1L, manager.getMetricsSnapshot().hardwareDuplicatesBlocked)

        // اسکن عمدی مجدد همان بارکد پس از ۱۸۰ms -> پذیرفته می‌شود و حذف نمی‌گردد
        clock.addAndGet(ExternalBarcodeManager.DUPLICATE_HARDWARE_DEBOUNCE_MS + 40L)
        sendBarcodeScan(manager, clock, "RG00103")
        assertEquals(4, received.size)
        assertEquals("RG00103", received[3].barcode)

        // ورودی از دستگاه دیگر (ثبت‌نشده) با وجود Prefix -> رد می‌شود
        clock.addAndGet(500L)
        sendBarcodeScan(manager, clock, "RG00999", deviceId = otherExternalKeyboard.deviceId)
        assertEquals(4, received.size)

        // اگر قفل دستگاه ثبت‌شده خاموش شود، دستگاه دیگر با Prefix معتبر پذیرفته می‌شود
        manager.setRequireRegisteredDevice(false)
        clock.addAndGet(500L)
        sendBarcodeScan(manager, clock, "RG00999", deviceId = otherExternalKeyboard.deviceId)
        assertEquals(5, received.size)
        assertEquals("RG00999", received[4].barcode)
        manager.release()
    }

    // -------------------------------------------------------------------------
    // ۲. تست عدم تداخل با صفحه‌کلید عادی (تایپ سریع، Enter، Backspace، کلیدهای جهت، اعداد مالی و رمز)
    // -------------------------------------------------------------------------

    @Test
    fun t04_normalKeyboardTypingFastExternalTypingEnterBackspaceArrowsUntouched() {
        val clock = AtomicLong(4_000L)
        val received = mutableListOf<ExternalBarcodeScanEvent>()
        val manager = createArmedManager(clock, requireDevice = false, received = received)

        // شبیه‌سازی ورود دستی وزن (12.45)، قیمت (6500000)، تعداد (2)، اجرت (18)، سود (7)، مالیات (9)، تخفیف (50000)، شرح (RING) و رمز (1234)
        val normalSequences = listOf("12.45", "6500000", "2", "18", "7", "9", "50000", "RING", "1234")
        for (seq in normalSequences) {
            // حتی با سرعت بسیار بالا (۴ms بین هر کلید) شبیه بارکدخوان بدون Prefix!
            val consumed = sendBarcodeScan(
                manager,
                clock,
                seq,
                prefixKeyCode = null,
                suffixKeyCode = KeyEvent.KEYCODE_ENTER,
                deviceId = otherExternalKeyboard.deviceId,
                stepMs = 4L
            )
            assertTrue("Normal typing '$seq' must NEVER be swallowed", consumed.all { !it })
        }

        // بررسی Backspace، Enter عادی، Tab عادی و کلیدهای جهت
        val navigationKeys = listOf(
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_DEL,
            KeyEvent.KEYCODE_FORWARD_DEL,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_TAB
        )
        for (kc in navigationKeys) {
            assertFalse("Key $kc must pass through untouched", manager.onKeyEvent(keyDown(kc, deviceId = otherExternalKeyboard.deviceId)))
            assertFalse("KeyUp $kc must pass through untouched", manager.onKeyEvent(keyUp(kc, deviceId = otherExternalKeyboard.deviceId)))
        }

        assertEquals(0, received.size)
        manager.release()
    }

    // -------------------------------------------------------------------------
    // ۳. تست حساسیت امنیتی (PIN/قفل)، نشت نکردن میانه اسکن و قبل از StartupState.Ready
    // -------------------------------------------------------------------------

    @Test
    fun t05_sensitivePinContextAndMidScanContextSwitchPreventLeakage() {
        val clock = AtomicLong(5_000L)
        val received = mutableListOf<ExternalBarcodeScanEvent>()
        val manager = createArmedManager(clock, requireDevice = true, received = received)

        // الف) شروع اسکن معتبر در صفحه اصلی و تغییر ناگهانی Context در میانه اسکن -> بافر پاک و دم اسکن مهار می‌شود
        manager.onKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode))
        manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_R, KeyEvent.META_SHIFT_ON))
        manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_G, KeyEvent.META_SHIFT_ON))
        clock.addAndGet(10L)

        // انتقال ناگهانی به صفحه حساس (مثلاً PIN / قفل)
        manager.updateRoutingContext(
            ExternalBarcodeRoutingContext(
                destination = ExternalScanDestination.NONE,
                blockReason = ExternalBarcodeBlockReason.SENSITIVE_CONTEXT,
                isSensitiveContext = true
            )
        )
        // باقیمانده همان بارکد باید بلعیده شود (return true) تا به فیلد رمز نشت نکند
        assertTrue(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_0)))
        assertTrue(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_1)))
        assertTrue(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER)))
        assertEquals(0, received.size)
        assertTrue(manager.getMetricsSnapshot().contextLeaksPrevented >= 1L)

        // ب) در صفحه حساس PIN:
        //    - کلیدهای صفحه‌کلید عادی (deviceId = 77) برای ورود رمز عبور ۱۰۰٪ آزادانه عبور می‌کنند
        assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_1, deviceId = otherExternalKeyboard.deviceId)))
        assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_2, deviceId = otherExternalKeyboard.deviceId)))
        assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_3, deviceId = otherExternalKeyboard.deviceId)))
        assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_4, deviceId = otherExternalKeyboard.deviceId)))
        assertFalse(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = otherExternalKeyboard.deviceId)))

        //    - اما ورودی از دستگاه بارکدخوان ثبت‌شده (حتی اگر قابلیت مستقیم خاموش شود!) در صفحه PIN مهار می‌شود
        manager.setEnabled(false)
        assertTrue(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_9, deviceId = registeredScanner.deviceId)))
        assertTrue(manager.onKeyEvent(keyDown(KeyEvent.KEYCODE_8, deviceId = registeredScanner.deviceId)))
        assertEquals(0, received.size)

        // ج) بررسی تمام وضعیت‌های مسدودکننده در تابع خالص resolveRoutingContext
        val armedConfig = ExternalBarcodeConfig(enabled = true, isVerified = true)
        assertEquals(
            ExternalBarcodeBlockReason.STARTUP_NOT_READY,
            ExternalBarcodeManager.resolveRoutingContext(
                config = armedConfig,
                isStartupReady = false,
                isForeground = true,
                isTestListening = false,
                isSensitiveContext = false,
                isCameraScannerOpen = false,
                isFinancialOperationInFlight = false,
                isBackupOrRestoreActive = false,
                isHomeVisibleWithoutSheets = true,
                isSellerMode = true,
                isSellInvoiceMode = true,
                isInventoryLookupReady = false,
                isStocktakingReady = false
            ).blockReason
        )
        assertEquals(
            ExternalBarcodeBlockReason.CAMERA_SCANNER_OPEN,
            ExternalBarcodeManager.resolveRoutingContext(
                config = armedConfig,
                isStartupReady = true,
                isForeground = true,
                isTestListening = false,
                isSensitiveContext = false,
                isCameraScannerOpen = true,
                isFinancialOperationInFlight = false,
                isBackupOrRestoreActive = false,
                isHomeVisibleWithoutSheets = true,
                isSellerMode = true,
                isSellInvoiceMode = true,
                isInventoryLookupReady = false,
                isStocktakingReady = false
            ).blockReason
        )
        assertEquals(
            ExternalBarcodeBlockReason.BACKUP_OR_RESTORE_ACTIVE,
            ExternalBarcodeManager.resolveRoutingContext(
                config = armedConfig,
                isStartupReady = true,
                isForeground = true,
                isTestListening = false,
                isSensitiveContext = false,
                isCameraScannerOpen = false,
                isFinancialOperationInFlight = false,
                isBackupOrRestoreActive = true,
                isHomeVisibleWithoutSheets = true,
                isSellerMode = true,
                isSellInvoiceMode = true,
                isInventoryLookupReady = false,
                isStocktakingReady = false
            ).blockReason
        )
        assertEquals(
            ExternalBarcodeBlockReason.FINANCIAL_OPERATION_IN_FLIGHT,
            ExternalBarcodeManager.resolveRoutingContext(
                config = armedConfig,
                isStartupReady = true,
                isForeground = true,
                isTestListening = false,
                isSensitiveContext = false,
                isCameraScannerOpen = false,
                isFinancialOperationInFlight = true,
                isBackupOrRestoreActive = false,
                isHomeVisibleWithoutSheets = true,
                isSellerMode = true,
                isSellInvoiceMode = true,
                isInventoryLookupReady = false,
                isStocktakingReady = false
            ).blockReason
        )
        assertEquals(
            ExternalBarcodeBlockReason.NOT_FOREGROUND,
            ExternalBarcodeManager.resolveRoutingContext(
                config = armedConfig,
                isStartupReady = true,
                isForeground = false,
                isTestListening = false,
                isSensitiveContext = false,
                isCameraScannerOpen = false,
                isFinancialOperationInFlight = false,
                isBackupOrRestoreActive = false,
                isHomeVisibleWithoutSheets = true,
                isSellerMode = true,
                isSellInvoiceMode = true,
                isInventoryLookupReady = false,
                isStocktakingReady = false
            ).blockReason
        )
        manager.release()
    }

    // -------------------------------------------------------------------------
    // ۴. تست یکپارچه واقعی با ViewModel، دیتابیس Room، اسکن فعلی، ایمنی مالی و نبود Race Condition
    // -------------------------------------------------------------------------

    @Test
    fun t06_endToEndHomeScanExistingCameraParityFinancialSafetyAndRaceProtection() {
        val db = AppDatabase.getInstance(app)
        runBlocking {
            db.inventoryDao().insertItems(
                listOf(
                    GoldItemEntity(
                        barcode = "000RG101",
                        title = "انگشتر تک‌نگین ۱۸ عیار",
                        goldType = "GOLD_18K",
                        weight = 4.25,
                        carat = 750,
                        wagePercent = 14.0,
                        quantity = 1,
                        status = GoldItemEntity.STATUS_AVAILABLE,
                        isActive = true
                    ),
                    GoldItemEntity(
                        barcode = "CP02001",
                        title = "سکه پارسیان ۱ گرمی",
                        goldType = "COIN",
                        weight = 1.0,
                        carat = 750,
                        wagePercent = 0.0,
                        quantity = 2,
                        serialBarcodes = "CP02001,CP02001-1",
                        soldSerialBarcodes = "CP02001-9",
                        status = GoldItemEntity.STATUS_AVAILABLE,
                        isActive = true
                    ),
                    GoldItemEntity(
                        barcode = "RG000OUT",
                        title = "النگوی اتمام موجودی",
                        goldType = "GOLD_18K",
                        weight = 6.0,
                        carat = 750,
                        wagePercent = 10.0,
                        quantity = 0,
                        status = GoldItemEntity.STATUS_SOLD,
                        isActive = true
                    ),
                    // بارکد قدیمی متداخل (مبهم)
                    GoldItemEntity(
                        barcode = "ZN-DUP-88",
                        title = "زنجیر اول متداخل",
                        goldType = "GOLD_18K",
                        weight = 5.0,
                        carat = 750,
                        quantity = 1,
                        status = GoldItemEntity.STATUS_AVAILABLE,
                        isActive = true
                    ),
                    GoldItemEntity(
                        barcode = "zn-dup-88",
                        title = "زنجیر دوم متداخل",
                        goldType = "GOLD_18K",
                        weight = 5.2,
                        carat = 750,
                        quantity = 1,
                        status = GoldItemEntity.STATUS_AVAILABLE,
                        isActive = true
                    )
                )
            )
        }

        // پیکربندی مسلح بارکدخوان خارجی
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

        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            vm.toggleSellerMode(true)
            vm.setInvoiceMode(InvoiceMode.SELL)
            vm.dismissWelcomeDialog()
            vm.onAppForegroundChanged(true)
            vm.onExternalBarcodeActivityStarted()
            vm.syncExternalBarcodeRouting()

            assertEquals(
                ExternalScanDestination.HOME_SELL_CALCULATOR,
                vm.externalBarcodeManager.getCurrentRoutingContext().destination
            )

            // ۱. اسکن مستقیم بارکد با صفر ابتدایی (000RG101)
            val clock = AtomicLong(10_000L)
            val invoicesBefore = runBlocking { db.salesInvoiceDao().getAllInvoicesList().size }
            sendBarcodeScan(vm.externalBarcodeManager, clock, "000RG101")
            waitUntil { vm.uiState.value.scannedBarcode == "000RG101" }

            val stateAfter = vm.uiState.value
            assertEquals("000RG101", stateAfter.scannedBarcode)
            assertEquals("انگشتر تک‌نگین ۱۸ عیار", stateAfter.invoiceItemTitleInput)
            assertEquals("4.25", stateAfter.weightInput)
            assertEquals("14.0", stateAfter.wagePercentInput)
            assertNotNull(stateAfter.result)
            assertTrue((stateAfter.result?.finalSellPrice ?: 0L) > 0L)
            // تضمین ایمنی مالی: هیچ فاکتوری صادر نشده، هیچ قلمی خودکار به فاکتور اضافه نشده، موجودی دست‌نخورده است
            assertEquals(0, stateAfter.invoiceGoldItems.size)
            val invoicesAfter = runBlocking { db.salesInvoiceDao().getAllInvoicesList().size }
            assertEquals(invoicesBefore, invoicesAfter)
            val stockAfter = runBlocking { db.inventoryDao().getItemsByBarcodes(listOf("000RG101")).first() }
            assertEquals(1, stockAfter.quantity)

            // ۲. سریال فروخته‌شده (CP02001-9) -> دقیقاً همان هشدار سیستم اسکن فعلی
            vm.clearOutOfStockAlert()
            Thread.sleep(220L)
            sendBarcodeScan(vm.externalBarcodeManager, clock, "CP02001-9")
            waitUntil { vm.uiState.value.outOfStockAlertMessage?.contains("فروخته شده") == true }
            assertTrue(vm.uiState.value.outOfStockAlertMessage!!.contains("فروخته شده"))

            // ۳. کالای فاقد موجودی (RG000OUT) -> هشدار اتمام موجودی
            vm.clearOutOfStockAlert()
            vm.syncExternalBarcodeRouting()
            Thread.sleep(220L)
            sendBarcodeScan(vm.externalBarcodeManager, clock, "RG000OUT")
            waitUntil { vm.uiState.value.outOfStockAlertMessage != null }
            assertNotNull(vm.uiState.value.outOfStockAlertMessage)

            // ۴. بارکد قدیمی متداخل و مبهم (Zn-Dup-88 بدون تطابق حروفی دقیق) -> تشخیص ابهام و جلوگیری از انتخاب خودسرانه
            vm.clearOutOfStockAlert()
            vm.syncExternalBarcodeRouting()
            Thread.sleep(220L)
            sendBarcodeScan(vm.externalBarcodeManager, clock, "Zn-Dup-88")
            waitUntil { vm.uiState.value.outOfStockAlertMessage != null }
            assertNull(vm.matchedScannedInventoryItem.value)

            // ۵. بارکد ناموجود -> پیام خطا بدون کرش و بدون تغییر موجودی
            vm.clearOutOfStockAlert()
            vm.syncExternalBarcodeRouting()
            Thread.sleep(220L)
            sendBarcodeScan(vm.externalBarcodeManager, clock, "NOT-EXIST-999")
            waitUntil { vm.matchedScannedInventoryItem.value == null }
            assertNull(vm.matchedScannedInventoryItem.value)

            // ۶. اسکن دوربین/دستی فعلی (populateFieldsFromBarcode) هنگام فعال بودن قابلیت جدید دقیقاً کار می‌کند
            vm.populateFieldsFromBarcode("CP02001-1")
            waitUntil { vm.uiState.value.scannedBarcode == "CP02001-1" }
            assertEquals("CP02001-1", vm.uiState.value.scannedBarcode)
            assertEquals("1", vm.uiState.value.quantityInput)

            // ۷. هنگام باز بودن BarcodeScannerModal، مسیر دریافت مستقیم صفحه اصلی غیرفعال است (جلوگیری از دو جستجوی هم‌زمان)
            vm.onCameraScannerVisibilityChanged(true)
            assertEquals(
                ExternalBarcodeBlockReason.CAMERA_SCANNER_OPEN,
                vm.externalBarcodeManager.getCurrentRoutingContext().blockReason
            )
            val lookupsBeforeCam = vm.externalBarcodeLookupCount.get()
            Thread.sleep(220L)
            sendBarcodeScan(vm.externalBarcodeManager, clock, "000RG101")
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertEquals(lookupsBeforeCam, vm.externalBarcodeLookupCount.get())
            vm.onCameraScannerVisibilityChanged(false)

            // ۸. حفاظت financialMutex: هنگام قفل بودن عملیات مالی، اسکن مستقیم رد می‌شود
            val mutexField = GoldCalculatorViewModel::class.java.getDeclaredField("financialMutex")
            mutexField.isAccessible = true
            val finMutex = mutexField.get(vm) as Mutex
            runBlocking {
                finMutex.lock()
                try {
                    val beforeMutex = vm.externalBarcodeLookupCount.get()
                    vm.handleExternalBarcodeScanForHome("000RG101")
                    Shadows.shadowOf(Looper.getMainLooper()).idle()
                    assertEquals(beforeMutex, vm.externalBarcodeLookupCount.get())
                } finally {
                    finMutex.unlock()
                }
            }

            // ۹. جلوگیری از Race Condition: ارسال هم‌زمان دو اسکن وقتی اولی در حال جستجوست -> دومی با سیاست Busy-Reject رد می‌شود
            vm.externalBarcodeLookupDelayForTestMs = 150L
            val rejectedBefore = vm.externalBarcodeBusyRejectedCount.get()
            vm.handleExternalBarcodeScanForHome("000RG101")
            vm.handleExternalBarcodeScanForHome("CP02001-1")
            assertEquals(rejectedBefore + 1L, vm.externalBarcodeBusyRejectedCount.get())
            waitUntil(timeoutMs = 3000L) { vm.uiState.value.scannedBarcode == "000RG101" }
            vm.externalBarcodeLookupDelayForTestMs = 0L

            // ۱۰. توقف Lifecycle (ON_PAUSE / ON_STOP) بافر را پاک و دریافت مستقیم را غیرفعال می‌کند
            vm.onExternalBarcodeActivityPaused()
            vm.onExternalBarcodeActivityStopped()
            vm.onAppForegroundChanged(false)
            assertEquals(
                ExternalBarcodeBlockReason.NOT_FOREGROUND,
                vm.externalBarcodeManager.getCurrentRoutingContext().blockReason
            )
            assertTrue(vm.externalBarcodeManager.isBufferEmpty())
        } finally {
            clearViewModel(vm)
        }
    }

    // -------------------------------------------------------------------------
    // ۵. تست انبار (Inventory Lookup & Stocktaking) و ذخیره تنظیمات بین Recreate
    // -------------------------------------------------------------------------

    @Test
    fun t07_inventoryAndStocktakingRoutingAndPreferencesPersistence() {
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

        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            vm.toggleSellerMode(true)
            vm.dismissWelcomeDialog()
            vm.onAppForegroundChanged(true)
            vm.onExternalBarcodeActivityStarted()

            // ۱. باز شدن انبار و ثبت مسیر جستجوی انبار
            vm.setInventorySheetOpen(true)
            val inventoryLookups = CopyOnWriteArrayList<String>()
            vm.registerInventoryLookupDirectScanContext(ready = true) { code ->
                inventoryLookups.add(code)
            }
            assertEquals(
                ExternalScanDestination.INVENTORY_LOOKUP,
                vm.externalBarcodeManager.getCurrentRoutingContext().destination
            )
            val clock = AtomicLong(20_000L)
            sendBarcodeScan(vm.externalBarcodeManager, clock, "RG00555")
            waitUntil { inventoryLookups.isNotEmpty() }
            assertEquals(listOf("RG00555"), inventoryLookups.toList())

            // ۲. ورود به انبارگردانی (Stocktaking) -> اولویت مسیر به انبارگردانی منتقل می‌شود و به انبار اصلی نشت نمی‌کند
            val stocktakingScans = CopyOnWriteArrayList<String>()
            vm.registerStocktakingDirectScanContext(ready = true) { code ->
                stocktakingScans.add(code)
            }
            assertEquals(
                ExternalScanDestination.INVENTORY_STOCKTAKING,
                vm.externalBarcodeManager.getCurrentRoutingContext().destination
            )
            Thread.sleep(220L)
            sendBarcodeScan(vm.externalBarcodeManager, clock, "CP00777")
            waitUntil { stocktakingScans.isNotEmpty() }
            assertEquals(listOf("CP00777"), stocktakingScans.toList())
            assertEquals(1, inventoryLookups.size)

            // ۳. باز شدن صفحه گفتگو یا کیف پول -> مسدودسازی کامل
            vm.registerStocktakingDirectScanContext(ready = false, handler = null)
            vm.registerInventoryLookupDirectScanContext(ready = false, handler = null)
            vm.setInventorySheetOpen(false)
            vm.setChatSheetOpen(true)
            vm.syncExternalBarcodeRouting()
            assertEquals(
                ExternalBarcodeBlockReason.SENSITIVE_CONTEXT,
                vm.externalBarcodeManager.getCurrentRoutingContext().blockReason
            )
            vm.setChatSheetOpen(false)
            vm.syncExternalBarcodeRouting()

            // ۴. بازآفرینی Activity / ViewModel (Activity Recreation): تنظیمات از Preferences بازیابی می‌شوند
            val reloaded = ExternalBarcodePreferences.loadConfig(app)
            assertTrue(reloaded.enabled)
            assertTrue(reloaded.isVerified)
            assertEquals(ExternalBarcodePrefix.F9, reloaded.prefix)
            assertEquals(ExternalBarcodeSuffix.ENTER, reloaded.suffix)
        } finally {
            clearViewModel(vm)
        }
    }

    // -------------------------------------------------------------------------
    // ۶. تست رابط کاربری تنظیمات (محیط آزمایشی ایزوله) و نشانگر صفحه اصلی در Portrait و Landscape
    // -------------------------------------------------------------------------

    @Test
    fun t08_settingsSectionSandboxedTestAndHomeReadyBadgeUi() {
        val clock = AtomicLong(30_000L)
        val manager = ExternalBarcodeManager(
            appContext = app,
            elapsedRealtimeProvider = { clock.get() },
            deviceInfoResolver = { registeredScanner }
        ).apply { start() }

        // پیش‌فرض خاموش
        assertFalse(manager.getCurrentConfig().enabled)
        assertFalse(manager.getCurrentConfig().isArmed)

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                ExternalBarcodeSettingsSection(manager = manager)
            }
        }
        composeTestRule.waitForIdle()

        // نمایش بخش تنظیمات بارکدخوان خارجی
        composeTestRule.onNodeWithTag("external_barcode_settings_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("external_barcode_enable_switch").performClick()
        composeTestRule.waitForIdle()

        // روشن شده اما قبل از تست هنوز مسلح نیست!
        assertTrue(manager.getCurrentConfig().enabled)
        assertFalse(manager.getCurrentConfig().isVerified)
        assertFalse(manager.getCurrentConfig().isArmed)

        // فعال کردن محیط آزمایشی
        composeTestRule.onNodeWithTag("external_barcode_test_toggle_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(manager.uiStatus.value.isTestListening)

        // اسکن بدون Prefix در حالت تست -> پیام راهنما و عدم تأیید
        sendBarcodeScan(manager, clock, "RG00111", prefixKeyCode = null)
        composeTestRule.waitForIdle()
        assertFalse(manager.getCurrentConfig().isVerified)
        assertEquals(ExternalScanFailureReason.MISSING_PREFIX, manager.uiStatus.value.lastTestResult?.failureReason)
        composeTestRule.onNodeWithTag("external_barcode_test_result_card").assertIsDisplayed()

        // اسکن معتبر با F9 + Enter در حالت تست -> تأیید، ثبت دستگاه و مسلح شدن (بدون هیچ عملیات مالی)
        clock.addAndGet(500L)
        sendBarcodeScan(manager, clock, "000RG111")
        composeTestRule.waitForIdle()
        assertTrue(manager.getCurrentConfig().isVerified)
        assertTrue(manager.getCurrentConfig().isArmed)
        assertEquals(registeredScanner.name, manager.getCurrentConfig().registeredDeviceName)
        assertEquals(true, manager.uiStatus.value.lastTestResult?.success)
        manager.release()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w800dp-h480dp-land-xxhdpi")
    fun t09_homeScreenReadyBadgeVisibleOnlyWhenArmedInSellerSellModeLandscape() {
        ExternalBarcodePreferences.saveConfig(
            app,
            ExternalBarcodeConfig(
                enabled = true,
                isVerified = true,
                prefix = ExternalBarcodePrefix.F9,
                suffix = ExternalBarcodeSuffix.ENTER
            )
        )
        com.example.data.preferences.SellerProfilePreferences.setSellerMode(app, true)
        com.example.ui.screens.WelcomePreferences.markWelcomeAsSeen(app)
        val vm = GoldCalculatorViewModel(app)
        try {
            waitForViewModelReady(vm)
            vm.toggleSellerMode(true)
            vm.setInvoiceMode(InvoiceMode.SELL)
            vm.dismissWelcomeDialog()
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            assertTrue("Expected external barcode config armed", vm.externalBarcodeManager.uiStatus.value.config.isArmed)
            assertTrue("Expected uiState.isSellerMode=true", vm.uiState.value.isSellerMode)
            assertEquals(InvoiceMode.SELL, vm.uiState.value.invoiceMode)

            composeTestRule.setContent {
                MyApplicationTheme(darkTheme = false) {
                    HomeScreen(viewModel = vm)
                }
            }
            composeTestRule.waitForIdle()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.waitUntil(timeoutMillis = 3_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                composeTestRule.onAllNodesWithTag("home_external_barcode_ready_badge", useUnmergedTree = true)
                    .fetchSemanticsNodes().size == 1
            }

            // وقتی مسلح است و حالت فروش فروشگاه فعال است، نشانگر سبک نمایش داده می‌شود
            assertEquals(
                1,
                composeTestRule.onAllNodesWithTag("home_external_barcode_ready_badge", useUnmergedTree = true)
                    .fetchSemanticsNodes().size
            )

            // وقتی قابلیت خاموش شود، نشانگر مخفی می‌شود بدون ایجاد تداخل
            vm.externalBarcodeManager.setEnabled(false)
            composeTestRule.waitForIdle()
            composeTestRule.waitUntil(timeoutMillis = 3_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                composeTestRule.onAllNodesWithTag("home_external_barcode_ready_badge", useUnmergedTree = true)
                    .fetchSemanticsNodes().isEmpty()
            }
            assertEquals(
                0,
                composeTestRule.onAllNodesWithTag("home_external_barcode_ready_badge", useUnmergedTree = true)
                    .fetchSemanticsNodes().size
            )
        } finally {
            clearViewModel(vm)
        }
    }
}
