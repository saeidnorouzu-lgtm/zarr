package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.example.data.barcode.ExternalBarcodeConfig
import com.example.data.barcode.ExternalBarcodePrefix
import com.example.data.barcode.ExternalBarcodeSuffix

/**
 * ذخیره‌سازی تنظیمات غیرحساس بارکدخوان خارجی HID در SharedPreferences
 * (بدون ایجاد هیچ جدول یا ستون جدید در دیتابیس Room).
 */
object ExternalBarcodePreferences {
    private const val PREFS_NAME = "zarnegar_external_barcode_prefs"
    private const val KEY_ENABLED = "key_external_barcode_enabled"
    private const val KEY_VERIFIED = "key_external_barcode_verified"
    private const val KEY_PREFIX = "key_external_barcode_prefix"
    private const val KEY_SUFFIX = "key_external_barcode_suffix"
    private const val KEY_DEVICE_DESCRIPTOR = "key_external_barcode_device_descriptor"
    private const val KEY_DEVICE_NAME = "key_external_barcode_device_name"
    private const val KEY_DEVICE_VENDOR_ID = "key_external_barcode_vendor_id"
    private const val KEY_DEVICE_PRODUCT_ID = "key_external_barcode_product_id"
    private const val KEY_REQUIRE_REGISTERED_DEVICE = "key_external_barcode_require_device"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun loadConfig(context: Context): ExternalBarcodeConfig {
        val prefs = getPrefs(context)
        return ExternalBarcodeConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            isVerified = prefs.getBoolean(KEY_VERIFIED, false),
            prefix = ExternalBarcodePrefix.fromPrefKey(prefs.getString(KEY_PREFIX, null)),
            suffix = ExternalBarcodeSuffix.fromPrefKey(prefs.getString(KEY_SUFFIX, null)),
            registeredDeviceDescriptor = prefs.getString(KEY_DEVICE_DESCRIPTOR, null)?.takeIf { it.isNotBlank() },
            registeredDeviceName = prefs.getString(KEY_DEVICE_NAME, null)?.takeIf { it.isNotBlank() },
            registeredVendorId = prefs.getInt(KEY_DEVICE_VENDOR_ID, 0),
            registeredProductId = prefs.getInt(KEY_DEVICE_PRODUCT_ID, 0),
            requireRegisteredDevice = prefs.getBoolean(KEY_REQUIRE_REGISTERED_DEVICE, false)
        )
    }

    fun saveConfig(context: Context, config: ExternalBarcodeConfig) {
        getPrefs(context).edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putBoolean(KEY_VERIFIED, config.isVerified)
            .putString(KEY_PREFIX, config.prefix.prefKey)
            .putString(KEY_SUFFIX, config.suffix.prefKey)
            .putString(KEY_DEVICE_DESCRIPTOR, config.registeredDeviceDescriptor)
            .putString(KEY_DEVICE_NAME, config.registeredDeviceName)
            .putInt(KEY_DEVICE_VENDOR_ID, config.registeredVendorId)
            .putInt(KEY_DEVICE_PRODUCT_ID, config.registeredProductId)
            .putBoolean(KEY_REQUIRE_REGISTERED_DEVICE, config.requireRegisteredDevice)
            .apply()
    }

    fun clearAll(context: Context) {
        getPrefs(context).edit().clear().apply()
    }
}
