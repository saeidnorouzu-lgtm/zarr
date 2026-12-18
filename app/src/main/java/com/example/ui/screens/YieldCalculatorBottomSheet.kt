package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.api.GoldChartApiClient
import com.example.data.api.HistoricalPriceResult
import com.example.data.db.YieldCalculatorEntity
import com.example.data.model.MarketItem
import com.example.data.model.MarketSymbols
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldLight
import com.example.ui.theme.RubyRed
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.frostedGlassCard
import com.example.ui.theme.glassBorderBrush
import com.example.ui.theme.glassCardBrush
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

enum class DatePreset(val title: String, val daysAgo: Int) {
    ONE_WEEK("۱ هفته پیش", 7),
    ONE_MONTH("۱ ماه پیش", 30),
    THREE_MONTHS("۳ ماه پیش", 90),
    SIX_MONTHS("۶ ماه پیش", 180),
    ONE_YEAR("۱ سال پیش", 365),
    TWO_YEARS("۲ سال پیش", 730)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YieldCalculatorBottomSheet(
    marketItems: List<MarketItem>,
    onDismiss: () -> Unit,
    viewModel: GoldCalculatorViewModel = viewModel()
) {
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    // محاسبه دقیق تاریخ امروز به شمسی جهت هایلایت در اسپینرها
    val todayShamsi = remember { PersianFormatters.getShamsiDateDaysAgo(0) }
    val todayYear = remember { todayShamsi.year.toString() }
    val todayMonth = remember { if (todayShamsi.month < 10) "0${todayShamsi.month}" else "${todayShamsi.month}" }
    val todayDay = remember { if (todayShamsi.day < 10) "0${todayShamsi.day}" else "${todayShamsi.day}" }

    // 1. نماد انتخابی
    var selectedSymbolKey by remember { mutableStateOf("gold18") }
    var isSymbolDropdownOpen by remember { mutableStateOf(false) }

    val currentMarketItem = marketItems.find { it.symbolKey == selectedSymbolKey || it.id == selectedSymbolKey }
    val symbolInfo = MarketSymbols.ALL_SYMBOLS.find { it.key == selectedSymbolKey } ?: MarketSymbols.ALL_SYMBOLS[0]
    val currentPrice = currentMarketItem?.price ?: symbolInfo.defaultPrice

    // 2. مقدار یا تعداد / وزن
    var quantityInput by remember { mutableStateOf("10") } // پیش‌فرض ۱۰ گرم یا ۱۰ عدد

    // 3. تاریخ خرید شمسی و پریست‌ها
    var selectedPreset by remember { mutableStateOf<DatePreset?>(DatePreset.ONE_YEAR) }
    
    // تاریخ اولیه: ۱ سال پیش به صورت شمسی (پیش‌فرض قبل از لود از دیتابیس)
    val initialDate = remember {
        val jalali = PersianFormatters.getShamsiDateDaysAgo(365)
        jalali
    }
    
    var yearInput by remember { mutableStateOf(initialDate.year.toString()) }
    var monthInput by remember { mutableStateOf(if (initialDate.month < 10) "0${initialDate.month}" else "${initialDate.month}") }
    var dayInput by remember { mutableStateOf(if (initialDate.day < 10) "0${initialDate.day}" else "${initialDate.day}") }

    // وضعیت استعلام API از NTRADING
    var isLoadingPrice by remember { mutableStateOf(false) }
    var priceFetchResult by remember { mutableStateOf<HistoricalPriceResult?>(null) }
    var purchasePriceInput by remember { mutableStateOf("") }
    var isCustomPriceManuallyEdited by remember { mutableStateOf(false) }
    var isDbLoaded by remember { mutableStateOf(false) }

    // تابع ارسال درخواست به API سرور NTRADING با تاریخ شمسی
    fun fetchHistoricalPriceFromNtrading(symbol: String, y: String, m: String, d: String) {
        val cleanY = PersianFormatters.normalizeToEnglishDigits(y).trim()
        val cleanM = PersianFormatters.normalizeToEnglishDigits(m).padStart(2, '0').trim()
        val cleanD = PersianFormatters.normalizeToEnglishDigits(d).padStart(2, '0').trim()
        val compactDate = "$cleanY$cleanM$cleanD"

        if (compactDate.length == 8) {
            isLoadingPrice = true
            coroutineScope.launch {
                val result = GoldChartApiClient.fetchHistoricalPrice(symbol, compactDate)
                isLoadingPrice = false
                priceFetchResult = result
                if (result.isSuccess && result.price > 0) {
                    isCustomPriceManuallyEdited = false
                    purchasePriceInput = PersianFormatters.formatCurrency(result.price)
                }
            }
        }
    }

    // تابع ذخیره مقادیر اسپینرها و فرم در پایگاه‌داده Room
    fun saveSettingsToDb(
        symbol: String = selectedSymbolKey,
        y: String = yearInput,
        m: String = monthInput,
        d: String = dayInput,
        preset: DatePreset? = selectedPreset,
        qty: String = quantityInput
    ) {
        viewModel.saveYieldSettings(
            YieldCalculatorEntity(
                id = 1,
                selectedSymbolKey = symbol,
                purchaseYear = y,
                purchaseMonth = m,
                purchaseDay = d,
                selectedPreset = preset?.name,
                quantity = qty,
                lastUpdated = System.currentTimeMillis()
            )
        )
    }

    // بارگذاری مقادیر ذخیره شده در دیتابیس در بدو باز شدن
    LaunchedEffect(Unit) {
        val saved = viewModel.yieldSettingsFlow.firstOrNull()
        if (saved != null && saved.purchaseYear.isNotBlank() && saved.purchaseMonth.isNotBlank() && saved.purchaseDay.isNotBlank()) {
            selectedSymbolKey = saved.selectedSymbolKey
            yearInput = saved.purchaseYear
            monthInput = saved.purchaseMonth
            dayInput = saved.purchaseDay
            quantityInput = saved.quantity
            selectedPreset = saved.selectedPreset?.let { name ->
                runCatching { DatePreset.valueOf(name) }.getOrNull()
            }
            fetchHistoricalPriceFromNtrading(selectedSymbolKey, yearInput, monthInput, dayInput)
        } else {
            fetchHistoricalPriceFromNtrading(selectedSymbolKey, yearInput, monthInput, dayInput)
        }
        isDbLoaded = true
    }

    // واکشی در صورت تغییر نماد (پس از بارگذاری دیتابیس)
    LaunchedEffect(selectedSymbolKey) {
        if (isDbLoaded) {
            fetchHistoricalPriceFromNtrading(selectedSymbolKey, yearInput, monthInput, dayInput)
            saveSettingsToDb(symbol = selectedSymbolKey)
        }
    }

    // محاسبات ریاضی بازدهی
    val quantity = PersianFormatters.parseAmount(quantityInput).coerceAtLeast(0.0)
    val purchasePricePerUnit = PersianFormatters.parseAmount(purchasePriceInput).coerceAtLeast(0.0)
    
    val dateString = "$yearInput/$monthInput/$dayInput"
    val daysElapsed = PersianFormatters.calculateDaysFromShamsiDate(dateString).coerceAtLeast(1)

    val totalPurchaseCost = quantity * purchasePricePerUnit // سرمایه اولیه خرید به تومان
    val totalCurrentValue = quantity * currentPrice // ارزش روز دارایی با قیمت امروز
    val netProfitOrLoss = totalCurrentValue - totalPurchaseCost // سود یا زیان خالص به تومان
    val roiPercent = if (totalPurchaseCost > 0) ((netProfitOrLoss / totalPurchaseCost) * 100.0) else 0.0
    val isProfitable = netProfitOrLoss >= 0

    // سود معادل سپرده بانکی (با نرخ سالانه ۲۲.۵٪)
    val bankAnnualRate = 0.225
    val bankProfitEquivalent = totalPurchaseCost * bankAnnualRate * (daysElapsed / 365.0)
    val alphaOverBank = netProfitOrLoss - bankProfitEquivalent

    // بازدهی سالانه مرکب (CAGR) — فقط برای بازه‌های حداقل ۳۰ روزه معنادار است
    // تا از اعداد نجومی و غیرواقعی در بازه‌های چندروزه جلوگیری شود.
    val isCagrMeaningful = daysElapsed >= 30 && totalPurchaseCost > 0 && totalCurrentValue > 0
    val cagrPercent: Double? = if (isCagrMeaningful) {
        val years = daysElapsed / 365.0
        val rawCagr = ((totalCurrentValue / totalPurchaseCost).pow(1.0 / years) - 1.0) * 100.0
        if (rawCagr.isFinite()) rawCagr else null
    } else null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val colors = LocalAppColors.current
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
                color = colors.background
            ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // Header: عنوان محاسبه بازدهی (Right) و دکمه بستن (Left)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(EmeraldGlow.copy(alpha = 0.25f), CyanAccent.copy(alpha = 0.1f))
                                    )
                                )
                                .border(1.dp, EmeraldGlow.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.TrendingUp,
                                contentDescription = null,
                                tint = EmeraldGlow,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column(horizontalAlignment = Alignment.Start) {
                            Text(
                                text = "محاسبه دقیق بازدهی دارایی",
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "داده‌های تاریخی رسمی سرور زرافزار",
                                color = EmeraldGlow,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(38.dp)
                            .background(colors.cardElevated, CircleShape)
                            .border(1.dp, colors.cardBorder, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "بستن",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Scrollable Body with weight(1f) to ensure bottom elements never get cut off
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                ) {
                    val sectionCardBorderBrush = remember(colors.isDark, colors.isGlass, colors.cardBorder) {
                        if (!colors.isDark) {
                            if (colors.isGlass) {
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xF0FFFFFF),
                                        Color(0x957DD3FC), // Slightly crisper/darker than 0x60BAE6FD
                                        Color(0x5594A3B8)
                                    )
                                )
                            } else {
                                SolidColor(Color(0xFF93C5FD)) // Slightly crisper/darker than BAE6FD
                            }
                        } else {
                            if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder)
                        }
                    }
                    val sectionCardBorderWidth = if (!colors.isDark) 1.2.dp else 1.dp

                    // Card 1: انتخاب نماد دارایی و نمایش قیمت روز
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val boxWidth = maxWidth

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.cardBackground)
                                .border(sectionCardBorderWidth, sectionCardBorderBrush, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "انتخاب نماد دارایی:",
                                    color = colors.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "قیمت لحظه‌ای امروز: ${PersianFormatters.formatCurrency(currentPrice)} ${symbolInfo.unit}",
                                    color = if (!colors.isDark) Color(0xFF075985) else CyanAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Dropdown Anchor
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.inputBackground)
                                    .border(1.dp, if (isSymbolDropdownOpen) CyanAccent else colors.inputBorder, RoundedCornerShape(12.dp))
                                    .clickable { isSymbolDropdownOpen = !isSymbolDropdownOpen }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(EmeraldGlow.copy(alpha = 0.15f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ShowChart,
                                                contentDescription = null,
                                                tint = EmeraldGlow,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = symbolInfo.title,
                                            color = colors.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Icon(
                                        imageVector = if (isSymbolDropdownOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = CyanAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                // Dropdown Menu List
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    DropdownMenu(
                                        expanded = isSymbolDropdownOpen,
                                        onDismissRequest = { isSymbolDropdownOpen = false },
                                        modifier = Modifier
                                            .width(boxWidth)
                                            .background(colors.cardElevated)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                            .padding(4.dp)
                                    ) {
                                        MarketSymbols.ALL_SYMBOLS.forEach { sym ->
                                            val isSelected = sym.key == selectedSymbolKey
                                            val liveP = marketItems.find { it.symbolKey == sym.key || it.id == sym.key }?.price ?: sym.defaultPrice
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(44.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        if (isSelected) {
                                                            if (colors.isDark) Color(0xFF0A423D) else Color(0xFFD1FAE5)
                                                        } else Color.Transparent
                                                    )
                                                    .clickable {
                                                        selectedSymbolKey = sym.key
                                                        isSymbolDropdownOpen = false
                                                        saveSettingsToDb(symbol = sym.key)
                                                    }
                                                    .padding(horizontal = 12.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = sym.title,
                                                        color = if (isSelected) (if (colors.isDark) CyanAccent else Color(0xFF047857)) else colors.textPrimary,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                    Text(
                                                        text = "${PersianFormatters.formatCurrency(liveP)} ${sym.unit}",
                                                        color = if (isSelected) (if (!colors.isDark) Color(0xFF047857) else EmeraldGlow) else colors.textMuted,
                                                        fontSize = 11.5.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Card 2: مقدار / وزن / تعداد خریداری شده
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.cardBackground)
                            .border(sectionCardBorderWidth, sectionCardBorderBrush, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "مقدار / تعداد یا وزن خریداری شده:",
                                color = colors.textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "واحد: ${symbolInfo.unit}",
                                color = colors.textMuted,
                                fontSize = 11.5.sp
                            )
                        }

                        // Input Box
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.inputBackground)
                                .border(1.dp, colors.inputBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Scale,
                                    contentDescription = null,
                                    tint = EmeraldGlow,
                                    modifier = Modifier.size(18.dp)
                                )

                                BasicTextField(
                                    value = quantityInput,
                                    onValueChange = { newVal ->
                                        val filtered = newVal.filter { char -> char.isDigit() || char == '.' }
                                        quantityInput = filtered
                                        saveSettingsToDb(qty = filtered)
                                    },
                                    textStyle = TextStyle(
                                        color = colors.textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Start,
                                        textDirection = TextDirection.Ltr
                                    ),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    cursorBrush = SolidColor(CyanAccent),
                                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                                )

                                Text(
                                    text = symbolInfo.unit,
                                    color = if (!colors.isDark) Color(0xFF075985) else CyanAccent,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Quick Quantity Presets
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val isCoin = selectedSymbolKey in listOf("coin", "bahar", "nim", "rob", "geram", "gerami")
                            val quantityPresets = if (isCoin) {
                                listOf("1" to "۱ عدد", "2" to "۲ عدد", "5" to "۵ عدد", "10" to "۱۰ عدد", "20" to "۲۰ عدد")
                            } else if (selectedSymbolKey in listOf("dollar", "tether", "eur", "aed")) {
                                listOf("500" to "۵۰۰", "1000" to "۱,۰۰۰", "5000" to "۵,۰۰۰", "10000" to "۱۰,۰۰۰")
                            } else {
                                listOf("5" to "۵ گرم", "10" to "۱۰ گرم", "20" to "۲۰ گرم", "50" to "۵۰ گرم", "100" to "۱۰۰ گرم")
                            }

                            quantityPresets.forEach { (qVal, label) ->
                                val isSelected = quantityInput == qVal
                                val qtyBg = if (isSelected) {
                                    if (!colors.isDark) Color(0xFFD1FAE5) else EmeraldGlow.copy(alpha = 0.2f)
                                } else colors.cardElevated
                                val qtyBorder = if (isSelected) {
                                    if (!colors.isDark) Color(0xFF059669) else EmeraldGlow
                                } else {
                                    if (!colors.isDark) (if (colors.isGlass) Color(0xB07DD3FC) else Color(0xFF60A5FA)) else colors.cardBorder
                                }
                                val qtyTextColor = if (isSelected) {
                                    if (!colors.isDark) Color(0xFF047857) else EmeraldGlow
                                } else colors.textSecondary

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(qtyBg)
                                        .border(if (isSelected) 1.5.dp else 1.dp, qtyBorder, RoundedCornerShape(8.dp))
                                        .clickable {
                                            quantityInput = qVal
                                            saveSettingsToDb(qty = qVal)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = qtyTextColor,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Card 3: تاریخ خرید شمسی با قابلیت ورود مستقیم و استعلام از NTRADING
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.cardBackground)
                            .border(sectionCardBorderWidth, sectionCardBorderBrush, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    tint = if (!colors.isDark) Color(0xFF059669) else EmeraldGlow,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "تاریخ خرید دارایی:",
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Presets Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DatePreset.values().forEach { preset ->
                                val isSelected = selectedPreset == preset
                                val presetBg = if (isSelected) {
                                    if (!colors.isDark) Color(0xFFD1FAE5) else EmeraldGlow.copy(alpha = 0.2f)
                                } else colors.cardElevated
                                val presetBorder = if (isSelected) {
                                    if (!colors.isDark) Color(0xFF059669) else EmeraldGlow
                                } else {
                                    if (!colors.isDark) (if (colors.isGlass) Color(0xB07DD3FC) else Color(0xFF60A5FA)) else colors.cardBorder
                                }
                                val presetTextColor = if (isSelected) {
                                    if (!colors.isDark) Color(0xFF047857) else EmeraldGlow
                                } else colors.textSecondary

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(presetBg)
                                        .border(if (isSelected) 1.5.dp else 1.dp, presetBorder, RoundedCornerShape(8.dp))
                                        .clickable {
                                            selectedPreset = preset
                                            val jDate = PersianFormatters.getShamsiDateDaysAgo(preset.daysAgo)
                                            yearInput = jDate.year.toString()
                                            monthInput = if (jDate.month < 10) "0${jDate.month}" else "${jDate.month}"
                                            dayInput = if (jDate.day < 10) "0${jDate.day}" else "${jDate.day}"
                                            fetchHistoricalPriceFromNtrading(selectedSymbolKey, yearInput, monthInput, dayInput)
                                            saveSettingsToDb(y = yearInput, m = monthInput, d = dayInput, preset = preset)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = preset.title,
                                        color = presetTextColor,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }

                        // Persian Date Spinners (Dropdowns): سال / ماه / روز
                        var isYearDropdownOpen by remember { mutableStateOf(false) }
                        var isMonthDropdownOpen by remember { mutableStateOf(false) }
                        var isDayDropdownOpen by remember { mutableStateOf(false) }

                        val currentShamsiYear = remember { PersianFormatters.getShamsiDateDaysAgo(0).year }
                        val yearOptions = remember { (currentShamsiYear downTo 1390).map { it.toString() } }
                        val monthNames = listOf(
                            "01" to "فروردین", "02" to "اردیبهشت", "03" to "خرداد",
                            "04" to "تیر", "05" to "مرداد", "06" to "شهریور",
                            "07" to "مهر", "08" to "آبان", "09" to "آذر",
                            "10" to "دی", "11" to "بهمن", "12" to "اسفند"
                        )
                        val maxDaysInMonth = remember(monthInput) {
                            val m = monthInput.toIntOrNull() ?: 1
                            if (m <= 6) 31 else if (m <= 11) 30 else 29
                        }
                        val dayOptions = remember(maxDaysInMonth) {
                            (1..maxDaysInMonth).map { if (it < 10) "0$it" else "$it" }
                        }

                        val spinnerActiveColor = if (!colors.isDark) Color(0xFF059669) else EmeraldGlow
                        val spinnerBgActive = if (!colors.isDark) Color(0xFFECFDF5) else EmeraldGlow.copy(alpha = 0.08f)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // اسپینر روز
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "روز",
                                    color = if (isDayDropdownOpen) spinnerActiveColor else colors.textMuted,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isDayDropdownOpen) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(bottom = 3.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isDayDropdownOpen) spinnerBgActive else colors.inputBackground)
                                        .border(
                                            if (isDayDropdownOpen) 1.5.dp else 1.dp,
                                            if (isDayDropdownOpen) spinnerActiveColor else colors.inputBorder,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { isDayDropdownOpen = !isDayDropdownOpen }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = dayInput,
                                            color = if (isDayDropdownOpen) spinnerActiveColor else colors.textPrimary,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = spinnerActiveColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = isDayDropdownOpen,
                                        onDismissRequest = { isDayDropdownOpen = false },
                                        modifier = Modifier
                                            .height(260.dp)
                                            .background(colors.cardElevated)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                    ) {
                                        dayOptions.forEach { dOpt ->
                                            val isSel = dayInput == dOpt
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(38.dp)
                                                    .background(
                                                        if (isSel) {
                                                            if (colors.isDark) Color(0xFF0F3A35) else Color(0xFFD1FAE5)
                                                        } else Color.Transparent
                                                    )
                                                    .clickable {
                                                        dayInput = dOpt
                                                        selectedPreset = null
                                                        isDayDropdownOpen = false
                                                        fetchHistoricalPriceFromNtrading(selectedSymbolKey, yearInput, monthInput, dOpt)
                                                        saveSettingsToDb(d = dOpt, preset = null)
                                                    }
                                                    .padding(horizontal = 12.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = dOpt,
                                                        color = if (isSel) {
                                                            if (colors.isDark) EmeraldGlow else Color(0xFF047857)
                                                        } else colors.textPrimary,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // اسپینر ماه
                            Column(
                                modifier = Modifier.weight(1.4f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "ماه",
                                    color = if (isMonthDropdownOpen) spinnerActiveColor else colors.textMuted,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isMonthDropdownOpen) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(bottom = 3.dp)
                                )
                                val currentMonthName = monthNames.find { it.first == monthInput }?.second ?: monthInput
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isMonthDropdownOpen) spinnerBgActive else colors.inputBackground)
                                        .border(
                                            if (isMonthDropdownOpen) 1.5.dp else 1.dp,
                                            if (isMonthDropdownOpen) spinnerActiveColor else colors.inputBorder,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { isMonthDropdownOpen = !isMonthDropdownOpen }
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
                                            color = if (isMonthDropdownOpen) spinnerActiveColor else colors.textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = spinnerActiveColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = isMonthDropdownOpen,
                                        onDismissRequest = { isMonthDropdownOpen = false },
                                        modifier = Modifier
                                            .height(260.dp)
                                            .background(colors.cardElevated)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                    ) {
                                        monthNames.forEach { (mNum, mName) ->
                                            val isSel = monthInput == mNum
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(38.dp)
                                                    .background(
                                                        if (isSel) {
                                                            if (colors.isDark) Color(0xFF0F3A35) else Color(0xFFD1FAE5)
                                                        } else Color.Transparent
                                                    )
                                                    .clickable {
                                                        monthInput = mNum
                                                        selectedPreset = null
                                                        isMonthDropdownOpen = false
                                                        val mInt = mNum.toIntOrNull() ?: 1
                                                        val maxD = if (mInt <= 6) 31 else if (mInt <= 11) 30 else 29
                                                        val curD = dayInput.toIntOrNull() ?: 1
                                                        val adjDay = if (curD > maxD) (if (maxD < 10) "0$maxD" else "$maxD") else dayInput
                                                        dayInput = adjDay
                                                        fetchHistoricalPriceFromNtrading(selectedSymbolKey, yearInput, mNum, adjDay)
                                                        saveSettingsToDb(m = mNum, d = adjDay, preset = null)
                                                    }
                                                    .padding(horizontal = 12.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = "$mNum - $mName",
                                                        color = if (isSel) {
                                                            if (colors.isDark) EmeraldGlow else Color(0xFF047857)
                                                        } else colors.textPrimary,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // اسپینر سال
                            Column(
                                modifier = Modifier.weight(1.1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "سال",
                                    color = if (isYearDropdownOpen) spinnerActiveColor else colors.textMuted,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isYearDropdownOpen) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(bottom = 3.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isYearDropdownOpen) spinnerBgActive else colors.inputBackground)
                                        .border(
                                            if (isYearDropdownOpen) 1.5.dp else 1.dp,
                                            if (isYearDropdownOpen) spinnerActiveColor else colors.inputBorder,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { isYearDropdownOpen = !isYearDropdownOpen }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = yearInput,
                                            color = if (isYearDropdownOpen) spinnerActiveColor else colors.textPrimary,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = spinnerActiveColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = isYearDropdownOpen,
                                        onDismissRequest = { isYearDropdownOpen = false },
                                        modifier = Modifier
                                            .height(260.dp)
                                            .background(colors.cardElevated)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                    ) {
                                        yearOptions.forEach { yOpt ->
                                            val isSel = yearInput == yOpt
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(38.dp)
                                                    .background(
                                                        if (isSel) {
                                                            if (colors.isDark) Color(0xFF0F3A35) else Color(0xFFD1FAE5)
                                                        } else Color.Transparent
                                                    )
                                                    .clickable {
                                                        yearInput = yOpt
                                                        selectedPreset = null
                                                        isYearDropdownOpen = false
                                                        fetchHistoricalPriceFromNtrading(selectedSymbolKey, yOpt, monthInput, dayInput)
                                                        saveSettingsToDb(y = yOpt, preset = null)
                                                    }
                                                    .padding(horizontal = 12.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = yOpt,
                                                        color = if (isSel) {
                                                            if (colors.isDark) EmeraldGlow else Color(0xFF047857)
                                                        } else colors.textPrimary,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        // وضعیت استعلام از NTRADING
                        if (isLoadingPrice) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(CyanAccent.copy(alpha = 0.1f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = CyanAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "در حال استعلام نرخ دقیق تاریخ $yearInput/$monthInput/$dayInput از سرور زرافزار...",
                                    color = CyanAccent,
                                    fontSize = 11.sp
                                )
                            }
                        } else if (priceFetchResult != null) {
                            val res = priceFetchResult!!
                            if (res.isSuccess && res.price > 0) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (!colors.isDark) Color(0xFFD1FAE5) else EmeraldGlow.copy(alpha = 0.15f))
                                        .border(1.5.dp, if (!colors.isDark) Color(0xFF059669) else EmeraldGlow.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = if (!colors.isDark) Color(0xFF047857) else EmeraldGlow,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = PersianFormatters.toPersianDigits("$yearInput/$monthInput/$dayInput"),
                                            color = if (!colors.isDark) Color(0xFF064E3B) else EmeraldGlow,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "${PersianFormatters.formatCurrency(res.price)} تومان",
                                        color = if (!colors.isDark) Color(0xFF047857) else EmeraldGlow,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            } else if (!res.isSuccess) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(RubyRed.copy(alpha = 0.12f))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ErrorOutline,
                                        contentDescription = null,
                                        tint = RubyRed,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    val displayError = (res.errorMessage ?: "اطلاعات تاریخی برای این تاریخ یافت نشد (می‌توانید دستی وارد کنید)")
                                        .replace("ntrading.ir", "Zarafzar", ignoreCase = true)
                                    Text(
                                        text = displayError,
                                        color = RubyRed,
                                        fontSize = 10.5.sp
                                    )
                                }
                            }
                        }

                        // فیلد قیمت خرید هر واحد در تاریخ انتخابی (با امکان ویرایش دستی)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "قیمت خرید هر واحد (تومان):",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (isCustomPriceManuallyEdited) "(دستی ویرایش شده)" else "(نرخ رسمی استعلام شده)",
                                color = if (isCustomPriceManuallyEdited) (if (!colors.isDark) Color(0xFF0284C7) else CyanAccent) else (if (!colors.isDark) Color(0xFF047857) else EmeraldGlow),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        val purchaseBorderColor = if (isCustomPriceManuallyEdited) {
                            if (!colors.isDark) Color(0xFF0284C7) else CyanAccent.copy(alpha = 0.6f)
                        } else colors.inputBorder

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.inputBackground)
                                .border(1.dp, purchaseBorderColor, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Payments,
                                    contentDescription = null,
                                    tint = if (!colors.isDark) Color(0xFF059669) else EmeraldGlow,
                                    modifier = Modifier.size(18.dp)
                                )

                                BasicTextField(
                                    value = purchasePriceInput,
                                    onValueChange = { newVal ->
                                        val digitsOnly = newVal.filter { char -> char.isDigit() }
                                        isCustomPriceManuallyEdited = true
                                        purchasePriceInput = if (digitsOnly.isNotEmpty()) {
                                            PersianFormatters.formatCurrency(digitsOnly.toDoubleOrNull() ?: 0.0)
                                        } else ""
                                    },
                                    textStyle = TextStyle(
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Start,
                                        textDirection = TextDirection.Ltr
                                    ),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    cursorBrush = SolidColor(if (!colors.isDark) Color(0xFF059669) else EmeraldGlow),
                                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                                )

                                Text(
                                    text = "تومان",
                                    color = if (!colors.isDark) Color(0xFF047857) else EmeraldGlow,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Card 4: نتیجه کامل تحلیل بازدهی و سود / زیان سرمایه‌گذاری
                    val profitGradient = if (colors.isGlass) {
                        Brush.verticalGradient(
                            listOf(
                                if (isProfitable) Color(0x3510B981) else Color(0x35EF4444),
                                colors.cardBackground
                            )
                        )
                    } else if (colors.isDark) {
                        Brush.verticalGradient(
                            listOf(
                                if (isProfitable) Color(0xFF072922) else Color(0xFF331114),
                                colors.cardBackground
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                if (isProfitable) Color(0xFFECFDF5) else Color(0xFFFEF2F2),
                                colors.cardBackground
                            )
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(profitGradient)
                            .border(
                                1.2.dp,
                                if (isProfitable) EmeraldGlow.copy(alpha = 0.6f) else RubyRed.copy(alpha = 0.6f),
                                RoundedCornerShape(18.dp)
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Header Result: سود یا زیان کل
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Title
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isProfitable) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                                    contentDescription = null,
                                    tint = if (isProfitable) EmeraldGlow else RubyRed,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (isProfitable) "سود کسب شده شما تا به امروز" else "زیان ثبت شده تا به امروز",
                                    color = colors.textPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Badge درصد بازدهی
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isProfitable) EmeraldGlow else RubyRed)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isProfitable) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${PersianFormatters.toPersianDigits(String.format(Locale.US, "%.1f", abs(roiPercent)))}٪",
                                        color = Color.Black,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }

                        // Main Profit Value (تومان)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (colors.isDark) Color(0xFF030D14) else colors.cardElevated)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                .padding(vertical = 12.dp, horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${if (isProfitable) "+" else "-"}${PersianFormatters.formatCurrency(abs(netProfitOrLoss))} تومان",
                                    color = if (isProfitable) (if (colors.isDark) EmeraldGlow else Color(0xFF047857)) else RubyRed,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Black
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "خالص تغییر ارزش دارایی (${PersianFormatters.toPersianDigits(daysElapsed.toString())} روز گذشته)",
                                    color = colors.textMuted,
                                    fontSize = 11.5.sp
                                )
                            }
                        }

                        // Detailed breakdown rows
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            YieldResultRow(
                                label = "کل سرمایه‌گذاری اولیه در تاریخ خرید:",
                                value = "${PersianFormatters.formatCurrency(totalPurchaseCost)} تومان",
                                valueColor = colors.textPrimary
                            )

                            YieldResultRow(
                                label = "ارزش کل این دارایی با قیمت امروز:",
                                value = "${PersianFormatters.formatCurrency(totalCurrentValue)} تومان",
                                valueColor = CyanAccent
                            )

                            YieldResultRow(
                                label = "نرخ بازدهی مرکب سالانه (CAGR):",
                                value = if (cagrPercent != null) {
                                    "${PersianFormatters.toPersianDigits(String.format(Locale.US, "%.1f", cagrPercent))}٪ سالانه"
                                } else {
                                    "نیازمند بازه حداقل ۳۰ روزه"
                                },
                                valueColor = when {
                                    cagrPercent == null -> colors.textSecondary
                                    cagrPercent < 0.0 -> RubyRed
                                    !colors.isDark -> Color(0xFF047857)
                                    else -> EmeraldGlow
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        // مقایسه هوشمند با سود بانکی
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.cardElevated)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AccountBalance,
                                            contentDescription = null,
                                            tint = colors.textMuted,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "سود معادل سپرده بانکی (۲۲.۵٪):",
                                            color = colors.textMuted,
                                            fontSize = 11.5.sp
                                        )
                                    }
                                    Text(
                                        text = "${PersianFormatters.formatCurrency(bankProfitEquivalent)} تومان",
                                        color = colors.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                val isBetterThanBank = alphaOverBank >= 0
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isBetterThanBank) "سود بیشتر نسبت به سپرده بانک:" else "بازدهی کمتر نسبت به بانک:",
                                        color = if (isBetterThanBank) (if (colors.isDark) EmeraldGlow else Color(0xFF047857)) else RubyRed,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${if (isBetterThanBank) "+" else ""}${PersianFormatters.formatCurrency(alphaOverBank)} تومان",
                                        color = if (isBetterThanBank) (if (colors.isDark) EmeraldGlow else Color(0xFF047857)) else RubyRed,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // دکمه بازگشت و بستن در انتهای صفحه اسکرول
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(EmeraldGlow, Color(0xFF00B4D8))
                                )
                            )
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "بستن و بازگشت به صفحه اصلی",
                            color = Color(0xFF041014),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(100.dp))
                }
            }
        }
    }
}
}

@Composable
private fun YieldResultRow(
    label: String,
    value: String,
    valueColor: Color
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 12.sp
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
