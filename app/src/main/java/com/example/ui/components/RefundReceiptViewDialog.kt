package com.example.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.RefundReceipt
import com.example.ui.theme.*

/**
 * دیالوگ نمایش، چاپ و اشتراک‌گذاری رسید رسمی عودت وجه بابت مرجوعی طلا
 */
@Composable
fun RefundReceiptViewDialog(
    receipt: RefundReceipt,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current

    val shareContent = rememberRefundReceiptShareText(receipt)
    val exportController = com.example.data.util.rememberDocumentExportController()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.92f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(if (colors.isDark) Color(0xFF0F1E2A) else Color.White)
                    .border(1.2.dp, colors.cardBorder, RoundedCornerShape(22.dp))
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // هدر دیالوگ در حالت RTL
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.Start) {
                            Text(
                                text = "رسید رسمی عودت وجه طلا",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF10B981)
                            )
                            Text(
                                text = "شماره رسید: ${PersianFormatters.toPersianDigits(receipt.refundReceiptNumber)}",
                                fontSize = 12.sp,
                                color = colors.textSecondary
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                        }
                    }

                    HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f))

                // برچسب استرداد وجه / اعتبار / تهاتر بدهی
                val returnedTotalAmt = remember(receipt.returnedItems) {
                    receipt.returnedItems.sumOf { it.finalPrice }
                }
                val isDebtOffsetOnly = receipt.isDebtOffsetOnly
                val isStoreCredit = receipt.isStoreCredit
                val resolvedOffsetAmt = receipt.resolveDebtOffsetAmount(returnedTotalAmt)
                val bannerAccent = when {
                    isDebtOffsetOnly -> Color(0xFF6366F1)
                    isStoreCredit -> GoldPrimary
                    else -> Color(0xFF10B981)
                }
                val bannerTitle = when {
                    isDebtOffsetOnly -> "مبلغ تهاترشده با مانده بدهی (بدون خروج وجه):"
                    isStoreCredit -> "مبلغ اعتبار خرید ثبت‌شده در پرونده مشتری:"
                    else -> "مبلغ کل عودت داده شده به مشتری:"
                }
                val bannerAmount = if (isDebtOffsetOnly) resolvedOffsetAmt else receipt.refundAmount
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(bannerAccent.copy(alpha = 0.12f))
                        .border(1.dp, bannerAccent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = bannerTitle,
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "${PersianFormatters.formatCurrency(bannerAmount)} تومان",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                            color = bannerAccent
                        )
                        if (!isDebtOffsetOnly && receipt.debtOffsetAmount > 0L) {
                            Text(
                                text = "کسر از مانده بدهی فاکتور: ${PersianFormatters.formatCurrency(receipt.debtOffsetAmount)} تومان",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF6366F1)
                            )
                        }
                    }
                }

                // مشخصات فاکتور و مشتری
                SectionBox(title = "مشخصات فاکتور مبدا و خریدار") {
                    DataLine("شماره فاکتور باطل‌شده:", PersianFormatters.toPersianDigits(receipt.invoiceNumber))
                    DataLine("نام خریدار:", receipt.customerName)
                    if (receipt.customerPhone.isNotBlank()) {
                        DataLine("تلفن همراه:", PersianFormatters.toPersianDigits(receipt.customerPhone))
                    }
                    DataLine("تاریخ عودت:", PersianFormatters.toPersianDigits(receipt.dateShamsi))
                }

                // اقلام طلای مرجوع شده
                SectionBox(title = "اقلام طلای مرجوع‌شده به فروشگاه (${PersianFormatters.toPersianDigits(receipt.returnedItems.size.toString())} قلم)") {
                    receipt.returnedItems.forEachIndexed { idx, item ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.cardBackground)
                                .padding(8.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${PersianFormatters.toPersianDigits((idx + 1).toString())}. ${item.title}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        textAlign = TextAlign.Right
                                    )
                                    Text(
                                        text = "${PersianFormatters.formatCurrency(item.finalPrice)} تومان",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFEF4444),
                                        textAlign = TextAlign.Left
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "وزن: ${PersianFormatters.formatWeight(item.netWeight)} گرم • عیار: ${PersianFormatters.toPersianDigits(item.carat.toString())}",
                                        fontSize = 11.sp,
                                        color = GoldPrimary,
                                        textAlign = TextAlign.Right
                                    )
                                    Text(
                                        text = "بارکد: ${PersianFormatters.toPersianDigits(item.barcode.ifBlank { "RET-${receipt.invoiceNumber}" })}",
                                        fontSize = 10.5.sp,
                                        color = colors.textSecondary,
                                        textAlign = TextAlign.Left
                                    )
                                }
                            }
                        }
                    }
                }

                // اطلاعات واریز و تفکیک نحوه استرداد
                val hasSources = receipt.paymentSources.isNotEmpty()
                val isCombined = receipt.refundMethod == "COMBINED" || receipt.paymentSources.size > 1
                SectionBox(
                    title = when {
                        isDebtOffsetOnly -> "جزئیات تهاتر با مانده بدهی"
                        isStoreCredit -> "جزئیات ثبت اعتبار خرید در پرونده"
                        hasSources || isCombined -> "تفکیک و مبدا مبالغ واریزی عودت وجه"
                        else -> "مشخصات پرداخت و تراکنش بانکی"
                    }
                ) {
                    val methodTitle = when {
                        hasSources -> "واریز از مبداهای مشخص‌شده (${PersianFormatters.toPersianDigits(receipt.paymentSources.size.toString())} مبدا)"
                        receipt.refundMethod == "CARD_TO_CARD" -> "کارت به کارت"
                        receipt.refundMethod == "PAYA_SATNA" -> "پایا / ساتنا"
                        receipt.refundMethod == "ACCOUNT_TRANSFER" -> "واریز به شماره حساب"
                        receipt.refundMethod == "CASH" -> "پرداخت نقدی در صندوق"
                        receipt.refundMethod == RefundReceipt.METHOD_STORE_CREDIT -> "اعتبار خرید در فروشگاه"
                        receipt.refundMethod == RefundReceipt.METHOD_DEBT_OFFSET -> "تهاتر با مانده بدهی (بدون خروج وجه)"
                        receipt.refundMethod == "COMBINED" -> "پرداخت ترکیبی (چند روش)"
                        else -> receipt.refundMethod
                    }
                    DataLine("روش تسویه مرجوعی:", methodTitle)
                    if (receipt.debtOffsetAmount > 0L) {
                        DataLine("مبلغ تهاتر با بدهی فاکتور:", "${PersianFormatters.formatCurrency(receipt.debtOffsetAmount)} تومان")
                    }

                    if (hasSources) {
                        receipt.paymentSources.forEachIndexed { idx, src ->
                            val originStr = if (src.sourceType == "STORE_ACCOUNT") {
                                "مبدا: ${src.storeBankTitle.ifBlank { "حساب بانکی فروشگاه" }}"
                            } else {
                                "مبدا: شخص ثالث (${src.thirdPartyPayerName.ifBlank { "شخص ثالث" }})${if (src.thirdPartyDate.isNotBlank()) " مورخ ${PersianFormatters.toPersianDigits(src.thirdPartyDate)}" else ""}"
                            }
                            val destLabel = when (src.destinationType) {
                                "CARD" -> "کارت: ${PersianFormatters.toPersianDigits(src.targetCustomerAccount)}"
                                "ACCOUNT" -> "حساب: ${PersianFormatters.toPersianDigits(src.targetCustomerAccount)}"
                                "SHABA" -> "شبا: ${PersianFormatters.toPersianDigits(src.targetCustomerAccount)}"
                                else -> "نقدی در صندوق"
                            }
                            val label = if (receipt.paymentSources.size > 1) {
                                "مبدا ${PersianFormatters.toPersianDigits((idx + 1).toString())} ($destLabel):"
                            } else {
                                "مبدا پرداخت ($destLabel):"
                            }
                            val value = "${PersianFormatters.formatCurrency(src.amount)} ت • $originStr"
                            DataLine(label, value)
                        }
                    } else if (isCombined) {
                        if (receipt.cardRefundAmount > 0) {
                            val cardDetail = buildString {
                                append(PersianFormatters.formatCurrency(receipt.cardRefundAmount))
                                append(" تومان")
                                if (receipt.customerCardNumber.isNotBlank()) {
                                    append(" (کارت: ")
                                    append(PersianFormatters.toPersianDigits(receipt.customerCardNumber))
                                    append(")")
                                }
                            }
                            DataLine("واریز به کارت خریدار:", cardDetail)
                        }
                        if (receipt.accountRefundAmount > 0) {
                            val accDetail = buildString {
                                append(PersianFormatters.formatCurrency(receipt.accountRefundAmount))
                                append(" تومان")
                                if (receipt.customerAccountNumber.isNotBlank()) {
                                    append(" (حساب: ")
                                    append(PersianFormatters.toPersianDigits(receipt.customerAccountNumber))
                                    append(")")
                                }
                            }
                            DataLine("واریز به شماره حساب:", accDetail)
                        }
                        if (receipt.shabaRefundAmount > 0) {
                            val shabaDetail = buildString {
                                append(PersianFormatters.formatCurrency(receipt.shabaRefundAmount))
                                append(" تومان")
                                if (receipt.customerShebaNumber.isNotBlank()) {
                                    append(" (شبا: ")
                                    append(PersianFormatters.toPersianDigits(receipt.customerShebaNumber))
                                    append(")")
                                }
                            }
                            DataLine("واریز به شبا (پایا):", shabaDetail)
                        }
                        if (receipt.cashRefundAmount > 0) {
                            DataLine("پرداخت نقدی صندوق:", "${PersianFormatters.formatCurrency(receipt.cashRefundAmount)} تومان")
                        }
                        if (receipt.creditRefundAmount > 0) {
                            DataLine("اعتبار خرید و بستانکاری:", "${PersianFormatters.formatCurrency(receipt.creditRefundAmount)} تومان")
                        }
                    } else {
                        if (receipt.customerCardNumber.isNotBlank()) {
                            DataLine("شماره کارت مشتری:", PersianFormatters.toPersianDigits(receipt.customerCardNumber))
                        }
                        if (receipt.customerAccountNumber.isNotBlank()) {
                            DataLine("شماره حساب مشتری:", PersianFormatters.toPersianDigits(receipt.customerAccountNumber))
                        }
                        if (receipt.customerShebaNumber.isNotBlank()) {
                            DataLine("شماره شبا:", PersianFormatters.toPersianDigits(receipt.customerShebaNumber))
                        }
                    }

                    if (receipt.customerBankName.isNotBlank()) {
                        DataLine("بانک مقصد:", receipt.customerBankName)
                    }
                    if (receipt.trackingCode.isNotBlank()) {
                        DataLine("کد پیگیری تراکنش:", PersianFormatters.toPersianDigits(receipt.trackingCode))
                    }
                    if (receipt.notes.isNotBlank()) {
                        DataLine("علت مرجوعی:", receipt.notes)
                    }
                }

                // دکمه‌های اقدام: چاپ PDF، ارسال PDF، ارسال متن، و بستن
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.example.data.util.DocumentExportProgressBanner(controller = exportController)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                exportController.launchFileExport(
                                    key = "refund_receipt_print_${receipt.refundReceiptNumber}",
                                    label = "در حال آماده‌سازی چاپ رسید عودت...",
                                    producer = { isCancelled ->
                                        PdfExportHelper.buildRefundReceiptPdfFileAsync(context, receipt, isCancelled)
                                    },
                                    onReady = { pdfFile ->
                                        PdfExportHelper.printRefundReceiptPdfFile(context, receipt, pdfFile)
                                    },
                                    onError = {
                                        com.example.data.util.showExportToast(context, "خطا در تولید فایل PDF رسید عودت", longDuration = true)
                                    }
                                )
                            },
                            enabled = !exportController.isExporting,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1E293B)
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Print, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "چاپ مستقیم",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp
                                )
                            }
                        }

                        Button(
                            onClick = {
                                exportController.launchFileExport(
                                    key = "refund_receipt_share_${receipt.refundReceiptNumber}",
                                    label = "در حال تولید PDF رسید عودت...",
                                    producer = { isCancelled ->
                                        PdfExportHelper.buildRefundReceiptPdfFileAsync(context, receipt, isCancelled)
                                    },
                                    onReady = { pdfFile ->
                                        PdfExportHelper.shareRefundReceiptPdfFile(context, receipt, pdfFile)
                                    },
                                    onError = {
                                        com.example.data.util.showExportToast(context, "خطا در تولید فایل PDF رسید عودت", longDuration = true)
                                    }
                                )
                            },
                            enabled = !exportController.isExporting,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF10B981)
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "اشتراک‌گذاری PDF",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(0.35f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("بستن", color = colors.textSecondary)
                        }

                        OutlinedButton(
                            onClick = {
                                shareText(context, shareContent)
                            },
                            modifier = Modifier.weight(0.65f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "ارسال متن و مشخصات رسید",
                                    color = CyanAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
private fun SectionBox(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (colors.isDark) Color(0xFF1A2634) else Color(0xFFF8FAFC))
            .border(0.8.dp, colors.cardBorder, RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = title,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textSecondary,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Right
            )
            HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.4f), thickness = 0.6.dp)
            content()
        }
    }
}

@Composable
private fun DataLine(label: String, value: String) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = colors.textSecondary,
            textAlign = TextAlign.Right
        )
        Text(
            text = value,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            textAlign = TextAlign.Left
        )
    }
}

private fun rememberRefundReceiptShareText(receipt: RefundReceipt): String {
    val sb = StringBuilder()
    sb.appendLine("🧾 رسید رسمی عودت وجه و استرداد طلا")
    sb.appendLine("━━━━━━━━━━━━━━━━━━━")
    sb.appendLine("شماره رسید: ${PersianFormatters.toPersianDigits(receipt.refundReceiptNumber)}")
    sb.appendLine("فاکتور مبدا باطل‌شده: #${PersianFormatters.toPersianDigits(receipt.invoiceNumber)}")
    sb.appendLine("مشتری محترم: ${receipt.customerName}")
    sb.appendLine("تاریخ عودت: ${PersianFormatters.toPersianDigits(receipt.dateShamsi)}")
    sb.appendLine("━━━━━━━━━━━━━━━━━━━")
    sb.appendLine("اقلام مرجوعی به فروشگاه:")
    receipt.returnedItems.forEachIndexed { i, itm ->
        sb.appendLine("• ${itm.title} (وزن: ${PersianFormatters.formatWeight(itm.netWeight)} گرم)")
    }
    sb.appendLine("━━━━━━━━━━━━━━━━━━━")
    val returnedTotalShare = receipt.returnedItems.sumOf { it.finalPrice }
    if (receipt.isDebtOffsetOnly) {
        val offsetShare = receipt.resolveDebtOffsetAmount(returnedTotalShare)
        sb.appendLine("روش تسویه مرجوعی: تهاتر با مانده بدهی (بدون خروج وجه)")
        sb.appendLine("مبلغ تهاترشده با بدهی فاکتور: ${PersianFormatters.formatCurrency(offsetShare)} تومان")
    } else if (receipt.isStoreCredit) {
        sb.appendLine("روش تسویه مرجوعی: اعتبار خرید در پرونده مشتری")
        sb.appendLine("مبلغ اعتبار خرید ثبت‌شده: ${PersianFormatters.formatCurrency(receipt.refundAmount)} تومان")
        if (receipt.debtOffsetAmount > 0L) {
            sb.appendLine("کسر از مانده بدهی فاکتور: ${PersianFormatters.formatCurrency(receipt.debtOffsetAmount)} تومان")
        }
    } else {
        sb.appendLine("مبلغ کل استرداد: ${PersianFormatters.formatCurrency(receipt.refundAmount)} تومان")
        if (receipt.debtOffsetAmount > 0L) {
            sb.appendLine("کسر از مانده بدهی فاکتور: ${PersianFormatters.formatCurrency(receipt.debtOffsetAmount)} تومان")
        }
    }

    if (receipt.paymentSources.isNotEmpty()) {
        sb.appendLine("مبداهای پرداخت و تسویه عودت وجه:")
        receipt.paymentSources.forEachIndexed { i, src ->
            val originStr = if (src.sourceType == "STORE_ACCOUNT") {
                "حساب فروشگاه (${src.storeBankTitle.ifBlank { "بانک" }})"
            } else {
                "شخص ثالث (${src.thirdPartyPayerName.ifBlank { "شخص ثالث" }})"
            }
            val destStr = when (src.destinationType) {
                "CARD" -> "کارت: ${PersianFormatters.toPersianDigits(src.targetCustomerAccount)}"
                "ACCOUNT" -> "حساب: ${PersianFormatters.toPersianDigits(src.targetCustomerAccount)}"
                "SHABA" -> "شبا: ${PersianFormatters.toPersianDigits(src.targetCustomerAccount)}"
                else -> "نقدی"
            }
            sb.appendLine("${PersianFormatters.toPersianDigits((i + 1).toString())}. $originStr ⟵ مبلغ: ${PersianFormatters.formatCurrency(src.amount)} تومان ($destStr)")
        }
    } else if (receipt.refundMethod == "COMBINED") {
        sb.appendLine("تفکیک پرداخت ترکیبی:")
        if (receipt.cardRefundAmount > 0) {
            sb.appendLine("• کارت: ${PersianFormatters.formatCurrency(receipt.cardRefundAmount)} تومان (به شماره کارت: ${PersianFormatters.toPersianDigits(receipt.customerCardNumber)})")
        }
        if (receipt.accountRefundAmount > 0) {
            sb.appendLine("• حساب: ${PersianFormatters.formatCurrency(receipt.accountRefundAmount)} تومان (به شماره حساب: ${PersianFormatters.toPersianDigits(receipt.customerAccountNumber)})")
        }
        if (receipt.shabaRefundAmount > 0) {
            sb.appendLine("• شبا: ${PersianFormatters.formatCurrency(receipt.shabaRefundAmount)} تومان (به شماره شبا: ${PersianFormatters.toPersianDigits(receipt.customerShebaNumber)})")
        }
        if (receipt.cashRefundAmount > 0) {
            sb.appendLine("• نقدی در صندوق: ${PersianFormatters.formatCurrency(receipt.cashRefundAmount)} تومان")
        }
        if (receipt.creditRefundAmount > 0) {
            sb.appendLine("• اعتبار خرید: ${PersianFormatters.formatCurrency(receipt.creditRefundAmount)} تومان")
        }
    } else {
        if (receipt.customerCardNumber.isNotBlank()) {
            sb.appendLine("به شماره کارت: ${PersianFormatters.toPersianDigits(receipt.customerCardNumber)}")
        }
        if (receipt.customerAccountNumber.isNotBlank()) {
            sb.appendLine("به شماره حساب: ${PersianFormatters.toPersianDigits(receipt.customerAccountNumber)}")
        }
        if (receipt.customerShebaNumber.isNotBlank()) {
            sb.appendLine("به شماره شبا: ${PersianFormatters.toPersianDigits(receipt.customerShebaNumber)}")
        }
    }

    if (receipt.customerBankName.isNotBlank()) {
        sb.appendLine("بانک مقصد: ${receipt.customerBankName}")
    }
    if (receipt.trackingCode.isNotBlank()) {
        sb.appendLine("کد پیگیری تراکنش: ${PersianFormatters.toPersianDigits(receipt.trackingCode)}")
    }
    sb.appendLine("━━━━━━━━━━━━━━━━━━━")
    sb.appendLine("صادر شده از نرم‌افزار زرنگر")
    return sb.toString()
}

private fun shareText(context: Context, text: String) {
    try {
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, text)
            type = "text/plain"
        }
        val shareIntent = Intent.createChooser(sendIntent, "ارسال رسید عودت وجه")
        shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(shareIntent)
    } catch (_: Exception) {}
}
