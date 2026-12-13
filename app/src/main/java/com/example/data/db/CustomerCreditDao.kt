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

    @Query("SELECT COUNT(*) FROM customer_credits")
    suspend fun getCreditsCount(): Int

    @Query("SELECT * FROM customer_credits WHERE id > :lastId ORDER BY id ASC LIMIT :limit")
    suspend fun getCreditsPage(lastId: Long, limit: Int): List<CustomerCreditEntity>

    @Query("SELECT id, returnedItemsJson FROM customer_credits WHERE id > :lastId AND returnedItemsJson LIKE '%imageUri%' ORDER BY id ASC LIMIT :limit")
    suspend fun getCreditImageJsonPage(lastId: Long, limit: Int): List<CreditImageJsonRow>

    @Query("SELECT id, sourceInvoiceNumber, customerPhone, originType, createdAt, originalAmount FROM customer_credits")
    suspend fun getCreditMergeRefs(): List<CreditMergeRef>

    @Query("SELECT COUNT(*) FROM customer_credits WHERE customerId > 0 AND customerId NOT IN (SELECT id FROM customers)")
    suspend fun countBrokenCustomerReferences(): Int

    @Query("SELECT COUNT(*) FROM customer_credits WHERE sourceInvoiceId > 0 AND sourceInvoiceId NOT IN (SELECT id FROM sales_invoices)")
    suspend fun countBrokenSourceInvoiceReferences(): Int

    @Query("SELECT COUNT(*) FROM customer_credits WHERE consumedInvoiceId > 0 AND consumedInvoiceId NOT IN (SELECT id FROM sales_invoices)")
    suspend fun countBrokenConsumedInvoiceReferences(): Int

    @Query("SELECT id, customerId FROM customer_credits")
    suspend fun getAllCreditOwners(): List<CreditOwnerRow>

    @Query("SELECT * FROM customer_credits WHERE id = :id LIMIT 1")
    suspend fun getCreditById(id: Long): CustomerCreditEntity?

    @Query("SELECT * FROM customer_credits WHERE sourceInvoiceId = :invoiceId ORDER BY id DESC")
    suspend fun getCreditsBySourceInvoiceId(invoiceId: Long): List<CustomerCreditEntity>

    @Query(
        """
        SELECT * FROM customer_credits
        WHERE (:invoiceId > 0 AND (sourceInvoiceId = :invoiceId OR consumedInvoiceId = :invoiceId))
           OR (:invoiceNumber != '' AND (TRIM(sourceInvoiceNumber) = :invoiceNumber COLLATE NOCASE
                                         OR TRIM(consumedInvoiceNumber) = :invoiceNumber COLLATE NOCASE))
        """
    )
    suspend fun getCreditsLinkedToInvoice(
        invoiceId: Long,
        invoiceNumber: String
    ): List<CustomerCreditEntity>

    @Query(
        """
        SELECT * FROM customer_credits
        WHERE customerId = 0
          AND (
              (:phone1 != '' AND customerPhone IN (:phone1, :phone2))
              OR customerPhone GLOB '*[^0-9]*'
              OR ((:phone1 = '' OR customerPhone = '') AND :customerName != '' AND (
                  TRIM(customerName) = :customerName COLLATE NOCASE
                  OR customerName LIKE '%' || :escapedName || '%' ESCAPE '\'
                  OR :unicodeNameFallback = 1
              ))
          )
        """
    )
    suspend fun getLegacyUnlinkedCreditsForCustomer(
        phone1: String,
        phone2: String,
        customerName: String,
        escapedName: String,
        unicodeNameFallback: Int
    ): List<CustomerCreditEntity>

    @Query(
        """
        SELECT * FROM customer_credits
        WHERE status = 'ACTIVE'
          AND (customerId = :customerId
               OR (customerId = 0
                   AND (
                       (:phone1 != '' AND customerPhone IN (:phone1, :phone2))
                       OR customerPhone GLOB '*[^0-9]*'
                       OR ((:phone1 = '' OR customerPhone = '') AND :customerName != '' AND (
                           TRIM(customerName) = :customerName COLLATE NOCASE
                           OR customerName LIKE '%' || :escapedName || '%' ESCAPE '\'
                           OR :unicodeNameFallback = 1
                       ))
                   )))
        """
    )
    suspend fun getActiveCreditsForCustomerCandidates(
        customerId: Long,
        phone1: String,
        phone2: String,
        customerName: String,
        escapedName: String,
        unicodeNameFallback: Int
    ): List<CustomerCreditEntity>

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

data class CreditImageJsonRow(
    val id: Long,
    val returnedItemsJson: String
)

data class CreditMergeRef(
    val id: Long,
    val sourceInvoiceNumber: String,
    val customerPhone: String,
    val originType: String,
    val createdAt: Long,
    val originalAmount: Long
)

data class CreditOwnerRow(
    val id: Long,
    val customerId: Long
)
