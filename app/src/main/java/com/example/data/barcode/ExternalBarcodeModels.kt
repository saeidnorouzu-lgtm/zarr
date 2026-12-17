package com.example.data.barcode

import android.view.KeyEvent
import androidx.compose.runtime.Immutable

/**
 * پیشوندهای عملکردی غیرمتنی (Non-text Function Keys) جهت تشخیص قطعی اسکن بارکدخوان HID
 * از تایپ عادی کاربر.
 */
enum class ExternalBarcodePrefix(
    val prefKey: String,
    val keyCode: Int,
    val shortLabel: String,
    val displayLabel: String
) {
    F9(
        prefKey = "F9",
        keyCode = KeyEvent.KEYCODE_F9,
        shortLabel = "F9",
        displayLabel = "کلید F9 (پیشنهادی)"
    ),
    F8(
        prefKey = "F8",
        keyCode = KeyEvent.KEYCODE_F8,
        shortLabel = "F8",
        displayLabel = "کلید F8"
    ),
    F10(
        prefKey = "F10",
        keyCode = KeyEvent.KEYCODE_F10,
        shortLabel = "F10",
        displayLabel = "کلید F10"
    ),
    F11(
        prefKey = "F11",
        keyCode = KeyEvent.KEYCODE_F11,
        shortLabel = "F11",
        displayLabel = "کلید F11"
    ),
    F12(
        prefKey = "F12",
        keyCode = KeyEvent.KEYCODE_F12,
        shortLabel = "F12",
        displayLabel = "کلید F12"
    );

    companion object {
        fun fromPrefKey(value: String?): ExternalBarcodePrefix {
            return entries.firstOrNull { it.prefKey.equals(value, ignoreCase = true) } ?: F9
        }
    }
}

/**
 * پسوندهای استاندارد پایان بارکد در بارکدخوان‌های HID.
 */
enum class ExternalBarcodeSuffix(
    val prefKey: String,
    val shortLabel: String,
    val displayLabel: String
) {
    ENTER(
        prefKey = "ENTER",
        shortLabel = "Enter",
        displayLabel = "کلید Enter (پیشنهادی)"
    ),
    TAB(
        prefKey = "TAB",
        shortLabel = "Tab",
        displayLabel = "کلید Tab"
    );

    fun matches(keyCode: Int): Boolean = when (this) {
        ENTER -> keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        TAB -> keyCode == KeyEvent.KEYCODE_TAB
    }

    companion object {
        fun fromPrefKey(value: String?): ExternalBarcodeSuffix {
            return entries.firstOrNull { it.prefKey.equals(value, ignoreCase = true) } ?: ENTER
        }
    }
}

/**
 * پیکربندی ذخیره‌شده غیرحساس بارکدخوان خارجی (در SharedPreferences).
 */
@Immutable
data class ExternalBarcodeConfig(
    val enabled: Boolean = false,
    val isVerified: Boolean = false,
    val prefix: ExternalBarcodePrefix = ExternalBarcodePrefix.F9,
    val suffix: ExternalBarcodeSuffix = ExternalBarcodeSuffix.ENTER,
    val registeredDeviceDescriptor: String? = null,
    val registeredDeviceName: String? = null,
    val registeredVendorId: Int = 0,
    val registeredProductId: Int = 0,
    val requireRegisteredDevice: Boolean = false
) {
    /**
     * قابلیت اسکن مستقیم مالی فقط زمانی مسلح (Armed) است که هم کاربر آن را فعال کرده باشد
     * و هم تست پیکربندی با موفقیت انجام شده باشد.
     */
    val isArmed: Boolean
        get() = enabled && isVerified

    val hasRegisteredDevice: Boolean
        get() = !registeredDeviceDescriptor.isNullOrBlank() ||
            (registeredVendorId > 0 && registeredProductId > 0)
}

/**
 * مشخصات دستگاه ورودی سخت‌افزاری استخراج‌شده از Android InputDevice.
 */
@Immutable
data class ExternalScanDeviceInfo(
    val deviceId: Int,
    val name: String? = null,
    val descriptor: String? = null,
    val vendorId: Int = 0,
    val productId: Int = 0,
    val isVirtual: Boolean = false,
    val isExternal: Boolean = false
)

/**
 * مقصد مجاز و صریح دریافت مستقیم بارکد در وضعیت فعلی برنامه.
 */
enum class ExternalScanDestination {
    NONE,
    SETTINGS_TEST,
    HOME_SELL_CALCULATOR,
    INVENTORY_LOOKUP,
    INVENTORY_STOCKTAKING
}

/**
 * دلیل غیرفعال یا مسدود بودن مسیر مستقیم در وضعیت فعلی (برای شفافیت و Fail-Safe).
 */
enum class ExternalBarcodeBlockReason {
    ALLOWED,
    DISABLED,
    NOT_VERIFIED,
    NOT_FOREGROUND,
    STARTUP_NOT_READY,
    SENSITIVE_CONTEXT,
    CAMERA_SCANNER_OPEN,
    FINANCIAL_OPERATION_IN_FLIGHT,
    BACKUP_OR_RESTORE_ACTIVE,
    UNSUPPORTED_SCREEN,
    NO_ACTIVE_TARGET
}

/**
 * تصمیم مسیریابی فعال که توسط صفحه و وضعیت Lifecycle به مدیر بارکدخوان اعلام می‌شود.
 */
@Immutable
data class ExternalBarcodeRoutingContext(
    val destination: ExternalScanDestination = ExternalScanDestination.NONE,
    val blockReason: ExternalBarcodeBlockReason = ExternalBarcodeBlockReason.NO_ACTIVE_TARGET,
    val isSensitiveContext: Boolean = false
)

/**
 * دلایل شکست اعتبارسنجی یا دریافت یک فریم بارکد.
 */
enum class ExternalScanFailureReason {
    MISSING_PREFIX,
    MISSING_SUFFIX,
    TIMEOUT,
    TOO_SHORT,
    TOO_LONG,
    INVALID_CHARACTERS,
    UNREGISTERED_DEVICE,
    VIRTUAL_OR_UNKNOWN_DEVICE,
    DEVICE_DISCONNECTED,
    CONTEXT_CHANGED,
    DUPLICATE_HARDWARE_BURST
}

/**
 * نتیجه یک اسکن آزمایشی در بخش تنظیمات بارکدخوان خارجی (کاملاً ایزوله بدون عملیات مالی یا دیتابیس).
 */
@Immutable
data class ExternalScanTestResult(
    val barcode: String,
    val success: Boolean,
    val prefixValid: Boolean,
    val suffixValid: Boolean,
    val isHardwareDeviceRegistered: Boolean = false,
    val deviceName: String? = null,
    val deviceDescriptor: String? = null,
    val vendorId: Int = 0,
    val productId: Int = 0,
    val failureReason: ExternalScanFailureReason? = null,
    val guidanceMessage: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

/**
 * رویداد بارکد معتبر آماده تحویل به مقصد فعال زرنگار.
 */
@Immutable
data class ExternalBarcodeScanEvent(
    val barcode: String,
    val destination: ExternalScanDestination,
    val deviceName: String?,
    val receivedAtElapsedMs: Long,
    val sequenceId: Long
)

/**
 * وضعیت سبک و خواندنی برای UI (بدون هیچ Collector اضافی روی HomeUiSlices).
 */
@Immutable
data class ExternalBarcodeUiStatus(
    val config: ExternalBarcodeConfig = ExternalBarcodeConfig(),
    val isTestListening: Boolean = false,
    val lastTestResult: ExternalScanTestResult? = null
)

/**
 * قرارداد توسعه‌پذیر برای منابع آینده ورودی بارکد (مثلاً Bluetooth SPP، BLE GATT یا USB Serial)
 * بدون تحمیل پیچیدگی یا وابستگی اضافه در فاز فعلی HID Keyboard.
 */
interface ExternalBarcodeInputSource {
    val protocolName: String
    fun start()
    fun stop()
}
