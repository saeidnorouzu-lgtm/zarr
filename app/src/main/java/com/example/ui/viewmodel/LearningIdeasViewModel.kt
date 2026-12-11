package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.api.TradingViewApiClient
import com.example.data.model.LearningIdeaDetail
import com.example.data.model.LearningIdeaItem
import com.example.data.util.GoogleTranslateHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class LearningIdeasUiState(
    val ideas: List<LearningIdeaItem> = emptyList(),
    val filteredIdeas: List<LearningIdeaItem> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isTranslatingList: Boolean = false,
    val errorMessage: String? = null,
    val filterDate: String = "today", // today, all, yesterday, week, month
    val searchQuery: String = "",
    val sortBy: String = "date", // date, title, author
    val sortOrder: String = "desc", // desc, asc
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val totalCount: Int = 0,
    val bookmarkedIdeaLinks: Set<String> = emptySet(),
    val onlyBookmarked: Boolean = false,
    // Detail sheet states
    val selectedIdea: LearningIdeaItem? = null,
    val selectedIdeaDetail: LearningIdeaDetail? = null,
    val isLoadingDetail: Boolean = false,
    val detailErrorMessage: String? = null,
    val translatedContent: String? = null,
    val isTranslating: Boolean = false,
    val showTranslation: Boolean = false,
    val translationError: String? = null
)

class LearningIdeasViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("learning_ideas_prefs", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(LearningIdeasUiState())
    val uiState: StateFlow<LearningIdeasUiState> = _uiState.asStateFlow()

    init {
        loadBookmarks()
        loadIdeas()
    }

    private fun loadBookmarks() {
        val saved = prefs.getStringSet("bookmarked_ideas", emptySet()) ?: emptySet()
        _uiState.update { it.copy(bookmarkedIdeaLinks = saved) }
    }

    fun toggleBookmark(link: String) {
        val current = _uiState.value.bookmarkedIdeaLinks.toMutableSet()
        if (current.contains(link)) {
            current.remove(link)
        } else {
            current.add(link)
        }
        prefs.edit().putStringSet("bookmarked_ideas", current).apply()
        _uiState.update {
            val updated = it.copy(bookmarkedIdeaLinks = current)
            updated.copy(filteredIdeas = applyLocalFilters(updated.ideas, updated))
        }
    }

    fun toggleOnlyBookmarked() {
        _uiState.update {
            val newState = !it.onlyBookmarked
            val updated = it.copy(onlyBookmarked = newState)
            updated.copy(filteredIdeas = applyLocalFilters(updated.ideas, updated))
        }
    }

    private val translationMemoryCache = ConcurrentHashMap<String, String>()

    private var fetchIdeasJob: kotlinx.coroutines.Job? = null

    fun loadIdeas(isRefresh: Boolean = false, page: Int = 1, append: Boolean = false) {
        if (!append) {
            fetchIdeasJob?.cancel()
        }
        val targetFilter = _uiState.value.filterDate
        fetchIdeasJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && !append,
                    isRefreshing = isRefresh,
                    currentPage = page,
                    errorMessage = null
                )
            }

            val current = _uiState.value
            val result = TradingViewApiClient.fetchIdeas(
                filterDate = current.filterDate,
                search = current.searchQuery,
                sortBy = current.sortBy,
                sortOrder = current.sortOrder,
                page = page,
                perPage = 50
            )

            result.onSuccess { response ->
                // ۱. نمایش فوری داده‌ها به کاربر بدون ایجاد وقفه
                _uiState.update { state ->
                    if (state.filterDate != targetFilter) return@update state
                    val newIdeas = if (append) {
                        (state.ideas + response.data).distinctBy { it.id }
                    } else {
                        response.data
                    }
                    val filtered = applyLocalFilters(newIdeas, state)
                    state.copy(
                        ideas = newIdeas,
                        filteredIdeas = filtered,
                        isLoading = false,
                        isRefreshing = false,
                        totalCount = response.total,
                        currentPage = response.page,
                        totalPages = response.totalPages,
                        errorMessage = null
                    )
                }

                // ۲. ترجمه تدریجی عناوین و خلاصه در پس‌زمینه
                launch {
                    val translatedBatch = translateItemsTitleAndSummary(response.data)
                    _uiState.update { state ->
                        if (state.filterDate != targetFilter) return@update state
                        val transMap = translatedBatch.associateBy { it.id }
                        val updatedIdeas = state.ideas.map { transMap[it.id] ?: it }
                        val filtered = applyLocalFilters(updatedIdeas, state)
                        state.copy(
                            ideas = updatedIdeas,
                            filteredIdeas = filtered,
                            isTranslatingList = false
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    if (it.filterDate != targetFilter) return@update it
                    val rawMsg = err.message ?: "خطا در دریافت ایده‌های تحلیلی"
                    val sanitizedError = rawMsg
                        .replace("ntrading.ir", "zarafzar", ignoreCase = true)
                        .replace("ntrading", "zarafzar", ignoreCase = true)
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isTranslatingList = false,
                        errorMessage = sanitizedError
                    )
                }
            }
        }
    }

    fun loadMoreIdeas() {
        val current = _uiState.value
        if (current.isLoading || current.isRefreshing || current.currentPage >= current.totalPages) return
        loadIdeas(isRefresh = false, page = current.currentPage + 1, append = true)
    }

    fun setFilterDate(filter: String) {
        if (_uiState.value.filterDate == filter) return
        _uiState.update {
            it.copy(
                filterDate = filter,
                currentPage = 1,
                ideas = emptyList(),
                filteredIdeas = emptyList(),
                isLoading = true,
                errorMessage = null
            )
        }
        loadIdeas(isRefresh = false, page = 1, append = false)
    }

    fun setSortBy(sortBy: String) {
        if (_uiState.value.sortBy == sortBy) {
            // Toggle order
            val newOrder = if (_uiState.value.sortOrder == "desc") "asc" else "desc"
            _uiState.update { it.copy(sortOrder = newOrder, currentPage = 1) }
        } else {
            _uiState.update { it.copy(sortBy = sortBy, sortOrder = "desc", currentPage = 1) }
        }
        loadIdeas(isRefresh = true)
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { state ->
            val updated = state.copy(searchQuery = query)
            updated.copy(filteredIdeas = applyLocalFilters(state.ideas, updated))
        }
    }

    fun clearSearch() {
        _uiState.update { state ->
            val updated = state.copy(searchQuery = "")
            updated.copy(filteredIdeas = applyLocalFilters(state.ideas, updated))
        }
    }

    fun selectIdea(item: LearningIdeaItem) {
        val initialSummaryFa = item.translatedSummary ?: if (!GoogleTranslateHelper.isEnglishText(item.summary)) item.summary else null
        _uiState.update {
            it.copy(
                selectedIdea = item,
                selectedIdeaDetail = null,
                isLoadingDetail = true,
                detailErrorMessage = null,
                translatedContent = initialSummaryFa,
                isTranslating = true,
                showTranslation = true
            )
        }
        loadIdeaDetail(item.link)
    }

    fun clearSelectedIdea() {
        _uiState.update {
            it.copy(
                selectedIdea = null,
                selectedIdeaDetail = null,
                isLoadingDetail = false,
                detailErrorMessage = null,
                translatedContent = null,
                isTranslating = false,
                showTranslation = true
            )
        }
    }

    private fun loadIdeaDetail(url: String) {
        viewModelScope.launch {
            val result = TradingViewApiClient.fetchIdeaDetail(url)
            result.onSuccess { detail ->
                _uiState.update {
                    it.copy(
                        selectedIdeaDetail = detail,
                        isLoadingDetail = false,
                        detailErrorMessage = null,
                        showTranslation = true
                    )
                }
                // ترجمه خودکار به فارسی در صورت انگلیسی بودن متن
                if (GoogleTranslateHelper.isEnglishText(detail.content)) {
                    translateCurrentDetail(detail.content, forceShow = true)
                } else if (detail.content.isNotBlank()) {
                    _uiState.update {
                        it.copy(
                            translatedContent = detail.content,
                            isTranslating = false
                        )
                    }
                } else {
                    _uiState.update { it.copy(isTranslating = false) }
                }
            }.onFailure { err ->
                _uiState.update {
                    val rawMsg = err.message ?: "خطا در دریافت متن کامل ایده"
                    val sanitizedError = rawMsg
                        .replace("ntrading.ir", "zarafzar", ignoreCase = true)
                        .replace("ntrading", "zarafzar", ignoreCase = true)
                    it.copy(
                        isLoadingDetail = false,
                        isTranslating = false,
                        detailErrorMessage = sanitizedError
                    )
                }
            }
        }
    }

    fun toggleTranslation() {
        val current = _uiState.value
        if (current.translatedContent != null) {
            _uiState.update { it.copy(showTranslation = !it.showTranslation) }
        } else {
            val content = current.selectedIdeaDetail?.content?.takeIf { it.isNotBlank() }
                ?: current.selectedIdea?.summary ?: ""
            if (content.isNotBlank()) {
                translateCurrentDetail(content, forceShow = true)
            }
        }
    }

    /**
     * تلاش مجدد برای دریافت ترجمه فارسی در صورت بروز خطا یا قطع ارتباط
     */
    fun retryTranslation() {
        val current = _uiState.value
        val textToTranslate = current.selectedIdeaDetail?.content?.takeIf { it.isNotBlank() }
            ?: current.selectedIdea?.summary
            ?: ""
        if (textToTranslate.isNotBlank()) {
            translationMemoryCache.remove(textToTranslate)
            translateCurrentDetail(textToTranslate, forceShow = true)
        }
    }

    private fun translateCurrentDetail(content: String, forceShow: Boolean = true) {
        if (content.isBlank()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTranslating = true,
                    translationError = null,
                    showTranslation = if (forceShow) true else it.showTranslation
                )
            }
            val cached = translationMemoryCache[content]
            if (!cached.isNullOrBlank()) {
                _uiState.update {
                    it.copy(
                        translatedContent = cached,
                        isTranslating = false,
                        showTranslation = true,
                        translationError = null
                    )
                }
                return@launch
            }

            val res = GoogleTranslateHelper.translateText(content, "auto", "fa")
            res.onSuccess { faText ->
                if (faText.isNotBlank()) {
                    translationMemoryCache[content] = faText
                    _uiState.update {
                        it.copy(
                            translatedContent = faText,
                            isTranslating = false,
                            showTranslation = true,
                            translationError = null
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isTranslating = false,
                            translationError = "ترجمه دریافت نشد. لطفا دکمه تلاش مجدد را بزنید."
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    val rawMsg = err.message ?: "خطا در اتصال به سرویس ترجمه"
                    val sanitizedError = rawMsg
                        .replace("ntrading.ir", "zarafzar", ignoreCase = true)
                        .replace("ntrading", "zarafzar", ignoreCase = true)
                    it.copy(
                        isTranslating = false,
                        translationError = sanitizedError
                    )
                }
            }
        }
    }

    private suspend fun translateSingleTextCached(text: String): String? {
        if (text.isBlank()) return null
        if (!GoogleTranslateHelper.isEnglishText(text)) return text

        val cached = translationMemoryCache[text]
        if (!cached.isNullOrBlank()) return cached

        val res = GoogleTranslateHelper.translateText(text, "auto", "fa")
        val translated = res.getOrNull()
        if (!translated.isNullOrBlank()) {
            translationMemoryCache[text] = translated
            return translated
        }
        return null
    }

    private suspend fun translateItemsTitleAndSummary(items: List<LearningIdeaItem>): List<LearningIdeaItem> = withContext(Dispatchers.IO) {
        items.map { item ->
            async {
                val transTitle = translateSingleTextCached(item.title)
                val transSummary = translateSingleTextCached(item.summary)
                item.copy(
                    translatedTitle = transTitle,
                    translatedSummary = transSummary
                )
            }
        }.awaitAll()
    }

    private fun applyLocalFilters(
        items: List<LearningIdeaItem>,
        state: LearningIdeasUiState
    ): List<LearningIdeaItem> {
        var filtered = items

        // Search query filter across title, translatedTitle, author, summary, translatedSummary
        if (state.searchQuery.isNotBlank()) {
            val query = state.searchQuery.trim().lowercase()
            filtered = filtered.filter {
                it.title.lowercase().contains(query) ||
                (it.translatedTitle?.lowercase()?.contains(query) == true) ||
                it.author.lowercase().contains(query) ||
                it.summary.lowercase().contains(query) ||
                (it.translatedSummary?.lowercase()?.contains(query) == true)
            }
        }

        // Only bookmarked filter
        if (state.onlyBookmarked) {
            filtered = filtered.filter { state.bookmarkedIdeaLinks.contains(it.link) }
        }

        return filtered
    }
}
