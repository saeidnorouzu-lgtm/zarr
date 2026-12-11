package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface YieldCalculatorDao {
    @Query("SELECT * FROM yield_calculator_settings WHERE id = 1 LIMIT 1")
    fun getSettingsFlow(): Flow<YieldCalculatorEntity?>

    @Query("SELECT * FROM yield_calculator_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettings(): YieldCalculatorEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSettings(entity: YieldCalculatorEntity)
}
