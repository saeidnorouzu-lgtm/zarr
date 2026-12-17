package com.example.ui.components

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.barcode.ExternalBarcodeManager
import com.example.data.barcode.ExternalBarcodePrefix
import com.example.data.barcode.ExternalBarcodeSuffix
import com.example.ui.theme.LocalAppColors

/**
 * بخش تنظیمات «بارکدخوان خارجی» در SettingsBottomSheet:
 * - فعال‌سازی (پیش‌فرض خاموش) و نمایش وضعیت مسلح بودن پس از تست موفق
 * - نمایش نوع ارتباط پشتیبانی‌شده (Bluetooth / USB HID) بدون ادعای اتصال قطعی
 * - دکمه باز کردن تنظیمات بلوتوث اندروید + راهنمای اتصال و تنظیم Prefix/Suffix از دفترچه دستگاه
 * - انتخاب Prefix / Suffix و قفل اختیاری دستگاه ثبت‌شده
 * - محیط آزمایشی کاملاً ایزوله (بدون هیچ عملیات مالی، فاکتور یا دیتابیس)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExternalBarcodeSettingsSection(
    manager: ExternalBarcodeManager,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val uiStatus by manager.uiStatus.collectAsStateWithLifecycle()
    val config = uiStatus.config
    val isTestListening = uiStatus.isTestListening
    val lastTestResult = uiStatus.lastTestResult

    var showGuideExpanded by remember { mutableStateOf(false) }

    // اطمینان از خاموش شدن حالت تست هنگام خروج از صفحه تنظیمات
    DisposableEffect(manager) {
        onDispose {
            manager.setTestListening(false)
        }
    }

    val statusColor = when {
        config.isArmed -> Color(0xFF10B981)
        config.enabled -> Color(0xFFF59E0B)
        else -> colors.textSecondary
    }
    val statusText = when {
        config.isArmed -> "مسلح و آماده دریافت مستقیم (پیکربندی تأیید شده)"
        config.enabled -> "روشن اما نامسلح — برای فعال‌سازی اسکن مستقیم، ابتدا تست دریافت را انجام دهید"
        else -> "غیرفعال (حالت پیش‌فرض)"
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("external_barcode_settings_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
        border = BorderStroke(
            width = if (config.isArmed) 1.3.dp else 1.dp,
            color = if (config.isArmed) Color(0xFF10B981).copy(alpha = 0.5f) else colors.cardBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // سربرگ بخش و سوئیچ اصلی
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.goldAccent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = "بارکدخوان خارجی",
                            tint = colors.goldAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "بارکدخوان خارجی",
                            color = colors.textPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "فعال‌سازی بارکدخوان خارجی",
                            color = colors.textPrimary.copy(alpha = 0.9f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "دریافت مستقیم بارکد بدون باز کردن دوربین یا پنجره اسکن",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                Switch(
                    checked = config.enabled,
                    onCheckedChange = { manager.setEnabled(it) },
                    modifier = Modifier.testTag("external_barcode_enable_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = colors.primaryAccent,
                        uncheckedThumbColor = colors.textSecondary,
                        uncheckedTrackColor = colors.cardBorder
                    )
                )
            }

            // نوار وضعیت دقیق (تفکیک «مسلح بودن قابلیت» از «اتصال قطعی بلوتوث»)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(statusColor.copy(alpha = 0.11f))
                    .border(1.dp, statusColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("external_barcode_status_banner"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 16.sp
                )
            }

            // نوع ارتباط پشتیبانی‌شده
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.inputBackground)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bluetooth,
                        contentDescription = null,
                        tint = colors.primaryAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Icon(
                        imageVector = Icons.Default.Usb,
                        contentDescription = null,
                        tint = colors.goldAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "نوع ارتباط پشتیبانی‌شده",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
                Text(
                    text = "Bluetooth / USB HID",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = "این عنوان فقط نوع پروتکل پشتیبانی‌شده (کیبورد سخت‌افزاری HID) را نشان می‌دهد و بیانگر اتصال لحظه‌ای دستگاه نیست.",
                color = colors.textSecondary,
                fontSize = 10.5.sp,
                lineHeight = 15.sp
            )

            // دکمه باز کردن تنظیمات بلوتوث اندروید
            OutlinedButton(
                onClick = {
                    try {
                        val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        Toast.makeText(
                            context,
                            "تنظیمات بلوتوث در این دستگاه در دسترس نیست.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("external_barcode_bluetooth_settings_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.6f))
            ) {
                Icon(
                    imageVector = Icons.Default.Bluetooth,
                    contentDescription = null,
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "اتصال دستگاه در تنظیمات بلوتوث اندروید",
                    color = colors.primaryAccent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // راهنمای اتصال اولیه و تنظیم Prefix/Suffix در دفترچه بارکدخوان
            Surface(
                onClick = { showGuideExpanded = !showGuideExpanded },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("external_barcode_guide_toggle"),
                shape = RoundedCornerShape(10.dp),
                color = colors.inputBackground,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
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
                            Icon(
                                imageVector = Icons.Default.HelpOutline,
                                contentDescription = null,
                                tint = colors.goldAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "راهنمای اتصال و تنظیم Prefix / Suffix بارکدخوان",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Icon(
                            imageVector = if (showGuideExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (showGuideExpanded) "بستن راهنما" else "باز کردن راهنما",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (showGuideExpanded) {
                        Text(
                            text = "۱. بارکدخوان بی‌سیم را روشن کرده و مطابق دفترچه آن روی حالت Bluetooth HID (Keyboard Mode) قرار دهید.\n" +
                                "۲. از طریق تنظیمات بلوتوث اندروید دستگاه را جفت‌سازی (Pair) کنید.\n" +
                                "۳. از دفترچه رسمی همان مدل بارکدخوان، یک پیشوند غیرمتنی مانند ${config.prefix.shortLabel} (Prefix) و پسوند ${config.suffix.shortLabel} (Suffix) را تنظیم کرده و زبان خروجی را روی English (US) بگذارید.\n" +
                                "۴. برای سازگاری با مدل‌های مختلف، زرنگار بارکد تنظیمات عمومی یا جعلی تولید نمی‌کند؛ لطفاً فقط از دفترچه رسمی دستگاه خود استفاده کنید.\n" +
                                "۵. اگر دستگاه شما از Prefix پشتیبانی نمی‌کند، همچنان می‌توانید از پنجره «ورود دستی یا بارکدخوان فیزیکی» در دکمه اسکن استفاده کنید.\n" +
                                "۶. نکته فنی HID: خاموش کردن دریافت مستقیم در زرنگار، اتصال بلوتوث کیبورد HID را قطع نمی‌کند؛ در صفحات رمز عبور، ورودی دستگاه ثبت‌شده و فریم‌های پیشونددار برای ایمنی مهار می‌شوند.",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))

            // بخش انتخاب Prefix و Suffix
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "تنظیم پیشوند (Prefix) تفکیک اسکن از تایپ عادی:",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExternalBarcodePrefix.entries.forEach { prefixOption ->
                        val isSelected = config.prefix == prefixOption
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) colors.primaryAccent.copy(alpha = 0.16f)
                                    else colors.inputBackground
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) colors.primaryAccent else colors.cardBorder,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { manager.setPrefix(prefixOption) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("external_barcode_prefix_${prefixOption.prefKey}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = prefixOption.shortLabel + if (prefixOption == ExternalBarcodePrefix.F9) " ★" else "",
                                color = if (isSelected) colors.primaryAccent else colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "تنظیم پسوند پایان بارکد (Suffix):",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExternalBarcodeSuffix.entries.forEach { suffixOption ->
                        val isSelected = config.suffix == suffixOption
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) colors.primaryAccent.copy(alpha = 0.16f)
                                    else colors.inputBackground
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) colors.primaryAccent else colors.cardBorder,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { manager.setSuffix(suffixOption) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("external_barcode_suffix_${suffixOption.prefKey}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = suffixOption.displayLabel,
                                color = if (isSelected) colors.primaryAccent else colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // نمایش دستگاه ثبت‌شده (در صورت شناسایی معتبر توسط Android InputDevice)
            if (config.hasRegisteredDevice) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.inputBackground)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "دستگاه ثبت‌شده",
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                            Text(
                                text = config.registeredDeviceName ?: "بارکدخوان HID ثبت‌شده",
                                color = colors.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        TextButton(
                            onClick = { manager.clearRegisteredDevice() },
                            modifier = Modifier.testTag("external_barcode_clear_device_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "حذف دستگاه ثبت‌شده",
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "حذف",
                                color = Color(0xFFEF4444),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "پذیرش اسکن مستقیم فقط از دستگاه ثبت‌شده",
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = config.requireRegisteredDevice,
                            onCheckedChange = { manager.setRequireRegisteredDevice(it) },
                            modifier = Modifier.testTag("external_barcode_require_device_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = colors.primaryAccent,
                                uncheckedThumbColor = colors.textSecondary,
                                uncheckedTrackColor = colors.cardBorder
                            )
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))

            // بخش آزمایش و تأیید دریافت بارکد (کاملاً ایزوله، بدون جستجوی مالی یا تغییر انبار)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Science,
                        contentDescription = null,
                        tint = colors.goldAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "تست و تأیید دریافت بارکد (محیط آزمایشی)",
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "برای مسلح شدن اسکن مستقیم، دکمه زیر را بزنید و یک بارکد نمونه اسکن کنید. در این حالت هیچ جستجوی مالی، تغییر فاکتور یا تغییر موجودی انجام نمی‌شود.",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )

                Button(
                    onClick = { manager.setTestListening(!isTestListening) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("external_barcode_test_toggle_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isTestListening) Color(0xFFF59E0B) else colors.goldAccent,
                        contentColor = Color.Black
                    )
                ) {
                    Text(
                        text = if (isTestListening) "در حال انتظار برای اسکن... (توقف تست)" else "شروع تست دریافت بارکد",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (isTestListening) {
                    Text(
                        text = "محیط آزمایش فعال است: اکنون بارکد نمونه را با بارکدخوان (${config.prefix.shortLabel} + بارکد + ${config.suffix.shortLabel}) اسکن کنید.",
                        color = Color(0xFFF59E0B),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("external_barcode_test_active_hint")
                    )
                }

                if (lastTestResult != null) {
                    val resultBorderColor = if (lastTestResult.success) Color(0xFF10B981) else Color(0xFFEF4444)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(resultBorderColor.copy(alpha = 0.09f))
                            .border(1.dp, resultBorderColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(12.dp)
                            .testTag("external_barcode_test_result_card"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (lastTestResult.success) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = resultBorderColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when {
                                    lastTestResult.success && lastTestResult.isHardwareDeviceRegistered ->
                                        "دریافت موفق (دستگاه سخت‌افزاری ثبت و مسلح شد)"
                                    lastTestResult.prefixValid && lastTestResult.suffixValid && !lastTestResult.isHardwareDeviceRegistered ->
                                        "پیشوند/پسوند معتبر، اما دستگاه سخت‌افزاری ثبت نشد"
                                    else -> "دریافت ناموفق"
                                },
                                color = resultBorderColor,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = "آخرین بارکد دریافتی: ${lastTestResult.barcode.ifBlank { "—" }}",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "پیشوند (${config.prefix.shortLabel}): ${if (lastTestResult.prefixValid) "معتبر" else "نامعتبر / دریافت نشد"}   •   پسوند (${config.suffix.shortLabel}): ${if (lastTestResult.suffixValid) "معتبر" else "نامعتبر / دریافت نشد"}",
                            color = colors.textPrimary,
                            fontSize = 11.5.sp
                        )
                        if (!lastTestResult.deviceName.isNullOrBlank()) {
                            Text(
                                text = "دستگاه ورودی: ${lastTestResult.deviceName}",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                        Text(
                            text = lastTestResult.guidanceMessage,
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}
