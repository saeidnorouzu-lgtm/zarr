package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.PostAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.focus.FocusRequester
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

private val AmberWarn = Color(0xFFF59E0B)
private val ModernBlue = Color(0xFF06B6D4)

/**
 * دیالوگ هوشمند شارژ مجدد و ورود پارت جدید کالا به انبار
 * با طراحی یکپارچه تکست‌باکس‌ها مطابق با بخش «مشخصات و قیمت طلا» (GoldInputField و GoldQuantityInputField):
 * - دارای فیلدهای «اجرت ساخت (%)» و «سود فروشنده (%)» به جای درصد و اجرت ثابت
 * - دارای تکست‌باکس «متعلقات (تومان)»
 * - انتخاب سازنده طلا / برند
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RestockGoldItemDialog(
    sourceItem: GoldItemEntity,
    categoryName: String = "مصنوع طلا",
    manufacturers: List<String> = listOf("تهران", "اصفهان", "یزد", "تبریز", "مشهد", "کارگاه تابان", "طلاسازی آریا", "متفرقه"),
    existingBatches: List<GoldItemEntity> = emptyList(),
    allInventoryBarcodes: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onConfirmNewBatch: (
        weight: Double,
        stoneWeight: Double,
        quantity: Int,
        wagePercent: Double,
        wageAmount: Long,
        purchasePrice: Long,
        profitPercent: Double,
        accessories: String,
        location: String,
        customBarcode: String?,
        notes: String,
        meltingFee: Long,
        burnedExpense: Long,
        assayNumber: String,
        purchaseWagePercent: Double,
        purchaseTaxPercent: Double
    ) -> Unit
) {
    val colors = LocalAppColors.current

    // استخراج سازنده اولیه در صورت وجود در یادداشت‌های کالای مبدا
    val initialManufacturer = remember(sourceItem.notes) {
        if (sourceItem.notes.contains("سازنده:")) {
            sourceItem.notes.substringAfter("سازنده:").substringBefore("|").trim()
        } else ""
    }

    // فیلدهای پارت جدید
    var weightInput by remember { mutableStateOf("") }
    var stoneWeightInput by remember { mutableStateOf("0") }
    var quantityInput by remember { mutableStateOf("1") }
    var wagePercentInput by remember { mutableStateOf(if (sourceItem.wagePercent > 0) sourceItem.wagePercent.toString() else "") }
    var purchaseWagePercentInput by remember {
        val initWage = if (sourceItem.purchaseWagePercent > 0.0 && sourceItem.purchaseWagePercent.isFinite()) {
            if (sourceItem.purchaseWagePercent % 1.0 == 0.0) sourceItem.purchaseWagePercent.toLong().toString() else sourceItem.purchaseWagePercent.toString()
        } else ""
        mutableStateOf(initWage)
    }
    var profitPercentInput by remember { mutableStateOf(if (sourceItem.profitPercent > 0) sourceItem.profitPercent.toString() else "7") }
    var taxPercentInput by remember {
        val initTax = if (sourceItem.purchaseTaxPercent > 0.0 && sourceItem.purchaseTaxPercent.isFinite()) {
            if (sourceItem.purchaseTaxPercent % 1.0 == 0.0) sourceItem.purchaseTaxPercent.toLong().toString() else sourceItem.purchaseTaxPercent.toString()
        } else "0"
        mutableStateOf(initTax)
    }
    var accessoriesInput by remember { mutableStateOf(sourceItem.accessories.ifBlank { "" }) }
    var purchasePriceInput by remember { mutableStateOf(if (sourceItem.purchasePricePerGram > 0L) sourceItem.purchasePricePerGram.toString() else "") }
    var meltingFeeInput by remember { mutableStateOf("") }
    var burnedExpenseInput by remember { mutableStateOf("") }
    var assayNumberInput by remember { mutableStateOf("") }
    var selectedLocation by remember { mutableStateOf(GoldItemEntity.LOCATION_SHOWCASE) }
    var selectedManufacturer by remember { mutableStateOf(initialManufacturer) }
    var notesInput by remember { mutableStateOf("پارت ورودی جدید") }

    // مدیریت بارکد جدید ساختاریافته (پیشوند ۲ حرفی + Parent ID + شماره پارت)
    var customBarcodeOverride by remember { mutableStateOf("") }
    var barcodeSeed by remember { mutableIntStateOf(0) }

    val context = LocalContext.current
    val quantityFocusRequester = remember { FocusRequester() }
    val weightFocusRequester = remember { FocusRequester() }
    val profitFocusRequester = remember { FocusRequester() }
    val taxFocusRequester = remember { FocusRequester() }
    val assayNumberFocusRequester = remember { FocusRequester() }

    var quantityError by remember { mutableStateOf<String?>(null) }
    var weightError by remember { mutableStateOf<String?>(null) }
    var profitError by remember { mutableStateOf<String?>(null) }
    var taxError by remember { mutableStateOf<String?>(null) }
    var assayNumberError by remember { mutableStateOf<String?>(null) }
    var barcodeError by remember { mutableStateOf<String?>(null) }

    val parsedWeight = PersianFormatters.parseAmount(weightInput)
    val parsedStoneWeight = PersianFormatters.parseAmount(stoneWeightInput)
    val calculatedNetWeight = (parsedWeight - parsedStoneWeight).coerceAtLeast(0.0)

    val isAbshodeh = categoryName == "شمش" || categoryName == "طلا آبشده" || categoryName == "آبشده" || categoryName == "ابشده" || categoryName.contains("آبشده") || categoryName.contains("ابشده") || sourceItem.title.contains("آبشده") || sourceItem.title.contains("ابشده") || sourceItem.title.contains("شمش") || sourceItem.goldType.contains("ABSHODEH", ignoreCase = true) || sourceItem.goldType == "GOLD_MELTED" || sourceItem.goldType == "شمش" || sourceItem.goldType.contains("آبشده") || sourceItem.goldType.contains("ابشده")
    val isIngotCategory = categoryName == "شمش" || sourceItem.goldType == "شمش" || sourceItem.title.startsWith("شمش")
    val isPureAbshodehOnly = isAbshodeh && !isIngotCategory
    val isCoinCategory = categoryName == "سکه" || sourceItem.title.contains("سکه") || sourceItem.goldType == "COIN" || sourceItem.goldType.contains("سکه")
    val isParsianCoin = sourceItem.title.contains("پارسیان") || sourceItem.goldType.contains("پارسیان") || categoryName.contains("پارسیان")
    val isBankCoin = isCoinCategory && !isParsianCoin

    val targetFamilyId = remember(sourceItem) {
        if (sourceItem.parentId > 0L) sourceItem.parentId else sourceItem.id.coerceAtLeast(1L)
    }
    val effectiveCategory = remember(sourceItem.goldType, categoryName, sourceItem.title) {
        sourceItem.goldType.ifBlank { categoryName.ifBlank { sourceItem.title } }
    }
    val nextPartNumber = remember(existingBatches, targetFamilyId) {
        GoldBarcodeUtil.computeNextPartNumber(
            familyBarcodes = existingBatches.map { it.barcode },
            nonReturnBatchCount = existingBatches.count { !it.barcode.contains("-RET", ignoreCase = true) },
            parentId = targetFamilyId
        )
    }
    val knownBarcodes = remember(allInventoryBarcodes, existingBatches) {
        if (allInventoryBarcodes.isNotEmpty()) allInventoryBarcodes
        else existingBatches.flatMap { GoldBarcodeUtil.resolveAllBatchBarcodes(it) }.toSet()
    }
    val restockQtyForBarcode = if (isPureAbshodehOnly) 1 else (quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1)
    val isPackagedAuto = remember(effectiveCategory, sourceItem.title) {
        GoldBarcodeUtil.isPackagedSerialCategory(effectiveCategory, sourceItem.title, "")
    }

    val generatedNewBarcode = remember(effectiveCategory, sourceItem.title, targetFamilyId, nextPartNumber, barcodeSeed, knownBarcodes, restockQtyForBarcode, isPackagedAuto) {
        var offset = barcodeSeed
        var candidate = GoldBarcodeUtil.generateStructuredBarcode(
            category = effectiveCategory,
            title = sourceItem.title,
            parentId = targetFamilyId,
            partNumber = nextPartNumber + offset,
            existingBarcodes = knownBarcodes
        )
        if (isPackagedAuto && restockQtyForBarcode > 1) {
            var guard = 0
            while (guard < 200 &&
                GoldBarcodeUtil.generateBatchSerialList(candidate, restockQtyForBarcode).any { knownBarcodes.contains(it) }
            ) {
                offset++
                candidate = GoldBarcodeUtil.generateStructuredBarcode(
                    category = effectiveCategory,
                    title = sourceItem.title,
                    parentId = targetFamilyId,
                    partNumber = nextPartNumber + offset,
                    existingBarcodes = knownBarcodes
                )
                guard++
            }
        }
        candidate
    }

    val showStoneWeightAndAccessories = !isAbshodeh && !isCoinCategory
    val showCaratInput = !isCoinCategory
    val showGrossWeight = !isBankCoin
    val showNetWeightBanner = !isBankCoin

    val categorySuggestions = remember(categoryName, context) {
        com.example.data.preferences.InventorySuggestionPreferences.getSuggestionsForCategory(context, categoryName)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 710.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                    border = BorderStroke(1.2.dp, GoldPrimary.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        // سربرگ دیالوگ
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldGlow.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PostAdd,
                                        contentDescription = null,
                                        tint = EmeraldGlow,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "ورود پارت جدید کالا",
                                        color = colors.textPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "مدل: «${sourceItem.title}» (${sourceItem.carat} عیار)",
                                        color = GoldPrimary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // نوار شناسه مدل (Parent ID) و وضعیت فعال‌بودن مدل
                        val isModelActive = if (existingBatches.isNotEmpty()) {
                            existingBatches.any { it.isActive }
                        } else {
                            sourceItem.isActive
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.cardElevated)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "شناسه مدل (Parent ID): ${PersianFormatters.toPersianDigits(targetFamilyId.toString())}",
                                fontSize = 11.5.sp,
                                color = colors.textSecondary,
                                fontWeight = FontWeight.Medium
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (isModelActive) EmeraldGlow.copy(alpha = 0.2f) else Color(0xFFEF4444).copy(alpha = 0.2f)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (isModelActive) "وضعیت: فعال" else "وضعیت: غیرفعال",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isModelActive) EmeraldGlow else Color(0xFFEF4444)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // فرم ثبت پارت جدید با بارکد مستقل
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Text(
                                text = "💡 پارت شماره ${PersianFormatters.toPersianDigits(nextPartNumber.toString())} برای این مدل با بارکد مستقل ثبت می‌شود تا سوابق فروش و کاردکس دقیقاً تفکیک شوند.",
                                fontSize = 11.sp,
                                color = EmeraldGlow,
                                lineHeight = 16.sp
                            )

                                 // ۱. قیمت خرید گرمی - اجرت خرید
                                 Row(
                                     modifier = Modifier.fillMaxWidth(),
                                     horizontalArrangement = Arrangement.spacedBy(6.dp)
                                 ) {
                                     GoldInputField(
                                         label = when {
                                             isBankCoin -> "قیمت خرید هر عدد سکه (تومان)"
                                             isAbshodeh || sourceItem.goldType.equals("GOLD_INGOT", ignoreCase = true) -> "قیمت خرید طلای ۱۸ عیار (تومان)"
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
                                         value = purchaseWagePercentInput,
                                         onValueChange = { purchaseWagePercentInput = it },
                                         trailingIcon = Icons.Default.Percent,
                                         iconTint = GoldLight,
                                         keyboardType = KeyboardType.Decimal,
                                         visualTransformation = VisualTransformation.None,
                                         suggestion = categorySuggestions.purchaseWage,
                                         suggestions = categorySuggestions.purchaseWageList,
                                         onApplySuggestion = { purchaseWagePercentInput = it },
                                         modifier = Modifier.weight(1.1f)
                                     )
                                 }

                                 if (isPureAbshodehOnly) {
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

                                 // ۲. تعداد - وزن ناخالص - عیار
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
                                             },
                                             onIncrement = {
                                                 val cur = quantityInput.toIntOrNull() ?: 1
                                                 quantityInput = (cur + 1).toString()
                                                 quantityError = null
                                             },
                                             onDecrement = {
                                                 val cur = quantityInput.toIntOrNull() ?: 1
                                                 quantityInput = (cur - 1).coerceAtLeast(1).toString()
                                                 quantityError = null
                                             },
                                             trailingIcon = Icons.Default.FormatListNumbered,
                                             iconTint = GoldLight,
                                             isError = quantityError != null,
                                             errorMessage = quantityError,
                                             focusRequester = quantityFocusRequester,
                                             modifier = Modifier.weight(1.1f)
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
                                                 label = "وزن ناخالص (گرم) *",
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
                                             label = "عیار",
                                             value = sourceItem.carat.toString(),
                                             onValueChange = { },
                                             trailingIcon = Icons.Default.Category,
                                             iconTint = GoldLight,
                                             keyboardType = KeyboardType.Number,
                                             visualTransformation = VisualTransformation.None,
                                             modifier = Modifier.weight(0.9f)
                                         )
                                     }
                                 }

                                 // ۳. کسر سنگ - متعلقات
                                 if (showStoneWeightAndAccessories) {
                                     Row(
                                         modifier = Modifier.fillMaxWidth(),
                                         horizontalArrangement = Arrangement.spacedBy(6.dp)
                                     ) {
                                         GoldInputField(
                                             label = "کسر سنگ (گرم)",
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
                                             label = "متعلقات (تومان)",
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

                                 // ۴. نمایش زنده وزن خالص محاسبه شده
                                 if (showNetWeightBanner) {
                                     val qty = if (isPureAbshodehOnly) 1 else (quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1)
                                     val displayNetWeight = if (isParsianCoin || isIngotCategory) (parsedWeight * qty) else calculatedNetWeight
                                     val restockAbshodehConverted750 = if (isAbshodeh && sourceItem.carat > 0) ((displayNetWeight * sourceItem.carat) / 750.0) else null
                                     val formulaSubtitle = if (isParsianCoin || isIngotCategory) {
                                         "${PersianFormatters.toPersianDigits(qty.toString())} عدد × ${PersianFormatters.formatWeight(parsedWeight)} گرم"
                                     } else null

                                     CalculatedNetWeightBanner(
                                         calculatedNetWeight = displayNetWeight,
                                         formulaSubtitle = formulaSubtitle,
                                         convertedWeight750 = restockAbshodehConverted750
                                     )
                                 }

                                 // ۵. اجرت ساخت فروش - سود فروشگاه - ارزش افزوده
                                 Row(
                                     modifier = Modifier.fillMaxWidth(),
                                     horizontalArrangement = Arrangement.spacedBy(6.dp)
                                 ) {
                                     if (!isCoinCategory && !isPureAbshodehOnly) {
                                         GoldInputField(
                                             label = "اجرت ساخت فروش",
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

                                 // کارت محاسبه بلادرنگ دوکاناله
                                 val restockCardAbshodeh750 = if (isAbshodeh && sourceItem.carat > 0) ((calculatedNetWeight * sourceItem.carat) / 750.0) else null
                                 DualCalculationSummaryCard(
                                     netWeight = if (showNetWeightBanner) calculatedNetWeight else 0.0,
                                     purchasePricePerGram = PersianFormatters.parseToman(purchasePriceInput),
                                     purchaseWagePercent = PersianFormatters.parseAmount(purchaseWagePercentInput),
                                     saleWagePercent = if (isCoinCategory || isPureAbshodehOnly) 0.0 else PersianFormatters.parseAmount(wagePercentInput),
                                     profitPercent = PersianFormatters.parseAmount(profitPercentInput),
                                     taxPercent = PersianFormatters.parseAmount(taxPercentInput),
                                     accessoriesAmount = if (showStoneWeightAndAccessories) PersianFormatters.parseToman(accessoriesInput) else 0L,
                                     quantity = if (isPureAbshodehOnly) 1 else (quantityInput.toIntOrNull() ?: 1),
                                     isCoinCategory = isCoinCategory,
                                     isParsianCoin = isParsianCoin,
                                     isAbshodeh = isAbshodeh,
                                     carat = sourceItem.carat,
                                     convertedWeight750 = restockCardAbshodeh750,
                                     meltingFee = if (isPureAbshodehOnly) PersianFormatters.parseToman(meltingFeeInput) else 0L,
                                     burnedExpense = if (isPureAbshodehOnly) PersianFormatters.parseToman(burnedExpenseInput) else 0L
                                 )

                                if (isPureAbshodehOnly) {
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

                                // ۴. انتخاب سازنده طلا / برند
                                ManufacturerSelectSpinner(
                                    selectedManufacturer = selectedManufacturer,
                                    onManufacturerSelected = { selectedManufacturer = it },
                                    manufacturers = manufacturers
                                )

                                // ۵. بارکد اختصاصی پارت جدید (با پیش‌نمایش و دکمه بازتولید خودکار)
                                val effectiveRestockBarcode = if (customBarcodeOverride.isNotBlank()) customBarcodeOverride else generatedNewBarcode
                                val isPackagedRestock = GoldBarcodeUtil.isPackagedSerialCategory(
                                    categoryOrGoldType = sourceItem.goldType.ifBlank { categoryName },
                                    title = sourceItem.title,
                                    barcode = effectiveRestockBarcode
                                )
                                val restockQtyVal = if (isPureAbshodehOnly) 1 else (quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1)
                                val liveConflictBarcode = remember(effectiveRestockBarcode, restockQtyVal, isPackagedRestock, knownBarcodes) {
                                    GoldBarcodeUtil.findBarcodeOrSerialConflict(
                                        candidateBaseBarcode = effectiveRestockBarcode,
                                        quantity = restockQtyVal,
                                        isPackaged = isPackagedRestock,
                                        otherBarcodes = knownBarcodes
                                    )
                                }
                                SelectAllInventoryTextField(
                                    value = effectiveRestockBarcode,
                                    onValueChange = { raw ->
                                        val englishRaw = PersianFormatters.normalizeToEnglishDigits(raw)
                                        val filtered = englishRaw.filter { ch ->
                                            (ch in '0'..'9') || (ch in 'a'..'z') || (ch in 'A'..'Z') || ch == '-'
                                        }.take(16)
                                        customBarcodeOverride = filtered
                                        barcodeError = null
                                    },
                                    label = "کد بارکد پایه پارت جدید",
                                    placeholder = "خودکار تولید می‌شود",
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.QrCodeScanner,
                                            contentDescription = "بارکد",
                                            tint = if (barcodeError != null || liveConflictBarcode != null) Color(0xFFEF4444) else GoldPrimary
                                        )
                                    },
                                    trailingIcon = {
                                        IconButton(onClick = {
                                            barcodeSeed++
                                            customBarcodeOverride = ""
                                            barcodeError = null
                                        }) {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = "تولید مجدد بارکد",
                                                tint = GoldPrimary
                                            )
                                        }
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                val activeBarcodeWarning = barcodeError ?: liveConflictBarcode?.let {
                                    "بارکد یا سریال «$it» قبلاً در انبار ثبت شده است"
                                }
                                if (activeBarcodeWarning != null) {
                                    Text(
                                        text = "⚠️ $activeBarcodeWarning",
                                        color = Color(0xFFEF4444),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                                if (isPackagedRestock && restockQtyVal > 1 && effectiveRestockBarcode.isNotBlank()) {
                                    val restockSerials = GoldBarcodeUtil.generateBatchSerialList(effectiveRestockBarcode, restockQtyVal)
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
                                            text = "بارکدهای سریالی پارت جدید (${PersianFormatters.toPersianDigits(restockSerials.size.toString())} عدد):",
                                            color = GoldPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            restockSerials.take(16).forEach { serial ->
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
                                            if (restockSerials.size > 16) {
                                                Text(
                                                    text = "... تا ${restockSerials.last()}",
                                                    color = GoldPrimary,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // ۶. انتخاب موقعیت استقرار در انبار
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text("محل استقرار در طلافروشی:", fontSize = 11.5.sp, color = colors.textSecondary)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(
                                            GoldItemEntity.LOCATION_SHOWCASE,
                                            GoldItemEntity.LOCATION_SAFE,
                                            GoldItemEntity.LOCATION_WORKSHOP,
                                            GoldItemEntity.LOCATION_BACKSTOCK
                                        ).forEach { loc ->
                                            val isSelected = selectedLocation == loc
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (isSelected) GoldPrimary.copy(alpha = 0.2f) else colors.cardElevated)
                                                    .border(
                                                        width = 1.dp,
                                                        color = if (isSelected) GoldPrimary else colors.cardBorder,
                                                        shape = RoundedCornerShape(8.dp)
                                                    )
                                                    .clickable { selectedLocation = loc }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = loc,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isSelected) GoldPrimary else colors.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }

                                // ۷. توضیحات و مشخصات پارت
                                GoldInputField(
                                    label = "توضیحات و مشخصات پارت",
                                    value = notesInput,
                                    onValueChange = { notesInput = it },
                                    trailingIcon = Icons.Default.Info,
                                    iconTint = GoldLight,
                                    keyboardType = KeyboardType.Text,
                                    visualTransformation = VisualTransformation.None,
                                    modifier = Modifier.fillMaxWidth()
                                )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // دکمه‌های اقدام زیرین
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("انصراف", color = colors.textSecondary, fontSize = 12.5.sp)
                            }

                            Button(
                                onClick = {
                                    // اعتبارسنجی مقادیر پارت جدید
                                    val vRes = validateGoldForm(
                                        title = sourceItem.title,
                                        selectedCategory = categoryName,
                                        isCoinCategory = isCoinCategory,
                                        showGrossWeight = showGrossWeight,
                                        showCaratInput = false, // عیار در پارت جدید از کالای مبدا ثابت است
                                        weightInput = weightInput,
                                        caratInput = sourceItem.carat.toString(),
                                        profitPercentInput = profitPercentInput,
                                        taxPercentInput = taxPercentInput,
                                        quantityInput = if (isPureAbshodehOnly) "1" else quantityInput,
                                        context = context
                                    )

                                    val isAssayMissing = isPureAbshodehOnly && assayNumberInput.trim().isBlank()
                                    assayNumberError = if (isAssayMissing) "شماره انگ / آزمایشگاه الزامی است" else null

                                    quantityError = vRes.quantityError
                                    weightError = vRes.weightError
                                    profitError = vRes.profitError
                                    taxError = vRes.taxError

                                    if (!vRes.isValid || isAssayMissing) {
                                        if (vRes.isValid && isAssayMissing) {
                                            android.widget.Toast.makeText(context, "لطفاً شماره انگ / آزمایشگاه را وارد کنید.", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                        when {
                                            vRes.quantityError != null -> try { quantityFocusRequester.requestFocus() } catch (_: Exception) {}
                                            vRes.weightError != null -> try { weightFocusRequester.requestFocus() } catch (_: Exception) {}
                                            vRes.profitError != null -> try { profitFocusRequester.requestFocus() } catch (_: Exception) {}
                                            vRes.taxError != null -> try { taxFocusRequester.requestFocus() } catch (_: Exception) {}
                                            isAssayMissing -> try { assayNumberFocusRequester.requestFocus() } catch (_: Exception) {}
                                        }
                                        return@Button
                                    }

                                    // ثبت پارت جدید با بارکد مستقل و کنترل عدم تداخل بارکد و سریال‌ها
                                    val qty = if (isPureAbshodehOnly) 1 else (quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1)
                                    val wageP = if (isCoinCategory || isPureAbshodehOnly) 0.0 else PersianFormatters.parseAmount(wagePercentInput)
                                    val profP = PersianFormatters.parseAmount(profitPercentInput).let { if (it > 0) it else 7.0 }
                                    val purPrice = PersianFormatters.parseToman(purchasePriceInput)
                                    val finalBarcode = GoldBarcodeUtil.normalizeBarcodeToken(
                                        if (customBarcodeOverride.isNotBlank()) customBarcodeOverride else generatedNewBarcode
                                    )
                                    if (finalBarcode.isBlank()) {
                                        barcodeError = "کد بارکد پارت نمی‌تواند خالی باشد"
                                        android.widget.Toast.makeText(context, "لطفاً کد بارکد پارت جدید را وارد کنید.", android.widget.Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    val isPackagedSave = GoldBarcodeUtil.isPackagedSerialCategory(
                                        categoryOrGoldType = sourceItem.goldType.ifBlank { categoryName },
                                        title = sourceItem.title,
                                        barcode = finalBarcode
                                    )
                                    val conflictBarcode = GoldBarcodeUtil.findBarcodeOrSerialConflict(
                                        candidateBaseBarcode = finalBarcode,
                                        quantity = qty,
                                        isPackaged = isPackagedSave,
                                        otherBarcodes = knownBarcodes
                                    )
                                    if (conflictBarcode != null) {
                                        barcodeError = "بارکد یا سریال «$conflictBarcode» قبلاً در انبار ثبت شده است"
                                        android.widget.Toast.makeText(
                                            context,
                                            "خطا: بارکد یا سریال «$conflictBarcode» قبلاً در انبار ثبت شده است. لطفاً کد دیگری وارد کنید.",
                                            android.widget.Toast.LENGTH_LONG
                                        ).show()
                                        return@Button
                                    }
                                    barcodeError = null
                                    val finalNotes = buildString {
                                        if (selectedManufacturer.isNotBlank()) append("سازنده: $selectedManufacturer")
                                        if (purchaseWagePercentInput.isNotBlank()) {
                                            if (isNotEmpty()) append(" | ")
                                            append("اجرت خرید: ${purchaseWagePercentInput}%")
                                        }
                                        if (notesInput.isNotBlank()) {
                                            if (isNotEmpty()) append(" | ")
                                            append(notesInput)
                                        }
                                    }
                                    com.example.data.preferences.InventorySuggestionPreferences.saveSuggestions(
                                        context = context,
                                        category = categoryName,
                                        title = sourceItem.title,
                                        purchasePrice = purchasePriceInput,
                                        purchaseWage = purchaseWagePercentInput,
                                        saleWage = if (isCoinCategory || isPureAbshodehOnly) "" else wagePercentInput,
                                        profit = profitPercentInput,
                                        stoneWeight = stoneWeightInput
                                    )
                                    val parsedMeltingFee = if (isPureAbshodehOnly) PersianFormatters.parseToman(meltingFeeInput) else 0L
                                    val parsedBurnedExpense = if (isPureAbshodehOnly) PersianFormatters.parseToman(burnedExpenseInput) else 0L
                                    val finalBatchWeight = when {
                                        isBankCoin -> 0.0
                                        isIngotCategory || isParsianCoin -> parsedWeight * qty
                                        else -> parsedWeight
                                    }
                                    val finalStoneWeight = if (showStoneWeightAndAccessories) parsedStoneWeight else 0.0
                                    val parsedPurchaseWagePct = PersianFormatters.parseAmount(purchaseWagePercentInput).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                                    val parsedPurchaseTaxPct = if (isCoinCategory) {
                                        0.0
                                    } else {
                                        PersianFormatters.parseAmount(taxPercentInput).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                                    }
                                    onConfirmNewBatch(
                                        finalBatchWeight,
                                        finalStoneWeight,
                                        qty,
                                        wageP,
                                        0L,
                                        purPrice,
                                        profP,
                                        accessoriesInput.trim(),
                                        selectedLocation,
                                        finalBarcode,
                                        finalNotes,
                                        parsedMeltingFee,
                                        parsedBurnedExpense,
                                        if (isPureAbshodehOnly) assayNumberInput.trim() else "",
                                        parsedPurchaseWagePct,
                                        parsedPurchaseTaxPct
                                    )
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1.5f),
                                enabled = true,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldGlow
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "ثبت پارت جدید در انبار",
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
