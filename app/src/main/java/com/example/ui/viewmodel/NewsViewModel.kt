package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.api.NewsApiClient
import com.example.data.model.NewsItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

import com.example.data.util.GoogleTranslateHelper

data class NewsUiState(
    val newsList: List<NewsItem> = emptyList(),
    val selectedCategory: String = "all", // "all", "commodities", "crypto", "forex", "markets", "economy", "iran", "world", "technology"
    val searchQuery: String = "",
    val sortOrder: String = "newest", // "newest", "oldest"
    val selectedXAccount: String? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val totalItems: Int = 0,
    val selectedNewsDetail: NewsItem? = null,
    val isTranslatingNewsId: String? = null,
    val bookmarkedIds: Set<String> = emptySet(),
    val onlyBookmarked: Boolean = false,
    val subscribedPersonalities: Set<String> = emptySet(),
    val isNotificationSettingsOpen: Boolean = false,
    val checkIntervalMinutes: Long = 30L
)

class NewsViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("gold_news_bookmarks_prefs", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(NewsUiState())
    val uiState: StateFlow<NewsUiState> = _uiState.asStateFlow()

    private var searchDebounceJob: Job? = null

    init {
        loadBookmarks()
        loadPersonalitySubscriptions()
        loadCheckInterval()
        loadNews(page = 1, isRefresh = false)
    }

    private fun loadBookmarks() {
        val saved = prefs.getStringSet("bookmarked_ids", emptySet()) ?: emptySet()
        _uiState.update { it.copy(bookmarkedIds = saved) }
    }

    private fun loadPersonalitySubscriptions() {
        val saved = prefs.getStringSet("subscribed_personalities", emptySet()) ?: emptySet()
        _uiState.update { it.copy(subscribedPersonalities = saved) }
    }

    private fun loadCheckInterval() {
        val context = getApplication<Application>().applicationContext
        val interval = com.example.data.alert.NewsAlertManager.getCheckIntervalMinutes(context)
        _uiState.update { it.copy(checkIntervalMinutes = interval) }
    }

    fun setCheckIntervalMinutes(minutes: Long) {
        val context = getApplication<Application>().applicationContext
        com.example.data.alert.NewsAlertManager.setCheckIntervalMinutes(context, minutes)
        _uiState.update { it.copy(checkIntervalMinutes = minutes) }
    }

    fun togglePersonalityNotification(username: String): Boolean {
        val context = getApplication<Application>().applicationContext
        val current = _uiState.value.subscribedPersonalities.toMutableSet()
        val isNowSubscribed = if (current.any { it.equals(username, ignoreCase = true) }) {
            current.removeAll { it.equals(username, ignoreCase = true) }
            com.example.data.alert.NewsAlertManager.removePersonalityActivation(context, username)
            false
        } else {
            current.add(username)
            com.example.data.alert.NewsAlertManager.recordPersonalityActivation(context, username)
            true
        }
        prefs.edit().putStringSet("subscribed_personalities", current).apply()
        _uiState.update { it.copy(subscribedPersonalities = current) }
        syncNewsAlertWorker(current)
        return isNowSubscribed
    }

    fun setPersonalityNotification(username: String, enabled: Boolean) {
        val context = getApplication<Application>().applicationContext
        val current = _uiState.value.subscribedPersonalities.toMutableSet()
        if (enabled) {
            if (!current.any { it.equals(username, ignoreCase = true) }) {
                current.add(username)
            }
            com.example.data.alert.NewsAlertManager.recordPersonalityActivation(context, username)
        } else {
            current.removeAll { it.equals(username, ignoreCase = true) }
            com.example.data.alert.NewsAlertManager.removePersonalityActivation(context, username)
        }
        prefs.edit().putStringSet("subscribed_personalities", current).apply()
        _uiState.update { it.copy(subscribedPersonalities = current) }
        syncNewsAlertWorker(current)
    }

    fun setAllPersonalitiesNotifications(enabled: Boolean, allUsernames: List<String>) {
        val context = getApplication<Application>().applicationContext
        val current = if (enabled) allUsernames.toSet() else emptySet()
        if (enabled) {
            allUsernames.forEach { com.example.data.alert.NewsAlertManager.recordPersonalityActivation(context, it) }
        } else {
            allUsernames.forEach { com.example.data.alert.NewsAlertManager.removePersonalityActivation(context, it) }
        }
        prefs.edit().putStringSet("subscribed_personalities", current).apply()
        _uiState.update { it.copy(subscribedPersonalities = current) }
        syncNewsAlertWorker(current)
    }

    private fun syncNewsAlertWorker(subscribed: Set<String>) {
        val context = getApplication<Application>().applicationContext
        if (subscribed.isNotEmpty()) {
            com.example.data.alert.NewsAlertManager.schedulePeriodicCheck(context)
        } else {
            com.example.data.alert.NewsAlertManager.cancelPeriodicCheck(context)
        }
    }

    fun setNotificationSettingsOpen(isOpen: Boolean) {
        _uiState.update { it.copy(isNotificationSettingsOpen = isOpen) }
    }

    fun toggleBookmark(newsId: String) {
        val current = _uiState.value.bookmarkedIds.toMutableSet()
        if (current.contains(newsId)) {
            current.remove(newsId)
        } else {
            current.add(newsId)
        }
        prefs.edit().putStringSet("bookmarked_ids", current).apply()
        _uiState.update { it.copy(bookmarkedIds = current) }
    }

    fun setOnlyBookmarked(only: Boolean) {
        _uiState.update { it.copy(onlyBookmarked = only) }
    }

    fun selectCategory(categoryKey: String) {
        if (_uiState.value.selectedCategory == categoryKey && !_uiState.value.onlyBookmarked) return
        _uiState.update {
            it.copy(
                selectedCategory = categoryKey,
                currentPage = 1,
                onlyBookmarked = false
            )
        }
        loadNews(page = 1, isRefresh = false)
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchDebounceJob?.cancel()
        searchDebounceJob = viewModelScope.launch {
            delay(500L) // Debounce 500ms
            loadNews(page = 1, isRefresh = false)
        }
    }

    fun clearSearch() {
        searchDebounceJob?.cancel()
        if (_uiState.value.searchQuery.isNotEmpty()) {
            _uiState.update { it.copy(searchQuery = "", currentPage = 1) }
            loadNews(page = 1, isRefresh = false)
        }
    }

    fun setSortOrder(sort: String) {
        if (_uiState.value.sortOrder == sort) return
        _uiState.update { it.copy(sortOrder = sort, currentPage = 1) }
        loadNews(page = 1, isRefresh = false)
    }

    fun setXAccountFilter(account: String?) {
        _uiState.update { it.copy(selectedXAccount = account, currentPage = 1) }
        loadNews(page = 1, isRefresh = false)
    }

    fun selectNewsDetail(item: NewsItem?) {
        _uiState.update { it.copy(selectedNewsDetail = item) }
        // If the selected item is in English and doesn't have translation yet, auto-translate with Google Translate
        if (item != null && item.content.isNotBlank() && (item.aiTranslation.isBlank() || GoogleTranslateHelper.isEnglishText(item.aiTranslation))) {
            translateNewsWithGoogle(item)
        }
    }

    fun translateNewsWithGoogle(item: NewsItem) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTranslatingNewsId = item.id) }
            val translatedItem = GoogleTranslateHelper.translateNewsItem(item)

            _uiState.update { state ->
                val updatedList = state.newsList.map {
                    if (it.id == item.id) translatedItem else it
                }
                val updatedSelected = if (state.selectedNewsDetail?.id == item.id) translatedItem else state.selectedNewsDetail
                state.copy(
                    newsList = updatedList,
                    selectedNewsDetail = updatedSelected,
                    isTranslatingNewsId = null
                )
            }
        }
    }

    fun refreshNews() {
        loadNews(page = 1, isRefresh = true)
    }

    fun loadNextPage() {
        val current = _uiState.value
        if (current.isLoading || current.currentPage >= current.totalPages) return
        loadNews(page = current.currentPage + 1, isRefresh = false, append = true)
    }

    fun loadNews(page: Int = 1, isRefresh: Boolean = false, append: Boolean = false) {
        viewModelScope.launch {
            if (isRefresh) {
                _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            } else if (!append) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }

            val categoryParam = if (_uiState.value.selectedCategory == "all") null else _uiState.value.selectedCategory
            val searchParam = _uiState.value.searchQuery.ifBlank { null }
            val sortParam = _uiState.value.sortOrder
            val xAccountParam = _uiState.value.selectedXAccount

            val response = NewsApiClient.fetchNews(
                category = categoryParam,
                search = searchParam,
                sort = sortParam,
                page = page,
                limit = 20,
                xAccount = xAccountParam
            )

            if (response.status == "success") {
                val newList = if (append) {
                    val existing = _uiState.value.newsList.toMutableList()
                    val existingIds = existing.map { it.id }.toSet()
                    for (item in response.data) {
                        if (!existingIds.contains(item.id)) {
                            existing.add(item)
                        }
                    }
                    existing
                } else {
                    response.data
                }

                _uiState.update {
                    it.copy(
                        newsList = newList,
                        currentPage = response.page,
                        totalPages = response.totalPages,
                        totalItems = response.totalItems,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null
                    )
                }
            } else {
                val rawError = response.errorMessage ?: "خطا در دریافت لیست اخبار"
                val sanitizedError = rawError.replace("ntrading.ir", "Zarafzar", ignoreCase = true)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = if (it.newsList.isEmpty()) sanitizedError else null
                    )
                }
            }
        }
    }
}
