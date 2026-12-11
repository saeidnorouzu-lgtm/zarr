package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PriceAlertDao {

    @Query("SELECT * FROM price_alerts ORDER BY createdAt DESC")
    fun getAllAlerts(): Flow<List<PriceAlertEntity>>

    @Query("SELECT * FROM price_alerts WHERE isEnabled = 1 AND isTriggered = 0")
    suspend fun getActiveAlerts(): List<PriceAlertEntity>

    @Query("SELECT * FROM price_alerts WHERE id = :id")
    suspend fun getAlertById(id: Long): PriceAlertEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(alert: PriceAlertEntity): Long

    @Update
    suspend fun updateAlert(alert: PriceAlertEntity)

    @Delete
    suspend fun deleteAlert(alert: PriceAlertEntity)

    @Query("DELETE FROM price_alerts WHERE id = :id")
    suspend fun deleteAlertById(id: Long)

    @Query("UPDATE price_alerts SET isEnabled = :enabled, isTriggered = CASE WHEN :enabled = 1 THEN 0 ELSE isTriggered END WHERE id = :id")
    suspend fun setAlertEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE price_alerts SET isTriggered = 1, triggeredAt = :triggeredAt, lastTriggeredPrice = :price, isEnabled = 0 WHERE id = :id")
    suspend fun markAlertTriggered(id: Long, triggeredAt: Long, price: Double)

    @Query("SELECT * FROM price_alerts ORDER BY id ASC")
    suspend fun getAllAlertsList(): List<PriceAlertEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlerts(alerts: List<PriceAlertEntity>): List<Long>

    @Query("DELETE FROM price_alerts")
    suspend fun deleteAllAlerts()
}
