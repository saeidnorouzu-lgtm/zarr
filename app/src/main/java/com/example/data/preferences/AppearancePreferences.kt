package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences

object AppearancePreferences {
    private const val PREFS_NAME = "gold_appearance_settings_prefs"
    private const val KEY_DARK_THEME = "key_is_dark_theme"
    private const val KEY_GLASS_CARDS = "key_is_glass_cards"
    private const val KEY_WALLPAPER_PRESET = "key_wallpaper_preset"
    private const val KEY_CUSTOM_WALLPAPER_URI = "key_custom_wallpaper_uri"
    private const val KEY_SHOW_MARKET_ITEM_ILLUSTRATIONS = "key_show_market_item_illustrations"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isShowMarketItemIllustrations(context: Context): Boolean {
        // طبق درخواست کاربر، پیش‌فرض مخفی (false) باشد
        return getPrefs(context).getBoolean(KEY_SHOW_MARKET_ITEM_ILLUSTRATIONS, false)
    }

    fun setShowMarketItemIllustrations(context: Context, show: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_SHOW_MARKET_ITEM_ILLUSTRATIONS, show).apply()
    }

    fun isDarkTheme(context: Context): Boolean {
        // حالت تم پیش‌فرض روشن (Light) طبق درخواست کاربر
        return getPrefs(context).getBoolean(KEY_DARK_THEME, false)
    }

    fun setDarkTheme(context: Context, isDark: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_DARK_THEME, isDark).apply()
    }

    fun isGlassCards(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_GLASS_CARDS, false)
    }

    fun setGlassCards(context: Context, isGlass: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_GLASS_CARDS, isGlass).apply()
    }

    fun getWallpaperPreset(context: Context): String {
        return getPrefs(context).getString(KEY_WALLPAPER_PRESET, "default") ?: "default"
    }

    fun setWallpaperPreset(context: Context, presetId: String) {
        getPrefs(context).edit().putString(KEY_WALLPAPER_PRESET, presetId).apply()
    }

    fun getCustomWallpaperUri(context: Context): String? {
        return getPrefs(context).getString(KEY_CUSTOM_WALLPAPER_URI, null)
    }

    fun setCustomWallpaperUri(context: Context, uri: String?) {
        getPrefs(context).edit().putString(KEY_CUSTOM_WALLPAPER_URI, uri).apply()
    }
}
