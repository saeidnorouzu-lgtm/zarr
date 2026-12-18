package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.ui.components.PdfExportHelper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import com.example.data.alert.NewsNotificationHelper
import com.example.data.alert.PersonalityCatalog
import com.example.data.alert.ProminentPersonality
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.NewsItem
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.BadgeGreenBg
import com.example.ui.theme.BadgeGreenBorder
import com.example.ui.theme.BadgeGreenText
import com.example.ui.theme.BadgePinkBg
import com.example.ui.theme.BadgePinkBorder
import com.example.ui.theme.BadgePinkText
import com.example.ui.theme.BadgePurpleBg
import com.example.ui.theme.BadgePurpleBorder
import com.example.ui.theme.BadgePurpleText
import com.example.ui.theme.BadgeTealBg
import com.example.ui.theme.BadgeTealBorder
import com.example.ui.theme.BadgeTealText
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.BgCardElevated
import com.example.ui.theme.BgDeepDark
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.CyanBright
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldGleam
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.InputBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.frostedGlassCard
import com.example.ui.theme.glassBorderBrush
import com.example.ui.theme.glassCardBrush
import com.example.ui.viewmodel.NewsUiState
import com.example.ui.viewmodel.NewsViewModel

data class NewsCategoryOption(
    val key: String,
    val title: String,
    val icon: String
)

private val NEWS_CATEGORIES = listOf(
    NewsCategoryOption("all", "همه", "🌐"),
    NewsCategoryOption("commodities", "طلا و فلزات", "🥇"),
    NewsCategoryOption("forex", "ارز و فارکس", "💵"),
    NewsCategoryOption("crypto", "رمزارز", "🪙"),
    NewsCategoryOption("markets", "بازارهای مالی", "📈"),
    NewsCategoryOption("economy", "اقتصاد کلان", "🏦"),
    NewsCategoryOption("iran", "ایران", "🇮🇷"),
    NewsCategoryOption("world", "جهان", "🌍"),
    NewsCategoryOption("technology", "فناوری و AI", "🤖")
)

private val PROMINENT_PERSONALITIES = PersonalityCatalog.ALL_PERSONALITIES

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewsBottomSheet(
    onDismiss: () -> Unit,
    viewModel: NewsViewModel = viewModel()
) {
    val colors = LocalAppColors.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isImeVisible = WindowInsets.isImeVisible
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    // پاک کردن تکست‌باکس جستجو هنگام خروج یا Dismiss شدن صفحه
    DisposableEffect(Unit) {
        onDispose {
            viewModel.clearSearch()
        }
    }

    // اسکرول به ابتدای لیست اخبار هنگام تغییر دسته‌بندی
    LaunchedEffect(uiState.selectedCategory) {
        listState.scrollToItem(0)
    }

    val newsExportController = com.example.data.util.rememberDocumentExportController()

    val handleDismiss = {
        viewModel.clearSearch()
        onDismiss()
    }

    // Dismiss with Back key/gesture only when keyboard is not visible
    BackHandler(enabled = !isImeVisible) {
        when {
            uiState.selectedNewsDetail != null -> {
                viewModel.selectNewsDetail(null)
            }
            uiState.isNotificationSettingsOpen -> {
                viewModel.setNotificationSettingsOpen(false)
            }
            else -> {
                handleDismiss()
            }
        }
    }

    Dialog(
        onDismissRequest = {
            if (!isImeVisible) {
                when {
                    uiState.selectedNewsDetail != null -> {
                        viewModel.selectNewsDetail(null)
                    }
                    uiState.isNotificationSettingsOpen -> {
                        viewModel.setNotificationSettingsOpen(false)
                    }
                    else -> {
                        handleDismiss()
                    }
                }
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = !isImeVisible,
            decorFitsSystemWindows = false
        )
    ) {
        com.example.ui.components.ExternalBarcodeDialogWindowHook(enabled = true)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
                color = colors.background
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    if (newsExportController.isExporting) {
                        com.example.data.util.DocumentExportProgressBanner(
                            controller = newsExportController,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    // Header Bar
                    NewsHeaderSection(
                        totalItems = uiState.totalItems,
                        isRefreshing = uiState.isRefreshing || uiState.isLoading,
                        onlyBookmarked = uiState.onlyBookmarked,
                        onRefreshClick = { viewModel.refreshNews() },
                        onBookmarkFilterClick = { viewModel.setOnlyBookmarked(!uiState.onlyBookmarked) },
                        onCloseClick = handleDismiss
                    )

                Spacer(modifier = Modifier.height(12.dp))

                // Category Tabs (Horizontal Scroll)
                if (!uiState.onlyBookmarked) {
                    NewsCategoryTabsSection(
                        selectedCategory = uiState.selectedCategory,
                        onCategorySelect = { cat ->
                            viewModel.selectCategory(cat)
                            coroutineScope.launch {
                                listState.scrollToItem(0)
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Prominent Personalities (شخصیت‌های مورد توجه)
                    ProminentPersonalitiesSection(
                        selectedAccount = uiState.selectedXAccount,
                        subscribedPersonalities = uiState.subscribedPersonalities,
                        onSelectAccount = { account ->
                            if (uiState.selectedXAccount?.equals(account, ignoreCase = true) == true) {
                                viewModel.setXAccountFilter(null)
                            } else {
                                viewModel.setXAccountFilter(account)
                            }
                        },
                        onToggleBell = { person ->
                            val isNowSubscribed = viewModel.togglePersonalityNotification(person.username)
                            if (isNowSubscribed) {
                                Toast.makeText(context, "🔔 زنگوله اعلان ${person.displayName} فعال شد", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "🔕 زنگوله اعلان ${person.displayName} خاموش شد", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onOpenNotificationSettings = {
                            viewModel.setNotificationSettingsOpen(true)
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Active Personality Filter Chip (if selected)
                if (uiState.selectedXAccount != null) {
                    val selectedPerson = PROMINENT_PERSONALITIES.firstOrNull {
                        it.username.equals(uiState.selectedXAccount, ignoreCase = true)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CyanAccent.copy(alpha = 0.12f))
                            .border(1.dp, CyanAccent.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FilterAlt,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "فیلتر مواضع و توییت‌های: ${selectedPerson?.displayName ?: uiState.selectedXAccount}",
                                color = CyanAccent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "حذف فیلتر ✕",
                            color = Color(0xFFFF7B7B),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { viewModel.setXAccountFilter(null) }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Search & Sort Bar
                NewsSearchBarSection(
                    searchQuery = uiState.searchQuery,
                    sortOrder = uiState.sortOrder,
                    onSearchQueryChange = { viewModel.onSearchQueryChange(it) },
                    onSortOrderChange = { viewModel.setSortOrder(it) }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Content List
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val displayedList = remember(uiState.newsList, uiState.bookmarkedIds, uiState.onlyBookmarked) {
                        if (uiState.onlyBookmarked) {
                            uiState.newsList.filter { uiState.bookmarkedIds.contains(it.id) }
                        } else {
                            uiState.newsList
                        }
                    }

                    if (uiState.isLoading && displayedList.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = EmeraldGlow,
                                    modifier = Modifier.size(36.dp),
                                    strokeWidth = 3.dp
                                )
                                Text(
                                    text = "در حال بارگذاری اخبار و تحلیل‌های هوش مصنوعی...",
                                    color = colors.textSecondary,
                                    fontSize = 12.5.sp
                                )
                            }
                        }
                    } else if (uiState.errorMessage != null && displayedList.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                val displayMsg = uiState.errorMessage?.replace("ntrading.ir", "Zarafzar", ignoreCase = true) ?: ""
                                Text(
                                    text = "⚠️ $displayMsg",
                                    color = Color(0xFFFF6B6B),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(EmeraldGlow.copy(alpha = 0.2f))
                                        .border(1.dp, EmeraldGlow, RoundedCornerShape(10.dp))
                                        .clickable { viewModel.refreshNews() }
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "تلاش مجدد",
                                        color = EmeraldGlow,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    } else if (displayedList.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Newspaper,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = if (uiState.onlyBookmarked) "هیچ خبری در نشان‌شده‌ها ذخیره نشده است" else "خبری با این مشخصات یافت نشد",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(start = 0.dp, end = 0.dp, top = 0.dp, bottom = 90.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(displayedList, key = { it.id }) { newsItem ->
                                val isBookmarked = uiState.bookmarkedIds.contains(newsItem.id)
                                NewsItemCard(
                                    item = newsItem,
                                    isBookmarked = isBookmarked,
                                    onBookmarkClick = { viewModel.toggleBookmark(newsItem.id) },
                                    onCardClick = { viewModel.selectNewsDetail(newsItem) },
                                    onShareClick = {
                                        shareNewsItem(context, newsItem, newsExportController)
                                    },
                                    onKeywordClick = { kw ->
                                        viewModel.onSearchQueryChange(kw)
                                    }
                                )
                            }

                            // Load More Button
                            if (uiState.currentPage < uiState.totalPages && !uiState.onlyBookmarked) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 12.dp, bottom = 28.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (uiState.isLoading) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(colors.cardElevated)
                                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                                    .padding(horizontal = 24.dp, vertical = 12.dp)
                                            ) {
                                                CircularProgressIndicator(
                                                    color = EmeraldGlow,
                                                    modifier = Modifier.size(20.dp),
                                                    strokeWidth = 2.dp
                                                )
                                                Text(
                                                    text = "در حال دریافت اخبار جدید...",
                                                    color = colors.textSecondary,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.92f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(
                                                        Brush.horizontalGradient(
                                                            listOf(colors.cardElevated, colors.cardBackground, colors.cardElevated)
                                                        )
                                                    )
                                                    .border(1.5.dp, EmeraldGlow.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                                                    .clickable { viewModel.loadNextPage() }
                                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.TrendingUp,
                                                    contentDescription = null,
                                                    tint = EmeraldGlow,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "بارگذاری اخبار بیشتر (صفحه ${PersianFormatters.toPersianDigits((uiState.currentPage + 1).toString())} از ${PersianFormatters.toPersianDigits(uiState.totalPages.toString())})",
                                                    color = EmeraldGlow,
                                                    fontSize = 13.sp,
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
}

// Full Reading Dialog / Modal
    uiState.selectedNewsDetail?.let { detailItem ->
            val isBookmarked = uiState.bookmarkedIds.contains(detailItem.id)
            NewsDetailDialog(
                item = detailItem,
                isBookmarked = isBookmarked,
                isTranslating = uiState.isTranslatingNewsId == detailItem.id,
                onBookmarkToggle = { viewModel.toggleBookmark(detailItem.id) },
                onTranslateGoogle = { viewModel.translateNewsWithGoogle(detailItem) },
                onDismiss = { viewModel.selectNewsDetail(null) },
                onShare = { shareNewsItem(context, detailItem, newsExportController) },
                onOpenBrowser = {
                    if (detailItem.url.isNotBlank()) {
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(detailItem.url))
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            Toast.makeText(context, "امکان باز کردن لینک وجود ندارد", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
        }

        // Personality Notification Management Dialog
        if (uiState.isNotificationSettingsOpen) {
            PersonalityNotificationDialog(
                subscribedList = uiState.subscribedPersonalities,
                checkIntervalMinutes = uiState.checkIntervalMinutes,
                onSelectInterval = { minutes ->
                    viewModel.setCheckIntervalMinutes(minutes)
                },
                onToggle = { person ->
                    val isSubscribed = viewModel.togglePersonalityNotification(person.username)
                    if (isSubscribed) {
                        Toast.makeText(context, "🔔 اعلان‌های ${person.displayName} فعال شد", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "🔕 اعلان‌های ${person.displayName} غیرفعال شد", Toast.LENGTH_SHORT).show()
                    }
                },
                onToggleAll = { enableAll ->
                    viewModel.setAllPersonalitiesNotifications(
                        enableAll,
                        PROMINENT_PERSONALITIES.map { it.username }
                    )
                    if (enableAll) {
                        Toast.makeText(context, "🔔 اعلان تمام شخصیت‌های برجسته فعال شد", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "🔕 اعلان تمام شخصیت‌ها غیرفعال شد", Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { viewModel.setNotificationSettingsOpen(false) }
            )
        }
}

/**
 * Top Header Section
 */
@Composable
private fun NewsHeaderSection(
    totalItems: Int,
    isRefreshing: Boolean,
    onlyBookmarked: Boolean,
    onRefreshClick: () -> Unit,
    onBookmarkFilterClick: () -> Unit,
    onCloseClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardElevated)
                    .border(1.dp, EmeraldGlow, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Newspaper,
                    contentDescription = null,
                    tint = EmeraldGlow,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "اخبار و تحلیل‌های بازار",
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(BadgeGreenBg)
                            .border(1.dp, BadgeGreenBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "AI News",
                            color = BadgeGreenText,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = if (totalItems > 0) "ترجمه و تحلیل هوش مصنوعی (${PersianFormatters.toPersianDigits(totalItems.toString())} خبر)" else "ترجمه و تحلیل هوش مصنوعی",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
        }

        // Action Icons
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Bookmarks toggle
            IconButton(
                onClick = onBookmarkFilterClick,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (onlyBookmarked) GoldLight.copy(alpha = 0.2f) else colors.cardElevated)
            ) {
                Icon(
                    imageVector = if (onlyBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = "نشان‌شده‌ها",
                    tint = if (onlyBookmarked) GoldLight else colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Refresh
            IconButton(
                onClick = onRefreshClick,
                enabled = !isRefreshing,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.cardElevated)
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        color = EmeraldGlow,
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "بروزرسانی",
                        tint = EmeraldGlow,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Close
            IconButton(
                onClick = onCloseClick,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.cardElevated)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "بستن",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Category Tabs
 */
@Composable
private fun NewsCategoryTabsSection(
    selectedCategory: String,
    onCategorySelect: (String) -> Unit
) {
    val colors = LocalAppColors.current
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(NEWS_CATEGORIES, key = { it.key }) { cat ->
            val isSelected = selectedCategory == cat.key
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) EmeraldGlow.copy(alpha = 0.18f) else colors.cardBackground)
                    .border(
                        1.dp,
                        if (isSelected) EmeraldGlow else colors.cardBorder.copy(alpha = 0.6f),
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { onCategorySelect(cat.key) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(text = cat.icon, fontSize = 12.sp)
                    Text(
                        text = cat.title,
                        color = if (isSelected) EmeraldGlow else colors.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

/**
 * Prominent Personalities Section (شخصیت‌های مورد توجه)
 */
@Composable
private fun ProminentPersonalitiesSection(
    selectedAccount: String?,
    subscribedPersonalities: Set<String>,
    onSelectAccount: (String) -> Unit,
    onToggleBell: (ProminentPersonality) -> Unit,
    onOpenNotificationSettings: () -> Unit
) {
    val colors = LocalAppColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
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
                Text(
                    text = "شخصیت‌های مورد توجه",
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF5252))
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Bell Management Button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(GoldPrimary.copy(alpha = 0.14f))
                        .clickable(onClick = onOpenNotificationSettings)
                        .padding(horizontal = 7.dp, vertical = 3.5.dp)
                ) {
                    Icon(
                        imageVector = if (subscribedPersonalities.isNotEmpty()) Icons.Default.NotificationsActive else Icons.Outlined.Notifications,
                        contentDescription = "مدیریت اعلان‌ها",
                        tint = GoldPrimary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "اعلان‌ها (${subscribedPersonalities.size})",
                        color = GoldPrimary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (selectedAccount != null) {
                    Text(
                        text = "پاک کردن فیلتر",
                        color = CyanAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable { onSelectAccount(selectedAccount) }
                    )
                }
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(PROMINENT_PERSONALITIES, key = { it.username }) { person ->
                val isSelected = selectedAccount?.equals(person.username, ignoreCase = true) == true
                val isSubscribed = subscribedPersonalities.any { it.equals(person.username, ignoreCase = true) }
                PersonalityItemCard(
                    item = person,
                    isSelected = isSelected,
                    isSubscribed = isSubscribed,
                    onClick = { onSelectAccount(person.username) },
                    onToggleBell = { onToggleBell(person) }
                )
            }
        }
    }
}

@Composable
private fun PersonalityItemCard(
    item: ProminentPersonality,
    isSelected: Boolean,
    isSubscribed: Boolean,
    onClick: () -> Unit,
    onToggleBell: () -> Unit
) {
    val colors = LocalAppColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.width(72.dp)
    ) {
        Box(
            modifier = Modifier.size(68.dp),
            contentAlignment = Alignment.Center
        ) {
            // Outer Story-Style Circular Ring
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) {
                            Brush.sweepGradient(
                                listOf(
                                    CyanBright,
                                    Color(0xFFFFD700),
                                    CyanBright
                                )
                            )
                        } else {
                            Brush.sweepGradient(
                                item.ringGradient + item.ringGradient.first()
                            )
                        }
                    )
                    .padding(if (isSelected) 2.5.dp else 1.8.dp)
                    .clip(CircleShape)
                    .background(colors.cardBackground), // gap ring
                contentAlignment = Alignment.Center
            ) {
                // Inner Circular Avatar Container (Padding for pristine ring gap)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(colors.cardElevated)
                        .clickable(onClick = onClick),
                    contentAlignment = Alignment.Center
                ) {
                    // Fallback initials/text if image loading
                    Text(
                        text = item.fallbackInitials,
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    // Profile Image cropped in absolute CircleShape
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(item.imageUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )

                    // If selected, subtle dark-cyan tint overlay
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(CyanBright.copy(alpha = 0.2f))
                        )
                    }
                }
            }

            // Notification Bell Badge / Toggle on Top Start
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(colors.cardBackground)
                    .padding(1.dp)
                    .clip(CircleShape)
                    .background(if (isSubscribed) GoldPrimary else colors.cardElevated)
                    .clickable(onClick = onToggleBell),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isSubscribed) Icons.Default.NotificationsActive else Icons.Outlined.Notifications,
                    contentDescription = if (isSubscribed) "اعلان فعال است" else "فعال‌سازی اعلان",
                    tint = if (isSubscribed) Color(0xFF0B1426) else colors.textSecondary,
                    modifier = Modifier.size(11.dp)
                )
            }

            // Selection Checkmark Badge
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 2.dp, bottom = 2.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(colors.cardBackground)
                        .padding(1.5.dp)
                        .clip(CircleShape)
                        .background(CyanBright),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "انتخاب شده",
                        tint = Color(0xFF0B1426),
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }

        // Personality Name
        Text(
            text = item.displayName,
            color = if (isSelected) CyanBright else colors.textPrimary,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.clickable(onClick = onClick)
        )
    }
}

/**
 * Personality Notification Management Dialog
 */
@Composable
private fun PersonalityNotificationDialog(
    subscribedList: Set<String>,
    checkIntervalMinutes: Long,
    onSelectInterval: (Long) -> Unit,
    onToggle: (ProminentPersonality) -> Unit,
    onToggleAll: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val allActive = PROMINENT_PERSONALITIES.isNotEmpty() && PROMINENT_PERSONALITIES.all { person ->
        subscribedList.any { it.equals(person.username, ignoreCase = true) }
    }

    val isNotifPermissionOk = NewsNotificationHelper.areNotificationsEnabled(context)
    val isChannelOk = NewsNotificationHelper.isChannelEnabled(context)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = colors.cardElevated,
            shape = RoundedCornerShape(20.dp),
            title = {
                com.example.ui.components.ExternalBarcodeDialogWindowHook(enabled = true)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(GoldPrimary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = GoldPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "اعلان مواضع چهره‌های برجسته",
                                color = colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "استعلام اختصاصی اخبار شخصیت‌های انتخاب‌شده",
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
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
                    // System Notification & Channel Status Banner
                    if (!isNotifPermissionOk || !isChannelOk) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFE53935).copy(alpha = 0.12f))
                                .border(1.dp, Color(0xFFE53935).copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(text = "⚠️", fontSize = 13.sp)
                                Text(
                                    text = if (!isNotifPermissionOk) {
                                        "مجوز ارسال اعلان سیستم برای برنامه غیرفعال است."
                                    } else {
                                        "کانال اعلان مواضع چهره‌ها در تنظیمات سیستم مسدود است."
                                    },
                                    color = Color(0xFFFF8A80),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "تا زمان فعال‌سازی مجوز در دستگاه، اعلان‌ها نمایش داده نمی‌شوند.",
                                color = colors.textSecondary,
                                fontSize = 10.sp
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .border(1.dp, Color(0xFFFF8A80), RoundedCornerShape(6.dp))
                                    .clickable { NewsNotificationHelper.openNotificationSettings(context) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "باز کردن تنظیمات اعلان دستگاه",
                                    color = Color(0xFFFF8A80),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF10B981).copy(alpha = 0.12f))
                                .border(1.dp, Color(0xFF10B981).copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(text = "✓", color = Color(0xFF10B981), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(
                                text = "مجوز سیستم و کانال اعلان فعال است.",
                                color = Color(0xFF34D399),
                                fontSize = 11.sp
                            )
                        }
                    }

                    // Check Interval Selector (30 or 60 Minutes)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.cardBackground)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "بازه بررسی دوره‌ای در پس‌زمینه:",
                            color = colors.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(30L to "۳۰ دقیقه (پیش‌فرض)", 60L to "۶۰ دقیقه").forEach { (interval, label) ->
                                val isSelected = checkIntervalMinutes == interval
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) GoldPrimary.copy(alpha = 0.2f) else colors.cardElevated)
                                        .border(
                                            width = 1.dp,
                                            color = if (isSelected) GoldPrimary else colors.cardBorder,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable { onSelectInterval(interval) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = if (isSelected) GoldPrimary else colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                        Text(
                            text = "بررسی دوره‌ای با WorkManager و شرط اتصال اینترنت زمان‌بندی می‌شود (در حالت خواب عمیق سیستم‌عامل، زمان‌بندی تقریبی است).",
                            color = colors.textSecondary,
                            fontSize = 9.5.sp,
                            lineHeight = 14.sp
                        )
                    }

                    // Master Switch Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.cardBackground)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (allActive) "غیرفعال‌سازی همه" else "فعال‌سازی اعلان برای همه چهره‌ها",
                            color = if (allActive) GoldPrimary else colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Switch(
                            checked = allActive,
                            onCheckedChange = { onToggleAll(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF0F172A),
                                checkedTrackColor = GoldPrimary,
                                uncheckedThumbColor = colors.textSecondary,
                                uncheckedTrackColor = colors.cardBorder
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    // Personality Items List
                    PROMINENT_PERSONALITIES.forEach { person ->
                        val isSubscribed = subscribedList.any { it.equals(person.username, ignoreCase = true) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSubscribed) colors.cardBackground else colors.cardBackground.copy(alpha = 0.6f))
                                .border(
                                    width = 1.dp,
                                    color = if (isSubscribed) GoldPrimary.copy(alpha = 0.45f) else colors.cardBorder.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                // Avatar circle
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.sweepGradient(
                                                person.ringGradient + person.ringGradient.first()
                                            )
                                        )
                                        .padding(1.5.dp)
                                        .clip(CircleShape)
                                        .background(colors.cardBackground),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current)
                                            .data(person.imageUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = person.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                    )
                                }

                                Column {
                                    Text(
                                        text = person.displayName,
                                        color = colors.textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "@${person.username} • ${person.roleTitle}",
                                        color = colors.textSecondary,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Switch(
                                    checked = isSubscribed,
                                    onCheckedChange = { onToggle(person) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color(0xFF0F172A),
                                        checkedTrackColor = GoldPrimary,
                                        uncheckedThumbColor = colors.textSecondary,
                                        uncheckedTrackColor = colors.cardBorder
                                    )
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "بستن و ذخیره",
                        color = Color(0xFF0B1426),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        )
    }
}

/**
 * Search & Sort Section
 */
@Composable
private fun NewsSearchBarSection(
    searchQuery: String,
    sortOrder: String,
    onSearchQueryChange: (String) -> Unit,
    onSortOrderChange: (String) -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Search Input
        Box(
            modifier = Modifier
                .weight(1f)
                .height(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.cardBackground)
                .border(1.dp, colors.inputBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(15.dp)
                )

                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    textStyle = TextStyle(
                        color = colors.textPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Start,
                        textDirection = TextDirection.ContentOrRtl
                    ),
                    singleLine = true,
                    cursorBrush = SolidColor(EmeraldGlow),
                    modifier = Modifier.weight(1f),
                    decorationBox = { innerTextField ->
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "جستجوی اخبار، نماد، منبع یا کلمات کلیدی...",
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                        innerTextField()
                    }
                )

                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "پاک کردن",
                        tint = colors.textSecondary,
                        modifier = Modifier
                            .size(14.dp)
                            .clickable { onSearchQueryChange("") }
                    )
                }
            }
        }

        // Sort toggle (Newest / Oldest)
        Box(
            modifier = Modifier
                .height(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.cardBackground)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                .clickable {
                    onSortOrderChange(if (sortOrder == "newest") "oldest" else "newest")
                }
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Sort,
                    contentDescription = null,
                    tint = GoldLight,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (sortOrder == "newest") "جدیدترین" else "قدیمی‌ترین",
                    color = GoldLight,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/**
 * News Card Item
 */
@Composable
private fun NewsItemCard(
    item: NewsItem,
    isBookmarked: Boolean,
    onBookmarkClick: () -> Unit,
    onCardClick: () -> Unit,
    onShareClick: () -> Unit,
    onKeywordClick: (String) -> Unit
) {
    val relativeTime = remember(item.timestamp, item.date) {
        formatRelativeTimePersian(item.timestamp, item.date)
    }
    val colors = LocalAppColors.current
    val cardShape = RoundedCornerShape(14.dp)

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
                        Color(0xFF38BDF8), // خط پررنگ‌تر در تم روشن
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
                elevation = if (colors.isDark) 5.dp else 3.5.dp,
                shape = cardShape,
                ambientColor = if (colors.isDark) Color(0x40000000) else Color(0x16000000),
                spotColor = if (colors.isDark) Color(0x60000000) else Color(0x28000000)
            )
            .frostedGlassCard(
                colors = colors,
                shape = cardShape,
                borderWidth = 1.5.dp,
                borderBrush = cardBorderBrush
            )
            .clickable(onClick = onCardClick)
            .padding(13.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Card Header: Platform, Source, Time, Bookmark
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Platform badge
                    PlatformBadge(platform = item.platform, source = item.source)

                    // Source Name
                    Text(
                        text = item.sourceFormatted,
                        color = colors.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Dot
                    Text(text = "•", color = colors.textSecondary, fontSize = 10.sp)

                    // Category
                    Text(
                        text = item.categoryTitle,
                        color = getCategoryColor(item.category),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = relativeTime,
                        color = colors.textSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Icon(
                        imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "نشان‌کردن",
                        tint = if (isBookmarked) GoldLight else colors.textSecondary,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable(onClick = onBookmarkClick)
                    )
                }
            }

            // Image (if available)
            if (item.images.isNotEmpty()) {
                val imageUrl = item.images.first()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardElevated)
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(imageUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Title
            val displayTitle = if (item.aiTranslation.isNotBlank() && isEnglishText(item.title)) {
                item.aiTranslation.take(150)
            } else {
                item.title.ifEmpty { item.content.take(120) }
            }

            Text(
                text = displayTitle,
                color = colors.textPrimary,
                fontSize = 16.5.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 24.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            // Content Snippet or AI Analysis under Title (clean styling without purple box)
            val snippet = if (item.aiAnalysis.isNotBlank()) {
                item.aiAnalysis
            } else if (item.aiTranslation.isNotBlank() && item.aiTranslation != displayTitle) {
                item.aiTranslation
            } else if (item.content.isNotBlank() && item.content != displayTitle && !isEnglishText(item.content)) {
                item.content
            } else if (item.aiTranslation.isBlank() && item.content.isNotBlank() && item.content != displayTitle) {
                item.content
            } else {
                ""
            }
            if (snippet.isNotBlank()) {
                Text(
                    text = snippet,
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // AI Badges & Keywords
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // AI features tags
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (item.aiTranslation.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(CyanAccent.copy(alpha = 0.15f))
                                .border(1.dp, CyanAccent.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Default.Language, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(11.dp))
                                Text("ترجمه هوشمند", color = CyanAccent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (item.aiAnalysis.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(BadgePurpleBg)
                                .border(1.dp, BadgePurpleBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = BadgePurpleText, modifier = Modifier.size(11.dp))
                                Text("تحلیل اثر بازار", color = BadgePurpleText, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Action button: Share (کل کارت برای مطالعه کامل قابل لمس است)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onShareClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "اشتراک‌گذاری",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Keyword tags (first 3)
            if (item.keywords.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item.keywords.take(4).forEach { kw ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.cardElevated)
                                .clickable { onKeywordClick(kw) }
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "#$kw",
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

/**
 * Platform Badge Component
 */
@Composable
private fun PlatformBadge(platform: String, source: String) {
    val (label, bg, fg) = when (platform.lowercase()) {
        "telegram" -> Triple("تلگرام", Color(0xFF229ED9).copy(alpha = 0.2f), Color(0xFF229ED9))
        "x" -> Triple("X", Color(0xFF1DA1F2).copy(alpha = 0.2f), Color(0xFFE1E8ED))
        else -> Triple("وب‌سایت", Color(0xFF4CAF50).copy(alpha = 0.2f), Color(0xFF81C784))
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Full News Detail Reading Modal Dialog
 */
@Composable
private fun NewsDetailDialog(
    item: NewsItem,
    isBookmarked: Boolean,
    isTranslating: Boolean = false,
    onBookmarkToggle: () -> Unit,
    onTranslateGoogle: () -> Unit = {},
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    val isEnglish = isEnglishText(item.title) || isEnglishText(item.content)
    var selectedTab by remember {
        mutableIntStateOf(
            if (item.aiTranslation.isNotBlank() || isEnglish) 1 else if (item.aiAnalysis.isNotBlank()) 2 else 0
        )
    }

    val colors = LocalAppColors.current
    val context = LocalContext.current

    Dialog(onDismissRequest = onDismiss) {
        com.example.ui.components.ExternalBarcodeDialogWindowHook(enabled = true)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.sheetBackground,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.88f)
                    .border(
                        width = if (colors.isGlass) 1.2.dp else 1.dp,
                        brush = if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder),
                        shape = RoundedCornerShape(20.dp)
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    // Dialog Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PlatformBadge(platform = item.platform, source = item.source)
                            Text(
                                text = item.sourceFormatted,
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    onBookmarkToggle()
                                    val msg = if (!isBookmarked) "خبر به لیست نشان‌شده‌ها افزوده شد" else "خبر از لیست نشان‌شده‌ها حذف شد"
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
                                        width = 1.dp,
                                        color = if (isBookmarked) {
                                            if (colors.isDark) GoldLight else Color(0xFFD97706)
                                        } else {
                                            colors.cardBorder
                                        },
                                        shape = CircleShape
                                    )
                            ) {
                                Icon(
                                    imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = if (isBookmarked) "حذف نشان" else "نشان‌کردن خبر",
                                    tint = if (isBookmarked) {
                                        if (colors.isDark) GoldLight else Color(0xFFB45309)
                                    } else {
                                        colors.textSecondary
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = onShare,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(colors.cardElevated)
                                    .border(1.dp, colors.cardBorder, CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "اشتراک‌گذاری",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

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
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Scrollable content
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Image if available
                        if (item.images.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.cardElevated)
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(item.images.first())
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        // Title (show Persian translation when available or tab is translated/AI, original when viewing original text)
                        val dialogDisplayTitle = if (selectedTab == 0 && isEnglish) {
                            item.title.ifEmpty { item.content }
                        } else if (item.aiTranslation.isNotBlank() && isEnglishText(item.title)) {
                            item.aiTranslation
                        } else {
                            item.title.ifEmpty { item.content }
                        }

                        Text(
                            text = dialogDisplayTitle,
                            color = colors.textPrimary,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 24.sp
                        )

                        // Meta row (date, category)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "دسته‌بندی: ${item.categoryTitle}",
                                color = getCategoryColor(item.category),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )

                            Text(
                                text = PersianFormatters.formatNewsDateShamsi(item.timestamp, item.date),
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        // Tab selectors: Original Text / AI Translation / AI Analysis
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.cardElevated)
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Tab 0: Original
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selectedTab == 0) EmeraldGlow.copy(alpha = 0.2f) else Color.Transparent)
                                    .border(
                                        1.dp,
                                        if (selectedTab == 0) EmeraldGlow else Color.Transparent,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { selectedTab = 0 }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "متن اصلی خبر",
                                    color = if (selectedTab == 0) EmeraldGlow else colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Tab 1: AI / Google Translation
                            Box(
                                modifier = Modifier
                                    .weight(1.2f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selectedTab == 1) CyanAccent.copy(alpha = 0.2f) else Color.Transparent)
                                    .border(
                                        1.dp,
                                        if (selectedTab == 1) CyanAccent else Color.Transparent,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { selectedTab = 1 }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(Icons.Default.Language, contentDescription = null, tint = if (selectedTab == 1) CyanAccent else colors.textSecondary, modifier = Modifier.size(12.dp))
                                    Text(
                                        text = "ترجمه فارسی",
                                        color = if (selectedTab == 1) CyanAccent else colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Tab 2: AI Analysis
                            if (item.aiAnalysis.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selectedTab == 2) BadgePurpleBg else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (selectedTab == 2) BadgePurpleBorder else Color.Transparent,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { selectedTab = 2 }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = if (selectedTab == 2) BadgePurpleText else colors.textSecondary, modifier = Modifier.size(12.dp))
                                        Text(
                                            text = "تحلیل AI",
                                            color = if (selectedTab == 2) BadgePurpleText else colors.textSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        // Tab Content Card
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.cardElevated)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            when (selectedTab) {
                                1 -> {
                                    // Translation Tab (Google Translate / AI)
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(Icons.Default.Language, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(15.dp))
                                                Text(
                                                    text = "ترجمه روان فارسی",
                                                    color = CyanAccent,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            // Re-translate button
                                            if (!isTranslating && isEnglish) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(CyanAccent.copy(alpha = 0.15f))
                                                        .border(1.dp, CyanAccent.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                                        .clickable(onClick = onTranslateGoogle)
                                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        Icon(Icons.Default.Refresh, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(12.dp))
                                                        Text(
                                                            text = if (item.aiTranslation.isNotBlank()) "ترجمه مجدد" else "ترجمه فارسی",
                                                            color = CyanAccent,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (isTranslating) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 24.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(24.dp),
                                                        color = CyanAccent,
                                                        strokeWidth = 2.dp
                                                    )
                                                    Text(
                                                        text = "در حال ترجمه فوری متن...",
                                                        color = colors.textSecondary,
                                                        fontSize = 11.sp
                                                    )
                                                }
                                            }
                                        } else if (item.aiTranslation.isNotBlank()) {
                                            Text(
                                                text = item.aiTranslation,
                                                color = colors.textPrimary,
                                                fontSize = 14.5.sp,
                                                lineHeight = 24.sp
                                            )
                                        } else {
                                            // No translation yet, prompt user to translate
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 12.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "متن این خبر به زبان انگلیسی است.",
                                                    color = colors.textSecondary,
                                                    fontSize = 12.sp
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(CyanAccent)
                                                        .clickable(onClick = onTranslateGoogle)
                                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(Icons.Default.Language, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                                                        Text(
                                                            text = "ترجمه هوشمند به فارسی",
                                                            color = Color.Black,
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                2 -> {
                                    // AI Impact Analysis
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = BadgePurpleText, modifier = Modifier.size(14.dp))
                                            Text(
                                                text = "تحلیل هوش مصنوعی از تاثیر خبر بر بازار:",
                                                color = BadgePurpleText,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = item.aiAnalysis,
                                            color = colors.textPrimary,
                                            fontSize = 14.5.sp,
                                            lineHeight = 24.sp
                                        )
                                    }
                                }
                                else -> {
                                    // Original Content
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (isEnglish && item.aiTranslation.isBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(CyanAccent.copy(alpha = 0.12f))
                                                    .border(1.dp, CyanAccent.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        selectedTab = 1
                                                        onTranslateGoogle()
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(Icons.Default.Language, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(14.dp))
                                                        Text("ترجمه این متن انگلیسی به فارسی", color = CyanAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                    Icon(Icons.Default.Check, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(14.dp))
                                                }
                                            }
                                        }

                                        Text(
                                            text = item.content.ifEmpty { item.title },
                                            color = colors.textPrimary,
                                            fontSize = 14.5.sp,
                                            lineHeight = 24.sp
                                        )
                                    }
                                }
                            }
                        }

                        // Keywords section
                        if (item.keywords.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(text = "کلمات کلیدی و برچسب‌ها:", color = colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    item.keywords.forEach { kw ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colors.cardElevated)
                                                .border(1.dp, colors.cardBorder.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                        ) {
                                            Text(text = "#$kw", color = CyanAccent, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Bottom Action Bar: Bookmark, Open Browser & Share
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // دکمه نشان کردن خبر (گزینه صریح نشان کردن هنگام باز کردن خبر)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isBookmarked) {
                                        if (colors.isDark) GoldPrimary.copy(alpha = 0.25f) else Color(0xFFFEF3C7)
                                    } else {
                                        colors.cardElevated
                                    }
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isBookmarked) {
                                        if (colors.isDark) GoldLight else Color(0xFFD97706)
                                    } else {
                                        colors.cardBorder
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    onBookmarkToggle()
                                    val msg = if (!isBookmarked) "خبر به لیست نشان‌شده‌ها افزوده شد" else "خبر از لیست نشان‌شده‌ها حذف شد"
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = null,
                                    tint = if (isBookmarked) {
                                        if (colors.isDark) GoldLight else Color(0xFFB45309)
                                    } else {
                                        colors.textSecondary
                                    },
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = if (isBookmarked) "نشان‌شده" else "نشان‌کردن خبر",
                                    color = if (isBookmarked) {
                                        if (colors.isDark) GoldLight else Color(0xFF92400E)
                                    } else {
                                        colors.textPrimary
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isBookmarked) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }

                        if (item.url.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.cardElevated)
                                    .border(1.dp, EmeraldGlow.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                    .clickable(onClick = onOpenBrowser),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "منبع اصلی",
                                        color = EmeraldGlow,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(GoldPrimary, GoldLight)
                                    )
                                )
                                .clickable(onClick = onShare),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "اشتراک‌گذاری",
                                    color = Color.Black,
                                    fontSize = 11.5.sp,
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

/**
 * Helpers
 */
private fun shareNewsItem(
    context: Context,
    item: NewsItem,
    exportController: com.example.data.util.DocumentExportController
) {
    exportController.launchFileExport(
        key = "news_pdf_${item.id}",
        label = "در حال تولید PDF خبر...",
        producer = { isCancelled ->
            PdfExportHelper.buildNewsPdfFileAsync(context, item, isCancelled)
        },
        onReady = { pdfFile ->
            PdfExportHelper.shareNewsPdfFile(context, item, pdfFile)
        },
        onError = {
            Toast.makeText(context, "خطا در اشتراک‌گذاری PDF خبر", Toast.LENGTH_SHORT).show()
        }
    )
}

private fun formatRelativeTimePersian(timestamp: Long, dateStr: String): String {
    val tsSeconds = when {
        timestamp > 1_000_000_000_000L -> timestamp / 1000
        timestamp > 1_000_000L -> timestamp
        else -> 0L
    }
    val now = System.currentTimeMillis() / 1000
    if (tsSeconds > 0) {
        val diff = now - tsSeconds
        if (diff >= 0) {
            return when {
                diff < 60 -> "لحظاتی پیش"
                diff < 3600 -> "${PersianFormatters.toPersianDigits((diff / 60).toString())} دقیقه پیش"
                diff < 86400 -> "${PersianFormatters.toPersianDigits((diff / 3600).toString())} ساعت پیش"
                diff < 604800 -> "${PersianFormatters.toPersianDigits((diff / 86400).toString())} روز پیش"
                else -> PersianFormatters.formatNewsDateShamsi(timestamp, dateStr)
            }
        }
    }
    return PersianFormatters.formatNewsDateShamsi(timestamp, dateStr)
}

private fun isEnglishText(text: String): Boolean {
    val englishCharCount = text.count { it in 'A'..'Z' || it in 'a'..'z' }
    return englishCharCount > text.length * 0.4
}

private fun getCategoryColor(category: String): Color {
    return when (category.lowercase()) {
        "commodities" -> GoldLight
        "forex" -> EmeraldGlow
        "crypto" -> CyanAccent
        "markets" -> Color(0xFF64B5F6)
        "economy" -> Color(0xFFFFB74D)
        "iran" -> Color(0xFF81C784)
        "world" -> Color(0xFFBA68C8)
        "technology" -> CyanBright
        else -> Color(0xFF94A3B8)
    }
}
