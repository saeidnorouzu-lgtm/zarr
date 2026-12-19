package com.example.data.util

import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryPartEventEntity
import com.example.data.db.ItemDormancyEventAgg
import com.example.data.model.MarketItem
import com.example.data.model.PriceStatus
import com.example.ui.components.PersianFormatters
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

/**
 * بازه‌های قطعی و ثابت گزارش رکود (طبق تصمیم نهایی مالک برنامه).
 */
enum class DormancyPreset(val days: Int, val labelFa: String) {
    D30(30, "۳۰ روز"),
    D60(60, "۶۰ روز"),
    D90(90, "۹۰ روز"),
    D180(180, "۱۸۰ روز"),
    D365(365, "۳۶۵ روز");

    companion object {
        val DEFAULT: DormancyPreset = D90
    }
}

enum class DormancyAnchorType(val labelFa: String) {
    CREATED("ثبت اولیه"),
    PARTIAL_SOLD("آخرین فروش جزئی"),
    RETURNED("تاریخ بازگشت / مرجوعی"),
    UNKNOWN("نامشخص")
}

enum class DormancySortOption(val labelFa: String) {
    DORMANCY_DESC("بیشترین مدت رکود"),
    COST_BASIS_DESC("بیشترین بهای تمام‌شده"),
    MARKET_VALUE_DESC("بیشترین ارزش روز"),
    WEIGHT_DESC("بیشترین وزن خالص")
}

data class DormancyAnchor(
    val timestampMs: Long?,
    val type: DormancyAnchorType
)

data class DormantPartRecord(
    val item: GoldItemEntity,
    val unitCount: Int,
    val effectiveNetWeight: Double, // برای سکه بانکی همیشه 0.0
    val isStandardBankCoin: Boolean,
    val anchorTimestampMs: Long?,
    val anchorType: DormancyAnchorType,
    val anchorDateShamsi: String,
    val dormancyDays: Int?, // null یعنی تاریخچه نامشخص
    val costBasisToman: Long?, // null یعنی نامشخص (هرگز صفر جعلی نیست)
    val costBasisStatus: String,
    val marketValueToman: Long?, // null یعنی نرخ بازار موجود نیست
    val marketRateTimestampMs: Long?,
    val usesStaleMarketPrice: Boolean
)

data class InventoryDormancyReport(
    val preset: DormancyPreset,
    val evaluatedAtMs: Long,
    val totalSellableItemCount: Int,
    val totalSellableUnitCount: Int,
    val totalSellableKnownCostToman: Long?,
    val totalSellableKnownMarketToman: Long?,
    val sellableMissingCostCount: Int,
    val sellableMissingMarketCount: Int,
    val sellablePartialCostCount: Int = 0,
    val dormantItems: List<DormantPartRecord>,
    val dormantItemCount: Int,
    val dormantUnitCount: Int,
    val dormantTotalNetWeight: Double,
    val dormantCostBasisToman: Long?,
    val dormantMarketValueToman: Long?,
    val dormantCostPercent: Double?, // null در صورت ناقص بودن داده مخرج، صورت، وضعیت PARTIAL یا تاریخ مبنا نامشخص
    val dormantMarketPercent: Double?, // null در صورت ناقص بودن داده مخرج، صورت یا تاریخ مبنا نامشخص
    val dormantMissingCostCount: Int,
    val dormantMissingMarketCount: Int,
    val dormantPartialCostCount: Int = 0,
    val unknownAnchorCount: Int,
    val usesStaleMarketPrice: Boolean,
    val oldestRateTimestampMs: Long?,
    val newestRateTimestampMs: Long?,
    val hasPrecisionOverflow: Boolean = false
) {
    val hasIncompleteCostData: Boolean
        get() = sellableMissingCostCount > 0 || sellablePartialCostCount > 0 || unknownAnchorCount > 0

    val hasIncompleteDormantCostData: Boolean
        get() = dormantMissingCostCount > 0 || dormantPartialCostCount > 0

    val hasIncompleteMarketData: Boolean
        get() = sellableMissingMarketCount > 0 || unknownAnchorCount > 0 || usesStaleMarketPrice
}

/**
 * اسنپ‌شات پایه دیتابیس (بدون وابستگی به نوسان لحظه‌ای قیمت بازار)
 * تا با تغییر قیمت نمادها نیازی به اسکن مجدد جدول رویدادها نباشد.
 */
data class DormancyBaseSnapshot(
    val sellableItems: List<GoldItemEntity>,
    val latestEventsByItem: Map<Long, Map<String, Long>>
)

/**
 * موتور قطعی تحلیل کالاهای راکد و سرمایه راکد زرنگار (INV-03C).
 *
 * قواعد اصلی:
 * - تنها اقلام قابل فروش (`InventoryStockChecker.isSellableAvailable`) بررسی می‌شوند.
 * - مبنای رکود هر پارت کاملاً مستقل بر اساس `itemId` است (فروش پارت‌های دیگر مدل اثری ندارد).
 * - تنها ثبت اولیه، فروش جزئی، و مرجوعی/ابطال همراه با بازگشت کالا مبنای رکود را تغییر می‌دهند.
 * - عملیات‌های غیرفروش (انتقال، ویرایش، اسکن، انبارگردانی، مشاهده کاردکس، اتمام تعمیر) مبنا را عوض نمی‌کنند.
 * - محاسبه تعداد روز بر پایه روز تقویمی (اختلاف نیمه‌شب محلی / `Asia/Tehran`) است (امروز = ۰).
 * - برای بهای تمام‌شده از `InventoryCostBasisUtil` و برای ارزش روز بازار از `InventoryValuationUtil.valueSingleItem` استفاده می‌شود.
 */
object InventoryDormancyUtil {

    private val TEHRAN_TZ: TimeZone = TimeZone.getTimeZone("Asia/Tehran")
    private const val MIN_VALID_TS_MS = 946_684_800_000L // 2000-01-01T00:00:00Z
    private val LONG_MAX_BD = BigDecimal.valueOf(Long.MAX_VALUE)

    fun indexEventsByItem(rows: List<ItemDormancyEventAgg>): Map<Long, Map<String, Long>> {
        if (rows.isEmpty()) return emptyMap()
        val map = HashMap<Long, MutableMap<String, Long>>(rows.size / 2 + 1)
        for (row in rows) {
            if (row.lastTimestamp <= MIN_VALID_TS_MS) continue
            val inner = map.getOrPut(row.itemId) { HashMap(4) }
            val existing = inner[row.eventType]
            if (existing == null || row.lastTimestamp > existing) {
                inner[row.eventType] = row.lastTimestamp
            }
        }
        return map
    }

    /**
     * محاسبه دقیق اختلاف روز تقویمی بین دو Timestamp در منطقه زمانی مشخص (پیش‌فرض تهران).
     * اگر [anchorMs] در همان روز تقویمی [nowMs] باشد، خروجی دقیقاً `0` است.
     */
    fun computeCalendarDaysBetween(
        anchorMs: Long,
        nowMs: Long,
        timeZone: TimeZone = TEHRAN_TZ
    ): Int {
        if (anchorMs <= MIN_VALID_TS_MS || nowMs <= MIN_VALID_TS_MS) return 0
        val anchorCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = anchorMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (anchorCal.timeInMillis >= nowCal.timeInMillis) return 0

        // شمارش دقیق روزهای تقویمی بر اساس تبدیل به تاریخ میلادی/جلالی UTC بدون حساسیت به DST
        val anchorEpochDay = toLocalEpochDay(anchorCal)
        val nowEpochDay = toLocalEpochDay(nowCal)
        return (nowEpochDay - anchorEpochDay).coerceAtLeast(0).toInt()
    }

    private fun toLocalEpochDay(cal: Calendar): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH),
                0,
                0,
                0
            )
            set(Calendar.MILLISECOND, 0)
        }
        return utc.timeInMillis / 86_400_000L
    }

    /**
     * تشخیص دقیق تاریخ مبنا و دلیل آن برای یک پارت مشخص (صرفاً بر اساس `itemId`).
     */
    fun resolveDormancyAnchor(
        item: GoldItemEntity,
        eventsByType: Map<String, Long>?
    ): DormancyAnchor {
        val lastPartialSold = eventsByType?.get(InventoryPartEventEntity.EVENT_PARTIAL_SOLD)
            ?.takeIf { it > MIN_VALID_TS_MS }
        val lastReturned = eventsByType?.get(InventoryPartEventEntity.EVENT_RETURNED)
            ?.takeIf { it > MIN_VALID_TS_MS }
        val isRetBarcode = item.barcode.contains("-RET", ignoreCase = true)

        var bestTs: Long? = null
        var bestType = DormancyAnchorType.UNKNOWN

        // ۱. اگر تاریخ ثبت اولیه / ایجاد معتبر است
        if (item.createdAt > MIN_VALID_TS_MS) {
            bestTs = item.createdAt
            bestType = if (isRetBarcode) DormancyAnchorType.RETURNED else DormancyAnchorType.CREATED
        }

        // ۲. اگر رویداد RETURNED روی همین itemId ثبت شده باشد و جدیدتر یا جایگزین باشد
        if (lastReturned != null && (bestTs == null || lastReturned >= bestTs)) {
            bestTs = lastReturned
            bestType = DormancyAnchorType.RETURNED
        }

        // ۳. اگر فروش جزئی روی همین itemId پس از تاریخ مبنا رخ داده باشد، رکود باقی‌مانده صفر می‌شود
        if (lastPartialSold != null && (bestTs == null || lastPartialSold >= bestTs)) {
            bestTs = lastPartialSold
            bestType = DormancyAnchorType.PARTIAL_SOLD
        }

        return DormancyAnchor(timestampMs = bestTs, type = bestType)
    }

    fun formatShamsiDate(timestampMs: Long?, timeZone: TimeZone = TEHRAN_TZ): String {
        if (timestampMs == null || timestampMs <= MIN_VALID_TS_MS) return "نامشخص"
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = timestampMs }
        val j = PersianFormatters.gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        return "%04d/%02d/%02d".format(j.year, j.month, j.day)
    }

    fun buildDormancyReport(
        snapshot: DormancyBaseSnapshot,
        marketItems: List<MarketItem>,
        preset: DormancyPreset = DormancyPreset.DEFAULT,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TEHRAN_TZ
    ): InventoryDormancyReport {
        val sellable = snapshot.sellableItems.filter { InventoryStockChecker.isSellableAvailable(it) }
        val marketIndex = InventoryValuationUtil.buildMarketIndex(marketItems = marketItems, nowMs = nowMs)
        val caratRateCache = HashMap<Int, BigDecimal>(8)

        var totalSellableUnitCount = 0
        var totalSellableCostBd = BigDecimal.ZERO
        var totalSellableMarketBd = BigDecimal.ZERO
        var sellableMissingCost = 0
        var sellablePartialCost = 0
        var sellableMissingMarket = 0

        val dormantRecords = ArrayList<DormantPartRecord>()
        var dormantUnitCount = 0
        var dormantNetWeight = 0.0
        var dormantCostBd = BigDecimal.ZERO
        var dormantMarketBd = BigDecimal.ZERO
        var dormantMissingCost = 0
        var dormantPartialCost = 0
        var dormantMissingMarket = 0
        var unknownAnchorCount = 0
        var usesStale = false
        var oldestRateTs: Long? = null
        var newestRateTs: Long? = null
        var hasOverflow = false

        for (item in sellable) {
            val units = InventoryStockChecker.resolveInventoryUnitCount(item)
            totalSellableUnitCount += units

            val costToman = InventoryCostBasisUtil.resolveRemainingCostBasis(item)
            val isPartialCost = item.costBasisStatus == GoldItemEntity.COST_BASIS_PARTIAL
            if (isPartialCost) {
                sellablePartialCost++
            }
            if (costToman != null) {
                totalSellableCostBd = totalSellableCostBd.add(BigDecimal.valueOf(costToman))
            } else {
                sellableMissingCost++
            }

            val mktRes = InventoryValuationUtil.valueSingleItem(item, marketIndex, caratRateCache)
            if (mktRes.hasOverflow) {
                hasOverflow = true
            }
            val marketToman = if (mktRes.hasOverflow) null else mktRes.valueToman
            val usedRate = mktRes.rate
            if (marketToman != null && usedRate != null) {
                totalSellableMarketBd = totalSellableMarketBd.add(BigDecimal.valueOf(marketToman))
            } else {
                sellableMissingMarket++
            }

            val eventsForItem = snapshot.latestEventsByItem[item.id]
            val anchor = resolveDormancyAnchor(item, eventsForItem)
            if (anchor.timestampMs == null) {
                unknownAnchorCount++
                continue
            }

            val days = computeCalendarDaysBetween(anchor.timestampMs, nowMs, timeZone)
            if (days < preset.days) continue

            val isBankCoin = InventoryStockChecker.isStandardBankCoin(item)
            val effWeight = if (isBankCoin) 0.0 else InventoryStockChecker.resolveEffectiveNetWeight(item)

            if (usedRate != null) {
                if (usedRate.status != PriceStatus.VALID) usesStale = true
                val rTs = usedRate.effectiveTimestampMs
                if (rTs > MIN_VALID_TS_MS) {
                    if (oldestRateTs == null || rTs < oldestRateTs) oldestRateTs = rTs
                    if (newestRateTs == null || rTs > newestRateTs) newestRateTs = rTs
                }
            }

            dormantUnitCount += units
            dormantNetWeight += effWeight

            if (isPartialCost) {
                dormantPartialCost++
            }
            if (costToman != null) {
                dormantCostBd = dormantCostBd.add(BigDecimal.valueOf(costToman))
            } else {
                dormantMissingCost++
            }

            if (marketToman != null) {
                dormantMarketBd = dormantMarketBd.add(BigDecimal.valueOf(marketToman))
            } else {
                dormantMissingMarket++
            }

            dormantRecords.add(
                DormantPartRecord(
                    item = item,
                    unitCount = units,
                    effectiveNetWeight = effWeight,
                    isStandardBankCoin = isBankCoin,
                    anchorTimestampMs = anchor.timestampMs,
                    anchorType = anchor.type,
                    anchorDateShamsi = formatShamsiDate(anchor.timestampMs, timeZone),
                    dormancyDays = days,
                    costBasisToman = costToman,
                    costBasisStatus = item.costBasisStatus,
                    marketValueToman = marketToman,
                    marketRateTimestampMs = usedRate?.effectiveTimestampMs?.takeIf { it > MIN_VALID_TS_MS },
                    usesStaleMarketPrice = usedRate != null && usedRate.status != PriceStatus.VALID
                )
            )
        }

        // مرتب‌سازی پیش‌فرض: بیشترین مدت رکود، سپس شناسه پایدار
        dormantRecords.sortWith(
            compareByDescending<DormantPartRecord> { it.dormancyDays ?: -1 }
                .thenBy { it.item.id }
        )

        val totalCostOverflow = totalSellableCostBd > LONG_MAX_BD || dormantCostBd > LONG_MAX_BD
        val totalMarketOverflow = hasOverflow || totalSellableMarketBd > LONG_MAX_BD || dormantMarketBd > LONG_MAX_BD

        val totalSellableCost: Long? = when {
            sellable.isEmpty() -> 0L
            totalCostOverflow || sellableMissingCost == sellable.size -> null
            else -> totalSellableCostBd.toLong()
        }
        val dormantCost: Long? = when {
            dormantRecords.isEmpty() -> 0L
            totalCostOverflow || dormantMissingCost == dormantRecords.size -> null
            else -> dormantCostBd.toLong()
        }

        val totalSellableMarket: Long? = when {
            sellable.isEmpty() -> 0L
            totalMarketOverflow || sellableMissingMarket == sellable.size -> null
            else -> totalSellableMarketBd.toLong()
        }
        val dormantMarket: Long? = when {
            dormantRecords.isEmpty() -> 0L
            totalMarketOverflow || dormantMissingMarket == dormantRecords.size -> null
            else -> dormantMarketBd.toLong()
        }

        // درصد قطعی فقط زمانی نمایش داده می‌شود که کل صورت، مخرج، وضعیت PARTIAL و تاریخ مبنا کامل و معتبر باشند
        val costPercent: Double? = if (
            !totalCostOverflow &&
            sellableMissingCost == 0 &&
            sellablePartialCost == 0 &&
            unknownAnchorCount == 0 &&
            totalSellableCost != null &&
            totalSellableCost > 0L &&
            dormantCost != null
        ) {
            BigDecimal.valueOf(dormantCost)
                .multiply(BigDecimal.valueOf(100L))
                .divide(BigDecimal.valueOf(totalSellableCost), 2, RoundingMode.HALF_UP)
                .toDouble()
                .coerceIn(0.0, 100.0)
        } else null

        val marketPercent: Double? = if (
            !totalMarketOverflow &&
            sellableMissingMarket == 0 &&
            unknownAnchorCount == 0 &&
            totalSellableMarket != null &&
            totalSellableMarket > 0L &&
            dormantMarket != null
        ) {
            BigDecimal.valueOf(dormantMarket)
                .multiply(BigDecimal.valueOf(100L))
                .divide(BigDecimal.valueOf(totalSellableMarket), 2, RoundingMode.HALF_UP)
                .toDouble()
                .coerceIn(0.0, 100.0)
        } else null

        return InventoryDormancyReport(
            preset = preset,
            evaluatedAtMs = nowMs,
            totalSellableItemCount = sellable.size,
            totalSellableUnitCount = totalSellableUnitCount,
            totalSellableKnownCostToman = totalSellableCost,
            totalSellableKnownMarketToman = totalSellableMarket,
            sellableMissingCostCount = sellableMissingCost,
            sellableMissingMarketCount = sellableMissingMarket,
            sellablePartialCostCount = sellablePartialCost,
            dormantItems = dormantRecords,
            dormantItemCount = dormantRecords.size,
            dormantUnitCount = dormantUnitCount,
            dormantTotalNetWeight = dormantNetWeight,
            dormantCostBasisToman = dormantCost,
            dormantMarketValueToman = dormantMarket,
            dormantCostPercent = costPercent,
            dormantMarketPercent = marketPercent,
            dormantMissingCostCount = dormantMissingCost,
            dormantMissingMarketCount = dormantMissingMarket,
            dormantPartialCostCount = dormantPartialCost,
            unknownAnchorCount = unknownAnchorCount,
            usesStaleMarketPrice = usesStale,
            oldestRateTimestampMs = oldestRateTs,
            newestRateTimestampMs = newestRateTs,
            hasPrecisionOverflow = totalCostOverflow || totalMarketOverflow
        )
    }

    fun filterAndSortItems(
        items: List<DormantPartRecord>,
        searchQuery: String = "",
        locationFilter: String? = null,
        goldTypeFilter: String? = null,
        sortOption: DormancySortOption = DormancySortOption.DORMANCY_DESC
    ): List<DormantPartRecord> {
        val normQuery = PersianFormatters.normalizeToEnglishDigits(searchQuery).trim().lowercase()
        val filtered = if (normQuery.isEmpty() && locationFilter.isNullOrBlank() && goldTypeFilter.isNullOrBlank()) {
            items
        } else {
            items.filter { rec ->
                val matchesLocation = locationFilter.isNullOrBlank() ||
                    rec.item.location.trim().equals(locationFilter.trim(), ignoreCase = true)
                val matchesType = goldTypeFilter.isNullOrBlank() ||
                    rec.item.goldType.trim().equals(goldTypeFilter.trim(), ignoreCase = true)
                val matchesSearch = if (normQuery.isEmpty()) true else {
                    val title = PersianFormatters.normalizeToEnglishDigits(rec.item.title).lowercase()
                    val bc = PersianFormatters.normalizeToEnglishDigits(rec.item.barcode).lowercase()
                    val serials = PersianFormatters.normalizeToEnglishDigits(rec.item.serialBarcodes).lowercase()
                    title.contains(normQuery) || bc.contains(normQuery) || serials.contains(normQuery)
                }
                matchesLocation && matchesType && matchesSearch
            }
        }

        val comparator: Comparator<DormantPartRecord> = when (sortOption) {
            DormancySortOption.DORMANCY_DESC -> compareByDescending<DormantPartRecord> { it.dormancyDays ?: -1 }
                .thenBy { it.item.id }
            DormancySortOption.COST_BASIS_DESC -> Comparator { a, b ->
                val ca = a.costBasisToman
                val cb = b.costBasisToman
                when {
                    ca == null && cb == null -> a.item.id.compareTo(b.item.id)
                    ca == null -> 1 // نامشخص همیشه در انتها
                    cb == null -> -1
                    ca != cb -> cb.compareTo(ca)
                    else -> a.item.id.compareTo(b.item.id)
                }
            }
            DormancySortOption.MARKET_VALUE_DESC -> Comparator { a, b ->
                val ma = a.marketValueToman
                val mb = b.marketValueToman
                when {
                    ma == null && mb == null -> a.item.id.compareTo(b.item.id)
                    ma == null -> 1 // نامشخص همیشه در انتها
                    mb == null -> -1
                    ma != mb -> mb.compareTo(ma)
                    else -> a.item.id.compareTo(b.item.id)
                }
            }
            DormancySortOption.WEIGHT_DESC -> compareByDescending<DormantPartRecord> { it.effectiveNetWeight }
                .thenBy { it.item.id }
        }
        return filtered.sortedWith(comparator)
    }

    /**
     * تابع کمکی قالب‌بندی شفاف بازه برای برچسب‌های UI و خروجی‌ها.
     */
    fun formatPercentFa(percent: Double?): String {
        if (percent == null || !percent.isFinite()) return "نامشخص"
        val rounded = BigDecimal.valueOf(percent).setScale(1, RoundingMode.HALF_UP).toPlainString()
        return "${PersianFormatters.toPersianDigits(rounded)}٪"
    }
}
