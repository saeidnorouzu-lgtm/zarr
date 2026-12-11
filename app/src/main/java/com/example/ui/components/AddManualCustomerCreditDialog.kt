package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import com.example.data.model.CoinType
import com.example.data.model.GoldType
import com.example.data.model.MarketItem
import com.example.data.model.MarketSymbols
import com.example.data.preferences.SellerProfilePreferences
import com.example.data.util.CustomerCreditCalculator
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.RubyRed
import com.example.ui.theme.glassBorderBrush

/**
 * مودال ثبت دستی اعتبار خرید در پرونده مشتری (پشتیبانی از اعتبار طلایی بر پایه وزن و نرخ روز یا اعتبار ثابت تومانی)
 */
@Composable
fun AddManualCustomerCreditDialog(
    customer: CustomerEntity,
    default18kPrice: Long,
    categories: List<String> = listOf("النگو", "انگشتر", "دستبند", "زنجیر", "مدال", "گوشواره", "پابند", "آبشده", "سکه", "شمش"),
    marketItems: List<MarketItem> = emptyList(),
    systemBottomInset: Dp = 0.dp,
    onSubmitGoldCredit: (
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
    ) -> Unit,
    onSubmitFixedTomanCredit: (
        originType: String,
        fixedAmount: Long,
        paymentMethod: String,
        receiptDateShamsi: String,
        paymentTargetInfo: String,
        trackingCode: String,
        notes: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val effectiveBottomInset = maxOf(systemBottomInset + 28.dp, navBottom + 28.dp, 80.dp)
    val colors = LocalAppColors.current
    val context = LocalContext.current

    var selectedKind by remember { mutableStateOf(CustomerCreditEntity.KIND_GOLD_WEIGHT) }

    val availableCategories = remember(categories) {
        categories.ifEmpty {
            listOf("النگو", "انگشتر", "دستبند", "زنجیر", "مدال", "گوشواره", "پابند", "آبشده", "سکه", "شمش")
        }
    }
    val initialCategory = availableCategories.firstOrNull() ?: "انگشتر"

    // Gold-weight states (aligned 1-to-1 with AddGoldItemDialog)
    var selectedCategory by remember(availableCategories) { mutableStateOf(initialCategory) }
    var selectedCoinType by remember { mutableStateOf(CoinType.EMAMI) }
    var itemTitleInput by remember { mutableStateOf(initialCategory) }
    var quantityInput by remember { mutableStateOf("1") }
    var caratInput by remember { mutableStateOf("750") }
    var grossWeightInput by remember { mutableStateOf("") }
    var stoneDeductionInput by remember { mutableStateOf("") }
    var wagePercentInput by remember { mutableStateOf("8") }
    var profitPercentInput by remember { mutableStateOf("7") }
    var taxPercentInput by remember { mutableStateOf("0") }
    var accessoriesInput by remember { mutableStateOf("") }
    var discountInput by remember { mutableStateOf("") }
    var base18kInput by remember(default18kPrice) {
        mutableStateOf(if (default18kPrice > 0L) PersianFormatters.formatCurrency(default18kPrice) else "")
    }

    // Fixed-Toman states (ثبت بیعانه / وجه دریافتی جدید)
    val storePosDevices = remember { SellerProfilePreferences.getPosDevices(context) }
    val storeBankAccounts = remember { SellerProfilePreferences.getBankAccounts(context) }
    val storeDepositAccounts = remember(storeBankAccounts) {
        val withAccounts = storeBankAccounts.filter {
            it.effectiveAccountNumber.isNotBlank() || it.effectiveShabaNumber.isNotBlank()
        }
        withAccounts.ifEmpty { storeBankAccounts }
    }
    val storeCardAccounts = remember(storeBankAccounts) {
        val withCards = storeBankAccounts.filter { it.effectiveCardNumber.isNotBlank() }
        withCards.ifEmpty { storeBankAccounts }
    }

    var fixedAmountInput by remember { mutableStateOf("") }
    var manualPaymentMethod by remember { mutableStateOf("CASH") } // "CASH", "POS", "DEPOSIT", "CARD_TO_CARD"
    var receiptDateShamsi by remember { mutableStateOf(PersianFormatters.getCurrentShamsiDate()) }
    var selectedPosDevice by remember(storePosDevices) {
        mutableStateOf(storePosDevices.firstOrNull { it.isDefault } ?: storePosDevices.firstOrNull())
    }
    var isPosDropdownExpanded by remember { mutableStateOf(false) }
    var selectedStoreBankAccount by remember(storeDepositAccounts) {
        mutableStateOf(storeDepositAccounts.firstOrNull { it.isDefault } ?: storeDepositAccounts.firstOrNull())
    }
    var isBankDropdownExpanded by remember { mutableStateOf(false) }
    var selectedStoreCardAccount by remember(storeCardAccounts) {
        mutableStateOf(storeCardAccounts.firstOrNull { it.isDefault } ?: storeCardAccounts.firstOrNull())
    }
    var isCardDropdownExpanded by remember { mutableStateOf(false) }
    var trackingCodeInput by remember { mutableStateOf("") }

    // Shared
    var notesInput by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val isAbshodeh = selectedCategory == "شمش" || selectedCategory == "طلا آبشده" || selectedCategory == "آبشده" ||
        itemTitleInput.contains("آبشده") || itemTitleInput.contains("شمش")
    val isCoinCategory = selectedCategory == "سکه" || selectedCategory.contains("سکه") || selectedCategory.contains("پارسیان")
    val isParsianCoin = (isCoinCategory && selectedCoinType == CoinType.PARSIAN) ||
        selectedCategory.contains("پارسیان")
    val isBankCoin = isCoinCategory && !isParsianCoin

    val showStoneWeightAndAccessories = !isAbshodeh && !isCoinCategory
    val showCaratInput = !isCoinCategory
    val showGrossWeight = !isBankCoin
    val showNetWeightBanner = !isBankCoin

    val resolvedGoldType = remember(selectedCategory, itemTitleInput) {
        resolveCreditGoldTypeFromCategory(selectedCategory, itemTitleInput)
    }

    val parsedQty = PersianFormatters.normalizeToEnglishDigits(quantityInput).trim().toIntOrNull() ?: 0
    val parsedGrossWeight = PersianFormatters.parseAmount(grossWeightInput)
    val parsedStone = if (showStoneWeightAndAccessories) PersianFormatters.parseAmount(stoneDeductionInput) else 0.0
    val parsedCarat = if (isParsianCoin) {
        750
    } else if (isBankCoin) {
        900
    } else {
        PersianFormatters.normalizeToEnglishDigits(caratInput).toIntOrNull()?.coerceAtLeast(1)
            ?: resolvedGoldType.defaultCarat
    }
    val parsedWagePct = if (!isCoinCategory) PersianFormatters.parseAmount(wagePercentInput) else 0.0
    val parsedProfitPct = PersianFormatters.parseAmount(profitPercentInput)
    val parsedTaxPct = if (!isCoinCategory) PersianFormatters.parseAmount(taxPercentInput) else 0.0
    val parsedAccessories = if (showStoneWeightAndAccessories) PersianFormatters.parseToman(accessoriesInput) else 0L
    val parsedDiscount = PersianFormatters.parseToman(discountInput)
    val parsedBase18k = PersianFormatters.parseToman(base18kInput)
    val parsedFixedToman = PersianFormatters.parseToman(fixedAmountInput)

    val effectiveSubmissionTitle = remember(selectedCategory, itemTitleInput, isParsianCoin) {
        val raw = itemTitleInput.trim()
        when {
            selectedCategory == "شمش" && !raw.contains("شمش") ->
                if (raw.isEmpty()) "شمش" else "شمش $raw"
            isParsianCoin && !raw.contains("پارسیان") ->
                if (raw.isEmpty()) "سکه پارسیان" else "سکه پارسیان - $raw"
            raw.isEmpty() -> selectedCategory
            else -> raw
        }
    }

    val previewGoldItem = remember(
        effectiveSubmissionTitle,
        resolvedGoldType,
        selectedCoinType,
        isCoinCategory,
        parsedCarat,
        parsedGrossWeight,
        parsedStone,
        parsedWagePct,
        parsedProfitPct,
        parsedTaxPct,
        parsedAccessories,
        parsedDiscount,
        parsedBase18k,
        parsedQty
    ) {
        CustomerCreditCalculator.buildManualGoldItem(
            title = effectiveSubmissionTitle,
            goldType = resolvedGoldType,
            carat = parsedCarat,
            grossWeight = parsedGrossWeight,
            stoneDeduction = parsedStone,
            wagePercent = parsedWagePct,
            profitPercent = parsedProfitPct,
            taxPercent = parsedTaxPct,
            accessoriesPrice = parsedAccessories,
            discountAmount = parsedDiscount,
            base18kPrice = parsedBase18k,
            count = parsedQty.coerceAtLeast(1),
            coinTypeKey = if (isCoinCategory) selectedCoinType.name else ""
        )
    }

    val isWeightEmptyOrZero = if (showGrossWeight) {
        grossWeightInput.trim().isEmpty() || parsedGrossWeight <= 0.0 || previewGoldItem.netWeight <= 0.0
    } else {
        parsedGrossWeight <= 0.0
    }
    val isQtyZeroOrLess = quantityInput.trim().isEmpty() || parsedQty <= 0
    val isGoldSubmitEnabled = !isWeightEmptyOrZero && !isQtyZeroOrLess
    val isFixedTomanSubmitEnabled = fixedAmountInput.trim().isNotEmpty() && parsedFixedToman > 0L
    val isSubmitButtonEnabled = if (selectedKind == CustomerCreditEntity.KIND_GOLD_WEIGHT) {
        isGoldSubmitEnabled
    } else {
        isFixedTomanSubmitEnabled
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
                        .fillMaxHeight(0.88f)
                        .border(
                            width = if (colors.isGlass) 1.2.dp else 1.dp,
                            brush = if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder),
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* absorb clicks */ },
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
                    color = colors.cardElevated,
                    tonalElevation = 12.dp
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
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(CyanAccent.copy(alpha = 0.16f))
                                        .border(1.dp, CyanAccent.copy(alpha = 0.45f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = CyanAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ثبت دستی اعتبار خرید",
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "مشتری: ${customer.name}",
                                        color = colors.textSecondary,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

                        HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

                        // Scrollable Form Body
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // 1. Kind selector (GOLD_WEIGHT vs FIXED_TOMAN) inside unified outer card
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colors.cardBackground)
                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "نوع اعتبار خرید:",
                                    color = colors.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ManualCreditOptionChip(
                                        title = "اعتبار طلایی (به نرخ روز)",
                                        subtitle = "وابسته به وزن، عیار و اجرت",
                                        icon = Icons.Default.Scale,
                                        selected = selectedKind == CustomerCreditEntity.KIND_GOLD_WEIGHT,
                                        accentColor = CyanAccent,
                                        onClick = {
                                            selectedKind = CustomerCreditEntity.KIND_GOLD_WEIGHT
                                            validationError = null
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("manual_credit_mode_gold")
                                    )
                                    ManualCreditOptionChip(
                                        title = "اعتبار ثابت تومانی",
                                        subtitle = "مبلغ ریالی/تومانی ثابت",
                                        icon = Icons.Default.MonetizationOn,
                                        selected = selectedKind == CustomerCreditEntity.KIND_FIXED_TOMAN,
                                        accentColor = GoldPrimary,
                                        onClick = {
                                            selectedKind = CustomerCreditEntity.KIND_FIXED_TOMAN
                                            validationError = null
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("manual_credit_mode_toman")
                                    )
                                }
                            }

                            if (selectedKind == CustomerCreditEntity.KIND_GOLD_WEIGHT) {
                                // 1. دسته‌بندی طلا (کاملاً هماهنگ با بخش ثبت ورود قطعه طلا به انبار)
                                Text(
                                    text = "دسته‌بندی طلا:",
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    availableCategories.forEach { cat ->
                                        val isSel = selectedCategory == cat
                                        FilterChip(
                                            selected = isSel,
                                            onClick = {
                                                val wasCoinCat = isCoinCategory
                                                selectedCategory = cat
                                                validationError = null
                                                when {
                                                    cat.contains("پارسیان") -> {
                                                        selectedCoinType = CoinType.PARSIAN
                                                        itemTitleInput = "سکه پارسیان"
                                                        grossWeightInput = "1.0"
                                                        caratInput = "750"
                                                        wagePercentInput = "0"
                                                        taxPercentInput = "0"
                                                        stoneDeductionInput = ""
                                                        accessoriesInput = ""
                                                        if (default18kPrice > 0L) {
                                                            base18kInput = PersianFormatters.formatCurrency(default18kPrice)
                                                        }
                                                    }
                                                    cat == "سکه" || cat.contains("سکه") -> {
                                                        selectedCoinType = CoinType.EMAMI
                                                        itemTitleInput = "سکه تمام امامی"
                                                        grossWeightInput = "8.133"
                                                        caratInput = "900"
                                                        wagePercentInput = "0"
                                                        taxPercentInput = "0"
                                                        stoneDeductionInput = ""
                                                        accessoriesInput = ""
                                                        val coinRate = CoinType.resolveMarketPrice(
                                                            coinType = CoinType.EMAMI,
                                                            marketItems = marketItems,
                                                            fallback18kPrice = default18kPrice
                                                        )
                                                        if (coinRate > 0L) {
                                                            base18kInput = PersianFormatters.formatCurrency(coinRate)
                                                        }
                                                    }
                                                    cat == "شمش" -> {
                                                        caratInput = "999"
                                                        itemTitleInput = "شمش ۲۴ عیار (۹۹۹)"
                                                        wagePercentInput = "0"
                                                        taxPercentInput = "0"
                                                        stoneDeductionInput = ""
                                                        accessoriesInput = ""
                                                        if (wasCoinCat || grossWeightInput == "8.133") {
                                                            grossWeightInput = ""
                                                        }
                                                        if (wasCoinCat && default18kPrice > 0L) {
                                                            base18kInput = PersianFormatters.formatCurrency(default18kPrice)
                                                        }
                                                    }
                                                    cat == "آبشده" || cat == "طلا آبشده" -> {
                                                        itemTitleInput = cat
                                                        caratInput = "750"
                                                        wagePercentInput = "0"
                                                        taxPercentInput = "0"
                                                        stoneDeductionInput = ""
                                                        accessoriesInput = ""
                                                        if (wasCoinCat) {
                                                            grossWeightInput = ""
                                                            if (default18kPrice > 0L) {
                                                                base18kInput = PersianFormatters.formatCurrency(default18kPrice)
                                                            }
                                                        }
                                                    }
                                                    else -> {
                                                        itemTitleInput = cat
                                                        caratInput = "750"
                                                        if (wagePercentInput == "0" || wagePercentInput.isBlank()) {
                                                            wagePercentInput = "8"
                                                        }
                                                        if (wasCoinCat) {
                                                            grossWeightInput = ""
                                                            if (default18kPrice > 0L) {
                                                                base18kInput = PersianFormatters.formatCurrency(default18kPrice)
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            label = { Text(cat, fontSize = 11.5.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = CyanAccent.copy(alpha = 0.22f),
                                                selectedLabelColor = CyanAccent
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = isSel,
                                                borderColor = if (isSel) CyanAccent else colors.cardBorder,
                                                borderWidth = 1.2.dp
                                            )
                                        )
                                    }
                                }

                                // 2. زیرانتخابگر نوع سکه با پر کردن خودکار وزن، عیار و نرخ سکه
                                if (isCoinCategory) {
                                    Text(
                                        text = "نوع سکه:",
                                        color = colors.textPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val coinList = listOf(
                                        Triple(CoinType.EMAMI, "سکه تمام امامی", "8.133"),
                                        Triple(CoinType.BAHAR_AZADI, "سکه بهار آزادی", "8.133"),
                                        Triple(CoinType.HALF_COIN, "نیم سکه بهار آزادی", "4.066"),
                                        Triple(CoinType.QUARTER_COIN, "ربع سکه بهار آزادی", "2.033"),
                                        Triple(CoinType.GRAM_COIN, "سکه گرمی", "1.016"),
                                        Triple(CoinType.PARSIAN, "سکه پارسیان", "1.0")
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        coinList.forEach { (coinTypeOption, coinName, defaultW) ->
                                            val isSel = selectedCoinType == coinTypeOption
                                            FilterChip(
                                                selected = isSel,
                                                onClick = {
                                                    selectedCoinType = coinTypeOption
                                                    itemTitleInput = coinName
                                                    grossWeightInput = defaultW
                                                    caratInput = coinTypeOption.carat.toString()
                                                    validationError = null
                                                    if (coinTypeOption == CoinType.PARSIAN) {
                                                        if (default18kPrice > 0L) {
                                                            base18kInput = PersianFormatters.formatCurrency(default18kPrice)
                                                        }
                                                    } else {
                                                        val coinRate = CoinType.resolveMarketPrice(
                                                            coinType = coinTypeOption,
                                                            marketItems = marketItems,
                                                            fallback18kPrice = default18kPrice
                                                        )
                                                        if (coinRate > 0L) {
                                                            base18kInput = PersianFormatters.formatCurrency(coinRate)
                                                        }
                                                    }
                                                },
                                                label = { Text(coinName, fontSize = 11.sp) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = GoldPrimary.copy(alpha = 0.25f),
                                                    selectedLabelColor = GoldPrimary
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    enabled = true,
                                                    selected = isSel,
                                                    borderColor = if (isSel) GoldPrimary else colors.cardBorder,
                                                    borderWidth = 1.2.dp
                                                )
                                            )
                                        }
                                    }
                                }

                                // 3. زیرانتخابگر عیار شمش
                                if (selectedCategory == "شمش") {
                                    Text(
                                        text = "عیار شمش:",
                                        color = colors.textPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf("۲۴ عیار (۹۹۹)" to "999", "۱۸ عیار (۷۵۰)" to "750").forEach { (label, cValue) ->
                                            val isSel = caratInput == cValue
                                            FilterChip(
                                                selected = isSel,
                                                onClick = {
                                                    caratInput = cValue
                                                    if (itemTitleInput.isBlank() || itemTitleInput.startsWith("شمش")) {
                                                        itemTitleInput = "شمش $label"
                                                    }
                                                },
                                                label = { Text(label, fontSize = 11.5.sp) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = GoldPrimary.copy(alpha = 0.25f),
                                                    selectedLabelColor = GoldPrimary
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    enabled = true,
                                                    selected = isSel,
                                                    borderColor = if (isSel) GoldPrimary else colors.cardBorder,
                                                    borderWidth = 1.2.dp
                                                )
                                            )
                                        }
                                    }
                                }

                                // 4. عنوان / مدل قطعه (برای سکه بانکی مخفی است)
                                if (!isBankCoin) {
                                    ManualCreditTextField(
                                        value = itemTitleInput,
                                        onValueChange = { itemTitleInput = it },
                                        label = if (isParsianCoin) {
                                            "عنوان / عیار پارسیان (مثلاً پارسیان ۵۰۰ سوت)"
                                        } else {
                                            "عنوان / شرح قطعه طلای اعتبار"
                                        },
                                        placeholder = "مثلاً النگو ۱۸ عیار یا اعتبار طلایی توافقی",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("manual_credit_gold_title_input")
                                    )
                                }

                                // 5. تعداد  -  وزن (یا اسپینر پارسیان/شمش)  -  عیار
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    InventoryQuantityField(
                                        value = quantityInput,
                                        onValueChange = {
                                            quantityInput = it
                                            validationError = null
                                        },
                                        label = "تعداد *",
                                        minQuantity = 0,
                                        modifier = Modifier
                                            .weight(1.05f)
                                            .testTag("manual_credit_quantity_input")
                                    )

                                    if (showGrossWeight) {
                                        if (isParsianCoin) {
                                            ParsianWeightSpinner(
                                                selectedWeightInput = grossWeightInput,
                                                onWeightSelected = {
                                                    grossWeightInput = it
                                                    validationError = null
                                                },
                                                isError = isWeightEmptyOrZero,
                                                modifier = Modifier
                                                    .weight(1.4f)
                                                    .testTag("manual_credit_parsian_spinner")
                                            )
                                        } else if (selectedCategory == "شمش") {
                                            IngotWeightSpinner(
                                                selectedWeightInput = grossWeightInput,
                                                onWeightSelected = {
                                                    grossWeightInput = it
                                                    validationError = null
                                                },
                                                isError = isWeightEmptyOrZero,
                                                modifier = Modifier
                                                    .weight(1.4f)
                                                    .testTag("manual_credit_ingot_spinner")
                                            )
                                        } else {
                                            ManualCreditTextField(
                                                value = grossWeightInput,
                                                onValueChange = {
                                                    grossWeightInput = PersianFormatters.sanitizeDecimalInput(it)
                                                    validationError = null
                                                },
                                                label = "وزن ناخالص (گرم)*",
                                                placeholder = "مثلاً 8",
                                                keyboardType = KeyboardType.Decimal,
                                                modifier = Modifier
                                                    .weight(1.25f)
                                                    .testTag("manual_credit_gross_weight_input")
                                            )
                                        }
                                    }

                                    if (showCaratInput) {
                                        ManualCreditTextField(
                                            value = caratInput,
                                            onValueChange = {
                                                caratInput = PersianFormatters.normalizeToEnglishDigits(it).filter { ch -> ch.isDigit() }
                                            },
                                            label = "عیار",
                                            placeholder = "750",
                                            keyboardType = KeyboardType.Number,
                                            modifier = Modifier.weight(0.8f)
                                        )
                                    }
                                }

                                // 6. کسر سنگ و متعلقات (برای آبشده، شمش و سکه مخفی است)
                                if (showStoneWeightAndAccessories) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ManualCreditTextField(
                                            value = stoneDeductionInput,
                                            onValueChange = {
                                                stoneDeductionInput = PersianFormatters.sanitizeDecimalInput(it)
                                                validationError = null
                                            },
                                            label = "کسر سنگ (گرم)",
                                            placeholder = "0",
                                            keyboardType = KeyboardType.Decimal,
                                            modifier = Modifier.weight(1f)
                                        )
                                        ManualCreditTextField(
                                            value = accessoriesInput,
                                            onValueChange = { raw ->
                                                val digits = PersianFormatters.normalizeToEnglishDigits(raw)
                                                    .replace(",", "").filter { it.isDigit() }
                                                val p = digits.toLongOrNull()
                                                accessoriesInput = if (p != null) PersianFormatters.formatCurrency(p) else digits
                                            },
                                            label = "متعلقات (تومان)",
                                            placeholder = "0",
                                            keyboardType = KeyboardType.Number,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                // 7. بنر زنده وزن خالص (برای سکه بانکی مخفی است)
                                if (showNetWeightBanner) {
                                    val safeBannerQty = parsedQty.coerceAtLeast(0)
                                    val displayBannerWeight = if (isParsianCoin || selectedCategory == "شمش") {
                                        parsedGrossWeight * safeBannerQty
                                    } else {
                                        (parsedGrossWeight - parsedStone).coerceAtLeast(0.0)
                                    }
                                    val converted750 = if (isAbshodeh && parsedCarat > 0) {
                                        (displayBannerWeight * parsedCarat) / 750.0
                                    } else null
                                    val formulaSubtitle = if ((isParsianCoin || selectedCategory == "شمش") && safeBannerQty > 0) {
                                        "${PersianFormatters.toPersianDigits(safeBannerQty.toString())} عدد × ${PersianFormatters.formatWeight(parsedGrossWeight)} گرم"
                                    } else null

                                    CalculatedNetWeightBanner(
                                        calculatedNetWeight = displayBannerWeight,
                                        formulaSubtitle = formulaSubtitle,
                                        convertedWeight750 = converted750
                                    )
                                }

                                // 8. اجرت ساخت، سود فروشگاه، ارزش افزوده و کسر/تخفیف
                                if (!isCoinCategory) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ManualCreditTextField(
                                            value = wagePercentInput,
                                            onValueChange = {
                                                wagePercentInput = PersianFormatters.sanitizeDecimalInput(it)
                                            },
                                            label = "اجرت ساخت (٪)",
                                            placeholder = "8",
                                            keyboardType = KeyboardType.Decimal,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("manual_credit_wage_input")
                                        )
                                        ManualCreditTextField(
                                            value = profitPercentInput,
                                            onValueChange = {
                                                profitPercentInput = PersianFormatters.sanitizeDecimalInput(it)
                                            },
                                            label = "سود فروشگاه (٪)",
                                            placeholder = "7",
                                            keyboardType = KeyboardType.Decimal,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("manual_credit_profit_input")
                                        )
                                        ManualCreditTextField(
                                            value = taxPercentInput,
                                            onValueChange = {
                                                taxPercentInput = PersianFormatters.sanitizeDecimalInput(it)
                                            },
                                            label = "مالیات (٪)",
                                            placeholder = "0",
                                            keyboardType = KeyboardType.Decimal,
                                            modifier = Modifier.weight(0.9f)
                                        )
                                    }

                                    ManualCreditTextField(
                                        value = discountInput,
                                        onValueChange = { raw ->
                                            val digits = PersianFormatters.normalizeToEnglishDigits(raw)
                                                .replace(",", "").filter { it.isDigit() }
                                            val p = digits.toLongOrNull()
                                            discountInput = if (p != null) PersianFormatters.formatCurrency(p) else digits
                                        },
                                        label = "کسر / تخفیف (تومان)",
                                        placeholder = "0",
                                        keyboardType = KeyboardType.Number,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("manual_credit_discount_input")
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ManualCreditTextField(
                                            value = profitPercentInput,
                                            onValueChange = {
                                                profitPercentInput = PersianFormatters.sanitizeDecimalInput(it)
                                            },
                                            label = "سود فروشگاه (٪)",
                                            placeholder = "7",
                                            keyboardType = KeyboardType.Decimal,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("manual_credit_profit_input")
                                        )
                                        ManualCreditTextField(
                                            value = discountInput,
                                            onValueChange = { raw ->
                                                val digits = PersianFormatters.normalizeToEnglishDigits(raw)
                                                    .replace(",", "").filter { it.isDigit() }
                                                val p = digits.toLongOrNull()
                                                discountInput = if (p != null) PersianFormatters.formatCurrency(p) else digits
                                            },
                                            label = "کسر / تخفیف (تومان)",
                                            placeholder = "0",
                                            keyboardType = KeyboardType.Number,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("manual_credit_discount_input")
                                        )
                                    }
                                }

                                ManualCreditTextField(
                                    value = base18kInput,
                                    onValueChange = { raw ->
                                        val digits = PersianFormatters.normalizeToEnglishDigits(raw)
                                            .replace(",", "").filter { it.isDigit() }
                                        val p = digits.toLongOrNull()
                                        base18kInput = if (p != null) PersianFormatters.formatCurrency(p) else digits
                                    },
                                    label = if (isBankCoin) "نرخ روز واحد سکه (تومان)" else "نرخ مبنای ۱۸ عیار (تومان)",
                                    placeholder = "نرخ امروز",
                                    keyboardType = KeyboardType.Number,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // Live Preview Card for Gold-Weight Credit
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(CyanAccent.copy(alpha = 0.09f))
                                        .border(1.dp, CyanAccent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "پیش‌نمایش مشخصات اعتبار طلایی:",
                                        color = CyanAccent,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isBankCoin) {
                                            "${itemTitleInput} | تعداد: ${PersianFormatters.toPersianDigits(parsedQty.coerceAtLeast(0).toString())} عدد"
                                        } else {
                                            "وزن خالص محفوظ: ${PersianFormatters.formatWeight(if (parsedQty > 0) previewGoldItem.netWeight else 0.0)} گرم ($selectedCategory - عیار ${PersianFormatters.toPersianDigits(parsedCarat.toString())})"
                                        },
                                        color = colors.textPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (parsedBase18k > 0L && isGoldSubmitEnabled) {
                                        Text(
                                            text = "ارزش معادل با نرخ فعلی: ${PersianFormatters.formatCurrency(previewGoldItem.finalPrice)} تومان",
                                            color = EmeraldGlow,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    if (!isGoldSubmitEnabled) {
                                        Text(
                                            text = when {
                                                isQtyZeroOrLess -> "برای فعال‌شدن دکمه ثبت، تعداد باید بیشتر از صفر باشد."
                                                else -> "برای فعال‌شدن دکمه ثبت، وزن معتبر بیشتر از صفر انتخاب یا وارد کنید."
                                            },
                                            color = RubyRed,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    } else {
                                        Text(
                                            text = "نکته: هنگام صدور فاکتور جدید، ارزش این اعتبار بر اساس نرخ لحظه‌ای طلا در همان روز محاسبه می‌شود.",
                                            color = colors.textSecondary,
                                            fontSize = 10.sp,
                                            lineHeight = 15.sp
                                        )
                                    }
                                }
                            } else {
                                // Fixed-Toman Mode: ثبت دریافت بیعانه / وجه جدید از مشتری
                                ManualCreditTextField(
                                    value = fixedAmountInput,
                                    onValueChange = { raw ->
                                        val digits = PersianFormatters.normalizeToEnglishDigits(raw)
                                            .replace(",", "").filter { it.isDigit() }
                                        val p = digits.toLongOrNull()
                                        fixedAmountInput = if (p != null) PersianFormatters.formatCurrency(p) else digits
                                        validationError = null
                                    },
                                    label = "مبلغ بیعانه / وجه دریافتی جدید (تومان)*",
                                    placeholder = "مثلاً 10,000,000",
                                    keyboardType = KeyboardType.Number,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("manual_credit_toman_amount_input")
                                )

                                Text(
                                    text = "روش دریافت بیعانه / وجه از مشتری:",
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SmallSelectPill(
                                            text = "نقدی",
                                            selected = manualPaymentMethod == "CASH",
                                            accent = EmeraldGlow,
                                            onClick = { manualPaymentMethod = "CASH" },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("manual_credit_method_cash")
                                        )
                                        SmallSelectPill(
                                            text = "کارتخوان",
                                            selected = manualPaymentMethod == "POS",
                                            accent = EmeraldGlow,
                                            onClick = { manualPaymentMethod = "POS" },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("manual_credit_method_pos")
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SmallSelectPill(
                                            text = "واریز به حساب",
                                            selected = manualPaymentMethod == "DEPOSIT",
                                            accent = EmeraldGlow,
                                            onClick = { manualPaymentMethod = "DEPOSIT" },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("manual_credit_method_deposit")
                                        )
                                        SmallSelectPill(
                                            text = "کارت به کارت",
                                            selected = manualPaymentMethod == "CARD_TO_CARD",
                                            accent = EmeraldGlow,
                                            onClick = { manualPaymentMethod = "CARD_TO_CARD" },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("manual_credit_method_card_to_card")
                                        )
                                    }
                                }

                                // تاریخ دریافت بصورت اسپینر شمسی
                                PersianDateSpinnerRow(
                                    selectedDate = receiptDateShamsi,
                                    onDateChange = { receiptDateShamsi = it },
                                    label = "تاریخ دریافت بیعانه / وجه:",
                                    modifier = Modifier.testTag("manual_credit_receipt_date_spinner")
                                )

                                // اسپینر مقصد بر اساس روش دریافت
                                when (manualPaymentMethod) {
                                    "POS" -> {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = "انتخاب دستگاه کارتخوان فروشگاه:",
                                                color = colors.textSecondary,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Box(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(colors.cardBackground)
                                                        .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                                        .clickable { isPosDropdownExpanded = true }
                                                        .padding(horizontal = 12.dp, vertical = 12.dp)
                                                        .testTag("manual_credit_pos_spinner"),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Icon(
                                                            Icons.Default.PointOfSale,
                                                            contentDescription = null,
                                                            tint = CyanAccent,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Text(
                                                            text = selectedPosDevice?.displayTitle
                                                                ?: "انتخاب دستگاه کارتخوان فروشگاه",
                                                            color = colors.textPrimary,
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Icon(
                                                        imageVector = if (isPosDropdownExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                                        contentDescription = null,
                                                        tint = colors.textSecondary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = isPosDropdownExpanded,
                                                    onDismissRequest = { isPosDropdownExpanded = false },
                                                    modifier = Modifier.background(colors.cardElevated)
                                                ) {
                                                    if (storePosDevices.isEmpty()) {
                                                        DropdownMenuItem(
                                                            text = { Text("دستگاه کارتخوانی در تنظیمات ثبت نشده است", fontSize = 12.sp) },
                                                            onClick = { isPosDropdownExpanded = false }
                                                        )
                                                    } else {
                                                        storePosDevices.forEach { dev ->
                                                            DropdownMenuItem(
                                                                text = {
                                                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                                        Text(
                                                                            dev.name.ifBlank { "دستگاه کارتخوان" },
                                                                            fontSize = 12.5.sp,
                                                                            fontWeight = FontWeight.Bold,
                                                                            color = colors.textPrimary
                                                                        )
                                                                        if (dev.terminalNumber.isNotBlank()) {
                                                                            Text(
                                                                                "شماره ترمینال: ${PersianFormatters.toPersianDigits(dev.terminalNumber)}",
                                                                                fontSize = 11.sp,
                                                                                color = colors.textSecondary
                                                                            )
                                                                        }
                                                                    }
                                                                },
                                                                onClick = {
                                                                    selectedPosDevice = dev
                                                                    isPosDropdownExpanded = false
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    "DEPOSIT" -> {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = "انتخاب شماره حساب فروشگاه:",
                                                color = colors.textSecondary,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Box(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(colors.cardBackground)
                                                        .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                                        .clickable { isBankDropdownExpanded = true }
                                                        .padding(horizontal = 12.dp, vertical = 12.dp)
                                                        .testTag("manual_credit_bank_account_spinner"),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Icon(
                                                            Icons.Default.AccountBalance,
                                                            contentDescription = null,
                                                            tint = CyanAccent,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Text(
                                                            text = selectedStoreBankAccount?.displayTitle?.let {
                                                                PersianFormatters.toPersianDigits(it)
                                                            } ?: "انتخاب شماره حساب فروشگاه",
                                                            color = colors.textPrimary,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Icon(
                                                        imageVector = if (isBankDropdownExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                                        contentDescription = null,
                                                        tint = colors.textSecondary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = isBankDropdownExpanded,
                                                    onDismissRequest = { isBankDropdownExpanded = false },
                                                    modifier = Modifier.background(colors.cardElevated)
                                                ) {
                                                    if (storeDepositAccounts.isEmpty()) {
                                                        DropdownMenuItem(
                                                            text = { Text("حسابی در تنظیمات فروشگاه ثبت نشده است", fontSize = 12.sp) },
                                                            onClick = { isBankDropdownExpanded = false }
                                                        )
                                                    } else {
                                                        storeDepositAccounts.forEach { acc ->
                                                            DropdownMenuItem(
                                                                text = {
                                                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                                        Text(
                                                                            acc.bankAndOwnerTitle,
                                                                            fontSize = 12.5.sp,
                                                                            fontWeight = FontWeight.Bold,
                                                                            color = colors.textPrimary
                                                                        )
                                                                        val num = acc.effectiveAccountNumber
                                                                            .ifBlank { acc.effectiveShabaNumber }
                                                                            .ifBlank { acc.effectiveCardNumber }
                                                                        if (num.isNotBlank()) {
                                                                            Text(
                                                                                PersianFormatters.toPersianDigits(num),
                                                                                fontSize = 11.sp,
                                                                                color = colors.textSecondary
                                                                            )
                                                                        }
                                                                    }
                                                                },
                                                                onClick = {
                                                                    selectedStoreBankAccount = acc
                                                                    isBankDropdownExpanded = false
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    "CARD_TO_CARD" -> {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = "انتخاب شماره کارت فروشگاه:",
                                                color = colors.textSecondary,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Box(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(colors.cardBackground)
                                                        .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                                        .clickable { isCardDropdownExpanded = true }
                                                        .padding(horizontal = 12.dp, vertical = 12.dp)
                                                        .testTag("manual_credit_store_card_spinner"),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Icon(
                                                            Icons.Default.CreditCard,
                                                            contentDescription = null,
                                                            tint = GoldPrimary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Text(
                                                            text = selectedStoreCardAccount?.cardDisplayTitle?.let {
                                                                PersianFormatters.toPersianDigits(it)
                                                            } ?: "انتخاب شماره کارت فروشگاه",
                                                            color = colors.textPrimary,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Icon(
                                                        imageVector = if (isCardDropdownExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                                        contentDescription = null,
                                                        tint = colors.textSecondary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = isCardDropdownExpanded,
                                                    onDismissRequest = { isCardDropdownExpanded = false },
                                                    modifier = Modifier.background(colors.cardElevated)
                                                ) {
                                                    if (storeCardAccounts.isEmpty()) {
                                                        DropdownMenuItem(
                                                            text = { Text("شماره کارتی در تنظیمات فروشگاه ثبت نشده است", fontSize = 12.sp) },
                                                            onClick = { isCardDropdownExpanded = false }
                                                        )
                                                    } else {
                                                        storeCardAccounts.forEach { acc ->
                                                            DropdownMenuItem(
                                                                text = {
                                                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                                        Text(
                                                                            acc.bankAndOwnerTitle,
                                                                            fontSize = 12.5.sp,
                                                                            fontWeight = FontWeight.Bold,
                                                                            color = colors.textPrimary
                                                                        )
                                                                        val cardText = acc.effectiveCardNumber.ifBlank { acc.accountNumber }
                                                                        if (cardText.isNotBlank()) {
                                                                            Text(
                                                                                PersianFormatters.toPersianDigits(cardText),
                                                                                fontSize = 11.sp,
                                                                                color = GoldPrimary
                                                                            )
                                                                        }
                                                                    }
                                                                },
                                                                onClick = {
                                                                    selectedStoreCardAccount = acc
                                                                    isCardDropdownExpanded = false
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // تکست باکس کد رهگیری برای هر نوع واریز
                                if (manualPaymentMethod != "CASH") {
                                    ManualCreditTextField(
                                        value = trackingCodeInput,
                                        onValueChange = { raw ->
                                            trackingCodeInput = PersianFormatters.normalizeToEnglishDigits(raw)
                                                .filter { it.isDigit() || it == '-' }
                                        },
                                        label = "کد رهگیری / شماره پیگیری واریز (اختیاری)",
                                        placeholder = "مثلاً 1234567890",
                                        keyboardType = KeyboardType.Number,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("manual_credit_tracking_code_input")
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(GoldPrimary.copy(alpha = 0.1f))
                                        .border(1.dp, GoldPrimary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = "این مبلغ به‌عنوان دریافتی جدید ثبت می‌شود و جمع کل اعتبار ثابت تومانی به‌صورت خودکار در پرونده مالی و اعتبار مشتری نمایش داده خواهد شد.",
                                        color = colors.textPrimary,
                                        fontSize = 10.5.sp,
                                        lineHeight = 16.sp
                                    )
                                }
                            }

                            // Shared Notes Input
                            ManualCreditTextField(
                                value = notesInput,
                                onValueChange = { notesInput = it },
                                label = "توضیحات کامل و شرح توافق (اختیاری)",
                                placeholder = "علت ثبت، شماره رسید دستی یا توضیحات کامل...",
                                singleLine = false,
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("manual_credit_notes_input")
                            )

                            if (validationError != null) {
                                Text(
                                    text = validationError!!,
                                    color = RubyRed,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

                        // Bottom Submit Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                enabled = isSubmitButtonEnabled,
                                onClick = {
                                    if (selectedKind == CustomerCreditEntity.KIND_FIXED_TOMAN) {
                                        if (parsedFixedToman <= 0L) {
                                            validationError = "لطفاً مبلغ بیعانه / وجه دریافتی را بیشتر از صفر وارد کنید."
                                            return@Button
                                        }
                                        val targetInfo = when (manualPaymentMethod) {
                                            "POS" -> selectedPosDevice?.let { "دستگاه کارتخوان: ${it.displayTitle}" } ?: ""
                                            "DEPOSIT" -> selectedStoreBankAccount?.let { "شماره حساب فروشگاه: ${it.displayTitle}" } ?: ""
                                            "CARD_TO_CARD" -> selectedStoreCardAccount?.let { "شماره کارت فروشگاه: ${it.cardDisplayTitle}" } ?: ""
                                            else -> ""
                                        }
                                        onSubmitFixedTomanCredit(
                                            CustomerCreditEntity.ORIGIN_MANUAL_DEPOSIT,
                                            parsedFixedToman,
                                            manualPaymentMethod,
                                            receiptDateShamsi,
                                            targetInfo,
                                            if (manualPaymentMethod != "CASH") trackingCodeInput.trim() else "",
                                            notesInput
                                        )
                                        onDismiss()
                                    } else {
                                        if (!isGoldSubmitEnabled) {
                                            validationError = "لطفاً وزن و تعداد معتبر بیشتر از صفر وارد کنید."
                                            return@Button
                                        }
                                        onSubmitGoldCredit(
                                            CustomerCreditEntity.ORIGIN_MANUAL_GOLD_CREDIT,
                                            effectiveSubmissionTitle,
                                            resolvedGoldType,
                                            parsedCarat,
                                            parsedGrossWeight,
                                            parsedStone,
                                            parsedWagePct,
                                            parsedProfitPct,
                                            parsedTaxPct,
                                            parsedAccessories,
                                            parsedDiscount,
                                            parsedBase18k,
                                            notesInput,
                                            parsedQty.coerceAtLeast(1),
                                            if (isCoinCategory) selectedCoinType.name else ""
                                        )
                                        onDismiss()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selectedKind == CustomerCreditEntity.KIND_FIXED_TOMAN) GoldPrimary else CyanAccent,
                                    contentColor = Color.Black,
                                    disabledContainerColor = colors.cardBorder.copy(alpha = 0.45f),
                                    disabledContentColor = colors.textSecondary.copy(alpha = 0.65f)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("manual_credit_submit_btn")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (selectedKind == CustomerCreditEntity.KIND_FIXED_TOMAN) {
                                        "ثبت بیعانه / دریافتی جدید"
                                    } else {
                                        "ثبت اعتبار طلایی در پرونده"
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualCreditOptionChip(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accentColor.copy(alpha = 0.16f) else colors.inputBackground)
            .border(
                width = if (selected) 1.4.dp else 0.9.dp,
                color = if (selected) accentColor else colors.cardBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) accentColor else colors.textSecondary, modifier = Modifier.size(16.dp))
            Text(
                text = title,
                color = if (selected) accentColor else colors.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = subtitle,
            color = colors.textSecondary,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SmallSelectPill(
    text: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else colors.cardBackground)
            .border(1.dp, if (selected) accent else colors.cardBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) accent else colors.textSecondary,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ManualCreditTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = 1,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        placeholder = { Text(placeholder, fontSize = 11.sp, color = colors.textSecondary.copy(alpha = 0.6f)) },
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(12.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.cardBackground,
            unfocusedContainerColor = colors.cardBackground,
            disabledContainerColor = colors.cardBackground.copy(alpha = 0.45f),
            focusedIndicatorColor = CyanAccent,
            unfocusedIndicatorColor = colors.cardBorder,
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary,
            disabledTextColor = colors.textSecondary
        ),
        modifier = modifier
    )
}

private fun resolveCreditGoldTypeFromCategory(category: String, title: String): GoldType {
    val cleanCat = category.trim()
    val cleanTitle = title.trim()
    return when {
        cleanCat == "سکه" || cleanCat.contains("سکه") || cleanCat.contains("پارسیان") -> GoldType.COIN
        cleanCat == "شمش" || cleanTitle.startsWith("شمش") -> GoldType.GOLD_INGOT
        cleanCat == "آبشده" || cleanCat == "طلا آبشده" ||
            cleanTitle.contains("آبشده") -> GoldType.GOLD_MELTED
        cleanCat.contains("بدون اجرت") -> GoldType.GOLD_NO_WAGE
        cleanCat.contains("۲۴") || cleanCat.contains("24") -> GoldType.GOLD_24K
        else -> GoldType.GOLD_18K
    }
}
