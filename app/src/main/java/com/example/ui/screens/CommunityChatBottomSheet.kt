package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.data.auth.BazaarAuthManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.api.*
import com.example.data.util.StoreDetectionManager
import com.example.data.util.UserInitialsUtil
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.*
import kotlinx.coroutines.launch

private val CoralRed = RubyRed
private val AmberAlert = GoldPrimary

private fun cleanSenderDisplayName(raw: String): String {
    var text = raw.trim()
    // حذف کامل (شناسه بازار) یا (شناسه: ...) از کنار نام
    text = text.replace(Regex("""\s*\([^\)]*شناسه[^\)]*\)"""), "")
    text = text.replace(Regex("""\s*\(بازار[^\)]*\)"""), "")
    text = text.replace(Regex("""\s*\([a-zA-Z0-9_\-]{4,}\)"""), "")
    text = text.replace(Regex("""\s*[-|–—]\s*(شناسه|بازار).*$"""), "")
    text = text.trim()
    return text.ifBlank { "کاربر" }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityChatBottomSheet(
    onDismiss: () -> Unit,
    onOpenProfile: (() -> Unit)? = null
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences(PREFS_PROFILE_NAME, Context.MODE_PRIVATE) }
    val keyboardController = LocalSoftwareKeyboardController.current

    var isBazaarLoggedIn by remember {
        val savedId = prefs.getString(KEY_BAZAAR_ACCOUNT_ID, "") ?: ""
        mutableStateOf(prefs.getBoolean(KEY_BAZAAR_IS_LOGGED_IN, false) && savedId.isNotBlank())
    }
    var bazaarAccountId by remember {
        val savedId = prefs.getString(KEY_BAZAAR_ACCOUNT_ID, "")?.takeIf { it.isNotBlank() }
        val effective = savedId ?: BazaarAuthManager.getOrCreateBazaarAccountId(context)
        mutableStateOf(effective)
    }
    var userMobile by remember {
        val m = prefs.getString(KEY_BAZAAR_PHONE, "")?.takeIf { it.isNotBlank() }
            ?: prefs.getString(KEY_PROFILE_MOBILE, "") ?: ""
        mutableStateOf(m)
    }
    var quickMobileInput by remember { mutableStateOf("") }
    // شناسه اصلی کاربر (app_user_id در دیتابیس): منحصراً برابر با کد هش بازار
    val primaryUserId = remember(bazaarAccountId) {
        bazaarAccountId.ifBlank { BazaarAuthManager.getOrCreateBazaarAccountId(context) }
    }
    var displayName by remember {
        val savedName = prefs.getString(KEY_PROFILE_NAME, "")?.trim()?.takeIf { it.isNotBlank() }
            ?: prefs.getString(KEY_BAZAAR_NICKNAME, "")?.trim()?.takeIf { it.isNotBlank() }
            ?: ""
        val effective = if (savedName.isBlank()) "کاربر" else cleanSenderDisplayName(savedName)
        mutableStateOf(effective)
    }
    var userInitials by remember {
        mutableStateOf(UserInitialsUtil.computeUserInitials(displayName))
    }

    fun syncProfileFromPrefs() {
        val rawAccId = prefs.getString(KEY_BAZAAR_ACCOUNT_ID, "") ?: ""
        val loggedIn = prefs.getBoolean(KEY_BAZAAR_IS_LOGGED_IN, false) && rawAccId.isNotBlank()
        val currentAccId = rawAccId.ifBlank { BazaarAuthManager.getOrCreateBazaarAccountId(context) }
        val currentName = prefs.getString(KEY_PROFILE_NAME, "")?.trim()?.takeIf { it.isNotBlank() }
            ?: prefs.getString(KEY_BAZAAR_NICKNAME, "")?.trim()?.takeIf { it.isNotBlank() }
            ?: ""
        val effectiveName = if (currentName.isBlank()) (if (loggedIn) "کاربر مهمان" else "کاربر") else cleanSenderDisplayName(currentName)
        val currentInitials = UserInitialsUtil.computeUserInitials(effectiveName)
        val m = prefs.getString(KEY_BAZAAR_PHONE, "")?.takeIf { it.isNotBlank() }
            ?: prefs.getString(KEY_PROFILE_MOBILE, "") ?: ""
        isBazaarLoggedIn = loggedIn
        bazaarAccountId = currentAccId
        userMobile = m
        displayName = effectiveName
        userInitials = currentInitials
    }

    // همگام‌سازی لحظه‌ای در صورت تغییر مشخصات در SharedPreferences
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            syncProfileFromPrefs()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    var availableSymbols by remember { mutableStateOf(DEFAULT_CHAT_SYMBOLS) }
    var selectedFilterSymbol by remember { mutableStateOf<String?>(null) }
    var selectedInputSymbol by remember { mutableStateOf<String?>(null) }
    var isFormExpanded by remember { mutableStateOf(false) }

    // بررسی فعال بودن ثبت پیام پس از ۲ روز برای نصب مستقیم
    val canPostContent = remember { StoreDetectionManager.canPostContentOrVote(context) }
    val remainingUnlockHours = remember { StoreDetectionManager.getRemainingHoursUntilContentUnlock(context) }

    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isSending by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }

    var inputContent by remember { mutableStateOf("") }
    var activeRepliesMessage by remember { mutableStateOf<ChatMessage?>(null) }

    // Dialog States
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editContentText by remember { mutableStateOf("") }
    var editSymbol by remember { mutableStateOf<String?>(null) }
    var isSavingEdit by remember { mutableStateOf(false) }

    var deletingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var isDeleting by remember { mutableStateOf(false) }

    var reportingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var reportReason by remember { mutableStateOf("محتوای نامناسب یا اسپم") }
    var isReporting by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    fun showToast(msg: String) {
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun loadChatMessages() {
        scope.launch {
            isLoading = true
            val effectiveBazaarId = bazaarAccountId.takeIf { it.isNotBlank() }
            val effectivePhone = ChatApiClient.normalizeMobileOnly(userMobile)
            val effectiveUser = when {
                !effectiveBazaarId.isNullOrBlank() -> effectiveBazaarId
                !effectivePhone.isNullOrBlank() -> effectivePhone
                else -> "09000000000"
            }
            val res = ChatApiClient.listTexts(
                mobile = effectiveUser,
                bazaarAccountId = effectiveBazaarId,
                phoneNumber = effectivePhone,
                search = searchQuery,
                symbol = selectedFilterSymbol
            )
            if (res.success) {
                messages = res.items
            } else {
                showToast(res.errorMessage ?: "خطا در دریافت پیام‌ها")
            }
            isLoading = false
        }
    }

    // Launcher ورود مستقیم با کافه‌بازار
    val bazaarAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val userData = BazaarAuthManager.parseAuthResult(data, context, userMobile)
            if (userData.accountId.isNotBlank() || userData.phone.isNotBlank()) {
                val accId = userData.accountId.ifBlank { BazaarAuthManager.getOrCreateBazaarAccountId(context) }
                val phone = userData.phone
                val nick = userData.nickname

                val edit = prefs.edit()
                    .putBoolean(KEY_BAZAAR_IS_LOGGED_IN, true)
                    .putString(KEY_BAZAAR_ACCOUNT_ID, accId)
                if (phone.isNotBlank()) {
                    edit.putString(KEY_BAZAAR_PHONE, phone)
                    edit.putString(KEY_PROFILE_MOBILE, phone)
                }
                if (nick.isNotBlank()) {
                    edit.putString(KEY_BAZAAR_NICKNAME, nick)
                }
                edit.apply()

                isBazaarLoggedIn = true
                bazaarAccountId = accId
                if (phone.isNotBlank()) userMobile = phone
                if (nick.isNotBlank()) displayName = cleanSenderDisplayName(nick)

                Toast.makeText(context, "ورود با موفقیت انجام شد", Toast.LENGTH_SHORT).show()
                loadChatMessages()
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
                Toast.makeText(context, "خطا در اجرای فرآیند ورود  ", Toast.LENGTH_SHORT).show()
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
                    Toast.makeText(context, "خطا در ارتباط ", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        syncProfileFromPrefs()
        // Load symbols from server if available
        scope.launch {
            val effectiveBazaarId = bazaarAccountId.takeIf { it.isNotBlank() }
            val effectivePhone = ChatApiClient.normalizeMobileOnly(userMobile)
            val effectiveUser = when {
                !effectiveBazaarId.isNullOrBlank() -> effectiveBazaarId
                !effectivePhone.isNullOrBlank() -> effectivePhone
                else -> "09000000000"
            }
            val symRes = ChatApiClient.getSymbols(
                mobile = effectiveUser,
                bazaarAccountId = effectiveBazaarId,
                phoneNumber = effectivePhone
            )
            if (symRes.success && symRes.symbols.isNotEmpty()) {
                availableSymbols = symRes.symbols
            }
        }
    }

    LaunchedEffect(primaryUserId, bazaarAccountId, searchQuery, selectedFilterSymbol) {
        loadChatMessages()
    }

    BackHandler {
        if (activeRepliesMessage != null) {
            activeRepliesMessage = null
        } else {
            onDismiss()
        }
    }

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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
            ) {
                Scaffold(
                    containerColor = Color.Transparent,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        // Header Bar
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.headerSurface)
                                .statusBarsPadding()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Right Side: Title & Subtitle
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column {
                                        Text(
                                            text = "گفتگو و تبادل نظر بازار",
                                            color = colors.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (isBazaarLoggedIn && primaryUserId.isNotBlank()) {
                                                cleanSenderDisplayName(displayName.ifBlank { "کاربر مهمان" })
                                            } else "کاربر مهمان (حالت فقط خواندنی)",
                                            color = if (isBazaarLoggedIn) CyanBright else colors.textMuted,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                // Left Side: Display-Only User Avatar Photo + Search / Refresh / Close
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Display-only Avatar Circle with Glowing Emerald border
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.radialGradient(
                                                    listOf(
                                                        if (colors.isDark) Color(0xFF1E3A52) else Color(0xFFD1FAE5),
                                                        if (colors.isDark) Color(0xFF0F2231) else Color(0xFFA7F3D0)
                                                    )
                                                )
                                            )
                                            .border(1.5.dp, if (colors.isDark) EmeraldGlow else Color(0xFF10B981), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = userInitials.ifBlank { UserInitialsUtil.computeUserInitials(displayName) },
                                            color = if (colors.isDark) EmeraldGlow else Color(0xFF065F46),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    // Search Toggle
                                    IconButton(
                                        onClick = { isSearching = !isSearching },
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(colors.cardElevated)
                                    ) {
                                        Icon(
                                            imageVector = if (isSearching) Icons.Default.Close else Icons.Default.Search,
                                            contentDescription = "جستجو",
                                            tint = if (isSearching) CyanBright else colors.textSecondary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }

                                    // Close
                                    IconButton(
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(colors.cardElevated)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "بستن",
                                            tint = colors.textMuted,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }

                            // Search bar expand
                            AnimatedVisibility(visible = isSearching) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = { Text("جستجو در پیام‌ها و دیدگاه‌ها...", fontSize = 12.5.sp, color = colors.textMuted) },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = CyanBright,
                                            unfocusedBorderColor = colors.inputBorder,
                                            focusedContainerColor = colors.inputBackground,
                                            unfocusedContainerColor = colors.inputBackground,
                                            focusedTextColor = colors.textPrimary,
                                            unfocusedTextColor = colors.textPrimary
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        leadingIcon = {
                                            Icon(Icons.Default.Search, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                                        },
                                        trailingIcon = {
                                            if (searchQuery.isNotBlank()) {
                                                IconButton(onClick = { searchQuery = "" }) {
                                                    Icon(Icons.Default.Clear, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    )
                                }
                            }

                            // Divider line
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colors.cardBorder)
                            )
                        }
                    },
                    bottomBar = {
                        // Empty or subtle status bar spacer if needed
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        val showBazaarCard = !isBazaarLoggedIn && com.example.data.util.StoreDetectionManager.shouldShowBazaarLogin(context)

                        // If not logged in with Bazaar and store allows login card: Display Login Card instead of Message Form
                        if (showBazaarCard) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (colors.isDark) Color(0xFF0F2618) else Color(0xFFE8F5E9))
                                    .border(
                                        1.2.dp,
                                        if (colors.isDark) Color(0xFF2E7D32).copy(alpha = 0.7f) else Color(0xFF81C784),
                                        RoundedCornerShape(16.dp)
                                    )
                                    .padding(14.dp)
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF2E7D32).copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ShoppingBag,
                                                contentDescription = null,
                                                tint = Color(0xFF43A047),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "ورود  جهت ثبت دیدگاه و پیام",
                                                color = colors.textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "برای ارسال پیام جدید، تحلیل بازار و گفتگوی زنده، لطفاً با حساب خود وارد شوید.",
                                                color = colors.textSecondary,
                                                fontSize = 11.sp,
                                                lineHeight = 16.sp
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(Color(0xFF1B5E20), Color(0xFF2E7D32), Color(0xFF43A047))
                                                )
                                            )
                                            .clickable { launchBazaarAuth() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ShoppingBag,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "ورود  ",
                                                color = Color.White,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            // Top Form: Create Message Form (فرم ثبت پیام در بالای صفحه)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 5.dp)
                                    .frostedGlassCard(colors, RoundedCornerShape(16.dp))
                                    .animateContentSize()
                                    .padding(12.dp)
                            ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                // Form Header (Always visible, clicking toggles expansion)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            if (isFormExpanded) {
                                                keyboardController?.hide()
                                            }
                                            isFormExpanded = !isFormExpanded
                                        },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                            .background(CyanAccent.copy(alpha = 0.15f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.EditNote,
                                                contentDescription = null,
                                                tint = CyanBright,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column(verticalArrangement = Arrangement.Center) {
                                            Text(
                                                text = "فرم ثبت پیام و دیدگاه جدید",
                                                color = colors.textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (isFormExpanded) {
                                                    val cleanName = cleanSenderDisplayName(displayName)
                                                    if (isBazaarLoggedIn || userMobile.isNotBlank()) "ارسال از طرف: $cleanName" else "دیدگاه و تحلیل خود را وارد کنید"
                                                } else "برای نوشتن دیدگاه کلیک کنید...",
                                                color = colors.textSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }

                                    // Expand / Collapse Action Badge
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isFormExpanded) colors.cardElevated else CyanAccent.copy(alpha = 0.18f))
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = if (isFormExpanded) "بستن فرم" else "نوشتن دیدگاه",
                                                color = if (isFormExpanded) colors.textMuted else CyanBright,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Icon(
                                                imageVector = if (isFormExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                                contentDescription = if (isFormExpanded) "بستن" else "باز کردن",
                                                tint = if (isFormExpanded) colors.textMuted else CyanBright,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }

                                // Expandable Content
                                AnimatedVisibility(
                                    visible = isFormExpanded,
                                    enter = fadeIn(animationSpec = tween(320, easing = LinearOutSlowInEasing)) +
                                            expandVertically(animationSpec = tween(360, easing = FastOutSlowInEasing)),
                                    exit = fadeOut(animationSpec = tween(280)) +
                                            shrinkVertically(animationSpec = tween(360, easing = FastOutSlowInEasing))
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        // اگر کاربر هنوز شماره یا بازار ندارد، فیلد شماره موبایل اختیاری
                                        if (!isBazaarLoggedIn && userMobile.isBlank()) {
                                            OutlinedTextField(
                                                value = quickMobileInput,
                                                onValueChange = { quickMobileInput = it },
                                                modifier = Modifier.fillMaxWidth(),
                                                placeholder = {
                                                    Text(
                                                        "شماره موبایل شما (اختیاری - مثال: ۰۹۱۲۳۴۵۶۷۸۹)",
                                                        fontSize = 11.5.sp,
                                                        color = colors.textMuted
                                                    )
                                                },
                                                singleLine = true,
                                                shape = RoundedCornerShape(10.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = CyanBright,
                                                    unfocusedBorderColor = colors.inputBorder,
                                                    focusedContainerColor = colors.inputBackground,
                                                    unfocusedContainerColor = colors.inputBackground,
                                                    focusedTextColor = colors.textPrimary,
                                                    unfocusedTextColor = colors.textPrimary
                                                )
                                            )
                                        }

                                        // Input Text Field
                                        OutlinedTextField(
                                            value = inputContent,
                                            onValueChange = { inputContent = it },
                                            modifier = Modifier.fillMaxWidth(),
                                            placeholder = {
                                                Text(
                                                    "دیدگاه، تحلیل بازار، نظر یا سوال خود را اینجا بنویسید...",
                                                    fontSize = 12.sp,
                                                    color = colors.textMuted,
                                                    lineHeight = 18.sp
                                                )
                                            },
                                            minLines = 2,
                                            maxLines = 5,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = CyanBright,
                                                unfocusedBorderColor = colors.inputBorder,
                                                focusedContainerColor = colors.inputBackground,
                                                unfocusedContainerColor = colors.inputBackground,
                                                focusedTextColor = colors.textPrimary,
                                                unfocusedTextColor = colors.textPrimary
                                            )
                                        )

                                        // Symbol selector row for new message
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "نماد:",
                                                color = colors.textSecondary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            )

                                            LazyRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp)
                                            ) {
                                                item {
                                                    val isSelected = selectedInputSymbol == null
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(if (isSelected) CyanAccent.copy(alpha = 0.25f) else colors.inputBackground)
                                                            .border(
                                                                1.dp,
                                                                if (isSelected) CyanBright else colors.cardBorder,
                                                                RoundedCornerShape(8.dp)
                                                            )
                                                            .clickable { selectedInputSymbol = null }
                                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    ) {
                                                        Text(
                                                            text = "عمومی / بدون نماد",
                                                            color = if (isSelected) CyanBright else colors.textMuted,
                                                            fontSize = 10.5.sp,
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                        )
                                                    }
                                                }

                                                items(availableSymbols, key = { "input_${it.key}" }) { sym ->
                                                    val isSelected = selectedInputSymbol == sym.key
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(if (isSelected) GoldPrimary.copy(alpha = 0.25f) else colors.inputBackground)
                                                            .border(
                                                                1.dp,
                                                                if (isSelected) GoldPrimary else colors.cardBorder,
                                                                RoundedCornerShape(8.dp)
                                                            )
                                                            .clickable {
                                                                selectedInputSymbol = if (selectedInputSymbol == sym.key) null else sym.key
                                                            }
                                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    ) {
                                                        Text(
                                                            text = sym.name,
                                                            color = if (isSelected) GoldPrimary else colors.textSecondary,
                                                            fontSize = 10.5.sp,
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Action buttons
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (inputContent.isNotBlank()) {
                                                TextButton(
                                                    onClick = {
                                                        inputContent = ""
                                                        selectedInputSymbol = null
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                ) {
                                                    Text("پاک کردن", color = colors.textMuted, fontSize = 11.sp)
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.width(1.dp))
                                            }

                                            Button(
                                                onClick = {
                                                    if (!canPostContent) {
                                                        showToast("ثبت و ارسال پیام تا ۲ روز پس از اولین نصب فعال خواهد شد.")
                                                        return@Button
                                                    }
                                                    if (inputContent.isNotBlank() && !isSending) {
                                                        scope.launch {
                                                            isSending = true
                                                            keyboardController?.hide()
                                                            val currentBazaarId = bazaarAccountId.ifBlank {
                                                                BazaarAuthManager.getOrCreateBazaarAccountId(context)
                                                            }
                                                            val phoneToUse = if (userMobile.isNotBlank()) userMobile else quickMobileInput
                                                            val effectivePhone = ChatApiClient.normalizeMobileOnly(phoneToUse)
                                                            if (effectivePhone != null && userMobile.isBlank()) {
                                                                prefs.edit().putString(KEY_PROFILE_MOBILE, effectivePhone).apply()
                                                                userMobile = effectivePhone
                                                            }

                                                            val sendRes = ChatApiClient.createText(
                                                                mobile = currentBazaarId,
                                                                content = inputContent,
                                                                symbol = selectedInputSymbol,
                                                                senderName = cleanSenderDisplayName(displayName).ifBlank { "کاربر" },
                                                                bazaarAccountId = currentBazaarId,
                                                                phoneNumber = effectivePhone
                                                            )
                                                            if (sendRes.success) {
                                                                inputContent = ""
                                                                selectedInputSymbol = null
                                                                isFormExpanded = false
                                                                showToast("دیدگاه شما با موفقیت ثبت شد.")
                                                                loadChatMessages()
                                                            } else {
                                                                showToast(sendRes.errorMessage ?: "خطا در ثبت پیام")
                                                            }
                                                            isSending = false
                                                        }
                                                    }
                                                },
                                                enabled = canPostContent && inputContent.isNotBlank() && !isSending,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = CyanBright,
                                                    disabledContainerColor = colors.cardElevated
                                                ),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (isSending) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(16.dp),
                                                            strokeWidth = 2.dp,
                                                            color = if (colors.isDark) BgDeepDark else Color.White
                                                        )
                                                    } else {
                                                        Icon(
                                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                                            contentDescription = null,
                                                            tint = if (canPostContent && inputContent.isNotBlank()) (if (colors.isDark) BgDeepDark else Color.White) else colors.textMuted,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                    Text(
                                                        text = if (isSending) "در حال ارسال..." else "ثبت و ارسال پیام",
                                                        color = if (canPostContent && inputContent.isNotBlank()) (if (colors.isDark) BgDeepDark else Color.White) else colors.textMuted,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.5.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        }

                        // Symbol Filter Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FilterList,
                                contentDescription = null,
                                tint = colors.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(vertical = 2.dp)
                            ) {
                                item {
                                    val isSelected = selectedFilterSymbol == null
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { selectedFilterSymbol = null },
                                        label = { Text("همه نمادها", fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CyanAccent.copy(alpha = 0.25f),
                                            selectedLabelColor = CyanBright,
                                            containerColor = colors.cardBackground,
                                            labelColor = colors.textSecondary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isSelected,
                                            borderColor = colors.cardBorder,
                                            selectedBorderColor = CyanBright
                                        )
                                    )
                                }

                                items(availableSymbols, key = { "filter_${it.key}" }) { sym ->
                                    val isSelected = selectedFilterSymbol == sym.key
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            selectedFilterSymbol = if (selectedFilterSymbol == sym.key) null else sym.key
                                        },
                                        label = { Text(sym.name, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = GoldPrimary.copy(alpha = 0.25f),
                                            selectedLabelColor = GoldPrimary,
                                            containerColor = colors.cardBackground,
                                            labelColor = colors.textSecondary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isSelected,
                                            borderColor = colors.cardBorder,
                                            selectedBorderColor = GoldPrimary
                                        )
                                    )
                                }
                            }
                        }

                        // Messages Header Title
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "دیدگاه‌های کاربران (${messages.size})",
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (selectedFilterSymbol != null || searchQuery.isNotBlank()) {
                                Text(
                                    text = if (selectedFilterSymbol != null) {
                                        "نماد: ${availableSymbols.find { it.key == selectedFilterSymbol }?.name ?: selectedFilterSymbol}"
                                    } else "نتایج فیلتر شده",
                                    color = CyanAccent,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        // Messages List
                        if (isLoading && messages.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(color = CyanBright, modifier = Modifier.size(32.dp))
                                    Text("در حال بارگذاری گفتگوها...", color = colors.textSecondary, fontSize = 12.5.sp)
                                }
                            }
                        } else if (messages.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.ChatBubbleOutline,
                                        contentDescription = null,
                                        tint = colors.textMuted,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Text(
                                        text = if (searchQuery.isNotBlank()) "پیامی یافت نشد!" else "هنوز پیامی ثبت نشده است.",
                                        color = colors.textSecondary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "اولین نفری باشید که دیدگاه خود را با سایر کاربران به اشتراک می‌گذارد.",
                                        color = colors.textMuted,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(horizontal = 14.dp)
                                    .navigationBarsPadding(),
                                contentPadding = PaddingValues(top = 10.dp, bottom = 48.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(messages, key = { it.id }) { msg ->
                                    ChatMessageCard(
                                        message = msg,
                                        onVote = { type ->
                                            if (!isBazaarLoggedIn || primaryUserId.isBlank()) {
                                                showToast("برای ثبت رأی یا دیدگاه، لطفاً با حساب وارد شوید.")
                                                onOpenProfile?.invoke()
                                                return@ChatMessageCard
                                            }
                                            scope.launch {
                                                val voteRes = ChatApiClient.vote(
                                                    mobile = primaryUserId,
                                                    textId = msg.id,
                                                    type = type,
                                                    bazaarAccountId = bazaarAccountId.takeIf { it.isNotBlank() },
                                                    phoneNumber = userMobile.takeIf { it.startsWith("09") }
                                                )
                                                if (voteRes.success) {
                                                    messages = messages.map { m ->
                                                        if (m.id == msg.id) {
                                                            m.copy(
                                                                likes = voteRes.newLikes ?: m.likes,
                                                                dislikes = voteRes.newDislikes ?: m.dislikes,
                                                                myVote = voteRes.newMyVote
                                                            )
                                                        } else m
                                                    }
                                                } else {
                                                    showToast(voteRes.errorMessage ?: "خطا در ثبت رای")
                                                }
                                            }
                                        },
                                        onOpenReplies = {
                                            activeRepliesMessage = msg
                                        },
                                        onEdit = {
                                            editingMessage = msg
                                            editContentText = msg.content
                                            editSymbol = msg.symbol
                                        },
                                        onDelete = {
                                            deletingMessage = msg
                                        },
                                        onReport = {
                                            reportingMessage = msg
                                        }
                                    )
                                }
                                item {
                                    Spacer(modifier = Modifier.height(28.dp))
                                }
                            }
                        }
                    }
                }

                // Replies Modal
                activeRepliesMessage?.let { targetMsg ->
                    ChatRepliesBottomSheet(
                        targetMessage = targetMsg,
                        userMobile = primaryUserId,
                        bazaarAccountId = bazaarAccountId,
                        phoneNumber = userMobile.takeIf { it.startsWith("09") },
                        displayName = displayName,
                        isBazaarLoggedIn = isBazaarLoggedIn,
                        onBazaarLogin = { launchBazaarAuth() },
                        onOpenProfile = onOpenProfile,
                        onDismiss = { activeRepliesMessage = null },
                        onReplyAdded = {
                            messages = messages.map {
                                if (it.id == targetMsg.id) it.copy(replyCount = it.replyCount + 1) else it
                            }
                        },
                        onReplyDeleted = {
                            messages = messages.map {
                                if (it.id == targetMsg.id) it.copy(replyCount = maxOf(0, it.replyCount - 1)) else it
                            }
                        }
                    )
                }

                // Edit Message Dialog
                editingMessage?.let { msg ->
                    AlertDialog(
                        onDismissRequest = { if (!isSavingEdit) editingMessage = null },
                        title = { Text("ویرایش پیام", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("متن دیدگاه خود را ویرایش کنید:", color = colors.textSecondary, fontSize = 12.sp)
                                OutlinedTextField(
                                    value = editContentText,
                                    onValueChange = { editContentText = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    maxLines = 5,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = CyanBright,
                                        unfocusedBorderColor = colors.cardBorder,
                                        focusedTextColor = colors.textPrimary,
                                        unfocusedTextColor = colors.textPrimary,
                                        focusedContainerColor = colors.inputBackground,
                                        unfocusedContainerColor = colors.inputBackground
                                    )
                                )

                                Text("تغییر نماد بازار (اختیاری):", color = colors.textSecondary, fontSize = 11.sp)
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    contentPadding = PaddingValues(vertical = 2.dp)
                                ) {
                                    item {
                                        val isSelected = editSymbol == null
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isSelected) CyanAccent.copy(alpha = 0.25f) else colors.inputBackground)
                                                .border(
                                                    1.dp,
                                                    if (isSelected) CyanBright else colors.cardBorder,
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable { editSymbol = null }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "عمومی / بدون نماد",
                                                color = if (isSelected) CyanBright else colors.textMuted,
                                                fontSize = 10.5.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    }

                                    items(availableSymbols, key = { "edit_sym_${it.key}" }) { sym ->
                                        val isSelected = editSymbol == sym.key
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isSelected) GoldPrimary.copy(alpha = 0.25f) else colors.inputBackground)
                                                .border(
                                                    1.dp,
                                                    if (isSelected) GoldPrimary else colors.cardBorder,
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable {
                                                    editSymbol = if (editSymbol == sym.key) null else sym.key
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = sym.name,
                                                color = if (isSelected) GoldPrimary else colors.textSecondary,
                                                fontSize = 10.5.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    if (editContentText.isNotBlank() && !isSavingEdit) {
                                        scope.launch {
                                            isSavingEdit = true
                                            val editRes = ChatApiClient.editText(
                                                mobile = primaryUserId,
                                                textId = msg.id,
                                                content = editContentText,
                                                symbol = editSymbol,
                                                senderName = displayName.ifBlank { "کاربر" },
                                                bazaarAccountId = bazaarAccountId.takeIf { it.isNotBlank() },
                                                phoneNumber = userMobile.takeIf { it.startsWith("09") }
                                            )
                                            if (editRes.success) {
                                                showToast("پیام با موفقیت ویرایش شد.")
                                                loadChatMessages()
                                            } else {
                                                showToast(editRes.errorMessage ?: "خطا در ویرایش پیام")
                                            }
                                            isSavingEdit = false
                                            editingMessage = null
                                        }
                                    }
                                },
                                enabled = editContentText.isNotBlank() && !isSavingEdit
                            ) {
                                if (isSavingEdit) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = CyanBright, strokeWidth = 2.dp)
                                } else {
                                    Text("ذخیره تغییرات", color = CyanBright, fontWeight = FontWeight.Bold)
                                }
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = { editingMessage = null },
                                enabled = !isSavingEdit
                            ) {
                                Text("انصراف", color = colors.textMuted)
                            }
                        },
                        containerColor = colors.cardElevated
                    )
                }

                // Delete Confirmation Dialog
                deletingMessage?.let { msg ->
                    AlertDialog(
                        onDismissRequest = { if (!isDeleting) deletingMessage = null },
                        title = { Text("حذف پیام", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
                        text = { Text("آیا از حذف این پیام اطمینان دارید؟ این عملیات قابل بازگشت نیست.", color = colors.textSecondary, fontSize = 13.sp) },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    if (!isDeleting) {
                                        scope.launch {
                                            isDeleting = true
                                            val delRes = ChatApiClient.deleteText(
                                                mobile = primaryUserId,
                                                textId = msg.id,
                                                bazaarAccountId = bazaarAccountId.takeIf { it.isNotBlank() },
                                                phoneNumber = userMobile.takeIf { it.startsWith("09") }
                                            )
                                            if (delRes.success) {
                                                messages = messages.filter { it.id != msg.id }
                                                showToast("پیام حذف شد.")
                                            } else {
                                                showToast(delRes.errorMessage ?: "خطا در حذف")
                                            }
                                            isDeleting = false
                                            deletingMessage = null
                                        }
                                    }
                                },
                                enabled = !isDeleting
                            ) {
                                if (isDeleting) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = CoralRed, strokeWidth = 2.dp)
                                } else {
                                    Text("حذف", color = CoralRed, fontWeight = FontWeight.Bold)
                                }
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = { deletingMessage = null },
                                enabled = !isDeleting
                            ) {
                                Text("انصراف", color = colors.textMuted)
                            }
                        },
                        containerColor = colors.cardElevated
                    )
                }

                // Report Dialog
                reportingMessage?.let { msg ->
                    AlertDialog(
                        onDismissRequest = { if (!isReporting) reportingMessage = null },
                        title = { Text("گزارش تخلف پیام", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("لطفاً دلیل گزارش خود را مشخص نمایید:", color = colors.textSecondary, fontSize = 12.sp)
                                OutlinedTextField(
                                    value = reportReason,
                                    onValueChange = { reportReason = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = CyanBright,
                                        unfocusedBorderColor = colors.cardBorder,
                                        focusedTextColor = colors.textPrimary,
                                        unfocusedTextColor = colors.textPrimary,
                                        focusedContainerColor = colors.inputBackground,
                                        unfocusedContainerColor = colors.inputBackground
                                    )
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    if (!isReporting) {
                                        scope.launch {
                                            isReporting = true
                                            val repRes = ChatApiClient.report(
                                                mobile = primaryUserId,
                                                textId = msg.id,
                                                reason = reportReason,
                                                bazaarAccountId = bazaarAccountId.takeIf { it.isNotBlank() },
                                                phoneNumber = userMobile.takeIf { it.startsWith("09") }
                                            )
                                            if (repRes.success) {
                                                showToast("گزارش شما ثبت شد و توسط پشتیبانی بررسی می‌شود.")
                                            } else {
                                                showToast(repRes.errorMessage ?: "خطا در ثبت گزارش")
                                            }
                                            isReporting = false
                                            reportingMessage = null
                                        }
                                    }
                                },
                                enabled = !isReporting
                            ) {
                                if (isReporting) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = AmberAlert, strokeWidth = 2.dp)
                                } else {
                                    Text("ارسال گزارش", color = AmberAlert, fontWeight = FontWeight.Bold)
                                }
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = { reportingMessage = null },
                                enabled = !isReporting
                            ) {
                                Text("انصراف", color = colors.textMuted)
                            }
                        },
                        containerColor = colors.cardElevated
                    )
                }
            }
        }
    }
}

@Composable
fun ChatMessageCard(
    message: ChatMessage,
    onVote: (String) -> Unit,
    onOpenReplies: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val colors = LocalAppColors.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .frostedGlassCard(colors, RoundedCornerShape(14.dp))
            .padding(13.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Top Row: Sender Info, Date, More Options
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
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (message.isOwner) CyanAccent.copy(alpha = 0.25f) else (if (colors.isDark) Color(0xFF223C52) else Color(0xFFE2E8F0))
                            )
                            .border(
                                1.dp,
                                if (message.isOwner) CyanBright.copy(alpha = 0.6f) else colors.cardBorder,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val cleanName = cleanSenderDisplayName(message.senderName)
                        Text(
                            text = cleanName.take(1).uppercase(),
                            color = if (message.isOwner) CyanBright else colors.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = cleanSenderDisplayName(message.senderName),
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (!message.symbolName.isNullOrBlank() || !message.symbol.isNullOrBlank()) {
                                val symName = message.symbolName ?: message.symbol ?: ""
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(GoldPrimary.copy(alpha = 0.2f))
                                        .border(0.8.dp, GoldLight.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = symName,
                                        color = GoldLight,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (message.isOwner) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(CyanAccent.copy(alpha = 0.25f))
                                        .border(0.8.dp, CyanBright.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "دیدگاه من",
                                        color = CyanBright,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        val displayDate = PersianFormatters.formatChatRelativeTime(message.createdAt)
                        Text(
                            text = displayDate.ifBlank { message.createdAt },
                            color = colors.textSecondary,
                            fontSize = 10.5.sp
                        )
                    }
                }

                // Options Menu
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "گزینه‌ها",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.background(colors.cardElevated)
                    ) {
                        if (message.isOwner) {
                            DropdownMenuItem(
                                text = { Text("ویرایش پیام", color = colors.textPrimary, fontSize = 12.5.sp) },
                                onClick = {
                                    menuExpanded = false
                                    onEdit()
                                },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp)) }
                            )
                            DropdownMenuItem(
                                text = { Text("حذف پیام", color = CoralRed, fontSize = 12.5.sp) },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = CoralRed, modifier = Modifier.size(16.dp)) }
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("گزارش تخلف", color = AmberAlert, fontSize = 12.5.sp) },
                                onClick = {
                                    menuExpanded = false
                                    onReport()
                                },
                                leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = AmberAlert, modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                }
            }

            // Message Content (Card text)
            Text(
                text = message.content,
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                lineHeight = 23.5.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            // Bottom Actions Bar (Likes, Dislikes, Replies)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Replies Trigger
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (colors.isDark) Color(0xFF223C52) else Color(0xFFE0F2FE))
                        .clickable { onOpenReplies() }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Reply,
                        contentDescription = null,
                        tint = if (colors.isDark) CyanBright else Color(0xFF0284C7),
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (message.replyCount > 0) "${message.replyCount} پاسخ" else "ثبت پاسخ",
                        color = if (colors.isDark) CyanBright else Color(0xFF0284C7),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Likes & Dislikes
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Like button
                    val isLiked = message.myVote == "like"
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isLiked) EmeraldPrimary.copy(alpha = 0.25f) else (if (colors.isDark) Color(0xFF223C52) else Color(0xFFE2E8F0))
                            )
                            .clickable { onVote("like") }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp,
                            contentDescription = "موافق",
                            tint = if (isLiked) EmeraldGlow else colors.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${message.likes}",
                            color = if (isLiked) EmeraldGlow else colors.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Dislike button
                    val isDisliked = message.myVote == "dislike"
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isDisliked) CoralRed.copy(alpha = 0.25f) else (if (colors.isDark) Color(0xFF223C52) else Color(0xFFE2E8F0))
                            )
                            .clickable { onVote("dislike") }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (isDisliked) Icons.Default.ThumbDown else Icons.Outlined.ThumbDown,
                            contentDescription = "مخالف",
                            tint = if (isDisliked) CoralRed else colors.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${message.dislikes}",
                            color = if (isDisliked) CoralRed else colors.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChatRepliesBottomSheet(
    targetMessage: ChatMessage,
    userMobile: String,
    bazaarAccountId: String = "",
    phoneNumber: String? = null,
    displayName: String,
    isBazaarLoggedIn: Boolean = false,
    onBazaarLogin: () -> Unit = {},
    onOpenProfile: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onReplyAdded: () -> Unit,
    onReplyDeleted: () -> Unit
) {
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    var replies by remember { mutableStateOf<List<ChatReply>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var replyInput by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val canPostContent = remember { StoreDetectionManager.canPostContentOrVote(context) }
    val remainingUnlockHours = remember { StoreDetectionManager.getRemainingHoursUntilContentUnlock(context) }
    val effectivePhone = phoneNumber?.takeIf { it.startsWith("09") }
        ?: userMobile.takeIf { it.startsWith("09") }
    val replyAuthId = remember(bazaarAccountId) {
        bazaarAccountId.ifBlank { BazaarAuthManager.getOrCreateBazaarAccountId(context) }
    }

    var editingReply by remember { mutableStateOf<ChatReply?>(null) }
    var editReplyText by remember { mutableStateOf("") }
    var isSavingReplyEdit by remember { mutableStateOf(false) }

    fun loadReplies() {
        scope.launch {
            isLoading = true
            val effectiveBazaarId = bazaarAccountId.takeIf { it.isNotBlank() }
            val res = ChatApiClient.getReplies(
                mobile = replyAuthId,
                textId = targetMessage.id,
                bazaarAccountId = effectiveBazaarId,
                phoneNumber = effectivePhone
            )
            if (res.success) {
                // Newest replies first (reverse chronological order)
                replies = res.items.sortedByDescending { it.id }
            }
            isLoading = false
        }
    }

    LaunchedEffect(targetMessage.id) {
        loadReplies()
    }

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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
            ) {
                Scaffold(
                    containerColor = Color.Transparent,
                    topBar = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.headerSurface)
                                .statusBarsPadding()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IconButton(
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(colors.cardElevated)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "بازگشت",
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "پاسخ‌ها و گفتگو",
                                            color = colors.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "در پاسخ به ${cleanSenderDisplayName(targetMessage.senderName)}",
                                            color = CyanAccent,
                                            fontSize = 11.sp
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { loadReplies() },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(colors.cardElevated)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "بروزرسانی",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.cardBorder))
                        }
                    },
                    bottomBar = {
                        // Clean layout without bottom bar
                    }
                ) { innerPadding ->
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = 14.dp)
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(top = 10.dp, bottom = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Original Message Card Highlighted
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (colors.isDark) Color(0xFF132838) else Color(0xFFE0F2FE))
                                    .border(1.2.dp, CyanBright.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                    .padding(14.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(CyanAccent.copy(alpha = 0.3f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                val cleanTargetName = cleanSenderDisplayName(targetMessage.senderName)
                                                Text(
                                                    text = cleanTargetName.take(1).uppercase(),
                                                    color = CyanBright,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Text(cleanSenderDisplayName(targetMessage.senderName), color = if (colors.isDark) CyanBright else Color(0xFF0284C7), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Text(PersianFormatters.formatChatRelativeTime(targetMessage.createdAt), color = colors.textSecondary, fontSize = 10.5.sp)
                                    }
                                    Text(
                                        text = targetMessage.content,
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        lineHeight = 23.5.sp,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }
                        }

                        // Dedicated Reply Form or Bazaar Login Prompt (فرم ثبت پاسخ یا ورود با کافه‌بازار)
                        item {
                            if (!isBazaarLoggedIn) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (colors.isDark) Color(0xFF0F2618) else Color(0xFFE8F5E9))
                                        .border(
                                            1.2.dp,
                                            if (colors.isDark) Color(0xFF2E7D32).copy(alpha = 0.7f) else Color(0xFF81C784),
                                            RoundedCornerShape(16.dp)
                                        )
                                        .padding(14.dp)
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF2E7D32).copy(alpha = 0.2f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.ShoppingBag,
                                                    contentDescription = null,
                                                    tint = Color(0xFF43A047),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "ورود  جهت ثبت پاسخ",
                                                    color = colors.textPrimary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "برای ارسال پاسخ به این دیدگاه، لطفاً با حساب خود وارد شوید.",
                                                    color = colors.textSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(Color(0xFF1B5E20), Color(0xFF2E7D32), Color(0xFF43A047))
                                                    )
                                                )
                                                .clickable { onBazaarLogin() },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.ShoppingBag,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "ورود  ",
                                                    color = Color.White,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .frostedGlassCard(colors, RoundedCornerShape(16.dp))
                                        .padding(12.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                                    imageVector = Icons.AutoMirrored.Filled.Reply,
                                                    contentDescription = null,
                                                    tint = CyanBright,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "فرم ارسال پاسخ به این دیدگاه",
                                                    color = colors.textPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            Text(
                                                text = "از طرف: ${cleanSenderDisplayName(displayName.ifBlank { "کاربر مهمان" })}",
                                                color = CyanBright,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }

                                        OutlinedTextField(
                                            value = replyInput,
                                            onValueChange = { replyInput = it },
                                            modifier = Modifier.fillMaxWidth(),
                                            placeholder = {
                                                Text(
                                                    "متن پاسخ خود را به این دیدگاه بنویسید...",
                                                    fontSize = 12.sp,
                                                    color = colors.textMuted,
                                                    lineHeight = 18.sp
                                                )
                                            },
                                            enabled = !isSending,
                                            minLines = 2,
                                            maxLines = 4,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = CyanBright,
                                                unfocusedBorderColor = colors.inputBorder,
                                                focusedContainerColor = colors.inputBackground,
                                                unfocusedContainerColor = colors.inputBackground,
                                                focusedTextColor = colors.textPrimary,
                                                unfocusedTextColor = colors.textPrimary
                                            )
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (replyInput.isNotBlank()) {
                                                TextButton(
                                                    onClick = { replyInput = "" },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                ) {
                                                    Text("پاک کردن", color = colors.textMuted, fontSize = 11.sp)
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.width(1.dp))
                                            }

                                             Button(
                                                onClick = {
                                                    if (!canPostContent) {
                                                        Toast.makeText(context, "ثبت و ارسال پاسخ تا ۲ روز پس از اولین نصب فعال خواهد شد.", Toast.LENGTH_SHORT).show()
                                                        return@Button
                                                    }
                                                    val canSend = replyInput.isNotBlank() && !isSending
                                                    if (canSend) {
                                                        scope.launch {
                                                            isSending = true
                                                            val effectiveBazaarId = replyAuthId
                                                            val res = ChatApiClient.createReply(
                                                                mobile = replyAuthId,
                                                                textId = targetMessage.id,
                                                                content = replyInput,
                                                                senderName = cleanSenderDisplayName(displayName).ifBlank { "کاربر" },
                                                                bazaarAccountId = effectiveBazaarId,
                                                                phoneNumber = effectivePhone
                                                            )
                                                            if (res.success) {
                                                                replyInput = ""
                                                                onReplyAdded()
                                                                loadReplies()
                                                            }
                                                            isSending = false
                                                        }
                                                    }
                                                },
                                                enabled = canPostContent && replyInput.isNotBlank() && !isSending,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = CyanBright,
                                                    disabledContainerColor = colors.cardElevated
                                                ),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (isSending) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(16.dp),
                                                            strokeWidth = 2.dp,
                                                            color = if (colors.isDark) BgDeepDark else Color.White
                                                        )
                                                     } else {
                                                        Icon(
                                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                                            contentDescription = null,
                                                            tint = if (canPostContent && replyInput.isNotBlank()) (if (colors.isDark) BgDeepDark else Color.White) else colors.textMuted,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                    Text(
                                                        text = if (isSending) "در حال ارسال..." else "ثبت و ارسال پاسخ",
                                                        color = if (canPostContent && replyInput.isNotBlank()) (if (colors.isDark) BgDeepDark else Color.White) else colors.textMuted,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.5.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "پاسخ‌های کاربران (${replies.size})",
                                color = colors.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (isLoading) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = CyanBright, modifier = Modifier.size(28.dp))
                                }
                            }
                        } else if (replies.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("هنوز پاسخی ثبت نشده است.", color = colors.textSecondary, fontSize = 12.5.sp)
                                }
                            }
                        } else {
                            items(replies, key = { it.id }) { rep ->
                                var menuOpen by remember { mutableStateOf(false) }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .frostedGlassCard(colors, RoundedCornerShape(10.dp))
                                        .padding(11.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = cleanSenderDisplayName(rep.senderName),
                                                    color = if (rep.isOwner) CyanBright else colors.textPrimary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = PersianFormatters.formatChatRelativeTime(rep.createdAt),
                                                    color = colors.textSecondary,
                                                    fontSize = 10.5.sp
                                                )
                                            }

                                            if (rep.isOwner) {
                                                Box {
                                                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(24.dp)) {
                                                        Icon(Icons.Default.MoreVert, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                                    }
                                                    DropdownMenu(
                                                        expanded = menuOpen,
                                                        onDismissRequest = { menuOpen = false },
                                                        modifier = Modifier.background(colors.cardElevated)
                                                    ) {
                                                        DropdownMenuItem(
                                                            text = { Text("ویرایش پاسخ", color = colors.textPrimary, fontSize = 12.sp) },
                                                            onClick = {
                                                                menuOpen = false
                                                                editingReply = rep
                                                                editReplyText = rep.content
                                                            },
                                                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(14.dp)) }
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text("حذف پاسخ", color = CoralRed, fontSize = 12.sp) },
                                                            onClick = {
                                                                menuOpen = false
                                                                scope.launch {
                                                                    val effectiveBazaarId = replyAuthId
                                                                    val dRes = ChatApiClient.deleteReply(
                                                                        mobile = replyAuthId,
                                                                        replyId = rep.id,
                                                                        bazaarAccountId = effectiveBazaarId,
                                                                        phoneNumber = effectivePhone
                                                                    )
                                                                    if (dRes.success) {
                                                                        replies = replies.filter { it.id != rep.id }
                                                                        onReplyDeleted()
                                                                    }
                                                                }
                                                            },
                                                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = CoralRed, modifier = Modifier.size(14.dp)) }
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        Text(
                                            text = rep.content,
                                            color = colors.textPrimary,
                                            fontSize = 14.8.sp,
                                            lineHeight = 22.5.sp
                                        )
                                    }
                                }
                            }
                            item {
                                Spacer(modifier = Modifier.height(28.dp))
                            }
                        }
                    }
                }

                // Edit Reply Dialog
                editingReply?.let { rep ->
                    AlertDialog(
                        onDismissRequest = { if (!isSavingReplyEdit) editingReply = null },
                        title = { Text("ویرایش پاسخ", color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
                        text = {
                            OutlinedTextField(
                                value = editReplyText,
                                onValueChange = { editReplyText = it },
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CyanBright,
                                    unfocusedBorderColor = colors.cardBorder,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary,
                                    focusedContainerColor = colors.inputBackground,
                                    unfocusedContainerColor = colors.inputBackground
                                )
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    if (editReplyText.isNotBlank() && !isSavingReplyEdit) {
                                        scope.launch {
                                            isSavingReplyEdit = true
                                            val effectiveBazaarId = replyAuthId
                                            val res = ChatApiClient.editReply(
                                                mobile = replyAuthId,
                                                replyId = rep.id,
                                                content = editReplyText,
                                                bazaarAccountId = effectiveBazaarId,
                                                phoneNumber = effectivePhone
                                            )
                                            if (res.success) {
                                                replies = replies.map {
                                                    if (it.id == rep.id) it.copy(content = editReplyText) else it
                                                }
                                            }
                                            isSavingReplyEdit = false
                                            editingReply = null
                                        }
                                    }
                                },
                                enabled = editReplyText.isNotBlank() && !isSavingReplyEdit
                            ) {
                                if (isSavingReplyEdit) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = CyanBright, strokeWidth = 2.dp)
                                } else {
                                    Text("ذخیره", color = CyanBright, fontWeight = FontWeight.Bold)
                                }
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = { editingReply = null },
                                enabled = !isSavingReplyEdit
                            ) {
                                Text("انصراف", color = colors.textMuted)
                            }
                        },
                        containerColor = colors.cardElevated
                    )
                }
            }
        }
    }
}
