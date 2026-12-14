package com.example.data.util

import com.example.data.db.GoldItemEntity
import com.example.data.db.SalesInvoiceDao
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceGoldItem
import com.example.ui.screens.MasterInventoryGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * خروجی فیلتر نمای فعال انبار (PERF-10):
 * در هر لحظه صرفاً نمای فعال (تفکیک پارت‌ها یا تجمیعی Master List) محاسبه می‌شود، نه هر دو.
 */
data class InventoryActiveViewSnapshot(
    val isDetailedPartView: Boolean = false,
    val filteredItems: List<GoldItemEntity> = emptyList(),
    val filteredMasterGroups: List<MasterInventoryGroup> = emptyList()
)

/**
 * خروجی آمارهای هدر و شمارنده چیپ‌های انبار که در یک گذر روی Dispatchers.Default محاسبه می‌شود (PERF-10).
 */
data class InventoryStatsSnapshot(
    val physicallyPresentItems: List<GoldItemEntity> = emptyList(),
    val availableCount: Int = 0,
    val availableWeight: Double = 0.0,
    val inactiveCount: Int = 0,
    val inactiveUnitCount: Int = 0,
    val returnedCount: Int = 0,
    val returnedUnitCount: Int = 0,
    val inMeltingCount: Int = 0,
    val inMeltingUnitCount: Int = 0,
    val inRepairCount: Int = 0,
    val soldCount: Int = 0,
    val allStatusUnitCount: Int = 0,
    val categoryAllCount: Int = 0,
    val categoryCounts: Map<String, Int> = emptyMap()
)

/**
 * خروجی وضعیت مسدودیت حذف و اقلام داخل سبد فروش (PERF-10) در پیچیدگی O(N + M) روی Dispatchers.Default.
 */
data class InventoryProtectionSnapshot(
    val inCartItemIds: Set<Long> = emptySet(),
    val blockedDeleteItemIds: Set<Long> = emptySet()
)

/**
 * کلید ورودی‌های مؤثر در محاسبه وضعیت محافظت حذف/سبد انبار جهت تشخیص آنی کهنه‌شدن نتیجه (Fail-Safe).
 */
data class InventoryProtectionKey(
    val allInventory: List<GoldItemEntity>,
    val activeInvoiceCartItems: List<InvoiceGoldItem>,
    val allSalesInvoices: List<SalesInvoiceEntity>
)

data class InventoryTargetedProtectionKey(
    val allInventory: List<GoldItemEntity>,
    val activeInvoiceCartItems: List<InvoiceGoldItem>,
    val invoiceDbInvalidationTick: Long
)

/**
 * کلید ورودی‌های مؤثر در بررسی سابقه فاکتور مدل برای EditGoldItemDialog جهت ریست آنی Fail-Safe با هر تغییر کلید.
 */
data class InventoryEditHistoryKey(
    val targetModel: GoldItemEntity,
    val allInventory: List<GoldItemEntity>,
    val allSalesInvoices: List<SalesInvoiceEntity>
)

object InventoryListProcessor {

    /**
     * ارزیابی Fail-Safe مسدودیت حذف:
     * در بارگذاری اولیه یا هنگام هرگونه تغییر ورودی تا پیش از پایان محاسبه جدید (validatedKey != currentKey)،
     * وضعیت «مسدود/محافظت‌شده» (true) برگردانده می‌شود و نتیجه قبلی معتبر تلقی نمی‌شود.
     */
    fun resolveFailSafeDeleteBlocked(
        itemId: Long,
        currentKey: InventoryProtectionKey,
        validatedKey: InventoryProtectionKey?,
        snapshot: InventoryProtectionSnapshot
    ): Boolean {
        if (validatedKey == null || validatedKey != currentKey) return true
        return itemId in snapshot.blockedDeleteItemIds
    }

    fun resolveFailSafeDeleteBlocked(
        itemId: Long,
        currentKey: InventoryTargetedProtectionKey,
        validatedKey: InventoryTargetedProtectionKey?,
        snapshot: InventoryProtectionSnapshot
    ): Boolean {
        if (validatedKey == null || validatedKey != currentKey) return true
        return itemId in snapshot.blockedDeleteItemIds
    }

    /**
     * ارزیابی Fail-Safe سابقه فاکتور مدل:
     * در بارگذاری اولیه و در هر تغییر کلید (targetModel / allInventory / allSalesInvoices)،
     * تا پیش از تکمیل بررسی جدید (validatedKey != currentKey یا resolvedValue == null)،
     * مقدار امن true (قفل فیلدهای حساس) برقرار می‌ماند.
     */
    fun resolveFailSafeHasInvoiceHistory(
        currentKey: InventoryEditHistoryKey,
        validatedKey: InventoryEditHistoryKey?,
        resolvedValue: Boolean?
    ): Boolean {
        if (validatedKey == null || validatedKey != currentKey || resolvedValue == null) return true
        return resolvedValue
    }

    fun matchesInventoryStatusFilter(item: GoldItemEntity, filter: String): Boolean {
        return when (filter) {
            "موجود" -> InventoryStockChecker.isPhysicallyPresent(item)
            "غیرفعال" -> !item.isActive &&
                item.status != GoldItemEntity.STATUS_SOLD &&
                item.status != GoldItemEntity.STATUS_MELTED &&
                item.status != "مسترد به سازنده"
            "در حال فروش" -> item.status == GoldItemEntity.STATUS_IN_SALE
            "مرجوعی" -> item.status == GoldItemEntity.STATUS_RETURNED
            "در دست تعمیر" -> item.status == GoldItemEntity.STATUS_IN_REPAIR
            "در حال ذوب" -> item.status == GoldItemEntity.STATUS_IN_MELTING
            "فروخته شده" -> item.status == GoldItemEntity.STATUS_SOLD
            else -> item.status != GoldItemEntity.STATUS_MELTED &&
                item.status != "مسترد به سازنده"
        }
    }

    fun itemMatchesCategory(item: GoldItemEntity, category: String): Boolean {
        if (category == "همه" || category.isBlank()) return true
        val cleanCat = category.trim()
        if (item.goldType.equals(cleanCat, ignoreCase = true)) return true
        if (item.title.contains(cleanCat, ignoreCase = true)) return true
        if (item.notes.contains(cleanCat, ignoreCase = true)) return true
        if (item.accessories.contains(cleanCat, ignoreCase = true)) return true

        val cleanBarcode = item.barcode.trim().uppercase()
        if (cleanCat.contains("سکه")) {
            if (cleanBarcode.startsWith("CM") || cleanBarcode.startsWith("CP") || cleanBarcode.startsWith("CB") ||
                cleanBarcode.startsWith("CH") || cleanBarcode.startsWith("CQ") || cleanBarcode.startsWith("CG") ||
                cleanBarcode.startsWith("CK")
            ) {
                return true
            }
        }
        val prefix2 = GoldBarcodeUtil.getCategoryPrefix2(cleanCat)
        if (prefix2 != "GL" && cleanBarcode.startsWith(prefix2)) {
            return true
        }

        val catAbbr = GoldBarcodeUtil.getCategoryAbbreviation(cleanCat)
        if (catAbbr != "G" && (cleanBarcode.startsWith("GLD-$catAbbr") ||
                (cleanBarcode.startsWith(catAbbr) && cleanBarcode.getOrNull(1)?.isLetter() != true))
        ) {
            return true
        }
        return false
    }

    /**
     * محاسبه منحصراً نمای فعال انبار (PERF-10):
     * - اگر isDetailedPartView == true -> فقط filteredItems (نمای تفکیک پارت‌ها)
     * - اگر isDetailedPartView == false -> فقط filteredMasterGroups (لیست اصلی تجمیعی Master List)
     */
    fun computeActiveView(
        allInventory: List<GoldItemEntity>,
        searchQuery: String,
        statusFilter: String,
        locationFilter: String,
        categoryFilter: String,
        isDetailedPartView: Boolean
    ): InventoryActiveViewSnapshot {
        val q = searchQuery.trim()
        val hasQuery = q.isNotBlank()
        val normQ = if (hasQuery) GoldBarcodeUtil.normalizeBarcodeToken(q) else ""
        val filterLocation = locationFilter != "همه"

        if (isDetailedPartView) {
            val filtered = ArrayList<GoldItemEntity>()
            for (item in allInventory) {
                if (!matchesInventoryStatusFilter(item, statusFilter)) continue
                if (filterLocation && item.location != locationFilter) continue
                if (!itemMatchesCategory(item, categoryFilter)) continue
                if (hasQuery) {
                    val matchesQuery = item.title.contains(q, ignoreCase = true) ||
                        item.barcode.contains(q, ignoreCase = true) ||
                        (normQ.isNotBlank() && GoldBarcodeUtil.resolveAllBatchBarcodes(item).any { it.contains(normQ, ignoreCase = true) }) ||
                        item.notes.contains(q, ignoreCase = true) ||
                        item.accessories.contains(q, ignoreCase = true)
                    if (!matchesQuery) continue
                }
                filtered.add(item)
            }
            return InventoryActiveViewSnapshot(
                isDetailedPartView = true,
                filteredItems = filtered,
                filteredMasterGroups = emptyList()
            )
        } else {
            val grouped = LinkedHashMap<Long, MutableList<GoldItemEntity>>()
            for (item in allInventory) {
                val famId = if (item.parentId > 0L) item.parentId else item.id
                grouped.getOrPut(famId) { ArrayList(2) }.add(item)
            }

            val masterGroups = ArrayList<MasterInventoryGroup>(grouped.size)
            for ((famId, allFamilyBatches) in grouped) {
                val rootItem = allFamilyBatches.firstOrNull { it.id == famId }
                    ?: allFamilyBatches.minByOrNull { it.id }
                    ?: allFamilyBatches.first()
                val rootTitleMatches = hasQuery && rootItem.title.contains(q, ignoreCase = true)

                val matchingBatches = ArrayList<GoldItemEntity>(allFamilyBatches.size)
                for (item in allFamilyBatches) {
                    if (!matchesInventoryStatusFilter(item, statusFilter)) continue
                    if (filterLocation && item.location != locationFilter) continue
                    if (!itemMatchesCategory(item, categoryFilter)) continue
                    if (hasQuery) {
                        val matchesQuery = rootTitleMatches ||
                            item.title.contains(q, ignoreCase = true) ||
                            item.barcode.contains(q, ignoreCase = true) ||
                            (normQ.isNotBlank() && GoldBarcodeUtil.resolveAllBatchBarcodes(item).any { it.contains(normQ, ignoreCase = true) }) ||
                            item.notes.contains(q, ignoreCase = true) ||
                            item.accessories.contains(q, ignoreCase = true)
                        if (!matchesQuery) continue
                    }
                    matchingBatches.add(item)
                }

                if (matchingBatches.isEmpty()) continue

                val activeBatches = ArrayList<GoldItemEntity>(matchingBatches.size)
                var isAllSold = true
                var hasReturned = false
                var hasInSale = false
                var hasInRepair = false
                var hasInMelting = false
                var isModelActive = false

                for (batch in matchingBatches) {
                    if (InventoryStockChecker.isPhysicallyPresent(batch)) {
                        activeBatches.add(batch)
                    }
                    if (batch.status != GoldItemEntity.STATUS_SOLD) isAllSold = false
                    when (batch.status) {
                        GoldItemEntity.STATUS_RETURNED -> hasReturned = true
                        GoldItemEntity.STATUS_IN_SALE -> hasInSale = true
                        GoldItemEntity.STATUS_IN_REPAIR -> hasInRepair = true
                        GoldItemEntity.STATUS_IN_MELTING -> hasInMelting = true
                    }
                    if (batch.isActive) isModelActive = true
                }

                val metricBatches = when (statusFilter) {
                    "همه" -> if (activeBatches.isNotEmpty()) activeBatches else matchingBatches.filter {
                        it.status != GoldItemEntity.STATUS_SOLD &&
                            it.status != GoldItemEntity.STATUS_MELTED &&
                            it.status != "مسترد به سازنده"
                    }
                    "موجود" -> activeBatches
                    else -> matchingBatches
                }

                var totalAvailQty = 0
                var totalAvailGross = 0.0
                var totalAvailNet = 0.0
                var totalAvailStone = 0.0
                for (b in metricBatches) {
                    totalAvailQty += InventoryStockChecker.resolveInventoryUnitCount(b)
                    val isBankCoin = InventoryStockChecker.isStandardBankCoin(b)
                    if (!isBankCoin) {
                        totalAvailGross += b.weight
                        totalAvailStone += b.stoneWeight
                    }
                    totalAvailNet += InventoryStockChecker.resolveEffectiveNetWeight(b)
                }

                val masterStatus = when {
                    hasReturned -> GoldItemEntity.STATUS_RETURNED
                    hasInSale -> GoldItemEntity.STATUS_IN_SALE
                    activeBatches.isNotEmpty() -> GoldItemEntity.STATUS_AVAILABLE
                    hasInMelting -> GoldItemEntity.STATUS_IN_MELTING
                    hasInRepair -> GoldItemEntity.STATUS_IN_REPAIR
                    isAllSold -> GoldItemEntity.STATUS_SOLD
                    else -> matchingBatches.firstOrNull()?.status ?: GoldItemEntity.STATUS_AVAILABLE
                }

                val resolvedPrimaryBarcode = if (matchingBatches.size == 1) {
                    matchingBatches.first().barcode.ifBlank { rootItem.barcode }
                } else {
                    rootItem.barcode.ifBlank { matchingBatches.firstOrNull { it.barcode.isNotBlank() }?.barcode ?: "" }
                }

                masterGroups.add(
                    MasterInventoryGroup(
                        familyId = famId,
                        rootItem = rootItem,
                        batches = matchingBatches,
                        activeBatches = activeBatches,
                        totalAvailableQuantity = totalAvailQty,
                        totalAvailableGrossWeight = totalAvailGross,
                        totalAvailableNetWeight = totalAvailNet,
                        totalAvailableStoneWeight = totalAvailStone,
                        hasReturnedItem = hasReturned,
                        hasInSaleItem = hasInSale,
                        hasInRepairItem = hasInRepair,
                        hasInMeltingItem = hasInMelting,
                        isAllSold = isAllSold,
                        masterStatus = masterStatus,
                        primaryBarcode = resolvedPrimaryBarcode,
                        isModelActive = isModelActive,
                        totalFamilyBatchCount = allFamilyBatches.size
                    )
                )
            }

            return InventoryActiveViewSnapshot(
                isDetailedPartView = false,
                filteredItems = emptyList(),
                filteredMasterGroups = masterGroups
            )
        }
    }

    suspend fun computeActiveViewAsync(
        allInventory: List<GoldItemEntity>,
        searchQuery: String,
        statusFilter: String,
        locationFilter: String,
        categoryFilter: String,
        isDetailedPartView: Boolean
    ): InventoryActiveViewSnapshot = withContext(Dispatchers.Default) {
        computeActiveView(
            allInventory = allInventory,
            searchQuery = searchQuery,
            statusFilter = statusFilter,
            locationFilter = locationFilter,
            categoryFilter = categoryFilter,
            isDetailedPartView = isDetailedPartView
        )
    }

    /**
     * محاسبه تک‌گذری آمارهای انبار و شمارنده‌های دسته‌بندی روی Dispatchers.Default.
     */
    fun computeStats(
        allInventory: List<GoldItemEntity>,
        statusFilter: String,
        locationFilter: String,
        categories: List<String>
    ): InventoryStatsSnapshot {
        val physicallyPresent = ArrayList<GoldItemEntity>()
        var availableCount = 0
        var availableWeight = 0.0
        var inactiveCount = 0
        var inactiveUnitCount = 0
        var returnedCount = 0
        var returnedUnitCount = 0
        var inMeltingCount = 0
        var inMeltingUnitCount = 0
        var inRepairCount = 0
        var soldCount = 0
        var allStatusUnitCount = 0

        var categoryAllCount = 0
        val categoryCountsMutable = LinkedHashMap<String, Int>(categories.size)
        for (cat in categories) {
            categoryCountsMutable[cat] = 0
        }
        val filterLocation = locationFilter != "همه"

        for (item in allInventory) {
            val unitCount = InventoryStockChecker.resolveInventoryUnitCount(item)

            if (InventoryStockChecker.isPhysicallyPresent(item)) {
                physicallyPresent.add(item)
                availableCount += unitCount
                availableWeight += InventoryStockChecker.resolveEffectiveNetWeight(item)
            }
            if (!item.isActive &&
                item.status != GoldItemEntity.STATUS_SOLD &&
                item.status != GoldItemEntity.STATUS_MELTED &&
                item.status != "مسترد به سازنده"
            ) {
                inactiveCount++
                inactiveUnitCount += unitCount
            }
            when (item.status) {
                GoldItemEntity.STATUS_RETURNED -> {
                    returnedCount++
                    returnedUnitCount += unitCount
                }
                GoldItemEntity.STATUS_IN_MELTING -> {
                    inMeltingCount++
                    inMeltingUnitCount += unitCount
                }
                GoldItemEntity.STATUS_IN_REPAIR -> {
                    inRepairCount += unitCount
                }
                GoldItemEntity.STATUS_SOLD -> {
                    soldCount += unitCount
                }
            }
            if (matchesInventoryStatusFilter(item, "همه")) {
                allStatusUnitCount += unitCount
            }

            if (matchesInventoryStatusFilter(item, statusFilter) && (!filterLocation || item.location == locationFilter)) {
                categoryAllCount += unitCount
                for (cat in categories) {
                    if (itemMatchesCategory(item, cat)) {
                        categoryCountsMutable[cat] = (categoryCountsMutable[cat] ?: 0) + unitCount
                    }
                }
            }
        }

        return InventoryStatsSnapshot(
            physicallyPresentItems = physicallyPresent,
            availableCount = availableCount,
            availableWeight = availableWeight,
            inactiveCount = inactiveCount,
            inactiveUnitCount = inactiveUnitCount,
            returnedCount = returnedCount,
            returnedUnitCount = returnedUnitCount,
            inMeltingCount = inMeltingCount,
            inMeltingUnitCount = inMeltingUnitCount,
            inRepairCount = inRepairCount,
            soldCount = soldCount,
            allStatusUnitCount = allStatusUnitCount,
            categoryAllCount = categoryAllCount,
            categoryCounts = categoryCountsMutable
        )
    }

    suspend fun computeStatsAsync(
        allInventory: List<GoldItemEntity>,
        statusFilter: String,
        locationFilter: String,
        categories: List<String>
    ): InventoryStatsSnapshot = withContext(Dispatchers.Default) {
        computeStats(
            allInventory = allInventory,
            statusFilter = statusFilter,
            locationFilter = locationFilter,
            categories = categories
        )
    }

    /**
     * محاسبه O(N + M) اقلام داخل سبد فروش (inCartItemIds) و اقلام دارای مسدودیت حذف (blockedDeleteItemIds)
     * با هم‌ارزی کامل ۱۰۰٪ نسبت به InventoryStockChecker.checkDeletePermission.
     */
    fun computeProtectionSets(
        allInventory: List<GoldItemEntity>,
        activeInvoiceCartItems: List<InvoiceGoldItem>,
        allSalesInvoices: List<SalesInvoiceEntity>
    ): InventoryProtectionSnapshot {
        if (allInventory.isEmpty()) return InventoryProtectionSnapshot()

        val cartTokens = HashSet<String>()
        for (cartItem in activeInvoiceCartItems) {
            for (serial in cartItem.resolvedSerialList()) {
                val n = GoldBarcodeUtil.normalizeBarcodeToken(serial)
                if (n.isNotBlank()) cartTokens.add(n)
            }
            val idPrefix = cartItem.id.substringBefore("_").trim()
            if (idPrefix.isNotBlank()) {
                val np = GoldBarcodeUtil.normalizeBarcodeToken(idPrefix)
                if (np.isNotBlank()) cartTokens.add(np)
            }
        }

        val activeNonVoidInvoiceNumbersLower = HashSet<String>()
        val activeInvoiceItemTokens = HashSet<String>()
        for (inv in allSalesInvoices) {
            if (inv.invoiceType.equals("BUY", ignoreCase = true)) continue
            if (inv.isVoided && inv.replacedByInvoiceNumber.isNotBlank()) continue

            val parsedItems = if (inv.itemsJson.isNotBlank()) {
                InvoiceGoldItem.listFromJson(inv.itemsJson)
            } else {
                emptyList()
            }

            val effectiveActiveItems = when {
                !inv.isVoided -> parsedItems
                inv.returnedItemsJson.isNotBlank() && parsedItems.isNotEmpty() -> {
                    val retItems = InvoiceGoldItem.listFromJson(inv.returnedItemsJson)
                    InvoiceGoldItem.computeRemainingItemsAfterReturn(parsedItems, retItems)
                }
                else -> emptyList()
            }

            if (!inv.isVoided) {
                val invNoLower = inv.invoiceNumber.trim().lowercase(Locale.ROOT)
                if (invNoLower.isNotBlank()) {
                    activeNonVoidInvoiceNumbersLower.add(invNoLower)
                }
            }

            for (entry in effectiveActiveItems) {
                for (serial in entry.resolvedSerialList()) {
                    val n = GoldBarcodeUtil.normalizeBarcodeToken(serial)
                    if (n.isNotBlank()) activeInvoiceItemTokens.add(n)
                }
                val idPrefix = entry.id.substringBefore("_").trim()
                if (idPrefix.isNotBlank()) {
                    val np = GoldBarcodeUtil.normalizeBarcodeToken(idPrefix)
                    if (np.isNotBlank()) activeInvoiceItemTokens.add(np)
                }
            }
        }

        val inCartIds = HashSet<Long>()
        val blockedIds = HashSet<Long>()

        for (item in allInventory) {
            val needBarcodes = cartTokens.isNotEmpty() || activeInvoiceItemTokens.isNotEmpty()
            val itemBarcodes = if (needBarcodes) GoldBarcodeUtil.resolveAllBatchBarcodes(item) else emptySet()

            val isInCart = cartTokens.isNotEmpty() && itemBarcodes.any { it in cartTokens }
            if (isInCart) {
                inCartIds.add(item.id)
            }

            val isStatusBlocked = item.status == GoldItemEntity.STATUS_IN_MELTING ||
                item.status == GoldItemEntity.STATUS_IN_SALE ||
                item.status == GoldItemEntity.STATUS_IN_REPAIR ||
                item.status == GoldItemEntity.STATUS_MELTED ||
                item.status == "مسترد به سازنده"

            if (isStatusBlocked || isInCart) {
                blockedIds.add(item.id)
                continue
            }

            val soldInvNoLower = item.soldInvoiceNumber.trim().lowercase(Locale.ROOT)
            val linkedByInvNo = soldInvNoLower.isNotBlank() && soldInvNoLower in activeNonVoidInvoiceNumbersLower
            if (linkedByInvNo) {
                blockedIds.add(item.id)
                continue
            }

            val linkedByItems = activeInvoiceItemTokens.isNotEmpty() && itemBarcodes.any { it in activeInvoiceItemTokens }
            if (linkedByItems) {
                blockedIds.add(item.id)
            }
        }

        return InventoryProtectionSnapshot(
            inCartItemIds = inCartIds,
            blockedDeleteItemIds = blockedIds
        )
    }

    suspend fun computeProtectionSetsAsync(
        allInventory: List<GoldItemEntity>,
        activeInvoiceCartItems: List<InvoiceGoldItem>,
        allSalesInvoices: List<SalesInvoiceEntity>
    ): InventoryProtectionSnapshot = withContext(Dispatchers.Default) {
        computeProtectionSets(
            allInventory = allInventory,
            activeInvoiceCartItems = activeInvoiceCartItems,
            allSalesInvoices = allSalesInvoices
        )
    }

    /**
     * نسخه صفحه‌بندی‌شده و کم‌مصرف (بدون بارگذاری ۵۰٬۰۰۰ رکورد کامل SalesInvoiceEntity در Compose State):
     * فقط ستون‌های سبک InvoiceDeleteCheckRow را در صفحات ۵۰۰ تایی می‌خواند و دقیقاً خروجی معادل computeProtectionSets تولید می‌کند.
     */
    suspend fun computeProtectionSetsTargetedAsync(
        salesInvoiceDao: SalesInvoiceDao,
        allInventory: List<GoldItemEntity>,
        activeInvoiceCartItems: List<InvoiceGoldItem>
    ): InventoryProtectionSnapshot = withContext(Dispatchers.IO) {
        if (allInventory.isEmpty()) return@withContext InventoryProtectionSnapshot()

        val cartTokens = HashSet<String>()
        for (cartItem in activeInvoiceCartItems) {
            for (serial in cartItem.resolvedSerialList()) {
                val n = GoldBarcodeUtil.normalizeBarcodeToken(serial)
                if (n.isNotBlank()) cartTokens.add(n)
            }
            val idPrefix = cartItem.id.substringBefore("_").trim()
            if (idPrefix.isNotBlank()) {
                val np = GoldBarcodeUtil.normalizeBarcodeToken(idPrefix)
                if (np.isNotBlank()) cartTokens.add(np)
            }
        }

        val activeNonVoidInvoiceNumbersLower = HashSet<String>()
        val activeInvoiceItemTokens = HashSet<String>()

        val pageSize = 500
        var hasCursor = 0
        var cursorTs = Long.MAX_VALUE
        var cursorId = Long.MAX_VALUE
        while (true) {
            val page = salesInvoiceDao.getActiveSellDeleteCheckPage(
                hasCursor = hasCursor,
                cursorTimestamp = cursorTs,
                cursorId = cursorId,
                limit = pageSize
            )
            if (page.isEmpty()) break

            for (row in page) {
                if (row.invoiceType.equals("BUY", ignoreCase = true)) continue
                if (row.isVoided && row.replacedByInvoiceNumber.isNotBlank()) continue

                val parsedItems = if (row.itemsJson.isNotBlank()) {
                    InvoiceGoldItem.listFromJson(row.itemsJson)
                } else {
                    emptyList()
                }

                val effectiveActiveItems = when {
                    !row.isVoided -> parsedItems
                    row.returnedItemsJson.isNotBlank() && parsedItems.isNotEmpty() -> {
                        val retItems = InvoiceGoldItem.listFromJson(row.returnedItemsJson)
                        InvoiceGoldItem.computeRemainingItemsAfterReturn(parsedItems, retItems)
                    }
                    else -> emptyList()
                }

                if (!row.isVoided) {
                    val invNoLower = row.invoiceNumber.trim().lowercase(Locale.ROOT)
                    if (invNoLower.isNotBlank()) {
                        activeNonVoidInvoiceNumbersLower.add(invNoLower)
                    }
                }

                for (entry in effectiveActiveItems) {
                    for (serial in entry.resolvedSerialList()) {
                        val n = GoldBarcodeUtil.normalizeBarcodeToken(serial)
                        if (n.isNotBlank()) activeInvoiceItemTokens.add(n)
                    }
                    val idPrefix = entry.id.substringBefore("_").trim()
                    if (idPrefix.isNotBlank()) {
                        val np = GoldBarcodeUtil.normalizeBarcodeToken(idPrefix)
                        if (np.isNotBlank()) activeInvoiceItemTokens.add(np)
                    }
                }
            }

            val lastRow = page.last()
            hasCursor = 1
            cursorTs = lastRow.timestamp
            cursorId = lastRow.id
            if (page.size < pageSize) break
        }

        val inCartIds = HashSet<Long>()
        val blockedIds = HashSet<Long>()

        for (item in allInventory) {
            val needBarcodes = cartTokens.isNotEmpty() || activeInvoiceItemTokens.isNotEmpty()
            val itemBarcodes = if (needBarcodes) GoldBarcodeUtil.resolveAllBatchBarcodes(item) else emptySet()

            val isInCart = cartTokens.isNotEmpty() && itemBarcodes.any { it in cartTokens }
            if (isInCart) {
                inCartIds.add(item.id)
            }

            val isStatusBlocked = item.status == GoldItemEntity.STATUS_IN_MELTING ||
                item.status == GoldItemEntity.STATUS_IN_SALE ||
                item.status == GoldItemEntity.STATUS_IN_REPAIR ||
                item.status == GoldItemEntity.STATUS_MELTED ||
                item.status == "مسترد به سازنده"

            if (isStatusBlocked || isInCart) {
                blockedIds.add(item.id)
                continue
            }

            val soldInvNoLower = item.soldInvoiceNumber.trim().lowercase(Locale.ROOT)
            val linkedByInvNo = soldInvNoLower.isNotBlank() && soldInvNoLower in activeNonVoidInvoiceNumbersLower
            if (linkedByInvNo) {
                blockedIds.add(item.id)
                continue
            }

            val linkedByItems = activeInvoiceItemTokens.isNotEmpty() && itemBarcodes.any { it in activeInvoiceItemTokens }
            if (linkedByItems) {
                blockedIds.add(item.id)
            }
        }

        InventoryProtectionSnapshot(
            inCartItemIds = inCartIds,
            blockedDeleteItemIds = blockedIds
        )
    }

    /**
     * بررسی وجود سابقه فاکتور برای مدل جهت قفل‌گذاری فیلدهای حساس در EditGoldItemDialog (PERF-10).
     * روی Dispatchers.Default اجرا می‌شود تا هنگام باز شدن دیالوگ ویرایش، Main Thread مسدود نشود.
     */
    fun computeHasInvoiceHistoryForModel(
        targetModel: GoldItemEntity,
        allInventory: List<GoldItemEntity>,
        allSalesInvoices: List<SalesInvoiceEntity>
    ): Boolean {
        val targetFamilyId = if (targetModel.parentId > 0L) targetModel.parentId else targetModel.id
        val familyBatches = allInventory.filter { batch ->
            val batchFamilyId = if (batch.parentId > 0L) batch.parentId else batch.id
            batchFamilyId == targetFamilyId
        }.ifEmpty { listOf(targetModel) }

        val hasSoldOrReturnedBatch = familyBatches.any {
            it.soldInvoiceNumber.isNotBlank() ||
                it.status == GoldItemEntity.STATUS_SOLD ||
                it.status == GoldItemEntity.STATUS_RETURNED
        }
        if (hasSoldOrReturnedBatch) return true

        val barcodes = familyBatches.mapNotNull { it.barcode.trim().takeIf { b -> b.isNotBlank() } }.toSet()
        val barcodesLower = barcodes.map { it.lowercase(Locale.ROOT) }.toSet()
        val titlesLower = familyBatches.mapNotNull { it.title.trim().takeIf { t -> t.isNotBlank() }?.lowercase(Locale.ROOT) }.toSet()

        for (inv in allSalesInvoices) {
            if (inv.itemsJson.isNotBlank()) {
                val matchedInItemsJson = try {
                    InvoiceGoldItem.listFromJson(inv.itemsJson).any { pItem ->
                        val pBc = pItem.barcode.trim()
                        val pId = pItem.id.trim()
                        val pIdBase = if (pId.contains("_")) pId.substringBefore("_").trim() else pId
                        val pTitle = pItem.title.trim()
                        val pTitleLower = pTitle.lowercase(Locale.ROOT)
                        (pBc.isNotBlank() && pBc.lowercase(Locale.ROOT) in barcodesLower) ||
                            (pId.isNotBlank() && pId.lowercase(Locale.ROOT) in barcodesLower) ||
                            (pIdBase.isNotBlank() && pIdBase.lowercase(Locale.ROOT) in barcodesLower) ||
                            (barcodes.isNotEmpty() && barcodes.any { bc -> pTitle.contains(bc) }) ||
                            (pTitleLower.isNotBlank() && pTitleLower in titlesLower)
                    }
                } catch (_: Exception) {
                    false
                }
                if (matchedInItemsJson) return true
            }

            val invTitle = inv.itemTitle.trim()
            if (invTitle.lowercase(Locale.ROOT) in titlesLower ||
                barcodes.any { bc -> invTitle.contains(bc) }
            ) {
                return true
            }
        }
        return false
    }

    suspend fun computeHasInvoiceHistoryForModelAsync(
        targetModel: GoldItemEntity,
        allInventory: List<GoldItemEntity>,
        allSalesInvoices: List<SalesInvoiceEntity>
    ): Boolean = withContext(Dispatchers.Default) {
        computeHasInvoiceHistoryForModel(
            targetModel = targetModel,
            allInventory = allInventory,
            allSalesInvoices = allSalesInvoices
        )
    }
}
