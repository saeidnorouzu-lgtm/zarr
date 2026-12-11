package com.example.ui.components

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.CustomerEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.CustomerBankAccount
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.RefundPaymentSource
import com.example.data.model.RefundReceipt
import com.example.data.preferences.SellerBankAccount
import com.example.data.preferences.SellerProfilePreferences
import com.example.ui.screens.CompactInvoiceInputField
import com.example.ui.theme.*

/**
 * مدل موقت قلم مبدا پرداخت عودت وجه در رابط کاربری
 */
data class RefundPaymentSourceItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val sourceType: String = "STORE_ACCOUNT", // "STORE_ACCOUNT" یا "THIRD_PARTY"
    val selectedStoreBank: SellerBankAccount? = null,
    val destinationType: String = "CARD", // "CARD", "ACCOUNT", "SHABA", "CASH"
    val amount: String = "",
    val thirdPartyPayerName: String = "",
    val thirdPartyDate: String = "",
    val targetCustomerAccount: String = "",
    val trackingCode: String = "",
    val paymentDate: String = ""
)

enum class ReturnDispositionScenario {
    REGISTER_STORE_CREDIT, // ۱. ثبت اعتبار خرید در پرونده مشتری (با حفظ مشخصات کامل ردیف مرجوعی)
    REFUND_MONEY           // ۲. استرداد و عودت وجه به مشتری
}

/**
 * دیالوگ جامع ابطال فاکتور، انتخاب اقلام مرجوعی با چک‌باکس، و تعیین تکلیف (۲ مسیر: ثبت اعتبار خرید یا عودت وجه)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InvoiceReturnAndRefundDialog(
    invoice: SalesInvoiceEntity,
    allCustomers: List<CustomerEntity> = emptyList(),
    onDismiss: () -> Unit,
    onSaveCustomerBankAccount: ((CustomerBankAccount) -> Unit)? = null,
    onConfirm: (
        returnedItems: List<InvoiceGoldItem>,
        voidReason: String,
        scenario: ReturnDispositionScenario,
        refundReceipt: RefundReceipt?,
        creditNotes: String
    ) -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val storeBankAccounts = remember { SellerProfilePreferences.getBankAccounts(context) }

    // استخراج اقلام طلا از فاکتور (در صورت چند قلمی بودن یا تک قلمی)
    val parsedItems = remember(invoice) {
        val list = InvoiceGoldItem.listFromJson(invoice.itemsJson)
        val parsedFallbackType = try {
            GoldType.valueOf(invoice.goldType)
        } catch (_: Exception) {
            GoldType.GOLD_18K
        }
        val rawList = if (list.isNotEmpty()) {
            list
        } else {
            listOf(
                InvoiceGoldItem(
                    id = invoice.invoiceNumber,
                    rowIndex = 0,
                    title = invoice.itemTitle,
                    barcode = "BAR-${invoice.invoiceNumber}",
                    goldType = parsedFallbackType,
                    carat = invoice.carat,
                    grossWeight = invoice.grossWeight,
                    stoneDeduction = invoice.stoneDeductionWeight,
                    netWeight = invoice.netGoldWeight,
                    pricePerGram = invoice.pricePerGram,
                    mesghalPrice = invoice.mesghalPrice,
                    wagePercent = invoice.wagePercent,
                    wageAmount = invoice.wageAmount,
                    profitPercent = invoice.profitPercent,
                    profitAmount = invoice.profitAmount,
                    taxPercent = invoice.taxPercent,
                    taxAmount = invoice.taxAmount,
                    accessoriesPrice = invoice.accessoriesPrice,
                    discountAmount = invoice.discountAmount,
                    finalPrice = invoice.finalPrice,
                    count = 1
                )
            )
        }
        rawList.mapIndexed { idx, itm ->
            val uniqueId = if (itm.id.isNotBlank() && rawList.count { it.id == itm.id } == 1) {
                itm.id
            } else {
                "${itm.id.ifBlank { "row" }}_idx_$idx"
            }
            itm.copy(
                rowIndex = idx,
                id = uniqueId
            )
        }
    }

    // انتخاب اقلام مرجوعی با چک‌باکس (پیش‌فرض: همه اقلام انتخاب شده‌اند)
    val selectedItemIds = remember { mutableStateListOf<String>().apply { addAll(parsedItems.map { it.id }) } }
    val selectedSerialsMap = remember(parsedItems) {
        mutableStateMapOf<String, List<String>>().apply {
            parsedItems.forEach { put(it.id, it.resolvedSerialList()) }
        }
    }

    var voidReason by remember { mutableStateOf("معیوب بودن طلا") }
    var selectedScenario by remember { mutableStateOf(ReturnDispositionScenario.REGISTER_STORE_CREDIT) }
    var creditNotes by remember { mutableStateOf("") }

    // فیلدهای استرداد وجه
    val selectedReturnedItems = parsedItems.filter { it.id in selectedItemIds }.map { item ->
        val allSerials = item.resolvedSerialList()
        if (allSerials.size > 1) {
            val chosen = selectedSerialsMap[item.id]?.takeIf { it.isNotEmpty() } ?: allSerials
            InvoiceGoldItem.buildPartialSerialReturnItem(item, chosen)
        } else {
            item
        }
    }
    val isUnsettledInvoice = !invoice.isSettled && (invoice.finalPrice - invoice.paidAmount) > 0L
    val effectivePaidOnInvoice = if (invoice.isSettled) {
        invoice.finalPrice
    } else {
        invoice.paidAmount.coerceIn(0L, invoice.finalPrice)
    }
    val totalOriginalUnits = parsedItems.sumOf { it.count.coerceAtLeast(1) }
    val totalSelectedUnits = selectedReturnedItems.sumOf { it.count.coerceAtLeast(1) }
    val isAllSelectedForReturn = selectedReturnedItems.size == parsedItems.size && totalSelectedUnits >= totalOriginalUnits
    val remainingItemsPrice = remember(parsedItems, selectedReturnedItems, isAllSelectedForReturn) {
        if (isAllSelectedForReturn) {
            0L
        } else {
            val rem = InvoiceGoldItem.computeRemainingItemsAfterReturn(parsedItems, selectedReturnedItems)
            if (rem.isEmpty()) 0L else rem.sumOf { it.finalPrice }
        }
    }
    val rawReturnedAmount = remember(selectedReturnedItems, isAllSelectedForReturn, remainingItemsPrice, invoice.finalPrice) {
        if (isAllSelectedForReturn || remainingItemsPrice <= 0L) {
            invoice.finalPrice
        } else {
            (invoice.finalPrice - remainingItemsPrice).coerceAtLeast(0L).let { diff ->
                if (diff > 0L) diff else selectedReturnedItems.sumOf { it.finalPrice }
            }
        }
    }
    val isDebtOffsetOnly = isUnsettledInvoice && effectivePaidOnInvoice <= remainingItemsPrice
    val calculatedRefundAmount = remember(
        isUnsettledInvoice,
        effectivePaidOnInvoice,
        remainingItemsPrice,
        rawReturnedAmount
    ) {
        if (isUnsettledInvoice) {
            (effectivePaidOnInvoice - remainingItemsPrice).coerceAtLeast(0L)
        } else {
            rawReturnedAmount
        }
    }
    val debtOffsetAmount = remember(isUnsettledInvoice, rawReturnedAmount, calculatedRefundAmount) {
        if (isUnsettledInvoice) {
            (rawReturnedAmount - calculatedRefundAmount).coerceAtLeast(0L)
        } else {
            0L
        }
    }
    val replacementRemainingDebt = remember(isUnsettledInvoice, remainingItemsPrice, effectivePaidOnInvoice) {
        if (isUnsettledInvoice) {
            (remainingItemsPrice - effectivePaidOnInvoice).coerceAtLeast(0L)
        } else {
            0L
        }
    }

    val matchingCustomer = remember(invoice, allCustomers) {
        allCustomers.firstOrNull { cust ->
            com.example.data.util.CustomerCreditCalculator.invoiceBelongsToCustomer(invoice, cust)
        }
    }

    val customerSavedAccounts = remember(matchingCustomer) {
        if (matchingCustomer != null) {
            CustomerBankAccount.parseList(matchingCustomer.bankAccountsJson)
        } else {
            emptyList()
        }
    }

    // مشخصات حساب خریدار
    var isCustomerAccountsExpanded by remember { mutableStateOf(false) }
    var selectedCustomerAccountPresetId by remember { mutableStateOf<String?>(null) }
    var customerCardNumber by remember { mutableStateOf("") }
    var customerAccountNumber by remember { mutableStateOf("") }
    var customerShebaNumber by remember { mutableStateOf("") }
    var customerBankName by remember { mutableStateOf("") }
    var customerAccountOwnerName by remember { mutableStateOf(invoice.customerName) }
    var trackingCode by remember { mutableStateOf("") }

    // مبداهای پرداخت عودت وجه به مشتری (همانند فاکتور رسمی خرید)
    var paymentSources by remember(calculatedRefundAmount) {
        val defaultBank = storeBankAccounts.firstOrNull()
        val initialAmt = if (calculatedRefundAmount > 0L) calculatedRefundAmount.toString() else ""
        mutableStateOf(
            listOf(
                RefundPaymentSourceItem(
                    id = java.util.UUID.randomUUID().toString(),
                    sourceType = "STORE_ACCOUNT",
                    selectedStoreBank = defaultBank,
                    destinationType = "CARD",
                    amount = initialAmt,
                    targetCustomerAccount = ""
                )
            )
        )
    }

    // پیش‌فرض شماره حساب یا کارت از اولین حساب ذخیره‌شده مشتری در صورت وجود
    LaunchedEffect(customerSavedAccounts) {
        if (customerSavedAccounts.isNotEmpty() && customerCardNumber.isBlank() && customerAccountNumber.isBlank()) {
            val first = customerSavedAccounts.first()
            customerCardNumber = first.cardNumber
            customerAccountNumber = first.accountNumber
            customerShebaNumber = first.shabaNumber
            customerBankName = first.bankName
            customerAccountOwnerName = first.ownerName.ifBlank { invoice.customerName }
            selectedCustomerAccountPresetId = first.id
        }
    }

    val quickReasons = listOf(
        "معیوب بودن طلا",
        "مغایرت عیار یا مدل",
        "عدم تطابق سایز",
        "انصراف خریدار",
        "نقص فنی قفل یا پایه"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.90f)
                .navigationBarsPadding()
                .clip(RoundedCornerShape(22.dp))
                .background(if (colors.isDark) Color(0xFF0F1E2A) else Color.White)
                .border(1.2.dp, colors.cardBorder, RoundedCornerShape(22.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // هدر دیالوگ
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "ابطال و مرجوعی فاکتور",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFEF4444)
                            )
                            Icon(
                                imageVector = Icons.Default.CancelPresentation,
                                contentDescription = null,
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = "فاکتور شماره ${PersianFormatters.toPersianDigits(invoice.invoiceNumber)} • مشتری: ${invoice.customerName}",
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                    }
                }

                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f))

                // بدنه اسکرول‌شونده دیالوگ
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {

                // پیام راهنما
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFEF4444).copy(alpha = 0.08f))
                        .border(0.8.dp, Color(0xFFEF4444).copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "با تأیید این فرآیند، کل فاکتور فعلی طبق قانون باطل می‌شود. اقلام تیک‌خورده به عنوان مرجوعی به انبار منتقل می‌شوند و برای اقلام باقی‌مانده فاکتور تمیز جدید صادر می‌گردد.",
                            fontSize = 11.5.sp,
                            color = colors.textPrimary,
                            lineHeight = 18.sp
                        )
                    }
                }

                // گام ۱: انتخاب اقلام مرجوعی با چک‌باکس
                Text(
                    text = "۱. انتخاب اقلام طلا برای مرجوعی (با چک‌باکس):",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    parsedItems.forEachIndexed { index, item ->
                        val isChecked = item.id in selectedItemIds
                        val itemSerials = item.resolvedSerialList()
                        val chosenSerials = if (itemSerials.size > 1) {
                            selectedSerialsMap[item.id]?.takeIf { it.isNotEmpty() } ?: itemSerials
                        } else itemSerials
                        val effectiveReturnPreview = if (isChecked && itemSerials.size > 1) {
                            InvoiceGoldItem.buildPartialSerialReturnItem(item, chosenSerials)
                        } else item
                        val barcodeDisplay = if (itemSerials.isNotEmpty()) {
                            itemSerials.joinToString("، ")
                        } else {
                            item.barcode.ifBlank { "RET-${invoice.invoiceNumber}-${index + 1}" }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isChecked) Color(0xFFEF4444).copy(alpha = 0.08f) else colors.cardBackground)
                                .border(
                                    width = if (isChecked) 1.2.dp else 0.8.dp,
                                    color = if (isChecked) Color(0xFFEF4444).copy(alpha = 0.5f) else colors.cardBorder,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    if (isChecked) {
                                        if (selectedItemIds.size > 1) {
                                            selectedItemIds.remove(item.id)
                                        }
                                    } else {
                                        selectedItemIds.add(item.id)
                                        if (itemSerials.size > 1 && selectedSerialsMap[item.id].isNullOrEmpty()) {
                                            selectedSerialsMap[item.id] = itemSerials
                                        }
                                    }
                                }
                                .padding(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            if (checked) {
                                                selectedItemIds.add(item.id)
                                                if (itemSerials.size > 1 && selectedSerialsMap[item.id].isNullOrEmpty()) {
                                                    selectedSerialsMap[item.id] = itemSerials
                                                }
                                            } else {
                                                if (selectedItemIds.size > 1) {
                                                    selectedItemIds.remove(item.id)
                                                }
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = Color(0xFFEF4444),
                                            checkmarkColor = Color.White
                                        )
                                    )

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.End
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = if (isChecked) Color(0xFFEF4444).copy(alpha = 0.15f) else colors.cardBorder.copy(alpha = 0.5f)
                                            ) {
                                                Text(
                                                    text = if (isChecked) {
                                                        if (itemSerials.size > 1 && chosenSerials.size < itemSerials.size) {
                                                            "مرجوعی جزئی (${PersianFormatters.toPersianDigits(chosenSerials.size.toString())} از ${PersianFormatters.toPersianDigits(itemSerials.size.toString())})"
                                                        } else "مرجوع می‌شود"
                                                    } else "نزد خریدار می‌ماند",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isChecked) Color(0xFFEF4444) else colors.textSecondary,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                                )
                                            }
                                            Text(
                                                text = "ردیف ${PersianFormatters.toPersianDigits((index + 1).toString())}: ${item.title}",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isChecked) Color(0xFFEF4444) else colors.textPrimary
                                            )
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (itemSerials.size > 1) "سریال‌ها: ${PersianFormatters.toPersianDigits(barcodeDisplay)}"
                                                else "کد بارکد: ${PersianFormatters.toPersianDigits(barcodeDisplay)}",
                                                fontSize = 11.sp,
                                                color = colors.textSecondary
                                            )
                                            if (!item.isStandardCoinItem()) {
                                                Text(
                                                    text = "• وزن: ${PersianFormatters.formatWeight(effectiveReturnPreview.netWeight)} گرم",
                                                    fontSize = 11.sp,
                                                    color = GoldPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            Text(
                                                text = "• تعداد: ${PersianFormatters.toPersianDigits(effectiveReturnPreview.count.toString())}",
                                                fontSize = 11.sp,
                                                color = colors.textSecondary
                                            )
                                        }
                                        Text(
                                            text = "مبلغ: ${PersianFormatters.formatCurrency(effectiveReturnPreview.finalPrice)} تومان",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isChecked) Color(0xFFEF4444) else colors.textSecondary
                                        )
                                    }
                                }

                                if (isChecked && itemSerials.size > 1) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.cardElevated.copy(alpha = 0.7f))
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        horizontalAlignment = Alignment.End
                                    ) {
                                        Text(
                                            text = "انتخاب سریال‌های مرجوعی از این ردیف (ضربه بزنید):",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textSecondary
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            itemSerials.forEach { ser ->
                                                val isSerSelected = ser in chosenSerials
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(
                                                            if (isSerSelected) Color(0xFFEF4444).copy(alpha = 0.16f)
                                                            else colors.cardBackground
                                                        )
                                                        .border(
                                                            width = 1.dp,
                                                            color = if (isSerSelected) Color(0xFFEF4444) else colors.cardBorder,
                                                            shape = RoundedCornerShape(6.dp)
                                                        )
                                                        .clickable {
                                                            val currentSel = (selectedSerialsMap[item.id] ?: itemSerials).toMutableList()
                                                            if (isSerSelected) {
                                                                if (currentSel.size > 1) {
                                                                    currentSel.remove(ser)
                                                                    selectedSerialsMap[item.id] = currentSel
                                                                } else {
                                                                    Toast.makeText(
                                                                        context,
                                                                        "حداقل یک سریال برای مرجوعی این ردیف باید انتخاب باشد (یا کل تیک ردیف را بردارید).",
                                                                        Toast.LENGTH_SHORT
                                                                    ).show()
                                                                }
                                                            } else {
                                                                currentSel.add(ser)
                                                                selectedSerialsMap[item.id] = itemSerials.filter { it in currentSel }
                                                            }
                                                        }
                                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = if (isSerSelected) "✓ $ser" else ser,
                                                        fontSize = 11.sp,
                                                        fontWeight = if (isSerSelected) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (isSerSelected) Color(0xFFEF4444) else colors.textSecondary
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

                // نوار خلاصه اقلام انتخابی
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (colors.isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ارزش اقلام مرجوعی: ${PersianFormatters.formatCurrency(rawReturnedAmount)} تومان",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFEF4444)
                    )
                    Text(
                        text = "${PersianFormatters.toPersianDigits(selectedItemIds.size.toString())} قلم از ${PersianFormatters.toPersianDigits(parsedItems.size.toString())} قلم انتخاب شد",
                        fontSize = 11.5.sp,
                        color = colors.textSecondary
                    )
                }

                if (isUnsettledInvoice) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFF59E0B).copy(alpha = 0.10f))
                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "محاسبه تسویه فاکتور بدهکار / اقساطی:",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }
                        Text(
                            text = "مبلغ کل فاکتور: ${PersianFormatters.formatCurrency(invoice.finalPrice)} ت • پرداخت‌شده قبلی: ${PersianFormatters.formatCurrency(effectivePaidOnInvoice)} ت",
                            fontSize = 11.sp,
                            color = colors.textSecondary
                        )
                        if (remainingItemsPrice > 0L) {
                            Text(
                                text = "مبلغ اقلام باقی‌مانده (فاکتور جایگزین): ${PersianFormatters.formatCurrency(remainingItemsPrice)} تومان",
                                fontSize = 11.sp,
                                color = colors.textSecondary
                            )
                        }
                        if (debtOffsetAmount > 0L) {
                            Text(
                                text = "تهاتر با بدهی فاکتور: ${PersianFormatters.formatCurrency(debtOffsetAmount)} تومان",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFF59E0B)
                            )
                        }
                        if (isDebtOffsetOnly) {
                            Text(
                                text = "چون پرداختی مشتری (${PersianFormatters.formatCurrency(effectivePaidOnInvoice)} ت) کمتر یا مساوی اقلام باقی‌مانده است، وجه یا اعتبار مازادی ایجاد نمی‌شود و مانده بدهی فاکتور جایگزین به ${PersianFormatters.formatCurrency(replacementRemainingDebt)} تومان کاهش می‌یابد.",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFEF4444),
                                lineHeight = 17.sp
                            )
                        } else {
                            Text(
                                text = if (remainingItemsPrice > 0L) {
                                    "ابتدا ${PersianFormatters.formatCurrency(remainingItemsPrice)} ت صرف تسویه کامل فاکتور جایگزین می‌شود (مانده بدهی = ۰) و مازاد خالص قابل عودت یا اعتبار ثابت تومانی برابر ${PersianFormatters.formatCurrency(calculatedRefundAmount)} تومان است."
                                } else {
                                    "حداکثر مبلغ قابل عودت یا ثبت اعتبار ثابت تومانی (معادل پرداختی واقعی مشتری): ${PersianFormatters.formatCurrency(calculatedRefundAmount)} تومان"
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF10B981),
                                lineHeight = 17.sp
                            )
                        }
                    }
                }

                // گام ۲: علت ابطال و مرجوعی
                Text(
                    text = "۲. علت ابطال و مرجوعی:",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickReasons.take(3).forEach { r ->
                        val isSelected = voidReason == r
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) Color(0xFFEF4444).copy(alpha = 0.15f) else colors.cardBackground)
                                .border(
                                    0.8.dp,
                                    if (isSelected) Color(0xFFEF4444) else colors.cardBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { voidReason = r }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = r,
                                fontSize = 10.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) Color(0xFFEF4444) else colors.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = voidReason,
                    onValueChange = { voidReason = it },
                    label = { Text("شرح کامل علت مرجوعی") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFFEF4444),
                        unfocusedBorderColor = colors.cardBorder
                    ),
                    singleLine = true
                )

                // گام ۳: تعیین تکلیف مرجوعی
                Text(
                    text = if (isDebtOffsetOnly) "۳. وضعیت تسویه و تهاتر بدهی:" else "۳. نحوه تعیین تکلیف (انتخاب مسیر):",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )

                if (isDebtOffsetOnly) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF10B981).copy(alpha = 0.10f))
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "تهاتر مستقیم با مانده بدهی فاکتور",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF10B981)
                            )
                            Text(
                                text = "با تأیید، اقلام انتخاب‌شده به انبار مرجوعی منتقل شده و کل مبلغ مرجوعی از بدهی فاکتور کسر می‌شود. مانده بدهی جدید: ${PersianFormatters.formatCurrency(replacementRemainingDebt)} تومان.",
                                fontSize = 11.5.sp,
                                color = colors.textPrimary,
                                lineHeight = 18.sp
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScenarioOptionCard(
                            title = if (isUnsettledInvoice) "ثبت اعتبار ثابت تومانی در پرونده مشتری" else "ثبت اعتبار خرید در پرونده مشتری",
                            description = if (isUnsettledInvoice) {
                                "ابطال فاکتور، تسویه کامل فاکتور جایگزین و ثبت مازاد خالص (${PersianFormatters.formatCurrency(calculatedRefundAmount)} تومان) به عنوان اعتبار ثابت تومانی (بدون اعتبار طلایی)"
                            } else {
                                "ابطال فاکتور، انتقال اقلام به انبار مرجوعی و حفظ مشخصات کامل طلا (وزن، اجرت، سود، ارزش افزوده و متعلقات) جهت تسویه با نرخ روز در خرید بعدی"
                            },
                            icon = Icons.Default.CardGiftcard,
                            isSelected = selectedScenario == ReturnDispositionScenario.REGISTER_STORE_CREDIT,
                            color = GoldPrimary,
                            modifier = Modifier.testTag("scenario_store_credit"),
                            onClick = { selectedScenario = ReturnDispositionScenario.REGISTER_STORE_CREDIT }
                        )

                        ScenarioOptionCard(
                            title = "استرداد و عودت وجه به مشتری",
                            description = if (isUnsettledInvoice) {
                                "ابطال فاکتور، تسویه فاکتور جایگزین و استرداد مازاد واقعی پرداختی مشتری (${PersianFormatters.formatCurrency(calculatedRefundAmount)} تومان)"
                            } else {
                                "ابطال فاکتور، انتقال به انبار مرجوعی، صدور رسید واریز وجه و فاکتور مجزا برای اقلام باقی‌مانده"
                            },
                            icon = Icons.Default.PriceCheck,
                            isSelected = selectedScenario == ReturnDispositionScenario.REFUND_MONEY,
                            color = Color(0xFF10B981),
                            modifier = Modifier.testTag("scenario_refund_money"),
                            onClick = { selectedScenario = ReturnDispositionScenario.REFUND_MONEY }
                        )
                    }
                }

                // ---------------------------------------------------------------------------------------------------------
                // بخش جزئیات مسیر ۱: ثبت اعتبار خرید در پرونده مشتری
                // ---------------------------------------------------------------------------------------------------------
                if (!isDebtOffsetOnly && selectedScenario == ReturnDispositionScenario.REGISTER_STORE_CREDIT) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.cardBackground)
                            .border(1.dp, GoldPrimary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = GoldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isUnsettledInvoice) {
                                    "اعتبار ثابت تومانی ثبت‌شده در پرونده مشتری:"
                                } else {
                                    "مشخصات اعتبار خرید محفوظ در پرونده مشتری:"
                                },
                                color = colors.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (isUnsettledInvoice) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(GoldPrimary.copy(alpha = 0.12f))
                                    .border(0.8.dp, GoldPrimary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "مبلغ اعتبار ثابت تومانی: ${PersianFormatters.formatCurrency(calculatedRefundAmount)} تومان",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = GoldPrimary
                                )
                                Text(
                                    text = "برای فاکتورهای تسویه‌نشده اعتبار طلایی (نرخ روز) وجود ندارد و فقط مازاد واقعی پرداختی به صورت اعتبار ثابت تومانی ثبت می‌شود.",
                                    fontSize = 11.sp,
                                    color = colors.textSecondary,
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        if (invoice.customerPhone.isBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFF59E0B).copy(alpha = 0.14f))
                                    .border(0.8.dp, Color(0xFFF59E0B).copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(16.dp))
                                Text(
                                    text = "این فاکتور شماره تماس ندارد؛ اعتبار خرید بر اساس نام مشتری («${invoice.customerName}») ثبت می‌شود.",
                                    fontSize = 11.sp,
                                    color = colors.textPrimary
                                )
                            }
                        }

                        selectedReturnedItems.forEachIndexed { idx, item ->
                            val netW = if (item.netWeight > 0.0) item.netWeight else (item.grossWeight - item.stoneDeduction).coerceAtLeast(0.0)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.cardElevated)
                                    .border(0.8.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${PersianFormatters.formatCurrency(item.finalPrice)} تومان",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = GoldPrimary
                                    )
                                    Text(
                                        text = "${PersianFormatters.toPersianDigits((idx + 1).toString())}. ${item.title} (${item.goldType.title})",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }
                                Text(
                                    text = "عیار: ${PersianFormatters.toPersianDigits(item.carat.toString())} • وزن ناخالص: ${PersianFormatters.formatWeight(item.grossWeight)} گرم • کسر سنگ: ${PersianFormatters.formatWeight(item.stoneDeduction)} گرم • وزن خالص: ${PersianFormatters.formatWeight(netW)} گرم",
                                    fontSize = 10.5.sp,
                                    color = colors.textSecondary
                                )
                                Text(
                                    text = "اجرت: ${PersianFormatters.toPersianDigits(item.wagePercent.toString())}٪ • سود فروشگاه: ${PersianFormatters.toPersianDigits(item.profitPercent.toString())}٪ • ارزش افزوده: ${PersianFormatters.toPersianDigits(item.taxPercent.toString())}٪ • متعلقات: ${PersianFormatters.formatCurrency(item.accessoriesPrice)} ت",
                                    fontSize = 10.5.sp,
                                    color = colors.textSecondary
                                )
                            }
                        }

                        OutlinedTextField(
                            value = creditNotes,
                            onValueChange = { creditNotes = it },
                            label = { Text("توضیحات و توافقات اعتبار خرید (اختیاری)") },
                            placeholder = { Text("مثال: اعتبار خرید جهت تعویض با نرخ روز هنگام مراجعه بعدی مشتری") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("credit_notes_input"),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = GoldPrimary,
                                unfocusedBorderColor = colors.cardBorder
                            ),
                            maxLines = 3
                        )
                    }
                }

                // ---------------------------------------------------------------------------------------------------------
                // بخش جزئیات مسیر ۲: مشخصات واریز و عودت وجه به خریدار (دقیقاً مشابه صدور فاکتور رسمی خرید طلا)
                // ---------------------------------------------------------------------------------------------------------
                if (!isDebtOffsetOnly && selectedScenario == ReturnDispositionScenario.REFUND_MONEY) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.cardBackground)
                            .border(1.dp, EmeraldGlow.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // ۱. نمایش عدد تسویه و عودت وجه در زیر لیبل
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalance,
                                    contentDescription = null,
                                    tint = EmeraldGlow,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "تسویه و عودت وجه فاکتور به خریدار:",
                                    color = colors.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "${PersianFormatters.formatCurrency(calculatedRefundAmount)} تومان",
                                color = EmeraldGlow,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(start = 24.dp)
                            )
                        }

                        // کادر ۱: اطلاعات نام - کارت و حساب و شبای خریدار (با امکان ثبت چند حساب و ذخیره در سابقه)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.cardElevated)
                                .border(1.dp, if (colors.isDark && colors.isGlass) colors.cardBorder else Color(0xFF0284C7).copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // هدر قابل کلیک برای باز و بسته کردن (Minimize / Expand)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        isCustomerAccountsExpanded = !isCustomerAccountsExpanded
                                    }
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = CyanAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "اطلاعات نام - کارت و حساب خریدار:",
                                            color = colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Start
                                        )
                                        val summaryText = when {
                                            customerCardNumber.isNotBlank() -> "${customerBankName.ifBlank { "بانک" }} - کارت: ${customerCardNumber.take(4)}...${customerCardNumber.takeLast(4)}"
                                            customerAccountNumber.isNotBlank() -> "${customerBankName.ifBlank { "بانک" }} - حساب: $customerAccountNumber"
                                            customerShebaNumber.isNotBlank() -> "${customerBankName.ifBlank { "بانک" }} - شبا: $customerShebaNumber"
                                            customerSavedAccounts.isNotEmpty() -> "دارای ${PersianFormatters.toPersianDigits(customerSavedAccounts.size.toString())} حساب در سابقه"
                                            else -> "جهت مشاهده یا ثبت اطلاعات بانکی خریدار کلیک کنید"
                                        }
                                        Text(
                                            text = summaryText,
                                            color = if (customerCardNumber.isNotBlank() || customerAccountNumber.isNotBlank()) CyanAccent else colors.textSecondary,
                                            fontSize = 10.5.sp,
                                            textAlign = TextAlign.Start,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (customerSavedAccounts.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(CyanAccent.copy(alpha = 0.15f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "${PersianFormatters.toPersianDigits(customerSavedAccounts.size.toString())} حساب",
                                                color = CyanAccent,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = if (isCustomerAccountsExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = if (isCustomerAccountsExpanded) "بستن" else "باز کردن",
                                        tint = CyanAccent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            if (isCustomerAccountsExpanded) {
                                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.8.dp)

                                // چیپ‌های حساب‌های ذخیره‌شده مشتری
                                if (customerSavedAccounts.isNotEmpty()) {
                                    Text(
                                        text = "انتخاب از حساب‌های ذخیره‌شده در سابقه مشتری:",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        items(customerSavedAccounts) { acc ->
                                            val isSelected = selectedCustomerAccountPresetId == acc.id ||
                                                    ((acc.cardNumber.isNotBlank() && acc.cardNumber == customerCardNumber) ||
                                                    (acc.accountNumber.isNotBlank() && acc.accountNumber == customerAccountNumber))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (isSelected) Color(0xFF0284C7).copy(alpha = 0.2f) else colors.inputBackground)
                                                    .border(1.dp, if (isSelected) CyanAccent else colors.cardBorder, RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        focusManager.clearFocus()
                                                        keyboardController?.hide()
                                                        selectedCustomerAccountPresetId = acc.id
                                                        customerCardNumber = acc.cardNumber
                                                        customerAccountNumber = acc.accountNumber
                                                        customerShebaNumber = acc.shabaNumber
                                                        customerBankName = acc.bankName
                                                        customerAccountOwnerName = acc.ownerName
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(
                                                        text = acc.bankName.ifBlank { "حساب خریدار" },
                                                        color = if (isSelected) CyanAccent else colors.textPrimary,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    if (acc.cardNumber.isNotBlank()) {
                                                        Text(
                                                            text = PersianFormatters.toPersianDigits(acc.cardNumber),
                                                            color = colors.textSecondary,
                                                            fontSize = 10.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // فیلدهای ورود اطلاعات حساب (شماره حساب و نام بانک در کنار هم)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CompactInvoiceInputField(
                                        value = customerAccountNumber,
                                        onValueChange = { customerAccountNumber = it },
                                        hint = "شماره حساب",
                                        icon = Icons.Default.Tag,
                                        iconTint = GoldLight,
                                        keyboardType = KeyboardType.Number,
                                        textDirectionLtr = true,
                                        visualTransformation = AccountNumberVisualTransformation("-"),
                                        modifier = Modifier.weight(1f)
                                    )
                                    CompactInvoiceInputField(
                                        value = customerBankName,
                                        onValueChange = { customerBankName = it },
                                        hint = "نام بانک",
                                        icon = Icons.Default.AccountBalance,
                                        iconTint = GoldLight,
                                        keyboardType = KeyboardType.Text,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                // شماره کارت (۱۶ رقم با ۴ تایی '-')
                                CompactInvoiceInputField(
                                    value = customerCardNumber,
                                    onValueChange = { customerCardNumber = it },
                                    hint = "شماره کارت خریدار (۱۶ رقمی)",
                                    icon = Icons.Default.CreditCard,
                                    iconTint = CyanAccent,
                                    keyboardType = KeyboardType.Number,
                                    textDirectionLtr = true,
                                    visualTransformation = CardNumberVisualTransformation("-"),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // شماره شبا
                                CompactInvoiceInputField(
                                    value = customerShebaNumber,
                                    onValueChange = { customerShebaNumber = it },
                                    hint = "شماره شبا (IR...)",
                                    icon = Icons.Default.AccountBalanceWallet,
                                    iconTint = EmeraldGlow,
                                    keyboardType = KeyboardType.Text,
                                    textDirectionLtr = true,
                                    visualTransformation = ShabaNumberVisualTransformation("-"),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // دکمه‌های عملیاتی: «حساب جدید / پاک کردن» و «ذخیره در سابقه مشتری»
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            customerCardNumber = ""
                                            customerAccountNumber = ""
                                            customerShebaNumber = ""
                                            customerBankName = ""
                                            customerAccountOwnerName = ""
                                            selectedCustomerAccountPresetId = null
                                            Toast.makeText(context, "اطلاعات حساب پاک شد؛ می‌توانید حساب جدید وارد نمایید", Toast.LENGTH_SHORT).show()
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textSecondary),
                                        border = BorderStroke(1.dp, colors.cardBorder),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp), tint = colors.textSecondary)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("حساب جدید / پاک کردن", fontSize = 11.sp)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            if (customerCardNumber.isNotBlank() || customerAccountNumber.isNotBlank() || customerShebaNumber.isNotBlank()) {
                                                val newAcc = CustomerBankAccount(
                                                    id = selectedCustomerAccountPresetId ?: java.util.UUID.randomUUID().toString(),
                                                    bankName = customerBankName,
                                                    cardNumber = customerCardNumber,
                                                    accountNumber = customerAccountNumber,
                                                    shabaNumber = customerShebaNumber,
                                                    ownerName = customerAccountOwnerName.ifBlank { invoice.customerName }
                                                )
                                                onSaveCustomerBankAccount?.invoke(newAcc)
                                                selectedCustomerAccountPresetId = newAcc.id
                                                Toast.makeText(context, "اطلاعات حساب در سابقه مشتری ذخیره شد", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(context, "لطفاً حداقل شماره کارت یا حساب را وارد کنید", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanAccent),
                                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(15.dp), tint = CyanAccent)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (selectedCustomerAccountPresetId != null) "بروزرسانی در سابقه" else "ذخیره در سابقه مشتری",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        // کادر ۲: مبدا مبالغ واریزی / عودت وجه به مشتری (مدیریت چند مبدا پرداخت فروشگاه و شخص ثالث)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.cardElevated)
                                .border(1.dp, if (colors.isDark) Color(0xFF059669).copy(alpha = 0.35f) else Color(0xFF059669).copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.AccountBalance, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(18.dp))
                                Text(
                                    text = "مبدا مبالغ واریزی / عودت وجه به مشتری:",
                                    color = colors.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            paymentSources.forEachIndexed { index, source ->
                                var isStoreBankDropdownOpen by remember { mutableStateOf(false) }
                                var isCustomerAccountDropdownOpen by remember { mutableStateOf(false) }

                                if (index > 0) {
                                    HorizontalDivider(
                                        color = GoldLight.copy(alpha = 0.5f),
                                        thickness = 1.dp,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.inputBackground)
                                        .border(1.dp, if (colors.isDark && colors.isGlass) colors.cardBorder else if (colors.isDark) Color(0xFF334155) else Color(0xFFCBD5E1), RoundedCornerShape(10.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // سطر انتخاب نوع مبدا (حساب فروشگاه یا شخص ثالث) و دکمه حذف
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val isStore = source.sourceType == "STORE_ACCOUNT"
                                        val storeThemeColor = Color(0xFF059669)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isStore) storeThemeColor.copy(alpha = if (colors.isDark) 0.22f else 0.14f) else colors.cardElevated)
                                                .border(1.dp, if (isStore) storeThemeColor else colors.cardBorder, RoundedCornerShape(8.dp))
                                                .clickable {
                                                    paymentSources = paymentSources.mapIndexed { i, s ->
                                                        if (i == index) s.copy(sourceType = "STORE_ACCOUNT") else s
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "حساب فروشگاه",
                                                fontSize = 11.sp,
                                                fontWeight = if (isStore) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isStore) (if (colors.isDark) Color(0xFF34D399) else Color(0xFF065F46)) else colors.textPrimary
                                            )
                                        }

                                        val isThird = source.sourceType == "THIRD_PARTY"
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isThird) CyanAccent.copy(alpha = 0.18f) else colors.cardElevated)
                                                .border(1.dp, if (isThird) CyanAccent else colors.cardBorder, RoundedCornerShape(8.dp))
                                                .clickable {
                                                    paymentSources = paymentSources.mapIndexed { i, s ->
                                                        if (i == index) s.copy(sourceType = "THIRD_PARTY") else s
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "توسط شخص ثالث",
                                                fontSize = 11.sp,
                                                fontWeight = if (isThird) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isThird) CyanAccent else colors.textPrimary
                                            )
                                        }

                                        if (paymentSources.size > 1) {
                                            IconButton(
                                                onClick = { paymentSources = paymentSources.filterIndexed { i, _ -> i != index } },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "حذف مبدا", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }

                                    // فیلدهای نوع مبدا
                                    if (source.sourceType == "STORE_ACCOUNT") {
                                        Box(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(colors.cardElevated)
                                                    .border(1.dp, if (colors.isDark && colors.isGlass) colors.cardBorder else if (colors.isDark) Color(0xFF334155) else Color(0xFFCBD5E1), RoundedCornerShape(8.dp))
                                                    .clickable { isStoreBankDropdownOpen = true }
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Icon(Icons.Default.AccountBalance, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(16.dp))
                                                    val rawTitle = source.selectedStoreBank?.displayTitle
                                                        ?: storeBankAccounts.firstOrNull()?.displayTitle
                                                        ?: "حساب بانکی"
                                                    val storeTitle = rawTitle
                                                        .replace("حساب پیش‌فرض فروشگاه", "حساب بانکی")
                                                        .replace("حساب فروشگاه", "")
                                                        .trim()
                                                        .removePrefix("-")
                                                        .trim()
                                                        .ifBlank { "حساب بانکی" }
                                                    Text("از مبدا: $storeTitle", fontSize = 11.5.sp, color = colors.textPrimary)
                                                }
                                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = colors.textSecondary)
                                            }
                                            DropdownMenu(
                                                expanded = isStoreBankDropdownOpen,
                                                onDismissRequest = { isStoreBankDropdownOpen = false }
                                            ) {
                                                if (storeBankAccounts.isEmpty()) {
                                                    DropdownMenuItem(
                                                        text = { Text("حساب بانکی پیش‌فرض فروشگاه", fontSize = 11.5.sp) },
                                                        onClick = { isStoreBankDropdownOpen = false }
                                                    )
                                                } else {
                                                    storeBankAccounts.forEach { bank ->
                                                        val cleanItemTitle = bank.displayTitle
                                                            .replace("حساب پیش‌فرض فروشگاه", "حساب بانکی")
                                                            .replace("حساب فروشگاه", "")
                                                            .trim()
                                                            .removePrefix("-")
                                                            .trim()
                                                            .ifBlank { "حساب بانکی" }
                                                        DropdownMenuItem(
                                                            text = { Text(cleanItemTitle, fontSize = 11.5.sp) },
                                                            onClick = {
                                                                paymentSources = paymentSources.mapIndexed { i, s ->
                                                                    if (i == index) s.copy(selectedStoreBank = bank) else s
                                                                }
                                                                isStoreBankDropdownOpen = false
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // تاریخ واریز مبدا حساب فروشگاه به صورت Spinner (روز، ماه، سال)
                                        PersianDateSpinnerRow(
                                            selectedDate = source.paymentDate,
                                            onDateChange = { d ->
                                                paymentSources = paymentSources.mapIndexed { i, s ->
                                                    if (i == index) s.copy(paymentDate = d) else s
                                                }
                                            },
                                            label = "تاریخ واریز/پرداخت:"
                                        )
                                    } else {
                                        // فیلدهای شخص ثالث (نام و تاریخ به‌صورت Spinner)
                                        CompactInvoiceInputField(
                                            value = source.thirdPartyPayerName,
                                            onValueChange = { name ->
                                                paymentSources = paymentSources.mapIndexed { i, s ->
                                                    if (i == index) s.copy(thirdPartyPayerName = name) else s
                                                }
                                            },
                                            hint = "نام واریز کننده (شخص ثالث)",
                                            icon = Icons.Default.Person,
                                            iconTint = CyanAccent,
                                            unfocusedBorderColor = if (colors.isDark && colors.isGlass) colors.inputBorder else if (colors.isDark) Color(0xFF334155) else Color(0xFFCBD5E1),
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        PersianDateSpinnerRow(
                                            selectedDate = source.thirdPartyDate,
                                            onDateChange = { d ->
                                                paymentSources = paymentSources.mapIndexed { i, s ->
                                                    if (i == index) s.copy(thirdPartyDate = d) else s
                                                }
                                            },
                                            label = "تاریخ واریز شخص ثالث:"
                                        )
                                    }

                                    // کد پیگیری تراکنش بانکی برای این مبدا
                                    CompactInvoiceInputField(
                                        value = source.trackingCode,
                                        onValueChange = { code ->
                                            paymentSources = paymentSources.mapIndexed { i, s ->
                                                if (i == index) s.copy(trackingCode = code) else s
                                            }
                                        },
                                        hint = "کد پیگیری تراکنش بانکی (اختیاری)",
                                        icon = Icons.Default.ReceiptLong,
                                        iconTint = GoldLight,
                                        keyboardType = KeyboardType.Number,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    // واریز به مقصد مشتری از طریق (۴ چیپ):
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "واریز به مقصد مشتری از طریق:",
                                            fontSize = 10.5.sp,
                                            color = colors.textSecondary
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            val destTypes = listOf(
                                                "CARD" to "شماره کارت",
                                                "ACCOUNT" to "شماره حساب",
                                                "SHABA" to "شماره شبا",
                                                "CASH" to "نقدی"
                                            )
                                            destTypes.forEach { (typeKey, typeLabel) ->
                                                val isSelected = source.destinationType == typeKey
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(30.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (isSelected) CyanAccent.copy(alpha = 0.2f) else colors.cardElevated)
                                                        .border(1.dp, if (isSelected) CyanAccent else colors.cardBorder, RoundedCornerShape(6.dp))
                                                        .clickable {
                                                            val defaultTarget = when (typeKey) {
                                                                "CARD" -> customerCardNumber.ifBlank { customerSavedAccounts.firstOrNull()?.cardNumber ?: "" }
                                                                "ACCOUNT" -> customerAccountNumber.ifBlank { customerSavedAccounts.firstOrNull()?.accountNumber ?: "" }
                                                                "SHABA" -> customerShebaNumber.ifBlank { customerSavedAccounts.firstOrNull()?.shabaNumber ?: "" }
                                                                else -> "نقدی"
                                                            }
                                                            paymentSources = paymentSources.mapIndexed { i, s ->
                                                                if (i == index) s.copy(destinationType = typeKey, targetCustomerAccount = defaultTarget) else s
                                                            }
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = typeLabel,
                                                        fontSize = 10.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (isSelected) CyanAccent else colors.textPrimary
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // انتخاب شماره حساب/کارت/شبای مقصد مشتری (اگر نقدی نباشد)
                                    if (source.destinationType != "CASH") {
                                        Box(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(colors.cardElevated)
                                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                                                    .clickable { isCustomerAccountDropdownOpen = true }
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                val targetLabel = when (source.destinationType) {
                                                    "CARD" -> "کارت"
                                                    "ACCOUNT" -> "حساب"
                                                    "SHABA" -> "شبا"
                                                    else -> "حساب"
                                                }
                                                val currentTarget = source.targetCustomerAccount.ifBlank {
                                                    when (source.destinationType) {
                                                        "CARD" -> customerCardNumber
                                                        "ACCOUNT" -> customerAccountNumber
                                                        "SHABA" -> customerShebaNumber
                                                        else -> ""
                                                    }
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Icon(Icons.Default.CreditCard, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                                                    Text(
                                                        text = if (currentTarget.isNotBlank()) "به $targetLabel: ${PersianFormatters.toPersianDigits(currentTarget)}" else "انتخاب شماره $targetLabel مشتری...",
                                                        fontSize = 11.sp,
                                                        color = if (currentTarget.isNotBlank()) colors.textPrimary else colors.textSecondary
                                                    )
                                                }
                                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = colors.textSecondary)
                                            }
                                            DropdownMenu(
                                                expanded = isCustomerAccountDropdownOpen,
                                                onDismissRequest = { isCustomerAccountDropdownOpen = false }
                                            ) {
                                                // شماره‌های ثبت‌شده در سابقه مشتری
                                                customerSavedAccounts.forEach { acc ->
                                                    val num = when (source.destinationType) {
                                                        "CARD" -> acc.cardNumber
                                                        "ACCOUNT" -> acc.accountNumber
                                                        "SHABA" -> acc.shabaNumber
                                                        else -> acc.cardNumber
                                                    }
                                                    if (num.isNotBlank()) {
                                                        DropdownMenuItem(
                                                            text = { Text("${acc.bankName.ifBlank { "بانک" }} - $num", fontSize = 11.5.sp) },
                                                            onClick = {
                                                                paymentSources = paymentSources.mapIndexed { i, s ->
                                                                    if (i == index) s.copy(targetCustomerAccount = num) else s
                                                                }
                                                                isCustomerAccountDropdownOpen = false
                                                            }
                                                        )
                                                    }
                                                }
                                                // شماره وارد شده در کادر بالا
                                                val enteredNum = when (source.destinationType) {
                                                    "CARD" -> customerCardNumber
                                                    "ACCOUNT" -> customerAccountNumber
                                                    "SHABA" -> customerShebaNumber
                                                    else -> ""
                                                }
                                                if (enteredNum.isNotBlank() && customerSavedAccounts.none { it.getDisplayNumber(source.destinationType) == enteredNum }) {
                                                    DropdownMenuItem(
                                                        text = { Text("شماره وارد شده: $enteredNum", fontSize = 11.5.sp) },
                                                        onClick = {
                                                            paymentSources = paymentSources.mapIndexed { i, s ->
                                                                if (i == index) s.copy(targetCustomerAccount = enteredNum) else s
                                                            }
                                                            isCustomerAccountDropdownOpen = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // فیلد مبلغ این مبدا + دکمه «تمام مبلغ»
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CompactInvoiceInputField(
                                            value = source.amount,
                                            onValueChange = { amt ->
                                                val clean = PersianFormatters.normalizeToEnglishDigits(amt).filter { it.isDigit() }
                                                paymentSources = paymentSources.mapIndexed { i, s ->
                                                    if (i == index) s.copy(amount = clean) else s
                                                }
                                            },
                                            hint = "مبلغ واریزی این مبدا (تومان)",
                                            icon = Icons.Default.MonetizationOn,
                                            iconTint = Color(0xFF059669),
                                            keyboardType = KeyboardType.Number,
                                            textDirectionLtr = true,
                                            visualTransformation = ThousandsSeparatorVisualTransformation(),
                                            unfocusedBorderColor = if (colors.isDark && colors.isGlass) colors.inputBorder else if (colors.isDark) Color(0xFF334155) else Color(0xFFCBD5E1),
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = {
                                                val otherSourcesSum = paymentSources
                                                    .filterIndexed { i, _ -> i != index }
                                                    .sumOf { PersianFormatters.parseToman(it.amount) }
                                                val remainingToPay = (calculatedRefundAmount - otherSourcesSum).coerceAtLeast(0L)
                                                val targetAmount = if (remainingToPay > 0L) remainingToPay.toString() else calculatedRefundAmount.toString()
                                                paymentSources = paymentSources.mapIndexed { i, s ->
                                                    if (i == index) s.copy(amount = targetAmount) else s
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text("تمام مبلغ", fontSize = 11.sp, color = CyanAccent, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    // دکمه «افزودن مبدا جدید +» در زیر آخرین مبدا
                                    if (index == paymentSources.lastIndex) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            Button(
                                                onClick = {
                                                    val otherSourcesSum = paymentSources.sumOf { PersianFormatters.parseToman(it.amount) }
                                                    val remaining = (calculatedRefundAmount - otherSourcesSum).coerceAtLeast(0L)
                                                    val newAmt = if (remaining > 0L) remaining.toString() else ""
                                                    paymentSources = paymentSources + RefundPaymentSourceItem(
                                                        selectedStoreBank = storeBankAccounts.firstOrNull(),
                                                        destinationType = "CARD",
                                                        amount = newAmt,
                                                        targetCustomerAccount = customerCardNumber
                                                    )
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(36.dp),
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color(0xFFE0F2FE),
                                                    contentColor = Color(0xFF0284C7)
                                                )
                                            ) {
                                                Text("افزودن مبدا جدید +", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            // نوار وضعیت مجموع مبالغ مبداها نسبت به کل فاکتور
                            val totalSourcesAmount = paymentSources.sumOf { PersianFormatters.parseToman(it.amount) }
                            if (totalSourcesAmount > 0L) {
                                val isFullySettled = totalSourcesAmount == calculatedRefundAmount
                                val diff = calculatedRefundAmount - totalSourcesAmount
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isFullySettled) Color(0xFF059669).copy(alpha = 0.15f) else Color(0xFFDC2626).copy(alpha = 0.12f))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (isFullySettled) "✓ مبالغ واریزی کاملاً با مبلغ کل عودت فاکتور تراز است."
                                               else if (diff > 0) "مانده پرداخت‌نشده: ${PersianFormatters.formatCurrency(diff)} تومان"
                                               else "مجموع واریزی‌ها ${PersianFormatters.formatCurrency(-diff)} تومان بیشتر است!",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isFullySettled) Color(0xFF059669) else Color(0xFFDC2626)
                                    )
                                    Text(
                                        text = "${PersianFormatters.formatCurrency(totalSourcesAmount)} تومان",
                                        fontSize = 11.5.sp,
                                        color = if (isFullySettled) Color(0xFF059669) else colors.textPrimary,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Left
                                    )
                                }
                            }
                        }
                    }
                }

                } // بستن بدنه اسکرول‌شونده (weight(1f))

                // دکمه‌های اقدام نهایی در بخش ثابت پایین
                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.8.dp)

                val configuration = LocalConfiguration.current
                val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                val screenWidth = configuration.screenWidthDp

                val cancelWeight = if (isLandscape) 0.25f else 0.27f
                val confirmWeight = if (isLandscape) 0.75f else 0.73f
                val cancelFontSize = when {
                    screenWidth < 360 -> 11.sp
                    screenWidth < 400 -> 12.sp
                    else -> 12.5.sp
                }
                val confirmFontSize = when {
                    screenWidth < 360 -> 10.5.sp
                    screenWidth < 400 -> 11.2.sp
                    else -> 12.sp
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(cancelWeight)
                            .height(48.dp)
                            .testTag("cancel_return_button"),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "انصراف",
                            color = colors.textSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = cancelFontSize,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }

                    Button(
                        onClick = {
                            val refundReceipt = if (!isDebtOffsetOnly && selectedScenario == ReturnDispositionScenario.REFUND_MONEY) {
                                val refundSources = paymentSources.map { s ->
                                    val cleanAmt = PersianFormatters.parseToman(s.amount)
                                    val bankTitle = if (s.sourceType == "STORE_ACCOUNT") {
                                        val rawTitle = s.selectedStoreBank?.displayTitle
                                            ?: storeBankAccounts.firstOrNull()?.displayTitle
                                            ?: "حساب بانکی فروشگاه"
                                        rawTitle.replace("حساب پیش‌فرض فروشگاه", "حساب بانکی")
                                            .replace("حساب فروشگاه", "")
                                            .trim()
                                            .removePrefix("-")
                                            .trim()
                                            .ifBlank { "حساب بانکی فروشگاه" }
                                    } else {
                                        "شخص ثالث (${s.thirdPartyPayerName.ifBlank { "شخص ثالث" }})"
                                    }
                                    val targetAcc = if (s.destinationType == "CASH") "نقدی" else s.targetCustomerAccount.ifBlank {
                                        when (s.destinationType) {
                                            "CARD" -> customerCardNumber
                                            "ACCOUNT" -> customerAccountNumber
                                            "SHABA" -> customerShebaNumber
                                            else -> ""
                                        }
                                    }
                                    RefundPaymentSource(
                                        id = s.id,
                                        sourceType = s.sourceType,
                                        storeBankTitle = bankTitle,
                                        destinationType = s.destinationType,
                                        amount = cleanAmt,
                                        thirdPartyPayerName = s.thirdPartyPayerName,
                                        thirdPartyDate = if (s.sourceType == "THIRD_PARTY") s.thirdPartyDate else s.paymentDate,
                                        targetCustomerAccount = targetAcc,
                                        trackingCode = s.trackingCode,
                                        paymentDate = s.paymentDate.ifBlank { s.thirdPartyDate }
                                    )
                                }

                                val totalSourcesAmt = refundSources.sumOf { it.amount }
                                if (totalSourcesAmt > calculatedRefundAmount) {
                                    Toast.makeText(
                                        context,
                                        "مجموع مبالغ واریزی نمی‌تواند بیشتر از سقف قابل استرداد (${PersianFormatters.formatCurrency(calculatedRefundAmount)} تومان) باشد.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    return@Button
                                }
                                val effectiveRefundAmt = if (totalSourcesAmt > 0L) totalSourcesAmt else calculatedRefundAmount

                                val cardAmt = refundSources.filter { it.destinationType == "CARD" }.sumOf { it.amount }
                                val accountAmt = refundSources.filter { it.destinationType == "ACCOUNT" }.sumOf { it.amount }
                                val shabaAmt = refundSources.filter { it.destinationType == "SHABA" }.sumOf { it.amount }
                                val cashAmt = refundSources.filter { it.destinationType == "CASH" }.sumOf { it.amount }

                                RefundReceipt(
                                    invoiceNumber = invoice.invoiceNumber,
                                    customerName = invoice.customerName,
                                    customerPhone = invoice.customerPhone,
                                    customerCardNumber = customerCardNumber,
                                    customerShebaNumber = customerShebaNumber,
                                    customerAccountNumber = customerAccountNumber,
                                    customerBankName = customerBankName,
                                    refundAmount = effectiveRefundAmt,
                                    refundMethod = if (refundSources.size > 1) "COMBINED" else (refundSources.firstOrNull()?.destinationType ?: "STORE_ACCOUNT"),
                                    trackingCode = refundSources.firstOrNull { it.trackingCode.isNotBlank() }?.trackingCode ?: trackingCode,
                                    dateShamsi = PersianFormatters.getCurrentShamsiDate(),
                                    timestamp = System.currentTimeMillis(),
                                    returnedItems = selectedReturnedItems,
                                    notes = voidReason,
                                    paymentSources = refundSources,
                                    cardRefundAmount = cardAmt,
                                    shabaRefundAmount = shabaAmt,
                                    accountRefundAmount = accountAmt,
                                    cashRefundAmount = cashAmt
                                )
                            } else null

                            onConfirm(
                                selectedReturnedItems,
                                voidReason,
                                selectedScenario,
                                refundReceipt,
                                creditNotes.trim()
                            )
                        },
                        modifier = Modifier
                            .weight(confirmWeight)
                            .height(48.dp)
                            .testTag("confirm_return_button"),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFEF4444)
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            // در حالت عمودی (portrait) آیکون تیک مخفی می‌شود تا متن کامل و بدون بریدگی جا شود
                            if (isLandscape) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = "تأیید ابطال و اعمال مرجوعی",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = confirmFontSize,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScenarioOptionCard(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) color.copy(alpha = 0.12f) else colors.cardBackground)
            .border(
                width = if (isSelected) 1.4.dp else 0.8.dp,
                color = if (isSelected) color else colors.cardBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(10.dp)
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            RadioButton(
                selected = isSelected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = color)
            )

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) color else colors.textPrimary
                    )
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isSelected) color else colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = description,
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Right
                )
            }
        }
    }
}
