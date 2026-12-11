package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * انتیتی پایگاه‌داده جهت ذخیره آخرین تنظیمات، مقادیر فیلدها و تب انتخاب‌شده در بخش محاسبات بانکی
 */
@Entity(tableName = "bank_calculator_settings")
data class BankCalculatorEntity(
    @PrimaryKey
    val id: Int = 1,
    val selectedTab: Int = 0,
    // تب ۱: اقساط وام
    val loanAmount: String = "100000000",
    val loanRate: String = "23",
    val loanTermMonths: String = "24",
    // تب ۲: سود سپرده ماهانه
    val depositAmount: String = "100000000",
    val depositRate: String = "22.5",
    val depositDaysInMonth: Int = 30,
    // تب ۳: کشف نرخ سود
    val rateDepositAmount: String = "100000000",
    val rateInterestReceived: String = "1875000",
    val rateDaysInMonth: Int = 30,
    val lastUpdated: Long = System.currentTimeMillis()
)
