package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SalesInvoiceDao {
    @Query("SELECT * FROM sales_invoices ORDER BY timestamp DESC, id DESC")
    fun getAllInvoices(): Flow<List<SalesInvoiceEntity>>

    @Query("SELECT * FROM sales_invoices WHERE isSettled = 0 AND isVoided = 0 ORDER BY dueTimestamp ASC, timestamp DESC")
    fun getUnsettledInvoices(): Flow<List<SalesInvoiceEntity>>

    @Query("SELECT * FROM sales_invoices WHERE isSettled = 1 ORDER BY timestamp DESC")
    fun getSettledInvoices(): Flow<List<SalesInvoiceEntity>>

    @Query("SELECT * FROM sales_invoices WHERE customerName LIKE '%' || :query || '%' OR customerPhone LIKE '%' || :query || '%' OR invoiceNumber LIKE '%' || :query || '%' ORDER BY timestamp DESC")
    fun searchInvoices(query: String): Flow<List<SalesInvoiceEntity>>

    @Query("SELECT * FROM sales_invoices WHERE customerPhone = :phone ORDER BY timestamp DESC")
    fun getInvoicesByCustomerPhone(phone: String): Flow<List<SalesInvoiceEntity>>

    @Query("SELECT * FROM sales_invoices WHERE id = :id LIMIT 1")
    suspend fun getInvoiceById(id: Long): SalesInvoiceEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM sales_invoices WHERE invoiceNumber = :invoiceNumber)")
    suspend fun existsByInvoiceNumber(invoiceNumber: String): Boolean

    @Query("SELECT * FROM sales_invoices WHERE invoiceNumber = :invoiceNumber")
    suspend fun getInvoicesByNumber(invoiceNumber: String): List<SalesInvoiceEntity>

    @Query("SELECT * FROM sales_invoices WHERE customerId = :customerId ORDER BY timestamp DESC")
    suspend fun getInvoicesByCustomerId(customerId: Long): List<SalesInvoiceEntity>

    @Query(
        """
        SELECT
            COUNT(*) AS totalCount,
            COALESCE(SUM(CASE WHEN invoiceType != 'BUY' THEN 1 ELSE 0 END), 0) AS sellCount,
            COALESCE(SUM(CASE WHEN invoiceType = 'BUY' THEN 1 ELSE 0 END), 0) AS buyCount,
            COALESCE(SUM(CASE WHEN isSettled = 0 AND isVoided = 0 THEN 1 ELSE 0 END), 0) AS unsettledCount,
            COALESCE(SUM(CASE WHEN isVoided = 1 THEN 1 ELSE 0 END), 0) AS voidedCount
        FROM sales_invoices
        """
    )
    fun observeInvoiceTabCounts(): Flow<InvoiceTabCounts>

    @Query(
        """
        SELECT
            COUNT(*) AS totalCount,
            COALESCE(SUM(CASE WHEN invoiceType != 'BUY' THEN 1 ELSE 0 END), 0) AS sellCount,
            COALESCE(SUM(CASE WHEN invoiceType = 'BUY' THEN 1 ELSE 0 END), 0) AS buyCount,
            COALESCE(SUM(CASE WHEN isSettled = 0 AND isVoided = 0 THEN 1 ELSE 0 END), 0) AS unsettledCount,
            COALESCE(SUM(CASE WHEN isVoided = 1 THEN 1 ELSE 0 END), 0) AS voidedCount
        FROM sales_invoices
        """
    )
    suspend fun getInvoiceTabCountsSync(): InvoiceTabCounts

    @Query("SELECT * FROM sales_invoices ORDER BY timestamp DESC, id DESC LIMIT :limit")
    suspend fun getAllInvoicesFirstPage(limit: Int): List<SalesInvoiceEntity>

    @Query(
        """
        SELECT * FROM sales_invoices
        WHERE timestamp < :cursorTimestamp
           OR (timestamp = :cursorTimestamp AND id < :cursorId)
        ORDER BY timestamp DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getAllInvoicesNextPage(
        cursorTimestamp: Long,
        cursorId: Long,
        limit: Int
    ): List<SalesInvoiceEntity>

    @Query(
        """
        SELECT * FROM sales_invoices
        WHERE (:tab = 0
               OR (:tab = 1 AND isSettled = 0 AND isVoided = 0)
               OR (:tab = 2 AND isSettled = 1 AND isVoided = 0)
               OR (:tab = 3 AND isVoided = 1))
          AND (:typeFilter = 'ALL'
               OR (:typeFilter = 'SELL' AND invoiceType != 'BUY')
               OR (:typeFilter = 'BUY' AND invoiceType = 'BUY'))
          AND (:escapedQuery = ''
               OR customerName LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR customerPhone LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR invoiceNumber LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR itemTitle LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR itemsJson LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR (:crossScriptFold = 1 AND (
                      REPLACE(REPLACE(REPLACE(REPLACE(customerName, char(8490), 'K'), char(383), 'S'), char(304), 'I'), char(305), 'I') LIKE '%' || :escapedQuery || '%' ESCAPE '\'
                   OR REPLACE(REPLACE(REPLACE(REPLACE(invoiceNumber, char(8490), 'K'), char(383), 'S'), char(304), 'I'), char(305), 'I') LIKE '%' || :escapedQuery || '%' ESCAPE '\'
                   OR REPLACE(REPLACE(REPLACE(REPLACE(itemTitle, char(8490), 'K'), char(383), 'S'), char(304), 'I'), char(305), 'I') LIKE '%' || :escapedQuery || '%' ESCAPE '\'
                   OR REPLACE(REPLACE(REPLACE(REPLACE(itemsJson, char(8490), 'K'), char(383), 'S'), char(304), 'I'), char(305), 'I') LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               )))
        ORDER BY timestamp DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getFilteredInvoicesFirstPage(
        tab: Int,
        typeFilter: String,
        escapedQuery: String,
        limit: Int,
        crossScriptFold: Int = 0
    ): List<SalesInvoiceEntity>

    @Query(
        """
        SELECT * FROM sales_invoices
        WHERE (:tab = 0
               OR (:tab = 1 AND isSettled = 0 AND isVoided = 0)
               OR (:tab = 2 AND isSettled = 1 AND isVoided = 0)
               OR (:tab = 3 AND isVoided = 1))
          AND (:typeFilter = 'ALL'
               OR (:typeFilter = 'SELL' AND invoiceType != 'BUY')
               OR (:typeFilter = 'BUY' AND invoiceType = 'BUY'))
          AND (:escapedQuery = ''
               OR customerName LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR customerPhone LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR invoiceNumber LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR itemTitle LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR itemsJson LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR (:crossScriptFold = 1 AND (
                      REPLACE(REPLACE(REPLACE(REPLACE(customerName, char(8490), 'K'), char(383), 'S'), char(304), 'I'), char(305), 'I') LIKE '%' || :escapedQuery || '%' ESCAPE '\'
                   OR REPLACE(REPLACE(REPLACE(REPLACE(invoiceNumber, char(8490), 'K'), char(383), 'S'), char(304), 'I'), char(305), 'I') LIKE '%' || :escapedQuery || '%' ESCAPE '\'
                   OR REPLACE(REPLACE(REPLACE(REPLACE(itemTitle, char(8490), 'K'), char(383), 'S'), char(304), 'I'), char(305), 'I') LIKE '%' || :escapedQuery || '%' ESCAPE '\'
                   OR REPLACE(REPLACE(REPLACE(REPLACE(itemsJson, char(8490), 'K'), char(383), 'S'), char(304), 'I'), char(305), 'I') LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               )))
          AND (timestamp < :cursorTimestamp
               OR (timestamp = :cursorTimestamp AND id < :cursorId))
        ORDER BY timestamp DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getFilteredInvoicesNextPage(
        tab: Int,
        typeFilter: String,
        escapedQuery: String,
        cursorTimestamp: Long,
        cursorId: Long,
        limit: Int,
        crossScriptFold: Int = 0
    ): List<SalesInvoiceEntity>

    @Query(
        """
        SELECT * FROM sales_invoices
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
    suspend fun getLegacyUnlinkedInvoicesForCustomer(
        phone1: String,
        phone2: String,
        customerName: String,
        escapedName: String,
        unicodeNameFallback: Int
    ): List<SalesInvoiceEntity>

    @Query(
        """
        SELECT * FROM sales_invoices
        WHERE isVoided = 0
          AND isSettled = 0
          AND remainingAmount > :tolerance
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
    suspend fun getUnsettledInvoicesForCustomerCandidates(
        customerId: Long,
        phone1: String,
        phone2: String,
        customerName: String,
        escapedName: String,
        unicodeNameFallback: Int,
        tolerance: Long
    ): List<SalesInvoiceEntity>

    @Query(
        """
        SELECT * FROM sales_invoices
        WHERE invoiceType != 'BUY'
          AND (isVoided = 0 OR (replacedByInvoiceNumber = '' AND returnedItemsJson != ''))
          AND (itemsJson LIKE '%' || :t1 || '%' ESCAPE '\'
               OR (:t2 != '' AND itemsJson LIKE '%' || :t2 || '%' ESCAPE '\')
               OR (:t3 != '' AND itemsJson LIKE '%' || :t3 || '%' ESCAPE '\'))
        """
    )
    suspend fun getActiveSellInvoicesMatchingTokens(
        t1: String,
        t2: String,
        t3: String
    ): List<SalesInvoiceEntity>

    @Query(
        """
        SELECT * FROM sales_invoices
        WHERE itemsJson LIKE '%' || :t1 || '%' ESCAPE '\'
           OR (:t2 != '' AND itemsJson LIKE '%' || :t2 || '%' ESCAPE '\')
           OR (:t3 != '' AND itemsJson LIKE '%' || :t3 || '%' ESCAPE '\')
        """
    )
    suspend fun getAnyInvoicesMatchingTokens(
        t1: String,
        t2: String,
        t3: String
    ): List<SalesInvoiceEntity>

    @Query("SELECT * FROM sales_invoices WHERE TRIM(invoiceNumber) = :invoiceNumber COLLATE NOCASE")
    suspend fun getInvoicesByNumberTrimmedIgnoreCase(invoiceNumber: String): List<SalesInvoiceEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM sales_invoices WHERE TRIM(invoiceNumber) = :invoiceNumber COLLATE NOCASE)")
    suspend fun existsByInvoiceNumberTrimmedIgnoreCase(invoiceNumber: String): Boolean

    @Query(
        """
        SELECT id, timestamp, invoiceNumber, invoiceType, isVoided, replacedByInvoiceNumber, itemsJson, returnedItemsJson
        FROM sales_invoices
        WHERE (:hasCursor = 0 OR timestamp < :cursorTimestamp OR (timestamp = :cursorTimestamp AND id < :cursorId))
          AND LOWER(invoiceType) != 'buy'
          AND (isVoided = 0 OR (replacedByInvoiceNumber = '' AND returnedItemsJson != ''))
        ORDER BY timestamp DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getActiveSellDeleteCheckPage(
        hasCursor: Int,
        cursorTimestamp: Long,
        cursorId: Long,
        limit: Int
    ): List<InvoiceDeleteCheckRow>

    @Query(
        """
        SELECT * FROM sales_invoices
        WHERE id > :lastId
          AND invoiceType != 'BUY'
          AND (isVoided = 0 OR (replacedByInvoiceNumber = '' AND returnedItemsJson != ''))
        ORDER BY id ASC
        LIMIT :limit
        """
    )
    suspend fun getActiveSellInvoicesPage(lastId: Long, limit: Int): List<SalesInvoiceEntity>

    @Query("SELECT * FROM sales_invoices WHERE isSettled = 0 AND isVoided = 0")
    suspend fun getAllUnsettledInvoicesSync(): List<SalesInvoiceEntity>

    @Query("UPDATE sales_invoices SET isSettled = 1, remainingAmount = 0, paidAmount = finalPrice WHERE id = :id")
    suspend fun markInvoiceAsSettled(id: Long)

    @Query("UPDATE sales_invoices SET hasDueReminder = :hasReminder WHERE id = :id")
    suspend fun updateDueReminder(id: Long, hasReminder: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvoice(invoice: SalesInvoiceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvoices(invoices: List<SalesInvoiceEntity>): List<Long>

    @Query("SELECT * FROM sales_invoices ORDER BY timestamp DESC, id DESC")
    suspend fun getAllInvoicesList(): List<SalesInvoiceEntity>

    @Query("SELECT COUNT(*) FROM sales_invoices")
    suspend fun getInvoicesCount(): Int

    @Query("SELECT * FROM sales_invoices WHERE id > :lastId ORDER BY id ASC LIMIT :limit")
    suspend fun getInvoicesPage(lastId: Long, limit: Int): List<SalesInvoiceEntity>

    @Query("SELECT id, invoiceNumber, itemTitle, itemsJson FROM sales_invoices WHERE id > :lastId ORDER BY id ASC LIMIT :limit")
    suspend fun getInvoiceHistoryCheckPage(lastId: Long, limit: Int): List<InvoiceHistoryCheckRow>

    @Query("SELECT id, itemsJson, returnedItemsJson FROM sales_invoices WHERE id > :lastId AND (itemsJson LIKE '%imageUri%' OR returnedItemsJson LIKE '%imageUri%') ORDER BY id ASC LIMIT :limit")
    suspend fun getInvoiceImageJsonPage(lastId: Long, limit: Int): List<InvoiceImageJsonRow>

    @Query("SELECT id FROM sales_invoices WHERE isSettled = 0 AND isVoided = 0")
    suspend fun getUnsettledInvoiceIds(): List<Long>

    @Query("SELECT * FROM sales_invoices WHERE isSettled = 0 AND isVoided = 0 AND hasDueReminder = 1 AND dueDateShamsi != ''")
    suspend fun getActiveDueReminderInvoicesSync(): List<SalesInvoiceEntity>

    @Query("SELECT id, invoiceNumber, customerId FROM sales_invoices")
    suspend fun getInvoiceMergeRefs(): List<InvoiceMergeRef>

    @Query("SELECT COUNT(*) FROM sales_invoices WHERE customerId > 0 AND customerId NOT IN (SELECT id FROM customers)")
    suspend fun countBrokenCustomerReferences(): Int

    @Query("SELECT COUNT(*) FROM sales_invoices WHERE appliedCreditId > 0 AND appliedCreditId NOT IN (SELECT id FROM customer_credits)")
    suspend fun countBrokenAppliedCreditReferences(): Int

    @Query("SELECT id, invoiceNumber, customerId, appliedCreditId, appliedCreditDetailsJson FROM sales_invoices WHERE appliedCreditId > 0 OR appliedCreditDetailsJson != ''")
    suspend fun getInvoicesWithAppliedCredits(): List<InvoiceCreditLinkRow>

    @Query("SELECT id FROM sales_invoices")
    suspend fun getAllInvoiceIds(): List<Long>

    @Query("DELETE FROM sales_invoices")
    suspend fun deleteAllInvoices()

    @Update
    suspend fun updateInvoice(invoice: SalesInvoiceEntity)

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN invoiceType != 'BUY' AND isVoided = 0 AND returnedItemsJson = '' THEN finalPrice ELSE 0 END), 0) AS activeSellRevenue,
            COALESCE(SUM(CASE WHEN invoiceType != 'BUY' AND isVoided = 0 AND returnedItemsJson = '' THEN netGoldWeight ELSE 0.0 END), 0.0) AS activeSellNetWeight,
            COALESCE(SUM(CASE WHEN invoiceType != 'BUY' AND isVoided = 0 AND returnedItemsJson = '' THEN profitAmount ELSE 0 END), 0) AS activeSellProfit,
            COALESCE(SUM(CASE WHEN invoiceType != 'BUY' AND isVoided = 0 AND returnedItemsJson = '' THEN wageAmount ELSE 0 END), 0) AS activeSellWage,
            COALESCE(SUM(CASE WHEN invoiceType != 'BUY' AND isVoided = 0 AND returnedItemsJson = '' THEN accessoriesPrice ELSE 0 END), 0) AS activeSellAccessories,
            COALESCE(SUM(CASE WHEN invoiceType != 'BUY' AND isVoided = 0 AND returnedItemsJson = '' THEN discountAmount ELSE 0 END), 0) AS activeSellDiscount,
            COALESCE(SUM(CASE WHEN invoiceType = 'BUY' AND isVoided = 0 THEN finalPrice ELSE 0 END), 0) AS activeBuyAmount,
            COALESCE(SUM(CASE WHEN invoiceType = 'BUY' AND isVoided = 0 THEN netGoldWeight ELSE 0.0 END), 0.0) AS activeBuyNetWeight,
            COALESCE(SUM(CASE WHEN invoiceType != 'BUY' AND replacedByInvoiceNumber = '' AND returnedItemsJson != '' THEN 1 ELSE 0 END), 0) AS legacyPartialReturnCount
        FROM sales_invoices
        WHERE timestamp >= :startOfTodayMs AND timestamp < :startOfTomorrowMs
        """
    )
    suspend fun getDailySummaryInvoiceAggregates(
        startOfTodayMs: Long,
        startOfTomorrowMs: Long
    ): DailyInvoiceSummaryAggregateRow

    @Query(
        """
        SELECT id, isVoided, finalPrice, netGoldWeight, profitAmount, wageAmount, accessoriesPrice, discountAmount, itemsJson, returnedItemsJson
        FROM sales_invoices
        WHERE timestamp >= :startOfTodayMs
          AND timestamp < :startOfTomorrowMs
          AND invoiceType != 'BUY'
          AND replacedByInvoiceNumber = ''
          AND returnedItemsJson != ''
        """
    )
    suspend fun getDailyLegacyPartialReturnRows(
        startOfTodayMs: Long,
        startOfTomorrowMs: Long
    ): List<DailyLegacyPartialReturnRow>

    @Delete
    suspend fun deleteInvoice(invoice: SalesInvoiceEntity)
}

data class DailyInvoiceSummaryAggregateRow(
    val activeSellRevenue: Long = 0L,
    val activeSellNetWeight: Double = 0.0,
    val activeSellProfit: Long = 0L,
    val activeSellWage: Long = 0L,
    val activeSellAccessories: Long = 0L,
    val activeSellDiscount: Long = 0L,
    val activeBuyAmount: Long = 0L,
    val activeBuyNetWeight: Double = 0.0,
    val legacyPartialReturnCount: Int = 0
)

data class DailyLegacyPartialReturnRow(
    val id: Long,
    val isVoided: Boolean,
    val finalPrice: Long,
    val netGoldWeight: Double,
    val profitAmount: Long,
    val wageAmount: Long,
    val accessoriesPrice: Long,
    val discountAmount: Long,
    val itemsJson: String,
    val returnedItemsJson: String
)

data class InvoiceTabCounts(
    val totalCount: Int = 0,
    val sellCount: Int = 0,
    val buyCount: Int = 0,
    val unsettledCount: Int = 0,
    val voidedCount: Int = 0
)

data class InvoiceImageJsonRow(
    val id: Long,
    val itemsJson: String,
    val returnedItemsJson: String
)

data class InvoiceHistoryCheckRow(
    val id: Long,
    val invoiceNumber: String,
    val itemTitle: String,
    val itemsJson: String
)

data class InvoiceMergeRef(
    val id: Long,
    val invoiceNumber: String,
    val customerId: Long
)

data class InvoiceDeleteCheckRow(
    val id: Long,
    val timestamp: Long,
    val invoiceNumber: String,
    val invoiceType: String,
    val isVoided: Boolean,
    val replacedByInvoiceNumber: String,
    val itemsJson: String,
    val returnedItemsJson: String
)

data class InvoiceCreditLinkRow(
    val id: Long,
    val invoiceNumber: String,
    val customerId: Long,
    val appliedCreditId: Long,
    val appliedCreditDetailsJson: String
)
