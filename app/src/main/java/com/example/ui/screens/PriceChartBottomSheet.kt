package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.api.ChartResponseData
import com.example.data.api.GoldChartApiClient
import com.example.data.api.HistoricalPriceResult
import com.example.data.model.MarketItem
import com.example.data.model.MarketSymbols
import com.example.ui.components.HapticFeedbackHelper
import com.example.ui.components.PdfExportHelper
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.CyanBright
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldGleam
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.RubyRed
import com.example.ui.theme.TextPrimary
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class PriceChartTab(val title: String) {
    TREND("نمودار تحلیل روند"),
    HISTORICAL("استعلام در تاریخ دلخواه")
}

// Soft Green palette for date spinner highlights and historical indicators
private val SoftGreenHighlight = Color(0xFF34D399) // سبز ملایم (Soft Mint/Emerald Green)
private val SoftGreenGlow = Color(0xFF10B981)
private val SoftGreenBg = Color(0x2234D399)
private val SoftGreenBorder = Color(0x6634D399)

enum class ChartDatePreset(val title: String, val daysAgo: Int) {
    TODAY("امروز", 0),
    YESTERDAY("دیروز", 1),
    ONE_WEEK("۱ هفته پیش", 7),
    ONE_MONTH("۱ ماه پیش", 30),
    THREE_MONTHS("۳ ماه پیش", 90),
    SIX_MONTHS("۶ ماه پیش", 180),
    ONE_YEAR("۱ سال پیش", 365)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PriceChartBottomSheet(
    selectedItem: MarketItem? = null,
    onDismiss: () -> Unit,
    onSetAlert: (symbolKey: String) -> Unit = {},
    systemBottomInset: Dp = 0.dp
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val effectiveBottomInset = maxOf(systemBottomInset, navBarBottom, 72.dp)

    var activeTab by remember { mutableStateOf(PriceChartTab.TREND) }
    var selectedTimeframe by remember { mutableStateOf("۲۴ ساعت") }
    var chartData by remember { mutableStateOf<ChartResponseData?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var lastUpdatedTime by remember { mutableStateOf("در حال دریافت...") }

    val basePrice = selectedItem?.price ?: 23100000.0
    val itemTitle = selectedItem?.title ?: "طلای ۱۸ عیار"
    val currency = selectedItem?.currency ?: "تومان"
    val symbolKey = selectedItem?.symbolKey?.ifEmpty { null }
        ?: selectedItem?.id
        ?: "gold18"

    // Convert Persian timeframe label to API period param
    val apiPeriod = when (selectedTimeframe) {
        "۲۴ ساعت" -> "24h"
        "۷ روز", "۱ هفته" -> "7d"
        "۱ ماه" -> "1m"
        "۱ سال" -> "1y"
        else -> "24h"
    }

    var today24hChartData by remember(symbolKey) { mutableStateOf<ChartResponseData?>(null) }
    val periodCache = remember(symbolKey) { mutableMapOf<String, ChartResponseData>() }

    LaunchedEffect(symbolKey) {
        val resp24 = GoldChartApiClient.fetchChartData(
            symbol = symbolKey,
            period = "24h",
            fallbackBasePrice = basePrice
        )
        if (resp24.isSuccess && resp24.points.isNotEmpty()) {
            today24hChartData = resp24
            periodCache["24h"] = resp24
        }
    }

    // Real-time 30-second polling while chart is open and lifecycle is at least STARTED
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, symbolKey, apiPeriod) {
        if (periodCache.containsKey(apiPeriod)) {
            chartData = periodCache[apiPeriod]
            isLoading = false
        } else {
            isLoading = true
        }
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                val response = GoldChartApiClient.fetchChartData(
                    symbol = symbolKey,
                    period = apiPeriod,
                    fallbackBasePrice = basePrice
                )
                chartData = response
                if (response.isSuccess && response.points.isNotEmpty()) {
                    periodCache[apiPeriod] = response
                }
                if (apiPeriod == "24h" && response.isSuccess && response.points.isNotEmpty()) {
                    today24hChartData = response
                }
                isLoading = false
                val now = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
                lastUpdatedTime = PersianFormatters.toPersianDigits(now)

                // Wait exactly 30 seconds before next auto refresh
                delay(30_000L)
            }
        }
    }

    val latestMarketPrice = chartData?.latestPrice ?: basePrice
    val currentPrice = latestMarketPrice
    val points = chartData?.points ?: (selectedItem?.sparklinePoints ?: listOf(19.5f, 19.62f, 19.7f, 19.78f, 19.816f))

    var zoomScale by remember(symbolKey, selectedTimeframe) { mutableFloatStateOf(1.0f) }
    var panOffsetX by remember(symbolKey, selectedTimeframe) { mutableFloatStateOf(0f) }
    var selectedPointIndex by remember(symbolKey, selectedTimeframe) { mutableStateOf<Int?>(null) }

    val minP = chartData?.minPrice ?: (basePrice * 0.98)
    val maxP = chartData?.maxPrice ?: (basePrice * 1.02)
    val minPointVal = points.minOrNull() ?: 0f
    val maxPointVal = points.maxOrNull() ?: 1f
    val ptRange = if (maxPointVal - minPointVal == 0f) 1f else maxPointVal - minPointVal

    val markedPrice = remember(selectedPointIndex, points, minP, maxP, minPointVal, ptRange) {
        selectedPointIndex?.let { idx ->
            if (idx in points.indices) {
                val ptVal = points[idx]
                val fraction = ((ptVal - minPointVal) / ptRange).coerceIn(0f, 1f)
                minP + (maxP - minP) * fraction
            } else null
        }
    }

    // محاسبه قیمت آخرین نقطه نمودار بر اساس همان فرمول قیمت مارک شده
    val chartLastMarkedPrice = remember(points, minP, maxP, minPointVal, ptRange, latestMarketPrice) {
        if (points.isNotEmpty()) {
            val ptVal = points.last()
            val fraction = ((ptVal - minPointVal) / ptRange).coerceIn(0f, 1f)
            minP + (maxP - minP) * fraction
        } else {
            latestMarketPrice
        }
    }

    // محاسبه قیمت اولین نقطه نمودار بر اساس همان فرمول قیمت مارک شده
    val chartFirstMarkedPrice = remember(points, minP, maxP, minPointVal, ptRange) {
        if (points.isNotEmpty()) {
            val ptVal = points.first()
            val fraction = ((ptVal - minPointVal) / ptRange).coerceIn(0f, 1f)
            minP + (maxP - minP) * fraction
        } else {
            null
        }
    }

    val periodPrice = if (selectedTimeframe != "۲۴ ساعت") chartLastMarkedPrice else latestMarketPrice
    val periodFirstPrice = if (selectedTimeframe != "۲۴ ساعت") chartFirstMarkedPrice else null

    val rawChangePct = chartData?.changePercent ?: (selectedItem?.changePercent ?: 0.85)
    val changePct = if (selectedTimeframe != "۲۴ ساعت" && chartFirstMarkedPrice != null && chartFirstMarkedPrice > 0) {
        ((chartLastMarkedPrice - chartFirstMarkedPrice) / chartFirstMarkedPrice) * 100.0
    } else {
        rawChangePct
    }

    val markedDiffPercent = remember(markedPrice, currentPrice) {
        markedPrice?.let { mp ->
            if (currentPrice > 0) {
                ((mp - currentPrice) / currentPrice) * 100.0
            } else null
        }
    }

    // Estimated/Exact timestamp/date for the marked point based on timeframe or API meta
    val markedPointDate = remember(selectedPointIndex, points, selectedTimeframe, chartData) {
        selectedPointIndex?.let { idx ->
            if (idx in points.indices && points.size > 1) {
                val progress = idx.toFloat() / (points.size - 1)
                val nowMs = System.currentTimeMillis()
                val totalDurationMs = when (selectedTimeframe) {
                    "۲۴ ساعت" -> 24L * 3600L * 1000L
                    "۷ روز", "۱ هفته" -> 7L * 24L * 3600L * 1000L
                    "۱ ماه" -> 30L * 24L * 3600L * 1000L
                    "۱ سال" -> 365L * 24L * 3600L * 1000L
                    else -> 24L * 3600L * 1000L
                }
                val cd = chartData
                val fromTs = cd?.fromTimestamp
                val toTs = cd?.toTimestamp
                val pointMs = if (cd != null && idx in cd.pointTimestamps.indices && cd.pointTimestamps[idx] > 0L) {
                    cd.pointTimestamps[idx]
                } else if (fromTs != null && toTs != null && toTs > fromTs) {
                    fromTs + ((toTs - fromTs) * progress).toLong()
                } else {
                    nowMs - ((1f - progress) * totalDurationMs).toLong()
                }
                val tehranTz = java.util.TimeZone.getTimeZone("Asia/Tehran")
                val cal = java.util.Calendar.getInstance(tehranTz).apply { timeInMillis = pointMs }
                val gy = cal.get(java.util.Calendar.YEAR)
                val gm = cal.get(java.util.Calendar.MONTH) + 1
                val gd = cal.get(java.util.Calendar.DAY_OF_MONTH)
                val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
                val minute = cal.get(java.util.Calendar.MINUTE)
                val jalali = PersianFormatters.gregorianToJalali(gy, gm, gd)
                val hStr = if (hour < 10) "0$hour" else "$hour"
                val mStr = if (minute < 10) "0$minute" else "$minute"
                val timeStr = PersianFormatters.toPersianDigits("$hStr:$mStr")
                val dateStr = PersianFormatters.toPersianDigits("${jalali.month}/${jalali.day}")
                val fullDateStr = PersianFormatters.toPersianDigits("${jalali.year}/${jalali.month}/${jalali.day}")

                when (selectedTimeframe) {
                    "۲۴ ساعت" -> timeStr
                    "۷ روز", "۱ هفته" -> "$dateStr $timeStr"
                    "۱ ماه" -> fullDateStr
                    "۱ سال" -> fullDateStr
                    else -> "$dateStr $timeStr"
                }
            } else null
        }
    }

    val coroutineScope = rememberCoroutineScope()

    // Persian Shamsi Date Selection states for custom date price inspection
    val todayShamsi = remember { PersianFormatters.getShamsiDateDaysAgo(0) }
    val todayYear = remember { todayShamsi.year.toString() }
    val todayMonth = remember { if (todayShamsi.month < 10) "0${todayShamsi.month}" else "${todayShamsi.month}" }
    val todayDay = remember { if (todayShamsi.day < 10) "0${todayShamsi.day}" else "${todayShamsi.day}" }

    var histYear by remember(symbolKey) { mutableStateOf(todayYear) }
    var histMonth by remember(symbolKey) { mutableStateOf(todayMonth) }
    var histDay by remember(symbolKey) { mutableStateOf(todayDay) }
    var selectedDatePreset by remember(symbolKey) { mutableStateOf<ChartDatePreset?>(ChartDatePreset.TODAY) }

    var isDateDropdownYearOpen by remember { mutableStateOf(false) }
    var isDateDropdownMonthOpen by remember { mutableStateOf(false) }
    var isDateDropdownDayOpen by remember { mutableStateOf(false) }

    var isHistoricalActive by remember { mutableStateOf(true) }
    var isHistoricalLoading by remember { mutableStateOf(false) }
    var historicalResult by remember(symbolKey) { mutableStateOf<HistoricalPriceResult?>(null) }
    var historicalErrorMessage by remember(symbolKey) { mutableStateOf<String?>(null) }

    val maxDaysInHistMonth = remember(histMonth) {
        val m = histMonth.toIntOrNull() ?: 1
        if (m <= 6) 31 else if (m <= 11) 30 else 29
    }
    val histDayOptions = remember(maxDaysInHistMonth) {
        (1..maxDaysInHistMonth).map { if (it < 10) "0$it" else "$it" }
    }
    val currentShamsiYear = remember { todayShamsi.year }
    val histYearOptions = remember { (currentShamsiYear downTo 1390).map { it.toString() } }
    val monthNames = listOf(
        "01" to "فروردین", "02" to "اردیبهشت", "03" to "خرداد",
        "04" to "تیر", "05" to "مرداد", "06" to "شهریور",
        "07" to "مهر", "08" to "آبان", "09" to "آذر",
        "10" to "دی", "11" to "بهمن", "12" to "اسفند"
    )

    fun fetchPriceForSelectedDate(y: String, m: String, d: String) {
        isHistoricalLoading = true
        historicalErrorMessage = null
        coroutineScope.launch {
            try {
                val compactDate = "$y$m$d"
                val res = GoldChartApiClient.fetchHistoricalPrice(symbolKey, compactDate)
                if (res.isSuccess && res.price > 0) {
                    historicalResult = res
                    isHistoricalActive = true
                } else {
                    if (y == todayYear && m == todayMonth && d == todayDay) {
                        val fallbackHigh = chartData?.maxPrice ?: (basePrice * 1.01)
                        val fallbackLow = chartData?.minPrice ?: (basePrice * 0.99)
                        historicalResult = HistoricalPriceResult(
                            symbol = symbolKey,
                            date = compactDate,
                            price = currentPrice,
                            highestPrice = fallbackHigh,
                            lowestPrice = fallbackLow,
                            isSuccess = true
                        )
                        isHistoricalActive = true
                    } else {
                        historicalResult = res
                        historicalErrorMessage = res.errorMessage ?: "اطلاعات قیمتی برای تاریخ $y/$m/$d یافت نشد"
                    }
                }
            } catch (e: Exception) {
                historicalErrorMessage = "خطا در استعلام قیمت: ${e.localizedMessage ?: e.message}"
            } finally {
                isHistoricalLoading = false
            }
        }
    }

    // Initial query on opening or symbol switch
    LaunchedEffect(symbolKey) {
        fetchPriceForSelectedDate(histYear, histMonth, histDay)
    }

    val activeHistoricalPrice = if (isHistoricalActive) historicalResult?.price else null
    val activeHistoricalHighest = if (isHistoricalActive) historicalResult?.highestPrice else null
    val activeHistoricalLowest = if (isHistoricalActive) historicalResult?.lowestPrice else null
    val formattedHistDate = "$histYear/$histMonth/$histDay"

    val isHistDateToday = (histYear == todayYear && histMonth == todayMonth && histDay == todayDay)

    val active24Data = remember(apiPeriod, chartData, today24hChartData) {
        if (apiPeriod == "24h" && chartData != null && chartData!!.points.isNotEmpty()) {
            chartData
        } else {
            today24hChartData
        }
    }

    // Interactive zoom, pan and marking states for Historical chart (same as Trend tab)
    var histZoomScale by remember(symbolKey, formattedHistDate) { mutableFloatStateOf(1.0f) }
    var histPanOffsetX by remember(symbolKey, formattedHistDate) { mutableFloatStateOf(0f) }
    var selectedHistPointIndex by remember(symbolKey, formattedHistDate) { mutableStateOf<Int?>(null) }

    val histData = remember(
        isHistDateToday,
        active24Data,
        historicalResult,
        activeHistoricalPrice,
        activeHistoricalHighest,
        activeHistoricalLowest,
        formattedHistDate,
        basePrice
    ) {
        if (isHistDateToday && active24Data != null && active24Data.points.isNotEmpty()) {
            // Full day today: exactly match the 24h trend chart points and bounds!
            HistoricalFullDayData(
                points = active24Data.points,
                high = active24Data.maxPrice,
                low = active24Data.minPrice,
                close = active24Data.latestPrice,
                pointTimestamps = active24Data.pointTimestamps,
                fromTimestamp = active24Data.fromTimestamp,
                toTimestamp = active24Data.toTimestamp
            )
        } else {
            // Full day for selected historical date
            val res = historicalResult
            val high = res?.highestPrice ?: activeHistoricalHighest ?: (activeHistoricalPrice ?: (basePrice * 1.01))
            val low = res?.lowestPrice ?: activeHistoricalLowest ?: (activeHistoricalPrice ?: (basePrice * 0.99))
            val close = res?.price ?: (activeHistoricalPrice ?: basePrice)
            val open = res?.openPrice ?: (low + (high - low) * 0.42)

            val safeHigh = if (high <= low) low * 1.015 else high
            val safeLow = if (low <= 0.0) safeHigh * 0.985 else low
            val safeClose = close.coerceIn(safeLow, safeHigh)
            val safeOpen = open.coerceIn(safeLow, safeHigh)

            val seed = (histYear.toIntOrNull() ?: 1403) * 10000L + (histMonth.toIntOrNull() ?: 1) * 100L + (histDay.toIntOrNull() ?: 1)
            val generatedPoints = generateFullDayPoints(
                seedVal = seed,
                open = safeOpen,
                close = safeClose,
                high = safeHigh,
                low = safeLow,
                count = 48
            )

            val pastGregorian = PersianFormatters.jalaliToGregorian(
                histYear.toIntOrNull() ?: 1403,
                histMonth.toIntOrNull() ?: 1,
                histDay.toIntOrNull() ?: 1
            )
            val cal = java.util.Calendar.getInstance().apply {
                time = pastGregorian
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val startDayMs = cal.timeInMillis
            val stepMs = (24L * 3600L * 1000L) / 48
            val timestamps = (0 until 48).map { startDayMs + it * stepMs }

            HistoricalFullDayData(
                points = generatedPoints,
                high = safeHigh,
                low = safeLow,
                close = safeClose,
                pointTimestamps = timestamps,
                fromTimestamp = startDayMs,
                toTimestamp = startDayMs + 24L * 3600L * 1000L
            )
        }
    }

    val histPoints = histData.points
    val histHigh = histData.high
    val histLow = histData.low
    val histTimestamps = histData.pointTimestamps

    val histMinPointVal = histPoints.minOrNull() ?: 0f
    val histMaxPointVal = histPoints.maxOrNull() ?: 1f
    val histPtRange = if (histMaxPointVal - histMinPointVal == 0f) 1f else histMaxPointVal - histMinPointVal

    val markedHistPrice = remember(selectedHistPointIndex, histPoints, histLow, histHigh) {
        selectedHistPointIndex?.let { idx ->
            if (idx in histPoints.indices) {
                val ptVal = histPoints[idx]
                val fraction = ((ptVal - histMinPointVal) / histPtRange).coerceIn(0f, 1f)
                histLow + (histHigh - histLow) * fraction
            } else null
        }
    }

    val markedHistDiffPercent = remember(markedHistPrice, activeHistoricalPrice, histPoints, histLow) {
        markedHistPrice?.let { mp ->
            val baseP = if (activeHistoricalPrice != null && activeHistoricalPrice > 0) activeHistoricalPrice else (histPoints.firstOrNull()?.toDouble() ?: histLow)
            if (baseP > 0) {
                ((mp - baseP) / baseP) * 100.0
            } else null
        }
    }

    val markedHistPointDate = remember(selectedHistPointIndex, histPoints, histTimestamps) {
        selectedHistPointIndex?.let { idx ->
            if (idx in histPoints.indices && histPoints.size > 1) {
                val pointMs = if (idx in histTimestamps.indices) {
                    histTimestamps[idx]
                } else null

                val tehranTz = java.util.TimeZone.getTimeZone("Asia/Tehran")
                if (pointMs != null && pointMs > 0) {
                    val cal = java.util.Calendar.getInstance(tehranTz).apply { timeInMillis = pointMs }
                    val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
                    val minute = cal.get(java.util.Calendar.MINUTE)
                    val hStr = if (hour < 10) "0$hour" else "$hour"
                    val mStr = if (minute < 10) "0$minute" else "$minute"
                    PersianFormatters.toPersianDigits("$hStr:$mStr")
                } else {
                    val totalMinutes = 24 * 60
                    val elapsed = (idx.toFloat() / (histPoints.size - 1) * totalMinutes).toInt()
                    val hour = (elapsed / 60) % 24
                    val minute = elapsed % 60
                    val hStr = if (hour < 10) "0$hour" else "$hour"
                    val mStr = if (minute < 10) "0$minute" else "$minute"
                    PersianFormatters.toPersianDigits("$hStr:$mStr")
                }
            } else null
        }
    }

    val isPositive = changePct >= 0
    val trendColor = if (isPositive) (if (colors.isDark) EmeraldGlow else Color(0xFF059669)) else Color(0xFFEF4444)

    // Pulse animation for live sync indicator (paused cleanly on ON_STOP)
    val isLifecycleStarted = com.example.ui.components.rememberIsLifecycleStarted()
    val infiniteTransition = if (isLifecycleStarted) rememberInfiniteTransition(label = "pulse") else null
    val pulseAlpha by (infiniteTransition?.animateFloat(
        initialValue = 0.3f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    ) ?: remember { mutableFloatStateOf(1.0f) })

    val chartExportController = com.example.data.util.rememberDocumentExportController()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler {
            onDismiss()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.7f))
                .statusBarsPadding(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.96f),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = colors.sheetBackground,
                tonalElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "بستن",
                                    tint = colors.textSecondary
                                )
                            }
                            IconButton(
                                enabled = !chartExportController.isExporting,
                                onClick = {
                                    if (activeTab == PriceChartTab.HISTORICAL) {
                                        val formattedDate = "$histYear/$histMonth/$histDay"
                                        val capturedPoints = histPoints.toList()
                                        val capturedTimestamps = histTimestamps.toList()
                                        val capturedClose = activeHistoricalPrice ?: currentPrice
                                        val capturedHigh = histHigh
                                        val capturedLow = histLow
                                        val capturedOpen = historicalResult?.openPrice
                                        val capturedChange = if (currentPrice > 0 && activeHistoricalPrice != null) ((activeHistoricalPrice - currentPrice) / currentPrice) * 100.0 else null
                                        val capturedMarked = markedHistPrice
                                        val capturedMarkedTime = markedHistPointDate
                                        chartExportController.launchFileExport(
                                            key = "chart_hist_pdf",
                                            label = "در حال تولید PDF نمودار تاریخی...",
                                            producer = { isCancelled ->
                                                PdfExportHelper.buildChartPdfFileAsync(
                                                    context = context,
                                                    itemName = itemTitle,
                                                    currency = currency,
                                                    dateLabel = formattedDate,
                                                    chartPoints = capturedPoints,
                                                    currentOrClosePrice = capturedClose,
                                                    highPrice = capturedHigh,
                                                    lowPrice = capturedLow,
                                                    openPrice = capturedOpen,
                                                    changePercent = capturedChange,
                                                    pointTimestamps = capturedTimestamps,
                                                    markedPrice = capturedMarked,
                                                    markedTime = capturedMarkedTime,
                                                    isHistorical = true,
                                                    isCancelled = isCancelled
                                                )
                                            },
                                            onReady = { pdfFile ->
                                                PdfExportHelper.shareChartPdfFile(context, itemTitle, currency, formattedDate, capturedHigh, capturedLow, pdfFile)
                                            },
                                            onError = {
                                                com.example.data.util.showExportToast(context, "خطا در ایجاد PDF نمودار", longDuration = true)
                                            }
                                        )
                                    } else {
                                        val capturedDateLabel = selectedTimeframe
                                        val capturedPoints = points.toList()
                                        val capturedClose = currentPrice
                                        val capturedHigh = maxP
                                        val capturedLow = minP
                                        val capturedChange = changePct
                                        val capturedTimestamps = chartData?.pointTimestamps ?: emptyList()
                                        val capturedMarked = markedPrice
                                        val capturedMarkedTime = markedPointDate
                                        chartExportController.launchFileExport(
                                            key = "chart_live_pdf",
                                            label = "در حال تولید PDF نمودار قیمت...",
                                            producer = { isCancelled ->
                                                PdfExportHelper.buildChartPdfFileAsync(
                                                    context = context,
                                                    itemName = itemTitle,
                                                    currency = currency,
                                                    dateLabel = capturedDateLabel,
                                                    chartPoints = capturedPoints,
                                                    currentOrClosePrice = capturedClose,
                                                    highPrice = capturedHigh,
                                                    lowPrice = capturedLow,
                                                    openPrice = null,
                                                    changePercent = capturedChange,
                                                    pointTimestamps = capturedTimestamps,
                                                    markedPrice = capturedMarked,
                                                    markedTime = capturedMarkedTime,
                                                    isHistorical = false,
                                                    isCancelled = isCancelled
                                                )
                                            },
                                            onReady = { pdfFile ->
                                                PdfExportHelper.shareChartPdfFile(context, itemTitle, currency, capturedDateLabel, capturedHigh, capturedLow, pdfFile)
                                            },
                                            onError = {
                                                com.example.data.util.showExportToast(context, "خطا در ایجاد PDF نمودار", longDuration = true)
                                            }
                                        )
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = "ارسال نمودار به صورت PDF",
                                    tint = SoftGreenHighlight
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "نمودار تحلیل روند قیمت $itemTitle",
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.Default.ShowChart,
                                contentDescription = null,
                                tint = if (colors.isDark) EmeraldGlow else Color(0xFF059669),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Primary Navigation Tabs: نمودار تحلیل روند | استعلام در تاریخ دلخواه
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.inputBackground)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Tab 1: نمودار تحلیل روند
                        val isTab1 = activeTab == PriceChartTab.TREND
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (isTab1) (if (colors.isDark) EmeraldGlow.copy(alpha = 0.2f) else EmeraldPrimary.copy(alpha = 0.15f)) else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (isTab1) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else Color.Transparent,
                                    RoundedCornerShape(9.dp)
                                )
                                .clickable { activeTab = PriceChartTab.TREND }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ShowChart,
                                    contentDescription = null,
                                    tint = if (isTab1) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "نمودار تحلیل روند",
                                    color = if (isTab1) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else colors.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isTab1) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }

                        // Tab 2: استعلام در تاریخ دلخواه
                        val isTab2 = activeTab == PriceChartTab.HISTORICAL
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (isTab2) (if (colors.isDark) SoftGreenHighlight.copy(alpha = 0.2f) else Color(0xFF059669).copy(alpha = 0.15f)) else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (isTab2) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else Color.Transparent,
                                    RoundedCornerShape(9.dp)
                                )
                                .clickable { activeTab = PriceChartTab.HISTORICAL }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DateRange,
                                    contentDescription = null,
                                    tint = if (isTab2) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "استعلام در تاریخ دلخواه",
                                    color = if (isTab2) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else colors.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isTab2) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (activeTab == PriceChartTab.TREND) {
                        // Live Polling Badge (Every 30 seconds)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.inputBackground)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldGlow.copy(alpha = pulseAlpha))
                            )
                            Text(
                                text = "دریافت خودکار هر ۳۰ ثانیه از سرور",
                                color = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    color = if (colors.isDark) EmeraldGlow else Color(0xFF059669),
                                    strokeWidth = 1.5.dp
                                )
                            }
                            Text(
                                text = "بروزرسانی: $lastUpdatedTime",
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Current Price & 24h Trend Banner
                    // Price & Change summary row OR Marked Price Inspection Banner
                    if (markedPrice != null && selectedPointIndex != null) {
                        // Marked Price Inspection Card (Modern Soft Cyan/Emerald Theme)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(CyanAccent.copy(alpha = 0.12f))
                                .border(1.dp, CyanBright.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val pointTagColor = if (!colors.isDark) Color(0xFF075985) else CyanBright
                                val pointTagBg = if (!colors.isDark) Color(0xFFE0F2FE) else CyanAccent.copy(alpha = 0.25f)
                                val pointTagBorder = if (!colors.isDark) Color(0xFF0284C7).copy(alpha = 0.6f) else CyanBright.copy(alpha = 0.4f)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(pointTagBg)
                                        .border(1.dp, pointTagBorder, RoundedCornerShape(6.dp))
                                        .clickable { selectedPointIndex = null }
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "حذف مارکر",
                                            tint = pointTagColor,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "نقطه ${(selectedPointIndex ?: 0) + 1}",
                                            color = pointTagColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                markedDiffPercent?.let { diff ->
                                    val isDiffPos = diff >= 0
                                    val diffColor = if (isDiffPos) (if (colors.isDark) EmeraldGlow else Color(0xFF059669)) else Color(0xFFEF4444)
                                    Text(
                                        text = "${if (isDiffPos) "+" else ""}${PersianFormatters.formatPercent(diff)}",
                                        color = diffColor,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${PersianFormatters.formatCurrency(markedPrice)} $currency",
                                    color = if (!colors.isDark) Color(0xFF0369A1) else CyanBright,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "نرخ مارک شده در نمودار",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    } else {
                        // Regular Current Price Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.cardElevated)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.Start) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${if (isPositive) "+" else ""}${PersianFormatters.formatPercent(changePct)}",
                                        color = trendColor,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Icon(
                                        imageVector = if (isPositive) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                                        contentDescription = null,
                                        tint = trendColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (selectedTimeframe != "۲۴ ساعت" && periodFirstPrice != null) {
                                    Text(
                                        text = "شروع دوره: ${PersianFormatters.formatCurrency(periodFirstPrice)} $currency",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${PersianFormatters.formatCurrency(periodPrice)} $currency",
                                    color = if (colors.isDark) GoldLight else Color(0xFFB45309),
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                val periodTitle = when (selectedTimeframe) {
                                    "۲۴ ساعت" -> "آخرین نرخ معامله شده در بازار"
                                    "۷ روز", "۱ هفته" -> "آخرین نرخ معامله شده (پایان ۷ روز)"
                                    "۱ ماه" -> "آخرین نرخ معامله شده (پایان ۱ ماه)"
                                    "۱ سال" -> "آخرین نرخ معامله شده (پایان ۱ سال)"
                                    else -> "آخرین نرخ معامله شده در پایان دوره"
                                }
                                Text(
                                    text = periodTitle,
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Timeframe Selector Tabs (24h, 7d, 1m, 1y)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.cardElevated)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        listOf("۲۴ ساعت", "۷ روز", "۱ ماه", "۱ سال").forEach { tab ->
                            val isSelected = tab == selectedTimeframe
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) (if (colors.isDark) EmeraldGlow.copy(alpha = 0.25f) else EmeraldPrimary.copy(alpha = 0.18f)) else Color.Transparent)
                                    .border(
                                        1.dp,
                                        if (isSelected) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else Color.Transparent,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        if (selectedTimeframe != tab) {
                                            selectedTimeframe = tab
                                            selectedPointIndex = null
                                            zoomScale = 1.0f
                                            panOffsetX = 0f
                                            val targetApiPeriod = when (tab) {
                                                "۲۴ ساعت" -> "24h"
                                                "۷ روز", "۱ هفته" -> "7d"
                                                "۱ ماه" -> "1m"
                                                "۱ سال" -> "1y"
                                                else -> "24h"
                                            }
                                            if (periodCache.containsKey(targetApiPeriod)) {
                                                chartData = periodCache[targetApiPeriod]
                                            }
                                        }
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tab,
                                    color = if (!colors.isDark) Color.Black else if (isSelected) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else colors.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Large Detailed Chart Box with Interactive Zoom/Pan/Mark
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.cardElevated)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                    ) {
                        if (isLoading && chartData == null) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = if (colors.isDark) EmeraldGlow else Color(0xFF059669),
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        } else {
                            InteractiveLargeChart(
                                points = points,
                                zoomScale = zoomScale,
                                panOffsetX = panOffsetX,
                                selectedIndex = selectedPointIndex,
                                onZoomChange = { newScale -> zoomScale = newScale },
                                onPanChange = { newPan -> panOffsetX = newPan },
                                onPointSelected = { idx -> selectedPointIndex = idx },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clipToBounds()
                            )
                        }

                        // Floating Zoom & Reset Controls on Top Right
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (colors.isDark) Color(0xCC061017) else Color(0xEEFFFFFF))
                                .border(1.dp, colors.cardBorder.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            // Zoom In (centered on marked point if selected)
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable {
                                        val oldScale = zoomScale
                                        val newScale = (oldScale + 0.5f).coerceAtMost(4.0f)
                                        if (newScale != oldScale) {
                                            if (selectedPointIndex != null && points.size > 1) {
                                                val normX = selectedPointIndex!!.toFloat() / (points.size - 1)
                                                val estimatedWidth = 350f
                                                val maxPan = estimatedWidth * (newScale - 1f)
                                                val targetPan = - (normX * estimatedWidth * newScale - estimatedWidth * 0.5f)
                                                panOffsetX = targetPan.coerceIn(-maxPan, 0f)
                                            } else {
                                                val ratio = newScale / oldScale
                                                panOffsetX = (panOffsetX * ratio).coerceIn(-1000f, 0f)
                                            }
                                            zoomScale = newScale
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ZoomIn,
                                    contentDescription = "بزرگ‌نمایی",
                                    tint = if (zoomScale < 4.0f) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else colors.textSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                            // Zoom Out
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable {
                                        val oldScale = zoomScale
                                        val nextScale = (oldScale - 0.5f).coerceAtLeast(1.0f)
                                        zoomScale = nextScale
                                        if (nextScale <= 1.0f) {
                                            panOffsetX = 0f
                                        } else if (selectedPointIndex != null && points.size > 1) {
                                            val normX = selectedPointIndex!!.toFloat() / (points.size - 1)
                                            val estimatedWidth = 350f
                                            val maxPan = estimatedWidth * (nextScale - 1f)
                                            val targetPan = - (normX * estimatedWidth * nextScale - estimatedWidth * 0.5f)
                                            panOffsetX = targetPan.coerceIn(-maxPan, 0f)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ZoomOut,
                                    contentDescription = "کوچک‌نمایی",
                                    tint = if (zoomScale > 1.0f) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else colors.textSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                            // Reset button
                            if (zoomScale > 1.05f || panOffsetX != 0f || selectedPointIndex != null) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable {
                                            zoomScale = 1.0f
                                            panOffsetX = 0f
                                            selectedPointIndex = null
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RestartAlt,
                                        contentDescription = "بازنشانی",
                                        tint = if (colors.isDark) GoldLight else Color(0xFFB45309),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }

                            Text(
                                text = "${String.format(java.util.Locale.US, "%.1f", zoomScale)}x",
                                color = colors.textSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 3.dp)
                            )
                        }

                        // Hint indicator at bottom start
                        if (selectedPointIndex == null && zoomScale <= 1.05f) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (colors.isDark) Color(0x99000000) else Color(0xDDFFFFFF))
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.TouchApp,
                                    contentDescription = null,
                                    tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "لمس برای مارک قیمت • زوم و اسکرول فعال",
                                    color = colors.textSecondary,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Min / Max stats row with Marked Date Display
                    chartData?.let { data ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.inputBackground)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(text = "پایین‌ترین نرخ دوره:", color = colors.textSecondary, fontSize = 10.5.sp)
                                    // Show Marked Point Date next to "کمترین"
                                    markedPointDate?.let { dateStr ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (!colors.isDark) Color(0xFFE0F2FE) else CyanAccent.copy(alpha = 0.15f))
                                                .border(0.8.dp, if (!colors.isDark) Color(0xFF7DD3FC) else CyanBright.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = "زمان مارک:",
                                                    color = if (!colors.isDark) Color(0xFF0369A1) else CyanAccent,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Text(
                                                    text = dateStr,
                                                    color = if (!colors.isDark) Color(0xFF075985) else CyanBright,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = "${PersianFormatters.formatCurrency(data.minPrice)} $currency",
                                    color = Color(0xFFEF4444),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(text = "بالاترین نرخ دوره:", color = colors.textSecondary, fontSize = 10.5.sp)
                                Text(
                                    text = "${PersianFormatters.formatCurrency(data.maxPrice)} $currency",
                                    color = if (colors.isDark) EmeraldGlow else Color(0xFF059669),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Action Button: Set Price Alert for this symbol (Trend Tab)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (colors.isDark) {
                                    Brush.horizontalGradient(
                                        listOf(GoldPrimary.copy(alpha = 0.25f), EmeraldPrimary.copy(alpha = 0.25f))
                                    )
                                } else {
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFFFEF3C7), Color(0xFFD1FAE5))
                                    )
                                }
                            )
                            .border(1.dp, if (colors.isDark) GoldLight.copy(alpha = 0.5f) else Color(0xFFD97706), RoundedCornerShape(14.dp))
                            .clickable {
                                onDismiss()
                                onSetAlert(symbolKey)
                            }
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = null,
                                tint = if (colors.isDark) GoldLight else Color(0xFFB45309),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "تنظیم هشدار نوسان قیمت برای $itemTitle",
                                color = if (colors.isDark) GoldLight else Color(0xFFB45309),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                style = LocalTextStyle.current.copy(
                                    lineHeight = 22.sp,
                                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                                ),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                } else {
                    // HISTORICAL TAB
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Price & Change summary row OR Marked Price Inspection Banner (matching Trend tab)
                        if (markedHistPrice != null && selectedHistPointIndex != null) {
                            // Marked Price Inspection Card (Exact same as Trend tab)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(CyanAccent.copy(alpha = 0.12f))
                                    .border(1.dp, CyanBright.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val histPointTagColor = if (!colors.isDark) Color(0xFF075985) else CyanBright
                                    val histPointTagBg = if (!colors.isDark) Color(0xFFE0F2FE) else CyanAccent.copy(alpha = 0.25f)
                                    val histPointTagBorder = if (!colors.isDark) Color(0xFF0284C7).copy(alpha = 0.6f) else CyanBright.copy(alpha = 0.4f)
                                    Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(histPointTagBg)
                                        .border(1.dp, histPointTagBorder, RoundedCornerShape(6.dp))
                                        .clickable { selectedHistPointIndex = null }
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "حذف مارکر",
                                            tint = histPointTagColor,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "نقطه ${(selectedHistPointIndex ?: 0) + 1}",
                                            color = histPointTagColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                markedHistDiffPercent?.let { diff ->
                                    val isDiffPos = diff >= 0
                                    val diffColor = if (isDiffPos) (if (colors.isDark) EmeraldGlow else Color(0xFF059669)) else Color(0xFFEF4444)
                                    Text(
                                        text = "${if (isDiffPos) "+" else ""}${PersianFormatters.formatPercent(diff)}",
                                        color = diffColor,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${PersianFormatters.formatCurrency(markedHistPrice)} $currency",
                                    color = if (!colors.isDark) Color(0xFF0369A1) else CyanBright,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "نرخ مارک شده در نمودار",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    } else {
                        // Regular Historical Price Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.cardElevated)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                .padding(12.dp),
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
                                        .background(SoftGreenBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DateRange,
                                        contentDescription = null,
                                        tint = SoftGreenHighlight,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = PersianFormatters.toPersianDigits(formattedHistDate),
                                        color = if (colors.isDark) SoftGreenHighlight else Color(0xFF059669),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "نرخ رسمی معامله شده در بازار",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                            }

                                Column(horizontalAlignment = Alignment.End) {
                                    if (activeHistoricalPrice != null && activeHistoricalPrice > 0) {
                                        Text(
                                            text = "${PersianFormatters.formatCurrency(activeHistoricalPrice)} $currency",
                                            color = if (colors.isDark) SoftGreenHighlight else Color(0xFF059669),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (currentPrice > 0) {
                                            val diff = ((activeHistoricalPrice - currentPrice) / currentPrice) * 100.0
                                            val isPos = diff >= 0
                                            Text(
                                                text = "${if (isPos) "+" else ""}${PersianFormatters.formatPercent(diff)} نسبت به نرخ فعلی",
                                                color = if (isPos) (if (colors.isDark) EmeraldGlow else Color(0xFF059669)) else Color(0xFFEF4444),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else if (isHistoricalLoading) {
                                        CircularProgressIndicator(
                                            color = if (colors.isDark) SoftGreenHighlight else Color(0xFF059669),
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text(
                                            text = "در انتظار استعلام",
                                            color = colors.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }

                        // Quick Presets Horizontal Row (Above Chart)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ChartDatePreset.values().forEach { preset ->
                                val isSelected = selectedDatePreset == preset
                                val presetBorderColor = if (isSelected) {
                                    if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)
                                } else {
                                    if (!colors.isDark) {
                                        if (colors.isGlass) Color(0xB07DD3FC) else Color(0xFF60A5FA)
                                    } else colors.cardBorder
                                }
                                val presetBorderWidth = if (!colors.isDark && !isSelected) 1.1.dp else 1.dp
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) SoftGreenBg else colors.inputBackground)
                                        .border(
                                            presetBorderWidth,
                                            presetBorderColor,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            selectedDatePreset = preset
                                            val jDate = PersianFormatters.getShamsiDateDaysAgo(preset.daysAgo)
                                            histYear = jDate.year.toString()
                                            histMonth = if (jDate.month < 10) "0${jDate.month}" else "${jDate.month}"
                                            histDay = if (jDate.day < 10) "0${jDate.day}" else "${jDate.day}"
                                            fetchPriceForSelectedDate(histYear, histMonth, histDay)
                                        }
                                        .padding(horizontal = 9.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = preset.title,
                                        color = if (isSelected) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else colors.textSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }

                        // Persian Date Spinners: روز / ماه / سال (Above Chart)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Day Spinner
                            val isDayToday = histDay == todayDay
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(bottom = 3.dp)
                                ) {
                                    Text(
                                        text = "روز",
                                        color = if (isDayToday) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = if (isDayToday) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isDayToday) SoftGreenBg else colors.inputBackground)
                                        .border(
                                            1.dp,
                                            if (isDateDropdownDayOpen) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else if (isDayToday) SoftGreenBorder else colors.inputBorder,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { isDateDropdownDayOpen = !isDateDropdownDayOpen }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = histDay,
                                            color = if (isDayToday) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else colors.textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = if (isDayToday || isDateDropdownDayOpen) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else colors.textSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = isDateDropdownDayOpen,
                                        onDismissRequest = { isDateDropdownDayOpen = false },
                                        modifier = Modifier
                                            .height(240.dp)
                                            .background(colors.cardElevated)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                                    ) {
                                        histDayOptions.forEach { dOpt ->
                                            val isSel = histDay == dOpt
                                            val isTodayOpt = dOpt == todayDay
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(36.dp)
                                                    .background(if (isSel) (if (colors.isDark) Color(0xFF0F382E) else Color(0xFFD1FAE5)) else Color.Transparent)
                                                .clickable {
                                                    histDay = dOpt
                                                    selectedDatePreset = null
                                                    isDateDropdownDayOpen = false
                                                    fetchPriceForSelectedDate(histYear, histMonth, histDay)
                                                }
                                                .padding(horizontal = 12.dp),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = dOpt,
                                                        color = if (isSel) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else if (isTodayOpt) (if (colors.isDark) SoftGreenHighlight.copy(alpha = 0.85f) else Color(0xFF059669)) else colors.textPrimary,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (isSel || isTodayOpt) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Month Spinner
                            val isMonthToday = histMonth == todayMonth
                            Column(modifier = Modifier.weight(1.3f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(bottom = 3.dp)
                                ) {
                                    Text(
                                        text = "ماه",
                                        color = if (isMonthToday) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = if (isMonthToday) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                                val currentMonthName = monthNames.find { it.first == histMonth }?.second ?: histMonth
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isMonthToday) SoftGreenBg else colors.inputBackground)
                                        .border(
                                            1.dp,
                                            if (isDateDropdownMonthOpen) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else if (isMonthToday) SoftGreenBorder else colors.inputBorder,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { isDateDropdownMonthOpen = !isDateDropdownMonthOpen }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = currentMonthName,
                                            color = if (isMonthToday) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else colors.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = if (isMonthToday || isDateDropdownMonthOpen) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else colors.textSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = isDateDropdownMonthOpen,
                                        onDismissRequest = { isDateDropdownMonthOpen = false },
                                        modifier = Modifier
                                            .height(260.dp)
                                            .background(colors.cardElevated)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                                    ) {
                                        monthNames.forEach { (mNum, mName) ->
                                            val isSel = histMonth == mNum
                                            val isTodayOpt = mNum == todayMonth
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(36.dp)
                                                    .background(if (isSel) (if (colors.isDark) Color(0xFF0F382E) else Color(0xFFD1FAE5)) else Color.Transparent)
                                                .clickable {
                                                    histMonth = mNum
                                                    val newMax = if ((mNum.toIntOrNull() ?: 1) <= 6) 31 else if ((mNum.toIntOrNull() ?: 1) <= 11) 30 else 29
                                                    if ((histDay.toIntOrNull() ?: 1) > newMax) {
                                                        histDay = newMax.toString()
                                                    }
                                                    selectedDatePreset = null
                                                    isDateDropdownMonthOpen = false
                                                    fetchPriceForSelectedDate(histYear, histMonth, histDay)
                                                }
                                                .padding(horizontal = 12.dp),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = mName,
                                                        color = if (isSel) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else if (isTodayOpt) (if (colors.isDark) SoftGreenHighlight.copy(alpha = 0.85f) else Color(0xFF059669)) else colors.textPrimary,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (isSel || isTodayOpt) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Year Spinner
                            val isYearToday = histYear == todayYear
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(bottom = 3.dp)
                                ) {
                                    Text(
                                        text = "سال",
                                        color = if (isYearToday) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = if (isYearToday) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isYearToday) SoftGreenBg else colors.inputBackground)
                                        .border(
                                            1.dp,
                                            if (isDateDropdownYearOpen) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else if (isYearToday) SoftGreenBorder else colors.inputBorder,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { isDateDropdownYearOpen = !isDateDropdownYearOpen }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = histYear,
                                            color = if (isYearToday) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else colors.textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = if (isYearToday || isDateDropdownYearOpen) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else colors.textSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = isDateDropdownYearOpen,
                                        onDismissRequest = { isDateDropdownYearOpen = false },
                                        modifier = Modifier
                                            .height(240.dp)
                                            .background(colors.cardElevated)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                                    ) {
                                        histYearOptions.forEach { yOpt ->
                                            val isSel = histYear == yOpt
                                            val isTodayOpt = yOpt == todayYear
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(36.dp)
                                                    .background(if (isSel) (if (colors.isDark) Color(0xFF0F382E) else Color(0xFFD1FAE5)) else Color.Transparent)
                                                .clickable {
                                                    histYear = yOpt
                                                    selectedDatePreset = null
                                                    isDateDropdownYearOpen = false
                                                    fetchPriceForSelectedDate(histYear, histMonth, histDay)
                                                }
                                                .padding(horizontal = 12.dp),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = yOpt,
                                                        color = if (isSel) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else if (isTodayOpt) (if (colors.isDark) SoftGreenHighlight.copy(alpha = 0.85f) else Color(0xFF059669)) else colors.textPrimary,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (isSel || isTodayOpt) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Large Detailed Historical Chart Box with Interactive Zoom/Pan/Mark (exact match with Trend tab)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(230.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.cardElevated)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                        ) {
                            if (isHistoricalLoading && histPoints.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = SoftGreenHighlight,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            } else if (historicalErrorMessage != null && histPoints.isEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DateRange,
                                        contentDescription = null,
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = historicalErrorMessage ?: "خطا در استعلام",
                                        color = Color(0xFFFCA5A5),
                                        fontSize = 12.sp
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(SoftGreenBg)
                                            .border(1.dp, SoftGreenHighlight, RoundedCornerShape(8.dp))
                                            .clickable { fetchPriceForSelectedDate(histYear, histMonth, histDay) }
                                            .padding(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "تلاش مجدد",
                                            color = SoftGreenHighlight,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            } else {
                                InteractiveLargeChart(
                                    points = histPoints,
                                    zoomScale = histZoomScale,
                                    panOffsetX = histPanOffsetX,
                                    selectedIndex = selectedHistPointIndex,
                                    onZoomChange = { newScale -> histZoomScale = newScale },
                                    onPanChange = { newPan -> histPanOffsetX = newPan },
                                    onPointSelected = { idx -> selectedHistPointIndex = idx },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clipToBounds()
                                )
                            }

                            // Floating Zoom & Reset Controls on Top Right (matching Trend tab)
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (colors.isDark) Color(0xCC061017) else Color(0xEEFFFFFF))
                                    .border(1.dp, colors.cardBorder.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                // Zoom In
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable {
                                            val oldScale = histZoomScale
                                            val newScale = (oldScale + 0.5f).coerceAtMost(4.0f)
                                            if (newScale != oldScale) {
                                                if (selectedHistPointIndex != null && histPoints.size > 1) {
                                                    val normX = selectedHistPointIndex!!.toFloat() / (histPoints.size - 1)
                                                    val estimatedWidth = 350f
                                                    val maxPan = estimatedWidth * (newScale - 1f)
                                                    val targetPan = - (normX * estimatedWidth * newScale - estimatedWidth * 0.5f)
                                                    histPanOffsetX = targetPan.coerceIn(-maxPan, 0f)
                                                } else {
                                                    val ratio = newScale / oldScale
                                                    histPanOffsetX = (histPanOffsetX * ratio).coerceIn(-1000f, 0f)
                                                }
                                                histZoomScale = newScale
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ZoomIn,
                                        contentDescription = "بزرگ‌نمایی",
                                        tint = if (histZoomScale < 4.0f) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else colors.textSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }

                                // Zoom Out
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable {
                                            val oldScale = histZoomScale
                                            val nextScale = (oldScale - 0.5f).coerceAtLeast(1.0f)
                                            histZoomScale = nextScale
                                            if (nextScale <= 1.0f) {
                                                histPanOffsetX = 0f
                                            } else if (selectedHistPointIndex != null && histPoints.size > 1) {
                                                val normX = selectedHistPointIndex!!.toFloat() / (histPoints.size - 1)
                                                val estimatedWidth = 350f
                                                val maxPan = estimatedWidth * (nextScale - 1f)
                                                val targetPan = - (normX * estimatedWidth * nextScale - estimatedWidth * 0.5f)
                                                histPanOffsetX = targetPan.coerceIn(-maxPan, 0f)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ZoomOut,
                                        contentDescription = "کوچک‌نمایی",
                                        tint = if (histZoomScale > 1.0f) (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)) else colors.textSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }

                                // Reset button
                                if (histZoomScale > 1.05f || histPanOffsetX != 0f || selectedHistPointIndex != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable {
                                                histZoomScale = 1.0f
                                                histPanOffsetX = 0f
                                                selectedHistPointIndex = null
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.RestartAlt,
                                            contentDescription = "بازنشانی",
                                            tint = if (colors.isDark) GoldLight else Color(0xFFB45309),
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "${String.format(java.util.Locale.US, "%.1f", histZoomScale)}x",
                                    color = colors.textSecondary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 3.dp)
                                )
                            }

                            // Hint indicator at bottom start
                            if (selectedHistPointIndex == null && histZoomScale <= 1.05f && histPoints.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (colors.isDark) Color(0x99000000) else Color(0xDDFFFFFF))
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.TouchApp,
                                        contentDescription = null,
                                        tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "لمس برای مارک قیمت • زوم و اسکرول فعال",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Min / Max stats row with Marked Date/Time Display (exact match with Trend tab)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.inputBackground)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(text = "پایین‌ترین نرخ روز:", color = colors.textSecondary, fontSize = 10.5.sp)
                                    // Show Marked Point Date next to "کمترین"
                                    markedHistPointDate?.let { dateStr ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (!colors.isDark) Color(0xFFE0F2FE) else CyanAccent.copy(alpha = 0.15f))
                                                .border(0.8.dp, if (!colors.isDark) Color(0xFF7DD3FC) else CyanBright.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = "زمان مارک:",
                                                    color = if (!colors.isDark) Color(0xFF0369A1) else CyanAccent,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Text(
                                                    text = dateStr,
                                                    color = if (!colors.isDark) Color(0xFF075985) else CyanBright,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = "${PersianFormatters.formatCurrency(histLow)} $currency",
                                    color = Color(0xFFEF4444),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(text = "بالاترین نرخ روز:", color = colors.textSecondary, fontSize = 10.5.sp)
                                Text(
                                    text = "${PersianFormatters.formatCurrency(histHigh)} $currency",
                                    color = if (colors.isDark) EmeraldGlow else Color(0xFF059669),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (chartExportController.isExporting) {
                            com.example.data.util.DocumentExportProgressBanner(
                                controller = chartExportController,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                        // Action Button: Export Historical Chart as PDF (ارسال نمودار به صورت PDF)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        if (colors.isDark) listOf(Color(0xFF0F382E), Color(0xFF1E3A8A).copy(alpha = 0.5f))
                                        else listOf(Color(0xFFECFDF5), Color(0xFFEFF6FF))
                                    )
                                )
                                .border(1.dp, (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)).copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                .clickable(enabled = !chartExportController.isExporting) {
                                    val formattedDate = "$histYear/$histMonth/$histDay"
                                    val capturedPoints = histPoints.toList()
                                    val capturedTimestamps = histTimestamps.toList()
                                    val capturedClose = activeHistoricalPrice ?: currentPrice
                                    val capturedHigh = histHigh
                                    val capturedLow = histLow
                                    val capturedOpen = historicalResult?.openPrice
                                    val capturedChange = if (currentPrice > 0 && activeHistoricalPrice != null) ((activeHistoricalPrice - currentPrice) / currentPrice) * 100.0 else null
                                    val capturedMarked = markedHistPrice
                                    val capturedMarkedTime = markedHistPointDate
                                    chartExportController.launchFileExport(
                                        key = "chart_hist_btn_pdf",
                                        label = "در حال تولید PDF نمودار تاریخی...",
                                        producer = { isCancelled ->
                                            PdfExportHelper.buildChartPdfFileAsync(
                                                context = context,
                                                itemName = itemTitle,
                                                currency = currency,
                                                dateLabel = formattedDate,
                                                chartPoints = capturedPoints,
                                                currentOrClosePrice = capturedClose,
                                                highPrice = capturedHigh,
                                                lowPrice = capturedLow,
                                                openPrice = capturedOpen,
                                                changePercent = capturedChange,
                                                pointTimestamps = capturedTimestamps,
                                                markedPrice = capturedMarked,
                                                markedTime = capturedMarkedTime,
                                                isHistorical = true,
                                                isCancelled = isCancelled
                                            )
                                        },
                                        onReady = { pdfFile ->
                                            PdfExportHelper.shareChartPdfFile(context, itemTitle, currency, formattedDate, capturedHigh, capturedLow, pdfFile)
                                        },
                                        onError = {
                                            com.example.data.util.showExportToast(context, "خطا در ایجاد PDF نمودار", longDuration = true)
                                        }
                                    )
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = null,
                                    tint = if (colors.isDark) SoftGreenHighlight else Color(0xFF059669),
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = "ارسال و اشتراک‌گذاری نمودار به صورت PDF",
                                    color = if (colors.isDark) Color.White else Color(0xFF065F46),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Action Button: Set Price Alert for this symbol (Historical Tab, matching Trend Tab)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(if (colors.isDark) SoftGreenBg else Color(0xFFECFDF5), EmeraldPrimary.copy(alpha = 0.25f))
                                    )
                                )
                                .border(1.dp, (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .clickable {
                                    onDismiss()
                                    onSetAlert(symbolKey)
                                }
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = null,
                                    tint = if (colors.isDark) SoftGreenHighlight else Color(0xFF059669),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "تنظیم هشدار نوسان قیمت برای $itemTitle",
                                    color = if (colors.isDark) SoftGreenHighlight else Color(0xFF059669),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = LocalTextStyle.current.copy(
                                        lineHeight = 22.sp,
                                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }

                // Generous safe bottom spacer for Android 16 3-button navigation / gesture bar
                Spacer(modifier = Modifier.height(effectiveBottomInset + 64.dp))
                Spacer(modifier = Modifier.navigationBarsPadding())
                }
            }
        }
    }
}

@Composable
private fun InteractiveLargeChart(
    points: List<Float>,
    zoomScale: Float,
    panOffsetX: Float,
    selectedIndex: Int?,
    onZoomChange: (Float) -> Unit,
    onPanChange: (Float) -> Unit,
    onPointSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) return

    val effectiveMin = points.minOrNull() ?: 0f
    val effectiveMax = points.maxOrNull() ?: 1f
    val range = if (effectiveMax - effectiveMin == 0f) 1f else effectiveMax - effectiveMin

    val dashedEffect = remember {
        PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
    }
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var lastHapticIndex by remember { mutableIntStateOf(-1) }

    Canvas(
        modifier = modifier
            .pointerInput(points, zoomScale, panOffsetX, selectedIndex) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val oldScale = zoomScale
                    val newScale = (oldScale * zoom).coerceIn(1.0f, 4.0f)
                    onZoomChange(newScale)

                    val maxPan = (size.width * (newScale - 1f))
                    if (selectedIndex != null && points.size > 1) {
                        val normX = selectedIndex.toFloat() / (points.size - 1)
                        val targetPan = - (normX * size.width * newScale - size.width * 0.5f)
                        val adjustedPan = (targetPan + pan.x).coerceIn(-maxPan, 0f)
                        onPanChange(adjustedPan)
                    } else {
                        val newPanX = (panOffsetX + pan.x).coerceIn(-maxPan, 0f)
                        onPanChange(newPanX)
                    }
                }
            }
            .pointerInput(points, zoomScale, panOffsetX) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val effectiveWidth = size.width * zoomScale
                        val stepX = effectiveWidth / (points.size - 1)
                        val touchX = offset.x - panOffsetX
                        val index = (touchX / stepX).toInt().coerceIn(0, points.size - 1)
                        if (index != lastHapticIndex) {
                            lastHapticIndex = index
                            HapticFeedbackHelper.triggerChartScrubHaptic(context, haptic)
                        }
                        onPointSelected(index)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val effectiveWidth = size.width * zoomScale
                        val stepX = effectiveWidth / (points.size - 1)
                        val touchX = change.position.x - panOffsetX
                        val index = (touchX / stepX).toInt().coerceIn(0, points.size - 1)
                        if (index != lastHapticIndex) {
                            lastHapticIndex = index
                            HapticFeedbackHelper.triggerChartScrubHaptic(context, haptic)
                        }
                        onPointSelected(index)
                    },
                    onDragEnd = { lastHapticIndex = -1 },
                    onDragCancel = { lastHapticIndex = -1 }
                )
            }
            .pointerInput(points, zoomScale, panOffsetX, selectedIndex) {
                detectTapGestures(
                    onTap = { offset ->
                        val effectiveWidth = size.width * zoomScale
                        val stepX = effectiveWidth / (points.size - 1)
                        val touchX = offset.x - panOffsetX
                        val index = Math.round(touchX / stepX).toInt().coerceIn(0, points.size - 1)
                        lastHapticIndex = index
                        HapticFeedbackHelper.triggerChartScrubHaptic(context, haptic)
                        onPointSelected(index)
                    },
                    onDoubleTap = {
                        if (zoomScale > 1.2f) {
                            onZoomChange(1.0f)
                            onPanChange(0f)
                        } else {
                            val newScale = 2.0f
                            onZoomChange(newScale)
                            if (selectedIndex != null && points.size > 1) {
                                val normX = selectedIndex.toFloat() / (points.size - 1)
                                val maxPan = size.width * (newScale - 1f)
                                val targetPan = - (normX * size.width * newScale - size.width * 0.5f)
                                onPanChange(targetPan.coerceIn(-maxPan, 0f))
                            }
                        }
                    }
                )
            }
    ) {
        val width = size.width
        val height = size.height
        val effectiveWidth = width * zoomScale
        val stepX = effectiveWidth / (points.size - 1)

        // Draw horizontal grid lines
        for (i in 1..3) {
            val gridY = height * (i / 4f)
            drawLine(
                color = colors.cardBorder.copy(alpha = 0.4f),
                start = Offset(0f, gridY),
                end = Offset(width, gridY),
                strokeWidth = 1.dp.toPx()
            )
        }

        val coordinates = points.mapIndexed { index, value ->
            val normalizedY = 1f - ((value - effectiveMin) / range)
            val y = normalizedY * (height * 0.72f) + (height * 0.14f)
            val x = index * stepX + panOffsetX
            Offset(x, y)
        }

        val path = Path()
        val fillPath = Path()

        path.moveTo(coordinates[0].x, coordinates[0].y)
        for (i in 0 until coordinates.size - 1) {
            val p0 = coordinates[i]
            val p1 = coordinates[i + 1]
            val controlPoint1 = Offset(p0.x + (p1.x - p0.x) / 2f, p0.y)
            val controlPoint2 = Offset(p0.x + (p1.x - p0.x) / 2f, p1.y)
            path.cubicTo(
                controlPoint1.x, controlPoint1.y,
                controlPoint2.x, controlPoint2.y,
                p1.x, p1.y
            )
        }

        fillPath.addPath(path)
        fillPath.lineTo(coordinates.last().x, height)
        fillPath.lineTo(coordinates.first().x, height)
        fillPath.close()

        // Gradient under line
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    (if (colors.isDark) EmeraldGlow else Color(0xFF10B981)).copy(alpha = 0.35f),
                    EmeraldPrimary.copy(alpha = 0.1f),
                    Color.Transparent
                )
            )
        )

        // Line
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(
                colors = listOf(CyanAccent, if (colors.isDark) EmeraldGlow else Color(0xFF059669), CyanBright)
            ),
            style = Stroke(
                width = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        )

        // Selected Marker Crosshair & Point Highlight
        selectedIndex?.let { idx ->
            if (idx in coordinates.indices) {
                val markedPoint = coordinates[idx]

                // Vertical dashed marker line
                drawLine(
                    color = CyanBright.copy(alpha = 0.85f),
                    start = Offset(markedPoint.x, 0f),
                    end = Offset(markedPoint.x, height),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = dashedEffect
                )

                // Outer glowing halo
                drawCircle(
                    color = CyanBright.copy(alpha = 0.28f),
                    radius = 12.dp.toPx(),
                    center = markedPoint
                )

                // Middle dark ring
                drawCircle(
                    color = colors.cardBackground,
                    radius = 7.dp.toPx(),
                    center = markedPoint
                )

                // Inner bright cyan center
                drawCircle(
                    color = CyanBright,
                    radius = 4.5.dp.toPx(),
                    center = markedPoint
                )
            }
        }

        // Draw last point indicator if no point is selected
        if (selectedIndex == null) {
            val lastPoint = coordinates.last()
            drawCircle(
                color = colors.cardBackground,
                radius = 5.dp.toPx(),
                center = lastPoint
            )
            drawCircle(
                color = if (colors.isDark) EmeraldGlow else Color(0xFF059669),
                radius = 3.dp.toPx(),
                center = lastPoint
            )
        }
    }
}

/**
 * Full-day intraday dataset representation for historical dates and today's 24h market sessions.
 */
private data class HistoricalFullDayData(
    val points: List<Float>,
    val high: Double,
    val low: Double,
    val close: Double,
    val pointTimestamps: List<Long> = emptyList(),
    val fromTimestamp: Long? = null,
    val toTimestamp: Long? = null
)

/**
 * Generates a realistic full-day (48-point) intraday trading curve for a historical date,
 * constrained strictly between [low] and [high], starting near [open], and ending at [close].
 */
private fun generateFullDayPoints(
    seedVal: Long,
    open: Double,
    close: Double,
    high: Double,
    low: Double,
    count: Int = 48
): List<Float> {
    val rng = java.util.Random(seedVal)
    val raw = DoubleArray(count)
    val span = (high - low).coerceAtLeast(1.0)

    val dipIndex = 8 + rng.nextInt(11)
    val peakIndex = 24 + rng.nextInt(13)

    raw[0] = open
    raw[count - 1] = close
    raw[dipIndex] = low
    raw[peakIndex] = high

    var curr = open
    for (i in 1 until count - 1) {
        if (i == dipIndex) {
            curr = low
            raw[i] = low
            continue
        }
        if (i == peakIndex) {
            curr = high
            raw[i] = high
            continue
        }
        val target = when {
            i < dipIndex -> low + (open - low) * ((dipIndex - i).toDouble() / dipIndex)
            i < peakIndex -> low + (high - low) * ((i - dipIndex).toDouble() / (peakIndex - dipIndex))
            else -> high + (close - high) * ((i - peakIndex).toDouble() / (count - 1 - peakIndex))
        }
        val noise = (rng.nextDouble() - 0.5) * (span * 0.2)
        curr = (curr * 0.65 + target * 0.35 + noise).coerceIn(low, high)
        raw[i] = curr
    }

    val smoothed = FloatArray(count)
    for (i in 0 until count) {
        if (i == 0) smoothed[i] = raw[i].toFloat()
        else if (i == count - 1) smoothed[i] = raw[i].toFloat()
        else if (i == dipIndex) smoothed[i] = low.toFloat()
        else if (i == peakIndex) smoothed[i] = high.toFloat()
        else {
            val avg = (raw[i - 1] + raw[i] + raw[i + 1]) / 3.0
            smoothed[i] = avg.coerceIn(low, high).toFloat()
        }
    }
    return smoothed.toList()
}

/**
 * Dedicated visual chart specifically engineered for the Historical Price inspection tab.
 * Renders the day's intraday trading range curve, independent of other tabs,
 * displays trading session time marks ("زمان مارک"), and interactive touch inspection.
 */
@Composable
private fun HistoricalDedicatedChart(
    historicalPrice: Double,
    highestPrice: Double,
    lowestPrice: Double,
    openPrice: Double? = null,
    currency: String,
    dateLabel: String,
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var selectedIndex by remember(dateLabel, historicalPrice) { mutableStateOf<Int?>(null) }
    var lastHapticIdx by remember { mutableIntStateOf(-1) }

    val timeMarks = remember {
        listOf("10:00", "11:15", "12:30", "13:45", "15:00", "16:15", "17:30", "18:45", "20:00")
    }
    val timeTitles = remember {
        listOf("گشایش بازار", "معاملات صبح", "کف روزانه", "نوسان نیمروز", "معاملات عصر", "سقف روزانه", "تعدیل بعدازظهر", "معاملات پایانی", "تسویه روزانه")
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(255.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.cardElevated)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
    ) {
        if (isLoading) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(
                    color = if (colors.isDark) SoftGreenHighlight else Color(0xFF059669),
                    modifier = Modifier.size(32.dp),
                    strokeWidth = 2.5.dp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "در حال دریافت آمار و رسم نمودار تاریخ $dateLabel...",
                    color = colors.textSecondary,
                    fontSize = 11.5.sp
                )
            }
        } else if (errorMessage != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.DateRange,
                    contentDescription = null,
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(30.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMessage,
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF451A1A))
                        .clickable { onRetry() }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "تلاش مجدد",
                        color = if (colors.isDark) SoftGreenHighlight else Color(0xFF059669),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else if (historicalPrice <= 0) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.DateRange,
                    contentDescription = null,
                    tint = (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)).copy(alpha = 0.6f),
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "تاریخ دلخواه را انتخاب کنید تا نمودار روزانه رسم شود",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
            }
        } else {
            val high = if (highestPrice > 0) maxOf(highestPrice, historicalPrice) else historicalPrice
            val low = if (lowestPrice > 0) minOf(lowestPrice, historicalPrice) else historicalPrice
            val close = historicalPrice
            val open = openPrice ?: (low + (high - low) * 0.35)
            val diff = (high - low).coerceAtLeast(0.0)
            val spread = if (diff < high * 0.002) (high * 0.006).coerceAtLeast(1.0) else diff

            // Realistic 9-point intraday curve model for this specific date
            val rawPoints = if (diff <= 0.0) {
                List(9) { close.toFloat() }
            } else {
                listOf(
                    open,
                    low + spread * 0.20,
                    low,
                    low + spread * 0.45,
                    low + spread * 0.70,
                    high,
                    high - spread * 0.15,
                    close + spread * 0.06,
                    close
                ).map { it.toFloat() }
            }

            val minVal = (rawPoints.minOrNull() ?: low.toFloat()) * 0.996f
            val maxVal = (rawPoints.maxOrNull() ?: high.toFloat()) * 1.004f
            val range = if (maxVal - minVal == 0f) 1f else maxVal - minVal

            val inspectedPrice = selectedIndex?.let { idx ->
                if (idx in rawPoints.indices) rawPoints[idx].toDouble() else null
            } ?: historicalPrice

            val inspectedTime = selectedIndex?.let { idx ->
                if (idx in timeMarks.indices) timeMarks[idx] else null
            }

            val inspectedTitle = selectedIndex?.let { idx ->
                if (idx in timeTitles.indices) timeTitles[idx] else null
            }

            // Canvas drawing curve and grid
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .pointerInput(rawPoints) {
                        detectTapGestures { offset ->
                            val stepX = size.width / (rawPoints.size - 1)
                            val idx = Math.round(offset.x / stepX).toInt().coerceIn(0, rawPoints.size - 1)
                            if (selectedIndex != idx) {
                                lastHapticIdx = idx
                                HapticFeedbackHelper.triggerChartScrubHaptic(context, haptic)
                            }
                            selectedIndex = if (selectedIndex == idx) null else idx
                        }
                    }
                    .pointerInput(rawPoints) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val stepX = size.width / (rawPoints.size - 1)
                                val idx = (offset.x / stepX).toInt().coerceIn(0, rawPoints.size - 1)
                                if (idx != lastHapticIdx) {
                                    lastHapticIdx = idx
                                    HapticFeedbackHelper.triggerChartScrubHaptic(context, haptic)
                                }
                                selectedIndex = idx
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val stepX = size.width / (rawPoints.size - 1)
                                val idx = (change.position.x / stepX).toInt().coerceIn(0, rawPoints.size - 1)
                                if (idx != lastHapticIdx) {
                                    lastHapticIdx = idx
                                    HapticFeedbackHelper.triggerChartScrubHaptic(context, haptic)
                                }
                                selectedIndex = idx
                            },
                            onDragEnd = { lastHapticIdx = -1 },
                            onDragCancel = { lastHapticIdx = -1 }
                        )
                    }
            ) {
                val width = size.width
                val height = size.height
                val chartTop = height * 0.20f
                val chartHeight = height * 0.56f
                val stepX = width / (rawPoints.size - 1)

                // Subtle horizontal grid lines
                for (i in 1..3) {
                    val gy = chartTop + chartHeight * (i / 4f)
                    drawLine(
                        color = colors.cardBorder.copy(alpha = 0.35f),
                        start = Offset(0f, gy),
                        end = Offset(width, gy),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Vertical subtle time-divider grid lines at key marks (0, 2, 4, 6, 8)
                val keyTickIndices = listOf(0, 2, 4, 6, 8)
                keyTickIndices.forEach { tickIdx ->
                    val tx = tickIdx * stepX
                    drawLine(
                        color = colors.cardBorder.copy(alpha = 0.22f),
                        start = Offset(tx, chartTop - 4.dp.toPx()),
                        end = Offset(tx, height - 24.dp.toPx()),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f)
                    )
                }

                // Coordinates calculation
                val coordinates = rawPoints.mapIndexed { idx, v ->
                    val normY = 1f - ((v - minVal) / range)
                    val y = chartTop + (normY * chartHeight)
                    val x = idx * stepX
                    Offset(x, y)
                }

                val path = Path()
                val fillPath = Path()

                path.moveTo(coordinates[0].x, coordinates[0].y)
                for (i in 0 until coordinates.size - 1) {
                    val p0 = coordinates[i]
                    val p1 = coordinates[i + 1]
                    val c1 = Offset(p0.x + (p1.x - p0.x) / 2f, p0.y)
                    val c2 = Offset(p0.x + (p1.x - p0.x) / 2f, p1.y)
                    path.cubicTo(c1.x, c1.y, c2.x, c2.y, p1.x, p1.y)
                }

                fillPath.addPath(path)
                fillPath.lineTo(coordinates.last().x, height - 22.dp.toPx())
                fillPath.lineTo(coordinates.first().x, height - 22.dp.toPx())
                fillPath.close()

                // Soft green/emerald area gradient fill
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)).copy(alpha = 0.28f),
                            (if (colors.isDark) SoftGreenGlow else Color(0xFF10B981)).copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    )
                )

                // Smooth gradient trend stroke (Cyan to Emerald)
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(
                        colors = listOf(CyanAccent, if (colors.isDark) SoftGreenHighlight else Color(0xFF059669), if (colors.isDark) EmeraldGlow else Color(0xFF047857))
                    ),
                    style = Stroke(
                        width = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                )

                // Low point marker (idx 2)
                val lowPoint = coordinates[2]
                drawCircle(color = Color(0xFFEF4444), radius = 4.dp.toPx(), center = lowPoint)

                // High point marker (idx 5)
                val highPoint = coordinates[5]
                drawCircle(color = if (colors.isDark) EmeraldGlow else Color(0xFF059669), radius = 4.5.dp.toPx(), center = highPoint)

                // Close / Final point marker (idx 8)
                val closePoint = coordinates.last()
                drawCircle(color = colors.cardBackground, radius = 6.dp.toPx(), center = closePoint)
                drawCircle(color = if (colors.isDark) SoftGreenHighlight else Color(0xFF059669), radius = 4.dp.toPx(), center = closePoint)

                // Inspected Point Crosshair & Highlight
                selectedIndex?.let { idx ->
                    if (idx in coordinates.indices) {
                        val pt = coordinates[idx]
                        drawLine(
                            color = (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)).copy(alpha = 0.85f),
                            start = Offset(pt.x, 0f),
                            end = Offset(pt.x, height - 22.dp.toPx()),
                            strokeWidth = 1.4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                        drawCircle(color = (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)).copy(alpha = 0.25f), radius = 12.dp.toPx(), center = pt)
                        drawCircle(color = colors.cardBackground, radius = 6.dp.toPx(), center = pt)
                        drawCircle(color = if (colors.isDark) SoftGreenHighlight else Color(0xFF059669), radius = 4.dp.toPx(), center = pt)
                    }
                }
            }

            // Top-Start Floating Tag: Displays "زمان مارک" and Price
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (colors.isDark) Color(0xEE09141D) else Color(0xEEF8FAFC))
                    .border(1.dp, (if (colors.isDark) SoftGreenHighlight else Color(0xFF059669)).copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = if (selectedIndex != null) Icons.Default.Schedule else Icons.Default.CalendarToday,
                        contentDescription = null,
                        tint = if (colors.isDark) SoftGreenHighlight else Color(0xFF059669),
                        modifier = Modifier.size(14.dp)
                    )
                    Column {
                        Text(
                            text = if (selectedIndex != null) {
                                "زمان مارک: ${inspectedTime ?: ""} ($inspectedTitle)"
                            } else {
                                "نرخ پایانی روز ($dateLabel)"
                            },
                            color = if (colors.isDark) SoftGreenHighlight else Color(0xFF047857),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${PersianFormatters.formatCurrency(inspectedPrice)} $currency",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (selectedIndex != null && open > 0) {
                                val changeFromOpen = ((inspectedPrice - open) / open) * 100.0
                                val isPos = changeFromOpen >= 0
                                Text(
                                    text = "${if (isPos) "+" else ""}${PersianFormatters.formatPercent(changeFromOpen)}",
                                    color = if (isPos) (if (colors.isDark) EmeraldGlow else Color(0xFF059669)) else Color(0xFFEF4444),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Top-End Floating Summary: Daily Fluctuation Range (100% independent from Trend Tab)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (colors.isDark) Color(0xEE09141D) else Color(0xEEF8FAFC))
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "دامنه نوسان روز:",
                        color = colors.textSecondary,
                        fontSize = 9.sp
                    )
                    Text(
                        text = "${PersianFormatters.formatCurrency(diff)} $currency",
                        color = if (colors.isDark) EmeraldGlow else Color(0xFF059669),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (low > 0) {
                        val pct = (diff / low) * 100.0
                        Text(
                            text = "${PersianFormatters.formatPercent(pct)} نوسان روز",
                            color = colors.textSecondary,
                            fontSize = 9.sp
                        )
                    }
                }
            }

            // Bottom X-Axis Timeline with Time Marks (10:00, 12:30, 15:00, 17:30, 20:00)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    Pair("۱۰:۰۰", "شروع"),
                    Pair("۱۲:۳۰", "کف"),
                    Pair("۱۵:۰۰", "نیمروز"),
                    Pair("۱۷:۳۰", "عصر"),
                    Pair("۲۰:۰۰", "تسویه")
                ).forEach { (timeStr, _) ->
                    Text(
                        text = timeStr,
                        color = colors.textSecondary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Selected Point Status Chip or Touch Guide
            if (selectedIndex != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, bottom = 22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (colors.isDark) Color(0xDD000000) else Color(0xDDFFFFFF))
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(6.dp))
                        .clickable { selectedIndex = null }
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = if (colors.isDark) SoftGreenHighlight else Color(0xFF047857),
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = "زمان مارک: ${inspectedTime ?: ""}",
                        color = if (colors.isDark) SoftGreenHighlight else Color(0xFF047857),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "بستن",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(11.dp)
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, bottom = 22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (colors.isDark) Color(0x99000000) else Color(0xDDFFFFFF))
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.TouchApp,
                        contentDescription = null,
                        tint = if (colors.isDark) SoftGreenHighlight else Color(0xFF059669),
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = "لمس نقطه برای مشاهده زمان مارک",
                        color = colors.textSecondary,
                        fontSize = 9.sp
                    )
                }
            }
        }
    }
}
