package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AlarmOff
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.ui.graphics.Brush
import com.example.data.preferences.SellerBankAccount
import com.example.data.preferences.SellerProfilePreferences
import com.example.data.model.InvoiceInstallment
import com.example.data.model.SalesDepositPaymentEntry
import com.example.data.model.SalesPaymentEntryFormatter
import com.example.data.model.SalesPosPaymentEntry
import com.example.ui.components.MultiDepositPaymentRows
import com.example.ui.components.MultiPosPaymentRows
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import com.example.data.model.SalesDetailedReportSummary
import com.example.data.util.InvoiceCardUiModel
import com.example.data.util.SalesReportDialogSnapshot
import com.example.data.util.SellerInvoicesListProcessor
import com.example.data.util.SellerInvoicesListSnapshot
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File
import androidx.compose.ui.platform.testTag
import com.example.data.db.CustomerEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.ui.components.PdfExportHelper
import com.example.ui.components.PersianFormatters
import com.example.ui.components.UnifiedBackupRestoreModalDialog
import com.example.ui.components.GoldBalanceAndProfitModalDialog
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.TableChart
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.DropdownMenu
import java.util.Locale
import com.example.ui.theme.GoldLight
import com.example.ui.theme.glassBorderBrush
import com.example.data.model.RefundReceipt
import com.example.ui.components.InvoiceReturnAndRefundDialog
import com.example.ui.components.RefundReceiptViewDialog
import com.example.ui.components.ReturnDispositionScenario
import androidx.compose.material.icons.filled.CancelPresentation
import androidx.compose.material.icons.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.AccessTime
import com.example.ui.components.BarcodeScannerModal
import java.text.SimpleDateFormat
import java.util.Date
import com.example.ui.viewmodel.GoldCalculatorViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SellerInvoicesBottomSheet(
    viewModel: GoldCalculatorViewModel,
    systemBottomInset: Dp = 0.dp,
    onDismiss: () -> Unit
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val effectiveBottomInset = if (systemBottomInset > 0.dp) systemBottomInset else if (navBottom > 0.dp) navBottom else 60.dp
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val tabCounts by viewModel.invoiceTabCountsFlow.collectAsStateWithLifecycle(initialValue = com.example.data.db.InvoiceTabCounts())
    val invoiceDbInvalidationTick by viewModel.salesInvoicesInvalidationFlow.collectAsStateWithLifecycle(initialValue = 0L)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val live18kMarketPrice = remember(uiState.marketItems, uiState.goldPriceInput, uiState.goldType) {
        com.example.data.util.CustomerCreditCalculator.resolveToday18kPrice(
            marketItems = uiState.marketItems,
            calculatorGoldPriceInput = uiState.goldPriceInput,
            isCalculatorCoinMode = uiState.goldType == GoldType.COIN
        )
    }
    var searchQuery by remember { mutableStateOf("") }
    var showBarcodeScannerModal by remember { mutableStateOf(false) }
    var selectedFilterTab by remember { mutableStateOf(0) } // 0: همه, 1: تسویه نشده, 2: تسویه شده, 3: باطل و مرجوعی
    var selectedTypeFilter by remember { mutableStateOf("ALL") } // "ALL", "SELL", "BUY"
    var invoiceToDelete by remember { mutableStateOf<SalesInvoiceEntity?>(null) }
    var invoiceToSettle by remember { mutableStateOf<SalesInvoiceEntity?>(null) }
    var invoiceForDetails by remember { mutableStateOf<SalesInvoiceEntity?>(null) }
    var invoiceForPayment by remember { mutableStateOf<SalesInvoiceEntity?>(null) }
    var invoiceForDueDate by remember { mutableStateOf<SalesInvoiceEntity?>(null) }
    var installmentToPay by remember { mutableStateOf<Pair<SalesInvoiceEntity, InvoiceInstallment>?>(null) }
    var installmentForDateEdit by remember { mutableStateOf<Pair<SalesInvoiceEntity, InvoiceInstallment>?>(null) }
    var voidInvoiceTarget by remember { mutableStateOf<SalesInvoiceEntity?>(null) }
    var viewRefundReceiptTarget by remember { mutableStateOf<RefundReceipt?>(null) }
    var showSalesReportDialog by remember { mutableStateOf(false) }
    var showBackupRestoreDialog by remember { mutableStateOf(false) }
    var showGoldBalanceDialog by remember { mutableStateOf(false) }

    var immediateBarcodeQuery by remember { mutableStateOf<String?>(null) }
    var effectiveSearchQuery by remember { mutableStateOf("") }

    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank() || searchQuery == immediateBarcodeQuery) {
            effectiveSearchQuery = searchQuery
            if (searchQuery == immediateBarcodeQuery) {
                immediateBarcodeQuery = null
            }
        } else {
            delay(220L)
            effectiveSearchQuery = searchQuery
        }
    }

    val todayStartMs = PersianFormatters.getStartOfDayMillis(0)
    val paginationScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val paginationController = remember(viewModel, paginationScope) {
        com.example.data.db.SellerInvoicesPaginationController(
            scope = paginationScope,
            pageSize = com.example.data.db.InvoicePaginationRepository.DEFAULT_PAGE_SIZE,
            pageLoader = { tab, typeFilter, query, cursorTs, cursorId, size ->
                viewModel.loadSalesInvoicesPage(
                    selectedFilterTab = tab,
                    selectedTypeFilter = typeFilter,
                    searchQuery = query,
                    cursorTimestamp = cursorTs,
                    cursorId = cursorId,
                    pageSize = size
                )
            }
        )
    }
    DisposableEffect(paginationController) {
        onDispose { paginationController.cancelAll() }
    }
    val paginationState by paginationController.state.collectAsStateWithLifecycle()
    val invoiceExportController = com.example.data.util.rememberDocumentExportController()

    // هماهنگی یکپارچه Refresh هنگام تغییر فیلتر، جستجو یا هر تغییر دیتابیس (با نسل یکنواخت افزایشی و بدون Race Condition)
    LaunchedEffect(paginationController, effectiveSearchQuery, selectedFilterTab, selectedTypeFilter, todayStartMs, invoiceDbInvalidationTick) {
        val visibleEnd = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        paginationController.requestRefresh(
            selectedFilterTab = selectedFilterTab,
            selectedTypeFilter = selectedTypeFilter,
            searchQuery = effectiveSearchQuery,
            visibleEndIndex = visibleEnd
        )
    }

    var lastScrolledFilterKey by remember { mutableStateOf("") }
    LaunchedEffect(paginationState.activeFilterKey, paginationState.isRefreshing) {
        if (!paginationState.isRefreshing &&
            paginationState.activeFilterKey.isNotEmpty() &&
            paginationState.activeFilterKey != lastScrolledFilterKey
        ) {
            val isFirstInit = lastScrolledFilterKey.isEmpty()
            lastScrolledFilterKey = paginationState.activeFilterKey
            if (!isFirstInit) {
                listState.scrollToItem(0)
            }
        }
    }

    val totalInvoicesCount = tabCounts.totalCount
    val sellInvoicesCount = tabCounts.sellCount
    val buyInvoicesCount = tabCounts.buyCount
    val unsettledCount = tabCounts.unsettledCount
    val voidedCount = tabCounts.voidedCount
    val filteredInvoiceCards = paginationState.items
    val showBlockingInvoiceLoading = paginationState.showBlockingLoading
    val isLoadingMoreInvoices = paginationState.isLoadingMore

    // بارگذاری خودکار صفحه بعدی هنگام نزدیک شدن به انتهای لیست بدون قرار دادن isLoadingMore در کلیدهای LaunchedEffect
    LaunchedEffect(listState, paginationController) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val s = paginationState
            totalItems > 0 &&
                lastVisible >= totalItems - 8 &&
                s.hasMore &&
                !s.isRefreshing &&
                !s.isLoadingMore &&
                !s.isRefreshError &&
                !s.autoLoadMorePaused &&
                s.lastCursorId > 0L
        }.collect { shouldLoadMore ->
            if (shouldLoadMore) {
                paginationController.requestLoadMore()
            }
        }
    }
    var isTopControlsExpanded by remember { mutableStateOf(true) }
    var accumulatedScrollDy by remember { mutableStateOf(0f) }

    LaunchedEffect(selectedFilterTab, selectedTypeFilter, filteredInvoiceCards.size) {
        if (filteredInvoiceCards.size <= 2) {
            isTopControlsExpanded = true
            accumulatedScrollDy = 0f
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 }
            .collect { isAtTop ->
                if (isAtTop && !isTopControlsExpanded) {
                    isTopControlsExpanded = true
                    accumulatedScrollDy = 0f
                }
            }
    }

    val collapsibleScrollConnection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy < 0f && listState.canScrollForward) {
                    accumulatedScrollDy = if (accumulatedScrollDy > 0f) dy else accumulatedScrollDy + dy
                    if (accumulatedScrollDy < -36f && isTopControlsExpanded) {
                        isTopControlsExpanded = false
                        accumulatedScrollDy = 0f
                    }
                } else if (dy > 0f) {
                    accumulatedScrollDy = if (accumulatedScrollDy < 0f) dy else accumulatedScrollDy + dy
                    if (accumulatedScrollDy > 24f && !isTopControlsExpanded) {
                        isTopControlsExpanded = true
                        accumulatedScrollDy = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler { onDismiss() }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onDismiss() }
                    .statusBarsPadding()
                    .padding(bottom = effectiveBottomInset),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.92f)
                        .border(
                            width = if (colors.isGlass) 1.2.dp else 1.dp,
                            brush = if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder),
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* absorb clicks */ },
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = colors.cardElevated,
                    tonalElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding()
                            .padding(bottom = 8.dp)
                    ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.cardBackground)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "بستن",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // دکمه پشتیبان‌گیری و بازیابی (فاکتورها و مشتریان یکجا)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (colors.isDark) CyanAccent.copy(alpha = 0.22f) else Color(0xFF0284C7).copy(alpha = 0.18f))
                            .border(1.2.dp, CyanAccent.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                            .clickable { showBackupRestoreDialog = true }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SettingsBackupRestore,
                            contentDescription = "پشتیبان‌گیری",
                            tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "پشتیبان‌گیری",
                            color = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    // دکمه سریع خروجی Excel حذف شد (تکراری است و داخل گزارش وجود دارد)

                    // دکمه گزارش فروش (PDF و آمار)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFF059669).copy(alpha = 0.35f),
                                        Color(0xFF0284C7).copy(alpha = 0.35f)
                                    )
                                )
                            )
                            .border(
                                1.2.dp,
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFF059669).copy(alpha = 0.85f),
                                        Color(0xFF0284C7).copy(alpha = 0.85f)
                                    )
                                ),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { showSalesReportDialog = true }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Assessment,
                            contentDescription = null,
                            tint = if (colors.isDark) Color(0xFF34D399) else Color(0xFF047857),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "گزارش",
                            color = if (colors.isDark) Color(0xFF34D399) else Color(0xFF047857),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "فاکتورهای فروش و خرید",
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(GoldPrimary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

            // بخش‌های بالای کادر جستجو: با اسکرول به پایین جمع می‌شوند و با اسکرول به بالا دوباره ظاهر می‌شوند
            AnimatedVisibility(
                visible = isTopControlsExpanded,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Filter Tabs: همه / تسویه نشده (اقساطی) / تسویه شده / باطل و مرجوعی
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InvoiceFilterTab(
                            title = "همه (${PersianFormatters.toPersianDigits(totalInvoicesCount.toString())})",
                            isSelected = selectedFilterTab == 0,
                            onClick = { selectedFilterTab = 0 },
                            modifier = Modifier.weight(1f).testTag("seller_invoices_tab_all")
                        )
                        InvoiceFilterTab(
                            title = "تسویه نشده",
                            badgeCount = unsettledCount,
                            isWarning = unsettledCount > 0,
                            isSelected = selectedFilterTab == 1,
                            onClick = { selectedFilterTab = 1 },
                            modifier = Modifier.weight(1.1f).testTag("seller_invoices_tab_unsettled")
                        )
                        InvoiceFilterTab(
                            title = "تسویه شده",
                            isSelected = selectedFilterTab == 2,
                            onClick = { selectedFilterTab = 2 },
                            modifier = Modifier.weight(1f).testTag("seller_invoices_tab_settled")
                        )
                        InvoiceFilterTab(
                            title = "ابطال و مرجوعی",
                            badgeCount = voidedCount,
                            isWarning = false,
                            isSelected = selectedFilterTab == 3,
                            onClick = { selectedFilterTab = 3 },
                            modifier = Modifier.weight(1.25f).testTag("seller_invoices_tab_voided")
                        )
                    }

                    // تفکیک نوع فاکتور: همه / فروش طلا / خرید طلا از مشتری
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InvoiceFilterTab(
                            title = "همه انواع (${PersianFormatters.toPersianDigits(totalInvoicesCount.toString())})",
                            isSelected = selectedTypeFilter == "ALL",
                            onClick = { selectedTypeFilter = "ALL" },
                            modifier = Modifier.weight(1f)
                        )
                        InvoiceFilterTab(
                            title = "فروش طلا (${PersianFormatters.toPersianDigits(sellInvoicesCount.toString())})",
                            isSelected = selectedTypeFilter == "SELL",
                            onClick = { selectedTypeFilter = "SELL" },
                            modifier = Modifier.weight(1.1f)
                        )
                        InvoiceFilterTab(
                            title = "خرید طلا (${PersianFormatters.toPersianDigits(buyInvoicesCount.toString())})",
                            isSelected = selectedTypeFilter == "BUY",
                            onClick = { selectedTypeFilter = "BUY" },
                            modifier = Modifier.weight(1.1f)
                        )
                    }

                    // بنر شیک و سریع ترازنامه وزنی طلا و سود و زیان (Gold Balance & Profit)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        GoldPrimary.copy(alpha = 0.16f),
                                        Color(0xFF10B981).copy(alpha = 0.14f)
                                    )
                                )
                            )
                            .border(
                                1.dp,
                                Brush.horizontalGradient(
                                    listOf(
                                        GoldPrimary.copy(alpha = 0.5f),
                                        Color(0xFF10B981).copy(alpha = 0.5f)
                                    )
                                ),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { showGoldBalanceDialog = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                    .background(GoldPrimary.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Scale,
                                    contentDescription = null,
                                    tint = GoldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(horizontalAlignment = Alignment.Start) {
                                Text(
                                    text = "ترازنامه وزنی طلا و سود و زیان",
                                    color = colors.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "تراز وزنی ۱۸ و ۱۷ عیار، سود خالص، اجرت و وصول مطالبات",
                                    color = colors.textSecondary,
                                    fontSize = 10.sp
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "مشاهده جزئیات",
                                color = GoldPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.Default.TrendingUp,
                                contentDescription = null,
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Search Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "جستجوی نام، شماره مشتری یا فاکتور...",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "پاک کردن",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showBarcodeScannerModal = true },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCodeScanner,
                                    contentDescription = "اسکن بارکد فاکتور",
                                    tint = GoldPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = colors.cardBackground,
                        unfocusedContainerColor = colors.cardBackground,
                        focusedIndicatorColor = GoldPrimary,
                        unfocusedIndicatorColor = colors.cardBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("seller_invoices_search_input")
                )
            }

            // Reminder Banner for Unsettled Tab
            if (selectedFilterTab == 1 && unsettledCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF59E0B).copy(alpha = 0.12f))
                        .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "سیستم هوشمند آلارم ۱ روز قبل و در روز موعد سررسید اعلان ارسال می‌کند.",
                        color = colors.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Invoices List
            if (showBlockingInvoiceLoading && filteredInvoiceCards.isEmpty() && totalInvoicesCount > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = GoldPrimary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(30.dp)
                    )
                }
            } else if (filteredInvoiceCards.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp, horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = colors.textSecondary.copy(alpha = 0.5f),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = if (paginationState.lastErrorMessage != null) "خطا در بارگذاری فهرست فاکتورها"
                            else if (searchQuery.isNotBlank()) "فاکتوری با این مشخصات یافت نشد"
                            else if (selectedFilterTab == 1) "تمامی فاکتورها تسویه شده‌اند و بدهی معوق وجود ندارد."
                            else "هنوز فاکتور فروشی ثبت نکرده‌اید",
                            color = colors.textSecondary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                        if (paginationState.lastErrorMessage != null) {
                            TextButton(
                                onClick = { paginationController.retry() },
                                modifier = Modifier.testTag("seller_invoices_retry_refresh")
                            ) {
                                Text(
                                    text = "تلاش مجدد",
                                    color = GoldPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            } else {
                if (paginationState.isRefreshError && paginationState.lastErrorMessage != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "خطا در تازه‌سازی فهرست فاکتورها",
                            color = colors.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        TextButton(
                            onClick = { paginationController.retry() },
                            modifier = Modifier.testTag("seller_invoices_retry_refresh_banner")
                        ) {
                            Text(
                                text = "تلاش مجدد",
                                color = GoldPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                if (invoiceExportController.isExporting) {
                    com.example.data.util.DocumentExportProgressBanner(
                        controller = invoiceExportController,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("seller_invoices_list")
                        .nestedScroll(collapsibleScrollConnection)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp)
                ) {
                    items(filteredInvoiceCards, key = { it.invoice.id }) { cardUiModel ->
                        val invoice = cardUiModel.invoice
                        Box(modifier = Modifier.testTag("seller_invoice_card_${invoice.id}")) {
                        InvoiceCardItem(
                            cardUiModel = cardUiModel,
                            onViewDetails = { invoiceForDetails = invoice },
                            onAddPayment = { invoiceForPayment = invoice },
                            onExportPdf = {
                                invoiceExportController.launchFileExport(
                                    key = "seller_invoice_share_${invoice.id}",
                                    label = "در حال تولید PDF فاکتور...",
                                    producer = { isCancelled ->
                                        PdfExportHelper.buildSalesInvoicePdfFileAsync(context, invoice, isCancelled)
                                    },
                                    onReady = { pdfFile ->
                                        PdfExportHelper.shareSalesInvoicePdfFile(context, invoice, pdfFile)
                                    },
                                    onError = {
                                        com.example.data.util.showExportToast(context, "خطا در تولید فایل فاکتور", longDuration = true)
                                    }
                                )
                            },
                            onPrintPdf = {
                                invoiceExportController.launchFileExport(
                                    key = "seller_invoice_print_${invoice.id}",
                                    label = "در حال آماده‌سازی چاپ فاکتور...",
                                    producer = { isCancelled ->
                                        PdfExportHelper.buildSalesInvoicePdfFileAsync(context, invoice, isCancelled)
                                    },
                                    onReady = { pdfFile ->
                                        PdfExportHelper.printSalesInvoicePdfFile(context, invoice, pdfFile)
                                    },
                                    onError = {
                                        com.example.data.util.showExportToast(context, "خطا در تولید فایل فاکتور", longDuration = true)
                                    }
                                )
                            },
                            onMarkSettled = { invoiceToSettle = invoice },
                            onToggleReminder = { viewModel.toggleSalesInvoiceReminder(invoice) },
                            onCallCustomer = {
                                if (invoice.customerPhone.isNotBlank()) {
                                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${invoice.customerPhone}"))
                                    context.startActivity(intent)
                                }
                            },
                            onSmsCustomer = {
                                if (invoice.customerPhone.isNotBlank()) {
                                    val remainingFormatted = "${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(invoice.remainingAmount))} تومان"
                                    val text = "مشتری گرامی ${invoice.customerName}، یادآور سررسید اقساط فاکتور طلا شماره ${PersianFormatters.toPersianDigits(invoice.invoiceNumber)}. مانده بدهی: $remainingFormatted"
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("sms:${invoice.customerPhone}")).apply {
                                        putExtra("sms_body", text)
                                    }
                                    context.startActivity(intent)
                                }
                            },
                            onDelete = { invoiceToDelete = invoice },
                            onVoidAndReturn = { voidInvoiceTarget = invoice },
                            onViewRefundReceipt = {
                                val r = RefundReceipt.fromJson(invoice.refundReceiptJson)
                                if (r != null) {
                                    viewRefundReceiptTarget = r
                                }
                            }
                        )
                        }
                    }
                    if (isLoadingMoreInvoices) {
                        item(key = "loading_more_invoices") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("seller_invoices_loading_more")
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = GoldPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    } else if (!paginationState.isRefreshError && paginationState.autoLoadMorePaused && paginationState.lastErrorMessage != null && paginationState.hasMore) {
                        item(key = "retry_load_more_invoices") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                TextButton(
                                    onClick = { paginationController.retry() },
                                    modifier = Modifier.testTag("seller_invoices_retry_load_more")
                                ) {
                                    Text(
                                        text = "خطا در بارگذاری ادامه لیست • تلاش مجدد",
                                        color = GoldPrimary,
                                        fontSize = 12.sp,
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
}
}
}

    // Invoice Details Dialog
    if (invoiceForDetails != null) {
        val currentDetailsInv = invoiceForDetails!!
        val canMutatePayments = !currentDetailsInv.isVoided
        InvoiceDetailsDialog(
            invoice = currentDetailsInv,
            onDismiss = { invoiceForDetails = null },
            onSharePdf = {
                invoiceExportController.launchFileExport(
                    key = "seller_invoice_details_share_${currentDetailsInv.id}",
                    label = "در حال تولید PDF فاکتور...",
                    producer = { isCancelled ->
                        PdfExportHelper.buildSalesInvoicePdfFileAsync(context, currentDetailsInv, isCancelled)
                    },
                    onReady = { pdfFile ->
                        PdfExportHelper.shareSalesInvoicePdfFile(context, currentDetailsInv, pdfFile)
                    },
                    onError = {
                        com.example.data.util.showExportToast(context, "خطا در تولید فایل فاکتور", longDuration = true)
                    }
                )
            },
            onPrintPdf = {
                invoiceExportController.launchFileExport(
                    key = "seller_invoice_details_print_${currentDetailsInv.id}",
                    label = "در حال آماده‌سازی چاپ فاکتور...",
                    producer = { isCancelled ->
                        PdfExportHelper.buildSalesInvoicePdfFileAsync(context, currentDetailsInv, isCancelled)
                    },
                    onReady = { pdfFile ->
                        PdfExportHelper.printSalesInvoicePdfFile(context, currentDetailsInv, pdfFile)
                    },
                    onError = {
                        com.example.data.util.showExportToast(context, "خطا در تولید فایل فاکتور", longDuration = true)
                    }
                )
            },
            onAddPayment = if (canMutatePayments) {
                {
                    val inv = currentDetailsInv
                    invoiceForDetails = null
                    invoiceForPayment = inv
                }
            } else null,
            onMarkSettled = if (canMutatePayments) {
                {
                    val inv = currentDetailsInv
                    invoiceForDetails = null
                    invoiceToSettle = inv
                }
            } else null,
            onPaySingleInstallment = if (canMutatePayments) {
                { inst ->
                    installmentToPay = Pair(currentDetailsInv, inst)
                }
            } else null,
            onEditInstallmentDate = if (canMutatePayments) {
                { inst ->
                    installmentForDateEdit = Pair(currentDetailsInv, inst)
                }
            } else null
        )
    }

    // Edit Installment Due Date Dialog
    if (installmentForDateEdit != null) {
        val (targetInvoice, targetInstallment) = installmentForDateEdit!!
        EditInstallmentDueDateDialog(
            installmentNumber = targetInstallment.installmentNumber,
            currentDueDateShamsi = targetInstallment.dueDateShamsi,
            customerName = targetInvoice.customerName,
            onDismiss = { installmentForDateEdit = null },
            onConfirmDueDate = { newDateShamsi, newTimestamp ->
                val list = InvoiceInstallment.listFromJson(targetInvoice.installmentsJson).toMutableList()
                val idx = list.indexOfFirst { it.id == targetInstallment.id }
                if (idx != -1) {
                    list[idx] = list[idx].copy(dueDateShamsi = newDateShamsi, dueTimestamp = newTimestamp)
                    val updatedJson = InvoiceInstallment.listToJson(list)
                    val nextUnpaid = list.firstOrNull { !it.isPaid }
                    val updated = targetInvoice.copy(
                        installmentsJson = updatedJson,
                        dueDateShamsi = nextUnpaid?.dueDateShamsi ?: targetInvoice.dueDateShamsi,
                        dueTimestamp = nextUnpaid?.dueTimestamp ?: targetInvoice.dueTimestamp
                    )
                    viewModel.updateInvoiceInstallments(targetInvoice, list)
                    invoiceForDetails = updated
                }
                installmentForDateEdit = null
            }
        )
    }

    // Pay Single Installment Dialog
    if (installmentToPay != null) {
        val (targetInvoice, targetInstallment) = installmentToPay!!
        PayInstallmentDialog(
            invoice = targetInvoice,
            installment = targetInstallment,
            onDismiss = { installmentToPay = null },
            onConfirmPay = { paymentMethod, bankAccountInfo ->
                viewModel.payInvoiceInstallment(
                    invoice = targetInvoice,
                    installmentId = targetInstallment.id,
                    paymentMethod = paymentMethod,
                    bankAccountInfo = bankAccountInfo
                )
                installmentToPay = null
                invoiceForDetails = null
            }
        )
    }

    // Add Payment Dialog
    if (invoiceForPayment != null) {
        AddPaymentDialog(
            invoice = invoiceForPayment!!,
            onDismiss = { invoiceForPayment = null },
            onConfirmPayment = { addedAmount, paymentMethod, bankAccountInfo ->
                viewModel.addPaymentToSalesInvoice(
                    invoice = invoiceForPayment!!,
                    addedAmount = addedAmount,
                    paymentMethod = paymentMethod,
                    bankAccountInfo = bankAccountInfo
                )
                invoiceForPayment = null
            }
        )
    }

    // Edit Due Date Dialog
    if (invoiceForDueDate != null) {
        EditDueDateDialog(
            invoice = invoiceForDueDate!!,
            onDismiss = { invoiceForDueDate = null },
            onConfirmDueDate = { newDateShamsi, newTimestamp ->
                viewModel.updateSalesInvoiceDueDate(invoiceForDueDate!!, newDateShamsi, newTimestamp)
                invoiceForDueDate = null
            }
        )
    }

    // Settle Full Invoice Dialog (with checkbox-toggled single or combined payments)
    if (invoiceToSettle != null) {
        val inv = invoiceToSettle!!
        com.example.ui.components.SettleInvoiceCombinedDialog(
            invoice = inv,
            onDismiss = { invoiceToSettle = null },
            onConfirmSettle = { paymentMethod, bankAccountInfo, detailNote ->
                viewModel.markSalesInvoiceAsSettled(
                    invoice = inv,
                    paymentMethod = paymentMethod,
                    bankAccountInfo = bankAccountInfo,
                    settlementDetailNote = detailNote
                )
                invoiceToSettle = null
                invoiceForDetails = null
            }
        )
    }

    // Delete Confirmation Dialog
    if (invoiceToDelete != null) {
        val inv = invoiceToDelete!!
        val allCustomerCreditsForDelete by viewModel.customerCreditsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        val invInstallments = remember(inv.installmentsJson) { InvoiceInstallment.listFromJson(inv.installmentsJson) }
        val hasUnsettledInstallments = !inv.isSettled && !inv.isVoided &&
            (inv.paymentMethod == "INSTALLMENT" || invInstallments.any { !it.isPaid } || inv.remainingAmount > 0L)
        val isActiveSellInvoice = !inv.invoiceType.equals("BUY", ignoreCase = true) && !inv.isVoided
        val voidDeleteBlockReason = if (!isActiveSellInvoice && !inv.invoiceType.equals("BUY", ignoreCase = true)) {
            com.example.data.util.InvoicePaymentLogic.getVoidedInvoiceDeleteBlockReason(inv, allCustomerCreditsForDelete)
        } else null
        if (hasUnsettledInstallments) {
            AlertDialog(
                onDismissRequest = { invoiceToDelete = null },
                title = {
                    Text("امکان حذف فاکتور اقساطی وجود ندارد", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                },
                text = {
                    Text(
                        "فاکتور اقساطی شماره «${PersianFormatters.toPersianDigits(inv.invoiceNumber)}» دارای اقساط تعیین‌تکلیف‌نشده است. تا زمان تسویه کامل اقساط یا ابطال فاکتور، امکان حذف آن غیرفعال است.",
                        color = colors.textSecondary,
                        fontSize = 13.5.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { invoiceToDelete = null },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                    ) {
                        Text("متوجه شدم", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                },
                containerColor = colors.cardElevated,
                shape = RoundedCornerShape(16.dp)
            )
        } else if (isActiveSellInvoice) {
            AlertDialog(
                onDismissRequest = { invoiceToDelete = null },
                title = {
                    Text("امکان حذف مستقیم وجود ندارد", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                },
                text = {
                    Text(
                        "حذف مستقیم فاکتور فروش فعال شماره «${inv.invoiceNumber}» مجاز نیست؛ زیرا موجودی انبار و سوابق مشتری بر اساس آن ثبت شده است. لطفاً ابتدا فاکتور را از طریق «ابطال و مرجوعی فاکتور» ابطال کنید.",
                        color = colors.textSecondary,
                        fontSize = 13.5.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            invoiceToDelete = null
                            voidInvoiceTarget = inv
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                    ) {
                        Text("ابطال و مرجوعی فاکتور", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { invoiceToDelete = null }) {
                        Text("بستن", color = colors.textSecondary)
                    }
                },
                containerColor = colors.cardElevated,
                shape = RoundedCornerShape(16.dp)
            )
        } else if (voidDeleteBlockReason != null) {
            AlertDialog(
                onDismissRequest = { invoiceToDelete = null },
                title = {
                    Text("امکان حذف این فاکتور وجود ندارد", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                },
                text = {
                    Text(
                        text = voidDeleteBlockReason,
                        color = colors.textSecondary,
                        fontSize = 13.5.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { invoiceToDelete = null },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                    ) {
                        Text("متوجه شدم", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                },
                containerColor = colors.cardElevated,
                shape = RoundedCornerShape(16.dp)
            )
        } else {
            val isBuyInv = inv.invoiceType.equals("BUY", ignoreCase = true)
            AlertDialog(
                onDismissRequest = { invoiceToDelete = null },
                title = {
                    Text(
                        text = if (isBuyInv) "حذف فاکتور خرید" else "حذف فاکتور باطل‌شده",
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                },
                text = {
                    Text(
                        "آیا از حذف فاکتور شماره «${inv.invoiceNumber}» به نام «${inv.customerName}» اطمینان دارید؟",
                        color = colors.textSecondary,
                        fontSize = 13.5.sp
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteSalesInvoice(inv)
                            invoiceToDelete = null
                        }
                    ) {
                        Text("حذف فاکتور", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { invoiceToDelete = null }) {
                        Text("انصراف", color = colors.textSecondary)
                    }
                },
                containerColor = colors.cardElevated,
                shape = RoundedCornerShape(16.dp)
            )
        }
    }

    // Sales Report Modal Dialog (محاسبه روی کل فاکتورهای دیتابیس، نه صرفاً صفحه جاری)
    if (showSalesReportDialog) {
        val reportAllInvoices by viewModel.salesInvoicesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        val reportAllCredits by viewModel.customerCreditsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        SalesReportModalDialog(
            allInvoices = reportAllInvoices,
            allCustomerCredits = reportAllCredits,
            systemBottomInset = effectiveBottomInset,
            onDismiss = { showSalesReportDialog = false }
        )
    }

    // Unified Backup & Restore Dialog (بدون بارگذاری ۵۰٬۰۰۰ فاکتور در RAM هنگام باز کردن دیالوگ)
    if (showBackupRestoreDialog) {
        val backupAllCustomers by viewModel.customersFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        UnifiedBackupRestoreModalDialog(
            viewModel = viewModel,
            allInvoices = emptyList(),
            allCustomers = backupAllCustomers,
            invoiceCountOverride = totalInvoicesCount,
            onDismiss = { showBackupRestoreDialog = false }
        )
    }

    // Gold Balance & Profit Modal Dialog (ترازنامه وزنی طلا و سود و زیان دقیق روی کل رکوردهای دیتابیس)
    if (showGoldBalanceDialog) {
        val balanceAllInvoices by viewModel.salesInvoicesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        val balanceAllMeltBatches by viewModel.meltBatchesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        val balanceAllInventory by viewModel.inventoryFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        val balanceAllCredits by viewModel.customerCreditsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        GoldBalanceAndProfitModalDialog(
            allInvoices = balanceAllInvoices,
            allMeltBatches = balanceAllMeltBatches,
            allInventory = balanceAllInventory,
            allCustomerCredits = balanceAllCredits,
            fallback18kMarketPrice = live18kMarketPrice,
            systemBottomInset = effectiveBottomInset,
            onDismiss = { showGoldBalanceDialog = false }
        )
    }

    // Invoice Return & Refund Dialog
    if (voidInvoiceTarget != null && !voidInvoiceTarget!!.invoiceType.equals("BUY", ignoreCase = true)) {
        val returnAllCustomers by viewModel.customersFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        InvoiceReturnAndRefundDialog(
            invoice = voidInvoiceTarget!!,
            allCustomers = returnAllCustomers,
            onDismiss = { voidInvoiceTarget = null },
            onSaveCustomerBankAccount = { acc ->
                val target = voidInvoiceTarget
                if (target != null) {
                    viewModel.saveCustomerBankAccount(
                        customerPhone = target.customerPhone,
                        customerName = target.customerName,
                        account = acc,
                        customerId = target.customerId
                    )
                }
            },
            onConfirm = { returnedItems, voidReason, scenario, refundReceipt, creditNotes ->
                val target = voidInvoiceTarget!!
                viewModel.voidAndReturnSalesInvoice(
                    invoice = target,
                    returnedItems = returnedItems,
                    voidReason = voidReason,
                    refundReceipt = refundReceipt,
                    scenario = scenario,
                    creditNotes = creditNotes,
                    onReplacementInvoiceCreated = { replacementInv ->
                        if (scenario != ReturnDispositionScenario.REFUND_MONEY || refundReceipt == null || refundReceipt.refundAmount <= 0L) {
                            invoiceForDetails = replacementInv
                        }
                    }
                )
                if (scenario == ReturnDispositionScenario.REFUND_MONEY && refundReceipt != null && refundReceipt.refundAmount > 0L) {
                    viewRefundReceiptTarget = refundReceipt
                }
                voidInvoiceTarget = null
            }
        )
    }

    // Refund Receipt Viewer Dialog
    if (viewRefundReceiptTarget != null) {
        RefundReceiptViewDialog(
            receipt = viewRefundReceiptTarget!!,
            onDismiss = { viewRefundReceiptTarget = null }
        )
    }

    // Barcode Scanner Modal for searching invoice by barcode
    if (showBarcodeScannerModal) {
        BarcodeScannerModal(
            title = "اسکن بارکد فاکتور یا قطعه طلا",
            subtitle = "بارکد شماره فاکتور یا بارکد قطعه را در کادر دوربین قرار دهید",
            onBarcodeScanned = { scannedCode ->
                val trimmed = scannedCode.trim()
                immediateBarcodeQuery = trimmed
                searchQuery = trimmed
                showBarcodeScannerModal = false
            },
            onDismiss = { showBarcodeScannerModal = false }
        )
    }
}

@Composable
private fun SalesReportModalDialog(
    allInvoices: List<SalesInvoiceEntity>,
    allCustomerCredits: List<com.example.data.db.CustomerCreditEntity> = emptyList(),
    systemBottomInset: Dp = 0.dp,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    var selectedTimeframe by remember { mutableStateOf(0) } // 0: همه, 1: امروز, 2: ۷ روز اخیر, 3: ۳۰ روز اخیر, 4: اقساطی تسویه نشده
    var includeWageInProfit by remember { mutableStateOf(true) } // تیک محاسبه درآمد اجرت ساخت در سود خالص

    val startOfTodayMs = PersianFormatters.getStartOfDayMillis(0)
    val startOf7DaysMs = PersianFormatters.getStartOfDayMillis(6)
    val startOf30DaysMs = PersianFormatters.getStartOfDayMillis(29)

    val periodTitle = when (selectedTimeframe) {
        1 -> "گزارش فروش امروز"
        2 -> "گزارش فروش ۷ روز اخیر"
        3 -> "گزارش فروش ۳۰ روز اخیر"
        4 -> "گزارش فاکتورهای اقساطی تسویه نشده"
        else -> "گزارش جامع کل فاکتورهای فروش"
    }

    var reportSnapshot by remember { mutableStateOf<SalesReportDialogSnapshot?>(null) }
    var isComputingReport by remember { mutableStateOf(true) }

    // محاسبه گزارش فروش خارج از Main Thread با لغو خودکار نتایج قدیمی (Stale) هنگام تغییر سریع فیلترها (PERF-05)
    LaunchedEffect(allInvoices, allCustomerCredits, selectedTimeframe, startOfTodayMs, includeWageInProfit) {
        isComputingReport = true
        reportSnapshot = SellerInvoicesListProcessor.computeSalesReportSnapshotAsync(
            allInvoices = allInvoices,
            allCustomerCredits = allCustomerCredits,
            selectedTimeframe = selectedTimeframe,
            startOfTodayMs = startOfTodayMs,
            startOf7DaysMs = startOf7DaysMs,
            startOf30DaysMs = startOf30DaysMs,
            includeWageInProfit = includeWageInProfit
        )
        isComputingReport = false
    }

    val filteredList = reportSnapshot?.filteredList ?: emptyList()
    val filteredDirectClosedCredits = reportSnapshot?.filteredDirectClosedCredits ?: emptyList()
    val summary = reportSnapshot?.summary
    val reportExportController = com.example.data.util.rememberDocumentExportController()
    val latestIsComputingReportState = rememberUpdatedState(isComputingReport)
    val latestReportSnapshotState = rememberUpdatedState(reportSnapshot)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = 36.dp,
                    start = 12.dp,
                    end = 12.dp,
                    bottom = if (systemBottomInset > 0.dp) (systemBottomInset + 12.dp) else 20.dp
                )
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(20.dp)),
                color = colors.cardElevated,
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Dialog Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(colors.cardBackground)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "گزارش و خروجی آمار فروش",
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(GoldPrimary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Assessment, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

                    // Scrollable content area
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Timeframe Filter Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val filterOptions = listOf("همه", "امروز", "۷ روز", "۳۰ روز", "اقساطی باز")
                            filterOptions.forEachIndexed { idx, label ->
                                val isSel = selectedTimeframe == idx
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSel) GoldPrimary else colors.cardBackground)
                                        .border(1.dp, if (isSel) GoldPrimary else colors.cardBorder, RoundedCornerShape(8.dp))
                                        .clickable { selectedTimeframe = idx }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = if (isSel) Color.Black else colors.textPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }

                        // Two Prominent Action Buttons: PDF & Excel Export
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Export PDF Button
                            Button(
                                onClick = {
                                    val capturedSnapshot = reportSnapshot ?: return@Button
                                    val activeInvoices = capturedSnapshot.filteredList.filter { it.invoiceType != "BUY" && !it.isVoided }
                                    if (activeInvoices.isEmpty()) {
                                        Toast.makeText(context, "هیچ فاکتور فروش فعالی برای ایجاد گزارش وجود ندارد", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    val capturedTitle = periodTitle
                                    val capturedIncludeWage = includeWageInProfit
                                    reportExportController.launchFileExport(
                                        key = "sales_report_pdf",
                                        label = "در حال تولید PDF گزارش فروش...",
                                        snapshotValidator = {
                                            !latestIsComputingReportState.value &&
                                                latestReportSnapshotState.value === capturedSnapshot
                                        },
                                        producer = { isCancelled ->
                                            PdfExportHelper.buildSalesReportPdfFileAsync(
                                                context = context,
                                                salesInvoices = capturedSnapshot.filteredList,
                                                reportTitle = capturedTitle,
                                                includeWageInProfit = capturedIncludeWage,
                                                directClosedCredits = capturedSnapshot.filteredDirectClosedCredits,
                                                isCancelled = isCancelled
                                            )
                                        },
                                        onReady = { pdfFile ->
                                            PdfExportHelper.shareSalesReportPdfFile(
                                                context = context,
                                                pdfFile = pdfFile,
                                                totalCount = capturedSnapshot.summary.totalCount,
                                                totalSales = capturedSnapshot.summary.totalSales.toDouble()
                                            )
                                        },
                                        onError = {
                                            Toast.makeText(context, "خطا در تولید گزارش فروش", Toast.LENGTH_LONG).show()
                                        },
                                        onStaleSnapshot = {
                                            Toast.makeText(context, "فیلتر گزارش تغییر کرد؛ لطفاً دوباره خروجی بگیرید", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                },
                                enabled = !isComputingReport && summary != null && !reportExportController.isExporting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFDC2626),
                                    contentColor = Color.White
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text("خروجی PDF", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            // Export Excel Button
                            Button(
                                onClick = {
                                    val capturedSnapshot = reportSnapshot ?: return@Button
                                    val activeInvoices = capturedSnapshot.filteredList.filter { it.invoiceType != "BUY" && !it.isVoided }
                                    if (activeInvoices.isEmpty()) {
                                        Toast.makeText(context, "هیچ فاکتور فروش فعالی برای خروجی اکسل وجود ندارد", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    val capturedTitle = periodTitle
                                    val capturedIncludeWage = includeWageInProfit
                                    reportExportController.launchFileExport(
                                        key = "sales_report_excel",
                                        label = "در حال تولید Excel گزارش فروش...",
                                        useIoDispatcher = true,
                                        snapshotValidator = {
                                            !latestIsComputingReportState.value &&
                                                latestReportSnapshotState.value === capturedSnapshot
                                        },
                                        producer = { isCancelled ->
                                            PdfExportHelper.buildSalesReportExcelFileAsync(
                                                context = context,
                                                salesInvoices = capturedSnapshot.filteredList,
                                                reportTitle = capturedTitle,
                                                includeWageInProfit = capturedIncludeWage,
                                                directClosedCredits = capturedSnapshot.filteredDirectClosedCredits,
                                                isCancelled = isCancelled
                                            )
                                        },
                                        onReady = { excelFile ->
                                            PdfExportHelper.shareSalesReportExcelFile(context, excelFile)
                                        },
                                        onError = {
                                            Toast.makeText(context, "خطا در ایجاد فایل اکسل", Toast.LENGTH_LONG).show()
                                        },
                                        onStaleSnapshot = {
                                            Toast.makeText(context, "فیلتر گزارش تغییر کرد؛ لطفاً دوباره خروجی بگیرید", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                },
                                enabled = !isComputingReport && summary != null && !reportExportController.isExporting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF107C41),
                                    contentColor = Color.White
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text("خروجی Excel", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (reportExportController.isExporting) {
                            com.example.data.util.DocumentExportProgressBanner(controller = reportExportController)
                        }

                        if (isComputingReport && summary != null) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = GoldPrimary,
                                trackColor = GoldPrimary.copy(alpha = 0.16f)
                            )
                        }

                        if (summary == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = GoldPrimary,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Text(
                                        text = "در حال محاسبه آمار و گزارش فروش...",
                                        color = colors.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        } else {

                        // کارت تعاملی تیک محاسبه درآمد اجرت ساخت در سود نهایی
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    1.dp,
                                    if (includeWageInProfit) EmeraldGlow.copy(alpha = 0.5f) else colors.cardBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { includeWageInProfit = !includeWageInProfit },
                            color = if (includeWageInProfit) Color(0xFF0D3E24).copy(alpha = 0.35f) else colors.cardBackground,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Checkbox(
                                        checked = includeWageInProfit,
                                        onCheckedChange = { includeWageInProfit = it },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = EmeraldGlow,
                                            uncheckedColor = colors.textSecondary,
                                            checkmarkColor = Color.Black
                                        )
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "محاسبه درآمد اجرت ساخت در سود نهایی",
                                            color = if (includeWageInProfit) EmeraldGlow else colors.textPrimary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (includeWageInProfit)
                                                "سود نهایی = سود فروشگاه + اجرت ساخت (+ متعلقات - تخفیف)"
                                            else
                                                "سود نهایی = فقط سود مصوب فروشگاه (+ متعلقات - تخفیف)",
                                            color = colors.textSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }

                        // کارت شاخص‌های مالی، فروش و سود
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.cardBackground)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = periodTitle,
                                    color = GoldPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${PersianFormatters.toPersianDigits(summary.totalCount.toString())} فاکتور ثبت شده",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }

                            HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.8.dp)

                            // Row 1: مجموع فروش و دریافتی
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ReportMetricBox(
                                    title = "مجموع کل فروش",
                                    value = "${PersianFormatters.formatCurrency(summary.totalSales)} تومان",
                                    icon = Icons.Default.MonetizationOn,
                                    tint = GoldPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                ReportMetricBox(
                                    title = "مجموع دریافتی",
                                    value = "${PersianFormatters.formatCurrency(summary.totalPaid)} تومان",
                                    icon = Icons.Default.CheckCircle,
                                    tint = EmeraldGlow,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Row 2: جمع سود فروشنده و جمع اجرت ساخت (تفکیک شده)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ReportMetricBox(
                                    title = "جمع سود فروشگاه",
                                    value = "${PersianFormatters.formatCurrency(summary.totalProfit)} تومان",
                                    icon = Icons.Default.TrendingUp,
                                    tint = GoldLight,
                                    modifier = Modifier.weight(1f)
                                )
                                ReportMetricBox(
                                    title = "جمع اجرت ساخت",
                                    value = "${PersianFormatters.formatCurrency(summary.totalWage)} تومان",
                                    icon = Icons.Default.ReceiptLong,
                                    tint = CyanAccent,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Row 3: مانده طلب و سود خالص نهایی
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ReportMetricBox(
                                    title = "مانده مطالبات اقساطی",
                                    value = "${PersianFormatters.formatCurrency(summary.totalDebt)} تومان",
                                    icon = Icons.Default.Warning,
                                    tint = if (summary.totalDebt > 0) Color(0xFFEF4444) else EmeraldGlow,
                                    modifier = Modifier.weight(1f)
                                )
                                ReportMetricBox(
                                    title = if (includeWageInProfit) "سود نهایی (+اجرت)" else "سود نهایی (فقط سود)",
                                    value = "${PersianFormatters.formatCurrency(summary.netOperatingProfit)} تومان",
                                    icon = Icons.Default.CheckCircle,
                                    tint = EmeraldGlow,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (summary.totalCreditApplied > 0.0 || summary.totalCreditSurplusRefunded > 0.0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ReportMetricBox(
                                        title = "دریافتی نقد/کارتخوان واقعی",
                                        value = "${PersianFormatters.formatCurrency(summary.totalCashCollected)} تومان",
                                        icon = Icons.Default.MonetizationOn,
                                        tint = EmeraldGlow,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ReportMetricBox(
                                        title = "اعتبار خرید اعمال‌شده",
                                        value = "${PersianFormatters.formatCurrency(summary.totalCreditApplied)} تومان",
                                        icon = Icons.Default.AccountBalanceWallet,
                                        tint = CyanAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (summary.totalCreditSurplusRefunded > 0L) {
                                    ReportMetricBox(
                                        title = "عودت مازاد اعتبار به مشتریان",
                                        value = "${PersianFormatters.formatCurrency(summary.totalCreditSurplusRefunded)} تومان",
                                        icon = Icons.Default.ReceiptLong,
                                        tint = Color(0xFFF59E0B),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            if (summary.directCreditCashRefundTotal > 0L) {
                                ReportMetricBox(
                                    title = "تسویه و عودت مستقیم اعتبار/بیعانه",
                                    value = "- ${PersianFormatters.formatCurrency(summary.directCreditCashRefundTotal)} تومان",
                                    icon = Icons.Default.AccountBalanceWallet,
                                    tint = Color(0xFFD97706),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // کارت تفکیک وزنی طلا و تعداد مسکوکات
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.cardBackground)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(GoldPrimary.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(15.dp))
                                    }
                                    Text(
                                        text = "تفکیک وزنی طلا و تعداد مسکوکات",
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "کل اقلام: ${PersianFormatters.toPersianDigits(summary.totalCount.toString())} فاکتور",
                                    color = colors.textSecondary,
                                    fontSize = 10.5.sp
                                )
                            }

                            HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.8.dp)

                            // اوزان طلا
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                BreakdownItemRow(
                                    title = "طلای ۱۸ عیار (۷۵۰)",
                                    value = "${PersianFormatters.formatWeight(summary.gold18kWeight)} گرم",
                                    iconColor = GoldPrimary
                                )
                                if (summary.goldMeltedWeight > 0) {
                                    BreakdownItemRow(
                                        title = "طلای آبشده",
                                        value = "${PersianFormatters.formatWeight(summary.goldMeltedWeight)} گرم",
                                        iconColor = Color(0xFFF59E0B)
                                    )
                                }
                                if (summary.goldNoWageWeight > 0) {
                                    BreakdownItemRow(
                                        title = "طلای بدون اجرت / مستعمل",
                                        value = "${PersianFormatters.formatWeight(summary.goldNoWageWeight)} گرم",
                                        iconColor = EmeraldGlow
                                    )
                                }
                                if (summary.otherGoldWeight > 0) {
                                    BreakdownItemRow(
                                        title = summary.otherGoldTitle,
                                        value = "${PersianFormatters.formatWeight(summary.otherGoldWeight)} گرم",
                                        iconColor = CyanAccent
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(GoldPrimary.copy(alpha = 0.08f))
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "مجموع اوزان مصنوعات و طلای وزنی:",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${PersianFormatters.formatWeight(summary.totalPureGoldWeight)} گرم",
                                        color = GoldPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // بخش مسکوکات
                            if (summary.coinsList.isNotEmpty()) {
                                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.4f), thickness = 0.6.dp)
                                Text(
                                    text = "تعداد و اوزان انواع مسکوکات:",
                                    color = Color(0xFF818CF8),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    summary.coinsList.forEach { coin ->
                                        val weightPart = if (coin.weightGrams > 0) " (${PersianFormatters.formatWeight(coin.weightGrams)} گرم)" else ""
                                        BreakdownItemRow(
                                            title = coin.name,
                                            value = "${PersianFormatters.toPersianDigits(coin.count.toString())} عدد$weightPart",
                                            iconColor = Color(0xFF818CF8)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF818CF8).copy(alpha = 0.08f))
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "مجموع کل مسکوکات:",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${PersianFormatters.toPersianDigits(summary.totalCoinsCount.toString())} عدد",
                                        color = Color(0xFF818CF8),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        // کارت اختصاصی اقلام ثبت آزاد (بدون بارکد) با شرح عنوان و توضیح
                        if (summary.unbarcodedItems.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF7C3AED).copy(alpha = 0.08f))
                                    .border(1.dp, Color(0xFF7C3AED).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    .padding(12.dp)
                                    .testTag("sales_report_unbarcoded_section"),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "اقلام ثبت آزاد (بدون بارکد) با شرح عنوان و توضیح",
                                        color = Color(0xFFA78BFA),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${PersianFormatters.toPersianDigits(summary.unbarcodedItemsCount.toString())} قلم",
                                        color = Color(0xFFA78BFA),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                HorizontalDivider(color = Color(0xFF7C3AED).copy(alpha = 0.25f), thickness = 0.8.dp)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = buildString {
                                            append("جمع: ${PersianFormatters.formatWeight(summary.unbarcodedNetWeightTotal)} گرم")
                                            if (summary.unbarcodedCoinsCountTotal > 0) {
                                                append(" + ${PersianFormatters.toPersianDigits(summary.unbarcodedCoinsCountTotal.toString())} سکه")
                                            }
                                        },
                                        color = colors.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "فروش: ${PersianFormatters.formatCurrency(summary.unbarcodedSalesTotal)} ت",
                                        color = GoldPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "جمع اجرت و سود اقلام بدون بارکد: ${PersianFormatters.formatCurrency(summary.unbarcodedWageTotal + summary.unbarcodedProfitTotal)} تومان",
                                    color = EmeraldGlow,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                summary.unbarcodedItems.forEach { uItem ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.cardBackground)
                                            .border(0.7.dp, Color(0xFF7C3AED).copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                            .padding(9.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = uItem.title,
                                                color = colors.textPrimary,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = if (uItem.isStandardCoin) {
                                                    "${PersianFormatters.toPersianDigits(uItem.count.toString())} عدد سکه"
                                                } else {
                                                    "${PersianFormatters.formatWeight(uItem.netWeight)} گرم"
                                                },
                                                color = Color(0xFFA78BFA),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = "فاکتور #${PersianFormatters.toPersianDigits(uItem.invoiceNumber)} • ${PersianFormatters.toPersianDigits(uItem.dateShamsi)} • ${uItem.customerName}",
                                            color = colors.textSecondary,
                                            fontSize = 10.sp
                                        )
                                        Text(
                                            text = uItem.description,
                                            color = colors.textSecondary,
                                            fontSize = 10.sp
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "اجرت و سود: ${PersianFormatters.formatCurrency(uItem.wageAmount + uItem.profitAmount)} ت",
                                                color = EmeraldGlow,
                                                fontSize = 10.sp
                                            )
                                            Text(
                                                text = "${PersianFormatters.formatCurrency(uItem.finalPrice)} تومان",
                                                color = GoldPrimary,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Invoices List Preview
                        val sellActiveFilteredList = remember(filteredList) {
                            filteredList.filter { it.invoiceType != "BUY" && !it.isVoided }
                        }
                        Text(
                            text = "فاکتورهای موجود در این گزارش (${PersianFormatters.toPersianDigits(sellActiveFilteredList.size.toString())} فاکتور):",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )

                        if (sellActiveFilteredList.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "هیچ فاکتوری در این بازه زمانی یافت نشد",
                                    color = colors.textSecondary,
                                    fontSize = 12.5.sp
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                sellActiveFilteredList.forEach { inv ->
                                    val itemsList = InvoiceGoldItem.listFromJson(inv.itemsJson)
                                    val displayTitle = if (itemsList.isNotEmpty()) {
                                        itemsList.joinToString(" + ") { it.title }
                                    } else {
                                        inv.itemTitle
                                    }
                                    val weightOrCoinSummary = InvoiceGoldItem.formatWeightOrCoinSummary(
                                        itemsJson = inv.itemsJson,
                                        goldType = inv.goldType,
                                        itemTitle = inv.itemTitle,
                                        grossWeight = inv.grossWeight,
                                        netWeight = inv.netGoldWeight
                                    )
                                    val hasUnbarcoded = itemsList.isEmpty() || itemsList.any { it.barcode.isBlank() }
                                    val descSuffix = buildString {
                                        if (hasUnbarcoded) append(" • ثبت آزاد (بدون بارکد)")
                                        val itemDescs = itemsList.mapNotNull { it.description.trim().takeIf { d -> d.isNotEmpty() } }.distinct()
                                        if (itemDescs.isNotEmpty()) {
                                            append(" • ${itemDescs.joinToString(" / ")}")
                                        } else if (inv.notes.isNotBlank()) {
                                            append(" • ${inv.notes.trim()}")
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.cardBackground)
                                            .border(0.8.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "فاکتور #${PersianFormatters.toPersianDigits(inv.invoiceNumber)}",
                                                    color = colors.textPrimary,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = inv.customerName,
                                                    color = GoldLight,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = "$displayTitle • $weightOrCoinSummary • ${PersianFormatters.toPersianDigits(inv.dateShamsi)}$descSuffix",
                                                color = colors.textSecondary,
                                                fontSize = 10.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(6.dp))

                                        Column(
                                            horizontalAlignment = Alignment.End,
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "${PersianFormatters.formatCurrency(inv.finalPrice)} تومان",
                                                color = GoldPrimary,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = if (inv.isSettled) "تسویه کامل" else "مانده: ${PersianFormatters.formatCurrency(inv.remainingAmount)}",
                                                color = if (inv.isSettled) EmeraldGlow else Color(0xFFEF4444),
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // فضای تنفس در انتهای اسکرول
                        Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BreakdownItemRow(
    title: String,
    value: String,
    iconColor: Color
) {
    val colors = LocalAppColors.current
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
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(iconColor)
            )
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 11.sp
            )
        }
        Text(
            text = value,
            color = colors.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ReportMetricBox(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.cardElevated)
            .border(0.8.dp, colors.cardBorder, RoundedCornerShape(10.dp))
            .padding(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
                Text(title, color = colors.textSecondary, fontSize = 10.sp)
            }
            Text(value, color = tint, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun InvoiceFilterTab(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    badgeCount: Int = 0,
    isWarning: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) GoldPrimary else colors.cardBackground)
            .border(
                1.dp,
                if (isSelected) GoldPrimary else if (isWarning) Color(0xFFF59E0B) else colors.cardBorder,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = if (isSelected) Color.Black else colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) Color.Black else Color(0xFFEF4444))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = PersianFormatters.toPersianDigits(badgeCount.toString()),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun InvoiceCardItem(
    cardUiModel: InvoiceCardUiModel,
    onViewDetails: () -> Unit,
    onAddPayment: () -> Unit,
    onExportPdf: () -> Unit,
    onPrintPdf: () -> Unit = onExportPdf,
    onMarkSettled: () -> Unit,
    onToggleReminder: () -> Unit,
    onCallCustomer: () -> Unit,
    onSmsCustomer: () -> Unit,
    onDelete: () -> Unit,
    onVoidAndReturn: () -> Unit,
    onViewRefundReceipt: () -> Unit
) {
    val invoice = cardUiModel.invoice
    val colors = LocalAppColors.current
    var menuExpanded by remember { mutableStateOf(false) }
    var pdfMenuExpanded by remember { mutableStateOf(false) }
    val isUnsettled = cardUiModel.isUnsettled
    val hasUnsettledInstallments = cardUiModel.hasUnsettledInstallments
    val amberBadgeColor = if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val daysRemaining = cardUiModel.daysRemaining

    // Card background is solid/opaque so content behind it never shows through
    val solidCardBackground = if (colors.isDark) {
        Color(0xFF0F1E2A) // Solid deep dark obsidian
    } else {
        Color(0xFFFFFFFF) // Solid pure crisp white
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(solidCardBackground)
            .border(
                width = if (invoice.isVoided || isUnsettled) 1.2.dp else 1.dp,
                color = when {
                    invoice.isVoided -> Color(0xFFEF4444).copy(alpha = 0.55f)
                    isUnsettled -> Color(0xFFF59E0B).copy(alpha = 0.55f)
                    else -> colors.cardBorder
                },
                shape = RoundedCornerShape(14.dp)
            )
            .padding(10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header Row: Customer Name, Payment Method Badge, Voided Badge, and Distinct Invoice Number
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = invoice.customerName,
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (invoice.invoiceType == "BUY") {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(GoldPrimary.copy(alpha = 0.16f))
                                .border(0.8.dp, GoldPrimary.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "خرید طلا",
                                color = GoldPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    // Voided Badge
                    if (invoice.isVoided) {
                        val isCreditVoid = cardUiModel.isCreditVoid
                        val isDebtOffsetVoid = cardUiModel.isDebtOffsetVoid
                        val voidBadgeColor = when {
                            isCreditVoid -> Color(0xFFF59E0B)
                            isDebtOffsetVoid -> Color(0xFF6366F1)
                            else -> Color(0xFFEF4444)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(voidBadgeColor.copy(alpha = 0.16f))
                                .border(0.8.dp, voidBadgeColor.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = when {
                                    invoice.replacedByInvoiceNumber.isNotBlank() && isCreditVoid ->
                                        "باطل (اعتبار) • جایگزین ${PersianFormatters.toPersianDigits(invoice.replacedByInvoiceNumber)}"
                                    invoice.replacedByInvoiceNumber.isNotBlank() && isDebtOffsetVoid ->
                                        "باطل (تهاتر بدهی) • جایگزین ${PersianFormatters.toPersianDigits(invoice.replacedByInvoiceNumber)}"
                                    invoice.replacedByInvoiceNumber.isNotBlank() ->
                                        "باطل (مرجوعی) • جایگزین ${PersianFormatters.toPersianDigits(invoice.replacedByInvoiceNumber)}"
                                    isCreditVoid -> "باطل‌شده (ثبت اعتبار خرید)"
                                    isDebtOffsetVoid -> "باطل‌شده (تهاتر بدهی)"
                                    else -> "باطل‌شده (مرجوعی)"
                                },
                                color = voidBadgeColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    } else {
                        if (invoice.replacesInvoiceNumber.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(CyanAccent.copy(alpha = 0.16f))
                                    .border(0.8.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "جایگزین ${PersianFormatters.toPersianDigits(invoice.replacesInvoiceNumber)}",
                                    color = CyanAccent,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        // Payment Badge
                        val paidInstallmentsCount = cardUiModel.paidInstallmentsCount
                        val totalInstallmentsCount = cardUiModel.totalInstallmentsCount
                        val creditSuffix = if (invoice.appliedCreditAmount > 0.0 && invoice.paymentMethod != "STORE_CREDIT") " + اعتبار" else ""

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    when {
                                        isUnsettled -> Color(0xFFF59E0B).copy(alpha = 0.16f)
                                        invoice.paymentMethod == "STORE_CREDIT" -> Color(0xFF0284C7).copy(alpha = 0.16f)
                                        invoice.paymentMethod == "POS" -> CyanAccent.copy(alpha = 0.15f)
                                        invoice.paymentMethod == "BANK_TRANSFER" -> Color(0xFF0284C7).copy(alpha = 0.15f)
                                        else -> EmeraldGlow.copy(alpha = 0.15f)
                                    }
                                )
                                .then(
                                    if (isUnsettled) {
                                        Modifier.border(0.7.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                    } else Modifier
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = when {
                                    totalInstallmentsCount > 1 && isUnsettled -> "اقساطی (${PersianFormatters.toPersianDigits(paidInstallmentsCount.toString())} از ${PersianFormatters.toPersianDigits(totalInstallmentsCount.toString())} تسویه)$creditSuffix"
                                    totalInstallmentsCount > 1 && !isUnsettled -> "اقساطی (${PersianFormatters.toPersianDigits(totalInstallmentsCount.toString())} قسط تسویه کامل)$creditSuffix"
                                    isUnsettled -> "اقساطی (تسویه نشده)$creditSuffix"
                                    invoice.paymentMethod == "STORE_CREDIT" -> "اعتبار خرید"
                                    invoice.paymentMethod == "POS" -> "کارتخوان$creditSuffix"
                                    invoice.paymentMethod == "DEPOSIT" -> "واریزی$creditSuffix"
                                    invoice.paymentMethod == "THIRD_PARTY" -> "واریز شخص ثالث$creditSuffix"
                                    invoice.paymentMethod == "BANK_TRANSFER" -> "انتقال بانکی"
                                    invoice.paymentMethod == "COMBINED" -> "ترکیبی$creditSuffix"
                                    invoice.paymentMethod == "INSTALLMENT" -> "اقساطی (تسویه شده)$creditSuffix"
                                    else -> "نقدی$creditSuffix"
                                },
                                color = when {
                                    isUnsettled -> amberBadgeColor
                                    invoice.paymentMethod == "STORE_CREDIT" -> CyanAccent
                                    invoice.paymentMethod == "POS" -> CyanAccent
                                    invoice.paymentMethod == "BANK_TRANSFER" -> Color(0xFF0284C7)
                                    else -> EmeraldGlow
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Distinct Invoice Number with badge container and larger font
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (colors.isDark) CyanAccent.copy(alpha = 0.14f) else CyanAccent.copy(alpha = 0.12f))
                        .border(0.7.dp, CyanAccent.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = PersianFormatters.toPersianDigits(invoice.invoiceNumber),
                        color = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.3.sp
                    )
                }
            }

            // Description and Date (larger font for date)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val cardWeightOrCoinSummary = cardUiModel.weightOrCoinSummary
                Text(
                    text = "${invoice.itemTitle} • $cardWeightOrCoinSummary",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = colors.textSecondary.copy(alpha = 0.7f),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = PersianFormatters.toPersianDigits(invoice.dateShamsi),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    val formattedTime = cardUiModel.formattedTime
                    if (formattedTime.isNotBlank()) {
                        Text(
                            text = "•",
                            color = colors.textSecondary.copy(alpha = 0.5f),
                            fontSize = 11.sp
                        )
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            tint = colors.textSecondary.copy(alpha = 0.7f),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = formattedTime,
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Due Date & Installment Alert Row (If Unsettled)
            if (isUnsettled && invoice.dueDateShamsi.isNotBlank() && !invoice.isVoided) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            when {
                                daysRemaining <= 0 -> Color(0xFFEF4444).copy(alpha = 0.12f)
                                daysRemaining == 1 -> Color(0xFFF59E0B).copy(alpha = 0.12f)
                                else -> CyanAccent.copy(alpha = 0.10f)
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = when {
                                daysRemaining < 0 -> Icons.Default.Warning
                                daysRemaining <= 1 -> Icons.Default.NotificationsActive
                                else -> Icons.Default.CalendarMonth
                            },
                            contentDescription = null,
                            tint = when {
                                daysRemaining <= 0 -> Color(0xFFEF4444)
                                daysRemaining == 1 -> Color(0xFFF59E0B)
                                else -> CyanAccent
                            },
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = when {
                                daysRemaining < 0 -> "معوقه: ${PersianFormatters.toPersianDigits(kotlin.math.abs(daysRemaining).toString())} روز گذشته از سررسید"
                                daysRemaining == 0 -> "⚠️ موعد سررسید: امروز (${PersianFormatters.toPersianDigits(invoice.dueDateShamsi)})"
                                daysRemaining == 1 -> "🔔 موعد سررسید: فردا (${PersianFormatters.toPersianDigits(invoice.dueDateShamsi)})"
                                else -> "سررسید: ${PersianFormatters.toPersianDigits(invoice.dueDateShamsi)} (${PersianFormatters.toPersianDigits(daysRemaining.toString())} روز دیگر)"
                            },
                            color = when {
                                daysRemaining <= 0 -> Color(0xFFEF4444)
                                daysRemaining == 1 -> Color(0xFFF59E0B)
                                else -> colors.textPrimary
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Reminder Alarm Toggle Icon
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleReminder),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (invoice.hasDueReminder) Icons.Default.Alarm else Icons.Default.AlarmOff,
                            contentDescription = "تنظیم آلارم",
                            tint = if (invoice.hasDueReminder) GoldPrimary else colors.textSecondary.copy(alpha = 0.4f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Price & Remaining Breakdown (چیدمان عمودی: مانده بدهی زیر مبلغ کل فاکتور)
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
                        text = "مبلغ کل فاکتور:",
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${PersianFormatters.formatCurrency(invoice.finalPrice)} تومان",
                        color = if (invoice.isVoided) Color(0xFFEF4444) else if (isUnsettled) (if (colors.isDark) GoldLight else Color(0xFFD97706)) else (if (colors.isDark) EmeraldGlow else Color(0xFF047857)),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                if (isUnsettled && !invoice.isVoided) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "مانده بدهی:",
                            color = Color(0xFFEF4444),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${PersianFormatters.formatCurrency(invoice.remainingAmount)} تومان",
                            color = Color(0xFFEF4444),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else if (invoice.isVoided && invoice.voidReason.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "علت ابطال:",
                            color = Color(0xFFEF4444),
                            fontSize = 11.sp
                        )
                        Text(
                            text = invoice.voidReason,
                            color = Color(0xFFEF4444),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.8.dp)

            // Action Buttons Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Right side in RTL (Start): Call & SMS shortcuts
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (invoice.customerPhone.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(CyanAccent.copy(alpha = 0.14f))
                                .border(0.8.dp, CyanAccent.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                .clickable(onClick = onCallCustomer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Call,
                                contentDescription = "تماس با مشتری",
                                tint = CyanAccent,
                                modifier = Modifier.size(15.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFF59E0B).copy(alpha = 0.14f))
                                .border(0.8.dp, Color(0xFFF59E0B).copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                .clickable(onClick = onSmsCustomer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Message,
                                contentDescription = "پیامک به مشتری",
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                // Left side in RTL (End): PDF button and Hamburger Menu
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // PDF Menu Button (چاپ مستقیم و اشتراک‌گذاری با قطع ISO B6)
                    Box {
                        Box(
                            modifier = Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(GoldPrimary.copy(alpha = 0.15f))
                                .border(0.8.dp, GoldPrimary.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .clickable(onClick = { pdfMenuExpanded = true })
                                .padding(horizontal = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = "منوی چاپ و اشتراک‌گذاری فاکتور",
                                    tint = GoldPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "PDF",
                                    color = GoldPrimary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = pdfMenuExpanded,
                            onDismissRequest = { pdfMenuExpanded = false },
                            modifier = Modifier
                                .background(solidCardBackground)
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
                                    onPrintPdf()
                                }
                            )

                            HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.6.dp)

                            // ۲. اشتراک‌گذاری فایل PDF
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Share,
                                            contentDescription = null,
                                            tint = EmeraldGlow,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Text(
                                            text = "اشتراک‌گذاری PDF",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                    }
                                },
                                onClick = {
                                    pdfMenuExpanded = false
                                    onExportPdf()
                                }
                            )
                        }
                    }

                    // Hamburger Menu Button (Overflow)
                    Box {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.cardBorder.copy(alpha = 0.25f))
                                .border(0.8.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                                .clickable(onClick = { menuExpanded = true }),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "منوی عملیات فاکتور",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            modifier = Modifier
                                .background(solidCardBackground)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                        ) {
                            // 1. Details (جزئیات)
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = null,
                                            tint = CyanAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "مشاهده جزئیات کامل",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textPrimary
                                        )
                                    }
                                },
                                onClick = {
                                    menuExpanded = false
                                    onViewDetails()
                                }
                            )

                            // 2. Void & Return (ابطال و مرجوعی)
                            if (invoice.isVoided) {
                                if (invoice.refundReceiptJson.isNotBlank()) {
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.ReceiptLong,
                                                    contentDescription = null,
                                                    tint = Color(0xFF10B981),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "مشاهده رسید عودت وجه",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Color(0xFF10B981)
                                                )
                                            }
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onViewRefundReceipt()
                                        }
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.CancelPresentation,
                                                    contentDescription = null,
                                                    tint = Color(0xFFEF4444),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "فاکتور باطل‌شده (مرجوعی)",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Color(0xFFEF4444)
                                                )
                                            }
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onViewDetails()
                                        }
                                    )
                                }
                            } else if (!invoice.invoiceType.equals("BUY", ignoreCase = true)) {
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CancelPresentation,
                                                contentDescription = null,
                                                tint = Color(0xFFEF4444),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "ابطال و مرجوعی فاکتور",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Color(0xFFEF4444)
                                            )
                                        }
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onVoidAndReturn()
                                    }
                                )
                            }

                            HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.8.dp)

                            // 3. Delete (حذف فاکتور - در فاکتور اقساطی با اقساط تعیین‌تکلیف‌نشده غیرفعال است)
                            DropdownMenuItem(
                                enabled = !hasUnsettledInstallments,
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = null,
                                            tint = if (hasUnsettledInstallments) {
                                                colors.textSecondary.copy(alpha = 0.45f)
                                            } else {
                                                Color(0xFFEF4444)
                                            },
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text(
                                                text = "حذف فاکتور",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (hasUnsettledInstallments) {
                                                    colors.textSecondary.copy(alpha = 0.45f)
                                                } else {
                                                    Color(0xFFEF4444)
                                                }
                                            )
                                            if (hasUnsettledInstallments) {
                                                Text(
                                                    text = "تا تعیین‌تکلیف اقساط غیرفعال است",
                                                    fontSize = 9.5.sp,
                                                    color = colors.textSecondary.copy(alpha = 0.55f)
                                                )
                                            }
                                        }
                                    }
                                },
                                onClick = {
                                    if (!hasUnsettledInstallments) {
                                        menuExpanded = false
                                        onDelete()
                                    }
                                },
                                modifier = Modifier.testTag("invoice_menu_delete_${invoice.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class InvoiceReturnBreakdown(
    val returnedGrossWeight: Double,
    val returnedNetWeight: Double,
    val returnedStoneDeduction: Double,
    val returnedAmount: Long,
    val remainingGrossWeight: Double,
    val remainingNetWeight: Double,
    val remainingStoneDeduction: Double,
    val remainingAmount: Long,
    val returnedItemCount: Int,
    val totalItemCount: Int,
    val isPartial: Boolean
)

@Composable
private fun InvoiceDetailsDialog(
    invoice: SalesInvoiceEntity,
    onDismiss: () -> Unit,
    onSharePdf: () -> Unit,
    onPrintPdf: () -> Unit = onSharePdf,
    onAddPayment: (() -> Unit)? = null,
    onMarkSettled: (() -> Unit)? = null,
    onPaySingleInstallment: ((InvoiceInstallment) -> Unit)? = null,
    onEditInstallmentDate: ((InvoiceInstallment) -> Unit)? = null
) {
    val colors = LocalAppColors.current
    var pdfDetailsMenuExpanded by remember { mutableStateOf(false) }
    val isUnsettled = !invoice.isSettled && !invoice.isVoided

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    var storeLogoInfo by remember { mutableStateOf<Pair<File, Long>?>(null) }
                    LaunchedEffect(Unit) {
                        storeLogoInfo = SellerProfilePreferences.resolveLogoFileAsync(context)
                    }
                    val storeLogoFile = storeLogoInfo?.first
                    if (storeLogoFile != null) {
                        val logoKey = "${storeLogoFile.absolutePath}_${storeLogoInfo?.second ?: 0L}"
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(storeLogoFile)
                                .memoryCacheKey(logoKey)
                                .size(96, 96)
                                .crossfade(true)
                                .build(),
                            contentDescription = "لوگوی فروشگاه",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, GoldPrimary, RoundedCornerShape(6.dp))
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = "جزئیات کامل فاکتور فروش",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = colors.textPrimary
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Customer & Invoice Info Header Card
                val parsedItems = remember(invoice.itemsJson) {
                    com.example.data.model.InvoiceGoldItem.listFromJson(invoice.itemsJson)
                }
                val returnedItems = remember(invoice.returnedItemsJson) {
                    if (invoice.returnedItemsJson.isNotBlank()) {
                        com.example.data.model.InvoiceGoldItem.listFromJson(invoice.returnedItemsJson)
                    } else {
                        emptyList()
                    }
                }
                val returnedRowIndices = remember(parsedItems, returnedItems, invoice.isVoided) {
                    if (!invoice.isVoided) emptySet()
                    else com.example.data.model.InvoiceGoldItem.computeReturnedRowIndices(parsedItems, returnedItems)
                }

                val returnBreakdown = remember(parsedItems, returnedItems, returnedRowIndices, invoice) {
                    if (!invoice.isVoided) null
                    else if (parsedItems.isNotEmpty()) {
                        if (returnedRowIndices.isEmpty()) {
                            // در صورت مشخص نبودن ردیف‌های خاص، کل فاکتور مرجوع فرض می‌شود
                            InvoiceReturnBreakdown(
                                returnedGrossWeight = invoice.grossWeight,
                                returnedNetWeight = invoice.netGoldWeight,
                                returnedStoneDeduction = invoice.stoneDeductionWeight,
                                returnedAmount = invoice.finalPrice,
                                remainingGrossWeight = 0.0,
                                remainingNetWeight = 0.0,
                                remainingStoneDeduction = 0.0,
                                remainingAmount = 0L,
                                returnedItemCount = parsedItems.size,
                                totalItemCount = parsedItems.size,
                                isPartial = false
                            )
                        } else {
                            val remList = if (returnedItems.isNotEmpty()) {
                                com.example.data.model.InvoiceGoldItem.computeRemainingItemsAfterReturn(parsedItems, returnedItems)
                            } else {
                                parsedItems.filterIndexed { idx, _ -> idx !in returnedRowIndices }
                            }
                            val retList = if (returnedItems.isNotEmpty()) returnedItems else parsedItems.filterIndexed { idx, _ -> idx in returnedRowIndices }
                            val totalUnits = parsedItems.sumOf { it.count.coerceAtLeast(1) }
                            val retUnits = retList.sumOf { it.count.coerceAtLeast(1) }
                            InvoiceReturnBreakdown(
                                returnedGrossWeight = retList.sumOf { it.grossWeight },
                                returnedNetWeight = retList.sumOf { it.netWeight },
                                returnedStoneDeduction = retList.sumOf { it.stoneDeduction },
                                returnedAmount = retList.sumOf { it.finalPrice },
                                remainingGrossWeight = remList.sumOf { it.grossWeight },
                                remainingNetWeight = remList.sumOf { it.netWeight },
                                remainingStoneDeduction = remList.sumOf { it.stoneDeduction },
                                remainingAmount = remList.sumOf { it.finalPrice },
                                returnedItemCount = retUnits,
                                totalItemCount = totalUnits,
                                isPartial = remList.isNotEmpty()
                            )
                        }
                    } else {
                        // فاکتور تک قلمی سنتی
                        InvoiceReturnBreakdown(
                            returnedGrossWeight = invoice.grossWeight,
                            returnedNetWeight = invoice.netGoldWeight,
                            returnedStoneDeduction = invoice.stoneDeductionWeight,
                            returnedAmount = invoice.finalPrice,
                            remainingGrossWeight = 0.0,
                            remainingNetWeight = 0.0,
                            remainingStoneDeduction = 0.0,
                            remainingAmount = 0L,
                            returnedItemCount = 1,
                            totalItemCount = 1,
                            isPartial = false
                        )
                    }
                }

                if (invoice.isVoided && returnBreakdown != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFEF4444).copy(alpha = 0.09f))
                            .border(1.2.dp, Color(0xFFEF4444).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // نوار عنوان وضعیت ابطال و نشان نوع مرجوعی
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f, fill = false)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CancelPresentation,
                                        contentDescription = null,
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Text(
                                        text = "فاکتور ابطال‌شده (انتقال اقلام مرجوعی به انبار)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = Color(0xFFEF4444)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (returnBreakdown.isPartial) Color(0xFFDC2626) else Color(0xFFB91C1C)
                                ) {
                                    Text(
                                        text = if (returnBreakdown.isPartial) {
                                            "مرجوعی جزئی (${PersianFormatters.toPersianDigits(returnBreakdown.returnedItemCount.toString())} از ${PersianFormatters.toPersianDigits(returnBreakdown.totalItemCount.toString())} قلم)"
                                        } else {
                                            "مرجوعی کامل (۱۰۰٪)"
                                        },
                                        color = Color.White,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                                    )
                                }
                            }

                            if (invoice.voidReason.isNotBlank()) {
                                Text(
                                    text = "علت ابطال: ${invoice.voidReason}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary
                                )
                            }

                            HorizontalDivider(color = Color(0xFFEF4444).copy(alpha = 0.25f), thickness = 0.8.dp)

                            // کارت تفکیک کسر شده بابت مرجوعی
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                                    .padding(8.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AssignmentReturn,
                                            contentDescription = null,
                                            tint = Color(0xFFDC2626),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "جمع مقادیر کسر شده از فاکتور بابت مرجوعی:",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFDC2626)
                                        )
                                    }
                                    DetailRow(
                                        title = "تعداد اقلام مرجوعی:",
                                        value = "${PersianFormatters.toPersianDigits(returnBreakdown.returnedItemCount.toString())} قلم طلا (منتقل‌شده به موقعیت مرجوعی انبار)",
                                        valueColor = Color(0xFFDC2626),
                                        isBold = true
                                    )
                                    DetailRow(
                                        title = "وزن خالص طلای کسر شده بابت مرجوعی:",
                                        value = "- ${PersianFormatters.formatWeight(returnBreakdown.returnedNetWeight)} گرم",
                                        valueColor = Color(0xFFDC2626),
                                        isExtraBold = true
                                    )
                                    if (returnBreakdown.returnedStoneDeduction > 0) {
                                        DetailRow(
                                            title = "کسر متعلقات/سنگ اقلام مرجوعی:",
                                            value = "- ${PersianFormatters.formatWeight(returnBreakdown.returnedStoneDeduction)} گرم",
                                            valueColor = Color(0xFFDC2626)
                                        )
                                    }
                                    if (returnBreakdown.returnedGrossWeight != returnBreakdown.returnedNetWeight) {
                                        DetailRow(
                                            title = "وزن ناخالص مرجوعی (با متعلقات):",
                                            value = "- ${PersianFormatters.formatWeight(returnBreakdown.returnedGrossWeight)} گرم",
                                            valueColor = Color(0xFFDC2626)
                                        )
                                    }
                                    DetailRow(
                                        title = "مبلغ اقلام مرجوعی کسرشده:",
                                        value = "- ${PersianFormatters.formatCurrency(returnBreakdown.returnedAmount)} تومان",
                                        valueColor = Color(0xFFDC2626),
                                        isExtraBold = true
                                    )
                                }
                            }

                            // کارت تفکیک باقی‌مانده نزد خریدار (در صورت مرجوعی جزئی)
                            if (returnBreakdown.isPartial) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (colors.isDark) EmeraldGlow.copy(alpha = 0.12f)
                                            else Color(0xFF047857).copy(alpha = 0.08f)
                                        )
                                        .padding(8.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = if (invoice.replacedByInvoiceNumber.isNotBlank()) {
                                                    "مقادیر سالم منتقل‌شده به فاکتور جایگزین ${PersianFormatters.toPersianDigits(invoice.replacedByInvoiceNumber)}:"
                                                } else {
                                                    "مقادیر باقی‌مانده نزد خریدار (اقلام سالم تحویل‌شده):"
                                                },
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (colors.isDark) EmeraldGlow else Color(0xFF047857)
                                            )
                                        }
                                        DetailRow(
                                            title = "تعداد اقلام مانده نزد خریدار:",
                                            value = "${PersianFormatters.toPersianDigits((returnBreakdown.totalItemCount - returnBreakdown.returnedItemCount).toString())} قلم طلا",
                                            valueColor = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                                            isBold = true
                                        )
                                        DetailRow(
                                            title = "وزن خالص طلای باقی‌مانده خریدار:",
                                            value = "${PersianFormatters.formatWeight(returnBreakdown.remainingNetWeight)} گرم",
                                            valueColor = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                                            isExtraBold = true
                                        )
                                        if (returnBreakdown.remainingGrossWeight != returnBreakdown.remainingNetWeight) {
                                            DetailRow(
                                                title = "وزن ناخالص باقی‌مانده:",
                                                value = "${PersianFormatters.formatWeight(returnBreakdown.remainingGrossWeight)} گرم",
                                                valueColor = if (colors.isDark) EmeraldGlow else Color(0xFF047857)
                                            )
                                        }
                                        DetailRow(
                                            title = "ارزش/مبلغ اقلام باقی‌مانده نزد خریدار:",
                                            value = "${PersianFormatters.formatCurrency(returnBreakdown.remainingAmount)} تومان",
                                            valueColor = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                                            isExtraBold = true
                                        )
                                    }
                                }
                            } else {
                                // در حالت مرجوعی کامل
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.cardElevated.copy(alpha = 0.7f))
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "وضعیت اقلام و مانده نزد خریدار:",
                                            fontSize = 11.sp,
                                            color = colors.textSecondary
                                        )
                                        Text(
                                            text = "۱۰۰٪ کل فاکتور مرجوع شد (مانده نزد خریدار: ۰ گرم / ۰ تومان)",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFDC2626)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardBackground)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        DetailRow("شماره فاکتور:", PersianFormatters.toPersianDigits(invoice.invoiceNumber), isBold = true)
                        if (invoice.replacesInvoiceNumber.isNotBlank()) {
                            DetailRow(
                                "جایگزین فاکتور مرجوعی:",
                                PersianFormatters.toPersianDigits(invoice.replacesInvoiceNumber),
                                valueColor = CyanAccent,
                                isBold = true
                            )
                        }
                        if (invoice.replacedByInvoiceNumber.isNotBlank()) {
                            DetailRow(
                                "فاکتور جایگزین صادرشده:",
                                PersianFormatters.toPersianDigits(invoice.replacedByInvoiceNumber),
                                valueColor = EmeraldGlow,
                                isBold = true
                            )
                        }
                        DetailRow("تاریخ صدور:", PersianFormatters.toPersianDigits(invoice.dateShamsi))
                        DetailRow("نام خریدار:", invoice.customerName, valueColor = colors.textPrimary, isBold = true)
                        if (invoice.customerPhone.isNotBlank()) {
                            DetailRow("شماره همراه:", PersianFormatters.toPersianDigits(invoice.customerPhone))
                        }
                        if (parsedItems.isNotEmpty()) {
                            DetailRow("تعداد اقلام فاکتور:", "${PersianFormatters.toPersianDigits(parsedItems.size.toString())} قلم طلا و سکه", valueColor = GoldPrimary, isBold = true)
                        } else {
                            DetailRow("شرح و عنوان مصنوع:", invoice.itemTitle, valueColor = GoldPrimary, isBold = true)
                        }
                    }
                }

                if (parsedItems.isNotEmpty()) {
                    // Title for Items
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = "ریز محاسبات و شرح هر قلم طلا (${PersianFormatters.toPersianDigits(parsedItems.size.toString())} قلم):",
                            color = colors.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // کارت مجزا برای شرح و ریز محاسبات هر قلم کالا / طلا
                    parsedItems.forEachIndexed { index, item ->
                        val isItemReturned = index in returnedRowIndices
                        val matchedPartialRet = if (isItemReturned && item.count > 1) {
                            returnedItems.firstOrNull { it.rowIndex == index }
                                ?: returnedItems.firstOrNull { it.id == item.id }
                        } else null
                        val isPartialRowReturn = matchedPartialRet != null && matchedPartialRet.count.coerceAtLeast(1) < item.count

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isItemReturned) Color(0xFFEF4444).copy(alpha = 0.09f)
                                    else colors.cardBackground
                                )
                                .border(
                                    width = if (isItemReturned) 1.5.dp else 1.dp,
                                    color = if (isItemReturned) Color(0xFFEF4444) else colors.cardBorder,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .padding(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                // سربرگ هر قلم با شماره، نام، نشان مرجوعی و نشان عیار
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f, fill = false)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isItemReturned) Color(0xFFEF4444)
                                                    else GoldPrimary.copy(alpha = 0.15f)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = PersianFormatters.toPersianDigits((index + 1).toString()),
                                                color = if (isItemReturned) Color.White else GoldPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Text(
                                            text = "ردیف ${PersianFormatters.toPersianDigits((index + 1).toString())}: ${item.title}",
                                            color = if (isItemReturned) Color(0xFFEF4444) else colors.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )

                                        // نشان و علامت اختصاصی کنار نام قلم همراه با شماره ردیف
                                        if (isItemReturned) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFFEF4444),
                                                shadowElevation = 1.dp
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.AssignmentReturn,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                    Text(
                                                        text = if (isPartialRowReturn) {
                                                            "مرجوعی جزئی (${PersianFormatters.toPersianDigits(matchedPartialRet!!.count.coerceAtLeast(1).toString())} از ${PersianFormatters.toPersianDigits(item.count.toString())}) ↩"
                                                        } else {
                                                            "مرجوع‌شده (ردیف ${PersianFormatters.toPersianDigits((index + 1).toString())}) ↩"
                                                        },
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = Color.White
                                                    )
                                                }
                                            }
                                        } else if (invoice.isVoided) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFF10B981).copy(alpha = 0.12f),
                                                border = androidx.compose.foundation.BorderStroke(0.8.dp, Color(0xFF10B981).copy(alpha = 0.4f))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.CheckCircle,
                                                        contentDescription = null,
                                                        tint = Color(0xFF10B981),
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                    Text(
                                                        text = "نزد خریدار (ردیف ${PersianFormatters.toPersianDigits((index + 1).toString())})",
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (colors.isDark) EmeraldGlow else Color(0xFF047857)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // برچسب عیار یا نوع طلا
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                if (isItemReturned) Color(0xFFEF4444).copy(alpha = 0.15f)
                                                else GoldPrimary.copy(alpha = 0.12f)
                                            )
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "عیار ${PersianFormatters.toPersianDigits(item.carat.toString())}",
                                            color = if (isItemReturned) Color(0xFFEF4444) else GoldPrimary,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                // نوار هشدار وضعیت انبار برای قلم مرجوعی
                                if (isItemReturned) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                                            .padding(horizontal = 8.dp, vertical = 3.5.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "📦 وضعیت: منتقل‌شده به انبار مرجوعی",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFEF4444)
                                            )
                                            if (item.barcode.isNotBlank()) {
                                                Text(
                                                    text = "بارکد: ${PersianFormatters.toPersianDigits(item.barcode)}",
                                                    fontSize = 10.sp,
                                                    color = Color(0xFFFCA5A5)
                                                )
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp, modifier = Modifier.padding(vertical = 3.dp))

                                DetailRow(
                                    title = "شماره بارکد محصول:",
                                    value = if (item.barcode.isNotBlank()) PersianFormatters.toPersianDigits(item.barcode) else "فاقد بارکد (ثبت آزاد)",
                                    valueColor = if (item.barcode.isNotBlank()) GoldPrimary else Color(0xFFA78BFA),
                                    isBold = true
                                )
                                if (item.description.isNotBlank()) {
                                    DetailRow("توضیح قلم:", item.description)
                                }
                                if (item.isStandardCoinItem()) {
                                    DetailRow(
                                        "تعداد سکه:",
                                        "${PersianFormatters.toPersianDigits(item.count.coerceAtLeast(1).toString())} عدد",
                                        valueColor = EmeraldGlow,
                                        isBold = true
                                    )
                                    DetailRow(
                                        "قیمت واحد سکه:",
                                        "${PersianFormatters.formatCurrency(item.pricePerGram)} تومان"
                                    )
                                } else {
                                    DetailRow("وزن ناخالص:", "${PersianFormatters.formatWeight(item.grossWeight)} گرم")
                                    if (item.stoneDeduction > 0) {
                                        DetailRow("کسر سنگ/متعلقات:", "- ${PersianFormatters.formatWeight(item.stoneDeduction)} گرم", valueColor = Color(0xFFEF4444))
                                    }
                                    DetailRow("وزن خالص طلا:", "${PersianFormatters.formatWeight(item.netWeight)} گرم", valueColor = EmeraldGlow, isBold = true)
                                    val rateLabel = if (item.carat > 0 && item.carat != 750) {
                                        "نرخ مبنای هر گرم (${PersianFormatters.toPersianDigits(item.carat.toString())} عیار):"
                                    } else {
                                        "نرخ هر گرم ۱۸ عیار:"
                                    }
                                    DetailRow(rateLabel, "${PersianFormatters.formatCurrency(item.pricePerGram)} تومان")
                                    if (item.count > 1) {
                                        DetailRow("تعداد:", "${PersianFormatters.toPersianDigits(item.count.toString())} عدد")
                                    }
                                }
                                if (item.wagePercent > 0 || item.wageAmount > 0) {
                                    DetailRow("اجرت ساخت (${PersianFormatters.formatPercent(item.wagePercent)}):", "${PersianFormatters.formatCurrency(item.wageAmount)} تومان")
                                }
                                if (item.profitPercent > 0 || item.profitAmount > 0) {
                                    DetailRow("سود فروشگاه (${PersianFormatters.formatPercent(item.profitPercent)}):", "${PersianFormatters.formatCurrency(item.profitAmount)} تومان")
                                }
                                if (item.taxPercent > 0 || item.taxAmount > 0) {
                                    DetailRow("مالیات ارزش افزوده (${PersianFormatters.formatPercent(item.taxPercent)}):", "${PersianFormatters.formatCurrency(item.taxAmount)} تومان")
                                }
                                if (item.accessoriesPrice > 0) {
                                    DetailRow("هزینه سنگ/چرم/متعلقات:", "+ ${PersianFormatters.formatCurrency(item.accessoriesPrice)} تومان", valueColor = CyanAccent)
                                }
                                if (item.discountAmount > 0) {
                                    DetailRow("تخفیف این قلم:", "- ${PersianFormatters.formatCurrency(item.discountAmount)} تومان", valueColor = Color(0xFFEF4444), isBold = true)
                                }

                                Spacer(modifier = Modifier.height(2.dp))

                                // کادر هایلایت قیمت نهایی این قلم
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(GoldPrimary.copy(alpha = 0.08f))
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "قیمت نهایی این قلم:",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "${PersianFormatters.formatCurrency(item.finalPrice)} تومان",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GoldPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // کارت خلاصه کل محاسبات فاکتور برای حالت چند قلمی
                    if (parsedItems.size > 1) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.cardElevated)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                .padding(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "جمع کل محاسبات فاکتور (${PersianFormatters.toPersianDigits(parsedItems.size.toString())} قلم):",
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp, modifier = Modifier.padding(vertical = 2.dp))

                                val totalStdCoinCount = parsedItems.filter { it.isStandardCoinItem() }.sumOf { it.count.coerceAtLeast(1) }
                                val nonCoinGrossWeight = parsedItems.filterNot { it.isStandardCoinItem() }.sumOf { it.grossWeight }
                                val nonCoinStoneWeight = parsedItems.filterNot { it.isStandardCoinItem() }.sumOf { it.stoneDeduction }
                                val nonCoinNetWeight = parsedItems.filterNot { it.isStandardCoinItem() }.sumOf { it.netWeight }
                                if (nonCoinGrossWeight > 0.0001 || nonCoinNetWeight > 0.0001 || totalStdCoinCount == 0) {
                                    DetailRow("مجموع وزن ناخالص:", "${PersianFormatters.formatWeight(nonCoinGrossWeight)} گرم")
                                    if (nonCoinStoneWeight > 0) {
                                        DetailRow("مجموع کسر سنگ/متعلقات:", "- ${PersianFormatters.formatWeight(nonCoinStoneWeight)} گرم", valueColor = Color(0xFFEF4444))
                                    }
                                    DetailRow("مجموع وزن خالص طلاها:", "${PersianFormatters.formatWeight(nonCoinNetWeight)} گرم", valueColor = EmeraldGlow, isBold = true)
                                }
                                if (totalStdCoinCount > 0) {
                                    DetailRow(
                                        "مجموع تعداد مسکوکات:",
                                        "${PersianFormatters.toPersianDigits(totalStdCoinCount.toString())} عدد سکه",
                                        valueColor = EmeraldGlow,
                                        isBold = true
                                    )
                                }
                                if (invoice.wageAmount > 0) {
                                    DetailRow("مجموع اجرت ساخت:", "${PersianFormatters.formatCurrency(invoice.wageAmount)} تومان")
                                }
                                if (invoice.profitAmount > 0) {
                                    DetailRow("مجموع سود فروشگاه:", "${PersianFormatters.formatCurrency(invoice.profitAmount)} تومان")
                                }
                                if (invoice.taxAmount > 0) {
                                    DetailRow("مجموع مالیات ارزش افزوده:", "${PersianFormatters.formatCurrency(invoice.taxAmount)} تومان")
                                }
                                if (invoice.accessoriesPrice > 0) {
                                    DetailRow("مجموع هزینه متعلقات:", "+ ${PersianFormatters.formatCurrency(invoice.accessoriesPrice)} تومان", valueColor = CyanAccent)
                                }
                                if (invoice.discountAmount > 0) {
                                    DetailRow("مجموع تخفیفات:", "- ${PersianFormatters.formatCurrency(invoice.discountAmount)} تومان", valueColor = Color(0xFFEF4444), isBold = true)
                                }
                                DetailRow("مبلغ کل اقلام:", "${PersianFormatters.formatCurrency(invoice.finalPrice)} تومان", valueColor = GoldPrimary, isBold = true)
                                if (invoice.isVoided && returnBreakdown != null) {
                                    HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp, modifier = Modifier.padding(vertical = 3.dp))
                                    DetailRow(
                                        "کسر وزن خالص مرجوعی:",
                                        "- ${PersianFormatters.formatWeight(returnBreakdown.returnedNetWeight)} گرم",
                                        valueColor = Color(0xFFEF4444),
                                        isBold = true
                                    )
                                    DetailRow(
                                        "مبلغ کسر شده بابت مرجوعی:",
                                        "- ${PersianFormatters.formatCurrency(returnBreakdown.returnedAmount)} تومان",
                                        valueColor = Color(0xFFEF4444),
                                        isExtraBold = true
                                    )
                                    if (returnBreakdown.isPartial) {
                                        DetailRow(
                                            "وزن خالص باقی‌مانده خریدار:",
                                            "${PersianFormatters.formatWeight(returnBreakdown.remainingNetWeight)} گرم",
                                            valueColor = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                                            isBold = true
                                        )
                                        DetailRow(
                                            "مبلغ باقی‌مانده نزد خریدار:",
                                            "${PersianFormatters.formatCurrency(returnBreakdown.remainingAmount)} تومان",
                                            valueColor = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                                            isBold = true
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Breakdown Calculation Card (تک قلمی سنتی)
                    val isSingleReturned = invoice.isVoided
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSingleReturned) Color(0xFFEF4444).copy(alpha = 0.09f)
                                else colors.cardBackground
                            )
                            .border(
                                width = if (isSingleReturned) 1.5.dp else 1.dp,
                                color = if (isSingleReturned) Color(0xFFEF4444) else colors.cardBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "ریز محاسبات قیمت طلا:",
                                    color = if (isSingleReturned) Color(0xFFEF4444) else colors.textSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                if (isSingleReturned) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFFEF4444),
                                        shadowElevation = 1.dp
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AssignmentReturn,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = "مرجوع‌شده به انبار ↩",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Black,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp, modifier = Modifier.padding(vertical = 2.dp))

                            val parsedSingleType = InvoiceGoldItem.parseGoldType(invoice.goldType, invoice.itemTitle)
                            val isLegacyStdCoin = parsedSingleType == GoldType.COIN &&
                                invoice.netGoldWeight <= 0.0001 &&
                                !invoice.itemTitle.contains("پارسیان")
                            if (isLegacyStdCoin) {
                                val legacyCoinsCount = invoice.grossWeight.toInt().coerceAtLeast(1)
                                DetailRow("تعداد سکه:", "${PersianFormatters.toPersianDigits(legacyCoinsCount.toString())} عدد", valueColor = EmeraldGlow, isBold = true)
                                DetailRow("قیمت واحد سکه:", "${PersianFormatters.formatCurrency(invoice.pricePerGram)} تومان")
                            } else {
                                DetailRow("وزن ناخالص:", "${PersianFormatters.formatWeight(invoice.grossWeight)} گرم")
                                if (invoice.stoneDeductionWeight > 0) {
                                    DetailRow("کسر متعلقات/سنگ:", "- ${PersianFormatters.formatWeight(invoice.stoneDeductionWeight)} گرم", valueColor = Color(0xFFEF4444))
                                }
                                DetailRow("وزن خالص طلا:", "${PersianFormatters.formatWeight(invoice.netGoldWeight)} گرم", valueColor = EmeraldGlow, isBold = true)
                                val singleRateLabel = if (invoice.carat > 0 && invoice.carat != 750) {
                                    "نرخ مبنای هر گرم (${PersianFormatters.toPersianDigits(invoice.carat.toString())} عیار):"
                                } else {
                                    "نرخ هر گرم ۱۸ عیار:"
                                }
                                DetailRow(singleRateLabel, "${PersianFormatters.formatCurrency(invoice.pricePerGram)} تومان")
                            }
                            if (invoice.wagePercent > 0 || invoice.wageAmount > 0) {
                                DetailRow("اجرت ساخت (${PersianFormatters.formatPercent(invoice.wagePercent)}):", "${PersianFormatters.formatCurrency(invoice.wageAmount)} تومان")
                            }
                            if (invoice.profitPercent > 0 || invoice.profitAmount > 0) {
                                DetailRow("سود فروشگاه (${PersianFormatters.formatPercent(invoice.profitPercent)}):", "${PersianFormatters.formatCurrency(invoice.profitAmount)} تومان")
                            }
                            if (invoice.taxPercent > 0 || invoice.taxAmount > 0) {
                                DetailRow("مالیات ارزش افزوده (${PersianFormatters.formatPercent(invoice.taxPercent)}):", "${PersianFormatters.formatCurrency(invoice.taxAmount)} تومان")
                            }
                            if (invoice.accessoriesPrice > 0) {
                                DetailRow("هزینه سنگ/چرم/متعلقات:", "+ ${PersianFormatters.formatCurrency(invoice.accessoriesPrice)} تومان", valueColor = CyanAccent)
                            }
                            if (invoice.discountAmount > 0) {
                                DetailRow("تخفیف به مشتری:", "- ${PersianFormatters.formatCurrency(invoice.discountAmount)} تومان", valueColor = Color(0xFFEF4444), isBold = true)
                            }
                            if (invoice.isVoided && returnBreakdown != null) {
                                HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp, modifier = Modifier.padding(vertical = 2.dp))
                                DetailRow("کسر وزن خالص مرجوعی:", "- ${PersianFormatters.formatWeight(returnBreakdown.returnedNetWeight)} گرم", valueColor = Color(0xFFEF4444), isBold = true)
                                DetailRow("مبلغ کسر شده بابت مرجوعی:", "- ${PersianFormatters.formatCurrency(returnBreakdown.returnedAmount)} تومان", valueColor = Color(0xFFEF4444), isExtraBold = true)
                            }
                        }
                    }
                }

                // Payment Status Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardBackground)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "وضعیت پرداخت و تسویه:",
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp, modifier = Modifier.padding(vertical = 2.dp))

                        DetailRow("مبلغ کل فاکتور:", "${PersianFormatters.formatCurrency(invoice.finalPrice)} تومان", valueColor = GoldPrimary, isBold = true)
                        DetailRow("روش تسویه:", when (invoice.paymentMethod) {
                            "STORE_CREDIT" -> "تسویه کامل با اعتبار خرید"
                            "COMBINED" -> "ترکیبی (نقد / کارتخوان / واریزی)"
                            "POS" -> "کارتخوان"
                            "INSTALLMENT" -> "اقساطی"
                            "DEPOSIT" -> "واریزی به حساب"
                            "THIRD_PARTY" -> "واریز شخص ثالث"
                            "BANK_TRANSFER" -> "انتقال بانکی"
                            else -> "نقدی"
                        })
                        if (invoice.appliedCreditAmount > 0L) {
                            val netCashPaid = (invoice.paidAmount - invoice.appliedCreditAmount).coerceAtLeast(0L)
                            DetailRow(
                                "اعتبار خرید کسرشده (به نرخ روز):",
                                "- ${PersianFormatters.formatCurrency(invoice.appliedCreditAmount)} تومان",
                                valueColor = CyanAccent,
                                isBold = true
                            )
                            if (netCashPaid > 0L) {
                                DetailRow(
                                    "پرداختی نقد/کارتخوان مشتری:",
                                    "${PersianFormatters.formatCurrency(netCashPaid)} تومان",
                                    valueColor = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                                    isBold = true
                                )
                            }
                            if (invoice.creditRefundToCustomerAmount > 0L) {
                                val refundMethodTitle = if (invoice.creditRefundToCustomerMethod == "CASH") "نقدی" else "واریز به حساب"
                                DetailRow(
                                    "مازاد اعتبار عودت‌داده‌شده ($refundMethodTitle):",
                                    "${PersianFormatters.formatCurrency(invoice.creditRefundToCustomerAmount)} تومان",
                                    valueColor = Color(0xFFF59E0B),
                                    isExtraBold = true
                                )
                                if (invoice.creditRefundToCustomerInfo.isNotBlank()) {
                                    DetailRow("جزئیات عودت مازاد:", invoice.creditRefundToCustomerInfo)
                                }
                            }
                        }
                        if (invoice.bankAccountInfo.isNotBlank()) {
                            DetailRow("جزئیات تسویه / حساب:", invoice.bankAccountInfo, valueColor = CyanAccent, isBold = true)
                        }
                        DetailRow("مبلغ کل تسویه‌شده:", "${PersianFormatters.formatCurrency(invoice.paidAmount)} تومان", valueColor = if (colors.isDark) EmeraldGlow else Color(0xFF047857), isExtraBold = true)
                        if (isUnsettled) {
                            DetailRow("مانده بدهی تسویه نشده:", "${PersianFormatters.formatCurrency(invoice.remainingAmount)} تومان", valueColor = Color(0xFFDC2626), isExtraBold = true)
                            if (invoice.dueDateShamsi.isNotBlank()) {
                                DetailRow("تاریخ سررسید:", PersianFormatters.toPersianDigits(invoice.dueDateShamsi), valueColor = CyanAccent, isBold = true)
                            }
                        }
                        DetailRow(
                            "وضعیت تسویه:",
                            when {
                                invoice.isVoided -> "باطل و مختومه"
                                isUnsettled -> "تسویه نشده"
                                else -> "تسویه کامل"
                            },
                            valueColor = when {
                                invoice.isVoided -> Color(0xFFEF4444)
                                isUnsettled -> Color(0xFFDC2626)
                                colors.isDark -> EmeraldGlow
                                else -> Color(0xFF047857)
                            },
                            isExtraBold = true
                        )
                        if (invoice.isVoided && returnBreakdown != null) {
                            val voidReceipt = remember(invoice.refundReceiptJson) {
                                com.example.data.model.RefundReceipt.fromJson(invoice.refundReceiptJson)
                            }
                            val isCreditVoid = voidReceipt?.isStoreCredit == true
                            val isDebtOffsetVoid = voidReceipt?.isDebtOffsetOnly == true
                            val offsetAmount = voidReceipt?.resolveDebtOffsetAmount(returnBreakdown.returnedAmount)
                                ?: (returnBreakdown.returnedAmount - invoice.paidAmount.coerceIn(0L, returnBreakdown.returnedAmount)).coerceAtLeast(0L)
                            val cashOrCreditAmt = voidReceipt?.refundAmount?.coerceAtLeast(0L)
                                ?: invoice.paidAmount.coerceIn(0L, returnBreakdown.returnedAmount)

                            HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp, modifier = Modifier.padding(vertical = 2.dp))
                            when {
                                isDebtOffsetVoid -> {
                                    DetailRow(
                                        "تهاتر با مانده بدهی (بدون خروج وجه):",
                                        "${PersianFormatters.formatCurrency(offsetAmount)} تومان",
                                        valueColor = Color(0xFF6366F1),
                                        isExtraBold = true
                                    )
                                }
                                isCreditVoid -> {
                                    if (cashOrCreditAmt > 0L) {
                                        DetailRow(
                                            "اعتبار خرید ثبت‌شده (مرجوعی):",
                                            "${PersianFormatters.formatCurrency(cashOrCreditAmt)} تومان",
                                            valueColor = Color(0xFFF59E0B),
                                            isExtraBold = true
                                        )
                                    }
                                    if (offsetAmount > 0L) {
                                        DetailRow(
                                            "تهاتر با مانده بدهی فاکتور:",
                                            "${PersianFormatters.formatCurrency(offsetAmount)} تومان",
                                            valueColor = Color(0xFF6366F1),
                                            isBold = true
                                        )
                                    }
                                }
                                else -> {
                                    if (cashOrCreditAmt > 0L) {
                                        DetailRow(
                                            "مبلغ استرداد شده (مرجوعی):",
                                            "- ${PersianFormatters.formatCurrency(cashOrCreditAmt)} تومان",
                                            valueColor = Color(0xFFEF4444),
                                            isExtraBold = true
                                        )
                                    }
                                    if (offsetAmount > 0L) {
                                        DetailRow(
                                            "تهاتر با مانده بدهی فاکتور:",
                                            "${PersianFormatters.formatCurrency(offsetAmount)} تومان",
                                            valueColor = Color(0xFF6366F1),
                                            isBold = true
                                        )
                                    }
                                }
                            }
                            if (returnBreakdown.isPartial) {
                                DetailRow("ارزش اقلام مانده نزد خریدار:", "${PersianFormatters.formatCurrency(returnBreakdown.remainingAmount)} تومان", valueColor = if (colors.isDark) EmeraldGlow else Color(0xFF047857), isBold = true)
                            }
                        }
                    }
                }

                // جدول و وضعیت اقساط در صورت وجود
                val detailInstallments = remember(invoice.installmentsJson) {
                    InvoiceInstallment.listFromJson(invoice.installmentsJson)
                }
                if (detailInstallments.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.cardBackground)
                            .border(1.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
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
                                    Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = GoldLight, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "برنامه و جدول اقساط (${PersianFormatters.toPersianDigits(detailInstallments.size.toString())} قسط):",
                                        color = colors.textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                val paidCount = detailInstallments.count { it.isPaid }
                                Text(
                                    text = "${PersianFormatters.toPersianDigits(paidCount.toString())} از ${PersianFormatters.toPersianDigits(detailInstallments.size.toString())} تسویه شده",
                                    color = if (paidCount == detailInstallments.size) EmeraldGlow else CyanAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp)

                            detailInstallments.forEach { inst ->
                                val instDaysRem = remember(inst.dueDateShamsi) {
                                    if (inst.dueDateShamsi.isNotBlank()) PersianFormatters.calculateDaysRemainingToShamsiDate(inst.dueDateShamsi) else 0
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (inst.isPaid) EmeraldGlow.copy(alpha = 0.08f) else colors.cardElevated)
                                        .border(0.8.dp, if (inst.isPaid) EmeraldGlow.copy(alpha = 0.3f) else colors.cardBorder, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "قسط ${PersianFormatters.toPersianDigits(inst.installmentNumber.toString())}:",
                                                color = GoldLight,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${PersianFormatters.formatCurrency(inst.amount)} ت",
                                                color = colors.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "سررسید: ${PersianFormatters.toPersianDigits(inst.dueDateShamsi)}",
                                                color = colors.textSecondary,
                                                fontSize = 10.5.sp
                                            )
                                            if (!inst.isPaid && !invoice.isVoided) {
                                                Text(
                                                    text = when {
                                                        instDaysRem < 0 -> "(معوقه)"
                                                        instDaysRem == 0 -> "(امروز)"
                                                        else -> "(${PersianFormatters.toPersianDigits(instDaysRem.toString())} روز مانده)"
                                                    },
                                                    color = if (instDaysRem <= 0) Color(0xFFEF4444) else CyanAccent,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }

                                    if (inst.isPaid) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(EmeraldGlow.copy(alpha = 0.15f))
                                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = "تسویه شد ✓",
                                                color = EmeraldGlow,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else if (invoice.isVoided) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0xFFEF4444).copy(alpha = 0.14f))
                                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = "باطل‌شده",
                                                color = Color(0xFFEF4444),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (onEditInstallmentDate != null) {
                                                OutlinedButton(
                                                    onClick = { onEditInstallmentDate(inst) },
                                                    shape = RoundedCornerShape(6.dp),
                                                    border = androidx.compose.foundation.BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.5f)),
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(28.dp)
                                                ) {
                                                    Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = GoldLight, modifier = Modifier.size(13.dp))
                                                    Spacer(modifier = Modifier.width(2.dp))
                                                    Text(
                                                        text = "تغییر موعد",
                                                        color = GoldLight,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }

                                            if (onPaySingleInstallment != null) {
                                                Button(
                                                    onClick = { onPaySingleInstallment(inst) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGlow),
                                                    shape = RoundedCornerShape(6.dp),
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(28.dp)
                                                ) {
                                                    Text(
                                                        text = "تسویه این قسط",
                                                        color = Color.White,
                                                        fontSize = 10.5.sp,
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
                }

                if (invoice.notes.isNotBlank()) {
                    Text(
                        text = "یادداشت فاکتور: ${invoice.notes}",
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // منوی عملیات PDF و چاپ مستقیم فاکتور (قطع ISO B6)
                Box(modifier = Modifier.weight(1f)) {
                    Button(
                        onClick = { pdfDetailsMenuExpanded = true },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                            Text("چاپ و PDF", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(13.dp), tint = Color.White)
                        }
                    }

                    DropdownMenu(
                        expanded = pdfDetailsMenuExpanded,
                        onDismissRequest = { pdfDetailsMenuExpanded = false },
                        modifier = Modifier
                            .background(colors.cardBackground)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                    ) {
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
                                pdfDetailsMenuExpanded = false
                                onPrintPdf()
                            }
                        )

                        HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.6.dp)

                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = null,
                                        tint = EmeraldGlow,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Text(
                                        text = "اشتراک‌گذاری PDF",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }
                            },
                            onClick = {
                                pdfDetailsMenuExpanded = false
                                onSharePdf()
                            }
                        )
                    }
                }

                // دکمه واریزی در کنار اشتراک‌گذاری
                if (isUnsettled && onAddPayment != null) {
                    Button(
                        onClick = onAddPayment,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Text("+ واریزی", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }

                // دکمه تسویه حساب در کنار اشتراک‌گذاری
                if (isUnsettled && onMarkSettled != null) {
                    Button(
                        onClick = onMarkSettled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGlow),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Text("تسویه حساب", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        },
        containerColor = colors.cardElevated,
        shape = RoundedCornerShape(18.dp)
    )
}

@Composable
private fun DetailRow(
    title: String,
    value: String,
    valueColor: Color = LocalAppColors.current.textPrimary,
    isBold: Boolean = false,
    isExtraBold: Boolean = false
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = colors.textSecondary, fontSize = 11.5.sp)
        Text(
            text = value,
            color = valueColor,
            fontSize = if (isExtraBold) 12.5.sp else 12.sp,
            fontWeight = when {
                isExtraBold -> FontWeight.ExtraBold
                isBold -> FontWeight.Bold
                else -> FontWeight.Medium
            }
        )
    }
}

@Composable
private fun AddPaymentDialog(
    invoice: SalesInvoiceEntity,
    onDismiss: () -> Unit,
    onConfirmPayment: (amount: Long, paymentMethod: String, bankAccountInfo: String) -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }
    var justFocused by remember { mutableStateOf(false) }
    var inputAmount by remember { mutableStateOf("") }

    // روش پرداخت: کارتخوان (پیش‌فرض)، واریزی، نقدی
    var selectedPaymentType by remember { mutableStateOf("POS") }
    val posDevices = remember { SellerProfilePreferences.getPosDevices(context) }
    val bankAccounts = remember { SellerProfilePreferences.getBankAccounts(context) }

    var posEntries by remember(invoice.id, posDevices) {
        mutableStateOf(listOf(SalesPosPaymentEntry(selectedPosDevice = posDevices.firstOrNull())))
    }
    var depositEntries by remember(invoice.id, bankAccounts) {
        mutableStateOf(listOf(SalesDepositPaymentEntry(selectedBankAccount = bankAccounts.firstOrNull())))
    }

    val maxPayable = remember(invoice.finalPrice, invoice.paidAmount, invoice.remainingAmount) {
        minOf(
            invoice.remainingAmount.coerceAtLeast(0L),
            (invoice.finalPrice - invoice.paidAmount).coerceAtLeast(0L)
        ).coerceAtLeast(0L)
    }

    val parsedAmount = remember(selectedPaymentType, inputAmount, posEntries, depositEntries) {
        when (selectedPaymentType) {
            "POS" -> posEntries.sumOf { PersianFormatters.parseToman(it.amount) }
            "DEPOSIT" -> depositEntries.sumOf { PersianFormatters.parseToman(it.amount) }
            else -> PersianFormatters.parseToman(inputAmount)
        }
    }
    val remainingToMax = (maxPayable - parsedAmount).coerceAtLeast(0L)
    val isOverLimit = parsedAmount > maxPayable

    var tfValue by remember(inputAmount) {
        mutableStateOf(TextFieldValue(text = inputAmount, selection = TextRange(inputAmount.length)))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(22.dp))
                Text("افزودن مبلغ واریزی به فاکتور", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = colors.textPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "فاکتور شماره «${invoice.invoiceNumber}» به نام «${invoice.customerName}»",
                    color = colors.textSecondary,
                    fontSize = 12.5.sp
                )

                // Current Summary Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardBackground)
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        DetailRow("مبلغ کل فاکتور:", "${PersianFormatters.formatCurrency(invoice.finalPrice)} تومان")
                        DetailRow("دریافتی تاکنون:", "${PersianFormatters.formatCurrency(invoice.paidAmount)} تومان", valueColor = EmeraldGlow)
                        DetailRow("مانده بدهی فعلی:", "${PersianFormatters.formatCurrency(invoice.remainingAmount)} تومان", valueColor = Color(0xFFEF4444), isBold = true)
                    }
                }

                // انتخاب نوع پرداخت: کارتخوان / واریزی / نقدی (پیش‌فرض کارتخوان)
                Text(
                    text = "نوع پرداخت وجه:",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaymentTypeChip(
                        title = "کارتخوان",
                        icon = Icons.Default.PointOfSale,
                        isSelected = selectedPaymentType == "POS",
                        onClick = { selectedPaymentType = "POS" },
                        modifier = Modifier.weight(1f)
                    )
                    PaymentTypeChip(
                        title = "واریزی",
                        icon = Icons.Default.AccountBalance,
                        isSelected = selectedPaymentType == "DEPOSIT",
                        onClick = { selectedPaymentType = "DEPOSIT" },
                        modifier = Modifier.weight(1f)
                    )
                    PaymentTypeChip(
                        title = "نقدی",
                        icon = Icons.Default.MonetizationOn,
                        isSelected = selectedPaymentType == "CASH",
                        onClick = { selectedPaymentType = "CASH" },
                        modifier = Modifier.weight(1f)
                    )
                }

                when (selectedPaymentType) {
                    "POS" -> {
                        MultiPosPaymentRows(
                            entries = posEntries,
                            onEntriesChange = { updated ->
                                posEntries = updated.ifEmpty {
                                    listOf(SalesPosPaymentEntry(selectedPosDevice = posDevices.firstOrNull()))
                                }
                            },
                            posDevices = posDevices,
                            isSingleAutoFullMode = false,
                            remainingDifference = remainingToMax,
                            autoFullAmount = maxPayable,
                            isPrepaymentMode = false,
                            showTrackingCode = false,
                            addButtonTestTag = "add_payment_pos_source_button"
                        )
                    }
                    "DEPOSIT" -> {
                        MultiDepositPaymentRows(
                            entries = depositEntries,
                            onEntriesChange = { updated ->
                                depositEntries = updated.ifEmpty {
                                    listOf(SalesDepositPaymentEntry(selectedBankAccount = bankAccounts.firstOrNull()))
                                }
                            },
                            bankAccounts = bankAccounts,
                            isSingleAutoFullMode = false,
                            remainingDifference = remainingToMax,
                            autoFullAmount = maxPayable,
                            isPrepaymentMode = false,
                            showDatePicker = false,
                            showThirdPartyToggle = true,
                            addButtonLabel = "افزودن واریز جدید +",
                            addButtonTestTag = "add_payment_deposit_source_button"
                        )
                    }
                    else -> {
                        // Input Field with thousand separator and highlight on focus
                        OutlinedTextField(
                            value = tfValue,
                            onValueChange = { newVal ->
                                val rawDigits = PersianFormatters.normalizeToEnglishDigits(newVal.text).replace(",", "").filter { it.isDigit() }
                                val num = rawDigits.toLongOrNull()
                                val formattedText = if (num != null && num > 0L) PersianFormatters.formatCurrency(num) else rawDigits

                                if (justFocused && newVal.text == inputAmount && inputAmount.isNotEmpty()) {
                                    tfValue = newVal.copy(selection = TextRange(0, inputAmount.length))
                                    justFocused = false
                                } else {
                                    justFocused = false
                                    inputAmount = formattedText
                                    tfValue = TextFieldValue(text = formattedText, selection = TextRange(formattedText.length))
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    val newlyFocused = focusState.isFocused && !isFocused
                                    isFocused = focusState.isFocused
                                    if (newlyFocused && inputAmount.isNotEmpty()) {
                                        justFocused = true
                                        tfValue = TextFieldValue(text = inputAmount, selection = TextRange(0, inputAmount.length))
                                    }
                                },
                            label = { Text("مبلغ نقدی جدید (تومان)") },
                            placeholder = { Text("مثلاً ۵۰,۰۰۰,۰۰۰") },
                            singleLine = true,
                            isError = isOverLimit,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = colors.cardBackground,
                                unfocusedContainerColor = colors.cardBackground,
                                errorContainerColor = colors.cardBackground,
                                focusedIndicatorColor = EmeraldGlow,
                                unfocusedIndicatorColor = colors.cardBorder,
                                errorIndicatorColor = Color(0xFFEF4444),
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                errorTextColor = Color(0xFFEF4444)
                            )
                        )
                    }
                }

                if (isOverLimit) {
                    Text(
                        text = "⛔ مجموع مبلغ واریزی (${PersianFormatters.formatCurrency(parsedAmount)} ت) نمی‌تواند بیشتر از مانده بدهی (${PersianFormatters.formatCurrency(maxPayable)} تومان) باشد.",
                        color = Color(0xFFEF4444),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else if (parsedAmount > 0L) {
                    val remainingAfter = (maxPayable - parsedAmount).coerceAtLeast(0L)
                    Text(
                        text = if (remainingAfter == 0L) "✅ این پرداخت (${PersianFormatters.formatCurrency(parsedAmount)} ت) باعث تسویه کامل فاکتور می‌شود."
                        else "مجموع پرداخت: ${PersianFormatters.formatCurrency(parsedAmount)} ت | مانده بدهی بعدی: ${PersianFormatters.formatCurrency(remainingAfter)} ت",
                        color = if (remainingAfter == 0L) EmeraldGlow else CyanAccent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Quick buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val half = maxPayable / 2L
                            val formattedHalf = PersianFormatters.formatCurrency(half)
                            when (selectedPaymentType) {
                                "POS" -> posEntries = listOf(posEntries.first().copy(amount = formattedHalf))
                                "DEPOSIT" -> depositEntries = listOf(depositEntries.first().copy(amount = formattedHalf))
                                else -> inputAmount = formattedHalf
                            }
                        },
                        enabled = maxPayable > 0L,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text("۵۰٪ بدهی", fontSize = 10.5.sp)
                    }
                    Button(
                        onClick = {
                            when (selectedPaymentType) {
                                "POS" -> {
                                    if (posEntries.size == 1) {
                                        posEntries = listOf(posEntries.first().copy(amount = PersianFormatters.formatCurrency(maxPayable)))
                                    } else if (remainingToMax > 0L) {
                                        val lastIdx = posEntries.lastIndex
                                        val lastVal = PersianFormatters.parseToman(posEntries[lastIdx].amount) + remainingToMax
                                        posEntries = posEntries.mapIndexed { idx, item ->
                                            if (idx == lastIdx) item.copy(amount = PersianFormatters.formatCurrency(lastVal)) else item
                                        }
                                    }
                                }
                                "DEPOSIT" -> {
                                    if (depositEntries.size == 1) {
                                        depositEntries = listOf(depositEntries.first().copy(amount = PersianFormatters.formatCurrency(maxPayable)))
                                    } else if (remainingToMax > 0L) {
                                        val lastIdx = depositEntries.lastIndex
                                        val lastVal = PersianFormatters.parseToman(depositEntries[lastIdx].amount) + remainingToMax
                                        depositEntries = depositEntries.mapIndexed { idx, item ->
                                            if (idx == lastIdx) item.copy(amount = PersianFormatters.formatCurrency(lastVal)) else item
                                        }
                                    }
                                }
                                else -> inputAmount = PersianFormatters.formatCurrency(maxPayable)
                            }
                        },
                        enabled = maxPayable > 0L,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGlow.copy(alpha = 0.2f), contentColor = EmeraldGlow),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text("تسویه کامل", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (parsedAmount > 0L && maxPayable > 0L && !isOverLimit) {
                        val bankInfo = when (selectedPaymentType) {
                            "POS" -> {
                                val positiveRows = posEntries.mapNotNull { entry ->
                                    val amt = PersianFormatters.parseToman(entry.amount)
                                    if (amt > 0L) entry to amt else null
                                }
                                positiveRows.joinToString(" + ") { (entry, amt) ->
                                    SalesPaymentEntryFormatter.formatPosEntryDetail(
                                        entry = entry,
                                        resolvedAmount = amt,
                                        fallbackDevice = posDevices.firstOrNull(),
                                        includeAmount = positiveRows.size > 1
                                    )
                                }
                            }
                            "DEPOSIT" -> {
                                val positiveRows = depositEntries.mapNotNull { entry ->
                                    val amt = PersianFormatters.parseToman(entry.amount)
                                    if (amt > 0L) entry to amt else null
                                }
                                positiveRows.joinToString(" + ") { (entry, amt) ->
                                    SalesPaymentEntryFormatter.formatDepositEntryDetail(
                                        entry = entry,
                                        resolvedAmount = amt,
                                        fallbackBank = bankAccounts.firstOrNull(),
                                        includeAmount = positiveRows.size > 1
                                    )
                                }
                            }
                            else -> ""
                        }
                        onConfirmPayment(parsedAmount, selectedPaymentType, bankInfo)
                    }
                },
                enabled = parsedAmount > 0L && maxPayable > 0L && !isOverLimit,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGlow),
                modifier = Modifier.testTag("confirm_add_payment_button")
            ) {
                Text("ثبت واریزی", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف", color = colors.textSecondary)
            }
        },
        containerColor = colors.cardElevated,
        shape = RoundedCornerShape(18.dp)
    )
}

@Composable
private fun PaymentTypeChip(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) EmeraldGlow.copy(alpha = 0.18f) else colors.cardBackground)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) EmeraldGlow else colors.cardBorder,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) EmeraldGlow else colors.textSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = title,
                color = if (isSelected) EmeraldGlow else colors.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun EditDueDateDialog(
    invoice: SalesInvoiceEntity,
    onDismiss: () -> Unit,
    onConfirmDueDate: (String, Long) -> Unit
) {
    val colors = LocalAppColors.current
    val todayJalali = remember { PersianFormatters.getShamsiDateDaysAgo(0) }

    // Initialize with current due date or today
    val initialDate = remember(invoice.dueDateShamsi) {
        val clean = PersianFormatters.normalizeToEnglishDigits(invoice.dueDateShamsi).replace("/", "").replace("-", "").trim()
        if (clean.length == 8) {
            val y = clean.substring(0, 4).toIntOrNull() ?: todayJalali.year
            val m = clean.substring(4, 6).toIntOrNull() ?: todayJalali.month
            val d = clean.substring(6, 8).toIntOrNull() ?: todayJalali.day
            Triple<Int, Int, Int>(y, m, d)
        } else {
            Triple<Int, Int, Int>(todayJalali.year, todayJalali.month, todayJalali.day)
        }
    }

    var selectedYear by remember { mutableStateOf<Int>(initialDate.first) }
    var selectedMonth by remember { mutableStateOf<Int>(initialDate.second) }
    var selectedDay by remember { mutableStateOf<Int>(initialDate.third) }

    val formattedDueDate = remember(selectedYear, selectedMonth, selectedDay) {
        String.format(Locale.US, "%04d/%02d/%02d", selectedYear, selectedMonth, selectedDay)
    }

    val daysRemaining = remember(formattedDueDate) {
        PersianFormatters.calculateDaysRemainingToShamsiDate(formattedDueDate)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(22.dp))
                Text("ویرایش تاریخ سررسید فاکتور", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = colors.textPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "فاکتور شماره «${invoice.invoiceNumber}» به نام «${invoice.customerName}»",
                    color = colors.textSecondary,
                    fontSize = 12.5.sp
                )

                // Quick selector buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("۷ روز" to 7, "۱۵ روز" to 15, "۱ ماه" to 30, "۲ ماه" to 60).forEach { (title, days) ->
                        OutlinedButton(
                            onClick = {
                                val targetShamsi = PersianFormatters.getShamsiDateDaysFromNow(days)
                                val clean = PersianFormatters.normalizeToEnglishDigits(targetShamsi).replace("/", "").trim()
                                if (clean.length == 8) {
                                    selectedYear = clean.substring(0, 4).toInt()
                                    selectedMonth = clean.substring(4, 6).toInt()
                                    selectedDay = clean.substring(6, 8).toInt()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp)
                        ) {
                            Text(title, fontSize = 10.5.sp)
                        }
                    }
                }

                // Spinners row: Year, Month, Day (RTL: Year on right, Day on left)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Year
                    val yearsList = (todayJalali.year..(todayJalali.year + 10)).toList()
                    ShamsiDateSpinner(
                        selectedValue = PersianFormatters.toPersianDigits(selectedYear.toString()),
                        items = yearsList.map { PersianFormatters.toPersianDigits(it.toString()) },
                        onItemSelected = { idx: Int -> selectedYear = yearsList[idx] },
                        modifier = Modifier.weight(1f)
                    )

                    // Month
                    val monthsList = (1..12).toList()
                    ShamsiDateSpinner(
                        selectedValue = PersianFormatters.getPersianMonthName(selectedMonth),
                        items = monthsList.map { PersianFormatters.getPersianMonthName(it) },
                        onItemSelected = { idx: Int -> selectedMonth = monthsList[idx] },
                        modifier = Modifier.weight(1.2f)
                    )

                    // Day
                    val maxDays = when (selectedMonth) {
                        in 1..6 -> 31
                        in 7..11 -> 30
                        12 -> 29
                        else -> 31
                    }
                    val daysList = (1..maxDays).toList()
                    if (selectedDay > maxDays) selectedDay = maxDays
                    ShamsiDateSpinner(
                        selectedValue = PersianFormatters.toPersianDigits(selectedDay.toString()),
                        items = daysList.map { PersianFormatters.toPersianDigits(it.toString()) },
                        onItemSelected = { idx: Int -> selectedDay = daysList[idx] },
                        modifier = Modifier.weight(0.9f)
                    )
                }

                Text(
                    text = if (daysRemaining > 0) "تاریخ جدید: ${PersianFormatters.toPersianDigits(formattedDueDate)} (${PersianFormatters.toPersianDigits(daysRemaining.toString())} روز دیگر)"
                    else "تاریخ سررسید تنظیم شد: ${PersianFormatters.toPersianDigits(formattedDueDate)}",
                    color = CyanAccent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val newTimestamp = if (daysRemaining > 0) PersianFormatters.getTimestampDaysFromNow(daysRemaining) else System.currentTimeMillis()
                    onConfirmDueDate(formattedDueDate, newTimestamp)
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
            ) {
                Text("ثبت سررسید جدید", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف", color = colors.textSecondary)
            }
        },
        containerColor = colors.cardElevated,
        shape = RoundedCornerShape(18.dp)
    )
}

@Composable
private fun EditInstallmentDueDateDialog(
    installmentNumber: Int,
    currentDueDateShamsi: String,
    customerName: String,
    onDismiss: () -> Unit,
    onConfirmDueDate: (String, Long) -> Unit
) {
    val colors = LocalAppColors.current
    val todayJalali = remember { PersianFormatters.getShamsiDateDaysAgo(0) }

    val initialDate = remember(currentDueDateShamsi) {
        val clean = PersianFormatters.normalizeToEnglishDigits(currentDueDateShamsi).replace("/", "").replace("-", "").trim()
        if (clean.length == 8) {
            val y = clean.substring(0, 4).toIntOrNull() ?: todayJalali.year
            val m = clean.substring(4, 6).toIntOrNull() ?: todayJalali.month
            val d = clean.substring(6, 8).toIntOrNull() ?: todayJalali.day
            Triple(y, m, d)
        } else {
            Triple(todayJalali.year, todayJalali.month, todayJalali.day)
        }
    }

    var selectedYear by remember { mutableStateOf(initialDate.first) }
    var selectedMonth by remember { mutableStateOf(initialDate.second) }
    var selectedDay by remember { mutableStateOf(initialDate.third) }

    val formattedDueDate = remember(selectedYear, selectedMonth, selectedDay) {
        String.format(Locale.US, "%04d/%02d/%02d", selectedYear, selectedMonth, selectedDay)
    }

    val daysRemaining = remember(formattedDueDate) {
        PersianFormatters.calculateDaysRemainingToShamsiDate(formattedDueDate)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = GoldLight, modifier = Modifier.size(22.dp))
                Text(
                    text = "ویرایش سررسید قسط ${PersianFormatters.toPersianDigits(installmentNumber.toString())}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = colors.textPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (customerName.isNotBlank()) {
                    Text(
                        text = "مشتری: $customerName",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }

                Text(
                    text = "انتخاب سریع فاصله زمانی:",
                    color = colors.textSecondary,
                    fontSize = 11.5.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("۷ روز" to 7, "۱۵ روز" to 15, "۱ ماه" to 30, "۴۵ روز" to 45, "۲ ماه" to 60).forEach { (title, days) ->
                        OutlinedButton(
                            onClick = {
                                val targetShamsi = PersianFormatters.getShamsiDateDaysFromNow(days)
                                val clean = PersianFormatters.normalizeToEnglishDigits(targetShamsi).replace("/", "").trim()
                                if (clean.length == 8) {
                                    selectedYear = clean.substring(0, 4).toInt()
                                    selectedMonth = clean.substring(4, 6).toInt()
                                    selectedDay = clean.substring(6, 8).toInt()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(title, fontSize = 10.5.sp, color = GoldLight, maxLines = 1)
                        }
                    }
                }

                Text(
                    text = "تنظیم دقیق سال، ماه و روز:",
                    color = colors.textSecondary,
                    fontSize = 11.5.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val yearsList = (todayJalali.year..(todayJalali.year + 10)).toList()
                    ShamsiDateSpinner(
                        selectedValue = PersianFormatters.toPersianDigits(selectedYear.toString()),
                        items = yearsList.map { PersianFormatters.toPersianDigits(it.toString()) },
                        onItemSelected = { idx: Int -> selectedYear = yearsList[idx] },
                        modifier = Modifier.weight(1f)
                    )

                    val monthsList = (1..12).toList()
                    ShamsiDateSpinner(
                        selectedValue = PersianFormatters.getPersianMonthName(selectedMonth),
                        items = monthsList.map { PersianFormatters.getPersianMonthName(it) },
                        onItemSelected = { idx: Int -> selectedMonth = monthsList[idx] },
                        modifier = Modifier.weight(1.2f)
                    )

                    val maxDays = when (selectedMonth) {
                        in 1..6 -> 31
                        in 7..11 -> 30
                        12 -> 29
                        else -> 31
                    }
                    val daysList = (1..maxDays).toList()
                    if (selectedDay > maxDays) selectedDay = maxDays
                    ShamsiDateSpinner(
                        selectedValue = PersianFormatters.toPersianDigits(selectedDay.toString()),
                        items = daysList.map { PersianFormatters.toPersianDigits(it.toString()) },
                        onItemSelected = { idx: Int -> selectedDay = daysList[idx] },
                        modifier = Modifier.weight(0.9f)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CyanAccent.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "سررسید جدید: ${PersianFormatters.toPersianDigits(formattedDueDate)} (${PersianFormatters.toPersianDigits(daysRemaining.coerceAtLeast(0).toString())} روز مانده)",
                        color = CyanAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val ts = if (daysRemaining > 0) PersianFormatters.getTimestampDaysFromNow(daysRemaining) else System.currentTimeMillis()
                    onConfirmDueDate(formattedDueDate, ts)
                },
                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
            ) {
                Text("ثبت تاریخ جدید قسط", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف", color = colors.textSecondary)
            }
        },
        containerColor = colors.cardElevated,
        shape = RoundedCornerShape(16.dp)
    )
}

@Composable
private fun ShamsiDateSpinner(
    selectedValue: String,
    items: List<String>,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    var expanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.cardBackground)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
            .clickable { expanded = true }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = selectedValue,
                color = colors.textPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = CyanAccent,
                modifier = Modifier.size(18.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(colors.cardElevated)
                .border(1.2.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                .padding(6.dp)
        ) {
            items.forEachIndexed { index, item ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            onItemSelected(index)
                            expanded = false
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = item,
                        color = colors.textPrimary,
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun PayInstallmentDialog(
    invoice: SalesInvoiceEntity,
    installment: InvoiceInstallment,
    onDismiss: () -> Unit,
    onConfirmPay: (paymentMethod: String, bankAccountInfo: String) -> Unit
) {
    val colors = LocalAppColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var selectedPaymentType by remember { mutableStateOf("POS") }

    val maxPayable = remember(invoice.finalPrice, invoice.paidAmount, invoice.remainingAmount) {
        minOf(
            invoice.remainingAmount.coerceAtLeast(0L),
            (invoice.finalPrice - invoice.paidAmount).coerceAtLeast(0L)
        ).coerceAtLeast(0L)
    }
    val effectivePayable = remember(installment.amount, maxPayable) {
        minOf(installment.amount, maxPayable).coerceAtLeast(0L)
    }

    val posDevices = remember { SellerProfilePreferences.getPosDevices(context) }
    val bankAccounts = remember { SellerProfilePreferences.getBankAccounts(context) }

    var posEntries by remember(installment.id, posDevices) {
        mutableStateOf(listOf(SalesPosPaymentEntry(selectedPosDevice = posDevices.firstOrNull())))
    }
    var depositEntries by remember(installment.id, bankAccounts) {
        mutableStateOf(listOf(SalesDepositPaymentEntry(selectedBankAccount = bankAccounts.firstOrNull())))
    }

    val isSinglePosAutoFull = selectedPaymentType == "POS" && posEntries.size == 1
    val isSingleDepositAutoFull = selectedPaymentType == "DEPOSIT" && depositEntries.size == 1

    val enteredSum = when (selectedPaymentType) {
        "POS" -> if (isSinglePosAutoFull) effectivePayable else posEntries.sumOf { PersianFormatters.parseToman(it.amount) }
        "DEPOSIT" -> if (isSingleDepositAutoFull) effectivePayable else depositEntries.sumOf { PersianFormatters.parseToman(it.amount) }
        else -> effectivePayable
    }
    val diff = effectivePayable - enteredSum
    val isMultiSplitBalanced = diff == 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(22.dp))
                Text(
                    text = "تسویه قسط شماره ${PersianFormatters.toPersianDigits(installment.installmentNumber.toString())}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    color = colors.textPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "فاکتور شماره «${PersianFormatters.toPersianDigits(invoice.invoiceNumber)}» به نام «${invoice.customerName}»",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardBackground)
                        .border(1.dp, GoldPrimary.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        DetailRow("شماره قسط:", "قسط ${PersianFormatters.toPersianDigits(installment.installmentNumber.toString())}", valueColor = GoldLight, isBold = true)
                        DetailRow("مبلغ قابل پرداخت:", "${PersianFormatters.formatCurrency(effectivePayable)} تومان", valueColor = EmeraldGlow, isBold = true)
                        DetailRow("موعد سررسید:", PersianFormatters.toPersianDigits(installment.dueDateShamsi), valueColor = CyanAccent)
                    }
                }

                if (effectivePayable < installment.amount) {
                    Text(
                        text = "ℹ️ به‌دلیل واریزی‌های قبلی روی فاکتور، سقف قابل دریافت برای تسویه این قسط و بستن باقیمانده بدهی ${PersianFormatters.formatCurrency(effectivePayable)} تومان است.",
                        color = CyanAccent,
                        fontSize = 11.sp
                    )
                }

                Text(
                    text = "روش دریافت وجه قسط (امکان ثبت چند کارتخوان یا واریز):",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaymentTypeChip(
                        title = "کارتخوان",
                        icon = Icons.Default.PointOfSale,
                        isSelected = selectedPaymentType == "POS",
                        onClick = { selectedPaymentType = "POS" },
                        modifier = Modifier.weight(1f)
                    )
                    PaymentTypeChip(
                        title = "واریزی",
                        icon = Icons.Default.AccountBalance,
                        isSelected = selectedPaymentType == "DEPOSIT",
                        onClick = { selectedPaymentType = "DEPOSIT" },
                        modifier = Modifier.weight(1f)
                    )
                    PaymentTypeChip(
                        title = "نقدی",
                        icon = Icons.Default.MonetizationOn,
                        isSelected = selectedPaymentType == "CASH",
                        onClick = { selectedPaymentType = "CASH" },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (selectedPaymentType == "POS") {
                    MultiPosPaymentRows(
                        entries = posEntries,
                        onEntriesChange = { updated ->
                            posEntries = updated.ifEmpty {
                                listOf(SalesPosPaymentEntry(selectedPosDevice = posDevices.firstOrNull()))
                            }
                        },
                        posDevices = posDevices,
                        isSingleAutoFullMode = isSinglePosAutoFull,
                        remainingDifference = diff,
                        autoFullAmount = effectivePayable,
                        isPrepaymentMode = false,
                        showTrackingCode = false,
                        addButtonTestTag = "pay_installment_add_pos_source_button"
                    )
                }

                if (selectedPaymentType == "DEPOSIT") {
                    MultiDepositPaymentRows(
                        entries = depositEntries,
                        onEntriesChange = { updated ->
                            depositEntries = updated.ifEmpty {
                                listOf(SalesDepositPaymentEntry(selectedBankAccount = bankAccounts.firstOrNull()))
                            }
                        },
                        bankAccounts = bankAccounts,
                        isSingleAutoFullMode = isSingleDepositAutoFull,
                        remainingDifference = diff,
                        autoFullAmount = effectivePayable,
                        isPrepaymentMode = false,
                        showDatePicker = false,
                        showThirdPartyToggle = true,
                        addButtonLabel = "افزودن واریز جدید +",
                        addButtonTestTag = "pay_installment_add_deposit_source_button"
                    )
                }

                if ((selectedPaymentType == "POS" && !isSinglePosAutoFull) ||
                    (selectedPaymentType == "DEPOSIT" && !isSingleDepositAutoFull)
                ) {
                    val statusColor = if (isMultiSplitBalanced) EmeraldGlow else if (diff > 0L) Color(0xFFD97706) else Color(0xFFEF4444)
                    val statusText = when {
                        isMultiSplitBalanced -> "✓ مجموع مبالغ واردشده دقیقاً برابر با مبلغ قسط است."
                        diff > 0L -> "کسری تا مبلغ قسط: ${PersianFormatters.formatCurrency(diff)} تومان"
                        else -> "مبلغ واردشده ${PersianFormatters.formatCurrency(-diff)} تومان بیشتر از مبلغ قسط است."
                    }
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bankInfo = when (selectedPaymentType) {
                        "POS" -> {
                            val resolved = if (isSinglePosAutoFull) {
                                listOf(posEntries.first() to effectivePayable)
                            } else {
                                posEntries.mapNotNull { entry ->
                                    val amt = PersianFormatters.parseToman(entry.amount)
                                    if (amt > 0L) entry to amt else null
                                }
                            }
                            resolved.joinToString(" + ") { (entry, amt) ->
                                SalesPaymentEntryFormatter.formatPosEntryDetail(
                                    entry = entry,
                                    resolvedAmount = amt,
                                    fallbackDevice = posDevices.firstOrNull(),
                                    includeAmount = resolved.size > 1
                                )
                            }
                        }
                        "DEPOSIT" -> {
                            val resolved = if (isSingleDepositAutoFull) {
                                listOf(depositEntries.first() to effectivePayable)
                            } else {
                                depositEntries.mapNotNull { entry ->
                                    val amt = PersianFormatters.parseToman(entry.amount)
                                    if (amt > 0L) entry to amt else null
                                }
                            }
                            resolved.joinToString(" + ") { (entry, amt) ->
                                SalesPaymentEntryFormatter.formatDepositEntryDetail(
                                    entry = entry,
                                    resolvedAmount = amt,
                                    fallbackBank = bankAccounts.firstOrNull(),
                                    includeAmount = resolved.size > 1
                                )
                            }
                        }
                        else -> "نقدی"
                    }
                    onConfirmPay(selectedPaymentType, bankInfo)
                },
                enabled = effectivePayable > 0L && isMultiSplitBalanced,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGlow),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("confirm_pay_installment_button")
            ) {
                Text("تایید و تسویه قسط", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف", color = colors.textSecondary, fontSize = 13.sp)
            }
        },
        containerColor = colors.cardElevated,
        shape = RoundedCornerShape(16.dp)
    )
}
