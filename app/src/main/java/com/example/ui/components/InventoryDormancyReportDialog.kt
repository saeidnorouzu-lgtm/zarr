package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.example.data.util.DocumentExportProgressBanner
import com.example.data.util.DormancyBaseSnapshot
import com.example.data.util.DormancyPreset
import com.example.data.util.DormancySortOption
import com.example.data.util.DormantPartRecord
import com.example.data.util.InventoryDormancyExportUtil
import com.example.data.util.InventoryDormancyReport
import com.example.data.util.InventoryDormancyUtil
import com.example.data.util.ShareUtil
import com.example.data.util.rememberDocumentExportController
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

private val AmberWarn = Color(0xFFF59E0B)

/**
 * دیالوگ جامع گزارش کالاهای راکد و سرمایه راکد زرنگار (INV-03C).
 *
 * - بازه‌های قطعی: ۳۰، ۶۰، ۹۰ (پیش‌فرض)، ۱۸۰ و ۳۶۵ روز.
 * - مستقل از فیلتر تاریخ گزارش فروش روزانه.
 * - بارگذاری تنبل اسنپ‌شات دیتابیس (جداسازی اسکن رویدادها از تیک لحظه‌ای قیمت بازار).
 * - محافظ نسل (Generation Guard) در تغییر سریع فیلترها.
 */
@Composable
fun InventoryDormancyReportDialog(
    viewModel: GoldCalculatorViewModel,
    onDismiss: () -> Unit,
    onOpenPartHistory: (GoldItemEntity) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var selectedPreset by remember { mutableStateOf(DormancyPreset.DEFAULT) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedLocation by remember { mutableStateOf<String?>(null) }
    var selectedGoldType by remember { mutableStateOf<String?>(null) }
    var selectedSort by remember { mutableStateOf(DormancySortOption.DORMANCY_DESC) }
    var expandedItemId by remember { mutableStateOf<Long?>(null) }

    var baseSnapshot by remember { mutableStateOf<DormancyBaseSnapshot?>(null) }
    var isLoadingSnapshot by remember { mutableStateOf(true) }
    var report by remember { mutableStateOf<InventoryDormancyReport?>(null) }
    var isComputing by remember { mutableStateOf(false) }

    val generationCounter = remember { AtomicLong(0L) }
    val exportController = rememberDocumentExportController()

    // ۱. بارگذاری تنبل اسنپ‌شات موجودی و آخرین رویدادهای رکود (فقط یک‌بار هنگام باز شدن دیالوگ)
    LaunchedEffect(Unit) {
        isLoadingSnapshot = true
        baseSnapshot = viewModel.loadDormancyBaseSnapshot()
        isLoadingSnapshot = false
    }

    // ۲. محاسبه مجدد گزارش روی رشته پس‌زمینه با تغییر بازه یا نرخ بازار (بدون اسکن مجدد رویدادها)
    LaunchedEffect(baseSnapshot, selectedPreset, uiState.marketItems) {
        val snap = baseSnapshot ?: return@LaunchedEffect
        val gen = generationCounter.incrementAndGet()
        isComputing = true
        val computed = withContext(Dispatchers.Default) {
            InventoryDormancyUtil.buildDormancyReport(
                snapshot = snap,
                marketItems = uiState.marketItems,
                preset = selectedPreset
            )
        }
        if (generationCounter.get() == gen) {
            report = computed
            isComputing = false
        }
    }

    val availableLocations = remember(report) {
        report?.dormantItems
            ?.mapNotNull { it.item.location.trim().takeIf(String::isNotEmpty) }
            ?.distinct()
            ?.sorted()
            ?: emptyList()
    }
    val availableGoldTypes = remember(report) {
        report?.dormantItems
            ?.mapNotNull { it.item.goldType.trim().takeIf(String::isNotEmpty) }
            ?.distinct()
            ?.sorted()
            ?: emptyList()
    }

    val displayItems = remember(report, searchQuery, selectedLocation, selectedGoldType, selectedSort) {
        val raw = report?.dormantItems ?: return@remember emptyList()
        InventoryDormancyUtil.filterAndSortItems(
            items = raw,
            searchQuery = searchQuery,
            locationFilter = selectedLocation,
            goldTypeFilter = selectedGoldType,
            sortOption = selectedSort
        )
    }

    val latestReportState = rememberUpdatedState(report)
    val latestDisplayItemsState = rememberUpdatedState(displayItems)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.96f)
                    .fillMaxHeight(0.92f),
                shape = RoundedCornerShape(18.dp),
                color = if (colors.isDark && colors.isGlass) colors.sheetBackground else colors.cardBackground,
                border = BorderStroke(1.2.dp, AmberWarn.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                ) {
                    // سربرگ
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.HourglassBottom,
                                contentDescription = null,
                                tint = AmberWarn,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = "گزارش کالاهای راکد و سرمایه راکد",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "مستقل از فیلتر تاریخ فروش روزانه",
                                    fontSize = 10.5.sp,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("dormancy_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "بستن گزارش رکود",
                                tint = colors.textSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // چیپ‌های بازه قطعی رکود (فقط ۵ گزینه ثابت)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DormancyPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = selectedPreset == preset,
                                onClick = { selectedPreset = preset },
                                label = {
                                    Text(
                                        text = preset.labelFa,
                                        fontSize = 12.sp,
                                        fontWeight = if (selectedPreset == preset) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AmberWarn.copy(alpha = 0.22f),
                                    selectedLabelColor = AmberWarn
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("dormancy_preset_${preset.days}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (isLoadingSnapshot || (report == null && isComputing)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = AmberWarn)
                                Text(
                                    text = "در حال تحلیل رکود پارت‌های قابل فروش...",
                                    fontSize = 12.sp,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    } else {
                        val currentReport = report
                        if (currentReport != null) {
                            DormancySummaryCard(report = currentReport)
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        // دکمه‌های خروجی PDF و CSV سازگار با Excel
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val canExport = currentReport != null && !isComputing && !exportController.isExporting
                            val dateReadable = PersianFormatters.getTodayShamsiDateReadable()
                            Button(
                                onClick = {
                                    val snapReport = latestReportState.value ?: return@Button
                                    val snapItems = latestDisplayItemsState.value
                                    exportController.launchFileExport(
                                        key = "dormancy_pdf",
                                        label = "در حال ساخت PDF گزارش رکود...",
                                        useIoDispatcher = true,
                                        snapshotValidator = { latestReportState.value === snapReport },
                                        producer = { isCancelled ->
                                            InventoryDormancyExportUtil.exportToPdfAsync(
                                                context = context,
                                                report = snapReport,
                                                items = snapItems,
                                                reportDateText = dateReadable,
                                                isCancelled = isCancelled
                                            )
                                        },
                                        onReady = { file ->
                                            ShareUtil.shareFile(
                                                context = context,
                                                file = file,
                                                mimeType = "application/pdf",
                                                title = "خروجی PDF گزارش کالاهای راکد"
                                            )
                                        },
                                        onError = { viewModel.emitToast("خطا در تولید PDF گزارش رکود.") }
                                    )
                                },
                                enabled = canExport,
                                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dormancy_export_pdf_button")
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("خروجی PDF", color = Color.Black, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    val snapReport = latestReportState.value ?: return@OutlinedButton
                                    val snapItems = latestDisplayItemsState.value
                                    exportController.launchFileExport(
                                        key = "dormancy_csv",
                                        label = "در حال ساخت فایل CSV سازگار با Excel...",
                                        useIoDispatcher = true,
                                        snapshotValidator = { latestReportState.value === snapReport },
                                        producer = { isCancelled ->
                                            InventoryDormancyExportUtil.exportToExcelCsvAsync(
                                                context = context,
                                                report = snapReport,
                                                items = snapItems,
                                                reportDateText = dateReadable,
                                                isCancelled = isCancelled
                                            )
                                        },
                                        onReady = { file ->
                                            ShareUtil.shareFile(
                                                context = context,
                                                file = file,
                                                mimeType = "text/csv",
                                                title = "خروجی CSV سازگار با Excel (گزارش رکود)"
                                            )
                                        },
                                        onError = { viewModel.emitToast("خطا در تولید CSV گزارش رکود.") }
                                    )
                                },
                                enabled = canExport,
                                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dormancy_export_csv_button")
                            ) {
                                Icon(Icons.Default.TableChart, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "CSV (سازگار با Excel)",
                                    color = GoldPrimary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (exportController.isExporting) {
                            Spacer(modifier = Modifier.height(6.dp))
                            DocumentExportProgressBanner(controller = exportController)
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // جستجو (پشتیبانی از ارقام فارسی و انگلیسی)
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text("جستجو در عنوان، بارکد یا سریال...", fontSize = 12.sp, color = colors.textMuted)
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null, tint = colors.textMuted)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AmberWarn,
                                unfocusedBorderColor = colors.cardBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dormancy_search_input")
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        // فیلتر موقعیت، نوع و مرتب‌سازی
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DormancySortOption.entries.forEach { option ->
                                FilterChip(
                                    selected = selectedSort == option,
                                    onClick = { selectedSort = option },
                                    label = { Text(option.labelFa, fontSize = 10.5.sp) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("dormancy_sort_${option.name.lowercase()}")
                                )
                            }
                            if (availableLocations.size > 1) {
                                availableLocations.forEach { loc ->
                                    val isSel = selectedLocation == loc
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { selectedLocation = if (isSel) null else loc },
                                        label = { Text("موقعیت: $loc", fontSize = 10.5.sp) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            if (availableGoldTypes.size > 1) {
                                availableGoldTypes.forEach { gt ->
                                    val isSel = selectedGoldType == gt
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { selectedGoldType = if (isSel) null else gt },
                                        label = { Text(gt, fontSize = 10.5.sp) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        if (displayItems.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (currentReport?.dormantItemCount == 0) {
                                        "هیچ کالای قابل فروشی حداقل ${selectedPreset.labelFa} راکد نبوده است."
                                    } else {
                                        "نتیجه‌ای با فیلتر یا جستجوی فعلی پیدا نشد."
                                    },
                                    fontSize = 12.5.sp,
                                    color = colors.textSecondary
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .testTag("dormancy_items_list"),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 12.dp)
                            ) {
                                items(
                                    items = displayItems,
                                    key = { it.item.id }
                                ) { rec ->
                                    DormantPartCard(
                                        record = rec,
                                        expanded = expandedItemId == rec.item.id,
                                        onToggleExpand = {
                                            expandedItemId = if (expandedItemId == rec.item.id) null else rec.item.id
                                        },
                                        onOpenHistory = { onOpenPartHistory(rec.item) }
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

@Composable
private fun DormancySummaryCard(report: InventoryDormancyReport) {
    val colors = LocalAppColors.current
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = AmberWarn.copy(alpha = 0.08f)),
        border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dormancy_summary_card")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "پارت‌های راکد (≥ ${report.preset.labelFa})",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = AmberWarn
                )
                Text(
                    text = "${PersianFormatters.toPersianDigits(report.dormantItemCount.toString())} از ${PersianFormatters.toPersianDigits(report.totalSellableItemCount.toString())} قابل فروش",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("بهای تمام‌شده راکد", fontSize = 10.sp, color = colors.textSecondary)
                    val costIncompleteTag = if (report.hasIncompleteDormantCostData && report.dormantCostBasisToman != null) " (اطلاعات ناقص)" else ""
                    Text(
                        text = report.dormantCostBasisToman?.let { "${PersianFormatters.formatCurrency(it)} تومان$costIncompleteTag" } ?: "نامشخص",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (report.hasIncompleteDormantCostData) AmberWarn else colors.textPrimary
                    )
                    Text(
                        text = if (report.dormantCostPercent != null) {
                            "سهم از قابل فروش: ${InventoryDormancyUtil.formatPercentFa(report.dormantCostPercent)}"
                        } else {
                            val reasons = buildList {
                                if (report.sellableMissingCostCount > 0) add("نامشخص: ${PersianFormatters.toPersianDigits(report.sellableMissingCostCount.toString())}")
                                if (report.sellablePartialCostCount > 0) add("ناقص: ${PersianFormatters.toPersianDigits(report.sellablePartialCostCount.toString())}")
                                if (report.unknownAnchorCount > 0) add("مبنا نامشخص: ${PersianFormatters.toPersianDigits(report.unknownAnchorCount.toString())}")
                            }
                            if (reasons.isNotEmpty()) "درصد نامشخص (${reasons.joinToString("، ")})" else "درصد نامشخص"
                        },
                        fontSize = 9.5.sp,
                        color = colors.textMuted
                    )
                }

                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text("ارزش روز بازار راکد", fontSize = 10.sp, color = colors.textSecondary)
                    val marketIncompleteTag = if (report.dormantMissingMarketCount > 0 && report.dormantMarketValueToman != null) " (اطلاعات ناقص)" else ""
                    Text(
                        text = report.dormantMarketValueToman?.let { "${PersianFormatters.formatCurrency(it)} تومان$marketIncompleteTag" } ?: "نامشخص",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (report.dormantMissingMarketCount > 0) AmberWarn else EmeraldGlow
                    )
                    Text(
                        text = if (report.dormantMarketPercent != null) {
                            "سهم از قابل فروش: ${InventoryDormancyUtil.formatPercentFa(report.dormantMarketPercent)}"
                        } else {
                            val reasons = buildList {
                                if (report.sellableMissingMarketCount > 0) add("نقص نرخ: ${PersianFormatters.toPersianDigits(report.sellableMissingMarketCount.toString())}")
                                if (report.unknownAnchorCount > 0) add("مبنا نامشخص: ${PersianFormatters.toPersianDigits(report.unknownAnchorCount.toString())}")
                            }
                            if (reasons.isNotEmpty()) "درصد نامشخص (${reasons.joinToString("، ")})" else "درصد نامشخص"
                        },
                        fontSize = 9.5.sp,
                        color = colors.textMuted
                    )
                }
            }

            if (report.dormantMissingCostCount > 0 || report.dormantPartialCostCount > 0 ||
                report.dormantMissingMarketCount > 0 || report.unknownAnchorCount > 0 ||
                report.sellablePartialCostCount > 0 || report.usesStaleMarketPrice
            ) {
                HorizontalDivider(color = AmberWarn.copy(alpha = 0.25f))
                val warnings = buildList {
                    if (report.dormantMissingCostCount > 0) {
                        add("${PersianFormatters.toPersianDigits(report.dormantMissingCostCount.toString())} قلم راکد با بهای نامشخص")
                    }
                    if (report.sellablePartialCostCount > 0) {
                        add("${PersianFormatters.toPersianDigits(report.sellablePartialCostCount.toString())} قلم با بهای تمام‌شده ناقص")
                    }
                    if (report.dormantMissingMarketCount > 0) {
                        add("${PersianFormatters.toPersianDigits(report.dormantMissingMarketCount.toString())} قلم بدون نرخ معتبر بازار")
                    }
                    if (report.unknownAnchorCount > 0) {
                        add("${PersianFormatters.toPersianDigits(report.unknownAnchorCount.toString())} قلم با تاریخچه مبنا نامشخص")
                    }
                    if (report.usesStaleMarketPrice) {
                        add("شامل نرخ قدیمی/کش‌شده بازار")
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(14.dp))
                    Text(
                        text = warnings.joinToString(" • "),
                        fontSize = 9.5.sp,
                        color = AmberWarn,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun DormantPartCard(
    record: DormantPartRecord,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val colors = LocalAppColors.current
    val item = record.item
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand)
            .testTag("dormant_item_card_${item.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.barcode} • ${item.location}",
                        fontSize = 10.5.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(AmberWarn.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = record.dormancyDays?.let { "${PersianFormatters.toPersianDigits(it.toString())} روز" } ?: "نامشخص",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = AmberWarn
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "بستن جزئیات" else "نمایش جزئیات",
                        tint = colors.textMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val itemCostTag = if (item.costBasisStatus == com.example.data.db.GoldItemEntity.COST_BASIS_PARTIAL) " (اطلاعات ناقص)" else ""
                Text(
                    text = "بها: ${record.costBasisToman?.let { "${PersianFormatters.formatCurrency(it)} ت$itemCostTag" } ?: "نامشخص"}",
                    fontSize = 11.sp,
                    color = if (item.costBasisStatus == com.example.data.db.GoldItemEntity.COST_BASIS_PARTIAL) AmberWarn else colors.textPrimary
                )
                Text(
                    text = "بازار: ${record.marketValueToman?.let { "${PersianFormatters.formatCurrency(it)} ت" } ?: "نامشخص"}",
                    fontSize = 11.sp,
                    color = EmeraldGlow,
                    fontWeight = FontWeight.SemiBold
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    HorizontalDivider(color = colors.cardBorder)
                    DetailLine("دسته / عیار:", "${item.goldType}${if (item.carat > 0) " • عیار ${PersianFormatters.toPersianDigits(item.carat.toString())}" else ""}")
                    DetailLine("تعداد موجود:", "${PersianFormatters.toPersianDigits(record.unitCount.toString())} عدد")
                    if (!record.isStandardBankCoin) {
                        DetailLine("وزن خالص:", "${PersianFormatters.formatWeight(record.effectiveNetWeight)} گرم")
                    }
                    DetailLine("تاریخ مبنا:", "${record.anchorDateShamsi} (${record.anchorType.labelFa})")
                    val costStatusFa = when (item.costBasisStatus) {
                        com.example.data.db.GoldItemEntity.COST_BASIS_COMPLETE -> "کامل"
                        com.example.data.db.GoldItemEntity.COST_BASIS_PARTIAL -> "اطلاعات ناقص"
                        else -> "نامشخص"
                    }
                    DetailLine("وضعیت بهای تمام‌شده:", costStatusFa)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = onOpenHistory,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("dormant_open_history_${item.id}")
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("مشاهده تاریخچه پارت", fontSize = 11.5.sp, color = GoldPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 10.5.sp, color = colors.textSecondary)
        Text(value, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
    }
}
