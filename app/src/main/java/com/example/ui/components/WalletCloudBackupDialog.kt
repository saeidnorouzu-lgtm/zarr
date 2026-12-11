package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.example.data.api.ZarAfzarAssetsApiClient
import com.example.data.api.ZarAfzarRemoteAsset
import com.example.data.api.ZarAfzarUser
import com.example.data.auth.BazaarAuthManager
import com.example.data.db.CalculationEntity
import com.example.ui.screens.KEY_BAZAAR_ACCOUNT_ID
import com.example.ui.screens.KEY_BAZAAR_IS_LOGGED_IN
import com.example.ui.screens.KEY_BAZAAR_PHONE
import com.example.ui.screens.KEY_PROFILE_MOBILE
import com.example.ui.screens.KEY_PROFILE_NAME
import com.example.ui.screens.PREFS_PROFILE_NAME
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.launch

private const val PREFS_WALLET_BACKUP = "wallet_backup_metadata_prefs"
private const val KEY_LAST_BACKUP_TIME = "last_backup_time"
private const val KEY_LAST_BACKUP_COUNT = "last_backup_count"
private const val KEY_LAST_RESTORE_TIME = "last_restore_time"

@Composable
fun WalletCloudBackupDialog(
    viewModel: GoldCalculatorViewModel,
    localAssets: List<CalculationEntity>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val profilePrefs = remember { context.getSharedPreferences(PREFS_PROFILE_NAME, Context.MODE_PRIVATE) }
    val backupPrefs = remember { context.getSharedPreferences(PREFS_WALLET_BACKUP, Context.MODE_PRIVATE) }

    var userMobile by remember {
        mutableStateOf(
            profilePrefs.getString(KEY_PROFILE_MOBILE, "")?.ifBlank {
                profilePrefs.getString(KEY_BAZAAR_PHONE, "") ?: ""
            } ?: ""
        )
    }
    var userName by remember {
        mutableStateOf(profilePrefs.getString(KEY_PROFILE_NAME, "") ?: "")
    }
    var bazaarAccountId by remember {
        mutableStateOf(profilePrefs.getString(KEY_BAZAAR_ACCOUNT_ID, "") ?: "")
    }
    var isBazaarLoggedIn by remember {
        mutableStateOf(profilePrefs.getBoolean(KEY_BAZAAR_IS_LOGGED_IN, false) && bazaarAccountId.isNotBlank())
    }

    var lastBackupTime by remember {
        mutableStateOf(backupPrefs.getLong(KEY_LAST_BACKUP_TIME, 0L))
    }
    var lastBackupCount by remember {
        mutableStateOf(backupPrefs.getInt(KEY_LAST_BACKUP_COUNT, 0))
    }
    var lastRestoreTime by remember {
        mutableStateOf(backupPrefs.getLong(KEY_LAST_RESTORE_TIME, 0L))
    }

    val isWalletEmpty = localAssets.isEmpty()

    // Tab state: 0 -> پشتیبان‌گیری (فایلی و ابری), 1 -> بازیابی (از فایل یا سرور)
    // وقتی دارایی خالی است تب پشتیبان‌گیری مخفی شده و مستقیماً روی بازیابی تنظیم می‌شود
    var selectedTab by remember(isWalletEmpty) {
        mutableStateOf(if (isWalletEmpty) 1 else 0)
    }

    // Cloud Backup states
    var isBackupLoading by remember { mutableStateOf(false) }
    var backupStatusMessage by remember { mutableStateOf<String?>(null) }
    var isBackupSuccess by remember { mutableStateOf<Boolean?>(null) }

    // Cloud Restore states
    var isFetchLoading by remember { mutableStateOf(false) }
    var remoteAssets by remember { mutableStateOf<List<ZarAfzarRemoteAsset>?>(null) }
    var restoreStatusMessage by remember { mutableStateOf<String?>(null) }

    // File restore state
    var fileImportedAssets by remember { mutableStateOf<List<CalculationEntity>?>(null) }
    var fileImportMessage by remember { mutableStateOf<String?>(null) }

    // Restore mode: true -> replace all, false -> merge/append
    var restoreReplaceAll by remember { mutableStateOf(true) }

    // File Picker for importing backup JSON
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val parsed = WalletFileBackupHelper.parseBackupFromUri(context, uri)
            if (parsed != null && parsed.isNotEmpty()) {
                fileImportedAssets = parsed
                fileImportMessage = "تعداد ${PersianFormatters.toPersianDigits(parsed.size.toString())} قلم دارایی در فایل شناسایی شد."
            } else {
                fileImportedAssets = null
                fileImportMessage = "خطا در خواندن فایل یا نامعتبر بودن ساختار فایل پشتیبان."
                Toast.makeText(context, "فایل انتخاب شده معتبر نیست.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Launcher ورود با بازار
    val bazaarAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val userData = BazaarAuthManager.parseAuthResult(data, context, userMobile)
            if (userData.accountId.isNotBlank() || userData.phone.isNotBlank()) {
                if (userData.accountId.isNotBlank()) bazaarAccountId = userData.accountId
                if (userData.phone.isNotBlank()) userMobile = userData.phone
                if (userData.nickname.isNotBlank() && userName.isBlank()) userName = userData.nickname
                isBazaarLoggedIn = true

                profilePrefs.edit()
                    .putBoolean(KEY_BAZAAR_IS_LOGGED_IN, true)
                    .putString(KEY_BAZAAR_ACCOUNT_ID, bazaarAccountId)
                    .putString(KEY_BAZAAR_PHONE, userMobile)
                    .putString(KEY_PROFILE_MOBILE, userMobile)
                    .apply()

                Toast.makeText(context, "ورود  با موفقیت انجام شد", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun saveUserPhoneLocally(phone: String) {
        profilePrefs.edit()
            .putString(KEY_PROFILE_MOBILE, phone.trim())
            .apply()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .clickable {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    },
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .fillMaxHeight(0.88f)
                        .clickable(enabled = false) {},
                    shape = RoundedCornerShape(24.dp),
                    color = colors.sheetBackground,
                    tonalElevation = 8.dp,
                    shadowElevation = 16.dp,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (colors.isDark) EmeraldGlow.copy(alpha = 0.35f) else EmeraldPrimary.copy(alpha = 0.3f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .imePadding()
                    ) {
                        // Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (colors.isDark) {
                                        Brush.horizontalGradient(
                                            listOf(EmeraldPrimary.copy(alpha = 0.35f), Color(0xFF1E293B))
                                        )
                                    } else {
                                        Brush.horizontalGradient(
                                            listOf(EmeraldPrimary.copy(alpha = 0.15f), Color(0xFFF1F5F9))
                                        )
                                    }
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(if (colors.isDark) EmeraldGlow.copy(alpha = 0.2f) else EmeraldPrimary.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CloudSync,
                                        contentDescription = null,
                                        tint = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "پشتیبان‌گیری و بازیابی دارایی‌ها",
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = if (colors.isDark) GoldLight else GoldPrimary,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = "پشتیبان آفلاین مطمئن (JSON) و ابری زرافزار",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "بستن",
                                    tint = colors.textSecondary
                                )
                            }
                        }

                        // Tab Switcher: پشتیبان‌گیری / بازیابی (فقط در صورتی که به بازار متصل باشد و کیف پول خالی نباشد نمایش داده می‌شود)
                        if (isBazaarLoggedIn && !isWalletEmpty) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.cardBackground)
                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                    .padding(3.dp)
                            ) {
                                // تب پشتیبان‌گیری
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (selectedTab == 0) {
                                                if (colors.isDark) EmeraldPrimary.copy(alpha = 0.8f) else EmeraldPrimary
                                            } else Color.Transparent
                                        )
                                        .clickable {
                                            selectedTab = 0
                                            backupStatusMessage = null
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CloudUpload,
                                            contentDescription = null,
                                            tint = if (selectedTab == 0) Color.White else colors.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "پشتیبان‌گیری",
                                            color = if (selectedTab == 0) Color.White else colors.textSecondary,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }

                                // تب بازیابی
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (selectedTab == 1) {
                                                if (colors.isDark) Color(0xFF0284C7) else Color(0xFF0284C7)
                                            } else Color.Transparent
                                        )
                                        .clickable {
                                            selectedTab = 1
                                            restoreStatusMessage = null
                                            fileImportMessage = null
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CloudDownload,
                                            contentDescription = null,
                                            tint = if (selectedTab == 1) Color.White else colors.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "بازیابی اطلاعات",
                                            color = if (selectedTab == 1) Color.White else colors.textSecondary,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        // Main Content Scrollable
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {

                            val showBazaarLoginCard = com.example.data.util.StoreDetectionManager.shouldShowBazaarLogin(context)

                            if (!isBazaarLoggedIn && showBazaarLoginCard) {
                                // در صورت عدم اتصال به حساب و فعال بودن نمایش لاگین، کارت ورود نمایش داده می‌شود
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(
                                            if (colors.isDark) {
                                                Brush.verticalGradient(
                                                    listOf(Color(0xFF064E3B).copy(alpha = 0.35f), colors.cardBackground)
                                                )
                                            } else {
                                                Brush.verticalGradient(
                                                    listOf(Color(0xFFECFDF5), colors.cardBackground)
                                                )
                                            }
                                        )
                                        .border(1.2.dp, EmeraldPrimary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                                        .padding(20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(CircleShape)
                                                .background(EmeraldPrimary.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CloudSync,
                                                contentDescription = null,
                                                tint = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }

                                        Text(
                                            text = "ورود با بازار جهت ارسال و دریافت دارایی‌ها از سرور زرافزار",
                                            color = colors.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 22.sp
                                        )

                                        Text(
                                            text = "برای پشتیبان‌گیری ابری و همگام‌سازی و بازیابی خودکار دارایی‌های ثبت‌شده خود در سرور زرافزار، لطفاً وارد حساب شوید.",
                                            color = colors.textSecondary,
                                            fontSize = 12.sp,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 18.sp
                                        )

                                        Spacer(modifier = Modifier.height(4.dp))

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(EmeraldPrimary, Color(0xFF047857))
                                                    )
                                                )
                                                .clickable {
                                                    val intent = BazaarAuthManager.createBazaarLoginIntent(context)
                                                    if (intent != null) {
                                                        bazaarAuthLauncher.launch(intent)
                                                    } else {
                                                        Toast.makeText(context, "برنامه کافه‌بازار نصب نیست.", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                                .padding(vertical = 12.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Person,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "ورود با حساب ",
                                                    color = Color.White,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {

                            // ==========================================
                            // TAB 0: پشتیبان‌گیری (فایلی و ابری)
                            // ==========================================
                            if (selectedTab == 0 && !isWalletEmpty) {

                                // SECTION 1: Offline File Backup
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            if (colors.isDark) {
                                                Brush.verticalGradient(
                                                    listOf(Color(0xFF064E3B).copy(alpha = 0.4f), colors.cardBackground)
                                                )
                                            } else {
                                                Brush.verticalGradient(
                                                    listOf(Color(0xFFECFDF5), colors.cardBackground)
                                                )
                                            }
                                        )
                                        .border(1.5.dp, EmeraldPrimary.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                        .padding(14.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(EmeraldPrimary.copy(alpha = 0.2f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Description,
                                                    contentDescription = null,
                                                    tint = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = "پشتیبان‌گیری فایلی (JSON)",
                                                    color = colors.textPrimary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "تولید فایل پشتیبان و ذخیره در تلگرام، درایو، حافظه یا واتساپ",
                                                    color = colors.textSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }

                                        HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "تعداد دارایی‌های ثبت‌شده:",
                                                color = colors.textSecondary,
                                                fontSize = 12.sp
                                            )
                                            Text(
                                                text = "${PersianFormatters.toPersianDigits(localAssets.size.toString())} قلم",
                                                color = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        // Action Button for File Backup
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(EmeraldPrimary, Color(0xFF047857))
                                                    )
                                                )
                                                .clickable(enabled = localAssets.isNotEmpty()) {
                                                    val file = WalletFileBackupHelper.generateBackupFile(context, localAssets)
                                                    if (file != null) {
                                                        backupPrefs.edit()
                                                            .putLong(KEY_LAST_BACKUP_TIME, System.currentTimeMillis())
                                                            .putInt(KEY_LAST_BACKUP_COUNT, localAssets.size)
                                                            .apply()
                                                        lastBackupTime = System.currentTimeMillis()
                                                        lastBackupCount = localAssets.size
                                                        WalletFileBackupHelper.shareBackupFile(context, file)
                                                    } else {
                                                        Toast.makeText(context, "خطا در ایجاد فایل پشتیبان.", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                                .padding(vertical = 11.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Share,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = if (localAssets.isEmpty()) "کیف پول خالی است" else "ایجاد و اشتراک‌گذاری فایل پشتیبان JSON",
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                // SECTION 2: Cloud Server Backup (ZarAfzar Server)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(colors.cardBackground)
                                        .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                                        .padding(14.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(if (colors.isDark) CyanAccent.copy(alpha = 0.2f) else Color(0xFFE0F2FE)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Storage,
                                                    contentDescription = null,
                                                    tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = "پشتیبان‌گیری ابری سرور زرافزار",
                                                    color = colors.textPrimary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "ذخیره در پایگاه داده ابری با شناسه حساب کاربری",
                                                    color = colors.textSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }

                                        // Cloud Backup Action Button
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    if (isBackupLoading) SolidColor(Color.Gray.copy(alpha = 0.4f))
                                                    else Brush.horizontalGradient(
                                                        listOf(Color(0xFF0284C7), Color(0xFF0369A1))
                                                    )
                                                )
                                                .clickable(enabled = !isBackupLoading && localAssets.isNotEmpty()) {
                                                    if (!isBazaarLoggedIn && userMobile.isBlank() && bazaarAccountId.isBlank()) {
                                                        val intent = BazaarAuthManager.createBazaarLoginIntent(context)
                                                        if (intent != null) {
                                                            Toast.makeText(context, "لطفاً ابتدا وارد حساب شوید", Toast.LENGTH_SHORT).show()
                                                            bazaarAuthLauncher.launch(intent)
                                                        } else {
                                                            Toast.makeText(context, "برنامه کافه‌بازار نصب نیست.", Toast.LENGTH_SHORT).show()
                                                        }
                                                        return@clickable
                                                    }

                                                    keyboardController?.hide()
                                                    focusManager.clearFocus()
                                                    isBackupLoading = true
                                                    backupStatusMessage = null

                                                    val user = ZarAfzarUser(
                                                        mobile = userMobile.trim(),
                                                        bazaarAccountId = bazaarAccountId.trim(),
                                                        name = userName.trim()
                                                    )

                                                    coroutineScope.launch {
                                                        val result = ZarAfzarAssetsApiClient.backupAllAssets(user, localAssets)
                                                        isBackupLoading = false
                                                        isBackupSuccess = result.isSuccess
                                                        if (result.isSuccess) {
                                                            backupPrefs.edit()
                                                                .putLong(KEY_LAST_BACKUP_TIME, System.currentTimeMillis())
                                                                .putInt(KEY_LAST_BACKUP_COUNT, result.backedUpCount)
                                                                .apply()
                                                            lastBackupTime = System.currentTimeMillis()
                                                            lastBackupCount = result.backedUpCount
                                                            backupStatusMessage = "پشتیبان‌گیری ابری با موفقیت انجام شد (${PersianFormatters.toPersianDigits(result.backedUpCount.toString())} قلم ثبت شد)."
                                                        } else {
                                                            backupStatusMessage = result.errorMessage ?: "سرور زرافزار در حال حاضر در دسترس نیست."
                                                        }
                                                    }
                                                }
                                                .padding(vertical = 11.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isBackupLoading) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    CircularProgressIndicator(
                                                        color = Color.White,
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp
                                                    )
                                                    Text(
                                                        text = "در حال ارسال به سرور زرافزار...",
                                                        color = Color.White,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            } else {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.CloudUpload,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Text(
                                                        text = "ارسال دارایی‌ها به سرور ابری",
                                                        color = Color.White,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }

                                        // Status Message for Cloud Backup
                                        AnimatedVisibility(
                                            visible = backupStatusMessage != null,
                                            enter = fadeIn(),
                                            exit = fadeOut()
                                        ) {
                                            backupStatusMessage?.let { msg ->
                                                val isOk = isBackupSuccess == true
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(
                                                            if (isOk) {
                                                                if (colors.isDark) Color(0xFF064E3B).copy(alpha = 0.5f) else Color(0xFFECFDF5)
                                                            } else {
                                                                if (colors.isDark) Color(0xFF7F1D1D).copy(alpha = 0.4f) else Color(0xFFFEF2F2)
                                                            }
                                                        )
                                                        .border(
                                                            1.dp,
                                                            if (isOk) EmeraldPrimary.copy(alpha = 0.5f) else Color(0xFFEF4444).copy(alpha = 0.4f),
                                                            RoundedCornerShape(10.dp)
                                                        )
                                                        .padding(10.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.Top,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = if (isOk) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                                            contentDescription = null,
                                                            tint = if (isOk) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else Color(0xFFEF4444),
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Text(
                                                            text = msg,
                                                            color = if (isOk) (if (colors.isDark) EmeraldGlow else Color(0xFF065F46)) else Color(0xFF991B1B),
                                                            fontSize = 11.5.sp,
                                                            lineHeight = 17.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Info note about last backup
                                if (lastBackupTime > 0L) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CloudDone,
                                            contentDescription = null,
                                            tint = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "آخرین پشتیبان‌گیری: ${PersianFormatters.formatPersianDate(lastBackupTime)} (${PersianFormatters.toPersianDigits(lastBackupCount.toString())} قلم)",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }

                            // ==========================================
                            // TAB 1: بازیابی اطلاعات (از فایل یا سرور)
                            // ==========================================
                            if (selectedTab == 1) {

                                // SECTION 1: Restore from Offline JSON File (Instant & 100% Reliable)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            if (colors.isDark) {
                                                Brush.verticalGradient(
                                                    listOf(Color(0xFF3B0764).copy(alpha = 0.30f), colors.cardBackground)
                                                )
                                            } else {
                                                Brush.verticalGradient(
                                                    listOf(Color(0xFFFAF5FF), colors.cardBackground)
                                                )
                                            }
                                        )
                                        .border(1.5.dp, Color(0xFF8B5CF6).copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                        .padding(14.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF8B5CF6).copy(alpha = 0.18f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.FolderOpen,
                                                    contentDescription = null,
                                                    tint = if (colors.isDark) Color(0xFFC4B5FD) else Color(0xFF7C3AED),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = "بازیابی از فایل پشتیبان (JSON حافظه)",
                                                    color = colors.textPrimary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "انتخاب فایل .json ذخیره شده در گوشی، تلگرام یا درایو",
                                                    color = colors.textSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }

                                        // Choose file button
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9))
                                                    )
                                                )
                                                .clickable {
                                                    filePickerLauncher.launch("*/*")
                                                }
                                                .padding(vertical = 11.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.FolderOpen,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "انتخاب فایل پشتیبان از حافظه دستگاه",
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        // Display parsed file result and apply button
                                        AnimatedVisibility(
                                            visible = fileImportedAssets != null,
                                            enter = fadeIn(),
                                            exit = fadeOut()
                                        ) {
                                            fileImportedAssets?.let { assetsList ->
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(if (colors.isDark) Color(0xFF064E3B).copy(alpha = 0.4f) else Color(0xFFECFDF5))
                                                        .border(1.dp, EmeraldPrimary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                                        .padding(10.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.CheckCircle,
                                                            contentDescription = null,
                                                            tint = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Text(
                                                            text = "تعداد ${PersianFormatters.toPersianDigits(assetsList.size.toString())} قلم دارایی آماده بازیابی است.",
                                                            color = if (colors.isDark) EmeraldGlow else Color(0xFF065F46),
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }

                                                    // Option: Replace or Merge
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            modifier = Modifier.clickable { restoreReplaceAll = true }
                                                        ) {
                                                            RadioButton(
                                                                selected = restoreReplaceAll,
                                                                onClick = { restoreReplaceAll = true },
                                                                colors = RadioButtonDefaults.colors(
                                                                    selectedColor = EmeraldPrimary
                                                                )
                                                            )
                                                            Text(
                                                                text = "جایگزینی کامل",
                                                                color = colors.textPrimary,
                                                                fontSize = 11.5.sp
                                                            )
                                                        }

                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            modifier = Modifier.clickable { restoreReplaceAll = false }
                                                        ) {
                                                            RadioButton(
                                                                selected = !restoreReplaceAll,
                                                                onClick = { restoreReplaceAll = false },
                                                                colors = RadioButtonDefaults.colors(
                                                                    selectedColor = EmeraldPrimary
                                                                )
                                                            )
                                                            Text(
                                                                text = "افزودن و ترکیب",
                                                                color = colors.textPrimary,
                                                                fontSize = 11.5.sp
                                                            )
                                                        }
                                                    }

                                                    // Apply Button
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(
                                                                Brush.horizontalGradient(
                                                                    listOf(EmeraldPrimary, Color(0xFF047857))
                                                                )
                                                            )
                                                            .clickable {
                                                                viewModel.restoreEntities(assetsList, restoreReplaceAll) { count ->
                                                                    backupPrefs.edit()
                                                                        .putLong(KEY_LAST_RESTORE_TIME, System.currentTimeMillis())
                                                                        .apply()
                                                                    Toast.makeText(
                                                                        context,
                                                                        "تعداد ${PersianFormatters.toPersianDigits(count.toString())} دارایی با موفقیت در کیف پول بازیابی شد.",
                                                                        Toast.LENGTH_LONG
                                                                    ).show()
                                                                    onDismiss()
                                                                }
                                                            }
                                                            .padding(vertical = 9.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = "تایید و بازیابی ${PersianFormatters.toPersianDigits(assetsList.size.toString())} دارایی در کیف پول",
                                                            color = Color.White,
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (fileImportMessage != null && fileImportedAssets == null) {
                                            Text(
                                                text = fileImportMessage ?: "",
                                                color = Color(0xFFEF4444),
                                                fontSize = 11.5.sp
                                            )
                                        }
                                    }
                                }

                                // SECTION 2: Restore from ZarAfzar Cloud Server
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(colors.cardBackground)
                                        .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                                        .padding(14.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(if (colors.isDark) CyanAccent.copy(alpha = 0.2f) else Color(0xFFE0F2FE)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.CloudDownload,
                                                    contentDescription = null,
                                                    tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = "استعلام و بازیابی از سرور زرافزار",
                                                    color = colors.textPrimary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "جستجوی دارایی‌های ذخیره شده در سرور با حساب کاربری",
                                                    color = colors.textSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }

                                        // Fetch from cloud button
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    if (isFetchLoading) SolidColor(Color.Gray.copy(alpha = 0.4f))
                                                    else Brush.horizontalGradient(
                                                        listOf(Color(0xFF0284C7), Color(0xFF0369A1))
                                                    )
                                                )
                                                .clickable(enabled = !isFetchLoading) {
                                                    if (!isBazaarLoggedIn && userMobile.isBlank() && bazaarAccountId.isBlank()) {
                                                        val intent = BazaarAuthManager.createBazaarLoginIntent(context)
                                                        if (intent != null) {
                                                            Toast.makeText(context, "لطفاً ابتدا وارد حساب شوید", Toast.LENGTH_SHORT).show()
                                                            bazaarAuthLauncher.launch(intent)
                                                        } else {
                                                            Toast.makeText(context, "برنامه کافه‌بازار نصب نیست.", Toast.LENGTH_SHORT).show()
                                                        }
                                                        return@clickable
                                                    }

                                                    keyboardController?.hide()
                                                    focusManager.clearFocus()
                                                    isFetchLoading = true
                                                    restoreStatusMessage = null
                                                    remoteAssets = null

                                                    val user = ZarAfzarUser(
                                                        mobile = userMobile.trim(),
                                                        bazaarAccountId = bazaarAccountId.trim(),
                                                        name = userName.trim()
                                                    )

                                                    coroutineScope.launch {
                                                        val result = ZarAfzarAssetsApiClient.getAssets(user)
                                                        isFetchLoading = false
                                                        if (result.isSuccess) {
                                                            val list = result.getOrNull() ?: emptyList()
                                                            remoteAssets = list
                                                            if (list.isEmpty()) {
                                                                restoreStatusMessage = "هیچ دارایی‌ای برای این حساب در سرور زرافزار ثبت نشده است."
                                                            }
                                                        } else {
                                                            restoreStatusMessage = result.exceptionOrNull()?.message ?: "سرور زرافزار در دسترس نیست."
                                                        }
                                                    }
                                                }
                                                .padding(vertical = 11.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isFetchLoading) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    CircularProgressIndicator(
                                                        color = Color.White,
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp
                                                    )
                                                    Text(
                                                        text = "در حال دریافت اطلاعات از سرور...",
                                                        color = Color.White,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            } else {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Refresh,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Text(
                                                        text = "استعلام و دریافت دارایی‌ها از سرور",
                                                        color = Color.White,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }

                                        // Status message or error
                                        AnimatedVisibility(
                                            visible = restoreStatusMessage != null,
                                            enter = fadeIn(),
                                            exit = fadeOut()
                                        ) {
                                            restoreStatusMessage?.let { msg ->
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(if (colors.isDark) Color(0xFF7F1D1D).copy(alpha = 0.4f) else Color(0xFFFEF2F2))
                                                        .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                                        .padding(10.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.Top,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.ErrorOutline,
                                                            contentDescription = null,
                                                            tint = Color(0xFFEF4444),
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Text(
                                                            text = msg,
                                                            color = Color(0xFF991B1B),
                                                            fontSize = 11.5.sp,
                                                            lineHeight = 17.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Display fetched remote assets and apply button
                                        AnimatedVisibility(
                                            visible = !remoteAssets.isNullOrEmpty(),
                                            enter = fadeIn(),
                                            exit = fadeOut()
                                        ) {
                                            remoteAssets?.let { rList ->
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(if (colors.isDark) Color(0xFF064E3B).copy(alpha = 0.4f) else Color(0xFFECFDF5))
                                                        .border(1.dp, EmeraldPrimary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                                        .padding(10.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.CheckCircle,
                                                            contentDescription = null,
                                                            tint = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Text(
                                                            text = "تعداد ${PersianFormatters.toPersianDigits(rList.size.toString())} دارایی در سرور یافت شد.",
                                                            color = if (colors.isDark) EmeraldGlow else Color(0xFF065F46),
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }

                                                    // Apply Button
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(
                                                                Brush.horizontalGradient(
                                                                    listOf(EmeraldPrimary, Color(0xFF047857))
                                                                )
                                                            )
                                                            .clickable {
                                                                viewModel.restoreAssetsFromCloud(rList, restoreReplaceAll) { count ->
                                                                    backupPrefs.edit()
                                                                        .putLong(KEY_LAST_RESTORE_TIME, System.currentTimeMillis())
                                                                        .apply()
                                                                    Toast.makeText(
                                                                        context,
                                                                        "تعداد ${PersianFormatters.toPersianDigits(count.toString())} دارایی با موفقیت بازیابی شد.",
                                                                        Toast.LENGTH_LONG
                                                                    ).show()
                                                                    onDismiss()
                                                                }
                                                            }
                                                            .padding(vertical = 9.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = "تایید و بازیابی در کیف پول",
                                                            color = Color.White,
                                                            fontSize = 12.5.sp,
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

                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}
