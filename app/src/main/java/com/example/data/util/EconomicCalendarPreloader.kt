package com.example.data.util

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * کنترلر مرکزی همگام‌سازی تقویم اقتصادی به صورت کاملاً نیتیو (Pure Native Engine)
 * بدون بارگذاری وب‌ویو یا ایجاد پروسس‌های رندرر کرومیوم
 */
object EconomicCalendarPreloader {

    private const val TAG = "CalendarPreloader"
    const val CALENDAR_GET_URL = "https://ntrading.ir/gold/ap/calender/calender_get.php"

    // تریگر برای بارگذاری مجدد تقویم اقتصادی
    private val _reloadTrigger = MutableStateFlow<Long>(0L)
    val reloadTrigger = _reloadTrigger.asStateFlow()

    private var lastLoadTimestamp = 0L
    private const val MIN_RELOAD_INTERVAL_MS = 30_000L

    /**
     * درخواست بارگذاری یا به‌روزرسانی تقویم اقتصادی
     */
    fun preloadWithWebView(context: Context? = null, force: Boolean = false, onComplete: (() -> Unit)? = null) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastLoadTimestamp < MIN_RELOAD_INTERVAL_MS)) {
            Log.d(TAG, "Preload triggered recently, skipping duplicate call.")
            return
        }

        lastLoadTimestamp = now
        Log.d(TAG, "Triggering native economic calendar sync...")
        _reloadTrigger.value = now
        onComplete?.invoke()
    }

    /**
     * اجرای فوری مجدد
     */
    fun forceReload() {
        _reloadTrigger.value = System.currentTimeMillis()
    }
}
