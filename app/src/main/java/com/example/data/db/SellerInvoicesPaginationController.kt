package com.example.data.db

import com.example.data.util.InvoiceCardUiModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

data class SellerInvoicesPaginationState(
    val items: List<InvoiceCardUiModel> = emptyList(),
    val hasMore: Boolean = false,
    val lastCursorTimestamp: Long = 0L,
    val lastCursorId: Long = 0L,
    /** هر زمان هر عملیات Refresh (چه با تغییر فیلتر و چه تازه‌سازی پس‌زمینه با فیلتر ثابت) در حال اجرا باشد true است. */
    val isRefreshing: Boolean = true,
    /** تنها برای نمایش نشانگر بارگذاری تمام‌صفحه (بارگذاری اولیه یا تغییر فیلتر) true است تا در تازه‌سازی عادی، لیست و اسکرول پرش نداشته باشند. */
    val showBlockingLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    /** پس از خطای LoadMore برابر true می‌شود تا از حلقه Retry خودکار بی‌پایان جلوگیری شود؛ با تلاش مجدد دستی یا Refresh پاک می‌شود. */
    val autoLoadMorePaused: Boolean = false,
    val isRefreshError: Boolean = false,
    val loadedWindowSize: Int = InvoicePaginationRepository.DEFAULT_PAGE_SIZE,
    val activeFilterKey: String = "",
    val activeGeneration: Long = 0L,
    val lastErrorMessage: String? = null
)

/**
 * هماهنگ‌کننده تک‌مسیره و مقاوم در برابر Race Condition برای Refresh و LoadMore لیست فاکتورها:
 * - وضعیت اجرای Refresh (`isRefreshing`) از نمایش Loading تمام‌صفحه (`showBlockingLoading`) کاملاً تفکیک شده است.
 * - هنگام اجرای هر Refresh (حتی با فیلتر ثابت و لیست غیرخالی)، شروع `LoadMore` کاملاً ممنوع است.
 * - هر درخواست Refresh یا LoadMore شماره نسل یکتا و یکنواخت افزایشی (`requestGeneration`) می‌گیرد و
 *   تحت قفل `stateLock` در هر لحظه فقط یک درخواست معتبر اجازه تغییر لیست و Cursor را دارد.
 * - هنگام تغییر فیلتر، آیتم‌های فیلتر قبلی فوراً پاک می‌شوند تا زیر عنوان فیلتر جدید نمایش داده نشوند.
 * - در صورت خطا، پرچم‌ها با `try / finally` آزاد می‌شوند، حلقه Retry خودکار بی‌پایان ایجاد نمی‌شود و
 *   امکان تلاش مجدد دستی از طریق `retry()` فراهم است.
 */
class SellerInvoicesPaginationController(
    private val scope: CoroutineScope,
    private val pageSize: Int = InvoicePaginationRepository.DEFAULT_PAGE_SIZE,
    private val maxAutoRefreshWindow: Int = DEFAULT_MAX_AUTO_REFRESH_WINDOW,
    private val pageLoader: suspend (
        selectedFilterTab: Int,
        selectedTypeFilter: String,
        searchQuery: String,
        cursorTimestamp: Long?,
        cursorId: Long?,
        pageSize: Int
    ) -> InvoicePageResult
) {
    companion object {
        const val DEFAULT_MAX_AUTO_REFRESH_WINDOW = 200
    }

    private data class QueryParams(
        val selectedFilterTab: Int = 0,
        val selectedTypeFilter: String = "ALL",
        val searchQuery: String = ""
    ) {
        val filterKey: String get() = "$selectedFilterTab|$selectedTypeFilter|$searchQuery"
    }

    private val stateLock = Any()
    private val requestGeneration = AtomicLong(0L)
    private val _state = MutableStateFlow(
        SellerInvoicesPaginationState(
            loadedWindowSize = pageSize.coerceAtLeast(1)
        )
    )
    val state: StateFlow<SellerInvoicesPaginationState> = _state.asStateFlow()

    @Volatile
    private var currentParams: QueryParams = QueryParams()

    @Volatile
    private var lastVisibleEndIndex: Int = -1

    @Volatile
    private var activeJob: Job? = null

    fun requestRefresh(
        selectedFilterTab: Int,
        selectedTypeFilter: String,
        searchQuery: String,
        visibleEndIndex: Int = -1
    ): Job {
        val nextParams = QueryParams(
            selectedFilterTab = selectedFilterTab,
            selectedTypeFilter = selectedTypeFilter,
            searchQuery = searchQuery
        )
        val safePageSize = pageSize.coerceAtLeast(1)
        val gen: Long
        val targetSize: Int

        synchronized(stateLock) {
            gen = requestGeneration.incrementAndGet()
            val prevState = _state.value
            val isFilterChanged = nextParams.filterKey != prevState.activeFilterKey
            currentParams = nextParams
            lastVisibleEndIndex = if (isFilterChanged) -1 else visibleEndIndex

            // لغو قطعی هر Refresh یا LoadMore قبلی در حال اجرا
            activeJob?.cancel()
            activeJob = null

            targetSize = if (isFilterChanged) {
                safePageSize
            } else {
                computeBoundedRefreshWindow(
                    loadedWindowSize = prevState.loadedWindowSize,
                    visibleEndIndex = visibleEndIndex,
                    safePageSize = safePageSize
                )
            }

            _state.update { s ->
                if (isFilterChanged) {
                    // هنگام تغییر فیلتر، آیتم‌ها و Cursor قبلی فوراً پاک می‌شوند تا زیر عنوان فیلتر جدید نمایش داده نشوند
                    s.copy(
                        items = emptyList(),
                        hasMore = false,
                        lastCursorTimestamp = 0L,
                        lastCursorId = 0L,
                        activeFilterKey = nextParams.filterKey,
                        activeGeneration = gen,
                        loadedWindowSize = safePageSize,
                        isRefreshing = true,
                        showBlockingLoading = true,
                        isLoadingMore = false,
                        autoLoadMorePaused = false,
                        isRefreshError = false,
                        lastErrorMessage = null
                    )
                } else {
                    // در Refresh با فیلتر ثابت، لیست فعلی برای حفظ اسکرول باقی می‌ماند ولی isRefreshing=true
                    // مانع شروع هرگونه LoadMore هم‌زمان با Cursor قبلی می‌شود.
                    s.copy(
                        activeFilterKey = nextParams.filterKey,
                        activeGeneration = gen,
                        loadedWindowSize = targetSize,
                        isRefreshing = true,
                        showBlockingLoading = s.items.isEmpty(),
                        isLoadingMore = false,
                        autoLoadMorePaused = false,
                        isRefreshError = false,
                        lastErrorMessage = null
                    )
                }
            }
        }

        val job = scope.launch {
            try {
                val pageResult = pageLoader(
                    nextParams.selectedFilterTab,
                    nextParams.selectedTypeFilter,
                    nextParams.searchQuery,
                    null,
                    null,
                    targetSize
                )
                synchronized(stateLock) {
                    if (requestGeneration.get() != gen) return@launch
                    _state.update { s ->
                        s.copy(
                            items = pageResult.items,
                            hasMore = pageResult.hasMore,
                            lastCursorTimestamp = pageResult.lastTimestamp,
                            lastCursorId = pageResult.lastId,
                            loadedWindowSize = pageResult.items.size.coerceAtLeast(safePageSize),
                            isRefreshing = false,
                            showBlockingLoading = false,
                            isLoadingMore = false,
                            autoLoadMorePaused = false,
                            isRefreshError = false,
                            activeGeneration = gen,
                            lastErrorMessage = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                synchronized(stateLock) {
                    if (requestGeneration.get() == gen) {
                        _state.update { s ->
                            s.copy(
                                isRefreshing = false,
                                showBlockingLoading = false,
                                isLoadingMore = false,
                                autoLoadMorePaused = true,
                                isRefreshError = true,
                                lastErrorMessage = t.message ?: t::class.java.simpleName
                            )
                        }
                    }
                }
            } finally {
                synchronized(stateLock) {
                    if (requestGeneration.get() == gen) {
                        _state.update { s ->
                            if (s.isRefreshing || s.showBlockingLoading || s.isLoadingMore) {
                                s.copy(
                                    isRefreshing = false,
                                    showBlockingLoading = false,
                                    isLoadingMore = false
                                )
                            } else {
                                s
                            }
                        }
                    }
                }
            }
        }
        synchronized(stateLock) {
            if (requestGeneration.get() == gen) {
                activeJob = job
            } else {
                job.cancel()
            }
        }
        return job
    }

    fun requestLoadMore(isManualRetry: Boolean = false): Job? {
        val safePageSize = pageSize.coerceAtLeast(1)
        val loadGen: Long
        val params: QueryParams
        val cursorTs: Long
        val cursorId: Long

        synchronized(stateLock) {
            val snap = _state.value
            if (snap.isRefreshing ||
                snap.isLoadingMore ||
                snap.isRefreshError ||
                !snap.hasMore ||
                snap.lastCursorId <= 0L ||
                snap.activeGeneration == 0L ||
                (!isManualRetry && snap.autoLoadMorePaused)
            ) {
                return null
            }

            // اختصاص شماره نسل جدید و یکتا به LoadMore تا هرگز با Refresh هم‌نسل نباشد
            loadGen = requestGeneration.incrementAndGet()
            params = currentParams
            cursorTs = snap.lastCursorTimestamp
            cursorId = snap.lastCursorId

            _state.update { s ->
                s.copy(
                    isLoadingMore = true,
                    autoLoadMorePaused = false,
                    isRefreshError = false,
                    lastErrorMessage = null,
                    activeGeneration = loadGen
                )
            }
        }

        val job = scope.launch {
            try {
                val next = pageLoader(
                    params.selectedFilterTab,
                    params.selectedTypeFilter,
                    params.searchQuery,
                    cursorTs,
                    cursorId,
                    safePageSize
                )
                synchronized(stateLock) {
                    if (requestGeneration.get() != loadGen) return@launch
                    _state.update { s ->
                        if (next.items.isEmpty()) {
                            s.copy(
                                hasMore = false,
                                isLoadingMore = false,
                                autoLoadMorePaused = false,
                                isRefreshError = false,
                                lastErrorMessage = null
                            )
                        } else {
                            val existingIds = HashSet<Long>(s.items.size + next.items.size)
                            for (card in s.items) {
                                existingIds.add(card.invoice.id)
                            }
                            val deduped = ArrayList<InvoiceCardUiModel>(next.items.size)
                            for (card in next.items) {
                                if (existingIds.add(card.invoice.id)) {
                                    deduped.add(card)
                                }
                            }
                            val merged = if (deduped.isEmpty()) s.items else s.items + deduped
                            s.copy(
                                items = merged,
                                hasMore = next.hasMore,
                                lastCursorTimestamp = next.lastTimestamp,
                                lastCursorId = next.lastId,
                                loadedWindowSize = merged.size,
                                isLoadingMore = false,
                                autoLoadMorePaused = false,
                                isRefreshError = false,
                                lastErrorMessage = null
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                synchronized(stateLock) {
                    if (requestGeneration.get() == loadGen) {
                        _state.update { s ->
                            s.copy(
                                isLoadingMore = false,
                                autoLoadMorePaused = true,
                                isRefreshError = false,
                                lastErrorMessage = t.message ?: t::class.java.simpleName
                            )
                        }
                    }
                }
            } finally {
                synchronized(stateLock) {
                    if (requestGeneration.get() == loadGen) {
                        _state.update { s ->
                            if (s.isLoadingMore) s.copy(isLoadingMore = false) else s
                        }
                    }
                }
            }
        }
        synchronized(stateLock) {
            if (requestGeneration.get() == loadGen) {
                activeJob = job
            } else {
                job.cancel()
            }
        }
        return job
    }

    /**
     * تلاش مجدد دستی پس از خطای Refresh یا LoadMore بدون ایجاد حلقه Retry خودکار بی‌پایان.
     */
    fun retry(): Job? {
        val snap = _state.value
        if (snap.isRefreshing || snap.isLoadingMore) return null
        return if (snap.isRefreshError || snap.items.isEmpty()) {
            val params = currentParams
            requestRefresh(
                selectedFilterTab = params.selectedFilterTab,
                selectedTypeFilter = params.selectedTypeFilter,
                searchQuery = params.searchQuery,
                visibleEndIndex = lastVisibleEndIndex
            )
        } else {
            requestLoadMore(isManualRetry = true)
        }
    }

    fun cancelAll() {
        synchronized(stateLock) {
            requestGeneration.incrementAndGet()
            activeJob?.cancel()
            activeJob = null
            _state.update {
                it.copy(
                    isRefreshing = false,
                    showBlockingLoading = false,
                    isLoadingMore = false
                )
            }
        }
    }

    private fun computeBoundedRefreshWindow(
        loadedWindowSize: Int,
        visibleEndIndex: Int,
        safePageSize: Int
    ): Int {
        val currentLoaded = loadedWindowSize.coerceAtLeast(safePageSize)
        val cap = maxAutoRefreshWindow.coerceAtLeast(safePageSize)
        if (visibleEndIndex >= 0) {
            // حفظ دقیق محدوده قابل مشاهده کاربر به اضافه یک صفحه حاشیه، بدون بازخوانی ناگهانی ۵۰۰۰ ردیف هنگام بودن در بالای لیست
            val visibleNeed = (visibleEndIndex + 1 + safePageSize).coerceAtLeast(safePageSize)
            return minOf(currentLoaded, maxOf(cap, visibleNeed))
        }
        return minOf(currentLoaded, cap)
    }
}
