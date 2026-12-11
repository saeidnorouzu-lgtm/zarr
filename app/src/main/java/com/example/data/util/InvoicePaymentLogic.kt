package com.example.data.util

import com.example.data.db.CustomerCreditEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceInstallment
import com.example.data.model.RefundReceipt
import com.example.ui.components.PersianFormatters
import com.example.ui.screens.BuyPaymentSource
import kotlin.math.abs

data class InvoicePaymentSettlement(
    val paidAmount: Long,
    val remainingAmount: Long,
    val isSettled: Boolean
)

data class InvoiceBalanceSnapshot(
    val finalPrice: Long,
    val paidAmount: Long,
    val remainingAmount: Long,
    val isSettled: Boolean
)

sealed class InvoiceMutationOutcome {
    data class Success(
        val updatedInvoice: SalesInvoiceEntity,
        val appliedAmount: Long = 0L,
        val settledNow: Boolean = false,
        val paidInstallmentNumber: Int? = null
    ) : InvoiceMutationOutcome()

    data class Rejected(val message: String) : InvoiceMutationOutcome()
}

enum class InvoiceValidationAction {
    NONE,
    SWITCH_TO_CASH_TAB
}

sealed class InvoiceValidationResult {
    data object Valid : InvoiceValidationResult()
    data class Invalid(
        val title: String,
        val message: String,
        val action: InvoiceValidationAction = InvoiceValidationAction.NONE
    ) : InvoiceValidationResult()
}

object InvoicePaymentLogic {

    /**
     * در محاسبات عدد صحیح تومان ([Long])، تسویه دقیقاً زمانی برقرار است که مانده بدهی برابر با صفر (0L) باشد.
     */
    const val SETTLEMENT_TOLERANCE: Long = 0L

    fun roundToman(amount: Double): Long = MoneyMath.tomanFromDouble(amount)

    /**
     * اعتبارسنجی صریح مقادیر عددی مالی (Double): از تبدیل خاموش NaN، Infinity یا مقادیر منفی به صفر جلوگیری می‌کند.
     */
    fun validateFiniteNonNegative(value: Double, fieldName: String): Long =
        MoneyMath.validateFiniteNonNegativeToman(value, fieldName)

    fun validateFinitePositive(value: Double, fieldName: String): Long =
        MoneyMath.validateFinitePositiveToman(value, fieldName)

    fun validateNonNegative(value: Long, fieldName: String): Long =
        MoneyMath.requireNonNegativeToman(value, fieldName)

    fun validatePositive(value: Long, fieldName: String): Long =
        MoneyMath.requirePositiveToman(value, fieldName)

    fun isInstallmentPaymentMethod(paymentMethod: String): Boolean =
        paymentMethod.trim().equals("INSTALLMENT", ignoreCase = true)

    /**
     * اعتبارسنجی یکپارچه ساختار، یکتایی شناسه/شماره و تراز اقساط فاکتور در تمام مسیرهای مالی و بکاپ.
     * - برای فاکتورهای اقساطی تسویه‌نشده (`paymentMethod == "INSTALLMENT"` و `!isVoided` و `!isSettled` و `remainingAmount > 0`):
     *   وجود لیست اقساط غیرخالی با حداقل یک قسط پرداخت‌نشده و برابری دقیق جمع اقساط پرداخت‌نشده با مانده بدهی الزامی است.
     * - برای فاکتورهای غیر اقساطیِ دارای بدهی (مثل COMBINED یا STORE_CREDIT)، خالی بودن `installmentsJson` مجاز است،
     *   اما اگر اقساطی ثبت شده باشد، ساختار و تراز آن به‌صورت سخت‌گیرانه بررسی می‌شود.
     */
    fun validateInvoiceInstallmentsConsistency(
        paymentMethod: String,
        remainingAmount: Long,
        isSettled: Boolean,
        isVoided: Boolean,
        installmentsJson: String,
        invoiceLabel: String = ""
    ): List<InvoiceInstallment> {
        val labelSuffix = if (invoiceLabel.isNotBlank()) " $invoiceLabel" else ""
        val installments = InvoiceInstallment.listFromJsonStrict(installmentsJson)
        val seenIds = mutableSetOf<String>()
        val seenNumbers = mutableSetOf<Int>()
        installments.forEach { inst ->
            val cleanId = inst.id.trim()
            if (cleanId.isEmpty()) {
                throw IllegalArgumentException("شناسه قسط در فاکتور$labelSuffix نامعتبر یا خالی است.")
            }
            if (!seenIds.add(cleanId)) {
                throw IllegalArgumentException("شناسه قسط تکراری در فاکتور$labelSuffix.")
            }
            if (inst.installmentNumber <= 0) {
                throw IllegalArgumentException("شماره قسط در فاکتور$labelSuffix باید عددی مثبت باشد.")
            }
            if (!seenNumbers.add(inst.installmentNumber)) {
                throw IllegalArgumentException("شماره قسط تکراری (${inst.installmentNumber}) در فاکتور$labelSuffix.")
            }
            validateNonNegative(inst.amount, "مبلغ قسط شماره ${inst.installmentNumber}")
        }

        if (isVoided) {
            return installments
        }

        if (isSettled || remainingAmount == 0L) {
            if (installments.any { !it.isPaid }) {
                throw IllegalArgumentException("فاکتور تسویه‌شده$labelSuffix نباید قسط پرداخت‌نشده داشته باشد.")
            }
            return installments
        }

        val requiresInstallments = isInstallmentPaymentMethod(paymentMethod)
        if (installments.isEmpty()) {
            if (requiresInstallments) {
                throw IllegalArgumentException(
                    "فاکتور اقساطی$labelSuffix با مانده بدهی (${PersianFormatters.formatCurrency(remainingAmount)} ت) باید حداقل یک قسط پرداخت‌نشده معتبر داشته باشد."
                )
            }
            return emptyList()
        }

        val unpaid = installments.filter { !it.isPaid }
        if (unpaid.isEmpty()) {
            throw IllegalArgumentException(
                "با وجود مانده بدهی در فاکتور$labelSuffix (${PersianFormatters.formatCurrency(remainingAmount)} ت)، هیچ قسط پرداخت‌نشده‌ای در برنامه اقساط وجود ندارد."
            )
        }

        val unpaidSum = unpaid.sumOf { it.amount }
        if (unpaidSum != remainingAmount) {
            throw IllegalArgumentException(
                "جمع اقساط پرداخت‌نشده فاکتور$labelSuffix ($unpaidSum) با مانده بدهی ($remainingAmount) برابر نیست."
            )
        }
        return installments
    }

    /**
     * منبع واحد محاسبه مانده و وضعیت تسویه یک فاکتور موجود بر اساس مبلغ نهایی و پرداخت‌شده.
     */
    fun computeInvoiceBalanceSnapshot(invoice: SalesInvoiceEntity): InvoiceBalanceSnapshot {
        val safeFinal = validateNonNegative(invoice.finalPrice, "مبلغ کل فاکتور")
        val rawPaid = validateNonNegative(invoice.paidAmount, "مبلغ پرداخت‌شده")
        if (rawPaid > safeFinal) {
            throw IllegalArgumentException("مبلغ پرداخت‌شده فاکتور از مبلغ نهایی بیشتر است.")
        }
        val rawRemaining = (safeFinal - rawPaid).coerceAtLeast(0L)
        val settled = rawRemaining == 0L
        return InvoiceBalanceSnapshot(
            finalPrice = safeFinal,
            paidAmount = if (settled) safeFinal else rawPaid,
            remainingAmount = if (settled) 0L else rawRemaining,
            isSettled = settled
        )
    }

    /**
     * اعتبارسنجی یکپارچه تراز مالی (مبلغ نهایی، پرداختی، مانده ذخیره‌شده، وضعیت تسویه)
     * و ساختار/تراز اقساط فاکتور پیش از اعمال تغییر و پس از محاسبه خروجی نهایی.
     */
    fun validateInvoiceFinancialAndInstallmentState(
        invoice: SalesInvoiceEntity,
        invoiceLabel: String = invoice.invoiceNumber
    ): Pair<InvoiceBalanceSnapshot, List<InvoiceInstallment>> {
        val labelSuffix = if (invoiceLabel.isNotBlank()) " $invoiceLabel" else ""
        val snap = computeInvoiceBalanceSnapshot(invoice)
        val storedRemaining = validateNonNegative(invoice.remainingAmount, "مانده بدهی فاکتور$labelSuffix")
        if (storedRemaining != snap.remainingAmount) {
            throw IllegalArgumentException(
                "مانده بدهی ذخیره‌شده فاکتور$labelSuffix (${PersianFormatters.formatCurrency(storedRemaining)} ت) با مانده واقعی (${PersianFormatters.formatCurrency(snap.remainingAmount)} ت) همخوانی ندارد."
            )
        }
        if (invoice.isSettled != snap.isSettled) {
            throw IllegalArgumentException(
                "وضعیت تسویه فاکتور$labelSuffix با مانده واقعی بدهی (${PersianFormatters.formatCurrency(snap.remainingAmount)} ت) همخوانی ندارد."
            )
        }
        val validatedInstallments = validateInvoiceInstallmentsConsistency(
            paymentMethod = invoice.paymentMethod,
            remainingAmount = snap.remainingAmount,
            isSettled = snap.isSettled,
            isVoided = invoice.isVoided,
            installmentsJson = invoice.installmentsJson,
            invoiceLabel = invoiceLabel
        )
        return snap to validatedInstallments
    }

    /**
     * منبع واحد و قطعی محاسبه مبلغ تسویه‌شده، مانده بدهی و وضعیت تسویه هنگام صدور یا بازسنجی فاکتور.
     * - مانده بدهی همیشه به‌صورت قطعی از (مبلغ نهایی - مبلغ تسویه‌شده) محاسبه می‌شود و به passedRemainingAmount مستقل وابسته نیست.
     * - مقادیر منفی یا پرداخت مازاد غیرمجاز با خطای صریح متوقف می‌شوند.
     */
    fun resolveInvoicePaymentSettlement(
        isBuyMode: Boolean,
        hasCreditApplied: Boolean,
        paymentMethod: String,
        finalPrice: Long,
        passedPaidAmount: Long,
        passedRemainingAmount: Long,
        passedIsSettled: Boolean,
        effectiveAppliedCredit: Long
    ): InvoicePaymentSettlement {
        val safeFinal = validateNonNegative(finalPrice, "مبلغ کل فاکتور")
        val safePassedPaid = validateNonNegative(passedPaidAmount, "مبلغ پرداخت‌شده")
        validateNonNegative(passedRemainingAmount, "مانده بدهی")
        val safeCredit = if (hasCreditApplied) {
            validateNonNegative(effectiveAppliedCredit, "اعتبار مصرف‌شده")
        } else {
            0L
        }

        if (isBuyMode) {
            return InvoicePaymentSettlement(
                paidAmount = safeFinal,
                remainingAmount = 0L,
                isSettled = true
            )
        }

        if (safePassedPaid > safeFinal) {
            throw IllegalArgumentException(
                "مبلغ پرداختی (${PersianFormatters.formatCurrency(safePassedPaid)} ت) نمی‌تواند از مبلغ نهایی فاکتور (${PersianFormatters.formatCurrency(safeFinal)} ت) بیشتر باشد."
            )
        }

        if (hasCreditApplied && paymentMethod == "STORE_CREDIT") {
            val creditPaid = safeCredit.coerceAtMost(safeFinal)
            val rem = (safeFinal - creditPaid).coerceAtLeast(0L)
            val settled = rem == 0L
            return InvoicePaymentSettlement(
                paidAmount = if (settled) safeFinal else creditPaid,
                remainingAmount = if (settled) 0L else rem,
                isSettled = settled
            )
        }

        if (paymentMethod == "INSTALLMENT") {
            val creditPortion = safeCredit.coerceAtMost(safeFinal)
            val actualPaid = maxOf(safePassedPaid, creditPortion).coerceAtMost(safeFinal)
            val actualRemaining = (safeFinal - actualPaid).coerceAtLeast(0L)
            val actualSettled = actualRemaining == 0L
            return InvoicePaymentSettlement(
                paidAmount = if (actualSettled) safeFinal else actualPaid,
                remainingAmount = if (actualSettled) 0L else actualRemaining,
                isSettled = actualSettled
            )
        }

        val creditPortion = safeCredit.coerceAtMost(safeFinal)
        val actualPaid = when {
            safePassedPaid > 0L -> maxOf(safePassedPaid, creditPortion).coerceAtMost(safeFinal)
            creditPortion > 0L -> creditPortion
            paymentMethod == "COMBINED" -> 0L
            safeFinal == 0L -> 0L
            else -> safeFinal
        }
        val actualRemaining = (safeFinal - actualPaid).coerceAtLeast(0L)
        val actualSettled = actualRemaining == 0L
        return InvoicePaymentSettlement(
            paidAmount = if (actualSettled) safeFinal else actualPaid,
            remainingAmount = if (actualSettled) 0L else actualRemaining,
            isSettled = actualSettled
        )
    }

    /**
     * همگام‌سازی دقیق جمع مبالغ اقساط تسویه‌نشده با مانده واقعی بدهی فاکتور (تومان صحیح).
     * وقتی [allowAutoMarkPaid] برابر `false` است، تغییر وضعیت خودکار قسط به پرداخت‌شده مجاز نیست و لیست خالی یا تماماً پرداخت‌شده برای بدهی مثبت رد می‌شود.
     */
    fun reconcileUnpaidInstallmentsToRemaining(
        installments: List<InvoiceInstallment>,
        targetRemaining: Long,
        paymentMethodForAutoPaid: String = "POS",
        todayShamsi: String = "",
        nowTs: Long = 0L,
        allowAutoMarkPaid: Boolean = false
    ): List<InvoiceInstallment> {
        val safeTarget = validateNonNegative(targetRemaining, "مانده بدهی اقساط")
        if (installments.isEmpty()) {
            if (safeTarget > 0L) {
                throw IllegalArgumentException(
                    "لیست اقساط برای مانده بدهی (${PersianFormatters.formatCurrency(safeTarget)} ت) نمی‌تواند خالی باشد."
                )
            }
            return emptyList()
        }
        val mutable = installments.toMutableList()
        val unpaidIndices = mutable.indices.filter { !mutable[it].isPaid }

        if (safeTarget == 0L) {
            if (unpaidIndices.isNotEmpty() && !allowAutoMarkPaid) {
                throw IllegalArgumentException(
                    "تسویه خودکار اقساط پرداخت‌نشده بدون ثبت عملیات تسویه مجاز نیست."
                )
            }
            for (i in unpaidIndices) {
                mutable[i] = mutable[i].copy(
                    isPaid = true,
                    paidDateShamsi = todayShamsi.ifBlank { mutable[i].paidDateShamsi },
                    paidTimestamp = if (nowTs > 0L) nowTs else mutable[i].paidTimestamp,
                    paymentMethod = paymentMethodForAutoPaid
                )
            }
            return mutable
        }

        if (unpaidIndices.isEmpty()) {
            throw IllegalArgumentException(
                "با وجود مانده بدهی (${PersianFormatters.formatCurrency(safeTarget)} ت)، قسط پرداخت‌نشده‌ای برای تراز وجود ندارد."
            )
        }

        unpaidIndices.forEach { idx ->
            validateNonNegative(mutable[idx].amount, "مبلغ قسط شماره ${mutable[idx].installmentNumber}")
        }

        val unpaidSum = unpaidIndices.sumOf { mutable[it].amount }
        val drift = safeTarget - unpaidSum
        if (drift > 0L) {
            val lastIdx = unpaidIndices.last()
            mutable[lastIdx] = mutable[lastIdx].copy(
                amount = mutable[lastIdx].amount + drift
            )
        } else if (drift < 0L) {
            var excess = -drift
            for (idx in unpaidIndices) {
                if (excess <= 0L) break
                val cur = mutable[idx]
                val curAmt = cur.amount
                if (excess >= curAmt) {
                    if (!allowAutoMarkPaid) {
                        throw IllegalArgumentException(
                            "کسر مازاد مبلغ از اقساط نیازمند تایید تسویه خودکار قسط است؛ لطفاً برنامه اقساط را اصلاح کنید."
                        )
                    }
                    excess -= curAmt
                    mutable[idx] = cur.copy(
                        isPaid = true,
                        paidDateShamsi = todayShamsi.ifBlank { cur.paidDateShamsi },
                        paidTimestamp = if (nowTs > 0L) nowTs else cur.paidTimestamp,
                        paymentMethod = paymentMethodForAutoPaid
                    )
                } else {
                    mutable[idx] = cur.copy(
                        amount = (curAmt - excess).coerceAtLeast(0L)
                    )
                    excess = 0L
                }
            }
        }
        return mutable
    }

    /**
     * تسویه کامل مانده بدهی یک فاکتور با اعتبارسنجی و همگام‌سازی اقساط
     */
    fun applyFullSettlement(
        invoice: SalesInvoiceEntity,
        paymentMethod: String,
        bankAccountInfo: String,
        settlementDetailNote: String,
        todayShamsi: String,
        nowTs: Long
    ): InvoiceMutationOutcome {
        if (invoice.isVoided) {
            return InvoiceMutationOutcome.Rejected("⛔ امکان تسویه فاکتور باطل‌شده وجود ندارد.")
        }
        val (snap, parsedInstallments) = try {
            validateInvoiceFinancialAndInstallmentState(invoice)
        } catch (e: IllegalArgumentException) {
            return InvoiceMutationOutcome.Rejected("⛔ ${e.message}")
        }
        if (snap.isSettled || snap.remainingAmount <= 0L) {
            return InvoiceMutationOutcome.Rejected("این فاکتور قبلاً به طور کامل تسویه شده است.")
        }

        val updatedInstallments = try {
            reconcileUnpaidInstallmentsToRemaining(
                installments = parsedInstallments,
                targetRemaining = 0L,
                paymentMethodForAutoPaid = paymentMethod,
                todayShamsi = todayShamsi,
                nowTs = nowTs,
                allowAutoMarkPaid = true
            )
        } catch (e: IllegalArgumentException) {
            return InvoiceMutationOutcome.Rejected("⛔ ${e.message}")
        }
        val updatedJson = if (updatedInstallments.isNotEmpty()) {
            InvoiceInstallment.listToJson(updatedInstallments)
        } else {
            invoice.installmentsJson
        }

        val methodSummary = settlementDetailNote.trim().ifBlank {
            when (paymentMethod) {
                "DEPOSIT" -> if (bankAccountInfo.isNotBlank()) "واریزی به ($bankAccountInfo)" else "واریزی به حساب"
                "CASH" -> "نقدی"
                "THIRD_PARTY" -> if (bankAccountInfo.isNotBlank()) "واریز شخص ثالث ($bankAccountInfo)" else "واریز شخص ثالث"
                "COMBINED" -> "پرداخت ترکیبی"
                else -> if (bankAccountInfo.isNotBlank()) "کارتخوان ($bankAccountInfo)" else "کارتخوان"
            }
        }
        val settlementNote = "تسویه کامل مانده (${PersianFormatters.formatCurrency(snap.remainingAmount)} ت - $methodSummary) در $todayShamsi"
        val existingNotes = invoice.notes.trim()
        val newNotes = if (existingNotes.isBlank()) settlementNote else "$existingNotes | $settlementNote"

        val updatedInvoice = invoice.copy(
            isSettled = true,
            paidAmount = snap.finalPrice,
            remainingAmount = 0L,
            installmentsJson = updatedJson,
            notes = newNotes,
            bankAccountInfo = if (bankAccountInfo.isNotBlank()) bankAccountInfo else invoice.bankAccountInfo
        )
        try {
            validateInvoiceFinancialAndInstallmentState(updatedInvoice)
        } catch (e: IllegalArgumentException) {
            return InvoiceMutationOutcome.Rejected("⛔ ${e.message}")
        }

        return InvoiceMutationOutcome.Success(
            updatedInvoice = updatedInvoice,
            appliedAmount = snap.remainingAmount,
            settledNow = true
        )
    }

    /**
     * ثبت و تسویه یک قسط از فاکتور با کنترل منبع واحد، رد پرداخت مازاد و همگام‌سازی مانده اقساط
     */
    fun applySingleInstallmentPayment(
        invoice: SalesInvoiceEntity,
        installmentId: String,
        paymentMethod: String,
        bankAccountInfo: String,
        todayShamsi: String,
        nowTs: Long
    ): InvoiceMutationOutcome {
        if (invoice.isVoided) {
            return InvoiceMutationOutcome.Rejected("⛔ امکان ثبت پرداخت قسط روی فاکتور باطل‌شده وجود ندارد.")
        }
        val (snap, validatedInstallments) = try {
            validateInvoiceFinancialAndInstallmentState(invoice)
        } catch (e: IllegalArgumentException) {
            return InvoiceMutationOutcome.Rejected("⛔ ${e.message}")
        }
        if (snap.isSettled || snap.remainingAmount <= 0L) {
            return InvoiceMutationOutcome.Rejected("⛔ این فاکتور قبلاً به طور کامل تسویه شده است.")
        }

        val list = validatedInstallments.toMutableList()
        val targetIndex = list.indexOfFirst { it.id == installmentId }
        if (targetIndex == -1) {
            return InvoiceMutationOutcome.Rejected("⛔ قسط انتخاب‌شده یافت نشد.")
        }
        val target = list[targetIndex]
        if (target.isPaid) {
            return InvoiceMutationOutcome.Rejected("این قسط قبلاً تسویه شده است.")
        }

        val installmentAmount = try {
            validatePositive(target.amount, "مبلغ قسط")
        } catch (e: IllegalArgumentException) {
            return InvoiceMutationOutcome.Rejected("⛔ ${e.message}")
        }

        if (installmentAmount > snap.remainingAmount) {
            return InvoiceMutationOutcome.Rejected(
                "⛔ مبلغ این قسط (${PersianFormatters.formatCurrency(installmentAmount)} ت) از مانده بدهی فاکتور (${PersianFormatters.formatCurrency(snap.remainingAmount)} ت) بیشتر است. لطفاً ابتدا مبالغ اقساط را تراز کنید."
            )
        }

        val effectivePaid = installmentAmount
        list[targetIndex] = target.copy(
            isPaid = true,
            paidDateShamsi = todayShamsi,
            paidTimestamp = nowTs,
            paymentMethod = paymentMethod
        )

        val settlement = resolveInvoicePaymentSettlement(
            isBuyMode = false,
            hasCreditApplied = false,
            paymentMethod = "INSTALLMENT",
            finalPrice = snap.finalPrice,
            passedPaidAmount = (snap.paidAmount + effectivePaid).coerceAtMost(snap.finalPrice),
            passedRemainingAmount = 0L,
            passedIsSettled = false,
            effectiveAppliedCredit = 0L
        )

        val reconciledList = try {
            reconcileUnpaidInstallmentsToRemaining(
                installments = list,
                targetRemaining = settlement.remainingAmount,
                paymentMethodForAutoPaid = paymentMethod,
                todayShamsi = todayShamsi,
                nowTs = nowTs,
                allowAutoMarkPaid = true
            )
        } catch (e: IllegalArgumentException) {
            return InvoiceMutationOutcome.Rejected("⛔ ${e.message}")
        }
        val updatedJson = InvoiceInstallment.listToJson(reconciledList)

        val methodLabel = when (paymentMethod) {
            "DEPOSIT" -> if (bankAccountInfo.isNotBlank()) bankAccountInfo else "واریزی به حساب"
            "THIRD_PARTY" -> if (bankAccountInfo.isNotBlank()) bankAccountInfo else "واریز شخص ثالث"
            "COMBINED" -> if (bankAccountInfo.isNotBlank()) "ترکیبی ($bankAccountInfo)" else "پرداخت ترکیبی"
            "CASH" -> "نقدی"
            else -> if (bankAccountInfo.isNotBlank()) bankAccountInfo else "کارتخوان"
        }
        val existingNotes = invoice.notes.trim()
        val paymentNote = "تسویه قسط ${PersianFormatters.toPersianDigits(target.installmentNumber.toString())} (${PersianFormatters.formatCurrency(effectivePaid)} ت - $methodLabel) در $todayShamsi"
        val newNotes = if (existingNotes.isBlank()) paymentNote else "$existingNotes | $paymentNote"

        val nextUnpaid = reconciledList.firstOrNull { !it.isPaid }
        val nextDueShamsi = if (settlement.isSettled) "" else (nextUnpaid?.dueDateShamsi ?: invoice.dueDateShamsi)
        val nextDueTimestamp = if (settlement.isSettled) 0L else (nextUnpaid?.dueTimestamp ?: invoice.dueTimestamp)

        val updatedInvoice = invoice.copy(
            paidAmount = settlement.paidAmount,
            remainingAmount = settlement.remainingAmount,
            isSettled = settlement.isSettled,
            installmentsJson = updatedJson,
            notes = newNotes,
            dueDateShamsi = nextDueShamsi,
            dueTimestamp = nextDueTimestamp
        )
        try {
            validateInvoiceFinancialAndInstallmentState(updatedInvoice)
        } catch (e: IllegalArgumentException) {
            return InvoiceMutationOutcome.Rejected("⛔ ${e.message}")
        }

        return InvoiceMutationOutcome.Success(
            updatedInvoice = updatedInvoice,
            appliedAmount = effectivePaid,
            settledNow = settlement.isSettled,
            paidInstallmentNumber = target.installmentNumber
        )
    }

    /**
     * ثبت واریزی جدید روی فاکتور با رد صریح مبالغ نامعتبر یا مازاد بر مانده بدهی و همگام‌سازی اقساط
     */
    fun applyAddedPayment(
        invoice: SalesInvoiceEntity,
        addedAmount: Long,
        paymentMethod: String,
        bankAccountInfo: String,
        todayShamsi: String,
        nowTs: Long
    ): InvoiceMutationOutcome {
        if (invoice.isVoided) {
            return InvoiceMutationOutcome.Rejected("⛔ امکان ثبت واریزی روی فاکتور باطل‌شده وجود ندارد.")
        }
        val cleanAdded = try {
            validatePositive(addedAmount, "مبلغ واریزی")
        } catch (e: IllegalArgumentException) {
            return InvoiceMutationOutcome.Rejected("⛔ ${e.message}")
        }
        val (snap, validatedInstallments) = try {
            validateInvoiceFinancialAndInstallmentState(invoice)
        } catch (e: IllegalArgumentException) {
            return InvoiceMutationOutcome.Rejected("⛔ ${e.message}")
        }
        if (snap.isSettled || snap.remainingAmount <= 0L) {
            return InvoiceMutationOutcome.Rejected("⛔ این فاکتور قبلاً به طور کامل تسویه شده است.")
        }
        if (cleanAdded > snap.remainingAmount) {
            return InvoiceMutationOutcome.Rejected(
                "⛔ مبلغ واردشده (${PersianFormatters.formatCurrency(cleanAdded)} ت) از مانده بدهی فاکتور (${PersianFormatters.formatCurrency(snap.remainingAmount)} ت) بیشتر است."
            )
        }

        val safeAdded = cleanAdded
        val settlement = resolveInvoicePaymentSettlement(
            isBuyMode = false,
            hasCreditApplied = false,
            paymentMethod = "INSTALLMENT",
            finalPrice = snap.finalPrice,
            passedPaidAmount = (snap.paidAmount + safeAdded).coerceAtMost(snap.finalPrice),
            passedRemainingAmount = 0L,
            passedIsSettled = false,
            effectiveAppliedCredit = 0L
        )

        var nextDueShamsi = if (settlement.isSettled) "" else invoice.dueDateShamsi
        var nextDueTimestamp = if (settlement.isSettled) 0L else invoice.dueTimestamp
        val parsedInstList = validatedInstallments.toMutableList()
        val updatedInstallmentsJson = if (parsedInstList.isNotEmpty()) {
            val reconciled = try {
                if (settlement.isSettled) {
                    reconcileUnpaidInstallmentsToRemaining(
                        installments = parsedInstList,
                        targetRemaining = 0L,
                        paymentMethodForAutoPaid = paymentMethod,
                        todayShamsi = todayShamsi,
                        nowTs = nowTs,
                        allowAutoMarkPaid = true
                    )
                } else {
                    var remainingToApply = safeAdded
                    for (i in parsedInstList.indices) {
                        if (remainingToApply <= 0L) break
                        val inst = parsedInstList[i]
                        if (inst.isPaid) continue
                        val instAmt = inst.amount.coerceAtLeast(0L)
                        if (remainingToApply >= instAmt) {
                            remainingToApply -= instAmt
                            parsedInstList[i] = inst.copy(
                                isPaid = true,
                                paidDateShamsi = todayShamsi,
                                paidTimestamp = nowTs,
                                paymentMethod = paymentMethod
                            )
                        } else {
                            parsedInstList[i] = inst.copy(
                                amount = (instAmt - remainingToApply).coerceAtLeast(0L)
                            )
                            remainingToApply = 0L
                        }
                    }
                    reconcileUnpaidInstallmentsToRemaining(
                        installments = parsedInstList,
                        targetRemaining = settlement.remainingAmount,
                        paymentMethodForAutoPaid = paymentMethod,
                        todayShamsi = todayShamsi,
                        nowTs = nowTs,
                        allowAutoMarkPaid = true
                    )
                }
            } catch (e: IllegalArgumentException) {
                return InvoiceMutationOutcome.Rejected("⛔ ${e.message}")
            }
            if (!settlement.isSettled) {
                val nextUnpaid = reconciled.firstOrNull { !it.isPaid }
                if (nextUnpaid != null) {
                    nextDueShamsi = nextUnpaid.dueDateShamsi
                    nextDueTimestamp = nextUnpaid.dueTimestamp
                }
            }
            InvoiceInstallment.listToJson(reconciled)
        } else {
            invoice.installmentsJson
        }

        val methodLabel = when (paymentMethod) {
            "DEPOSIT" -> if (bankAccountInfo.isNotBlank()) bankAccountInfo else "واریزی به حساب"
            "THIRD_PARTY" -> if (bankAccountInfo.isNotBlank()) bankAccountInfo else "واریز شخص ثالث"
            "COMBINED" -> if (bankAccountInfo.isNotBlank()) "ترکیبی ($bankAccountInfo)" else "پرداخت ترکیبی"
            "CASH" -> "نقدی"
            else -> if (bankAccountInfo.isNotBlank()) bankAccountInfo else "کارتخوان"
        }
        val existingNotes = invoice.notes.trim()
        val paymentNote = "واریز ${PersianFormatters.formatCurrency(safeAdded)} ت ($methodLabel) در $todayShamsi"
        val newNotes = if (existingNotes.isBlank()) paymentNote else "$existingNotes | $paymentNote"

        val updatedInvoice = invoice.copy(
            paidAmount = settlement.paidAmount,
            remainingAmount = settlement.remainingAmount,
            isSettled = settlement.isSettled,
            installmentsJson = updatedInstallmentsJson,
            dueDateShamsi = nextDueShamsi,
            dueTimestamp = nextDueTimestamp,
            notes = newNotes,
            bankAccountInfo = if (bankAccountInfo.isNotBlank()) bankAccountInfo else invoice.bankAccountInfo
        )
        try {
            validateInvoiceFinancialAndInstallmentState(updatedInvoice)
        } catch (e: IllegalArgumentException) {
            return InvoiceMutationOutcome.Rejected("⛔ ${e.message}")
        }

        return InvoiceMutationOutcome.Success(
            updatedInvoice = updatedInvoice,
            appliedAmount = safeAdded,
            settledNow = settlement.isSettled
        )
    }

    /**
     * اعتبارسنجی و همگام‌سازی برنامه اقساط هنگام ویرایش تاریخ‌ها و مبالغ اقساط.
     * از حذف تمام اقساط در فاکتور بدهکار، افزودن قسط پرداخت‌نشده به فاکتور تسویه‌شده،
     * شناسه‌های خالی/تکراری و دستکاری یا جعل اقساط پرداخت‌شده جلوگیری می‌کند.
     */
    fun applyUpdatedInstallmentsSchedule(
        invoice: SalesInvoiceEntity,
        updatedInstallments: List<InvoiceInstallment>
    ): InvoiceMutationOutcome {
        if (invoice.isVoided) {
            return InvoiceMutationOutcome.Rejected("⛔ امکان ویرایش اقساط فاکتور باطل‌شده وجود ندارد.")
        }
        val snap = try {
            computeInvoiceBalanceSnapshot(invoice)
        } catch (e: IllegalArgumentException) {
            return InvoiceMutationOutcome.Rejected("⛔ ${e.message}")
        }

        val existingInstallments = try {
            InvoiceInstallment.listFromJsonStrict(invoice.installmentsJson)
        } catch (e: IllegalArgumentException) {
            return InvoiceMutationOutcome.Rejected("⛔ ${e.message}")
        }

        val seenIds = mutableSetOf<String>()
        val seenNumbers = mutableSetOf<Int>()
        val normalizedInstallments = try {
            updatedInstallments.map { inst ->
                val cleanId = inst.id.trim()
                if (cleanId.isEmpty()) {
                    throw IllegalArgumentException("شناسه قسط شماره ${inst.installmentNumber} نامعتبر یا خالی است.")
                }
                if (!seenIds.add(cleanId)) {
                    throw IllegalArgumentException("شناسه اقساط تکراری است؛ هر قسط باید شناسه یکتا داشته باشد.")
                }
                if (inst.installmentNumber <= 0) {
                    throw IllegalArgumentException("شماره قسط باید عددی مثبت و بزرگ‌تر از صفر باشد.")
                }
                if (!seenNumbers.add(inst.installmentNumber)) {
                    throw IllegalArgumentException("شماره قسط ${inst.installmentNumber} تکراری است؛ شماره اقساط باید یکتا باشد.")
                }
                val cleanAmt = validateNonNegative(inst.amount, "مبلغ قسط شماره ${inst.installmentNumber}")
                inst.copy(id = cleanId, amount = cleanAmt)
            }
        } catch (e: IllegalArgumentException) {
            return InvoiceMutationOutcome.Rejected("⛔ ${e.message}")
        }

        val existingById = existingInstallments.associateBy { it.id.trim() }
        val updatedById = normalizedInstallments.associateBy { it.id }

        for (orig in existingInstallments) {
            if (orig.isPaid) {
                val edited = updatedById[orig.id.trim()]
                    ?: return InvoiceMutationOutcome.Rejected("⛔ حذف قسط تسویه‌شده شماره ${orig.installmentNumber} مجاز نیست.")
                if (!edited.isPaid ||
                    edited.installmentNumber != orig.installmentNumber ||
                    edited.amount != orig.amount ||
                    edited.dueDateShamsi != orig.dueDateShamsi ||
                    edited.dueTimestamp != orig.dueTimestamp ||
                    edited.paidDateShamsi != orig.paidDateShamsi ||
                    edited.paidTimestamp != orig.paidTimestamp ||
                    edited.paymentMethod != orig.paymentMethod ||
                    edited.notes != orig.notes
                ) {
                    return InvoiceMutationOutcome.Rejected(
                        "⛔ تغییر هیچ‌یک از مشخصات (شماره، مبلغ، تاریخ سررسید، توضیحات، روش یا وضعیت پرداخت) قسط تسویه‌شده شماره ${orig.installmentNumber} مجاز نیست."
                    )
                }
            }
        }

        for (edited in normalizedInstallments) {
            if (edited.isPaid) {
                val orig = existingById[edited.id]
                if (orig == null || !orig.isPaid) {
                    return InvoiceMutationOutcome.Rejected("⛔ تغییر وضعیت قسط به «پرداخت‌شده» از طریق ویرایش برنامه اقساط مجاز نیست.")
                }
            }
        }

        if (snap.isSettled || snap.remainingAmount == 0L) {
            if (normalizedInstallments.any { !it.isPaid }) {
                return InvoiceMutationOutcome.Rejected("⛔ برای فاکتور تسویه‌شده نمی‌توان قسط پرداخت‌نشده ثبت یا نگهداری کرد.")
            }
        } else {
            if (normalizedInstallments.isEmpty()) {
                return InvoiceMutationOutcome.Rejected("⛔ برای فاکتور دارای مانده بدهی، حذف تمام اقساط مجاز نیست.")
            }
            val unpaidList = normalizedInstallments.filter { !it.isPaid }
            if (unpaidList.isEmpty()) {
                return InvoiceMutationOutcome.Rejected("⛔ با وجود مانده بدهی فاکتور، حداقل یک قسط پرداخت‌نشده باید در برنامه باقی بماند.")
            }
            val unpaidSum = unpaidList.sumOf { it.amount }
            if (unpaidSum != snap.remainingAmount) {
                return InvoiceMutationOutcome.Rejected(
                    "⛔ جمع اقساط تسویه‌نشده (${PersianFormatters.formatCurrency(unpaidSum)} ت) باید برابر با مانده بدهی فاکتور (${PersianFormatters.formatCurrency(snap.remainingAmount)} ت) باشد."
                )
            }
        }

        val json = InvoiceInstallment.listToJson(normalizedInstallments)
        val nextUnpaid = normalizedInstallments.firstOrNull { !it.isPaid }
        return InvoiceMutationOutcome.Success(
            updatedInvoice = invoice.copy(
                paidAmount = snap.paidAmount,
                remainingAmount = snap.remainingAmount,
                isSettled = snap.isSettled,
                installmentsJson = json,
                dueDateShamsi = if (snap.isSettled) "" else (nextUnpaid?.dueDateShamsi ?: invoice.dueDateShamsi),
                dueTimestamp = if (snap.isSettled) 0L else (nextUnpaid?.dueTimestamp ?: invoice.dueTimestamp)
            )
        )
    }

    /**
     * محاسبه قطعی تسویه و بازآرایی اقساط فاکتور جایگزین هنگام مرجوعی جزئی
     */
    fun resolvePartialReturnReplacementSettlement(
        repFinalPrice: Long,
        isFullySettledOriginal: Boolean,
        netPaidRemaining: Long,
        originalInstallmentsJson: String,
        originalPaymentMethod: String = "INSTALLMENT"
    ): Triple<InvoicePaymentSettlement, String, String> {
        val safeRepFinal = validateNonNegative(repFinalPrice, "مبلغ فاکتور جایگزین")
        val targetPaid = if (isFullySettledOriginal) {
            safeRepFinal
        } else {
            validateNonNegative(netPaidRemaining, "پرداختی باقی‌مانده").coerceAtMost(safeRepFinal)
        }
        val settlement = resolveInvoicePaymentSettlement(
            isBuyMode = false,
            hasCreditApplied = false,
            paymentMethod = if (isFullySettledOriginal) "CASH" else "INSTALLMENT",
            finalPrice = safeRepFinal,
            passedPaidAmount = targetPaid,
            passedRemainingAmount = 0L,
            passedIsSettled = isFullySettledOriginal,
            effectiveAppliedCredit = 0L
        )

        val requiresInstallments = isInstallmentPaymentMethod(originalPaymentMethod)
        val repInstallmentsJson = if (!settlement.isSettled && settlement.remainingAmount > 0L) {
            if (originalInstallmentsJson.isBlank()) {
                if (requiresInstallments) {
                    throw IllegalArgumentException(
                        "فاکتور اقساطی مبدا فاقد برنامه اقساط معتبر برای ایجاد فاکتور جایگزین با مانده بدهی است."
                    )
                }
                ""
            } else {
                val origInst = InvoiceInstallment.listFromJsonStrict(originalInstallmentsJson)
                val unpaid = origInst.filter { !it.isPaid }
                val unpaidSum = unpaid.sumOf { it.amount.coerceAtLeast(0L) }
                if (origInst.isEmpty() || unpaid.isEmpty() || unpaidSum <= 0L) {
                    if (requiresInstallments || origInst.isNotEmpty()) {
                        throw IllegalArgumentException(
                            "در فاکتور مبدا هیچ قسط پرداخت‌نشده معتبری برای تراز بدهی فاکتور جایگزین وجود ندارد."
                        )
                    }
                    ""
                } else {
                    var remDist = settlement.remainingAmount
                    var seen = 0
                    val adjusted = origInst.map { inst ->
                        if (inst.isPaid) inst
                        else {
                            seen++
                            val amt = if (seen == unpaid.size) {
                                remDist.coerceAtLeast(0L)
                            } else {
                                val part = MoneyMath.prorateToman(
                                    total = settlement.remainingAmount,
                                    part = inst.amount.coerceAtLeast(0L),
                                    whole = unpaidSum
                                ).coerceIn(0L, remDist)
                                remDist = (remDist - part).coerceAtLeast(0L)
                                part
                            }
                            inst.copy(amount = amt)
                        }
                    }
                    InvoiceInstallment.listToJson(adjusted)
                }
            }
        } else ""

        val nextUnpaidDueShamsi = if (!settlement.isSettled && repInstallmentsJson.isNotBlank()) {
            InvoiceInstallment.listFromJsonStrict(repInstallmentsJson).firstOrNull { !it.isPaid }?.dueDateShamsi ?: ""
        } else ""

        return Triple(settlement, repInstallmentsJson, nextUnpaidDueShamsi)
    }

    /**
     * اعتبارسنجی منطقی پیش از صدور و ذخیره فاکتور (خرید، فروش نقدی، فروش اقساطی).
     */
    fun validateInvoiceSubmission(
        isBuyMode: Boolean,
        isCreditFullClosure: Boolean,
        finalPrice: Long,
        netCustomerPayable: Long,
        buyPaymentMethod: String,
        buyPaymentSources: List<BuyPaymentSource>,
        sellerCardNumber: String,
        sellerAccountNumber: String,
        sellerShabaNumber: String,
        paymentMainTab: String,
        cashCheckedCount: Int,
        totalCashModePaid: Long,
        totalInstallmentPrepayment: Long,
        installmentCount: Int,
        installmentsList: List<InvoiceInstallment>
    ): InvoiceValidationResult {
        if (finalPrice < 0L ||
            netCustomerPayable < 0L ||
            totalCashModePaid < 0L ||
            totalInstallmentPrepayment < 0L ||
            installmentsList.any { it.amount < 0L }
        ) {
            return InvoiceValidationResult.Invalid(
                title = "مبلغ نامعتبر وارد شده است",
                message = "یکی از مبالغ مالی فاکتور یا اقساط نامعتبر یا منفی است.\n\nلطفاً تمام مقادیر عددی را بررسی و اصلاح کنید."
            )
        }

        if (finalPrice <= 0L) {
            return InvoiceValidationResult.Invalid(
                title = "مبلغ کل فاکتور صفر است",
                message = "امکان صدور فاکتور با مبلغ صفر تومان وجود ندارد.\n\nلطفاً وزن، تعداد یا نرخ طلا و تخفیف‌ها را بررسی و اصلاح کنید."
            )
        }

        if (isBuyMode) {
            if (buyPaymentMethod == "CASH") {
                return InvoiceValidationResult.Valid
            }

            val totalSourcesAmount = buyPaymentSources.sumOf { MoneyMath.parseToman(it.amount) }
            if (totalSourcesAmount <= 0L) {
                return InvoiceValidationResult.Invalid(
                    title = "مبلغ واریزی وارد نشده است",
                    message = "در حالت واریز بانکی خرید طلا، لطفاً مبلغ مبدا پرداخت را وارد کنید یا تیک «واریز به حساب / کارت» را بردارید تا خرید به‌صورت نقدی کامل ثبت شود."
                )
            }

            if (totalSourcesAmount != finalPrice) {
                val diff = finalPrice - totalSourcesAmount
                val detail = if (diff > 0L) {
                    "مجموع مبالغ مبداها (${PersianFormatters.formatCurrency(totalSourcesAmount)} ت) به اندازه ${PersianFormatters.formatCurrency(diff)} تومان کمتر از مبلغ کل فاکتور (${PersianFormatters.formatCurrency(finalPrice)} ت) است."
                } else {
                    "مجموع مبالغ مبداها (${PersianFormatters.formatCurrency(totalSourcesAmount)} ت) به اندازه ${PersianFormatters.formatCurrency(-diff)} تومان بیشتر از مبلغ کل فاکتور (${PersianFormatters.formatCurrency(finalPrice)} ت) است."
                }
                return InvoiceValidationResult.Invalid(
                    title = "عدم تطابق مجموع مبالغ واریزی",
                    message = "$detail\n\nلطفاً مبلغ مبداهای پرداخت را با مبلغ کل خرید طلا برابر کنید."
                )
            }

            for ((index, source) in buyPaymentSources.withIndex()) {
                val amt = MoneyMath.parseToman(source.amount)
                if (amt <= 0L || source.destinationType == "CASH") continue

                val resolvedAccount = source.targetCustomerAccount.trim().ifBlank {
                    when (source.destinationType) {
                        "CARD" -> sellerCardNumber.trim()
                        "ACCOUNT" -> sellerAccountNumber.trim()
                        "SHABA" -> sellerShabaNumber.trim()
                        else -> ""
                    }
                }

                if (resolvedAccount.isBlank()) {
                    val destTitle = when (source.destinationType) {
                        "CARD" -> "شماره کارت"
                        "ACCOUNT" -> "شماره حساب"
                        "SHABA" -> "شماره شبا"
                        else -> "مشخصات حساب"
                    }
                    val sourceIndexStr = if (buyPaymentSources.size > 1) " مبدا شماره ${PersianFormatters.toPersianDigits((index + 1).toString())}" else ""
                    return InvoiceValidationResult.Invalid(
                        title = "$destTitle فروشنده وارد نشده است",
                        message = "برای$sourceIndexStr، مقصد پرداخت «$destTitle» انتخاب شده است اما $destTitle فروشنده وارد نشده یا انتخاب نشده است.\n\nلطفاً $destTitle معتبر فروشنده را وارد کنید یا از لیست حساب‌ها انتخاب نمایید."
                    )
                }
            }

            return InvoiceValidationResult.Valid
        }

        if (isCreditFullClosure) {
            return InvoiceValidationResult.Valid
        }

        if (paymentMainTab == "CASH") {
            if (cashCheckedCount <= 0) {
                return InvoiceValidationResult.Invalid(
                    title = "روش پرداخت انتخاب نشده است",
                    message = "لطفاً حداقل یکی از روش‌های پرداخت (کارتخوان، واریزی یا نقدی) را انتخاب کنید."
                )
            }
            val diff = netCustomerPayable - totalCashModePaid
            if (netCustomerPayable > 0L && diff != 0L) {
                val message = when {
                    totalCashModePaid <= 0L ->
                        "برای پرداخت ترکیبی، مبالغ هر یک از روش‌های انتخاب‌شده را وارد کنید تا جمع آن‌ها برابر با ${PersianFormatters.formatCurrency(netCustomerPayable)} تومان شود."
                    diff > 0L ->
                        "مجموع مبالغ واردشده (${PersianFormatters.formatCurrency(totalCashModePaid)} ت) با مبلغ قابل پرداخت (${PersianFormatters.formatCurrency(netCustomerPayable)} ت) برابر نیست و ${PersianFormatters.formatCurrency(diff)} تومان کسری دارد.\n\nدر صورت پرداخت بخشی از مبلغ، از تب «اقساطی» استفاده کنید."
                    else ->
                        "مجموع مبالغ واردشده (${PersianFormatters.formatCurrency(totalCashModePaid)} ت) به اندازه ${PersianFormatters.formatCurrency(-diff)} تومان بیشتر از مبلغ قابل پرداخت است."
                }
                return InvoiceValidationResult.Invalid(
                    title = "جمع مبالغ پرداخت نقدی تراز نیست",
                    message = message
                )
            }
            return InvoiceValidationResult.Valid
        }

        if (paymentMainTab == "INSTALLMENT") {
            if (totalInstallmentPrepayment > netCustomerPayable) {
                val extra = totalInstallmentPrepayment - netCustomerPayable
                return InvoiceValidationResult.Invalid(
                    title = "مبلغ پیش‌پرداخت بیشتر از کل فاکتور است",
                    message = "جمع پیش‌پرداخت واردشده (${PersianFormatters.formatCurrency(totalInstallmentPrepayment)} تومان) به اندازه ${PersianFormatters.formatCurrency(extra)} تومان بیشتر از مبلغ قابل پرداخت فاکتور (${PersianFormatters.formatCurrency(netCustomerPayable)} تومان) است.\n\nلطفاً مبلغ پیش‌پرداخت را اصلاح کنید."
                )
            }

            val remainingDebt = (netCustomerPayable - totalInstallmentPrepayment).coerceAtLeast(0L)
            if (netCustomerPayable > 0L && remainingDebt == 0L) {
                return InvoiceValidationResult.Invalid(
                    title = "پیش‌پرداخت برابر با کل مبلغ فاکتور است",
                    message = "در فروش اقساطی نمی‌توان تمام مبلغ فاکتور (${PersianFormatters.formatCurrency(netCustomerPayable)} تومان) را به‌عنوان پیش‌پرداخت ثبت کرد، زیرا مانده بدهی صفر می‌شود.\n\nلطفاً مبلغ پیش‌پرداخت را کمتر از مبلغ فاکتور وارد کنید یا پرداخت را به تب «نقد» منتقل نمایید.",
                    action = InvoiceValidationAction.SWITCH_TO_CASH_TAB
                )
            }

            if (remainingDebt > 0L) {
                if (installmentsList.isEmpty()) {
                    return InvoiceValidationResult.Invalid(
                        title = "برنامه اقساط ثبت نشده است",
                        message = "در فروش اقساطی با مانده بدهی (${PersianFormatters.formatCurrency(remainingDebt)} ت)، ثبت حداقل یک قسط پرداخت‌نشده الزامی است."
                    )
                }
                val seenIds = mutableSetOf<String>()
                val seenNumbers = mutableSetOf<Int>()
                for (inst in installmentsList) {
                    val cleanId = inst.id.trim()
                    if (cleanId.isEmpty() || !seenIds.add(cleanId)) {
                        return InvoiceValidationResult.Invalid(
                            title = "شناسه اقساط نامعتبر یا تکراری است",
                            message = "هر قسط باید شناسه یکتا و معتبر داشته باشد."
                        )
                    }
                    if (inst.installmentNumber <= 0 || !seenNumbers.add(inst.installmentNumber)) {
                        return InvoiceValidationResult.Invalid(
                            title = "شماره اقساط نامعتبر یا تکراری است",
                            message = "شماره هر قسط باید عددی مثبت و یکتا باشد."
                        )
                    }
                }
                val unpaidInstallments = installmentsList.filter { !it.isPaid }
                if (unpaidInstallments.isEmpty()) {
                    return InvoiceValidationResult.Invalid(
                        title = "قسط پرداخت‌نشده‌ای وجود ندارد",
                        message = "با وجود مانده بدهی (${PersianFormatters.formatCurrency(remainingDebt)} ت)، حداقل یک قسط باید در وضعیت پرداخت‌نشده باشد."
                    )
                }
                val installmentsSum = unpaidInstallments.sumOf { it.amount }
                val diff = remainingDebt - installmentsSum
                if (diff != 0L) {
                    return InvoiceValidationResult.Invalid(
                        title = "جمع اقساط با مانده بدهی برابر نیست",
                        message = "مجموع مبالغ اقساط (${PersianFormatters.formatCurrency(installmentsSum)} ت) با مانده بدهی (${PersianFormatters.formatCurrency(remainingDebt)} ت) به اندازه ${PersianFormatters.formatCurrency(abs(diff))} تومان اختلاف دارد.\n\nلطفاً روی دکمه «تراز خودکار اقساط» بزنید یا مبالغ قسط‌ها را اصلاح کنید."
                    )
                }
            }
        }

        return InvoiceValidationResult.Valid
    }

    /**
     * تعیین روش پرداخت واقعی فاکتور خرید طلا بر اساس مبداهای پرداخت ثبت‌شده
     */
    fun resolveBuyPaymentMethod(
        buyPaymentMethod: String,
        buyPaymentSources: List<BuyPaymentSource>
    ): String {
        if (buyPaymentMethod == "CASH") return "CASH"
        val activeSources = buyPaymentSources.filter { MoneyMath.parseToman(it.amount) > 0L }
            .ifEmpty { buyPaymentSources }
        if (activeSources.isEmpty()) return "BANK_TRANSFER"
        val hasCashDest = activeSources.any { it.destinationType == "CASH" }
        val hasBankDest = activeSources.any { it.destinationType != "CASH" }
        return when {
            hasCashDest && hasBankDest -> "COMBINED"
            hasCashDest && !hasBankDest -> "CASH"
            else -> "BANK_TRANSFER"
        }
    }

    /**
     * محاسبه دقیق سهم اعتبار مصرف‌شده برای تسویه خود فاکتور (بدون احتساب مازاد عودت‌داده‌شده).
     */
    fun resolveAppliedCreditToInvoice(
        hasCreditApplied: Boolean,
        isMultiCreditFlow: Boolean,
        goldAppliedToInvoice: Long,
        actualTomanDeducted: Long,
        revaluedCreditAmount: Long,
        finalPrice: Long
    ): Long {
        if (!hasCreditApplied) return 0L
        val safeFinal = validateNonNegative(finalPrice, "مبلغ کل فاکتور")
        return if (isMultiCreditFlow) {
            val g = validateNonNegative(goldAppliedToInvoice, "سهم اعتبار طلا")
            val t = validateNonNegative(actualTomanDeducted, "سهم اعتبار تومانی")
            (g + t).coerceAtMost(safeFinal)
        } else {
            val r = validateNonNegative(revaluedCreditAmount, "مبلغ اعتبار")
            r.coerceAtMost(safeFinal)
        }
    }

    /**
     * محاسبه دقیق زمان سررسید تک‌قسط بر اساس تاریخ شمسی انتخاب‌شده (حتی اگر تاریخ امروز باشد).
     */
    fun computeSingleInstallmentDueTimestamp(customDueDateShamsi: String): Long {
        val clean = PersianFormatters.normalizeToEnglishDigits(customDueDateShamsi)
            .replace("/", "")
            .replace("-", "")
            .trim()
        return if (clean.length == 8) {
            val daysRem = PersianFormatters.calculateDaysRemainingToShamsiDate(customDueDateShamsi)
            PersianFormatters.getTimestampDaysFromNow(daysRem)
        } else {
            PersianFormatters.getTimestampDaysFromNow(30)
        }
    }

    /**
     * بررسی مجاز بودن حذف یک فاکتور فروش (به‌ویژه فاکتورهای باطل‌شده).
     */
    fun getVoidedInvoiceDeleteBlockReason(
        invoice: SalesInvoiceEntity,
        allCredits: List<CustomerCreditEntity>
    ): String? {
        if (invoice.invoiceType.equals("BUY", ignoreCase = true)) {
            return null
        }
        if (!invoice.isVoided) {
            return "حذف مستقیم فاکتور فروش فعال مجاز نیست! لطفاً ابتدا از گزینه «ابطال و مرجوعی فاکتور» استفاده کنید."
        }
        if (invoice.replacedByInvoiceNumber.isNotBlank()) {
            return "این فاکتور باطل‌شده دارای فاکتور جایگزین شماره «${invoice.replacedByInvoiceNumber}» است و برای حفظ زنجیره مرجوعی و حسابداری قابل حذف نیست."
        }
        val cleanInvNum = invoice.invoiceNumber.trim()
        val hasLinkedCredit = invoice.appliedCreditId > 0L ||
            invoice.appliedCreditAmount > 0L ||
            allCredits.any { cr ->
                (invoice.id > 0L && (cr.sourceInvoiceId == invoice.id || cr.consumedInvoiceId == invoice.id)) ||
                    (cleanInvNum.isNotBlank() && (
                        cr.sourceInvoiceNumber.trim().equals(cleanInvNum, ignoreCase = true) ||
                            cr.consumedInvoiceNumber.trim().equals(cleanInvNum, ignoreCase = true)
                        ))
            }
        if (hasLinkedCredit) {
            return "این فاکتور باطل‌شده به سوابق «اعتبار خرید مشتری» متصل است (مبدأ ایجاد یا محل مصرف اعتبار) و حذف آن باعث به‌هم‌ریختگی تاریخچه اعتبار و پرونده مشتری می‌شود."
        }
        if (invoice.creditRefundToCustomerAmount > 0L) {
            return "روی این فاکتور باطل‌شده مبلغ ${PersianFormatters.formatCurrency(invoice.creditRefundToCustomerAmount)} تومان «عودت مازاد اعتبار به مشتری» ثبت شده است و برای حفظ دقت ترازنامه قابل حذف نیست."
        }
        val parsedReceipt = if (invoice.refundReceiptJson.isNotBlank()) {
            try {
                RefundReceipt.fromJsonStrict(invoice.refundReceiptJson)
            } catch (_: IllegalArgumentException) {
                return "ساختار سند استرداد وجه این فاکتور نامعتبر یا آسیب‌دیده است و برای حفظ صحت سوابق حسابداری قابل حذف نیست."
            }
        } else null
        val hasCashOrBankRefund = when {
            parsedReceipt != null ->
                parsedReceipt.refundMethod != RefundReceipt.METHOD_DEBT_OFFSET &&
                    parsedReceipt.refundMethod != RefundReceipt.METHOD_STORE_CREDIT &&
                    parsedReceipt.refundAmount > 0L
            else -> invoice.paidAmount > 0L
        }
        if (hasCashOrBankRefund) {
            return "این فاکتور باطل‌شده دارای سند «استرداد وجه نقدی/بانکی» به مشتری است و حذف آن باعث تغییر غیرواقعی گزارش ترازنامه و جریان نقدی می‌شود."
        }
        return null
    }
}
