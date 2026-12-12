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
    @Query("SELECT * FROM sales_invoices ORDER BY timestamp DESC")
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

    @Query("SELECT * FROM sales_invoices ORDER BY timestamp DESC")
    suspend fun getAllInvoicesList(): List<SalesInvoiceEntity>

    @Query("SELECT COUNT(*) FROM sales_invoices")
    suspend fun getInvoicesCount(): Int

    @Query("SELECT * FROM sales_invoices WHERE id > :lastId ORDER BY id ASC LIMIT :limit")
    suspend fun getInvoicesPage(lastId: Long, limit: Int): List<SalesInvoiceEntity>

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

    @Delete
    suspend fun deleteInvoice(invoice: SalesInvoiceEntity)
}

data class InvoiceImageJsonRow(
    val id: Long,
    val itemsJson: String,
    val returnedItemsJson: String
)

data class InvoiceMergeRef(
    val id: Long,
    val invoiceNumber: String,
    val customerId: Long
)

data class InvoiceCreditLinkRow(
    val id: Long,
    val invoiceNumber: String,
    val customerId: Long,
    val appliedCreditId: Long,
    val appliedCreditDetailsJson: String
)
