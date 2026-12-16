package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChequeDao {

    @Query("SELECT * FROM cheques ORDER BY dueTimestamp ASC, id DESC")
    fun getAllChequesFlow(): Flow<List<ChequeEntity>>

    @Query("SELECT * FROM cheques WHERE type = :type ORDER BY dueTimestamp ASC, id DESC")
    fun getChequesByTypeFlow(type: String): Flow<List<ChequeEntity>>

    @Query("SELECT * FROM cheques WHERE id = :id LIMIT 1")
    suspend fun getChequeById(id: Long): ChequeEntity?

    @Query("SELECT * FROM cheques WHERE hasAlarm = 1 AND status = :inProgressStatus")
    suspend fun getActiveAlarmsCheques(inProgressStatus: String = ChequeEntity.STATUS_IN_PROGRESS): List<ChequeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCheque(cheque: ChequeEntity): Long

    @Update
    suspend fun updateCheque(cheque: ChequeEntity)

    @Delete
    suspend fun deleteCheque(cheque: ChequeEntity)

    @Query("DELETE FROM cheques WHERE id = :id")
    suspend fun deleteChequeById(id: Long)

    @Query("UPDATE cheques SET status = :status WHERE id = :id")
    suspend fun updateChequeStatus(id: Long, status: String)

    @Query("UPDATE cheques SET hasAlarm = :hasAlarm WHERE id = :id")
    suspend fun updateChequeAlarm(id: Long, hasAlarm: Boolean)

    @Query("SELECT * FROM cheques ORDER BY id ASC")
    suspend fun getAllChequesList(): List<ChequeEntity>

    @Query("SELECT COUNT(*) FROM cheques")
    suspend fun getChequesCount(): Int

    @Query("SELECT * FROM cheques WHERE id > :lastId ORDER BY id ASC LIMIT :limit")
    suspend fun getChequesPage(lastId: Long, limit: Int): List<ChequeEntity>

    @Query("SELECT id FROM cheques")
    suspend fun getAllChequeIds(): List<Long>

    @Query("SELECT type, chequeNumber, dueDateShamsi, amount FROM cheques")
    suspend fun getChequeMergeRefs(): List<ChequeMergeRef>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCheques(cheques: List<ChequeEntity>): List<Long>

    @Query(
        """
        SELECT COUNT(*)
        FROM cheques
        WHERE dueTimestamp >= :startOfTodayMs
          AND dueTimestamp < :endOfNext7DaysExclusiveMs
          AND status = :inProgressStatus
        """
    )
    suspend fun countUpcomingDueCheques(
        startOfTodayMs: Long,
        endOfNext7DaysExclusiveMs: Long,
        inProgressStatus: String = ChequeEntity.STATUS_IN_PROGRESS
    ): Int

    @Query(
        """
        SELECT COUNT(*)
        FROM cheques
        WHERE dueTimestamp >= :startOfTodayMs
          AND dueTimestamp < :endOfNext7DaysExclusiveMs
          AND status = :inProgressStatus
        """
    )
    fun countUpcomingDueChequesSync(
        startOfTodayMs: Long,
        endOfNext7DaysExclusiveMs: Long,
        inProgressStatus: String = ChequeEntity.STATUS_IN_PROGRESS
    ): Int

    @Query("DELETE FROM cheques")
    suspend fun deleteAllCheques()
}

data class ChequeMergeRef(
    val type: String,
    val chequeNumber: String,
    val dueDateShamsi: String,
    val amount: Long
)
