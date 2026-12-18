package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.InventoryEventActorRef
import com.example.data.db.InventoryPartEventEntity
import com.example.data.util.InventoryHistoryFilterCategory
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.viewmodel.GoldCalculatorViewModel
import androidx.compose.runtime.mutableLongStateOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val GLOBAL_HISTORY_PAGE_SIZE = 50

/**
 * صفحه/دیالوگ مستقل «تاریخچه کل تغییرات انبار» (بازشونده از داخل گزارش موجودی انبار و تحلیل فروش).
 * شامل تمام پارت‌های همه خانواده‌ها و پارت‌های حذف‌شده با صفحه‌بندی، فیلتر بازه تاریخ شمسی،
 * فیلتر نوع عملیات، جستجوی بارکد/سریال/فاکتور/انگ و فیلتر شرطی فروشنده (برای نسخه چندفروشنده‌ای آینده).
 */
@Composable
fun InventoryGlobalHistoryDialog(
    viewModel: GoldCalculatorViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val today = remember { PersianFormatters.getShamsiDateDaysAgo(0) }

    var searchQuery by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf(HistoryDatePreset.ALL) }
    var fromJalali by remember { mutableStateOf(PersianFormatters.getShamsiDateDaysAgo(29)) }
    var toJalali by remember { mutableStateOf(today) }
    var selectedCategory by remember { mutableStateOf(InventoryHistoryFilterCategory.ALL) }
    var selectedActorId by remember { mutableStateOf("") }
    var availableActors by remember { mutableStateOf<List<InventoryEventActorRef>>(emptyList()) }

    var events by remember { mutableStateOf<List<InventoryPartEventEntity>>(emptyList()) }
    var totalCount by remember { mutableIntStateOf(0) }
    var hasMore by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var activeRequestGeneration by remember { mutableLongStateOf(0L) }
    var loadMoreJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        availableActors = viewModel.getInventoryHistoryActors()
    }

    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            debouncedQuery = ""
        } else {
            delay(220L)
            debouncedQuery = searchQuery.trim()
        }
    }

    val (fromTs, toTs) = remember(selectedPreset, fromJalali, toJalali) {
        resolveDatePresetBounds(selectedPreset, fromJalali, toJalali)
    }

    LaunchedEffect(debouncedQuery, fromTs, toTs, selectedCategory, selectedActorId) {
        loadMoreJob?.cancel()
        loadMoreJob = null
        isLoadingMore = false
        val generation = activeRequestGeneration + 1L
        activeRequestGeneration = generation
        isLoading = true
        val page = viewModel.loadGlobalInventoryHistoryPage(
            fromTs = fromTs,
            toTs = toTs,
            filterCategory = selectedCategory,
            searchQuery = debouncedQuery,
            actorId = selectedActorId,
            limit = GLOBAL_HISTORY_PAGE_SIZE,
            offset = 0
        )
        if (generation != activeRequestGeneration) return@LaunchedEffect
        events = page.events
        totalCount = page.totalCount
        hasMore = page.hasMore
        isLoading = false
    }

    InventoryGlobalHistoryDialogContent(
        events = events,
        totalCount = totalCount,
        hasMore = hasMore,
        isLoading = isLoading,
        isLoadingMore = isLoadingMore,
        searchQuery = searchQuery,
        selectedPreset = selectedPreset,
        fromJalali = fromJalali,
        toJalali = toJalali,
        selectedCategory = selectedCategory,
        availableActors = availableActors,
        selectedActorId = selectedActorId,
        onSearchQueryChange = { searchQuery = it },
        onPresetSelected = { selectedPreset = it },
        onFromJalaliChange = { fromJalali = it },
        onToJalaliChange = { toJalali = it },
        onCategorySelected = { selectedCategory = it },
        onActorSelected = { selectedActorId = it },
        onLoadMore = {
            if (!isLoading && !isLoadingMore && hasMore) {
                val lastLoaded = events.lastOrNull() ?: return@InventoryGlobalHistoryDialogContent
                val generation = activeRequestGeneration
                loadMoreJob?.cancel()
                loadMoreJob = scope.launch {
                    isLoadingMore = true
                    try {
                        val nextPage = viewModel.loadGlobalInventoryHistoryPage(
                            fromTs = fromTs,
                            toTs = toTs,
                            filterCategory = selectedCategory,
                            searchQuery = debouncedQuery,
                            actorId = selectedActorId,
                            limit = GLOBAL_HISTORY_PAGE_SIZE,
                            cursorTs = lastLoaded.timestamp,
                            cursorId = lastLoaded.id
                        )
                        if (generation != activeRequestGeneration) return@launch
                        val existingIds = events.asSequence().map { it.id }.toHashSet()
                        val uniqueNext = nextPage.events.filter { it.id !in existingIds }
                        events = events + uniqueNext
                        totalCount = nextPage.totalCount
                        hasMore = nextPage.hasMore && uniqueNext.isNotEmpty()
                    } finally {
                        if (generation == activeRequestGeneration) {
                            isLoadingMore = false
                        }
                    }
                }
            }
        },
        onDismiss = onDismiss
    )
}

@Composable
fun InventoryGlobalHistoryDialogContent(
    events: List<InventoryPartEventEntity>,
    totalCount: Int,
    hasMore: Boolean = false,
    isLoading: Boolean = false,
    isLoadingMore: Boolean = false,
    searchQuery: String = "",
    selectedPreset: HistoryDatePreset = HistoryDatePreset.ALL,
    fromJalali: PersianFormatters.JalaliDate = PersianFormatters.getShamsiDateDaysAgo(29),
    toJalali: PersianFormatters.JalaliDate = PersianFormatters.getShamsiDateDaysAgo(0),
    selectedCategory: InventoryHistoryFilterCategory = InventoryHistoryFilterCategory.ALL,
    availableActors: List<InventoryEventActorRef> = emptyList(),
    selectedActorId: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    onPresetSelected: (HistoryDatePreset) -> Unit = {},
    onFromJalaliChange: (PersianFormatters.JalaliDate) -> Unit = {},
    onToJalaliChange: (PersianFormatters.JalaliDate) -> Unit = {},
    onCategorySelected: (InventoryHistoryFilterCategory) -> Unit = {},
    onActorSelected: (String) -> Unit = {},
    onLoadMore: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ExternalBarcodeDialogWindowHook(enabled = true)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (colors.isDark && colors.isGlass) colors.sheetBackground else colors.cardBackground
                    ),
                    border = BorderStroke(1.2.dp, GoldPrimary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .fillMaxHeight(0.92f)
                        .testTag("global_history_dialog")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    ) {
                        // سربرگ تاریخچه کل انبار
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(GoldPrimary.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = null,
                                        tint = GoldPrimary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "تاریخچه کل تغییرات انبار",
                                        color = GoldPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "شامل همه پارت‌ها و اقلام حذف‌شده  •  ${PersianFormatters.toPersianDigits(totalCount.toString())} رویداد",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("global_history_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "بستن تاریخچه کل انبار",
                                    tint = colors.textSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // کادر جستجوی سریع
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = "جستجو: بارکد، سریال، نام کالا، فاکتور، انگ، توضیحات...",
                                    fontSize = 11.5.sp,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "جستجو در تاریخچه",
                                    tint = GoldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = { onSearchQueryChange("") },
                                        modifier = Modifier.testTag("global_history_clear_search_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "پاک کردن جستجو",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else null,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = GoldPrimary,
                                unfocusedBorderColor = colors.cardBorder,
                                focusedContainerColor = colors.cardElevated,
                                unfocusedContainerColor = colors.cardElevated,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("global_history_search_input")
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // فیلتر بازه تاریخ شمسی
                        ShamsiDateRangeFilterBar(
                            selectedPreset = selectedPreset,
                            fromJalali = fromJalali,
                            toJalali = toJalali,
                            onPresetSelected = onPresetSelected,
                            onFromJalaliChange = onFromJalaliChange,
                            onToJalaliChange = onToJalaliChange
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        // فیلتر دسته عملیات
                        HistoryCategoryChipsRow(
                            selectedCategory = selectedCategory,
                            onCategorySelected = onCategorySelected
                        )

                        // فیلتر شرطی فروشنده/کاربر (فقط زمانی نمایش داده می‌شود که رویدادها دارای شناسه فروشنده باشند)
                        if (availableActors.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.testTag("global_history_actor_filter_row")
                            ) {
                                item {
                                    val allSelected = selectedActorId.isBlank()
                                    FilterChip(
                                        selected = allSelected,
                                        onClick = { onActorSelected("") },
                                        label = { Text("همه فروشندگان", fontSize = 11.sp) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmeraldPrimary.copy(alpha = 0.2f),
                                            selectedLabelColor = EmeraldPrimary,
                                            selectedLeadingIconColor = EmeraldPrimary,
                                            containerColor = colors.cardElevated,
                                            labelColor = colors.textSecondary
                                        ),
                                        modifier = Modifier.testTag("global_history_actor_all")
                                    )
                                }
                                items(availableActors) { actor ->
                                    val isSel = selectedActorId == actor.actorId && actor.actorId.isNotBlank()
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { onActorSelected(actor.actorId) },
                                        label = {
                                            Text(
                                                text = actor.actorName.ifBlank { actor.actorId },
                                                fontSize = 11.sp
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmeraldPrimary.copy(alpha = 0.2f),
                                            selectedLabelColor = EmeraldPrimary,
                                            containerColor = colors.cardElevated,
                                            labelColor = colors.textSecondary
                                        ),
                                        modifier = Modifier.testTag("global_history_actor_${actor.actorId}")
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                        Spacer(modifier = Modifier.height(8.dp))

                        // لیست رویدادها
                        when {
                            isLoading -> {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = GoldPrimary,
                                        modifier = Modifier.size(30.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                }
                            }
                            events.isEmpty() -> {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .testTag("global_history_empty_state"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.History,
                                            contentDescription = null,
                                            tint = colors.textMuted,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Text(
                                            text = "هیچ رویدادی با فیلترهای انتخاب‌شده یافت نشد.",
                                            color = colors.textSecondary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                            else -> {
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .testTag("global_history_list"),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(bottom = 12.dp)
                                ) {
                                    itemsIndexed(
                                        items = events,
                                        key = { index, ev -> "${ev.id}_${ev.timestamp}_$index" }
                                    ) { _, event ->
                                        InventoryHistoryEventCard(
                                            event = event,
                                            stepNumber = null,
                                            showItemIdentity = true
                                        )
                                    }

                                    if (hasMore) {
                                        item(key = "load_more_footer") {
                                            OutlinedButton(
                                                onClick = onLoadMore,
                                                enabled = !isLoadingMore,
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.65f)),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("global_history_load_more_button")
                                            ) {
                                                if (isLoadingMore) {
                                                    CircularProgressIndicator(
                                                        color = CyanAccent,
                                                        modifier = Modifier.size(18.dp),
                                                        strokeWidth = 2.dp
                                                    )
                                                } else {
                                                    Text(
                                                        text = "بارگذاری رویدادهای بیشتر (${PersianFormatters.toPersianDigits(events.size.toString())} از ${PersianFormatters.toPersianDigits(totalCount.toString())})",
                                                        color = CyanAccent,
                                                        fontSize = 12.sp,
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
}
