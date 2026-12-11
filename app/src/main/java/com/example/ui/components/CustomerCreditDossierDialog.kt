package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.CustomerBankAccount
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.MarketItem
import com.example.data.model.RefundReceipt
import com.example.data.util.CustomerCreditCalculator
import com.example.data.util.CustomerFinancialDossier
import com.example.data.util.CustomerLedgerEntry
import com.example.data.util.CustomerLedgerEntryType
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.RubyRed
import com.example.ui.theme.glassBorderBrush

/**
 * پرونده اختصاصی اعتبار خرید، دریافتی‌ها و پرداختی‌های مشتری در دفترچه مشتریان
 */
@Composable
fun CustomerCreditDossierDialog(
    customer: CustomerEntity,
    allCredits: List<CustomerCreditEntity>,
    allInvoices: List<SalesInvoiceEntity>,
    marketItems: List<MarketItem>,
    fallback18kPrice: Long = 0L,
    categories: List<String> = listOf("النگو", "انگشتر", "دستبند", "زنجیر", "مدال", "گوشواره", "پابند", "آبشده", "سکه", "شمش"),
    systemBottomInset: Dp = 0.dp,
    isBuyInvoiceMode: Boolean = false,
    currentInvoiceItemsCount: Int = 0,
    onUpdateCreditNotes: (creditId: Long, newNotes: String) -> Unit,
    onUseCreditInNewInvoice: (customerName: String, customerPhone: String) -> Unit,
    onSwitchToSellAndUseCredit: (customerName: String, customerPhone: String) -> Unit = { name, phone ->
        onUseCreditInNewInvoice(name, phone)
    },
    onAddManualGoldCredit: (
        originType: String,
        itemTitle: String,
        goldType: GoldType,
        carat: Int,
        grossWeight: Double,
        stoneDeduction: Double,
        wagePercent: Double,
        profitPercent: Double,
        taxPercent: Double,
        accessoriesPrice: Long,
        discountAmount: Long,
        base18kPrice: Long,
        notes: String,
        count: Int,
        coinTypeKey: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onAddManualFixedTomanCredit: (
        originType: String,
        fixedAmount: Long,
        paymentMethod: String,
        receiptDateShamsi: String,
        paymentTargetInfo: String,
        trackingCode: String,
        notes: String
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onCancelManualCredit: (creditId: Long) -> Unit = {},
    onSettleAndCloseCredit: (creditId: Long, settlementMethod: String, settlementNotes: String) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val effectiveBottomInset = maxOf(systemBottomInset, navBottom).let { if (it > 0.dp) it else 60.dp }
    val colors = LocalAppColors.current
    val context = LocalContext.current

    val dossier = remember(customer, allCredits, allInvoices, marketItems, fallback18kPrice) {
        CustomerCreditCalculator.buildCustomerFinancialDossier(
            customer = customer,
            allCredits = allCredits,
            allInvoices = allInvoices,
            marketItems = marketItems,
            fallback18kPrice = fallback18kPrice
        )
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0: اعتبارهای خرید، 1: دریافتی و پرداختی‌ها، 2: حساب‌ها و فاکتورها
    var ledgerFilter by remember { mutableStateOf("ALL") } // "ALL", "RECEIPTS", "PAYOUTS", "CREDITS"
    var creditBeingEdited by remember { mutableStateOf<CustomerCreditEntity?>(null) }
    var showAddManualCreditDialog by remember { mutableStateOf(false) }
    var manualCreditToCancel by remember { mutableStateOf<CustomerCreditEntity?>(null) }
    var creditToSettleAndClose by remember { mutableStateOf<CustomerCreditEntity?>(null) }
    var showBuyModeCreditBlockedDialog by remember { mutableStateOf(false) }

    val bankAccounts = remember(customer.bankAccountsJson) {
        CustomerBankAccount.parseList(customer.bankAccountsJson)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler { onDismiss() }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onDismiss() }
                    .statusBarsPadding()
                    .padding(bottom = effectiveBottomInset),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.95f)
                        .border(
                            width = if (colors.isGlass) 1.2.dp else 1.dp,
                            brush = if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder),
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* absorb clicks */ },
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = colors.cardElevated,
                    tonalElevation = 10.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding()
                    ) {
                        // Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(CyanAccent.copy(alpha = 0.16f))
                                        .border(1.dp, CyanAccent.copy(alpha = 0.45f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = CyanAccent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "پرونده مالی و اعتبار: ${customer.name}",
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (customer.phone.isNotBlank()) {
                                            "شماره تماس: ${PersianFormatters.toPersianDigits(customer.phone)}"
                                        } else {
                                            "بدون شماره تماس ثبت‌شده"
                                        },
                                        color = colors.textSecondary,
                                        fontSize = 11.5.sp
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (customer.phone.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.phone}"))
                                            context.startActivity(intent)
                                        },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(CyanAccent.copy(alpha = 0.14f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Call,
                                            contentDescription = "تماس با مشتری",
                                            tint = CyanAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(colors.cardBackground)
                                        .testTag("dossier_close_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "بستن پرونده",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

                        // KPI Summary Cards (2x2)
                        DossierSummarySection(dossier = dossier)

                        // Section Tabs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DossierTabChip(
                                title = "اعتبار خرید (${PersianFormatters.toPersianDigits(dossier.allCredits.size.toString())})",
                                selected = selectedTab == 0,
                                accentColor = CyanAccent,
                                onClick = { selectedTab = 0 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dossier_tab_credits")
                            )
                            DossierTabChip(
                                title = "دریافت و پرداخت (${PersianFormatters.toPersianDigits(dossier.ledgerEntries.size.toString())})",
                                selected = selectedTab == 1,
                                accentColor = EmeraldGlow,
                                onClick = { selectedTab = 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dossier_tab_ledger")
                            )
                            DossierTabChip(
                                title = "فاکتور و حساب (${PersianFormatters.toPersianDigits(dossier.customerInvoices.size.toString())})",
                                selected = selectedTab == 2,
                                accentColor = GoldPrimary,
                                onClick = { selectedTab = 2 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dossier_tab_invoices")
                            )
                        }

                        HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f), thickness = 0.8.dp)

                        // Tab Body
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            when (selectedTab) {
                                0 -> {
                                    CreditsTabContent(
                                        dossier = dossier,
                                        marketItems = marketItems,
                                        onAddManualCredit = { showAddManualCreditDialog = true },
                                        onEditNotes = { credit -> creditBeingEdited = credit },
                                        onCancelManualCredit = { credit -> manualCreditToCancel = credit },
                                        onSettleAndCloseCredit = { credit -> creditToSettleAndClose = credit },
                                        onUseCredit = {
                                            if (isBuyInvoiceMode) {
                                                showBuyModeCreditBlockedDialog = true
                                            } else {
                                                onDismiss()
                                                onUseCreditInNewInvoice(customer.name, customer.phone)
                                            }
                                        }
                                    )
                                }
                                1 -> {
                                    LedgerTabContent(
                                        dossier = dossier,
                                        selectedFilter = ledgerFilter,
                                        onFilterChange = { ledgerFilter = it }
                                    )
                                }
                                else -> {
                                    InvoicesAndAccountsTabContent(
                                        dossier = dossier,
                                        bankAccounts = bankAccounts
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddManualCreditDialog) {
        AddManualCustomerCreditDialog(
            customer = customer,
            default18kPrice = dossier.today18kMarketPriceUsed,
            categories = categories,
            marketItems = marketItems,
            systemBottomInset = systemBottomInset,
            onSubmitGoldCredit = onAddManualGoldCredit,
            onSubmitFixedTomanCredit = onAddManualFixedTomanCredit,
            onDismiss = { showAddManualCreditDialog = false }
        )
    }

    if (showBuyModeCreditBlockedDialog) {
        val isBuyInvoiceEmpty = currentInvoiceItemsCount <= 0
        AlertDialog(
            onDismissRequest = { showBuyModeCreditBlockedDialog = false },
            title = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "عدم امکان استفاده در حالت خرید",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }
            },
            text = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "فقط در حالت «فروش طلا (به مشتری)» می‌توان از این اعتبار استفاده کرد.",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 20.sp
                        )
                        Text(
                            text = if (isBuyInvoiceEmpty) {
                                "در حال حاضر فاکتور خرید خالی است؛ می‌توانید با دکمه زیر حالت را به فروش تغییر دهید و اعتبار را اعمال کنید."
                            } else {
                                "در حال حاضر فاکتور خرید جاری دارای ${PersianFormatters.toPersianDigits(currentInvoiceItemsCount.toString())} قلم طلا است؛ بنابراین اعتبار فعال نشد. لطفاً ابتدا فاکتور خرید فعلی را ثبت یا خالی کنید."
                            },
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 19.sp
                        )
                    }
                }
            },
            confirmButton = {
                if (isBuyInvoiceEmpty) {
                    Button(
                        onClick = {
                            showBuyModeCreditBlockedDialog = false
                            onDismiss()
                            onSwitchToSellAndUseCredit(customer.name, customer.phone)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = Color.Black),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("dossier_switch_to_sell_and_use_credit_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "تغییر به حالت فروش و اعمال اعتبار",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    Button(
                        onClick = { showBuyModeCreditBlockedDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = Color.Black),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("dossier_buy_mode_credit_blocked_ok_btn")
                    ) {
                        Text("متوجه شدم", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                }
            },
            dismissButton = {
                if (isBuyInvoiceEmpty) {
                    TextButton(onClick = { showBuyModeCreditBlockedDialog = false }) {
                        Text("بستن", color = colors.textSecondary, fontSize = 12.5.sp)
                    }
                }
            },
            containerColor = colors.cardElevated,
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (manualCreditToCancel != null) {
        val targetCancel = manualCreditToCancel!!
        AlertDialog(
            onDismissRequest = { manualCreditToCancel = null },
            title = {
                Text("لغو اعتبار دستی", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.5.sp)
            },
            text = {
                Text(
                    text = "آیا از لغو این اعتبار دستی (${CustomerCreditCalculator.creditOriginLabel(targetCancel)}) اطمینان دارید؟",
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCancelManualCredit(targetCancel.id)
                        manualCreditToCancel = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RubyRed, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("لغو اعتبار", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { manualCreditToCancel = null }) {
                    Text("انصراف", color = colors.textSecondary)
                }
            },
            containerColor = colors.cardElevated,
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (creditToSettleAndClose != null) {
        val targetClose = creditToSettleAndClose!!
        val isFixedToman = CustomerCreditCalculator.isFixedTomanCredit(targetClose)
        val remainingFixedAmt = remember(targetClose) {
            CustomerCreditCalculator.creditRemainingAmount(targetClose)
        }
        val liveGoldVal = remember(targetClose, dossier.today18kMarketPriceUsed, marketItems) {
            if (!isFixedToman) {
                CustomerCreditCalculator.evaluateActiveCreditValue(
                    credit = targetClose,
                    today18kPrice = dossier.today18kMarketPriceUsed,
                    marketItems = marketItems
                )
            } else 0L
        }
        var selectedMethod by remember(targetClose.id) { mutableStateOf("CASH") }
        var settlementNoteDraft by remember(targetClose.id) { mutableStateOf("") }

        val methodOptions = listOf(
            "CASH" to "عودت نقدی",
            "BANK_TRANSFER" to "واریز / کارت به کارت",
            "GOLD_DELIVERY" to "تحویل طلا",
            "MANUAL_CLOSE" to "بستن توافقی / بدون وجه"
        )

        AlertDialog(
            onDismissRequest = { creditToSettleAndClose = null },
            title = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "تسویه و بستن اعتبار مشتری",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }
            },
            text = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.cardBackground)
                                .border(0.8.dp, GoldPrimary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = CustomerCreditCalculator.creditOriginLabel(targetClose),
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isFixedToman) {
                                    "مانده قابل تسویه: ${PersianFormatters.formatCurrency(remainingFixedAmt)} تومان"
                                } else {
                                    buildString {
                                        append("وزن خالص: ${PersianFormatters.formatWeight(targetClose.originalNetWeight)} گرم")
                                        if (liveGoldVal > 0L) {
                                            append(" (ارزش روز: ${PersianFormatters.formatCurrency(liveGoldVal)} ت)")
                                        }
                                    }
                                },
                                color = GoldPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "پس از تایید، این اعتبار از وضعیت فعال خارج شده و در سوابق پرونده مشتری ثبت می‌شود.",
                                color = colors.textSecondary,
                                fontSize = 10.5.sp,
                                lineHeight = 16.sp
                            )
                        }

                        Text(
                            text = "روش تسویه / عودت:",
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            methodOptions.chunked(2).forEach { pairRow ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    pairRow.forEach { (key, label) ->
                                        val isSelected = selectedMethod == key
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(40.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(if (isSelected) GoldPrimary.copy(alpha = 0.18f) else colors.cardBackground)
                                                .border(
                                                    width = if (isSelected) 1.2.dp else 0.8.dp,
                                                    color = if (isSelected) GoldPrimary else colors.cardBorder,
                                                    shape = RoundedCornerShape(9.dp)
                                                )
                                                .clickable { selectedMethod = key }
                                                .padding(horizontal = 6.dp)
                                                .testTag("dossier_settle_method_$key"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (isSelected) GoldPrimary else colors.textSecondary,
                                                fontSize = 10.5.sp,
                                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = settlementNoteDraft,
                            onValueChange = { settlementNoteDraft = it },
                            label = { Text("توضیحات تسویه (اختیاری)", fontSize = 11.5.sp) },
                            placeholder = { Text("شماره پیگیری، شماره کارت مقصد یا علت بستن...", fontSize = 11.sp) },
                            minLines = 2,
                            maxLines = 3,
                            shape = RoundedCornerShape(10.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = colors.cardBackground,
                                unfocusedContainerColor = colors.cardBackground,
                                focusedIndicatorColor = GoldPrimary,
                                unfocusedIndicatorColor = colors.cardBorder,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dossier_settle_close_note_input")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSettleAndCloseCredit(targetClose.id, selectedMethod, settlementNoteDraft)
                        creditToSettleAndClose = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = Color.Black),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("dossier_confirm_settle_close_credit_btn")
                ) {
                    Text("تایید تسویه و بستن", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { creditToSettleAndClose = null }) {
                    Text("انصراف", color = colors.textSecondary)
                }
            },
            containerColor = colors.cardElevated,
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (creditBeingEdited != null) {
        val targetCredit = creditBeingEdited!!
        var notesDraft by remember(targetCredit.id) { mutableStateOf(targetCredit.notes) }
        val isFixedToman = CustomerCreditCalculator.isFixedTomanCredit(targetCredit)

        AlertDialog(
            onDismissRequest = { creditBeingEdited = null },
            title = {
                Text(
                    text = "ویرایش توضیحات اعتبار خرید",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp
                )
            },
            text = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isFixedToman) {
                                "${CustomerCreditCalculator.creditOriginLabel(targetCredit)} | مبلغ ثابت: ${PersianFormatters.formatCurrency(targetCredit.originalAmount)} تومان"
                            } else {
                                "مبدأ: ${targetCredit.sourceInvoiceNumber.ifBlank { "ثبت دستی" }} | وزن: ${PersianFormatters.formatWeight(targetCredit.originalNetWeight)} گرم"
                            },
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                        OutlinedTextField(
                            value = notesDraft,
                            onValueChange = { notesDraft = it },
                            label = { Text("توضیحات کامل اعتبار خرید", fontSize = 12.sp) },
                            placeholder = { Text("شرایط توافقی، توضیحات قطعه یا یادداشت...", fontSize = 11.5.sp) },
                            minLines = 3,
                            maxLines = 5,
                            shape = RoundedCornerShape(12.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = colors.cardBackground,
                                unfocusedContainerColor = colors.cardBackground,
                                focusedIndicatorColor = CyanAccent,
                                unfocusedIndicatorColor = colors.cardBorder,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dossier_edit_credit_notes_input")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateCreditNotes(targetCredit.id, notesDraft)
                        creditBeingEdited = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color.Black),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("dossier_save_credit_notes_btn")
                ) {
                    Text("ذخیره توضیحات", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { creditBeingEdited = null }) {
                    Text("انصراف", color = colors.textSecondary)
                }
            },
            containerColor = colors.cardElevated,
            shape = RoundedCornerShape(16.dp)
        )
    }
}

@Composable
private fun DossierSummarySection(dossier: CustomerFinancialDossier) {
    val colors = LocalAppColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DossierKpiCard(
                title = "اعتبار خرید فعال",
                primaryValue = when {
                    dossier.activeCreditCount <= 0 -> "بدون اعتبار فعال"
                    dossier.activeCreditTotalNetWeight > 0.0001 && dossier.activeFixedTomanTotal > 0L ->
                        "${PersianFormatters.formatWeight(dossier.activeCreditTotalNetWeight)} گرم + ثابت"
                    dossier.activeCreditTotalNetWeight > 0.0001 ->
                        "${PersianFormatters.formatWeight(dossier.activeCreditTotalNetWeight)} گرم"
                    else ->
                        "${PersianFormatters.formatCurrency(dossier.activeFixedTomanTotal)} ت"
                },
                subtitle = when {
                    dossier.activeCreditCount <= 0 ->
                        "سابقه اعتبار بسته‌شده: ${PersianFormatters.toPersianDigits(dossier.consumedCredits.size.toString())} مورد"
                    dossier.activeGoldCreditRevaluedTotal > 0L && dossier.activeFixedTomanTotal > 0L ->
                        "کل ارزش روز: ${PersianFormatters.formatCurrency(dossier.activeCreditRevaluedTotal)} ت (شامل ${PersianFormatters.formatCurrency(dossier.activeFixedTomanTotal)} ت ثابت)"
                    dossier.activeFixedTomanTotal > 0L && dossier.activeCreditTotalNetWeight <= 0.0001 ->
                        "اعتبار ثابت تومانی (${PersianFormatters.toPersianDigits(dossier.activeCreditCount.toString())} مورد)"
                    else ->
                        "ارزش روز: ${PersianFormatters.formatCurrency(dossier.activeCreditRevaluedTotal)} ت (${PersianFormatters.toPersianDigits(dossier.activeCreditCount.toString())} مورد)"
                },
                accentColor = if (dossier.activeCreditCount > 0) CyanAccent else colors.textSecondary,
                icon = Icons.Default.AccountBalanceWallet,
                modifier = Modifier.weight(1f)
            )

            DossierKpiCard(
                title = "دریافتی از مشتری",
                primaryValue = "${PersianFormatters.formatCurrency(dossier.totalReceivedCashOnSales)} ت",
                subtitle = if (dossier.totalCreditAppliedOnSales > 0L) {
                    "+ ${PersianFormatters.formatCurrency(dossier.totalCreditAppliedOnSales)} ت از محل اعتبار"
                } else {
                    "در ${PersianFormatters.toPersianDigits(dossier.activeSellInvoicesCount.toString())} فاکتور فروش فعال"
                },
                accentColor = EmeraldGlow,
                icon = Icons.Default.ArrowDownward,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DossierKpiCard(
                title = "پرداختی فروشگاه به مشتری",
                primaryValue = "${PersianFormatters.formatCurrency(dossier.totalStorePayoutToCustomer)} ت",
                subtitle = buildString {
                    val parts = mutableListOf<String>()
                    if (dossier.totalVoidCashRefunds > 0L) {
                        parts.add("استرداد: ${PersianFormatters.formatCurrency(dossier.totalVoidCashRefunds)}")
                    }
                    if (dossier.totalCreditSurplusRefunded > 0L) {
                        parts.add("مازاد اعتبار: ${PersianFormatters.formatCurrency(dossier.totalCreditSurplusRefunded)}")
                    }
                    if (dossier.totalStoreBuyPaid > 0L) {
                        parts.add("خرید از مشتری: ${PersianFormatters.formatCurrency(dossier.totalStoreBuyPaid)}")
                    }
                    append(if (parts.isEmpty()) "بدون پرداختی وجه به مشتری" else parts.joinToString(" | "))
                },
                accentColor = GoldPrimary,
                icon = Icons.Default.ArrowUpward,
                modifier = Modifier.weight(1f)
            )

            DossierKpiCard(
                title = "مانده بدهی مشتری",
                primaryValue = if (dossier.totalCustomerDebtRemaining > 0L) {
                    "${PersianFormatters.formatCurrency(dossier.totalCustomerDebtRemaining)} ت"
                } else {
                    "تسویه کامل"
                },
                subtitle = if (dossier.totalCustomerDebtRemaining > 0L) {
                    "مانده اقساط و طلب وصول‌نشده"
                } else {
                    "جمع کل فروش: ${PersianFormatters.formatCurrency(dossier.totalActiveSalesAmount)} ت"
                },
                accentColor = if (dossier.totalCustomerDebtRemaining > 0L) RubyRed else EmeraldGlow,
                icon = if (dossier.totalCustomerDebtRemaining > 0L) Icons.Default.ReceiptLong else Icons.Default.CheckCircle,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DossierKpiCard(
    title: String,
    primaryValue: String,
    subtitle: String,
    accentColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.cardBackground)
            .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = title,
                color = colors.textSecondary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = primaryValue,
            color = accentColor,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            color = colors.textSecondary,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 14.sp
        )
    }
}

@Composable
private fun DossierTabChip(
    title: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) accentColor.copy(alpha = 0.18f) else colors.cardBackground)
            .border(
                width = if (selected) 1.2.dp else 0.8.dp,
                color = if (selected) accentColor else colors.cardBorder,
                shape = RoundedCornerShape(11.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = if (selected) accentColor else colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CreditsTabContent(
    dossier: CustomerFinancialDossier,
    marketItems: List<MarketItem>,
    onAddManualCredit: () -> Unit,
    onEditNotes: (CustomerCreditEntity) -> Unit,
    onCancelManualCredit: (CustomerCreditEntity) -> Unit,
    onSettleAndCloseCredit: (CustomerCreditEntity) -> Unit,
    onUseCredit: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // دکمه ثبت دستی اعتبار خرید (طلایی یا ثابت تومانی)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            OutlinedButton(
                onClick = onAddManualCredit,
                border = BorderStroke(1.2.dp, CyanAccent.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = CyanAccent.copy(alpha = 0.1f),
                    contentColor = CyanAccent
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("dossier_add_manual_credit_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "ثبت دستی اعتبار خرید (طلایی یا ثابت تومانی)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        if (dossier.allCredits.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                DossierEmptyState(
                    icon = Icons.Default.AccountBalanceWallet,
                    title = "هنوز اعتبار خریدی برای این مشتری ثبت نشده است",
                    subtitle = "می‌توانید از دکمه «ثبت دستی اعتبار خرید» برای ثبت اعتبار طلایی یا مبلغ ثابت تومانی استفاده کنید، یا هنگام مرجوعی فاکتور گزینه ثبت اعتبار را انتخاب نمایید."
                )
            }
        } else {
            val activeFixedTomanCredits = remember(dossier.activeCredits) {
                dossier.activeCredits.filter { CustomerCreditCalculator.isFixedTomanCredit(it) }
            }
            val activeGoldCredits = remember(dossier.activeCredits) {
                dossier.activeCredits.filter { !CustomerCreditCalculator.isFixedTomanCredit(it) }
            }
            val historyCredits = remember(dossier.allCredits) {
                dossier.allCredits.filter { !CustomerCreditCalculator.isCreditCurrentlyActive(it) }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeFixedTomanCredits.isNotEmpty() && dossier.activeFixedTomanTotal > 0L) {
                    item(key = "unified_active_fixed_toman") {
                        UnifiedActiveFixedTomanCard(
                            totalBalance = dossier.activeFixedTomanTotal,
                            fixedTomanCredits = activeFixedTomanCredits,
                            onEditNotes = onEditNotes,
                            onCancelManualCredit = onCancelManualCredit,
                            onSettleAndCloseCredit = onSettleAndCloseCredit,
                            onUseCredit = onUseCredit
                        )
                    }
                }
                items(activeGoldCredits, key = { it.id }) { credit ->
                    CreditDossierCard(
                        credit = credit,
                        today18kPrice = dossier.today18kMarketPriceUsed,
                        marketItems = marketItems,
                        onEditNotes = { onEditNotes(credit) },
                        onCancelManualCredit = { onCancelManualCredit(credit) },
                        onSettleAndCloseCredit = { onSettleAndCloseCredit(credit) },
                        onUseCredit = onUseCredit
                    )
                }
                items(historyCredits, key = { it.id }) { credit ->
                    CreditDossierCard(
                        credit = credit,
                        today18kPrice = dossier.today18kMarketPriceUsed,
                        marketItems = marketItems,
                        onEditNotes = { onEditNotes(credit) },
                        onCancelManualCredit = { onCancelManualCredit(credit) },
                        onSettleAndCloseCredit = { onSettleAndCloseCredit(credit) },
                        onUseCredit = onUseCredit
                    )
                }
            }
        }
    }
}

@Composable
private fun UnifiedActiveFixedTomanCard(
    totalBalance: Long,
    fixedTomanCredits: List<CustomerCreditEntity>,
    onEditNotes: (CustomerCreditEntity) -> Unit,
    onCancelManualCredit: (CustomerCreditEntity) -> Unit,
    onSettleAndCloseCredit: (CustomerCreditEntity) -> Unit,
    onUseCredit: () -> Unit
) {
    val colors = LocalAppColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.cardBackground)
            .border(1.4.dp, GoldPrimary.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(GoldPrimary.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AccountBalanceWallet,
                    contentDescription = null,
                    tint = GoldPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "جمع کل اعتبار ثابت تومانی فعال",
                    color = GoldPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "${PersianFormatters.toPersianDigits(fixedTomanCredits.size.toString())} ردیف تجمیع‌شده",
                color = colors.textSecondary,
                fontSize = 10.5.sp
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(GoldPrimary.copy(alpha = 0.12f))
                .border(0.8.dp, GoldPrimary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                Text(
                    text = "موجودی تومانی قابل کسر در فاکتور جدید:",
                    color = colors.textPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "تمام بیعانه‌ها، مانده‌های قبلی و مازاد اعتبارهای طلایی با هم جمع شده‌اند.",
                    color = colors.textSecondary,
                    fontSize = 10.sp
                )
            }
            Text(
                text = "${PersianFormatters.formatCurrency(totalBalance)} ت",
                color = EmeraldGlow,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            fixedTomanCredits.forEach { credit ->
                val remainingAmt = CustomerCreditCalculator.creditRemainingAmount(credit)
                val canCancel = credit.originType != CustomerCreditEntity.ORIGIN_VOID_RETURN &&
                    credit.originType != CustomerCreditEntity.ORIGIN_GOLD_SURPLUS &&
                    credit.usedAmount <= 0L
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardElevated)
                        .border(0.7.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                        .padding(9.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = CustomerCreditCalculator.creditOriginLabel(credit),
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${PersianFormatters.formatCurrency(remainingAmt)} ت",
                            color = GoldPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = buildString {
                                append(credit.sourceDateShamsi.ifBlank { "ثبت‌شده" })
                                if (credit.sourceInvoiceNumber.isNotBlank()) {
                                    append(" | ${credit.sourceInvoiceNumber}")
                                }
                                if (credit.usedAmount > 0L) {
                                    append(" | اولیه: ${PersianFormatters.formatCurrency(credit.originalAmount)} ت")
                                }
                            },
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "یادداشت",
                                color = CyanAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(CyanAccent.copy(alpha = 0.12f))
                                    .clickable { onEditNotes(credit) }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                                    .testTag("credit_edit_notes_btn_${credit.id}")
                            )
                            Text(
                                text = "تسویه و بستن",
                                color = GoldPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(GoldPrimary.copy(alpha = 0.14f))
                                    .clickable { onSettleAndCloseCredit(credit) }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                                    .testTag("dossier_settle_close_credit_btn_${credit.id}")
                            )
                            if (canCancel) {
                                Text(
                                    text = "لغو",
                                    color = RubyRed,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(RubyRed.copy(alpha = 0.12f))
                                        .clickable { onCancelManualCredit(credit) }
                                        .padding(horizontal = 7.dp, vertical = 4.dp)
                                        .testTag("dossier_cancel_manual_credit_btn_${credit.id}")
                                )
                            }
                        }
                    }
                    if (credit.notes.isNotBlank()) {
                        Text(
                            text = credit.notes,
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            lineHeight = 14.sp
                        )
                    }
                }
            }
        }

        Button(
            onClick = onUseCredit,
            colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = Color.Black),
            shape = RoundedCornerShape(11.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .testTag("dossier_use_unified_toman_credit_btn")
        ) {
            Icon(
                imageVector = Icons.Default.AddShoppingCart,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "استفاده از اعتبار در صدور فاکتور جدید",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun CreditDossierCard(
    credit: CustomerCreditEntity,
    today18kPrice: Long,
    marketItems: List<MarketItem>,
    onEditNotes: () -> Unit,
    onCancelManualCredit: () -> Unit,
    onSettleAndCloseCredit: () -> Unit,
    onUseCredit: () -> Unit
) {
    val colors = LocalAppColors.current
    val isActive = CustomerCreditCalculator.isCreditCurrentlyActive(credit)
    val isConsumed = credit.status == CustomerCreditEntity.STATUS_CONSUMED
    val isDirectClosed = credit.status == CustomerCreditEntity.STATUS_CANCELLED &&
        credit.refundToCustomerMethod.isNotBlank()
    val isFixedToman = CustomerCreditCalculator.isFixedTomanCredit(credit)
    val isManualOrigin = credit.originType != CustomerCreditEntity.ORIGIN_VOID_RETURN

    val itemsList = remember(credit.returnedItemsJson) {
        InvoiceGoldItem.listFromJson(credit.returnedItemsJson)
    }
    val liveRevaluation = remember(credit, today18kPrice, marketItems, isFixedToman) {
        if (!isFixedToman && isActive && itemsList.isNotEmpty() && today18kPrice > 0L) {
            CustomerCreditCalculator.revalueCreditItems(
                items = itemsList,
                today18kPrice = today18kPrice,
                marketItems = marketItems
            )
        } else null
    }

    val statusColor = when {
        isActive -> CyanAccent
        isConsumed -> EmeraldGlow
        isDirectClosed -> GoldPrimary
        else -> colors.textSecondary
    }
    val statusLabel = when {
        isActive -> "فعال — آماده استفاده در فاکتور جدید"
        isConsumed -> "مصرف و تسویه کامل (مانده اعتبار: ۰ تومان)"
        isDirectClosed -> "تسویه و بسته‌شده (${CustomerCreditCalculator.creditSettlementMethodLabel(credit.refundToCustomerMethod)})"
        else -> "لغو شده"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.cardBackground)
            .border(
                width = if (isActive) 1.3.dp else 1.dp,
                color = if (isActive) CyanAccent.copy(alpha = 0.65f) else colors.cardBorder,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header row: status & origin/kind tags
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(statusColor.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = if (isActive) Icons.Default.AccountBalanceWallet else Icons.Default.Verified,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = statusLabel,
                    color = statusColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = credit.sourceDateShamsi.ifBlank { "ثبت‌شده" },
                color = colors.textSecondary,
                fontSize = 11.sp
            )
        }

        // Kind & Origin pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val kindLabel = if (isFixedToman) "اعتبار ثابت تومانی" else "اعتبار طلایی (به نرخ روز)"
            val kindColor = if (isFixedToman) GoldPrimary else CyanAccent
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(kindColor.copy(alpha = 0.14f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(kindLabel, color = kindColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.cardElevated)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (credit.originType == CustomerCreditEntity.ORIGIN_GOLD_SURPLUS) {
                        "مازاد اعتبار طلایی"
                    } else if (isManualOrigin) {
                        "ثبت دستی: ${CustomerCreditCalculator.creditOriginLabel(credit)}"
                    } else {
                        "مرجوعی فاکتور"
                    },
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Core values summary
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardElevated)
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isFixedToman) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        text = CustomerCreditCalculator.creditOriginLabel(credit),
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "شناسه پیگیری: ${credit.sourceInvoiceNumber.ifBlank { "ثبت دستی" }}",
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "مبلغ ثابت: ${PersianFormatters.formatCurrency(credit.originalAmount)} ت",
                        color = GoldPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "بدون تغییر با نوسان نرخ طلا",
                        color = colors.textSecondary,
                        fontSize = 10.sp
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isManualOrigin) {
                            "کد اعتبار دستی: ${credit.sourceInvoiceNumber.ifBlank { "ثبت دستی" }}"
                        } else {
                            "فاکتور مرجوع‌شده: ${credit.sourceInvoiceNumber}"
                        },
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "وزن خالص محفوظ: ${PersianFormatters.formatWeight(credit.originalNetWeight)} گرم",
                        color = GoldPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (credit.originalAmount > 0L) {
                        Text(
                            text = "بهای زمان ثبت: ${PersianFormatters.formatCurrency(credit.originalAmount)} ت",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    if (isActive && liveRevaluation != null) {
                        Text(
                            text = "ارزش روز فعلی: ${PersianFormatters.formatCurrency(liveRevaluation.totalRevaluedAmount)} ت",
                            color = EmeraldGlow,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    } else if (isConsumed && credit.revaluedCreditAmount > 0L) {
                        Text(
                            text = "ارزش روز هنگام تسویه: ${PersianFormatters.formatCurrency(credit.revaluedCreditAmount)} ت",
                            color = EmeraldGlow,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Full item specifications
        if (!isFixedToman && itemsList.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.inputBackground)
                    .border(0.8.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (isManualOrigin) {
                        "مشخصات کامل اعتبار طلایی (${PersianFormatters.toPersianDigits(itemsList.size.toString())} قلم):"
                    } else {
                        "مشخصات کامل ردیف‌های مرجوعی (${PersianFormatters.toPersianDigits(itemsList.size.toString())} قلم):"
                    },
                    color = GoldPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )

                itemsList.forEachIndexed { index, item ->
                    val revalRow = liveRevaluation?.itemBreakdowns?.getOrNull(index)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.cardBackground)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${PersianFormatters.toPersianDigits((index + 1).toString())}. ${item.title} (${item.goldType.title})",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "عیار ${PersianFormatters.toPersianDigits(item.carat.toString())}",
                                color = GoldLight,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Text(
                            text = buildString {
                                append("وزن خالص: ${PersianFormatters.formatWeight(item.netWeight)} گرم")
                                if (item.stoneDeduction > 0.0) {
                                    append(" (ناخالص ${PersianFormatters.formatWeight(item.grossWeight)} - کسر سنگ ${PersianFormatters.formatWeight(item.stoneDeduction)})")
                                }
                                if (item.count > 1) {
                                    append(" | تعداد: ${PersianFormatters.toPersianDigits(item.count.toString())}")
                                }
                            },
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )

                        Text(
                            text = buildString {
                                append("اجرت: ${PersianFormatters.formatPercent(item.wagePercent)}٪")
                                if (item.wageAmount > 0L) append(" (${PersianFormatters.formatCurrency(item.wageAmount)} ت)")
                                append(" | سود: ${PersianFormatters.formatPercent(item.profitPercent)}٪")
                                append(" | ارزش افزوده: ${PersianFormatters.formatPercent(item.taxPercent)}٪")
                            },
                            color = colors.textSecondary,
                            fontSize = 10.5.sp
                        )

                        if (item.accessoriesPrice > 0L || item.discountAmount > 0L) {
                            Text(
                                text = buildString {
                                    if (item.accessoriesPrice > 0L) {
                                        append("متعلقات: ${PersianFormatters.formatCurrency(item.accessoriesPrice)} ت")
                                    }
                                    if (item.discountAmount > 0L) {
                                        if (isNotEmpty()) append(" | ")
                                        append("تخفیف اولیه: ${PersianFormatters.formatCurrency(item.discountAmount)} ت")
                                    }
                                },
                                color = CyanAccent,
                                fontSize = 10.5.sp
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "مبلغ اولیه ردیف: ${PersianFormatters.formatCurrency(item.finalPrice)} ت",
                                color = colors.textSecondary,
                                fontSize = 10.5.sp
                            )
                            if (revalRow != null) {
                                Text(
                                    text = "ارزش روز ردیف: ${PersianFormatters.formatCurrency(revalRow.revaluedFinalPrice)} ت",
                                    color = EmeraldGlow,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Complete Notes & Edit button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.cardElevated.copy(alpha = 0.75f))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "توضیحات و سوابق توافق:",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(CyanAccent.copy(alpha = 0.14f))
                        .clickable(onClick = onEditNotes)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("credit_edit_notes_btn_${credit.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "ویرایش توضیحات اعتبار",
                        tint = CyanAccent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "ویرایش توضیحات",
                        color = CyanAccent,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Text(
                text = credit.notes.ifBlank { "توضیحی ثبت نشده است — برای ثبت شرح روی «ویرایش توضیحات» بزنید." },
                color = if (credit.notes.isNotBlank()) colors.textPrimary else colors.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 17.sp
            )
        }

        // Consumed Audit Trail
        if (isConsumed) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(EmeraldGlow.copy(alpha = 0.09f))
                    .border(0.8.dp, EmeraldGlow.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "گزارش تسویه کامل در فاکتور جدید: ${credit.consumedInvoiceNumber} (${credit.consumedDateShamsi})",
                    color = EmeraldGlow,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                if (credit.todayGoldPrice18kUsed > 0L) {
                    Text(
                        text = "نرخ ۱۸ عیار روز تسویه: ${PersianFormatters.formatCurrency(credit.todayGoldPrice18kUsed)} تومان",
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = "مبلغ فاکتور جدید: ${PersianFormatters.formatCurrency(credit.newInvoiceFinalPrice)} ت | ارزش روز اعتبار: ${PersianFormatters.formatCurrency(credit.revaluedCreditAmount)} ت",
                    color = colors.textPrimary,
                    fontSize = 11.sp
                )
                val settlementText = when (credit.settlementDirection) {
                    CustomerCreditEntity.DIRECTION_CUSTOMER_PAYS ->
                        "مابه‌التفاوت پرداختی مشتری به فروشگاه: + ${PersianFormatters.formatCurrency(credit.netDifferenceAmount)} تومان"
                    CustomerCreditEntity.DIRECTION_STORE_REFUNDS -> {
                        if (credit.refundToCustomerMethod == "FIXED_TOMAN_CREDIT") {
                            buildString {
                                append("مازاد اعتبار منتقل‌شده به اعتبار تومانی مشتری: ${PersianFormatters.formatCurrency(credit.netDifferenceAmount)} تومان")
                                if (credit.refundToCustomerInfo.isNotBlank()) {
                                    append(" — ${credit.refundToCustomerInfo}")
                                }
                            }
                        } else {
                            val methodTitle = when (credit.refundToCustomerMethod) {
                                "CASH" -> "نقدی"
                                "BANK_TRANSFER" -> "واریز بانکی"
                                else -> credit.refundToCustomerMethod
                            }
                            buildString {
                                append("مازاد اعتبار عودت‌داده‌شده به مشتری: ${PersianFormatters.formatCurrency(credit.netDifferenceAmount)} تومان ($methodTitle)")
                                if (credit.refundToCustomerInfo.isNotBlank()) {
                                    append(" — ${credit.refundToCustomerInfo}")
                                }
                            }
                        }
                    }
                    else -> "تسویه دقیق صفر به صفر بدون ردوبدل وجه"
                }
                Text(
                    text = settlementText,
                    color = if (credit.settlementDirection == CustomerCreditEntity.DIRECTION_STORE_REFUNDS) GoldPrimary else EmeraldGlow,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Direct-Closed Audit Trail
        if (isDirectClosed) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(GoldPrimary.copy(alpha = 0.09f))
                    .border(0.8.dp, GoldPrimary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "تسویه و بستن مستقیم اعتبار${if (credit.consumedDateShamsi.isNotBlank()) " (${credit.consumedDateShamsi})" else ""}",
                    color = GoldPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = buildString {
                        append("روش تسویه: ${CustomerCreditCalculator.creditSettlementMethodLabel(credit.refundToCustomerMethod)}")
                        if (credit.netDifferenceAmount > 0L) {
                            append(" | مبلغ مبنا: ${PersianFormatters.formatCurrency(credit.netDifferenceAmount)} ت")
                        }
                    },
                    color = colors.textPrimary,
                    fontSize = 11.sp
                )
                if (credit.refundToCustomerInfo.isNotBlank()) {
                    Text(
                        text = "شرح تسویه: ${credit.refundToCustomerInfo}",
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Action buttons for active credits
        if (isActive) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onUseCredit,
                    colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color.Black),
                    shape = RoundedCornerShape(11.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("dossier_use_credit_btn_${credit.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.AddShoppingCart,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "استفاده در صدور فاکتور جدید",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onSettleAndCloseCredit,
                        border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldPrimary),
                        shape = RoundedCornerShape(11.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("dossier_settle_close_credit_btn_${credit.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "تسویه و بستن اعتبار",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "تسویه و بستن اعتبار",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isManualOrigin) {
                        OutlinedButton(
                            onClick = onCancelManualCredit,
                            border = BorderStroke(1.dp, RubyRed.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RubyRed),
                            shape = RoundedCornerShape(11.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .height(42.dp)
                                .testTag("dossier_cancel_manual_credit_btn_${credit.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Cancel,
                                contentDescription = "لغو اعتبار دستی",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("لغو", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerTabContent(
    dossier: CustomerFinancialDossier,
    selectedFilter: String,
    onFilterChange: (String) -> Unit
) {
    val filteredEntries = remember(dossier.ledgerEntries, selectedFilter) {
        when (selectedFilter) {
            "RECEIPTS" -> dossier.ledgerEntries.filter { it.type == CustomerLedgerEntryType.INVOICE_RECEIPT }
            "PAYOUTS" -> dossier.ledgerEntries.filter {
                it.type == CustomerLedgerEntryType.CREDIT_SURPLUS_REFUND ||
                    it.type == CustomerLedgerEntryType.VOID_CASH_REFUND ||
                    it.type == CustomerLedgerEntryType.STORE_BUY_FROM_CUSTOMER
            }
            "CREDITS" -> dossier.ledgerEntries.filter { it.type == CustomerLedgerEntryType.CREDIT_REGISTERED }
            else -> dossier.ledgerEntries
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Filter strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LedgerFilterPill("همه", selectedFilter == "ALL", CyanAccent, { onFilterChange("ALL") }, Modifier.weight(1f))
            LedgerFilterPill("دریافتی از مشتری", selectedFilter == "RECEIPTS", EmeraldGlow, { onFilterChange("RECEIPTS") }, Modifier.weight(1.3f))
            LedgerFilterPill("پرداختی به مشتری", selectedFilter == "PAYOUTS", GoldPrimary, { onFilterChange("PAYOUTS") }, Modifier.weight(1.3f))
            LedgerFilterPill("اعتبارها", selectedFilter == "CREDITS", CyanAccent, { onFilterChange("CREDITS") }, Modifier.weight(1f))
        }

        if (filteredEntries.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                DossierEmptyState(
                    icon = Icons.Default.History,
                    title = "تراکنش مالی در این بخش ثبت نشده است",
                    subtitle = "تمام دریافتی‌های فاکتورهای فروش، اعتبارهای ثبت‌شده، عودت وجوه و خریدهای طلا از این مشتری در اینجا نمایش داده می‌شوند."
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredEntries, key = { it.id }) { entry ->
                    LedgerEntryCard(entry = entry)
                }
            }
        }
    }
}

@Composable
private fun LedgerFilterPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else colors.cardBackground)
            .border(0.8.dp, if (selected) accent else colors.cardBorder, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) accent else colors.textSecondary,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LedgerEntryCard(entry: CustomerLedgerEntry) {
    val colors = LocalAppColors.current
    val (badgeText, badgeColor, icon) = when (entry.type) {
        CustomerLedgerEntryType.INVOICE_RECEIPT ->
            Triple("دریافتی از مشتری", EmeraldGlow, Icons.Default.ArrowDownward)
        CustomerLedgerEntryType.CREDIT_REGISTERED ->
            Triple("ثبت اعتبار خرید", CyanAccent, Icons.Default.AccountBalanceWallet)
        CustomerLedgerEntryType.CREDIT_SURPLUS_REFUND ->
            Triple("عودت مازاد اعتبار به مشتری", GoldPrimary, Icons.Default.ArrowUpward)
        CustomerLedgerEntryType.VOID_CASH_REFUND ->
            Triple("استرداد وجه به مشتری", RubyRed, Icons.Default.ArrowUpward)
        CustomerLedgerEntryType.STORE_BUY_FROM_CUSTOMER ->
            Triple("پرداخت خرید طلا از مشتری", GoldPrimary, Icons.Default.ArrowUpward)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.cardBackground)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(badgeColor.copy(alpha = 0.14f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Icon(icon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(13.dp))
                Text(badgeText, color = badgeColor, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "${entry.dateShamsi} | #${entry.invoiceNumber}",
                color = colors.textSecondary,
                fontSize = 10.5.sp
            )
        }

        Text(
            text = entry.title,
            color = colors.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold
        )
        if (entry.subtitle.isNotBlank()) {
            Text(
                text = entry.subtitle,
                color = colors.textSecondary,
                fontSize = 11.sp
            )
        }

        HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.7.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "روش: ${entry.methodLabel}",
                color = colors.textSecondary,
                fontSize = 11.sp
            )
            val amountPrefix = when (entry.type) {
                CustomerLedgerEntryType.INVOICE_RECEIPT -> "+ "
                CustomerLedgerEntryType.VOID_CASH_REFUND,
                CustomerLedgerEntryType.CREDIT_SURPLUS_REFUND,
                CustomerLedgerEntryType.STORE_BUY_FROM_CUSTOMER -> "- "
                CustomerLedgerEntryType.CREDIT_REGISTERED -> ""
            }
            Text(
                text = "$amountPrefix${PersianFormatters.formatCurrency(entry.primaryAmount)} تومان",
                color = badgeColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        if (entry.remainingDebtAmount > 0L) {
            Text(
                text = "مانده بدهی این فاکتور: ${PersianFormatters.formatCurrency(entry.remainingDebtAmount)} تومان",
                color = RubyRed,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (entry.accountOrNotes.isNotBlank()) {
            Text(
                text = "شرح / حساب: ${entry.accountOrNotes}",
                color = colors.textSecondary,
                fontSize = 10.5.sp
            )
        }
    }
}

@Composable
private fun InvoicesAndAccountsTabContent(
    dossier: CustomerFinancialDossier,
    bankAccounts: List<CustomerBankAccount>
) {
    val colors = LocalAppColors.current

    if (bankAccounts.isEmpty() && dossier.customerInvoices.isEmpty()) {
        DossierEmptyState(
            icon = Icons.Default.ReceiptLong,
            title = "فاکتور یا حساب بانکی ثبت‌شده‌ای وجود ندارد",
            subtitle = "فاکتورهای صادرشده و حساب‌های بانکی ثبت‌شده برای این مشتری در اینجا نمایش داده می‌شوند."
        )
        return
    }

    var invoiceTypeFilter by remember { mutableStateOf("ALL") }
    val sellCount = remember(dossier.customerInvoices) {
        dossier.customerInvoices.count { it.invoiceType != "BUY" }
    }
    val buyCount = remember(dossier.customerInvoices) {
        dossier.customerInvoices.count { it.invoiceType == "BUY" }
    }
    val displayedInvoices = remember(dossier.customerInvoices, invoiceTypeFilter) {
        when (invoiceTypeFilter) {
            "SELL" -> dossier.customerInvoices.filter { it.invoiceType != "BUY" }
            "BUY" -> dossier.customerInvoices.filter { it.invoiceType == "BUY" }
            else -> dossier.customerInvoices
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (bankAccounts.isNotEmpty()) {
            item {
                Text(
                    text = "حساب‌های بانکی ثبت‌شده مشتری (${PersianFormatters.toPersianDigits(bankAccounts.size.toString())}):",
                    color = GoldPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            items(bankAccounts) { acc ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardBackground)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                        Text(acc.bankName.ifBlank { "حساب بانکی" }, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    if (acc.cardNumber.isNotBlank()) {
                        Text("شماره کارت: ${PersianFormatters.toPersianDigits(acc.cardNumber)}", color = colors.textSecondary, fontSize = 11.sp)
                    }
                    if (acc.accountNumber.isNotBlank()) {
                        Text("شماره حساب: ${PersianFormatters.toPersianDigits(acc.accountNumber)}", color = colors.textSecondary, fontSize = 11.sp)
                    }
                    if (acc.shabaNumber.isNotBlank()) {
                        Text("شماره شبا: ${PersianFormatters.toPersianDigits(acc.shabaNumber)}", color = colors.textSecondary, fontSize = 11.sp)
                    }
                }
            }
        }

        if (dossier.customerInvoices.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "تاریخچه فاکتورهای مشتری (${PersianFormatters.toPersianDigits(dossier.customerInvoices.size.toString())}):",
                        color = CyanAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LedgerFilterPill(
                            label = "همه (${PersianFormatters.toPersianDigits(dossier.customerInvoices.size.toString())})",
                            selected = invoiceTypeFilter == "ALL",
                            accent = CyanAccent,
                            onClick = { invoiceTypeFilter = "ALL" },
                            modifier = Modifier.weight(1f)
                        )
                        LedgerFilterPill(
                            label = "فروش به مشتری (${PersianFormatters.toPersianDigits(sellCount.toString())})",
                            selected = invoiceTypeFilter == "SELL",
                            accent = EmeraldGlow,
                            onClick = { invoiceTypeFilter = "SELL" },
                            modifier = Modifier.weight(1.3f)
                        )
                        LedgerFilterPill(
                            label = "خرید از مشتری (${PersianFormatters.toPersianDigits(buyCount.toString())})",
                            selected = invoiceTypeFilter == "BUY",
                            accent = GoldPrimary,
                            onClick = { invoiceTypeFilter = "BUY" },
                            modifier = Modifier.weight(1.3f)
                        )
                    }
                }
            }
            items(displayedInvoices, key = { it.id }) { inv ->
                val isBuy = inv.invoiceType == "BUY"
                val isCreditVoid = inv.isVoided && RefundReceipt.fromJson(inv.refundReceiptJson)?.refundMethod == "STORE_CREDIT"
                val badgeLabel = when {
                    isBuy -> "خرید از مشتری"
                    inv.isVoided && inv.replacedByInvoiceNumber.isNotBlank() && isCreditVoid ->
                        "باطل (اعتبار) • جایگزین ${PersianFormatters.toPersianDigits(inv.replacedByInvoiceNumber)}"
                    inv.isVoided && inv.replacedByInvoiceNumber.isNotBlank() ->
                        "باطل (مرجوعی) • جایگزین ${PersianFormatters.toPersianDigits(inv.replacedByInvoiceNumber)}"
                    isCreditVoid -> "باطل‌شده (ثبت اعتبار خرید)"
                    inv.isVoided -> "باطل‌شده (عودت وجه)"
                    inv.replacesInvoiceNumber.isNotBlank() ->
                        "جایگزین ${PersianFormatters.toPersianDigits(inv.replacesInvoiceNumber)}"
                    inv.appliedCreditAmount > 0L -> "فروش با اعتبار خرید"
                    !inv.isSettled -> "اقساطی / بدهکار"
                    else -> "فروش قطعی"
                }
                val badgeColor = when {
                    isBuy -> GoldPrimary
                    isCreditVoid -> CyanAccent
                    inv.isVoided -> RubyRed
                    !inv.isSettled -> Color(0xFFF59E0B)
                    inv.replacesInvoiceNumber.isNotBlank() -> CyanAccent
                    else -> EmeraldGlow
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardBackground)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                        .padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${inv.invoiceNumber} — ${inv.itemTitle}",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeColor.copy(alpha = 0.14f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(badgeLabel, color = badgeColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${inv.dateShamsi} | وزن: ${PersianFormatters.formatWeight(inv.netGoldWeight)} گرم",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "${PersianFormatters.formatCurrency(inv.finalPrice)} ت",
                            color = GoldPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DossierEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 36.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.45f),
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 11.5.sp,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )
        }
    }
}
