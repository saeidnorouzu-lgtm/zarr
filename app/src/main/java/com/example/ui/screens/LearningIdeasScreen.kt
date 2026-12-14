package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.api.TradingViewApiClient
import com.example.data.model.LearningIdeaItem
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.RubyRed
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.frostedGlassCard
import com.example.ui.theme.glassBorderBrush
import com.example.ui.viewmodel.LearningIdeasViewModel

/**
 * صفحه تمام‌صفحه «ایده‌های یادگیری و تحلیل بازار» (TradingView Learning & Analysis Ideas)
 */
@Composable
fun LearningIdeasBottomSheet(
    onDismiss: () -> Unit,
    viewModel: LearningIdeasViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // پاک کردن تکست‌باکس جستجوی نماد هنگام خروج یا Dismiss شدن صفحه
    DisposableEffect(Unit) {
        onDispose {
            viewModel.clearSearch()
        }
    }

    val handleBack = {
        if (uiState.selectedIdea != null) {
            viewModel.clearSelectedIdea()
        } else {
            viewModel.clearSearch()
            onDismiss()
        }
    }

    BackHandler(enabled = true) {
        handleBack()
    }

    Dialog(
        onDismissRequest = { handleBack() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(enabled = true) {
            handleBack()
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val colors = LocalAppColors.current
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                color = colors.background
            ) {
                if (uiState.selectedIdea != null) {
                    // نمایش جزئیات کامل ایده تحلیلی
                    val isIdeaBookmarked = uiState.bookmarkedIdeaLinks.contains(uiState.selectedIdea!!.link)
                    TradingIdeaDetailView(
                        idea = uiState.selectedIdea!!,
                        detail = uiState.selectedIdeaDetail,
                        isLoading = uiState.isLoadingDetail,
                        isBookmarked = isIdeaBookmarked,
                        onToggleBookmark = { viewModel.toggleBookmark(uiState.selectedIdea!!.link) },
                        errorMessage = uiState.detailErrorMessage,
                        translatedText = uiState.translatedContent,
                        isTranslating = uiState.isTranslating,
                        showTranslation = uiState.showTranslation,
                        translationError = uiState.translationError,
                        onToggleTranslation = { viewModel.toggleTranslation() },
                        onRetryTranslation = { viewModel.retryTranslation() },
                        onBack = { viewModel.clearSelectedIdea() }
                    )
                } else {
                    // نمایش لیست ایده‌های تحلیلی
                    Column(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // ۱. هدر لوکس صفحه
                        LearningIdeasHeaderBar(
                            totalCount = uiState.totalCount,
                            isRefreshing = uiState.isRefreshing,
                            onlyBookmarked = uiState.onlyBookmarked,
                            onToggleBookmarks = { viewModel.toggleOnlyBookmarked() },
                            onRefresh = { viewModel.loadIdeas(isRefresh = true) },
                            onDismiss = {
                                viewModel.clearSearch()
                                onDismiss()
                            }
                        )

                        // ۲. تب‌های فیلتر زمانی (همه، امروز، دیروز، هفته، ماه)
                        LearningIdeasDateTabs(
                            selectedFilter = uiState.filterDate,
                            onFilterSelected = { viewModel.setFilterDate(it) }
                        )

                        // ۳. نوار جستجو و مرتب‌سازی
                        LearningIdeasSearchBar(
                            searchQuery = uiState.searchQuery,
                            sortBy = uiState.sortBy,
                            sortOrder = uiState.sortOrder,
                            onSearchQueryChanged = { viewModel.onSearchQueryChanged(it) },
                            onClearSearch = { viewModel.clearSearch() },
                            onSortSelected = { viewModel.setSortBy(it) }
                        )

                        // ۴. لیست کارت‌های ایده‌های تحلیلی
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            when {
                                uiState.isLoading && uiState.ideas.isEmpty() -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                color = if (colors.isDark) GoldPrimary else colors.goldAccent,
                                                modifier = Modifier.size(36.dp)
                                            )
                                            Text(
                                                text = "در حال دریافت ایده‌ها...",
                                                color = colors.textSecondary,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                }

                                uiState.errorMessage != null && uiState.ideas.isEmpty() -> {
                                    val safeError = (uiState.errorMessage ?: "خطایی رخ داده است")
                                        .replace("ntrading.ir", "zarafzar", ignoreCase = true)
                                        .replace("ntrading", "zarafzar", ignoreCase = true)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            Text(
                                                text = "⚠️",
                                                fontSize = 32.sp
                                            )
                                            Text(
                                                text = safeError,
                                                color = RubyRed,
                                                fontSize = 13.5.sp,
                                                textAlign = TextAlign.Center
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(colors.cardElevated)
                                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                                    .clickable { viewModel.loadIdeas(isRefresh = true) }
                                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                                            ) {
                                                Text(
                                                    text = "تلاش مجدد",
                                                    color = if (colors.isDark) GoldLight else colors.goldAccent,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                uiState.filteredIdeas.isEmpty() -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(32.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(text = "💡", fontSize = 36.sp)
                                            Text(
                                                text = if (uiState.onlyBookmarked) "هیچ ایده نشان‌شده‌ای ندارید" else "ایده‌ای با این مشخصات یافت نشد",
                                                color = colors.textPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "می‌توانید فیلتر تاریخ یا جستجو را تغییر دهید.",
                                                color = colors.textMuted,
                                                fontSize = 12.sp,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }

                                else -> {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            start = 14.dp,
                                            end = 14.dp,
                                            top = 10.dp,
                                            bottom = 24.dp
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        items(
                                            items = uiState.filteredIdeas,
                                            key = { it.link.ifBlank { it.id.toString() } }
                                        ) { ideaItem ->
                                            val isBookmarked = uiState.bookmarkedIdeaLinks.contains(ideaItem.link)
                                            TradingIdeaCard(
                                                item = ideaItem,
                                                isBookmarked = isBookmarked,
                                                onBookmarkClick = { viewModel.toggleBookmark(ideaItem.link) },
                                                onClick = { viewModel.selectIdea(ideaItem) }
                                            )
                                        }

                                        if (uiState.currentPage < uiState.totalPages && !uiState.onlyBookmarked) {
                                            item {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 10.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .background(colors.cardElevated)
                                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                                            .clickable { viewModel.loadMoreIdeas() }
                                                            .padding(horizontal = 20.dp, vertical = 10.dp)
                                                    ) {
                                                        Text(
                                                            text = "بارگذاری ایده‌های بیشتر (صفحه ${PersianFormatters.toPersianDigits((uiState.currentPage + 1).toString())} از ${PersianFormatters.toPersianDigits(uiState.totalPages.toString())})",
                                                            color = if (colors.isDark) GoldLight else colors.goldAccent,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        item {
                                            Spacer(modifier = Modifier.navigationBarsPadding().height(80.dp))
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

/**
 * هدر اختصاصی بخش ایده‌های یادگیری
 */
@Composable
private fun LearningIdeasHeaderBar(
    totalCount: Int,
    isRefreshing: Boolean,
    onlyBookmarked: Boolean,
    onToggleBookmarks: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // عنوان و آیکون
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFFD97706), Color(0xFFF59E0B), Color(0xFFFBBF24))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lightbulb,
                    contentDescription = null,
                    tint = Color(0xFF451A03),
                    modifier = Modifier.size(22.dp)
                )
            }

            Column {
                Text(
                    text = "ایده‌های یادگیری و تحلیل",
                    color = colors.textPrimary,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (totalCount > 0) "${PersianFormatters.toPersianDigits(totalCount.toString())} ایده تحلیلی و آموزشی چارت" else "تحلیل‌ها و ستاپ‌های روز تریدینگ‌ویو",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
        }

        // دکمه‌های اکشن
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // دکمه فیلتر بوک‌مارک‌ها
            IconButton(
                onClick = onToggleBookmarks,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (onlyBookmarked) {
                            if (colors.isDark) GoldPrimary.copy(alpha = 0.25f) else Color(0xFFFEF3C7)
                        } else {
                            colors.cardElevated
                        }
                    )
                    .border(
                        1.dp,
                        if (onlyBookmarked) {
                            if (colors.isDark) GoldLight else Color(0xFFD97706)
                        } else {
                            colors.cardBorder
                        },
                        CircleShape
                    )
            ) {
                Icon(
                    imageVector = if (onlyBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = "نشان‌شده‌ها",
                    tint = if (onlyBookmarked) {
                        if (colors.isDark) GoldLight else Color(0xFFD97706)
                    } else {
                        colors.textSecondary
                    },
                    modifier = Modifier.size(18.dp)
                )
            }

            // دکمه رفرش
            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.cardElevated)
                    .border(1.dp, colors.cardBorder, CircleShape)
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        color = if (colors.isDark) GoldPrimary else colors.goldAccent,
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "بروزرسانی",
                        tint = if (colors.isDark) GoldLight else colors.goldAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // دکمه بستن
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.cardElevated)
                    .border(1.dp, colors.cardBorder, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "بستن",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

/**
 * تب‌های فیلتر زمانی
 */
@Composable
private fun LearningIdeasDateTabs(
    selectedFilter: String,
    onFilterSelected: (String) -> Unit
) {
    val colors = LocalAppColors.current
    val filters = listOf(
        "today" to "☀️ امروز",
        "all" to "🌐 همه",
        "yesterday" to "📅 دیروز",
        "week" to "📊 این هفته",
        "month" to "🗓️ این ماه"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        filters.forEach { (key, label) ->
            val isSelected = selectedFilter == key
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isSelected) {
                            Brush.horizontalGradient(
                                if (colors.isDark) listOf(Color(0xFFD97706), Color(0xFFF59E0B))
                                else listOf(Color(0xFFF59E0B), Color(0xFFFBBF24))
                            )
                        } else {
                            SolidColor(colors.cardElevated)
                        }
                    )
                    .border(
                        width = 1.dp,
                        color = if (isSelected) {
                            if (colors.isDark) GoldLight else Color(0xFFD97706)
                        } else {
                            colors.cardBorder
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { onFilterSelected(key) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = label,
                    color = if (isSelected) Color(0xFF451A03) else colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium
                )
            }
        }
    }
}

/**
 * نوار جستجو و دکمه‌های سورتینگ
 */
@Composable
private fun LearningIdeasSearchBar(
    searchQuery: String,
    sortBy: String,
    sortOrder: String,
    onSearchQueryChanged: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSortSelected: (String) -> Unit
) {
    val colors = LocalAppColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // فیلد متنی جستجو
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChanged,
            placeholder = {
                Text(
                    text = "جستجوی نماد، عنوان یا تحلیل‌گر (مثلاً XAUUSD، طلا...)",
                    color = colors.textMuted,
                    fontSize = 11.5.sp
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = if (colors.isDark) GoldLight else colors.goldAccent,
                    modifier = Modifier.size(18.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = onClearSearch) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "پاک کردن",
                            tint = colors.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.inputBackground,
                unfocusedContainerColor = colors.inputBackground,
                focusedBorderColor = if (colors.isDark) GoldPrimary else colors.goldAccent,
                unfocusedBorderColor = colors.inputBorder,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                cursorColor = if (colors.isDark) GoldLight else colors.goldAccent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        )

        // ردیف دکمه‌های مرتب‌سازی (تاریخ، عنوان، تحلیل‌گر)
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
                    imageVector = Icons.AutoMirrored.Filled.Sort,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "مرتب‌سازی:",
                    color = colors.textMuted,
                    fontSize = 11.sp
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SortChip(
                    label = "تاریخ",
                    isSelected = sortBy == "date",
                    isAsc = sortOrder == "asc",
                    onClick = { onSortSelected("date") }
                )
                SortChip(
                    label = "عنوان",
                    isSelected = sortBy == "title",
                    isAsc = sortOrder == "asc",
                    onClick = { onSortSelected("title") }
                )
                SortChip(
                    label = "تحلیل‌گر",
                    isSelected = sortBy == "author",
                    isAsc = sortOrder == "asc",
                    onClick = { onSortSelected("author") }
                )
            }
        }
    }
}

@Composable
private fun SortChip(
    label: String,
    isSelected: Boolean,
    isAsc: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (isSelected) {
                    if (colors.isDark) colors.cardElevated else Color(0xFFFEF3C7)
                } else {
                    Color.Transparent
                }
            )
            .border(
                width = 1.dp,
                color = if (isSelected) {
                    if (colors.isDark) GoldPrimary.copy(alpha = 0.5f) else Color(0xFFD97706).copy(alpha = 0.6f)
                } else {
                    colors.cardBorder.copy(alpha = 0.5f)
                },
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                color = if (isSelected) {
                    if (colors.isDark) GoldLight else Color(0xFFB45309)
                } else {
                    colors.textSecondary
                },
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
            )
            if (isSelected) {
                Text(
                    text = if (isAsc) "↑" else "↓",
                    color = if (colors.isDark) GoldLight else Color(0xFFB45309),
                    fontSize = 10.sp
                )
            }
        }
    }
}

/**
 * کارت مجزای ایده تحلیلی
 */
@Composable
private fun TradingIdeaCard(
    item: LearningIdeaItem,
    isBookmarked: Boolean,
    onBookmarkClick: () -> Unit,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val cardShape = RoundedCornerShape(18.dp)

    // خط دور پررنگ‌تر و مشخص‌تر متناسب با تم
    val cardBorderBrush = remember(colors.isDark, colors.isGlass) {
        if (colors.isGlass) {
            if (colors.isDark) {
                colors.glassBorderBrush()
            } else {
                Brush.verticalGradient(
                    listOf(
                        Color(0xFFFFFFFF),
                        Color(0xB338BDF8),
                        Color(0x800284C7)
                    )
                )
            }
        } else {
            if (colors.isDark) {
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF4A7A9F), // خط پررنگ‌تر و واضح در تم تیره
                        Color(0xFF335878),
                        Color(0xFF223E56)
                    )
                )
            } else {
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF38BDF8), // خط پررنگ‌تر و شفاف در تم روشن
                        Color(0xFF7DD3FC)
                    )
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (colors.isDark) 6.dp else 4.dp,
                shape = cardShape,
                ambientColor = if (colors.isDark) Color(0x45000000) else Color(0x18000000),
                spotColor = if (colors.isDark) Color(0x65000000) else Color(0x2E000000)
            )
            .frostedGlassCard(
                colors = colors,
                shape = cardShape,
                borderWidth = 1.6.dp,
                borderBrush = cardBorderBrush
            )
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            // تصویر چارت تحلیلی با کیفیت مناسب
            if (item.image.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.85f)
                        .background(Color(0xFF0A0F1D))
                ) {
                    AsyncImage(
                        model = item.image,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    // برچسب منبع TradingView در گوشه بالا
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.75f))
                            .border(1.dp, GoldLight.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(text = "📈", fontSize = 11.sp)
                            Text(
                                text = "TradingView",
                                color = GoldLight,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // دکمه بوک‌مارک روی عکس
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.7f))
                            .clickable(onClick = onBookmarkClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "نشان کردن",
                            tint = if (isBookmarked) GoldLight else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // محتوای متنی کارت
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // عنوان ایده (ترجمه شده به فارسی)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.displayTitle.ifBlank { "ایده تحلیلی طلا و ارز" },
                        color = colors.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 20.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (!item.translatedTitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (colors.isDark) Color(0xFF0D3328) else Color(0xFFD1FAE5))
                                .border(
                                    0.5.dp,
                                    if (colors.isDark) EmeraldGlow.copy(alpha = 0.6f) else Color(0xFF059669).copy(alpha = 0.5f),
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "فارسی",
                                color = if (colors.isDark) EmeraldGlow else Color(0xFF065F46),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // مشخصات تحلیل‌گر و تاریخ انتشار
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(if (colors.isDark) CyanAccent.copy(alpha = 0.2f) else colors.cyanAccent.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = if (colors.isDark) CyanAccent else colors.cyanAccent,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = item.author.ifBlank { "تحلیل‌گر ناشناس" },
                            color = if (colors.isDark) CyanAccent else colors.cyanAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (item.date.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DateRange,
                                contentDescription = null,
                                tint = if (colors.isDark) GoldLight.copy(alpha = 0.85f) else colors.goldAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = PersianFormatters.toPersianDigits(item.date.take(16)),
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // خلاصه کوتاه تحلیل (ترجمه شده به فارسی)
                if (item.displaySummary.isNotBlank()) {
                    Text(
                        text = item.displaySummary,
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 17.sp
                    )
                }

                HorizontalDivider(
                    color = colors.cardBorder.copy(alpha = 0.5f),
                    thickness = 0.8.dp,
                    modifier = Modifier.padding(top = 4.dp)
                )

                // دکمه‌های پایین کارت
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Visibility,
                            contentDescription = null,
                            tint = if (colors.isDark) GoldLight else Color(0xFFB45309),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "مشاهده تحلیل کامل و سناریوها",
                            color = if (colors.isDark) GoldLight else Color(0xFFB45309),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // دکمه اشتراک‌گذاری
                    IconButton(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, item.displayTitle)
                                putExtra(Intent.EXTRA_TEXT, "${item.displayTitle}\n\nتحلیل‌گر: ${item.author}\n${item.link}")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "اشتراک‌گذاری ایده تحلیلی"))
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "اشتراک‌گذاری",
                            tint = colors.textMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * نمای تمام‌صفحه جزئیات ایده همراه با متن تفصیلی و تصاویر
 */
@Composable
private fun TradingIdeaDetailView(
    idea: LearningIdeaItem,
    detail: com.example.data.model.LearningIdeaDetail?,
    isLoading: Boolean,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    errorMessage: String?,
    translatedText: String?,
    isTranslating: Boolean,
    showTranslation: Boolean,
    translationError: String?,
    onToggleTranslation: () -> Unit,
    onRetryTranslation: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    var fullScreenImageIndex by remember { mutableStateOf<Int?>(null) }
    var imageRetryKeys by remember { mutableStateOf(mapOf<Int, Int>()) }
    var imageErrorStates by remember { mutableStateOf(mapOf<Int, Boolean>()) }

    // تصاویر چارت و تایم‌لاین‌ها با لینک‌های نرمالایز شده
    val rawImages = if (!detail?.images.isNullOrEmpty()) {
        detail!!.images
    } else if (idea.image.isNotBlank()) {
        listOf(idea.image)
    } else {
        emptyList()
    }
    val displayImages = remember(rawImages) {
        rawImages.map { TradingViewApiClient.normalizeImageUrl(it) }
            .filter { it.isNotBlank() }
            .distinct()
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // هدر صفحه جزئیات
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.cardElevated)
                        .border(1.dp, colors.cardBorder, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "بازگشت",
                        tint = if (colors.isDark) GoldLight else colors.goldAccent,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Column {
                    Text(
                        text = "جزئیات ایده تحلیلی",
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "توسط: ${idea.author}",
                        color = if (colors.isDark) CyanAccent else colors.cyanAccent,
                        fontSize = 11.5.sp
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // دکمه نشان کردن ایده تحلیلی
                IconButton(
                    onClick = {
                        onToggleBookmark()
                        val msg = if (!isBookmarked) "ایده به نشان‌شده‌ها اضافه شد" else "ایده از نشان‌شده‌ها حذف شد"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (isBookmarked) {
                                if (colors.isDark) GoldPrimary.copy(alpha = 0.25f) else Color(0xFFFEF3C7)
                            } else {
                                colors.cardElevated
                            }
                        )
                        .border(
                            1.dp,
                            if (isBookmarked) {
                                if (colors.isDark) GoldLight else Color(0xFFD97706)
                            } else {
                                colors.cardBorder
                            },
                            CircleShape
                        )
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = if (isBookmarked) "حذف نشان" else "نشان‌کردن ایده",
                        tint = if (isBookmarked) {
                            if (colors.isDark) GoldLight else Color(0xFFB45309)
                        } else {
                            colors.textSecondary
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }

                // دکمه تلاش مجدد ترجمه فارسی
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardElevated)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                        .clickable(enabled = !isTranslating, onClick = onRetryTranslation)
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "تلاش مجدد",
                            tint = if (colors.isDark) CyanAccent else colors.cyanAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "تلاش مجدد",
                            color = if (colors.isDark) CyanAccent else colors.cyanAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

        // محتوای قابل اسکرول
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // عنوان کامل
            Text(
                text = if (showTranslation && !idea.translatedTitle.isNullOrBlank()) idea.translatedTitle else (detail?.title?.ifBlank { idea.displayTitle } ?: idea.displayTitle),
                color = colors.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 24.sp
            )

            // اطلاعات نویسنده و زمان
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.cardElevated)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (colors.isDark) CyanAccent.copy(alpha = 0.2f) else colors.cyanAccent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = idea.author.take(2).uppercase(),
                            color = if (colors.isDark) CyanAccent else colors.cyanAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = idea.author,
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (idea.date.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (colors.isDark) colors.cardBackground else colors.backgroundSecondary)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DateRange,
                            contentDescription = null,
                            tint = if (colors.isDark) GoldLight else colors.goldAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = PersianFormatters.toPersianDigits(idea.date.take(16)),
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // تصاویر چارت و تایم‌لاین‌ها
            if (displayImages.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "تصاویر و چارت‌های تحلیلی (${PersianFormatters.toPersianDigits(displayImages.size.toString())}):",
                            color = if (colors.isDark) GoldLight else Color(0xFFB45309),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "لمس برای زوم و چرخش کامل",
                            color = colors.textMuted,
                            fontSize = 11.sp
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(displayImages) { index, imgUrl ->
                            val retryKey = imageRetryKeys[index] ?: 0
                            val isError = imageErrorStates[index] == true
                            val imageRequest = remember(imgUrl, retryKey) {
                                ImageRequest.Builder(context)
                                    .data(imgUrl)
                                    .crossfade(true)
                                    .apply {
                                        if (retryKey > 0) {
                                            memoryCachePolicy(CachePolicy.DISABLED)
                                            diskCachePolicy(CachePolicy.WRITE_ONLY)
                                        }
                                    }
                                    .build()
                            }

                            Box(
                                modifier = Modifier
                                    .width(280.dp)
                                    .aspectRatio(1.6f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.cardElevated)
                                    .border(
                                        1.dp,
                                        if (isError) RubyRed.copy(alpha = 0.6f) else colors.cardBorder,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable {
                                        if (isError) {
                                            // در صورت خطا، به جای باز کردن صفحه خالی، عکس را دوباره لود می‌کند
                                            imageRetryKeys = imageRetryKeys + (index to (retryKey + 1))
                                            imageErrorStates = imageErrorStates + (index to false)
                                        } else {
                                            fullScreenImageIndex = index
                                        }
                                    }
                            ) {
                                SubcomposeAsyncImage(
                                    model = imageRequest,
                                    contentDescription = "چارت تحلیلی شماره ${index + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                    onSuccess = {
                                        imageErrorStates = imageErrorStates + (index to false)
                                    },
                                    onError = {
                                        imageErrorStates = imageErrorStates + (index to true)
                                    },
                                    loading = {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                color = if (colors.isDark) GoldLight else colors.goldAccent,
                                                modifier = Modifier.size(24.dp),
                                                strokeWidth = 2.dp
                                            )
                                        }
                                    },
                                    error = {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(if (colors.isDark) Color(0xFF1F1212) else Color(0xFFFEF2F2))
                                                .clickable {
                                                    imageRetryKeys = imageRetryKeys + (index to (retryKey + 1))
                                                    imageErrorStates = imageErrorStates + (index to false)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(10.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(if (colors.isDark) GoldLight.copy(alpha = 0.15f) else Color(0xFFFEE2E2)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Refresh,
                                                        contentDescription = "تلاش مجدد",
                                                        tint = if (colors.isDark) GoldLight else Color(0xFFDC2626),
                                                        modifier = Modifier.size(19.dp)
                                                    )
                                                }
                                                Text(
                                                    text = "خطا در نمایش تصویر",
                                                    color = if (colors.isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (colors.isDark) Color(0xFF3B1E1E) else Color(0xFFFEE2E2))
                                                        .border(
                                                            0.8.dp,
                                                            if (colors.isDark) GoldLight.copy(alpha = 0.4f) else Color(0xFFEF4444).copy(alpha = 0.4f),
                                                            RoundedCornerShape(6.dp)
                                                        )
                                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                                ) {
                                                    Text(
                                                        text = "لمس کنید تا دوباره لود شود",
                                                        color = if (colors.isDark) GoldLight else Color(0xFFB91C1C),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                            }
                                        }
                                    }
                                )

                                // برچسب شماره تصویر
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.Black.copy(alpha = 0.75f))
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "چارت ${PersianFormatters.toPersianDigits((index + 1).toString())}",
                                        color = if (colors.isDark) GoldLight else Color(0xFFFDE68A),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                // برچسب بزرگ‌نمایی کامل (فقط در صورت لود موفق)
                                if (!isError) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(8.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.Black.copy(alpha = 0.75f))
                                            .padding(horizontal = 7.dp, vertical = 4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ZoomIn,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "بزرگ‌نمایی کامل",
                                                color = Color.White,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // وضعیت لودینگ یا خطا در دریافت متن
            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = if (colors.isDark) GoldPrimary else colors.goldAccent,
                                modifier = Modifier.size(30.dp)
                            )
                            Text(
                                text = "در حال بارگذاری متن کامل تحلیل و تایم‌لاین‌ها...",
                                color = colors.textSecondary,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                }

                errorMessage != null -> {
                    val safeDetailError = errorMessage
                        .replace("ntrading.ir", "zarafzar", ignoreCase = true)
                        .replace("ntrading", "zarafzar", ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(RubyRed.copy(alpha = if (colors.isDark) 0.12f else 0.08f))
                            .border(1.dp, RubyRed.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(14.dp)
                    ) {
                        Text(
                            text = "خطا در دریافت متن کامل: $safeDetailError\nخلاصه تحلیل در زیر نمایش داده شده است.",
                            color = RubyRed,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }

            // متن کامل تحلیل (به زبان فارسی به صورت پیش‌فرض)
            val contentToDisplay = when {
                showTranslation && !translatedText.isNullOrBlank() -> translatedText
                showTranslation && idea.displaySummary.isNotBlank() -> idea.displaySummary
                !showTranslation && !detail?.content.isNullOrBlank() -> detail!!.content
                !translatedText.isNullOrBlank() -> translatedText
                idea.displaySummary.isNotBlank() -> idea.displaySummary
                !detail?.content.isNullOrBlank() -> detail!!.content
                idea.summary.isNotBlank() -> idea.summary
                else -> "متنی برای این تحلیل ثبت نشده است."
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.cardElevated)
                    .border(
                        1.dp,
                        if (showTranslation) {
                            if (colors.isDark) EmeraldGlow.copy(alpha = 0.4f) else Color(0xFF059669).copy(alpha = 0.4f)
                        } else {
                            colors.cardBorder
                        },
                        RoundedCornerShape(16.dp)
                    )
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // نوار وضعیت در حال ترجمه
                    if (isTranslating) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                color = if (colors.isDark) EmeraldGlow else Color(0xFF059669),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "در حال تکمیل ترجمه فارسی...",
                                color = if (colors.isDark) EmeraldGlow else Color(0xFF059669),
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    // بنر خطا در صورت بروز مشکل در ترجمه همراه با دکمه تلاش مجدد
                    if (translationError != null) {
                        val safeTransError = translationError
                            .replace("ntrading.ir", "zarafzar", ignoreCase = true)
                            .replace("ntrading", "zarafzar", ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (colors.isDark) Color(0xFF3B1E1E) else Color(0xFFFEF2F2))
                                .border(
                                    1.dp,
                                    if (colors.isDark) Color(0xFF8B2525) else Color(0xFFF87171),
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = safeTransError,
                                color = if (colors.isDark) Color(0xFFFF8B8B) else Color(0xFFB91C1C),
                                fontSize = 11.5.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (colors.isDark) Color(0xFF5A2222) else Color(0xFFEF4444))
                                    .clickable(onClick = onRetryTranslation)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "تلاش مجدد",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // متن تحلیل
                    Text(
                        text = contentToDisplay,
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        lineHeight = 22.sp
                    )

                    // فوتر کارت متن: وضعیت زبان و دکمه تلاش مجدد ترجمه
                    HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.8.dp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (showTranslation) "زبان نمایش: ترجمه فارسی روان" else "زبان نمایش: متن اصلی (انگلیسی)",
                            color = colors.textMuted,
                            fontSize = 11.sp
                        )

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (colors.isDark) colors.cardBackground else colors.backgroundSecondary)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                                .clickable(enabled = !isTranslating, onClick = onRetryTranslation)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = if (colors.isDark) CyanAccent else colors.cyanAccent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "تلاش مجدد ترجمه",
                                color = if (colors.isDark) CyanAccent else colors.cyanAccent,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.navigationBarsPadding().height(80.dp))
        }
    }

    // دیالوگ تمام صفحه تصویر با قابلیت کامل زوم، پن، ضربه دوتایی و جابه‌جایی بین تصاویر
    if (fullScreenImageIndex != null && displayImages.isNotEmpty()) {
        FullScreenImageViewerDialog(
            images = displayImages,
            initialIndex = fullScreenImageIndex!!,
            onDismiss = { fullScreenImageIndex = null }
        )
    }
}

/**
 * نمایشگر پیشرفته و تمام‌صفحه تصویر با قابلیت زوم کامل، پن، دابل‌تپ و جابجایی میان تصاویر چارت
 */
@Composable
private fun FullScreenImageViewerDialog(
    images: List<String>,
    initialIndex: Int,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var currentIndex by remember { mutableIntStateOf(initialIndex.coerceIn(0, (images.size - 1).coerceAtLeast(0))) }
    val currentUrl = images.getOrNull(currentIndex) ?: return

    var retryKey by remember(currentIndex) { mutableIntStateOf(0) }
    var isError by remember(currentIndex, retryKey) { mutableStateOf(false) }

    val fullScreenRequest = remember(currentUrl, retryKey) {
        ImageRequest.Builder(context)
            .data(currentUrl)
            .crossfade(true)
            .apply {
                if (retryKey > 0) {
                    memoryCachePolicy(CachePolicy.DISABLED)
                    diskCachePolicy(CachePolicy.WRITE_ONLY)
                }
            }
            .build()
    }

    var scale by remember(currentIndex) { mutableFloatStateOf(1f) }
    var offset by remember(currentIndex) { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // محدوده تعاملی تصویر با تشخیص ژست‌های زوم، پن و دابل‌تپ
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(currentIndex) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 7f)
                            scale = newScale
                            if (newScale > 1f) {
                                val maxOffsetX = (size.width * (newScale - 1f)) / 2f
                                val maxOffsetY = (size.height * (newScale - 1f)) / 2f
                                offset = Offset(
                                    x = (offset.x + pan.x * newScale).coerceIn(-maxOffsetX, maxOffsetX),
                                    y = (offset.y + pan.y * newScale).coerceIn(-maxOffsetY, maxOffsetY)
                                )
                            } else {
                                offset = Offset.Zero
                            }
                        }
                    }
                    .pointerInput(currentIndex) {
                        detectTapGestures(
                            onDoubleTap = { tapOffset ->
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.8f
                                    val centerX = size.width / 2f
                                    val centerY = size.height / 2f
                                    val targetOffsetX = (centerX - tapOffset.x) * 1.8f
                                    val targetOffsetY = (centerY - tapOffset.y) * 1.8f
                                    val maxOffsetX = (size.width * (2.8f - 1f)) / 2f
                                    val maxOffsetY = (size.height * (2.8f - 1f)) / 2f
                                    offset = Offset(
                                        x = targetOffsetX.coerceIn(-maxOffsetX, maxOffsetX),
                                        y = targetOffsetY.coerceIn(-maxOffsetY, maxOffsetY)
                                    )
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                SubcomposeAsyncImage(
                    model = fullScreenRequest,
                    contentDescription = "چارت تمام صفحه",
                    contentScale = ContentScale.Fit,
                    onSuccess = { isError = false },
                    onError = { isError = true },
                    loading = {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = GoldLight,
                                modifier = Modifier.size(36.dp),
                                strokeWidth = 3.dp
                            )
                        }
                    },
                    error = {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable {
                                    retryKey++
                                    isError = false
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(GoldLight.copy(alpha = 0.15f))
                                    .clickable {
                                        retryKey++
                                        isError = false
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "تلاش مجدد",
                                    tint = GoldLight,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "خطا در بارگذاری تصویر",
                                color = Color(0xFFFCA5A5),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF2B1D1D))
                                    .border(1.dp, GoldLight.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                    .clickable {
                                        retryKey++
                                        isError = false
                                    }
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.Refresh, contentDescription = null, tint = GoldLight, modifier = Modifier.size(16.dp))
                                    Text(text = "تلاش مجدد برای بارگذاری تصویر", color = GoldLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
            }

            // نوار بالایی: دکمه بستن + شمارنده تصاویر + راهنمای زوم
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // دکمه بستن
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.75f))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "بستن",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // نشان شماره تصویر
                if (images.size > 1) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.Black.copy(alpha = 0.75f))
                            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "تصویر ${PersianFormatters.toPersianDigits((currentIndex + 1).toString())} از ${PersianFormatters.toPersianDigits(images.size.toString())}",
                            color = GoldLight,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.Black.copy(alpha = 0.75f))
                            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "چارت تحلیلی",
                            color = Color.White,
                            fontSize = 12.sp
                        )
                    }
                }

                // راهنمای دابل‌تپ
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "۲ بار ضربه: زوم",
                        color = Color(0xFF9CA3AF),
                        fontSize = 11.sp
                    )
                }
            }

            // فلش‌های ناوبری قبلی و بعدی هنگام وجود چند تصویر
            if (images.size > 1) {
                if (currentIndex > 0) {
                    IconButton(
                        onClick = {
                            currentIndex--
                            scale = 1f
                            offset = Offset.Zero
                        },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 12.dp)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.75f))
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "تصویر قبلی",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                if (currentIndex < images.size - 1) {
                    IconButton(
                        onClick = {
                            currentIndex++
                            scale = 1f
                            offset = Offset.Zero
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 12.dp)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.75f))
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "تصویر بعدی",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // نوار کنترل زوم در پایین صفحه
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xE6161B22))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // دکمه کوچک‌نمایی (-)
                    IconButton(
                        onClick = {
                            scale = (scale - 0.5f).coerceAtLeast(1f)
                            if (scale == 1f) offset = Offset.Zero
                        },
                        modifier = Modifier.size(34.dp),
                        enabled = scale > 1f
                    ) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = "کوچک‌نمایی",
                            tint = if (scale > 1f) Color.White else Color.Gray,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // درصد زوم فعلی
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0D1117))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        val percent = (scale * 100).toInt()
                        Text(
                            text = "${PersianFormatters.toPersianDigits(percent.toString())}٪",
                            color = GoldLight,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // دکمه بزرگ‌نمایی (+)
                    IconButton(
                        onClick = {
                            scale = (scale + 0.5f).coerceAtMost(7f)
                        },
                        modifier = Modifier.size(34.dp),
                        enabled = scale < 7f
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "بزرگ‌نمایی",
                            tint = if (scale < 7f) Color.White else Color.Gray,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // دکمه ریست به ۱۰۰٪ در صورت زوم بودن
                    if (scale > 1f || offset != Offset.Zero) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF21262D))
                                .clickable {
                                    scale = 1f
                                    offset = Offset.Zero
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "تنظیم مجدد",
                                    tint = CyanAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "ریست",
                                    color = CyanAccent,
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
