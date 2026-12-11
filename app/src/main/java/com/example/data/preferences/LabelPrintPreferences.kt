package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences

enum class LabelType(val id: String, val title: String, val description: String) {
    BUTTERFLY(
        id = "butterfly",
        title = "پروانه‌ای افقی (عکس ۳)",
        description = "دو بال چپ و راست با باریکه اتصال وسط (دم‌موشی سنتی)"
    ),
    GLASS_TAIL(
        id = "glass_tail",
        title = "دم‌شیشه‌ای عمودی (عکس ۱)",
        description = "نوار باریک ۱۱ میلیمتری با دم شفاف ۳۵mm و خط تا"
    ),
    DUAL_RECT(
        id = "dual_rect",
        title = "دوقلو مستطیلی (عکس ۲)",
        description = "دو لت ۱۵×۴۵ میلیمتری مجزا (مشخصات و بارکد)"
    );

    companion object {
        fun fromId(id: String): LabelType {
            return entries.firstOrNull { it.id == id } ?: BUTTERFLY
        }
    }
}

enum class LabelVerticalAlignment(val id: String, val title: String) {
    TOP("top", "بالا (Top)"),
    CENTER("center", "وسط (Center)"),
    BOTTOM("bottom", "پایین (Bottom)");

    companion object {
        fun fromId(id: String): LabelVerticalAlignment {
            return entries.firstOrNull { it.id == id } ?: CENTER
        }
    }
}

data class LabelPrintConfig(
    val labelType: LabelType = LabelType.BUTTERFLY,
    val defaultCopies: Int = 1,
    val defaultRotation: Float = 0f,
    val showStoreName: Boolean = true,
    val customStoreName: String = "",
    val showWage: Boolean = true,
    val showBrandWatermark: Boolean = true,
    val verticalAlignment: LabelVerticalAlignment = LabelVerticalAlignment.CENTER,
    val verticalOffsetMm: Float = 0f, // جابجایی عمودی از -5.0 تا +5.0 میلیمتر
    val showOuterBorders: Boolean = true, // حذف یا نمایش کادر دور لیبل
    val horizontalOffsetMm: Float = 0f, // کالیبراسیون آفست افقی (از کنار) از -10.0 تا +10.0 میلیمتر
    val butterflyMiddleGapMm: Int = 35 // فاصله قابل تنظیم بین دو باکس پروانه‌ای (میلیمتر)
)

object LabelPrintPreferences {
    private const val PREFS_NAME = "gold_label_print_prefs"
    private const val KEY_LABEL_TYPE = "label_type"
    private const val KEY_COPIES = "default_copies"
    private const val KEY_ROTATION = "default_rotation"
    private const val KEY_SHOW_STORE_NAME = "show_store_name"
    private const val KEY_CUSTOM_STORE_NAME = "custom_store_name"
    private const val KEY_SHOW_WAGE = "show_wage"
    private const val KEY_SHOW_BRAND = "show_brand_watermark"
    private const val KEY_VERTICAL_ALIGNMENT = "vertical_alignment"
    private const val KEY_VERTICAL_OFFSET = "vertical_offset_mm"
    private const val KEY_SHOW_OUTER_BORDERS = "show_outer_borders"
    private const val KEY_HORIZONTAL_OFFSET = "horizontal_offset_mm"
    private const val KEY_BUTTERFLY_MIDDLE_GAP = "butterfly_middle_gap_mm"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getConfig(context: Context): LabelPrintConfig {
        val prefs = getPrefs(context)
        val typeId = prefs.getString(KEY_LABEL_TYPE, LabelType.BUTTERFLY.id) ?: LabelType.BUTTERFLY.id
        val alignmentId = prefs.getString(KEY_VERTICAL_ALIGNMENT, LabelVerticalAlignment.CENTER.id) ?: LabelVerticalAlignment.CENTER.id
        return LabelPrintConfig(
            labelType = LabelType.fromId(typeId),
            defaultCopies = prefs.getInt(KEY_COPIES, 1).coerceIn(1, 99),
            defaultRotation = prefs.getFloat(KEY_ROTATION, 0f),
            showStoreName = prefs.getBoolean(KEY_SHOW_STORE_NAME, true),
            customStoreName = prefs.getString(KEY_CUSTOM_STORE_NAME, "") ?: "",
            showWage = prefs.getBoolean(KEY_SHOW_WAGE, true),
            showBrandWatermark = prefs.getBoolean(KEY_SHOW_BRAND, true),
            verticalAlignment = LabelVerticalAlignment.fromId(alignmentId),
            verticalOffsetMm = prefs.getFloat(KEY_VERTICAL_OFFSET, 0f).coerceIn(-5f, 5f),
            showOuterBorders = prefs.getBoolean(KEY_SHOW_OUTER_BORDERS, true),
            horizontalOffsetMm = prefs.getFloat(KEY_HORIZONTAL_OFFSET, 0f).coerceIn(-10f, 10f),
            butterflyMiddleGapMm = prefs.getInt(KEY_BUTTERFLY_MIDDLE_GAP, 35).coerceIn(10, 65)
        )
    }

    fun saveConfig(context: Context, config: LabelPrintConfig) {
        getPrefs(context).edit()
            .putString(KEY_LABEL_TYPE, config.labelType.id)
            .putInt(KEY_COPIES, config.defaultCopies.coerceIn(1, 99))
            .putFloat(KEY_ROTATION, config.defaultRotation)
            .putBoolean(KEY_SHOW_STORE_NAME, config.showStoreName)
            .putString(KEY_CUSTOM_STORE_NAME, config.customStoreName.trim())
            .putBoolean(KEY_SHOW_WAGE, config.showWage)
            .putBoolean(KEY_SHOW_BRAND, config.showBrandWatermark)
            .putString(KEY_VERTICAL_ALIGNMENT, config.verticalAlignment.id)
            .putFloat(KEY_VERTICAL_OFFSET, config.verticalOffsetMm.coerceIn(-5f, 5f))
            .putBoolean(KEY_SHOW_OUTER_BORDERS, config.showOuterBorders)
            .putFloat(KEY_HORIZONTAL_OFFSET, config.horizontalOffsetMm.coerceIn(-10f, 10f))
            .putInt(KEY_BUTTERFLY_MIDDLE_GAP, config.butterflyMiddleGapMm.coerceIn(10, 65))
            .apply()
    }
}
