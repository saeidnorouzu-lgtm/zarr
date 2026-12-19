package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.GoldItemEntity
import com.example.data.util.GoldBarcodeUtil
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors

private val ModernBlue = Color(0xFF06B6D4)

fun getDisplayCategoryName(batch: GoldItemEntity): String {
    val raw = batch.goldType.trim()
    val title = batch.title.trim()
    return when {
        raw == "COIN" || title.contains("سکه") || title.contains("پارسیان") -> "سکه"
        raw == "GOLD_MELTED" || raw == "MELTED" || title.contains("آبشده") -> "طلا آبشده"
        raw == "GOLD_NO_WAGE" || title.contains("بدون اجرت") -> "طلای بدون اجرت"
        raw == "JEWELRY" || title.contains("جواهر") -> "جواهر"
        raw == "شمش" || title.startsWith("شمش") -> "شمش"
        raw != "GOLD_18K" && raw.isNotBlank() && raw != "مصنوع طلا" -> raw
        else -> "مصنوع طلا"
    }
}

/**
 * دیالوگ ویرایش مشخصات پارت در بخش کارتکس و تاریخچه مدل کالا
 * با UI، استایل و چیدمان دقیقاً منطبق بر بخش «ویرایش طلا در انبار» و «ثبت ورود قطعه طلا به انبار»
 * (شامل GoldInputField با آیکون‌های استاندارد، پیشنهادات هوشمند، تفکیک هزارگان، دکمه‌های کنترل تعداد، بنر وزن خالص و کادر DualCalculationSummaryCard)
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun EditBatchPartDialog(
    batch: GoldItemEntity,
    batchIndex: Int,
    existingOtherBarcodes: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onSave: (GoldItemEntity) -> Unit,
    onSaveWithInitialLocation: ((updated: GoldItemEntity, initialLocation: String) -> Unit)? = null
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val partEditDecision = remember(batch) {
        com.example.data.util.InventoryStockChecker.checkBatchPartEditPermission(batch)
    }
    val isBatchEditBlocked = partEditDecision is com.example.data.util.InventoryStockChecker.EditDecision.Blocked

    val initialLocationSnapshot = remember(batch.id) { batch.location.trim() }
    var barcodeInput by remember { mutableStateOf(batch.barcode) }
    var location by remember(batch.id) { mutableStateOf(batch.location) }
    var quantityInput by remember { mutableStateOf(batch.quantity.toString()) }
    val isIngotInitial = batch.title.trim().startsWith("شمش") ||
        batch.goldType.trim() == "شمش" ||
        getDisplayCategoryName(batch).contains("شمش")
    val isParsianInitial = batch.title.contains("پارسیان") ||
        batch.goldType.contains("پارسیان") ||
        getDisplayCategoryName(batch).contains("پارسیان")
    val initialWeightValue = if ((isIngotInitial || isParsianInitial) && batch.weight > 0.0 && batch.quantity > 1) {
        val divided = batch.weight / batch.quantity.toDouble()
        val optionsWeights = if (isIngotInitial) {
            IngotWeightOption.ALL_OPTIONS.map { it.weightGrams }
        } else {
            ParsianWeightOption.ALL_OPTIONS.map { it.weightGrams }
        }
        val matchesDivided = optionsWeights.any { kotlin.math.abs(it - divided) < 0.001 }
        val matchesDirect = optionsWeights.any { kotlin.math.abs(it - batch.weight) < 0.001 }
        if (matchesDivided) divided else if (matchesDirect) batch.weight else divided
    } else {
        batch.weight
    }
    var weightInput by remember { mutableStateOf(if (initialWeightValue > 0) (if (initialWeightValue % 1.0 == 0.0) initialWeightValue.toLong().toString() else initialWeightValue.toString()) else "") }
    var stoneWeightInput by remember { mutableStateOf(if (batch.stoneWeight > 0) (if (batch.stoneWeight % 1.0 == 0.0) batch.stoneWeight.toLong().toString() else batch.stoneWeight.toString()) else "") }
    var caratInput by remember { mutableStateOf(batch.carat.toString()) }
    var purchasePriceInput by remember { mutableStateOf(if (batch.purchasePricePerGram > 0L) batch.purchasePricePerGram.toString() else "") }
    var purchaseWageInput by remember {
        val initial = if (batch.purchaseWagePercent > 0.0 && batch.purchaseWagePercent.isFinite()) {
            if (batch.purchaseWagePercent % 1.0 == 0.0) batch.purchaseWagePercent.toLong().toString() else batch.purchaseWagePercent.toString()
        } else if (batch.notes.contains("اجرت خرید:")) {
            batch.notes.substringAfter("اجرت خرید:").substringBefore("%").substringBefore("|").trim()
        } else ""
        mutableStateOf(initial)
    }
    var wagePercentInput by remember { mutableStateOf(if (batch.wagePercent > 0) (if (batch.wagePercent % 1.0 == 0.0) batch.wagePercent.toLong().toString() else batch.wagePercent.toString()) else "") }
    var profitPercentInput by remember { mutableStateOf(if (batch.profitPercent > 0) (if (batch.profitPercent % 1.0 == 0.0) batch.profitPercent.toLong().toString() else batch.profitPercent.toString()) else "7") }
    var taxPercentInput by remember {
        val initialTax = if (batch.purchaseTaxPercent > 0.0 && batch.purchaseTaxPercent.isFinite()) {
            if (batch.purchaseTaxPercent % 1.0 == 0.0) batch.purchaseTaxPercent.toLong().toString() else batch.purchaseTaxPercent.toString()
        } else "0"
        mutableStateOf(initialTax)
    }
    var accessoriesInput by remember { mutableStateOf(batch.accessories) }
    var meltingFeeInput by remember {
        mutableStateOf(
            if (batch.meltingFee > 0L) batch.meltingFee.toString() else ""
        )
    }
    var burnedExpenseInput by remember {
        mutableStateOf(
            if (batch.burnedExpense > 0L) batch.burnedExpense.toString() else ""
        )
    }
    var assayNumberInput by remember {
        mutableStateOf(
            batch.assayNumber.trim().ifBlank {
                if (batch.notes.contains("انگ ری‌گیری:")) {
                    batch.notes.substringAfter("انگ ری‌گیری:").substringBefore("|").trim()
                } else ""
            }
        )
    }

    val barcodeFocusRequester = remember { FocusRequester() }
    val caratFocusRequester = remember { FocusRequester() }
    val quantityFocusRequester = remember { FocusRequester() }
    val weightFocusRequester = remember { FocusRequester() }
    val profitFocusRequester = remember { FocusRequester() }
    val taxFocusRequester = remember { FocusRequester() }
    val assayNumberFocusRequester = remember { FocusRequester() }

    var barcodeError by remember { mutableStateOf<String?>(null) }
    var caratError by remember { mutableStateOf<String?>(null) }
    var quantityError by remember { mutableStateOf<String?>(null) }
    var weightError by remember { mutableStateOf<String?>(null) }
    var profitError by remember { mutableStateOf<String?>(null) }
    var taxError by remember { mutableStateOf<String?>(null) }
    var assayNumberError by remember { mutableStateOf<String?>(null) }
    var showConfirmSaveDialog by remember { mutableStateOf(false) }

    val categoryDisplay = getDisplayCategoryName(batch)
    val rawCategory = batch.goldType.trim()
    val title = batch.title.trim()

    val isCoinCategory = rawCategory == "COIN" || rawCategory.contains("سکه") || title.contains("سکه") || title.contains("پارسیان") || categoryDisplay.contains("سکه")
    val isParsianCoin = title.contains("پارسیان") || categoryDisplay.contains("پارسیان") || rawCategory.contains("پارسیان")
    val isBankCoin = isCoinCategory && !isParsianCoin

    val isIngotCategory = title.startsWith("شمش") || rawCategory == "شمش" || categoryDisplay.contains("شمش")
    val isMeltedGold = rawCategory == "GOLD_MELTED" || rawCategory == "MELTED" || title.contains("آبشده") || title.contains("ابشده") || categoryDisplay.contains("آبشده") || categoryDisplay.contains("ابشده")
    val isAbshodeh = isIngotCategory || isMeltedGold
    val isPureAbshodehOnly = isMeltedGold && !isIngotCategory
    val showAssayField = isPureAbshodehOnly || batch.assayNumber.isNotBlank()

    val showStoneWeightAndAccessories = !isAbshodeh && !isCoinCategory
    val showCaratInput = !isCoinCategory
    val showGrossWeight = !isBankCoin
    val showNetWeightBanner = !isBankCoin

    val categoryName = if (rawCategory.isNotBlank() && rawCategory != "GOLD_18K") rawCategory else categoryDisplay

    val categorySuggestions = remember(categoryName, context) {
        com.example.data.preferences.InventorySuggestionPreferences.getSuggestionsForCategory(context, categoryName)
    }

    val parsedWeight = PersianFormatters.parseAmount(weightInput)
    val parsedStone = PersianFormatters.parseAmount(stoneWeightInput)
    val calculatedNetWeight = (parsedWeight - parsedStone).coerceAtLeast(0.0)

    val isImeVisible = WindowInsets.isImeVisible
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    BackHandler(enabled = isImeVisible) {
        keyboardController?.hide()
        focusManager.clearFocus()
    }

    Dialog(
        onDismissRequest = {
            if (!isImeVisible) {
                onDismiss()
            } else {
                keyboardController?.hide()
                focusManager.clearFocus()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isImeVisible
        )
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.70f))
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (colors.isDark && colors.isGlass) colors.sheetBackground else if (colors.isDark) Color(0xFF0F1D28) else Color(0xFFFFFFFF)
                    ),
                    border = BorderStroke(1.5.dp, GoldPrimary.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 640.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        // سربرگ دیالوگ
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ویرایش مشخصات پارت #${PersianFormatters.toPersianDigits(batchIndex.toString())}",
                                color = GoldPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                            }
                        }

                        Text(
                            text = "مدل: «${batch.title}» • دسته‌بندی: ${getDisplayCategoryName(batch)}",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                        )

                        HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f))

                        Spacer(modifier = Modifier.height(10.dp))

                        // ۱. کد بارکد پارت (GoldInputField با آیکون بارکد)
                        GoldInputField(
                            label = "کد بارکد پایه پارت",
                            value = barcodeInput,
                            onValueChange = { raw ->
                                val englishRaw = PersianFormatters.normalizeToEnglishDigits(raw)
                                val filtered = englishRaw.filter { ch ->
                                    (ch in '0'..'9') || (ch in 'a'..'z') || (ch in 'A'..'Z') || ch == '-'
                                }.take(20)
                                barcodeInput = filtered
                                barcodeError = null
                            },
                            trailingIcon = Icons.Default.QrCodeScanner,
                            iconTint = GoldPrimary,
                            keyboardType = KeyboardType.Text,
                            visualTransformation = VisualTransformation.None,
                            isError = barcodeError != null,
                            errorMessage = barcodeError,
                            focusRequester = barcodeFocusRequester,
                            modifier = Modifier.fillMaxWidth()
                        )

                        val isPackagedSerialEdit = remember(batch.goldType, batch.title, barcodeInput) {
                            GoldBarcodeUtil.isPackagedSerialCategory(
                                categoryOrGoldType = batch.goldType,
                                title = batch.title,
                                barcode = barcodeInput.ifBlank { batch.barcode }
                            )
                        }
                        val liveEditQty = quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1
                        val liveBaseBarcode = barcodeInput.trim().ifBlank { batch.barcode }
                        val liveSoldSerials = remember(batch.soldSerialBarcodes) {
                            GoldBarcodeUtil.parseSerialList(batch.soldSerialBarcodes)
                        }
                        val liveSerialPreview = remember(isPackagedSerialEdit, liveBaseBarcode, liveEditQty, liveSoldSerials, batch.serialBarcodes) {
                            if (isPackagedSerialEdit && (liveEditQty > 1 || liveSoldSerials.isNotEmpty())) {
                                GoldBarcodeUtil.generateBatchSerialList(
                                    baseBarcode = liveBaseBarcode,
                                    quantity = liveEditQty,
                                    soldSerials = liveSoldSerials,
                                    existingStoredSerials = GoldBarcodeUtil.parseSerialList(batch.serialBarcodes)
                                )
                            } else {
                                emptyList()
                            }
                        }

                        if (liveSerialPreview.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(GoldPrimary.copy(alpha = 0.08f))
                                    .border(1.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "بارکدهای سریالی این پارت (${PersianFormatters.toPersianDigits(liveSerialPreview.size.toString())} عدد):",
                                    color = GoldPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    liveSerialPreview.take(18).forEach { serial ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colors.cardElevated)
                                                .border(0.75.dp, GoldPrimary.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = serial,
                                                color = colors.textPrimary,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    if (liveSerialPreview.size > 18) {
                                        Text(
                                            text = "... تا ${liveSerialPreview.last()}",
                                            color = GoldPrimary,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(vertical = 3.dp)
                                        )
                                    }
                                }
                                if (liveSoldSerials.isNotEmpty()) {
                                    Text(
                                        text = "فروخته‌شده قبلی: ${liveSoldSerials.joinToString("، ")}",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // ۲. موقعیت فیزیکی نگهداری طلا
                        Text(
                            "موقعیت فیزیکی نگهداری طلا:",
                            color = colors.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GoldItemEntity.ALL_LOCATIONS.forEach { loc ->
                                val isLocSel = location == loc
                                FilterChip(
                                    selected = isLocSel,
                                    onClick = { location = loc },
                                    modifier = Modifier.testTag("edit_batch_location_chip_$loc"),
                                    label = { Text(loc, fontSize = 11.sp, fontWeight = if (isLocSel) FontWeight.Bold else FontWeight.Normal) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ModernBlue.copy(alpha = 0.25f),
                                        selectedLabelColor = ModernBlue,
                                        containerColor = colors.cardElevated,
                                        labelColor = colors.textSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isLocSel,
                                        borderColor = if (isLocSel) ModernBlue else colors.cardBorder
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // ۳. ردیف اول: قیمت خرید گرمی (تومان)  -  اجرت ساخت خرید
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GoldInputField(
                                label = when {
                                    isBankCoin -> "قیمت خرید هر عدد سکه (تومان)"
                                    isAbshodeh || rawCategory.equals("GOLD_INGOT", ignoreCase = true) -> "قیمت خرید طلای ۱۸ عیار (تومان)"
                                    else -> "قیمت خرید گرمی (تومان)"
                                },
                                value = purchasePriceInput,
                                onValueChange = { purchasePriceInput = PersianFormatters.sanitizeDecimalInput(it) },
                                trailingIcon = Icons.Default.MonetizationOn,
                                iconTint = GoldLight,
                                keyboardType = KeyboardType.Number,
                                visualTransformation = ThousandsSeparatorVisualTransformation(),
                                suggestion = categorySuggestions.purchasePrice,
                                suggestions = categorySuggestions.purchasePriceList,
                                onApplySuggestion = { purchasePriceInput = it },
                                modifier = Modifier.weight(1.3f)
                            )

                            GoldInputField(
                                label = "اجرت ساخت خرید",
                                value = purchaseWageInput,
                                onValueChange = { purchaseWageInput = it },
                                trailingIcon = Icons.Default.Percent,
                                iconTint = GoldLight,
                                keyboardType = KeyboardType.Decimal,
                                visualTransformation = VisualTransformation.None,
                                suggestion = categorySuggestions.purchaseWage,
                                suggestions = categorySuggestions.purchaseWageList,
                                onApplySuggestion = { purchaseWageInput = it },
                                modifier = Modifier.weight(1.1f)
                            )
                        }

                        if (isPureAbshodehOnly) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GoldInputField(
                                    label = "هزینه ذوب و ری‌گیری (تومان)",
                                    value = meltingFeeInput,
                                    onValueChange = { meltingFeeInput = PersianFormatters.sanitizeDecimalInput(it) },
                                    trailingIcon = Icons.Default.LocalFireDepartment,
                                    iconTint = Color(0xFFF97316),
                                    keyboardType = KeyboardType.Number,
                                    visualTransformation = ThousandsSeparatorVisualTransformation(),
                                    modifier = Modifier.weight(1f)
                                )
                                GoldInputField(
                                    label = "هزینه سوخت‌شده (تومان)",
                                    value = burnedExpenseInput,
                                    onValueChange = { burnedExpenseInput = PersianFormatters.sanitizeDecimalInput(it) },
                                    trailingIcon = Icons.Default.MonetizationOn,
                                    iconTint = Color(0xFFEF4444),
                                    keyboardType = KeyboardType.Number,
                                    visualTransformation = ThousandsSeparatorVisualTransformation(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (showAssayField) {
                            Spacer(modifier = Modifier.height(10.dp))
                            GoldInputField(
                                label = "شماره انگ / آزمایشگاه *",
                                value = assayNumberInput,
                                onValueChange = {
                                    assayNumberInput = it
                                    assayNumberError = null
                                },
                                trailingIcon = Icons.Default.FactCheck,
                                iconTint = GoldPrimary,
                                keyboardType = KeyboardType.Text,
                                visualTransformation = VisualTransformation.None,
                                isError = assayNumberError != null,
                                errorMessage = assayNumberError,
                                focusRequester = assayNumberFocusRequester,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // ۴. ردیف دوم: تعداد  -  وزن ناخالص  -  عیار
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!isPureAbshodehOnly) {
                                GoldQuantityInputField(
                                    label = "تعداد",
                                    value = quantityInput,
                                    onValueChange = {
                                        quantityInput = it
                                        quantityError = null
                                        barcodeError = null
                                    },
                                    onIncrement = {
                                        val cur = quantityInput.toIntOrNull() ?: 1
                                        quantityInput = (cur + 1).toString()
                                        quantityError = null
                                        barcodeError = null
                                    },
                                    onDecrement = {
                                        val cur = quantityInput.toIntOrNull() ?: 1
                                        quantityInput = (cur - 1).coerceAtLeast(1).toString()
                                        quantityError = null
                                        barcodeError = null
                                    },
                                    trailingIcon = Icons.Default.FormatListNumbered,
                                    iconTint = GoldLight,
                                    isError = quantityError != null,
                                    errorMessage = quantityError,
                                    focusRequester = quantityFocusRequester,
                                    modifier = Modifier.weight(1.2f)
                                )
                            }

                            if (showGrossWeight) {
                                if (isParsianCoin) {
                                    ParsianWeightSpinner(
                                        selectedWeightInput = weightInput,
                                        onWeightSelected = {
                                            weightInput = it
                                            weightError = null
                                        },
                                        isError = weightError != null,
                                        errorMessage = weightError,
                                        modifier = Modifier.weight(1.4f)
                                    )
                                } else if (isIngotCategory) {
                                    IngotWeightSpinner(
                                        selectedWeightInput = weightInput,
                                        onWeightSelected = {
                                            weightInput = it
                                            weightError = null
                                        },
                                        isError = weightError != null,
                                        errorMessage = weightError,
                                        modifier = Modifier.weight(1.4f)
                                    )
                                } else {
                                    GoldInputField(
                                        label = "وزن کل (گرم) *",
                                        value = weightInput,
                                        onValueChange = {
                                            weightInput = it
                                            weightError = null
                                        },
                                        trailingIcon = Icons.Default.Scale,
                                        iconTint = CyanAccent,
                                        keyboardType = KeyboardType.Decimal,
                                        visualTransformation = VisualTransformation.None,
                                        isError = weightError != null,
                                        errorMessage = weightError,
                                        focusRequester = weightFocusRequester,
                                        modifier = Modifier.weight(1.3f)
                                    )
                                }
                            }

                            if (showCaratInput) {
                                GoldInputField(
                                    label = if (isAbshodeh) "عیار دقیق (۷۵۰)" else "عیار (۷۵۰)",
                                    value = caratInput,
                                    onValueChange = {
                                        caratInput = it
                                        caratError = null
                                    },
                                    trailingIcon = Icons.Default.Category,
                                    iconTint = GoldLight,
                                    keyboardType = KeyboardType.Number,
                                    visualTransformation = VisualTransformation.None,
                                    isError = caratError != null,
                                    errorMessage = caratError,
                                    focusRequester = caratFocusRequester,
                                    modifier = Modifier.weight(0.9f)
                                )
                            }
                        }

                        // ۵. ردیف سوم: کسر سنگ  -  متعلقات
                        if (showStoneWeightAndAccessories) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GoldInputField(
                                    label = "وزن سنگ / نگین (گرم)",
                                    value = stoneWeightInput,
                                    onValueChange = { stoneWeightInput = it },
                                    trailingIcon = Icons.Default.Scale,
                                    iconTint = Color(0xFFEF4444),
                                    keyboardType = KeyboardType.Decimal,
                                    visualTransformation = VisualTransformation.None,
                                    suggestion = categorySuggestions.stoneWeight,
                                    suggestions = categorySuggestions.stoneWeightList,
                                    onApplySuggestion = { stoneWeightInput = it },
                                    modifier = Modifier.weight(1.1f)
                                )

                                GoldInputField(
                                    label = "مبلغ متعلقات (تومان)",
                                    value = accessoriesInput,
                                    onValueChange = { accessoriesInput = PersianFormatters.sanitizeDecimalInput(it) },
                                    trailingIcon = Icons.Default.MonetizationOn,
                                    iconTint = CyanAccent,
                                    keyboardType = KeyboardType.Number,
                                    visualTransformation = ThousandsSeparatorVisualTransformation(),
                                    modifier = Modifier.weight(1.2f)
                                )
                            }
                        }

                        // ۶. بنر نمایش زنده وزن خالص
                        if (showNetWeightBanner) {
                            Spacer(modifier = Modifier.height(8.dp))
                            val qty = if (isPureAbshodehOnly) 1 else (quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1)
                            val displayNetWeight = if (isParsianCoin || isIngotCategory) (parsedWeight * qty) else calculatedNetWeight
                            val editCaratVal = caratInput.toIntOrNull() ?: batch.carat
                            val converted750 = if (isAbshodeh && editCaratVal > 0) ((displayNetWeight * editCaratVal) / 750.0) else null
                            val formulaSubtitle = if (isParsianCoin || isIngotCategory) {
                                "${PersianFormatters.toPersianDigits(qty.toString())} عدد × ${PersianFormatters.formatWeight(parsedWeight)} گرم"
                            } else null

                            CalculatedNetWeightBanner(
                                calculatedNetWeight = displayNetWeight,
                                formulaSubtitle = formulaSubtitle,
                                convertedWeight750 = converted750
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // ۷. ردیف چهارم: اجرت فروشگاه (%)  -  سود فروشگاه (%)  -  ارزش افزوده
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!isCoinCategory && !isPureAbshodehOnly) {
                                GoldInputField(
                                    label = "اجرت فروشگاه (%)",
                                    value = wagePercentInput,
                                    onValueChange = { wagePercentInput = it },
                                    trailingIcon = Icons.Default.Percent,
                                    iconTint = Color(0xFFA78BFA),
                                    keyboardType = KeyboardType.Decimal,
                                    visualTransformation = VisualTransformation.None,
                                    suggestion = categorySuggestions.saleWage,
                                    suggestions = categorySuggestions.saleWageList,
                                    onApplySuggestion = { wagePercentInput = it },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            GoldInputField(
                                label = "سود فروشگاه (%)",
                                value = profitPercentInput,
                                onValueChange = {
                                    profitPercentInput = it
                                    profitError = null
                                },
                                trailingIcon = Icons.Default.TrendingUp,
                                iconTint = EmeraldGlow,
                                keyboardType = KeyboardType.Decimal,
                                visualTransformation = VisualTransformation.None,
                                isError = profitError != null,
                                errorMessage = profitError,
                                focusRequester = profitFocusRequester,
                                suggestion = categorySuggestions.profit,
                                suggestions = categorySuggestions.profitList,
                                onApplySuggestion = {
                                    profitPercentInput = it
                                    profitError = null
                                },
                                modifier = Modifier.weight(1f)
                            )

                            if (!isCoinCategory) {
                                GoldInputField(
                                    label = "ارزش افزوده",
                                    value = taxPercentInput,
                                    onValueChange = {
                                        taxPercentInput = it
                                        taxError = null
                                    },
                                    trailingIcon = Icons.Default.Percent,
                                    iconTint = CyanAccent,
                                    keyboardType = KeyboardType.Decimal,
                                    visualTransformation = VisualTransformation.None,
                                    isError = taxError != null,
                                    errorMessage = taxError,
                                    focusRequester = taxFocusRequester,
                                    modifier = Modifier.weight(0.9f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // ۸. کادر جامع برآورد مالی و مالکیتی پارت
                        val editCaratVal = caratInput.toIntOrNull() ?: batch.carat
                        val editAbshodehConverted750 = if (isAbshodeh && editCaratVal > 0) ((calculatedNetWeight * editCaratVal) / 750.0) else null
                        DualCalculationSummaryCard(
                            netWeight = if (showNetWeightBanner) calculatedNetWeight else 0.0,
                            purchasePricePerGram = PersianFormatters.parseToman(purchasePriceInput),
                            purchaseWagePercent = PersianFormatters.parseAmount(purchaseWageInput),
                            saleWagePercent = if (isPureAbshodehOnly) 0.0 else PersianFormatters.parseAmount(wagePercentInput),
                            profitPercent = PersianFormatters.parseAmount(profitPercentInput),
                            taxPercent = PersianFormatters.parseAmount(taxPercentInput),
                            accessoriesAmount = if (showStoneWeightAndAccessories) PersianFormatters.parseToman(accessoriesInput) else 0L,
                            quantity = if (isPureAbshodehOnly) 1 else (quantityInput.toIntOrNull() ?: 1),
                            isCoinCategory = isCoinCategory,
                            isParsianCoin = isParsianCoin,
                            isAbshodeh = isAbshodeh,
                            carat = editCaratVal,
                            convertedWeight750 = editAbshodehConverted750,
                            meltingFee = if (isPureAbshodehOnly) PersianFormatters.parseToman(meltingFeeInput) else 0L,
                            burnedExpense = if (isPureAbshodehOnly) PersianFormatters.parseToman(burnedExpenseInput) else 0L
                        )

                        if (partEditDecision is com.example.data.util.InventoryStockChecker.EditDecision.Blocked) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                                    .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = "⛔ ${partEditDecision.reason}",
                                    color = Color(0xFFEF4444),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // دکمه‌های انصراف و ذخیره تغییرات پارت
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("انصراف", color = colors.textSecondary, fontSize = 12.sp)
                            }

                            Button(
                                enabled = !isBatchEditBlocked,
                                onClick = {
                                    if (partEditDecision is com.example.data.util.InventoryStockChecker.EditDecision.Blocked) {
                                        android.widget.Toast.makeText(context, partEditDecision.reason, android.widget.Toast.LENGTH_LONG).show()
                                        return@Button
                                    }
                                    val vRes = validateGoldForm(
                                        title = batch.title,
                                        selectedCategory = categoryName,
                                        isCoinCategory = isCoinCategory,
                                        showGrossWeight = showGrossWeight,
                                        showCaratInput = showCaratInput,
                                        weightInput = weightInput,
                                        caratInput = caratInput,
                                        profitPercentInput = profitPercentInput,
                                        taxPercentInput = taxPercentInput,
                                        quantityInput = if (isPureAbshodehOnly) "1" else quantityInput,
                                        context = context
                                    )

                                    val isAssayMissing = showAssayField && assayNumberInput.trim().isBlank()
                                    assayNumberError = if (isAssayMissing) "شماره انگ / آزمایشگاه الزامی است" else null

                                    quantityError = vRes.quantityError
                                    weightError = vRes.weightError
                                    caratError = vRes.caratError
                                    profitError = vRes.profitError
                                    taxError = vRes.taxError

                                    if (!vRes.isValid || isAssayMissing) {
                                        if (vRes.isValid && isAssayMissing) {
                                            android.widget.Toast.makeText(context, "لطفاً شماره انگ / آزمایشگاه را وارد کنید.", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                        when {
                                            vRes.quantityError != null -> try { quantityFocusRequester.requestFocus() } catch (_: Exception) {}
                                            vRes.weightError != null -> try { weightFocusRequester.requestFocus() } catch (_: Exception) {}
                                            vRes.caratError != null -> try { caratFocusRequester.requestFocus() } catch (_: Exception) {}
                                            vRes.profitError != null -> try { profitFocusRequester.requestFocus() } catch (_: Exception) {}
                                            vRes.taxError != null -> try { taxFocusRequester.requestFocus() } catch (_: Exception) {}
                                            isAssayMissing -> try { assayNumberFocusRequester.requestFocus() } catch (_: Exception) {}
                                        }
                                        return@Button
                                    }

                                    val cleanCandidateBarcode = GoldBarcodeUtil.normalizeBarcodeToken(barcodeInput.trim())
                                    if (cleanCandidateBarcode.isBlank()) {
                                        barcodeError = "کد بارکد پایه الزامی است"
                                        android.widget.Toast.makeText(context, "لطفاً کد بارکد پایه پارت را وارد کنید.", android.widget.Toast.LENGTH_SHORT).show()
                                        try { barcodeFocusRequester.requestFocus() } catch (_: Exception) {}
                                        return@Button
                                    }
                                    val editQtyVal = if (isPureAbshodehOnly) 1 else (quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1)
                                    val conflictBarcode = GoldBarcodeUtil.findBarcodeOrSerialConflict(
                                        candidateBaseBarcode = cleanCandidateBarcode,
                                        quantity = editQtyVal,
                                        isPackaged = isPackagedSerialEdit,
                                        otherBarcodes = existingOtherBarcodes,
                                        soldSerials = liveSoldSerials,
                                        existingStoredSerials = GoldBarcodeUtil.parseSerialList(batch.serialBarcodes)
                                    )
                                    if (conflictBarcode != null) {
                                        barcodeError = "بارکد «$conflictBarcode» قبلاً در انبار ثبت شده است"
                                        android.widget.Toast.makeText(
                                            context,
                                            "خطا: بارکد یا سریال «$conflictBarcode» قبلاً برای کالای دیگری ثبت شده است و امکان ثبت تکراری وجود ندارد.",
                                            android.widget.Toast.LENGTH_LONG
                                        ).show()
                                        try { barcodeFocusRequester.requestFocus() } catch (_: Exception) {}
                                        return@Button
                                    }
                                    barcodeError = null

                                    showConfirmSaveDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("edit_batch_save_button")
                            ) {
                                Text("ذخیره تغییرات پارت", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }
        }

        // دیالوگ تأیید ذخیره تغییرات پارت
        if (showConfirmSaveDialog) {
            val unitW = PersianFormatters.parseAmount(weightInput)
            val stW = if (showStoneWeightAndAccessories) PersianFormatters.parseAmount(stoneWeightInput) else 0.0
            val qty = if (isPureAbshodehOnly) 1 else (quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1)
            val w = when {
                isBankCoin -> 0.0
                isIngotCategory || isParsianCoin -> unitW * qty
                else -> unitW
            }
            val crt = caratInput.toIntOrNull() ?: batch.carat
            val wgPct = if (isPureAbshodehOnly) 0.0 else PersianFormatters.parseAmount(wagePercentInput)
            val purPrice = PersianFormatters.parseToman(purchasePriceInput)
            val profPct = profitPercentInput.toDoubleOrNull() ?: batch.profitPercent

            AlertDialog(
                onDismissRequest = { showConfirmSaveDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = GoldPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Text(
                        text = "تأیید ذخیره تغییرات پارت",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = colors.textPrimary
                    )
                },
                text = {
                    Text(
                        text = "آیا از ذخیره تغییرات اعمال‌شده در مشخصات پارت #${PersianFormatters.toPersianDigits(batchIndex.toString())} با بارکد «${barcodeInput.ifBlank { batch.barcode }}» اطمینان دارید؟",
                        fontSize = 12.5.sp,
                        color = colors.textSecondary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showConfirmSaveDialog = false
                            val cleanUserNotes = batch.notes
                                .split("|")
                                .map { it.trim() }
                                .filterNot { it.startsWith("سازنده:") || it.startsWith("اجرت خرید:") }
                                .filter { it.isNotBlank() }
                                .joinToString(" | ")

                            val existingMfg = if (batch.notes.contains("سازنده:")) {
                                batch.notes.substringAfter("سازنده:").substringBefore("|").trim()
                            } else ""

                            val updatedNotes = buildString {
                                if (existingMfg.isNotBlank()) append("سازنده: $existingMfg")
                                if (purchaseWageInput.isNotBlank()) {
                                    if (isNotEmpty()) append(" | ")
                                    append("اجرت خرید: ${purchaseWageInput}%")
                                }
                                if (cleanUserNotes.isNotBlank()) {
                                    if (isNotEmpty()) append(" | ")
                                    append(cleanUserNotes)
                                }
                            }

                            val cleanBaseBarcode = GoldBarcodeUtil.normalizeBarcodeToken(barcodeInput.trim().ifBlank { batch.barcode })
                                .ifBlank { batch.barcode }
                            val isPackagedBatch = GoldBarcodeUtil.isPackagedSerialCategory(
                                categoryOrGoldType = batch.goldType,
                                title = batch.title,
                                barcode = cleanBaseBarcode
                            )
                            val updatedSerialBarcodes = if (isPackagedBatch) {
                                GoldBarcodeUtil.serializeSerialList(
                                    GoldBarcodeUtil.generateBatchSerialList(
                                        baseBarcode = cleanBaseBarcode,
                                        quantity = qty,
                                        soldSerials = GoldBarcodeUtil.parseSerialList(batch.soldSerialBarcodes),
                                        existingStoredSerials = GoldBarcodeUtil.parseSerialList(batch.serialBarcodes)
                                    )
                                )
                            } else {
                                batch.serialBarcodes
                            }

                            val updated = batch.copy(
                                barcode = cleanBaseBarcode,
                                location = location.trim().ifBlank { batch.location },
                                quantity = qty,
                                weight = w,
                                stoneWeight = stW,
                                netWeight = (w - stW).coerceAtLeast(0.0),
                                carat = crt,
                                purchasePricePerGram = purPrice,
                                wagePercent = wgPct,
                                profitPercent = profPct,
                                accessories = accessoriesInput.trim(),
                                notes = updatedNotes,
                                meltingFee = if (isPureAbshodehOnly) PersianFormatters.parseToman(meltingFeeInput) else batch.meltingFee,
                                burnedExpense = if (isPureAbshodehOnly) PersianFormatters.parseToman(burnedExpenseInput) else batch.burnedExpense,
                                assayNumber = if (showAssayField) assayNumberInput.trim() else batch.assayNumber,
                                serialBarcodes = updatedSerialBarcodes,
                                purchaseWagePercent = PersianFormatters.parseAmount(purchaseWageInput).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                                purchaseTaxPercent = PersianFormatters.parseAmount(taxPercentInput).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                                accessoriesAmount = PersianFormatters.parseToman(accessoriesInput).coerceAtLeast(0L)
                            )

                            com.example.data.preferences.InventorySuggestionPreferences.saveSuggestions(
                                context = context,
                                category = batch.goldType,
                                title = batch.title,
                                purchasePrice = purchasePriceInput,
                                purchaseWage = purchaseWageInput,
                                saleWage = if (isPureAbshodehOnly) "" else wagePercentInput,
                                profit = profitPercentInput,
                                stoneWeight = stoneWeightInput
                            )

                            if (onSaveWithInitialLocation != null) {
                                onSaveWithInitialLocation(updated, initialLocationSnapshot)
                            } else {
                                onSave(updated)
                            }
                        },
                        modifier = Modifier.testTag("edit_batch_confirm_save_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("تأیید", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirmSaveDialog = false }) {
                        Text("انصراف", color = colors.textSecondary, fontSize = 12.sp)
                    }
                },
                containerColor = colors.cardElevated,
                shape = RoundedCornerShape(14.dp)
            )
        }
    }
}
