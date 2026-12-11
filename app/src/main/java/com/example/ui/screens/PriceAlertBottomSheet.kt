package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AlarmOff
import androidx.compose.material.icons.filled.AlarmOn
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.alert.PriceAlertNotificationHelper
import com.example.data.db.PriceAlertEntity
import com.example.data.model.MarketItem
import com.example.data.model.MarketSymbolInfo
import com.example.data.model.MarketSymbols
import com.example.ui.components.GlowCalculateButton
import com.example.ui.components.GoldInputField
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
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldGleam
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.TextMuted
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.frostedGlassCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PriceAlertBottomSheet(
    alertsList: List<PriceAlertEntity>,
    marketItems: List<MarketItem>,
    preSelectedSymbolKey: String? = null,
    onDismiss: () -> Unit,
    onAddAlert: (symbolKey: String, symbolTitle: String, targetPrice: Double, conditionType: String, validityHours: Int, note: String) -> Unit,
    onToggleAlert: (id: Long, enabled: Boolean) -> Unit,
    onDeleteAlert: (alert: PriceAlertEntity) -> Unit
) {
    var selectedTab by remember {
        mutableStateOf(if (preSelectedSymbolKey != null || alertsList.isEmpty()) "ثبت آلارم جدید" else "لیست آلارم‌ها")
    }

    val context = LocalContext.current
    var hasNotifPermission by remember {
        mutableStateOf(PriceAlertNotificationHelper.hasNotificationPermission(context))
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = PriceAlertNotificationHelper.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var permissionAttemptCount by remember { mutableIntStateOf(0) }

    val openSettingsAction: () -> Unit = {
        PriceAlertNotificationHelper.openNotificationSettings(context)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasNotifPermission = PriceAlertNotificationHelper.hasNotificationPermission(context)
        if (isGranted) {
            Toast.makeText(context, "دسترسی ارسال اعلان فعال شد ✓", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "دسترسی اعلان‌ها غیرفعال است. لطفاً در تنظیمات گوشی فعال نمایید", Toast.LENGTH_LONG).show()
            openSettingsAction()
        }
    }

    val requestPermissionAction: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val isAlreadyGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (isAlreadyGranted) {
                // If permission is already granted but notification manager says disabled, open settings
                openSettingsAction()
            } else if (permissionAttemptCount > 0) {
                // System suppresses dialog after denial, redirect user to settings
                openSettingsAction()
            } else {
                permissionAttemptCount++
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            openSettingsAction()
        }
    }

    Dialog(
        onDismissRequest = { /* فقط با دکمه ضربدر بسته شود */ },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.7f))
                .statusBarsPadding(),
            contentAlignment = Alignment.BottomCenter
        ) {
            val colors = LocalAppColors.current
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.96f),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = colors.sheetBackground,
                tonalElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "بستن",
                                tint = colors.textSecondary
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "مدیریت هشدارهای قیمت بازار",
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = null,
                                tint = GoldLight,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Tab Selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.cardElevated)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        listOf("لیست آلارم‌ها", "ثبت آلارم جدید").forEach { tab ->
                            val isSelected = tab == selectedTab
                            val count = if (tab == "لیست آلارم‌ها") alertsList.count { it.isEnabled && !it.isTriggered && !it.isExpired } else 0

                            val tabBg = if (isSelected) {
                                if (colors.isDark) EmeraldGlow.copy(alpha = 0.25f)
                                else Color(0xFF059669).copy(alpha = 0.16f)
                            } else Color.Transparent

                            val tabBorder = if (isSelected) {
                                if (colors.isDark) EmeraldGlow
                                else Color(0xFF059669)
                            } else Color.Transparent

                            val tabTextColor = if (isSelected) {
                                if (colors.isDark) EmeraldGlow
                                else Color(0xFF022C22) // پررنگ‌تر در حالت لایت
                            } else colors.textSecondary

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(tabBg)
                                    .border(
                                        1.dp,
                                        tabBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { selectedTab = tab }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = tab,
                                        color = tabTextColor,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) (if (!colors.isDark) FontWeight.Black else FontWeight.ExtraBold) else FontWeight.Normal
                                    )
                                    if (count > 0 && tab == "لیست آلارم‌ها") {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (colors.isDark) EmeraldGlow else Color(0xFF059669))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = PersianFormatters.toPersianDigits(count.toString()),
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (selectedTab == "لیست آلارم‌ها") {
                        AlertsListContent(
                            alertsList = alertsList,
                            marketItems = marketItems,
                            hasNotifPermission = hasNotifPermission,
                            onRequestPermission = requestPermissionAction,
                            onToggleAlert = onToggleAlert,
                            onDeleteAlert = onDeleteAlert,
                            onAddNewClick = { selectedTab = "ثبت آلارم جدید" }
                        )
                    } else {
                        AddNewAlertContent(
                            marketItems = marketItems,
                            preSelectedSymbolKey = preSelectedSymbolKey,
                            hasNotifPermission = hasNotifPermission,
                            onRequestPermission = requestPermissionAction,
                            onAddAlert = { symKey, symTitle, targetPrice, cond, valHours, note ->
                                onAddAlert(symKey, symTitle, targetPrice, cond, valHours, note)
                                selectedTab = "لیست آلارم‌ها"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertsListContent(
    alertsList: List<PriceAlertEntity>,
    marketItems: List<MarketItem>,
    hasNotifPermission: Boolean,
    onRequestPermission: () -> Unit,
    onToggleAlert: (id: Long, enabled: Boolean) -> Unit,
    onDeleteAlert: (alert: PriceAlertEntity) -> Unit,
    onAddNewClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Column(modifier = Modifier.fillMaxSize()) {
        if (!hasNotifPermission) {
            NotificationPermissionWarningCard(onRequestPermission = onRequestPermission)
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (alertsList.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AddAlert,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(54.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "هنوز هشداری برای قیمت‌ها ثبت نشده است",
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "می‌توانید برای هر نماد (طلا، سکه، دلار، تتر و ...) هشدار تعیین کنید تا با رسیدن به قیمت هدف به شما اطلاع داده شود.",
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                ModernAlertActionButton(
                    text = "ثبت اولین هشدار قیمت",
                    icon = Icons.Default.AddAlert,
                    onClick = onAddNewClick,
                    modifier = Modifier.fillMaxWidth(0.75f)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                items(alertsList, key = { it.id }) { alert ->
                    val currentLivePrice = marketItems.find { it.symbolKey == alert.symbolKey || it.id == alert.symbolKey }?.price
                        ?: MarketSymbols.getSymbolInfo(alert.symbolKey).defaultPrice

                    AlertItemCard(
                        alert = alert,
                        currentLivePrice = currentLivePrice,
                        onToggle = { onToggleAlert(alert.id, it) },
                        onDelete = { onDeleteAlert(alert) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertItemCard(
    alert: PriceAlertEntity,
    currentLivePrice: Double,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalAppColors.current
    val isExpired = alert.isExpired
    val isTriggered = alert.isTriggered
    val isActive = alert.isEnabled && !isTriggered && !isExpired

    val statusBg = when {
        isTriggered -> if (colors.isDark) Color(0xFF0A2619) else Color(0xFFECFDF5)
        isExpired -> if (colors.isDark) Color(0xFF2C1318) else Color(0xFFFEF2F2)
        isActive -> if (colors.isDark) Color(0xFF1E1B4B) else Color(0xFFF5F3FF)
        else -> colors.cardElevated
    }
    val statusBorder = when {
        isTriggered -> if (colors.isDark) Color(0xFF10B981).copy(alpha = 0.5f) else Color(0xFFA7F3D0)
        isExpired -> if (colors.isDark) Color(0xFFEF4444).copy(alpha = 0.5f) else Color(0xFFFECACA)
        isActive -> if (colors.isDark) Color(0xFF818CF8).copy(alpha = 0.5f) else Color(0xFFDDD6FE)
        else -> colors.cardBorder
    }
    val statusText = when {
        isTriggered -> "اعلان ارسال شد ✓"
        isExpired -> "منقضی شده"
        isActive -> "در حال رصد (فعال)"
        else -> "غیرفعال"
    }
    val statusColor = when {
        isTriggered -> if (colors.isDark) Color(0xFF34D399) else Color(0xFF065F46)
        isExpired -> if (colors.isDark) Color(0xFFF87171) else Color(0xFF991B1B)
        isActive -> if (colors.isDark) Color(0xFFA5B4FC) else Color(0xFF5B21B6)
        else -> colors.textSecondary
    }

    val conditionText = when (alert.conditionType) {
        "ABOVE" -> "افزایش به بالاتر از"
        "BELOW" -> "کاهش به کمتر از"
        else -> "رسیدن دقیق به"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .frostedGlassCard(colors, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            // Header Row: Symbol title + Status Badge + Toggle Switch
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
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(GoldPrimary.copy(alpha = 0.15f))
                            .border(1.dp, GoldPrimary.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (alert.conditionType == "BELOW") Icons.Default.TrendingDown else Icons.Default.TrendingUp,
                            contentDescription = null,
                            tint = GoldLight,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Column {
                        Text(
                            text = alert.symbolTitle,
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$conditionText ${PersianFormatters.formatCurrency(alert.targetPrice)} تومان",
                            color = GoldLight,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Switch(
                        checked = alert.isEnabled && !isExpired,
                        onCheckedChange = { onToggle(it) },
                        enabled = !isExpired,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = EmeraldGlow,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.inputBackground
                        )
                    )

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "حذف",
                            tint = Color(0xFFEF4444).copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Details Box
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.inputBackground)
                    .border(1.dp, colors.inputBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "قیمت لحظه‌ای بازار:",
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "${PersianFormatters.formatCurrency(currentLivePrice)} تومان",
                        color = colors.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Status chip
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(statusBg)
                        .border(1.dp, statusBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // If triggered, allow one-tap re-activation
            if (isTriggered) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (colors.isDark) Color(0xFF0D2818) else Color(0xFFECFDF5))
                        .border(1.dp, if (colors.isDark) Color(0xFF10B981).copy(alpha = 0.5f) else Color(0xFFA7F3D0), RoundedCornerShape(8.dp))
                        .clickable { onToggle(true) }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = if (colors.isDark) Color(0xFF10B981) else Color(0xFF059669),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "اعلان ارسال شد - رصد مجدد این هشدار",
                            color = if (colors.isDark) Color(0xFF6EE7B7) else Color(0xFF065F46),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        text = "فعال‌سازی مجدد",
                        color = if (colors.isDark) Color(0xFF10B981) else Color(0xFF059669),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Validity & Created Info
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val validityStr = if (alert.validityDurationHours == 0) {
                    "اعتبار: نامحدود"
                } else if (isExpired) {
                    "اعتبار: منقضی شده"
                } else {
                    val remainingMs = alert.expiresAt - System.currentTimeMillis()
                    val remainingHours = (remainingMs / (1000 * 60 * 60)).coerceAtLeast(0)
                    "اعتبار باقی‌مانده: $remainingHours ساعت"
                }

                Text(
                    text = PersianFormatters.toPersianDigits(validityStr),
                    color = colors.textMuted,
                    fontSize = 10.5.sp
                )

                if (alert.note.isNotBlank()) {
                    Text(
                        text = "یادداشت: ${alert.note.trim()}",
                        color = colors.textSecondary,
                        fontSize = 10.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationPermissionWarningCard(
    onRequestPermission: () -> Unit
) {
    val colors = LocalAppColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (colors.isDark) Color(0xFF2C1E19) else Color(0xFFFFF7ED)
        ),
        border = BorderStroke(
            1.dp,
            if (colors.isDark) Color(0xFFFF7043).copy(alpha = 0.6f) else Color(0xFFFDBA74)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsOff,
                    contentDescription = null,
                    tint = Color(0xFFFF7043),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "دسترسی نمایش اعلان‌ها غیرفعال است!",
                    color = if (colors.isDark) Color(0xFFFFCCBC) else Color(0xFF9A3412),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "برای اینکه به محض رسیدن قیمت‌ها به تارگت، حتی در صورت بسته بودن برنامه اعلان در بالای گوشی نمایش داده شود، دسترسی را فعال نمایید.",
                color = if (colors.isDark) Color(0xFFE0E0E0) else Color(0xFF7C2D12),
                fontSize = 11.5.sp,
                lineHeight = 17.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5722)),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "فعال‌سازی دسترسی اعلان‌ها / تنظیمات گوشی",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun AddNewAlertContent(
    marketItems: List<MarketItem>,
    preSelectedSymbolKey: String?,
    hasNotifPermission: Boolean,
    onRequestPermission: () -> Unit,
    onAddAlert: (symbolKey: String, symbolTitle: String, targetPrice: Double, conditionType: String, validityHours: Int, note: String) -> Unit
) {
    val context = LocalContext.current
    var selectedSymbol by remember {
        val initialKey = preSelectedSymbolKey ?: "gold18"
        mutableStateOf(MarketSymbols.getSymbolInfo(initialKey))
    }
    var isSymbolDropdownOpen by remember { mutableStateOf(false) }

    val currentLivePrice = remember(selectedSymbol, marketItems) {
        val found = marketItems.find { it.symbolKey == selectedSymbol.key || it.id == selectedSymbol.key }
        found?.price ?: selectedSymbol.defaultPrice
    }

    var targetPriceInput by remember(selectedSymbol) {
        mutableStateOf(PersianFormatters.formatCurrency(currentLivePrice))
    }
    var conditionType by remember { mutableStateOf("ABOVE") } // ABOVE, BELOW, EXACT
    var validityHours by remember { mutableIntStateOf(72) } // 24, 72, 168, 720, 0
    var noteInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 64.dp)
    ) {
        if (!hasNotifPermission) {
            NotificationPermissionWarningCard(onRequestPermission = onRequestPermission)
            Spacer(modifier = Modifier.height(12.dp))
        }

        val colors = LocalAppColors.current

        // Step 1: Select Symbol
        Text(
            text = "۱. انتخاب نماد بازار",
            color = colors.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.inputBackground)
                .border(1.dp, colors.inputBorder, RoundedCornerShape(12.dp))
                .clickable { isSymbolDropdownOpen = true }
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val selectedSymEmoji = when {
                        selectedSymbol.key == "eur" || selectedSymbol.title.contains("یورو") -> "💶"
                        selectedSymbol.key == "oil" || selectedSymbol.title.contains("نفت") -> "🛢️"
                        selectedSymbol.key.contains("silver") || selectedSymbol.title.contains("نقره") -> "🥈"
                        selectedSymbol.key == "ethereum" || selectedSymbol.title.contains("اتریوم") -> "Ξ"
                        selectedSymbol.key == "bitcoin" || selectedSymbol.title.contains("بیت") -> "₿"
                        selectedSymbol.key == "tether" || selectedSymbol.title.contains("تتر") -> "₮"
                        selectedSymbol.key == "dollar" || selectedSymbol.title.contains("دلار") -> "💵"
                        selectedSymbol.key == "bourse" || selectedSymbol.title.contains("بورس") -> "📈"
                        else -> "🪙"
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(GoldPrimary.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = selectedSymEmoji,
                            fontSize = 14.sp
                        )
                    }
                    Column {
                        Text(
                            text = selectedSymbol.title,
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${selectedSymbol.category.title} (${selectedSymbol.unit})",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.textSecondary
                )
            }

            if (isSymbolDropdownOpen) {
                Dialog(
                    onDismissRequest = { isSymbolDropdownOpen = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .fillMaxHeight(0.78f),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.sheetBackground),
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Dialog Header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AddAlert,
                                        contentDescription = null,
                                        tint = GoldPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "انتخاب نماد بازار برای هشدار",
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                IconButton(
                                    onClick = { isSymbolDropdownOpen = false },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "بستن",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            // Divider line
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colors.cardBorder)
                            )

                            // Scrollable list of symbols
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(MarketSymbols.ALL_SYMBOLS, key = { it.key }) { symbolInfo ->
                                    val isSelected = symbolInfo.key == selectedSymbol.key
                                    val livePrice = marketItems.find { it.symbolKey == symbolInfo.key || it.id == symbolInfo.key }?.price
                                        ?: symbolInfo.defaultPrice

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSelected) GoldPrimary.copy(alpha = 0.15f) else colors.cardElevated)
                                            .border(
                                                width = 1.dp,
                                                color = if (isSelected) GoldPrimary.copy(alpha = 0.6f) else colors.cardBorder.copy(alpha = 0.5f),
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                            .clickable {
                                                selectedSymbol = symbolInfo
                                                targetPriceInput = PersianFormatters.formatCurrency(livePrice)
                                                isSymbolDropdownOpen = false
                                            }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            val symEmoji = when {
                                                symbolInfo.key == "eur" || symbolInfo.title.contains("یورو") -> "💶"
                                                symbolInfo.key == "oil" || symbolInfo.title.contains("نفت") -> "🛢️"
                                                symbolInfo.key.contains("silver") || symbolInfo.title.contains("نقره") -> "🥈"
                                                symbolInfo.key == "ethereum" || symbolInfo.title.contains("اتریوم") -> "Ξ"
                                                symbolInfo.key == "bitcoin" || symbolInfo.title.contains("بیت") -> "₿"
                                                symbolInfo.key == "tether" || symbolInfo.title.contains("تتر") -> "₮"
                                                symbolInfo.key == "dollar" || symbolInfo.title.contains("دلار") -> "💵"
                                                symbolInfo.key == "bourse" || symbolInfo.title.contains("بورس") -> "📈"
                                                else -> "🪙"
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) GoldPrimary.copy(alpha = 0.3f) else colors.inputBackground),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = symEmoji,
                                                    fontSize = 15.sp
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = symbolInfo.title,
                                                    color = if (isSelected) GoldLight else colors.textPrimary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                )
                                                Text(
                                                    text = "${symbolInfo.category.title} (${symbolInfo.unit})",
                                                    color = colors.textSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "${PersianFormatters.formatCurrency(livePrice)} تومان",
                                                color = if (isSelected) GoldLight else colors.textSecondary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (isSelected) {
                                                Text(
                                                    text = "انتخاب شده ✓",
                                                    color = EmeraldGlow,
                                                    fontSize = 10.sp,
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

        Spacer(modifier = Modifier.height(14.dp))

        // Step 2: Live Price & Target Price
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardElevated)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "قیمت فعلی بازار:",
                    color = if (colors.isDark) colors.textSecondary else Color(0xFF0F172A),
                    fontSize = 11.5.sp,
                    fontWeight = if (colors.isDark) FontWeight.Normal else FontWeight.Bold
                )
                Text(
                    text = "${PersianFormatters.formatCurrency(currentLivePrice)} ${selectedSymbol.unit}",
                    color = if (colors.isDark) EmeraldGlow else Color(0xFF022C22),
                    fontSize = 14.5.sp,
                    fontWeight = if (colors.isDark) FontWeight.ExtraBold else FontWeight.Black
                )
            }

            // Quick adjustment chips
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    Pair("+1%", 1.01),
                    Pair("+3%", 1.03),
                    Pair("+5%", 1.05),
                    Pair("-1%", 0.99),
                    Pair("-3%", 0.97)
                ).forEach { (label, mult) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (label.startsWith("+")) EmeraldGlow.copy(alpha = 0.15f) else Color(0xFFEF4444).copy(alpha = 0.15f))
                            .border(1.dp, if (label.startsWith("+")) EmeraldGlow.copy(alpha = 0.4f) else Color(0xFFEF4444).copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                            .clickable {
                                val newTarget = (currentLivePrice * mult).toLong()
                                targetPriceInput = PersianFormatters.formatCurrency(newTarget.toDouble())
                                if (mult > 1.0) conditionType = "ABOVE" else conditionType = "BELOW"
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (label.startsWith("+")) EmeraldGlow else Color(0xFFEF4444),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Target Price Input
        Text(
            text = "۲. تعیین قیمت هدف برای هشدار",
            color = colors.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        GoldInputField(
            value = targetPriceInput,
            onValueChange = { targetPriceInput = it },
            label = "قیمت هدف (${selectedSymbol.unit})",
            trailingIcon = Icons.Default.Notifications,
            iconTint = GoldLight
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Step 3: Condition Type
        Text(
            text = "۳. شرط فعال‌سازی هشدار",
            color = colors.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                Triple("ABOVE", "افزایش به بالاتر از", Icons.Default.ArrowUpward),
                Triple("BELOW", "کاهش به کمتر از", Icons.Default.ArrowDownward),
                Triple("EXACT", "رسیدن به قیمت", Icons.Default.Check)
            ).forEach { (type, label, icon) ->
                val isSelected = conditionType == type
                val cardBg = if (isSelected) {
                    if (colors.isDark) GoldPrimary.copy(alpha = 0.2f)
                    else Color(0xFFE0F2FE) // آبی ملایم در حالت لایت
                } else colors.inputBackground

                val cardBorderColor = if (isSelected) {
                    if (colors.isDark) GoldLight
                    else Color(0xFF38BDF8) // حاشیه آبی تمیز در حالت لایت
                } else colors.inputBorder

                val cardContentColor = if (isSelected) {
                    if (colors.isDark) GoldLight
                    else Color(0xFF0C4A6E) // رنگ نوشته کاملاً واضح و خوانا در حالت لایت
                } else colors.textSecondary

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(cardBg)
                        .border(
                            if (isSelected && !colors.isDark) 1.5.dp else 1.dp,
                            cardBorderColor,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { conditionType = type }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = cardContentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = label,
                            color = cardContentColor,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) (if (!colors.isDark) FontWeight.ExtraBold else FontWeight.Bold) else FontWeight.Normal,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Live Condition Feedback & Guidance Box
        val currentParsedTarget = PersianFormatters.parseAmount(targetPriceInput)
        if (currentParsedTarget > 0) {
            val isTargetOpposite = when (conditionType) {
                "BELOW" -> currentParsedTarget > currentLivePrice
                "ABOVE" -> currentParsedTarget < currentLivePrice
                "EXACT" -> currentParsedTarget == currentLivePrice
                else -> false
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isTargetOpposite) (if (colors.isDark) Color(0xFF3F2512) else Color(0xFFFFFBEB))
                        else (if (colors.isDark) EmeraldGlow.copy(alpha = 0.12f) else Color(0xFFECFDF5))
                    )
                    .border(
                        1.dp,
                        if (isTargetOpposite) (if (colors.isDark) Color(0xFFFF9800).copy(alpha = 0.6f) else Color(0xFFFBBF24))
                        else (if (colors.isDark) EmeraldGlow.copy(alpha = 0.4f) else Color(0xFFA7F3D0)),
                        RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = when {
                        conditionType == "BELOW" && isTargetOpposite ->
                            "⚠️ قیمت فعلی بازار (${PersianFormatters.formatCurrency(currentLivePrice)}) در حال حاضر کمتر از این عدد است. برای هشدار کاهش قیمت، لطفاً عددی کمتر یا مساوی قیمت لحظه‌ای تعیین فرمایید."
                        conditionType == "ABOVE" && isTargetOpposite ->
                            "⚠️ قیمت فعلی بازار (${PersianFormatters.formatCurrency(currentLivePrice)}) در حال حاضر بیشتر از این عدد است. برای هشدار افزایش قیمت، لطفاً عددی بالاتر یا مساوی قیمت لحظه‌ای تعیین فرمایید."
                        conditionType == "EXACT" && isTargetOpposite ->
                            "ℹ️ قیمت فعلی بازار دقیقاً همین مبلغ است. برای دریافت هشدار هنگام نوسان، تارگت متفاوتی را انتخاب کنید."
                        conditionType == "BELOW" ->
                            "✓ اعلان به محض افت قیمت به کمتر از ${PersianFormatters.formatCurrency(currentParsedTarget)} تومان ارسال خواهد شد."
                        conditionType == "ABOVE" ->
                            "✓ اعلان به محض رشد قیمت به بیشتر از ${PersianFormatters.formatCurrency(currentParsedTarget)} تومان ارسال خواهد شد."
                        else ->
                            "✓ اعلان به محض لمس دقیق قیمت ${PersianFormatters.formatCurrency(currentParsedTarget)} تومان ارسال خواهد شد."
                    },
                    color = if (isTargetOpposite) (if (colors.isDark) Color(0xFFFFCC80) else Color(0xFF92400E)) else (if (colors.isDark) Color(0xFFA7F3D0) else Color(0xFF065F46)),
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Step 4: Validity Duration
        Text(
            text = "۴. مدت اعتبار هشدار",
            color = colors.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                Pair("۲۴ ساعت", 24),
                Pair("۳ روز", 72),
                Pair("۱ هفته", 168),
                Pair("۱ ماه", 720),
                Pair("نامحدود", 0)
            ).forEach { (label, hours) ->
                val isSelected = validityHours == hours
                val presetBg = if (isSelected) {
                    if (colors.isDark) EmeraldGlow.copy(alpha = 0.2f)
                    else Color(0xFF059669).copy(alpha = 0.15f)
                } else colors.inputBackground

                val presetBorder = if (isSelected) {
                    if (colors.isDark) EmeraldGlow
                    else Color(0xFF059669)
                } else colors.inputBorder

                val presetTextColor = if (isSelected) {
                    if (colors.isDark) EmeraldGlow
                    else Color(0xFF022C22) // پررنگ‌تر در حالت لایت
                } else colors.textSecondary

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(presetBg)
                        .border(
                            1.dp,
                            presetBorder,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { validityHours = hours }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = presetTextColor,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) (if (!colors.isDark) FontWeight.Black else FontWeight.ExtraBold) else FontWeight.Normal
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Step 5: Optional Note
        GoldInputField(
            value = noteInput,
            onValueChange = { noteInput = it },
            label = "یادداشت اختصاصی (اختیاری)",
            trailingIcon = Icons.Default.Schedule,
            iconTint = colors.textSecondary,
            visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Text
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Submit Button
        ModernAlertActionButton(
            text = "ثبت و فعال‌سازی هشدار قیمت",
            icon = Icons.Default.NotificationsActive,
            onClick = {
                val parsedTarget = PersianFormatters.parseAmount(targetPriceInput)
                if (parsedTarget <= 0) {
                    Toast.makeText(context, "لطفاً قیمت هدف معتبری وارد کنید", Toast.LENGTH_SHORT).show()
                    return@ModernAlertActionButton
                }
                if (conditionType == "BELOW" && parsedTarget > currentLivePrice) {
                    Toast.makeText(context, "برای هشدار کاهش، قیمت هدف باید کمتر یا مساوی قیمت لحظه‌ای بازار باشد", Toast.LENGTH_LONG).show()
                    return@ModernAlertActionButton
                }
                if (conditionType == "ABOVE" && parsedTarget < currentLivePrice) {
                    Toast.makeText(context, "برای هشدار افزایش، قیمت هدف باید بیشتر یا مساوی قیمت لحظه‌ای بازار باشد", Toast.LENGTH_LONG).show()
                    return@ModernAlertActionButton
                }
                if (conditionType == "EXACT" && parsedTarget == currentLivePrice) {
                    Toast.makeText(context, "قیمت هدف هم‌اکنون دقیقاً برابر با قیمت لحظه‌ای بازار است", Toast.LENGTH_SHORT).show()
                    return@ModernAlertActionButton
                }
                if (!hasNotifPermission) {
                    onRequestPermission()
                }
                onAddAlert(
                    selectedSymbol.key,
                    selectedSymbol.title,
                    parsedTarget,
                    conditionType,
                    validityHours,
                    noteInput
                )
                Toast.makeText(context, "هشدار برای ${selectedSymbol.title} فعال شد", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(80.dp))
        Spacer(modifier = Modifier.navigationBarsPadding())
    }
}

@Composable
private fun ModernAlertActionButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = Icons.Default.NotificationsActive,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val buttonShape = RoundedCornerShape(16.dp)
    
    // Harmonious luxury gold & warm amber gradient perfectly aligned with app's gold theme
    val buttonGradient = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFFD97706), // Amber 600
            Color(0xFFF59E0B), // Gold Primary
            Color(0xFFFBBF24), // Gold Light
            Color(0xFFD97706)  // Amber 600
        )
    )

    Surface(
        onClick = onClick,
        modifier = modifier
            .height(54.dp)
            .shadow(
                elevation = 10.dp,
                shape = buttonShape,
                ambientColor = GoldPrimary.copy(alpha = 0.35f),
                spotColor = GoldLight.copy(alpha = 0.5f)
            ),
        shape = buttonShape,
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(buttonGradient)
                .border(
                    width = 1.dp,
                    color = Color(0xFFFEF3C7).copy(alpha = 0.65f),
                    shape = buttonShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 18.dp)
            ) {
                if (icon != null) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF78350F).copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Color(0xFF451A03), // Deep warm brown for high contrast on gold
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                Text(
                    text = text,
                    color = Color(0xFF451A03), // Deep obsidian-gold contrast color
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.2.sp
                )
            }
        }
    }
}
