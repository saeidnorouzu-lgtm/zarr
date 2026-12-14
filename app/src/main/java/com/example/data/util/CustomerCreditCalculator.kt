package com.example.data.util

import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.CoinType
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.MarketItem
import com.example.data.model.RefundReceipt
import com.example.ui.components.PersianFormatters
import java.math.BigDecimal
import kotlin.math.abs

/**
 * نوع رویداد در دفترچه دریافتی‌ها و پرداختی‌های مشتری
 */
enum class CustomerLedgerEntryType {
    INVOICE_RECEIPT,          // دریافت از مشتری بابت فاکتور فروش
    CREDIT_REGISTERED,        // ثبت اعتبار خرید از مرجوعی فاکتور
    CREDIT_SURPLUS_REFUND,    // عودت مازاد اعتبار به مشتری هنگام بستن حساب
    VOID_CASH_REFUND,         // عودت وجه نقد/بانکی بابت مرجوعی فاکتور
    STORE_BUY_FROM_CUSTOMER   // پرداخت فروشگاه بابت خرید طلا از مشتری
}

/**
 * ردیف رخداد مالی در پرونده اختصاصی مشتری (دریافتی‌ها، پرداختی‌ها و اعتبارها)
 */
data class CustomerLedgerEntry(
    val id: String,
    val type: CustomerLedgerEntryType,
    val timestamp: Long,
    val dateShamsi: String,
    val invoiceNumber: String,
    val title: String,
    val subtitle: String,
    val primaryAmount: Long,
    val secondaryAmount: Long = 0L,
    val remainingDebtAmount: Long = 0L,
    val methodLabel: String = "",
    val accountOrNotes: String = ""
)

/**
 * خلاصه جامع پرونده مالی و اعتبار خرید یک مشتری در دفترچه مشتریان
 */
data class CustomerFinancialDossier(
    val customer: CustomerEntity,
    val allCredits: List<CustomerCreditEntity>,
    val activeCredits: List<CustomerCreditEntity>,
    val consumedCredits: List<CustomerCreditEntity>,
    val activeCreditCount: Int,
    val activeCreditTotalNetWeight: Double,
    val activeCreditOriginalTotal: Long,
    val activeCreditRevaluedTotal: Long,
    val activeGoldCreditRevaluedTotal: Long = 0L,
    val activeFixedTomanTotal: Long = 0L,
    val today18kMarketPriceUsed: Long,
    val customerInvoices: List<SalesInvoiceEntity>,
    val activeSellInvoicesCount: Int,
    val totalActiveSalesAmount: Long,
    val totalReceivedCashOnSales: Long,
    val totalCreditAppliedOnSales: Long,
    val totalCustomerDebtRemaining: Long,
    val totalVoidCashRefunds: Long,
    val totalCreditSurplusRefunded: Long,
    val totalStoreBuyPaid: Long,
    val totalStorePayoutToCustomer: Long,
    val ledgerEntries: List<CustomerLedgerEntry>,
    val storeBuyInvoicesCount: Int = 0
)

/**
 * نتیجه ارزیابی مجدد هر ردیف از اعتبار خرید مشتری بر اساس نرخ روز لحظه صدور فاکتور جدید
 */
data class RevaluedCreditItem(
    val originalItem: InvoiceGoldItem,
    val unitPriceUsed: Long,
    val rawGoldValue: Long,
    val wageAmount: Long,
    val profitAmount: Long,
    val taxAmount: Long,
    val revaluedFinalPrice: Long,
    val isStandardCoin: Boolean
)

/**
 * نتیجه کل ارزیابی روز اعتبار خرید مشتری
 */
data class CreditRevaluationResult(
    val itemBreakdowns: List<RevaluedCreditItem>,
    val totalRevaluedAmount: Long,
    val totalOriginalAmount: Long,
    val totalNetWeight: Double,
    val hasStandardCoin: Boolean
)

/**
 * موتور محاسبه دقیق ارزش روزِ اقلام مرجوعی ثبت‌شده در اعتبار خرید مشتری
 * با استفاده از BigDecimal و سیاست یکپارچه MoneyMath (تومان صحیح)
 */
object CustomerCreditCalculator {

    fun isStandardNonParsianCoin(item: InvoiceGoldItem): Boolean {
        val resolvedCoin = item.resolvedCoinType()
        if (resolvedCoin != null) {
            return item.goldType == GoldType.COIN && resolvedCoin != CoinType.PARSIAN
        }
        val isParsian = item.title.contains("پارسیان") ||
            (item.goldType == GoldType.COIN && item.carat == 750)
        return item.goldType == GoldType.COIN && !isParsian
    }

    fun resolveCoinSymbolKey(item: InvoiceGoldItem): String? {
        return item.resolvedCoinType()?.symbolKey?.takeIf { it.isNotBlank() }
    }

    fun resolveCoinTodayPrice(
        item: InvoiceGoldItem,
        marketItems: List<MarketItem>,
        coinUnitPriceOverrides: Map<String, Long> = emptyMap()
    ): Long {
        (coinUnitPriceOverrides[item.id] ?: coinUnitPriceOverrides[item.title])
            ?.takeIf { it > 0L }
            ?.let { return it }
        val resolvedCoin = item.resolvedCoinType()
        if (resolvedCoin != null) {
            val marketPrice = CoinType.findMarketItem(resolvedCoin, marketItems)?.price
            if (marketPrice != null && marketPrice > 0.0) {
                return MoneyMath.tomanFromDoubleOrZero(marketPrice)
            }
        }
        return item.pricePerGram.coerceAtLeast(0L)
    }

    /**
     * استخراج نرخ پایه هر گرم طلای ۱۸ عیار (۷۵۰) از یک قلم غیرسکه.
     */
    internal fun resolveItemBase18kPrice(item: InvoiceGoldItem): Long {
        val stored = item.pricePerGram.coerceAtLeast(0L)
        if (stored <= 0L) return 0L
        val carat = item.carat.coerceAtLeast(1)
        if (carat == MoneyMath.CARAT_STANDARD) return stored
        val weight = (
            if (item.netWeight > 0.0) item.netWeight
            else MoneyMath.subtractWeights(item.grossWeight, item.stoneDeduction)
        ).coerceAtLeast(0.0)
        if (weight > 0.0001 && item.finalPrice > 0L) {
            val impliedRaw = (
                item.finalPrice - item.accessoriesPrice + item.discountAmount -
                    item.wageAmount - item.profitAmount - item.taxAmount
            ).coerceAtLeast(0L)
            if (impliedRaw > 0L) {
                val rawIfBase18k = MoneyMath.rawGoldValueToman(stored, weight, carat)
                val rawIfPreScaled = MoneyMath.multiplyQtyByUnitPrice(weight, stored)
                if (abs(rawIfPreScaled - impliedRaw) < abs(rawIfBase18k - impliedRaw)) {
                    return MoneyMath.base18kFromCaratRate(stored, carat)
                }
            }
        }
        return stored
    }

    fun resolveToday18kPrice(
        marketItems: List<MarketItem>,
        fallbackInvoiceItems: List<InvoiceGoldItem> = emptyList(),
        calculatorGoldPriceInput: String = "",
        isCalculatorCoinMode: Boolean = false
    ): Long {
        val market18k = marketItems.find { it.symbolKey == "gold18" || it.id == "gold18" }?.price
        if (market18k != null && market18k > 0.0) return MoneyMath.tomanFromDoubleOrZero(market18k)

        val item18k = fallbackInvoiceItems.firstOrNull {
            !isStandardNonParsianCoin(it) && it.pricePerGram > 0L
        }?.let { item ->
            resolveItemBase18kPrice(item)
        }
        if (item18k != null && item18k > 0L) return item18k

        if (!isCalculatorCoinMode) {
            val calcPrice = MoneyMath.parseToman(calculatorGoldPriceInput)
            if (calcPrice > 0L) return calcPrice
        }
        return 0L
    }

    fun revalueCreditItems(
        items: List<InvoiceGoldItem>,
        today18kPrice: Long,
        marketItems: List<MarketItem> = emptyList(),
        coinUnitPriceOverrides: Map<String, Long> = emptyMap()
    ): CreditRevaluationResult {
        val breakdowns = mutableListOf<RevaluedCreditItem>()
        var hasCoin = false

        for (item in items) {
            val standardCoin = isStandardNonParsianCoin(item)
            if (standardCoin) {
                hasCoin = true
                val coinUnitPrice = resolveCoinTodayPrice(item, marketItems, coinUnitPriceOverrides)
                val count = item.count.coerceAtLeast(1)
                val rawGold = MoneyMath.coinRawValueToman(coinUnitPrice, count)
                val profit = MoneyMath.percentOf(rawGold, item.profitPercent)
                val tax = MoneyMath.percentOf(profit, item.taxPercent)
                val finalRevalued = (rawGold + profit + tax + item.accessoriesPrice - item.discountAmount)
                    .coerceAtLeast(0L)

                breakdowns.add(
                    RevaluedCreditItem(
                        originalItem = item,
                        unitPriceUsed = coinUnitPrice,
                        rawGoldValue = rawGold,
                        wageAmount = 0L,
                        profitAmount = profit,
                        taxAmount = tax,
                        revaluedFinalPrice = finalRevalued,
                        isStandardCoin = true
                    )
                )
            } else {
                val effectiveWeight = (
                    if (item.netWeight > 0.0) item.netWeight
                    else MoneyMath.subtractWeights(item.grossWeight, item.stoneDeduction)
                ).coerceAtLeast(0.0)
                val effectiveCarat = item.carat.coerceAtLeast(1)
                val effectiveBase18k = if (today18kPrice > 0L) {
                    today18kPrice
                } else {
                    resolveItemBase18kPrice(item)
                }
                val unitRateForCarat = MoneyMath.rateForCarat(effectiveBase18k, effectiveCarat)

                val isParsian = item.title.contains("پارسیان") ||
                    (item.goldType == GoldType.COIN && item.carat == 750)
                val rawGold = MoneyMath.rawGoldValueToman(effectiveBase18k, effectiveWeight, effectiveCarat)

                val wage: Long
                val profit: Long
                val tax: Long
                when {
                    isParsian -> {
                        wage = 0L
                        profit = MoneyMath.percentOf(rawGold, item.profitPercent)
                        tax = MoneyMath.percentOf(profit, item.taxPercent)
                    }
                    item.goldType == GoldType.GOLD_NO_WAGE -> {
                        wage = 0L
                        profit = MoneyMath.percentOf(rawGold, item.profitPercent)
                        tax = 0L
                    }
                    item.goldType == GoldType.GOLD_MELTED || item.goldType == GoldType.GOLD_INGOT -> {
                        wage = if (item.wagePercent > 0.0) MoneyMath.percentOf(rawGold, item.wagePercent) else 0L
                        profit = if (wage > 0L) {
                            MoneyMath.percentOf(rawGold + wage, item.profitPercent)
                        } else {
                            MoneyMath.percentOf(rawGold, item.profitPercent)
                        }
                        tax = if (item.taxPercent > 0.0) MoneyMath.percentOf(profit + wage, item.taxPercent) else 0L
                    }
                    else -> {
                        wage = if (item.wagePercent > 0.0) {
                            MoneyMath.percentOf(rawGold, item.wagePercent)
                        } else {
                            item.wageAmount.coerceAtLeast(0L)
                        }
                        profit = MoneyMath.percentOf(rawGold + wage, item.profitPercent)
                        tax = MoneyMath.percentOf(profit + wage, item.taxPercent)
                    }
                }

                val finalRevalued = (rawGold + wage + profit + tax + item.accessoriesPrice - item.discountAmount)
                    .coerceAtLeast(0L)

                breakdowns.add(
                    RevaluedCreditItem(
                        originalItem = item,
                        unitPriceUsed = unitRateForCarat,
                        rawGoldValue = rawGold,
                        wageAmount = wage,
                        profitAmount = profit,
                        taxAmount = tax,
                        revaluedFinalPrice = finalRevalued,
                        isStandardCoin = false
                    )
                )
            }
        }

        val totalRevalued = breakdowns.sumOf { it.revaluedFinalPrice }
        val totalOriginal = items.sumOf { it.finalPrice }
        val totalNetWeight = MoneyMath.sumWeights(
            items.map {
                if (it.netWeight > 0.0) it.netWeight else MoneyMath.subtractWeights(it.grossWeight, it.stoneDeduction)
            }
        )

        return CreditRevaluationResult(
            itemBreakdowns = breakdowns,
            totalRevaluedAmount = totalRevalued,
            totalOriginalAmount = totalOriginal,
            totalNetWeight = totalNetWeight,
            hasStandardCoin = hasCoin
        )
    }

    fun matchesCustomer(
        creditPhone: String,
        creditName: String,
        inputPhone: String,
        inputName: String
    ): Boolean {
        val normCreditPhone = PersianFormatters.normalizeToEnglishDigits(creditPhone).trim()
        val normInputPhone = PersianFormatters.normalizeToEnglishDigits(inputPhone).trim()
        if (normInputPhone.isNotBlank() && normCreditPhone.isNotBlank()) {
            return normInputPhone == normCreditPhone
        }
        val cleanCreditName = creditName.trim()
        val cleanInputName = inputName.trim()
        return cleanInputName.isNotBlank() &&
            cleanCreditName.isNotBlank() &&
            cleanInputName.equals(cleanCreditName, ignoreCase = true)
    }

    fun creditBelongsToCustomer(
        credit: CustomerCreditEntity,
        customer: CustomerEntity
    ): Boolean {
        if (credit.customerId > 0L) {
            return customer.id > 0L && credit.customerId == customer.id
        }
        return matchesCustomer(
            creditPhone = credit.customerPhone,
            creditName = credit.customerName,
            inputPhone = customer.phone,
            inputName = customer.name
        )
    }

    fun invoiceBelongsToCustomer(
        invoice: SalesInvoiceEntity,
        customer: CustomerEntity
    ): Boolean {
        if (invoice.customerId > 0L) {
            return customer.id > 0L && invoice.customerId == customer.id
        }
        return matchesCustomer(
            creditPhone = invoice.customerPhone,
            creditName = invoice.customerName,
            inputPhone = customer.phone,
            inputName = customer.name
        )
    }

    fun isCreditCurrentlyActive(credit: CustomerCreditEntity): Boolean {
        if (credit.status != CustomerCreditEntity.STATUS_ACTIVE) return false
        return if (isFixedTomanCredit(credit)) {
            creditRemainingAmount(credit) > 0L
        } else {
            true
        }
    }

    fun creditSettlementMethodLabel(method: String): String {
        return when (method) {
            "CASH" -> "عودت نقدی"
            "BANK_TRANSFER" -> "واریز / کارت به کارت"
            "CARD_TO_CARD" -> "کارت به کارت"
            "GOLD_DELIVERY" -> "تحویل طلا"
            "MANUAL_CLOSE" -> "بستن توافقی / بدون وجه"
            else -> paymentMethodLabel(method)
        }
    }

    private fun paymentMethodLabel(method: String): String {
        return when (method) {
            "CASH" -> "نقدی"
            "POS" -> "کارتخوان"
            "DEPOSIT" -> "واریز به حساب"
            "CARD_TO_CARD" -> "کارت به کارت"
            "BANK_TRANSFER" -> "واریز بانکی"
            "GOLD_DELIVERY" -> "تحویل طلا"
            "MANUAL_CLOSE" -> "بستن توافقی"
            "THIRD_PARTY" -> "واریز شخص ثالث"
            "COMBINED" -> "ترکیبی (نقدی و واریزی)"
            "INSTALLMENT" -> "اقساطی"
            "STORE_CREDIT" -> "تسویه کامل با اعتبار خرید"
            else -> method.ifBlank { "نامشخص" }
        }
    }

    fun isFixedTomanCredit(credit: CustomerCreditEntity): Boolean {
        return credit.creditKind == CustomerCreditEntity.KIND_FIXED_TOMAN
    }

    fun creditOriginLabel(credit: CustomerCreditEntity): String {
        return when (credit.originType) {
            CustomerCreditEntity.ORIGIN_MANUAL_PRIOR_BALANCE -> "انتقال مانده از حساب قبلی"
            CustomerCreditEntity.ORIGIN_MANUAL_DEPOSIT -> {
                if (credit.manualPaymentMethod.isNotBlank()) {
                    "بیعانه / وجه دریافتی (${paymentMethodLabel(credit.manualPaymentMethod)})"
                } else {
                    "دریافت بیعانه یا وجه از مشتری"
                }
            }
            CustomerCreditEntity.ORIGIN_MANUAL_GOLD_CREDIT -> "ثبت دستی اعتبار طلایی"
            CustomerCreditEntity.ORIGIN_GOLD_SURPLUS -> "مازاد تبدیل اعتبار طلایی"
            else -> "مرجوعی فاکتور"
        }
    }

    fun creditRemainingAmount(credit: CustomerCreditEntity): Long {
        return if (isFixedTomanCredit(credit)) {
            (credit.originalAmount - credit.usedAmount).coerceAtLeast(0L)
        } else {
            credit.originalAmount.coerceAtLeast(0L)
        }
    }

    fun buildManualGoldItem(
        title: String,
        goldType: GoldType,
        carat: Int,
        grossWeight: Double,
        stoneDeduction: Double,
        wagePercent: Double,
        profitPercent: Double,
        taxPercent: Double,
        accessoriesPrice: Long,
        discountAmount: Long = 0L,
        base18kPrice: Long,
        count: Int = 1,
        coinTypeKey: String = ""
    ): InvoiceGoldItem {
        val safeCount = count.coerceAtLeast(1)
        val unitGross = grossWeight.coerceAtLeast(0.0)
        val safeCarat = carat.coerceAtLeast(1)
        val resolvedCoin = if (goldType == GoldType.COIN) {
            CoinType.resolve(coinTypeKey = coinTypeKey, title = title, carat = safeCarat)
        } else null
        val isParsian = resolvedCoin == CoinType.PARSIAN ||
            title.contains("پارسیان") ||
            (goldType == GoldType.COIN && safeCarat == 750)
        val isStandardCoin = goldType == GoldType.COIN && !isParsian
        val isIngot = goldType == GoldType.GOLD_INGOT || (goldType == GoldType.GOLD_MELTED && title.contains("شمش"))

        val safeGross = if (isStandardCoin || isParsian || isIngot) {
            MoneyMath.multiplyWeight(unitGross, MoneyMath.bd(safeCount))
        } else {
            MoneyMath.roundWeight(unitGross)
        }
        val safeStone = if (isStandardCoin || isParsian || goldType == GoldType.GOLD_MELTED || goldType == GoldType.GOLD_INGOT) {
            0.0
        } else {
            MoneyMath.roundWeight(stoneDeduction.coerceAtLeast(0.0).coerceAtMost(safeGross))
        }
        val netWeight = MoneyMath.subtractWeights(safeGross, safeStone)

        val safeBase = base18kPrice.coerceAtLeast(0L)
        val safeProfitPct = MoneyMath.roundPercent(profitPercent.coerceAtLeast(0.0))
        val safeAcc = if (isStandardCoin || isParsian || goldType == GoldType.GOLD_MELTED || goldType == GoldType.GOLD_INGOT) 0L else accessoriesPrice.coerceAtLeast(0L)
        val safeDiscount = discountAmount.coerceAtLeast(0L)

        val unitPriceToStore: Long
        val rawGold: Long
        val safeWagePct: Double
        val safeTaxPct: Double
        val wage: Long
        val profit: Long
        val tax: Long

        if (isStandardCoin) {
            unitPriceToStore = safeBase
            rawGold = MoneyMath.coinRawValueToman(unitPriceToStore, safeCount)
            safeWagePct = 0.0
            safeTaxPct = 0.0
            wage = 0L
            profit = MoneyMath.percentOf(rawGold, safeProfitPct)
            tax = 0L
        } else {
            unitPriceToStore = safeBase
            rawGold = MoneyMath.rawGoldValueToman(unitPriceToStore, netWeight, safeCarat)
            safeWagePct = when {
                goldType == GoldType.GOLD_NO_WAGE || goldType == GoldType.COIN -> 0.0
                else -> MoneyMath.roundPercent(wagePercent.coerceAtLeast(0.0))
            }
            safeTaxPct = when {
                goldType == GoldType.GOLD_NO_WAGE || goldType == GoldType.COIN -> 0.0
                else -> MoneyMath.roundPercent(taxPercent.coerceAtLeast(0.0))
            }
            wage = if (safeWagePct > 0.0) MoneyMath.percentOf(rawGold, safeWagePct) else 0L
            profit = when {
                isParsian || ((goldType == GoldType.GOLD_MELTED || goldType == GoldType.GOLD_INGOT) && wage <= 0L) || goldType == GoldType.GOLD_NO_WAGE ->
                    MoneyMath.percentOf(rawGold, safeProfitPct)
                else ->
                    MoneyMath.percentOf(rawGold + wage, safeProfitPct)
            }
            tax = when {
                goldType == GoldType.GOLD_NO_WAGE || isParsian -> 0L
                else -> MoneyMath.percentOf(profit + wage, safeTaxPct)
            }
        }

        val finalPrice = (rawGold + wage + profit + tax + safeAcc - safeDiscount).coerceAtLeast(0L)

        return InvoiceGoldItem(
            id = "manual_${System.currentTimeMillis()}",
            rowIndex = 0,
            title = title.trim().ifBlank { "اعتبار طلایی دستی" },
            goldType = goldType,
            carat = safeCarat,
            grossWeight = safeGross,
            stoneDeduction = safeStone,
            netWeight = netWeight,
            pricePerGram = unitPriceToStore,
            mesghalPrice = if (isStandardCoin) 0L else MoneyMath.gramToMesghalPrice(unitPriceToStore),
            wagePercent = safeWagePct,
            wageAmount = wage,
            profitPercent = safeProfitPct,
            profitAmount = profit,
            taxPercent = safeTaxPct,
            taxAmount = tax,
            accessoriesPrice = safeAcc,
            discountAmount = safeDiscount,
            finalPrice = finalPrice,
            count = safeCount,
            coinTypeKey = resolvedCoin?.name ?: coinTypeKey
        )
    }

    fun evaluateActiveCreditValue(
        credit: CustomerCreditEntity,
        today18kPrice: Long,
        marketItems: List<MarketItem> = emptyList(),
        coinUnitPriceOverrides: Map<String, Long> = emptyMap()
    ): Long {
        if (isFixedTomanCredit(credit)) {
            return creditRemainingAmount(credit)
        }
        val items = InvoiceGoldItem.listFromJson(credit.returnedItemsJson)
        return if (items.isNotEmpty() && (today18kPrice > 0L || coinUnitPriceOverrides.isNotEmpty())) {
            revalueCreditItems(
                items = items,
                today18kPrice = today18kPrice,
                marketItems = marketItems,
                coinUnitPriceOverrides = coinUnitPriceOverrides
            ).totalRevaluedAmount.coerceAtLeast(0L)
        } else {
            credit.originalAmount.coerceAtLeast(0L)
        }
    }

    data class MultiCreditSettlementPlan(
        val goldCreditsRevalued: Map<Long, Long>,
        val totalGoldCreditValue: Long,
        val totalAvailableTomanCredit: Long,
        val goldAppliedToInvoice: Long,
        val remainingAfterGold: Long,
        val tomanAppliedToInvoice: Long,
        val tomanRemainingInWallet: Long,
        val totalAppliedToInvoice: Long,
        val goldSurplusAmount: Long,
        val netCustomerPayable: Long
    )

    fun calculateMultiCreditSettlement(
        invoiceFinalPrice: Long,
        isCreditApplied: Boolean,
        isGoldCreditEnabled: Boolean,
        selectedGoldCredits: List<CustomerCreditEntity>,
        isTomanCreditEnabled: Boolean,
        activeTomanCredits: List<CustomerCreditEntity>,
        today18kPrice: Long,
        marketItems: List<MarketItem> = emptyList(),
        coinUnitPriceOverrides: Map<String, Long> = emptyMap()
    ): MultiCreditSettlementPlan {
        val safeFinal = invoiceFinalPrice.coerceAtLeast(0L)
        val goldMap = selectedGoldCredits.associate { credit ->
            credit.id to evaluateActiveCreditValue(
                credit = credit,
                today18kPrice = today18kPrice,
                marketItems = marketItems,
                coinUnitPriceOverrides = coinUnitPriceOverrides
            )
        }
        val totalAvailableToman = activeTomanCredits.sumOf { creditRemainingAmount(it) }

        val g = if (isCreditApplied && isGoldCreditEnabled) goldMap.values.sum() else 0L
        val t = if (isCreditApplied && isTomanCreditEnabled) totalAvailableToman else 0L

        val goldApplied = minOf(g, safeFinal)
        val remainingAfterGold = (safeFinal - g).coerceAtLeast(0L)
        val goldSurplus = (g - safeFinal).coerceAtLeast(0L)

        val tomanApplied = minOf(t, remainingAfterGold)
        val tomanRemainingInWallet = (totalAvailableToman - tomanApplied).coerceAtLeast(0L)
        val totalApplied = (goldApplied + tomanApplied).coerceAtMost(safeFinal)
        val netPayable = (safeFinal - totalApplied).coerceAtLeast(0L)

        return MultiCreditSettlementPlan(
            goldCreditsRevalued = goldMap,
            totalGoldCreditValue = g,
            totalAvailableTomanCredit = totalAvailableToman,
            goldAppliedToInvoice = goldApplied,
            remainingAfterGold = remainingAfterGold,
            tomanAppliedToInvoice = tomanApplied,
            tomanRemainingInWallet = tomanRemainingInWallet,
            totalAppliedToInvoice = totalApplied,
            goldSurplusAmount = goldSurplus,
            netCustomerPayable = netPayable
        )
    }

    /**
     * تجمیع کامل پرونده اعتبار خرید، دریافتی‌ها و پرداختی‌های یک مشتری در دفترچه مشتریان
     */
    fun buildCustomerFinancialDossier(
        customer: CustomerEntity,
        allCredits: List<CustomerCreditEntity>,
        allInvoices: List<SalesInvoiceEntity>,
        marketItems: List<MarketItem> = emptyList(),
        fallback18kPrice: Long = 0L
    ): CustomerFinancialDossier {
        val today18k = resolveToday18kPrice(marketItems = marketItems)
            .let { if (it > 0L) it else fallback18kPrice.coerceAtLeast(0L) }
        val matchedCredits = allCredits.filter { creditBelongsToCustomer(it, customer) }
        val matchedInvoices = allInvoices.filter { invoiceBelongsToCustomer(it, customer) }
        return buildDossierForMatchedRecords(
            customer = customer,
            matchedCredits = matchedCredits,
            matchedInvoices = matchedInvoices,
            marketItems = marketItems,
            today18k = today18k
        )
    }

    /**
     * ساخت تک‌گذری پرونده مالی همه مشتریان در پیچیدگی O(N + C + I) روی Dispatchers.Default
     * بدون تغییر در قواعد تطابق customerId / تلفن / نام با buildCustomerFinancialDossier.
     */
    suspend fun buildAllCustomerDossiersAsync(
        allCustomers: List<CustomerEntity>,
        allCredits: List<CustomerCreditEntity>,
        allInvoices: List<SalesInvoiceEntity>,
        marketItems: List<MarketItem> = emptyList(),
        fallback18kPrice: Long = 0L
    ): Map<Long, CustomerFinancialDossier> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        if (allCustomers.isEmpty()) return@withContext emptyMap()

        val today18k = resolveToday18kPrice(marketItems = marketItems)
            .let { if (it > 0L) it else fallback18kPrice.coerceAtLeast(0L) }

        val customerById = LinkedHashMap<Long, CustomerEntity>(allCustomers.size)
        val customersByPhone = HashMap<String, MutableList<CustomerEntity>>(allCustomers.size)
        val customersByNameBlankPhone = HashMap<String, MutableList<CustomerEntity>>()
        val customersByNameAll = HashMap<String, MutableList<CustomerEntity>>(allCustomers.size)

        for (cust in allCustomers) {
            if (cust.id > 0L) {
                customerById[cust.id] = cust
            }
            val normPhone = PersianFormatters.normalizeToEnglishDigits(cust.phone).trim()
            val nameLower = cust.name.trim().lowercase(java.util.Locale.ROOT)
            if (normPhone.isNotBlank()) {
                customersByPhone.getOrPut(normPhone) { ArrayList(1) }.add(cust)
            } else if (nameLower.isNotBlank()) {
                customersByNameBlankPhone.getOrPut(nameLower) { ArrayList(1) }.add(cust)
            }
            if (nameLower.isNotBlank()) {
                customersByNameAll.getOrPut(nameLower) { ArrayList(1) }.add(cust)
            }
        }

        val creditsByCustomerId = HashMap<Long, MutableList<CustomerCreditEntity>>(allCustomers.size)
        for (credit in allCredits) {
            if (credit.customerId > 0L) {
                if (customerById.containsKey(credit.customerId)) {
                    creditsByCustomerId.getOrPut(credit.customerId) { ArrayList(2) }.add(credit)
                }
            } else {
                val normPhone = PersianFormatters.normalizeToEnglishDigits(credit.customerPhone).trim()
                val nameLower = credit.customerName.trim().lowercase(java.util.Locale.ROOT)
                if (normPhone.isNotBlank()) {
                    customersByPhone[normPhone]?.forEach { cust ->
                        creditsByCustomerId.getOrPut(cust.id) { ArrayList(2) }.add(credit)
                    }
                    if (nameLower.isNotBlank()) {
                        customersByNameBlankPhone[nameLower]?.forEach { cust ->
                            creditsByCustomerId.getOrPut(cust.id) { ArrayList(2) }.add(credit)
                        }
                    }
                } else if (nameLower.isNotBlank()) {
                    customersByNameAll[nameLower]?.forEach { cust ->
                        creditsByCustomerId.getOrPut(cust.id) { ArrayList(2) }.add(credit)
                    }
                }
            }
        }

        val invoicesByCustomerId = HashMap<Long, MutableList<SalesInvoiceEntity>>(allCustomers.size)
        for (inv in allInvoices) {
            if (inv.customerId > 0L) {
                if (customerById.containsKey(inv.customerId)) {
                    invoicesByCustomerId.getOrPut(inv.customerId) { ArrayList(4) }.add(inv)
                }
            } else {
                val normPhone = PersianFormatters.normalizeToEnglishDigits(inv.customerPhone).trim()
                val nameLower = inv.customerName.trim().lowercase(java.util.Locale.ROOT)
                if (normPhone.isNotBlank()) {
                    customersByPhone[normPhone]?.forEach { cust ->
                        invoicesByCustomerId.getOrPut(cust.id) { ArrayList(4) }.add(inv)
                    }
                    if (nameLower.isNotBlank()) {
                        customersByNameBlankPhone[nameLower]?.forEach { cust ->
                            invoicesByCustomerId.getOrPut(cust.id) { ArrayList(4) }.add(inv)
                        }
                    }
                } else if (nameLower.isNotBlank()) {
                    customersByNameAll[nameLower]?.forEach { cust ->
                        invoicesByCustomerId.getOrPut(cust.id) { ArrayList(4) }.add(inv)
                    }
                }
            }
        }

        val result = LinkedHashMap<Long, CustomerFinancialDossier>(allCustomers.size)
        for (cust in allCustomers) {
            result[cust.id] = buildDossierForMatchedRecords(
                customer = cust,
                matchedCredits = creditsByCustomerId[cust.id] ?: emptyList(),
                matchedInvoices = invoicesByCustomerId[cust.id] ?: emptyList(),
                marketItems = marketItems,
                today18k = today18k
            )
        }
        result
    }

    private fun buildDossierForMatchedRecords(
        customer: CustomerEntity,
        matchedCredits: List<CustomerCreditEntity>,
        matchedInvoices: List<SalesInvoiceEntity>,
        marketItems: List<MarketItem>,
        today18k: Long
    ): CustomerFinancialDossier {
        val customerCredits = matchedCredits
            .sortedWith(compareBy<CustomerCreditEntity> {
                when (it.status) {
                    CustomerCreditEntity.STATUS_ACTIVE -> 0
                    CustomerCreditEntity.STATUS_CONSUMED -> 1
                    else -> 2
                }
            }.thenByDescending { it.createdAt }.thenByDescending { it.id })

        val activeCredits = customerCredits.filter { isCreditCurrentlyActive(it) }
        val consumedCredits = customerCredits.filter { it.status == CustomerCreditEntity.STATUS_CONSUMED }

        var activeWeightTotalBd = BigDecimal.ZERO
        var activeOriginalTotal = 0L
        var activeRevaluedTotal = 0L
        var activeGoldCreditRevaluedTotal = 0L
        var activeFixedTomanTotal = 0L

        activeCredits.forEach { credit ->
            if (isFixedTomanCredit(credit)) {
                val fixedAmt = creditRemainingAmount(credit)
                activeOriginalTotal += fixedAmt
                activeRevaluedTotal += fixedAmt
                activeFixedTomanTotal += fixedAmt
            } else {
                activeWeightTotalBd = activeWeightTotalBd.add(MoneyMath.bd(credit.originalNetWeight))
                activeOriginalTotal += credit.originalAmount
                val revaluedGoldAmt = evaluateActiveCreditValue(
                    credit = credit,
                    today18kPrice = today18k,
                    marketItems = marketItems
                )
                activeRevaluedTotal += revaluedGoldAmt
                activeGoldCreditRevaluedTotal += revaluedGoldAmt
            }
        }

        val customerInvoices = matchedInvoices
            .sortedByDescending { it.timestamp }

        var activeSellCount = 0
        var totalActiveSalesAmount = 0L
        var totalReceivedCashOnSales = 0L
        var totalCreditAppliedOnSales = 0L
        var totalCustomerDebtRemaining = 0L
        var totalVoidCashRefunds = 0L
        var totalCreditSurplusRefunded = 0L
        var totalStoreBuyPaid = 0L
        var storeBuyInvoicesCount = 0

        val ledgerEntries = mutableListOf<CustomerLedgerEntry>()

        for (inv in customerInvoices) {
            if (inv.invoiceType.equals("BUY", ignoreCase = true)) {
                if (inv.isVoided) continue
                storeBuyInvoicesCount++
                val paidByStore = if (inv.paidAmount > 0L) inv.paidAmount else inv.finalPrice
                totalStoreBuyPaid += paidByStore
                ledgerEntries.add(
                    CustomerLedgerEntry(
                        id = "buy_${inv.id}_${inv.invoiceNumber}",
                        type = CustomerLedgerEntryType.STORE_BUY_FROM_CUSTOMER,
                        timestamp = inv.timestamp,
                        dateShamsi = inv.dateShamsi,
                        invoiceNumber = inv.invoiceNumber,
                        title = "پرداخت بابت خرید طلا از مشتری (${inv.itemTitle})",
                        subtitle = "وزن خالص: ${PersianFormatters.formatWeight(inv.netGoldWeight)} گرم",
                        primaryAmount = paidByStore,
                        methodLabel = paymentMethodLabel(inv.paymentMethod),
                        accountOrNotes = listOf(inv.bankAccountInfo, inv.notes).filter { it.isNotBlank() }.joinToString(" | ")
                    )
                )
                continue
            }

            // فاکتور فروش (SELL)
            val parsedItems = InvoiceGoldItem.listFromJson(inv.itemsJson)
            val returnedItems = InvoiceGoldItem.listFromJson(inv.returnedItemsJson)
            val receipt = RefundReceipt.fromJson(inv.refundReceiptJson)
            val isCreditVoid = receipt?.refundMethod == RefundReceipt.METHOD_STORE_CREDIT
            val isDebtOffsetVoid = receipt?.refundMethod == RefundReceipt.METHOD_DEBT_OFFSET || (receipt != null && receipt.refundAmount <= 0L)

            if (inv.isVoided) {
                if (!isCreditVoid && !isDebtOffsetVoid) {
                    val refundAmt = receipt?.refundAmount?.takeIf { it > 0L }
                        ?: inv.paidAmount.coerceAtLeast(0L)
                    if (refundAmt > 0L) {
                        totalVoidCashRefunds += refundAmt
                        val destInfo = listOfNotNull(
                            receipt?.customerBankName?.takeIf { it.isNotBlank() },
                            receipt?.customerCardNumber?.takeIf { it.isNotBlank() }?.let { "کارت: $it" },
                            receipt?.customerShebaNumber?.takeIf { it.isNotBlank() }?.let { "شبا: $it" },
                            receipt?.trackingCode?.takeIf { it.isNotBlank() }?.let { "پیگیری: $it" }
                        ).joinToString(" | ")
                        ledgerEntries.add(
                            CustomerLedgerEntry(
                                id = "void_cash_${inv.id}_${inv.invoiceNumber}",
                                type = CustomerLedgerEntryType.VOID_CASH_REFUND,
                                timestamp = if (inv.voidTimestamp > 0L) inv.voidTimestamp else inv.timestamp,
                                dateShamsi = receipt?.dateShamsi?.ifBlank { inv.dateShamsi } ?: inv.dateShamsi,
                                invoiceNumber = inv.invoiceNumber,
                                title = "عودت وجه بابت مرجوعی فاکتور (${inv.itemTitle})",
                                subtitle = if (inv.voidReason.isNotBlank()) "علت: ${inv.voidReason}" else "ابطال و استرداد وجه",
                                primaryAmount = refundAmt,
                                methodLabel = when (receipt?.refundMethod) {
                                    "CASH" -> "نقدی"
                                    "CARD_TO_CARD" -> "کارت به کارت"
                                    "THIRD_PARTY" -> "شخص ثالث"
                                    "COMBINED" -> "ترکیبی"
                                    else -> "واریز بانکی"
                                },
                                accountOrNotes = destInfo.ifBlank { receipt?.notes ?: "" }
                            )
                        )
                    }
                }
                if (inv.replacedByInvoiceNumber.isBlank() && inv.creditRefundToCustomerAmount > 0L) {
                    val surplusAmt = inv.creditRefundToCustomerAmount
                    totalCreditSurplusRefunded += surplusAmt
                    ledgerEntries.add(
                        CustomerLedgerEntry(
                            id = "surplus_${inv.id}_${inv.invoiceNumber}",
                            type = CustomerLedgerEntryType.CREDIT_SURPLUS_REFUND,
                            timestamp = inv.timestamp + 1L,
                            dateShamsi = inv.dateShamsi,
                            invoiceNumber = inv.invoiceNumber,
                            title = "پرداخت مابه‌التفاوت مازاد اعتبار خرید به مشتری",
                            subtitle = "پرداخت‌شده هنگام صدور فاکتور ${inv.invoiceNumber} (فاکتور متعاقباً ابطال شد)",
                            primaryAmount = surplusAmt,
                            methodLabel = paymentMethodLabel(inv.creditRefundToCustomerMethod),
                            accountOrNotes = inv.creditRefundToCustomerInfo
                        )
                    )
                }
                continue
            }

            // بررسی مرجوعی جزئی در فاکتور غیرباطل
            val hasPartialReturn = parsedItems.isNotEmpty() && returnedItems.isNotEmpty()
            val activeItems = if (hasPartialReturn) {
                InvoiceGoldItem.computeRemainingItemsAfterReturn(parsedItems, returnedItems)
            } else {
                emptyList()
            }
            val effectiveFinalPrice = if (hasPartialReturn) {
                activeItems.sumOf { it.finalPrice }
            } else {
                inv.finalPrice
            }
            val effectivePaid = if (hasPartialReturn) {
                if (inv.isSettled) effectiveFinalPrice else minOf(inv.paidAmount, effectiveFinalPrice).coerceAtLeast(0L)
            } else {
                inv.paidAmount.coerceIn(0L, inv.finalPrice.coerceAtLeast(0L))
            }
            val effectiveDebt = if (hasPartialReturn) {
                (effectiveFinalPrice - effectivePaid).coerceAtLeast(0L)
            } else {
                if (inv.isSettled) 0L else inv.remainingAmount.coerceIn(0L, inv.finalPrice.coerceAtLeast(0L))
            }

            activeSellCount++
            totalActiveSalesAmount += effectiveFinalPrice
            val creditOnInv = if (hasPartialReturn) {
                resolveCreditOnActivePartialReturn(inv, effectivePaid, receipt)
            } else {
                inv.appliedCreditAmount.coerceAtMost(effectivePaid)
            }
            val cashOnInv = (effectivePaid - creditOnInv).coerceAtLeast(0L)
            totalCreditAppliedOnSales += creditOnInv
            totalReceivedCashOnSales += cashOnInv
            totalCustomerDebtRemaining += effectiveDebt

            val surplusAmt = inv.creditRefundToCustomerAmount.coerceAtLeast(0L)
            totalCreditSurplusRefunded += surplusAmt

            val itemSummary = if (parsedItems.size > 1) {
                "${inv.itemTitle} (${PersianFormatters.toPersianDigits(parsedItems.size.toString())} قلم)"
            } else {
                inv.itemTitle
            }
            ledgerEntries.add(
                CustomerLedgerEntry(
                    id = "sell_${inv.id}_${inv.invoiceNumber}",
                    type = CustomerLedgerEntryType.INVOICE_RECEIPT,
                    timestamp = inv.timestamp,
                    dateShamsi = inv.dateShamsi,
                    invoiceNumber = inv.invoiceNumber,
                    title = "دریافت از مشتری بابت فاکتور فروش ($itemSummary)",
                    subtitle = buildString {
                        append("مبلغ فاکتور: ${PersianFormatters.formatCurrency(effectiveFinalPrice)} ت")
                        if (creditOnInv > 0L) {
                            append(" | کسر اعتبار: ${PersianFormatters.formatCurrency(creditOnInv)} ت")
                        }
                    },
                    primaryAmount = cashOnInv,
                    secondaryAmount = creditOnInv,
                    remainingDebtAmount = effectiveDebt,
                    methodLabel = paymentMethodLabel(inv.paymentMethod),
                    accountOrNotes = listOf(inv.bankAccountInfo, inv.notes).filter { it.isNotBlank() }.joinToString(" | ")
                )
            )

            if (surplusAmt > 0L) {
                ledgerEntries.add(
                    CustomerLedgerEntry(
                        id = "surplus_${inv.id}_${inv.invoiceNumber}",
                        type = CustomerLedgerEntryType.CREDIT_SURPLUS_REFUND,
                        timestamp = inv.timestamp + 1L,
                        dateShamsi = inv.dateShamsi,
                        invoiceNumber = inv.invoiceNumber,
                        title = "پرداخت مابه‌التفاوت مازاد اعتبار خرید به مشتری",
                        subtitle = "بسته‌شدن حساب و صفر شدن اعتبار در فاکتور ${inv.invoiceNumber}",
                        primaryAmount = surplusAmt,
                        methodLabel = paymentMethodLabel(inv.creditRefundToCustomerMethod),
                        accountOrNotes = inv.creditRefundToCustomerInfo
                    )
                )
            }
        }

        // ثبت رخدادهای اعتبار خرید در تایم‌لاین مالی
        for (credit in customerCredits) {
            val isDirectClosed = credit.status == CustomerCreditEntity.STATUS_CANCELLED &&
                credit.refundToCustomerMethod.isNotBlank()
            val statusText = when {
                credit.status == CustomerCreditEntity.STATUS_ACTIVE -> "فعال (آماده استفاده)"
                credit.status == CustomerCreditEntity.STATUS_CONSUMED -> "تسویه‌شده در فاکتور ${credit.consumedInvoiceNumber}"
                isDirectClosed -> "تسویه و بسته‌شده (${creditSettlementMethodLabel(credit.refundToCustomerMethod)})"
                else -> "لغو شده"
            }
            val fixedToman = isFixedTomanCredit(credit)
            val isManual = credit.originType != CustomerCreditEntity.ORIGIN_VOID_RETURN
            val itemsCount = InvoiceGoldItem.listFromJson(credit.returnedItemsJson).size.coerceAtLeast(1)

            val remainingFixed = creditRemainingAmount(credit)
            val entryTitle = when {
                fixedToman && credit.originType == CustomerCreditEntity.ORIGIN_GOLD_SURPLUS ->
                    "انتقال مازاد اعتبار طلایی به اعتبار ثابت تومانی (فاکتور ${credit.sourceInvoiceNumber.ifBlank { "---" }})"
                fixedToman -> "ثبت اعتبار ثابت تومانی (${creditOriginLabel(credit)})"
                isManual -> "ثبت دستی اعتبار طلایی (${PersianFormatters.formatWeight(credit.originalNetWeight)} گرم)"
                else -> "ثبت اعتبار خرید در پرونده (${PersianFormatters.formatWeight(credit.originalNetWeight)} گرم)"
            }
            val entrySubtitle = when {
                fixedToman && credit.usedAmount > 0L && credit.status == CustomerCreditEntity.STATUS_ACTIVE ->
                    "مبلغ اولیه: ${PersianFormatters.formatCurrency(credit.originalAmount)} ت | مانده فعال: ${PersianFormatters.formatCurrency(remainingFixed)} ت"
                fixedToman -> "مبلغ ثابت بدون وابستگی به نرخ طلا | وضعیت: $statusText"
                isManual -> "${creditOriginLabel(credit)} | وضعیت: $statusText"
                else -> "${PersianFormatters.toPersianDigits(itemsCount.toString())} قلم مرجوعی | وضعیت: $statusText"
            }
            val entryMethod = when {
                fixedToman && credit.originType == CustomerCreditEntity.ORIGIN_GOLD_SURPLUS ->
                    "مازاد اعتبار طلایی -> تومانی"
                fixedToman && credit.originType == CustomerCreditEntity.ORIGIN_MANUAL_DEPOSIT && credit.manualPaymentMethod.isNotBlank() ->
                    "بیعانه (${paymentMethodLabel(credit.manualPaymentMethod)})"
                fixedToman -> "اعتبار ثابت تومانی"
                isManual -> "اعتبار طلایی (نرخ روز)"
                else -> "اعتبار خرید محفوظ"
            }

            ledgerEntries.add(
                CustomerLedgerEntry(
                    id = "credit_${credit.id}_${credit.sourceInvoiceNumber}",
                    type = CustomerLedgerEntryType.CREDIT_REGISTERED,
                    timestamp = credit.createdAt,
                    dateShamsi = credit.sourceDateShamsi,
                    invoiceNumber = credit.sourceInvoiceNumber.ifBlank { "ثبت دستی" },
                    title = entryTitle,
                    subtitle = entrySubtitle,
                    primaryAmount = credit.originalAmount,
                    secondaryAmount = if (fixedToman) remainingFixed else credit.revaluedCreditAmount,
                    methodLabel = entryMethod,
                    accountOrNotes = credit.notes
                )
            )

            if (isDirectCashClosedCredit(credit)) {
                totalCreditSurplusRefunded += credit.netDifferenceAmount
                ledgerEntries.add(
                    CustomerLedgerEntry(
                        id = "credit_direct_close_${credit.id}",
                        type = CustomerLedgerEntryType.CREDIT_SURPLUS_REFUND,
                        timestamp = resolveDirectCashClosedTimestamp(credit),
                        dateShamsi = credit.consumedDateShamsi.ifBlank { credit.sourceDateShamsi },
                        invoiceNumber = credit.sourceInvoiceNumber.ifBlank { "تسویه مستقیم" },
                        title = "تسویه و عودت مستقیم اعتبار خرید به مشتری",
                        subtitle = "بستن مستقیم اعتبار (${creditOriginLabel(credit)}) بدون صدور فاکتور جدید",
                        primaryAmount = credit.netDifferenceAmount,
                        methodLabel = creditSettlementMethodLabel(credit.refundToCustomerMethod),
                        accountOrNotes = credit.refundToCustomerInfo
                    )
                )
            }
        }

        val sortedLedger = ledgerEntries.sortedByDescending { it.timestamp }
        val totalStorePayout = totalVoidCashRefunds + totalCreditSurplusRefunded + totalStoreBuyPaid

        return CustomerFinancialDossier(
            customer = customer,
            allCredits = customerCredits,
            activeCredits = activeCredits,
            consumedCredits = consumedCredits,
            activeCreditCount = activeCredits.size,
            activeCreditTotalNetWeight = MoneyMath.roundWeight(activeWeightTotalBd),
            activeCreditOriginalTotal = activeOriginalTotal,
            activeCreditRevaluedTotal = activeRevaluedTotal,
            activeGoldCreditRevaluedTotal = activeGoldCreditRevaluedTotal,
            activeFixedTomanTotal = activeFixedTomanTotal,
            today18kMarketPriceUsed = today18k,
            customerInvoices = customerInvoices,
            activeSellInvoicesCount = activeSellCount,
            totalActiveSalesAmount = totalActiveSalesAmount,
            totalReceivedCashOnSales = totalReceivedCashOnSales,
            totalCreditAppliedOnSales = totalCreditAppliedOnSales,
            totalCustomerDebtRemaining = totalCustomerDebtRemaining,
            totalVoidCashRefunds = totalVoidCashRefunds,
            totalCreditSurplusRefunded = totalCreditSurplusRefunded,
            totalStoreBuyPaid = totalStoreBuyPaid,
            totalStorePayoutToCustomer = totalStorePayout,
            ledgerEntries = sortedLedger,
            storeBuyInvoicesCount = storeBuyInvoicesCount
        )
    }

    /**
     * تشخیص اعتبار یا بیعانه‌ای که بدون صدور فاکتور جدید، مستقیماً به صورت نقد یا واریز بانکی
     * تسویه و بسته شده است.
     */
    fun isDirectCashClosedCredit(credit: CustomerCreditEntity): Boolean {
        return credit.status == CustomerCreditEntity.STATUS_CANCELLED &&
            credit.refundToCustomerMethod in setOf("CASH", "BANK_TRANSFER", "CARD_TO_CARD") &&
            credit.netDifferenceAmount > 0L
    }

    fun resolveDirectCashClosedTimestamp(credit: CustomerCreditEntity): Long {
        return if (credit.consumedTimestamp > 0L) credit.consumedTimestamp else credit.createdAt + 1L
    }

    /**
     * محاسبه دقیق سهم «اعتبار خرید مصرف‌شده» که پس از مرجوعی جزئی روی اقلام سالم باقی‌مانده قرار می‌گیرد.
     */
    fun resolveCreditOnActivePartialReturn(
        inv: SalesInvoiceEntity,
        activePaid: Long,
        receipt: RefundReceipt?
    ): Long {
        val origPaid = inv.paidAmount.coerceAtLeast(0L)
        val origCredit = inv.appliedCreditAmount.coerceIn(0L, origPaid)
        if (origCredit <= 0L || activePaid <= 0L) return 0L
        val origCash = (origPaid - origCredit).coerceAtLeast(0L)
        return when {
            receipt?.refundMethod == RefundReceipt.METHOD_STORE_CREDIT -> {
                val creditReturnedBack = minOf(origCredit, receipt.refundAmount.coerceAtLeast(0L))
                (origCredit - creditReturnedBack).coerceIn(0L, activePaid)
            }
            receipt != null && receipt.refundMethod != RefundReceipt.METHOD_DEBT_OFFSET && receipt.refundAmount > 0L -> {
                val remainingCashAfterRefund = (origCash - receipt.refundAmount.coerceAtLeast(0L)).coerceAtLeast(0L)
                val cashKeptOnActive = minOf(remainingCashAfterRefund, activePaid)
                (activePaid - cashKeptOnActive).coerceIn(0L, origCredit)
            }
            else -> minOf(origCredit, activePaid)
        }
    }
}
