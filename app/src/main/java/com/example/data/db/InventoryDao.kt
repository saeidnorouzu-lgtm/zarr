package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface InventoryDao {

    @Query("SELECT * FROM inventory ORDER BY id DESC")
    fun getAllInventoryFlow(): Flow<List<GoldItemEntity>>

    @Query("SELECT * FROM inventory WHERE status = :status ORDER BY id DESC")
    fun getInventoryByStatusFlow(status: String): Flow<List<GoldItemEntity>>

    @Query("SELECT * FROM inventory WHERE barcode = :barcode COLLATE NOCASE LIMIT 1")
    suspend fun getItemByBarcode(barcode: String): GoldItemEntity?

    @Query("SELECT * FROM inventory WHERE isActive = 1 AND barcode IN (:barcode, :normalizedBarcode) ORDER BY CASE WHEN status = 'در حال فروش' THEN 0 WHEN status = 'موجود' THEN 1 ELSE 2 END, quantity DESC, id DESC LIMIT 1")
    suspend fun findAvailableItemByBarcode(barcode: String, normalizedBarcode: String): GoldItemEntity?

    @Query("SELECT * FROM inventory WHERE barcode IN (:barcodes)")
    suspend fun getItemsByBarcodes(barcodes: List<String>): List<GoldItemEntity>

    @Query("SELECT * FROM inventory WHERE id = :familyId OR parentId = :familyId")
    suspend fun getFamilyItems(familyId: Long): List<GoldItemEntity>

    @Query("SELECT COALESCE(MAX(id), 0) FROM inventory")
    suspend fun getMaxInventoryId(): Long

    @Query("SELECT * FROM inventory WHERE id IN (:ids)")
    suspend fun getItemsByIds(ids: List<Long>): List<GoldItemEntity>

    @Query("SELECT * FROM inventory WHERE soldInvoiceNumber = :invoiceNumber")
    suspend fun getItemsBySoldInvoiceNumber(invoiceNumber: String): List<GoldItemEntity>

    @Query(
        """
        SELECT * FROM inventory
        WHERE (serialBarcodes != '' OR soldSerialBarcodes != '')
          AND (serialBarcodes LIKE '%' || :escapedToken1 || '%' ESCAPE '\'
               OR soldSerialBarcodes LIKE '%' || :escapedToken1 || '%' ESCAPE '\'
               OR serialBarcodes LIKE '%' || :escapedToken2 || '%' ESCAPE '\'
               OR soldSerialBarcodes LIKE '%' || :escapedToken2 || '%' ESCAPE '\')
        """
    )
    suspend fun getItemsWithSerialToken(
        escapedToken1: String,
        escapedToken2: String
    ): List<GoldItemEntity>

    @Query(
        """
        SELECT * FROM inventory
        WHERE barcode LIKE '% %'
           OR barcode GLOB '*[^A-Za-z0-9_-]*'
           OR serialBarcodes != ''
           OR soldSerialBarcodes != ''
        """
    )
    suspend fun getItemsWithNonStandardBarcodesOrSerials(): List<GoldItemEntity>

    @Query("SELECT * FROM inventory WHERE id = :id LIMIT 1")
    suspend fun getItemById(id: Long): GoldItemEntity?

    @Query("SELECT COALESCE(SUM(quantity), 0) FROM inventory WHERE isActive = 1 AND status = 'موجود' AND quantity > 0 AND (weight > 0.001 OR netWeight > 0.001 OR LOWER(goldType) IN ('coin', 'سکه') OR (title LIKE '%سکه%' AND title NOT LIKE '%پارسیان%'))")
    fun getAvailableCountFlow(): Flow<Int>

    @Query("SELECT SUM(CASE WHEN LOWER(goldType) IN ('coin', 'سکه') OR (title LIKE '%سکه%' AND title NOT LIKE '%پارسیان%') THEN 0 WHEN netWeight > 0 THEN netWeight ELSE CASE WHEN weight - stoneWeight > 0 THEN weight - stoneWeight ELSE 0 END END) FROM inventory WHERE isActive = 1 AND status = 'موجود' AND quantity > 0 AND (weight > 0.001 OR netWeight > 0.001)")
    fun getAvailableTotalWeightFlow(): Flow<Double?>

    @Query("SELECT * FROM inventory WHERE barcode LIKE '%' || :query || '%' OR title LIKE '%' || :query || '%' ORDER BY id DESC")
    fun searchInventoryFlow(query: String): Flow<List<GoldItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: GoldItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<GoldItemEntity>)

    @Update
    suspend fun updateItem(item: GoldItemEntity)

    @Update
    suspend fun updateItemReturningCount(item: GoldItemEntity): Int

    @Delete
    suspend fun deleteItem(item: GoldItemEntity)

    @Query("DELETE FROM inventory WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT id, parentId, barcode, title, goldType, location, status, isActive, quantity, weight, stoneWeight, netWeight, carat, assayNumber FROM inventory WHERE id = :id LIMIT 1")
    suspend fun getLocationSnapshotById(id: Long): InventoryLocationSnapshot?

    @Query("SELECT id, parentId, barcode, title, goldType, location, status, isActive, quantity, weight, stoneWeight, netWeight, carat, assayNumber FROM inventory WHERE id IN (:ids)")
    suspend fun getLocationSnapshotsByIds(ids: List<Long>): List<InventoryLocationSnapshot>

    @Query(
        """
        UPDATE inventory
        SET location = :newLocation
        WHERE id = :id
          AND isActive = 1
          AND status = :availableStatus
          AND location != :newLocation
        """
    )
    suspend fun updateLocationByIdIfAvailable(
        id: Long,
        newLocation: String,
        availableStatus: String = GoldItemEntity.STATUS_AVAILABLE
    ): Int

    @Query(
        """
        UPDATE inventory
        SET location = :newLocation
        WHERE id IN (:ids)
          AND isActive = 1
          AND status = :availableStatus
          AND location != :newLocation
        """
    )
    suspend fun updateLocationByIdsIfAvailable(
        ids: List<Long>,
        newLocation: String,
        availableStatus: String = GoldItemEntity.STATUS_AVAILABLE
    ): Int

    @Query("UPDATE inventory SET status = :status WHERE id = :id")
    suspend fun updateStatusById(id: Long, status: String): Int

    @Query("UPDATE inventory SET status = 'در حال فروش' WHERE id = :id AND status = 'موجود'")
    suspend fun lockItemForSaleById(id: Long): Int

    @Query("UPDATE inventory SET status = 'موجود' WHERE id = :id AND status = 'در حال فروش'")
    suspend fun unlockItemById(id: Long): Int

    @Query("UPDATE inventory SET status = 'فروخته شده', soldTimestamp = :timestamp, soldInvoiceNumber = :invoiceNumber, remainingCostBasis = 0 WHERE id = :id")
    suspend fun markItemAsSoldById(id: Long, invoiceNumber: String, timestamp: Long): Int

    @Deprecated("Use updateStatusById(id, status) to avoid mutating colliding legacy barcodes.")
    @Query("UPDATE inventory SET status = :status WHERE barcode = :barcode COLLATE NOCASE AND (SELECT COUNT(*) FROM inventory WHERE barcode = :barcode COLLATE NOCASE) = 1")
    suspend fun updateStatusByBarcode(barcode: String, status: String)

    @Deprecated("Use lockItemForSaleById(id) to avoid mutating colliding legacy barcodes.")
    @Query("UPDATE inventory SET status = 'در حال فروش' WHERE barcode = :barcode COLLATE NOCASE AND status = 'موجود' AND (SELECT COUNT(*) FROM inventory WHERE barcode = :barcode COLLATE NOCASE) = 1")
    suspend fun lockItemForSale(barcode: String): Int

    @Deprecated("Use unlockItemById(id) to avoid mutating colliding legacy barcodes.")
    @Query("UPDATE inventory SET status = 'موجود' WHERE barcode = :barcode COLLATE NOCASE AND status = 'در حال فروش' AND (SELECT COUNT(*) FROM inventory WHERE barcode = :barcode COLLATE NOCASE) = 1")
    suspend fun unlockItem(barcode: String): Int

    @Query("UPDATE inventory SET status = 'موجود' WHERE status = 'در حال فروش'")
    suspend fun unlockAllInSaleItems(): Int

    @Query("UPDATE inventory SET quantity = 1 WHERE status IN ('موجود', 'مرجوعی', 'در دست تعمیر', 'در حال ذوب') AND quantity <= 0 AND (weight > 0.001 OR netWeight > 0.001)")
    suspend fun normalizeLegacyZeroQuantityWeightedItems(): Int

    @Query("UPDATE inventory SET location = 'گاوصندوق' WHERE location = 'مرجوعی' OR (status = 'مرجوعی' AND location = 'کوره ذوب')")
    suspend fun normalizeLegacyReturnedLocations(): Int

    @Deprecated("Use markItemAsSoldById(id, invoiceNumber, timestamp) to avoid mutating colliding legacy barcodes.")
    @Query("UPDATE inventory SET status = 'فروخته شده', soldTimestamp = :timestamp, soldInvoiceNumber = :invoiceNumber WHERE barcode = :barcode COLLATE NOCASE AND (SELECT COUNT(*) FROM inventory WHERE barcode = :barcode COLLATE NOCASE) = 1")
    suspend fun markItemAsSold(barcode: String, invoiceNumber: String, timestamp: Long): Int

    @Query("SELECT * FROM inventory")
    suspend fun getAllInventoryList(): List<GoldItemEntity>

    @Query("SELECT COUNT(*) FROM inventory")
    suspend fun getInventoryCount(): Int

    @Query("SELECT * FROM inventory WHERE id > :lastId ORDER BY id ASC LIMIT :limit")
    suspend fun getInventoryPage(lastId: Long, limit: Int): List<GoldItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItemsReturningIds(items: List<GoldItemEntity>): List<Long>

    @Query("SELECT DISTINCT imageUri FROM inventory WHERE imageUri != ''")
    suspend fun getAllNonEmptyImageUris(): List<String>

    @Query("SELECT id, barcode, serialBarcodes, soldSerialBarcodes, parentId FROM inventory")
    suspend fun getInventoryMergeRefs(): List<InventoryMergeRef>

    @Query("UPDATE inventory SET parentId = :parentId WHERE id = :id")
    suspend fun updateParentId(id: Long, parentId: Long)

    @Query("SELECT COUNT(*) FROM inventory WHERE parentId > 0 AND (parentId = id OR parentId NOT IN (SELECT id FROM inventory))")
    suspend fun countBrokenParentReferences(): Int

    @Query("SELECT id FROM inventory")
    suspend fun getAllInventoryIds(): List<Long>

    @Query(
        """
        SELECT COALESCE(SUM(
            (CASE WHEN meltingFee > 0 THEN meltingFee ELSE 0 END) +
            (CASE WHEN burnedExpense > 0 THEN burnedExpense ELSE 0 END)
        ), 0)
        FROM inventory
        WHERE createdAt >= :startOfTodayMs
          AND createdAt < :startOfTomorrowMs
          AND (meltingFee > 0 OR burnedExpense > 0)
          AND goldType != 'شمش'
          AND title NOT LIKE 'شمش%'
          AND (goldType IN ('GOLD_MELTED', 'MELTED', 'آبشده', 'طلا آبشده') OR title LIKE '%آبشده%')
          AND (CASE WHEN parentId > 0 THEN parentId ELSE id END) NOT IN (
              SELECT abshodehFamilyId FROM melt_batches WHERE abshodehFamilyId > 0
          )
        """
    )
    suspend fun getManualAbshodehExpensesForDay(
        startOfTodayMs: Long,
        startOfTomorrowMs: Long
    ): Long

    @Query(
        """
        SELECT COALESCE(SUM(
            (CASE WHEN meltingFee > 0 THEN meltingFee ELSE 0 END) +
            (CASE WHEN burnedExpense > 0 THEN burnedExpense ELSE 0 END)
        ), 0)
        FROM inventory
        WHERE createdAt >= :startOfTodayMs
          AND createdAt < :startOfTomorrowMs
          AND (meltingFee > 0 OR burnedExpense > 0)
          AND goldType != 'شمش'
          AND title NOT LIKE 'شمش%'
          AND (goldType IN ('GOLD_MELTED', 'MELTED', 'آبشده', 'طلا آبشده') OR title LIKE '%آبشده%')
          AND (CASE WHEN parentId > 0 THEN parentId ELSE id END) NOT IN (
              SELECT abshodehFamilyId FROM melt_batches WHERE abshodehFamilyId > 0
          )
        """
    )
    fun getManualAbshodehExpensesForDaySync(
        startOfTodayMs: Long,
        startOfTomorrowMs: Long
    ): Long

    @Query("DELETE FROM inventory")
    suspend fun deleteAllInventory()
}

data class InventoryMergeRef(
    val id: Long,
    val barcode: String,
    val serialBarcodes: String,
    val soldSerialBarcodes: String,
    val parentId: Long
)

data class InventoryLocationSnapshot(
    val id: Long,
    val parentId: Long = 0L,
    val barcode: String = "",
    val title: String,
    val goldType: String = "",
    val location: String,
    val status: String,
    val isActive: Boolean,
    val quantity: Int = 1,
    val weight: Double = 0.0,
    val stoneWeight: Double = 0.0,
    val netWeight: Double = 0.0,
    val carat: Int = 750,
    val assayNumber: String = ""
)
