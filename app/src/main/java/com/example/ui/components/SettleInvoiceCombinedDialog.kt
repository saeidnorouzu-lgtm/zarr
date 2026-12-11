package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.SalesDepositPaymentEntry
import com.example.data.model.SalesPaymentEntryFormatter
import com.example.data.model.SalesPosPaymentEntry
import com.example.data.preferences.SellerProfilePreferences
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import kotlin.math.abs

/**
 * دیالوگ تسویه کامل مانده بدهی فاکتور با الگوی پرداخت ترکیبی تیک‌دار
 * و پشتیبانی از افزودن چند کارتخوان، چند واریز به حساب و چند واریز شخص ثالث
 */
@Composable
fun SettleInvoiceCombinedDialog(
    invoice: SalesInvoiceEntity,
    onDismiss: () -> Unit,
    onConfirmSettle: (paymentMethod: String, bankAccountInfo: String, settlementDetailNote: String) -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current

    val maxPayable = remember(invoice.finalPrice, invoice.paidAmount, invoice.remainingAmount) {
        minOf(
            invoice.remainingAmount.coerceAtLeast(0L),
            (invoice.finalPrice - invoice.paidAmount).coerceAtLeast(0L)
        ).coerceAtLeast(0L)
    }

    val posDevices = remember { SellerProfilePreferences.getPosDevices(context) }
    val bankAccounts = remember { SellerProfilePreferences.getBankAccounts(context) }

    // تیک فعال‌سازی هر روش پرداخت
    var isPosChecked by remember(invoice.id) { mutableStateOf(true) }
    var isDepositChecked by remember(invoice.id) { mutableStateOf(false) }
    var isCashChecked by remember(invoice.id) { mutableStateOf(false) }
    var isThirdPartyChecked by remember(invoice.id) { mutableStateOf(false) }

    // ردیف‌های پویا برای کارتخوان، واریزی و واریز شخص ثالث
    var posEntries by remember(invoice.id, posDevices) {
        mutableStateOf(listOf(SalesPosPaymentEntry(selectedPosDevice = posDevices.firstOrNull())))
    }
    var depositEntries by remember(invoice.id, bankAccounts) {
        mutableStateOf(listOf(SalesDepositPaymentEntry(selectedBankAccount = bankAccounts.firstOrNull())))
    }
    var cashAmountInput by remember(invoice.id) { mutableStateOf("") }
    var thirdPartyEntries by remember(invoice.id, bankAccounts) {
        mutableStateOf(
            listOf(
                SalesDepositPaymentEntry(
                    selectedBankAccount = bankAccounts.firstOrNull(),
                    isThirdParty = true
                )
            )
        )
    }

    val checkedCount = (if (isPosChecked) 1 else 0) +
        (if (isDepositChecked) 1 else 0) +
        (if (isCashChecked) 1 else 0) +
        (if (isThirdPartyChecked) 1 else 0)

    val totalActiveRows = (if (isPosChecked) posEntries.size else 0) +
        (if (isDepositChecked) depositEntries.size else 0) +
        (if (isCashChecked) 1 else 0) +
        (if (isThirdPartyChecked) thirdPartyEntries.size else 0)
    val isSingleAutoFullMode = totalActiveRows == 1

    LaunchedEffect(totalActiveRows, maxPayable) {
        if (totalActiveRows <= 1) {
            if (cashAmountInput.isNotBlank()) cashAmountInput = ""
            if (posEntries.any { it.amount.isNotBlank() }) {
                posEntries = posEntries.map { it.copy(amount = "") }
            }
            if (depositEntries.any { it.amount.isNotBlank() }) {
                depositEntries = depositEntries.map { it.copy(amount = "") }
            }
            if (thirdPartyEntries.any { it.amount.isNotBlank() }) {
                thirdPartyEntries = thirdPartyEntries.map { it.copy(amount = "") }
            }
        }
    }

    val parsedPosAmount = remember(isPosChecked, posEntries, isSingleAutoFullMode, maxPayable) {
        if (!isPosChecked) 0L
        else if (isSingleAutoFullMode) maxPayable
        else posEntries.sumOf { PersianFormatters.parseToman(it.amount) }
    }
    val parsedDepositAmount = remember(isDepositChecked, depositEntries, isSingleAutoFullMode, maxPayable) {
        if (!isDepositChecked) 0L
        else if (isSingleAutoFullMode) maxPayable
        else depositEntries.sumOf { PersianFormatters.parseToman(it.amount) }
    }
    val parsedCashAmount = remember(isCashChecked, cashAmountInput, isSingleAutoFullMode, maxPayable) {
        if (!isCashChecked) 0L
        else if (isSingleAutoFullMode) maxPayable
        else PersianFormatters.parseToman(cashAmountInput)
    }
    val parsedThirdPartyAmount = remember(isThirdPartyChecked, thirdPartyEntries, isSingleAutoFullMode, maxPayable) {
        if (!isThirdPartyChecked) 0L
        else if (isSingleAutoFullMode) maxPayable
        else thirdPartyEntries.sumOf { PersianFormatters.parseToman(it.amount) }
    }

    val totalEntered = parsedPosAmount + parsedDepositAmount + parsedCashAmount + parsedThirdPartyAmount
    val difference = maxPayable - totalEntered
    val isBalanced = maxPayable <= 0L || difference == 0L

    val accentBlue = Color(0xFF0284C7)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldGlow,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "تسویه کامل فاکتور",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        color = colors.textPrimary
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text(
                        text = "فاکتور شماره «${PersianFormatters.toPersianDigits(invoice.invoiceNumber)}» به نام «${invoice.customerName}»",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )

                    // خلاصه وضعیت بدهی فاکتور
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardBackground)
                            .border(1.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SettleSummaryRow(
                            label = "مبلغ کل فاکتور:",
                            value = "${PersianFormatters.formatCurrency(invoice.finalPrice)} تومان",
                            valueColor = colors.textPrimary
                        )
                        SettleSummaryRow(
                            label = "دریافتی تاکنون:",
                            value = "${PersianFormatters.formatCurrency(invoice.paidAmount)} تومان",
                            valueColor = EmeraldGlow
                        )
                        SettleSummaryRow(
                            label = "مانده جهت تسویه کامل:",
                            value = "${PersianFormatters.formatCurrency(maxPayable)} تومان",
                            valueColor = Color(0xFFEF4444),
                            isBold = true
                        )
                    }

                    Text(
                        text = "روش‌های دریافت مانده (تک‌روش، ترکیبی یا چند کارتخوان/واریز):",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    // ۱. کارتخوان بانکی (تکی یا چند دستگاه مختلف)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isPosChecked) accentBlue.copy(alpha = 0.08f) else colors.cardBackground)
                            .border(
                                1.dp,
                                if (isPosChecked) accentBlue.copy(alpha = 0.45f) else colors.cardBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isPosChecked && checkedCount > 1) isPosChecked = false
                                    else isPosChecked = true
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Checkbox(
                                    checked = isPosChecked,
                                    onCheckedChange = { checked ->
                                        if (!checked && checkedCount <= 1) return@Checkbox
                                        isPosChecked = checked
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = accentBlue),
                                    modifier = Modifier.testTag("settle_checkbox_pos")
                                )
                                Icon(Icons.Default.PointOfSale, contentDescription = null, tint = accentBlue, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "کارتخوان بانکی",
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isPosChecked) FontWeight.Bold else FontWeight.Medium,
                                    color = colors.textPrimary
                                )
                            }
                            if (isPosChecked && posEntries.size == 1 && !isSingleAutoFullMode && difference > 0L) {
                                TextButton(
                                    onClick = {
                                        val nextVal = PersianFormatters.formatCurrency(parsedPosAmount + difference)
                                        posEntries = posEntries.mapIndexed { idx, item ->
                                            if (idx == 0) item.copy(amount = nextVal) else item
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("+ تخصیص مانده", fontSize = 10.5.sp, color = EmeraldGlow, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (isPosChecked) {
                            MultiPosPaymentRows(
                                entries = posEntries,
                                onEntriesChange = { updated ->
                                    posEntries = updated.ifEmpty {
                                        listOf(SalesPosPaymentEntry(selectedPosDevice = posDevices.firstOrNull()))
                                    }
                                },
                                posDevices = posDevices,
                                isSingleAutoFullMode = isSingleAutoFullMode,
                                remainingDifference = difference,
                                autoFullAmount = maxPayable,
                                isPrepaymentMode = false,
                                showTrackingCode = false,
                                addButtonTestTag = "settle_add_pos_source_button"
                            )
                        }
                    }

                    // ۲. واریزی به حساب / کارت‌به‌کارت / شبا (تکی یا چند واریز مختلف)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isDepositChecked) accentBlue.copy(alpha = 0.08f) else colors.cardBackground)
                            .border(
                                1.dp,
                                if (isDepositChecked) accentBlue.copy(alpha = 0.45f) else colors.cardBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isDepositChecked && checkedCount > 1) isDepositChecked = false
                                    else isDepositChecked = true
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Checkbox(
                                    checked = isDepositChecked,
                                    onCheckedChange = { checked ->
                                        if (!checked && checkedCount <= 1) return@Checkbox
                                        isDepositChecked = checked
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = accentBlue),
                                    modifier = Modifier.testTag("settle_checkbox_deposit")
                                )
                                Icon(Icons.Default.AccountBalance, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "واریزی / کارت‌به‌کارت / شبا",
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isDepositChecked) FontWeight.Bold else FontWeight.Medium,
                                    color = colors.textPrimary
                                )
                            }
                            if (isDepositChecked && depositEntries.size == 1 && !isSingleAutoFullMode && difference > 0L) {
                                TextButton(
                                    onClick = {
                                        val nextVal = PersianFormatters.formatCurrency(parsedDepositAmount + difference)
                                        depositEntries = depositEntries.mapIndexed { idx, item ->
                                            if (idx == 0) item.copy(amount = nextVal) else item
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("+ تخصیص مانده", fontSize = 10.5.sp, color = EmeraldGlow, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (isDepositChecked) {
                            MultiDepositPaymentRows(
                                entries = depositEntries,
                                onEntriesChange = { updated ->
                                    depositEntries = updated.ifEmpty {
                                        listOf(SalesDepositPaymentEntry(selectedBankAccount = bankAccounts.firstOrNull()))
                                    }
                                },
                                bankAccounts = bankAccounts,
                                isSingleAutoFullMode = isSingleAutoFullMode,
                                remainingDifference = difference,
                                autoFullAmount = maxPayable,
                                isPrepaymentMode = false,
                                showDatePicker = false,
                                showThirdPartyToggle = false,
                                forceThirdParty = false,
                                addButtonLabel = "افزودن واریز جدید +",
                                addButtonTestTag = "settle_add_deposit_source_button"
                            )
                        }
                    }

                    // ۳. پرداخت نقدی (وجه نقد)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isCashChecked) accentBlue.copy(alpha = 0.08f) else colors.cardBackground)
                            .border(
                                1.dp,
                                if (isCashChecked) accentBlue.copy(alpha = 0.45f) else colors.cardBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isCashChecked && checkedCount > 1) isCashChecked = false
                                    else isCashChecked = true
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Checkbox(
                                    checked = isCashChecked,
                                    onCheckedChange = { checked ->
                                        if (!checked && checkedCount <= 1) return@Checkbox
                                        isCashChecked = checked
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = accentBlue),
                                    modifier = Modifier.testTag("settle_checkbox_cash")
                                )
                                Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "پرداخت نقدی (وجه نقد)",
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isCashChecked) FontWeight.Bold else FontWeight.Medium,
                                    color = colors.textPrimary
                                )
                            }
                            if (isCashChecked && !isSingleAutoFullMode && difference > 0L) {
                                TextButton(
                                    onClick = {
                                        cashAmountInput = PersianFormatters.formatCurrency(parsedCashAmount + difference)
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("+ تخصیص مانده", fontSize = 10.5.sp, color = EmeraldGlow, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (isCashChecked && (!isSingleAutoFullMode || cashAmountInput.isNotBlank())) {
                            SettleAmountField(
                                value = cashAmountInput,
                                onValueChange = { cashAmountInput = SalesPaymentEntryFormatter.formatDigitsInput(it) },
                                label = "مبلغ نقدی (تومان)",
                                placeholder = if (isSingleAutoFullMode) PersianFormatters.formatCurrency(maxPayable) else "مبلغ وجه نقد"
                            )
                        }
                    }

                    // ۴. واریز توسط شخص دیگر (شخص ثالث) به حساب فروشگاه (تکی یا چندگانه)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isThirdPartyChecked) Color(0xFFF59E0B).copy(alpha = 0.08f) else colors.cardBackground)
                            .border(
                                1.dp,
                                if (isThirdPartyChecked) Color(0xFFF59E0B).copy(alpha = 0.5f) else colors.cardBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isThirdPartyChecked && checkedCount > 1) isThirdPartyChecked = false
                                    else isThirdPartyChecked = true
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Checkbox(
                                    checked = isThirdPartyChecked,
                                    onCheckedChange = { checked ->
                                        if (!checked && checkedCount <= 1) return@Checkbox
                                        isThirdPartyChecked = checked
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = Color(0xFFD97706)),
                                    modifier = Modifier.testTag("settle_checkbox_third_party")
                                )
                                Icon(Icons.Default.Person, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(18.dp))
                                Text(
                                    text = "واریز توسط شخص دیگر (ثالث)",
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isThirdPartyChecked) FontWeight.Bold else FontWeight.Medium,
                                    color = colors.textPrimary
                                )
                            }
                            if (isThirdPartyChecked && thirdPartyEntries.size == 1 && !isSingleAutoFullMode && difference > 0L) {
                                TextButton(
                                    onClick = {
                                        val nextVal = PersianFormatters.formatCurrency(parsedThirdPartyAmount + difference)
                                        thirdPartyEntries = thirdPartyEntries.mapIndexed { idx, item ->
                                            if (idx == 0) item.copy(amount = nextVal) else item
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("+ تخصیص مانده", fontSize = 10.5.sp, color = EmeraldGlow, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (isThirdPartyChecked) {
                            MultiDepositPaymentRows(
                                entries = thirdPartyEntries,
                                onEntriesChange = { updated ->
                                    thirdPartyEntries = updated.ifEmpty {
                                        listOf(
                                            SalesDepositPaymentEntry(
                                                selectedBankAccount = bankAccounts.firstOrNull(),
                                                isThirdParty = true
                                            )
                                        )
                                    }
                                },
                                bankAccounts = bankAccounts,
                                isSingleAutoFullMode = isSingleAutoFullMode,
                                remainingDifference = difference,
                                autoFullAmount = maxPayable,
                                isPrepaymentMode = false,
                                showDatePicker = false,
                                showThirdPartyToggle = false,
                                forceThirdParty = true,
                                addButtonLabel = "افزودن واریز شخص ثالث جدید +",
                                addButtonTestTag = "settle_add_third_party_source_button"
                            )
                        }
                    }

                    // وضعیت تراز جمع پرداختی‌ها با مانده بدهی
                    if (!isSingleAutoFullMode || !isBalanced) {
                        val statusColor = when {
                            isBalanced -> EmeraldGlow
                            difference > 0L -> Color(0xFFD97706)
                            else -> Color(0xFFEF4444)
                        }
                        val statusText = when {
                            isBalanced -> "✓ جمع مبالغ واردشده دقیقاً با مانده بدهی برابر است."
                            difference > 0L -> "کسری تا تسویه کامل: ${PersianFormatters.formatCurrency(difference)} تومان"
                            else -> "مبلغ واردشده ${PersianFormatters.formatCurrency(-difference)} تومان بیشتر از مانده بدهی است."
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(statusColor.copy(alpha = 0.12f))
                                .border(1.dp, statusColor.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "جمع واردشده: ${PersianFormatters.formatCurrency(totalEntered)} تومان از ${PersianFormatters.formatCurrency(maxPayable)} تومان",
                                color = colors.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = statusText,
                                color = statusColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val activeParts = mutableListOf<String>()
                        val bankSummaries = mutableListOf<String>()
                        val activeMethods = mutableListOf<String>()

                        if (isPosChecked && parsedPosAmount > 0L) {
                            activeMethods.add("POS")
                            val resolvedPos = if (isSingleAutoFullMode) {
                                listOf(posEntries.first() to maxPayable)
                            } else {
                                posEntries.mapNotNull { entry ->
                                    val amt = PersianFormatters.parseToman(entry.amount)
                                    if (amt > 0L) entry to amt else null
                                }
                            }
                            resolvedPos.forEach { (entry, amt) ->
                                activeParts.add(
                                    SalesPaymentEntryFormatter.formatPosEntryDetail(
                                        entry = entry,
                                        resolvedAmount = amt,
                                        fallbackDevice = posDevices.firstOrNull(),
                                        includeAmount = true
                                    )
                                )
                                val posLabel = (entry.selectedPosDevice ?: posDevices.firstOrNull())?.displayTitle?.takeIf { it.isNotBlank() }
                                if (posLabel != null) bankSummaries.add(posLabel)
                            }
                        }

                        if (isDepositChecked && parsedDepositAmount > 0L) {
                            activeMethods.add("DEPOSIT")
                            val resolvedDep = if (isSingleAutoFullMode) {
                                listOf(depositEntries.first() to maxPayable)
                            } else {
                                depositEntries.mapNotNull { entry ->
                                    val amt = PersianFormatters.parseToman(entry.amount)
                                    if (amt > 0L) entry to amt else null
                                }
                            }
                            resolvedDep.forEach { (entry, amt) ->
                                activeParts.add(
                                    SalesPaymentEntryFormatter.formatDepositEntryDetail(
                                        entry = entry,
                                        resolvedAmount = amt,
                                        fallbackBank = bankAccounts.firstOrNull(),
                                        includeAmount = true
                                    )
                                )
                                val bankLabel = (entry.selectedBankAccount ?: bankAccounts.firstOrNull())?.bankAndOwnerTitle?.takeIf { it.isNotBlank() }
                                if (bankLabel != null) bankSummaries.add(bankLabel)
                            }
                        }

                        if (isCashChecked && parsedCashAmount > 0L) {
                            activeMethods.add("CASH")
                            activeParts.add("نقدی: ${PersianFormatters.formatCurrency(parsedCashAmount)} ت")
                        }

                        if (isThirdPartyChecked && parsedThirdPartyAmount > 0L) {
                            activeMethods.add("THIRD_PARTY")
                            val resolvedThird = if (isSingleAutoFullMode) {
                                listOf(thirdPartyEntries.first().copy(isThirdParty = true) to maxPayable)
                            } else {
                                thirdPartyEntries.mapNotNull { entry ->
                                    val amt = PersianFormatters.parseToman(entry.amount)
                                    if (amt > 0L) entry.copy(isThirdParty = true) to amt else null
                                }
                            }
                            resolvedThird.forEach { (entry, amt) ->
                                activeParts.add(
                                    SalesPaymentEntryFormatter.formatDepositEntryDetail(
                                        entry = entry,
                                        resolvedAmount = amt,
                                        fallbackBank = bankAccounts.firstOrNull(),
                                        includeAmount = true
                                    )
                                )
                                val payer = entry.payerName.trim().ifBlank { "شخص ثالث" }
                                val bankLabel = (entry.selectedBankAccount ?: bankAccounts.firstOrNull())?.bankAndOwnerTitle?.takeIf { it.isNotBlank() }
                                if (bankLabel != null) bankSummaries.add("$bankLabel (شخص ثالث: $payer)")
                            }
                        }

                        val resolvedMethod = when {
                            activeMethods.size > 1 -> "COMBINED"
                            activeMethods.size == 1 -> activeMethods.first()
                            else -> "POS"
                        }
                        onConfirmSettle(
                            resolvedMethod,
                            bankSummaries.distinct().joinToString(" | "),
                            activeParts.joinToString(" + ")
                        )
                    },
                    enabled = checkedCount >= 1 && isBalanced,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGlow),
                    modifier = Modifier.testTag("confirm_settle_invoice_button")
                ) {
                    Text("تأیید و ثبت تسویه کامل", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("cancel_settle_invoice_button")
                ) {
                    Text("انصراف", color = colors.textSecondary)
                }
            },
            containerColor = colors.cardElevated,
            shape = RoundedCornerShape(16.dp)
        )
    }
}

@Composable
private fun SettleSummaryRow(
    label: String,
    value: String,
    valueColor: Color,
    isBold: Boolean = false
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.sp,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.SemiBold
        )
    }
}

@Composable
private fun SettleAmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String
) {
    val colors = LocalAppColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp) },
        placeholder = { Text(placeholder, fontSize = 11.sp, color = colors.textSecondary.copy(alpha = 0.6f)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = TextStyle(
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            textDirection = TextDirection.Ltr
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = EmeraldGlow,
            unfocusedBorderColor = colors.cardBorder,
            focusedContainerColor = colors.inputBackground,
            unfocusedContainerColor = colors.inputBackground
        ),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    )
}
