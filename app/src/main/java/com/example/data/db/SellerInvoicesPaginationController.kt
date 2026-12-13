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
    val isRefreshing: Boolean = true,
    val isLoadingMore: Boolean = false,
    val loadedWindowSize: Int = InvoicePaginationRepository.DEFAULT_PAGE_SIZE,
    val activeFilterKey: String = "",
    val activeGeneration: Long = 0L,
    val lastErrorMessage: String? = null
)

/**
 * هماهنگ‌کننده تک‌مسیره و مقاوم در برابر Race Condition برای Refresh و LoadMore لیست فاکتورها:
 * - تنها یک generation یکنواخت افزایشی (`requestGeneration`) تمام درخواست‌ها را اعتبارسنجی می‌کند.
 * - تغییر فیلتر/جستجو یا invalidation دیتابیس، هر عملیات LoadMore یا Refresh قدیمی در حال اجرا را
 *   بلافاصله لغو می‌کند تا هیچ نتیجه قدیمی وارد وضعیت جدید نشود.
 * - آزادسازی پرچم‌های `isRefreshing` و `isLoadingMore` با `try / finally` در صورت خطا یا لغو تضمین می‌شود.
 * - LoadMore هرگز خود را در اثر تغییر وضعیت `isLoadingMore` لغو نمی‌کند.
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
        val gen = requestGeneration.incrementAndGet()
        val prevState = _state.value
        val isFilterChanged = nextParams.filterKey != prevState.activeFilterKey
        currentParams = nextParams

        // لغو قطعی هر Refresh یا LoadMore قبلی در حال اجرا
        activeJob?.cancel()

        val safePageSize = pageSize.coerceAtLeast(1)
        val targetSize = if (isFilterChanged) {
            safePageSize
        } else {
            computeBoundedRefreshWindow(
                loadedWindowSize = prevState.loadedWindowSize,
                visibleEndIndex = visibleEndIndex,
                safePageSize = safePageSize
            )
        }

        _state.update { s ->
            s.copy(
                activeFilterKey = nextParams.filterKey,
                activeGeneration = gen,
                loadedWindowSize = if (isFilterChanged) safePageSize else targetSize,
                isRefreshing = isFilterChanged || s.items.isEmpty(),
                isLoadingMore = false,
                lastErrorMessage = null
            )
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
                if (requestGeneration.get() != gen) return@launch
                _state.update { s ->
                    if (requestGeneration.get() != gen) {
                        s
                    } else {
                        s.copy(
                            items = pageResult.items,
                            hasMore = pageResult.hasMore,
                            lastCursorTimestamp = pageResult.lastTimestamp,
                            lastCursorId = pageResult.lastId,
                            loadedWindowSize = pageResult.items.size.coerceAtLeast(safePageSize),
                            isRefreshing = false,
                            isLoadingMore = false,
                            activeGeneration = gen,
                            lastErrorMessage = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (requestGeneration.get() == gen) {
                    _state.update { s ->
                        s.copy(
                            isRefreshing = false,
                            isLoadingMore = false,
                            lastErrorMessage = t.message ?: t::class.java.simpleName
                        )
                    }
                }
            } finally {
                if (requestGeneration.get() == gen) {
                    _state.update { s ->
                        if (s.isRefreshing || s.isLoadingMore) {
                            s.copy(isRefreshing = false, isLoadingMore = false)
                        } else {
                            s
                        }
                    }
                }
            }
        }
        activeJob = job
        return job
    }

    fun requestLoadMore(): Job? {
        val snap = _state.value
        if (snap.isRefreshing || snap.isLoadingMore || !snap.hasMore || snap.lastCursorId <= 0L) {
            return null
        }
        val expectedGen = requestGeneration.get()
        if (expectedGen == 0L) return null
        val params = currentParams
        val cursorTs = snap.lastCursorTimestamp
        val cursorId = snap.lastCursorId
        val safePageSize = pageSize.coerceAtLeast(1)

        _state.update { s ->
            if (requestGeneration.get() != expectedGen || s.isRefreshing || s.isLoadingMore || !s.hasMore) {
                s
            } else {
                s.copy(isLoadingMore = true, lastErrorMessage = null)
            }
        }
        if (!_state.value.isLoadingMore) return null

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
                if (requestGeneration.get() != expectedGen) return@launch
                _state.update { s ->
                    if (requestGeneration.get() != expectedGen) {
                        s
                    } else if (next.items.isEmpty()) {
                        s.copy(
                            hasMore = false,
                            isLoadingMore = false,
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
                            lastErrorMessage = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (requestGeneration.get() == expectedGen) {
                    _state.update { s ->
                        s.copy(
                            isLoadingMore = false,
                            lastErrorMessage = t.message ?: t::class.java.simpleName
                        )
                    }
                }
            } finally {
                if (requestGeneration.get() == expectedGen) {
                    _state.update { s ->
                        if (s.isLoadingMore) s.copy(isLoadingMore = false) else s
                    }
                }
            }
        }
        activeJob = job
        return job
    }

    fun cancelAll() {
        requestGeneration.incrementAndGet()
        activeJob?.cancel()
        activeJob = null
        _state.update { it.copy(isRefreshing = false, isLoadingMore = false) }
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
