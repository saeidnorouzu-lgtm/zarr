package com.example.ui.screens

import android.content.Context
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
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
import com.example.data.model.EconomicCalendarItem
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.*
import com.example.ui.viewmodel.EconomicCalendarViewModel

private val HighImpactColor = Color(0xFFFF4D4D)
private val MediumImpactColor = Color(0xFFFFA726)
private val LowImpactColor = Color(0xFF66BB6A)

@Composable
fun EconomicCalendarBottomSheet(
    onDismiss: () -> Unit,
    viewModel: EconomicCalendarViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val handleBackPress = {
        if (uiState.selectedDetailItem != null) {
            viewModel.selectDetailItem(null)
        } else {
            onDismiss()
        }
    }

    BackHandler(enabled = true) {
        handleBackPress()
    }

    Dialog(
        onDismissRequest = { handleBackPress() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(enabled = true) {
            handleBackPress()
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
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header Bar
                    CalendarHeaderBar(
                        totalEvents = uiState.items.size,
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = { viewModel.refresh(context) },
                        onDismiss = onDismiss
                    )

                    // Period Selector Tabs (دیروز / امروز / فردا / این هفته / هفته آینده)
                    PeriodSelectorTabs(
                        selectedPeriod = uiState.selectedPeriod,
                        onPeriodSelected = { viewModel.setPeriod(it) }
                    )

                    // Currency Filter Bar (🇺🇸 USD, 🇪🇺 EUR, 🇬🇧 GBP, ...)
                    CurrencyFilterBar(
                        selectedCurrency = uiState.selectedCurrency,
                        onCurrencySelected = { viewModel.setCurrency(it) }
                    )

                    // Secondary Filters & Search (اهمیت، دسته‌بندی، جستجو)
                    FiltersAndSearchSection(
                        selectedImportance = uiState.selectedImportance,
                        selectedCategory = uiState.selectedCategory,
                        searchQuery = uiState.searchQuery,
                        onlyHighImpact = uiState.onlyHighImpact,
                        onlyBookmarked = uiState.onlyBookmarked,
                        onImportanceSelected = { viewModel.setImportance(it) },
                        onCategorySelected = { viewModel.setCategory(it) },
                        onSearchQueryChanged = { viewModel.setSearchQuery(it) },
                        onToggleOnlyHighImpact = { viewModel.toggleOnlyHighImpact() },
                        onToggleOnlyBookmarked = { viewModel.toggleOnlyBookmarked() }
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Content Section
                    Box(modifier = Modifier.weight(1f)) {
                        when {
                            uiState.isLoading -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = GoldPrimary,
                                            strokeWidth = 3.dp,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Text(
                                            text = "در حال دریافت تقویم رویدادهای اقتصادی...",
                                            color = colors.textSecondary,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }

                            uiState.errorMessage != null && uiState.items.isEmpty() -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(24.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Info,
                                            contentDescription = null,
                                            tint = RubyRed,
                                            modifier = Modifier.size(44.dp)
                                        )
                                        val displayError = (uiState.errorMessage ?: "خطا در اتصال به سرور")
                                            .replace("ntrading.ir", "Zarafzar", ignoreCase = true)
                                        Text(
                                            text = displayError,
                                            color = colors.textPrimary,
                                            fontSize = 14.sp,
                                            textAlign = TextAlign.Center
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(GoldPrimary)
                                                .clickable { viewModel.refresh(context) }
                                                .padding(horizontal = 20.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = "تلاش مجدد",
                                                color = Color.Black,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                }
                            }

                            uiState.filteredItems.isEmpty() -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(24.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.DateRange,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(48.dp)
                                        )
                                        Text(
                                            text = "هیچ رویدادی با این فیلترها یافت نشد",
                                            color = colors.textSecondary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "فیلتر ارز، اهمیت یا جستجو را تغییر دهید",
                                            color = colors.textSecondary,
                                            fontSize = 11.5.sp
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
                                        top = 8.dp,
                                        bottom = 120.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    uiState.groupedByDate.forEach { (dateHeader, itemsInDate) ->
                                        item(key = "header_$dateHeader") {
                                            DateGroupHeader(
                                                dateHeader = dateHeader,
                                                eventsCount = itemsInDate.size
                                            )
                                        }

                                        items(itemsInDate, key = { it.occurrenceId }) { item ->
                                            val isBookmarked = uiState.bookmarkedOccurrenceIds.contains(item.occurrenceId)
                                            EconomicEventCard(
                                                item = item,
                                                isBookmarked = isBookmarked,
                                                onClick = { viewModel.selectDetailItem(item) },
                                                onBookmarkClick = { viewModel.toggleBookmark(item.occurrenceId) },
                                                onShareClick = { shareEvent(context, item) }
                                            )
                                        }
                                    }

                                    item(key = "bottom_safe_spacer") {
                                        Spacer(modifier = Modifier.height(64.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Event Details Dialog
                if (uiState.selectedDetailItem != null) {
                    val detailItem = uiState.selectedDetailItem!!
                    val isBookmarked = uiState.bookmarkedOccurrenceIds.contains(detailItem.occurrenceId)

                    EconomicEventDetailDialog(
                        item = detailItem,
                        isBookmarked = isBookmarked,
                        onBookmarkToggle = { viewModel.toggleBookmark(detailItem.occurrenceId) },
                        onDismiss = { viewModel.selectDetailItem(null) },
                        onShare = { shareEvent(context, detailItem) },
                        onOpenSource = {
                            if (detailItem.sourceUrl.isNotBlank()) {
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(detailItem.sourceUrl))
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "عدم امکان باز کردن آدرس وب", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

/**
 * Top Header Bar
 */
@Composable
private fun CalendarHeaderBar(
    totalEvents: Int,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.cardElevated)
            .border(
                1.dp,
                if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder),
                RectangleShape
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Right (in RTL): Title & Icon
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(GoldPrimary.copy(alpha = 0.25f), Color.Transparent)
                            )
                        )
                        .border(1.dp, GoldPrimary.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.DateRange,
                        contentDescription = null,
                        tint = GoldLight,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "تقویم رویدادهای اقتصادی",
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(GoldPrimary.copy(alpha = 0.2f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "بازار جهانی",
                                color = GoldLight,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        text = "شاخص‌های کلیدی، نرخ بهره و داده‌های بازار طلا و ارز",
                        color = colors.textSecondary,
                        fontSize = 10.5.sp
                    )
                }
            }

            // Left (in RTL): Action buttons (Refresh & Close)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.cardElevated)
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            color = GoldPrimary,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "بروزرسانی",
                            tint = CyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.cardElevated)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "بستن",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Period Selector (today, yesterday, tomorrow, this_week, next_week)
 */
@Composable
private fun PeriodSelectorTabs(
    selectedPeriod: String,
    onPeriodSelected: (String) -> Unit
) {
    val colors = LocalAppColors.current
    val periods = listOf(
        "today" to "امروز",
        "tomorrow" to "فردا",
        "yesterday" to "دیروز",
        "this_week" to "این هفته",
        "next_week" to "هفته آینده"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.cardElevated)
            .border(
                1.dp,
                if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder),
                RoundedCornerShape(12.dp)
            )
            .padding(3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        periods.forEach { (key, label) ->
            val isSelected = selectedPeriod == key
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        if (isSelected) Brush.horizontalGradient(listOf(GoldPrimary, GoldLight))
                        else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                    )
                    .clickable { onPeriodSelected(key) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (isSelected) Color.Black else colors.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

/**
 * Currency Filter Bar with country flags
 */
@Composable
private fun CurrencyFilterBar(
    selectedCurrency: String,
    onCurrencySelected: (String) -> Unit
) {
    val colors = LocalAppColors.current
    val currencies = listOf(
        "ALL" to "🌐 همه ارزها",
        "USD" to "🇺🇸 USD",
        "EUR" to "🇪🇺 EUR",
        "GBP" to "🇬🇧 GBP",
        "JPY" to "🇯🇵 JPY",
        "AUD" to "🇦🇺 AUD",
        "CAD" to "🇨🇦 CAD",
        "CNY" to "🇨🇳 CNY",
        "CHF" to "🇨🇭 CHF",
        "NZD" to "🇳🇿 NZD",
        "INR" to "🇮🇳 INR",
        "BRL" to "🇧🇷 BRL",
        "RUB" to "🇷🇺 RUB",
        "ZAR" to "🇿🇦 ZAR"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        currencies.forEach { (code, display) ->
            val isSelected = selectedCurrency == code
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSelected) CyanAccent.copy(alpha = 0.2f) else colors.cardElevated)
                    .border(
                        1.dp,
                        if (isSelected) CyanAccent else colors.cardBorder,
                        RoundedCornerShape(16.dp)
                    )
                    .clickable { onCurrencySelected(code) }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = display,
                    color = if (isSelected) CyanAccent else colors.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

/**
 * Filter Chips and Search Bar
 */
@Composable
private fun FiltersAndSearchSection(
    selectedImportance: String,
    selectedCategory: String,
    searchQuery: String,
    onlyHighImpact: Boolean,
    onlyBookmarked: Boolean,
    onImportanceSelected: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onToggleOnlyHighImpact: () -> Unit,
    onToggleOnlyBookmarked: () -> Unit
) {
    val colors = LocalAppColors.current
    var isSearchExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Quick Filter Chips (High Impact, Bookmarks, Search)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                // High Impact Toggle
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (onlyHighImpact || selectedImportance == "high") HighImpactColor.copy(alpha = 0.2f) else colors.cardElevated)
                        .border(
                            1.dp,
                            if (onlyHighImpact || selectedImportance == "high") HighImpactColor else colors.cardBorder,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onToggleOnlyHighImpact() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text("🔴", fontSize = 10.sp)
                        Text(
                            text = "اثر بالا",
                            color = if (onlyHighImpact || selectedImportance == "high") HighImpactColor else colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Medium Impact Filter
                val isMed = selectedImportance == "medium"
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isMed) MediumImpactColor.copy(alpha = 0.2f) else colors.cardElevated)
                        .border(
                            1.dp,
                            if (isMed) MediumImpactColor else colors.cardBorder,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onImportanceSelected(if (isMed) "ALL" else "medium") }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text("🟠", fontSize = 10.sp)
                        Text(
                            text = "متوسط",
                            color = if (isMed) MediumImpactColor else colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }

                // Bookmarked Toggle
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (onlyBookmarked) EmeraldGlow.copy(alpha = 0.2f) else colors.cardElevated)
                        .border(
                            1.dp,
                            if (onlyBookmarked) EmeraldGlow else colors.cardBorder,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onToggleOnlyBookmarked() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            if (onlyBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = null,
                            tint = if (onlyBookmarked) EmeraldGlow else colors.textSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "نشان‌شده‌ها",
                            color = if (onlyBookmarked) EmeraldGlow else colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }

                // Category Filter Spinner (All / Inflation / Employment / Central Banks / etc.)
                CategoryFilterSpinner(
                    selectedCategory = selectedCategory,
                    onCategorySelected = onCategorySelected
                )

                // Search Toggle Button
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (isSearchExpanded || searchQuery.isNotBlank()) GoldPrimary.copy(alpha = 0.2f) else colors.cardElevated)
                        .border(
                            1.dp,
                            if (isSearchExpanded || searchQuery.isNotBlank()) GoldPrimary else colors.cardBorder,
                            CircleShape
                        )
                        .clickable { isSearchExpanded = !isSearchExpanded },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = "جستجو",
                        tint = if (isSearchExpanded || searchQuery.isNotBlank()) GoldLight else colors.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        // Expandable Search Box
        AnimatedVisibility(
            visible = isSearchExpanded || searchQuery.isNotBlank(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                placeholder = {
                    Text("جستجو در نام رویداد، کشور یا شاخص...", color = colors.textSecondary, fontSize = 11.5.sp)
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = GoldPrimary,
                    unfocusedBorderColor = colors.cardBorder,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedContainerColor = colors.cardElevated,
                    unfocusedContainerColor = colors.cardElevated
                ),
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchQueryChanged("") }) {
                            Icon(Icons.Default.Close, contentDescription = "پاک کردن", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun CategoryFilterSpinner(
    selectedCategory: String,
    onCategorySelected: (String) -> Unit
) {
    val colors = LocalAppColors.current
    var isMenuExpanded by remember { mutableStateOf(false) }

    val categories = listOf(
        "ALL" to "همه دسته‌ها",
        "inflation" to "تورم",
        "employment" to "اشتغال",
        "central_banks" to "بانک مرکزی",
        "economic_activity" to "فعالیت اقتصادی",
        "balance" to "تراز تجاری",
        "credit" to "اعتبار"
    )

    val currentLabel = categories.find { it.first == selectedCategory }?.second ?: "همه دسته‌ها"
    val isFiltered = selectedCategory != "ALL"

    Box {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(if (isFiltered) CyanAccent.copy(alpha = 0.2f) else colors.cardElevated)
                .border(
                    1.dp,
                    if (isFiltered) CyanAccent else colors.cardBorder,
                    RoundedCornerShape(14.dp)
                )
                .clickable { isMenuExpanded = true }
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Category,
                    contentDescription = null,
                    tint = if (isFiltered) CyanAccent else colors.textSecondary,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = currentLabel,
                    color = if (isFiltered) CyanAccent else colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = if (isFiltered) FontWeight.Bold else FontWeight.Normal
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "باز کردن منوی دسته‌ها",
                    tint = if (isFiltered) CyanAccent else colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        DropdownMenu(
            expanded = isMenuExpanded,
            onDismissRequest = { isMenuExpanded = false },
            modifier = Modifier
                .background(colors.cardElevated)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
        ) {
            categories.forEach { (catKey, catName) ->
                val isSelected = (selectedCategory == catKey)
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = catName,
                                color = if (isSelected) CyanAccent else colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                            if (isSelected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    },
                    onClick = {
                        isMenuExpanded = false
                        onCategorySelected(catKey)
                    }
                )
            }
        }
    }
}

/**
 * Group Header by Shamsi Date (e.g. دوشنبه ۱۴۰۵/۰۶/۱۰)
 */
@Composable
private fun DateGroupHeader(
    dateHeader: String,
    eventsCount: Int
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(GoldPrimary)
            )
            Text(
                text = PersianFormatters.toPersianDigits(dateHeader),
                color = GoldLight,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Text(
            text = "${PersianFormatters.toPersianDigits(eventsCount.toString())} رویداد",
            color = colors.textSecondary,
            fontSize = 10.5.sp
        )
    }
}

/**
 * Single Economic Event Card
 */
@Composable
private fun EconomicEventCard(
    item: EconomicCalendarItem,
    isBookmarked: Boolean,
    onClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onShareClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .frostedGlassCard(
                shape = RoundedCornerShape(16.dp),
                borderBrush = if (item.importance == "high") SolidColor(HighImpactColor.copy(alpha = 0.5f)) else null
            )
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Row 1: Time badge, Country Flag, Currency, Importance Dots, Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left side in RTL (Time + Flag + Currency)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Time Badge (به وقت ایران)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.cardElevated)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                Icons.Default.AccessTime,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = PersianFormatters.toPersianDigits(item.timeIran),
                                color = CyanAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Flag + Currency
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(item.countryFlag, fontSize = 14.sp)
                        Text(
                            text = item.currency,
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Category Pill
                    if (item.categoryFa.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.cardElevated)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = item.categoryFa,
                                color = colors.textSecondary,
                                fontSize = 9.5.sp
                            )
                        }
                    }
                }

                // Right side in RTL (Importance indicators + Bookmark)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Importance Stars / Dots
                    ImportanceBadge(importance = item.importance)

                    // Bookmark Icon
                    Icon(
                        if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "نشان کردن",
                        tint = if (isBookmarked) EmeraldGlow else colors.textSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(onClick = onBookmarkClick)
                    )
                }
            }

            // Row 2: Event Title
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title,
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.longName.isNotBlank() && item.longName != item.title) {
                    Text(
                        text = item.longName,
                        color = colors.textSecondary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Row 3: Data Comparison Table (Actual | Forecast | Previous)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.cardElevated)
                    .border(1.dp, colors.cardBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(vertical = 8.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Column 1: واقعی
                DataColumn(
                    modifier = Modifier.weight(1f),
                    label = "واقعی",
                    value = formatValue(item.actual, item.unit),
                    valueColor = when (item.actualToForecast) {
                        "positive" -> EmeraldGlow
                        "negative" -> RubyRed
                        else -> if (item.isReleased) CyanAccent else colors.textSecondary
                    },
                    isEmphasized = true
                )

                // Column 2: پیش‌بینی
                DataColumn(
                    modifier = Modifier.weight(1f),
                    label = "پیش‌بینی",
                    value = formatValue(item.forecast, item.unit),
                    valueColor = colors.textSecondary
                )

                // Column 3: قبلی
                DataColumn(
                    modifier = Modifier.weight(1f),
                    label = "قبلی",
                    value = formatValue(item.previous, item.unit),
                    valueColor = colors.textSecondary
                )
            }

            // Row 4: Status / Impact summary preview
            if (item.impactOnGoldSummary.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "💡 ${item.impactOnGoldSummary}",
                        color = colors.textSecondary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Text(
                        text = "مشاهده جزئیات ›",
                        color = GoldLight,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun DataColumn(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    isEmphasized: Boolean = false
) {
    val colors = LocalAppColors.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            color = if (isEmphasized) GoldLight else colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = if (isEmphasized) FontWeight.Bold else FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = PersianFormatters.toPersianDigits(value),
            color = valueColor,
            fontSize = if (isEmphasized) 18.5.sp else 16.5.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ImportanceBadge(importance: String) {
    when (importance.lowercase()) {
        "high" -> {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(HighImpactColor.copy(alpha = 0.2f))
                    .border(1.dp, HighImpactColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "★★★ بالا",
                    color = HighImpactColor,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        "medium" -> {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(MediumImpactColor.copy(alpha = 0.2f))
                    .border(1.dp, MediumImpactColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "★★ متوسط",
                    color = MediumImpactColor,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        else -> {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(LowImpactColor.copy(alpha = 0.15f))
                    .border(1.dp, LowImpactColor.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "★ پایین",
                    color = LowImpactColor,
                    fontSize = 9.5.sp
                )
            }
        }
    }
}

/**
 * Detailed View Dialog for an Economic Event
 */
@Composable
private fun EconomicEventDetailDialog(
    item: EconomicCalendarItem,
    isBookmarked: Boolean,
    onBookmarkToggle: () -> Unit,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpenSource: () -> Unit
) {
    val colors = LocalAppColors.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.sheetBackground,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight(0.85f)
                    .border(
                        1.dp,
                        if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder),
                        RoundedCornerShape(20.dp)
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    // Header Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(item.countryFlag, fontSize = 20.sp)
                            Column {
                                Text(
                                    text = "${item.currency} - ${item.countryNameFa}",
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${item.dayOfWeekFa} ${item.dateShamsi} • ساعت ${item.timeIran} (تهران)",
                                    color = colors.textSecondary,
                                    fontSize = 10.5.sp
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(onClick = onBookmarkToggle, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = "نشان کردن",
                                    tint = if (isBookmarked) EmeraldGlow else colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = onShare, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = "اشتراک‌گذاری",
                                    tint = CyanAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "بستن",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        color = colors.cardBorder,
                        thickness = 1.dp,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )

                    // Scrollable content
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Title
                        Text(
                            text = item.title,
                            color = GoldLight,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )

                        if (item.longName.isNotBlank() && item.longName != item.title) {
                            Text(
                                text = item.longName,
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }

                        // Data Table Card
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.cardElevated)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    DataColumn(
                                        modifier = Modifier.weight(1f),
                                        label = "مقدار واقعی",
                                        value = formatValue(item.actual, item.unit),
                                        valueColor = when (item.actualToForecast) {
                                            "positive" -> EmeraldGlow
                                            "negative" -> RubyRed
                                            else -> CyanAccent
                                        },
                                        isEmphasized = true
                                    )
                                    DataColumn(
                                        modifier = Modifier.weight(1f),
                                        label = "پیش‌بینی بازار",
                                        value = formatValue(item.forecast, item.unit),
                                        valueColor = colors.textSecondary
                                    )
                                    DataColumn(
                                        modifier = Modifier.weight(1f),
                                        label = "دوره قبل",
                                        value = formatValue(item.previous, item.unit),
                                        valueColor = colors.textSecondary
                                    )
                                }

                                if (item.referencePeriod.isNotBlank()) {
                                    HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("دوره زمانی گزارش:", color = colors.textSecondary, fontSize = 11.sp)
                                        Text(item.referencePeriod, color = CyanAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // AI Market Impact Box
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(GoldPrimary.copy(alpha = 0.12f))
                                .border(1.dp, GoldPrimary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.TrendingUp,
                                        contentDescription = null,
                                        tint = GoldLight,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "تحلیل اثر بر بازار طلا، ارز و فارکس:",
                                        color = GoldLight,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = item.impactOnGoldSummary,
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    lineHeight = 20.sp
                                )
                            }
                        }

                        // Description
                        if (item.description.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "توضیحات و مفهوم شاخص:",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = item.description,
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    lineHeight = 21.sp
                                )
                            }
                        }

                        // Source Info
                        if (item.source.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.cardElevated)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("منبع رسمی: ${item.source}", color = colors.textSecondary, fontSize = 10.5.sp)
                                if (item.sourceUrl.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.clickable(onClick = onOpenSource),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text("وب‌سایت مرجع", color = CyanAccent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(14.dp))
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

private fun formatValue(value: Double?, unit: String): String {
    if (value == null) return "--"
    val formattedNum = if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(java.util.Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
    return if (unit.isNotBlank()) "$formattedNum $unit" else formattedNum
}

private fun shareEvent(context: Context, item: EconomicCalendarItem) {
    try {
        val shareBody = buildString {
            append("📅 تقویم رویدادهای اقتصادی\n\n")
            append("📌 رویداد: ${item.title}\n")
            append("🌐 کشور / ارز: ${item.countryFlag} ${item.currency} (${item.countryNameFa})\n")
            append("⏰ زمان: ${item.dayOfWeekFa} ${item.dateShamsi} ساعت ${item.timeIran} به وقت ایران\n\n")
            append("📊 ارقام شاخص:\n")
            append("• واقعی: ${formatValue(item.actual, item.unit)}\n")
            append("• پیش‌بینی: ${formatValue(item.forecast, item.unit)}\n")
            append("• قبلی: ${formatValue(item.previous, item.unit)}\n\n")
            if (item.impactOnGoldSummary.isNotBlank()) {
                append("💡 تحلیل اثر بازار:\n${item.impactOnGoldSummary}\n\n")
            }
            append("📲 سامانه هوشمند طلا، ارز و بازارهای مالی")
        }

        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, shareBody)
            type = "text/plain"
        }
        context.startActivity(Intent.createChooser(sendIntent, "اشتراک‌گذاری رویداد تقویم اقتصادی"))
    } catch (_: Exception) {
        Toast.makeText(context, "خطا در اشتراک‌گذاری", Toast.LENGTH_SHORT).show()
    }
}
