package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "market_prices")
data class MarketPriceEntity(
    @PrimaryKey
    val symbolKey: String,
    val title: String,
    val price: Double,
    val priceFormatted: String,
    val changePercent: Double,
    val sparklinePoints: String, // Comma-separated floats e.g. "19.5,19.62,19.7"
    val currency: String,
    val lastUpdatedTimestamp: Long = 0L,
    val sourceTimestamp: Long = 0L,
    val fetchTimestamp: Long = 0L
)
