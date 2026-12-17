package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

internal const val CALC_INPUT_PORTRAIT_SPACING_DP: Float = 10f
internal const val CALC_INPUT_LANDSCAPE_TABLET_SPACING_DP: Float = 8f

// حاشیه افقی پیش‌فرض کارت CalculationInputCardSection در حالت غیر-LandscapeTablet:
// 16dp*2 پدینگ بیرونی + 12dp*2 پدینگ داخلی کارت = 56dp (فقط به‌عنوان تخمین فریم اول قبل از onSizeChanged)
internal const val CALC_INPUT_PORTRAIT_CARD_CHROME_DP: Float = 56f

// حداقل عرض قابل‌قبول هر تکست‌باکس = کروم ثابت (پدینگ داخلی + آیکون‌ها/دکمه‌ها) + فضای متن متناسب با FontScale:
// در FontScale=1.0 -> 42.5 + 110 = 152.5dp (۴ ستون از 640dp مفید، ۳ ستون از 500dp مفید)
// در FontScale=1.15 -> 169.0dp (۴ ستون از 706dp مفید، ۳ ستون از 527dp مفید)
// در FontScale=1.30 -> 185.5dp (۴ ستون از 772dp مفید، ۳ ستون از 576.5dp مفید)
internal const val CALC_INPUT_MIN_FIELD_FIXED_CHROME_DP: Float = 42.5f
internal const val CALC_INPUT_MIN_FIELD_BASE_TEXT_DP: Float = 110f
internal const val CALC_INPUT_PORTRAIT_TABLET_3COL_MIN_USABLE_DP: Float = 500f
internal const val CALC_INPUT_PORTRAIT_TABLET_MAX_COLUMNS: Int = 4

internal data class CalcInputFieldItem(
    val id: String,
    val content: @Composable (Modifier) -> Unit
)

internal data class CalcInputGridLayoutMetrics(
    val usableWidthDp: Float,
    val fontScale: Float,
    val isTabletPortrait: Boolean,
    val isLandscapeTablet: Boolean,
    val columnCount: Int,
    val spacingDp: Float,
    val itemCount: Int,
    val rowSizes: List<Int>,
    val columnComputeCount: Int = 0
)

/**
 * پروب غیرتهاجمی برای تست‌های خودکار جهت بررسی عرض مفید واقعی کارت، تعداد ستون‌ها
 * و عدم محاسبه غیرضروری هنگام تغییر مقادیر ورودی (پیش‌فرض null در نسخه تولید).
 */
internal interface CalcInputGridLayoutProbe {
    fun onLayoutComputed(metrics: CalcInputGridLayoutMetrics) {}
}

internal val LocalCalcInputGridLayoutProbe = staticCompositionLocalOf<CalcInputGridLayoutProbe?> { null }

internal fun computeCalcInputMinFieldWidthDp(fontScale: Float): Float {
    val effectiveScale = fontScale.coerceAtLeast(1f)
    return CALC_INPUT_MIN_FIELD_FIXED_CHROME_DP + (CALC_INPUT_MIN_FIELD_BASE_TEXT_DP * effectiveScale)
}

/**
 * تابع Pure تعیین تعداد ستون‌های فیلدهای ورودی کارت «مشخصات و قیمت طلا»:
 * - Landscape تبلت: همان ۴ ستون فعلی (بدون تغییر).
 * - گوشی (Portrait یا Landscape کوچک): همان ۲ ستون فعلی (بدون تغییر).
 * - تبلت Portrait (smallestScreenWidthDp >= 600): بر اساس عرض مفید واقعی داخل کارت و FontScale
 *   بین ۲، ۳ یا ۴ ستون انتخاب می‌شود.
 */
internal fun computeCalcInputGridColumns(
    usableWidthDp: Float,
    isTabletPortrait: Boolean,
    isLandscapeTablet: Boolean,
    fontScale: Float = 1f,
    spacingDp: Float = CALC_INPUT_PORTRAIT_SPACING_DP
): Int {
    if (isLandscapeTablet) return CALC_INPUT_PORTRAIT_TABLET_MAX_COLUMNS
    if (!isTabletPortrait) return 2
    if (usableWidthDp <= 0f || usableWidthDp.isNaN() || usableWidthDp.isInfinite()) return 2

    val minFieldDp = computeCalcInputMinFieldWidthDp(fontScale)
    val fourColRequiredDp = (4f * minFieldDp) + (3f * spacingDp)
    val threeColRequiredDp = maxOf(
        CALC_INPUT_PORTRAIT_TABLET_3COL_MIN_USABLE_DP,
        (3f * minFieldDp) + (2f * spacingDp)
    )

    return when {
        usableWidthDp >= fourColRequiredDp -> CALC_INPUT_PORTRAIT_TABLET_MAX_COLUMNS
        usableWidthDp >= threeColRequiredDp -> 3
        else -> 2
    }
}

/**
 * شبکه سبک Row/Column برای چیدمان فیلدهای «وزن گرم طلا» تا «تخفیف مشتری» در CalculationInputCardSection.
 * - بدون SubcomposeLayout / BoxWithConstraints (کاملاً سازگار با IntrinsicSize.Min در Landscape تبلت).
 * - بدون LazyVerticalGrid، بدون اسکرول تو‌در‌تو و بدون انیمیشن تغییر ستون.
 * - عرض مفید واقعی داخل کارت از طریق onSizeChanged اندازه‌گیری می‌شود و محاسبه تعداد ستون‌ها فقط به
 *   (usableWidthDp, isTabletPortrait, isLandscapeTablet, fontScale) وابسته است و با تغییر مقادیر عددی
 *   ورودی دوباره محاسبه نمی‌شود.
 * - در Portrait تبلت، ردیف آخر با هر تعداد فیلد (کمتر از تعداد ستون‌ها) به‌صورت مساوی کل عرض ردیف را پر می‌کند.
 * - در گوشی و Landscape، رفتار قبلی دقیقاً بدون تغییر حفظ می‌شود.
 */
@Composable
internal fun CalcInputAdaptiveGrid(
    items: List<CalcInputFieldItem>,
    isTabletPortrait: Boolean,
    isLandscapeTablet: Boolean,
    afterFirstRowContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val layoutProbe = LocalCalcInputGridLayoutProbe.current
    val computeCounter = remember { intArrayOf(0) }
    var measuredWidthPx by remember { mutableIntStateOf(0) }

    val usableWidthDp = if (measuredWidthPx > 0 && density.density > 0f) {
        measuredWidthPx / density.density
    } else {
        (configuration.screenWidthDp.toFloat() - CALC_INPUT_PORTRAIT_CARD_CHROME_DP).coerceAtLeast(1f)
    }

    val spacingDp = if (isLandscapeTablet) {
        CALC_INPUT_LANDSCAPE_TABLET_SPACING_DP
    } else {
        CALC_INPUT_PORTRAIT_SPACING_DP
    }

    val columnCount = remember(usableWidthDp, isTabletPortrait, isLandscapeTablet, density.fontScale, spacingDp) {
        computeCounter[0] += 1
        computeCalcInputGridColumns(
            usableWidthDp = usableWidthDp,
            isTabletPortrait = isTabletPortrait,
            isLandscapeTablet = isLandscapeTablet,
            fontScale = density.fontScale,
            spacingDp = spacingDp
        )
    }

    val rows = items.chunked(columnCount)
    if (layoutProbe != null) {
        layoutProbe.onLayoutComputed(
            CalcInputGridLayoutMetrics(
                usableWidthDp = usableWidthDp,
                fontScale = density.fontScale,
                isTabletPortrait = isTabletPortrait,
                isLandscapeTablet = isLandscapeTablet,
                columnCount = columnCount,
                spacingDp = spacingDp,
                itemCount = items.size,
                rowSizes = rows.map { it.size },
                columnComputeCount = computeCounter[0]
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { size ->
                if (size.width > 0 && size.width != measuredWidthPx) {
                    measuredWidthPx = size.width
                }
            },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEachIndexed { rowIndex, rowFields ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_input_row_$rowIndex"),
                horizontalArrangement = Arrangement.spacedBy(spacingDp.dp)
            ) {
                when {
                    isLandscapeTablet -> {
                        rowFields.forEach { field ->
                            key(field.id) {
                                field.content(
                                    Modifier
                                        .weight(1f)
                                        .testTag("calc_input_slot_${field.id}")
                                )
                            }
                        }
                        if (rowFields.size < columnCount) {
                            repeat(columnCount - rowFields.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    isTabletPortrait -> {
                        // در Portrait تبلت، تمام فیلدهای هر ردیف (از جمله ردیف آخرِ ناقص)
                        // بدون خانه خالی یا Spacer اضافی، به‌صورت مساوی کل عرض ردیف را پر می‌کنند.
                        rowFields.forEach { field ->
                            key(field.id) {
                                field.content(
                                    Modifier
                                        .weight(1f)
                                        .testTag("calc_input_slot_${field.id}")
                                )
                            }
                        }
                    }
                    else -> {
                        // گوشی Portrait و Landscape کوچک: دقیقاً همان رفتار ۲ تایی فعلی بدون تغییر
                        if (rowFields.size == 2) {
                            key(rowFields[0].id) {
                                rowFields[0].content(
                                    Modifier
                                        .weight(1f)
                                        .testTag("calc_input_slot_${rowFields[0].id}")
                                )
                            }
                            key(rowFields[1].id) {
                                rowFields[1].content(
                                    Modifier
                                        .weight(1f)
                                        .testTag("calc_input_slot_${rowFields[1].id}")
                                )
                            }
                        } else {
                            key(rowFields[0].id) {
                                rowFields[0].content(
                                    Modifier
                                        .fillMaxWidth()
                                        .testTag("calc_input_slot_${rowFields[0].id}")
                                )
                            }
                        }
                    }
                }
            }

            if (rowIndex == 0 && afterFirstRowContent != null) {
                afterFirstRowContent()
            }
        }
    }
}
