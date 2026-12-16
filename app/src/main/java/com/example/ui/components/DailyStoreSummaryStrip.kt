package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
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
import com.example.ui.theme.AppColors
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

internal const val DAILY_SUMMARY_BASE_FONT_SP: Float = 11.5f
internal const val DAILY_SUMMARY_MIN_READABLE_FONT_SP: Float = 8.5f
internal const val DAILY_SUMMARY_FONT_STEP_SP: Float = 0.25f
internal const val DAILY_SUMMARY_TOGGLE_BUTTON_DP: Float = 28f

// ابعاد واقعی حاشیه‌های AppHeader (پدینگ 14dp از هر طرف + فاصله 8dp بین نوار و دکمه‌های هدر) و ۴ آیکون 38dp با ۳ فاصله 6dp
internal const val APP_HEADER_DEFAULT_TRAILING_ACTIONS_DP: Float = 170f
internal const val APP_HEADER_INLINE_PADDING_AND_GAP_DP: Float = 36f
internal const val DAILY_SUMMARY_BELOW_HEADER_HORIZONTAL_PADDING_DP: Float = 12f

internal enum class DailySummaryPlacement {
    INLINE_IN_HEADER,
    BELOW_HEADER,
    BELOW_HEADER_SCROLLABLE
}

internal enum class DailySummarySpacingTier(
    val horizontalPaddingDp: Float,
    val itemGapDp: Float,
    val dividerWidthDp: Float
) {
    COMFORTABLE(horizontalPaddingDp = 8f, itemGapDp = 7f, dividerWidthDp = 1f),
    COMPACT(horizontalPaddingDp = 5f, itemGapDp = 4f, dividerWidthDp = 1f),
    TIGHT(horizontalPaddingDp = 3f, itemGapDp = 2.5f, dividerWidthDp = 0.75f)
}

internal data class DailySummaryStripLayoutMetrics(
    val fontSizeSp: Float,
    val spacingTier: DailySummarySpacingTier,
    val stripTotalWidthPx: Float,
    val availableTextWidthPx: Float,
    val requiredTextWidthPx: Float,
    val fitsWithoutOverflow: Boolean,
    val placement: DailySummaryPlacement = DailySummaryPlacement.INLINE_IN_HEADER,
    val isHorizontallyScrollable: Boolean = false,
    val inlineAvailableWidthPx: Float = stripTotalWidthPx
)

/**
 * پروب غیرتهاجمی برای تست‌های خودکار جهت بررسی واقعی [TextLayoutResult.hasVisualOverflow]،
 * جایگاه انتخاب‌شده (کنار هدر یا زیر هدر) و عرض واقعی بدون هیچ بار اضافی در نسخه تولید (پیش‌فرض null).
 */
internal interface DailySummaryLayoutProbe {
    fun onLayoutComputed(metrics: DailySummaryStripLayoutMetrics) {}
    fun onLabelTextLayout(labelTag: String, result: TextLayoutResult) {}
    fun onHorizontalScrollBounds(maxScrollPx: Int, currentScrollPx: Int) {}
}

internal val LocalDailySummaryLayoutProbe = staticCompositionLocalOf<DailySummaryLayoutProbe?> { null }

internal fun computeDailySummaryStripFontSizeSp(
    availableWidthPx: Float,
    baseSp: Float = DAILY_SUMMARY_BASE_FONT_SP,
    minSp: Float = DAILY_SUMMARY_MIN_READABLE_FONT_SP,
    stepSp: Float = DAILY_SUMMARY_FONT_STEP_SP,
    fillThresholdFraction: Float = 0.99f,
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
 * الگوریتم دومرحله‌ای چیدمان نوار خلاصه روزانه:
 * ۱. ابتدا برای حفظ خوانایی حداکثری در اندازه فونت پایه ([baseSp])، فاصله‌ها و Padding اضافی را
 *    از سطح COMFORTABLE به COMPACT و سپس TIGHT کاهش می‌دهد.
 * ۲. در صورت ادامه کمبود فضا، اندازه فونت را گام‌به‌گام تا کف خوانا ([minSp] = 8.5sp) کاهش می‌دهد
 *    و هرگز به اندازه‌های غیرخوانا سقوط نمی‌کند و هیچ متن یا عددی را حذف/خلاصه نمی‌کند.
 */
internal fun computeDailySummaryStripLayout(
    stripTotalWidthPx: Float,
    densityPxPerDp: Float,
    baseSp: Float = DAILY_SUMMARY_BASE_FONT_SP,
    minSp: Float = DAILY_SUMMARY_MIN_READABLE_FONT_SP,
    stepSp: Float = DAILY_SUMMARY_FONT_STEP_SP,
    toggleButtonDp: Float = DAILY_SUMMARY_TOGGLE_BUTTON_DP,
    measureTotalWidthAtSp: (Float) -> Float
): DailySummaryStripLayoutMetrics {
    if (stripTotalWidthPx <= 0f || stripTotalWidthPx.isInfinite() || stripTotalWidthPx.isNaN() || densityPxPerDp <= 0f) {
        val baseWidth = measureTotalWidthAtSp(baseSp)
        return DailySummaryStripLayoutMetrics(
            fontSizeSp = baseSp,
            spacingTier = DailySummarySpacingTier.COMFORTABLE,
            stripTotalWidthPx = stripTotalWidthPx,
            availableTextWidthPx = stripTotalWidthPx,
            requiredTextWidthPx = baseWidth,
            fitsWithoutOverflow = true
        )
    }

    fun availableTextPxFor(tier: DailySummarySpacingTier): Float {
        // 8 فرزند در Row: [Toggle] [L1] [Div] [L2] [Div] [L3] [Div] [L4] -> 7 فاصله بین‌فرزندی + 2 پدینگ افقی + 2dp حاشیه اطمینان زیرپیکسلی
        val chromeDp = (tier.horizontalPaddingDp * 2f) +
            toggleButtonDp +
            (tier.dividerWidthDp * 3f) +
            (tier.itemGapDp * 7f) +
            2f
        return (stripTotalWidthPx - chromeDp * densityPxPerDp).coerceAtLeast(1f)
    }

    val baseMeasured = measureTotalWidthAtSp(baseSp)
    for (tier in DailySummarySpacingTier.entries) {
        val availPx = availableTextPxFor(tier)
        if (baseMeasured <= availPx) {
            return DailySummaryStripLayoutMetrics(
                fontSizeSp = baseSp,
                spacingTier = tier,
                stripTotalWidthPx = stripTotalWidthPx,
                availableTextWidthPx = availPx,
                requiredTextWidthPx = baseMeasured,
                fitsWithoutOverflow = true
            )
        }
    }

    // تمام سطوح فاصله در فونت پایه پر شدند؛ کاهش تدریجی فونت تا کف خوانا (8.5sp) با فشرده‌ترین فاصله‌ها (TIGHT)
    val tightTier = DailySummarySpacingTier.TIGHT
    val tightAvailPx = availableTextPxFor(tightTier)
    val fittedSp = computeDailySummaryStripFontSizeSp(
        availableWidthPx = tightAvailPx,
        baseSp = baseSp,
        minSp = minSp,
        stepSp = stepSp,
        fillThresholdFraction = 0.99f,
        measureTotalWidthAtSp = measureTotalWidthAtSp
    )
    val finalMeasured = measureTotalWidthAtSp(fittedSp)
    return DailySummaryStripLayoutMetrics(
        fontSizeSp = fittedSp,
        spacingTier = tightTier,
        stripTotalWidthPx = stripTotalWidthPx,
        availableTextWidthPx = tightAvailPx,
        requiredTextWidthPx = finalMeasured,
        fitsWithoutOverflow = finalMeasured <= tightAvailPx
    )
}

/**
 * تصمیم‌گیری تطبیقی جایگاه نوار صرفاً بر اساس اندازه‌گیری واقعی عرض متن، فضای موجود و FontScale
 * (بدون هیچ Breakpoint ثابت بر اساس عرض نمایشگر):
 *
 * ۱. اگر چهار لیبل با حداقل فونت خوانا (8.5sp) در فضای واقعی کنار آیکون‌های AppHeader جا شوند،
 *    نوار در چیدمان فعلی ([DailySummaryPlacement.INLINE_IN_HEADER]) باقی می‌ماند.
 * ۲. اگر جا نشوند، کل نوار به ردیف مستقل بلافاصله زیر AppHeader با عرض قابل استفاده محتوای اصلی منتقل می‌شود
 *    ([DailySummaryPlacement.BELOW_HEADER]).
 * ۳. اگر حتی عرض کامل زیر هدر نیز برای فونت 8.5sp کافی نباشد (مثلاً مبالغ بسیار بزرگ یا FontScale بالا روی گوشی کوچک)،
 *    اسکرول افقی سبک ([DailySummaryPlacement.BELOW_HEADER_SCROLLABLE]) بدون حذف متن و بدون برش غیرقابل دسترس فعال می‌شود.
 */
internal fun computeDailySummaryAdaptivePlacement(
    inlineStripWidthPx: Float,
    belowHeaderStripWidthPx: Float,
    densityPxPerDp: Float,
    baseSp: Float = DAILY_SUMMARY_BASE_FONT_SP,
    minSp: Float = DAILY_SUMMARY_MIN_READABLE_FONT_SP,
    stepSp: Float = DAILY_SUMMARY_FONT_STEP_SP,
    toggleButtonDp: Float = DAILY_SUMMARY_TOGGLE_BUTTON_DP,
    measurePlacementWidthAtSp: (Float) -> Float,
    measureDisplayWidthAtSp: (Float) -> Float = measurePlacementWidthAtSp
): DailySummaryStripLayoutMetrics {
    val inlinePlacementCheck = computeDailySummaryStripLayout(
        stripTotalWidthPx = inlineStripWidthPx,
        densityPxPerDp = densityPxPerDp,
        baseSp = baseSp,
        minSp = minSp,
        stepSp = stepSp,
        toggleButtonDp = toggleButtonDp,
        measureTotalWidthAtSp = measurePlacementWidthAtSp
    )

    if (inlinePlacementCheck.fitsWithoutOverflow) {
        val inlineDisplayMetrics = if (measureDisplayWidthAtSp === measurePlacementWidthAtSp) {
            inlinePlacementCheck
        } else {
            computeDailySummaryStripLayout(
                stripTotalWidthPx = inlineStripWidthPx,
                densityPxPerDp = densityPxPerDp,
                baseSp = baseSp,
                minSp = minSp,
                stepSp = stepSp,
                toggleButtonDp = toggleButtonDp,
                measureTotalWidthAtSp = measureDisplayWidthAtSp
            )
        }
        return inlineDisplayMetrics.copy(
            placement = DailySummaryPlacement.INLINE_IN_HEADER,
            isHorizontallyScrollable = !inlineDisplayMetrics.fitsWithoutOverflow,
            inlineAvailableWidthPx = inlineStripWidthPx
        )
    }

    val belowDisplayMetrics = computeDailySummaryStripLayout(
        stripTotalWidthPx = belowHeaderStripWidthPx,
        densityPxPerDp = densityPxPerDp,
        baseSp = baseSp,
        minSp = minSp,
        stepSp = stepSp,
        toggleButtonDp = toggleButtonDp,
        measureTotalWidthAtSp = measureDisplayWidthAtSp
    )
    val needsHorizontalScroll = !belowDisplayMetrics.fitsWithoutOverflow
    return belowDisplayMetrics.copy(
        placement = if (needsHorizontalScroll) {
            DailySummaryPlacement.BELOW_HEADER_SCROLLABLE
        } else {
            DailySummaryPlacement.BELOW_HEADER
        },
        isHorizontallyScrollable = needsHorizontalScroll,
        inlineAvailableWidthPx = inlineStripWidthPx
    )
}

private data class PreparedDailySummarySegments(
    val sales: AnnotatedString,
    val purchase: AnnotatedString,
    val profit: AnnotatedString,
    val cheques: AnnotatedString
) {
    fun asList(): List<AnnotatedString> = listOf(sales, purchase, profit, cheques)
}

@Composable
private fun rememberPreparedDailySummarySegments(
    loadState: DailyStoreSummaryLoadState,
    isHidden: Boolean,
    colors: AppColors
): PreparedDailySummarySegments {
    val titleColor = colors.textSecondary
    val valueNeutralColor = colors.textPrimary
    val mutedNeutralColor = colors.textSecondary
    val profitGreenColor = if (colors.isDark) EmeraldGlow else Color(0xFF047857)
    val lossRedColor = if (colors.isDark) Color(0xFFF87171) else Color(0xFFDC2626)
    val chequeWarnColor = if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFB45309)

    return remember(loadState, isHidden, titleColor, valueNeutralColor, mutedNeutralColor, profitGreenColor, lossRedColor, chequeWarnColor) {
        val salesValueText: String
        val purchaseValueText: String
        val profitValueText: String
        val chequesValueText: String
        val salesValueColor: Color
        val purchaseValueColor: Color
        val profitValueColor: Color
        val chequesValueColor: Color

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

        PreparedDailySummarySegments(
            sales = buildSummarySegment("فروش امروز: ", salesValueText, titleColor, salesValueColor),
            purchase = buildSummarySegment("خرید امروز: ", purchaseValueText, titleColor, purchaseValueColor),
            profit = buildSummarySegment("سود و زیان امروز: ", profitValueText, titleColor, profitValueColor),
            cheques = buildSummarySegment("سررسید چک‌ها: ", chequesValueText, titleColor, chequesValueColor)
        )
    }
}

private fun measureSegmentsWidthPx(
    segments: List<AnnotatedString>,
    textMeasurer: TextMeasurer,
    baseLocalTextStyle: TextStyle,
    fontSizeSp: Float
): Float {
    val style = baseLocalTextStyle.copy(
        fontSize = fontSizeSp.sp,
        textDirection = TextDirection.ContentOrRtl
    )
    var totalPx = 0f
    for (seg in segments) {
        totalPx += textMeasurer.measure(
            text = seg,
            style = style,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        ).size.width.toFloat()
    }
    return totalPx
}

/**
 * میزبان ایزوله‌شده هدر و نوار خلاصه روزانه فقط در حالت Landscape:
 * - تنها یک Collector برای [GoldCalculatorViewModel.dailyStoreSummaryFlow] و یک State در بالای شاخه جایگاه نگه می‌دارد؛
 *   بنابراین جابه‌جایی بین ردیف هدر و ردیف مستقل زیر هدر هیچ Collector تکراری، State تکراری یا کوئری اضافه‌ای تولید نمی‌کند.
 * - با اندازه‌گیری واقعی عرض آیکون‌های هدر، عرض قابل استفاده محتوای اصلی، عرض متن‌ها و FontScale
 *   تصمیم می‌گیرد نوار در کنار آلارم اخبار بماند یا به ردیف مستقل زیر AppHeader منتقل شود.
 * - برای جلوگیری از پرش بصری هنگام زدن دکمه مخفی/نمایش اعداد، جایگاه (درون هدر یا زیر هدر) در حالت Ready
 *   بر اساس عرض واقعی متن‌های غیرمخفی ثابت می‌ماند.
 */
@Composable
fun LandscapeAppHeaderWithDailySummary(
    viewModel: GoldCalculatorViewModel,
    isCollectionActive: Boolean,
    header: @Composable (
        leadingLandscapeContent: (@Composable RowScope.() -> Unit)?,
        onTrailingActionsWidthChanged: (Int) -> Unit
    ) -> Unit,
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

    val colors = LocalAppColors.current
    val density = LocalDensity.current
    val baseLocalTextStyle = LocalTextStyle.current
    val textMeasurer = rememberTextMeasurer()

    val displaySegments = rememberPreparedDailySummarySegments(
        loadState = loadState,
        isHidden = isNumbersHidden,
        colors = colors
    )
    // برای ثبات جایگاه هنگام مخفی/نمایش کردن اعداد، در وضعیت Ready عرض متن واقعی (غیرمخفی) مبنای تصمیم جایگاه قرار می‌گیرد
    val placementReferenceSegments = if (isNumbersHidden && loadState is DailyStoreSummaryLoadState.Ready) {
        rememberPreparedDailySummarySegments(
            loadState = loadState,
            isHidden = false,
            colors = colors
        )
    } else {
        displaySegments
    }

    var measuredTrailingActionsWidthPx by remember(density.density) { mutableIntStateOf(0) }
    val onTrailingMeasured = remember {
        { widthPx: Int ->
            if (widthPx > 0 && widthPx != measuredTrailingActionsWidthPx) {
                measuredTrailingActionsWidthPx = widthPx
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val fullContentWidthPx = with(density) { maxWidth.toPx() }
        val defaultActionsWidthPx = with(density) { APP_HEADER_DEFAULT_TRAILING_ACTIONS_DP.dp.toPx() }
        val effectiveActionsWidthPx = if (measuredTrailingActionsWidthPx > 0) {
            measuredTrailingActionsWidthPx.toFloat()
        } else {
            defaultActionsWidthPx
        }
        val headerChromeExtraPx = with(density) { APP_HEADER_INLINE_PADDING_AND_GAP_DP.dp.toPx() }
        val inlineStripWidthPx = (fullContentWidthPx - effectiveActionsWidthPx - headerChromeExtraPx).coerceAtLeast(1f)
        val belowHeaderStripWidthPx = (
            fullContentWidthPx - with(density) { (DAILY_SUMMARY_BELOW_HEADER_HORIZONTAL_PADDING_DP * 2f).dp.toPx() }
        ).coerceAtLeast(1f)

        val adaptiveMetrics = remember(
            displaySegments,
            placementReferenceSegments,
            inlineStripWidthPx,
            belowHeaderStripWidthPx,
            density.density,
            density.fontScale,
            baseLocalTextStyle.fontFamily
        ) {
            val placementList = placementReferenceSegments.asList()
            val displayList = displaySegments.asList()
            val measurePlacement: (Float) -> Float = { sp ->
                measureSegmentsWidthPx(placementList, textMeasurer, baseLocalTextStyle, sp)
            }
            val measureDisplay: (Float) -> Float = if (placementReferenceSegments === displaySegments) {
                measurePlacement
            } else {
                { sp -> measureSegmentsWidthPx(displayList, textMeasurer, baseLocalTextStyle, sp) }
            }
            computeDailySummaryAdaptivePlacement(
                inlineStripWidthPx = inlineStripWidthPx,
                belowHeaderStripWidthPx = belowHeaderStripWidthPx,
                densityPxPerDp = density.density,
                baseSp = DAILY_SUMMARY_BASE_FONT_SP,
                minSp = DAILY_SUMMARY_MIN_READABLE_FONT_SP,
                stepSp = DAILY_SUMMARY_FONT_STEP_SP,
                toggleButtonDp = DAILY_SUMMARY_TOGGLE_BUTTON_DP,
                measurePlacementWidthAtSp = measurePlacement,
                measureDisplayWidthAtSp = measureDisplay
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            if (adaptiveMetrics.placement == DailySummaryPlacement.INLINE_IN_HEADER) {
                header(
                    {
                        DailyStoreSummaryStripInternal(
                            isHidden = summaryUiState.isNumbersHidden,
                            segments = displaySegments,
                            precomputedMetrics = adaptiveMetrics,
                            onToggleHideNumbers = onToggleHide,
                            modifier = Modifier.weight(1f)
                        )
                    },
                    onTrailingMeasured
                )
            } else {
                header(null, onTrailingMeasured)
                DailyStoreSummaryStripInternal(
                    isHidden = summaryUiState.isNumbersHidden,
                    segments = displaySegments,
                    precomputedMetrics = adaptiveMetrics,
                    onToggleHideNumbers = onToggleHide,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = DAILY_SUMMARY_BELOW_HEADER_HORIZONTAL_PADDING_DP.dp,
                            vertical = 2.dp
                        )
                )
            }
        }
    }
}

/**
 * نوار بسیار سبک، مینیمال و غیرتعاملی خلاصه روزانه فروشگاه (فقط برای Landscape).
 *
 * چهار لیبل غیرقابل کلیک در یک ردیف افقی با کاهش مرحله‌ای فاصله‌ها و سپس تنظیم داینامیک اندازه فونت
 * در بازه خوانا (11.5sp تا 8.5sp)، به همراه دکمه مخفی/نمایش اعداد و اسکرول افقی سبک در صورت کمبود فضای شدید.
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
    val segments = rememberPreparedDailySummarySegments(
        loadState = uiState.loadState,
        isHidden = uiState.isNumbersHidden,
        colors = colors
    )

    DailyStoreSummaryStripInternal(
        isHidden = uiState.isNumbersHidden,
        segments = segments,
        precomputedMetrics = null,
        onToggleHideNumbers = onToggleHideNumbers,
        modifier = modifier
    )
}

@Composable
private fun DailyStoreSummaryStripInternal(
    isHidden: Boolean,
    segments: PreparedDailySummarySegments,
    precomputedMetrics: DailySummaryStripLayoutMetrics?,
    onToggleHideNumbers: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val density = LocalDensity.current
    val baseLocalTextStyle = LocalTextStyle.current
    val layoutProbe = LocalDailySummaryLayoutProbe.current
    val textMeasurer = rememberTextMeasurer()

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
            .border(0.75.dp, stripBorder, stripShape),
        contentAlignment = Alignment.CenterStart
    ) {
        val stripTotalWidthPx = with(density) { maxWidth.toPx() }
        val toggleButtonSizeDp = DAILY_SUMMARY_TOGGLE_BUTTON_DP.dp

        val layoutMetrics = remember(
            segments,
            precomputedMetrics,
            stripTotalWidthPx,
            density.density,
            density.fontScale,
            baseLocalTextStyle.fontFamily
        ) {
            if (precomputedMetrics != null && abs(precomputedMetrics.stripTotalWidthPx - stripTotalWidthPx) <= 1.5f) {
                precomputedMetrics
            } else {
                val segmentList = segments.asList()
                val computed = computeDailySummaryStripLayout(
                    stripTotalWidthPx = stripTotalWidthPx,
                    densityPxPerDp = density.density,
                    baseSp = DAILY_SUMMARY_BASE_FONT_SP,
                    minSp = DAILY_SUMMARY_MIN_READABLE_FONT_SP,
                    stepSp = DAILY_SUMMARY_FONT_STEP_SP,
                    toggleButtonDp = DAILY_SUMMARY_TOGGLE_BUTTON_DP
                ) { candidateSp ->
                    measureSegmentsWidthPx(segmentList, textMeasurer, baseLocalTextStyle, candidateSp)
                }
                val needsScroll = !computed.fitsWithoutOverflow
                val resolvedPlacement = when {
                    precomputedMetrics == null -> {
                        if (needsScroll) DailySummaryPlacement.BELOW_HEADER_SCROLLABLE else DailySummaryPlacement.INLINE_IN_HEADER
                    }
                    precomputedMetrics.placement == DailySummaryPlacement.INLINE_IN_HEADER -> DailySummaryPlacement.INLINE_IN_HEADER
                    needsScroll -> DailySummaryPlacement.BELOW_HEADER_SCROLLABLE
                    else -> DailySummaryPlacement.BELOW_HEADER
                }
                computed.copy(
                    placement = resolvedPlacement,
                    isHorizontallyScrollable = needsScroll,
                    inlineAvailableWidthPx = precomputedMetrics?.inlineAvailableWidthPx ?: stripTotalWidthPx
                )
            }
        }
        layoutProbe?.onLayoutComputed(layoutMetrics)

        val tier = layoutMetrics.spacingTier
        val fittedFontSizeSp = layoutMetrics.fontSizeSp
        val labelTextStyle = remember(fittedFontSizeSp, baseLocalTextStyle.fontFamily) {
            baseLocalTextStyle.copy(
                fontSize = fittedFontSizeSp.sp,
                lineHeight = (fittedFontSizeSp * 1.25f).sp,
                textDirection = TextDirection.ContentOrRtl
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tier.horizontalPaddingDp.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(tier.itemGapDp.dp)
        ) {
            // تنها عنصر تعاملی نوار: دکمه مینیمال مخفی/نمایش اعداد (همیشه در دسترس و بدون تغییر ساختار)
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

            if (layoutMetrics.isHorizontallyScrollable) {
                val horizontalScrollState = rememberScrollState()
                layoutProbe?.onHorizontalScrollBounds(
                    maxScrollPx = horizontalScrollState.maxValue,
                    currentScrollPx = horizontalScrollState.value
                )
                // اسکرول افقی سبک و صرفاً دستی (بدون انیمیشن و بدون اسکرول خودکار) به‌عنوان راهکار نهایی
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(horizontalScrollState)
                        .testTag("daily_summary_horizontal_scroll"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(tier.itemGapDp.dp)
                ) {
                    DailySummaryFourLabelsContent(
                        segments = segments,
                        labelTextStyle = labelTextStyle,
                        dividerColor = dividerColor,
                        dividerWidthDp = tier.dividerWidthDp,
                        layoutProbe = layoutProbe
                    )
                }
            } else {
                DailySummaryFourLabelsContent(
                    segments = segments,
                    labelTextStyle = labelTextStyle,
                    dividerColor = dividerColor,
                    dividerWidthDp = tier.dividerWidthDp,
                    layoutProbe = layoutProbe
                )
            }
        }
    }
}

@Composable
private fun DailySummaryFourLabelsContent(
    segments: PreparedDailySummarySegments,
    labelTextStyle: TextStyle,
    dividerColor: Color,
    dividerWidthDp: Float,
    layoutProbe: DailySummaryLayoutProbe?
) {
    // ۴ لیبل صرفاً اطلاعاتی (بدون clickable، بدون Navigation و بدون Dialog)
    Text(
        text = segments.sales,
        style = labelTextStyle,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { result -> layoutProbe?.onLabelTextLayout("daily_summary_sales_label", result) },
        modifier = Modifier.testTag("daily_summary_sales_label")
    )

    SummaryHairlineDivider(color = dividerColor, widthDp = dividerWidthDp)

    Text(
        text = segments.purchase,
        style = labelTextStyle,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { result -> layoutProbe?.onLabelTextLayout("daily_summary_purchase_label", result) },
        modifier = Modifier.testTag("daily_summary_purchase_label")
    )

    SummaryHairlineDivider(color = dividerColor, widthDp = dividerWidthDp)

    Text(
        text = segments.profit,
        style = labelTextStyle,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { result -> layoutProbe?.onLabelTextLayout("daily_summary_profit_label", result) },
        modifier = Modifier.testTag("daily_summary_profit_label")
    )

    SummaryHairlineDivider(color = dividerColor, widthDp = dividerWidthDp)

    Text(
        text = segments.cheques,
        style = labelTextStyle,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { result -> layoutProbe?.onLabelTextLayout("daily_summary_cheques_label", result) },
        modifier = Modifier.testTag("daily_summary_cheques_label")
    )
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
private fun SummaryHairlineDivider(color: Color, widthDp: Float = 1f) {
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .height(13.dp)
            .background(color)
    )
}
