package com.example.data.model

import com.example.data.preferences.SellerBankAccount
import com.example.data.preferences.SellerPosDevice
import com.example.ui.components.PersianFormatters
import java.util.UUID

/**
 * یک ردیف پرداخت با دستگاه کارتخوان (جهت ثبت یک یا چند کارتخوان مختلف در فاکتور فروش، پیش‌پرداخت و تسویه)
 */
data class SalesPosPaymentEntry(
    val id: String = UUID.randomUUID().toString(),
    val selectedPosDevice: SellerPosDevice? = null,
    val amount: String = "",
    val trackingCode: String = ""
)

/**
 * یک ردیف واریز بانکی (کارت‌به‌کارت، واریز به حساب، شبا یا واریز توسط شخص ثالث) به حساب فروشگاه
 */
data class SalesDepositPaymentEntry(
    val id: String = UUID.randomUUID().toString(),
    val selectedBankAccount: SellerBankAccount? = null,
    val amount: String = "",
    val depositDate: String = "",
    val trackingCode: String = "",
    val isThirdParty: Boolean = false,
    val payerName: String = ""
)

object SalesPaymentEntryFormatter {

    fun formatDigitsInput(raw: String): String {
        val digits = PersianFormatters.normalizeToEnglishDigits(raw)
            .replace(",", "")
            .filter { it in '0'..'9' }
        val num = digits.toLongOrNull()
        return if (num != null) PersianFormatters.formatCurrency(num) else digits
    }

    fun formatPosEntryDetail(
        entry: SalesPosPaymentEntry,
        resolvedAmount: Long,
        fallbackDevice: SellerPosDevice? = null,
        includeAmount: Boolean = true
    ): String {
        val device = entry.selectedPosDevice ?: fallbackDevice
        val deviceLabel = device?.displayTitle?.takeIf { it.isNotBlank() }
        val track = entry.trackingCode.trim()
        return buildString {
            append("کارتخوان")
            if (deviceLabel != null) append(" ($deviceLabel)")
            if (includeAmount && resolvedAmount > 0L) {
                append(": ${PersianFormatters.formatCurrency(resolvedAmount)} ت")
            }
            if (track.isNotBlank()) {
                append(" [پیگیری: $track]")
            }
        }
    }

    fun formatDepositEntryDetail(
        entry: SalesDepositPaymentEntry,
        resolvedAmount: Long,
        fallbackBank: SellerBankAccount? = null,
        customBankFallback: String = "",
        includeAmount: Boolean = true
    ): String {
        val bank = entry.selectedBankAccount ?: fallbackBank
        val bankLabel = bank?.bankAndOwnerTitle?.takeIf { it.isNotBlank() }
            ?: customBankFallback.trim().takeIf { it.isNotBlank() }
        val payer = entry.payerName.trim()
        val extras = buildList {
            if (entry.depositDate.isNotBlank()) add("تاریخ: ${entry.depositDate.trim()}")
            if (entry.trackingCode.isNotBlank()) add("پیگیری: ${entry.trackingCode.trim()}")
        }.joinToString(" - ")
        return buildString {
            if (entry.isThirdParty) {
                val payerTitle = payer.ifBlank { "شخص ثالث" }
                append("واریزی شخص ثالث ($payerTitle)")
            } else {
                append("واریزی")
            }
            if (bankLabel != null) append(" به $bankLabel")
            if (includeAmount && resolvedAmount > 0L) {
                append(": ${PersianFormatters.formatCurrency(resolvedAmount)} ت")
            }
            if (extras.isNotBlank()) {
                append(" [$extras]")
            }
        }
    }
}
