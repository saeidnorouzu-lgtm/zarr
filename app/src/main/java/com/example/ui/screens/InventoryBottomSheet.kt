@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens

import android.app.Activity
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.mutableIntStateOf
import com.example.data.preferences.LabelType
import com.example.data.preferences.LabelPrintConfig
import com.example.data.preferences.LabelPrintPreferences
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.MoveToInbox
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.util.InventoryReportUtil
import com.example.data.util.InventoryValuationGenerationGuard
import com.example.data.util.InventoryValuationResult
import com.example.data.util.InventoryValuationStatus
import com.example.data.util.InventoryValuationUtil
import com.example.data.util.ShareUtil
import com.example.ui.components.IngotWeightSpinner
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.text.SimpleDateFormat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PostAdd
import androidx.compose.material.icons.filled.PublishedWithChanges
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.CheckCircle
import com.example.data.db.GoldItemEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.CoinType
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.util.GoldBarcodeUtil
import com.example.data.util.InventoryActiveViewSnapshot
import com.example.data.util.InventoryEditHistoryKey
import com.example.data.util.InventoryListProcessor
import com.example.data.util.InventoryProtectionKey
import com.example.data.util.InventoryProtectionSnapshot
import com.example.data.util.InventoryStatsSnapshot
import com.example.data.util.InventoryStockChecker
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import com.example.ui.components.BarcodeScannerModal
import com.example.ui.components.ProductImageViewerDialog
import com.example.ui.components.ProductThumbnailImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.ui.components.CalculatedNetWeightBanner
import com.example.ui.components.DualCalculationSummaryCard
import com.example.ui.components.GoldInputField
import com.example.ui.components.GoldQuantityInputField
import com.example.ui.components.ParsianWeightSpinner
import com.example.ui.components.ThousandsSeparatorVisualTransformation
import com.example.ui.components.InventoryGlobalHistoryDialog
import com.example.ui.components.InventoryPartHistoryDialog
import com.example.ui.components.ModelKardexDialog
import com.example.ui.components.PdfExportHelper
import com.example.ui.components.PersianFormatters
import com.example.ui.components.ProcessReturnedGoldItemDialog
import com.example.ui.components.RestockGoldItemDialog
import com.example.ui.components.validateGoldForm
import androidx.compose.ui.focus.FocusRequester
import com.example.ui.theme.LocalAppColors
import com.example.ui.viewmodel.GoldCalculatorViewModel
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Info

import androidx.compose.material.icons.filled.LocalFireDepartment
import com.example.data.db.MeltBatchEntity
import com.example.ui.components.BatchMeltReturnedGoldDialog
import com.example.ui.components.CompleteMeltingDialog

private val GoldPrimary = Color(0xFFD4AF37)
private val GoldLight = Color(0xFFFCD34D)
private val EmeraldGlow = Color(0xFF10B981)
private val AmberWarn = Color(0xFFF59E0B)
private val MeltFireOrange = Color(0xFFF97316)
private val ModernBlueBorder = Color(0xFF8AB4F8)
private val ModernBlue = Color(0xFF3B82F6)
private val CyanAccent = Color(0xFF06B6D4)

data class MasterInventoryGroup(
    val familyId: Long,
    val rootItem: GoldItemEntity,
    val batches: List<GoldItemEntity>,
    val activeBatches: List<GoldItemEntity>,
    val totalAvailableQuantity: Int,
    val totalAvailableGrossWeight: Double,
    val totalAvailableNetWeight: Double,
    val totalAvailableStoneWeight: Double,
    val hasReturnedItem: Boolean,
    val hasInSaleItem: Boolean,
    val hasInRepairItem: Boolean = false,
    val hasInMeltingItem: Boolean = false,
    val isAllSold: Boolean,
    val masterStatus: String,
    val primaryBarcode: String,
    val isModelActive: Boolean = true,
    val totalFamilyBatchCount: Int = batches.size
)


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryBottomSheet(
    viewModel: GoldCalculatorViewModel,
    systemBottomInset: Dp = 0.dp,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val rawInventory by viewModel.inventoryFlow.collectAsStateWithLifecycle(initialValue = null)
    val allInventory = rawInventory ?: emptyList()
    val invoiceDbInvalidationTick by viewModel.salesInvoicesInvalidationFlow.collectAsStateWithLifecycle(initialValue = 0L)
    val allMeltBatches by viewModel.meltBatchesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true
    )

    var showAddItemDialog by remember { mutableStateOf(false) }
    var showManageCategoriesDialog by remember { mutableStateOf(false) }
    var showScannerForLookup by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showStocktakingDialog by remember { mutableStateOf(false) }
    var showBatchMeltDialog by remember { mutableStateOf(false) }
    var itemForCompleteMelting by remember { mutableStateOf<GoldItemEntity?>(null) }
    var selectedItemForBarcodeView by remember { mutableStateOf<GoldItemEntity?>(null) }
    var itemToDelete by remember { mutableStateOf<GoldItemEntity?>(null) }
    var itemToCancelMelting by remember { mutableStateOf<GoldItemEntity?>(null) }
    var itemToEdit by remember { mutableStateOf<GoldItemEntity?>(null) }
    var fullScreenProductImage by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var batchToEditPart by remember { mutableStateOf<GoldItemEntity?>(null) }
    var blockedEditPartMessage by remember { mutableStateOf<String?>(null) }
    val openEditForBatch: (GoldItemEntity) -> Unit = { targetBatch ->
        when (val decision = InventoryStockChecker.checkBatchPartEditPermission(targetBatch)) {
            InventoryStockChecker.EditDecision.Allowed -> batchToEditPart = targetBatch
            is InventoryStockChecker.EditDecision.Blocked -> blockedEditPartMessage = decision.reason
        }
    }
    var batchSelectGroup by remember { mutableStateOf<MasterInventoryGroup?>(null) }
    var batchSelectAction by remember { mutableStateOf<String?>(null) }
    var itemForInvoiceHistory by remember { mutableStateOf<GoldItemEntity?>(null) }
    var invoiceHistoryIncludeFamily by remember { mutableStateOf(false) }
    var itemToRestock by remember { mutableStateOf<GoldItemEntity?>(null) }
    var itemForKardex by remember { mutableStateOf<GoldItemEntity?>(null) }
    var batchForHistory by remember { mutableStateOf<Pair<GoldItemEntity, Int>?>(null) }
    var itemToProcessReturn by remember { mutableStateOf<GoldItemEntity?>(null) }
    var isGroupedByModelView by remember { mutableStateOf(false) }
    var manufacturers by remember { mutableStateOf(listOf("تهران", "اصفهان", "یزد", "تبریز", "مشهد", "کارگاه تابان", "طلاسازی آریا", "متفرقه")) }

    val isImeVisible = WindowInsets.isImeVisible
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val realNavBarBottomDp = remember(density) {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
        val windowInsets = activity?.window?.decorView?.let { ViewCompat.getRootWindowInsets(it) }
        val bottomPx = windowInsets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
        if (bottomPx > 0) {
            with(density) { bottomPx.toDp() }
        } else {
            0.dp
        }
    }
    val effectiveNavBarInset = maxOf(systemBottomInset, navBottom, realNavBarBottomDp).let { if (it > 0.dp) it else 48.dp }

    var selectedCategoryFilter by remember { mutableStateOf("همه") }

    // جستجوی متنی با Debounce (۲۲۰ میلی‌ثانیه)؛ اسکن مستقیم بارکد یا پاک‌سازی بدون تاخیر (۰ میلی‌ثانیه) اعمال می‌شود (PERF-10)
    var immediateBarcodeQuery by remember { mutableStateOf<String?>(null) }
    var effectiveSearchQuery by remember { mutableStateOf(uiState.inventorySearchQuery) }

    LaunchedEffect(uiState.inventorySearchQuery) {
        val currentQuery = uiState.inventorySearchQuery
        if (currentQuery.isBlank() || currentQuery == immediateBarcodeQuery) {
            effectiveSearchQuery = currentQuery
            if (currentQuery == immediateBarcodeQuery) {
                immediateBarcodeQuery = null
            }
        } else {
            delay(220L)
            effectiveSearchQuery = currentQuery
        }
    }

    // پشتیبانی امن از اسکن مستقیم بارکدخوان خارجی فقط در نمای اصلی جستجوی انبار (بدون دیالوگ/تغییر موجودی)
    val isInventoryDirectLookupReady = !showAddItemDialog &&
        !showManageCategoriesDialog &&
        !showScannerForLookup &&
        !showReportDialog &&
        !showStocktakingDialog &&
        !showBatchMeltDialog &&
        itemForCompleteMelting == null &&
        selectedItemForBarcodeView == null &&
        itemToDelete == null &&
        itemToCancelMelting == null &&
        itemToEdit == null &&
        fullScreenProductImage == null &&
        batchToEditPart == null &&
        blockedEditPartMessage == null &&
        batchSelectGroup == null &&
        itemForInvoiceHistory == null &&
        itemToRestock == null &&
        itemForKardex == null &&
        batchForHistory == null &&
        itemToProcessReturn == null

    androidx.compose.runtime.DisposableEffect(viewModel, showScannerForLookup) {
        if (showScannerForLookup) {
            viewModel.onCameraScannerVisibilityChanged(true)
        }
        onDispose {
            if (showScannerForLookup) {
                viewModel.onCameraScannerVisibilityChanged(false)
            }
        }
    }

    androidx.compose.runtime.DisposableEffect(viewModel, isInventoryDirectLookupReady) {
        if (isInventoryDirectLookupReady) {
            viewModel.registerInventoryLookupDirectScanContext(ready = true) { scannedBarcode ->
                val trimmed = scannedBarcode.trim()
                if (trimmed.isNotBlank()) {
                    immediateBarcodeQuery = trimmed
                    viewModel.setInventorySearchQuery(trimmed)
                }
            }
        } else {
            viewModel.registerInventoryLookupDirectScanContext(ready = false, handler = null)
        }
        onDispose {
            viewModel.registerInventoryLookupDirectScanContext(ready = false, handler = null)
        }
    }

    // محاسبه منحصراً نمای فعال انبار (تفکیک پارت‌ها یا Master List) روی Dispatchers.Default با لغو نتایج قدیمی (Stale)
    var activeViewSnapshot by remember {
        mutableStateOf(InventoryActiveViewSnapshot(isDetailedPartView = isGroupedByModelView))
    }
    var isComputingInventoryView by remember { mutableStateOf(allInventory.isNotEmpty()) }

    LaunchedEffect(
        allInventory,
        effectiveSearchQuery,
        uiState.inventoryStatusFilter,
        uiState.inventoryLocationFilter,
        selectedCategoryFilter,
        isGroupedByModelView
    ) {
        isComputingInventoryView = true
        activeViewSnapshot = InventoryListProcessor.computeActiveViewAsync(
            allInventory = allInventory,
            searchQuery = effectiveSearchQuery,
            statusFilter = uiState.inventoryStatusFilter,
            locationFilter = uiState.inventoryLocationFilter,
            categoryFilter = selectedCategoryFilter,
            isDetailedPartView = isGroupedByModelView
        )
        isComputingInventoryView = false
    }

    val filteredItems = activeViewSnapshot.filteredItems
    val filteredMasterGroups = activeViewSnapshot.filteredMasterGroups

    // محاسبه تک‌گذری آمارهای انبار و شمارنده‌های دسته‌بندی روی Dispatchers.Default (بدون مسدود کردن Main Thread)
    var statsSnapshot by remember { mutableStateOf(InventoryStatsSnapshot()) }
    var hasComputedInventoryStats by remember { mutableStateOf(false) }
    LaunchedEffect(
        rawInventory,
        uiState.inventoryStatusFilter,
        uiState.inventoryLocationFilter,
        uiState.inventoryCategories
    ) {
        val loadedInventory = rawInventory ?: return@LaunchedEffect
        statsSnapshot = InventoryListProcessor.computeStatsAsync(
            allInventory = loadedInventory,
            statusFilter = uiState.inventoryStatusFilter,
            locationFilter = uiState.inventoryLocationFilter,
            categories = uiState.inventoryCategories
        )
        hasComputedInventoryStats = true
    }

    // محاسبه O(N + M) اقلام داخل سبد فروش و مسدودیت حذف به صورت صفحه‌بندی‌شده بدون بارگذاری ۵۰٬۰۰۰ فاکتور در Compose State
    val currentProtectionKey = remember(allInventory, uiState.invoiceGoldItems, invoiceDbInvalidationTick) {
        com.example.data.util.InventoryTargetedProtectionKey(
            allInventory = allInventory,
            activeInvoiceCartItems = uiState.invoiceGoldItems,
            invoiceDbInvalidationTick = invoiceDbInvalidationTick
        )
    }
    var protectionSnapshot by remember { mutableStateOf(InventoryProtectionSnapshot()) }
    var validatedProtectionKey by remember { mutableStateOf<com.example.data.util.InventoryTargetedProtectionKey?>(null) }
    LaunchedEffect(currentProtectionKey) {
        val result = viewModel.computeInventoryProtectionSetsTargeted(
            allInventory = currentProtectionKey.allInventory,
            activeCartItems = currentProtectionKey.activeInvoiceCartItems
        )
        protectionSnapshot = result
        validatedProtectionKey = currentProtectionKey
    }
    val isProtectionReadyForCurrentState = validatedProtectionKey == currentProtectionKey

    val physicallyPresentItems = statsSnapshot.physicallyPresentItems
    val inactiveCount = statsSnapshot.inactiveCount
    val inactiveUnitCount = statsSnapshot.inactiveUnitCount
    val returnedCount = statsSnapshot.returnedCount
    val returnedUnitCount = statsSnapshot.returnedUnitCount
    val inMeltingCount = statsSnapshot.inMeltingCount
    val inMeltingUnitCount = statsSnapshot.inMeltingUnitCount
    val inCartItemIds = if (isProtectionReadyForCurrentState) protectionSnapshot.inCartItemIds else emptySet()
    val blockedDeleteItemIds = protectionSnapshot.blockedDeleteItemIds
    val availableCount = statsSnapshot.availableCount
    val inRepairCount = statsSnapshot.inRepairCount
    val soldCount = statsSnapshot.soldCount
    val allStatusUnitCount = statsSnapshot.allStatusUnitCount
    val categoryAllCount = statsSnapshot.categoryAllCount
    val categoryCounts = statsSnapshot.categoryCounts
    val availableWeight = statsSnapshot.availableWeight
    // ارزش‌گذاری ایمن و غیرهم‌زمان موجودی انبار روی Dispatchers.Default صرفاً با قیمت‌های واقعی نمادها
    // (بدون وابستگی به ورودی دستی ماشین‌حساب، بدون نرخ فرضی و با محافظت در برابر بازنویسی نتیجه قدیمی)
    val valuationGenerationGuard = remember { InventoryValuationGenerationGuard() }
    var valuationFreshnessTick by remember { mutableStateOf(0L) }
    var inventoryValuation by remember {
        mutableStateOf(
            InventoryValuationResult(
                status = InventoryValuationStatus.LOADING,
                totalValueToman = null,
                pricedItemCount = 0,
                unpricedItemCount = 0,
                totalItemCount = 0,
                pricedUnitCount = 0,
                unpricedUnitCount = 0,
                totalUnitCount = 0,
                usesStalePrice = false,
                oldestEffectiveTimestampMs = null,
                newestEffectiveTimestampMs = null
            )
        )
    }
    LaunchedEffect(
        physicallyPresentItems,
        uiState.marketItems,
        uiState.isMarketPricesLoadedFromDb,
        hasComputedInventoryStats,
        valuationFreshnessTick
    ) {
        valuationGenerationGuard.computeIfLatest(
            compute = {
                InventoryValuationUtil.calculateValuation(
                    physicallyPresentItems = physicallyPresentItems,
                    marketItems = uiState.marketItems,
                    isMarketPricesLoaded = uiState.isMarketPricesLoadedFromDb,
                    isInventoryStatsReady = hasComputedInventoryStats
                )
            },
            onCommit = { latestResult ->
                inventoryValuation = latestResult
            }
        )
    }
    // در صورت باز ماندن صفحه و گذر از مرز تازگی ۲ ساعته، وضعیت زنده به‌طور خودکار به کش/قدیمی بازبینی می‌شود
    val oldestLiveTimestampForExpiry = if (
        inventoryValuation.hasPricedValue &&
        !inventoryValuation.usesStalePrice &&
        inventoryValuation.oldestEffectiveTimestampMs != null
    ) {
        inventoryValuation.oldestEffectiveTimestampMs
    } else {
        null
    }
    LaunchedEffect(oldestLiveTimestampForExpiry) {
        if (oldestLiveTimestampForExpiry != null) {
            val remainingMs = (
                oldestLiveTimestampForExpiry +
                    GoldCalculatorViewModel.FRESHNESS_LIMIT_MS -
                    System.currentTimeMillis()
                ).coerceAtLeast(1_000L)
            kotlinx.coroutines.delay(remainingMs)
            valuationFreshnessTick++
        }
    }

    val historyExportController = com.example.data.util.rememberDocumentExportController()

    Dialog(
        onDismissRequest = {
            // عدم بسته شدن در صورت کلیک روی رمپ خارج بوم - فقط با دکمه بستن و back بسته‌شود
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler {
            if (isImeVisible) {
                keyboardController?.hide()
                focusManager.clearFocus()
            } else {
                onDismiss()
            }
        }

        com.example.ui.components.ExternalBarcodeDialogWindowHook(enabled = true)

        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.75f))
                    .statusBarsPadding()
                    .padding(
                        start = 8.dp,
                        end = 8.dp,
                        top = 10.dp,
                        bottom = maxOf(effectiveNavBarInset + 36.dp, 76.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (colors.isDark) Color(0xFF0C1722) else Color(0xFFFAF8F4)
                    ),
                    border = BorderStroke(1.2.dp, GoldPrimary.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding()
                    ) {
                        // سربرگ فشرده و مدرن انبار
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 4.dp),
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
                            .clip(CircleShape)
                            .background(GoldPrimary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Text(
                        text = "مدیریت انبار طلا",
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    // نشان تعداد کل اقلام
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.cardElevated)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${PersianFormatters.toPersianDigits(availableCount.toString())} قطعه",
                            color = GoldPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = { showManageCategoriesDialog = true },
                        modifier = Modifier
                            .size(32.dp)
                            .background(colors.cardElevated, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Category,
                            contentDescription = "دسته‌بندی‌ها",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(32.dp)
                            .background(colors.cardElevated, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "بستن",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // روبان فشرده آمار کلیدی موجودی انبار (ارتفاع بسیار بهینه با نمایش شفاف وضعیت ارزش‌گذاری)
            InventoryStatsSummaryBanner(
                availableCount = availableCount,
                availableWeight = availableWeight,
                valuation = inventoryValuation,
                colors = colors
            )

            // سطر ۴ عملیات اصلی انبار در یک ردیف فشرده یکپارچه
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = { showAddItemDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.weight(1f).height(36.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.Black, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("+ ورود", color = Color.Black, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { showScannerForLookup = true },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                    border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.weight(1f).height(36.dp)
                ) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("استعلام", color = GoldPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { showStocktakingDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                    border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.85f)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier.weight(1.15f).height(36.dp)
                ) {
                    Icon(Icons.Default.Assessment, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("انبارگردانی", color = AmberWarn, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { showReportDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                    border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.8f)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.weight(1f).height(36.dp)
                ) {
                    Icon(Icons.Default.TableChart, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("گزارش", color = GoldPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            // نوار عملیات ذوب تجمیعی مرجوعی‌ها و وضعیت بوته‌های در حال ذوب (نمایش هوشمند هنگام وجود کالا)
            if (returnedCount > 0 || inMeltingCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (returnedCount > 0) {
                        Button(
                            onClick = { showBatchMeltDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MeltFireOrange),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                        ) {
                            Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "ذوب تجمیعی مرجوعی‌ها (${PersianFormatters.toPersianDigits(returnedCount.toString())} قلم)",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (inMeltingCount > 0) {
                        OutlinedButton(
                            onClick = { viewModel.setInventoryStatusFilter(GoldItemEntity.STATUS_IN_MELTING) },
                            border = BorderStroke(1.dp, MeltFireOrange.copy(alpha = 0.85f)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(if (returnedCount > 0) 0.78f else 1f)
                                .height(34.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MeltFireOrange, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "در حال ذوب: ${PersianFormatters.toPersianDigits(inMeltingCount.toString())} بوته",
                                color = MeltFireOrange,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // فیلد جستجوی انبار به همراه قابلیت باز شدن خودکار لیست دسته‌بندی‌ها با کلیک یا فوکوس
            // فیلد جستجوی انبار با آیکون اسکن بارکد، ارتفاع مناسب و بدون بریدگی متون
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.inventorySearchQuery,
                    onValueChange = { viewModel.setInventorySearchQuery(it) },
                    placeholder = {
                        Text(
                            text = if (selectedCategoryFilter != "همه") "جستجو در «$selectedCategoryFilter» با نام یا بارکد..." else "جستجو در انبار با نام، عنوان یا کد بارکد...",
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    ),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "جستجو",
                            tint = if (uiState.inventorySearchQuery.isNotBlank()) GoldPrimary else colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            if (selectedCategoryFilter != "همه") {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(GoldPrimary.copy(alpha = 0.22f))
                                        .clickable { selectedCategoryFilter = "همه" }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = selectedCategoryFilter,
                                            fontSize = 10.sp,
                                            color = GoldPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "حذف فیلتر دسته",
                                            tint = GoldPrimary,
                                            modifier = Modifier.size(10.dp)
                                        )
                                    }
                                }
                            }
                            if (uiState.inventorySearchQuery.isNotBlank()) {
                                IconButton(
                                    onClick = { viewModel.setInventorySearchQuery("") },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "پاک‌سازی",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                            // آیکون اسکن مستقیم بارکد در تکست‌باکس جستجو
                            IconButton(
                                onClick = { showScannerForLookup = true },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCodeScanner,
                                    contentDescription = "اسکن بارکد کالا جهت جستجو",
                                    tint = GoldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoldPrimary,
                        unfocusedBorderColor = if (selectedCategoryFilter != "همه") GoldPrimary.copy(alpha = 0.65f) else colors.cardBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedContainerColor = colors.cardElevated.copy(alpha = 0.4f),
                        unfocusedContainerColor = colors.cardElevated.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                )
            }

            // نوار افقی دسته‌بندی‌ها (دسترسی دائم، قابل انتخاب و فیلتر کردن لیست)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = selectedCategoryFilter == "همه",
                    onClick = { selectedCategoryFilter = "همه" },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Category,
                            contentDescription = null,
                            tint = if (selectedCategoryFilter == "همه") GoldPrimary else colors.textSecondary,
                            modifier = Modifier.size(12.dp)
                        )
                    },
                    label = {
                        Text(
                            text = "همه (${PersianFormatters.toPersianDigits(categoryAllCount.toString())})",
                            fontSize = 10.5.sp,
                            fontWeight = if (selectedCategoryFilter == "همه") FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = GoldPrimary.copy(alpha = 0.25f),
                        selectedLabelColor = GoldPrimary,
                        containerColor = colors.cardElevated,
                        labelColor = colors.textSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selectedCategoryFilter == "همه",
                        borderColor = if (selectedCategoryFilter == "همه") GoldPrimary else colors.cardBorder
                    )
                )

                uiState.inventoryCategories.forEach { cat ->
                    val count = categoryCounts[cat] ?: 0
                    val isSelected = selectedCategoryFilter == cat
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedCategoryFilter = if (isSelected) "همه" else cat
                        },
                        label = {
                            Text(
                                text = "$cat (${PersianFormatters.toPersianDigits(count.toString())})",
                                fontSize = 10.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = GoldPrimary.copy(alpha = 0.25f),
                            selectedLabelColor = GoldPrimary,
                            containerColor = colors.cardElevated,
                            labelColor = colors.textSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = if (isSelected) GoldPrimary else colors.cardBorder
                        )
                    )
                }
            }

            // نوار فیلتر یکپارچه تک‌سطری (ادغام منوی موقعیت و چیپ‌های وضعیت در ۱ سطر کم‌ارتفاع)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // منوی انتخاب موقعیت فیزیکی (ویترین، گاوصندوق، کارگاه...)
                var showLocationMenu by remember { mutableStateOf(false) }
                Box {
                    FilterChip(
                        selected = uiState.inventoryLocationFilter != "همه",
                        onClick = { showLocationMenu = true },
                        leadingIcon = {
                            Icon(Icons.Default.MoveToInbox, contentDescription = null, tint = ModernBlue, modifier = Modifier.size(13.dp))
                        },
                        trailingIcon = {
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = ModernBlue, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text(
                                text = "موقعیت: ${uiState.inventoryLocationFilter}",
                                fontSize = 11.sp,
                                fontWeight = if (uiState.inventoryLocationFilter != "همه") FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ModernBlue.copy(alpha = 0.22f),
                            selectedLabelColor = ModernBlue,
                            containerColor = colors.cardElevated,
                            labelColor = colors.textSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = uiState.inventoryLocationFilter != "همه",
                            borderColor = if (uiState.inventoryLocationFilter != "همه") ModernBlue else colors.cardBorder
                        )
                    )

                    DropdownMenu(
                        expanded = showLocationMenu,
                        onDismissRequest = { showLocationMenu = false },
                        containerColor = colors.cardElevated
                    ) {
                        fun matchesStatusForLocationMenu(item: GoldItemEntity): Boolean {
                            return InventoryListProcessor.matchesInventoryStatusFilter(item, uiState.inventoryStatusFilter) &&
                                InventoryListProcessor.itemMatchesCategory(item, selectedCategoryFilter)
                        }
                        listOf(
                            "همه" to allInventory
                                .filter { matchesStatusForLocationMenu(it) }
                                .sumOf { InventoryStockChecker.resolveInventoryUnitCount(it) },
                            GoldItemEntity.LOCATION_SHOWCASE to allInventory
                                .filter { it.location == GoldItemEntity.LOCATION_SHOWCASE && matchesStatusForLocationMenu(it) }
                                .sumOf { InventoryStockChecker.resolveInventoryUnitCount(it) },
                            GoldItemEntity.LOCATION_SAFE to allInventory
                                .filter { it.location == GoldItemEntity.LOCATION_SAFE && matchesStatusForLocationMenu(it) }
                                .sumOf { InventoryStockChecker.resolveInventoryUnitCount(it) },
                            GoldItemEntity.LOCATION_WORKSHOP to allInventory
                                .filter { it.location == GoldItemEntity.LOCATION_WORKSHOP && matchesStatusForLocationMenu(it) }
                                .sumOf { InventoryStockChecker.resolveInventoryUnitCount(it) },
                            GoldItemEntity.LOCATION_BACKSTOCK to allInventory
                                .filter { it.location == GoldItemEntity.LOCATION_BACKSTOCK && matchesStatusForLocationMenu(it) }
                                .sumOf { InventoryStockChecker.resolveInventoryUnitCount(it) }
                        ).forEach { (locLabel, count) ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = locLabel,
                                            fontWeight = if (uiState.inventoryLocationFilter == locLabel) FontWeight.Bold else FontWeight.Normal,
                                            color = if (uiState.inventoryLocationFilter == locLabel) ModernBlue else colors.textPrimary,
                                            fontSize = 12.sp
                                        )
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Text(
                                            text = "${PersianFormatters.toPersianDigits(count.toString())} عدد",
                                            fontSize = 11.sp,
                                            color = colors.textSecondary
                                        )
                                    }
                                },
                                onClick = {
                                    viewModel.setInventoryLocationFilter(locLabel)
                                    showLocationMenu = false
                                }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.width(1.dp).height(20.dp).background(colors.cardBorder))

                // چیپ‌های فیلتر وضعیت در همان سطر
                buildList {
                    add("موجود" to availableCount)
                    add("همه" to allStatusUnitCount)
                    if (inactiveCount > 0 || uiState.inventoryStatusFilter == "غیرفعال") {
                        add("غیرفعال" to inactiveUnitCount)
                    }
                    if (returnedCount > 0 || uiState.inventoryStatusFilter == "مرجوعی") {
                        add("مرجوعی" to returnedUnitCount)
                    }
                    if (inMeltingCount > 0 || uiState.inventoryStatusFilter == GoldItemEntity.STATUS_IN_MELTING) {
                        add(GoldItemEntity.STATUS_IN_MELTING to inMeltingUnitCount)
                    }
                    if (inRepairCount > 0 || uiState.inventoryStatusFilter == "در دست تعمیر") {
                        add(GoldItemEntity.STATUS_IN_REPAIR to inRepairCount)
                    }
                    add("فروخته شده" to soldCount)
                }.forEach { (label, count) ->
                    val isSelected = uiState.inventoryStatusFilter == label
                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.setInventoryStatusFilter(label) },
                        label = {
                            Text(
                                text = "$label (${PersianFormatters.toPersianDigits(count.toString())})",
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = GoldPrimary.copy(alpha = 0.2f),
                            selectedLabelColor = GoldPrimary,
                            containerColor = colors.cardElevated,
                            labelColor = colors.textSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = if (isSelected) GoldPrimary else colors.cardBorder
                        )
                    )
                }

                Box(modifier = Modifier.width(1.dp).height(20.dp).background(colors.cardBorder))

                // چیپ سوییچ نمای تجمیعی مدل‌ها (کارتکس)
                FilterChip(
                    selected = isGroupedByModelView,
                    onClick = { isGroupedByModelView = !isGroupedByModelView },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = null,
                            tint = if (isGroupedByModelView) EmeraldGlow else colors.textSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                    },
                    label = {
                        Text(
                            text = if (isGroupedByModelView) "نمای تفکیک پارت‌ها ✓" else "لیست اصلی تجمیعی (Master List)",
                            fontSize = 11.sp,
                            fontWeight = if (isGroupedByModelView) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldGlow.copy(alpha = 0.22f),
                        selectedLabelColor = EmeraldGlow,
                        containerColor = colors.cardElevated,
                        labelColor = colors.textSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isGroupedByModelView,
                        borderColor = if (isGroupedByModelView) EmeraldGlow else colors.cardBorder
                    )
                )
            }

            // لیست اقلام انبار
            val isEmptyList = if (isGroupedByModelView) filteredItems.isEmpty() else filteredMasterGroups.isEmpty()
            if (isComputingInventoryView && isEmptyList && allInventory.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = effectiveNavBarInset),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = GoldPrimary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(30.dp)
                    )
                }
            } else if (isEmptyList) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = effectiveNavBarInset),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = null,
                            tint = colors.textSecondary.copy(alpha = 0.4f),
                            modifier = Modifier.size(54.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (uiState.inventorySearchQuery.isNotBlank()) "قطعه‌ای با این مشخصات یافت نشد" else "هنوز قطعه‌ای در انبار ثبت نشده است",
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                        if (allInventory.isEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { showAddItemDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                            ) {
                                Text("ثبت اولین قطعه طلا", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else if (isGroupedByModelView) {
                // نمای تفکیک تمام پارت‌ها با بارکدهای مجزا
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = 6.dp,
                        bottom = 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredItems, key = { it.id }) { item ->
                        InventoryItemCard(
                            item = item,
                            isInActiveCart = item.id in inCartItemIds || item.status == GoldItemEntity.STATUS_IN_SALE,
                            isDeleteBlocked = InventoryListProcessor.resolveFailSafeDeleteBlocked(
                                itemId = item.id,
                                currentKey = currentProtectionKey,
                                validatedKey = validatedProtectionKey,
                                snapshot = protectionSnapshot
                            ),
                            isDeleteProtectionPending = !isProtectionReadyForCurrentState,
                            onShowBarcode = { selectedItemForBarcodeView = item },
                            onEdit = { itemToEdit = item },
                            onDelete = { if (isProtectionReadyForCurrentState) itemToDelete = item },
                            onChangeLocation = { newLoc -> viewModel.updateInventoryItemLocation(item.id, newLoc) },
                            onViewInvoices = {
                                invoiceHistoryIncludeFamily = false
                                itemForInvoiceHistory = item
                            },
                            onRestock = { itemToRestock = item },
                            onViewKardex = { itemForKardex = item },
                            onProcessReturned = { itemToProcessReturn = item },
                            onCompleteMelting = { itemForCompleteMelting = item },
                            onCancelMelting = { itemToCancelMelting = item },
                            onOpenFullImage = { uri, title, subtitle ->
                                fullScreenProductImage = Triple(uri, title, subtitle)
                            }
                        )
                    }
                }
            } else {
                // لیست اصلی آیتم‌های انبار (Master List)
                // جلوگیری از تکرار ردیف: هر Parent ID دقیقا یک ردیف دارد و جمع کل موجودی (تعداد و وزن تمام پارت‌ها) را نشان می‌دهد
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = 6.dp,
                        bottom = 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredMasterGroups, key = { it.familyId }) { group ->
                        MasterInventoryItemCard(
                            group = group,
                            inCartItemIds = inCartItemIds,
                            blockedDeleteItemIds = blockedDeleteItemIds,
                            isDeleteProtectionPending = !isProtectionReadyForCurrentState,
                            onShowBarcode = {
                                if (group.batches.size == 1) {
                                    selectedItemForBarcodeView = group.batches.first()
                                } else {
                                    batchSelectGroup = group
                                    batchSelectAction = "BARCODE"
                                }
                            },
                            onEdit = {
                                when {
                                    group.batches.size == 1 && group.totalFamilyBatchCount > 1 -> {
                                        // فیلتر فعال دقیقاً روی یک پارت خاص از مدل چندپارتی است
                                        openEditForBatch(group.batches.first())
                                    }
                                    group.batches.size == 1 -> {
                                        itemToEdit = group.batches.first()
                                    }
                                    else -> {
                                        // مدل چند پارت دارد: نمایش دیالوگ انتخاب پارت به جای ویرایش کورکورانه
                                        batchSelectGroup = group
                                        batchSelectAction = "EDIT"
                                    }
                                }
                            },
                            onDelete = {
                                if (!isProtectionReadyForCurrentState) return@MasterInventoryItemCard
                                if (group.batches.size == 1) {
                                    // حذف مستقیم تک‌پارت منطبق با فیلتر جاری (بدون هدف‌گیری اشتباه پارت ریشه)
                                    itemToDelete = group.batches.first()
                                } else {
                                    // مدل چند پارت دارد: نمایش دیالوگ انتخاب پارت به جای حذف کورکورانه ریشه
                                    batchSelectGroup = group
                                    batchSelectAction = "DELETE"
                                }
                            },
                            onViewInvoices = {
                                invoiceHistoryIncludeFamily = true
                                itemForInvoiceHistory = if (group.batches.size == 1) group.batches.first() else group.rootItem
                            },
                            onRestock = {
                                itemToRestock = group.rootItem
                            },
                            onViewKardex = { itemForKardex = group.rootItem },
                            onProcessReturned = {
                                itemToProcessReturn = group.batches.firstOrNull { it.status == GoldItemEntity.STATUS_RETURNED } ?: group.rootItem
                            },
                            onCompleteMelting = {
                                itemForCompleteMelting = group.batches.firstOrNull { it.status == GoldItemEntity.STATUS_IN_MELTING } ?: group.rootItem
                            },
                            onCancelMelting = {
                                itemToCancelMelting = group.batches.firstOrNull { it.status == GoldItemEntity.STATUS_IN_MELTING } ?: group.rootItem
                            },
                            onEditBatch = { batch -> openEditForBatch(batch) },
                            onDeleteBatch = { batch -> if (isProtectionReadyForCurrentState) itemToDelete = batch },
                            onShowBatchBarcode = { batch -> selectedItemForBarcodeView = batch },
                            onOpenFullImage = { uri, title, subtitle ->
                                fullScreenProductImage = Triple(uri, title, subtitle)
                            }
                        )
                    }
                }
            }
        }
    }

    val allExistingBarcodes = remember(allInventory) {
        allInventory.flatMap { GoldBarcodeUtil.resolveAllBatchBarcodes(it) }.toSet()
    }
    val nextModelId = remember(allInventory) {
        (allInventory.maxOfOrNull { it.id } ?: 0L) + 1L
    }

    // دیالوگ ثبت قطعه جدید
    if (showAddItemDialog) {
        AddGoldItemDialog(
            categories = uiState.inventoryCategories,
            nextModelId = nextModelId,
            existingBarcodes = allExistingBarcodes,
            onOpenManageCategories = { showManageCategoriesDialog = true },
            onDismiss = { showAddItemDialog = false },
            onSaveToInventory = { category, title, goldType, weight, carat, stoneWeight, wagePercent, wageAmount, purchasePrice, profitPercent, quantity, accessories, location, customBarcode, notes, imageUri, meltingFee, burnedExpense, assayNumber, purchaseWagePercent, purchaseTaxPercent ->
                viewModel.addInventoryItem(
                    category = category,
                    title = title,
                    goldType = goldType,
                    weight = weight,
                    carat = carat,
                    stoneWeight = stoneWeight,
                    wagePercent = wagePercent,
                    wageAmount = wageAmount,
                    purchasePricePerGram = purchasePrice,
                    customBarcode = customBarcode,
                    notes = notes,
                    imageUri = imageUri,
                    profitPercent = profitPercent,
                    quantity = quantity,
                    accessories = accessories,
                    location = location,
                    meltingFee = meltingFee,
                    burnedExpense = burnedExpense,
                    assayNumber = assayNumber,
                    purchaseWagePercent = purchaseWagePercent,
                    purchaseTaxPercent = purchaseTaxPercent
                )
            },
            onSaveAndPrint = { category, title, goldType, weight, carat, stoneWeight, wagePercent, wageAmount, purchasePrice, profitPercent, quantity, accessories, location, customBarcode, notes, imageUri, meltingFee, burnedExpense, assayNumber, purchaseWagePercent, purchaseTaxPercent ->
                viewModel.addInventoryItem(
                    category = category,
                    title = title,
                    goldType = goldType,
                    weight = weight,
                    carat = carat,
                    stoneWeight = stoneWeight,
                    wagePercent = wagePercent,
                    wageAmount = wageAmount,
                    purchasePricePerGram = purchasePrice,
                    customBarcode = customBarcode,
                    notes = notes,
                    imageUri = imageUri,
                    profitPercent = profitPercent,
                    quantity = quantity,
                    accessories = accessories,
                    location = location,
                    meltingFee = meltingFee,
                    burnedExpense = burnedExpense,
                    assayNumber = assayNumber,
                    purchaseWagePercent = purchaseWagePercent,
                    purchaseTaxPercent = purchaseTaxPercent
                )
                showAddItemDialog = false
                val generatedBc = customBarcode?.let { GoldBarcodeUtil.normalizeBarcodeToken(it) }?.takeIf { it.isNotBlank() }
                    ?: GoldBarcodeUtil.generateStructuredBarcode(
                        category = category,
                        title = title,
                        parentId = nextModelId,
                        partNumber = 1,
                        existingBarcodes = allExistingBarcodes
                    )
                val generatedSerialsStr = if (GoldBarcodeUtil.isPackagedSerialCategory(goldType, title, generatedBc)) {
                    GoldBarcodeUtil.serializeSerialList(
                        GoldBarcodeUtil.generateBatchSerialList(generatedBc, quantity)
                    )
                } else ""
                val dummyItem = GoldItemEntity(
                    barcode = generatedBc,
                    serialBarcodes = generatedSerialsStr,
                    title = title.ifBlank { category },
                    goldType = goldType,
                    weight = weight,
                    carat = carat,
                    stoneWeight = stoneWeight,
                    netWeight = (weight - stoneWeight).coerceAtLeast(0.0),
                    wagePercent = wagePercent,
                    profitPercent = profitPercent,
                    quantity = quantity,
                    accessories = accessories,
                    location = location,
                    notes = notes,
                    imageUri = imageUri,
                    meltingFee = meltingFee,
                    burnedExpense = burnedExpense,
                    assayNumber = assayNumber
                )
                selectedItemForBarcodeView = dummyItem
            }
        )
    }

    // دیالوگ مدیریت دسته‌بندی‌ها
    if (showManageCategoriesDialog) {
        ManageCategoriesDialog(
            categories = uiState.inventoryCategories,
            onAddCategory = { viewModel.addInventoryCategory(it) },
            onDeleteCategory = { viewModel.deleteInventoryCategory(it) },
            onRenameCategory = { oldName, newName -> viewModel.renameInventoryCategory(oldName, newName) },
            onReorderCategories = { viewModel.reorderInventoryCategories(it) },
            onDismiss = { showManageCategoriesDialog = false }
        )
    }

    // مودال اسکنر بارکد برای استعلام (بای‌پس ۰ میلی‌ثانیه بدون انتظار دیبانس تایپ)
    if (showScannerForLookup) {
        BarcodeScannerModal(
            title = "استعلام و جستجوی قطعه در انبار",
            subtitle = "بارکد قطعه را در کادر دوربین قرار دهید",
            onBarcodeScanned = { barcode ->
                val trimmed = barcode.trim()
                immediateBarcodeQuery = trimmed
                viewModel.setInventorySearchQuery(trimmed)
                showScannerForLookup = false
            },
            onDismiss = { showScannerForLookup = false }
        )
    }

    // دیالوگ پیش‌نمایش بارکد و چاپ لیبل دم‌موشی
    if (selectedItemForBarcodeView != null) {
        BarcodePreviewDialog(
            item = selectedItemForBarcodeView!!,
            onDismiss = { selectedItemForBarcodeView = null }
        )
    }

    // دیالوگ گزارش جامع انبار، تحلیل فروش و چاپ (PDF / اکسل)
    if (showReportDialog) {
        InventoryReportDialog(
            viewModel = viewModel,
            onDismiss = { showReportDialog = false }
        )
    }

    // دیالوگ انبارگردانی و مغایرت‌گیری سریع با بارکدخوان
    if (showStocktakingDialog) {
        StocktakingAuditDialog(
            viewModel = viewModel,
            allInventory = allInventory,
            onDismiss = { showStocktakingDialog = false }
        )
    }

    // دیالوگ ویرایش مشخصات مدل اصلی (عکس، دسته‌بندی، عنوان مدل، سازنده، توضیحات)
    if (itemToEdit != null) {
        val targetModel = itemToEdit!!
        val targetFamilyId = remember(targetModel) {
            if (targetModel.parentId > 0L) targetModel.parentId else targetModel.id
        }
        val targetFamilyBatches = remember(targetFamilyId, allInventory) {
            allInventory.filter { (if (it.parentId > 0L) it.parentId else it.id) == targetFamilyId }
        }
        val batchesForHistoryCheck = remember(targetFamilyBatches, targetModel) {
            targetFamilyBatches.ifEmpty { listOf(targetModel) }
        }
        // بررسی هدفمند تاریخچه فاکتور مدل خارج از Main Thread با رفتار Fail-Safe روی بارگذاری اولیه و هر تغییر کلید
        val historyCheckKey = remember(targetModel, batchesForHistoryCheck, invoiceDbInvalidationTick) {
            Triple(targetModel, batchesForHistoryCheck, invoiceDbInvalidationTick)
        }
        var historyValidation by remember {
            mutableStateOf<Pair<Triple<GoldItemEntity, List<GoldItemEntity>, Long>, Boolean>?>(null)
        }
        LaunchedEffect(historyCheckKey) {
            historyValidation = null
            val resolved = viewModel.checkModelFamilyHasInvoiceHistory(historyCheckKey.second)
            historyValidation = historyCheckKey to resolved
        }
        val hasInvoiceHistoryForModel = if (historyValidation?.first == historyCheckKey) {
            historyValidation?.second ?: true
        } else {
            true
        }

        val initialModelActive = remember(targetFamilyBatches, targetModel) {
            if (targetFamilyBatches.isNotEmpty()) targetFamilyBatches.any { it.isActive } else targetModel.isActive
        }
        val isModelInActiveSaleCart = remember(targetFamilyBatches, targetModel, uiState.invoiceGoldItems) {
            val batchesToCheck = targetFamilyBatches.ifEmpty { listOf(targetModel) }
            batchesToCheck.any { it.status == GoldItemEntity.STATUS_IN_SALE } ||
                uiState.invoiceGoldItems.any { cartItem ->
                    batchesToCheck.any { batch -> cartItem.containsAnyBatchMatch(batch) }
                }
        }

        EditGoldItemDialog(
            item = targetModel,
            categories = uiState.inventoryCategories,
            manufacturers = manufacturers,
            hasInvoiceHistory = hasInvoiceHistoryForModel,
            familyId = targetFamilyId,
            familyPartCount = targetFamilyBatches.size.coerceAtLeast(1),
            initialIsActive = initialModelActive,
            isInActiveSaleCart = isModelInActiveSaleCart,
            onDismiss = { itemToEdit = null },
            onOpenManageCategories = { showManageCategoriesDialog = true },
            onSave = { newTitle, newCategory, newMfg, newNotes, newImageUri, newIsActive, newCarat, newUnitWeight ->
                val combinedNotes = buildString {
                    if (newMfg.isNotBlank()) append("سازنده: ${newMfg.trim()}")
                    if (newNotes.isNotBlank()) {
                        if (isNotEmpty()) append(" | ")
                        append(newNotes.trim())
                    }
                }
                viewModel.updateModelFamilyDetails(
                    rootItem = targetModel,
                    newTitle = newTitle,
                    newImageUri = newImageUri,
                    newCategory = newCategory,
                    newNotes = combinedNotes,
                    isActive = newIsActive,
                    newCarat = newCarat,
                    newUnitWeight = newUnitWeight,
                    hasInvoiceHistoryHint = hasInvoiceHistoryForModel
                )
                itemToEdit = null
            }
        )
    }

    // دیالوگ انتخاب پارت هنگام کلیک روی حذف، ویرایش یا بارکد مدل‌های چندپارتی
    if (batchSelectGroup != null && batchSelectAction != null) {
        val targetGroup = batchSelectGroup!!
        val actionMode = batchSelectAction!!
        val dialogTitle = when (actionMode) {
            "DELETE" -> "انتخاب پارت جهت حذف"
            "EDIT" -> "انتخاب پارت جهت ویرایش"
            else -> "انتخاب پارت جهت نمایش بارکد"
        }
        val accentColor = when (actionMode) {
            "DELETE" -> Color(0xFFEF4444)
            "EDIT" -> GoldPrimary
            else -> ModernBlue
        }
        AlertDialog(
            onDismissRequest = {
                batchSelectGroup = null
                batchSelectAction = null
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = when (actionMode) {
                            "DELETE" -> Icons.Default.Delete
                            "EDIT" -> Icons.Default.Edit
                            else -> Icons.Default.QrCode
                        },
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = dialogTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = colors.textPrimary
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "مدل «${targetGroup.rootItem.title}» دارای ${PersianFormatters.toPersianDigits(targetGroup.batches.size.toString())} پارت است. پارت مورد نظر را انتخاب کنید:",
                        fontSize = 11.5.sp,
                        color = colors.textSecondary
                    )
                    targetGroup.batches.forEachIndexed { idx, batch ->
                        val partNumberText = PersianFormatters.toPersianDigits((idx + 1).toString())
                        val weightText = PersianFormatters.formatWeight(batch.netWeight)
                        val qtyText = PersianFormatters.toPersianDigits(
                            InventoryStockChecker.resolveInventoryUnitCount(batch).toString()
                        )
                        val isBankCoinBatch = InventoryStockChecker.isStandardBankCoin(batch) && batch.netWeight <= 0.001
                        val weightTextOrType = if (isBankCoinBatch) "عددی (سکه بانکی)" else "$weightText گرم"
                        val isLockedForEdit = actionMode == "EDIT" &&
                            InventoryStockChecker.checkBatchPartEditPermission(batch) is InventoryStockChecker.EditDecision.Blocked
                        Card(
                            onClick = {
                                val selectedAction = actionMode
                                batchSelectGroup = null
                                batchSelectAction = null
                                when (selectedAction) {
                                    "DELETE" -> itemToDelete = batch
                                    "EDIT" -> openEditForBatch(batch)
                                    else -> selectedItemForBarcodeView = batch
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isLockedForEdit) colors.cardBackground else colors.cardElevated
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isLockedForEdit) colors.cardBorder.copy(alpha = 0.6f)
                                else accentColor.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "پارت $partNumberText: بارکد ${batch.barcode} • $weightTextOrType • ${batch.location}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isLockedForEdit) colors.textSecondary else colors.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val selectBatchStatusColor = when (batch.status) {
                                        GoldItemEntity.STATUS_AVAILABLE -> EmeraldGlow
                                        GoldItemEntity.STATUS_RETURNED -> Color(0xFFEF4444)
                                        GoldItemEntity.STATUS_IN_MELTING -> MeltFireOrange
                                        GoldItemEntity.STATUS_IN_REPAIR, GoldItemEntity.STATUS_IN_SALE -> AmberWarn
                                        GoldItemEntity.STATUS_SOLD, GoldItemEntity.STATUS_MELTED -> colors.textSecondary
                                        else -> colors.textSecondary
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(selectBatchStatusColor.copy(alpha = 0.14f))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(text = batch.status, fontSize = 9.5.sp, color = selectBatchStatusColor, fontWeight = FontWeight.Bold)
                                    }
                                    if (isLockedForEdit) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(colors.cardBorder.copy(alpha = 0.35f))
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = "قفل (غیرقابل ویرایش)",
                                                fontSize = 9.sp,
                                                color = colors.textSecondary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    val batchWageText = if (batch.wagePercent > 0) " • اجرت: ${PersianFormatters.formatPercent(batch.wagePercent)}" else ""
                                    val caratAndWageText = if (isBankCoinBatch) "" else " • عیار: ${PersianFormatters.toPersianDigits(batch.carat.toString())}$batchWageText"
                                    Text(
                                        text = "تعداد: $qtyText عدد$caratAndWageText",
                                        fontSize = 10.sp,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    if (actionMode == "EDIT") {
                        OutlinedButton(
                            onClick = {
                                batchSelectGroup = null
                                batchSelectAction = null
                                itemToEdit = targetGroup.rootItem
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ویرایش مشخصات کلی مدل (نام، دسته، تصویر)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = GoldPrimary
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = {
                        batchSelectGroup = null
                        batchSelectAction = null
                    }
                ) {
                    Text("انصراف", color = colors.textSecondary)
                }
            },
            containerColor = colors.cardBackground
        )
    }

    // دیالوگ ویرایش مشخصات یک پارت مشخص (وزن، بارکد، موقعیت، تعداد، اجرت و...)
    if (batchToEditPart != null) {
        val targetBatch = batchToEditPart!!
        val targetFamilyId = if (targetBatch.parentId > 0L) targetBatch.parentId else targetBatch.id
        val familyBatches = remember(targetFamilyId, allInventory) {
            allInventory.filter { (if (it.parentId > 0L) it.parentId else it.id) == targetFamilyId }
                .sortedBy { it.id }
        }
        val bIdx = familyBatches.indexOfFirst { it.id == targetBatch.id }.let { if (it >= 0) it + 1 else 1 }
        val otherBarcodes = remember(allInventory, targetBatch.id) {
            allInventory
                .filter { it.id != targetBatch.id }
                .flatMap { GoldBarcodeUtil.resolveAllBatchBarcodes(it) }
                .toSet()
        }
        com.example.ui.components.EditBatchPartDialog(
            batch = targetBatch,
            batchIndex = bIdx,
            existingOtherBarcodes = otherBarcodes,
            onDismiss = { batchToEditPart = null },
            onSave = { updated ->
                viewModel.updateInventoryItem(updated)
                batchToEditPart = null
            },
            onSaveWithInitialLocation = { updated, initialLocation ->
                viewModel.updateInventoryItem(updated, initialLocation = initialLocation)
                batchToEditPart = null
            }
        )
    }

    // دیالوگ اطلاع‌رسانی مسدود بودن ویرایش پارت در وضعیت‌های قفل‌شده
    if (blockedEditPartMessage != null) {
        AlertDialog(
            onDismissRequest = { blockedEditPartMessage = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = Color(0xFFF59E0B),
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = "امکان ویرایش این پارت وجود ندارد",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = blockedEditPartMessage!!,
                    fontSize = 12.5.sp,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = { blockedEditPartMessage = null },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("متوجه شدم", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // دیالوگ تایید یا مسدودسازی حذف کالا
    if (itemToDelete != null) {
        val targetDel = itemToDelete!!
        val deleteCheckKey = remember(targetDel, uiState.invoiceGoldItems, invoiceDbInvalidationTick) {
            Triple(targetDel, uiState.invoiceGoldItems, invoiceDbInvalidationTick)
        }
        var deleteValidation by remember {
            mutableStateOf<Pair<Triple<GoldItemEntity, List<com.example.data.model.InvoiceGoldItem>, Long>, InventoryStockChecker.DeleteDecision>?>(null)
        }
        LaunchedEffect(deleteCheckKey) {
            deleteValidation = null
            val resolved = viewModel.checkInventoryDeletePermission(
                item = deleteCheckKey.first,
                activeCartItems = deleteCheckKey.second
            )
            deleteValidation = deleteCheckKey to resolved
        }
        val isDeleteDecisionReady = deleteValidation?.first == deleteCheckKey && isProtectionReadyForCurrentState
        val deleteDecision = if (isDeleteDecisionReady) {
            deleteValidation!!.second
        } else {
            InventoryStockChecker.DeleteDecision.Allowed()
        }
        if (deleteDecision is InventoryStockChecker.DeleteDecision.Blocked) {
            AlertDialog(
                onDismissRequest = { itemToDelete = null },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Text(
                        text = "امکان حذف مستقیم وجود ندارد",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                },
                text = {
                    Text(text = deleteDecision.reason)
                },
                confirmButton = {
                    if (deleteDecision.canCancelMelting) {
                        Button(
                            onClick = {
                                val target = itemToDelete!!
                                itemToDelete = null
                                itemToCancelMelting = target
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                        ) {
                            Text("لغو ذوب و بازگشت اقلام", color = Color.White)
                        }
                    } else {
                        Button(
                            onClick = { itemToDelete = null },
                            colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                        ) {
                            Text("متوجه شدم", color = Color.Black)
                        }
                    }
                },
                dismissButton = {
                    if (deleteDecision.canCancelMelting) {
                        TextButton(onClick = { itemToDelete = null }) {
                            Text("بستن")
                        }
                    }
                }
            )
        } else {
            val allowedWarning = (deleteDecision as? InventoryStockChecker.DeleteDecision.Allowed)?.warningMessage
            val isCoinDel = InventoryStockChecker.isStandardBankCoin(targetDel) && targetDel.netWeight <= 0.001
            val weightOrCountInfo = if (isCoinDel) {
                "تعداد: ${PersianFormatters.toPersianDigits(InventoryStockChecker.resolveInventoryUnitCount(targetDel).toString())} عدد"
            } else {
                "وزن: ${PersianFormatters.formatWeight(targetDel.netWeight)} گرم"
            }
            val confirmMessage = buildString {
                append("آیا از حذف «${targetDel.title}» با بارکد ${targetDel.barcode} (موقعیت: ${targetDel.location} • $weightOrCountInfo) از انبار اطمینان دارید؟")
                if (!allowedWarning.isNullOrBlank()) {
                    append("\n\n$allowedWarning")
                } else {
                    append("\nاین عملیات غیرقابل بازگشت است.")
                }
            }
            AlertDialog(
                onDismissRequest = { itemToDelete = null },
                title = { Text("حذف قطعه از انبار", fontWeight = FontWeight.Bold) },
                text = { Text(confirmMessage) },
                confirmButton = {
                    Button(
                        onClick = {
                            if (!isDeleteDecisionReady) return@Button
                            viewModel.deleteInventoryItem(targetDel.id)
                            itemToDelete = null
                        },
                        enabled = isDeleteDecisionReady,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                    ) {
                        Text("حذف قطعی", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { itemToDelete = null }) {
                        Text("انصراف")
                    }
                }
            )
        }
    }

    // دیالوگ تایید لغو ذوب و بازگشت اقلام به وضعیت مرجوعی
    if (itemToCancelMelting != null) {
        val targetMelt = itemToCancelMelting!!
        AlertDialog(
            onDismissRequest = { itemToCancelMelting = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = null,
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(28.dp)
                )
            },
            title = { Text("لغو عملیات ذوب", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "آیا از لغو ذوب «${targetMelt.title}» با بارکد ${targetMelt.barcode} اطمینان دارید؟ با تایید، پارت داخل کوره و سند ذوب حذف شده و قطعات اولیه به وضعیت «مرجوعی» در انبار بازمی‌گردند."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.cancelMeltingBatch(targetMelt.id)
                        itemToCancelMelting = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("لغو ذوب و بازگشت اقلام", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToCancelMelting = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    // دیالوگ سوابق فاکتورهای صادر شده این کالا (جمع‌آوری جریان فاکتورها فقط هنگام باز بودن دیالوگ)
    if (itemForInvoiceHistory != null) {
        val historyDialogSalesInvoices by viewModel.salesInvoicesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        val targetHistoryItem = itemForInvoiceHistory!!
        val targetFamilyId = if (targetHistoryItem.parentId > 0L) targetHistoryItem.parentId else targetHistoryItem.id
        val historyTargetBatches = remember(targetHistoryItem, allInventory, invoiceHistoryIncludeFamily) {
            if (invoiceHistoryIncludeFamily) {
                allInventory.filter { batch ->
                    val batchFamilyId = if (batch.parentId > 0L) batch.parentId else batch.id
                    batchFamilyId == targetFamilyId
                }.ifEmpty { listOf(targetHistoryItem) }
            } else {
                listOf(targetHistoryItem)
            }
        }
        ItemInvoicesHistoryDialog(
            item = targetHistoryItem,
            targetBatches = historyTargetBatches,
            allInvoices = historyDialogSalesInvoices,
            onDismiss = { itemForInvoiceHistory = null }
        )
    }

    // دیالوگ ورود پارت جدید کالا با بارکد مستقل
    if (itemToRestock != null) {
        val target = itemToRestock!!
        val targetFamilyId = if (target.parentId > 0L) target.parentId else target.id
        val familyBatches = allInventory.filter { (if (it.parentId > 0L) it.parentId else it.id) == targetFamilyId }
        val resolvedCategory = target.goldType.takeIf {
            it.isNotBlank() && !it.startsWith("GOLD_", ignoreCase = true) && it != "COIN" && it != "JEWELRY"
        } ?: target.title
        RestockGoldItemDialog(
            sourceItem = target,
            categoryName = resolvedCategory,
            manufacturers = manufacturers,
            existingBatches = familyBatches,
            allInventoryBarcodes = allExistingBarcodes,
            onDismiss = { itemToRestock = null },
            onConfirmNewBatch = { weight, stoneWeight, quantity, wagePercent, wageAmount, purchasePrice, profitPercent, accessories, location, customBarcode, notes, meltingFee, burnedExpense, assayNumber, purchaseWagePercent, purchaseTaxPercent ->
                viewModel.addInventoryItem(
                    category = resolvedCategory,
                    title = target.title,
                    goldType = target.goldType,
                    weight = weight,
                    carat = target.carat,
                    stoneWeight = stoneWeight,
                    wagePercent = wagePercent,
                    wageAmount = wageAmount,
                    purchasePricePerGram = purchasePrice,
                    customBarcode = customBarcode,
                    notes = notes,
                    imageUri = target.imageUri,
                    profitPercent = profitPercent,
                    quantity = quantity,
                    accessories = accessories,
                    location = location,
                    parentId = targetFamilyId,
                    meltingFee = meltingFee,
                    burnedExpense = burnedExpense,
                    assayNumber = assayNumber,
                    purchaseWagePercent = purchaseWagePercent,
                    purchaseTaxPercent = purchaseTaxPercent
                )
                itemToRestock = null
            }
        )
    }

    // دیالوگ کارتکس و شجره‌نامه جامع مدل کالا (جمع‌آوری جریان فاکتورها فقط هنگام باز بودن کارتکس)
    if (itemForKardex != null) {
        val kardexSalesInvoices by viewModel.salesInvoicesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        ModelKardexDialog(
            modelTitle = itemForKardex!!.title,
            allInventory = allInventory,
            allSalesInvoices = kardexSalesInvoices,
            activeInvoiceCartItems = uiState.invoiceGoldItems,
            targetItem = itemForKardex,
            systemBottomInset = effectiveNavBarInset,
            onDismiss = { itemForKardex = null },
            onRestockModel = { representative ->
                itemForKardex = null
                itemToRestock = representative
            },
            onProcessReturnedBatch = { returnedBatch ->
                itemToProcessReturn = returnedBatch
            },
            onShowBarcode = { batch ->
                selectedItemForBarcodeView = batch
            },
            onEditBatch = { updatedBatch ->
                viewModel.updateInventoryItem(updatedBatch)
            },
            onEditBatchWithInitialLocation = { updatedBatch, initialLocation ->
                viewModel.updateInventoryItem(updatedBatch, initialLocation = initialLocation)
            },
            onChangeBatchLocation = { batch, newLoc ->
                viewModel.updateInventoryItemLocation(batch.id, newLoc)
            },
            onCompleteRepair = { batch, finalGross, finalStone, targetLoc, repairNotes ->
                viewModel.completeWorkshopRepair(
                    itemId = batch.id,
                    finalGrossWeight = finalGross,
                    finalStoneWeight = finalStone,
                    targetLocation = targetLoc,
                    repairCompletionNotes = repairNotes
                )
            },
            onCompleteMelting = { crucibleBatch ->
                itemForCompleteMelting = crucibleBatch
            },
            onCancelMelting = { crucibleBatch ->
                viewModel.cancelMeltingBatch(crucibleBatch.id)
            },
            onDeleteBatch = { batchToDelete ->
                viewModel.deleteInventoryItem(batchToDelete.id)
            },
            onShowBatchHistory = { batch, partNum ->
                batchForHistory = batch to partNum
            }
        )
    }

    // دیالوگ تاریخچه مستقل پارت (بر پایه رویدادهای ثبت‌شده در دیتابیس)
    if (batchForHistory != null) {
        val (selectedBatch, partNum) = batchForHistory!!
        val liveBatch = remember(allInventory, selectedBatch.id) {
            allInventory.firstOrNull { it.id == selectedBatch.id } ?: selectedBatch
        }
        InventoryPartHistoryDialog(
            batch = liveBatch,
            partNumber = partNum,
            viewModel = viewModel,
            onDismiss = { batchForHistory = null }
        )
    }

    // دیالوگ تعیین تکلیف کالای مرجوعی (ارجاع به سازنده / تعمیرات / ذوب به آبشده)
    if (itemToProcessReturn != null) {
        val retItem = itemToProcessReturn!!
        ProcessReturnedGoldItemDialog(
            returnedItem = retItem,
            manufacturers = manufacturers,
            onDismiss = { itemToProcessReturn = null },
            onReturnToManufacturer = { mfg, reason, grossW, stoneW ->
                viewModel.returnItemToManufacturer(retItem.id, mfg, reason, grossW, stoneW)
            },
            onSendToWorkshop = { ws, desc, grossW, stoneW ->
                viewModel.sendReturnedItemToWorkshop(retItem.id, ws, desc, grossW, stoneW)
            },
            onMeltToAbshodeh = { grossW, stoneW, carat, notes, newBarcode, meltingFee, assayNumber ->
                viewModel.meltReturnedItemToAbshodeh(
                    itemId = retItem.id,
                    grossWeight = grossW,
                    stoneWeight = stoneW,
                    carat = carat,
                    notes = notes,
                    newBarcode = newBarcode,
                    meltingFee = meltingFee,
                    assayNumber = assayNumber
                )
            }
        )
    }

    // گام ۱: دیالوگ ذوب تجمیعی اقلام مرجوعی (انتخاب چند کالا، محاسبه میانگین و افت ارزش، ارسال به کوره)
    if (showBatchMeltDialog) {
        val returnedItemsForBatchMelt = remember(allInventory) {
            allInventory.filter { it.status == GoldItemEntity.STATUS_RETURNED }
        }
        BatchMeltReturnedGoldDialog(
            returnedItems = returnedItemsForBatchMelt,
            systemBottomInset = effectiveNavBarInset,
            onDismiss = { showBatchMeltDialog = false },
            onConfirmSendToMelt = { selectedItems, stoneWeightMap, caratMap, accessoriesMap, meltingFee, furnaceNotes ->
                viewModel.sendReturnedItemsToBatchMelt(
                    selectedItems = selectedItems,
                    stoneWeightsByItemId = stoneWeightMap,
                    caratsByItemId = caratMap,
                    accessoriesByItemId = accessoriesMap,
                    meltingFeeTotal = meltingFee,
                    furnaceNotes = furnaceNotes
                )
            }
        )
    }

    // گام ۲: دیالوگ اتمام ذوب، ثبت عیار ری‌گیری، محاسبه سود/زیان و تبدیل به ۱ یا چند شمش آماده فروش
    if (itemForCompleteMelting != null) {
        val crucible = itemForCompleteMelting!!
        val targetFamilyId = if (crucible.parentId > 0L) crucible.parentId else crucible.id
        val linkedMeltRecord = remember(crucible.id, allMeltBatches) {
            allMeltBatches.firstOrNull { it.abshodehFamilyId == targetFamilyId }
        }
        CompleteMeltingDialog(
            crucibleItem = crucible,
            meltRecord = linkedMeltRecord,
            systemBottomInset = effectiveNavBarInset,
            onDismiss = { itemForCompleteMelting = null },
            onConfirmComplete = { outNet, outCarat, profitPct, finalFee, purchasePricePerGramUsed, assayNum, targetLoc, ingotSpecs, compNotes ->
                viewModel.completeBatchMelting(
                    crucibleRootItemId = crucible.id,
                    outputNetWeight = outNet,
                    outputCarat = outCarat,
                    profitPercent = profitPct,
                    finalMeltingFeeTotal = finalFee,
                    marketGoldPrice18kUsed = 0L,
                    assayNumber = assayNum,
                    targetLocation = targetLoc,
                    ingotSpecs = ingotSpecs,
                    completionNotes = compNotes,
                    updatedPurchasePricePerGram = purchasePricePerGramUsed
                )
            }
        )
    }

    // نمایشگر تمام‌صفحه تصویر اصلی کالا با زوم و جابه‌جایی
    if (fullScreenProductImage != null) {
        val (imgRef, imgTitle, imgSubtitle) = fullScreenProductImage!!
        ProductImageViewerDialog(
            imageRef = imgRef,
            title = imgTitle,
            subtitle = imgSubtitle,
            onDismiss = { fullScreenProductImage = null }
        )
    }
}
}
}
}

@Composable
private fun MasterInventoryItemCard(
    group: MasterInventoryGroup,
    inCartItemIds: Set<Long> = emptySet(),
    blockedDeleteItemIds: Set<Long> = emptySet(),
    isDeleteProtectionPending: Boolean = false,
    onShowBarcode: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onViewInvoices: () -> Unit,
    onRestock: () -> Unit,
    onViewKardex: () -> Unit,
    onProcessReturned: () -> Unit = {},
    onCompleteMelting: () -> Unit = {},
    onCancelMelting: () -> Unit = {},
    onEditBatch: (GoldItemEntity) -> Unit = {},
    onDeleteBatch: (GoldItemEntity) -> Unit = {},
    onShowBatchBarcode: (GoldItemEntity) -> Unit = {},
    onOpenFullImage: (String, String, String) -> Unit = { _, _, _ -> }
) {
    val colors = LocalAppColors.current
    var isExpanded by remember { mutableStateOf(false) }
    val hasInActiveCart = group.batches.any { it.id in inCartItemIds || it.status == GoldItemEntity.STATUS_IN_SALE }
    val isSingleBatchDeleteBlocked = isDeleteProtectionPending ||
        (group.batches.size == 1 && (group.batches.first().id in blockedDeleteItemIds))

    val statusBadgeColor = when (group.masterStatus) {
        GoldItemEntity.STATUS_AVAILABLE -> EmeraldGlow
        GoldItemEntity.STATUS_RETURNED -> Color(0xFFEF4444)
        GoldItemEntity.STATUS_IN_MELTING -> MeltFireOrange
        GoldItemEntity.STATUS_IN_SALE, GoldItemEntity.STATUS_IN_REPAIR -> AmberWarn
        GoldItemEntity.STATUS_SOLD, GoldItemEntity.STATUS_MELTED, "مسترد به سازنده" -> Color.Gray
        else -> Color.Gray
    }

    val activeBatchLocations = remember(group.activeBatches, group.batches, group.masterStatus) {
        val activeLocs = group.activeBatches
            .map { it.location.trim() }
            .filter { it.isNotBlank() && !it.equals(group.masterStatus.trim(), ignoreCase = true) }
            .distinct()
        if (activeLocs.isNotEmpty()) {
            activeLocs
        } else {
            group.batches
                .filter { it.status == GoldItemEntity.STATUS_IN_REPAIR || it.status == GoldItemEntity.STATUS_IN_MELTING }
                .map { it.location.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .ifEmpty {
                    group.batches
                        .filter {
                            it.status != GoldItemEntity.STATUS_SOLD &&
                                it.status != GoldItemEntity.STATUS_MELTED &&
                                it.status != "مسترد به سازنده" &&
                                !it.location.trim().equals(group.masterStatus.trim(), ignoreCase = true)
                        }
                        .map { it.location.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                }
        }
    }
    val displayLocationText = if (activeBatchLocations.isNotEmpty()) {
        activeBatchLocations.joinToString(" • ")
    } else if (group.batches.any { it.status != GoldItemEntity.STATUS_SOLD && it.status != GoldItemEntity.STATUS_MELTED && it.status != "مسترد به سازنده" }) {
        ""
    } else {
        group.rootItem.location.trim()
    }
    val primaryLocationForColor = activeBatchLocations.firstOrNull() ?: group.rootItem.location
    val locBadgeColor = when (primaryLocationForColor) {
        GoldItemEntity.LOCATION_SHOWCASE -> GoldPrimary
        GoldItemEntity.LOCATION_SAFE -> ModernBlue
        GoldItemEntity.LOCATION_WORKSHOP -> AmberWarn
        GoldItemEntity.LOCATION_MELTING -> MeltFireOrange
        GoldItemEntity.LOCATION_RETURNED -> Color(0xFFEF4444)
        else -> colors.textSecondary
    }

    // پارت‌های مبنا برای نمایش مشخصات کیفی (عیار و درصد اجرت بر اساس پارت‌های موجود/فیلترشده به جای ریشه)
    val metricReferenceBatches = remember(group.activeBatches, group.batches, group.rootItem) {
        if (group.activeBatches.isNotEmpty()) {
            group.activeBatches
        } else if (group.batches.isNotEmpty()) {
            group.batches
        } else {
            listOf(group.rootItem)
        }
    }

    val displayCaratText = remember(metricReferenceBatches, group.rootItem.carat) {
        val carats = metricReferenceBatches.map { it.carat }.distinct().sorted()
        when {
            carats.isEmpty() -> PersianFormatters.toPersianDigits(group.rootItem.carat.toString())
            carats.size == 1 -> PersianFormatters.toPersianDigits(carats.first().toString())
            else -> "${PersianFormatters.toPersianDigits(carats.first().toString())} - ${PersianFormatters.toPersianDigits(carats.last().toString())}"
        }
    }

    val displayWageText = remember(metricReferenceBatches) {
        val wages = metricReferenceBatches.map { it.wagePercent }.filter { it > 0 }.distinct().sorted()
        when {
            wages.isEmpty() -> null
            wages.size == 1 -> PersianFormatters.formatPercent(wages.first())
            else -> "${PersianFormatters.formatPercent(wages.first())} تا ${PersianFormatters.formatPercent(wages.last())}"
        }
    }

    val isBankCoinModel = remember(group.rootItem, group.batches) {
        InventoryStockChecker.isStandardBankCoin(group.rootItem) ||
            (group.batches.isNotEmpty() && group.batches.all { InventoryStockChecker.isStandardBankCoin(it) })
    }
    val isZeroWeightBankCoin = isBankCoinModel && (group.totalAvailableGrossWeight <= 0.001 && group.totalAvailableNetWeight <= 0.001)

    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
        border = BorderStroke(
            1.dp,
            if (group.hasReturnedItem) Color(0xFFEF4444).copy(alpha = 0.6f)
            else if (group.masterStatus == GoldItemEntity.STATUS_IN_MELTING) MeltFireOrange.copy(alpha = 0.7f)
            else if (group.hasInSaleItem || group.masterStatus == GoldItemEntity.STATUS_IN_REPAIR) AmberWarn.copy(alpha = 0.6f)
            else colors.cardBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // سطر اول: عکس، عنوان، وضعیت، بج تعداد پارت‌ها، موقعیت فیزیکی، بارکد اصلی و دکمه بارکد
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val displayImageUri = group.rootItem.imageUri.ifBlank {
                        group.batches.firstOrNull { it.imageUri.isNotBlank() }?.imageUri ?: ""
                    }
                    if (displayImageUri.isNotBlank()) {
                        ProductThumbnailImage(
                            imageRef = displayImageUri,
                            contentDescription = group.rootItem.title,
                            contentScale = ContentScale.Crop,
                            preferThumbnail = true,
                            onClick = {
                                onOpenFullImage(displayImageUri, group.rootItem.title, group.primaryBarcode)
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, GoldPrimary.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                .testTag("inventory_card_thumbnail_${group.familyId}")
                        )
                    }

                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = group.rootItem.title,
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            // بج تعداد پارت‌ها در Master List
                            if (group.batches.size > 1) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(ModernBlue.copy(alpha = 0.15f))
                                        .border(1.dp, ModernBlue.copy(alpha = 0.4f), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                                ) {
                                    Text(
                                        text = "${PersianFormatters.toPersianDigits(group.batches.size.toString())} پارت (${PersianFormatters.toPersianDigits(group.activeBatches.size.toString())} فعال)",
                                        color = ModernBlue,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(colors.cardBackground)
                                        .border(0.8.dp, colors.cardBorder, RoundedCornerShape(5.dp))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = "تک‌پارت",
                                        color = colors.textSecondary,
                                        fontSize = 9.sp
                                    )
                                }
                            }

                            // نشان وضعیت (اگر تمام پارت‌های مدل غیرفعال و فقط دارای وضعیت «موجود» باشند، برچسب سبز «موجود» نمایش داده نمی‌شود تا با «غیرفعال» تناقض نداشته باشد)
                            if (group.isModelActive || group.masterStatus != GoldItemEntity.STATUS_AVAILABLE) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(statusBadgeColor.copy(alpha = 0.15f))
                                        .border(1.dp, statusBadgeColor.copy(alpha = 0.4f), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                                ) {
                                    Text(
                                        text = group.masterStatus,
                                        color = statusBadgeColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (hasInActiveCart && group.masterStatus != GoldItemEntity.STATUS_IN_SALE) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(AmberWarn.copy(alpha = 0.16f))
                                        .border(1.dp, AmberWarn.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                                ) {
                                    Text(
                                        text = "در سبد فاکتور",
                                        color = AmberWarn,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (!group.isModelActive) {
                                val inactiveRed = Color(0xFFEF4444)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(inactiveRed.copy(alpha = 0.15f))
                                        .border(1.dp, inactiveRed.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                                ) {
                                    Text(
                                        text = "غیرفعال",
                                        color = inactiveRed,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // نشان موقعیت فیزیکی پارت‌های فعال
                            if (displayLocationText.isNotBlank() && !displayLocationText.equals(group.masterStatus.trim(), ignoreCase = true)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(locBadgeColor.copy(alpha = 0.15f))
                                        .border(1.dp, locBadgeColor.copy(alpha = 0.4f), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                                ) {
                                    Text(
                                        text = displayLocationText,
                                        color = locBadgeColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        val activeStockBatches = group.batches.filter {
                            InventoryStockChecker.isPhysicallyPresent(it)
                        }
                        val isMultiBatch = group.batches.size > 1

                        if (isMultiBatch && activeStockBatches.isNotEmpty()) {
                            val last4Batches = activeStockBatches.sortedByDescending { it.id }.take(4)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(top = 2.dp)
                            ) {
                                Text(text = "پارت‌های فعال: ", color = colors.textSecondary, fontSize = 10.5.sp)
                                last4Batches.forEachIndexed { idx, batch ->
                                    Text(
                                        text = batch.barcode.ifBlank { batch.id.toString() },
                                        color = GoldPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (idx < last4Batches.size - 1) {
                                        Text(text = "•", color = colors.textSecondary, fontSize = 10.sp)
                                    }
                                }
                            }
                        } else {
                            val singleBatch = group.batches.firstOrNull()
                            val singleActiveSerials = singleBatch?.let { GoldBarcodeUtil.resolveActiveSerialBarcodes(it) }.orEmpty()
                            val isSinglePackaged = singleBatch != null &&
                                GoldBarcodeUtil.isPackagedSerialCategory(singleBatch.goldType, singleBatch.title, singleBatch.barcode) &&
                                singleActiveSerials.size > 1
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = if (isSinglePackaged) "بارکد پایه: " else "بارکد: ", color = colors.textSecondary, fontSize = 10.5.sp)
                                    Text(
                                        text = group.primaryBarcode,
                                        color = GoldPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (isSinglePackaged) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.horizontalScroll(rememberScrollState())
                                    ) {
                                        Text(
                                            text = "سریال‌ها:",
                                            color = colors.textSecondary,
                                            fontSize = 9.5.sp
                                        )
                                        singleActiveSerials.take(8).forEach { serial ->
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(GoldPrimary.copy(alpha = 0.14f))
                                                    .border(0.5.dp, GoldPrimary.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = serial,
                                                    color = GoldPrimary,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                        if (singleActiveSerials.size > 8) {
                                            Text(
                                                text = "+${PersianFormatters.toPersianDigits((singleActiveSerials.size - 8).toString())}",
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

            Spacer(modifier = Modifier.height(6.dp))

            // سطر مشخصات تجمیعی وزنی، عیار، تعداد و اجرت
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.cardBackground)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isZeroWeightBankCoin) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(ModernBlue.copy(alpha = 0.15f))
                                .border(0.8.dp, ModernBlue.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "عددی (سکه بانکی)",
                                color = ModernBlue,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "ارزش‌گذاری واحدی بدون وزن طلا",
                            color = colors.textSecondary,
                            fontSize = 10.sp
                        )
                    }

                    val metricQuantityLabel = when {
                        group.activeBatches.isNotEmpty() -> "موجودی کل"
                        !group.isModelActive -> "تعداد غیرفعال"
                        group.masterStatus == GoldItemEntity.STATUS_RETURNED -> "تعداد مرجوعی"
                        group.masterStatus == GoldItemEntity.STATUS_IN_REPAIR -> "در تعمیرات"
                        group.masterStatus == GoldItemEntity.STATUS_IN_MELTING -> "در حال ذوب"
                        else -> "تعداد کل"
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(text = metricQuantityLabel, color = colors.textSecondary, fontSize = 12.sp)
                        Text(
                            text = "${PersianFormatters.toPersianDigits(group.totalAvailableQuantity.toString())} عدد",
                            color = if (group.activeBatches.isNotEmpty()) GoldPrimary else colors.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Column {
                        Text(text = "وزن ناخالص کل", color = colors.textSecondary, fontSize = 10.5.sp)
                        Text(
                            text = "${PersianFormatters.formatWeight(group.totalAvailableGrossWeight)} گرم",
                            color = colors.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (group.totalAvailableStoneWeight > 0) {
                        Column {
                            Text(text = "کسر سنگ کل", color = colors.textSecondary, fontSize = 10.5.sp)
                            Text(
                                text = "${PersianFormatters.formatWeight(group.totalAvailableStoneWeight)} گرم",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    Column {
                        Text(text = "وزن خالص کل", color = colors.textSecondary, fontSize = 10.5.sp)
                        Text(
                            text = "${PersianFormatters.formatWeight(group.totalAvailableNetWeight)} گرم",
                            color = EmeraldGlow,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Column {
                        Text(text = "عیار", color = colors.textSecondary, fontSize = 10.5.sp)
                        Text(
                            text = displayCaratText,
                            color = colors.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    val metricQuantityLabel = when {
                        group.activeBatches.isNotEmpty() -> "موجودی کل"
                        !group.isModelActive -> "تعداد غیرفعال"
                        group.masterStatus == GoldItemEntity.STATUS_RETURNED -> "تعداد مرجوعی"
                        group.masterStatus == GoldItemEntity.STATUS_IN_REPAIR -> "در تعمیرات"
                        group.masterStatus == GoldItemEntity.STATUS_IN_MELTING -> "در حال ذوب"
                        else -> "تعداد کل"
                    }
                    Column {
                        Text(text = metricQuantityLabel, color = colors.textSecondary, fontSize = 12.sp)
                        Text(
                            text = "${PersianFormatters.toPersianDigits(group.totalAvailableQuantity.toString())} عدد",
                            color = if (group.activeBatches.isNotEmpty()) GoldPrimary else colors.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (displayWageText != null) {
                        Column {
                            Text(text = "اجرت", color = colors.textSecondary, fontSize = 10.5.sp)
                            Text(
                                text = displayWageText,
                                color = colors.textPrimary,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }
            }

            // اطلاعات فروش در صورتی که همه پارت‌ها فروخته شده باشند
            if (group.isAllSold) {
                Spacer(modifier = Modifier.height(6.dp))
                val soldBgColor = if (colors.isDark) Color(0xFF1F2937).copy(alpha = 0.85f) else Color(0xFFF3F4F6)
                val soldBorderColor = if (colors.isDark) Color(0xFF4B5563) else Color(0xFFD1D5DB)
                val soldTextColor = if (colors.isDark) Color(0xFFE5E7EB) else Color(0xFF1F2937)
                val soldDateColor = if (colors.isDark) Color(0xFF9CA3AF) else Color(0xFF4B5563)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(soldBgColor)
                        .border(1.dp, soldBorderColor, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (colors.isDark) Color(0xFF9CA3AF) else Color(0xFF6B7280),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "تمامی پارت‌های این مدل به فروش رفته‌اند",
                            color = soldTextColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    val lastSoldItem = group.batches.filter { it.soldTimestamp > 0 }.maxByOrNull { it.soldTimestamp }
                    if (lastSoldItem != null && lastSoldItem.soldTimestamp > 0) {
                        Text(
                            text = "آخرین فروش: ${PersianFormatters.formatPersianDate(lastSoldItem.soldTimestamp)}",
                            color = soldDateColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }


            // نمایش وزن در حال ذوب و عملیات تکمیل یا لغو ذوب
            if (group.hasInMeltingItem && group.activeBatches.isEmpty()) {
                val meltingWeight = group.batches.filter { it.status == GoldItemEntity.STATUS_IN_MELTING }.sumOf { it.netWeight }
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onCompleteMelting,
                    colors = ButtonDefaults.buttonColors(containerColor = MeltFireOrange),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "اتمام ذوب و ثبت ری‌گیری (${PersianFormatters.formatWeight(meltingWeight)}g در کوره)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onCancelMelting,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "لغو ذوب و بازگشت اقلام",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFEF4444)
                    )
                }
            }

            // آکاردئون (بازشونده) جزئیات پارت‌ها برای مدل‌های چندپارتی
            if (group.batches.size > 1) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.cardBackground)
                        .border(0.8.dp, colors.cardBorder, RoundedCornerShape(6.dp))
                        .clickable { isExpanded = !isExpanded }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = ModernBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isExpanded) "پنهان‌سازی جزئیات پارت‌ها" else "مشاهده جزئیات ${PersianFormatters.toPersianDigits(group.batches.size.toString())} پارت ثبت‌شده",
                            color = ModernBlue,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "${PersianFormatters.toPersianDigits(group.batches.size.toString())} پارت",
                        color = colors.textSecondary,
                        fontSize = 10.sp
                    )
                }

                if (isExpanded) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.cardBackground)
                            .border(0.8.dp, colors.cardBorder, RoundedCornerShape(6.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        group.batches.forEachIndexed { idx, batch ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(colors.cardElevated)
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "پارت ${PersianFormatters.toPersianDigits((idx + 1).toString())}",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(ModernBlue.copy(alpha = 0.15f))
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        ) {
                                            Text(text = batch.location, fontSize = 9.5.sp, color = ModernBlue, fontWeight = FontWeight.Bold)
                                        }
                                        val partStatusColor = when (batch.status) {
                                            GoldItemEntity.STATUS_AVAILABLE -> EmeraldGlow
                                            GoldItemEntity.STATUS_RETURNED -> Color(0xFFEF4444)
                                            GoldItemEntity.STATUS_IN_MELTING -> MeltFireOrange
                                            GoldItemEntity.STATUS_IN_REPAIR, GoldItemEntity.STATUS_IN_SALE -> AmberWarn
                                            GoldItemEntity.STATUS_SOLD, GoldItemEntity.STATUS_MELTED -> colors.textSecondary
                                            else -> colors.textSecondary
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(partStatusColor.copy(alpha = 0.15f))
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        ) {
                                            Text(text = batch.status, fontSize = 9.5.sp, color = partStatusColor, fontWeight = FontWeight.Bold)
                                        }
                                        if (batch.id in inCartItemIds || batch.status == GoldItemEntity.STATUS_IN_SALE) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(AmberWarn.copy(alpha = 0.18f))
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            ) {
                                                Text(text = "در سبد فاکتور", fontSize = 9.sp, color = AmberWarn, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    val isBankCoinBatch = InventoryStockChecker.isStandardBankCoin(batch) && batch.netWeight <= 0.001
                                    val batchUnitCount = InventoryStockChecker.resolveInventoryUnitCount(batch)
                                    val specSummary = if (isBankCoinBatch) {
                                        "بارکد: ${batch.barcode} • عددی (سکه بانکی) • تعداد: ${PersianFormatters.toPersianDigits(batchUnitCount.toString())} عدد"
                                    } else {
                                        val batchWageText = if (batch.wagePercent > 0) " • اجرت: ${PersianFormatters.formatPercent(batch.wagePercent)}" else ""
                                        "بارکد: ${batch.barcode} • وزن: ${PersianFormatters.formatWeight(batch.netWeight)}g • عیار: ${PersianFormatters.toPersianDigits(batch.carat.toString())}$batchWageText • تعداد: ${PersianFormatters.toPersianDigits(batchUnitCount.toString())} عدد"
                                    }
                                    Text(
                                        text = specSummary,
                                        fontSize = 10.sp,
                                        color = colors.textSecondary
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    IconButton(
                                        onClick = { onShowBatchBarcode(batch) },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(Icons.Default.QrCode, contentDescription = "بارکد این پارت", tint = ModernBlue, modifier = Modifier.size(14.dp))
                                    }
                                    val isBatchEditBlocked = InventoryStockChecker.checkBatchPartEditPermission(batch) is InventoryStockChecker.EditDecision.Blocked
                                    IconButton(
                                        onClick = { onEditBatch(batch) },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = "ویرایش این پارت",
                                            tint = if (isBatchEditBlocked) colors.textSecondary.copy(alpha = 0.45f) else GoldPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    val isBatchDelBlocked = isDeleteProtectionPending || (batch.id in blockedDeleteItemIds)
                                    IconButton(
                                        onClick = { onDeleteBatch(batch) },
                                        enabled = !isDeleteProtectionPending,
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "حذف این پارت",
                                            tint = if (isBatchDelBlocked) colors.textSecondary.copy(alpha = 0.45f) else Color(0xFFEF4444),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // سطر دکمه‌های عملیاتی (شارژ مجدد، کارتکس، سوابق فاکتور، ویرایش، حذف)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isReturnedItem = group.hasReturnedItem || group.masterStatus == GoldItemEntity.STATUS_RETURNED
                val isMeltingCrucible = group.masterStatus == GoldItemEntity.STATUS_IN_MELTING
                if (!isReturnedItem && !isMeltingCrucible) {
                    // دکمه شارژ مجدد / ورود پارت جدید (تنها برای اقلام غیر مرجوعی)
                    IconButton(onClick = onRestock, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Default.PostAdd,
                            contentDescription = "شارژ مجدد و پارت جدید",
                            tint = EmeraldGlow,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                // دکمه کارتکس مدل
                IconButton(onClick = onViewKardex, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Default.HistoryEdu,
                        contentDescription = "کارتکس و تاریخچه مدل",
                        tint = GoldPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                // دکمه مشاهده سوابق فاکتورهای این کالا
                IconButton(onClick = onViewInvoices, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Default.ReceiptLong,
                        contentDescription = "سوابق فاکتورها",
                        tint = ModernBlue,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                // دکمه ویرایش مشخصات اصلی مدل
                IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "ویرایش مشخصات مدل",
                        tint = GoldPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                // دکمه حذف
                IconButton(
                    onClick = onDelete,
                    enabled = !isDeleteProtectionPending,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "حذف قطعه از انبار",
                        tint = if (isSingleBatchDeleteBlocked) colors.textSecondary.copy(alpha = 0.45f) else Color(0xFFEF4444).copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InventoryItemCard(
    item: GoldItemEntity,
    isInActiveCart: Boolean = false,
    isDeleteBlocked: Boolean = false,
    isDeleteProtectionPending: Boolean = false,
    onShowBarcode: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onChangeLocation: (String) -> Unit,
    onViewInvoices: () -> Unit,
    onRestock: () -> Unit = {},
    onViewKardex: () -> Unit = {},
    onProcessReturned: () -> Unit = {},
    onCompleteMelting: () -> Unit = {},
    onCancelMelting: () -> Unit = {},
    onOpenFullImage: (String, String, String) -> Unit = { _, _, _ -> }
) {
    val colors = LocalAppColors.current

    val displayStatus = item.status

    val statusBadgeColor = when (displayStatus) {
        GoldItemEntity.STATUS_AVAILABLE -> EmeraldGlow
        GoldItemEntity.STATUS_RETURNED -> Color(0xFFEF4444)
        GoldItemEntity.STATUS_IN_MELTING -> MeltFireOrange
        GoldItemEntity.STATUS_IN_SALE, GoldItemEntity.STATUS_IN_REPAIR -> AmberWarn
        GoldItemEntity.STATUS_SOLD, GoldItemEntity.STATUS_MELTED, "مسترد به سازنده" -> Color.Gray
        else -> Color.Gray
    }

    val locBadgeColor = when (item.location) {
        GoldItemEntity.LOCATION_SHOWCASE -> GoldPrimary
        GoldItemEntity.LOCATION_SAFE -> ModernBlue
        GoldItemEntity.LOCATION_WORKSHOP -> AmberWarn
        GoldItemEntity.LOCATION_MELTING -> MeltFireOrange
        GoldItemEntity.LOCATION_RETURNED -> Color(0xFFEF4444)
        else -> colors.textSecondary
    }

    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
        border = BorderStroke(
            1.dp,
            if (item.status == GoldItemEntity.STATUS_IN_MELTING) MeltFireOrange.copy(alpha = 0.7f)
            else if (isInActiveCart || item.status == GoldItemEntity.STATUS_IN_SALE || item.status == GoldItemEntity.STATUS_IN_REPAIR) AmberWarn.copy(alpha = 0.6f)
            else colors.cardBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // سطر اول: عکس، عنوان، وضعیت، موقعیت فیزیکی، بارکد و دکمه بارکد
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (item.imageUri.isNotBlank()) {
                        ProductThumbnailImage(
                            imageRef = item.imageUri,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            preferThumbnail = true,
                            onClick = {
                                onOpenFullImage(item.imageUri, item.title, item.barcode)
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, GoldPrimary.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                .testTag("inventory_batch_thumbnail_${item.id}")
                        )
                    }

                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = item.title,
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            // نشان وضعیت (پارت غیرفعال با وضعیت «موجود» صرفاً با برچسب قرمز «غیرفعال» نمایش داده می‌شود تا با وضعیت قابل فروش اشتباه نشود)
                            if (item.isActive || displayStatus != GoldItemEntity.STATUS_AVAILABLE) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(statusBadgeColor.copy(alpha = 0.15f))
                                        .border(1.dp, statusBadgeColor.copy(alpha = 0.4f), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                                ) {
                                    Text(
                                        text = displayStatus,
                                        color = statusBadgeColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (isInActiveCart && item.status != GoldItemEntity.STATUS_IN_SALE) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(AmberWarn.copy(alpha = 0.16f))
                                        .border(1.dp, AmberWarn.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                                ) {
                                    Text(
                                        text = "در سبد فاکتور",
                                        color = AmberWarn,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (!item.isActive) {
                                val inactiveRed = Color(0xFFEF4444)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(inactiveRed.copy(alpha = 0.15f))
                                        .border(1.dp, inactiveRed.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                                ) {
                                    Text(
                                        text = "غیرفعال",
                                        color = inactiveRed,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            // نشان موقعیت فیزیکی کالا (در صورتی که با وضعیت یکسان نباشد تا عنوان مرجوعی تکرار نشود)
                            if (item.location.isNotBlank() && !item.location.trim().equals(item.status.trim(), ignoreCase = true)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(locBadgeColor.copy(alpha = 0.15f))
                                        .border(1.dp, locBadgeColor.copy(alpha = 0.4f), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                                ) {
                                    Text(
                                        text = item.location,
                                        color = locBadgeColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        val activeSerials = remember(item) { GoldBarcodeUtil.resolveActiveSerialBarcodes(item) }
                        val soldSerials = remember(item) { GoldBarcodeUtil.parseSerialList(item.soldSerialBarcodes) }
                        val isPackagedBatch = remember(item) {
                            GoldBarcodeUtil.isPackagedSerialCategory(item.goldType, item.title, item.barcode) &&
                                (activeSerials.size > 1 || soldSerials.isNotEmpty())
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = if (isPackagedBatch) "بارکد پایه: " else "بارکد: ", color = colors.textSecondary, fontSize = 10.5.sp)
                            Text(
                                text = item.barcode,
                                color = GoldPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (isPackagedBatch && activeSerials.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.padding(top = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                activeSerials.take(8).forEach { serial ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(GoldPrimary.copy(alpha = 0.14f))
                                            .border(0.5.dp, GoldPrimary.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = serial,
                                            color = GoldPrimary,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                if (activeSerials.size > 8) {
                                    Text(
                                        text = "+${PersianFormatters.toPersianDigits((activeSerials.size - 8).toString())} عدد دیگر",
                                        color = colors.textSecondary,
                                        fontSize = 9.5.sp,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                }
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onShowBarcode,
                    modifier = Modifier
                        .size(30.dp)
                        .background(GoldPrimary.copy(alpha = 0.15f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCode,
                        contentDescription = "نمایش بارکد",
                        tint = GoldPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // سطر مشخصات وزنی، عیار، تعداد و اجرت
            val isZeroWeightBankCoin = InventoryStockChecker.isStandardBankCoin(item) && (item.weight <= 0.001 && item.netWeight <= 0.001)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.cardBackground)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isZeroWeightBankCoin) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(ModernBlue.copy(alpha = 0.15f))
                                .border(0.8.dp, ModernBlue.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "عددی (سکه بانکی)",
                                color = ModernBlue,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "ارزش‌گذاری واحدی بدون وزن طلا",
                            color = colors.textSecondary,
                            fontSize = 10.sp
                        )
                    }

                    val resolvedUnitCount = InventoryStockChecker.resolveInventoryUnitCount(item)
                    Column(horizontalAlignment = Alignment.End) {
                        Text(text = "تعداد", color = colors.textSecondary, fontSize = 12.sp)
                        Text(
                            text = "${PersianFormatters.toPersianDigits(resolvedUnitCount.toString())} عدد",
                            color = GoldPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    val resolvedUnitCount = InventoryStockChecker.resolveInventoryUnitCount(item)
                    Column {
                        Text(text = "وزن ناخالص", color = colors.textSecondary, fontSize = 10.5.sp)
                        Text(text = "${PersianFormatters.formatWeight(item.weight)} گرم", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }

                    if (item.stoneWeight > 0) {
                        Column {
                            Text(text = "کسر سنگ", color = colors.textSecondary, fontSize = 10.5.sp)
                            Text(text = "${PersianFormatters.formatWeight(item.stoneWeight)} گرم", color = colors.textSecondary, fontSize = 11.5.sp)
                        }
                    }

                    Column {
                        Text(text = "وزن خالص", color = colors.textSecondary, fontSize = 10.5.sp)
                        Text(text = "${PersianFormatters.formatWeight(item.netWeight)} گرم", color = EmeraldGlow, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }

                    Column {
                        Text(text = "عیار", color = colors.textSecondary, fontSize = 10.5.sp)
                        Text(text = PersianFormatters.toPersianDigits(item.carat.toString()), color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }

                    Column {
                        Text(text = "تعداد", color = colors.textSecondary, fontSize = 12.sp)
                        Text(text = "${PersianFormatters.toPersianDigits(resolvedUnitCount.toString())} عدد", color = GoldPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }

                    if (item.wagePercent > 0) {
                        Column {
                            Text(text = "اجرت", color = colors.textSecondary, fontSize = 10.5.sp)
                            Text(text = PersianFormatters.formatPercent(item.wagePercent), color = colors.textPrimary, fontSize = 11.5.sp)
                        }
                    }
                }
            }

            // اطلاعات فروش (اگر فروخته شده است)
            if (item.status == GoldItemEntity.STATUS_SOLD && item.soldInvoiceNumber.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                val soldBgColor = if (colors.isDark) Color(0xFF1F2937).copy(alpha = 0.85f) else Color(0xFFF3F4F6)
                val soldBorderColor = if (colors.isDark) Color(0xFF4B5563) else Color(0xFFD1D5DB)
                val soldTextColor = if (colors.isDark) Color(0xFFE5E7EB) else Color(0xFF1F2937)
                val soldDateColor = if (colors.isDark) Color(0xFF9CA3AF) else Color(0xFF4B5563)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(soldBgColor)
                        .border(1.dp, soldBorderColor, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "شماره فاکتور فروش: ${item.soldInvoiceNumber}",
                        color = soldTextColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (item.soldTimestamp > 0) {
                        Text(
                            text = PersianFormatters.formatPersianDate(item.soldTimestamp),
                            color = soldDateColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (item.status == GoldItemEntity.STATUS_IN_MELTING) {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onCompleteMelting,
                    colors = ButtonDefaults.buttonColors(containerColor = MeltFireOrange),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "اتمام ذوب و ثبت ری‌گیری (آماده فروش)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onCancelMelting,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "لغو ذوب و بازگشت اقلام",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFEF4444)
                    )
                }
            }

            val isReturned = item.status == GoldItemEntity.STATUS_RETURNED
            val canChangeLocation = item.status == GoldItemEntity.STATUS_AVAILABLE &&
                InventoryStockChecker.isPhysicallyPresent(item)


            // سطر دکمه‌های عملیاتی (تغییر موقعیت در صورت موجودی فعال، ویرایش و حذف)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canChangeLocation) {
                    var showLocationMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = { showLocationMenu = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoveToInbox,
                                contentDescription = "انتقال موقعیت",
                                tint = ModernBlue,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showLocationMenu,
                            onDismissRequest = { showLocationMenu = false },
                            containerColor = colors.cardElevated
                        ) {
                            GoldItemEntity.ALL_LOCATIONS.forEach { loc ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = loc,
                                            fontSize = 12.sp,
                                            fontWeight = if (item.location == loc) FontWeight.Bold else FontWeight.Normal,
                                            color = if (item.location == loc) GoldPrimary else colors.textPrimary
                                        )
                                    },
                                    onClick = {
                                        showLocationMenu = false
                                        onChangeLocation(loc)
                                    }
                                )
                            }
                        }
                    }
                }
                if (!isReturned) {
                    // دکمه شارژ مجدد / ورود پارت جدید (تنها برای اقلام غیر مرجوعی)
                    IconButton(onClick = onRestock, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Default.PostAdd,
                            contentDescription = "شارژ مجدد و پارت جدید",
                            tint = EmeraldGlow,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                // دکمه کارتکس مدل
                IconButton(onClick = onViewKardex, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Default.HistoryEdu,
                        contentDescription = "کارتکس و تاریخچه مدل",
                        tint = GoldPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                // دکمه مشاهده سوابق فاکتورهای این کالا
                IconButton(onClick = onViewInvoices, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Default.ReceiptLong,
                        contentDescription = "سوابق فاکتورها",
                        tint = ModernBlue,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "ویرایش",
                        tint = GoldPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = onDelete,
                    enabled = !isDeleteProtectionPending,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "حذف",
                        tint = if (isDeleteBlocked) colors.textSecondary.copy(alpha = 0.45f) else Color(0xFFEF4444).copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * کارت هوشمند مدل پایه طلا جهت نمایش تجمیعی انبار بر اساس مدل (کارتکس و پارت‌ها)
 */
@Composable
private fun InventoryModelSummaryCard(
    modelTitle: String,
    batches: List<GoldItemEntity>,
    onRestock: (GoldItemEntity) -> Unit,
    onViewKardex: (GoldItemEntity) -> Unit
) {
    val colors = LocalAppColors.current
    val rep = batches.firstOrNull() ?: return

    val totalBatches = batches.size
    val availableBatches = batches.filter { InventoryStockChecker.isPhysicallyPresent(it) }
    val availableCount = availableBatches.sumOf { InventoryStockChecker.resolveInventoryUnitCount(it) }
    val availableWeight = availableBatches.sumOf { InventoryStockChecker.resolveEffectiveNetWeight(it) }

    val soldBatches = batches.filter { it.status == GoldItemEntity.STATUS_SOLD }
    val soldCount = soldBatches.sumOf { InventoryStockChecker.resolveInventoryUnitCount(it) }
    val soldWeight = soldBatches.sumOf { InventoryStockChecker.resolveEffectiveNetWeight(it) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onViewKardex(rep) },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
        border = BorderStroke(1.dp, if (availableCount > 0) GoldPrimary.copy(alpha = 0.5f) else colors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // سربرگ مدل
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(GoldPrimary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Layers, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = modelTitle,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(GoldPrimary.copy(alpha = 0.15f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${PersianFormatters.toPersianDigits(totalBatches.toString())} پارت ورودی",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = GoldPrimary
                    )
                }
            }

            // شاخص‌های خلاصه مدل
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.cardBackground.copy(alpha = 0.7f))
                    .border(0.8.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("موجودی ویترین:", fontSize = 10.5.sp, color = colors.textSecondary)
                    Text(
                        text = "${PersianFormatters.toPersianDigits(availableCount.toString())} عدد (${PersianFormatters.formatWeight(availableWeight)}g)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (availableCount > 0) EmeraldGlow else colors.textSecondary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("فروش‌رفته:", fontSize = 10.5.sp, color = colors.textSecondary)
                    Text(
                        text = "${PersianFormatters.toPersianDigits(soldCount.toString())} عدد (${PersianFormatters.formatWeight(soldWeight)}g)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (soldCount > 0) AmberWarn else colors.textSecondary
                    )
                }
            }

            // دکمه‌های اقدام روی مدل
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onViewKardex(rep) },
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.HistoryEdu, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("سوابق پارت‌ها (کارتکس)", fontSize = 11.sp, color = GoldPrimary, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { onRestock(rep) },
                    modifier = Modifier
                        .weight(0.9f)
                        .height(34.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGlow),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.PostAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("+ شارژ پارت جدید", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun createTempCameraUri(context: android.content.Context): android.net.Uri {
    val tempFile = java.io.File(context.cacheDir, "camera_product_${System.currentTimeMillis()}.jpg")
    return androidx.core.content.FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        tempFile
    )
}

@Composable
private fun SelectAllInventoryTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    singleLine: Boolean = true,
    readOnly: Boolean = false,
    textStyle: androidx.compose.ui.text.TextStyle? = null
) {
    val colors = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }
    var tfValue by remember(value) {
        mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
    }

    LaunchedEffect(value) {
        if (tfValue.text != value) {
            tfValue = TextFieldValue(text = value, selection = TextRange(value.length))
        }
    }

    LaunchedEffect(isFocused) {
        if (isFocused && tfValue.text.isNotEmpty()) {
            kotlinx.coroutines.delay(60L)
            tfValue = tfValue.copy(selection = TextRange(0, tfValue.text.length))
        }
    }

    OutlinedTextField(
        value = tfValue,
        onValueChange = { newTfValue ->
            tfValue = newTfValue
            if (newTfValue.text != value) {
                onValueChange(newTfValue.text)
            }
        },
        label = { Text(label, fontSize = 11.5.sp) },
        placeholder = placeholder?.let {
            { Text(it, fontSize = 11.5.sp, color = colors.textSecondary) }
        },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        keyboardOptions = keyboardOptions,
        singleLine = singleLine,
        readOnly = readOnly,
        textStyle = textStyle ?: androidx.compose.ui.text.TextStyle(
            color = colors.textPrimary,
            fontSize = 13.5.sp
        ),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = if (colors.isDark && colors.isGlass) colors.inputBackground else if (colors.isDark) Color(0xFF132230) else Color(0xFFF8F5EE),
            unfocusedContainerColor = if (colors.isDark && colors.isGlass) colors.inputBackground else if (colors.isDark) Color(0xFF132230) else Color(0xFFF8F5EE),
            focusedBorderColor = GoldPrimary.copy(alpha = 0.85f),
            unfocusedBorderColor = if (colors.isDark && colors.isGlass) colors.inputBorder else ModernBlueBorder.copy(alpha = 0.40f),
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary,
            focusedLabelColor = GoldPrimary,
            unfocusedLabelColor = colors.textSecondary
        ),
        modifier = modifier.onFocusChanged { focusState ->
            isFocused = focusState.isFocused
        }
    )
}

@Composable
private fun InventoryQuantityField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "تعداد",
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val currentQty = value.toIntOrNull() ?: 1

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        SelectAllInventoryTextField(
            value = value,
            onValueChange = { onValueChange(it.filter { ch -> ch.isDigit() }) },
            label = label,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            ),
            // در حالت RTL:
            // leadingIcon در سمت راست ظاهر می‌شود -> دکمه + (افزایش)
            leadingIcon = {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = false, radius = 16.dp, color = GoldPrimary.copy(alpha = 0.3f))
                        ) {
                            val newQty = currentQty + 1
                            onValueChange(newQty.toString())
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "افزایش تعداد",
                        tint = GoldPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            },
            // trailingIcon در سمت چپ ظاهر می‌شود -> دکمه - (کاهش)
            trailingIcon = {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = false, radius = 16.dp, color = colors.textPrimary.copy(alpha = 0.2f))
                        ) {
                            val newQty = (currentQty - 1).coerceAtLeast(1)
                            onValueChange(newQty.toString())
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "کاهش تعداد",
                        tint = if (colors.isDark) Color(0xFFE2E8F0) else Color(0xFF334155),
                        modifier = Modifier.size(17.dp)
                    )
                }
            },
            modifier = modifier
        )
    }
}

@Composable
private fun AddGoldItemDialog(
    categories: List<String>,
    nextModelId: Long = 1L,
    existingBarcodes: Set<String> = emptySet(),
    onOpenManageCategories: () -> Unit,
    onDismiss: () -> Unit,
    onSaveToInventory: (
        category: String,
        title: String,
        goldType: String,
        weight: Double,
        carat: Int,
        stoneWeight: Double,
        wagePercent: Double,
        wageAmount: Long,
        purchasePrice: Long,
        profitPercent: Double,
        quantity: Int,
        accessories: String,
        location: String,
        customBarcode: String?,
        notes: String,
        imageUri: String,
        meltingFee: Long,
        burnedExpense: Long,
        assayNumber: String,
        purchaseWagePercent: Double,
        purchaseTaxPercent: Double
    ) -> Unit,
    onSaveAndPrint: (
        category: String,
        title: String,
        goldType: String,
        weight: Double,
        carat: Int,
        stoneWeight: Double,
        wagePercent: Double,
        wageAmount: Long,
        purchasePrice: Long,
        profitPercent: Double,
        quantity: Int,
        accessories: String,
        location: String,
        customBarcode: String?,
        notes: String,
        imageUri: String,
        meltingFee: Long,
        burnedExpense: Long,
        assayNumber: String,
        purchaseWagePercent: Double,
        purchaseTaxPercent: Double
    ) -> Unit
) {
    val colors = LocalAppColors.current

    val defaultInitialCategory = categories.firstOrNull() ?: "انگشتر"
    var selectedCategory by remember(categories) { mutableStateOf(defaultInitialCategory) }
    val isPureAbshodehOnly = selectedCategory == "طلا آبشده" ||
        selectedCategory == "آبشده" ||
        selectedCategory == "ابشده" ||
        selectedCategory == "طلای آبشده" ||
        ((selectedCategory.contains("آبشده") || selectedCategory.contains("ابشده")) && selectedCategory != "شمش")
    var selectedLocation by remember { mutableStateOf(GoldItemEntity.LOCATION_SHOWCASE) }
    var title by remember { mutableStateOf(defaultInitialCategory) }
    val isAbshodeh = selectedCategory == "شمش" || selectedCategory == "طلا آبشده" || selectedCategory == "آبشده" || title.contains("آبشده") || title.contains("شمش")
    val isCoinCategory = selectedCategory == "سکه"
    val isParsianCoin = (isCoinCategory && (title == "سکه پارسیان" || title.contains("پارسیان"))) || selectedCategory.contains("پارسیان")
    val isBankCoin = isCoinCategory && !isParsianCoin
    val showStoneWeightAndAccessories = !isAbshodeh && !isCoinCategory
    val showCaratInput = !isCoinCategory
    val showGrossWeight = !isBankCoin
    val showNetWeightBanner = !isBankCoin
    var weightInput by remember { mutableStateOf("") }
    var caratInput by remember { mutableStateOf("750") }
    var stoneWeightInput by remember { mutableStateOf("") }
    var profitPercentInput by remember { mutableStateOf("7") }
    var wagePercentInput by remember { mutableStateOf("") }
    var purchaseWagePercentInput by remember { mutableStateOf("") }
    var taxPercentInput by remember { mutableStateOf("0") }
    var quantityInput by remember { mutableStateOf("1") }
    var accessoriesInput by remember { mutableStateOf("") }
    var purchasePriceInput by remember { mutableStateOf("") }
    var meltingFeeInput by remember { mutableStateOf("") }
    var burnedExpenseInput by remember { mutableStateOf("") }
    var assayNumberInput by remember { mutableStateOf("") }
    var barcodeInput by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var imageUri by remember { mutableStateOf("") }
    val unsavedAddImageToken = remember { "form_add_gold_${java.util.UUID.randomUUID()}" }
    androidx.compose.runtime.DisposableEffect(imageUri) {
        if (imageUri.isNotBlank()) {
            com.example.data.util.ProductImageStorage.protectImages(unsavedAddImageToken, listOf(imageUri))
        } else {
            com.example.data.util.ProductImageStorage.unprotectImages(unsavedAddImageToken)
        }
        onDispose {
            com.example.data.util.ProductImageStorage.unprotectImages(unsavedAddImageToken)
        }
    }
    var manufacturers by remember { mutableStateOf(listOf("تهران", "اصفهان", "یزد", "تبریز", "مشهد", "کارگاه تابان", "طلاسازی آریا", "متفرقه")) }
    var selectedManufacturer by remember { mutableStateOf("") }
    var showManageManufacturersDialog by remember { mutableStateOf(false) }
    var showConfirmSaveDialog by remember { mutableStateOf(false) }
    var isPrintAfterSave by remember { mutableStateOf(false) }
    var keepFormOpenAfterSave by remember { mutableStateOf(false) }

    val caratFocusRequester = remember { FocusRequester() }
    val quantityFocusRequester = remember { FocusRequester() }
    val weightFocusRequester = remember { FocusRequester() }
    val profitFocusRequester = remember { FocusRequester() }
    val taxFocusRequester = remember { FocusRequester() }
    val assayNumberFocusRequester = remember { FocusRequester() }

    var caratError by remember { mutableStateOf<String?>(null) }
    var quantityError by remember { mutableStateOf<String?>(null) }
    var weightError by remember { mutableStateOf<String?>(null) }
    var profitError by remember { mutableStateOf<String?>(null) }
    var taxError by remember { mutableStateOf<String?>(null) }
    var assayNumberError by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    var suggestionRefreshKey by remember { mutableIntStateOf(0) }
    val categorySuggestions = remember(selectedCategory, context, suggestionRefreshKey) {
        com.example.data.preferences.InventorySuggestionPreferences.getSuggestionsForCategory(context, selectedCategory)
    }
    val imageScope = rememberCoroutineScope()
    var isCompressingImage by remember { mutableStateOf(false) }
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = tempCameraUri
        if (success && capturedUri != null) {
            isCompressingImage = true
            imageScope.launch {
                val savedInternalUri = com.example.data.util.ImageCompressorUtil.compressAndSaveImageAsync(
                    context = context,
                    sourceUri = capturedUri,
                    protectToken = unsavedAddImageToken
                )
                if (savedInternalUri != null) {
                    imageUri = savedInternalUri
                }
                isCompressingImage = false
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isCompressingImage = true
            imageScope.launch {
                val savedInternalUri = com.example.data.util.ImageCompressorUtil.compressAndSaveImageAsync(
                    context = context,
                    sourceUri = uri,
                    protectToken = unsavedAddImageToken
                )
                if (savedInternalUri != null) {
                    imageUri = savedInternalUri
                }
                isCompressingImage = false
            }
        }
    }

    // پیش‌نمایش وزن خالص و کد بارکد
    val parsedWeight = PersianFormatters.parseAmount(weightInput)
    val parsedStoneWeight = PersianFormatters.parseAmount(stoneWeightInput)
    val calculatedNetWeight = (parsedWeight - parsedStoneWeight).coerceAtLeast(0.0)
    val parsedCarat = caratInput.toIntOrNull() ?: 750

    val addQtyForBarcode = if (isPureAbshodehOnly) 1 else (quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1)
    val isPackagedSerialAdd = GoldBarcodeUtil.isPackagedSerialCategory(selectedCategory, title, barcodeInput)
    var barcodeRefreshSeed by remember(nextModelId) { mutableIntStateOf(0) }
    val generatedBarcodePreview = remember(selectedCategory, title, nextModelId, barcodeRefreshSeed, existingBarcodes, addQtyForBarcode, isPackagedSerialAdd) {
        var attemptPart = 1
        var candidate = GoldBarcodeUtil.generateStructuredBarcode(
            category = selectedCategory,
            title = title,
            parentId = nextModelId + barcodeRefreshSeed,
            partNumber = attemptPart,
            existingBarcodes = existingBarcodes
        )
        if (isPackagedSerialAdd && addQtyForBarcode > 1) {
            var guard = 0
            while (guard < 50) {
                val serials = GoldBarcodeUtil.generateBatchSerialList(candidate, addQtyForBarcode)
                if (serials.none { existingBarcodes.contains(it) }) break
                attemptPart++
                candidate = GoldBarcodeUtil.generateStructuredBarcode(
                    category = selectedCategory,
                    title = title,
                    parentId = nextModelId + barcodeRefreshSeed,
                    partNumber = attemptPart,
                    existingBarcodes = existingBarcodes
                )
                guard++
            }
        }
        candidate
    }
    val effectiveBarcodePreview = barcodeInput.trim().let { GoldBarcodeUtil.normalizeBarcodeToken(it) }.ifBlank { generatedBarcodePreview }
    val liveSerialPreview = remember(effectiveBarcodePreview, addQtyForBarcode, isPackagedSerialAdd) {
        if (isPackagedSerialAdd && addQtyForBarcode > 1) {
            GoldBarcodeUtil.generateBatchSerialList(effectiveBarcodePreview, addQtyForBarcode)
        } else emptyList()
    }

    val isImeVisible = WindowInsets.isImeVisible
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    BackHandler(enabled = isImeVisible) {
        keyboardController?.hide()
        focusManager.clearFocus()
    }

    Dialog(
        onDismissRequest = {
            if (!isImeVisible) {
                onDismiss()
            } else {
                keyboardController?.hide()
                focusManager.clearFocus()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !isImeVisible
        )
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (colors.isDark && colors.isGlass) colors.sheetBackground else if (colors.isDark) Color(0xFF0F1D28) else Color(0xFFFFFFFF)
            ),
            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "ثبت ورود قطعه طلا به انبار",
                    color = GoldPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

                // دکمه انتخاب عکس محصول (گالری و دوربین با فشرده‌سازی WebP)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.cardElevated)
                                .border(1.5.dp, GoldPrimary.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isCompressingImage) {
                                CircularProgressIndicator(
                                    color = GoldPrimary,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(26.dp)
                                )
                            } else if (imageUri.isNotBlank()) {
                                ProductThumbnailImage(
                                    imageRef = imageUri,
                                    contentDescription = "عکس محصول",
                                    contentScale = ContentScale.Crop,
                                    preferThumbnail = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.AddAPhoto,
                                    contentDescription = null,
                                    tint = GoldPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.8f)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("گالری", fontSize = 11.sp, color = GoldPrimary, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    try {
                                        val tempUri = createTempCameraUri(context)
                                        tempCameraUri = tempUri
                                        cameraLauncher.launch(tempUri)
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("دوربین 📷", fontSize = 11.sp, color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // انتخاب دسته‌بندی با دکمه مدیریت دسته‌ها
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("دسته‌بندی طلا:", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onOpenManageCategories) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("مدیریت دسته‌ها", fontSize = 11.5.sp, color = GoldPrimary)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        val isSelected = selectedCategory == cat
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedCategory = cat
                                title = cat
                                assayNumberError = null
                                if (cat == "طلا آبشده" || cat == "آبشده" || cat == "ابشده" || cat == "طلای آبشده") {
                                    quantityInput = "1"
                                    quantityError = null
                                }
                                if (cat == "سکه") {
                                    title = "سکه تمام امامی"
                                    weightInput = "8.133"
                                    caratInput = "900"
                                    weightError = null
                                    caratError = null
                                }
                            },
                            label = { Text(cat, fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldPrimary,
                                selectedLabelColor = Color.Black
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = if (isSelected) GoldPrimary else if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder,
                                borderWidth = 1.5.dp
                            )
                        )
                    }
                }

                // انتخاب نوع سکه با پر کردن خودکار وزن و عیار استاندارد
                if (selectedCategory == "سکه") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("نوع سکه:", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    val coinList = listOf(
                        Triple("سکه تمام امامی", "8.133", "900"),
                        Triple("سکه بهار آزادی", "8.133", "900"),
                        Triple("نیم سکه بهار آزادی", "4.066", "900"),
                        Triple("ربع سکه بهار آزادی", "2.033", "900"),
                        Triple("سکه گرمی", "1.010", "900"),
                        Triple("سکه پارسیان", "1.0", "750")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        coinList.forEach { (coinName, defaultW, defaultC) ->
                            val isSel = title == coinName
                            FilterChip(
                                selected = isSel,
                                onClick = {
                                    title = coinName
                                    weightInput = defaultW
                                    caratInput = defaultC
                                },
                                label = { Text(coinName, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldPrimary.copy(alpha = 0.25f),
                                    selectedLabelColor = GoldPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSel,
                                    borderColor = if (isSel) GoldPrimary else if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder,
                                    borderWidth = 1.5.dp
                                )
                            )
                        }
                    }
                }

                // انتخاب عیار شمش
                if (selectedCategory == "شمش") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("عیار شمش:", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("۲۴ عیار (۹۹۹)" to "999", "۱۸ عیار (۷۵۰)" to "750").forEach { (label, cValue) ->
                            val isSel = caratInput == cValue
                            FilterChip(
                                selected = isSel,
                                onClick = {
                                    caratInput = cValue
                                    if (title.isBlank() || title.startsWith("شمش")) {
                                        title = "شمش $label"
                                    }
                                },
                                label = { Text(label, fontSize = 11.5.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldPrimary.copy(alpha = 0.25f),
                                    selectedLabelColor = GoldPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSel,
                                    borderColor = if (isSel) GoldPrimary else if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder,
                                    borderWidth = 1.5.dp
                                )
                            )
                        }
                    }
                }

                // انتخاب موقعیت فیزیکی کالا (ویترین، گاوصندوق، کارگاه، پشت ویترین)
                Spacer(modifier = Modifier.height(8.dp))
                Text("موقعیت فیزیکی نگهداری طلا:", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GoldItemEntity.ALL_LOCATIONS.forEach { loc ->
                        val isLocSel = selectedLocation == loc
                        FilterChip(
                            selected = isLocSel,
                            onClick = { selectedLocation = loc },
                            label = { Text(loc, fontSize = 11.sp, fontWeight = if (isLocSel) FontWeight.Bold else FontWeight.Normal) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ModernBlue.copy(alpha = 0.25f),
                                selectedLabelColor = ModernBlue,
                                containerColor = colors.cardElevated,
                                labelColor = colors.textSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isLocSel,
                                borderColor = if (isLocSel) ModernBlue else colors.cardBorder
                            )
                        )
                    }
                }

                // عنوان / مدل قطعه
                if (!isBankCoin) {
                    Spacer(modifier = Modifier.height(8.dp))
                    GoldInputField(
                        label = if (isParsianCoin) "عنوان / عیار پارسیان (مثلاً پارسیان ۵۰۰ سوت)" else "عنوان / مدل قطعه (مثلاً شیر نشان، تراش، ساده)",
                        value = title,
                        onValueChange = { title = it },
                        trailingIcon = Icons.Default.Info,
                        iconTint = GoldLight,
                        keyboardType = KeyboardType.Text,
                        visualTransformation = VisualTransformation.None,
                        suggestion = categorySuggestions.title,
                        suggestions = categorySuggestions.titleList,
                        onApplySuggestion = { title = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // ۱. ردیف اول: قیمت خرید گرمی  -  اجرت خرید
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GoldInputField(
                        label = when {
                            isBankCoin -> "قیمت خرید هر عدد سکه (تومان)"
                            isAbshodeh || isPureAbshodehOnly -> "قیمت خرید طلای ۱۸ عیار (تومان)"
                            else -> "قیمت خرید گرمی (تومان)"
                        },
                        value = purchasePriceInput,
                        onValueChange = { purchasePriceInput = PersianFormatters.sanitizeDecimalInput(it) },
                        trailingIcon = Icons.Default.MonetizationOn,
                        iconTint = GoldLight,
                        keyboardType = KeyboardType.Number,
                        visualTransformation = ThousandsSeparatorVisualTransformation(),
                        suggestion = categorySuggestions.purchasePrice,
                        suggestions = categorySuggestions.purchasePriceList,
                        onApplySuggestion = { purchasePriceInput = it },
                        modifier = Modifier.weight(1.3f)
                    )

                    GoldInputField(
                        label = "اجرت ساخت خرید",
                        value = purchaseWagePercentInput,
                        onValueChange = { purchaseWagePercentInput = it },
                        trailingIcon = Icons.Default.Percent,
                        iconTint = GoldLight,
                        keyboardType = KeyboardType.Decimal,
                        visualTransformation = VisualTransformation.None,
                        suggestion = categorySuggestions.purchaseWage,
                        suggestions = categorySuggestions.purchaseWageList,
                        onApplySuggestion = { purchaseWagePercentInput = it },
                        modifier = Modifier.weight(1.1f)
                    )
                }

                // ردیف اختصاصی هزینه‌های ذوب و سوخت‌شده (فقط برای دسته‌بندی آبشده - به غیر از شمش)
                if (isPureAbshodehOnly) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GoldInputField(
                            label = "هزینه ذوب و ری‌گیری (تومان)",
                            value = meltingFeeInput,
                            onValueChange = { meltingFeeInput = PersianFormatters.sanitizeDecimalInput(it) },
                            trailingIcon = Icons.Default.LocalFireDepartment,
                            iconTint = Color(0xFFF97316),
                            keyboardType = KeyboardType.Number,
                            visualTransformation = ThousandsSeparatorVisualTransformation(),
                            modifier = Modifier.weight(1f)
                        )

                        GoldInputField(
                            label = "هزینه سوخت‌شده (تومان)",
                            value = burnedExpenseInput,
                            onValueChange = { burnedExpenseInput = PersianFormatters.sanitizeDecimalInput(it) },
                            trailingIcon = Icons.Default.MonetizationOn,
                            iconTint = Color(0xFFEF4444),
                            keyboardType = KeyboardType.Number,
                            visualTransformation = ThousandsSeparatorVisualTransformation(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // ۲. ردیف دوم: تعداد  -  وزن ناخالص  -  عیار
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!isPureAbshodehOnly) {
                        GoldQuantityInputField(
                            label = "تعداد",
                            value = quantityInput,
                            onValueChange = {
                                quantityInput = it
                                quantityError = null
                            },
                            onIncrement = {
                                val cur = quantityInput.toIntOrNull() ?: 1
                                quantityInput = (cur + 1).toString()
                                quantityError = null
                            },
                            onDecrement = {
                                val cur = quantityInput.toIntOrNull() ?: 1
                                quantityInput = (cur - 1).coerceAtLeast(1).toString()
                                quantityError = null
                            },
                            trailingIcon = Icons.Default.FormatListNumbered,
                            iconTint = GoldLight,
                            isError = quantityError != null,
                            errorMessage = quantityError,
                            focusRequester = quantityFocusRequester,
                            modifier = Modifier.weight(1.2f)
                        )
                    }

                    if (showGrossWeight) {
                        if (isParsianCoin) {
                            ParsianWeightSpinner(
                                selectedWeightInput = weightInput,
                                onWeightSelected = {
                                    weightInput = it
                                    weightError = null
                                },
                                isError = weightError != null,
                                errorMessage = weightError,
                                modifier = Modifier.weight(1.4f)
                            )
                        } else if (selectedCategory == "شمش") {
                            IngotWeightSpinner(
                                selectedWeightInput = weightInput,
                                onWeightSelected = {
                                    weightInput = it
                                    weightError = null
                                },
                                isError = weightError != null,
                                errorMessage = weightError,
                                modifier = Modifier.weight(1.4f)
                            )
                        } else {
                            GoldInputField(
                                label = "وزن ناخالص (گرم) *",
                                value = weightInput,
                                onValueChange = {
                                    weightInput = it
                                    weightError = null
                                },
                                trailingIcon = Icons.Default.Scale,
                                iconTint = CyanAccent,
                                keyboardType = KeyboardType.Decimal,
                                visualTransformation = VisualTransformation.None,
                                isError = weightError != null,
                                errorMessage = weightError,
                                focusRequester = weightFocusRequester,
                                modifier = Modifier.weight(1.3f)
                            )
                        }
                    }

                    if (showCaratInput) {
                        GoldInputField(
                            label = "عیار",
                            value = caratInput,
                            onValueChange = {
                                caratInput = it
                                caratError = null
                            },
                            trailingIcon = Icons.Default.Category,
                            iconTint = GoldLight,
                            keyboardType = KeyboardType.Number,
                            visualTransformation = VisualTransformation.None,
                            isError = caratError != null,
                            errorMessage = caratError,
                            focusRequester = caratFocusRequester,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                }

                // ۳. ردیف سوم: کسر سنگ  -  متعلقات
                if (showStoneWeightAndAccessories) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GoldInputField(
                            label = "کسر سنگ (گرم)",
                            value = stoneWeightInput,
                            onValueChange = { stoneWeightInput = it },
                            trailingIcon = Icons.Default.Scale,
                            iconTint = Color(0xFFEF4444),
                            keyboardType = KeyboardType.Decimal,
                            visualTransformation = VisualTransformation.None,
                            suggestion = categorySuggestions.stoneWeight,
                            suggestions = categorySuggestions.stoneWeightList,
                            onApplySuggestion = { stoneWeightInput = it },
                            modifier = Modifier.weight(1.1f)
                        )

                        GoldInputField(
                            label = "متعلقات (تومان)",
                            value = accessoriesInput,
                            onValueChange = { accessoriesInput = PersianFormatters.sanitizeDecimalInput(it) },
                            trailingIcon = Icons.Default.MonetizationOn,
                            iconTint = CyanAccent,
                            keyboardType = KeyboardType.Number,
                            visualTransformation = ThousandsSeparatorVisualTransformation(),
                            modifier = Modifier.weight(1.2f)
                        )
                    }
                }

                // ۴. بنر نمایش زنده وزن خالص
                if (showNetWeightBanner) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val qty = if (isPureAbshodehOnly) 1 else (quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1)
                    val isIngotCat = selectedCategory == "شمش" || title.startsWith("شمش")
                    val displayNetWeight = if (isParsianCoin || isIngotCat) (parsedWeight * qty) else calculatedNetWeight
                    val converted750 = if (isAbshodeh && parsedCarat > 0) ((displayNetWeight * parsedCarat) / 750.0) else null
                    val formulaSubtitle = if (isParsianCoin || isIngotCat) {
                        "${PersianFormatters.toPersianDigits(qty.toString())} عدد × ${PersianFormatters.formatWeight(parsedWeight)} گرم"
                    } else null

                    CalculatedNetWeightBanner(
                        calculatedNetWeight = displayNetWeight,
                        formulaSubtitle = formulaSubtitle,
                        convertedWeight750 = converted750
                    )
                }

                // ۵. ردیف چهارم: اجرت ساخت فروش  -  سود فروشگاه  -  ارزش افزوده
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!isCoinCategory && !isPureAbshodehOnly) {
                        GoldInputField(
                            label = "اجرت ساخت فروش",
                            value = wagePercentInput,
                            onValueChange = { wagePercentInput = it },
                            trailingIcon = Icons.Default.Percent,
                            iconTint = Color(0xFFA78BFA),
                            keyboardType = KeyboardType.Decimal,
                            visualTransformation = VisualTransformation.None,
                            suggestion = categorySuggestions.saleWage,
                            suggestions = categorySuggestions.saleWageList,
                            onApplySuggestion = { wagePercentInput = it },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    GoldInputField(
                        label = "سود فروشگاه (%)",
                        value = profitPercentInput,
                        onValueChange = {
                            profitPercentInput = it
                            profitError = null
                        },
                        trailingIcon = Icons.Default.TrendingUp,
                        iconTint = EmeraldGlow,
                        keyboardType = KeyboardType.Decimal,
                        visualTransformation = VisualTransformation.None,
                        isError = profitError != null,
                        errorMessage = profitError,
                        focusRequester = profitFocusRequester,
                        suggestion = categorySuggestions.profit,
                        suggestions = categorySuggestions.profitList,
                        onApplySuggestion = {
                            profitPercentInput = it
                            profitError = null
                        },
                        modifier = Modifier.weight(1f)
                    )

                    if (!isCoinCategory) {
                        GoldInputField(
                            label = "ارزش افزوده",
                            value = taxPercentInput,
                            onValueChange = {
                                taxPercentInput = it
                                taxError = null
                            },
                            trailingIcon = Icons.Default.Percent,
                            iconTint = CyanAccent,
                            keyboardType = KeyboardType.Decimal,
                            visualTransformation = VisualTransformation.None,
                            isError = taxError != null,
                            errorMessage = taxError,
                            focusRequester = taxFocusRequester,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // خلاصه برآورد مالکیتی و فروش طلا (بهای خرید vs ارزش فروش ویترین)
                val abshodehConvertedWeight750 = if (isAbshodeh && parsedCarat > 0) ((calculatedNetWeight * parsedCarat) / 750.0) else null
                DualCalculationSummaryCard(
                    netWeight = if (showNetWeightBanner) calculatedNetWeight else 0.0,
                    purchasePricePerGram = PersianFormatters.parseToman(purchasePriceInput),
                    purchaseWagePercent = PersianFormatters.parseAmount(purchaseWagePercentInput),
                    saleWagePercent = if (isCoinCategory || isPureAbshodehOnly) 0.0 else PersianFormatters.parseAmount(wagePercentInput),
                    profitPercent = PersianFormatters.parseAmount(profitPercentInput),
                    taxPercent = PersianFormatters.parseAmount(taxPercentInput),
                    accessoriesAmount = if (showStoneWeightAndAccessories) PersianFormatters.parseToman(accessoriesInput) else 0L,
                    quantity = if (isPureAbshodehOnly) 1 else (quantityInput.toIntOrNull() ?: 1),
                    isCoinCategory = isCoinCategory,
                    isParsianCoin = isParsianCoin,
                    isAbshodeh = isAbshodeh,
                    carat = parsedCarat,
                    convertedWeight750 = abshodehConvertedWeight750,
                    meltingFee = if (isPureAbshodehOnly) PersianFormatters.parseToman(meltingFeeInput) else 0L,
                    burnedExpense = if (isPureAbshodehOnly) PersianFormatters.parseToman(burnedExpenseInput) else 0L
                )

                if (isPureAbshodehOnly) {
                    Spacer(modifier = Modifier.height(10.dp))
                    GoldInputField(
                        label = "شماره انگ / آزمایشگاه *",
                        value = assayNumberInput,
                        onValueChange = {
                            assayNumberInput = it
                            assayNumberError = null
                        },
                        trailingIcon = Icons.Default.FactCheck,
                        iconTint = GoldPrimary,
                        keyboardType = KeyboardType.Text,
                        visualTransformation = VisualTransformation.None,
                        isError = assayNumberError != null,
                        errorMessage = assayNumberError,
                        focusRequester = assayNumberFocusRequester,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_item_assay_number_input")
                    )
                }

                // ۵. انتخاب یا جستجو سازنده طلا (کاملاً به صورت Spinner زیبا، نه تکست‌باکس)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("سازنده طلا / برند:", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { showManageManufacturersDialog = true }) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("مدیریت سازندگان", fontSize = 11.5.sp, color = GoldPrimary)
                    }
                }

                var expandedManufacturerDropdown by remember { mutableStateOf(false) }
                Box(modifier = Modifier.fillMaxWidth()) {
                    // ظاهر کاملاً Spinner مانند با آیکون و کادر شکیل
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (colors.isDark && colors.isGlass) colors.inputBackground else if (colors.isDark) Color(0xFF132230) else Color(0xFFF8F5EE))
                            .border(
                                width = 1.dp,
                                color = if (expandedManufacturerDropdown) GoldPrimary.copy(alpha = 0.85f) else if (colors.isDark && colors.isGlass) colors.inputBorder else ModernBlueBorder.copy(alpha = 0.40f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { expandedManufacturerDropdown = !expandedManufacturerDropdown }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storefront,
                                contentDescription = null,
                                tint = if (selectedManufacturer.isNotBlank()) GoldPrimary else colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = selectedManufacturer.ifBlank { "انتخاب سازنده طلا..." },
                                color = if (selectedManufacturer.isNotBlank()) colors.textPrimary else colors.textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = if (selectedManufacturer.isNotBlank()) FontWeight.Bold else FontWeight.Normal
                            )
                        }

                        Icon(
                            imageVector = if (expandedManufacturerDropdown) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                            contentDescription = "باز کردن منوی سازندگان",
                            tint = GoldPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = expandedManufacturerDropdown,
                        onDismissRequest = { expandedManufacturerDropdown = false },
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .background(colors.cardElevated)
                    ) {
                        DropdownMenuItem(
                            text = { Text("--- بدون مشخص کردن سازنده ---", fontSize = 12.sp, color = colors.textSecondary) },
                            onClick = {
                                selectedManufacturer = ""
                                expandedManufacturerDropdown = false
                            }
                        )
                        manufacturers.forEach { mfg ->
                            DropdownMenuItem(
                                text = { Text(mfg, fontSize = 12.5.sp, color = colors.textPrimary, fontWeight = FontWeight.Bold) },
                                onClick = {
                                    selectedManufacturer = mfg
                                    expandedManufacturerDropdown = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // ۶. کد بارکد با پیش‌نمایش، لیبل و هینت «خودکار تولید می‌شود»
                GoldInputField(
                    label = if (isPackagedSerialAdd && addQtyForBarcode > 1) "کد بارکد پایه پارت (سریالی)" else "کد بارکد قطعه",
                    value = barcodeInput,
                    onValueChange = { raw ->
                        val englishRaw = PersianFormatters.normalizeToEnglishDigits(raw)
                        val filtered = englishRaw.filter { ch ->
                            (ch in '0'..'9') || (ch in 'a'..'z') || (ch in 'A'..'Z') || ch == '-'
                        }.take(16)
                        barcodeInput = filtered
                    },
                    trailingIcon = Icons.Default.QrCodeScanner,
                    iconTint = GoldPrimary,
                    keyboardType = KeyboardType.Text,
                    visualTransformation = VisualTransformation.None,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_item_barcode_input")
                )

                if (liveSerialPreview.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(GoldPrimary.copy(alpha = 0.08f))
                            .border(1.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "بارکدهای سریالی داخل همین پارت (${PersianFormatters.toPersianDigits(liveSerialPreview.size.toString())} بسته):",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = GoldPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            liveSerialPreview.take(12).forEach { serial ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(GoldPrimary.copy(alpha = 0.16f))
                                        .border(0.7.dp, GoldPrimary.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = serial,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = GoldPrimary
                                    )
                                }
                            }
                            if (liveSerialPreview.size > 12) {
                                Text(
                                    text = "+${PersianFormatters.toPersianDigits((liveSerialPreview.size - 12).toString())} مورد دیگر تا ${liveSerialPreview.last()}",
                                    fontSize = 10.sp,
                                    color = colors.textSecondary,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                            }
                        }
                    }
                }

                fun checkSerialBarcodeCollision(): Boolean {
                    val customTrimmed = GoldBarcodeUtil.normalizeBarcodeToken(barcodeInput)
                    if (customTrimmed.isBlank()) return false
                    val candidateSerials = if (isPackagedSerialAdd && addQtyForBarcode > 1) {
                        GoldBarcodeUtil.generateBatchSerialList(customTrimmed, addQtyForBarcode)
                    } else listOf(customTrimmed)
                    val conflict = candidateSerials.firstOrNull { existingBarcodes.contains(it) }
                    if (conflict != null) {
                        android.widget.Toast.makeText(
                            context,
                            "بارکد «$conflict» قبلاً در انبار ثبت شده است. لطفاً کد دیگری وارد کنید.",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                        return true
                    }
                    return false
                }

                Spacer(modifier = Modifier.height(10.dp))

                // تیک باز ماندن فرم برای ثبت متوالی (فقط مخصوص دکمه «ثبت در انبار»)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (keepFormOpenAfterSave) GoldPrimary.copy(alpha = 0.08f)
                            else colors.cardElevated.copy(alpha = 0.6f)
                        )
                        .border(
                            width = 1.dp,
                            color = if (keepFormOpenAfterSave) GoldPrimary.copy(alpha = 0.45f) else colors.cardBorder,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { keepFormOpenAfterSave = !keepFormOpenAfterSave }
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .testTag("keep_add_form_open_checkbox"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = keepFormOpenAfterSave,
                        onCheckedChange = { keepFormOpenAfterSave = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = GoldPrimary,
                            checkmarkColor = Color.Black,
                            uncheckedColor = colors.textSecondary
                        )
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "باز ماندن فرم پس از «ثبت در انبار» (ثبت متوالی)",
                        fontSize = 11.5.sp,
                        fontWeight = if (keepFormOpenAfterSave) FontWeight.Bold else FontWeight.Medium,
                        color = if (keepFormOpenAfterSave) GoldPrimary else colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // دکمه‌های عملیاتی: انصراف، ثبت در انبار، ثبت و چاپ
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(0.7f)
                    ) {
                        Text("انصراف", color = colors.textSecondary, fontSize = 11.5.sp)
                    }

                    Button(
                        onClick = {
                            val vRes = validateGoldForm(
                                title = title,
                                selectedCategory = selectedCategory,
                                isCoinCategory = isCoinCategory,
                                showGrossWeight = showGrossWeight,
                                showCaratInput = showCaratInput,
                                weightInput = weightInput,
                                caratInput = caratInput,
                                profitPercentInput = profitPercentInput,
                                taxPercentInput = taxPercentInput,
                                quantityInput = if (isPureAbshodehOnly) "1" else quantityInput,
                                context = context
                            )

                            val isAssayMissing = isPureAbshodehOnly && assayNumberInput.trim().isBlank()
                            assayNumberError = if (isAssayMissing) "شماره انگ / آزمایشگاه الزامی است" else null

                            quantityError = vRes.quantityError
                            weightError = vRes.weightError
                            caratError = vRes.caratError
                            profitError = vRes.profitError
                            taxError = vRes.taxError

                            if (!vRes.isValid || isAssayMissing) {
                                if (vRes.isValid && isAssayMissing) {
                                    android.widget.Toast.makeText(context, "لطفاً شماره انگ / آزمایشگاه را وارد کنید.", android.widget.Toast.LENGTH_SHORT).show()
                                }
                                when {
                                    vRes.quantityError != null -> try { quantityFocusRequester.requestFocus() } catch (_: Exception) {}
                                    vRes.weightError != null -> try { weightFocusRequester.requestFocus() } catch (_: Exception) {}
                                    vRes.caratError != null -> try { caratFocusRequester.requestFocus() } catch (_: Exception) {}
                                    vRes.profitError != null -> try { profitFocusRequester.requestFocus() } catch (_: Exception) {}
                                    vRes.taxError != null -> try { taxFocusRequester.requestFocus() } catch (_: Exception) {}
                                    isAssayMissing -> try { assayNumberFocusRequester.requestFocus() } catch (_: Exception) {}
                                }
                                return@Button
                            }
                            if (checkSerialBarcodeCollision()) return@Button

                            isPrintAfterSave = false
                            showConfirmSaveDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                        border = BorderStroke(1.dp, GoldPrimary),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1.1f)
                    ) {
                        Text("ثبت در انبار", color = GoldPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val vRes = validateGoldForm(
                                title = title,
                                selectedCategory = selectedCategory,
                                isCoinCategory = isCoinCategory,
                                showGrossWeight = showGrossWeight,
                                showCaratInput = showCaratInput,
                                weightInput = weightInput,
                                caratInput = caratInput,
                                profitPercentInput = profitPercentInput,
                                taxPercentInput = taxPercentInput,
                                quantityInput = if (isPureAbshodehOnly) "1" else quantityInput,
                                context = context
                            )

                            val isAssayMissing = isPureAbshodehOnly && assayNumberInput.trim().isBlank()
                            assayNumberError = if (isAssayMissing) "شماره انگ / آزمایشگاه الزامی است" else null

                            quantityError = vRes.quantityError
                            weightError = vRes.weightError
                            caratError = vRes.caratError
                            profitError = vRes.profitError
                            taxError = vRes.taxError

                            if (!vRes.isValid || isAssayMissing) {
                                if (vRes.isValid && isAssayMissing) {
                                    android.widget.Toast.makeText(context, "لطفاً شماره انگ / آزمایشگاه را وارد کنید.", android.widget.Toast.LENGTH_SHORT).show()
                                }
                                when {
                                    vRes.quantityError != null -> try { quantityFocusRequester.requestFocus() } catch (_: Exception) {}
                                    vRes.weightError != null -> try { weightFocusRequester.requestFocus() } catch (_: Exception) {}
                                    vRes.caratError != null -> try { caratFocusRequester.requestFocus() } catch (_: Exception) {}
                                    vRes.profitError != null -> try { profitFocusRequester.requestFocus() } catch (_: Exception) {}
                                    vRes.taxError != null -> try { taxFocusRequester.requestFocus() } catch (_: Exception) {}
                                    isAssayMissing -> try { assayNumberFocusRequester.requestFocus() } catch (_: Exception) {}
                                }
                                return@Button
                            }
                            if (checkSerialBarcodeCollision()) return@Button

                            isPrintAfterSave = true
                            showConfirmSaveDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.Print, contentDescription = null, tint = Color.Black, modifier = Modifier.size(15.dp))
                            Text("ثبت و چاپ", color = Color.Black, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (showConfirmSaveDialog) {
            val unitW = PersianFormatters.parseAmount(weightInput)
            val qty = if (isPureAbshodehOnly) 1 else (quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1)
            val isIngotCat = selectedCategory == "شمش" || title.startsWith("شمش")
            val w = when {
                isBankCoin -> 0.0
                isIngotCat || isParsianCoin -> unitW * qty
                else -> unitW
            }
            val finalStoneWeight = if (showStoneWeightAndAccessories) parsedStoneWeight else 0.0
            val itemTitle = title.ifBlank { selectedCategory }

            AlertDialog(
                onDismissRequest = { showConfirmSaveDialog = false },
                icon = {
                    Icon(
                        imageVector = if (isPrintAfterSave) Icons.Default.Print else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = GoldPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Text(
                        text = if (isPrintAfterSave) "تأیید ثبت و چاپ کالا" else "تأیید ثبت کالا در انبار",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = colors.textPrimary
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "آیا از ثبت این کالا در انبار اطمینان دارید؟",
                            fontSize = 12.5.sp,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (colors.isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9)
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("عنوان:", fontSize = 11.5.sp, color = colors.textMuted)
                                    Text(itemTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("دسته‌بندی:", fontSize = 11.5.sp, color = colors.textMuted)
                                    Text(selectedCategory, fontSize = 12.sp, color = colors.textPrimary)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("تعداد:", fontSize = 11.5.sp, color = colors.textMuted)
                                    Text("$qty عدد", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GoldPrimary)
                                }
                                if (!isBankCoin) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("وزن:", fontSize = 11.5.sp, color = colors.textMuted)
                                        Text("${PersianFormatters.formatWeight(w)} گرم", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldGlow)
                                    }
                                }
                                if (liveSerialPreview.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("بارکدهای سریالی:", fontSize = 11.5.sp, color = colors.textMuted)
                                        Text(
                                            text = "${liveSerialPreview.first()} تا ${liveSerialPreview.last()}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GoldPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showConfirmSaveDialog = false
                            val prof = profitPercentInput.toDoubleOrNull() ?: 7.0
                            val combinedNotes = buildString {
                                if (selectedManufacturer.isNotBlank()) append("سازنده: $selectedManufacturer")
                                if (purchaseWagePercentInput.isNotBlank()) {
                                    if (isNotEmpty()) append(" | ")
                                    append("اجرت خرید: ${purchaseWagePercentInput}%")
                                }
                                if (notes.isNotBlank()) {
                                    if (isNotEmpty()) append(" | ")
                                    append(notes)
                                }
                            }
                            val effectiveBarcode = barcodeInput.trim().ifBlank { generatedBarcodePreview }
                            com.example.data.preferences.InventorySuggestionPreferences.saveSuggestions(
                                context = context,
                                category = selectedCategory,
                                title = title,
                                purchasePrice = purchasePriceInput,
                                purchaseWage = purchaseWagePercentInput,
                                saleWage = if (isCoinCategory || isPureAbshodehOnly) "" else wagePercentInput,
                                profit = profitPercentInput,
                                stoneWeight = stoneWeightInput
                            )
                            suggestionRefreshKey++

                            val parsedMeltingFee = if (isPureAbshodehOnly) PersianFormatters.parseToman(meltingFeeInput) else 0L
                            val parsedBurnedExpense = if (isPureAbshodehOnly) PersianFormatters.parseToman(burnedExpenseInput) else 0L

                            val trimmedAssayNumber = if (isPureAbshodehOnly) assayNumberInput.trim() else ""
                            val finalSaleWagePercent = if (isCoinCategory || isPureAbshodehOnly) 0.0 else PersianFormatters.parseAmount(wagePercentInput)

                            val parsedPurchaseWagePercent = PersianFormatters.parseAmount(purchaseWagePercentInput).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                            val parsedPurchaseTaxPercent = if (isCoinCategory) {
                                0.0
                            } else {
                                PersianFormatters.parseAmount(taxPercentInput).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                            }

                            if (isPrintAfterSave) {
                                onSaveAndPrint(
                                    selectedCategory,
                                    itemTitle,
                                    selectedCategory,
                                    w,
                                    parsedCarat,
                                    finalStoneWeight,
                                    finalSaleWagePercent,
                                    0L,
                                    PersianFormatters.parseToman(purchasePriceInput),
                                    prof,
                                    qty,
                                    accessoriesInput,
                                    selectedLocation,
                                    effectiveBarcode,
                                    combinedNotes,
                                    imageUri,
                                    parsedMeltingFee,
                                    parsedBurnedExpense,
                                    trimmedAssayNumber,
                                    parsedPurchaseWagePercent,
                                    parsedPurchaseTaxPercent
                                )
                                android.widget.Toast.makeText(context, "کالا با موفقیت ثبت و برای چاپ ارسال شد.", android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                onSaveToInventory(
                                    selectedCategory,
                                    itemTitle,
                                    selectedCategory,
                                    w,
                                    parsedCarat,
                                    finalStoneWeight,
                                    finalSaleWagePercent,
                                    0L,
                                    PersianFormatters.parseToman(purchasePriceInput),
                                    prof,
                                    qty,
                                    accessoriesInput,
                                    selectedLocation,
                                    effectiveBarcode,
                                    combinedNotes,
                                    imageUri,
                                    parsedMeltingFee,
                                    parsedBurnedExpense,
                                    trimmedAssayNumber,
                                    parsedPurchaseWagePercent,
                                    parsedPurchaseTaxPercent
                                )
                                android.widget.Toast.makeText(context, "کالا با موفقیت در انبار ثبت شد.", android.widget.Toast.LENGTH_SHORT).show()
                            }

                            // پاک‌سازی فرم جهت ثبت کالا بعدی
                            weightInput = ""
                            stoneWeightInput = ""
                            wagePercentInput = ""
                            meltingFeeInput = ""
                            burnedExpenseInput = ""
                            assayNumberInput = ""
                            assayNumberError = null
                            barcodeInput = ""
                            barcodeRefreshSeed++
                            accessoriesInput = ""
                            imageUri = ""
                            quantityInput = "1"
                            selectedManufacturer = ""

                            // بسته شدن فرم پس از «ثبت در انبار» در صورت خاموش بودن تیک ثبت متوالی (بدون تاثیر بر «ثبت و چاپ»)
                            if (!isPrintAfterSave && !keepFormOpenAfterSave) {
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("تأیید", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showConfirmSaveDialog = false }
                    ) {
                        Text("انصراف", color = colors.textSecondary, fontSize = 12.sp)
                    }
                },
                containerColor = colors.cardElevated,
                shape = RoundedCornerShape(14.dp)
            )
        }

        if (showManageManufacturersDialog) {
            ManageManufacturersDialog(
                manufacturers = manufacturers,
                onAddManufacturer = { newMfg ->
                    if (newMfg.isNotBlank() && !manufacturers.contains(newMfg)) {
                        manufacturers = manufacturers + newMfg.trim()
                        selectedManufacturer = newMfg.trim()
                    }
                },
                onDeleteManufacturer = { mfg ->
                    manufacturers = manufacturers.filter { it != mfg }
                    if (selectedManufacturer == mfg) selectedManufacturer = ""
                },
                onDismiss = { showManageManufacturersDialog = false }
            )
        }
    }
}

@Composable
private fun ManageCategoriesDialog(
    categories: List<String>,
    onAddCategory: (String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onRenameCategory: (oldName: String, newName: String) -> Unit,
    onReorderCategories: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current

    var newCategoryText by remember { mutableStateOf("") }
    var editingCategory by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }

    val isImeVisible = WindowInsets.isImeVisible
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    BackHandler(enabled = isImeVisible) {
        keyboardController?.hide()
        focusManager.clearFocus()
    }

    Dialog(
        onDismissRequest = {
            if (!isImeVisible) {
                onDismiss()
            } else {
                keyboardController?.hide()
                focusManager.clearFocus()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !isImeVisible
        )
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (colors.isDark && colors.isGlass) colors.sheetBackground else if (colors.isDark) Color(0xFF0F1D28) else Color(0xFFFFFFFF)
            ),
            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Category, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(20.dp))
                        Text("مدیریت دسته‌بندی‌های انبار", color = colors.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // افزدون دسته جدید
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newCategoryText,
                        onValueChange = { newCategoryText = it },
                        placeholder = { Text("نام دسته جدید (مثلاً نیم‌ست)", fontSize = 12.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoldPrimary,
                            unfocusedBorderColor = if (colors.isDark && colors.isGlass) colors.inputBorder else colors.cardBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newCategoryText.isNotBlank()) {
                                onAddCategory(newCategoryText.trim())
                                newCategoryText = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("افزودن", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // لیست دسته‌ها جهت ویرایش، حذف و جابجایی
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(
                        items = categories,
                        key = { idx, category ->
                            if (categories.indexOf(category) == idx) category else "${category}_$idx"
                        }
                    ) { index, category ->
                        Card(
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
                            border = BorderStroke(1.dp, colors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (editingCategory == category) {
                                    OutlinedTextField(
                                        value = renameText,
                                        onValueChange = { renameText = it },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = GoldPrimary,
                                            unfocusedBorderColor = if (colors.isDark && colors.isGlass) colors.inputBorder else colors.cardBorder,
                                            focusedTextColor = colors.textPrimary,
                                            unfocusedTextColor = colors.textPrimary
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (renameText.isNotBlank()) {
                                                onRenameCategory(category, renameText.trim())
                                                editingCategory = null
                                            }
                                        }
                                    ) {
                                        Text("ذخیره", color = EmeraldGlow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Text(category, color = colors.textPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        // دکمه بالابردن جهت
                                        if (index > 0) {
                                            IconButton(
                                                onClick = {
                                                    val mutable = categories.toMutableList()
                                                    val temp = mutable[index]
                                                    mutable[index] = mutable[index - 1]
                                                    mutable[index - 1] = temp
                                                    onReorderCategories(mutable)
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.ArrowUpward, contentDescription = "بالا", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                            }
                                        }

                                        // دکمه پایین بردن
                                        if (index < categories.size - 1) {
                                            IconButton(
                                                onClick = {
                                                    val mutable = categories.toMutableList()
                                                    val temp = mutable[index]
                                                    mutable[index] = mutable[index + 1]
                                                    mutable[index + 1] = temp
                                                    onReorderCategories(mutable)
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.ArrowDownward, contentDescription = "پایین", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                            }
                                        }

                                        // دکمه ویرایش نام
                                        IconButton(
                                            onClick = {
                                                editingCategory = category
                                                renameText = category
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "ویرایش", tint = GoldPrimary, modifier = Modifier.size(16.dp))
                                        }

                                        // دکمه حذف
                                        IconButton(
                                            onClick = { onDeleteCategory(category) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "حذف", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("بستن و ذخیره تغییرات", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
            }
        }
    }
}

@Composable
private fun ManageManufacturersDialog(
    manufacturers: List<String>,
    onAddManufacturer: (String) -> Unit,
    onDeleteManufacturer: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newManufacturerName by remember { mutableStateOf("") }
    val colors = LocalAppColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "مدیریت سازندگان طلا و برندها",
                color = GoldPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newManufacturerName,
                        onValueChange = { newManufacturerName = it },
                        label = { Text("نام سازنده جدید", fontSize = 11.5.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoldPrimary,
                            unfocusedBorderColor = if (colors.isDark && colors.isGlass) colors.inputBorder else ModernBlueBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    Button(
                        onClick = {
                            if (newManufacturerName.isNotBlank()) {
                                onAddManufacturer(newManufacturerName.trim())
                                newManufacturerName = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("افزودن", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Text("لیست سازندگان موجود:", color = colors.textSecondary, fontSize = 11.sp)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(
                        items = manufacturers,
                        key = { idx, mfg ->
                            if (manufacturers.indexOf(mfg) == idx) mfg else "${mfg}_$idx"
                        }
                    ) { _, mfg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.cardElevated)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(mfg, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            IconButton(
                                onClick = { onDeleteManufacturer(mfg) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                border = BorderStroke(1.dp, GoldPrimary)
            ) {
                Text("تأیید و بستن", color = GoldPrimary, fontSize = 12.sp)
            }
        },
        containerColor = if (colors.isDark && colors.isGlass) colors.sheetBackground else if (colors.isDark) Color(0xFF0F1D28) else Color(0xFFFFFFFF),
        shape = RoundedCornerShape(16.dp)
    )
}

@Composable
private fun BarcodePreviewDialog(
    item: GoldItemEntity,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current

    var config by remember { mutableStateOf(com.example.data.preferences.LabelPrintPreferences.getConfig(context)) }
    var printCopies by remember(config.defaultCopies) { mutableIntStateOf(config.defaultCopies) }
    var rotationDegrees by remember(config.defaultRotation) { mutableFloatStateOf(config.defaultRotation) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    val defaultStoreName = remember(context) {
        val prof = com.example.data.preferences.SellerProfilePreferences.getProfile(context)
        if (prof.storeName.isNotBlank()) prof.storeName else "طلا و جواهر"
    }

    val serialBarcodes = remember(item) {
        GoldBarcodeUtil.resolveActiveSerialBarcodes(item).ifEmpty { listOf(item.barcode) }
    }
    var selectedSerialBarcode by remember(item, serialBarcodes) {
        mutableStateOf(serialBarcodes.firstOrNull() ?: item.barcode)
    }
    val labelUnitWeight = remember(item) {
        val isPackagedWt = GoldBarcodeUtil.isPackagedSerialCategory(item.goldType, item.title, item.barcode) &&
            !InventoryStockChecker.isStandardBankCoin(item)
        if (isPackagedWt && item.quantity > 1 && item.netWeight > 0.0) {
            item.netWeight / item.quantity.toDouble()
        } else {
            item.netWeight
        }
    }

    val fullLabelBitmap = remember(item, selectedSerialBarcode, labelUnitWeight, config, defaultStoreName) {
        GoldBarcodeUtil.generateLabelByConfig(
            itemTitle = item.title,
            barcode = selectedSerialBarcode,
            weight = labelUnitWeight,
            carat = item.carat,
            wagePercent = item.wagePercent,
            accessories = item.accessories,
            storeName = defaultStoreName,
            config = config
        )
    }

    val displayedBitmap = remember(fullLabelBitmap, rotationDegrees) {
        com.example.data.util.PrintUtil.rotateBitmap(fullLabelBitmap, rotationDegrees)
    }
    DisposableEffect(fullLabelBitmap, displayedBitmap) {
        onDispose {
            if (displayedBitmap !== fullLabelBitmap && !displayedBitmap.isRecycled) {
                displayedBitmap.recycle()
            }
            if (!fullLabelBitmap.isRecycled) {
                fullLabelBitmap.recycle()
            }
        }
    }
    val labelExportController = com.example.data.util.rememberDocumentExportController()

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (colors.isDark && colors.isGlass) colors.sheetBackground else if (colors.isDark) Color(0xFF0F1D28) else Color(0xFFFFFFFF)
            ),
            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // سربرگ همراه با دکمه تنظیمات، چرخش و بستن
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
                            imageVector = Icons.Default.QrCode,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "پیش‌نمایش و چاپ لیبل",
                            color = GoldPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // دکمه تنظیمات قالب چاپ
                        IconButton(
                            onClick = { showSettingsDialog = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "تنظیمات قالب و چاپ",
                                tint = GoldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // دکمه چرخش تصویر برای سازگاری با پرینترهای حرارتی خاص
                        TextButton(
                            onClick = {
                                rotationDegrees = (rotationDegrees + 90f) % 360f
                                config = config.copy(defaultRotation = rotationDegrees)
                                com.example.data.preferences.LabelPrintPreferences.saveConfig(context, config)
                            },
                            modifier = Modifier.height(32.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "چرخش",
                                tint = GoldPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = if (rotationDegrees == 0f) "۹۰°" else "${rotationDegrees.toInt()}°",
                                color = GoldPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // انتخاب سریع ۳ قالب اصلی لیبل طلا و جواهر (عکس ۳، عکس ۱ و عکس ۲)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val templates = listOf(
                        com.example.data.preferences.LabelType.BUTTERFLY to "پروانه‌ای (عکس ۳)",
                        com.example.data.preferences.LabelType.GLASS_TAIL to "شیشه‌ای (عکس ۱)",
                        com.example.data.preferences.LabelType.DUAL_RECT to "دوقلو (عکس ۲)"
                    )

                    templates.forEach { (type, label) ->
                        val isSelected = config.labelType == type
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isSelected) GoldPrimary.copy(alpha = 0.22f)
                                    else colors.cardElevated.copy(alpha = 0.5f)
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.5.dp,
                                    color = if (isSelected) GoldPrimary else if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder.copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    config = config.copy(labelType = type)
                                    com.example.data.preferences.LabelPrintPreferences.saveConfig(context, config)
                                }
                                .padding(vertical = 6.dp, horizontal = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 10.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) GoldPrimary else colors.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // انتخاب تراز عمودی (بالا / وسط / پایین) و تنظیم دقیق آفست
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "تراز عمودی:",
                        color = colors.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val alignments = listOf(
                        com.example.data.preferences.LabelVerticalAlignment.TOP to "بالا (Top)",
                        com.example.data.preferences.LabelVerticalAlignment.CENTER to "وسط (Center)",
                        com.example.data.preferences.LabelVerticalAlignment.BOTTOM to "پایین (Bottom)"
                    )
                    alignments.forEach { (al, label) ->
                        val isAlSelected = config.verticalAlignment == al
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (isAlSelected) GoldPrimary.copy(alpha = 0.22f)
                                    else colors.cardElevated.copy(alpha = 0.5f)
                                )
                                .border(
                                    width = if (isAlSelected) 1.5.dp else 0.5.dp,
                                    color = if (isAlSelected) GoldPrimary else if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder.copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable {
                                    config = config.copy(verticalAlignment = al)
                                    com.example.data.preferences.LabelPrintPreferences.saveConfig(context, config)
                                }
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 9.5.sp,
                                fontWeight = if (isAlSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isAlSelected) GoldPrimary else colors.textPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // تنظیم دقیق جابجایی میلی‌متری عمودی (Offset کالیبراسیون سنسور پرینتر)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.cardElevated.copy(alpha = 0.5f))
                        .border(0.5.dp, if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "آفست عمودی (بالا/پایین):",
                        fontSize = 10.sp,
                        color = colors.textPrimary
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val newOffset = (config.verticalOffsetMm + 0.5f).coerceIn(-5f, 5f)
                                config = config.copy(verticalOffsetMm = newOffset)
                                com.example.data.preferences.LabelPrintPreferences.saveConfig(context, config)
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "افزایش عمودی", tint = GoldPrimary, modifier = Modifier.size(14.dp))
                        }

                        Text(
                            text = "${if (config.verticalOffsetMm > 0) "+" else ""}${String.format(java.util.Locale.US, "%.1f", config.verticalOffsetMm)} mm",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (config.verticalOffsetMm != 0f) GoldPrimary else colors.textSecondary
                        )

                        IconButton(
                            onClick = {
                                val newOffset = (config.verticalOffsetMm - 0.5f).coerceIn(-5f, 5f)
                                config = config.copy(verticalOffsetMm = newOffset)
                                com.example.data.preferences.LabelPrintPreferences.saveConfig(context, config)
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "کاهش عمودی", tint = GoldPrimary, modifier = Modifier.size(14.dp))
                        }

                        TextButton(
                            onClick = {
                                config = config.copy(verticalOffsetMm = 0f)
                                com.example.data.preferences.LabelPrintPreferences.saveConfig(context, config)
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier.height(24.dp)
                        ) {
                            Text("صفر", fontSize = 9.sp, color = colors.textSecondary)
                        }
                    }
                }

                // کالیبراسیون آفست از کنار (افقی) - فقط برای لیبل شیشه‌ای و پروانه‌ای
                if (config.labelType != com.example.data.preferences.LabelType.DUAL_RECT) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.cardElevated.copy(alpha = 0.5f))
                            .border(0.5.dp, if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "آفست از کنار (افقی):",
                            fontSize = 10.sp,
                            color = colors.textPrimary
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    val newHOffset = (config.horizontalOffsetMm + 0.5f).coerceIn(-10f, 10f)
                                    config = config.copy(horizontalOffsetMm = newHOffset)
                                    com.example.data.preferences.LabelPrintPreferences.saveConfig(context, config)
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "افزایش افقی", tint = GoldPrimary, modifier = Modifier.size(14.dp))
                            }

                            Text(
                                text = "${if (config.horizontalOffsetMm > 0) "+" else ""}${String.format(java.util.Locale.US, "%.1f", config.horizontalOffsetMm)} mm",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (config.horizontalOffsetMm != 0f) GoldPrimary else colors.textSecondary
                            )

                            IconButton(
                                onClick = {
                                    val newHOffset = (config.horizontalOffsetMm - 0.5f).coerceIn(-10f, 10f)
                                    config = config.copy(horizontalOffsetMm = newHOffset)
                                    com.example.data.preferences.LabelPrintPreferences.saveConfig(context, config)
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "کاهش افقی", tint = GoldPrimary, modifier = Modifier.size(14.dp))
                            }

                            TextButton(
                                onClick = {
                                    config = config.copy(horizontalOffsetMm = 0f)
                                    com.example.data.preferences.LabelPrintPreferences.saveConfig(context, config)
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text("صفر", fontSize = 9.sp, color = colors.textSecondary)
                            }
                        }
                    }
                }

                // فاصله بین دو باکس - فقط برای لیبل پروانه‌ای
                if (config.labelType == com.example.data.preferences.LabelType.BUTTERFLY) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.cardElevated.copy(alpha = 0.5f))
                            .border(0.5.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "فاصله وسط دو باکس:",
                            fontSize = 10.sp,
                            color = colors.textPrimary
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (config.butterflyMiddleGapMm < 65) {
                                        config = config.copy(butterflyMiddleGapMm = config.butterflyMiddleGapMm + 2)
                                        com.example.data.preferences.LabelPrintPreferences.saveConfig(context, config)
                                    }
                                },
                                enabled = config.butterflyMiddleGapMm < 65,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "افزایش فاصله", tint = if (config.butterflyMiddleGapMm < 65) GoldPrimary else colors.textSecondary.copy(alpha = 0.4f), modifier = Modifier.size(14.dp))
                            }

                            Text(
                                text = "${PersianFormatters.toPersianDigits(config.butterflyMiddleGapMm.toString())} mm",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = GoldPrimary
                            )

                            IconButton(
                                onClick = {
                                    if (config.butterflyMiddleGapMm > 10) {
                                        config = config.copy(butterflyMiddleGapMm = config.butterflyMiddleGapMm - 2)
                                        com.example.data.preferences.LabelPrintPreferences.saveConfig(context, config)
                                    }
                                },
                                enabled = config.butterflyMiddleGapMm > 10,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "کاهش فاصله", tint = if (config.butterflyMiddleGapMm > 10) GoldPrimary else colors.textSecondary.copy(alpha = 0.4f), modifier = Modifier.size(14.dp))
                            }

                            TextButton(
                                onClick = {
                                    config = config.copy(butterflyMiddleGapMm = 35)
                                    com.example.data.preferences.LabelPrintPreferences.saveConfig(context, config)
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text("پیش‌فرض", fontSize = 9.sp, color = colors.textSecondary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // کادر نمایش خروجی بیت‌مپ لیبل با تطبیق خودکار و تراز بالا / وسط / پایین
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.5.dp, Color.Black.copy(alpha = 0.8f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = when (config.verticalAlignment) {
                            com.example.data.preferences.LabelVerticalAlignment.TOP -> Alignment.TopCenter
                            com.example.data.preferences.LabelVerticalAlignment.CENTER -> Alignment.Center
                            com.example.data.preferences.LabelVerticalAlignment.BOTTOM -> Alignment.BottomCenter
                        }
                    ) {
                        val xOffsetDp = (if (config.labelType != com.example.data.preferences.LabelType.DUAL_RECT) config.horizontalOffsetMm * 3.5f else 0f).dp
                        val yOffsetDp = (config.verticalOffsetMm * 3.5f).dp
                        Image(
                            bitmap = displayedBitmap.asImageBitmap(),
                            contentDescription = "لیبل طلا و جواهر",
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset(x = xOffsetDp, y = yOffsetDp),
                            contentScale = ContentScale.FillWidth
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // کنترل تعداد نسخه‌های پرینت (شمارنده چاپ همزمان)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardElevated)
                        .border(1.dp, if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "تعداد نسخه چاپ:",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "چاپ متوالی پشت‌سر‌هم با پرینتر",
                            color = colors.textSecondary,
                            fontSize = 10.sp
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (printCopies < 99) {
                                    printCopies++
                                    config = config.copy(defaultCopies = printCopies)
                                    com.example.data.preferences.LabelPrintPreferences.saveConfig(context, config)
                                }
                            },
                            enabled = printCopies < 99,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "افزایش نسخه",
                                tint = if (printCopies < 99) GoldPrimary else colors.textSecondary.copy(alpha = 0.4f),
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = if (colors.isDark && colors.isGlass) colors.inputBackground else if (colors.isDark) Color(0xFF132230) else Color(0xFFF3F4F6)),
                            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${PersianFormatters.toPersianDigits(printCopies.toString())} نسخه",
                                color = GoldPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                if (printCopies > 1) {
                                    printCopies--
                                    config = config.copy(defaultCopies = printCopies)
                                    com.example.data.preferences.LabelPrintPreferences.saveConfig(context, config)
                                }
                            },
                            enabled = printCopies > 1,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = "کاهش نسخه",
                                tint = if (printCopies > 1) GoldPrimary else colors.textSecondary.copy(alpha = 0.4f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (serialBarcodes.size > 1) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GoldPrimary.copy(alpha = 0.08f))
                            .border(0.6.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "انتخاب بارکد سریالی پارت (${PersianFormatters.toPersianDigits(serialBarcodes.size.toString())} عدد):",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = GoldPrimary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            serialBarcodes.forEach { serial ->
                                val isSelSerial = selectedSerialBarcode == serial
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSelSerial) GoldPrimary else colors.cardElevated)
                                        .border(1.dp, if (isSelSerial) GoldPrimary else colors.cardBorder, RoundedCornerShape(6.dp))
                                        .clickable { selectedSerialBarcode = serial }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = serial,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelSerial) Color.Black else colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // دکمه‌های عملیاتی: چاپ مستقیم، اشتراک‌گذاری و تنظیمات
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (labelExportController.isExporting) {
                        com.example.data.util.DocumentExportProgressBanner(controller = labelExportController)
                    }

                    // ۱. دکمه اصلی: ارسال مستقیم به پرینتر با تعداد نسخه دلخواه
                    Button(
                        onClick = {
                            val effectiveHOffset = if (config.labelType != com.example.data.preferences.LabelType.DUAL_RECT) config.horizontalOffsetMm else 0f
                            com.example.data.util.PrintUtil.printLabelBitmap(
                                context = context,
                                bitmap = displayedBitmap,
                                jobName = "لیبل_$selectedSerialBarcode",
                                copies = printCopies,
                                alignment = config.verticalAlignment,
                                offsetMm = config.verticalOffsetMm,
                                horizontalOffsetMm = effectiveHOffset
                            )
                        },
                        enabled = !labelExportController.isExporting,
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (serialBarcodes.size > 1) {
                                    "چاپ لیبل «$selectedSerialBarcode» (${PersianFormatters.toPersianDigits(printCopies.toString())} نسخه)"
                                } else {
                                    "چاپ مستقیم با پرینتر (${PersianFormatters.toPersianDigits(printCopies.toString())} نسخه)"
                                },
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    if (serialBarcodes.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = {
                                    val effectiveHOffset = if (config.labelType != com.example.data.preferences.LabelType.DUAL_RECT) config.horizontalOffsetMm else 0f
                                    val capturedSerials = serialBarcodes.toList()
                                    val capturedConfig = config
                                    val capturedRotation = rotationDegrees
                                    val capturedStoreName = defaultStoreName
                                    val capturedUnitWeight = labelUnitWeight
                                    com.example.data.util.PrintUtil.printMultipleLabelsStreaming(
                                        context = context,
                                        pageCount = capturedSerials.size,
                                        bitmapProvider = { pageIdx ->
                                            val serial = capturedSerials[pageIdx]
                                            val bmp = GoldBarcodeUtil.generateLabelByConfig(
                                                itemTitle = item.title,
                                                barcode = serial,
                                                weight = capturedUnitWeight,
                                                carat = item.carat,
                                                wagePercent = item.wagePercent,
                                                accessories = item.accessories,
                                                storeName = capturedStoreName,
                                                config = capturedConfig
                                            )
                                            com.example.data.util.PrintUtil.rotateBitmapAndRecycleSource(bmp, capturedRotation)
                                        },
                                        jobName = "لیبل_سریالی_${item.barcode}",
                                        alignment = capturedConfig.verticalAlignment,
                                        offsetMm = capturedConfig.verticalOffsetMm,
                                        horizontalOffsetMm = effectiveHOffset
                                    )
                                },
                                enabled = !labelExportController.isExporting,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGlow),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "چاپ همه ${PersianFormatters.toPersianDigits(serialBarcodes.size.toString())} سریال",
                                    color = Color.Black,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }

                            Button(
                                onClick = {
                                    val effectiveHOffset = if (config.labelType != com.example.data.preferences.LabelType.DUAL_RECT) config.horizontalOffsetMm else 0f
                                    val capturedSerials = serialBarcodes.toList()
                                    val capturedConfig = config
                                    val capturedRotation = rotationDegrees
                                    val capturedStoreName = defaultStoreName
                                    val capturedUnitWeight = labelUnitWeight
                                    labelExportController.launchFileExport(
                                        key = "multi_label_pdf_${item.barcode}",
                                        label = "در حال تولید PDF ${PersianFormatters.toPersianDigits(capturedSerials.size.toString())} لیبل...",
                                        producer = { isCancelled ->
                                            com.example.data.util.PrintUtil.createMultiLabelPdfFileStreamingAsync(
                                                context = context,
                                                pageCount = capturedSerials.size,
                                                bitmapProvider = { pageIdx ->
                                                    val serial = capturedSerials[pageIdx]
                                                    val bmp = GoldBarcodeUtil.generateLabelByConfig(
                                                        itemTitle = item.title,
                                                        barcode = serial,
                                                        weight = capturedUnitWeight,
                                                        carat = item.carat,
                                                        wagePercent = item.wagePercent,
                                                        accessories = item.accessories,
                                                        storeName = capturedStoreName,
                                                        config = capturedConfig
                                                    )
                                                    com.example.data.util.PrintUtil.rotateBitmapAndRecycleSource(bmp, capturedRotation)
                                                },
                                                filenamePrefix = "serials_${item.barcode}",
                                                alignment = capturedConfig.verticalAlignment,
                                                offsetMm = capturedConfig.verticalOffsetMm,
                                                horizontalOffsetMm = effectiveHOffset,
                                                isCancelled = isCancelled
                                            )
                                        },
                                        onReady = { pdfFile ->
                                            com.example.data.util.ShareUtil.shareFile(
                                                context = context,
                                                file = pdfFile,
                                                mimeType = "application/pdf",
                                                title = "فایل PDF سریال‌های ${item.title}"
                                            )
                                        },
                                        onError = {
                                            com.example.data.util.showExportToast(context, "خطا در تولید فایل PDF لیبل‌ها", longDuration = true)
                                        }
                                    )
                                },
                                enabled = !labelExportController.isExporting,
                                colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                                border = BorderStroke(1.dp, EmeraldGlow.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "PDF همه سریال‌ها",
                                    color = EmeraldGlow,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // ۲. اشتراک‌گذاری تصویر لیبل با تناسب کامل ۴×۶ (جلوگیری ۱۰۰٪ از خطای کراپ در چاپگرها)
                        Button(
                            onClick = {
                                val effectiveHOffset = if (config.labelType != com.example.data.preferences.LabelType.DUAL_RECT) config.horizontalOffsetMm else 0f
                                val capturedSerial = selectedSerialBarcode
                                val capturedConfig = config
                                val capturedRotation = rotationDegrees
                                val capturedStoreName = defaultStoreName
                                val capturedUnitWeight = labelUnitWeight
                                labelExportController.launchExportTask(
                                    key = "label_share_image_$capturedSerial",
                                    label = "در حال آماده‌سازی تصویر ۴×۶ لیبل...",
                                    producer = { isCancelled ->
                                        if (isCancelled()) return@launchExportTask null
                                        val base = GoldBarcodeUtil.generateLabelByConfig(
                                            itemTitle = item.title,
                                            barcode = capturedSerial,
                                            weight = capturedUnitWeight,
                                            carat = item.carat,
                                            wagePercent = item.wagePercent,
                                            accessories = item.accessories,
                                            storeName = capturedStoreName,
                                            config = capturedConfig
                                        )
                                        val rotated = com.example.data.util.PrintUtil.rotateBitmapAndRecycleSource(base, capturedRotation)
                                        val printReadyBmp = try {
                                            if (isCancelled()) return@launchExportTask null
                                            com.example.data.util.PrintUtil.createPrintReady4x6Bitmap(
                                                source = rotated,
                                                alignment = capturedConfig.verticalAlignment,
                                                offsetMm = capturedConfig.verticalOffsetMm,
                                                horizontalOffsetMm = effectiveHOffset
                                            )
                                        } finally {
                                            if (!rotated.isRecycled) rotated.recycle()
                                        }
                                        com.example.data.util.ShareUtil.saveBitmapAndGetUriAsync(
                                            context = context,
                                            bitmap = printReadyBmp,
                                            filenamePrefix = "label_4x6_$capturedSerial",
                                            recycleAfterSave = true,
                                            isCancelled = isCancelled
                                        )
                                    },
                                    onReady = { uri ->
                                        com.example.data.util.ShareUtil.shareImageUri(context, uri, "لیبل طلا - ${item.title} ($capturedSerial)")
                                    },
                                    onError = {
                                        com.example.data.util.showExportToast(context, "خطا در آماده‌سازی تصویر لیبل", longDuration = true)
                                    }
                                )
                            },
                            enabled = !labelExportController.isExporting,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(14.dp))
                                Text("اشتراک عکس (۴×۶)", color = colors.textPrimary, fontSize = 10.sp)
                            }
                        }

                        // ۳. اشتراک فایل مستقیم PDF استاندارد چاپ (بدون هیچ خطای برشی)
                        Button(
                            onClick = {
                                val effectiveHOffset = if (config.labelType != com.example.data.preferences.LabelType.DUAL_RECT) config.horizontalOffsetMm else 0f
                                val capturedSerial = selectedSerialBarcode
                                val capturedCopies = printCopies
                                val capturedConfig = config
                                val capturedRotation = rotationDegrees
                                val capturedStoreName = defaultStoreName
                                val capturedUnitWeight = labelUnitWeight
                                labelExportController.launchFileExport(
                                    key = "label_single_pdf_$capturedSerial",
                                    label = "در حال تولید PDF لیبل...",
                                    producer = { isCancelled ->
                                        if (isCancelled()) return@launchFileExport null
                                        val base = GoldBarcodeUtil.generateLabelByConfig(
                                            itemTitle = item.title,
                                            barcode = capturedSerial,
                                            weight = capturedUnitWeight,
                                            carat = item.carat,
                                            wagePercent = item.wagePercent,
                                            accessories = item.accessories,
                                            storeName = capturedStoreName,
                                            config = capturedConfig
                                        )
                                        val rotated = com.example.data.util.PrintUtil.rotateBitmapAndRecycleSource(base, capturedRotation)
                                        try {
                                            com.example.data.util.PrintUtil.createPdfFileAsync(
                                                context = context,
                                                bitmap = rotated,
                                                filenamePrefix = "label_$capturedSerial",
                                                copies = capturedCopies,
                                                alignment = capturedConfig.verticalAlignment,
                                                offsetMm = capturedConfig.verticalOffsetMm,
                                                horizontalOffsetMm = effectiveHOffset,
                                                isCancelled = isCancelled
                                            )
                                        } finally {
                                            if (!rotated.isRecycled) rotated.recycle()
                                        }
                                    },
                                    onReady = { pdfFile ->
                                        com.example.data.util.ShareUtil.shareFile(
                                            context = context,
                                            file = pdfFile,
                                            mimeType = "application/pdf",
                                            title = "فایل PDF لیبل طلا - ${item.title} ($capturedSerial)"
                                        )
                                    },
                                    onError = {
                                        com.example.data.util.showExportToast(context, "خطا در تولید فایل PDF لیبل", longDuration = true)
                                    }
                                )
                            },
                            enabled = !labelExportController.isExporting,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                            border = BorderStroke(1.dp, if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(14.dp))
                                Text("اشتراک PDF", color = colors.textPrimary, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    // دیالوگ تنظیمات پیشرفته و ماندگار لیبل پرینتر
    if (showSettingsDialog) {
        LabelSettingsDialog(
            currentConfig = config,
            defaultStoreName = defaultStoreName,
            onSave = { updated ->
                config = updated
                printCopies = updated.defaultCopies
                rotationDegrees = updated.defaultRotation
                com.example.data.preferences.LabelPrintPreferences.saveConfig(context, updated)
                showSettingsDialog = false
                android.widget.Toast.makeText(context, "تنظیمات چاپ لیبل با موفقیت ذخیره شد.", android.widget.Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showSettingsDialog = false }
        )
    }
}

@Composable
private fun LabelSettingsDialog(
    currentConfig: com.example.data.preferences.LabelPrintConfig,
    defaultStoreName: String,
    onSave: (com.example.data.preferences.LabelPrintConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current

    var selectedType by remember { mutableStateOf(currentConfig.labelType) }
    var showStoreName by remember { mutableStateOf(currentConfig.showStoreName) }
    var customStoreName by remember { mutableStateOf(currentConfig.customStoreName) }
    var showWage by remember { mutableStateOf(currentConfig.showWage) }
    var showBrand by remember { mutableStateOf(currentConfig.showBrandWatermark) }
    var defaultCopies by remember { mutableIntStateOf(currentConfig.defaultCopies) }
    var defaultRotation by remember { mutableFloatStateOf(currentConfig.defaultRotation) }
    var verticalAlignment by remember { mutableStateOf(currentConfig.verticalAlignment) }
    var verticalOffsetMm by remember { mutableFloatStateOf(currentConfig.verticalOffsetMm) }
    var showOuterBorders by remember { mutableStateOf(currentConfig.showOuterBorders) }
    var horizontalOffsetMm by remember { mutableFloatStateOf(currentConfig.horizontalOffsetMm) }
    var butterflyMiddleGapMm by remember { mutableIntStateOf(currentConfig.butterflyMiddleGapMm) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (colors.isDark && colors.isGlass) colors.sheetBackground else if (colors.isDark) Color(0xFF0F1D28) else Color(0xFFFFFFFF)
            ),
            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.Start
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "تنظیمات جامع چاپ و قالب لیبل",
                        color = GoldPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                    }
                }

                Text(
                    text = "نوع رول پرینتر و محتوای چاپی را انتخاب کنید. این تنظیمات در حافظه ذخیره شده و برای تمام چاپ‌ها اعمال خواهد شد.",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                )

                // بخش ۱: نوع قالب رول برچسب
                Text(
                    text = "۱. انتخاب نوع قالب رول برچسب:",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(6.dp))

                val templates = listOf(
                    Triple(
                        com.example.data.preferences.LabelType.BUTTERFLY,
                        "پروانه‌ای افقی (عکس ۳)",
                        "دو بال چپ و راست با باریکه اتصال وسط (دم‌موشی سنتی)"
                    ),
                    Triple(
                        com.example.data.preferences.LabelType.GLASS_TAIL,
                        "دم‌شیشه‌ای عمودی (عکس ۱)",
                        "نوار باریک ۱۱ میلیمتری با دم شفاف ۳۵mm و بدنه تاشو ۴۵mm"
                    ),
                    Triple(
                        com.example.data.preferences.LabelType.DUAL_RECT,
                        "دوقلو مستطیلی (عکس ۲)",
                        "دو لت ۱۵×۴۵ میلیمتری مجزا در کنار هم با پرفراژ وسط"
                    )
                )

                templates.forEach { (type, title, desc) ->
                    val isSelected = selectedType == type
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) GoldPrimary.copy(alpha = 0.15f)
                                else colors.cardElevated.copy(alpha = 0.6f)
                            )
                            .border(
                                width = if (isSelected) 1.5.dp else 0.5.dp,
                                color = if (isSelected) GoldPrimary else if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder.copy(alpha = 0.3f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { selectedType = type }
                            .padding(10.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) GoldPrimary else colors.textPrimary
                                )
                                if (isSelected) {
                                    Text(
                                        text = "✓ انتخاب‌شده",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldGlow
                                    )
                                }
                            }
                            Text(
                                text = desc,
                                fontSize = 10.sp,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // بخش ۲: گزینه‌های محتوایی لیبل
                Text(
                    text = "۲. فیلدهای نمایشی روی لیبل:",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(6.dp))

                // سوئیچ نام فروشگاه
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("نمایش نام فروشگاه در سربرگ", fontSize = 11.5.sp, color = colors.textPrimary)
                    Switch(
                        checked = showStoreName,
                        onCheckedChange = { showStoreName = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = GoldPrimary, checkedTrackColor = GoldPrimary.copy(alpha = 0.5f))
                    )
                }

                if (showStoreName) {
                    OutlinedTextField(
                        value = customStoreName,
                        onValueChange = { customStoreName = it },
                        label = { Text("نام فروشگاه (پیش‌فرض: $defaultStoreName)", fontSize = 10.5.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoldPrimary,
                            unfocusedBorderColor = if (colors.isDark && colors.isGlass) colors.inputBorder else colors.cardBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                    )
                }

                // سوئیچ نمایش اجرت
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("نمایش درصد اجرت / متعلقات", fontSize = 11.5.sp, color = colors.textPrimary)
                    Switch(
                        checked = showWage,
                        onCheckedChange = { showWage = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = GoldPrimary, checkedTrackColor = GoldPrimary.copy(alpha = 0.5f))
                    )
                }

                // سوئیچ درج برند زرنگر
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("درج نشان ظریف «زرنگر» در گوشه لیبل", fontSize = 11.5.sp, color = colors.textPrimary)
                    Switch(
                        checked = showBrand,
                        onCheckedChange = { showBrand = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = GoldPrimary, checkedTrackColor = GoldPrimary.copy(alpha = 0.5f))
                    )
                }

                // سوئیچ حذف یا نمایش کادر دور لیبل
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("نمایش کادر دور لیبل", fontSize = 11.5.sp, color = colors.textPrimary)
                        Text(
                            text = if (showOuterBorders) "کادرهای دور لت‌ها چاپ می‌شوند" else "کادرهای دور حذف شده و فقط بارکد و نوشته‌ها چاپ می‌شوند",
                            fontSize = 9.5.sp,
                            color = colors.textSecondary
                        )
                    }
                    Switch(
                        checked = showOuterBorders,
                        onCheckedChange = { showOuterBorders = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = GoldPrimary, checkedTrackColor = GoldPrimary.copy(alpha = 0.5f))
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // بخش ۳: تراز و کالیبراسیون عمودی چاپ (Arrangement & Offset)
                Text(
                    text = "۳. تراز و کالیبراسیون عمودی چاپ (Arrangement & Offset):",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "جهت تنظیم محل دقیق نشستن چاپ روی برچسب‌های باریک و رفع خطای چشمی سنسور پرینترهای حرارتی",
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                )

                // تراز بالا، وسط، پایین
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val alignments = listOf(
                        com.example.data.preferences.LabelVerticalAlignment.TOP to "بالا (Top)",
                        com.example.data.preferences.LabelVerticalAlignment.CENTER to "وسط (Center)",
                        com.example.data.preferences.LabelVerticalAlignment.BOTTOM to "پایین (Bottom)"
                    )
                    alignments.forEach { (al, label) ->
                        val isAlSelected = verticalAlignment == al
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isAlSelected) GoldPrimary.copy(alpha = 0.2f)
                                    else colors.cardElevated
                                )
                                .border(
                                    width = if (isAlSelected) 1.5.dp else 0.5.dp,
                                    color = if (isAlSelected) GoldPrimary else if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder.copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { verticalAlignment = al }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 10.5.sp,
                                fontWeight = if (isAlSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isAlSelected) GoldPrimary else colors.textPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // آفست میلی‌متری
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardElevated)
                        .border(1.dp, if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "تنظیم ظریف جابجایی (Offset):",
                            color = colors.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "شیفت به بالا (-) یا پایین (+)",
                            color = colors.textSecondary,
                            fontSize = 9.5.sp
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                verticalOffsetMm = (verticalOffsetMm + 0.5f).coerceIn(-5f, 5f)
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "افزایش", tint = GoldPrimary, modifier = Modifier.size(16.dp))
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = if (colors.isDark && colors.isGlass) colors.inputBackground else if (colors.isDark) Color(0xFF132230) else Color(0xFFF3F4F6)),
                            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "${if (verticalOffsetMm > 0) "+" else ""}${String.format(java.util.Locale.US, "%.1f", verticalOffsetMm)} mm",
                                color = GoldPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                verticalOffsetMm = (verticalOffsetMm - 0.5f).coerceIn(-5f, 5f)
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "کاهش", tint = GoldPrimary, modifier = Modifier.size(16.dp))
                        }

                        TextButton(
                            onClick = { verticalOffsetMm = 0f },
                            modifier = Modifier.height(28.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Text("صفر", fontSize = 10.sp, color = colors.textSecondary)
                        }
                    }
                }

                // کالیبراسیون آفست از کنار (افقی) - فقط برای لیبل شیشه‌ای و پروانه‌ای
                if (selectedType != com.example.data.preferences.LabelType.DUAL_RECT) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardElevated)
                            .border(1.dp, if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "کالیبراسیون آفست از کنار (افقی):",
                                color = colors.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "شیفت به چپ (-) یا راست (+)",
                                color = colors.textSecondary,
                                fontSize = 9.5.sp
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    horizontalOffsetMm = (horizontalOffsetMm + 0.5f).coerceIn(-10f, 10f)
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "افزایش", tint = GoldPrimary, modifier = Modifier.size(16.dp))
                            }

                            Card(
                                colors = CardDefaults.cardColors(containerColor = if (colors.isDark && colors.isGlass) colors.inputBackground else if (colors.isDark) Color(0xFF132230) else Color(0xFFF3F4F6)),
                                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "${if (horizontalOffsetMm > 0) "+" else ""}${String.format(java.util.Locale.US, "%.1f", horizontalOffsetMm)} mm",
                                    color = GoldPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    horizontalOffsetMm = (horizontalOffsetMm - 0.5f).coerceIn(-10f, 10f)
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "کاهش", tint = GoldPrimary, modifier = Modifier.size(16.dp))
                            }

                            TextButton(
                                onClick = { horizontalOffsetMm = 0f },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp)
                            ) {
                                Text("صفر", fontSize = 10.sp, color = colors.textSecondary)
                            }
                        }
                    }
                }

                // فاصله بین دو باکس - فقط برای لیبل پروانه‌ای
                if (selectedType == com.example.data.preferences.LabelType.BUTTERFLY) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardElevated)
                            .border(1.dp, GoldPrimary.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "فاصله بین دو باکس (لیبل پروانه‌ای):",
                                color = colors.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "طول باریکه اتصال وسط (۱۰ تا ۶۵ میلیمتر)",
                                color = colors.textSecondary,
                                fontSize = 9.5.sp
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (butterflyMiddleGapMm < 65) butterflyMiddleGapMm += 2
                                },
                                enabled = butterflyMiddleGapMm < 65,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "افزایش فاصله", tint = if (butterflyMiddleGapMm < 65) GoldPrimary else colors.textSecondary.copy(alpha = 0.4f), modifier = Modifier.size(16.dp))
                            }

                            Card(
                                colors = CardDefaults.cardColors(containerColor = if (colors.isDark && colors.isGlass) colors.inputBackground else if (colors.isDark) Color(0xFF132230) else Color(0xFFF3F4F6)),
                                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "${PersianFormatters.toPersianDigits(butterflyMiddleGapMm.toString())} mm",
                                    color = GoldPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (butterflyMiddleGapMm > 10) butterflyMiddleGapMm -= 2
                                },
                                enabled = butterflyMiddleGapMm > 10,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "کاهش فاصله", tint = if (butterflyMiddleGapMm > 10) GoldPrimary else colors.textSecondary.copy(alpha = 0.4f), modifier = Modifier.size(16.dp))
                            }

                            TextButton(
                                onClick = { butterflyMiddleGapMm = 35 },
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp)
                            ) {
                                Text("پیش‌فرض", fontSize = 10.sp, color = colors.textSecondary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // بخش ۴: پیش‌فرض نسخه‌ها و چرخش
                Text(
                    text = "۴. پیش‌فرض زاویه چاپ پرینتر:",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val angles = listOf(0f to "افقی (۰°)", 90f to "عمودی (۹۰°)", 180f to "۱۸۰°", 270f to "۲۷۰°")
                    angles.forEach { (ang, label) ->
                        val isAngSelected = defaultRotation == ang
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isAngSelected) GoldPrimary.copy(alpha = 0.2f)
                                    else colors.cardElevated
                                )
                                .border(
                                    width = if (isAngSelected) 1.5.dp else 0.5.dp,
                                    color = if (isAngSelected) GoldPrimary else if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder.copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { defaultRotation = ang }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 10.sp,
                                fontWeight = if (isAngSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isAngSelected) GoldPrimary else colors.textPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // دکمه‌های تایید و ذخیره
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val newConfig = currentConfig.copy(
                                labelType = selectedType,
                                showStoreName = showStoreName,
                                customStoreName = customStoreName,
                                showWage = showWage,
                                showBrandWatermark = showBrand,
                                defaultCopies = defaultCopies,
                                defaultRotation = defaultRotation,
                                verticalAlignment = verticalAlignment,
                                verticalOffsetMm = verticalOffsetMm,
                                showOuterBorders = showOuterBorders,
                                horizontalOffsetMm = horizontalOffsetMm,
                                butterflyMiddleGapMm = butterflyMiddleGapMm
                            )
                            onSave(newConfig)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("ذخیره تنظیمات", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(0.7f)
                    ) {
                        Text("انصراف", color = colors.textSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun EditGoldItemDialog(
    item: GoldItemEntity,
    categories: List<String>,
    manufacturers: List<String>,
    hasInvoiceHistory: Boolean = false,
    familyId: Long = if (item.parentId > 0L) item.parentId else item.id,
    familyPartCount: Int = 1,
    initialIsActive: Boolean = item.isActive,
    isInActiveSaleCart: Boolean = false,
    onDismiss: () -> Unit,
    onOpenManageCategories: () -> Unit,
    onSave: (
        newTitle: String,
        newCategory: String,
        newManufacturer: String,
        newNotes: String,
        newImageUri: String,
        isActive: Boolean,
        newCarat: Int?,
        newUnitWeight: Double?
    ) -> Unit
) {
    com.example.ui.components.EditMasterModelDialog(
        item = item,
        categories = categories,
        manufacturers = manufacturers,
        hasInvoiceHistory = hasInvoiceHistory,
        familyId = familyId,
        familyPartCount = familyPartCount,
        initialIsActive = initialIsActive,
        isInActiveSaleCart = isInActiveSaleCart,
        onDismiss = onDismiss,
        onOpenManageCategories = onOpenManageCategories,
        onSave = onSave
    )
}

@Composable
private fun OldEditDialogUnused(
    item: GoldItemEntity,
    categories: List<String>,
    onDismiss: () -> Unit,
    onSave: (GoldItemEntity) -> Unit
) {
    val colors = LocalAppColors.current

    var title by remember { mutableStateOf(item.title) }
    var location by remember { mutableStateOf(item.location) }
    var weightInput by remember { mutableStateOf(if (item.weight > 0) (if (item.weight % 1.0 == 0.0) item.weight.toLong().toString() else item.weight.toString()) else "") }
    var stoneWeightInput by remember { mutableStateOf(if (item.stoneWeight > 0) (if (item.stoneWeight % 1.0 == 0.0) item.stoneWeight.toLong().toString() else item.stoneWeight.toString()) else "") }
    var caratInput by remember { mutableStateOf(item.carat.toString()) }
    var wagePercentInput by remember { mutableStateOf(if (item.wagePercent > 0) (if (item.wagePercent % 1.0 == 0.0) item.wagePercent.toLong().toString() else item.wagePercent.toString()) else "") }
    var purchaseWagePercentInput by remember {
        val initial = if (item.purchaseWagePercent > 0.0 && item.purchaseWagePercent.isFinite()) {
            if (item.purchaseWagePercent % 1.0 == 0.0) item.purchaseWagePercent.toLong().toString() else item.purchaseWagePercent.toString()
        } else if (item.notes.contains("اجرت خرید:")) {
            item.notes.substringAfter("اجرت خرید:").substringBefore("%").substringBefore("|").trim()
        } else ""
        mutableStateOf(initial)
    }
    var purchasePriceInput by remember { mutableStateOf(if (item.purchasePricePerGram > 0L) item.purchasePricePerGram.toString() else "") }
    var profitPercentInput by remember { mutableStateOf(if (item.profitPercent > 0) (if (item.profitPercent % 1.0 == 0.0) item.profitPercent.toLong().toString() else item.profitPercent.toString()) else "7") }
    var taxPercentInput by remember {
        val initialTax = if (item.purchaseTaxPercent > 0.0 && item.purchaseTaxPercent.isFinite()) {
            if (item.purchaseTaxPercent % 1.0 == 0.0) item.purchaseTaxPercent.toLong().toString() else item.purchaseTaxPercent.toString()
        } else "0"
        mutableStateOf(initialTax)
    }
    var quantityInput by remember { mutableStateOf(item.quantity.toString()) }
    var accessoriesInput by remember { mutableStateOf(item.accessories) }
    var barcodeInput by remember { mutableStateOf(item.barcode) }
    var notes by remember { mutableStateOf(item.notes) }
    var imageUri by remember { mutableStateOf(item.imageUri) }
    val unsavedEditImageToken = remember { "form_edit_gold_${java.util.UUID.randomUUID()}" }
    androidx.compose.runtime.DisposableEffect(imageUri) {
        if (imageUri.isNotBlank()) {
            com.example.data.util.ProductImageStorage.protectImages(unsavedEditImageToken, listOf(imageUri))
        } else {
            com.example.data.util.ProductImageStorage.unprotectImages(unsavedEditImageToken)
        }
        onDispose {
            com.example.data.util.ProductImageStorage.unprotectImages(unsavedEditImageToken)
        }
    }

    val caratFocusRequester = remember { FocusRequester() }
    val quantityFocusRequester = remember { FocusRequester() }
    val weightFocusRequester = remember { FocusRequester() }
    val profitFocusRequester = remember { FocusRequester() }
    val taxFocusRequester = remember { FocusRequester() }

    var caratError by remember { mutableStateOf<String?>(null) }
    var quantityError by remember { mutableStateOf<String?>(null) }
    var weightError by remember { mutableStateOf<String?>(null) }
    var profitError by remember { mutableStateOf<String?>(null) }
    var taxError by remember { mutableStateOf<String?>(null) }
    var showConfirmEditDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val imageScope = rememberCoroutineScope()
    var isCompressingImage by remember { mutableStateOf(false) }
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = tempCameraUri
        if (success && capturedUri != null) {
            isCompressingImage = true
            imageScope.launch {
                val savedInternalUri = com.example.data.util.ImageCompressorUtil.compressAndSaveImageAsync(
                    context = context,
                    sourceUri = capturedUri,
                    protectToken = unsavedEditImageToken
                )
                if (savedInternalUri != null) {
                    imageUri = savedInternalUri
                }
                isCompressingImage = false
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isCompressingImage = true
            imageScope.launch {
                val savedInternalUri = com.example.data.util.ImageCompressorUtil.compressAndSaveImageAsync(
                    context = context,
                    sourceUri = uri,
                    protectToken = unsavedEditImageToken
                )
                if (savedInternalUri != null) {
                    imageUri = savedInternalUri
                }
                isCompressingImage = false
            }
        }
    }

    val parsedWeight = PersianFormatters.parseAmount(weightInput)
    val parsedStoneWeight = PersianFormatters.parseAmount(stoneWeightInput)
    val calculatedNetWeight = (parsedWeight - parsedStoneWeight).coerceAtLeast(0.0)

    val isImeVisible = WindowInsets.isImeVisible
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    BackHandler(enabled = isImeVisible) {
        keyboardController?.hide()
        focusManager.clearFocus()
    }

    Dialog(
        onDismissRequest = {
            if (!isImeVisible) {
                onDismiss()
            } else {
                keyboardController?.hide()
                focusManager.clearFocus()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !isImeVisible
        )
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (colors.isDark && colors.isGlass) colors.sheetBackground else if (colors.isDark) Color(0xFF0F1D28) else Color(0xFFFFFFFF)
            ),
            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "ویرایش قطعه طلا در انبار",
                    color = GoldPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

                // تصویر محصول
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.cardElevated)
                                .border(1.5.dp, GoldPrimary.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isCompressingImage) {
                                CircularProgressIndicator(
                                    color = GoldPrimary,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(26.dp)
                                )
                            } else if (imageUri.isNotBlank()) {
                                ProductThumbnailImage(
                                    imageRef = imageUri,
                                    contentDescription = "عکس محصول",
                                    contentScale = ContentScale.Crop,
                                    preferThumbnail = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.AddAPhoto,
                                    contentDescription = null,
                                    tint = GoldPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.8f)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("گالری", fontSize = 11.sp, color = GoldPrimary, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    try {
                                        val tempUri = createTempCameraUri(context)
                                        tempCameraUri = tempUri
                                        cameraLauncher.launch(tempUri)
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("دوربین 📷", fontSize = 11.sp, color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // انتخاب موقعیت فیزیکی کالا
                Text("موقعیت فیزیکی نگهداری طلا:", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GoldItemEntity.ALL_LOCATIONS.forEach { loc ->
                        val isLocSel = location == loc
                        FilterChip(
                            selected = isLocSel,
                            onClick = { location = loc },
                            label = { Text(loc, fontSize = 11.sp, fontWeight = if (isLocSel) FontWeight.Bold else FontWeight.Normal) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ModernBlue.copy(alpha = 0.25f),
                                selectedLabelColor = ModernBlue,
                                containerColor = colors.cardElevated,
                                labelColor = colors.textSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isLocSel,
                                borderColor = if (isLocSel) ModernBlue else colors.cardBorder
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                val categoryName = item.goldType
                val isAbshodeh = categoryName.contains("آبشده") || categoryName.contains("شمش") || item.goldType == "MELTED" || title.contains("آبشده") || title.contains("شمش")
                val isCoinCategory = categoryName.contains("سکه") || item.goldType == "COIN"
                val isParsianCoin = (isCoinCategory && (title.contains("پارسیان") || item.title.contains("پارسیان"))) || categoryName.contains("پارسیان")
                val isBankCoin = isCoinCategory && !isParsianCoin

                val showStoneWeightAndAccessories = !isAbshodeh && !isCoinCategory
                val showCaratInput = !isCoinCategory || isAbshodeh || isParsianCoin
                val showGrossWeight = !isBankCoin
                val showNetWeightBanner = !isBankCoin

                val editCategorySuggestions = remember(categoryName, context) {
                    com.example.data.preferences.InventorySuggestionPreferences.getSuggestionsForCategory(context, categoryName)
                }

                // عنوان
                GoldInputField(
                    label = "عنوان / نام قطعه",
                    value = title,
                    onValueChange = { title = it },
                    trailingIcon = Icons.Default.Info,
                    iconTint = GoldLight,
                    keyboardType = KeyboardType.Text,
                    visualTransformation = VisualTransformation.None,
                    suggestion = editCategorySuggestions.title,
                    suggestions = editCategorySuggestions.titleList,
                    onApplySuggestion = { title = it },
                    modifier = Modifier.fillMaxWidth()
                )

                // ۱. ردیف اول: قیمت خرید گرمی  -  اجرت ساخت خرید
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isAbshodehOrIngotLabel = isAbshodeh ||
                        categoryName.contains("ابشده") ||
                        title.contains("ابشده") ||
                        item.goldType.equals("GOLD_MELTED", ignoreCase = true) ||
                        item.goldType.equals("GOLD_INGOT", ignoreCase = true)
                    GoldInputField(
                        label = if (isAbshodehOrIngotLabel) "قیمت خرید طلای ۱۸ عیار (تومان)" else "قیمت خرید گرمی (تومان)",
                        value = purchasePriceInput,
                        onValueChange = { purchasePriceInput = PersianFormatters.sanitizeDecimalInput(it) },
                        trailingIcon = Icons.Default.MonetizationOn,
                        iconTint = GoldLight,
                        keyboardType = KeyboardType.Number,
                        visualTransformation = ThousandsSeparatorVisualTransformation(),
                        suggestion = editCategorySuggestions.purchasePrice,
                        suggestions = editCategorySuggestions.purchasePriceList,
                        onApplySuggestion = { purchasePriceInput = it },
                        modifier = Modifier.weight(1.3f)
                    )

                    GoldInputField(
                        label = "اجرت ساخت خرید",
                        value = purchaseWagePercentInput,
                        onValueChange = { purchaseWagePercentInput = it },
                        trailingIcon = Icons.Default.Percent,
                        iconTint = GoldLight,
                        keyboardType = KeyboardType.Decimal,
                        visualTransformation = VisualTransformation.None,
                        suggestion = editCategorySuggestions.purchaseWage,
                        suggestions = editCategorySuggestions.purchaseWageList,
                        onApplySuggestion = { purchaseWagePercentInput = it },
                        modifier = Modifier.weight(1.1f)
                    )
                }

                // ۲. ردیف دوم: تعداد  -  وزن ناخالص  -  عیار
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GoldQuantityInputField(
                        label = "تعداد",
                        value = quantityInput,
                        onValueChange = {
                            quantityInput = it
                            quantityError = null
                        },
                        onIncrement = {
                            val cur = quantityInput.toIntOrNull() ?: 1
                            quantityInput = (cur + 1).toString()
                            quantityError = null
                        },
                        onDecrement = {
                            val cur = quantityInput.toIntOrNull() ?: 1
                            quantityInput = (cur - 1).coerceAtLeast(1).toString()
                            quantityError = null
                        },
                        trailingIcon = Icons.Default.FormatListNumbered,
                        iconTint = GoldLight,
                        isError = quantityError != null,
                        errorMessage = quantityError,
                        focusRequester = quantityFocusRequester,
                        modifier = Modifier.weight(1.2f)
                    )

                    if (showGrossWeight) {
                        if (isParsianCoin) {
                            ParsianWeightSpinner(
                                selectedWeightInput = weightInput,
                                onWeightSelected = {
                                    weightInput = it
                                    weightError = null
                                },
                                isError = weightError != null,
                                errorMessage = weightError,
                                modifier = Modifier.weight(1.4f)
                            )
                        } else {
                            GoldInputField(
                                label = "وزن ناخالص (گرم) *",
                                value = weightInput,
                                onValueChange = {
                                    weightInput = it
                                    weightError = null
                                },
                                trailingIcon = Icons.Default.Scale,
                                iconTint = CyanAccent,
                                keyboardType = KeyboardType.Decimal,
                                visualTransformation = VisualTransformation.None,
                                isError = weightError != null,
                                errorMessage = weightError,
                                focusRequester = weightFocusRequester,
                                modifier = Modifier.weight(1.3f)
                            )
                        }
                    }

                    if (showCaratInput) {
                        GoldInputField(
                            label = "عیار",
                            value = caratInput,
                            onValueChange = {
                                caratInput = it
                                caratError = null
                            },
                            trailingIcon = Icons.Default.Category,
                            iconTint = GoldLight,
                            keyboardType = KeyboardType.Number,
                            visualTransformation = VisualTransformation.None,
                            isError = caratError != null,
                            errorMessage = caratError,
                            focusRequester = caratFocusRequester,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                }

                // ۳. ردیف سوم: کسر سنگ  -  متعلقات
                if (showStoneWeightAndAccessories) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GoldInputField(
                            label = "کسر سنگ (گرم)",
                            value = stoneWeightInput,
                            onValueChange = { stoneWeightInput = it },
                            trailingIcon = Icons.Default.Scale,
                            iconTint = Color(0xFFEF4444),
                            keyboardType = KeyboardType.Decimal,
                            visualTransformation = VisualTransformation.None,
                            suggestion = editCategorySuggestions.stoneWeight,
                            suggestions = editCategorySuggestions.stoneWeightList,
                            onApplySuggestion = { stoneWeightInput = it },
                            modifier = Modifier.weight(1.1f)
                        )

                        GoldInputField(
                            label = "متعلقات (تومان)",
                            value = accessoriesInput,
                            onValueChange = { accessoriesInput = PersianFormatters.sanitizeDecimalInput(it) },
                            trailingIcon = Icons.Default.MonetizationOn,
                            iconTint = CyanAccent,
                            keyboardType = KeyboardType.Number,
                            visualTransformation = ThousandsSeparatorVisualTransformation(),
                            modifier = Modifier.weight(1.2f)
                        )
                    }
                }

                // ۴. بنر نمایش زنده وزن خالص
                if (showNetWeightBanner) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val qty = quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    val displayNetWeight = if (isParsianCoin) (parsedWeight * qty) else calculatedNetWeight
                    val editCaratVal = caratInput.toIntOrNull() ?: item.carat
                    val converted750 = if (isAbshodeh && editCaratVal > 0) ((calculatedNetWeight * editCaratVal) / 750.0) else null
                    val formulaSubtitle = if (isParsianCoin) {
                        "${PersianFormatters.toPersianDigits(qty.toString())} عدد × ${PersianFormatters.formatWeight(parsedWeight)} گرم"
                    } else null

                    CalculatedNetWeightBanner(
                        calculatedNetWeight = displayNetWeight,
                        formulaSubtitle = formulaSubtitle,
                        convertedWeight750 = converted750
                    )
                }

                // ۵. ردیف چهارم: اجرت ساخت فروش  -  سود فروشگاه  -  ارزش افزوده
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!isCoinCategory) {
                        GoldInputField(
                            label = "اجرت ساخت فروش",
                            value = wagePercentInput,
                            onValueChange = { wagePercentInput = it },
                            trailingIcon = Icons.Default.Percent,
                            iconTint = Color(0xFFA78BFA),
                            keyboardType = KeyboardType.Decimal,
                            visualTransformation = VisualTransformation.None,
                            suggestion = editCategorySuggestions.saleWage,
                            suggestions = editCategorySuggestions.saleWageList,
                            onApplySuggestion = { wagePercentInput = it },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    GoldInputField(
                        label = "سود فروشگاه (%)",
                        value = profitPercentInput,
                        onValueChange = {
                            profitPercentInput = it
                            profitError = null
                        },
                        trailingIcon = Icons.Default.TrendingUp,
                        iconTint = EmeraldGlow,
                        keyboardType = KeyboardType.Decimal,
                        visualTransformation = VisualTransformation.None,
                        isError = profitError != null,
                        errorMessage = profitError,
                        focusRequester = profitFocusRequester,
                        suggestion = editCategorySuggestions.profit,
                        suggestions = editCategorySuggestions.profitList,
                        onApplySuggestion = {
                            profitPercentInput = it
                            profitError = null
                        },
                        modifier = Modifier.weight(1f)
                    )

                    if (!isCoinCategory) {
                        GoldInputField(
                            label = "ارزش افزوده",
                            value = taxPercentInput,
                            onValueChange = {
                                taxPercentInput = it
                                taxError = null
                            },
                            trailingIcon = Icons.Default.Percent,
                            iconTint = CyanAccent,
                            keyboardType = KeyboardType.Decimal,
                            visualTransformation = VisualTransformation.None,
                            isError = taxError != null,
                            errorMessage = taxError,
                            focusRequester = taxFocusRequester,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                val editCaratVal = caratInput.toIntOrNull() ?: item.carat
                val editAbshodehConverted750 = if (isAbshodeh && editCaratVal > 0) ((calculatedNetWeight * editCaratVal) / 750.0) else null
                DualCalculationSummaryCard(
                    netWeight = if (showNetWeightBanner) calculatedNetWeight else 0.0,
                    purchasePricePerGram = PersianFormatters.parseToman(purchasePriceInput),
                    purchaseWagePercent = PersianFormatters.parseAmount(purchaseWagePercentInput),
                    saleWagePercent = PersianFormatters.parseAmount(wagePercentInput),
                    profitPercent = PersianFormatters.parseAmount(profitPercentInput),
                    taxPercent = PersianFormatters.parseAmount(taxPercentInput),
                    accessoriesAmount = if (showStoneWeightAndAccessories) PersianFormatters.parseToman(accessoriesInput) else 0L,
                    quantity = (quantityInput.toIntOrNull() ?: 1),
                    isCoinCategory = isCoinCategory,
                    isParsianCoin = isParsianCoin,
                    isAbshodeh = isAbshodeh,
                    carat = editCaratVal,
                    convertedWeight750 = editAbshodehConverted750
                )

                Spacer(modifier = Modifier.height(8.dp))

                // ۶. کد بارکد
                GoldInputField(
                    label = "کد بارکد قطعه",
                    value = barcodeInput,
                    onValueChange = { raw ->
                        val englishRaw = PersianFormatters.normalizeToEnglishDigits(raw)
                        val filtered = englishRaw.filter { ch ->
                            (ch in '0'..'9') || (ch in 'a'..'z') || (ch in 'A'..'Z')
                        }.take(10)
                        barcodeInput = filtered
                    },
                    trailingIcon = Icons.Default.QrCodeScanner,
                    iconTint = GoldPrimary,
                    keyboardType = KeyboardType.Text,
                    visualTransformation = VisualTransformation.None,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("انصراف", color = colors.textSecondary, fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            val vRes = validateGoldForm(
                                title = title,
                                selectedCategory = categoryName,
                                isCoinCategory = isCoinCategory,
                                showGrossWeight = showGrossWeight,
                                showCaratInput = showCaratInput,
                                weightInput = weightInput,
                                caratInput = caratInput,
                                profitPercentInput = profitPercentInput,
                                taxPercentInput = taxPercentInput,
                                quantityInput = quantityInput,
                                context = context
                            )

                            quantityError = vRes.quantityError
                            weightError = vRes.weightError
                            caratError = vRes.caratError
                            profitError = vRes.profitError
                            taxError = vRes.taxError

                            if (!vRes.isValid) {
                                when {
                                    vRes.quantityError != null -> try { quantityFocusRequester.requestFocus() } catch (_: Exception) {}
                                    vRes.weightError != null -> try { weightFocusRequester.requestFocus() } catch (_: Exception) {}
                                    vRes.caratError != null -> try { caratFocusRequester.requestFocus() } catch (_: Exception) {}
                                    vRes.profitError != null -> try { profitFocusRequester.requestFocus() } catch (_: Exception) {}
                                    vRes.taxError != null -> try { taxFocusRequester.requestFocus() } catch (_: Exception) {}
                                }
                                return@Button
                            }

                            showConfirmEditDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("ذخیره تغییرات", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (showConfirmEditDialog) {
            val w = PersianFormatters.parseAmount(weightInput)
            val stW = PersianFormatters.parseAmount(stoneWeightInput)
            val qty = quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1
            val crt = caratInput.toIntOrNull() ?: item.carat
            val wgPct = PersianFormatters.parseAmount(wagePercentInput)
            val purPrice = PersianFormatters.parseToman(purchasePriceInput)
            val profPct = profitPercentInput.toDoubleOrNull() ?: item.profitPercent

            AlertDialog(
                onDismissRequest = { showConfirmEditDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = GoldPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Text(
                        text = "تأیید ذخیره تغییرات",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = colors.textPrimary
                    )
                },
                text = {
                    Text(
                        text = "آیا از ذخیره تغییرات اعمال‌شده در این قطعه طلا اطمینان دارید؟",
                        fontSize = 12.5.sp,
                        color = colors.textSecondary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showConfirmEditDialog = false
                            val cleanUserNotes = item.notes
                                .split("|")
                                .map { it.trim() }
                                .filterNot { it.startsWith("سازنده:") || it.startsWith("اجرت خرید:") }
                                .filter { it.isNotBlank() }
                                .joinToString(" | ")

                            val existingManufacturer = if (item.notes.contains("سازنده:")) {
                                item.notes.substringAfter("سازنده:").substringBefore("|").trim()
                            } else ""

                            val updatedNotes = buildString {
                                if (existingManufacturer.isNotBlank()) append("سازنده: $existingManufacturer")
                                if (purchaseWagePercentInput.isNotBlank()) {
                                    if (isNotEmpty()) append(" | ")
                                    append("اجرت خرید: ${purchaseWagePercentInput}%")
                                }
                                if (cleanUserNotes.isNotBlank()) {
                                    if (isNotEmpty()) append(" | ")
                                    append(cleanUserNotes)
                                }
                            }

                            val updated = item.copy(
                                title = title.ifBlank { item.title },
                                weight = w,
                                stoneWeight = stW,
                                netWeight = (w - stW).coerceAtLeast(0.0),
                                carat = crt,
                                wagePercent = wgPct,
                                purchasePricePerGram = purPrice,
                                profitPercent = profPct,
                                quantity = qty,
                                accessories = accessoriesInput,
                                barcode = barcodeInput.ifBlank { item.barcode },
                                notes = updatedNotes,
                                imageUri = imageUri,
                                location = location,
                                purchaseWagePercent = PersianFormatters.parseAmount(purchaseWagePercentInput).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                                purchaseTaxPercent = PersianFormatters.parseAmount(taxPercentInput).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                                accessoriesAmount = PersianFormatters.parseToman(accessoriesInput).coerceAtLeast(0L)
                            )
                            com.example.data.preferences.InventorySuggestionPreferences.saveSuggestions(
                                context = context,
                                category = item.goldType,
                                title = title,
                                purchasePrice = purchasePriceInput,
                                purchaseWage = purchaseWagePercentInput,
                                saleWage = wagePercentInput,
                                profit = profitPercentInput,
                                stoneWeight = stoneWeightInput
                            )
                            onSave(updated)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("تأیید", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showConfirmEditDialog = false }
                    ) {
                        Text("انصراف", color = colors.textSecondary, fontSize = 12.sp)
                    }
                },
                containerColor = colors.cardElevated,
                shape = RoundedCornerShape(14.dp)
            )
        }
    }
}

@Composable
private fun ReportSpinnerDropdown(
    label: String,
    selectedValueText: String,
    options: List<Pair<String, Int>>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = LocalAppColors.current

    Column(modifier = modifier) {
        Text(text = label, fontSize = 11.sp, color = colors.textSecondary)
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.cardElevated)
                .border(1.2.dp, if (colors.isDark && colors.isGlass) colors.inputBorder else ModernBlueBorder, RoundedCornerShape(8.dp))
                .clickable { expanded = true }
                .padding(horizontal = 8.dp, vertical = 7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selectedValueText,
                    color = colors.textPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = GoldPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .background(colors.cardBackground)
                    .heightIn(max = 280.dp)
            ) {
                options.forEach { (disp, value) ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = disp,
                                fontSize = 12.sp,
                                color = if (disp == selectedValueText) GoldPrimary else colors.textPrimary,
                                fontWeight = if (disp == selectedValueText) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            onSelect(value)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun InventoryReportDialog(
    viewModel: GoldCalculatorViewModel,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = androidx.compose.ui.platform.LocalContext.current

    // محاسبه تاریخ امروز شمسی به عنوان مقدار پیش‌فرض اسپینرها
    val todayJalali = remember {
        val todayCal = Calendar.getInstance()
        val gy = todayCal.get(Calendar.YEAR)
        val gm = todayCal.get(Calendar.MONTH) + 1
        val gd = todayCal.get(Calendar.DAY_OF_MONTH)
        PersianFormatters.gregorianToJalali(gy, gm, gd)
    }

    // مقادیر اسپینرهای تاریخ (پیش‌فرض روی امروز) و وضعیت فعال بودن فیلتر تاریخ
    var selectedDay by remember { mutableIntStateOf(todayJalali.day) }
    var selectedMonth by remember { mutableIntStateOf(todayJalali.month) }
    var selectedYear by remember { mutableIntStateOf(todayJalali.year) }
    var applyDateFilter by remember { mutableStateOf(false) }
    var includeInactive by remember { mutableStateOf(false) }
    var showGlobalHistory by remember { mutableStateOf(false) }
    var showDormancyReport by remember { mutableStateOf(false) }
    var dormancyHistoryItem by remember { mutableStateOf<GoldItemEntity?>(null) }
    var dormancyPreviewCount by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        val snap = viewModel.loadDormancyBaseSnapshot()
        val quickReport = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            com.example.data.util.InventoryDormancyUtil.buildDormancyReport(
                snapshot = snap,
                marketItems = emptyList(),
                preset = com.example.data.util.DormancyPreset.DEFAULT
            )
        }
        dormancyPreviewCount = quickReport.dormantItemCount
    }

    var reportData by remember { mutableStateOf<GoldCalculatorViewModel.InventoryReportData?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    // نام ماه‌های شمسی
    val persianMonths = remember {
        listOf(
            "فروردین" to 1, "اردیبهشت" to 2, "خرداد" to 3,
            "تیر" to 4, "مرداد" to 5, "شهریور" to 6,
            "مهر" to 7, "آبان" to 8, "آذر" to 9,
            "دی" to 10, "بهمن" to 11, "اسفند" to 12
        )
    }

    // روزهای واقعی ماه انتخاب‌شده بر اساس تقویم شمسی و سال کبیسه
    val maxMonthDays = PersianFormatters.getJalaliMonthDays(selectedYear, selectedMonth)
    val effectiveDay = selectedDay.coerceIn(1, maxMonthDays)
    val dayOptions = remember(maxMonthDays) {
        (1..maxMonthDays).map { PersianFormatters.toPersianDigits(it.toString()) to it }
    }

    // سال‌های شمسی پویا (شامل سال جاری، بازه اطراف آن و تمام سال‌های ثبت‌شده در سوابق)
    val yearOptions = remember(reportData?.availableYears, todayJalali.year) {
        val years = reportData?.availableYears
            ?.takeIf { it.isNotEmpty() }
            ?: ((todayJalali.year - 4)..(todayJalali.year + 1)).toList()
        years.map { PersianFormatters.toPersianDigits(it.toString()) to it }
    }

    // دریافت داده‌های گزارش بر اساس فیلتر تاریخ و وضعیت اقلام غیرفعال
    LaunchedEffect(effectiveDay, selectedMonth, selectedYear, applyDateFilter, includeInactive) {
        if (selectedDay != effectiveDay) {
            selectedDay = effectiveDay
        }
        isLoading = true
        reportData = viewModel.getInventoryReportData(
            dateFilter = Triple(effectiveDay, selectedMonth, selectedYear),
            applyFilter = applyDateFilter,
            includeInactive = includeInactive
        )
        isLoading = false
    }

    val selectedMonthName = persianMonths.firstOrNull { it.second == selectedMonth }?.first ?: "فروردین"
    val dateReportTitle = "${PersianFormatters.toPersianDigits(effectiveDay.toString())} $selectedMonthName ${PersianFormatters.toPersianDigits(selectedYear.toString())}"
    val inactiveNote = if (includeInactive) " (شامل غیرفعال‌ها)" else " (فقط اقلام فعال و قابل فروش)"
    val exportReportDateText = if (applyDateFilter) {
        "$dateReportTitle$inactiveNote"
    } else {
        "تمام تاریخ‌ها$inactiveNote - تاریخ تنظیم: ${PersianFormatters.getTodayShamsiDateReadable()}"
    }
    val reportExportController = com.example.data.util.rememberDocumentExportController()
    val latestIsLoadingState = rememberUpdatedState(isLoading)
    val latestReportDataState = rememberUpdatedState(reportData)

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (colors.isDark && colors.isGlass) colors.sheetBackground else if (colors.isDark) Color(0xFF0F1D28) else Color(0xFFFFFFFF)
            ),
            border = BorderStroke(1.2.dp, GoldPrimary.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // سربرگ دیالوگ
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Assessment, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(20.dp))
                        Text(
                            text = "گزارش موجودی انبار و تحلیل فروش",
                            color = GoldPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("report_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // بخش انتخاب بازه گزارش و فیلتر تاریخ شمسی
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
                    border = BorderStroke(
                        1.dp,
                        if (applyDateFilter) GoldPrimary.copy(alpha = 0.75f)
                        else if (colors.isDark && colors.isGlass) colors.cardBorder
                        else ModernBlueBorder.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = if (applyDateFilter) {
                                "فیلتر فعال برای تاریخ: $dateReportTitle"
                            } else {
                                "بازه گزارش: تمام تاریخ‌ها (برای فیلتر، تاریخ را انتخاب کنید)"
                            },
                            color = if (applyDateFilter) GoldPrimary else colors.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = !applyDateFilter,
                                onClick = { applyDateFilter = false },
                                label = {
                                    Text(
                                        text = "تمام تاریخ‌ها",
                                        fontSize = 10.5.sp,
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldPrimary.copy(alpha = 0.22f),
                                    selectedLabelColor = GoldPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = !applyDateFilter,
                                    borderColor = if (!applyDateFilter) GoldPrimary else colors.cardBorder
                                ),
                                modifier = Modifier.testTag("report_all_dates_chip")
                            )

                            FilterChip(
                                selected = applyDateFilter,
                                onClick = { applyDateFilter = true },
                                label = {
                                    Text(
                                        text = "تاریخ انتخابی",
                                        fontSize = 10.5.sp,
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldPrimary.copy(alpha = 0.22f),
                                    selectedLabelColor = GoldPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = applyDateFilter,
                                    borderColor = if (applyDateFilter) GoldPrimary else colors.cardBorder
                                ),
                                modifier = Modifier.testTag("report_selected_date_chip")
                            )

                            val isTodaySelected = effectiveDay == todayJalali.day &&
                                selectedMonth == todayJalali.month &&
                                selectedYear == todayJalali.year
                            if (!applyDateFilter || !isTodaySelected) {
                                TextButton(
                                    onClick = {
                                        selectedYear = todayJalali.year
                                        selectedMonth = todayJalali.month
                                        selectedDay = todayJalali.day
                                        applyDateFilter = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("report_today_button")
                                ) {
                                    Text(
                                        text = "امروز",
                                        color = GoldPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // ۳ اسپینر برای روز، ماه، سال (انتخاب هر بخش به‌طور خودکار فیلتر تاریخ را فعال می‌کند)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ReportSpinnerDropdown(
                                label = "روز",
                                selectedValueText = PersianFormatters.toPersianDigits(effectiveDay.toString()),
                                options = dayOptions,
                                onSelect = { newDay ->
                                    selectedDay = newDay
                                    applyDateFilter = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("report_day_spinner")
                            )

                            ReportSpinnerDropdown(
                                label = "ماه",
                                selectedValueText = selectedMonthName,
                                options = persianMonths,
                                onSelect = { newMonth ->
                                    selectedMonth = newMonth
                                    val newMaxDays = PersianFormatters.getJalaliMonthDays(selectedYear, newMonth)
                                    if (selectedDay > newMaxDays) {
                                        selectedDay = newMaxDays
                                    }
                                    applyDateFilter = true
                                },
                                modifier = Modifier
                                    .weight(1.3f)
                                    .testTag("report_month_spinner")
                            )

                            ReportSpinnerDropdown(
                                label = "سال",
                                selectedValueText = PersianFormatters.toPersianDigits(selectedYear.toString()),
                                options = yearOptions,
                                onSelect = { newYear ->
                                    selectedYear = newYear
                                    val newMaxDays = PersianFormatters.getJalaliMonthDays(newYear, selectedMonth)
                                    if (selectedDay > newMaxDays) {
                                        selectedDay = newMaxDays
                                    }
                                    applyDateFilter = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("report_year_spinner")
                            )
                        }

                        if (isLoading) {
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                color = GoldPrimary,
                                trackColor = colors.cardBorder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // کارت خلاصه آمار موجودی و فروش (هم‌تراز با فیلتر فعال یا جامع)
                val currentItems = reportData?.filteredItems ?: emptyList()
                val totalNetWeight = reportData?.totalAvailableWeight
                    ?: currentItems.sumOf { InventoryStockChecker.resolveEffectiveNetWeight(it) }
                val totalQuantity = reportData?.totalAvailableCount
                    ?: currentItems.sumOf { InventoryStockChecker.resolveInventoryUnitCount(it) }
                val totalSoldCount = reportData?.totalSoldCount ?: 0

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardElevated)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (applyDateFilter) "ثبت‌شده این تاریخ" else "کل اقلام موجود",
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${PersianFormatters.toPersianDigits(totalQuantity.toString())} عدد",
                            color = GoldPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(modifier = Modifier.width(1.dp).height(24.dp).background(colors.cardBorder))

                    Column(
                        modifier = Modifier.weight(1.2f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "مجموع وزن خالص",
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${PersianFormatters.formatWeight(totalNetWeight)} گرم",
                            color = EmeraldGlow,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(modifier = Modifier.width(1.dp).height(24.dp).background(colors.cardBorder))

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (applyDateFilter) "فروش این تاریخ" else "کل فروخته‌شده",
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${PersianFormatters.toPersianDigits(totalSoldCount.toString())} عدد",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // تفکیک شفاف اقلام خارج از موجودی قابل فروش (غیرفعال، مرجوعی، در تعمیر/ذوب) + کلید نمایش غیرفعال‌ها
                val reportInactiveCount = reportData?.inactiveCount ?: 0
                val reportInactiveWeight = reportData?.inactiveWeight ?: 0.0
                val reportReturnedCount = reportData?.returnedCount ?: 0
                val reportWorkflowCount = reportData?.inRepairOrMeltingCount ?: 0
                if (reportInactiveCount > 0 || reportReturnedCount > 0 || reportWorkflowCount > 0) {
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = AmberWarn.copy(alpha = 0.08f)),
                        border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val parts = buildList {
                                if (reportInactiveCount > 0) {
                                    add("${PersianFormatters.toPersianDigits(reportInactiveCount.toString())} عدد غیرفعال (${PersianFormatters.formatWeight(reportInactiveWeight)}g)")
                                }
                                if (reportReturnedCount > 0) {
                                    add("${PersianFormatters.toPersianDigits(reportReturnedCount.toString())} عدد مرجوعی")
                                }
                                if (reportWorkflowCount > 0) {
                                    add("${PersianFormatters.toPersianDigits(reportWorkflowCount.toString())} عدد در تعمیر/کوره")
                                }
                            }
                            Text(
                                text = "اقلام خارج از موجودی قابل فروش: ${parts.joinToString(" • ")}",
                                color = colors.textPrimary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (reportInactiveCount > 0) {
                                FilterChip(
                                    selected = includeInactive,
                                    onClick = { includeInactive = !includeInactive },
                                    label = {
                                        Text(
                                            text = if (includeInactive) "اقلام غیرفعال در گزارش لحاظ شده‌اند ✓" else "لحاظ کردن اقلام غیرفعال در گزارش (${PersianFormatters.toPersianDigits(reportInactiveCount.toString())} عدد)",
                                            fontSize = 10.5.sp,
                                            fontWeight = if (includeInactive) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AmberWarn.copy(alpha = 0.22f),
                                        selectedLabelColor = AmberWarn
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = includeInactive,
                                        borderColor = if (includeInactive) AmberWarn else colors.cardBorder
                                    ),
                                    modifier = Modifier.testTag("report_include_inactive_chip")
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // بخش پرفروش‌ترین‌ها و کم‌فروش‌ترین‌ها (تحلیل فروش منطبق با بازه)
                Text(
                    text = if (applyDateFilter) {
                        "تحلیل فروش در تاریخ $dateReportTitle"
                    } else {
                        "تحلیل وضعیت فروش اقلام انبار"
                    },
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // کارت پرفروش‌ترین‌ها
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = EmeraldGlow.copy(alpha = 0.08f)),
                        border = BorderStroke(1.dp, EmeraldGlow.copy(alpha = 0.4f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.TrendingUp, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (applyDateFilter) "پرفروش‌ترین این تاریخ" else "پرفروش‌ترین‌ها",
                                    color = EmeraldGlow,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            val bestList = reportData?.bestSellingTitles ?: emptyList()
                            if (bestList.isEmpty()) {
                                Text(
                                    text = if (applyDateFilter) "در این تاریخ فروشی ثبت نشده" else "هنوز فروشی ثبت نشده",
                                    color = colors.textSecondary,
                                    fontSize = 10.sp
                                )
                            } else {
                                bestList.take(3).forEach { (t, cnt) ->
                                    Text(
                                        text = "• $t (${PersianFormatters.toPersianDigits(cnt.toString())} فروش)",
                                        color = colors.textPrimary,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // کارت کم‌فروش‌ترین‌ها / راکدترین‌ها (ورودی گزارش جامع کالاهای راکد و سرمایه راکد — INV-03C)
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = AmberWarn.copy(alpha = 0.08f)),
                        border = BorderStroke(1.2.dp, AmberWarn.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable { showDormancyReport = true }
                            .testTag("report_open_dormancy_card")
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.TrendingDown, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "کم‌فروش و راکد",
                                    color = AmberWarn,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            val previewCount = dormancyPreviewCount
                            Text(
                                text = when {
                                    previewCount == null -> "در حال بررسی رکود ۹۰ روزه..."
                                    previewCount == 0 -> "بدون پارت راکد (≥۹۰ روز)"
                                    else -> "${PersianFormatters.toPersianDigits(previewCount.toString())} پارت راکد (≥۹۰ روز)"
                                },
                                color = colors.textPrimary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "لمس برای گزارش کامل سرمایه راکد",
                                color = AmberWarn,
                                fontSize = 9.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // ورود به بخش مستقل تاریخچه کل تغییرات انبار (همه پارت‌ها و کالاهای حذف‌شده)
                OutlinedButton(
                    onClick = { showGlobalHistory = true },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.2.dp, GoldPrimary.copy(alpha = 0.75f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = GoldPrimary.copy(alpha = 0.10f),
                        contentColor = GoldPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("report_open_global_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = "تاریخچه کل تغییرات انبار",
                        tint = GoldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "تاریخچه کل تغییرات انبار (همه پارت‌ها و حذف‌شده‌ها)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // دکمه‌های عملیات خروجی PDF و اکسل
                Text(
                    text = "خروجی و چاپ گزارش (${PersianFormatters.toPersianDigits(currentItems.size.toString())} ردیف موجودی):",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                val hasExportItems = currentItems.isNotEmpty()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // دکمه خروجی PDF
                    Button(
                        onClick = {
                            val capturedData = reportData
                            val targetList = capturedData?.filteredItems ?: emptyList()
                            if (targetList.isEmpty()) {
                                viewModel.emitToast(
                                    if (applyDateFilter) "در این تاریخ کالای موجودی برای صدور PDF یافت نشد."
                                    else "هیچ کالای موجودی در انبار برای صدور PDF وجود ندارد."
                                )
                            } else {
                                val capturedDateText = exportReportDateText
                                reportExportController.launchFileExport(
                                    key = "inventory_report_pdf",
                                    label = "در حال تولید PDF گزارش موجودی...",
                                    snapshotValidator = {
                                        !latestIsLoadingState.value && latestReportDataState.value === capturedData
                                    },
                                    producer = { isCancelled ->
                                        InventoryReportUtil.exportToPdfAsync(
                                            context = context,
                                            items = targetList,
                                            reportDateText = capturedDateText,
                                            storeName = "سامانه طلا و جواهر زرنگر",
                                            isCancelled = isCancelled
                                        )
                                    },
                                    onReady = { pdfFile ->
                                        ShareUtil.shareFile(
                                            context = context,
                                            file = pdfFile,
                                            mimeType = "application/pdf",
                                            title = "گزارش موجودی طلا و شمش (PDF)"
                                        )
                                    },
                                    onError = {
                                        viewModel.emitToast("خطا در تولید فایل PDF گزارش.")
                                    },
                                    onStaleSnapshot = {
                                        viewModel.emitToast("فیلتر گزارش تغییر کرد؛ لطفاً دوباره خروجی بگیرید.")
                                    }
                                )
                            }
                        },
                        enabled = !isLoading && !reportExportController.isExporting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (hasExportItems) GoldPrimary else GoldPrimary.copy(alpha = 0.4f)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("report_export_pdf_button")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("خروجی PDF / پرینت", color = Color.Black, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }

                    // دکمه خروجی اکسل
                    Button(
                        onClick = {
                            val capturedData = reportData
                            val targetList = capturedData?.filteredItems ?: emptyList()
                            if (targetList.isEmpty()) {
                                viewModel.emitToast(
                                    if (applyDateFilter) "در این تاریخ کالای موجودی برای صدور اکسل یافت نشد."
                                    else "هیچ کالای موجودی در انبار برای صدور اکسل وجود ندارد."
                                )
                            } else {
                                val capturedDateText = exportReportDateText
                                reportExportController.launchFileExport(
                                    key = "inventory_report_csv",
                                    label = "در حال تولید فایل اکسل موجودی...",
                                    useIoDispatcher = true,
                                    snapshotValidator = {
                                        !latestIsLoadingState.value && latestReportDataState.value === capturedData
                                    },
                                    producer = { isCancelled ->
                                        InventoryReportUtil.exportToExcelCsvAsync(
                                            context = context,
                                            items = targetList,
                                            reportDateText = capturedDateText,
                                            isCancelled = isCancelled
                                        )
                                    },
                                    onReady = { csvFile ->
                                        ShareUtil.shareFile(
                                            context = context,
                                            file = csvFile,
                                            mimeType = "text/csv",
                                            title = "خروجی اکسل موجودی انبار طلا"
                                        )
                                    },
                                    onError = {
                                        viewModel.emitToast("خطا در تولید فایل اکسل گزارش.")
                                    },
                                    onStaleSnapshot = {
                                        viewModel.emitToast("فیلتر گزارش تغییر کرد؛ لطفاً دوباره خروجی بگیرید.")
                                    }
                                )
                            }
                        },
                        enabled = !isLoading && !reportExportController.isExporting,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                        border = BorderStroke(1.2.dp, if (hasExportItems) GoldPrimary else GoldPrimary.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("report_export_excel_button")
                    ) {
                        Text(
                            text = "خروجی اکسل (Excel)",
                            color = if (hasExportItems) GoldPrimary else GoldPrimary.copy(alpha = 0.6f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (reportExportController.isExporting) {
                    Spacer(modifier = Modifier.height(6.dp))
                    com.example.data.util.DocumentExportProgressBanner(controller = reportExportController)
                }

                Spacer(modifier = Modifier.height(12.dp))

                // پیش‌نمایش اقلام فیلترشده
                if (currentItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (applyDateFilter) "در این تاریخ قطعه‌ای در انبار ثبت نشده است" else "هیچ قطعه‌ای در انبار وجود ندارد",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    Text(
                        text = "پیش‌نمایش لیست کالاهای موجود در گزارش:",
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.cardElevated)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        currentItems.take(6).forEachIndexed { i, item ->
                            val isBankCoin = InventoryStockChecker.isStandardBankCoin(item)
                            val effectiveNetWeight = InventoryStockChecker.resolveEffectiveNetWeight(item)
                            val unitCount = InventoryStockChecker.resolveInventoryUnitCount(item)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = "${PersianFormatters.toPersianDigits((i + 1).toString())}.",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = item.title,
                                        color = colors.textPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Text(
                                        text = "(${item.barcode})",
                                        color = GoldPrimary,
                                        fontSize = 10.sp,
                                        maxLines = 1
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isBankCoin) "عددی (بانکی)" else "${PersianFormatters.formatWeight(effectiveNetWeight)}g",
                                        color = if (isBankCoin) GoldPrimary else EmeraldGlow,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${PersianFormatters.toPersianDigits(unitCount.toString())} عدد",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        if (currentItems.size > 6) {
                            Text(
                                text = "... و ${PersianFormatters.toPersianDigits((currentItems.size - 6).toString())} ردیف دیگر در فایل خروجی PDF/اکسل",
                                color = GoldPrimary,
                                fontSize = 10.5.sp,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showGlobalHistory) {
        InventoryGlobalHistoryDialog(
            viewModel = viewModel,
            onDismiss = { showGlobalHistory = false }
        )
    }

    if (showDormancyReport) {
        com.example.ui.components.InventoryDormancyReportDialog(
            viewModel = viewModel,
            onDismiss = { showDormancyReport = false },
            onOpenPartHistory = { item -> dormancyHistoryItem = item }
        )
    }

    dormancyHistoryItem?.let { histItem ->
        InventoryPartHistoryDialog(
            batch = histItem,
            partNumber = 1,
            viewModel = viewModel,
            onDismiss = { dormancyHistoryItem = null }
        )
    }
}

private data class ItemInvoiceHistoryRecord(
    val invoice: SalesInvoiceEntity,
    val quantity: Int,
    val salePrice: Long,
    val customerName: String,
    val dateShamsi: String,
    val invoiceNumber: String,
    val matchedBarcodes: List<String> = emptyList()
)

@Composable
private fun ItemInvoicesHistoryDialog(
    item: GoldItemEntity,
    targetBatches: List<GoldItemEntity>,
    allInvoices: List<SalesInvoiceEntity>,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val historyExportController = com.example.data.util.rememberDocumentExportController()
    val batches = remember(item, targetBatches) { targetBatches.ifEmpty { listOf(item) } }

    // استخراج فاکتورهایی که این قطعه یا هر یک از پارت‌های زیرمجموعه آن (parentId) در آن‌ها ثبت شده است
    val itemRecords = remember(item, batches, allInvoices) {
        fun normalizeToken(raw: String): String =
            PersianFormatters.normalizeToEnglishDigits(raw.trim()).uppercase()

        val batchByNormBarcode = buildMap {
            for (b in batches) {
                for (code in GoldBarcodeUtil.resolveAllBatchBarcodes(b)) {
                    put(code, b)
                }
                val base = normalizeToken(b.barcode)
                if (base.isNotBlank()) put(base, b)
            }
        }
        val batchBarcodes = batchByNormBarcode.keys
        val batchIds = batches.map { it.id }.filter { it > 0L }.toSet()
        val batchById = batches.filter { it.id > 0L }.associateBy { it.id }
        val batchSoldInvoiceNumbers = batches
            .mapNotNull { normalizeToken(it.soldInvoiceNumber).takeIf { n -> n.isNotBlank() } }
            .toSet()

        fun resolveMatchedBarcodeForItem(pItem: InvoiceGoldItem): String? {
            val pBc = normalizeToken(pItem.barcode)
            if (pBc.isNotBlank() && pBc in batchBarcodes) {
                return pItem.barcode.trim().ifBlank { batchByNormBarcode[pBc]?.barcode?.trim() }
            }
            val pIdFull = normalizeToken(pItem.id)
            if (pIdFull.isNotBlank() && pIdFull in batchBarcodes) {
                return batchByNormBarcode[pIdFull]?.barcode?.trim()?.ifBlank { pIdFull }
            }
            val pIdBase = normalizeToken(if (pItem.id.contains("_")) pItem.id.substringBefore("_") else pItem.id)
            if (pIdBase.isNotBlank() && pIdBase in batchBarcodes) {
                return batchByNormBarcode[pIdBase]?.barcode?.trim()?.ifBlank { pIdBase }
            }
            val pIdNum = pIdBase.toLongOrNull()
            if (pIdNum != null && pIdNum in batchIds) {
                return batchById[pIdNum]?.barcode?.trim()?.takeIf { it.isNotBlank() } ?: "#$pIdNum"
            }
            val pTitleNorm = normalizeToken(pItem.title)
            if (pTitleNorm.isNotBlank()) {
                val foundBc = batchBarcodes.firstOrNull { bc -> pTitleNorm.contains(bc) }
                if (foundBc != null) {
                    return batchByNormBarcode[foundBc]?.barcode?.trim()?.ifBlank { foundBc }
                }
            }
            return null
        }

        val results = mutableListOf<ItemInvoiceHistoryRecord>()

        for (inv in allInvoices) {
            var isMatched = false
            var countInInv = 0
            var priceAtSale = 0L
            val matchedBarcodesSet = linkedSetOf<String>()
            val invNumNorm = normalizeToken(inv.invoiceNumber)
            val matchBySoldInvoice = invNumNorm.isNotBlank() && invNumNorm in batchSoldInvoiceNumbers

            if (inv.itemsJson.isNotBlank()) {
                val parsedItems = try {
                    InvoiceGoldItem.listFromJson(inv.itemsJson)
                } catch (_: Exception) {
                    emptyList()
                }

                val matchedItems = parsedItems.mapNotNull { pItem ->
                    resolveMatchedBarcodeForItem(pItem)?.let { matchedBc ->
                        pItem to matchedBc
                    }
                }

                if (matchedItems.isNotEmpty()) {
                    isMatched = true
                    countInInv = matchedItems.sumOf { (pItem, _) -> pItem.count.coerceAtLeast(1) }
                    priceAtSale = matchedItems.sumOf { (pItem, _) -> pItem.finalPrice }
                    matchedItems.forEach { (_, bc) -> matchedBarcodesSet.add(bc) }
                } else if (matchBySoldInvoice) {
                    isMatched = true
                    if (parsedItems.size == 1) {
                        countInInv = parsedItems.first().count.coerceAtLeast(1)
                        priceAtSale = parsedItems.first().finalPrice
                    } else {
                        countInInv = 1
                        priceAtSale = inv.finalPrice
                    }
                    batches
                        .filter { normalizeToken(it.soldInvoiceNumber) == invNumNorm }
                        .mapNotNull { it.barcode.trim().takeIf { b -> b.isNotBlank() } }
                        .forEach { matchedBarcodesSet.add(it) }
                }
            }

            if (!isMatched) {
                val invTitleNorm = normalizeToken(inv.itemTitle)
                val titleMatchedBarcodes = if (invTitleNorm.isNotBlank()) {
                    batchBarcodes.filter { bc -> invTitleNorm.contains(bc) }
                        .mapNotNull { bc -> batchByNormBarcode[bc]?.barcode?.trim()?.ifBlank { bc } }
                } else emptyList()

                if (matchBySoldInvoice || titleMatchedBarcodes.isNotEmpty()) {
                    isMatched = true
                    countInInv = 1
                    priceAtSale = inv.finalPrice
                    batches
                        .filter { normalizeToken(it.soldInvoiceNumber) == invNumNorm }
                        .mapNotNull { it.barcode.trim().takeIf { b -> b.isNotBlank() } }
                        .forEach { matchedBarcodesSet.add(it) }
                    titleMatchedBarcodes.forEach { matchedBarcodesSet.add(it) }
                }
            }

            if (isMatched) {
                results.add(
                    ItemInvoiceHistoryRecord(
                        invoice = inv,
                        quantity = if (countInInv > 0) countInInv else 1,
                        salePrice = if (priceAtSale > 0) priceAtSale else inv.finalPrice,
                        customerName = inv.customerName.ifBlank { if (inv.invoiceType == "BUY") "فروشنده محترم" else "مشتری محترم" },
                        dateShamsi = inv.dateShamsi,
                        invoiceNumber = inv.invoiceNumber,
                        matchedBarcodes = matchedBarcodesSet.toList()
                    )
                )
            }
        }
        results.sortedByDescending { it.invoice.timestamp }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
            border = BorderStroke(1.2.dp, GoldPrimary.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // هدر دیالوگ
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
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(EmeraldGlow.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ReceiptLong,
                                contentDescription = null,
                                tint = EmeraldGlow,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "سوابق فاکتورهای طلا",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = item.title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = GoldPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (batches.size > 1) {
                                    Text(
                                        text = " (${PersianFormatters.toPersianDigits(batches.size.toString())} پارت زیرمجموعه)",
                                        fontSize = 11.sp,
                                        color = colors.textSecondary
                                    )
                                } else if (item.barcode.isNotBlank()) {
                                    Text(
                                        text = " (${item.barcode})",
                                        fontSize = 11.sp,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "بستن",
                            tint = colors.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (itemRecords.isEmpty()) {
                    // حالت عدم وجود فاکتور
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(colors.cardBackground),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ReceiptLong,
                                    contentDescription = null,
                                    tint = colors.textSecondary.copy(alpha = 0.5f),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Text(
                                text = "هیچ فاکتوری برای این کالا ثبت نشده است",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "با صدور فاکتور شامل این کالا، اطلاعات آن در این بخش لیست خواهد شد.",
                                fontSize = 12.sp,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    // آمار خلاصه
                    val totalQuantity = itemRecords.sumOf { it.quantity }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.cardBackground)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "فاکتورهای یافت‌شده: ${PersianFormatters.toPersianDigits(itemRecords.size.toString())} مورد",
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "مجموع اقلام: ${PersianFormatters.toPersianDigits(totalQuantity.toString())} عدد",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldGlow
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (historyExportController.isExporting) {
                        com.example.data.util.DocumentExportProgressBanner(
                            controller = historyExportController,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(itemRecords, key = { it.invoice.id }) { record ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                                border = BorderStroke(1.dp, colors.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        historyExportController.launchFileExport(
                                            key = "inv_history_share_${record.invoice.id}",
                                            label = "در حال تولید PDF فاکتور...",
                                            producer = { isCancelled ->
                                                PdfExportHelper.buildSalesInvoicePdfFileAsync(context, record.invoice, isCancelled)
                                            },
                                            onReady = { pdfFile ->
                                                PdfExportHelper.shareSalesInvoicePdfFile(context, record.invoice, pdfFile)
                                            },
                                            onError = {
                                                com.example.data.util.showExportToast(context, "خطا در تولید فایل فاکتور", longDuration = true)
                                            }
                                        )
                                    }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // سطر اول: شماره فاکتور و تاریخ صدور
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
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(ModernBlue.copy(alpha = 0.15f))
                                                    .border(1.dp, ModernBlue.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "شماره فاکتور: ${PersianFormatters.toPersianDigits(record.invoiceNumber)}",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ModernBlue
                                                )
                                            }
                                            val typeLabel = if (record.invoice.invoiceType == "BUY") "خرید" else "فروش"
                                            val typeColor = if (record.invoice.invoiceType == "BUY") AmberWarn else EmeraldGlow
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(typeColor.copy(alpha = 0.12f))
                                                    .border(1.dp, typeColor.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = typeLabel,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = typeColor
                                                )
                                            }
                                            if (record.invoice.isVoided) {
                                                val voidRed = Color(0xFFEF4444)
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(voidRed.copy(alpha = 0.12f))
                                                        .border(1.dp, voidRed.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "ابطال/مرجوع",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = voidRed
                                                    )
                                                }
                                            }
                                        }

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = PersianFormatters.toPersianDigits(record.dateShamsi),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textSecondary
                                            )
                                            val formattedTime = remember(record.invoice.timestamp) {
                                                if (record.invoice.timestamp > 0) {
                                                    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
                                                    PersianFormatters.toPersianDigits(sdf.format(Date(record.invoice.timestamp)))
                                                } else ""
                                            }
                                            if (formattedTime.isNotBlank()) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.AccessTime,
                                                        contentDescription = null,
                                                        tint = colors.textSecondary.copy(alpha = 0.7f),
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                    Text(
                                                        text = formattedTime,
                                                        fontSize = 10.5.sp,
                                                        color = colors.textSecondary.copy(alpha = 0.85f)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // سطر طرف حساب
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "طرف حساب: ${record.customerName}",
                                            fontSize = 12.sp,
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }

                                    if (record.matchedBarcodes.isNotEmpty()) {
                                        Text(
                                            text = "پارت در فاکتور: ${record.matchedBarcodes.joinToString(" • ")}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = GoldPrimary
                                        )
                                    }

                                    // سطر قیمت طلا در زمان فروش (نرخ هر گرم پایه)
                                    if (record.invoice.pricePerGram > 0) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(GoldPrimary.copy(alpha = 0.08f))
                                                .border(0.8.dp, GoldPrimary.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                                                .padding(horizontal = 8.dp, vertical = 5.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "قیمت طلا در زمان فروش:",
                                                fontSize = 11.sp,
                                                color = colors.textSecondary
                                            )
                                            Text(
                                                text = "${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(record.invoice.pricePerGram))} تومان",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = GoldPrimary
                                            )
                                        }
                                    }

                                    // سطر تعداد موجود در فاکتور و مبلغ کل فاکتور
                                    val invoiceTotalAmount = if (record.invoice.finalPrice > 0) record.invoice.finalPrice else record.salePrice
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.cardElevated)
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "تعداد در فاکتور",
                                                fontSize = 10.5.sp,
                                                color = colors.textSecondary
                                            )
                                            Text(
                                                text = "${PersianFormatters.toPersianDigits(record.quantity.toString())} عدد",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = GoldPrimary
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "مبلغ کل فاکتور",
                                                fontSize = 10.5.sp,
                                                color = colors.textSecondary
                                            )
                                            Text(
                                                text = "${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(invoiceTotalAmount))} تومان",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = EmeraldGlow
                                            )
                                        }
                                    }

                                    if (record.salePrice > 0L && kotlin.math.abs(record.salePrice - invoiceTotalAmount) > 1L) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "سهم این کالا در فاکتور:",
                                                fontSize = 10.5.sp,
                                                color = colors.textSecondary
                                            )
                                            Text(
                                                text = "${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(record.salePrice))} تومان",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = EmeraldGlow
                                            )
                                        }
                                    }

                                    // دکمه مشاهده و ارسال فاکتور با منوی چاپ مستقیم و ارسال PDF
                                    var pdfMenuExpanded by remember { mutableStateOf(false) }
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        Button(
                                            onClick = { pdfMenuExpanded = true },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = ModernBlue.copy(alpha = 0.15f)
                                            ),
                                            border = BorderStroke(1.dp, ModernBlue.copy(alpha = 0.4f)),
                                            contentPadding = PaddingValues(vertical = 6.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.PictureAsPdf,
                                                    contentDescription = null,
                                                    tint = ModernBlue,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "مشاهده و ارسال مجدد فاکتور (PDF)",
                                                    color = ModernBlue,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Icon(
                                                    imageVector = Icons.Default.ArrowDropDown,
                                                    contentDescription = null,
                                                    tint = ModernBlue,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }

                                        DropdownMenu(
                                            expanded = pdfMenuExpanded,
                                            onDismissRequest = { pdfMenuExpanded = false },
                                            modifier = Modifier
                                                .background(colors.cardElevated)
                                                .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                        ) {
                                            // ۱. چاپ مستقیم
                                            DropdownMenuItem(
                                                text = {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Print,
                                                            contentDescription = null,
                                                            tint = CyanAccent,
                                                            modifier = Modifier.size(17.dp)
                                                        )
                                                        Text(
                                                            text = "چاپ مستقیم",
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = colors.textPrimary
                                                        )
                                                    }
                                                },
                                                onClick = {
                                                    pdfMenuExpanded = false
                                                    historyExportController.launchFileExport(
                                                        key = "inv_history_print_${record.invoice.id}",
                                                        label = "در حال آماده‌سازی چاپ فاکتور...",
                                                        producer = { isCancelled ->
                                                            PdfExportHelper.buildSalesInvoicePdfFileAsync(context, record.invoice, isCancelled)
                                                        },
                                                        onReady = { pdfFile ->
                                                            PdfExportHelper.printSalesInvoicePdfFile(context, record.invoice, pdfFile)
                                                        },
                                                        onError = {
                                                            com.example.data.util.showExportToast(context, "خطا در تولید فایل فاکتور", longDuration = true)
                                                        }
                                                    )
                                                }
                                            )

                                            // ۲. ارسال و اشتراک‌گذاری PDF
                                            DropdownMenuItem(
                                                text = {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Share,
                                                            contentDescription = null,
                                                            tint = GoldPrimary,
                                                            modifier = Modifier.size(17.dp)
                                                        )
                                                        Text(
                                                            text = "ارسال PDF",
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = colors.textPrimary
                                                        )
                                                    }
                                                },
                                                onClick = {
                                                    pdfMenuExpanded = false
                                                    historyExportController.launchFileExport(
                                                        key = "inv_history_menu_share_${record.invoice.id}",
                                                        label = "در حال تولید PDF فاکتور...",
                                                        producer = { isCancelled ->
                                                            PdfExportHelper.buildSalesInvoicePdfFileAsync(context, record.invoice, isCancelled)
                                                        },
                                                        onReady = { pdfFile ->
                                                            PdfExportHelper.shareSalesInvoicePdfFile(context, record.invoice, pdfFile)
                                                        },
                                                        onError = {
                                                            com.example.data.util.showExportToast(context, "خطا در تولید فایل فاکتور", longDuration = true)
                                                        }
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // دکمه بستن در پایین
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.cardBackground),
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Text("بستن", color = colors.textPrimary, fontSize = 13.sp)
                }
            }
        }
    }
}

