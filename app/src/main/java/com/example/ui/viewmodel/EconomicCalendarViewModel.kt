package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.api.EconomicCalendarApiClient
import com.example.data.model.EconomicCalendarItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EconomicCalendarUiState(
    val items: List<EconomicCalendarItem> = emptyList(),
    val filteredItems: List<EconomicCalendarItem> = emptyList(),
    val groupedByDate: Map<String, List<EconomicCalendarItem>> = emptyMap(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val selectedPeriod: String = "today", // "today", "yesterday", "tomorrow", "this_week", "next_week"
    val selectedCurrency: String = "ALL", // "ALL", "USD", "EUR", "GBP", "JPY", "AUD", "CAD", "CHF", "CNY", etc.
    val selectedImportance: String = "ALL", // "ALL", "high", "medium", "low"
    val selectedCategory: String = "ALL", // "ALL", "employment", "inflation", "economic_activity", "central_banks", "balance", "credit"
    val searchQuery: String = "",
    val onlyHighImpact: Boolean = false,
    val onlyBookmarked: Boolean = false,
    val bookmarkedOccurrenceIds: Set<Long> = emptySet(),
    val selectedDetailItem: EconomicCalendarItem? = null
)

class EconomicCalendarViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(EconomicCalendarUiState())
    val uiState: StateFlow<EconomicCalendarUiState> = _uiState.asStateFlow()

    init {
        loadCalendar()
    }

    fun loadCalendar(
        period: String = _uiState.value.selectedPeriod,
        currency: String = _uiState.value.selectedCurrency,
        importance: String = _uiState.value.selectedImportance,
        isRefresh: Boolean = false
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh,
                    isRefreshing = isRefresh,
                    errorMessage = null,
                    selectedPeriod = period,
                    selectedCurrency = currency,
                    selectedImportance = importance
                )
            }

            val result = EconomicCalendarApiClient.fetchCalendar(
                period = period,
                currency = if (currency == "ALL") null else currency,
                importance = if (importance == "ALL") null else importance
            )

            result.onSuccess { rawList ->
                _uiState.update { state ->
                    val filtered = applyLocalFilters(
                        rawList,
                        state.selectedCategory,
                        state.searchQuery,
                        state.onlyHighImpact,
                        state.onlyBookmarked,
                        state.bookmarkedOccurrenceIds
                    )
                    val grouped = groupItems(filtered)
                    state.copy(
                        items = rawList,
                        filteredItems = filtered,
                        groupedByDate = grouped,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null
                    )
                }
            }.onFailure { error ->
                val rawMsg = error.localizedMessage ?: error.message ?: "خطا در دریافت تقویم اقتصادی"
                val sanitizedMsg = rawMsg.replace("ntrading.ir", "Zarafzar", ignoreCase = true)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = sanitizedMsg
                    )
                }
            }
        }
    }

    fun setPeriod(period: String) {
        if (_uiState.value.selectedPeriod == period) return
        loadCalendar(period = period)
    }

    fun setCurrency(currency: String) {
        if (_uiState.value.selectedCurrency == currency) return
        loadCalendar(currency = currency)
    }

    fun setImportance(importance: String) {
        if (_uiState.value.selectedImportance == importance) return
        loadCalendar(importance = importance)
    }

    fun setCategory(category: String) {
        _uiState.update { state ->
            val newState = state.copy(selectedCategory = category)
            val filtered = applyLocalFilters(
                state.items,
                category,
                state.searchQuery,
                state.onlyHighImpact,
                state.onlyBookmarked,
                state.bookmarkedOccurrenceIds
            )
            newState.copy(
                filteredItems = filtered,
                groupedByDate = groupItems(filtered)
            )
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { state ->
            val newState = state.copy(searchQuery = query)
            val filtered = applyLocalFilters(
                state.items,
                state.selectedCategory,
                query,
                state.onlyHighImpact,
                state.onlyBookmarked,
                state.bookmarkedOccurrenceIds
            )
            newState.copy(
                filteredItems = filtered,
                groupedByDate = groupItems(filtered)
            )
        }
    }

    fun toggleOnlyHighImpact() {
        _uiState.update { state ->
            val newFlag = !state.onlyHighImpact
            val filtered = applyLocalFilters(
                state.items,
                state.selectedCategory,
                state.searchQuery,
                newFlag,
                state.onlyBookmarked,
                state.bookmarkedOccurrenceIds
            )
            state.copy(
                onlyHighImpact = newFlag,
                filteredItems = filtered,
                groupedByDate = groupItems(filtered)
            )
        }
    }

    fun toggleOnlyBookmarked() {
        _uiState.update { state ->
            val newFlag = !state.onlyBookmarked
            val filtered = applyLocalFilters(
                state.items,
                state.selectedCategory,
                state.searchQuery,
                state.onlyHighImpact,
                newFlag,
                state.bookmarkedOccurrenceIds
            )
            state.copy(
                onlyBookmarked = newFlag,
                filteredItems = filtered,
                groupedByDate = groupItems(filtered)
            )
        }
    }

    fun toggleBookmark(occurrenceId: Long) {
        _uiState.update { state ->
            val newBookmarks = if (state.bookmarkedOccurrenceIds.contains(occurrenceId)) {
                state.bookmarkedOccurrenceIds - occurrenceId
            } else {
                state.bookmarkedOccurrenceIds + occurrenceId
            }
            val filtered = applyLocalFilters(
                state.items,
                state.selectedCategory,
                state.searchQuery,
                state.onlyHighImpact,
                state.onlyBookmarked,
                newBookmarks
            )
            state.copy(
                bookmarkedOccurrenceIds = newBookmarks,
                filteredItems = filtered,
                groupedByDate = groupItems(filtered)
            )
        }
    }

    fun selectDetailItem(item: EconomicCalendarItem?) {
        _uiState.update { it.copy(selectedDetailItem = item) }
    }

    fun refresh(context: android.content.Context? = null) {
        context?.let {
            com.example.data.util.EconomicCalendarPreloader.preloadWithWebView(it, force = true)
        }
        loadCalendar(isRefresh = true)
    }

    private fun applyLocalFilters(
        list: List<EconomicCalendarItem>,
        category: String,
        query: String,
        onlyHigh: Boolean,
        onlyBookmarked: Boolean,
        bookmarkedIds: Set<Long>
    ): List<EconomicCalendarItem> {
        var res = list

        if (category != "ALL") {
            res = res.filter { it.category.equals(category, ignoreCase = true) }
        }

        if (onlyHigh) {
            res = res.filter { it.importance.equals("high", ignoreCase = true) }
        }

        if (onlyBookmarked) {
            res = res.filter { bookmarkedIds.contains(it.occurrenceId) }
        }

        if (query.isNotBlank()) {
            val q = query.trim().lowercase()
            res = res.filter {
                it.title.lowercase().contains(q) ||
                it.longName.lowercase().contains(q) ||
                it.countryNameFa.lowercase().contains(q) ||
                it.currency.lowercase().contains(q) ||
                it.categoryFa.lowercase().contains(q)
            }
        }

        return res
    }

    private fun groupItems(list: List<EconomicCalendarItem>): Map<String, List<EconomicCalendarItem>> {
        return list.groupBy {
            if (it.dayOfWeekFa.isNotBlank() && it.dateShamsi.isNotBlank()) {
                "${it.dayOfWeekFa} ${it.dateShamsi}"
            } else if (it.dateShamsi.isNotBlank()) {
                it.dateShamsi
            } else {
                "رویدادها"
            }
        }
    }
}
