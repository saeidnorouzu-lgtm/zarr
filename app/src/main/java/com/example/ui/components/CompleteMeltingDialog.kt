package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.GoldItemEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.util.MoneyMath
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import kotlin.math.abs

private val CompleteOrange = Color(0xFFF97316)
private val CompleteRed = Color(0xFFEF4444)
private val CompleteSkyBlue = Color(0xFF38BDF8)

data class SplitIngotSpec(
    val weight: Double,
    val assayNumber: String = "",
    val notes: String = ""
)

private data class SplitIngotDraft(
    val weight: String = "",
    val assayNumber: String = "",
    val notes: String = ""
)

/**
 * گام ۲: دیالوگ اتمام ذوب، ثبت وزن و عیار ری‌گیری، نمایش دقیق سود و زیان ذوب
 * و تبدیل به یک شمش یک‌پارچه یا تقسیم به چند شمش کوچک آماده فروش
 */
@Composable
fun CompleteMeltingDialog(
    crucibleItem: GoldItemEntity,
    meltRecord: MeltBatchEntity?,
    systemBottomInset: Dp = 0.dp,
    onDismiss: () -> Unit,
    onConfirmComplete: (
        outputNetWeight: Double,
        outputCarat: Int,
        profitPercent: Double,
        finalMeltingFeeTotal: Long,
        purchasePricePerGramUsed: Long,
        assayNumber: String,
        targetLocation: String,
        ingotSpecs: List<SplitIngotSpec>,
        completionNotes: String
    ) -> Unit
) {
    val colors = LocalAppColors.current

    val initialInputNet = meltRecord?.inputNetWeight ?: crucibleItem.netWeight
    val initialInput750 = meltRecord?.inputWeight750Eq
        ?: MoneyMath.weight750EquivalentDouble(crucibleItem.netWeight, crucibleItem.carat)
    val initialPurchasePricePerGram: Long = meltRecord?.weightedAvgPurchasePricePerGram
        ?.takeIf { it > 0L }
        ?: crucibleItem.purchasePricePerGram
    val lostWage: Long = meltRecord?.lostPurchaseWageTotal ?: 0L
    val lostAccessories: Long = meltRecord?.lostAccessoriesTotal ?: 0L
    val lostStoneVal: Long = meltRecord?.lostStoneValueTotal ?: 0L

    var outputWeightInput by remember(crucibleItem.id) {
        mutableStateOf(if (initialInputNet > 0) String.format(java.util.Locale.US, "%.3f", initialInputNet).trimEnd('0').trimEnd('.') else "")
    }
    var outputCaratInput by remember(crucibleItem.id) {
        mutableStateOf((meltRecord?.outputCarat ?: crucibleItem.carat.takeIf { it > 0 } ?: 750).toString())
    }
    var profitPercentInput by remember(crucibleItem.id) {
        mutableStateOf("1")
    }
    var meltingFeeInput by remember(crucibleItem.id) {
        mutableStateOf(
            if ((meltRecord?.meltingFeeTotal ?: 0L) > 0L)
                meltRecord!!.meltingFeeTotal.toString()
            else ""
        )
    }
    var purchasePriceInput by remember(crucibleItem.id) {
        mutableStateOf(
            if (initialPurchasePricePerGram > 0L)
                initialPurchasePricePerGram.toString()
            else ""
        )
    }
    var assayNumberInput by remember { mutableStateOf(meltRecord?.assayNumber ?: "") }
    var completionNotesInput by remember { mutableStateOf("") }
    var targetLocation by remember { mutableStateOf(GoldItemEntity.LOCATION_SAFE) }

    // نوع خروجی: ۰ = یک شمش یک‌پارچه | ۱ = تقسیم به چند شمش کوچک
    var ingotMode by remember { mutableIntStateOf(0) }
    val splitIngotDrafts = remember {
        val half = (initialInputNet / 2.0).coerceAtLeast(0.0)
        val formattedHalf = if (half > 0) String.format(java.util.Locale.US, "%.2f", half) else ""
        mutableStateListOf(
            SplitIngotDraft(weight = formattedHalf),
            SplitIngotDraft(weight = formattedHalf)
        )
    }

    val parsedOutputNet = PersianFormatters.parseAmount(outputWeightInput)
    val parsedCarat = outputCaratInput.toIntOrNull()?.coerceIn(100, 999) ?: 750
    val parsedProfitPercent = PersianFormatters.parseAmount(profitPercentInput).coerceAtLeast(0.0)
    val parsedFee: Long = PersianFormatters.parseToman(meltingFeeInput).coerceAtLeast(0L)
    val parsedPurchasePrice: Long = PersianFormatters.parseToman(purchasePriceInput).coerceAtLeast(0L)
    val effectivePurchasePricePerGram: Long = if (parsedPurchasePrice > 0L) parsedPurchasePrice else initialPurchasePricePerGram
    val effectiveRawPurchase: Long = if (
        meltRecord != null &&
        initialPurchasePricePerGram > 0L &&
        parsedPurchasePrice == initialPurchasePricePerGram
    ) {
        meltRecord.totalRawPurchaseValue
    } else {
        MoneyMath.multiplyQtyByUnitPrice(initialInput750, parsedPurchasePrice)
    }

    val output750Eq = if (parsedOutputNet > 0.0) MoneyMath.weight750EquivalentDouble(parsedOutputNet, parsedCarat) else 0.0
    val diff750Eq = MoneyMath.subtractWeights(output750Eq, initialInput750, coerceAtLeastZero = false, scale = MoneyMath.WEIGHT_750_SCALE)
    val totalBurnedExpense: Long = lostWage + lostAccessories + lostStoneVal
    val totalValueDropAndFees: Long = totalBurnedExpense + parsedFee
    val totalBreakEvenValue: Long = effectiveRawPurchase + totalValueDropAndFees
    val weightDiffPurchaseValue: Long = MoneyMath.multiplyQtyByUnitPrice(diff750Eq, effectivePurchasePricePerGram)
    val netMeltProfitOrLoss: Long = weightDiffPurchaseValue - totalValueDropAndFees
    val breakEvenPerGram750: Long = MoneyMath.averagePricePerGram(totalBreakEvenValue, output750Eq)

    val parsedSplitSpecs = splitIngotDrafts.map { draft ->
        SplitIngotSpec(
            weight = PersianFormatters.parseAmount(draft.weight),
            assayNumber = draft.assayNumber.trim(),
            notes = draft.notes.trim()
        )
    }
    val splitSum = parsedSplitSpecs.sumOf { it.weight }
    val splitDiff = parsedOutputNet - splitSum
    val isSplitValid = if (ingotMode == 0) {
        true
    } else {
        parsedSplitSpecs.size >= 2 &&
            parsedSplitSpecs.all { it.weight > 0.0 } &&
            abs(splitDiff) <= 0.01
    }
    val canConfirm = parsedOutputNet > 0.0 && parsedCarat in 500..999 && isSplitValid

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
                        .heightIn(max = 760.dp)
                        .imePadding(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                    border = BorderStroke(1.2.dp, EmeraldGlow.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        // سربرگ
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
                                        .background(EmeraldGlow.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = EmeraldGlow,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "اتمام ذوب و ثبت ری‌گیری آبشده",
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "بارکد بوته: ${crucibleItem.barcode} • ${meltRecord?.sourceItemCount ?: 1} قطعه مبدأ",
                                        color = GoldPrimary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // خلاصه ورودی اولیه کوره
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = colors.cardElevated,
                                border = BorderStroke(1.dp, CompleteOrange.copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("وزن خالص ارسالی به کوره:", fontSize = 10.5.sp, color = colors.textSecondary)
                                        Text(
                                            "${PersianFormatters.formatWeight(initialInputNet)} گرم (${PersianFormatters.formatWeight(initialInput750)}g معادل ۷۵۰)",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CompleteOrange
                                        )
                                    }
                                    if (meltRecord != null && meltRecord.sourceBarcodesSummary.isNotBlank()) {
                                        Text(
                                            text = "اقلام بوته: ${meltRecord.sourceBarcodesSummary}",
                                            fontSize = 9.5.sp,
                                            color = colors.textMuted,
                                            lineHeight = 14.sp
                                        )
                                    }
                                }
                            }

                            // فیلدهای نتیجه ذوب و ری‌گیری
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GoldInputField(
                                    label = "وزن خالص پس از ذوب (g) *",
                                    value = outputWeightInput,
                                    onValueChange = { outputWeightInput = PersianFormatters.sanitizeDecimalInput(it) },
                                    trailingIcon = Icons.Default.Scale,
                                    iconTint = EmeraldGlow,
                                    keyboardType = KeyboardType.Decimal,
                                    visualTransformation = VisualTransformation.None,
                                    modifier = Modifier.weight(1.45f)
                                )
                                GoldInputField(
                                    label = "عیار آبشده *",
                                    value = outputCaratInput,
                                    onValueChange = { raw ->
                                        outputCaratInput = PersianFormatters.normalizeToEnglishDigits(raw)
                                            .filter { it in '0'..'9' }.take(3)
                                    },
                                    trailingIcon = Icons.Default.LocalFireDepartment,
                                    iconTint = GoldPrimary,
                                    keyboardType = KeyboardType.Number,
                                    visualTransformation = VisualTransformation.None,
                                    modifier = Modifier.weight(0.85f)
                                )
                                GoldInputField(
                                    label = "سود فروشگاه (%)",
                                    value = profitPercentInput,
                                    onValueChange = { profitPercentInput = PersianFormatters.sanitizeDecimalInput(it) },
                                    trailingIcon = Icons.Default.Percent,
                                    iconTint = EmeraldGlow,
                                    keyboardType = KeyboardType.Decimal,
                                    visualTransformation = VisualTransformation.None,
                                    modifier = Modifier.weight(0.95f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GoldInputField(
                                    label = "هزینه ذوب و ری‌گیری (ت)",
                                    value = meltingFeeInput,
                                    onValueChange = { raw ->
                                        meltingFeeInput = PersianFormatters.normalizeToEnglishDigits(raw).filter { it in '0'..'9' }
                                    },
                                    trailingIcon = Icons.Default.AttachMoney,
                                    iconTint = CompleteOrange,
                                    keyboardType = KeyboardType.Number,
                                    visualTransformation = ThousandsSeparatorVisualTransformation(),
                                    modifier = Modifier.weight(1.05f)
                                )
                                GoldInputField(
                                    label = "قیمت خرید طلای ۱۸ عیار (تومان)",
                                    value = purchasePriceInput,
                                    onValueChange = { raw ->
                                        purchasePriceInput = PersianFormatters.normalizeToEnglishDigits(raw).filter { it in '0'..'9' }
                                    },
                                    trailingIcon = Icons.Default.TrendingUp,
                                    iconTint = CompleteSkyBlue,
                                    keyboardType = KeyboardType.Number,
                                    visualTransformation = ThousandsSeparatorVisualTransformation(),
                                    modifier = Modifier.weight(1.1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (ingotMode == 0) {
                                    GoldInputField(
                                        label = "شماره انگ / آزمایشگاه",
                                        value = assayNumberInput,
                                        onValueChange = { assayNumberInput = it },
                                        trailingIcon = Icons.Default.Info,
                                        iconTint = GoldPrimary,
                                        keyboardType = KeyboardType.Text,
                                        visualTransformation = VisualTransformation.None,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                GoldInputField(
                                    label = if (ingotMode == 0) "یادداشت تکمیلی (اختیاری)" else "یادداشت کلی بوته (اختیاری)",
                                    value = completionNotesInput,
                                    onValueChange = { completionNotesInput = it },
                                    trailingIcon = Icons.Default.Info,
                                    iconTint = colors.textSecondary,
                                    keyboardType = KeyboardType.Text,
                                    visualTransformation = VisualTransformation.None,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // انتخاب نحوه ثبت شمش: یک شمش یکپارچه یا چند شمش کوچک
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.cardElevated)
                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "نحوه ورود آبشده آماده فروش به انبار:",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        0 to "یک شمش یک‌پارچه",
                                        1 to "تقسیم به چند شمش کوچک"
                                    ).forEach { (modeIdx, label) ->
                                        val isSel = ingotMode == modeIdx
                                        FilterChip(
                                            selected = isSel,
                                            onClick = { ingotMode = modeIdx },
                                            label = {
                                                Text(
                                                    text = label,
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = GoldPrimary.copy(alpha = 0.22f),
                                                selectedLabelColor = GoldPrimary,
                                                containerColor = colors.cardBackground,
                                                labelColor = colors.textSecondary
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = isSel,
                                                borderColor = if (isSel) GoldPrimary else colors.cardBorder
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                if (ingotMode == 1) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "مشخصات تکه‌های شمش (هر تکه پارت مجزا و سهم متناسب وزن):",
                                            fontSize = 10.sp,
                                            color = colors.textSecondary
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                val rem = (parsedOutputNet - splitSum).coerceAtLeast(0.0)
                                                splitIngotDrafts.add(
                                                    SplitIngotDraft(
                                                        weight = if (rem > 0.0) String.format(java.util.Locale.US, "%.3f", rem).trimEnd('0').trimEnd('.') else ""
                                                    )
                                                )
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.height(28.dp)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp), tint = EmeraldGlow)
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text("تکه جدید", fontSize = 10.sp, color = EmeraldGlow, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    val totalSplitWeightForRatio = splitSum.takeIf { it > 0.0 } ?: parsedOutputNet
                                    var allocatedFeeSum = 0L
                                    var allocatedBurnedSum = 0L
                                    val totalFeeRounded = parsedFee
                                    val totalBurnedRounded = totalBurnedExpense

                                    splitIngotDrafts.forEachIndexed { idx, draft ->
                                        val pieceW = parsedSplitSpecs.getOrNull(idx)?.weight ?: 0.0
                                        val shareFee: Long = when {
                                            totalSplitWeightForRatio <= 0.0 || pieceW <= 0.0 -> 0L
                                            idx == splitIngotDrafts.lastIndex -> (totalFeeRounded - allocatedFeeSum).coerceAtLeast(0L)
                                            else -> MoneyMath.prorateToman(
                                                totalFeeRounded,
                                                MoneyMath.bdStrict(pieceW, "وزن شمش"),
                                                MoneyMath.bdStrict(totalSplitWeightForRatio, "جمع وزن شمش‌ها")
                                            ).also {
                                                allocatedFeeSum += it
                                            }
                                        }
                                        val shareBurned: Long = when {
                                            totalSplitWeightForRatio <= 0.0 || pieceW <= 0.0 -> 0L
                                            idx == splitIngotDrafts.lastIndex -> (totalBurnedRounded - allocatedBurnedSum).coerceAtLeast(0L)
                                            else -> MoneyMath.prorateToman(
                                                totalBurnedRounded,
                                                MoneyMath.bdStrict(pieceW, "وزن شمش"),
                                                MoneyMath.bdStrict(totalSplitWeightForRatio, "جمع وزن شمش‌ها")
                                            ).also {
                                                allocatedBurnedSum += it
                                            }
                                        }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(colors.cardBackground)
                                                .border(0.8.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                                                .padding(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "شمش #${PersianFormatters.toPersianDigits((idx + 1).toString())}",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = GoldPrimary
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (shareFee > 0L || shareBurned > 0L) {
                                                        Text(
                                                            text = "سهم ذوب: ${PersianFormatters.formatCurrency(shareFee)} • سوخت‌شده: ${PersianFormatters.formatCurrency(shareBurned)} ت",
                                                            fontSize = 9.5.sp,
                                                            color = CompleteOrange,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                    if (splitIngotDrafts.size > 2) {
                                                        IconButton(
                                                            onClick = { splitIngotDrafts.removeAt(idx) },
                                                            modifier = Modifier.size(26.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Delete,
                                                                contentDescription = "حذف تکه",
                                                                tint = CompleteRed,
                                                                modifier = Modifier.size(15.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            GoldInputField(
                                                label = "وزن تکه (گرم) *",
                                                value = draft.weight,
                                                onValueChange = { raw ->
                                                    splitIngotDrafts[idx] = draft.copy(weight = PersianFormatters.sanitizeDecimalInput(raw))
                                                },
                                                trailingIcon = Icons.Default.Scale,
                                                iconTint = EmeraldGlow,
                                                keyboardType = KeyboardType.Decimal,
                                                visualTransformation = VisualTransformation.None,
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                GoldInputField(
                                                    label = "شماره انگ / آزمایشگاه",
                                                    value = draft.assayNumber,
                                                    onValueChange = { raw ->
                                                        splitIngotDrafts[idx] = draft.copy(assayNumber = raw)
                                                    },
                                                    trailingIcon = Icons.Default.Info,
                                                    iconTint = GoldPrimary,
                                                    keyboardType = KeyboardType.Text,
                                                    visualTransformation = VisualTransformation.None,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                GoldInputField(
                                                    label = "یادداشت اختصاصی (اختیاری)",
                                                    value = draft.notes,
                                                    onValueChange = { raw ->
                                                        splitIngotDrafts[idx] = draft.copy(notes = raw)
                                                    },
                                                    trailingIcon = Icons.Default.Info,
                                                    iconTint = colors.textSecondary,
                                                    keyboardType = KeyboardType.Text,
                                                    visualTransformation = VisualTransformation.None,
                                                    modifier = Modifier.weight(1.15f)
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSplitValid) EmeraldGlow.copy(alpha = 0.14f) else CompleteRed.copy(alpha = 0.14f))
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "جمع تکه‌ها: ${PersianFormatters.formatWeight(splitSum)} از ${PersianFormatters.formatWeight(parsedOutputNet)} گرم",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSplitValid) EmeraldGlow else CompleteRed
                                        )
                                        Text(
                                            text = if (isSplitValid) "✓ تراز کامل" else "اختلاف: ${PersianFormatters.formatWeight(abs(splitDiff))} گرم",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSplitValid) EmeraldGlow else CompleteRed
                                        )
                                    }
                                }
                            }

                            // موقعیت نگهداری در انبار
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text("موقعیت انتقال پس از اتمام ذوب:", fontSize = 11.sp, color = colors.textSecondary)
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        GoldItemEntity.LOCATION_SAFE,
                                        GoldItemEntity.LOCATION_SHOWCASE,
                                        GoldItemEntity.LOCATION_BACKSTOCK
                                    ).forEach { loc ->
                                        val isSel = targetLocation == loc
                                        FilterChip(
                                            selected = isSel,
                                            onClick = { targetLocation = loc },
                                            label = { Text(loc, fontSize = 11.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = EmeraldGlow.copy(alpha = 0.2f),
                                                selectedLabelColor = EmeraldGlow,
                                                containerColor = colors.cardElevated,
                                                labelColor = colors.textSecondary
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = isSel,
                                                borderColor = if (isSel) EmeraldGlow else colors.cardBorder
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            // کارت گزارش لحظه‌ای تراز وزنی و سود و زیان ذوب
                            val isProfit = netMeltProfitOrLoss >= 0L
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = if (colors.isDark) Color(0xFF101F2E) else Color(0xFFF8FAFC),
                                border = BorderStroke(
                                    1.2.dp,
                                    (if (isProfit) EmeraldGlow else CompleteRed).copy(alpha = 0.65f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = "گزارش تراز وزنی و سود/زیان عملیات ذوب",
                                        color = GoldPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f))

                                    CompleteSummaryLine(
                                        label = "مجموع وزن خالص ترازو قبل ذوب",
                                        value = "${PersianFormatters.formatWeight(initialInputNet)} گرم",
                                        valueColor = colors.textPrimary,
                                        isBold = true
                                    )
                                    CompleteSummaryLine(
                                        label = "مجموع وزن خالص ترازو بعد از ذوب",
                                        value = "${PersianFormatters.formatWeight(parsedOutputNet)} گرم",
                                        valueColor = EmeraldGlow,
                                        isBold = true
                                    )
                                    CompleteSummaryLine(
                                        label = "مجموع وزن خالص (معادل عیار ۷۵۰) قبل از ذوب",
                                        value = "${PersianFormatters.formatWeight(initialInput750)} گرم ۷۵۰",
                                        valueColor = colors.textSecondary,
                                        isBold = true
                                    )
                                    CompleteSummaryLine(
                                        label = "مجموع وزن خالص (معادل عیار ۷۵۰) بعد از ذوب",
                                        value = "${PersianFormatters.formatWeight(output750Eq)} گرم ۷۵۰",
                                        valueColor = EmeraldGlow,
                                        isBold = true
                                    )
                                    val diffPrefix = if (diff750Eq > 0.0001) "+" else ""
                                    CompleteSummaryLine(
                                        label = "تغییر وزن خالص (کسر کوره / تغییر عیار ۷۵۰)",
                                        value = "$diffPrefix${PersianFormatters.formatWeight(diff750Eq)} گرم (${PersianFormatters.formatCurrency(weightDiffPurchaseValue)} ت)",
                                        valueColor = if (diff750Eq >= -0.0001) EmeraldGlow else CompleteRed,
                                        isBold = true
                                    )
                                    CompleteSummaryLine(
                                        label = "ارزش خالص طلا قبل از ذوب",
                                        value = "${PersianFormatters.formatCurrency(effectiveRawPurchase)} تومان",
                                        valueColor = colors.textPrimary
                                    )
                                    val dropPartsLabel = if (lostStoneVal > 0L) {
                                        "جمع هزینه‌های سوخت‌شده و ذوب (سنگ + متعلقات + اجرت + ذوب)"
                                    } else {
                                        "جمع هزینه‌های سوخت‌شده و ذوب (متعلقات + اجرت + ذوب)"
                                    }
                                    CompleteSummaryLine(
                                        label = dropPartsLabel,
                                        value = "- ${PersianFormatters.formatCurrency(totalValueDropAndFees)} تومان",
                                        valueColor = CompleteRed
                                    )
                                    CompleteSummaryLine(
                                        label = "بهای سربه‌سر هر گرم ۷۵۰ جهت فروش",
                                        value = "${PersianFormatters.formatCurrency(breakEvenPerGram750)} تومان",
                                        valueColor = GoldPrimary,
                                        isBold = true
                                    )

                                    HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background((if (isProfit) EmeraldGlow else CompleteRed).copy(alpha = 0.14f))
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isProfit) "سود برآوردی عملیات ذوب:" else "زیان برآوردی عملیات ذوب:",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isProfit) EmeraldGlow else CompleteRed
                                        )
                                        Text(
                                            text = "${if (isProfit) "+" else ""}${PersianFormatters.formatCurrency(netMeltProfitOrLoss)} تومان",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (isProfit) EmeraldGlow else CompleteRed
                                        )
                                    }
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
                                    val finalIngots = if (ingotMode == 0) {
                                        listOf(
                                            SplitIngotSpec(
                                                weight = parsedOutputNet,
                                                assayNumber = assayNumberInput.trim(),
                                                notes = completionNotesInput.trim()
                                            )
                                        )
                                    } else {
                                        parsedSplitSpecs
                                    }
                                    onConfirmComplete(
                                        parsedOutputNet,
                                        parsedCarat,
                                        parsedProfitPercent,
                                        parsedFee,
                                        parsedPurchasePrice,
                                        if (ingotMode == 0) assayNumberInput.trim() else "",
                                        targetLocation,
                                        finalIngots,
                                        completionNotesInput.trim()
                                    )
                                    onDismiss()
                                },
                                enabled = canConfirm,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGlow),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1.7f)
                            ) {
                                Text(
                                    text = if (ingotMode == 0) "تأیید و ثبت شمش آماده فروش" else "تأیید و ثبت ${PersianFormatters.toPersianDigits(parsedSplitSpecs.size.toString())} شمش",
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
private fun CompleteSummaryLine(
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
            fontSize = if (isBold) 11.sp else 10.sp,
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
