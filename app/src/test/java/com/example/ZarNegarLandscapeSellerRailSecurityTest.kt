package com.example

import android.app.Application
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.example.data.barcode.ExternalBarcodeBlockReason
import com.example.data.barcode.ExternalBarcodeConfig
import com.example.data.barcode.ExternalBarcodeManager
import com.example.data.barcode.ExternalBarcodePrefix
import com.example.data.barcode.ExternalBarcodeSuffix
import com.example.data.barcode.ExternalScanDestination
import com.example.data.barcode.ExternalScanDeviceInfo
import com.example.data.db.AppDatabase
import com.example.data.preferences.ExternalBarcodePreferences
import com.example.data.security.BiometricSecurityManager
import com.example.data.util.SubscriptionManager
import com.example.ui.components.isExternalBarcodeWindowHookInstalled
import com.example.ui.screens.SellerReportDialogTelemetry
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.InvoiceMode
import com.example.ui.viewmodel.StartupState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * تست واقعی احراز هویت (performSecurityCheck + BiometricPrompt + WalletPinDialog) و عدم نشت بارکدخوان HID
 * به فیلد رمز روی MainActivity واقعی (FragmentActivity) در حالت Landscape فروشنده.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1024dp-h640dp-land-xxhdpi")
class ZarNegarLandscapeSellerRailSecurityTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        SubscriptionManager.currentTimeProvider = { System.currentTimeMillis() }
        SellerReportDialogTelemetry.reset()
        BiometricSecurityManager.resetSessionLock()
    }

    @After
    fun tearDown() {
        SubscriptionManager.currentTimeProvider = { System.currentTimeMillis() }
        BiometricSecurityManager.resetSessionLock()
        BiometricSecurityManager.setWalletLockEnabled(app, false)
        BiometricSecurityManager.setWalletBackupPin(app, null)
        SellerReportDialogTelemetry.reset()
        ExternalBarcodePreferences.clearAll(app)
        runCatching {
            val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
            field.isAccessible = true
            (field.get(null) as? AppDatabase)?.close()
            field.set(null, null)
        }
    }

    private fun mainViewModel(): GoldCalculatorViewModel {
        return ViewModelProvider(composeTestRule.activity)[GoldCalculatorViewModel::class.java]
    }

    private fun pumpUntil(timeoutMs: Long = 8000L, predicate: () -> Boolean) {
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

    private fun triggerBiometricFallbackToPin() {
        val activity = composeTestRule.activity
        pumpUntil {
            activity.supportFragmentManager.findFragmentByTag("androidx.biometric.BiometricFragment") != null
        }
        val biometricFragment = activity.supportFragmentManager.findFragmentByTag("androidx.biometric.BiometricFragment")
        assertNotNull("BiometricFragment must be launched by performSecurityCheck", biometricFragment)
        composeTestRule.runOnIdle {
            val clazz = biometricFragment!!.javaClass
            val sendErrorMethod = clazz.declaredMethods.firstOrNull {
                it.name == "sendErrorAndDismiss" && it.parameterTypes.size == 2
            }
            if (sendErrorMethod != null) {
                sendErrorMethod.isAccessible = true
                sendErrorMethod.invoke(biometricFragment, androidx.biometric.BiometricPrompt.ERROR_NEGATIVE_BUTTON, "ورود با رمز")
            } else {
                val vmField = clazz.getDeclaredField("mViewModel")
                vmField.isAccessible = true
                val bioVm = vmField.get(biometricFragment)
                val getCb = bioVm.javaClass.getDeclaredMethod("getClientCallback")
                getCb.isAccessible = true
                val cb = getCb.invoke(bioVm) as androidx.biometric.BiometricPrompt.AuthenticationCallback
                cb.onAuthenticationError(androidx.biometric.BiometricPrompt.ERROR_NEGATIVE_BUTTON, "ورود با رمز")
            }
        }
        pumpUntil {
            composeTestRule.onAllNodes(hasTestTag("wallet_pin_submit_button")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun prepareMainActivitySellerLocked(): GoldCalculatorViewModel {
        val vm = mainViewModel()
        pumpUntil { vm.startupState.value is StartupState.Ready }
        val activity = composeTestRule.activity
        BiometricSecurityManager.setWalletBackupPin(activity, "1375")
        BiometricSecurityManager.setWalletLockEnabled(activity, true)
        BiometricSecurityManager.resetSessionLock()
        composeTestRule.runOnIdle {
            vm.dismissWelcomeDialog()
            vm.toggleSellerMode(true)
            vm.setInvoiceMode(InvoiceMode.SELL, clearInvoice = true)
            vm.toggleWalletBiometric(true)
        }
        pumpUntil { vm.uiState.value.isSellerMode && vm.uiState.value.isWalletBiometricEnabled }
        return vm
    }

    private fun keyEvent(action: Int, keyCode: Int, deviceId: Int = 77): KeyEvent {
        return KeyEvent(0L, 0L, action, keyCode, 0, 0, deviceId, 0, 0, InputDevice.SOURCE_KEYBOARD)
    }

    @Test
    fun s01_performSecurityCheck_cancelledAuthLoadsZeroFinancialData_andCorrectPinOpensDirectReports() {
        val vm = prepareMainActivitySellerLocked()
        SellerReportDialogTelemetry.reset()

        // ۱. کلیک روی ترازنامه -> BiometricPrompt اجرا می‌شود و هیچ داده مالی جمع‌آوری نمی‌شود
        composeTestRule.onNodeWithTag("side_nav_gold_balance").performScrollTo().performClick()
        triggerBiometricFallbackToPin()
        val pinDialog1 = ShadowDialog.getLatestDialog()
        assertNotNull("PIN dialog window must open", pinDialog1)
        assertTrue("PIN dialog must be showing", pinDialog1.isShowing)
        composeTestRule.onNodeWithTag("wallet_pin_submit_button").assertExists().assertIsEnabled()
        assertFalse("Gold Balance must stay closed before auth", vm.uiState.value.isDirectGoldBalanceDialogOpen)
        assertEquals("Zero Gold Balance collectors before auth", 0, SellerReportDialogTelemetry.goldBalanceHostStartCount.get())

        // ۲. لغو احراز هویت -> هیچ گزارش مالی باز نشود و هیچ Collector شروع نشود
        composeTestRule.onNodeWithText("انصراف").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("wallet_pin_submit_button").assertDoesNotExist()
        assertFalse(vm.uiState.value.isDirectGoldBalanceDialogOpen)
        assertEquals(0, SellerReportDialogTelemetry.goldBalanceHostStartCount.get())

        // ۳. کلیک روی آمار فروش -> Fallback به دیالوگ رمز -> ورود رمز صحیح -> باز شدن مستقیم آمار فروش بدون فاکتورها
        composeTestRule.onNodeWithTag("side_nav_sales_report").performScrollTo().performClick()
        triggerBiometricFallbackToPin()
        val pinDialog2 = ShadowDialog.getLatestDialog()
        assertNotNull("PIN dialog window must open for sales report", pinDialog2)
        assertTrue("PIN dialog must be showing for sales report", pinDialog2.isShowing)
        composeTestRule.onNodeWithTag("wallet_pin_submit_button").assertExists().assertIsEnabled()
        assertFalse(vm.uiState.value.isDirectSalesReportDialogOpen)
        assertEquals(0, SellerReportDialogTelemetry.salesReportHostStartCount.get())

        composeTestRule.onNode(hasSetTextAction() and hasText("رمز عبور پشتیبان")).performTextInput("1375")
        composeTestRule.onNodeWithTag("wallet_pin_submit_button").performClick()
        pumpUntil {
            vm.uiState.value.isDirectSalesReportDialogOpen &&
                SellerReportDialogTelemetry.activeSalesReportHostCollectors.get() == 1
        }
        assertFalse("SellerInvoicesBottomSheet must NOT open", vm.uiState.value.isSellerInvoicesSheetOpen)
        composeTestRule.onNodeWithTag("sales_report_modal_dialog").assertExists()
    }

    @Test
    fun s02_hidScannerBlockedDuringPinAuth_neverLeaksIntoPinField_andRestoresHomeScanAfterCancel() {
        val scannerDevice = ExternalScanDeviceInfo(
            deviceId = 77,
            name = "ZarNegar BT HID",
            descriptor = "bt-hid-77",
            vendorId = 0x1234,
            productId = 0x5678,
            isVirtual = false,
            isExternal = true
        )
        val vm = prepareMainActivitySellerLocked()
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
        composeTestRule.runOnIdle {
            manager.onActivityResumed()
            vm.syncExternalBarcodeRouting()
        }
        pumpUntil {
            manager.getCurrentRoutingContext().destination == ExternalScanDestination.HOME_SELL_CALCULATOR &&
                manager.getCurrentRoutingContext().blockReason == ExternalBarcodeBlockReason.ALLOWED
        }

        // کلیک روی ترازنامه -> ابتدا BiometricPrompt و سپس دیالوگ رمز در SENSITIVE_CONTEXT
        composeTestRule.onNodeWithTag("side_nav_gold_balance").performScrollTo().performClick()
        pumpUntil {
            manager.getCurrentRoutingContext().blockReason == ExternalBarcodeBlockReason.SENSITIVE_CONTEXT
        }
        triggerBiometricFallbackToPin()
        pumpUntil {
            manager.getCurrentRoutingContext().blockReason == ExternalBarcodeBlockReason.SENSITIVE_CONTEXT
        }
        composeTestRule.onNodeWithTag("wallet_pin_submit_button").assertExists().assertIsEnabled()
        val pinDialog = ShadowDialog.getLatestDialog()
        assertNotNull("PIN dialog window must exist", pinDialog)
        val pinWindow = pinDialog.window!!
        assertTrue("ExternalBarcodeDialogWindowHook must be installed on WalletPinDialog", isExternalBarcodeWindowHookInstalled(pinWindow))

        // ارسال فریم بارکد مستقیماً به Window.Callback واقعی پنجره WalletPinDialog -> کاملاً مهار شود
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_F9)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_F9)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_1)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_1)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_3)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_3)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_7)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_7)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_5)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_5)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)))
        assertTrue(pinWindow.callback.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)))

        // همچنین ارسال فریم به MainActivity.dispatchKeyEvent در زمان باز بودن رمز -> مهار کامل
        val activity = composeTestRule.activity
        assertTrue(activity.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_F9)))
        assertTrue(activity.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_F9)))
        assertTrue(activity.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)))
        assertTrue(activity.dispatchKeyEvent(keyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)))

        // کلیک روی تأیید بدون تایپ دستی -> باید به دلیل خالی بودن فیلد رمز ناموفق باشد (هیچ رقمی نشت نکرده!)
        composeTestRule.onNodeWithTag("wallet_pin_submit_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse("Gold Balance must NOT unlock from leaked barcode digits", vm.uiState.value.isDirectGoldBalanceDialogOpen)

        // انصراف -> بازگشت به Context مجاز اسکن صفحه اصلی
        composeTestRule.onNodeWithText("انصراف").performClick()
        pumpUntil {
            manager.getCurrentRoutingContext().destination == ExternalScanDestination.HOME_SELL_CALCULATOR &&
                manager.getCurrentRoutingContext().blockReason == ExternalBarcodeBlockReason.ALLOWED
        }
    }
}
