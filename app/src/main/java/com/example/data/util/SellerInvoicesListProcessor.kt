package com.example.data.util

import com.example.data.db.CustomerCreditEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.InvoiceInstallment
import com.example.data.model.RefundReceipt
import com.example.data.model.SalesDetailedReportSummary
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * خروجی محاسبه گزارش فروش (SalesReportModalDialog) که خارج از Main Thread تولید می‌شود (PERF-05).
 */
data class SalesReportDialogSnapshot(
    val filteredList: List<SalesInvoiceEntity>,
    val filteredDirectClosedCredits: List<CustomerCreditEntity>,
    val summary: SalesDetailedReportSummary
)

/**
 * مدل نمایشی پیش‌پردازش‌شده برای کارت فاکتور (PERF-15).
 * تمام پارس‌های JSON (itemsJson، installmentsJson، refundReceiptJson) و محاسبه روزهای باقی‌مانده
 * یک‌بار روی Dispatchers.Default انجام می‌شوند تا هنگام اسکرول یا Recomposition هیچ پارس سنگینی روی Main Thread اجرا نشود.
 * هیچ کش نامحدود یا کپی اضافه از موجودیت فاکتور نگه داشته نمی‌شود.
 */
data class InvoiceCardUiModel(
    val invoice: SalesInvoiceEntity,
    val isUnsettled: Boolean,
    val hasUnsettledInstallments: Boolean,
    val paidInstallmentsCount: Int,
    val totalInstallmentsCount: Int,
    val daysRemaining: Int,
    val isCreditVoid: Boolean,
    val isDebtOffsetVoid: Boolean,
    val weightOrCoinSummary: String,
    val formattedTime: String
)

/**
 * وضعیت یکپارچه صفحه فاکتورها شامل شمارنده تب‌ها (تک‌گذری) و لیست کارت‌های پیش‌پردازش‌شده (PERF-15).
 */
data class SellerInvoicesListSnapshot(
    val sellInvoicesCount: Int = 0,
    val buyInvoicesCount: Int = 0,
    val unsettledCount: Int = 0,
    val voidedCount: Int = 0,
    val items: List<InvoiceCardUiModel> = emptyList()
)

object SellerInvoicesListProcessor {

    fun computeSalesReportSnapshot(
        allInvoices: List<SalesInvoiceEntity>,
        allCustomerCredits: List<CustomerCreditEntity>,
        selectedTimeframe: Int,
        startOfTodayMs: Long,
        startOf7DaysMs: Long,
        startOf30DaysMs: Long,
        includeWageInProfit: Boolean
    ): SalesReportDialogSnapshot {
        val filteredList = when (selectedTimeframe) {
            1 -> allInvoices.filter { it.timestamp >= startOfTodayMs }
            2 -> allInvoices.filter { it.timestamp >= startOf7DaysMs }
            3 -> allInvoices.filter { it.timestamp >= startOf30DaysMs }
            4 -> allInvoices.filter { !it.isSettled }
            else -> allInvoices
        }

        val filteredDirectClosedCredits = if (selectedTimeframe == 4) {
            emptyList()
        } else {
            allCustomerCredits.filter { credit ->
                if (!CustomerCreditCalculator.isDirectCashClosedCredit(credit)) return@filter false
                when (selectedTimeframe) {
                    1 -> CustomerCreditCalculator.resolveDirectCashClosedTimestamp(credit) >= startOfTodayMs
                    2 -> CustomerCreditCalculator.resolveDirectCashClosedTimestamp(credit) >= startOf7DaysMs
                    3 -> CustomerCreditCalculator.resolveDirectCashClosedTimestamp(credit) >= startOf30DaysMs
                    else -> true
                }
            }
        }

        val summary = SalesDetailedReportSummary.calculate(
            invoices = filteredList,
            includeWageInProfit = includeWageInProfit,
            directClosedCredits = filteredDirectClosedCredits
        )

        return SalesReportDialogSnapshot(
            filteredList = filteredList,
            filteredDirectClosedCredits = filteredDirectClosedCredits,
            summary = summary
        )
    }

    suspend fun computeSalesReportSnapshotAsync(
        allInvoices: List<SalesInvoiceEntity>,
        allCustomerCredits: List<CustomerCreditEntity>,
        selectedTimeframe: Int,
        startOfTodayMs: Long,
        startOf7DaysMs: Long,
        startOf30DaysMs: Long,
        includeWageInProfit: Boolean
    ): SalesReportDialogSnapshot = withContext(Dispatchers.Default) {
        computeSalesReportSnapshot(
            allInvoices = allInvoices,
            allCustomerCredits = allCustomerCredits,
            selectedTimeframe = selectedTimeframe,
            startOfTodayMs = startOfTodayMs,
            startOf7DaysMs = startOf7DaysMs,
            startOf30DaysMs = startOf30DaysMs,
            includeWageInProfit = includeWageInProfit
        )
    }

    /**
     * گذر یکپارچه روی فاکتورها جهت:
     * ۱) شمارش آمار تب‌ها در یک پیمایش (بدون ۴ پیمایش جداگانه)
     * ۲) فیلتر کردن فاکتورها بر اساس تب، نوع (فروش/خرید) و جستجو
     * ۳) پیش‌پردازش اطلاعات نمایشی کارت فاکتور (InvoiceCardUiModel) بدون نگهداری کش نامحدود
     */
    fun computeSellerInvoicesListSnapshot(
        allInvoices: List<SalesInvoiceEntity>,
        searchQuery: String,
        selectedFilterTab: Int,
        selectedTypeFilter: String,
        locale: Locale = Locale.getDefault()
    ): SellerInvoicesListSnapshot {
        var sellCount = 0
        var buyCount = 0
        var unsettledCount = 0
        var voidedCount = 0

        val q = searchQuery.trim()
        val hasQuery = q.isNotEmpty()
        val timeFormat = SimpleDateFormat("HH:mm", locale)
        val matched = ArrayList<InvoiceCardUiModel>()

        for (invoice in allInvoices) {
            val isBuy = invoice.invoiceType == "BUY"
            if (isBuy) {
                buyCount++
            } else {
                sellCount++
            }
            if (invoice.isVoided) {
                voidedCount++
            } else if (!invoice.isSettled) {
                unsettledCount++
            }

            val matchesTab = when (selectedFilterTab) {
                1 -> !invoice.isSettled && !invoice.isVoided
                2 -> invoice.isSettled && !invoice.isVoided
                3 -> invoice.isVoided
                else -> true
            }
            if (!matchesTab) continue

            val matchesType = when (selectedTypeFilter) {
                "SELL" -> !isBuy
                "BUY" -> isBuy
                else -> true
            }
            if (!matchesType) continue

            if (hasQuery) {
                val matchesQuery = invoice.customerName.contains(q, ignoreCase = true) ||
                    invoice.customerPhone.contains(q) ||
                    invoice.invoiceNumber.contains(q, ignoreCase = true) ||
                    invoice.itemTitle.contains(q, ignoreCase = true) ||
                    invoice.itemsJson.contains(q, ignoreCase = true)
                if (!matchesQuery) continue
            }

            matched.add(buildCardUiModel(invoice, timeFormat))
        }

        return SellerInvoicesListSnapshot(
            sellInvoicesCount = sellCount,
            buyInvoicesCount = buyCount,
            unsettledCount = unsettledCount,
            voidedCount = voidedCount,
            items = matched
        )
    }

    suspend fun computeSellerInvoicesListSnapshotAsync(
        allInvoices: List<SalesInvoiceEntity>,
        searchQuery: String,
        selectedFilterTab: Int,
        selectedTypeFilter: String,
        locale: Locale = Locale.getDefault()
    ): SellerInvoicesListSnapshot = withContext(Dispatchers.Default) {
        computeSellerInvoicesListSnapshot(
            allInvoices = allInvoices,
            searchQuery = searchQuery,
            selectedFilterTab = selectedFilterTab,
            selectedTypeFilter = selectedTypeFilter,
            locale = locale
        )
    }

    fun buildCardUiModel(
        invoice: SalesInvoiceEntity,
        timeFormat: SimpleDateFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    ): InvoiceCardUiModel {
        val isInstallment = invoice.paymentMethod == "INSTALLMENT"
        val isUnsettled = !invoice.isSettled && !invoice.isVoided

        var paidInstallmentsCount = 0
        var totalInstallmentsCount = 0
        var hasUnpaidInstallment = false
        if (invoice.installmentsJson.isNotBlank()) {
            val installments = InvoiceInstallment.listFromJson(invoice.installmentsJson)
            totalInstallmentsCount = installments.size
            for (inst in installments) {
                if (inst.isPaid) {
                    paidInstallmentsCount++
                } else {
                    hasUnpaidInstallment = true
                }
            }
        }
        val hasUnsettledInstallments = isUnsettled &&
            (isInstallment || hasUnpaidInstallment || invoice.remainingAmount > 0L)

        val daysRemaining = if (isUnsettled && invoice.dueDateShamsi.isNotBlank() && !invoice.isVoided) {
            PersianFormatters.calculateDaysRemainingToShamsiDate(invoice.dueDateShamsi)
        } else {
            0
        }

        var isCreditVoid = false
        var isDebtOffsetVoid = false
        if (invoice.isVoided && invoice.refundReceiptJson.isNotBlank()) {
            val voidReceipt = RefundReceipt.fromJson(invoice.refundReceiptJson)
            isCreditVoid = voidReceipt?.isStoreCredit == true
            isDebtOffsetVoid = voidReceipt?.isDebtOffsetOnly == true
        }

        val weightOrCoinSummary = InvoiceGoldItem.formatWeightOrCoinSummary(
            itemsJson = invoice.itemsJson,
            goldType = invoice.goldType,
            itemTitle = invoice.itemTitle,
            grossWeight = invoice.grossWeight,
            netWeight = invoice.netGoldWeight
        )

        val formattedTime = if (invoice.timestamp > 0L) {
            PersianFormatters.toPersianDigits(timeFormat.format(Date(invoice.timestamp)))
        } else {
            ""
        }

        return InvoiceCardUiModel(
            invoice = invoice,
            isUnsettled = isUnsettled,
            hasUnsettledInstallments = hasUnsettledInstallments,
            paidInstallmentsCount = paidInstallmentsCount,
            totalInstallmentsCount = totalInstallmentsCount,
            daysRemaining = daysRemaining,
            isCreditVoid = isCreditVoid,
            isDebtOffsetVoid = isDebtOffsetVoid,
            weightOrCoinSummary = weightOrCoinSummary,
            formattedTime = formattedTime
        )
    }
}
