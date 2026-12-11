package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MeltBatchDao {

    @Query("SELECT * FROM melt_batches ORDER BY id DESC")
    fun getAllMeltBatchesFlow(): Flow<List<MeltBatchEntity>>

    @Query("SELECT * FROM melt_batches ORDER BY id DESC")
    suspend fun getAllMeltBatchesList(): List<MeltBatchEntity>

    @Query("SELECT * FROM melt_batches WHERE abshodehFamilyId = :familyId LIMIT 1")
    suspend fun getByFamilyId(familyId: Long): MeltBatchEntity?

    @Query("SELECT * FROM melt_batches WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): MeltBatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeltBatch(batch: MeltBatchEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeltBatches(batches: List<MeltBatchEntity>)

    @Update
    suspend fun updateMeltBatch(batch: MeltBatchEntity)

    @Query("DELETE FROM melt_batches WHERE abshodehFamilyId = :familyId")
    suspend fun deleteByFamilyId(familyId: Long)

    @Query("DELETE FROM melt_batches")
    suspend fun deleteAll()
}
