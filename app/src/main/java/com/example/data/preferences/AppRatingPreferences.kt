package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.example.data.util.StoreDetectionManager

object AppRatingPreferences {
    private const val PREFS_NAME = "gold_rating_prefs"
    private const val KEY_FIRST_LAUNCH_TIME = "key_first_launch_time"
    private const val KEY_LAUNCH_COUNT = "key_launch_count"
    private const val KEY_RATING_PROMPT_ALREADY_SHOWN = "key_rating_prompt_already_shown"
    private const val KEY_USER_RATED = "key_user_rated"

    // 2 days in milliseconds
    private const val DAYS_THRESHOLD_MS = 2 * 24 * 60 * 60 * 1000L
    private const val LAUNCHES_THRESHOLD = 3

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun checkShouldShowRatingPrompt(context: Context): Boolean {
        // فقط در صورت دانلود و نصب از بازار یا مایکت نمایش داده شود
        if (!StoreDetectionManager.isInstalledFromBazaarOrMyket(context)) {
            return false
        }

        val prefs = getPrefs(context)
        if (prefs.getBoolean(KEY_RATING_PROMPT_ALREADY_SHOWN, false) || prefs.getBoolean(KEY_USER_RATED, false)) {
            return false
        }

        val now = System.currentTimeMillis()
        var firstLaunch = prefs.getLong(KEY_FIRST_LAUNCH_TIME, 0L)
        if (firstLaunch == 0L) {
            firstLaunch = now
            prefs.edit().putLong(KEY_FIRST_LAUNCH_TIME, firstLaunch).apply()
        }

        val launches = prefs.getInt(KEY_LAUNCH_COUNT, 0) + 1
        prefs.edit().putInt(KEY_LAUNCH_COUNT, launches).apply()

        val timeDiff = now - firstLaunch
        return timeDiff >= DAYS_THRESHOLD_MS && launches >= LAUNCHES_THRESHOLD
    }

    fun markRatingPromptShown(context: Context) {
        getPrefs(context).edit().putBoolean(KEY_RATING_PROMPT_ALREADY_SHOWN, true).apply()
    }

    fun markUserRated(context: Context) {
        getPrefs(context).edit()
            .putBoolean(KEY_USER_RATED, true)
            .putBoolean(KEY_RATING_PROMPT_ALREADY_SHOWN, true)
            .apply()
    }
}
