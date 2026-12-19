package com.example.data.util

import com.example.data.db.GoldItemEntity
import com.example.ui.components.PersianFormatters
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/**
 * موتور واحد و قطعی محاسبه و تخصیص بهای تمام‌شده واقعی پارت‌های انبار زرنگار (INV-03B).
 *
 * قواعد مالی قطعی:
 * - محاسبات تماماً با `BigDecimal` / `MoneyMath` (`HALF_UP`) و ایمن در برابر سرریز عددی و NaN/Infinity.
 * - بهای تمام‌شده کاملاً مستقل از نرخ روز بازار، نرخ ماشین‌حساب، سود فروش و مالیات فروش است.
 * - برای شمش و طلای آبشده، نرخ خرید همیشه مبنای طلای ۱۸ عیار (۷۵۰) دارد و تبدیل وزن به عیار ۷۵۰ انجام می‌شود.
 * - برای سکه پارسیان، وزن ذخیره‌شده در `GoldItemEntity.netWeight` وزن کل پارت است و هرگز دوباره در تعداد ضرب نمی‌شود.
 * - برای سکه بانکی استاندارد، `purchasePricePerGram` قیمت هر عدد سکه (تومان) است و وزن گرمی در ارزش آن دخالتی ندارد.
 * - مقدار نامشخص (`UNKNOWN`) هرگز با صفر جعلی جایگزین نمی‌شود.
 */
object InventoryCostBasisUtil {

    private val HUNDRED_BD = BigDecimal.valueOf(100L)
    private val LONG_MAX_BD = BigDecimal.valueOf(Long.MAX_VALUE)

    data class CostBasisBreakdown(
        val initialCostBasis: Long,
        val status: String,
        val rawGoldPurchase: Long = 0L,
        val purchaseWageTotal: Long = 0L,
        val purchaseTaxTotal: Long = 0L,
        val accessoriesTotal: Long = 0L,
        val extraExpensesTotal: Long = 0L,
        val effectiveWeight750: Double = 0.0,
        val hasOverflow: Boolean = false
    ) {
        val isKnown: Boolean get() = status == GoldItemEntity.COST_BASIS_COMPLETE || status == GoldItemEntity.COST_BASIS_PARTIAL
    }

    data class SaleCostAllocation(
        val allocatedCost: Long,
        val remainingCost: Long,
        val status: String,
        val isKnown: Boolean
    )

    data class ReturnCostAllocation(
        val allocatedCost: Long,
        val status: String,
        val isKnown: Boolean
    )

    fun isAbshodehOrIngot(goldType: String, title: String = ""): Boolean {
        if (InventoryHistoryUtil.isAbshodehOrBullionGoldType(goldType)) return true
        val lowerTitle = title.trim().lowercase()
        return lowerTitle.contains("آبشده") || lowerTitle.contains("ابشده") || lowerTitle.contains("شمش")
    }

    fun isPureAbshodeh(goldType: String, title: String = ""): Boolean {
        val g = goldType.trim().lowercase()
        val t = title.trim().lowercase()
        return g == "gold_melted" || g.contains("آبشده") || g.contains("ابشده") ||
            t.contains("آبشده") || t.contains("ابشده")
    }

    fun isParsianCoin(goldType: String, title: String = "", barcode: String = ""): Boolean {
        val g = goldType.trim().lowercase()
        val t = title.trim().lowercase()
        val b = barcode.trim().uppercase()
        return g.contains("parsian") || g.contains("پارسیان") ||
            t.contains("پارسیان") || t.contains("parsian") ||
            b.startsWith("PAR-") || b.startsWith("PRS-")
    }

    fun isStandardBankCoin(goldType: String, title: String = "", barcode: String = ""): Boolean {
        val probe = GoldItemEntity(barcode = barcode, title = title, goldType = goldType)
        return InventoryStockChecker.isStandardBankCoin(probe)
    }

    /**
     * استخراج مبلغ متعلقات ساختاریافته از فیلد عددی یا رشته‌ای (برای سازگاری با رکوردهای قدیمی).
     */
    fun resolveAccessoriesAmount(item: GoldItemEntity): Long {
        if (item.accessoriesAmount > 0L) return item.accessoriesAmount
        return PersianFormatters.parseToman(item.accessories).coerceAtLeast(0L)
    }

    /**
     * استخراج وزن خالص کل پارت به صورت ایمن (بدون ضرب دوباره در تعداد).
     */
    fun resolveBatchNetWeight(weight: Double, stoneWeight: Double, netWeight: Double): Double {
        val candidate = if (netWeight > 0.0 && netWeight.isFinite()) {
            netWeight
        } else {
            (weight - stoneWeight).coerceAtLeast(0.0)
        }
        return if (candidate.isFinite() && candidate >= 0.0) candidate else 0.0
    }

    /**
     * محاسبه واحد بهای تمام‌شده خرید (منبع حقیقت مشترک بین فرم‌های UI و لایه دیتابیس).
     *
     * @param isBatchTotalWeight اگر `true` باشد (پیش‌فرض برای `GoldItemEntity`)، `netWeight` وزن کل پارت است.
     *                           اگر `false` باشد (مانند برخی فرم‌های ورودی که وزن یک عدد پارسیان/شمش را می‌گیرند)،
     *                           برای دسته‌های سکه‌ای/آبشده/شمش در `quantity` ضرب می‌شود.
     */
    fun calculateCostBasis(
        goldType: String,
        title: String = "",
        barcode: String = "",
        carat: Int = 750,
        netWeight: Double,
        quantity: Int = 1,
        purchasePricePerGram: Long,
        purchaseWagePercent: Double = 0.0,
        purchaseWageAmount: Long = 0L,
        purchaseTaxPercent: Double = 0.0,
        accessoriesPerUnitOrBatch: Long = 0L,
        meltingFee: Long = 0L,
        burnedExpense: Long = 0L,
        isBatchTotalWeight: Boolean = true,
        accessoriesIsPerUnit: Boolean = !isBatchTotalWeight
    ): CostBasisBreakdown {
        val qty = quantity.coerceAtLeast(1)
        val isBankCoin = isStandardBankCoin(goldType, title, barcode)
        val isParsian = isParsianCoin(goldType, title, barcode)
        val isAbshodehOrBullion = isAbshodehOrIngot(goldType, title)
        val isAbshodeh = isPureAbshodeh(goldType, title)

        if (purchasePricePerGram <= 0L) {
            return CostBasisBreakdown(
                initialCostBasis = 0L,
                status = GoldItemEntity.COST_BASIS_UNKNOWN
            )
        }

        val safeWagePct = if (purchaseWagePercent.isFinite() && purchaseWagePercent > 0.0) purchaseWagePercent else 0.0
        val safeTaxPct = if (purchaseTaxPercent.isFinite() && purchaseTaxPercent > 0.0) purchaseTaxPercent else 0.0
        val safeWageFixed = purchaseWageAmount.coerceAtLeast(0L)
        val safeAcc = accessoriesPerUnitOrBatch.coerceAtLeast(0L)
        val safeMeltFee = if (isAbshodehOrBullion || isAbshodeh) meltingFee.coerceAtLeast(0L) else 0L
        val safeBurned = if (isAbshodehOrBullion || isAbshodeh) burnedExpense.coerceAtLeast(0L) else 0L

        return try {
            val qtyBd = BigDecimal.valueOf(qty.toLong())
            val purchasePriceBd = BigDecimal.valueOf(purchasePricePerGram)
            val wageFrac = BigDecimal.valueOf(safeWagePct).divide(HUNDRED_BD, 10, RoundingMode.HALF_UP)
            val taxFrac = BigDecimal.valueOf(safeTaxPct).divide(HUNDRED_BD, 10, RoundingMode.HALF_UP)

            // محاسبه متعلقات: برای سکه بانکی و پارسیان اگر ورودی تک‌عددی باشد در تعداد ضرب می‌شود.
            val accMultiplier = if (accessoriesIsPerUnit && (isBankCoin || isParsian || isAbshodehOrBullion)) qtyBd else BigDecimal.ONE
            val accessoriesBd = BigDecimal.valueOf(safeAcc).multiply(accMultiplier)

            val rawGoldBd: BigDecimal
            val wageBd: BigDecimal
            val effectiveWeight750Bd: BigDecimal

            if (isBankCoin) {
                rawGoldBd = purchasePriceBd.multiply(qtyBd)
                wageBd = rawGoldBd.multiply(wageFrac).add(BigDecimal.valueOf(safeWageFixed).multiply(qtyBd))
                effectiveWeight750Bd = BigDecimal.ZERO
            } else {
                val safeNet = if (netWeight.isFinite() && netWeight > 0.0) netWeight else 0.0
                if (safeNet <= 0.0) {
                    return CostBasisBreakdown(
                        initialCostBasis = 0L,
                        status = GoldItemEntity.COST_BASIS_UNKNOWN
                    )
                }
                val batchWeightBd = if (!isBatchTotalWeight && (isParsian || isAbshodehOrBullion)) {
                    BigDecimal.valueOf(safeNet).multiply(qtyBd)
                } else {
                    BigDecimal.valueOf(safeNet)
                }

                // برای شمش و طلای آبشده مبنای قیمت خرید همیشه طلای ۱۸ عیار (۷۵۰) است.
                effectiveWeight750Bd = if (isAbshodehOrBullion) {
                    val effectiveCarat = if (carat > 0) carat else 750
                    batchWeightBd
                        .multiply(BigDecimal.valueOf(effectiveCarat.toLong()))
                        .divide(MoneyMath.CARAT_750_BD, 8, RoundingMode.HALF_UP)
                } else {
                    batchWeightBd
                }

                rawGoldBd = effectiveWeight750Bd.multiply(purchasePriceBd)
                wageBd = rawGoldBd.multiply(wageFrac).add(BigDecimal.valueOf(safeWageFixed))
            }

            val taxBd = wageBd.multiply(taxFrac)
            val extraBd = BigDecimal.valueOf(safeMeltFee).add(BigDecimal.valueOf(safeBurned))
            val totalBd = rawGoldBd.add(wageBd).add(taxBd).add(accessoriesBd).add(extraBd)

            if (totalBd > LONG_MAX_BD || rawGoldBd > LONG_MAX_BD || totalBd < BigDecimal.ZERO) {
                return CostBasisBreakdown(
                    initialCostBasis = 0L,
                    status = GoldItemEntity.COST_BASIS_UNKNOWN,
                    hasOverflow = true
                )
            }

            val roundedRaw = safeBdToLong(rawGoldBd)
            val roundedWage = safeBdToLong(wageBd)
            val roundedTax = safeBdToLong(taxBd)
            val roundedAcc = safeBdToLong(accessoriesBd)
            val roundedExtra = safeBdToLong(extraBd)
            val roundedTotal = safeBdToLong(totalBd)

            CostBasisBreakdown(
                initialCostBasis = roundedTotal,
                status = GoldItemEntity.COST_BASIS_COMPLETE,
                rawGoldPurchase = roundedRaw,
                purchaseWageTotal = roundedWage,
                purchaseTaxTotal = roundedTax,
                accessoriesTotal = roundedAcc,
                extraExpensesTotal = roundedExtra,
                effectiveWeight750 = effectiveWeight750Bd.toDouble()
            )
        } catch (_: Exception) {
            CostBasisBreakdown(
                initialCostBasis = 0L,
                status = GoldItemEntity.COST_BASIS_UNKNOWN,
                hasOverflow = true
            )
        }
    }

    /**
     * مقداردهی اولیه فیلدهای ساختاریافته بهای تمام‌شده روی یک `GoldItemEntity` جدید.
     */
    fun initializeForNewItem(item: GoldItemEntity): GoldItemEntity {
        val accAmount = resolveAccessoriesAmount(item)
        val batchNet = resolveBatchNetWeight(item.weight, item.stoneWeight, item.netWeight)
        val breakdown = calculateCostBasis(
            goldType = item.goldType,
            title = item.title,
            barcode = item.barcode,
            carat = item.carat,
            netWeight = batchNet,
            quantity = item.quantity,
            purchasePricePerGram = item.purchasePricePerGram,
            purchaseWagePercent = item.purchaseWagePercent,
            purchaseWageAmount = item.purchaseWageAmount,
            purchaseTaxPercent = item.purchaseTaxPercent,
            accessoriesPerUnitOrBatch = accAmount,
            meltingFee = item.meltingFee,
            burnedExpense = item.burnedExpense,
            isBatchTotalWeight = true,
            accessoriesIsPerUnit = false
        )
        return item.copy(
            netWeight = batchNet,
            accessoriesAmount = accAmount,
            initialQuantity = item.quantity.coerceAtLeast(0),
            initialNetWeight = if (isStandardBankCoin(item.goldType, item.title, item.barcode)) 0.0 else batchNet,
            initialCostBasis = breakdown.initialCostBasis,
            remainingCostBasis = breakdown.initialCostBasis,
            costBasisStatus = breakdown.status
        )
    }

    /**
     * خواندن امن بهای تمام‌شده باقی‌مانده برای گزارش‌ها.
     * در صورت نامشخص بودن (`UNKNOWN`) یا نامعتبر بودن داده، `null` برمی‌گرداند (هرگز صفر جعلی برنمی‌گرداند).
     */
    fun resolveRemainingCostBasis(item: GoldItemEntity): Long? {
        return when (item.costBasisStatus) {
            GoldItemEntity.COST_BASIS_COMPLETE,
            GoldItemEntity.COST_BASIS_PARTIAL -> {
                if (item.remainingCostBasis < 0L) null else item.remainingCostBasis
            }
            else -> null
        }
    }

    /**
     * تخصیص ایمن بهای تمام‌شده هنگام فروش کامل یا جزئی از یک پارت.
     * - در فروش کامل، تمام بهای باقی‌مانده تخصیص داده می‌شود و مانده دقیقاً صفر است.
     * - در فروش جزئی، برای کالاهای تعدادی (سکه بانکی، پارسیان و پارت‌های چندعددی) بر اساس تعداد
     *   و برای کالاهای وزنی بر اساس وزن خالص تناسب‌گیری می‌شود.
     * - مانده هرگز منفی نمی‌شود و هیچ اختلاف گردکردن انباشته باقی نمی‌ماند.
     */
    fun allocateCostForSale(
        item: GoldItemEntity,
        soldQuantity: Int,
        soldNetWeight: Double,
        isFullSale: Boolean
    ): SaleCostAllocation {
        val currentKnown = resolveRemainingCostBasis(item)
            ?: return SaleCostAllocation(
                allocatedCost = 0L,
                remainingCost = 0L,
                status = GoldItemEntity.COST_BASIS_UNKNOWN,
                isKnown = false
            )

        if (isFullSale) {
            return SaleCostAllocation(
                allocatedCost = currentKnown,
                remainingCost = 0L,
                status = item.costBasisStatus,
                isKnown = true
            )
        }

        val currentQty = item.quantity.coerceAtLeast(0)
        val currentNet = resolveBatchNetWeight(item.weight, item.stoneWeight, item.netWeight)
        val isBankCoin = isStandardBankCoin(item.goldType, item.title, item.barcode)
        val isParsian = isParsianCoin(item.goldType, item.title, item.barcode)

        val ratioBd: BigDecimal = when {
            isBankCoin || isParsian -> {
                if (currentQty <= 0 || soldQuantity <= 0) {
                    return SaleCostAllocation(0L, currentKnown, item.costBasisStatus, true)
                }
                if (soldQuantity >= currentQty) BigDecimal.ONE
                else BigDecimal.valueOf(soldQuantity.toLong())
                    .divide(BigDecimal.valueOf(currentQty.toLong()), 12, RoundingMode.HALF_UP)
            }
            currentNet > 0.0 && soldNetWeight.isFinite() && soldNetWeight > 0.0 -> {
                if (soldNetWeight >= currentNet - 0.0001) BigDecimal.ONE
                else BigDecimal.valueOf(soldNetWeight)
                    .divide(BigDecimal.valueOf(currentNet), 12, RoundingMode.HALF_UP)
            }
            currentQty > 0 && soldQuantity > 0 -> {
                if (soldQuantity >= currentQty) BigDecimal.ONE
                else BigDecimal.valueOf(soldQuantity.toLong())
                    .divide(BigDecimal.valueOf(currentQty.toLong()), 12, RoundingMode.HALF_UP)
            }
            else -> BigDecimal.ZERO
        }

        val allocated = safeBdToLong(BigDecimal.valueOf(currentKnown).multiply(ratioBd))
            .coerceIn(0L, currentKnown)
        val remaining = (currentKnown - allocated).coerceAtLeast(0L)
        return SaleCostAllocation(
            allocatedCost = allocated,
            remainingCost = remaining,
            status = item.costBasisStatus,
            isKnown = true
        )
    }

    /**
     * تخصیص بهای تمام‌شده برای کالای مرجوعی از مشتری یا ابطال فاکتور همراه با بازگشت کالا.
     * هرگز از قیمت روز بازار استفاده نمی‌کند و در صورت نبود سابقه قابل اتکا وضعیت `UNKNOWN` ثبت می‌کند.
     */
    fun allocateCostForReturn(
        sourceItem: GoldItemEntity?,
        returnedQuantity: Int,
        returnedNetWeight: Double,
        saleEventAllocatedCost: Long? = null,
        saleEventStatus: String = "",
        saleEventQuantity: Int = 0,
        saleEventWeight: Double = 0.0
    ): ReturnCostAllocation {
        if (saleEventStatus == GoldItemEntity.COST_BASIS_UNKNOWN) {
            return ReturnCostAllocation(0L, GoldItemEntity.COST_BASIS_UNKNOWN, false)
        }
        val isEventKnown = saleEventStatus == GoldItemEntity.COST_BASIS_COMPLETE ||
            saleEventStatus == GoldItemEntity.COST_BASIS_PARTIAL
        if (isEventKnown && saleEventAllocatedCost != null && saleEventAllocatedCost >= 0L) {
            val qtyExhausted = saleEventQuantity > 0 && returnedQuantity >= saleEventQuantity
            val weightExhausted = saleEventWeight > 0.0 && returnedNetWeight >= saleEventWeight - 0.0001
            val isFullOfEvent = when {
                saleEventQuantity > 1 -> qtyExhausted
                saleEventWeight > 0.0 && returnedNetWeight > 0.0 -> weightExhausted
                saleEventQuantity > 0 -> qtyExhausted
                else -> true
            }
            if (isFullOfEvent) {
                return ReturnCostAllocation(saleEventAllocatedCost, saleEventStatus, true)
            }
            val ratioBd = when {
                saleEventQuantity > 1 && returnedQuantity > 0 -> {
                    BigDecimal.valueOf(returnedQuantity.coerceAtMost(saleEventQuantity).toLong())
                        .divide(BigDecimal.valueOf(saleEventQuantity.toLong()), 12, RoundingMode.HALF_UP)
                }
                saleEventWeight > 0.0 && returnedNetWeight > 0.0 -> {
                    BigDecimal.valueOf(returnedNetWeight.coerceAtMost(saleEventWeight))
                        .divide(BigDecimal.valueOf(saleEventWeight), 12, RoundingMode.HALF_UP)
                }
                saleEventQuantity > 0 && returnedQuantity > 0 -> {
                    BigDecimal.valueOf(returnedQuantity.coerceAtMost(saleEventQuantity).toLong())
                        .divide(BigDecimal.valueOf(saleEventQuantity.toLong()), 12, RoundingMode.HALF_UP)
                }
                else -> BigDecimal.ZERO
            }
            val allocated = safeBdToLong(BigDecimal.valueOf(saleEventAllocatedCost).multiply(ratioBd))
                .coerceIn(0L, saleEventAllocatedCost)
            return ReturnCostAllocation(allocated, saleEventStatus, true)
        }

        if (sourceItem != null &&
            (sourceItem.costBasisStatus == GoldItemEntity.COST_BASIS_COMPLETE ||
                sourceItem.costBasisStatus == GoldItemEntity.COST_BASIS_PARTIAL) &&
            sourceItem.initialCostBasis >= 0L
        ) {
            val isBankCoin = isStandardBankCoin(sourceItem.goldType, sourceItem.title, sourceItem.barcode)
            val isParsian = isParsianCoin(sourceItem.goldType, sourceItem.title, sourceItem.barcode)
            val initQty = sourceItem.initialQuantity.coerceAtLeast(sourceItem.quantity)
            val initWeight = if (sourceItem.initialNetWeight > 0.0) sourceItem.initialNetWeight
            else resolveBatchNetWeight(sourceItem.weight, sourceItem.stoneWeight, sourceItem.netWeight)

            val ratioBd = when {
                (isBankCoin || isParsian) && initQty > 0 && returnedQuantity > 0 -> {
                    BigDecimal.valueOf(returnedQuantity.coerceAtMost(initQty).toLong())
                        .divide(BigDecimal.valueOf(initQty.toLong()), 12, RoundingMode.HALF_UP)
                }
                !isBankCoin && initWeight > 0.0 && returnedNetWeight > 0.0 -> {
                    BigDecimal.valueOf(returnedNetWeight.coerceAtMost(initWeight))
                        .divide(BigDecimal.valueOf(initWeight), 12, RoundingMode.HALF_UP)
                }
                initQty > 0 && returnedQuantity > 0 -> {
                    BigDecimal.valueOf(returnedQuantity.coerceAtMost(initQty).toLong())
                        .divide(BigDecimal.valueOf(initQty.toLong()), 12, RoundingMode.HALF_UP)
                }
                else -> BigDecimal.ZERO
            }
            val allocated = safeBdToLong(BigDecimal.valueOf(sourceItem.initialCostBasis).multiply(ratioBd))
                .coerceIn(0L, sourceItem.initialCostBasis)
            return ReturnCostAllocation(allocated, sourceItem.costBasisStatus, true)
        }

        return ReturnCostAllocation(0L, GoldItemEntity.COST_BASIS_UNKNOWN, false)
    }

    /**
     * استخراج زنجیره فاکتورهای جایگزین از فاکتور فعلی تا فاکتور فروش اصلی (با محافظت در برابر چرخه).
     */
    suspend fun resolveInvoiceReplacementChain(
        startInvoiceNumber: String,
        lookupReplacesInvoiceNumber: suspend (String) -> String,
        maxDepth: Int = 50
    ): List<String> {
        val result = ArrayList<String>()
        val visited = HashSet<String>()
        var current = startInvoiceNumber.trim()
        var steps = 0
        while (current.isNotEmpty() && steps < maxDepth) {
            val key = current.lowercase()
            if (!visited.add(key)) break
            result.add(current)
            val prev = lookupReplacesInvoiceNumber(current).trim()
            if (prev.isEmpty()) break
            current = prev
            steps++
        }
        return result
    }

    /**
     * تخصیص دقیق هزینه تاریخی فروش برای مرجوعی‌های متوالی و فاکتورهای جایگزین،
     * با کسر مرجوعی‌های قبلی همین پارت در کل زنجیره فاکتور و حذف اختلاف گردکردن تجمعی.
     */
    suspend fun allocateCostForReturnWithHistory(
        sourceItem: GoldItemEntity?,
        invoiceNumber: String,
        returnedQuantity: Int,
        returnedNetWeight: Double,
        lookupReplacesInvoiceNumber: suspend (String) -> String,
        lookupSaleEvent: suspend (itemId: Long, invoiceNumber: String) -> com.example.data.db.InventoryPartEventEntity?,
        lookupPriorReturns: suspend (sourceItemId: Long, invoiceNumbers: List<String>) -> List<com.example.data.db.InventoryPartEventEntity>
    ): ReturnCostAllocation {
        if (sourceItem != null && invoiceNumber.isNotBlank()) {
            val chain = resolveInvoiceReplacementChain(invoiceNumber, lookupReplacesInvoiceNumber)
            var rootSaleEvent: com.example.data.db.InventoryPartEventEntity? = null
            for (invNum in chain) {
                val found = lookupSaleEvent(sourceItem.id, invNum)
                if (found != null) {
                    rootSaleEvent = found
                    break
                }
            }
            if (rootSaleEvent != null) {
                if (rootSaleEvent.costBasisStatus == GoldItemEntity.COST_BASIS_UNKNOWN) {
                    return ReturnCostAllocation(0L, GoldItemEntity.COST_BASIS_UNKNOWN, false)
                }
                val isEventKnown = rootSaleEvent.costBasisStatus == GoldItemEntity.COST_BASIS_COMPLETE ||
                    rootSaleEvent.costBasisStatus == GoldItemEntity.COST_BASIS_PARTIAL
                if (isEventKnown) {
                    val priorReturns = lookupPriorReturns(sourceItem.id, chain)
                    val anyPriorUnknown = priorReturns.any { it.costBasisStatus == GoldItemEntity.COST_BASIS_UNKNOWN }
                    if (anyPriorUnknown) {
                        return ReturnCostAllocation(0L, GoldItemEntity.COST_BASIS_UNKNOWN, false)
                    }
                    val origQty = (rootSaleEvent.quantityBefore - rootSaleEvent.quantityAfter).coerceAtLeast(0)
                    val origWeight = (rootSaleEvent.weightBefore - rootSaleEvent.weightAfter).coerceAtLeast(0.0)
                    val origCost = rootSaleEvent.costBasisAllocated.coerceAtLeast(0L)

                    val priorQty = priorReturns.sumOf { (it.quantityAfter - it.quantityBefore).coerceAtLeast(0) }
                    val priorWeight = priorReturns.sumOf { (it.weightAfter - it.weightBefore).coerceAtLeast(0.0) }
                    val priorCost = priorReturns.sumOf { it.costBasisAllocated.coerceAtLeast(0L) }

                    val remainingQty = (origQty - priorQty).coerceAtLeast(0)
                    val remainingWeight = (origWeight - priorWeight).coerceAtLeast(0.0)
                    val remainingCost = (origCost - priorCost).coerceAtLeast(0L)

                    return allocateCostForReturn(
                        sourceItem = sourceItem,
                        returnedQuantity = returnedQuantity,
                        returnedNetWeight = returnedNetWeight,
                        saleEventAllocatedCost = remainingCost,
                        saleEventStatus = rootSaleEvent.costBasisStatus,
                        saleEventQuantity = remainingQty,
                        saleEventWeight = remainingWeight
                    )
                }
            }
        }
        return allocateCostForReturn(
            sourceItem = sourceItem,
            returnedQuantity = returnedQuantity,
            returnedNetWeight = returnedNetWeight
        )
    }

    /**
     * به‌روزرسانی بهای تمام‌شده پس از ویرایش یک پارت.
     * ویرایش‌های غیرمالی (عنوان، بارکد، موقعیت، تصویر، یادداشت، وضعیت فعال، سود/اجرت فروش، شماره انگ)
     * هیچ تغییری در بهای تمام‌شده یا مقادیر اولیه ایجاد نمی‌کنند.
     */
    fun recomputeAfterEdit(existing: GoldItemEntity?, updated: GoldItemEntity): GoldItemEntity {
        if (existing == null) return initializeForNewItem(updated)

        val resolvedAccAfter = resolveAccessoriesAmount(updated)
        val resolvedAccBefore = resolveAccessoriesAmount(existing)
        val netBefore = resolveBatchNetWeight(existing.weight, existing.stoneWeight, existing.netWeight)
        val netAfter = resolveBatchNetWeight(updated.weight, updated.stoneWeight, updated.netWeight)

        val costFieldsChanged =
            existing.purchasePricePerGram != updated.purchasePricePerGram ||
                abs(existing.purchaseWagePercent - updated.purchaseWagePercent) > 1e-6 ||
                existing.purchaseWageAmount != updated.purchaseWageAmount ||
                abs(existing.purchaseTaxPercent - updated.purchaseTaxPercent) > 1e-6 ||
                resolvedAccBefore != resolvedAccAfter ||
                abs(netBefore - netAfter) > 1e-6 ||
                existing.carat != updated.carat ||
                existing.quantity != updated.quantity ||
                !existing.goldType.equals(updated.goldType, ignoreCase = true) ||
                existing.meltingFee != updated.meltingFee ||
                existing.burnedExpense != updated.burnedExpense

        if (!costFieldsChanged) {
            return updated.copy(
                accessoriesAmount = existing.accessoriesAmount,
                initialQuantity = existing.initialQuantity,
                initialNetWeight = existing.initialNetWeight,
                initialCostBasis = existing.initialCostBasis,
                remainingCostBasis = existing.remainingCostBasis,
                costBasisStatus = existing.costBasisStatus
            )
        }

        val breakdown = calculateCostBasis(
            goldType = updated.goldType,
            title = updated.title,
            barcode = updated.barcode,
            carat = updated.carat,
            netWeight = netAfter,
            quantity = updated.quantity,
            purchasePricePerGram = updated.purchasePricePerGram,
            purchaseWagePercent = updated.purchaseWagePercent,
            purchaseWageAmount = updated.purchaseWageAmount,
            purchaseTaxPercent = updated.purchaseTaxPercent,
            accessoriesPerUnitOrBatch = resolvedAccAfter,
            meltingFee = updated.meltingFee,
            burnedExpense = updated.burnedExpense,
            isBatchTotalWeight = true,
            accessoriesIsPerUnit = false
        )

        val isSoldOut = updated.status == GoldItemEntity.STATUS_SOLD || updated.quantity <= 0
        val newRemaining = if (isSoldOut) 0L else breakdown.initialCostBasis

        return updated.copy(
            netWeight = netAfter,
            accessoriesAmount = resolvedAccAfter,
            initialQuantity = if (existing.initialQuantity > 0 && updated.quantity < existing.initialQuantity) {
                existing.initialQuantity
            } else {
                updated.quantity.coerceAtLeast(0)
            },
            initialNetWeight = if (isStandardBankCoin(updated.goldType, updated.title, updated.barcode)) {
                0.0
            } else if (existing.initialNetWeight > 0.0 && netAfter < existing.initialNetWeight - 0.0001) {
                existing.initialNetWeight
            } else {
                netAfter
            },
            initialCostBasis = breakdown.initialCostBasis,
            remainingCostBasis = newRemaining,
            costBasisStatus = breakdown.status
        )
    }

    /**
     * تقسیم دقیق بهای تمام‌شده بوته ذوب بین شمش‌های/قطعات خروجی بدون هیچ اختلاف گردکردن.
     */
    fun allocateMeltSplitCosts(
        totalCostBasis: Long,
        outputWeights750: List<Double>,
        isKnown: Boolean
    ): List<Long> {
        if (outputWeights750.isEmpty()) return emptyList()
        if (!isKnown || totalCostBasis <= 0L) return List(outputWeights750.size) { 0L }
        val totalWeight = outputWeights750.sumOf { if (it.isFinite() && it > 0.0) it else 0.0 }
        if (totalWeight <= 0.0) return List(outputWeights750.size) { 0L }

        val totalBd = BigDecimal.valueOf(totalCostBasis)
        val totalWeightBd = BigDecimal.valueOf(totalWeight)
        val result = ArrayList<Long>(outputWeights750.size)
        var allocatedSoFar = 0L

        for (i in outputWeights750.indices) {
            if (i == outputWeights750.lastIndex) {
                result.add((totalCostBasis - allocatedSoFar).coerceAtLeast(0L))
            } else {
                val w = if (outputWeights750[i].isFinite() && outputWeights750[i] > 0.0) outputWeights750[i] else 0.0
                val share = safeBdToLong(
                    totalBd.multiply(BigDecimal.valueOf(w))
                        .divide(totalWeightBd, 12, RoundingMode.HALF_UP)
                ).coerceIn(0L, (totalCostBasis - allocatedSoFar).coerceAtLeast(0L))
                result.add(share)
                allocatedSoFar += share
            }
        }
        return result
    }

    private fun safeBdToLong(value: BigDecimal): Long {
        if (value <= BigDecimal.ZERO) return 0L
        val rounded = value.setScale(0, RoundingMode.HALF_UP)
        if (rounded > LONG_MAX_BD) return Long.MAX_VALUE
        return rounded.toLong()
    }
}
