package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * انتیتی پایگاه‌داده جهت ذخیره و بازیابی آخرین انتخاب‌ها و مقادیر ورودی در بخش مشخصات و قیمت طلا
 */
@Entity(tableName = "gold_specs_settings")
data class GoldSpecsEntity(
    @PrimaryKey
    val id: Int = 1,
    val goldType: String = "GOLD_18K",
    val selectedCoinType: String = "EMAMI",
    val goldPriceInput: String = "23100000",
    val weightInput: String = "13",
    val carat: Int = 750,
    val caratInput: String = "750",
    val wagePercentInput: String = "8",
    val profitPercentInput: String = "7",
    val taxPercentInput: String = "0",
    val wageFixedInput: String = "0",
    val lastUpdated: Long = System.currentTimeMillis()
)
