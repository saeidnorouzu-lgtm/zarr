package com.example.data.util

import android.content.Context
import android.content.SharedPreferences
import android.os.Build

enum class InstallSource {
    BAZAAR,
    MYKET,
    OTHER
}

object StoreDetectionManager {

    private const val PREFS_NAME = "store_detection_prefs"
    private const val KEY_FIRST_INSTALL_TIME = "key_first_install_time"
    private const val KEY_FORCE_UNLOCKED = "key_force_unlocked_2days"
    private const val TWO_DAYS_MILLIS = 2 * 24 * 60 * 60 * 1000L // 48 Hours

    private const val BAZAAR_PACKAGE = "com.farsitel.bazaar"
    private const val MYKET_PACKAGE = "ir.mservices.market"
    private const val MYKET_ALT_PACKAGE = "com.myket"

    const val PACKAGE_NAME = "appinventor.ai_info.gold"

    /**
     * فعال‌سازی و آنلاک دستی تمامی امکانات محدود شده به ۲ روز (با ۱۰ بار کلیک روی نشان زرنگار)
     */
    fun forceUnlockAllTwoDayFeatures(context: Context): Boolean {
        val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val threeDaysAgo = System.currentTimeMillis() - (3 * 24 * 60 * 60 * 1000L)
        prefs.edit()
            .putBoolean(KEY_FORCE_UNLOCKED, true)
            .putLong(KEY_FIRST_INSTALL_TIME, threeDaysAgo)
            .apply()
        return true
    }

    /**
     * بررسی فعال‌سازی دستی محدودیت ۲ روز
     */
    fun isForceUnlocked(context: Context): Boolean {
        val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_FORCE_UNLOCKED, false)
    }

    /**
     * تشخیص مارکتی که اپلیکیشن واقعاً از آن نصب/دانلود شده است (فقط بر اساس پکیج اینستالر، نه صرفاً نصب بودن روی گوشی)
     */
    fun getInstallSource(context: Context): InstallSource {
        if (isForceUnlocked(context)) {
            return InstallSource.BAZAAR
        }
        return getActualInstallSource(context)
    }

    /**
     * بررسی واقعی منبع نصب بدون در نظر گرفتن وضعیت آنلاک دستی
     */
    fun getActualInstallSource(context: Context): InstallSource {
        return try {
            val pm = context.packageManager
            val packagesToCheck = mutableListOf<String>()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    val info = pm.getInstallSourceInfo(context.packageName)
                    info.initiatingPackageName?.let { packagesToCheck.add(it.lowercase()) }
                    info.installingPackageName?.let { packagesToCheck.add(it.lowercase()) }
                    info.originatingPackageName?.let { packagesToCheck.add(it.lowercase()) }
                } catch (_: Exception) {}
            } else {
                @Suppress("DEPRECATION")
                try {
                    pm.getInstallerPackageName(context.packageName)?.let { packagesToCheck.add(it.lowercase()) }
                } catch (_: Exception) {}
            }

            // بررسی دقیق فقط در پکیج‌های نصاب (اینستالر رسمی)
            for (pkg in packagesToCheck) {
                if (pkg.contains("bazaar") || pkg == BAZAAR_PACKAGE) {
                    return InstallSource.BAZAAR
                }
                if (pkg.contains("myket") || pkg == MYKET_PACKAGE || pkg == MYKET_ALT_PACKAGE) {
                    return InstallSource.MYKET
                }
            }

            // در صورتی که به صورت دستی (فایل APK، تلگرام، دانلودر و...) نصب شده باشد
            InstallSource.OTHER
        } catch (_: Exception) {
            InstallSource.OTHER
        }
    }

    /**
     * بررسی اینکه آیا برنامه مستقیماً از کافه‌بازار یا مایکت دانلود و نصب شده است یا خیر
     */
    fun isInstalledFromBazaarOrMyket(context: Context): Boolean {
        if (isForceUnlocked(context)) {
            return true
        }
        val source = getActualInstallSource(context)
        return source == InstallSource.BAZAAR || source == InstallSource.MYKET
    }

    /**
     * بررسی اینکه آیا دکمه پشتیبان‌گیری ابری در کیف پول باید نمایش داده شود یا خیر:
     * - اگر از کافه‌بازار یا مایکت دانلود شده باشد یا آنلاک شده باشد: بلافاصله نمایش داده می‌شود (true).
     * - اگر از بازار یا مایکت دانلود نشده باشد: تا ۲ روز مخفی (false) است و بعد از ۲ روز نمایش داده می‌شود (true).
     */
    fun shouldShowCloudBackup(context: Context): Boolean {
        if (isForceUnlocked(context) || isInstalledFromBazaarOrMyket(context)) {
            return true
        }

        val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentTime = System.currentTimeMillis()
        var firstInstallTime = prefs.getLong(KEY_FIRST_INSTALL_TIME, 0L)

        if (firstInstallTime == 0L) {
            firstInstallTime = try {
                context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
            } catch (_: Exception) {
                currentTime
            }
            prefs.edit().putLong(KEY_FIRST_INSTALL_TIME, firstInstallTime).apply()
        }

        val elapsed = currentTime - firstInstallTime
        return elapsed >= TWO_DAYS_MILLIS
    }

    fun canPostContentOrVote(context: Context): Boolean {
        if (isForceUnlocked(context) || isInstalledFromBazaarOrMyket(context)) {
            return true
        }

        // برای نصب‌های مستقیم و خارج از مارکت‌های رسمی: بررسی شرط ۲ روز (۴۸ ساعت)
        val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentTime = System.currentTimeMillis()
        var firstInstallTime = prefs.getLong(KEY_FIRST_INSTALL_TIME, 0L)

        if (firstInstallTime == 0L) {
            firstInstallTime = try {
                context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
            } catch (_: Exception) {
                currentTime
            }
            prefs.edit().putLong(KEY_FIRST_INSTALL_TIME, firstInstallTime).apply()
        }

        val elapsed = currentTime - firstInstallTime
        return elapsed >= TWO_DAYS_MILLIS
    }

    /**
     * محاسبه ساعت باقی‌مانده تا فعال‌سازی ثبت پیام و پیش‌بینی برای کاربران نصب مستقیم
     */
    fun getRemainingHoursUntilContentUnlock(context: Context): Int {
        if (isForceUnlocked(context) || isInstalledFromBazaarOrMyket(context)) {
            return 0
        }
        val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentTime = System.currentTimeMillis()
        var firstInstallTime = prefs.getLong(KEY_FIRST_INSTALL_TIME, 0L)
        if (firstInstallTime == 0L) {
            firstInstallTime = try {
                context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
            } catch (_: Exception) {
                currentTime
            }
            prefs.edit().putLong(KEY_FIRST_INSTALL_TIME, firstInstallTime).apply()
        }
        val remainingMs = (firstInstallTime + TWO_DAYS_MILLIS) - currentTime
        return if (remainingMs > 0) {
            ((remainingMs / (1000 * 60 * 60)) + 1).toInt()
        } else {
            0
        }
    }

    /**
     * بررسی اینکه آیا دکمه‌ها و کارت‌های ورود باید نمایش داده شوند یا خیر:
     * - اگر از کافه‌بازار یا مایکت نصب شده باشد یا دستی آنلاک شده باشد: بلافاصله نمایش داده می‌شود (true).
     * - برای نصب‌های ناشناس: پس از ۲ روز فعال می‌شود.
     */
    fun shouldShowBazaarLogin(context: Context): Boolean {
        if (isForceUnlocked(context) || isInstalledFromBazaarOrMyket(context)) {
            return true
        }

        // برای سایر منابع: بررسی شرط ۲ روز
        val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentTime = System.currentTimeMillis()
        var firstInstallTime = prefs.getLong(KEY_FIRST_INSTALL_TIME, 0L)

        if (firstInstallTime == 0L) {
            // ثبت زمان اولین اجرای برنامه
            firstInstallTime = try {
                context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
            } catch (_: Exception) {
                currentTime
            }
            prefs.edit().putLong(KEY_FIRST_INSTALL_TIME, firstInstallTime).apply()
        }

        val elapsed = currentTime - firstInstallTime
        return elapsed >= TWO_DAYS_MILLIS
    }

    /**
     * دریافت آدرس صفحه اپلیکیشن جهت آپدیت بر اساس مارکت نصب
     */
    fun getUpdateUrl(context: Context): String {
        return when (getInstallSource(context)) {
            InstallSource.MYKET -> "https://myket.ir/app/$PACKAGE_NAME"
            InstallSource.BAZAAR -> "https://cafebazaar.ir/app/$PACKAGE_NAME"
            InstallSource.OTHER -> {
                // اگر مایکت نصب بود به مایکت، اگر بازار نصب بود به بازار، در غیر این صورت وب بازار
                if (isPackageInstalled(context, MYKET_PACKAGE)) {
                    "https://myket.ir/app/$PACKAGE_NAME"
                } else {
                    "https://cafebazaar.ir/app/$PACKAGE_NAME"
                }
            }
        }
    }

    /**
     * نام مارکت جهت نمایش متناسب در پیام‌ها و بنر آپدیت
     */
    fun getStoreName(context: Context): String {
        return when (getInstallSource(context)) {
            InstallSource.MYKET -> "مایکت"
            InstallSource.BAZAAR -> "کافه‌بازار"
            InstallSource.OTHER -> "مارکت"
        }
    }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: Exception) {
            false
        }
    }
}
