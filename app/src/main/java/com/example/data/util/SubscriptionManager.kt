package com.example.data.util

import androidx.annotation.VisibleForTesting

/**
 * مدیریت وضعیت اشتراک سالانه بخش‌های «صدور فاکتور» و «فاکتورها».
 *
 * طبق درخواست:
 * درست یک سال پس از ۱۲ اکتبر ۲۰۲۶ (۲۱ مهر ۱۴۰۵)، یعنی پس از ۱۲ اکتبر ۲۰۲۷ (۲۱ مهر ۱۴۰۶)،
 * دکمه‌های صدور فاکتور و فاکتورها غیرفعال (disable) می‌شوند و امکان باز کردن آن‌ها
 * وجود نخواهد داشت و پیام هشدار تمدید اشتراک به کاربر نمایش داده می‌شود.
 */
object SubscriptionManager {

    /**
     * تاریخ فعال‌سازی اشتراک: ۱۲ اکتبر ۲۰۲۶ (۲۱ مهر ۱۴۰۵) ساعت ۱۴:۴۹:۴۲
     * تاریخ انقضای اشتراک: ۱۲ اکتبر ۲۰۲۷ ساعت ۲۳:۵۹:۵۹ به وقت UTC (دقیقاً ۱ سال بعد)
     * معادل تایم‌استمپ میلی‌ثانیه‌ای: 1823385599000L
     */
    const val EXPIRATION_TIMESTAMP_MS: Long = 1823385599000L

    const val EXPIRED_MESSAGE: String = "لطفا برای تمدید سالانه اشتراک اقدام نمایید"

    @VisibleForTesting
    internal var currentTimeProvider: () -> Long = { System.currentTimeMillis() }

    /**
     * بررسی انقضای اشتراک یک‌ساله.
     * اگر زمان فعلی سیستم از تاریخ انقضا فراتر رفته باشد، true برمی‌گرداند.
     */
    fun isSubscriptionExpired(currentTimeMs: Long = currentTimeProvider()): Boolean {
        return currentTimeMs > EXPIRATION_TIMESTAMP_MS
    }
}
