package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import android.widget.Toast
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.example.data.preferences.SellerBankAccount
import com.example.data.preferences.SellerPosDevice
import com.example.data.preferences.SellerProfilePreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.security.BiometricSecurityManager
import com.example.ui.components.PersianFormatters
import com.example.ui.components.WalletPinDialog
import com.example.ui.components.WalletPinDialogMode
import com.example.ui.theme.LocalAppColors
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    isDarkTheme: Boolean,
    isGlassCardsEnabled: Boolean,
    isWalletBiometricEnabled: Boolean = false,
    selectedWallpaperPresetId: String,
    customWallpaperUri: String?,
    showMarketItemIllustrations: Boolean = false,
    sellerStoreName: String = "",
    sellerPhone: String = "",
    sellerAddress: String = "",
    sellerLogoPath: String? = null,
    isSellerProfileEnabled: Boolean = true,
    isSellerMode: Boolean = false,
    systemBottomInset: androidx.compose.ui.unit.Dp = 0.dp,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleGlassCards: (Boolean) -> Unit,
    onToggleMarketItemIllustrations: (Boolean) -> Unit = {},
    onToggleWalletBiometric: (Boolean) -> Unit = {},
    onToggleSellerMode: (Boolean) -> Unit = {},
    onSelectWallpaperPreset: (String) -> Unit,
    onSelectCustomWallpaper: (String?) -> Unit,
    onSaveSellerProfile: (storeName: String, phone: String, address: String, isEnabled: Boolean, showToast: Boolean) -> Unit = { _, _, _, _, _ -> },
    onPickSellerLogo: (Uri) -> Unit = {},
    onRemoveSellerLogo: () -> Unit = {},
    externalBarcodeManager: com.example.data.barcode.ExternalBarcodeManager? = null,
    onSensitivePinDialogVisibilityChanged: (Boolean) -> Unit = {},
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // تضمین فاصله ایمن از نوار پیمایش سیستم در اندروید ۱۶ (حداقل ۶۰ دی‌پی در صورت صفر بودن یا سیستم gesture)
    val effectiveNavBottom = if (systemBottomInset > 0.dp) systemBottomInset else 60.dp

    // بررسی دقیق ارتفاع صفحه کلید (IME)
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val isKeyboardOpen = imeBottom > 0.dp

    var selectedTab by remember { mutableIntStateOf(0) } // 0: ظاهر و امنیت, 1: مشخصات فروشگاه

    var showPinDialogMode by remember { mutableStateOf<WalletPinDialogMode?>(null) }
    var hasBackupPin by remember { mutableStateOf(BiometricSecurityManager.hasWalletBackupPin(context)) }
    val isPinDialogOpen = showPinDialogMode != null
    androidx.compose.runtime.DisposableEffect(isPinDialogOpen) {
        if (isPinDialogOpen) {
            onSensitivePinDialogVisibilityChanged(true)
        }
        onDispose {
            if (isPinDialogOpen) {
                onSensitivePinDialogVisibilityChanged(false)
            }
        }
    }

    // Store fields state
    var storeNameState by remember(sellerStoreName) { mutableStateOf(sellerStoreName) }
    var phoneState by remember(sellerPhone) { mutableStateOf(sellerPhone) }
    var addressState by remember(sellerAddress) { mutableStateOf(sellerAddress) }
    var isSellerEnabledState by remember(isSellerProfileEnabled) { mutableStateOf(isSellerProfileEnabled) }

    var effectiveLogoPath by remember(sellerLogoPath) { mutableStateOf(sellerLogoPath) }
    LaunchedEffect(sellerLogoPath) {
        val resolved = com.example.data.preferences.SellerProfilePreferences.resolveLogoFileAsync(context)
        effectiveLogoPath = resolved?.first?.absolutePath
    }

    // Photo picker launcher for custom background
    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri: Uri? ->
            if (uri != null) {
                try {
                    val flag = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    context.contentResolver.takePersistableUriPermission(uri, flag)
                } catch (_: Exception) { }
                onSelectCustomWallpaper(uri.toString())
            }
        }
    )

    // Photo picker launcher for seller logo
    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri: Uri? ->
            if (uri != null) {
                onPickSellerLogo(uri)
            }
        }
    )

    val handleDismissWithAutoSave = {
        onSaveSellerProfile(storeNameState, phoneState, addressState, isSellerEnabledState, false)
        onDismiss()
    }

    Dialog(
        onDismissRequest = {
            if (isKeyboardOpen) {
                focusManager.clearFocus()
                keyboardController?.hide()
            } else {
                handleDismissWithAutoSave()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        // مدیریت دکمه بازگشت (Back): در صورت باز بودن کیبورد، فقط کیبورد بسته می‌شود و باتم‌شیت بسته نخواهد شد
        BackHandler {
            if (isKeyboardOpen) {
                focusManager.clearFocus()
                keyboardController?.hide()
            } else {
                handleDismissWithAutoSave()
            }
        }

        // اتصال ایمن پنجره تنظیمات برای دریافت رویدادهای محیط تست بارکدخوان بدون ربودن Focus
        com.example.ui.components.ExternalBarcodeDialogWindowHook(enabled = true)

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (isKeyboardOpen) {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        } else {
                            handleDismissWithAutoSave()
                        }
                    }
                    .statusBarsPadding()
                    .imePadding(),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.90f)
                        .padding(bottom = effectiveNavBottom + 12.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            // جلوگیری از بسته‌شدن هنگام کلیک داخل پنجره
                        },
                    shape = RoundedCornerShape(24.dp),
                    color = colors.cardBackground,
                    tonalElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                    ) {
                        // Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.goldAccent.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (selectedTab == 0) Icons.Default.Palette else Icons.Default.Storefront,
                                        contentDescription = null,
                                        tint = colors.goldAccent,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "تنظیمات برنامه و فاکتور",
                                        color = colors.textPrimary,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (selectedTab == 0) "شخصی‌سازی تم، پس‌زمینه و امنیت" else "لوگو و اطلاعات فروشگاه برای سربرگ فاکتور",
                                        color = colors.textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            IconButton(
                                onClick = handleDismissWithAutoSave,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(colors.cardBorder.copy(alpha = 0.2f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "بستن",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Dedicated Tab Switcher
                        Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                            TabRow(
                                selectedTabIndex = selectedTab,
                                containerColor = colors.cardElevated,
                                contentColor = colors.primaryAccent,
                                indicator = { tabPositions ->
                                    TabRowDefaults.Indicator(
                                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                        color = colors.primaryAccent,
                                        height = 3.dp
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                            ) {
                                Tab(
                                    selected = selectedTab == 0,
                                    onClick = { selectedTab = 0 },
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Palette,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = if (selectedTab == 0) colors.primaryAccent else colors.textSecondary
                                            )
                                            Text(
                                                text = "ظاهر و امنیت",
                                                fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal,
                                                color = if (selectedTab == 0) colors.primaryAccent else colors.textSecondary,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                )
                                Tab(
                                    selected = selectedTab == 1,
                                    onClick = { selectedTab = 1 },
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Storefront,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = if (selectedTab == 1) colors.primaryAccent else colors.textSecondary
                                            )
                                            Text(
                                                text = "تنظیمات فروشگاه",
                                                fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal,
                                                color = if (selectedTab == 1) colors.primaryAccent else colors.textSecondary,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Scrollable Content
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (selectedTab == 0) {
                                // TAB 0: ظاهر، تم، پس‌زمینه و امنیت
                                AppearanceAndSecuritySection(
                                    isDarkTheme = isDarkTheme,
                                    isGlassCardsEnabled = isGlassCardsEnabled,
                                    showMarketItemIllustrations = showMarketItemIllustrations,
                                    isWalletBiometricEnabled = isWalletBiometricEnabled,
                                    selectedWallpaperPresetId = selectedWallpaperPresetId,
                                    customWallpaperUri = customWallpaperUri,
                                    hasBackupPin = hasBackupPin,
                                    onToggleDarkTheme = onToggleDarkTheme,
                                    onToggleGlassCards = onToggleGlassCards,
                                    onToggleMarketItemIllustrations = onToggleMarketItemIllustrations,
                                    onToggleWalletBiometric = onToggleWalletBiometric,
                                    onSelectWallpaperPreset = onSelectWallpaperPreset,
                                    onSelectCustomWallpaper = onSelectCustomWallpaper,
                                    onLaunchWallpaperPicker = {
                                        wallpaperPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onRequestPinDialog = { mode -> showPinDialogMode = mode },
                                    externalBarcodeManager = externalBarcodeManager
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Button(
                                    onClick = handleDismissWithAutoSave,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primaryAccent,
                                        contentColor = if (isDarkTheme) Color(0xFF022C22) else Color.White
                                    )
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Text(
                                            text = "تأیید و اعمال تنظیمات",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            } else {
                                // TAB 1: مشخصات فروشگاه برای فاکتور محاسبه طلا
                                SellerProfileTabSection(
                                    storeName = storeNameState,
                                    phone = phoneState,
                                    address = addressState,
                                    logoPath = effectiveLogoPath,
                                    isEnabled = isSellerEnabledState,
                                    isSellerMode = isSellerMode,
                                    systemBottomInset = effectiveNavBottom,
                                    onToggleSellerMode = onToggleSellerMode,
                                    onStoreNameChange = {
                                        storeNameState = it
                                        onSaveSellerProfile(it, phoneState, addressState, isSellerEnabledState, false)
                                    },
                                    onPhoneChange = {
                                        phoneState = it
                                        onSaveSellerProfile(storeNameState, it, addressState, isSellerEnabledState, false)
                                    },
                                    onAddressChange = {
                                        addressState = it
                                        onSaveSellerProfile(storeNameState, phoneState, it, isSellerEnabledState, false)
                                    },
                                    onEnabledToggle = {
                                        isSellerEnabledState = it
                                        onSaveSellerProfile(storeNameState, phoneState, addressState, it, false)
                                    },
                                    onPickLogoClick = {
                                        logoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onRemoveLogoClick = onRemoveSellerLogo,
                                    onSaveProfile = {
                                        onSaveSellerProfile(storeNameState, phoneState, addressState, isSellerEnabledState, true)
                                    }
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Button(
                                    onClick = {
                                        onSaveSellerProfile(storeNameState, phoneState, addressState, isSellerEnabledState, true)
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primaryAccent,
                                        contentColor = if (isDarkTheme) Color(0xFF022C22) else Color.White
                                    )
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Text(
                                            text = "ذخیره مشخصات فروشگاه و بستن",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(48.dp))
                        }
                    }
                }
            }
        }
    }

    val currentPinMode = showPinDialogMode
    if (currentPinMode != null) {
        WalletPinDialog(
            mode = currentPinMode,
            onSuccess = {
                hasBackupPin = BiometricSecurityManager.hasWalletBackupPin(context)
                if (currentPinMode == WalletPinDialogMode.VERIFY_TO_DISABLE) {
                    onToggleWalletBiometric(false)
                    android.widget.Toast.makeText(context, "قفل دارایی‌ها با موفقیت غیرفعال شد", android.widget.Toast.LENGTH_SHORT).show()
                } else if (currentPinMode == WalletPinDialogMode.SETUP) {
                    onToggleWalletBiometric(true)
                }
                showPinDialogMode = null
            },
            onBiometricRetry = {
                val activity = context as? FragmentActivity
                if (activity != null) {
                    showPinDialogMode = null
                    BiometricSecurityManager.authenticate(
                        activity = activity,
                        title = "تأیید هویت بیومتریک",
                        subtitle = "جهت انجام عملیات، اثر انگشت خود را تأیید کنید",
                        onSuccess = {
                            if (currentPinMode == WalletPinDialogMode.VERIFY_TO_DISABLE) {
                                onToggleWalletBiometric(false)
                                android.widget.Toast.makeText(context, "قفل دارایی‌ها غیرفعال شد", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        onError = { _, _ ->
                            showPinDialogMode = currentPinMode
                        }
                    )
                }
            },
            onDismiss = {
                showPinDialogMode = null
            }
        )
    }
}

/**
 * بخش مشخصات فروشنده و شخصی‌سازی سربرگ PDF محاسبه طلا
 */
@Composable
private fun SellerProfileTabSection(
    storeName: String,
    phone: String,
    address: String,
    logoPath: String?,
    isEnabled: Boolean,
    isSellerMode: Boolean = false,
    systemBottomInset: androidx.compose.ui.unit.Dp = 0.dp,
    onToggleSellerMode: (Boolean) -> Unit = {},
    onStoreNameChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onAddressChange: (String) -> Unit,
    onEnabledToggle: (Boolean) -> Unit,
    onPickLogoClick: () -> Unit,
    onRemoveLogoClick: () -> Unit,
    onSaveProfile: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Card 0: سوئیچ فعال‌سازی حالت فروشنده (Seller Mode Switch)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isSellerMode) colors.goldAccent.copy(alpha = 0.12f) else colors.cardElevated
            ),
            border = androidx.compose.foundation.BorderStroke(
                width = if (isSellerMode) 1.5.dp else 1.dp,
                color = if (isSellerMode) colors.goldAccent else colors.cardBorder
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSellerMode) colors.goldAccent.copy(alpha = 0.2f) else colors.cardBorder.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Storefront,
                            contentDescription = null,
                            tint = if (isSellerMode) colors.goldAccent else colors.textSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "فعال‌سازی حالت فروشگاه (طلافروشی)",
                            color = colors.textPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isSellerMode)
                                "حالت فروشگاه فعال است: تبدیل مظنه به طلای ۱۸، متعلقات و کسر سنگ، صدور فاکتور و مدیریت مشتریان"
                            else
                                "امکان محاسبه با مظنه مثقال، کسر سنگ و متعلقات، تخفیف، صدور فاکتور و ثبت مشتریان",
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Switch(
                    checked = isSellerMode,
                    onCheckedChange = onToggleSellerMode,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.goldAccent,
                        checkedTrackColor = colors.goldAccent.copy(alpha = 0.35f),
                        uncheckedThumbColor = colors.textSecondary,
                        uncheckedTrackColor = colors.cardBorder
                    )
                )
            }
        }

        // Info Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.goldAccent.copy(alpha = 0.1f))
                .border(1.dp, colors.goldAccent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = colors.goldAccent,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "سربرگ اختصاصی فاکتور محاسبه طلا",
                    color = colors.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "مشخصات و لوگوی زیر فقط در فایل PDF نتایج محاسبه قیمت نمایش داده می‌شود و جایگزین نشان برنامه می‌گردد.",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }

        // Card 1: انتخاب عکس نماد / لوگوی فروشنده
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Badge,
                        contentDescription = null,
                        tint = colors.goldAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "عکس نماد / لوگوی فروشگاه",
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Logo Image Preview Box
                    var verifiedLogoFile by remember(logoPath) { mutableStateOf<File?>(null) }
                    LaunchedEffect(logoPath) {
                        verifiedLogoFile = if (!logoPath.isNullOrBlank()) {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                File(logoPath).takeIf { it.isFile && it.length() > 0L }
                            }
                        } else null
                    }
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.inputBackground)
                            .border(1.5.dp, if (logoPath != null) colors.goldAccent else colors.cardBorder, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        val logoFile = verifiedLogoFile
                        if (logoFile != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(logoFile)
                                    .size(192, 192)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "لوگوی فروشگاه",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(26.dp)
                                )
                                Text(
                                    text = "بدون لوگو",
                                    color = colors.textSecondary,
                                    fontSize = 9.5.sp
                                )
                            }
                        }
                    }

                    // Logo Actions
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = onPickLogoClick,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.goldAccent,
                                contentColor = Color(0xFF1E1304)
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (logoPath != null) "تغییر تصویر لوگو" else "انتخاب لوگوی فروشگاه",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (logoPath != null) {
                            OutlinedButton(
                                onClick = onRemoveLogoClick,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = Color(0xFFEF4444)
                                ),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "حذف لوگوی فعلی",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Card 2: مشخصات فروشگاه (نام، تلفن، آدرس)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        Icon(
                            imageVector = Icons.Default.Store,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "مشخصات و آدرس فروشگاه",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Enable / Disable toggle
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isEnabled) "فعال" else "غیرفعال",
                            color = if (isEnabled) colors.primaryAccent else colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = onEnabledToggle,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = colors.primaryAccent,
                                uncheckedThumbColor = colors.textSecondary,
                                uncheckedTrackColor = colors.cardBorder
                            )
                        )
                    }
                }

                // نام فروشگاه
                OutlinedTextField(
                    value = storeName,
                    onValueChange = onStoreNameChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("نام فروشگاه یا گالری طلا و جواهر", fontSize = 12.sp) },
                    placeholder = { Text("مثال: طلا فروشی ایلیا", fontSize = 12.sp, color = colors.textSecondary.copy(alpha = 0.5f)) },
                    leadingIcon = {
                        Icon(Icons.Default.Storefront, contentDescription = null, tint = colors.goldAccent, modifier = Modifier.size(20.dp))
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.goldAccent,
                        unfocusedBorderColor = colors.cardBorder,
                        focusedContainerColor = colors.inputBackground,
                        unfocusedContainerColor = colors.inputBackground,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    textStyle = TextStyle(
                        fontSize = 13.5.sp,
                        textDirection = TextDirection.Rtl
                    ),
                    singleLine = true
                )

                // شماره تلفن
                OutlinedTextField(
                    value = phone,
                    onValueChange = onPhoneChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("شماره تلفن / همراه فروشگاه", fontSize = 12.sp) },
                    placeholder = { Text("مثال: ۰۲۱-۵۵۶۶۷۷۸۸ یا ۰۹۱۲۳۴۵۶۷۸۹", fontSize = 12.sp, color = colors.textSecondary.copy(alpha = 0.5f)) },
                    leadingIcon = {
                        Icon(Icons.Default.Phone, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(20.dp))
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primaryAccent,
                        unfocusedBorderColor = colors.cardBorder,
                        focusedContainerColor = colors.inputBackground,
                        unfocusedContainerColor = colors.inputBackground,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    textStyle = TextStyle(
                        fontSize = 13.5.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    singleLine = true
                )

                // آدرس
                OutlinedTextField(
                    value = address,
                    onValueChange = onAddressChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("آدرس دقیق فروشگاه / بازار", fontSize = 12.sp) },
                    placeholder = { Text("مثال: تهران، بازار بزرگ، پاساژ فروردین، پلاک ۱۲", fontSize = 12.sp, color = colors.textSecondary.copy(alpha = 0.5f)) },
                    leadingIcon = {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(20.dp))
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primaryAccent,
                        unfocusedBorderColor = colors.cardBorder,
                        focusedContainerColor = colors.inputBackground,
                        unfocusedContainerColor = colors.inputBackground,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    textStyle = TextStyle(
                        fontSize = 13.sp,
                        textDirection = TextDirection.Rtl
                    ),
                    minLines = 2,
                    maxLines = 3
                )
            }
        }

        // Card 2.5: مدیریت حساب‌ها، شبا، شماره کارت و کارتخوان‌های فروشگاه
        var bankAccounts by remember {
            mutableStateOf(SellerProfilePreferences.getBankAccounts(context))
        }
        var posDevices by remember {
            mutableStateOf(SellerProfilePreferences.getPosDevices(context))
        }
        var showStoreAccountsSheet by remember { mutableStateOf(false) }

        val accountCount = remember(bankAccounts) {
            bankAccounts.count { it.effectiveAccountNumber.isNotBlank() }
        }
        val shabaCount = remember(bankAccounts) {
            bankAccounts.count { it.effectiveShabaNumber.isNotBlank() }
        }
        val cardCount = remember(bankAccounts) {
            bankAccounts.count { it.effectiveCardNumber.isNotBlank() }
        }
        val posCount = posDevices.size

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.primaryAccent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalance,
                            contentDescription = null,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "حساب‌ها و کارتخوان‌های فروشگاه",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "شماره حساب، شبا، شماره کارت و دستگاه‌های کارتخوان فروشگاه را در لیست‌های جداگانه مدیریت کنید.",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                // خلاصه تعداد اقلام ثبت‌شده در ۴ دسته
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StoreSummaryStatPill(
                            label = "شماره حساب",
                            count = accountCount,
                            accent = colors.primaryAccent,
                            modifier = Modifier.weight(1f)
                        )
                        StoreSummaryStatPill(
                            label = "شماره شبا",
                            count = shabaCount,
                            accent = Color(0xFF0EA5E9),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StoreSummaryStatPill(
                            label = "شماره کارت",
                            count = cardCount,
                            accent = colors.goldAccent,
                            modifier = Modifier.weight(1f)
                        )
                        StoreSummaryStatPill(
                            label = "کارتخوان (POS)",
                            count = posCount,
                            accent = Color(0xFF10B981),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Button(
                    onClick = { showStoreAccountsSheet = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_store_accounts_sheet_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "مدیریت حساب‌های فروشگاه",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (showStoreAccountsSheet) {
            StoreAccountsManagementBottomSheet(
                systemBottomInset = systemBottomInset,
                onDismiss = {
                    bankAccounts = SellerProfilePreferences.getBankAccounts(context)
                    posDevices = SellerProfilePreferences.getPosDevices(context)
                    showStoreAccountsSheet = false
                },
                onDataChanged = {
                    bankAccounts = SellerProfilePreferences.getBankAccounts(context)
                    posDevices = SellerProfilePreferences.getPosDevices(context)
                }
            )
        }


        // Card 2.7: پریست‌های درصد تخفیف طلا (افزودن، ویرایش، حذف و بازنشانی)
        var discountPresets by remember {
            mutableStateOf(SellerProfilePreferences.getDiscountPresets(context))
        }
        var newPresetInput by remember { mutableStateOf("") }
        var isAddingPreset by remember { mutableStateOf(false) }
        var presetToEdit by remember { mutableStateOf<Double?>(null) }
        var editPresetInput by remember { mutableStateOf("") }
        var showResetConfirmDialog by remember { mutableStateOf(false) }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF3B82F6).copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Percent,
                                contentDescription = null,
                                tint = Color(0xFF3B82F6),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "پریست‌های درصد تخفیف",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "دکمه‌های انتخاب سریع تخفیف در صفحه محاسبه طلا",
                                color = colors.textSecondary,
                                fontSize = 10.5.sp
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        // دکمه بازنشانی به پیش‌فرض
                        IconButton(
                            onClick = { showResetConfirmDialog = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = "بازنشانی به پیش‌فرض",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // دکمه افزودن درصد جدید
                        TextButton(
                            onClick = { isAddingPreset = !isAddingPreset },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (isAddingPreset) Icons.Default.Close else Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = Color(0xFF3B82F6)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isAddingPreset) "بستن" else "افزودن درصد",
                                fontSize = 11.5.sp,
                                color = Color(0xFF3B82F6),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Text(
                    text = "با لمس هر گزینه می‌توانید درصد آن را ویرایش کنید، یا با آیکون سطل زباله آن را حذف نمایید.",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )

                // فرم افزودن درصد تخفیف جدید
                if (isAddingPreset) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.inputBackground)
                            .border(1.dp, Color(0xFF3B82F6).copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "افزودن درصد تخفیف جدید:",
                            color = colors.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )

                        OutlinedTextField(
                            value = newPresetInput,
                            onValueChange = { newPresetInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("مقدار درصد (مثال: 2.5 یا 3 یا 0.25)", fontSize = 11.5.sp) },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                            ),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF3B82F6),
                                unfocusedBorderColor = colors.cardBorder
                            )
                        )

                        Button(
                            onClick = {
                                val parsed = com.example.ui.components.PersianFormatters.parseAmount(newPresetInput)
                                if (parsed > 0.0 && parsed <= 100.0) {
                                    val success = SellerProfilePreferences.addDiscountPreset(context, parsed)
                                    if (success) {
                                        discountPresets = SellerProfilePreferences.getDiscountPresets(context)
                                        newPresetInput = ""
                                        isAddingPreset = false
                                        Toast.makeText(context, "درصد تخفیف با موفقیت اضافه شد", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "این درصد قبلاً ثبت شده است", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    Toast.makeText(context, "لطفاً عددی معتبر بین ۰.۰۱ تا ۱۰۰ وارد کنید", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6)),
                            shape = RoundedCornerShape(10.dp),
                            enabled = newPresetInput.isNotBlank()
                        ) {
                            Text("ثبت و ذخیره درصد تخفیف", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.5.sp)
                        }
                    }
                }

                // نمایش و مدیریت پریست‌های تخفیف
                if (discountPresets.isEmpty()) {
                    Text(
                        text = "هیچ درصد تخفیفی ثبت نشده است. با دکمه بالا یا بازنشانی، درصدها را اضافه کنید.",
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    // شبکه‌ای از چیپ‌های تعاملی
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        discountPresets.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { preset ->
                                    val label = when (preset) {
                                        0.25 -> "۰.۲۵٪"
                                        0.5 -> "۰.۵٪"
                                        0.75 -> "۰.۷۵٪"
                                        1.0 -> "۱٪"
                                        1.25 -> "۱.۲۵٪"
                                        1.5 -> "۱.۵٪"
                                        1.75 -> "۱.۷۵٪"
                                        2.0 -> "۲٪"
                                        else -> {
                                            val formatted = if (preset % 1.0 == 0.0) {
                                                preset.toInt().toString()
                                            } else {
                                                java.text.DecimalFormat("#.##").format(preset)
                                            }
                                            "${com.example.ui.components.PersianFormatters.toPersianDigits(formatted)}٪"
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.inputBackground)
                                            .border(1.dp, Color(0xFF3B82F6).copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                            .clickable {
                                                presetToEdit = preset
                                                editPresetInput = if (preset % 1.0 == 0.0) preset.toInt().toString() else preset.toString()
                                            }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Percent,
                                                contentDescription = null,
                                                tint = Color(0xFF3B82F6),
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = label,
                                                color = colors.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = {
                                                    presetToEdit = preset
                                                    editPresetInput = if (preset % 1.0 == 0.0) preset.toInt().toString() else preset.toString()
                                                },
                                                modifier = Modifier.size(26.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Edit,
                                                    contentDescription = "ویرایش",
                                                    tint = colors.primaryAccent,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    SellerProfilePreferences.removeDiscountPreset(context, preset)
                                                    discountPresets = SellerProfilePreferences.getDiscountPresets(context)
                                                    Toast.makeText(context, "درصد حذف شد", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.size(26.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "حذف",
                                                    tint = Color(0xFFEF4444).copy(alpha = 0.85f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (rowItems.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // پیش‌نمایش نواری شکل دقیقا همانطور که در صفحه اصلی دیده می‌شود
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "پیش‌نمایش نوار تخفیف در صفحه محاسبه:",
                        color = colors.textSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    com.example.ui.components.DiscountPresetPercentageRow(
                        currentDiscountAmount = "",
                        basePrice = 10_000_000.0,
                        onApplyDiscountAmount = {},
                        customPresets = discountPresets,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // دیالوگ ویرایش درصد تخفیف
        if (presetToEdit != null) {
            AlertDialog(
                onDismissRequest = { presetToEdit = null },
                title = {
                    Text(
                        text = "ویرایش درصد تخفیف",
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "مقدار جدید درصد تخفیف را وارد کنید:",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                        OutlinedTextField(
                            value = editPresetInput,
                            onValueChange = { editPresetInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                            ),
                            label = { Text("درصد تخفیف") },
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val parsed = com.example.ui.components.PersianFormatters.parseAmount(editPresetInput)
                            if (parsed > 0.0 && parsed <= 100.0) {
                                SellerProfilePreferences.updateDiscountPreset(context, presetToEdit!!, parsed)
                                discountPresets = SellerProfilePreferences.getDiscountPresets(context)
                                presetToEdit = null
                                Toast.makeText(context, "درصد تخفیف با موفقیت به‌روزرسانی شد", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "لطفاً عددی معتبر بین ۰.۰۱ تا ۱۰۰ وارد کنید", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6))
                    ) {
                        Text("ثبت تغییرات", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { presetToEdit = null }) {
                        Text("انصراف", color = colors.textSecondary)
                    }
                }
            )
        }

        // دیالوگ تایید بازنشانی
        if (showResetConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showResetConfirmDialog = false },
                title = {
                    Text(
                        text = "بازنشانی درصدهای تخفیف",
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                },
                text = {
                    Text(
                        text = "آیا مایلید تمام درصدها به حالت پیش‌فرض (۸ گزینه: ۰.۲۵٪ تا ۲٪) بازنشانی شوند؟",
                        color = colors.textSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            SellerProfilePreferences.resetDiscountPresets(context)
                            discountPresets = SellerProfilePreferences.getDiscountPresets(context)
                            showResetConfirmDialog = false
                            Toast.makeText(context, "درصدهای تخفیف به حالت پیش‌فرض بازنشانی شدند", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent)
                    ) {
                        Text("تأیید بازنشانی", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showResetConfirmDialog = false }) {
                        Text("انصراف", color = colors.textSecondary)
                    }
                }
            )
        }

        // Card 3: پیش‌نمایش زنده سربرگ فاکتور PDF
        var previewLogoFile by remember(logoPath) { mutableStateOf<File?>(null) }
        LaunchedEffect(logoPath) {
            previewLogoFile = if (!logoPath.isNullOrBlank()) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    File(logoPath).takeIf { it.isFile && it.length() > 0L }
                }
            } else null
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.goldAccent.copy(alpha = 0.4f))
        ) {
            val hasLogo = previewLogoFile != null

            Column(
                modifier = Modifier
                    .fillMaxWidth()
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = colors.goldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "پیش‌نمایش سربرگ فاکتور PDF",
                            color = colors.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // نشانگر وضعیت لوگوی فعال
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (hasLogo) Color(0xFF10B981).copy(alpha = 0.12f) else Color(0xFFD97706).copy(alpha = 0.12f))
                            .border(
                                0.8.dp,
                                if (hasLogo) Color(0xFF10B981).copy(alpha = 0.4f) else Color(0xFFD97706).copy(alpha = 0.4f),
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 7.dp, vertical = 2.5.dp)
                    ) {
                        Text(
                            text = if (hasLogo) "لوگوی اختصاصی فروشگاه فعال است" else "لوگوی استاندارد الماس فعال است",
                            fontSize = 9.5.sp,
                            color = if (hasLogo) Color(0xFF047857) else Color(0xFFB45309),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // شبیه‌ساز سربرگ فاکتور رسمی طلا و جواهر
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFFEFDFB))
                        .border(1.2.dp, Color(0xFFE2D9C8), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            // ستون راست: اطلاعات فروشگاه
                            Column(
                                modifier = Modifier.weight(1.1f),
                                horizontalAlignment = Alignment.Start,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (storeName.isNotBlank()) storeName else "طلا فروشی ایلیا",
                                    color = Color(0xFF92400E),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Box(
                                    modifier = Modifier
                                        .width(60.dp)
                                        .height(1.5.dp)
                                        .background(Color(0xFFC89B3C))
                                )
                                Text(
                                    text = if (address.isNotBlank()) address else "تهران، بازار بزرگ طلا و جواهر",
                                    color = Color(0xFF475569),
                                    fontSize = 8.5.sp,
                                    lineHeight = 12.sp,
                                    maxLines = 2
                                )
                                Text(
                                    text = if (phone.isNotBlank()) "تلفن: ${PersianFormatters.toPersianDigits(phone)}" else "تلفن: ۰۲۱-۵۵۶۲۰۰۰۰",
                                    color = Color(0xFF475569),
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            // ستون وسط: لوگوی فروشگاه (یا الماس در صورت عدم انتخاب) و عنوان رسمی فاکتور
                            Column(
                                modifier = Modifier.weight(1.2f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val resolvedPreviewLogo = previewLogoFile
                                if (resolvedPreviewLogo != null) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(resolvedPreviewLogo)
                                            .size(128, 128)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = "لوگوی فروشگاه",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.2.dp, Color(0xFFD97706), RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFFFEF3C7))
                                            .border(1.dp, Color(0xFFD97706), RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Diamond,
                                            contentDescription = "الماس",
                                            tint = Color(0xFFB45309),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "فاکتور فروش طلا و جواهر",
                                    color = Color(0xFF0F172A),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.fillMaxWidth(0.85f)
                                ) {
                                    Box(modifier = Modifier.weight(1f).height(1.dp).background(Color(0xFFC89B3C)))
                                    Icon(
                                        imageVector = Icons.Default.Diamond,
                                        contentDescription = null,
                                        tint = Color(0xFFC89B3C),
                                        modifier = Modifier.size(7.dp).padding(horizontal = 1.dp)
                                    )
                                    Box(modifier = Modifier.weight(1f).height(1.dp).background(Color(0xFFC89B3C)))
                                }

                                Text(
                                    text = "خرید و فروش طلا و جواهر",
                                    color = Color(0xFF64748B),
                                    fontSize = 7.5.sp
                                )
                            }

                            // ستون چپ: متادیتای فاکتور
                            Column(
                                modifier = Modifier.weight(0.9f),
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "شماره: ۱۴۰۵/۱۰۸",
                                    color = Color(0xFFDC2626),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "تاریخ: امروز",
                                    color = Color(0xFF334155),
                                    fontSize = 8.5.sp
                                )
                                Text(
                                    text = "خریدار: مشتری محترم",
                                    color = Color(0xFF334155),
                                    fontSize = 8.5.sp,
                                    maxLines = 1
                                )
                            }
                        }

                        // خط دکوراتیو افقی زیر سربرگ به رنگ طلایی استاندارد فاکتور
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(Color(0xFFC89B3C))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (hasLogo) "✔ لوگوی اختصاصی فروشگاه در سربرگ فاکتور درج خواهد شد" else "ℹ در صورت عدم انتخاب لوگو، نشان استاندارد الماس در سربرگ درج می‌شود",
                                fontSize = 8.sp,
                                color = if (hasLogo) Color(0xFF047857) else Color(0xFF64748B),
                                fontWeight = if (hasLogo) FontWeight.Bold else FontWeight.Normal
                            )
                            Text(
                                text = "طرح استاندارد فاکتور طلا",
                                fontSize = 8.sp,
                                color = Color(0xFF92400E),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * بخش تم، پس‌زمینه و امنیت بیومتریک
 */
@Composable
private fun AppearanceAndSecuritySection(
    isDarkTheme: Boolean,
    isGlassCardsEnabled: Boolean,
    showMarketItemIllustrations: Boolean,
    isWalletBiometricEnabled: Boolean,
    selectedWallpaperPresetId: String,
    customWallpaperUri: String?,
    hasBackupPin: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleGlassCards: (Boolean) -> Unit,
    onToggleMarketItemIllustrations: (Boolean) -> Unit,
    onToggleWalletBiometric: (Boolean) -> Unit,
    onSelectWallpaperPreset: (String) -> Unit,
    onSelectCustomWallpaper: (String?) -> Unit,
    onLaunchWallpaperPicker: () -> Unit,
    onRequestPinDialog: (WalletPinDialogMode) -> Unit,
    externalBarcodeManager: com.example.data.barcode.ExternalBarcodeManager? = null
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section 1: انتخاب حالت تم (Dark / Light)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ColorLens,
                        contentDescription = null,
                        tint = colors.primaryAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "حالت تم برنامه (روشن / تاریک)",
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Dark Theme Card
                    ThemeModeSelectionCard(
                        title = "تم دارک (تیره)",
                        subtitle = "آبسیدین و طلایی لوکس",
                        icon = Icons.Default.DarkMode,
                        isSelected = isDarkTheme,
                        onClick = { onToggleDarkTheme(true) },
                        previewColors = listOf(Color(0xFF091118), Color(0xFF0F1D28), Color(0xFFFBBF24)),
                        modifier = Modifier.weight(1f)
                    )

                    // Light Theme Card
                    ThemeModeSelectionCard(
                        title = "تم لایت (روشن)",
                        subtitle = "مرواریدی و طلایی براق",
                        icon = Icons.Default.LightMode,
                        isSelected = !isDarkTheme,
                        onClick = { onToggleDarkTheme(false) },
                        previewColors = listOf(Color(0xFFF8FAFC), Color(0xFFFFFFFF), Color(0xFFD97706)),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Section 2: فعال‌سازی کارت‌های شیشه‌ای مدرن (Glassmorphism)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = null,
                            tint = colors.goldAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "طراحی شیشه‌ای کارت‌ها (Glassmorphism)",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "ایجاد جلوه نیمه‌شفاف و شیشه‌ای مات روی کارت‌های برنامه",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    Switch(
                        checked = isGlassCardsEnabled,
                        onCheckedChange = { onToggleGlassCards(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = colors.primaryAccent,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.cardBorder
                        )
                    )
                }
            }
        }

        // Section 2.5: نمایش / مخفی کردن تصاویر نمادهای داشبورد بازار
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = null,
                            tint = colors.goldAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "عکس پس‌زمینه نمادهای بازار",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (showMarketItemIllustrations) "نمایش تصاویر گرافیکی داخل کارت‌های وضعیت بازار" else "تصاویر نمادها مخفی هستند (طراحی خلوت و مینیمال)",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    Switch(
                        checked = showMarketItemIllustrations,
                        onCheckedChange = { onToggleMarketItemIllustrations(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = colors.primaryAccent,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.cardBorder
                        )
                    )
                }
            }
        }

        // Section 3: انتخاب پس‌زمینه (والپیپر اختصاصی)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        Icon(
                            imageVector = Icons.Default.Wallpaper,
                            contentDescription = null,
                            tint = colors.goldAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "تصویر پس‌زمینه اختصاصی صفحه اصلی",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (customWallpaperUri != null || selectedWallpaperPresetId != "default") {
                        Text(
                            text = "پیش‌فرض",
                            color = colors.goldAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    onSelectCustomWallpaper(null)
                                    onSelectWallpaperPreset("default")
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                // Presets Horizontal Row
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    // Custom image picker item
                    item {
                        Column(
                            modifier = Modifier
                                .width(88.dp)
                                .clickable { onLaunchWallpaperPicker() },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(70.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.inputBackground)
                                    .border(
                                        width = if (selectedWallpaperPresetId == "custom_photo") 2.5.dp else 1.dp,
                                        color = if (selectedWallpaperPresetId == "custom_photo") colors.primaryAccent else colors.cardBorder,
                                        shape = RoundedCornerShape(12.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (customWallpaperUri != null) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(Uri.parse(customWallpaperUri))
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = "Custom photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(70.dp).clip(RoundedCornerShape(12.dp))
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.AddPhotoAlternate,
                                        contentDescription = "انتخاب از گالری",
                                        tint = colors.primaryAccent,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Text(
                                text = "از گالری...",
                                color = if (selectedWallpaperPresetId == "custom_photo") colors.primaryAccent else colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (selectedWallpaperPresetId == "custom_photo") FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // Built-in presets
                    items(WallpaperPreset.entries.toTypedArray()) { preset ->
                        WallpaperPresetItem(
                            preset = preset,
                            isSelected = selectedWallpaperPresetId == preset.id,
                            onClick = {
                                onSelectCustomWallpaper(null)
                                onSelectWallpaperPreset(preset.id)
                            }
                        )
                    }
                }
            }
        }

        // Section 4: امنیت و قفل بیومتریک کیف پول
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isWalletBiometricEnabled) colors.primaryAccent.copy(alpha = 0.18f)
                                    else colors.goldAccent.copy(alpha = 0.12f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = null,
                                tint = if (isWalletBiometricEnabled) colors.primaryAccent else colors.goldAccent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "قفل بیومتریک و رمز عبور (فاکتورها، مشتریان، دارایی‌ها)",
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "محافظت از صدور و مشاهده فاکتورها، دفترچه مشتریان و کیف پول با اثر انگشت یا رمز",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    val activity = context as? FragmentActivity
                    Switch(
                        checked = isWalletBiometricEnabled,
                        onCheckedChange = { enable ->
                            if (enable) {
                                if (!BiometricSecurityManager.hasWalletBackupPin(context)) {
                                    onRequestPinDialog(WalletPinDialogMode.SETUP)
                                } else {
                                    onToggleWalletBiometric(true)
                                    android.widget.Toast.makeText(context, "قفل امنیتی فاکتورها، مشتریان و دارایی‌ها فعال شد", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                if (activity != null) {
                                    val (canAuth, _) = BiometricSecurityManager.canAuthenticate(context)
                                    if (canAuth) {
                                        BiometricSecurityManager.authenticate(
                                            activity = activity,
                                            title = "غیرفعال‌سازی قفل امنیتی",
                                            subtitle = "جهت خاموش کردن قفل، اثر انگشت یا رمز را تأیید کنید",
                                            onSuccess = {
                                                onToggleWalletBiometric(false)
                                                android.widget.Toast.makeText(context, "قفل امنیتی غیرفعال شد", android.widget.Toast.LENGTH_SHORT).show()
                                            },
                                            onError = { _, _ ->
                                                if (BiometricSecurityManager.hasWalletBackupPin(context)) {
                                                    onRequestPinDialog(WalletPinDialogMode.VERIFY_TO_DISABLE)
                                                }
                                            },
                                            onFailed = {}
                                        )
                                    } else if (BiometricSecurityManager.hasWalletBackupPin(context)) {
                                        onRequestPinDialog(WalletPinDialogMode.VERIFY_TO_DISABLE)
                                    } else {
                                        onToggleWalletBiometric(false)
                                    }
                                } else {
                                    onToggleWalletBiometric(false)
                                }
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = colors.primaryAccent,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.cardBorder
                        )
                    )
                }

                // Backup PIN row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardBackground)
                        .border(1.dp, colors.cardBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            tint = colors.goldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "رمز عبور پشتیبان (PIN)",
                                color = colors.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (hasBackupPin) "رمز عددی تعریف شده و فعال است" else "تعریف رمز برای مواقع عدم شناسایی اثر انگشت",
                                color = if (hasBackupPin) colors.primaryAccent else colors.textSecondary,
                                fontSize = 10.5.sp
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onRequestPinDialog(
                                if (hasBackupPin) WalletPinDialogMode.CHANGE_PIN else WalletPinDialogMode.SETUP
                            )
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = colors.goldAccent
                        ),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.goldAccent.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = if (hasBackupPin) "تغییر رمز" else "تعیین رمز",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Lock Timeout Mode selection (مهلت زمانی قفل مجدد)
                if (isWalletBiometricEnabled) {
                    var lockTimeoutMode by remember { mutableStateOf(BiometricSecurityManager.getLockTimeoutMode(context)) }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardBackground)
                            .border(1.dp, colors.cardBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = colors.goldAccent,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "زمان قفل مجدد (درخواست دوباره اثر انگشت):",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val options = listOf(
                                Triple(1, "۵ دقیقه", "پیشنهادی"),
                                Triple(2, "تا بستن برنامه", "نشست فعال"),
                                Triple(0, "هر بار", "قفل آنی")
                            )

                            options.forEach { (mode, label, desc) ->
                                val isSelected = lockTimeoutMode == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (isSelected) colors.primaryAccent.copy(alpha = 0.18f)
                                            else colors.cardElevated
                                        )
                                        .border(
                                            1.dp,
                                            if (isSelected) colors.primaryAccent else colors.cardBorder,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            lockTimeoutMode = mode
                                            BiometricSecurityManager.setLockTimeoutMode(context, mode)
                                        }
                                        .padding(vertical = 6.dp, horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = label,
                                            color = if (isSelected) colors.primaryAccent else colors.textPrimary,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                        Text(
                                            text = desc,
                                            color = colors.textSecondary,
                                            fontSize = 9.5.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 5: بارکدخوان خارجی (Bluetooth / USB HID)
        if (externalBarcodeManager != null) {
            com.example.ui.components.ExternalBarcodeSettingsSection(
                manager = externalBarcodeManager
            )
        }
    }
}

@Composable
private fun ThemeModeSelectionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    previewColors: List<Color>,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) colors.primaryAccent else colors.cardBorder,
        label = "borderColor"
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) colors.primaryAccent.copy(alpha = 0.1f) else colors.inputBackground)
            .border(if (isSelected) 1.8.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected) colors.primaryAccent else colors.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = colors.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                previewColors.forEach { col ->
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(col)
                            .border(0.5.dp, Color.Gray.copy(alpha = 0.5f), CircleShape)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = 10.5.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun WallpaperPresetItem(
    preset: WallpaperPreset,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current

    val gradientBrush = when (preset) {
        WallpaperPreset.DEFAULT -> Brush.verticalGradient(
            listOf(Color(0xFF1E293B), Color(0xFF0F172A))
        )
        WallpaperPreset.LUMINOUS_CYAN_FLOW -> Brush.verticalGradient(
            listOf(Color(0xFFE8F3FA), Color(0xFFB8DAEE), Color(0xFF4C87AE))
        )
        WallpaperPreset.GOLDEN_SATIN_BOKEH -> Brush.verticalGradient(
            listOf(Color(0xFFE5B03B), Color(0xFFCE9627), Color(0xFFB57A18), Color(0xFF8C5408))
        )
        WallpaperPreset.RADIANT_GOLDEN_WAVES -> Brush.verticalGradient(
            listOf(Color(0xFF261E17), Color(0xFF91652C), Color(0xFFFBBF24), Color(0xFF140E0A))
        )
        WallpaperPreset.WHITE_GOLD_SILK -> Brush.verticalGradient(
            listOf(Color(0xFFFFFDF8), Color(0xFFF6EEDC), Color(0xFFFBBF24))
        )
        WallpaperPreset.DARK_GOLD_OBSIDIAN -> Brush.verticalGradient(
            listOf(Color(0xFF070D12), Color(0xFF192418), Color(0xFFD97706))
        )
        WallpaperPreset.ROYAL_AMBER_GOLD -> Brush.verticalGradient(
            listOf(Color(0xFF2B1F0A), Color(0xFF92400E), Color(0xFFF59E0B))
        )
        WallpaperPreset.PEARL_CHAMPAGNE -> Brush.verticalGradient(
            listOf(Color(0xFFFAF7F0), Color(0xFFEADBBE), Color(0xFFD4AF37))
        )
        WallpaperPreset.EMERALD_GOLD_AURA -> Brush.verticalGradient(
            listOf(Color(0xFF061816), Color(0xFF047857), Color(0xFFFBBF24))
        )
        else -> Brush.verticalGradient(listOf(Color.DarkGray, Color.Black))
    }

    Column(
        modifier = Modifier
            .width(88.dp)
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(70.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(gradientBrush)
                .border(
                    width = if (isSelected) 2.5.dp else 1.dp,
                    color = if (isSelected) colors.primaryAccent else colors.cardBorder,
                    shape = RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(colors.primaryAccent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Text(
            text = preset.title,
            color = if (isSelected) colors.primaryAccent else colors.textPrimary,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 2,
            lineHeight = 14.sp
        )
    }
}

@Composable
private fun StoreSummaryStatPill(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.inputBackground)
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.16f))
                .padding(horizontal = 7.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = PersianFormatters.toPersianDigits(count.toString()),
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

