package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * مرجع فشرده فروشنده/کاربر ثبت‌شده در تاریخچه جهت فیلتر عملکرد فروشندگان در آینده.
 */
data class InventoryEventActorRef(
    val actorId: String,
    val actorName: String
)

/**
 * کلید فشرده برای جلوگیری از ثبت تکراری رویدادها در بازیابی حالت ادغام (Merge Restore).
 */
data class InventoryEventMergeRef(
    val itemId: Long,
    val barcode: String,
    val eventType: String,
    val timestamp: Long,
    val invoiceNumber: String,
    val fromLocation: String,
    val toLocation: String,
    val affectedSerials: String,
    val changeSummary: String
)

/**
 * خروجی فشرده تجمیع‌شده آخرین رویدادهای مؤثر بر رکود هر پارت (بدون کوئری N+1).
 */
data class ItemDormancyEventAgg(
    val itemId: Long,
    val eventType: String,
    val lastTimestamp: Long
)

@Dao
interface InventoryPartEventDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: InventoryPartEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<InventoryPartEventEntity>): List<Long>

    /**
     * همگام‌سازی familyId رویدادهای تاریخی هنگامی که پارت سرگروه (parentId == 0) حذف شده و
     * یکی از پارت‌های زیرمجموعه به عنوان سرگروه جدید ارتقا می‌یابد.
     */
    @Query("UPDATE inventory_part_events SET familyId = :newFamilyId WHERE familyId = :oldFamilyId")
    suspend fun remapFamilyId(oldFamilyId: Long, newFamilyId: Long): Int

    /**
     * جریان واکنش‌گرا برای تاریخچه اختصاصی یک پارت مشخص با فیلتر اختیاری بازه زمانی و دسته رویداد.
     */
    @Query(
        """
        SELECT * FROM inventory_part_events
        WHERE itemId = :itemId
          AND (:fromTs <= 0 OR timestamp >= :fromTs)
          AND (:toTs <= 0 OR timestamp <= :toTs)
          AND (:filterByTypes = 0 OR eventType IN (:eventTypes))
        ORDER BY timestamp DESC, id DESC
        """
    )
    fun observeEventsForItem(
        itemId: Long,
        fromTs: Long = 0L,
        toTs: Long = 0L,
        filterByTypes: Boolean = false,
        eventTypes: List<String> = listOf("")
    ): Flow<List<InventoryPartEventEntity>>

    @Query(
        """
        SELECT * FROM inventory_part_events
        WHERE itemId = :itemId
          AND (:fromTs <= 0 OR timestamp >= :fromTs)
          AND (:toTs <= 0 OR timestamp <= :toTs)
          AND (:filterByTypes = 0 OR eventType IN (:eventTypes))
        ORDER BY timestamp DESC, id DESC
        """
    )
    suspend fun getEventsForItemSync(
        itemId: Long,
        fromTs: Long = 0L,
        toTs: Long = 0L,
        filterByTypes: Boolean = false,
        eventTypes: List<String> = listOf("")
    ): List<InventoryPartEventEntity>

    @Query("SELECT COUNT(*) FROM inventory_part_events WHERE itemId = :itemId")
    suspend fun countEventsForItem(itemId: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM inventory_part_events
        WHERE itemId = :itemId
          AND eventType IN ('CREATED', 'RETURNED', 'MELT_COMPLETED', 'MELT_SENT')
        """
    )
    suspend fun countCreationEventsForItem(itemId: Long): Int

    @Query("SELECT MIN(itemId) FROM inventory_part_events")
    suspend fun getMinItemId(): Long?

    @Query("SELECT * FROM inventory_part_events WHERE familyId = :familyId ORDER BY timestamp DESC, id DESC")
    suspend fun getEventsForFamilySync(familyId: Long): List<InventoryPartEventEntity>

    @Query(
        """
        SELECT * FROM inventory_part_events
        WHERE itemId = :itemId
          AND invoiceNumber = :invoiceNumber
          AND eventType IN ('SOLD', 'PARTIAL_SOLD')
        ORDER BY timestamp DESC, id DESC
        LIMIT 1
        """
    )
    suspend fun getLatestSaleEventForItemAndInvoice(
        itemId: Long,
        invoiceNumber: String
    ): InventoryPartEventEntity?

    @Query(
        """
        SELECT * FROM inventory_part_events
        WHERE relatedBatchId = :sourceItemId
          AND eventType = 'RETURNED'
          AND invoiceNumber IN (:invoiceNumbers)
        """
    )
    suspend fun getReturnedEventsForSourceItemAndInvoices(
        sourceItemId: Long,
        invoiceNumbers: List<String>
    ): List<InventoryPartEventEntity>

    /**
     * کوئری صفحه‌بندی‌شده برای بخش «تاریخچه کل تغییرات انبار» (پوشش همه پارت‌ها، همه خانواده‌ها و پارت‌های حذف‌شده).
     * پشتیبانی از صفحه‌بندی کلیدی (Keyset Cursor) جهت جلوگیری از تکرار ردیف هنگام درج هم‌زمان + جستجوی دوزبانه ارقام فارسی/انگلیسی.
     */
    @Query(
        """
        SELECT * FROM inventory_part_events
        WHERE (:fromTs <= 0 OR timestamp >= :fromTs)
          AND (:toTs <= 0 OR timestamp <= :toTs)
          AND (:filterByTypes = 0 OR eventType IN (:eventTypes))
          AND (:actorId = '' OR actorId = :actorId)
          AND (
              :useCursor = 0
              OR timestamp < :cursorTs
              OR (timestamp = :cursorTs AND id < :cursorId)
          )
          AND (
              :searchQuery = ''
              OR barcode LIKE '%' || :searchQuery || '%' ESCAPE '\'
              OR affectedSerials LIKE '%' || :searchQuery || '%' ESCAPE '\'
              OR itemTitle LIKE '%' || :searchQuery || '%' ESCAPE '\'
              OR invoiceNumber LIKE '%' || :searchQuery || '%' ESCAPE '\'
              OR assayNumber LIKE '%' || :searchQuery || '%' ESCAPE '\'
              OR changeSummary LIKE '%' || :searchQuery || '%' ESCAPE '\'
              OR actorName LIKE '%' || :searchQuery || '%' ESCAPE '\'
              OR (
                  :searchQueryAlt != '' AND (
                      barcode LIKE '%' || :searchQueryAlt || '%' ESCAPE '\'
                      OR affectedSerials LIKE '%' || :searchQueryAlt || '%' ESCAPE '\'
                      OR itemTitle LIKE '%' || :searchQueryAlt || '%' ESCAPE '\'
                      OR invoiceNumber LIKE '%' || :searchQueryAlt || '%' ESCAPE '\'
                      OR assayNumber LIKE '%' || :searchQueryAlt || '%' ESCAPE '\'
                      OR changeSummary LIKE '%' || :searchQueryAlt || '%' ESCAPE '\'
                      OR actorName LIKE '%' || :searchQueryAlt || '%' ESCAPE '\'
                  )
              )
          )
        ORDER BY timestamp DESC, id DESC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getGlobalEventsPaged(
        fromTs: Long = 0L,
        toTs: Long = 0L,
        filterByTypes: Boolean = false,
        eventTypes: List<String> = listOf(""),
        searchQuery: String = "",
        searchQueryAlt: String = "",
        actorId: String = "",
        useCursor: Boolean = false,
        cursorTs: Long = 0L,
        cursorId: Long = 0L,
        limit: Int = 50,
        offset: Int = 0
    ): List<InventoryPartEventEntity>

    @Query(
        """
        SELECT COUNT(*) FROM inventory_part_events
        WHERE (:fromTs <= 0 OR timestamp >= :fromTs)
          AND (:toTs <= 0 OR timestamp <= :toTs)
          AND (:filterByTypes = 0 OR eventType IN (:eventTypes))
          AND (:actorId = '' OR actorId = :actorId)
          AND (
              :searchQuery = ''
              OR barcode LIKE '%' || :searchQuery || '%' ESCAPE '\'
              OR affectedSerials LIKE '%' || :searchQuery || '%' ESCAPE '\'
              OR itemTitle LIKE '%' || :searchQuery || '%' ESCAPE '\'
              OR invoiceNumber LIKE '%' || :searchQuery || '%' ESCAPE '\'
              OR assayNumber LIKE '%' || :searchQuery || '%' ESCAPE '\'
              OR changeSummary LIKE '%' || :searchQuery || '%' ESCAPE '\'
              OR actorName LIKE '%' || :searchQuery || '%' ESCAPE '\'
              OR (
                  :searchQueryAlt != '' AND (
                      barcode LIKE '%' || :searchQueryAlt || '%' ESCAPE '\'
                      OR affectedSerials LIKE '%' || :searchQueryAlt || '%' ESCAPE '\'
                      OR itemTitle LIKE '%' || :searchQueryAlt || '%' ESCAPE '\'
                      OR invoiceNumber LIKE '%' || :searchQueryAlt || '%' ESCAPE '\'
                      OR assayNumber LIKE '%' || :searchQueryAlt || '%' ESCAPE '\'
                      OR changeSummary LIKE '%' || :searchQueryAlt || '%' ESCAPE '\'
                      OR actorName LIKE '%' || :searchQueryAlt || '%' ESCAPE '\'
                  )
              )
          )
        """
    )
    suspend fun countGlobalEvents(
        fromTs: Long = 0L,
        toTs: Long = 0L,
        filterByTypes: Boolean = false,
        eventTypes: List<String> = listOf(""),
        searchQuery: String = "",
        searchQueryAlt: String = "",
        actorId: String = ""
    ): Int

    @Query(
        """
        SELECT DISTINCT actorId, actorName FROM inventory_part_events
        WHERE actorId != '' OR actorName != ''
        ORDER BY actorName ASC, actorId ASC
        """
    )
    suspend fun getDistinctActors(): List<InventoryEventActorRef>

    // --- متدهای پشتیبان‌گیری و بازیابی جریانی (Streaming Backup & Restore) ---

    @Query("SELECT COUNT(*) FROM inventory_part_events")
    suspend fun getEventsCount(): Int

    @Query("SELECT * FROM inventory_part_events ORDER BY id ASC")
    suspend fun getAllEventsList(): List<InventoryPartEventEntity>

    @Query("SELECT * FROM inventory_part_events WHERE id > :lastId ORDER BY id ASC LIMIT :limit")
    suspend fun getEventsPage(lastId: Long, limit: Int): List<InventoryPartEventEntity>

    @Query(
        """
        SELECT itemId, barcode, eventType, timestamp, invoiceNumber, fromLocation, toLocation, affectedSerials, changeSummary
        FROM inventory_part_events
        """
    )
    suspend fun getEventMergeRefs(): List<InventoryEventMergeRef>

    @Query(
        """
        SELECT itemId, eventType, MAX(timestamp) AS lastTimestamp
        FROM inventory_part_events
        WHERE eventType IN ('SOLD', 'PARTIAL_SOLD', 'RETURNED')
        GROUP BY itemId, eventType
        """
    )
    suspend fun getLatestDormancyEventsByItem(): List<ItemDormancyEventAgg>

    @Query("DELETE FROM inventory_part_events")
    suspend fun deleteAllEvents()
}
