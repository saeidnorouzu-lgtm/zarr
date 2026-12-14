package com.example.ui.screens

import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import java.util.Locale
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.CustomerEntity
import com.example.ui.components.PdfExportHelper
import com.example.ui.components.PersianFormatters
import com.example.ui.components.PersianDateSpinnerRow
import androidx.compose.material.icons.filled.ArrowDropDown
import com.example.ui.components.AccountNumberVisualTransformation
import com.example.ui.components.CardNumberVisualTransformation
import com.example.ui.components.ShabaNumberVisualTransformation
import com.example.ui.components.ThousandsSeparatorVisualTransformation
import com.example.ui.components.rememberAdaptiveFieldFontSize
import androidx.compose.ui.text.input.VisualTransformation
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.glassBorderBrush
import com.example.data.model.SalesDepositPaymentEntry
import com.example.data.model.SalesPaymentEntryFormatter
import com.example.data.model.SalesPosPaymentEntry
import com.example.ui.components.MultiDepositPaymentRows
import com.example.ui.components.MultiPosPaymentRows
import com.example.ui.viewmodel.CalculatorUiState
import com.example.ui.viewmodel.GoldCalculatorViewModel

data class BuyPaymentSource(
    val id: String = java.util.UUID.randomUUID().toString(),
    val sourceType: String = "STORE_ACCOUNT", // "STORE_ACCOUNT" یا "THIRD_PARTY"
    val selectedStoreBank: com.example.data.preferences.SellerBankAccount? = null,
    val destinationType: String = "CARD", // "CARD", "ACCOUNT", "SHABA", "CASH"
    val amount: String = "",
    val thirdPartyPayerName: String = "",
    val thirdPartyDate: String = "",
    val targetCustomerAccount: String = "",
    val trackingCode: String = "",
    val paymentDate: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IssueInvoiceBottomSheet(
    uiState: CalculatorUiState,
    viewModel: GoldCalculatorViewModel,
    systemBottomInset: Dp = 0.dp,
    onDismiss: () -> Unit
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val effectiveBottomInset = if (systemBottomInset > 0.dp) systemBottomInset else if (navBottom > 0.dp) navBottom else 16.dp
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val customersList by viewModel.customersFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeCredits by viewModel.activeCustomerCreditsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val result = uiState.result
    val invoiceGoldItems = uiState.invoiceGoldItems
    val hasMultiGoldItems = invoiceGoldItems.isNotEmpty()

    val isBuyMode = uiState.invoiceMode == com.example.ui.viewmodel.InvoiceMode.BUY
    val isSingleCoin = uiState.goldType == com.example.data.model.GoldType.COIN
    val isSingleParsian = isSingleCoin && uiState.selectedCoinType == com.example.data.model.CoinType.PARSIAN
    val isSingleStandardCoin = isSingleCoin && !isSingleParsian
    val isSingleMelted = uiState.goldType == com.example.data.model.GoldType.GOLD_MELTED
    val isSingleIngot = uiState.goldType == com.example.data.model.GoldType.GOLD_INGOT
    val isSingleNoWage = uiState.goldType == com.example.data.model.GoldType.GOLD_NO_WAGE
    val singleCoinCount = PersianFormatters.normalizeToEnglishDigits(uiState.quantityInput)
        .filter { it.isDigit() }
        .toIntOrNull()
        ?.coerceAtLeast(1) ?: 1

    val rawGrossWeight = if (isSingleStandardCoin) singleCoinCount.toDouble() else PersianFormatters.parseAmount(uiState.weightInput)
    val rawStoneDeduction = if (!isSingleCoin && !isSingleMelted && !isSingleIngot) PersianFormatters.parseAmount(uiState.stoneDeductionInput) else 0.0
    val rawNetGoldWeight = if (isSingleStandardCoin) 0.0 else (rawGrossWeight - rawStoneDeduction).coerceAtLeast(0.0)
    val rawFinalPrice = if (isBuyMode) (result?.finalBuyPrice ?: 0L) else (result?.finalSellPrice ?: 0L)

    val grossWeight = if (hasMultiGoldItems) invoiceGoldItems.sumOf { it.grossWeight } else 0.0
    val stoneDeduction = if (hasMultiGoldItems) invoiceGoldItems.sumOf { it.stoneDeduction } else 0.0
    val netGoldWeight = if (hasMultiGoldItems) invoiceGoldItems.sumOf { it.netWeight } else 0.0
    val pricePerGram = PersianFormatters.parseToman(uiState.goldPriceInput)
    val accessoriesPrice = if (hasMultiGoldItems) invoiceGoldItems.sumOf { it.accessoriesPrice } else 0L
    val discountAmount = if (hasMultiGoldItems) invoiceGoldItems.sumOf { it.discountAmount } else 0L
    val finalPrice = if (hasMultiGoldItems) invoiceGoldItems.sumOf { it.finalPrice } else 0L

    var searchQuery by remember { mutableStateOf("") }
    var isSearchFocused by remember { mutableStateOf(false) }
    var customerName by remember { mutableStateOf(uiState.invoiceCustomerNameInput) }
    var customerPhone by remember { mutableStateOf(uiState.invoiceCustomerPhoneInput) }
    var itemTitle by remember(invoiceGoldItems.size) {
        mutableStateOf(
            if (invoiceGoldItems.size > 1) {
                val itemNames = invoiceGoldItems.take(2).joinToString(" + ") { it.title }
                val suffix = if (invoiceGoldItems.size > 2) " و..." else ""
                "${invoiceGoldItems.size} قلم طلا ($itemNames$suffix)"
            } else if (invoiceGoldItems.size == 1) {
                invoiceGoldItems.first().title.ifBlank { if (isBuyMode) "طلای خریداری شده" else "مصنوع طلا" }
            } else {
                uiState.invoiceItemTitleInput.ifBlank { if (isBuyMode) "طلای خریداری شده" else "مصنوع طلا" }
            }
        )
    }
    var invoiceNotes by remember { mutableStateOf("") }

    // وضعیت‌های اختصاصی حالت خرید طلا از مشتری (Buy Mode)
    var buyPaymentMethod by remember { mutableStateOf("BANK_TRANSFER") } // "BANK_TRANSFER" یا "CASH"
    // جایگزینی مبدا تکی با لیست مبداهای پرداخت
    var buyPaymentSources by remember { mutableStateOf(listOf(BuyPaymentSource())) }


    var sellerCardNumber by remember { mutableStateOf("") }
    var sellerAccountNumber by remember { mutableStateOf("") }
    var sellerShabaNumber by remember { mutableStateOf("") }
    var sellerBankName by remember { mutableStateOf("") }
    var sellerAccountOwnerName by remember { mutableStateOf("") }
    var selectedCustomerAccountPresetId by remember { mutableStateOf<String?>(null) }
    var isCustomerAccountsExpanded by remember { mutableStateOf(false) }

    val currentCustomerSavedAccounts = remember(customerPhone, customersList) {
        val trimmed = PersianFormatters.normalizeToEnglishDigits(customerPhone.trim())
        val cust = if (trimmed.isNotBlank()) {
            customersList.find { PersianFormatters.normalizeToEnglishDigits(it.phone.trim()) == trimmed }
        } else null
        if (cust != null) com.example.data.model.CustomerBankAccount.parseList(cust.bankAccountsJson) else emptyList()
    }

    // وضعیت تاییدیه صدور فاکتور بدون مشخصات مشتری (در صورت خالی بودن نام و شماره همراه)
    var showNoCustomerConfirmDialog by remember { mutableStateOf(false) }
    var pendingGeneratePdf by remember { mutableStateOf(false) }
    var showBarcodeScannerModal by remember { mutableStateOf(false) }
    var validationErrorDialog by remember { mutableStateOf<com.example.data.util.InvoiceValidationResult.Invalid?>(null) }
    var isSavingInvoice by remember { mutableStateOf(false) }
    val exportController = com.example.data.util.rememberDocumentExportController()

    // Payment State:
    // تب‌های اصلی: نقد (شامل نقدی، کارتخوان، واریزی) و اقساطی
    var paymentMainTab by remember { mutableStateOf("CASH") } // "CASH", "INSTALLMENT"

    // چک‌باکس‌های روش‌های پرداخت در تب نقد (کارتخوان اول، واریزی دوم، نقدی سوم):
    var isPosChecked by remember { mutableStateOf(true) }
    var isDepositChecked by remember { mutableStateOf(false) }
    var isCashChecked by remember { mutableStateOf(false) }

    // دستگاه‌های کارتخوان و حساب‌های بانکی فروشگاه
    val posDevices = remember { com.example.data.preferences.SellerProfilePreferences.getPosDevices(context) }
    val bankAccounts = remember { com.example.data.preferences.SellerProfilePreferences.getBankAccounts(context) }
    var customBankInput by remember { mutableStateOf("") }

    // ورودی‌های پرداخت تب نقد (پشتیبانی از یک یا چند دستگاه کارتخوان و یک یا چند واریز بانکی)
    var cashAmountInput by remember { mutableStateOf("") }
    var cashPosEntries by remember(posDevices) {
        mutableStateOf(listOf(SalesPosPaymentEntry(selectedPosDevice = posDevices.firstOrNull())))
    }
    var cashDepositEntries by remember(bankAccounts) {
        mutableStateOf(listOf(SalesDepositPaymentEntry(selectedBankAccount = bankAccounts.firstOrNull())))
    }

    var selectedStoreBankForBuy by remember(bankAccounts) { mutableStateOf(bankAccounts.firstOrNull()) }
    var isStoreBankDropdownOpenForBuy by remember { mutableStateOf(false) }

    // اقساطی - روش‌های پیش‌پرداخت (نقدی، کارتخوان چندگانه، واریزی چندگانه - با امکان پرداخت ترکیبی)
    var isInstallmentCashChecked by remember { mutableStateOf(false) }
    var isInstallmentPosChecked by remember { mutableStateOf(true) }
    var isInstallmentDepositChecked by remember { mutableStateOf(false) }

    var installmentCashAmountInput by remember { mutableStateOf("") }
    var installmentPosEntries by remember(posDevices) {
        mutableStateOf(listOf(SalesPosPaymentEntry(selectedPosDevice = posDevices.firstOrNull())))
    }
    var installmentDepositEntries by remember(bankAccounts) {
        mutableStateOf(listOf(SalesDepositPaymentEntry(selectedBankAccount = bankAccounts.firstOrNull())))
    }

    var selectedDueDays by remember { mutableStateOf(30) }
    var customDueDateInput by remember { mutableStateOf(PersianFormatters.getShamsiDateDaysFromNow(30)) }
    var hasDueReminder by remember { mutableStateOf(true) }

    // وضعیت اقساط چندگانه و تاریخ‌های مجزا
    var installmentCount by remember { mutableStateOf(3) }
    var installmentIntervalDays by remember { mutableStateOf(30) }
    var lastIntervalDays by remember { mutableStateOf(30) }
    var installmentsList by remember { mutableStateOf<List<com.example.data.model.InvoiceInstallment>>(emptyList()) }
    var installmentForDatePicker by remember { mutableStateOf<Pair<Int, com.example.data.model.InvoiceInstallment>?>(null) }

    // -------------------------------------------------------------
    // اعتبار خرید فعال در پرونده مشتری و ارزیابی مجدد به نرخ روز
    // -------------------------------------------------------------
    val matchedCustomerForCredits = remember(customersList, customerPhone, customerName) {
        val normPhone = PersianFormatters.normalizeToEnglishDigits(customerPhone).trim()
        val cleanName = customerName.trim()
        when {
            normPhone.isNotBlank() -> customersList.firstOrNull {
                PersianFormatters.normalizeToEnglishDigits(it.phone).trim() == normPhone
            }
            cleanName.isNotBlank() -> customersList.firstOrNull {
                it.name.trim().equals(cleanName, ignoreCase = true)
            }
            else -> null
        }
    }
    val candidateCredits = remember(activeCredits, matchedCustomerForCredits, customerName, customerPhone, isBuyMode) {
        if (isBuyMode) emptyList()
        else activeCredits.filter { credit ->
            when {
                matchedCustomerForCredits != null ->
                    com.example.data.util.CustomerCreditCalculator.creditBelongsToCustomer(
                        credit = credit,
                        customer = matchedCustomerForCredits
                    )
                credit.customerId > 0L -> false
                else -> com.example.data.util.CustomerCreditCalculator.matchesCustomer(
                    creditPhone = credit.customerPhone,
                    creditName = credit.customerName,
                    inputPhone = customerPhone,
                    inputName = customerName
                )
            }
        }
    }

    val activeGoldCredits = remember(candidateCredits) {
        candidateCredits.filter { !com.example.data.util.CustomerCreditCalculator.isFixedTomanCredit(it) }
    }
    val activeTomanCredits = remember(candidateCredits) {
        candidateCredits.filter { com.example.data.util.CustomerCreditCalculator.isFixedTomanCredit(it) }
    }
    val totalActiveTomanBalance = remember(activeTomanCredits) {
        activeTomanCredits.sumOf { com.example.data.util.CustomerCreditCalculator.creditRemainingAmount(it) }
    }

    var isCreditApplied by remember { mutableStateOf(false) }
    var hasUserToggledCredit by remember { mutableStateOf(false) }
    var isGoldCreditEnabled by remember { mutableStateOf(true) }
    var selectedGoldCreditIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var hasInitializedGoldSelection by remember { mutableStateOf(false) }
    var isTomanCreditEnabled by remember { mutableStateOf(true) }
    var hasUserEditedCreditRate by remember { mutableStateOf(false) }
    var creditRate18kInput by remember { mutableStateOf("") }
    var coinPriceOverridesInput by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var goldSurplusHandlingMode by remember { mutableStateOf("TO_FIXED_CREDIT") } // "TO_FIXED_CREDIT" یا "CASH_BANK_REFUND"
    var surplusRefundMethod by remember { mutableStateOf("CASH") } // "CASH" یا "BANK_TRANSFER"
    var surplusRefundInfo by remember { mutableStateOf("") }

    val defaultToday18k = remember(uiState.marketItems, uiState.invoiceGoldItems, uiState.goldPriceInput, uiState.goldType) {
        com.example.data.util.CustomerCreditCalculator.resolveToday18kPrice(
            marketItems = uiState.marketItems,
            fallbackInvoiceItems = uiState.invoiceGoldItems,
            calculatorGoldPriceInput = uiState.goldPriceInput,
            isCalculatorCoinMode = uiState.goldType == com.example.data.model.GoldType.COIN
        )
    }

    LaunchedEffect(candidateCredits, uiState.suppressAutoCreditForPartialReturn) {
        if (candidateCredits.isEmpty()) {
            selectedGoldCreditIds = emptySet()
            hasInitializedGoldSelection = false
            isCreditApplied = false
            hasUserToggledCredit = false
        } else {
            val validGoldIds = activeGoldCredits.map { it.id }.toSet()
            if (!hasInitializedGoldSelection || selectedGoldCreditIds.none { it in validGoldIds }) {
                selectedGoldCreditIds = validGoldIds
                isGoldCreditEnabled = activeGoldCredits.isNotEmpty()
                isTomanCreditEnabled = totalActiveTomanBalance > 0L
                hasInitializedGoldSelection = true
            } else {
                selectedGoldCreditIds = selectedGoldCreditIds.intersect(validGoldIds)
            }
            if (!hasUserToggledCredit) {
                isCreditApplied = !uiState.suppressAutoCreditForPartialReturn
            }
        }
    }

    val allActiveGoldItems = remember(activeGoldCredits) {
        activeGoldCredits.flatMap { com.example.data.model.InvoiceGoldItem.listFromJson(it.returnedItemsJson) }
    }

    LaunchedEffect(activeGoldCredits, defaultToday18k) {
        val firstGold = activeGoldCredits.firstOrNull()
        if (firstGold != null && !hasUserEditedCreditRate) {
            val fallbackRate = if (defaultToday18k > 0L) defaultToday18k else firstGold.originalPricePerGram
            if (fallbackRate > 0L) {
                creditRate18kInput = PersianFormatters.formatCurrency(fallbackRate)
            }
        }
        if (allActiveGoldItems.isNotEmpty()) {
            val missingDefaults = mutableMapOf<String, String>()
            allActiveGoldItems.forEach { item ->
                if (com.example.data.util.CustomerCreditCalculator.isStandardNonParsianCoin(item) &&
                    !coinPriceOverridesInput.containsKey(item.id)
                ) {
                    val p = com.example.data.util.CustomerCreditCalculator.resolveCoinTodayPrice(item, uiState.marketItems)
                    if (p > 0L) {
                        missingDefaults[item.id] = PersianFormatters.formatCurrency(p)
                    }
                }
            }
            if (missingDefaults.isNotEmpty()) {
                coinPriceOverridesInput = coinPriceOverridesInput + missingDefaults
            }
        }
    }

    val parsedCredit18kRate = remember(creditRate18kInput, defaultToday18k, activeGoldCredits) {
        val typed = PersianFormatters.parseToman(creditRate18kInput)
        if (typed > 0L) typed
        else if (defaultToday18k > 0L) defaultToday18k
        else activeGoldCredits.firstOrNull()?.originalPricePerGram ?: 0L
    }

    val parsedCoinOverrides = remember(coinPriceOverridesInput) {
        coinPriceOverridesInput.mapValues { (_, v) -> PersianFormatters.parseToman(v) }
            .filterValues { it > 0L }
    }

    val selectedGoldCreditsList = remember(activeGoldCredits, selectedGoldCreditIds) {
        activeGoldCredits.filter { it.id in selectedGoldCreditIds }
    }

    val allGoldCreditsRevaluedMap = remember(activeGoldCredits, parsedCredit18kRate, uiState.marketItems, parsedCoinOverrides) {
        activeGoldCredits.associate { cr ->
            cr.id to com.example.data.util.CustomerCreditCalculator.evaluateActiveCreditValue(
                credit = cr,
                today18kPrice = parsedCredit18kRate,
                marketItems = uiState.marketItems,
                coinUnitPriceOverrides = parsedCoinOverrides
            )
        }
    }

    val settlementPlan = remember(
        isBuyMode,
        finalPrice,
        isCreditApplied,
        isGoldCreditEnabled,
        selectedGoldCreditsList,
        isTomanCreditEnabled,
        activeTomanCredits,
        parsedCredit18kRate,
        uiState.marketItems,
        parsedCoinOverrides
    ) {
        if (isBuyMode) {
            com.example.data.util.CustomerCreditCalculator.MultiCreditSettlementPlan(
                goldCreditsRevalued = emptyMap(),
                totalGoldCreditValue = 0L,
                totalAvailableTomanCredit = 0L,
                goldAppliedToInvoice = 0L,
                remainingAfterGold = finalPrice,
                tomanAppliedToInvoice = 0L,
                tomanRemainingInWallet = 0L,
                totalAppliedToInvoice = 0L,
                goldSurplusAmount = 0L,
                netCustomerPayable = finalPrice
            )
        } else {
            com.example.data.util.CustomerCreditCalculator.calculateMultiCreditSettlement(
                invoiceFinalPrice = finalPrice,
                isCreditApplied = isCreditApplied,
                isGoldCreditEnabled = isGoldCreditEnabled,
                selectedGoldCredits = selectedGoldCreditsList,
                isTomanCreditEnabled = isTomanCreditEnabled,
                activeTomanCredits = activeTomanCredits,
                today18kPrice = parsedCredit18kRate,
                marketItems = uiState.marketItems,
                coinUnitPriceOverrides = parsedCoinOverrides
            )
        }
    }

    val effectiveAppliedCredit = settlementPlan.totalAppliedToInvoice
    val netCustomerPayable = settlementPlan.netCustomerPayable
    val goldSurplusAmount = settlementPlan.goldSurplusAmount
    val surplusRefundToCustomer = if (!isBuyMode && goldSurplusAmount > 0L && goldSurplusHandlingMode == "CASH_BANK_REFUND") {
        goldSurplusAmount
    } else 0L

    val isCreditFullClosure = !isBuyMode && effectiveAppliedCredit > 0L && netCustomerPayable <= 0L

    val checkedCount = (if (isCashChecked) 1 else 0) + (if (isPosChecked) 1 else 0) + (if (isDepositChecked) 1 else 0)
    val totalActiveCashEntryCount = (if (isCashChecked) 1 else 0) +
        (if (isPosChecked) cashPosEntries.size else 0) +
        (if (isDepositChecked) cashDepositEntries.size else 0)
    val isSingleAutoFullCashMode = totalActiveCashEntryCount == 1

    val parsedCashAmount = remember(cashAmountInput, isCashChecked, isSingleAutoFullCashMode, netCustomerPayable) {
        if (!isCashChecked) 0L
        else if (isSingleAutoFullCashMode) netCustomerPayable
        else PersianFormatters.parseToman(cashAmountInput)
    }

    val parsedPosAmount = remember(cashPosEntries, isPosChecked, isSingleAutoFullCashMode, netCustomerPayable) {
        if (!isPosChecked) 0L
        else if (isSingleAutoFullCashMode) netCustomerPayable
        else cashPosEntries.sumOf { PersianFormatters.parseToman(it.amount) }
    }

    val parsedDepositAmount = remember(cashDepositEntries, isDepositChecked, isSingleAutoFullCashMode, netCustomerPayable) {
        if (!isDepositChecked) 0L
        else if (isSingleAutoFullCashMode) netCustomerPayable
        else cashDepositEntries.sumOf { PersianFormatters.parseToman(it.amount) }
    }

    // پاکسازی ورودی‌های دستی مبالغ هنگام برگشت به حالت تک‌ردیفه یا تغییر مبلغ فاکتور
    LaunchedEffect(totalActiveCashEntryCount, netCustomerPayable) {
        if (totalActiveCashEntryCount <= 1) {
            if (cashAmountInput.isNotBlank()) cashAmountInput = ""
            if (cashPosEntries.any { it.amount.isNotBlank() }) {
                cashPosEntries = cashPosEntries.map { it.copy(amount = "") }
            }
            if (cashDepositEntries.any { it.amount.isNotBlank() }) {
                cashDepositEntries = cashDepositEntries.map { it.copy(amount = "") }
            }
        }
    }

    val totalCashModePaid = remember(parsedCashAmount, parsedPosAmount, parsedDepositAmount) {
        parsedCashAmount + parsedPosAmount + parsedDepositAmount
    }

    val cashModeDifference = remember(netCustomerPayable, totalCashModePaid) {
        netCustomerPayable - totalCashModePaid
    }

    // محاسبات پیش‌پرداخت اقساطی
    val installmentCheckedCount = (if (isInstallmentCashChecked) 1 else 0) +
            (if (isInstallmentPosChecked) 1 else 0) +
            (if (isInstallmentDepositChecked) 1 else 0)

    val parsedInstallmentCashAmount = remember(installmentCashAmountInput, isInstallmentCashChecked) {
        if (!isInstallmentCashChecked) 0L
        else PersianFormatters.parseToman(installmentCashAmountInput)
    }

    val parsedInstallmentPosAmount = remember(installmentPosEntries, isInstallmentPosChecked) {
        if (!isInstallmentPosChecked) 0L
        else installmentPosEntries.sumOf { PersianFormatters.parseToman(it.amount) }
    }

    val parsedInstallmentDepositAmount = remember(installmentDepositEntries, isInstallmentDepositChecked) {
        if (!isInstallmentDepositChecked) 0L
        else installmentDepositEntries.sumOf { PersianFormatters.parseToman(it.amount) }
    }

    val totalInstallmentPrepayment = remember(
        parsedInstallmentCashAmount,
        parsedInstallmentPosAmount,
        parsedInstallmentDepositAmount,
        installmentCheckedCount
    ) {
        if (installmentCheckedCount == 0) 0L
        else parsedInstallmentCashAmount + parsedInstallmentPosAmount + parsedInstallmentDepositAmount
    }

    val installmentPrepaymentDifference = remember(netCustomerPayable, totalInstallmentPrepayment) {
        (netCustomerPayable - totalInstallmentPrepayment).coerceAtLeast(0L)
    }

    val effectiveInstallmentPrepaymentMethod = remember(
        isInstallmentCashChecked, parsedInstallmentCashAmount,
        isInstallmentPosChecked, parsedInstallmentPosAmount,
        isInstallmentDepositChecked, parsedInstallmentDepositAmount,
        totalInstallmentPrepayment
    ) {
        if (totalInstallmentPrepayment <= 0L) {
            "NONE"
        } else {
            val hasPos = isInstallmentPosChecked && parsedInstallmentPosAmount > 0L
            val hasDeposit = isInstallmentDepositChecked && parsedInstallmentDepositAmount > 0L
            val hasCash = isInstallmentCashChecked && parsedInstallmentCashAmount > 0L
            val activeCategories = (if (hasPos) 1 else 0) + (if (hasDeposit) 1 else 0) + (if (hasCash) 1 else 0)
            when {
                activeCategories > 1 -> "COMBINED"
                hasPos -> "POS"
                hasDeposit -> "DEPOSIT"
                hasCash -> "CASH"
                else -> "NONE"
            }
        }
    }

    val effectivePaymentMethod = remember(
        isBuyMode, buyPaymentMethod, buyPaymentSources, isCreditFullClosure,
        paymentMainTab, isCashChecked, parsedCashAmount,
        isPosChecked, parsedPosAmount, isDepositChecked, parsedDepositAmount
    ) {
        if (isBuyMode) {
            com.example.data.util.InvoicePaymentLogic.resolveBuyPaymentMethod(buyPaymentMethod, buyPaymentSources)
        } else if (isCreditFullClosure) {
            "STORE_CREDIT"
        } else if (paymentMainTab == "INSTALLMENT") {
            "INSTALLMENT"
        } else {
            val hasPos = isPosChecked && parsedPosAmount > 0L
            val hasDeposit = isDepositChecked && parsedDepositAmount > 0L
            val hasCash = isCashChecked && parsedCashAmount > 0L
            val activeCategories = (if (hasPos) 1 else 0) + (if (hasDeposit) 1 else 0) + (if (hasCash) 1 else 0)
            when {
                activeCategories > 1 -> "COMBINED"
                hasPos -> "POS"
                hasDeposit -> "DEPOSIT"
                hasCash -> "CASH"
                isPosChecked -> "POS"
                isDepositChecked -> "DEPOSIT"
                else -> "CASH"
            }
        }
    }

    val selectedBankAccountInfo = remember(
        isBuyMode, buyPaymentMethod, buyPaymentSources, bankAccounts, posDevices,
        sellerBankName, sellerCardNumber, sellerAccountNumber, sellerShabaNumber,
        isCreditFullClosure, effectiveAppliedCredit, settlementPlan, goldSurplusAmount, goldSurplusHandlingMode,
        surplusRefundToCustomer, surplusRefundMethod, surplusRefundInfo,
        paymentMainTab,
        effectivePaymentMethod,
        isSingleAutoFullCashMode,
        isCashChecked, parsedCashAmount,
        isPosChecked, parsedPosAmount, cashPosEntries,
        isDepositChecked, parsedDepositAmount, cashDepositEntries, customBankInput,
        effectiveInstallmentPrepaymentMethod,
        isInstallmentCashChecked, parsedInstallmentCashAmount,
        isInstallmentPosChecked, parsedInstallmentPosAmount, installmentPosEntries,
        isInstallmentDepositChecked, parsedInstallmentDepositAmount, installmentDepositEntries,
        totalInstallmentPrepayment, netCustomerPayable
    ) {
        if (isBuyMode) {
            if (buyPaymentMethod == "CASH") {
                "پرداخت نقدی به فروشنده (مشتری)"
            } else {
                val targetAcc = buildString {
                    if (sellerBankName.isNotBlank()) append("بانک $sellerBankName | ")
                    if (sellerCardNumber.isNotBlank()) append("کارت: $sellerCardNumber | ")
                    if (sellerAccountNumber.isNotBlank()) append("حساب: $sellerAccountNumber | ")
                    if (sellerShabaNumber.isNotBlank()) append("شبا: $sellerShabaNumber")
                }.trim().removeSuffix("|").trim()

                val paymentDetails = buyPaymentSources.joinToString(" | ") { source ->
                    val destLabel = when (source.destinationType) {
                        "CARD" -> "کارت"
                        "ACCOUNT" -> "حساب"
                        "SHABA" -> "شبا"
                        "CASH" -> "نقدی"
                        else -> ""
                    }
                    val resolvedDestAccount = source.targetCustomerAccount.trim().ifBlank {
                        when (source.destinationType) {
                            "CARD" -> sellerCardNumber.trim()
                            "ACCOUNT" -> sellerAccountNumber.trim()
                            "SHABA" -> sellerShabaNumber.trim()
                            else -> ""
                        }
                    }
                    val targetNum = when {
                        source.destinationType == "CASH" -> " (پرداخت نقدی)"
                        resolvedDestAccount.isNotBlank() -> " به $destLabel $resolvedDestAccount"
                        else -> ""
                    }
                    val amt = if (source.amount.isNotBlank()) " (مبلغ: ${PersianFormatters.formatCurrency(PersianFormatters.parseToman(source.amount))} ت)" else ""
                    val tracking = if (source.trackingCode.isNotBlank()) " - کد پیگیری: ${source.trackingCode.trim()}" else ""
                    if (source.sourceType == "STORE_ACCOUNT") {
                        val date = if (source.paymentDate.isNotBlank()) " در تاریخ ${source.paymentDate.trim()}" else ""
                        if (source.destinationType == "CASH") {
                            "پرداخت نقدی از صندوق فروشگاه$date$amt$tracking"
                        } else {
                            val effectiveStoreBank = source.selectedStoreBank ?: bankAccounts.firstOrNull()
                            val storeAcc = effectiveStoreBank?.displayTitle ?: "حساب پیش‌فرض فروشگاه"
                            "مبدا فروشگاه: $storeAcc$date$targetNum$amt$tracking"
                        }
                    } else {
                        val payer = source.thirdPartyPayerName.ifBlank { "شخص ثالث" }
                        val date = if (source.thirdPartyDate.isNotBlank()) " در تاریخ ${source.thirdPartyDate.trim()}" else ""
                        "مبدا ثالث: $payer$date$targetNum$amt$tracking"
                    }
                }
                val hasBankSource = buyPaymentSources.any { it.destinationType != "CASH" }
                if (hasBankSource && targetAcc.isNotBlank()) "حساب‌های مشتری: $targetAcc | $paymentDetails" else paymentDetails
            }
        } else if (isCreditFullClosure) {
            when {
                goldSurplusAmount > 0L && goldSurplusHandlingMode == "TO_FIXED_CREDIT" ->
                    "تسویه کامل با اعتبار خرید (${PersianFormatters.formatCurrency(effectiveAppliedCredit)} ت) | مازاد منتقل‌شده به اعتبار ثابت تومانی: ${PersianFormatters.formatCurrency(goldSurplusAmount)} ت"
                surplusRefundToCustomer > 0L -> {
                    val refundMethodTitle = if (surplusRefundMethod == "CASH") "نقدی" else "واریز به حساب"
                    val extraInfo = if (surplusRefundInfo.isNotBlank()) " - ${surplusRefundInfo.trim()}" else ""
                    "تسویه کامل با اعتبار خرید (${PersianFormatters.formatCurrency(effectiveAppliedCredit)} ت) | عودت مابه‌التفاوت: ${PersianFormatters.formatCurrency(surplusRefundToCustomer)} ت ($refundMethodTitle$extraInfo)"
                }
                settlementPlan.tomanAppliedToInvoice > 0L && settlementPlan.tomanRemainingInWallet > 0L ->
                    "تسویه کامل با اعتبار تومانی (${PersianFormatters.formatCurrency(settlementPlan.tomanAppliedToInvoice)} ت) | مانده اعتبار تومانی مشتری: ${PersianFormatters.formatCurrency(settlementPlan.tomanRemainingInWallet)} ت"
                else ->
                    "تسویه کامل با اعتبار خرید (${PersianFormatters.formatCurrency(effectiveAppliedCredit)} ت) - مانده صفر"
            }
        } else {
            val creditPrefix = if (effectiveAppliedCredit > 0L) {
                "اعتبار خرید اعمال‌شده: ${PersianFormatters.formatCurrency(effectiveAppliedCredit)} ت | "
            } else ""
            val basePaymentDesc = if (paymentMainTab == "INSTALLMENT") {
                val remain = (netCustomerPayable - totalInstallmentPrepayment).coerceAtLeast(0L)
                val posParts = if (isInstallmentPosChecked) {
                    installmentPosEntries.mapNotNull { entry ->
                        val amt = PersianFormatters.parseToman(entry.amount)
                        if (amt > 0L) {
                            SalesPaymentEntryFormatter.formatPosEntryDetail(
                                entry = entry,
                                resolvedAmount = amt,
                                fallbackDevice = posDevices.firstOrNull(),
                                includeAmount = true
                            )
                        } else null
                    }
                } else emptyList()
                val depositParts = if (isInstallmentDepositChecked) {
                    installmentDepositEntries.mapNotNull { entry ->
                        val amt = PersianFormatters.parseToman(entry.amount)
                        if (amt > 0L) {
                            SalesPaymentEntryFormatter.formatDepositEntryDetail(
                                entry = entry,
                                resolvedAmount = amt,
                                fallbackBank = bankAccounts.firstOrNull(),
                                customBankFallback = customBankInput,
                                includeAmount = true
                            )
                        } else null
                    }
                } else emptyList()
                val cashPart = if (isInstallmentCashChecked && parsedInstallmentCashAmount > 0L) {
                    listOf("نقدی: ${PersianFormatters.formatCurrency(parsedInstallmentCashAmount)} ت")
                } else emptyList()

                val allPrepayParts = posParts + depositParts + cashPart
                when (effectiveInstallmentPrepaymentMethod) {
                    "COMBINED" -> {
                        val prepayStr = if (allPrepayParts.isNotEmpty()) {
                            "پیش‌پرداخت ترکیبی (${allPrepayParts.joinToString(" + ")})"
                        } else "پیش‌پرداخت ترکیبی"
                        "$prepayStr | مانده اقساط: ${PersianFormatters.formatCurrency(remain)} ت"
                    }
                    "POS" -> {
                        val posSummary = posParts.joinToString(" + ").ifBlank {
                            "کارتخوان: ${PersianFormatters.formatCurrency(totalInstallmentPrepayment)} ت"
                        }
                        "پیش‌پرداخت $posSummary | مانده اقساط: ${PersianFormatters.formatCurrency(remain)} ت"
                    }
                    "DEPOSIT" -> {
                        val depSummary = depositParts.joinToString(" + ").ifBlank {
                            "واریزی: ${PersianFormatters.formatCurrency(totalInstallmentPrepayment)} ت"
                        }
                        "پیش‌پرداخت $depSummary | مانده اقساط: ${PersianFormatters.formatCurrency(remain)} ت"
                    }
                    "CASH" -> {
                        "پیش‌پرداخت نقدی: ${PersianFormatters.formatCurrency(totalInstallmentPrepayment)} ت | مانده اقساط: ${PersianFormatters.formatCurrency(remain)} ت"
                    }
                    else -> {
                        "فروش اقساطی بدون پیش‌پرداخت | مانده اقساط: ${PersianFormatters.formatCurrency(remain)} ت"
                    }
                }
            } else {
                val resolvedPosEntries = if (isPosChecked) {
                    if (isSingleAutoFullCashMode) {
                        listOf(cashPosEntries.first() to netCustomerPayable)
                    } else {
                        cashPosEntries.mapNotNull { entry ->
                            val amt = PersianFormatters.parseToman(entry.amount)
                            if (amt > 0L) entry to amt else null
                        }
                    }
                } else emptyList()

                val resolvedDepositEntries = if (isDepositChecked) {
                    if (isSingleAutoFullCashMode) {
                        listOf(cashDepositEntries.first() to netCustomerPayable)
                    } else {
                        cashDepositEntries.mapNotNull { entry ->
                            val amt = PersianFormatters.parseToman(entry.amount)
                            if (amt > 0L) entry to amt else null
                        }
                    }
                } else emptyList()

                when (effectivePaymentMethod) {
                    "COMBINED" -> {
                        val parts = mutableListOf<String>()
                        if (isCashChecked && parsedCashAmount > 0L) {
                            parts.add("نقدی: ${PersianFormatters.formatCurrency(parsedCashAmount)} ت")
                        }
                        resolvedPosEntries.forEach { (entry, amt) ->
                            parts.add(
                                SalesPaymentEntryFormatter.formatPosEntryDetail(
                                    entry = entry,
                                    resolvedAmount = amt,
                                    fallbackDevice = posDevices.firstOrNull(),
                                    includeAmount = true
                                )
                            )
                        }
                        resolvedDepositEntries.forEach { (entry, amt) ->
                            parts.add(
                                SalesPaymentEntryFormatter.formatDepositEntryDetail(
                                    entry = entry,
                                    resolvedAmount = amt,
                                    fallbackBank = bankAccounts.firstOrNull(),
                                    customBankFallback = customBankInput,
                                    includeAmount = true
                                )
                            )
                        }
                        if (parts.isEmpty()) "پرداخت ترکیبی" else "ترکیبی: " + parts.joinToString(" + ")
                    }
                    "POS" -> {
                        if (resolvedPosEntries.size > 1) {
                            resolvedPosEntries.joinToString(" + ") { (entry, amt) ->
                                SalesPaymentEntryFormatter.formatPosEntryDetail(
                                    entry = entry,
                                    resolvedAmount = amt,
                                    fallbackDevice = posDevices.firstOrNull(),
                                    includeAmount = true
                                )
                            }
                        } else {
                            val single = resolvedPosEntries.firstOrNull()?.first ?: cashPosEntries.firstOrNull()
                            if (single != null) {
                                SalesPaymentEntryFormatter.formatPosEntryDetail(
                                    entry = single,
                                    resolvedAmount = netCustomerPayable,
                                    fallbackDevice = posDevices.firstOrNull(),
                                    includeAmount = false
                                )
                            } else "دستگاه کارتخوان"
                        }
                    }
                    "DEPOSIT" -> {
                        if (resolvedDepositEntries.size > 1) {
                            resolvedDepositEntries.joinToString(" + ") { (entry, amt) ->
                                SalesPaymentEntryFormatter.formatDepositEntryDetail(
                                    entry = entry,
                                    resolvedAmount = amt,
                                    fallbackBank = bankAccounts.firstOrNull(),
                                    customBankFallback = customBankInput,
                                    includeAmount = true
                                )
                            }
                        } else {
                            val single = resolvedDepositEntries.firstOrNull()?.first ?: cashDepositEntries.firstOrNull()
                            if (single != null) {
                                SalesPaymentEntryFormatter.formatDepositEntryDetail(
                                    entry = single,
                                    resolvedAmount = netCustomerPayable,
                                    fallbackBank = bankAccounts.firstOrNull(),
                                    customBankFallback = customBankInput,
                                    includeAmount = false
                                )
                            } else "واریزی به حساب"
                        }
                    }
                    "CASH" -> {
                        "وجه نقد"
                    }
                    else -> ""
                }
            }
            creditPrefix + basePaymentDesc
        }
    }

    val parsedPaidAmount = remember(
        isBuyMode, isCreditFullClosure, effectiveAppliedCredit,
        paymentMainTab, totalCashModePaid, totalInstallmentPrepayment, finalPrice
    ) {
        when {
            isBuyMode -> finalPrice
            isCreditFullClosure -> finalPrice
            paymentMainTab == "INSTALLMENT" -> (effectiveAppliedCredit + totalInstallmentPrepayment).coerceAtMost(finalPrice)
            else -> (effectiveAppliedCredit + totalCashModePaid).coerceAtMost(finalPrice)
        }
    }

    val remainingAmount = remember(
        isBuyMode, isCreditFullClosure, netCustomerPayable, totalInstallmentPrepayment, paymentMainTab
    ) {
        when {
            isBuyMode || isCreditFullClosure -> 0L
            paymentMainTab == "INSTALLMENT" -> (netCustomerPayable - totalInstallmentPrepayment).coerceAtLeast(0L)
            else -> 0L
        }
    }

    val isSettled = remainingAmount <= 0L

    // زمان‌بندی و تولید خودکار برای حالت تک‌قسط
    LaunchedEffect(remainingAmount, installmentCount, customDueDateInput) {
        if (installmentCount == 1) {
            if (remainingAmount > 0L) {
                val singleDueShamsi = customDueDateInput.ifBlank { PersianFormatters.getShamsiDateDaysFromNow(30) }
                val singleDueTs = com.example.data.util.InvoicePaymentLogic.computeSingleInstallmentDueTimestamp(singleDueShamsi)
                val existing = installmentsList.firstOrNull()
                installmentsList = listOf(
                    com.example.data.model.InvoiceInstallment(
                        id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                        installmentNumber = 1,
                        amount = remainingAmount,
                        dueDateShamsi = singleDueShamsi,
                        dueTimestamp = singleDueTs
                    )
                )
            } else {
                installmentsList = emptyList()
            }
        }
    }

    // زمان‌بندی و تولید اقساط در حالت چندقسطی (بدون وابستگی به تاریخ تک‌قسط و با حفظ مبالغ دستی کاربر)
    LaunchedEffect(remainingAmount, installmentCount, installmentIntervalDays) {
        if (installmentCount > 1) {
            if (remainingAmount > 0L) {
                val count = installmentCount.coerceIn(2, 24)
                val exactSplits = com.example.data.util.MoneyMath.splitInstallmentsExact(remainingAmount, count)
                val isCountChanged = count != installmentsList.size
                val isIntervalChanged = installmentIntervalDays != lastIntervalDays
                lastIntervalDays = installmentIntervalDays

                val prevList = installmentsList
                val shouldPreserveExistingAmounts = !isCountChanged && prevList.isNotEmpty() && (
                    isIntervalChanged || prevList.sumOf { it.amount } == remainingAmount
                )

                val generated = (1..count).map { i ->
                    val existing = prevList.getOrNull(i - 1)
                    val daysAhead = installmentIntervalDays * i
                    val defaultDueShamsi = PersianFormatters.getShamsiDateDaysFromNow(daysAhead)
                    val defaultDueTs = PersianFormatters.getTimestampDaysFromNow(daysAhead)

                    // اگر فاصله زمانی تغییر نکرده و کاربر تاریخ اختصاصی ست کرده بود، حفظ شود
                    val dueShamsi = if (!isIntervalChanged && existing != null && existing.dueDateShamsi.isNotBlank() && prevList.size == count) {
                        existing.dueDateShamsi
                    } else defaultDueShamsi

                    val dueTs = if (!isIntervalChanged && existing != null && existing.dueTimestamp > 0 && prevList.size == count) {
                        existing.dueTimestamp
                    } else defaultDueTs

                    val defaultAmt = exactSplits[i - 1]
                    val amt = if (shouldPreserveExistingAmounts && existing != null && existing.amount > 0L) {
                        existing.amount
                    } else defaultAmt

                    com.example.data.model.InvoiceInstallment(
                        id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                        installmentNumber = i,
                        amount = amt,
                        dueDateShamsi = dueShamsi,
                        dueTimestamp = dueTs
                    )
                }
                installmentsList = generated
            } else {
                installmentsList = emptyList()
            }
        }
    }

    val effectiveInstallmentsJson = remember(paymentMainTab, installmentsList, installmentCount) {
        if (paymentMainTab == "INSTALLMENT" && installmentsList.isNotEmpty()) {
            com.example.data.model.InvoiceInstallment.listToJson(installmentsList)
        } else ""
    }

    val dueDateShamsi = remember(paymentMainTab, installmentsList, customDueDateInput, installmentCount) {
        if (paymentMainTab == "INSTALLMENT") {
            if (installmentCount > 1 && installmentsList.isNotEmpty()) {
                installmentsList.first().dueDateShamsi
            } else {
                customDueDateInput
            }
        } else ""
    }

    val daysRemainingToDue = remember(customDueDateInput) {
        PersianFormatters.calculateDaysRemainingToShamsiDate(customDueDateInput)
    }

    val dueTimestamp = remember(paymentMainTab, installmentsList, customDueDateInput, installmentCount) {
        if (paymentMainTab == "INSTALLMENT") {
            if (installmentCount > 1 && installmentsList.isNotEmpty()) {
                installmentsList.first().dueTimestamp
            } else {
                com.example.data.util.InvoicePaymentLogic.computeSingleInstallmentDueTimestamp(customDueDateInput)
            }
        } else {
            0L
        }
    }

    // Customer search results
    val searchResults = remember(searchQuery, customersList) {
        val query = PersianFormatters.normalizeToEnglishDigits(searchQuery.trim()).lowercase()
        if (query.isBlank()) {
            emptyList()
        } else {
            customersList.filter { cust ->
                val normalizedCustName = cust.name.lowercase()
                val normalizedCustPhone = PersianFormatters.normalizeToEnglishDigits(cust.phone)
                normalizedCustName.contains(query) || normalizedCustPhone.contains(query)
            }.take(5)
        }
    }

    // آخرین مشتریان ثبت‌شده برای نمایش سریع در هنگام فوکوس
    val recentCustomers = remember(customersList) {
        customersList.takeLast(3).reversed()
    }

    // ساخت شرح کامل و خودکار اعتبار خرید برای درج در توضیحات فاکتور
    val creditInvoiceBreakdownNotes = remember(
        isBuyMode,
        isCreditApplied,
        isGoldCreditEnabled,
        isTomanCreditEnabled,
        selectedGoldCreditsList,
        settlementPlan,
        parsedCredit18kRate,
        goldSurplusAmount,
        goldSurplusHandlingMode,
        surplusRefundMethod,
        surplusRefundInfo
    ) {
        if (isBuyMode || !isCreditApplied || settlementPlan.totalAppliedToInvoice <= 0L) {
            ""
        } else {
            buildString {
                if (isGoldCreditEnabled && selectedGoldCreditsList.isNotEmpty()) {
                    append("تسویه با اعتبار طلایی (نرخ روز ۱۸ عیار: ${PersianFormatters.formatCurrency(parsedCredit18kRate)} ت): ")
                    val goldDesc = selectedGoldCreditsList.joinToString(" + ") { cr ->
                        val itemName = com.example.data.model.InvoiceGoldItem.listFromJson(cr.returnedItemsJson)
                            .firstOrNull()?.title?.ifBlank { null } ?: "اعتبار طلایی"
                        val reval = settlementPlan.goldCreditsRevalued[cr.id] ?: 0L
                        "$itemName (${PersianFormatters.formatWeight(cr.originalNetWeight)} گرم = ${PersianFormatters.formatCurrency(reval)} ت)"
                    }
                    append(goldDesc)
                }
                if (settlementPlan.tomanAppliedToInvoice > 0L) {
                    if (isNotEmpty()) append(" | ")
                    append("کسر از اعتبار ثابت تومانی: ${PersianFormatters.formatCurrency(settlementPlan.tomanAppliedToInvoice)} ت")
                    append(" (مانده اعتبار تومانی: ${PersianFormatters.formatCurrency(settlementPlan.tomanRemainingInWallet)} ت)")
                }
                if (goldSurplusAmount > 0L) {
                    if (isNotEmpty()) append(" | ")
                    if (goldSurplusHandlingMode == "TO_FIXED_CREDIT") {
                        append("مازاد اعتبار طلایی به مبلغ ${PersianFormatters.formatCurrency(goldSurplusAmount)} ت به اعتبار ثابت تومانی مشتری اضافه شد")
                    } else {
                        val methodTitle = if (surplusRefundMethod == "CASH") "نقدی" else "واریز بانکی"
                        val extra = if (surplusRefundInfo.isNotBlank()) " (${surplusRefundInfo.trim()})" else ""
                        append("عودت مابه‌التفاوت مازاد اعتبار طلایی: ${PersianFormatters.formatCurrency(goldSurplusAmount)} ت ($methodTitle$extra)")
                    }
                }
            }
        }
    }

    // منطق ذخیره و ثبت فاکتور
    val performSaveInvoice: (Boolean) -> Unit = performSaveInvoice@{ shouldGeneratePdf ->
        if (isSavingInvoice) return@performSaveInvoice
        isSavingInvoice = true

        val newAcc = if (isBuyMode && (sellerCardNumber.isNotBlank() || sellerAccountNumber.isNotBlank() || sellerShabaNumber.isNotBlank())) {
            com.example.data.model.CustomerBankAccount(
                id = selectedCustomerAccountPresetId ?: java.util.UUID.randomUUID().toString(),
                bankName = sellerBankName,
                cardNumber = sellerCardNumber,
                accountNumber = sellerAccountNumber,
                shabaNumber = sellerShabaNumber,
                ownerName = sellerAccountOwnerName.ifBlank { customerName }
            )
        } else null

        val combinedNotes = listOf(creditInvoiceBreakdownNotes, invoiceNotes.trim())
            .filter { it.isNotBlank() }
            .joinToString(" | ")

        val usedGoldList = if (!isBuyMode && isCreditApplied && isGoldCreditEnabled) selectedGoldCreditsList else emptyList()
        val usedTomanList = if (!isBuyMode && isCreditApplied && isTomanCreditEnabled && settlementPlan.tomanAppliedToInvoice > 0L) activeTomanCredits else emptyList()

        viewModel.saveAndIssueInvoice(
            customerName = customerName,
            customerPhone = customerPhone,
            itemTitle = itemTitle,
            notes = combinedNotes,
            paymentMethod = effectivePaymentMethod,
            installmentPrepaymentMethod = if (paymentMainTab == "INSTALLMENT") effectiveInstallmentPrepaymentMethod else "POS",
            paidAmount = parsedPaidAmount,
            remainingAmount = remainingAmount,
            isSettled = isSettled,
            dueDateShamsi = dueDateShamsi,
            dueTimestamp = dueTimestamp,
            hasDueReminder = hasDueReminder,
            bankAccountInfo = selectedBankAccountInfo,
            installmentsJson = effectiveInstallmentsJson,
            appliedCredit = usedGoldList.firstOrNull() ?: usedTomanList.firstOrNull(),
            selectedGoldCredits = usedGoldList,
            goldCreditRevaluations = settlementPlan.goldCreditsRevalued,
            usedTomanCredits = usedTomanList,
            tomanAmountDeducted = settlementPlan.tomanAppliedToInvoice,
            goldSurplusAmount = goldSurplusAmount,
            goldSurplusToFixedCredit = goldSurplusHandlingMode == "TO_FIXED_CREDIT",
            todayGoldPriceUsedForCredit = if (usedGoldList.isNotEmpty()) parsedCredit18kRate else 0L,
            revaluedCreditAmount = effectiveAppliedCredit,
            creditSurplusRefundAmount = surplusRefundToCustomer,
            creditSurplusRefundMethod = if (surplusRefundToCustomer > 0L) surplusRefundMethod else "",
            creditSurplusRefundInfo = if (surplusRefundToCustomer > 0L) surplusRefundInfo.trim() else "",
            customerBankAccount = newAcc,
            onComplete = { savedInvoice ->
                if (shouldGeneratePdf) {
                    val launched = exportController.launchFileExport(
                        key = "issue_invoice_pdf_${savedInvoice.id}",
                        label = "در حال تولید PDF فاکتور...",
                        producer = { isCancelled ->
                            PdfExportHelper.buildSalesInvoicePdfFileAsync(context, savedInvoice, isCancelled)
                        },
                        onReady = { pdfFile ->
                            isSavingInvoice = false
                            PdfExportHelper.shareSalesInvoicePdfFile(context, savedInvoice, pdfFile)
                            onDismiss()
                        },
                        onError = {
                            isSavingInvoice = false
                            com.example.data.util.showExportToast(context, "خطا در تولید فایل PDF فاکتور", longDuration = true)
                            onDismiss()
                        },
                        onCancel = {
                            isSavingInvoice = false
                            com.example.data.util.showExportToast(context, "فاکتور ثبت شد؛ تولید PDF لغو گردید")
                            onDismiss()
                        }
                    )
                    if (!launched) {
                        isSavingInvoice = false
                        onDismiss()
                    }
                } else {
                    isSavingInvoice = false
                    onDismiss()
                }
            },
            onError = {
                isSavingInvoice = false
            }
        )
    }

    // بررسی صحت مبالغ/روش‌های پرداخت و خالی بودن مشخصات مشتری پیش از ثبت
    val onInitiateInvoiceSubmission: (Boolean) -> Unit = { shouldGeneratePdf ->
        focusManager.clearFocus()
        keyboardController?.hide()

        val validationResult = com.example.data.util.InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = isBuyMode,
            isCreditFullClosure = isCreditFullClosure,
            finalPrice = finalPrice,
            netCustomerPayable = netCustomerPayable,
            buyPaymentMethod = buyPaymentMethod,
            buyPaymentSources = buyPaymentSources,
            sellerCardNumber = sellerCardNumber,
            sellerAccountNumber = sellerAccountNumber,
            sellerShabaNumber = sellerShabaNumber,
            paymentMainTab = paymentMainTab,
            cashCheckedCount = checkedCount,
            totalCashModePaid = totalCashModePaid,
            totalInstallmentPrepayment = totalInstallmentPrepayment,
            installmentCount = installmentCount,
            installmentsList = installmentsList
        )

        when (validationResult) {
            is com.example.data.util.InvoiceValidationResult.Invalid -> {
                validationErrorDialog = validationResult
            }
            com.example.data.util.InvoiceValidationResult.Valid -> {
                val cleanName = customerName.trim()
                val cleanPhone = PersianFormatters.normalizeToEnglishDigits(customerPhone).trim()
                when {
                    cleanName.isEmpty() && cleanPhone.isEmpty() -> {
                        pendingGeneratePdf = shouldGeneratePdf
                        showNoCustomerConfirmDialog = true
                    }
                    cleanName.isNotEmpty() && (cleanPhone.isEmpty() || cleanPhone.none { it.isDigit() }) -> {
                        validationErrorDialog = com.example.data.util.InvoiceValidationResult.Invalid(
                            title = "شماره موبایل مشتری الزامی است",
                            message = if (isBuyMode) {
                                "برای ثبت مشخصات فروشنده، وارد کردن شماره همراه الزامی است.\n\nمشتری بدون شماره تلفن قابل ذخیره نیست."
                            } else {
                                "برای ثبت مشخصات خریدار، وارد کردن شماره همراه الزامی است.\n\nمشتری بدون شماره تلفن قابل ذخیره نیست."
                            }
                        )
                    }
                    else -> {
                        performSaveInvoice(shouldGeneratePdf)
                    }
                }
            }
        }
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
            val configuration = LocalConfiguration.current
            val isLandscapeTablet = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE &&
                configuration.smallestScreenWidthDp >= 600
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .statusBarsPadding()
                    .padding(bottom = effectiveBottomInset),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(if (isLandscapeTablet) 0.70f else 1f)
                        .fillMaxHeight(0.96f)
                        .border(
                            width = if (colors.isGlass) 1.2.dp else 1.dp,
                            brush = if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder),
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        },
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = colors.cardElevated,
                    tonalElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding()
                    ) {
                        if (exportController.isExporting) {
                            com.example.data.util.DocumentExportProgressBanner(
                                controller = exportController,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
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

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isBuyMode) "صدور فاکتور رسمی خرید طلا" else "صدور فاکتور رسمی فروش طلا",
                        color = colors.textPrimary,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isBuyMode) EmeraldGlow.copy(alpha = 0.15f) else GoldPrimary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = if (isBuyMode) EmeraldGlow else GoldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

            // Scrollable Content
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    }
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // فیلد جستجوی خریدار یا فروشنده
                CompactInvoiceInputField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    hint = if (isBuyMode) "جستجوی سریع فروشنده با نام یا شماره موبایل..." else "جستجوی سریع خریدار با نام یا شماره موبایل...",
                    icon = Icons.Default.Search,
                    iconTint = if (isBuyMode) EmeraldGlow else GoldPrimary,
                    unfocusedBorderColor = if (isBuyMode) Color(0xFF059669) else GoldPrimary,
                    unfocusedBorderWidth = 2.2.dp,
                    onFocusChanged = { isSearchFocused = it },
                    trailingContent = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "پاک کردن",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                )

                // نتایج پیدا شده مشتریان یا آخرین ۳ مشتری ثبت شده هنگام فوکوس
                val isShowingRecent = searchQuery.isBlank() && isSearchFocused && recentCustomers.isNotEmpty()
                val displayedCustomers = if (searchQuery.isNotBlank()) searchResults else if (isSearchFocused) recentCustomers else emptyList()

                AnimatedVisibility(
                    visible = displayedCustomers.isNotEmpty(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.cardBackground)
                            .border(1.dp, (if (isBuyMode) EmeraldGlow else GoldPrimary).copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isShowingRecent) {
                                    if (isBuyMode) "آخرین فروشندگان ثبت‌شده (انتخاب سریع):" else "آخرین خریداران ثبت‌شده (انتخاب سریع):"
                                } else {
                                    if (isBuyMode) "فروشندگان موجود (لمس جهت انتخاب):" else "خریداران موجود (لمس جهت انتخاب):"
                                },
                                color = if (isBuyMode) EmeraldGlow else GoldPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isShowingRecent) "${recentCustomers.size} مورد اخیر" else "${searchResults.size} مورد",
                                color = colors.textSecondary,
                                fontSize = 10.5.sp
                            )
                        }

                        displayedCustomers.forEach { cust ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.cardElevated.copy(alpha = 0.7f))
                                    .clickable {
                                        customerName = cust.name
                                        customerPhone = cust.phone
                                        searchQuery = ""
                                        isSearchFocused = false
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        if (isBuyMode) {
                                            val savedAccs = com.example.data.model.CustomerBankAccount.parseList(cust.bankAccountsJson)
                                            val firstAcc = savedAccs.firstOrNull()
                                            if (firstAcc != null) {
                                                selectedCustomerAccountPresetId = firstAcc.id
                                                sellerCardNumber = firstAcc.cardNumber
                                                sellerAccountNumber = firstAcc.accountNumber
                                                sellerShabaNumber = firstAcc.shabaNumber
                                                sellerBankName = firstAcc.bankName
                                                sellerAccountOwnerName = firstAcc.ownerName
                                            } else {
                                                selectedCustomerAccountPresetId = null
                                            }
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = if (isBuyMode) EmeraldGlow else GoldLight,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = cust.name,
                                        color = colors.textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = PersianFormatters.toPersianDigits(cust.phone),
                                        color = CyanAccent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "انتخاب",
                                        tint = EmeraldGlow,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // سطر مشخصات خریدار یا فروشنده (بدون لیبل‌های حجیم، دارای Hint داخلی)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactInvoiceInputField(
                        value = customerName,
                        onValueChange = { customerName = it },
                        hint = if (isBuyMode) "نام و نام خانوادگی فروشنده" else "نام و نام خانوادگی خریدار",
                        icon = Icons.Default.Person,
                        iconTint = if (isBuyMode) EmeraldGlow else GoldLight,
                        keyboardType = KeyboardType.Text,
                        modifier = Modifier.weight(1.1f)
                    )

                    CompactInvoiceInputField(
                        value = customerPhone,
                        onValueChange = { customerPhone = it },
                        hint = if (customerName.isNotBlank()) {
                            if (isBuyMode) "شماره همراه فروشنده *" else "شماره همراه خریدار *"
                        } else {
                            if (isBuyMode) "شماره همراه فروشنده" else "شماره همراه خریدار"
                        },
                        icon = Icons.Default.Phone,
                        iconTint = CyanAccent,
                        keyboardType = KeyboardType.Phone,
                        textDirectionLtr = true,
                        modifier = Modifier.weight(0.9f)
                    )
                }

                // -------------------------------------------------------------
                // بخش اقلام و طلاهای ثبت‌شده در فاکتور
                // -------------------------------------------------------------
                if (hasMultiGoldItems) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.cardBackground)
                            .border(1.dp, GoldPrimary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ShoppingCart,
                                    contentDescription = null,
                                    tint = GoldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "اقلام طلا در این فاکتور (${PersianFormatters.toPersianDigits(invoiceGoldItems.size.toString())} قلم):",
                                    color = colors.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            TextButton(
                                onClick = onDismiss,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("+ افزودن طلای دیگر", fontSize = 11.5.sp, color = GoldLight, fontWeight = FontWeight.Bold)
                            }
                        }

                        // لیست کارت‌های اقلام با قابلیت حذف (فقط حذف، بدون ویرایش)
                        invoiceGoldItems.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.cardElevated)
                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(GoldPrimary.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = PersianFormatters.toPersianDigits((index + 1).toString()),
                                            color = GoldPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        val isItemStdCoin = item.isStandardCoinItem()
                                        val itemSerials = item.resolvedSerialList()
                                        Text(
                                            text = item.title + if (item.barcode.isBlank() && itemSerials.isEmpty()) " (بدون بارکد)" else "",
                                            color = colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        val assaySuffix = if (item.assayNumber.isNotBlank()) {
                                            " | شماره انگ: ${PersianFormatters.toPersianDigits(item.assayNumber)}"
                                        } else ""
                                        val countPrefix = if (!isItemStdCoin && item.count > 1) {
                                            "تعداد: ${PersianFormatters.toPersianDigits(item.count.toString())} عدد | "
                                        } else ""
                                        Text(
                                            text = if (isItemStdCoin) {
                                                "تعداد: ${PersianFormatters.toPersianDigits(item.count.coerceAtLeast(1).toString())} عدد | عیار: ${PersianFormatters.toPersianDigits(item.carat.toString())}"
                                            } else {
                                                "${countPrefix}وزن: ${PersianFormatters.formatWeight(item.netWeight)} گرم | عیار: ${PersianFormatters.toPersianDigits(item.carat.toString())}$assaySuffix"
                                            },
                                            color = colors.textSecondary,
                                            fontSize = 10.5.sp
                                        )
                                        if (itemSerials.isNotEmpty()) {
                                            val serialLabel = if (itemSerials.size > 1) {
                                                "سریال‌ها (${PersianFormatters.toPersianDigits(itemSerials.size.toString())}): ${itemSerials.joinToString("، ")}"
                                            } else {
                                                "بارکد/سریال: ${itemSerials.first()}"
                                            }
                                            Text(
                                                text = serialLabel,
                                                color = GoldPrimary,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2
                                            )
                                        }
                                        if (item.description.isNotBlank()) {
                                            Text(
                                                text = "توضیح: ${item.description}",
                                                color = colors.textSecondary,
                                                fontSize = 10.sp,
                                                maxLines = 2
                                            )
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${PersianFormatters.formatCurrency(item.finalPrice)} ت",
                                        color = EmeraldGlow,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )

                                    // دکمه حذف قلم طلا
                                    IconButton(
                                        onClick = { viewModel.removeGoldItemFromInvoice(item.id) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "حذف این قلم طلا",
                                            tint = Color(0xFFEF4444),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // خلاصه سرجمع اقلام
                        val multiStdCoinCount = invoiceGoldItems.filter {
                            it.goldType == com.example.data.model.GoldType.COIN && it.netWeight <= 0.0001 && !it.title.contains("پارسیان")
                        }.sumOf { it.count.coerceAtLeast(1) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(GoldPrimary.copy(alpha = 0.1f))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when {
                                    netGoldWeight > 0.0001 && multiStdCoinCount > 0 ->
                                        "وزن: ${PersianFormatters.formatWeight(netGoldWeight)} گ | ${PersianFormatters.toPersianDigits(multiStdCoinCount.toString())} سکه"
                                    multiStdCoinCount > 0 ->
                                        "مجموع تعداد: ${PersianFormatters.toPersianDigits(multiStdCoinCount.toString())} عدد سکه"
                                    else ->
                                        "مجموع وزن: ${PersianFormatters.formatWeight(netGoldWeight)} گرم"
                                },
                                color = colors.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "جمع کل: ${PersianFormatters.formatCurrency(finalPrice)} ت",
                                color = GoldPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                } else {
                    // اگر کاربر تمام اقلام را از فاکتور حذف کرده باشد، هشدار سبد خالی و دکمه بازگشت نمایش داده می‌شود
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFEF4444).copy(alpha = 0.08f))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ShoppingCart,
                            contentDescription = null,
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = "هیچ قلم طلایی در فاکتور ثبت نشده است!",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "برای صدور فاکتور، ابتدا در صفحه اصلی دکمه «اضافه کردن طلا به فاکتور» را بزنید.",
                            color = colors.textSecondary,
                            fontSize = 11.5.sp
                        )
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, GoldPrimary)
                        ) {
                            Text(
                                text = "بازگشت و افزودن طلا",
                                color = GoldPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // -------------------------------------------------------------
                // بخش نحوه پرداختی: حالت خرید طلا vs حالت فروش طلا
                // -------------------------------------------------------------
                if (isBuyMode) {
                    BuyModePaymentSection(
                        finalPrice = finalPrice,
                        customerName = customerName,
                        customerPhone = customerPhone,
                        currentCustomerSavedAccounts = currentCustomerSavedAccounts,
                        bankAccounts = bankAccounts,
                        sellerCardNumber = sellerCardNumber,
                        onSellerCardNumberChange = { sellerCardNumber = it },
                        sellerAccountNumber = sellerAccountNumber,
                        onSellerAccountNumberChange = { sellerAccountNumber = it },
                        sellerShabaNumber = sellerShabaNumber,
                        onSellerShabaNumberChange = { sellerShabaNumber = it },
                        sellerBankName = sellerBankName,
                        onSellerBankNameChange = { sellerBankName = it },
                        sellerAccountOwnerName = sellerAccountOwnerName,
                        onSellerAccountOwnerNameChange = { sellerAccountOwnerName = it },
                        selectedCustomerAccountPresetId = selectedCustomerAccountPresetId,
                        onSelectedCustomerAccountPresetIdChange = { selectedCustomerAccountPresetId = it },
                        buyPaymentMethod = buyPaymentMethod,
                        onBuyPaymentMethodChange = { buyPaymentMethod = it },
                        buyPaymentSources = buyPaymentSources,
                        onBuyPaymentSourcesChange = { buyPaymentSources = it },
                        onSaveCustomerBankAccount = { acc ->
                            viewModel.saveCustomerBankAccount(
                                customerPhone = customerPhone,
                                customerName = customerName,
                                account = acc,
                                customerId = matchedCustomerForCredits?.id ?: 0L
                            )
                        }
                    )
                } else {
                    // -------------------------------------------------------------
                    // بخش نحوه تسویه و پرداخت حالت فروش طلا (شامل پرداخت از اعتبار مشتری، نقد، کارتخوان، اقساطی)
                    // -------------------------------------------------------------
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.cardBackground)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "نحوه تسویه و پرداخت:",
                                color = colors.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (effectiveAppliedCredit > 0L) {
                                Text(
                                    text = if (netCustomerPayable > 0L) {
                                        "خالص قابل پرداخت پس از کسر اعتبار: ${PersianFormatters.formatCurrency(netCustomerPayable)} تومان"
                                    } else {
                                        "کل مبلغ فاکتور از محل اعتبار خرید تسویه شد"
                                    },
                                    color = EmeraldGlow,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Default.Payment,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // بخش پرداخت از اعتبار خرید مشتری (داخل بخش تسویه و پرداخت)
                    AnimatedVisibility(
                        visible = candidateCredits.isNotEmpty(),
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        CustomerPurchaseCreditSection(
                            activeGoldCredits = activeGoldCredits,
                            activeTomanCredits = activeTomanCredits,
                            totalActiveTomanBalance = totalActiveTomanBalance,
                            isCreditApplied = isCreditApplied,
                            isGoldCreditEnabled = isGoldCreditEnabled,
                            selectedGoldCreditIds = selectedGoldCreditIds,
                            isTomanCreditEnabled = isTomanCreditEnabled,
                            creditRate18kInput = creditRate18kInput,
                            defaultToday18k = defaultToday18k,
                            coinPriceOverridesInput = coinPriceOverridesInput,
                            allGoldCreditsRevaluedMap = allGoldCreditsRevaluedMap,
                            settlementPlan = settlementPlan,
                            newInvoiceFinalPrice = finalPrice,
                            onToggleCreditApplied = { checked ->
                                hasUserToggledCredit = true
                                isCreditApplied = checked
                            },
                            onToggleGoldCreditEnabled = { checked ->
                                isGoldCreditEnabled = checked
                            },
                            onToggleGoldCreditItem = { crId, checked ->
                                selectedGoldCreditIds = if (checked) {
                                    selectedGoldCreditIds + crId
                                } else {
                                    selectedGoldCreditIds - crId
                                }
                            },
                            onToggleTomanCreditEnabled = { checked ->
                                isTomanCreditEnabled = checked
                            },
                            onCreditRate18kChange = { raw ->
                                hasUserEditedCreditRate = true
                                val digits = PersianFormatters.normalizeToEnglishDigits(raw)
                                    .replace(",", "")
                                    .filter { it.isDigit() }
                                val parsed = digits.toLongOrNull()
                                creditRate18kInput = if (parsed != null) PersianFormatters.formatCurrency(parsed) else digits
                            },
                            onResetToMarketRate = {
                                hasUserEditedCreditRate = false
                                val fallback = if (defaultToday18k > 0L) defaultToday18k else (activeGoldCredits.firstOrNull()?.originalPricePerGram ?: 0L)
                                creditRate18kInput = if (fallback > 0L) PersianFormatters.formatCurrency(fallback) else ""
                            },
                            onCoinOverrideChange = { itemId, raw ->
                                val digits = PersianFormatters.normalizeToEnglishDigits(raw)
                                    .replace(",", "")
                                    .filter { it.isDigit() }
                                val parsed = digits.toLongOrNull()
                                val formatted = if (parsed != null) PersianFormatters.formatCurrency(parsed) else digits
                                coinPriceOverridesInput = coinPriceOverridesInput.toMutableMap().apply {
                                    put(itemId, formatted)
                                }
                            }
                        )
                    }

                    if (isCreditFullClosure) {
                        CreditFullClosureSettlementCard(
                            effectiveAppliedCredit = effectiveAppliedCredit,
                            newInvoiceFinalPrice = finalPrice,
                            settlementPlan = settlementPlan,
                            goldSurplusHandlingMode = goldSurplusHandlingMode,
                            onGoldSurplusHandlingModeChange = { goldSurplusHandlingMode = it },
                            surplusRefundMethod = surplusRefundMethod,
                            onSurplusRefundMethodChange = { surplusRefundMethod = it },
                            surplusRefundInfo = surplusRefundInfo,
                            onSurplusRefundInfoChange = { surplusRefundInfo = it }
                        )
                    } else {
                    // تب‌های اصلی پرداخت: نقد و اقساطی
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PaymentMethodTab(
                            title = "نقد",
                            icon = Icons.Default.MonetizationOn,
                            isSelected = paymentMainTab == "CASH",
                            onClick = { paymentMainTab = "CASH" },
                            modifier = Modifier.weight(1f)
                        )
                        PaymentMethodTab(
                            title = "اقساطی",
                            icon = Icons.Default.CreditCard,
                            isSelected = paymentMainTab == "INSTALLMENT",
                            onClick = { paymentMainTab = "INSTALLMENT" },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // تب نقد: امکان تیک زدن کارتخوان (تکی یا چندگانه)، واریزی (تکی یا چندگانه + شخص ثالث) و نقدی
                    if (paymentMainTab == "CASH") {
                        val isCashDisabled = isSingleAutoFullCashMode
                        val cashHint = if (isSingleAutoFullCashMode) {
                            "مبلغ نقدی: ${PersianFormatters.formatCurrency(netCustomerPayable)} ت (تسویه کامل)"
                        } else {
                            "مبلغ نقدی (تومان)"
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.cardElevated)
                                .border(1.dp, if (colors.isDark && colors.isGlass) colors.cardBorder else Color(0xFF0284C7).copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "روش‌های پرداخت وجه (امکان انتخاب همزمان و افزودن چند کارتخوان یا واریزی):",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )

                            // ردیف اول: کارتخوان (تکی یا چند دستگاه مختلف)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isPosChecked) Color(0xFF0284C7).copy(alpha = 0.08f) else colors.cardBackground)
                                    .border(1.dp, if (isPosChecked) (if (colors.isDark && colors.isGlass) colors.cardBorderHighlight else Color(0xFF0284C7).copy(alpha = 0.4f)) else colors.cardBorder, RoundedCornerShape(10.dp))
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
                                                if (!checked && checkedCount <= 1) {
                                                    // حداقل یک گزینه
                                                } else {
                                                    isPosChecked = checked
                                                }
                                            },
                                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF0284C7))
                                        )
                                        Icon(Icons.Default.PointOfSale, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "کارتخوان بانکی",
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isPosChecked) FontWeight.Bold else FontWeight.Medium,
                                            color = colors.textPrimary
                                        )
                                    }

                                    if (isPosChecked && cashPosEntries.size == 1 && !isSingleAutoFullCashMode && cashModeDifference > 0L) {
                                        TextButton(
                                            onClick = {
                                                val nextVal = PersianFormatters.formatCurrency(parsedPosAmount + cashModeDifference)
                                                cashPosEntries = cashPosEntries.mapIndexed { idx, item ->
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
                                        entries = cashPosEntries,
                                        onEntriesChange = { updated ->
                                            cashPosEntries = updated.ifEmpty {
                                                listOf(SalesPosPaymentEntry(selectedPosDevice = posDevices.firstOrNull()))
                                            }
                                        },
                                        posDevices = posDevices,
                                        isSingleAutoFullMode = isSingleAutoFullCashMode,
                                        remainingDifference = cashModeDifference,
                                        autoFullAmount = netCustomerPayable,
                                        isPrepaymentMode = false,
                                        showTrackingCode = false,
                                        addButtonTestTag = "add_cash_pos_source_button"
                                    )
                                }
                            }

                            // ردیف دوم: واریزی به حساب (تکی یا چند واریز مختلف و شخص ثالث)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isDepositChecked) Color(0xFF0284C7).copy(alpha = 0.08f) else colors.cardBackground)
                                    .border(1.dp, if (isDepositChecked) (if (colors.isDark && colors.isGlass) colors.cardBorderHighlight else Color(0xFF0284C7).copy(alpha = 0.4f)) else colors.cardBorder, RoundedCornerShape(10.dp))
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
                                                if (!checked && checkedCount <= 1) {
                                                    // حداقل یک گزینه
                                                } else {
                                                    isDepositChecked = checked
                                                }
                                            },
                                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF0284C7))
                                        )
                                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "واریزی به حساب بانکی",
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isDepositChecked) FontWeight.Bold else FontWeight.Medium,
                                            color = colors.textPrimary
                                        )
                                    }

                                    if (isDepositChecked && cashDepositEntries.size == 1 && !isSingleAutoFullCashMode && cashModeDifference > 0L) {
                                        TextButton(
                                            onClick = {
                                                val nextVal = PersianFormatters.formatCurrency(parsedDepositAmount + cashModeDifference)
                                                cashDepositEntries = cashDepositEntries.mapIndexed { idx, item ->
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
                                        entries = cashDepositEntries,
                                        onEntriesChange = { updated ->
                                            cashDepositEntries = updated.ifEmpty {
                                                listOf(SalesDepositPaymentEntry(selectedBankAccount = bankAccounts.firstOrNull()))
                                            }
                                        },
                                        bankAccounts = bankAccounts,
                                        customBankInput = customBankInput,
                                        isSingleAutoFullMode = isSingleAutoFullCashMode,
                                        remainingDifference = cashModeDifference,
                                        autoFullAmount = netCustomerPayable,
                                        isPrepaymentMode = false,
                                        showDatePicker = true,
                                        showThirdPartyToggle = true,
                                        addButtonLabel = "افزودن واریز جدید +",
                                        addButtonTestTag = "add_cash_deposit_source_button"
                                    )
                                }
                            }

                            // ردیف سوم: پرداخت نقدی
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isCashChecked) Color(0xFF0284C7).copy(alpha = 0.08f) else colors.cardBackground)
                                    .border(1.dp, if (isCashChecked) (if (colors.isDark && colors.isGlass) colors.cardBorderHighlight else Color(0xFF0284C7).copy(alpha = 0.4f)) else colors.cardBorder, RoundedCornerShape(10.dp))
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
                                                if (!checked && checkedCount <= 1) {
                                                    // حداقل یک گزینه باید تیک داشته باشد
                                                } else {
                                                    isCashChecked = checked
                                                }
                                            },
                                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF0284C7))
                                        )
                                        Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "پرداخت نقدی (وجه نقد)",
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isCashChecked) FontWeight.Bold else FontWeight.Medium,
                                            color = colors.textPrimary
                                        )
                                    }

                                    if (isCashChecked && !isSingleAutoFullCashMode && cashModeDifference > 0L) {
                                        TextButton(
                                            onClick = {
                                                cashAmountInput = PersianFormatters.formatCurrency(parsedCashAmount + cashModeDifference)
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text("+ تخصیص مانده", fontSize = 10.5.sp, color = EmeraldGlow, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                if (isCashChecked) {
                                    CompactInvoiceInputField(
                                        value = if (isCashDisabled) "" else cashAmountInput,
                                        onValueChange = { newVal ->
                                            val digits = PersianFormatters.normalizeToEnglishDigits(newVal).replace(",", "").filter { it.isDigit() }
                                            val num = digits.toLongOrNull()
                                            cashAmountInput = if (num != null) PersianFormatters.formatCurrency(num) else digits
                                        },
                                        hint = cashHint,
                                        icon = Icons.Default.MonetizationOn,
                                        iconTint = EmeraldGlow,
                                        keyboardType = KeyboardType.Number,
                                        textDirectionLtr = true,
                                        highlightOnFocus = true,
                                        enabled = !isCashDisabled,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            // خلاصه وضعیت پرداخت نقدی
                            val isBalancedCash = cashModeDifference == 0L
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (!isSingleAutoFullCashMode && !isBalancedCash) Color(0xFFF59E0B).copy(alpha = 0.12f)
                                        else EmeraldGlow.copy(alpha = 0.12f)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isSingleAutoFullCashMode) {
                                    if (isBalancedCash) {
                                        Text("✅ مجموع پرداخت‌ها برابر با کل فاکتور است", color = EmeraldGlow, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        Text("${PersianFormatters.formatCurrency(totalCashModePaid)} ت", color = EmeraldGlow, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                    } else if (cashModeDifference > 0L) {
                                        Text("مجموع: ${PersianFormatters.formatCurrency(totalCashModePaid)} ت | کسری: ${PersianFormatters.formatCurrency(cashModeDifference)} ت", color = Color(0xFFF59E0B), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        Text("کسری دارد", color = Color(0xFFF59E0B), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    } else {
                                        Text("مجموع پرداخت‌ها: ${PersianFormatters.formatCurrency(totalCashModePaid)} ت (سقف: ${PersianFormatters.formatCurrency(netCustomerPayable)} ت)", color = Color(0xFFF59E0B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text("مازاد بر سقف", color = Color(0xFFF59E0B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    val singleMethodName = if (isPosChecked) "دستگاه کارتخوان" else if (isDepositChecked) "واریزی به حساب" else "وجه نقد"
                                    Text("تسویه کامل به روش $singleMethodName", color = EmeraldGlow, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Text("${PersianFormatters.formatCurrency(netCustomerPayable)} ت", color = EmeraldGlow, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }

                    if (paymentMainTab == "INSTALLMENT") {
                        InstallmentPaymentSection(
                            finalPrice = netCustomerPayable,
                            isInstallmentPosChecked = isInstallmentPosChecked,
                            onInstallmentPosCheckedChange = { isInstallmentPosChecked = it },
                            installmentPosEntries = installmentPosEntries,
                            onInstallmentPosEntriesChange = { updated ->
                                installmentPosEntries = updated.ifEmpty {
                                    listOf(SalesPosPaymentEntry(selectedPosDevice = posDevices.firstOrNull()))
                                }
                            },
                            posDevices = posDevices,
                            isInstallmentDepositChecked = isInstallmentDepositChecked,
                            onInstallmentDepositCheckedChange = { isInstallmentDepositChecked = it },
                            installmentDepositEntries = installmentDepositEntries,
                            onInstallmentDepositEntriesChange = { updated ->
                                installmentDepositEntries = updated.ifEmpty {
                                    listOf(SalesDepositPaymentEntry(selectedBankAccount = bankAccounts.firstOrNull()))
                                }
                            },
                            bankAccounts = bankAccounts,
                            customBankInput = customBankInput,
                            isInstallmentCashChecked = isInstallmentCashChecked,
                            onInstallmentCashCheckedChange = { isInstallmentCashChecked = it },
                            installmentCashAmountInput = installmentCashAmountInput,
                            onInstallmentCashAmountChange = { installmentCashAmountInput = it },
                            installmentCheckedCount = installmentCheckedCount,
                            parsedInstallmentPosAmount = parsedInstallmentPosAmount,
                            parsedInstallmentDepositAmount = parsedInstallmentDepositAmount,
                            parsedInstallmentCashAmount = parsedInstallmentCashAmount,
                            totalInstallmentPrepayment = totalInstallmentPrepayment,
                            remainingAmount = remainingAmount,
                            installmentPrepaymentDifference = installmentPrepaymentDifference,
                            installmentCount = installmentCount,
                            onInstallmentCountChange = { installmentCount = it },
                            installmentIntervalDays = installmentIntervalDays,
                            onInstallmentIntervalDaysChange = { installmentIntervalDays = it },
                            installmentsList = installmentsList,
                            onInstallmentsListChange = { installmentsList = it },
                            onOpenDatePickerForInstallment = { pair -> installmentForDatePicker = pair },
                            selectedDueDays = selectedDueDays,
                            onSelectedDueDaysChange = { selectedDueDays = it },
                            customDueDateInput = customDueDateInput,
                            onCustomDueDateInputChange = { customDueDateInput = it },
                            hasDueReminder = hasDueReminder,
                            onHasDueReminderChange = { hasDueReminder = it }
                        )
                    }
                    }
                }
                }

                // توضیحات اختیاری فاکتور (در کنار شرح خودکار اعتبار خرید در زمان ثبت درج می‌شود)
                CompactInvoiceInputField(
                    value = invoiceNotes,
                    onValueChange = { invoiceNotes = it },
                    hint = if (creditInvoiceBreakdownNotes.isNotBlank()) "توضیحات تکمیلی فاکتور (شرح اعتبار به‌صورت خودکار اضافه می‌شود)" else "توضیحات فاکتور (اختیاری)",
                    icon = Icons.Default.ReceiptLong,
                    iconTint = CyanAccent,
                    keyboardType = KeyboardType.Text,
                    highlightOnFocus = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invoice_notes_input")
                )

                // خلاصه ارقام و پیش‌نمایش فاکتور
                if (hasMultiGoldItems) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "ریز محاسبات هر قلم طلا (${PersianFormatters.toPersianDigits(invoiceGoldItems.size.toString())} قلم):",
                            color = colors.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // کارت مجزا برای هر قلم کالا / طلا
                    invoiceGoldItems.forEachIndexed { index, item ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.cardBackground)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                // هدر کارت قلم با عنوان و شماره ردیف و برچسب عیار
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
                                                .size(22.dp)
                                                .clip(CircleShape)
                                            .background(GoldPrimary.copy(alpha = 0.15f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = PersianFormatters.toPersianDigits((index + 1).toString()),
                                                color = GoldPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = item.title,
                                            color = colors.textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    // برچسب عیار
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(CyanAccent.copy(alpha = 0.12f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "${PersianFormatters.toPersianDigits(if (item.carat == 750 || item.carat == 18) "18" else item.carat.toString())} عیار",
                                            color = CyanAccent,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp), color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.8.dp)

                                val isItemStdCoin = item.isStandardCoinItem()
                                if (item.barcode.isBlank()) {
                                    InvoiceSummaryRow("وضعیت بارکد:", "ثبت آزاد (فاقد بارکد)", valueColor = GoldPrimary, isBold = true)
                                }
                                if (item.description.isNotBlank()) {
                                    InvoiceSummaryRow("توضیح قلم:", item.description)
                                }
                                if (isItemStdCoin) {
                                    InvoiceSummaryRow("تعداد سکه:", "${PersianFormatters.toPersianDigits(item.count.coerceAtLeast(1).toString())} عدد", valueColor = EmeraldGlow, isBold = true)
                                    InvoiceSummaryRow("قیمت واحد سکه:", "${PersianFormatters.formatCurrency(item.pricePerGram)} تومان")
                                } else {
                                    InvoiceSummaryRow("وزن ناخالص قلم:", "${PersianFormatters.formatWeight(item.grossWeight)} گرم")
                                    if (item.stoneDeduction > 0) {
                                        InvoiceSummaryRow("کسر سنگ / نگین:", "- ${PersianFormatters.formatWeight(item.stoneDeduction)} گرم", valueColor = Color(0xFFEF4444))
                                    }
                                    InvoiceSummaryRow("وزن خالص طلا:", "${PersianFormatters.formatWeight(item.netWeight)} گرم", valueColor = EmeraldGlow, isBold = true)
                                    InvoiceSummaryRow("نرخ هر گرم ۱۸ عیار:", "${PersianFormatters.formatCurrency(item.pricePerGram)} تومان")
                                }

                                // اجرت و سود و مالیات
                                if (!isBuyMode && item.wageAmount > 0) {
                                    InvoiceSummaryRow("اجرت ساخت (${PersianFormatters.formatPercent(item.wagePercent)}):", "${PersianFormatters.formatCurrency(item.wageAmount)} تومان")
                                }
                                if (item.profitAmount > 0) {
                                    val itemProfitTitle = if (isBuyMode) "کسر کارمزد/سود خرید (${PersianFormatters.formatPercent(item.profitPercent)}):" else "سود فروشگاه (${PersianFormatters.formatPercent(item.profitPercent)}):"
                                    InvoiceSummaryRow(itemProfitTitle, "${PersianFormatters.formatCurrency(item.profitAmount)} تومان")
                                }
                                if (!isBuyMode && item.taxAmount > 0) {
                                    InvoiceSummaryRow("ارزش افزوده (${PersianFormatters.formatPercent(item.taxPercent)}):", "${PersianFormatters.formatCurrency(item.taxAmount)} تومان")
                                }

                                // متعلقات (سنگ/چرم/نگین)
                                if (item.accessoriesPrice > 0) {
                                    InvoiceSummaryRow("هزینه متعلقات (سنگ/چرم):", "+ ${PersianFormatters.formatCurrency(item.accessoriesPrice)} تومان", valueColor = CyanAccent, isBold = true)
                                }

                                // تخفیف
                                if (item.discountAmount > 0) {
                                    InvoiceSummaryRow("تخفیف این قلم:", "- ${PersianFormatters.formatCurrency(item.discountAmount)} تومان", valueColor = Color(0xFFEF4444), isBold = true)
                                }

                                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp), color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.8.dp)

                                // مبلغ نهایی این قلم
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(GoldPrimary.copy(alpha = 0.08f))
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "مبلغ قلم ${PersianFormatters.toPersianDigits((index + 1).toString())}:",
                                        color = colors.textPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${PersianFormatters.formatCurrency(item.finalPrice)} تومان",
                                        color = GoldPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }

                    // کارت جمع کل فاکتور و تسویه
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.cardBackground)
                            .border(1.2.dp, GoldPrimary.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "جمع کل محاسبات فاکتور:",
                                    color = GoldPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${PersianFormatters.toPersianDigits(invoiceGoldItems.size.toString())} قلم طلا",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp), color = colors.cardBorder, thickness = 1.dp)

                            val totalStdCoinCountSummary = invoiceGoldItems.filter {
                                it.goldType == com.example.data.model.GoldType.COIN && it.netWeight <= 0.0001 && !it.title.contains("پارسیان")
                            }.sumOf { it.count.coerceAtLeast(1) }
                            val nonCoinGrossWeightSummary = invoiceGoldItems.filterNot {
                                it.goldType == com.example.data.model.GoldType.COIN && it.netWeight <= 0.0001 && !it.title.contains("پارسیان")
                            }.sumOf { it.grossWeight }
                            if (totalStdCoinCountSummary > 0) {
                                InvoiceSummaryRow("مجموع تعداد سکه:", "${PersianFormatters.toPersianDigits(totalStdCoinCountSummary.toString())} عدد", valueColor = EmeraldGlow, isBold = true)
                            }
                            if (nonCoinGrossWeightSummary > 0.0001 || totalStdCoinCountSummary == 0) {
                                InvoiceSummaryRow("مجموع وزن ناخالص:", "${PersianFormatters.formatWeight(nonCoinGrossWeightSummary)} گرم")
                                if (stoneDeduction > 0) {
                                    InvoiceSummaryRow("مجموع کسر سنگ:", "- ${PersianFormatters.formatWeight(stoneDeduction)} گرم", valueColor = Color(0xFFEF4444))
                                }
                                InvoiceSummaryRow("مجموع وزن خالص کل:", "${PersianFormatters.formatWeight(netGoldWeight)} گرم", valueColor = EmeraldGlow, isBold = true)
                            }
                            if (accessoriesPrice > 0) {
                                InvoiceSummaryRow("مجموع هزینه متعلقات:", "+ ${PersianFormatters.formatCurrency(accessoriesPrice)} تومان", valueColor = CyanAccent)
                            }
                            if (discountAmount > 0) {
                                InvoiceSummaryRow("مجموع کل تخفیف‌ها:", "- ${PersianFormatters.formatCurrency(discountAmount)} تومان", valueColor = Color(0xFFEF4444), isBold = true)
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp), color = colors.cardBorder, thickness = 1.dp)

                            // Grand Total
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isBuyMode) "مبلغ کل پرداختی به فروشنده:" else "مبلغ کل فاکتور:",
                                    color = colors.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${PersianFormatters.formatCurrency(finalPrice)} تومان",
                                    color = GoldPrimary,
                                    fontSize = 17.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            if (!isBuyMode && effectiveAppliedCredit > 0L) {
                                if (settlementPlan.goldAppliedToInvoice > 0L) {
                                    InvoiceSummaryRow(
                                        title = "کسر اعتبار طلایی (به نرخ روز):",
                                        value = "- ${PersianFormatters.formatCurrency(settlementPlan.goldAppliedToInvoice)} تومان",
                                        valueColor = CyanAccent,
                                        isBold = true
                                    )
                                }
                                if (settlementPlan.tomanAppliedToInvoice > 0L) {
                                    InvoiceSummaryRow(
                                        title = "کسر از اعتبار ثابت تومانی:",
                                        value = "- ${PersianFormatters.formatCurrency(settlementPlan.tomanAppliedToInvoice)} تومان",
                                        valueColor = GoldPrimary,
                                        isBold = true
                                    )
                                }
                                if (goldSurplusAmount > 0L && goldSurplusHandlingMode == "TO_FIXED_CREDIT") {
                                    InvoiceSummaryRow(
                                        title = "مازاد منتقل‌شده به اعتبار ثابت تومانی:",
                                        value = "${PersianFormatters.formatCurrency(goldSurplusAmount)} تومان",
                                        valueColor = Color(0xFFF59E0B),
                                        isBold = true
                                    )
                                    InvoiceSummaryRow(
                                        title = "خالص پرداختی مشتری:",
                                        value = "۰ تومان (تسویه کامل)",
                                        valueColor = EmeraldGlow,
                                        isBold = true
                                    )
                                } else if (surplusRefundToCustomer > 0L) {
                                    InvoiceSummaryRow(
                                        title = "عودت مابه‌التفاوت به مشتری (صفر شدن حساب):",
                                        value = "${PersianFormatters.formatCurrency(surplusRefundToCustomer)} تومان",
                                        valueColor = Color(0xFFF59E0B),
                                        isBold = true
                                    )
                                    InvoiceSummaryRow(
                                        title = "خالص پرداختی مشتری:",
                                        value = "۰ تومان (تسویه کامل)",
                                        valueColor = EmeraldGlow,
                                        isBold = true
                                    )
                                } else {
                                    InvoiceSummaryRow(
                                        title = "خالص قابل پرداخت مشتری:",
                                        value = "${PersianFormatters.formatCurrency(netCustomerPayable)} تومان",
                                        valueColor = EmeraldGlow,
                                        isBold = true
                                    )
                                }
                            }

                            if (!isCreditFullClosure && paymentMainTab == "INSTALLMENT") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (effectiveAppliedCredit > 0L) "پیش‌پرداخت نقدی/کارتخوان:" else "پیش‌پرداخت دریافتی:",
                                        color = EmeraldGlow,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${PersianFormatters.formatCurrency(totalInstallmentPrepayment)} تومان",
                                        color = EmeraldGlow,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "مانده بدهی تسویه نشده:",
                                        color = Color(0xFFEF4444),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${PersianFormatters.formatCurrency(remainingAmount)} تومان",
                                        color = Color(0xFFEF4444),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.cardBackground)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(
                                text = if (isBuyMode) "خلاصه ارقام فاکتور خرید طلا:" else "خلاصه ارقام فاکتور فروش:",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )

                            if (isSingleStandardCoin) {
                                InvoiceSummaryRow("تعداد سکه:", "${PersianFormatters.toPersianDigits(singleCoinCount.toString())} عدد", valueColor = EmeraldGlow, isBold = true)
                                InvoiceSummaryRow("قیمت واحد سکه:", "${PersianFormatters.formatCurrency(pricePerGram)} تومان")
                            } else {
                                InvoiceSummaryRow("وزن ناخالص کل:", "${PersianFormatters.formatWeight(grossWeight)} گرم")
                                if (stoneDeduction > 0) {
                                    InvoiceSummaryRow("کسر سنگ و متعلقات:", "- ${PersianFormatters.formatWeight(stoneDeduction)} گرم", valueColor = Color(0xFFEF4444))
                                }
                                InvoiceSummaryRow("وزن خالص طلا:", "${PersianFormatters.formatWeight(netGoldWeight)} گرم", valueColor = EmeraldGlow, isBold = true)
                                InvoiceSummaryRow("نرخ هر گرم ۱۸ عیار:", "${PersianFormatters.formatCurrency(pricePerGram)} تومان")
                            }
                            if (result != null) {
                                if (!isBuyMode && !isSingleCoin && !isSingleNoWage && !isSingleMelted && result.wageAmount > 0) {
                                    InvoiceSummaryRow("اجرت ساخت (${PersianFormatters.formatPercent(result.wagePercent)}):", "${PersianFormatters.formatCurrency(result.wageAmount)} تومان")
                                }
                                if ((!isBuyMode || isSingleStandardCoin || isSingleMelted || isSingleIngot) && result.profitAmount > 0) {
                                    val profitTitle = if (isBuyMode) "کسر کارمزد/سود خرید (${PersianFormatters.formatPercent(result.profitPercent)}):" else "سود فروشگاه (${PersianFormatters.formatPercent(result.profitPercent)}):"
                                    InvoiceSummaryRow(profitTitle, "${PersianFormatters.formatCurrency(result.profitAmount)} تومان")
                                }
                                if (!isBuyMode && !isSingleNoWage && !isSingleMelted && result.taxAmount > 0) {
                                    InvoiceSummaryRow("ارزش افزوده (${PersianFormatters.formatPercent(result.taxPercent)}):", "${PersianFormatters.formatCurrency(result.taxAmount)} تومان")
                                }
                            }
                            if (accessoriesPrice > 0) {
                                InvoiceSummaryRow("هزینه متعلقات (سنگ/چرم):", "+ ${PersianFormatters.formatCurrency(accessoriesPrice)} تومان", valueColor = CyanAccent)
                            }
                            if (discountAmount > 0) {
                                InvoiceSummaryRow("تخفیف به مشتری:", "- ${PersianFormatters.formatCurrency(discountAmount)} تومان", valueColor = Color(0xFFEF4444), isBold = true)
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp), color = colors.cardBorder, thickness = 1.dp)

                            // Grand Total
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isBuyMode) "مبلغ کل پرداختی به فروشنده:" else "مبلغ کل فاکتور:",
                                    color = colors.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${PersianFormatters.formatCurrency(finalPrice)} تومان",
                                    color = GoldPrimary,
                                    fontSize = 17.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            if (!isBuyMode && effectiveAppliedCredit > 0L) {
                                if (settlementPlan.goldAppliedToInvoice > 0L) {
                                    InvoiceSummaryRow(
                                        title = "کسر اعتبار طلایی (به نرخ روز):",
                                        value = "- ${PersianFormatters.formatCurrency(settlementPlan.goldAppliedToInvoice)} تومان",
                                        valueColor = CyanAccent,
                                        isBold = true
                                    )
                                }
                                if (settlementPlan.tomanAppliedToInvoice > 0L) {
                                    InvoiceSummaryRow(
                                        title = "کسر از اعتبار ثابت تومانی:",
                                        value = "- ${PersianFormatters.formatCurrency(settlementPlan.tomanAppliedToInvoice)} تومان",
                                        valueColor = GoldPrimary,
                                        isBold = true
                                    )
                                }
                                if (goldSurplusAmount > 0L && goldSurplusHandlingMode == "TO_FIXED_CREDIT") {
                                    InvoiceSummaryRow(
                                        title = "مازاد منتقل‌شده به اعتبار ثابت تومانی:",
                                        value = "${PersianFormatters.formatCurrency(goldSurplusAmount)} تومان",
                                        valueColor = Color(0xFFF59E0B),
                                        isBold = true
                                    )
                                    InvoiceSummaryRow(
                                        title = "خالص پرداختی مشتری:",
                                        value = "۰ تومان (تسویه کامل)",
                                        valueColor = EmeraldGlow,
                                        isBold = true
                                    )
                                } else if (surplusRefundToCustomer > 0L) {
                                    InvoiceSummaryRow(
                                        title = "عودت مابه‌التفاوت به مشتری (صفر شدن حساب):",
                                        value = "${PersianFormatters.formatCurrency(surplusRefundToCustomer)} تومان",
                                        valueColor = Color(0xFFF59E0B),
                                        isBold = true
                                    )
                                    InvoiceSummaryRow(
                                        title = "خالص پرداختی مشتری:",
                                        value = "۰ تومان (تسویه کامل)",
                                        valueColor = EmeraldGlow,
                                        isBold = true
                                    )
                                } else {
                                    InvoiceSummaryRow(
                                        title = "خالص قابل پرداخت مشتری:",
                                        value = "${PersianFormatters.formatCurrency(netCustomerPayable)} تومان",
                                        valueColor = EmeraldGlow,
                                        isBold = true
                                    )
                                }
                            }

                            if (!isCreditFullClosure && paymentMainTab == "INSTALLMENT") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (effectiveAppliedCredit > 0L) "پیش‌پرداخت نقدی/کارتخوان:" else "پیش‌پرداخت دریافتی:",
                                        color = EmeraldGlow,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${PersianFormatters.formatCurrency(totalInstallmentPrepayment)} تومان",
                                        color = EmeraldGlow,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "مانده بدهی تسویه نشده:",
                                        color = Color(0xFFEF4444),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${PersianFormatters.formatCurrency(remainingAmount)} تومان",
                                        color = Color(0xFFEF4444),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

            // Bottom Action Buttons
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.cardElevated)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Button 1: ثبت و ارسال PDF
                Button(
                    onClick = {
                        onInitiateInvoiceSubmission(true)
                    },
                    enabled = hasMultiGoldItems && !isSavingInvoice,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("submit_invoice_pdf_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF059669),
                        contentColor = Color.White,
                        disabledContainerColor = Color(0xFF64748B).copy(alpha = 0.35f),
                        disabledContentColor = Color.White.copy(alpha = 0.65f)
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isSavingInvoice) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "در حال ثبت و صدور فاکتور...",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(20.dp))
                            Text(
                                text = "ثبت فاکتور و ایجاد فایل PDF",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Button 2: فقط ذخیره فاکتور در سیستم
                OutlinedButton(
                    onClick = {
                        onInitiateInvoiceSubmission(false)
                    },
                    enabled = hasMultiGoldItems && !isSavingInvoice,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("save_invoice_only_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (isSavingInvoice) "در حال ذخیره‌سازی..." else "فقط ذخیره در لیست فاکتورها",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (hasMultiGoldItems && !isSavingInvoice) colors.textPrimary else colors.textSecondary.copy(alpha = 0.55f)
                        )
                    }
                }
            }
        }
    }
}

        // پیام تایید ثبت بدون مشتری در صورت خالی بودن تکست‌باکس‌های نام و شماره همراه خریدار
        if (showNoCustomerConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showNoCustomerConfirmDialog = false },
                icon = {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF59E0B).copy(alpha = 0.16f))
                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "ثبت بدون مشتری",
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                },
                title = {
                    Text(
                        text = "تایید ثبت فاکتور بدون مشتری",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFF59E0B).copy(alpha = 0.12f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isBuyMode) "نام فروشنده و شماره همراه خالی است" else "نام خریدار و شماره همراه خالی است",
                                color = Color(0xFFF59E0B),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                        Text(
                            text = if (isBuyMode) "اطلاعات فروشنده وارد نشده است. آیا مایل به ثبت فاکتور به عنوان «فروشنده متفرقه / عمومی» هستید؟" else "اطلاعات خریدار وارد نشده است. آیا مایل به ثبت فاکتور به عنوان «مشتری متفرقه / عمومی» هستید؟",
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 22.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                },
                confirmButton = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showNoCustomerConfirmDialog = false },
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cancel_no_customer_button")
                        ) {
                            Text(
                                text = "انصراف",
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = {
                                showNoCustomerConfirmDialog = false
                                performSaveInvoice(pendingGeneratePdf)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (pendingGeneratePdf) Color(0xFF059669) else GoldPrimary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("confirm_no_customer_button")
                        ) {
                            Text(
                                text = if (pendingGeneratePdf) "ثبت و ایجاد" else "ذخیره",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        }
                    }
                },
                dismissButton = null,
                containerColor = colors.cardElevated,
                shape = RoundedCornerShape(20.dp)
            )
        }

        // دیالوگ انتخاب تاریخ سررسید مجزا برای هر قسط
        if (installmentForDatePicker != null) {
            val (targetIndex, targetInst) = installmentForDatePicker!!
            InstallmentDatePickerDialog(
                installmentNumber = targetInst.installmentNumber,
                initialShamsiDate = targetInst.dueDateShamsi,
                onDateSelected = { newShamsi, newTs ->
                    val list = installmentsList.toMutableList()
                    if (targetIndex in list.indices) {
                        list[targetIndex] = list[targetIndex].copy(
                            dueDateShamsi = newShamsi,
                            dueTimestamp = newTs
                        )
                        installmentsList = list
                    }
                    installmentForDatePicker = null
                },
                onDismiss = { installmentForDatePicker = null }
            )
        }

        if (validationErrorDialog != null) {
            val err = validationErrorDialog!!
            val isSwitchToCashAction = err.action == com.example.data.util.InvoiceValidationAction.SWITCH_TO_CASH_TAB
            AlertDialog(
                onDismissRequest = { validationErrorDialog = null },
                icon = {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF59E0B).copy(alpha = 0.16f))
                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Payment,
                            contentDescription = err.title,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                },
                title = {
                    Text(
                        text = err.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                text = {
                    Text(
                        text = err.message,
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 21.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    if (isSwitchToCashAction) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { validationErrorDialog = null },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.cardBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("validation_dismiss_button")
                            ) {
                                Text("اصلاح پیش‌پرداخت", color = colors.textSecondary, fontSize = 12.sp, maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    val anyChecked = isInstallmentPosChecked || isInstallmentDepositChecked || isInstallmentCashChecked
                                    if (anyChecked) {
                                        isPosChecked = isInstallmentPosChecked
                                        isDepositChecked = isInstallmentDepositChecked
                                        isCashChecked = isInstallmentCashChecked
                                        cashPosEntries = installmentPosEntries
                                        cashDepositEntries = installmentDepositEntries
                                        cashAmountInput = installmentCashAmountInput
                                    }
                                    paymentMainTab = "CASH"
                                    validationErrorDialog = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGlow, contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("switch_to_cash_tab_button")
                            ) {
                                Text("انتقال به تب نقد", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    } else {
                        Button(
                            onClick = { validationErrorDialog = null },
                            colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("validation_ok_button")
                        ) {
                            Text("متوجه شدم", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                },
                dismissButton = null,
                containerColor = colors.cardElevated,
                shape = RoundedCornerShape(20.dp)
            )
        }

        if (showBarcodeScannerModal) {
            val allInventory by viewModel.inventoryFlow.collectAsStateWithLifecycle(initialValue = emptyList())
            com.example.ui.components.BarcodeScannerModal(
                title = "اسکن بارکد قطعه طلا",
                subtitle = "بارکد قطعه را در کادر بگیرید تا مستقیماً به فاکتور افزوده شود",
                isDuplicateCode = { code ->
                    val clean = com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(code)
                    val invItem = allInventory.firstOrNull {
                        it.isActive && com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(it, clean)
                    }
                    if (invItem == null) {
                        uiState.invoiceGoldItems.any {
                            com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(it.barcode) == clean ||
                                it.id.equals(code.trim(), ignoreCase = true)
                        }
                    } else if (com.example.data.util.GoldBarcodeUtil.isSpecificSerialSold(invItem, clean)) {
                        true
                    } else {
                        val isPackaged = com.example.data.util.GoldBarcodeUtil.isPackagedSerialCategory(invItem.goldType, invItem.title, invItem.barcode)
                        val allCartSerials = uiState.invoiceGoldItems
                            .flatMap { it.resolvedSerialList() }
                            .map { com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(it) }
                            .filter { it.isNotBlank() }
                            .toSet()
                        val matchingCart = uiState.invoiceGoldItems.filter { it.containsAnyBatchMatch(invItem) }
                        if (isPackaged && clean.isNotBlank() && allCartSerials.contains(clean)) {
                            true
                        } else if (matchingCart.isEmpty()) {
                            false
                        } else {
                            val usedCount = matchingCart.sumOf { cartItem ->
                                val sList = cartItem.resolvedSerialList()
                                val cnt = sList.count { com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(invItem, it) }
                                if (cnt > 0 && sList.size >= cartItem.count.coerceAtLeast(1)) cnt
                                else cartItem.count.coerceAtLeast(1)
                            }
                            val isBankCoin = com.example.data.util.InventoryStockChecker.isStandardBankCoin(invItem)
                            val usedWeight = if (isBankCoin) 0.0 else matchingCart.sumOf { cartItem ->
                                val sList = cartItem.resolvedSerialList()
                                val cnt = sList.count { com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(invItem, it) }
                                if (cnt > 0 && sList.size >= cartItem.count.coerceAtLeast(1) && cartItem.count > 0) {
                                    (cartItem.grossWeight.coerceAtLeast(0.0) / cartItem.count.toDouble()) * cnt
                                } else {
                                    cartItem.grossWeight.coerceAtLeast(0.0)
                                }
                            }
                            usedCount >= invItem.quantity || (!isBankCoin && usedWeight >= invItem.weight - 0.001)
                        }
                    }
                },
                onBarcodeScanned = { scannedBarcode ->
                    viewModel.scanAndAddGoldItemToInvoice(scannedBarcode) { success ->
                        if (success) {
                            showBarcodeScannerModal = false
                        }
                    }
                },
                onDismiss = { showBarcodeScannerModal = false }
            )
        }
    }
}
}

@Composable
private fun PaymentMethodTab(
    title: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) Color(0xFF0284C7) else colors.cardElevated)
            .border(
                1.dp,
                if (isSelected) Color(0xFF0284C7) else colors.cardBorder,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) Color.White else colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                color = if (isSelected) Color.White else colors.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun PrepayTypeChip(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) Color(0xFF0284C7).copy(alpha = 0.2f) else colors.cardBackground)
            .border(
                1.dp,
                if (isSelected) Color(0xFF38BDF8) else colors.cardBorder,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isSelected) {
                Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
            }
            Text(
                text = title,
                color = if (isSelected) Color(0xFF38BDF8) else colors.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

@Composable
fun DueDaysChip(
    title: String,
    days: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) CyanAccent.copy(alpha = 0.2f) else colors.cardBackground)
            .border(
                1.dp,
                if (isSelected) CyanAccent else colors.cardBorder,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = if (isSelected) CyanAccent else colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
fun CompactInvoiceInputField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    icon: ImageVector,
    iconTint: Color = GoldPrimary,
    keyboardType: KeyboardType = KeyboardType.Text,
    textDirectionLtr: Boolean = false,
    highlightOnFocus: Boolean = true,
    enabled: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    unfocusedBorderColor: Color? = null,
    unfocusedBorderWidth: Dp = 1.dp,
    onFocusChanged: ((Boolean) -> Unit)? = null,
    onDisabledClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }
    var justFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var tfValue by remember(value) {
        mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
    }
    LaunchedEffect(value) {
        if (tfValue.text != value) {
            tfValue = TextFieldValue(text = value, selection = TextRange(value.length))
        }
    }
    LaunchedEffect(isFocused) {
        if (isFocused && highlightOnFocus && enabled && tfValue.text.isNotEmpty()) {
            kotlinx.coroutines.delay(60L)
            tfValue = tfValue.copy(selection = TextRange(0, tfValue.text.length))
        }
    }

    val customTextSelectionColors = remember {
        TextSelectionColors(
            handleColor = Color(0xFF0284C7),
            backgroundColor = Color(0xFF0284C7).copy(alpha = 0.45f)
        )
    }

    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (enabled) colors.inputBackground else colors.inputBackground.copy(alpha = 0.45f))
            .border(
                width = if (isFocused && enabled) 1.5.dp else unfocusedBorderWidth,
                color = if (isFocused && enabled) GoldPrimary else (unfocusedBorderColor ?: (if (enabled) GoldPrimary.copy(alpha = 0.5f) else colors.inputBorder.copy(alpha = 0.45f))),
                shape = RoundedCornerShape(11.dp)
            )
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(iconTint.copy(alpha = if (enabled) (if (colors.isDark) 0.18f else 0.12f) else 0.06f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) iconTint else colors.textSecondary.copy(alpha = 0.5f),
                    modifier = Modifier.size(16.dp)
                )
            }

            CompositionLocalProvider(
                LocalLayoutDirection provides if (textDirectionLtr && value.isNotEmpty()) LayoutDirection.Ltr else LayoutDirection.Rtl,
                LocalTextSelectionColors provides customTextSelectionColors
            ) {
                val baseCompactTextStyle = TextStyle(
                    color = if (enabled) colors.textPrimary else colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Start,
                    textDirection = if (textDirectionLtr) TextDirection.Ltr else TextDirection.Rtl
                )
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.CenterStart
                ) {
                    val dynamicFontSize = rememberAdaptiveFieldFontSize(
                        rawText = tfValue.text,
                        availableWidthDp = maxWidth,
                        baseStyle = baseCompactTextStyle,
                        baseFontSize = 13.sp,
                        minFontSize = 9.5.sp,
                        fillThresholdFraction = 0.95f,
                        visualTransformation = visualTransformation
                    )

                    if (value.isEmpty()) {
                        Text(
                            text = hint,
                            color = colors.textSecondary.copy(alpha = if (enabled) 0.65f else 0.85f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    BasicTextField(
                        value = tfValue,
                        onValueChange = { newVal ->
                            if (!enabled) return@BasicTextField
                            if (highlightOnFocus && justFocused && newVal.text == value && value.isNotEmpty()) {
                                tfValue = newVal.copy(selection = TextRange(0, value.length))
                                justFocused = false
                            } else {
                                justFocused = false
                                tfValue = newVal
                                onValueChange(newVal.text)
                            }
                        },
                        enabled = enabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focusState ->
                                val newlyFocused = focusState.isFocused && !isFocused
                                isFocused = focusState.isFocused
                                if (newlyFocused && highlightOnFocus && enabled && value.isNotEmpty()) {
                                    justFocused = true
                                    tfValue = TextFieldValue(text = value, selection = TextRange(0, value.length))
                                }
                                onFocusChanged?.invoke(focusState.isFocused)
                            },
                        textStyle = baseCompactTextStyle.copy(fontSize = dynamicFontSize),
                        singleLine = true,
                        visualTransformation = visualTransformation,
                        cursorBrush = SolidColor(GoldPrimary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = keyboardType,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            }
                        )
                    )
                }
            }

            trailingContent?.invoke()
        }

        if (!enabled && onDisabledClick != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable { onDisabledClick() }
            )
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
                .background(colors.cardElevated)
                .border(1.2.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                .padding(6.dp)
        ) {
            items.forEachIndexed { index, item ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            onItemSelected(index)
                            expanded = false
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = item,
                        color = colors.textPrimary,
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun InvoiceSummaryRow(
    title: String,
    value: String,
    valueColor: Color = LocalAppColors.current.textPrimary,
    isBold: Boolean = false
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = colors.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.sp,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun InstallmentDatePickerDialog(
    installmentNumber: Int,
    initialShamsiDate: String,
    onDateSelected: (String, Long) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val todayJalali = remember { PersianFormatters.getShamsiDateDaysAgo(0) }

    var selectedYear by remember { mutableStateOf(todayJalali.year) }
    var selectedMonth by remember { mutableStateOf(todayJalali.month) }
    var selectedDay by remember { mutableStateOf(todayJalali.day) }

    LaunchedEffect(initialShamsiDate) {
        val clean = PersianFormatters.normalizeToEnglishDigits(initialShamsiDate).replace("/", "").replace("-", "").trim()
        if (clean.length == 8) {
            val y = clean.substring(0, 4).toIntOrNull()
            val m = clean.substring(4, 6).toIntOrNull()
            val d = clean.substring(6, 8).toIntOrNull()
            if (y != null && m != null && d != null) {
                selectedYear = y
                selectedMonth = m
                selectedDay = d
            }
        }
    }

    val currentShamsi = String.format(Locale.US, "%04d/%02d/%02d", selectedYear, selectedMonth, selectedDay)
    val daysRemaining = PersianFormatters.calculateDaysRemainingToShamsiDate(currentShamsi)
    val computedTimestamp = if (daysRemaining > 0) PersianFormatters.getTimestampDaysFromNow(daysRemaining) else System.currentTimeMillis()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "انتخاب تاریخ سررسید قسط ${PersianFormatters.toPersianDigits(installmentNumber.toString())}",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "انتخاب سریع سررسید:",
                    color = colors.textSecondary,
                    fontSize = 11.5.sp
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(7, 15, 30, 45, 60, 90, 120).forEach { days ->
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.cardBackground)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(6.dp))
                                .clickable {
                                    val targetDate = PersianFormatters.getShamsiDateDaysFromNow(days)
                                    val clean = PersianFormatters.normalizeToEnglishDigits(targetDate).replace("/", "").trim()
                                    if (clean.length == 8) {
                                        clean.substring(0, 4).toIntOrNull()?.let { selectedYear = it }
                                        clean.substring(4, 6).toIntOrNull()?.let { selectedMonth = it }
                                        clean.substring(6, 8).toIntOrNull()?.let { selectedDay = it }
                                    }
                                }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+${PersianFormatters.toPersianDigits(days.toString())} روز",
                                fontSize = 10.5.sp,
                                color = GoldLight,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Text(
                    text = "تنظیم دقیق سال، ماه و روز:",
                    color = colors.textSecondary,
                    fontSize = 11.5.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val yearsList = (todayJalali.year..(todayJalali.year + 10)).toList()
                    ShamsiDateSpinner(
                        selectedValue = PersianFormatters.toPersianDigits(selectedYear.toString()),
                        items = yearsList.map { PersianFormatters.toPersianDigits(it.toString()) },
                        onItemSelected = { idx: Int -> selectedYear = yearsList[idx] },
                        modifier = Modifier.weight(1f)
                    )

                    val monthsList = (1..12).toList()
                    ShamsiDateSpinner(
                        selectedValue = PersianFormatters.getPersianMonthName(selectedMonth),
                        items = monthsList.map { PersianFormatters.getPersianMonthName(it) },
                        onItemSelected = { idx: Int -> selectedMonth = monthsList[idx] },
                        modifier = Modifier.weight(1.2f)
                    )

                    val maxDays = when (selectedMonth) {
                        in 1..6 -> 31
                        in 7..11 -> 30
                        12 -> 29
                        else -> 31
                    }
                    val daysList = (1..maxDays).toList()
                    if (selectedDay > maxDays) selectedDay = maxDays
                    ShamsiDateSpinner(
                        selectedValue = PersianFormatters.toPersianDigits(selectedDay.toString()),
                        items = daysList.map { PersianFormatters.toPersianDigits(it.toString()) },
                        onItemSelected = { idx: Int -> selectedDay = daysList[idx] },
                        modifier = Modifier.weight(0.9f)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CyanAccent.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "تاریخ انتخابی: ${PersianFormatters.toPersianDigits(currentShamsi)} (${PersianFormatters.toPersianDigits(daysRemaining.coerceAtLeast(0).toString())} روز مانده)",
                        color = CyanAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDateSelected(currentShamsi, computedTimestamp)
                },
                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
            ) {
                Text("تایید تاریخ سررسید", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف", color = colors.textSecondary, fontSize = 12.sp)
            }
        },
        containerColor = colors.cardElevated,
        shape = RoundedCornerShape(16.dp)
    )
}

@Composable
private fun BuyModePaymentSection(
    finalPrice: Long,
    customerName: String,
    customerPhone: String,
    currentCustomerSavedAccounts: List<com.example.data.model.CustomerBankAccount>,
    bankAccounts: List<com.example.data.preferences.SellerBankAccount>,
    sellerCardNumber: String,
    onSellerCardNumberChange: (String) -> Unit,
    sellerAccountNumber: String,
    onSellerAccountNumberChange: (String) -> Unit,
    sellerShabaNumber: String,
    onSellerShabaNumberChange: (String) -> Unit,
    sellerBankName: String,
    onSellerBankNameChange: (String) -> Unit,
    sellerAccountOwnerName: String,
    onSellerAccountOwnerNameChange: (String) -> Unit,
    selectedCustomerAccountPresetId: String?,
    onSelectedCustomerAccountPresetIdChange: (String?) -> Unit,
    buyPaymentMethod: String,
    onBuyPaymentMethodChange: (String) -> Unit,
    buyPaymentSources: List<BuyPaymentSource>,
    onBuyPaymentSourcesChange: (List<BuyPaymentSource>) -> Unit,
    onSaveCustomerBankAccount: (com.example.data.model.CustomerBankAccount) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var isCustomerAccountsExpanded by remember { mutableStateOf(false) }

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
        // ۱. نمایش عدد تسویه و واریز وجه خرید طلا به فروشنده در زیر لیبل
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
                    text = "تسویه و واریز وجه خرید طلا به فروشنده:",
                    color = colors.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "${PersianFormatters.formatCurrency(finalPrice)} تومان",
                color = EmeraldGlow,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(start = 24.dp)
            )
        }

        // ۲. انتخاب روش‌های پرداخت (امکان انتخاب ترکیبی نقدی و واریزی)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // چک‌باکس واریز به حساب / کارت (در صورت برداشتن تیک، تسویه نقدی کامل فعال می‌شود)
            val isBuyBankTransfer = buyPaymentMethod != "CASH"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isBuyBankTransfer) GoldPrimary.copy(alpha = 0.15f) else colors.inputBackground)
                    .border(1.dp, if (isBuyBankTransfer) GoldPrimary else colors.cardBorder, RoundedCornerShape(8.dp))
                    .clickable {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        val newMethod = if (isBuyBankTransfer) "CASH" else "BANK_TRANSFER"
                        onBuyPaymentMethodChange(newMethod)
                    }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = isBuyBankTransfer,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(checkedColor = GoldPrimary)
                )
                Text("واریز به حساب / کارت (در غیر این صورت نقدی کامل)", fontSize = 11.sp, color = colors.textPrimary)
            }
        }

        if (buyPaymentMethod != "CASH") {
            // کادر ۱: اطلاعات حساب و کارت و شبای فروشنده (با امکان ثبت چند حساب و ذخیره در سابقه، پیش‌فرض minimize)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.cardElevated)
                    .border(1.dp, if (colors.isDark && colors.isGlass) colors.cardBorder else Color(0xFF0284C7).copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    }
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
                                text = "اطلاعات نام - کارت:",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Start
                            )
                            val summaryText = when {
                                sellerCardNumber.isNotBlank() -> "${sellerBankName.ifBlank { "بانک" }} - کارت: ${sellerCardNumber.take(4)}...${sellerCardNumber.takeLast(4)}"
                                sellerAccountNumber.isNotBlank() -> "${sellerBankName.ifBlank { "بانک" }} - حساب: $sellerAccountNumber"
                                sellerShabaNumber.isNotBlank() -> "${sellerBankName.ifBlank { "بانک" }} - شبا: $sellerShabaNumber"
                                currentCustomerSavedAccounts.isNotEmpty() -> "دارای ${PersianFormatters.toPersianDigits(currentCustomerSavedAccounts.size.toString())} حساب در سابقه"
                                else -> "جهت ثبت یا مشاهده حساب کلیک کنید"
                            }
                            Text(
                                text = summaryText,
                                color = if (sellerCardNumber.isNotBlank() || sellerAccountNumber.isNotBlank()) CyanAccent else colors.textSecondary,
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
                        if (currentCustomerSavedAccounts.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(CyanAccent.copy(alpha = 0.15f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${PersianFormatters.toPersianDigits(currentCustomerSavedAccounts.size.toString())} حساب",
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

                    // نمایش چیپ‌های حساب‌های ذخیره‌شده در سابقه مشتری
                    if (currentCustomerSavedAccounts.isNotEmpty()) {
                        Text(
                            text = "انتخاب از حساب‌های ذخیره‌شده در سابقه مشتری:",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(currentCustomerSavedAccounts) { acc ->
                                val isSelected = selectedCustomerAccountPresetId == acc.id ||
                                        ((acc.cardNumber.isNotBlank() && acc.cardNumber == sellerCardNumber) ||
                                        (acc.accountNumber.isNotBlank() && acc.accountNumber == sellerAccountNumber))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) Color(0xFF0284C7).copy(alpha = 0.2f) else colors.inputBackground)
                                        .border(1.dp, if (isSelected) CyanAccent else colors.cardBorder, RoundedCornerShape(8.dp))
                                        .clickable {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            onSelectedCustomerAccountPresetIdChange(acc.id)
                                            onSellerCardNumberChange(acc.cardNumber)
                                            onSellerAccountNumberChange(acc.accountNumber)
                                            onSellerShabaNumberChange(acc.shabaNumber)
                                            onSellerBankNameChange(acc.bankName)
                                            onSellerAccountOwnerNameChange(acc.ownerName)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = acc.bankName.ifBlank { "حساب مشتری" },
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

                    // فیلدهای ورود اطلاعات حساب
                    val isEnabled = customerName.isNotBlank() && customerPhone.isNotBlank()

                    val onDisabledToast = {
                        Toast.makeText(context, "ابتدا مشخصات مشتری را وارد کنید", Toast.LENGTH_SHORT).show()
                    }

                    // تکست باکس نام بانک در کنار تکست باکس شماره حساب مشتری
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactInvoiceInputField(
                            value = sellerAccountNumber,
                            onValueChange = onSellerAccountNumberChange,
                            hint = "شماره حساب",
                            icon = Icons.Default.Tag,
                            iconTint = GoldLight,
                            keyboardType = KeyboardType.Number,
                            textDirectionLtr = true,
                            visualTransformation = AccountNumberVisualTransformation("-"),
                            enabled = isEnabled,
                            onDisabledClick = onDisabledToast,
                            modifier = Modifier.weight(1f)
                        )
                        CompactInvoiceInputField(
                            value = sellerBankName,
                            onValueChange = onSellerBankNameChange,
                            hint = "نام بانک",
                            icon = Icons.Default.AccountBalance,
                            iconTint = GoldLight,
                            keyboardType = KeyboardType.Text,
                            enabled = isEnabled,
                            onDisabledClick = onDisabledToast,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // شماره کارت تنها در جای خودش باشد چون طولانی خواهد بود (۴ رقم جداکننده با '-')
                    CompactInvoiceInputField(
                        value = sellerCardNumber,
                        onValueChange = onSellerCardNumberChange,
                        hint = "شماره کارت (۱۶ رقمی)",
                        icon = Icons.Default.CreditCard,
                        iconTint = CyanAccent,
                        keyboardType = KeyboardType.Number,
                        textDirectionLtr = true,
                        visualTransformation = CardNumberVisualTransformation("-"),
                        enabled = isEnabled,
                        onDisabledClick = onDisabledToast,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // تکست شماره شبا چون طولانی خواهد بود در زیر شماره حساب و کارت قرار بگیرد (با '-')
                    CompactInvoiceInputField(
                        value = sellerShabaNumber,
                        onValueChange = onSellerShabaNumberChange,
                        hint = "شماره شبا (IR...)",
                        icon = Icons.Default.AccountBalanceWallet,
                        iconTint = EmeraldGlow,
                        keyboardType = KeyboardType.Text,
                        textDirectionLtr = true,
                        visualTransformation = ShabaNumberVisualTransformation("-"),
                        enabled = isEnabled,
                        onDisabledClick = onDisabledToast,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // دکمه‌های عملیاتی: «حساب جدید / پاک کردن» و «ذخیره در سابقه مشتری»
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // دکمه حساب جدید که فیلدها را خالی و پریست را unselect می‌کند
                        OutlinedButton(
                            onClick = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                onSellerCardNumberChange("")
                                onSellerAccountNumberChange("")
                                onSellerShabaNumberChange("")
                                onSellerBankNameChange("")
                                onSellerAccountOwnerNameChange("")
                                onSelectedCustomerAccountPresetIdChange(null)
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

                        // دکمه ثبت و ذخیره حساب در سابقه مشتری (اگر پریست انتخاب شده باشد همان ردیف را آپدیت می‌کند)
                        OutlinedButton(
                            onClick = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                if (sellerCardNumber.isNotBlank() || sellerAccountNumber.isNotBlank() || sellerShabaNumber.isNotBlank()) {
                                    val newAcc = com.example.data.model.CustomerBankAccount(
                                        id = selectedCustomerAccountPresetId ?: java.util.UUID.randomUUID().toString(),
                                        bankName = sellerBankName,
                                        cardNumber = sellerCardNumber,
                                        accountNumber = sellerAccountNumber,
                                        shabaNumber = sellerShabaNumber,
                                        ownerName = sellerAccountOwnerName.ifBlank { customerName }
                                    )
                                    onSaveCustomerBankAccount(newAcc)
                                    onSelectedCustomerAccountPresetIdChange(newAcc.id)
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

            // کادر ۲: تسویه و واریز وجه (مدیریت چند مبدا پرداخت فروشگاه و شخص ثالث به حساب‌های مشتری)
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
                        text = "مبدا مبالغ واریزی به مشتری:",
                        color = colors.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                buyPaymentSources.forEachIndexed { index, source ->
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
                            .border(1.dp, if (colors.isDark) Color(0xFF334155) else Color(0xFFCBD5E1), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // سطر انتخاب نوع مبدا (فروشگاه یا شخص ثالث) و دکمه حذف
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
                                        onBuyPaymentSourcesChange(buyPaymentSources.mapIndexed { i, s ->
                                            if (i == index) s.copy(sourceType = "STORE_ACCOUNT") else s
                                        })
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
                                        onBuyPaymentSourcesChange(buyPaymentSources.mapIndexed { i, s ->
                                            if (i == index) s.copy(sourceType = "THIRD_PARTY") else s
                                        })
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

                            if (buyPaymentSources.size > 1) {
                                IconButton(
                                    onClick = { onBuyPaymentSourcesChange(buyPaymentSources.filterIndexed { i, _ -> i != index }) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف مبدا", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        // ۱. فیلدهای مختص مبدا:
                        if (source.sourceType == "STORE_ACCOUNT") {
                            if (source.destinationType != "CASH") {
                                // دراپ‌دان / اسپینر حساب‌های فروشگاه (با حذف عبارت 'حساب فروشگاه')
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.cardElevated)
                                            .border(1.dp, if (colors.isDark) Color(0xFF334155) else Color(0xFFCBD5E1), RoundedCornerShape(8.dp))
                                            .clickable { isStoreBankDropdownOpen = true }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Default.AccountBalance, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(16.dp))
                                            val rawTitle = source.selectedStoreBank?.displayTitle
                                                ?: bankAccounts.firstOrNull()?.displayTitle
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
                                        if (bankAccounts.isEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text("حساب بانکی پیش‌فرض", fontSize = 11.5.sp) },
                                                onClick = { isStoreBankDropdownOpen = false }
                                            )
                                        } else {
                                            bankAccounts.forEach { bank ->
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
                                                        onBuyPaymentSourcesChange(buyPaymentSources.mapIndexed { i, s ->
                                                            if (i == index) s.copy(selectedStoreBank = bank) else s
                                                        })
                                                        isStoreBankDropdownOpen = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(EmeraldGlow.copy(alpha = 0.1f))
                                        .border(1.dp, EmeraldGlow.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(16.dp))
                                    Text("از صندوق فروشگاه (پرداخت نقدی)", fontSize = 11.5.sp, color = colors.textPrimary, fontWeight = FontWeight.Medium)
                                }
                            }

                            // تاریخ واریز مبدا حساب فروشگاه با اسپینر (روز، ماه، سال)
                            PersianDateSpinnerRow(
                                selectedDate = source.paymentDate,
                                onDateChange = { d ->
                                    onBuyPaymentSourcesChange(buyPaymentSources.mapIndexed { i, s ->
                                        if (i == index) s.copy(paymentDate = d) else s
                                    })
                                },
                                label = "تاریخ واریز/پرداخت:"
                            )
                        } else {
                            // فیلدهای شخص ثالث (نام و تاریخ با اسپینر)
                            CompactInvoiceInputField(
                                value = source.thirdPartyPayerName,
                                onValueChange = { name ->
                                    onBuyPaymentSourcesChange(buyPaymentSources.mapIndexed { i, s ->
                                        if (i == index) s.copy(thirdPartyPayerName = name) else s
                                    })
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
                                    onBuyPaymentSourcesChange(buyPaymentSources.mapIndexed { i, s ->
                                        if (i == index) s.copy(thirdPartyDate = d) else s
                                    })
                                },
                                label = "تاریخ واریز شخص ثالث:"
                            )
                        }

                        // کد پیگیری تراکنش بانکی برای این مبدا
                        CompactInvoiceInputField(
                            value = source.trackingCode,
                            onValueChange = { code ->
                                onBuyPaymentSourcesChange(buyPaymentSources.mapIndexed { i, s ->
                                    if (i == index) s.copy(trackingCode = code) else s
                                })
                            },
                            hint = "کد پیگیری تراکنش بانکی (اختیاری)",
                            icon = Icons.Default.ReceiptLong,
                            iconTint = GoldLight,
                            keyboardType = KeyboardType.Number,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // ۲. انتخاب نوع واریز به مشتری با رادیوباتن / چیپ:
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
                                                    "CARD" -> sellerCardNumber.ifBlank { currentCustomerSavedAccounts.firstOrNull()?.cardNumber ?: "" }
                                                    "ACCOUNT" -> sellerAccountNumber.ifBlank { currentCustomerSavedAccounts.firstOrNull()?.accountNumber ?: "" }
                                                    "SHABA" -> sellerShabaNumber.ifBlank { currentCustomerSavedAccounts.firstOrNull()?.shabaNumber ?: "" }
                                                    else -> "نقدی"
                                                }
                                                onBuyPaymentSourcesChange(buyPaymentSources.mapIndexed { i, s ->
                                                    if (i == index) s.copy(destinationType = typeKey, targetCustomerAccount = defaultTarget) else s
                                                })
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

                        // ۳. اسپینر / انتخاب شماره مقصد حساب/کارت/شبای مشتری (اگر نقدی نباشد)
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
                                            "CARD" -> sellerCardNumber
                                            "ACCOUNT" -> sellerAccountNumber
                                            "SHABA" -> sellerShabaNumber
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
                                    currentCustomerSavedAccounts.forEach { acc ->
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
                                                    onBuyPaymentSourcesChange(buyPaymentSources.mapIndexed { i, s ->
                                                        if (i == index) s.copy(targetCustomerAccount = num) else s
                                                    })
                                                    isCustomerAccountDropdownOpen = false
                                                }
                                            )
                                        }
                                    }
                                    // شماره جاری وارد شده در فاکتور
                                    val enteredNum = when (source.destinationType) {
                                        "CARD" -> sellerCardNumber
                                        "ACCOUNT" -> sellerAccountNumber
                                        "SHABA" -> sellerShabaNumber
                                        else -> ""
                                    }
                                    if (enteredNum.isNotBlank() && currentCustomerSavedAccounts.none { it.getDisplayNumber(source.destinationType) == enteredNum }) {
                                        DropdownMenuItem(
                                            text = { Text("شماره وارد شده در فاکتور: $enteredNum", fontSize = 11.5.sp) },
                                            onClick = {
                                                onBuyPaymentSourcesChange(buyPaymentSources.mapIndexed { i, s ->
                                                    if (i == index) s.copy(targetCustomerAccount = enteredNum) else s
                                                })
                                                isCustomerAccountDropdownOpen = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // ۴. فیلد مبلغ واریزی این مبدا
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactInvoiceInputField(
                                value = source.amount,
                                onValueChange = { amt ->
                                    val clean = PersianFormatters.normalizeToEnglishDigits(amt).filter { it.isDigit() }
                                    onBuyPaymentSourcesChange(buyPaymentSources.mapIndexed { i, s ->
                                        if (i == index) s.copy(amount = clean) else s
                                    })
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
                                    val otherSourcesSum = buyPaymentSources
                                        .filterIndexed { i, _ -> i != index }
                                        .sumOf { PersianFormatters.parseToman(it.amount) }
                                    val remainingToPay = (finalPrice - otherSourcesSum).coerceAtLeast(0L)
                                    val targetAmount = if (remainingToPay > 0L) remainingToPay.toString() else finalPrice.toString()
                                    onBuyPaymentSourcesChange(buyPaymentSources.mapIndexed { i, s ->
                                        if (i == index) s.copy(amount = targetAmount) else s
                                    })
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("تمام مبلغ", fontSize = 11.sp, color = CyanAccent, fontWeight = FontWeight.Bold)
                            }
                        }

                        // دکمه + افزودن مبدا در زیر لیبل تمام مبلغ
                        if (index == buyPaymentSources.lastIndex) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Button(
                                    onClick = { onBuyPaymentSourcesChange(buyPaymentSources + BuyPaymentSource()) },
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
                val totalSourcesAmount = buyPaymentSources.sumOf { PersianFormatters.parseToman(it.amount) }
                if (totalSourcesAmount > 0L) {
                    val isFullySettled = totalSourcesAmount == finalPrice
                    val diff = finalPrice - totalSourcesAmount
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isFullySettled) EmeraldGlow.copy(alpha = 0.12f)
                                else if (diff > 0) (if (colors.isDark) Color(0xFF7C2D12).copy(alpha = 0.22f) else Color(0xFFFFEDD5))
                                else Color(0xFFEF4444).copy(alpha = 0.12f)
                            )
                            .border(
                                1.dp,
                                if (isFullySettled) EmeraldGlow.copy(alpha = 0.4f)
                                else if (diff > 0) (if (colors.isDark) Color(0xFFEA580C).copy(alpha = 0.5f) else Color(0xFFF97316))
                                else Color(0xFFEF4444).copy(alpha = 0.4f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "مجموع واریزی مبداها: ${PersianFormatters.formatCurrency(totalSourcesAmount)} ت",
                            fontSize = 11.sp,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Medium
                        )
                        if (isFullySettled) {
                            Text("تسویه کامل ✓", fontSize = 11.sp, color = EmeraldGlow, fontWeight = FontWeight.Bold)
                        } else if (diff > 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "مانده: ",
                                    fontSize = 11.sp,
                                    color = if (colors.isDark) Color(0xFFFDBA74) else Color(0xFFC2410C),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${PersianFormatters.formatCurrency(diff)} ت",
                                    fontSize = 11.sp,
                                    color = if (colors.isDark) Color(0xFFFFA94D) else Color(0xFF9A3412),
                                    fontWeight = FontWeight.Black
                                )
                            }
                        } else {
                            Text("مازاد: ${PersianFormatters.formatCurrency(-diff)} ت", fontSize = 11.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            // پرداخت نقدی کامل به فروشنده
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF10B981).copy(alpha = 0.1f))
                    .border(1.dp, Color(0xFF10B981).copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "تسویه نقدی کامل به فروشنده طلا:",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${PersianFormatters.formatCurrency(finalPrice)} تومان",
                        color = EmeraldGlow,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomerPurchaseCreditSection(
    activeGoldCredits: List<com.example.data.db.CustomerCreditEntity>,
    activeTomanCredits: List<com.example.data.db.CustomerCreditEntity>,
    totalActiveTomanBalance: Long,
    isCreditApplied: Boolean,
    isGoldCreditEnabled: Boolean,
    selectedGoldCreditIds: Set<Long>,
    isTomanCreditEnabled: Boolean,
    creditRate18kInput: String,
    defaultToday18k: Long,
    coinPriceOverridesInput: Map<String, String>,
    allGoldCreditsRevaluedMap: Map<Long, Long>,
    settlementPlan: com.example.data.util.CustomerCreditCalculator.MultiCreditSettlementPlan,
    newInvoiceFinalPrice: Long,
    onToggleCreditApplied: (Boolean) -> Unit,
    onToggleGoldCreditEnabled: (Boolean) -> Unit,
    onToggleGoldCreditItem: (Long, Boolean) -> Unit,
    onToggleTomanCreditEnabled: (Boolean) -> Unit,
    onCreditRate18kChange: (String) -> Unit,
    onResetToMarketRate: () -> Unit,
    onCoinOverrideChange: (String, String) -> Unit
) {
    val colors = LocalAppColors.current
    val cardAccent = Color(0xFF0284C7)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isCreditApplied) cardAccent.copy(alpha = if (colors.isDark) 0.14f else 0.07f) else colors.cardElevated)
            .border(
                width = 1.2.dp,
                color = if (isCreditApplied) cardAccent.copy(alpha = 0.65f) else colors.cardBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // تیک اصلی: پرداخت از اعتبار مشتری
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleCreditApplied(!isCreditApplied) }
                .testTag("credit_apply_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Checkbox(
                    checked = isCreditApplied,
                    onCheckedChange = onToggleCreditApplied,
                    colors = CheckboxDefaults.colors(checkedColor = cardAccent)
                )
                Icon(
                    imageVector = Icons.Default.AccountBalanceWallet,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(18.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "پرداخت از اعتبار مشتری",
                        color = colors.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildString {
                            val parts = mutableListOf<String>()
                            if (activeGoldCredits.isNotEmpty()) {
                                parts.add("${PersianFormatters.toPersianDigits(activeGoldCredits.size.toString())} اعتبار طلایی")
                            }
                            if (totalActiveTomanBalance > 0L) {
                                parts.add("اعتبار تومانی: ${PersianFormatters.formatCurrency(totalActiveTomanBalance)} ت")
                            }
                            append(parts.joinToString(" | "))
                        },
                        color = colors.textSecondary,
                        fontSize = 10.sp
                    )
                }
            }
        }

        AnimatedVisibility(visible = isCreditApplied) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // ۱. بخش پرداخت با اعتبار طلایی
                if (activeGoldCredits.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardBackground)
                            .border(
                                1.dp,
                                if (isGoldCreditEnabled) CyanAccent.copy(alpha = 0.55f) else colors.cardBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(9.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleGoldCreditEnabled(!isGoldCreditEnabled) }
                                .testTag("credit_gold_section_checkbox"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Checkbox(
                                    checked = isGoldCreditEnabled,
                                    onCheckedChange = onToggleGoldCreditEnabled,
                                    colors = CheckboxDefaults.colors(checkedColor = CyanAccent)
                                )
                                Text(
                                    text = "پرداخت با اعتبار طلایی",
                                    color = CyanAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "${PersianFormatters.toPersianDigits(selectedGoldCreditIds.size.toString())} مورد انتخاب‌شده",
                                color = colors.textSecondary,
                                fontSize = 10.sp
                            )
                        }

                        if (isGoldCreditEnabled) {
                            // تکست‌باکس قابل تغییر نرخ روز طلای ۱۸ عیار
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "نرخ روز طلای ۱۸ عیار جهت محاسبه (تومان):",
                                    color = colors.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (defaultToday18k > 0L) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(GoldPrimary.copy(alpha = 0.16f))
                                            .clickable { onResetToMarketRate() }
                                            .testTag("credit_reset_market_rate_button")
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(13.dp))
                                            Text("نرخ لحظه‌ای", color = GoldPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            CompactInvoiceInputField(
                                value = creditRate18kInput,
                                onValueChange = onCreditRate18kChange,
                                hint = "قیمت روز هر گرم ۱۸ عیار (تومان)",
                                icon = Icons.Default.MonetizationOn,
                                iconTint = GoldPrimary,
                                keyboardType = KeyboardType.Number,
                                textDirectionLtr = true,
                                highlightOnFocus = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("credit_today_rate_input")
                            )

                            // لیست اعتبارهای طلایی فعال (هر کارت مستقل با تیک و مبلغ نهایی در زیر کارت)
                            activeGoldCredits.forEach { goldCr ->
                                val isChecked = goldCr.id in selectedGoldCreditIds
                                val crItems = remember(goldCr.returnedItemsJson) {
                                    com.example.data.model.InvoiceGoldItem.listFromJson(goldCr.returnedItemsJson)
                                }
                                val finalRevalued = allGoldCreditsRevaluedMap[goldCr.id] ?: goldCr.originalAmount
                                val firstItem = crItems.firstOrNull()

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isChecked) CyanAccent.copy(alpha = 0.08f) else colors.cardElevated)
                                        .border(
                                            1.dp,
                                            if (isChecked) CyanAccent.copy(alpha = 0.65f) else colors.cardBorder,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { onToggleGoldCreditItem(goldCr.id, !isChecked) }
                                        .padding(9.dp)
                                        .testTag("credit_gold_item_card_${goldCr.id}"),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Checkbox(
                                                checked = isChecked,
                                                onCheckedChange = { onToggleGoldCreditItem(goldCr.id, it) },
                                                colors = CheckboxDefaults.colors(checkedColor = CyanAccent)
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = firstItem?.title?.ifBlank { null }
                                                        ?: com.example.data.util.CustomerCreditCalculator.creditOriginLabel(goldCr),
                                                    color = colors.textPrimary,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = buildString {
                                                        if (firstItem != null) {
                                                            append(firstItem.goldType.title)
                                                            append(" | عیار ${PersianFormatters.toPersianDigits(firstItem.carat.toString())}")
                                                            append(" | وزن: ${PersianFormatters.formatWeight(goldCr.originalNetWeight)} گرم")
                                                        } else {
                                                            append("وزن: ${PersianFormatters.formatWeight(goldCr.originalNetWeight)} گرم")
                                                        }
                                                    },
                                                    color = colors.textSecondary,
                                                    fontSize = 10.sp
                                                )
                                                if (crItems.isNotEmpty()) {
                                                    Text(
                                                        text = crItems.joinToString(" + ") { item ->
                                                            buildString {
                                                                append("اجرت: ${PersianFormatters.formatPercent(item.wagePercent)}٪")
                                                                append(" | سود: ${PersianFormatters.formatPercent(item.profitPercent)}٪")
                                                                if (item.taxPercent > 0.0) append(" | مالیات: ${PersianFormatters.formatPercent(item.taxPercent)}٪")
                                                                if (item.accessoriesPrice > 0L) append(" | متعلقات: ${PersianFormatters.formatCurrency(item.accessoriesPrice)} ت")
                                                                if (item.discountAmount > 0L) append(" | کسر: ${PersianFormatters.formatCurrency(item.discountAmount)} ت")
                                                            }
                                                        },
                                                        color = colors.textSecondary,
                                                        fontSize = 9.5.sp
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // نرخ سکه در صورت وجود مسکوکات استاندارد داخل این کارت
                                    if (isChecked) {
                                        crItems.filter {
                                            com.example.data.util.CustomerCreditCalculator.isStandardNonParsianCoin(it)
                                        }.forEach { coinItem ->
                                            CompactInvoiceInputField(
                                                value = coinPriceOverridesInput[coinItem.id] ?: "",
                                                onValueChange = { onCoinOverrideChange(coinItem.id, it) },
                                                hint = "نرخ روز واحد ${coinItem.title} (تومان)",
                                                icon = Icons.Default.MonetizationOn,
                                                iconTint = GoldLight,
                                                keyboardType = KeyboardType.Number,
                                                textDirectionLtr = true,
                                                highlightOnFocus = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }

                                    // در زیر هر کارت اعتبار طلایی: صرفاً مبلغ نهایی قابل کسر به نرخ روز
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(EmeraldGlow.copy(alpha = 0.12f))
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "مبلغ نهایی قابل کسر (نرخ روز):",
                                            color = colors.textPrimary,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${PersianFormatters.formatCurrency(finalRevalued)} تومان",
                                            color = EmeraldGlow,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // ۲. بخش پرداخت با اعتبار تومانی (مجموع تجمیع‌شده اعتبارهای ثابت تومانی)
                if (activeTomanCredits.isNotEmpty() && totalActiveTomanBalance > 0L) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardBackground)
                            .border(
                                1.dp,
                                if (isTomanCreditEnabled) GoldPrimary.copy(alpha = 0.6f) else colors.cardBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onToggleTomanCreditEnabled(!isTomanCreditEnabled) }
                            .padding(9.dp)
                            .testTag("credit_toman_section_checkbox"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Checkbox(
                                    checked = isTomanCreditEnabled,
                                    onCheckedChange = onToggleTomanCreditEnabled,
                                    colors = CheckboxDefaults.colors(checkedColor = GoldPrimary)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "پرداخت با اعتبار تومانی",
                                        color = GoldPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "موجودی ثابت تومانی مشتری (بدون وابستگی به نرخ طلا)",
                                        color = colors.textSecondary,
                                        fontSize = 9.5.sp
                                    )
                                }
                            }
                            Text(
                                text = "${PersianFormatters.formatCurrency(totalActiveTomanBalance)} ت",
                                color = EmeraldGlow,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        if (isTomanCreditEnabled && settlementPlan.tomanAppliedToInvoice > 0L) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(GoldPrimary.copy(alpha = 0.1f))
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "کسر در این فاکتور: ${PersianFormatters.formatCurrency(settlementPlan.tomanAppliedToInvoice)} ت",
                                    color = GoldPrimary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "مانده بعدی: ${PersianFormatters.formatCurrency(settlementPlan.tomanRemainingInWallet)} ت",
                                    color = colors.textSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // خلاصه سریع محاسبه اعتبار vs فاکتور
                if (settlementPlan.totalAppliedToInvoice > 0L || settlementPlan.goldSurplusAmount > 0L) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardElevated)
                            .border(1.dp, EmeraldGlow.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(9.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        InvoiceSummaryRow(
                            title = "مبلغ کل فاکتور فروش:",
                            value = "${PersianFormatters.formatCurrency(newInvoiceFinalPrice)} تومان",
                            valueColor = GoldPrimary,
                            isBold = true
                        )
                        if (settlementPlan.totalGoldCreditValue > 0L) {
                            InvoiceSummaryRow(
                                title = "جمع اعتبار طلایی انتخاب‌شده (به نرخ روز):",
                                value = "${PersianFormatters.formatCurrency(settlementPlan.totalGoldCreditValue)} تومان",
                                valueColor = CyanAccent,
                                isBold = true
                            )
                        }
                        if (settlementPlan.tomanAppliedToInvoice > 0L) {
                            InvoiceSummaryRow(
                                title = "کسر از اعتبار ثابت تومانی:",
                                value = "${PersianFormatters.formatCurrency(settlementPlan.tomanAppliedToInvoice)} تومان",
                                valueColor = GoldPrimary,
                                isBold = true
                            )
                        }
                        HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp)
                        val statusColor = when {
                            settlementPlan.goldSurplusAmount > 0L -> Color(0xFFF59E0B)
                            settlementPlan.netCustomerPayable > 0L -> CyanAccent
                            else -> EmeraldGlow
                        }
                        val statusText = when {
                            settlementPlan.goldSurplusAmount > 0L ->
                                "مازاد اعتبار طلایی: ${PersianFormatters.formatCurrency(settlementPlan.goldSurplusAmount)} تومان"
                            settlementPlan.netCustomerPayable > 0L ->
                                "باقیمانده قابل پرداخت مشتری: ${PersianFormatters.formatCurrency(settlementPlan.netCustomerPayable)} تومان"
                            settlementPlan.tomanRemainingInWallet > 0L && settlementPlan.tomanAppliedToInvoice > 0L ->
                                "تسویه کامل با اعتبار (مانده اعتبار تومانی: ${PersianFormatters.formatCurrency(settlementPlan.tomanRemainingInWallet)} ت)"
                            else ->
                                "تسویه کامل صفر به صفر با اعتبار مشتری"
                        }
                        Text(
                            text = statusText,
                            color = statusColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditFullClosureSettlementCard(
    effectiveAppliedCredit: Long,
    newInvoiceFinalPrice: Long,
    settlementPlan: com.example.data.util.CustomerCreditCalculator.MultiCreditSettlementPlan,
    goldSurplusHandlingMode: String,
    onGoldSurplusHandlingModeChange: (String) -> Unit,
    surplusRefundMethod: String,
    onSurplusRefundMethodChange: (String) -> Unit,
    surplusRefundInfo: String,
    onSurplusRefundInfoChange: (String) -> Unit
) {
    val colors = LocalAppColors.current
    val hasGoldSurplus = settlementPlan.goldSurplusAmount > 0L
    val hasTomanRemainder = !hasGoldSurplus && settlementPlan.tomanAppliedToInvoice > 0L && settlementPlan.tomanRemainingInWallet > 0L
    val borderAccent = if (hasGoldSurplus) Color(0xFFF59E0B) else EmeraldGlow

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.cardElevated)
            .border(1.2.dp, borderAccent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = borderAccent,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = when {
                    hasGoldSurplus -> "تسویه کامل فاکتور + مدیریت مازاد اعتبار طلایی"
                    hasTomanRemainder -> "تسویه کامل از اعتبار تومانی + حفظ مانده در حساب مشتری"
                    else -> "تسویه کامل فاکتور با اعتبار خرید مشتری"
                },
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(EmeraldGlow.copy(alpha = 0.11f))
                .padding(9.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "کل مبلغ فاکتور (${PersianFormatters.formatCurrency(newInvoiceFinalPrice)} تومان) از محل اعتبار مشتری تسویه شد و نیاز به پرداخت وجه جدید نیست.",
                    color = EmeraldGlow,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                if (hasTomanRemainder) {
                    Text(
                        text = "مبلغ ${PersianFormatters.formatCurrency(settlementPlan.tomanAppliedToInvoice)} تومان از اعتبار تومانی کسر شد و مانده ${PersianFormatters.formatCurrency(settlementPlan.tomanRemainingInWallet)} تومان همچنان در اعتبار ثابت تومانی مشتری محفوظ می‌ماند (بدون ایجاد ردیف تکراری).",
                        color = colors.textPrimary,
                        fontSize = 10.5.sp
                    )
                } else if (!hasGoldSurplus) {
                    Text(
                        text = "اعتبارهای انتخاب‌شده پس از صدور این فاکتور به‌صورت خودکار تسویه می‌شوند.",
                        color = colors.textSecondary,
                        fontSize = 10.sp
                    )
                }
            }
        }

        if (hasGoldSurplus) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFFF59E0B).copy(alpha = 0.14f))
                    .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f), RoundedCornerShape(9.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "مابه‌التفاوت مازاد اعتبار طلایی:",
                    color = colors.textPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${PersianFormatters.formatCurrency(settlementPlan.goldSurplusAmount)} تومان",
                    color = Color(0xFFF59E0B),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            // انتخاب نحوه مدیریت مازاد: پیش‌فرض تبدیل به اعتبار ثابت تومانی vs عودت نقدی/بانکی
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isToCredit = goldSurplusHandlingMode == "TO_FIXED_CREDIT"
                Box(
                    modifier = Modifier
                        .weight(1.25f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isToCredit) GoldPrimary.copy(alpha = 0.18f) else colors.cardBackground)
                        .border(1.dp, if (isToCredit) GoldPrimary else colors.cardBorder, RoundedCornerShape(10.dp))
                        .clickable { onGoldSurplusHandlingModeChange("TO_FIXED_CREDIT") }
                        .padding(horizontal = 8.dp, vertical = 9.dp)
                        .testTag("surplus_to_fixed_credit_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ثبت مازاد به عنوان اعتبار تومانی",
                        color = if (isToCredit) GoldPrimary else colors.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = if (isToCredit) FontWeight.ExtraBold else FontWeight.Medium
                    )
                }

                val isRefundCashBank = goldSurplusHandlingMode == "CASH_BANK_REFUND"
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isRefundCashBank) CyanAccent.copy(alpha = 0.18f) else colors.cardBackground)
                        .border(1.dp, if (isRefundCashBank) CyanAccent else colors.cardBorder, RoundedCornerShape(10.dp))
                        .clickable { onGoldSurplusHandlingModeChange("CASH_BANK_REFUND") }
                        .padding(horizontal = 8.dp, vertical = 9.dp)
                        .testTag("surplus_immediate_refund_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "عودت نقدی / بانکی",
                        color = if (isRefundCashBank) CyanAccent else colors.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = if (isRefundCashBank) FontWeight.ExtraBold else FontWeight.Medium
                    )
                }
            }

            if (goldSurplusHandlingMode == "TO_FIXED_CREDIT") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(GoldPrimary.copy(alpha = 0.1f))
                        .padding(horizontal = 9.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "اعتبار طلایی مصرف می‌شود و مبلغ ${PersianFormatters.formatCurrency(settlementPlan.goldSurplusAmount)} تومان به‌عنوان اعتبار ثابت تومانی در پرونده مشتری ثبت می‌گردد (بدون خروج وجه از صندوق).",
                        color = colors.textPrimary,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isCash = surplusRefundMethod == "CASH"
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isCash) EmeraldGlow.copy(alpha = 0.18f) else colors.cardBackground)
                            .border(1.dp, if (isCash) EmeraldGlow else colors.cardBorder, RoundedCornerShape(10.dp))
                            .clickable { onSurplusRefundMethodChange("CASH") }
                            .testTag("surplus_refund_cash_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = if (isCash) EmeraldGlow else colors.textSecondary, modifier = Modifier.size(17.dp))
                            Text(
                                text = "پرداخت نقدی",
                                color = if (isCash) EmeraldGlow else colors.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = if (isCash) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }

                    val isBank = surplusRefundMethod == "BANK_TRANSFER"
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isBank) CyanAccent.copy(alpha = 0.18f) else colors.cardBackground)
                            .border(1.dp, if (isBank) CyanAccent else colors.cardBorder, RoundedCornerShape(10.dp))
                            .clickable { onSurplusRefundMethodChange("BANK_TRANSFER") }
                            .testTag("surplus_refund_bank_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.AccountBalance, contentDescription = null, tint = if (isBank) CyanAccent else colors.textSecondary, modifier = Modifier.size(17.dp))
                            Text(
                                text = "واریز به حساب / کارت",
                                color = if (isBank) CyanAccent else colors.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = if (isBank) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                CompactInvoiceInputField(
                    value = surplusRefundInfo,
                    onValueChange = onSurplusRefundInfoChange,
                    hint = if (surplusRefundMethod == "BANK_TRANSFER") "شماره کارت/شبا مشتری یا کد پیگیری (اختیاری)" else "توضیحات پرداخت نقدی مابه‌التفاوت (اختیاری)",
                    icon = Icons.Default.ReceiptLong,
                    iconTint = GoldLight,
                    keyboardType = KeyboardType.Text,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("surplus_refund_info_input")
                )
            }
        }
    }
}


