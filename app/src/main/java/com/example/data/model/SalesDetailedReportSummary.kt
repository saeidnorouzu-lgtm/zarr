package com.example.data.model

import com.example.data.db.CustomerCreditEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.util.CustomerCreditCalculator
import com.example.data.util.MoneyMath
import java.math.BigDecimal

data class CoinStat(
    val name: String,
    val count: Int,
    val weightGrams: Double = 0.0
)

data class SalesDetailedReportSummary(
    val totalCount: Int,
    val totalSales: Long,
    val totalPaid: Long,
    val totalDebt: Long,
    val totalWage: Long,
    val totalProfit: Long,
    val totalTax: Long,
    val totalAccessories: Long,
    val totalDiscount: Long,
    val includeWageInProfit: Boolean,
    val netOperatingProfit: Long,

    // تفکیک اوزان طلا بر اساس نوع (گرم)
    val gold18kWeight: Double,
    val goldMeltedWeight: Double,
    val goldNoWageWeight: Double,
    val otherGoldWeight: Double,
    val otherGoldTitle: String,
    val totalPureGoldWeight: Double, // مجموع اوزان فقط طلا (بدون سکه)
    val totalNetWeightAll: Double,   // مجموع کل وزن تمام اقلام

    // تفکیک مسکوکات بر اساس نوع و تعداد
    val coinsList: List<CoinStat>,
    val totalCoinsCount: Int,

    // تفکیک دریافتی نقدی/کارتخوان واقعی در برابر اعتبار خرید اعمال‌شده و عودت مازاد (تومان صحیح)
    val totalCreditApplied: Long = 0L,
    val totalCashCollected: Long = 0L,
    val totalCreditSurplusRefunded: Long = 0L,
    val directCreditCashRefundTotal: Long = 0L,

    // اقلام ثبت آزاد (بدون بارکد) محاسبه‌شده در گزارش با شرح عنوان و توضیح
    val unbarcodedItems: List<UnbarcodedReportItem> = emptyList(),
    val unbarcodedItemsCount: Int = 0,
    val unbarcodedNetWeightTotal: Double = 0.0,
    val unbarcodedCoinsCountTotal: Int = 0,
    val unbarcodedSalesTotal: Long = 0L,
    val unbarcodedProfitTotal: Long = 0L,
    val unbarcodedWageTotal: Long = 0L
) {
    companion object {
        fun calculate(
            invoices: List<SalesInvoiceEntity>,
            includeWageInProfit: Boolean = true,
            directClosedCredits: List<CustomerCreditEntity> = emptyList()
        ): SalesDetailedReportSummary {
            var totalCount = 0
            var totalSales = 0L
            var totalPaid = 0L
            var totalDebt = 0L
            var totalWage = 0L
            var totalProfit = 0L
            var totalTax = 0L
            var totalAccessories = 0L
            var totalDiscount = 0L
            var totalNetWeightAllBd = BigDecimal.ZERO

            var totalCreditApplied = 0L
            var totalCashCollected = 0L
            var totalCreditSurplusRefunded = 0L

            var w18kBd = BigDecimal.ZERO
            var wMeltedBd = BigDecimal.ZERO
            var wNoWageBd = BigDecimal.ZERO
            var wOtherBd = BigDecimal.ZERO
            val otherCarats = linkedSetOf<Int>()

            var countEmami = 0
            var weightEmamiBd = BigDecimal.ZERO

            var countBahar = 0
            var weightBaharBd = BigDecimal.ZERO

            var countHalf = 0
            var weightHalfBd = BigDecimal.ZERO

            var countQuarter = 0
            var weightQuarterBd = BigDecimal.ZERO

            var countGram = 0
            var weightGramBd = BigDecimal.ZERO

            var countParsian = 0
            var weightParsianBd = BigDecimal.ZERO

            var countOtherCoins = 0
            var weightOtherCoinsBd = BigDecimal.ZERO

            val unbarcodedList = mutableListOf<UnbarcodedReportItem>()

            fun accumulateItemWeightAndCoin(item: InvoiceGoldItem) {
                val isCoin = item.goldType == GoldType.COIN
                val wBd = MoneyMath.bd(item.netWeight)
                if (isCoin) {
                    val c = item.count.coerceAtLeast(1)
                    when (item.resolvedCoinType()) {
                        CoinType.EMAMI -> {
                            countEmami += c
                            weightEmamiBd = weightEmamiBd.add(wBd)
                        }
                        CoinType.BAHAR_AZADI -> {
                            countBahar += c
                            weightBaharBd = weightBaharBd.add(wBd)
                        }
                        CoinType.HALF_COIN -> {
                            countHalf += c
                            weightHalfBd = weightHalfBd.add(wBd)
                        }
                        CoinType.QUARTER_COIN -> {
                            countQuarter += c
                            weightQuarterBd = weightQuarterBd.add(wBd)
                        }
                        CoinType.GRAM_COIN -> {
                            countGram += c
                            weightGramBd = weightGramBd.add(wBd)
                        }
                        CoinType.PARSIAN -> {
                            countParsian += c
                            weightParsianBd = weightParsianBd.add(wBd)
                        }
                        null -> {
                            countOtherCoins += c
                            weightOtherCoinsBd = weightOtherCoinsBd.add(wBd)
                        }
                    }
                } else {
                    val isMelted = item.goldType == GoldType.GOLD_MELTED || item.goldType == GoldType.GOLD_INGOT || (item.goldType != GoldType.GOLD_24K && item.title.contains("آبشده"))
                    val isNoWage = item.goldType == GoldType.GOLD_NO_WAGE || item.title.contains("بدون اجرت") || item.title.contains("مستعمل")

                    when {
                        isMelted -> wMeltedBd = wMeltedBd.add(wBd)
                        isNoWage -> wNoWageBd = wNoWageBd.add(wBd)
                        item.goldType == GoldType.GOLD_18K || item.carat == 750 || item.title.contains("۱۸") -> w18kBd = w18kBd.add(wBd)
                        else -> {
                            wOtherBd = wOtherBd.add(wBd)
                            if (item.carat > 0 && item.carat != 750) {
                                otherCarats.add(item.carat)
                            }
                        }
                    }
                }
            }

            fun collectUnbarcodedIfApplicable(inv: SalesInvoiceEntity, item: InvoiceGoldItem) {
                if (item.barcode.isBlank()) {
                    val isStdCoin = item.isStandardCoinItem()
                    unbarcodedList.add(
                        UnbarcodedReportItem(
                            invoiceNumber = inv.invoiceNumber,
                            dateShamsi = inv.dateShamsi,
                            customerName = inv.customerName.ifBlank { "مشتری محترم" },
                            title = item.title.ifBlank { inv.itemTitle.ifBlank { "طلا" } },
                            description = item.buildUnbarcodedDescription(inv.notes),
                            goldType = item.goldType,
                            carat = item.carat,
                            netWeight = if (isStdCoin) 0.0 else item.netWeight,
                            count = item.count.coerceAtLeast(1),
                            isStandardCoin = isStdCoin,
                            rawGoldValue = item.computeRawGoldValue(),
                            wageAmount = item.wageAmount,
                            profitAmount = item.profitAmount,
                            taxAmount = item.taxAmount,
                            finalPrice = item.finalPrice,
                            isVoided = false
                        )
                    )
                }
            }

            for (inv in invoices) {
                if (inv.invoiceType == "BUY") continue

                val multiItems = InvoiceGoldItem.listFromJson(inv.itemsJson)
                val returnedItems = if (inv.returnedItemsJson.isNotBlank()) {
                    InvoiceGoldItem.listFromJson(inv.returnedItemsJson)
                } else emptyList()

                if (inv.isVoided && inv.replacedByInvoiceNumber.isNotBlank()) continue

                if (inv.isVoided || returnedItems.isNotEmpty()) {
                    if (multiItems.isEmpty() || returnedItems.isEmpty()) {
                        if (inv.isVoided) {
                            if (inv.creditRefundToCustomerAmount > 0L) {
                                totalCreditSurplusRefunded += inv.creditRefundToCustomerAmount
                            }
                            continue
                        }
                    } else {
                        val returnedIndices = InvoiceGoldItem.computeReturnedRowIndices(multiItems, returnedItems)
                        val activeItems = if (returnedIndices.isEmpty()) {
                            emptyList()
                        } else {
                            InvoiceGoldItem.computeRemainingItemsAfterReturn(multiItems, returnedItems)
                        }
                        if (activeItems.isEmpty()) {
                            if (inv.isVoided) {
                                if (inv.creditRefundToCustomerAmount > 0L) {
                                    totalCreditSurplusRefunded += inv.creditRefundToCustomerAmount
                                }
                                continue
                            }
                        } else {
                            totalCount++
                            val activeRev = activeItems.sumOf { it.finalPrice }
                            val activePaid = if (inv.isSettled) activeRev else minOf(inv.paidAmount, activeRev).coerceAtLeast(0L)
                            val activeDebt = (activeRev - activePaid).coerceAtLeast(0L)
                            totalSales += activeRev
                            totalPaid += activePaid
                            totalDebt += activeDebt
                            totalWage += activeItems.sumOf { it.wageAmount }
                            totalProfit += activeItems.sumOf { it.profitAmount }
                            totalTax += activeItems.sumOf { it.taxAmount }
                            totalAccessories += activeItems.sumOf { it.accessoriesPrice }
                            totalDiscount += activeItems.sumOf { it.discountAmount }
                            activeItems.filterNot { it.isStandardCoinItem() }.forEach {
                                totalNetWeightAllBd = totalNetWeightAllBd.add(MoneyMath.bd(it.netWeight))
                            }

                            val parsedReceipt = RefundReceipt.fromJson(inv.refundReceiptJson)
                            val creditOnActive = CustomerCreditCalculator.resolveCreditOnActivePartialReturn(
                                inv = inv,
                                activePaid = activePaid,
                                receipt = parsedReceipt
                            )
                            totalCreditApplied += creditOnActive
                            totalCashCollected += (activePaid - creditOnActive).coerceAtLeast(0L)
                            totalCreditSurplusRefunded += inv.creditRefundToCustomerAmount

                            activeItems.forEach { item ->
                                accumulateItemWeightAndCoin(item)
                                collectUnbarcodedIfApplicable(inv, item)
                            }
                            continue
                        }
                    }
                }

                // فاکتور فعال کامل
                totalCount++
                totalSales += inv.finalPrice
                totalPaid += inv.paidAmount
                totalDebt += inv.remainingAmount
                totalWage += inv.wageAmount
                totalProfit += inv.profitAmount
                totalTax += inv.taxAmount
                totalAccessories += inv.accessoriesPrice
                totalDiscount += inv.discountAmount

                val creditOnInv = inv.appliedCreditAmount.coerceAtMost(inv.paidAmount.coerceAtLeast(0L))
                totalCreditApplied += creditOnInv
                totalCashCollected += (inv.paidAmount - creditOnInv).coerceAtLeast(0L)
                totalCreditSurplusRefunded += inv.creditRefundToCustomerAmount

                if (multiItems.isNotEmpty()) {
                    multiItems.filterNot { it.isStandardCoinItem() }.forEach {
                        totalNetWeightAllBd = totalNetWeightAllBd.add(MoneyMath.bd(it.netWeight))
                    }
                    multiItems.forEach { item ->
                        accumulateItemWeightAndCoin(item)
                        collectUnbarcodedIfApplicable(inv, item)
                    }
                } else {
                    val parsedType = InvoiceGoldItem.parseGoldType(inv.goldType, inv.itemTitle)
                    val isLegacyStdCoin = parsedType == GoldType.COIN && inv.netGoldWeight <= 0.0001 && !inv.itemTitle.contains("پارسیان")
                    val legacyItem = InvoiceGoldItem(
                        id = "legacy_${inv.invoiceNumber}",
                        rowIndex = 0,
                        title = inv.itemTitle.ifBlank { "طلا" },
                        barcode = "",
                        goldType = parsedType,
                        carat = inv.carat,
                        grossWeight = inv.grossWeight,
                        stoneDeduction = inv.stoneDeductionWeight,
                        netWeight = inv.netGoldWeight,
                        pricePerGram = inv.pricePerGram,
                        mesghalPrice = inv.mesghalPrice,
                        wagePercent = inv.wagePercent,
                        wageAmount = inv.wageAmount,
                        profitPercent = inv.profitPercent,
                        profitAmount = inv.profitAmount,
                        taxPercent = inv.taxPercent,
                        taxAmount = inv.taxAmount,
                        accessoriesPrice = inv.accessoriesPrice,
                        discountAmount = inv.discountAmount,
                        finalPrice = inv.finalPrice,
                        count = if (isLegacyStdCoin) inv.grossWeight.toInt().coerceAtLeast(1) else 1,
                        description = inv.notes
                    )
                    if (!isLegacyStdCoin) {
                        totalNetWeightAllBd = totalNetWeightAllBd.add(MoneyMath.bd(inv.netGoldWeight))
                    }
                    accumulateItemWeightAndCoin(legacyItem)
                    collectUnbarcodedIfApplicable(inv, legacyItem)
                }
            }

            val netOperatingProfit = if (includeWageInProfit) {
                totalProfit + totalWage + totalAccessories - totalDiscount
            } else {
                totalProfit + totalAccessories - totalDiscount
            }

            val coins = mutableListOf<CoinStat>()
            if (countEmami > 0) coins.add(CoinStat("سکه امامی", countEmami, MoneyMath.roundWeight(weightEmamiBd)))
            if (countBahar > 0) coins.add(CoinStat("سکه بهار آزادی", countBahar, MoneyMath.roundWeight(weightBaharBd)))
            if (countHalf > 0) coins.add(CoinStat("نیم سکه", countHalf, MoneyMath.roundWeight(weightHalfBd)))
            if (countQuarter > 0) coins.add(CoinStat("ربع سکه", countQuarter, MoneyMath.roundWeight(weightQuarterBd)))
            if (countGram > 0) coins.add(CoinStat("سکه گرمی", countGram, MoneyMath.roundWeight(weightGramBd)))
            if (countParsian > 0) coins.add(CoinStat("سکه پارسیان", countParsian, MoneyMath.roundWeight(weightParsianBd)))
            if (countOtherCoins > 0) coins.add(CoinStat("سایر سکه‌ها", countOtherCoins, MoneyMath.roundWeight(weightOtherCoinsBd)))

            val totalCoinsCount = coins.sumOf { it.count }
            val totalPureGoldWeightBd = w18kBd.add(wMeltedBd).add(wNoWageBd).add(wOtherBd)
            val otherTitle = when {
                otherCarats.size == 1 -> "طلای ${otherCarats.first()} عیار"
                otherCarats.size > 1 -> "سایر عیارها (${otherCarats.joinToString("، ")})"
                else -> "سایر اوزان طلا"
            }

            val directCreditCashRefundTotal = directClosedCredits
                .filter { CustomerCreditCalculator.isDirectCashClosedCredit(it) }
                .sumOf { it.netDifferenceAmount.coerceAtLeast(0L) }

            return SalesDetailedReportSummary(
                totalCount = totalCount,
                totalSales = totalSales,
                totalPaid = totalPaid,
                totalDebt = totalDebt,
                totalWage = totalWage,
                totalProfit = totalProfit,
                totalTax = totalTax,
                totalAccessories = totalAccessories,
                totalDiscount = totalDiscount,
                includeWageInProfit = includeWageInProfit,
                netOperatingProfit = netOperatingProfit,
                gold18kWeight = MoneyMath.roundWeight(w18kBd),
                goldMeltedWeight = MoneyMath.roundWeight(wMeltedBd),
                goldNoWageWeight = MoneyMath.roundWeight(wNoWageBd),
                otherGoldWeight = MoneyMath.roundWeight(wOtherBd),
                otherGoldTitle = otherTitle,
                totalPureGoldWeight = MoneyMath.roundWeight(totalPureGoldWeightBd),
                totalNetWeightAll = MoneyMath.roundWeight(totalNetWeightAllBd),
                coinsList = coins,
                totalCoinsCount = totalCoinsCount,
                totalCreditApplied = totalCreditApplied,
                totalCashCollected = totalCashCollected,
                totalCreditSurplusRefunded = totalCreditSurplusRefunded,
                directCreditCashRefundTotal = directCreditCashRefundTotal,
                unbarcodedItems = unbarcodedList,
                unbarcodedItemsCount = unbarcodedList.size,
                unbarcodedNetWeightTotal = MoneyMath.sumWeights(unbarcodedList.filterNot { it.isStandardCoin }.map { it.netWeight }),
                unbarcodedCoinsCountTotal = unbarcodedList.filter { it.isStandardCoin }.sumOf { it.count },
                unbarcodedSalesTotal = unbarcodedList.sumOf { it.finalPrice },
                unbarcodedProfitTotal = unbarcodedList.sumOf { it.profitAmount },
                unbarcodedWageTotal = unbarcodedList.sumOf { it.wageAmount }
            )
        }
    }
}
