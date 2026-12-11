package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.InvoiceInstallment
import com.example.data.model.SalesDepositPaymentEntry
import com.example.data.model.SalesPosPaymentEntry
import com.example.data.preferences.SellerBankAccount
import com.example.data.preferences.SellerPosDevice
import com.example.ui.components.MultiDepositPaymentRows
import com.example.ui.components.MultiPosPaymentRows
import com.example.ui.components.PersianFormatters
import com.example.data.util.MoneyMath
import com.example.ui.theme.*
import java.util.Locale

@Composable
fun InstallmentPaymentSection(
    finalPrice: Long,
    isInstallmentPosChecked: Boolean,
    onInstallmentPosCheckedChange: (Boolean) -> Unit,
    installmentPosEntries: List<SalesPosPaymentEntry>,
    onInstallmentPosEntriesChange: (List<SalesPosPaymentEntry>) -> Unit,
    posDevices: List<SellerPosDevice>,
    isInstallmentDepositChecked: Boolean,
    onInstallmentDepositCheckedChange: (Boolean) -> Unit,
    installmentDepositEntries: List<SalesDepositPaymentEntry>,
    onInstallmentDepositEntriesChange: (List<SalesDepositPaymentEntry>) -> Unit,
    bankAccounts: List<SellerBankAccount>,
    customBankInput: String,
    isInstallmentCashChecked: Boolean,
    onInstallmentCashCheckedChange: (Boolean) -> Unit,
    installmentCashAmountInput: String,
    onInstallmentCashAmountChange: (String) -> Unit,
    installmentCheckedCount: Int,
    parsedInstallmentPosAmount: Long,
    parsedInstallmentDepositAmount: Long,
    parsedInstallmentCashAmount: Long,
    totalInstallmentPrepayment: Long,
    remainingAmount: Long,
    installmentPrepaymentDifference: Long,
    installmentCount: Int,
    onInstallmentCountChange: (Int) -> Unit,
    installmentIntervalDays: Int,
    onInstallmentIntervalDaysChange: (Int) -> Unit,
    installmentsList: List<InvoiceInstallment>,
    onInstallmentsListChange: (List<InvoiceInstallment>) -> Unit,
    onOpenDatePickerForInstallment: (Pair<Int, InvoiceInstallment>) -> Unit,
    selectedDueDays: Int,
    onSelectedDueDaysChange: (Int) -> Unit,
    customDueDateInput: String,
    onCustomDueDateInputChange: (String) -> Unit,
    hasDueReminder: Boolean,
    onHasDueReminderChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current

    val isInstallmentPrepayFullyCovered = installmentCheckedCount > 1 && totalInstallmentPrepayment >= finalPrice
    val isInstallmentCashDisabled = isInstallmentPrepayFullyCovered && parsedInstallmentCashAmount <= 0L
    val installmentCashHint = if (isInstallmentCashDisabled) "پرداختی کامل است" else "مبلغ پیش‌پرداخت نقدی (تومان)"

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardElevated)
                .border(1.dp, GoldPrimary.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text(
                text = "روش‌های پیش‌پرداخت (امکان تیک‌زدن و پرداخت ترکیبی):",
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )

            // گزینه ۱ اقساطی: کارتخوان
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isInstallmentPosChecked) Color(0xFF0284C7).copy(alpha = 0.08f) else colors.cardBackground)
                    .border(1.dp, if (isInstallmentPosChecked) (if (colors.isDark && colors.isGlass) colors.cardBorderHighlight else Color(0xFF0284C7).copy(alpha = 0.4f)) else colors.cardBorder, RoundedCornerShape(10.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onInstallmentPosCheckedChange(!isInstallmentPosChecked) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Checkbox(
                            checked = isInstallmentPosChecked,
                            onCheckedChange = { onInstallmentPosCheckedChange(it) },
                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF0284C7))
                        )
                        Icon(Icons.Default.PointOfSale, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(18.dp))
                        Text(
                            text = "پیش‌پرداخت کارتخوان بانکی",
                            fontSize = 12.5.sp,
                            fontWeight = if (isInstallmentPosChecked) FontWeight.Bold else FontWeight.Medium,
                            color = colors.textPrimary
                        )
                    }
                }

                if (isInstallmentPosChecked) {
                    MultiPosPaymentRows(
                        entries = installmentPosEntries,
                        onEntriesChange = onInstallmentPosEntriesChange,
                        posDevices = posDevices,
                        isSingleAutoFullMode = false,
                        remainingDifference = 0L,
                        autoFullAmount = finalPrice,
                        isPrepaymentMode = true,
                        showTrackingCode = false,
                        addButtonTestTag = "add_installment_pos_source_button"
                    )
                }
            }

            // گزینه ۲ اقساطی: واریزی به حساب (یک یا چند واریز مختلف + شخص ثالث)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isInstallmentDepositChecked) Color(0xFF0284C7).copy(alpha = 0.08f) else colors.cardBackground)
                    .border(1.dp, if (isInstallmentDepositChecked) (if (colors.isDark && colors.isGlass) colors.cardBorderHighlight else Color(0xFF0284C7).copy(alpha = 0.4f)) else colors.cardBorder, RoundedCornerShape(10.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onInstallmentDepositCheckedChange(!isInstallmentDepositChecked) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Checkbox(
                            checked = isInstallmentDepositChecked,
                            onCheckedChange = { onInstallmentDepositCheckedChange(it) },
                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF0284C7))
                        )
                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                        Text(
                            text = "واریزی به حساب بانکی",
                            fontSize = 12.5.sp,
                            fontWeight = if (isInstallmentDepositChecked) FontWeight.Bold else FontWeight.Medium,
                            color = colors.textPrimary
                        )
                    }
                }

                if (isInstallmentDepositChecked) {
                    MultiDepositPaymentRows(
                        entries = installmentDepositEntries,
                        onEntriesChange = onInstallmentDepositEntriesChange,
                        bankAccounts = bankAccounts,
                        customBankInput = customBankInput,
                        isSingleAutoFullMode = false,
                        remainingDifference = 0L,
                        autoFullAmount = finalPrice,
                        isPrepaymentMode = true,
                        showDatePicker = false,
                        showThirdPartyToggle = true,
                        addButtonLabel = "افزودن واریز جدید +",
                        addButtonTestTag = "add_installment_deposit_source_button"
                    )
                }
            }

            // گزینه ۳ اقساطی: نقدی
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isInstallmentCashChecked) Color(0xFF0284C7).copy(alpha = 0.08f) else colors.cardBackground)
                    .border(1.dp, if (isInstallmentCashChecked) (if (colors.isDark && colors.isGlass) colors.cardBorderHighlight else Color(0xFF0284C7).copy(alpha = 0.4f)) else colors.cardBorder, RoundedCornerShape(10.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onInstallmentCashCheckedChange(!isInstallmentCashChecked) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Checkbox(
                            checked = isInstallmentCashChecked,
                            onCheckedChange = { onInstallmentCashCheckedChange(it) },
                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF0284C7))
                        )
                        Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(18.dp))
                        Text(
                            text = "پیش‌پرداخت نقدی (وجه نقد)",
                            fontSize = 12.5.sp,
                            fontWeight = if (isInstallmentCashChecked) FontWeight.Bold else FontWeight.Medium,
                            color = colors.textPrimary
                        )
                    }
                }

                if (isInstallmentCashChecked) {
                    CompactInvoiceInputField(
                        value = if (isInstallmentCashDisabled) "" else installmentCashAmountInput,
                        onValueChange = { newVal ->
                            val digits = PersianFormatters.normalizeToEnglishDigits(newVal).replace(",", "").filter { it.isDigit() }
                            val num = digits.toLongOrNull()
                            onInstallmentCashAmountChange(if (num != null) PersianFormatters.formatCurrency(num) else digits)
                        },
                        hint = installmentCashHint,
                        icon = Icons.Default.MonetizationOn,
                        iconTint = EmeraldGlow,
                        keyboardType = KeyboardType.Number,
                        textDirectionLtr = true,
                        highlightOnFocus = true,
                        enabled = !isInstallmentCashDisabled,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // نمایش زنده و خودکار مجموع پیش‌پرداخت و مانده بدهی
            val prepayExcess = (totalInstallmentPrepayment - finalPrice).coerceAtLeast(0L)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        when {
                            prepayExcess >= 1L -> Color(0xFFF59E0B).copy(alpha = 0.14f)
                            remainingAmount > 0L -> Color(0xFFEF4444).copy(alpha = 0.12f)
                            else -> EmeraldGlow.copy(alpha = 0.12f)
                        }
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        prepayExcess >= 1L -> "پیش‌پرداخت بیش از مبلغ فاکتور:"
                        totalInstallmentPrepayment > 0L -> "پیش‌پرداخت: ${PersianFormatters.formatCurrency(totalInstallmentPrepayment)} ت | مانده بدهی:"
                        else -> "کل مبلغ به عنوان بدهی اقساطی:"
                    },
                    color = when {
                        prepayExcess >= 1L -> Color(0xFFF59E0B)
                        remainingAmount > 0L -> Color(0xFFEF4444)
                        else -> EmeraldGlow
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (prepayExcess >= 1L) {
                        "+ ${PersianFormatters.formatCurrency(prepayExcess)} تومان اضافه"
                    } else {
                        "${PersianFormatters.formatCurrency(remainingAmount)} تومان"
                    },
                    color = when {
                        prepayExcess >= 1L -> Color(0xFFF59E0B)
                        remainingAmount > 0L -> Color(0xFFEF4444)
                        else -> EmeraldGlow
                    },
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // بخش مدیریت و زمان‌بندی اقساط (چندقسطی و تاریخ‌های مجزا)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardBackground)
                .border(1.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(10.dp),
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
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = GoldLight, modifier = Modifier.size(18.dp))
                    Text(
                        text = "زمان‌بندی و پرداخت در چند قسط:",
                        color = colors.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(GoldPrimary.copy(alpha = 0.15f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${PersianFormatters.toPersianDigits(installmentCount.toString())} قسط",
                        color = GoldPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // انتخاب تعداد اقساط با استپر و چیپ‌ها
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "تعداد اقساط مورد نظر:",
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { if (installmentCount > 1) onInstallmentCountChange(installmentCount - 1) },
                        enabled = installmentCount > 1,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (installmentCount > 1) colors.cardElevated else colors.cardElevated.copy(alpha = 0.4f))
                            .border(1.dp, colors.cardBorder, CircleShape)
                    ) {
                        Icon(
                            Icons.Default.Remove,
                            contentDescription = "کاهش قسط",
                            tint = if (installmentCount > 1) colors.textPrimary else colors.textSecondary.copy(alpha = 0.4f),
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Text(
                        text = "${PersianFormatters.toPersianDigits(installmentCount.toString())} قسط",
                        color = GoldPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    IconButton(
                        onClick = { if (installmentCount < 24) onInstallmentCountChange(installmentCount + 1) },
                        enabled = installmentCount < 24,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (installmentCount < 24) colors.cardElevated else colors.cardElevated.copy(alpha = 0.4f))
                            .border(1.dp, colors.cardBorder, CircleShape)
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "افزایش قسط",
                            tint = if (installmentCount < 24) GoldPrimary else colors.textSecondary.copy(alpha = 0.4f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(1, 2, 3, 4, 5, 6, 8, 10, 12).forEach { count ->
                    val isSelected = installmentCount == count
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) GoldPrimary else colors.cardElevated)
                            .border(1.dp, if (isSelected) GoldPrimary else colors.cardBorder, RoundedCornerShape(8.dp))
                            .clickable { onInstallmentCountChange(count) }
                            .padding(horizontal = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (count == 1) "تک‌قسط" else "${PersianFormatters.toPersianDigits(count.toString())} قسط",
                            color = if (isSelected) Color.White else colors.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            if (installmentCount > 1) {
                Text(
                    text = "فاصله زمانی خودکار بین اقساط:",
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    listOf(
                        Pair(7, "هفتگی (۷ روز)"),
                        Pair(15, "۱۵ روزه"),
                        Pair(30, "ماهانه (۳۰ روز)"),
                        Pair(45, "۴۵ روزه"),
                        Pair(60, "۲ ماهه (۶۰ روز)"),
                        Pair(90, "۳ ماهه (۹۰ روز)")
                    ).forEach { (days, title) ->
                        val isSelected = installmentIntervalDays == days
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) Color(0xFF0284C7) else colors.cardElevated)
                                .border(1.dp, if (isSelected) Color(0xFF0284C7) else colors.cardBorder, RoundedCornerShape(8.dp))
                            .clickable { onInstallmentIntervalDaysChange(days) }
                            .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                color = if (isSelected) Color.White else colors.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Text(
                    text = "جدول اقساط (مبالغ و تاریخ‌های سررسید مجزا):",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                installmentsList.forEachIndexed { index, inst ->
                    val instDaysRem = remember(inst.dueDateShamsi) {
                        if (inst.dueDateShamsi.isNotBlank()) PersianFormatters.calculateDaysRemainingToShamsiDate(inst.dueDateShamsi) else 0
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardElevated)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(GoldPrimary.copy(alpha = 0.2f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "قسط ${PersianFormatters.toPersianDigits(inst.installmentNumber.toString())}",
                                        color = GoldLight,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Text(
                                    text = "سررسید: ${PersianFormatters.toPersianDigits(inst.dueDateShamsi)}",
                                    color = CyanAccent,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Text(
                                    text = "(${PersianFormatters.toPersianDigits(instDaysRem.coerceAtLeast(0).toString())} روز)",
                                    color = colors.textSecondary,
                                    fontSize = 10.5.sp
                                )
                            }

                            TextButton(
                                onClick = {
                                    onOpenDatePickerForInstallment(Pair(index, inst))
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(14.dp), tint = GoldLight)
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "تغییر تاریخ",
                                    color = GoldLight,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        CompactInvoiceInputField(
                            value = if (inst.amount > 0L) PersianFormatters.formatCurrency(inst.amount) else "",
                            onValueChange = { newVal ->
                                val digits = PersianFormatters.normalizeToEnglishDigits(newVal).replace(",", "").filter { it.isDigit() }
                                val num = digits.toLongOrNull() ?: 0L
                                val list = installmentsList.toMutableList()
                                if (index in list.indices) {
                                    list[index] = list[index].copy(amount = num)
                                    onInstallmentsListChange(list)
                                }
                            },
                            hint = "مبلغ قسط ${PersianFormatters.toPersianDigits(inst.installmentNumber.toString())} (تومان)",
                            icon = Icons.Default.MonetizationOn,
                            iconTint = EmeraldGlow,
                            keyboardType = KeyboardType.Number,
                            textDirectionLtr = true,
                            highlightOnFocus = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                val currentSum = installmentsList.sumOf { it.amount }
                val diff = remainingAmount - currentSum
                if (kotlin.math.abs(diff) >= 1L) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "اختلاف با مانده بدهی: ${PersianFormatters.formatCurrency(kotlin.math.abs(diff))} ت",
                            color = Color(0xFFEF4444),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )

                        TextButton(
                            onClick = {
                                if (installmentsList.isNotEmpty() && remainingAmount > 0L) {
                                    val splitAmounts = MoneyMath.splitInstallmentsExact(remainingAmount, installmentsList.size)
                                    val balanced = installmentsList.mapIndexed { idx, item ->
                                        item.copy(amount = splitAmounts.getOrElse(idx) { 0L })
                                    }
                                    onInstallmentsListChange(balanced)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("⚡ تراز خودکار اقساط", fontSize = 11.sp, color = EmeraldGlow, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Text(
                    text = "موعد سررسید تسویه تک‌قسط:",
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    DueDaysChip(
                        title = "۷ روز",
                        days = 7,
                        isSelected = selectedDueDays == 7,
                        onClick = {
                            onSelectedDueDaysChange(7)
                            onCustomDueDateInputChange(PersianFormatters.getShamsiDateDaysFromNow(7))
                        }
                    )
                    DueDaysChip(
                        title = "۱۵ روز",
                        days = 15,
                        isSelected = selectedDueDays == 15,
                        onClick = {
                            onSelectedDueDaysChange(15)
                            onCustomDueDateInputChange(PersianFormatters.getShamsiDateDaysFromNow(15))
                        }
                    )
                    DueDaysChip(
                        title = "۱ ماه",
                        days = 30,
                        isSelected = selectedDueDays == 30,
                        onClick = {
                            onSelectedDueDaysChange(30)
                            onCustomDueDateInputChange(PersianFormatters.getShamsiDateDaysFromNow(30))
                        }
                    )
                    DueDaysChip(
                        title = "۲ ماه",
                        days = 60,
                        isSelected = selectedDueDays == 60,
                        onClick = {
                            onSelectedDueDaysChange(60)
                            onCustomDueDateInputChange(PersianFormatters.getShamsiDateDaysFromNow(60))
                        }
                    )
                }

                val todayJalali = remember { PersianFormatters.getShamsiDateDaysAgo(0) }
                val parsedDue = remember(customDueDateInput) {
                    val clean = PersianFormatters.normalizeToEnglishDigits(customDueDateInput)
                        .replace("/", "").replace("-", "").trim()
                    if (clean.length == 8) {
                        val y = clean.substring(0, 4).toIntOrNull()
                        val m = clean.substring(4, 6).toIntOrNull()
                        val d = clean.substring(6, 8).toIntOrNull()
                        if (y != null && m != null && d != null) Triple(y, m, d) else null
                    } else null
                }
                var selectedYear by remember { mutableStateOf(parsedDue?.first ?: todayJalali.year) }
                var selectedMonth by remember { mutableStateOf(parsedDue?.second ?: todayJalali.month) }
                var selectedDay by remember { mutableStateOf(parsedDue?.third ?: todayJalali.day) }

                LaunchedEffect(parsedDue) {
                    if (parsedDue != null) {
                        selectedYear = parsedDue.first
                        selectedMonth = parsedDue.second
                        selectedDay = parsedDue.third
                    }
                }

                val emitSpinnerDate: (Int, Int, Int) -> Unit = { y, m, d ->
                    val maxD = when (m) {
                        in 1..6 -> 31
                        in 7..11 -> 30
                        12 -> 29
                        else -> 31
                    }
                    val safeDay = d.coerceIn(1, maxD)
                    selectedYear = y
                    selectedMonth = m
                    selectedDay = safeDay
                    onSelectedDueDaysChange(-1)
                    onCustomDueDateInputChange(String.format(Locale.US, "%04d/%02d/%02d", y, m, safeDay))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val yearsList = (todayJalali.year..(todayJalali.year + 10)).toList()
                    ShamsiDateSpinner(
                        selectedValue = PersianFormatters.toPersianDigits(selectedYear.toString()),
                        items = yearsList.map { PersianFormatters.toPersianDigits(it.toString()) },
                        onItemSelected = { idx: Int ->
                            emitSpinnerDate(yearsList[idx], selectedMonth, selectedDay)
                        },
                        modifier = Modifier.weight(1f)
                    )

                    val monthsList = (1..12).toList()
                    ShamsiDateSpinner(
                        selectedValue = PersianFormatters.getPersianMonthName(selectedMonth),
                        items = monthsList.map { PersianFormatters.getPersianMonthName(it) },
                        onItemSelected = { idx: Int ->
                            emitSpinnerDate(selectedYear, monthsList[idx], selectedDay)
                        },
                        modifier = Modifier.weight(1.2f)
                    )

                    val maxDays = when (selectedMonth) {
                        in 1..6 -> 31
                        in 7..11 -> 30
                        12 -> 29
                        else -> 31
                    }
                    val daysList = (1..maxDays).toList()
                    val clampedDay = selectedDay.coerceIn(1, maxDays)
                    ShamsiDateSpinner(
                        selectedValue = PersianFormatters.toPersianDigits(clampedDay.toString()),
                        items = daysList.map { PersianFormatters.toPersianDigits(it.toString()) },
                        onItemSelected = { idx: Int ->
                            emitSpinnerDate(selectedYear, selectedMonth, daysList[idx])
                        },
                        modifier = Modifier.weight(0.9f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val firstDue = if (installmentCount > 1) installmentsList.firstOrNull()?.dueDateShamsi ?: "" else customDueDateInput
                val daysRem = if (firstDue.isNotBlank()) PersianFormatters.calculateDaysRemainingToShamsiDate(firstDue) else 0
                Text(
                    text = if (daysRem > 0) "موعد قسط اول: ${PersianFormatters.toPersianDigits(daysRem.toString())} روز آینده" else "تاریخ سررسید تنظیم شد",
                    color = CyanAccent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onHasDueReminderChange(!hasDueReminder) }
                ) {
                    Checkbox(
                        checked = hasDueReminder,
                        onCheckedChange = { onHasDueReminderChange(it) },
                        colors = CheckboxDefaults.colors(checkedColor = GoldPrimary)
                    )
                    Text(
                        text = "آلارم موعد اقساط",
                        color = if (hasDueReminder) GoldPrimary else colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ShamsiDateSpinner(
    selectedValue: String,
    items: List<String>,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    var expanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.inputBackground)
            .border(1.dp, colors.inputBorder, RoundedCornerShape(10.dp))
            .clickable { expanded = true }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = selectedValue,
                color = colors.textPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = CyanAccent,
                modifier = Modifier.size(18.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(colors.cardBackground)
                .heightIn(max = 220.dp)
        ) {
            items.forEachIndexed { index, item ->
                DropdownMenuItem(
                    text = { Text(item, color = colors.textPrimary, fontSize = 13.sp) },
                    onClick = {
                        expanded = false
                        onItemSelected(index)
                    }
                )
            }
        }
    }
}
