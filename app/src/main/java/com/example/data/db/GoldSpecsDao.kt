package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GoldSpecsDao {
    @Query("SELECT * FROM gold_specs_settings WHERE id = 1 LIMIT 1")
    fun getSettingsFlow(): Flow<GoldSpecsEntity?>

    @Query("SELECT * FROM gold_specs_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettings(): GoldSpecsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSettings(entity: GoldSpecsEntity)
}
