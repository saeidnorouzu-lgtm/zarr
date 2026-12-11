package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MarketPriceDao {
    @Query("SELECT * FROM market_prices")
    fun getAllPricesFlow(): Flow<List<MarketPriceEntity>>

    @Query("SELECT * FROM market_prices")
    suspend fun getAllPrices(): List<MarketPriceEntity>

    @Query("SELECT * FROM market_prices WHERE symbolKey = :symbolKey LIMIT 1")
    suspend fun getPriceBySymbol(symbolKey: String): MarketPriceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdatePrices(prices: List<MarketPriceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdatePrice(price: MarketPriceEntity)
}
