package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.util.MoneyMath
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.LocalAppColors
import com.example.ui.viewmodel.DailyStoreSummaryLoadState
import com.example.ui.viewmodel.DailyStoreSummaryUiState
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlin.math.abs
import kotlin.math.floor

internal object DailyStoreSummaryFormatter {
    const val MASKED_PLACEHOLDER = "••••"
    const val LOADING_PLACEHOLDER = "—"
    const val ERROR_PLACEHOLDER = "نامشخص"

    fun formatPersianToman(amount: Long): String {
        val absFormatted = PersianFormatters.formatCurrency(abs(amount))
        return PersianFormatters.toPersianDigits(absFormatted).replace(',', '٬')
    }

    fun formatPersianWeight(grams: Double): String {
        val rounded = MoneyMath.roundWeight(grams)
        val raw = PersianFormatters.formatWeight(rounded, usePersianDigits = true)
        return raw.replace(',', '٬').replace('.', '٫')
    }

    fun formatWeightAndToman(grams: Double, amountToman: Long): String {
        return "${formatPersianWeight(grams)} گرم / ${formatPersianToman(amountToman)} تومان"
    }

    fun formatProfitOrLoss(netProfitOrLossToman: Long): String {
        val absText = formatPersianToman(netProfitOrLossToman)
        return when {
            netProfitOrLossToman < 0L -> "\u200E−$absText\u200E تومان"
            else -> "$absText تومان"
        }
    }

    fun formatChequesCount(count: Int): String {
        return "${PersianFormatters.toPersianDigits(count.coerceAtLeast(0).toString())} فقره"
    }
}

internal fun computeDailySummaryStripFontSizeSp(
    availableWidthPx: Float,
    baseSp: Float = 11.5f,
    minSp: Float = 5.5f,
    stepSp: Float = 0.25f,
    fillThresholdFraction: Float = 0.985f,
    measureTotalWidthAtSp: (Float) -> Float
): Float {
    if (availableWidthPx <= 0f || availableWidthPx.isInfinite() || availableWidthPx.isNaN()) {
        return baseSp
    }
    val thresholdPx = availableWidthPx * fillThresholdFraction
    val baseMeasured = measureTotalWidthAtSp(baseSp)
    if (baseMeasured <= thresholdPx || baseMeasured <= 0f) {
        return baseSp
    }

    var candidateSp = (baseSp * (thresholdPx / baseMeasured)).coerceIn(minSp, baseSp)
    candidateSp = (floor((candidateSp / stepSp).toDouble()) * stepSp)
        .toFloat()
        .coerceIn(minSp, baseSp)

    while (candidateSp > minSp && measureTotalWidthAtSp(candidateSp) > thresholdPx) {
        candidateSp = (candidateSp - stepSp).coerceAtLeast(minSp)
    }

    while (candidateSp + stepSp <= baseSp) {
        val nextSp = candidateSp + stepSp
        if (measureTotalWidthAtSp(nextSp) <= thresholdPx) {
            candidateSp = nextSp
        } else {
            break
        }
    }
    return candidateSp
}

/**
 * ظرف ایزوله‌شده برای اتصال نوار خلاصه روزانه به ViewModel فقط در حالت Landscape.
 * - کل uiState را جمع‌آوری نمی‌کند (فقط dailyStoreSummaryFlow و isDailySummaryNumbersHidden).
 * - با collectAsStateWithLifecycle هنگام ON_STOP و بسته شدن یا رفتن به Portrait به‌طور کامل متوقف می‌شود.
 * - هنگام باز بودن Sheet/Dialog روی صفحه اصلی، جمع‌آوری جدید متوقف می‌ماند و آخرین وضعیت معتبر حفظ می‌شود.
 */
@Composable
fun DailyStoreSummaryStripContainer(
    viewModel: GoldCalculatorViewModel,
    isCollectionActive: Boolean,
    modifier: Modifier = Modifier
) {
    val isNumbersHidden by viewModel.isDailySummaryNumbersHidden.collectAsStateWithLifecycle()
    var lastObservedLoadState by remember { mutableStateOf<DailyStoreSummaryLoadState>(DailyStoreSummaryLoadState.Loading) }

    val loadState = if (isCollectionActive) {
        val collected by viewModel.dailyStoreSummaryFlow.collectAsStateWithLifecycle(
            initialValue = lastObservedLoadState
        )
        if (collected != DailyStoreSummaryLoadState.Loading || lastObservedLoadState == DailyStoreSummaryLoadState.Loading) {
            lastObservedLoadState = collected
        }
        lastObservedLoadState
    } else {
        lastObservedLoadState
    }

    val summaryUiState = remember(loadState, isNumbersHidden) {
        DailyStoreSummaryUiState(
            loadState = loadState,
            isNumbersHidden = isNumbersHidden
        )
    }

    val onToggleHide = remember(viewModel) {
        { viewModel.toggleDailySummaryNumbersVisibility() }
    }

    DailyStoreSummaryStrip(
        uiState = summaryUiState,
        onToggleHideNumbers = onToggleHide,
        modifier = modifier
    )
}

/**
 * نوار بسیار سبک، مینیمال و غیرتعاملی خلاصه روزانه فروشگاه (فقط برای Landscape در کنار آلارم اخبار).
 *
 * چهار لیبل غیرقابل کلیک در یک ردیف افقی با تنظیم داینامیک اندازه فونت بدون Ellipsis یا برش متن،
 * به همراه یک دکمه مخفی/نمایش اعداد.
 */
@Composable
fun DailyStoreSummaryStrip(
    uiState: DailyStoreSummaryUiState,
    onToggleHideNumbers: () -> Unit,
    modifier: Modifier = Modifier,
    onRecomposition: (() -> Unit)? = null
) {
    onRecomposition?.invoke()

    val colors = LocalAppColors.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    val titleColor = colors.textSecondary
    val valueNeutralColor = colors.textPrimary
    val mutedNeutralColor = colors.textSecondary
    val profitGreenColor = if (colors.isDark) EmeraldGlow else Color(0xFF047857)
    val lossRedColor = if (colors.isDark) Color(0xFFF87171) else Color(0xFFDC2626)
    val chequeWarnColor = if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFB45309)

    val loadState = uiState.loadState
    val isHidden = uiState.isNumbersHidden

    val salesValueText: String
    val purchaseValueText: String
    val profitValueText: String
    val chequesValueText: String
    val profitValueColor: Color
    val chequesValueColor: Color
    val salesValueColor: Color
    val purchaseValueColor: Color

    when {
        isHidden -> {
            salesValueText = DailyStoreSummaryFormatter.MASKED_PLACEHOLDER
            purchaseValueText = DailyStoreSummaryFormatter.MASKED_PLACEHOLDER
            profitValueText = DailyStoreSummaryFormatter.MASKED_PLACEHOLDER
            chequesValueText = DailyStoreSummaryFormatter.MASKED_PLACEHOLDER
            salesValueColor = mutedNeutralColor
            purchaseValueColor = mutedNeutralColor
            profitValueColor = mutedNeutralColor
            chequesValueColor = mutedNeutralColor
        }
        loadState is DailyStoreSummaryLoadState.Loading -> {
            salesValueText = DailyStoreSummaryFormatter.LOADING_PLACEHOLDER
            purchaseValueText = DailyStoreSummaryFormatter.LOADING_PLACEHOLDER
            profitValueText = DailyStoreSummaryFormatter.LOADING_PLACEHOLDER
            chequesValueText = DailyStoreSummaryFormatter.LOADING_PLACEHOLDER
            salesValueColor = mutedNeutralColor
            purchaseValueColor = mutedNeutralColor
            profitValueColor = mutedNeutralColor
            chequesValueColor = mutedNeutralColor
        }
        loadState is DailyStoreSummaryLoadState.Error -> {
            salesValueText = DailyStoreSummaryFormatter.ERROR_PLACEHOLDER
            purchaseValueText = DailyStoreSummaryFormatter.ERROR_PLACEHOLDER
            profitValueText = DailyStoreSummaryFormatter.ERROR_PLACEHOLDER
            chequesValueText = DailyStoreSummaryFormatter.ERROR_PLACEHOLDER
            salesValueColor = mutedNeutralColor
            purchaseValueColor = mutedNeutralColor
            profitValueColor = mutedNeutralColor
            chequesValueColor = mutedNeutralColor
        }
        loadState is DailyStoreSummaryLoadState.Ready -> {
            salesValueText = DailyStoreSummaryFormatter.formatWeightAndToman(
                grams = loadState.salesWeightGrams,
                amountToman = loadState.salesAmountToman
            )
            purchaseValueText = DailyStoreSummaryFormatter.formatWeightAndToman(
                grams = loadState.purchaseWeightGrams,
                amountToman = loadState.purchaseAmountToman
            )
            profitValueText = DailyStoreSummaryFormatter.formatProfitOrLoss(
                netProfitOrLossToman = loadState.netProfitOrLossToman
            )
            chequesValueText = DailyStoreSummaryFormatter.formatChequesCount(
                count = loadState.upcomingChequesCount
            )
            salesValueColor = valueNeutralColor
            purchaseValueColor = valueNeutralColor
            profitValueColor = when {
                loadState.netProfitOrLossToman > 0L -> profitGreenColor
                loadState.netProfitOrLossToman < 0L -> lossRedColor
                else -> mutedNeutralColor
            }
            chequesValueColor = if (loadState.upcomingChequesCount > 0) chequeWarnColor else mutedNeutralColor
        }
        else -> {
            salesValueText = DailyStoreSummaryFormatter.LOADING_PLACEHOLDER
            purchaseValueText = DailyStoreSummaryFormatter.LOADING_PLACEHOLDER
            profitValueText = DailyStoreSummaryFormatter.LOADING_PLACEHOLDER
            chequesValueText = DailyStoreSummaryFormatter.LOADING_PLACEHOLDER
            salesValueColor = mutedNeutralColor
            purchaseValueColor = mutedNeutralColor
            profitValueColor = mutedNeutralColor
            chequesValueColor = mutedNeutralColor
        }
    }

    val salesAnnotated = remember(salesValueText, titleColor, salesValueColor) {
        buildSummarySegment("فروش امروز: ", salesValueText, titleColor, salesValueColor)
    }
    val purchaseAnnotated = remember(purchaseValueText, titleColor, purchaseValueColor) {
        buildSummarySegment("خرید امروز: ", purchaseValueText, titleColor, purchaseValueColor)
    }
    val profitAnnotated = remember(profitValueText, titleColor, profitValueColor) {
        buildSummarySegment("سود و زیان امروز: ", profitValueText, titleColor, profitValueColor)
    }
    val chequesAnnotated = remember(chequesValueText, titleColor, chequesValueColor) {
        buildSummarySegment("سررسید چک‌ها: ", chequesValueText, titleColor, chequesValueColor)
    }

    val stripShape = remember { RoundedCornerShape(10.dp) }
    val stripBg = colors.cardElevated.copy(alpha = if (colors.isDark) 0.55f else 0.72f)
    val stripBorder = colors.cardBorder.copy(alpha = 0.65f)
    val dividerColor = colors.cardBorder.copy(alpha = 0.75f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("daily_store_summary_strip")
            .clip(stripShape)
            .background(stripBg)
            .border(0.75.dp, stripBorder, stripShape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val compactSpacing = maxWidth < 560.dp
        val itemGapDp = if (compactSpacing) 5.dp else 7.dp
        val toggleButtonSizeDp = 28.dp
        val dividerWidthDp = 1.dp

        // فضای خالص موجود برای ۴ متن پس از کسر دکمه چشم، ۳ جداکننده و فواصل افقی
        val reservedChromePx = with(density) {
            (toggleButtonSizeDp + (dividerWidthDp * 3) + (itemGapDp * 7) + 4.dp).toPx()
        }
        val availableTextWidthPx = (maxWidthPx - reservedChromePx).coerceAtLeast(1f)

        val fittedFontSizeSp = remember(
            salesAnnotated,
            purchaseAnnotated,
            profitAnnotated,
            chequesAnnotated,
            availableTextWidthPx,
            density.density,
            density.fontScale
        ) {
            val segments = listOf(salesAnnotated, purchaseAnnotated, profitAnnotated, chequesAnnotated)
            computeDailySummaryStripFontSizeSp(
                availableWidthPx = availableTextWidthPx,
                baseSp = 11.5f,
                minSp = 5.5f,
                stepSp = 0.25f,
                fillThresholdFraction = 0.98f
            ) { candidateSp ->
                val style = TextStyle(
                    fontSize = candidateSp.sp,
                    textDirection = TextDirection.ContentOrRtl
                )
                var totalPx = 0f
                for (seg in segments) {
                    totalPx += textMeasurer.measure(
                        text = seg,
                        style = style,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible
                    ).size.width.toFloat()
                }
                totalPx
            }
        }

        val labelTextStyle = remember(fittedFontSizeSp) {
            TextStyle(
                fontSize = fittedFontSizeSp.sp,
                lineHeight = (fittedFontSizeSp * 1.25f).sp,
                textDirection = TextDirection.ContentOrRtl
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(itemGapDp)
        ) {
            // تنها عنصر تعاملی نوار: دکمه مینیمال مخفی/نمایش اعداد
            Box(
                modifier = Modifier
                    .size(toggleButtonSizeDp)
                    .testTag("daily_summary_privacy_toggle")
                    .clip(CircleShape)
                    .background(colors.cardBackground.copy(alpha = 0.65f))
                    .border(0.75.dp, colors.cardBorder.copy(alpha = 0.7f), CircleShape)
                    .clickable(onClick = onToggleHideNumbers),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = if (isHidden) "نمایش اعداد خلاصه روزانه" else "مخفی کردن اعداد خلاصه روزانه",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }

            // ۴ لیبل صرفاً اطلاعاتی (بدون clickable، بدون Navigation و بدون Dialog)
            Text(
                text = salesAnnotated,
                style = labelTextStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                modifier = Modifier.testTag("daily_summary_sales_label")
            )

            SummaryHairlineDivider(color = dividerColor)

            Text(
                text = purchaseAnnotated,
                style = labelTextStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                modifier = Modifier.testTag("daily_summary_purchase_label")
            )

            SummaryHairlineDivider(color = dividerColor)

            Text(
                text = profitAnnotated,
                style = labelTextStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                modifier = Modifier.testTag("daily_summary_profit_label")
            )

            SummaryHairlineDivider(color = dividerColor)

            Text(
                text = chequesAnnotated,
                style = labelTextStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                modifier = Modifier.testTag("daily_summary_cheques_label")
            )
        }
    }
}

private fun buildSummarySegment(
    title: String,
    value: String,
    titleColor: Color,
    valueColor: Color
): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(color = titleColor, fontWeight = FontWeight.Medium)) {
        append(title)
    }
    withStyle(SpanStyle(color = valueColor, fontWeight = FontWeight.Bold)) {
        append(value)
    }
}

@Composable
private fun SummaryHairlineDivider(color: Color) {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(13.dp)
            .background(color)
    )
}
