package com.example.ui.screens

import android.app.Activity
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AlarmOff
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import com.example.ui.components.ExternalBarcodeDialogWindowHook
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.data.db.ChequeEntity
import com.example.data.util.ShareUtil
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.LocalAppColors
import com.example.ui.viewmodel.GoldCalculatorViewModel

private val GoldPrimary = Color(0xFFD4AF37)
private val EmeraldGlow = Color(0xFF10B981)
private val CrimsonRed = Color(0xFFEF4444)
private val AmberWarn = Color(0xFFF59E0B)
private val ModernBlue = Color(0xFF3B82F6)

private val POPULAR_BANKS = listOf(
    "بانک ملی",
    "بانک ملت",
    "بانک صادرات",
    "بانک تجارت",
    "بانک سپه",
    "بانک پاسارگاد",
    "بانک سامان",
    "بانک پارسیان",
    "بانک رسالت",
    "بانک آینده",
    "بانک شهر",
    "بانک کشاورزی",
    "بانک رفاه"
)

@Composable
fun ChequeManagementBottomSheet(
    viewModel: GoldCalculatorViewModel,
    systemBottomInset: Dp = 0.dp,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val density = LocalDensity.current

    val allCheques by viewModel.chequesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allCustomers by viewModel.customersFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var selectedTypeFilter by remember { mutableStateOf("همه") } // همه, دریافتی, پرداختی
    var selectedStatusFilter by remember { mutableStateOf("همه") } // همه, در جریان, پاس شده, برگشتی, خرج شده
    var searchQuery by remember { mutableStateOf("") }

    var showAddEditDialog by remember { mutableStateOf(false) }
    var chequeToEdit by remember { mutableStateOf<ChequeEntity?>(null) }
    var chequeToDelete by remember { mutableStateOf<ChequeEntity?>(null) }

    // محاسبه اندازه نوار ناوبری پایین صفحه
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val realNavBarBottomDp = remember(density) {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
        val windowInsets = activity?.window?.decorView?.let { ViewCompat.getRootWindowInsets(it) }
        val bottomPx = windowInsets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
        if (bottomPx > 0) {
            with(density) { bottomPx.toDp() }
        } else {
            0.dp
        }
    }
    val effectiveNavBarInset = maxOf(systemBottomInset, navBottom, realNavBarBottomDp).let { if (it > 0.dp) it else 48.dp }

    // فیلتر و محاسبه تک‌گذری آمار چک‌ها روی Dispatchers.Default بدون مسدود کردن Main Thread
    var filteredCheques by remember { mutableStateOf<List<ChequeEntity>>(emptyList()) }
    var totalReceivableInProgress by remember { mutableStateOf(0L) }
    var totalPayableInProgress by remember { mutableStateOf(0L) }
    var todayDueCheques by remember { mutableStateOf<List<ChequeEntity>>(emptyList()) }
    var upcomingDueCheques by remember { mutableStateOf<List<ChequeEntity>>(emptyList()) }

    LaunchedEffect(allCheques, selectedTypeFilter, selectedStatusFilter, searchQuery) {
        val q = searchQuery.trim()
        val typeFilter = selectedTypeFilter
        val statusFilter = selectedStatusFilter
        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val filtered = ArrayList<ChequeEntity>(allCheques.size)
            var recInProg = 0L
            var payInProg = 0L
            val todayDue = ArrayList<ChequeEntity>()
            val upcomingDue = ArrayList<ChequeEntity>()

            for (cheque in allCheques) {
                if (cheque.status == ChequeEntity.STATUS_IN_PROGRESS) {
                    if (cheque.type == ChequeEntity.TYPE_RECEIVABLE) {
                        recInProg += cheque.amount
                    } else if (cheque.type == ChequeEntity.TYPE_PAYABLE) {
                        payInProg += cheque.amount
                    }
                    val daysRemaining = PersianFormatters.calculateDaysRemainingToShamsiDate(cheque.dueDateShamsi)
                    if (daysRemaining == 0) {
                        todayDue.add(cheque)
                    } else if (daysRemaining in 1..3) {
                        upcomingDue.add(cheque)
                    }
                }

                val matchesType = when (typeFilter) {
                    ChequeEntity.TYPE_RECEIVABLE -> cheque.type == ChequeEntity.TYPE_RECEIVABLE
                    ChequeEntity.TYPE_PAYABLE -> cheque.type == ChequeEntity.TYPE_PAYABLE
                    else -> true
                }
                if (!matchesType) continue
                if (statusFilter != "همه" && cheque.status != statusFilter) continue
                val matchesQuery = if (q.isBlank()) true else {
                    cheque.accountHolder.contains(q, ignoreCase = true) ||
                        cheque.chequeNumber.contains(q, ignoreCase = true) ||
                        cheque.bankName.contains(q, ignoreCase = true) ||
                        cheque.description.contains(q, ignoreCase = true)
                }
                if (matchesQuery) {
                    filtered.add(cheque)
                }
            }
            Triple(
                filtered,
                recInProg to payInProg,
                todayDue to upcomingDue
            )
        }
        filteredCheques = result.first
        totalReceivableInProgress = result.second.first
        totalPayableInProgress = result.second.second
        todayDueCheques = result.third.first
        upcomingDueCheques = result.third.second
    }

    DisposableEffect(viewModel) {
        viewModel.onSensitiveContextVisibilityChanged(true)
        onDispose {
            viewModel.onSensitiveContextVisibilityChanged(false)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        ExternalBarcodeDialogWindowHook(enabled = true)
        BackHandler {
            onDismiss()
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.75f))
                    .statusBarsPadding()
                    .padding(
                        start = 8.dp,
                        end = 8.dp,
                        top = 10.dp,
                        bottom = maxOf(effectiveNavBarInset + 36.dp, 76.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (colors.isDark) Color(0xFF0C1722) else Color(0xFFFAF8F4)
                    ),
                    border = BorderStroke(1.2.dp, GoldPrimary.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding()
                    ) {
                        // سربرگ اختصاصی مدیریت چک
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(GoldPrimary.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FactCheck,
                                        contentDescription = null,
                                        tint = GoldPrimary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Text(
                                    text = "مدیریت چک‌ها",
                                    color = colors.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(colors.cardElevated)
                                        .border(1.dp, colors.cardBorder, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "${PersianFormatters.toPersianDigits(allCheques.size.toString())} فقره",
                                        color = GoldPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = {
                                        chequeToEdit = null
                                        showAddEditDialog = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("cheque_add_new_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.Black, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("چک جدید", color = Color.Black, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }

                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(if (colors.isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0))
                                        .border(1.dp, if (colors.isDark) Color(0xFF334155) else Color(0xFFCBD5E1), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "بستن",
                                        tint = if (colors.isDark) Color.White else Color(0xFF0F172A),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        // کارت خلاصه وضعیت و هشدار سررسید
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                        ) {
                            // کارت آمار مبالغ در جریان
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // دریافتی در جریان
                                Card(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
                                    border = BorderStroke(1.dp, EmeraldGlow.copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(EmeraldGlow.copy(alpha = 0.15f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.ArrowDownward, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(16.dp))
                                        }
                                        Column {
                                            Text("دریافتی در جریان", fontSize = 10.sp, color = colors.textSecondary)
                                            Text(
                                                text = "${PersianFormatters.formatCurrency(totalReceivableInProgress)} ت",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = EmeraldGlow
                                            )
                                        }
                                    }
                                }

                                // پرداختی در جریان
                                Card(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
                                    border = BorderStroke(1.dp, CrimsonRed.copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(CrimsonRed.copy(alpha = 0.15f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.ArrowUpward, contentDescription = null, tint = CrimsonRed, modifier = Modifier.size(16.dp))
                                        }
                                        Column {
                                            Text("پرداختی به بنکدار", fontSize = 10.sp, color = colors.textSecondary)
                                            Text(
                                                text = "${PersianFormatters.formatCurrency(totalPayableInProgress)} ت",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = CrimsonRed
                                            )
                                        }
                                    }
                                }
                            }

                            // نوار هشدار سررسید امروز یا روزهای آتی
                            if (todayDueCheques.isNotEmpty() || upcomingDueCheques.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (todayDueCheques.isNotEmpty()) CrimsonRed.copy(alpha = 0.15f) else AmberWarn.copy(alpha = 0.15f)
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (todayDueCheques.isNotEmpty()) CrimsonRed.copy(alpha = 0.6f) else AmberWarn.copy(alpha = 0.6f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.NotificationsActive,
                                            contentDescription = null,
                                            tint = if (todayDueCheques.isNotEmpty()) CrimsonRed else AmberWarn,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = when {
                                                todayDueCheques.isNotEmpty() && upcomingDueCheques.isNotEmpty() ->
                                                    "⚠️ ${PersianFormatters.toPersianDigits(todayDueCheques.size.toString())} چک موعد امروز و ${PersianFormatters.toPersianDigits(upcomingDueCheques.size.toString())} چک نزدیک سررسید است!"
                                                todayDueCheques.isNotEmpty() ->
                                                    "⚠️ موعد سررسید ${PersianFormatters.toPersianDigits(todayDueCheques.size.toString())} فقره چک امروز است!"
                                                else ->
                                                    "🔔 ${PersianFormatters.toPersianDigits(upcomingDueCheques.size.toString())} فقره چک تا ۳ روز آینده سررسید می‌شود."
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }

                        // تب انتخاب نوع چک (همه، دریافتی، پرداختی)
                        TabRow(
                            selectedTabIndex = when (selectedTypeFilter) {
                                ChequeEntity.TYPE_RECEIVABLE -> 1
                                ChequeEntity.TYPE_PAYABLE -> 2
                                else -> 0
                            },
                            containerColor = Color.Transparent,
                            contentColor = GoldPrimary,
                            indicator = { tabPositions ->
                                val activeIndex = when (selectedTypeFilter) {
                                    ChequeEntity.TYPE_RECEIVABLE -> 1
                                    ChequeEntity.TYPE_PAYABLE -> 2
                                    else -> 0
                                }
                                if (activeIndex < tabPositions.size) {
                                    TabRowDefaults.SecondaryIndicator(
                                        modifier = Modifier.tabIndicatorOffset(tabPositions[activeIndex]),
                                        color = GoldPrimary,
                                        height = 2.5.dp
                                    )
                                }
                            },
                            divider = { HorizontalDivider(color = colors.cardBorder) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 2.dp)
                        ) {
                            Tab(
                                selected = selectedTypeFilter == "همه",
                                onClick = { selectedTypeFilter = "همه" },
                                text = { Text("همه چک‌ها (${PersianFormatters.toPersianDigits(allCheques.size.toString())})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                            )
                            Tab(
                                selected = selectedTypeFilter == ChequeEntity.TYPE_RECEIVABLE,
                                onClick = { selectedTypeFilter = ChequeEntity.TYPE_RECEIVABLE },
                                text = {
                                    val rCount = allCheques.count { it.type == ChequeEntity.TYPE_RECEIVABLE }
                                    Text("دریافتی از مشتریان (${PersianFormatters.toPersianDigits(rCount.toString())})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            )
                            Tab(
                                selected = selectedTypeFilter == ChequeEntity.TYPE_PAYABLE,
                                onClick = { selectedTypeFilter = ChequeEntity.TYPE_PAYABLE },
                                text = {
                                    val pCount = allCheques.count { it.type == ChequeEntity.TYPE_PAYABLE }
                                    Text("پرداختی به بنکداران (${PersianFormatters.toPersianDigits(pCount.toString())})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            )
                        }

                        // کادر جستجو و چیپ‌های وضعیت چک
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("جستجو در صادرکننده، شماره صیادی، بانک...", fontSize = 11.sp, color = colors.textSecondary) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp)) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = GoldPrimary,
                                    unfocusedBorderColor = colors.cardBorder,
                                    focusedContainerColor = colors.cardElevated,
                                    unfocusedContainerColor = colors.cardElevated
                                )
                            )
                        }

                        // چیپ‌های فیلتر وضعیت چک
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                "همه",
                                ChequeEntity.STATUS_IN_PROGRESS,
                                ChequeEntity.STATUS_PASSED,
                                ChequeEntity.STATUS_BOUNCED,
                                ChequeEntity.STATUS_SPENT
                            ).forEach { status ->
                                val isSelected = selectedStatusFilter == status
                                val count = if (status == "همه") {
                                    allCheques.size
                                } else {
                                    allCheques.count { it.status == status }
                                }

                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedStatusFilter = status },
                                    label = {
                                        Text(
                                            text = "$status (${PersianFormatters.toPersianDigits(count.toString())})",
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GoldPrimary.copy(alpha = 0.2f),
                                        selectedLabelColor = GoldPrimary,
                                        containerColor = colors.cardElevated,
                                        labelColor = colors.textSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = if (isSelected) GoldPrimary else colors.cardBorder
                                    )
                                )
                            }
                        }

                        // لیست کارت‌های چک
                        if (filteredCheques.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FactCheck,
                                        contentDescription = null,
                                        tint = colors.textSecondary.copy(alpha = 0.5f),
                                        modifier = Modifier.size(52.dp)
                                    )
                                    Text(
                                        text = if (searchQuery.isNotBlank()) "چکی با این مشخصات یافت نشد" else "هیچ چکی ثبت نشده است",
                                        color = colors.textSecondary,
                                        fontSize = 13.sp
                                    )
                                    if (searchQuery.isBlank()) {
                                        Button(
                                            onClick = {
                                                chequeToEdit = null
                                                showAddEditDialog = true
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("ثبت اولین چک", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(filteredCheques, key = { it.id }) { cheque ->
                                    ChequeItemCard(
                                        cheque = cheque,
                                        colors = colors,
                                        onEdit = {
                                            chequeToEdit = cheque
                                            showAddEditDialog = true
                                        },
                                        onDelete = {
                                            chequeToDelete = cheque
                                        },
                                        onChangeStatus = { newStatus ->
                                            viewModel.updateChequeStatus(cheque, newStatus)
                                        },
                                        onToggleAlarm = { enabled ->
                                            viewModel.toggleChequeAlarm(cheque, enabled)
                                        },
                                        onShare = {
                                            val shareText = buildString {
                                                append("📄 اطلاعات چک طلافروشی\n")
                                                append("▫️ نوع: چک ${cheque.type}\n")
                                                append("▫️ شماره صیادی: ${cheque.chequeNumber}\n")
                                                append("▫️ بانک: ${cheque.bankName}\n")
                                                append("▫️ طرف حساب: ${cheque.accountHolder}\n")
                                                append("▫️ مبلغ: ${PersianFormatters.formatCurrency(cheque.amount)} تومان\n")
                                                append("▫️ سررسید: ${PersianFormatters.toPersianDigits(cheque.dueDateShamsi)}\n")
                                                append("▫️ وضعیت: ${cheque.status}\n")
                                                if (cheque.description.isNotBlank()) {
                                                    append("▫️ توضیحات: ${cheque.description}\n")
                                                }
                                            }
                                            val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                                            }
                                            context.startActivity(android.content.Intent.createChooser(shareIntent, "اشتراک‌گذاری چک"))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // دیالوگ افزودن و ویرایش چک
    if (showAddEditDialog) {
        AddEditChequeDialog(
            existingCheque = chequeToEdit,
            customers = allCustomers.map { it.name },
            colors = colors,
            onDismiss = { showAddEditDialog = false },
            onSave = { cheque ->
                if (chequeToEdit == null) {
                    viewModel.addCheque(cheque)
                } else {
                    viewModel.updateCheque(cheque)
                }
                showAddEditDialog = false
            }
        )
    }

    // دیالوگ تایید حذف چک
    if (chequeToDelete != null) {
        AlertDialog(
            onDismissRequest = { chequeToDelete = null },
            title = {
                ExternalBarcodeDialogWindowHook(enabled = true)
                Text("حذف چک", fontWeight = FontWeight.Bold, color = colors.textPrimary)
            },
            text = {
                Text(
                    "آیا از حذف چک شماره «${chequeToDelete?.chequeNumber}» به مبلغ «${PersianFormatters.formatCurrency(chequeToDelete?.amount ?: 0L)} تومان» اطمینان دارید؟",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        chequeToDelete?.let { viewModel.deleteCheque(it) }
                        chequeToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed)
                ) {
                    Text("حذف قطعی", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { chequeToDelete = null }) {
                    Text("انصراف", color = colors.textSecondary)
                }
            }
        )
    }
}

/**
 * کارت نمایش هر فقره چک با استایل صیادی لوکس
 */
@Composable
private fun ChequeItemCard(
    cheque: ChequeEntity,
    colors: com.example.ui.theme.AppColors,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onChangeStatus: (String) -> Unit,
    onToggleAlarm: (Boolean) -> Unit,
    onShare: () -> Unit
) {
    var showStatusMenu by remember { mutableStateOf(false) }

    val daysRemaining = remember(cheque.dueDateShamsi) {
        PersianFormatters.calculateDaysRemainingToShamsiDate(cheque.dueDateShamsi)
    }

    val statusColor = when (cheque.status) {
        ChequeEntity.STATUS_PASSED -> EmeraldGlow
        ChequeEntity.STATUS_BOUNCED -> CrimsonRed
        ChequeEntity.STATUS_SPENT -> ModernBlue
        else -> GoldPrimary
    }

    val typeColor = if (cheque.type == ChequeEntity.TYPE_PAYABLE) CrimsonRed else EmeraldGlow

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
        border = BorderStroke(1.2.dp, statusColor.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            // سربرگ کارت: نوع چک و برچسب وضعیت و تاریخ سررسید
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // بج نوع چک
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(typeColor.copy(alpha = 0.15f))
                            .border(1.dp, typeColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (cheque.type == ChequeEntity.TYPE_PAYABLE) "پرداختی به بنکدار" else "دریافتی از مشتری",
                            color = typeColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // نام بانک
                    if (cheque.bankName.isNotBlank()) {
                        Text(
                            text = cheque.bankName,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                }

                // برچسب وضعیت قابل کلیک جهت تغییر سریع
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(statusColor.copy(alpha = 0.18f))
                            .border(1.dp, statusColor, RoundedCornerShape(6.dp))
                            .clickable { showStatusMenu = true }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = cheque.status,
                            color = statusColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "تغییر وضعیت",
                            tint = statusColor,
                            modifier = Modifier.size(11.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showStatusMenu,
                        onDismissRequest = { showStatusMenu = false }
                    ) {
                        listOf(
                            ChequeEntity.STATUS_IN_PROGRESS,
                            ChequeEntity.STATUS_PASSED,
                            ChequeEntity.STATUS_BOUNCED,
                            ChequeEntity.STATUS_SPENT
                        ).forEach { statusOption ->
                            DropdownMenuItem(
                                text = { Text(statusOption, fontWeight = if (cheque.status == statusOption) FontWeight.Bold else FontWeight.Normal) },
                                onClick = {
                                    showStatusMenu = false
                                    onChangeStatus(statusOption)
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // بخش شماره صیادی و نام طرف حساب
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = if (cheque.type == ChequeEntity.TYPE_PAYABLE) "دریافت‌کننده (بنکدار / همکار):" else "صاحب حساب (مشتری):",
                        fontSize = 10.sp,
                        color = colors.textSecondary
                    )
                    Text(
                        text = cheque.accountHolder.ifBlank { "نامشخص" },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "مبلغ چک:",
                        fontSize = 10.sp,
                        color = colors.textSecondary
                    )
                    Text(
                        text = "${PersianFormatters.formatCurrency(cheque.amount)} تومان",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = GoldPrimary
                    )
                }
            }

            // نمایش شماره صیادی
            if (cheque.chequeNumber.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.background.copy(alpha = 0.5f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("شناسه صیادی / شماره چک:", fontSize = 10.sp, color = colors.textSecondary)
                    Text(
                        text = PersianFormatters.toPersianDigits(cheque.chequeNumber),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(6.dp))

            // ردیف تاریخ‌ها و وضعیت هشدار
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // تاریخ سررسید و نشانگر روزهای مانده
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("موعد سررسید:", fontSize = 10.sp, color = colors.textSecondary)
                    Text(
                        text = PersianFormatters.toPersianDigits(cheque.dueDateShamsi),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )

                    // وضعیت روزهای باقیمانده برای چک‌های در جریان
                    if (cheque.status == ChequeEntity.STATUS_IN_PROGRESS) {
                        val badgeText = when {
                            daysRemaining == 0 -> "سررسید امروز ⚠️"
                            daysRemaining == 1 -> "فردا 🔔"
                            daysRemaining > 1 -> "${PersianFormatters.toPersianDigits(daysRemaining.toString())} روز مانده"
                            else -> "${PersianFormatters.toPersianDigits(kotlin.math.abs(daysRemaining).toString())} روز گذشته 🚨"
                        }
                        val badgeColor = when {
                            daysRemaining <= 0 -> CrimsonRed
                            daysRemaining <= 2 -> AmberWarn
                            else -> EmeraldGlow
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(badgeColor.copy(alpha = 0.15f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(text = badgeText, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = badgeColor)
                        }
                    }
                }

                // دکمه‌های عملیات (هشدار، اشتراک، ویرایش، حذف)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    // تاگل هشدار
                    IconButton(
                        onClick = { onToggleAlarm(!cheque.hasAlarm) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = if (cheque.hasAlarm) Icons.Default.Alarm else Icons.Default.AlarmOff,
                            contentDescription = "هشدار سررسید",
                            tint = if (cheque.hasAlarm) GoldPrimary else colors.textSecondary.copy(alpha = 0.4f),
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    // اشتراک‌گذاری
                    IconButton(onClick = onShare, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Share, contentDescription = "اشتراک‌گذاری", tint = colors.textSecondary, modifier = Modifier.size(15.dp))
                    }

                    // ویرایش
                    IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "ویرایش", tint = ModernBlue, modifier = Modifier.size(15.dp))
                    }

                    // حذف
                    IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "حذف", tint = CrimsonRed.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
                    }
                }
            }

            // توضیحات در صورت وجود
            if (cheque.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "توضیحات: ${cheque.description}",
                    fontSize = 10.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * دیالوگ ثبت و ویرایش چک
 */
@Composable
private fun AddEditChequeDialog(
    existingCheque: ChequeEntity?,
    customers: List<String>,
    colors: com.example.ui.theme.AppColors,
    onDismiss: () -> Unit,
    onSave: (ChequeEntity) -> Unit
) {
    var type by remember { mutableStateOf(existingCheque?.type ?: ChequeEntity.TYPE_RECEIVABLE) }
    var chequeNumber by remember { mutableStateOf(existingCheque?.chequeNumber ?: "") }
    var bankName by remember { mutableStateOf(existingCheque?.bankName ?: "") }
    var accountHolder by remember { mutableStateOf(existingCheque?.accountHolder ?: "") }
    var amountInput by remember { mutableStateOf(if (existingCheque != null) existingCheque.amount.toString() else "") }
    var issueDateShamsi by remember { mutableStateOf(existingCheque?.issueDateShamsi ?: PersianFormatters.getTodayShamsiDate()) }
    var dueDateShamsi by remember { mutableStateOf(existingCheque?.dueDateShamsi ?: PersianFormatters.getTodayShamsiDate()) }
    var status by remember { mutableStateOf(existingCheque?.status ?: ChequeEntity.STATUS_IN_PROGRESS) }
    var hasAlarm by remember { mutableStateOf(existingCheque?.hasAlarm ?: true) }
    var alarmDaysBefore by remember { mutableIntStateOf(existingCheque?.alarmDaysBefore ?: 1) }
    var description by remember { mutableStateOf(existingCheque?.description ?: "") }

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showCustomerDropdown by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        ExternalBarcodeDialogWindowHook(enabled = true)
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = if (colors.isDark) Color(0xFF0F1D28) else Color(0xFFFFFFFF)),
            border = BorderStroke(1.2.dp, GoldPrimary.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .testTag("add_edit_cheque_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // سربرگ
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Payments, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(20.dp))
                        Text(
                            text = if (existingCheque == null) "ثبت چک جدید" else "ویرایش مشخصات چک",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("add_edit_cheque_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // انتخاب نوع چک (دریافتی از مشتری / پرداختی به بنکدار)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isReceivable = type == ChequeEntity.TYPE_RECEIVABLE
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { type = ChequeEntity.TYPE_RECEIVABLE },
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isReceivable) EmeraldGlow.copy(alpha = 0.2f) else colors.cardElevated
                        ),
                        border = BorderStroke(1.dp, if (isReceivable) EmeraldGlow else colors.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                "چک دریافتی (مشتری)",
                                fontSize = 11.5.sp,
                                fontWeight = if (isReceivable) FontWeight.Bold else FontWeight.Normal,
                                color = if (isReceivable) EmeraldGlow else colors.textSecondary
                            )
                        }
                    }

                    val isPayable = type == ChequeEntity.TYPE_PAYABLE
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { type = ChequeEntity.TYPE_PAYABLE },
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isPayable) CrimsonRed.copy(alpha = 0.2f) else colors.cardElevated
                        ),
                        border = BorderStroke(1.dp, if (isPayable) CrimsonRed else colors.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                "چک پرداختی (بنکدار)",
                                fontSize = 11.5.sp,
                                fontWeight = if (isPayable) FontWeight.Bold else FontWeight.Normal,
                                color = if (isPayable) CrimsonRed else colors.textSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // مبلغ چک به تومان
                OutlinedTextField(
                    value = if (amountInput.isNotBlank()) PersianFormatters.formatCurrency(PersianFormatters.parseToman(amountInput)) else "",
                    onValueChange = { raw ->
                        val cleaned = raw.filter { it.isDigit() || it in '۰'..'۹' }
                        val english = PersianFormatters.normalizeToEnglishDigits(cleaned)
                        amountInput = english
                    },
                    label = { Text("مبلغ چک (تومان)") },
                    placeholder = { Text("مثلاً: ۵۰,۰۰۰,۰۰۰") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cheque_amount_input"),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoldPrimary,
                        unfocusedBorderColor = colors.cardBorder
                    )
                )

                // خوانش حروفی مبلغ
                val parsedAmount = PersianFormatters.parseToman(amountInput)
                if (parsedAmount > 0L) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "معادل: ${PersianFormatters.numberToPersianWords(parsedAmount)} تومان",
                        fontSize = 11.sp,
                        color = GoldPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // طرف حساب (صاحب حساب یا بنکدار) با امکان انتخاب از لیست مشتریان
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = accountHolder,
                        onValueChange = {
                            accountHolder = it
                            showCustomerDropdown = false
                        },
                        label = { Text(if (type == ChequeEntity.TYPE_PAYABLE) "نام بنکدار / همکار / دریافت‌کننده" else "نام صادرکننده / مشتری") },
                        placeholder = { Text("مثلاً: حاج علی بازاری") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoldPrimary,
                            unfocusedBorderColor = colors.cardBorder
                        )
                    )

                    // دکمه انتخاب از مشتریان
                    if (customers.isNotEmpty()) {
                        TextButton(
                            onClick = { showCustomerDropdown = true },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 4.dp)
                        ) {
                            Text("انتخاب", fontSize = 11.sp, color = ModernBlue)
                        }

                        DropdownMenu(
                            expanded = showCustomerDropdown,
                            onDismissRequest = { showCustomerDropdown = false }
                        ) {
                            customers.take(10).forEach { custName ->
                                DropdownMenuItem(
                                    text = { Text(custName, fontSize = 12.sp) },
                                    onClick = {
                                        accountHolder = custName
                                        showCustomerDropdown = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // شماره چک / شناسه صیادی ۱۶ رقمی
                OutlinedTextField(
                    value = chequeNumber,
                    onValueChange = { chequeNumber = it },
                    label = { Text("شناسه صیادی ۱۶ رقمی یا شماره سریال چک") },
                    placeholder = { Text("مثلاً: ۱۲۳۴۵۶۷۸۹۰۱۲۳۴۵۶") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cheque_number_input"),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoldPrimary,
                        unfocusedBorderColor = colors.cardBorder
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                // نام بانک (با امکان انتخاب سریع از بانک‌های پرکاربرد)
                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it },
                    label = { Text("نام بانک صادرکننده") },
                    placeholder = { Text("مثلاً: بانک ملت") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoldPrimary,
                        unfocusedBorderColor = colors.cardBorder
                    )
                )

                // چیپ‌های بانک‌های پرکاربرد
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    POPULAR_BANKS.take(7).forEach { bName ->
                        FilterChip(
                            selected = bankName == bName,
                            onClick = { bankName = bName },
                            label = { Text(bName, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldPrimary.copy(alpha = 0.2f),
                                selectedLabelColor = GoldPrimary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // تاریخ سررسید شمسی
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = dueDateShamsi,
                        onValueChange = { dueDateShamsi = it },
                        label = { Text("تاریخ سررسید (شمسی)") },
                        placeholder = { Text("۱۴۰۳/۰۸/۱۵") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoldPrimary,
                            unfocusedBorderColor = colors.cardBorder
                        )
                    )

                    OutlinedTextField(
                        value = issueDateShamsi,
                        onValueChange = { issueDateShamsi = it },
                        label = { Text("تاریخ صدور") },
                        placeholder = { Text("۱۴۰۳/۰۷/۱۵") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoldPrimary,
                            unfocusedBorderColor = colors.cardBorder
                        )
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // وضعیت اولیه چک
                Text("وضعیت چک:", fontSize = 11.sp, color = colors.textSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        ChequeEntity.STATUS_IN_PROGRESS,
                        ChequeEntity.STATUS_PASSED,
                        ChequeEntity.STATUS_BOUNCED,
                        ChequeEntity.STATUS_SPENT
                    ).forEach { s ->
                        FilterChip(
                            selected = status == s,
                            onClick = { status = s },
                            label = { Text(s, fontSize = 11.sp) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // بخش تنظیم هشدار سررسید
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
                    border = BorderStroke(1.dp, if (hasAlarm) GoldPrimary.copy(alpha = 0.5f) else colors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    imageVector = if (hasAlarm) Icons.Default.NotificationsActive else Icons.Default.AlarmOff,
                                    contentDescription = null,
                                    tint = if (hasAlarm) GoldPrimary else colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "فعال‌سازی هشدار سررسید چک",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }

                            androidx.compose.material3.Switch(
                                checked = hasAlarm,
                                onCheckedChange = { hasAlarm = it },
                                colors = androidx.compose.material3.SwitchDefaults.colors(
                                    checkedThumbColor = GoldPrimary,
                                    checkedTrackColor = GoldPrimary.copy(alpha = 0.4f)
                                )
                            )
                        }

                        if (hasAlarm) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("زمان یادآوری قبل از موعد:", fontSize = 10.5.sp, color = colors.textSecondary)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    0 to "در روز موعد",
                                    1 to "۱ روز قبل",
                                    2 to "۲ روز قبل",
                                    3 to "۳ روز قبل"
                                ).forEach { (days, label) ->
                                    FilterChip(
                                        selected = alarmDaysBefore == days,
                                        onClick = { alarmDaysBefore = days },
                                        label = { Text(label, fontSize = 10.sp) }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // توضیحات و بابت
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("بابت فاکتور / توضیحات تکمیلی") },
                    placeholder = { Text("مثلاً: تسویه فاکتور طلا شماره ۱۴۰۲") },
                    singleLine = false,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoldPrimary,
                        unfocusedBorderColor = colors.cardBorder
                    )
                )

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(errorMessage ?: "", color = CrimsonRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(14.dp))

                // دکمه‌های تایید و انصراف
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("انصراف", color = colors.textSecondary)
                    }

                    Button(
                        onClick = {
                            val amount = PersianFormatters.parseToman(amountInput)
                            if (amount <= 0L) {
                                errorMessage = "لطفاً مبلغ معتبر چک را وارد کنید"
                                return@Button
                            }
                            if (accountHolder.isBlank()) {
                                errorMessage = "لطفاً نام صاحب حساب یا طرف حساب را وارد کنید"
                                return@Button
                            }
                            if (dueDateShamsi.isBlank()) {
                                errorMessage = "لطفاً تاریخ سررسید را وارد کنید"
                                return@Button
                            }
                            val parsedDueDate = PersianFormatters.parseShamsiDateTriple(dueDateShamsi)
                            if (parsedDueDate == null) {
                                errorMessage = "فرمت تاریخ سررسید نامعتبر است (مثال: ۱۴۰۴/۰۸/۱۵)"
                                return@Button
                            }
                            val targetDueDate = PersianFormatters.jalaliToGregorian(parsedDueDate.year, parsedDueDate.month, parsedDueDate.day)
                            val dueCal = java.util.Calendar.getInstance().apply {
                                time = targetDueDate
                                set(java.util.Calendar.HOUR_OF_DAY, 10)
                                set(java.util.Calendar.MINUTE, 0)
                                set(java.util.Calendar.SECOND, 0)
                                set(java.util.Calendar.MILLISECOND, 0)
                            }
                            val normalizedDueShamsi = PersianFormatters.toPersianDigits(
                                PersianFormatters.formatShamsiDate(parsedDueDate)
                            )
                            val normalizedIssueShamsi = PersianFormatters.parseShamsiDateTriple(issueDateShamsi)?.let {
                                PersianFormatters.toPersianDigits(PersianFormatters.formatShamsiDate(it))
                            } ?: issueDateShamsi.trim()

                            val chequeToSave = ChequeEntity(
                                id = existingCheque?.id ?: 0L,
                                type = type,
                                chequeNumber = chequeNumber.trim(),
                                bankName = bankName.trim(),
                                accountHolder = accountHolder.trim(),
                                amount = amount,
                                issueDateShamsi = normalizedIssueShamsi,
                                dueDateShamsi = normalizedDueShamsi,
                                dueTimestamp = dueCal.timeInMillis,
                                status = status,
                                hasAlarm = hasAlarm,
                                alarmDaysBefore = alarmDaysBefore,
                                description = description.trim(),
                                registeredDateShamsi = existingCheque?.registeredDateShamsi?.ifBlank { PersianFormatters.getTodayShamsiDate() } ?: PersianFormatters.getTodayShamsiDate()
                            )
                            onSave(chequeToSave)
                        },
                        modifier = Modifier.weight(1.5f),
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (existingCheque == null) "ثبت قطعی چک" else "ذخیره تغییرات",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
