package com.example.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.frostedGlassCard
import com.example.data.util.UserInitialsUtil

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.app.Activity
import com.example.data.auth.BazaarAuthManager
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.launch

const val PREFS_PROFILE_NAME = "prediction_user_prefs"
const val KEY_PROFILE_MOBILE = "pref_mobile"
const val KEY_PROFILE_EMAIL = "pref_email"
const val KEY_PROFILE_NAME = "pref_user_name"
const val KEY_PROFILE_INITIALS = "pref_user_initials"
const val KEY_BAZAAR_IS_LOGGED_IN = "pref_bazaar_is_logged_in"
const val KEY_BAZAAR_ACCOUNT_ID = "pref_bazaar_account_id"
const val KEY_BAZAAR_NICKNAME = "pref_bazaar_nickname"
const val KEY_BAZAAR_PHONE = "pref_bazaar_phone"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileBottomSheet(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val prefs = remember { context.getSharedPreferences(PREFS_PROFILE_NAME, Context.MODE_PRIVATE) }

    var userNameInput by remember {
        mutableStateOf(prefs.getString(KEY_PROFILE_NAME, "") ?: "")
    }
    var userMobileInput by remember {
        mutableStateOf(prefs.getString(KEY_PROFILE_MOBILE, "") ?: "")
    }
    var userEmailInput by remember {
        mutableStateOf(prefs.getString(KEY_PROFILE_EMAIL, "") ?: "")
    }
    val initials = remember(userNameInput) {
        UserInitialsUtil.computeUserInitials(userNameInput)
    }

    val coroutineScope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current

    var isSavedSuccess by remember { mutableStateOf(false) }

    var isBazaarLoggedIn by remember {
        val savedId = prefs.getString(KEY_BAZAAR_ACCOUNT_ID, "") ?: ""
        mutableStateOf(prefs.getBoolean(KEY_BAZAAR_IS_LOGGED_IN, false) && savedId.isNotBlank())
    }
    var bazaarAccountId by remember {
        mutableStateOf(prefs.getString(KEY_BAZAAR_ACCOUNT_ID, "") ?: "")
    }
    var bazaarNickname by remember {
        mutableStateOf(prefs.getString(KEY_BAZAAR_NICKNAME, "") ?: "")
    }
    var bazaarPhone by remember {
        mutableStateOf(prefs.getString(KEY_BAZAAR_PHONE, "") ?: "")
    }
    var bazaarLoginStatusMessage by remember { mutableStateOf<String?>(null) }
    var isBazaarStatusSuccess by remember { mutableStateOf<Boolean?>(null) }

    val bazaarAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data

            // استخراج کامل و بدون ریسک با BazaarAuthManager
            val userData = BazaarAuthManager.parseAuthResult(
                data = data,
                context = context,
                fallbackPhone = userMobileInput
            )

            if (userData.accountId.isNotBlank()) {
                val editor = prefs.edit()
                    .putBoolean(KEY_BAZAAR_IS_LOGGED_IN, true)
                    .putString(KEY_BAZAAR_ACCOUNT_ID, userData.accountId)

                if (userData.nickname.isNotBlank()) {
                    editor.putString(KEY_BAZAAR_NICKNAME, userData.nickname)
                    if (userNameInput.isBlank() || userNameInput == "کاربر مهمان") {
                        userNameInput = userData.nickname
                        editor.putString(KEY_PROFILE_NAME, userData.nickname)
                    }
                }
                if (userData.phone.isNotBlank()) {
                    editor.putString(KEY_BAZAAR_PHONE, userData.phone)
                    if (userMobileInput.isBlank()) {
                        userMobileInput = userData.phone
                        editor.putString(KEY_PROFILE_MOBILE, userData.phone)
                    }
                }
                editor.apply()

                isBazaarLoggedIn = true
                bazaarAccountId = userData.accountId
                bazaarNickname = userData.nickname
                bazaarPhone = userData.phone
                isBazaarStatusSuccess = true
                bazaarLoginStatusMessage = "ورود به حساب با موفقیت انجام شد."
                Toast.makeText(context, "ورود با موفقیت انجام شد ✓", Toast.LENGTH_SHORT).show()
            } else if (userData.authCode.isNotBlank()) {
                // اگر شناسه به صورت مستقیم در اینتنت نبود، با تبادل کد از سرور بازار دریافت می‌شود
                coroutineScope.launch {
                    val (serverUserId, _) = BazaarAuthManager.exchangeOAuthCodeForToken(userData.authCode)
                    if (!serverUserId.isNullOrBlank()) {
                        val editor = prefs.edit()
                            .putBoolean(KEY_BAZAAR_IS_LOGGED_IN, true)
                            .putString(KEY_BAZAAR_ACCOUNT_ID, serverUserId)
                        if (userData.nickname.isNotBlank()) {
                            editor.putString(KEY_BAZAAR_NICKNAME, userData.nickname)
                        }
                        if (userData.phone.isNotBlank()) {
                            editor.putString(KEY_BAZAAR_PHONE, userData.phone)
                        }
                        editor.apply()

                        isBazaarLoggedIn = true
                        bazaarAccountId = serverUserId
                        bazaarNickname = userData.nickname
                        bazaarPhone = userData.phone
                        isBazaarStatusSuccess = true
                        bazaarLoginStatusMessage = "ورود به حساب  موفقیت انجام شد."
                        Toast.makeText(context, "ورود با موفقیت انجام شد ✓", Toast.LENGTH_SHORT).show()
                    } else {
                        isBazaarStatusSuccess = false
                        bazaarLoginStatusMessage = "شناسه کاربر دریافت نشد. لطفاً به حساب خود وارد شوید."
                    }
                }
            } else {
                isBazaarStatusSuccess = false
                bazaarLoginStatusMessage = "شناسه کاربر دریافت نشد. لطفاً مطمئن شوید وارد حساب خود شده‌اید."
            }
        } else if (result.resultCode == Activity.RESULT_CANCELED) {
            isBazaarStatusSuccess = false
            bazaarLoginStatusMessage = "فرآیند ورود توسط کاربر لغو شد یا انجام نشد."
        } else {
            isBazaarStatusSuccess = false
            bazaarLoginStatusMessage = "ورود ناموفق بود. لطفاً از نصب و ورود به برنامه مطمئن شوید."
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler { onDismiss() }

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
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.background)
                ) {
                    // Header Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(colors.cardElevated)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "بستن",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "پروفایل و اطلاعات کاربری",
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = EmeraldGlow,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    HorizontalDivider(
                        color = colors.cardBorder,
                        thickness = 1.dp
                    )

                    // Scrollable Content
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // 1. Avatar & Profile Hero Card
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .frostedGlassCard(colors, RoundedCornerShape(20.dp))
                                .padding(18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Avatar Circle
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.radialGradient(
                                                listOf(Color(0xFF1E4663), Color(0xFF0C202F))
                                            )
                                        )
                                        .border(2.5.dp, EmeraldGlow, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = initials.ifBlank { UserInitialsUtil.computeUserInitials(userNameInput) },
                                        color = EmeraldGlow,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Text(
                                    text = userNameInput.ifBlank { "کاربر مهمان" },
                                    color = colors.textPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = EmeraldGlow,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "حساب کاربری فعال و متصل به سامانه",
                                        color = EmeraldGlow,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        // 2. Info Notice Box
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .frostedGlassCard(colors, RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "اطلاعات شماره موبایل و ایمیل شما در این بخش ذخیره شده و در بخش‌های پیش‌بینی نمادها، دریافت هشدارهای قیمتی و خروجی گزارش‌ها به صورت خودکار استفاده می‌شود.",
                                    color = colors.textSecondary,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }

                        // 3. User Details Edit Form
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .frostedGlassCard(colors, RoundedCornerShape(18.dp))
                                .padding(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(
                                    text = "ویرایش مشخصات",
                                    color = GoldLight,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                // Field 1: Name
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "نام و نام‌خانوادگی:",
                                        color = colors.textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.cardElevated)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                tint = CyanAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            BasicTextField(
                                                value = userNameInput,
                                                onValueChange = {
                                                    userNameInput = it
                                                },
                                                textStyle = TextStyle(
                                                    color = colors.textPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    textAlign = TextAlign.Start,
                                                    textDirection = TextDirection.Rtl
                                                ),
                                                keyboardOptions = KeyboardOptions(
                                                    imeAction = ImeAction.Next
                                                ),
                                                singleLine = true,
                                                cursorBrush = SolidColor(CyanAccent),
                                                modifier = Modifier.fillMaxWidth(),
                                                decorationBox = { innerTextField ->
                                                    if (userNameInput.isEmpty()) {
                                                        Text(
                                                            text = "مثال: کاربر مهمان",
                                                            color = colors.textMuted,
                                                            fontSize = 13.sp,
                                                            textAlign = TextAlign.Start,
                                                            modifier = Modifier.fillMaxWidth()
                                                        )
                                                    }
                                                    innerTextField()
                                                }
                                            )
                                        }
                                    }
                                }

                                // Field 2: Mobile (Displayed in Profile)
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "شماره موبایل (نمایشی در پروفایل):",
                                            color = colors.textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "نمایشی",
                                            color = CyanAccent,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.cardElevated)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Phone,
                                                contentDescription = null,
                                                tint = EmeraldGlow,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            BasicTextField(
                                                value = userMobileInput,
                                                onValueChange = { userMobileInput = it },
                                                textStyle = TextStyle(
                                                    color = colors.textPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    textAlign = TextAlign.Start,
                                                    textDirection = TextDirection.Rtl
                                                ),
                                                keyboardOptions = KeyboardOptions(
                                                    keyboardType = KeyboardType.Phone,
                                                    imeAction = ImeAction.Next
                                                ),
                                                singleLine = true,
                                                cursorBrush = SolidColor(EmeraldGlow),
                                                modifier = Modifier.fillMaxWidth(),
                                                decorationBox = { innerTextField ->
                                                    if (userMobileInput.isEmpty()) {
                                                        Text(
                                                            text = "مثال: 09121234567",
                                                            color = colors.textMuted,
                                                            fontSize = 13.sp,
                                                            textAlign = TextAlign.Start,
                                                            modifier = Modifier.fillMaxWidth()
                                                        )
                                                    }
                                                    innerTextField()
                                                }
                                            )
                                        }
                                    }
                                }

                                // Field 3: Email
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "پست الکترونیک (ایمیل):",
                                            color = colors.textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "اختیاری",
                                            color = colors.textMuted,
                                            fontSize = 11.sp
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.cardElevated)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Email,
                                                contentDescription = null,
                                                tint = CyanAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            BasicTextField(
                                                value = userEmailInput,
                                                onValueChange = { userEmailInput = it },
                                                textStyle = TextStyle(
                                                    color = colors.textPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    textAlign = TextAlign.Start,
                                                    textDirection = TextDirection.Rtl
                                                ),
                                                keyboardOptions = KeyboardOptions(
                                                    keyboardType = KeyboardType.Email,
                                                    imeAction = ImeAction.Done
                                                ),
                                                keyboardActions = KeyboardActions(
                                                    onDone = {
                                                        focusManager.clearFocus()
                                                        keyboardController?.hide()
                                                    }
                                                ),
                                                singleLine = true,
                                                cursorBrush = SolidColor(CyanAccent),
                                                modifier = Modifier.fillMaxWidth(),
                                                decorationBox = { innerTextField ->
                                                    if (userEmailInput.isEmpty()) {
                                                        Text(
                                                            text = "user@example.com",
                                                            color = colors.textMuted,
                                                            fontSize = 13.sp,
                                                            textAlign = TextAlign.Start,
                                                            modifier = Modifier.fillMaxWidth()
                                                        )
                                                    }
                                                    innerTextField()
                                                }
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                // Save Button
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(EmeraldPrimary, Color(0xFF0088A8))
                                            )
                                        )
                                        .clickable {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()

                                            val cleanMob = userMobileInput.trim()
                                            val cleanEmail = userEmailInput.trim()
                                            val cleanName = userNameInput.trim()

                                            prefs.edit()
                                                .putString(KEY_PROFILE_MOBILE, cleanMob)
                                                .putString(KEY_PROFILE_EMAIL, cleanEmail)
                                                .putString(KEY_PROFILE_NAME, cleanName.ifBlank { "کاربر مهمان" })
                                                .putString(KEY_PROFILE_INITIALS, UserInitialsUtil.computeUserInitials(cleanName))
                                                .apply()

                                            isSavedSuccess = true
                                            Toast.makeText(context, "اطلاعات پروفایل با موفقیت ذخیره شد.", Toast.LENGTH_SHORT).show()
                                            onDismiss()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSavedSuccess) Icons.Default.CheckCircle else Icons.Default.Save,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (isSavedSuccess) "تغییرات ذخیره شد ✓" else "ذخیره تغییرات پروفایل",
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        // 4. Summary Badges Section
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .frostedGlassCard(colors, RoundedCornerShape(16.dp))
                                .padding(14.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "دسترسی‌های حساب کاربری",
                                    color = colors.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Item 1: Predictions
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.cardElevated)
                                            .padding(10.dp)
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Assessment,
                                                    contentDescription = null,
                                                    tint = EmeraldGlow,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "پیش‌بینی نمادها",
                                                    color = colors.textPrimary,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Text(
                                                text = if (userMobileInput.isNotBlank()) "متصل و مجاز به رای" else "نیاز به ثبت شماره",
                                                color = if (userMobileInput.isNotBlank()) EmeraldGlow else GoldLight,
                                                fontSize = 10.5.sp
                                            )
                                        }
                                    }

                                    // Item 2: Alerts
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.cardElevated)
                                            .padding(10.dp)
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Notifications,
                                                    contentDescription = null,
                                                    tint = GoldLight,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "هشدارهای قیمت",
                                                    color = colors.textPrimary,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Text(
                                                text = "پایش ۵ دقیقه‌ای فعال",
                                                color = EmeraldGlow,
                                                fontSize = 10.5.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 5. CafeBazaar Login Card (نمایش بر اساس مارکت و زمان نصب)
                        if (com.example.data.util.StoreDetectionManager.shouldShowBazaarLogin(context)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .frostedGlassCard(colors, RoundedCornerShape(18.dp))
                                .padding(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF2E7D32).copy(alpha = 0.15f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ShoppingBag,
                                                contentDescription = null,
                                                tint = Color(0xFF4CAF50),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        Text(
                                            text = "ورود  ",
                                            color = colors.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    // Status Badge (موفق / ناموفق / متصل نشده)
                                    val badgeText = if (isBazaarLoggedIn) "ورود موفق ✓" else "متصل نیست"
                                    val badgeColor = if (isBazaarLoggedIn) Color(0xFF4CAF50) else colors.textMuted
                                    val badgeBg = if (isBazaarLoggedIn) Color(0xFF4CAF50).copy(alpha = 0.15f) else colors.cardElevated

                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(badgeBg)
                                            .border(1.dp, badgeColor.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = badgeText,
                                            color = badgeColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Text(
                                    text = if (isBazaarLoggedIn) {
                                        "حساب کاربری شما با شناسه متصل است و وضعیت ورود موفق می‌باشد."
                                    } else {
                                        "با لمس دکمه زیر می‌توانید از طریق حساب خود وارد برنامه شوید."
                                    },
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp
                                )

                                if (isBazaarLoggedIn && (bazaarNickname.isNotBlank() || bazaarPhone.isNotBlank())) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.cardElevated)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        // 1. Nickname (اگر وجود داشته باشد)
                                        if (bazaarNickname.isNotBlank()) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "نام نمایشی در :",
                                                    color = colors.textSecondary,
                                                    fontSize = 12.sp
                                                )
                                                Text(
                                                    text = bazaarNickname,
                                                    color = colors.textPrimary,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        // 2. Mobile (اگر توسط بازار یا حساب ثبت شده باشد)
                                        if (bazaarPhone.isNotBlank()) {
                                            if (bazaarNickname.isNotBlank()) {
                                                HorizontalDivider(color = colors.cardBorder, thickness = 0.5.dp)
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "شماره تماس :",
                                                    color = colors.textSecondary,
                                                    fontSize = 12.sp
                                                )
                                                Text(
                                                    text = bazaarPhone,
                                                    color = EmeraldGlow,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                // Action Button: ورود با بازار یا خروج
                                if (!isBazaarLoggedIn) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(46.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(Color(0xFF1B5E20), Color(0xFF2E7D32), Color(0xFF43A047))
                                                )
                                            )
                                            .clickable {
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                                val intent = BazaarAuthManager.createBazaarLoginIntent(context)
                                                if (intent != null) {
                                                    try {
                                                        bazaarAuthLauncher.launch(intent)
                                                    } catch (e: Exception) {
                                                        isBazaarStatusSuccess = false
                                                        bazaarLoginStatusMessage = "خطا در اجرای فرآیند ورود با ."
                                                    }
                                                } else {
                                                    if (!BazaarAuthManager.isBazaarInstalled(context)) {
                                                        isBazaarStatusSuccess = false
                                                        bazaarLoginStatusMessage = "برنامه کافه‌بازار روی دستگاه شما نصب نیست."
                                                        Toast.makeText(context, "کافه‌بازار نصب نیست. هدایت به دانلود...", Toast.LENGTH_SHORT).show()
                                                        BazaarAuthManager.openBazaarInstallPage(context)
                                                    } else {
                                                        // تلاش مستقیم با اکشن بازار
                                                        try {
                                                            val directIntent = android.content.Intent("ir.cafebazaar.intent.action.OAUTH").apply {
                                                                setPackage(BazaarAuthManager.BAZAAR_PACKAGE_NAME)
                                                                putExtra("client_id", BazaarAuthManager.clientId)
                                                                putExtra("redirect_uri", "app://bazaar_login")
                                                            }
                                                            bazaarAuthLauncher.launch(directIntent)
                                                        } catch (e: Exception) {
                                                            isBazaarStatusSuccess = false
                                                            bazaarLoginStatusMessage = "خطا: نسخه شما از این سرویس پشتیبانی نمی‌کند."
                                                        }
                                                    }
                                                }
                                            },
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
                                                text = "ورود به حساب ",
                                                color = Color.White,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                } else {
                                    // دکمه خروج از حساب بازار
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.cardElevated)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                            .clickable {
                                                prefs.edit()
                                                    .putBoolean(KEY_BAZAAR_IS_LOGGED_IN, false)
                                                    .remove(KEY_BAZAAR_ACCOUNT_ID)
                                                    .remove(KEY_BAZAAR_NICKNAME)
                                                    .remove(KEY_BAZAAR_PHONE)
                                                    .apply()
                                                isBazaarLoggedIn = false
                                                bazaarAccountId = ""
                                                bazaarNickname = ""
                                                bazaarPhone = ""
                                                isBazaarStatusSuccess = null
                                                bazaarLoginStatusMessage = "از حساب خارج شدید."
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ExitToApp,
                                                contentDescription = null,
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "خروج از حساب ",
                                                color = colors.textSecondary,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }

                                // پیام نمایش وضعیت (موفق / ناموفق)
                                if (!bazaarLoginStatusMessage.isNullOrBlank()) {
                                    val isSuccess = isBazaarStatusSuccess == true
                                    val statusBg = if (isSuccess) Color(0xFF4CAF50).copy(alpha = 0.12f) else Color(0xFFEF5350).copy(alpha = 0.12f)
                                    val statusBorder = if (isSuccess) Color(0xFF4CAF50).copy(alpha = 0.35f) else Color(0xFFEF5350).copy(alpha = 0.35f)
                                    val statusColor = if (isSuccess) Color(0xFF4CAF50) else Color(0xFFEF5350)
                                    val statusIcon = if (isSuccess) Icons.Default.CheckCircle else Icons.Default.Cancel

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(statusBg)
                                            .border(1.dp, statusBorder, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = statusIcon,
                                                contentDescription = null,
                                                tint = statusColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = bazaarLoginStatusMessage ?: "",
                                                color = statusColor,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        }

                        // Bottom spacer and navigation bar inset for Android 16 / gesture navigation
                        Spacer(modifier = Modifier.height(48.dp))
                        Spacer(modifier = Modifier.navigationBarsPadding())
                    }
                }
            }
        }
    }
}
