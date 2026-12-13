package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "price_alerts",
    indices = [
        Index(value = ["isEnabled", "isTriggered"])
    ]
)
data class PriceAlertEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val symbolKey: String,
    val symbolTitle: String,
    val targetPrice: Double,
    val conditionType: String, // "ABOVE" (بیشتر یا مساوی), "BELOW" (کمتر یا مساوی), "EXACT" (رسیدن به قیمت)
    val validityDurationHours: Int = 0, // 0 = بدون انقضا / نامحدود, 24 = ۱ روز, 72 = ۳ روز, 168 = ۱ هفته, 720 = ۱ ماه
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = 0L,
    val isEnabled: Boolean = true,
    val isTriggered: Boolean = false,
    val triggeredAt: Long? = null,
    val lastTriggeredPrice: Double? = null,
    val note: String = ""
) {
    val isExpired: Boolean
        get() = expiresAt > 0L && System.currentTimeMillis() > expiresAt
}
