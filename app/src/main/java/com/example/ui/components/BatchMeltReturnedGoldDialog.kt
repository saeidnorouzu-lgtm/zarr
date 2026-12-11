package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.GoldItemEntity
import com.example.data.model.CoinType
import com.example.data.util.MoneyMath
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import kotlin.math.abs

private val MeltFireOrange = Color(0xFFF97316)
private val MeltDangerRed = Color(0xFFEF4444)
private val MeltSkyBlue = Color(0xFF38BDF8)

internal fun isParsianCoinItem(item: GoldItemEntity): Boolean {
    return item.title.contains("پارسیان") ||
        item.goldType.contains("پارسیان") ||
        item.goldType.contains("PARSIAN", ignoreCase = true)
}

internal fun isStandardBankCoinItem(item: GoldItemEntity): Boolean {
    if (isParsianCoinItem(item)) return false
    return item.goldType.equals("COIN", ignoreCase = true) ||
        item.goldType.contains("سکه") ||
        item.title.contains("سکه") ||
        item.title.contains("امامی") ||
        item.title.contains("بهار آزادی") ||
        item.title.contains("نیم سکه") ||
        item.title.contains("ربع سکه")
}

internal fun resolveDefaultMeltCarat(item: GoldItemEntity): Int {
    return when {
        isParsianCoinItem(item) -> {
            if (item.carat in 500..999 && item.carat != 900) item.carat else 750
        }
        isStandardBankCoinItem(item) -> {
            if (item.carat in 800..999) item.carat else 900
        }
        item.carat > 0 -> item.carat
        item.goldType.equals("GOLD_24K", ignoreCase = true) || item.title.contains("۲۴") -> 999
        else -> 750
    }
}

internal fun resolveMeltGrossWeight(item: GoldItemEntity): Double {
    val qty = item.quantity.coerceAtLeast(1)
    if (isStandardBankCoinItem(item) && item.netWeight <= 0.0 && (item.weight <= 0.001 || abs(item.weight - qty.toDouble()) < 0.001)) {
        val unitWeight = (CoinType.resolve(title = item.title, carat = item.carat) ?: CoinType.EMAMI).defaultWeight
        return unitWeight * qty
    }
    return when {
        item.weight > 0.0 -> item.weight
        item.netWeight > 0.0 -> item.netWeight + item.stoneWeight.coerceAtLeast(0.0)
        else -> 0.0
    }
}

private fun caratShortDescription(carat: Int): String {
    return when (carat) {
        900 -> "۲۱.۶ عیار (سکه)"
        750 -> "۱۸ عیار"
        999, 995 -> "۲۴ عیار"
        else -> "عیار ${PersianFormatters.toPersianDigits(carat.toString())}"
    }
}

/**
 * گام ۱: دیالوگ ذوب تجمیعی اقلام مرجوعی و ارسال به کوره ذوب
 * - انتخاب هم‌زمان چند کالای مرجوعی از دسته‌بندی‌های مختلف (طلای ۷۵۰، انواع سکه ۹۰۰/۷۵۰، شمش با عیارهای مختلف) با چک‌باکس
 * - نمایش لیبل‌های وزن ناخالص، کسر وزن سنگ، عیار، تعداد، وزن خالص محاسبه‌شده، خرید گرمی، اجرت خرید و متعلقات
 * - محاسبه زنده وزن خالص ترازو، وزن خالص معادل ۷۵۰، میانگین موزون قیمت خرید و کسر هزینه‌ها پیش از ذوب
 * - ثبت یک مدل «طلای آبشده» با وضعیت «در حال ذوب» در انبار
 */
@Composable
fun BatchMeltReturnedGoldDialog(
    returnedItems: List<GoldItemEntity>,
    systemBottomInset: Dp = 0.dp,
    onDismiss: () -> Unit,
    onConfirmSendToMelt: (
        selectedItems: List<GoldItemEntity>,
        stoneWeightsByItemId: Map<Long, Double>,
        caratsByItemId: Map<Long, Int>,
        accessoriesByItemId: Map<Long, Long>,
        meltingFeeTotal: Long,
        furnaceNotes: String
    ) -> Unit
) {
    val colors = LocalAppColors.current

    val selectedIdsMap = remember(returnedItems) {
        mutableStateMapOf<Long, Boolean>().apply {
            returnedItems.forEach { put(it.id, true) }
        }
    }

    var meltingFeeInput by remember { mutableStateOf("") }
    var furnaceNotesInput by remember { mutableStateOf("") }

    val selectedItems = remember(returnedItems, selectedIdsMap.toMap()) {
        returnedItems.filter { selectedIdsMap[it.id] == true }
    }
    val allSelected = returnedItems.isNotEmpty() && selectedItems.size == returnedItems.size

    // محاسبه شاخص‌های تجمیعی انتخاب‌شده
    var totalGrossWeight = 0.0
    var totalStoneWeight = 0.0
    var totalNetWeight = 0.0
    var totalWeight750 = 0.0
    var totalRawPurchaseVal = 0L
    var totalLostWage = 0L
    var totalLostAccessories = 0L

    selectedItems.forEach { item ->
        val grossW = resolveMeltGrossWeight(item)
        val stoneW = item.stoneWeight.coerceIn(0.0, grossW)
        val scaleNetW = MoneyMath.subtractWeights(grossW, stoneW)
        val crt = resolveDefaultMeltCarat(item).coerceIn(100, 999)
        val w750 = MoneyMath.weight750EquivalentDouble(scaleNetW, crt)

        val purchaseWagePct = if (item.notes.contains("اجرت خرید:")) {
            PersianFormatters.parseAmount(
                item.notes.substringAfter("اجرت خرید:").substringBefore("%").substringBefore("|").trim()
            )
        } else 0.0
        val rawVal: Long = if (item.purchasePricePerGram > 0L) {
            if (isStandardBankCoinItem(item)) {
                MoneyMath.coinRawValueToman(item.purchasePricePerGram, item.quantity.coerceAtLeast(1))
            } else {
                MoneyMath.rawGoldValueToman(item.purchasePricePerGram, scaleNetW, crt)
            }
        } else 0L
        val wageVal: Long = if (rawVal > 0L && purchaseWagePct > 0.0) MoneyMath.percentOf(rawVal, purchaseWagePct) else 0L
        val accVal: Long = PersianFormatters.parseToman(item.accessories).coerceAtLeast(0L)

        totalGrossWeight = MoneyMath.addWeights(totalGrossWeight, grossW)
        totalStoneWeight = MoneyMath.addWeights(totalStoneWeight, stoneW)
        totalNetWeight = MoneyMath.addWeights(totalNetWeight, scaleNetW)
        totalWeight750 = MoneyMath.addWeights(totalWeight750, w750, MoneyMath.WEIGHT_750_SCALE)
        totalRawPurchaseVal += rawVal
        totalLostWage += wageVal
        totalLostAccessories += accVal
    }

    val parsedMeltingFee = PersianFormatters.parseToman(meltingFeeInput).coerceAtLeast(0L)
    val weightedAvgRawPerGram = MoneyMath.averagePricePerGram(totalRawPurchaseVal, totalWeight750)
    val grossPreMeltGoldValue = totalRawPurchaseVal
    val totalCostBasisPreview = (grossPreMeltGoldValue + totalLostAccessories + totalLostWage + parsedMeltingFee).coerceAtLeast(0L)
    val weightedAvgEffectivePerGram = MoneyMath.averagePricePerGram(totalCostBasisPreview, totalWeight750)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(
                        start = 10.dp,
                        end = 10.dp,
                        top = 12.dp,
                        bottom = maxOf(systemBottomInset + 38.dp, 84.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .imePadding(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                    border = BorderStroke(1.2.dp, MeltFireOrange.copy(alpha = 0.65f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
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
                                        .background(MeltFireOrange.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocalFireDepartment,
                                        contentDescription = null,
                                        tint = MeltFireOrange,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "ذوب تجمیعی اقلام مرجوعی",
                                        color = colors.textPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "انتخاب اقلام مرجوعی و ارسال به بوته (وضعیت در حال ذوب)",
                                        color = MeltFireOrange,
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // نوار انتخاب همه + شمارنده
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.cardElevated)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "اقلام مرجوعی قابل ذوب: ${PersianFormatters.toPersianDigits(selectedItems.size.toString())} از ${PersianFormatters.toPersianDigits(returnedItems.size.toString())} قلم انتخاب شده",
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedButton(
                                onClick = {
                                    val targetState = !allSelected
                                    returnedItems.forEach { selectedIdsMap[it.id] = targetState }
                                },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.6f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(
                                    text = if (allSelected) "لغو همه" else "انتخاب همه",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GoldPrimary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // بدنه قابل اسکرول: لیست قطعات مرجوعی + هزینه ذوب + کارت خلاصه مالی
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (returnedItems.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "هیچ کالای مرجوعی در انبار برای ذوب وجود ندارد.",
                                        color = colors.textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            } else {
                                returnedItems.forEach { item ->
                                    val isChecked = selectedIdsMap[item.id] == true
                                    val qty = item.quantity.coerceAtLeast(1)
                                    val grossW = resolveMeltGrossWeight(item)
                                    val stoneW = item.stoneWeight.coerceIn(0.0, grossW)
                                    val scaleNetW = MoneyMath.subtractWeights(grossW, stoneW)
                                    val crt = resolveDefaultMeltCarat(item).coerceIn(100, 999)
                                    val w750 = MoneyMath.weight750EquivalentDouble(scaleNetW, crt)

                                    val purchaseWagePct = if (item.notes.contains("اجرت خرید:")) {
                                        PersianFormatters.parseAmount(
                                            item.notes.substringAfter("اجرت خرید:").substringBefore("%").substringBefore("|").trim()
                                        )
                                    } else 0.0
                                    val rawVal: Long = if (item.purchasePricePerGram > 0L) {
                                        if (isStandardBankCoinItem(item)) {
                                            MoneyMath.coinRawValueToman(item.purchasePricePerGram, qty)
                                        } else {
                                            MoneyMath.rawGoldValueToman(item.purchasePricePerGram, scaleNetW, crt)
                                        }
                                    } else 0L
                                    val wageVal: Long = if (rawVal > 0L && purchaseWagePct > 0.0) MoneyMath.percentOf(rawVal, purchaseWagePct) else 0L
                                    val accVal: Long = PersianFormatters.parseToman(item.accessories).coerceAtLeast(0L)
                                    val isCoinBank = isStandardBankCoinItem(item)

                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedIdsMap[item.id] = !isChecked },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isChecked) {
                                                if (colors.isDark) Color(0xFF281A0E) else Color(0xFFFFF7ED)
                                            } else {
                                                colors.cardElevated
                                            }
                                        ),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isChecked) MeltFireOrange.copy(alpha = 0.7f) else colors.cardBorder
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Checkbox(
                                                        checked = isChecked,
                                                        onCheckedChange = { selectedIdsMap[item.id] = it },
                                                        colors = CheckboxDefaults.colors(
                                                            checkedColor = MeltFireOrange,
                                                            checkmarkColor = Color.White,
                                                            uncheckedColor = colors.textSecondary
                                                        )
                                                    )
                                                    Column {
                                                        Text(
                                                            text = item.title,
                                                            color = colors.textPrimary,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "بارکد: ${item.barcode} • ${caratShortDescription(crt)}",
                                                            color = GoldPrimary,
                                                            fontSize = 10.5.sp
                                                        )
                                                    }
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = GoldPrimary.copy(alpha = 0.14f),
                                                    border = BorderStroke(0.8.dp, GoldPrimary.copy(alpha = 0.45f))
                                                ) {
                                                    Text(
                                                        text = "تعداد: ${PersianFormatters.toPersianDigits(qty.toString())} عدد",
                                                        color = GoldPrimary,
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }

                                            // سطر لیبل‌های وزن و عیار + وزن خالص محاسبه‌شده
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(colors.cardBackground.copy(alpha = 0.78f))
                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = "ناخالص: ${PersianFormatters.formatWeight(grossW)} گرم",
                                                        fontSize = 10.sp,
                                                        color = colors.textPrimary,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = "کسر وزن سنگ: ${PersianFormatters.formatWeight(stoneW)} گرم",
                                                        fontSize = 10.sp,
                                                        color = if (stoneW > 0) MeltDangerRed else colors.textSecondary,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = "عیار: ${PersianFormatters.toPersianDigits(crt.toString())}",
                                                        fontSize = 10.sp,
                                                        color = GoldPrimary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "وزن خالص محاسبه‌شده: ${PersianFormatters.formatWeight(scaleNetW)} گرم",
                                                        fontSize = 10.5.sp,
                                                        color = EmeraldGlow,
                                                        fontWeight = FontWeight.Black
                                                    )
                                                    Text(
                                                        text = "معادل ۷۵۰: ${PersianFormatters.formatWeight(w750)} گرم",
                                                        fontSize = 10.sp,
                                                        color = GoldPrimary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }

                                                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.45f))

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = if (isCoinBank) {
                                                            "خرید هر قطعه: ${if (item.purchasePricePerGram > 0) PersianFormatters.formatCurrency(item.purchasePricePerGram) + " ت" else "—"}"
                                                        } else {
                                                            "خرید گرمی: ${if (item.purchasePricePerGram > 0) PersianFormatters.formatCurrency(item.purchasePricePerGram) + " ت" else "—"}"
                                                        },
                                                        fontSize = 10.sp,
                                                        color = MeltSkyBlue,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = "اجرت خرید: ${PersianFormatters.formatPercent(purchaseWagePct)}",
                                                        fontSize = 10.sp,
                                                        color = colors.textSecondary,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = "متعلقات: ${if (accVal > 0) PersianFormatters.formatCurrency(accVal) + " ت" else "۰ ت"}",
                                                        fontSize = 10.sp,
                                                        color = if (accVal > 0) MeltFireOrange else colors.textMuted,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }

                                            if (wageVal > 0) {
                                                Text(
                                                    text = "اجرت خرید سوخت‌شده این قطعه: ${PersianFormatters.formatCurrency(wageVal)} تومان",
                                                    fontSize = 9.5.sp,
                                                    color = colors.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // فیلد هزینه ذوب و یادداشت کوره
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GoldInputField(
                                    label = "هزینه ذوب / ری‌گیری کوره (تومان)",
                                    value = meltingFeeInput,
                                    onValueChange = { raw ->
                                        meltingFeeInput = PersianFormatters.normalizeToEnglishDigits(raw).filter { it in '0'..'9' }
                                    },
                                    trailingIcon = Icons.Default.LocalFireDepartment,
                                    iconTint = MeltFireOrange,
                                    keyboardType = KeyboardType.Number,
                                    modifier = Modifier.weight(1.1f)
                                )
                                GoldInputField(
                                    label = "نام کوره / یادداشت (اختیاری)",
                                    value = furnaceNotesInput,
                                    onValueChange = { furnaceNotesInput = it },
                                    trailingIcon = Icons.Default.Info,
                                    iconTint = GoldPrimary,
                                    keyboardType = KeyboardType.Text,
                                    visualTransformation = VisualTransformation.None,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // کارت جمع‌بندی تراز خلاصه پیش از ذوب و افت ارزش
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = if (colors.isDark) Color(0xFF172230) else Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.5f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = "تراز خلاصه پیش از ذوب (اقلام انتخابی)",
                                        color = GoldPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))

                                    MeltSummaryRow(
                                        label = "مجموع وزن ناخالص",
                                        value = "${PersianFormatters.formatWeight(totalGrossWeight)} گرم",
                                        valueColor = colors.textPrimary
                                    )
                                    MeltSummaryRow(
                                        label = "مجموع کسر وزن سنگ",
                                        value = "- ${PersianFormatters.formatWeight(totalStoneWeight)} گرم",
                                        valueColor = if (totalStoneWeight > 0) MeltDangerRed else colors.textSecondary
                                    )
                                    MeltSummaryRow(
                                        label = "مجموع وزن خالص ترازو",
                                        value = "${PersianFormatters.formatWeight(totalNetWeight)} گرم",
                                        valueColor = colors.textPrimary,
                                        isBold = true
                                    )
                                    MeltSummaryRow(
                                        label = "مجموع وزن خالص (معادل عیار ۷۵۰)",
                                        value = "${PersianFormatters.formatWeight(totalWeight750)} گرم ۷۵۰",
                                        valueColor = EmeraldGlow,
                                        isBold = true
                                    )
                                    MeltSummaryRow(
                                        label = "میانگین موزون قیمت خرید گرمی",
                                        value = "${PersianFormatters.formatCurrency(weightedAvgRawPerGram)} تومان",
                                        valueColor = MeltSkyBlue,
                                        isBold = true
                                    )
                                    MeltSummaryRow(
                                        label = "ارزش پایه طلا (وزن ۷۵۰ × میانگین خرید)",
                                        value = "${PersianFormatters.formatCurrency(grossPreMeltGoldValue)} تومان",
                                        valueColor = colors.textPrimary
                                    )
                                    MeltSummaryRow(
                                        label = "• هزینه اجرت خرید سوخت‌شده",
                                        value = "+ ${PersianFormatters.formatCurrency(totalLostWage)} تومان",
                                        valueColor = if (totalLostWage > 0) MeltDangerRed else colors.textSecondary
                                    )
                                    MeltSummaryRow(
                                        label = "• هزینه متعلقات سوخت‌شده",
                                        value = "+ ${PersianFormatters.formatCurrency(totalLostAccessories)} تومان",
                                        valueColor = if (totalLostAccessories > 0) MeltDangerRed else colors.textSecondary
                                    )
                                    MeltSummaryRow(
                                        label = "• هزینه ذوب و آزمایشگاه کوره",
                                        value = "+ ${PersianFormatters.formatCurrency(parsedMeltingFee)} تومان",
                                        valueColor = if (parsedMeltingFee > 0) MeltFireOrange else colors.textSecondary
                                    )

                                    HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                                    MeltSummaryRow(
                                        label = "جمع کل بهای تمام‌شده",
                                        value = "${PersianFormatters.formatCurrency(totalCostBasisPreview)} تومان",
                                        valueColor = GoldPrimary,
                                        isBold = true
                                    )
                                    MeltSummaryRow(
                                        label = "میانگین تمام‌شده هر گرم ۷۵۰ هنگام ورود به ذوب",
                                        value = "${PersianFormatters.formatCurrency(weightedAvgEffectivePerGram)} تومان",
                                        valueColor = GoldPrimary,
                                        isBold = true
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("انصراف", color = colors.textSecondary, fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    val stoneMap = selectedItems.associate { item ->
                                        val grossW = resolveMeltGrossWeight(item)
                                        val sW = item.stoneWeight.coerceIn(0.0, grossW)
                                        item.id to sW
                                    }
                                    val caratMap = selectedItems.associate { item ->
                                        val crt = resolveDefaultMeltCarat(item).coerceIn(100, 999)
                                        item.id to crt
                                    }
                                    val accMap = selectedItems.associate { item ->
                                        item.id to PersianFormatters.parseToman(item.accessories).coerceAtLeast(0L)
                                    }
                                    onConfirmSendToMelt(
                                        selectedItems,
                                        stoneMap,
                                        caratMap,
                                        accMap,
                                        parsedMeltingFee,
                                        furnaceNotesInput
                                    )
                                    onDismiss()
                                },
                                enabled = selectedItems.isNotEmpty() && totalWeight750 > 0.0,
                                colors = ButtonDefaults.buttonColors(containerColor = MeltFireOrange),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1.7f)
                            ) {
                                Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "ارسال به ذوب",
                                    color = Color.White,
                                    fontSize = 12.sp,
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

@Composable
private fun MeltSummaryRow(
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
            color = if (isBold) colors.textPrimary else colors.textSecondary,
            fontSize = if (isBold) 11.sp else 10.5.sp,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = if (isBold) 11.5.sp else 10.5.sp,
            fontWeight = if (isBold) FontWeight.Black else FontWeight.SemiBold
        )
    }
}
