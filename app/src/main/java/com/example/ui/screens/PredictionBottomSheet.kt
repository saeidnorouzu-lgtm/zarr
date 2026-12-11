package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.example.ui.components.HapticFeedbackHelper
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.api.ChartResponseData
import com.example.data.api.GoldChartApiClient
import com.example.data.api.PredictionActualResult
import com.example.data.api.PredictionApiClient
import com.example.data.api.PredictionHistoryData
import com.example.data.api.PredictionHistoryItem
import com.example.data.api.PredictionHistoryResult
import com.example.data.api.PredictionHistoryUserPrediction
import com.example.data.api.PredictionHistoryWeek
import com.example.data.api.PredictionResultData
import com.example.data.api.PredictionStatistics
import com.example.data.api.PredictionSubmitRequest
import com.example.data.api.PredictionType
import com.example.data.api.PredictionWeekInfo
import com.example.data.api.UserVoteInfo
import com.example.data.model.MarketItem
import com.example.data.model.MarketSymbols
import com.example.data.model.PriceStatus
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.BgCardElevated
import com.example.ui.theme.BgDeepDark
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.CyanBright
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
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
import com.example.data.auth.BazaarAuthManager
import com.example.data.util.StoreDetectionManager
import kotlinx.coroutines.launch

private const val PREFS_NAME = "prediction_user_prefs"
private const val KEY_USER_MOBILE = "pref_mobile"
private const val KEY_USER_EMAIL = "pref_email"


enum class PredictionModalTab(val title: String) {
    VOTING("پیش‌بینی و آمار"),
    HISTORY("تاریخچه نظرسنجی‌ها")
}

data class PredictionSymbolItem(
    val id: String,
    val title: String,
    val subtitle: String = ""
)

private val POPULAR_PREDICTION_SYMBOLS = listOf(
    PredictionSymbolItem("bitcoin", "بیت‌کوین", "BTC"),
    PredictionSymbolItem("ethereum", "اتریوم", "ETH"),
    PredictionSymbolItem("tether", "تتر دیجیتال", "USDT"),
    PredictionSymbolItem("gold18", "طلای ۱۸ عیار", "گرم ۷۵۰"),
    PredictionSymbolItem("gold24", "طلای ۲۴ عیار", "گرم ۹۹۹"),
    PredictionSymbolItem("mesghal", "مثقال طلا", "آبشده"),
    PredictionSymbolItem("coin", "سکه امامی", "طرح جدید"),
    PredictionSymbolItem("bahar", "سکه بهار آزادی", "طرح قدیم"),
    PredictionSymbolItem("nim", "نیم سکه", "بهار آزادی"),
    PredictionSymbolItem("rob", "ربع سکه", "بهار آزادی"),
    PredictionSymbolItem("ons", "انس جهانی طلا", "USD"),
    PredictionSymbolItem("xaut", "تترگلد", "XAUT"),
    PredictionSymbolItem("silver_ons", "انس نقره", "USD"),
    PredictionSymbolItem("silver999", "نقره ۹۹۹", "گرم"),
    PredictionSymbolItem("dollar", "دلار آزاد", "تومان"),
    PredictionSymbolItem("eur", "یورو", "اروپا"),
    PredictionSymbolItem("aed", "درهم امارات", "AED"),
    PredictionSymbolItem("try", "لیر ترکیه", "TRY"),
    PredictionSymbolItem("pond", "پوند انگلیس", "GBP"),
    PredictionSymbolItem("yuan", "یوان چین", "CNY"),
    PredictionSymbolItem("rubl", "روبل روسیه", "RUB"),
    PredictionSymbolItem("dinar", "دینار عراق", "IQD"),
    PredictionSymbolItem("oil", "نفت خام", "بشکه"),
    PredictionSymbolItem("bourse", "شاخص بورس", "واحد")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PredictionBottomSheet(
    marketItems: List<MarketItem> = emptyList(),
    initialSymbol: String = "bitcoin",
    onOpenProfile: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val profilePrefs = remember { context.getSharedPreferences(PREFS_PROFILE_NAME, Context.MODE_PRIVATE) }
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    // Symbol selection
    var selectedSymbol by remember { mutableStateOf(initialSymbol) }

    // User profile data retrieved from prefs
    val userEmail = remember(prefs) { prefs.getString(KEY_USER_EMAIL, "") ?: "" }
    var isBazaarLoggedIn by remember {
        val savedId = profilePrefs.getString(KEY_BAZAAR_ACCOUNT_ID, "")?.takeIf { it.isNotBlank() }
            ?: prefs.getString(KEY_BAZAAR_ACCOUNT_ID, "") ?: ""
        mutableStateOf((profilePrefs.getBoolean(KEY_BAZAAR_IS_LOGGED_IN, false) || prefs.getBoolean(KEY_BAZAAR_IS_LOGGED_IN, false)) && savedId.isNotBlank())
    }
    var bazaarAccountId by remember {
        val savedId = profilePrefs.getString(KEY_BAZAAR_ACCOUNT_ID, "")?.takeIf { it.isNotBlank() }
            ?: prefs.getString(KEY_BAZAAR_ACCOUNT_ID, "") ?: ""
        mutableStateOf(savedId)
    }

    // شناسه فقط و فقط از کافه‌بازار (Hash یا Account ID) گرفته می‌شود و از شماره موبایل استفاده نمی‌کنیم
    val primaryUserId = if (isBazaarLoggedIn) bazaarAccountId else ""

    fun syncBazaarState() {
        val savedId = profilePrefs.getString(KEY_BAZAAR_ACCOUNT_ID, "")?.takeIf { it.isNotBlank() }
            ?: prefs.getString(KEY_BAZAAR_ACCOUNT_ID, "") ?: ""
        val loggedIn = (profilePrefs.getBoolean(KEY_BAZAAR_IS_LOGGED_IN, false) || prefs.getBoolean(KEY_BAZAAR_IS_LOGGED_IN, false)) && savedId.isNotBlank()
        isBazaarLoggedIn = loggedIn
        bazaarAccountId = savedId
    }

    DisposableEffect(profilePrefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            syncBazaarState()
        }
        profilePrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            profilePrefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    var selectedPrediction by remember { mutableStateOf(PredictionType.BULLISH) }
    var percentageValue by remember { mutableDoubleStateOf(5.0) }

    // بررسی فعال بودن امکان ثبت پیش‌بینی پس از ۲ روز برای نصب‌های مستقیم
    val canPostPrediction = remember { StoreDetectionManager.canPostContentOrVote(context) }
    val remainingUnlockHours = remember { StoreDetectionManager.getRemainingHoursUntilContentUnlock(context) }

    // Tab state
    var activeTab by remember { mutableStateOf(PredictionModalTab.VOTING) }

    // States
    var isLoadingResult by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var resultData by remember { mutableStateOf<PredictionResultData?>(null) }
    var userRegisteredVote by remember { mutableStateOf<UserVoteInfo?>(null) }
    var isEditMode by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isErrorStatus by remember { mutableStateOf(false) }

    // History States
    var historyData by remember { mutableStateOf<PredictionHistoryData?>(null) }
    var isLoadingHistory by remember { mutableStateOf(false) }
    var historyFilterSymbol by remember { mutableStateOf("all") }

    // Function to load report results from API
    fun loadResult() {
        scope.launch {
            isLoadingResult = true
            val currentSym = selectedSymbol
            val profileMobile = profilePrefs.getString(KEY_BAZAAR_PHONE, "")?.takeIf { it.isNotBlank() }
                ?: profilePrefs.getString(KEY_PROFILE_MOBILE, "")?.takeIf { it.isNotBlank() }
                ?: prefs.getString(KEY_USER_MOBILE, "") ?: ""
            val res = PredictionApiClient.fetchPredictionResult(
                symbol = currentSym,
                bazaarAccountId = if (isBazaarLoggedIn) bazaarAccountId else null,
                mobile = profileMobile.ifBlank { "09000000000" },
                email = userEmail.takeIf { it.isNotBlank() }
            )
            // Ensure result matches the currently active selected symbol
            if (selectedSymbol == currentSym) {
                resultData = res
                userRegisteredVote = res.currentUserVote
                if (res.currentUserVote != null) {
                    // Pre-populate fields from existing vote
                    selectedPrediction = res.currentUserVote.prediction
                    percentageValue = if (res.currentUserVote.percentage > 0) res.currentUserVote.percentage else 5.0
                    isEditMode = false
                } else {
                    selectedPrediction = PredictionType.BULLISH
                    percentageValue = 5.0
                    isEditMode = false
                }
            }
            isLoadingResult = false
        }
    }

    // Function to load user's prediction history from API
    fun loadHistory() {
        if (!isBazaarLoggedIn || bazaarAccountId.isBlank()) {
            isLoadingHistory = false
            return
        }
        scope.launch {
            isLoadingHistory = true
            val targetSym = if (historyFilterSymbol == "all") null else historyFilterSymbol
            val profileMobile = profilePrefs.getString(KEY_BAZAAR_PHONE, "")?.takeIf { it.isNotBlank() }
                ?: profilePrefs.getString(KEY_PROFILE_MOBILE, "")?.takeIf { it.isNotBlank() }
                ?: prefs.getString(KEY_USER_MOBILE, "") ?: ""
            val res = PredictionApiClient.fetchPredictionHistory(
                bazaarAccountId = bazaarAccountId,
                mobile = profileMobile.ifBlank { "09000000000" },
                symbol = targetSym
            )
            historyData = res
            isLoadingHistory = false
        }
    }

    val bazaarAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val userData = BazaarAuthManager.parseAuthResult(data, context, "")
            if (userData.accountId.isNotBlank() || userData.phone.isNotBlank()) {
                val accId = userData.accountId.ifBlank { BazaarAuthManager.getOrCreateBazaarAccountId(context) }
                val phone = userData.phone
                val nick = userData.nickname

                val editProf = profilePrefs.edit()
                    .putBoolean(KEY_BAZAAR_IS_LOGGED_IN, true)
                    .putString(KEY_BAZAAR_ACCOUNT_ID, accId)
                if (phone.isNotBlank()) {
                    editProf.putString(KEY_BAZAAR_PHONE, phone)
                    editProf.putString(KEY_PROFILE_MOBILE, phone)
                }
                if (nick.isNotBlank()) {
                    editProf.putString(KEY_BAZAAR_NICKNAME, nick)
                }
                editProf.apply()

                prefs.edit()
                    .putBoolean(KEY_BAZAAR_IS_LOGGED_IN, true)
                    .putString(KEY_BAZAAR_ACCOUNT_ID, accId)
                    .apply()

                isBazaarLoggedIn = true
                bazaarAccountId = accId

                Toast.makeText(context, "ورود با موفقیت انجام شد", Toast.LENGTH_SHORT).show()
                loadResult()
                if (activeTab == PredictionModalTab.HISTORY) {
                    loadHistory()
                }
            }
        }
    }

    fun launchBazaarAuth() {
        keyboardController?.hide()
        val intent = BazaarAuthManager.createBazaarLoginIntent(context)
        if (intent != null) {
            try {
                bazaarAuthLauncher.launch(intent)
            } catch (e: Exception) {
                Toast.makeText(context, "خطا در اجرای فرآیند ورود با بازار", Toast.LENGTH_SHORT).show()
            }
        } else {
            if (!BazaarAuthManager.isBazaarInstalled(context)) {
                Toast.makeText(context, "برنامه کافه‌بازار نصب نیست. هدایت به صفحه دانلود...", Toast.LENGTH_SHORT).show()
                BazaarAuthManager.openBazaarInstallPage(context)
            } else {
                try {
                    val directIntent = android.content.Intent("ir.cafebazaar.intent.action.OAUTH").apply {
                        setPackage(BazaarAuthManager.BAZAAR_PACKAGE_NAME)
                        putExtra("client_id", BazaarAuthManager.clientId)
                        putExtra("redirect_uri", "app://bazaar_login")
                    }
                    bazaarAuthLauncher.launch(directIntent)
                } catch (e: Exception) {
                    Toast.makeText(context, "خطا در ارتباط  ", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(selectedSymbol) {
        userRegisteredVote = null
        resultData = null
        isEditMode = false
        statusMessage = null
        selectedPrediction = PredictionType.BULLISH
        percentageValue = 5.0
        loadResult()
    }

    LaunchedEffect(historyFilterSymbol) {
        if (activeTab == PredictionModalTab.HISTORY && isBazaarLoggedIn && bazaarAccountId.isNotBlank()) {
            loadHistory()
        }
    }

    LaunchedEffect(activeTab) {
        if (activeTab == PredictionModalTab.HISTORY && historyData == null && isBazaarLoggedIn && bazaarAccountId.isNotBlank()) {
            loadHistory()
        }
    }

    BackHandler(onBack = onDismiss)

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
                    // Header Section
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.sheetBackground)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.cardElevated)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "بستن",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (activeTab == PredictionModalTab.VOTING) Icons.Default.Assessment else Icons.Default.History,
                                    contentDescription = null,
                                    tint = if (activeTab == PredictionModalTab.VOTING) CyanAccent else GoldLight,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (activeTab == PredictionModalTab.VOTING) "پیش‌بینی نماد و نظرسنجی" else "تاریخچه نظرسنجی‌های من",
                                    color = colors.textPrimary,
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = if (activeTab == PredictionModalTab.VOTING) (resultData?.weekTitle ?: "نظرسنجی و پیش‌بینی هوشمند کاربران") else "کارنامه عملکرد و سوابق پیش‌بینی‌ها",
                                color = if (activeTab == PredictionModalTab.VOTING) EmeraldGlow else CyanAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        IconButton(
                            onClick = {
                                if (activeTab == PredictionModalTab.VOTING) {
                                    loadResult()
                                } else {
                                    loadHistory()
                                }
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.cardElevated)
                        ) {
                            val isRefreshing = if (activeTab == PredictionModalTab.VOTING) isLoadingResult else isLoadingHistory
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = CyanAccent
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "بروزرسانی",
                                    tint = CyanAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Tab Selector Bar (پیش‌بینی و آمار | تاریخچه نظرسنجی‌های من)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.cardElevated)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Tab 1: پیش‌بینی و آمار جامعه
                        val isVotingTab = activeTab == PredictionModalTab.VOTING
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isVotingTab) Brush.horizontalGradient(
                                        listOf(EmeraldPrimary.copy(alpha = 0.5f), Color(0xFF005577))
                                    ) else SolidColor(Color.Transparent)
                                )
                                .border(
                                    1.dp,
                                    if (isVotingTab) EmeraldGlow else Color.Transparent,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { activeTab = PredictionModalTab.VOTING }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Assessment,
                                    contentDescription = null,
                                    tint = if (isVotingTab) EmeraldGlow else colors.textMuted,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = "ثبت رای و آمار جامعه",
                                    color = if (isVotingTab) Color.White else colors.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isVotingTab) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }

                        // Tab 2: تاریخچه و کارنامه من
                        val isHistoryTab = activeTab == PredictionModalTab.HISTORY
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isHistoryTab) Brush.horizontalGradient(
                                        listOf(Color(0xFF007799).copy(alpha = 0.6f), Color(0xFF1E3A5F))
                                    ) else SolidColor(Color.Transparent)
                                )
                                .border(
                                    1.dp,
                                    if (isHistoryTab) CyanAccent else Color.Transparent,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    activeTab = PredictionModalTab.HISTORY
                                    if (historyData == null && isBazaarLoggedIn && bazaarAccountId.isNotBlank()) {
                                        loadHistory()
                                    }
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = if (isHistoryTab) CyanAccent else colors.textMuted,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = "تاریخچه نظرسنجی‌های من",
                                    color = if (isHistoryTab) Color.White else colors.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isHistoryTab) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    if (activeTab == PredictionModalTab.HISTORY) {
                        // History & Performance Screen Tab Content
                        PredictionHistoryTabContent(
                            isBazaarLoggedIn = isBazaarLoggedIn,
                            bazaarAccountId = bazaarAccountId,
                            historyData = historyData,
                            isLoading = isLoadingHistory,
                            selectedFilterSymbol = historyFilterSymbol,
                            onFilterSymbolChanged = { sym ->
                                historyFilterSymbol = sym
                            },
                            onLoginWithBazaar = { launchBazaarAuth() },
                            onRefresh = { loadHistory() },
                            onOpenProfile = onOpenProfile,
                            onDismiss = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    } else {
                        // Main Scrollable Content (Voting & Community Report)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                        // 1. Symbol Selector Chips (Lazy Horizontal)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "انتخاب نماد برای پیش‌بینی و مشاهده آمار:",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val visiblePredictionSymbols = remember(marketItems) {
                                    POPULAR_PREDICTION_SYMBOLS.filter { sym ->
                                        val info = MarketSymbols.ALL_SYMBOLS.find { it.key == sym.id }
                                        if (info?.isHiddenUntilLive == true) {
                                            val mItem = marketItems.find { it.symbolKey == sym.id || it.id == sym.id }
                                            mItem != null && mItem.price > 0.0 && (mItem.status == PriceStatus.VALID || mItem.status == PriceStatus.STALE)
                                        } else {
                                            true
                                        }
                                    }
                                }
                                visiblePredictionSymbols.forEach { item ->
                                    val isSelected = selectedSymbol == item.id
                                    val bgBrush = if (isSelected) {
                                        Brush.horizontalGradient(listOf(EmeraldPrimary, Color(0xFF007799)))
                                    } else {
                                        SolidColor(colors.cardElevated)
                                    }
                                    val borderColor = if (isSelected) EmeraldGlow else colors.cardBorder

                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(bgBrush)
                                            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                                            .clickable {
                                                selectedSymbol = item.id
                                                isEditMode = false
                                                statusMessage = null
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = item.title,
                                                color = if (isSelected) Color.White else colors.textPrimary,
                                                fontSize = 12.5.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            )
                                            if (item.subtitle.isNotEmpty()) {
                                                Text(
                                                    text = "(${item.subtitle})",
                                                    color = if (isSelected) Color.White.copy(alpha = 0.8f) else colors.textMuted,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 1.5. Interactive Price Trend Chart (Daily, Weekly, Monthly) for Selected Symbol
                        PredictionSymbolChartCard(
                            selectedSymbol = selectedSymbol,
                            marketItems = marketItems
                        )

                        // Status / Notification Message
                        AnimatedVisibility(visible = statusMessage != null) {
                            statusMessage?.let { msg ->
                                val msgBg = if (isErrorStatus) (if (colors.isDark) Color(0xFF331114) else Color(0xFFFFEBEE)) else (if (colors.isDark) Color(0xFF0D3325) else Color(0xFFE8F5E9))
                                val msgBorder = if (isErrorStatus) Color(0xFFFF5252) else EmeraldGlow
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(msgBg)
                                        .border(1.dp, msgBorder, RoundedCornerShape(12.dp))
                                        .padding(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isErrorStatus) Icons.Default.Info else Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = if (isErrorStatus) Color(0xFFFF5252) else EmeraldGlow,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = msg,
                                            color = colors.textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        // 2. Voting Form Card OR Friday Settlement Evaluation Card
                        val isFriday = isTehranFriday()
                        val isWeekClosed = resultData?.isFridayOrClosed == true
                        val actualResult = resultData?.actualResult
                        val hasVoteInCurrentWeek = userRegisteredVote != null && !isWeekClosed

                        if (isFriday) {
                            // Friday / Settled Mode UI: در روز جمعه ثبت رأی بسته است و کارنامه ارزیابی نمایش داده می‌شود
                            FridaySettledResultCard(
                                week = resultData?.week,
                                actualResult = actualResult,
                                symbolTitle = resultData?.symbolTitle ?: selectedSymbol,
                                userVote = userRegisteredVote,
                                isActuallyFriday = true
                            )
                        } else {
                            // روزهای شنبه تا پنج‌شنبه: فرم ثبت/ویرایش پیش‌بینی در بالای صفحه همیشه آماده است
                            val currentMatchedItem = remember(selectedSymbol, marketItems) {
                                marketItems.firstOrNull { it.id.equals(selectedSymbol, ignoreCase = true) || it.symbolKey.equals(selectedSymbol, ignoreCase = true) }
                            }
                            val currentBasePrice = currentMatchedItem?.price ?: when (selectedSymbol) {
                                "bitcoin" -> 96000.0
                                "ethereum" -> 2700.0
                                "gold18" -> 23100000.0
                                "gold24" -> 26421000.0
                                "coin" -> 73000000.0
                                "bahar" -> 68000000.0
                                "nim" -> 38000000.0
                                "rob" -> 22000000.0
                                "mesghal" -> 85840000.0
                                "dollar" -> 93500.0
                                "eur" -> 98200.0
                                "aed" -> 25400.0
                                "ons" -> 2940.0
                                else -> 100000.0
                            }
                            val currentCurrency = currentMatchedItem?.currency ?: if (selectedSymbol in listOf("bitcoin", "ethereum", "ons", "silver_ons", "oil")) "دلار" else "تومان"

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .frostedGlassCard(colors, RoundedCornerShape(18.dp))
                                    .padding(14.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // Header: ثبت یا ویرایش رای
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Psychology,
                                                contentDescription = null,
                                                tint = GoldLight,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = if (hasVoteInCurrentWeek && !isEditMode) {
                                                    "رای ثبت‌شده شما"
                                                } else if (isWeekClosed) {
                                                    "ثبت پیش‌بینی هفته جدید"
                                                } else {
                                                    "ثبت پیش‌بینی شما"
                                                },
                                                color = colors.textPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        if (hasVoteInCurrentWeek && !isEditMode) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(colors.cardElevated)
                                                    .border(1.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                                    .clickable { isEditMode = true }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Edit,
                                                        contentDescription = null,
                                                        tint = CyanAccent,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = "ویرایش رای",
                                                        color = CyanAccent,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        } else if (isWeekClosed) {
                                            val openBadgeColor = if (!colors.isDark) Color(0xFF047857) else EmeraldGlow
                                            val openBadgeBg = if (!colors.isDark) Color(0xFFD1FAE5) else EmeraldGlow.copy(alpha = 0.15f)
                                            val openBadgeBorder = if (!colors.isDark) Color(0xFF059669) else EmeraldGlow.copy(alpha = 0.4f)
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(openBadgeBg)
                                                    .border(1.dp, openBadgeBorder, RoundedCornerShape(8.dp))
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = "هفته جدید باز است",
                                                    color = openBadgeColor,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }

                                    val showBazaarLoginCard = com.example.data.util.StoreDetectionManager.shouldShowBazaarLogin(context)
                                    if (!isBazaarLoggedIn && showBazaarLoginCard) {
                                        // کارت ساده و جمع‌وجور ورود با کافه‌بازار
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(if (colors.isDark) Color(0xFF112217) else Color(0xFFE8F5E9))
                                                .border(
                                                    1.dp,
                                                    if (colors.isDark) Color(0xFF2E7D32).copy(alpha = 0.5f) else Color(0xFFA5D6A7),
                                                    RoundedCornerShape(14.dp)
                                                )
                                                .clickable { launchBazaarAuth() }
                                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(0xFF2E7D32).copy(alpha = 0.18f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.ShoppingBag,
                                                            contentDescription = null,
                                                            tint = Color(0xFF43A047),
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text(
                                                            text = "ورود  ",
                                                            color = colors.textPrimary,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Text(
                                                            text = "جهت ثبت رسمی رای و پیش‌بینی هفتگی",
                                                            color = colors.textSecondary,
                                                            fontSize = 11.sp
                                                        )
                                                    }
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(
                                                            Brush.horizontalGradient(
                                                                listOf(Color(0xFF2E7D32), Color(0xFF43A047))
                                                            )
                                                        )
                                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "ورود سریع",
                                                        color = Color.White,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    } else if (hasVoteInCurrentWeek && !isEditMode) {
                                        val vote = userRegisteredVote!!
                                        val voteColor = when (vote.prediction) {
                                            PredictionType.BULLISH -> EmeraldGlow
                                            PredictionType.BEARISH -> Color(0xFFFF5252)
                                            PredictionType.NEUTRAL -> CyanAccent
                                        }
                                        val voteIcon = when (vote.prediction) {
                                            PredictionType.BULLISH -> Icons.Default.TrendingUp
                                            PredictionType.BEARISH -> Icons.Default.TrendingDown
                                            PredictionType.NEUTRAL -> Icons.Default.RemoveCircleOutline
                                        }

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(colors.cardElevated)
                                                .border(1.dp, voteColor.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                                .padding(12.dp)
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
                                                            .size(34.dp)
                                                            .clip(CircleShape)
                                                            .background(voteColor.copy(alpha = 0.15f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = voteIcon,
                                                            contentDescription = null,
                                                            tint = voteColor,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                    Column {
                                                        Text(
                                                            text = "جهت پیش‌بینی: ${vote.title}",
                                                            color = colors.textPrimary,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Text(
                                                            text = if (vote.prediction == PredictionType.NEUTRAL) "تغییر خنثی / بدون نوسان شدید" else "میزان درصد: ${PersianFormatters.toPersianDigits(String.format(java.util.Locale.US, "%.1f", vote.percentage))}٪",
                                                            color = voteColor,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    }
                                                }

                                                Text(
                                                    text = "رای شما ثبت است ✓",
                                                    color = EmeraldGlow,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    } else {
                                        // Prediction Direction Selection (صعود / خنثی / نزول)
                                        Text(
                                            text = "جهت حرکت قیمت این نماد را پیش‌بینی کنید:",
                                            color = colors.textSecondary,
                                            fontSize = 12.sp
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            // Option 1: صعودی (Bullish)
                                            val isBullish = selectedPrediction == PredictionType.BULLISH
                                            PredictionOptionCard(
                                                title = "صعودی",
                                                icon = Icons.Default.TrendingUp,
                                                isSelected = isBullish,
                                                activeColor = EmeraldGlow,
                                                activeBg = if (colors.isDark) Color(0xFF0B3322) else EmeraldGlow.copy(alpha = 0.2f),
                                                modifier = Modifier.weight(1f),
                                                onClick = { selectedPrediction = PredictionType.BULLISH }
                                            )

                                            // Option 2: خنثی (Neutral)
                                            val isNeutral = selectedPrediction == PredictionType.NEUTRAL
                                            PredictionOptionCard(
                                                title = "خنثی",
                                                icon = Icons.Default.RemoveCircleOutline,
                                                isSelected = isNeutral,
                                                activeColor = CyanAccent,
                                                activeBg = if (colors.isDark) Color(0xFF092938) else CyanAccent.copy(alpha = 0.2f),
                                                modifier = Modifier.weight(1f),
                                                onClick = { selectedPrediction = PredictionType.NEUTRAL }
                                            )

                                            // Option 3: نزولی (Bearish)
                                            val isBearish = selectedPrediction == PredictionType.BEARISH
                                            PredictionOptionCard(
                                                title = "نزولی",
                                                icon = Icons.Default.TrendingDown,
                                                isSelected = isBearish,
                                                activeColor = Color(0xFFFF5252),
                                                activeBg = if (colors.isDark) Color(0xFF3B1215) else Color(0xFFFF5252).copy(alpha = 0.2f),
                                                modifier = Modifier.weight(1f),
                                                onClick = { selectedPrediction = PredictionType.BEARISH }
                                            )
                                        }

                                        // Percentage Slider (کنترلر پیشرفته و جذاب تنظیم درصد پیش‌بینی)
                                        if (selectedPrediction != PredictionType.NEUTRAL) {
                                            val activeThemeColor = if (selectedPrediction == PredictionType.BULLISH) EmeraldGlow else Color(0xFFFF5252)
                                            val sign = if (selectedPrediction == PredictionType.BULLISH) "+" else "-"

                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(colors.cardElevated)
                                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                                                    .padding(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(14.dp)
                                            ) {
                                                // Header with title and clean percentage label
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text(
                                                            text = if (selectedPrediction == PredictionType.BULLISH) "میزان درصد صعود مورد نظر" else "میزان درصد افت مورد نظر",
                                                            color = colors.textPrimary,
                                                            fontSize = 13.5.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Text(
                                                            text = "بین ۰.۵ تا ۲۰.۰ درصد نوسان هفتگی",
                                                            color = colors.textMuted,
                                                            fontSize = 11.sp
                                                        )
                                                    }

                                                    Text(
                                                        text = "$sign${PersianFormatters.toPersianDigits(String.format(java.util.Locale.US, "%.1f", percentageValue.coerceIn(0.5, 20.0)))} ٪",
                                                        color = activeThemeColor,
                                                        fontSize = 16.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }

                                                // Custom Styled Visual Seek Bar with Track Indicator
                                                Column(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Slider(
                                                        value = percentageValue.coerceIn(0.5, 20.0).toFloat(),
                                                        onValueChange = { newVal ->
                                                            percentageValue = (Math.round(newVal * 10.0) / 10.0).coerceIn(0.5, 20.0)
                                                        },
                                                        valueRange = 0.5f..20.0f,
                                                        steps = 38,
                                                        colors = SliderDefaults.colors(
                                                            thumbColor = activeThemeColor,
                                                            activeTrackColor = activeThemeColor,
                                                            inactiveTrackColor = if (colors.isDark) Color(0xFF22303C) else Color(0xFFE0E0E0)
                                                        )
                                                    )

                                                    // Scale markers for 0.5%, 5%, 10%, 15%, 20%
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 4.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(text = "۰.۵٪", color = colors.textMuted, fontSize = 10.sp)
                                                        Text(text = "۵٪", color = colors.textMuted, fontSize = 10.sp)
                                                        Text(text = "۱۰٪", color = colors.textMuted, fontSize = 10.sp)
                                                        Text(text = "۱۵٪", color = colors.textMuted, fontSize = 10.sp)
                                                        Text(text = "۲۰٪", color = colors.textMuted, fontSize = 10.sp)
                                                    }
                                                }

                                                // Quick Preset Percentage Chips (دکمه‌های انتخاب سریع درصد)
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    listOf(1.5, 3.0, 5.0, 10.0, 15.0, 20.0).forEach { pVal ->
                                                        val isCur = Math.abs(percentageValue - pVal) < 0.1
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .background(
                                                                    if (isCur) activeThemeColor.copy(alpha = 0.22f) else colors.cardBackground
                                                                )
                                                                .border(
                                                                    1.2.dp,
                                                                    if (isCur) activeThemeColor else colors.cardBorder.copy(alpha = 0.6f),
                                                                    RoundedCornerShape(10.dp)
                                                                )
                                                                .clickable { percentageValue = pVal }
                                                                .padding(vertical = 8.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = "${PersianFormatters.toPersianDigits(pVal.toString())}٪",
                                                                color = if (isCur) activeThemeColor else colors.textSecondary,
                                                                fontSize = 12.sp,
                                                                fontWeight = if (isCur) FontWeight.ExtraBold else FontWeight.Medium
                                                            )
                                                        }
                                                    }
                                                }

                                                // Live Target Price calculation banner based on slider movement
                                                if (currentBasePrice > 0) {
                                                    val factor = if (selectedPrediction == PredictionType.BULLISH) {
                                                        1.0 + (percentageValue / 100.0)
                                                    } else {
                                                        1.0 - (percentageValue / 100.0)
                                                    }
                                                    val calculatedTargetPrice = currentBasePrice * factor
                                                    val priceFormatter = if (currentCurrency == "دلار" || currentBasePrice < 10000) {
                                                        java.text.DecimalFormat("#,##0.00")
                                                    } else {
                                                        java.text.DecimalFormat("#,###")
                                                    }
                                                    val formattedTargetPrice = PersianFormatters.toPersianDigits(priceFormatter.format(calculatedTargetPrice))
                                                    val formattedBasePrice = PersianFormatters.toPersianDigits(priceFormatter.format(currentBasePrice))

                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .background(activeThemeColor.copy(alpha = 0.12f))
                                                            .border(1.dp, activeThemeColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = if (selectedPrediction == PredictionType.BULLISH) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                                                                    contentDescription = null,
                                                                    tint = activeThemeColor,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                                Column {
                                                                    Text(
                                                                        text = if (selectedPrediction == PredictionType.BULLISH) "قیمت هدف پیش‌بینی شما:" else "کف قیمتی پیش‌بینی شما:",
                                                                        color = colors.textPrimary,
                                                                        fontSize = 12.sp,
                                                                        fontWeight = FontWeight.Bold
                                                                    )
                                                                    Text(
                                                                        text = "پایه: $formattedBasePrice $currentCurrency",
                                                                        color = colors.textMuted,
                                                                        fontSize = 10.5.sp
                                                                    )
                                                                }
                                                            }

                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                            ) {
                                                                val targetPriceColor = if (!colors.isDark) {
                                                                    if (selectedPrediction == PredictionType.BULLISH) Color(0xFF047857) else Color(0xFFDC2626)
                                                                } else activeThemeColor

                                                                Text(
                                                                    text = formattedTargetPrice,
                                                                    color = targetPriceColor,
                                                                    fontSize = 16.5.sp,
                                                                    fontWeight = FontWeight.Black
                                                                )
                                                                Text(
                                                                    text = currentCurrency,
                                                                    color = targetPriceColor.copy(alpha = 0.9f),
                                                                    fontSize = 11.5.sp,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            // Explanation for Neutral
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(colors.cardElevated)
                                                    .padding(10.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Info,
                                                        contentDescription = null,
                                                        tint = CyanAccent,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Text(
                                                        text = "در وضعیت خنثی، درصد نوسان ۰٪ در نظر گرفته می‌شود.",
                                                        color = colors.textSecondary,
                                                        fontSize = 11.5.sp
                                                    )
                                                }
                                            }
                                        }

                                        // Submit Action Button (بصورت پیش‌فرض مخفی است و فقط در صورت پاسخ موفق و آنلاین بودن سرور نمایش داده می‌شود)
                                        val isServerOnline = resultData != null && resultData?.success == true
                                        if (isServerOnline) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(50.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(
                                                        if (canPostPrediction) {
                                                            Brush.horizontalGradient(
                                                                listOf(EmeraldPrimary, Color(0xFF0088A8))
                                                            )
                                                        } else {
                                                            Brush.horizontalGradient(
                                                                listOf(colors.cardElevated, colors.cardElevated)
                                                            )
                                                        }
                                                    )
                                                    .border(
                                                        if (canPostPrediction) 0.dp else 1.dp,
                                                        if (canPostPrediction) Color.Transparent else colors.cardBorder,
                                                        RoundedCornerShape(14.dp)
                                                    )
                                                    .clickable(enabled = canPostPrediction && !isSubmitting) {
                                                        if (!canPostPrediction) {
                                                            Toast
                                                                .makeText(
                                                                    context,
                                                                    "ثبت پیش‌بینی تا ۲ روز پس از اولین نصب فعال خواهد شد.",
                                                                    Toast.LENGTH_LONG
                                                                )
                                                                .show()
                                                            return@clickable
                                                        }

                                                        if (!isBazaarLoggedIn || bazaarAccountId.isBlank()) {
                                                            Toast
                                                                .makeText(
                                                                    context,
                                                                    "برای ثبت پیش‌بینی، ابتدا باید به حساب وارد شوید.",
                                                                    Toast.LENGTH_LONG
                                                                )
                                                                .show()
                                                            launchBazaarAuth()
                                                            return@clickable
                                                        }

                                                        focusManager.clearFocus()
                                                        keyboardController?.hide()

                                                        scope.launch {
                                                            isSubmitting = true
                                                            statusMessage = null
                                                            isErrorStatus = false

                                                            val profileMobile = profilePrefs.getString(KEY_BAZAAR_PHONE, "")?.takeIf { it.isNotBlank() }
                                                                ?: profilePrefs.getString(KEY_PROFILE_MOBILE, "")?.takeIf { it.isNotBlank() }
                                                                ?: prefs.getString(KEY_USER_MOBILE, "") ?: ""

                                                            val req = PredictionSubmitRequest(
                                                                email = userEmail.takeIf { it.isNotBlank() },
                                                                mobile = profileMobile.ifBlank { "09000000000" },
                                                                bazaarAccountId = bazaarAccountId,
                                                                symbol = selectedSymbol,
                                                                prediction = selectedPrediction,
                                                                percentage = if (selectedPrediction == PredictionType.NEUTRAL) 0.0 else percentageValue
                                                            )

                                                            val resp = PredictionApiClient.submitPrediction(req)
                                                            if (resp.success) {
                                                                statusMessage = resp.message ?: "رای شما با موفقیت ثبت شد."
                                                                isErrorStatus = false
                                                                userRegisteredVote = resp.userVote
                                                                isEditMode = false
                                                                // Refresh report
                                                                loadResult()
                                                            } else {
                                                                val rawMsg = resp.errorMessage ?: "خطا در ثبت رای."
                                                                statusMessage = rawMsg.replace("ntrading.ir", "Zarafzar", ignoreCase = true)
                                                                isErrorStatus = true
                                                            }
                                                            isSubmitting = false
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isSubmitting) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(22.dp),
                                                        strokeWidth = 2.5.dp,
                                                        color = Color.White
                                                    )
                                                } else {
                                                    Text(
                                                        text = if (hasVoteInCurrentWeek && isEditMode) {
                                                            "بروزرسانی و ثبت مجدد رای"
                                                        } else if (isWeekClosed) {
                                                            "ثبت پیش‌بینی هفته جدید"
                                                        } else {
                                                            "ثبت رسمی پیش‌بینی"
                                                        },
                                                        color = if (canPostPrediction) Color.White else colors.textMuted,
                                                        fontSize = 14.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        } else if (isLoadingResult) {
                                            // در زمان انتظار برای دریافت پاسخ سرور
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(46.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(colors.cardElevated)
                                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp,
                                                        color = CyanAccent
                                                    )
                                                    Text(
                                                        text = "در حال بررسی وضعیت اتصال به سرور نظرسنجی...",
                                                        color = colors.textMuted,
                                                        fontSize = 12.sp
                                                    )
                                                }
                                            }
                                        } else {
                                            // در صورت قطعی یا عدم دریافت پاسخ موفق از سرور
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(if (colors.isDark) Color(0xFF221616) else Color(0xFFFFEBEE))
                                                    .border(1.dp, Color(0xFFFF5252).copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                                    .clickable { loadResult() }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Refresh,
                                                        contentDescription = null,
                                                        tint = Color(0xFFFF5252),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Text(
                                                        text = "سرور نظرسنجی در دسترس نیست (لمس برای تلاش مجدد)",
                                                        color = if (colors.isDark) Color(0xFFFF9999) else Color(0xFFC62828),
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 3. Community Results & Report Section
                        resultData?.let { report ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .frostedGlassCard(colors, RoundedCornerShape(18.dp))
                                    .padding(14.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // Section Header: آمار نتایج نظرسنجی
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Leaderboard,
                                                contentDescription = null,
                                                tint = CyanAccent,
                                                modifier = Modifier.size(19.dp)
                                            )
                                            Text(
                                                text = "نتایج نظرسنجی نماد ${report.symbolTitle}",
                                                color = colors.textPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        // Participants Badge
                                        val participantsColor = if (!colors.isDark) Color(0xFF047857) else EmeraldGlow
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (!colors.isDark) Color(0xFFD1FAE5) else colors.cardElevated)
                                                .border(1.dp, if (!colors.isDark) Color(0xFF059669).copy(alpha = 0.5f) else EmeraldGlow.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.People,
                                                    contentDescription = null,
                                                    tint = participantsColor,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = "${PersianFormatters.toPersianDigits(report.participants.toString())} شرکت‌کننده",
                                                    color = participantsColor,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }

                                    // Multi-Segment Visual Progress Bar (طراحی یکدست و تمیز بدون گرادینت)
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val totalPct = report.bullishPercent + report.neutralPercent + report.bearishPercent
                                        val bullWeight = if (totalPct > 0) (report.bullishPercent.toFloat() / totalPct.toFloat()).coerceAtLeast(0.01f) else 0.33f
                                        val neutWeight = if (totalPct > 0) (report.neutralPercent.toFloat() / totalPct.toFloat()).coerceAtLeast(0.01f) else 0.33f
                                        val bearWeight = if (totalPct > 0) (report.bearishPercent.toFloat() / totalPct.toFloat()).coerceAtLeast(0.01f) else 0.33f

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(14.dp)
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(if (colors.isDark) Color(0xFF141E26) else Color(0xFFE0E0E0))
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(7.dp))
                                            ) {
                                                if (report.bullishPercent > 0 || totalPct <= 0) {
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(bullWeight)
                                                            .fillMaxHeight()
                                                            .background(EmeraldGlow)
                                                    )
                                                }
                                                if (report.neutralPercent > 0 || totalPct <= 0) {
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(neutWeight)
                                                            .fillMaxHeight()
                                                            .background(CyanAccent)
                                                    )
                                                }
                                                if (report.bearishPercent > 0 || totalPct <= 0) {
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(bearWeight)
                                                            .fillMaxHeight()
                                                            .background(Color(0xFFFF5252))
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // 3 Breakdown Metric Cards: صعودی / خنثی / نزولی
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        // Card 1: صعودی
                                        ResultBreakdownMetricCard(
                                            title = "صعودی",
                                            percentage = report.bullishPercent,
                                            votesCount = report.bullishVotes,
                                            averageVal = report.averageBullish,
                                            themeColor = EmeraldGlow,
                                            isBullish = true,
                                            modifier = Modifier.weight(1f)
                                        )

                                        // Card 2: خنثی
                                        ResultBreakdownMetricCard(
                                            title = "خنثی",
                                            percentage = report.neutralPercent,
                                            votesCount = report.neutralVotes,
                                            averageVal = 0.0,
                                            themeColor = CyanAccent,
                                            isNeutral = true,
                                            modifier = Modifier.weight(1f)
                                        )

                                        // Card 3: نزولی
                                        ResultBreakdownMetricCard(
                                            title = "نزولی",
                                            percentage = report.bearishPercent,
                                            votesCount = report.bearishVotes,
                                            averageVal = report.averageBearish,
                                            themeColor = Color(0xFFFF5252),
                                            isBearish = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        // 4. کارنامه و نتایج هفته قبل (نمایش در انتهای صفحه بالای دکمه بازگشت در روزهای غیر از جمعه)
                        if (!isFriday && isWeekClosed && actualResult != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            FridaySettledResultCard(
                                week = resultData?.week,
                                actualResult = actualResult,
                                symbolTitle = resultData?.symbolTitle ?: selectedSymbol,
                                userVote = userRegisteredVote,
                                isActuallyFriday = false
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Bottom Close Button in scrollable content
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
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
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(80.dp))
                    }
                }
            }
        }
    }
}
}

@Composable
private fun PredictionOptionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    activeColor: Color,
    activeBg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val bgAnimated by animateColorAsState(if (isSelected) activeBg else colors.cardElevated, label = "bg")
    val borderAnimated by animateColorAsState(if (isSelected) activeColor else colors.cardBorder, label = "border")

    Box(
        modifier = modifier
            .height(80.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgAnimated)
            .border(1.5.dp, borderAnimated, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) activeColor else colors.textSecondary,
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = title,
                color = if (!colors.isDark) Color.Black else if (isSelected) Color.White else colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun isTehranFriday(): Boolean {
    val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Tehran"))
    return cal.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.FRIDAY
}

@Composable
private fun FridaySettledResultCard(
    week: PredictionWeekInfo?,
    actualResult: PredictionActualResult?,
    symbolTitle: String,
    userVote: UserVoteInfo?,
    isActuallyFriday: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .frostedGlassCard(colors, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isActuallyFriday) Icons.Default.Lock else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (isActuallyFriday) GoldLight else EmeraldGlow,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isActuallyFriday) (week?.displayTitle ?: "کارنامه و نتایج نهایی هفته قبل") else "کارنامه و نتایج نهایی هفته قبل",
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                val settledBadgeColor = if (isActuallyFriday) {
                    if (!colors.isDark) Color(0xFFB45309) else GoldLight
                } else {
                    if (!colors.isDark) Color(0xFF047857) else EmeraldGlow
                }
                val settledBadgeBg = if (isActuallyFriday) {
                    if (colors.isDark) Color(0xFF382D12) else Color(0xFFFEF3C7)
                } else {
                    if (colors.isDark) Color(0xFF0D3325) else Color(0xFFD1FAE5)
                }
                val settledBadgeBorder = if (isActuallyFriday) {
                    if (!colors.isDark) Color(0xFFD97706).copy(alpha = 0.5f) else GoldLight.copy(alpha = 0.5f)
                } else {
                    if (!colors.isDark) Color(0xFF059669).copy(alpha = 0.5f) else EmeraldGlow.copy(alpha = 0.5f)
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(settledBadgeBg)
                        .border(1.dp, settledBadgeBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isActuallyFriday) "🔒 دوره بسته شد (جمعه)" else "تسویه هفته گذشته ✓",
                        color = settledBadgeColor,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Friday Explanatory Notice
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (colors.isDark && colors.isGlass) colors.cardElevated else if (colors.isDark) Color(0xFF17232D) else Color(0xFFE3F2FD))
                    .border(1.dp, if (colors.isDark && colors.isGlass) colors.cardBorder else CyanAccent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(18.dp).padding(top = 2.dp)
                    )
                    Text(
                        text = if (isActuallyFriday) {
                            "در روز جمعه امکان ثبت رأی وجود ندارد. در این روز نتایج قطعی بازار و کارنامه پیش‌بینی نمایش داده می‌شود. ثبت رأی برای هفته جدید از بامداد روز شنبه آغاز خواهد شد."
                        } else {
                            "نتایج قطعی بازار و کارنامه هفته گذشته در این بخش ثبت شده است. ثبت رأی برای دوره جدید هم‌اکنون در بالای صفحه فعال است و می‌توانید پیش‌بینی جدید خود را ثبت نمایید."
                        },
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp
                    )
                }
            }

            // 1. Actual Market Outcome Section (نتیجه واقعی بازار)
            Text(
                text = "نتیجه قطعی بازار برای $symbolTitle:",
                color = colors.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )

            val actualType = actualResult?.actual
            val actualColor = when (actualType) {
                PredictionType.BULLISH -> EmeraldGlow
                PredictionType.BEARISH -> Color(0xFFFF5252)
                PredictionType.NEUTRAL -> CyanAccent
                null -> colors.textSecondary
            }
            val actualIcon = when (actualType) {
                PredictionType.BULLISH -> Icons.Default.TrendingUp
                PredictionType.BEARISH -> Icons.Default.TrendingDown
                PredictionType.NEUTRAL -> Icons.Default.RemoveCircleOutline
                null -> Icons.Default.HelpOutline
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.cardElevated)
                    .border(1.dp, actualColor.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                                    .background(actualColor.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = actualIcon,
                                    contentDescription = null,
                                    tint = actualColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "روند قطعی بازار: ${actualType?.title ?: "در حال محاسبه"}",
                                    color = colors.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (actualResult?.changePercent != null) {
                                    val prefix = if (actualResult.changePercent >= 0) "+" else ""
                                    val volColor = if (!colors.isDark) {
                                        when (actualType) {
                                            PredictionType.BULLISH -> Color(0xFF047857)
                                            PredictionType.BEARISH -> Color(0xFFDC2626)
                                            PredictionType.NEUTRAL -> Color(0xFF0284C7)
                                            null -> colors.textPrimary
                                        }
                                    } else actualColor
                                    Text(
                                        text = "میزان نوسان کل: $prefix${PersianFormatters.toPersianDigits(String.format(java.util.Locale.US, "%.2f", actualResult.changePercent))}٪",
                                        color = volColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (actualResult?.isSettled == true) {
                            val settledColor = if (!colors.isDark) Color(0xFF047857) else EmeraldGlow
                            val settledBg = if (!colors.isDark) Color(0xFFD1FAE5) else EmeraldGlow.copy(alpha = 0.15f)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(settledBg)
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "تسویه شده ✓",
                                    color = settledColor,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Price details if available (Start & End Price)
                    if (actualResult?.startPrice != null || actualResult?.endPrice != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (colors.isDark) Color(0xFF0F1A22) else Color(0xFFEEEEEE))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            actualResult.startPrice?.let { sPrice ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "قیمت آغاز دوره",
                                        color = colors.textMuted,
                                        fontSize = 10.sp
                                    )
                                    Text(
                                        text = PersianFormatters.toPersianDigits(String.format(java.util.Locale.US, "%,.2f", sPrice).replace(".00", "")),
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            actualResult.endPrice?.let { ePrice ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "قیمت پایان دوره",
                                        color = colors.textMuted,
                                        fontSize = 10.sp
                                    )
                                    Text(
                                        text = PersianFormatters.toPersianDigits(String.format(java.util.Locale.US, "%,.2f", ePrice).replace(".00", "")),
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. User Prediction Accuracy Evaluation (ارزیابی پیش‌بینی شما)
            Text(
                text = "کارنامه و وضعیت پیش‌بینی شما:",
                color = colors.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )

            if (userVote != null) {
                val isCorrect = actualType != null && userVote.prediction == actualType

                if (isCorrect) {
                    // Correct Prediction Celebration Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (colors.isDark) Color(0xFF0D3322) else Color(0xFFE8F5E9))
                            .border(1.5.dp, EmeraldGlow, RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldGlow.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EmojiEvents,
                                    contentDescription = null,
                                    tint = GoldLight,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "پیش‌بینی شما درست بود! 🎯🎉",
                                        color = EmeraldGlow,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "پیش‌بینی شما برای این هفته «${userVote.title}» (${if (userVote.prediction == PredictionType.NEUTRAL) "۰" else PersianFormatters.toPersianDigits(String.format(java.util.Locale.US, "%.1f", userVote.percentage))}٪) بود که با نتیجه قطعی بازار کاملاً همخوانی داشت.",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }
                } else if (actualType != null) {
                    // Incorrect Prediction Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (colors.isDark) Color(0xFF331418) else Color(0xFFFFEBEE))
                            .border(1.dp, Color(0xFFFF5252).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF5252).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Cancel,
                                    contentDescription = null,
                                    tint = Color(0xFFFF5252),
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "پیش‌بینی شما محقق نشد",
                                    color = Color(0xFFFF5252),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "پیش‌بینی ثبت‌شده شما «${userVote.title}» (${if (userVote.prediction == PredictionType.NEUTRAL) "۰" else PersianFormatters.toPersianDigits(String.format(java.util.Locale.US, "%.1f", userVote.percentage))}٪) بود، در حالی که روند نهایی بازار «${actualType.title}» رقم خورد.",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }
                } else {
                    // User voted but actual result not settled yet
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.cardElevated)
                            .border(1.dp, CyanAccent.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "پیش‌بینی شما: «${userVote.title}» - در انتظار نهایی شدن قیمت‌های پایانی بازار.",
                                color = colors.textPrimary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            } else {
                // User did not participate in this week's survey
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.cardElevated)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.HelpOutline,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "شما در نظرسنجی این دوره شرکت نکرده بودید.",
                                color = colors.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (isActuallyFriday) {
                                    "برای شرکت در نظرسنجی دوره جدید، فردا (شنبه) مراجعه فرمایید."
                                } else {
                                    "هم‌اکنون نظرسنجی دوره جدید فعال است و می‌توانید در بالای صفحه شرکت نمایید."
                                },
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultBreakdownMetricCard(
    title: String,
    percentage: Double,
    votesCount: Int,
    averageVal: Double,
    themeColor: Color,
    isBullish: Boolean = false,
    isNeutral: Boolean = false,
    isBearish: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.cardElevated)
            .border(1.dp, themeColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = if (!colors.isDark) Color.Black else themeColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "${PersianFormatters.toPersianDigits(String.format(java.util.Locale.US, "%.1f", percentage))}٪",
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "${PersianFormatters.toPersianDigits(votesCount.toString())} رای",
                color = colors.textSecondary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium
            )

            if (!isNeutral && averageVal > 0) {
                val prefix = if (isBullish) "+" else "-"
                Text(
                    text = "میانگین: $prefix${PersianFormatters.toPersianDigits(String.format(java.util.Locale.US, "%.1f", averageVal))}٪",
                    color = themeColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun PredictionHistoryTabContent(
    isBazaarLoggedIn: Boolean,
    bazaarAccountId: String,
    historyData: PredictionHistoryData?,
    isLoading: Boolean,
    selectedFilterSymbol: String,
    onFilterSymbolChanged: (String) -> Unit,
    onLoginWithBazaar: () -> Unit,
    onRefresh: () -> Unit,
    onOpenProfile: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val showBazaarLoginCard = com.example.data.util.StoreDetectionManager.shouldShowBazaarLogin(context)

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if ((!isBazaarLoggedIn || bazaarAccountId.isBlank()) && showBazaarLoginCard) {
            // کارت ساده و جمع‌وجور ورود با کافه‌بازار در تب تاریخچه
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (colors.isDark) Color(0xFF112217) else Color(0xFFE8F5E9))
                    .border(
                        1.dp,
                        if (colors.isDark) Color(0xFF2E7D32).copy(alpha = 0.5f) else Color(0xFFA5D6A7),
                        RoundedCornerShape(14.dp)
                    )
                    .clickable { onLoginWithBazaar() }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF2E7D32).copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ShoppingBag,
                                contentDescription = null,
                                tint = Color(0xFF43A047),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "ورود به حساب ",
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "جهت استعلام سوابق، رتبه و کارنامه",
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF2E7D32), Color(0xFF43A047))
                                )
                            )
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "ورود سریع",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Symbol Filter Chips
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "فیلتر بر اساس نماد:",
                color = colors.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // "All Symbols" chip
                val isAllSelected = selectedFilterSymbol == "all"
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isAllSelected) CyanAccent.copy(alpha = 0.2f) else colors.cardElevated)
                        .border(1.dp, if (isAllSelected) CyanAccent else colors.cardBorder, RoundedCornerShape(10.dp))
                        .clickable { onFilterSymbolChanged("all") }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "همه نمادها",
                        color = if (isAllSelected) CyanAccent else colors.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = if (isAllSelected) FontWeight.Bold else FontWeight.Normal
                    )
                }

                POPULAR_PREDICTION_SYMBOLS.forEach { symbolItem ->
                    val isSelected = selectedFilterSymbol == symbolItem.id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) CyanAccent.copy(alpha = 0.2f) else colors.cardElevated)
                            .border(1.dp, if (isSelected) CyanAccent else colors.cardBorder, RoundedCornerShape(10.dp))
                            .clickable { onFilterSymbolChanged(symbolItem.id) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = symbolItem.title,
                            color = if (isSelected) CyanAccent else colors.textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        // Performance Statistics Summary Card
        val statistics = historyData?.statistics
        if (statistics != null && statistics.totalPredictions > 0) {
            PredictionHistoryPerformanceCard(statistics = statistics)
        }

        // List of history items
        Text(
            text = "فهرست سوابق نظرسنجی و پیش‌بینی‌ها:",
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        color = CyanAccent,
                        strokeWidth = 3.dp
                    )
                    Text(
                        text = "در حال دریافت سوابق از سرور...",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        } else if (historyData != null && !historyData.success && historyData.errorMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.cardElevated)
                    .border(1.dp, Color(0xFFFF5252).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val displayErrorMessage = (historyData.errorMessage ?: "خطا در دریافت اطلاعات")
                        .replace("ntrading.ir", "Zarafzar", ignoreCase = true)
                    Text(
                        text = displayErrorMessage,
                        color = Color(0xFFFF5252),
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.cardBackground)
                            .clickable(onClick = onRefresh)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "تلاش مجدد",
                            color = CyanAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        } else if (historyData?.history.isNullOrEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.cardElevated)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(36.dp)
                    )
                    val emptyMessage = if (!isBazaarLoggedIn || bazaarAccountId.isBlank()) {
                        if (showBazaarLoginCard) "برای مشاهده سوابق، لطفاً به حساب وارد شوید." else "هیچ سابقه پیش‌بینی برای این نماد ثبت نشده است."
                    } else {
                        "هیچ سابقه پیش‌بینی برای این نماد ثبت نشده است."
                    }
                    Text(
                        text = emptyMessage,
                        color = colors.textSecondary,
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "با شرکت در نظرسنجی‌های هفتگی، کارنامه و رتبه شما محاسبه خواهد شد.",
                        color = colors.textMuted,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            // Render History Items (Sorted Newest First)
            val itemsList = historyData?.history ?: emptyList()
            val sortedList = remember(itemsList) {
                itemsList.sortedWith(
                    compareByDescending<PredictionHistoryItem> { it.createdAt ?: "" }
                        .thenByDescending { ((it.week?.year ?: 0) * 100) + (it.week?.number ?: 0) }
                )
            }
            sortedList.forEach { item ->
                PredictionHistoryItemCard(item = item)
            }
        }

        if (onDismiss != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(CyanAccent, Color(0xFF007799))
                        )
                    )
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "بستن و بازگشت به صفحه اصلی",
                    color = Color(0xFF041014),
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(80.dp))
    }
}

@Composable
fun PredictionHistoryPerformanceCard(
    statistics: PredictionStatistics,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val accuracyColor = if (!colors.isDark) Color(0xFFB45309) else GoldLight
    val accuracyBg = if (!colors.isDark) Color(0xFFFEF3C7) else GoldLight.copy(alpha = 0.15f)
    val accuracyBorder = if (!colors.isDark) Color(0xFFD97706).copy(alpha = 0.4f) else GoldLight.copy(alpha = 0.4f)

    val correctColor = if (!colors.isDark) Color(0xFF047857) else EmeraldGlow
    val wrongColor = if (!colors.isDark) Color(0xFFDC2626) else Color(0xFFFF5252)
    val pendingColor = if (!colors.isDark) Color(0xFF0284C7) else CyanAccent
    val totalLabelColor = if (!colors.isDark) Color(0xFF334155) else colors.textMuted

    Box(
        modifier = modifier
            .fillMaxWidth()
            .frostedGlassCard(colors, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Title & Accuracy Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.QueryStats,
                        contentDescription = null,
                        tint = accuracyColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "کارنامه و درصد دقت شما",
                        color = colors.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accuracyBg)
                        .border(1.dp, accuracyBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "دقت: ${statistics.accuracyText}",
                        color = accuracyColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 4 Metrics Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Metric 1: Total
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardElevated)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "کل نظرسنجی‌ها",
                            color = totalLabelColor,
                            fontSize = 10.5.sp,
                            fontWeight = if (!colors.isDark) FontWeight.Medium else FontWeight.Normal
                        )
                        Text(
                            text = statistics.totalPredictions.toString(),
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Metric 2: Correct
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardElevated)
                        .border(1.dp, correctColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "پیش‌بینی درست",
                            color = correctColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = statistics.correct.toString(),
                            color = correctColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Metric 3: Wrong
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardElevated)
                        .border(1.dp, wrongColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "نادرست",
                            color = wrongColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = statistics.wrong.toString(),
                            color = wrongColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Metric 4: Pending
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardElevated)
                        .border(1.dp, pendingColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "در انتظار",
                            color = pendingColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = statistics.pending.toString(),
                            color = pendingColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PredictionHistoryItemCard(
    item: PredictionHistoryItem,
    modifier: Modifier = Modifier
) {
    val result = item.result
    val pred = item.prediction
    val week = item.week

    val isSettled = result?.isSettled == true
    val isCorrect = isSettled && result?.status?.equals("correct", ignoreCase = true) == true
    val isWrong = isSettled && result?.status?.equals("wrong", ignoreCase = true) == true

    val colors = LocalAppColors.current

    val statusBadgeColor = when {
        isCorrect -> if (!colors.isDark) Color(0xFF047857) else EmeraldGlow
        isWrong -> if (!colors.isDark) Color(0xFFDC2626) else Color(0xFFFF5252)
        else -> if (!colors.isDark) Color(0xFFB45309) else GoldLight
    }

    val statusBadgeBg = when {
        isCorrect -> if (!colors.isDark) Color(0xFFD1FAE5) else EmeraldGlow.copy(alpha = 0.15f)
        isWrong -> if (!colors.isDark) Color(0xFFFEE2E2) else Color(0xFFFF5252).copy(alpha = 0.15f)
        else -> if (!colors.isDark) Color(0xFFFEF3C7) else GoldLight.copy(alpha = 0.15f)
    }

    val statusBorderColor = when {
        isCorrect -> if (!colors.isDark) Color(0xFF059669).copy(alpha = 0.5f) else EmeraldGlow.copy(alpha = 0.6f)
        isWrong -> if (!colors.isDark) Color(0xFFEF4444).copy(alpha = 0.5f) else Color(0xFFFF5252).copy(alpha = 0.5f)
        else -> if (!colors.isDark) Color(0xFF0284C7).copy(alpha = 0.4f) else CyanAccent.copy(alpha = 0.4f)
    }

    val statusBg = when {
        isCorrect -> if (colors.isDark) Color(0xFF0A2218) else Color(0xFFF0FDF4)
        isWrong -> if (colors.isDark) Color(0xFF281115) else Color(0xFFFEF2F2)
        else -> colors.cardElevated
    }

    val statusText = when {
        isCorrect -> "✓ پیش‌بینی درست"
        isWrong -> "✕ پیش‌بینی نادرست"
        else -> result?.statusTitle ?: "⏳ در انتظار تسویه"
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(statusBg)
            .border(1.dp, statusBorderColor, RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Week title & Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val symbolTitle = item.symbol?.title?.takeIf { it.isNotBlank() }
                    val weekTitle = week?.title ?: "دوره هفتگی"
                    val weekNum = if (week != null && week.number > 0) "هفته ${PersianFormatters.toPersianDigits(week.number.toString())}" else ""
                    val yearStr = if (week != null && week.year > 0) "سال ${PersianFormatters.toPersianDigits(week.year.toString())}" else ""
                    val titleParts = mutableListOf<String>()
                    if (!symbolTitle.isNullOrBlank()) {
                        titleParts.add(symbolTitle)
                    }
                    titleParts.addAll(listOf(weekTitle, weekNum, yearStr).filter { it.isNotBlank() })
                    val fullTitle = titleParts.joinToString(" - ")
                    Text(
                        text = fullTitle,
                        color = colors.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if (!item.createdAt.isNullOrBlank()) {
                        val shamsiCreatedAt = PersianFormatters.formatShamsiFromIso(item.createdAt)
                        Text(
                            text = "تاریخ ثبت: $shamsiCreatedAt",
                            color = colors.textMuted,
                            fontSize = 11.sp
                        )
                    }
                }

                // Status Badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(statusBadgeBg)
                        .border(1.dp, statusBadgeColor.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusText,
                        color = statusBadgeColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Divider
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.8.dp)
                    .background(colors.cardBorder.copy(alpha = 0.6f))
            )

            // Content Rows: Prediction vs Reality
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // User Prediction Box
                val predColor = when (pred?.value) {
                    PredictionType.BULLISH -> if (!colors.isDark) Color(0xFF047857) else EmeraldGlow
                    PredictionType.BEARISH -> if (!colors.isDark) Color(0xFFDC2626) else Color(0xFFFF5252)
                    PredictionType.NEUTRAL -> if (!colors.isDark) Color(0xFF0284C7) else CyanAccent
                    null -> colors.textSecondary
                }
                val boxLabelColor = if (!colors.isDark) Color(0xFF334155) else colors.textMuted

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardElevated)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "پیش‌بینی شما:",
                            color = boxLabelColor,
                            fontSize = 11.sp,
                            fontWeight = if (!colors.isDark) FontWeight.Medium else FontWeight.Normal
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = pred?.title ?: "نامشخص",
                                color = predColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (pred != null && pred.percentage > 0) {
                                val prefix = if (pred.value == PredictionType.BULLISH) "+" else if (pred.value == PredictionType.BEARISH) "-" else ""
                                Text(
                                    text = "($prefix${String.format(java.util.Locale.US, "%.1f", pred.percentage)}%)",
                                    color = predColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Market Reality Box
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardElevated)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "نتیجه بازار:",
                            color = boxLabelColor,
                            fontSize = 11.sp,
                            fontWeight = if (!colors.isDark) FontWeight.Medium else FontWeight.Normal
                        )
                        if (isSettled && result != null) {
                            val actualColor = when (result.actual) {
                                PredictionType.BULLISH -> if (!colors.isDark) Color(0xFF047857) else EmeraldGlow
                                PredictionType.BEARISH -> if (!colors.isDark) Color(0xFFDC2626) else Color(0xFFFF5252)
                                PredictionType.NEUTRAL -> if (!colors.isDark) Color(0xFF0284C7) else CyanAccent
                                null -> colors.textSecondary
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = result.actualTitle ?: result.actual?.title ?: "ثبت شده",
                                    color = actualColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (result.changePercent != null) {
                                    val prefix = if (result.changePercent > 0) "+" else ""
                                    Text(
                                        text = "($prefix${String.format(java.util.Locale.US, "%.2f", result.changePercent)}%)",
                                        color = actualColor,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "دوره باز / در حال معامله",
                                color = if (!colors.isDark) Color(0xFF0284C7) else CyanAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Price Details (Start Price & End Price)
            if (result != null && (result.startPrice != null || result.endPrice != null || week?.startPrice != null)) {
                val startP = result.startPrice ?: week?.startPrice
                val endP = result.endPrice

                val latinFormatter = java.text.DecimalFormat("#,###")

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardElevated.copy(alpha = 0.8f))
                        .border(1.dp, colors.cardBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (startP != null && startP > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "شروع:",
                                color = colors.textMuted,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = latinFormatter.format(startP.toLong()),
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (endP != null && endP > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "پایانی:",
                                color = colors.textMuted,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = latinFormatter.format(endP.toLong()),
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive Price Trend Chart Card for the selected prediction symbol.
 * Allows switching between daily (24h), weekly (7d), and monthly (1m) views,
 * with pinch-to-zoom, horizontal pan/scroll, and tap/drag to mark prices.
 */
@Composable
fun PredictionSymbolChartCard(
    selectedSymbol: String,
    marketItems: List<MarketItem>,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    var selectedTimeframe by remember { mutableStateOf("روزانه") }
    var chartData by remember { mutableStateOf<ChartResponseData?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    // Interactive Zoom, Pan, and Marker states
    var zoomScale by remember(selectedSymbol, selectedTimeframe) { mutableFloatStateOf(1.0f) }
    var panOffsetX by remember(selectedSymbol, selectedTimeframe) { mutableFloatStateOf(0f) }
    var selectedPointIndex by remember(selectedSymbol, selectedTimeframe) { mutableStateOf<Int?>(null) }

    val matchedItem = remember(selectedSymbol, marketItems) {
        marketItems.firstOrNull { it.id.equals(selectedSymbol, ignoreCase = true) || it.symbolKey.equals(selectedSymbol, ignoreCase = true) }
    }
    val fallbackBasePrice = matchedItem?.price ?: when (selectedSymbol) {
        "bitcoin" -> 96000.0
        "ethereum" -> 2700.0
        "gold18" -> 23100000.0
        "gold24" -> 26421000.0
        "coin" -> 73000000.0
        "bahar" -> 68000000.0
        "nim" -> 38000000.0
        "rob" -> 22000000.0
        "mesghal" -> 85840000.0
        "dollar" -> 93500.0
        "eur" -> 98200.0
        "aed" -> 25400.0
        "ons" -> 2940.0
        else -> 100000.0
    }

    val symbolTitle = matchedItem?.title ?: POPULAR_PREDICTION_SYMBOLS.firstOrNull { it.id == selectedSymbol }?.title ?: selectedSymbol
    val currency = matchedItem?.currency ?: if (selectedSymbol in listOf("bitcoin", "ethereum", "ons", "silver_ons", "oil")) "دلار" else "تومان"

    val apiPeriod = when (selectedTimeframe) {
        "روزانه" -> "24h"
        "هفتگی" -> "7d"
        "ماهانه" -> "1m"
        else -> "24h"
    }

    LaunchedEffect(selectedSymbol, apiPeriod) {
        isLoading = true
        val res = GoldChartApiClient.fetchChartData(
            symbol = selectedSymbol,
            period = apiPeriod,
            fallbackBasePrice = fallbackBasePrice
        )
        chartData = res
        isLoading = false
    }

    val latestPrice = chartData?.latestPrice ?: fallbackBasePrice
    val changePct = chartData?.changePercent ?: (matchedItem?.changePercent ?: 0.0)
    val points = chartData?.points ?: (matchedItem?.sparklinePoints ?: listOf(10f, 11f, 10.5f, 12f, 11.8f))
    val isPositive = changePct >= 0
    val trendColor = if (isPositive) EmeraldGlow else Color(0xFFFF5252)

    val latinFormatter = remember { java.text.DecimalFormat("#,###") }

    // Calculate Marked Price and Estimated Date/Time if user clicked/dragged on chart
    val minP = chartData?.minPrice ?: (fallbackBasePrice * 0.98)
    val maxP = chartData?.maxPrice ?: (fallbackBasePrice * 1.02)
    val minPointVal = points.minOrNull() ?: 0f
    val maxPointVal = points.maxOrNull() ?: 1f
    val ptRange = if (maxPointVal - minPointVal == 0f) 1f else maxPointVal - minPointVal

    val markedPrice = remember(selectedPointIndex, points, minP, maxP) {
        selectedPointIndex?.let { idx ->
            if (idx in points.indices) {
                val ptVal = points[idx]
                val fraction = ((ptVal - minPointVal) / ptRange).coerceIn(0f, 1f)
                minP + (maxP - minP) * fraction
            } else null
        }
    }

    val markedDiffPercent = remember(markedPrice, latestPrice) {
        markedPrice?.let { mp ->
            if (latestPrice > 0) {
                ((mp - latestPrice) / latestPrice) * 100.0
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
                    "روزانه" -> 24L * 3600L * 1000L
                    "هفتگی" -> 7L * 24L * 3600L * 1000L
                    "ماهانه" -> 30L * 24L * 3600L * 1000L
                    else -> 24L * 3600L * 1000L
                }
                val cd = chartData
                val fromTs = cd?.fromTimestamp
                val toTs = cd?.toTimestamp
                val pointMs = if (cd != null && idx in cd.pointTimestamps.indices) {
                    cd.pointTimestamps[idx]
                } else if (fromTs != null && toTs != null && toTs > fromTs) {
                    fromTs + ((toTs - fromTs) * progress).toLong()
                } else {
                    nowMs - ((1f - progress) * totalDurationMs).toLong()
                }
                val cal = java.util.Calendar.getInstance().apply { timeInMillis = pointMs }
                val gy = cal.get(java.util.Calendar.YEAR)
                val gm = cal.get(java.util.Calendar.MONTH) + 1
                val gd = cal.get(java.util.Calendar.DAY_OF_MONTH)
                val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
                val minute = cal.get(java.util.Calendar.MINUTE)
                val jalali = PersianFormatters.gregorianToJalali(gy, gm, gd)
                val hStr = if (hour < 10) "0$hour" else "$hour"
                val mStr = if (minute < 10) "0$minute" else "$minute"
                val timeStr = "$hStr:$mStr"
                val dateStr = "${jalali.month}/${jalali.day}"

                when (selectedTimeframe) {
                    "روزانه" -> timeStr
                    "هفتگی" -> "$dateStr $timeStr"
                    "ماهانه" -> "${jalali.year}/$dateStr"
                    else -> "$dateStr $timeStr"
                }
            } else null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .frostedGlassCard(colors, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header & Timeframe Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ShowChart,
                        contentDescription = null,
                        tint = EmeraldGlow,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "نمودار تحلیلی $symbolTitle",
                        color = colors.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Timeframe Tabs: روزانه | هفتگی | ماهانه
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.cardElevated)
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf("روزانه", "هفتگی", "ماهانه").forEach { tab ->
                        val isSelected = selectedTimeframe == tab
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) EmeraldPrimary.copy(alpha = 0.4f) else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (isSelected) EmeraldGlow else Color.Transparent,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable {
                                    selectedTimeframe = tab
                                    selectedPointIndex = null
                                    zoomScale = 1.0f
                                    panOffsetX = 0f
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab,
                                color = if (!colors.isDark) Color.Black else if (isSelected) EmeraldGlow else colors.textMuted,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Price & Change summary row OR Marked Price Inspection Banner
            if (markedPrice != null && selectedPointIndex != null) {
                // Marked Price Inspection Card (Modern Soft Cyan/Emerald Theme)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CyanAccent.copy(alpha = 0.12f))
                        .border(1.dp, CyanBright.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val pointTagColor = if (!colors.isDark) Color(0xFF0369A1) else CyanBright
                        val pointTagBg = if (!colors.isDark) Color(0xFFE0F2FE) else CyanAccent.copy(alpha = 0.25f)
                        val pointTagBorder = if (!colors.isDark) Color(0xFF0284C7).copy(alpha = 0.6f) else CyanBright.copy(alpha = 0.4f)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(pointTagBg)
                                .border(1.dp, pointTagBorder, RoundedCornerShape(6.dp))
                                .clickable { selectedPointIndex = null }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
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
                            val diffColor = if (isDiffPos) EmeraldGlow else Color(0xFFFF5252)
                            val prefix = if (isDiffPos) "+" else ""
                            Text(
                                text = "$prefix${String.format(java.util.Locale.US, "%.2f", diff)}%",
                                color = diffColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "نرخ مارک شده:",
                            color = if (!colors.isDark) Color(0xFF0F172A) else colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (!colors.isDark) FontWeight.Bold else FontWeight.Medium
                        )
                        Text(
                            text = latinFormatter.format(markedPrice.toLong()),
                            color = if (!colors.isDark) Color(0xFF0369A1) else CyanBright,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = currency,
                            color = if (!colors.isDark) Color(0xFF334155) else colors.textMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                // Default Live Price & Trend Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardElevated.copy(alpha = 0.7f))
                        .border(1.dp, colors.cardBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Change Percent
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isPositive) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                            contentDescription = null,
                            tint = trendColor,
                            modifier = Modifier.size(16.dp)
                        )
                        val prefix = if (isPositive) "+" else ""
                        Text(
                            text = "$prefix${String.format(java.util.Locale.US, "%.2f", changePct)}%",
                            color = trendColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Current Price
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = latinFormatter.format(latestPrice.toLong()),
                            color = if (!colors.isDark) Color(0xFFB45309) else GoldLight,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = currency,
                            color = if (!colors.isDark) Color(0xFF334155) else colors.textMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Chart Canvas Box with Interactive Gesture Handlers
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (colors.isDark) Color(0xFF0C141B) else Color(0xFFF1F5F9))
                    .border(1.dp, colors.cardBorder.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            ) {
                if (isLoading && chartData == null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = EmeraldGlow,
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp
                        )
                    }
                } else {
                    PredictionInteractiveChart(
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

                // Interactive Zoom & Reset Floating Overlay Tools
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (colors.isDark) Color(0xCC061017) else Color(0xCCFFFFFF))
                        .border(1.dp, colors.cardBorder.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Zoom In (zooms around marked point if selected, else center)
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                val oldScale = zoomScale
                                val newScale = (oldScale + 0.5f).coerceAtMost(4.0f)
                                if (newScale != oldScale) {
                                    if (selectedPointIndex != null && points.size > 1) {
                                        val normX = selectedPointIndex!!.toFloat() / (points.size - 1)
                                        val estimatedWidth = 300f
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
                            tint = if (zoomScale < 4.0f) EmeraldGlow else colors.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    // Zoom Out
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                val oldScale = zoomScale
                                val nextScale = (oldScale - 0.5f).coerceAtLeast(1.0f)
                                zoomScale = nextScale
                                if (nextScale <= 1.0f) {
                                    panOffsetX = 0f
                                } else if (selectedPointIndex != null && points.size > 1) {
                                    val normX = selectedPointIndex!!.toFloat() / (points.size - 1)
                                    val estimatedWidth = 300f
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
                            tint = if (zoomScale > 1.0f) EmeraldGlow else colors.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    // Reset button if zoomed or scrolled or marked
                    if (zoomScale > 1.05f || panOffsetX != 0f || selectedPointIndex != null) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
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
                                contentDescription = "بازنشانی زوم",
                                tint = GoldLight,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Zoom indicator text
                    Text(
                        text = "${String.format(java.util.Locale.US, "%.1f", zoomScale)}x",
                        color = colors.textMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }

                // Interactive Hint Badge on bottom start
                if (selectedPointIndex == null && zoomScale <= 1.05f) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (colors.isDark) Color(0x99000000) else Color(0x99FFFFFF))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.TouchApp,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "لمس برای مارک قیمت • زوم و اسکرول فعال",
                            color = colors.textMuted,
                            fontSize = 9.5.sp
                        )
                    }
                }
            }

            // Min & Max Row with Marked Date Display
            chartData?.let { data ->
                if (data.minPrice > 0 && data.maxPrice > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Min Price + Marked Date display
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "کمترین:",
                                color = if (!colors.isDark) Color(0xFF1E293B) else colors.textMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = latinFormatter.format(data.minPrice.toLong()),
                                color = if (!colors.isDark) Color(0xFFDC2626) else Color(0xFFFF5252),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )

                            // Show Marked Point Date next to "کمترین"
                            markedPointDate?.let { dateStr ->
                                val badgeBg = if (!colors.isDark) Color(0xFFE0F2FE) else CyanAccent.copy(alpha = 0.15f)
                                val badgeBorder = if (!colors.isDark) Color(0xFF0284C7) else CyanBright.copy(alpha = 0.45f)
                                val labelColor = if (!colors.isDark) Color(0xFF0369A1) else CyanAccent
                                val dateColor = if (!colors.isDark) Color(0xFF0C4A6E) else CyanBright

                                Box(
                                    modifier = Modifier
                                        .padding(start = 4.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(badgeBg)
                                        .border(1.dp, badgeBorder, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "زمان مارک:",
                                            color = labelColor,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = dateStr,
                                            color = dateColor,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }

                        // Max Price
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "بیشترین:",
                                color = if (!colors.isDark) Color(0xFF1E293B) else colors.textMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = latinFormatter.format(data.maxPrice.toLong()),
                                color = if (!colors.isDark) Color(0xFF047857) else EmeraldGlow,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Custom Interactive Canvas for Bézier Price Chart with:
 * - Pinch-to-zoom + Two-finger Pan
 * - Single-touch tap & drag to mark/scrub price points
 * - Glowing crosshair / marker vertical line and concentric circle
 */
@Composable
private fun PredictionInteractiveChart(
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
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var lastHapticIndex by remember { mutableIntStateOf(-1) }

    val min = points.minOrNull() ?: 0f
    val max = points.maxOrNull() ?: 1f
    val range = if (max - min == 0f) 1f else max - min

    val dashedEffect = remember {
        PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
    }

    Canvas(
        modifier = modifier
            .pointerInput(points, zoomScale, panOffsetX, selectedIndex) {
                // Multi-touch gestures: Pinch zoom and two-finger pan centered on marked point if available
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
                // Single touch drag to scrub and mark price across timeline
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
                // Tap to select exact point or double-tap to zoom centered on marked point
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

        // Draw subtle horizontal grid lines
        for (i in 1..3) {
            val gridY = height * (i / 4f)
            drawLine(
                color = colors.cardBorder.copy(alpha = 0.3f),
                start = Offset(0f, gridY),
                end = Offset(width, gridY),
                strokeWidth = 0.8.dp.toPx()
            )
        }

        // Calculate coordinates with zoom scale and pan offset
        val coordinates = points.mapIndexed { index, value ->
            val normalizedY = 1f - ((value - min) / range)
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
                    EmeraldGlow.copy(alpha = 0.28f),
                    EmeraldPrimary.copy(alpha = 0.08f),
                    Color.Transparent
                )
            )
        )

        // Line
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(
                colors = listOf(CyanAccent, EmeraldGlow, GoldLight)
            ),
            style = Stroke(
                width = 2.8.dp.toPx(),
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
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = dashedEffect
                )

                // Outer glowing halo
                drawCircle(
                    color = CyanBright.copy(alpha = 0.28f),
                    radius = 10.dp.toPx(),
                    center = markedPoint
                )

                // Middle ring
                drawCircle(
                    color = colors.cardBackground,
                    radius = 6.dp.toPx(),
                    center = markedPoint
                )

                // Inner bright cyan center
                drawCircle(
                    color = CyanBright,
                    radius = 4.dp.toPx(),
                    center = markedPoint
                )
            }
        }

        // Draw last point indicator if no point is selected
        if (selectedIndex == null) {
            val lastPoint = coordinates.last()
            drawCircle(
                color = colors.cardBackground,
                radius = 4.5.dp.toPx(),
                center = lastPoint
            )
            drawCircle(
                color = EmeraldGlow,
                radius = 3.dp.toPx(),
                center = lastPoint
            )
        }
    }
}
