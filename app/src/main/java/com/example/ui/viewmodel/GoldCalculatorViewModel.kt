package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.example.data.alert.PriceAlertManager
import com.example.data.api.AdvertiseApiClient
import com.example.data.api.EconomicCalendarApiClient
import com.example.data.api.GoldChartApiClient
import com.example.data.api.ZarAfzarAssetsApiClient
import com.example.data.api.ZarAfzarBackupResult
import com.example.data.api.ZarAfzarRemoteAsset
import com.example.data.api.ZarAfzarRestoreResult
import com.example.data.api.ZarAfzarUser
import com.example.data.db.AppDatabase
import com.example.data.db.BankCalculatorEntity
import com.example.data.db.CalculationEntity
import com.example.data.db.GoldSpecsDao
import com.example.data.db.GoldSpecsEntity
import com.example.data.db.MarketPriceEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.YieldCalculatorEntity
import com.example.data.db.ChequeEntity
import com.example.data.alert.ChequeReminderManager
import com.example.data.model.AdvertiseItem
import com.example.data.model.CoinType
import com.example.data.model.GoldCalculationInput
import com.example.data.model.GoldCalculationResult
import com.example.data.model.GoldType
import com.example.data.model.MarketIconType
import com.example.data.model.MarketItem
import com.example.data.model.PriceStatus
import com.example.data.model.MarketSymbols
import com.example.data.model.NavigationTab
import com.example.data.preferences.AppearancePreferences
import com.example.data.preferences.AppRatingPreferences
import com.example.data.preferences.SellerProfilePreferences
import com.example.data.security.BiometricSecurityManager
import com.example.data.util.InvoiceMutationOutcome
import com.example.data.util.InvoicePaymentLogic
import com.example.data.util.MoneyMath
import com.example.data.util.NetworkUtils
import com.example.data.util.SubscriptionManager
import com.example.ui.components.PersianFormatters
import java.math.BigDecimal
import com.example.widget.WidgetDataSyncHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class InvoiceMode(val title: String, val roleLabel: String, val phoneLabel: String) {
    SELL("فروش طلا", "نام خریدار", "شماره همراه خریدار"),
    BUY("خرید طلا", "نام فروشنده", "شماره همراه فروشنده")
}

data class LocationTransferResult(
    val succeeded: Boolean,
    val targetLocation: String,
    val movedIds: List<Long> = emptyList(),
    val alreadyAtTargetIds: List<Long> = emptyList(),
    val blockedIds: List<Long> = emptyList(),
    val missingIds: List<Long> = emptyList(),
    val message: String = ""
) {
    val hasChanges: Boolean get() = movedIds.isNotEmpty()
}

data class InventoryItemUpdateResult(
    val itemId: Long,
    val succeeded: Boolean,
    val isLocationConflict: Boolean = false,
    val resolvedLocation: String? = null,
    val message: String = ""
)

data class CalculatorUiState(
    val invoiceMode: InvoiceMode = InvoiceMode.SELL,
    val goldPriceInput: String = "23100000",
    val weightInput: String = "13",
    val ingotUnitWeightInput: String = "1.0",
    val parsianUnitWeightInput: String = "1.0",
    val goldType: GoldType = GoldType.GOLD_18K,
    val selectedCoinType: CoinType = CoinType.EMAMI,
    val isCoinTypeDropdownOpen: Boolean = false,
    val carat: Int = 750,
    val caratInput: String = "750",
    val assayNumberInput: String = "",
    val wagePercentInput: String = "8",
    val profitPercentInput: String = "7",
    val taxPercentInput: String = "0",
    val wageFixedInput: String = "0",
    val result: GoldCalculationResult? = null,
    val isGoldTypeDropdownOpen: Boolean = false,
    val isCaratDropdownOpen: Boolean = false,
    val selectedTab: NavigationTab = NavigationTab.HOME,
    val marketItems: List<MarketItem> = emptyList(),
    val marketSearchQuery: String = "",
    val selectedMarketCategoryFilter: String = "همه",
    val selectedMarketItemForChart: MarketItem? = null,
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
    val isDarkTheme: Boolean = false,
    val isGlassCardsEnabled: Boolean = false,
    val isShowMarketItemIllustrations: Boolean = false,
    val isWalletBiometricEnabled: Boolean = false,
    val wallpaperPresetId: String = "default",
    val customWallpaperUri: String? = null,
    val sellerStoreName: String = "",
    val sellerPhone: String = "",
    val sellerAddress: String = "",
    val sellerLogoPath: String? = null,
    val isSellerProfileEnabled: Boolean = true,
    val isYieldCalculatorOpen: Boolean = false,
    val isPredictionSheetOpen: Boolean = false,
    val selectedPredictionSymbol: String = "bitcoin",
    val isAlertsSheetOpen: Boolean = false,
    val preSelectedAlertSymbolKey: String? = null,
    val isChatSheetOpen: Boolean = false,
    val isNewsSheetOpen: Boolean = false,
    val isEconomicCalendarOpen: Boolean = false,
    val isLearningIdeasOpen: Boolean = false,
    val isHelpGuideOpen: Boolean = false,
    val isContactUsOpen: Boolean = false,
    val isUpdateAvailable: Boolean = false,
    val remoteVersionText: String? = null,
    val updateUrl: String = "https://cafebazaar.ir/app/appinventor.ai_info.gold",
    val showRatingDialog: Boolean = false,
    val isMarketUpdating: Boolean = false,
    val isNetworkConnected: Boolean = true,
    val isMarketLive: Boolean = false,
    val lastMarketUpdateTime: String = "",
    val lastMarketUpdateDateLabel: String = "",
    val hasCachedMarketPrices: Boolean = false,
    val isMarketPricesLoadedFromDb: Boolean = false,
    val showDuplicateAssetConfirmDialog: Boolean = false,
    val pendingAssetToSave: CalculationEntity? = null,
    val activeAdvertise: AdvertiseItem? = null,
    val isAdvertiseVisible: Boolean = false,
    val toastMessage: String? = null,
    val isSellerMode: Boolean = false,
    val mesghalPriceInput: String = "",
    val quantityInput: String = "1",
    val stoneDeductionInput: String = "",
    val accessoriesPriceInput: String = "",
    val discountAmountInput: String = "",
    val isIssueInvoiceSheetOpen: Boolean = false,
    val isSellerInvoicesSheetOpen: Boolean = false,
    val isCustomersSheetOpen: Boolean = false,
    val invoiceItemTitleInput: String = "طلای ۱۸ عیار",
    val invoiceCustomerNameInput: String = "",
    val invoiceCustomerPhoneInput: String = "",
    val sellerBankAccounts: List<com.example.data.preferences.SellerBankAccount> = emptyList(),
    val invoiceGoldItems: List<com.example.data.model.InvoiceGoldItem> = emptyList(),
    val isInventorySheetOpen: Boolean = false,
    val isBarcodeScannerOpen: Boolean = false,
    val inventorySearchQuery: String = "",
    val inventoryStatusFilter: String = "موجود",
    val inventoryLocationFilter: String = "همه",
    val inventoryCategories: List<String> = listOf("النگو", "انگشتر", "دستبند", "زنجیر", "مدال", "گوشواره", "پابند", "آبشده", "سکه", "شمش"),
    val currentItemImageUri: String? = null,
    val scannedBarcode: String? = null,
    val outOfStockAlertMessage: String? = null,
    val isChequeManagementOpen: Boolean = false,
    val isDirectGoldBalanceDialogOpen: Boolean = false,
    val isDirectSalesReportDialogOpen: Boolean = false,
    val suppressAutoCreditForPartialReturn: Boolean = false,
    val pendingProtectedWalletOpen: Boolean = false,
    val showWelcomeDialog: Boolean = false
) {
    val isAnyBottomSheetOpen: Boolean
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
                isBarcodeScannerOpen ||
                isChequeManagementOpen ||
                isDirectGoldBalanceDialogOpen ||
                isDirectSalesReportDialogOpen
}

class GoldCalculatorViewModel(application: Application) : AndroidViewModel(application) {

    val versionName: String = com.example.BuildConfig.VERSION_NAME.ifBlank { "2.5" }
    val currentVersionDouble: Double = versionName.replace(Regex("[^0-9.]"), "").toDoubleOrNull() ?: 2.5

    private val db by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AppDatabase.getInstance(getApplication())
    }
    private val calculationDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { db.calculationDao() }
    private val bankCalculatorDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { db.bankCalculatorDao() }
    private val priceAlertDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { db.priceAlertDao() }
    private val marketPriceDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { db.marketPriceDao() }
    private val yieldCalculatorDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { db.yieldCalculatorDao() }
    private val goldSpecsDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { db.goldSpecsDao() }
    private val customerDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { db.customerDao() }
    private val salesInvoiceDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { db.salesInvoiceDao() }
    private val inventoryDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { db.inventoryDao() }
    private val chequeDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { db.chequeDao() }
    private val meltBatchDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { db.meltBatchDao() }
    private val customerCreditDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { db.customerCreditDao() }
    private val inventoryPartEventDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { db.inventoryPartEventDao() }

    /**
     * قلاب آماده برای توسعه آینده (حالت چندفروشنده‌ای):
     * در نسخه فعلی تک‌کاربره مقدار خالی ("") ثبت می‌شود و با فعال‌سازی حساب‌های فروشنده در آینده،
     * بدون نیاز به تغییر اسکیمای دیتابیس، شناسه و نام فروشنده روی هر رویداد ذخیره می‌گردد.
     */
    @Volatile
    private var currentInventoryActorId: String = ""

    @Volatile
    private var currentInventoryActorName: String = ""

    fun setCurrentInventoryActor(actorId: String, actorName: String) {
        currentInventoryActorId = actorId.trim()
        currentInventoryActorName = actorName.trim()
    }

    private fun buildPartEvent(
        itemId: Long,
        familyId: Long,
        barcode: String,
        itemTitle: String,
        goldType: String = "",
        eventType: String,
        timestamp: Long = System.currentTimeMillis(),
        fromLocation: String = "",
        toLocation: String = "",
        fromStatus: String = "",
        toStatus: String = "",
        quantityBefore: Int = 0,
        quantityAfter: Int = 0,
        weightBefore: Double = 0.0,
        weightAfter: Double = 0.0,
        carat: Int = 0,
        assayNumber: String = "",
        invoiceNumber: String = "",
        relatedBatchId: Long = 0L,
        affectedSerials: String = "",
        changeSummary: String = "",
        costBasisAllocated: Long = 0L,
        costBasisStatus: String = ""
    ): com.example.data.db.InventoryPartEventEntity =
        com.example.data.db.InventoryPartEventEntity(
            itemId = itemId,
            familyId = familyId,
            barcode = barcode.trim(),
            itemTitle = itemTitle.trim(),
            goldType = goldType.trim(),
            eventType = eventType,
            timestamp = timestamp,
            fromLocation = fromLocation.trim(),
            toLocation = toLocation.trim(),
            fromStatus = fromStatus.trim(),
            toStatus = toStatus.trim(),
            quantityBefore = quantityBefore,
            quantityAfter = quantityAfter,
            weightBefore = if (weightBefore.isFinite()) weightBefore else 0.0,
            weightAfter = if (weightAfter.isFinite()) weightAfter else 0.0,
            carat = carat,
            assayNumber = assayNumber.trim(),
            invoiceNumber = invoiceNumber.trim(),
            relatedBatchId = relatedBatchId,
            affectedSerials = affectedSerials.trim(),
            changeSummary = changeSummary.trim(),
            actorId = currentInventoryActorId,
            actorName = currentInventoryActorName,
            costBasisAllocated = costBasisAllocated.coerceAtLeast(0L),
            costBasisStatus = costBasisStatus.trim()
        )

    private fun parsePurchaseWagePercentFromNotes(notes: String): Double {
        if (!notes.contains("اجرت خرید:")) return 0.0
        return PersianFormatters.parseAmount(
            notes.substringAfter("اجرت خرید:").substringBefore("%").substringBefore("|").trim()
        ).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
    }

    data class GlobalInventoryHistoryPage(
        val events: List<com.example.data.db.InventoryPartEventEntity>,
        val totalCount: Int,
        val hasMore: Boolean
    )

    fun observePartHistoryEvents(
        itemId: Long,
        fromTs: Long = 0L,
        toTs: Long = 0L,
        filterCategory: com.example.data.util.InventoryHistoryFilterCategory = com.example.data.util.InventoryHistoryFilterCategory.ALL
    ): Flow<List<com.example.data.db.InventoryPartEventEntity>> {
        val filterByTypes = filterCategory != com.example.data.util.InventoryHistoryFilterCategory.ALL
        val types = if (filterByTypes) filterCategory.eventTypes else listOf("")
        return guardedDbFlow {
            inventoryPartEventDao.observeEventsForItem(
                itemId = itemId,
                fromTs = fromTs,
                toTs = toTs,
                filterByTypes = filterByTypes,
                eventTypes = types
            )
        }
    }

    suspend fun getPartHistoryTotalCount(itemId: Long): Int = withContext(Dispatchers.IO) {
        if (!ensureDbCompatible()) return@withContext 0
        inventoryPartEventDao.countEventsForItem(itemId)
    }

    suspend fun hasPartHistoryCreationEvent(itemId: Long): Boolean = withContext(Dispatchers.IO) {
        if (!ensureDbCompatible()) return@withContext false
        inventoryPartEventDao.countCreationEventsForItem(itemId) > 0
    }

    suspend fun loadGlobalInventoryHistoryPage(
        fromTs: Long = 0L,
        toTs: Long = 0L,
        filterCategory: com.example.data.util.InventoryHistoryFilterCategory = com.example.data.util.InventoryHistoryFilterCategory.ALL,
        searchQuery: String = "",
        actorId: String = "",
        limit: Int = 50,
        offset: Int = 0,
        cursorTs: Long? = null,
        cursorId: Long? = null
    ): GlobalInventoryHistoryPage = withContext(Dispatchers.IO) {
        if (!ensureDbCompatible()) {
            return@withContext GlobalInventoryHistoryPage(emptyList(), 0, false)
        }
        val filterByTypes = filterCategory != com.example.data.util.InventoryHistoryFilterCategory.ALL
        val types = if (filterByTypes) filterCategory.eventTypes else listOf("")
        val (escapedPrimary, escapedAlt) = com.example.data.util.InventoryHistoryUtil.buildSearchQueryPair(searchQuery)
        val safeLimit = limit.coerceIn(1, 200)
        val safeOffset = offset.coerceAtLeast(0)
        val useCursor = cursorTs != null && cursorId != null
        val total = inventoryPartEventDao.countGlobalEvents(
            fromTs = fromTs,
            toTs = toTs,
            filterByTypes = filterByTypes,
            eventTypes = types,
            searchQuery = escapedPrimary,
            searchQueryAlt = escapedAlt,
            actorId = actorId.trim()
        )
        val rawItems = if (useCursor) {
            inventoryPartEventDao.getGlobalEventsPaged(
                fromTs = fromTs,
                toTs = toTs,
                filterByTypes = filterByTypes,
                eventTypes = types,
                searchQuery = escapedPrimary,
                searchQueryAlt = escapedAlt,
                actorId = actorId.trim(),
                useCursor = true,
                cursorTs = cursorTs!!,
                cursorId = cursorId!!,
                limit = safeLimit + 1,
                offset = 0
            )
        } else if (total > safeOffset) {
            inventoryPartEventDao.getGlobalEventsPaged(
                fromTs = fromTs,
                toTs = toTs,
                filterByTypes = filterByTypes,
                eventTypes = types,
                searchQuery = escapedPrimary,
                searchQueryAlt = escapedAlt,
                actorId = actorId.trim(),
                useCursor = false,
                limit = safeLimit,
                offset = safeOffset
            )
        } else emptyList()
        val hasMore = if (useCursor) {
            rawItems.size > safeLimit
        } else {
            (safeOffset + rawItems.size) < total
        }
        val items = if (useCursor && rawItems.size > safeLimit) rawItems.take(safeLimit) else rawItems
        GlobalInventoryHistoryPage(
            events = items,
            totalCount = total,
            hasMore = hasMore
        )
    }

    suspend fun getInventoryHistoryActors(): List<com.example.data.db.InventoryEventActorRef> = withContext(Dispatchers.IO) {
        if (!ensureDbCompatible()) return@withContext emptyList()
        inventoryPartEventDao.getDistinctActors()
    }

    private fun <T> guardedDbFlow(provider: () -> Flow<T>): Flow<T> = flow {
        if (ensureDbCompatible()) {
            emitAll(provider())
        }
    }

    val historyFlow: Flow<List<CalculationEntity>> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { calculationDao.getAllHistory() }
    }
    val bankSettingsFlow: Flow<BankCalculatorEntity?> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { bankCalculatorDao.getSettingsFlow() }
    }
    val priceAlertsFlow: Flow<List<PriceAlertEntity>> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { priceAlertDao.getAllAlerts() }
    }
    val activeAlertExpirationsFlow: Flow<List<Long>> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { priceAlertDao.observeActiveAlertExpirations() }
    }
    val yieldSettingsFlow: Flow<YieldCalculatorEntity?> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { yieldCalculatorDao.getSettingsFlow() }
    }
    val goldSpecsFlow: Flow<GoldSpecsEntity?> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { goldSpecsDao.getSettingsFlow() }
    }
    val customersFlow: Flow<List<com.example.data.db.CustomerEntity>> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { customerDao.getAllCustomers() }
    }
    val salesInvoicesFlow: Flow<List<com.example.data.db.SalesInvoiceEntity>> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { salesInvoiceDao.getAllInvoices() }
    }
    val invoiceTabCountsFlow: Flow<com.example.data.db.InvoiceTabCounts> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { salesInvoiceDao.observeInvoiceTabCounts() }
    }
    // جریان نسل یکنواخت افزایشی برای تازه‌سازی قطعی لیست فاکتورها پس از هر تغییر در جدول sales_invoices
    // (جلوگیری از برابر شدن Set<String> متوالی در Compose و از دست رفتن آپدیت کارت‌ها)
    private val salesInvoicesInvalidationCounter = AtomicLong(0L)
    val salesInvoicesInvalidationFlow: Flow<Long> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow {
            db.invalidationTracker
                .createFlow("sales_invoices", emitInitialState = true)
                .map { salesInvoicesInvalidationCounter.incrementAndGet() }
        }
    }
    val inventoryFlow: Flow<List<com.example.data.db.GoldItemEntity>> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { inventoryDao.getAllInventoryFlow() }
    }
    val chequesFlow: Flow<List<ChequeEntity>> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { chequeDao.getAllChequesFlow() }
    }
    val meltBatchesFlow: Flow<List<com.example.data.db.MeltBatchEntity>> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { meltBatchDao.getAllMeltBatchesFlow() }
    }
    val customerCreditsFlow: Flow<List<com.example.data.db.CustomerCreditEntity>> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { customerCreditDao.getAllCreditsFlow() }
    }
    val activeCustomerCreditsFlow: Flow<List<com.example.data.db.CustomerCreditEntity>> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { customerCreditDao.getActiveCreditsFlow() }
    }
    val availableInventoryCountFlow: Flow<Int> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { inventoryDao.getAvailableCountFlow() }
    }
    val availableInventoryWeightFlow: Flow<Double> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        guardedDbFlow { inventoryDao.getAvailableTotalWeightFlow().map { it ?: 0.0 } }
    }

    suspend fun loadSalesInvoicesPage(
        selectedFilterTab: Int,
        selectedTypeFilter: String,
        searchQuery: String,
        cursorTimestamp: Long? = null,
        cursorId: Long? = null,
        pageSize: Int = com.example.data.db.InvoicePaginationRepository.DEFAULT_PAGE_SIZE
    ): com.example.data.db.InvoicePageResult {
        if (!ensureDbCompatible()) {
            return com.example.data.db.InvoicePageResult(
                items = emptyList(),
                hasMore = false,
                lastTimestamp = 0L,
                lastId = 0L
            )
        }
        return com.example.data.db.InvoicePaginationRepository.loadPage(
            dao = salesInvoiceDao,
            selectedFilterTab = selectedFilterTab,
            selectedTypeFilter = selectedTypeFilter,
            searchQuery = searchQuery,
            cursorTimestamp = cursorTimestamp,
            cursorId = cursorId,
            pageSize = pageSize
        )
    }

    suspend fun checkModelFamilyHasInvoiceHistory(
        familyBatches: List<com.example.data.db.GoldItemEntity>
    ): Boolean {
        if (!ensureDbCompatible() || familyBatches.isEmpty()) return false
        return withContext(Dispatchers.IO) {
            val hasSoldOrReturnedBatch = familyBatches.any {
                it.soldInvoiceNumber.isNotBlank() ||
                    it.status == com.example.data.db.GoldItemEntity.STATUS_SOLD ||
                    it.status == com.example.data.db.GoldItemEntity.STATUS_RETURNED
            }
            if (hasSoldOrReturnedBatch) {
                true
            } else {
                com.example.data.db.DatabaseTargetedQueries.hasModelFamilyInvoiceHistoryTargeted(
                    salesInvoiceDao = salesInvoiceDao,
                    familyBatches = familyBatches
                )
            }
        }
    }

    suspend fun checkInventoryDeletePermission(
        item: com.example.data.db.GoldItemEntity,
        activeCartItems: List<com.example.data.model.InvoiceGoldItem>
    ): com.example.data.util.InventoryStockChecker.DeleteDecision {
        if (!ensureDbCompatible()) {
            return com.example.data.util.InventoryStockChecker.DeleteDecision.Blocked(
                reason = "دیتابیس آماده نیست."
            )
        }
        return withContext(Dispatchers.IO) {
            com.example.data.db.DatabaseTargetedQueries.checkInventoryDeletePermissionTargeted(
                salesInvoiceDao = salesInvoiceDao,
                item = item,
                activeInvoiceCartItems = activeCartItems
            )
        }
    }

    suspend fun computeInventoryProtectionSetsTargeted(
        allInventory: List<com.example.data.db.GoldItemEntity>,
        activeCartItems: List<com.example.data.model.InvoiceGoldItem>
    ): com.example.data.util.InventoryProtectionSnapshot {
        if (!ensureDbCompatible() || allInventory.isEmpty()) {
            return com.example.data.util.InventoryProtectionSnapshot()
        }
        return com.example.data.util.InventoryListProcessor.computeProtectionSetsTargetedAsync(
            salesInvoiceDao = salesInvoiceDao,
            allInventory = allInventory,
            activeInvoiceCartItems = activeCartItems
        )
    }

    private val _startupState = MutableStateFlow<StartupState>(StartupState.Initializing)
    val startupState: StateFlow<StartupState> = _startupState.asStateFlow()

    private val _uiState = MutableStateFlow(CalculatorUiState())
    val uiState: StateFlow<CalculatorUiState> = _uiState.asStateFlow()

    val themeUiState: StateFlow<ThemeUiState> = _uiState
        .map { it.toThemeUiState() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.toThemeUiState())

    val homeChromeUiState: StateFlow<HomeChromeUiSlice> = _uiState
        .map { it.toHomeChromeUiSlice() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.toHomeChromeUiSlice())

    val calcInputUiState: StateFlow<CalcInputUiSlice> = _uiState
        .map { it.toCalcInputUiSlice() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.toCalcInputUiSlice())

    val calcResultUiState: StateFlow<CalcResultUiSlice> = _uiState
        .map { it.toCalcResultUiSlice() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.toCalcResultUiSlice())

    val marketDashboardUiState: StateFlow<MarketDashboardUiSlice> = _uiState
        .map { it.toMarketDashboardUiSlice() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.toMarketDashboardUiSlice())

    val homeSheetFlagsState: StateFlow<HomeSheetFlagsSlice> = _uiState
        .map { it.toHomeSheetFlagsSlice() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.toHomeSheetFlagsSlice())

    private val _isDailySummaryNumbersHidden = MutableStateFlow(false)
    val isDailySummaryNumbersHidden: StateFlow<Boolean> = _isDailySummaryNumbersHidden.asStateFlow()

    fun toggleDailySummaryNumbersVisibility() {
        _isDailySummaryNumbersHidden.update { !it }
    }

    @Volatile
    @androidx.annotation.VisibleForTesting
    internal var dailySummaryNowMillisProvider: () -> Long = System::currentTimeMillis

    @Volatile
    @androidx.annotation.VisibleForTesting
    internal var dailySummaryTimeZoneProvider: () -> java.util.TimeZone = java.util.TimeZone::getDefault

    /**
     * جریان سرد (Cold Flow) خلاصه روزانه فروشگاه برای نوار مدیریتی حالت Landscape.
     * در حالت Portrait یا پیش از StartupState.Ready هیچ Collector یا کوئری اجرا نمی‌شود.
     */
    val dailyStoreSummaryFlow: Flow<DailyStoreSummaryLoadState> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.example.data.db.DailyStoreSummaryRepository.observeDailySummary(
            appContext = getApplication(),
            ensureDbCompatible = { ensureDbCompatible() },
            dbProvider = { db },
            nowMillisProvider = { dailySummaryNowMillisProvider() },
            timeZoneProvider = { dailySummaryTimeZoneProvider() }
        )
    }

    private val _matchedScannedInventoryItem = MutableStateFlow<com.example.data.db.GoldItemEntity?>(null)
    val matchedScannedInventoryItem: StateFlow<com.example.data.db.GoldItemEntity?> = _matchedScannedInventoryItem.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>()
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private class InvoiceValidationAbortException(val userMessage: String) : IllegalStateException(userMessage)
    private class LocationTransferAbortException(
        val userMessage: String,
        val blockedIds: List<Long> = emptyList(),
        val missingIds: List<Long> = emptyList()
    ) : IllegalStateException(userMessage)

    @androidx.annotation.VisibleForTesting
    internal var onBeforeLocationUpdateForTest: ((id: Long) -> Unit)? = null

    @androidx.annotation.VisibleForTesting
    internal var onBeforeLocationChunkUpdateForTest: ((chunkIndex: Int, chunkIds: List<Long>) -> Unit)? = null

    @androidx.annotation.VisibleForTesting
    internal var onBeforeInventoryItemUpdateForTest: ((id: Long) -> Unit)? = null

    @androidx.annotation.VisibleForTesting
    @Volatile
    internal var lastBatchTransferJobForTest: kotlinx.coroutines.Job? = null

    @androidx.annotation.VisibleForTesting
    internal var onBatchTransferTxDurationForTest: ((txDurationNs: Long) -> Unit)? = null

    @androidx.annotation.VisibleForTesting
    internal fun isFinancialMutexLockedForTest(): Boolean = financialMutex.isLocked

    @androidx.annotation.VisibleForTesting
    internal suspend fun <T> runWithFinancialMutexForTest(block: suspend () -> T): T =
        financialMutex.withLock { block() }

    private val financialMutex = Mutex()
    private val barcodeLookupMutex = Mutex()
    private val isBarcodeLookupInFlight = AtomicBoolean(false)
    private val isIssuingInvoiceInFlight = AtomicBoolean(false)
    private val backgroundServicesInitialized = AtomicBoolean(false)
    private val goldSpecsUserEditGeneration = AtomicLong(0L)
    private val goldSpecsInitialLoadCompleted = AtomicBoolean(false)

    // --- مدیریت بارکدخوان خارجی HID (کاملاً مستقل، رویدادمحور و بدون اثر بر Startup یا HomeUiSlices) ---
    @Volatile
    private var isExternalBarcodeManagerCreated = false
    private val activeCameraScannerCount = java.util.concurrent.atomic.AtomicInteger(0)
    private val activeSensitiveContextCount = java.util.concurrent.atomic.AtomicInteger(0)
    private val activeBackupRestoreCount = java.util.concurrent.atomic.AtomicInteger(0)

    @Volatile
    private var isHomeLocalModalBlockingBarcode = false

    @Volatile
    private var isInventoryLookupContextReady = false

    @Volatile
    private var isStocktakingContextReady = false

    @Volatile
    private var inventoryLookupDirectScanHandler: ((String) -> Unit)? = null

    @Volatile
    private var stocktakingDirectScanHandler: ((String) -> Unit)? = null

    internal val externalBarcodeLookupCount = AtomicLong(0L)
    internal val externalBarcodeBusyRejectedCount = AtomicLong(0L)
    internal val externalBarcodeStaleResultDroppedCount = AtomicLong(0L)
    internal var externalBarcodeLookupDelayForTestMs: Long = 0L

    // توکن نسل Context برای رد قطعی نتایج قدیمی اسکن خارجی هنگام تغییر صفحه/حالت/جهت/Lifecycle (HID-03)
    private val externalBarcodeContextGeneration = AtomicLong(0L)

    @Volatile
    private var lastObservedOrientationForBarcode: Int = 0

    @Volatile
    private var lastSyncedExternalRouting: com.example.data.barcode.ExternalBarcodeRoutingContext? = null

    fun invalidateExternalBarcodeContext() {
        externalBarcodeContextGeneration.incrementAndGet()
    }

    val externalBarcodeManager: com.example.data.barcode.ExternalBarcodeManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        isExternalBarcodeManagerCreated = true
        com.example.data.barcode.ExternalBarcodeManager(
            appContext = getApplication<Application>().applicationContext,
            onStateChanged = { syncExternalBarcodeRouting() },
            onValidScan = { event ->
                onExternalBarcodeValidScan(event)
            }
        )
    }

    fun dispatchExternalHardwareKeyEvent(event: android.view.KeyEvent): Boolean {
        return externalBarcodeManager.onKeyEvent(event)
    }

    fun onExternalBarcodeActivityStarted() {
        syncExternalBarcodeRouting()
        if (isExternalBarcodeManagerCreated ||
            com.example.data.preferences.ExternalBarcodePreferences.loadConfig(getApplication()).let {
                it.enabled || it.hasRegisteredDevice
            }
        ) {
            externalBarcodeManager.start()
            syncExternalBarcodeRouting()
        }
    }

    fun onExternalBarcodeActivityResumed() {
        if (isExternalBarcodeManagerCreated ||
            com.example.data.preferences.ExternalBarcodePreferences.loadConfig(getApplication()).let {
                it.enabled || it.hasRegisteredDevice
            }
        ) {
            externalBarcodeManager.onActivityResumed()
            syncExternalBarcodeRouting()
        }
    }

    fun onExternalBarcodeActivityPaused() {
        invalidateExternalBarcodeContext()
        if (isExternalBarcodeManagerCreated) {
            externalBarcodeManager.onActivityPaused()
            syncExternalBarcodeRouting()
        }
    }

    fun onExternalBarcodeActivityStopped() {
        invalidateExternalBarcodeContext()
        if (isExternalBarcodeManagerCreated) {
            externalBarcodeManager.stop()
            syncExternalBarcodeRouting()
        }
    }

    fun onExternalBarcodeOrientationChanged(orientation: Int) {
        val previous = lastObservedOrientationForBarcode
        lastObservedOrientationForBarcode = orientation
        if (previous != 0 && previous != orientation) {
            invalidateExternalBarcodeContext()
            syncExternalBarcodeRouting()
        }
    }

    fun onCameraScannerVisibilityChanged(open: Boolean) {
        if (open) {
            invalidateExternalBarcodeContext()
            activeCameraScannerCount.incrementAndGet()
        } else {
            activeCameraScannerCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
        }
        syncExternalBarcodeRouting()
    }

    fun onSensitiveContextVisibilityChanged(open: Boolean) {
        if (open) {
            invalidateExternalBarcodeContext()
            activeSensitiveContextCount.incrementAndGet()
        } else {
            activeSensitiveContextCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
        }
        syncExternalBarcodeRouting()
    }

    fun onBackupRestoreVisibilityChanged(open: Boolean) {
        if (open) {
            invalidateExternalBarcodeContext()
            activeBackupRestoreCount.incrementAndGet()
        } else {
            activeBackupRestoreCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
        }
        syncExternalBarcodeRouting()
    }

    fun updateHomeLocalBarcodeBlocking(isBlockingModalOrDialogOpen: Boolean) {
        val changed = isHomeLocalModalBlockingBarcode != isBlockingModalOrDialogOpen
        isHomeLocalModalBlockingBarcode = isBlockingModalOrDialogOpen
        if (changed && isBlockingModalOrDialogOpen) {
            invalidateExternalBarcodeContext()
        }
        syncExternalBarcodeRouting()
    }

    fun registerInventoryLookupDirectScanContext(
        ready: Boolean,
        handler: ((String) -> Unit)?
    ) {
        invalidateExternalBarcodeContext()
        isInventoryLookupContextReady = ready
        inventoryLookupDirectScanHandler = if (ready) handler else null
        syncExternalBarcodeRouting()
    }

    fun registerStocktakingDirectScanContext(
        ready: Boolean,
        handler: ((String) -> Unit)?
    ) {
        invalidateExternalBarcodeContext()
        isStocktakingContextReady = ready
        stocktakingDirectScanHandler = if (ready) handler else null
        syncExternalBarcodeRouting()
    }

    fun syncExternalBarcodeRouting() {
        if (!isExternalBarcodeManagerCreated &&
            activeSensitiveContextCount.get() == 0 &&
            activeBackupRestoreCount.get() == 0
        ) {
            return
        }
        val manager = externalBarcodeManager
        val ui = _uiState.value
        val isReady = _startupState.value is StartupState.Ready
        val isForeground = isAppForegroundFlow.value && manager.isForegroundActive()
        val status = manager.uiStatus.value
        val backupActive = activeBackupRestoreCount.get() > 0
        val sensitive = activeSensitiveContextCount.get() > 0 ||
            backupActive ||
            ui.isChatSheetOpen ||
            ui.isProfileOpen ||
            ui.isChequeManagementOpen
        val cameraOpen = activeCameraScannerCount.get() > 0 || ui.isScannerOpen
        val financialBusy = financialMutex.isLocked || isIssuingInvoiceInFlight.get()
        val homeClear = !ui.isAnyBottomSheetOpen &&
            !ui.showWelcomeDialog &&
            !ui.showDuplicateAssetConfirmDialog &&
            ui.outOfStockAlertMessage == null &&
            !isHomeLocalModalBlockingBarcode

        val resolved = com.example.data.barcode.ExternalBarcodeManager.resolveRoutingContext(
            config = status.config,
            isStartupReady = isReady,
            isForeground = isForeground,
            isTestListening = status.isTestListening,
            isSensitiveContext = sensitive,
            isCameraScannerOpen = cameraOpen,
            isFinancialOperationInFlight = financialBusy,
            isBackupOrRestoreActive = backupActive,
            isHomeVisibleWithoutSheets = homeClear,
            isSellerMode = ui.isSellerMode,
            isSellInvoiceMode = ui.invoiceMode == InvoiceMode.SELL,
            isInventoryLookupReady = ui.isInventorySheetOpen && isInventoryLookupContextReady && !isStocktakingContextReady,
            isStocktakingReady = ui.isInventorySheetOpen && isStocktakingContextReady
        )
        if (lastSyncedExternalRouting != null && lastSyncedExternalRouting != resolved) {
            invalidateExternalBarcodeContext()
        }
        lastSyncedExternalRouting = resolved
        manager.updateRoutingContext(resolved)
    }

    private fun isHomeExternalScanStillValid(
        sessionToken: Long,
        manualEditToken: Long
    ): Boolean {
        if (externalBarcodeContextGeneration.get() != sessionToken) return false
        if (goldSpecsUserEditGeneration.get() != manualEditToken) return false
        if (_startupState.value !is StartupState.Ready) return false
        if (!isAppForegroundFlow.value) return false
        if (!isExternalBarcodeManagerCreated) return false
        val manager = externalBarcodeManager
        if (!manager.isForegroundActive()) return false
        if (!manager.uiStatus.value.config.isArmed) return false
        if (financialMutex.isLocked || isIssuingInvoiceInFlight.get() || activeBackupRestoreCount.get() > 0) return false
        if (activeSensitiveContextCount.get() > 0 || activeCameraScannerCount.get() > 0) return false
        val ui = _uiState.value
        if (!ui.isSellerMode || ui.invoiceMode != InvoiceMode.SELL) return false
        if (ui.isAnyBottomSheetOpen ||
            ui.isScannerOpen ||
            ui.isChatSheetOpen ||
            ui.isProfileOpen ||
            ui.showWelcomeDialog ||
            ui.showDuplicateAssetConfirmDialog ||
            isHomeLocalModalBlockingBarcode
        ) {
            return false
        }
        return true
    }

    private fun onExternalBarcodeValidScan(event: com.example.data.barcode.ExternalBarcodeScanEvent) {
        val capturedGeneration = externalBarcodeContextGeneration.get()
        when (event.destination) {
            com.example.data.barcode.ExternalScanDestination.HOME_SELL_CALCULATOR -> {
                handleExternalBarcodeScanForHome(event.barcode)
            }
            com.example.data.barcode.ExternalScanDestination.INVENTORY_LOOKUP -> {
                if (_startupState.value !is StartupState.Ready) return
                val handler = inventoryLookupDirectScanHandler ?: return
                viewModelScope.launch(Dispatchers.Main.immediate) {
                    if (externalBarcodeContextGeneration.get() != capturedGeneration ||
                        !isInventoryLookupContextReady ||
                        !_uiState.value.isInventorySheetOpen ||
                        activeCameraScannerCount.get() > 0 ||
                        activeSensitiveContextCount.get() > 0 ||
                        activeBackupRestoreCount.get() > 0 ||
                        !isAppForegroundFlow.value ||
                        (isExternalBarcodeManagerCreated && !externalBarcodeManager.isForegroundActive())
                    ) {
                        externalBarcodeStaleResultDroppedCount.incrementAndGet()
                        return@launch
                    }
                    com.example.ui.components.SoundFeedbackHelper.playSuccessBeep()
                    handler.invoke(event.barcode)
                }
            }
            com.example.data.barcode.ExternalScanDestination.INVENTORY_STOCKTAKING -> {
                if (_startupState.value !is StartupState.Ready) return
                val handler = stocktakingDirectScanHandler ?: return
                viewModelScope.launch(Dispatchers.Main.immediate) {
                    if (externalBarcodeContextGeneration.get() != capturedGeneration ||
                        !isStocktakingContextReady ||
                        !_uiState.value.isInventorySheetOpen ||
                        activeCameraScannerCount.get() > 0 ||
                        activeSensitiveContextCount.get() > 0 ||
                        activeBackupRestoreCount.get() > 0 ||
                        !isAppForegroundFlow.value ||
                        (isExternalBarcodeManagerCreated && !externalBarcodeManager.isForegroundActive())
                    ) {
                        externalBarcodeStaleResultDroppedCount.incrementAndGet()
                        return@launch
                    }
                    handler.invoke(event.barcode)
                }
            }
            com.example.data.barcode.ExternalScanDestination.SETTINGS_TEST,
            com.example.data.barcode.ExternalScanDestination.NONE -> Unit
        }
    }

    private val startupCompatibilityDeferred: Deferred<Boolean>

    @Volatile
    private var postReadyRecoveryJob: kotlinx.coroutines.Job? = null

    init {
        startupCompatibilityDeferred = viewModelScope.async(Dispatchers.IO) {
            var openedDbRef: AppDatabase? = null
            try {
                val app = getApplication<Application>()
                when (val compat = AppDatabase.checkVersionCompatibility(app)) {
                    is AppDatabase.DatabaseCompatibility.DowngradeDetected -> {
                        _startupState.value = StartupState.DowngradeBlocked(
                            onDiskVersion = compat.onDiskVersion,
                            appVersion = compat.appVersion
                        )
                        return@async false
                    }
                    is AppDatabase.DatabaseCompatibility.UnreadableOrCorrupted -> {
                        _startupState.value = StartupState.Error(
                            "فایل دیتابیس برنامه موجود است اما نسخه یا ساختار آن قابل خواندن نیست (${compat.reason}). برای حفظ سلامت اطلاعات مالی، دیتابیس باز نشد."
                        )
                        return@async false
                    }
                    is AppDatabase.DatabaseCompatibility.Compatible -> Unit
                }

                // ۱. باز شدن واقعی Room، اعتبارسنجی Schema و تکمیل Migration پیش از اعلام Ready (خارج از Main Thread)
                startupPhaseGateForTest?.invoke("BEFORE_DB_OPEN")
                val openedDb = db
                openedDbRef = openedDb
                openedDb.openHelper.writableDatabase
                AppDatabase.markInstanceVerifiedOpen(openedDb)
                ensureActive()
                startupPhaseGateForTest?.invoke("AFTER_DB_OPEN")

                // ۲. بارگذاری تنظیمات ظاهری ضروری روی IO
                loadAppearanceSettingsIo(app)
                ensureActive()

                // ۳. آماده‌سازی ایمن و تراکنشی انبار زیر financialMutex پیش از دسترسی مالی کاربر
                startupPhaseGateForTest?.invoke("BEFORE_INVENTORY_PREP")
                financialMutex.withLock {
                    openedDb.withTransaction {
                        inventoryDao.unlockAllInSaleItems()
                        inventoryDao.normalizeLegacyZeroQuantityWeightedItems()
                        inventoryDao.normalizeLegacyReturnedLocations()
                    }
                }
                ensureActive()

                // ۴. بارگذاری مشخصات ضروری ماشین‌حساب با محافظت نسل (Generation Guard) پیش از Ready
                loadGoldSpecsBeforeReadyIo()
                ensureActive()

                calculateNow(autoSave = false)

                // ۵. ثبت قطعی Job بازیابی تصاویر پیش از بازگشت true از startupCompatibilityDeferred و پیش از Ready
                postReadyRecoveryJob = viewModelScope.launch(Dispatchers.IO) {
                    if (!ensureDbCompatible()) return@launch
                    try {
                        com.example.data.util.ProductImageStorage.recoverInterruptedOperations(
                            context = app,
                            db = openedDb,
                            dbLock = financialMutex
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("GoldCalculatorViewModel", "Post-ready image recovery failed: ${e::class.java.simpleName}")
                    }
                }

                _startupState.value = StartupState.Ready
                launchPostReadyWork(app)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppDatabase.invalidateFailedInstance(openedDbRef)
                Log.e("GoldCalculatorViewModel", "Startup initialization failed: ${e::class.java.simpleName}")
                _startupState.value = StartupState.Error(e.message ?: "خطا در راه‌اندازی دیتابیس برنامه")
                false
            }
        }
    }

    suspend fun ensureDbCompatible(): Boolean = startupCompatibilityDeferred.await()

    private fun launchPostReadyWork(app: Application) {
        loadCachedPricesFromDb()
        startMarket30SecondPolling()
        checkRatingPrompt()
        viewModelScope.launch(Dispatchers.IO) {
            delay(500L)
            if (!isActive || !ensureDbCompatible()) return@launch
            checkForAppUpdate()
            fetchAdvertise()
            preloadEconomicCalendar(force = true)
        }
    }

    fun initializePostStartupBackgroundServices() {
        if (!backgroundServicesInitialized.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            if (!ensureDbCompatible()) return@launch
            val app = getApplication<Application>()
            try {
                com.example.data.alert.NewsNotificationHelper.createNotificationChannel(app)
                com.example.data.alert.PriceAlertNotificationHelper.createNotificationChannel(app)
                com.example.data.alert.InvoiceReminderNotificationHelper.createNotificationChannel(app)
                com.example.data.alert.ChequeReminderManager.createNotificationChannel(app)
                com.example.data.alert.InvoiceReminderNotificationHelper.checkAndNotifyDueInvoices(app)
                PriceAlertManager.syncScheduleWithDatabase(app)
                com.example.data.alert.NewsAlertManager.schedulePeriodicCheck(app)
                WidgetDataSyncHelper.schedulePeriodicSync(app)
                WidgetDataSyncHelper.refreshAllWidgetProviders(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("GoldCalculatorViewModel", "Post-startup background init failed: ${e::class.java.simpleName}")
            }
        }
    }

    fun dismissWelcomeDialog() {
        _uiState.update { it.copy(showWelcomeDialog = false) }
        viewModelScope.launch(Dispatchers.IO) {
            com.example.ui.screens.WelcomePreferences.markWelcomeAsSeen(getApplication())
        }
    }

    private fun buildDefaultMarketItems(): List<MarketItem> {
        return MarketSymbols.ALL_SYMBOLS.map { sym ->
            val points = listOf(
                (sym.defaultPrice * 0.995).toFloat(),
                (sym.defaultPrice * 0.998).toFloat(),
                (sym.defaultPrice * 1.002).toFloat(),
                (sym.defaultPrice * 0.999).toFloat(),
                sym.defaultPrice.toFloat()
            )
            MarketItem(
                id = sym.key,
                title = sym.title,
                price = sym.defaultPrice,
                priceFormatted = PersianFormatters.formatCurrency(sym.defaultPrice),
                changePercent = 0.65,
                sparklinePoints = points,
                iconType = sym.iconType,
                currency = sym.unit,
                symbolKey = sym.key,
                status = PriceStatus.SAMPLE,
                sourceTimestamp = 0L,
                fetchTimestamp = 0L
            )
        }
    }

    /**
     * ابتدا در هنگام باز شدن برنامه، تمام قیمت‌های ذخیره شده در دیتابیس لوکال (Room) خوانده شده
     * و بلافاصله در رابط کاربری اعمال می‌شود تا برنامه بدون تأخیر و در حالت آفلاین داده‌های قبلی را نمایش دهد.
     * سپس در صورت برقراری اتصال اینترنت، قیمت‌های زنده از سرور فراخوانی می‌شوند.
     */
    private fun loadCachedPricesFromDb() {
        viewModelScope.launch(Dispatchers.IO) {
            if (!ensureDbCompatible()) {
                _uiState.update { it.copy(isMarketPricesLoadedFromDb = true) }
                return@launch
            }
            try {
                val cachedList = marketPriceDao.getAllPrices()
                if (cachedList.isNotEmpty()) {
                    val cachedMap = cachedList.associateBy { it.symbolKey }
                    val nowMs = System.currentTimeMillis()
                    val latestCachedTs = cachedList
                        .filter { it.price.isFinite() && it.price > 0.0 }
                        .maxOfOrNull { maxOf(it.fetchTimestamp, it.sourceTimestamp, it.lastUpdatedTimestamp) }
                        ?: 0L
                    val (cachedDateLabel, cachedTimeLabel) = if (latestCachedTs > 1577836800000L) {
                        val cal = Calendar.getInstance().apply { timeInMillis = latestCachedTs }
                        val dateLbl = PersianFormatters.getTodayShamsiDayAndMonth(cal)
                        val timeLbl = PersianFormatters.toPersianDigits(
                            SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(latestCachedTs))
                        )
                        dateLbl to timeLbl
                    } else {
                        "" to ""
                    }

                    // بروزرسانی اقلام بازار از کش دیتابیس بدون بازنویسی قیمت زنده/جدیدتری که هم‌زمان در حافظه نشسته است
                    _uiState.update { state ->
                        val baseItems = state.marketItems.ifEmpty { buildDefaultMarketItems() }
                        val mergedItems = baseItems.map { item ->
                            val key = item.symbolKey.ifEmpty { item.id }
                            val cached = cachedMap[key]
                                ?: when (key) {
                                    "gold18" -> cachedMap["gold_18k"]
                                    "gold24" -> cachedMap["geram24"] ?: cachedMap["gold_24k"]
                                    "geram" -> cachedMap["gerami"] ?: cachedMap["gerami_coin"] ?: cachedMap["gram_coin"] ?: cachedMap["coin_gram"]
                                    else -> null
                                }
                            if (cached != null && cached.price.isFinite() && cached.price > 0.0 && cached.price < Long.MAX_VALUE.toDouble()) {
                                mergeMarketItemWithCachedEntity(item, cached, nowMs)
                            } else {
                                item
                            }
                        }
                        val keepExistingLabel = state.isMarketLive && state.lastMarketUpdateTime.isNotBlank()
                        state.copy(
                            marketItems = mergedItems,
                            lastMarketUpdateTime = if (keepExistingLabel) state.lastMarketUpdateTime else cachedTimeLabel.ifBlank { state.lastMarketUpdateTime },
                            lastMarketUpdateDateLabel = if (keepExistingLabel) state.lastMarketUpdateDateLabel else cachedDateLabel.ifBlank { state.lastMarketUpdateDateLabel },
                            hasCachedMarketPrices = mergedItems.any { it.price.isFinite() && it.price > 0.0 && (it.status == PriceStatus.STALE || it.status == PriceStatus.VALID) },
                            isMarketPricesLoadedFromDb = true
                        )
                    }
                    // محاسبه مجدد فرمول‌ها با مقادیر فعلی
                    calculateNow()
                } else {
                    _uiState.update { it.copy(isMarketPricesLoadedFromDb = true) }
                }

                val isOnline = NetworkUtils.isNetworkAvailable(getApplication())
                _uiState.update { it.copy(isNetworkConnected = isOnline) }

                // استعلام قیمت‌ها یا بررسی تازگی حتی در نبود اینترنت
                fetchLivePricesFromServer()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // در صورت بروز خطا، داده‌های فعلی حفظ می‌شوند
                _uiState.update { it.copy(isMarketPricesLoadedFromDb = true) }
                Log.w("GoldCalculatorViewModel", "Failed loading cached market prices: ${e::class.java.simpleName}")
            }
        }
    }

    companion object {
        const val FRESHNESS_LIMIT_MS = 2 * 3600 * 1000L // بازه تازگی دو ساعت ثابت برنامه

        @Volatile
        @androidx.annotation.VisibleForTesting
        internal var startupPhaseGateForTest: (suspend (phase: String) -> Unit)? = null

        /**
         * بررسی دقیق تازگی نرخ منبع بر اساس استاندارد زمانی:
         * ۱. زمان منبع باید موجود و بزرگتر از سال ۲۰۲۰ باشد (> 1577836800000L). اگر صفر باشد یعنی زمان نامشخص است و تازه تلقی نمی‌شود.
         * ۲. زمان نرخ نباید در آینده غیرمنطقی باشد (حداکثر تلرانس ۵ دقیقه برای اختلاف احتمالی ساعت دستگاه).
         * ۳. فاصله زمانی نرخ منبع تا زمان حال نباید بیش از بازه مجاز (۲ ساعت = ۷،۲۰۰،۰۰۰ میلی‌ثانیه) باشد.
         */
        fun isPriceFresh(sourceTimestamp: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
            if (sourceTimestamp <= 1577836800000L) {
                return false
            }
            val diff = nowMs - sourceTimestamp
            if (diff < -300_000L) {
                return false // زمان در آینده غیرمنطقی
            }
            return diff <= FRESHNESS_LIMIT_MS
        }
    }

    /**
     * بررسی و به‌روزرسانی تازگی اقلام موجود بر اساس زمان جاری (برای تنزل اقلام منقضی یا هنگام قطع اینترنت)
     */
    fun evaluatePricesFreshness() {
        val nowMs = System.currentTimeMillis()
        val isOnline = NetworkUtils.isNetworkAvailable(getApplication())
        _uiState.update { state ->
            val refreshed = state.marketItems.map { item ->
                val fresh = isPriceFresh(item.sourceTimestamp, nowMs)
                val newStatus = if (!isOnline) {
                    if (item.status == PriceStatus.VALID) PriceStatus.STALE else item.status
                } else {
                    if (item.status == PriceStatus.VALID && !fresh) PriceStatus.STALE else item.status
                }
                item.copy(status = newStatus)
            }
            state.copy(marketItems = refreshed, isNetworkConnected = isOnline)
        }
    }

    private val marketFetchMutex = Mutex()
    private val isAppForegroundFlow = MutableStateFlow(true)
    private val lastSuccessfulMarketFetchEpochMs = AtomicLong(0L)
    private val lastMarketAttemptEpochMs = AtomicLong(0L)
    private val marketFetchTokenSeq = AtomicLong(0L)
    private val activeMarketFetchToken = AtomicLong(0L)
    private val manualRefreshInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

    @Volatile
    internal var marketPollingIntervalMs: Long = 30_000L

    @Volatile
    internal var updateCheckUrlOverride: String? = null

    fun onAppForegroundChanged(inForeground: Boolean) {
        isAppForegroundFlow.value = inForeground
        if (isExternalBarcodeManagerCreated) {
            if (inForeground) {
                externalBarcodeManager.start()
            } else {
                externalBarcodeManager.stop()
            }
            syncExternalBarcodeRouting()
        }
    }

    internal fun isMarketPollingForegroundActive(): Boolean = isAppForegroundFlow.value

    internal fun getLastSuccessfulMarketFetchEpochMs(): Long = lastSuccessfulMarketFetchEpochMs.get()

    internal fun getLastMarketAttemptEpochMs(): Long = lastMarketAttemptEpochMs.get()

    /**
     * استعلام قیمت‌های زنده از سرور و ذخیره در دیتابیس
     * - با قفل هم‌زمانی (marketFetchMutex) جهت جلوگیری از اجرای موازی پولینگ و بروزرسانی دستی
     * - با توکن نسل (fetchToken) و بلوک finally جهت آزادسازی قطعی isMarketUpdating روی Cancellation بدون تداخل با درخواست جدید
     * - ارسال صرفاً قیمت‌های VALID و دارای تازگی اثبات‌شده به سیستم هشدار قیمت
     */
    suspend fun fetchLivePricesFromServer(): Boolean = withContext(Dispatchers.IO) {
        if (!ensureDbCompatible()) return@withContext false
        marketFetchMutex.withLock {
            val attemptNowMs = System.currentTimeMillis()
            lastMarketAttemptEpochMs.set(attemptNowMs)

            val isOnline = NetworkUtils.isNetworkAvailable(getApplication())
            if (!isOnline) {
                evaluatePricesFreshness()
                if (activeMarketFetchToken.get() == 0L) {
                    _uiState.update { it.copy(isMarketUpdating = false, isNetworkConnected = false, isMarketLive = false) }
                } else {
                    _uiState.update { it.copy(isNetworkConnected = false, isMarketLive = false) }
                }
                return@withLock false
            }

            val fetchToken = marketFetchTokenSeq.incrementAndGet()
            activeMarketFetchToken.set(fetchToken)
            try {
                _uiState.update { it.copy(isMarketUpdating = true, isNetworkConnected = true) }
                val currentItems = _uiState.value.marketItems
                val nowMs = System.currentTimeMillis()
                val fetchLimiter = Semaphore(4)

                val fetchResults = coroutineScope {
                    currentItems.map { item ->
                        async(Dispatchers.IO) {
                            fetchLimiter.withPermit {
                                val symKey = item.symbolKey.ifEmpty { item.id }
                                val resp = GoldChartApiClient.fetchChartData(
                                    symbol = symKey,
                                    period = "24h",
                                    fallbackBasePrice = item.price
                                )
                                Pair(item, resp)
                            }
                        }
                    }.awaitAll()
                }

                val commitNowMs = System.currentTimeMillis()
                val quoteRequests = fetchResults.map { (item, resp) ->
                    val symKey = item.symbolKey.ifEmpty { item.id }
                    com.example.data.db.IncomingMarketQuoteRequest(
                        expectedSymbolKey = symKey,
                        responseSymbol = resp.symbol,
                        isSuccess = resp.isSuccess,
                        incomingPrice = resp.latestPrice,
                        incomingChangePercent = resp.changePercent,
                        incomingPoints = resp.points,
                        incomingSourceTimestamp = resp.latestQuoteTimestamp,
                        fetchTimestamp = commitNowMs,
                        fallbackTitle = item.title,
                        fallbackCurrency = item.currency
                    )
                }

                // اعتبارسنجی نهایی و ذخیره اتمیک در یک تراکنش (یک بار خواندن + یک بار نوشتن دسته‌ای بدون N+1)
                val writeResults = com.example.data.db.MarketPriceAtomicWriter.upsertQuotesAtomically(db, quoteRequests)
                val candidateItems = mutableListOf<MarketItem>()
                val candidateByKey = LinkedHashMap<String, MarketItem>(writeResults.size)
                val writtenKeys = HashSet<String>(writeResults.size)
                var successCount = 0
                var hasAuthoritativeNewerDbOrOlderRejection = false

                for (index in fetchResults.indices) {
                    val (item, resp) = fetchResults[index]
                    val writeResult = writeResults[index]
                    val symKey = item.symbolKey.ifEmpty { item.id }
                    val persisted = writeResult.persistedEntity

                    val resolvedItem = if (writeResult.wasWritten && persisted != null) {
                        successCount++
                        writtenKeys.add(symKey)
                        val sourceTs = persisted.sourceTimestamp
                        val resolvedStatus = if (isPriceFresh(sourceTs, commitNowMs)) PriceStatus.VALID else PriceStatus.STALE
                        val calcChangeAmount = computeMarketChangeAmount(
                            price = persisted.price,
                            changePercent = persisted.changePercent,
                            openPrice = resp.openPrice
                        )
                        val persistedPts = parseMarketSparklinePoints(persisted.sparklinePoints)
                        item.copy(
                            price = persisted.price,
                            priceFormatted = persisted.priceFormatted.ifBlank { PersianFormatters.formatCurrency(persisted.price) },
                            changePercent = if (persisted.changePercent.isFinite()) persisted.changePercent else 0.0,
                            changeAmount = calcChangeAmount,
                            sparklinePoints = persistedPts,
                            currency = persisted.currency.ifBlank { item.currency },
                            status = resolvedStatus,
                            sourceTimestamp = sourceTs,
                            fetchTimestamp = persisted.fetchTimestamp
                        )
                    } else if (persisted != null && persisted.price.isFinite() && persisted.price > 0.0 && persisted.price < Long.MAX_VALUE.toDouble()) {
                        val dbSrcValid = com.example.data.util.InventoryValuationUtil.isValidPriceTimestamp(persisted.sourceTimestamp, commitNowMs)
                        val dbFetValid = com.example.data.util.InventoryValuationUtil.isValidPriceTimestamp(persisted.fetchTimestamp, commitNowMs)
                        val dbSrcTs = if (dbSrcValid) persisted.sourceTimestamp else 0L
                        val dbFetTs = if (dbFetValid) persisted.fetchTimestamp else 0L
                        val itemSrcValid = com.example.data.util.InventoryValuationUtil.isValidPriceTimestamp(item.sourceTimestamp, commitNowMs)
                        val adoptedStrictlyNewerFromDb = (dbSrcValid && (!itemSrcValid || dbSrcTs > item.sourceTimestamp)) ||
                            (!dbSrcValid && !itemSrcValid && dbFetValid && dbFetTs > item.fetchTimestamp)
                        if (adoptedStrictlyNewerFromDb) {
                            hasAuthoritativeNewerDbOrOlderRejection = true
                        }
                        val dbStatus = if (adoptedStrictlyNewerFromDb) {
                            if (isPriceFresh(dbSrcTs, commitNowMs)) PriceStatus.VALID
                            else if (dbSrcTs > 0L || dbFetTs > 0L) PriceStatus.STALE
                            else PriceStatus.SAMPLE
                        } else {
                            // پاسخ سرور برای این نماد قدیمی‌تر/بدون زمان/نامعتبر بوده و رکورد جدیدتری هم در DB وجود نداشته: نمایش صادقانه STALE
                            if (dbSrcTs > 0L || dbFetTs > 0L) PriceStatus.STALE else PriceStatus.SAMPLE
                        }
                        val safeDbChangePercent = if (persisted.changePercent.isFinite()) persisted.changePercent else 0.0
                        val dbChangeAmount = computeMarketChangeAmount(persisted.price, safeDbChangePercent)
                        val dbPts = parseMarketSparklinePoints(persisted.sparklinePoints)
                        val sameQuoteAsMemory = item.price == persisted.price && item.sourceTimestamp == dbSrcTs
                        item.copy(
                            price = persisted.price,
                            priceFormatted = persisted.priceFormatted.ifBlank { PersianFormatters.formatCurrency(persisted.price) },
                            changePercent = safeDbChangePercent,
                            changeAmount = dbChangeAmount,
                            sparklinePoints = if (dbPts.isNotEmpty()) dbPts else if (sameQuoteAsMemory) item.sparklinePoints else emptyList(),
                            currency = persisted.currency.ifBlank { item.currency },
                            status = dbStatus,
                            sourceTimestamp = dbSrcTs,
                            fetchTimestamp = dbFetTs
                        )
                    } else {
                        // هیچ رکورد معتبری در دیتابیس وجود ندارد و پاسخ دریافتی رد شده است
                        val fallbackStatus = if (item.status == PriceStatus.VALID) PriceStatus.STALE else item.status
                        item.copy(status = fallbackStatus)
                    }
                    candidateItems.add(resolvedItem)
                    candidateByKey[symKey] = resolvedItem
                }

                val completedNowMs = System.currentTimeMillis()
                val nowFormatted = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                val todayDateLbl = PersianFormatters.getTodayShamsiDayAndMonth()
                var mergedFinalItems: List<MarketItem> = candidateItems

                _uiState.update { state ->
                    val merged = if (state.marketItems.isEmpty()) {
                        candidateItems
                    } else {
                        state.marketItems.map { inStateItem ->
                            val symKey = inStateItem.symbolKey.ifEmpty { inStateItem.id }
                            val candidate = candidateByKey[symKey] ?: return@map inStateItem
                            mergeMarketItemPreferringFresher(
                                current = inStateItem,
                                candidate = candidate,
                                candidateWasWritten = symKey in writtenKeys,
                                nowMs = completedNowMs
                            )
                        }
                    }
                    mergedFinalItems = merged
                    val anyTrulyLive = merged.any { it.status == PriceStatus.VALID }
                    val hasAnyRealPrice = merged.any { it.price.isFinite() && it.price > 0.0 && (it.status == PriceStatus.VALID || it.status == PriceStatus.STALE) }
                    if (successCount > 0) {
                        state.copy(
                            marketItems = merged,
                            isMarketUpdating = if (activeMarketFetchToken.get() == fetchToken) false else state.isMarketUpdating,
                            isNetworkConnected = true,
                            isMarketLive = anyTrulyLive,
                            lastMarketUpdateTime = PersianFormatters.toPersianDigits(nowFormatted),
                            lastMarketUpdateDateLabel = todayDateLbl,
                            hasCachedMarketPrices = hasAnyRealPrice || state.hasCachedMarketPrices
                        )
                    } else {
                        state.copy(
                            marketItems = if (merged.isNotEmpty()) merged else state.marketItems,
                            isMarketUpdating = if (activeMarketFetchToken.get() == fetchToken) false else state.isMarketUpdating,
                            isMarketLive = false,
                            hasCachedMarketPrices = hasAnyRealPrice || state.hasCachedMarketPrices
                        )
                    }
                }

                if (successCount > 0) {
                    lastSuccessfulMarketFetchEpochMs.set(completedNowMs)

                    // بررسی هشدارهای قیمت صرفاً با نمادهای نهایی دارای وضعیت VALID و تازگی اثبات‌شده
                    val verifiedValidItems = mergedFinalItems.filter {
                        it.status == PriceStatus.VALID &&
                            it.price > 0.0 &&
                            it.price.isFinite() &&
                            isPriceFresh(it.sourceTimestamp, completedNowMs)
                    }
                    if (verifiedValidItems.isNotEmpty()) {
                        val validPriceMap = verifiedValidItems.associate { (it.symbolKey.ifEmpty { it.id }) to it.price }
                        val validTimestampMap = verifiedValidItems.associate { (it.symbolKey.ifEmpty { it.id }) to it.sourceTimestamp }
                        PriceAlertManager.checkAlertsNow(
                            context = getApplication(),
                            knownPrices = validPriceMap,
                            knownPriceTimestamps = validTimestampMap,
                            allowNetworkFetchForMissingSymbols = false
                        )
                    }

                    // بروزرسانی خودکار تمام ویجت‌های صفحه اصلی (تنها در صورت وجود ویجت فعال)
                    try {
                        WidgetDataSyncHelper.refreshAllWidgetProviders(getApplication())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("GoldCalculatorViewModel", "Widget refresh failed after market fetch: ${e::class.java.simpleName}")
                    }

                    true
                } else {
                    if (hasAuthoritativeNewerDbOrOlderRejection) {
                        try {
                            WidgetDataSyncHelper.refreshAllWidgetProviders(getApplication())
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w("GoldCalculatorViewModel", "Widget refresh failed after authoritative DB sync: ${e::class.java.simpleName}")
                        }
                    }
                    false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("GoldCalculatorViewModel", "Failed fetching live market prices: ${e::class.java.simpleName}")
                evaluatePricesFreshness()
                _uiState.update {
                    it.copy(
                        isMarketUpdating = if (activeMarketFetchToken.get() == fetchToken) false else it.isMarketUpdating,
                        isMarketLive = false
                    )
                }
                false
            } finally {
                // تضمین آزادسازی قطعی نشانگر Loading حتی در صورت Cancellation، بدون دستکاری وضعیت درخواست جدیدتر
                if (activeMarketFetchToken.compareAndSet(fetchToken, 0L)) {
                    _uiState.update { it.copy(isMarketUpdating = false) }
                }
            }
        }
    }

    private fun parseMarketSparklinePoints(raw: String): List<Float> {
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull { token ->
            token.trim().toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }
        }
    }

    private fun computeMarketChangeAmount(
        price: Double,
        changePercent: Double,
        openPrice: Double = 0.0
    ): Double {
        if (!price.isFinite() || price <= 0.0) return 0.0
        val safeOpenPrice = if (openPrice.isFinite() && openPrice > 0.0) openPrice else 0.0
        val raw = if (safeOpenPrice > 0.0) {
            price - safeOpenPrice
        } else if (changePercent.isFinite() && changePercent != 0.0 && changePercent > -99.9) {
            price - (price / (1.0 + (changePercent / 100.0)))
        } else {
            0.0
        }
        return if (raw.isFinite()) raw else 0.0
    }

    private fun mergeMarketItemWithCachedEntity(
        current: MarketItem,
        cached: MarketPriceEntity,
        nowMs: Long
    ): MarketItem {
        val currentHasValidSrc = com.example.data.util.InventoryValuationUtil.isValidPriceTimestamp(current.sourceTimestamp, nowMs)
        val currentHasValidFet = com.example.data.util.InventoryValuationUtil.isValidPriceTimestamp(current.fetchTimestamp, nowMs)
        val currentHasLiveQuote = (current.status == PriceStatus.VALID || current.status == PriceStatus.STALE) &&
            current.price.isFinite() && current.price > 0.0 && current.price < Long.MAX_VALUE.toDouble() &&
            (currentHasValidSrc || currentHasValidFet)

        val cachedSrcValid = com.example.data.util.InventoryValuationUtil.isValidPriceTimestamp(cached.sourceTimestamp, nowMs)
        val cachedFetValid = com.example.data.util.InventoryValuationUtil.isValidPriceTimestamp(cached.fetchTimestamp, nowMs)
        val normalizedCachedSrc = if (cachedSrcValid) cached.sourceTimestamp else 0L
        val normalizedCachedFet = if (cachedFetValid) cached.fetchTimestamp else 0L

        val keepCurrent = when {
            !currentHasLiveQuote -> false
            currentHasValidSrc && cachedSrcValid -> {
                current.sourceTimestamp > normalizedCachedSrc ||
                    (current.sourceTimestamp == normalizedCachedSrc && current.status == PriceStatus.VALID) ||
                    (current.sourceTimestamp == normalizedCachedSrc && current.fetchTimestamp >= normalizedCachedFet)
            }
            currentHasValidSrc && !cachedSrcValid -> true
            !currentHasValidSrc && cachedSrcValid -> false
            else -> current.fetchTimestamp >= normalizedCachedFet
        }
        if (keepCurrent) return current

        val pts = parseMarketSparklinePoints(cached.sparklinePoints)
        val safeChangePercent = if (cached.changePercent.isFinite()) cached.changePercent else 0.0
        val cachedStatus = if (normalizedCachedSrc > 0L || normalizedCachedFet > 0L) PriceStatus.STALE else PriceStatus.SAMPLE
        val sameQuote = current.price == cached.price && current.sourceTimestamp == normalizedCachedSrc
        return current.copy(
            price = cached.price,
            priceFormatted = cached.priceFormatted.ifBlank { PersianFormatters.formatCurrency(cached.price) },
            changePercent = safeChangePercent,
            changeAmount = computeMarketChangeAmount(cached.price, safeChangePercent),
            sparklinePoints = if (pts.isNotEmpty()) pts else if (sameQuote) current.sparklinePoints else emptyList(),
            currency = cached.currency.ifBlank { current.currency },
            status = cachedStatus,
            sourceTimestamp = normalizedCachedSrc,
            fetchTimestamp = normalizedCachedFet
        )
    }

    private fun mergeMarketItemPreferringFresher(
        current: MarketItem,
        candidate: MarketItem,
        candidateWasWritten: Boolean,
        nowMs: Long
    ): MarketItem {
        val currentHasValidSrc = com.example.data.util.InventoryValuationUtil.isValidPriceTimestamp(current.sourceTimestamp, nowMs)
        val currentHasValidFet = com.example.data.util.InventoryValuationUtil.isValidPriceTimestamp(current.fetchTimestamp, nowMs)
        val currentHasRealQuote = (current.status == PriceStatus.VALID || current.status == PriceStatus.STALE) &&
            current.price.isFinite() && current.price > 0.0 && current.price < Long.MAX_VALUE.toDouble() &&
            (currentHasValidSrc || currentHasValidFet)

        val candHasValidSrc = com.example.data.util.InventoryValuationUtil.isValidPriceTimestamp(candidate.sourceTimestamp, nowMs)
        val candHasValidFet = com.example.data.util.InventoryValuationUtil.isValidPriceTimestamp(candidate.fetchTimestamp, nowMs)
        val candHasRealQuote = (candidate.status == PriceStatus.VALID || candidate.status == PriceStatus.STALE) &&
            candidate.price.isFinite() && candidate.price > 0.0 && candidate.price < Long.MAX_VALUE.toDouble() &&
            (candHasValidSrc || candHasValidFet)

        if (!candHasRealQuote) {
            return if (currentHasRealQuote) {
                val safeStatus = if (current.status == PriceStatus.VALID && !isPriceFresh(current.sourceTimestamp, nowMs)) {
                    PriceStatus.STALE
                } else {
                    current.status
                }
                current.copy(status = safeStatus)
            } else {
                candidate
            }
        }
        if (!currentHasRealQuote) return candidate

        val currentIsStrictlyNewer = when {
            currentHasValidSrc && candHasValidSrc -> {
                current.sourceTimestamp > candidate.sourceTimestamp ||
                    (current.sourceTimestamp == candidate.sourceTimestamp && !candidateWasWritten && current.fetchTimestamp > candidate.fetchTimestamp)
            }
            currentHasValidSrc && !candHasValidSrc -> true
            !currentHasValidSrc && candHasValidSrc -> false
            else -> current.fetchTimestamp > candidate.fetchTimestamp
        }
        return if (currentIsStrictlyNewer) {
            val safeStatus = if (current.status == PriceStatus.VALID && !isPriceFresh(current.sourceTimestamp, nowMs)) {
                PriceStatus.STALE
            } else {
                current.status
            }
            current.copy(status = safeStatus)
        } else {
            candidate
        }
    }

    /**
     * بروزرسانی دستی قیمت‌های بازار با کلیک کاربر روی لیبل وضعیت
     * - کلیک‌های متوالی هنگام اجرای درخواست فعال ادغام/نادیده گرفته می‌شوند تا صف نامحدود تشکیل نشود.
     */
    fun refreshMarketPricesManual() {
        if (!manualRefreshInFlight.compareAndSet(false, true)) {
            return
        }
        viewModelScope.launch {
            try {
                if (marketFetchMutex.isLocked) {
                    return@launch
                }
                val isOnline = NetworkUtils.isNetworkAvailable(getApplication())
                if (!isOnline) {
                    _uiState.update { it.copy(isNetworkConnected = false, isMarketUpdating = false, isMarketLive = false) }
                    _toastEvents.emit("اتصال به اینترنت برقرار نیست. لطفاً شبکه خود را بررسی کنید")
                    return@launch
                }
                val isSuccess = fetchLivePricesFromServer()
                if (isSuccess) {
                    _toastEvents.emit("قیمت‌های بازار با موفقیت بروزرسانی شدند")
                } else {
                    _toastEvents.emit("دریافت قیمت‌های بازار ناموفق بود. لطفاً اتصال اینترنت یا سرور را بررسی کنید")
                }
            } finally {
                manualRefreshInFlight.set(false)
            }
        }
    }

    /**
     * پولینگ دوره‌ای قیمت‌ها هر ۳۰ ثانیه (Lifecycle-Aware):
     * - هنگامی که برنامه در پس‌زمینه (ON_STOP) باشد، حلقه به‌طور کامل متوقف شده و هیچ بیدارباش یا درخواست شبکه اجرا نمی‌شود.
     * - با بازگشت به پیش‌زمینه (ON_START)، در صورت گذشت حداقل ۳۰ ثانیه از آخرین تلاش/دریافت، به‌روزرسانی شده و چرخه ۳۰ ثانیه‌ای ادامه می‌یابد.
     * - در صورت کندی یا عدم دسترسی سرور، با تکیه بر lastMarketAttemptEpochMs از Retry Loop پرسرعت جلوگیری می‌شود.
     */
    private fun startMarket30SecondPolling() {
        viewModelScope.launch(Dispatchers.IO) {
            if (!ensureDbCompatible()) return@launch
            isAppForegroundFlow.collectLatest { inForeground ->
                if (!inForeground) return@collectLatest
                while (isActive && isAppForegroundFlow.value) {
                    val lastActivity = maxOf(
                        lastSuccessfulMarketFetchEpochMs.get(),
                        lastMarketAttemptEpochMs.get()
                    )
                    val now = System.currentTimeMillis()
                    val waitMs = if (lastActivity == 0L) {
                        marketPollingIntervalMs
                    } else {
                        (marketPollingIntervalMs - (now - lastActivity)).coerceAtLeast(0L)
                    }
                    if (waitMs > 0L) {
                        delay(waitMs)
                    }
                    if (!isActive || !isAppForegroundFlow.value) break
                    val cycleStart = System.currentTimeMillis()
                    try {
                        val isOnline = NetworkUtils.isNetworkAvailable(getApplication())
                        _uiState.update { it.copy(isNetworkConnected = isOnline) }
                        if (isOnline) {
                            fetchLivePricesFromServer()
                        } else {
                            lastMarketAttemptEpochMs.set(cycleStart)
                            evaluatePricesFreshness()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastMarketAttemptEpochMs.set(cycleStart)
                        Log.w("GoldCalculatorViewModel", "Market polling cycle error: ${e::class.java.simpleName}")
                    }
                    // اطمینان از عدم تشکیل حلقه پرسرعت در شرایط خطای مداوم یا پاسخ سریع ناموفق
                    val elapsedSinceStart = System.currentTimeMillis() - cycleStart
                    if (elapsedSinceStart < marketPollingIntervalMs && lastMarketAttemptEpochMs.get() < cycleStart) {
                        delay(marketPollingIntervalMs - elapsedSinceStart)
                    }
                }
            }
        }
    }

    /**
     * بارگذاری بی‌صدا در پس‌زمینه برای آماده‌سازی تقویم اقتصادی هنگام باز شدن برنامه در صفحه اصلی
     * این آدرس (calender_get.php) داده‌های تقویم را در سمت سرور به‌روزرسانی می‌کند و نیاز به اجرای جاوااسکریپت در مرورگر دارد.
     * با استفاده از WebView نامرئی در پس‌زمینه اجرا می‌شود تا کدهای جاوااسکریپت اجرا شوند.
     */
    fun preloadEconomicCalendar(force: Boolean = false) {
        val app = getApplication<Application>()
        com.example.data.util.EconomicCalendarPreloader.preloadWithWebView(app, force = force)
    }

    fun onMarketSearchQueryChanged(query: String) {
        _uiState.update { it.copy(marketSearchQuery = query) }
    }

    fun onMarketItemClick(item: MarketItem) {
        _uiState.update {
            it.copy(
                selectedMarketItemForChart = item,
                isChartOpen = true
            )
        }
    }

    private var saveGoldSpecsJob: kotlinx.coroutines.Job? = null

    /**
     * بازیابی انتخاب‌ها و مقادیر تکست‌ها از دیتابیس لوکال (Room) پیش از اعلام Ready
     * همراه با کنترل نسل (Generation Guard) جهت جلوگیری از بازنویسی ورودی جدید کاربر.
     */
    private suspend fun loadGoldSpecsBeforeReadyIo() {
        val generationBeforeRead = goldSpecsUserEditGeneration.get()
        try {
            startupPhaseGateForTest?.invoke("BEFORE_GOLD_SPECS_LOAD")
            val saved = goldSpecsDao.getSettings()
            if (saved != null) {
                val restoredGoldType = try {
                    GoldType.valueOf(saved.goldType)
                } catch (_: Exception) {
                    GoldType.GOLD_18K
                }
                val restoredCoinType = try {
                    CoinType.valueOf(saved.selectedCoinType)
                } catch (_: Exception) {
                    CoinType.EMAMI
                }
                // تنها در صورتی که کاربر حین خواندن، ورودی را تغییر نداده باشد، تنظیمات ذخیره‌شده اعمال می‌شوند
                if (goldSpecsUserEditGeneration.get() == generationBeforeRead) {
                    val cleanSavedPrice = saved.goldPriceInput.replace(",", "").replace("،", "").filter { it.isDigit() }.ifEmpty { "23100000" }
                    val cleanSavedWeight = PersianFormatters.sanitizeDecimalInput(saved.weightInput).ifEmpty { "13" }
                    val cleanSavedWage = PersianFormatters.sanitizeDecimalInput(saved.wagePercentInput).ifEmpty { "8" }
                    val cleanSavedProfit = PersianFormatters.sanitizeDecimalInput(saved.profitPercentInput).ifEmpty { "7" }
                    val cleanSavedTax = PersianFormatters.sanitizeDecimalInput(saved.taxPercentInput).ifEmpty { "0" }
                    val cleanSavedWageFixed = PersianFormatters.sanitizeDecimalInput(saved.wageFixedInput).ifEmpty { "0" }
                    val cleanSavedCaratInput = PersianFormatters.sanitizeDecimalInput(saved.caratInput).ifEmpty { "750" }

                    _uiState.update {
                        if (goldSpecsUserEditGeneration.get() != generationBeforeRead) {
                            it
                        } else {
                            it.copy(
                                goldType = restoredGoldType,
                                selectedCoinType = restoredCoinType,
                                goldPriceInput = cleanSavedPrice,
                                weightInput = cleanSavedWeight,
                                ingotUnitWeightInput = if (restoredGoldType == GoldType.GOLD_INGOT) cleanSavedWeight else it.ingotUnitWeightInput,
                                carat = saved.carat,
                                caratInput = cleanSavedCaratInput,
                                wagePercentInput = cleanSavedWage,
                                profitPercentInput = cleanSavedProfit,
                                taxPercentInput = cleanSavedTax,
                                wageFixedInput = cleanSavedWageFixed
                            )
                        }
                    }
                }
            } else if (goldSpecsUserEditGeneration.get() == generationBeforeRead) {
                val state = _uiState.value
                goldSpecsDao.saveSettings(
                    GoldSpecsEntity(
                        id = 1,
                        goldType = state.goldType.name,
                        selectedCoinType = state.selectedCoinType.name,
                        goldPriceInput = state.goldPriceInput,
                        weightInput = state.weightInput,
                        carat = state.carat,
                        caratInput = state.caratInput,
                        wagePercentInput = state.wagePercentInput,
                        profitPercentInput = state.profitPercentInput,
                        taxPercentInput = state.taxPercentInput,
                        wageFixedInput = state.wageFixedInput,
                        lastUpdated = System.currentTimeMillis()
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("GoldCalculatorViewModel", "Failed loading saved gold specs: ${e::class.java.simpleName}")
        } finally {
            goldSpecsInitialLoadCompleted.set(true)
        }
    }

    /**
     * ذخیره پایدار آخرین انتخاب‌ها و مقدار تکست‌های بخش مشخصات و قیمت طلا در پایگاه‌داده Room.
     * - برای ویرایش‌های کاربر، نسل ورودی بلافاصله افزایش می‌یابد تا بارگذاری دیررس تنظیمات آن را بازنویسی نکند.
     * - ذخیره خودکار غیرکاربری (مانند calculateNow) پیش از تکمیل بارگذاری اولیه مسدود است تا تنظیمات ذخیره‌شده با پیش‌فرض بازنویسی نشوند.
     */
    fun saveGoldSpecsToDb(immediate: Boolean = false, isUserEdit: Boolean = true) {
        if (isUserEdit) {
            goldSpecsUserEditGeneration.incrementAndGet()
        } else if (!goldSpecsInitialLoadCompleted.get()) {
            return
        }
        saveGoldSpecsJob?.cancel()
        saveGoldSpecsJob = viewModelScope.launch(Dispatchers.IO) {
            if (!immediate) {
                delay(250)
            }
            if (!ensureDbCompatible()) return@launch
            if (!isUserEdit && !goldSpecsInitialLoadCompleted.get()) return@launch
            val state = _uiState.value
            val entity = GoldSpecsEntity(
                id = 1,
                goldType = state.goldType.name,
                selectedCoinType = state.selectedCoinType.name,
                goldPriceInput = state.goldPriceInput,
                weightInput = state.weightInput,
                carat = state.carat,
                caratInput = state.caratInput,
                wagePercentInput = state.wagePercentInput,
                profitPercentInput = state.profitPercentInput,
                taxPercentInput = state.taxPercentInput,
                wageFixedInput = state.wageFixedInput,
                lastUpdated = System.currentTimeMillis()
            )
            goldSpecsDao.saveSettings(entity)
        }
    }

    private fun findCoinMarketItem(coinType: CoinType, marketItems: List<MarketItem>): MarketItem? {
        return CoinType.findMarketItem(coinType, marketItems)
    }

    private fun formatCleanDecimal(value: Double): String {
        if (value <= 0.0) return "0"
        return try {
            java.math.BigDecimal.valueOf(value)
                .setScale(4, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString()
        } catch (_: Exception) {
            value.toString()
        }
    }

    private fun resolveIngotUnitWeight(item: com.example.data.db.GoldItemEntity): Double {
        val qty = item.quantity.coerceAtLeast(1)
        val candidateUnit = item.weight / qty.toDouble()
        val matchedDivided = com.example.ui.components.IngotWeightOption.ALL_OPTIONS.any {
            kotlin.math.abs(it.weightGrams - candidateUnit) < 0.001
        }
        val matchedRaw = qty > 1 && com.example.ui.components.IngotWeightOption.ALL_OPTIONS.any {
            kotlin.math.abs(it.weightGrams - item.weight) < 0.001
        }
        return when {
            matchedDivided -> candidateUnit
            matchedRaw -> item.weight
            else -> candidateUnit.coerceAtLeast(0.0)
        }
    }

    private fun resolveParsianUnitWeight(item: com.example.data.db.GoldItemEntity): Double {
        val qty = item.quantity.coerceAtLeast(1)
        val candidateUnit = item.weight / qty.toDouble()
        val matchedDivided = com.example.ui.components.ParsianWeightOption.ALL_OPTIONS.any {
            kotlin.math.abs(it.weightGrams - candidateUnit) < 0.001
        }
        val matchedRaw = qty > 1 && com.example.ui.components.ParsianWeightOption.ALL_OPTIONS.any {
            kotlin.math.abs(it.weightGrams - item.weight) < 0.001
        }
        return when {
            matchedDivided -> candidateUnit
            matchedRaw -> item.weight
            else -> candidateUnit.coerceAtLeast(0.0)
        }
    }

    private fun buildIngotTitleWithWeight(baseTitle: String, unitWeightGrams: Double): String {
        val matchedOpt = com.example.ui.components.IngotWeightOption.ALL_OPTIONS.find {
            kotlin.math.abs(it.weightGrams - unitWeightGrams) < 0.001
        }
        val weightLabel = matchedOpt?.label ?: "${PersianFormatters.formatWeight(unitWeightGrams)} گرم"
        val cleanBase = baseTitle.trim()
        return when {
            cleanBase.isBlank() -> "شمش $weightLabel"
            cleanBase.contains("سوت") || cleanBase.contains("گرم") || cleanBase.contains("کیلو") || cleanBase.contains("اونس") -> cleanBase
            else -> "$cleanBase - $weightLabel"
        }
    }

    private fun resolveInventoryItemFromListStrict(
        items: List<com.example.data.db.GoldItemEntity>,
        rawBarcode: String
    ): com.example.data.db.InventoryLookupResult {
        return com.example.data.db.DatabaseTargetedQueries.resolveInventoryFromListStrict(
            items = items,
            rawBarcode = rawBarcode
        )
    }

    private suspend fun resolveInventoryItemByBarcodeOrSerialStrict(
        rawBarcode: String
    ): com.example.data.db.InventoryLookupResult {
        return com.example.data.db.DatabaseTargetedQueries.resolveInventoryByBarcodeOrSerialStrict(
            inventoryDao = inventoryDao,
            rawBarcode = rawBarcode
        )
    }

    private fun formatAmbiguousBarcodeMessage(rawBarcode: String, matchCount: Int): String {
        return "⛔ بارکد «$rawBarcode» بین ${PersianFormatters.toPersianDigits(matchCount.toString())} کالای متداخل در انبار مشترک است؛ برای جلوگیری از تغییر اشتباه موجودی، عملیات متوقف شد."
    }

    fun emitToast(message: String) {
        viewModelScope.launch {
            _toastEvents.emit(message)
        }
    }

    fun onGoldTypeSelected(goldType: GoldType) {
        val currentState = _uiState.value
        val wasStandardCoin = currentState.goldType == GoldType.COIN && currentState.selectedCoinType != CoinType.PARSIAN
        val restored18kPrice = if (wasStandardCoin) {
            val gold18Match = currentState.marketItems.find { it.id == "gold18" || it.id == "gold_18k" || it.symbolKey == "gold18" }
            val raw18k = gold18Match?.priceFormatted ?: "23,100,000"
            raw18k.replace(",", "").replace("،", "").filter { it.isDigit() }.ifEmpty { "23100000" }
        } else {
            currentState.goldPriceInput
        }

        when (goldType) {
            GoldType.GOLD_18K -> {
                _uiState.update {
                    it.copy(
                        goldType = goldType,
                        carat = 750,
                        caratInput = "750",
                        assayNumberInput = "",
                        goldPriceInput = restored18kPrice,
                        wagePercentInput = "8",
                        profitPercentInput = "7",
                        taxPercentInput = "0",
                        invoiceItemTitleInput = goldType.title,
                        isGoldTypeDropdownOpen = false
                    )
                }
            }
            GoldType.GOLD_24K -> {
                _uiState.update {
                    it.copy(
                        goldType = goldType,
                        carat = 999,
                        caratInput = "999",
                        assayNumberInput = "",
                        goldPriceInput = restored18kPrice,
                        wagePercentInput = "5",
                        profitPercentInput = "5",
                        taxPercentInput = "0",
                        invoiceItemTitleInput = goldType.title,
                        isGoldTypeDropdownOpen = false
                    )
                }
            }
            GoldType.GOLD_NO_WAGE -> {
                _uiState.update {
                    it.copy(
                        goldType = goldType,
                        carat = 750,
                        caratInput = "750",
                        assayNumberInput = "",
                        goldPriceInput = restored18kPrice,
                        wagePercentInput = "0",
                        profitPercentInput = "5",
                        taxPercentInput = "0",
                        invoiceItemTitleInput = goldType.title,
                        isGoldTypeDropdownOpen = false
                    )
                }
            }
            GoldType.GOLD_MELTED -> {
                _uiState.update {
                    it.copy(
                        goldType = goldType,
                        carat = 750,
                        caratInput = "750",
                        goldPriceInput = restored18kPrice,
                        quantityInput = "1",
                        wagePercentInput = "0",
                        profitPercentInput = "1",
                        taxPercentInput = "0",
                        invoiceItemTitleInput = goldType.title,
                        isGoldTypeDropdownOpen = false
                    )
                }
            }
            GoldType.GOLD_INGOT -> {
                val unitW = PersianFormatters.parseAmount(currentState.ingotUnitWeightInput).let { if (it > 0.0) it else 1.0 }
                val count = currentState.quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1
                val totalW = unitW * count
                _uiState.update {
                    it.copy(
                        goldType = goldType,
                        carat = 999,
                        caratInput = "999",
                        assayNumberInput = "",
                        goldPriceInput = restored18kPrice,
                        ingotUnitWeightInput = formatCleanDecimal(unitW),
                        weightInput = formatCleanDecimal(totalW),
                        quantityInput = count.toString(),
                        wagePercentInput = "0",
                        profitPercentInput = "5",
                        taxPercentInput = "0",
                        invoiceItemTitleInput = buildIngotTitleWithWeight("شمش طلا", unitW),
                        isGoldTypeDropdownOpen = false
                    )
                }
            }
            GoldType.COIN -> {
                val currentCoin = _uiState.value.selectedCoinType
                val match = findCoinMarketItem(currentCoin, _uiState.value.marketItems)
                val defaultPrice = if (currentCoin == CoinType.PARSIAN) {
                    match?.priceFormatted ?: "23,100,000"
                } else {
                    match?.priceFormatted ?: PersianFormatters.formatCurrency(currentCoin.defaultPrice)
                }
                val cleanDefaultPrice = defaultPrice.replace(",", "").replace("،", "").filter { it.isDigit() }.ifEmpty { "23100000" }
                val isParsian = currentCoin == CoinType.PARSIAN
                val unitW = PersianFormatters.parseAmount(currentState.parsianUnitWeightInput).let { if (it > 0.0) it else 1.0 }
                val count = currentState.quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1
                _uiState.update {
                    it.copy(
                        goldType = goldType,
                        carat = currentCoin.carat,
                        caratInput = currentCoin.carat.toString(),
                        assayNumberInput = "",
                        goldPriceInput = cleanDefaultPrice,
                        parsianUnitWeightInput = if (isParsian) formatCleanDecimal(unitW) else it.parsianUnitWeightInput,
                        weightInput = if (isParsian) formatCleanDecimal(unitW * count) else "1",
                        quantityInput = if (isParsian) count.toString() else it.quantityInput,
                        wagePercentInput = "0",
                        profitPercentInput = "0",
                        taxPercentInput = "0",
                        invoiceItemTitleInput = currentCoin.title,
                        isGoldTypeDropdownOpen = false
                    )
                }
            }
        }
        calculateNow()
        saveGoldSpecsToDb(immediate = true)
    }

    fun onCoinTypeSelected(coinType: CoinType) {
        val currentState = _uiState.value
        val match = findCoinMarketItem(coinType, currentState.marketItems)
        val priceStr = if (coinType == CoinType.PARSIAN) {
            match?.priceFormatted ?: "23,100,000"
        } else {
            match?.priceFormatted ?: PersianFormatters.formatCurrency(coinType.defaultPrice)
        }
        val cleanPriceStr = priceStr.replace(",", "").replace("،", "").filter { it.isDigit() }.ifEmpty { "23100000" }
        val isParsian = coinType == CoinType.PARSIAN
        val unitW = PersianFormatters.parseAmount(currentState.parsianUnitWeightInput).let { if (it > 0.0) it else 1.0 }
        val count = currentState.quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1

        _uiState.update {
            it.copy(
                selectedCoinType = coinType,
                carat = coinType.carat,
                caratInput = coinType.carat.toString(),
                goldPriceInput = cleanPriceStr,
                parsianUnitWeightInput = if (isParsian) formatCleanDecimal(unitW) else it.parsianUnitWeightInput,
                weightInput = if (isParsian) formatCleanDecimal(unitW * count) else "1",
                quantityInput = if (isParsian) count.toString() else it.quantityInput,
                wagePercentInput = "0",
                profitPercentInput = "0",
                taxPercentInput = "0",
                invoiceItemTitleInput = coinType.title,
                isCoinTypeDropdownOpen = false
            )
        }
        calculateNow()
        saveGoldSpecsToDb(immediate = true)
    }

    fun setCoinTypeDropdownOpen(open: Boolean) {
        _uiState.update { it.copy(isCoinTypeDropdownOpen = open) }
    }

    fun setGoldTypeDropdownOpen(open: Boolean) {
        _uiState.update { it.copy(isGoldTypeDropdownOpen = open) }
    }

    fun onGoldPriceChanged(value: String) {
        val clean = PersianFormatters.normalizeToEnglishDigits(value)
            .replace(",", "")
            .replace("،", "")
            .replace("٫", "")
            .filter { it.isDigit() }
        val price18k = clean.toLongOrNull() ?: 0L
        val mesghalStr = if (price18k > 0L) {
            val mesghalExact = MoneyMath.gramToMesghalPrice(price18k)
            (((mesghalExact + 500L) / 1000L) * 1000L).toString()
        } else ""

        _uiState.update {
            it.copy(
                goldPriceInput = clean,
                mesghalPriceInput = if (it.isSellerMode) mesghalStr else it.mesghalPriceInput
            )
        }
        calculateNow()
        saveGoldSpecsToDb(immediate = false)
    }

    /**
     * Updates goldPriceInput with the current live market rate when the user taps on the price label.
     * نکته مهم: موتور محاسبه‌گر برای تمام انواع طلا (۱۸ عیار، ۲۴ عیار، بدون اجرت، آبشده، شمش و سکه پارسیان)
     * همیشه نرخ پایه هر گرم طلای ۱۸ عیار (۷۵۰) را دریافت می‌کند و خودش ضریب (عیار ÷ ۷۵۰) را اعمال می‌نماید.
     */
    fun applyCurrentLivePriceToInput() {
        val state = _uiState.value
        val isStandardBankCoin = state.goldType == GoldType.COIN && state.selectedCoinType != CoinType.PARSIAN
        val currentPriceStr = if (isStandardBankCoin) {
            val match = findCoinMarketItem(state.selectedCoinType, state.marketItems)
            match?.priceFormatted ?: PersianFormatters.formatCurrency(state.selectedCoinType.defaultPrice)
        } else {
            val item = state.marketItems.find { it.id == "gold18" || it.id == "gold_18k" || it.symbolKey == "gold18" }
            item?.priceFormatted ?: "23,100,000"
        }
        val cleanPrice = PersianFormatters.normalizeToEnglishDigits(currentPriceStr)
            .replace(",", "")
            .replace("،", "")
            .filter { it.isDigit() }
            .ifEmpty { "23100000" }
        val price18k = cleanPrice.toLongOrNull() ?: 0L
        val mesghalStr = if (!isStandardBankCoin && price18k > 0L) {
            val mesghalExact = MoneyMath.gramToMesghalPrice(price18k)
            (((mesghalExact + 500L) / 1000L) * 1000L).toString()
        } else {
            state.mesghalPriceInput
        }
        _uiState.update {
            it.copy(
                goldPriceInput = cleanPrice,
                mesghalPriceInput = if (it.isSellerMode && !isStandardBankCoin) mesghalStr else it.mesghalPriceInput
            )
        }
        calculateNow()
        saveGoldSpecsToDb(immediate = true)
        viewModelScope.launch {
            _toastEvents.emit("قیمت بروز درج شد: ${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(cleanPrice.toLongOrNull() ?: 23_100_000L))} تومان")
        }
    }

    /**
     * Updates mesghalPriceInput with the current live market mesghal rate
     */
    fun applyCurrentLiveMesghalPriceToInput() {
        val state = _uiState.value
        val mesghalItem = state.marketItems.find { it.id == "mesghal" || it.id == "abshodeh" || it.symbolKey == "mesghal" || it.symbolKey == "abshodeh" }
        val mesghalPriceStr = if (mesghalItem != null && mesghalItem.price > 0) {
            mesghalItem.priceFormatted
        } else {
            val gold18Item = state.marketItems.find { it.id == "gold18" || it.id == "gold_18k" || it.symbolKey == "gold18" }
            val price18k = gold18Item?.price?.let { MoneyMath.tomanFromDoubleOrZero(it) }?.takeIf { it > 0L } ?: 23_100_000L
            val mesghalExact = MoneyMath.gramToMesghalPrice(price18k)
            val mesghalRounded = ((mesghalExact + 500L) / 1000L) * 1000L
            PersianFormatters.formatCurrency(mesghalRounded)
        }
        val cleanMesghal = mesghalPriceStr.replace(",", "").replace("،", "").filter { it.isDigit() }.ifEmpty { "100065000" }
        onMesghalPriceChanged(cleanMesghal)
        viewModelScope.launch {
            _toastEvents.emit("مظنه روز درج شد: ${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(cleanMesghal.toLongOrNull() ?: 100_065_000L))} تومان")
        }
    }

    fun onWeightChanged(value: String) {
        val clean = PersianFormatters.sanitizeDecimalInput(value)
        _uiState.update { it.copy(weightInput = clean) }
        if (_uiState.value.isSellerMode) {
            calculateNow()
        }
        saveGoldSpecsToDb(immediate = false)
    }

    fun onCaratChanged(value: String) {
        val clean = PersianFormatters.normalizeToEnglishDigits(value).filter { it.isDigit() }
        val parsedCarat = clean.toIntOrNull() ?: 750
        _uiState.update {
            it.copy(
                caratInput = clean,
                carat = parsedCarat
            )
        }
        calculateNow()
        saveGoldSpecsToDb(immediate = false)
    }

    fun onAssayNumberChanged(value: String) {
        _uiState.update { it.copy(assayNumberInput = value) }
    }

    fun onCaratSelected(carat: Int) {
        _uiState.update { it.copy(carat = carat, caratInput = carat.toString(), isCaratDropdownOpen = false) }
        calculateNow()
        saveGoldSpecsToDb(immediate = true)
    }

    fun setCaratDropdownOpen(open: Boolean) {
        _uiState.update { it.copy(isCaratDropdownOpen = open) }
    }

    fun onProfitPercentChanged(value: String) {
        val clean = PersianFormatters.sanitizeDecimalInput(value)
        _uiState.update { it.copy(profitPercentInput = clean) }
        if (_uiState.value.isSellerMode) {
            calculateNow()
        }
        saveGoldSpecsToDb(immediate = false)
    }

    fun onWagePercentChanged(value: String) {
        val clean = PersianFormatters.sanitizeDecimalInput(value)
        _uiState.update { it.copy(wagePercentInput = clean) }
        if (_uiState.value.isSellerMode) {
            calculateNow()
        }
        saveGoldSpecsToDb(immediate = false)
    }

    fun onWageFixedChanged(value: String) {
        val clean = PersianFormatters.sanitizeDecimalInput(value)
        _uiState.update { it.copy(wageFixedInput = clean) }
        if (_uiState.value.isSellerMode) {
            calculateNow()
        }
        saveGoldSpecsToDb(immediate = false)
    }

    fun onTaxPercentChanged(value: String) {
        val clean = PersianFormatters.sanitizeDecimalInput(value)
        _uiState.update { it.copy(taxPercentInput = clean) }
        if (_uiState.value.isSellerMode) {
            calculateNow()
        }
        saveGoldSpecsToDb(immediate = false)
    }

    fun onTabSelected(tab: NavigationTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun setDetailsSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isDetailsSheetOpen = open) }
    }

    fun setHistorySheetOpen(open: Boolean) {
        _uiState.update { it.copy(isHistoryOpen = open) }
    }

    fun setChartSheetOpen(open: Boolean, preSelectedSymbolKey: String? = null) {
        _uiState.update {
            val item = if (preSelectedSymbolKey != null) {
                it.marketItems.find { m -> m.symbolKey == preSelectedSymbolKey || m.id == preSelectedSymbolKey }
            } else {
                it.selectedMarketItemForChart ?: it.marketItems.find { m -> m.id == "gold18" || m.id == "gold_18k" }
            }
            it.copy(
                isChartOpen = open,
                selectedMarketItemForChart = if (!open) null else item
            )
        }
    }

    fun setMarketStatusSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isMarketStatusOpen = open) }
    }

    fun setMarketCategoryFilter(category: String) {
        _uiState.update { it.copy(selectedMarketCategoryFilter = category) }
    }

    fun setBankCalculatorSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isBankCalculatorOpen = open) }
    }

    fun setScannerSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isScannerOpen = open) }
    }

    fun setCurrencyConvertSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isCurrencyConvertOpen = open) }
    }

    fun setWalletSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isWalletOpen = open) }
    }

    fun requestProtectedWalletOpen() {
        _uiState.update { it.copy(pendingProtectedWalletOpen = true) }
    }

    fun clearPendingProtectedWalletOpen() {
        _uiState.update { it.copy(pendingProtectedWalletOpen = false) }
    }

    fun setProfileSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isProfileOpen = open) }
    }

    fun setSettingsSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isSettingsOpen = open) }
    }

    private fun loadAppearanceSettingsIo(app: Application) {
        val dark = AppearancePreferences.isDarkTheme(app)
        val glass = AppearancePreferences.isGlassCards(app)
        val showIllustrations = AppearancePreferences.isShowMarketItemIllustrations(app)
        val preset = AppearancePreferences.getWallpaperPreset(app)
        val uri = AppearancePreferences.getCustomWallpaperUri(app)
        val biometric = BiometricSecurityManager.isWalletLockEnabled(app)
        val seller = SellerProfilePreferences.getProfile(app)
        val isSeller = SellerProfilePreferences.isSellerMode(app)
        val initial18k = PersianFormatters.parseToman(_uiState.value.goldPriceInput)
        val initialMesghal = if (initial18k > 0L) (((MoneyMath.gramToMesghalPrice(initial18k) + 500L) / 1000L) * 1000L).toString() else ""
        val invPrefs = app.getSharedPreferences("inventory_prefs", android.content.Context.MODE_PRIVATE)
        val catsJson = invPrefs.getString("categories_json", null)
        val savedCategories = if (!catsJson.isNullOrBlank()) {
            try {
                val arr = org.json.JSONArray(catsJson)
                val list = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val c = arr.optString(i, "").trim()
                    if (c.isNotBlank() && !list.contains(c)) list.add(c)
                }
                list.takeIf { it.isNotEmpty() }
            } catch (_: Exception) {
                null
            }
        } else null
        val bankAccounts = SellerProfilePreferences.getBankAccounts(app)
        val resolvedUpdateUrl = com.example.data.util.StoreDetectionManager.getUpdateUrl(app)
        val hasSeenWelcome = com.example.ui.screens.WelcomePreferences.hasSeenWelcome(app)
        val defaultItems = if (_uiState.value.marketItems.isEmpty()) buildDefaultMarketItems() else _uiState.value.marketItems
        _uiState.update {
            it.copy(
                isDarkTheme = dark,
                isGlassCardsEnabled = glass,
                isShowMarketItemIllustrations = showIllustrations,
                wallpaperPresetId = preset,
                customWallpaperUri = uri,
                isWalletBiometricEnabled = biometric,
                sellerStoreName = seller.storeName,
                sellerPhone = seller.phone,
                sellerAddress = seller.address,
                sellerLogoPath = seller.logoPath,
                isSellerProfileEnabled = seller.isEnabled,
                isSellerMode = isSeller,
                mesghalPriceInput = if (isSeller) initialMesghal else "",
                sellerBankAccounts = bankAccounts,
                inventoryCategories = savedCategories ?: it.inventoryCategories,
                updateUrl = resolvedUpdateUrl,
                showWelcomeDialog = !hasSeenWelcome,
                marketItems = defaultItems
            )
        }
    }

    fun toggleSellerMode(enabled: Boolean) {
        invalidateExternalBarcodeContext()
        val app = getApplication<Application>()
        SellerProfilePreferences.setSellerMode(app, enabled)
        val initial18k = PersianFormatters.parseToman(_uiState.value.goldPriceInput)
        val mesghal = if (initial18k > 0L) (((MoneyMath.gramToMesghalPrice(initial18k) + 500L) / 1000L) * 1000L).toString() else ""
        _uiState.update {
            it.copy(
                isSellerMode = enabled,
                mesghalPriceInput = if (enabled && it.mesghalPriceInput.isEmpty()) mesghal else it.mesghalPriceInput,
                invoiceMode = if (!enabled) com.example.ui.viewmodel.InvoiceMode.SELL else it.invoiceMode
            )
        }
        syncExternalBarcodeRouting()
        calculateNow()
        viewModelScope.launch {
            _toastEvents.emit(if (enabled) "حالت فروشگاه فعال شد" else "حالت فروشگاه غیرفعال شد")
        }
    }

    fun onMesghalPriceChanged(value: String) {
        val clean = PersianFormatters.normalizeToEnglishDigits(value)
            .replace(",", "")
            .replace("،", "")
            .replace("٫", "")
            .filter { it.isDigit() }
        val mesghal = clean.toLongOrNull() ?: 0L
        val price18kRounded = if (mesghal > 0L) {
            val exact = MoneyMath.mesghalToGramPrice(mesghal)
            ((exact + 250L) / 500L) * 500L
        } else 0L

        _uiState.update {
            it.copy(
                mesghalPriceInput = clean,
                goldPriceInput = if (price18kRounded > 0L) price18kRounded.toString() else it.goldPriceInput
            )
        }
        calculateNow()
        saveGoldSpecsToDb(immediate = false)
    }

    fun onStoneDeductionChanged(value: String) {
        val clean = PersianFormatters.sanitizeDecimalInput(value)
        _uiState.update { it.copy(stoneDeductionInput = clean) }
        calculateNow()
    }

    fun onAccessoriesPriceChanged(value: String) {
        val clean = PersianFormatters.normalizeToEnglishDigits(value)
            .replace(",", "")
            .replace("،", "")
            .replace("٫", "")
            .filter { it.isDigit() }
        _uiState.update { it.copy(accessoriesPriceInput = clean) }
        calculateNow()
    }

    fun onDiscountAmountChanged(value: String) {
        val clean = PersianFormatters.normalizeToEnglishDigits(value)
            .replace(",", "")
            .replace("،", "")
            .replace("٫", "")
            .filter { it.isDigit() }
        _uiState.update { it.copy(discountAmountInput = clean) }
        calculateNow()
    }

    fun onIngotUnitWeightSelected(weightStr: String) {
        val clean = PersianFormatters.sanitizeDecimalInput(weightStr)
        val unitWeight = clean.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val currentState = _uiState.value
        val count = currentState.quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val totalWeightStr = formatCleanDecimal(unitWeight * count)
        val updatedTitle = if (currentState.scannedBarcode.isNullOrBlank()) {
            buildIngotTitleWithWeight("شمش طلا", unitWeight)
        } else {
            currentState.invoiceItemTitleInput
        }
        _uiState.update {
            it.copy(
                ingotUnitWeightInput = clean,
                weightInput = totalWeightStr,
                invoiceItemTitleInput = updatedTitle
            )
        }
        calculateNow()
        saveGoldSpecsToDb(immediate = true)
    }

    fun onParsianUnitWeightSelected(weightStr: String) {
        val clean = PersianFormatters.sanitizeDecimalInput(weightStr)
        val unitWeight = clean.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val currentState = _uiState.value
        val count = currentState.quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val totalWeightStr = formatCleanDecimal(unitWeight * count)
        _uiState.update {
            it.copy(
                parsianUnitWeightInput = clean,
                weightInput = totalWeightStr
            )
        }
        calculateNow()
        saveGoldSpecsToDb(immediate = true)
    }

    private fun isPackagedScannedQuantityLocked(state: CalculatorUiState): Boolean {
        return state.invoiceMode != InvoiceMode.BUY &&
            !state.scannedBarcode.isNullOrBlank() &&
            (state.goldType == GoldType.COIN || state.goldType == GoldType.GOLD_INGOT)
    }

    fun onQuantityInputChanged(value: String) {
        val currentState = _uiState.value
        if (isPackagedScannedQuantityLocked(currentState)) {
            if (currentState.quantityInput != "1") {
                _uiState.update { it.copy(quantityInput = "1") }
                calculateNow()
            }
            viewModelScope.launch {
                _toastEvents.emit("برای اقلام بسته‌بندی و سریالی، هر بارکد معادل ۱ عدد است؛ برای افزودن عدد بعدی، سریال آن را اسکن کنید.")
            }
            return
        }
        val clean = PersianFormatters.normalizeToEnglishDigits(value)
            .replace(",", "")
            .replace("،", "")
            .replace("٫", "")
            .filter { it.isDigit() }
        val isParsian = currentState.goldType == GoldType.COIN && currentState.selectedCoinType == CoinType.PARSIAN
        val newTotalWeight = if (currentState.goldType == GoldType.GOLD_INGOT || isParsian) {
            val unitRaw = if (currentState.goldType == GoldType.GOLD_INGOT) currentState.ingotUnitWeightInput else currentState.parsianUnitWeightInput
            val unitW = PersianFormatters.parseAmount(unitRaw).coerceAtLeast(0.0)
            val qty = clean.toIntOrNull()?.coerceAtLeast(1) ?: 1
            if (clean.isNotEmpty() && unitW > 0.0) formatCleanDecimal(unitW * qty) else currentState.weightInput
        } else {
            currentState.weightInput
        }
        _uiState.update { it.copy(quantityInput = clean, weightInput = newTotalWeight) }
        calculateNow()
    }

    fun incrementQuantity() {
        val currentState = _uiState.value
        if (isPackagedScannedQuantityLocked(currentState)) {
            viewModelScope.launch {
                _toastEvents.emit("برای اقلام بسته‌بندی و سریالی، هر بارکد معادل ۱ عدد است؛ برای افزودن عدد بعدی، سریال آن را اسکن کنید.")
            }
            return
        }
        val current = currentState.quantityInput.toIntOrNull() ?: 1
        val newCount = current + 1
        val isParsian = currentState.goldType == GoldType.COIN && currentState.selectedCoinType == CoinType.PARSIAN
        val newTotalWeight = if (currentState.goldType == GoldType.GOLD_INGOT || isParsian) {
            val unitRaw = if (currentState.goldType == GoldType.GOLD_INGOT) currentState.ingotUnitWeightInput else currentState.parsianUnitWeightInput
            val unitW = PersianFormatters.parseAmount(unitRaw).coerceAtLeast(0.0)
            if (unitW > 0.0) formatCleanDecimal(unitW * newCount) else currentState.weightInput
        } else {
            currentState.weightInput
        }
        _uiState.update { it.copy(quantityInput = newCount.toString(), weightInput = newTotalWeight) }
        calculateNow()
    }

    fun decrementQuantity() {
        val currentState = _uiState.value
        if (isPackagedScannedQuantityLocked(currentState)) {
            return
        }
        val current = currentState.quantityInput.toIntOrNull() ?: 1
        val newCount = (current - 1).coerceAtLeast(1)
        val isParsian = currentState.goldType == GoldType.COIN && currentState.selectedCoinType == CoinType.PARSIAN
        val newTotalWeight = if (currentState.goldType == GoldType.GOLD_INGOT || isParsian) {
            val unitRaw = if (currentState.goldType == GoldType.GOLD_INGOT) currentState.ingotUnitWeightInput else currentState.parsianUnitWeightInput
            val unitW = PersianFormatters.parseAmount(unitRaw).coerceAtLeast(0.0)
            if (unitW > 0.0) formatCleanDecimal(unitW * newCount) else currentState.weightInput
        } else {
            currentState.weightInput
        }
        _uiState.update { it.copy(quantityInput = newCount.toString(), weightInput = newTotalWeight) }
        calculateNow()
    }

    fun onInvoiceItemTitleChanged(title: String) {
        _uiState.update { it.copy(invoiceItemTitleInput = title) }
    }

    fun setIssueInvoiceSheetOpen(open: Boolean) {
        if (open && SubscriptionManager.isSubscriptionExpired()) {
            viewModelScope.launch {
                _toastEvents.emit(SubscriptionManager.EXPIRED_MESSAGE)
            }
            return
        }
        _uiState.update {
            it.copy(
                isIssueInvoiceSheetOpen = open,
                suppressAutoCreditForPartialReturn = if (open) it.suppressAutoCreditForPartialReturn else false
            )
        }
    }

    fun setSellerInvoicesSheetOpen(open: Boolean) {
        if (open && SubscriptionManager.isSubscriptionExpired()) {
            viewModelScope.launch {
                _toastEvents.emit(SubscriptionManager.EXPIRED_MESSAGE)
            }
            return
        }
        _uiState.update { it.copy(isSellerInvoicesSheetOpen = open) }
        syncExternalBarcodeRouting()
    }

    fun setDirectGoldBalanceDialogOpen(open: Boolean) {
        if (open && SubscriptionManager.isSubscriptionExpired()) {
            viewModelScope.launch {
                _toastEvents.emit(SubscriptionManager.EXPIRED_MESSAGE)
            }
            return
        }
        _uiState.update { it.copy(isDirectGoldBalanceDialogOpen = open) }
        syncExternalBarcodeRouting()
    }

    fun setDirectSalesReportDialogOpen(open: Boolean) {
        if (open && SubscriptionManager.isSubscriptionExpired()) {
            viewModelScope.launch {
                _toastEvents.emit(SubscriptionManager.EXPIRED_MESSAGE)
            }
            return
        }
        _uiState.update { it.copy(isDirectSalesReportDialogOpen = open) }
        syncExternalBarcodeRouting()
    }

    fun setCustomersSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isCustomersSheetOpen = open) }
    }

    fun setInventorySheetOpen(open: Boolean) {
        _uiState.update { it.copy(isInventorySheetOpen = open) }
    }

    fun setBarcodeScannerOpen(open: Boolean) {
        _uiState.update { it.copy(isBarcodeScannerOpen = open) }
    }

    fun setInventorySearchQuery(query: String) {
        _uiState.update { it.copy(inventorySearchQuery = query) }
    }

    fun setInventoryStatusFilter(filter: String) {
        _uiState.update { it.copy(inventoryStatusFilter = filter) }
    }

    fun setInventoryLocationFilter(filter: String) {
        _uiState.update { it.copy(inventoryLocationFilter = filter) }
    }

    private suspend fun notifyLocationTransferResult(
        result: LocationTransferResult,
        onResult: ((LocationTransferResult) -> Unit)?
    ) {
        if (onResult != null) {
            withContext(Dispatchers.Main) {
                try {
                    onResult(result)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("GoldCalculatorViewModel", "Location transfer callback failed: ${e::class.java.simpleName}")
                }
            }
        }
        if (result.message.isNotBlank()) {
            try {
                _toastEvents.emit(result.message)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    fun updateInventoryItemLocation(
        id: Long,
        newLocation: String,
        onResult: ((LocationTransferResult) -> Unit)? = null
    ) {
        val cleanLoc = newLocation.trim()
        viewModelScope.launch(Dispatchers.IO) {
            if (!ensureDbCompatible()) {
                notifyLocationTransferResult(
                    LocationTransferResult(
                        succeeded = false,
                        targetLocation = cleanLoc
                    ),
                    onResult
                )
                return@launch
            }
            if (cleanLoc !in com.example.data.db.GoldItemEntity.ALL_LOCATIONS) {
                notifyLocationTransferResult(
                    LocationTransferResult(
                        succeeded = false,
                        targetLocation = cleanLoc,
                        message = "⛔ موقعیت انتخاب‌شده معتبر نیست."
                    ),
                    onResult
                )
                return@launch
            }
            val result = try {
                financialMutex.withLock {
                    db.withTransaction {
                        val snapshot = inventoryDao.getLocationSnapshotById(id)
                            ?: return@withTransaction LocationTransferResult(
                                succeeded = false,
                                targetLocation = cleanLoc,
                                missingIds = listOf(id),
                                message = "⛔ قطعه موردنظر در انبار یافت نشد."
                            )
                        if (!snapshot.isActive || snapshot.status != com.example.data.db.GoldItemEntity.STATUS_AVAILABLE) {
                            return@withTransaction LocationTransferResult(
                                succeeded = false,
                                targetLocation = cleanLoc,
                                blockedIds = listOf(id),
                                message = "⛔ تغییر موقعیت فقط برای قطعات فعال با وضعیت «موجود» مجاز است."
                            )
                        }
                        if (snapshot.location == cleanLoc) {
                            return@withTransaction LocationTransferResult(
                                succeeded = true,
                                targetLocation = cleanLoc,
                                alreadyAtTargetIds = listOf(id),
                                message = "«${snapshot.title}» از قبل در «$cleanLoc» قرار دارد."
                            )
                        }
                        onBeforeLocationUpdateForTest?.invoke(id)
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        val updatedRows = inventoryDao.updateLocationByIdIfAvailable(
                            id = id,
                            newLocation = cleanLoc,
                            availableStatus = com.example.data.db.GoldItemEntity.STATUS_AVAILABLE
                        )
                        if (updatedRows != 1) {
                            throw LocationTransferAbortException(
                                userMessage = "⛔ امکان تغییر موقعیت قطعه «${snapshot.title}» وجود ندارد؛ عملیات لغو شد.",
                                blockedIds = listOf(id)
                            )
                        }
                        val snapEffWeight = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(
                            title = snapshot.title,
                            goldType = snapshot.goldType,
                            netWeight = snapshot.netWeight,
                            weight = snapshot.weight,
                            stoneWeight = snapshot.stoneWeight
                        )
                        inventoryPartEventDao.insertEvent(
                            buildPartEvent(
                                itemId = snapshot.id,
                                familyId = if (snapshot.parentId > 0L) snapshot.parentId else snapshot.id,
                                barcode = snapshot.barcode,
                                itemTitle = snapshot.title,
                                goldType = snapshot.goldType,
                                eventType = com.example.data.db.InventoryPartEventEntity.EVENT_LOCATION_TRANSFER,
                                fromLocation = snapshot.location,
                                toLocation = cleanLoc,
                                fromStatus = snapshot.status,
                                toStatus = snapshot.status,
                                quantityBefore = snapshot.quantity,
                                quantityAfter = snapshot.quantity,
                                weightBefore = snapEffWeight,
                                weightAfter = snapEffWeight,
                                carat = snapshot.carat,
                                assayNumber = snapshot.assayNumber,
                                changeSummary = "انتقال از «${snapshot.location}» به «$cleanLoc»"
                            )
                        )
                        LocationTransferResult(
                            succeeded = true,
                            targetLocation = cleanLoc,
                            movedIds = listOf(id),
                            message = "موقعیت «${snapshot.title}» به «$cleanLoc» انتقال یافت."
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: LocationTransferAbortException) {
                LocationTransferResult(
                    succeeded = false,
                    targetLocation = cleanLoc,
                    blockedIds = e.blockedIds,
                    missingIds = e.missingIds,
                    message = e.userMessage
                )
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "updateInventoryItemLocation failed: ${e::class.java.simpleName}")
                LocationTransferResult(
                    succeeded = false,
                    targetLocation = cleanLoc,
                    blockedIds = listOf(id),
                    message = "⛔ خطا در انتقال موقعیت کالا؛ تغییرات لغو شد."
                )
            }
            notifyLocationTransferResult(result, onResult)
        }
    }

    fun updateMultipleItemsLocation(
        ids: List<Long>,
        newLocation: String,
        onResult: ((LocationTransferResult) -> Unit)? = null
    ) {
        val cleanLoc = newLocation.trim()
        val distinctIds = ids.distinct()
        lastBatchTransferJobForTest = viewModelScope.launch(Dispatchers.IO) {
            if (!ensureDbCompatible()) {
                notifyLocationTransferResult(
                    LocationTransferResult(
                        succeeded = false,
                        targetLocation = cleanLoc
                    ),
                    onResult
                )
                return@launch
            }
            if (distinctIds.isEmpty()) {
                notifyLocationTransferResult(
                    LocationTransferResult(
                        succeeded = false,
                        targetLocation = cleanLoc,
                        message = "⛔ هیچ قلمی برای انتقال انتخاب نشده است."
                    ),
                    onResult
                )
                return@launch
            }
            if (cleanLoc !in com.example.data.db.GoldItemEntity.ALL_LOCATIONS) {
                notifyLocationTransferResult(
                    LocationTransferResult(
                        succeeded = false,
                        targetLocation = cleanLoc,
                        message = "⛔ موقعیت انتخاب‌شده معتبر نیست."
                    ),
                    onResult
                )
                return@launch
            }
            val result = try {
                financialMutex.withLock {
                    val txMeasureHook = onBatchTransferTxDurationForTest
                    val txStartNs = if (txMeasureHook != null) System.nanoTime() else 0L
                    val txResult = db.withTransaction {
                        val snapshotsById = distinctIds
                            .chunked(500)
                            .flatMap { chunk -> inventoryDao.getLocationSnapshotsByIds(chunk) }
                            .associateBy { it.id }

                        val missingIds = mutableListOf<Long>()
                        val blockedIds = mutableListOf<Long>()
                        val alreadyAtTargetIds = mutableListOf<Long>()
                        val idsToMove = mutableListOf<Long>()

                        distinctIds.forEach { targetId ->
                            val snapshot = snapshotsById[targetId]
                            when {
                                snapshot == null -> missingIds.add(targetId)
                                !snapshot.isActive || snapshot.status != com.example.data.db.GoldItemEntity.STATUS_AVAILABLE ->
                                    blockedIds.add(targetId)
                                snapshot.location == cleanLoc -> alreadyAtTargetIds.add(targetId)
                                else -> idsToMove.add(targetId)
                            }
                        }

                        if (missingIds.isNotEmpty() || blockedIds.isNotEmpty()) {
                            val reasonMsg = when {
                                blockedIds.isNotEmpty() && missingIds.isNotEmpty() ->
                                    "⛔ انتقال گروهی لغو شد: برخی اقلام ناموجود یا غیرمجاز هستند و هیچ تغییری اعمال نشد."
                                missingIds.isNotEmpty() ->
                                    "⛔ انتقال گروهی لغو شد: ${missingIds.size} قلم در انبار یافت نشد و هیچ تغییری اعمال نشد."
                                else ->
                                    "⛔ انتقال گروهی فقط برای قطعات فعال با وضعیت «موجود» مجاز است؛ عملیات لغو شد."
                            }
                            return@withTransaction LocationTransferResult(
                                succeeded = false,
                                targetLocation = cleanLoc,
                                alreadyAtTargetIds = alreadyAtTargetIds.toList(),
                                blockedIds = blockedIds.toList(),
                                missingIds = missingIds.toList(),
                                message = reasonMsg
                            )
                        }

                        if (idsToMove.isEmpty()) {
                            return@withTransaction LocationTransferResult(
                                succeeded = true,
                                targetLocation = cleanLoc,
                                movedIds = emptyList(),
                                alreadyAtTargetIds = alreadyAtTargetIds.toList(),
                                message = "همه اقلام انتخاب‌شده از قبل در «$cleanLoc» قرار دارند."
                            )
                        }

                        var totalUpdated = 0
                        idsToMove.chunked(500).forEachIndexed { chunkIndex, chunk ->
                            onBeforeLocationChunkUpdateForTest?.invoke(chunkIndex, chunk)
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            val updatedInChunk = inventoryDao.updateLocationByIdsIfAvailable(
                                ids = chunk,
                                newLocation = cleanLoc,
                                availableStatus = com.example.data.db.GoldItemEntity.STATUS_AVAILABLE
                            )
                            if (updatedInChunk != chunk.size) {
                                throw LocationTransferAbortException(
                                    userMessage = "⛔ عدم تطابق ردیف‌های به‌روزرسانی‌شده در انتقال گروهی؛ تمام تغییرات لغو شد.",
                                    blockedIds = chunk
                                )
                            }
                            totalUpdated += updatedInChunk
                        }

                        if (totalUpdated != idsToMove.size) {
                            throw LocationTransferAbortException(
                                userMessage = "⛔ عدم تطابق نهایی ردیف‌های منتقل‌شده؛ عملیات لغو شد.",
                                blockedIds = idsToMove.toList()
                            )
                        }

                        val batchTransferTs = System.currentTimeMillis()
                        val batchTransferSummaryPrefix = if (idsToMove.size > 1) "انتقال گروهی از «" else "انتقال از «"
                        idsToMove.chunked(500).forEach { chunk ->
                            val events = chunk.mapNotNull { movedId ->
                                val snap = snapshotsById[movedId] ?: return@mapNotNull null
                                val snapEffWeight = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(
                                    title = snap.title,
                                    goldType = snap.goldType,
                                    netWeight = snap.netWeight,
                                    weight = snap.weight,
                                    stoneWeight = snap.stoneWeight
                                )
                                buildPartEvent(
                                    itemId = snap.id,
                                    familyId = if (snap.parentId > 0L) snap.parentId else snap.id,
                                    barcode = snap.barcode,
                                    itemTitle = snap.title,
                                    goldType = snap.goldType,
                                    eventType = com.example.data.db.InventoryPartEventEntity.EVENT_LOCATION_TRANSFER,
                                    timestamp = batchTransferTs,
                                    fromLocation = snap.location,
                                    toLocation = cleanLoc,
                                    fromStatus = snap.status,
                                    toStatus = snap.status,
                                    quantityBefore = snap.quantity,
                                    quantityAfter = snap.quantity,
                                    weightBefore = snapEffWeight,
                                    weightAfter = snapEffWeight,
                                    carat = snap.carat,
                                    assayNumber = snap.assayNumber,
                                    changeSummary = "$batchTransferSummaryPrefix${snap.location}» به «$cleanLoc»"
                                )
                            }
                            if (events.isNotEmpty()) {
                                inventoryPartEventDao.insertEvents(events)
                            }
                        }

                        val successMessage = if (alreadyAtTargetIds.isEmpty()) {
                            "${idsToMove.size} قطعه با موفقیت به «$cleanLoc» منتقل شدند."
                        } else {
                            "${idsToMove.size} قطعه به «$cleanLoc» منتقل شدند (${alreadyAtTargetIds.size} قطعه از قبل در مقصد بود)."
                        }

                        LocationTransferResult(
                            succeeded = true,
                            targetLocation = cleanLoc,
                            movedIds = idsToMove.toList(),
                            alreadyAtTargetIds = alreadyAtTargetIds.toList(),
                            message = successMessage
                        )
                    }
                    if (txMeasureHook != null) {
                        txMeasureHook.invoke(System.nanoTime() - txStartNs)
                    }
                    txResult
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: LocationTransferAbortException) {
                LocationTransferResult(
                    succeeded = false,
                    targetLocation = cleanLoc,
                    blockedIds = e.blockedIds,
                    missingIds = e.missingIds,
                    message = e.userMessage
                )
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "updateMultipleItemsLocation failed: ${e::class.java.simpleName}")
                LocationTransferResult(
                    succeeded = false,
                    targetLocation = cleanLoc,
                    blockedIds = distinctIds,
                    message = "⛔ خطا در انتقال گروهی موقعیت؛ تمام تغییرات به حالت قبل بازگردانده شد."
                )
            }
            notifyLocationTransferResult(result, onResult)
        }
    }

    fun addInventoryItem(
        category: String = "مصنوع طلا",
        title: String,
        goldType: String,
        weight: Double,
        carat: Int,
        stoneWeight: Double = 0.0,
        wagePercent: Double = 0.0,
        wageAmount: Long = 0L,
        purchasePricePerGram: Long = 0L,
        customBarcode: String? = null,
        notes: String = "",
        imageUri: String = "",
        profitPercent: Double = 7.0,
        quantity: Int = 1,
        accessories: String = "",
        location: String = com.example.data.db.GoldItemEntity.LOCATION_SHOWCASE,
        parentId: Long = 0L,
        meltingFee: Long = 0L,
        burnedExpense: Long = 0L,
        assayNumber: String = "",
        purchaseWagePercent: Double = 0.0,
        purchaseWageAmount: Long = 0L,
        purchaseTaxPercent: Double = 0.0,
        accessoriesAmount: Long = 0L
    ) {
        val imageProtectToken = if (imageUri.isNotBlank()) {
            "add_inv_${java.util.UUID.randomUUID()}".also { token ->
                com.example.data.util.ProductImageStorage.protectImages(token, listOf(imageUri))
            }
        } else null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val toastMessage = financialMutex.withLock {
                    val count = quantity.coerceAtLeast(1)
                    val familyBatches = if (parentId > 0L) {
                        inventoryDao.getFamilyItems(parentId).filter {
                            (if (it.parentId > 0L) it.parentId else it.id) == parentId
                        }
                    } else emptyList()

                    val cleanedCustom = customBarcode?.let { com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(it) }
                    val isPackaged = com.example.data.util.GoldBarcodeUtil.isPackagedSerialCategory(
                        categoryOrGoldType = category.ifBlank { goldType },
                        title = title,
                        barcode = cleanedCustom.orEmpty()
                    )
                    if (!cleanedCustom.isNullOrBlank()) {
                        val customConflict = com.example.data.db.DatabaseTargetedQueries.findBarcodeOrSerialConflictToken(
                            inventoryDao = inventoryDao,
                            candidateBaseBarcode = cleanedCustom,
                            quantity = count,
                            isPackaged = isPackaged
                        )
                        if (customConflict != null) {
                            return@withLock "❌ بارکد یا سریال «$customConflict» قبلاً در انبار ثبت شده است و امکان ثبت تکراری وجود ندارد."
                        }
                    }
                    val barcode = if (!cleanedCustom.isNullOrBlank()) {
                        cleanedCustom
                    } else if (parentId > 0L) {
                        val nextPart = com.example.data.util.GoldBarcodeUtil.computeNextPartNumber(
                            familyBarcodes = familyBatches.map { it.barcode },
                            nonReturnBatchCount = familyBatches.count { !it.barcode.contains("-RET", ignoreCase = true) },
                            parentId = parentId
                        )
                        com.example.data.db.DatabaseTargetedQueries.generateUniqueStructuredBarcode(
                            inventoryDao = inventoryDao,
                            category = category,
                            title = title,
                            parentId = parentId,
                            partNumber = nextPart,
                            quantity = count,
                            isPackaged = isPackaged
                        )
                    } else {
                        val nextModelId = inventoryDao.getMaxInventoryId() + 1L
                        com.example.data.db.DatabaseTargetedQueries.generateUniqueStructuredBarcode(
                            inventoryDao = inventoryDao,
                            category = category,
                            title = title,
                            parentId = nextModelId,
                            partNumber = 1,
                            quantity = count,
                            isPackaged = isPackaged
                        )
                    }

                    val finalIsPackaged = com.example.data.util.GoldBarcodeUtil.isPackagedSerialCategory(
                        categoryOrGoldType = goldType.ifBlank { category },
                        title = title,
                        barcode = barcode
                    ) || isPackaged
                    val generatedSerialsList = if (finalIsPackaged) {
                        com.example.data.util.GoldBarcodeUtil.generateBatchSerialList(barcode, count)
                    } else {
                        emptyList()
                    }
                    val initialSerialBarcodes = if (finalIsPackaged) {
                        com.example.data.util.GoldBarcodeUtil.serializeSerialList(generatedSerialsList)
                    } else {
                        ""
                    }

                    val inheritedActive = if (parentId > 0L) {
                        if (familyBatches.isNotEmpty()) familyBatches.any { it.isActive } else true
                    } else {
                        true
                    }

                    val resolvedPurchaseWagePct = if (purchaseWagePercent > 0.0 && purchaseWagePercent.isFinite()) {
                        purchaseWagePercent
                    } else {
                        parsePurchaseWagePercentFromNotes(notes)
                    }
                    val resolvedAccessoriesAmt = if (accessoriesAmount > 0L) {
                        accessoriesAmount
                    } else {
                        PersianFormatters.parseToman(accessories).coerceAtLeast(0L)
                    }
                    val rawItem = com.example.data.db.GoldItemEntity(
                        parentId = parentId,
                        barcode = barcode,
                        title = title.trim().ifBlank { category.ifBlank { "مصنوع طلا" } },
                        goldType = goldType,
                        weight = weight,
                        carat = carat,
                        stoneWeight = stoneWeight,
                        netWeight = (weight - stoneWeight).coerceAtLeast(0.0),
                        wagePercent = wagePercent,
                        wageAmount = wageAmount,
                        purchasePricePerGram = purchasePricePerGram,
                        status = com.example.data.db.GoldItemEntity.STATUS_AVAILABLE,
                        createdAt = System.currentTimeMillis(),
                        notes = notes.trim(),
                        imageUri = imageUri,
                        profitPercent = profitPercent,
                        quantity = count,
                        accessories = accessories.trim(),
                        location = location.trim().ifBlank { com.example.data.db.GoldItemEntity.LOCATION_SHOWCASE },
                        meltingFee = meltingFee.coerceAtLeast(0L),
                        burnedExpense = burnedExpense.coerceAtLeast(0L),
                        assayNumber = assayNumber.trim(),
                        isActive = inheritedActive,
                        serialBarcodes = initialSerialBarcodes,
                        soldSerialBarcodes = "",
                        purchaseWagePercent = resolvedPurchaseWagePct,
                        purchaseWageAmount = purchaseWageAmount.coerceAtLeast(0L),
                        purchaseTaxPercent = purchaseTaxPercent.coerceAtLeast(0.0),
                        accessoriesAmount = resolvedAccessoriesAmt
                    )
                    val item = com.example.data.util.InventoryCostBasisUtil.initializeForNewItem(rawItem)
                    db.withTransaction {
                        val insertedId = inventoryDao.insertItem(item)
                        val createdFamilyId = if (parentId > 0L) parentId else insertedId
                        val effWeight = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(item)
                        val baseSummary = if (parentId > 0L) "شارژ پارت جدید در مدل" else "ثبت اولیه در انبار"
                        val summaryWithNotes = if (item.notes.isNotBlank()) {
                            "$baseSummary | ${item.notes.take(120)}"
                        } else {
                            baseSummary
                        }
                        inventoryPartEventDao.insertEvent(
                            buildPartEvent(
                                itemId = insertedId,
                                familyId = createdFamilyId,
                                barcode = item.barcode,
                                itemTitle = item.title,
                                goldType = item.goldType,
                                eventType = com.example.data.db.InventoryPartEventEntity.EVENT_CREATED,
                                timestamp = item.createdAt,
                                toLocation = item.location,
                                toStatus = item.status,
                                quantityBefore = 0,
                                quantityAfter = item.quantity,
                                weightBefore = 0.0,
                                weightAfter = effWeight,
                                carat = item.carat,
                                assayNumber = item.assayNumber,
                                affectedSerials = item.serialBarcodes,
                                changeSummary = summaryWithNotes
                            )
                        )
                    }

                    if (finalIsPackaged && count > 1 && generatedSerialsList.size > 1) {
                        "$count عدد «$title» با بارکدهای سریالی ${generatedSerialsList.first()} تا ${generatedSerialsList.last()} در انبار ($location) ثبت گردید."
                    } else if (count > 1) {
                        "$count قطعه «$title» به انبار ($location) اضافه گردید."
                    } else {
                        "«$title» با بارکد $barcode در انبار ($location) ثبت گردید."
                    }
                }
                _toastEvents.emit(toastMessage)
            } finally {
                if (imageProtectToken != null) {
                    com.example.data.util.ProductImageStorage.unprotectImages(imageProtectToken)
                }
            }
        }
    }

    fun addInventoryCategory(categoryName: String) {
        val clean = categoryName.trim()
        if (clean.isBlank()) return
        val current = _uiState.value.inventoryCategories.toMutableList()
        if (!current.contains(clean)) {
            current.add(clean)
            _uiState.update { it.copy(inventoryCategories = current) }
            saveInventoryCategories(current)
        }
    }

    fun deleteInventoryCategory(categoryName: String) {
        val current = _uiState.value.inventoryCategories.toMutableList()
        if (current.remove(categoryName)) {
            _uiState.update { it.copy(inventoryCategories = current) }
            saveInventoryCategories(current)
        }
    }

    fun renameInventoryCategory(oldName: String, newName: String) {
        val cleanNew = newName.trim()
        if (cleanNew.isBlank()) return
        val current = _uiState.value.inventoryCategories.toMutableList()
        val index = current.indexOf(oldName)
        if (index >= 0) {
            current[index] = cleanNew
            _uiState.update { it.copy(inventoryCategories = current) }
            saveInventoryCategories(current)
        }
    }

    fun reorderInventoryCategories(newOrder: List<String>) {
        _uiState.update { it.copy(inventoryCategories = newOrder) }
        saveInventoryCategories(newOrder)
    }

    private fun saveInventoryCategories(categories: List<String>) {
        try {
            val prefs = getApplication<android.app.Application>().getSharedPreferences("inventory_prefs", android.content.Context.MODE_PRIVATE)
            prefs.edit().putString("categories_json", org.json.JSONArray(categories).toString()).apply()
        } catch (e: Exception) {
            Log.w("GoldCalculatorViewModel", "Failed saving inventory categories: ${e::class.java.simpleName}")
        }
    }

    fun deleteInventoryItem(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                var deletedImageCandidate: String? = null
                val blockedReason = financialMutex.withLock {
                    db.withTransaction {
                        val target = inventoryDao.getItemById(id)
                        if (target != null) {
                            val activeCartItems = _uiState.value.invoiceGoldItems
                            val decision = com.example.data.db.DatabaseTargetedQueries.checkInventoryDeletePermissionTargeted(
                                salesInvoiceDao = salesInvoiceDao,
                                item = target,
                                activeInvoiceCartItems = activeCartItems
                            )
                            if (decision is com.example.data.util.InventoryStockChecker.DeleteDecision.Blocked) {
                                return@withTransaction decision.reason
                            }

                            deletedImageCandidate = target.imageUri.takeIf { it.isNotBlank() }

                            val oldFamilyId = if (target.parentId > 0L) target.parentId else target.id
                            val survivingFamily = inventoryDao.getFamilyItems(oldFamilyId)
                                .filter { it.id != target.id && (if (it.parentId > 0L) it.parentId else it.id) == oldFamilyId }
                                .sortedBy { it.id }

                            inventoryDao.deleteById(id)

                            val deletedEffWeight = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(target)
                            inventoryPartEventDao.insertEvent(
                                buildPartEvent(
                                    itemId = target.id,
                                    familyId = oldFamilyId,
                                    barcode = target.barcode,
                                    itemTitle = target.title,
                                    goldType = target.goldType,
                                    eventType = com.example.data.db.InventoryPartEventEntity.EVENT_DELETED,
                                    fromLocation = target.location,
                                    fromStatus = target.status,
                                    toStatus = "حذف شده",
                                    quantityBefore = target.quantity,
                                    quantityAfter = 0,
                                    weightBefore = deletedEffWeight,
                                    weightAfter = 0.0,
                                    carat = target.carat,
                                    assayNumber = target.assayNumber,
                                    affectedSerials = target.serialBarcodes,
                                    changeSummary = "حذف کامل پارت از انبار"
                                )
                            )

                            val linkedBatch = meltBatchDao.getByFamilyId(oldFamilyId)
                            if (survivingFamily.isEmpty()) {
                                meltBatchDao.deleteByFamilyId(oldFamilyId)
                            } else if (target.parentId == 0L) {
                                val newRoot = survivingFamily.first()
                                inventoryDao.updateItem(newRoot.copy(parentId = 0L))
                                survivingFamily.drop(1).forEach { child ->
                                    inventoryDao.updateItem(child.copy(parentId = newRoot.id))
                                }
                                if (linkedBatch != null) {
                                    meltBatchDao.updateMeltBatch(linkedBatch.copy(abshodehFamilyId = newRoot.id))
                                }
                                inventoryPartEventDao.remapFamilyId(oldFamilyId, newRoot.id)
                            }
                        } else {
                            inventoryDao.deleteById(id)
                        }
                        null
                    }
                }
                if (blockedReason != null) {
                    _toastEvents.emit("⛔ $blockedReason")
                } else {
                    deletedImageCandidate?.let { ref ->
                        runCatching {
                            com.example.data.util.ProductImageStorage.deleteImagesIfUnreferenced(
                                context = getApplication(),
                                db = db,
                                candidateRefs = listOf(ref),
                                dbLock = financialMutex
                            )
                        }
                    }
                    _toastEvents.emit("قطعه طلا از انبار حذف شد.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "deleteInventoryItem failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در حذف قطعه از انبار؛ تغییرات لغو شد.")
            }
        }
    }

    /**
     * لغو عملیات ذوب پارت «در حال ذوب»:
     * بوته در حال ذوب و سند آن را حذف می‌کند و تمام قطعات مرجوعی مبدا را از وضعیت «ذوب شده»
     * به وضعیت «مرجوعی» در موقعیت مرجوعی بازمی‌گرداند.
     */
    fun cancelMeltingBatch(crucibleItemId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val msg = financialMutex.withLock {
                    db.withTransaction {
                        val crucible = inventoryDao.getItemById(crucibleItemId)
                        if (crucible == null || crucible.status != com.example.data.db.GoldItemEntity.STATUS_IN_MELTING) {
                            return@withTransaction "این پارت در وضعیت «در حال ذوب» نمی‌باشد."
                        }
                        val familyId = if (crucible.parentId > 0L) crucible.parentId else crucible.id
                        val linkedBatch = meltBatchDao.getByFamilyId(familyId)
                        val sourceIds = linkedBatch?.sourceItemIdsCsv
                            ?.split(",")
                            ?.mapNotNull { it.trim().toLongOrNull() }
                            ?.distinct()
                            .orEmpty()
                        val shamsiDate = PersianFormatters.getCurrentShamsiDate()

                        val cancelTs = System.currentTimeMillis()
                        var restoredCount = 0
                        sourceIds.forEach { srcId ->
                            val src = inventoryDao.getItemById(srcId)
                            if (src != null && src.status == com.example.data.db.GoldItemEntity.STATUS_MELTED) {
                                val restoredNote = buildString {
                                    if (src.notes.isNotBlank()) append("${src.notes} | ")
                                    append("لغو ذوب و بازگشت از بوته ${crucible.barcode} به وضعیت مرجوعی در گاوصندوق - تاریخ: $shamsiDate")
                                }
                                inventoryDao.updateItem(
                                    src.copy(
                                        status = com.example.data.db.GoldItemEntity.STATUS_RETURNED,
                                        location = com.example.data.db.GoldItemEntity.LOCATION_SAFE,
                                        notes = restoredNote
                                    )
                                )
                                val srcWeight = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(src)
                                inventoryPartEventDao.insertEvent(
                                    buildPartEvent(
                                        itemId = src.id,
                                        familyId = com.example.data.util.InventoryHistoryUtil.resolveFamilyId(src),
                                        barcode = src.barcode,
                                        itemTitle = src.title,
                                        goldType = src.goldType,
                                        eventType = com.example.data.db.InventoryPartEventEntity.EVENT_MELT_CANCELLED,
                                        timestamp = cancelTs,
                                        fromLocation = src.location,
                                        toLocation = com.example.data.db.GoldItemEntity.LOCATION_SAFE,
                                        fromStatus = src.status,
                                        toStatus = com.example.data.db.GoldItemEntity.STATUS_RETURNED,
                                        quantityBefore = src.quantity,
                                        quantityAfter = src.quantity,
                                        weightBefore = srcWeight,
                                        weightAfter = srcWeight,
                                        carat = src.carat,
                                        relatedBatchId = linkedBatch?.id ?: 0L,
                                        changeSummary = "لغو ذوب و بازگشت از بوته ${crucible.barcode} به وضعیت مرجوعی"
                                    )
                                )
                                restoredCount++
                            }
                        }

                        if (sourceIds.isEmpty()) {
                            val restoredNote = buildString {
                                if (crucible.notes.isNotBlank()) append("${crucible.notes} | ")
                                append("لغو وضعیت در حال ذوب و بازگشت به وضعیت مرجوعی در گاوصندوق - تاریخ: $shamsiDate")
                            }
                            inventoryDao.updateItem(
                                crucible.copy(
                                    status = com.example.data.db.GoldItemEntity.STATUS_RETURNED,
                                    location = com.example.data.db.GoldItemEntity.LOCATION_SAFE,
                                    notes = restoredNote
                                )
                            )
                            val crucibleWeight = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(crucible)
                            inventoryPartEventDao.insertEvent(
                                buildPartEvent(
                                    itemId = crucible.id,
                                    familyId = familyId,
                                    barcode = crucible.barcode,
                                    itemTitle = crucible.title,
                                    goldType = crucible.goldType,
                                    eventType = com.example.data.db.InventoryPartEventEntity.EVENT_MELT_CANCELLED,
                                    timestamp = cancelTs,
                                    fromLocation = crucible.location,
                                    toLocation = com.example.data.db.GoldItemEntity.LOCATION_SAFE,
                                    fromStatus = crucible.status,
                                    toStatus = com.example.data.db.GoldItemEntity.STATUS_RETURNED,
                                    quantityBefore = crucible.quantity,
                                    quantityAfter = crucible.quantity,
                                    weightBefore = crucibleWeight,
                                    weightAfter = crucibleWeight,
                                    carat = crucible.carat,
                                    relatedBatchId = linkedBatch?.id ?: 0L,
                                    changeSummary = "لغو وضعیت در حال ذوب و بازگشت به وضعیت مرجوعی"
                                )
                            )
                            meltBatchDao.deleteByFamilyId(familyId)
                            return@withTransaction "عملیات ذوب لغو شد و پارت به وضعیت مرجوعی بازگشت."
                        }

                        val crucibleWeight = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(crucible)
                        inventoryPartEventDao.insertEvent(
                            buildPartEvent(
                                itemId = crucible.id,
                                familyId = familyId,
                                barcode = crucible.barcode,
                                itemTitle = crucible.title,
                                goldType = crucible.goldType,
                                eventType = com.example.data.db.InventoryPartEventEntity.EVENT_MELT_CANCELLED,
                                timestamp = cancelTs,
                                fromLocation = crucible.location,
                                fromStatus = crucible.status,
                                toStatus = "لغو ذوب",
                                quantityBefore = crucible.quantity,
                                quantityAfter = 0,
                                weightBefore = crucibleWeight,
                                weightAfter = 0.0,
                                carat = crucible.carat,
                                relatedBatchId = linkedBatch?.id ?: 0L,
                                changeSummary = "لغو بوته ذوب و بازگشت ${PersianFormatters.toPersianDigits(restoredCount)} قطعه مبدا به مرجوعی"
                            )
                        )
                        inventoryDao.deleteById(crucible.id)
                        meltBatchDao.deleteByFamilyId(familyId)
                        val countText = PersianFormatters.toPersianDigits(restoredCount.toString())
                        "🔥 عملیات ذوب لغو شد و $countText قطعه به وضعیت مرجوعی بازگشت."
                    }
                }
                _toastEvents.emit(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "cancelMeltingBatch failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در لغو عملیات ذوب؛ تغییرات لغو شد.")
            }
        }
    }

    private suspend fun notifyInventoryItemUpdateResult(
        result: InventoryItemUpdateResult,
        onResult: ((InventoryItemUpdateResult) -> Unit)?
    ) {
        if (onResult != null) {
            withContext(Dispatchers.Main) {
                try {
                    onResult(result)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("GoldCalculatorViewModel", "Inventory item update callback failed: ${e::class.java.simpleName}")
                }
            }
        }
        if (result.message.isNotBlank()) {
            try {
                _toastEvents.emit(result.message)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    fun updateInventoryItem(
        item: com.example.data.db.GoldItemEntity,
        initialLocation: String? = null,
        onResult: ((InventoryItemUpdateResult) -> Unit)? = null
    ) {
        val imageProtectToken = if (item.imageUri.isNotBlank()) {
            "upd_inv_${java.util.UUID.randomUUID()}".also { token ->
                com.example.data.util.ProductImageStorage.protectImages(token, listOf(item.imageUri))
            }
        } else null
        viewModelScope.launch(Dispatchers.IO) {
            data class UpdateTxOutcome(
                val result: InventoryItemUpdateResult,
                val replacedImageCandidate: String? = null
            )

            try {
                if (!ensureDbCompatible()) {
                    notifyInventoryItemUpdateResult(
                        InventoryItemUpdateResult(itemId = item.id, succeeded = false),
                        onResult
                    )
                    return@launch
                }
                val updateOutcome = financialMutex.withLock {
                    db.withTransaction {
                        onBeforeInventoryItemUpdateForTest?.invoke(item.id)
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()

                        val normalizedBarcode = com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(item.barcode)
                            .ifBlank { item.barcode.trim() }
                        val isPackaged = com.example.data.util.GoldBarcodeUtil.isPackagedSerialCategory(
                            categoryOrGoldType = item.goldType,
                            title = item.title,
                            barcode = normalizedBarcode
                        )
                        val syncedItem = if (
                            isPackaged &&
                            item.status != com.example.data.db.GoldItemEntity.STATUS_SOLD &&
                            item.status != com.example.data.db.GoldItemEntity.STATUS_MELTED
                        ) {
                            val soldList = com.example.data.util.GoldBarcodeUtil.parseSerialList(item.soldSerialBarcodes)
                            val existingList = com.example.data.util.GoldBarcodeUtil.parseSerialList(item.serialBarcodes)
                            val syncedSerials = com.example.data.util.GoldBarcodeUtil.generateBatchSerialList(
                                baseBarcode = normalizedBarcode,
                                quantity = item.quantity,
                                soldSerials = soldList,
                                existingStoredSerials = existingList
                            )
                            item.copy(
                                barcode = normalizedBarcode,
                                serialBarcodes = com.example.data.util.GoldBarcodeUtil.serializeSerialList(syncedSerials)
                            )
                        } else {
                            item.copy(barcode = normalizedBarcode)
                        }

                        val existingBeforeEdit = inventoryDao.getItemById(syncedItem.id)
                        val baselineLocation = initialLocation?.trim()?.takeIf { it.isNotBlank() }
                        if (existingBeforeEdit == null && baselineLocation != null) {
                            val missingMsg = "⛔ این کالا در انبار یافت نشد یا حذف شده است."
                            return@withTransaction UpdateTxOutcome(
                                result = InventoryItemUpdateResult(
                                    itemId = syncedItem.id,
                                    succeeded = false,
                                    message = missingMsg
                                )
                            )
                        }

                        val resolvedItem = if (existingBeforeEdit != null && baselineLocation != null) {
                            val liveLocation = existingBeforeEdit.location.trim()
                            val requestedLocation = syncedItem.location.trim().ifBlank { baselineLocation }
                            val userChangedLocation = requestedLocation != baselineLocation
                            val dbLocationChanged = liveLocation != baselineLocation
                            if (
                                userChangedLocation &&
                                dbLocationChanged &&
                                requestedLocation != liveLocation
                            ) {
                                val conflictMsg = "⛔ تعارض تغییر موقعیت: موقعیت این پارت هم‌زمان در انبار از «$baselineLocation» به «$liveLocation» تغییر کرده است. تغییرات برای جلوگیری از بازنویسی ذخیره نشد."
                                return@withTransaction UpdateTxOutcome(
                                    result = InventoryItemUpdateResult(
                                        itemId = syncedItem.id,
                                        succeeded = false,
                                        isLocationConflict = true,
                                        resolvedLocation = liveLocation,
                                        message = conflictMsg
                                    )
                                )
                            }
                            val effectiveLocation = if (userChangedLocation) {
                                if (requestedLocation !in com.example.data.db.GoldItemEntity.ALL_LOCATIONS) {
                                    val invalidLocMsg = "⛔ موقعیت انتخاب‌شده («$requestedLocation») معتبر نیست."
                                    return@withTransaction UpdateTxOutcome(
                                        result = InventoryItemUpdateResult(
                                            itemId = syncedItem.id,
                                            succeeded = false,
                                            resolvedLocation = liveLocation,
                                            message = invalidLocMsg
                                        )
                                    )
                                }
                                requestedLocation
                            } else {
                                existingBeforeEdit.location.takeIf { it.isNotBlank() } ?: requestedLocation
                            }
                            syncedItem.copy(location = effectiveLocation)
                        } else {
                            syncedItem
                        }

                        val conflictCode = com.example.data.db.DatabaseTargetedQueries.findBarcodeOrSerialConflictToken(
                            inventoryDao = inventoryDao,
                            candidateBaseBarcode = resolvedItem.barcode,
                            quantity = resolvedItem.quantity,
                            isPackaged = isPackaged,
                            excludeItemId = resolvedItem.id,
                            candidateSerialsOverride = com.example.data.util.GoldBarcodeUtil.resolveAllBatchBarcodes(resolvedItem).toList()
                        )
                        if (conflictCode != null) {
                            val barcodeErrMsg = "❌ خطا: بارکد یا سریال «$conflictCode» قبلاً برای کالای دیگری در انبار ثبت شده است."
                            return@withTransaction UpdateTxOutcome(
                                result = InventoryItemUpdateResult(
                                    itemId = resolvedItem.id,
                                    succeeded = false,
                                    resolvedLocation = existingBeforeEdit?.location,
                                    message = barcodeErrMsg
                                )
                            )
                        }

                        val oldImageRef = existingBeforeEdit?.imageUri?.takeIf { it.isNotBlank() }
                        val editDecision = if (existingBeforeEdit != null) {
                            com.example.data.util.InventoryStockChecker.checkEditPermission(
                                existingItem = existingBeforeEdit,
                                updatedItem = resolvedItem,
                                activeInvoiceCartItems = _uiState.value.invoiceGoldItems
                            )
                        } else {
                            com.example.data.util.InventoryStockChecker.checkBatchPartEditPermission(resolvedItem)
                        }
                        if (editDecision is com.example.data.util.InventoryStockChecker.EditDecision.Blocked) {
                            val blockedMsg = "⛔ ${editDecision.reason}"
                            return@withTransaction UpdateTxOutcome(
                                result = InventoryItemUpdateResult(
                                    itemId = resolvedItem.id,
                                    succeeded = false,
                                    resolvedLocation = existingBeforeEdit?.location,
                                    message = blockedMsg
                                )
                            )
                        }

                        val resolvedWithCostBasis = com.example.data.util.InventoryCostBasisUtil.recomputeAfterEdit(
                            existing = existingBeforeEdit,
                            updated = resolvedItem.let { candidate ->
                                val noteWage = parsePurchaseWagePercentFromNotes(candidate.notes)
                                val effectiveWage = if (candidate.purchaseWagePercent > 0.0) candidate.purchaseWagePercent else noteWage
                                if (effectiveWage != candidate.purchaseWagePercent) {
                                    candidate.copy(purchaseWagePercent = effectiveWage)
                                } else candidate
                            }
                        )
                        inventoryDao.updateItem(resolvedWithCostBasis)
                        val familyId = if (resolvedItem.parentId > 0L) resolvedItem.parentId else resolvedItem.id
                        if (existingBeforeEdit != null) {
                            val diffSummary = com.example.data.util.InventoryHistoryUtil.buildEditDiffSummary(
                                before = existingBeforeEdit,
                                after = resolvedItem
                            )
                            if (diffSummary.isNotBlank()) {
                                val onlyLocationChanged = existingBeforeEdit.location.trim() != resolvedItem.location.trim() &&
                                    com.example.data.util.InventoryHistoryUtil.buildEditDiffSummary(
                                        before = existingBeforeEdit.copy(location = resolvedItem.location),
                                        after = resolvedItem
                                    ).isBlank()
                                val onlyActiveChanged = existingBeforeEdit.isActive != resolvedItem.isActive &&
                                    com.example.data.util.InventoryHistoryUtil.buildEditDiffSummary(
                                        before = existingBeforeEdit.copy(isActive = resolvedItem.isActive),
                                        after = resolvedItem
                                    ).isBlank()
                                val resolvedEventType = when {
                                    onlyLocationChanged -> com.example.data.db.InventoryPartEventEntity.EVENT_LOCATION_TRANSFER
                                    onlyActiveChanged -> com.example.data.db.InventoryPartEventEntity.EVENT_STATUS_TOGGLED
                                    else -> com.example.data.db.InventoryPartEventEntity.EVENT_EDITED
                                }
                                inventoryPartEventDao.insertEvent(
                                    buildPartEvent(
                                        itemId = resolvedItem.id,
                                        familyId = familyId,
                                        barcode = resolvedItem.barcode,
                                        itemTitle = resolvedItem.title,
                                        goldType = resolvedItem.goldType,
                                        eventType = resolvedEventType,
                                        fromLocation = existingBeforeEdit.location,
                                        toLocation = resolvedItem.location,
                                        fromStatus = existingBeforeEdit.status,
                                        toStatus = resolvedItem.status,
                                        quantityBefore = existingBeforeEdit.quantity,
                                        quantityAfter = resolvedItem.quantity,
                                        weightBefore = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(existingBeforeEdit),
                                        weightAfter = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(resolvedItem),
                                        carat = resolvedItem.carat,
                                        assayNumber = resolvedItem.assayNumber,
                                        changeSummary = diffSummary
                                    )
                                )
                            }
                        }
                        val linkedBatch = meltBatchDao.getByFamilyId(familyId)
                        if (linkedBatch != null) {
                            val familyBatches = inventoryDao.getFamilyItems(familyId)
                                .filter { (if (it.parentId > 0L) it.parentId else it.id) == familyId }
                            val totalFamilyMeltingFee = familyBatches.sumOf { it.meltingFee.coerceAtLeast(0L) }
                            val totalFamilyBurnedExpense = familyBatches.sumOf { it.burnedExpense.coerceAtLeast(0L) }
                            val newBurnedNonStone = if (totalFamilyBurnedExpense > 0L || resolvedItem.burnedExpense == 0L) {
                                totalFamilyBurnedExpense
                            } else {
                                linkedBatch.lostPurchaseWageTotal + linkedBatch.lostAccessoriesTotal
                            }
                            val newLostPurchaseWage = minOf(linkedBatch.lostPurchaseWageTotal, newBurnedNonStone)
                            val newLostAccessories = (newBurnedNonStone - newLostPurchaseWage).coerceAtLeast(0L)
                            val totalBurned = newLostPurchaseWage + newLostAccessories + linkedBatch.lostStoneValueTotal
                            val newValueDrop = totalBurned + totalFamilyMeltingFee
                            val newCostBasis = (linkedBatch.totalRawPurchaseValue + newValueDrop).coerceAtLeast(0L)
                            val newNetPnL = if (linkedBatch.status == com.example.data.db.MeltBatchEntity.STATUS_COMPLETED) {
                                linkedBatch.weightChangeValueToman - newValueDrop
                            } else linkedBatch.netMeltProfitOrLoss
                            meltBatchDao.updateMeltBatch(
                                linkedBatch.copy(
                                    lostPurchaseWageTotal = newLostPurchaseWage,
                                    lostAccessoriesTotal = newLostAccessories,
                                    meltingFeeTotal = totalFamilyMeltingFee,
                                    totalValueDropToman = newValueDrop,
                                    totalCostBasis = newCostBasis,
                                    netMeltProfitOrLoss = newNetPnL
                                )
                            )
                        }
                        val replacedImageCandidate = if (
                            oldImageRef != null &&
                            com.example.data.util.ProductImageStorage.normalizeToCanonicalRef(oldImageRef) !=
                            com.example.data.util.ProductImageStorage.normalizeToCanonicalRef(resolvedItem.imageUri)
                        ) oldImageRef else null
                        UpdateTxOutcome(
                            result = InventoryItemUpdateResult(
                                itemId = resolvedItem.id,
                                succeeded = true,
                                resolvedLocation = resolvedItem.location,
                                message = "مشخصات کالا در انبار به‌روزرسانی شد."
                            ),
                            replacedImageCandidate = replacedImageCandidate
                        )
                    }
                }
                if (updateOutcome.result.succeeded && updateOutcome.replacedImageCandidate != null) {
                    runCatching {
                        com.example.data.util.ProductImageStorage.deleteImagesIfUnreferenced(
                            context = getApplication(),
                            db = db,
                            candidateRefs = listOf(updateOutcome.replacedImageCandidate),
                            dbLock = financialMutex
                        )
                    }
                }
                notifyInventoryItemUpdateResult(updateOutcome.result, onResult)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "updateInventoryItem failed: ${e::class.java.simpleName}")
                notifyInventoryItemUpdateResult(
                    InventoryItemUpdateResult(
                        itemId = item.id,
                        succeeded = false,
                        message = "⛔ خطا در به‌روزرسانی کالا؛ تغییرات لغو شد."
                    ),
                    onResult
                )
            } finally {
                if (imageProtectToken != null) {
                    com.example.data.util.ProductImageStorage.unprotectImages(imageProtectToken)
                }
            }
        }
    }

    fun updateModelFamilyDetails(
        rootItem: com.example.data.db.GoldItemEntity,
        newTitle: String,
        newImageUri: String,
        newCategory: String,
        newNotes: String,
        isActive: Boolean = rootItem.isActive,
        newCarat: Int? = null,
        newUnitWeight: Double? = null,
        hasInvoiceHistoryHint: Boolean = false
    ) {
        val imageProtectToken = if (newImageUri.isNotBlank()) {
            "upd_fam_${java.util.UUID.randomUUID()}".also { token ->
                com.example.data.util.ProductImageStorage.protectImages(token, listOf(newImageUri))
            }
        } else null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                data class FamilyUpdateOutcome(
                    val blockedMessage: String? = null,
                    val updatedBatches: List<com.example.data.db.GoldItemEntity> = emptyList(),
                    val applyTechnicalSpecs: Boolean = false
                )

                val pendingObsoleteFamilyImages = mutableListOf<String>()
                val outcome = financialMutex.withLock {
                    db.withTransaction {
                        val familyId = if (rootItem.parentId > 0L) rootItem.parentId else rootItem.id
                        val familyBatches = inventoryDao.getFamilyItems(familyId)
                            .filter { (if (it.parentId > 0L) it.parentId else it.id) == familyId }
                            .ifEmpty { listOf(rootItem) }
                        val activeCartItems = _uiState.value.invoiceGoldItems
                        if (!isActive) {
                            val hasBatchInActiveSale = familyBatches.any { batch ->
                                batch.status == com.example.data.db.GoldItemEntity.STATUS_IN_SALE ||
                                    (batch.isActive && activeCartItems.any { it.containsAnyBatchMatch(batch) })
                            }
                            if (hasBatchInActiveSale) {
                                return@withTransaction FamilyUpdateOutcome(
                                    blockedMessage = "⛔ یک یا چند پارت این مدل هم‌اکنون در سبد فاکتور فروش باز قرار دارد؛ غیرفعال کردن مدل تا قبل از نهایی یا لغو کردن فاکتور مجاز نیست."
                                )
                            }
                        }

                        val isTechnicalSpecChangeRequested = familyBatches.any { batch ->
                            val caratDiff = newCarat != null && newCarat > 0 && newCarat != batch.carat
                            val targetBatchWeight = when {
                                newUnitWeight == null -> null
                                newUnitWeight <= 0.0 -> 0.0
                                else -> newUnitWeight * batch.quantity.coerceAtLeast(1)
                            }
                            val weightDiff = targetBatchWeight != null && kotlin.math.abs(targetBatchWeight - batch.weight) >= 0.001
                            caratDiff || weightDiff
                        }

                        val applyTechnicalSpecs = if (isTechnicalSpecChangeRequested) {
                            val hasSoldOrReturnedBatch = familyBatches.any {
                                it.soldInvoiceNumber.isNotBlank() ||
                                    it.status == com.example.data.db.GoldItemEntity.STATUS_SOLD ||
                                    it.status == com.example.data.db.GoldItemEntity.STATUS_RETURNED
                            }
                            val hasInvoiceHistoryInDb = if (hasInvoiceHistoryHint || hasSoldOrReturnedBatch) {
                                true
                            } else {
                                com.example.data.db.DatabaseTargetedQueries.hasModelFamilyInvoiceHistoryTargeted(
                                    salesInvoiceDao = salesInvoiceDao,
                                    familyBatches = familyBatches
                                )
                            }
                            if (hasInvoiceHistoryInDb) {
                                return@withTransaction FamilyUpdateOutcome(
                                    blockedMessage = "⛔ این کالا دارای سابقه فاکتور است؛ تغییر عیار یا وزن مدل مجاز نیست."
                                )
                            }
                            val hasInCartOrLockedBatch = familyBatches.any { batch ->
                                batch.status != com.example.data.db.GoldItemEntity.STATUS_AVAILABLE ||
                                    activeCartItems.any { it.containsAnyBatchMatch(batch) }
                            }
                            if (hasInCartOrLockedBatch) {
                                return@withTransaction FamilyUpdateOutcome(
                                    blockedMessage = "⛔ یک یا چند پارت این مدل در سبد فروش یا وضعیت قفل‌شده قرار دارد؛ امکان تغییر عیار یا وزن مدل وجود ندارد."
                                )
                            }
                            true
                        } else {
                            false
                        }

                        val oldFamilyImageRefs = familyBatches
                            .mapNotNull { it.imageUri.takeIf { u -> u.isNotBlank() } }
                            .distinct()
                        val updatedBatches = mutableListOf<com.example.data.db.GoldItemEntity>()
                        for (batch in familyBatches) {
                            val auditSegments = batch.notes
                                .split(Regex("[|\\n]"))
                                .map { it.trim() }
                                .filter { seg ->
                                    seg.isNotBlank() && (
                                        seg.startsWith("انگ ری‌گیری:") ||
                                            seg.startsWith("اجرت خرید:") ||
                                            seg.startsWith("پارت مرجوعی") ||
                                            seg.startsWith("شارژ مجدد") ||
                                            seg.startsWith("تعمیر تکمیل") ||
                                            seg.startsWith("ارسال به تعمیرات") ||
                                            seg.startsWith("مسترد به سازنده") ||
                                            seg.startsWith("ذوب شد") ||
                                            seg.startsWith("حاصل ذوب") ||
                                            seg.startsWith("ذوب تجمیعی") ||
                                            seg.startsWith("ارسال به بوته") ||
                                            seg.startsWith("بوته ذوب") ||
                                            seg.startsWith("ترازنامه ذوب") ||
                                            seg.startsWith("شمش #") ||
                                            seg.contains("در تاریخ ") ||
                                            seg.contains("- تاریخ:")
                                        )
                                }
                                .distinct()
                            val mergedNotes = (
                                newNotes.split(Regex("[|\\n]")).map { it.trim() }.filter { it.isNotBlank() } +
                                    auditSegments
                                ).distinct().joinToString(" | ")
                            val resolvedGoldType = if (
                                batch.goldType == "GOLD_MELTED" &&
                                (newCategory.trim() == "آبشده" || newCategory.trim() == "طلا آبشده")
                            ) {
                                "GOLD_MELTED"
                            } else {
                                newCategory.trim().ifBlank { batch.goldType }
                            }
                            val resolvedCarat = if (applyTechnicalSpecs && newCarat != null && newCarat > 0) {
                                newCarat
                            } else {
                                batch.carat
                            }
                            val resolvedWeight = if (applyTechnicalSpecs && newUnitWeight != null) {
                                if (newUnitWeight <= 0.0) 0.0 else newUnitWeight * batch.quantity.coerceAtLeast(1)
                            } else {
                                batch.weight
                            }
                            val resolvedStoneWeight = if (applyTechnicalSpecs && newUnitWeight != null) {
                                0.0
                            } else {
                                batch.stoneWeight
                            }
                            val resolvedNetWeight = if (applyTechnicalSpecs && newUnitWeight != null) {
                                if (newUnitWeight <= 0.0) 0.0 else resolvedWeight
                            } else {
                                batch.netWeight
                            }
                            val updated = batch.copy(
                                title = newTitle.trim().ifBlank { batch.title },
                                imageUri = newImageUri,
                                goldType = resolvedGoldType,
                                carat = resolvedCarat,
                                weight = resolvedWeight,
                                stoneWeight = resolvedStoneWeight,
                                netWeight = resolvedNetWeight,
                                notes = mergedNotes,
                                isActive = isActive
                            )
                            inventoryDao.updateItem(updated)
                            updatedBatches.add(updated)
                            val isClosedTerminalBatch =
                                batch.status.equals(com.example.data.db.GoldItemEntity.STATUS_SOLD, ignoreCase = true) ||
                                    batch.status.equals(com.example.data.db.GoldItemEntity.STATUS_MELTED, ignoreCase = true) ||
                                    batch.status.equals("مسترد به سازنده", ignoreCase = true)
                            if (!isClosedTerminalBatch) {
                                val familyDiffSummary = com.example.data.util.InventoryHistoryUtil.buildEditDiffSummary(
                                    before = batch,
                                    after = updated
                                )
                                if (familyDiffSummary.isNotBlank()) {
                                    val onlyActiveChanged = batch.isActive != updated.isActive &&
                                        com.example.data.util.InventoryHistoryUtil.buildEditDiffSummary(
                                            before = batch.copy(isActive = updated.isActive),
                                            after = updated
                                        ).isBlank()
                                    inventoryPartEventDao.insertEvent(
                                        buildPartEvent(
                                            itemId = updated.id,
                                            familyId = familyId,
                                            barcode = updated.barcode,
                                            itemTitle = updated.title,
                                            goldType = updated.goldType,
                                            eventType = if (onlyActiveChanged) {
                                                com.example.data.db.InventoryPartEventEntity.EVENT_STATUS_TOGGLED
                                            } else {
                                                com.example.data.db.InventoryPartEventEntity.EVENT_EDITED
                                            },
                                            fromLocation = batch.location,
                                            toLocation = updated.location,
                                            fromStatus = batch.status,
                                            toStatus = updated.status,
                                            quantityBefore = batch.quantity,
                                            quantityAfter = updated.quantity,
                                            weightBefore = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(batch),
                                            weightAfter = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(updated),
                                            carat = updated.carat,
                                            assayNumber = updated.assayNumber,
                                            changeSummary = familyDiffSummary
                                        )
                                    )
                                }
                            }
                        }
                        FamilyUpdateOutcome(
                            blockedMessage = null,
                            updatedBatches = updatedBatches,
                            applyTechnicalSpecs = applyTechnicalSpecs
                        ).also {
                            val newCanonical = com.example.data.util.ProductImageStorage.normalizeToCanonicalRef(newImageUri)
                            val obsolete = oldFamilyImageRefs.filter {
                                com.example.data.util.ProductImageStorage.normalizeToCanonicalRef(it) != newCanonical
                            }
                            if (obsolete.isNotEmpty()) {
                                pendingObsoleteFamilyImages.addAll(obsolete)
                            }
                        }
                    }
                }

                if (outcome.blockedMessage != null) {
                    _toastEvents.emit(outcome.blockedMessage)
                    return@launch
                }

                if (pendingObsoleteFamilyImages.isNotEmpty()) {
                    runCatching {
                        com.example.data.util.ProductImageStorage.deleteImagesIfUnreferenced(
                            context = getApplication(),
                            db = db,
                            candidateRefs = pendingObsoleteFamilyImages,
                            dbLock = financialMutex
                        )
                    }
                }

                val currentScanned = _uiState.value.scannedBarcode?.trim().orEmpty()
                val matchesCurrentScanned = currentScanned.isNotBlank() &&
                    outcome.updatedBatches.any { com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(it, currentScanned) }
                if (!isActive && matchesCurrentScanned) {
                    _uiState.update {
                        it.copy(
                            scannedBarcode = null,
                            currentItemImageUri = null,
                            outOfStockAlertMessage = null,
                            assayNumberInput = ""
                        )
                    }
                } else if (isActive && outcome.applyTechnicalSpecs && matchesCurrentScanned) {
                    populateFieldsFromBarcode(currentScanned)
                }
                val statusNotice = if (isActive) "فعال" else "غیرفعال"
                _toastEvents.emit("مشخصات مدل «$newTitle» و تمام پارت‌های آن ($statusNotice) به‌روزرسانی شد.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "updateModelFamilyDetails failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در به‌روزرسانی مشخصات مدل؛ تغییرات لغو شد.")
            } finally {
                if (imageProtectToken != null) {
                    com.example.data.util.ProductImageStorage.unprotectImages(imageProtectToken)
                }
            }
        }
    }

    /**
     * ارجاع کالای مرجوعی به سازنده / بنکدار و خروج از انبار
     */
    fun returnItemToManufacturer(
        itemId: Long,
        manufacturer: String,
        returnReason: String,
        grossWeight: Double,
        stoneWeight: Double
    ) {
        if (!grossWeight.isFinite() || !stoneWeight.isFinite() || grossWeight < 0.0 || stoneWeight < 0.0) {
            viewModelScope.launch { _toastEvents.emit("⛔ مقادیر وزن واردشده معتبر نیست.") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val (errorMsg, successMsg) = financialMutex.withLock {
                    db.withTransaction {
                        val item = inventoryDao.getItemById(itemId)
                            ?: return@withTransaction Pair("⛔ پارت موردنظر یافت نشد.", null)
                        if (item.status != com.example.data.db.GoldItemEntity.STATUS_RETURNED) {
                            return@withTransaction Pair("⛔ ارجاع به سازنده فقط برای پارت‌های با وضعیت «مرجوعی» مجاز است.", null)
                        }
                        val shamsiDate = com.example.ui.components.PersianFormatters.getCurrentShamsiDate()
                        val mfgLabel = manufacturer.trim().ifBlank { "سازنده نامشخص" }
                        val safeGross = if (grossWeight > 0.0) grossWeight else item.weight
                        val safeStone = stoneWeight.coerceIn(0.0, safeGross)
                        val netW = (safeGross - safeStone).coerceAtLeast(0.0)
                        val updatedNote = buildString {
                            if (item.notes.isNotBlank()) append("${item.notes} | ")
                            append("مسترد به سازنده ($mfgLabel) - علت: $returnReason - وزن ناخالص: $safeGross گرم (خالص: $netW گرم) - تاریخ: $shamsiDate")
                        }
                        val updated = item.copy(
                            status = "مسترد به سازنده",
                            location = "سازنده: $mfgLabel",
                            weight = safeGross,
                            stoneWeight = safeStone,
                            netWeight = netW,
                            notes = updatedNote
                        )
                        inventoryDao.updateItem(updated)
                        val familyId = if (item.parentId > 0L) item.parentId else item.id
                        inventoryPartEventDao.insertEvent(
                            buildPartEvent(
                                itemId = item.id,
                                familyId = familyId,
                                barcode = item.barcode,
                                itemTitle = item.title,
                                goldType = item.goldType,
                                eventType = com.example.data.db.InventoryPartEventEntity.EVENT_RETURNED_TO_MANUFACTURER,
                                fromLocation = item.location,
                                toLocation = updated.location,
                                fromStatus = item.status,
                                toStatus = updated.status,
                                quantityBefore = item.quantity,
                                quantityAfter = updated.quantity,
                                weightBefore = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(item),
                                weightAfter = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(updated),
                                carat = updated.carat,
                                assayNumber = updated.assayNumber,
                                affectedSerials = item.serialBarcodes,
                                changeSummary = buildString {
                                    append("سازنده: $mfgLabel")
                                    if (returnReason.trim().isNotBlank()) append(" | علت: ${returnReason.trim()}")
                                }
                            )
                        )
                        Pair(null, "قطعه «${item.title}» به سازنده ($mfgLabel) ارجاع داده شد.")
                    }
                }
                errorMsg?.let { _toastEvents.emit(it) }
                successMsg?.let { _toastEvents.emit(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "returnItemToManufacturer failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در ثبت ارجاع به سازنده؛ تغییرات لغو شد.")
            }
        }
    }

    /**
     * ارسال کالای مرجوعی به کارگاه تعمیرات طلاسازی
     */
    fun sendReturnedItemToWorkshop(
        itemId: Long,
        workshopName: String,
        repairDescription: String,
        grossWeight: Double,
        stoneWeight: Double
    ) {
        if (!grossWeight.isFinite() || !stoneWeight.isFinite() || grossWeight < 0.0 || stoneWeight < 0.0) {
            viewModelScope.launch { _toastEvents.emit("⛔ مقادیر وزن واردشده معتبر نیست.") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val (errorMsg, successMsg) = financialMutex.withLock {
                    db.withTransaction {
                        val item = inventoryDao.getItemById(itemId)
                            ?: return@withTransaction Pair("⛔ پارت موردنظر یافت نشد.", null)
                        if (item.status != com.example.data.db.GoldItemEntity.STATUS_RETURNED) {
                            return@withTransaction Pair("⛔ ارسال به کارگاه تعمیرات فقط برای پارت‌های با وضعیت «مرجوعی» مجاز است.", null)
                        }
                        val shamsiDate = com.example.ui.components.PersianFormatters.getCurrentShamsiDate()
                        val wsLabel = workshopName.trim().ifBlank { "کارگاه طلاسازی" }
                        val safeGross = if (grossWeight > 0.0) grossWeight else item.weight
                        val safeStone = stoneWeight.coerceIn(0.0, safeGross)
                        val netW = (safeGross - safeStone).coerceAtLeast(0.0)
                        val updatedNote = buildString {
                            if (item.notes.isNotBlank()) append("${item.notes} | ")
                            append("ارسال به تعمیرات ($wsLabel) - شرح: $repairDescription - وزن: $safeGross گرم - تاریخ: $shamsiDate")
                        }
                        val updated = item.copy(
                            status = com.example.data.db.GoldItemEntity.STATUS_IN_REPAIR,
                            location = com.example.data.db.GoldItemEntity.LOCATION_WORKSHOP,
                            weight = safeGross,
                            stoneWeight = safeStone,
                            netWeight = netW,
                            notes = updatedNote
                        )
                        inventoryDao.updateItem(updated)
                        val familyId = if (item.parentId > 0L) item.parentId else item.id
                        inventoryPartEventDao.insertEvent(
                            buildPartEvent(
                                itemId = item.id,
                                familyId = familyId,
                                barcode = item.barcode,
                                itemTitle = item.title,
                                goldType = item.goldType,
                                eventType = com.example.data.db.InventoryPartEventEntity.EVENT_REPAIR_SENT,
                                fromLocation = item.location,
                                toLocation = updated.location,
                                fromStatus = item.status,
                                toStatus = updated.status,
                                quantityBefore = item.quantity,
                                quantityAfter = updated.quantity,
                                weightBefore = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(item),
                                weightAfter = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(updated),
                                carat = updated.carat,
                                assayNumber = updated.assayNumber,
                                affectedSerials = item.serialBarcodes,
                                changeSummary = buildString {
                                    append("کارگاه: $wsLabel")
                                    if (repairDescription.trim().isNotBlank()) append(" | شرح: ${repairDescription.trim()}")
                                }
                            )
                        )
                        Pair(null, "قطعه «${item.title}» جهت تعمیر به کارگاه ارسال گردید.")
                    }
                }
                errorMsg?.let { _toastEvents.emit(it) }
                successMsg?.let { _toastEvents.emit(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "sendReturnedItemToWorkshop failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در ارسال کالا به کارگاه؛ تغییرات لغو شد.")
            }
        }
    }

    /**
     * تکمیل تعمیر کارگاهی و بازگشت قطعه به انبار (ویترین / گاوصندوق) با وضعیت «موجود» و وزن نهایی
     */
    fun completeWorkshopRepair(
        itemId: Long,
        finalGrossWeight: Double,
        finalStoneWeight: Double,
        targetLocation: String,
        repairCompletionNotes: String
    ) {
        if (!finalGrossWeight.isFinite() || !finalStoneWeight.isFinite() || finalGrossWeight < 0.0 || finalStoneWeight < 0.0) {
            viewModelScope.launch { _toastEvents.emit("⛔ مقادیر وزن نهایی واردشده معتبر نیست.") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val (errorMsg, successMsg) = financialMutex.withLock {
                    db.withTransaction {
                        val item = inventoryDao.getItemById(itemId)
                            ?: return@withTransaction Pair("⛔ پارت موردنظر یافت نشد.", null)
                        if (item.status != com.example.data.db.GoldItemEntity.STATUS_IN_REPAIR) {
                            return@withTransaction Pair("⛔ ثبت اتمام تعمیر فقط برای پارت‌های با وضعیت «در دست تعمیر» مجاز است.", null)
                        }
                        val cleanLoc = targetLocation.trim().ifBlank { com.example.data.db.GoldItemEntity.LOCATION_SHOWCASE }
                        if (cleanLoc == com.example.data.db.GoldItemEntity.LOCATION_RETURNED ||
                            cleanLoc == com.example.data.db.GoldItemEntity.LOCATION_MELTING
                        ) {
                            return@withTransaction Pair("⛔ موقعیت بازگشت انتخاب‌شده («$cleanLoc») معتبر نیست.", null)
                        }
                        val isBankCoin = com.example.data.util.InventoryStockChecker.isStandardBankCoin(item)
                        val safeGross = if (finalGrossWeight > 0.0) finalGrossWeight else item.weight
                        if (!isBankCoin && safeGross <= 0.001) {
                            return@withTransaction Pair("⛔ وزن نهایی قطعه باید بیشتر از صفر باشد.", null)
                        }
                        val shamsiDate = com.example.ui.components.PersianFormatters.getCurrentShamsiDate()
                        val safeStone = if (isBankCoin) 0.0 else finalStoneWeight.coerceIn(0.0, safeGross)
                        val netW = if (isBankCoin) 0.0 else (safeGross - safeStone).coerceAtLeast(0.0)
                        val extraNote = repairCompletionNotes.trim()
                        val logEntry = buildString {
                            append("تعمیر تکمیل و به $cleanLoc بازگشت (وزن نهایی: ${com.example.ui.components.PersianFormatters.formatWeight(safeGross)} گرم")
                            if (extraNote.isNotBlank()) append(" - $extraNote")
                            append(") - تاریخ: $shamsiDate")
                        }
                        val updatedNote = if (item.notes.isNotBlank()) "${item.notes} | $logEntry" else logEntry
                        val updated = item.copy(
                            status = com.example.data.db.GoldItemEntity.STATUS_AVAILABLE,
                            location = cleanLoc,
                            weight = safeGross,
                            stoneWeight = safeStone,
                            netWeight = netW,
                            notes = updatedNote
                        )
                        inventoryDao.updateItem(updated)
                        val familyId = if (item.parentId > 0L) item.parentId else item.id
                        inventoryPartEventDao.insertEvent(
                            buildPartEvent(
                                itemId = item.id,
                                familyId = familyId,
                                barcode = item.barcode,
                                itemTitle = item.title,
                                goldType = item.goldType,
                                eventType = com.example.data.db.InventoryPartEventEntity.EVENT_REPAIR_COMPLETED,
                                fromLocation = item.location,
                                toLocation = updated.location,
                                fromStatus = item.status,
                                toStatus = updated.status,
                                quantityBefore = item.quantity,
                                quantityAfter = updated.quantity,
                                weightBefore = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(item),
                                weightAfter = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(updated),
                                carat = updated.carat,
                                assayNumber = updated.assayNumber,
                                affectedSerials = item.serialBarcodes,
                                changeSummary = buildString {
                                    append("بازگشت پس از تعمیر به $cleanLoc")
                                    if (extraNote.isNotBlank()) append(" | $extraNote")
                                }
                            )
                        )
                        Pair(null, "قطعه «${item.title}» پس از اتمام تعمیر با وضعیت «موجود» به $cleanLoc بازگردانده شد.")
                    }
                }
                errorMsg?.let { _toastEvents.emit(it) }
                successMsg?.let { _toastEvents.emit(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "completeWorkshopRepair failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در ثبت اتمام تعمیر؛ تغییرات لغو شد.")
            }
        }
    }

    /**
     * استخراج خودکار نرخ لحظه‌ای طلای ۱۸ عیار از تابلوی بازار (یا ورودی ماشین‌حساب) جهت ثبت
     * به‌عنوان نرخ مرجع در رکورد ذوب؛ بدون تغییر در سود/زیان مبتنی بر بهای خرید تاریخی.
     */
    private fun resolveCurrent18kMarketPrice(fallbackPrice: Long = 0L): Long {
        val state = _uiState.value
        val resolved = com.example.data.util.CustomerCreditCalculator.resolveToday18kPrice(
            marketItems = state.marketItems,
            calculatorGoldPriceInput = state.goldPriceInput,
            isCalculatorCoinMode = state.goldType == GoldType.COIN
        )
        return when {
            resolved > 0L -> resolved
            fallbackPrice > 0L -> fallbackPrice
            else -> 0L
        }
    }

    /**
     * ذوب کالای مرجوعی و تبدیل مستقیم آن به طلای آبشده با بارکد جدید در انبار
     * (همراه با ثبت رکورد ترازنامه و سود/زیان ذوب جهت هماهنگی کامل با گزارش مالی)
     */
    fun meltReturnedItemToAbshodeh(
        itemId: Long,
        grossWeight: Double,
        stoneWeight: Double,
        carat: Int,
        notes: String,
        newBarcode: String,
        meltingFee: Long = 0L,
        assayNumber: String = ""
    ) {
        if (!grossWeight.isFinite() || !stoneWeight.isFinite() ||
            grossWeight < 0.0 || stoneWeight < 0.0 || meltingFee < 0L
        ) {
            viewModelScope.launch { _toastEvents.emit("⛔ مقادیر وزن یا هزینه ذوب نامعتبر است.") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val (errorMsg, finalMeltedBarcode) = financialMutex.withLock {
                    db.withTransaction {
                        val item = inventoryDao.getItemById(itemId)
                            ?: return@withTransaction Pair("⛔ پارت موردنظر یافت نشد.", null)
                        if (item.status != com.example.data.db.GoldItemEntity.STATUS_RETURNED) {
                            return@withTransaction Pair("⛔ ذوب تکی فقط برای پارت‌های با وضعیت «مرجوعی» مجاز است.", null)
                        }
                        val safeGross = if (grossWeight > 0.0) grossWeight else com.example.ui.components.resolveMeltGrossWeight(item)
                        val safeStone = stoneWeight.coerceIn(0.0, safeGross)
                        val netW = MoneyMath.subtractWeights(safeGross, safeStone)
                        if (netW <= 0.001) {
                            return@withTransaction Pair("⛔ وزن خالص طلای قابل ذوب باید بیشتر از صفر باشد.", null)
                        }
                        val shamsiDate = com.example.ui.components.PersianFormatters.getCurrentShamsiDate()
                        val safeMeltingFee = meltingFee.coerceAtLeast(0L)
                        val cleanAssay = assayNumber.trim()

                        val requestedBarcode = com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(newBarcode)
                        val resolvedBarcode = if (
                            requestedBarcode.isNotBlank() &&
                            !com.example.data.db.DatabaseTargetedQueries.hasBarcodeOrSerialConflict(
                                inventoryDao = inventoryDao,
                                candidateTokens = listOf(requestedBarcode)
                            )
                        ) {
                            requestedBarcode
                        } else {
                            val targetFamilyId = if (item.parentId > 0L) item.parentId else item.id.coerceAtLeast(1L)
                            com.example.data.db.DatabaseTargetedQueries.generateUniqueStructuredBarcode(
                                inventoryDao = inventoryDao,
                                category = "آبشده",
                                title = "طلای آبشده",
                                parentId = targetFamilyId,
                                partNumber = 1
                            )
                        }

                        // ۱. به‌روزرسانی و بایگانی قطعه قبلی به وضعیت «ذوب شده»
                        val updatedOriginalNote = buildString {
                            if (item.notes.isNotBlank()) append("${item.notes} | ")
                            append("ذوب شد و با بارکد آبشده $resolvedBarcode به انبار منتقل گردید - تاریخ: $shamsiDate")
                        }
                        val updatedOriginal = item.copy(
                            status = com.example.data.db.GoldItemEntity.STATUS_MELTED,
                            location = com.example.data.db.GoldItemEntity.LOCATION_MELTING,
                            notes = updatedOriginalNote
                        )
                        inventoryDao.updateItem(updatedOriginal)

                        // محاسبه تراز وزنی و مالی این قطعه برای ثبت در ترازنامه ذوب
                        val resolvedOrigGross = com.example.ui.components.resolveMeltGrossWeight(item).let { if (it > 0.0) it else safeGross }
                        val inputNet = MoneyMath.subtractWeights(resolvedOrigGross, item.stoneWeight.coerceAtLeast(0.0)).let {
                            if (it > 0.0) it else netW
                        }
                        val origCarat = com.example.ui.components.resolveDefaultMeltCarat(item)
                        val input750Bd = MoneyMath.weight750Equivalent(inputNet, origCarat)
                        val output750Bd = MoneyMath.weight750Equivalent(netW, carat)
                        val diff750Bd = output750Bd.subtract(input750Bd)
                        val input750Eq = MoneyMath.roundWeight4(input750Bd)
                        val output750Eq = MoneyMath.roundWeight4(output750Bd)
                        val diff750Eq = MoneyMath.roundWeight4(diff750Bd)

                        val rawPurchaseTotal = if (item.purchasePricePerGram > 0L) {
                            if (com.example.ui.components.isStandardBankCoinItem(item)) {
                                MoneyMath.coinRawValueToman(item.purchasePricePerGram, item.quantity)
                            } else {
                                MoneyMath.toToman(input750Bd.multiply(MoneyMath.bd(item.purchasePricePerGram), MoneyMath.MATH_CONTEXT))
                            }
                        } else 0L
                        val purchaseWagePct = if (item.purchaseWagePercent > 0.0 && item.purchaseWagePercent.isFinite()) {
                            item.purchaseWagePercent
                        } else if (item.notes.contains("اجرت خرید:")) {
                            PersianFormatters.parseAmount(
                                item.notes.substringAfter("اجرت خرید:").substringBefore("%").substringBefore("|").trim()
                            )
                        } else 0.0
                        val lostPurchaseWage = if (rawPurchaseTotal > 0L && purchaseWagePct > 0.0) {
                            MoneyMath.percentOf(rawPurchaseTotal, purchaseWagePct)
                        } else 0L
                        val lostPurchaseTax = if (lostPurchaseWage > 0L && item.purchaseTaxPercent > 0.0 && item.purchaseTaxPercent.isFinite()) {
                            MoneyMath.percentOf(lostPurchaseWage, item.purchaseTaxPercent)
                        } else 0L
                        val lostAccessories = if (item.accessoriesAmount > 0L) {
                            item.accessoriesAmount
                        } else {
                            PersianFormatters.parseToman(item.accessories).coerceAtLeast(0L)
                        }
                        val burnedExpenseTotal = lostPurchaseWage + lostPurchaseTax + lostAccessories
                        val totalDropAndFees = burnedExpenseTotal + safeMeltingFee
                        val totalCostBasis = (rawPurchaseTotal + totalDropAndFees).coerceAtLeast(0L)
                        val effectiveCostPerGram = when {
                            com.example.ui.components.isStandardBankCoinItem(item) && output750Eq > 0.0 ->
                                MoneyMath.averagePricePerGram(rawPurchaseTotal, output750Eq)
                            com.example.ui.components.isStandardBankCoinItem(item) && input750Eq > 0.0 ->
                                MoneyMath.averagePricePerGram(rawPurchaseTotal, input750Eq)
                            else -> item.purchasePricePerGram
                        }
                        val weightChangeVal = MoneyMath.toToman(diff750Bd.multiply(MoneyMath.bd(effectiveCostPerGram), MoneyMath.MATH_CONTEXT))
                        val netPnL = weightChangeVal - totalDropAndFees

                        // ۲. ثبت طلای آبشده جدید با بارکد یکتا در گاوصندوق
                        val abshodehNote = buildString {
                            if (cleanAssay.isNotBlank()) append("انگ ری‌گیری: $cleanAssay | ")
                            append("حاصل از ذوب قطعه مرجوعی «${item.title}» (بارکد قبلی: ${item.barcode})")
                            if (notes.isNotBlank()) append(" | $notes")
                            append(" - تاریخ: $shamsiDate")
                        }
                        val singleMeltCostStatus = when {
                            effectiveCostPerGram <= 0L || item.costBasisStatus == com.example.data.db.GoldItemEntity.COST_BASIS_UNKNOWN ->
                                com.example.data.db.GoldItemEntity.COST_BASIS_UNKNOWN
                            item.costBasisStatus == com.example.data.db.GoldItemEntity.COST_BASIS_PARTIAL ->
                                com.example.data.db.GoldItemEntity.COST_BASIS_PARTIAL
                            else -> com.example.data.db.GoldItemEntity.COST_BASIS_COMPLETE
                        }
                        val newMeltedItem = com.example.data.db.GoldItemEntity(
                            barcode = resolvedBarcode,
                            title = "طلای آبشده",
                            goldType = "GOLD_MELTED",
                            weight = netW,
                            carat = carat,
                            stoneWeight = 0.0,
                            netWeight = netW,
                            wagePercent = 0.0,
                            wageAmount = 0L,
                            purchasePricePerGram = effectiveCostPerGram,
                            profitPercent = 0.0,
                            quantity = 1,
                            location = com.example.data.db.GoldItemEntity.LOCATION_SAFE,
                            status = com.example.data.db.GoldItemEntity.STATUS_AVAILABLE,
                            notes = abshodehNote,
                            createdAt = System.currentTimeMillis(),
                            meltingFee = safeMeltingFee,
                            burnedExpense = burnedExpenseTotal,
                            assayNumber = cleanAssay,
                            initialQuantity = 1,
                            initialNetWeight = netW,
                            initialCostBasis = if (singleMeltCostStatus != com.example.data.db.GoldItemEntity.COST_BASIS_UNKNOWN) totalCostBasis else 0L,
                            remainingCostBasis = if (singleMeltCostStatus != com.example.data.db.GoldItemEntity.COST_BASIS_UNKNOWN) totalCostBasis else 0L,
                            costBasisStatus = singleMeltCostStatus
                        )
                        val newId = inventoryDao.insertItem(newMeltedItem)

                        val nowTs = System.currentTimeMillis()
                        val resolvedMkt18k = resolveCurrent18kMarketPrice(fallbackPrice = effectiveCostPerGram)
                        val singleMeltBatchId = meltBatchDao.insertMeltBatch(
                            com.example.data.db.MeltBatchEntity(
                                abshodehFamilyId = newId,
                                abshodehBarcode = resolvedBarcode,
                                title = "ذوب تکی: ${item.title}",
                                status = com.example.data.db.MeltBatchEntity.STATUS_COMPLETED,
                                sourceItemIdsCsv = item.id.toString(),
                                sourceBarcodesSummary = "${item.barcode} (${item.title})",
                                sourceItemCount = 1,
                                inputGrossWeight = resolvedOrigGross,
                                inputStoneWeight = item.stoneWeight,
                                inputNetWeight = inputNet,
                                inputWeight750Eq = input750Eq,
                                weightedAvgPurchasePricePerGram = effectiveCostPerGram,
                                totalRawPurchaseValue = rawPurchaseTotal,
                                lostPurchaseWageTotal = lostPurchaseWage,
                                lostAccessoriesTotal = lostAccessories,
                                lostStoneValueTotal = 0L,
                                meltingFeeTotal = safeMeltingFee,
                                totalCostBasis = totalCostBasis,
                                outputNetWeight = netW,
                                outputCarat = carat,
                                outputWeight750Eq = output750Eq,
                                weightDiff750Eq = diff750Eq,
                                ingotCount = 1,
                                ingotWeightsSummary = PersianFormatters.formatWeight(netW),
                                assayNumber = cleanAssay,
                                marketGoldPrice18kUsed = resolvedMkt18k,
                                outputMarketValueTotal = if (resolvedMkt18k > 0L) MoneyMath.toToman(output750Bd.multiply(MoneyMath.bd(resolvedMkt18k), MoneyMath.MATH_CONTEXT)) else 0L,
                                weightChangeValueToman = weightChangeVal,
                                totalValueDropToman = totalDropAndFees,
                                netMeltProfitOrLoss = netPnL,
                                sentAt = nowTs,
                                completedAt = nowTs,
                                notes = notes
                            )
                        )
                        val origFamilyId = if (item.parentId > 0L) item.parentId else item.id
                        inventoryPartEventDao.insertEvents(
                            listOf(
                                buildPartEvent(
                                    itemId = item.id,
                                    familyId = origFamilyId,
                                    barcode = item.barcode,
                                    itemTitle = item.title,
                                    goldType = item.goldType,
                                    eventType = com.example.data.db.InventoryPartEventEntity.EVENT_MELT_SENT,
                                    timestamp = nowTs,
                                    fromLocation = item.location,
                                    toLocation = updatedOriginal.location,
                                    fromStatus = item.status,
                                    toStatus = updatedOriginal.status,
                                    quantityBefore = item.quantity,
                                    quantityAfter = updatedOriginal.quantity,
                                    weightBefore = inputNet,
                                    weightAfter = netW,
                                    carat = carat,
                                    assayNumber = cleanAssay,
                                    relatedBatchId = singleMeltBatchId,
                                    affectedSerials = item.serialBarcodes,
                                    changeSummary = "ذوب تکی و تبدیل به آبشده $resolvedBarcode"
                                ),
                                buildPartEvent(
                                    itemId = newId,
                                    familyId = newId,
                                    barcode = resolvedBarcode,
                                    itemTitle = newMeltedItem.title,
                                    goldType = newMeltedItem.goldType,
                                    eventType = com.example.data.db.InventoryPartEventEntity.EVENT_MELT_COMPLETED,
                                    timestamp = nowTs,
                                    fromLocation = com.example.data.db.GoldItemEntity.LOCATION_MELTING,
                                    toLocation = newMeltedItem.location,
                                    fromStatus = com.example.data.db.GoldItemEntity.STATUS_IN_MELTING,
                                    toStatus = newMeltedItem.status,
                                    quantityBefore = 0,
                                    quantityAfter = newMeltedItem.quantity,
                                    weightBefore = inputNet,
                                    weightAfter = netW,
                                    carat = carat,
                                    assayNumber = cleanAssay,
                                    relatedBatchId = singleMeltBatchId,
                                    changeSummary = buildString {
                                        append("حاصل از ذوب قطعه ${item.barcode} (${item.title})")
                                        if (notes.trim().isNotBlank()) append(" | ${notes.trim()}")
                                    }
                                )
                            )
                        )
                        Pair(null, resolvedBarcode)
                    }
                }
                if (errorMsg != null) {
                    _toastEvents.emit(errorMsg)
                } else if (finalMeltedBarcode != null) {
                    _toastEvents.emit("قطعه ذوب شد و به عنوان «طلای آبشده» با بارکد $finalMeltedBarcode در گاوصندوق ثبت گردید.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "meltReturnedItemToAbshodeh failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در ثبت ذوب قطعه؛ تمام تغییرات به حالت قبل بازگردانده شد.")
            }
        }
    }

    /**
     * گام ۱ ذوب تجمیعی مرجوعی‌ها:
     * محاسبه میانگین موزون قیمت خرید و افت ارزش قطعات مرجوعی انتخاب‌شده، بایگانی آن‌ها به وضعیت «ذوب شده»
     * و ثبت یک مدل جدید «طلای آبشده (در حال ذوب)» با Parent ID مستقل در انبار + سند بوته ذوب در ترازنامه
     */
    fun sendReturnedItemsToBatchMelt(
        selectedItems: List<com.example.data.db.GoldItemEntity>,
        stoneWeightsByItemId: Map<Long, Double>,
        caratsByItemId: Map<Long, Int>,
        accessoriesByItemId: Map<Long, Long>,
        meltingFeeTotal: Long,
        furnaceNotes: String
    ) {
        if (selectedItems.isEmpty()) return
        if (meltingFeeTotal < 0L ||
            stoneWeightsByItemId.values.any { !it.isFinite() || it < 0.0 } ||
            accessoriesByItemId.values.any { it < 0L }
        ) {
            viewModelScope.launch { _toastEvents.emit("⛔ مقادیر وزن سنگ، متعلقات یا هزینه ذوب نامعتبر است.") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val (errorMsg, resultPair) = financialMutex.withLock {
                    db.withTransaction {
                        val requestedIds = selectedItems.map { it.id }.distinct()
                        val liveById = requestedIds.chunked(500)
                            .flatMap { chunk -> inventoryDao.getItemsByIds(chunk) }
                            .associateBy { it.id }
                        val liveReturnedItems = requestedIds
                            .mapNotNull { id -> liveById[id] }
                            .filter { it.status == com.example.data.db.GoldItemEntity.STATUS_RETURNED }
                        if (liveReturnedItems.isEmpty()) {
                            return@withTransaction Pair("⛔ هیچ پارت معتبری با وضعیت «مرجوعی» برای ارسال به بوته ذوب یافت نشد.", null)
                        }
                        val provisionalFamilyId = (inventoryDao.getMaxInventoryId() + 1L).coerceAtLeast(1L)
                        val crucibleBarcode = com.example.data.db.DatabaseTargetedQueries.generateUniqueStructuredBarcode(
                            inventoryDao = inventoryDao,
                            category = "آبشده",
                            title = "طلای آبشده",
                            parentId = provisionalFamilyId,
                            partNumber = 1
                        )

                        val shamsiDate = PersianFormatters.getCurrentShamsiDate()
                        var totalGrossBd = BigDecimal.ZERO
                        var totalStoneBd = BigDecimal.ZERO
                        var totalNetBd = BigDecimal.ZERO
                        var totalWeight750Bd = BigDecimal.ZERO
                        var totalRawPurchase = 0L
                        var totalLostWage = 0L
                        var totalLostAccessories = 0L
                        var weightedCaratNumeratorBd = BigDecimal.ZERO

                        val sourceSummaryParts = mutableListOf<String>()
                        val resolvedItemUpdates = mutableListOf<Triple<com.example.data.db.GoldItemEntity, Double, Int>>()

                        liveReturnedItems.forEach { item ->
                            val grossW = com.example.ui.components.resolveMeltGrossWeight(item)
                            val stoneW = (stoneWeightsByItemId[item.id] ?: item.stoneWeight).coerceIn(0.0, grossW)
                            val netW = MoneyMath.subtractWeights(grossW, stoneW)
                            val carat = (caratsByItemId[item.id] ?: com.example.ui.components.resolveDefaultMeltCarat(item)).coerceIn(100, 999)
                            val w750Bd = MoneyMath.weight750Equivalent(netW, carat)

                            val purchaseWagePct = if (item.purchaseWagePercent > 0.0 && item.purchaseWagePercent.isFinite()) {
                                item.purchaseWagePercent
                            } else if (item.notes.contains("اجرت خرید:")) {
                                PersianFormatters.parseAmount(
                                    item.notes.substringAfter("اجرت خرید:").substringBefore("%").substringBefore("|").trim()
                                )
                            } else 0.0

                            val rawVal = if (item.purchasePricePerGram > 0L) {
                                if (com.example.ui.components.isStandardBankCoinItem(item)) {
                                    MoneyMath.coinRawValueToman(item.purchasePricePerGram, item.quantity)
                                } else {
                                    MoneyMath.toToman(w750Bd.multiply(MoneyMath.bd(item.purchasePricePerGram), MoneyMath.MATH_CONTEXT))
                                }
                            } else 0L
                            val wageVal = if (rawVal > 0L && purchaseWagePct > 0.0) MoneyMath.percentOf(rawVal, purchaseWagePct) else 0L
                            val taxVal = if (wageVal > 0L && item.purchaseTaxPercent > 0.0 && item.purchaseTaxPercent.isFinite()) {
                                MoneyMath.percentOf(wageVal, item.purchaseTaxPercent)
                            } else 0L
                            val accVal = (accessoriesByItemId[item.id]
                                ?: item.accessoriesAmount.takeIf { it > 0L }
                                ?: PersianFormatters.parseToman(item.accessories)).coerceAtLeast(0L)

                            totalGrossBd = totalGrossBd.add(MoneyMath.bdStrict(grossW, "وزن ناخالص ذوب"))
                            totalStoneBd = totalStoneBd.add(MoneyMath.bdStrict(stoneW, "وزن سنگ ذوب"))
                            totalNetBd = totalNetBd.add(MoneyMath.bdStrict(netW, "وزن خالص ذوب"))
                            totalWeight750Bd = totalWeight750Bd.add(w750Bd)
                            totalRawPurchase += rawVal
                            totalLostWage += (wageVal + taxVal)
                            totalLostAccessories += accVal
                            weightedCaratNumeratorBd = weightedCaratNumeratorBd.add(MoneyMath.bdStrict(netW, "وزن خالص ذوب").multiply(MoneyMath.bd(carat), MoneyMath.MATH_CONTEXT))

                            sourceSummaryParts.add("${item.barcode} (${item.title}: ${PersianFormatters.formatWeight(netW)}g عیار $carat)")
                            resolvedItemUpdates.add(Triple(item, stoneW, carat))
                        }

                        val totalGross = MoneyMath.roundWeight(totalGrossBd)
                        val totalStoneW = MoneyMath.roundWeight(totalStoneBd)
                        val totalNet = MoneyMath.roundWeight(totalNetBd)
                        val totalWeight750 = MoneyMath.roundWeight4(totalWeight750Bd)

                        if (totalNet <= 0.001) {
                            return@withTransaction Pair("⛔ مجموع وزن خالص اقلام انتخابی برای ذوب باید بیشتر از صفر باشد.", null)
                        }

                        val weightedCarat = MoneyMath.toToman(
                            weightedCaratNumeratorBd.divide(totalNetBd, MoneyMath.DIVISION_SCALE, MoneyMath.ROUNDING_MODE)
                        ).toInt().coerceIn(500, 999)
                        val weightedAvgRawPerGram = MoneyMath.averagePricePerGram(totalRawPurchase, totalWeight750)
                        val cleanMeltingFee = meltingFeeTotal.coerceAtLeast(0L)
                        val burnedExpenseTotal = totalLostWage + totalLostAccessories
                        val totalValueDrop = burnedExpenseTotal + cleanMeltingFee
                        val totalCostBasis = (totalRawPurchase + totalValueDrop).coerceAtLeast(0L)

                        val cleanNotes = furnaceNotes.trim()
                        val crucibleTitle = "طلای آبشده (بوته ذوب ${PersianFormatters.toPersianDigits(liveReturnedItems.size.toString())} قلم)"
                        val crucibleNotes = buildString {
                            append("بوته ذوب تجمیعی (${liveReturnedItems.size} قطعه مرجوعی): ")
                            append(sourceSummaryParts.joinToString(" ، "))
                            if (cleanNotes.isNotBlank()) append(" | $cleanNotes")
                            append(" - ارسال به کوره: $shamsiDate")
                        }

                        val nowTs = System.currentTimeMillis()
                        val allBatchItemsComplete = liveReturnedItems.all {
                            it.purchasePricePerGram > 0L &&
                                it.costBasisStatus == com.example.data.db.GoldItemEntity.COST_BASIS_COMPLETE
                        }
                        val anyBatchItemKnown = liveReturnedItems.any {
                            it.purchasePricePerGram > 0L &&
                                it.costBasisStatus != com.example.data.db.GoldItemEntity.COST_BASIS_UNKNOWN
                        }
                        val batchMeltCostStatus = when {
                            allBatchItemsComplete && weightedAvgRawPerGram > 0L ->
                                com.example.data.db.GoldItemEntity.COST_BASIS_COMPLETE
                            anyBatchItemKnown && totalRawPurchase > 0L ->
                                com.example.data.db.GoldItemEntity.COST_BASIS_PARTIAL
                            else -> com.example.data.db.GoldItemEntity.COST_BASIS_UNKNOWN
                        }
                        val crucibleEntity = com.example.data.db.GoldItemEntity(
                            parentId = 0L,
                            barcode = crucibleBarcode,
                            title = crucibleTitle,
                            goldType = "GOLD_MELTED",
                            weight = totalNet,
                            carat = weightedCarat,
                            stoneWeight = 0.0,
                            netWeight = totalNet,
                            wagePercent = 0.0,
                            wageAmount = 0L,
                            purchasePricePerGram = weightedAvgRawPerGram,
                            profitPercent = 0.0,
                            quantity = 1,
                            location = com.example.data.db.GoldItemEntity.LOCATION_MELTING,
                            status = com.example.data.db.GoldItemEntity.STATUS_IN_MELTING,
                            notes = crucibleNotes,
                            createdAt = nowTs,
                            meltingFee = cleanMeltingFee,
                            burnedExpense = burnedExpenseTotal,
                            initialQuantity = 1,
                            initialNetWeight = totalNet,
                            initialCostBasis = if (batchMeltCostStatus != com.example.data.db.GoldItemEntity.COST_BASIS_UNKNOWN) totalCostBasis else 0L,
                            remainingCostBasis = if (batchMeltCostStatus != com.example.data.db.GoldItemEntity.COST_BASIS_UNKNOWN) totalCostBasis else 0L,
                            costBasisStatus = batchMeltCostStatus
                        )
                        val newMasterId = inventoryDao.insertItem(crucibleEntity)

                        // به‌روزرسانی تمام قطعات مرجوعی انتخاب‌شده به وضعیت «ذوب شده» با ثبت اوزان/عیار/متعلقات نهایی
                        resolvedItemUpdates.forEach { (item, finalStoneW, finalCarat) ->
                            val grossW = com.example.ui.components.resolveMeltGrossWeight(item)
                            val finalNetW = MoneyMath.subtractWeights(grossW, finalStoneW)
                            val finalAccVal = (accessoriesByItemId[item.id] ?: PersianFormatters.parseToman(item.accessories)).coerceAtLeast(0L)
                            val itemUpdatedNote = buildString {
                                if (item.notes.isNotBlank()) append("${item.notes} | ")
                                append("ذوب تجمیعی در بوته $crucibleBarcode (خالص: ${PersianFormatters.formatWeight(finalNetW)}g، عیار: $finalCarat) - تاریخ: $shamsiDate")
                            }
                            inventoryDao.updateItem(
                                item.copy(
                                    weight = grossW,
                                    stoneWeight = finalStoneW,
                                    netWeight = finalNetW,
                                    carat = finalCarat,
                                    accessories = if (finalAccVal > 0L) finalAccVal.toString() else "",
                                    status = com.example.data.db.GoldItemEntity.STATUS_MELTED,
                                    location = com.example.data.db.GoldItemEntity.LOCATION_MELTING,
                                    notes = itemUpdatedNote
                                )
                            )
                        }

                        // ثبت سند بوته ذوب برای تطبیق دقیق با ترازنامه وزنی و سود و زیان
                        val batchMeltId = meltBatchDao.insertMeltBatch(
                            com.example.data.db.MeltBatchEntity(
                                abshodehFamilyId = newMasterId,
                                abshodehBarcode = crucibleBarcode,
                                title = crucibleTitle,
                                status = com.example.data.db.MeltBatchEntity.STATUS_IN_MELTING,
                                sourceItemIdsCsv = liveReturnedItems.joinToString(",") { it.id.toString() },
                                sourceBarcodesSummary = sourceSummaryParts.joinToString(" ، "),
                                sourceItemCount = liveReturnedItems.size,
                                inputGrossWeight = totalGross,
                                inputStoneWeight = totalStoneW,
                                inputNetWeight = totalNet,
                                inputWeight750Eq = totalWeight750,
                                weightedAvgPurchasePricePerGram = weightedAvgRawPerGram,
                                totalRawPurchaseValue = totalRawPurchase,
                                lostPurchaseWageTotal = totalLostWage,
                                lostAccessoriesTotal = totalLostAccessories,
                                lostStoneValueTotal = 0L,
                                meltingFeeTotal = cleanMeltingFee,
                                totalCostBasis = totalCostBasis,
                                outputNetWeight = 0.0,
                                outputCarat = weightedCarat,
                                outputWeight750Eq = 0.0,
                                weightDiff750Eq = 0.0,
                                ingotCount = 1,
                                totalValueDropToman = totalValueDrop,
                                sentAt = nowTs,
                                notes = cleanNotes
                            )
                        )
                        val meltSentEvents = mutableListOf<com.example.data.db.InventoryPartEventEntity>()
                        meltSentEvents.add(
                            buildPartEvent(
                                itemId = newMasterId,
                                familyId = newMasterId,
                                barcode = crucibleBarcode,
                                itemTitle = crucibleTitle,
                                goldType = crucibleEntity.goldType,
                                eventType = com.example.data.db.InventoryPartEventEntity.EVENT_MELT_SENT,
                                timestamp = nowTs,
                                fromLocation = com.example.data.db.GoldItemEntity.LOCATION_SAFE,
                                toLocation = crucibleEntity.location,
                                fromStatus = com.example.data.db.GoldItemEntity.STATUS_RETURNED,
                                toStatus = crucibleEntity.status,
                                quantityBefore = liveReturnedItems.size,
                                quantityAfter = 1,
                                weightBefore = totalNet,
                                weightAfter = totalNet,
                                carat = weightedCarat,
                                relatedBatchId = batchMeltId,
                                changeSummary = buildString {
                                    append("تشکیل بوته ذوب تجمیعی از ${PersianFormatters.toPersianDigits(liveReturnedItems.size.toString())} پارت مرجوعی")
                                    if (cleanNotes.isNotBlank()) append(" | $cleanNotes")
                                }
                            )
                        )
                        resolvedItemUpdates.forEach { (item, finalStoneW, finalCarat) ->
                            val grossW = com.example.ui.components.resolveMeltGrossWeight(item)
                            val finalNetW = MoneyMath.subtractWeights(grossW, finalStoneW)
                            val srcFamilyId = if (item.parentId > 0L) item.parentId else item.id
                            meltSentEvents.add(
                                buildPartEvent(
                                    itemId = item.id,
                                    familyId = srcFamilyId,
                                    barcode = item.barcode,
                                    itemTitle = item.title,
                                    goldType = item.goldType,
                                    eventType = com.example.data.db.InventoryPartEventEntity.EVENT_MELT_SENT,
                                    timestamp = nowTs,
                                    fromLocation = item.location,
                                    toLocation = com.example.data.db.GoldItemEntity.LOCATION_MELTING,
                                    fromStatus = item.status,
                                    toStatus = com.example.data.db.GoldItemEntity.STATUS_MELTED,
                                    quantityBefore = item.quantity,
                                    quantityAfter = item.quantity,
                                    weightBefore = if (item.netWeight > 0.0) item.netWeight else item.weight,
                                    weightAfter = finalNetW,
                                    carat = finalCarat,
                                    assayNumber = item.assayNumber,
                                    relatedBatchId = batchMeltId,
                                    affectedSerials = item.serialBarcodes,
                                    changeSummary = "ارسال به بوته ذوب تجمیعی $crucibleBarcode"
                                )
                            )
                        }
                        inventoryPartEventDao.insertEvents(meltSentEvents)
                        Pair(null, Pair(liveReturnedItems.size, crucibleBarcode))
                    }
                }
                if (errorMsg != null) {
                    _toastEvents.emit(errorMsg)
                } else if (resultPair != null) {
                    val (itemCount, crucibleBarcode) = resultPair
                    _toastEvents.emit(
                        "🔥 ${PersianFormatters.toPersianDigits(itemCount.toString())} قطعه مرجوعی به کوره ذوب ارسال و با بارکد $crucibleBarcode ثبت شد.\nجهت تکمیل ذوب و ثبت عیار ری‌گیری از قسمت مدیریت انبار اقدام نمایید."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "sendReturnedItemsToBatchMelt failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در ثبت بوته ذوب تجمیعی؛ تغییرات لغو شد.")
            }
        }
    }

    /**
     * گام ۲ ذوب تجمیعی: تکمیل ذوب، ثبت عیار ری‌گیری، وزن نهایی، محاسبه سود/زیان و تبدیل به ۱ یا چند شمش آماده فروش
     */
    fun completeBatchMelting(
        crucibleRootItemId: Long,
        outputNetWeight: Double,
        outputCarat: Int,
        finalMeltingFeeTotal: Long,
        marketGoldPrice18kUsed: Long,
        assayNumber: String,
        targetLocation: String,
        ingotSpecs: List<com.example.ui.components.SplitIngotSpec>,
        completionNotes: String,
        updatedPurchasePricePerGram: Long = 0L,
        profitPercent: Double = 1.0
    ) {
        if (!outputNetWeight.isFinite() || outputNetWeight <= 0.0 ||
            finalMeltingFeeTotal < 0L ||
            marketGoldPrice18kUsed < 0L ||
            updatedPurchasePricePerGram < 0L ||
            !profitPercent.isFinite() || profitPercent < 0.0 ||
            ingotSpecs.any { !it.weight.isFinite() || it.weight < 0.0 }
        ) {
            viewModelScope.launch { _toastEvents.emit("⛔ مقادیر وزن یا مبلغ واردشده برای تکمیل ذوب معتبر نیست.") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val (errorMsg, resultPair) = financialMutex.withLock {
                    db.withTransaction {
                        val crucibleItem = inventoryDao.getItemById(crucibleRootItemId)
                            ?: return@withTransaction Pair("⛔ سند بوته ذوب موردنظر یافت نشد.", null)
                        if (crucibleItem.status != com.example.data.db.GoldItemEntity.STATUS_IN_MELTING) {
                            return@withTransaction Pair("⛔ این پارت در وضعیت «در حال ذوب» نمی‌باشد.", null)
                        }
                        val cleanLoc = targetLocation.trim().ifBlank { com.example.data.db.GoldItemEntity.LOCATION_SAFE }
                        if (cleanLoc == com.example.data.db.GoldItemEntity.LOCATION_RETURNED ||
                            cleanLoc == com.example.data.db.GoldItemEntity.LOCATION_MELTING
                        ) {
                            return@withTransaction Pair("⛔ موقعیت انتخاب‌شده برای ثبت شمش آبشده معتبر نیست.", null)
                        }
                        val familyId = if (crucibleItem.parentId > 0L) crucibleItem.parentId else crucibleItem.id
                        val existingMeltRecord = meltBatchDao.getByFamilyId(familyId)

                        val safeCarat = outputCarat.coerceIn(500, 999)
                        val safeFee = finalMeltingFeeTotal.coerceAtLeast(0L)
                        val output750Bd = MoneyMath.weight750Equivalent(outputNetWeight, safeCarat)
                        val input750Bd = existingMeltRecord?.inputWeight750Eq?.let { MoneyMath.bdStrict(it, "هم‌ارز ۷۵۰ ورودی ذوب") }
                            ?: MoneyMath.weight750Equivalent(crucibleItem.netWeight, crucibleItem.carat)
                        val diff750Bd = output750Bd.subtract(input750Bd)
                        val output750Eq = MoneyMath.roundWeight4(output750Bd)
                        val input750Eq = MoneyMath.roundWeight4(input750Bd)
                        val diff750Eq = MoneyMath.roundWeight4(diff750Bd)

                        val preservedWeightedPurchasePrice = if (updatedPurchasePricePerGram > 0L) {
                            updatedPurchasePricePerGram
                        } else {
                            existingMeltRecord?.weightedAvgPurchasePricePerGram?.takeIf { it > 0L }
                                ?: crucibleItem.purchasePricePerGram
                        }
                        val rawPurchaseTotal = if (
                            updatedPurchasePricePerGram > 0L &&
                            (existingMeltRecord == null || updatedPurchasePricePerGram != existingMeltRecord.weightedAvgPurchasePricePerGram)
                        ) {
                            MoneyMath.toToman(input750Bd.multiply(MoneyMath.bd(updatedPurchasePricePerGram), MoneyMath.MATH_CONTEXT))
                        } else {
                            existingMeltRecord?.totalRawPurchaseValue
                                ?: MoneyMath.toToman(input750Bd.multiply(MoneyMath.bd(preservedWeightedPurchasePrice), MoneyMath.MATH_CONTEXT))
                        }
                        val lostWage = existingMeltRecord?.lostPurchaseWageTotal ?: 0L
                        val lostAccessories = existingMeltRecord?.lostAccessoriesTotal ?: 0L
                        val lostStoneVal = existingMeltRecord?.lostStoneValueTotal ?: 0L
                        val totalDropAndFees = lostWage + lostAccessories + lostStoneVal + safeFee
                        val totalCostBasis = (rawPurchaseTotal + totalDropAndFees).coerceAtLeast(0L)

                        val weightChangeVal = MoneyMath.toToman(diff750Bd.multiply(MoneyMath.bd(preservedWeightedPurchasePrice), MoneyMath.MATH_CONTEXT))
                        val netPnL = weightChangeVal - totalDropAndFees
                        val preservedBurnedExpense = if (existingMeltRecord != null) {
                            existingMeltRecord.lostPurchaseWageTotal + existingMeltRecord.lostAccessoriesTotal + existingMeltRecord.lostStoneValueTotal
                        } else {
                            crucibleItem.burnedExpense
                        }

                        val cleanIngots = ingotSpecs.filter { it.weight > 0.0001 }.ifEmpty {
                            listOf(
                                com.example.ui.components.SplitIngotSpec(
                                    weight = outputNetWeight,
                                    assayNumber = assayNumber.trim(),
                                    notes = completionNotes.trim()
                                )
                            )
                        }
                        val shamsiDate = PersianFormatters.getCurrentShamsiDate()
                        val cleanAssay = assayNumber.trim()
                        val cleanCompletionNote = completionNotes.trim()

                        // تقسیم متناسب با وزن کل هزینه ذوب و کل هزینه سوخت‌شده بین تمام شمش‌های ایجادشده
                        val totalPiecesWeightBd = cleanIngots.fold(BigDecimal.ZERO) { acc, s -> acc.add(MoneyMath.bdStrict(s.weight, "وزن شمش")) }
                            .let { if (it <= BigDecimal.ZERO) BigDecimal("0.0001") else it }
                        var allocatedFeeSoFar = 0L
                        var allocatedBurnedSoFar = 0L
                        val perIngotFees = cleanIngots.mapIndexed { idx, spec ->
                            when {
                                cleanIngots.size == 1 -> safeFee
                                idx == cleanIngots.lastIndex -> (safeFee - allocatedFeeSoFar).coerceAtLeast(0L)
                                else -> MoneyMath.prorateToman(safeFee, MoneyMath.bdStrict(spec.weight, "وزن شمش"), totalPiecesWeightBd).also {
                                    allocatedFeeSoFar += it
                                }
                            }
                        }
                        val perIngotBurned = cleanIngots.mapIndexed { idx, spec ->
                            when {
                                cleanIngots.size == 1 -> preservedBurnedExpense
                                idx == cleanIngots.lastIndex -> (preservedBurnedExpense - allocatedBurnedSoFar).coerceAtLeast(0L)
                                else -> MoneyMath.prorateToman(preservedBurnedExpense, MoneyMath.bdStrict(spec.weight, "وزن شمش"), totalPiecesWeightBd).also {
                                    allocatedBurnedSoFar += it
                                }
                            }
                        }

                        val modelDisplayTitle = if (cleanIngots.size > 1) {
                            "طلای آبشده (${PersianFormatters.toPersianDigits(cleanIngots.size.toString())} شمش)"
                        } else {
                            "طلای آبشده"
                        }

                        fun buildIngotNotes(idx: Int, spec: com.example.ui.components.SplitIngotSpec): String {
                            val partNum = idx + 1
                            val resolvedAssay = spec.assayNumber.trim().ifBlank { cleanAssay }
                            val customPartNote = spec.notes.trim()
                            return buildString {
                                if (cleanIngots.size > 1) append("شمش #$partNum از ${cleanIngots.size} | ")
                                if (resolvedAssay.isNotBlank()) append("انگ ری‌گیری: $resolvedAssay | ")
                                if (customPartNote.isNotBlank()) append("$customPartNote | ")
                                if (existingMeltRecord != null && existingMeltRecord.sourceBarcodesSummary.isNotBlank()) {
                                    append("حاصل ذوب: ${existingMeltRecord.sourceBarcodesSummary} | ")
                                }
                                append("تکمیل ذوب: $shamsiDate")
                                if (cleanIngots.size > 1 && cleanCompletionNote.isNotBlank()) {
                                    append(" | $cleanCompletionNote")
                                } else if (cleanIngots.size == 1 && customPartNote.isBlank() && cleanCompletionNote.isNotBlank()) {
                                    append(" | $cleanCompletionNote")
                                }
                            }
                        }

                        val completedMeltCostStatus = when {
                            crucibleItem.costBasisStatus == com.example.data.db.GoldItemEntity.COST_BASIS_UNKNOWN ->
                                com.example.data.db.GoldItemEntity.COST_BASIS_UNKNOWN
                            preservedWeightedPurchasePrice <= 0L || totalCostBasis <= 0L ->
                                com.example.data.db.GoldItemEntity.COST_BASIS_UNKNOWN
                            crucibleItem.costBasisStatus == com.example.data.db.GoldItemEntity.COST_BASIS_PARTIAL ->
                                com.example.data.db.GoldItemEntity.COST_BASIS_PARTIAL
                            else -> com.example.data.db.GoldItemEntity.COST_BASIS_COMPLETE
                        }
                        val ingotCostShares = com.example.data.util.InventoryCostBasisUtil.allocateMeltSplitCosts(
                            totalCostBasis = totalCostBasis,
                            outputWeights750 = cleanIngots.map { MoneyMath.weight750Equivalent(it.weight, safeCarat).toDouble() },
                            isKnown = completedMeltCostStatus != com.example.data.db.GoldItemEntity.COST_BASIS_UNKNOWN
                        )

                        val firstIngot = cleanIngots.first()
                        inventoryDao.updateItem(
                            crucibleItem.copy(
                                title = modelDisplayTitle,
                                weight = firstIngot.weight,
                                stoneWeight = 0.0,
                                netWeight = firstIngot.weight,
                                carat = safeCarat,
                                purchasePricePerGram = preservedWeightedPurchasePrice,
                                profitPercent = profitPercent.coerceAtLeast(0.0),
                                status = com.example.data.db.GoldItemEntity.STATUS_AVAILABLE,
                                location = cleanLoc,
                                quantity = 1,
                                notes = buildIngotNotes(0, firstIngot),
                                meltingFee = perIngotFees.first(),
                                burnedExpense = perIngotBurned.first(),
                                assayNumber = firstIngot.assayNumber.trim().ifBlank { cleanAssay },
                                initialQuantity = 1,
                                initialNetWeight = firstIngot.weight,
                                initialCostBasis = ingotCostShares.firstOrNull() ?: 0L,
                                remainingCostBasis = ingotCostShares.firstOrNull() ?: 0L,
                                costBasisStatus = completedMeltCostStatus
                            )
                        )

                        // در صورت تقسیم به چند شمش کوچک، ایجاد پارت‌های ۲ تا N زیرمجموعه همان Parent ID با بارکد یکتا و سهم متناسب هزینه‌ها
                        val createdExtraIngots = mutableListOf<Triple<Long, String, com.example.ui.components.SplitIngotSpec>>()
                        if (cleanIngots.size > 1) {
                            val generatedInBatch = mutableSetOf<String>()
                            val nowTs = System.currentTimeMillis()
                            cleanIngots.drop(1).forEachIndexed { dropIdx, spec ->
                                val realIdx = dropIdx + 1
                                val partNum = realIdx + 1
                                val partBarcode = com.example.data.db.DatabaseTargetedQueries.generateUniqueStructuredBarcode(
                                    inventoryDao = inventoryDao,
                                    category = "آبشده",
                                    title = "طلای آبشده",
                                    parentId = familyId,
                                    partNumber = partNum,
                                    additionalReserved = generatedInBatch
                                )
                                generatedInBatch.add(com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(partBarcode))
                                val extraCostShare = ingotCostShares.getOrElse(realIdx) { 0L }
                                val extraId = inventoryDao.insertItem(
                                    com.example.data.db.GoldItemEntity(
                                        parentId = familyId,
                                        barcode = partBarcode,
                                        title = modelDisplayTitle,
                                        goldType = "GOLD_MELTED",
                                        weight = spec.weight,
                                        carat = safeCarat,
                                        stoneWeight = 0.0,
                                        netWeight = spec.weight,
                                        wagePercent = 0.0,
                                        wageAmount = 0L,
                                        purchasePricePerGram = preservedWeightedPurchasePrice,
                                        profitPercent = profitPercent.coerceAtLeast(0.0),
                                        quantity = 1,
                                        location = cleanLoc,
                                        status = com.example.data.db.GoldItemEntity.STATUS_AVAILABLE,
                                        notes = buildIngotNotes(realIdx, spec),
                                        createdAt = nowTs + realIdx,
                                        meltingFee = perIngotFees[realIdx],
                                        burnedExpense = perIngotBurned[realIdx],
                                        assayNumber = spec.assayNumber.trim().ifBlank { cleanAssay },
                                        isActive = crucibleItem.isActive,
                                        initialQuantity = 1,
                                        initialNetWeight = spec.weight,
                                        initialCostBasis = extraCostShare,
                                        remainingCostBasis = extraCostShare,
                                        costBasisStatus = completedMeltCostStatus
                                    )
                                )
                                createdExtraIngots.add(Triple(extraId, partBarcode, spec))
                            }
                        }

                        // تکمیل سند بوته ذوب در دیتابیس برای همگام‌سازی کامل با ترازنامه وزنی و سود و زیان
                        val nowDoneTs = System.currentTimeMillis()
                        val ingotSummaryStr = cleanIngots.joinToString(" + ") { PersianFormatters.formatWeight(it.weight) }
                        val combinedAssays = cleanIngots
                            .mapNotNull { it.assayNumber.trim().takeIf { a -> a.isNotBlank() } }
                            .distinct()
                            .joinToString(" ، ")
                            .ifBlank { cleanAssay }
                        val resolvedMarket18k = resolveCurrent18kMarketPrice(fallbackPrice = preservedWeightedPurchasePrice)
                        val resolvedOutputMarketVal = if (resolvedMarket18k > 0L) {
                            MoneyMath.toToman(output750Bd.multiply(MoneyMath.bd(resolvedMarket18k), MoneyMath.MATH_CONTEXT))
                        } else 0L
                        val resolvedMeltBatchId: Long = if (existingMeltRecord != null) {
                            meltBatchDao.updateMeltBatch(
                                existingMeltRecord.copy(
                                    title = modelDisplayTitle,
                                    status = com.example.data.db.MeltBatchEntity.STATUS_COMPLETED,
                                    weightedAvgPurchasePricePerGram = preservedWeightedPurchasePrice,
                                    totalRawPurchaseValue = rawPurchaseTotal,
                                    meltingFeeTotal = safeFee,
                                    totalCostBasis = totalCostBasis,
                                    outputNetWeight = outputNetWeight,
                                    outputCarat = safeCarat,
                                    outputWeight750Eq = output750Eq,
                                    weightDiff750Eq = diff750Eq,
                                    ingotCount = cleanIngots.size,
                                    ingotWeightsSummary = ingotSummaryStr,
                                    assayNumber = combinedAssays,
                                    marketGoldPrice18kUsed = resolvedMarket18k,
                                    outputMarketValueTotal = resolvedOutputMarketVal,
                                    weightChangeValueToman = weightChangeVal,
                                    totalValueDropToman = totalDropAndFees,
                                    netMeltProfitOrLoss = netPnL,
                                    completedAt = nowDoneTs,
                                    notes = listOf(existingMeltRecord.notes, cleanCompletionNote).filter { it.isNotBlank() }.joinToString(" | ")
                                )
                            )
                            existingMeltRecord.id
                        } else {
                            meltBatchDao.insertMeltBatch(
                                com.example.data.db.MeltBatchEntity(
                                    abshodehFamilyId = familyId,
                                    abshodehBarcode = crucibleItem.barcode,
                                    title = modelDisplayTitle,
                                    status = com.example.data.db.MeltBatchEntity.STATUS_COMPLETED,
                                    sourceItemCount = 1,
                                    inputGrossWeight = crucibleItem.weight,
                                    inputNetWeight = crucibleItem.netWeight,
                                    inputWeight750Eq = input750Eq,
                                    weightedAvgPurchasePricePerGram = preservedWeightedPurchasePrice,
                                    totalRawPurchaseValue = rawPurchaseTotal,
                                    meltingFeeTotal = safeFee,
                                    totalCostBasis = totalCostBasis,
                                    outputNetWeight = outputNetWeight,
                                    outputCarat = safeCarat,
                                    outputWeight750Eq = output750Eq,
                                    weightDiff750Eq = diff750Eq,
                                    ingotCount = cleanIngots.size,
                                    ingotWeightsSummary = ingotSummaryStr,
                                    assayNumber = combinedAssays,
                                    marketGoldPrice18kUsed = resolvedMarket18k,
                                    outputMarketValueTotal = resolvedOutputMarketVal,
                                    weightChangeValueToman = weightChangeVal,
                                    totalValueDropToman = totalDropAndFees,
                                    netMeltProfitOrLoss = netPnL,
                                    sentAt = crucibleItem.createdAt,
                                    completedAt = nowDoneTs,
                                    notes = cleanCompletionNote
                                )
                            )
                        }
                        val meltCompletedEvents = mutableListOf<com.example.data.db.InventoryPartEventEntity>()
                        val firstAssay = firstIngot.assayNumber.trim().ifBlank { cleanAssay }
                        meltCompletedEvents.add(
                            buildPartEvent(
                                itemId = crucibleItem.id,
                                familyId = familyId,
                                barcode = crucibleItem.barcode,
                                itemTitle = modelDisplayTitle,
                                goldType = "GOLD_MELTED",
                                eventType = com.example.data.db.InventoryPartEventEntity.EVENT_MELT_COMPLETED,
                                timestamp = nowDoneTs,
                                fromLocation = crucibleItem.location,
                                toLocation = cleanLoc,
                                fromStatus = crucibleItem.status,
                                toStatus = com.example.data.db.GoldItemEntity.STATUS_AVAILABLE,
                                quantityBefore = crucibleItem.quantity,
                                quantityAfter = 1,
                                weightBefore = crucibleItem.netWeight,
                                weightAfter = firstIngot.weight,
                                carat = safeCarat,
                                assayNumber = firstAssay,
                                relatedBatchId = resolvedMeltBatchId,
                                changeSummary = buildString {
                                    if (cleanIngots.size > 1) append("تکمیل ذوب و تقسیم به ${PersianFormatters.toPersianDigits(cleanIngots.size.toString())} شمش (شمش #۱)")
                                    else append("تکمیل ذوب و ثبت آبشده آماده فروش")
                                    if (cleanCompletionNote.isNotBlank()) append(" | $cleanCompletionNote")
                                }
                            )
                        )
                        createdExtraIngots.forEachIndexed { idx, (extraId, partBarcode, spec) ->
                            val partNum = idx + 2
                            val specAssay = spec.assayNumber.trim().ifBlank { cleanAssay }
                            meltCompletedEvents.add(
                                buildPartEvent(
                                    itemId = extraId,
                                    familyId = familyId,
                                    barcode = partBarcode,
                                    itemTitle = modelDisplayTitle,
                                    goldType = "GOLD_MELTED",
                                    eventType = com.example.data.db.InventoryPartEventEntity.EVENT_MELT_COMPLETED,
                                    timestamp = nowDoneTs + idx + 1,
                                    fromLocation = com.example.data.db.GoldItemEntity.LOCATION_MELTING,
                                    toLocation = cleanLoc,
                                    fromStatus = com.example.data.db.GoldItemEntity.STATUS_IN_MELTING,
                                    toStatus = com.example.data.db.GoldItemEntity.STATUS_AVAILABLE,
                                    quantityBefore = 0,
                                    quantityAfter = 1,
                                    weightBefore = 0.0,
                                    weightAfter = spec.weight,
                                    carat = safeCarat,
                                    assayNumber = specAssay,
                                    relatedBatchId = resolvedMeltBatchId,
                                    changeSummary = buildString {
                                        append("شمش #${PersianFormatters.toPersianDigits(partNum.toString())} حاصل از تکمیل ذوب بوته ${crucibleItem.barcode}")
                                        if (spec.notes.trim().isNotBlank()) append(" | ${spec.notes.trim()}")
                                    }
                                )
                            )
                        }
                        inventoryPartEventDao.insertEvents(meltCompletedEvents)
                        Pair(null, Pair(cleanIngots.size, safeCarat))
                    }
                }
                if (errorMsg != null) {
                    _toastEvents.emit(errorMsg)
                } else if (resultPair != null) {
                    val (ingotCount, caratRes) = resultPair
                    _toastEvents.emit("✅ ذوب تکمیل و ${PersianFormatters.toPersianDigits(ingotCount.toString())} شمش آبشده با عیار ${PersianFormatters.toPersianDigits(caratRes.toString())} آماده فروش شد.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "completeBatchMelting failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در تکمیل ذوب و ثبت شمش‌ها؛ تمام تغییرات لغو شد.")
            }
        }
    }

    /**
     * اسکن بارکد قطعه طلا و لود یا افزودن خودکار آن در فاکتور جاری
     */
    fun scanAndAddGoldItemToInvoice(barcode: String, onComplete: ((Boolean) -> Unit)? = null) {
        val cleanBarcode = barcode.trim()
        if (cleanBarcode.isBlank()) return

        viewModelScope.launch(Dispatchers.IO) {
            if (!ensureDbCompatible()) {
                withContext(Dispatchers.Main) { onComplete?.invoke(false) }
                return@launch
            }
            val lookup = resolveInventoryItemByBarcodeOrSerialStrict(cleanBarcode)
            val item = when (lookup) {
                is com.example.data.db.InventoryLookupResult.Found -> lookup.item
                is com.example.data.db.InventoryLookupResult.Ambiguous -> {
                    val msg = formatAmbiguousBarcodeMessage(cleanBarcode, lookup.matches.size)
                    _toastEvents.emit(msg)
                    withContext(Dispatchers.Main) {
                        com.example.ui.components.SoundFeedbackHelper.playDuplicateBeep()
                        _uiState.update { it.copy(outOfStockAlertMessage = msg) }
                        onComplete?.invoke(false)
                    }
                    return@launch
                }
                is com.example.data.db.InventoryLookupResult.NotFound -> null
            }
            if (item == null || !item.isActive) {
                _toastEvents.emit("❌ کالا با بارکد «$cleanBarcode» در انبار یافت نشد!")
                withContext(Dispatchers.Main) { onComplete?.invoke(false) }
                return@launch
            }

            if (com.example.data.util.GoldBarcodeUtil.isSpecificSerialSold(item, cleanBarcode)) {
                val cleanNorm = com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(cleanBarcode)
                val msg = "⚠️ بارکد سریالی «$cleanNorm» از پارت «${item.title}» قبلاً فروخته شده است!"
                _toastEvents.emit(msg)
                withContext(Dispatchers.Main) {
                    com.example.ui.components.SoundFeedbackHelper.playDuplicateBeep()
                    _uiState.update { it.copy(outOfStockAlertMessage = msg) }
                    onComplete?.invoke(false)
                }
                return@launch
            }

            // بررسی وضعیت اتمام موجودی با رعایت دسته‌بندی‌های وزنی
            val stockStatus = com.example.data.util.InventoryStockChecker.checkStock(item)
            if (stockStatus.isOutOfStock) {
                val alertMsg = stockStatus.message ?: "⚠️ اتمام موجودی! موجودی این قطعه («${item.title}») در انبار به پایان رسیده است."
                _toastEvents.emit(alertMsg)
                withContext(Dispatchers.Main) {
                    com.example.ui.components.SoundFeedbackHelper.playDuplicateBeep()
                    _uiState.update { it.copy(outOfStockAlertMessage = alertMsg) }
                    onComplete?.invoke(false)
                }
                return@launch
            }

            val state = _uiState.value
            val cleanNorm = com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(cleanBarcode)
            val isPackagedBatch = com.example.data.util.GoldBarcodeUtil.isPackagedSerialCategory(item.goldType, item.title, item.barcode)
            val allCartUsedSerials = state.invoiceGoldItems
                .flatMap { it.resolvedSerialList() }
                .map { com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(it) }
                .filter { it.isNotBlank() }
                .toSet()
            if (isPackagedBatch && cleanNorm.isNotBlank() && allCartUsedSerials.contains(cleanNorm)) {
                _toastEvents.emit("⚠️ بارکد سریالی «$cleanNorm» قبلاً به این فاکتور اضافه شده است!")
                withContext(Dispatchers.Main) {
                    com.example.ui.components.SoundFeedbackHelper.playDuplicateBeep()
                    onComplete?.invoke(false)
                }
                return@launch
            }

            val matchingCartItems = state.invoiceGoldItems.filter { it.containsAnyBatchMatch(item) }
            val inCartCount = matchingCartItems.sumOf { cartItem ->
                val serials = cartItem.resolvedSerialList()
                val matchedForThisBatch = serials.count { com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(item, it) }
                if (matchedForThisBatch > 0 && serials.size >= cartItem.count.coerceAtLeast(1)) {
                    matchedForThisBatch
                } else {
                    cartItem.count.coerceAtLeast(1)
                }
            }
            val inCartWeight = matchingCartItems.sumOf { cartItem ->
                val serials = cartItem.resolvedSerialList()
                val matchedForThisBatch = serials.count { com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(item, it) }
                if (matchedForThisBatch > 0 && serials.size >= cartItem.count.coerceAtLeast(1) && cartItem.count > 0) {
                    (cartItem.grossWeight.coerceAtLeast(0.0) / cartItem.count.toDouble()) * matchedForThisBatch
                } else {
                    cartItem.grossWeight.coerceAtLeast(0.0)
                }
            }

            val goldTypeEnum = com.example.data.model.InvoiceGoldItem.parseGoldType(item.goldType, item.title)
            val resolvedCoinType = if (goldTypeEnum == GoldType.COIN) {
                CoinType.resolve(title = item.title, carat = item.carat) ?: state.selectedCoinType
            } else {
                state.selectedCoinType
            }
            val isStdCoin = goldTypeEnum == GoldType.COIN && resolvedCoinType != CoinType.PARSIAN

            if ((item.quantity - inCartCount) <= 0) {
                _toastEvents.emit("⚠️ تمامی موجودی (${PersianFormatters.toPersianDigits(item.quantity.toString())} عدد) از «${item.title}» در این فاکتور ثبت شده است.")
                withContext(Dispatchers.Main) {
                    com.example.ui.components.SoundFeedbackHelper.playDuplicateBeep()
                    onComplete?.invoke(false)
                }
                return@launch
            }
            val isParsian = goldTypeEnum == GoldType.COIN && resolvedCoinType == CoinType.PARSIAN
            val isLegacySingleIngot = goldTypeEnum == GoldType.GOLD_INGOT && item.quantity > 1 &&
                com.example.ui.components.IngotWeightOption.ALL_OPTIONS.any { kotlin.math.abs(it.weightGrams - item.weight) < 0.001 } &&
                kotlin.math.abs(item.weight - resolveIngotUnitWeight(item)) < 0.001
            val isLegacySingleParsian = isParsian && item.quantity > 1 &&
                com.example.ui.components.ParsianWeightOption.ALL_OPTIONS.any { kotlin.math.abs(it.weightGrams - item.weight) < 0.001 } &&
                kotlin.math.abs(item.weight - resolveParsianUnitWeight(item)) < 0.001
            val effectiveAvailableWeight = when {
                isLegacySingleIngot -> resolveIngotUnitWeight(item) * item.quantity
                isLegacySingleParsian -> resolveParsianUnitWeight(item) * item.quantity
                else -> item.weight
            }
            if (!isStdCoin && (effectiveAvailableWeight - inCartWeight) <= 0.001) {
                _toastEvents.emit("⚠️ تمامی موجودی وزنی قطعه «${item.title}» در این فاکتور ثبت شده است.")
                withContext(Dispatchers.Main) {
                    com.example.ui.components.SoundFeedbackHelper.playDuplicateBeep()
                    onComplete?.invoke(false)
                }
                return@launch
            }

            // تشخیص کالاهای با وزن دقیق ثابت (سکه، سکه پارسیان، آبشده، شمش)
            val isFixedWeight = goldTypeEnum == GoldType.COIN ||
                goldTypeEnum == GoldType.GOLD_MELTED ||
                goldTypeEnum == GoldType.GOLD_INGOT ||
                item.goldType.contains("COIN", ignoreCase = true) ||
                item.goldType.contains("MELTED", ignoreCase = true) ||
                item.goldType.contains("INGOT", ignoreCase = true) ||
                item.title.contains("سکه") ||
                item.title.contains("پارسیان") ||
                item.title.contains("آبشده") ||
                item.title.contains("ابشده") ||
                item.title.contains("شمش")

            // برای کالاهای ساخته‌شده با تعداد بیش از ۱ عدد (مثل ۱۰ النگو)، هر بار باید روی ترازو وزن شود
            if (!isFixedWeight && item.quantity > 1) {
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(isIssueInvoiceSheetOpen = false) }
                    onComplete?.invoke(true)
                }
                populateFieldsFromBarcode(cleanBarcode)
                return@launch
            }

            val unitGrossWeight: Double
            val unitNetWeight: Double
            val unitStoneWeight: Double
            val itemTitleForInvoice: String
            val pricePerUnitOrGram: Long

            when (goldTypeEnum) {
                GoldType.GOLD_INGOT -> {
                    val unitIngotW = resolveIngotUnitWeight(item).coerceAtLeast(0.001)
                    unitGrossWeight = unitIngotW
                    unitNetWeight = unitIngotW
                    unitStoneWeight = 0.0
                    itemTitleForInvoice = buildIngotTitleWithWeight(item.title, unitIngotW)
                    pricePerUnitOrGram = findCoinMarketItem(CoinType.PARSIAN, state.marketItems)?.price?.let { MoneyMath.tomanFromDoubleOrZero(it) }?.takeIf { it > 0L }
                        ?: PersianFormatters.parseToman(state.goldPriceInput).let { if (it > 0L) it else 23_100_000L }
                }
                GoldType.COIN -> {
                    if (isStdCoin) {
                        unitGrossWeight = 1.0
                        unitNetWeight = 0.0
                        unitStoneWeight = 0.0
                        itemTitleForInvoice = item.title
                        pricePerUnitOrGram = findCoinMarketItem(resolvedCoinType, state.marketItems)?.price?.let { MoneyMath.tomanFromDoubleOrZero(it) }?.takeIf { it > 0L }
                            ?: resolvedCoinType.defaultPrice
                    } else {
                        val unitParsianW = resolveParsianUnitWeight(item).coerceAtLeast(0.001)
                        unitGrossWeight = unitParsianW
                        unitNetWeight = unitParsianW
                        unitStoneWeight = 0.0
                        itemTitleForInvoice = item.title
                        pricePerUnitOrGram = findCoinMarketItem(CoinType.PARSIAN, state.marketItems)?.price?.let { MoneyMath.tomanFromDoubleOrZero(it) }?.takeIf { it > 0L }
                            ?: PersianFormatters.parseToman(state.goldPriceInput).let { if (it > 0L) it else 23_100_000L }
                    }
                }
                else -> {
                    unitGrossWeight = item.weight.coerceAtLeast(0.001)
                    unitNetWeight = item.netWeight.coerceAtLeast(0.001)
                    unitStoneWeight = item.stoneWeight.coerceAtLeast(0.0)
                    itemTitleForInvoice = item.title
                    pricePerUnitOrGram = PersianFormatters.parseToman(state.goldPriceInput).let { if (it > 0L) it else 23_100_000L }
                }
            }

            val effectiveCarat = if (item.carat > 0) item.carat else goldTypeEnum.defaultCarat
            val profitPercent = PersianFormatters.parseAmount(state.profitPercentInput).let { if (it >= 0.0) it else 7.0 }
            val taxPercent = PersianFormatters.parseAmount(state.taxPercentInput).coerceAtLeast(0.0)

            val rawGoldPrice: Long
            val wage: Long
            val profit: Long
            val tax: Long
            val finalPrice: Long

            if (isStdCoin) {
                rawGoldPrice = pricePerUnitOrGram
                wage = 0L
                profit = MoneyMath.percentOf(rawGoldPrice, profitPercent)
                tax = MoneyMath.percentOf(profit, taxPercent)
                finalPrice = rawGoldPrice + profit + tax
            } else {
                val isNoWageOrMelted = goldTypeEnum == GoldType.GOLD_NO_WAGE || goldTypeEnum == GoldType.GOLD_MELTED
                rawGoldPrice = MoneyMath.rawGoldValueToman(pricePerUnitOrGram, unitNetWeight, effectiveCarat)
                val effectiveWagePct = if (goldTypeEnum == GoldType.COIN || isNoWageOrMelted) 0.0 else item.wagePercent
                wage = if (goldTypeEnum == GoldType.COIN || isNoWageOrMelted) 0L else if (effectiveWagePct > 0.0) MoneyMath.percentOf(rawGoldPrice, effectiveWagePct) else item.wageAmount
                profit = MoneyMath.percentOf(rawGoldPrice + wage, profitPercent)
                val effectiveTaxPct = if (isNoWageOrMelted) 0.0 else taxPercent
                tax = MoneyMath.percentOf(wage + profit, effectiveTaxPct)
                finalPrice = rawGoldPrice + wage + profit + tax
            }

            val assignedSerialBarcode = if (isPackagedBatch) {
                com.example.data.util.GoldBarcodeUtil.resolveMatchedActiveSerial(item, cleanBarcode)
                    ?: item.barcode.trim()
            } else {
                item.barcode.trim()
            }
            val invoiceItem = com.example.data.model.InvoiceGoldItem(
                id = "${assignedSerialBarcode}_${java.util.UUID.randomUUID()}",
                rowIndex = state.invoiceGoldItems.size,
                title = itemTitleForInvoice,
                barcode = assignedSerialBarcode,
                goldType = goldTypeEnum,
                carat = effectiveCarat,
                grossWeight = unitGrossWeight,
                stoneDeduction = unitStoneWeight,
                netWeight = unitNetWeight,
                pricePerGram = pricePerUnitOrGram,
                mesghalPrice = if (isStdCoin) 0L else MoneyMath.gramToMesghalPrice(pricePerUnitOrGram),
                wagePercent = if (goldTypeEnum == GoldType.COIN || goldTypeEnum == GoldType.GOLD_NO_WAGE || goldTypeEnum == GoldType.GOLD_MELTED) 0.0 else item.wagePercent,
                wageAmount = wage,
                profitPercent = profitPercent,
                profitAmount = profit,
                taxPercent = if (goldTypeEnum == GoldType.GOLD_NO_WAGE || goldTypeEnum == GoldType.GOLD_MELTED) 0.0 else taxPercent,
                taxAmount = tax,
                accessoriesPrice = 0L,
                discountAmount = 0L,
                finalPrice = finalPrice,
                count = 1,
                imageUri = item.imageUri,
                assayNumber = if (goldTypeEnum == GoldType.GOLD_MELTED) resolveItemAssayNumber(item) else "",
                serialBarcodes = if (isPackagedBatch && assignedSerialBarcode.isNotBlank()) listOf(assignedSerialBarcode) else emptyList(),
                coinTypeKey = if (goldTypeEnum == GoldType.COIN) resolvedCoinType.name else ""
            )

            val updatedList = com.example.data.model.InvoiceGoldItem.mergeOrAppendPackagedItem(
                currentList = state.invoiceGoldItems,
                newItem = invoiceItem,
                isPackagedSerial = isPackagedBatch,
                isBuyMode = state.invoiceMode == InvoiceMode.BUY
            )
            val mergedIntoExisting = updatedList.size == state.invoiceGoldItems.size
            _uiState.update { it.copy(invoiceGoldItems = updatedList, outOfStockAlertMessage = null) }
            val unitMsg = if (isStdCoin) "۱ عدد" else "${PersianFormatters.formatWeight(unitGrossWeight)} گرم"
            val serialMsg = if (isPackagedBatch && assignedSerialBarcode.isNotBlank()) " | سریال $assignedSerialBarcode" else ""
            val mergeHint = if (mergedIntoExisting) " (ادغام در ردیف هم‌مشخصات)" else ""
            _toastEvents.emit("✅ «$itemTitleForInvoice» ($unitMsg$serialMsg) به فاکتور افزوده شد$mergeHint")
            withContext(Dispatchers.Main) {
                com.example.ui.components.SoundFeedbackHelper.playSuccessBeep()
                onComplete?.invoke(true)
            }
        }
    }

    private fun resolveItemAssayNumber(item: com.example.data.db.GoldItemEntity): String {
        return item.assayNumber.trim().ifBlank {
            if (item.notes.contains("انگ ری‌گیری:")) {
                item.notes.substringAfter("انگ ری‌گیری:").substringBefore("|").trim()
            } else {
                ""
            }
        }
    }

    private fun resolveInvoiceItemBarcode(item: com.example.data.model.InvoiceGoldItem): String {
        return item.barcode.trim()
    }

    fun removeGoldItemFromInvoice(itemId: String) {
        val currentItems = _uiState.value.invoiceGoldItems
        val updated = currentItems.filterNot { it.id == itemId }
        _uiState.update { it.copy(invoiceGoldItems = updated) }
        viewModelScope.launch {
            _toastEvents.emit("قلم طلا از فاکتور حذف شد.")
        }
    }

    /**
     * دریافت مستقیم بارکد از بارکدخوان خارجی در صفحه اصلی (حالت فروش فروشگاه):
     * - پیش از StartupState.Ready هرگز دیتابیس را لمس نمی‌کند.
     * - هنگام اجرای عملیات مالی یا بازیابی بکاپ اسکن را با پیام شفاف رد می‌کند.
     * - هنگام جستجوی فعال قبلی، سیاست رد هم‌پوشانی (Busy-Reject) را بدون صف/Job نامحدود اعمال می‌کند.
     * - دقیقاً از همان مسیر جستجوی هدفمند و تکمیل فیلدهای populateFieldsFromBarcode استفاده می‌کند
     *   و هرگز بدون تأیید کاربر فاکتور صادر یا موجودی را تغییر نمی‌دهد.
     */
    fun handleExternalBarcodeScanForHome(barcode: String) {
        val cleanBarcode = barcode.trim()
        if (cleanBarcode.isBlank()) return
        if (_startupState.value !is StartupState.Ready) return
        if (financialMutex.isLocked || isIssuingInvoiceInFlight.get() || activeBackupRestoreCount.get() > 0) {
            viewModelScope.launch {
                _toastEvents.emit("عملیات مالی یا پشتیبان‌گیری در حال اجراست؛ لطفاً پس از پایان دوباره اسکن کنید.")
            }
            return
        }
        val sessionToken = externalBarcodeContextGeneration.get()
        val manualEditToken = goldSpecsUserEditGeneration.get()
        if (!isHomeExternalScanStillValid(sessionToken, manualEditToken)) {
            externalBarcodeStaleResultDroppedCount.incrementAndGet()
            return
        }
        if (!isBarcodeLookupInFlight.compareAndSet(false, true)) {
            externalBarcodeBusyRejectedCount.incrementAndGet()
            viewModelScope.launch {
                _toastEvents.emit("در حال جستجوی بارکد قبلی... لطفاً لحظه‌ای صبر کنید.")
            }
            return
        }
        externalBarcodeLookupCount.incrementAndGet()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                barcodeLookupMutex.withLock {
                    val delayMs = externalBarcodeLookupDelayForTestMs
                    if (delayMs > 0L) {
                        kotlinx.coroutines.delay(delayMs)
                    }
                    if (!isHomeExternalScanStillValid(sessionToken, manualEditToken)) {
                        externalBarcodeStaleResultDroppedCount.incrementAndGet()
                        return@withLock
                    }
                    populateFieldsFromBarcodeInternal(
                        cleanBarcode = cleanBarcode,
                        playSuccessSound = true,
                        validateBeforeApply = {
                            isHomeExternalScanStillValid(sessionToken, manualEditToken)
                        }
                    )
                }
            } finally {
                isBarcodeLookupInFlight.set(false)
            }
        }
    }

    /**
     * Look up item by barcode and populate fields without adding to invoice
     */
    fun populateFieldsFromBarcode(barcode: String) {
        val cleanBarcode = barcode.trim()
        if (cleanBarcode.isBlank()) return
        // اسکن دوربین یا ورود دستی، هر نتیجه معلق اسکن خارجی قبلی را بی‌اعتبار می‌کند (HID-03)
        invalidateExternalBarcodeContext()

        viewModelScope.launch(Dispatchers.IO) {
            barcodeLookupMutex.withLock {
                populateFieldsFromBarcodeInternal(
                    cleanBarcode = cleanBarcode,
                    playSuccessSound = false,
                    validateBeforeApply = null
                )
            }
        }
    }

    private suspend fun populateFieldsFromBarcodeInternal(
        cleanBarcode: String,
        playSuccessSound: Boolean,
        validateBeforeApply: (() -> Boolean)? = null
    ) {
            if (!ensureDbCompatible()) return
            val lookup = resolveInventoryItemByBarcodeOrSerialStrict(cleanBarcode)
            val item = when (lookup) {
                is com.example.data.db.InventoryLookupResult.Found -> lookup.item
                is com.example.data.db.InventoryLookupResult.Ambiguous -> {
                    val msg = formatAmbiguousBarcodeMessage(cleanBarcode, lookup.matches.size)
                    var applied = false
                    withContext(Dispatchers.Main) {
                        if (validateBeforeApply != null && !validateBeforeApply()) {
                            externalBarcodeStaleResultDroppedCount.incrementAndGet()
                            return@withContext
                        }
                        applied = true
                        _matchedScannedInventoryItem.value = null
                        com.example.ui.components.SoundFeedbackHelper.playDuplicateBeep()
                        _uiState.update { it.copy(outOfStockAlertMessage = msg) }
                    }
                    if (applied) {
                        _toastEvents.emit(msg)
                    }
                    return
                }
                is com.example.data.db.InventoryLookupResult.NotFound -> null
            }
            if (item == null || !item.isActive) {
                var applied = false
                withContext(Dispatchers.Main) {
                    if (validateBeforeApply != null && !validateBeforeApply()) {
                        externalBarcodeStaleResultDroppedCount.incrementAndGet()
                        return@withContext
                    }
                    applied = true
                    _matchedScannedInventoryItem.value = null
                    if (playSuccessSound) {
                        com.example.ui.components.SoundFeedbackHelper.playDuplicateBeep()
                    }
                }
                if (applied) {
                    _toastEvents.emit("❌ کالا با بارکد «$cleanBarcode» در انبار یافت نشد!")
                }
                return
            }

            // حفظ دقیق حروف بارکد کالای یافت‌شده تا در بارکدهای قدیمی متداخل (مثلاً zn-dup-99 در کنار ZN-DUP-99) به رکورد دیگر تغییر نکند
            val resolvedSerialBarcode = com.example.data.util.GoldBarcodeUtil.resolveMatchedActiveSerial(item, cleanBarcode)
                ?: item.barcode.trim().ifBlank { com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(cleanBarcode) }
            val isThisSerialSold = com.example.data.util.GoldBarcodeUtil.isSpecificSerialSold(item, cleanBarcode)

            // بررسی وضعیت اتمام موجودی (وزن، تعداد و فروش) با در نظر گرفتن دسته‌بندی‌های وزنی
            val stockStatus = com.example.data.util.InventoryStockChecker.checkStock(item)
            val resolvedGoldType = com.example.data.model.InvoiceGoldItem.parseGoldType(item.goldType, item.title)
            val currentSnapshot = _uiState.value
            val resolvedCoinType = if (resolvedGoldType == GoldType.COIN) {
                CoinType.resolve(title = item.title, carat = item.carat) ?: currentSnapshot.selectedCoinType
            } else {
                currentSnapshot.selectedCoinType
            }

            val wasStandardCoin = currentSnapshot.goldType == GoldType.COIN && currentSnapshot.selectedCoinType != CoinType.PARSIAN
            val isNowStandardCoin = resolvedGoldType == GoldType.COIN && resolvedCoinType != CoinType.PARSIAN
            val updatedPriceInput = when {
                isNowStandardCoin && (!wasStandardCoin || currentSnapshot.selectedCoinType != resolvedCoinType) -> {
                    val match = findCoinMarketItem(resolvedCoinType, currentSnapshot.marketItems)
                    val rawCoinPrice = match?.priceFormatted ?: PersianFormatters.formatCurrency(resolvedCoinType.defaultPrice)
                    rawCoinPrice.replace(",", "").replace("،", "").filter { it.isDigit() }.ifEmpty { currentSnapshot.goldPriceInput }
                }
                !isNowStandardCoin && wasStandardCoin -> {
                    val gold18Match = currentSnapshot.marketItems.find { it.id == "gold18" || it.id == "gold_18k" }
                    val rawGramPrice = gold18Match?.priceFormatted ?: currentSnapshot.goldPriceInput
                    rawGramPrice.replace(",", "").replace("،", "").filter { it.isDigit() }.ifEmpty { currentSnapshot.goldPriceInput }
                }
                else -> currentSnapshot.goldPriceInput
            }
            val resolvedCarat = if (item.carat > 0) item.carat else if (resolvedGoldType == GoldType.COIN) resolvedCoinType.carat else resolvedGoldType.defaultCarat

            val isIngot = resolvedGoldType == GoldType.GOLD_INGOT
            val isParsian = resolvedGoldType == GoldType.COIN && resolvedCoinType == CoinType.PARSIAN
            val resolvedIngotUnit = if (isIngot) resolveIngotUnitWeight(item) else 0.0
            val resolvedParsianUnit = if (isParsian) resolveParsianUnitWeight(item) else 0.0
            val populatedTitle = if (isIngot) buildIngotTitleWithWeight(item.title, resolvedIngotUnit) else item.title
            val populatedIngotUnitStr = if (isIngot && resolvedIngotUnit > 0.0) formatCleanDecimal(resolvedIngotUnit) else currentSnapshot.ingotUnitWeightInput
            val populatedParsianUnitStr = if (isParsian && resolvedParsianUnit > 0.0) formatCleanDecimal(resolvedParsianUnit) else currentSnapshot.parsianUnitWeightInput

            if (stockStatus.isOutOfStock || isThisSerialSold) {
                val alertMsg = if (isThisSerialSold) {
                    "⚠️ بارکد سریالی «$resolvedSerialBarcode» قبلاً فروخته شده است."
                } else {
                    stockStatus.message ?: "⚠️ اتمام موجودی! موجودی این قطعه («${item.title}») در انبار به پایان رسیده است."
                }
                var applied = false
                withContext(Dispatchers.Main) {
                    if (validateBeforeApply != null && !validateBeforeApply()) {
                        externalBarcodeStaleResultDroppedCount.incrementAndGet()
                        return@withContext
                    }
                    applied = true
                    _matchedScannedInventoryItem.value = item
                    com.example.ui.components.SoundFeedbackHelper.playDuplicateBeep()
                    _uiState.update { state ->
                        state.copy(
                            outOfStockAlertMessage = alertMsg,
                            scannedBarcode = resolvedSerialBarcode,
                            goldType = resolvedGoldType,
                            selectedCoinType = resolvedCoinType,
                            goldPriceInput = updatedPriceInput,
                            invoiceItemTitleInput = populatedTitle,
                            ingotUnitWeightInput = populatedIngotUnitStr,
                            parsianUnitWeightInput = populatedParsianUnitStr,
                            quantityInput = "1",
                            weightInput = when {
                                isNowStandardCoin -> "1"
                                isIngot && resolvedIngotUnit > 0.0 -> populatedIngotUnitStr
                                isParsian && resolvedParsianUnit > 0.0 -> populatedParsianUnitStr
                                item.weight > 0 -> item.weight.toString()
                                else -> "0"
                            },
                            caratInput = resolvedCarat.toString(),
                            carat = resolvedCarat,
                            assayNumberInput = if (resolvedGoldType == GoldType.GOLD_MELTED) resolveItemAssayNumber(item) else "",
                            wagePercentInput = if (resolvedGoldType == GoldType.COIN || resolvedGoldType == GoldType.GOLD_NO_WAGE || resolvedGoldType == GoldType.GOLD_MELTED) "0" else item.wagePercent.toString(),
                            currentItemImageUri = item.imageUri.ifBlank { null }
                        )
                    }
                    calculateNow()
                }
                if (applied) {
                    _toastEvents.emit(alertMsg)
                }
                return
            }

            // تشخیص کالاهای با وزن دقیق ثابت (سکه، سکه پارسیان، آبشده، شمش)
            val isFixedWeight = resolvedGoldType == GoldType.COIN ||
                    resolvedGoldType == GoldType.GOLD_MELTED ||
                    resolvedGoldType == GoldType.GOLD_INGOT ||
                    item.goldType.contains("COIN", ignoreCase = true) ||
                    item.goldType.contains("MELTED", ignoreCase = true) ||
                    item.goldType.contains("INGOT", ignoreCase = true) ||
                    item.title.contains("سکه") ||
                    item.title.contains("پارسیان") ||
                    item.title.contains("آبشده") ||
                    item.title.contains("ابشده") ||
                    item.title.contains("شمش")

            // طبق الزام اتحادیه طلا: اگر کالا غیر از سکه/پارسیان/آبشده/شمش باشد و بیش از ۱ عدد در انبار باشد،
            // احتمال تفاوت وزنی قطعات ساخته‌شده وجود دارد؛ بنابراین تکست‌باکس وزن خالی می‌ماند تا فروشنده خود قطعه را وزن کند.
            val shouldClearWeight = !isFixedWeight && item.quantity > 1
            val populatedWeight = when {
                isNowStandardCoin -> "1"
                isIngot && resolvedIngotUnit > 0.0 -> populatedIngotUnitStr
                isParsian && resolvedParsianUnit > 0.0 -> populatedParsianUnitStr
                shouldClearWeight -> ""
                item.weight > 0 -> item.weight.toString()
                else -> "0"
            }

            withContext(Dispatchers.Main) {
                if (validateBeforeApply != null && !validateBeforeApply()) {
                    externalBarcodeStaleResultDroppedCount.incrementAndGet()
                    return@withContext
                }
                _matchedScannedInventoryItem.value = item
                if (playSuccessSound) {
                    com.example.ui.components.SoundFeedbackHelper.playSuccessBeep()
                }
                _uiState.update { state ->
                    state.copy(
                        outOfStockAlertMessage = null,
                        scannedBarcode = resolvedSerialBarcode,
                        goldType = resolvedGoldType,
                        selectedCoinType = resolvedCoinType,
                        goldPriceInput = updatedPriceInput,
                        invoiceItemTitleInput = populatedTitle,
                        ingotUnitWeightInput = populatedIngotUnitStr,
                        parsianUnitWeightInput = populatedParsianUnitStr,
                        quantityInput = "1",
                        weightInput = populatedWeight,
                        caratInput = resolvedCarat.toString(),
                        carat = resolvedCarat,
                        assayNumberInput = if (resolvedGoldType == GoldType.GOLD_MELTED) resolveItemAssayNumber(item) else "",
                        wagePercentInput = if (resolvedGoldType == GoldType.COIN || resolvedGoldType == GoldType.GOLD_NO_WAGE || resolvedGoldType == GoldType.GOLD_MELTED) "0" else item.wagePercent.toString(),
                        currentItemImageUri = item.imageUri.ifBlank { null }
                    )
                }
                calculateNow()
                if (shouldClearWeight) {
                    _toastEvents.emit("✅ مشخصات «${item.title}» بارگذاری شد. موجودی این ردیف ${PersianFormatters.toPersianDigits(item.quantity.toString())} عدد است؛ وزن دقیق قطعه انتخابی را روی ترازو سنجیده و وارد نمایید.")
                } else {
                    _toastEvents.emit("✅ مشخصات «$populatedTitle» بارگذاری شد.")
                }
            }
    }

    fun clearScannedBarcode() {
        _matchedScannedInventoryItem.value = null
        _uiState.update { state ->
            state.copy(
                scannedBarcode = null,
                currentItemImageUri = null,
                outOfStockAlertMessage = null,
                assayNumberInput = ""
            )
        }
        viewModelScope.launch {
            _toastEvents.emit("بارکد از حافظه پاک شد و کالا به حالت بدون بارکد تغییر یافت.")
        }
    }

    fun clearOutOfStockAlert() {
        _uiState.update { it.copy(outOfStockAlertMessage = null) }
    }

    fun clearInvoiceGoldItems() {
        _uiState.update { it.copy(invoiceGoldItems = emptyList()) }
    }

    fun cancelActiveInvoiceAndUnlockItems() {
        clearInvoiceGoldItems()
        setIssueInvoiceSheetOpen(false)
    }

    fun addCurrentGoldItemToInvoice(
        saleCount: Int = 1,
        matchedBarcode: String? = null,
        customTitle: String? = null,
        itemDescription: String = ""
    ) {
        // اگر هنوز دکمه محاسبه زده نشده یا مقادیر تغییر کرده، ابتدا محاسبه را انجام می‌دهیم
        calculateNow()
        val state = _uiState.value
        val result = state.result

        val isBuy = state.invoiceMode == InvoiceMode.BUY
        val isCoin = state.goldType == com.example.data.model.GoldType.COIN
        val isParsian = isCoin && state.selectedCoinType == CoinType.PARSIAN
        val isStandardCoin = isCoin && !isParsian
        val isNoWage = state.goldType == com.example.data.model.GoldType.GOLD_NO_WAGE
        val isMelted = state.goldType == com.example.data.model.GoldType.GOLD_MELTED
        val isIngot = state.goldType == com.example.data.model.GoldType.GOLD_INGOT

        val countFromState = PersianFormatters.normalizeToEnglishDigits(state.quantityInput)
            .filter { it.isDigit() }
            .toIntOrNull()
            ?.coerceAtLeast(1) ?: saleCount.coerceAtLeast(1)
        val rawBarcodeCandidate = matchedBarcode?.trim().orEmpty().ifBlank { state.scannedBarcode?.trim().orEmpty() }
        val isPackagedScannedFromState = !isBuy && rawBarcodeCandidate.isNotBlank() && (isStandardCoin || isIngot || isParsian)
        val actualCount = when {
            isMelted -> 1
            isPackagedScannedFromState -> 1
            isStandardCoin || isIngot || isParsian -> countFromState
            else -> saleCount.coerceAtLeast(1)
        }

        if (customTitle.isNullOrBlank() && state.invoiceItemTitleInput.isBlank()) {
            viewModelScope.launch {
                _toastEvents.emit("لطفاً ابتدا شرح طلا را وارد فرمایید")
            }
            return
        }

        val grossWeight = PersianFormatters.parseAmount(state.weightInput)
        if ((!isStandardCoin && grossWeight <= 0.0) || ((isStandardCoin || isIngot || isParsian) && actualCount <= 0) || result == null) {
            viewModelScope.launch {
                _toastEvents.emit("لطفاً ابتدا وزن یا تعداد طلا را وارد فرمایید")
            }
            return
        }

        val actualBarcode = rawBarcodeCandidate
        val normActualBc = com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(actualBarcode)
        var isPackagedBatchForCart = !isBuy && (isStandardCoin || isIngot || isParsian) && normActualBc.isNotBlank()
        if (!isBuy && actualBarcode.isNotBlank()) {
            val cachedMatched = _matchedScannedInventoryItem.value
            val invItem = if (cachedMatched != null && cachedMatched.isActive && (
                    com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(cachedMatched, normActualBc) ||
                        cachedMatched.barcode.trim().equals(actualBarcode.trim(), ignoreCase = true) ||
                        cachedMatched.id.toString() == actualBarcode.trim()
                    )
            ) {
                cachedMatched
            } else {
                when (val lookup = runBlocking(Dispatchers.IO) {
                    if (!ensureDbCompatible()) {
                        com.example.data.db.InventoryLookupResult.NotFound
                    } else {
                        resolveInventoryItemByBarcodeOrSerialStrict(actualBarcode)
                    }
                }) {
                    is com.example.data.db.InventoryLookupResult.Found -> lookup.item
                    is com.example.data.db.InventoryLookupResult.Ambiguous -> {
                        viewModelScope.launch {
                            _toastEvents.emit(formatAmbiguousBarcodeMessage(actualBarcode, lookup.matches.size))
                        }
                        return
                    }
                    is com.example.data.db.InventoryLookupResult.NotFound -> null
                }
            }
            if (invItem != null) {
                if (com.example.data.util.GoldBarcodeUtil.isSpecificSerialSold(invItem, actualBarcode)) {
                    viewModelScope.launch {
                        _toastEvents.emit("⚠️ بارکد سریالی «$actualBarcode» قبلاً فروخته شده است.")
                    }
                    return
                }
                val stockStatus = com.example.data.util.InventoryStockChecker.checkStock(invItem)
                if (stockStatus.isOutOfStock) {
                    viewModelScope.launch {
                        _toastEvents.emit(stockStatus.message ?: "⛔ این قطعه در حال حاضر قابل فروش نیست.")
                    }
                    return
                }
                val isPackagedBatch = com.example.data.util.GoldBarcodeUtil.isPackagedSerialCategory(invItem.goldType, invItem.title, invItem.barcode)
                isPackagedBatchForCart = isPackagedBatch
                val allCartUsedSerials = state.invoiceGoldItems
                    .flatMap { it.resolvedSerialList() }
                    .map { com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(it) }
                    .filter { it.isNotBlank() }
                    .toSet()
                if (isPackagedBatch && normActualBc.isNotBlank() && allCartUsedSerials.contains(normActualBc)) {
                    viewModelScope.launch {
                        _toastEvents.emit("⚠️ بارکد سریالی «$normActualBc» قبلاً در این فاکتور ثبت شده است.")
                    }
                    return
                }
                val matchingCartItems = state.invoiceGoldItems.filter { it.containsAnyBatchMatch(invItem) }
                val inCartCount = matchingCartItems.sumOf { cartItem ->
                    val serials = cartItem.resolvedSerialList()
                    val matchedForThisBatch = serials.count { com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(invItem, it) }
                    if (matchedForThisBatch > 0 && serials.size >= cartItem.count.coerceAtLeast(1)) {
                        matchedForThisBatch
                    } else {
                        cartItem.count.coerceAtLeast(1)
                    }
                }
                val inCartWeight = matchingCartItems.sumOf { cartItem ->
                    val serials = cartItem.resolvedSerialList()
                    val matchedForThisBatch = serials.count { com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(invItem, it) }
                    if (matchedForThisBatch > 0 && serials.size >= cartItem.count.coerceAtLeast(1) && cartItem.count > 0) {
                        (cartItem.grossWeight.coerceAtLeast(0.0) / cartItem.count.toDouble()) * matchedForThisBatch
                    } else {
                        cartItem.grossWeight.coerceAtLeast(0.0)
                    }
                }
                val remainingCount = (invItem.quantity - inCartCount).coerceAtLeast(0)
                if (actualCount > remainingCount) {
                    viewModelScope.launch {
                        _toastEvents.emit("⚠️ تعداد درخواستی بیش از موجودی باقی‌مانده انبار (${PersianFormatters.toPersianDigits(remainingCount.toString())} عدد) است.")
                    }
                    return
                }
                if (!isStandardCoin) {
                    val remainingWeight = (invItem.weight - inCartWeight).coerceAtLeast(0.0)
                    val isLegacySingleIngotWeight = isIngot && invItem.quantity > 1 &&
                        com.example.ui.components.IngotWeightOption.ALL_OPTIONS.any { kotlin.math.abs(it.weightGrams - invItem.weight) < 0.001 } &&
                        kotlin.math.abs(invItem.weight - resolveIngotUnitWeight(invItem)) < 0.001
                    val isLegacySingleParsianWeight = isParsian && invItem.quantity > 1 &&
                        com.example.ui.components.ParsianWeightOption.ALL_OPTIONS.any { kotlin.math.abs(it.weightGrams - invItem.weight) < 0.001 } &&
                        kotlin.math.abs(invItem.weight - resolveParsianUnitWeight(invItem)) < 0.001
                    val effectiveRemainingWeight = when {
                        isLegacySingleIngotWeight -> resolveIngotUnitWeight(invItem) * remainingCount
                        isLegacySingleParsianWeight -> resolveParsianUnitWeight(invItem) * remainingCount
                        else -> remainingWeight
                    }
                    if (grossWeight > effectiveRemainingWeight + 0.001) {
                        viewModelScope.launch {
                            _toastEvents.emit("⚠️ وزن درخواستی بیش از موجودی باقی‌مانده انبار (${PersianFormatters.formatWeight(effectiveRemainingWeight)} گرم) است.")
                        }
                        return
                    }
                }
            }
        }

        val stoneDeduction = if (!isCoin && !isMelted && !isIngot) PersianFormatters.parseAmount(state.stoneDeductionInput) else 0.0
        val netGoldWeight = if (isStandardCoin) 0.0 else MoneyMath.subtractWeights(grossWeight, stoneDeduction)
        val pricePerGram = PersianFormatters.parseToman(state.goldPriceInput)
        val mesghal = if (isStandardCoin) 0L else if (state.mesghalPriceInput.isNotEmpty()) PersianFormatters.parseToman(state.mesghalPriceInput) else MoneyMath.gramToMesghalPrice(pricePerGram)
        val wagePercent = if (isBuy || isCoin || isNoWage || isMelted) 0.0 else PersianFormatters.parseAmount(state.wagePercentInput)
        val wageAmount = if (isBuy || isCoin || isNoWage || isMelted) 0L else result.wageAmount
        val profitPercent = if (isBuy && !isStandardCoin && !isMelted && !isIngot) 0.0 else PersianFormatters.parseAmount(state.profitPercentInput)
        val profitAmount = if (isBuy && !isStandardCoin && !isMelted && !isIngot) 0L else result.profitAmount
        val taxPercent = if (isBuy || isNoWage || isMelted) 0.0 else PersianFormatters.parseAmount(state.taxPercentInput)
        val taxAmount = if (isBuy || isNoWage || isMelted) 0L else result.taxAmount
        val accessoriesPrice = if (!isCoin && !isMelted && !isIngot) PersianFormatters.parseToman(state.accessoriesPriceInput) else 0L
        val discountAmount = if (!isBuy) PersianFormatters.parseToman(state.discountAmountInput) else 0L
        val finalPrice = if (isBuy) result.finalBuyPrice else result.finalSellPrice

        val title = if (!customTitle.isNullOrBlank()) {
            customTitle.trim()
        } else if (state.invoiceItemTitleInput.isNotBlank()) {
            state.invoiceItemTitleInput.trim()
        } else {
            when (state.goldType) {
                com.example.data.model.GoldType.COIN -> state.selectedCoinType.title
                com.example.data.model.GoldType.GOLD_MELTED -> "طلای آبشده"
                com.example.data.model.GoldType.GOLD_INGOT -> buildIngotTitleWithWeight(
                    "شمش طلا",
                    PersianFormatters.parseAmount(state.ingotUnitWeightInput).let { if (it > 0.0) it else grossWeight }
                )
                com.example.data.model.GoldType.GOLD_24K -> "طلای ۲۴ عیار"
                com.example.data.model.GoldType.GOLD_NO_WAGE -> "طلای بدون اجرت"
                else -> if (isBuy) "طلای ۱۸ عیار خریداری‌شده" else "طلای ۱۸ عیار"
            }
        }

        val itemUniqueId = if (actualBarcode.isNotBlank()) "${actualBarcode}_${java.util.UUID.randomUUID()}" else java.util.UUID.randomUUID().toString()

        val newItem = com.example.data.model.InvoiceGoldItem(
            id = itemUniqueId,
            rowIndex = state.invoiceGoldItems.size,
            title = title,
            barcode = actualBarcode,
            goldType = state.goldType,
            carat = state.carat,
            grossWeight = if (isStandardCoin) actualCount.toDouble() else grossWeight,
            stoneDeduction = stoneDeduction,
            netWeight = netGoldWeight,
            pricePerGram = pricePerGram,
            mesghalPrice = mesghal,
            wagePercent = wagePercent,
            wageAmount = wageAmount,
            profitPercent = profitPercent,
            profitAmount = profitAmount,
            taxPercent = taxPercent,
            taxAmount = taxAmount,
            accessoriesPrice = accessoriesPrice,
            discountAmount = discountAmount,
            finalPrice = finalPrice,
            count = actualCount,
            imageUri = state.currentItemImageUri ?: "",
            description = itemDescription.trim(),
            assayNumber = if (isMelted) state.assayNumberInput.trim() else "",
            serialBarcodes = if (isPackagedBatchForCart && normActualBc.isNotBlank()) listOf(normActualBc) else emptyList(),
            coinTypeKey = if (state.goldType == GoldType.COIN) state.selectedCoinType.name else ""
        )

        val updatedList = com.example.data.model.InvoiceGoldItem.mergeOrAppendPackagedItem(
            currentList = state.invoiceGoldItems,
            newItem = newItem,
            isPackagedSerial = isPackagedBatchForCart,
            isBuyMode = isBuy
        )
        val unitWeightForReset = if (isIngot) {
            PersianFormatters.parseAmount(state.ingotUnitWeightInput).let { if (it > 0.0) it else 1.0 }
        } else {
            PersianFormatters.parseAmount(state.parsianUnitWeightInput).let { if (it > 0.0) it else 1.0 }
        }
        _matchedScannedInventoryItem.value = null
        _uiState.update {
            it.copy(
                invoiceGoldItems = updatedList,
                currentItemImageUri = null,
                scannedBarcode = null,
                stoneDeductionInput = "",
                accessoriesPriceInput = "",
                discountAmountInput = "",
                assayNumberInput = "",
                quantityInput = "1",
                weightInput = if (isIngot || isParsian) formatCleanDecimal(unitWeightForReset) else it.weightInput
            )
        }
        calculateNow()

        viewModelScope.launch {
            _toastEvents.emit("«$title» با موفقیت به فاکتور اضافه شد (${PersianFormatters.toPersianDigits(updatedList.size.toString())} قلم ثبت شد)")
        }
    }


    fun saveAndIssueInvoice(
        customerName: String,
        customerPhone: String,
        itemTitle: String,
        notes: String = "",
        paymentMethod: String = "CASH",
        installmentPrepaymentMethod: String = "POS",
        paidAmount: Long = 0L,
        remainingAmount: Long = 0L,
        isSettled: Boolean = true,
        dueDateShamsi: String = "",
        dueTimestamp: Long = 0L,
        hasDueReminder: Boolean = true,
        bankAccountInfo: String = "",
        installmentsJson: String = "",
        appliedCredit: com.example.data.db.CustomerCreditEntity? = null,
        selectedGoldCredits: List<com.example.data.db.CustomerCreditEntity> = emptyList(),
        goldCreditRevaluations: Map<Long, Long> = emptyMap(),
        usedTomanCredits: List<com.example.data.db.CustomerCreditEntity> = emptyList(),
        tomanAmountDeducted: Long = 0L,
        goldSurplusAmount: Long = 0L,
        goldSurplusToFixedCredit: Boolean = true,
        todayGoldPriceUsedForCredit: Long = 0L,
        revaluedCreditAmount: Long = 0L,
        creditSurplusRefundAmount: Long = 0L,
        creditSurplusRefundMethod: String = "",
        creditSurplusRefundInfo: String = "",
        customerBankAccount: com.example.data.model.CustomerBankAccount? = null,
        onComplete: ((com.example.data.db.SalesInvoiceEntity) -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ): com.example.data.db.SalesInvoiceEntity? {
        if (!isIssuingInvoiceInFlight.compareAndSet(false, true)) {
            val busyMsg = "درخواست صدور فاکتور در حال پردازش است؛ لطفاً چند لحظه صبر کنید."
            viewModelScope.launch { _toastEvents.emit(busyMsg) }
            onError?.invoke(busyMsg)
            return null
        }

        val state = _uiState.value
        val items = state.invoiceGoldItems

        val invoice: com.example.data.db.SalesInvoiceEntity
        val itemsToDeduct: List<com.example.data.model.InvoiceGoldItem>
        val finalPrice: Long
        val isMultiCreditFlow: Boolean
        val effectiveGoldTotalValue: Long
        val goldAppliedToInvoice: Long
        val actualTomanDeducted: Long
        val effectiveSurplusToFixed: Long
        val effectiveSurplusCashRefund: Long
        val primaryAppliedCredit: com.example.data.db.CustomerCreditEntity?
        val hasCreditApplied: Boolean
        val effectiveAppliedCredit: Long
        val creditSettlementDirection: String
        val creditNetDifference: Long
        val actualIsSettled: Boolean
        val shamsiDate: String
        val invoiceNumber: String

        try {
            fun requireFiniteWeightOrPercent(value: Double, label: String): Double {
                if (!value.isFinite() || value < -0.0001) {
                    throw IllegalArgumentException("مقدار $label نامعتبر یا منفی است.")
                }
                return value.coerceAtLeast(0.0)
            }

            val grossWeight: Double
            val stoneDeduction: Double
            val netGoldWeight: Double
            val pricePerGram: Long
            val mesghal: Long
            val wagePercent: Double
            val wageAmount: Long
            val profitPercent: Double
            val profitAmount: Long
            val taxPercent: Double
            val taxAmount: Long
            val accessoriesPrice: Long
            val discountAmount: Long
            val mainItemTitle: String
            val goldTypeName: String
            val mainCarat: Int
            val itemsJsonString: String

            if (items.isNotEmpty()) {
                finalPrice = InvoicePaymentLogic.validateNonNegative(items.sumOf { it.finalPrice }, "مبلغ کل فاکتور")
                grossWeight = requireFiniteWeightOrPercent(MoneyMath.sumWeights(items.map { it.grossWeight }), "وزن ناخالص")
                stoneDeduction = requireFiniteWeightOrPercent(MoneyMath.sumWeights(items.map { it.stoneDeduction }), "وزن سنگ")
                netGoldWeight = requireFiniteWeightOrPercent(MoneyMath.sumWeights(items.map { it.netWeight }), "وزن خالص طلا")
                pricePerGram = InvoicePaymentLogic.validateNonNegative(items.firstOrNull()?.pricePerGram ?: 0L, "نرخ هر گرم")
                mesghal = InvoicePaymentLogic.validateNonNegative(items.firstOrNull()?.mesghalPrice ?: MoneyMath.gramToMesghalPrice(pricePerGram), "نرخ مثقال")
                wagePercent = requireFiniteWeightOrPercent(items.firstOrNull { it.wagePercent > 0.0 }?.wagePercent ?: (items.firstOrNull()?.wagePercent ?: 0.0), "درصد اجرت")
                wageAmount = InvoicePaymentLogic.validateNonNegative(items.sumOf { it.wageAmount }, "مبلغ اجرت")
                profitPercent = requireFiniteWeightOrPercent(items.firstOrNull { it.profitPercent > 0.0 }?.profitPercent ?: (items.firstOrNull()?.profitPercent ?: 0.0), "درصد سود")
                profitAmount = InvoicePaymentLogic.validateNonNegative(items.sumOf { it.profitAmount }, "مبلغ سود")
                taxPercent = requireFiniteWeightOrPercent(items.firstOrNull { it.taxPercent > 0.0 }?.taxPercent ?: (items.firstOrNull()?.taxPercent ?: 0.0), "درصد مالیات")
                taxAmount = InvoicePaymentLogic.validateNonNegative(items.sumOf { it.taxAmount }, "مبلغ مالیات")
                accessoriesPrice = InvoicePaymentLogic.validateNonNegative(items.sumOf { it.accessoriesPrice }, "مبلغ متعلقات")
                discountAmount = InvoicePaymentLogic.validateNonNegative(items.sumOf { it.discountAmount }, "مبلغ تخفیف")
                mainItemTitle = when {
                    items.size > 1 -> {
                        val isGenericOrItemMatch = itemTitle.isBlank() ||
                                itemTitle in listOf("طلای ۱۸ عیار", "مصنوع طلا", "طلای خریداری شده", "فروش طلا", "خرید طلا") ||
                                items.any { it.title.trim().equals(itemTitle.trim(), ignoreCase = true) }
                        if (isGenericOrItemMatch) {
                            val itemNames = items.take(2).joinToString(" + ") { it.title }
                            val suffix = if (items.size > 2) " و..." else ""
                            "${items.size} قلم طلا ($itemNames$suffix)"
                        } else {
                            itemTitle.trim()
                        }
                    }
                    items.size == 1 -> {
                        val single = items.first()
                        single.title.trim().ifBlank {
                            if (itemTitle.isNotBlank() && itemTitle !in listOf("طلای ۱۸ عیار", "مصنوع طلا", "طلای خریداری شده")) {
                                itemTitle.trim()
                            } else {
                                if (state.invoiceMode == InvoiceMode.BUY) "طلای خریداری شده" else "مصنوع طلا"
                            }
                        }
                    }
                    else -> itemTitle.trim().ifBlank { if (state.invoiceMode == InvoiceMode.BUY) "طلای خریداری شده" else "مصنوع طلا" }
                }
                goldTypeName = if (items.all { it.goldType == items[0].goldType }) items[0].goldType.name else "MULTI"
                mainCarat = items.firstOrNull()?.carat ?: 750
                val indexedItems = items.mapIndexed { idx, itm ->
                    itm.copy(
                        rowIndex = idx,
                        id = if (itm.id.isNotBlank() && items.count { it.id == itm.id } == 1) itm.id else "${itm.id.ifBlank { "item" }}_idx_$idx"
                    )
                }
                itemsToDeduct = indexedItems
                itemsJsonString = com.example.data.model.InvoiceGoldItem.listToJson(indexedItems)
            } else {
                calculateNow()
                val freshState = _uiState.value
                val result = freshState.result ?: run {
                    isIssuingInvoiceInFlight.set(false)
                    val err = "محاسبه فاکتور کامل نیست؛ لطفاً مقادیر را بررسی کنید."
                    viewModelScope.launch { _toastEvents.emit("⛔ $err") }
                    onError?.invoke(err)
                    return null
                }
                val isBuy = freshState.invoiceMode == InvoiceMode.BUY
                val isCoin = freshState.goldType == com.example.data.model.GoldType.COIN
                val isParsian = isCoin && freshState.selectedCoinType == CoinType.PARSIAN
                val isStandardCoin = isCoin && !isParsian
                val isNoWage = freshState.goldType == com.example.data.model.GoldType.GOLD_NO_WAGE
                val isMelted = freshState.goldType == com.example.data.model.GoldType.GOLD_MELTED
                val isSingleIngot = freshState.goldType == com.example.data.model.GoldType.GOLD_INGOT

                val countFromState = PersianFormatters.normalizeToEnglishDigits(freshState.quantityInput)
                    .filter { it.isDigit() }
                    .toIntOrNull()
                    ?.coerceAtLeast(1) ?: 1
                val actualCount = if (isMelted) 1 else countFromState

                val rawGross = PersianFormatters.parseAmount(freshState.weightInput)
                grossWeight = requireFiniteWeightOrPercent(if (isStandardCoin) actualCount.toDouble() else rawGross, "وزن ناخالص")
                stoneDeduction = requireFiniteWeightOrPercent(if (!isCoin && !isMelted && !isSingleIngot) PersianFormatters.parseAmount(freshState.stoneDeductionInput) else 0.0, "وزن سنگ")
                netGoldWeight = requireFiniteWeightOrPercent(if (isStandardCoin) 0.0 else MoneyMath.subtractWeights(grossWeight, stoneDeduction), "وزن خالص")
                pricePerGram = InvoicePaymentLogic.validateNonNegative(PersianFormatters.parseToman(freshState.goldPriceInput), "نرخ هر گرم")
                mesghal = InvoicePaymentLogic.validateNonNegative(if (isStandardCoin) 0L else if (freshState.mesghalPriceInput.isNotEmpty()) PersianFormatters.parseToman(freshState.mesghalPriceInput) else MoneyMath.gramToMesghalPrice(pricePerGram), "نرخ مثقال")
                wagePercent = requireFiniteWeightOrPercent(if (isBuy || isCoin || isNoWage || isMelted) 0.0 else PersianFormatters.parseAmount(freshState.wagePercentInput), "درصد اجرت")
                profitPercent = requireFiniteWeightOrPercent(if (isBuy && !isStandardCoin && !isMelted && !isSingleIngot) 0.0 else PersianFormatters.parseAmount(freshState.profitPercentInput), "درصد سود")
                taxPercent = requireFiniteWeightOrPercent(if (isBuy || isNoWage || isMelted) 0.0 else PersianFormatters.parseAmount(freshState.taxPercentInput), "درصد مالیات")
                accessoriesPrice = InvoicePaymentLogic.validateNonNegative(if (!isCoin && !isMelted && !isSingleIngot) PersianFormatters.parseToman(freshState.accessoriesPriceInput) else 0L, "مبلغ متعلقات")
                discountAmount = InvoicePaymentLogic.validateNonNegative(if (!isBuy) PersianFormatters.parseToman(freshState.discountAmountInput) else 0L, "مبلغ تخفیف")
                finalPrice = InvoicePaymentLogic.validateNonNegative(if (isBuy) result.finalBuyPrice else result.finalSellPrice, "مبلغ کل فاکتور")
                mainItemTitle = itemTitle.trim().ifBlank { if (isBuy) "طلای خریداری شده" else "مصنوع طلا" }
                goldTypeName = freshState.goldType.name
                mainCarat = freshState.carat
                wageAmount = InvoicePaymentLogic.validateNonNegative(if (isBuy) 0L else result.wageAmount, "مبلغ اجرت")
                profitAmount = InvoicePaymentLogic.validateNonNegative(if (isBuy && !isStandardCoin && !isMelted && !isSingleIngot) 0L else result.profitAmount, "مبلغ سود")
                taxAmount = InvoicePaymentLogic.validateNonNegative(if (isBuy) 0L else result.taxAmount, "مبلغ مالیات")
                val actualBarcode = freshState.scannedBarcode?.trim().orEmpty()
                val singleItem = com.example.data.model.InvoiceGoldItem(
                    id = if (actualBarcode.isNotBlank()) "${actualBarcode}_idx_0" else "item_idx_0",
                    rowIndex = 0,
                    title = mainItemTitle,
                    barcode = actualBarcode,
                    goldType = freshState.goldType,
                    carat = mainCarat,
                    grossWeight = grossWeight,
                    stoneDeduction = stoneDeduction,
                    netWeight = netGoldWeight,
                    pricePerGram = pricePerGram,
                    mesghalPrice = mesghal,
                    wagePercent = wagePercent,
                    wageAmount = wageAmount,
                    profitPercent = profitPercent,
                    profitAmount = profitAmount,
                    taxPercent = taxPercent,
                    taxAmount = taxAmount,
                    accessoriesPrice = accessoriesPrice,
                    discountAmount = discountAmount,
                    finalPrice = finalPrice,
                    count = actualCount,
                    imageUri = freshState.currentItemImageUri ?: "",
                    description = notes.trim(),
                    assayNumber = if (isMelted) freshState.assayNumberInput.trim() else "",
                    coinTypeKey = if (isCoin) freshState.selectedCoinType.name else ""
                )
                itemsToDeduct = listOf(singleItem)
                itemsJsonString = com.example.data.model.InvoiceGoldItem.listToJson(listOf(singleItem))
            }

            val safeTomanDeductedInput = InvoicePaymentLogic.validateNonNegative(tomanAmountDeducted, "اعتبار تومانی مصرف‌شده")
            val safeGoldSurplusInput = InvoicePaymentLogic.validateNonNegative(goldSurplusAmount, "مازاد اعتبار طلایی")
            val safeCreditRateInput = InvoicePaymentLogic.validateNonNegative(todayGoldPriceUsedForCredit, "نرخ طلای تسویه اعتبار")
            val safeRevaluedCreditInput = InvoicePaymentLogic.validateNonNegative(revaluedCreditAmount, "مبلغ اعتبار")
            val safeCreditSurplusRefundInput = InvoicePaymentLogic.validateNonNegative(creditSurplusRefundAmount, "عودت مازاد اعتبار")
            goldCreditRevaluations.values.forEach { crVal ->
                InvoicePaymentLogic.validateNonNegative(crVal, "ارزش روز اعتبار طلایی")
            }

            shamsiDate = PersianFormatters.getCurrentShamsiDate()
            val randomSuffix = (1000..9999).random()
            val invoicePrefix = if (state.invoiceMode == InvoiceMode.BUY) "BUY" else "INV"
            invoiceNumber = "$invoicePrefix-${System.currentTimeMillis() % 100000}-$randomSuffix"

            isMultiCreditFlow = selectedGoldCredits.isNotEmpty() || safeTomanDeductedInput > 0L
            effectiveGoldTotalValue = if (selectedGoldCredits.isNotEmpty()) {
                InvoicePaymentLogic.validateNonNegative(
                    selectedGoldCredits.sumOf {
                        goldCreditRevaluations[it.id] ?: com.example.data.util.CustomerCreditCalculator.evaluateActiveCreditValue(
                            credit = it,
                            today18kPrice = safeCreditRateInput,
                            marketItems = state.marketItems
                        )
                    },
                    "ارزش کل اعتبار طلایی"
                )
            } else 0L
            goldAppliedToInvoice = minOf(effectiveGoldTotalValue, finalPrice)
            actualTomanDeducted = if (safeTomanDeductedInput > 0L) {
                safeTomanDeductedInput.coerceAtMost((finalPrice - goldAppliedToInvoice).coerceAtLeast(0L))
            } else 0L
            val computedGoldSurplus = if (selectedGoldCredits.isNotEmpty()) {
                (effectiveGoldTotalValue - finalPrice).coerceAtLeast(0L)
            } else {
                safeGoldSurplusInput
            }
            effectiveSurplusToFixed = if (goldSurplusToFixedCredit && computedGoldSurplus > 0L) computedGoldSurplus else 0L
            effectiveSurplusCashRefund = when {
                isMultiCreditFlow -> if (!goldSurplusToFixedCredit && computedGoldSurplus > 0L) computedGoldSurplus else 0L
                else -> safeCreditSurplusRefundInput
            }

            primaryAppliedCredit = selectedGoldCredits.firstOrNull()
                ?: usedTomanCredits.firstOrNull()
                ?: appliedCredit
            hasCreditApplied = state.invoiceMode != InvoiceMode.BUY && (
                isMultiCreditFlow || (appliedCredit != null && safeRevaluedCreditInput > 0L)
            )
            effectiveAppliedCredit = InvoicePaymentLogic.resolveAppliedCreditToInvoice(
                hasCreditApplied = hasCreditApplied,
                isMultiCreditFlow = isMultiCreditFlow,
                goldAppliedToInvoice = goldAppliedToInvoice,
                actualTomanDeducted = actualTomanDeducted,
                revaluedCreditAmount = safeRevaluedCreditInput,
                finalPrice = finalPrice
            )
            creditSettlementDirection = when {
                !hasCreditApplied -> ""
                finalPrice > effectiveAppliedCredit -> com.example.data.db.CustomerCreditEntity.DIRECTION_CUSTOMER_PAYS
                effectiveSurplusCashRefund > 0L || effectiveSurplusToFixed > 0L || effectiveAppliedCredit > finalPrice ->
                    com.example.data.db.CustomerCreditEntity.DIRECTION_STORE_REFUNDS
                else -> com.example.data.db.CustomerCreditEntity.DIRECTION_EXACT_ZERO
            }
            creditNetDifference = when {
                !hasCreditApplied -> 0L
                effectiveSurplusCashRefund > 0L -> effectiveSurplusCashRefund
                effectiveSurplusToFixed > 0L -> effectiveSurplusToFixed
                else -> kotlin.math.abs(finalPrice - effectiveAppliedCredit)
            }

            val settlementOutcome = InvoicePaymentLogic.resolveInvoicePaymentSettlement(
                isBuyMode = state.invoiceMode == InvoiceMode.BUY,
                hasCreditApplied = hasCreditApplied,
                paymentMethod = paymentMethod,
                finalPrice = finalPrice,
                passedPaidAmount = paidAmount,
                passedRemainingAmount = remainingAmount,
                passedIsSettled = isSettled,
                effectiveAppliedCredit = effectiveAppliedCredit
            )
            val actualPaidAmount = settlementOutcome.paidAmount
            val actualRemainingAmount = settlementOutcome.remainingAmount
            actualIsSettled = settlementOutcome.isSettled

            val normalizedInstallmentsJson = run {
                val requiresInstallments = !actualIsSettled &&
                    actualRemainingAmount > 0L &&
                    InvoicePaymentLogic.isInstallmentPaymentMethod(paymentMethod)
                if (installmentsJson.isBlank()) {
                    if (requiresInstallments) {
                        throw IllegalArgumentException(
                            "برای صدور فاکتور اقساطی با مانده بدهی (${PersianFormatters.formatCurrency(actualRemainingAmount)} ت)، ثبت حداقل یک قسط پرداخت‌نشده الزامی است."
                        )
                    }
                    ""
                } else {
                    val parsedInst = com.example.data.model.InvoiceInstallment.listFromJsonStrict(installmentsJson)
                    val seenIds = mutableSetOf<String>()
                    val seenNumbers = mutableSetOf<Int>()
                    parsedInst.forEach { inst ->
                        val cleanId = inst.id.trim()
                        if (cleanId.isEmpty() || !seenIds.add(cleanId)) {
                            throw IllegalArgumentException("شناسه اقساط فاکتور نامعتبر یا تکراری است.")
                        }
                        if (inst.installmentNumber <= 0 || !seenNumbers.add(inst.installmentNumber)) {
                            throw IllegalArgumentException("شماره اقساط فاکتور باید مثبت و یکتا باشد.")
                        }
                        InvoicePaymentLogic.validateNonNegative(inst.amount, "مبلغ قسط شماره ${inst.installmentNumber}")
                    }
                    val finalJson = if (!actualIsSettled && actualRemainingAmount > 0L) {
                        if (parsedInst.isEmpty()) {
                            if (requiresInstallments) {
                                throw IllegalArgumentException(
                                    "برنامه اقساط فاکتور اقساطی با مانده بدهی نمی‌تواند خالی باشد."
                                )
                            }
                            ""
                        } else {
                            val reconciled = InvoicePaymentLogic.reconcileUnpaidInstallmentsToRemaining(
                                installments = parsedInst,
                                targetRemaining = actualRemainingAmount,
                                paymentMethodForAutoPaid = installmentPrepaymentMethod,
                                todayShamsi = shamsiDate,
                                nowTs = System.currentTimeMillis(),
                                allowAutoMarkPaid = (actualPaidAmount > 0L)
                            )
                            com.example.data.model.InvoiceInstallment.listToJson(reconciled)
                        }
                    } else {
                        com.example.data.model.InvoiceInstallment.listToJson(parsedInst)
                    }
                    InvoicePaymentLogic.validateInvoiceInstallmentsConsistency(
                        paymentMethod = paymentMethod,
                        remainingAmount = actualRemainingAmount,
                        isSettled = actualIsSettled,
                        isVoided = false,
                        installmentsJson = finalJson,
                        invoiceLabel = invoiceNumber
                    )
                    finalJson
                }
            }

            val appliedCreditDetailsJsonString = if (hasCreditApplied) {
                org.json.JSONObject().apply {
                    put("creditId", primaryAppliedCredit?.id ?: 0L)
                    put("todayGoldPrice18kUsed", safeCreditRateInput)
                    put("totalGoldCreditValue", effectiveGoldTotalValue)
                    put("goldAppliedToInvoice", goldAppliedToInvoice)
                    put("tomanAmountDeducted", actualTomanDeducted)
                    put("goldSurplusAmount", computedGoldSurplus)
                    put("goldSurplusToFixedCredit", goldSurplusToFixedCredit)
                    put("revaluedCreditAmount", effectiveAppliedCredit)
                    put("newInvoiceFinalPrice", finalPrice)
                    put("settlementDirection", creditSettlementDirection)
                    put("netDifferenceAmount", creditNetDifference)
                    put("refundToCustomerAmount", effectiveSurplusCashRefund)
                    put("refundToCustomerMethod", if (effectiveSurplusCashRefund > 0L) creditSurplusRefundMethod else "")
                    put("refundToCustomerInfo", if (effectiveSurplusCashRefund > 0L) creditSurplusRefundInfo else "")
                    if (selectedGoldCredits.isNotEmpty()) {
                        val goldArr = org.json.JSONArray()
                        selectedGoldCredits.forEach { cr ->
                            val crVal = goldCreditRevaluations[cr.id] ?: cr.originalAmount
                            goldArr.put(org.json.JSONObject().apply {
                                put("creditId", cr.id)
                                put("sourceInvoiceNumber", cr.sourceInvoiceNumber)
                                put("originalNetWeight", cr.originalNetWeight)
                                put("revaluedAmount", crVal)
                                put("originType", cr.originType)
                            })
                        }
                        put("goldCreditsApplied", goldArr)
                    }
                    if (primaryAppliedCredit != null) {
                        put("sourceInvoiceId", primaryAppliedCredit.sourceInvoiceId)
                        put("sourceInvoiceNumber", primaryAppliedCredit.sourceInvoiceNumber)
                        put("creditKind", primaryAppliedCredit.creditKind)
                        put("originType", primaryAppliedCredit.originType)
                    }
                }.toString()
            } else ""

            invoice = com.example.data.db.SalesInvoiceEntity(
                invoiceNumber = invoiceNumber,
                dateShamsi = shamsiDate,
                timestamp = System.currentTimeMillis(),
                customerName = customerName.trim().ifBlank { if (state.invoiceMode == InvoiceMode.BUY) "فروشنده محترم" else "مشتری محترم" },
                customerPhone = PersianFormatters.normalizeToEnglishDigits(customerPhone.trim()),
                itemTitle = mainItemTitle,
                goldType = goldTypeName,
                carat = mainCarat,
                grossWeight = grossWeight,
                stoneDeductionWeight = stoneDeduction,
                netGoldWeight = netGoldWeight,
                pricePerGram = pricePerGram,
                mesghalPrice = mesghal,
                wagePercent = wagePercent,
                wageAmount = wageAmount,
                profitPercent = profitPercent,
                profitAmount = profitAmount,
                taxPercent = taxPercent,
                taxAmount = taxAmount,
                accessoriesPrice = accessoriesPrice,
                discountAmount = discountAmount,
                finalPrice = finalPrice,
                notes = notes.trim(),
                paymentMethod = paymentMethod,
                installmentPrepaymentMethod = installmentPrepaymentMethod,
                paidAmount = actualPaidAmount,
                remainingAmount = actualRemainingAmount,
                isSettled = actualIsSettled,
                dueDateShamsi = if (actualIsSettled) "" else dueDateShamsi,
                dueTimestamp = if (actualIsSettled) 0L else dueTimestamp,
                hasDueReminder = !actualIsSettled && hasDueReminder,
                bankAccountInfo = bankAccountInfo.trim(),
                itemsJson = itemsJsonString,
                installmentsJson = normalizedInstallmentsJson,
                invoiceType = if (state.invoiceMode == InvoiceMode.BUY) "BUY" else "SELL",
                appliedCreditId = if (hasCreditApplied) (primaryAppliedCredit?.id ?: 0L) else 0L,
                appliedCreditAmount = effectiveAppliedCredit,
                appliedCreditDetailsJson = appliedCreditDetailsJsonString,
                creditRefundToCustomerAmount = if (hasCreditApplied) effectiveSurplusCashRefund else 0L,
                creditRefundToCustomerMethod = if (hasCreditApplied && effectiveSurplusCashRefund > 0L) creditSurplusRefundMethod else "",
                creditRefundToCustomerInfo = if (hasCreditApplied && effectiveSurplusCashRefund > 0L) creditSurplusRefundInfo.trim() else ""
            )
        } catch (e: CancellationException) {
            isIssuingInvoiceInFlight.set(false)
            throw e
        } catch (e: Exception) {
            isIssuingInvoiceInFlight.set(false)
            val errMsg = "⛔ ${e.message ?: "مقادیر مالی فاکتور نامعتبر است."}"
            Log.w("GoldCalculatorViewModel", "Invoice preparation rejected: ${e::class.java.simpleName}")
            viewModelScope.launch { _toastEvents.emit(errMsg) }
            onError?.invoke(errMsg)
            return null
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) {
                    val errMsg = "دیتابیس برنامه آماده یا سازگار نیست؛ صدور فاکتور متوقف شد."
                    _toastEvents.emit("⛔ $errMsg")
                    withContext(Dispatchers.Main) { onError?.invoke(errMsg) }
                    return@launch
                }
                val savedInvoice = financialMutex.withLock {
                    db.withTransaction {
                        // اعتبارسنجی لحظه‌ای موجودی دیتابیس برای تمام اقلام دارای بارکد پیش از ثبت قطعی فاکتور فروش
                        if (itemsToDeduct.isNotEmpty() && state.invoiceMode != InvoiceMode.BUY) {
                            val plannedCountByInvId = mutableMapOf<Long, Int>()
                            val plannedWeightByInvId = mutableMapOf<Long, Double>()
                            val plannedSerialsByInvId = mutableMapOf<Long, MutableSet<String>>()

                            for (item in itemsToDeduct) {
                                val itemSerials = item.resolvedSerialList()
                                val primaryBarcode = item.barcode.trim().ifBlank { itemSerials.firstOrNull().orEmpty() }
                                if (primaryBarcode.isBlank()) continue

                                val deductionChunks: List<Pair<com.example.data.db.GoldItemEntity?, List<String>>> = if (itemSerials.size > 1) {
                                    val grouped = linkedMapOf<Long, Pair<com.example.data.db.GoldItemEntity, MutableList<String>>>()
                                    val unresolvedSerials = mutableListOf<String>()
                                    for (ser in itemSerials) {
                                        when (val lookup = resolveInventoryItemByBarcodeOrSerialStrict(ser)) {
                                            is com.example.data.db.InventoryLookupResult.Found -> {
                                                val entry = grouped.getOrPut(lookup.item.id) { lookup.item to mutableListOf() }
                                                entry.second.add(ser)
                                            }
                                            is com.example.data.db.InventoryLookupResult.Ambiguous -> {
                                                throw InvoiceValidationAbortException(
                                                    formatAmbiguousBarcodeMessage(ser, lookup.matches.size)
                                                )
                                            }
                                            is com.example.data.db.InventoryLookupResult.NotFound -> {
                                                unresolvedSerials.add(ser)
                                            }
                                        }
                                    }
                                    buildList {
                                        grouped.values.forEach { (entity, list) -> add(entity to list.toList()) }
                                        if (unresolvedSerials.isNotEmpty()) add(null to unresolvedSerials.toList())
                                    }
                                } else {
                                    val singleInv = when (val lookup = resolveInventoryItemByBarcodeOrSerialStrict(primaryBarcode)) {
                                        is com.example.data.db.InventoryLookupResult.Found -> lookup.item
                                        is com.example.data.db.InventoryLookupResult.Ambiguous -> {
                                            throw InvoiceValidationAbortException(
                                                formatAmbiguousBarcodeMessage(primaryBarcode, lookup.matches.size)
                                            )
                                        }
                                        is com.example.data.db.InventoryLookupResult.NotFound -> null
                                    }
                                    listOf(singleInv to itemSerials.ifEmpty { listOf(primaryBarcode) })
                                }

                                val totalItemCount = item.count.coerceAtLeast(1)
                                val perUnitGross = if (totalItemCount > 0) item.grossWeight / totalItemCount.toDouble() else item.grossWeight

                                for ((resolvedInvRaw, chunkSerials) in deductionChunks) {
                                    val invItem = resolvedInvRaw?.let { inventoryDao.getItemById(it.id) ?: it } ?: continue
                                    val stockStatus = com.example.data.util.InventoryStockChecker.checkStock(invItem)
                                    if (stockStatus.isOutOfStock) {
                                        val errMsg = stockStatus.message ?: "⛔ قطعه «${invItem.title}» در انبار قابل فروش نیست."
                                        throw InvoiceValidationAbortException(errMsg)
                                    }

                                    val chunkCount = if (itemSerials.size > 1) chunkSerials.size.coerceAtLeast(1) else totalItemCount
                                    val isPackagedBatch = com.example.data.util.GoldBarcodeUtil.isPackagedSerialCategory(
                                        invItem.goldType,
                                        invItem.title,
                                        invItem.barcode
                                    )
                                    if (isPackagedBatch) {
                                        val usedSerials = plannedSerialsByInvId.getOrPut(invItem.id) { mutableSetOf() }
                                        for (targetSer in chunkSerials) {
                                            val normSer = com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(targetSer)
                                            if (normSer.isBlank()) continue
                                            if (com.example.data.util.GoldBarcodeUtil.isSpecificSerialSold(invItem, normSer)) {
                                                throw InvoiceValidationAbortException("⚠️ بارکد سریالی «$normSer» قبلاً فروخته شده است.")
                                            }
                                            if (!usedSerials.add(normSer)) {
                                                throw InvoiceValidationAbortException("⚠️ بارکد سریالی «$normSer» به‌صورت تکراری در این فاکتور انتخاب شده است.")
                                            }
                                        }
                                    }

                                    val nextPlannedQty = (plannedCountByInvId[invItem.id] ?: 0) + chunkCount
                                    if (nextPlannedQty > invItem.quantity) {
                                        val availQty = (invItem.quantity - (plannedCountByInvId[invItem.id] ?: 0)).coerceAtLeast(0)
                                        throw InvoiceValidationAbortException("⚠️ تعداد درخواستی برای «${invItem.title}» بیش از موجودی فعلی انبار (${PersianFormatters.toPersianDigits(availQty.toString())} عدد) است.")
                                    }
                                    plannedCountByInvId[invItem.id] = nextPlannedQty

                                    val isMeltedSaleCheck = item.goldType == GoldType.GOLD_MELTED ||
                                        com.example.data.model.InvoiceGoldItem.parseGoldType(invItem.goldType, invItem.title) == GoldType.GOLD_MELTED
                                    if (!item.isStandardCoinItem() && !isMeltedSaleCheck) {
                                        val isParsianSale = item.goldType == GoldType.COIN && !item.isStandardCoinItem()
                                        val chunkGrossTarget = if (itemSerials.size > 1) perUnitGross * chunkCount else item.grossWeight
                                        val isLegacyIngot = item.goldType == GoldType.GOLD_INGOT && invItem.quantity > 1 &&
                                            com.example.ui.components.IngotWeightOption.ALL_OPTIONS.any { kotlin.math.abs(it.weightGrams - invItem.weight) < 0.001 } &&
                                            kotlin.math.abs(invItem.weight - resolveIngotUnitWeight(invItem)) < 0.001
                                        val isLegacyParsian = isParsianSale && invItem.quantity > 1 &&
                                            com.example.ui.components.ParsianWeightOption.ALL_OPTIONS.any { kotlin.math.abs(it.weightGrams - invItem.weight) < 0.001 } &&
                                            kotlin.math.abs(invItem.weight - resolveParsianUnitWeight(invItem)) < 0.001

                                        if (!isLegacyIngot && !isLegacyParsian) {
                                            val plannedDeductGross = when {
                                                item.goldType == GoldType.GOLD_INGOT -> if (chunkGrossTarget > 0.0) chunkGrossTarget else resolveIngotUnitWeight(invItem) * chunkCount
                                                isParsianSale -> if (chunkGrossTarget > 0.0) chunkGrossTarget else resolveParsianUnitWeight(invItem) * chunkCount
                                                else -> chunkGrossTarget
                                            }
                                            val nextPlannedWt = (plannedWeightByInvId[invItem.id] ?: 0.0) + plannedDeductGross
                                            if (nextPlannedWt > invItem.weight + 0.001) {
                                                val availWt = (invItem.weight - (plannedWeightByInvId[invItem.id] ?: 0.0)).coerceAtLeast(0.0)
                                                throw InvoiceValidationAbortException("⚠️ وزن درخواستی برای «${invItem.title}» بیش از موجودی انبار (${PersianFormatters.formatWeight(availWt)} گرم) است.")
                                            }
                                            plannedWeightByInvId[invItem.id] = nextPlannedWt
                                        }
                                    }
                                }
                            }
                        }

            // ثبت یا یافتن شناسه یکتای مشتری (customerId) پیش از ذخیره فاکتور تا با ویرایش موبایل ارتباط قطع نشود
            val cleanPhone = PersianFormatters.normalizeToEnglishDigits(customerPhone.trim())
            val cleanName = customerName.trim()
            var resolvedCustomerId = selectedGoldCredits.firstOrNull { it.customerId > 0L }?.customerId
                ?: usedTomanCredits.firstOrNull { it.customerId > 0L }?.customerId
                ?: appliedCredit?.customerId?.takeIf { it > 0L }
                ?: 0L
            val isSellInvoice = state.invoiceMode != InvoiceMode.BUY
            if (cleanPhone.isNotBlank() && cleanPhone.any { it.isDigit() }) {
                val existing = com.example.data.db.DatabaseTargetedQueries.findCustomerByNormalizedPhone(
                    customerDao = customerDao,
                    normalizedPhone = cleanPhone
                )
                if (existing != null) {
                    val updatedBankAccountsJson = if (customerBankAccount != null) {
                        val currentAccounts = com.example.data.model.CustomerBankAccount.parseList(existing.bankAccountsJson).toMutableList()
                        val existingIdx = currentAccounts.indexOfFirst {
                            (it.id.isNotBlank() && it.id == customerBankAccount.id) ||
                            (it.cardNumber.isNotBlank() && it.cardNumber == customerBankAccount.cardNumber) ||
                            (it.accountNumber.isNotBlank() && it.accountNumber == customerBankAccount.accountNumber) ||
                            (it.shabaNumber.isNotBlank() && it.shabaNumber == customerBankAccount.shabaNumber)
                        }
                        if (existingIdx >= 0) {
                            currentAccounts[existingIdx] = customerBankAccount
                        } else {
                            currentAccounts.add(customerBankAccount)
                        }
                        com.example.data.model.CustomerBankAccount.toJsonArray(currentAccounts)
                    } else {
                        existing.bankAccountsJson
                    }

                    customerDao.updateCustomer(
                        existing.copy(
                            name = if (cleanName.isNotBlank()) cleanName else existing.name,
                            phone = cleanPhone,
                            totalPurchasesCount = if (isSellInvoice) existing.totalPurchasesCount + 1 else existing.totalPurchasesCount,
                            totalPurchasesAmount = if (isSellInvoice) existing.totalPurchasesAmount + finalPrice else existing.totalPurchasesAmount,
                            bankAccountsJson = updatedBankAccountsJson
                        )
                    )
                    resolvedCustomerId = existing.id
                } else {
                    val initialBankAccountsJson = if (customerBankAccount != null) {
                        com.example.data.model.CustomerBankAccount.toJsonArray(listOf(customerBankAccount))
                    } else {
                        ""
                    }

                    resolvedCustomerId = customerDao.insertCustomer(
                        com.example.data.db.CustomerEntity(
                            name = cleanName.ifBlank { if (state.invoiceMode == InvoiceMode.BUY) "فروشنده محترم" else "مشتری محترم" },
                            phone = cleanPhone,
                            totalPurchasesCount = if (isSellInvoice) 1 else 0,
                            totalPurchasesAmount = if (isSellInvoice) finalPrice else 0L,
                            bankAccountsJson = initialBankAccountsJson
                        )
                    )
                }
            } else if (resolvedCustomerId == 0L && cleanName.isNotBlank()) {
                val matchedByName = customerDao.findCustomerByNameExact(cleanName)
                if (matchedByName != null) {
                    resolvedCustomerId = matchedByName.id
                }
            }

            val invoiceWithCustomer = invoice.copy(customerId = resolvedCustomerId)
            val id = salesInvoiceDao.insertInvoice(invoiceWithCustomer)
            val savedInvoice = invoiceWithCustomer.copy(id = id)

            if (hasCreditApplied) {
                if (isMultiCreditFlow) {
                    // ۱. مصرف کامل اعتبارهای طلایی انتخاب‌شده
                    for (goldCredit in selectedGoldCredits) {
                        val freshGoldCredit = customerCreditDao.getCreditById(goldCredit.id)
                            ?: throw InvoiceValidationAbortException("⛔ اعتبار طلایی انتخاب‌شده در سیستم یافت نشد.")
                        if (freshGoldCredit.status != com.example.data.db.CustomerCreditEntity.STATUS_ACTIVE) {
                            throw InvoiceValidationAbortException("⛔ اعتبار طلایی انتخاب‌شده قبلاً مصرف یا لغو شده است.")
                        }
                        val crReval = goldCreditRevaluations[freshGoldCredit.id]
                            ?: com.example.data.util.CustomerCreditCalculator.evaluateActiveCreditValue(
                                credit = freshGoldCredit,
                                today18kPrice = todayGoldPriceUsedForCredit,
                                marketItems = state.marketItems
                            )
                        val auditLine = buildString {
                            append("تسویه در فاکتور $invoiceNumber ($shamsiDate): ارزش روز ${PersianFormatters.formatCurrency(crReval)} ت")
                            if (effectiveSurplusToFixed > 0L) {
                                append(" | مازاد تبدیل‌شده به اعتبار ثابت تومانی: ${PersianFormatters.formatCurrency(effectiveSurplusToFixed)} ت")
                            } else if (effectiveSurplusCashRefund > 0L) {
                                append(" | مازاد عودت‌داده‌شده: ${PersianFormatters.formatCurrency(effectiveSurplusCashRefund)} ت")
                            }
                        }
                        val updatedNotes = if (freshGoldCredit.notes.isBlank()) auditLine else "${freshGoldCredit.notes}\n$auditLine"
                        customerCreditDao.updateCredit(
                            freshGoldCredit.copy(
                                status = com.example.data.db.CustomerCreditEntity.STATUS_CONSUMED,
                                consumedInvoiceId = id,
                                consumedInvoiceNumber = invoiceNumber,
                                consumedTimestamp = savedInvoice.timestamp,
                                consumedDateShamsi = shamsiDate,
                                todayGoldPrice18kUsed = todayGoldPriceUsedForCredit,
                                revaluedCreditAmount = crReval,
                                newInvoiceFinalPrice = finalPrice,
                                settlementDirection = creditSettlementDirection,
                                netDifferenceAmount = creditNetDifference,
                                refundToCustomerMethod = when {
                                    effectiveSurplusCashRefund > 0L -> creditSurplusRefundMethod
                                    effectiveSurplusToFixed > 0L -> "FIXED_TOMAN_CREDIT"
                                    else -> ""
                                },
                                refundToCustomerInfo = if (effectiveSurplusCashRefund > 0L) creditSurplusRefundInfo.trim() else "",
                                notes = updatedNotes
                            )
                        )
                    }

                    // ۲. کسر دقیق و مرحله‌به‌مرحله (FIFO) از اعتبارهای ثابت تومانی بدون ایجاد ردیف تکراری
                    if (actualTomanDeducted > 0L && usedTomanCredits.isNotEmpty()) {
                        var remainToDeduct = actualTomanDeducted
                        val fifoCredits = usedTomanCredits.sortedWith(compareBy<com.example.data.db.CustomerCreditEntity> { it.createdAt }.thenBy { it.id })
                        for (tomanCr in fifoCredits) {
                            if (remainToDeduct <= 0L) break
                            val freshCr = customerCreditDao.getCreditById(tomanCr.id) ?: tomanCr
                            if (freshCr.status != com.example.data.db.CustomerCreditEntity.STATUS_ACTIVE) continue
                            val avail = (freshCr.originalAmount - freshCr.usedAmount).coerceAtLeast(0L)
                            if (avail <= 0L) continue

                            val deductHere = minOf(avail, remainToDeduct)
                            val newUsed = (freshCr.usedAmount + deductHere).coerceAtMost(freshCr.originalAmount)
                            val newRemaining = (freshCr.originalAmount - newUsed).coerceAtLeast(0L)
                            val usageNote = "فاکتور $invoiceNumber ($shamsiDate): کسر ${PersianFormatters.formatCurrency(deductHere)} ت | مانده: ${PersianFormatters.formatCurrency(newRemaining)} ت"
                            val updatedNotes = if (freshCr.notes.isBlank()) usageNote else "${freshCr.notes}\n$usageNote"

                            if (newRemaining == 0L) {
                                customerCreditDao.updateCredit(
                                    freshCr.copy(
                                        usedAmount = freshCr.originalAmount,
                                        status = com.example.data.db.CustomerCreditEntity.STATUS_CONSUMED,
                                        consumedInvoiceId = id,
                                        consumedInvoiceNumber = invoiceNumber,
                                        consumedTimestamp = savedInvoice.timestamp,
                                        consumedDateShamsi = shamsiDate,
                                        todayGoldPrice18kUsed = 0L,
                                        revaluedCreditAmount = freshCr.originalAmount,
                                        newInvoiceFinalPrice = finalPrice,
                                        settlementDirection = if (finalPrice > actualTomanDeducted) com.example.data.db.CustomerCreditEntity.DIRECTION_CUSTOMER_PAYS else com.example.data.db.CustomerCreditEntity.DIRECTION_EXACT_ZERO,
                                        netDifferenceAmount = kotlin.math.abs(finalPrice - effectiveAppliedCredit),
                                        notes = updatedNotes
                                    )
                                )
                            } else {
                                customerCreditDao.updateCredit(
                                    freshCr.copy(
                                        usedAmount = newUsed,
                                        notes = updatedNotes
                                    )
                                )
                            }
                            remainToDeduct -= deductHere
                        }
                        if (remainToDeduct > 0L) {
                            throw InvoiceValidationAbortException("⛔ مانده اعتبار ثابت تومانی کافی نیست یا در عملیات دیگری مصرف شده است.")
                        }
                    }

                    // ۳. در صورت مازاد اعتبار طلایی و انتخاب ثبت در اعتبار تومانی، ثبت دقیقاً یک اعتبار تومانی جدید برای مابه‌التفاوت
                    if (effectiveSurplusToFixed > 0L) {
                        val cleanSurplus = effectiveSurplusToFixed
                        val refCustId = resolvedCustomerId.takeIf { it > 0L }
                            ?: selectedGoldCredits.firstOrNull { it.customerId > 0L }?.customerId
                            ?: 0L
                        val surplusNote = "مازاد اعتبار طلایی در فاکتور $invoiceNumber (ارزش کل اعتبار طلایی: ${PersianFormatters.formatCurrency(effectiveGoldTotalValue)} ت | مبلغ فاکتور: ${PersianFormatters.formatCurrency(finalPrice)} ت)"
                        customerCreditDao.insertCredit(
                            com.example.data.db.CustomerCreditEntity(
                                customerId = refCustId,
                                customerName = savedInvoice.customerName,
                                customerPhone = savedInvoice.customerPhone,
                                sourceInvoiceId = id,
                                sourceInvoiceNumber = invoiceNumber,
                                sourceDateShamsi = shamsiDate,
                                sourceTimestamp = savedInvoice.timestamp,
                                returnedItemsJson = "",
                                originalAmount = cleanSurplus,
                                usedAmount = 0L,
                                originalNetWeight = 0.0,
                                originalPricePerGram = 0L,
                                notes = surplusNote,
                                status = com.example.data.db.CustomerCreditEntity.STATUS_ACTIVE,
                                creditKind = com.example.data.db.CustomerCreditEntity.KIND_FIXED_TOMAN,
                                originType = com.example.data.db.CustomerCreditEntity.ORIGIN_GOLD_SURPLUS,
                                manualPaymentMethod = "",
                                createdAt = savedInvoice.timestamp + 1L
                            )
                        )
                    }
                } else if (appliedCredit != null) {
                    val freshSingle = customerCreditDao.getCreditById(appliedCredit.id)
                        ?: throw InvoiceValidationAbortException("⛔ اعتبار خرید انتخاب‌شده یافت نشد.")
                    if (freshSingle.status != com.example.data.db.CustomerCreditEntity.STATUS_ACTIVE) {
                        throw InvoiceValidationAbortException("⛔ اعتبار خرید انتخاب‌شده قبلاً مصرف یا لغو شده است.")
                    }
                    customerCreditDao.markCreditConsumed(
                        creditId = appliedCredit.id,
                        consumedInvoiceId = id,
                        consumedInvoiceNumber = invoiceNumber,
                        consumedTimestamp = savedInvoice.timestamp,
                        consumedDateShamsi = shamsiDate,
                        todayGoldPrice18kUsed = todayGoldPriceUsedForCredit,
                        revaluedCreditAmount = effectiveAppliedCredit,
                        newInvoiceFinalPrice = finalPrice,
                        settlementDirection = creditSettlementDirection,
                        netDifferenceAmount = creditNetDifference,
                        refundToCustomerMethod = creditSurplusRefundMethod,
                        refundToCustomerInfo = creditSurplusRefundInfo.trim()
                    )
                }
            }

            // کسر قطعی و همه‌جانبه اقلام از انبار طلا (فقط برای اقلام دارای بارکد؛ اقلام بدون بارکد در انبار جستجو نمی‌شوند)
            if (itemsToDeduct.isNotEmpty() && state.invoiceMode != InvoiceMode.BUY) {
                val nowTime = System.currentTimeMillis()
                for (item in itemsToDeduct) {
                    val itemSerials = item.resolvedSerialList()
                    val primaryBarcode = item.barcode.trim().ifBlank { itemSerials.firstOrNull().orEmpty() }
                    if (primaryBarcode.isBlank()) {
                        continue
                    }

                    // گروه‌بندی سریال‌های یک ردیف بر اساس شناسه قطعی پارت در انبار (توقف و Rollback در صورت ابهام بارکد)
                    val deductionChunks: List<Pair<com.example.data.db.GoldItemEntity?, List<String>>> = if (itemSerials.size > 1) {
                        val grouped = linkedMapOf<Long, Pair<com.example.data.db.GoldItemEntity, MutableList<String>>>()
                        val unresolvedSerials = mutableListOf<String>()
                        for (ser in itemSerials) {
                            when (val lookup = resolveInventoryItemByBarcodeOrSerialStrict(ser)) {
                                is com.example.data.db.InventoryLookupResult.Found -> {
                                    val entry = grouped.getOrPut(lookup.item.id) { lookup.item to mutableListOf() }
                                    entry.second.add(ser)
                                }
                                is com.example.data.db.InventoryLookupResult.Ambiguous -> {
                                    throw InvoiceValidationAbortException(
                                        formatAmbiguousBarcodeMessage(ser, lookup.matches.size)
                                    )
                                }
                                is com.example.data.db.InventoryLookupResult.NotFound -> {
                                    unresolvedSerials.add(ser)
                                }
                            }
                        }
                        buildList {
                            grouped.values.forEach { (entity, list) -> add(entity to list.toList()) }
                            if (unresolvedSerials.isNotEmpty()) add(null to unresolvedSerials.toList())
                        }
                    } else {
                        val singleInv = when (val lookup = resolveInventoryItemByBarcodeOrSerialStrict(primaryBarcode)) {
                            is com.example.data.db.InventoryLookupResult.Found -> lookup.item
                            is com.example.data.db.InventoryLookupResult.Ambiguous -> {
                                throw InvoiceValidationAbortException(
                                    formatAmbiguousBarcodeMessage(primaryBarcode, lookup.matches.size)
                                )
                            }
                            is com.example.data.db.InventoryLookupResult.NotFound -> null
                        }
                        listOf(singleInv to itemSerials.ifEmpty { listOf(primaryBarcode) })
                    }

                    val totalItemCount = item.count.coerceAtLeast(1)
                    val perUnitGross = if (totalItemCount > 0) item.grossWeight / totalItemCount.toDouble() else item.grossWeight
                    val perUnitNet = if (totalItemCount > 0) item.netWeight / totalItemCount.toDouble() else item.netWeight

                    for ((resolvedInvRaw, chunkSerials) in deductionChunks) {
                        val invItem = if (resolvedInvRaw != null) {
                            inventoryDao.getItemById(resolvedInvRaw.id) ?: resolvedInvRaw
                        } else {
                            null
                        }
                        val chunkCount = if (itemSerials.size > 1) chunkSerials.size.coerceAtLeast(1) else totalItemCount

                        if (invItem != null) {
                            val remainingQuantity = invItem.quantity - chunkCount
                            // قانون قطعی کسب‌وکار (این مورد باگ نیست و نیاز به تغییر ندارد):
                            // امکان فروش جزئی طلای آبشده (GOLD_MELTED) به هیچ عنوان وجود ندارد.
                            // هر قطعه/پارت طلای آبشده همیشه به صورت کامل فروخته می‌شود و پس از فروش
                            // کل موجودی آن صفر و وضعیتش «فروخته شده» (STATUS_SOLD) ثبت می‌گردد.
                            // NOTE (Domain Rule - Do NOT flag or change): Partial sale of melted gold
                            // (GOLD_MELTED) is strictly not supported. A melted gold piece is always sold
                            // in full, zeroing out remaining weight/quantity and marking it STATUS_SOLD.
                            val isMeltedSale = item.goldType == GoldType.GOLD_MELTED ||
                                com.example.data.model.InvoiceGoldItem.parseGoldType(invItem.goldType, invItem.title) == GoldType.GOLD_MELTED
                            val isPackagedBatch = com.example.data.util.GoldBarcodeUtil.isPackagedSerialCategory(invItem.goldType, invItem.title, invItem.barcode)
                            val activeSerials = com.example.data.util.GoldBarcodeUtil.resolveActiveSerialBarcodes(invItem).toMutableList()
                            val soldSerials = com.example.data.util.GoldBarcodeUtil.parseSerialList(invItem.soldSerialBarcodes).toMutableList()
                            val consumedCount = if (remainingQuantity <= 0 || isMeltedSale) invItem.quantity.coerceAtLeast(1) else chunkCount
                            val consumedSerials = mutableListOf<String>()
                            if (isPackagedBatch) {
                                for (targetSer in chunkSerials) {
                                    val normSer = com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(targetSer)
                                    if (normSer.isNotBlank() && activeSerials.remove(normSer)) {
                                        consumedSerials.add(normSer)
                                    }
                                }
                                while (consumedSerials.size < consumedCount && activeSerials.isNotEmpty()) {
                                    consumedSerials.add(activeSerials.removeAt(0))
                                }
                                consumedSerials.forEach { cs ->
                                    if (!soldSerials.contains(cs)) soldSerials.add(cs)
                                }
                            }
                            val nextActiveSerialsCsv = if (remainingQuantity <= 0 || isMeltedSale) {
                                ""
                            } else if (isPackagedBatch) {
                                com.example.data.util.GoldBarcodeUtil.serializeSerialList(activeSerials)
                            } else {
                                invItem.serialBarcodes
                            }
                            val nextSoldSerialsCsv = if (isPackagedBatch) {
                                com.example.data.util.GoldBarcodeUtil.serializeSerialList(soldSerials)
                            } else {
                                invItem.soldSerialBarcodes
                            }

                            val invFamilyId = if (invItem.parentId > 0L) invItem.parentId else invItem.id
                            val invEffectiveWeightBefore = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(invItem)
                            val consumedSerialsCsv = if (consumedSerials.isNotEmpty()) {
                                com.example.data.util.GoldBarcodeUtil.serializeSerialList(consumedSerials)
                            } else ""

                            if (remainingQuantity <= 0 || isMeltedSale) {
                                val fullSaleCost = com.example.data.util.InventoryCostBasisUtil.allocateCostForSale(
                                    item = invItem,
                                    soldQuantity = invItem.quantity,
                                    soldNetWeight = invItem.netWeight,
                                    isFullSale = true
                                )
                                val updatedRows = inventoryDao.updateItemReturningCount(
                                    invItem.copy(
                                        quantity = 0,
                                        weight = 0.0,
                                        netWeight = 0.0,
                                        stoneWeight = 0.0,
                                        status = com.example.data.db.GoldItemEntity.STATUS_SOLD,
                                        soldInvoiceNumber = savedInvoice.invoiceNumber,
                                        soldTimestamp = nowTime,
                                        serialBarcodes = nextActiveSerialsCsv,
                                        soldSerialBarcodes = nextSoldSerialsCsv,
                                        remainingCostBasis = 0L
                                    )
                                )
                                if (updatedRows != 1) {
                                    throw InvoiceValidationAbortException(
                                        "⛔ عدم تطابق تعداد ردیف به‌روزرسانی‌شده در انبار برای «${invItem.title}»؛ تراکنش جهت حفظ صحت موجودی بازگردانی شد."
                                    )
                                }
                                inventoryPartEventDao.insertEvent(
                                    buildPartEvent(
                                        itemId = invItem.id,
                                        familyId = invFamilyId,
                                        barcode = invItem.barcode,
                                        itemTitle = invItem.title,
                                        goldType = invItem.goldType,
                                        eventType = com.example.data.db.InventoryPartEventEntity.EVENT_SOLD,
                                        timestamp = nowTime,
                                        fromLocation = invItem.location,
                                        toLocation = invItem.location,
                                        fromStatus = invItem.status,
                                        toStatus = com.example.data.db.GoldItemEntity.STATUS_SOLD,
                                        quantityBefore = invItem.quantity,
                                        quantityAfter = 0,
                                        weightBefore = invEffectiveWeightBefore,
                                        weightAfter = 0.0,
                                        carat = invItem.carat,
                                        assayNumber = invItem.assayNumber,
                                        invoiceNumber = savedInvoice.invoiceNumber,
                                        affectedSerials = consumedSerialsCsv,
                                        changeSummary = if (savedInvoice.customerName.isNotBlank()) "فروش کامل به ${savedInvoice.customerName}" else "فروش کامل",
                                        costBasisAllocated = fullSaleCost.allocatedCost,
                                        costBasisStatus = fullSaleCost.status
                                    )
                                )
                            } else {
                                val unitWeightInInv = if (invItem.quantity > 0) invItem.weight / invItem.quantity.toDouble() else 0.0
                                val unitNetInInv = if (invItem.quantity > 0) invItem.netWeight / invItem.quantity.toDouble() else 0.0
                                val chunkGrossTarget = if (itemSerials.size > 1) perUnitGross * chunkCount else item.grossWeight
                                val chunkNetTarget = if (itemSerials.size > 1) perUnitNet * chunkCount else item.netWeight
                                val chunkStoneTarget = if (itemSerials.size > 1) (item.stoneDeduction / totalItemCount.coerceAtLeast(1).toDouble()) * chunkCount else item.stoneDeduction
                                val isParsianSale = item.goldType == GoldType.COIN && !item.isStandardCoinItem()
                                val isLegacyIngotSingleWeight = item.goldType == GoldType.GOLD_INGOT && invItem.quantity > 1 &&
                                    com.example.ui.components.IngotWeightOption.ALL_OPTIONS.any { kotlin.math.abs(it.weightGrams - invItem.weight) < 0.001 } &&
                                    kotlin.math.abs(invItem.weight - resolveIngotUnitWeight(invItem)) < 0.001
                                val isLegacyParsianSingleWeight = isParsianSale && invItem.quantity > 1 &&
                                    com.example.ui.components.ParsianWeightOption.ALL_OPTIONS.any { kotlin.math.abs(it.weightGrams - invItem.weight) < 0.001 } &&
                                    kotlin.math.abs(invItem.weight - resolveParsianUnitWeight(invItem)) < 0.001
                                val isLegacySingleWeight = isLegacyIngotSingleWeight || isLegacyParsianSingleWeight

                                val deductGross = when {
                                    item.isStandardCoinItem() -> (unitWeightInInv * chunkCount).coerceAtLeast(0.0)
                                    item.goldType == GoldType.GOLD_INGOT -> {
                                        val resolvedUnit = resolveIngotUnitWeight(invItem)
                                        if (isLegacySingleWeight) 0.0
                                        else if (chunkGrossTarget > 0.0) chunkGrossTarget
                                        else resolvedUnit * chunkCount
                                    }
                                    isParsianSale -> {
                                        val resolvedUnit = resolveParsianUnitWeight(invItem)
                                        if (isLegacySingleWeight) 0.0
                                        else if (chunkGrossTarget > 0.0) chunkGrossTarget
                                        else resolvedUnit * chunkCount
                                    }
                                    else -> chunkGrossTarget
                                }
                                val deductNet = when {
                                    item.isStandardCoinItem() -> (unitNetInInv * chunkCount).coerceAtLeast(0.0)
                                    item.goldType == GoldType.GOLD_INGOT -> {
                                        if (isLegacySingleWeight) 0.0
                                        else if (chunkNetTarget > 0.0) chunkNetTarget
                                        else deductGross
                                    }
                                    isParsianSale -> {
                                        if (isLegacySingleWeight) 0.0
                                        else if (chunkNetTarget > 0.0) chunkNetTarget
                                        else deductGross
                                    }
                                    else -> chunkNetTarget
                                }
                                val deductStone = if (item.isStandardCoinItem() || isLegacySingleWeight) {
                                    0.0
                                } else {
                                    chunkStoneTarget.coerceAtLeast(0.0)
                                }
                                val remainingGrossWeight = (invItem.weight - deductGross).coerceAtLeast(0.0)
                                val remainingStoneWeight = (invItem.stoneWeight - deductStone)
                                    .coerceAtLeast(0.0)
                                    .coerceAtMost(remainingGrossWeight)
                                val remainingNetWeight = if (item.isStandardCoinItem()) {
                                    0.0
                                } else {
                                    val rawRemNet = (invItem.netWeight - deductNet).coerceAtLeast(0.0)
                                    if (deductStone > 0.0) {
                                        minOf(rawRemNet, (remainingGrossWeight - remainingStoneWeight).coerceAtLeast(0.0))
                                    } else {
                                        rawRemNet.coerceAtMost(remainingGrossWeight)
                                    }
                                }
                                val isWeightExhaustedNonCoin = !item.isStandardCoinItem() &&
                                    !isLegacySingleWeight &&
                                    (remainingGrossWeight <= 0.001 || remainingNetWeight <= 0.001)

                                if (isWeightExhaustedNonCoin) {
                                    val exhaustedSaleCost = com.example.data.util.InventoryCostBasisUtil.allocateCostForSale(
                                        item = invItem,
                                        soldQuantity = invItem.quantity,
                                        soldNetWeight = invItem.netWeight,
                                        isFullSale = true
                                    )
                                    val finalizedSoldSerials = if (isPackagedBatch) {
                                        com.example.data.util.GoldBarcodeUtil.serializeSerialList(soldSerials + activeSerials)
                                    } else {
                                        nextSoldSerialsCsv
                                    }
                                    val updatedRows = inventoryDao.updateItemReturningCount(
                                        invItem.copy(
                                            quantity = 0,
                                            weight = 0.0,
                                            netWeight = 0.0,
                                            stoneWeight = 0.0,
                                            status = com.example.data.db.GoldItemEntity.STATUS_SOLD,
                                            soldInvoiceNumber = savedInvoice.invoiceNumber,
                                            soldTimestamp = nowTime,
                                            serialBarcodes = "",
                                            soldSerialBarcodes = finalizedSoldSerials,
                                            remainingCostBasis = 0L
                                        )
                                    )
                                    if (updatedRows != 1) {
                                        throw InvoiceValidationAbortException(
                                            "⛔ عدم تطابق تعداد ردیف به‌روزرسانی‌شده در انبار برای «${invItem.title}»؛ تراکنش جهت حفظ صحت موجودی بازگردانی شد."
                                        )
                                    }
                                    val allExhaustedSerials = if (isPackagedBatch) {
                                        com.example.data.util.GoldBarcodeUtil.serializeSerialList(consumedSerials + activeSerials)
                                    } else consumedSerialsCsv
                                    inventoryPartEventDao.insertEvent(
                                        buildPartEvent(
                                            itemId = invItem.id,
                                            familyId = invFamilyId,
                                            barcode = invItem.barcode,
                                            itemTitle = invItem.title,
                                            goldType = invItem.goldType,
                                            eventType = com.example.data.db.InventoryPartEventEntity.EVENT_SOLD,
                                            timestamp = nowTime,
                                            fromLocation = invItem.location,
                                            toLocation = invItem.location,
                                            fromStatus = invItem.status,
                                            toStatus = com.example.data.db.GoldItemEntity.STATUS_SOLD,
                                            quantityBefore = invItem.quantity,
                                            quantityAfter = 0,
                                            weightBefore = invEffectiveWeightBefore,
                                            weightAfter = 0.0,
                                            carat = invItem.carat,
                                            assayNumber = invItem.assayNumber,
                                            invoiceNumber = savedInvoice.invoiceNumber,
                                            affectedSerials = allExhaustedSerials,
                                            changeSummary = if (savedInvoice.customerName.isNotBlank()) "اتمام وزن و فروش کامل به ${savedInvoice.customerName}" else "اتمام وزن و فروش کامل",
                                            costBasisAllocated = exhaustedSaleCost.allocatedCost,
                                            costBasisStatus = exhaustedSaleCost.status
                                        )
                                    )
                                } else {
                                    val partialSaleCost = com.example.data.util.InventoryCostBasisUtil.allocateCostForSale(
                                        item = invItem,
                                        soldQuantity = chunkCount,
                                        soldNetWeight = deductNet,
                                        isFullSale = false
                                    )
                                    val updatedRows = inventoryDao.updateItemReturningCount(
                                        invItem.copy(
                                            quantity = remainingQuantity,
                                            weight = remainingGrossWeight,
                                            stoneWeight = remainingStoneWeight,
                                            netWeight = remainingNetWeight,
                                            status = com.example.data.db.GoldItemEntity.STATUS_AVAILABLE,
                                            serialBarcodes = nextActiveSerialsCsv,
                                            soldSerialBarcodes = nextSoldSerialsCsv,
                                            remainingCostBasis = partialSaleCost.remainingCost
                                        )
                                    )
                                    if (updatedRows != 1) {
                                        throw InvoiceValidationAbortException(
                                            "⛔ عدم تطابق تعداد ردیف به‌روزرسانی‌شده در انبار برای «${invItem.title}»؛ تراکنش جهت حفظ صحت موجودی بازگردانی شد."
                                        )
                                    }
                                    val remEffectiveWeight = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(
                                        invItem.copy(
                                            weight = remainingGrossWeight,
                                            netWeight = remainingNetWeight
                                        )
                                    )
                                    inventoryPartEventDao.insertEvent(
                                        buildPartEvent(
                                            itemId = invItem.id,
                                            familyId = invFamilyId,
                                            barcode = invItem.barcode,
                                            itemTitle = invItem.title,
                                            goldType = invItem.goldType,
                                            eventType = com.example.data.db.InventoryPartEventEntity.EVENT_PARTIAL_SOLD,
                                            timestamp = nowTime,
                                            fromLocation = invItem.location,
                                            toLocation = invItem.location,
                                            fromStatus = invItem.status,
                                            toStatus = com.example.data.db.GoldItemEntity.STATUS_AVAILABLE,
                                            quantityBefore = invItem.quantity,
                                            quantityAfter = remainingQuantity,
                                            weightBefore = invEffectiveWeightBefore,
                                            weightAfter = remEffectiveWeight,
                                            carat = invItem.carat,
                                            assayNumber = invItem.assayNumber,
                                            invoiceNumber = savedInvoice.invoiceNumber,
                                            affectedSerials = consumedSerialsCsv,
                                            changeSummary = buildString {
                                                append("فروش جزئی ${PersianFormatters.toPersianDigits(chunkCount.toString())} عدد")
                                                if (savedInvoice.customerName.isNotBlank()) append(" به ${savedInvoice.customerName}")
                                            },
                                            costBasisAllocated = partialSaleCost.allocatedCost,
                                            costBasisStatus = partialSaleCost.status
                                        )
                                    )
                                }
                            }
                        } else {
                            // هرگز از markItemAsSold بر اساس بارکد استفاده نمی‌کنیم تا بارکدهای متداخل قدیمی (COLLATE NOCASE)
                            // به‌صورت دسته‌جمعی تغییر نکنند؛ در صورت تطابق قطعی و یکتا صرفاً بر اساس id به‌روزرسانی می‌شود.
                            chunkSerials.forEach { fallbackCode ->
                                if (fallbackCode.isNotBlank()) {
                                    when (val strictFallback = resolveInventoryItemByBarcodeOrSerialStrict(fallbackCode)) {
                                        is com.example.data.db.InventoryLookupResult.Found -> {
                                            val updatedRows = inventoryDao.markItemAsSoldById(
                                                id = strictFallback.item.id,
                                                invoiceNumber = savedInvoice.invoiceNumber,
                                                timestamp = nowTime
                                            )
                                            if (updatedRows != 1) {
                                                throw InvoiceValidationAbortException(
                                                    "⛔ خطا در به‌روزرسانی تک‌ردیفه کالای «${strictFallback.item.title}»؛ تراکنش بازگردانی شد."
                                                )
                                            }
                                            val fbItem = strictFallback.item
                                            val fbSaleCost = com.example.data.util.InventoryCostBasisUtil.allocateCostForSale(
                                                item = fbItem,
                                                soldQuantity = fbItem.quantity,
                                                soldNetWeight = fbItem.netWeight,
                                                isFullSale = true
                                            )
                                            val fbFamilyId = if (fbItem.parentId > 0L) fbItem.parentId else fbItem.id
                                            inventoryPartEventDao.insertEvent(
                                                buildPartEvent(
                                                    itemId = fbItem.id,
                                                    familyId = fbFamilyId,
                                                    barcode = fbItem.barcode,
                                                    itemTitle = fbItem.title,
                                                    goldType = fbItem.goldType,
                                                    eventType = com.example.data.db.InventoryPartEventEntity.EVENT_SOLD,
                                                    timestamp = nowTime,
                                                    fromLocation = fbItem.location,
                                                    toLocation = fbItem.location,
                                                    fromStatus = fbItem.status,
                                                    toStatus = com.example.data.db.GoldItemEntity.STATUS_SOLD,
                                                    quantityBefore = fbItem.quantity,
                                                    quantityAfter = 0,
                                                    weightBefore = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(fbItem),
                                                    weightAfter = 0.0,
                                                    carat = fbItem.carat,
                                                    assayNumber = fbItem.assayNumber,
                                                    invoiceNumber = savedInvoice.invoiceNumber,
                                                    affectedSerials = if (fbItem.serialBarcodes.isNotBlank() || fbItem.soldSerialBarcodes.isNotBlank()) fallbackCode else "",
                                                    changeSummary = if (savedInvoice.customerName.isNotBlank()) "فروش به ${savedInvoice.customerName}" else "فروش کالا",
                                                    costBasisAllocated = fbSaleCost.allocatedCost,
                                                    costBasisStatus = fbSaleCost.status
                                                )
                                            )
                                        }
                                        is com.example.data.db.InventoryLookupResult.Ambiguous -> {
                                            throw InvoiceValidationAbortException(
                                                formatAmbiguousBarcodeMessage(fallbackCode, strictFallback.matches.size)
                                            )
                                        }
                                        is com.example.data.db.InventoryLookupResult.NotFound -> Unit
                                    }
                                }
                            }
                        }
                    }
                }
            }
                        savedInvoice
                    }
                }

                _uiState.update {
                    it.copy(
                        invoiceGoldItems = emptyList(),
                        scannedBarcode = null,
                        currentItemImageUri = null,
                        suppressAutoCreditForPartialReturn = false
                    )
                }

                // اگر اقساطی با سررسید است و آلارم فعال است، پس از قطعی شدن تراکنش زمان‌بندی شود
                if (!actualIsSettled && dueDateShamsi.isNotBlank() && hasDueReminder) {
                    com.example.data.alert.InvoiceReminderNotificationHelper.scheduleDueAlarms(
                        getApplication(),
                        savedInvoice
                    )
                }

                val titleMsg = if (state.invoiceMode == InvoiceMode.BUY) "فاکتور خرید" else "فاکتور فروش"
                _toastEvents.emit("$titleMsg شماره ${savedInvoice.invoiceNumber} با موفقیت ثبت شد")
                withContext(Dispatchers.Main) {
                    onComplete?.invoke(savedInvoice)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvoiceValidationAbortException) {
                _toastEvents.emit(e.userMessage)
                withContext(Dispatchers.Main) {
                    onError?.invoke(e.userMessage)
                }
            } catch (e: IllegalArgumentException) {
                val errMsg = "⛔ ${e.message ?: "مقادیر مالی فاکتور نامعتبر است."}"
                Log.w("GoldCalculatorViewModel", "Invoice transaction aborted by validation: ${e::class.java.simpleName}")
                _toastEvents.emit(errMsg)
                withContext(Dispatchers.Main) {
                    onError?.invoke(errMsg)
                }
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "Failed issuing invoice transaction: ${e::class.java.simpleName}")
                val errMsg = "خطا در ثبت قطعی فاکتور؛ هیچ تغییری در دیتابیس و انبار ذخیره نشد."
                _toastEvents.emit(errMsg)
                withContext(Dispatchers.Main) {
                    onError?.invoke(errMsg)
                }
            } finally {
                isIssuingInvoiceInFlight.set(false)
            }
        }

        return invoice
    }

    fun setInvoiceMode(mode: InvoiceMode, clearInvoice: Boolean = false) {
        if (_uiState.value.invoiceMode != mode || clearInvoice) {
            invalidateExternalBarcodeContext()
        }
        _uiState.update { current ->
            val updatedItems = if (clearInvoice) emptyList() else current.invoiceGoldItems
            val isBuying = mode == InvoiceMode.BUY
            val isModeSwitching = current.invoiceMode != mode
            val shouldClearBarcode = isModeSwitching || clearInvoice
            val unitIngotW = PersianFormatters.parseAmount(current.ingotUnitWeightInput).let { if (it > 0.0) it else 1.0 }
            val unitParsianW = PersianFormatters.parseAmount(current.parsianUnitWeightInput).let { if (it > 0.0) it else 1.0 }
            val defaultTypeTitle = when (current.goldType) {
                GoldType.COIN -> current.selectedCoinType.title
                GoldType.GOLD_INGOT -> buildIngotTitleWithWeight("شمش طلا", unitIngotW)
                else -> current.goldType.title
            }
            val updatedWeight = if (isModeSwitching) {
                when (current.goldType) {
                    GoldType.GOLD_18K,
                    GoldType.GOLD_24K,
                    GoldType.GOLD_NO_WAGE,
                    GoldType.GOLD_MELTED -> ""
                    GoldType.GOLD_INGOT -> formatCleanDecimal(unitIngotW)
                    GoldType.COIN -> if (current.selectedCoinType == CoinType.PARSIAN) formatCleanDecimal(unitParsianW) else "1"
                }
            } else {
                current.weightInput
            }
            current.copy(
                invoiceMode = mode,
                invoiceGoldItems = updatedItems,
                taxPercentInput = if (isBuying) "0" else current.taxPercentInput,
                discountAmountInput = if (isBuying) "" else current.discountAmountInput,
                scannedBarcode = if (shouldClearBarcode) null else current.scannedBarcode,
                currentItemImageUri = if (shouldClearBarcode) null else current.currentItemImageUri,
                outOfStockAlertMessage = if (shouldClearBarcode) null else current.outOfStockAlertMessage,
                invoiceItemTitleInput = if (isModeSwitching) defaultTypeTitle else current.invoiceItemTitleInput,
                weightInput = updatedWeight,
                quantityInput = if (isModeSwitching) "1" else current.quantityInput,
                assayNumberInput = if (shouldClearBarcode) "" else current.assayNumberInput
            )
        }
        calculateNow()
    }

    private suspend fun saveCustomerBankAccountInTx(
        customerPhone: String,
        customerName: String,
        account: com.example.data.model.CustomerBankAccount,
        customerId: Long = 0L
    ) {
        val trimmedPhone = PersianFormatters.normalizeToEnglishDigits(customerPhone.trim())
        val trimmedName = customerName.trim()
        val customerById = if (customerId > 0L) customerDao.getCustomerById(customerId) else null
        val customer = customerById ?: run {
            if (trimmedPhone.isBlank() || trimmedPhone.none { it.isDigit() }) {
                return
            }
            com.example.data.db.DatabaseTargetedQueries.findCustomerByNormalizedPhone(
                customerDao = customerDao,
                normalizedPhone = trimmedPhone
            )
        }

        if (customer != null) {
            val currentAccounts = com.example.data.model.CustomerBankAccount.parseList(customer.bankAccountsJson).toMutableList()
            val existingIdx = currentAccounts.indexOfFirst {
                (it.id.isNotBlank() && it.id == account.id) ||
                (it.cardNumber.isNotBlank() && it.cardNumber == account.cardNumber) ||
                (it.accountNumber.isNotBlank() && it.accountNumber == account.accountNumber) ||
                (it.shabaNumber.isNotBlank() && it.shabaNumber == account.shabaNumber)
            }
            if (existingIdx >= 0) {
                currentAccounts[existingIdx] = account
            } else {
                currentAccounts.add(account)
            }
            customerDao.updateCustomer(customer.copy(bankAccountsJson = com.example.data.model.CustomerBankAccount.toJsonArray(currentAccounts)))
        } else {
            val newCustomer = com.example.data.db.CustomerEntity(
                name = trimmedName.ifBlank { "مشتری محترم" },
                phone = trimmedPhone,
                bankAccountsJson = com.example.data.model.CustomerBankAccount.toJsonArray(listOf(account))
            )
            customerDao.insertCustomer(newCustomer)
        }
    }

    fun saveCustomerBankAccount(
        customerPhone: String,
        customerName: String,
        account: com.example.data.model.CustomerBankAccount,
        customerId: Long = 0L
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                financialMutex.withLock {
                    db.withTransaction {
                        saveCustomerBankAccountInTx(
                            customerPhone = customerPhone,
                            customerName = customerName,
                            account = account,
                            customerId = customerId
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "Error saving customer bank account: ${e::class.java.simpleName}", e)
                _toastEvents.emit("خطا در ذخیره حساب بانکی مشتری.")
            }
        }
    }

    fun markSalesInvoiceAsSettled(
        invoice: com.example.data.db.SalesInvoiceEntity,
        paymentMethod: String = "POS",
        bankAccountInfo: String = "",
        settlementDetailNote: String = ""
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val todayShamsi = PersianFormatters.getCurrentShamsiDate()
                val nowTs = System.currentTimeMillis()
                val (liveInvoice, res) = financialMutex.withLock {
                    db.withTransaction {
                        val current = salesInvoiceDao.getInvoiceById(invoice.id) ?: invoice
                        val outcome = InvoicePaymentLogic.applyFullSettlement(
                            invoice = current,
                            paymentMethod = paymentMethod,
                            bankAccountInfo = bankAccountInfo,
                            settlementDetailNote = settlementDetailNote,
                            todayShamsi = todayShamsi,
                            nowTs = nowTs
                        )
                        if (outcome is InvoiceMutationOutcome.Success) {
                            salesInvoiceDao.updateInvoice(outcome.updatedInvoice)
                        }
                        current to outcome
                    }
                }
                when (res) {
                    is InvoiceMutationOutcome.Rejected -> {
                        if (liveInvoice.isSettled) {
                            com.example.data.alert.InvoiceReminderNotificationHelper.cancelDueAlarms(getApplication(), liveInvoice.id)
                        }
                        _toastEvents.emit(res.message)
                    }
                    is InvoiceMutationOutcome.Success -> {
                        com.example.data.alert.InvoiceReminderNotificationHelper.cancelDueAlarms(getApplication(), res.updatedInvoice.id)
                        _toastEvents.emit("فاکتور شماره ${res.updatedInvoice.invoiceNumber} با موفقیت تسویه کامل شد")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "Error settling invoice id=${invoice.id}: ${e::class.java.simpleName}", e)
                _toastEvents.emit("خطا در تسویه کامل فاکتور؛ تغییری ذخیره نشد.")
            }
        }
    }

    /**
     * ثبت و تسویه مجزای یک قسط از فاکتور اقساطی
     */
    fun payInvoiceInstallment(
        invoice: com.example.data.db.SalesInvoiceEntity,
        installmentId: String,
        paymentMethod: String = "POS",
        bankAccountInfo: String = ""
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val todayShamsi = PersianFormatters.getCurrentShamsiDate()
                val nowTs = System.currentTimeMillis()
                val (liveInvoice, res) = financialMutex.withLock {
                    db.withTransaction {
                        val current = salesInvoiceDao.getInvoiceById(invoice.id) ?: invoice
                        val outcome = InvoicePaymentLogic.applySingleInstallmentPayment(
                            invoice = current,
                            installmentId = installmentId,
                            paymentMethod = paymentMethod,
                            bankAccountInfo = bankAccountInfo,
                            todayShamsi = todayShamsi,
                            nowTs = nowTs
                        )
                        if (outcome is InvoiceMutationOutcome.Success) {
                            salesInvoiceDao.updateInvoice(outcome.updatedInvoice)
                        }
                        current to outcome
                    }
                }
                when (res) {
                    is InvoiceMutationOutcome.Rejected -> {
                        if (liveInvoice.isSettled) {
                            com.example.data.alert.InvoiceReminderNotificationHelper.cancelDueAlarms(getApplication(), liveInvoice.id)
                        }
                        _toastEvents.emit(res.message)
                    }
                    is InvoiceMutationOutcome.Success -> {
                        val updatedInvoice = res.updatedInvoice
                        val instNumStr = PersianFormatters.toPersianDigits((res.paidInstallmentNumber ?: 0).toString())
                        if (res.settledNow) {
                            com.example.data.alert.InvoiceReminderNotificationHelper.cancelDueAlarms(getApplication(), updatedInvoice.id)
                            _toastEvents.emit("قسط شماره $instNumStr پرداخت شد و کلیه اقساط فاکتور ${updatedInvoice.invoiceNumber} تسویه گردید.")
                        } else {
                            if (updatedInvoice.hasDueReminder && updatedInvoice.dueDateShamsi.isNotBlank()) {
                                com.example.data.alert.InvoiceReminderNotificationHelper.scheduleDueAlarms(getApplication(), updatedInvoice)
                            } else {
                                com.example.data.alert.InvoiceReminderNotificationHelper.cancelDueAlarms(getApplication(), updatedInvoice.id)
                            }
                            _toastEvents.emit("قسط شماره $instNumStr به مبلغ ${PersianFormatters.formatCurrency(res.appliedAmount)} تومان با موفقیت تسویه شد.")
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "Error paying installment for invoice id=${invoice.id}: ${e::class.java.simpleName}", e)
                _toastEvents.emit("خطا در ثبت پرداخت قسط؛ تغییری ذخیره نشد.")
            }
        }
    }

    /**
     * ویرایش تاریخ‌ها و مبالغ اقساط یک فاکتور
     */
    fun updateInvoiceInstallments(
        invoice: com.example.data.db.SalesInvoiceEntity,
        updatedInstallments: List<com.example.data.model.InvoiceInstallment>
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val res = financialMutex.withLock {
                    db.withTransaction {
                        val current = salesInvoiceDao.getInvoiceById(invoice.id) ?: invoice
                        val outcome = InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
                            invoice = current,
                            updatedInstallments = updatedInstallments
                        )
                        if (outcome is InvoiceMutationOutcome.Success) {
                            salesInvoiceDao.updateInvoice(outcome.updatedInvoice)
                        }
                        outcome
                    }
                }
                when (res) {
                    is InvoiceMutationOutcome.Rejected -> _toastEvents.emit(res.message)
                    is InvoiceMutationOutcome.Success -> {
                        val updated = res.updatedInvoice
                        if (updated.hasDueReminder && !updated.isSettled) {
                            com.example.data.alert.InvoiceReminderNotificationHelper.scheduleDueAlarms(
                                getApplication(),
                                updated
                            )
                        } else {
                            com.example.data.alert.InvoiceReminderNotificationHelper.cancelDueAlarms(
                                getApplication(),
                                updated.id
                            )
                        }
                        _toastEvents.emit("اقساط فاکتور با موفقیت به‌روزرسانی شد")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "Error updating installments for invoice id=${invoice.id}: ${e::class.java.simpleName}", e)
                _toastEvents.emit("خطا در ویرایش اقساط فاکتور؛ تغییری ذخیره نشد.")
            }
        }
    }

    fun addPaymentToSalesInvoice(
        invoice: com.example.data.db.SalesInvoiceEntity,
        addedAmount: Long,
        paymentMethod: String = "POS",
        bankAccountInfo: String = ""
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val todayShamsi = PersianFormatters.getCurrentShamsiDate()
                val nowTs = System.currentTimeMillis()
                val (liveInvoice, res) = financialMutex.withLock {
                    db.withTransaction {
                        val current = salesInvoiceDao.getInvoiceById(invoice.id) ?: invoice
                        val outcome = InvoicePaymentLogic.applyAddedPayment(
                            invoice = current,
                            addedAmount = addedAmount,
                            paymentMethod = paymentMethod,
                            bankAccountInfo = bankAccountInfo,
                            todayShamsi = todayShamsi,
                            nowTs = nowTs
                        )
                        if (outcome is InvoiceMutationOutcome.Success) {
                            salesInvoiceDao.updateInvoice(outcome.updatedInvoice)
                        }
                        current to outcome
                    }
                }
                when (res) {
                    is InvoiceMutationOutcome.Rejected -> {
                        if (liveInvoice.isSettled) {
                            com.example.data.alert.InvoiceReminderNotificationHelper.cancelDueAlarms(getApplication(), liveInvoice.id)
                        }
                        _toastEvents.emit(res.message)
                    }
                    is InvoiceMutationOutcome.Success -> {
                        val updated = res.updatedInvoice
                        val methodLabel = when (paymentMethod) {
                            "DEPOSIT" -> if (bankAccountInfo.isNotBlank()) bankAccountInfo else "واریزی به حساب"
                            "THIRD_PARTY" -> if (bankAccountInfo.isNotBlank()) bankAccountInfo else "واریز شخص ثالث"
                            "COMBINED" -> if (bankAccountInfo.isNotBlank()) "ترکیبی ($bankAccountInfo)" else "پرداخت ترکیبی"
                            "CASH" -> "نقدی"
                            else -> if (bankAccountInfo.isNotBlank()) bankAccountInfo else "کارتخوان"
                        }
                        if (res.settledNow) {
                            com.example.data.alert.InvoiceReminderNotificationHelper.cancelDueAlarms(getApplication(), updated.id)
                            _toastEvents.emit("پرداخت به مبلغ ${PersianFormatters.formatCurrency(res.appliedAmount)} تومان ثبت شد و فاکتور شماره ${updated.invoiceNumber} به طور کامل تسویه گردید.")
                        } else {
                            if (updated.hasDueReminder && updated.dueDateShamsi.isNotBlank()) {
                                com.example.data.alert.InvoiceReminderNotificationHelper.scheduleDueAlarms(getApplication(), updated)
                            }
                            _toastEvents.emit("مبلغ ${PersianFormatters.formatCurrency(res.appliedAmount)} تومان ($methodLabel) به واریزی‌های فاکتور افزوده شد.")
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "Error adding payment to invoice id=${invoice.id}: ${e::class.java.simpleName}", e)
                _toastEvents.emit("خطا در ثبت واریزی جدید؛ تغییری ذخیره نشد.")
            }
        }
    }

    fun addSellerBankAccount(bankName: String, accountOwner: String, accountNumber: String) {
        val app = getApplication<Application>()
        val newAccount = com.example.data.preferences.SellerBankAccount(
            bankName = bankName.trim(),
            accountOwner = accountOwner.trim(),
            accountNumber = accountNumber.trim()
        )
        val updated = com.example.data.preferences.SellerProfilePreferences.getBankAccounts(app).toMutableList().apply { add(newAccount) }
        com.example.data.preferences.SellerProfilePreferences.saveBankAccounts(app, updated)
        _uiState.update { it.copy(sellerBankAccounts = updated) }
        viewModelScope.launch {
            _toastEvents.emit("حساب بانکی «$bankName» اضافه شد")
        }
    }

    fun removeSellerBankAccount(accountId: String) {
        val app = getApplication<Application>()
        val updated = com.example.data.preferences.SellerProfilePreferences.getBankAccounts(app).filter { it.id != accountId }
        com.example.data.preferences.SellerProfilePreferences.saveBankAccounts(app, updated)
        _uiState.update { it.copy(sellerBankAccounts = updated) }
        viewModelScope.launch {
            _toastEvents.emit("حساب بانکی حذف شد")
        }
    }

    fun updateSalesInvoiceDueDate(invoice: com.example.data.db.SalesInvoiceEntity, newDueDateShamsi: String, newDueTimestamp: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val updated = financialMutex.withLock {
                    db.withTransaction {
                        val liveInvoice = salesInvoiceDao.getInvoiceById(invoice.id) ?: invoice
                        if (liveInvoice.isVoided) {
                            throw InvoiceValidationAbortException("⛔ امکان تغییر سررسید فاکتور باطل‌شده وجود ندارد.")
                        }
                        val next = liveInvoice.copy(
                            dueDateShamsi = newDueDateShamsi,
                            dueTimestamp = newDueTimestamp
                        )
                        salesInvoiceDao.updateInvoice(next)
                        next
                    }
                }
                if (updated.hasDueReminder && !updated.isSettled) {
                    com.example.data.alert.InvoiceReminderNotificationHelper.scheduleDueAlarms(
                        getApplication(),
                        updated
                    )
                } else {
                    com.example.data.alert.InvoiceReminderNotificationHelper.cancelDueAlarms(
                        getApplication(),
                        updated.id
                    )
                }
                _toastEvents.emit("تاریخ سررسید فاکتور به $newDueDateShamsi تغییر یافت")
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvoiceValidationAbortException) {
                _toastEvents.emit(e.userMessage)
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "Error updating invoice due date id=${invoice.id}: ${e::class.java.simpleName}", e)
                _toastEvents.emit("خطا در تغییر سررسید فاکتور.")
            }
        }
    }

    fun toggleSalesInvoiceReminder(invoice: com.example.data.db.SalesInvoiceEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val updated = financialMutex.withLock {
                    db.withTransaction {
                        val liveInvoice = salesInvoiceDao.getInvoiceById(invoice.id) ?: invoice
                        if (liveInvoice.isVoided) {
                            throw InvoiceValidationAbortException("⛔ امکان فعال‌سازی یادآور برای فاکتور باطل‌شده وجود ندارد.")
                        }
                        val newReminder = !liveInvoice.hasDueReminder
                        salesInvoiceDao.updateDueReminder(liveInvoice.id, newReminder)
                        liveInvoice.copy(hasDueReminder = newReminder)
                    }
                }
                if (updated.hasDueReminder && !updated.isSettled) {
                    com.example.data.alert.InvoiceReminderNotificationHelper.scheduleDueAlarms(
                        getApplication(),
                        updated
                    )
                    _toastEvents.emit("یادآور سررسید فعال شد (۱ روز قبل و روز سررسید)")
                } else {
                    com.example.data.alert.InvoiceReminderNotificationHelper.cancelDueAlarms(getApplication(), updated.id)
                    _toastEvents.emit("یادآور سررسید غیرفعال شد")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvoiceValidationAbortException) {
                com.example.data.alert.InvoiceReminderNotificationHelper.cancelDueAlarms(getApplication(), invoice.id)
                _toastEvents.emit(e.userMessage)
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "Error toggling invoice reminder id=${invoice.id}: ${e::class.java.simpleName}", e)
                _toastEvents.emit("خطا در تغییر وضعیت یادآور فاکتور.")
            }
        }
    }

    fun deleteSalesInvoice(invoice: com.example.data.db.SalesInvoiceEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val deletedId = financialMutex.withLock {
                    db.withTransaction {
                        val liveInvoice = salesInvoiceDao.getInvoiceById(invoice.id) ?: invoice
                        val linkedCredits = customerCreditDao.getCreditsLinkedToInvoice(
                            invoiceId = liveInvoice.id,
                            invoiceNumber = liveInvoice.invoiceNumber.trim()
                        )
                        val blockReason = InvoicePaymentLogic.getVoidedInvoiceDeleteBlockReason(
                            invoice = liveInvoice,
                            allCredits = linkedCredits
                        )
                        if (blockReason != null) {
                            throw InvoiceValidationAbortException("⛔ $blockReason")
                        }
                        salesInvoiceDao.deleteInvoice(liveInvoice)
                        liveInvoice.id
                    }
                }
                com.example.data.alert.InvoiceReminderNotificationHelper.cancelDueAlarms(getApplication(), deletedId)
                _toastEvents.emit("فاکتور حذف شد")
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvoiceValidationAbortException) {
                _toastEvents.emit(e.userMessage)
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "Error deleting invoice id=${invoice.id}: ${e::class.java.simpleName}", e)
                _toastEvents.emit("خطا در حذف فاکتور؛ تغییری ذخیره نشد.")
            }
        }
    }

    /**
     * ابطال فاکتور، انتقال اقلام مرجوعی به انبار مرجوعی، صدور خودکار فاکتور جایگزین تمیز برای اقلام باقی‌مانده
     * و تعیین تکلیف مالی (ثبت اعتبار خرید یا استرداد وجه)
     */
    fun voidAndReturnSalesInvoice(
        invoice: com.example.data.db.SalesInvoiceEntity,
        returnedItems: List<com.example.data.model.InvoiceGoldItem>,
        voidReason: String,
        refundReceipt: com.example.data.model.RefundReceipt?,
        scenario: com.example.ui.components.ReturnDispositionScenario = com.example.ui.components.ReturnDispositionScenario.REFUND_MONEY,
        creditNotes: String = "",
        onReplacementInvoiceCreated: ((com.example.data.db.SalesInvoiceEntity) -> Unit)? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                // اعتبارسنجی اولیه ورودی‌ها قبل از ورود به تراکنش دیتابیس
                if (refundReceipt != null) {
                    com.example.data.util.InvoicePaymentLogic.validateNonNegative(
                        refundReceipt.refundAmount,
                        "مبلغ استرداد"
                    )
                }
                returnedItems.forEachIndexed { idx, item ->
                    if (!item.grossWeight.isFinite() || item.grossWeight < 0.0 ||
                        !item.stoneDeduction.isFinite() || item.stoneDeduction < 0.0 ||
                        !item.netWeight.isFinite() || item.netWeight < 0.0
                    ) {
                        throw IllegalArgumentException("وزن قلم مرجوعی شماره ${idx + 1} نامعتبر است.")
                    }
                    com.example.data.util.InvoicePaymentLogic.validateNonNegative(
                        item.pricePerGram,
                        "نرخ گرم قلم مرجوعی شماره ${idx + 1}"
                    )
                    com.example.data.util.InvoicePaymentLogic.validateNonNegative(
                        item.finalPrice,
                        "مبلغ قلم مرجوعی شماره ${idx + 1}"
                    )
                }

                var committedLiveInvoiceId = 0L
                var committedReplacementInvoice: com.example.data.db.SalesInvoiceEntity? = null
                var committedToastMessage = ""

                financialMutex.withLock {
                    db.withTransaction {
                        val liveInvoice = salesInvoiceDao.getInvoiceById(invoice.id) ?: invoice
                        if (liveInvoice.isVoided) {
                            throw InvoiceValidationAbortException("این فاکتور قبلاً ابطال و تعیین تکلیف شده است.")
                        }
                        if (liveInvoice.invoiceType.equals("BUY", ignoreCase = true)) {
                            throw InvoiceValidationAbortException("⛔ عملیات ابطال و مرجوعی فقط برای فاکتورهای فروش مجاز است؛ برای حذف فاکتور خرید از گزینه «حذف فاکتور» استفاده کنید.")
                        }

                        val invoiceSnap = com.example.data.util.InvoicePaymentLogic.computeInvoiceBalanceSnapshot(liveInvoice)
                        val validatedFinalPrice = invoiceSnap.finalPrice
                        val effectivePaidOnInvoice = invoiceSnap.paidAmount
                        val isFullySettledInvoice = invoiceSnap.isSettled

                        val nowTs = System.currentTimeMillis()
                        val currentDateShamsi = com.example.ui.components.PersianFormatters.getCurrentShamsiDate()

                        val originalParsedItems = com.example.data.model.InvoiceGoldItem.listFromJsonStrict(liveInvoice.itemsJson)
                        val remainingItems = if (originalParsedItems.isNotEmpty() && returnedItems.isNotEmpty()) {
                            com.example.data.model.InvoiceGoldItem.computeRemainingItemsAfterReturn(originalParsedItems, returnedItems)
                        } else {
                            emptyList()
                        }
                        val isFullReturn = originalParsedItems.isEmpty() || remainingItems.isEmpty()
                        val repFinalPriceRaw = if (isFullReturn) 0L else {
                            com.example.data.util.InvoicePaymentLogic.validateNonNegative(
                                remainingItems.sumOf { it.finalPrice },
                                "مبلغ اقلام باقی‌مانده"
                            )
                        }
                        val returnedTotalAmount = if (isFullReturn) {
                            validatedFinalPrice
                        } else {
                            (validatedFinalPrice - repFinalPriceRaw).coerceAtLeast(0L).let { diff ->
                                if (diff > 0L) diff else returnedItems.sumOf { it.finalPrice }
                            }
                        }
                        val netRefundableOrCreditable = if (isFullySettledInvoice) {
                            returnedTotalAmount
                        } else {
                            (effectivePaidOnInvoice - repFinalPriceRaw).coerceAtLeast(0L)
                        }
                        val debtOffsetAmount = if (isFullySettledInvoice) {
                            0L
                        } else {
                            (returnedTotalAmount - netRefundableOrCreditable).coerceAtLeast(0L)
                        }
                        val isPureDebtOffset = !isFullySettledInvoice && netRefundableOrCreditable <= com.example.data.util.InvoicePaymentLogic.SETTLEMENT_TOLERANCE

                        val returnedNetWeight = MoneyMath.sumWeights(
                            returnedItems.map {
                                if (it.netWeight > 0.0) it.netWeight else MoneyMath.subtractWeights(it.grossWeight, it.stoneDeduction)
                            }
                        )
                        val returnedWeightedPricePerGram = if (returnedNetWeight > 0.0) {
                            val weightedSumBd = returnedItems.fold(BigDecimal.ZERO) { acc, it ->
                                val w = if (it.netWeight > 0.0) it.netWeight else MoneyMath.subtractWeights(it.grossWeight, it.stoneDeduction)
                                acc.add(MoneyMath.bd(it.pricePerGram).multiply(MoneyMath.bdStrict(w, "وزن قلم مرجوعی"), MoneyMath.MATH_CONTEXT))
                            }
                            MoneyMath.toToman(weightedSumBd.divide(MoneyMath.bdStrict(returnedNetWeight, "جمع وزن مرجوعی"), MoneyMath.DIVISION_SCALE, MoneyMath.ROUNDING_MODE))
                        } else {
                            returnedItems.firstOrNull()?.pricePerGram ?: liveInvoice.pricePerGram
                        }

                        val returnedJson = com.example.data.model.InvoiceGoldItem.listToJson(returnedItems)

                        val effectiveReceipt: com.example.data.model.RefundReceipt? = when {
                            isPureDebtOffset -> {
                                val offsetNotes = buildString {
                                    if (voidReason.isNotBlank()) append(voidReason.trim())
                                    if (isNotEmpty()) append(" | ")
                                    append("تهاتر با مانده بدهی فاکتور (${com.example.ui.components.PersianFormatters.formatCurrency(debtOffsetAmount)} تومان)")
                                }
                                com.example.data.model.RefundReceipt(
                                    invoiceNumber = liveInvoice.invoiceNumber,
                                    customerName = liveInvoice.customerName,
                                    customerPhone = liveInvoice.customerPhone,
                                    refundAmount = 0L,
                                    refundMethod = com.example.data.model.RefundReceipt.METHOD_DEBT_OFFSET,
                                    dateShamsi = currentDateShamsi,
                                    timestamp = nowTs,
                                    returnedItems = returnedItems,
                                    notes = offsetNotes,
                                    creditRefundAmount = 0L,
                                    debtOffsetAmount = debtOffsetAmount
                                )
                            }
                            scenario == com.example.ui.components.ReturnDispositionScenario.REGISTER_STORE_CREDIT -> {
                                val creditAmountToRegister = if (isFullySettledInvoice) {
                                    returnedTotalAmount
                                } else {
                                    netRefundableOrCreditable
                                }
                                val combinedNotes = buildString {
                                    if (voidReason.isNotBlank()) append(voidReason.trim())
                                    if (debtOffsetAmount > com.example.data.util.InvoicePaymentLogic.SETTLEMENT_TOLERANCE) {
                                        if (isNotEmpty()) append(" | ")
                                        append("کسر بدهی فاکتور: ${com.example.ui.components.PersianFormatters.formatCurrency(debtOffsetAmount)} تومان")
                                    }
                                    if (creditNotes.isNotBlank()) {
                                        if (isNotEmpty()) append(" | ")
                                        append(creditNotes.trim())
                                    }
                                }
                                com.example.data.model.RefundReceipt(
                                    invoiceNumber = liveInvoice.invoiceNumber,
                                    customerName = liveInvoice.customerName,
                                    customerPhone = liveInvoice.customerPhone,
                                    refundAmount = creditAmountToRegister,
                                    refundMethod = com.example.data.model.RefundReceipt.METHOD_STORE_CREDIT,
                                    dateShamsi = currentDateShamsi,
                                    timestamp = nowTs,
                                    returnedItems = returnedItems,
                                    notes = combinedNotes,
                                    creditRefundAmount = creditAmountToRegister,
                                    debtOffsetAmount = debtOffsetAmount
                                )
                            }
                            else -> {
                                if (refundReceipt != null && refundReceipt.refundAmount > netRefundableOrCreditable + com.example.data.util.InvoicePaymentLogic.SETTLEMENT_TOLERANCE) {
                                    throw IllegalArgumentException(
                                        "مبلغ استرداد (${com.example.ui.components.PersianFormatters.formatCurrency(refundReceipt.refundAmount)} ت) نمی‌تواند بیشتر از مبلغ قابل استرداد (${com.example.ui.components.PersianFormatters.formatCurrency(netRefundableOrCreditable)} ت) باشد."
                                    )
                                }
                                val cleanRefundCash = (refundReceipt?.refundAmount ?: netRefundableOrCreditable).coerceIn(0L, netRefundableOrCreditable)
                                val baseReceipt = refundReceipt?.copy(refundAmount = cleanRefundCash)
                                    ?: com.example.data.model.RefundReceipt(
                                        invoiceNumber = liveInvoice.invoiceNumber,
                                        customerName = liveInvoice.customerName,
                                        customerPhone = liveInvoice.customerPhone,
                                        refundAmount = cleanRefundCash,
                                        refundMethod = if (cleanRefundCash <= com.example.data.util.InvoicePaymentLogic.SETTLEMENT_TOLERANCE) {
                                            com.example.data.model.RefundReceipt.METHOD_DEBT_OFFSET
                                        } else {
                                            "CASH"
                                        },
                                        dateShamsi = currentDateShamsi,
                                        timestamp = nowTs,
                                        returnedItems = returnedItems,
                                        notes = voidReason.trim()
                                    )
                                baseReceipt.copy(debtOffsetAmount = debtOffsetAmount)
                            }
                        }

                        var savedReplacementInvoice: com.example.data.db.SalesInvoiceEntity? = null
                        var replacementNumber = ""
                        if (!isFullReturn) {
                            replacementNumber = "INV-${nowTs % 100000}-${(1000..9999).random()}"
                            while (replacementNumber == liveInvoice.invoiceNumber || salesInvoiceDao.existsByInvoiceNumber(replacementNumber)) {
                                replacementNumber = "INV-${nowTs % 100000}-${(1000..9999).random()}"
                            }

                            val indexedRemaining = remainingItems.mapIndexed { idx, itm ->
                                itm.copy(
                                    id = "${itm.id.substringBefore("_rep_").ifBlank { "item" }}_rep_$idx",
                                    rowIndex = idx
                                )
                            }
                            val repFinalPrice = indexedRemaining.sumOf { it.finalPrice }
                            val repGrossWeight = MoneyMath.sumWeights(indexedRemaining.map { it.grossWeight })
                            val repStoneDeduction = MoneyMath.sumWeights(indexedRemaining.map { it.stoneDeduction })
                            val repNetGoldWeight = MoneyMath.sumWeights(indexedRemaining.map { it.netWeight })
                            val repWageAmount = indexedRemaining.sumOf { it.wageAmount }
                            val repProfitAmount = indexedRemaining.sumOf { it.profitAmount }
                            val repTaxAmount = indexedRemaining.sumOf { it.taxAmount }
                            val repAccessoriesPrice = indexedRemaining.sumOf { it.accessoriesPrice }
                            val repDiscountAmount = indexedRemaining.sumOf { it.discountAmount }
                            val repTitle = when {
                                indexedRemaining.size > 1 -> {
                                    val names = indexedRemaining.take(2).joinToString(" + ") { it.title }
                                    val suffix = if (indexedRemaining.size > 2) " و..." else ""
                                    "${indexedRemaining.size} قلم طلا ($names$suffix)"
                                }
                                indexedRemaining.size == 1 -> indexedRemaining.first().title.trim().ifBlank { "مصنوع طلا" }
                                else -> liveInvoice.itemTitle
                            }
                            val repGoldType = if (indexedRemaining.all { it.goldType == indexedRemaining[0].goldType }) {
                                indexedRemaining[0].goldType.name
                            } else {
                                "MULTI"
                            }
                            val repLeadItem = indexedRemaining.first()
                            val settledBackToCustomer = when {
                                isPureDebtOffset -> 0L
                                scenario == com.example.ui.components.ReturnDispositionScenario.REFUND_MONEY ->
                                    (effectiveReceipt?.refundAmount ?: 0L).coerceIn(0L, netRefundableOrCreditable)
                                scenario == com.example.ui.components.ReturnDispositionScenario.REGISTER_STORE_CREDIT ->
                                    netRefundableOrCreditable.coerceAtLeast(0L)
                                else -> 0L
                            }
                            val netPaidRemaining = (effectivePaidOnInvoice - settledBackToCustomer).coerceAtLeast(0L)
                            val (repSettlement, repInstallmentsJson, repNextDueShamsi) =
                                com.example.data.util.InvoicePaymentLogic.resolvePartialReturnReplacementSettlement(
                                    repFinalPrice = repFinalPrice,
                                    isFullySettledOriginal = isFullySettledInvoice,
                                    netPaidRemaining = netPaidRemaining,
                                    originalInstallmentsJson = liveInvoice.installmentsJson,
                                    originalPaymentMethod = liveInvoice.paymentMethod
                                )
                            val repPaidAmount = repSettlement.paidAmount
                            val repRemainingAmount = repSettlement.remainingAmount
                            val repIsSettled = repSettlement.isSettled

                            val repAppliedCredit = com.example.data.util.CustomerCreditCalculator.resolveCreditOnActivePartialReturn(
                                inv = liveInvoice.copy(paidAmount = effectivePaidOnInvoice),
                                activePaid = repPaidAmount,
                                receipt = effectiveReceipt
                            )
                            val repPaymentMethod = when {
                                repIsSettled && repAppliedCredit >= repPaidAmount - com.example.data.util.InvoicePaymentLogic.SETTLEMENT_TOLERANCE && repPaidAmount > com.example.data.util.InvoicePaymentLogic.SETTLEMENT_TOLERANCE -> "STORE_CREDIT"
                                repAppliedCredit <= com.example.data.util.InvoicePaymentLogic.SETTLEMENT_TOLERANCE && liveInvoice.paymentMethod == "STORE_CREDIT" -> "CASH"
                                else -> liveInvoice.paymentMethod
                            }
                            val repNotes = buildString {
                                append("فاکتور جایگزین اقلام سالم باقی‌مانده از فاکتور مرجوعی ${liveInvoice.invoiceNumber}")
                                if (liveInvoice.notes.isNotBlank()) {
                                    append(" | ")
                                    append(liveInvoice.notes.trim())
                                }
                            }

                            // انتقال مرجع شماره فاکتور فروخته‌شده روی اقلام سالمِ باقی‌مانده در انبار بدون کسر مجدد موجودی
                            val soldInvCandidates = inventoryDao.getItemsBySoldInvoiceNumber(liveInvoice.invoiceNumber.trim())
                            for (invEntity in soldInvCandidates) {
                                if (
                                    invEntity.soldInvoiceNumber.trim().equals(liveInvoice.invoiceNumber.trim(), ignoreCase = true) &&
                                    !invEntity.status.equals(com.example.data.db.GoldItemEntity.STATUS_RETURNED, ignoreCase = true) &&
                                    indexedRemaining.any { it.containsAnyBatchMatch(invEntity) }
                                ) {
                                    inventoryDao.updateItem(
                                        invEntity.copy(soldInvoiceNumber = replacementNumber)
                                    )
                                    val repFamilyId = if (invEntity.parentId > 0L) invEntity.parentId else invEntity.id
                                    inventoryPartEventDao.insertEvent(
                                        buildPartEvent(
                                            itemId = invEntity.id,
                                            familyId = repFamilyId,
                                            barcode = invEntity.barcode,
                                            itemTitle = invEntity.title,
                                            goldType = invEntity.goldType,
                                            eventType = com.example.data.db.InventoryPartEventEntity.EVENT_EDITED,
                                            timestamp = nowTs,
                                            fromLocation = invEntity.location,
                                            toLocation = invEntity.location,
                                            fromStatus = invEntity.status,
                                            toStatus = invEntity.status,
                                            quantityBefore = invEntity.quantity,
                                            quantityAfter = invEntity.quantity,
                                            weightBefore = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(invEntity),
                                            weightAfter = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(invEntity),
                                            carat = invEntity.carat,
                                            assayNumber = invEntity.assayNumber,
                                            invoiceNumber = replacementNumber,
                                            changeSummary = "انتقال مرجع فروش از فاکتور ${liveInvoice.invoiceNumber} به فاکتور جایگزین $replacementNumber"
                                        )
                                    )
                                }
                            }

                            val effectiveRepDueDate = if (!repIsSettled) {
                                repNextDueShamsi.ifBlank { liveInvoice.dueDateShamsi }
                            } else ""
                            val effectiveRepDueTs = if (!repIsSettled) {
                                com.example.data.model.InvoiceInstallment.listFromJsonStrict(repInstallmentsJson)
                                    .firstOrNull { !it.isPaid }?.dueTimestamp
                                    ?: liveInvoice.dueTimestamp
                            } else 0L

                            val replacementEntity = com.example.data.db.SalesInvoiceEntity(
                                invoiceNumber = replacementNumber,
                                dateShamsi = currentDateShamsi,
                                timestamp = nowTs,
                                customerName = liveInvoice.customerName,
                                customerId = liveInvoice.customerId,
                                customerPhone = liveInvoice.customerPhone,
                                itemTitle = repTitle,
                                goldType = repGoldType,
                                carat = repLeadItem.carat.let { if (it > 0) it else liveInvoice.carat },
                                grossWeight = repGrossWeight,
                                stoneDeductionWeight = repStoneDeduction,
                                netGoldWeight = repNetGoldWeight,
                                pricePerGram = repLeadItem.pricePerGram.let { if (it > 0L) it else liveInvoice.pricePerGram },
                                mesghalPrice = repLeadItem.mesghalPrice.let { if (it > 0L) it else liveInvoice.mesghalPrice },
                                wagePercent = indexedRemaining.firstOrNull { it.wagePercent > 0.0 }?.wagePercent ?: repLeadItem.wagePercent,
                                wageAmount = repWageAmount,
                                profitPercent = indexedRemaining.firstOrNull { it.profitPercent > 0.0 }?.profitPercent ?: repLeadItem.profitPercent,
                                profitAmount = repProfitAmount,
                                taxPercent = indexedRemaining.firstOrNull { it.taxPercent > 0.0 }?.taxPercent ?: repLeadItem.taxPercent,
                                taxAmount = repTaxAmount,
                                accessoriesPrice = repAccessoriesPrice,
                                discountAmount = repDiscountAmount,
                                finalPrice = repFinalPrice,
                                notes = repNotes,
                                paymentMethod = repPaymentMethod,
                                installmentPrepaymentMethod = liveInvoice.installmentPrepaymentMethod,
                                paidAmount = repPaidAmount,
                                remainingAmount = repRemainingAmount,
                                isSettled = repIsSettled,
                                dueDateShamsi = effectiveRepDueDate,
                                dueTimestamp = effectiveRepDueTs,
                                hasDueReminder = !repIsSettled && liveInvoice.hasDueReminder && effectiveRepDueDate.isNotBlank(),
                                bankAccountInfo = liveInvoice.bankAccountInfo,
                                itemsJson = com.example.data.model.InvoiceGoldItem.listToJson(indexedRemaining),
                                installmentsJson = repInstallmentsJson,
                                invoiceType = liveInvoice.invoiceType,
                                appliedCreditId = if (repAppliedCredit > 0L) liveInvoice.appliedCreditId else 0L,
                                appliedCreditAmount = repAppliedCredit,
                                appliedCreditDetailsJson = if (repAppliedCredit > 0L) liveInvoice.appliedCreditDetailsJson else "",
                                creditRefundToCustomerAmount = liveInvoice.creditRefundToCustomerAmount,
                                creditRefundToCustomerMethod = liveInvoice.creditRefundToCustomerMethod,
                                creditRefundToCustomerInfo = liveInvoice.creditRefundToCustomerInfo,
                                replacesInvoiceNumber = liveInvoice.invoiceNumber
                            )
                            val insertedRepId = salesInvoiceDao.insertInvoice(replacementEntity)
                            savedReplacementInvoice = replacementEntity.copy(id = insertedRepId)
                        }

                        // بروزرسانی سوابق خرید مشتری و تشخیص شناسه یکتای مشتری (customerId)
                        val cleanPhone = PersianFormatters.normalizeToEnglishDigits(liveInvoice.customerPhone).trim()
                        val cleanName = liveInvoice.customerName.trim()
                        var resolvedCustomerId = liveInvoice.customerId
                        if (resolvedCustomerId > 0L || cleanPhone.isNotBlank() || cleanName.isNotBlank()) {
                            val matchedCust = (if (resolvedCustomerId > 0L) customerDao.getCustomerById(resolvedCustomerId) else null)
                                ?: run {
                                    if (cleanPhone.isNotBlank()) {
                                        com.example.data.db.DatabaseTargetedQueries.findCustomerByNormalizedPhone(
                                            customerDao = customerDao,
                                            normalizedPhone = cleanPhone
                                        )
                                    } else {
                                        customerDao.findCustomerByNameExact(cleanName)
                                    }
                                }
                            if (matchedCust != null) {
                                val newCount = if (isFullReturn) (matchedCust.totalPurchasesCount - 1).coerceAtLeast(0) else matchedCust.totalPurchasesCount
                                val newAmt = (matchedCust.totalPurchasesAmount - returnedTotalAmount).coerceAtLeast(0L)
                                customerDao.updateCustomer(
                                    matchedCust.copy(
                                        totalPurchasesCount = newCount,
                                        totalPurchasesAmount = newAmt
                                    )
                                )
                                resolvedCustomerId = matchedCust.id
                            } else if (cleanPhone.isNotBlank() && cleanPhone.any { it.isDigit() } && !isPureDebtOffset && scenario == com.example.ui.components.ReturnDispositionScenario.REGISTER_STORE_CREDIT) {
                                resolvedCustomerId = customerDao.insertCustomer(
                                    com.example.data.db.CustomerEntity(
                                        name = cleanName.ifBlank { "مشتری محترم" },
                                        phone = cleanPhone,
                                        totalPurchasesCount = 0,
                                        totalPurchasesAmount = 0L
                                    )
                                )
                            }
                        }

                        if (savedReplacementInvoice != null && savedReplacementInvoice.customerId != resolvedCustomerId && resolvedCustomerId > 0L) {
                            val syncedReplacement = savedReplacementInvoice.copy(customerId = resolvedCustomerId)
                            salesInvoiceDao.updateInvoice(syncedReplacement)
                            savedReplacementInvoice = syncedReplacement
                        }

                        val updated = liveInvoice.copy(
                            customerId = if (liveInvoice.customerId > 0L) liveInvoice.customerId else resolvedCustomerId,
                            isVoided = true,
                            isSettled = true,
                            remainingAmount = 0L,
                            hasDueReminder = false,
                            voidReason = voidReason,
                            voidTimestamp = nowTs,
                            returnedItemsJson = returnedJson,
                            refundReceiptJson = effectiveReceipt?.toJson() ?: "",
                            replacedByInvoiceNumber = replacementNumber
                        )
                        salesInvoiceDao.updateInvoice(updated)

                        if (!isPureDebtOffset && scenario == com.example.ui.components.ReturnDispositionScenario.REGISTER_STORE_CREDIT) {
                            if (isFullySettledInvoice) {
                                val finalNotes = creditNotes.trim().ifBlank { voidReason.trim() }
                                customerCreditDao.insertCredit(
                                    com.example.data.db.CustomerCreditEntity(
                                        customerId = resolvedCustomerId,
                                        customerName = cleanName.ifBlank { "مشتری محترم" },
                                        customerPhone = cleanPhone,
                                        sourceInvoiceId = liveInvoice.id,
                                        sourceInvoiceNumber = liveInvoice.invoiceNumber,
                                        sourceDateShamsi = liveInvoice.dateShamsi,
                                        sourceTimestamp = liveInvoice.timestamp,
                                        returnedItemsJson = returnedJson,
                                        originalAmount = returnedTotalAmount,
                                        originalNetWeight = returnedNetWeight,
                                        originalPricePerGram = returnedWeightedPricePerGram,
                                        notes = finalNotes,
                                        status = com.example.data.db.CustomerCreditEntity.STATUS_ACTIVE,
                                        creditKind = com.example.data.db.CustomerCreditEntity.KIND_GOLD_WEIGHT,
                                        originType = com.example.data.db.CustomerCreditEntity.ORIGIN_VOID_RETURN,
                                        createdAt = nowTs
                                    )
                                )
                            } else {
                                val fixedCreditToman = netRefundableOrCreditable
                                val fixedCreditNotes = buildString {
                                    append("مازاد خالص پس از تسویه بدهی فاکتور ${liveInvoice.invoiceNumber}")
                                    if (debtOffsetAmount > com.example.data.util.InvoicePaymentLogic.SETTLEMENT_TOLERANCE) {
                                        append(" (کسر بدهی: ${com.example.ui.components.PersianFormatters.formatCurrency(debtOffsetAmount)} ت)")
                                    }
                                    val extra = creditNotes.trim().ifBlank { voidReason.trim() }
                                    if (extra.isNotBlank()) {
                                        append(" | ")
                                        append(extra)
                                    }
                                }
                                customerCreditDao.insertCredit(
                                    com.example.data.db.CustomerCreditEntity(
                                        customerId = resolvedCustomerId,
                                        customerName = cleanName.ifBlank { "مشتری محترم" },
                                        customerPhone = cleanPhone,
                                        sourceInvoiceId = liveInvoice.id,
                                        sourceInvoiceNumber = liveInvoice.invoiceNumber,
                                        sourceDateShamsi = liveInvoice.dateShamsi,
                                        sourceTimestamp = liveInvoice.timestamp,
                                        returnedItemsJson = "",
                                        originalAmount = fixedCreditToman,
                                        usedAmount = 0L,
                                        originalNetWeight = 0.0,
                                        originalPricePerGram = 0L,
                                        notes = fixedCreditNotes,
                                        status = com.example.data.db.CustomerCreditEntity.STATUS_ACTIVE,
                                        creditKind = com.example.data.db.CustomerCreditEntity.KIND_FIXED_TOMAN,
                                        originType = com.example.data.db.CustomerCreditEntity.ORIGIN_VOID_RETURN,
                                        createdAt = nowTs
                                    )
                                )
                            }
                        }

                        // انتقال اقلام مرجوعی به انبار به عنوان پارت جدید با بارکد مرجوعی و همان parentId
                        val reservedReturnBarcodes = mutableSetOf<String>()

                        for (item in returnedItems) {
                            val itemSerials = item.resolvedSerialList()
                            val totalItemCount = item.count.coerceAtLeast(1)
                            val returnChunks: List<Pair<com.example.data.db.GoldItemEntity?, List<String>>> = if (itemSerials.size > 1) {
                                val grouped = linkedMapOf<Long, Pair<com.example.data.db.GoldItemEntity, MutableList<String>>>()
                                val fallbackList = mutableListOf<String>()
                                for (ser in itemSerials) {
                                    when (val lookup = resolveInventoryItemByBarcodeOrSerialStrict(ser)) {
                                        is com.example.data.db.InventoryLookupResult.Found -> {
                                            val entry = grouped.getOrPut(lookup.item.id) { lookup.item to mutableListOf() }
                                            entry.second.add(ser)
                                        }
                                        is com.example.data.db.InventoryLookupResult.Ambiguous -> {
                                            throw InvoiceValidationAbortException(
                                                formatAmbiguousBarcodeMessage(ser, lookup.matches.size)
                                            )
                                        }
                                        is com.example.data.db.InventoryLookupResult.NotFound -> {
                                            fallbackList.add(ser)
                                        }
                                    }
                                }
                                buildList {
                                    grouped.values.forEach { (ent, list) -> add(ent to list.toList()) }
                                    if (fallbackList.isNotEmpty()) add(null to fallbackList.toList())
                                }
                            } else {
                                // اولویت با item.barcode خام (با حفظ دقیق حروف کوچک/بزرگ) برای تفکیک قطعی بارکدهای قدیمی متداخل
                                val cleanBarcode = item.barcode.trim().ifBlank { itemSerials.firstOrNull().orEmpty() }.ifBlank { item.id.trim() }
                                val existing = if (cleanBarcode.isNotBlank()) {
                                    when (val lookup = resolveInventoryItemByBarcodeOrSerialStrict(cleanBarcode)) {
                                        is com.example.data.db.InventoryLookupResult.Found -> lookup.item
                                        is com.example.data.db.InventoryLookupResult.Ambiguous -> {
                                            throw InvoiceValidationAbortException(
                                                formatAmbiguousBarcodeMessage(cleanBarcode, lookup.matches.size)
                                            )
                                        }
                                        is com.example.data.db.InventoryLookupResult.NotFound -> null
                                    }
                                } else null
                                listOf(existing to listOf(cleanBarcode))
                            }

                            for ((existing, chunkSerials) in returnChunks) {
                                val chunkCount = if (itemSerials.size > 1) chunkSerials.size.coerceAtLeast(1) else totalItemCount
                                val chunkRatio = chunkCount.toDouble() / totalItemCount.toDouble()
                                val targetParentId = if (existing != null) {
                                    if (existing.parentId > 0L) existing.parentId else existing.id
                                } else 0L

                                val leadBarcode = chunkSerials.firstOrNull().orEmpty().trim()
                                val baseBarcode = if (leadBarcode.isNotBlank()) {
                                    leadBarcode
                                } else if (existing != null && existing.barcode.isNotBlank()) {
                                    existing.barcode.trim()
                                } else {
                                    "RET-${(System.currentTimeMillis() % 1000000)}"
                                }

                                var returnBarcode = com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(
                                    if (baseBarcode.endsWith("-RET", ignoreCase = true)) {
                                        "${baseBarcode}-${(System.currentTimeMillis() % 1000)}"
                                    } else {
                                        "$baseBarcode-RET"
                                    }
                                )
                                var retAttempt = 1
                                while (
                                    reservedReturnBarcodes.contains(returnBarcode) ||
                                    com.example.data.db.DatabaseTargetedQueries.hasBarcodeOrSerialConflict(
                                        inventoryDao = inventoryDao,
                                        candidateTokens = listOf(returnBarcode)
                                    )
                                ) {
                                    returnBarcode = com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken("$baseBarcode-RET$retAttempt")
                                    retAttempt++
                                }

                                val serialNoteSuffix = if (chunkSerials.size > 1) " | سریال‌های مرجوعی: ${chunkSerials.joinToString("، ")}" else ""
                                val returnNote = "پارت مرجوعی از فاکتور ${liveInvoice.invoiceNumber} (مشتری: ${liveInvoice.customerName}) - علت: $voidReason - تاریخ: $currentDateShamsi$serialNoteSuffix"

                                val retCategory = existing?.goldType ?: item.goldType.name
                                val retTitle = existing?.title ?: item.title
                                val isPackagedRet = com.example.data.util.GoldBarcodeUtil.isPackagedSerialCategory(retCategory, retTitle, returnBarcode)
                                val retSerialList = if (isPackagedRet) {
                                    val blockedForSerials = reservedReturnBarcodes.toMutableSet()
                                    var candidateSerials = com.example.data.util.GoldBarcodeUtil.generateBatchSerialList(
                                        baseBarcode = returnBarcode,
                                        quantity = chunkCount,
                                        blockedBarcodes = blockedForSerials
                                    )
                                    var serAttempt = 0
                                    while (
                                        serAttempt < 20 &&
                                        com.example.data.db.DatabaseTargetedQueries.hasBarcodeOrSerialConflict(
                                            inventoryDao = inventoryDao,
                                            candidateTokens = candidateSerials
                                        )
                                    ) {
                                        blockedForSerials.addAll(candidateSerials)
                                        candidateSerials = com.example.data.util.GoldBarcodeUtil.generateBatchSerialList(
                                            baseBarcode = returnBarcode,
                                            quantity = chunkCount,
                                            blockedBarcodes = blockedForSerials
                                        )
                                        serAttempt++
                                    }
                                    candidateSerials
                                } else emptyList()
                                val retSerials = if (retSerialList.isNotEmpty()) {
                                    com.example.data.util.GoldBarcodeUtil.serializeSerialList(retSerialList)
                                } else ""

                                reservedReturnBarcodes.add(returnBarcode)
                                reservedReturnBarcodes.addAll(retSerialList)

                                val inheritedActive = if (targetParentId > 0L) {
                                    val fam = inventoryDao.getFamilyItems(targetParentId)
                                        .filter { (if (it.parentId > 0L) it.parentId else it.id) == targetParentId }
                                    if (fam.isNotEmpty()) fam.any { it.isActive } else (existing?.isActive ?: true)
                                } else {
                                    existing?.isActive ?: true
                                }

                                val retNetWeight = item.netWeight * chunkRatio
                                val retCostAlloc = com.example.data.util.InventoryCostBasisUtil.allocateCostForReturnWithHistory(
                                    sourceItem = existing,
                                    invoiceNumber = liveInvoice.invoiceNumber,
                                    returnedQuantity = chunkCount,
                                    returnedNetWeight = retNetWeight,
                                    lookupReplacesInvoiceNumber = { invNum ->
                                        if (invNum.equals(liveInvoice.invoiceNumber, ignoreCase = true)) {
                                            liveInvoice.replacesInvoiceNumber
                                        } else {
                                            salesInvoiceDao.getInvoicesByNumberTrimmedIgnoreCase(invNum)
                                                .firstOrNull()?.replacesInvoiceNumber.orEmpty()
                                        }
                                    },
                                    lookupSaleEvent = { itemId, invNum ->
                                        inventoryPartEventDao.getLatestSaleEventForItemAndInvoice(
                                            itemId = itemId,
                                            invoiceNumber = invNum
                                        )
                                    },
                                    lookupPriorReturns = { sourceItemId, chain ->
                                        inventoryPartEventDao.getReturnedEventsForSourceItemAndInvoices(
                                            sourceItemId = sourceItemId,
                                            invoiceNumbers = chain
                                        )
                                    }
                                )
                                val retIsBankCoin = com.example.data.util.InventoryCostBasisUtil.isStandardBankCoin(retCategory, retTitle, returnBarcode)

                                val newReturnedBatch = com.example.data.db.GoldItemEntity(
                                    parentId = targetParentId,
                                    barcode = returnBarcode,
                                    title = retTitle,
                                    goldType = retCategory,
                                    weight = item.grossWeight * chunkRatio,
                                    carat = if (existing != null && existing.carat > 0) existing.carat else item.carat,
                                    stoneWeight = item.stoneDeduction * chunkRatio,
                                    netWeight = retNetWeight,
                                    wagePercent = existing?.wagePercent ?: item.wagePercent,
                                    wageAmount = MoneyMath.prorateToman(existing?.wageAmount ?: item.wageAmount, chunkCount, totalItemCount),
                                    profitPercent = existing?.profitPercent ?: item.profitPercent,
                                    purchasePricePerGram = if (existing != null && existing.purchasePricePerGram > 0L) existing.purchasePricePerGram else 0L,
                                    status = com.example.data.db.GoldItemEntity.STATUS_RETURNED,
                                    location = com.example.data.db.GoldItemEntity.LOCATION_SAFE,
                                    quantity = chunkCount,
                                    notes = if (existing?.notes?.isNotBlank() == true) "${existing.notes} | $returnNote" else returnNote,
                                    imageUri = existing?.imageUri ?: "",
                                    accessories = existing?.accessories ?: "",
                                    createdAt = System.currentTimeMillis(),
                                    isActive = inheritedActive,
                                    assayNumber = existing?.assayNumber?.trim().orEmpty(),
                                    serialBarcodes = retSerials,
                                    purchaseWagePercent = existing?.purchaseWagePercent ?: 0.0,
                                    purchaseWageAmount = existing?.purchaseWageAmount ?: 0L,
                                    purchaseTaxPercent = existing?.purchaseTaxPercent ?: 0.0,
                                    accessoriesAmount = existing?.accessoriesAmount ?: 0L,
                                    initialQuantity = chunkCount,
                                    initialNetWeight = if (retIsBankCoin) 0.0 else retNetWeight,
                                    initialCostBasis = retCostAlloc.allocatedCost,
                                    remainingCostBasis = retCostAlloc.allocatedCost,
                                    costBasisStatus = retCostAlloc.status
                                )
                                val retInsertedId = inventoryDao.insertItem(newReturnedBatch)
                                val retFamilyId = if (targetParentId > 0L) targetParentId else retInsertedId
                                val retEffectiveWeight = com.example.data.util.InventoryHistoryUtil.resolveEffectiveWeight(newReturnedBatch)
                                // ثبت رویداد مرجوعی صرفاً یک‌بار روی خود پارت جدید -RET همراه با ارجاع شفاف به بارکد پارت مبدأ
                                // (تا در تاریخچه کل انبار تکرار ایجاد نشود و روی پارت مبدأ تغییر جعلی تعداد/وزن/وضعیت ثبت نگردد)
                                inventoryPartEventDao.insertEvent(
                                    buildPartEvent(
                                        itemId = retInsertedId,
                                        familyId = retFamilyId,
                                        barcode = newReturnedBatch.barcode,
                                        itemTitle = newReturnedBatch.title,
                                        goldType = newReturnedBatch.goldType,
                                        eventType = com.example.data.db.InventoryPartEventEntity.EVENT_RETURNED,
                                        timestamp = newReturnedBatch.createdAt,
                                        fromLocation = "",
                                        toLocation = newReturnedBatch.location,
                                        fromStatus = com.example.data.db.GoldItemEntity.STATUS_SOLD,
                                        toStatus = newReturnedBatch.status,
                                        quantityBefore = 0,
                                        quantityAfter = newReturnedBatch.quantity,
                                        weightBefore = 0.0,
                                        weightAfter = retEffectiveWeight,
                                        carat = newReturnedBatch.carat,
                                        assayNumber = newReturnedBatch.assayNumber,
                                        invoiceNumber = liveInvoice.invoiceNumber,
                                        relatedBatchId = existing?.id ?: 0L,
                                        affectedSerials = retSerials,
                                        changeSummary = buildString {
                                            append("مرجوعی از فاکتور ${liveInvoice.invoiceNumber}")
                                            if (existing != null && existing.barcode.isNotBlank()) {
                                                append(" (پارت مبدأ: ${existing.barcode})")
                                            }
                                            if (chunkSerials.size > 1) {
                                                append(" | سریال‌های مبدأ: ${chunkSerials.joinToString("، ")}")
                                            }
                                            if (liveInvoice.customerName.isNotBlank()) append(" • ${liveInvoice.customerName}")
                                            if (voidReason.trim().isNotBlank()) append(" | علت: ${voidReason.trim()}")
                                        },
                                        costBasisAllocated = retCostAlloc.allocatedCost,
                                        costBasisStatus = retCostAlloc.status
                                    )
                                )
                            }
                        }

                        // ذخیره مشخصات حساب بانکی خریدار داخل همان تراکنش
                        if (refundReceipt != null) {
                            val hasCard = refundReceipt.customerCardNumber.isNotBlank()
                            val hasShaba = refundReceipt.customerShebaNumber.isNotBlank()
                            val hasAccount = refundReceipt.customerAccountNumber.isNotBlank()
                            if (hasCard || hasShaba || hasAccount) {
                                val newAcc = com.example.data.model.CustomerBankAccount(
                                    bankName = refundReceipt.customerBankName,
                                    cardNumber = refundReceipt.customerCardNumber,
                                    accountNumber = refundReceipt.customerAccountNumber,
                                    shabaNumber = refundReceipt.customerShebaNumber,
                                    ownerName = refundReceipt.customerName
                                )
                                saveCustomerBankAccountInTx(
                                    customerPhone = liveInvoice.customerPhone,
                                    customerName = liveInvoice.customerName,
                                    account = newAcc,
                                    customerId = resolvedCustomerId
                                )
                            }
                        }

                        committedLiveInvoiceId = liveInvoice.id
                        committedReplacementInvoice = savedReplacementInvoice
                        committedToastMessage = buildString {
                            if (isPureDebtOffset) {
                                append("فاکتور شماره ${liveInvoice.invoiceNumber} ابطال، اقلام مرجوعی به انبار منتقل و مبلغ مرجوعی از بدهی فاکتور کسر شد")
                            } else if (scenario == com.example.ui.components.ReturnDispositionScenario.REGISTER_STORE_CREDIT) {
                                if (isFullySettledInvoice) {
                                    append("فاکتور شماره ${liveInvoice.invoiceNumber} ابطال، اقلام مرجوعی به انبار منتقل و اعتبار خرید در پرونده مشتری ثبت شد")
                                } else {
                                    append("فاکتور شماره ${liveInvoice.invoiceNumber} ابطال، بدهی تسویه و مازاد (${com.example.ui.components.PersianFormatters.formatCurrency(netRefundableOrCreditable)} ت) به عنوان اعتبار ثابت تومانی ثبت شد")
                                }
                            } else {
                                append("فاکتور شماره ${liveInvoice.invoiceNumber} ابطال و اقلام مرجوعی به انبار منتقل شدند")
                            }
                            if (replacementNumber.isNotBlank()) {
                                append(" • فاکتور جایگزین اقلام باقی‌مانده با شماره $replacementNumber صادر شد")
                            }
                        }
                    }
                }

                // عملیات جانبی هشدار و پیام‌ها صرفاً پس از تایید قطعی تراکنش دیتابیس
                if (committedLiveInvoiceId > 0L) {
                    com.example.data.alert.InvoiceReminderNotificationHelper.cancelDueAlarms(getApplication(), committedLiveInvoiceId)
                }
                committedReplacementInvoice?.let { rep ->
                    if (!rep.isSettled && rep.dueDateShamsi.isNotBlank() && rep.hasDueReminder) {
                        com.example.data.alert.InvoiceReminderNotificationHelper.scheduleDueAlarms(
                            getApplication(),
                            rep
                        )
                    }
                }
                _toastEvents.emit(committedToastMessage)
                committedReplacementInvoice?.let { rep ->
                    withContext(Dispatchers.Main) {
                        onReplacementInvoiceCreated?.invoke(rep)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvoiceValidationAbortException) {
                _toastEvents.emit(e.userMessage)
            } catch (e: IllegalArgumentException) {
                _toastEvents.emit("⛔ ${e.message ?: "مقادیر ورودی برای ابطال/مرجوعی نامعتبر است."}")
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "voidAndReturnSalesInvoice failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در ثبت ابطال/مرجوعی فاکتور؛ هیچ تغییری در پایگاه‌داده ذخیره نشد.")
            }
        }
    }

    /**
     * آماده‌سازی فاکتور جدید با اقلام مشخص و اطلاعات مشتری
     */
    fun setupNewInvoiceWithItems(
        items: List<com.example.data.model.InvoiceGoldItem>,
        customerName: String,
        customerPhone: String,
        suppressAutoCredit: Boolean = false
    ) {
        val indexedItems = items.mapIndexed { idx, itm ->
            itm.copy(
                id = java.util.UUID.randomUUID().toString(),
                rowIndex = idx
            )
        }
        _uiState.update { current ->
            current.copy(
                invoiceGoldItems = indexedItems,
                invoiceCustomerNameInput = customerName,
                invoiceCustomerPhoneInput = customerPhone,
                suppressAutoCreditForPartialReturn = suppressAutoCredit,
                isIssueInvoiceSheetOpen = true
            )
        }
    }

    fun insertCustomer(customer: com.example.data.db.CustomerEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val cleanPhone = PersianFormatters.normalizeToEnglishDigits(customer.phone).trim()
                if (cleanPhone.isBlank() || cleanPhone.none { it.isDigit() }) {
                    _toastEvents.emit("⛔ درج شماره موبایل برای ذخیره مشتری الزامی است.")
                    return@launch
                }
                financialMutex.withLock {
                    db.withTransaction {
                        val duplicate = com.example.data.db.DatabaseTargetedQueries.findCustomerByNormalizedPhone(
                            customerDao = customerDao,
                            normalizedPhone = cleanPhone
                        ) != null
                        if (duplicate) {
                            throw InvoiceValidationAbortException("⛔ مشتری دیگری با این شماره همراه قبلاً ثبت شده است.")
                        }
                        customerDao.insertCustomer(
                            customer.copy(
                                name = customer.name.trim().ifBlank { "مشتری محترم" },
                                phone = cleanPhone
                            )
                        )
                    }
                }
                _toastEvents.emit("مشتری جدید افزوده شد")
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvoiceValidationAbortException) {
                _toastEvents.emit(e.userMessage)
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "insertCustomer failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در ثبت مشتری جدید.")
            }
        }
    }

    fun updateCustomer(customer: com.example.data.db.CustomerEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val cleanPhone = PersianFormatters.normalizeToEnglishDigits(customer.phone).trim()
                if (cleanPhone.isBlank() || cleanPhone.none { it.isDigit() }) {
                    _toastEvents.emit("⛔ شماره موبایل مشتری نمی‌تواند خالی باشد.")
                    return@launch
                }
                financialMutex.withLock {
                    db.withTransaction {
                        val duplicate = com.example.data.db.DatabaseTargetedQueries.findCustomerByNormalizedPhone(
                            customerDao = customerDao,
                            normalizedPhone = cleanPhone,
                            excludeCustomerId = customer.id
                        ) != null
                        if (duplicate) {
                            throw InvoiceValidationAbortException("⛔ این شماره همراه متعلق به مشتری دیگری است.")
                        }
                        // اتصال دائمی فاکتورها و اعتبارهای قدیمی (بدون customerId) به شناسه این مشتری پیش از تغییر شماره تماس
                        val existingBeforeEdit = if (customer.id > 0L) customerDao.getCustomerById(customer.id) else null
                        if (existingBeforeEdit != null) {
                            com.example.data.db.DatabaseTargetedQueries.findLegacyUnlinkedInvoicesForCustomer(
                                salesInvoiceDao = salesInvoiceDao,
                                customer = existingBeforeEdit
                            ).forEach { legacyInv ->
                                salesInvoiceDao.updateInvoice(legacyInv.copy(customerId = existingBeforeEdit.id))
                            }
                            com.example.data.db.DatabaseTargetedQueries.findLegacyUnlinkedCreditsForCustomer(
                                customerCreditDao = customerCreditDao,
                                customer = existingBeforeEdit
                            ).forEach { legacyCr ->
                                customerCreditDao.updateCredit(legacyCr.copy(customerId = existingBeforeEdit.id))
                            }
                        }
                        customerDao.updateCustomer(
                            customer.copy(
                                name = customer.name.trim().ifBlank { customer.name },
                                phone = cleanPhone
                            )
                        )
                    }
                }
                _toastEvents.emit("مشخصات مشتری بروزرسانی شد")
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvoiceValidationAbortException) {
                _toastEvents.emit(e.userMessage)
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "updateCustomer failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در بروزرسانی مشخصات مشتری.")
            }
        }
    }

    fun deleteCustomer(customer: com.example.data.db.CustomerEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                financialMutex.withLock {
                    db.withTransaction {
                        val unsettledCount = com.example.data.db.DatabaseTargetedQueries.countUnsettledInvoicesForCustomer(
                            salesInvoiceDao = salesInvoiceDao,
                            customer = customer
                        )
                        val activeCreditsCount = com.example.data.db.DatabaseTargetedQueries.countActiveCreditsForCustomer(
                            customerCreditDao = customerCreditDao,
                            customer = customer
                        )
                        if (unsettledCount > 0 || activeCreditsCount > 0) {
                            val reasons = buildList {
                                if (unsettledCount > 0) {
                                    add("${PersianFormatters.toPersianDigits(unsettledCount.toString())} فاکتور تسویه‌نشده")
                                }
                                if (activeCreditsCount > 0) {
                                    add("${PersianFormatters.toPersianDigits(activeCreditsCount.toString())} اعتبار خرید / بیعانه فعال")
                                }
                            }.joinToString(" و ")
                            throw InvoiceValidationAbortException(
                                "⛔ امکان حذف مشتری وجود ندارد؛ ابتدا $reasons ایشان را تعیین تکلیف یا تسویه کنید."
                            )
                        }
                        customerDao.deleteCustomer(customer)
                    }
                }
                _toastEvents.emit("مشتری حذف شد")
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvoiceValidationAbortException) {
                _toastEvents.emit(e.userMessage)
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "deleteCustomer failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در حذف مشتری.")
            }
        }
    }

    fun updateCustomerCreditNotes(creditId: Long, newNotes: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                var updated = false
                financialMutex.withLock {
                    db.withTransaction {
                        val existing = customerCreditDao.getCreditById(creditId) ?: return@withTransaction
                        customerCreditDao.updateCredit(existing.copy(notes = newNotes.trim()))
                        updated = true
                    }
                }
                if (updated) {
                    _toastEvents.emit("توضیحات اعتبار خرید بروزرسانی شد")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "updateCustomerCreditNotes failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در بروزرسانی توضیحات اعتبار.")
            }
        }
    }

    fun addManualCustomerCredit(
        customer: com.example.data.db.CustomerEntity,
        creditKind: String,
        originType: String,
        itemTitle: String = "اعتبار طلایی دستی",
        goldType: com.example.data.model.GoldType = com.example.data.model.GoldType.GOLD_18K,
        carat: Int = 750,
        grossWeight: Double = 0.0,
        stoneDeduction: Double = 0.0,
        wagePercent: Double = 0.0,
        profitPercent: Double = 0.0,
        taxPercent: Double = 0.0,
        accessoriesPrice: Long = 0L,
        discountAmount: Long = 0L,
        base18kPrice: Long = 0L,
        fixedTomanAmount: Long = 0L,
        manualPaymentMethod: String = "",
        receiptDateShamsi: String = "",
        paymentTargetInfo: String = "",
        trackingCode: String = "",
        notes: String = "",
        count: Int = 1,
        coinTypeKey: String = ""
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                val nowTs = System.currentTimeMillis()
                val shamsiDate = PersianFormatters.getCurrentShamsiDate()
                val manualRefCode = "MAN-${nowTs % 100000}-${(100..999).random()}"
                val cleanPhone = PersianFormatters.normalizeToEnglishDigits(customer.phone.trim())
                val cleanName = customer.name.trim().ifBlank { "مشتری محترم" }

                if (creditKind == com.example.data.db.CustomerCreditEntity.KIND_FIXED_TOMAN) {
                    val cleanAmount = com.example.data.util.InvoicePaymentLogic.validatePositive(
                        fixedTomanAmount,
                        "مبلغ بیعانه / وجه دریافتی"
                    )
                    val effectiveDateShamsi = receiptDateShamsi.trim().ifBlank { shamsiDate }
                    val metaParts = mutableListOf<String>()
                    if (effectiveDateShamsi.isNotBlank()) {
                        metaParts.add("تاریخ دریافت: ${PersianFormatters.toPersianDigits(effectiveDateShamsi)}")
                    }
                    if (paymentTargetInfo.isNotBlank()) {
                        metaParts.add(PersianFormatters.toPersianDigits(paymentTargetInfo.trim()))
                    }
                    if (trackingCode.isNotBlank()) {
                        metaParts.add("کد رهگیری: ${PersianFormatters.toPersianDigits(trackingCode.trim())}")
                    }
                    if (notes.isNotBlank()) {
                        metaParts.add(notes.trim())
                    }
                    val formattedDepositNotes = metaParts.joinToString(" | ")
                    financialMutex.withLock {
                        db.withTransaction {
                            customerCreditDao.insertCredit(
                                com.example.data.db.CustomerCreditEntity(
                                    customerId = customer.id,
                                    customerName = cleanName,
                                    customerPhone = cleanPhone,
                                    sourceInvoiceId = 0L,
                                    sourceInvoiceNumber = manualRefCode,
                                    sourceDateShamsi = effectiveDateShamsi,
                                    sourceTimestamp = nowTs,
                                    returnedItemsJson = "",
                                    originalAmount = cleanAmount,
                                    usedAmount = 0L,
                                    originalNetWeight = 0.0,
                                    originalPricePerGram = 0L,
                                    notes = formattedDepositNotes,
                                    status = com.example.data.db.CustomerCreditEntity.STATUS_ACTIVE,
                                    creditKind = com.example.data.db.CustomerCreditEntity.KIND_FIXED_TOMAN,
                                    originType = com.example.data.db.CustomerCreditEntity.ORIGIN_MANUAL_DEPOSIT,
                                    manualPaymentMethod = manualPaymentMethod,
                                    createdAt = nowTs
                                )
                            )
                        }
                    }
                    _toastEvents.emit("دریافتی جدید به مبلغ ${PersianFormatters.formatCurrency(cleanAmount)} تومان ثبت شد")
                } else {
                    if (!grossWeight.isFinite() || grossWeight < 0.0 ||
                        !stoneDeduction.isFinite() || stoneDeduction < 0.0 ||
                        !wagePercent.isFinite() || wagePercent < 0.0 ||
                        !profitPercent.isFinite() || profitPercent < 0.0 ||
                        !taxPercent.isFinite() || taxPercent < 0.0
                    ) {
                        throw IllegalArgumentException("مقادیر وزن یا درصد اعتبار طلایی نامعتبر است.")
                    }
                    val cleanAccessories = com.example.data.util.InvoicePaymentLogic.validateNonNegative(accessoriesPrice, "متعلقات")
                    val cleanDiscount = com.example.data.util.InvoicePaymentLogic.validateNonNegative(discountAmount, "تخفیف")
                    val cleanBase18k = com.example.data.util.InvoicePaymentLogic.validateNonNegative(base18kPrice, "نرخ مبنای ۱۸ عیار")

                    val builtItem = com.example.data.util.CustomerCreditCalculator.buildManualGoldItem(
                        title = itemTitle,
                        goldType = goldType,
                        carat = carat,
                        grossWeight = grossWeight,
                        stoneDeduction = stoneDeduction,
                        wagePercent = wagePercent,
                        profitPercent = profitPercent,
                        taxPercent = taxPercent,
                        accessoriesPrice = cleanAccessories,
                        discountAmount = cleanDiscount,
                        base18kPrice = cleanBase18k,
                        count = count,
                        coinTypeKey = coinTypeKey
                    )
                    if (!builtItem.netWeight.isFinite() || builtItem.netWeight <= 0.0 || builtItem.finalPrice < 0L) {
                        _toastEvents.emit("لطفاً وزن خالص و مبلغ معتبر بیشتر از صفر وارد کنید")
                        return@launch
                    }
                    financialMutex.withLock {
                        db.withTransaction {
                            customerCreditDao.insertCredit(
                                com.example.data.db.CustomerCreditEntity(
                                    customerId = customer.id,
                                    customerName = cleanName,
                                    customerPhone = cleanPhone,
                                    sourceInvoiceId = 0L,
                                    sourceInvoiceNumber = manualRefCode,
                                    sourceDateShamsi = shamsiDate,
                                    sourceTimestamp = nowTs,
                                    returnedItemsJson = com.example.data.model.InvoiceGoldItem.listToJson(listOf(builtItem)),
                                    originalAmount = builtItem.finalPrice,
                                    usedAmount = 0L,
                                    originalNetWeight = builtItem.netWeight,
                                    originalPricePerGram = builtItem.pricePerGram,
                                    notes = notes.trim(),
                                    status = com.example.data.db.CustomerCreditEntity.STATUS_ACTIVE,
                                    creditKind = com.example.data.db.CustomerCreditEntity.KIND_GOLD_WEIGHT,
                                    originType = com.example.data.db.CustomerCreditEntity.ORIGIN_MANUAL_GOLD_CREDIT,
                                    manualPaymentMethod = "",
                                    createdAt = nowTs
                                )
                            )
                        }
                    }
                    _toastEvents.emit("اعتبار طلایی (${PersianFormatters.formatWeight(builtItem.netWeight)} گرم) در پرونده ثبت شد")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                _toastEvents.emit("⛔ ${e.message ?: "مقادیر ورودی برای ثبت اعتبار نامعتبر است."}")
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "addManualCustomerCredit failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در ثبت اعتبار مشتری.")
            }
        }
    }

    fun cancelManualCustomerCredit(creditId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                var cancelled = false
                financialMutex.withLock {
                    db.withTransaction {
                        val existing = customerCreditDao.getCreditById(creditId) ?: return@withTransaction
                        if (existing.status == com.example.data.db.CustomerCreditEntity.STATUS_ACTIVE &&
                            existing.originType != com.example.data.db.CustomerCreditEntity.ORIGIN_VOID_RETURN &&
                            existing.originType != com.example.data.db.CustomerCreditEntity.ORIGIN_GOLD_SURPLUS &&
                            existing.usedAmount <= com.example.data.util.InvoicePaymentLogic.SETTLEMENT_TOLERANCE
                        ) {
                            customerCreditDao.updateCredit(
                                existing.copy(status = com.example.data.db.CustomerCreditEntity.STATUS_CANCELLED)
                            )
                            cancelled = true
                        }
                    }
                }
                if (cancelled) {
                    _toastEvents.emit("اعتبار دستی انتخاب‌شده لغو شد")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "cancelManualCustomerCredit failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در لغو اعتبار مشتری.")
            }
        }
    }

    /**
     * تسویه و بستن مستقیم هر نوع اعتبار خرید یا بیعانه فعال (بدون نیاز به صدور فاکتور جدید)
     * تا در صورت انصراف مشتری از خرید مجدد یا استرداد وجه/طلا، اعتبار بسته شده و کاربر به بن‌بست نخورد.
     */
    fun settleAndCloseCustomerCredit(
        creditId: Long,
        settlementMethod: String,
        settlementNotes: String = ""
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!ensureDbCompatible()) return@launch
                financialMutex.withLock {
                    db.withTransaction {
                        val existing = customerCreditDao.getCreditById(creditId) ?: return@withTransaction
                        if (existing.status != com.example.data.db.CustomerCreditEntity.STATUS_ACTIVE) {
                            throw InvoiceValidationAbortException("این اعتبار قبلاً تعیین تکلیف شده است")
                        }
                        val nowTs = System.currentTimeMillis()
                        val shamsiDate = PersianFormatters.getCurrentShamsiDate()
                        val cleanMethod = settlementMethod.trim().ifBlank { "MANUAL_CLOSE" }
                        val methodLabel = com.example.data.util.CustomerCreditCalculator.creditSettlementMethodLabel(cleanMethod)
                        val isFixed = com.example.data.util.CustomerCreditCalculator.isFixedTomanCredit(existing)
                        val settledAmount = if (isFixed) {
                            com.example.data.util.CustomerCreditCalculator.creditRemainingAmount(existing)
                        } else {
                            val marketItems = _uiState.value.marketItems
                            val today18k = resolveCurrent18kMarketPrice()
                            com.example.data.util.CustomerCreditCalculator.evaluateActiveCreditValue(
                                credit = existing,
                                today18kPrice = today18k,
                                marketItems = marketItems
                            ).let { if (it > 0L) it else existing.originalAmount }
                        }
                        val cleanNote = settlementNotes.trim()
                        val auditLine = buildString {
                            append("تسویه و بستن مستقیم اعتبار ($shamsiDate | روش: $methodLabel")
                            if (settledAmount > com.example.data.util.InvoicePaymentLogic.SETTLEMENT_TOLERANCE) {
                                append(" | مبلغ مبنا: ${PersianFormatters.formatCurrency(settledAmount)} ت")
                            }
                            if (cleanNote.isNotBlank()) {
                                append(" | شرح: $cleanNote")
                            }
                            append(")")
                        }
                        val updatedNotes = if (existing.notes.isBlank()) auditLine else "${existing.notes}\n$auditLine"

                        customerCreditDao.updateCredit(
                            existing.copy(
                                status = com.example.data.db.CustomerCreditEntity.STATUS_CANCELLED,
                                consumedTimestamp = nowTs,
                                consumedDateShamsi = shamsiDate,
                                revaluedCreditAmount = if (!isFixed && settledAmount > 0L) settledAmount else existing.revaluedCreditAmount,
                                netDifferenceAmount = settledAmount,
                                refundToCustomerMethod = cleanMethod,
                                refundToCustomerInfo = cleanNote,
                                notes = updatedNotes
                            )
                        )
                    }
                }
                _toastEvents.emit("اعتبار مشتری با موفقیت تسویه و بسته شد")
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvoiceValidationAbortException) {
                _toastEvents.emit(e.userMessage)
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "settleAndCloseCustomerCredit failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در تسویه اعتبار مشتری؛ هیچ تغییری ثبت نشد.")
            }
        }
    }

    fun prepareCustomerForNextInvoice(customerName: String, customerPhone: String) {
        val currentState = _uiState.value
        if (currentState.invoiceMode == InvoiceMode.BUY) {
            viewModelScope.launch {
                _toastEvents.emit("فقط در حالت فروش طلا (به مشتری) می‌توان از این اعتبار استفاده کرد")
            }
            return
        }
        val hasItemsReady = currentState.invoiceGoldItems.isNotEmpty()
        _uiState.update { current ->
            current.copy(
                invoiceCustomerNameInput = customerName.trim(),
                invoiceCustomerPhoneInput = customerPhone.trim(),
                suppressAutoCreditForPartialReturn = false,
                isCustomersSheetOpen = false,
                isIssueInvoiceSheetOpen = hasItemsReady
            )
        }
        viewModelScope.launch {
            val msg = if (hasItemsReady) {
                "مشتری «$customerName» برای تسویه با اعتبار خرید انتخاب شد"
            } else {
                "مشتری «$customerName» انتخاب شد؛ قطعه جدید را محاسبه و به فاکتور اضافه کنید"
            }
            _toastEvents.emit(msg)
        }
    }

    fun switchToSellModeAndPrepareCustomerForNextInvoice(customerName: String, customerPhone: String) {
        val currentState = _uiState.value
        if (currentState.invoiceMode == InvoiceMode.BUY && currentState.invoiceGoldItems.isNotEmpty()) {
            viewModelScope.launch {
                _toastEvents.emit("فقط در حالت فروش طلا (به مشتری) می‌توان از این اعتبار استفاده کرد")
            }
            return
        }
        if (currentState.invoiceMode != InvoiceMode.SELL) {
            setInvoiceMode(InvoiceMode.SELL, clearInvoice = false)
        }
        prepareCustomerForNextInvoice(customerName, customerPhone)
    }

    data class BackupDataBundle(
        val customers: List<com.example.data.db.CustomerEntity>,
        val invoices: List<com.example.data.db.SalesInvoiceEntity>,
        val inventory: List<com.example.data.db.GoldItemEntity>,
        val customerCredits: List<com.example.data.db.CustomerCreditEntity> = emptyList(),
        val meltBatches: List<com.example.data.db.MeltBatchEntity> = emptyList(),
        val cheques: List<com.example.data.db.ChequeEntity> = emptyList(),
        val priceAlerts: List<com.example.data.db.PriceAlertEntity> = emptyList(),
        val storeSettings: com.example.data.backup.DataBackupManager.StoreBackupSettings? = null,
        val inventoryPartEvents: List<com.example.data.db.InventoryPartEventEntity> = emptyList()
    )

    /**
     * استخراج کلیه داده‌های فروشگاه (مشتریان، فاکتورها، انبار، تاریخچه انبار، اعتبارات، ذوب و ری‌گیری، چک‌ها، هشدارها و تنظیمات) جهت پشتیبان‌گیری یکپارچه
     */
    suspend fun getAllDataForBackup(): BackupDataBundle {
        return withContext(Dispatchers.IO) {
            if (!ensureDbCompatible()) {
                return@withContext BackupDataBundle(
                    customers = emptyList(),
                    invoices = emptyList(),
                    inventory = emptyList(),
                    customerCredits = emptyList(),
                    meltBatches = emptyList(),
                    cheques = emptyList(),
                    priceAlerts = emptyList(),
                    storeSettings = buildCurrentStoreBackupSettings(),
                    inventoryPartEvents = emptyList()
                )
            }
            val app = getApplication<Application>()
            val customers = customerDao.getAllCustomersList()
            val invoices = salesInvoiceDao.getAllInvoicesList()
            val inventory = inventoryDao.getAllInventoryList()
            val credits = customerCreditDao.getAllCreditsList()
            val meltBatches = meltBatchDao.getAllMeltBatchesList()
            val cheques = chequeDao.getAllChequesList()
            val priceAlerts = priceAlertDao.getAllAlertsList()
            val partEvents = inventoryPartEventDao.getAllEventsList()

            val profile = SellerProfilePreferences.getProfile(app)
            val storeSettings = com.example.data.backup.DataBackupManager.StoreBackupSettings(
                storeName = profile.storeName,
                storePhone = profile.phone,
                storeAddress = profile.address,
                isSellerProfileEnabled = profile.isEnabled,
                isSellerMode = SellerProfilePreferences.isSellerMode(app),
                logoBase64 = SellerProfilePreferences.getLogoBase64(app),
                bankAccounts = SellerProfilePreferences.getBankAccounts(app),
                posDevices = SellerProfilePreferences.getPosDevices(app),
                discountPresets = SellerProfilePreferences.getDiscountPresets(app),
                labelPrintConfig = com.example.data.preferences.LabelPrintPreferences.getConfig(app),
                inventoryCategories = _uiState.value.inventoryCategories
            )

            BackupDataBundle(
                customers = customers,
                invoices = invoices,
                inventory = inventory,
                customerCredits = credits,
                meltBatches = meltBatches,
                cheques = cheques,
                priceAlerts = priceAlerts,
                storeSettings = storeSettings,
                inventoryPartEvents = partEvents
            )
        }
    }

    /**
     * استخراج داده‌های کلیه مشتریان و فاکتورها جهت سازگاری متد قبلی
     */
    suspend fun getAllCustomersAndInvoicesForBackup(): Pair<List<com.example.data.db.CustomerEntity>, List<com.example.data.db.SalesInvoiceEntity>> {
        return withContext(Dispatchers.IO) {
            if (!ensureDbCompatible()) return@withContext Pair(emptyList(), emptyList())
            val customers = customerDao.getAllCustomersList()
            val invoices = salesInvoiceDao.getAllInvoicesList()
            Pair(customers, invoices)
        }
    }

    /**
     * تهیه Snapshot کاملاً سازگار از کل جداول دیتابیس در یک تراکنش واحد همراه با قفل (Pin) هم‌زمان تصاویر
     * تا تغییر یا حذف کالا حین ساخت فایل ZIP نتواند باعث ناقص شدن بکاپ شود.
     */
    suspend fun captureConsistentBackupSnapshot(operationId: String): BackupDataBundle {
        return withContext(Dispatchers.IO) {
            if (!ensureDbCompatible()) {
                return@withContext BackupDataBundle(
                    customers = emptyList(),
                    invoices = emptyList(),
                    inventory = emptyList(),
                    customerCredits = emptyList(),
                    meltBatches = emptyList(),
                    cheques = emptyList(),
                    priceAlerts = emptyList(),
                    storeSettings = buildCurrentStoreBackupSettings()
                )
            }
            val app = getApplication<Application>()
            val snapRows = financialMutex.withLock {
                db.withTransaction {
                    val c = customerDao.getAllCustomersList()
                    val i = salesInvoiceDao.getAllInvoicesList()
                    val inv = inventoryDao.getAllInventoryList()
                    val cr = customerCreditDao.getAllCreditsList()
                    val mb = meltBatchDao.getAllMeltBatchesList()
                    val ch = chequeDao.getAllChequesList()
                    val pa = priceAlertDao.getAllAlertsList()
                    val pe = inventoryPartEventDao.getAllEventsList()
                    val refs = com.example.data.util.ProductImageStorage.collectAllReferencedImageRefs(
                        inventory = inv,
                        invoices = i,
                        customerCredits = cr
                    )
                    // قفل کردن تمام تصاویر ارجاع‌شده پیش از آزادسازی تراکنش و قفل دیتابیس
                    com.example.data.util.ProductImageStorage.pinImagesForBackup(operationId, refs)
                    SnapshotRows(c, i, inv, cr, mb, ch, pa, pe)
                }
            }

            val profile = SellerProfilePreferences.getProfile(app)
            val storeSettings = com.example.data.backup.DataBackupManager.StoreBackupSettings(
                storeName = profile.storeName,
                storePhone = profile.phone,
                storeAddress = profile.address,
                isSellerProfileEnabled = profile.isEnabled,
                isSellerMode = SellerProfilePreferences.isSellerMode(app),
                logoBase64 = SellerProfilePreferences.getLogoBase64(app),
                bankAccounts = SellerProfilePreferences.getBankAccounts(app),
                posDevices = SellerProfilePreferences.getPosDevices(app),
                discountPresets = SellerProfilePreferences.getDiscountPresets(app),
                labelPrintConfig = com.example.data.preferences.LabelPrintPreferences.getConfig(app),
                inventoryCategories = _uiState.value.inventoryCategories
            )

            BackupDataBundle(
                customers = snapRows.customers,
                invoices = snapRows.invoices,
                inventory = snapRows.inventory,
                customerCredits = snapRows.credits,
                meltBatches = snapRows.meltBatches,
                cheques = snapRows.cheques,
                priceAlerts = snapRows.priceAlerts,
                storeSettings = storeSettings,
                inventoryPartEvents = snapRows.partEvents
            )
        }
    }

    private data class SnapshotRows(
        val customers: List<com.example.data.db.CustomerEntity>,
        val invoices: List<com.example.data.db.SalesInvoiceEntity>,
        val inventory: List<com.example.data.db.GoldItemEntity>,
        val credits: List<com.example.data.db.CustomerCreditEntity>,
        val meltBatches: List<com.example.data.db.MeltBatchEntity>,
        val cheques: List<com.example.data.db.ChequeEntity>,
        val priceAlerts: List<com.example.data.db.PriceAlertEntity>,
        val partEvents: List<com.example.data.db.InventoryPartEventEntity> = emptyList()
    )

    private fun buildCurrentStoreBackupSettings(): com.example.data.backup.DataBackupManager.StoreBackupSettings {
        val app = getApplication<Application>()
        val profile = SellerProfilePreferences.getProfile(app)
        return com.example.data.backup.DataBackupManager.StoreBackupSettings(
            storeName = profile.storeName,
            storePhone = profile.phone,
            storeAddress = profile.address,
            isSellerProfileEnabled = profile.isEnabled,
            isSellerMode = SellerProfilePreferences.isSellerMode(app),
            logoBase64 = SellerProfilePreferences.getLogoBase64(app),
            bankAccounts = SellerProfilePreferences.getBankAccounts(app),
            posDevices = SellerProfilePreferences.getPosDevices(app),
            discountPresets = SellerProfilePreferences.getDiscountPresets(app),
            labelPrintConfig = com.example.data.preferences.LabelPrintPreferences.getConfig(app),
            inventoryCategories = _uiState.value.inventoryCategories
        )
    }

    /**
     * بررسی فوق‌سبک وجود داده قابل پشتیبان‌گیری بدون بارگذاری هیچ جدولی در RAM.
     */
    suspend fun hasBackupableData(): Boolean = withContext(Dispatchers.IO) {
        if (!ensureDbCompatible()) return@withContext false
        if (customerDao.getCustomersCount() > 0 ||
            salesInvoiceDao.getInvoicesCount() > 0 ||
            inventoryDao.getInventoryCount() > 0 ||
            customerCreditDao.getCreditsCount() > 0 ||
            meltBatchDao.getMeltBatchesCount() > 0 ||
            chequeDao.getChequesCount() > 0 ||
            priceAlertDao.getAlertsCount() > 0 ||
            inventoryPartEventDao.getEventsCount() > 0
        ) {
            return@withContext true
        }
        val app = getApplication<Application>()
        val profile = SellerProfilePreferences.getProfile(app)
        profile.storeName.isNotBlank() ||
            profile.phone.isNotBlank() ||
            profile.address.isNotBlank() ||
            SellerProfilePreferences.getLogoBase64(app).isNotBlank()
    }

    suspend fun estimateCurrentBackup(): com.example.data.backup.ZipBackupManager.BackupEstimate {
        return withContext(Dispatchers.IO) {
            val app = getApplication<Application>()
            if (!ensureDbCompatible()) {
                return@withContext com.example.data.backup.ZipBackupManager.estimateBackupFromRefs(
                    context = app,
                    referencedRefs = emptySet(),
                    approxRecordsCount = 0
                )
            }
            val totalRecords = inventoryDao.getInventoryCount() +
                salesInvoiceDao.getInvoicesCount() +
                customerCreditDao.getCreditsCount() +
                customerDao.getCustomersCount() +
                chequeDao.getChequesCount() +
                meltBatchDao.getMeltBatchesCount() +
                priceAlertDao.getAlertsCount() +
                inventoryPartEventDao.getEventsCount()
            val refs = com.example.data.util.ProductImageStorage.collectAllReferencedImageRefsFromDb(db)
            com.example.data.backup.ZipBackupManager.estimateBackupFromRefs(
                context = app,
                referencedRefs = refs,
                approxRecordsCount = totalRecords
            )
        }
    }

    @androidx.annotation.VisibleForTesting
    internal var onExportTimingForTest: ((com.example.data.backup.ZipBackupManager.ExportTimingMetrics) -> Unit)? = null

    @androidx.annotation.VisibleForTesting
    internal var onExportPhase2EnteredForTest: (() -> Unit)? = null

    /**
     * تهیه فایل پشتیبان جامع ZIP به‌صورت کاملاً جریانی (Streaming + Paged DB Snapshot) با حداقل زمان قفل `financialMutex`:
     * - فقط شمارش رکوردها، جمع‌آوری ارجاعات تصاویر، پین‌کردن و نگارش جریانی `backup.json` درون قفل تراکنشی دیتابیس انجام می‌شوند.
     * - بلافاصله پس از پایان Snapshot، قفل `financialMutex` و تراکنش SQLite آزاد می‌شوند تا عملیات مالی کاربر مسدود نماند.
     * - اعتبارسنجی تصاویر، هش‌گیری CRC32/SHA-256، حذف تکرار محتوا و بسته‌بندی ZIP کاملاً خارج از قفل و زیر حفاظت `pinImagesForBackup` اجرا می‌شوند.
     */
    suspend fun exportZipBackupToFile(
        outputFile: java.io.File? = null,
        allowIncompleteBackup: Boolean = false,
        onProgress: (com.example.data.backup.ZipBackupManager.BackupProgress) -> Unit = {}
    ): com.example.data.backup.ZipBackupManager.ExportResult = withContext(Dispatchers.IO) {
        if (!ensureDbCompatible()) {
            throw IllegalStateException("نسخه دیتابیس با این نسخه برنامه سازگار نیست.")
        }
        postReadyRecoveryJob?.join()
        val app = getApplication<Application>()
        val opId = "vm_zip_export_${java.util.UUID.randomUUID()}"
        val finalFile = com.example.data.backup.ZipBackupManager.resolveDefaultBackupFile(app, outputFile)
        val workDir = finalFile.parentFile ?: java.io.File(app.cacheDir, "backups").apply { if (!exists()) mkdirs() }
        val storeSettings = buildCurrentStoreBackupSettings()

        val totalStartNs = System.nanoTime()
        var mutexWaitMs = 0L
        var mutexHoldMs = 0L
        var roomTxMs = 0L
        var collectImageRefsMs = 0L
        var writeJsonMs = 0L
        var validateImagesMs = 0L
        var crcShaImagesMs = 0L
        var zipPackageMs = 0L
        var referencedRefs: Set<String> = emptySet()
        var uniqueImagesCount = 0

        var snapshot: com.example.data.backup.ZipBackupManager.JsonSnapshotResult? = null
        var preparedBundle: com.example.data.backup.ZipBackupManager.PreparedExportBundle? = null
        try {
            val tBeforeLockNs = System.nanoTime()
            val lockedResult = financialMutex.withLock {
                val tLockAcquiredNs = System.nanoTime()
                mutexWaitMs = (tLockAcquiredNs - tBeforeLockNs) / 1_000_000L
                val tTxStartNs = System.nanoTime()
                val txOut = db.withTransaction {
                    val customersCount = customerDao.getCustomersCount()
                    val invoicesCount = salesInvoiceDao.getInvoicesCount()
                    val inventoryCount = inventoryDao.getInventoryCount()
                    val creditsCount = customerCreditDao.getCreditsCount()
                    val meltBatchesCount = meltBatchDao.getMeltBatchesCount()
                    val chequesCount = chequeDao.getChequesCount()
                    val priceAlertsCount = priceAlertDao.getAlertsCount()
                    val inventoryPartEventsCount = inventoryPartEventDao.getEventsCount()

                    val tCollectStartNs = System.nanoTime()
                    val refs = com.example.data.util.ProductImageStorage.collectAllReferencedImageRefsFromDb(db)
                    collectImageRefsMs = (System.nanoTime() - tCollectStartNs) / 1_000_000L
                    // قفل کردن تمام تصاویر ارجاع‌شده پیش از آزادسازی تراکنش و قفل دیتابیس
                    com.example.data.util.ProductImageStorage.pinImagesForBackup(opId, refs)

                    val pagedSource = com.example.data.backup.BackupJsonStreamWriter.PagedDatabaseBackupSource(
                        db = db,
                        customersCount = customersCount,
                        invoicesCount = invoicesCount,
                        inventoryCount = inventoryCount,
                        customerCreditsCount = creditsCount,
                        meltBatchesCount = meltBatchesCount,
                        chequesCount = chequesCount,
                        priceAlertsCount = priceAlertsCount,
                        storeSettings = storeSettings,
                        inventoryPartEventsCount = inventoryPartEventsCount
                    )
                    val snap = com.example.data.backup.ZipBackupManager.writeJsonSnapshotPhase(
                        source = pagedSource,
                        workDir = workDir,
                        onProgress = onProgress
                    )
                    Pair(refs, snap)
                }
                val tTxEndNs = System.nanoTime()
                roomTxMs = (tTxEndNs - tTxStartNs) / 1_000_000L
                mutexHoldMs = (tTxEndNs - tLockAcquiredNs) / 1_000_000L
                txOut
            }
            referencedRefs = lockedResult.first
            snapshot = lockedResult.second
            writeJsonMs = snapshot.writeJsonMs

            onExportPhase2EnteredForTest?.invoke()

            preparedBundle = com.example.data.backup.ZipBackupManager.finalizeExportBundleWithImagesPhase(
                context = app,
                snapshot = snapshot,
                referencedRefs = referencedRefs,
                workDir = workDir,
                allowIncompleteBackup = allowIncompleteBackup,
                onProgress = onProgress,
                onImageStageMetrics = { valMs, hashMs, uniqCount, rewriteMs ->
                    validateImagesMs = valMs
                    crcShaImagesMs = hashMs
                    uniqueImagesCount = uniqCount
                    writeJsonMs += rewriteMs
                }
            )

            val result = com.example.data.backup.ZipBackupManager.packagePreparedBundleToZip(
                bundle = preparedBundle,
                finalFile = finalFile,
                onProgress = onProgress,
                onZipPackageMetrics = { zipMs -> zipPackageMs = zipMs }
            )
            val totalExportMs = (System.nanoTime() - totalStartNs) / 1_000_000L
            onExportTimingForTest?.invoke(
                com.example.data.backup.ZipBackupManager.ExportTimingMetrics(
                    mutexWaitMs = mutexWaitMs,
                    mutexHoldMs = mutexHoldMs,
                    roomTxMs = roomTxMs,
                    collectImageRefsMs = collectImageRefsMs,
                    writeJsonMs = writeJsonMs,
                    validateImagesMs = validateImagesMs,
                    crcShaImagesMs = crcShaImagesMs,
                    zipPackageMs = zipPackageMs,
                    totalExportMs = totalExportMs,
                    referencedRefsCount = referencedRefs.size,
                    uniqueImagesCount = uniqueImagesCount
                )
            )
            result
        } finally {
            preparedBundle?.cleanupTempFile()
            snapshot?.cleanupTempFile()
            com.example.data.util.ProductImageStorage.unpinImagesForBackup(opId)
        }
    }

    enum class RestorePhase {
        BEFORE_COMMIT,
        COMMITTING_DB,
        AFTER_COMMIT
    }

    @androidx.annotation.VisibleForTesting
    internal var onBeforeRestoreDbCommitForTest: (() -> Unit)? = null

    @androidx.annotation.VisibleForTesting
    internal var onAfterRestoreCommitForTest: (() -> Unit)? = null

    @androidx.annotation.VisibleForTesting
    internal var onAfterImageTransferIndexForTest: ((Int, String) -> Unit)? = null

    @androidx.annotation.VisibleForTesting
    internal var onDuringPostCommitForTest: (suspend () -> Unit)? = null

    @androidx.annotation.VisibleForTesting
    internal var onJustBeforeRoomTransactionCommitForTest: (suspend () -> Unit)? = null

    @androidx.annotation.VisibleForTesting
    internal var onRightAfterRoomTransactionCommitForTest: (suspend () -> Unit)? = null

    /**
     * بازیابی جریانی (Disk-Staged Batched Streaming Restore) از روی یک [ZipBackupManager.InspectedBackup]
     * بدون بارگذاری کل `BackupPayload` در RAM (پشتیبانی کامل از ZIP و JSON قدیمی در هر دو حالت Replace و Merge).
     */
    fun restoreInspectedBackup(
        inspected: com.example.data.backup.ZipBackupManager.InspectedBackup,
        replaceExisting: Boolean,
        onProgress: (com.example.data.backup.ZipBackupManager.BackupProgress) -> Unit = {},
        onPhaseChange: (RestorePhase) -> Unit = {},
        onComplete: (Boolean, String) -> Unit
    ): kotlinx.coroutines.Job {
        val stagedFile = inspected.stagedBackupJsonFile
        val zipBackup = inspected as? com.example.data.backup.ZipBackupManager.InspectedBackup.ZipBackup
        return launchRestoreInternal(
            stagedBackupJsonFile = stagedFile,
            payloadFallback = if (stagedFile == null) inspected.payload else null,
            storeSettings = inspected.summary.storeSettings,
            expectedTotalRecords = inspected.summary.totalRecords,
            replaceExisting = replaceExisting,
            stagedZipBackup = zipBackup,
            inspectedToCleanup = inspected,
            onProgress = onProgress,
            onPhaseChange = onPhaseChange,
            onComplete = onComplete
        )
    }

    /**
     * بازیابی کامل و یکپارچه تمامی داده‌ها از فایل پشتیبان (ZIP یا JSON قدیمی) همراه با نگاشت دقیق شناسه‌های رابطه‌ای،
     * اجرای تک‌مسیره (Single-Flight)، ثبت ژورنال پیش از انتقال تصاویر، محافظت هم‌زمان و تفکیک کامل لغو پیش و پس از Commit.
     */
    fun restoreBackup(
        payload: com.example.data.backup.DataBackupManager.BackupPayload,
        replaceExisting: Boolean,
        stagedZipBackup: com.example.data.backup.ZipBackupManager.InspectedBackup.ZipBackup? = null,
        onProgress: (com.example.data.backup.ZipBackupManager.BackupProgress) -> Unit = {},
        onPhaseChange: (RestorePhase) -> Unit = {},
        onComplete: (Boolean, String) -> Unit
    ): kotlinx.coroutines.Job {
        val totalRecords = payload.customers.size +
            payload.invoices.size +
            payload.inventory.size +
            payload.customerCredits.size +
            payload.meltBatches.size +
            payload.cheques.size +
            payload.priceAlerts.size
        return launchRestoreInternal(
            stagedBackupJsonFile = null,
            payloadFallback = payload,
            storeSettings = payload.storeSettings,
            expectedTotalRecords = totalRecords,
            replaceExisting = replaceExisting,
            stagedZipBackup = stagedZipBackup,
            inspectedToCleanup = stagedZipBackup,
            onProgress = onProgress,
            onPhaseChange = onPhaseChange,
            onComplete = onComplete
        )
    }

    private fun launchRestoreInternal(
        stagedBackupJsonFile: java.io.File?,
        payloadFallback: com.example.data.backup.DataBackupManager.BackupPayload?,
        storeSettings: com.example.data.backup.DataBackupManager.StoreBackupSettings?,
        expectedTotalRecords: Int,
        replaceExisting: Boolean,
        stagedZipBackup: com.example.data.backup.ZipBackupManager.InspectedBackup.ZipBackup?,
        inspectedToCleanup: com.example.data.backup.ZipBackupManager.InspectedBackup?,
        onProgress: (com.example.data.backup.ZipBackupManager.BackupProgress) -> Unit,
        onPhaseChange: (RestorePhase) -> Unit,
        onComplete: (Boolean, String) -> Unit
    ): kotlinx.coroutines.Job {
        return viewModelScope.launch(Dispatchers.IO) {
            if (!ensureDbCompatible()) {
                val incompatibleMsg = "⛔ نسخه دیتابیس با این نسخه برنامه سازگار نیست."
                withContext(Dispatchers.Main) {
                    onComplete(false, incompatibleMsg)
                }
                return@launch
            }
            postReadyRecoveryJob?.join()
            val context = getApplication<Application>()
            val restoreOpId = "restore_${java.util.UUID.randomUUID()}"
            if (!com.example.data.util.ProductImageStorage.tryAcquireRestoreSlot(restoreOpId)) {
                val busyMsg = "⛔ عملیات بازیابی دیگری در حال اجرا است؛ لطفاً تا پایان کامل آن صبر کنید."
                _toastEvents.emit(busyMsg)
                withContext(Dispatchers.Main) {
                    onComplete(false, busyMsg)
                }
                return@launch
            }
            val restoreCoroutineJob = coroutineContext[kotlinx.coroutines.Job]
            val newlyAddedImageRefs = mutableListOf<String>()
            var plannedCanonicalRefs: List<String> = emptyList()
            var dbCommitted = false
            var postCommitSweepDone = !replaceExisting || stagedZipBackup == null
            var finalOutcome: Pair<Boolean, String>? = null
            try {
                onPhaseChange(RestorePhase.BEFORE_COMMIT)

                val commitResult = try {
                    onProgress(
                        com.example.data.backup.ZipBackupManager.BackupProgress(
                            "اعتبارسنجی نهایی اطلاعات مالی و ساختار پشتیبان...",
                            10
                        )
                    )
                    val expectedJsonSize: Long?
                    val expectedJsonSha256: String?
                    if (stagedBackupJsonFile != null) {
                        if (!stagedBackupJsonFile.exists() || !stagedBackupJsonFile.isFile) {
                            throw IllegalArgumentException("فایل موقت داده‌های مالی (backup.json) پیش از بازیابی حذف شده است؛ لطفاً فایل پشتیبان را دوباره انتخاب کنید.")
                        }
                        when {
                            stagedZipBackup != null -> {
                                expectedJsonSize = stagedZipBackup.manifest.backupJsonSize
                                expectedJsonSha256 = stagedZipBackup.manifest.backupJsonSha256
                            }
                            inspectedToCleanup is com.example.data.backup.ZipBackupManager.InspectedBackup.LegacyJsonBackup -> {
                                expectedJsonSize = inspectedToCleanup.backupJsonSize
                                expectedJsonSha256 = inspectedToCleanup.backupJsonSha256
                            }
                            else -> {
                                throw IllegalArgumentException("مشخصات امنیتی و امضای SHA-256 فایل پشتیبان در دسترس نیست؛ لطفاً فایل پشتیبان را دوباره انتخاب کنید.")
                            }
                        }
                        com.example.data.backup.ZipBackupManager.verifyFileSizeAndSha256Streaming(
                            file = stagedBackupJsonFile,
                            expectedSize = expectedJsonSize,
                            expectedSha256 = expectedJsonSha256,
                            entryLabel = "backup.json"
                        )
                    } else if (payloadFallback != null) {
                        expectedJsonSize = null
                        expectedJsonSha256 = null
                        com.example.data.backup.DataBackupManager.validateBackupPayload(
                            payload = payloadFallback,
                            strictReferentialIntegrity = replaceExisting
                        )
                    } else {
                        throw IllegalArgumentException("داده معتبری برای بازیابی در دسترس نیست.")
                    }

                    // مرحله ۱ (در بکاپ ZIP): ثبت فهرست کامل تصاویر برنامه‌ریزی‌شده در ژورنال + محافظت موقت پیش از انتقال اولین تصویر
                    if (stagedZipBackup != null) {
                        val entries = stagedZipBackup.manifest.images
                        plannedCanonicalRefs = entries
                            .mapNotNull { com.example.data.util.ProductImageStorage.normalizeToCanonicalRef(it.path) }
                            .distinct()
                        if (plannedCanonicalRefs.isNotEmpty()) {
                            com.example.data.util.ProductImageStorage.protectImages(restoreOpId, plannedCanonicalRefs)
                        }
                        com.example.data.util.ProductImageStorage.writeRestoreJournal(
                            context = context,
                            operationId = restoreOpId,
                            state = com.example.data.util.ProductImageStorage.JOURNAL_STATE_STAGING,
                            addedCanonicalRefs = emptyList(),
                            plannedCanonicalRefs = plannedCanonicalRefs,
                            replaceExisting = replaceExisting
                        )
                        entries.forEachIndexed { idx, imgMeta ->
                            coroutineContext.ensureActive()
                            val stagedFile = stagedZipBackup.stagedImageFilesByPath[imgMeta.path]
                                ?: throw IllegalArgumentException("فایل موقت تصویر «${imgMeta.fileName}» یافت نشد.")
                            if (!stagedFile.exists()) {
                                throw IllegalArgumentException("فایل موقت تصویر «${imgMeta.fileName}» پیش از تکمیل بازیابی حذف شده است.")
                            }
                            val (canonicalRef, wasNew) = com.example.data.util.ProductImageStorage.commitStagedImageFile(
                                context = context,
                                stagedFile = stagedFile,
                                expectedSha256 = imgMeta.sha256
                            )
                            if (wasNew) {
                                newlyAddedImageRefs.add(canonicalRef)
                            }
                            onAfterImageTransferIndexForTest?.invoke(idx, canonicalRef)
                            if (entries.isNotEmpty() && (idx % 25 == 0 || idx == entries.lastIndex)) {
                                val pct = 15 + ((idx + 1) * 35 / entries.size)
                                onProgress(
                                    com.example.data.backup.ZipBackupManager.BackupProgress(
                                        "آماده‌سازی تصاویر (${idx + 1}/${entries.size})...",
                                        pct,
                                        idx + 1,
                                        entries.size
                                    )
                                )
                            }
                        }
                        com.example.data.util.ProductImageStorage.writeRestoreJournal(
                            context = context,
                            operationId = restoreOpId,
                            state = com.example.data.util.ProductImageStorage.JOURNAL_STATE_COMMITTING,
                            addedCanonicalRefs = newlyAddedImageRefs,
                            plannedCanonicalRefs = plannedCanonicalRefs,
                            replaceExisting = replaceExisting
                        )
                    }

                    coroutineContext.ensureActive()
                    onPhaseChange(RestorePhase.COMMITTING_DB)
                    onProgress(
                        com.example.data.backup.ZipBackupManager.BackupProgress(
                            "ثبت اتمی و جریانی اطلاعات در پایگاه داده...",
                            55
                        )
                    )
                    onBeforeRestoreDbCommitForTest?.invoke()

                    financialMutex.withLock {
                        coroutineContext.ensureActive()
                        // اجرای تراکنش SQLite زیر NonCancellable همراه با کنترل صریح restoreCoroutineJob.ensureActive()
                        // در هر دسته و درست پیش از Commit، تا اگر لغو پیش از Commit رسید تراکنش Rollback شود و اگر بعد از Commit
                        // رسید، بازگشت از withTransaction هرگز خطای کاذب پیش‌از-Commit تولید نکند.
                        withContext(kotlinx.coroutines.NonCancellable) {
                            com.example.data.backup.StreamingBackupRestoreEngine.executeRestoreTransaction(
                                db = db,
                                replaceExisting = replaceExisting,
                                stagedBackupJsonFile = stagedBackupJsonFile,
                                payloadFallback = payloadFallback,
                                expectedTotalRecords = expectedTotalRecords,
                                restoreCoroutineJob = restoreCoroutineJob,
                                expectedJsonSize = expectedJsonSize,
                                expectedJsonSha256 = expectedJsonSha256,
                                onJustBeforeCommit = onJustBeforeRoomTransactionCommitForTest,
                                onProgress = onProgress
                            ).also {
                                // تنها زمانی به این خط می‌رسیم که SQLite COMMIT با موفقیت قطعی انجام شده است
                                dbCommitted = true
                                onRightAfterRoomTransactionCommitForTest?.invoke()
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    // لغو پیش از Commit دیتابیس: پاک‌سازی امن فایل‌های جدیدِ بی‌ارجاع بدون آسیب به داده‌ها و تصاویر فعلی
                    withContext(kotlinx.coroutines.NonCancellable) {
                        com.example.data.util.ProductImageStorage.unprotectImages(restoreOpId)
                        val cleanupCandidates = (newlyAddedImageRefs + plannedCanonicalRefs).distinct()
                        if (cleanupCandidates.isNotEmpty()) {
                            runCatching {
                                com.example.data.util.ProductImageStorage.deleteImagesIfUnreferenced(
                                    context = context,
                                    db = db,
                                    candidateRefs = cleanupCandidates,
                                    dbLock = financialMutex
                                )
                            }
                        }
                        com.example.data.util.ProductImageStorage.clearRestoreJournal(context)
                        inspectedToCleanup?.cleanupStaging()
                        finalOutcome = false to "عملیات بازیابی پیش از ثبت نهایی لغو شد؛ داده‌ها و تصاویر فعلی بدون تغییر باقی ماندند."
                    }
                    throw e
                } catch (e: IllegalArgumentException) {
                    com.example.data.util.ProductImageStorage.unprotectImages(restoreOpId)
                    val cleanupCandidates = (newlyAddedImageRefs + plannedCanonicalRefs).distinct()
                    if (cleanupCandidates.isNotEmpty()) {
                        runCatching {
                            com.example.data.util.ProductImageStorage.deleteImagesIfUnreferenced(
                                context = context,
                                db = db,
                                candidateRefs = cleanupCandidates,
                                dbLock = financialMutex
                            )
                        }
                    }
                    com.example.data.util.ProductImageStorage.clearRestoreJournal(context)
                    inspectedToCleanup?.cleanupStaging()
                    val err = "⛔ ${e.message ?: "ساختار فایل پشتیبان نامعتبر است."}"
                    _toastEvents.emit(err)
                    finalOutcome = false to err
                    return@launch
                } catch (e: Exception) {
                    Log.e("GoldCalculatorViewModel", "restoreBackup DB transaction failed: ${e::class.java.simpleName}")
                    com.example.data.util.ProductImageStorage.unprotectImages(restoreOpId)
                    val cleanupCandidates = (newlyAddedImageRefs + plannedCanonicalRefs).distinct()
                    if (cleanupCandidates.isNotEmpty()) {
                        runCatching {
                            com.example.data.util.ProductImageStorage.deleteImagesIfUnreferenced(
                                context = context,
                                db = db,
                                candidateRefs = cleanupCandidates,
                                dbLock = financialMutex
                            )
                        }
                    }
                    com.example.data.util.ProductImageStorage.clearRestoreJournal(context)
                    inspectedToCleanup?.cleanupStaging()
                    val err = "⛔ خطا در بازیابی اطلاعات؛ داده‌ها و تصاویر فعلی بدون تغییر باقی ماندند."
                    _toastEvents.emit(err)
                    finalOutcome = false to err
                    return@launch
                }

                // تراکنش دیتابیس با موفقیت قطعی Commit شد
                dbCommitted = true
                com.example.data.util.ProductImageStorage.unprotectImages(restoreOpId)
                onPhaseChange(RestorePhase.AFTER_COMMIT)

                // ثبت وضعیت COMMITTED در ژورنال پیش از پاک‌سازی تصاویر قدیمی و عملیات جانبی (تحت NonCancellable)
                if (stagedZipBackup != null) {
                    withContext(kotlinx.coroutines.NonCancellable) {
                        runCatching {
                            com.example.data.util.ProductImageStorage.writeRestoreJournal(
                                context = context,
                                operationId = restoreOpId,
                                state = com.example.data.util.ProductImageStorage.JOURNAL_STATE_COMMITTED,
                                addedCanonicalRefs = newlyAddedImageRefs,
                                plannedCanonicalRefs = plannedCanonicalRefs,
                                replaceExisting = replaceExisting
                            )
                        }
                    }
                }

                // عملیات جانبی (هشدارها، چک‌ها، SharedPreferences، پاک‌سازی تصاویر بی‌ارجاع و بازسازی Thumbnail) صرفاً پس از موفقیت قطعی تراکنش
                try {
                    onAfterRestoreCommitForTest?.invoke()
                    onDuringPostCommitForTest?.invoke()
                    coroutineContext.ensureActive()
                    if (replaceExisting) {
                        _uiState.update {
                            it.copy(
                                invoiceGoldItems = emptyList(),
                                scannedBarcode = null,
                                outOfStockAlertMessage = null
                            )
                        }
                    }

                    commitResult.invoiceIdsToCancelAlarms.forEach { oldInvId ->
                        com.example.data.alert.InvoiceReminderNotificationHelper.cancelDueAlarms(context, oldInvId)
                    }
                    commitResult.chequeIdsToCancelAlarms.forEach { oldChId ->
                        ChequeReminderManager.cancelChequeAlarms(context, oldChId)
                    }
                    commitResult.chequesToSchedule.forEach { insertedCheque ->
                        ChequeReminderManager.scheduleChequeAlarms(context, insertedCheque)
                    }

                    if (commitResult.hasActiveAlerts) {
                        com.example.data.alert.PriceAlertManager.scheduleNextCheck(context)
                        com.example.data.alert.PriceAlertManager.checkAlertsNow(context)
                    } else {
                        com.example.data.alert.PriceAlertManager.cancelSchedule(context)
                    }

                    commitResult.activeUnsettledInvoices.forEach { inv ->
                        if (!inv.isVoided && !inv.isSettled && inv.hasDueReminder && inv.dueDateShamsi.isNotBlank()) {
                            com.example.data.alert.InvoiceReminderNotificationHelper.scheduleDueAlarms(context, inv)
                        }
                    }

                    // بازیابی تنظیمات فروشگاه، لوگو، حساب‌های بانکی، کارتخوان‌ها، تخفیف‌ها، چاپ لیبل و دسته‌بندی‌ها
                    var settingsRestored = false
                    storeSettings?.let { s: com.example.data.backup.DataBackupManager.StoreBackupSettings ->
                        settingsRestored = true
                        if (replaceExisting) {
                            SellerProfilePreferences.saveProfile(
                                context = context,
                                storeName = s.storeName,
                                phone = s.storePhone,
                                address = s.storeAddress,
                                isEnabled = s.isSellerProfileEnabled
                            )
                            SellerProfilePreferences.setSellerMode(context, s.isSellerMode)
                            if (s.logoBase64.isNotBlank()) {
                                SellerProfilePreferences.saveLogoFromBase64(context, s.logoBase64)
                            } else {
                                SellerProfilePreferences.removeLogo(context)
                            }
                            SellerProfilePreferences.saveBankAccounts(context, s.bankAccounts)
                            SellerProfilePreferences.savePosDevices(context, s.posDevices)
                            if (s.discountPresets.isNotEmpty()) {
                                SellerProfilePreferences.saveDiscountPresets(context, s.discountPresets)
                            }
                            s.labelPrintConfig?.let { lp ->
                                com.example.data.preferences.LabelPrintPreferences.saveConfig(context, lp)
                            }
                            if (s.inventoryCategories.isNotEmpty()) {
                                _uiState.update { it.copy(inventoryCategories = s.inventoryCategories) }
                                saveInventoryCategories(s.inventoryCategories)
                            }
                        } else {
                            val curProfile = SellerProfilePreferences.getProfile(context)
                            SellerProfilePreferences.saveProfile(
                                context = context,
                                storeName = curProfile.storeName.ifBlank { s.storeName },
                                phone = curProfile.phone.ifBlank { s.storePhone },
                                address = curProfile.address.ifBlank { s.storeAddress },
                                isEnabled = curProfile.isEnabled
                            )
                            if (curProfile.logoPath.isNullOrBlank() && s.logoBase64.isNotBlank()) {
                                SellerProfilePreferences.saveLogoFromBase64(context, s.logoBase64)
                            }

                            val curBanks = SellerProfilePreferences.getBankAccounts(context)
                            val bankKeys = curBanks.map {
                                "${it.bankName.trim()}|${it.effectiveAccountNumber}|${it.effectiveCardNumber}|${it.effectiveShabaNumber}"
                            }.toSet()
                            val mergedBanks = curBanks + s.bankAccounts.filter {
                                "${it.bankName.trim()}|${it.effectiveAccountNumber}|${it.effectiveCardNumber}|${it.effectiveShabaNumber}" !in bankKeys
                            }
                            if (mergedBanks.size > curBanks.size) {
                                SellerProfilePreferences.saveBankAccounts(context, mergedBanks)
                            }

                            val curPos = SellerProfilePreferences.getPosDevices(context)
                            val posKeys = curPos.map { "${it.name.trim()}|${it.terminalNumber.trim()}" }.toSet()
                            val mergedPos = curPos + s.posDevices.filter {
                                "${it.name.trim()}|${it.terminalNumber.trim()}" !in posKeys
                            }
                            if (mergedPos.size > curPos.size) {
                                SellerProfilePreferences.savePosDevices(context, mergedPos)
                            }

                            if (s.discountPresets.isNotEmpty()) {
                                val mergedDiscounts = (SellerProfilePreferences.getDiscountPresets(context) + s.discountPresets)
                                    .filter { it > 0.0 }
                                    .distinct()
                                    .sorted()
                                SellerProfilePreferences.saveDiscountPresets(context, mergedDiscounts)
                            }

                            val lpPrefs = context.getSharedPreferences("gold_label_print_prefs", android.content.Context.MODE_PRIVATE)
                            if (!lpPrefs.contains("label_type") && s.labelPrintConfig != null) {
                                com.example.data.preferences.LabelPrintPreferences.saveConfig(context, s.labelPrintConfig)
                            }

                            if (s.inventoryCategories.isNotEmpty()) {
                                val mergedCats = (_uiState.value.inventoryCategories + s.inventoryCategories)
                                    .map { it.trim() }
                                    .filter { it.isNotBlank() }
                                    .distinct()
                                _uiState.update { it.copy(inventoryCategories = mergedCats) }
                                saveInventoryCategories(mergedCats)
                            }
                        }
                        loadAppearanceSettingsIo(context)
                    }

                    // پاک‌سازی تصاویر بدون ارجاع پس از Commit موفق (در حالت جایگزینی) + پاک‌سازی کش Coil + بازسازی Thumbnailها
                    var restoredImagesCount = 0
                    if (stagedZipBackup != null) {
                        onProgress(
                            com.example.data.backup.ZipBackupManager.BackupProgress(
                                "پاک‌سازی فایل‌های موقت و بازسازی تصاویر بندانگشتی...",
                                78
                            )
                        )
                        if (replaceExisting) {
                            runCatching {
                                com.example.data.util.ProductImageStorage.sweepUnreferencedImages(
                                    context = context,
                                    db = db,
                                    dbLock = financialMutex
                                )
                            }
                        }
                        postCommitSweepDone = true
                        runCatching {
                            coil.Coil.imageLoader(context).memoryCache?.clear()
                        }
                        val imagePathsToThumb = stagedZipBackup.manifest.images.map { it.path }
                        restoredImagesCount = imagePathsToThumb.size
                        imagePathsToThumb.forEachIndexed { idx, imgPath ->
                            coroutineContext.ensureActive()
                            com.example.data.util.ProductImageStorage.ensureThumbnailExists(context, imgPath)
                            if (imagePathsToThumb.isNotEmpty() && (idx % 25 == 0 || idx == imagePathsToThumb.lastIndex)) {
                                val pct = 80 + ((idx + 1) * 18 / imagePathsToThumb.size)
                                onProgress(
                                    com.example.data.backup.ZipBackupManager.BackupProgress(
                                        "بازسازی تصاویر بندانگشتی (${idx + 1}/${imagePathsToThumb.size})...",
                                        pct,
                                        idx + 1,
                                        imagePathsToThumb.size
                                    )
                                )
                            }
                        }
                        com.example.data.util.ProductImageStorage.clearRestoreJournal(context)
                    }
                    inspectedToCleanup?.cleanupStaging()

                    val summaryParts = buildList {
                        if (commitResult.restoredCustomersCount > 0 || replaceExisting) {
                            add("${PersianFormatters.toPersianDigits(commitResult.restoredCustomersCount.toString())} مشتری")
                        }
                        if (commitResult.restoredInvoicesCount > 0 || replaceExisting) {
                            add("${PersianFormatters.toPersianDigits(commitResult.restoredInvoicesCount.toString())} فاکتور")
                        }
                        if (commitResult.restoredInventoryCount > 0 || replaceExisting) {
                            add("${PersianFormatters.toPersianDigits(commitResult.restoredInventoryCount.toString())} قلم انبار")
                        }
                        if (restoredImagesCount > 0) {
                            add("${PersianFormatters.toPersianDigits(restoredImagesCount.toString())} تصویر کالا")
                        }
                        if (commitResult.restoredCreditsCount > 0) {
                            add("${PersianFormatters.toPersianDigits(commitResult.restoredCreditsCount.toString())} اعتبار خرید")
                        }
                        if (commitResult.restoredMeltBatchesCount > 0) {
                            add("${PersianFormatters.toPersianDigits(commitResult.restoredMeltBatchesCount.toString())} سند ذوب")
                        }
                        if (commitResult.restoredChequesCount > 0) {
                            add("${PersianFormatters.toPersianDigits(commitResult.restoredChequesCount.toString())} چک")
                        }
                        if (commitResult.restoredAlertsCount > 0) {
                            add("${PersianFormatters.toPersianDigits(commitResult.restoredAlertsCount.toString())} هشدار قیمت")
                        }
                        if (commitResult.restoredInventoryPartEventsCount > 0) {
                            add("${PersianFormatters.toPersianDigits(commitResult.restoredInventoryPartEventsCount.toString())} رویداد تاریخچه انبار")
                        }
                        if (settingsRestored) {
                            add("تنظیمات فروشگاه و لیبل")
                        }
                    }
                    val msg = if (summaryParts.isNotEmpty()) {
                        "بازیابی با موفقیت انجام شد: ${summaryParts.joinToString("، ")}"
                    } else {
                        "فایل پشتیبان با موفقیت بررسی و با اطلاعات فعلی همگام‌سازی شد."
                    }
                    onProgress(com.example.data.backup.ZipBackupManager.BackupProgress("بازیابی با موفقیت تکمیل شد.", 100))
                    _toastEvents.emit(msg)
                    finalOutcome = true to msg
                } catch (e: CancellationException) {
                    // دیتابیس و تصاویر اصلی قبلاً با موفقیت Commit شده‌اند؛ هرگز نباید پیام «بدون تغییر» نمایش داده شود
                    withContext(kotlinx.coroutines.NonCancellable) {
                        inspectedToCleanup?.cleanupStaging()
                        if (postCommitSweepDone) {
                            com.example.data.util.ProductImageStorage.clearRestoreJournal(context)
                        }
                        val postCommitCancelMsg =
                            "✅ بازیابی اصلی اطلاعات و تصاویر با موفقیت ثبت شد، اما عملیات جانبی پس از بازیابی (تنظیمات یا بازسازی تصاویر بندانگشتی) لغو شد."
                        _toastEvents.emit(postCommitCancelMsg)
                        finalOutcome = true to postCommitCancelMsg
                    }
                    throw e
                } catch (e: Exception) {
                    Log.e("GoldCalculatorViewModel", "restoreBackup post-commit side effects failed: ${e::class.java.simpleName}")
                    inspectedToCleanup?.cleanupStaging()
                    if (postCommitSweepDone) {
                        com.example.data.util.ProductImageStorage.clearRestoreJournal(context)
                    }
                    val partialErr = "⚠️ اطلاعات دیتابیس با موفقیت بازیابی و ثبت شد، اما در اجرای عملیات جانبی پس از بازیابی (تنظیمات فروشگاه یا زمان‌بندی هشدارها) خطا رخ داد."
                    _toastEvents.emit(partialErr)
                    finalOutcome = false to partialErr
                }
            } finally {
                com.example.data.util.ProductImageStorage.unprotectImages(restoreOpId)
                com.example.data.util.ProductImageStorage.releaseRestoreSlot(restoreOpId)
                finalOutcome?.let { (ok, message) ->
                    withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) {
                        onComplete(ok, message)
                    }
                }
            }
        }
    }

    fun updateSellerProfile(
        storeName: String,
        phone: String,
        address: String,
        isEnabled: Boolean,
        showToast: Boolean = false
    ) {
        val app = getApplication<Application>()
        SellerProfilePreferences.saveProfile(app, storeName, phone, address, isEnabled)
        val profile = SellerProfilePreferences.getProfile(app)
        _uiState.update {
            it.copy(
                sellerStoreName = profile.storeName,
                sellerPhone = profile.phone,
                sellerAddress = profile.address,
                isSellerProfileEnabled = profile.isEnabled,
                sellerLogoPath = profile.logoPath
            )
        }
        if (showToast) {
            viewModelScope.launch {
                _toastEvents.emit("مشخصات فروشگاه برای فاکتور ذخیره شد")
            }
        }
    }

    fun updateSellerLogo(uri: android.net.Uri) {
        val app = getApplication<Application>()
        val path = SellerProfilePreferences.saveLogoFromUri(app, uri)
        if (path != null) {
            _uiState.update { it.copy(sellerLogoPath = path) }
            viewModelScope.launch {
                _toastEvents.emit("لوگوی فروشگاه با موفقیت ذخیره شد")
            }
        } else {
            viewModelScope.launch {
                _toastEvents.emit("خطا در بارگذاری تصویر لوگو")
            }
        }
    }

    fun removeSellerLogo() {
        val app = getApplication<Application>()
        SellerProfilePreferences.removeLogo(app)
        _uiState.update { it.copy(sellerLogoPath = null) }
        viewModelScope.launch {
            _toastEvents.emit("لوگوی فروشگاه حذف شد")
        }
    }

    fun toggleWalletBiometric(enabled: Boolean) {
        val app = getApplication<Application>()
        BiometricSecurityManager.setWalletLockEnabled(app, enabled)
        _uiState.update { it.copy(isWalletBiometricEnabled = enabled) }
    }

    fun toggleDarkTheme(isDark: Boolean) {
        val app = getApplication<Application>()
        AppearancePreferences.setDarkTheme(app, isDark)
        _uiState.update { it.copy(isDarkTheme = isDark) }
    }

    fun toggleGlassCards(enabled: Boolean) {
        val app = getApplication<Application>()
        AppearancePreferences.setGlassCards(app, enabled)
        _uiState.update { it.copy(isGlassCardsEnabled = enabled) }
    }

    fun toggleShowMarketItemIllustrations(show: Boolean) {
        val app = getApplication<Application>()
        AppearancePreferences.setShowMarketItemIllustrations(app, show)
        _uiState.update { it.copy(isShowMarketItemIllustrations = show) }
    }

    fun selectWallpaperPreset(presetId: String) {
        val app = getApplication<Application>()
        AppearancePreferences.setWallpaperPreset(app, presetId)
        _uiState.update { it.copy(wallpaperPresetId = presetId) }
    }

    fun setCustomWallpaper(uri: String?) {
        val app = getApplication<Application>()
        AppearancePreferences.setCustomWallpaperUri(app, uri)
        _uiState.update {
            it.copy(
                customWallpaperUri = uri,
                wallpaperPresetId = if (uri != null) "custom_photo" else "default"
            )
        }
        if (uri != null) {
            AppearancePreferences.setWallpaperPreset(app, "custom_photo")
        }
    }

    fun setYieldCalculatorSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isYieldCalculatorOpen = open) }
    }

    fun setChequeManagementSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isChequeManagementOpen = open) }
        syncExternalBarcodeRouting()
    }

    fun addCheque(cheque: ChequeEntity) {
        val validCheque = try {
            com.example.data.util.ChequeValidation.validateCheque(cheque)
        } catch (e: IllegalArgumentException) {
            viewModelScope.launch { _toastEvents.emit("⛔ ${e.message}") }
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            if (!ensureDbCompatible()) return@launch
            val inserted = try {
                financialMutex.withLock {
                    db.withTransaction {
                        val id = chequeDao.insertCheque(validCheque)
                        validCheque.copy(id = id)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "addCheque DB commit failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در ثبت چک در دیتابیس؛ تغییرات لغو شد.")
                return@launch
            }

            val alarmFailed = try {
                if (inserted.hasAlarm && inserted.status == ChequeEntity.STATUS_IN_PROGRESS) {
                    ChequeReminderManager.scheduleChequeAlarms(getApplication(), inserted)
                }
                false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "addCheque alarm scheduling failed: ${e::class.java.simpleName}")
                true
            }

            if (alarmFailed) {
                _toastEvents.emit("چک با موفقیت ثبت شد، اما تنظیم یادآور سررسید با خطا مواجه شد.")
            } else {
                _toastEvents.emit("چک با موفقیت ثبت شد")
            }
        }
    }

    fun updateCheque(cheque: ChequeEntity) {
        if (cheque.id <= 0L) {
            viewModelScope.launch { _toastEvents.emit("⛔ شناسه چک برای ویرایش معتبر نیست.") }
            return
        }
        val validCheque = try {
            com.example.data.util.ChequeValidation.validateCheque(cheque)
        } catch (e: IllegalArgumentException) {
            viewModelScope.launch { _toastEvents.emit("⛔ ${e.message}") }
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            if (!ensureDbCompatible()) return@launch
            try {
                financialMutex.withLock {
                    db.withTransaction {
                        chequeDao.updateCheque(validCheque)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "updateCheque DB commit failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در ویرایش چک در دیتابیس؛ تغییرات لغو شد.")
                return@launch
            }

            val alarmFailed = try {
                if (validCheque.hasAlarm && validCheque.status == ChequeEntity.STATUS_IN_PROGRESS) {
                    ChequeReminderManager.scheduleChequeAlarms(getApplication(), validCheque)
                } else {
                    ChequeReminderManager.cancelChequeAlarms(getApplication(), validCheque.id)
                }
                false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "updateCheque alarm update failed: ${e::class.java.simpleName}")
                true
            }

            if (alarmFailed) {
                _toastEvents.emit("تغییرات چک ذخیره شد، اما به‌روزرسانی یادآور سررسید با خطا مواجه شد.")
            } else {
                _toastEvents.emit("تغییرات چک ذخیره شد")
            }
        }
    }

    fun deleteCheque(cheque: ChequeEntity) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            if (!ensureDbCompatible()) return@launch
            try {
                financialMutex.withLock {
                    db.withTransaction {
                        chequeDao.deleteCheque(cheque)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "deleteCheque DB commit failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در حذف چک؛ تغییرات لغو شد.")
                return@launch
            }

            val alarmFailed = try {
                ChequeReminderManager.cancelChequeAlarms(getApplication(), cheque.id)
                false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "deleteCheque alarm cancel failed: ${e::class.java.simpleName}")
                true
            }

            if (alarmFailed) {
                _toastEvents.emit("چک حذف شد، اما لغو یادآور آن با خطا مواجه شد.")
            } else {
                _toastEvents.emit("چک حذف شد")
            }
        }
    }

    fun updateChequeStatus(cheque: ChequeEntity, newStatus: String) {
        val cleanStatus = newStatus.trim()
        if (cleanStatus !in com.example.data.util.ChequeValidation.VALID_STATUSES) {
            viewModelScope.launch { _toastEvents.emit("⛔ وضعیت انتخاب‌شده برای چک معتبر نیست.") }
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            if (!ensureDbCompatible()) return@launch
            try {
                financialMutex.withLock {
                    db.withTransaction {
                        chequeDao.updateChequeStatus(cheque.id, cleanStatus)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "updateChequeStatus DB commit failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در تغییر وضعیت چک؛ تغییرات لغو شد.")
                return@launch
            }

            val alarmFailed = try {
                if (cleanStatus != ChequeEntity.STATUS_IN_PROGRESS) {
                    ChequeReminderManager.cancelChequeAlarms(getApplication(), cheque.id)
                } else if (cheque.hasAlarm) {
                    ChequeReminderManager.scheduleChequeAlarms(getApplication(), cheque.copy(status = cleanStatus))
                }
                false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "updateChequeStatus alarm update failed: ${e::class.java.simpleName}")
                true
            }

            if (alarmFailed) {
                _toastEvents.emit("وضعیت چک به «$cleanStatus» تغییر یافت، اما به‌روزرسانی یادآور با خطا مواجه شد.")
            } else {
                _toastEvents.emit("وضعیت چک به «$cleanStatus» تغییر یافت")
            }
        }
    }

    fun toggleChequeAlarm(cheque: ChequeEntity, enabled: Boolean) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            if (!ensureDbCompatible()) return@launch
            try {
                financialMutex.withLock {
                    db.withTransaction {
                        chequeDao.updateChequeAlarm(cheque.id, enabled)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "toggleChequeAlarm DB commit failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در تغییر یادآور چک؛ تغییرات لغو شد.")
                return@launch
            }

            try {
                val updated = cheque.copy(hasAlarm = enabled)
                if (enabled && updated.status == ChequeEntity.STATUS_IN_PROGRESS) {
                    ChequeReminderManager.scheduleChequeAlarms(getApplication(), updated)
                } else {
                    ChequeReminderManager.cancelChequeAlarms(getApplication(), cheque.id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "toggleChequeAlarm alarm scheduling failed: ${e::class.java.simpleName}")
                _toastEvents.emit("تنظیم یادآور ذخیره شد، اما زمان‌بندی هشدار سیستم با خطا مواجه شد.")
            }
        }
    }

    fun setPredictionSheetOpen(open: Boolean, symbol: String? = null) {
        _uiState.update {
            it.copy(
                isPredictionSheetOpen = open,
                selectedPredictionSymbol = symbol ?: it.selectedPredictionSymbol
            )
        }
    }

    fun setAlertsSheetOpen(open: Boolean, preSelectedSymbolKey: String? = null) {
        _uiState.update {
            it.copy(
                isAlertsSheetOpen = open,
                preSelectedAlertSymbolKey = preSelectedSymbolKey
            )
        }
    }

    fun setChatSheetOpen(open: Boolean) {
        _uiState.update {
            it.copy(isChatSheetOpen = open)
        }
    }

    fun setNewsSheetOpen(open: Boolean) {
        _uiState.update {
            it.copy(isNewsSheetOpen = open)
        }
        syncExternalBarcodeRouting()
    }

    fun setEconomicCalendarSheetOpen(open: Boolean) {
        if (open) {
            preloadEconomicCalendar()
        }
        _uiState.update {
            it.copy(isEconomicCalendarOpen = open)
        }
    }

    fun setLearningIdeasOpen(open: Boolean) {
        _uiState.update {
            it.copy(isLearningIdeasOpen = open)
        }
    }

    fun setHelpGuideOpen(open: Boolean) {
        _uiState.update {
            it.copy(isHelpGuideOpen = open)
        }
        syncExternalBarcodeRouting()
    }

    fun setContactUsOpen(open: Boolean) {
        _uiState.update {
            it.copy(isContactUsOpen = open)
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update {
            it.copy(isUpdateAvailable = false)
        }
    }

    private fun checkRatingPrompt() {
        viewModelScope.launch(Dispatchers.IO) {
            val shouldShow = AppRatingPreferences.checkShouldShowRatingPrompt(getApplication())
            if (shouldShow) {
                // Short delay so it appears smoothly after the UI is loaded
                delay(2000)
                _uiState.update {
                    it.copy(showRatingDialog = true)
                }
            }
        }
    }

    fun dismissRatingDialog() {
        AppRatingPreferences.markRatingPromptShown(getApplication())
        _uiState.update {
            it.copy(showRatingDialog = false)
        }
    }

    fun openRatingDialogManual() {
        _uiState.update {
            it.copy(showRatingDialog = true)
        }
    }

    fun confirmRateInBazaar() {
        AppRatingPreferences.markUserRated(getApplication())
        _uiState.update {
            it.copy(showRatingDialog = false)
        }
    }

    private fun checkForAppUpdate() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val url = updateCheckUrlOverride ?: "http://ntrading.ir/gold/update.txt"
                val result = com.example.data.api.NetworkClientProvider.executeConditionalGet(
                    client = com.example.data.api.NetworkClientProvider.shortTimeoutClient,
                    url = url,
                    bucketKey = "app_update_check",
                    headers = mapOf("Accept" to "text/plain"),
                    respectCooldown = true,
                    maxRetriesOn5xx = 0
                )
                if (result.isSuccess) {
                    val rawText = result.body?.trim().orEmpty()
                    val cleanText = rawText.replace(Regex("[^0-9.]"), "")
                    val remoteVersionDouble = cleanText.toDoubleOrNull()
                    if (remoteVersionDouble != null && remoteVersionDouble > currentVersionDouble) {
                        _uiState.update {
                            it.copy(
                                isUpdateAvailable = true,
                                remoteVersionText = rawText
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("GoldCalculatorViewModel", "App update check failed: ${e::class.java.simpleName}")
            }
        }
    }

    /**
     * بررسی و دریافت تبلیغات فعال از سرور
     * در صورت وجود تبلیغ، پاپ‌آپ از بالا ظاهر شده و پس از نمایش، بازدید در سرور ثبت می‌گردد.
     */
    fun fetchAdvertise() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val ad = AdvertiseApiClient.fetchAdvertise()
                if (ad != null && (ad.imageUrl.isNotBlank() || ad.title.isNotBlank())) {
                    _uiState.update {
                        it.copy(
                            activeAdvertise = ad,
                            isAdvertiseVisible = true
                        )
                    }
                    // ثبت بازدید در سرور جهت شمارش معتبر و ابطال توکن یک‌بارمصرف
                    if (ad.viewToken.isNotBlank()) {
                        AdvertiseApiClient.registerView(ad.id, ad.viewToken)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("GoldCalculatorViewModel", "Advertise fetch failed: ${e::class.java.simpleName}")
            }
        }
    }

    fun dismissAdvertise() {
        _uiState.update { it.copy(isAdvertiseVisible = false) }
    }

    // Price Alert Actions
    fun addPriceAlert(
        symbolKey: String,
        symbolTitle: String,
        targetPrice: Double,
        conditionType: String,
        validityDurationHours: Int,
        note: String
    ) {
        viewModelScope.launch {
            if (!ensureDbCompatible()) return@launch
            val now = System.currentTimeMillis()
            val expiresAt = if (validityDurationHours > 0) now + (validityDurationHours * 3600 * 1000L) else 0L
            val alert = PriceAlertEntity(
                symbolKey = symbolKey,
                symbolTitle = symbolTitle,
                targetPrice = targetPrice,
                conditionType = conditionType,
                validityDurationHours = validityDurationHours,
                createdAt = now,
                expiresAt = expiresAt,
                isEnabled = true,
                isTriggered = false,
                note = note
            )
            priceAlertDao.insertAlert(alert)
            _toastEvents.emit("هشدار نوسان قیمت برای $symbolTitle با موفقیت فعال شد")
            // Schedule background checks for both foreground & closed app states
            PriceAlertManager.scheduleNextCheck(getApplication(), PriceAlertManager.CHECK_INTERVAL_MS)
            val isOnline = NetworkUtils.isNetworkAvailable(getApplication())
            if (isOnline) {
                val checkNowMs = System.currentTimeMillis()
                val validFreshItems = _uiState.value.marketItems.filter { item ->
                    item.status == PriceStatus.VALID &&
                        item.price > 0.0 &&
                        isPriceFresh(item.sourceTimestamp, checkNowMs)
                }
                val validFreshPrices = validFreshItems.associate { (it.symbolKey.ifEmpty { it.id }) to it.price }
                val validFreshTimestamps = validFreshItems.associate { (it.symbolKey.ifEmpty { it.id }) to it.sourceTimestamp }
                PriceAlertManager.checkAlertsNow(
                    context = getApplication(),
                    knownPrices = validFreshPrices,
                    knownPriceTimestamps = validFreshTimestamps,
                    allowNetworkFetchForMissingSymbols = true
                )
            } else {
                evaluatePricesFreshness()
                PriceAlertManager.checkAlertsNow(
                    context = getApplication(),
                    knownPrices = null,
                    knownPriceTimestamps = null,
                    allowNetworkFetchForMissingSymbols = true
                )
            }
        }
    }

    fun togglePriceAlert(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            if (!ensureDbCompatible()) return@launch
            priceAlertDao.setAlertEnabled(id, enabled)
            if (enabled) {
                PriceAlertManager.scheduleNextCheck(getApplication(), PriceAlertManager.CHECK_INTERVAL_MS)
                val isOnline = NetworkUtils.isNetworkAvailable(getApplication())
                if (isOnline) {
                    val checkNowMs = System.currentTimeMillis()
                    val validFreshItems = _uiState.value.marketItems.filter { item ->
                        item.status == PriceStatus.VALID &&
                            item.price > 0.0 &&
                            isPriceFresh(item.sourceTimestamp, checkNowMs)
                    }
                    val validFreshPrices = validFreshItems.associate { (it.symbolKey.ifEmpty { it.id }) to it.price }
                    val validFreshTimestamps = validFreshItems.associate { (it.symbolKey.ifEmpty { it.id }) to it.sourceTimestamp }
                    PriceAlertManager.checkAlertsNow(
                        context = getApplication(),
                        knownPrices = validFreshPrices,
                        knownPriceTimestamps = validFreshTimestamps,
                        allowNetworkFetchForMissingSymbols = true
                    )
                } else {
                    evaluatePricesFreshness()
                    PriceAlertManager.checkAlertsNow(
                        context = getApplication(),
                        knownPrices = null,
                        knownPriceTimestamps = null,
                        allowNetworkFetchForMissingSymbols = true
                    )
                }
                _toastEvents.emit("هشدار قیمت فعال شد")
            } else {
                if (priceAlertDao.getActiveAlerts().isEmpty()) {
                    PriceAlertManager.cancelSchedule(getApplication())
                }
                _toastEvents.emit("هشدار قیمت غیرفعال شد")
            }
        }
    }

    fun deletePriceAlert(alert: PriceAlertEntity) {
        viewModelScope.launch {
            if (!ensureDbCompatible()) return@launch
            priceAlertDao.deleteAlert(alert)
            if (priceAlertDao.getActiveAlerts().isEmpty()) {
                PriceAlertManager.cancelSchedule(getApplication())
            }
            _toastEvents.emit("هشدار با موفقیت حذف شد")
        }
    }

    /**
     * فرمول دقیق و رسمی بازار طلا
     */
    fun calculateNow(autoSave: Boolean = true) {
        // موقع محاسبه ابتدا , تبدیل به . شود و فقط عدد و . مجاز باشد
        val cleanWeight = PersianFormatters.sanitizeDecimalInput(_uiState.value.weightInput)
        val cleanWage = PersianFormatters.sanitizeDecimalInput(_uiState.value.wagePercentInput)
        val cleanProfit = PersianFormatters.sanitizeDecimalInput(_uiState.value.profitPercentInput)
        val cleanTax = PersianFormatters.sanitizeDecimalInput(_uiState.value.taxPercentInput)
        val cleanWageFixed = PersianFormatters.sanitizeDecimalInput(_uiState.value.wageFixedInput)
        val cleanCarat = PersianFormatters.sanitizeDecimalInput(_uiState.value.caratInput)

        if (cleanWeight != _uiState.value.weightInput ||
            cleanWage != _uiState.value.wagePercentInput ||
            cleanProfit != _uiState.value.profitPercentInput ||
            cleanTax != _uiState.value.taxPercentInput ||
            cleanWageFixed != _uiState.value.wageFixedInput ||
            cleanCarat != _uiState.value.caratInput
        ) {
            _uiState.update {
                it.copy(
                    weightInput = cleanWeight,
                    wagePercentInput = cleanWage,
                    profitPercentInput = cleanProfit,
                    taxPercentInput = cleanTax,
                    wageFixedInput = cleanWageFixed,
                    caratInput = cleanCarat
                )
            }
        }

        val price = PersianFormatters.parseToman(_uiState.value.goldPriceInput)
        val weightOrCountBd = MoneyMath.parseDecimal(cleanWeight)
        val weightOrCount = weightOrCountBd.toDouble()
        val carat = _uiState.value.carat
        val wagePercentBd = MoneyMath.parseDecimal(cleanWage)
        val profitPercentBd = MoneyMath.parseDecimal(cleanProfit)
        val taxPercentBd = MoneyMath.parseDecimal(cleanTax)
        val wageFixed = PersianFormatters.parseToman(cleanWageFixed)
        val currentGoldType = _uiState.value.goldType
        val currentCoinType = _uiState.value.selectedCoinType

        val isCoin = currentGoldType == GoldType.COIN
        val isParsian = isCoin && currentCoinType == CoinType.PARSIAN
        val isStandardCoin = isCoin && !isParsian
        val isNoWage = currentGoldType == GoldType.GOLD_NO_WAGE
        val isMelted = currentGoldType == GoldType.GOLD_MELTED
        val isIngot = currentGoldType == GoldType.GOLD_INGOT
        val isBuy = _uiState.value.invoiceMode == InvoiceMode.BUY

        val count = PersianFormatters.normalizeToEnglishDigits(_uiState.value.quantityInput)
            .filter { it.isDigit() }
            .toIntOrNull()
            ?.coerceAtLeast(1) ?: 1

        val isSeller = _uiState.value.isSellerMode
        val stoneDeductionBd = if (isSeller && !isCoin && !isMelted && !isIngot) {
            MoneyMath.parseDecimal(_uiState.value.stoneDeductionInput).max(BigDecimal.ZERO)
        } else BigDecimal.ZERO
        val stoneDeduction = stoneDeductionBd.toDouble()
        val effectiveWeightBd = if (isStandardCoin) {
            MoneyMath.bd(count)
        } else if (isSeller && !isCoin && !isMelted && !isIngot && stoneDeductionBd > BigDecimal.ZERO) {
            weightOrCountBd.subtract(stoneDeductionBd).max(BigDecimal.ZERO)
        } else {
            weightOrCountBd.max(BigDecimal.ZERO)
        }

        val accessoriesPrice = if (isSeller && !isCoin && !isMelted && !isIngot) PersianFormatters.parseToman(_uiState.value.accessoriesPriceInput) else 0L
        val discountAmount = if (isSeller && !isBuy) PersianFormatters.parseToman(_uiState.value.discountAmountInput) else 0L

        val pricing = MoneyMath.calculateGoldPricing(
            goldType = currentGoldType,
            coinType = currentCoinType,
            isBuyMode = isBuy,
            pricePerGramOrCoin = MoneyMath.bd(price),
            effectiveWeight = effectiveWeightBd,
            coinCount = count,
            carat = carat,
            wagePercent = wagePercentBd,
            wageFixed = MoneyMath.bd(wageFixed),
            profitPercent = profitPercentBd,
            taxPercent = taxPercentBd,
            accessoriesPrice = accessoriesPrice,
            discountAmount = discountAmount
        )

        val calcResult = GoldCalculationResult(
            finalSellPrice = pricing.finalSellPrice,
            finalBuyPrice = pricing.finalBuyPrice,
            rawGoldValue = pricing.rawGoldValue,
            wageAmount = pricing.wageAmount,
            profitAmount = pricing.profitAmount,
            taxAmount = pricing.taxAmount,
            rawGoldPricePerGram = price,
            weight = effectiveWeightBd.toDouble(),
            wagePercent = pricing.effectiveWagePercent,
            profitPercent = profitPercentBd.toDouble(),
            taxPercent = pricing.effectiveTaxPercent,
            grossWeight = if (isStandardCoin) count.toDouble() else weightOrCount,
            stoneDeductionWeight = stoneDeduction,
            accessoriesPrice = accessoriesPrice,
            discountAmount = discountAmount
        )

        _uiState.update { it.copy(result = calcResult) }
        if (autoSave) {
            saveGoldSpecsToDb(immediate = false, isUserEdit = false)
        }
    }

    fun saveCurrentCalculationToHistory(forceSave: Boolean = false) {
        viewModelScope.launch {
            if (!ensureDbCompatible()) return@launch
            val res = _uiState.value.result ?: return@launch
            val price = PersianFormatters.parseToman(_uiState.value.goldPriceInput)
            val weightOrCount = PersianFormatters.parseAmount(_uiState.value.weightInput)
            val carat = _uiState.value.carat
            val wagePercent = PersianFormatters.parseAmount(_uiState.value.wagePercentInput)
            val profitPercent = PersianFormatters.parseAmount(_uiState.value.profitPercentInput)
            val taxPercent = PersianFormatters.parseAmount(_uiState.value.taxPercentInput)
            val wageFixed = PersianFormatters.parseToman(_uiState.value.wageFixedInput)

            val currentGoldType = _uiState.value.goldType
            val currentCoinType = _uiState.value.selectedCoinType
            val typeTitle = if (currentGoldType == GoldType.COIN) "${currentGoldType.title} (${currentCoinType.title})" else currentGoldType.title
            val unit = if (currentGoldType == GoldType.COIN && currentCoinType != CoinType.PARSIAN) "عدد" else "گرم"
            val effectiveWeightOrCount = if (currentGoldType == GoldType.COIN && currentCoinType != CoinType.PARSIAN) {
                _uiState.value.quantityInput.toIntOrNull()?.toDouble() ?: 1.0
            } else {
                weightOrCount
            }

            val entity = CalculationEntity(
                goldType = typeTitle,
                goldPricePerGram = price,
                weight = effectiveWeightOrCount,
                carat = carat,
                wagePercent = wagePercent,
                profitPercent = profitPercent,
                taxPercent = taxPercent,
                finalSellPrice = res.finalSellPrice,
                finalBuyPrice = res.finalBuyPrice,
                profitAmount = res.profitAmount,
                wageAmount = res.wageAmount,
                rawGoldValue = res.rawGoldValue,
                taxAmount = res.taxAmount,
                timestamp = System.currentTimeMillis(),
                note = "$typeTitle - ${if (currentGoldType == GoldType.COIN && currentCoinType != CoinType.PARSIAN) effectiveWeightOrCount.toInt() else effectiveWeightOrCount} $unit",
                wageFixed = wageFixed,
                goldTypeKey = currentGoldType.name,
                coinTypeKey = currentCoinType.name
            )

            if (!forceSave) {
                val existingList = withContext(Dispatchers.IO) {
                    calculationDao.getAllHistoryList()
                }
                val isDuplicate = existingList.any { existing ->
                    val existingWageFixed = if (existing.wageFixed > 0L) {
                        existing.wageFixed
                    } else if (existing.wagePercent == 0.0 && existing.wageAmount > 0L) {
                        existing.wageAmount
                    } else {
                        0L
                    }
                    val entityWageFixed = if (entity.wageFixed > 0L) {
                        entity.wageFixed
                    } else if (entity.wagePercent == 0.0 && entity.wageAmount > 0L) {
                        entity.wageAmount
                    } else {
                        0L
                    }

                    val sameType = existing.goldType == entity.goldType ||
                        (existing.goldTypeKey.isNotBlank() && existing.goldTypeKey == entity.goldTypeKey &&
                         (entity.goldTypeKey != GoldType.COIN.name || existing.coinTypeKey == entity.coinTypeKey))

                    sameType &&
                    kotlin.math.abs(existing.weight - entity.weight) < 0.0001 &&
                    existing.goldPricePerGram == entity.goldPricePerGram &&
                    existing.carat == entity.carat &&
                    kotlin.math.abs(existing.wagePercent - entity.wagePercent) < 0.01 &&
                    existingWageFixed == entityWageFixed &&
                    kotlin.math.abs(existing.profitPercent - entity.profitPercent) < 0.01 &&
                    kotlin.math.abs(existing.taxPercent - entity.taxPercent) < 0.01 &&
                    existing.finalSellPrice == entity.finalSellPrice
                }

                if (isDuplicate) {
                    _uiState.update {
                        it.copy(
                            showDuplicateAssetConfirmDialog = true,
                            pendingAssetToSave = entity
                        )
                    }
                    return@launch
                }
            }

            withContext(Dispatchers.IO) {
                calculationDao.insertCalculation(entity)
            }
            _uiState.update {
                it.copy(
                    showDuplicateAssetConfirmDialog = false,
                    pendingAssetToSave = null
                )
            }
            _toastEvents.emit("فاکتور با تمام جزئیات به دارایی‌های من اضافه شد")
        }
    }

    fun confirmSaveDuplicateAsset() {
        val pending = _uiState.value.pendingAssetToSave ?: return
        viewModelScope.launch {
            if (!ensureDbCompatible()) return@launch
            withContext(Dispatchers.IO) {
                calculationDao.insertCalculation(pending)
            }
            _uiState.update {
                it.copy(
                    showDuplicateAssetConfirmDialog = false,
                    pendingAssetToSave = null
                )
            }
            _toastEvents.emit("فاکتور مجدداً به دارایی‌های من اضافه شد")
        }
    }

    fun dismissDuplicateAssetDialog() {
        _uiState.update {
            it.copy(
                showDuplicateAssetConfirmDialog = false,
                pendingAssetToSave = null
            )
        }
    }

    fun insertManualAsset(entity: CalculationEntity) {
        viewModelScope.launch {
            if (!ensureDbCompatible()) return@launch
            withContext(Dispatchers.IO) {
                calculationDao.insertCalculation(entity)
            }
            _toastEvents.emit("دارایی جدید «${entity.goldType}» با موفقیت به کیف پول اضافه شد")
        }
    }

    fun deleteHistoryItem(item: CalculationEntity) {
        viewModelScope.launch {
            if (!ensureDbCompatible()) return@launch
            calculationDao.deleteCalculation(item)
            _toastEvents.emit("فاکتور از دارایی‌ها حذف شد")
        }
    }

    fun loadHistoryItem(item: CalculationEntity) {
        // ۱. بازیابی نوع طلا
        val recoveredGoldType = when {
            item.goldTypeKey.isNotBlank() -> {
                try { GoldType.valueOf(item.goldTypeKey) } catch (e: Exception) { null }
            }
            else -> null
        } ?: when {
            item.goldType.contains("سکه") -> GoldType.COIN
            item.goldType.contains("بدون اجرت") -> GoldType.GOLD_NO_WAGE
            item.goldType.contains("آبشده") -> GoldType.GOLD_MELTED
            item.goldType.contains("شمش") -> GoldType.GOLD_INGOT
            item.goldType.contains("۲۴") || item.goldType.contains("24") -> GoldType.GOLD_24K
            else -> GoldType.GOLD_18K
        }

        // ۲. بازیابی نوع سکه
        val recoveredCoinType = CoinType.resolve(
            coinTypeKey = item.coinTypeKey,
            goldTypeKey = item.goldTypeKey,
            title = item.goldType,
            carat = item.carat
        ) ?: CoinType.EMAMI

        // ۳. بازیابی اجرت ثابت
        val recoveredWageFixed = if (item.wageFixed > 0L) {
            item.wageFixed
        } else if (item.wagePercent == 0.0 && item.wageAmount > 0L) {
            item.wageAmount
        } else {
            0L
        }

        val formattedWeight = if (item.weight % 1.0 == 0.0) {
            item.weight.toLong().toString()
        } else {
            item.weight.toString()
        }

        val isRecoveredParsian = recoveredGoldType == GoldType.COIN && recoveredCoinType == CoinType.PARSIAN
        val isRecoveredStandardCoin = recoveredGoldType == GoldType.COIN && !isRecoveredParsian
        val recoveredCoinCountStr = item.weight.toInt().coerceAtLeast(1).toString()
        val recoveredMesghalStr = if (!isRecoveredStandardCoin && item.goldPricePerGram > 0L) {
            val mesghalExact = MoneyMath.gramToMesghalPrice(item.goldPricePerGram)
            (((mesghalExact + 500L) / 1000L) * 1000L).toString()
        } else ""
        _uiState.update {
            it.copy(
                goldType = recoveredGoldType,
                selectedCoinType = recoveredCoinType,
                goldPriceInput = item.goldPricePerGram.toString(),
                mesghalPriceInput = if (it.isSellerMode && !isRecoveredStandardCoin && recoveredMesghalStr.isNotEmpty()) recoveredMesghalStr else it.mesghalPriceInput,
                weightInput = if (isRecoveredStandardCoin) "1" else formattedWeight,
                ingotUnitWeightInput = if (recoveredGoldType == GoldType.GOLD_INGOT) formattedWeight else it.ingotUnitWeightInput,
                parsianUnitWeightInput = if (isRecoveredParsian) formattedWeight else it.parsianUnitWeightInput,
                quantityInput = when {
                    isRecoveredStandardCoin -> recoveredCoinCountStr
                    recoveredGoldType == GoldType.GOLD_INGOT || isRecoveredParsian -> "1"
                    else -> it.quantityInput
                },
                carat = item.carat,
                caratInput = item.carat.toString(),
                wagePercentInput = if (item.wagePercent % 1.0 == 0.0) item.wagePercent.toLong().toString() else item.wagePercent.toString(),
                wageFixedInput = if (recoveredWageFixed > 0L) recoveredWageFixed.toString() else "0",
                profitPercentInput = if (item.profitPercent % 1.0 == 0.0) item.profitPercent.toLong().toString() else item.profitPercent.toString(),
                taxPercentInput = if (item.taxPercent % 1.0 == 0.0) item.taxPercent.toLong().toString() else item.taxPercent.toString(),
                isHistoryOpen = false
            )
        }
        calculateNow()
    }

    fun saveBankSettings(state: BankCalculatorEntity) {
        viewModelScope.launch {
            if (!ensureDbCompatible()) return@launch
            bankCalculatorDao.saveSettings(state)
        }
    }

    fun saveYieldSettings(state: YieldCalculatorEntity) {
        viewModelScope.launch {
            if (!ensureDbCompatible()) return@launch
            yieldCalculatorDao.saveSettings(state)
        }
    }

    /**
     * پشتیبان‌گیری تمام دارایی‌های محلی در سرور زرافزار
     */
    fun backupAssetsToCloud(
        user: ZarAfzarUser,
        onResult: (ZarAfzarBackupResult) -> Unit
    ) {
        viewModelScope.launch {
            if (!ensureDbCompatible()) {
                onResult(ZarAfzarBackupResult(isSuccess = false, errorMessage = "دیتابیس آماده نیست."))
                return@launch
            }
            val currentAssets = withContext(Dispatchers.IO) {
                calculationDao.getAllHistoryList()
            }
            val result = ZarAfzarAssetsApiClient.backupAllAssets(user, currentAssets)
            if (result.isSuccess) {
                _toastEvents.emit("پشتیبان‌گیری با موفقیت انجام شد (${PersianFormatters.toPersianDigits(result.backedUpCount)} قلم در سرور ثبت شد)")
            } else {
                _toastEvents.emit(result.errorMessage ?: "خطا در پشتیبان‌گیری در سرور")
            }
            onResult(result)
        }
    }

    /**
     * استعلام دارایی‌های پشتیبان‌گیری شده از سرور زرافزار
     */
    fun fetchAssetsFromCloud(
        user: ZarAfzarUser,
        onResult: (ZarAfzarRestoreResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = ZarAfzarAssetsApiClient.getAssets(user)
            if (result.isSuccess) {
                val list = result.getOrNull() ?: emptyList()
                onResult(ZarAfzarRestoreResult(isSuccess = true, assets = list))
            } else {
                val err = result.exceptionOrNull()?.message ?: "خطا در دریافت اطلاعات از سرور"
                onResult(ZarAfzarRestoreResult(isSuccess = false, errorMessage = err))
            }
        }
    }

    private fun validateWalletRestoreEntities(entities: List<CalculationEntity>): String? {
        if (entities.isEmpty()) {
            return "⛔ فهرست دارایی‌های پشتیبان خالی است؛ اطلاعات فعلی دست‌نخورده باقی ماند."
        }
        val hasInvalidNumber = entities.any { item ->
            item.goldPricePerGram < 0L ||
                !item.weight.isFinite() || item.weight < 0.0 ||
                !item.wagePercent.isFinite() || item.wagePercent < 0.0 ||
                !item.profitPercent.isFinite() || item.profitPercent < 0.0 ||
                !item.taxPercent.isFinite() || item.taxPercent < 0.0 ||
                item.finalSellPrice < 0L ||
                item.finalBuyPrice < 0L ||
                item.profitAmount < 0L ||
                item.wageAmount < 0L ||
                item.rawGoldValue < 0L ||
                item.taxAmount < 0L ||
                item.wageFixed < 0L ||
                item.carat !in 0..1000
        }
        if (hasInvalidNumber) {
            return "⛔ مقادیر عددی نامعتبر در فایل پشتیبان دارایی‌ها یافت شد؛ عملیات بازیابی متوقف شد."
        }
        return null
    }

    private fun normalizeWalletRestoreEntities(
        entities: List<CalculationEntity>,
        replaceAll: Boolean
    ): List<CalculationEntity> {
        val seenIds = mutableSetOf<Long>()
        return entities.map { entity ->
            val safeId = if (replaceAll && entity.id > 0L && seenIds.add(entity.id)) {
                entity.id
            } else {
                0L
            }
            entity.copy(id = safeId)
        }
    }

    /**
     * بازیابی و درج لیست دارایی‌ها (از فایل یا سرور) در دیتابیس محلی به‌صورت تراکنش اتمیک
     */
    fun restoreEntities(
        entities: List<CalculationEntity>,
        replaceAll: Boolean,
        onComplete: (Int) -> Unit = {}
    ) {
        viewModelScope.launch {
            if (!ensureDbCompatible()) return@launch
            val validationError = validateWalletRestoreEntities(entities)
            if (validationError != null) {
                _toastEvents.emit(validationError)
                return@launch
            }
            val normalizedEntities = normalizeWalletRestoreEntities(entities, replaceAll)
            try {
                withContext(Dispatchers.IO) {
                    financialMutex.withLock {
                        db.withTransaction {
                            if (replaceAll) {
                                calculationDao.clearAll()
                            }
                            calculationDao.insertCalculations(normalizedEntities)
                        }
                    }
                }
                _toastEvents.emit("${PersianFormatters.toPersianDigits(normalizedEntities.size)} دارایی با موفقیت در کیف پول بازیابی شد")
                onComplete(normalizedEntities.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "restoreEntities failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در بازیابی دارایی‌ها؛ اطلاعات قبلی کیف پول بدون تغییر باقی ماند.")
            }
        }
    }

    /**
     * بازیابی و درج دارایی‌های سرور در دیتابیس محلی به‌صورت تراکنش اتمیک
     */
    fun restoreAssetsFromCloud(
        assets: List<ZarAfzarRemoteAsset>,
        replaceAll: Boolean,
        onComplete: (Int) -> Unit = {}
    ) {
        viewModelScope.launch {
            if (!ensureDbCompatible()) return@launch
            if (assets.isEmpty()) {
                _toastEvents.emit("⛔ هیچ دارایی‌ای از سرور برای بازیابی دریافت نشد؛ اطلاعات فعلی حفظ شد.")
                return@launch
            }
            val entities = try {
                assets.map { ZarAfzarAssetsApiClient.convertRemoteToEntity(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "convertRemoteToEntity failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ ساختار داده‌های دریافتی از سرور معتبر نیست؛ بازیابی متوقف شد.")
                return@launch
            }
            val validationError = validateWalletRestoreEntities(entities)
            if (validationError != null) {
                _toastEvents.emit(validationError)
                return@launch
            }
            val normalizedEntities = normalizeWalletRestoreEntities(entities, replaceAll)
            try {
                withContext(Dispatchers.IO) {
                    financialMutex.withLock {
                        db.withTransaction {
                            if (replaceAll) {
                                calculationDao.clearAll()
                            }
                            calculationDao.insertCalculations(normalizedEntities)
                        }
                    }
                }
                _toastEvents.emit("${PersianFormatters.toPersianDigits(normalizedEntities.size)} دارایی با موفقیت در کیف پول بازیابی شد")
                onComplete(normalizedEntities.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GoldCalculatorViewModel", "restoreAssetsFromCloud failed: ${e::class.java.simpleName}")
                _toastEvents.emit("⛔ خطا در بازیابی دارایی‌های ابری؛ اطلاعات قبلی کیف پول بدون تغییر باقی ماند.")
            }
        }
    }

    data class InventoryReportData(
        val allItems: List<com.example.data.db.GoldItemEntity>,
        val filteredItems: List<com.example.data.db.GoldItemEntity>,
        val bestSellingTitles: List<Pair<String, Int>>,
        val worstSellingItems: List<com.example.data.db.GoldItemEntity>,
        val totalAvailableWeight: Double,
        val totalAvailableCount: Int,
        val totalSoldCount: Int,
        val availableYears: List<Int> = emptyList(),
        val includeInactive: Boolean = false,
        val inactiveCount: Int = 0,
        val inactiveWeight: Double = 0.0,
        val returnedCount: Int = 0,
        val returnedWeight: Double = 0.0,
        val inRepairOrMeltingCount: Int = 0,
        val inRepairOrMeltingWeight: Double = 0.0
    )

    suspend fun getInventoryReportData(
        dateFilter: Triple<Int, Int, Int>?,
        applyFilter: Boolean = false,
        includeInactive: Boolean = false
    ): InventoryReportData {
        if (!ensureDbCompatible()) {
            return InventoryReportData(
                allItems = emptyList(),
                filteredItems = emptyList(),
                bestSellingTitles = emptyList(),
                worstSellingItems = emptyList(),
                totalAvailableWeight = 0.0,
                totalAvailableCount = 0,
                totalSoldCount = 0,
                availableYears = emptyList(),
                includeInactive = includeInactive
            )
        }
        val allItems = withContext(Dispatchers.IO) {
            inventoryDao.getAllInventoryList()
        }
        val allInvoices = withContext(Dispatchers.IO) {
            salesInvoiceDao.getAllInvoicesList()
        }

        val computed = com.example.data.util.InventoryReportUtil.buildInventoryReportAsync(
            allItems = allItems,
            allInvoices = allInvoices,
            dateFilter = dateFilter,
            applyFilter = applyFilter,
            includeInactive = includeInactive
        )

        return InventoryReportData(
            allItems = computed.allItems,
            filteredItems = computed.filteredItems,
            bestSellingTitles = computed.bestSellingTitles,
            worstSellingItems = computed.worstSellingItems,
            totalAvailableWeight = computed.totalAvailableWeight,
            totalAvailableCount = computed.totalAvailableCount,
            totalSoldCount = computed.totalSoldCount,
            availableYears = computed.availableYears,
            includeInactive = computed.includeInactive,
            inactiveCount = computed.inactiveCount,
            inactiveWeight = computed.inactiveWeight,
            returnedCount = computed.returnedCount,
            returnedWeight = computed.returnedWeight,
            inRepairOrMeltingCount = computed.inRepairOrMeltingCount,
            inRepairOrMeltingWeight = computed.inRepairOrMeltingWeight
        )
    }

    /**
     * بارگذاری تنبل و سبک اسنپ‌شات پایه برای گزارش کالاهای راکد و سرمایه راکد (INV-03C).
     * فقط هنگام باز شدن گزارش فراخوانی می‌شود و با تغییر لحظه‌ای نرخ بازار تکرار نمی‌گردد.
     */
    suspend fun loadDormancyBaseSnapshot(): com.example.data.util.DormancyBaseSnapshot =
        withContext(Dispatchers.IO) {
            if (!ensureDbCompatible()) {
                return@withContext com.example.data.util.DormancyBaseSnapshot(
                    sellableItems = emptyList(),
                    latestEventsByItem = emptyMap()
                )
            }
            val sellableItems = inventoryDao.getAllInventoryList().filter {
                com.example.data.util.InventoryStockChecker.isSellableAvailable(it)
            }
            val eventRows = inventoryPartEventDao.getLatestDormancyEventsByItem()
            com.example.data.util.DormancyBaseSnapshot(
                sellableItems = sellableItems,
                latestEventsByItem = com.example.data.util.InventoryDormancyUtil.indexEventsByItem(eventRows)
            )
        }

    override fun onCleared() {
        if (isExternalBarcodeManagerCreated) {
            externalBarcodeManager.release()
        }
        inventoryLookupDirectScanHandler = null
        stocktakingDirectScanHandler = null
        super.onCleared()
    }
}
