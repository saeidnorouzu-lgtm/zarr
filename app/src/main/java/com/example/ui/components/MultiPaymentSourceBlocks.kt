package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SalesDepositPaymentEntry
import com.example.data.model.SalesPaymentEntryFormatter
import com.example.data.model.SalesPosPaymentEntry
import com.example.data.preferences.SellerBankAccount
import com.example.data.preferences.SellerPosDevice
import com.example.ui.screens.CompactInvoiceInputField
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalAppColors

/**
 * لیست پویا ردیف‌های پرداخت با کارتخوان (پشتیبانی از یک یا چند دستگاه کارتخوان مختلف)
 */
@Composable
fun MultiPosPaymentRows(
    entries: List<SalesPosPaymentEntry>,
    onEntriesChange: (List<SalesPosPaymentEntry>) -> Unit,
    posDevices: List<SellerPosDevice>,
    isSingleAutoFullMode: Boolean,
    remainingDifference: Long,
    autoFullAmount: Long,
    isPrepaymentMode: Boolean = false,
    showTrackingCode: Boolean = false,
    addButtonTestTag: String = "add_pos_source_button",
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val accentBlue = Color(0xFF0284C7)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        entries.forEachIndexed { index, entry ->
            var isDropdownOpen by remember(entry.id) { mutableStateOf(false) }
            val parsedEntryAmount = PersianFormatters.parseToman(entry.amount)
            val effectiveDevice = entry.selectedPosDevice ?: posDevices.firstOrNull()
            val showRowHeader = entries.size > 1

            if (index > 0) {
                HorizontalDivider(
                    color = GoldLight.copy(alpha = 0.45f),
                    thickness = 1.dp,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (showRowHeader) {
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.cardBackground.copy(alpha = 0.7f))
                                .border(1.dp, accentBlue.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        } else {
                            Modifier
                        }
                    ),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (showRowHeader) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "کارتخوان شماره ${PersianFormatters.toPersianDigits((index + 1).toString())}",
                            color = accentBlue,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (!isSingleAutoFullMode && remainingDifference > 0L) {
                                TextButton(
                                    onClick = {
                                        val nextVal = PersianFormatters.formatCurrency(parsedEntryAmount + remainingDifference)
                                        onEntriesChange(entries.mapIndexed { i, item ->
                                            if (i == index) item.copy(amount = nextVal) else item
                                        })
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("+ تخصیص مانده", fontSize = 10.5.sp, color = EmeraldGlow, fontWeight = FontWeight.Bold)
                                }
                            }
                            IconButton(
                                onClick = {
                                    onEntriesChange(entries.filterIndexed { i, _ -> i != index })
                                },
                                modifier = Modifier
                                    .size(28.dp)
                                    .testTag("remove_pos_source_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "حذف کارتخوان",
                                    tint = Color(0xFFEF4444),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                // انتخاب دستگاه کارتخوان
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.inputBackground)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                            .clickable { isDropdownOpen = true }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PointOfSale,
                                contentDescription = null,
                                tint = accentBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = effectiveDevice?.displayTitle ?: "دستگاه کارتخوان پیش‌فرض",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Icon(
                            imageVector = if (isDropdownOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = isDropdownOpen,
                        onDismissRequest = { isDropdownOpen = false },
                        modifier = Modifier.background(colors.cardElevated)
                    ) {
                        if (posDevices.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("کارتخوان پیش‌فرض", fontSize = 12.sp) },
                                onClick = { isDropdownOpen = false }
                            )
                        } else {
                            posDevices.forEach { dev ->
                                DropdownMenuItem(
                                    text = {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = dev.name.ifBlank { "کارتخوان" },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                            if (dev.terminalNumber.isNotBlank()) {
                                                Text(
                                                    text = "ترمینال: ${dev.terminalNumber}",
                                                    fontSize = 11.sp,
                                                    color = colors.textSecondary
                                                )
                                            }
                                        }
                                    },
                                    onClick = {
                                        onEntriesChange(entries.mapIndexed { i, item ->
                                            if (i == index) item.copy(selectedPosDevice = dev) else item
                                        })
                                        isDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

                // فیلد مبلغ کارتخوان
                val hint = when {
                    isSingleAutoFullMode -> "مبلغ کارتخوان: ${PersianFormatters.formatCurrency(autoFullAmount)} ت (تسویه کامل)"
                    isPrepaymentMode -> "مبلغ پیش‌پرداخت کارتخوان (تومان)"
                    else -> "مبلغ کارتخوان (تومان)"
                }
                CompactInvoiceInputField(
                    value = if (isSingleAutoFullMode) "" else entry.amount,
                    onValueChange = { newVal ->
                        val formatted = SalesPaymentEntryFormatter.formatDigitsInput(newVal)
                        onEntriesChange(entries.mapIndexed { i, item ->
                            if (i == index) item.copy(amount = formatted) else item
                        })
                    },
                    hint = hint,
                    icon = Icons.Default.PointOfSale,
                    iconTint = accentBlue,
                    keyboardType = KeyboardType.Number,
                    textDirectionLtr = true,
                    highlightOnFocus = true,
                    enabled = !isSingleAutoFullMode,
                    modifier = Modifier.fillMaxWidth()
                )

                if (showTrackingCode) {
                    CompactInvoiceInputField(
                        value = entry.trackingCode,
                        onValueChange = { newVal ->
                            onEntriesChange(entries.mapIndexed { i, item ->
                                if (i == index) item.copy(trackingCode = newVal) else item
                            })
                        },
                        hint = "کد پیگیری کارتخوان (اختیاری)",
                        icon = Icons.Default.ReceiptLong,
                        iconTint = GoldLight,
                        keyboardType = KeyboardType.Number,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // دکمه افزودن کارتخوان جدید +
        Button(
            onClick = {
                val nextDevice = posDevices.getOrNull(entries.size) ?: posDevices.firstOrNull()
                onEntriesChange(entries + SalesPosPaymentEntry(selectedPosDevice = nextDevice))
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .testTag(addButtonTestTag),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (colors.isDark) accentBlue.copy(alpha = 0.22f) else Color(0xFFE0F2FE),
                contentColor = if (colors.isDark) CyanAccent else accentBlue
            )
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("افزودن کارتخوان جدید +", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * لیست پویا ردیف‌های واریز بانکی (پشتیبانی از چند حساب مختلف فروشگاه و واریز توسط شخص ثالث)
 */
@Composable
fun MultiDepositPaymentRows(
    entries: List<SalesDepositPaymentEntry>,
    onEntriesChange: (List<SalesDepositPaymentEntry>) -> Unit,
    bankAccounts: List<SellerBankAccount>,
    customBankInput: String = "",
    isSingleAutoFullMode: Boolean,
    remainingDifference: Long,
    autoFullAmount: Long,
    isPrepaymentMode: Boolean = false,
    showDatePicker: Boolean = true,
    showThirdPartyToggle: Boolean = true,
    forceThirdParty: Boolean = false,
    addButtonLabel: String = "افزودن واریز جدید +",
    addButtonTestTag: String = "add_deposit_source_button",
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val accentColor = if (forceThirdParty) Color(0xFFD97706) else Color(0xFF0284C7)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        entries.forEachIndexed { index, entry ->
            var isBankDropdownOpen by remember(entry.id) { mutableStateOf(false) }
            val parsedEntryAmount = PersianFormatters.parseToman(entry.amount)
            val effectiveBank = entry.selectedBankAccount ?: bankAccounts.firstOrNull()
            val showRowHeader = entries.size > 1
            val isRowThirdParty = forceThirdParty || entry.isThirdParty

            if (index > 0) {
                HorizontalDivider(
                    color = GoldLight.copy(alpha = 0.45f),
                    thickness = 1.dp,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (showRowHeader) {
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.cardBackground.copy(alpha = 0.7f))
                                .border(1.dp, accentColor.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        } else {
                            Modifier
                        }
                    ),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (showRowHeader) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val headerTitle = if (forceThirdParty) {
                            "واریز شخص ثالث شماره ${PersianFormatters.toPersianDigits((index + 1).toString())}"
                        } else {
                            "واریزی شماره ${PersianFormatters.toPersianDigits((index + 1).toString())}"
                        }
                        Text(
                            text = headerTitle,
                            color = accentColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (!isSingleAutoFullMode && remainingDifference > 0L) {
                                TextButton(
                                    onClick = {
                                        val nextVal = PersianFormatters.formatCurrency(parsedEntryAmount + remainingDifference)
                                        onEntriesChange(entries.mapIndexed { i, item ->
                                            if (i == index) item.copy(amount = nextVal) else item
                                        })
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("+ تخصیص مانده", fontSize = 10.5.sp, color = EmeraldGlow, fontWeight = FontWeight.Bold)
                                }
                            }
                            IconButton(
                                onClick = {
                                    onEntriesChange(entries.filterIndexed { i, _ -> i != index })
                                },
                                modifier = Modifier
                                    .size(28.dp)
                                    .testTag("remove_deposit_source_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "حذف واریزی",
                                    tint = Color(0xFFEF4444),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                // انتخاب واریزکننده: خود مشتری یا شخص ثالث
                if (showThirdPartyToggle && !forceThirdParty) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val isCustomerPayer = !entry.isThirdParty
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    if (isCustomerPayer) Color(0xFF0284C7).copy(alpha = 0.14f) else colors.inputBackground
                                )
                                .border(
                                    1.dp,
                                    if (isCustomerPayer) Color(0xFF0284C7) else colors.cardBorder,
                                    RoundedCornerShape(7.dp)
                                )
                                .clickable {
                                    onEntriesChange(entries.mapIndexed { i, item ->
                                        if (i == index) item.copy(isThirdParty = false) else item
                                    })
                                }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "واریز توسط مشتری",
                                fontSize = 11.sp,
                                fontWeight = if (isCustomerPayer) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCustomerPayer) Color(0xFF0284C7) else colors.textSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    if (entry.isThirdParty) Color(0xFFD97706).copy(alpha = 0.16f) else colors.inputBackground
                                )
                                .border(
                                    1.dp,
                                    if (entry.isThirdParty) Color(0xFFD97706) else colors.cardBorder,
                                    RoundedCornerShape(7.dp)
                                )
                                .clickable {
                                    onEntriesChange(entries.mapIndexed { i, item ->
                                        if (i == index) item.copy(isThirdParty = true) else item
                                    })
                                }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "توسط شخص ثالث",
                                fontSize = 11.sp,
                                fontWeight = if (entry.isThirdParty) FontWeight.Bold else FontWeight.Medium,
                                color = if (entry.isThirdParty) Color(0xFFD97706) else colors.textSecondary
                            )
                        }
                    }
                }

                if (isRowThirdParty) {
                    CompactInvoiceInputField(
                        value = entry.payerName,
                        onValueChange = { newVal ->
                            onEntriesChange(entries.mapIndexed { i, item ->
                                if (i == index) item.copy(payerName = newVal) else item
                            })
                        },
                        hint = "نام واریزکننده (شخص ثالث)",
                        icon = Icons.Default.Person,
                        iconTint = Color(0xFFD97706),
                        keyboardType = KeyboardType.Text,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // انتخاب حساب بانکی مقصد (حساب فروشگاه)
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.inputBackground)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                            .clickable { isBankDropdownOpen = true }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalance,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = effectiveBank?.bankAndOwnerTitle
                                    ?: if (customBankInput.isNotBlank()) customBankInput else "انتخاب حساب بانکی فروشگاه",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Icon(
                            imageVector = if (isBankDropdownOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = isBankDropdownOpen,
                        onDismissRequest = { isBankDropdownOpen = false },
                        modifier = Modifier.background(colors.cardElevated)
                    ) {
                        if (bankAccounts.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("هیچ حسابی در تنظیمات ثبت نشده است", fontSize = 12.sp) },
                                onClick = { isBankDropdownOpen = false }
                            )
                        } else {
                            bankAccounts.forEach { acc ->
                                DropdownMenuItem(
                                    text = {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = acc.bankAndOwnerTitle,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                            val numberDetail = acc.primaryNumberLabelAndValue
                                            if (numberDetail != null) {
                                                val displayVal = if (numberDetail.first == "شبا") {
                                                    numberDetail.second.uppercase()
                                                } else {
                                                    PersianFormatters.toPersianDigits(numberDetail.second)
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = "${numberDetail.first}:",
                                                        fontSize = 10.5.sp,
                                                        color = colors.textSecondary
                                                    )
                                                    Text(
                                                        text = displayVal,
                                                        fontSize = 11.sp,
                                                        color = colors.textSecondary,
                                                        style = TextStyle(textDirection = TextDirection.Ltr)
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onClick = {
                                        onEntriesChange(entries.mapIndexed { i, item ->
                                            if (i == index) item.copy(selectedBankAccount = acc) else item
                                        })
                                        isBankDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

                // فیلد مبلغ واریزی
                val hint = when {
                    isSingleAutoFullMode -> "مبلغ واریزی: ${PersianFormatters.formatCurrency(autoFullAmount)} ت (تسویه کامل)"
                    forceThirdParty -> "مبلغ واریز شخص ثالث (تومان)"
                    isPrepaymentMode -> "مبلغ پیش‌پرداخت واریزی (تومان)"
                    else -> "مبلغ واریزی به حساب (تومان)"
                }
                CompactInvoiceInputField(
                    value = if (isSingleAutoFullMode) "" else entry.amount,
                    onValueChange = { newVal ->
                        val formatted = SalesPaymentEntryFormatter.formatDigitsInput(newVal)
                        onEntriesChange(entries.mapIndexed { i, item ->
                            if (i == index) item.copy(amount = formatted) else item
                        })
                    },
                    hint = hint,
                    icon = Icons.Default.AccountBalance,
                    iconTint = if (isRowThirdParty) Color(0xFFD97706) else CyanAccent,
                    keyboardType = KeyboardType.Number,
                    textDirectionLtr = true,
                    highlightOnFocus = true,
                    enabled = !isSingleAutoFullMode,
                    modifier = Modifier.fillMaxWidth()
                )

                if (showDatePicker) {
                    PersianDateSpinnerRow(
                        selectedDate = entry.depositDate,
                        onDateChange = { newDate ->
                            onEntriesChange(entries.mapIndexed { i, item ->
                                if (i == index) item.copy(depositDate = newDate) else item
                            })
                        },
                        label = "تاریخ واریز به حساب:"
                    )
                }

                CompactInvoiceInputField(
                    value = entry.trackingCode,
                    onValueChange = { newVal ->
                        onEntriesChange(entries.mapIndexed { i, item ->
                            if (i == index) item.copy(trackingCode = newVal) else item
                        })
                    },
                    hint = "کد پیگیری تراکنش بانکی (اختیاری)",
                    icon = Icons.Default.ReceiptLong,
                    iconTint = GoldLight,
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // دکمه افزودن واریز جدید +
        Button(
            onClick = {
                val nextBank = bankAccounts.getOrNull(entries.size) ?: bankAccounts.firstOrNull()
                onEntriesChange(
                    entries + SalesDepositPaymentEntry(
                        selectedBankAccount = nextBank,
                        isThirdParty = forceThirdParty
                    )
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .testTag(addButtonTestTag),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (forceThirdParty) {
                    Color(0xFFF59E0B).copy(alpha = if (colors.isDark) 0.22f else 0.16f)
                } else {
                    if (colors.isDark) Color(0xFF0284C7).copy(alpha = 0.22f) else Color(0xFFE0F2FE)
                },
                contentColor = if (forceThirdParty) Color(0xFFD97706) else if (colors.isDark) CyanAccent else Color(0xFF0284C7)
            )
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(addButtonLabel, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}
