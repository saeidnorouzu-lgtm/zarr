package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.backup.ZipBackupManager
import com.example.data.db.CustomerEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * دیالوگ جامع پشتیبان‌گیری و بازیابی اطلاعات زرنگار:
 * - تهیه فایل پشتیبان یکپارچه ZIP شامل backup.json، manifest.json (با SHA-256) و تصاویر کالاهای انبار
 * - بازیابی امن از هر دو فرمت ZIP جدید و JSON قدیمی با Staging، اعتبارسنجی کامل و نمایش پیشرفت
 * - نمایش تعداد تصاویر یکتا، حجم تقریبی، هشدار کمبود فضای ذخیره‌سازی و امکان لغو امن عملیات
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedBackupRestoreModalDialog(
    viewModel: GoldCalculatorViewModel,
    allInvoices: List<SalesInvoiceEntity>,
    allCustomers: List<CustomerEntity>,
    onDismiss: () -> Unit,
    initialInspectedBackup: ZipBackupManager.InspectedBackup? = null,
    initialSelectedBackupUri: android.net.Uri? = null,
    invoiceCountOverride: Int? = null
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allInventory by viewModel.inventoryFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allCheques by viewModel.chequesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allMeltBatches by viewModel.meltBatchesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allCredits by viewModel.customerCreditsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allPriceAlerts by viewModel.priceAlertsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var backupEstimate by remember { mutableStateOf<ZipBackupManager.BackupEstimate?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var isCancelling by remember { mutableStateOf(false) }
    var progressState by remember { mutableStateOf<ZipBackupManager.BackupProgress?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var activeOperationKind by remember { mutableStateOf<String?>(null) }
    var restorePhase by remember { mutableStateOf<GoldCalculatorViewModel.RestorePhase?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var pendingMissingImagesConfirm by remember { mutableStateOf<PendingMissingImagesExport?>(null) }

    // اطلاعات فایل انتخاب‌شده جهت بازیابی (ZIP جدید یا JSON قدیمی)
    var inspectedBackup by remember { mutableStateOf<ZipBackupManager.InspectedBackup?>(initialInspectedBackup) }
    var selectedBackupUri by remember { mutableStateOf<android.net.Uri?>(initialSelectedBackupUri) }
    var replaceExistingData by remember { mutableStateOf(false) } // پیش‌فرض: ادغام (Merge)
    var parseError by remember { mutableStateOf<String?>(null) }

    val isBusy = isProcessing || isCancelling

    val effectiveInvoiceCount = invoiceCountOverride ?: allInvoices.size
    LaunchedEffect(allInventory.size, effectiveInvoiceCount, allCredits.size) {
        backupEstimate = runCatching { viewModel.estimateCurrentBackup() }.getOrNull()
    }

    // پاکسازی Staging و مسدودسازی اسکن مستقیم بارکدخوان در زمان بکاپ/بازیابی
    DisposableEffect(Unit) {
        viewModel.onBackupRestoreVisibilityChanged(true)
        onDispose {
            viewModel.onBackupRestoreVisibilityChanged(false)
            activeJob?.cancel()
            if (activeOperationKind != "restore") {
                inspectedBackup?.cleanupStaging()
            }
        }
    }

    fun clearPreviousInspected(clearUri: Boolean = true) {
        inspectedBackup?.cleanupStaging()
        inspectedBackup = null
        if (clearUri) {
            selectedBackupUri = null
        }
    }

    fun cancelActiveOperation() {
        val jobToCancel = activeJob ?: return
        if (isCancelling) return
        isCancelling = true
        progressState = (progressState ?: ZipBackupManager.BackupProgress("", 0)).copy(
            stage = "در حال لغو امن و انتظار برای توقف کامل عملیات..."
        )
        scope.launch {
            val phaseSnapshot = restorePhase
            val kindSnapshot = activeOperationKind
            jobToCancel.cancel()
            runCatching { jobToCancel.join() }
            if (activeJob == jobToCancel) {
                activeJob = null
                isProcessing = false
                isCancelling = false
                progressState = null
                restorePhase = null
                activeOperationKind = null
            }
            if (statusMessage.isNullOrBlank()) {
                statusMessage = when {
                    kindSnapshot == "restore" && phaseSnapshot == GoldCalculatorViewModel.RestorePhase.AFTER_COMMIT ->
                        "✅ بازیابی اصلی اطلاعات و تصاویر با موفقیت ثبت شد، اما عملیات جانبی پس از بازیابی لغو شد."
                    kindSnapshot == "restore" ->
                        "عملیات بازیابی پیش از ثبت نهایی لغو شد؛ داده‌ها و تصاویر فعلی بدون تغییر باقی ماندند."
                    else ->
                        "عملیات به‌صورت امن لغو شد و داده‌های فعلی بدون تغییر باقی ماندند."
                }
            }
        }
    }

    fun startRestore() {
        val currentInspected = inspectedBackup ?: return
        if (isBusy) return
        statusMessage = null
        parseError = null
        isProcessing = true
        activeOperationKind = "restore"
        restorePhase = GoldCalculatorViewModel.RestorePhase.BEFORE_COMMIT
        progressState = ZipBackupManager.BackupProgress("در حال آغاز بازیابی ایمن اطلاعات...", 5)

        val controllerJob = scope.launch {
            var effectiveInspected: ZipBackupManager.InspectedBackup = currentInspected
            var restoreOutcome: Pair<Boolean, String>? = null
            var innerRestoreJob: Job? = null
            try {
                // در صورت حذف Staging پس از شکست یا لغو قبلی، پیش از تلاش مجدد فایل پشتیبان را دوباره استخراج و اعتبارسنجی کن
                if (!effectiveInspected.hasIntactStaging()) {
                    val sourceUri = selectedBackupUri
                    if (sourceUri == null) {
                        val err = "فایل موقت بازیابی حذف شده است؛ لطفاً فایل پشتیبان را دوباره انتخاب نمایید."
                        parseError = err
                        statusMessage = err
                        inspectedBackup = null
                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                        return@launch
                    }
                    progressState = ZipBackupManager.BackupProgress(
                        "در حال استخراج و اعتبارسنجی مجدد فایل پشتیبان...",
                        5
                    )
                    val reInspectResult = ZipBackupManager.inspectBackupUri(
                        context = context,
                        uri = sourceUri,
                        onProgress = { p -> progressState = p }
                    )
                    val refreshed = reInspectResult.getOrElse { ex ->
                        if (ex is CancellationException) throw ex
                        val err = ex.localizedMessage ?: "اعتبارسنجی مجدد فایل پشتیبان ناموفق بود؛ لطفاً فایل را دوباره انتخاب کنید."
                        parseError = err
                        statusMessage = err
                        inspectedBackup = null
                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                        return@launch
                    }
                    effectiveInspected = refreshed
                    inspectedBackup = refreshed
                }

                // onComplete صرفاً نتیجه نهایی را ثبت می‌کند و رابط کاربری را پیش از پایان واقعی Job آزاد نمی‌کند
                val launchedJob = viewModel.restoreInspectedBackup(
                    inspected = effectiveInspected,
                    replaceExisting = replaceExistingData,
                    onProgress = { p -> progressState = p },
                    onPhaseChange = { phase -> restorePhase = phase }
                ) { success, msg ->
                    restoreOutcome = success to msg
                }
                innerRestoreJob = launchedJob
                launchedJob.join()
            } catch (ce: CancellationException) {
                withContext(NonCancellable) {
                    innerRestoreJob?.let { child ->
                        child.cancel()
                        runCatching { child.join() }
                    }
                }
                throw ce
            } finally {
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    innerRestoreJob?.let { child ->
                        if (child.isActive) {
                            runCatching { child.join() }
                        }
                    }
                    val outcome = restoreOutcome
                    if (outcome != null) {
                        val (success, msg) = outcome
                        if (success) {
                            statusMessage = msg
                            parseError = null
                            inspectedBackup = null
                            selectedBackupUri = null
                        } else {
                            statusMessage = null
                            parseError = msg
                            val isIntegrityOrMissingError =
                                msg.contains("SHA-256") ||
                                    msg.contains("دستکاری") ||
                                    msg.contains("همخوانی ندارد") ||
                                    msg.contains("حذف شده") ||
                                    msg.contains("نامعتبر است")
                            if (selectedBackupUri == null || isIntegrityOrMissingError) {
                                inspectedBackup = null
                                selectedBackupUri = null
                            }
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        isProcessing = false
                        isCancelling = false
                        progressState = null
                        restorePhase = null
                        activeOperationKind = null
                        activeJob = null
                        if (success && !msg.contains("لغو شد")) {
                            onDismiss()
                        }
                    } else {
                        isProcessing = false
                        isCancelling = false
                        progressState = null
                        restorePhase = null
                        activeOperationKind = null
                        activeJob = null
                    }
                }
            }
        }
        activeJob = controllerJob
    }

    fun runExportToUri(uri: android.net.Uri, allowIncompleteBackup: Boolean) {
        if (isBusy) return
        statusMessage = null
        isProcessing = true
        activeOperationKind = "export"
        progressState = ZipBackupManager.BackupProgress("در حال آماده‌سازی Snapshot پشتیبان...", 5)

        activeJob = scope.launch {
            var tempZipFile: java.io.File? = null
            try {
                if (!viewModel.hasBackupableData()) {
                    Toast.makeText(context, "اطلاعاتی برای پشتیبان‌گیری وجود ندارد", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val result = viewModel.exportZipBackupToFile(
                    allowIncompleteBackup = allowIncompleteBackup,
                    onProgress = { p ->
                        progressState = p.copy(percent = (p.percent * 85) / 100)
                    }
                )
                tempZipFile = result.zipFile
                val copied = ZipBackupManager.streamFileToUri(
                    context = context,
                    sourceFile = result.zipFile,
                    destUri = uri,
                    onProgress = { p ->
                        val mapped = 85 + (p.percent * 15) / 100
                        progressState = p.copy(percent = mapped.coerceIn(85, 100))
                    }
                )
                if (copied) {
                    val imgInfo = if (result.manifest.images.isNotEmpty()) {
                        " همراه با ${PersianFormatters.toPersianDigits(result.manifest.images.size.toString())} تصویر"
                    } else ""
                    val missingInfo = if (result.missingLocalImagesCount > 0) {
                        " (بکاپ ناقص: ${PersianFormatters.toPersianDigits(result.missingLocalImagesCount.toString())} تصویر گم‌شده)"
                    } else ""
                    val msg = "فایل پشتیبان ZIP$imgInfo$missingInfo (${ZipBackupManager.formatBytesPersian(result.totalZipBytes)}) با موفقیت ذخیره شد."
                    statusMessage = msg
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                } else {
                    statusMessage = "خطا در نوشتن فایل پشتیبان در مسیر انتخابی."
                    Toast.makeText(context, statusMessage, Toast.LENGTH_SHORT).show()
                }
            } catch (_: CancellationException) {
                statusMessage = "تهیه فایل پشتیبان به‌صورت امن لغو شد."
            } catch (ex: ZipBackupManager.MissingBackupImagesException) {
                pendingMissingImagesConfirm = PendingMissingImagesExport(
                    isShare = false,
                    destUri = uri,
                    missingCount = ex.missingCount
                )
            } catch (ex: Exception) {
                val err = ex.localizedMessage ?: "خطا در تهیه فایل پشتیبان ZIP"
                statusMessage = err
                Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            } finally {
                runCatching { tempZipFile?.delete() }
                isProcessing = false
                isCancelling = false
                progressState = null
                activeOperationKind = null
                activeJob = null
            }
        }
    }

    fun runShareExport(allowIncompleteBackup: Boolean) {
        if (isBusy) return
        statusMessage = null
        isProcessing = true
        activeOperationKind = "export"
        progressState = ZipBackupManager.BackupProgress("در حال آماده‌سازی Snapshot پشتیبان...", 5)

        activeJob = scope.launch {
            try {
                if (!viewModel.hasBackupableData()) {
                    Toast.makeText(context, "اطلاعاتی برای پشتیبان‌گیری وجود ندارد", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val result = viewModel.exportZipBackupToFile(
                    allowIncompleteBackup = allowIncompleteBackup,
                    onProgress = { p -> progressState = p }
                )
                ZipBackupManager.shareZipBackupFile(context, result.zipFile)
                val missingInfo = if (result.missingLocalImagesCount > 0) {
                    " (بکاپ ناقص: ${PersianFormatters.toPersianDigits(result.missingLocalImagesCount.toString())} تصویر گم‌شده)"
                } else ""
                statusMessage = "فایل پشتیبان ZIP$missingInfo (${ZipBackupManager.formatBytesPersian(result.totalZipBytes)}) آماده اشتراک‌گذاری شد."
            } catch (_: CancellationException) {
                statusMessage = "تهیه فایل پشتیبان لغو شد."
            } catch (ex: ZipBackupManager.MissingBackupImagesException) {
                pendingMissingImagesConfirm = PendingMissingImagesExport(
                    isShare = true,
                    destUri = null,
                    missingCount = ex.missingCount
                )
            } catch (ex: Exception) {
                val err = ex.localizedMessage ?: "خطا در تهیه فایل پشتیبان ZIP"
                statusMessage = err
                Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            } finally {
                isProcessing = false
                isCancelling = false
                progressState = null
                activeOperationKind = null
                activeJob = null
            }
        }
    }

    // Launcher برای ذخیره مستقیم فایل ZIP در حافظه (SAF CreateDocument)
    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null || isBusy) return@rememberLauncherForActivityResult
        runExportToUri(uri = uri, allowIncompleteBackup = false)
    }

    // Launcher برای انتخاب و باز کردن فایل پشتیبان (ZIP یا JSON قدیمی)
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null || isBusy) return@rememberLauncherForActivityResult
        clearPreviousInspected(clearUri = false)
        selectedBackupUri = uri
        isProcessing = true
        activeOperationKind = "inspect"
        parseError = null
        statusMessage = null
        progressState = ZipBackupManager.BackupProgress("در حال خواندن و بررسی صحت فایل پشتیبان...", 10)

        activeJob = scope.launch {
            try {
                val inspectResult = ZipBackupManager.inspectBackupUri(
                    context = context,
                    uri = uri,
                    onProgress = { p -> progressState = p }
                )
                inspectResult.onSuccess { inspected ->
                    inspectedBackup = inspected
                    parseError = null
                }.onFailure { ex ->
                    if (ex is CancellationException) throw ex
                    parseError = ex.localizedMessage ?: "فرمت یا صحت فایل پشتیبان معتبر نیست."
                    inspectedBackup = null
                }
            } catch (_: CancellationException) {
                statusMessage = "بررسی فایل پشتیبان لغو شد."
            } finally {
                isProcessing = false
                isCancelling = false
                progressState = null
                activeOperationKind = null
                activeJob = null
            }
        }
    }

    Dialog(
        onDismissRequest = {
            if (!isBusy) {
                clearPreviousInspected()
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = !isBusy
        )
    ) {
        ExternalBarcodeDialogWindowHook(enabled = true)
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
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
                        onClick = {
                            if (!isBusy) {
                                clearPreviousInspected()
                                onDismiss()
                            }
                        },
                        enabled = !isBusy,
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
                                text = "پشتیبان‌گیری و بازیابی جامع",
                                color = colors.textPrimary,
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "بسته ZIP شامل کل داده‌ها و تصاویر انبار",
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

                // کارت پیشرفت عملیات با دکمه لغو امن و انتظار برای پایان واقعی
                if (isBusy && progressState != null) {
                    val prog = progressState!!
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(GoldPrimary.copy(alpha = 0.12f))
                            .border(1.dp, GoldPrimary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${PersianFormatters.toPersianDigits(prog.percent.toString())}٪",
                                color = GoldPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = prog.stage,
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (prog.percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = GoldPrimary,
                            trackColor = colors.cardBorder
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { cancelActiveOperation() },
                                enabled = !isCancelling,
                                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .height(36.dp)
                                    .testTag("backup_cancel_button")
                            ) {
                                if (isCancelling) {
                                    CircularProgressIndicator(
                                        color = Color(0xFFEF4444),
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Cancel,
                                        contentDescription = "لغو عملیات",
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(
                                    text = if (isCancelling) "در حال توقف امن..." else "لغو امن عملیات",
                                    color = Color(0xFFEF4444),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (prog.totalCount > 0) {
                                Text(
                                    text = "${PersianFormatters.toPersianDigits(prog.processedCount.toString())} از ${PersianFormatters.toPersianDigits(prog.totalCount.toString())}",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                // پیام وضعیت عملیات قبلی
                if (!statusMessage.isNullOrBlank() && !isBusy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF10B981).copy(alpha = 0.14f))
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = statusMessage!!,
                            color = colors.textPrimary,
                            fontSize = 11.5.sp
                        )
                    }
                }

                // محتوای اسکرول‌پذیر
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // کارت آمار وضعیت فعلی پایگاه داده و تصاویر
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
                                        text = "ذخیره‌سازی ۱۰۰٪ محلی و آفلاین",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp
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
                                            Text("کل فاکتورها", color = colors.textSecondary, fontSize = 10.5.sp)
                                            Text(
                                                "${PersianFormatters.toPersianDigits(effectiveInvoiceCount.toString())} عدد",
                                                color = colors.textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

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
                                            Text("دفترچه مشتریان", color = colors.textSecondary, fontSize = 10.5.sp)
                                            Text(
                                                "${PersianFormatters.toPersianDigits(allCustomers.size.toString())} نفر",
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
                                            Text("پارت‌های انبار", color = colors.textSecondary, fontSize = 10.5.sp)
                                            Text(
                                                "${PersianFormatters.toPersianDigits(allInventory.size.toString())} قلم",
                                                color = colors.textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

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
                                            Text("چک‌های ثبت‌شده", color = colors.textSecondary, fontSize = 10.5.sp)
                                            Text(
                                                "${PersianFormatters.toPersianDigits(allCheques.size.toString())} فقره",
                                                color = colors.textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            // نمایش تعداد تصاویر یکتا و حجم تقریبی پشتیبان ZIP
                            backupEstimate?.let { est ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(GoldPrimary.copy(alpha = 0.08f))
                                        .border(0.8.dp, GoldPrimary.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PhotoLibrary,
                                            contentDescription = null,
                                            tint = GoldPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "تصاویر یکتا: ${PersianFormatters.toPersianDigits(est.uniqueImagesCount.toString())} فایل",
                                            color = colors.textPrimary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = "حجم تقریبی: ${ZipBackupManager.formatBytesPersian(est.estimatedTotalBytes)}",
                                        color = GoldPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                if (est.missingLocalImagesCount > 0) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFFF59E0B).copy(alpha = 0.14f))
                                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = Color(0xFFF59E0B),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "هشدار: ${PersianFormatters.toPersianDigits(est.missingLocalImagesCount.toString())} تصویر ارجاع‌شده روی حافظه دستگاه یافت نشد. پیش از ساخت بکاپ ناقص از شما تأیید گرفته می‌شود.",
                                            color = colors.textPrimary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }

                                if (!est.hasEnoughSpace) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFFEF4444).copy(alpha = 0.14f))
                                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = Color(0xFFEF4444),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "هشدار کمبود فضا: فضای آزاد دستگاه (${ZipBackupManager.formatBytesPersian(est.availableStorageBytes)}) ممکن است برای ساخت فایل پشتیبان کافی نباشد.",
                                            color = Color(0xFFEF4444),
                                            fontSize = 11.sp
                                        )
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
                    // بخش ۱: تهیه و خروجی فایل پشتیبان ZIP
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
                                    Icons.Default.FolderZip,
                                    contentDescription = null,
                                    tint = GoldPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Text(
                                text = "۱. تهیه فایل پشتیبان جامع (ZIP)",
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = "تمام فاکتورها، مشتریان، اعتبارات، انبار، ذوب، چک‌ها، هشدارها، تنظیمات فروشگاه و تصاویر اصلی کالاها (بدون تکرار فایل‌های مشترک و همراه با کد اعتبارسنجی SHA-256) در یک فایل استاندارد ZIP ذخیره می‌شوند.",
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 18.sp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // دکمه اشتراک‌گذاری و ارسال فایل پشتیبان ZIP
                            Button(
                                onClick = { runShareExport(allowIncompleteBackup = false) },
                                enabled = !isBusy,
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

                            // دکمه ذخیره مستقیم فایل ZIP در حافظه گوشی
                            Button(
                                onClick = {
                                    if (isBusy) return@Button
                                    scope.launch {
                                        if (!viewModel.hasBackupableData()) {
                                            Toast.makeText(context, "اطلاعاتی برای پشتیبان‌گیری وجود ندارد", Toast.LENGTH_SHORT).show()
                                            return@launch
                                        }
                                        val jalali = PersianFormatters.getShamsiDateDaysAgo(0)
                                        val defaultFileName =
                                            "پشتیبان_زرنگر_${jalali.year}${jalali.month.toString().padStart(2, '0')}${jalali.day.toString().padStart(2, '0')}.zip"
                                        createDocumentLauncher.launch(defaultFileName)
                                    }
                                },
                                enabled = !isBusy,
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
                    // بخش ۲: ورودی و بازیابی از فایل پشتیبان (ZIP یا JSON قدیمی)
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
                            text = "فایل پشتیبان جامع (.zip) یا فایل پشتیبان قدیمی (.json) را انتخاب نمایید. تمام ساختار، داده‌های مالی و سلامت تصاویر پیش از ثبت نهایی بررسی می‌شوند.",
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 18.sp
                        )

                        // دکمه انتخاب فایل
                        Button(
                            onClick = {
                                openDocumentLauncher.launch(
                                    arrayOf(
                                        "application/zip",
                                        "application/x-zip-compressed",
                                        "application/json",
                                        "application/octet-stream",
                                        "text/*",
                                        "*/*"
                                    )
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("backup_pick_file_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (inspectedBackup != null) colors.cardElevated else Color(0xFF059669),
                                contentColor = if (inspectedBackup != null) colors.textPrimary else Color.White
                            ),
                            border = if (inspectedBackup != null) BorderStroke(1.dp, colors.cardBorder) else null
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (inspectedBackup != null) Icons.Default.Check else Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = if (inspectedBackup != null) "تغییر یا انتخاب فایل دیگر" else "انتخاب فایل پشتیبان (ZIP یا JSON)",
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
                        if (inspectedBackup != null) {
                            val inspected = inspectedBackup!!
                            val summary = inspected.summary
                            val zipInspect = inspected as? ZipBackupManager.InspectedBackup.ZipBackup
                            val legacyInspect = inspected as? ZipBackupManager.InspectedBackup.LegacyJsonBackup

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
                                            text = if (zipInspect != null) {
                                                "بکاپ جامع ZIP معتبر (نسخه ${PersianFormatters.toPersianDigits(zipInspect.manifest.formatVersion.toString())})"
                                            } else {
                                                "بکاپ قدیمی JSON معتبر (نسخه ${PersianFormatters.toPersianDigits(summary.version.toString())})"
                                            },
                                            color = Color(0xFF10B981),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "تاریخ: ${PersianFormatters.toPersianDigits(summary.createdAtShamsi)}",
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

                                    PreviewStatBadge("مشتریان: ${PersianFormatters.toPersianDigits(summary.customersCount.toString())} نفر")
                                    PreviewStatBadge("فاکتورها: ${PersianFormatters.toPersianDigits(summary.invoicesCount.toString())} عدد")
                                    if (summary.inventoryCount > 0) {
                                        PreviewStatBadge("انبار: ${PersianFormatters.toPersianDigits(summary.inventoryCount.toString())} قلم")
                                    }
                                    if (zipInspect != null) {
                                        PreviewStatBadge(
                                            "تصاویر تاییدشده: ${PersianFormatters.toPersianDigits(zipInspect.manifest.images.size.toString())} فایل",
                                            highlight = true
                                        )
                                        if (zipInspect.missingImagesCount > 0) {
                                            PreviewStatBadge(
                                                "تصاویر گم‌شده: ${PersianFormatters.toPersianDigits(zipInspect.missingImagesCount.toString())} فایل"
                                            )
                                        }
                                    }
                                    if (summary.customerCreditsCount > 0) {
                                        PreviewStatBadge("اعتبارها: ${PersianFormatters.toPersianDigits(summary.customerCreditsCount.toString())}", highlight = true)
                                    }
                                    if (summary.meltBatchesCount > 0) {
                                        PreviewStatBadge("اسناد ذوب: ${PersianFormatters.toPersianDigits(summary.meltBatchesCount.toString())}", highlight = true)
                                    }
                                    if (summary.chequesCount > 0) {
                                        PreviewStatBadge("چک‌ها: ${PersianFormatters.toPersianDigits(summary.chequesCount.toString())}")
                                    }
                                    if (summary.priceAlertsCount > 0) {
                                        PreviewStatBadge("هشدار قیمت: ${PersianFormatters.toPersianDigits(summary.priceAlertsCount.toString())}")
                                    }
                                    if (summary.inventoryPartEventsCount > 0) {
                                        PreviewStatBadge("تاریخچه انبار: ${PersianFormatters.toPersianDigits(summary.inventoryPartEventsCount.toString())} رویداد")
                                    }
                                    if (summary.storeSettings != null) {
                                        PreviewStatBadge("تنظیمات فروشگاه و لیبل", highlight = true)
                                    }
                                }

                                // هشدار واضح برای فایل پشتیبان ZIP ناقص (دارای تصاویر گم‌شده ثبت‌شده در manifest.json)
                                if (zipInspect != null && zipInspect.missingImagesCount > 0) {
                                    val missingCountFa = PersianFormatters.toPersianDigits(
                                        zipInspect.missingImagesCount.toString()
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .semantics(mergeDescendants = true) {}
                                            .testTag("restore_incomplete_zip_warning")
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFFF59E0B).copy(alpha = 0.16f))
                                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                            .padding(9.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = Color(0xFFF59E0B),
                                            modifier = Modifier.size(18.dp).padding(top = 1.dp)
                                        )
                                        Text(
                                            text = "هشدار بکاپ ناقص: در این فایل پشتیبان ZIP تعداد $missingCountFa تصویر کالا وجود ندارد (هنگام پشتیبان‌گیری گم شده یا خراب بوده‌اند). تمام اطلاعات مالی و متنی بازیابی می‌شوند، اما کالاهای مرتبط بدون این تصاویر نمایش داده خواهند شد.",
                                            color = colors.textPrimary,
                                            fontSize = 10.5.sp,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }

                                // اطلاع‌رسانی شفاف برای فایل‌های JSON قدیمی بدون تصویر داخلی
                                if (legacyInspect != null && legacyInspect.missingLocalImagesCount > 0) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFFF59E0B).copy(alpha = 0.14f))
                                            .border(0.8.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = null,
                                            tint = Color(0xFFF59E0B),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "این فایل پشتیبان قدیمی (JSON) فاقد فایل تصویر است و ${PersianFormatters.toPersianDigits(legacyInspect.missingLocalImagesCount.toString())} تصویر ارجاع‌شده روی این دستگاه یافت نشد؛ تمامی اطلاعات متنی و مالی بدون خطا بازیابی می‌شوند.",
                                            color = colors.textPrimary,
                                            fontSize = 10.5.sp,
                                            lineHeight = 16.sp
                                        )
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
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = !isBusy) { replaceExistingData = false }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = !replaceExistingData,
                                            onClick = { if (!isBusy) replaceExistingData = false },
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
                                                text = "موارد جدید و تصاویر بدون حذف داده‌های قبلی به برنامه افزوده می‌شوند.",
                                                color = colors.textSecondary,
                                                fontSize = 10.5.sp
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = !isBusy) { replaceExistingData = true }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = replaceExistingData,
                                            onClick = { if (!isBusy) replaceExistingData = true },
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
                                                text = "پس از تایید کامل و ثبت امن، داده‌ها و تصاویر فعلی با محتوای پشتیبان جایگزین می‌شوند.",
                                                color = colors.textSecondary,
                                                fontSize = 10.5.sp
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                // دکمه قطعی بازیابی
                                Button(
                                    onClick = { startRestore() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("backup_confirm_restore_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (replaceExistingData) Color(0xFFDC2626) else Color(0xFF059669),
                                        contentColor = Color.White
                                    ),
                                    enabled = !isBusy
                                ) {
                                    if (isBusy) {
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

                    // راهنمای استفاده، حریم خصوصی و آفلاین بودن کامل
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
                            text = "نکته امنیتی و حریم خصوصی: پشتیبان‌گیری ۱۰۰٪ به‌صورت محلی روی دستگاه انجام می‌شود و هیچ فایل یا تصویری به‌صورت خودکار به هیچ سروری ارسال نمی‌گردد. پیشنهاد می‌کنیم فایل ZIP پشتیبان را در حافظه مطمئن شخصی نگهداری کنید.",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        }
    }

    pendingMissingImagesConfirm?.let { pending ->
        AlertDialog(
            onDismissRequest = {
                pendingMissingImagesConfirm = null
                statusMessage = "تهیه فایل پشتیبان به دلیل نبود ${PersianFormatters.toPersianDigits(pending.missingCount.toString())} تصویر متوقف شد."
            },
            containerColor = colors.cardElevated,
            title = {
                Text(
                    text = "هشدار: تصاویر گم‌شده یا خراب",
                    color = Color(0xFFF59E0B),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "تعداد ${PersianFormatters.toPersianDigits(pending.missingCount.toString())} تصویر ارجاع‌شده در انبار یا فاکتورها روی حافظه دستگاه یافت نشد یا خراب است.\n\nاگر ادامه دهید، فایل پشتیبان به‌صورت «بکاپ ناقص» (بدون این تصاویر و با ثبت فهرست تصاویر گم‌شده در manifest) تهیه می‌شود و داده‌های زنده برنامه دست‌نخورده باقی می‌مانند.",
                    color = colors.textPrimary,
                    fontSize = 12.5.sp,
                    lineHeight = 20.sp
                )
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingMissingImagesConfirm = null
                        statusMessage = "تهیه فایل پشتیبان به دلیل نبود ${PersianFormatters.toPersianDigits(pending.missingCount.toString())} تصویر متوقف شد."
                    },
                    modifier = Modifier.testTag("backup_missing_images_stop_button")
                ) {
                    Text("توقف عملیات", color = colors.textSecondary, fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val action = pending
                        pendingMissingImagesConfirm = null
                        if (action.isShare) {
                            runShareExport(allowIncompleteBackup = true)
                        } else if (action.destUri != null) {
                            runExportToUri(uri = action.destUri, allowIncompleteBackup = true)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFF59E0B),
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.testTag("backup_missing_images_continue_button")
                ) {
                    Text("ادامه و تهیه بکاپ ناقص", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

private data class PendingMissingImagesExport(
    val isShare: Boolean,
    val destUri: android.net.Uri?,
    val missingCount: Int
)
