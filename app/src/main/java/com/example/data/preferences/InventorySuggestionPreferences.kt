package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences

/**
 * مدل داده‌ای پیشنهادات آخرین مقادیر ثبت‌شده برای هر دسته‌بندی طلا (حداکثر ۲ پیشنهاد برتر)
 */
data class InventoryCategorySuggestions(
    val titleList: List<String> = emptyList(),
    val purchasePriceList: List<String> = emptyList(),
    val purchaseWageList: List<String> = emptyList(),
    val saleWageList: List<String> = emptyList(),
    val profitList: List<String> = emptyList(),
    val stoneWeightList: List<String> = emptyList()
) {
    val title: String get() = titleList.firstOrNull() ?: ""
    val purchasePrice: String get() = purchasePriceList.firstOrNull() ?: ""
    val purchaseWage: String get() = purchaseWageList.firstOrNull() ?: ""
    val saleWage: String get() = saleWageList.firstOrNull() ?: ""
    val profit: String get() = profitList.firstOrNull() ?: ""
    val stoneWeight: String get() = stoneWeightList.firstOrNull() ?: ""
}

/**
 * مدیریت ذخیره پایدار آخرین مقادیر ورودی در انبار به تفکیک دسته‌بندی
 * مقادیر با بستن و باز شدن مجدد برنامه حفظ می‌شوند (حداکثر ۲ پیشنهاد برتر).
 */
object InventorySuggestionPreferences {
    private const val PREFS_NAME = "inventory_category_suggestions_prefs"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun sanitizeCategoryKey(category: String): String {
        return category.trim().replace(" ", "_")
    }

    private fun parseList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val delimiter = if (raw.contains("|||")) "|||" else if (raw.contains("|")) "|" else ","
        return raw.split(delimiter)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(2)
    }

    fun getSuggestionsForCategory(context: Context, category: String): InventoryCategorySuggestions {
        val prefs = getPrefs(context)
        val key = sanitizeCategoryKey(category)
        return InventoryCategorySuggestions(
            titleList = parseList(prefs.getString("${key}_title", "")),
            purchasePriceList = parseList(prefs.getString("${key}_purchase_price", "")),
            purchaseWageList = parseList(prefs.getString("${key}_purchase_wage", "")),
            saleWageList = parseList(prefs.getString("${key}_sale_wage", "")),
            profitList = parseList(prefs.getString("${key}_profit", "")),
            stoneWeightList = parseList(prefs.getString("${key}_stone_weight", ""))
        )
    }

    private fun updateKeyList(editor: SharedPreferences.Editor, prefsKey: String, currentRaw: String?, newValue: String?) {
        if (newValue.isNullOrBlank()) return
        val cleanVal = newValue.trim()
        val existing = parseList(currentRaw)
        val updated = (listOf(cleanVal) + existing)
            .distinct()
            .take(2)
        editor.putString(prefsKey, updated.joinToString("|||"))
    }

    fun saveSuggestions(
        context: Context,
        category: String,
        title: String? = null,
        purchasePrice: String? = null,
        purchaseWage: String? = null,
        saleWage: String? = null,
        profit: String? = null,
        stoneWeight: String? = null
    ) {
        val prefs = getPrefs(context)
        val key = sanitizeCategoryKey(category)
        val editor = prefs.edit()

        if (!title.isNullOrBlank()) {
            updateKeyList(editor, "${key}_title", prefs.getString("${key}_title", ""), title)
        }
        if (!purchasePrice.isNullOrBlank()) {
            updateKeyList(editor, "${key}_purchase_price", prefs.getString("${key}_purchase_price", ""), purchasePrice)
        }
        if (!purchaseWage.isNullOrBlank()) {
            updateKeyList(editor, "${key}_purchase_wage", prefs.getString("${key}_purchase_wage", ""), purchaseWage)
        }
        if (!saleWage.isNullOrBlank()) {
            updateKeyList(editor, "${key}_sale_wage", prefs.getString("${key}_sale_wage", ""), saleWage)
        }
        if (!profit.isNullOrBlank()) {
            updateKeyList(editor, "${key}_profit", prefs.getString("${key}_profit", ""), profit)
        }
        if (!stoneWeight.isNullOrBlank()) {
            updateKeyList(editor, "${key}_stone_weight", prefs.getString("${key}_stone_weight", ""), stoneWeight)
        }

        editor.apply()
    }
}
