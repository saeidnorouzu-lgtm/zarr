package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.PriceCheck
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import com.example.data.db.BankCalculatorEntity
import com.example.ui.viewmodel.GoldCalculatorViewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.BgCardElevated
import com.example.ui.theme.BgDeepDark
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.InputBg
import com.example.ui.theme.InputBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.frostedGlassCard
import com.example.ui.theme.glassBorderBrush
import com.example.ui.theme.glassCardBrush
import com.example.data.util.MoneyMath
import java.math.BigDecimal

/**
 * آبجکت محاسبات رسمی بانکی بر اساس قوانین بانک مرکزی ایران
 * تمام محاسبات با BigDecimal و سیاست گرد کردن HALF_UP (تومان صحیح) انجام می‌شوند.
 */
object BankCalculatorEngine {

    private val BD_100 = BigDecimal("100")
    private val BD_1200 = BigDecimal("1200")
    private val BD_36500 = BigDecimal("36500")

    // 1. خروجی محاسبه وام (تومان صحیح)
    data class LoanResult(
        val monthlyPayment: Long,
        val totalPayment: Long,
        val totalInterest: Long,
        val interestRatio: Double // نسبت سود به اصل وام (درصد)
    )

    /**
     * محاسبه اقساط و سود وام (روش جدید آنوئیتی)
     * @param amount اصل مبلغ وام (تومان)
     * @param annualRate نرخ سود سالانه (درصد مثلاً ۲۳)
     * @param termMonths تعداد کل اقساط (ماه)
     */
    fun calculateLoan(amount: Long, annualRate: Double, termMonths: Int): LoanResult {
        if (amount <= 0L || termMonths <= 0 || !annualRate.isFinite()) {
            return LoanResult(0L, 0L, 0L, 0.0)
        }
        val amountBd = BigDecimal.valueOf(amount)
        val termBd = BigDecimal.valueOf(termMonths.toLong())
        if (annualRate <= 0.0) {
            val monthly = MoneyMath.toToman(
                amountBd.divide(termBd, MoneyMath.DIVISION_SCALE, MoneyMath.ROUNDING_MODE)
            )
            return LoanResult(monthly, amount, 0L, 0.0)
        }

        val monthlyRate = MoneyMath.bd(annualRate)
            .divide(BD_1200, MoneyMath.DIVISION_SCALE, MoneyMath.ROUNDING_MODE) // i = r / 1200
        val onePlusI = BigDecimal.ONE.add(monthlyRate)
        val safeTerms = termMonths.coerceAtMost(9999)
        val factor = onePlusI.pow(safeTerms, MoneyMath.MATH_CONTEXT) // (1 + i)^n
        val monthlyPaymentBd = if (factor > BigDecimal.ONE) {
            amountBd.multiply(monthlyRate.multiply(factor, MoneyMath.MATH_CONTEXT), MoneyMath.MATH_CONTEXT)
                .divide(factor.subtract(BigDecimal.ONE, MoneyMath.MATH_CONTEXT), MoneyMath.DIVISION_SCALE, MoneyMath.ROUNDING_MODE)
        } else {
            amountBd.divide(termBd, MoneyMath.DIVISION_SCALE, MoneyMath.ROUNDING_MODE)
        }
        val roundedMonthlyPayment = MoneyMath.toToman(monthlyPaymentBd)
        val totalPayment = roundedMonthlyPayment * termMonths.toLong()
        val totalInterest = (totalPayment - amount).coerceAtLeast(0L)
        val ratio = BigDecimal.valueOf(totalInterest)
            .multiply(BD_100)
            .divide(amountBd, 0, MoneyMath.ROUNDING_MODE)
            .toDouble()

        return LoanResult(roundedMonthlyPayment, totalPayment, totalInterest, ratio)
    }

    /**
     * محاسبه مبلغ سود سپرده ماهانه (تومان صحیح - HALF_UP)
     * فرمول: (P * D * r) / 36500
     */
    fun calculateDepositInterest(amount: Long, annualRate: Double, daysInMonth: Int): Long {
        if (amount <= 0L || !annualRate.isFinite() || annualRate <= 0.0 || daysInMonth <= 0) return 0L
        val interest = BigDecimal.valueOf(amount)
            .multiply(BigDecimal.valueOf(daysInMonth.toLong()))
            .multiply(MoneyMath.bd(annualRate))
            .divide(BD_36500, MoneyMath.DIVISION_SCALE, MoneyMath.ROUNDING_MODE)
        return MoneyMath.toToman(interest)
    }

    /**
     * محاسبه سود روزانه سپرده (تومان صحیح - HALF_UP)
     */
    fun calculateDepositDailyInterest(amount: Long, annualRate: Double): Long {
        if (amount <= 0L || !annualRate.isFinite() || annualRate <= 0.0) return 0L
        val interest = BigDecimal.valueOf(amount)
            .multiply(MoneyMath.bd(annualRate))
            .divide(BD_36500, MoneyMath.DIVISION_SCALE, MoneyMath.ROUNDING_MODE)
        return MoneyMath.toToman(interest)
    }

    /**
     * محاسبه سود کل سالانه سپرده (تومان صحیح - HALF_UP)
     */
    fun calculateDepositYearlyInterest(amount: Long, annualRate: Double): Long {
        if (amount <= 0L || !annualRate.isFinite() || annualRate <= 0.0) return 0L
        val interest = BigDecimal.valueOf(amount)
            .multiply(MoneyMath.bd(annualRate))
            .divide(BD_100, MoneyMath.DIVISION_SCALE, MoneyMath.ROUNDING_MODE)
        return MoneyMath.toToman(interest)
    }

    /**
     * محاسبه درصد (نرخ) سود سالانه سپرده (گردشده به یک رقم اعشار - HALF_UP)
     * فرمول: (S * 36500) / (P * D)
     */
    fun calculateDepositRate(amount: Long, monthlyInterestReceived: Long, daysInMonth: Int): Double {
        if (amount <= 0L || monthlyInterestReceived <= 0L || daysInMonth <= 0) return 0.0
        val numerator = BigDecimal.valueOf(monthlyInterestReceived).multiply(BD_36500)
        val denominator = BigDecimal.valueOf(amount).multiply(BigDecimal.valueOf(daysInMonth.toLong()))
        return numerator.divide(denominator, 1, MoneyMath.ROUNDING_MODE).toDouble()
    }
}

/**
 * باتم شیت جامع محاسبات بانکی ایران (وام و اقساط، سود سپرده، نرخ سود سالانه)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankCalculatorBottomSheet(
    viewModel: GoldCalculatorViewModel? = null,
    onDismiss: () -> Unit
) {
    var isInitialized by remember { mutableStateOf(false) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var loanAmountStr by remember { mutableStateOf("100000000") }
    var loanRateStr by remember { mutableStateOf("23") }
    var loanTermMonthsStr by remember { mutableStateOf("24") }

    var depositAmountStr by remember { mutableStateOf("100000000") }
    var depositRateStr by remember { mutableStateOf("22.5") }
    var depositDaysInMonth by remember { mutableIntStateOf(30) }

    var discoveryDepositAmountStr by remember { mutableStateOf("100000000") }
    var discoveryInterestReceivedStr by remember { mutableStateOf("1875000") }
    var discoveryDaysInMonth by remember { mutableIntStateOf(30) }

    LaunchedEffect(Unit) {
        if (!isInitialized) {
            val state = viewModel?.bankSettingsFlow?.firstOrNull()
            if (state != null) {
                selectedTab = state.selectedTab.coerceIn(0, 2)
                loanAmountStr = PersianFormatters.normalizeToEnglishDigits(state.loanAmount).filter { it in '0'..'9' }
                loanRateStr = PersianFormatters.sanitizeDecimalInput(state.loanRate)
                loanTermMonthsStr = PersianFormatters.normalizeToEnglishDigits(state.loanTermMonths).filter { it in '0'..'9' }
                depositAmountStr = PersianFormatters.normalizeToEnglishDigits(state.depositAmount).filter { it in '0'..'9' }
                depositRateStr = PersianFormatters.sanitizeDecimalInput(state.depositRate)
                depositDaysInMonth = state.depositDaysInMonth
                discoveryDepositAmountStr = PersianFormatters.normalizeToEnglishDigits(state.rateDepositAmount).filter { it in '0'..'9' }
                discoveryInterestReceivedStr = PersianFormatters.normalizeToEnglishDigits(state.rateInterestReceived).filter { it in '0'..'9' }
                discoveryDaysInMonth = state.rateDaysInMonth
            }
            isInitialized = true
        }
    }

    val currentSelectedTab by rememberUpdatedState(selectedTab)
    val currentLoanAmountStr by rememberUpdatedState(loanAmountStr)
    val currentLoanRateStr by rememberUpdatedState(loanRateStr)
    val currentLoanTermMonthsStr by rememberUpdatedState(loanTermMonthsStr)
    val currentDepositAmountStr by rememberUpdatedState(depositAmountStr)
    val currentDepositRateStr by rememberUpdatedState(depositRateStr)
    val currentDepositDaysInMonth by rememberUpdatedState(depositDaysInMonth)
    val currentDiscoveryDepositAmountStr by rememberUpdatedState(discoveryDepositAmountStr)
    val currentDiscoveryInterestReceivedStr by rememberUpdatedState(discoveryInterestReceivedStr)
    val currentDiscoveryDaysInMonth by rememberUpdatedState(discoveryDaysInMonth)

    fun saveCurrentState(
        tab: Int = currentSelectedTab,
        lAmt: String = currentLoanAmountStr,
        lRate: String = currentLoanRateStr,
        lTerm: String = currentLoanTermMonthsStr,
        dAmt: String = currentDepositAmountStr,
        dRate: String = currentDepositRateStr,
        dDays: Int = currentDepositDaysInMonth,
        discAmt: String = currentDiscoveryDepositAmountStr,
        discInterest: String = currentDiscoveryInterestReceivedStr,
        discDays: Int = currentDiscoveryDaysInMonth
    ) {
        viewModel?.saveBankSettings(
            BankCalculatorEntity(
                id = 1,
                selectedTab = tab,
                loanAmount = lAmt,
                loanRate = lRate,
                loanTermMonths = lTerm,
                depositAmount = dAmt,
                depositRate = dRate,
                depositDaysInMonth = dDays,
                rateDepositAmount = discAmt,
                rateInterestReceived = discInterest,
                rateDaysInMonth = discDays
            )
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            saveCurrentState()
        }
    }

    val handleClose: () -> Unit = {
        saveCurrentState()
        onDismiss()
    }

    val tabTitles = listOf("اقساط وام (آنوئیتی)", "سود سپرده ماهانه", "کشف نرخ سود")

    BackHandler(enabled = true) {
        handleClose()
    }

    Dialog(
        onDismissRequest = {
            handleClose()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val colors = LocalAppColors.current
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { handleClose() }
                    .statusBarsPadding(),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.96f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* absorb clicks */ },
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = colors.sheetBackground
                ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
            // هدر بالا
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF0284C7), Color(0xFF0369A1))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalance,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = "محاسبات بانکی رسمی ایران",
                            color = colors.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "فرمول‌های مصوب بانک مرکزی (روش جدید)",
                            color = EmeraldGlow,
                            fontSize = 11.sp
                        )
                    }
                }

                IconButton(
                    onClick = handleClose,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.cardElevated)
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

            HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

            // نوار تب‌های سه‌گانه
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = colors.cardBackground,
                contentColor = CyanAccent,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = CyanAccent,
                        height = 3.dp
                    )
                },
                divider = {}
            ) {
                tabTitles.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = {
                            selectedTab = index
                            saveCurrentState(tab = index)
                        },
                        text = {
                            Text(
                                text = title,
                                fontSize = 12.sp,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedTab == index) CyanAccent else colors.textMuted
                            )
                        }
                    )
                }
            }

            // محتوای تب فعال
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                when (selectedTab) {
                    0 -> LoanCalculatorTab(
                        loanAmountStr = loanAmountStr,
                        onLoanAmountChange = { loanAmountStr = it },
                        rateStr = loanRateStr,
                        onRateChange = { loanRateStr = it },
                        termMonthsStr = loanTermMonthsStr,
                        onTermMonthsChange = { loanTermMonthsStr = it }
                    )
                    1 -> DepositCalculatorTab(
                        depositAmountStr = depositAmountStr,
                        onDepositAmountChange = { depositAmountStr = it },
                        rateStr = depositRateStr,
                        onRateChange = { depositRateStr = it },
                        daysInMonth = depositDaysInMonth,
                        onDaysInMonthChange = { depositDaysInMonth = it }
                    )
                    2 -> RateDiscoveryTab(
                        depositAmountStr = discoveryDepositAmountStr,
                        onDepositAmountChange = { discoveryDepositAmountStr = it },
                        interestReceivedStr = discoveryInterestReceivedStr,
                        onInterestReceivedChange = { discoveryInterestReceivedStr = it },
                        daysInMonth = discoveryDaysInMonth,
                        onDaysInMonthChange = { discoveryDaysInMonth = it }
                    )
                }
            }
        }
    }
}
}
}
}

/**
 * فیلد ورودی سفارشی مدرن با لیبل، آیکون و پشتیبانی از تایپ عددی
 */
@Composable
private fun BankInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    trailingIcon: ImageVector,
    iconTint: Color = GoldLight,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Number,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = com.example.ui.components.ThousandsSeparatorVisualTransformation(),
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.inputBackground)
            .border(1.dp, colors.inputBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // راست: لیبل و آیکون
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(iconTint.copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = trailingIcon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Text(
                    text = label,
                    color = if (!colors.isDark) Color(0xFF1F2937) else colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (!colors.isDark) FontWeight.SemiBold else FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // چپ: مقدار ورودی با فرمت و جداکننده هزارگان و جهت چپ به راست
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    visualTransformation = visualTransformation,
                    textStyle = TextStyle(
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Start,
                        textDirection = TextDirection.Ltr
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    cursorBrush = SolidColor(CyanAccent),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    decorationBox = { innerTextField ->
                        if (value.isEmpty() && placeholder.isNotEmpty()) {
                            Text(placeholder, color = colors.textMuted, fontSize = 13.sp, textAlign = TextAlign.Start)
                        }
                        innerTextField()
                    }
                )
            }
        }
    }
}

/**
 * تب ۱: محاسبه اقساط و کل سود وام (روش جدید آنوئیتی)
 */
@Composable
private fun LoanCalculatorTab(
    loanAmountStr: String,
    onLoanAmountChange: (String) -> Unit,
    rateStr: String,
    onRateChange: (String) -> Unit,
    termMonthsStr: String,
    onTermMonthsChange: (String) -> Unit
) {
    val colors = LocalAppColors.current
    val loanAmount = PersianFormatters.parseToman(loanAmountStr)
    val rate = PersianFormatters.parseAmount(rateStr).coerceAtLeast(0.0)
    val termMonths = PersianFormatters.normalizeToEnglishDigits(termMonthsStr)
        .filter { it in '0'..'9' }
        .toIntOrNull() ?: 0

    val loanResult = remember(loanAmount, rate, termMonths) {
        BankCalculatorEngine.calculateLoan(loanAmount, rate, termMonths)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // کارت ورودی‌ها
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.cardBackground)
                .border(1.dp, if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder), RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "مشخصات وام درخواستی",
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            // ۱. اصل مبلغ وام (تومان)
            Column {
                BankInputField(
                    label = "مبلغ وام (تومان)",
                    value = loanAmountStr,
                    onValueChange = {
                        onLoanAmountChange(PersianFormatters.normalizeToEnglishDigits(it).filter { ch -> ch in '0'..'9' })
                    },
                    trailingIcon = Icons.Default.MonetizationOn,
                    iconTint = GoldLight,
                    placeholder = "۱۰۰,۰۰۰,۰۰۰"
                )

                // چیپ‌های سریع مبلغ وام
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        "50000000" to "۵۰ م",
                        "100000000" to "۱۰۰ م",
                        "200000000" to "۲۰۰ م",
                        "500000000" to "۵۰۰ م",
                        "1000000000" to "۱ میلیارد"
                    )
                    presets.forEach { (amt, label) ->
                        PresetChip(
                            text = label,
                            selected = loanAmountStr == amt,
                            onClick = { onLoanAmountChange(amt) }
                        )
                    }
                }
            }

            // ۲. نرخ سود سالانه (%)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "نرخ سود سالانه (r):",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "${PersianFormatters.toPersianDigits(rateStr.ifBlank { "0" })} %",
                        color = if (!colors.isDark) Color(0xFF0284C7) else CyanAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                BankInputField(
                    label = "درصد سود سالانه (%)",
                    value = rateStr,
                    onValueChange = { onRateChange(PersianFormatters.sanitizeDecimalInput(it)) },
                    trailingIcon = Icons.Default.Percent,
                    iconTint = CyanAccent,
                    placeholder = "۲۳",
                    keyboardType = KeyboardType.Decimal,
                    visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None
                )

                // چیپ‌های سریع درصد سود
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val ratePresets = listOf(
                        "4" to "۴٪ قرض‌الحسنه",
                        "18" to "۱۸٪ پایه",
                        "23" to "۲۳٪ مصوب مرکزی",
                        "26" to "۲۶٪ آزاد"
                    )
                    ratePresets.forEach { (rVal, label) ->
                        PresetChip(
                            text = label,
                            selected = rateStr == rVal,
                            onClick = { onRateChange(rVal) }
                        )
                    }
                }
            }

            // ۳. مدت بازپرداخت / تعداد اقساط (ماه)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "تعداد کل اقساط (n):",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    val years = if (termMonths > 0) String.format(java.util.Locale.US, "%.1f", termMonths / 12.0) else "0"
                    Text(
                        text = "${PersianFormatters.toPersianDigits(termMonths.toString())} ماه (${PersianFormatters.toPersianDigits(years)} سال)",
                        color = if (!colors.isDark) Color(0xFF047857) else EmeraldGlow,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                BankInputField(
                    label = "تعداد اقساط (ماه)",
                    value = termMonthsStr,
                    onValueChange = {
                        onTermMonthsChange(PersianFormatters.normalizeToEnglishDigits(it).filter { ch -> ch in '0'..'9' })
                    },
                    trailingIcon = Icons.Default.Schedule,
                    iconTint = EmeraldGlow,
                    placeholder = "۲۴",
                    visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None
                )

                // چیپ‌های سریع مدت اقساط
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val termPresets = listOf(
                        "12" to "۱۲ ماه (۱ سال)",
                        "24" to "۲۴ ماه (۲ سال)",
                        "36" to "۳۶ ماه (۳ سال)",
                        "48" to "۴۸ ماه (۴ سال)",
                        "60" to "۶۰ ماه (۵ سال)"
                    )
                    termPresets.forEach { (tVal, label) ->
                        PresetChip(
                            text = label,
                            selected = termMonthsStr == tVal,
                            onClick = { onTermMonthsChange(tVal) }
                        )
                    }
                }
            }
        }

        // کارت نتایج و محاسبات وام
        val resultCardBrush = if (colors.isGlass) {
            colors.glassCardBrush()
        } else if (colors.isDark) {
            Brush.verticalGradient(listOf(colors.cardBackground, colors.cardElevated))
        } else {
            Brush.verticalGradient(listOf(Color(0xFFFFFBEB), colors.cardBackground))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(resultCardBrush)
                .border(1.5.dp, GoldPrimary.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // نتیجه برجسته: مبلغ قسط ماهانه
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (colors.isDark) {
                            Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A)))
                        } else {
                            Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF334155)))
                        }
                    )
                    .border(1.dp, GoldLight.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "مبلغ هر قسط ماهانه (R)",
                        color = GoldLight,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${PersianFormatters.formatCurrency(loanResult.monthlyPayment)} تومان",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // ردیف‌های تفکیکی
            BankResultRow(
                title = "کل مبلغ بازپرداخت (Total):",
                value = "${PersianFormatters.formatCurrency(loanResult.totalPayment)} تومان",
                valueColor = colors.textPrimary
            )

            BankResultRow(
                title = "کل سود تسهیلات (S):",
                value = "${PersianFormatters.formatCurrency(loanResult.totalInterest)} تومان",
                valueColor = Color(0xFFEF4444)
            )

            BankResultRow(
                title = "نسبت سود به اصل وام:",
                value = "${PersianFormatters.formatPercent(loanResult.interestRatio)} %",
                valueColor = CyanAccent
            )

            // نمودار نسبت اصل وام به سود
            if (loanResult.totalPayment > 0L) {
                val principalFraction = (loanAmount.toDouble() / loanResult.totalPayment.toDouble()).toFloat().coerceIn(0.1f, 1f)
                val interestFraction = 1f - principalFraction

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "اصل وام: ${PersianFormatters.formatPercent(principalFraction * 100.0)}",
                            color = EmeraldGlow,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "سود: ${PersianFormatters.formatPercent(interestFraction * 100.0)}",
                            color = Color(0xFFEF4444),
                            fontSize = 11.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(principalFraction)
                                .fillMaxHeight()
                                .background(EmeraldGlow)
                        )
                        if (interestFraction > 0.0001f) {
                            Box(
                                modifier = Modifier
                                    .weight(interestFraction.coerceAtLeast(0.01f))
                                    .fillMaxHeight()
                                    .background(Color(0xFFEF4444))
                            )
                        }
                    }
                }
            }
        }

        // کارت راهنمای فرمول رسمی
        FormulaInfoCard(
            title = "فرمول رسمی روش آنوئیتی بانک مرکزی",
            formula = "R = P × [ i × (1 + i)ⁿ ] / [ (1 + i)ⁿ - 1 ]",
            explanation = "در این روش، نرخ ماهانه i = r / 1200 محاسبه شده و اقساط در طول دوره کاملاً یکنواخت و مساوی است."
        )

        Spacer(modifier = Modifier.height(100.dp))
    }
}

/**
 * تب ۲: محاسبه سود سپرده ماهانه
 */
@Composable
private fun DepositCalculatorTab(
    depositAmountStr: String,
    onDepositAmountChange: (String) -> Unit,
    rateStr: String,
    onRateChange: (String) -> Unit,
    daysInMonth: Int,
    onDaysInMonthChange: (Int) -> Unit
) {
    val colors = LocalAppColors.current
    val depositAmount = PersianFormatters.parseToman(depositAmountStr)
    val rate = PersianFormatters.parseAmount(rateStr).coerceAtLeast(0.0)

    val monthlyInterest = remember(depositAmount, rate, daysInMonth) {
        BankCalculatorEngine.calculateDepositInterest(depositAmount, rate, daysInMonth)
    }
    val dailyInterest = remember(depositAmount, rate) {
        BankCalculatorEngine.calculateDepositDailyInterest(depositAmount, rate)
    }
    val yearlyInterest = remember(depositAmount, rate) {
        BankCalculatorEngine.calculateDepositYearlyInterest(depositAmount, rate)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // کارت ورودی‌های سپرده
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.cardBackground)
                .border(1.dp, if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder), RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "مشخصات حساب سپرده",
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            // ۱. مبلغ سپرده (تومان)
            Column {
                BankInputField(
                    label = "مبلغ سپرده (تومان)",
                    value = depositAmountStr,
                    onValueChange = {
                        onDepositAmountChange(PersianFormatters.normalizeToEnglishDigits(it).filter { ch -> ch in '0'..'9' })
                    },
                    trailingIcon = Icons.Default.Savings,
                    iconTint = GoldLight,
                    placeholder = "۱۰۰,۰۰۰,۰۰۰"
                )

                // چیپ‌های سریع مبلغ سپرده
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        "50000000" to "۵۰ م",
                        "100000000" to "۱۰۰ م",
                        "200000000" to "۲۰۰ م",
                        "500000000" to "۵۰۰ م",
                        "1000000000" to "۱ میلیارد"
                    )
                    presets.forEach { (amt, label) ->
                        PresetChip(
                            text = label,
                            selected = depositAmountStr == amt,
                            onClick = { onDepositAmountChange(amt) }
                        )
                    }
                }
            }

            // ۲. نرخ سود سالانه سپرده (%)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "نرخ سود سالانه سپرده (r):",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "${PersianFormatters.toPersianDigits(rateStr.ifBlank { "0" })} %",
                        color = if (!colors.isDark) Color(0xFF0284C7) else CyanAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                BankInputField(
                    label = "نرخ سود سالانه (%)",
                    value = rateStr,
                    onValueChange = { onRateChange(PersianFormatters.sanitizeDecimalInput(it)) },
                    trailingIcon = Icons.Default.Percent,
                    iconTint = CyanAccent,
                    placeholder = "۲۲.۵",
                    keyboardType = KeyboardType.Decimal,
                    visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None
                )

                // چیپ‌های نرخ سود سپرده
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val ratePresets = listOf(
                        "18" to "۱۸٪ کوتاه‌مدت",
                        "20.5" to "۲۰.۵٪ یک‌ساله",
                        "22.5" to "۲۲.۵٪ بلندمدت",
                        "25" to "۲۵٪ ویژه",
                        "30" to "۳۰٪ گواهی خاص"
                    )
                    ratePresets.forEach { (rVal, label) ->
                        PresetChip(
                            text = label,
                            selected = rateStr == rVal,
                            onClick = { onRateChange(rVal) }
                        )
                    }
                }
            }

            // ۳. تعداد روزهای ماه (D)
            Column {
                Text(
                    text = "تعداد روزهای ماه (D):",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val daysList = listOf(
                        31 to "۳۱ روز (فروردین-شهریور)",
                        30 to "۳۰ روز (مهر-بهمن)",
                        29 to "۲۹ روز (اسفند)"
                    )
                    daysList.forEach { (days, label) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (daysInMonth == days) CyanAccent.copy(alpha = 0.15f) else colors.cardElevated)
                                .border(1.dp, if (daysInMonth == days) CyanAccent else colors.cardBorder, RoundedCornerShape(10.dp))
                                .clickable { onDaysInMonthChange(days) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${PersianFormatters.toPersianDigits(days.toString())} روز",
                                color = if (daysInMonth == days) CyanAccent else colors.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = if (daysInMonth == days) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }

        // کارت نتایج سود سپرده
        val depositCardBrush = if (colors.isGlass) {
            colors.glassCardBrush()
        } else if (colors.isDark) {
            Brush.verticalGradient(listOf(colors.cardBackground, colors.cardElevated))
        } else {
            Brush.verticalGradient(listOf(Color(0xFFECFDF5), colors.cardBackground))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(depositCardBrush)
                .border(1.5.dp, EmeraldGlow.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // نتیجه برجسته: سود ماهانه
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (colors.isDark) {
                            Brush.linearGradient(listOf(Color(0xFF064E3B), Color(0xFF022C22)))
                        } else {
                            Brush.linearGradient(listOf(Color(0xFF065F46), Color(0xFF047857)))
                        }
                    )
                    .border(1.dp, EmeraldGlow.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "سود واریزی ماهانه (${PersianFormatters.toPersianDigits(daysInMonth.toString())} روزه)",
                        color = EmeraldGlow,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${PersianFormatters.formatCurrency(monthlyInterest)} تومان",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            BankResultRow(
                title = "معادل سود روزانه:",
                value = "${PersianFormatters.formatCurrency(dailyInterest)} تومان",
                valueColor = colors.textPrimary
            )

            BankResultRow(
                title = "معادل سود کل سالانه (۱۲ ماه):",
                value = "${PersianFormatters.formatCurrency(yearlyInterest)} تومان",
                valueColor = GoldLight
            )
        }

        // کارت راهنمای فرمول رسمی
        FormulaInfoCard(
            title = "فرمول رسمی محاسبه سود سپرده",
            formula = "سود ماهانه = (P × D × r) / ۳۶,۵۰۰",
            explanation = "در بانکداری ایران مبنای سال مالی ۳۶۵ روز بوده و به ازای هر روز مانده حداقل در ماه، سود محاسبه می‌گردد."
        )

        Spacer(modifier = Modifier.height(100.dp))
    }
}

/**
 * تب ۳: کشف نرخ سود سالانه از روی سود دریافتی
 */
@Composable
private fun RateDiscoveryTab(
    depositAmountStr: String,
    onDepositAmountChange: (String) -> Unit,
    interestReceivedStr: String,
    onInterestReceivedChange: (String) -> Unit,
    daysInMonth: Int,
    onDaysInMonthChange: (Int) -> Unit
) {
    val colors = LocalAppColors.current
    val depositAmount = PersianFormatters.parseToman(depositAmountStr)
    val interestReceived = PersianFormatters.parseToman(interestReceivedStr)

    val computedRate = remember(depositAmount, interestReceived, daysInMonth) {
        BankCalculatorEngine.calculateDepositRate(depositAmount, interestReceived, daysInMonth)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // کارت ورودی‌ها
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.cardBackground)
                .border(1.dp, if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder), RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "محاسبه درصد سود سالانه از روی واریزی",
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            // ۱. اصل مبلغ سپرده‌گذاری (P)
            Column {
                BankInputField(
                    label = "مبلغ سپرده‌گذاری (تومان)",
                    value = depositAmountStr,
                    onValueChange = {
                        onDepositAmountChange(PersianFormatters.normalizeToEnglishDigits(it).filter { ch -> ch in '0'..'9' })
                    },
                    trailingIcon = Icons.Default.Savings,
                    iconTint = GoldLight,
                    placeholder = "۱۰۰,۰۰۰,۰۰۰"
                )

                // چیپ‌های سریع مبلغ سپرده‌گذاری
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        "50000000" to "۵۰ م",
                        "100000000" to "۱۰۰ م",
                        "200000000" to "۲۰۰ م",
                        "500000000" to "۵۰۰ م",
                        "1000000000" to "۱ میلیارد"
                    )
                    presets.forEach { (amt, label) ->
                        PresetChip(
                            text = label,
                            selected = depositAmountStr == amt,
                            onClick = { onDepositAmountChange(amt) }
                        )
                    }
                }
            }

            // ۲. سود دریافت شده در یک ماه (S)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "مبلغ سود واریز شده در ماه (S):",
                        color = if (!colors.isDark) Color(0xFF111827) else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (!colors.isDark) FontWeight.Bold else FontWeight.Medium
                    )
                    Text(
                        text = "${PersianFormatters.formatCurrency(interestReceived)} تومان",
                        color = if (!colors.isDark) Color(0xFF047857) else EmeraldGlow,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                BankInputField(
                    label = "سود دریافتی ماهانه (تومان)",
                    value = interestReceivedStr,
                    onValueChange = {
                        onInterestReceivedChange(PersianFormatters.normalizeToEnglishDigits(it).filter { ch -> ch in '0'..'9' })
                    },
                    trailingIcon = Icons.Default.MonetizationOn,
                    iconTint = EmeraldGlow,
                    placeholder = "۱,۸۷۵,۰۰۰"
                )
            }

            // ۳. روزهای ماه
            Column {
                Text(
                    text = "تعداد روزهای ماه مورد نظر:",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(31, 30, 29).forEach { days ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (daysInMonth == days) CyanAccent.copy(alpha = 0.15f) else colors.cardElevated)
                                .border(1.dp, if (daysInMonth == days) CyanAccent else colors.cardBorder, RoundedCornerShape(10.dp))
                                .clickable { onDaysInMonthChange(days) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${PersianFormatters.toPersianDigits(days.toString())} روزه",
                                color = if (daysInMonth == days) CyanAccent else colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (daysInMonth == days) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }

        // کارت نتیجه نرخ درصد سالانه
        val rateCardBrush = if (colors.isGlass) {
            colors.glassCardBrush()
        } else if (colors.isDark) {
            Brush.verticalGradient(listOf(colors.cardBackground, colors.cardElevated))
        } else {
            Brush.verticalGradient(listOf(Color(0xFFF0F9FF), colors.cardBackground))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(rateCardBrush)
                .border(1.5.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (colors.isDark) {
                            Brush.linearGradient(listOf(Color(0xFF075985), Color(0xFF0C4A6E)))
                        } else {
                            Brush.linearGradient(listOf(Color(0xFF0284C7), Color(0xFF0369A1)))
                        }
                    )
                    .border(1.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "نرخ واقعی سود سالانه سپرده (r)",
                        color = CyanAccent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${PersianFormatters.formatPercent(computedRate)} در سال",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // وضعیت ارزیابی نرخ
            val rateEvaluation = when {
                computedRate >= 25.0 -> "طرح ویژه / بالاتر از نرخ‌های پایه مصوب"
                computedRate in 21.0..24.9 -> "نرخ مصوب قانونی بانک مرکزی (سپرده بلندمدت)"
                computedRate in 15.0..20.9 -> "نرخ سپرده کوتاه‌مدت یا عادی"
                computedRate > 0 -> "نرخ پایین‌تر از سود سالانه معمول"
                else -> "نامشخص"
            }

            BankResultRow(
                title = "ارزیابی نرخ محاسبه شده:",
                value = rateEvaluation,
                valueColor = GoldLight
            )
        }

        // کارت راهنمای فرمول
        FormulaInfoCard(
            title = "فرمول کشف نرخ سود سالانه",
            formula = "r = (S × ۳۶,۵۰۰) / (P × D)",
            explanation = "با جایگذاری سود خالص واریزشده به حسابتان در یک ماه، نرخ دقیق و رسمی سود حساب بانکی خود را کشف کنید."
        )

        Spacer(modifier = Modifier.height(100.dp))
    }
}

/**
 * چیپ انتخاب سریع
 */
@Composable
private fun PresetChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val selectedBg = if (!colors.isDark) Color(0xFFE0F2FE) else GoldPrimary.copy(alpha = 0.25f)
    val unselectedBg = colors.cardElevated
    val selectedBorder = if (!colors.isDark) Color(0xFF0284C7) else GoldPrimary
    val unselectedBorder = colors.cardBorder
    val selectedTextColor = if (!colors.isDark) Color(0xFF0369A1) else GoldLight
    val unselectedTextColor = if (!colors.isDark) Color(0xFF334155) else colors.textSecondary

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) selectedBg else unselectedBg)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) selectedBorder else unselectedBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) selectedTextColor else unselectedTextColor,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
        )
    }
}

/**
 * ردیف نمایش نتیجه
 */
@Composable
private fun BankResultRow(
    title: String,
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
            text = title,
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

/**
 * کارت توضیحات فرمول
 */
@Composable
private fun FormulaInfoCard(
    title: String,
    formula: String,
    explanation: String
) {
    val colors = LocalAppColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.cardBackground)
            .border(1.dp, if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = CyanAccent,
                modifier = Modifier.size(16.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.cardElevated)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = formula,
                color = GoldLight,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Text(
            text = explanation,
            color = colors.textMuted,
            fontSize = 10.5.sp,
            lineHeight = 16.sp
        )
    }
}
