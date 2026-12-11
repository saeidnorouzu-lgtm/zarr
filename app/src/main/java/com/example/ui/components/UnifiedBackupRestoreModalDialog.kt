package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.backup.DataBackupManager
import com.example.data.db.CustomerEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.launch

/**
 * دیالوگ جامع و شیک پشتیبان‌گیری و بازیابی اطلاعات
 * پشتیبان‌گیری یکپارچه از فاکتورها، مشتریان، اعتبارات، انبار، ذوب، چک‌ها، هشدارها و تنظیمات فروشگاه در یک فایل JSON
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedBackupRestoreModalDialog(
    viewModel: GoldCalculatorViewModel,
    allInvoices: List<SalesInvoiceEntity>,
    allCustomers: List<CustomerEntity>,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allInventory by viewModel.inventoryFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allCheques by viewModel.chequesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allMeltBatches by viewModel.meltBatchesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allCredits by viewModel.customerCreditsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allPriceAlerts by viewModel.priceAlertsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    fun hasBackupableData(bundle: GoldCalculatorViewModel.BackupDataBundle): Boolean {
        val hasSettingsData = bundle.storeSettings?.let {
            it.storeName.isNotBlank() ||
                it.storePhone.isNotBlank() ||
                it.storeAddress.isNotBlank() ||
                it.logoBase64.isNotBlank()
        } ?: false
        return bundle.customers.isNotEmpty() ||
            bundle.invoices.isNotEmpty() ||
            bundle.inventory.isNotEmpty() ||
            bundle.customerCredits.isNotEmpty() ||
            bundle.meltBatches.isNotEmpty() ||
            bundle.cheques.isNotEmpty() ||
            bundle.priceAlerts.isNotEmpty() ||
            hasSettingsData
    }

    var isProcessing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    // اطلاعات فایل انتخاب شده جهت بازیابی
    var parsedBackupPayload by remember { mutableStateOf<DataBackupManager.BackupPayload?>(null) }
    var replaceExistingData by remember { mutableStateOf(false) } // پیش‌فرض: ادغام (Merge)
    var parseError by remember { mutableStateOf<String?>(null) }

    // موقت برای ذخیره مستقیم
    var pendingExportJson by remember { mutableStateOf<String?>(null) }

    // Launcher برای ذخیره مستقیم فایل در حافظه (SAF CreateDocument)
    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null && pendingExportJson != null) {
            val success = DataBackupManager.writeBackupToUri(context, uri, pendingExportJson!!)
            if (success) {
                Toast.makeText(context, "فایل پشتیبان با موفقیت در دستگاه ذخیره شد", Toast.LENGTH_LONG).show()
                statusMessage = "فایل پشتیبان با موفقیت ذخیره شد."
            } else {
                Toast.makeText(context, "خطا در نوشتن فایل در حافظه", Toast.LENGTH_SHORT).show()
            }
            pendingExportJson = null
        }
    }

    // Launcher برای انتخاب و باز کردن فایل پشتیبان (SAF OpenDocument)
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isProcessing = true
            parseError = null
            parsedBackupPayload = null

            scope.launch {
                val jsonString = DataBackupManager.readBackupFromUri(context, uri)
                if (jsonString.isNullOrBlank()) {
                    parseError = "امکان خواندن محتوای فایل انتخابی وجود ندارد."
                    isProcessing = false
                    return@launch
                }

                val parseResult = DataBackupManager.parseBackupJson(jsonString)
                parseResult.onSuccess { payload ->
                    parsedBackupPayload = payload
                    parseError = null
                }.onFailure { ex ->
                    parseError = ex.localizedMessage ?: "فرمت فایل پشتیبان معتبر نیست."
                    parsedBackupPayload = null
                }
                isProcessing = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
                .clip(RoundedCornerShape(22.dp))
                .border(1.dp, colors.cardBorder, RoundedCornerShape(22.dp)),
            color = colors.cardElevated,
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
            ) {
                // هدر دیالوگ
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.cardBackground)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "بستن",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "پشتیبان‌گیری و بازیابی",
                                color = colors.textPrimary,
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "پشتیبان جامع انبار، فاکتور، مشتری، چک و ذوب",
                                color = GoldPrimary,
                                fontSize = 11.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(GoldPrimary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SettingsBackupRestore,
                                contentDescription = null,
                                tint = GoldPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(
                    color = colors.cardBorder,
                    thickness = 1.dp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )

                // محتوای اسکرول‌پذیر
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // کارت آمار وضعیت فعلی پایگاه داده
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.cardBackground)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                            .padding(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF10B981))
                                    )
                                    Text(
                                        text = "پایگاه داده آفلاین فعال",
                                        color = colors.textSecondary,
                                        fontSize = 11.5.sp
                                    )
                                }
                                Text(
                                    text = "آمار فعلی در حافظه برنامه",
                                    color = colors.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            HorizontalDivider(
                                color = colors.cardBorder.copy(alpha = 0.5f),
                                thickness = 0.8.dp
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // فاکتورها
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.cardElevated)
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.ReceiptLong,
                                            contentDescription = null,
                                            tint = GoldPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                            Text(
                                                text = "کل فاکتورها",
                                                color = colors.textSecondary,
                                                fontSize = 10.5.sp
                                            )
                                            Text(
                                                text = "${PersianFormatters.toPersianDigits(allInvoices.size.toString())} عدد",
                                                color = colors.textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                // مشتریان
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.cardElevated)
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.People,
                                            contentDescription = null,
                                            tint = Color(0xFF38BDF8),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                            Text(
                                                text = "دفترچه مشتریان",
                                                color = colors.textSecondary,
                                                fontSize = 10.5.sp
                                            )
                                            Text(
                                                text = "${PersianFormatters.toPersianDigits(allCustomers.size.toString())} نفر",
                                                color = colors.textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // انبار طلا
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.cardElevated)
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Inventory2,
                                            contentDescription = null,
                                            tint = Color(0xFF10B981),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                            Text(
                                                text = "پارت‌های انبار",
                                                color = colors.textSecondary,
                                                fontSize = 10.5.sp
                                            )
                                            Text(
                                                text = "${PersianFormatters.toPersianDigits(allInventory.size.toString())} قلم",
                                                color = colors.textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                // چک‌ها
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.cardElevated)
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.AccountBalanceWallet,
                                            contentDescription = null,
                                            tint = Color(0xFFF59E0B),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                            Text(
                                                text = "چک‌های ثبت‌شده",
                                                color = colors.textSecondary,
                                                fontSize = 10.5.sp
                                            )
                                            Text(
                                                text = "${PersianFormatters.toPersianDigits(allCheques.size.toString())} فقره",
                                                color = colors.textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            if (allCredits.isNotEmpty() || allMeltBatches.isNotEmpty() || allPriceAlerts.isNotEmpty()) {
                                val subStats = buildList {
                                    if (allCredits.isNotEmpty()) {
                                        add("اعتبارات: ${PersianFormatters.toPersianDigits(allCredits.size.toString())}")
                                    }
                                    if (allMeltBatches.isNotEmpty()) {
                                        add("اسناد ذوب: ${PersianFormatters.toPersianDigits(allMeltBatches.size.toString())}")
                                    }
                                    if (allPriceAlerts.isNotEmpty()) {
                                        add("هشدار قیمت: ${PersianFormatters.toPersianDigits(allPriceAlerts.size.toString())}")
                                    }
                                }.joinToString("   •   ")
                                Text(
                                    text = subStats,
                                    color = colors.textSecondary,
                                    fontSize = 10.5.sp,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }
                    }

                    // ==========================================
                    // بخش ۱: تهیه و خروجی فایل پشتیبان
                    // ==========================================
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.cardBackground)
                            .border(1.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(GoldPrimary.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.SaveAlt,
                                    contentDescription = null,
                                    tint = GoldPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Text(
                                text = "۱. تهیه فایل پشتیبان (خروجی جامع)",
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = "تمام فاکتورها، مشتریان، اعتبارات خرید، موجودی و پارت‌های انبار، اسناد ذوب و ری‌گیری، چک‌ها، هشدارهای قیمت و تنظیمات فروشگاه و چاپ لیبل در یک فایل واحد با فرمت استاندارد زرنگر (JSON) ذخیره می‌شوند.",
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 18.sp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // دکمه اشتراک‌گذاری و ارسال فایل پشتیبان
                            Button(
                                onClick = {
                                    scope.launch {
                                        isProcessing = true
                                        val dataBundle = viewModel.getAllDataForBackup()
                                        if (!hasBackupableData(dataBundle)) {
                                            Toast.makeText(context, "اطلاعاتی برای پشتیبان‌گیری وجود ندارد", Toast.LENGTH_SHORT).show()
                                            isProcessing = false
                                            return@launch
                                        }
                                        val json = DataBackupManager.createBackupJson(
                                            customers = dataBundle.customers,
                                            invoices = dataBundle.invoices,
                                            inventory = dataBundle.inventory,
                                            customerCredits = dataBundle.customerCredits,
                                            meltBatches = dataBundle.meltBatches,
                                            cheques = dataBundle.cheques,
                                            priceAlerts = dataBundle.priceAlerts,
                                            storeSettings = dataBundle.storeSettings
                                        )
                                        val file = DataBackupManager.createBackupFileForSharing(context, json)
                                        DataBackupManager.shareBackupFile(context, file)
                                        isProcessing = false
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("backup_share_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0284C7),
                                    contentColor = Color.White
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text("ارسال و اشتراک", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            // دکمه ذخیره مستقیم در حافظه گوشی
                            Button(
                                onClick = {
                                    scope.launch {
                                        isProcessing = true
                                        val dataBundle = viewModel.getAllDataForBackup()
                                        if (!hasBackupableData(dataBundle)) {
                                            Toast.makeText(context, "اطلاعاتی برای پشتیبان‌گیری وجود ندارد", Toast.LENGTH_SHORT).show()
                                            isProcessing = false
                                            return@launch
                                        }
                                        val json = DataBackupManager.createBackupJson(
                                            customers = dataBundle.customers,
                                            invoices = dataBundle.invoices,
                                            inventory = dataBundle.inventory,
                                            customerCredits = dataBundle.customerCredits,
                                            meltBatches = dataBundle.meltBatches,
                                            cheques = dataBundle.cheques,
                                            priceAlerts = dataBundle.priceAlerts,
                                            storeSettings = dataBundle.storeSettings
                                        )
                                        pendingExportJson = json
                                        val jalali = PersianFormatters.getShamsiDateDaysAgo(0)
                                        val defaultFileName = "پشتیبان_زرنگر_${jalali.year}${jalali.month.toString().padStart(2, '0')}${jalali.day.toString().padStart(2, '0')}.json"
                                        createDocumentLauncher.launch(defaultFileName)
                                        isProcessing = false
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("backup_save_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GoldPrimary,
                                    contentColor = Color.Black
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text("ذخیره در گوشی", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // ==========================================
                    // بخش ۲: ورودی و بازیابی از فایل پشتیبان
                    // ==========================================
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.cardBackground)
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF10B981).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = Color(0xFF10B981),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Text(
                                text = "۲. بازیابی اطلاعات از فایل پشتیبان (ورودی)",
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = "فایل پشتیبان زرنگر (.json) را انتخاب نمایید تا تمام اطلاعات (نسخه‌های جدید و قدیمی) با حفظ ارتباط بین بخش‌ها بازیابی شوند.",
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 18.sp
                        )

                        // دکمه انتخاب فایل
                        Button(
                            onClick = {
                                openDocumentLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("backup_pick_file_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (parsedBackupPayload != null) colors.cardElevated else Color(0xFF059669),
                                contentColor = if (parsedBackupPayload != null) colors.textPrimary else Color.White
                            ),
                            border = if (parsedBackupPayload != null) androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder) else null
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (parsedBackupPayload != null) Icons.Default.Check else Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = if (parsedBackupPayload != null) "تغییر یا انتخاب فایل دیگر" else "انتخاب فایل پشتیبان از حافظه",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // نمایش خطای فایل در صورت وجود
                        if (parseError != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFEF4444).copy(alpha = 0.15f))
                                    .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(20.dp))
                                Text(
                                    text = parseError!!,
                                    color = Color(0xFFEF4444),
                                    fontSize = 11.5.sp
                                )
                            }
                        }

                        // نمایش پیش‌نمایش فایل تایید شده
                        if (parsedBackupPayload != null) {
                            val payload = parsedBackupPayload!!
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                GoldPrimary.copy(alpha = 0.12f),
                                                Color(0xFF10B981).copy(alpha = 0.10f)
                                            )
                                        )
                                    )
                                    .border(1.dp, GoldPrimary.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                    .padding(12.dp),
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
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "فایل پشتیبان معتبر (نسخه ${PersianFormatters.toPersianDigits(payload.version.toString())})",
                                            color = Color(0xFF10B981),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "تاریخ: ${PersianFormatters.toPersianDigits(payload.createdAtShamsi)}",
                                        color = colors.textSecondary,
                                        fontSize = 10.5.sp
                                    )
                                }

                                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.8.dp)

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    @Composable
                                    fun PreviewStatBadge(label: String, highlight: Boolean = false) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    if (highlight) GoldPrimary.copy(alpha = 0.16f)
                                                    else colors.cardElevated.copy(alpha = 0.85f)
                                                )
                                                .border(
                                                    0.7.dp,
                                                    if (highlight) GoldPrimary.copy(alpha = 0.5f) else colors.cardBorder,
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (highlight) GoldPrimary else colors.textPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }

                                    PreviewStatBadge("مشتریان: ${PersianFormatters.toPersianDigits(payload.customers.size.toString())} نفر")
                                    PreviewStatBadge("فاکتورها: ${PersianFormatters.toPersianDigits(payload.invoices.size.toString())} عدد")
                                    if (payload.inventory.isNotEmpty()) {
                                        PreviewStatBadge("انبار: ${PersianFormatters.toPersianDigits(payload.inventory.size.toString())} قلم")
                                    }
                                    if (payload.customerCredits.isNotEmpty()) {
                                        PreviewStatBadge("اعتبارها: ${PersianFormatters.toPersianDigits(payload.customerCredits.size.toString())}", highlight = true)
                                    }
                                    if (payload.meltBatches.isNotEmpty()) {
                                        PreviewStatBadge("اسناد ذوب: ${PersianFormatters.toPersianDigits(payload.meltBatches.size.toString())}", highlight = true)
                                    }
                                    if (payload.cheques.isNotEmpty()) {
                                        PreviewStatBadge("چک‌ها: ${PersianFormatters.toPersianDigits(payload.cheques.size.toString())}")
                                    }
                                    if (payload.priceAlerts.isNotEmpty()) {
                                        PreviewStatBadge("هشدار قیمت: ${PersianFormatters.toPersianDigits(payload.priceAlerts.size.toString())}")
                                    }
                                    if (payload.storeSettings != null) {
                                        PreviewStatBadge("تنظیمات فروشگاه و لیبل", highlight = true)
                                    }
                                }

                                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.8.dp)

                                // انتخاب نحوه بازیابی: ادغام یا جایگزینی کامل
                                Text(
                                    text = "روش بازیابی را انتخاب کنید:",
                                    color = colors.textPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    // گزینه ۱: ادغام هوشمند
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { replaceExistingData = false }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = !replaceExistingData,
                                            onClick = { replaceExistingData = false },
                                            colors = RadioButtonDefaults.colors(selectedColor = GoldPrimary)
                                        )
                                        Column {
                                            Text(
                                                text = "ادغام با داده‌های فعلی (پیشنهادی)",
                                                color = colors.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "موارد جدید از جمله فاکتور، مشتری، انبار، ذوب، چک و اعتبار به داده‌های فعلی افزوده می‌شوند.",
                                                color = colors.textSecondary,
                                                fontSize = 10.5.sp
                                            )
                                        }
                                    }

                                    // گزینه ۲: جایگزینی کامل
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { replaceExistingData = true }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = replaceExistingData,
                                            onClick = { replaceExistingData = true },
                                            colors = RadioButtonDefaults.colors(selectedColor = Color(0xFFEF4444))
                                        )
                                        Column {
                                            Text(
                                                text = "جایگزینی کامل (پاکسازی و نوسازی)",
                                                color = if (replaceExistingData) Color(0xFFEF4444) else colors.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "کلیه داده‌های فعلی فروشگاه پاک شده و دقیقاً محتویات این فایل پشتیبان جایگزین می‌شوند.",
                                                color = colors.textSecondary,
                                                fontSize = 10.5.sp
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                // دکمه قطعی بازیابی
                                Button(
                                    onClick = {
                                        isProcessing = true
                                        viewModel.restoreBackup(
                                            payload = payload,
                                            replaceExisting = replaceExistingData
                                        ) { success, msg ->
                                            isProcessing = false
                                            if (success) {
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                onDismiss()
                                            } else {
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("backup_confirm_restore_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (replaceExistingData) Color(0xFFDC2626) else Color(0xFF059669),
                                        contentColor = Color.White
                                    ),
                                    enabled = !isProcessing
                                ) {
                                    if (isProcessing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                                            Text(
                                                text = if (replaceExistingData) "تأیید و جایگزینی کامل اطلاعات" else "تأیید و ادغام اطلاعات فایل پشتیبان",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // راهنمای استفاده و امنیت
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardBackground.copy(alpha = 0.6f))
                            .padding(10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp).padding(top = 2.dp)
                        )
                        Text(
                            text = "نکته امنیتی: فایل پشتیبان به صورت استاندارد ذخیره می‌شود. پیشنهاد می‌کنیم در فواصل زمانی منظم نسخه پشتیبان را در حافظه ابری (مانند گوگل درایو یا پیام‌رسان‌ها) برای خود ذخیره کنید.",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        }
    }
}
