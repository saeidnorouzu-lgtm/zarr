package com.example.ui.components

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.RefundReceipt
import com.example.data.model.UnbarcodedReportItem
import com.example.data.util.CustomerCreditCalculator
import com.example.data.util.MoneyMath
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.glassCardBrush
import androidx.compose.ui.platform.testTag
import java.math.BigDecimal
import java.text.DecimalFormat
import kotlin.math.abs

/**
 * مدل داده‌ای محاسبات ترازنامه وزنی طلا و صورت سود و زیان دقیق با احتساب طلای مرجوعی و فاکتورهای ابطال‌شده
 */
data class GoldBalanceCalculation(
    val invoicesCount: Int, // کل فاکتورهای تحت بررسی
    val activeInvoicesCount: Int = 0, // فاکتورهای فعال و جاری (فروش قطعی)
    val voidedInvoicesCount: Int = 0, // فاکتورهای ابطال‌شده و مرجوعی

    // اوزان فروش قطعی (Active Sales - کسر شده از مرجوعی)
    val grossWeightTotal: Double,
    val stoneDeductionTotal: Double,
    val netGoldWeightTotal: Double, // گرم طلای ۱۸ عیار خالص فروش قطعی
    val mesghal18kEquivalent: Double, // معادل مثقال ۱۸ عیار
    val mesghal17kEquivalent: Double, // معادل مثقال مظنه ۱۷ عیار (۷۰۵)
    val rawGoldValueTotal: Long, // ارزش طلای خام بدون اجرت و سود (تومان)
    val weightedAvgPricePerGram: Long, // میانگین وزنی نرخ هر گرم طلا (تومان)

    // اوزان، مبالغ و سود طلای مرجوعی و ابطال‌شده (Voided & Returned Flow)
    val voidedGrossWeightTotal: Double = 0.0, // وزن ناخالص طلای مرجوعی
    val voidedStoneDeductionTotal: Double = 0.0, // کسر سنگ طلای مرجوعی
    val voidedNetGoldWeightTotal: Double = 0.0, // وزن خالص طلای مرجوعی
    val voidedProfitTotal: Long = 0L, // سود کسرشده اقلام مرجوعی (تومان)
    val voidedWageTotal: Long = 0L, // اجرت کسرشده اقلام مرجوعی (تومان)
    val voidedMesghal18kEquivalent: Double = 0.0,
    val voidedMesghal17kEquivalent: Double = 0.0,
    val voidedRevenueTotal: Long = 0L, // مبلغ کل فاکتورهای باطل شده / اقلام مرجوعی (تومان)
    val voidedRefundTotal: Long = 0L, // کل وجوه نقدی/بانکی عودت‌داده‌شده بابت مرجوعی (تومان)
    val voidedCreditIssuedTotal: Long = 0L, // جمع اعتبار خرید ثبت‌شده در پرونده مشتریان بابت مرجوعی (تومان)
    val voidedDebtOffsetTotal: Long = 0L, // جمع مبالغ تهاترشده با مانده بدهی فاکتورها (تومان)

    // اوزان و مبالغ کل اولیه (قبل از کسر مرجوعی) جهت کنترل و موازنه ریاضی تراز
    val totalInitialGrossWeight: Double = 0.0,
    val totalInitialStoneDeduction: Double = 0.0,
    val totalInitialNetWeight: Double = 0.0,
    val totalInitialRevenue: Long = 0L,
    val initialProfitTotal: Long = 0L,
    val initialWageTotal: Long = 0L,

    // صورت سود و زیان (P&L بر مبنای فروش قطعی)
    val includeWageInProfit: Boolean = true, // آیا درآمد اجرت ساخت در سود خالص محاسبه شود یا خیر
    val profitAmountTotal: Long, // سود فروشنده (مصوب ۷٪ - تومان)
    val profitGoldWeightEquivalent: Double, // معادل وزنی سود فروشنده (گرم طلا)
    val wageAmountTotal: Long, // درآمد اجرت ساخت (تومان)
    val avgWagePercent: Double, // میانگین درصد اجرت ساخت
    val taxAmountTotal: Long, // مالیات بر ارزش افزوده (VAT - تومان)
    val accessoriesTotal: Long, // متعلقات و سنگ (تومان)
    val discountTotal: Long, // تخفیف‌های مشتریان (تومان)
    val grossOperatingProfit: Long, // سود ناخالص = (سود + در صورت تیک: اجرت) + متعلقات (تومان)
    val netOperatingProfit: Long, // سود خالص نهایی = سود ناخالص - تخفیف‌ها (تومان)
    val netProfitGoldWeightEquivalent: Double, // معادل وزنی سود خالص نهایی (گرم طلا)

    // تراز نقدینگی و مطالبات (بر مبنای فروش قطعی)
    val totalRevenue: Long, // کل فروش خالص قطعی فاکتورها (تومان)
    val totalCollected: Long, // جمع تسویه‌شده فاکتورها (نقد/کارتخوان + اعتبار اعمال‌شده) (تومان)
    val totalReceivable: Long, // مانده طلب و اقساط معوق (تومان)
    val collectionRatePercent: Double, // درصد وصول مطالبات
    val settledInvoicesCount: Int,
    val unsettledInvoicesCount: Int,
    val appliedCreditTotal: Long = 0L, // اعتبار خرید کسرشده روی فاکتورهای جدید (تومان)
    val cashCollectedTotal: Long = 0L, // دریافتی نقد و کارتخوان واقعی (بدون اعتبار خرید) (تومان)
    val creditSurplusRefundedTotal: Long = 0L, // مابه‌التفاوت مازاد اعتبار عودت‌داده‌شده به مشتری (تومان)
    val directCreditCashRefundTotal: Long = 0L, // تسویه و عودت مستقیم نقدی/بانکی اعتبار یا بیعانه (تومان)

    // همگام‌سازی کامل با جریان ذوب تجمیعی مرجوعی‌ها و آبشده حاصله (Melt Batches)
    val includeMeltPnLInProfit: Boolean = true,
    val meltBatchesCount: Int = 0,
    val inMeltingBatchesCount: Int = 0,
    val completedMeltingBatchesCount: Int = 0,
    val meltSourceItemsCount: Int = 0,
    val inMeltingWeight750Total: Double = 0.0, // وزن معادل ۷۵۰ طلای معلق در کوره ذوب
    val meltInputWeight750Total: Double = 0.0, // وزن معادل ۷۵۰ مرجوعی‌های ذوب‌شده (تکمیل‌شده)
    val meltOutputWeight750Total: Double = 0.0, // وزن معادل ۷۵۰ شمش آبشده استحصال‌شده
    val meltWeightDiff750Total: Double = 0.0, // کسری/مازاد وزن و عیار ۷۵۰ کوره و ری‌گیری
    val meltWeightDiffMesghal18k: Double = 0.0,
    val meltWeightDiffMesghal17k: Double = 0.0,
    val meltStoneLossTotal: Long = 0L, // افت ارزش بابت کسر سنگ (تومان)
    val meltAccessoriesLossTotal: Long = 0L, // افت ارزش بابت متعلقات (تومان)
    val meltPurchaseWageLossTotal: Long = 0L, // افت ارزش بابت اجرت خرید سوخت‌شده (تومان)
    val meltFeeTotal: Long = 0L, // هزینه‌های ذوب و ری‌گیری کارگاه (تومان)
    val meltTotalValueDropAndFees: Long = 0L, // جمع کل افت ارزش و هزینه‌های ذوب (تومان)
    val meltWeightDiffValueToman: Long = 0L, // ارزش ریالی کسری/مازاد وزن و عیار کوره (تومان)
    val meltRawPurchaseTotal: Long = 0L, // بهای پایه خرید طلای ارسال‌شده به ذوب (تومان)
    val meltOutputMarketValueTotal: Long = 0L, // ارزش روز شمش آبشده استحصال‌شده (تومان)
    val meltNetProfitOrLossTotal: Long = 0L, // خالص سود یا زیان عملیات ذوب (تومان)

    // هزینه‌های ثبت‌شده برای آبشده‌های ورود دستی (غیر از بوته‌های ذوب جهت جلوگیری از دوباره‌شماری)
    val manualAbshodehCount: Int = 0,
    val manualAbshodehMeltingFeeTotal: Long = 0L,
    val manualAbshodehBurnedExpenseTotal: Long = 0L,

    // تعداد مسکوکات استاندارد (سکه) و جزئیات اقلام ثبت آزاد (بدون بارکد)
    val coinsCountTotal: Int = 0,
    val voidedCoinsCountTotal: Int = 0,
    val unbarcodedItems: List<UnbarcodedReportItem> = emptyList(),
    val unbarcodedItemsCount: Int = 0,
    val unbarcodedNetWeightTotal: Double = 0.0,
    val unbarcodedCoinsCountTotal: Int = 0,
    val unbarcodedSalesTotal: Long = 0L,
    val unbarcodedProfitTotal: Long = 0L,
    val unbarcodedWageTotal: Long = 0L
)

fun calculateGoldBalance(
    invoices: List<SalesInvoiceEntity>,
    includeWageInProfit: Boolean = true,
    onlyVoided: Boolean = false,
    meltBatches: List<MeltBatchEntity> = emptyList(),
    includeMeltPnLInProfit: Boolean = true,
    manualAbshodehItems: List<GoldItemEntity> = emptyList(),
    directClosedCredits: List<CustomerCreditEntity> = emptyList(),
    fallback18kMarketPrice: Long = 0L
): GoldBalanceCalculation {
    val sellInvoices = invoices.filter { it.invoiceType != "BUY" }
    val totalCount = sellInvoices.size

    var activeInvoicesCount = 0
    var voidedInvoicesCount = 0

    var grossWeightTotalBd = BigDecimal.ZERO
    var stoneDeductionTotalBd = BigDecimal.ZERO
    var netGoldWeightTotalBd = BigDecimal.ZERO
    var rawGoldValueTotal = 0L
    var weightedGoldRawTotal = 0L
    var coinsCountTotal = 0

    var profitAmountTotal = 0L
    var wageAmountTotal = 0L
    var taxAmountTotal = 0L
    var accessoriesTotal = 0L
    var discountTotal = 0L
    var totalRevenue = 0L
    var totalCollected = 0L
    var totalReceivable = 0L

    var appliedCreditTotal = 0L
    var cashCollectedTotal = 0L
    var creditSurplusRefundedTotal = 0L

    var voidedGrossWeightTotalBd = BigDecimal.ZERO
    var voidedStoneDeductionTotalBd = BigDecimal.ZERO
    var voidedNetGoldWeightTotalBd = BigDecimal.ZERO
    var voidedCoinsCountTotal = 0
    var voidedProfitTotal = 0L
    var voidedWageTotal = 0L
    var voidedRevenueTotal = 0L
    var voidedRefundTotal = 0L
    var voidedCreditIssuedTotal = 0L
    var voidedDebtOffsetTotal = 0L

    fun accumulateVoidDisposition(
        inv: SalesInvoiceEntity,
        returnedTotal: Long,
        receipt: RefundReceipt?
    ) {
        val cleanReturned = returnedTotal.coerceAtLeast(0L)
        if (receipt != null) {
            when {
                receipt.refundMethod == RefundReceipt.METHOD_DEBT_OFFSET -> {
                    val offset = if (receipt.debtOffsetAmount > 0L) receipt.debtOffsetAmount else cleanReturned
                    if (offset > 0L) voidedDebtOffsetTotal += offset
                }
                receipt.refundMethod == RefundReceipt.METHOD_STORE_CREDIT -> {
                    val creditAmt = receipt.refundAmount.coerceAtLeast(0L)
                    val offset = if (receipt.debtOffsetAmount > 0L) {
                        receipt.debtOffsetAmount
                    } else {
                        (cleanReturned - creditAmt).coerceAtLeast(0L)
                    }
                    if (creditAmt > 0L) voidedCreditIssuedTotal += creditAmt
                    if (offset > 0L) voidedDebtOffsetTotal += offset
                }
                else -> {
                    val cashRefund = receipt.refundAmount.coerceAtLeast(0L)
                    val offset = if (receipt.debtOffsetAmount > 0L) {
                        receipt.debtOffsetAmount
                    } else if (cashRefund < cleanReturned) {
                        (cleanReturned - cashRefund).coerceAtLeast(0L)
                    } else {
                        0L
                    }
                    if (cashRefund > 0L) voidedRefundTotal += cashRefund
                    if (offset > 0L) voidedDebtOffsetTotal += offset
                }
            }
        } else {
            // فاکتورهای بدون رسید مرجوعی: حداکثر به اندازه مبلغ واقعاً دریافت‌شده (paidAmount) استرداد نقدی ثبت می‌شود
            // و مابقی به عنوان تهاتر بدهی محسوب می‌گردد (هرگز نباید بدهی پرداخت‌نشده به عنوان استرداد نقدی ثبت شود)
            val paidCap = inv.paidAmount.coerceIn(0L, cleanReturned)
            val offset = (cleanReturned - paidCap).coerceAtLeast(0L)
            if (paidCap > 0L) voidedRefundTotal += paidCap
            if (offset > 0L) voidedDebtOffsetTotal += offset
        }
    }

    var settledInvoicesCount = 0
    var unsettledInvoicesCount = 0

    val unbarcodedList = mutableListOf<UnbarcodedReportItem>()

    fun recordUnbarcodedIfApplicable(inv: SalesInvoiceEntity, item: InvoiceGoldItem, isVoidedItem: Boolean) {
        if (item.barcode.isBlank()) {
            val isStdCoin = item.isStandardCoinItem()
            val effectiveItem = item.copy(
                pricePerGram = if (item.pricePerGram > 0L) item.pricePerGram else inv.pricePerGram,
                carat = if (item.carat > 0) item.carat else inv.carat
            )
            unbarcodedList.add(
                UnbarcodedReportItem(
                    invoiceNumber = inv.invoiceNumber,
                    dateShamsi = inv.dateShamsi,
                    customerName = inv.customerName.ifBlank { "مشتری محترم" },
                    title = effectiveItem.title.ifBlank { inv.itemTitle.ifBlank { "طلا" } },
                    description = effectiveItem.buildUnbarcodedDescription(inv.notes),
                    goldType = effectiveItem.goldType,
                    carat = effectiveItem.carat,
                    netWeight = if (isStdCoin) 0.0 else effectiveItem.netWeight,
                    count = effectiveItem.count.coerceAtLeast(1),
                    isStandardCoin = isStdCoin,
                    rawGoldValue = effectiveItem.computeRawGoldValue(),
                    wageAmount = effectiveItem.wageAmount,
                    profitAmount = effectiveItem.profitAmount,
                    taxAmount = effectiveItem.taxAmount,
                    finalPrice = effectiveItem.finalPrice,
                    isVoided = isVoidedItem
                )
            )
        }
    }

    fun accumulateActiveItemWeightsAndRaw(inv: SalesInvoiceEntity, item: InvoiceGoldItem) {
        val effectiveItem = item.copy(
            pricePerGram = if (item.pricePerGram > 0L) item.pricePerGram else inv.pricePerGram,
            carat = if (item.carat > 0) item.carat else inv.carat
        )
        if (effectiveItem.isStandardCoinItem()) {
            coinsCountTotal += effectiveItem.count.coerceAtLeast(1)
            rawGoldValueTotal += effectiveItem.computeRawGoldValue()
        } else {
            grossWeightTotalBd = grossWeightTotalBd.add(MoneyMath.bdStrict(effectiveItem.grossWeight, "وزن ناخالص"))
            stoneDeductionTotalBd = stoneDeductionTotalBd.add(MoneyMath.bdStrict(effectiveItem.stoneDeduction, "کسر سنگ"))
            netGoldWeightTotalBd = netGoldWeightTotalBd.add(MoneyMath.bdStrict(effectiveItem.netWeight, "وزن خالص"))
            val rawVal = effectiveItem.computeRawGoldValue()
            rawGoldValueTotal += rawVal
            weightedGoldRawTotal += rawVal
        }
        if (!onlyVoided) {
            recordUnbarcodedIfApplicable(inv, effectiveItem, isVoidedItem = false)
        }
    }

    fun accumulateVoidedItemWeights(inv: SalesInvoiceEntity, item: InvoiceGoldItem) {
        if (item.isStandardCoinItem()) {
            voidedCoinsCountTotal += item.count.coerceAtLeast(1)
        } else {
            voidedGrossWeightTotalBd = voidedGrossWeightTotalBd.add(MoneyMath.bdStrict(item.grossWeight, "وزن ناخالص باطلی"))
            voidedStoneDeductionTotalBd = voidedStoneDeductionTotalBd.add(MoneyMath.bdStrict(item.stoneDeduction, "کسر سنگ باطلی"))
            voidedNetGoldWeightTotalBd = voidedNetGoldWeightTotalBd.add(MoneyMath.bdStrict(item.netWeight, "وزن خالص باطلی"))
        }
        if (onlyVoided) {
            recordUnbarcodedIfApplicable(inv, item, isVoidedItem = true)
        }
    }

    for (inv in sellInvoices) {
        val parsedItemsRaw = InvoiceGoldItem.listFromJson(inv.itemsJson)
        val rawList = if (parsedItemsRaw.isNotEmpty()) {
            parsedItemsRaw
        } else {
            val parsedType = InvoiceGoldItem.parseGoldType(inv.goldType, inv.itemTitle)
            val isLegacyStdCoin = parsedType == GoldType.COIN &&
                inv.netGoldWeight <= 0.0001 &&
                !inv.itemTitle.contains("پارسیان")
            listOf(
                InvoiceGoldItem(
                    id = inv.invoiceNumber,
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
            )
        }
        val parsedItems = rawList.mapIndexed { idx, itm ->
            val uniqueId = if (itm.id.isNotBlank() && rawList.count { it.id == itm.id } == 1) {
                itm.id
            } else {
                "${itm.id.ifBlank { "row" }}_idx_$idx"
            }
            itm.copy(rowIndex = idx, id = uniqueId)
        }

        val returnedItems = InvoiceGoldItem.listFromJson(inv.returnedItemsJson ?: "")

        val isVoided = inv.isVoided
        val hasReturnedItems = returnedItems.isNotEmpty()
        val parsedReceipt = RefundReceipt.fromJson(inv.refundReceiptJson)

        if (isVoided && inv.replacedByInvoiceNumber.isNotBlank()) {
            // فاکتور مرجوعی جزئی که اقلام سالم آن به فاکتور جایگزین منتقل شده است:
            // اینجا فقط اقلام مرجوع‌شده به آمار مرجوعی/استرداد افزوده می‌شوند و اقلام سالم از روی فاکتور جایگزین شمارش می‌شوند.
            val voidItems = if (hasReturnedItems) returnedItems else parsedItems
            voidedInvoicesCount++
            voidItems.forEach { ret ->
                accumulateVoidedItemWeights(inv, ret)
                voidedProfitTotal += ret.profitAmount
                voidedWageTotal += ret.wageAmount
                voidedRevenueTotal += ret.finalPrice
            }
            accumulateVoidDisposition(
                inv = inv,
                returnedTotal = voidItems.sumOf { it.finalPrice },
                receipt = parsedReceipt
            )
        } else if (!isVoided && !hasReturnedItems) {
            // ۱. فاکتور کاملاً فعال بدون هیچ مرجوعی (شامل فاکتورهای جایگزین)
            activeInvoicesCount++
            parsedItems.forEach { accumulateActiveItemWeightsAndRaw(inv, it) }

            profitAmountTotal += inv.profitAmount
            wageAmountTotal += inv.wageAmount
            taxAmountTotal += inv.taxAmount
            accessoriesTotal += inv.accessoriesPrice
            discountTotal += inv.discountAmount
            totalRevenue += inv.finalPrice
            totalCollected += inv.paidAmount
            totalReceivable += inv.remainingAmount

            val creditOnInv = inv.appliedCreditAmount.coerceAtMost(inv.paidAmount.coerceAtLeast(0L))
            appliedCreditTotal += creditOnInv
            cashCollectedTotal += (inv.paidAmount - creditOnInv).coerceAtLeast(0L)
            creditSurplusRefundedTotal += inv.creditRefundToCustomerAmount

            if (inv.isSettled) settledInvoicesCount++ else unsettledInvoicesCount++
        } else if (isVoided && !hasReturnedItems) {
            // ۲. فاکتور کلاً ابطال شده است (بدون تفکیک اقلام) -> ۱۰۰٪ کسر از فروش قطعی و انتقال به مرجوعی
            voidedInvoicesCount++
            parsedItems.forEach { accumulateVoidedItemWeights(inv, it) }
            voidedProfitTotal += inv.profitAmount
            voidedWageTotal += inv.wageAmount
            voidedRevenueTotal += inv.finalPrice
            accumulateVoidDisposition(
                inv = inv,
                returnedTotal = inv.finalPrice,
                receipt = parsedReceipt
            )
            if (inv.creditRefundToCustomerAmount > 0L) {
                creditSurplusRefundedTotal += inv.creditRefundToCustomerAmount
            }
        } else {
            // ۳. فاکتور قدیمی دارای اقلام مرجوعی مشخص (با تفکیک دقیق در سطح ردیف و سریال - راه‌حل ۳)
            val returnedIndices = InvoiceGoldItem.computeReturnedRowIndices(parsedItems, returnedItems)
            val remainingItems = if (returnedIndices.isEmpty()) {
                emptyList()
            } else {
                InvoiceGoldItem.computeRemainingItemsAfterReturn(parsedItems, returnedItems)
            }

            if (remainingItems.isEmpty() || (isVoided && returnedIndices.isEmpty())) {
                // کل فاکتور مرجوع شده است -> از فروش قطعی کاملاً کسر می‌گردد
                voidedInvoicesCount++
                parsedItems.forEach { accumulateVoidedItemWeights(inv, it) }
                voidedProfitTotal += inv.profitAmount
                voidedWageTotal += inv.wageAmount
                voidedRevenueTotal += inv.finalPrice
                accumulateVoidDisposition(
                    inv = inv,
                    returnedTotal = inv.finalPrice,
                    receipt = parsedReceipt
                )
                if (inv.creditRefundToCustomerAmount > 0L) {
                    creditSurplusRefundedTotal += inv.creditRefundToCustomerAmount
                }
            } else {
                // مرجوعی جزئی (پشتیبانی از تفکیک بخشی از سریال‌های یک ردیف)
                voidedInvoicesCount++
                returnedItems.forEach { ret ->
                    accumulateVoidedItemWeights(inv, ret)
                    voidedProfitTotal += ret.profitAmount
                    voidedWageTotal += ret.wageAmount
                    voidedRevenueTotal += ret.finalPrice
                }
                accumulateVoidDisposition(
                    inv = inv,
                    returnedTotal = returnedItems.sumOf { it.finalPrice },
                    receipt = parsedReceipt
                )

                activeInvoicesCount++
                var activeItemsRevenue = 0L
                remainingItems.forEach { rem ->
                    accumulateActiveItemWeightsAndRaw(inv, rem)
                    profitAmountTotal += rem.profitAmount
                    wageAmountTotal += rem.wageAmount
                    taxAmountTotal += rem.taxAmount
                    accessoriesTotal += rem.accessoriesPrice
                    discountTotal += rem.discountAmount
                    totalRevenue += rem.finalPrice
                    activeItemsRevenue += rem.finalPrice
                }

                val activeItemsCollected = if (inv.isSettled) {
                    activeItemsRevenue
                } else {
                    minOf(inv.paidAmount, activeItemsRevenue).coerceAtLeast(0L)
                }
                val activeItemsRemaining = (activeItemsRevenue - activeItemsCollected).coerceAtLeast(0L)
                totalCollected += activeItemsCollected
                totalReceivable += activeItemsRemaining
                val creditOnActive = CustomerCreditCalculator.resolveCreditOnActivePartialReturn(
                    inv = inv,
                    activePaid = activeItemsCollected,
                    receipt = parsedReceipt
                )
                appliedCreditTotal += creditOnActive
                cashCollectedTotal += (activeItemsCollected - creditOnActive).coerceAtLeast(0L)
                creditSurplusRefundedTotal += inv.creditRefundToCustomerAmount
                if (activeItemsRemaining <= 0L) settledInvoicesCount++ else unsettledInvoicesCount++
            }
        }
    }

    val grossWeightTotal = MoneyMath.roundWeight(grossWeightTotalBd)
    val stoneDeductionTotal = MoneyMath.roundWeight(stoneDeductionTotalBd)
    val netGoldWeightTotal = MoneyMath.roundWeight(netGoldWeightTotalBd)
    val voidedGrossWeightTotal = MoneyMath.roundWeight(voidedGrossWeightTotalBd)
    val voidedStoneDeductionTotal = MoneyMath.roundWeight(voidedStoneDeductionTotalBd)
    val voidedNetGoldWeightTotal = MoneyMath.roundWeight(voidedNetGoldWeightTotalBd)

    // اوزان و مبالغ کل اولیه (قبل از کسر مرجوعی) جهت کنترل و موازنه ریاضی دقیق تراز
    val initialGross = MoneyMath.roundWeight(grossWeightTotalBd.add(voidedGrossWeightTotalBd))
    val initialStone = MoneyMath.roundWeight(stoneDeductionTotalBd.add(voidedStoneDeductionTotalBd))
    val initialNet = MoneyMath.roundWeight(netGoldWeightTotalBd.add(voidedNetGoldWeightTotalBd))
    val initialRevenue = totalRevenue + voidedRevenueTotal
    val initialProfit = profitAmountTotal + voidedProfitTotal
    val initialWage = wageAmountTotal + voidedWageTotal

    // فرمول دقیق مثقال:
    // ۱. هر مثقال ۱۸ عیار = ۴.۶۰۸۳ گرم (netGoldWeightTotal / 4.6083)
    // ۲. هر مثقال ۱۷ عیار (مظنه بازار) = (netGoldWeightTotal * 750 / 705) / 4.6083
    val mesghal18k = MoneyMath.gramsToMesghal18k(netGoldWeightTotal)
    val mesghal17k = MoneyMath.gramsToMesghal17k(netGoldWeightTotal)

    val voidedMesghal18 = MoneyMath.gramsToMesghal18k(voidedNetGoldWeightTotal)
    val voidedMesghal17 = MoneyMath.gramsToMesghal17k(voidedNetGoldWeightTotal)

    val avgPrice = MoneyMath.averagePricePerGram(weightedGoldRawTotal, netGoldWeightTotal)
    val profitGoldWeight = MoneyMath.goldWeightEquivalent(profitAmountTotal, avgPrice)

    val avgWagePct = MoneyMath.ratioPercent(wageAmountTotal, rawGoldValueTotal)

    // محاسبه دقیق جریان وزنی و مالی بوته‌های ذوب مرجوعی‌ها
    var inMeltingBatchesCount = 0
    var completedMeltingBatchesCount = 0
    var meltSourceItemsCount = 0
    var inMeltingWeight750TotalBd = BigDecimal.ZERO
    var meltInputWeight750TotalBd = BigDecimal.ZERO
    var meltOutputWeight750TotalBd = BigDecimal.ZERO
    var meltWeightDiff750TotalBd = BigDecimal.ZERO
    var meltStoneLossTotal = 0L
    var meltAccessoriesLossTotal = 0L
    var meltPurchaseWageLossTotal = 0L
    var meltFeeTotal = 0L
    var meltTotalValueDropAndFees = 0L
    var meltWeightDiffValueToman = 0L
    var meltRawPurchaseTotal = 0L
    var meltOutputMarketValueTotal = 0L
    var meltNetProfitOrLossTotal = 0L
    var meltMarketPriceWeightedSumBd = BigDecimal.ZERO
    var meltMarketPriceWeightDenomBd = BigDecimal.ZERO
    var meltPurchasePriceWeightedSumBd = BigDecimal.ZERO
    var meltPurchasePriceWeightDenomBd = BigDecimal.ZERO

    for (batch in meltBatches) {
        meltSourceItemsCount += batch.sourceItemCount
        if (batch.status == MeltBatchEntity.STATUS_COMPLETED) {
            completedMeltingBatchesCount++
            meltInputWeight750TotalBd = meltInputWeight750TotalBd.add(MoneyMath.bdStrict(batch.inputWeight750Eq, "وزن ۷۵۰ ورودی ذوب"))
            meltOutputWeight750TotalBd = meltOutputWeight750TotalBd.add(MoneyMath.bdStrict(batch.outputWeight750Eq, "وزن ۷۵۰ خروجی ذوب"))
            meltWeightDiff750TotalBd = meltWeightDiff750TotalBd.add(MoneyMath.bdStrict(batch.weightDiff750Eq, "اختلاف وزن ۷۵۰ ذوب"))
            meltStoneLossTotal += batch.lostStoneValueTotal
            meltAccessoriesLossTotal += batch.lostAccessoriesTotal
            meltPurchaseWageLossTotal += batch.lostPurchaseWageTotal
            meltFeeTotal += batch.meltingFeeTotal
            val batchWeightDiffToman = if (batch.weightedAvgPurchasePricePerGram > 0L) {
                MoneyMath.toToman(
                    MoneyMath.bdStrict(batch.weightDiff750Eq, "اختلاف وزن ۷۵۰ ذوب")
                        .multiply(MoneyMath.bd(batch.weightedAvgPurchasePricePerGram))
                )
            } else {
                batch.weightChangeValueToman
            }
            val batchNetMeltPnL = if (batch.weightedAvgPurchasePricePerGram > 0L) {
                batchWeightDiffToman - batch.totalValueDropToman
            } else {
                batch.netMeltProfitOrLoss
            }
            meltTotalValueDropAndFees += batch.totalValueDropToman
            meltWeightDiffValueToman += batchWeightDiffToman
            meltRawPurchaseTotal += batch.totalRawPurchaseValue
            meltOutputMarketValueTotal += batch.outputMarketValueTotal
            meltNetProfitOrLossTotal += batchNetMeltPnL
            if (batch.marketGoldPrice18kUsed > 0L && batch.outputWeight750Eq > 0.0) {
                val outBd = MoneyMath.bdStrict(batch.outputWeight750Eq, "وزن ۷۵۰ خروجی ذوب")
                meltMarketPriceWeightedSumBd = meltMarketPriceWeightedSumBd.add(
                    MoneyMath.bd(batch.marketGoldPrice18kUsed).multiply(outBd)
                )
                meltMarketPriceWeightDenomBd = meltMarketPriceWeightDenomBd.add(outBd)
            }
            val purchaseWeightBasis = if (batch.outputWeight750Eq > 0.0) batch.outputWeight750Eq else batch.inputWeight750Eq
            if (batch.weightedAvgPurchasePricePerGram > 0L && purchaseWeightBasis > 0.0) {
                val basisBd = MoneyMath.bdStrict(purchaseWeightBasis, "وزن مبنای خرید ذوب")
                meltPurchasePriceWeightedSumBd = meltPurchasePriceWeightedSumBd.add(
                    MoneyMath.bd(batch.weightedAvgPurchasePricePerGram).multiply(basisBd)
                )
                meltPurchasePriceWeightDenomBd = meltPurchasePriceWeightDenomBd.add(basisBd)
            }
        } else {
            inMeltingBatchesCount++
            inMeltingWeight750TotalBd = inMeltingWeight750TotalBd.add(MoneyMath.bdStrict(batch.inputWeight750Eq, "وزن ۷۵۰ در حال ذوب"))
            // تعهدات افت ارزش و هزینه ذوب ثبت‌شده در زمان ارسال به کوره
            meltStoneLossTotal += batch.lostStoneValueTotal
            meltAccessoriesLossTotal += batch.lostAccessoriesTotal
            meltPurchaseWageLossTotal += batch.lostPurchaseWageTotal
            meltFeeTotal += batch.meltingFeeTotal
        }
    }

    val inMeltingWeight750Total = MoneyMath.roundWeight4(inMeltingWeight750TotalBd)
    val meltInputWeight750Total = MoneyMath.roundWeight4(meltInputWeight750TotalBd)
    val meltOutputWeight750Total = MoneyMath.roundWeight4(meltOutputWeight750TotalBd)
    val meltWeightDiff750Total = MoneyMath.roundWeight4(meltWeightDiff750TotalBd)

    val meltWeightDiffMesghal18 = MoneyMath.gramsToMesghal18k(meltWeightDiff750Total)
    val meltWeightDiffMesghal17 = MoneyMath.gramsToMesghal17k(meltWeightDiff750Total)
    val effectiveAvgPriceForProfit = when {
        avgPrice > 0L -> avgPrice
        meltMarketPriceWeightDenomBd > BigDecimal.ZERO -> MoneyMath.toToman(
            meltMarketPriceWeightedSumBd.divide(
                meltMarketPriceWeightDenomBd,
                MoneyMath.DIVISION_SCALE,
                MoneyMath.ROUNDING_MODE
            )
        )
        meltPurchasePriceWeightDenomBd > BigDecimal.ZERO -> MoneyMath.toToman(
            meltPurchasePriceWeightedSumBd.divide(
                meltPurchasePriceWeightDenomBd,
                MoneyMath.DIVISION_SCALE,
                MoneyMath.ROUNDING_MODE
            )
        )
        fallback18kMarketPrice > 0L -> fallback18kMarketPrice
        else -> 0L
    }

    val manualAbshodehCount = manualAbshodehItems.size
    val manualAbshodehMeltingFeeTotal = manualAbshodehItems.sumOf { it.meltingFee.coerceAtLeast(0L) }
    val manualAbshodehBurnedExpenseTotal = manualAbshodehItems.sumOf { it.burnedExpense.coerceAtLeast(0L) }
    val manualAbshodehExpenseTotal = manualAbshodehMeltingFeeTotal + manualAbshodehBurnedExpenseTotal

    val grossProfit = if (includeWageInProfit) (profitAmountTotal + wageAmountTotal + accessoriesTotal) else (profitAmountTotal + accessoriesTotal)
    val baseNetProfit = grossProfit - discountTotal
    val meltPnLFromBatches = if (completedMeltingBatchesCount > 0) meltNetProfitOrLossTotal else 0L
    val meltProfitAdjustment = if (
        includeMeltPnLInProfit &&
        !onlyVoided &&
        (completedMeltingBatchesCount > 0 || manualAbshodehCount > 0)
    ) {
        meltPnLFromBatches - manualAbshodehExpenseTotal
    } else 0L
    val netProfit = baseNetProfit + meltProfitAdjustment
    val netProfitGoldWeight = MoneyMath.goldWeightEquivalent(netProfit, effectiveAvgPriceForProfit)

    val collectionRate = MoneyMath.ratioPercent(totalCollected, totalRevenue)

    return GoldBalanceCalculation(
        invoicesCount = totalCount,
        activeInvoicesCount = activeInvoicesCount,
        voidedInvoicesCount = voidedInvoicesCount,
        grossWeightTotal = grossWeightTotal,
        stoneDeductionTotal = stoneDeductionTotal,
        netGoldWeightTotal = netGoldWeightTotal,
        mesghal18kEquivalent = mesghal18k,
        mesghal17kEquivalent = mesghal17k,
        rawGoldValueTotal = rawGoldValueTotal,
        weightedAvgPricePerGram = avgPrice,
        voidedGrossWeightTotal = voidedGrossWeightTotal,
        voidedStoneDeductionTotal = voidedStoneDeductionTotal,
        voidedNetGoldWeightTotal = voidedNetGoldWeightTotal,
        voidedProfitTotal = voidedProfitTotal,
        voidedWageTotal = voidedWageTotal,
        voidedMesghal18kEquivalent = voidedMesghal18,
        voidedMesghal17kEquivalent = voidedMesghal17,
        voidedRevenueTotal = voidedRevenueTotal,
        voidedRefundTotal = voidedRefundTotal,
        voidedCreditIssuedTotal = voidedCreditIssuedTotal,
        voidedDebtOffsetTotal = voidedDebtOffsetTotal,
        totalInitialGrossWeight = initialGross,
        totalInitialStoneDeduction = initialStone,
        totalInitialNetWeight = initialNet,
        totalInitialRevenue = initialRevenue,
        initialProfitTotal = initialProfit,
        initialWageTotal = initialWage,
        includeWageInProfit = includeWageInProfit,
        profitAmountTotal = profitAmountTotal,
        profitGoldWeightEquivalent = profitGoldWeight,
        wageAmountTotal = wageAmountTotal,
        avgWagePercent = avgWagePct,
        taxAmountTotal = taxAmountTotal,
        accessoriesTotal = accessoriesTotal,
        discountTotal = discountTotal,
        grossOperatingProfit = grossProfit,
        netOperatingProfit = netProfit,
        netProfitGoldWeightEquivalent = netProfitGoldWeight,
        totalRevenue = totalRevenue,
        totalCollected = totalCollected,
        totalReceivable = totalReceivable,
        collectionRatePercent = collectionRate,
        settledInvoicesCount = settledInvoicesCount,
        unsettledInvoicesCount = unsettledInvoicesCount,
        appliedCreditTotal = appliedCreditTotal,
        cashCollectedTotal = cashCollectedTotal,
        creditSurplusRefundedTotal = creditSurplusRefundedTotal,
        directCreditCashRefundTotal = directClosedCredits
            .filter { CustomerCreditCalculator.isDirectCashClosedCredit(it) }
            .sumOf { it.netDifferenceAmount.coerceAtLeast(0L) },
        includeMeltPnLInProfit = includeMeltPnLInProfit,
        meltBatchesCount = meltBatches.size,
        inMeltingBatchesCount = inMeltingBatchesCount,
        completedMeltingBatchesCount = completedMeltingBatchesCount,
        meltSourceItemsCount = meltSourceItemsCount,
        inMeltingWeight750Total = inMeltingWeight750Total,
        meltInputWeight750Total = meltInputWeight750Total,
        meltOutputWeight750Total = meltOutputWeight750Total,
        meltWeightDiff750Total = meltWeightDiff750Total,
        meltWeightDiffMesghal18k = meltWeightDiffMesghal18,
        meltWeightDiffMesghal17k = meltWeightDiffMesghal17,
        meltStoneLossTotal = meltStoneLossTotal,
        meltAccessoriesLossTotal = meltAccessoriesLossTotal,
        meltPurchaseWageLossTotal = meltPurchaseWageLossTotal,
        meltFeeTotal = meltFeeTotal,
        meltTotalValueDropAndFees = meltTotalValueDropAndFees,
        meltWeightDiffValueToman = meltWeightDiffValueToman,
        meltRawPurchaseTotal = meltRawPurchaseTotal,
        meltOutputMarketValueTotal = meltOutputMarketValueTotal,
        meltNetProfitOrLossTotal = meltNetProfitOrLossTotal,
        manualAbshodehCount = manualAbshodehCount,
        manualAbshodehMeltingFeeTotal = manualAbshodehMeltingFeeTotal,
        manualAbshodehBurnedExpenseTotal = manualAbshodehBurnedExpenseTotal,
        coinsCountTotal = coinsCountTotal,
        voidedCoinsCountTotal = voidedCoinsCountTotal,
        unbarcodedItems = unbarcodedList,
        unbarcodedItemsCount = unbarcodedList.size,
        unbarcodedNetWeightTotal = MoneyMath.sumWeights(unbarcodedList.filterNot { it.isStandardCoin }.map { it.netWeight }),
        unbarcodedCoinsCountTotal = unbarcodedList.filter { it.isStandardCoin }.sumOf { it.count },
        unbarcodedSalesTotal = unbarcodedList.sumOf { it.finalPrice },
        unbarcodedProfitTotal = unbarcodedList.sumOf { it.profitAmount },
        unbarcodedWageTotal = unbarcodedList.sumOf { it.wageAmount }
    )
}

/**
 * خروجی یکپارچه محاسبه ترازنامه وزنی و سود/زیان که خارج از Main Thread (روی Dispatchers.Default) تولید می‌شود.
 */
data class GoldBalanceDialogSnapshot(
    val filteredInvoices: List<SalesInvoiceEntity>,
    val filteredMeltBatches: List<MeltBatchEntity>,
    val filteredManualAbshodehItems: List<GoldItemEntity>,
    val filteredDirectClosedCredits: List<CustomerCreditEntity>,
    val calc: GoldBalanceCalculation,
    val dependsOnFallback18kPrice: Boolean,
    val fallback18kMarketPriceUsed: Long
)

internal fun computeGoldBalanceDialogSnapshot(
    allInvoices: List<SalesInvoiceEntity>,
    allMeltBatches: List<MeltBatchEntity>,
    allInventory: List<GoldItemEntity>,
    allCustomerCredits: List<CustomerCreditEntity>,
    selectedTimeframe: Int,
    startOfTodayMs: Long,
    startOf7DaysMs: Long,
    startOf30DaysMs: Long,
    startOf90DaysMs: Long,
    includeWageInProfit: Boolean,
    includeMeltPnLInProfit: Boolean,
    fallback18kMarketPrice: Long
): GoldBalanceDialogSnapshot {
    val filteredInvoices = allInvoices.filter { inv ->
        if (inv.invoiceType == "BUY") return@filter false
        when (selectedTimeframe) {
            1 -> inv.timestamp >= startOfTodayMs
            2 -> inv.timestamp >= startOf7DaysMs
            3 -> inv.timestamp >= startOf30DaysMs
            4 -> inv.timestamp >= startOf90DaysMs
            5 -> !inv.isSettled && !inv.isVoided
            6 -> inv.isVoided
            else -> true
        }
    }

    val filteredMeltBatches = when (selectedTimeframe) {
        1 -> allMeltBatches.filter { (if (it.completedAt > 0L) it.completedAt else it.sentAt) >= startOfTodayMs }
        2 -> allMeltBatches.filter { (if (it.completedAt > 0L) it.completedAt else it.sentAt) >= startOf7DaysMs }
        3 -> allMeltBatches.filter { (if (it.completedAt > 0L) it.completedAt else it.sentAt) >= startOf30DaysMs }
        4 -> allMeltBatches.filter { (if (it.completedAt > 0L) it.completedAt else it.sentAt) >= startOf90DaysMs }
        5 -> emptyList()
        else -> allMeltBatches
    }

    val filteredDirectClosedCredits = if (selectedTimeframe == 5) {
        emptyList()
    } else {
        allCustomerCredits.filter { credit ->
            if (!CustomerCreditCalculator.isDirectCashClosedCredit(credit)) return@filter false
            when (selectedTimeframe) {
                1 -> CustomerCreditCalculator.resolveDirectCashClosedTimestamp(credit) >= startOfTodayMs
                2 -> CustomerCreditCalculator.resolveDirectCashClosedTimestamp(credit) >= startOf7DaysMs
                3 -> CustomerCreditCalculator.resolveDirectCashClosedTimestamp(credit) >= startOf30DaysMs
                4 -> CustomerCreditCalculator.resolveDirectCashClosedTimestamp(credit) >= startOf90DaysMs
                6 -> credit.originType == CustomerCreditEntity.ORIGIN_VOID_RETURN
                else -> true
            }
        }
    }

    val filteredManualAbshodehItems = if (selectedTimeframe == 5 || selectedTimeframe == 6) {
        emptyList()
    } else {
        val meltBatchFamilyIds = HashSet<Long>(allMeltBatches.size)
        for (batch in allMeltBatches) {
            if (batch.abshodehFamilyId > 0L) meltBatchFamilyIds.add(batch.abshodehFamilyId)
        }
        allInventory.filter { item ->
            val familyId = if (item.parentId > 0L) item.parentId else item.id
            val isFromMeltBatch = familyId in meltBatchFamilyIds
            if (isFromMeltBatch) return@filter false
            if (item.meltingFee <= 0L && item.burnedExpense <= 0L) return@filter false
            val isIngot = item.goldType == "شمش" || item.title.startsWith("شمش")
            if (isIngot) return@filter false
            val isPureAbshodeh = item.goldType == "GOLD_MELTED" ||
                item.goldType == "MELTED" ||
                item.goldType == "آبشده" ||
                item.goldType == "طلا آبشده" ||
                item.title.contains("آبشده")
            if (!isPureAbshodeh) return@filter false
            when (selectedTimeframe) {
                1 -> item.createdAt >= startOfTodayMs
                2 -> item.createdAt >= startOf7DaysMs
                3 -> item.createdAt >= startOf30DaysMs
                4 -> item.createdAt >= startOf90DaysMs
                else -> true
            }
        }
    }

    val isOnlyVoided = selectedTimeframe == 6
    val calc = calculateGoldBalance(
        invoices = filteredInvoices,
        includeWageInProfit = includeWageInProfit,
        onlyVoided = isOnlyVoided,
        meltBatches = filteredMeltBatches,
        includeMeltPnLInProfit = includeMeltPnLInProfit,
        manualAbshodehItems = filteredManualAbshodehItems,
        directClosedCredits = filteredDirectClosedCredits,
        fallback18kMarketPrice = fallback18kMarketPrice
    )

    // نرخ لحظه‌ای ۱۸ عیار (fallback18kMarketPrice) صرفاً زمانی در محاسبه مؤثر است که نه فاکتورها و نه پارت‌های ذوب میانگین قیمت معتبر نداشته باشند
    val hasMeltWeightedPrice = filteredMeltBatches.any { batch ->
        batch.status == MeltBatchEntity.STATUS_COMPLETED && (
            (batch.marketGoldPrice18kUsed > 0L && batch.outputWeight750Eq > 0.0) ||
                (batch.weightedAvgPurchasePricePerGram > 0L &&
                    (if (batch.outputWeight750Eq > 0.0) batch.outputWeight750Eq else batch.inputWeight750Eq) > 0.0)
            )
    }
    val dependsOnFallback18kPrice = calc.weightedAvgPricePerGram <= 0L && !hasMeltWeightedPrice

    return GoldBalanceDialogSnapshot(
        filteredInvoices = filteredInvoices,
        filteredMeltBatches = filteredMeltBatches,
        filteredManualAbshodehItems = filteredManualAbshodehItems,
        filteredDirectClosedCredits = filteredDirectClosedCredits,
        calc = calc,
        dependsOnFallback18kPrice = dependsOnFallback18kPrice,
        fallback18kMarketPriceUsed = fallback18kMarketPrice
    )
}

internal suspend fun computeGoldBalanceDialogSnapshotAsync(
    allInvoices: List<SalesInvoiceEntity>,
    allMeltBatches: List<MeltBatchEntity>,
    allInventory: List<GoldItemEntity>,
    allCustomerCredits: List<CustomerCreditEntity>,
    selectedTimeframe: Int,
    startOfTodayMs: Long,
    startOf7DaysMs: Long,
    startOf30DaysMs: Long,
    startOf90DaysMs: Long,
    includeWageInProfit: Boolean,
    includeMeltPnLInProfit: Boolean,
    fallback18kMarketPrice: Long
): GoldBalanceDialogSnapshot = withContext(Dispatchers.Default) {
    computeGoldBalanceDialogSnapshot(
        allInvoices = allInvoices,
        allMeltBatches = allMeltBatches,
        allInventory = allInventory,
        allCustomerCredits = allCustomerCredits,
        selectedTimeframe = selectedTimeframe,
        startOfTodayMs = startOfTodayMs,
        startOf7DaysMs = startOf7DaysMs,
        startOf30DaysMs = startOf30DaysMs,
        startOf90DaysMs = startOf90DaysMs,
        includeWageInProfit = includeWageInProfit,
        includeMeltPnLInProfit = includeMeltPnLInProfit,
        fallback18kMarketPrice = fallback18kMarketPrice
    )
}

internal data class GoldBalanceCoreRequestKey(
    val allInvoices: List<SalesInvoiceEntity>,
    val allMeltBatches: List<MeltBatchEntity>,
    val allInventory: List<GoldItemEntity>,
    val allCustomerCredits: List<CustomerCreditEntity>,
    val selectedTimeframe: Int,
    val startOfTodayMs: Long,
    val startOf7DaysMs: Long,
    val startOf30DaysMs: Long,
    val startOf90DaysMs: Long,
    val includeWageInProfit: Boolean,
    val includeMeltPnLInProfit: Boolean
)

internal data class GoldBalancePublishResult(
    val accepted: Boolean,
    val followUpRequestSeq: Long? = null,
    val followUpFallbackPrice: Long = 0L
)

/**
 * هماهنگ‌کننده تک‌مسیره محاسبات ترازنامه و سود (جلوگیری از Race Condition بین فیلترها، داده‌های مالی و نرخ لحظه‌ای طلا).
 * - فقط آخرین درخواست معتبر (requestSeq == latestRequestSeq) اجازه انتشار نتیجه در UI را دارد.
 * - شرط بهینه‌سازی وابستگی به fallback18kMarketPrice کاملاً حفظ می‌شود.
 */
internal class GoldBalanceComputationCoordinator {
    var latestRequestSeq: Long = 0L
        private set
    var latestCoreKey: GoldBalanceCoreRequestKey? = null
        private set
    var latestObservedFallbackPrice: Long = 0L
        private set
    var publishedSnapshot: GoldBalanceDialogSnapshot? = null
        private set
    var publishedCoreKey: GoldBalanceCoreRequestKey? = null
        private set
    var publishedRequestSeq: Long = 0L
        private set

    fun requestComputation(
        coreKey: GoldBalanceCoreRequestKey,
        fallback18kMarketPrice: Long
    ): Long? {
        latestObservedFallbackPrice = fallback18kMarketPrice
        val sameCore = (coreKey == latestCoreKey)
        val hasFreshPublishedForCore =
            publishedSnapshot != null &&
                publishedCoreKey == coreKey &&
                publishedRequestSeq == latestRequestSeq

        if (sameCore) {
            if (hasFreshPublishedForCore) {
                val snap = publishedSnapshot!!
                if (!snap.dependsOnFallback18kPrice || snap.fallback18kMarketPriceUsed == fallback18kMarketPrice) {
                    return null
                }
            } else {
                // محاسبه برای همین coreKey هم‌اکنون در حال اجراست؛ در tryPublish وابستگی به نرخ جدید بررسی می‌شود
                return null
            }
        }

        latestRequestSeq += 1L
        latestCoreKey = coreKey
        return latestRequestSeq
    }

    fun tryPublish(
        requestSeq: Long,
        coreKey: GoldBalanceCoreRequestKey,
        snapshot: GoldBalanceDialogSnapshot
    ): GoldBalancePublishResult {
        if (requestSeq != latestRequestSeq || coreKey != latestCoreKey) {
            return GoldBalancePublishResult(accepted = false)
        }
        publishedSnapshot = snapshot
        publishedCoreKey = coreKey
        publishedRequestSeq = requestSeq

        if (snapshot.dependsOnFallback18kPrice && snapshot.fallback18kMarketPriceUsed != latestObservedFallbackPrice) {
            latestRequestSeq += 1L
            return GoldBalancePublishResult(
                accepted = true,
                followUpRequestSeq = latestRequestSeq,
                followUpFallbackPrice = latestObservedFallbackPrice
            )
        }
        return GoldBalancePublishResult(accepted = true)
    }

    fun isResultValidFor(
        coreKey: GoldBalanceCoreRequestKey,
        fallback18kMarketPrice: Long
    ): Boolean {
        val snap = publishedSnapshot ?: return false
        if (publishedCoreKey != coreKey || publishedRequestSeq != latestRequestSeq) return false
        if (snap.dependsOnFallback18kPrice && snap.fallback18kMarketPriceUsed != fallback18kMarketPrice) return false
        return true
    }
}

/**
 * دیالوگ رسمی و پیشرفته ترازنامه وزنی طلا و گزارش سود و زیان (Gold Balance & Profit)
 */
@Composable
fun GoldBalanceAndProfitModalDialog(
    allInvoices: List<SalesInvoiceEntity>,
    allMeltBatches: List<MeltBatchEntity> = emptyList(),
    allInventory: List<GoldItemEntity> = emptyList(),
    allCustomerCredits: List<CustomerCreditEntity> = emptyList(),
    fallback18kMarketPrice: Long = 0L,
    systemBottomInset: Dp = 0.dp,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    var selectedTimeframe by remember { mutableStateOf(0) } // 0: همه, 1: امروز, 2: ۷ روز اخیر, 3: ۳۰ روز اخیر, 4: ۳ ماهه (فصلی), 5: اقساطی باز, 6: ابطال و مرجوعی
    var includeWageInProfit by remember { mutableStateOf(true) } // تیک محاسبه درآمد اجرت ساخت در سود خالص
    var includeMeltPnLInProfit by remember { mutableStateOf(true) } // تیک لحاظ سود/زیان و افت ارزش ذوب مرجوعی‌ها در سود خالص

    val startOfTodayMs = PersianFormatters.getStartOfDayMillis(0)
    val startOf7DaysMs = PersianFormatters.getStartOfDayMillis(6)
    val startOf30DaysMs = PersianFormatters.getStartOfDayMillis(29)
    val startOf90DaysMs = PersianFormatters.getStartOfDayMillis(89)

    val isOnlyVoided = selectedTimeframe == 6

    val periodTitle = when (selectedTimeframe) {
        1 -> "ترازنامه و سود و زیان امروز"
        2 -> "ترازنامه و سود و زیان ۷ روز اخیر"
        3 -> "ترازنامه و سود و زیان ۳۰ روز اخیر (ماهانه)"
        4 -> "ترازنامه فصلی طلا (۳ ماهه)"
        5 -> "ترازنامه فاکتورهای اقساطی تسویه نشده"
        6 -> "ترازنامه فاکتورهای ابطال‌شده و طلای مرجوعی"
        else -> "ترازنامه جامع وزنی و سود طلا"
    }

    val currentCoreKey = remember(
        allInvoices,
        allMeltBatches,
        allInventory,
        allCustomerCredits,
        selectedTimeframe,
        startOfTodayMs,
        startOf7DaysMs,
        startOf30DaysMs,
        startOf90DaysMs,
        includeWageInProfit,
        includeMeltPnLInProfit
    ) {
        GoldBalanceCoreRequestKey(
            allInvoices = allInvoices,
            allMeltBatches = allMeltBatches,
            allInventory = allInventory,
            allCustomerCredits = allCustomerCredits,
            selectedTimeframe = selectedTimeframe,
            startOfTodayMs = startOfTodayMs,
            startOf7DaysMs = startOf7DaysMs,
            startOf30DaysMs = startOf30DaysMs,
            startOf90DaysMs = startOf90DaysMs,
            includeWageInProfit = includeWageInProfit,
            includeMeltPnLInProfit = includeMeltPnLInProfit
        )
    }

    val latestCoreKeyState = rememberUpdatedState(currentCoreKey)
    val latestFallback18kPriceState = rememberUpdatedState(fallback18kMarketPrice)
    val coordinator = remember { GoldBalanceComputationCoordinator() }

    var computedSnapshot by remember { mutableStateOf<GoldBalanceDialogSnapshot?>(null) }
    var publishedCoreKey by remember { mutableStateOf<GoldBalanceCoreRequestKey?>(null) }
    var publishedRequestSeq by remember { mutableStateOf(0L) }
    var latestRequestSeq by remember { mutableStateOf(0L) }

    // مسیر واحد و هماهنگ محاسبه روی Dispatchers.Default:
    // هم تغییر فیلترها/داده‌ها و هم تغییر نرخ لحظه‌ای طلا از طریق یک Coordinator با شماره درخواست یکنواخت مدیریت می‌شوند
    LaunchedEffect(Unit) {
        var activeJob: Job? = null

        fun launchCoordinatedComputation(
            requestSeq: Long,
            requestCoreKey: GoldBalanceCoreRequestKey,
            requestFallbackPrice: Long
        ) {
            activeJob?.cancel()
            latestRequestSeq = coordinator.latestRequestSeq
            activeJob = launch {
                val result = computeGoldBalanceDialogSnapshotAsync(
                    allInvoices = requestCoreKey.allInvoices,
                    allMeltBatches = requestCoreKey.allMeltBatches,
                    allInventory = requestCoreKey.allInventory,
                    allCustomerCredits = requestCoreKey.allCustomerCredits,
                    selectedTimeframe = requestCoreKey.selectedTimeframe,
                    startOfTodayMs = requestCoreKey.startOfTodayMs,
                    startOf7DaysMs = requestCoreKey.startOf7DaysMs,
                    startOf30DaysMs = requestCoreKey.startOf30DaysMs,
                    startOf90DaysMs = requestCoreKey.startOf90DaysMs,
                    includeWageInProfit = requestCoreKey.includeWageInProfit,
                    includeMeltPnLInProfit = requestCoreKey.includeMeltPnLInProfit,
                    fallback18kMarketPrice = requestFallbackPrice
                )
                val publishOutcome = coordinator.tryPublish(
                    requestSeq = requestSeq,
                    coreKey = requestCoreKey,
                    snapshot = result
                )
                if (publishOutcome.accepted) {
                    computedSnapshot = result
                    publishedCoreKey = requestCoreKey
                    publishedRequestSeq = requestSeq
                    latestRequestSeq = coordinator.latestRequestSeq
                    val followUpSeq = publishOutcome.followUpRequestSeq
                    if (followUpSeq != null) {
                        launchCoordinatedComputation(
                            requestSeq = followUpSeq,
                            requestCoreKey = requestCoreKey,
                            requestFallbackPrice = publishOutcome.followUpFallbackPrice
                        )
                    }
                }
            }
        }

        snapshotFlow { latestCoreKeyState.value to latestFallback18kPriceState.value }
            .collect { (coreKey, price) ->
                val seq = coordinator.requestComputation(coreKey, price)
                if (seq != null) {
                    launchCoordinatedComputation(
                        requestSeq = seq,
                        requestCoreKey = coreKey,
                        requestFallbackPrice = price
                    )
                }
            }
    }

    val isSnapshotValidForCurrentRequest = computedSnapshot != null &&
        publishedCoreKey == currentCoreKey &&
        publishedRequestSeq == latestRequestSeq &&
        (!computedSnapshot!!.dependsOnFallback18kPrice ||
            computedSnapshot!!.fallback18kMarketPriceUsed == fallback18kMarketPrice)
    val isComputing = !isSnapshotValidForCurrentRequest
    // هرگز اعداد متعلق به یک بازه زمانی قدیمی را زیر عنوان بازه زمانی جدید نمایش نده
    val hasSnapshotForCurrentTimeframe = computedSnapshot != null &&
        publishedCoreKey?.selectedTimeframe == selectedTimeframe

    val filteredInvoices = if (hasSnapshotForCurrentTimeframe) computedSnapshot?.filteredInvoices ?: emptyList() else emptyList()
    val filteredMeltBatches = if (hasSnapshotForCurrentTimeframe) computedSnapshot?.filteredMeltBatches ?: emptyList() else emptyList()
    val filteredManualAbshodehItems = if (hasSnapshotForCurrentTimeframe) computedSnapshot?.filteredManualAbshodehItems ?: emptyList() else emptyList()
    val calc = if (hasSnapshotForCurrentTimeframe) computedSnapshot?.calc else null
    val weightFmt = remember { DecimalFormat("#,##0.000") }
    val exportController = com.example.data.util.rememberDocumentExportController()
    val latestSnapshotValidState = rememberUpdatedState(isSnapshotValidForCurrentRequest)
    val latestPublishedSeqState = rememberUpdatedState(publishedRequestSeq)
    val latestPublishedCoreKeyState = rememberUpdatedState(publishedCoreKey)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            decorFitsSystemWindows = false
        )
    ) {
        ExternalBarcodeDialogWindowHook(enabled = true)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("gold_balance_modal_dialog")
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(
                        top = 16.dp,
                        bottom = if (systemBottomInset > 0.dp) (systemBottomInset + 12.dp) else 20.dp,
                        start = 12.dp,
                        end = 12.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                    color = colors.cardElevated,
                    shape = RoundedCornerShape(22.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.4f)),
                    shadowElevation = 12.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        // Header Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(GoldPrimary.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Scale,
                                        contentDescription = null,
                                        tint = GoldPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(horizontalAlignment = Alignment.Start) {
                                    Text(
                                        text = "ترازنامه وزنی طلا و سود و زیان",
                                        color = colors.textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "محاسبه دقیق جریان وزنی، سود و مطالبات",
                                        color = GoldPrimary,
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(colors.cardBackground)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "بستن",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = colors.cardBorder, thickness = 1.dp, modifier = Modifier.padding(vertical = 10.dp))

                        // Timeframe Filter Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val filterOptions = listOf("همه", "امروز", "۷ روز", "۳۰ روز (ماه)", "فصل (۳ ماه)", "اقساطی باز", "ابطال و مرجوعی")
                            filterOptions.forEachIndexed { idx, label ->
                                val isSel = selectedTimeframe == idx
                                val chipBg = if (isSel) {
                                    if (idx == 6) Color(0xFFEF4444) else GoldPrimary
                                } else colors.cardBackground
                                val chipBorder = if (isSel) {
                                    if (idx == 6) Color(0xFFEF4444) else GoldPrimary
                                } else colors.cardBorder
                                val chipText = if (isSel) Color.White else (if (idx == 6) Color(0xFFF87171) else colors.textPrimary)

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(chipBg)
                                        .border(1.dp, chipBorder, RoundedCornerShape(8.dp))
                                        .clickable { selectedTimeframe = idx }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = chipText,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Action Buttons: خروجی PDF و خروجی Excel اختصاصی ترازنامه
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Export PDF Button
                            Button(
                                onClick = {
                                    if (!isSnapshotValidForCurrentRequest || exportController.isExporting) return@Button
                                    val readyCalc = calc ?: return@Button
                                    if (filteredInvoices.isEmpty() && filteredMeltBatches.isEmpty() && filteredManualAbshodehItems.isEmpty()) {
                                        Toast.makeText(context, "داده یا فاکتوری برای گزارش وجود ندارد", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val capturedSeq = publishedRequestSeq
                                        val capturedCoreKey = publishedCoreKey
                                        val capturedInvoices = filteredInvoices.toList()
                                        val capturedTitle = periodTitle
                                        exportController.launchFileExport(
                                            key = "gold_balance_pdf",
                                            label = "در حال تولید PDF ترازنامه...",
                                            snapshotValidator = {
                                                latestSnapshotValidState.value &&
                                                    latestPublishedSeqState.value == capturedSeq &&
                                                    latestPublishedCoreKeyState.value == capturedCoreKey
                                            },
                                            producer = { isCancelled ->
                                                PdfExportHelper.buildGoldBalancePdfFileAsync(
                                                    context = context,
                                                    salesInvoices = capturedInvoices,
                                                    calc = readyCalc,
                                                    reportTitle = capturedTitle,
                                                    isCancelled = isCancelled
                                                )
                                            },
                                            onReady = { pdfFile ->
                                                PdfExportHelper.shareGoldBalancePdfFile(context, readyCalc, pdfFile)
                                            },
                                            onError = {
                                                Toast.makeText(context, "خطا در صدور PDF ترازنامه", Toast.LENGTH_LONG).show()
                                            },
                                            onStaleSnapshot = {
                                                Toast.makeText(context, "بازه زمانی یا نرخ طلا تغییر کرد؛ لطفاً پس از به‌روزرسانی دوباره خروجی بگیرید", Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                },
                                enabled = isSnapshotValidForCurrentRequest && !exportController.isExporting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFDC2626),
                                    contentColor = Color.White
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Text("PDF ترازنامه", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            // Export Excel Button
                            Button(
                                onClick = {
                                    if (!isSnapshotValidForCurrentRequest || exportController.isExporting) return@Button
                                    val readyCalc = calc ?: return@Button
                                    if (filteredInvoices.isEmpty() && filteredMeltBatches.isEmpty() && filteredManualAbshodehItems.isEmpty()) {
                                        Toast.makeText(context, "داده یا فاکتوری برای خروجی اکسل وجود ندارد", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val capturedSeq = publishedRequestSeq
                                        val capturedCoreKey = publishedCoreKey
                                        val capturedInvoices = filteredInvoices.toList()
                                        val capturedTitle = periodTitle
                                        exportController.launchFileExport(
                                            key = "gold_balance_excel",
                                            label = "در حال تولید Excel ترازنامه...",
                                            useIoDispatcher = true,
                                            snapshotValidator = {
                                                latestSnapshotValidState.value &&
                                                    latestPublishedSeqState.value == capturedSeq &&
                                                    latestPublishedCoreKeyState.value == capturedCoreKey
                                            },
                                            producer = { isCancelled ->
                                                PdfExportHelper.buildGoldBalanceExcelFileAsync(
                                                    context = context,
                                                    salesInvoices = capturedInvoices,
                                                    calc = readyCalc,
                                                    reportTitle = capturedTitle,
                                                    isCancelled = isCancelled
                                                )
                                            },
                                            onReady = { csvFile ->
                                                PdfExportHelper.shareGoldBalanceExcelFile(context, csvFile)
                                            },
                                            onError = {
                                                Toast.makeText(context, "خطا در صدور اکسل ترازنامه", Toast.LENGTH_LONG).show()
                                            },
                                            onStaleSnapshot = {
                                                Toast.makeText(context, "بازه زمانی یا نرخ طلا تغییر کرد؛ لطفاً پس از به‌روزرسانی دوباره خروجی بگیرید", Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                },
                                enabled = isSnapshotValidForCurrentRequest && !exportController.isExporting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF107C41),
                                    contentColor = Color.White
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Text("Excel ترازنامه", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (exportController.isExporting) {
                            Spacer(modifier = Modifier.height(6.dp))
                            com.example.data.util.DocumentExportProgressBanner(controller = exportController)
                        }

                        if (isComputing && calc != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = GoldPrimary,
                                trackColor = GoldPrimary.copy(alpha = 0.16f)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Scrollable Content
                        if (calc == null) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = GoldPrimary,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Text(
                                        text = "در حال محاسبه ترازنامه وزنی و سود...",
                                        color = colors.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (isPortrait) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            GoldWeightBalanceCard(
                                                calc = calc,
                                                colors = colors,
                                                weightFmt = weightFmt,
                                                isOnlyVoided = isOnlyVoided
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            ProfitAndLossCard(
                                                calc = calc,
                                                colors = colors,
                                                includeWageInProfit = includeWageInProfit,
                                                onIncludeWageChange = { includeWageInProfit = it },
                                                includeMeltPnLInProfit = includeMeltPnLInProfit,
                                                onIncludeMeltPnLChange = { includeMeltPnLInProfit = it },
                                                isOnlyVoided = isOnlyVoided
                                            )
                                        }
                                    }
                                    LiquidityClaimsCard(
                                        calc = calc,
                                        colors = colors,
                                        isOnlyVoided = isOnlyVoided
                                    )
                                }
                            } else {
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    if (maxWidth >= 860.dp) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Box(modifier = Modifier.weight(1f)) {
                                                GoldWeightBalanceCard(
                                                    calc = calc,
                                                    colors = colors,
                                                    weightFmt = weightFmt,
                                                    isOnlyVoided = isOnlyVoided
                                                )
                                            }
                                            Box(modifier = Modifier.weight(1f)) {
                                                ProfitAndLossCard(
                                                    calc = calc,
                                                    colors = colors,
                                                    includeWageInProfit = includeWageInProfit,
                                                    onIncludeWageChange = { includeWageInProfit = it },
                                                    includeMeltPnLInProfit = includeMeltPnLInProfit,
                                                    onIncludeMeltPnLChange = { includeMeltPnLInProfit = it },
                                                    isOnlyVoided = isOnlyVoided
                                                )
                                            }
                                            Box(modifier = Modifier.weight(1f)) {
                                                LiquidityClaimsCard(
                                                    calc = calc,
                                                    colors = colors,
                                                    isOnlyVoided = isOnlyVoided
                                                )
                                            }
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Box(modifier = Modifier.width(340.dp)) {
                                                GoldWeightBalanceCard(
                                                    calc = calc,
                                                    colors = colors,
                                                    weightFmt = weightFmt,
                                                    isOnlyVoided = isOnlyVoided
                                                )
                                            }
                                            Box(modifier = Modifier.width(340.dp)) {
                                                ProfitAndLossCard(
                                                    calc = calc,
                                                    colors = colors,
                                                    includeWageInProfit = includeWageInProfit,
                                                    onIncludeWageChange = { includeWageInProfit = it },
                                                    includeMeltPnLInProfit = includeMeltPnLInProfit,
                                                    onIncludeMeltPnLChange = { includeMeltPnLInProfit = it },
                                                    isOnlyVoided = isOnlyVoided
                                                )
                                            }
                                            Box(modifier = Modifier.width(340.dp)) {
                                                LiquidityClaimsCard(
                                                    calc = calc,
                                                    colors = colors,
                                                    isOnlyVoided = isOnlyVoided
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (calc.unbarcodedItems.isNotEmpty()) {
                                UnbarcodedItemsCard(calc = calc, colors = colors, weightFmt = weightFmt)
                            }

                            // فضای تنفس در انتهای اسکرول
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GoldWeightBalanceCard(
    calc: GoldBalanceResult,
    colors: com.example.ui.theme.AppColors,
    weightFmt: DecimalFormat,
    isOnlyVoided: Boolean
) {
    val card1Bg = if (colors.isDark) {
        Brush.verticalGradient(listOf(Color(0xFF26200B), colors.cardBackground))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFFFFBEB), Color(0xFFFEF3C7).copy(alpha = 0.5f)))
    }
    val card1Border = if (colors.isDark) GoldPrimary.copy(alpha = 0.5f) else Color(0xFFD97706)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(card1Bg)
            .border(1.dp, card1Border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val headerConfiguration = LocalConfiguration.current
        val isCompactPortraitCard = headerConfiguration.orientation == Configuration.ORIENTATION_PORTRAIT && headerConfiguration.screenWidthDp < 550
        val countBadgeText = if (isOnlyVoided) {
            "${PersianFormatters.toPersianDigits(calc.voidedInvoicesCount.toString())} فاکتور ابطال‌شده"
        } else if (calc.voidedInvoicesCount > 0 || calc.voidedNetGoldWeightTotal > 0) {
            "${PersianFormatters.toPersianDigits(calc.activeInvoicesCount.toString())} فروش قطعی | ${PersianFormatters.toPersianDigits(calc.voidedInvoicesCount.toString())} مرجوعی"
        } else {
            "${PersianFormatters.toPersianDigits(calc.invoicesCount.toString())} فاکتور ثبت شده"
        }
        val countBadgeColor = if (isOnlyVoided) Color(0xFFEF4444) else (if (colors.isDark) GoldPrimary else Color(0xFFB45309))

        if (isCompactPortraitCard) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.Scale,
                        contentDescription = null,
                        tint = if (colors.isDark) GoldPrimary else Color(0xFFB45309),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "ترازنامه وزنی طلا",
                        color = if (colors.isDark) GoldPrimary else Color(0xFF92400E),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = countBadgeText,
                    color = countBadgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false).padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.Scale,
                        contentDescription = null,
                        tint = if (colors.isDark) GoldPrimary else Color(0xFFB45309),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "ترازنامه وزنی طلا",
                        color = if (colors.isDark) GoldPrimary else Color(0xFF92400E),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = countBadgeText,
                    color = countBadgeColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }

        val metricBoxBg = if (colors.isDark) {
            if (isOnlyVoided) Color(0xFF450A0A) else Color(0xFF322605)
        } else {
            if (isOnlyVoided) Color(0xFFFEF2F2) else Color(0xFFFFFDF5)
        }
        val metricBoxBorder = if (isOnlyVoided) Color(0xFFEF4444) else (if (colors.isDark) GoldPrimary else Color(0xFFD97706).copy(alpha = 0.6f))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(metricBoxBg)
                .border(1.dp, metricBoxBorder.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            val subtitleColor = if (isOnlyVoided) Color(0xFFDC2626) else (if (colors.isDark) colors.textSecondary else Color(0xFF92400E))
            val netWeightColor = if (isOnlyVoided) Color(0xFFB91C1C) else (if (colors.isDark) Color(0xFFFFFBEB) else Color(0xFF451A03))
            val mesghal17Color = if (isOnlyVoided) Color(0xFFDC2626) else (if (colors.isDark) GoldPrimary else Color(0xFFB45309))
            val mesghal18Color = if (colors.isDark) colors.textPrimary else Color(0xFF78350F)

            val configuration = LocalConfiguration.current
            val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

            if (isPortrait) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = if (isOnlyVoided) "وزن خالص طلای مرجوع‌شده (برگشتی به انبار)" else "وزن خالص طلای فروخته شده (فروش قطعی نهایی)",
                            color = subtitleColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${PersianFormatters.toPersianDigits(weightFmt.format(calc.netGoldWeightTotal))} گرم",
                            color = netWeightColor,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                    HorizontalDivider(color = metricBoxBorder.copy(alpha = 0.3f))
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                        Text(
                            text = "معادل مظنه (۱۷ عیار): ${PersianFormatters.toPersianDigits(String.format("%.3f", calc.mesghal17kEquivalent))} مثقال",
                            color = mesghal17Color,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.End
                        )
                        Text(
                            text = "معادل مثقال ۱۸ عیار: ${PersianFormatters.toPersianDigits(String.format("%.3f", calc.mesghal18kEquivalent))} مثقال",
                            color = mesghal18Color,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = if (isOnlyVoided) "وزن خالص طلای مرجوع‌شده (برگشتی به انبار)" else "وزن خالص طلای فروخته شده (فروش قطعی نهایی)",
                            color = subtitleColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${PersianFormatters.toPersianDigits(weightFmt.format(calc.netGoldWeightTotal))} گرم",
                            color = netWeightColor,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "معادل مظنه (۱۷ عیار): ${PersianFormatters.toPersianDigits(String.format("%.3f", calc.mesghal17kEquivalent))} مثقال",
                            color = mesghal17Color,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "معادل مثقال ۱۸ عیار: ${PersianFormatters.toPersianDigits(String.format("%.3f", calc.mesghal18kEquivalent))} مثقال",
                            color = mesghal18Color,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (!isOnlyVoided && calc.voidedInvoicesCount > 0) {
            val voidedBoxBg = if (colors.isDark) Color(0xFFEF4444).copy(alpha = 0.12f) else Color(0xFFFEF2F2)
            val voidedBoxBorder = if (colors.isDark) Color(0xFFEF4444).copy(alpha = 0.35f) else Color(0xFFFCA5A5)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(voidedBoxBg)
                    .border(1.dp, voidedBoxBorder, RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                val configuration = LocalConfiguration.current
                val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isPortrait) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                                Text(
                                    text = "طلای مرجوعی و ابطال‌شده (${PersianFormatters.toPersianDigits(calc.voidedInvoicesCount.toString())} فاکتور/قلم کسر شده)",
                                    color = Color(0xFFDC2626),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "- ${PersianFormatters.toPersianDigits(weightFmt.format(calc.voidedNetGoldWeightTotal))} گرم ۱۸",
                                color = Color(0xFFDC2626),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.End
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                                Text(
                                    text = "طلای مرجوعی و ابطال‌شده (${PersianFormatters.toPersianDigits(calc.voidedInvoicesCount.toString())} فاکتور/قلم کسر شده)",
                                    color = Color(0xFFDC2626),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "- ${PersianFormatters.toPersianDigits(weightFmt.format(calc.voidedNetGoldWeightTotal))} گرم ۱۸",
                                color = Color(0xFFDC2626),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                    val voidDispositionText = buildString {
                        append("معادل مظنه ۱۷: ${PersianFormatters.toPersianDigits(String.format("%.3f", calc.voidedMesghal17kEquivalent))} مثقال")
                        if (calc.voidedRefundTotal > 0L) {
                            append(" | استرداد وجه: ${PersianFormatters.formatCurrency(calc.voidedRefundTotal)} تومان")
                        }
                        if (calc.voidedCreditIssuedTotal > 0L) {
                            append(" | ثبت اعتبار خرید: ${PersianFormatters.formatCurrency(calc.voidedCreditIssuedTotal)} تومان")
                        }
                        if (calc.voidedDebtOffsetTotal > 0L) {
                            append(" | تهاتر با بدهی: ${PersianFormatters.formatCurrency(calc.voidedDebtOffsetTotal)} تومان")
                        }
                    }
                    Text(
                        text = voidDispositionText,
                        color = if (colors.isDark) Color(0xFFFCA5A5) else Color(0xFF991B1B),
                        fontSize = 10.5.sp
                    )
                    Text(
                        text = "موازنه ریاضی: ${PersianFormatters.toPersianDigits(weightFmt.format(calc.totalInitialNetWeight))} گرم اولیه - ${PersianFormatters.toPersianDigits(weightFmt.format(calc.voidedNetGoldWeightTotal))} گرم مرجوعی = ${PersianFormatters.toPersianDigits(weightFmt.format(calc.netGoldWeightTotal))} گرم خالص خروجی طلا",
                        color = colors.textSecondary,
                        fontSize = 10.sp
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!isOnlyVoided && (calc.voidedInvoicesCount > 0 || calc.voidedNetGoldWeightTotal > 0)) {
                BalanceRowItem(
                    label = "وزن ناخالص کل اولیه فاکتورها (قبل از مرجوعی)",
                    value = "${PersianFormatters.toPersianDigits(weightFmt.format(calc.totalInitialGrossWeight))} گرم",
                    colors = colors
                )
                BalanceRowItem(
                    label = "کسر سنگ و نگین و ناخالصی کل",
                    value = "- ${PersianFormatters.toPersianDigits(weightFmt.format(calc.totalInitialStoneDeduction))} گرم",
                    colors = colors,
                    valueColor = Color(0xFFDC2626)
                )
                BalanceRowItem(
                    label = "کسر طلای مرجوعی و ابطال‌شده (برگشتی به انبار)",
                    value = "- ${PersianFormatters.toPersianDigits(weightFmt.format(calc.voidedNetGoldWeightTotal))} گرم",
                    colors = colors,
                    valueColor = Color(0xFFDC2626),
                    isBold = true
                )
                BalanceRowItem(
                    label = "وزن خالص طلای فروخته شده (فروش قطعی نهایی)",
                    value = "= ${PersianFormatters.toPersianDigits(weightFmt.format(calc.netGoldWeightTotal))} گرم",
                    colors = colors,
                    valueColor = if (colors.isDark) GoldPrimary else Color(0xFF92400E),
                    isBold = true
                )
            } else {
                BalanceRowItem(
                    label = if (isOnlyVoided) "وزن ناخالص کل اقلام مرجوعی" else "وزن ناخالص کل کالاها (فروش قطعی)",
                    value = "${PersianFormatters.toPersianDigits(weightFmt.format(calc.grossWeightTotal))} گرم",
                    colors = colors
                )
                BalanceRowItem(
                    label = "کسر سنگ و نگین و ناخالصی",
                    value = "- ${PersianFormatters.toPersianDigits(weightFmt.format(calc.stoneDeductionTotal))} گرم",
                    colors = colors,
                    valueColor = Color(0xFFDC2626)
                )
            }

            BalanceRowItem(
                label = "میانگین نرخ هر گرم طلا",
                value = "${PersianFormatters.formatCurrency(calc.weightedAvgPricePerGram)} تومان",
                colors = colors
            )
            if (calc.coinsCountTotal > 0) {
                BalanceRowItem(
                    label = "تعداد مسکوکات استاندارد فروخته شده (سکه)",
                    value = "${PersianFormatters.toPersianDigits(calc.coinsCountTotal.toString())} عدد",
                    colors = colors,
                    valueColor = if (colors.isDark) GoldPrimary else Color(0xFFB45309),
                    isBold = true
                )
            }
            BalanceRowItem(
                label = if (isOnlyVoided) "ارزش طلای مرجوعی (پایه خام)" else "ارزش وزنی طلای خام پایه (بدون اجرت و سود)",
                value = "${PersianFormatters.formatCurrency(calc.rawGoldValueTotal)} تومان",
                colors = colors,
                isBold = true
            )
        }

        if (calc.meltBatchesCount > 0) {
            val meltBoxBg = if (colors.isDark) Color(0xFFF97316).copy(alpha = 0.12f) else Color(0xFFFFF7ED)
            val meltBoxBorder = if (colors.isDark) Color(0xFFF97316).copy(alpha = 0.45f) else Color(0xFFFB923C)
            val meltAccentColor = if (colors.isDark) Color(0xFFFB923C) else Color(0xFFC2410C)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(meltBoxBg)
                    .border(1.dp, meltBoxBorder, RoundedCornerShape(12.dp))
                    .padding(11.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocalFireDepartment,
                                contentDescription = null,
                                tint = meltAccentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "تراز وزنی ذوب مرجوعی‌ها و آبشده",
                                color = meltAccentColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Text(
                            text = "${PersianFormatters.toPersianDigits(calc.meltBatchesCount.toString())} بوته (${PersianFormatters.toPersianDigits(calc.meltSourceItemsCount.toString())} قطعه)",
                            color = meltAccentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (calc.inMeltingBatchesCount > 0) {
                        BalanceRowItem(
                            label = "طلای معلق در کوره ذوب (${PersianFormatters.toPersianDigits(calc.inMeltingBatchesCount.toString())} بوته در حال ذوب)",
                            value = "${PersianFormatters.toPersianDigits(weightFmt.format(calc.inMeltingWeight750Total))} گرم ۷۵۰",
                            colors = colors,
                            valueColor = meltAccentColor,
                            isBold = true
                        )
                    }
                    if (calc.completedMeltingBatchesCount > 0) {
                        val diffSign = if (calc.meltWeightDiff750Total >= 0) "+" else "-"
                        val diffColor = if (calc.meltWeightDiff750Total >= 0) {
                            if (colors.isDark) Color(0xFF34D399) else Color(0xFF047857)
                        } else Color(0xFFDC2626)

                        BalanceRowItem(
                            label = "وزن ۷۵۰ مرجوعی ارسال‌شده به کوره (تکمیل‌شده)",
                            value = "${PersianFormatters.toPersianDigits(weightFmt.format(calc.meltInputWeight750Total))} گرم ۷۵۰",
                            colors = colors
                        )
                        BalanceRowItem(
                            label = "وزن ۷۵۰ شمش آبشده استحصال‌شده (ری‌گیری)",
                            value = "${PersianFormatters.toPersianDigits(weightFmt.format(calc.meltOutputWeight750Total))} گرم ۷۵۰",
                            colors = colors,
                            valueColor = if (colors.isDark) GoldPrimary else Color(0xFF92400E),
                            isBold = true
                        )
                        BalanceRowItem(
                            label = "کسری / مازاد وزن و عیار کوره (تغییر خالص ۷۵۰)",
                            value = "$diffSign ${PersianFormatters.toPersianDigits(weightFmt.format(abs(calc.meltWeightDiff750Total)))} گرم ۷۵۰",
                            colors = colors,
                            valueColor = diffColor,
                            isBold = true
                        )
                        BalanceRowItem(
                            label = "معادل تغییر مثقالی ذوب (۱۷ / ۱۸ عیار)",
                            value = "$diffSign ${PersianFormatters.toPersianDigits(String.format("%.3f", abs(calc.meltWeightDiffMesghal17k)))} مثقال ۱۷ | ${PersianFormatters.toPersianDigits(String.format("%.3f", abs(calc.meltWeightDiffMesghal18k)))} مثقال ۱۸",
                            colors = colors,
                            valueColor = diffColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfitAndLossCard(
    calc: GoldBalanceCalculation,
    colors: com.example.ui.theme.AppColors,
    includeWageInProfit: Boolean,
    onIncludeWageChange: (Boolean) -> Unit,
    includeMeltPnLInProfit: Boolean,
    onIncludeMeltPnLChange: (Boolean) -> Unit,
    isOnlyVoided: Boolean
) {
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    val isCompactPortraitCard = isPortrait && configuration.screenWidthDp < 550

    val card2Bg = if (colors.isDark) {
        Brush.verticalGradient(listOf(Color(0xFF062817), colors.cardBackground))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFF0FDF4), Color(0xFFDCFCE7).copy(alpha = 0.5f)))
    }
    val card2Border = if (colors.isDark) EmeraldGlow.copy(alpha = 0.5f) else Color(0xFF059669)
    val card2HeaderTitle = if (colors.isDark) EmeraldGlow else Color(0xFF065F46)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(card2Bg)
            .border(1.dp, card2Border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val profitHeaderWeightText = if (calc.netProfitGoldWeightEquivalent >= 0) {
            "معادل + ${PersianFormatters.toPersianDigits(String.format("%.3f", calc.netProfitGoldWeightEquivalent))} گرم طلا"
        } else {
            "معادل - ${PersianFormatters.toPersianDigits(String.format("%.3f", abs(calc.netProfitGoldWeightEquivalent)))} گرم طلا"
        }
        val isNetPositive = calc.netOperatingProfit >= 0L

        if (isCompactPortraitCard) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.TrendingUp,
                        contentDescription = null,
                        tint = card2HeaderTitle,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "صورت دقیق سود و زیان",
                        color = card2HeaderTitle,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (!isNetPositive) Color(0xFFEF4444).copy(alpha = 0.16f)
                            else if (colors.isDark) EmeraldGlow.copy(alpha = 0.2f)
                            else Color(0xFFD1FAE5)
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = profitHeaderWeightText,
                        color = if (!isNetPositive) Color(0xFFDC2626) else if (colors.isDark) EmeraldGlow else Color(0xFF065F46),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false).padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.TrendingUp,
                        contentDescription = null,
                        tint = card2HeaderTitle,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "صورت دقیق سود و زیان",
                        color = card2HeaderTitle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (!isNetPositive) Color(0xFFEF4444).copy(alpha = 0.16f)
                            else if (colors.isDark) EmeraldGlow.copy(alpha = 0.2f)
                            else Color(0xFFD1FAE5)
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = profitHeaderWeightText,
                        color = if (!isNetPositive) Color(0xFFDC2626) else if (colors.isDark) EmeraldGlow else Color(0xFF065F46),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        val isNetProfitPositive = calc.netOperatingProfit >= 0L
        val profitBoxBg = if (!isNetProfitPositive) {
            if (colors.isDark) Color(0xFF450A0A) else Color(0xFFFEF2F2)
        } else {
            if (colors.isDark) Color(0xFF042F1A) else Color(0xFFFFFFFF)
        }
        val profitBoxBorder = if (!isNetProfitPositive) {
            Color(0xFFEF4444).copy(alpha = 0.6f)
        } else {
            if (colors.isDark) EmeraldGlow.copy(alpha = 0.4f) else Color(0xFF10B981).copy(alpha = 0.6f)
        }
        val profitValColor = if (!isNetProfitPositive) {
            if (colors.isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626)
        } else {
            if (colors.isDark) Color(0xFF34D399) else Color(0xFF065F46)
        }
        val netWeightSignedStr = if (calc.netProfitGoldWeightEquivalent >= 0) {
            "+ ${PersianFormatters.toPersianDigits(String.format("%.3f", calc.netProfitGoldWeightEquivalent))} گرم ۱۸"
        } else {
            "- ${PersianFormatters.toPersianDigits(String.format("%.3f", abs(calc.netProfitGoldWeightEquivalent)))} گرم ۱۸"
        }
        val netTitleLabel = buildString {
            append(if (isNetProfitPositive) "سود خالص عملیاتی" else "زیان خالص عملیاتی")
            append(if (includeWageInProfit) " (سود + اجرت" else " (فقط سود")
            if ((calc.completedMeltingBatchesCount > 0 || calc.manualAbshodehCount > 0) && includeMeltPnLInProfit && !isOnlyVoided) {
                append(" + تراز ذوب/آبشده)")
            } else {
                append(")")
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(profitBoxBg)
                .border(1.dp, profitBoxBorder, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            if (isPortrait) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = netTitleLabel,
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "${PersianFormatters.formatCurrency(calc.netOperatingProfit)} تومان",
                            color = profitValColor,
                            fontSize = 17.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    HorizontalDivider(color = profitBoxBorder.copy(alpha = 0.4f))
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (isNetProfitPositive) "سود وزنی طلا:" else "زیان وزنی طلا:",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            textAlign = TextAlign.End
                        )
                        Text(
                            text = netWeightSignedStr,
                            color = profitValColor,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = netTitleLabel,
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "${PersianFormatters.formatCurrency(calc.netOperatingProfit)} تومان",
                            color = profitValColor,
                            fontSize = 17.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (isNetProfitPositive) "سود وزنی طلا:" else "زیان وزنی طلا:",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                        Text(
                            text = netWeightSignedStr,
                            color = profitValColor,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        val checkboxBg = if (colors.isDark) {
            if (includeWageInProfit) Color(0xFF0F382A) else Color(0xFF1E293B)
        } else {
            if (includeWageInProfit) Color(0xFFECFDF5) else Color(0xFFF0F9FF)
        }
        val checkboxBorder = if (colors.isDark) {
            if (includeWageInProfit) Color(0xFF34D399) else Color(0xFF38BDF8)
        } else {
            if (includeWageInProfit) Color(0xFF10B981) else Color(0xFF0284C7)
        }
        val checkboxTitleColor = if (colors.isDark) {
            if (includeWageInProfit) Color(0xFF34D399) else Color(0xFF38BDF8)
        } else {
            if (includeWageInProfit) Color(0xFF047857) else Color(0xFF0369A1)
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .border(
                    width = 1.2.dp,
                    color = checkboxBorder,
                    shape = RoundedCornerShape(10.dp)
                )
                .clickable { onIncludeWageChange(!includeWageInProfit) },
            color = checkboxBg,
            shape = RoundedCornerShape(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = includeWageInProfit,
                        onCheckedChange = onIncludeWageChange,
                        colors = CheckboxDefaults.colors(
                            checkedColor = if (colors.isDark) EmeraldGlow else Color(0xFF10B981),
                            checkmarkColor = Color.White,
                            uncheckedColor = colors.textSecondary
                        )
                    )
                    Column {
                        Text(
                            text = "محاسبه درآمد اجرت ساخت در سود خالص",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = checkboxTitleColor
                        )
                        Text(
                            text = if (includeWageInProfit)
                                "اجرت ساخت (${PersianFormatters.formatCurrency(calc.wageAmountTotal)} تومان) در سود نهایی لحاظ شده است"
                            else
                                "اجرت ساخت در سود لحاظ نشده و سود فقط بر مبنای سود فروشگاه است",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        if ((calc.completedMeltingBatchesCount > 0 || calc.manualAbshodehCount > 0) && !isOnlyVoided) {
            val meltAccent = if (colors.isDark) Color(0xFFFB923C) else Color(0xFFC2410C)
            val meltToggleBg = if (colors.isDark) {
                if (includeMeltPnLInProfit) Color(0xFF2B180A) else Color(0xFF1E293B)
            } else {
                if (includeMeltPnLInProfit) Color(0xFFFFF7ED) else Color(0xFFF8FAFC)
            }
            val meltToggleBorder = if (includeMeltPnLInProfit) meltAccent else colors.cardBorder
            val manualTotalExp = calc.manualAbshodehMeltingFeeTotal + calc.manualAbshodehBurnedExpenseTotal
            val totalMeltAndManualImpact = (if (calc.completedMeltingBatchesCount > 0) calc.meltNetProfitOrLossTotal else 0L) - manualTotalExp

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(
                        width = 1.2.dp,
                        color = meltToggleBorder,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { onIncludeMeltPnLChange(!includeMeltPnLInProfit) },
                color = meltToggleBg,
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = includeMeltPnLInProfit,
                        onCheckedChange = onIncludeMeltPnLChange,
                        colors = CheckboxDefaults.colors(
                            checkedColor = Color(0xFFF97316),
                            checkmarkColor = Color.White,
                            uncheckedColor = colors.textSecondary
                        )
                    )
                    Column {
                        Text(
                            text = "لحاظ سود/زیان ذوب مرجوعی‌ها و هزینه‌های آبشده در سود خالص",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (includeMeltPnLInProfit) meltAccent else colors.textPrimary
                        )
                        val meltSign = if (totalMeltAndManualImpact >= 0) "+" else "-"
                        Text(
                            text = if (includeMeltPnLInProfit)
                                "تأثیر خالص ($meltSign ${PersianFormatters.formatCurrency(abs(totalMeltAndManualImpact))} تومان) از ${PersianFormatters.toPersianDigits(calc.completedMeltingBatchesCount.toString())} بوته ذوب و ${PersianFormatters.toPersianDigits(calc.manualAbshodehCount.toString())} آبشده دستی اعمال شد"
                            else
                                "سود/زیان ذوب و هزینه‌های آبشده دستی از جمع سود خالص این گزارش تفکیک شده است",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!isOnlyVoided && (calc.voidedInvoicesCount > 0 || calc.voidedNetGoldWeightTotal > 0 || calc.voidedProfitTotal > 0)) {
                BalanceRowItem(
                    label = "سود اولیه کل فاکتورها (۷٪ - قبل از مرجوعی)",
                    value = "+ ${PersianFormatters.formatCurrency(calc.initialProfitTotal)} تومان",
                    colors = colors,
                    labelColor = colors.textPrimary,
                    valueColor = if (colors.isDark) Color(0xFF34D399) else Color(0xFF047857),
                    isBold = true
                )
                BalanceRowItem(
                    label = if (includeWageInProfit) "درآمد اولیه اجرت ساخت (قبل از مرجوعی)" else "درآمد اولیه اجرت ساخت (تفکیک شده از سود)",
                    value = "+ ${PersianFormatters.formatCurrency(calc.initialWageTotal)} تومان (میانگین ${PersianFormatters.toPersianDigits(String.format("%.1f", calc.avgWagePercent))}٪)",
                    colors = colors,
                    labelColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                    valueColor = if (includeWageInProfit) (if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)) else (if (colors.isDark) Color(0xFFF59E0B) else Color(0xFFD97706)),
                    isBold = true
                )
                val voidedProfitAndWage = calc.voidedProfitTotal + (if (includeWageInProfit) calc.voidedWageTotal else 0L)
                BalanceRowItem(
                    label = "کسر سود و اجرت طلای مرجوعی (ابطال‌شده)",
                    value = "- ${PersianFormatters.formatCurrency(voidedProfitAndWage)} تومان",
                    colors = colors,
                    valueColor = Color(0xFFDC2626),
                    isBold = true
                )
                BalanceRowItem(
                    label = "سود و اجرت خالص فروش قطعی (پس از کسر مرجوعی)",
                    value = "= ${PersianFormatters.formatCurrency(calc.profitAmountTotal + (if (includeWageInProfit) calc.wageAmountTotal else 0L))} تومان",
                    colors = colors,
                    valueColor = if (colors.isDark) Color(0xFF34D399) else Color(0xFF047857),
                    isBold = true
                )
            } else {
                BalanceRowItem(
                    label = "سود قطعی فروشگاه (۷٪)",
                    value = "+ ${PersianFormatters.formatCurrency(calc.profitAmountTotal)} تومان (معادل ${PersianFormatters.toPersianDigits(String.format("%.2f", calc.profitGoldWeightEquivalent))} گرم)",
                    colors = colors,
                    labelColor = colors.textPrimary,
                    valueColor = if (colors.isDark) Color(0xFF34D399) else Color(0xFF047857),
                    isBold = true
                )
                BalanceRowItem(
                    label = if (includeWageInProfit) "درآمد حاصل از اجرت ساخت (لحاظ شده در سود)" else "درآمد حاصل از اجرت ساخت (تفکیک شده از سود)",
                    value = "+ ${PersianFormatters.formatCurrency(calc.wageAmountTotal)} تومان (میانگین ${PersianFormatters.toPersianDigits(String.format("%.1f", calc.avgWagePercent))}٪)",
                    colors = colors,
                    labelColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                    valueColor = if (includeWageInProfit) (if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)) else (if (colors.isDark) Color(0xFFF59E0B) else Color(0xFFD97706)),
                    isBold = true
                )
            }

            if (calc.accessoriesTotal > 0) {
                BalanceRowItem(
                    label = "درآمد متعلقات، سنگ و چرم",
                    value = "+ ${PersianFormatters.formatCurrency(calc.accessoriesTotal)} تومان",
                    colors = colors
                )
            }
            if (calc.discountTotal > 0) {
                BalanceRowItem(
                    label = "تخفیف‌های کسر شده مشتریان",
                    value = "- ${PersianFormatters.formatCurrency(calc.discountTotal)} تومان",
                    colors = colors,
                    valueColor = Color(0xFFDC2626)
                )
            }
            if (calc.meltBatchesCount > 0 || calc.manualAbshodehCount > 0) {
                HorizontalDivider(color = card2Border.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 3.dp))
            }
            if (calc.meltBatchesCount > 0) {
                val meltHdrColor = if (colors.isDark) Color(0xFFFB923C) else Color(0xFFC2410C)
                val nonFeeDrop = calc.meltStoneLossTotal + calc.meltAccessoriesLossTotal + calc.meltPurchaseWageLossTotal
                if (nonFeeDrop > 0L) {
                    val dropDesc = if (calc.meltStoneLossTotal > 0L) "سنگ، متعلقات و اجرت خرید" else "متعلقات و اجرت خرید"
                    BalanceRowItem(
                        label = "هزینه‌های سوخت‌شده در ذوب ($dropDesc)",
                        value = "- ${PersianFormatters.formatCurrency(nonFeeDrop)} تومان",
                        colors = colors,
                        valueColor = Color(0xFFDC2626)
                    )
                }
                if (calc.meltFeeTotal > 0L) {
                    BalanceRowItem(
                        label = "هزینه‌های ذوب و ری‌گیری کارگاه",
                        value = "- ${PersianFormatters.formatCurrency(calc.meltFeeTotal)} تومان",
                        colors = colors,
                        valueColor = Color(0xFFDC2626)
                    )
                }
                if (calc.completedMeltingBatchesCount > 0) {
                    val wChangeSign = if (calc.meltWeightDiffValueToman >= 0L) "+" else "-"
                    val wChangeColor = if (calc.meltWeightDiffValueToman >= 0L) {
                        if (colors.isDark) Color(0xFF34D399) else Color(0xFF047857)
                    } else Color(0xFFDC2626)
                    BalanceRowItem(
                        label = "تأثیر ریالی تغییر وزن و عیار کوره (به قیمت خرید)",
                        value = "$wChangeSign ${PersianFormatters.formatCurrency(abs(calc.meltWeightDiffValueToman))} تومان",
                        colors = colors,
                        valueColor = wChangeColor
                    )
                    val netMeltSign = if (calc.meltNetProfitOrLossTotal >= 0L) "+" else "-"
                    val netMeltColor = if (calc.meltNetProfitOrLossTotal >= 0L) {
                        if (colors.isDark) Color(0xFF34D399) else Color(0xFF047857)
                    } else Color(0xFFDC2626)
                    BalanceRowItem(
                        label = if (includeMeltPnLInProfit && !isOnlyVoided) "سود / زیان برآوردی عملیات ذوب (لحاظ‌شده در سود)" else "سود / زیان برآوردی عملیات ذوب (محاسبه‌شده جداگانه)",
                        value = "$netMeltSign ${PersianFormatters.formatCurrency(abs(calc.meltNetProfitOrLossTotal))} تومان",
                        colors = colors,
                        labelColor = meltHdrColor,
                        valueColor = netMeltColor,
                        isBold = true
                    )
                }
            }
            if (calc.manualAbshodehCount > 0) {
                if (calc.manualAbshodehBurnedExpenseTotal > 0L) {
                    BalanceRowItem(
                        label = "هزینه سوخت‌شده آبشده (ورود دستی • ${PersianFormatters.toPersianDigits(calc.manualAbshodehCount.toString())} مورد)",
                        value = "- ${PersianFormatters.formatCurrency(calc.manualAbshodehBurnedExpenseTotal)} تومان",
                        colors = colors,
                        valueColor = Color(0xFFDC2626)
                    )
                }
                if (calc.manualAbshodehMeltingFeeTotal > 0L) {
                    BalanceRowItem(
                        label = "هزینه ذوب و ری‌گیری آبشده (ورود دستی • ${PersianFormatters.toPersianDigits(calc.manualAbshodehCount.toString())} مورد)",
                        value = "- ${PersianFormatters.formatCurrency(calc.manualAbshodehMeltingFeeTotal)} تومان",
                        colors = colors,
                        valueColor = Color(0xFFDC2626)
                    )
                }
            }
            BalanceRowItem(
                label = "مالیات بر ارزش افزوده وصولی (VAT)",
                value = "${PersianFormatters.formatCurrency(calc.taxAmountTotal)} تومان",
                colors = colors,
                valueColor = if (colors.isDark) Color(0xFFF59E0B) else Color(0xFFD97706)
            )
        }
    }
}

typealias GoldBalanceResult = GoldBalanceCalculation

@Composable
private fun LiquidityClaimsCard(
    calc: GoldBalanceCalculation,
    colors: com.example.ui.theme.AppColors,
    isOnlyVoided: Boolean
) {
    val card3Bg = if (colors.isDark && colors.isGlass) {
        colors.glassCardBrush()
    } else if (colors.isDark) {
        Brush.verticalGradient(listOf(Color(0xFF0C2A38), colors.cardBackground))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFE0F2FE), Color(0xFFF0F9FF)))
    }
    val card3Border = if (colors.isDark && colors.isGlass) colors.cardBorder else if (colors.isDark) Color(0xFF0284C7).copy(alpha = 0.5f) else Color(0xFF0284C7).copy(alpha = 0.7f)
    val card3HeaderTitle = if (colors.isDark) Color(0xFF0284C7) else Color(0xFF0369A1)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(card3Bg)
            .border(1.dp, card3Border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = card3HeaderTitle, modifier = Modifier.size(18.dp))
                Text(
                    text = "تراز نقدینگی و مطالبات",
                    color = card3HeaderTitle,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "وصول: ${PersianFormatters.toPersianDigits(String.format("%.1f", calc.collectionRatePercent))}٪",
                color = card3HeaderTitle,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LinearProgressIndicator(
                progress = { (calc.collectionRatePercent / 100f).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = Color(0xFF10B981),
                trackColor = Color(0xFFEF4444).copy(alpha = 0.25f)
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!isOnlyVoided && calc.voidedInvoicesCount > 0) {
                BalanceRowItem(
                    label = "کل فروش ناخالص اولیه فاکتورها (قبل از مرجوعی)",
                    value = "${PersianFormatters.formatCurrency(calc.totalInitialRevenue)} تومان",
                    colors = colors
                )
                BalanceRowItem(
                    label = "کسر مبالغ ابطال و مرجوعی از فروش",
                    value = "- ${PersianFormatters.formatCurrency(calc.voidedRevenueTotal)} تومان",
                    colors = colors,
                    valueColor = Color(0xFFDC2626)
                )
                BalanceRowItem(
                    label = "کل فروش خالص قطعی (پس از کسر مرجوعی)",
                    value = "= ${PersianFormatters.formatCurrency(calc.totalRevenue)} تومان",
                    colors = colors,
                    isBold = true
                )
            } else {
                BalanceRowItem(
                    label = "کل فروش ناخالص فاکتورها",
                    value = "${PersianFormatters.formatCurrency(calc.totalRevenue)} تومان",
                    colors = colors,
                    isBold = true
                )
            }

            if (calc.appliedCreditTotal > 0L || calc.creditSurplusRefundedTotal > 0L) {
                BalanceRowItem(
                    label = "کل تسویه‌شده فاکتورها (نقد + اعتبار)",
                    value = "${PersianFormatters.formatCurrency(calc.totalCollected)} تومان",
                    colors = colors,
                    isBold = true
                )
                BalanceRowItem(
                    label = "دریافتی نقد و کارتخوان واقعی",
                    value = "${PersianFormatters.formatCurrency(calc.cashCollectedTotal)} تومان",
                    colors = colors,
                    valueColor = if (colors.isDark) Color(0xFF10B981) else Color(0xFF047857)
                )
                BalanceRowItem(
                    label = "کسر از محل اعتبار خرید مشتریان",
                    value = "${PersianFormatters.formatCurrency(calc.appliedCreditTotal)} تومان",
                    colors = colors,
                    valueColor = CyanAccent
                )
                if (calc.creditSurplusRefundedTotal > 0L) {
                    BalanceRowItem(
                        label = "مازاد اعتبار عودت‌داده‌شده به مشتریان",
                        value = "- ${PersianFormatters.formatCurrency(calc.creditSurplusRefundedTotal)} تومان",
                        colors = colors,
                        valueColor = Color(0xFFF59E0B)
                    )
                }
            } else {
                BalanceRowItem(
                    label = "دریافتی نقد و کارتخوان (تسویه شده)",
                    value = "${PersianFormatters.formatCurrency(calc.totalCollected)} تومان",
                    colors = colors,
                    valueColor = if (colors.isDark) Color(0xFF10B981) else Color(0xFF047857)
                )
            }
            if (calc.directCreditCashRefundTotal > 0L) {
                BalanceRowItem(
                    label = "تسویه و عودت مستقیم اعتبار/بیعانه به مشتریان",
                    value = "- ${PersianFormatters.formatCurrency(calc.directCreditCashRefundTotal)} تومان",
                    colors = colors,
                    valueColor = Color(0xFFD97706)
                )
            }
            if (calc.voidedRefundTotal > 0L) {
                BalanceRowItem(
                    label = "وجوه نقدی/بانکی استردادشده بابت مرجوعی‌ها",
                    value = "- ${PersianFormatters.formatCurrency(calc.voidedRefundTotal)} تومان",
                    colors = colors,
                    valueColor = Color(0xFFDC2626)
                )
            }
            if (calc.voidedCreditIssuedTotal > 0L) {
                BalanceRowItem(
                    label = "اعتبار خرید ثبت‌شده بابت مرجوعی‌ها",
                    value = "${PersianFormatters.formatCurrency(calc.voidedCreditIssuedTotal)} تومان",
                    colors = colors,
                    valueColor = Color(0xFFF59E0B)
                )
            }
            if (calc.voidedDebtOffsetTotal > 0L) {
                BalanceRowItem(
                    label = "تهاتر با مانده بدهی فاکتورها (بدون خروج وجه)",
                    value = "${PersianFormatters.formatCurrency(calc.voidedDebtOffsetTotal)} تومان",
                    colors = colors,
                    valueColor = if (colors.isDark) Color(0xFF818CF8) else Color(0xFF4F46E5)
                )
            }
            BalanceRowItem(
                label = "مانده طلب و اقساط وصول نشده",
                value = "${PersianFormatters.formatCurrency(calc.totalReceivable)} تومان",
                colors = colors,
                valueColor = if (calc.totalReceivable > 0L) Color(0xFFDC2626) else colors.textPrimary
            )
            BalanceRowItem(
                label = "وضعیت فاکتورها",
                value = "${PersianFormatters.toPersianDigits(calc.settledInvoicesCount.toString())} تسویه شده / ${PersianFormatters.toPersianDigits(calc.unsettledInvoicesCount.toString())} اقساطی باز",
                colors = colors
            )
        }
    }
}

@Composable
private fun UnbarcodedItemsCard(
    calc: GoldBalanceCalculation,
    colors: com.example.ui.theme.AppColors,
    weightFmt: DecimalFormat
) {
    val unbarcodedBg = if (colors.isDark) {
        Brush.verticalGradient(listOf(Color(0xFF1F1638), colors.cardBackground))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFF5F3FF), Color(0xFFEDE9FE).copy(alpha = 0.55f)))
    }
    val unbarcodedBorder = if (colors.isDark) Color(0xFFA78BFA).copy(alpha = 0.5f) else Color(0xFF7C3AED).copy(alpha = 0.65f)
    val unbarcodedAccent = if (colors.isDark) Color(0xFFC4B5FD) else Color(0xFF5B21B6)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(unbarcodedBg)
            .border(1.dp, unbarcodedBorder, RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("gold_balance_unbarcoded_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "اقلام ثبت آزاد (بدون بارکد) در ترازنامه",
                color = unbarcodedAccent,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${PersianFormatters.toPersianDigits(calc.unbarcodedItemsCount.toString())} قلم",
                color = unbarcodedAccent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black
            )
        }
        BalanceRowItem(
            label = "وزن خالص و سکه اقلام بدون بارکد",
            value = buildString {
                append("${PersianFormatters.toPersianDigits(weightFmt.format(calc.unbarcodedNetWeightTotal))} گرم")
                if (calc.unbarcodedCoinsCountTotal > 0) {
                    append(" + ${PersianFormatters.toPersianDigits(calc.unbarcodedCoinsCountTotal.toString())} سکه")
                }
            },
            colors = colors,
            isBold = true
        )
        BalanceRowItem(
            label = "جمع اجرت و سود اقلام بدون بارکد",
            value = "${PersianFormatters.formatCurrency(calc.unbarcodedWageTotal + calc.unbarcodedProfitTotal)} تومان",
            colors = colors,
            valueColor = if (colors.isDark) EmeraldGlow else Color(0xFF047857)
        )
        BalanceRowItem(
            label = "جمع کل مبلغ اقلام بدون بارکد",
            value = "${PersianFormatters.formatCurrency(calc.unbarcodedSalesTotal)} تومان",
            colors = colors,
            isBold = true
        )
        HorizontalDivider(color = unbarcodedBorder.copy(alpha = 0.35f))
        calc.unbarcodedItems.forEach { uItem ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.cardBackground.copy(alpha = 0.85f))
                    .border(0.8.dp, unbarcodedBorder.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = uItem.title,
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (uItem.isStandardCoin) {
                            "${PersianFormatters.toPersianDigits(uItem.count.toString())} عدد سکه"
                        } else {
                            "${PersianFormatters.toPersianDigits(weightFmt.format(uItem.netWeight))} گرم"
                        },
                        color = unbarcodedAccent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "فاکتور #${PersianFormatters.toPersianDigits(uItem.invoiceNumber)} • ${uItem.dateShamsi} • ${uItem.customerName}",
                    color = colors.textSecondary,
                    fontSize = 10.5.sp
                )
                Text(
                    text = uItem.description,
                    color = colors.textSecondary,
                    fontSize = 10.5.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "اجرت و سود: ${PersianFormatters.formatCurrency(uItem.wageAmount + uItem.profitAmount)} ت",
                        color = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "مبلغ: ${PersianFormatters.formatCurrency(uItem.finalPrice)} تومان",
                        color = GoldPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun BalanceRowItem(
    label: String,
    value: String,
    colors: com.example.ui.theme.AppColors,
    labelColor: Color = colors.textSecondary,
    valueColor: Color = colors.textPrimary,
    isBold: Boolean = false
) {
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    if (isPortrait) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
        ) {
            Text(
                text = label,
                color = labelColor,
                fontSize = if (isBold) 12.sp else 11.5.sp,
                fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Start
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                color = valueColor,
                fontSize = if (isBold) 13.sp else 12.sp,
                fontWeight = if (isBold) FontWeight.Black else FontWeight.Medium,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.End
            )
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = labelColor,
                fontSize = if (isBold) 12.sp else 11.5.sp,
                fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.weight(1f, fill = false),
                textAlign = TextAlign.Start
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = value,
                color = valueColor,
                fontSize = if (isBold) 13.sp else 12.sp,
                fontWeight = if (isBold) FontWeight.Black else FontWeight.Medium,
                textAlign = TextAlign.End
            )
        }
    }
}
