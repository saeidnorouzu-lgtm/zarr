package com.example.ui.viewmodel

import androidx.compose.runtime.Immutable
import com.example.data.db.CalculationEntity
import com.example.data.model.AdvertiseItem
import com.example.data.model.CoinType
import com.example.data.model.GoldCalculationResult
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.MarketItem
import com.example.data.model.NavigationTab

/**
 * وضعیت ماشین حالت راه‌اندازی برنامه و کنترل سازگاری نسخه دیتابیس (PERF-14).
 * پیش از رسیدن به Ready هیچ کوئری Room یا سرویس پس‌زمینه مرتبط با دیتابیس اجرا نمی‌شود.
 */
sealed interface StartupState {
    data object Initializing : StartupState
    data object Ready : StartupState
    data class DowngradeBlocked(
        val onDiskVersion: Int,
        val appVersion: Int
    ) : StartupState
    data class Error(val message: String) : StartupState
}

@Immutable
data class ThemeUiState(
    val isDarkTheme: Boolean = false,
    val isGlassCardsEnabled: Boolean = false,
    val wallpaperPresetId: String = "default",
    val customWallpaperUri: String? = null
)

@Immutable
data class HomeChromeUiSlice(
    val selectedTab: NavigationTab = NavigationTab.HOME,
    val isSellerMode: Boolean = false,
    val invoiceMode: InvoiceMode = InvoiceMode.SELL,
    val invoiceGoldItemsCount: Int = 0,
    val activeAdvertise: AdvertiseItem? = null,
    val isAdvertiseVisible: Boolean = false,
    val isUpdateAvailable: Boolean = false,
    val remoteVersionText: String? = null,
    val updateUrl: String = "https://cafebazaar.ir/app/appinventor.ai_info.gold",
    val showRatingDialog: Boolean = false,
    val isWalletBiometricEnabled: Boolean = false,
    val showWelcomeDialog: Boolean = false,
    val pendingProtectedWalletOpen: Boolean = false,
    val outOfStockAlertMessage: String? = null,
    val showDuplicateAssetConfirmDialog: Boolean = false,
    val pendingAssetToSave: CalculationEntity? = null
)

@Immutable
data class CalcInputUiSlice(
    val isSellerMode: Boolean = false,
    val invoiceMode: InvoiceMode = InvoiceMode.SELL,
    val goldType: GoldType = GoldType.GOLD_18K,
    val selectedCoinType: CoinType = CoinType.EMAMI,
    val isGoldTypeDropdownOpen: Boolean = false,
    val isCoinTypeDropdownOpen: Boolean = false,
    val goldPriceInput: String = "23100000",
    val mesghalPriceInput: String = "",
    val weightInput: String = "13",
    val ingotUnitWeightInput: String = "1.0",
    val parsianUnitWeightInput: String = "1.0",
    val quantityInput: String = "1",
    val wagePercentInput: String = "8",
    val profitPercentInput: String = "7",
    val taxPercentInput: String = "0",
    val stoneDeductionInput: String = "",
    val accessoriesPriceInput: String = "",
    val discountAmountInput: String = "",
    val carat: Int = 750,
    val caratInput: String = "750",
    val assayNumberInput: String = "",
    val invoiceItemTitleInput: String = "طلای ۱۸ عیار",
    val scannedBarcode: String? = null,
    val result: GoldCalculationResult? = null,
    val invoiceGoldItems: List<InvoiceGoldItem> = emptyList(),
    val isAnyBottomSheetOpen: Boolean = false
)

@Immutable
data class CalcResultUiSlice(
    val result: GoldCalculationResult? = null,
    val isSellerMode: Boolean = false,
    val invoiceMode: InvoiceMode = InvoiceMode.SELL,
    val invoiceGoldItemsCount: Int = 0,
    val invoiceGoldItems: List<InvoiceGoldItem> = emptyList()
)

@Immutable
data class MarketDashboardUiSlice(
    val marketItems: List<MarketItem> = emptyList(),
    val marketSearchQuery: String = "",
    val selectedMarketCategoryFilter: String = "همه",
    val isMarketUpdating: Boolean = false,
    val isNetworkConnected: Boolean = true,
    val isMarketLive: Boolean = false,
    val lastMarketUpdateTime: String = "",
    val lastMarketUpdateDateLabel: String = "",
    val hasCachedMarketPrices: Boolean = false,
    val isShowMarketItemIllustrations: Boolean = false,
    val isAnyBottomSheetOpen: Boolean = false
)

@Immutable
data class HomeSheetFlagsSlice(
    val isDetailsSheetOpen: Boolean = false,
    val isHistoryOpen: Boolean = false,
    val isChartOpen: Boolean = false,
    val isMarketStatusOpen: Boolean = false,
    val isBankCalculatorOpen: Boolean = false,
    val isScannerOpen: Boolean = false,
    val isCurrencyConvertOpen: Boolean = false,
    val isWalletOpen: Boolean = false,
    val isProfileOpen: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val isYieldCalculatorOpen: Boolean = false,
    val isPredictionSheetOpen: Boolean = false,
    val isAlertsSheetOpen: Boolean = false,
    val isChatSheetOpen: Boolean = false,
    val isNewsSheetOpen: Boolean = false,
    val isEconomicCalendarOpen: Boolean = false,
    val isLearningIdeasOpen: Boolean = false,
    val isHelpGuideOpen: Boolean = false,
    val isContactUsOpen: Boolean = false,
    val isIssueInvoiceSheetOpen: Boolean = false,
    val isSellerInvoicesSheetOpen: Boolean = false,
    val isCustomersSheetOpen: Boolean = false,
    val isInventorySheetOpen: Boolean = false,
    val isChequeManagementOpen: Boolean = false,
    val isDirectGoldBalanceDialogOpen: Boolean = false,
    val isDirectSalesReportDialogOpen: Boolean = false,
    val preSelectedAlertSymbolKey: String? = null,
    val selectedPredictionSymbol: String = "bitcoin",
    val selectedMarketItemForChart: MarketItem? = null
) {
    val isAnySheetOpen: Boolean
        get() = isDetailsSheetOpen ||
            isHistoryOpen ||
            isChartOpen ||
            isMarketStatusOpen ||
            isBankCalculatorOpen ||
            isScannerOpen ||
            isCurrencyConvertOpen ||
            isWalletOpen ||
            isProfileOpen ||
            isSettingsOpen ||
            isYieldCalculatorOpen ||
            isPredictionSheetOpen ||
            isAlertsSheetOpen ||
            isChatSheetOpen ||
            isNewsSheetOpen ||
            isEconomicCalendarOpen ||
            isLearningIdeasOpen ||
            isHelpGuideOpen ||
            isContactUsOpen ||
            isIssueInvoiceSheetOpen ||
            isSellerInvoicesSheetOpen ||
            isCustomersSheetOpen ||
            isInventorySheetOpen ||
            isChequeManagementOpen ||
            isDirectGoldBalanceDialogOpen ||
            isDirectSalesReportDialogOpen
}

@Immutable
sealed interface DailyStoreSummaryLoadState {
    @Immutable
    data object Loading : DailyStoreSummaryLoadState

    @Immutable
    data class Ready(
        val salesWeightGrams: Double,
        val salesAmountToman: Long,
        val purchaseWeightGrams: Double,
        val purchaseAmountToman: Long,
        val netProfitOrLossToman: Long,
        val upcomingChequesCount: Int,
        val dayStartMillis: Long
    ) : DailyStoreSummaryLoadState

    @Immutable
    data class Error(
        val message: String = "خطا در بارگذاری خلاصه روزانه"
    ) : DailyStoreSummaryLoadState
}

@Immutable
data class DailyStoreSummaryUiState(
    val loadState: DailyStoreSummaryLoadState = DailyStoreSummaryLoadState.Loading,
    val isNumbersHidden: Boolean = false
)

fun CalculatorUiState.toThemeUiState(): ThemeUiState = ThemeUiState(
    isDarkTheme = isDarkTheme,
    isGlassCardsEnabled = isGlassCardsEnabled,
    wallpaperPresetId = wallpaperPresetId,
    customWallpaperUri = customWallpaperUri
)

fun CalculatorUiState.toHomeChromeUiSlice(): HomeChromeUiSlice = HomeChromeUiSlice(
    selectedTab = selectedTab,
    isSellerMode = isSellerMode,
    invoiceMode = invoiceMode,
    invoiceGoldItemsCount = invoiceGoldItems.size,
    activeAdvertise = activeAdvertise,
    isAdvertiseVisible = isAdvertiseVisible,
    isUpdateAvailable = isUpdateAvailable,
    remoteVersionText = remoteVersionText,
    updateUrl = updateUrl,
    showRatingDialog = showRatingDialog,
    isWalletBiometricEnabled = isWalletBiometricEnabled,
    showWelcomeDialog = showWelcomeDialog,
    pendingProtectedWalletOpen = pendingProtectedWalletOpen,
    outOfStockAlertMessage = outOfStockAlertMessage,
    showDuplicateAssetConfirmDialog = showDuplicateAssetConfirmDialog,
    pendingAssetToSave = pendingAssetToSave
)

fun CalculatorUiState.toCalcInputUiSlice(): CalcInputUiSlice = CalcInputUiSlice(
    isSellerMode = isSellerMode,
    invoiceMode = invoiceMode,
    goldType = goldType,
    selectedCoinType = selectedCoinType,
    isGoldTypeDropdownOpen = isGoldTypeDropdownOpen,
    isCoinTypeDropdownOpen = isCoinTypeDropdownOpen,
    goldPriceInput = goldPriceInput,
    mesghalPriceInput = mesghalPriceInput,
    weightInput = weightInput,
    ingotUnitWeightInput = ingotUnitWeightInput,
    parsianUnitWeightInput = parsianUnitWeightInput,
    quantityInput = quantityInput,
    wagePercentInput = wagePercentInput,
    profitPercentInput = profitPercentInput,
    taxPercentInput = taxPercentInput,
    stoneDeductionInput = stoneDeductionInput,
    accessoriesPriceInput = accessoriesPriceInput,
    discountAmountInput = discountAmountInput,
    carat = carat,
    caratInput = caratInput,
    assayNumberInput = assayNumberInput,
    invoiceItemTitleInput = invoiceItemTitleInput,
    scannedBarcode = scannedBarcode,
    result = result,
    invoiceGoldItems = invoiceGoldItems,
    isAnyBottomSheetOpen = isAnyBottomSheetOpen
)

fun CalculatorUiState.toCalcResultUiSlice(): CalcResultUiSlice = CalcResultUiSlice(
    result = result,
    isSellerMode = isSellerMode,
    invoiceMode = invoiceMode,
    invoiceGoldItemsCount = invoiceGoldItems.size,
    invoiceGoldItems = invoiceGoldItems
)

fun CalculatorUiState.toMarketDashboardUiSlice(): MarketDashboardUiSlice = MarketDashboardUiSlice(
    marketItems = marketItems,
    marketSearchQuery = marketSearchQuery,
    selectedMarketCategoryFilter = selectedMarketCategoryFilter,
    isMarketUpdating = isMarketUpdating,
    isNetworkConnected = isNetworkConnected,
    isMarketLive = isMarketLive,
    lastMarketUpdateTime = lastMarketUpdateTime,
    lastMarketUpdateDateLabel = lastMarketUpdateDateLabel,
    hasCachedMarketPrices = hasCachedMarketPrices,
    isShowMarketItemIllustrations = isShowMarketItemIllustrations,
    isAnyBottomSheetOpen = isAnyBottomSheetOpen
)

fun CalculatorUiState.toHomeSheetFlagsSlice(): HomeSheetFlagsSlice = HomeSheetFlagsSlice(
    isDetailsSheetOpen = isDetailsSheetOpen,
    isHistoryOpen = isHistoryOpen,
    isChartOpen = isChartOpen,
    isMarketStatusOpen = isMarketStatusOpen,
    isBankCalculatorOpen = isBankCalculatorOpen,
    isScannerOpen = isScannerOpen,
    isCurrencyConvertOpen = isCurrencyConvertOpen,
    isWalletOpen = isWalletOpen,
    isProfileOpen = isProfileOpen,
    isSettingsOpen = isSettingsOpen,
    isYieldCalculatorOpen = isYieldCalculatorOpen,
    isPredictionSheetOpen = isPredictionSheetOpen,
    isAlertsSheetOpen = isAlertsSheetOpen,
    isChatSheetOpen = isChatSheetOpen,
    isNewsSheetOpen = isNewsSheetOpen,
    isEconomicCalendarOpen = isEconomicCalendarOpen,
    isLearningIdeasOpen = isLearningIdeasOpen,
    isHelpGuideOpen = isHelpGuideOpen,
    isContactUsOpen = isContactUsOpen,
    isIssueInvoiceSheetOpen = isIssueInvoiceSheetOpen,
    isSellerInvoicesSheetOpen = isSellerInvoicesSheetOpen,
    isCustomersSheetOpen = isCustomersSheetOpen,
    isInventorySheetOpen = isInventorySheetOpen,
    isChequeManagementOpen = isChequeManagementOpen,
    isDirectGoldBalanceDialogOpen = isDirectGoldBalanceDialogOpen,
    isDirectSalesReportDialogOpen = isDirectSalesReportDialogOpen,
    preSelectedAlertSymbolKey = preSelectedAlertSymbolKey,
    selectedPredictionSymbol = selectedPredictionSymbol,
    selectedMarketItemForChart = selectedMarketItemForChart
)
