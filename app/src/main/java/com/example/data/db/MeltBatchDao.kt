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

    @Query("SELECT COUNT(*) FROM melt_batches")
    suspend fun getMeltBatchesCount(): Int

    @Query("SELECT * FROM melt_batches WHERE id > :lastId ORDER BY id ASC LIMIT :limit")
    suspend fun getMeltBatchesPage(lastId: Long, limit: Int): List<MeltBatchEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeltBatchesReturningIds(batches: List<MeltBatchEntity>): List<Long>

    @Query("SELECT abshodehBarcode, abshodehFamilyId, sentAt FROM melt_batches")
    suspend fun getMeltMergeRefs(): List<MeltMergeRef>

    @Query("SELECT COUNT(*) FROM melt_batches WHERE abshodehFamilyId > 0 AND abshodehFamilyId NOT IN (SELECT id FROM inventory)")
    suspend fun countBrokenFamilyReferences(): Int

    @Query("SELECT id, title, sourceItemIdsCsv FROM melt_batches WHERE sourceItemIdsCsv != ''")
    suspend fun getMeltBatchesWithSources(): List<MeltSourceRow>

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

data class MeltMergeRef(
    val abshodehBarcode: String,
    val abshodehFamilyId: Long,
    val sentAt: Long
)

data class MeltSourceRow(
    val id: Long,
    val title: String,
    val sourceItemIdsCsv: String
)
