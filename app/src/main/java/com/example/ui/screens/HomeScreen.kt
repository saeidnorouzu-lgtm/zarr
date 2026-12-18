package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.FactCheck
import com.example.ui.screens.ChequeManagementBottomSheet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.MutatePriority
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.content.Context
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.State
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.CancellationException
import com.example.data.model.CoinType
import com.example.data.model.MarketItem
import com.example.data.model.MarketSymbols
import com.example.data.model.NavigationTab
import com.example.data.model.PriceStatus
import com.example.data.model.SymbolCategory
import com.example.ui.components.AppHeader
import com.example.ui.components.AdvertiseTopPopup
import com.example.ui.components.openBazaarRatingPage
import com.example.ui.components.AppUpdateTopBanner
import com.example.ui.components.CaratDropdownSelector
import com.example.ui.components.CoinTypeDropdownSelector
import com.example.ui.components.ConfirmAddGoldToInvoiceDialog
import com.example.ui.components.GlowCalculateButton
import com.example.ui.components.LuxuryGoldAddToInvoiceButton
import com.example.ui.components.GoldInputField
import com.example.ui.components.GoldTypeDropdownSelector
import com.example.ui.components.IngotWeightSpinner
import com.example.ui.components.LandscapeRailActiveOverlay
import com.example.ui.components.LandscapeSideNavigationRail
import com.example.ui.components.LuxuryBottomNavBar
import com.example.ui.components.BarcodeScannerModal
import androidx.compose.material3.IconButton
import com.example.ui.components.MarketDashboardCard
import com.example.ui.components.PdfExportHelper
import com.example.ui.components.PersianFormatters
import com.example.ui.components.QuickActionCircle
import com.example.ui.components.ResultMetricBox
import com.example.ui.components.TabletLandscapeInvoiceItemsBox
import com.example.ui.components.ignoreIntrinsicHeight
import com.example.ui.theme.BadgeGreenBg
import com.example.ui.theme.BadgeGreenBorder
import com.example.ui.theme.BadgePinkBg
import com.example.data.security.BiometricSecurityManager
import com.example.data.util.SubscriptionManager
import androidx.compose.material.icons.filled.Lock
import com.example.ui.components.WalletPinDialog
import com.example.ui.components.WalletPinDialogMode
import com.example.ui.theme.BadgePinkBorder
import com.example.ui.theme.BadgePurpleBg
import com.example.ui.theme.BadgePurpleBorder
import com.example.ui.theme.BadgeTealBg
import com.example.ui.theme.BadgeTealBorder
import com.example.ui.theme.BadgeTealText
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.BgCardElevated
import com.example.ui.theme.BgDeepDark
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.forHomeDarkGlassLuxury
import com.example.ui.theme.frostedGlassCard
import com.example.ui.theme.glassBorderBrush
import com.example.ui.theme.glassCardBrush
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: GoldCalculatorViewModel,
    modifier: Modifier = Modifier
) {
    val homeChromeState by viewModel.homeChromeUiState.collectAsStateWithLifecycle()
    val sheetFlags by viewModel.homeSheetFlagsState.collectAsStateWithLifecycle()
    val activeAlertExpirations by viewModel.activeAlertExpirationsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val colors = LocalAppColors.current

    val activeAlertsCount = remember(activeAlertExpirations) {
        val now = System.currentTimeMillis()
        activeAlertExpirations.count { expiresAt -> expiresAt == 0L || now <= expiresAt }
    }

    var showWalletUnlockPinDialog by remember { mutableStateOf(false) }
    var isBiometricPromptInFlight by remember { mutableStateOf(false) }
    var wasStoppedInBackground by remember { mutableStateOf(false) }
    var isProtectedRelockPending by remember { mutableStateOf(false) }
    var showConfirmAddGoldDialog by remember { mutableStateOf(false) }
    var pendingChangeInvoiceMode by remember { mutableStateOf<com.example.ui.viewmodel.InvoiceMode?>(null) }
    var showChangeInvoiceModeConfirmDialog by remember { mutableStateOf(false) }
    var pendingUnlockAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingUnlockTitle by remember { mutableStateOf("تأیید هویت امنیتی") }
    var pendingUnlockSubtitle by remember { mutableStateOf("جهت دسترسی، اثر انگشت یا رمز دستگاه را تأیید کنید") }
    val homePdfExportController = com.example.data.util.rememberDocumentExportController()
    val launchHomeCalculationPdfExport: () -> Unit = remember(viewModel, context, homePdfExportController) {
        {
            val currentUi = viewModel.uiState.value
            val res = currentUi.result
            if (res == null) {
                Toast.makeText(context, "ابتدا محاسبه را انجام دهید", Toast.LENGTH_SHORT).show()
            } else {
                val capturedGoldType = currentUi.goldType
                val capturedPrice = PersianFormatters.parseToman(currentUi.goldPriceInput)
                val capturedWeight = PersianFormatters.parseAmount(currentUi.weightInput)
                val capturedCarat = currentUi.carat
                val capturedWage = PersianFormatters.parseAmount(currentUi.wagePercentInput)
                val capturedProfit = PersianFormatters.parseAmount(currentUi.profitPercentInput)
                val capturedTax = PersianFormatters.parseAmount(currentUi.taxPercentInput)
                homePdfExportController.launchFileExport(
                    key = "home_calc_pdf",
                    label = "در حال تولید PDF گزارش محاسبه...",
                    producer = { isCancelled ->
                        PdfExportHelper.buildSingleCalculationPdfFileAsync(
                            context = context,
                            goldType = capturedGoldType,
                            pricePerGram = capturedPrice,
                            weight = capturedWeight,
                            carat = capturedCarat,
                            wagePercent = capturedWage,
                            profitPercent = capturedProfit,
                            taxPercent = capturedTax,
                            result = res,
                            isCancelled = isCancelled
                        )
                    },
                    onReady = { pdfFile ->
                        PdfExportHelper.sharePdfFile(context, pdfFile, "فاکتور محاسبه قیمت طلا")
                    },
                    onError = {
                        com.example.data.util.showExportToast(context, "خطا در ایجاد فایل PDF", longDuration = true)
                    }
                )
            }
        }
    }

    val closeProtectedSheets: () -> Unit = remember(viewModel) {
        {
            viewModel.setWalletSheetOpen(false)
            viewModel.setSellerInvoicesSheetOpen(false)
            viewModel.setCustomersSheetOpen(false)
            viewModel.setIssueInvoiceSheetOpen(false)
            viewModel.setDirectGoldBalanceDialogOpen(false)
            viewModel.setDirectSalesReportDialogOpen(false)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collectLatest { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val performSecurityCheck: (title: String, subtitle: String, onUnlock: () -> Unit) -> Unit = remember(viewModel, context) {
        { title, subtitle, onUnlock ->
            val activity = context as? androidx.fragment.app.FragmentActivity
            if (viewModel.uiState.value.isWalletBiometricEnabled && activity != null) {
                // در صورتی که کاربر در مهلت زمانی تعیین شده احراز هویت کرده باشد، بدون درخواست مجدد باز می‌شود
                if (BiometricSecurityManager.isSessionUnlocked(context)) {
                    isProtectedRelockPending = false
                    onUnlock()
                } else {
                    pendingUnlockAction = {
                        BiometricSecurityManager.recordUnlockSuccess(context)
                        isProtectedRelockPending = false
                        onUnlock()
                    }
                    pendingUnlockTitle = title
                    pendingUnlockSubtitle = subtitle
                    val (canAuth, _) = BiometricSecurityManager.canAuthenticate(context)
                    if (canAuth) {
                        isBiometricPromptInFlight = true
                        BiometricSecurityManager.authenticate(
                            activity = activity,
                            title = title,
                            subtitle = subtitle,
                            onSuccess = {
                                isBiometricPromptInFlight = false
                                BiometricSecurityManager.recordUnlockSuccess(context)
                                isProtectedRelockPending = false
                                onUnlock()
                                pendingUnlockAction = null
                            },
                            onError = { _, _ ->
                                isBiometricPromptInFlight = false
                                if (BiometricSecurityManager.hasWalletBackupPin(context)) {
                                    showWalletUnlockPinDialog = true
                                } else {
                                    pendingUnlockAction = null
                                    if (isProtectedRelockPending) {
                                        closeProtectedSheets()
                                        isProtectedRelockPending = false
                                    }
                                }
                            },
                            onFailed = {
                                if (BiometricSecurityManager.hasWalletBackupPin(context) && !showWalletUnlockPinDialog) {
                                    isBiometricPromptInFlight = false
                                    showWalletUnlockPinDialog = true
                                }
                            }
                        )
                    } else if (BiometricSecurityManager.hasWalletBackupPin(context)) {
                        showWalletUnlockPinDialog = true
                    } else {
                        BiometricSecurityManager.recordUnlockSuccess(context)
                        isProtectedRelockPending = false
                        onUnlock()
                        pendingUnlockAction = null
                    }
                }
            } else {
                isProtectedRelockPending = false
                onUnlock()
            }
        }
    }

    val onRequestChangeInvoiceMode = remember(viewModel) {
        { targetMode: com.example.ui.viewmodel.InvoiceMode ->
            val currentUi = viewModel.uiState.value
            if (currentUi.invoiceGoldItems.isNotEmpty() && currentUi.invoiceMode != targetMode) {
                pendingChangeInvoiceMode = targetMode
                showChangeInvoiceModeConfirmDialog = true
            } else {
                viewModel.setInvoiceMode(targetMode)
            }
        }
    }

    val onAddGoldToInvoiceClick = remember(viewModel, context) {
        {
            val currentUi = viewModel.uiState.value
            val isStdCoin = currentUi.goldType == com.example.data.model.GoldType.COIN &&
                currentUi.selectedCoinType != CoinType.PARSIAN
            val isIngotType = currentUi.goldType == com.example.data.model.GoldType.GOLD_INGOT
            val weight = PersianFormatters.parseAmount(currentUi.weightInput)
            val saleCountVal = PersianFormatters.normalizeToEnglishDigits(currentUi.quantityInput)
                .filter { it.isDigit() }.toIntOrNull() ?: 0
            if (currentUi.invoiceItemTitleInput.isBlank()) {
                Toast.makeText(context, "لطفاً ابتدا شرح طلا را وارد فرمایید", Toast.LENGTH_SHORT).show()
            } else if (((!isStdCoin && weight <= 0.0) || ((isStdCoin || isIngotType) && saleCountVal <= 0)) || currentUi.result == null) {
                Toast.makeText(context, "لطفاً ابتدا وزن یا تعداد طلا را وارد و محاسبه فرمایید", Toast.LENGTH_SHORT).show()
            } else {
                showConfirmAddGoldDialog = true
            }
        }
    }

    val onViewInvoiceClick = remember(viewModel, context, performSecurityCheck) {
        {
            if (SubscriptionManager.isSubscriptionExpired()) {
                Toast.makeText(context, SubscriptionManager.EXPIRED_MESSAGE, Toast.LENGTH_LONG).show()
            } else {
                performSecurityCheck(
                    "تأیید هویت مشاهده فاکتور",
                    "جهت مشاهده فاکتور طلا، اثر انگشت یا رمز را تأیید کنید"
                ) {
                    viewModel.setIssueInvoiceSheetOpen(true)
                }
            }
        }
    }

    val onIssueInvoiceClick = remember(viewModel, context, performSecurityCheck) {
        {
            if (SubscriptionManager.isSubscriptionExpired()) {
                Toast.makeText(context, SubscriptionManager.EXPIRED_MESSAGE, Toast.LENGTH_LONG).show()
            } else {
                performSecurityCheck(
                    "تأیید هویت صدور فاکتور",
                    "جهت صدور فاکتور طلا، اثر انگشت یا رمز را تأیید کنید"
                ) {
                    viewModel.setIssueInvoiceSheetOpen(true)
                }
            }
        }
    }

    LaunchedEffect(homeChromeState.pendingProtectedWalletOpen) {
        if (homeChromeState.pendingProtectedWalletOpen) {
            viewModel.clearPendingProtectedWalletOpen()
            performSecurityCheck(
                "تأیید هویت کیف پول و دارایی‌ها",
                "جهت مشاهده دارایی‌ها و کیف پول، اثر انگشت یا رمز را تأیید کنید"
            ) {
                viewModel.setWalletSheetOpen(true)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val currentHasProtectedOpen by rememberUpdatedState(
        sheetFlags.isWalletOpen ||
            sheetFlags.isSellerInvoicesSheetOpen ||
            sheetFlags.isCustomersSheetOpen ||
            sheetFlags.isIssueInvoiceSheetOpen ||
            sheetFlags.isDirectGoldBalanceDialogOpen ||
            sheetFlags.isDirectSalesReportDialogOpen
    )
    val currentBiometricEnabled by rememberUpdatedState(homeChromeState.isWalletBiometricEnabled)
    val currentIsAuthInFlight by rememberUpdatedState(isBiometricPromptInFlight || showWalletUnlockPinDialog)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val activity = context as? android.app.Activity
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (activity?.isChangingConfigurations != true && !currentIsAuthInFlight) {
                        wasStoppedInBackground = true
                        if (currentBiometricEnabled &&
                            currentHasProtectedOpen &&
                            BiometricSecurityManager.getLockTimeoutMode(context) == 0
                        ) {
                            isProtectedRelockPending = true
                        }
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (wasStoppedInBackground) {
                        wasStoppedInBackground = false
                        if (currentBiometricEnabled &&
                            currentHasProtectedOpen &&
                            !BiometricSecurityManager.isSessionUnlocked(context)
                        ) {
                            isProtectedRelockPending = true
                            performSecurityCheck(
                                "تأیید هویت امنیتی",
                                "جهت ادامه دسترسی پس از بازگشت به برنامه، اثر انگشت یا رمز را تأیید کنید"
                            ) {
                                isProtectedRelockPending = false
                            }
                        } else if (!currentBiometricEnabled || BiometricSecurityManager.isSessionUnlocked(context)) {
                            isProtectedRelockPending = false
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // هماهنگ‌سازی سبک و بدون Collector اضافی برای مسیریابی بارکدخوان خارجی HID
    val isHomeSensitiveOverlayActive = showWalletUnlockPinDialog || isProtectedRelockPending || isBiometricPromptInFlight
    val isHomeBlockingDialogActive = showConfirmAddGoldDialog ||
        showChangeInvoiceModeConfirmDialog ||
        isHomeSensitiveOverlayActive

    DisposableEffect(viewModel, isHomeSensitiveOverlayActive) {
        if (isHomeSensitiveOverlayActive) {
            viewModel.onSensitiveContextVisibilityChanged(true)
        }
        onDispose {
            if (isHomeSensitiveOverlayActive) {
                viewModel.onSensitiveContextVisibilityChanged(false)
            }
        }
    }

    LaunchedEffect(
        viewModel,
        sheetFlags.isAnySheetOpen,
        sheetFlags.isInventorySheetOpen,
        sheetFlags.isChatSheetOpen,
        sheetFlags.isProfileOpen,
        sheetFlags.isScannerOpen,
        homeChromeState.isSellerMode,
        homeChromeState.invoiceMode,
        homeChromeState.showWelcomeDialog,
        homeChromeState.outOfStockAlertMessage != null,
        homeChromeState.showDuplicateAssetConfirmDialog,
        isHomeBlockingDialogActive
    ) {
        viewModel.updateHomeLocalBarcodeBlocking(isHomeBlockingDialogActive)
    }

    // Wrap entire layout in RTL LayoutDirection for genuine Persian application feel
    val existingBarcodeManager = com.example.ui.components.LocalExternalBarcodeManager.current
    val resolvedBarcodeManager = existingBarcodeManager ?: viewModel.externalBarcodeManager
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        com.example.ui.components.LocalExternalBarcodeManager provides resolvedBarcodeManager
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            HomeScreenBackgroundContainer(viewModel = viewModel)

            val mainScreenColors = remember(colors) {
                if (colors.isDark && colors.isGlass) colors.forHomeDarkGlassLuxury() else colors
            }

            val configuration = androidx.compose.ui.platform.LocalConfiguration.current
            LaunchedEffect(configuration.orientation) {
                viewModel.onExternalBarcodeOrientationChanged(configuration.orientation)
            }
            val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            val isLandscapeTablet = isLandscape && configuration.screenWidthDp >= 600
            val isStrictTabletLandscape = isLandscape && configuration.smallestScreenWidthDp >= 600
            val isTabletPortrait = !isLandscape && configuration.smallestScreenWidthDp >= 600

            val onTabSelectedLambda = remember(viewModel, context, performSecurityCheck) {
                { tab: NavigationTab ->
                    viewModel.onTabSelected(tab)
                    when (tab) {
                        NavigationTab.SETTINGS -> viewModel.setSettingsSheetOpen(true)
                        NavigationTab.MARKET -> viewModel.setMarketStatusSheetOpen(true)
                        NavigationTab.WALLET -> {
                            performSecurityCheck(
                                "تأیید هویت کیف پول و دارایی‌ها",
                                "جهت مشاهده دارایی‌ها و کیف پول، اثر انگشت یا رمز را تأیید کنید"
                            ) {
                                viewModel.setWalletSheetOpen(true)
                            }
                        }
                        NavigationTab.INVOICES -> {
                            if (SubscriptionManager.isSubscriptionExpired()) {
                                Toast.makeText(context, SubscriptionManager.EXPIRED_MESSAGE, Toast.LENGTH_LONG).show()
                            } else {
                                performSecurityCheck(
                                    "تأیید هویت مدیریت فاکتورها",
                                    "جهت مشاهده و مدیریت فاکتورهای فروش طلا، اثر انگشت یا رمز را تأیید کنید"
                                ) {
                                    viewModel.setSellerInvoicesSheetOpen(true)
                                }
                            }
                        }
                        NavigationTab.CUSTOMERS -> {
                            performSecurityCheck(
                                "تأیید هویت دفترچه مشتریان",
                                "جهت مشاهده مشخصات و حساب مشتریان، اثر انگشت یا رمز را تأیید کنید"
                            ) {
                                viewModel.setCustomersSheetOpen(true)
                            }
                        }
                        NavigationTab.INVENTORY -> {
                            viewModel.setInventorySheetOpen(true)
                        }
                        else -> {}
                    }
                }
            }

            val onOpenProtectedWallet = remember(viewModel, performSecurityCheck) {
                {
                    performSecurityCheck(
                        "تأیید هویت کیف پول و دارایی‌ها",
                        "جهت مشاهده دارایی‌ها و کیف پول، اثر انگشت یا رمز را تأیید کنید"
                    ) {
                        viewModel.setWalletSheetOpen(true)
                    }
                }
            }

            val onOpenDirectGoldBalance = remember(viewModel, context, performSecurityCheck) {
                {
                    if (SubscriptionManager.isSubscriptionExpired()) {
                        Toast.makeText(context, SubscriptionManager.EXPIRED_MESSAGE, Toast.LENGTH_LONG).show()
                    } else {
                        performSecurityCheck(
                            "تأیید هویت ترازنامه و سود و زیان",
                            "جهت مشاهده ترازنامه طلا و صورت سود و زیان، اثر انگشت یا رمز را تأیید کنید"
                        ) {
                            viewModel.setDirectGoldBalanceDialogOpen(true)
                        }
                    }
                }
            }

            val onOpenDirectSalesReport = remember(viewModel, context, performSecurityCheck) {
                {
                    if (SubscriptionManager.isSubscriptionExpired()) {
                        Toast.makeText(context, SubscriptionManager.EXPIRED_MESSAGE, Toast.LENGTH_LONG).show()
                    } else {
                        performSecurityCheck(
                            "تأیید هویت آمار فروش",
                            "جهت مشاهده گزارش و آمار فروش، اثر انگشت یا رمز را تأیید کنید"
                        ) {
                            viewModel.setDirectSalesReportDialogOpen(true)
                        }
                    }
                }
            }

            val activeLandscapeOverlay = when {
                sheetFlags.isDirectGoldBalanceDialogOpen -> LandscapeRailActiveOverlay.GOLD_BALANCE
                sheetFlags.isDirectSalesReportDialogOpen -> LandscapeRailActiveOverlay.SALES_REPORT
                sheetFlags.isChequeManagementOpen -> LandscapeRailActiveOverlay.CHEQUES
                sheetFlags.isNewsSheetOpen -> LandscapeRailActiveOverlay.NEWS
                sheetFlags.isHelpGuideOpen -> LandscapeRailActiveOverlay.HELP_GUIDE
                else -> null
            }

            CompositionLocalProvider(LocalAppColors provides mainScreenColors) {
            Scaffold(
                modifier = modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    },
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!isLandscape) {
                        LuxuryBottomNavBar(
                            selectedTab = homeChromeState.selectedTab,
                            isSellerMode = homeChromeState.isSellerMode,
                            onTabSelected = onTabSelectedLambda
                        )
                    }
                },
                containerColor = Color.Transparent
            ) { innerPadding ->
            val mainScrollState = rememberScrollState()
            val isMainScrollingState = remember(mainScrollState) {
                derivedStateOf { mainScrollState.isScrollInProgress }
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // در حالت Landscape (تبلت و گوشی افقی): منوی عمودی سمت راست (Start در RTL) شامل لوگو زرنگر و منوی همبرگری
                if (isLandscape) {
                    LandscapeSideNavigationRail(
                        selectedTab = homeChromeState.selectedTab,
                        isSellerMode = homeChromeState.isSellerMode,
                        activeOverlay = activeLandscapeOverlay,
                        onTabSelected = onTabSelectedLambda,
                        onOpenCheques = { viewModel.setChequeManagementSheetOpen(true) },
                        onOpenGoldBalance = onOpenDirectGoldBalance,
                        onOpenSalesReport = onOpenDirectSalesReport,
                        onNewsClick = { viewModel.setNewsSheetOpen(true) },
                        onEconomicCalendarClick = { viewModel.setEconomicCalendarSheetOpen(true) },
                        onLearningIdeasClick = { viewModel.setLearningIdeasOpen(true) },
                        onNotificationClick = { viewModel.setAlertsSheetOpen(true) },
                        onChatClick = { viewModel.setChatSheetOpen(true) },
                        onAvatarClick = { viewModel.setProfileSheetOpen(true) },
                        onMenuClick = { viewModel.setSettingsSheetOpen(true) },
                        onOpenProfile = { viewModel.setProfileSheetOpen(true) },
                        onOpenAlerts = { viewModel.setAlertsSheetOpen(true) },
                        onOpenMarketStatus = { viewModel.setMarketStatusSheetOpen(true) },
                        onOpenSettings = { viewModel.setSettingsSheetOpen(true) },
                        onOpenBankCalc = { viewModel.setBankCalculatorSheetOpen(true) },
                        onOpenWallet = onOpenProtectedWallet,
                        onOpenHelpGuide = { viewModel.setHelpGuideOpen(true) },
                        onOpenContactUs = { viewModel.setContactUsOpen(true) },
                        onOpenRating = {
                            openBazaarRatingPage(context)
                            viewModel.confirmRateInBazaar()
                        }
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(mainScrollState)
                ) {
                    // Top Header Section
                    val renderAppHeader: @Composable (
                        showLeadingBranding: Boolean,
                        leadingLandscapeContent: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)?,
                        onTrailingActionsWidthChanged: ((Int) -> Unit)?
                    ) -> Unit = { showBranding, leadingContent, onTrailingMeasured ->
                        AppHeader(
                            activeAlertsCount = activeAlertsCount,
                            showLeadingBranding = showBranding,
                            leadingLandscapeContent = leadingContent,
                            onTrailingActionsWidthChanged = onTrailingMeasured,
                            onNewsClick = {
                                viewModel.setNewsSheetOpen(true)
                            },
                            onEconomicCalendarClick = {
                                viewModel.setEconomicCalendarSheetOpen(true)
                            },
                            onLearningIdeasClick = {
                                viewModel.setLearningIdeasOpen(true)
                            },
                            onNotificationClick = {
                                viewModel.setAlertsSheetOpen(true)
                            },
                            onChatClick = {
                                viewModel.setChatSheetOpen(true)
                            },
                            onAvatarClick = {
                                viewModel.setProfileSheetOpen(true)
                            },
                            onMenuClick = {
                                viewModel.setSettingsSheetOpen(true)
                            },
                            onOpenProfile = { viewModel.setProfileSheetOpen(true) },
                            onOpenAlerts = { viewModel.setAlertsSheetOpen(true) },
                            onOpenMarketStatus = { viewModel.setMarketStatusSheetOpen(true) },
                            onOpenSettings = { viewModel.setSettingsSheetOpen(true) },
                            onOpenBankCalc = { viewModel.setBankCalculatorSheetOpen(true) },
                            onOpenWallet = onOpenProtectedWallet,
                            onOpenHelpGuide = { viewModel.setHelpGuideOpen(true) },
                            onOpenContactUs = { viewModel.setContactUsOpen(true) },
                            onOpenRating = {
                                openBazaarRatingPage(context)
                                viewModel.confirmRateInBazaar()
                            }
                        )
                    }

                    if (isLandscape) {
                        com.example.ui.components.LandscapeAppHeaderWithDailySummary(
                            viewModel = viewModel,
                            isCollectionActive = !sheetFlags.isAnySheetOpen,
                            header = { inlineSummaryContent, onTrailingMeasured ->
                                renderAppHeader(false, inlineSummaryContent, onTrailingMeasured)
                            }
                        )
                    } else {
                        renderAppHeader(true, null, null)
                    }

                    // پاپ‌آپ تبلیغات آنلاین از بالای صفحه
                    AdvertiseTopPopup(
                        advertise = homeChromeState.activeAdvertise,
                        visible = homeChromeState.isAdvertiseVisible,
                        onDismiss = { viewModel.dismissAdvertise() }
                    )

                    // بنر اعلان نسخه جدید در بالای صفحه
                    AppUpdateTopBanner(
                        visible = homeChromeState.isUpdateAvailable,
                        versionText = homeChromeState.remoteVersionText,
                        updateUrl = homeChromeState.updateUrl,
                        onDismiss = { viewModel.dismissUpdateDialog() }
                    )

                    if (homePdfExportController.isExporting) {
                        com.example.data.util.DocumentExportProgressBanner(
                            controller = homePdfExportController,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    val onViewDetailsClick = remember(viewModel) { { viewModel.setDetailsSheetOpen(true) } }
                    val onAddToWalletClick = remember(viewModel) { { viewModel.saveCurrentCalculationToHistory() } }

                    if (isLandscapeTablet) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(modifier = Modifier.weight(1.34f).fillMaxHeight()) {
                                CalculationInputCardSection(
                                    viewModel = viewModel,
                                    isScrollingState = isMainScrollingState,
                                    onRequestChangeInvoiceMode = onRequestChangeInvoiceMode,
                                    onAddGoldToInvoiceClick = onAddGoldToInvoiceClick,
                                    isLandscapeTablet = true,
                                    modifier = Modifier.fillMaxHeight()
                                )
                            }

                            Box(modifier = Modifier.weight(0.66f).fillMaxHeight()) {
                                CalculationResultsCardSection(
                                    viewModel = viewModel,
                                    onViewDetailsClick = onViewDetailsClick,
                                    onAddToWalletClick = onAddToWalletClick,
                                    onAddGoldItemClick = onAddGoldToInvoiceClick,
                                    onViewInvoiceClick = onViewInvoiceClick,
                                    onExportPdfClick = launchHomeCalculationPdfExport,
                                    onIssueInvoiceClick = onIssueInvoiceClick,
                                    isLandscapeTablet = true,
                                    showTabletLandscapeInvoiceItems = isStrictTabletLandscape,
                                    modifier = Modifier.fillMaxHeight()
                                )
                            }
                        }
                    } else {
                        // Card 1: اطلاعات محاسبه (Calculation Info Card)
                        CalculationInputCardSection(
                            viewModel = viewModel,
                            isScrollingState = isMainScrollingState,
                            onRequestChangeInvoiceMode = onRequestChangeInvoiceMode,
                            onAddGoldToInvoiceClick = onAddGoldToInvoiceClick,
                            isTabletPortrait = isTabletPortrait
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Card 2: نتایج محاسبه (Calculation Results Card)
                        CalculationResultsCardSection(
                            viewModel = viewModel,
                            onViewDetailsClick = onViewDetailsClick,
                            onAddToWalletClick = onAddToWalletClick,
                            onAddGoldItemClick = onAddGoldToInvoiceClick,
                            onViewInvoiceClick = onViewInvoiceClick,
                            onExportPdfClick = launchHomeCalculationPdfExport,
                            onIssueInvoiceClick = onIssueInvoiceClick
                        )
                    }

                    Spacer(modifier = Modifier.height(26.dp))

                    // Card 3: داشبورد بازار (Market Dashboard Section)
                    MarketDashboardSection(
                        viewModel = viewModel,
                        activeAlertCount = activeAlertsCount,
                        isPaused = homeChromeState.showWelcomeDialog,
                        isScrollingState = isMainScrollingState,
                        isLandscape = isLandscape
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Quick Action Center (5 circular luxury buttons)
                    QuickActionCenterSection(
                        onChequeManagementClick = { viewModel.setChequeManagementSheetOpen(true) },
                        onYieldCalculatorClick = { viewModel.setYieldCalculatorSheetOpen(true) },
                        onBankCalculatorClick = { viewModel.setBankCalculatorSheetOpen(true) },
                        onPredictionClick = { viewModel.setPredictionSheetOpen(true) },
                        onCurrencyConvertClick = { viewModel.setCurrencyConvertSheetOpen(true) }
                    )

                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }
        }
        }

        // Dedicated window-attached background worker for stable 60s+ execution of calendar JS scripts
        com.example.ui.components.EconomicCalendarBackgroundWorker()

        // Bottom Sheets
        if (sheetFlags.isAlertsSheetOpen) {
            val priceAlertsList by viewModel.priceAlertsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
            val marketState by viewModel.marketDashboardUiState.collectAsStateWithLifecycle()
            PriceAlertBottomSheet(
                alertsList = priceAlertsList,
                marketItems = marketState.marketItems,
                preSelectedSymbolKey = sheetFlags.preSelectedAlertSymbolKey,
                onDismiss = {
                    viewModel.setAlertsSheetOpen(false)
                    viewModel.onMarketSearchQueryChanged("")
                },
                onAddAlert = { symKey, symTitle, targetPrice, cond, valHours, note ->
                    viewModel.addPriceAlert(symKey, symTitle, targetPrice, cond, valHours, note)
                },
                onToggleAlert = { id, enabled ->
                    viewModel.togglePriceAlert(id, enabled)
                },
                onDeleteAlert = { alert ->
                    viewModel.deletePriceAlert(alert)
                }
            )
        }

        if (sheetFlags.isDetailsSheetOpen) {
            val calcInput by viewModel.calcInputUiState.collectAsStateWithLifecycle()
            CalculationDetailsBottomSheet(
                goldType = calcInput.goldType,
                goldPriceStr = calcInput.goldPriceInput,
                weightStr = calcInput.weightInput,
                wagePercentStr = calcInput.wagePercentInput,
                profitPercentStr = calcInput.profitPercentInput,
                taxPercentStr = calcInput.taxPercentInput,
                result = calcInput.result,
                onDismiss = { viewModel.setDetailsSheetOpen(false) },
                onExportPdf = launchHomeCalculationPdfExport,
                onSaveToHistory = { viewModel.saveCurrentCalculationToHistory() },
                isSellerMode = calcInput.isSellerMode,
                systemBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            )
        }

        if (sheetFlags.isWalletOpen) {
            val historyList by viewModel.historyFlow.collectAsStateWithLifecycle(initialValue = emptyList())
            val marketState by viewModel.marketDashboardUiState.collectAsStateWithLifecycle()
            val calcInput by viewModel.calcInputUiState.collectAsStateWithLifecycle()
            val live18kPrice = marketState.marketItems.find { it.id == "gold_18k" || it.id == "gold18" }?.price
                ?.let { com.example.data.util.MoneyMath.tomanFromDoubleOrZero(it) }
                ?: PersianFormatters.parseToman(calcInput.goldPriceInput)
            WalletBottomSheet(
                historyList = historyList,
                marketItems = marketState.marketItems,
                currentLive18kPrice = live18kPrice,
                viewModel = viewModel,
                onAddManualAsset = { entity -> viewModel.insertManualAsset(entity) },
                onDeleteItem = { item -> viewModel.deleteHistoryItem(item) },
                onDismiss = { viewModel.setWalletSheetOpen(false) }
            )
        }

        if (sheetFlags.isHistoryOpen) {
            val historyList by viewModel.historyFlow.collectAsStateWithLifecycle(initialValue = emptyList())
            HistoryBottomSheet(
                historyList = historyList,
                onDismiss = { viewModel.setHistorySheetOpen(false) },
                onSelectItem = { item -> viewModel.loadHistoryItem(item) },
                onDeleteItem = { item -> viewModel.deleteHistoryItem(item) }
            )
        }

        if (sheetFlags.isMarketStatusOpen) {
            val marketState by viewModel.marketDashboardUiState.collectAsStateWithLifecycle()
            val calcInput by viewModel.calcInputUiState.collectAsStateWithLifecycle()
            MarketStatusBottomSheet(
                marketItems = marketState.marketItems,
                currentLive18kPrice = PersianFormatters.parseAmount(calcInput.goldPriceInput),
                onMarketItemClick = { item ->
                    viewModel.onMarketItemClick(item)
                },
                isUpdating = marketState.isMarketUpdating,
                lastUpdateTime = marketState.lastMarketUpdateTime,
                lastUpdateDateLabel = marketState.lastMarketUpdateDateLabel,
                isOnline = marketState.isNetworkConnected && marketState.isMarketLive,
                onRefresh = { viewModel.refreshMarketPricesManual() },
                onDismiss = {
                    viewModel.setMarketStatusSheetOpen(false)
                    viewModel.onMarketSearchQueryChanged("")
                }
            )
        }

        if (sheetFlags.isBankCalculatorOpen) {
            BankCalculatorBottomSheet(
                viewModel = viewModel,
                onDismiss = { viewModel.setBankCalculatorSheetOpen(false) }
            )
        }

        if (sheetFlags.isChartOpen) {
            PriceChartBottomSheet(
                selectedItem = sheetFlags.selectedMarketItemForChart,
                onDismiss = {
                    viewModel.setChartSheetOpen(false)
                    viewModel.onMarketSearchQueryChanged("")
                },
                onSetAlert = { symKey ->
                    viewModel.setAlertsSheetOpen(true, symKey)
                },
                systemBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            )
        }

        if (sheetFlags.isScannerOpen) {
            ScanInvoiceBottomSheet(
                onDismiss = { viewModel.setScannerSheetOpen(false) },
                onApplyScannedData = { price, weight, carat, profit ->
                    viewModel.onGoldPriceChanged(price)
                    viewModel.onWeightChanged(weight)
                    viewModel.onCaratSelected(carat)
                    viewModel.onProfitPercentChanged(profit)
                    viewModel.calculateNow()
                    viewModel.setScannerSheetOpen(false)
                    Toast.makeText(context, "اطلاعات فاکتور اعمال شد", Toast.LENGTH_SHORT).show()
                }
            )
        }

        if (sheetFlags.isCurrencyConvertOpen) {
            val marketState by viewModel.marketDashboardUiState.collectAsStateWithLifecycle()
            CurrencyConvertBottomSheet(
                marketItems = marketState.marketItems,
                onDismiss = { viewModel.setCurrencyConvertSheetOpen(false) }
            )
        }

        if (sheetFlags.isYieldCalculatorOpen) {
            val marketState by viewModel.marketDashboardUiState.collectAsStateWithLifecycle()
            YieldCalculatorBottomSheet(
                marketItems = marketState.marketItems,
                onDismiss = { viewModel.setYieldCalculatorSheetOpen(false) },
                viewModel = viewModel
            )
        }

        if (sheetFlags.isChequeManagementOpen) {
            ChequeManagementBottomSheet(
                viewModel = viewModel,
                systemBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                onDismiss = { viewModel.setChequeManagementSheetOpen(false) }
            )
        }

        if (sheetFlags.isDirectGoldBalanceDialogOpen) {
            GoldBalanceDialogHost(
                viewModel = viewModel,
                systemBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                onDismiss = { viewModel.setDirectGoldBalanceDialogOpen(false) }
            )
        }

        if (sheetFlags.isDirectSalesReportDialogOpen) {
            SalesReportDialogHost(
                viewModel = viewModel,
                systemBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                onDismiss = { viewModel.setDirectSalesReportDialogOpen(false) }
            )
        }

        if (sheetFlags.isPredictionSheetOpen) {
            val marketState by viewModel.marketDashboardUiState.collectAsStateWithLifecycle()
            PredictionBottomSheet(
                marketItems = marketState.marketItems,
                initialSymbol = sheetFlags.selectedPredictionSymbol,
                onOpenProfile = {
                    viewModel.setPredictionSheetOpen(false)
                    viewModel.setProfileSheetOpen(true)
                },
                onDismiss = { viewModel.setPredictionSheetOpen(false) }
            )
        }

        if (sheetFlags.isProfileOpen) {
            UserProfileBottomSheet(
                onDismiss = { viewModel.setProfileSheetOpen(false) }
            )
        }

        if (sheetFlags.isChatSheetOpen) {
            CommunityChatBottomSheet(
                onDismiss = { viewModel.setChatSheetOpen(false) },
                onOpenProfile = {
                    viewModel.setChatSheetOpen(false)
                    viewModel.setProfileSheetOpen(true)
                }
            )
        }

        if (sheetFlags.isNewsSheetOpen) {
            NewsBottomSheet(
                onDismiss = { viewModel.setNewsSheetOpen(false) }
            )
        }

        if (sheetFlags.isEconomicCalendarOpen) {
            EconomicCalendarBottomSheet(
                onDismiss = { viewModel.setEconomicCalendarSheetOpen(false) }
            )
        }

        if (sheetFlags.isLearningIdeasOpen) {
            LearningIdeasBottomSheet(
                onDismiss = { viewModel.setLearningIdeasOpen(false) }
            )
        }

        if (sheetFlags.isHelpGuideOpen) {
            HelpGuideBottomSheet(
                onDismiss = { viewModel.setHelpGuideOpen(false) }
            )
        }

        if (sheetFlags.isContactUsOpen) {
            ContactUsBottomSheet(
                onDismiss = { viewModel.setContactUsOpen(false) }
            )
        }

        LaunchedEffect(homeChromeState.showRatingDialog) {
            if (homeChromeState.showRatingDialog) {
                openBazaarRatingPage(context)
                viewModel.confirmRateInBazaar()
            }
        }

        if (sheetFlags.isSettingsOpen) {
            val settingsUiState by viewModel.uiState.collectAsStateWithLifecycle()
            SettingsBottomSheet(
                isDarkTheme = settingsUiState.isDarkTheme,
                isGlassCardsEnabled = settingsUiState.isGlassCardsEnabled,
                showMarketItemIllustrations = settingsUiState.isShowMarketItemIllustrations,
                isWalletBiometricEnabled = settingsUiState.isWalletBiometricEnabled,
                selectedWallpaperPresetId = settingsUiState.wallpaperPresetId,
                customWallpaperUri = settingsUiState.customWallpaperUri,
                sellerStoreName = settingsUiState.sellerStoreName,
                sellerPhone = settingsUiState.sellerPhone,
                sellerAddress = settingsUiState.sellerAddress,
                sellerLogoPath = settingsUiState.sellerLogoPath,
                isSellerProfileEnabled = settingsUiState.isSellerProfileEnabled,
                isSellerMode = settingsUiState.isSellerMode,
                systemBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                onToggleDarkTheme = { viewModel.toggleDarkTheme(it) },
                onToggleGlassCards = { viewModel.toggleGlassCards(it) },
                onToggleMarketItemIllustrations = { viewModel.toggleShowMarketItemIllustrations(it) },
                onToggleWalletBiometric = { viewModel.toggleWalletBiometric(it) },
                onToggleSellerMode = { viewModel.toggleSellerMode(it) },
                onSelectWallpaperPreset = { viewModel.selectWallpaperPreset(it) },
                onSelectCustomWallpaper = { viewModel.setCustomWallpaper(it) },
                onSaveSellerProfile = { name, phone, addr, enabled, showToast ->
                    viewModel.updateSellerProfile(name, phone, addr, enabled, showToast)
                },
                onPickSellerLogo = { uri ->
                    viewModel.updateSellerLogo(uri)
                },
                onRemoveSellerLogo = {
                    viewModel.removeSellerLogo()
                },
                externalBarcodeManager = viewModel.externalBarcodeManager,
                onSensitivePinDialogVisibilityChanged = { isOpen ->
                    viewModel.onSensitiveContextVisibilityChanged(isOpen)
                },
                onDismiss = { viewModel.setSettingsSheetOpen(false) }
            )
        }

        if (sheetFlags.isIssueInvoiceSheetOpen) {
            val invoiceUiState by viewModel.uiState.collectAsStateWithLifecycle()
            IssueInvoiceBottomSheet(
                uiState = invoiceUiState,
                viewModel = viewModel,
                systemBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                onDismiss = { viewModel.setIssueInvoiceSheetOpen(false) }
            )
        }

        if (sheetFlags.isSellerInvoicesSheetOpen) {
            SellerInvoicesBottomSheet(
                viewModel = viewModel,
                systemBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                onDismiss = { viewModel.setSellerInvoicesSheetOpen(false) }
            )
        }

        if (sheetFlags.isCustomersSheetOpen) {
            CustomersBottomSheet(
                viewModel = viewModel,
                systemBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                onDismiss = { viewModel.setCustomersSheetOpen(false) }
            )
        }

        if (sheetFlags.isInventorySheetOpen) {
            InventoryBottomSheet(
                viewModel = viewModel,
                systemBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                onDismiss = { viewModel.setInventorySheetOpen(false) }
            )
        }

        // Duplicate Asset Confirmation Dialog
        if (homeChromeState.showDuplicateAssetConfirmDialog && homeChromeState.pendingAssetToSave != null) {
            DuplicateAssetConfirmDialog(
                pendingAsset = homeChromeState.pendingAssetToSave!!,
                onConfirm = { viewModel.confirmSaveDuplicateAsset() },
                onDismiss = { viewModel.dismissDuplicateAssetDialog() }
            )
        }

        // پیام تأییدیه افزودن طلا به فاکتور
        if (showConfirmAddGoldDialog) {
            val dialogUiState by viewModel.uiState.collectAsStateWithLifecycle()
            val matchedScanned by viewModel.matchedScannedInventoryItem.collectAsStateWithLifecycle()
            val matchedInventoryItem = if (!dialogUiState.scannedBarcode.isNullOrBlank()) matchedScanned else null
            val matchedImageUri = remember(dialogUiState.invoiceItemTitleInput, dialogUiState.currentItemImageUri, matchedInventoryItem) {
                matchedInventoryItem?.imageUri?.ifBlank { null }
                    ?: dialogUiState.currentItemImageUri
            }
            ConfirmAddGoldToInvoiceDialog(
                uiState = dialogUiState,
                matchedInventoryItem = matchedInventoryItem,
                itemImageUri = matchedImageUri,
                onConfirm = { saleCount, customTitle, itemDescription ->
                    showConfirmAddGoldDialog = false
                    viewModel.addCurrentGoldItemToInvoice(
                        saleCount = saleCount,
                        matchedBarcode = dialogUiState.scannedBarcode?.trim()?.takeIf { it.isNotBlank() } ?: matchedInventoryItem?.barcode,
                        customTitle = customTitle,
                        itemDescription = itemDescription
                    )
                },
                onDismiss = {
                    showConfirmAddGoldDialog = false
                }
            )
        }

        // دیالوگ هشدار اتمام موجودی انبار هنگام اسکن بارکد
        if (homeChromeState.outOfStockAlertMessage != null) {
            AlertDialog(
                onDismissRequest = { viewModel.clearOutOfStockAlert() },
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEF4444).copy(alpha = 0.15f))
                                .border(1.dp, Color(0xFFEF4444), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = "هشدار اتمام موجودی",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color(0xFFEF4444)
                        )
                    }
                },
                text = {
                    Text(
                        text = homeChromeState.outOfStockAlertMessage ?: "",
                        fontSize = 13.5.sp,
                        lineHeight = 22.sp,
                        color = colors.textPrimary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.clearOutOfStockAlert() },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                    ) {
                        Text("متوجه شدم", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                },
                containerColor = colors.cardElevated,
                shape = RoundedCornerShape(16.dp)
            )
        }

        // پیام تاییدیه تغییر حالت خرید یا فروش طلا در صورت پر بودن فاکتور
        if (showChangeInvoiceModeConfirmDialog && pendingChangeInvoiceMode != null) {
            val target = pendingChangeInvoiceMode!!
            val previousModeTitle = homeChromeState.invoiceMode.title
            AlertDialog(
                onDismissRequest = {
                    showChangeInvoiceModeConfirmDialog = false
                    pendingChangeInvoiceMode = null
                },
                title = {
                    Text(
                        text = "تأیید تغییر حالت فاکتور",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                text = {
                    Text(
                        text = "فاکتور جاری دارای ${PersianFormatters.toPersianDigits(homeChromeState.invoiceGoldItemsCount.toString())} قلم طلا می‌باشد.\nبا تغییر حالت از «$previousModeTitle» به «${target.title}»، اقلام فاکتور جاری پاک خواهند شد.\n\nآیا مطمئنید فاکتور خالی شود؟",
                        color = colors.textSecondary,
                        fontSize = 13.5.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showChangeInvoiceModeConfirmDialog = false
                            viewModel.setInvoiceMode(target, clearInvoice = true)
                            pendingChangeInvoiceMode = null
                            Toast.makeText(context, "فاکتور خالی شد و به حالت «${target.title}» تغییر یافت", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                    ) {
                        Text("بله، فاکتور خالی شود", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showChangeInvoiceModeConfirmDialog = false
                            pendingChangeInvoiceMode = null
                        }
                    ) {
                        Text("انصراف", color = colors.textPrimary)
                    }
                },
                containerColor = colors.cardElevated,
                shape = RoundedCornerShape(18.dp)
            )
        }

        // Welcome / Onboarding Screen for first-time users (Shows only once)
        if (homeChromeState.showWelcomeDialog) {
            WelcomeOnboardingDialog(
                onDismiss = {
                    viewModel.dismissWelcomeDialog()
                }
            )
        }

        if (isProtectedRelockPending && !showWalletUnlockPinDialog) {
            Dialog(
                onDismissRequest = {
                    closeProtectedSheets()
                    isProtectedRelockPending = false
                    pendingUnlockAction = null
                },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    dismissOnBackPress = true,
                    dismissOnClickOutside = false
                )
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.92f))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(0.9f)
                                .clip(RoundedCornerShape(22.dp))
                                .background(colors.cardBackground)
                                .border(1.2.dp, colors.goldAccent.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = colors.goldAccent,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "قفل امنیتی فعال است",
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "برای ادامه مشاهده اطلاعات مالی پس از بازگشت به برنامه، هویت خود را تأیید کنید.",
                                color = colors.textSecondary,
                                fontSize = 12.5.sp,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = {
                                    performSecurityCheck(
                                        "تأیید هویت امنیتی",
                                        "جهت ادامه دسترسی، اثر انگشت یا رمز را تأیید کنید"
                                    ) {
                                        isProtectedRelockPending = false
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .testTag("relock_verify_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.goldAccent,
                                    contentColor = Color.Black
                                )
                            ) {
                                Text("تأیید هویت و بازگشایی", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    closeProtectedSheets()
                                    isProtectedRelockPending = false
                                    pendingUnlockAction = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .testTag("relock_cancel_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.cardBorder)
                            ) {
                                Text("بستن بخش محافظت‌شده", color = colors.textSecondary)
                            }
                        }
                    }
                }
            }
        }

        // Security Unlock Backup PIN Dialog (Fallback if biometric fails)
        if (showWalletUnlockPinDialog) {
            WalletPinDialog(
                mode = WalletPinDialogMode.UNLOCK,
                onSuccess = {
                    showWalletUnlockPinDialog = false
                    isProtectedRelockPending = false
                    pendingUnlockAction?.invoke()
                    pendingUnlockAction = null
                },
                onBiometricRetry = {
                    showWalletUnlockPinDialog = false
                    val action = pendingUnlockAction
                    if (action != null) {
                        performSecurityCheck(pendingUnlockTitle, pendingUnlockSubtitle, action)
                    }
                },
                onDismiss = {
                    showWalletUnlockPinDialog = false
                    pendingUnlockAction = null
                    if (isProtectedRelockPending) {
                        closeProtectedSheets()
                        isProtectedRelockPending = false
                    }
                }
            )
        }
    }
}

/**
 * دیالوگ تأیید ثبت دارایی در صورت تکراری بودن مشخصات فاکتور
 */
@Composable
private fun DuplicateAssetConfirmDialog(
    pendingAsset: com.example.data.db.CalculationEntity,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(colors.cardBackground)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(22.dp))
                        .padding(20.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Warning Icon
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(GoldPrimary.copy(alpha = 0.15f))
                                .border(1.dp, GoldLight.copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = GoldLight,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Text(
                            text = "ثبت دارایی تکراری",
                            color = colors.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = "فاکتوری با مشخصات دقیقاً مشابه قبلاً در لیست دارایی‌های شما ثبت شده است:",
                            color = colors.textSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center
                        )

                        // Preview Card
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.cardElevated)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("نوع دارایی:", color = colors.textSecondary, fontSize = 12.sp)
                                    Text(
                                        pendingAsset.goldType,
                                        color = colors.textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("وزن / تعداد:", color = colors.textSecondary, fontSize = 12.sp)
                                    Text(
                                        "${PersianFormatters.toPersianDigits(pendingAsset.weight.toString())} ${if (pendingAsset.goldType.contains("سکه") && !pendingAsset.goldType.contains("پارسیان")) "عدد" else "گرم"}",
                                        color = colors.textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (pendingAsset.wageFixed > 0 || pendingAsset.wagePercent > 0 || pendingAsset.wageAmount > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("اجرت ساخت:", color = colors.textSecondary, fontSize = 12.sp)
                                        val wageLabel = if (pendingAsset.wageFixed > 0) {
                                            "ثابت (${PersianFormatters.formatCurrency(pendingAsset.wageFixed)} تومان)"
                                        } else if (pendingAsset.wagePercent > 0) {
                                            "${PersianFormatters.formatPercent(pendingAsset.wagePercent)}"
                                        } else {
                                            "${PersianFormatters.formatCurrency(pendingAsset.wageAmount)} تومان"
                                        }
                                        Text(
                                            wageLabel,
                                            color = colors.textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("مبلغ تمام‌شده:", color = colors.textSecondary, fontSize = 12.sp)
                                    Text(
                                        "${PersianFormatters.formatCurrency(pendingAsset.finalSellPrice)} تومان",
                                        color = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Text(
                            text = "آیا مایلید این فاکتور مجدداً به دارایی‌ها اضافه شود؟",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        // Action Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onConfirm,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary
                                )
                            ) {
                                Text(
                                    text = "بله، اضافه شود",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                )
                            }

                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = colors.textSecondary
                                ),
                                border = BorderStroke(1.dp, colors.cardBorder)
                            ) {
                                Text(
                                    text = "انصراف",
                                    color = colors.textSecondary,
                                    fontWeight = FontWeight.Medium,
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

/**
 * Card 1: اطلاعات محاسبه
 */
@Composable
private fun HomeScreenBackgroundContainer(viewModel: GoldCalculatorViewModel) {
    val themeUiState by viewModel.themeUiState.collectAsStateWithLifecycle()
    HomeScreenBackgroundRenderer(
        presetId = themeUiState.wallpaperPresetId,
        customUri = themeUiState.customWallpaperUri,
        isDark = themeUiState.isDarkTheme,
        isGlass = themeUiState.isGlassCardsEnabled
    )
}

@Composable
internal fun CalculationInputCardSection(
    viewModel: GoldCalculatorViewModel,
    isScrollingState: State<Boolean>? = null,
    onRequestChangeInvoiceMode: (com.example.ui.viewmodel.InvoiceMode) -> Unit = {},
    onAddGoldToInvoiceClick: () -> Unit = {},
    isLandscapeTablet: Boolean = false,
    isTabletPortrait: Boolean = false,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.calcInputUiState.collectAsStateWithLifecycle()
    val matchedScanned by viewModel.matchedScannedInventoryItem.collectAsStateWithLifecycle()
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val cardShape = remember { RoundedCornerShape(20.dp) }
    val headerIconShape = remember { RoundedCornerShape(8.dp) }
    val modeRowShape = remember { RoundedCornerShape(12.dp) }
    val modeOptionShape = remember { RoundedCornerShape(9.dp) }

    // تطبیق با کالا در انبار فقط در صورت اسکن/ثبت بارکد (بدون نگهداری کل جدول انبار در حافظه)
    val matchedInventoryItem = remember(uiState.scannedBarcode, matchedScanned) {
        if (uiState.scannedBarcode.isNullOrBlank()) null else matchedScanned
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (isLandscapeTablet) 0.dp else 16.dp)
            .graphicsLayer()
            .frostedGlassCard(colors, cardShape, showCornerGoldGlow = colors.isHomeGlassLuxury)
            .padding(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isLandscapeTablet) Modifier.fillMaxHeight() else Modifier),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header: مشخصات و قیمت طلا | محاسبه بر اساس نرخ روز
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
                            .clip(headerIconShape)
                            .background(if (colors.isGlass) (if (colors.isDark) Color(0x3500E5B8) else Color(0x250284C7)) else if (colors.isDark) Color(0xFF0E3836) else Color(0xFFE0F2FE))
                            .border(1.dp, if (colors.isGlass) (if (colors.isDark) Color(0x7000E5B8) else Color(0x600284C7)) else Color.Transparent, headerIconShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Calculate,
                            contentDescription = null,
                            tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "مشخصات و قیمت طلا",
                        color = if (colors.isGlass) (if (colors.isDark) Color.White else Color(0xFF0F172A)) else colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (uiState.isSellerMode && uiState.invoiceMode == com.example.ui.viewmodel.InvoiceMode.SELL) {
                        HomeExternalBarcodeReadyBadge(
                            manager = viewModel.externalBarcodeManager
                        )
                    }
                    Text(
                        text = "محاسبه بر اساس نرخ روز",
                        color = if (colors.isGlass) (if (colors.isDark) Color(0xFFA0B3C6) else Color(0xFF334155)) else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // انتخاب حالت خرید طلا یا فروش طلا (فقط در حالت فروشگاه نمایش داده شود)
            if (uiState.isSellerMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(modeRowShape)
                        .background(colors.inputBackground)
                        .border(1.dp, colors.inputBorder, modeRowShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isSell = uiState.invoiceMode == com.example.ui.viewmodel.InvoiceMode.SELL
                    val isBuy = uiState.invoiceMode == com.example.ui.viewmodel.InvoiceMode.BUY

                    // فروش طلا
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(modeOptionShape)
                            .background(if (isSell) (if (colors.isDark) Color(0xFF854D0E).copy(alpha = 0.5f) else Color(0xFFFEF3C7)) else Color.Transparent)
                            .border(1.dp, if (isSell) GoldPrimary else Color.Transparent, modeOptionShape)
                            .clickable {
                                if (!isSell) onRequestChangeInvoiceMode(com.example.ui.viewmodel.InvoiceMode.SELL)
                            }
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            RadioButton(
                                selected = isSell,
                                onClick = {
                                    if (!isSell) onRequestChangeInvoiceMode(com.example.ui.viewmodel.InvoiceMode.SELL)
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = GoldPrimary,
                                    unselectedColor = colors.textSecondary.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "فروش طلا (به مشتری)",
                                fontSize = 12.sp,
                                fontWeight = if (isSell) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSell) (if (colors.isDark) GoldLight else Color(0xFF92400E)) else colors.textSecondary
                            )
                        }
                    }

                    // خرید طلا
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(modeOptionShape)
                            .background(if (isBuy) (if (colors.isDark) Color(0xFF064E3B).copy(alpha = 0.5f) else Color(0xFFD1FAE5)) else Color.Transparent)
                            .border(1.dp, if (isBuy) EmeraldGlow else Color.Transparent, modeOptionShape)
                            .clickable {
                                if (!isBuy) onRequestChangeInvoiceMode(com.example.ui.viewmodel.InvoiceMode.BUY)
                            }
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            RadioButton(
                                selected = isBuy,
                                onClick = {
                                    if (!isBuy) onRequestChangeInvoiceMode(com.example.ui.viewmodel.InvoiceMode.BUY)
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = EmeraldGlow,
                                    unselectedColor = colors.textSecondary.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "خرید طلا (از مشتری)",
                                fontSize = 12.sp,
                                fontWeight = if (isBuy) FontWeight.Bold else FontWeight.Medium,
                                color = if (isBuy) (if (colors.isDark) EmeraldGlow else Color(0xFF065F46)) else colors.textSecondary
                            )
                        }
                    }
                }
            }

            // انتخاب نوع طلا و شرح طلا (در تبلت لنداسکیپ: شرح طلا در کنار سمت چپ نوع طلا)
            if (isLandscapeTablet) {
                if (uiState.isSellerMode) {
                    val isTitleBlank = uiState.invoiceItemTitleInput.isBlank()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        // سمت راست در RTL: نوع طلا
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GoldTypeDropdownSelector(
                                selectedGoldType = uiState.goldType,
                                isOpen = uiState.isGoldTypeDropdownOpen,
                                onOpenChange = { viewModel.setGoldTypeDropdownOpen(it) },
                                onSelectGoldType = { viewModel.onGoldTypeSelected(it) },
                                modifier = Modifier.padding(top = 8.dp)
                            )

                            AnimatedVisibility(visible = uiState.goldType == com.example.data.model.GoldType.COIN) {
                                CoinTypeDropdownSelector(
                                    selectedCoinType = uiState.selectedCoinType,
                                    isOpen = uiState.isCoinTypeDropdownOpen,
                                    onOpenChange = { viewModel.setCoinTypeDropdownOpen(it) },
                                    onSelectCoinType = { viewModel.onCoinTypeSelected(it) }
                                )
                            }
                        }

                        // سمت چپ در RTL: تکست باکس شرح طلا
                        Box(modifier = Modifier.weight(1f)) {
                            GoldInputField(
                                label = "شرح طلا (عنوان در فاکتور)",
                                value = uiState.invoiceItemTitleInput,
                                onValueChange = { viewModel.onInvoiceItemTitleChanged(it) },
                                trailingIcon = Icons.Default.ReceiptLong,
                                iconTint = GoldPrimary,
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
                                visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                                barcodeBadge = matchedInventoryItem?.barcode,
                                onClearBarcode = { viewModel.clearScannedBarcode() },
                                isError = isTitleBlank,
                                errorMessage = if (isTitleBlank) "برای افزودن به فاکتور، شرح طلا را وارد کنید" else null,
                                onDone = { viewModel.calculateNow() },
                                hideLabelBackground = true,
                                fieldHeight = 48.dp
                            )
                        }
                    }
                } else {
                    GoldTypeDropdownSelector(
                        selectedGoldType = uiState.goldType,
                        isOpen = uiState.isGoldTypeDropdownOpen,
                        onOpenChange = { viewModel.setGoldTypeDropdownOpen(it) },
                        onSelectGoldType = { viewModel.onGoldTypeSelected(it) }
                    )

                    AnimatedVisibility(visible = uiState.goldType == com.example.data.model.GoldType.COIN) {
                        CoinTypeDropdownSelector(
                            selectedCoinType = uiState.selectedCoinType,
                            isOpen = uiState.isCoinTypeDropdownOpen,
                            onOpenChange = { viewModel.setCoinTypeDropdownOpen(it) },
                            onSelectCoinType = { viewModel.onCoinTypeSelected(it) }
                        )
                    }
                }
            } else {
                // Dropdown: نوع طلا (طلا 18 عیار / طلا بدون اجرت / طلا آبشده / سکه)
                GoldTypeDropdownSelector(
                    selectedGoldType = uiState.goldType,
                    isOpen = uiState.isGoldTypeDropdownOpen,
                    onOpenChange = { viewModel.setGoldTypeDropdownOpen(it) },
                    onSelectGoldType = { viewModel.onGoldTypeSelected(it) }
                )

                // Dropdown: نوع سکه (فقط در حالت انتخاب نوع طلا = سکه)
                AnimatedVisibility(visible = uiState.goldType == com.example.data.model.GoldType.COIN) {
                    CoinTypeDropdownSelector(
                        selectedCoinType = uiState.selectedCoinType,
                        isOpen = uiState.isCoinTypeDropdownOpen,
                        onOpenChange = { viewModel.setCoinTypeDropdownOpen(it) },
                        onSelectCoinType = { viewModel.onCoinTypeSelected(it) }
                    )
                }
            }

            // Input 1: قیمت طلا یا سکه (تومان)
            val priceLabel = if (uiState.goldType == com.example.data.model.GoldType.COIN && uiState.selectedCoinType != CoinType.PARSIAN) {
                "قیمت سکه تومان"
            } else if (uiState.isSellerMode) {
                "قیمت طلا ۱۸ عیار تومان"
            } else {
                "قیمت طلا تومان"
            }

            if (isLandscapeTablet && uiState.isSellerMode && uiState.goldType != com.example.data.model.GoldType.COIN) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    GoldInputField(
                        label = "مظنه طلا (قیمت مثقال تومان)",
                        value = uiState.mesghalPriceInput,
                        onValueChange = { viewModel.onMesghalPriceChanged(it) },
                        trailingIcon = Icons.Default.CurrencyExchange,
                        iconTint = GoldLight,
                        onLabelClick = { viewModel.applyCurrentLiveMesghalPriceToInput() },
                        onDone = { viewModel.calculateNow() },
                        hideLabelBackground = true,
                        modifier = Modifier.weight(1f)
                    )

                    GoldInputField(
                        label = priceLabel,
                        value = uiState.goldPriceInput,
                        onValueChange = { viewModel.onGoldPriceChanged(it) },
                        trailingIcon = Icons.Default.MonetizationOn,
                        iconTint = GoldLight,
                        animateIconPulse = !uiState.isAnyBottomSheetOpen,
                        isScrollingState = isScrollingState,
                        onLabelClick = { viewModel.applyCurrentLivePriceToInput() },
                        onDone = { viewModel.calculateNow() },
                        hideLabelBackground = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // راهنمای هوشمند تبدیل مظنه به طلای ۱۸ عیار
                val parsedMesghal = PersianFormatters.parseAmount(uiState.mesghalPriceInput)
                val parsed18k = PersianFormatters.parseAmount(uiState.goldPriceInput)
                if (parsedMesghal > 0 || parsed18k > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "فرمول زرگری: مظنه ÷ ۴.۳۳۱۸",
                            color = colors.textSecondary.copy(alpha = 0.8f),
                            fontSize = 11.sp
                        )
                        if (parsedMesghal > 0) {
                            Text(
                                text = "۱ مثقال = ${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(parsedMesghal))} تومان",
                                color = colors.goldAccent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            } else {
                // فیلد هوشمند مظنه طلا (قیمت هر مثقال) در حالت فروشنده
                if (uiState.isSellerMode && uiState.goldType != com.example.data.model.GoldType.COIN) {
                    GoldInputField(
                        label = "مظنه طلا (قیمت مثقال تومان)",
                        value = uiState.mesghalPriceInput,
                        onValueChange = { viewModel.onMesghalPriceChanged(it) },
                        trailingIcon = Icons.Default.CurrencyExchange,
                        iconTint = GoldLight,
                        onLabelClick = { viewModel.applyCurrentLiveMesghalPriceToInput() },
                        onDone = { viewModel.calculateNow() },
                        hideLabelBackground = true
                    )

                    // راهنمای هوشمند تبدیل مظنه به طلای ۱۸ عیار
                    val parsedMesghal = PersianFormatters.parseAmount(uiState.mesghalPriceInput)
                    val parsed18k = PersianFormatters.parseAmount(uiState.goldPriceInput)
                    if (parsedMesghal > 0 || parsed18k > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "فرمول زرگری: مظنه ÷ ۴.۳۳۱۸",
                                color = colors.textSecondary.copy(alpha = 0.8f),
                                fontSize = 11.sp
                            )
                            if (parsedMesghal > 0) {
                                Text(
                                    text = "۱ مثقال = ${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(parsedMesghal))} تومان",
                                    color = colors.goldAccent,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Input 1: قیمت طلا یا سکه (تومان)
                GoldInputField(
                    label = priceLabel,
                    value = uiState.goldPriceInput,
                    onValueChange = { viewModel.onGoldPriceChanged(it) },
                    trailingIcon = Icons.Default.MonetizationOn,
                    iconTint = GoldLight,
                    animateIconPulse = !uiState.isAnyBottomSheetOpen,
                    isScrollingState = isScrollingState,
                    onLabelClick = { viewModel.applyCurrentLivePriceToInput() },
                    onDone = { viewModel.calculateNow() },
                    hideLabelBackground = true
                )
            }

            // سطر ۱: وزن گرم طلا و تعداد (در کنار هم)
            val isCoin = uiState.goldType == com.example.data.model.GoldType.COIN
            val isParsian = isCoin && uiState.selectedCoinType == CoinType.PARSIAN
            val isStandardCoin = isCoin && !isParsian
            val isNoWage = uiState.goldType == com.example.data.model.GoldType.GOLD_NO_WAGE
            val isMelted = uiState.goldType == com.example.data.model.GoldType.GOLD_MELTED
            val isIngot = uiState.goldType == com.example.data.model.GoldType.GOLD_INGOT
            val isBuy = uiState.isSellerMode && uiState.invoiceMode == com.example.ui.viewmodel.InvoiceMode.BUY

            val showWage = !isCoin && !isNoWage && !isMelted && !(isBuy && isIngot)
            val showTax = !isBuy && !isNoWage && !isMelted
            val showStoneDeduction = !isCoin && !isMelted && !isIngot
            val showAccessories = !isCoin && !isMelted && !isIngot
            val weightLabel = "وزن گرم طلا"
            val weightIcon = Icons.Default.Scale

            val grossWeight = PersianFormatters.parseAmount(uiState.weightInput)
            val saleCount = PersianFormatters.normalizeToEnglishDigits(uiState.quantityInput)
                .filter { it.isDigit() }.toIntOrNull() ?: 1
            val hasInventoryMatch = matchedInventoryItem != null
            val isPackagedSerialScannedLocked = !isBuy && !uiState.scannedBarcode.isNullOrBlank() && (isCoin || isIngot)
            val packagedSerialLockToast = {
                Toast.makeText(
                    context,
                    "برای اقلام بسته‌بندی و سریالی، هر بارکد معادل ۱ عدد است؛ برای افزودن عدد بعدی، سریال آن را اسکن کنید.",
                    Toast.LENGTH_LONG
                ).show()
            }
            val matchingCartItems = remember(uiState.invoiceGoldItems, matchedInventoryItem) {
                if (matchedInventoryItem == null) {
                    emptyList()
                } else {
                    uiState.invoiceGoldItems.filter { it.containsAnyBatchMatch(matchedInventoryItem) }
                }
            }
            val inCartCount = if (matchedInventoryItem == null) 0 else matchingCartItems.sumOf { cartItem ->
                val serials = cartItem.resolvedSerialList()
                val matchedForBatch = serials.count {
                    com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(matchedInventoryItem, it)
                }
                if (matchedForBatch > 0 && serials.size >= cartItem.count.coerceAtLeast(1)) matchedForBatch
                else cartItem.count.coerceAtLeast(1)
            }
            val inCartWeight = if (matchedInventoryItem == null) 0.0 else matchingCartItems.sumOf { cartItem ->
                val serials = cartItem.resolvedSerialList()
                val matchedForBatch = serials.count {
                    com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(matchedInventoryItem, it)
                }
                if (matchedForBatch > 0 && serials.size >= cartItem.count.coerceAtLeast(1) && cartItem.count > 0) {
                    (cartItem.grossWeight.coerceAtLeast(0.0) / cartItem.count.toDouble()) * matchedForBatch
                } else {
                    cartItem.grossWeight.coerceAtLeast(0.0)
                }
            }
            val remainingInventoryCount = ((matchedInventoryItem?.quantity ?: 0) - inCartCount).coerceAtLeast(0)
            val ingotUnitW = PersianFormatters.parseAmount(uiState.ingotUnitWeightInput).let { unit ->
                if (unit > 0.0) unit else matchedInventoryItem?.let {
                    if (it.quantity > 1) it.weight / it.quantity else it.weight
                } ?: 0.0
            }
            val parsianUnitW = PersianFormatters.parseAmount(uiState.parsianUnitWeightInput).let { unit ->
                if (unit > 0.0) unit else matchedInventoryItem?.let {
                    if (it.quantity > 1) it.weight / it.quantity else it.weight
                } ?: 0.0
            }
            val isLegacySingleIngotWeight = isIngot && matchedInventoryItem != null &&
                matchedInventoryItem.quantity > 1 &&
                com.example.ui.components.IngotWeightOption.ALL_OPTIONS.any {
                    kotlin.math.abs(it.weightGrams - matchedInventoryItem.weight) < 0.001
                } &&
                kotlin.math.abs(matchedInventoryItem.weight - ingotUnitW) < 0.001
            val isLegacySingleParsianWeight = isParsian && matchedInventoryItem != null &&
                matchedInventoryItem.quantity > 1 &&
                com.example.ui.components.ParsianWeightOption.ALL_OPTIONS.any {
                    kotlin.math.abs(it.weightGrams - matchedInventoryItem.weight) < 0.001
                } &&
                kotlin.math.abs(matchedInventoryItem.weight - parsianUnitW) < 0.001
            val remainingInventoryWeight = if (matchedInventoryItem == null) {
                0.0
            } else if (isLegacySingleIngotWeight) {
                (ingotUnitW * remainingInventoryCount).coerceAtLeast(0.0)
            } else if (isLegacySingleParsianWeight) {
                (parsianUnitW * remainingInventoryCount).coerceAtLeast(0.0)
            } else {
                (matchedInventoryItem.weight - inCartWeight).coerceAtLeast(0.0)
            }
            val baseStockStatus = remember(matchedInventoryItem) {
                matchedInventoryItem?.let { com.example.data.util.InventoryStockChecker.checkStock(it) }
            }
            val isOutOfStock = (baseStockStatus?.isOutOfStock == true) ||
                (hasInventoryMatch && remainingInventoryCount <= 0) ||
                (hasInventoryMatch && !isStandardCoin && remainingInventoryWeight <= 0.001)

            val isWeightExceeded = !isStandardCoin && hasInventoryMatch && !isOutOfStock && grossWeight > remainingInventoryWeight + 0.001
            val isCountExceeded = hasInventoryMatch && !isOutOfStock && saleCount > remainingInventoryCount

            val stockWarningText = when {
                isOutOfStock ->
                    baseStockStatus?.takeIf { it.isOutOfStock }?.message
                        ?: "⚠️ اتمام موجودی: موجودی باقی‌مانده این قطعه در انبار (با احتساب اقلام فاکتور) به پایان رسیده است."
                isWeightExceeded && isCountExceeded ->
                    "⚠️ تعداد جهت فروش (${PersianFormatters.toPersianDigits(saleCount.toString())} عدد) بیشتر از تعداد باقی‌مانده در انبار (${PersianFormatters.toPersianDigits(remainingInventoryCount.toString())} عدد) و همچنین وزن وارد شده (${PersianFormatters.toPersianDigits(String.format(java.util.Locale.US, "%.3f", grossWeight))} گرم) بیشتر از وزن باقی‌مانده در انبار (${PersianFormatters.toPersianDigits(String.format(java.util.Locale.US, "%.3f", remainingInventoryWeight))} گرم) است."
                isCountExceeded ->
                    "⚠️ تعداد جهت فروش (${PersianFormatters.toPersianDigits(saleCount.toString())} عدد) بیشتر از تعداد باقی‌مانده در انبار (${PersianFormatters.toPersianDigits(remainingInventoryCount.toString())} عدد) است."
                isWeightExceeded ->
                    "⚠️ وزن وارد شده (${PersianFormatters.toPersianDigits(String.format(java.util.Locale.US, "%.3f", grossWeight))} گرم) بیشتر از وزن باقی‌مانده در انبار (${PersianFormatters.toPersianDigits(String.format(java.util.Locale.US, "%.3f", remainingInventoryWeight))} گرم) است."
                else -> null
            }

            val basePriceForDiscount = remember(uiState.result, uiState.invoiceMode, uiState.accessoriesPriceInput, showAccessories) {
                if (uiState.invoiceMode == com.example.ui.viewmodel.InvoiceMode.BUY) {
                    uiState.result?.rawGoldValue ?: 0L
                } else {
                    (uiState.result?.rawGoldValue ?: 0L) + (uiState.result?.wageAmount ?: 0L) + (uiState.result?.profitAmount ?: 0L) + (uiState.result?.taxAmount ?: 0L) + (if (showAccessories) PersianFormatters.parseToman(uiState.accessoriesPriceInput) else 0L)
                }
            }

            val inventoryLockToast = {
                Toast.makeText(context, "برای تغییر باید از انبار طلا اقدام کنید", Toast.LENGTH_SHORT).show()
            }

            // لیست فیلدهای فعال با شناسه منطقی ثابت جهت چیدمان تطبیقی (۲ تایی گوشی، Adaptive در تبلت Portrait و ۴ تایی تبلت Landscape)
            val inputItems = mutableListOf<com.example.ui.components.CalcInputFieldItem>()

            if (isIngot || isParsian) {
                inputItems.add(
                    com.example.ui.components.CalcInputFieldItem("unit_weight") { mod ->
                        if (isIngot) {
                            IngotWeightSpinner(
                                selectedWeightInput = uiState.ingotUnitWeightInput,
                                onWeightSelected = { viewModel.onIngotUnitWeightSelected(it) },
                                readOnly = hasInventoryMatch,
                                onReadOnlyClick = inventoryLockToast,
                                hideLabelBackground = true,
                                modifier = mod
                            )
                        } else {
                            com.example.ui.components.ParsianWeightSpinner(
                                selectedWeightInput = uiState.parsianUnitWeightInput,
                                onWeightSelected = { viewModel.onParsianUnitWeightSelected(it) },
                                readOnly = hasInventoryMatch,
                                onReadOnlyClick = inventoryLockToast,
                                hideLabelBackground = true,
                                modifier = mod
                            )
                        }
                    }
                )

                inputItems.add(
                    com.example.ui.components.CalcInputFieldItem("quantity") { mod ->
                        com.example.ui.components.GoldQuantityInputField(
                            label = if (isPackagedSerialScannedLocked) "تعداد (قفل روی ۱)" else "تعداد",
                            value = if (isPackagedSerialScannedLocked) "1" else uiState.quantityInput,
                            onValueChange = { viewModel.onQuantityInputChanged(it) },
                            onIncrement = { viewModel.incrementQuantity() },
                            onDecrement = { viewModel.decrementQuantity() },
                            trailingIcon = if (isPackagedSerialScannedLocked) Icons.Default.Lock else Icons.Default.FormatListNumbered,
                            iconTint = if (isPackagedSerialScannedLocked) GoldPrimary else GoldLight,
                            readOnly = isPackagedSerialScannedLocked,
                            onReadOnlyClick = { packagedSerialLockToast() },
                            onDone = { viewModel.calculateNow() },
                            hideLabelBackground = true,
                            modifier = mod
                        )
                    }
                )

                inputItems.add(
                    com.example.ui.components.CalcInputFieldItem("total_weight") { mod ->
                        GoldInputField(
                            label = "وزن گرم طلا (کل)",
                            value = uiState.weightInput,
                            onValueChange = { viewModel.onWeightChanged(it) },
                            trailingIcon = weightIcon,
                            iconTint = CyanAccent,
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                            visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                            readOnly = true,
                            onReadOnlyClick = {
                                if (hasInventoryMatch) {
                                    inventoryLockToast()
                                } else {
                                    Toast.makeText(
                                        context,
                                        if (isIngot) "وزن کل بر اساس وزن شمش و تعداد محاسبه می‌شود" else "وزن کل بر اساس وزن سکه پارسیان و تعداد محاسبه می‌شود",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onDone = { viewModel.calculateNow() },
                            hideLabelBackground = true,
                            modifier = mod
                        )
                    }
                )
            } else {
                if (!isStandardCoin) {
                    inputItems.add(
                        com.example.ui.components.CalcInputFieldItem("weight") { mod ->
                            GoldInputField(
                                label = weightLabel,
                                value = uiState.weightInput,
                                onValueChange = { viewModel.onWeightChanged(it) },
                                trailingIcon = weightIcon,
                                iconTint = CyanAccent,
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                                visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                                readOnly = isMelted && hasInventoryMatch,
                                onReadOnlyClick = inventoryLockToast,
                                onDone = { viewModel.calculateNow() },
                                hideLabelBackground = true,
                                modifier = mod
                            )
                        }
                    )
                }

                if (!isMelted) {
                    inputItems.add(
                        com.example.ui.components.CalcInputFieldItem("quantity") { mod ->
                            com.example.ui.components.GoldQuantityInputField(
                                label = if (isPackagedSerialScannedLocked) "تعداد (قفل روی ۱)" else "تعداد",
                                value = if (isPackagedSerialScannedLocked) "1" else uiState.quantityInput,
                                onValueChange = { viewModel.onQuantityInputChanged(it) },
                                onIncrement = { viewModel.incrementQuantity() },
                                onDecrement = { viewModel.decrementQuantity() },
                                trailingIcon = if (isPackagedSerialScannedLocked) Icons.Default.Lock else Icons.Default.FormatListNumbered,
                                iconTint = if (isPackagedSerialScannedLocked) GoldPrimary else GoldLight,
                                readOnly = isPackagedSerialScannedLocked || (isMelted && hasInventoryMatch),
                                onReadOnlyClick = {
                                    if (isPackagedSerialScannedLocked) packagedSerialLockToast()
                                    else inventoryLockToast()
                                },
                                onDone = { viewModel.calculateNow() },
                                hideLabelBackground = true,
                                modifier = mod
                            )
                        }
                    )
                }
            }

            if (showWage) {
                inputItems.add(
                    com.example.ui.components.CalcInputFieldItem("wage") { mod ->
                        GoldInputField(
                            label = "اجرت ساخت",
                            value = uiState.wagePercentInput,
                            onValueChange = { viewModel.onWagePercentChanged(it) },
                            trailingIcon = Icons.Default.Percent,
                            iconTint = Color(0xFFA78BFA),
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                            visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                            onDone = { viewModel.calculateNow() },
                            hideLabelBackground = true,
                            modifier = mod
                        )
                    }
                )
            }

            inputItems.add(
                com.example.ui.components.CalcInputFieldItem("profit") { mod ->
                    GoldInputField(
                        label = "سود فروشگاه (%)",
                        value = uiState.profitPercentInput,
                        onValueChange = { viewModel.onProfitPercentChanged(it) },
                        trailingIcon = Icons.Default.TrendingUp,
                        iconTint = EmeraldGlow,
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                        visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                        onDone = { viewModel.calculateNow() },
                        hideLabelBackground = true,
                        modifier = mod
                    )
                }
            )

            if (showTax) {
                inputItems.add(
                    com.example.ui.components.CalcInputFieldItem("tax") { mod ->
                        GoldInputField(
                            label = "ارزش افزوده (%)",
                            value = uiState.taxPercentInput,
                            onValueChange = { viewModel.onTaxPercentChanged(it) },
                            trailingIcon = Icons.Default.Receipt,
                            iconTint = CyanAccent,
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                            visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                            onDone = { viewModel.calculateNow() },
                            hideLabelBackground = true,
                            modifier = mod
                        )
                    }
                )
            }

            if (showStoneDeduction) {
                inputItems.add(
                    com.example.ui.components.CalcInputFieldItem("stone_deduction") { mod ->
                        GoldInputField(
                            label = "کسر سنگ (گرم)",
                            value = uiState.stoneDeductionInput,
                            onValueChange = { viewModel.onStoneDeductionChanged(it) },
                            trailingIcon = Icons.Default.Scale,
                            iconTint = Color(0xFFEF4444),
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                            visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                            onDone = { viewModel.calculateNow() },
                            hideLabelBackground = true,
                            modifier = mod
                        )
                    }
                )
            }

            if (showAccessories) {
                inputItems.add(
                    com.example.ui.components.CalcInputFieldItem("accessories") { mod ->
                        GoldInputField(
                            label = "متعلقات (تومان)",
                            value = uiState.accessoriesPriceInput,
                            onValueChange = { viewModel.onAccessoriesPriceChanged(it) },
                            trailingIcon = Icons.Default.MonetizationOn,
                            iconTint = CyanAccent,
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                            visualTransformation = com.example.ui.components.ThousandsSeparatorVisualTransformation(),
                            onDone = { viewModel.calculateNow() },
                            hideLabelBackground = true,
                            modifier = mod
                        )
                    }
                )
            }

            if (uiState.invoiceMode != com.example.ui.viewmodel.InvoiceMode.BUY) {
                inputItems.add(
                    com.example.ui.components.CalcInputFieldItem("discount") { mod ->
                        GoldInputField(
                            label = "تخفیف مشتری",
                            value = uiState.discountAmountInput,
                            onValueChange = { viewModel.onDiscountAmountChanged(it) },
                            trailingIcon = Icons.Default.Percent,
                            iconTint = Color(0xFFF59E0B),
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                            visualTransformation = com.example.ui.components.ThousandsSeparatorVisualTransformation(),
                            basePriceForDiscount = basePriceForDiscount,
                            onApplyDiscountPreset = {
                                viewModel.onDiscountAmountChanged(it)
                                viewModel.calculateNow()
                            },
                            onDone = { viewModel.calculateNow() },
                            hideLabelBackground = true,
                            modifier = mod
                        )
                    }
                )
            }

            // رندر سطرهای فیلدها: ۲ تایی گوشی، Adaptive در تبلت Portrait و ۴ تایی در تبلت Landscape
            com.example.ui.components.CalcInputAdaptiveGrid(
                items = inputItems,
                isTabletPortrait = isTabletPortrait,
                isLandscapeTablet = isLandscapeTablet,
                afterFirstRowContent = if (stockWarningText != null) {
                    {
                        // پیام هشدار کسری و مغایرت موجودی انبار زیر سطر اول (جایی که وزن یا تعداد هست)
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFFEF4444).copy(alpha = 0.12f)
                            ),
                            border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .testTag("calc_input_stock_warning")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = Color(0xFFEF4444),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stockWarningText,
                                    color = Color(0xFFEF4444),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }
                } else {
                    null
                }
            )

            // Input 6: عیار طلا (عددی) و کارت وزن معادل طلای ۷۵۰ - بالای تکست باکس شرح طلا
            AnimatedVisibility(visible = isMelted || isIngot) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isLandscapeTablet) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GoldInputField(
                                label = "عیار طلا (مثلاً 750، 740)",
                                value = uiState.caratInput,
                                onValueChange = { viewModel.onCaratChanged(it) },
                                trailingIcon = Icons.Default.Diamond,
                                iconTint = CyanAccent,
                                visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                                readOnly = hasInventoryMatch,
                                onReadOnlyClick = inventoryLockToast,
                                onDone = { viewModel.calculateNow() },
                                hideLabelBackground = true,
                                modifier = Modifier.weight(1f)
                            )

                            if (isMelted) {
                                GoldInputField(
                                    label = "شماره انگ",
                                    value = uiState.assayNumberInput,
                                    onValueChange = { viewModel.onAssayNumberChanged(it) },
                                    trailingIcon = Icons.Default.FactCheck,
                                    iconTint = GoldPrimary,
                                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
                                    visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                                    readOnly = hasInventoryMatch,
                                    onReadOnlyClick = inventoryLockToast,
                                    onDone = { viewModel.calculateNow() },
                                    hideLabelBackground = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("assay_number_input")
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Spacer(modifier = Modifier.weight(1f))
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                                Spacer(modifier = Modifier.weight(1f))
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    } else {
                        if (isMelted) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GoldInputField(
                                    label = "عیار طلا (مثلاً 750، 740)",
                                    value = uiState.caratInput,
                                    onValueChange = { viewModel.onCaratChanged(it) },
                                    trailingIcon = Icons.Default.Diamond,
                                    iconTint = CyanAccent,
                                    visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                                    readOnly = hasInventoryMatch,
                                    onReadOnlyClick = inventoryLockToast,
                                    onDone = { viewModel.calculateNow() },
                                    hideLabelBackground = true,
                                    modifier = Modifier.weight(1f)
                                )

                                GoldInputField(
                                    label = "شماره انگ",
                                    value = uiState.assayNumberInput,
                                    onValueChange = { viewModel.onAssayNumberChanged(it) },
                                    trailingIcon = Icons.Default.FactCheck,
                                    iconTint = GoldPrimary,
                                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
                                    visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                                    readOnly = hasInventoryMatch,
                                    onReadOnlyClick = inventoryLockToast,
                                    onDone = { viewModel.calculateNow() },
                                    hideLabelBackground = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("assay_number_input")
                                )
                            }
                        } else {
                            GoldInputField(
                                label = "عیار طلا (مثلاً 750، 740)",
                                value = uiState.caratInput,
                                onValueChange = { viewModel.onCaratChanged(it) },
                                trailingIcon = Icons.Default.Diamond,
                                iconTint = CyanAccent,
                                visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                                readOnly = hasInventoryMatch,
                                onReadOnlyClick = inventoryLockToast,
                                onDone = { viewModel.calculateNow() },
                                hideLabelBackground = true
                            )
                        }
                    }

                    // نمایش پیام وزن معادل طلای ۷۵۰ (با ۳ رقم اعشار)
                    val weightVal = PersianFormatters.parseAmount(uiState.weightInput)
                    val caratVal = uiState.caratInput.toDoubleOrNull() ?: uiState.carat.toDouble()
                    if (weightVal > 0 && caratVal > 0) {
                        val eqWeight750 = (weightVal * caratVal) / 750.0
                        val formattedEq = String.format(java.util.Locale.US, "%.3f", eqWeight750)
                        val persianWeight = PersianFormatters.toPersianDigits(uiState.weightInput)
                        val persianCarat = PersianFormatters.toPersianDigits(uiState.caratInput)
                        val persianEq = PersianFormatters.toPersianDigits(formattedEq)

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (colors.isDark) Color(0xFF0C2433) else Color(0xFFE0F2FE))
                                    .border(1.dp, if (colors.isDark) CyanAccent.copy(alpha = 0.5f) else Color(0xFF0284C7).copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.Start
                                ) {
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
                                                imageVector = Icons.Default.Info,
                                                contentDescription = null,
                                                tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "وزن معادل طلای ۷۵۰ (۱۸ عیار):",
                                                color = if (colors.isDark) TextSecondary else colors.textSecondary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }

                                        Text(
                                            text = "$persianEq گرم",
                                            color = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = "وزن طلا معادل $persianEq گرم طلای ۷۵۰ است ($persianWeight × $persianCarat ÷ ۷۵۰ = $persianEq)",
                                        color = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                                        fontSize = 11.5.sp,
                                        lineHeight = 17.sp,
                                        textAlign = TextAlign.Start,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // شرح طلا (عنوان در فاکتور) - فقط در حالت عمودی/موبایل (در تبلت لنداسکیپ بالا در کنار نوع طلا قرار دارد)
            if (uiState.isSellerMode && !isLandscapeTablet) {
                val isTitleBlank = uiState.invoiceItemTitleInput.isBlank()
                GoldInputField(
                    label = "شرح طلا (عنوان در فاکتور)",
                    value = uiState.invoiceItemTitleInput,
                    onValueChange = { viewModel.onInvoiceItemTitleChanged(it) },
                    trailingIcon = Icons.Default.ReceiptLong,
                    iconTint = GoldPrimary,
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
                    visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                    barcodeBadge = matchedInventoryItem?.barcode,
                    onClearBarcode = { viewModel.clearScannedBarcode() },
                    isError = isTitleBlank,
                    errorMessage = if (isTitleBlank) "برای افزودن به فاکتور، شرح طلا را وارد کنید" else null,
                    onDone = { viewModel.calculateNow() },
                    hideLabelBackground = true,
                    fieldHeight = 48.dp
                )
            }

            if (isLandscapeTablet) {
                Spacer(modifier = Modifier.weight(1f))
            } else {
                Spacer(modifier = Modifier.height(2.dp))
            }

            // Glowing Calculate Button: "محاسبه کن" (در حالت فروشگاه مخفی است و محاسبه خودکار انجام می‌شود)
            val focusManager = LocalFocusManager.current
            val keyboardController = LocalSoftwareKeyboardController.current
            if (!uiState.isSellerMode) {
                GlowCalculateButton(
                    text = "محاسبه کن",
                    animate = !uiState.isAnyBottomSheetOpen,
                    isScrollingState = isScrollingState,
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        viewModel.calculateNow()
                    }
                )
            }

            if (uiState.isSellerMode) {
                Spacer(modifier = Modifier.height(4.dp))

                val isBuyMode = uiState.invoiceMode == com.example.ui.viewmodel.InvoiceMode.BUY
                val isAddGoldEnabled = uiState.invoiceItemTitleInput.isNotBlank()
                var showScannerModal by remember { mutableStateOf(false) }

                // دکمه تک زرین با عملکرد دوگانه: اسکن بارکد در سمت چپ (فقط در حالت فروش) + اضافه کردن طلا به فاکتور
                val goldItemCount = uiState.invoiceGoldItems.size
                LuxuryGoldAddToInvoiceButton(
                    itemCount = goldItemCount,
                    customTitle = if (isBuyMode) "افزودن طلا به فاکتور خرید" else "اضافه کردن طلا به فاکتور",
                    onScanClick = if (isBuyMode) null else ({ showScannerModal = true }),
                    animate = !uiState.isAnyBottomSheetOpen,
                    enabled = isAddGoldEnabled,
                    isScrollingState = isScrollingState,
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        viewModel.calculateNow()
                        onAddGoldToInvoiceClick()
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                val isHomeCameraOpen = showScannerModal && !isBuyMode
                DisposableEffect(viewModel, isHomeCameraOpen) {
                    if (isHomeCameraOpen) {
                        viewModel.onCameraScannerVisibilityChanged(true)
                    }
                    onDispose {
                        if (isHomeCameraOpen) {
                            viewModel.onCameraScannerVisibilityChanged(false)
                        }
                    }
                }

                if (isHomeCameraOpen) {
                    BarcodeScannerModal(
                        title = "اسکن بارکد برای پر کردن خودکار",
                        subtitle = "بارکد قطعه را در کادر دوربین قرار دهید",
                        onBarcodeScanned = { barcode ->
                            viewModel.populateFieldsFromBarcode(barcode)
                            showScannerModal = false
                        },
                        onDismiss = { showScannerModal = false }
                    )
                }
            }
        }
    }
}

/**
 * نشانگر بسیار کوچک و ایزوله برای نمایش مسلح بودن قابلیت اسکن مستقیم (بدون ادعای اتصال قطعی بلوتوث)
 * و بدون تحمیل Recomposition بر سایر اجزای کارت محاسبه.
 */
@Composable
private fun HomeExternalBarcodeReadyBadge(
    manager: com.example.data.barcode.ExternalBarcodeManager
) {
    val status by manager.uiStatus.collectAsStateWithLifecycle()
    if (!status.config.isArmed) return
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(EmeraldGlow.copy(alpha = 0.14f))
            .border(0.8.dp, EmeraldGlow.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp)
            .testTag("home_external_barcode_ready_badge"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.QrCodeScanner,
            contentDescription = "قابلیت دریافت مستقیم بارکدخوان آماده است",
            tint = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
            modifier = Modifier.size(13.dp)
        )
    }
}

/**
 * Card 2: نتایج محاسبه
 */
@Composable
private fun CalculationResultsCardSection(
    viewModel: GoldCalculatorViewModel,
    onViewDetailsClick: () -> Unit,
    onAddToWalletClick: () -> Unit,
    onAddGoldItemClick: () -> Unit = {},
    onViewInvoiceClick: () -> Unit = {},
    onExportPdfClick: () -> Unit,
    onIssueInvoiceClick: () -> Unit = {},
    isLandscapeTablet: Boolean = false,
    showTabletLandscapeInvoiceItems: Boolean = false,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.calcResultUiState.collectAsStateWithLifecycle()
    val result = uiState.result
    val colors = LocalAppColors.current
    val outerShape = remember { RoundedCornerShape(20.dp) }
    val headerIconShape = remember { RoundedCornerShape(6.dp) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (isLandscapeTablet) 0.dp else 16.dp)
            .graphicsLayer()
            .frostedGlassCard(colors, outerShape, showCornerGoldGlow = colors.isHomeGlassLuxury)
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isLandscapeTablet) Modifier.fillMaxHeight() else Modifier),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: نتایج محاسبه (کاملاً راست‌چین در سمت راست کارت)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(headerIconShape)
                            .background(if (colors.isDark) EmeraldGlow.copy(alpha = 0.15f) else Color(0xFFD1FAE5)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timeline,
                            contentDescription = null,
                            tint = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "نتایج محاسبه",
                        color = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Right
                    )
                }
            }

            // Calculation Result Cards (الان بخرید & الان بفروشید)
            // Card 1 (Top): الان بخرید (Purchase Price) - RTL: Badge & Calculated Number on Right, Arrow on Left
            val cardShape16 = outerShape
            val buyCardGlassBorder = remember(colors.isDark, colors.isGlass) {
                if (!colors.isDark && colors.isGlass) {
                    Brush.verticalGradient(
                        listOf(
                            Color(0xE0BAE6FD),
                            Color(0x907DD3FC),
                            Color(0x5038BDF8)
                        )
                    )
                } else null
            }

            val sellCardGlassBorder = remember(colors.isDark, colors.isGlass) {
                if (!colors.isDark && colors.isGlass) {
                    Brush.verticalGradient(
                        listOf(
                            Color(0xE0A7F3D0),
                            Color(0x906EE7B7),
                            Color(0x5010B981)
                        )
                    )
                } else null
            }

            val buyIconBgBrush = remember(colors.isGlass, colors.isDark) {
                if (colors.isGlass) {
                    if (colors.isDark) {
                        Brush.verticalGradient(
                            listOf(
                                Color(0x660284C7),
                                Color(0x300369A1)
                            )
                        )
                    } else {
                        SolidColor(Color(0xFFE0F2FE))
                    }
                } else if (colors.isDark) {
                    SolidColor(Color(0x330284C7))
                } else {
                    SolidColor(Color(0xFFDCFCE7))
                }
            }
            val buyIconBorderBrush = remember(colors.isGlass, colors.isDark) {
                if (colors.isGlass) {
                    if (colors.isDark) {
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF38BDF8),
                                Color(0x800284C7)
                            )
                        )
                    } else {
                        SolidColor(Color(0xFF0284C7))
                    }
                } else if (colors.isDark) {
                    SolidColor(Color(0x6638BDF8))
                } else {
                    SolidColor(Color(0xFF86EFAC))
                }
            }

            val isStoreModeLayout = uiState.isSellerMode
            val isSellMode = uiState.invoiceMode == com.example.ui.viewmodel.InvoiceMode.SELL
            val isBuyMode = uiState.invoiceMode == com.example.ui.viewmodel.InvoiceMode.BUY

            val showBuyCard = !isStoreModeLayout || isSellMode
            val showSellCard = !isStoreModeLayout || isBuyMode

            val buyCardUseGreenStyle = isStoreModeLayout && isSellMode
            val sellCardUseBlueStyle = isStoreModeLayout && isBuyMode

            val sellIconBgBrush = remember(colors.isGlass, colors.isDark) {
                if (colors.isGlass) {
                    if (colors.isDark) {
                        Brush.verticalGradient(
                            listOf(
                                Color(0x66059669),
                                Color(0x30047857)
                            )
                        )
                    } else {
                        SolidColor(Color(0xFFD1FAE5))
                    }
                } else if (colors.isDark) {
                    SolidColor(BadgeTealBg)
                } else {
                    SolidColor(Color(0xFFFFE4E6))
                }
            }
            val sellIconBorderBrush = remember(colors.isGlass, colors.isDark) {
                if (colors.isGlass) {
                    if (colors.isDark) {
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF34D399),
                                Color(0x80059669)
                            )
                        )
                    } else {
                        SolidColor(Color(0xFF059669))
                    }
                } else if (colors.isDark) {
                    SolidColor(BadgeTealBorder)
                } else {
                    SolidColor(Color(0xFFFDA4AF))
                }
            }

            if (isStoreModeLayout) {
                // در حالت فروشگاه: کارت‌های سود فروشگاه و اجرت ساخت بالای کارت اصلی نمایش داده می‌شوند
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ResultMetricBox(
                        title = "سود فروشگاه",
                        value = result?.let { "${PersianFormatters.formatCurrency(it.profitAmount)} تومان" } ?: "۱۹,۴۷۵,۴۶۰ تومان",
                        badgeColor = BadgeGreenBg,
                        badgeBorder = BadgeGreenBorder,
                        icon = Icons.Default.TrendingUp,
                        modifier = Modifier.weight(1f)
                    )

                    ResultMetricBox(
                        title = "اجرت ساخت",
                        value = result?.let { "${PersianFormatters.formatCurrency(it.wageAmount)} تومان" } ?: "۲۰,۶۰۸,۹۵۲ تومان",
                        badgeColor = BadgePurpleBg,
                        badgeBorder = BadgePurpleBorder,
                        icon = Icons.Default.Percent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (showBuyCard) {
                val resolvedCard1Border = if (buyCardUseGreenStyle) sellCardGlassBorder else buyCardGlassBorder
                val resolvedCard1BadgeBg = if (buyCardUseGreenStyle) sellIconBgBrush else buyIconBgBrush
                val resolvedCard1BadgeBorder = if (buyCardUseGreenStyle) sellIconBorderBrush else buyIconBorderBrush
                val resolvedCard1AccentColor = if (buyCardUseGreenStyle) {
                    if (colors.isDark) Color(0xFF34D399) else Color(0xFF059669)
                } else {
                    if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .frostedGlassCard(
                            colors = colors,
                            shape = cardShape16,
                            borderWidth = if (!colors.isDark && colors.isGlass) 1.1.dp else 1.2.dp,
                            borderBrush = resolvedCard1Border,
                            isInnerCard = true
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Right in RTL: Circular Badge + (Title & Calculated Number)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Circular Badge Icon on the Right
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(resolvedCard1BadgeBg)
                                    .border(
                                        if (colors.isGlass) 1.5.dp else 1.dp,
                                        resolvedCard1BadgeBorder,
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ShoppingCart,
                                    contentDescription = null,
                                    tint = resolvedCard1AccentColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            // Title & Calculated Number aligned to Right
                            Column(
                                horizontalAlignment = Alignment.Start,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = if (isStoreModeLayout) "مبلغ کل فاکتور فروش" else "پرداختی بابت خرید",
                                    color = if (colors.isGlass) (if (colors.isDark) Color(0xFFCBD5E1) else Color(0xFF334155)) else colors.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                SelectionContainer {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = result?.let { PersianFormatters.formatCurrency(it.finalSellPrice) } ?: "۳۰۱,۷۰۴,۷۵۳",
                                            color = resolvedCard1AccentColor,
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = "تومان",
                                            color = if (colors.isGlass) (if (colors.isDark) Color(0xFFA0B3C6) else Color(0xFF475569)) else colors.textSecondary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }

                        // Left in RTL: Indicator arrow (TrendingUp)
                        Icon(
                            imageVector = Icons.Default.TrendingUp,
                            contentDescription = null,
                            tint = resolvedCard1AccentColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Card 2 (Bottom): دریافتی بابت فروش / پرداختی بابت خرید (Sell / Buyback Price)
            if (showSellCard) {
                val resolvedCard2Border = if (sellCardUseBlueStyle) buyCardGlassBorder else sellCardGlassBorder
                val resolvedCard2BadgeBg = if (sellCardUseBlueStyle) buyIconBgBrush else sellIconBgBrush
                val resolvedCard2BadgeBorder = if (sellCardUseBlueStyle) buyIconBorderBrush else sellIconBorderBrush
                val resolvedCard2AccentColor = if (sellCardUseBlueStyle) {
                    if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
                } else {
                    if (colors.isDark) Color(0xFF34D399) else Color(0xFF059669)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .frostedGlassCard(
                            colors = colors,
                            shape = cardShape16,
                            borderWidth = if (!colors.isDark && colors.isGlass) 1.1.dp else 1.2.dp,
                            borderBrush = resolvedCard2Border,
                            isInnerCard = true
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Right in RTL: Circular Badge + (Title & Calculated Number)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(resolvedCard2BadgeBg)
                                    .border(
                                        if (colors.isGlass) 1.5.dp else 1.dp,
                                        resolvedCard2BadgeBorder,
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ShoppingBag,
                                    contentDescription = null,
                                    tint = resolvedCard2AccentColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            // Title & Calculated Number aligned to Right
                            Column(
                                horizontalAlignment = Alignment.Start,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = if (isStoreModeLayout) "پرداختی کل بابت خرید از مشتری" else "دریافتی بابت فروش",
                                    color = if (colors.isGlass) (if (colors.isDark) Color(0xFFCBD5E1) else Color(0xFF334155)) else colors.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                SelectionContainer {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = result?.let { PersianFormatters.formatCurrency(it.finalBuyPrice) } ?: "۲۵۴,۱۷۷,۱۶۱",
                                            color = resolvedCard2AccentColor,
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = "تومان",
                                            color = if (colors.isGlass) (if (colors.isDark) Color(0xFFA0B3C6) else Color(0xFF475569)) else colors.textSecondary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }

                        // Left in RTL: Indicator arrow (TrendingDown)
                        Icon(
                            imageVector = Icons.Default.TrendingDown,
                            contentDescription = null,
                            tint = resolvedCard2AccentColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            if (!isStoreModeLayout) {
                // Compact Row for سود فروشنده (Right) & اجرت ساخت (Left) in previous style
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Right in RTL: سود فروشگاه
                    ResultMetricBox(
                        title = "سود فروشگاه",
                        value = result?.let { "${PersianFormatters.formatCurrency(it.profitAmount)} تومان" } ?: "۱۹,۴۷۵,۴۶۰ تومان",
                        badgeColor = BadgeGreenBg,
                        badgeBorder = BadgeGreenBorder,
                        icon = Icons.Default.TrendingUp,
                        modifier = Modifier.weight(1f)
                    )

                    // Left in RTL: اجرت ساخت
                    ResultMetricBox(
                        title = "اجرت ساخت",
                        value = result?.let { "${PersianFormatters.formatCurrency(it.wageAmount)} تومان" } ?: "۲۰,۶۰۸,۹۵۲ تومان",
                        badgeColor = BadgePurpleBg,
                        badgeBorder = BadgePurpleBorder,
                        icon = Icons.Default.Percent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (isLandscapeTablet && showTabletLandscapeInvoiceItems && isStoreModeLayout) {
                TabletLandscapeInvoiceItemsBox(
                    invoiceGoldItems = uiState.invoiceGoldItems,
                    isBuyMode = isBuyMode,
                    onRemoveItem = { itemId -> viewModel.removeGoldItemFromInvoice(itemId) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .ignoreIntrinsicHeight()
                )
            } else if (isLandscapeTablet) {
                Spacer(modifier = Modifier.weight(1f))
            } else {
                Spacer(modifier = Modifier.height(2.dp))
            }

            // Action Buttons Row: "جزئیات محاسبه" (Right) & "صدور فاکتور" (Left)
            val btnShape12 = remember { RoundedCornerShape(12.dp) }
            val isSeller = uiState.isSellerMode
            val detailsBtnBgBrush = remember(colors.isGlass, colors.isDark, colors.isHomeGlassLuxury, colors.cardElevated) {
                if (colors.isGlass) {
                    if (colors.isDark) {
                        if (colors.isHomeGlassLuxury) {
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xC814161A),
                                    Color(0xD20E1013)
                                )
                            )
                        } else {
                            Brush.verticalGradient(
                                listOf(
                                    Color(0x3500E5B8),
                                    Color(0x18059669)
                                )
                            )
                        }
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color(0xD8FFFFFF),
                                Color(0xB5ECFDF5)
                            )
                        )
                    }
                } else if (colors.isDark) {
                    SolidColor(colors.cardElevated)
                } else {
                    SolidColor(Color(0xFFF0FDF4))
                }
            }
            val detailsBtnBorderBrush = remember(colors.isGlass, colors.isDark, colors.isHomeGlassLuxury) {
                if (colors.isGlass) {
                    if (colors.isDark) {
                        if (colors.isHomeGlassLuxury) {
                            Brush.verticalGradient(
                                listOf(
                                    Color(0x88C4A259),
                                    Color(0x48856D39)
                                )
                            )
                        } else {
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xE000E5B8),
                                    Color(0x70059669)
                                )
                            )
                        }
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFFFFFFFF),
                                Color(0xC034D399)
                            )
                        )
                    }
                } else if (colors.isDark) {
                    SolidColor(EmeraldGlow.copy(alpha = 0.5f))
                } else {
                    SolidColor(Color(0xFF10B981).copy(alpha = 0.6f))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Right Button: جزئیات محاسبه
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(btnShape12)
                        .background(detailsBtnBgBrush)
                        .border(
                            1.2.dp,
                            detailsBtnBorderBrush,
                            btnShape12
                        )
                        .clickable(onClick = onViewDetailsClick)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "جزئیات",
                            color = if (colors.isDark) Color(0xFF00E5B8) else Color(0xFF059669),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Default.FormatListNumbered,
                            contentDescription = null,
                            tint = if (colors.isDark) Color(0xFF00E5B8) else Color(0xFF059669),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                // Left Button: صدور فاکتور (در حالت فروشنده) یا ارسال بصورت PDF (در حالت عادی)
                val isInvoiceExpired = SubscriptionManager.isSubscriptionExpired()
                val isEmptyInvoiceCart = isSeller && uiState.invoiceGoldItemsCount == 0
                val isIssueDisabled = isSeller && (isInvoiceExpired || isEmptyInvoiceCart)
                val context = androidx.compose.ui.platform.LocalContext.current

                val issueBtnBgBrush = remember(isSeller, isIssueDisabled, colors.isGlass, colors.isDark, colors.isHomeGlassLuxury, colors.cardElevated) {
                    if (colors.isHomeGlassLuxury && colors.isGlass && colors.isDark) {
                        if (isSeller && isIssueDisabled) {
                            SolidColor(Color(0xB8111316))
                        } else {
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xC814161A),
                                    Color(0xD20E1013)
                                )
                            )
                        }
                    } else if (isSeller) {
                        if (isIssueDisabled) {
                            if (colors.isGlass) {
                                SolidColor(Color(0x2264748B))
                            } else if (colors.isDark) {
                                SolidColor(Color(0xFF1E293B).copy(alpha = 0.6f))
                            } else {
                                SolidColor(Color(0xFFF1F5F9))
                            }
                        } else if (colors.isGlass) {
                            if (colors.isDark) {
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0x35EAB308),
                                        Color(0x18CA8A04)
                                    )
                                )
                            } else {
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xD8FFFFFF),
                                        Color(0xB5FEF3C7)
                                    )
                                )
                            }
                        } else if (colors.isDark) {
                            SolidColor(colors.cardElevated)
                        } else {
                            SolidColor(Color(0xFFFEF3C7))
                        }
                    } else {
                        if (colors.isGlass) {
                            if (colors.isDark) {
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0x350284C7),
                                        Color(0x180369A1)
                                    )
                                )
                            } else {
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xD8FFFFFF),
                                        Color(0xB5F0F9FF)
                                    )
                                )
                            }
                        } else if (colors.isDark) {
                            SolidColor(colors.cardElevated)
                        } else {
                            SolidColor(Color(0xFFF0F9FF))
                        }
                    }
                }
                val issueBtnBorderBrush = remember(isSeller, isIssueDisabled, colors.isGlass, colors.isDark, colors.isHomeGlassLuxury) {
                    if (colors.isHomeGlassLuxury && colors.isGlass && colors.isDark) {
                        if (isSeller && isIssueDisabled) {
                            SolidColor(Color(0x528A7852))
                        } else {
                            Brush.verticalGradient(
                                listOf(
                                    Color(0x88C4A259),
                                    Color(0x48856D39)
                                )
                            )
                        }
                    } else if (isSeller) {
                        if (isIssueDisabled) {
                            SolidColor(Color(0xFF64748B).copy(alpha = 0.45f))
                        } else if (colors.isGlass) {
                            if (colors.isDark) {
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xE0FACC15),
                                        Color(0x70EAB308)
                                    )
                                )
                            } else {
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFFFFFFFF),
                                        Color(0xC0FACC15)
                                    )
                                )
                            }
                        } else if (colors.isDark) {
                            SolidColor(GoldPrimary.copy(alpha = 0.5f))
                        } else {
                            SolidColor(GoldPrimary.copy(alpha = 0.7f))
                        }
                    } else {
                        if (colors.isGlass) {
                            if (colors.isDark) {
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xE038BDF8),
                                        Color(0x700284C7)
                                    )
                                )
                            } else {
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFFFFFFFF),
                                        Color(0xC038BDF8)
                                    )
                                )
                            }
                        } else if (colors.isDark) {
                            SolidColor(CyanAccent.copy(alpha = 0.5f))
                        } else {
                            SolidColor(Color(0xFF0284C7).copy(alpha = 0.6f))
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(btnShape12)
                        .testTag("issue_invoice_button")
                        .semantics {
                            if (isEmptyInvoiceCart) {
                                disabled()
                            }
                        }
                        .background(issueBtnBgBrush)
                        .border(
                            1.2.dp,
                            issueBtnBorderBrush,
                            btnShape12
                        )
                        .clickable(enabled = !isEmptyInvoiceCart) {
                            if (isSeller) {
                                if (isInvoiceExpired) {
                                    Toast.makeText(context, SubscriptionManager.EXPIRED_MESSAGE, Toast.LENGTH_LONG).show()
                                } else if (!isEmptyInvoiceCart) {
                                    onIssueInvoiceClick()
                                }
                            } else {
                                onExportPdfClick()
                            }
                        }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isSeller) {
                                if (uiState.invoiceMode == com.example.ui.viewmodel.InvoiceMode.BUY) "صدور فاکتور خرید" else "صدور فاکتور"
                            } else "ارسال PDF",
                            color = if (isSeller) {
                                if (isIssueDisabled) {
                                    if (colors.isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
                                } else if (colors.isDark) Color(0xFFFACC15) else Color(0xFFB45309)
                            } else {
                                if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = if (isSeller) {
                                if (isInvoiceExpired) Icons.Default.Lock else Icons.Default.ReceiptLong
                            } else {
                                Icons.Default.PictureAsPdf
                            },
                            contentDescription = null,
                            tint = if (isSeller) {
                                if (isIssueDisabled) {
                                    if (colors.isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
                                } else if (colors.isDark) Color(0xFFFACC15) else Color(0xFFB45309)
                            } else {
                                if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
                            },
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            // Primary Highlight Button: "اضافه کردن فاکتور به دارایی‌های من"
            val actionBtnShape = remember { RoundedCornerShape(14.dp) }
            if (!uiState.isSellerMode) {
                val addToWalletBgBrush = remember(colors.isGlass, colors.isDark) {
                    if (colors.isGlass) {
                        if (colors.isDark) {
                            Brush.verticalGradient(
                                listOf(
                                    Color(0x5500E5B8),
                                    Color(0x25047857)
                                )
                            )
                        } else {
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFF059669),
                                    Color(0xFF047857)
                                )
                            )
                        }
                    } else {
                        Brush.horizontalGradient(
                            colors = listOf(
                                EmeraldPrimary,
                                Color(0xFF047857)
                            )
                        )
                    }
                }
                val addToWalletGlassBorderBrush = remember(colors.isGlass, colors.isDark) {
                    if (colors.isGlass) {
                        if (colors.isDark) {
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xB500E5B8),
                                    Color(0x4000E5B8)
                                )
                            )
                        } else {
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFFFFFFFF),
                                    Color(0x8034D399)
                                )
                            )
                        }
                    } else null
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(actionBtnShape)
                        .background(addToWalletBgBrush)
                        .then(
                            if (addToWalletGlassBorderBrush != null) {
                                Modifier.border(
                                    1.2.dp,
                                    addToWalletGlassBorderBrush,
                                    actionBtnShape
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clickable(onClick = onAddToWalletClick)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BookmarkAdd,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = "اضافه کردن فاکتور به دارایی‌های من",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Card 3: داشبورد بازار با جستجوی نمادها
 */
@Composable
private fun MarketDashboardSection(
    viewModel: GoldCalculatorViewModel,
    activeAlertCount: Int = 0,
    isPaused: Boolean = false,
    isScrollingState: State<Boolean>? = null,
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.marketDashboardUiState.collectAsStateWithLifecycle()
    val searchQuery = uiState.marketSearchQuery
    val selectedCategory = uiState.selectedMarketCategoryFilter
    val onSearchQueryChange: (String) -> Unit = remember(viewModel) { { viewModel.onMarketSearchQueryChanged(it) } }
    val onCategorySelect: (String) -> Unit = remember(viewModel) { { viewModel.setMarketCategoryFilter(it) } }
    val onItemClick: (MarketItem) -> Unit = remember(viewModel) { { item -> viewModel.onMarketItemClick(item) } }
    val onHeaderClick: () -> Unit = remember(viewModel) { { viewModel.setMarketStatusSheetOpen(true) } }
    val onAlertClick: () -> Unit = remember(viewModel) { { viewModel.setAlertsSheetOpen(true) } }
    val onRefreshClick: () -> Unit = remember(viewModel) { { viewModel.refreshMarketPricesManual() } }

    val filteredItems = remember(searchQuery, selectedCategory, uiState.marketItems) {
        // فیلتر کردن نمادهای پنهان که هنوز قیمتی از API برای آن‌ها دریافت نشده است (قیمت صفر یا نامعتبر)
        var items = uiState.marketItems.filter { item ->
            val info = MarketSymbols.ALL_SYMBOLS.find { it.key == item.symbolKey || it.key == item.id }
            if (info?.isHiddenUntilLive == true) {
                item.price > 0.0 && (item.status == PriceStatus.VALID || item.status == PriceStatus.STALE)
            } else {
                item.price > 0.0 || (info?.defaultPrice ?: 0.0) > 0.0
            }
        }
        if (selectedCategory == "طلا و سکه") {
            items = items.filter { item ->
                val info = MarketSymbols.ALL_SYMBOLS.find { it.key == item.symbolKey || it.key == item.id }
                info?.category == SymbolCategory.GOLD_AND_COIN ||
                        item.symbolKey in listOf("gold18", "gold24", "mesghal", "coin", "bahar", "nim", "rob", "geram", "ons", "abshodeh", "sekkeh", "gerami", "gold_18k", "gold_24k", "full_coin", "bahar_coin", "half_coin", "quarter_coin", "gerami_coin", "gold_melted")
            }
        } else if (selectedCategory == "ارزها") {
            items = items.filter { item ->
                val info = MarketSymbols.ALL_SYMBOLS.find { it.key == item.symbolKey || it.key == item.id }
                info?.category == SymbolCategory.CURRENCY ||
                        item.symbolKey in listOf("dollar", "usd", "eur", "euro", "aed", "dirham", "try", "lira", "pond", "yuan", "rubl", "dinar", "gbp", "cny", "rub", "iqd", "cad", "aud")
            }
        } else if (selectedCategory == "کالاها") {
            items = items.filter { item ->
                val info = MarketSymbols.ALL_SYMBOLS.find { it.key == item.symbolKey || it.key == item.id }
                info?.category == SymbolCategory.COMMODITY ||
                        item.symbolKey in listOf("bourse", "silver_ons", "silver999", "silver", "oil")
            }
        } else if (selectedCategory == "کریپتو") {
            items = items.filter { item ->
                val info = MarketSymbols.ALL_SYMBOLS.find { it.key == item.symbolKey || it.key == item.id }
                info?.category == SymbolCategory.CRYPTO ||
                        item.symbolKey in listOf("bitcoin", "btc", "ethereum", "eth", "tether", "usdt", "xaut")
            }
        }

        if (searchQuery.isBlank()) {
            items
        } else {
            items.filter {
                it.title.contains(searchQuery.trim(), ignoreCase = true) ||
                        it.priceFormatted.contains(searchQuery.trim()) ||
                        it.symbolKey.contains(searchQuery.trim(), ignoreCase = true)
            }
        }
    }

    val colors = LocalAppColors.current
    val alarmShape = remember { RoundedCornerShape(10.dp) }

    val alarmAndSearchControls: @Composable () -> Unit = {
        // Button to open alert manager
        Box(
            modifier = Modifier
                .height(36.dp)
                .testTag("market_alarm_button")
                .clip(alarmShape)
                .then(
                    if (colors.isGlass) {
                        Modifier
                            .background(colors.glassCardBrush())
                            .border(1.dp, colors.glassBorderBrush(), alarmShape)
                    } else {
                        Modifier
                            .background(colors.cardElevated)
                            .border(
                                1.dp,
                                if (activeAlertCount > 0) (if (colors.isDark) EmeraldGlow else Color(0xFF059669)) else colors.cardBorder,
                                alarmShape
                            )
                    }
                )
                .clickable(onClick = onAlertClick)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = "آلارم‌ها",
                    tint = if (activeAlertCount > 0) GoldLight else colors.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (activeAlertCount > 0) "آلارم (${PersianFormatters.toPersianDigits(activeAlertCount.toString())})" else "آلارم",
                    color = if (activeAlertCount > 0) (if (colors.isDark) EmeraldGlow else Color(0xFF047857)) else colors.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Search box
        Box(
            modifier = Modifier
                .width(135.dp)
                .height(36.dp)
                .testTag("market_search_box")
                .clip(alarmShape)
                .then(
                    if (colors.isGlass) {
                        Modifier
                            .background(colors.glassCardBrush())
                            .border(1.dp, colors.glassBorderBrush(), alarmShape)
                    } else {
                        Modifier
                            .background(colors.inputBackground)
                            .border(1.dp, colors.inputBorder, alarmShape)
                    }
                )
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "جستجو",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(14.dp)
                )

                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    textStyle = TextStyle(
                        color = colors.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Start
                    ),
                    singleLine = true,
                    cursorBrush = SolidColor(if (colors.isDark) EmeraldGlow else Color(0xFF059669)),
                    modifier = Modifier.weight(1f),
                    decorationBox = { innerTextField ->
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "جستجوی نماد...",
                                color = colors.textSecondary.copy(alpha = 0.6f),
                                fontSize = 10.5.sp
                            )
                        }
                        innerTextField()
                    }
                )

                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "پاک کردن",
                        tint = colors.textSecondary,
                        modifier = Modifier
                            .size(13.dp)
                            .clickable { onSearchQueryChange("") }
                    )
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .graphicsLayer()
    ) {
        // Section Header Row: داشبورد بازار (Right) & در حالت عمودی دکمه مدیریت آلارم + باکس جستجو
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Right in RTL: داشبورد وضعیت بازار + Icon
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onHeaderClick)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "وضعیت و داشبورد بازار",
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.Default.Timeline,
                    contentDescription = null,
                    tint = if (colors.isDark) EmeraldGlow else Color(0xFF059669),
                    modifier = Modifier.size(19.dp)
                )
            }

            // Left in RTL (فقط در حالت عمودی): Alarm button & Search box
            if (!isLandscape) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    alarmAndSearchControls()
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Category filter chips and live 30-sec status
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Category chips
            val chipShape = remember { RoundedCornerShape(8.dp) }
            val selectedChipBgBrush = remember(colors.isGlass, colors.isDark) {
                if (colors.isGlass) {
                    Brush.verticalGradient(
                        listOf(
                            Color(0x5000E5B8),
                            Color(0x2000E5B8)
                        )
                    )
                } else if (colors.isDark) {
                    SolidColor(EmeraldGlow.copy(alpha = 0.15f))
                } else {
                    SolidColor(Color(0xFFD1FAE5))
                }
            }
            val unselectedChipBgBrush = remember(colors.isGlass, colors.cardElevated) {
                if (colors.isGlass) {
                    Brush.verticalGradient(
                        listOf(
                            Color(0x28FFFFFF),
                            Color(0x0EFFFFFF)
                        )
                    )
                } else {
                    SolidColor(colors.cardElevated)
                }
            }
            val selectedChipBorderBrush = remember(colors.isGlass, colors.isDark) {
                if (colors.isGlass) {
                    Brush.verticalGradient(
                        listOf(
                            Color(0xB000E5B8),
                            Color(0x4500E5B8)
                        )
                    )
                } else if (colors.isDark) {
                    SolidColor(EmeraldGlow)
                } else {
                    SolidColor(Color(0xFF059669))
                }
            }
            val unselectedChipBorderBrush = remember(colors.isGlass, colors.isHomeGlassLuxury, colors.cardBorder) {
                if (colors.isGlass) {
                    if (colors.isHomeGlassLuxury) {
                        Brush.verticalGradient(
                            listOf(
                                Color(0x66B59758),
                                Color(0x287A6438)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color(0x80FFFFFF),
                                Color(0x20FFFFFF)
                            )
                        )
                    }
                } else {
                    SolidColor(colors.cardBorder)
                }
            }
            val marketCategories = remember { listOf("همه", "طلا و سکه", "ارزها", "کالاها", "کریپتو") }
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                marketCategories.forEach { cat ->
                    val isSelected = selectedCategory == cat
                    Box(
                        modifier = Modifier
                            .clip(chipShape)
                            .background(if (isSelected) selectedChipBgBrush else unselectedChipBgBrush)
                            .border(
                                1.dp,
                                if (isSelected) selectedChipBorderBrush else unselectedChipBorderBrush,
                                chipShape
                            )
                            .clickable { onCategorySelect(cat) }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = cat,
                            color = if (isSelected) (if (colors.isDark) EmeraldGlow else Color(0xFF047857)) else colors.textSecondary,
                            fontSize = 10.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            // Live update indicator (Clickable for manual refresh)
            val isOnlineLive = uiState.isNetworkConnected && uiState.isMarketLive && uiState.lastMarketUpdateTime.isNotEmpty()
            val todayDateFormatted = remember { PersianFormatters.getTodayShamsiDayAndMonth() }
            val timeDisplay = if (uiState.lastMarketUpdateTime.isNotEmpty()) {
                PersianFormatters.formatTimeWithoutSeconds(uiState.lastMarketUpdateTime)
            } else ""
            val statusColor = when {
                uiState.isMarketUpdating -> GoldLight
                isOnlineLive -> if (colors.isDark) EmeraldGlow else Color(0xFF059669)
                else -> Color(0xFFEF4444)
            }
            val statusBg = when {
                uiState.isMarketUpdating -> if (colors.isDark) Color(0xCC261F0E) else Color(0xCCFEF3C7)
                isOnlineLive -> if (colors.isDark) Color(0xCC0E251E) else Color(0xCCDCFCE7)
                else -> if (colors.isDark) Color(0xCC281212) else Color(0xCCFEE2E2)
            }
            val statusBorder = when {
                uiState.isMarketUpdating -> GoldLight.copy(alpha = 0.6f)
                isOnlineLive -> (if (colors.isDark) EmeraldGlow else Color(0xFF059669)).copy(alpha = 0.5f)
                else -> Color(0xFFEF4444).copy(alpha = 0.5f)
            }

            val statusShape = chipShape
            val statusBgBrush = remember(colors.isGlass, colors.isDark, colors.isHomeGlassLuxury, statusBg) {
                if (colors.isGlass) {
                    if (colors.isDark) {
                        if (colors.isHomeGlassLuxury) {
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xD016181C),
                                    Color(0xD80E1013)
                                )
                            )
                        } else {
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xCC1E3A5F),
                                    Color(0xCC0F2231)
                                )
                            )
                        }
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color(0xCCFFFFFF),
                                Color(0xCCEDF7F1)
                            )
                        )
                    }
                } else {
                    SolidColor(statusBg)
                }
            }
            val statusBorderBrush = remember(colors.isGlass, colors.isDark, colors.isHomeGlassLuxury, statusBorder) {
                if (colors.isGlass) {
                    if (colors.isDark) {
                        if (colors.isHomeGlassLuxury) {
                            Brush.verticalGradient(
                                listOf(
                                    Color(0x88C4A259),
                                    Color(0x458A703B)
                                )
                            )
                        } else {
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xB0A5E1FA),
                                    Color(0x5038BDF8)
                                )
                            )
                        }
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color(0xB0BAE6FD),
                                Color(0x607DD3FC)
                            )
                        )
                    }
                } else {
                    SolidColor(statusBorder)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .testTag("market_status_date_time_badge")
                        .clip(statusShape)
                        .background(statusBgBrush)
                        .border(
                            1.dp,
                            statusBorderBrush,
                            statusShape
                        )
                        .clickable(onClick = onRefreshClick)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(statusColor, CircleShape)
                        )
                        val displayDate = uiState.lastMarketUpdateDateLabel.ifBlank { todayDateFormatted }
                        Text(
                            text = when {
                                uiState.isMarketUpdating -> "در حال دریافت..."
                                isOnlineLive -> " $displayDate - $timeDisplay"
                                uiState.hasCachedMarketPrices && timeDisplay.isNotEmpty() -> "آفلاین • کش: $displayDate - $timeDisplay"
                                uiState.hasCachedMarketPrices -> "آفلاین • کش: $displayDate"
                                else -> "آفلاین (به‌روزرسانی: $displayDate)"
                            },
                            color = statusColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "بروزرسانی قیمت‌ها",
                            tint = statusColor,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }

                if (isLandscape) {
                    alarmAndSearchControls()
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Horizontal Scrolling Market Cards
        if (filteredItems.isEmpty()) {
            val emptyCardShape = remember { RoundedCornerShape(16.dp) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(90.dp)
                    .frostedGlassCard(colors, emptyCardShape)
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "نمادی با این عنوان یافت نشد",
                    color = colors.textSecondary,
                    fontSize = 12.5.sp
                )
            }
        } else {
            val isLooping = filteredItems.size > 1
            val virtualCount = if (isLooping) 60_000 else filteredItems.size
            val initialIndex = remember(isLooping, filteredItems.size) {
                if (isLooping) (30_000 / filteredItems.size) * filteredItems.size else 0
            }
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)

            val context = LocalContext.current
            val haptic = LocalHapticFeedback.current
            val density = LocalDensity.current
            val scrollSpeedPixelsPerSec = remember(density) { with(density) { 70.dp.toPx() } }
            val vibrator = remember(context) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                        vm?.defaultVibrator
                    } else {
                        @Suppress("DEPRECATION")
                        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    }
                } catch (_: Exception) {
                    null
                }
            }
            var isUserTouching by remember { mutableStateOf(false) }
            var lastTouchLiftNanos by remember { mutableLongStateOf(0L) }
            var isTickerVisibleInViewport by remember { mutableStateOf(true) }

            // Lifecycle-Aware: Pause auto-scrolling when app is in background or screen is off (PERF-17)
            val lifecycleOwner = LocalLifecycleOwner.current
            var isAppInForeground by remember(lifecycleOwner) {
                mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isAppInForeground = true
                        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> isAppInForeground = false
                        else -> {}
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            // Auto-scroll loop: smooth continuous crawl synchronized with display VSync,
            // strictly paused when stopped/backgrounded, obscured by a sheet, or scrolled off-screen.
            val canRunTicker = isLooping && !uiState.isAnyBottomSheetOpen && !isPaused && isAppInForeground && isTickerVisibleInViewport
            LaunchedEffect(canRunTicker, filteredItems.size) {
                if (!canRunTicker) return@LaunchedEffect
                delay(800L)

                while (isActive) {
                    val nowNanos = System.nanoTime()
                    val touchCooldownActive = lastTouchLiftNanos > 0L && (nowNanos - lastTouchLiftNanos < 3_000_000_000L)
                    if (isScrollingState?.value == true || isUserTouching || touchCooldownActive) {
                        delay(200L)
                        continue
                    }

                    try {
                        listState.scroll(MutatePriority.Default) {
                            var lastFrameNanos = 0L
                            while (isActive) {
                                if (isScrollingState?.value == true || isUserTouching) break

                                withFrameNanos { currentFrameNanos ->
                                    if (lastFrameNanos == 0L) {
                                        lastFrameNanos = currentFrameNanos
                                        return@withFrameNanos
                                    }
                                    val dtSeconds = (currentFrameNanos - lastFrameNanos) / 1_000_000_000f
                                    lastFrameNanos = currentFrameNanos

                                    if (dtSeconds in 0.0005f..0.04f) {
                                        scrollBy(scrollSpeedPixelsPerSec * dtSeconds)
                                    }
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        if (!isActive) throw e
                        lastTouchLiftNanos = System.nanoTime()
                        delay(400L)
                    } catch (_: Exception) {
                        if (!isActive) break
                        delay(400L)
                    }
                }
            }

            LazyRow(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        val bounds = coords.boundsInWindow()
                        val visible = coords.isAttached && bounds.height > 1f && bounds.width > 1f
                        if (isTickerVisibleInViewport != visible) {
                            isTickerVisibleInViewport = visible
                        }
                    }
                    .graphicsLayer {
                        clip = false
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val anyDown = event.changes.any { it.pressed }
                                if (anyDown) {
                                    if (!isUserTouching) {
                                        try {
                                            if (vibrator != null && vibrator.hasVibrator()) {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                                    vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
                                                } else {
                                                    @Suppress("DEPRECATION")
                                                    vibrator.vibrate(35L)
                                                }
                                            } else {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                        } catch (_: Exception) {}
                                    }
                                    isUserTouching = true
                                } else {
                                    if (isUserTouching) {
                                        isUserTouching = false
                                        lastTouchLiftNanos = System.nanoTime()
                                    }
                                }
                            }
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(end = 4.dp)
            ) {
                if (isLooping) {
                    items(
                        count = virtualCount,
                        contentType = { "market_dashboard_card" }
                    ) { index ->
                        val item = filteredItems[index % filteredItems.size]
                        MarketDashboardCard(
                            item = item,
                            onClick = { onItemClick(item) },
                            showIllustration = uiState.isShowMarketItemIllustrations
                        )
                    }
                } else {
                    items(
                        items = filteredItems,
                        key = { it.id },
                        contentType = { "market_dashboard_card" }
                    ) { item ->
                        MarketDashboardCard(
                            item = item,
                            onClick = { onItemClick(item) },
                            showIllustration = uiState.isShowMarketItemIllustrations
                        )
                    }
                }
            }
        }
    }
}

/**
 * Quick Action Center (4 circular buttons)
 */
@Composable
private fun QuickActionCenterSection(
    onChequeManagementClick: () -> Unit,
    onYieldCalculatorClick: () -> Unit,
    onBankCalculatorClick: () -> Unit,
    onPredictionClick: () -> Unit,
    onCurrencyConvertClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val quickActionShape = remember { RoundedCornerShape(22.dp) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .graphicsLayer()
            .frostedGlassCard(colors, quickActionShape, showCornerGoldGlow = colors.isHomeGlassLuxury)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Button 1 (Right in RTL): مدیریت چک
            QuickActionCircle(
                title = "مدیریت چک",
                icon = Icons.Default.FactCheck,
                onClick = onChequeManagementClick
            )

            // Button 2 (در کنار مدیریت چک): محاسبه بازدهی
            QuickActionCircle(
                title = "محاسبه بازدهی",
                icon = Icons.Default.TrendingUp,
                onClick = onYieldCalculatorClick
            )

            // Button 3: محاسبه بانکی
            QuickActionCircle(
                title = "محاسبه بانکی",
                icon = Icons.Default.AccountBalance,
                onClick = onBankCalculatorClick
            )

            // Button 4: پیش‌بینی نماد
            QuickActionCircle(
                title = "پیش‌بینی نماد",
                icon = Icons.Default.Assessment,
                onClick = onPredictionClick
            )

            // Button 5 (Left in RTL): تبدیل ارز
            QuickActionCircle(
                title = "تبدیل ارز",
                icon = Icons.Default.CurrencyExchange,
                onClick = onCurrencyConvertClick
            )
        }
    }
}

