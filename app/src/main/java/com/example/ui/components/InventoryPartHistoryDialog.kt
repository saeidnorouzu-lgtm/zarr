package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MoveToInbox
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryPartEventEntity
import com.example.data.util.GoldBarcodeUtil
import com.example.data.util.InventoryHistoryFilterCategory
import com.example.data.util.InventoryHistoryUtil
import com.example.ui.theme.BadgePurpleText
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.RubyRed
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlin.math.abs

enum class HistoryDatePreset(val labelFa: String) {
    ALL("همه تاریخ‌ها"),
    TODAY("امروز"),
    LAST_7_DAYS("۷ روز اخیر"),
    LAST_30_DAYS("۳۰ روز اخیر"),
    CUSTOM("بازه دلخواه")
}

internal fun resolveDatePresetBounds(
    preset: HistoryDatePreset,
    fromJalali: PersianFormatters.JalaliDate,
    toJalali: PersianFormatters.JalaliDate
): Pair<Long, Long> {
    val today = PersianFormatters.getShamsiDateDaysAgo(0)
    return when (preset) {
        HistoryDatePreset.ALL -> 0L to 0L
        HistoryDatePreset.TODAY -> InventoryHistoryUtil.jalaliRangeToEpochBounds(today, today)
        HistoryDatePreset.LAST_7_DAYS -> InventoryHistoryUtil.jalaliRangeToEpochBounds(
            PersianFormatters.getShamsiDateDaysAgo(6),
            today
        )
        HistoryDatePreset.LAST_30_DAYS -> InventoryHistoryUtil.jalaliRangeToEpochBounds(
            PersianFormatters.getShamsiDateDaysAgo(29),
            today
        )
        HistoryDatePreset.CUSTOM -> InventoryHistoryUtil.jalaliRangeToEpochBounds(fromJalali, toJalali)
    }
}

private data class EventVisualStyle(
    val icon: ImageVector,
    val accent: Color
)

private fun resolveEventVisualStyle(eventType: String): EventVisualStyle = when (eventType) {
    InventoryPartEventEntity.EVENT_CREATED -> EventVisualStyle(Icons.Default.AddCircleOutline, EmeraldPrimary)
    InventoryPartEventEntity.EVENT_LOCATION_TRANSFER -> EventVisualStyle(Icons.Default.MoveToInbox, CyanAccent)
    InventoryPartEventEntity.EVENT_EDITED -> EventVisualStyle(Icons.Default.Edit, BadgePurpleText)
    InventoryPartEventEntity.EVENT_SOLD,
    InventoryPartEventEntity.EVENT_PARTIAL_SOLD -> EventVisualStyle(Icons.Default.ShoppingCart, GoldPrimary)
    InventoryPartEventEntity.EVENT_RETURNED -> EventVisualStyle(Icons.Default.Replay, Color(0xFFF97316))
    InventoryPartEventEntity.EVENT_RETURNED_TO_MANUFACTURER -> EventVisualStyle(Icons.Default.Replay, RubyRed)
    InventoryPartEventEntity.EVENT_REPAIR_SENT -> EventVisualStyle(Icons.Default.Build, Color(0xFFF59E0B))
    InventoryPartEventEntity.EVENT_REPAIR_COMPLETED -> EventVisualStyle(Icons.Default.CheckCircle, EmeraldPrimary)
    InventoryPartEventEntity.EVENT_MELT_SENT -> EventVisualStyle(Icons.Default.LocalFireDepartment, Color(0xFFF97316))
    InventoryPartEventEntity.EVENT_MELT_COMPLETED -> EventVisualStyle(Icons.Default.LocalFireDepartment, EmeraldPrimary)
    InventoryPartEventEntity.EVENT_MELT_CANCELLED -> EventVisualStyle(Icons.Default.Replay, RubyRed)
    InventoryPartEventEntity.EVENT_STATUS_TOGGLED -> EventVisualStyle(Icons.Default.ToggleOn, CyanAccent)
    InventoryPartEventEntity.EVENT_DELETED -> EventVisualStyle(Icons.Default.DeleteForever, RubyRed)
    else -> EventVisualStyle(Icons.Default.History, GoldPrimary)
}

/**
 * دیالوگ اختصاصی «تاریخچه کامل پارت» متصل به ViewModel (بازشونده از دکمه تاریخچه روی هر پارت در کارتکس).
 */
@Composable
fun InventoryPartHistoryDialog(
    batch: GoldItemEntity,
    partNumber: Int = 1,
    viewModel: GoldCalculatorViewModel,
    onDismiss: () -> Unit
) {
    val today = remember { PersianFormatters.getShamsiDateDaysAgo(0) }
    var selectedPreset by remember(batch.id) { mutableStateOf(HistoryDatePreset.ALL) }
    var fromJalali by remember(batch.id) { mutableStateOf(PersianFormatters.getShamsiDateDaysAgo(29)) }
    var toJalali by remember(batch.id) { mutableStateOf(today) }
    var selectedCategory by remember(batch.id) { mutableStateOf(InventoryHistoryFilterCategory.ALL) }

    val (fromTs, toTs) = remember(selectedPreset, fromJalali, toJalali) {
        resolveDatePresetBounds(selectedPreset, fromJalali, toJalali)
    }

    val realEventsFlow = remember(batch.id, fromTs, toTs, selectedCategory) {
        viewModel.observePartHistoryEvents(
            itemId = batch.id,
            fromTs = fromTs,
            toTs = toTs,
            filterCategory = selectedCategory
        )
    }
    val realEvents by realEventsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var totalStoredEventsCount by remember(batch.id) { mutableStateOf<Int?>(null) }
    var hasStoredCreationEvent by remember(batch.id) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(batch.id, realEvents.size) {
        totalStoredEventsCount = viewModel.getPartHistoryTotalCount(batch.id)
        hasStoredCreationEvent = viewModel.hasPartHistoryCreationEvent(batch.id)
    }

    val isPureLegacyPart = totalStoredEventsCount == 0
    val needsLegacyCreationAnchor = totalStoredEventsCount != null &&
        totalStoredEventsCount!! > 0 &&
        hasStoredCreationEvent == false

    val displayedEvents = remember(
        realEvents,
        isPureLegacyPart,
        needsLegacyCreationAnchor,
        batch,
        fromTs,
        toTs,
        selectedCategory
    ) {
        fun matchesActiveFilters(ev: InventoryPartEventEntity): Boolean {
            val inDateRange = (fromTs <= 0L || ev.timestamp >= fromTs) &&
                (toTs <= 0L || ev.timestamp <= toTs)
            val inCategory = selectedCategory.eventTypes.isEmpty() ||
                ev.eventType in selectedCategory.eventTypes
            return inDateRange && inCategory
        }
        when {
            isPureLegacyPart -> {
                InventoryHistoryUtil.buildLegacyBaselineEvents(batch).filter(::matchesActiveFilters)
            }
            needsLegacyCreationAnchor -> {
                val anchor = InventoryHistoryUtil.buildLegacyCreatedBaselineEvent(
                    item = batch,
                    hasSubsequentEvents = true
                )?.takeIf(::matchesActiveFilters)
                if (anchor != null) {
                    (realEvents + anchor).sortedWith(
                        compareByDescending<InventoryPartEventEntity> { it.timestamp }
                            .thenByDescending { it.id }
                    )
                } else {
                    realEvents
                }
            }
            else -> realEvents
        }
    }

    val isLegacyBaseline = isPureLegacyPart ||
        displayedEvents.any { InventoryHistoryUtil.isLegacyFallbackEvent(it) }

    InventoryPartHistoryDialogContent(
        batch = batch,
        partNumber = partNumber,
        events = displayedEvents,
        isLegacyBaseline = isLegacyBaseline,
        selectedPreset = selectedPreset,
        fromJalali = fromJalali,
        toJalali = toJalali,
        selectedCategory = selectedCategory,
        onPresetSelected = { selectedPreset = it },
        onFromJalaliChange = { fromJalali = it },
        onToJalaliChange = { toJalali = it },
        onCategorySelected = { selectedCategory = it },
        onDismiss = onDismiss
    )
}

@Composable
fun InventoryPartHistoryDialogContent(
    batch: GoldItemEntity,
    partNumber: Int = 1,
    events: List<InventoryPartEventEntity>,
    isLegacyBaseline: Boolean = false,
    selectedPreset: HistoryDatePreset = HistoryDatePreset.ALL,
    fromJalali: PersianFormatters.JalaliDate = PersianFormatters.getShamsiDateDaysAgo(29),
    toJalali: PersianFormatters.JalaliDate = PersianFormatters.getShamsiDateDaysAgo(0),
    selectedCategory: InventoryHistoryFilterCategory = InventoryHistoryFilterCategory.ALL,
    onPresetSelected: (HistoryDatePreset) -> Unit = {},
    onFromJalaliChange: (PersianFormatters.JalaliDate) -> Unit = {},
    onToJalaliChange: (PersianFormatters.JalaliDate) -> Unit = {},
    onCategorySelected: (InventoryHistoryFilterCategory) -> Unit = {},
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
                    .padding(horizontal = 12.dp, vertical = 20.dp),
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
                        .widthIn(max = 620.dp)
                        .fillMaxHeight(0.88f)
                        .testTag("part_history_dialog")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    ) {
                        // سربرگ پارت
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
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(GoldPrimary.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = null,
                                        tint = GoldPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "تاریخچه اختصاصی پارت شماره ${PersianFormatters.toPersianDigits(partNumber.toString())}",
                                        color = GoldPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${batch.title}  •  بارکد: ${batch.barcode}",
                                        color = colors.textSecondary,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("part_history_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "بستن تاریخچه پارت",
                                    tint = colors.textSecondary
                                )
                            }
                        }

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

                        // فیلتر نوع رویداد
                        HistoryCategoryChipsRow(
                            selectedCategory = selectedCategory,
                            onCategorySelected = onCategorySelected
                        )

                        if (isLegacyBaseline) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CyanAccent.copy(alpha = 0.10f))
                                    .border(0.8.dp, CyanAccent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("part_history_legacy_banner"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "این پارت پیش از فعال‌سازی تاریخچه تفصیلی ثبت شده است؛ صرفاً سوابق واقعی ثبت‌شده روی خود پارت نمایش داده می‌شود و رویدادهای بعدی به‌صورت کامل ثبت خواهند شد.",
                                    color = colors.textPrimary,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                        Spacer(modifier = Modifier.height(8.dp))

                        // لیست خط زمانی رویدادهای پارت
                        if (events.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("part_history_empty_state"),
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
                                        text = "رویدادی در بازه یا فیلتر انتخاب‌شده یافت نشد.",
                                        color = colors.textSecondary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("part_history_timeline_list"),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 12.dp)
                            ) {
                                val hasActiveFilter = selectedPreset != HistoryDatePreset.ALL ||
                                    selectedCategory != InventoryHistoryFilterCategory.ALL
                                itemsIndexed(
                                    items = events,
                                    key = { index, ev -> "${ev.id}_${ev.timestamp}_$index" }
                                ) { idx, event ->
                                    val stepNumber = if (hasActiveFilter) null else (events.size - idx)
                                    InventoryHistoryEventCard(
                                        event = event,
                                        stepNumber = stepNumber,
                                        showItemIdentity = false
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

/**
 * نوار فیلتر بازه تاریخ شمسی با پیش‌تنظیم‌های سریع + انتخابگر بازه دلخواه «از تاریخ / تا تاریخ».
 */
@Composable
internal fun ShamsiDateRangeFilterBar(
    selectedPreset: HistoryDatePreset,
    fromJalali: PersianFormatters.JalaliDate,
    toJalali: PersianFormatters.JalaliDate,
    onPresetSelected: (HistoryDatePreset) -> Unit,
    onFromJalaliChange: (PersianFormatters.JalaliDate) -> Unit,
    onToJalaliChange: (PersianFormatters.JalaliDate) -> Unit
) {
    val colors = LocalAppColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(HistoryDatePreset.entries) { preset ->
                val isSelected = selectedPreset == preset
                FilterChip(
                    selected = isSelected,
                    onClick = { onPresetSelected(preset) },
                    label = {
                        Text(
                            text = preset.labelFa,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    leadingIcon = if (preset == HistoryDatePreset.CUSTOM) {
                        {
                            Icon(
                                imageVector = Icons.Default.DateRange,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    } else null,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = GoldPrimary.copy(alpha = 0.22f),
                        selectedLabelColor = GoldPrimary,
                        selectedLeadingIconColor = GoldPrimary,
                        containerColor = colors.cardElevated,
                        labelColor = colors.textSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = colors.cardBorder,
                        selectedBorderColor = GoldPrimary.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier.testTag("history_date_preset_${preset.name.lowercase()}")
                )
            }
        }

        if (selectedPreset == HistoryDatePreset.CUSTOM) {
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
                border = BorderStroke(0.8.dp, GoldPrimary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ShamsiDateRowPicker(
                        label = "از تاریخ:",
                        date = fromJalali,
                        tagPrefix = "history_from_date",
                        onDateChange = onFromJalaliChange
                    )
                    ShamsiDateRowPicker(
                        label = "تا تاریخ:",
                        date = toJalali,
                        tagPrefix = "history_to_date",
                        onDateChange = onToJalaliChange
                    )
                }
            }
        }
    }
}

@Composable
private fun ShamsiDateRowPicker(
    label: String,
    date: PersianFormatters.JalaliDate,
    tagPrefix: String,
    onDateChange: (PersianFormatters.JalaliDate) -> Unit
) {
    val colors = LocalAppColors.current
    val todayYear = remember { PersianFormatters.getShamsiDateDaysAgo(0).year }
    val years = remember(todayYear) { ((todayYear - 5)..(todayYear + 1)).toList() }
    val monthNames = remember {
        listOf(
            "فروردین" to 1, "اردیبهشت" to 2, "خرداد" to 3,
            "تیر" to 4, "مرداد" to 5, "شهریور" to 6,
            "مهر" to 7, "آبان" to 8, "آذر" to 9,
            "دی" to 10, "بهمن" to 11, "اسفند" to 12
        )
    }
    val maxDay = PersianFormatters.getJalaliMonthDays(date.year, date.month)
    val safeDay = date.day.coerceIn(1, maxDay)
    val days = remember(maxDay) { (1..maxDay).toList() }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(52.dp)
        )
        CompactDropdownSelector(
            text = PersianFormatters.toPersianDigits(safeDay.toString()),
            options = days.map { PersianFormatters.toPersianDigits(it.toString()) to it },
            tag = "${tagPrefix}_day",
            modifier = Modifier.weight(0.75f),
            onSelected = { newDay -> onDateChange(date.copy(day = newDay)) }
        )
        CompactDropdownSelector(
            text = monthNames.firstOrNull { it.second == date.month }?.first ?: "فروردین",
            options = monthNames,
            tag = "${tagPrefix}_month",
            modifier = Modifier.weight(1.2f),
            onSelected = { newMonth ->
                val newMax = PersianFormatters.getJalaliMonthDays(date.year, newMonth)
                onDateChange(date.copy(month = newMonth, day = safeDay.coerceAtMost(newMax)))
            }
        )
        CompactDropdownSelector(
            text = PersianFormatters.toPersianDigits(date.year.toString()),
            options = years.map { PersianFormatters.toPersianDigits(it.toString()) to it },
            tag = "${tagPrefix}_year",
            modifier = Modifier.weight(0.95f),
            onSelected = { newYear ->
                val newMax = PersianFormatters.getJalaliMonthDays(newYear, date.month)
                onDateChange(date.copy(year = newYear, day = safeDay.coerceAtMost(newMax)))
            }
        )
    }
}

@Composable
private fun <T> CompactDropdownSelector(
    text: String,
    options: List<Pair<String, T>>,
    tag: String,
    modifier: Modifier = Modifier,
    onSelected: (T) -> Unit
) {
    val colors = LocalAppColors.current
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = colors.cardBackground,
            border = BorderStroke(0.8.dp, colors.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = true }
                .testTag(tag)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = text,
                    color = colors.textPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colors.cardElevated
        ) {
            options.forEach { (label, value) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            color = colors.textPrimary,
                            fontSize = 12.sp
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelected(value)
                    }
                )
            }
        }
    }
}

@Composable
internal fun HistoryCategoryChipsRow(
    selectedCategory: InventoryHistoryFilterCategory,
    onCategorySelected: (InventoryHistoryFilterCategory) -> Unit
) {
    val colors = LocalAppColors.current
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(InventoryHistoryFilterCategory.entries) { cat ->
            val isSelected = selectedCategory == cat
            FilterChip(
                selected = isSelected,
                onClick = { onCategorySelected(cat) },
                label = {
                    Text(
                        text = cat.labelFa,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CyanAccent.copy(alpha = 0.20f),
                    selectedLabelColor = CyanAccent,
                    containerColor = colors.cardElevated,
                    labelColor = colors.textSecondary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = colors.cardBorder,
                    selectedBorderColor = CyanAccent.copy(alpha = 0.65f)
                ),
                modifier = Modifier.testTag("history_category_${cat.name.lowercase()}")
            )
        }
    }
}

/**
 * کارت خوانای هر رویداد تاریخچه با پوشش دقیق طلا، پارت‌های چندعددی، سکه/پارسیان/شمش سریالی،
 * طلای آبشده (عیار و انگ)، فاکتورها و نام فروشنده (در نسخه چندفروشنده‌ای آینده).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InventoryHistoryEventCard(
    event: InventoryPartEventEntity,
    stepNumber: Int? = null,
    showItemIdentity: Boolean = false
) {
    val colors = LocalAppColors.current
    val style = remember(event.eventType) { resolveEventVisualStyle(event.eventType) }
    val eventTitle = remember(event.eventType) { InventoryHistoryUtil.getEventTitleFa(event.eventType) }
    val dateTimeText = remember(event.timestamp) {
        if (event.timestamp > 0L) PersianFormatters.formatPersianDateTime(event.timestamp, includeTime = true) else "—"
    }
    var expandSerials by remember(event.id, event.timestamp) { mutableStateOf(false) }
    val serialList = remember(event.affectedSerials) { GoldBarcodeUtil.parseSerialList(event.affectedSerials) }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
        border = BorderStroke(
            width = 0.9.dp,
            color = if (event.eventType == InventoryPartEventEntity.EVENT_DELETED) {
                RubyRed.copy(alpha = 0.55f)
            } else {
                style.accent.copy(alpha = 0.35f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_event_card_${event.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // ردیف عنوان رویداد + تاریخ شمسی
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(style.accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = style.icon,
                            contentDescription = eventTitle,
                            tint = style.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = if (stepNumber != null) {
                            "${PersianFormatters.toPersianDigits(stepNumber.toString())}. $eventTitle"
                        } else {
                            eventTitle
                        },
                        color = style.accent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = dateTimeText,
                    color = colors.textSecondary,
                    fontSize = 10.5.sp,
                    maxLines = 1
                )
            }

            // نمایش هویت پارت و بارکد در نمای تاریخچه کل انبار (شامل پارت‌های حذف‌شده)
            if (showItemIdentity && (event.itemTitle.isNotBlank() || event.barcode.isNotBlank())) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = event.itemTitle.ifBlank { "پارت انبار" },
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (event.barcode.isNotBlank()) {
                        HistoryMiniBadge(
                            text = event.barcode,
                            accent = GoldPrimary
                        )
                    }
                    if (event.eventType == InventoryPartEventEntity.EVENT_DELETED) {
                        HistoryMiniBadge(
                            text = "حذف‌شده",
                            accent = RubyRed
                        )
                    }
                }
            }

            // نشانگرهای عددی، موقعیت، فاکتور، عیار و انگ
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // موقعیت مبدا ← مقصد
                val fromLoc = event.fromLocation.trim()
                val toLoc = event.toLocation.trim()
                if (fromLoc.isNotBlank() && toLoc.isNotBlank() && fromLoc != toLoc) {
                    HistoryMiniBadge(
                        text = "$fromLoc ← $toLoc",
                        accent = CyanAccent
                    )
                } else if (toLoc.isNotBlank() && (event.eventType == InventoryPartEventEntity.EVENT_CREATED ||
                            event.eventType == InventoryPartEventEntity.EVENT_RETURNED ||
                            event.eventType == InventoryPartEventEntity.EVENT_MELT_COMPLETED)
                ) {
                    HistoryMiniBadge(
                        text = "موقعیت: $toLoc",
                        accent = CyanAccent
                    )
                }

                // وزن (تغییر یا مقدار نهایی)
                val hasWBefore = event.weightBefore > 0.0005
                val hasWAfter = event.weightAfter > 0.0005
                if (hasWBefore && hasWAfter && abs(event.weightBefore - event.weightAfter) >= 0.0005) {
                    HistoryMiniBadge(
                        text = "وزن: ${PersianFormatters.formatWeight(event.weightBefore, true)} ← ${PersianFormatters.formatWeight(event.weightAfter, true)} گرم",
                        accent = GoldPrimary
                    )
                } else if (hasWAfter) {
                    HistoryMiniBadge(
                        text = "وزن: ${PersianFormatters.formatWeight(event.weightAfter, true)} گرم",
                        accent = GoldPrimary
                    )
                } else if (hasWBefore && event.eventType in setOf(
                        InventoryPartEventEntity.EVENT_SOLD,
                        InventoryPartEventEntity.EVENT_DELETED
                    )
                ) {
                    HistoryMiniBadge(
                        text = "وزن: ${PersianFormatters.formatWeight(event.weightBefore, true)} گرم",
                        accent = GoldPrimary
                    )
                }

                // تعداد (برای پارت‌های چندعددی / سکه / پارسیان / شمش)
                if (event.quantityBefore > 0 && event.quantityAfter >= 0 && event.quantityBefore != event.quantityAfter) {
                    HistoryMiniBadge(
                        text = "تعداد: ${PersianFormatters.toPersianDigits(event.quantityBefore.toString())} ← ${PersianFormatters.toPersianDigits(event.quantityAfter.toString())} عدد",
                        accent = EmeraldPrimary
                    )
                } else if (event.quantityAfter > 1) {
                    HistoryMiniBadge(
                        text = "تعداد: ${PersianFormatters.toPersianDigits(event.quantityAfter.toString())} عدد",
                        accent = EmeraldPrimary
                    )
                }

                // شماره فاکتور
                if (event.invoiceNumber.isNotBlank()) {
                    HistoryMiniBadge(
                        text = "فاکتور ${PersianFormatters.toPersianDigits(event.invoiceNumber)}",
                        accent = GoldPrimary,
                        icon = Icons.Default.ReceiptLong
                    )
                }

                // عیار و انگ (به‌ویژه برای طلای آبشده و شمش)
                if (event.carat > 0 && (InventoryHistoryUtil.isAbshodehOrBullionGoldType(event.goldType) ||
                            event.eventType == InventoryPartEventEntity.EVENT_MELT_COMPLETED ||
                            event.eventType == InventoryPartEventEntity.EVENT_MELT_SENT ||
                            event.assayNumber.isNotBlank())
                ) {
                    HistoryMiniBadge(
                        text = "عیار ${PersianFormatters.toPersianDigits(event.carat.toString())}",
                        accent = BadgePurpleText
                    )
                }
                if (event.assayNumber.isNotBlank()) {
                    HistoryMiniBadge(
                        text = "انگ: ${event.assayNumber}",
                        accent = BadgePurpleText
                    )
                }

                // نام فروشنده / کاربر (برای نسخه چندفروشنده‌ای آینده)
                if (event.actorName.isNotBlank()) {
                    HistoryMiniBadge(
                        text = "فروشنده: ${event.actorName}",
                        accent = CyanAccent,
                        icon = Icons.Default.Person
                    )
                }
            }

            // بارکدهای سریالی درگیر (سکه، پارسیان، شمش پلمپ‌شده)
            if (serialList.isNotEmpty()) {
                val preview = if (expandSerials) {
                    serialList.joinToString("، ")
                } else {
                    InventoryHistoryUtil.formatSerialsPreview(event.affectedSerials, maxVisible = 4)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.cardBackground.copy(alpha = 0.7f))
                        .then(
                            if (serialList.size > 4) {
                                Modifier.clickable { expandSerials = !expandSerials }
                            } else Modifier
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "سریال‌ها (${PersianFormatters.toPersianDigits(serialList.size.toString())}): $preview",
                        color = colors.textSecondary,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (serialList.size > 4) {
                        Text(
                            text = if (expandSerials) "بستن" else "همه",
                            color = GoldPrimary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // شرح تغییرات و توضیحات
            if (event.changeSummary.isNotBlank()) {
                Text(
                    text = event.changeSummary,
                    color = colors.textPrimary,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
private fun HistoryMiniBadge(
    text: String,
    accent: Color,
    icon: ImageVector? = null
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(accent.copy(alpha = 0.13f))
            .border(0.6.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(7.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(12.dp)
            )
        }
        Text(
            text = text,
            color = accent,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
