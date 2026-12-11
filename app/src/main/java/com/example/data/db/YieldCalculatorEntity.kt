package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * انتیتی پایگاه‌داده جهت ذخیره آخرین تنظیمات، نماد و تاریخ خرید انتخاب‌شده در بخش محاسبه بازدهی
 */
@Entity(tableName = "yield_calculator_settings")
data class YieldCalculatorEntity(
    @PrimaryKey
    val id: Int = 1,
    val selectedSymbolKey: String = "gold18",
    val purchaseYear: String = "1403",
    val purchaseMonth: String = "01",
    val purchaseDay: String = "01",
    val selectedPreset: String? = "ONE_YEAR",
    val quantity: String = "10",
    val lastUpdated: Long = System.currentTimeMillis()
)
