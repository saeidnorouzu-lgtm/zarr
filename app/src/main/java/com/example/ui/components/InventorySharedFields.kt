package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors

val SharedModernBlueBorder = Color(0xFF8AB4F8)

/**
 * تکست‌باکس استاندارد و هماهنگ انبار طلا با ویژگی انتخاب خودکار متن هنگام فوکوس (Select-All on focus)
 */
@Composable
fun SelectAllInventoryTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    singleLine: Boolean = true,
    readOnly: Boolean = false,
    textStyle: androidx.compose.ui.text.TextStyle? = null
) {
    val colors = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }
    var tfValue by remember(value) {
        mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
    }

    LaunchedEffect(value) {
        if (tfValue.text != value) {
            tfValue = TextFieldValue(text = value, selection = TextRange(value.length))
        }
    }

    LaunchedEffect(isFocused) {
        if (isFocused && tfValue.text.isNotEmpty()) {
            kotlinx.coroutines.delay(60L)
            tfValue = tfValue.copy(selection = TextRange(0, tfValue.text.length))
        }
    }

    OutlinedTextField(
        value = tfValue,
        onValueChange = { newTfValue ->
            tfValue = newTfValue
            if (newTfValue.text != value) {
                onValueChange(newTfValue.text)
            }
        },
        label = { Text(label, fontSize = 11.5.sp) },
        placeholder = placeholder?.let {
            { Text(it, fontSize = 11.5.sp, color = colors.textSecondary) }
        },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        keyboardOptions = keyboardOptions,
        singleLine = singleLine,
        readOnly = readOnly,
        textStyle = textStyle ?: androidx.compose.ui.text.TextStyle(
            color = colors.textPrimary,
            fontSize = 13.5.sp
        ),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = if (colors.isDark && colors.isGlass) colors.inputBackground else if (colors.isDark) Color(0xFF132230) else Color(0xFFF8F5EE),
            unfocusedContainerColor = if (colors.isDark && colors.isGlass) colors.inputBackground else if (colors.isDark) Color(0xFF132230) else Color(0xFFF8F5EE),
            focusedBorderColor = GoldPrimary.copy(alpha = 0.85f),
            unfocusedBorderColor = if (colors.isDark && colors.isGlass) colors.inputBorder else SharedModernBlueBorder.copy(alpha = 0.40f),
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary,
            focusedLabelColor = GoldPrimary,
            unfocusedLabelColor = colors.textSecondary
        ),
        modifier = modifier.onFocusChanged { focusState ->
            isFocused = focusState.isFocused
        }
    )
}

/**
 * فیلد اختصاصی تعداد با دکمه‌های استپر افزایش و کاهش (+ و -) جهت استفاده در فرم‌های انبار
 */
@Composable
fun InventoryQuantityField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "تعداد",
    minQuantity: Int = 1,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val currentQty = PersianFormatters.normalizeToEnglishDigits(value).toIntOrNull() ?: minQuantity

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        SelectAllInventoryTextField(
            value = value,
            onValueChange = {
                onValueChange(PersianFormatters.normalizeToEnglishDigits(it).filter { ch -> ch.isDigit() })
            },
            label = label,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            ),
            // در RTL: leadingIcon در سمت راست -> دکمه + (افزایش)
            leadingIcon = {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = false, radius = 16.dp, color = GoldPrimary.copy(alpha = 0.3f))
                        ) {
                            val newQty = currentQty + 1
                            onValueChange(newQty.toString())
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "افزایش تعداد",
                        tint = GoldPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            },
            // trailingIcon در سمت چپ -> دکمه - (کاهش)
            trailingIcon = {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = false, radius = 16.dp, color = colors.textPrimary.copy(alpha = 0.2f))
                        ) {
                            val newQty = (currentQty - 1).coerceAtLeast(minQuantity)
                            onValueChange(newQty.toString())
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "کاهش تعداد",
                        tint = if (colors.isDark) Color(0xFFE2E8F0) else Color(0xFF334155),
                        modifier = Modifier.size(17.dp)
                    )
                }
            },
            modifier = modifier
        )
    }
}

/**
 * بنر نمایش زنده و برجسته وزن خالص محاسبه‌شده با تم سبز زمردی انبار طلا
 */
@Composable
fun CalculatedNetWeightBanner(
    calculatedNetWeight: Double,
    formulaSubtitle: String? = null,
    convertedWeight750: Double? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(EmeraldGlow.copy(alpha = 0.1f))
            .border(1.2.dp, EmeraldGlow.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("وزن خالص محاسبه شده:", color = colors.textSecondary, fontSize = 11.5.sp)
                if (!formulaSubtitle.isNullOrBlank() && (convertedWeight750 == null || convertedWeight750 <= 0)) {
                    Text(
                        text = "($formulaSubtitle)",
                        color = colors.textMuted,
                        fontSize = 10.5.sp
                    )
                }
            }
            if (convertedWeight750 != null && convertedWeight750 > 0) {
                Text(
                    text = "وزن تبدیل‌شده به عیار ۷۵۰: ${PersianFormatters.formatWeight(convertedWeight750)} گرم",
                    color = GoldPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            text = "${PersianFormatters.formatWeight(calculatedNetWeight)} گرم",
            color = EmeraldGlow,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * اسپینر بازشونده انتخاب سازنده یا برند طلا با ظاهر یکپارچه و مدرن
 */
@Composable
fun ManufacturerSelectSpinner(
    selectedManufacturer: String,
    onManufacturerSelected: (String) -> Unit,
    manufacturers: List<String>,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    var expandedDropdown by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "سازنده طلا / برند:",
            color = colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (colors.isDark && colors.isGlass) colors.inputBackground else if (colors.isDark) Color(0xFF132230) else Color(0xFFF8F5EE))
                    .border(
                        width = 1.dp,
                        color = if (expandedDropdown) GoldPrimary.copy(alpha = 0.85f) else if (colors.isDark && colors.isGlass) colors.inputBorder else SharedModernBlueBorder.copy(alpha = 0.40f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { expandedDropdown = !expandedDropdown }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Storefront,
                        contentDescription = null,
                        tint = if (selectedManufacturer.isNotBlank()) GoldPrimary else colors.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = selectedManufacturer.ifBlank { "انتخاب سازنده طلا..." },
                        color = if (selectedManufacturer.isNotBlank()) colors.textPrimary else colors.textSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = if (selectedManufacturer.isNotBlank()) FontWeight.Bold else FontWeight.Normal
                    )
                }

                Icon(
                    imageVector = if (expandedDropdown) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                    contentDescription = "باز کردن منوی سازندگان",
                    tint = GoldPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }

            DropdownMenu(
                expanded = expandedDropdown,
                onDismissRequest = { expandedDropdown = false },
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .background(colors.cardElevated)
            ) {
                DropdownMenuItem(
                    text = { Text("--- بدون مشخص کردن سازنده ---", fontSize = 12.sp, color = colors.textSecondary) },
                    onClick = {
                        onManufacturerSelected("")
                        expandedDropdown = false
                    }
                )
                manufacturers.forEach { mfg ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = mfg,
                                fontSize = 12.5.sp,
                                color = if (selectedManufacturer == mfg) GoldPrimary else colors.textPrimary,
                                fontWeight = if (selectedManufacturer == mfg) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            onManufacturerSelected(mfg)
                            expandedDropdown = false
                        }
                    )
                }
            }
        }
    }
}

/**
 * کارت هوشمند محاسبه بلادرنگ دوکاناله (بهای تمام‌شده خرید vs قیمت برآوردی فروش ویترین)
 */
@Composable
fun DualCalculationSummaryCard(
    netWeight: Double,
    purchasePricePerGram: Long,
    purchaseWagePercent: Double,
    saleWagePercent: Double,
    profitPercent: Double,
    taxPercent: Double,
    accessoriesAmount: Long,
    quantity: Int = 1,
    rateGoldPerGram: Long = 0L,
    isCoinCategory: Boolean = false,
    isParsianCoin: Boolean = false,
    isAbshodeh: Boolean = false,
    carat: Int = 750,
    convertedWeight750: Double? = null,
    meltingFee: Long = 0L,
    burnedExpense: Long = 0L,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current

    val effectiveRatePerGram = if (rateGoldPerGram > 0L) rateGoldPerGram else purchasePricePerGram
    val qty = quantity.coerceAtLeast(1)

    // تفکیک روش محاسبه:
    // ۱. برای دسته‌بندی سکه بانکی (غیر پارسیان): به جای وزن از «تعداد» استفاده می‌شود.
    // ۲. برای طلای آبشده / شمش / سکه‌های پارسیان و بانکی: تعداد در ضرب محاسباتی شرکت می‌کند.
    // ۳. برای کلیه دسته‌بندی‌های زیورآلات و مصنوعات طلا: وزن واردشده وزن کل قطعه/پارت است و تعداد فقط جنبه انبارداری دارد نه محاسبه قیمتی.
    val isBankCoin = isCoinCategory && !isParsianCoin
    val isCoinOrAbshodeh = isCoinCategory || isAbshodeh
    val calcQty = if (isCoinOrAbshodeh) qty else 1

    val effectiveUnitWeightBd = if (isAbshodeh) {
        if (convertedWeight750 != null && convertedWeight750 > 0.0) {
            com.example.data.util.MoneyMath.bdStrict(convertedWeight750, "وزن معادل ۷۵۰")
        } else if (carat > 0) {
            com.example.data.util.MoneyMath.weight750Equivalent(netWeight, carat)
        } else {
            com.example.data.util.MoneyMath.bdStrict(netWeight, "وزن خالص")
        }
    } else {
        com.example.data.util.MoneyMath.bdStrict(netWeight, "وزن خالص")
    }

    val qtyBd = java.math.BigDecimal.valueOf(qty.toLong())
    val calcQtyBd = java.math.BigDecimal.valueOf(calcQty.toLong())
    val totalWeightBd = if (isBankCoin) java.math.BigDecimal.ZERO else effectiveUnitWeightBd.multiply(calcQtyBd)
    val totalWeight = totalWeightBd.toDouble()

    val hundred = java.math.BigDecimal.valueOf(100L)
    val purchasePriceBd = java.math.BigDecimal.valueOf(purchasePricePerGram)
    val effectiveRateBd = java.math.BigDecimal.valueOf(effectiveRatePerGram)
    val accessoriesBd = java.math.BigDecimal.valueOf(accessoriesAmount)
    val purchaseWageFrac = com.example.data.util.MoneyMath.bdStrict(purchaseWagePercent, "درصد اجرت خرید")
        .divide(hundred, 10, java.math.RoundingMode.HALF_UP)
    val saleWageFrac = com.example.data.util.MoneyMath.bdStrict(saleWagePercent, "درصد اجرت فروش")
        .divide(hundred, 10, java.math.RoundingMode.HALF_UP)
    val profitFrac = com.example.data.util.MoneyMath.bdStrict(profitPercent, "درصد سود")
        .divide(hundred, 10, java.math.RoundingMode.HALF_UP)
    val taxFrac = com.example.data.util.MoneyMath.bdStrict(taxPercent, "درصد مالیات")
        .divide(hundred, 10, java.math.RoundingMode.HALF_UP)

    // ۱. بهای تمام شده خرید از بنکدار/تولیدکننده (افزودن اجرت ساخت خرید، متعلقات و هزینه‌های ذوب/سوخت‌شده به ارزش پایه)
    val purchaseWageTotalBd = if (isBankCoin) {
        purchasePriceBd.multiply(purchaseWageFrac).multiply(qtyBd)
    } else {
        totalWeightBd.multiply(purchasePriceBd.multiply(purchaseWageFrac))
    }
    val purchaseWageTotal = com.example.data.util.MoneyMath.toToman(purchaseWageTotalBd)
    val rawBasePurchaseCostBd = if (isBankCoin) {
        val purchaseTaxPerPiece = purchasePriceBd.multiply(purchaseWageFrac).multiply(taxFrac)
        purchasePriceBd.multiply(qtyBd)
            .add(purchaseTaxPerPiece.multiply(qtyBd))
            .add(accessoriesBd.multiply(qtyBd))
    } else {
        val purchaseGoldTotal = totalWeightBd.multiply(purchasePriceBd)
        val purchaseTaxTotal = purchaseWageTotalBd.multiply(taxFrac)
        purchaseGoldTotal.add(accessoriesBd.multiply(calcQtyBd)).add(purchaseTaxTotal)
    }
    val abshodehExpenses = if (isAbshodeh) (meltingFee + burnedExpense) else 0L
    val totalBatchPurchaseCost = if (rawBasePurchaseCostBd > java.math.BigDecimal.ZERO) {
        (com.example.data.util.MoneyMath.toToman(rawBasePurchaseCostBd.add(purchaseWageTotalBd)) + abshodehExpenses).coerceAtLeast(0L)
    } else 0L

    // ۲. قیمت برآوردی فروش به مشتری (ویترین)
    val totalBatchSalePriceBd = if (isBankCoin) {
        val saleWageAmountPerPiece = effectiveRateBd.multiply(saleWageFrac)
        val subtotalPerPiece = purchasePriceBd.add(saleWageAmountPerPiece)
        val profitPerPiece = subtotalPerPiece.multiply(profitFrac)
        val taxPerPiece = saleWageAmountPerPiece.add(profitPerPiece).multiply(taxFrac)
        subtotalPerPiece.add(profitPerPiece).add(taxPerPiece).multiply(qtyBd)
            .add(accessoriesBd.multiply(qtyBd))
    } else if (isAbshodeh && saleWagePercent == 0.0) {
        val rawGoldSaleValue = totalWeightBd.multiply(effectiveRateBd)
        val profitValue = rawGoldSaleValue.multiply(profitFrac)
        val taxSaleValue = profitValue.multiply(taxFrac)
        rawGoldSaleValue.add(profitValue).add(accessoriesBd.multiply(calcQtyBd)).add(taxSaleValue)
    } else {
        val saleWageAmountPerGram = effectiveRateBd.multiply(saleWageFrac)
        val rawGoldSaleValue = totalWeightBd.multiply(effectiveRateBd)
        val wageSaleValue = totalWeightBd.multiply(saleWageAmountPerGram)
        val subtotalBeforeProfit = rawGoldSaleValue.add(wageSaleValue)
        val profitValue = subtotalBeforeProfit.multiply(profitFrac)
        val taxSaleValue = wageSaleValue.add(profitValue).multiply(taxFrac)
        subtotalBeforeProfit.add(profitValue).add(accessoriesBd.multiply(calcQtyBd)).add(taxSaleValue)
    }
    val totalBatchSalePrice = com.example.data.util.MoneyMath.toToman(totalBatchSalePriceBd)

    // ۳. سود ریالی پیش‌بینی‌شده (ارزش برآوردی فروش - بهای تمام‌شده خرید)
    val estimatedGrossProfit = totalBatchSalePrice - totalBatchPurchaseCost

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
        border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        imageVector = Icons.Default.Calculate,
                        contentDescription = null,
                        tint = GoldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("خلاصه برآورد مالکیتی و فروش طلا", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                }
                if (isAbshodeh && carat > 0 && carat != 750) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(GoldPrimary.copy(alpha = 0.15f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("مبنا: عیار ۷۵۰ (${PersianFormatters.formatWeight(totalWeight)}g)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldPrimary)
                    }
                } else if (qty > 1) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(GoldPrimary.copy(alpha = 0.15f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("مجموع $qty عدد", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = GoldPrimary)
                    }
                }
            }

            // ریز هزینه‌های اضافه‌شونده به بهای تمام‌شده (بالاتر از بهای تمام‌شده خرید)
            val showPurchaseWageRow = purchaseWagePercent > 0.0
            val showAbshodehCostRows = isAbshodeh && (meltingFee > 0L || burnedExpense > 0L)
            if (showPurchaseWageRow || showAbshodehCostRows) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFF97316).copy(alpha = 0.08f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (showPurchaseWageRow) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "هزینه اجرت ساخت خرید (${PersianFormatters.formatPercent(purchaseWagePercent)}):",
                                fontSize = 10.5.sp,
                                color = colors.textSecondary
                            )
                            Text(
                                text = if (purchaseWageTotal > 0L) "${PersianFormatters.formatCurrency(purchaseWageTotal)} تومان" else PersianFormatters.formatPercent(purchaseWagePercent),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF38BDF8)
                            )
                        }
                    }
                    if (showAbshodehCostRows && meltingFee > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("هزینه ذوب و ری‌گیری:", fontSize = 10.5.sp, color = colors.textSecondary)
                            Text(
                                text = "${PersianFormatters.formatCurrency(meltingFee)} تومان",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF97316)
                            )
                        }
                    }
                    if (showAbshodehCostRows && burnedExpense > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("هزینه سوخت‌شده:", fontSize = 10.5.sp, color = colors.textSecondary)
                            Text(
                                text = "${PersianFormatters.formatCurrency(burnedExpense)} تومان",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFEF4444)
                            )
                        }
                    }
                }
            }

            // سطر ۱: بهای تمام‌شده خرید (خالص بهای تمام‌شده پس از اعمال هزینه‌ها)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (colors.isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("بهای تمام‌شده خرید (سازنده):", fontSize = 11.sp, color = colors.textPrimary, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "${PersianFormatters.formatCurrency(totalBatchPurchaseCost)} تومان",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF38BDF8)
                )
            }

            // سطر ۲: قیمت فروش ویترین
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(EmeraldGlow.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ارزش برآوردی فروش (ویترین):", fontSize = 11.sp, color = colors.textSecondary)
                Text(
                    text = "${PersianFormatters.formatCurrency(totalBatchSalePrice)} تومان",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldGlow
                )
            }

            // سطر ۳: سود ریالی پیش‌بینی‌شده
            if (totalBatchPurchaseCost > 0L && totalBatchSalePrice > 0L) {
                val isProfitPositive = estimatedGrossProfit >= 0L
                val profitText = if (isProfitPositive) {
                    "${PersianFormatters.formatCurrency(estimatedGrossProfit)} تومان"
                } else {
                    "- ${PersianFormatters.formatCurrency(-estimatedGrossProfit)} تومان"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            Icons.Default.TrendingUp,
                            contentDescription = null,
                            tint = if (isProfitPositive) GoldPrimary else Color(0xFFEF4444),
                            modifier = Modifier.size(15.dp)
                        )
                        Text("حاشیه سود ریالی برآوردی:", fontSize = 11.sp, color = colors.textSecondary)
                    }
                    Text(
                        text = profitText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isProfitPositive) GoldPrimary else Color(0xFFEF4444)
                    )
                }
            }
        }
    }
}

/**
 * مدل داده وزن‌های استاندارد سکه پارسیان
 */
data class ParsianWeightOption(
    val label: String,
    val weightGrams: Double,
    val isBold: Boolean = false
) {
    companion object {
        val ALL_OPTIONS = listOf(
            ParsianWeightOption("۵۰ سوت (۰.۰۵۰ گرم)", 0.05),
            ParsianWeightOption("۱۰۰ سوت (۰.۱۰۰ گرم)", 0.10),
            ParsianWeightOption("۱۵۰ سوت (۰.۱۵۰ گرم)", 0.15),
            ParsianWeightOption("۲۰۰ سوت (۰.۲۰۰ گرم)", 0.20),
            ParsianWeightOption("۲۵۰ سوت (۰.۲۵۰ گرم)", 0.25),
            ParsianWeightOption("۳۰۰ سوت (۰.۳۰۰ گرم)", 0.30),
            ParsianWeightOption("۳۵۰ سوت (۰.۳۵۰ گرم)", 0.35),
            ParsianWeightOption("۴۰۰ سوت (۰.۴۰۰ گرم)", 0.40),
            ParsianWeightOption("۴۵۰ سوت (۰.۴۵۰ گرم)", 0.45),
            ParsianWeightOption("۵۰۰ سوت (۰.۵۰۰ گرم)", 0.50, isBold = true),
            ParsianWeightOption("۵۵۰ سوت (۰.۵۵۰ گرم)", 0.55),
            ParsianWeightOption("۶۰۰ سوت (۰.۶۰۰ گرم)", 0.60),
            ParsianWeightOption("۶۵۰ سوت (۰.۶۵۰ گرم)", 0.65),
            ParsianWeightOption("۷۰۰ سوت (۰.۷۰۰ گرم)", 0.70),
            ParsianWeightOption("۷۵۰ سوت (۰.۷۵۰ گرم)", 0.75),
            ParsianWeightOption("۸۰۰ سوت (۰.۸۰۰ گرم)", 0.80),
            ParsianWeightOption("۸۵۰ سوت (۰.۸۵۰ گرم)", 0.85),
            ParsianWeightOption("۹۰۰ سوت (۰.۹۰۰ گرم)", 0.90),
            ParsianWeightOption("۹۵۰ سوت (۰.۹۵۰ گرم)", 0.95),
            ParsianWeightOption("۱ گرم (۱۰۰۰ سوت)", 1.00, isBold = true),
            ParsianWeightOption("۱.۱ گرم (۱.۱۰۰ گرم)", 1.10),
            ParsianWeightOption("۱.۲ گرم (۱.۲۰۰ گرم)", 1.20),
            ParsianWeightOption("۱.۳ گرم (۱.۳۰۰ گرم)", 1.30),
            ParsianWeightOption("۱.۴ گرم (۱.۴۰۰ گرم)", 1.40),
            ParsianWeightOption("۱.۵ گرم (۱.۵۰۰ گرم)", 1.50),
            ParsianWeightOption("۱.۶ گرم (۱.۶۰۰ گرم)", 1.60),
            ParsianWeightOption("۱.۷ گرم (۱.۷۰۰ گرم)", 1.70),
            ParsianWeightOption("۱.۸ گرم (۱.۸۰۰ گرم)", 1.80),
            ParsianWeightOption("۱.۹ گرم (۱.۹۰۰ گرم)", 1.90),
            ParsianWeightOption("۲ گرم (۲۰۰۰ سوت)", 2.00, isBold = true)
        )
    }
}

/**
 * منوی کشویی (Spinner) انتخاب وزن بسته‌های آماده سکه پارسیان
 * با طراحی یکپارچه و لیبل شناور دقیقاً روی خط کادر بالا مشابه تکست‌باکس‌ها
 */
@Composable
fun ParsianWeightSpinner(
    selectedWeightInput: String,
    onWeightSelected: (String) -> Unit,
    isError: Boolean = false,
    errorMessage: String? = null,
    readOnly: Boolean = false,
    onReadOnlyClick: (() -> Unit)? = null,
    hideLabelBackground: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    var expanded by remember { mutableStateOf(false) }
    var labelWidthPx by remember { mutableIntStateOf(0) }

    val currentWeightDouble = selectedWeightInput.toDoubleOrNull() ?: 0.0
    val matchedOption = ParsianWeightOption.ALL_OPTIONS.find {
        kotlin.math.abs(it.weightGrams - currentWeightDouble) < 0.001
    }
    val displayText = matchedOption?.label ?: if (selectedWeightInput.isNotBlank()) "$selectedWeightInput گرم" else "انتخاب وزن پارسیان..."

    val labelBg = if (hideLabelBackground) {
        Color.Transparent
    } else if (colors.isGlass) {
        if (colors.isDark) Color(0xFF141619) else Color(0xFFF1F5F9)
    } else {
        if (colors.isDark) Color(0xFF0F1D28) else Color(0xFFFAF8F2)
    }

    val fieldShape = remember { RoundedCornerShape(11.dp) }
    val resolvedBorderColor = if (isError) {
        Color(0xFFEF4444)
    } else if (expanded) {
        if (colors.isDark) GoldLight else GoldPrimary
    } else if (colors.isHomeGlassLuxury || (colors.isDark && colors.isGlass)) {
        colors.inputBorder
    } else if (colors.isGlass) {
        colors.cardBorder.copy(alpha = 0.50f)
    } else {
        colors.inputBorder
    }
    val resolvedBorderWidth = if (expanded || isError) 1.5.dp else 1.dp

    Column(modifier = modifier) {
        Box(
            modifier = Modifier.fillMaxWidth()
        ) {
            // ۱. کادر اصلی فیلد با ارتفاع ۴۲ دی‌پی و بوردر یکپارچه
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 7.dp)
                    .height(42.dp)
                    .then(
                        if (hideLabelBackground) {
                            Modifier
                                .notchedFieldBorder(
                                    backgroundColor = colors.inputBackground,
                                    borderColor = resolvedBorderColor,
                                    borderWidth = resolvedBorderWidth,
                                    cornerRadius = 11.dp,
                                    labelWidthPx = labelWidthPx,
                                    startMargin = 12.dp,
                                    showNotch = true
                                )
                                .clip(fieldShape)
                        } else {
                            Modifier
                                .clip(fieldShape)
                                .background(colors.inputBackground)
                                .border(
                                    width = resolvedBorderWidth,
                                    color = resolvedBorderColor,
                                    shape = fieldShape
                                )
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (readOnly) {
                            onReadOnlyClick?.invoke()
                        } else {
                            expanded = !expanded
                        }
                    }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = displayText,
                        color = if (matchedOption != null || selectedWeightInput.isNotBlank()) {
                            if (colors.isGlass) (if (colors.isDark) Color.White else Color(0xFF0F172A)) else colors.textPrimary
                        } else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (matchedOption?.isBold == true) FontWeight.Bold else FontWeight.Medium
                    )

                    if (!readOnly) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = if (isError) Color(0xFFEF4444) else if (expanded) (if (colors.isDark) GoldLight else GoldPrimary) else GoldLight,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // ۲. لیبل و آیکون شناور روی خط کادر بالا (دقیقاً مشابه تکست‌باکس‌ها)
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(y = if (hideLabelBackground) (-1).dp else (-5).dp)
                    .padding(horizontal = if (hideLabelBackground) 12.dp else 0.dp)
                    .then(if (hideLabelBackground) Modifier else Modifier.padding(start = 8.dp))
                    .onSizeChanged {
                        if (labelWidthPx != it.width) labelWidthPx = it.width
                    }
                    .then(
                        if (hideLabelBackground) Modifier
                        else Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(labelBg)
                    )
                    .padding(horizontal = 4.dp, vertical = 1.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (readOnly) {
                            onReadOnlyClick?.invoke()
                        } else {
                            expanded = !expanded
                        }
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Scale,
                        contentDescription = null,
                        tint = if (isError) Color(0xFFEF4444) else if (expanded) (if (colors.isDark) GoldLight else GoldPrimary) else CyanAccent,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "وزن سکه پارسیان *",
                        fontSize = 10.5.sp,
                        fontWeight = if (expanded) FontWeight.Bold else FontWeight.Medium,
                        color = if (isError) Color(0xFFEF4444) else if (expanded) (if (colors.isDark) GoldLight else GoldPrimary) else colors.textSecondary
                    )
                }
            }

            // ۳. منوی کشویی موقع باز شدن در سمت چپ صفحه و با ساختار RTL
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    modifier = Modifier
                        .widthIn(min = 190.dp, max = 250.dp)
                        .height(280.dp)
                        .background(if (colors.isDark && colors.isGlass) Color(0xFF121417) else if (colors.isDark) Color(0xFF0C1721) else Color(0xFFFFFFFF))
                        .border(1.dp, (if (colors.isDark) GoldLight else GoldPrimary).copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        ParsianWeightOption.ALL_OPTIONS.forEach { opt ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = opt.label,
                                        fontSize = 12.sp,
                                        color = if (opt.isBold) (if (colors.isDark) GoldLight else GoldPrimary) else colors.textPrimary,
                                        fontWeight = if (opt.isBold) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Right
                                    )
                                },
                                onClick = {
                                    onWeightSelected(opt.weightGrams.toString())
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // نمایش خطا در زیر کادر دقیقاً مشابه تکست‌باکس تعداد
        if (isError && !errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                color = Color(0xFFEF4444),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 1.dp, start = 4.dp)
            )
        }
    }
}

/**
 * مدل داده وزن‌های استاندارد شمش طلا
 */
data class IngotWeightOption(
    val label: String,
    val weightGrams: Double,
    val isBold: Boolean = false
) {
    companion object {
        val ALL_OPTIONS = listOf(
            IngotWeightOption("۵۰ سوت (۰.۰۵ گرم)", 0.05),
            IngotWeightOption("۱۰۰ سوت (۰.۱ گرم)", 0.1),
            IngotWeightOption("۱۵۰ سوت (۰.۱۵ گرم)", 0.15),
            IngotWeightOption("۲۰۰ سوت (۰.۲ گرم)", 0.2),
            IngotWeightOption("۲۵۰ سوت (۰.۲۵ گرم)", 0.25),
            IngotWeightOption("۳۰۰ سوت (۰.۳ گرم)", 0.3),
            IngotWeightOption("۵۰۰ سوت (نیم گرم / ۰.۵ گرم)", 0.5, isBold = true),
            IngotWeightOption("۱ گرم", 1.0, isBold = true),
            IngotWeightOption("۲ گرم", 2.0),
            IngotWeightOption("۲.۵ گرم", 2.5),
            IngotWeightOption("۵ گرم", 5.0, isBold = true),
            IngotWeightOption("۱۰ گرم", 10.0, isBold = true),
            IngotWeightOption("۲۰ گرم", 20.0),
            IngotWeightOption("۳۱.۱ گرم (معادل ۱ اونس تروی)", 31.1, isBold = true),
            IngotWeightOption("۵۰ گرم", 50.0, isBold = true),
            IngotWeightOption("۱۰۰ گرم", 100.0, isBold = true),
            IngotWeightOption("۲۵۰ گرم", 250.0),
            IngotWeightOption("۵۰۰ گرم", 500.0),
            IngotWeightOption("۱۰۰۰ گرم (۱ کیلوگرم)", 1000.0, isBold = true)
        )
    }
}

/**
 * منوی کشویی (Spinner) انتخاب وزن استاندارد شمش طلا
 * با طراحی یکپارچه و لیبل شناور «وزن شمش *»
 */
@Composable
fun IngotWeightSpinner(
    selectedWeightInput: String,
    onWeightSelected: (String) -> Unit,
    isError: Boolean = false,
    errorMessage: String? = null,
    readOnly: Boolean = false,
    onReadOnlyClick: (() -> Unit)? = null,
    hideLabelBackground: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    var expanded by remember { mutableStateOf(false) }
    var labelWidthPx by remember { mutableIntStateOf(0) }

    val currentWeightDouble = selectedWeightInput.toDoubleOrNull() ?: 0.0
    val matchedOption = IngotWeightOption.ALL_OPTIONS.find {
        kotlin.math.abs(it.weightGrams - currentWeightDouble) < 0.001
    }
    val displayText = matchedOption?.label ?: if (selectedWeightInput.isNotBlank()) "$selectedWeightInput گرم" else "انتخاب وزن شمش..."

    val labelBg = if (hideLabelBackground) {
        Color.Transparent
    } else if (colors.isGlass) {
        if (colors.isDark) Color(0xFF141619) else Color(0xFFF1F5F9)
    } else {
        if (colors.isDark) Color(0xFF0F1D28) else Color(0xFFFAF8F2)
    }

    val fieldShape = remember { RoundedCornerShape(11.dp) }
    val resolvedBorderColor = if (isError) {
        Color(0xFFEF4444)
    } else if (expanded) {
        if (colors.isDark) GoldLight else GoldPrimary
    } else if (colors.isHomeGlassLuxury || (colors.isDark && colors.isGlass)) {
        colors.inputBorder
    } else if (colors.isGlass) {
        colors.cardBorder.copy(alpha = 0.50f)
    } else {
        colors.inputBorder
    }
    val resolvedBorderWidth = if (expanded || isError) 1.5.dp else 1.dp

    Column(modifier = modifier) {
        Box(
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 7.dp)
                    .height(42.dp)
                    .then(
                        if (hideLabelBackground) {
                            Modifier
                                .notchedFieldBorder(
                                    backgroundColor = colors.inputBackground,
                                    borderColor = resolvedBorderColor,
                                    borderWidth = resolvedBorderWidth,
                                    cornerRadius = 11.dp,
                                    labelWidthPx = labelWidthPx,
                                    startMargin = 12.dp,
                                    showNotch = true
                                )
                                .clip(fieldShape)
                        } else {
                            Modifier
                                .clip(fieldShape)
                                .background(colors.inputBackground)
                                .border(
                                    width = resolvedBorderWidth,
                                    color = resolvedBorderColor,
                                    shape = fieldShape
                                )
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (readOnly) {
                            onReadOnlyClick?.invoke()
                        } else {
                            expanded = !expanded
                        }
                    }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = displayText,
                        color = if (matchedOption != null || selectedWeightInput.isNotBlank()) {
                            if (colors.isGlass) (if (colors.isDark) Color.White else Color(0xFF0F172A)) else colors.textPrimary
                        } else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (matchedOption?.isBold == true) FontWeight.Bold else FontWeight.Medium
                    )

                    if (!readOnly) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = if (isError) Color(0xFFEF4444) else if (expanded) (if (colors.isDark) GoldLight else GoldPrimary) else GoldLight,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(y = if (hideLabelBackground) (-1).dp else (-5).dp)
                    .padding(horizontal = if (hideLabelBackground) 12.dp else 0.dp)
                    .then(if (hideLabelBackground) Modifier else Modifier.padding(start = 8.dp))
                    .onSizeChanged {
                        if (labelWidthPx != it.width) labelWidthPx = it.width
                    }
                    .then(
                        if (hideLabelBackground) Modifier
                        else Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(labelBg)
                    )
                    .padding(horizontal = 4.dp, vertical = 1.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (readOnly) {
                            onReadOnlyClick?.invoke()
                        } else {
                            expanded = !expanded
                        }
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Scale,
                        contentDescription = null,
                        tint = if (isError) Color(0xFFEF4444) else if (expanded) (if (colors.isDark) GoldLight else GoldPrimary) else CyanAccent,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "وزن شمش *",
                        fontSize = 10.5.sp,
                        fontWeight = if (expanded) FontWeight.Bold else FontWeight.Medium,
                        color = if (isError) Color(0xFFEF4444) else if (expanded) (if (colors.isDark) GoldLight else GoldPrimary) else colors.textSecondary
                    )
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    modifier = Modifier
                        .widthIn(min = 210.dp, max = 280.dp)
                        .height(280.dp)
                        .background(if (colors.isDark && colors.isGlass) Color(0xFF121417) else if (colors.isDark) Color(0xFF0C1721) else Color(0xFFFFFFFF))
                        .border(1.dp, (if (colors.isDark) GoldLight else GoldPrimary).copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        IngotWeightOption.ALL_OPTIONS.forEach { opt ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = opt.label,
                                        fontSize = 12.sp,
                                        color = if (opt.isBold) (if (colors.isDark) GoldLight else GoldPrimary) else colors.textPrimary,
                                        fontWeight = if (opt.isBold) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Right
                                    )
                                },
                                onClick = {
                                    onWeightSelected(opt.weightGrams.toString())
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        if (isError && !errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                color = Color(0xFFEF4444),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 1.dp, start = 4.dp)
            )
        }
    }
}

/**
 * نتایج اعتبارسنجی ورودی‌های انبار طلا
 */
data class ValidationResult(
    val isValid: Boolean,
    val quantityError: String? = null,
    val weightError: String? = null,
    val caratError: String? = null,
    val profitError: String? = null,
    val taxError: String? = null
)

/**
 * تابع اعتبارسنجی جامع فرم‌های انبار طلا (عیار، وزن، تعداد، سود، ارزش افزوده، نوع سکه)
 */
fun validateGoldForm(
    title: String,
    selectedCategory: String,
    isCoinCategory: Boolean,
    showGrossWeight: Boolean,
    showCaratInput: Boolean,
    weightInput: String,
    caratInput: String,
    profitPercentInput: String,
    taxPercentInput: String,
    quantityInput: String,
    context: android.content.Context
): ValidationResult {
    // ۱. بررسی انتخاب نوع سکه
    if (isCoinCategory && (title.trim().isBlank() || title.trim() == "سکه")) {
        android.widget.Toast.makeText(context, "لطفاً نوع سکه را انتخاب نمایید", android.widget.Toast.LENGTH_LONG).show()
        return ValidationResult(isValid = false)
    }

    // ۲. بررسی تعداد (0 یا خالی)
    val cleanQty = quantityInput.trim()
    if (cleanQty.isEmpty() || (cleanQty.toIntOrNull() ?: 0) <= 0) {
        val msg = "تعداد الزامی و باید بیشتر از ۰ باشد"
        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
        return ValidationResult(isValid = false, quantityError = msg)
    }

    // ۳. بررسی وزن (0 یا خالی برای مواردی که وزن لازم است)
    if (showGrossWeight) {
        val parsedW = PersianFormatters.parseAmount(weightInput)
        if (weightInput.trim().isEmpty() || parsedW <= 0.0) {
            val msg = "وزن الزامی و باید بیشتر از ۰ باشد"
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            return ValidationResult(isValid = false, weightError = msg)
        }
    }

    // ۴. بررسی عیار (دقیقاً ۳ رقم باشد)
    if (showCaratInput) {
        val cleanCarat = caratInput.trim()
        if (cleanCarat.length != 3 || cleanCarat.toIntOrNull() == null) {
            val msg = "عیار باید دقیقاً ۳ رقم باشد (مانند ۷۵۰)"
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            return ValidationResult(isValid = false, caratError = msg)
        }
    }

    // ۵. بررسی سود فروشگاه (0 یا خالی)
    val cleanProfit = profitPercentInput.trim()
    if (cleanProfit.isEmpty() || (cleanProfit.toDoubleOrNull() ?: 0.0) <= 0.0) {
        val msg = "سود فروشگاه باید بیشتر از ۰ باشد"
        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
        return ValidationResult(isValid = false, profitError = msg)
    }

    // ۶. بررسی ارزش افزوده (بیش از ۲ رقم)
    if (!isCoinCategory) {
        val cleanTax = taxPercentInput.trim()
        if (cleanTax.length > 2 || (cleanTax.toDoubleOrNull() ?: 0.0) > 99.0) {
            val msg = "ارزش افزوده نباید بیش از ۲ رقم (۹۹٪) باشد"
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            return ValidationResult(isValid = false, taxError = msg)
        }
    }

    return ValidationResult(isValid = true)
}


