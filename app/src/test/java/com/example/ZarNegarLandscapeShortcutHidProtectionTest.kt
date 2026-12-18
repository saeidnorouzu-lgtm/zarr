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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.barcode.ExternalBarcodeBlockReason
import com.example.data.barcode.ExternalBarcodeConfig
import com.example.data.barcode.ExternalBarcodeManager
import com.example.data.barcode.ExternalBarcodePrefix
import com.example.data.barcode.ExternalBarcodeSuffix
import com.example.data.barcode.ExternalScanDestination
import com.example.data.barcode.ExternalScanDeviceInfo
import com.example.data.db.AppDatabase
import com.example.data.db.ChequeEntity
import com.example.data.model.NewsItem
import com.example.data.preferences.ExternalBarcodePreferences
import com.example.data.preferences.SellerProfilePreferences
import com.example.ui.components.LocalExternalBarcodeManager
import com.example.ui.components.countExternalBarcodeWindowHookDepth
import com.example.ui.components.isExternalBarcodeWindowHookInstalled
import com.example.ui.screens.ChequeManagementBottomSheet
import com.example.ui.screens.HelpGuideBottomSheet
import com.example.ui.screens.NewsBottomSheet
import com.example.ui.screens.WelcomePreferences
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.InvoiceMode
import com.example.ui.viewmodel.NewsViewModel
import com.example.ui.viewmodel.StartupState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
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

/**
 * تست‌های اختصاصی محافظت HID بارکدخوان خارجی روی پنجره‌های واقعی Compose Dialog و Window.Callback
 * در میانبرهای منوی عمودی Landscape:
 * - ChequeManagementBottomSheet (پنجره اصلی، AddEditChequeDialog و دیالوگ حذف چک)
 * - HelpGuideBottomSheet
 * - NewsBottomSheet (پنجره اصلی، NewsDetailDialog و PersonalityNotificationDialog)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w480dp-h1280dp-xxhdpi")
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarLandscapeShortcutHidProtectionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application

    private val registeredScanner = ExternalScanDeviceInfo(
        deviceId = 42,
        name = "Netum BT HID Scanner",
        descriptor = "bt:hid:netum:cheque-guard-01",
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
            Thread.sleep(40L)
            val companionField = AppDatabase::class.java.getDeclaredField("INSTANCE")
            companionField.isAccessible = true
            val existing = companionField.get(null) as? AppDatabase
            existing?.close()
            companionField.set(null, null)
        } catch (_: Exception) {
        }
    }

    private fun clearViewModel(vm: androidx.lifecycle.ViewModel) {
        try {
            val store = androidx.lifecycle.ViewModelStore()
            val mapField = androidx.lifecycle.ViewModelStore::class.java.getDeclaredField("map")
            mapField.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            val map = mapField.get(store) as MutableMap<String, androidx.lifecycle.ViewModel>
            map["landscape_shortcut_hid_test"] = vm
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

    private fun pumpComposeFrames(frames: Int = 20) {
        repeat(frames) {
            composeTestRule.mainClock.advanceTimeByFrame()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun readEditableText(tag: String): String {
        val node = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode()
        return node.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
    }

    private fun prepareArmedSellerViewModel(): GoldCalculatorViewModel {
        SellerProfilePreferences.setSellerMode(app, true)
        WelcomePreferences.markWelcomeAsSeen(app)
        ExternalBarcodePreferences.saveConfig(
            app,
            ExternalBarcodeConfig(
                enabled = true,
                isVerified = true,
                prefix = ExternalBarcodePrefix.F9,
                suffix = ExternalBarcodeSuffix.ENTER,
                registeredDeviceDescriptor = registeredScanner.descriptor,
                registeredDeviceName = registeredScanner.name,
                registeredVendorId = registeredScanner.vendorId,
                registeredProductId = registeredScanner.productId,
                requireRegisteredDevice = true
            )
        )
        val vm = GoldCalculatorViewModel(app)
        waitForViewModelReady(vm)

        val manager = vm.externalBarcodeManager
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

        vm.onAppForegroundChanged(true)
        vm.onExternalBarcodeActivityStarted()
        vm.onExternalBarcodeActivityResumed()
        vm.toggleSellerMode(true)
        vm.setInvoiceMode(InvoiceMode.SELL)
        vm.dismissWelcomeDialog()
        vm.syncExternalBarcodeRouting()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        return vm
    }

    private fun keyDown(
        keyCode: Int,
        deviceId: Int = registeredScanner.deviceId,
        metaState: Int = 0
    ): KeyEvent = KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, 0, metaState, deviceId, 0)

    private fun keyUp(
        keyCode: Int,
        deviceId: Int = registeredScanner.deviceId,
        metaState: Int = 0
    ): KeyEvent = KeyEvent(0L, 0L, KeyEvent.ACTION_UP, keyCode, 0, metaState, deviceId, 0)

    private fun charToKeyPair(ch: Char): Pair<Int, Int> = when (ch) {
        in '0'..'9' -> (KeyEvent.KEYCODE_0 + (ch - '0')) to 0
        in 'A'..'Z' -> (KeyEvent.KEYCODE_A + (ch - 'A')) to KeyEvent.META_SHIFT_ON
        in 'a'..'z' -> (KeyEvent.KEYCODE_A + (ch - 'a')) to 0
        '-' -> KeyEvent.KEYCODE_MINUS to 0
        else -> KeyEvent.KEYCODE_SPACE to 0
    }

    private fun dispatchFullPrefixedScanOnWindow(
        window: android.view.Window,
        payload: String,
        deviceId: Int = registeredScanner.deviceId
    ) {
        assertTrue(
            "Prefix DOWN must be consumed on Dialog window",
            window.callback.dispatchKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode, deviceId = deviceId))
        )
        assertTrue(
            "Prefix UP must be consumed on Dialog window",
            window.callback.dispatchKeyEvent(keyUp(ExternalBarcodePrefix.F9.keyCode, deviceId = deviceId))
        )
        for (ch in payload) {
            val (kc, meta) = charToKeyPair(ch)
            assertTrue(
                "Body DOWN '$ch' must be consumed on Dialog window",
                window.callback.dispatchKeyEvent(keyDown(kc, deviceId = deviceId, metaState = meta))
            )
            assertTrue(
                "Body UP '$ch' must be consumed on Dialog window",
                window.callback.dispatchKeyEvent(keyUp(kc, deviceId = deviceId, metaState = meta))
            )
        }
        assertTrue(
            "Suffix ENTER DOWN must be consumed on Dialog window",
            window.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = deviceId))
        )
        assertTrue(
            "Suffix ENTER UP must be consumed on Dialog window",
            window.callback.dispatchKeyEvent(keyUp(KeyEvent.KEYCODE_ENTER, deviceId = deviceId))
        )
    }

    private fun dispatchUnprefixedRegisteredKeysOnWindow(
        window: android.view.Window,
        payload: String,
        deviceId: Int = registeredScanner.deviceId
    ) {
        for (ch in payload) {
            val (kc, meta) = charToKeyPair(ch)
            assertTrue(
                "Unprefixed registered scanner DOWN '$ch' must be suppressed in sensitive financial context",
                window.callback.dispatchKeyEvent(keyDown(kc, deviceId = deviceId, metaState = meta))
            )
            assertTrue(
                "Unprefixed registered scanner UP '$ch' must be suppressed in sensitive financial context",
                window.callback.dispatchKeyEvent(keyUp(kc, deviceId = deviceId, metaState = meta))
            )
        }
        assertTrue(
            "Unprefixed registered scanner ENTER DOWN must be suppressed in sensitive financial context",
            window.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER, deviceId = deviceId))
        )
        assertTrue(
            "Unprefixed registered scanner ENTER UP must be suppressed in sensitive financial context",
            window.callback.dispatchKeyEvent(keyUp(KeyEvent.KEYCODE_ENTER, deviceId = deviceId))
        )
    }

    // =========================================================================
    // Test 1: ChequeManagementBottomSheet و AddEditChequeDialog (اولویت اول: فیلدهای مالی چک)
    // مهار اسکن کامل، اسکن بدون Prefix از دستگاه ثبت‌شده (حتی در حالت غیرفعال)، عدم نشت به مبلغ چک و شناسه صیادی،
    // آزادی کامل کیبورد مجازی و کیبورد فیزیکی عادی، و بازیابی دقیق Window.Callback و مسیر Home
    // =========================================================================
    @Test
    fun t01_chequeManagementAndAddEditDialog_realWindowHookAndFinancialNonLeakage() {
        val vm = prepareArmedSellerViewModel()
        try {
            assertEquals(
                ExternalScanDestination.HOME_SELL_CALCULATOR,
                vm.externalBarcodeManager.getCurrentRoutingContext().destination
            )
            assertEquals(
                ExternalBarcodeBlockReason.ALLOWED,
                vm.externalBarcodeManager.getCurrentRoutingContext().blockReason
            )

            var showCheques by mutableStateOf(true)
            vm.setChequeManagementSheetOpen(true)

            composeTestRule.setContent {
                MyApplicationTheme(darkTheme = false) {
                    CompositionLocalProvider(LocalExternalBarcodeManager provides vm.externalBarcodeManager) {
                        if (showCheques) {
                            ChequeManagementBottomSheet(
                                viewModel = vm,
                                onDismiss = {
                                    showCheques = false
                                    vm.setChequeManagementSheetOpen(false)
                                }
                            )
                        }
                    }
                }
            }

            composeTestRule.waitForIdle()
            val chequeDialog = ShadowDialog.getLatestDialog()
            assertNotNull("ChequeManagementBottomSheet Dialog must exist", chequeDialog)
            val chequeWindow = chequeDialog.window!!

            // ۱. پنجره واقعی مدیریت چک قلاب شده و در کانتکست حساس مالی است
            assertTrue(isExternalBarcodeWindowHookInstalled(chequeWindow))
            assertEquals(1, countExternalBarcodeWindowHookDepth(chequeWindow))
            assertTrue(vm.externalBarcodeManager.getCurrentRoutingContext().isSensitiveContext)
            assertEquals(
                ExternalBarcodeBlockReason.SENSITIVE_CONTEXT,
                vm.externalBarcodeManager.getCurrentRoutingContext().blockReason
            )

            val lookupsBefore = vm.externalBarcodeLookupCount.get()
            dispatchFullPrefixedScanOnWindow(chequeWindow, "RG99001")
            dispatchUnprefixedRegisteredKeysOnWindow(chequeWindow, "123456")
            assertEquals(lookupsBefore, vm.externalBarcodeLookupCount.get())

            // ۲. باز کردن پنجره مستقل AddEditChequeDialog (افزودن/ویرایش چک)
            composeTestRule.mainClock.autoAdvance = false
            composeTestRule.onNodeWithTag("cheque_add_new_button").performClick()
            pumpComposeFrames(8)
            composeTestRule.onNodeWithTag("add_edit_cheque_dialog").assertIsDisplayed()

            val addEditDialog = ShadowDialog.getLatestDialog()
            assertNotNull("AddEditChequeDialog must create its own Dialog", addEditDialog)
            val addEditWindow = addEditDialog.window!!
            assertNotSame("AddEditChequeDialog must have an independent Window", chequeWindow, addEditWindow)
            assertTrue(isExternalBarcodeWindowHookInstalled(addEditWindow))
            assertEquals(1, countExternalBarcodeWindowHookDepth(addEditWindow))
            assertTrue(vm.externalBarcodeManager.getCurrentRoutingContext().isSensitiveContext)

            // ۳. فوکوس روی فیلد «مبلغ چک (تومان)» و تست عدم نشت اسکن کامل و بدون Prefix
            val amountNode = composeTestRule.onNodeWithTag("cheque_amount_input")
            amountNode.performSemanticsAction(SemanticsActions.RequestFocus)
            pumpComposeFrames(16)

            dispatchFullPrefixedScanOnWindow(addEditWindow, "987654321")
            dispatchUnprefixedRegisteredKeysOnWindow(addEditWindow, "778899")
            pumpComposeFrames(6)
            val amountAfterScan = readEditableText("cheque_amount_input")
            assertEquals("Barcode digits must NOT leak into cheque amount field", "", amountAfterScan)

            // ۴. فوکوس روی فیلد «شناسه صیادی ۱۶ رقمی یا شماره سریال چک» و تست عدم نشت (حتی وقتی enabled=false)
            val chequeNumberNode = composeTestRule.onNodeWithTag("cheque_number_input")
            chequeNumberNode.performSemanticsAction(SemanticsActions.RequestFocus)
            pumpComposeFrames(16)

            dispatchFullPrefixedScanOnWindow(addEditWindow, "1122334455667788")
            dispatchUnprefixedRegisteredKeysOnWindow(addEditWindow, "55443322")

            // حتی اگر قابلیت بارکدخوان در تنظیمات موقتاً خاموش شده باشد، دستگاه ثبت‌شده در فیلد مالی چک مهار می‌شود
            vm.externalBarcodeManager.setEnabled(false)
            vm.syncExternalBarcodeRouting()
            dispatchUnprefixedRegisteredKeysOnWindow(addEditWindow, "99001122")
            vm.externalBarcodeManager.setEnabled(true)
            vm.syncExternalBarcodeRouting()

            pumpComposeFrames(6)
            val chequeNumAfterScan = readEditableText("cheque_number_input")
            assertEquals("Barcode digits must NOT leak into Sayadi / cheque number field", "", chequeNumAfterScan)

            // ۵. عملکرد عادی کیبورد مجازی و کیبورد فیزیکی معمولی بدون هیچ اختلالی و ثبت واقعی چک بدون هیچ کاراکتر نشتی
            assertFalse(
                "Normal physical keyboard must pass through untouched in AddEditChequeDialog",
                vm.externalBarcodeManager.onKeyEvent(keyDown(KeyEvent.KEYCODE_5, deviceId = normalPhysicalKeyboard.deviceId))
            )
            assertFalse(
                "Virtual keyboard key must pass through untouched in AddEditChequeDialog",
                vm.externalBarcodeManager.onKeyEvent(keyDown(KeyEvent.KEYCODE_5, deviceId = KeyCharacterMap.VIRTUAL_KEYBOARD))
            )
            val amountSemantics = composeTestRule.onNodeWithTag("cheque_amount_input").fetchSemanticsNode()
            val holderSemantics = composeTestRule.onNodeWithText("نام صادرکننده / مشتری").fetchSemanticsNode()
            val numberSemantics = composeTestRule.onNodeWithTag("cheque_number_input").fetchSemanticsNode()
            val saveButtonSemantics = composeTestRule.onNodeWithText("ثبت قطعی چک").fetchSemanticsNode()

            composeTestRule.runOnUiThread {
                amountSemantics.config[SemanticsActions.SetText].action?.invoke(AnnotatedString("50000000"))
                holderSemantics.config[SemanticsActions.SetText].action?.invoke(AnnotatedString("مشتری تست"))
                numberSemantics.config[SemanticsActions.SetText].action?.invoke(AnnotatedString("1234567890123456"))
            }
            pumpComposeFrames(8)
            composeTestRule.runOnUiThread {
                saveButtonSemantics.config[SemanticsActions.OnClick].action?.invoke()
            }
            pumpComposeFrames(10)
            composeTestRule.mainClock.autoAdvance = true
            composeTestRule.waitForIdle()

            // ۶. بسته شدن AddEditChequeDialog -> بازیابی دقیق Window.Callback و ذخیره دقیق مبلغ/شماره چک بدون هیچ رقم بارکد
            assertFalse(isExternalBarcodeWindowHookInstalled(addEditWindow))
            assertTrue(isExternalBarcodeWindowHookInstalled(chequeWindow))
            assertEquals(lookupsBefore, vm.externalBarcodeLookupCount.get())

            val db = AppDatabase.getInstance(app)
            waitUntil(3000L) { runBlocking { db.chequeDao().getAllChequesList().size == 1 } }
            val savedCheques = runBlocking { db.chequeDao().getAllChequesList() }
            assertEquals(1, savedCheques.size)
            assertEquals(50_000_000L, savedCheques.first().amount)
            assertEquals("1234567890123456", savedCheques.first().chequeNumber)
            assertEquals("مشتری تست", savedCheques.first().accountHolder)

            // ۷. بستن ChequeManagementBottomSheet -> بازیابی دقیق Window.Callback و بازگشت به مسیر عادی Home
            showCheques = false
            vm.setChequeManagementSheetOpen(false)
            composeTestRule.waitForIdle()
            assertFalse(isExternalBarcodeWindowHookInstalled(chequeWindow))
            assertFalse(vm.externalBarcodeManager.getCurrentRoutingContext().isSensitiveContext)
            assertEquals(
                ExternalScanDestination.HOME_SELL_CALCULATOR,
                vm.externalBarcodeManager.getCurrentRoutingContext().destination
            )
            assertEquals(
                ExternalBarcodeBlockReason.ALLOWED,
                vm.externalBarcodeManager.getCurrentRoutingContext().blockReason
            )
        } finally {
            clearViewModel(vm)
        }
    }

    // =========================================================================
    // Test 2: مهار دنباله اسکن ناقص (Mid-Scan Tail) در AddEditChequeDialog و دیالوگ حذف چک (AlertDialog)
    // حتی در حالت Standalone بدون ست شدن دستی flag صفحه، DisposableEffect کانتکست حساس را تضمین می‌کند
    // =========================================================================
    @Test
    fun t02_chequeManagement_incompleteMidScanTailAndDeleteAlertDialog_realWindowSuppression() {
        val vm = prepareArmedSellerViewModel()
        try {
            val db = AppDatabase.getInstance(app)
            val seededCheque = ChequeEntity(
                id = 501L,
                type = ChequeEntity.TYPE_RECEIVABLE,
                chequeNumber = "1234567890123456",
                bankName = "بانک ملت",
                accountHolder = "مشتری تست محافظت چک",
                amount = 25_000_000L,
                issueDateShamsi = "1404/01/10",
                dueDateShamsi = "1404/02/10",
                dueTimestamp = System.currentTimeMillis() + 86_400_000L * 10
            )
            runBlocking { db.chequeDao().insertCheque(seededCheque) }

            var showCheques by mutableStateOf(false)
            composeTestRule.setContent {
                MyApplicationTheme(darkTheme = false) {
                    CompositionLocalProvider(LocalExternalBarcodeManager provides vm.externalBarcodeManager) {
                        if (showCheques) {
                            ChequeManagementBottomSheet(
                                viewModel = vm,
                                onDismiss = { showCheques = false }
                            )
                        }
                    }
                }
            }
            composeTestRule.waitForIdle()

            // ۱. شروع یک اسکن ناقص روی صفحه اصلی (F9 + "12") پیش از باز شدن دیالوگ چک
            assertTrue(vm.externalBarcodeManager.onKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode)))
            assertTrue(vm.externalBarcodeManager.onKeyEvent(keyDown(KeyEvent.KEYCODE_1)))
            assertTrue(vm.externalBarcodeManager.onKeyEvent(keyDown(KeyEvent.KEYCODE_2)))
            assertFalse("Manager must be mid-capture before cheque sheet opens", vm.externalBarcodeManager.isBufferEmpty())

            // ۲. باز شدن پنجره چک (بدون setChequeManagementSheetOpen -> تست مستقل DisposableEffect)
            showCheques = true
            composeTestRule.waitForIdle()
            assertTrue(vm.externalBarcodeManager.getCurrentRoutingContext().isSensitiveContext)

            // باز کردن AddEditChequeDialog و ارسال دنباله باقیمانده اسکن ناقص ("3456" + Enter) به Window واقعی
            composeTestRule.mainClock.autoAdvance = false
            composeTestRule.onNodeWithTag("cheque_add_new_button").performClick()
            pumpComposeFrames(8)
            val addEditWindow = ShadowDialog.getLatestDialog().window!!
            assertTrue(isExternalBarcodeWindowHookInstalled(addEditWindow))

            val amountNode = composeTestRule.onNodeWithTag("cheque_amount_input")
            amountNode.performSemanticsAction(SemanticsActions.RequestFocus)
            pumpComposeFrames(16)

            for (ch in "3456") {
                val (kc, meta) = charToKeyPair(ch)
                assertTrue(addEditWindow.callback.dispatchKeyEvent(keyDown(kc, metaState = meta)))
                assertTrue(addEditWindow.callback.dispatchKeyEvent(keyUp(kc, metaState = meta)))
            }
            assertTrue(addEditWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER)))
            assertTrue(addEditWindow.callback.dispatchKeyEvent(keyUp(KeyEvent.KEYCODE_ENTER)))
            pumpComposeFrames(6)

            assertEquals(
                "Incomplete scan tail must NOT leak into cheque amount field",
                "",
                readEditableText("cheque_amount_input")
            )

            // بستن AddEditChequeDialog
            composeTestRule.onNodeWithTag("add_edit_cheque_close_button")
                .performSemanticsAction(SemanticsActions.OnClick)
            pumpComposeFrames(10)
            composeTestRule.mainClock.autoAdvance = true
            composeTestRule.waitForIdle()

            // ۳. باز کردن AlertDialog حذف چک و اطمینان از قلاب شدن Window و عدم حذف چک با Enter بارکدخوان
            waitUntil(2500L) {
                runCatching {
                    composeTestRule.onNodeWithContentDescription("حذف").assertExists()
                    true
                }.getOrDefault(false)
            }
            composeTestRule.onNodeWithContentDescription("حذف").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("حذف قطعی").assertIsDisplayed()

            val deleteDialog = ShadowDialog.getLatestDialog()
            assertNotNull("Delete confirmation AlertDialog must exist", deleteDialog)
            val deleteWindow = deleteDialog.window!!
            assertTrue(isExternalBarcodeWindowHookInstalled(deleteWindow))
            assertEquals(1, countExternalBarcodeWindowHookDepth(deleteWindow))

            dispatchFullPrefixedScanOnWindow(deleteWindow, "998877")
            dispatchUnprefixedRegisteredKeysOnWindow(deleteWindow, "12")
            composeTestRule.waitForIdle()

            // دیالوگ هنوز باز است و چک حذف نشده است
            composeTestRule.onNodeWithText("حذف قطعی").assertIsDisplayed()
            val remainingCheques = runBlocking { db.chequeDao().getAllChequesList() }
            assertEquals(1, remainingCheques.size)

            // بستن دیالوگ حذف و پنجره چک و بررسی بازیابی Callback
            composeTestRule.onNodeWithText("انصراف").performClick()
            composeTestRule.waitForIdle()
            assertFalse(isExternalBarcodeWindowHookInstalled(deleteWindow))

            showCheques = false
            composeTestRule.waitForIdle()
            assertFalse(vm.externalBarcodeManager.getCurrentRoutingContext().isSensitiveContext)
            assertEquals(
                ExternalScanDestination.HOME_SELL_CALCULATOR,
                vm.externalBarcodeManager.getCurrentRoutingContext().destination
            )
        } finally {
            clearViewModel(vm)
        }
    }

    // =========================================================================
    // Test 3: HelpGuideBottomSheet روی Window واقعی Dialog
    // =========================================================================
    @Test
    fun t03_helpGuideBottomSheet_realDialogWindowHook_suppressesFullAndTailScan_allowsNormalKeyboard() {
        val vm = prepareArmedSellerViewModel()
        try {
            var showHelp by mutableStateOf(false)
            composeTestRule.setContent {
                MyApplicationTheme(darkTheme = false) {
                    CompositionLocalProvider(LocalExternalBarcodeManager provides vm.externalBarcodeManager) {
                        if (showHelp) {
                            HelpGuideBottomSheet(
                                onDismiss = {
                                    showHelp = false
                                    vm.setHelpGuideOpen(false)
                                }
                            )
                        }
                    }
                }
            }
            composeTestRule.waitForIdle()

            // شروع اسکن ناقص پیش از باز شدن راهنما
            assertTrue(vm.externalBarcodeManager.onKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode)))
            assertTrue(vm.externalBarcodeManager.onKeyEvent(keyDown(KeyEvent.KEYCODE_9)))
            assertFalse(vm.externalBarcodeManager.isBufferEmpty())

            // باز کردن پنجره واقعی HelpGuideBottomSheet
            vm.setHelpGuideOpen(true)
            showHelp = true
            composeTestRule.waitForIdle()

            val helpDialog = ShadowDialog.getLatestDialog()
            assertNotNull("HelpGuideBottomSheet Dialog must exist", helpDialog)
            val helpWindow = helpDialog.window!!
            assertTrue(isExternalBarcodeWindowHookInstalled(helpWindow))
            assertEquals(1, countExternalBarcodeWindowHookDepth(helpWindow))
            assertEquals(ExternalScanDestination.NONE, vm.externalBarcodeManager.getCurrentRoutingContext().destination)

            val searchNode = composeTestRule.onNodeWithTag("help_guide_search_input")
            searchNode.performClick()
            composeTestRule.waitForIdle()

            // ۱. مهار دنباله اسکن ناقص روی Window واقعی راهنما
            val lookupsBefore = vm.externalBarcodeLookupCount.get()
            for (ch in "8765") {
                val (kc, meta) = charToKeyPair(ch)
                assertTrue(helpWindow.callback.dispatchKeyEvent(keyDown(kc, metaState = meta)))
                assertTrue(helpWindow.callback.dispatchKeyEvent(keyUp(kc, metaState = meta)))
            }
            assertTrue(helpWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER)))
            assertTrue(helpWindow.callback.dispatchKeyEvent(keyUp(KeyEvent.KEYCODE_ENTER)))

            // ۲. مهار اسکن کامل با Prefix روی Window واقعی راهنما
            dispatchFullPrefixedScanOnWindow(helpWindow, "RG12345")
            composeTestRule.waitForIdle()
            assertEquals(lookupsBefore, vm.externalBarcodeLookupCount.get())
            assertFalse(
                "Barcode characters must NOT leak into HelpGuide search input",
                runCatching { searchNode.assertTextContains("RG123", substring = true) }.isSuccess ||
                    runCatching { searchNode.assertTextContains("8765", substring = true) }.isSuccess
            )

            // ۳. آزادی کامل کیبورد عادی فیزیکی و مجازی
            assertFalse(
                vm.externalBarcodeManager.onKeyEvent(keyDown(KeyEvent.KEYCODE_A, deviceId = normalPhysicalKeyboard.deviceId))
            )
            searchNode.performTextInput("اجرت")
            composeTestRule.waitForIdle()
            searchNode.assertTextContains("اجرت", substring = true)

            // ۴. بستن و بازیابی دقیق Window.Callback و مسیر Home
            showHelp = false
            vm.setHelpGuideOpen(false)
            composeTestRule.waitForIdle()
            assertFalse(isExternalBarcodeWindowHookInstalled(helpWindow))
            assertEquals(
                ExternalScanDestination.HOME_SELL_CALCULATOR,
                vm.externalBarcodeManager.getCurrentRoutingContext().destination
            )
            assertEquals(
                ExternalBarcodeBlockReason.ALLOWED,
                vm.externalBarcodeManager.getCurrentRoutingContext().blockReason
            )
        } finally {
            clearViewModel(vm)
        }
    }

    // =========================================================================
    // Test 4: NewsBottomSheet، NewsDetailDialog و PersonalityNotificationDialog روی Windowهای واقعی
    // =========================================================================
    @Test
    fun t04_newsBottomSheetAndChildDialogs_realWindowHook_suppressesFullAndTailScan_allowsNormalKeyboard() {
        val vm = prepareArmedSellerViewModel()
        val newsVm = NewsViewModel(app)
        try {
            var showNews by mutableStateOf(false)
            composeTestRule.setContent {
                MyApplicationTheme(darkTheme = false) {
                    CompositionLocalProvider(LocalExternalBarcodeManager provides vm.externalBarcodeManager) {
                        if (showNews) {
                            NewsBottomSheet(
                                onDismiss = {
                                    showNews = false
                                    vm.setNewsSheetOpen(false)
                                },
                                viewModel = newsVm
                            )
                        }
                    }
                }
            }
            composeTestRule.waitForIdle()

            // شروع اسکن ناقص پیش از باز شدن اخبار بازار
            assertTrue(vm.externalBarcodeManager.onKeyEvent(keyDown(ExternalBarcodePrefix.F9.keyCode)))
            assertTrue(vm.externalBarcodeManager.onKeyEvent(keyDown(KeyEvent.KEYCODE_7)))
            assertFalse(vm.externalBarcodeManager.isBufferEmpty())

            // ۱. باز کردن پنجره واقعی NewsBottomSheet
            vm.setNewsSheetOpen(true)
            showNews = true
            composeTestRule.waitForIdle()

            val newsDialog = ShadowDialog.getLatestDialog()
            assertNotNull("NewsBottomSheet Dialog must exist", newsDialog)
            val newsWindow = newsDialog.window!!
            assertTrue(isExternalBarcodeWindowHookInstalled(newsWindow))
            assertEquals(1, countExternalBarcodeWindowHookDepth(newsWindow))
            assertEquals(ExternalScanDestination.NONE, vm.externalBarcodeManager.getCurrentRoutingContext().destination)

            // مهار دنباله اسکن ناقص + اسکن کامل روی Window واقعی اخبار
            val lookupsBefore = vm.externalBarcodeLookupCount.get()
            for (ch in "6543") {
                val (kc, meta) = charToKeyPair(ch)
                assertTrue(newsWindow.callback.dispatchKeyEvent(keyDown(kc, metaState = meta)))
                assertTrue(newsWindow.callback.dispatchKeyEvent(keyUp(kc, metaState = meta)))
            }
            assertTrue(newsWindow.callback.dispatchKeyEvent(keyDown(KeyEvent.KEYCODE_ENTER)))
            assertTrue(newsWindow.callback.dispatchKeyEvent(keyUp(KeyEvent.KEYCODE_ENTER)))

            dispatchFullPrefixedScanOnWindow(newsWindow, "RG77889")
            composeTestRule.waitForIdle()
            assertEquals(lookupsBefore, vm.externalBarcodeLookupCount.get())
            assertEquals("", newsVm.uiState.value.searchQuery)

            // ۲. باز کردن پنجره مستقل NewsDetailDialog و بررسی نصب/بازیابی Hook و مهار اسکن
            newsVm.selectNewsDetail(
                NewsItem(
                    id = "test-news-1",
                    title = "تحلیل بازار جهانی طلا",
                    content = "متن تستی خبر بازار طلا برای بررسی محافظت پنجره جزئیات خبر.",
                    category = "commodities",
                    source = "ZarNegar Test"
                )
            )
            composeTestRule.waitForIdle()
            val detailDialog = ShadowDialog.getLatestDialog()
            assertNotNull("NewsDetailDialog must exist", detailDialog)
            val detailWindow = detailDialog.window!!
            assertNotSame("NewsDetailDialog must have an independent Window", newsWindow, detailWindow)
            assertTrue(isExternalBarcodeWindowHookInstalled(detailWindow))
            assertEquals(1, countExternalBarcodeWindowHookDepth(detailWindow))
            dispatchFullPrefixedScanOnWindow(detailWindow, "RG55443")
            assertEquals(lookupsBefore, vm.externalBarcodeLookupCount.get())

            newsVm.selectNewsDetail(null)
            composeTestRule.waitForIdle()
            assertFalse(isExternalBarcodeWindowHookInstalled(detailWindow))

            // ۳. باز کردن AlertDialog تنظیمات اعلان چهره‌های برجسته (PersonalityNotificationDialog)
            newsVm.setNotificationSettingsOpen(true)
            composeTestRule.waitForIdle()
            val notifDialog = ShadowDialog.getLatestDialog()
            assertNotNull("PersonalityNotificationDialog AlertDialog must exist", notifDialog)
            val notifWindow = notifDialog.window!!
            assertNotSame("PersonalityNotificationDialog must have an independent Window", newsWindow, notifWindow)
            assertTrue(isExternalBarcodeWindowHookInstalled(notifWindow))
            assertEquals(1, countExternalBarcodeWindowHookDepth(notifWindow))
            dispatchFullPrefixedScanOnWindow(notifWindow, "RG33221")
            assertEquals(lookupsBefore, vm.externalBarcodeLookupCount.get())

            newsVm.setNotificationSettingsOpen(false)
            composeTestRule.waitForIdle()
            assertFalse(isExternalBarcodeWindowHookInstalled(notifWindow))

            // ۴. آزادی کیبورد فیزیکی معمولی
            assertFalse(
                vm.externalBarcodeManager.onKeyEvent(keyDown(KeyEvent.KEYCODE_G, deviceId = normalPhysicalKeyboard.deviceId))
            )

            // ۵. بستن NewsBottomSheet و بازیابی دقیق Window.Callback و مسیر Home
            showNews = false
            vm.setNewsSheetOpen(false)
            composeTestRule.waitForIdle()
            assertFalse(isExternalBarcodeWindowHookInstalled(newsWindow))
            assertEquals(
                ExternalScanDestination.HOME_SELL_CALCULATOR,
                vm.externalBarcodeManager.getCurrentRoutingContext().destination
            )
            assertEquals(
                ExternalBarcodeBlockReason.ALLOWED,
                vm.externalBarcodeManager.getCurrentRoutingContext().blockReason
            )
        } finally {
            clearViewModel(newsVm)
            clearViewModel(vm)
        }
    }
}
