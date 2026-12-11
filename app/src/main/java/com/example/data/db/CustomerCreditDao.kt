package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerCreditDao {
    @Query("SELECT * FROM customer_credits ORDER BY createdAt DESC, id DESC")
    fun getAllCreditsFlow(): Flow<List<CustomerCreditEntity>>

    @Query("SELECT * FROM customer_credits WHERE status = 'ACTIVE' ORDER BY createdAt DESC, id DESC")
    fun getActiveCreditsFlow(): Flow<List<CustomerCreditEntity>>

    @Query("SELECT * FROM customer_credits ORDER BY id ASC")
    suspend fun getAllCreditsList(): List<CustomerCreditEntity>

    @Query("SELECT * FROM customer_credits WHERE id = :id LIMIT 1")
    suspend fun getCreditById(id: Long): CustomerCreditEntity?

    @Query("SELECT * FROM customer_credits WHERE sourceInvoiceId = :invoiceId ORDER BY id DESC")
    suspend fun getCreditsBySourceInvoiceId(invoiceId: Long): List<CustomerCreditEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCredit(credit: CustomerCreditEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCredits(credits: List<CustomerCreditEntity>): List<Long>

    @Update
    suspend fun updateCredit(credit: CustomerCreditEntity)

    @Query("DELETE FROM customer_credits")
    suspend fun deleteAllCredits()

    @Query(
        """
        UPDATE customer_credits
        SET status = 'CONSUMED',
            consumedInvoiceId = :consumedInvoiceId,
            consumedInvoiceNumber = :consumedInvoiceNumber,
            consumedTimestamp = :consumedTimestamp,
            consumedDateShamsi = :consumedDateShamsi,
            todayGoldPrice18kUsed = :todayGoldPrice18kUsed,
            revaluedCreditAmount = :revaluedCreditAmount,
            newInvoiceFinalPrice = :newInvoiceFinalPrice,
            settlementDirection = :settlementDirection,
            netDifferenceAmount = :netDifferenceAmount,
            refundToCustomerMethod = :refundToCustomerMethod,
            refundToCustomerInfo = :refundToCustomerInfo
        WHERE id = :creditId
        """
    )
    suspend fun markCreditConsumed(
        creditId: Long,
        consumedInvoiceId: Long,
        consumedInvoiceNumber: String,
        consumedTimestamp: Long,
        consumedDateShamsi: String,
        todayGoldPrice18kUsed: Long,
        revaluedCreditAmount: Long,
        newInvoiceFinalPrice: Long,
        settlementDirection: String,
        netDifferenceAmount: Long,
        refundToCustomerMethod: String,
        refundToCustomerInfo: String
    )
}
