package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "calculation_history",
    indices = [
        Index(value = ["timestamp"])
    ]
)
data class CalculationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val goldType: String = "طلا 18 عیار",
    val goldPricePerGram: Long,
    val weight: Double,
    val carat: Int,
    val wagePercent: Double = 8.0,
    val profitPercent: Double = 7.0,
    val taxPercent: Double = 10.0,
    val finalSellPrice: Long,
    val finalBuyPrice: Long,
    val profitAmount: Long,
    val wageAmount: Long,
    val rawGoldValue: Long,
    val taxAmount: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val note: String = "",
    val wageFixed: Long = 0L,
    val goldTypeKey: String = "",
    val coinTypeKey: String = ""
)
