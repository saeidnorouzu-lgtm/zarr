package com.example.ui.screens

import android.app.Activity
import android.content.ContextWrapper
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.MoveToInbox
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.GoldItemEntity
import com.example.data.util.GoldBarcodeUtil
import com.example.data.util.InventoryReportUtil
import com.example.data.util.InventoryStockChecker
import com.example.data.util.ShareUtil
import com.example.ui.components.BarcodeScannerModal
import com.example.ui.components.ScanOverlayInfo
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.LocalAppColors
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val GoldPrimary = Color(0xFFD4AF37)
private val EmeraldGlow = Color(0xFF10B981)
private val CrimsonRed = Color(0xFFEF4444)
private val AmberWarn = Color(0xFFF59E0B)
private val ModernBlue = Color(0xFF3B82F6)

/**
 * تبدیل ارقام فارسی و عربی به انگلیسی و پاک‌سازی فاصله برای تطبیق ۱۰۰٪ بارکدها
 */
private fun normalizeBarcode(str: String): String {
    return str.trim()
        .replace('۰', '0').replace('۱', '1').replace('۲', '2').replace('۳', '3').replace('۴', '4')
        .replace('۵', '5').replace('۶', '6').replace('۷', '7').replace('۸', '8').replace('۹', '9')
        .replace('٠', '0').replace('١', '1').replace('٢', '2').replace('٣', '3').replace('٤', '4')
        .replace('٥', '5').replace('٦', '6').replace('٧', '7').replace('٨', '8').replace('٩', '9')
        .filterNot { it.isWhitespace() }
}

internal fun applyStocktakingBatchMoveResult(
    isDialogActive: Boolean,
    requestSession: Int,
    currentSession: Int,
    requestAuditLocation: String,
    requestDestLocation: String,
    moveTargetsSnapshot: List<GoldItemEntity>,
    result: com.example.ui.viewmodel.LocationTransferResult,
    scannedItemIds: MutableList<Long>,
    scannedSerialKeys: MutableMap<Long, List<String>>,
    scannedNonSerialCounts: MutableMap<Long, Int>,
    scannedMap: MutableMap<String, Int>,
    onIncrementScanRevision: () -> Unit,
    onSetBatchMoving: (Boolean) -> Unit,
    onSetFeedback: (message: String, color: Color) -> Unit,
    onCloseBatchMoveDialog: () -> Unit
): Boolean {
    if (!isDialogActive || requestSession != currentSession) {
        return false
    }
    onSetBatchMoving(false)
    if (result.succeeded) {
        val movedIdsSet = result.movedIds.toSet()
        if (movedIdsSet.isNotEmpty() &&
            requestAuditLocation != "همه" &&
            requestDestLocation != requestAuditLocation
        ) {
            moveTargetsSnapshot
                .filter { it.id in movedIdsSet }
                .forEach { movedItem ->
                    scannedItemIds.remove(movedItem.id)
                    scannedSerialKeys.remove(movedItem.id)
                    scannedNonSerialCounts.remove(movedItem.id)
                    val batchCodes = GoldBarcodeUtil.resolveAllBatchBarcodes(movedItem) +
                        normalizeBarcode(movedItem.barcode)
                    val keysToRemove = scannedMap.keys.filter { key ->
                        val nk = normalizeBarcode(key)
                        batchCodes.any { it.equals(nk, ignoreCase = true) }
                    }
                    keysToRemove.forEach { scannedMap.remove(it) }
                }
            onIncrementScanRevision()
        }
        if (result.movedIds.isNotEmpty()) {
            onSetFeedback(
                "✅ تعداد ${PersianFormatters.toPersianDigits(result.movedIds.size.toString())} قلم به موقعیت «$requestDestLocation» منتقل شد.",
                EmeraldGlow
            )
        } else {
            onSetFeedback(
                result.message.ifBlank {
                    "همه اقلام انتخاب‌شده از قبل در «$requestDestLocation» قرار دارند."
                },
                AmberWarn
            )
        }
    } else {
        onSetFeedback(
            result.message.ifBlank {
                "⛔ انتقال گروهی انجام نشد و وضعیت شمارش حفظ گردید."
            },
            CrimsonRed
        )
    }
    onCloseBatchMoveDialog()
    return true
}

/**
 * دیالوگ جامع و فوق‌پیشرفته انبارگردانی و مغایرت‌گیری سریع با بارکدخوان
 * قابلیت شمارش سریع با دوربین یا بارکدخوان فیزیکی، تشخیص مغایرت‌ها و کسری‌ها به صورت لحظه‌ای،
 * تفکیک بر اساس موقعیت فیزیکی کالا، و صدور صورت‌جلسه چاپی رسمی (PDF/اکسل)
 */
@Composable
fun StocktakingAuditDialog(
    viewModel: GoldCalculatorViewModel,
    allInventory: List<GoldItemEntity>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    // پخش بوق سخت‌افزاری شبیه به بارکدخوان‌های صنعتی طلافروشی
    val toneGenerator = remember {
        try {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100)
        } catch (_: Exception) {
            null
        }
    }

    // فیلتر موقعیت برای انبارگردانی
    var selectedLocation by remember { mutableStateOf("همه") }
    var includeInactiveInAudit by remember { mutableStateOf(false) }

    val inactiveAuditCount = remember(allInventory) {
        allInventory.filter {
            !it.isActive &&
                it.status == GoldItemEntity.STATUS_AVAILABLE &&
                it.quantity > 0 &&
                (InventoryStockChecker.isStandardBankCoin(it) || it.weight > 0.001 || it.netWeight > 0.001)
        }.sumOf { InventoryStockChecker.resolveInventoryUnitCount(it).coerceAtLeast(1) }
    }

    // اقلام مورد انتظار در این نوبت انبارگردانی (اقلام فعال و قابل فروش؛ با امکان افزودن اقلام غیرفعال در صورت نیاز)
    val expectedItems = remember(allInventory, selectedLocation, includeInactiveInAudit) {
        allInventory.filter { item ->
            val isAvail = InventoryStockChecker.isPhysicallyPresent(
                item = item,
                includeInactive = includeInactiveInAudit,
                includeReturned = false
            )
            val matchesLoc = if (selectedLocation == "همه") true else item.location == selectedLocation
            isAvail && matchesLoc
        }
    }

    // بارکدهای اسکن شده به همراه تعداد دفعات اسکن
    val scannedMap = remember { mutableStateMapOf<String, Int>() }
    // شناسه‌های اقلام کامل شمرده‌شده برای تضمین قطعی و بدون خطای شمارش دستی
    val scannedItemIds = remember { mutableStateListOf<Long>() }
    // بارکدهای سریالی شمرده‌شده به تفکیک شناسه پارت (برای پارت‌های سکه پارسیان، شمش و سکه بانکی)
    val scannedSerialKeys = remember { mutableStateMapOf<Long, List<String>>() }
    // تعداد شمرده‌شده برای پارت‌های چندعددی بدون بارکد سریالی
    val scannedNonSerialCounts = remember { mutableStateMapOf<Long, Int>() }
    // بارکد مازاد یا ناشناخته که در لیست اقلام مورد انتظار این بخش نبودند
    val excessBarcodes = remember { mutableStateListOf<String>() }
    // بارکد ناشناسی که منتظر اسکن مجدد یا کلیک تایید برای ثبت قطعی مغایرت است
    var pendingExcessBarcode by remember { mutableStateOf<String?>(null) }
    // شمارنده ریوژن وضعیت اسکن برای تضمین بازآرایی آنی لیست‌ها و آمار
    var scanRevision by remember { mutableIntStateOf(0) }

    // بنر بازخورد آخرین اسکن
    var lastFeedbackMessage by remember { mutableStateOf<String?>(null) }
    var lastFeedbackColor by remember { mutableStateOf(EmeraldGlow) }
    var lastScannedOverlayInfo by remember { mutableStateOf<ScanOverlayInfo?>(null) }

    // وضعیت اسکنر دوربین پیوسته
    var isContinuousCameraOpen by remember { mutableStateOf(false) }

    // ورودی متن بارکدخوان فیزیکی / دستی
    var manualBarcodeInput by remember { mutableStateOf("") }
    val auditExportController = com.example.data.util.rememberDocumentExportController()
    val manualFocusRequester = remember { FocusRequester() }

    // تب نمایش مغایرت‌ها (0: کسری‌ها، 1: شمرده‌شده‌ها، 2: مازاد/ناشناس، 3: کل اقلام)
    var selectedTabIndex by remember { mutableIntStateOf(0) }

    // دیالوگ‌های تاییدیه
    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var showBatchMoveDialog by remember { mutableStateOf(false) }
    var batchDestinationLocation by remember { mutableStateOf(GoldItemEntity.LOCATION_SAFE) }
    var isBatchMoving by remember { mutableStateOf(false) }
    var auditSessionVersion by remember { mutableIntStateOf(0) }
    var isDialogActive by remember { mutableStateOf(true) }

    androidx.compose.runtime.DisposableEffect(Unit) {
        isDialogActive = true
        onDispose {
            isDialogActive = false
            isBatchMoving = false
            auditSessionVersion++
        }
    }

    fun activeSerialsFor(item: GoldItemEntity): List<String> =
        GoldBarcodeUtil.resolveActiveSerialBarcodes(item)

    fun isPackagedSerialItem(item: GoldItemEntity): Boolean =
        GoldBarcodeUtil.isPackagedSerialCategory(item.goldType, item.title, item.barcode) &&
            activeSerialsFor(item).isNotEmpty()

    fun displayBarcodeFor(item: GoldItemEntity): String {
        val activeSerials = activeSerialsFor(item)
        return if (isPackagedSerialItem(item) && activeSerials.size == 1) {
            activeSerials.first()
        } else {
            item.barcode
        }
    }

    fun expectedUnitsFor(item: GoldItemEntity): Int =
        InventoryStockChecker.resolveInventoryUnitCount(item).coerceAtLeast(1)

    fun scannedUnitsFor(item: GoldItemEntity): Int {
        val exp = expectedUnitsFor(item)
        return when {
            isPackagedSerialItem(item) -> (scannedSerialKeys[item.id]?.size ?: 0).coerceIn(0, exp)
            exp > 1 -> (scannedNonSerialCounts[item.id] ?: if (scannedItemIds.contains(item.id)) exp else 0).coerceIn(0, exp)
            scannedItemIds.contains(item.id) -> 1
            else -> {
                val norm = normalizeBarcode(item.barcode)
                if (norm.isNotBlank() && scannedMap.keys.any { normalizeBarcode(it).equals(norm, ignoreCase = true) }) 1 else 0
            }
        }
    }

    fun missingSerialsFor(item: GoldItemEntity): List<String> {
        if (!isPackagedSerialItem(item)) return emptyList()
        val scanned = scannedSerialKeys[item.id].orEmpty()
        return activeSerialsFor(item).filterNot { scanned.contains(it) }
    }

    fun isItemCounted(item: GoldItemEntity): Boolean = scannedUnitsFor(item) >= expectedUnitsFor(item)

    fun hasAnyScanned(item: GoldItemEntity): Boolean = scannedUnitsFor(item) > 0

    // تایید مستقیم و شمارش یک قطعه یا یک واحد سریالی (چه با اسکن و چه با دکمه تایید دستی)
    fun verifyItem(item: GoldItemEntity, scannedCode: String? = null) {
        if (isPackagedSerialItem(item)) {
            val activeSerials = activeSerialsFor(item)
            val currentList = scannedSerialKeys[item.id].orEmpty().toMutableList()
            val targetSerial = if (!scannedCode.isNullOrBlank()) {
                GoldBarcodeUtil.resolveMatchedActiveSerial(item, scannedCode)
            } else {
                activeSerials.firstOrNull { !currentList.contains(it) }
            }

            if (targetSerial == null && currentList.size < activeSerials.size) {
                try {
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 120)
                } catch (_: Exception) {}
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val remainingSample = missingSerialsFor(item).take(2).joinToString("، ")
                lastFeedbackMessage = "ℹ️ «${scannedCode ?: item.barcode}» بارکد پایه «${item.title}» است؛ لطفاً بارکد سریالی اختصاصی هر بسته ($remainingSample) را اسکن کنید."
                lastFeedbackColor = AmberWarn
                lastScannedOverlayInfo = ScanOverlayInfo(
                    barcode = scannedCode ?: item.barcode,
                    title = item.title,
                    statusText = "بارکد پایه ⚠️",
                    statusColor = AmberWarn
                )
            } else if (targetSerial == null || currentList.contains(targetSerial)) {
                com.example.ui.components.SoundFeedbackHelper.playDuplicateBeep()
                com.example.ui.components.HapticFeedbackHelper.triggerDuplicateHaptic(context, haptic)
                val msg = if (currentList.size >= activeSerials.size) {
                    "⚠️ تمام ${PersianFormatters.toPersianDigits(activeSerials.size.toString())} بسته «${item.title}» قبلاً شمرده شده بود!"
                } else {
                    "⚠️ بارکد سریالی «${scannedCode ?: targetSerial ?: item.barcode}» قبلاً اسکن شده بود!"
                }
                lastFeedbackMessage = msg
                lastFeedbackColor = AmberWarn
                lastScannedOverlayInfo = ScanOverlayInfo(
                    barcode = scannedCode ?: targetSerial ?: item.barcode,
                    title = item.title,
                    statusText = "تکراری ⚠️",
                    statusColor = AmberWarn
                )
            } else {
                currentList.add(targetSerial)
                scannedSerialKeys[item.id] = currentList
                scannedMap[targetSerial] = 1
                if (currentList.size >= activeSerials.size && !scannedItemIds.contains(item.id)) {
                    scannedItemIds.add(item.id)
                }
                scanRevision++
                com.example.ui.components.SoundFeedbackHelper.playSuccessBeep()
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val progressText = "${PersianFormatters.toPersianDigits(currentList.size.toString())} از ${PersianFormatters.toPersianDigits(activeSerials.size.toString())}"
                lastFeedbackMessage = "✅ «${item.title}» ($targetSerial) شمرده شد ($progressText عدد)."
                lastFeedbackColor = EmeraldGlow
                lastScannedOverlayInfo = ScanOverlayInfo(
                    barcode = targetSerial,
                    title = item.title,
                    statusText = "شمرده شد ($progressText) ✅",
                    statusColor = EmeraldGlow
                )
            }
            return
        }

        val exp = expectedUnitsFor(item)
        if (exp > 1) {
            val currentCount = scannedUnitsFor(item)
            if (currentCount >= exp) {
                com.example.ui.components.SoundFeedbackHelper.playDuplicateBeep()
                com.example.ui.components.HapticFeedbackHelper.triggerDuplicateHaptic(context, haptic)
                lastFeedbackMessage = "⚠️ تمام ${PersianFormatters.toPersianDigits(exp.toString())} عدد «${item.title}» قبلاً شمرده شده بود!"
                lastFeedbackColor = AmberWarn
                lastScannedOverlayInfo = ScanOverlayInfo(
                    barcode = item.barcode,
                    title = item.title,
                    statusText = "تکراری ⚠️",
                    statusColor = AmberWarn
                )
            } else {
                val nextCount = currentCount + 1
                scannedNonSerialCounts[item.id] = nextCount
                if (nextCount >= exp && !scannedItemIds.contains(item.id)) {
                    scannedItemIds.add(item.id)
                }
                if (item.barcode.isNotBlank()) {
                    scannedMap[item.barcode] = nextCount
                }
                scanRevision++
                com.example.ui.components.SoundFeedbackHelper.playSuccessBeep()
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val progressText = "${PersianFormatters.toPersianDigits(nextCount.toString())} از ${PersianFormatters.toPersianDigits(exp.toString())}"
                lastFeedbackMessage = "✅ «${item.title}» شمرده شد ($progressText عدد)."
                lastFeedbackColor = EmeraldGlow
                lastScannedOverlayInfo = ScanOverlayInfo(
                    barcode = item.barcode,
                    title = item.title,
                    statusText = "شمرده شد ($progressText) ✅",
                    statusColor = EmeraldGlow
                )
            }
            return
        }

        if (isItemCounted(item)) {
            com.example.ui.components.SoundFeedbackHelper.playDuplicateBeep()
            com.example.ui.components.HapticFeedbackHelper.triggerDuplicateHaptic(context, haptic)
            lastFeedbackMessage = "⚠️ «${item.title}» قبلاً شمرده شده بود!"
            lastFeedbackColor = AmberWarn

            lastScannedOverlayInfo = ScanOverlayInfo(
                barcode = item.barcode,
                title = item.title,
                statusText = "تکراری ⚠️",
                statusColor = AmberWarn
            )
        } else {
            if (!scannedItemIds.contains(item.id)) {
                scannedItemIds.add(item.id)
            }
            if (item.barcode.isNotBlank()) {
                scannedMap[item.barcode] = 1
            }
            scanRevision++
            com.example.ui.components.SoundFeedbackHelper.playSuccessBeep()
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val weightOrTypeDesc = if (InventoryStockChecker.isStandardBankCoin(item)) {
                "عددی - سکه بانکی"
            } else {
                "${PersianFormatters.formatWeight(item.netWeight)}g"
            }
            lastFeedbackMessage = "✅ «${item.title}» ($weightOrTypeDesc) شمرده شد."
            lastFeedbackColor = EmeraldGlow

            lastScannedOverlayInfo = ScanOverlayInfo(
                barcode = item.barcode,
                title = item.title,
                statusText = "شمرده شد ✅",
                statusColor = EmeraldGlow
            )
        }
    }

    fun verifyAllUnitsForBatch(item: GoldItemEntity) {
        if (isPackagedSerialItem(item)) {
            val activeSerials = activeSerialsFor(item)
            scannedSerialKeys[item.id] = activeSerials
            activeSerials.forEach { scannedMap[it] = 1 }
            if (!scannedItemIds.contains(item.id)) scannedItemIds.add(item.id)
        } else {
            val exp = expectedUnitsFor(item)
            scannedNonSerialCounts[item.id] = exp
            if (!scannedItemIds.contains(item.id)) scannedItemIds.add(item.id)
            if (item.barcode.isNotBlank()) scannedMap[item.barcode] = exp
        }
        scanRevision++
        com.example.ui.components.SoundFeedbackHelper.playSuccessBeep()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        lastFeedbackMessage = "✅ تمام ${PersianFormatters.toPersianDigits(expectedUnitsFor(item).toString())} عدد «${item.title}» تایید شد."
        lastFeedbackColor = EmeraldGlow
    }

    // لغو شمارش یک قطعه در صورت تایید اشتباه
    fun unverifyItem(item: GoldItemEntity) {
        scannedItemIds.remove(item.id)
        scannedSerialKeys.remove(item.id)
        scannedNonSerialCounts.remove(item.id)
        val batchCodes = GoldBarcodeUtil.resolveAllBatchBarcodes(item) + normalizeBarcode(item.barcode)
        val keysToRemove = scannedMap.keys.filter { key ->
            val nk = normalizeBarcode(key)
            batchCodes.any { it.equals(nk, ignoreCase = true) }
        }
        keysToRemove.forEach { scannedMap.remove(it) }
        scanRevision++
        lastFeedbackMessage = "↩️ شمارش «${item.title}» لغو شد."
        lastFeedbackColor = AmberWarn
        lastScannedOverlayInfo = null
    }

    // لیست اقلام شمرده شده (شامل شمارش جزئی و کامل) و کسری‌ها (شامل شمارش‌نشده و کسری جزئی)
    val matchedItems = remember(expectedItems, scanRevision) {
        expectedItems.filter { hasAnyScanned(it) }
    }
    val missingItems = remember(expectedItems, scanRevision) {
        expectedItems.filter { !isItemCounted(it) }
    }
    // فقط اقلام فعال، کاملاً شمرده‌شده و دارای وضعیت «موجود» مجاز به انتقال دسته‌ای هستند
    val movableItems = remember(expectedItems, scanRevision) {
        expectedItems.filter { isItemCounted(it) && it.isActive && it.status == GoldItemEntity.STATUS_AVAILABLE }
    }
    val partialScannedCountForMove = remember(matchedItems, scanRevision) {
        matchedItems.count { !isItemCounted(it) && it.isActive && it.status == GoldItemEntity.STATUS_AVAILABLE }
    }
    val inactiveExcludedCountForMove = remember(matchedItems, scanRevision) {
        matchedItems.count { hasAnyScanned(it) && !it.isActive && it.status == GoldItemEntity.STATUS_AVAILABLE }
    }
    val returnedExcludedCountForMove = remember(matchedItems, scanRevision) {
        matchedItems.count { hasAnyScanned(it) && it.status != GoldItemEntity.STATUS_AVAILABLE }
    }
    val movableUnitsTotal by remember(movableItems) {
        derivedStateOf { movableItems.sumOf { expectedUnitsFor(it) } }
    }
    val movableWeightTotal by remember(movableItems) {
        derivedStateOf { movableItems.sumOf { InventoryStockChecker.resolveEffectiveNetWeight(it) } }
    }

    // آمار و ارقام واقعی بر اساس تعداد واحد (quantity) و سریال‌های پارت
    val totalExpectedUnits by remember(expectedItems) {
        derivedStateOf { expectedItems.sumOf { expectedUnitsFor(it) } }
    }
    val totalExpectedWeight by remember(expectedItems) {
        derivedStateOf { expectedItems.sumOf { InventoryStockChecker.resolveEffectiveNetWeight(it) } }
    }
    val scannedUnitsTotal by remember(expectedItems, scanRevision) {
        derivedStateOf { expectedItems.sumOf { scannedUnitsFor(it) } }
    }
    val scannedWeight by remember(expectedItems, scanRevision) {
        derivedStateOf {
            expectedItems.sumOf { item ->
                val exp = expectedUnitsFor(item)
                val sc = scannedUnitsFor(item)
                InventoryStockChecker.resolveEffectiveNetWeight(item) * (sc.toDouble() / exp.toDouble())
            }
        }
    }
    val missingUnitsTotal by remember(totalExpectedUnits, scannedUnitsTotal) {
        derivedStateOf { (totalExpectedUnits - scannedUnitsTotal).coerceAtLeast(0) }
    }
    val missingWeight by remember(totalExpectedWeight, scannedWeight) {
        derivedStateOf { (totalExpectedWeight - scannedWeight).coerceAtLeast(0.0) }
    }
    val progressFraction by remember(scannedUnitsTotal, totalExpectedUnits) {
        derivedStateOf {
            if (totalExpectedUnits > 0) {
                (scannedUnitsTotal.toFloat() / totalExpectedUnits.toFloat()).coerceIn(0f, 1f)
            } else 0f
        }
    }

    // تابع پردازش بارکد وارد شده (از دوربین یا بارکدخوان فیزیکی)
    fun processScannedBarcode(rawBarcode: String) {
        val clean = normalizeBarcode(rawBarcode)
        if (clean.isBlank()) return

        val foundExpected = expectedItems.firstOrNull {
            GoldBarcodeUtil.resolveMatchedActiveSerial(it, clean) != null
        } ?: expectedItems.firstOrNull {
            GoldBarcodeUtil.matchesAnyBatchBarcode(it, clean)
        }

        if (foundExpected != null) {
            if (GoldBarcodeUtil.isSpecificSerialSold(foundExpected, clean)) {
                val isAlreadyPending = pendingExcessBarcode != null &&
                    normalizeBarcode(pendingExcessBarcode!!).equals(clean, ignoreCase = true)
                val isAlreadyInExcessList = excessBarcodes.any { normalizeBarcode(it).equals(clean, ignoreCase = true) }

                if (isAlreadyPending || isAlreadyInExcessList) {
                    if (!isAlreadyInExcessList) {
                        excessBarcodes.add(clean)
                        scanRevision++
                    }
                    pendingExcessBarcode = null
                    if (isAlreadyInExcessList) {
                        com.example.ui.components.SoundFeedbackHelper.playDuplicateBeep()
                        com.example.ui.components.HapticFeedbackHelper.triggerDuplicateHaptic(context, haptic)
                        lastFeedbackMessage = "⚠️ بارکد فروخته‌شده «$clean» قبلاً در لیست مغایرت ثبت شده است!"
                        lastFeedbackColor = AmberWarn
                        lastScannedOverlayInfo = ScanOverlayInfo(
                            barcode = clean,
                            title = foundExpected.title,
                            statusText = "مغایرت تکراری ⚠️",
                            statusColor = AmberWarn
                        )
                    } else {
                        toneGenerator?.startTone(ToneGenerator.TONE_PROP_NACK, 250)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        lastFeedbackMessage = "❌ مغایرت قطعی: بارکد سریالی «$clean» قبلاً فروخته شده است!"
                        lastFeedbackColor = CrimsonRed
                        lastScannedOverlayInfo = ScanOverlayInfo(
                            barcode = clean,
                            title = foundExpected.title,
                            statusText = "فروخته‌شده (مغایرت) ❌",
                            statusColor = CrimsonRed
                        )
                    }
                } else {
                    pendingExcessBarcode = clean
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 120)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    lastFeedbackMessage = "⚠️ هشدار: بارکد سریالی «$clean» قبلاً فروخته شده است! برای ثبت مغایرت مجدداً اسکن کنید."
                    lastFeedbackColor = AmberWarn
                    lastScannedOverlayInfo = ScanOverlayInfo(
                        barcode = clean,
                        title = foundExpected.title,
                        statusText = "هشدار: فروخته‌شده (اسکن مجدد) ⚠️",
                        statusColor = AmberWarn
                    )
                }
                return
            }
            pendingExcessBarcode = null
            verifyItem(foundExpected, clean)
        } else {
            // آیا کالا کلاً در انبار موجود هست ولی در موقعیت دیگر یا وضعیت دیگر است؟
            val foundElsewhere = allInventory.firstOrNull {
                GoldBarcodeUtil.resolveMatchedActiveSerial(it, clean) != null
            } ?: allInventory.firstOrNull {
                GoldBarcodeUtil.matchesAnyBatchBarcode(it, clean)
            }

            // چک تایید ثانویه برای ثبت مغایرت مازاد/ناشناس
            val isAlreadyPending = pendingExcessBarcode != null &&
                    normalizeBarcode(pendingExcessBarcode!!).equals(clean, ignoreCase = true)
            val isAlreadyInExcessList = excessBarcodes.any { normalizeBarcode(it).equals(clean, ignoreCase = true) }

            if (isAlreadyPending || isAlreadyInExcessList) {
                if (!isAlreadyInExcessList) {
                    excessBarcodes.add(clean)
                    scanRevision++
                }
                pendingExcessBarcode = null

                val itemTitle = foundElsewhere?.title ?: "قطعه ناشناس / ثبت‌نشده"

                if (isAlreadyInExcessList) {
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 180)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    lastFeedbackMessage = "⚠️ بارکد «$clean» قبلاً در لیست مازاد ثبت شده است!"
                    lastFeedbackColor = AmberWarn

                    lastScannedOverlayInfo = ScanOverlayInfo(
                        barcode = clean,
                        title = itemTitle,
                        statusText = "مازاد تکراری ⚠️",
                        statusColor = AmberWarn
                    )
                } else {
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_NACK, 250)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                    if (foundElsewhere != null) {
                        val isSoldElsewhere = foundElsewhere.status == GoldItemEntity.STATUS_SOLD ||
                            GoldBarcodeUtil.isSpecificSerialSold(foundElsewhere, clean)
                        val isInactiveElsewhere = !isSoldElsewhere && !foundElsewhere.isActive
                        val isOtherBlockedStatus = !isSoldElsewhere && !isInactiveElsewhere &&
                            foundElsewhere.status != GoldItemEntity.STATUS_AVAILABLE
                        lastFeedbackMessage = when {
                            isSoldElsewhere -> "❌ مغایرت: بارکد «$clean» در وضعیت فروخته‌شده ثبت است!"
                            isInactiveElsewhere -> "❌ مغایرت: «${foundElsewhere.title}» در وضعیت «غیرفعال» (${foundElsewhere.location}) ثبت است!"
                            isOtherBlockedStatus -> "❌ مغایرت: «${foundElsewhere.title}» در وضعیت «${foundElsewhere.status}» (${foundElsewhere.location}) ثبت است!"
                            else -> "❌ مغایرت قطعی: این کالا در موقعیت «${foundElsewhere.location}» ثبت است!"
                        }
                        lastScannedOverlayInfo = ScanOverlayInfo(
                            barcode = clean,
                            title = foundElsewhere.title,
                            statusText = when {
                                isSoldElsewhere -> "فروخته‌شده ❌"
                                isInactiveElsewhere -> "غیرفعال (${foundElsewhere.location}) ❌"
                                isOtherBlockedStatus -> "${foundElsewhere.status} (${foundElsewhere.location}) ❌"
                                else -> "مغایرت موقعیت (${foundElsewhere.location}) ❌"
                            },
                            statusColor = CrimsonRed
                        )
                    } else {
                        lastFeedbackMessage = "❌ بارکد «$clean» با تایید ثانویه در لیست مازاد ثبت شد!"
                        lastScannedOverlayInfo = ScanOverlayInfo(
                            barcode = clean,
                            title = "قطعه ناشناس / ثبت‌نشده",
                            statusText = "مازاد ناشناس ❌",
                            statusColor = CrimsonRed
                        )
                    }
                    lastFeedbackColor = CrimsonRed
                }
            } else {
                pendingExcessBarcode = clean
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 120)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                if (foundElsewhere != null) {
                    val isSoldElsewhere = foundElsewhere.status == GoldItemEntity.STATUS_SOLD ||
                        GoldBarcodeUtil.isSpecificSerialSold(foundElsewhere, clean)
                    val isInactiveElsewhere = !isSoldElsewhere && !foundElsewhere.isActive
                    val isOtherBlockedStatus = !isSoldElsewhere && !isInactiveElsewhere &&
                        foundElsewhere.status != GoldItemEntity.STATUS_AVAILABLE
                    lastFeedbackMessage = when {
                        isSoldElsewhere -> "⚠️ هشدار: بارکد «$clean» در سیستم فروخته‌شده است! برای ثبت مغایرت مجدداً اسکن کنید."
                        isInactiveElsewhere -> "⚠️ هشدار: «${foundElsewhere.title}» در انبار غیرفعال شده است (${foundElsewhere.location})! برای ثبت مغایرت مجدداً اسکن کنید."
                        isOtherBlockedStatus -> "⚠️ هشدار: «${foundElsewhere.title}» در وضعیت «${foundElsewhere.status}» (${foundElsewhere.location}) است! برای ثبت مغایرت مجدداً اسکن کنید."
                        else -> "⚠️ هشدار: این کالا در «${foundElsewhere.location}» است! برای ثبت مغایرت مجدداً اسکن کنید."
                    }
                    lastScannedOverlayInfo = ScanOverlayInfo(
                        barcode = clean,
                        title = foundElsewhere.title,
                        statusText = when {
                            isSoldElsewhere -> "هشدار: فروخته‌شده (اسکن مجدد) ⚠️"
                            isInactiveElsewhere -> "هشدار: غیرفعال (اسکن مجدد) ⚠️"
                            isOtherBlockedStatus -> "هشدار: ${foundElsewhere.status} (اسکن مجدد) ⚠️"
                            else -> "هشدار: ثبت در ${foundElsewhere.location} (اسکن مجدد) ⚠️"
                        },
                        statusColor = AmberWarn
                    )
                } else {
                    lastFeedbackMessage = "⚠️ هشدار: بارکد «$clean» در این انبار یافت نشد! برای ثبت مازاد، مجدداً اسکن کنید."
                    lastScannedOverlayInfo = ScanOverlayInfo(
                        barcode = clean,
                        title = "بارکد ناشناس",
                        statusText = "هشدار: مازاد ثبت‌نشده (اسکن مجدد) ⚠️",
                        statusColor = AmberWarn
                    )
                }
                lastFeedbackColor = AmberWarn
            }
        }
    }

    val density = LocalDensity.current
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
    val effectiveNavBarInset = maxOf(navBottom, realNavBarBottomDp).let { if (it > 0.dp) it else 48.dp }

    val isStocktakingDirectScanReady = !isContinuousCameraOpen &&
        !showResetConfirmDialog &&
        !showBatchMoveDialog

    androidx.compose.runtime.DisposableEffect(viewModel, isContinuousCameraOpen) {
        if (isContinuousCameraOpen) {
            viewModel.onCameraScannerVisibilityChanged(true)
        }
        onDispose {
            if (isContinuousCameraOpen) {
                viewModel.onCameraScannerVisibilityChanged(false)
            }
        }
    }

    val latestProcessScannedBarcode by androidx.compose.runtime.rememberUpdatedState(
        newValue = { code: String -> processScannedBarcode(code) }
    )
    androidx.compose.runtime.DisposableEffect(viewModel, isStocktakingDirectScanReady) {
        if (isStocktakingDirectScanReady) {
            viewModel.registerStocktakingDirectScanContext(ready = true) { scannedCode ->
                latestProcessScannedBarcode(scannedCode)
            }
        } else {
            viewModel.registerStocktakingDirectScanContext(ready = false, handler = null)
        }
        onDispose {
            viewModel.registerStocktakingDirectScanContext(ready = false, handler = null)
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
        com.example.ui.components.ExternalBarcodeDialogWindowHook(enabled = true)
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
                    containerColor = colors.background
                ),
                border = BorderStroke(1.2.dp, GoldPrimary.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                // نوار بالای صفحه
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .background(colors.cardElevated, CircleShape)
                            .size(38.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textPrimary)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Assessment, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "انبارگردانی و مغایرت‌گیری سریع",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }
                        Text(
                            text = "تطبیق بلادرنگ موجودی فیزیکی و دیتابیس با بارکدخوان",
                            fontSize = 11.sp,
                            color = colors.textSecondary
                        )
                    }

                    IconButton(
                        onClick = { showResetConfirmDialog = true },
                        modifier = Modifier
                            .background(colors.cardElevated, CircleShape)
                            .size(38.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "شروع مجدد", tint = AmberWarn)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // چیپ‌های انتخاب موقعیت فیزیکی جهت انبارگردانی
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "موقعیت بررسی:",
                        fontSize = 11.5.sp,
                        color = colors.textSecondary,
                        fontWeight = FontWeight.SemiBold
                    )

                    listOf(
                        "همه",
                        GoldItemEntity.LOCATION_SHOWCASE,
                        GoldItemEntity.LOCATION_SAFE,
                        GoldItemEntity.LOCATION_WORKSHOP,
                        GoldItemEntity.LOCATION_BACKSTOCK
                    ).forEach { loc ->
                        val isSel = selectedLocation == loc
                        val locCount = allInventory.filter { item ->
                            val isAvail = InventoryStockChecker.isPhysicallyPresent(
                                item = item,
                                includeInactive = includeInactiveInAudit,
                                includeReturned = false
                            )
                            val matchesLoc = if (loc == "همه") true else item.location == loc
                            isAvail && matchesLoc
                        }.sumOf { expectedUnitsFor(it) }

                        FilterChip(
                            selected = isSel,
                            onClick = {
                                if (selectedLocation != loc) {
                                    auditSessionVersion++
                                    isBatchMoving = false
                                    selectedLocation = loc
                                    scannedMap.clear()
                                    scannedItemIds.clear()
                                    scannedSerialKeys.clear()
                                    scannedNonSerialCounts.clear()
                                    excessBarcodes.clear()
                                    pendingExcessBarcode = null
                                    lastScannedOverlayInfo = null
                                    lastFeedbackMessage = null
                                    scanRevision++
                                }
                            },
                            label = {
                                Text(
                                    text = "$loc (${PersianFormatters.toPersianDigits(locCount.toString())})",
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldPrimary.copy(alpha = 0.22f),
                                selectedLabelColor = GoldPrimary,
                                containerColor = colors.cardElevated,
                                labelColor = colors.textSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSel,
                                borderColor = if (isSel) GoldPrimary else colors.cardBorder
                            )
                        )
                    }

                    if (inactiveAuditCount > 0 || includeInactiveInAudit) {
                        FilterChip(
                            selected = includeInactiveInAudit,
                            onClick = {
                                auditSessionVersion++
                                isBatchMoving = false
                                includeInactiveInAudit = !includeInactiveInAudit
                                scannedMap.clear()
                                scannedItemIds.clear()
                                scannedSerialKeys.clear()
                                scannedNonSerialCounts.clear()
                                excessBarcodes.clear()
                                pendingExcessBarcode = null
                                lastScannedOverlayInfo = null
                                lastFeedbackMessage = null
                                scanRevision++
                            },
                            label = {
                                Text(
                                    text = "شامل غیرفعال (${PersianFormatters.toPersianDigits(inactiveAuditCount.toString())})",
                                    fontSize = 10.5.sp,
                                    fontWeight = if (includeInactiveInAudit) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmberWarn.copy(alpha = 0.22f),
                                selectedLabelColor = AmberWarn,
                                containerColor = colors.cardElevated,
                                labelColor = colors.textSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = includeInactiveInAudit,
                                borderColor = if (includeInactiveInAudit) AmberWarn else colors.cardBorder
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // کارت داشبورد وضعیت و پیشرفت انبارگردانی
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                    border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "پیشرفت شمارش فیزیکی",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "${PersianFormatters.toPersianDigits(scannedUnitsTotal.toString())} از ${PersianFormatters.toPersianDigits(totalExpectedUnits.toString())} عدد (${PersianFormatters.formatPercent(progressFraction.toDouble() * 100)})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (progressFraction >= 1f) EmeraldGlow else GoldPrimary
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (progressFraction >= 1f) EmeraldGlow else GoldPrimary,
                            trackColor = colors.cardElevated,
                            strokeCap = StrokeCap.Round
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // ردیف آماری ۴تایی
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // مورد انتظار
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                Text("مورد انتظار", fontSize = 10.sp, color = colors.textSecondary)
                                Text("${PersianFormatters.toPersianDigits(totalExpectedUnits.toString())} عدد", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                Text("${PersianFormatters.formatWeight(totalExpectedWeight)}g", fontSize = 10.sp, color = colors.textSecondary)
                            }

                            Box(modifier = Modifier.width(1.dp).height(32.dp).background(colors.cardBorder))

                            // شمرده‌شده
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                Text("تطبیق یافته", fontSize = 10.sp, color = colors.textSecondary)
                                Text("${PersianFormatters.toPersianDigits(scannedUnitsTotal.toString())} عدد", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = EmeraldGlow)
                                Text("${PersianFormatters.formatWeight(scannedWeight)}g", fontSize = 10.sp, color = EmeraldGlow)
                            }

                            Box(modifier = Modifier.width(1.dp).height(32.dp).background(colors.cardBorder))

                            // کسری / مغایرت
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                Text("کسری انبار", fontSize = 10.sp, color = colors.textSecondary)
                                Text("${PersianFormatters.toPersianDigits(missingUnitsTotal.toString())} عدد", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (missingUnitsTotal == 0) EmeraldGlow else CrimsonRed)
                                Text("${PersianFormatters.formatWeight(missingWeight)}g", fontSize = 10.sp, color = if (missingUnitsTotal == 0) EmeraldGlow else CrimsonRed)
                            }

                            Box(modifier = Modifier.width(1.dp).height(32.dp).background(colors.cardBorder))

                            // مازاد / ناشناس
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                Text("مازاد / ناشناس", fontSize = 10.sp, color = colors.textSecondary)
                                Text("${PersianFormatters.toPersianDigits(excessBarcodes.size.toString())} کد", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (excessBarcodes.isEmpty()) colors.textSecondary else AmberWarn)
                                Text("مغایرت", fontSize = 10.sp, color = colors.textSecondary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // دکمه‌های ورود بارکد: اسکن پیوسته با دوربین و ورودی سریع دستی/بارکدخوان فیزیکی
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { isContinuousCameraOpen = true },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1.2f).height(44.dp)
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("اسکن پیوسته با دوربین", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            if (movableItems.isNotEmpty()) {
                                if (batchDestinationLocation == GoldItemEntity.LOCATION_RETURNED ||
                                    batchDestinationLocation == GoldItemEntity.LOCATION_MELTING ||
                                    batchDestinationLocation == selectedLocation
                                ) {
                                    batchDestinationLocation = GoldItemEntity.ALL_LOCATIONS.firstOrNull {
                                        it != GoldItemEntity.LOCATION_RETURNED &&
                                            it != GoldItemEntity.LOCATION_MELTING &&
                                            it != selectedLocation
                                    } ?: GoldItemEntity.LOCATION_SAFE
                                }
                                showBatchMoveDialog = true
                            }
                        },
                        enabled = movableItems.isNotEmpty(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ModernBlue),
                        border = BorderStroke(1.dp, if (movableItems.isNotEmpty()) ModernBlue else colors.cardBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("stocktaking_batch_move_open_button")
                    ) {
                        Icon(Icons.Default.MoveToInbox, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("انتقال شمرده‌ها", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // فیلد دریافت سریع بارکدخوان فیزیکی / دستی
                OutlinedTextField(
                    value = manualBarcodeInput,
                    onValueChange = { manualBarcodeInput = it },
                    placeholder = { Text("اسکن با بارکدخوان فیزیکی یا درج دستی بارکد...", fontSize = 11.5.sp, color = colors.textSecondary) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(manualFocusRequester),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (manualBarcodeInput.isNotBlank()) {
                                processScannedBarcode(manualBarcodeInput)
                                manualBarcodeInput = ""
                            }
                        }
                    ),
                    leadingIcon = {
                        Icon(Icons.Default.Keyboard, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (manualBarcodeInput.isNotBlank()) {
                            IconButton(onClick = {
                                processScannedBarcode(manualBarcodeInput)
                                manualBarcodeInput = ""
                            }) {
                                Icon(Icons.Default.Check, contentDescription = "ثبت", tint = EmeraldGlow)
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoldPrimary,
                        unfocusedBorderColor = colors.cardBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    )
                )

                // بنر پیام آخرین وضعیت اسکن
                AnimatedVisibility(visible = lastFeedbackMessage != null) {
                    lastFeedbackMessage?.let { msg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .background(lastFeedbackColor.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                .border(1.dp, lastFeedbackColor.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("stocktaking_feedback_banner"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = msg,
                                color = lastFeedbackColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (pendingExcessBarcode != null) {
                                Spacer(modifier = Modifier.width(6.dp))
                                TextButton(
                                    onClick = {
                                        val code = pendingExcessBarcode!!
                                        if (!excessBarcodes.any { normalizeBarcode(it).equals(normalizeBarcode(code), ignoreCase = true) }) {
                                            excessBarcodes.add(code)
                                            scanRevision++
                                        }
                                        pendingExcessBarcode = null
                                        lastFeedbackMessage = "❌ بارکد «$code» با دکمه تایید به عنوان مازاد ثبت شد."
                                        lastFeedbackColor = CrimsonRed
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text("ثبت مازاد", color = AmberWarn, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // تب‌های تفکیک صورت مغایرت
                TabRow(
                    selectedTabIndex = selectedTabIndex,
                    containerColor = colors.cardElevated,
                    contentColor = GoldPrimary,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                            color = GoldPrimary
                        )
                    },
                    divider = { HorizontalDivider(color = colors.cardBorder) }
                ) {
                    Tab(
                        selected = selectedTabIndex == 0,
                        onClick = { selectedTabIndex = 0 },
                        text = {
                            Text(
                                text = "کسری‌ها (${PersianFormatters.toPersianDigits(missingUnitsTotal.toString())})",
                                fontSize = 11.5.sp,
                                fontWeight = if (selectedTabIndex == 0) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedTabIndex == 0) CrimsonRed else colors.textSecondary
                            )
                        }
                    )
                    Tab(
                        selected = selectedTabIndex == 1,
                        onClick = { selectedTabIndex = 1 },
                        text = {
                            Text(
                                text = "شمرده‌شده (${PersianFormatters.toPersianDigits(scannedUnitsTotal.toString())})",
                                fontSize = 11.5.sp,
                                fontWeight = if (selectedTabIndex == 1) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedTabIndex == 1) EmeraldGlow else colors.textSecondary
                            )
                        }
                    )
                    Tab(
                        selected = selectedTabIndex == 2,
                        onClick = { selectedTabIndex = 2 },
                        text = {
                            Text(
                                text = "مازاد (${PersianFormatters.toPersianDigits(excessBarcodes.size.toString())})",
                                fontSize = 11.5.sp,
                                fontWeight = if (selectedTabIndex == 2) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedTabIndex == 2) AmberWarn else colors.textSecondary
                            )
                        }
                    )
                    Tab(
                        selected = selectedTabIndex == 3,
                        onClick = { selectedTabIndex = 3 },
                        text = {
                            Text(
                                text = "کل (${PersianFormatters.toPersianDigits(totalExpectedUnits.toString())})",
                                fontSize = 11.5.sp,
                                fontWeight = if (selectedTabIndex == 3) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    )
                }

                // لیست آیتم‌ها بر اساس تب انتخاب‌شده
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    when (selectedTabIndex) {
                        0 -> {
                            // تب کسری‌ها و مغایرت‌ها
                            if (missingItems.isEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(52.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("تمام موجودی انبار تطبیق دارد!", fontWeight = FontWeight.Bold, color = EmeraldGlow, fontSize = 14.sp)
                                    Text("هیچ‌گونه کسری یا مفقودی در این انبارگردانی یافت نشد.", fontSize = 11.5.sp, color = colors.textSecondary)
                                }
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)
                                ) {
                                    items(missingItems, key = { it.id }) { item ->
                                        val exp = expectedUnitsFor(item)
                                        val sc = scannedUnitsFor(item)
                                        val missSerials = missingSerialsFor(item)
                                        val scSerials = if (isPackagedSerialItem(item)) scannedSerialKeys[item.id].orEmpty() else emptyList()
                                        AuditItemCard(
                                            item = item,
                                            displayBarcode = displayBarcodeFor(item),
                                            expectedUnits = exp,
                                            scannedUnits = sc,
                                            missingSerials = missSerials,
                                            scannedSerials = scSerials,
                                            isMissing = true,
                                            isCounted = false,
                                            colors = colors,
                                            onQuickVerify = { verifyItem(item) },
                                            onVerifySerial = { serial -> verifyItem(item, serial) },
                                            onVerifyAll = if (exp - sc > 1) { { verifyAllUnitsForBatch(item) } } else null
                                        )
                                    }
                                }
                            }
                        }
                        1 -> {
                            // تب اقلام شمرده‌شده
                            if (matchedItems.isEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(48.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("هنوز قطعه‌ای اسکن نشده است", color = colors.textSecondary, fontSize = 13.sp)
                                    Text("بارکد اقلام را با دوربین یا بارکدخوان ثبت کنید.", fontSize = 11.sp, color = colors.textSecondary)
                                }
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)
                                ) {
                                    items(matchedItems, key = { it.id }) { item ->
                                        val exp = expectedUnitsFor(item)
                                        val sc = scannedUnitsFor(item)
                                        val full = sc >= exp
                                        val missSerials = missingSerialsFor(item)
                                        val scSerials = if (isPackagedSerialItem(item)) scannedSerialKeys[item.id].orEmpty() else emptyList()
                                        AuditItemCard(
                                            item = item,
                                            displayBarcode = displayBarcodeFor(item),
                                            expectedUnits = exp,
                                            scannedUnits = sc,
                                            missingSerials = missSerials,
                                            scannedSerials = scSerials,
                                            isMissing = !full,
                                            isCounted = full,
                                            colors = colors,
                                            onQuickVerify = if (!full) { { verifyItem(item) } } else null,
                                            onVerifySerial = if (!full) { { serial -> verifyItem(item, serial) } } else null,
                                            onUnverify = { unverifyItem(item) }
                                        )
                                    }
                                }
                            }
                        }
                        2 -> {
                            // تب مازاد یا ناشناس
                            if (excessBarcodes.isEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(44.dp))
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("هیچ بارکد مازاد یا ناشناسی اسکن نشده است", color = colors.textSecondary, fontSize = 12.sp)
                                }
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)
                                ) {
                                    items(excessBarcodes) { code ->
                                        val cleanCode = normalizeBarcode(code)
                                        val existing = allInventory.firstOrNull { GoldBarcodeUtil.resolveMatchedActiveSerial(it, cleanCode) != null }
                                            ?: allInventory.firstOrNull { GoldBarcodeUtil.matchesAnyBatchBarcode(it, cleanCode) }
                                        val isSoldSerial = existing != null && (
                                            existing.status == GoldItemEntity.STATUS_SOLD ||
                                                GoldBarcodeUtil.isSpecificSerialSold(existing, cleanCode)
                                            )
                                        Card(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
                                            border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.5f))
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(text = code, fontWeight = FontWeight.Bold, color = AmberWarn, fontSize = 13.sp)
                                                    if (existing != null) {
                                                        val shownStatus = if (isSoldSerial) GoldItemEntity.STATUS_SOLD else existing.status
                                                        Text("موجود در دیتابیس با عنوان: «${existing.title}» ($shownStatus) در موقعیت «${existing.location}»", fontSize = 11.sp, color = colors.textSecondary)
                                                    } else {
                                                        Text("بارکد در دیتابیس ثبت نیست (قطعه ناشناس)", fontSize = 11.sp, color = CrimsonRed)
                                                    }
                                                }
                                                IconButton(onClick = {
                                                    excessBarcodes.remove(code)
                                                    scanRevision++
                                                }) {
                                                    Icon(Icons.Default.Close, contentDescription = "حذف", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        3 -> {
                            // تب همه اقلام مورد انتظار
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)
                            ) {
                                items(expectedItems, key = { it.id }) { item ->
                                    val exp = expectedUnitsFor(item)
                                    val sc = scannedUnitsFor(item)
                                    val isCounted = sc >= exp
                                    val missSerials = missingSerialsFor(item)
                                    val scSerials = if (isPackagedSerialItem(item)) scannedSerialKeys[item.id].orEmpty() else emptyList()
                                    AuditItemCard(
                                        item = item,
                                        displayBarcode = displayBarcodeFor(item),
                                        expectedUnits = exp,
                                        scannedUnits = sc,
                                        missingSerials = missSerials,
                                        scannedSerials = scSerials,
                                        isMissing = !isCounted,
                                        isCounted = isCounted,
                                        colors = colors,
                                        onQuickVerify = if (!isCounted) { { verifyItem(item) } } else null,
                                        onVerifySerial = if (!isCounted) { { serial -> verifyItem(item, serial) } } else null,
                                        onVerifyAll = if (exp - sc > 1) { { verifyAllUnitsForBatch(item) } } else null,
                                        onUnverify = if (sc > 0) { { unverifyItem(item) } } else null
                                    )
                                }
                            }
                        }
                    }
                }

                // نوار دکمه‌های پایانی و خروجی گزارش
                com.example.data.util.DocumentExportProgressBanner(
                    controller = auditExportController,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // دکمه صدور PDF
                    Button(
                        onClick = {
                            val capturedLocation = selectedLocation
                            val capturedExpected = expectedItems.toList()
                            val capturedMatched = matchedItems.toList()
                            val capturedMissing = missingItems.toList()
                            val capturedExcess = excessBarcodes.toList()
                            val capturedInventory = allInventory.toList()
                            val unitsMap = capturedExpected.associate { it.id to scannedUnitsFor(it) }
                            val missingSerialMap = capturedExpected.associate { it.id to missingSerialsFor(it) }
                            auditExportController.launchFileExport(
                                key = "stocktaking_audit_pdf",
                                label = "در حال تولید صورت‌جلسه PDF انبارگردانی...",
                                producer = { isCancelled ->
                                    val nowShamsi = PersianFormatters.formatPersianDate(System.currentTimeMillis())
                                    val excessDetailsMap = capturedExcess.associateWith { code ->
                                        val cleanCode = normalizeBarcode(code)
                                        val existing = capturedInventory.firstOrNull { GoldBarcodeUtil.resolveMatchedActiveSerial(it, cleanCode) != null }
                                            ?: capturedInventory.firstOrNull { GoldBarcodeUtil.matchesAnyBatchBarcode(it, cleanCode) }
                                        if (existing != null) {
                                            val isSoldSerial = existing.status == GoldItemEntity.STATUS_SOLD ||
                                                GoldBarcodeUtil.isSpecificSerialSold(existing, cleanCode)
                                            val shownStatus = when {
                                                isSoldSerial -> GoldItemEntity.STATUS_SOLD
                                                !existing.isActive -> "غیرفعال (${existing.status})"
                                                else -> existing.status
                                            }
                                            "«${existing.title}» — وضعیت: $shownStatus | موقعیت: ${existing.location}"
                                        } else {
                                            "بارکد در دیتابیس ثبت نیست (قطعه ناشناس)"
                                        }
                                    }
                                    InventoryReportUtil.exportAuditReportToPdfAsync(
                                        context = context,
                                        targetLocation = capturedLocation,
                                        expectedItems = capturedExpected,
                                        scannedItems = capturedMatched,
                                        missingItems = capturedMissing,
                                        excessBarcodes = capturedExcess,
                                        reportDateText = nowShamsi,
                                        scannedUnitsByItemId = unitsMap,
                                        missingSerialsByItemId = missingSerialMap,
                                        excessDetailsByBarcode = excessDetailsMap,
                                        isCancelled = isCancelled
                                    )
                                },
                                onReady = { file ->
                                    ShareUtil.shareFile(
                                        context = context,
                                        file = file,
                                        mimeType = "application/pdf",
                                        title = "اشتراک‌گذاری صورت‌جلسه انبارگردانی (PDF)"
                                    )
                                },
                                onError = {
                                    com.example.data.util.showExportToast(context, "خطا در تولید صورت‌جلسه PDF انبارگردانی", longDuration = true)
                                }
                            )
                        },
                        enabled = !auditExportController.isExporting,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                        border = BorderStroke(1.dp, CrimsonRed.copy(alpha = 0.8f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = CrimsonRed, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("صورت‌جلسه PDF", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }

                    // دکمه صدور اکسل CSV
                    Button(
                        onClick = {
                            val capturedLocation = selectedLocation
                            val capturedExpected = expectedItems.toList()
                            val capturedMatched = matchedItems.toList()
                            val capturedMissing = missingItems.toList()
                            val capturedExcess = excessBarcodes.toList()
                            val capturedInventory = allInventory.toList()
                            val unitsMap = capturedExpected.associate { it.id to scannedUnitsFor(it) }
                            val missingSerialMap = capturedExpected.associate { it.id to missingSerialsFor(it) }
                            auditExportController.launchFileExport(
                                key = "stocktaking_audit_csv",
                                label = "در حال تولید فایل اکسل مغایرت‌گیری...",
                                useIoDispatcher = true,
                                producer = { isCancelled ->
                                    val nowShamsi = PersianFormatters.formatPersianDate(System.currentTimeMillis())
                                    val excessDetailsMap = capturedExcess.associateWith { code ->
                                        val cleanCode = normalizeBarcode(code)
                                        val existing = capturedInventory.firstOrNull { GoldBarcodeUtil.resolveMatchedActiveSerial(it, cleanCode) != null }
                                            ?: capturedInventory.firstOrNull { GoldBarcodeUtil.matchesAnyBatchBarcode(it, cleanCode) }
                                        if (existing != null) {
                                            val isSoldSerial = existing.status == GoldItemEntity.STATUS_SOLD ||
                                                GoldBarcodeUtil.isSpecificSerialSold(existing, cleanCode)
                                            val shownStatus = when {
                                                isSoldSerial -> GoldItemEntity.STATUS_SOLD
                                                !existing.isActive -> "غیرفعال (${existing.status})"
                                                else -> existing.status
                                            }
                                            "«${existing.title}» — وضعیت: $shownStatus | موقعیت: ${existing.location}"
                                        } else {
                                            "بارکد در دیتابیس ثبت نیست (قطعه ناشناس)"
                                        }
                                    }
                                    InventoryReportUtil.exportAuditReportToExcelCsvAsync(
                                        context = context,
                                        targetLocation = capturedLocation,
                                        expectedItems = capturedExpected,
                                        scannedItems = capturedMatched,
                                        missingItems = capturedMissing,
                                        excessBarcodes = capturedExcess,
                                        reportDateText = nowShamsi,
                                        scannedUnitsByItemId = unitsMap,
                                        missingSerialsByItemId = missingSerialMap,
                                        excessDetailsByBarcode = excessDetailsMap,
                                        isCancelled = isCancelled
                                    )
                                },
                                onReady = { file ->
                                    ShareUtil.shareFile(
                                        context = context,
                                        file = file,
                                        mimeType = "text/csv",
                                        title = "اشتراک‌گذاری مغایرت‌گیری انبار (اکسل CSV)"
                                    )
                                },
                                onError = {
                                    com.example.data.util.showExportToast(context, "خطا در تولید فایل اکسل مغایرت‌گیری", longDuration = true)
                                }
                            )
                        },
                        enabled = !auditExportController.isExporting,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                        border = BorderStroke(1.dp, EmeraldGlow.copy(alpha = 0.8f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("مغایرت اکسل", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

    // مودال اسکنر پیوسته دوربین
    if (isContinuousCameraOpen) {
        BarcodeScannerModal(
            title = "اسکن پیوسته بارکد انبارگردانی ($selectedLocation)",
            subtitle = "شمرده‌شده: ${PersianFormatters.toPersianDigits(scannedUnitsTotal.toString())} از ${PersianFormatters.toPersianDigits(totalExpectedUnits.toString())} عدد | دوربین را مقابل بارکدها بگیرید",
            overlayInfo = lastScannedOverlayInfo,
            playDefaultFeedbackSounds = false,
            isDuplicateCode = { barcode ->
                val clean = normalizeBarcode(barcode)
                val found = expectedItems.firstOrNull { GoldBarcodeUtil.resolveMatchedActiveSerial(it, clean) != null }
                    ?: expectedItems.firstOrNull { GoldBarcodeUtil.matchesAnyBatchBarcode(it, clean) }
                if (found != null) {
                    if (GoldBarcodeUtil.isSpecificSerialSold(found, clean)) {
                        false
                    } else if (isPackagedSerialItem(found)) {
                        val matchedSerial = GoldBarcodeUtil.resolveMatchedActiveSerial(found, clean)
                        matchedSerial != null && scannedSerialKeys[found.id].orEmpty().contains(matchedSerial)
                    } else {
                        isItemCounted(found)
                    }
                } else {
                    excessBarcodes.any { normalizeBarcode(it).equals(clean, ignoreCase = true) }
                }
            },
            onBarcodeScanned = { barcode ->
                processScannedBarcode(barcode)
            },
            onDismiss = {
                isContinuousCameraOpen = false
            }
        )
    }

    // دیالوگ تایید ریست کردن شمارش
    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            title = { Text("شروع مجدد انبارگردانی", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
            text = { Text("آیا مایلید تمام اسکن‌های این نوبت انبارگردانی صفر شده و شمارش از ابتدا آغاز شود؟", color = colors.textSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        auditSessionVersion++
                        isBatchMoving = false
                        scannedMap.clear()
                        scannedItemIds.clear()
                        scannedSerialKeys.clear()
                        scannedNonSerialCounts.clear()
                        excessBarcodes.clear()
                        pendingExcessBarcode = null
                        lastScannedOverlayInfo = null
                        scanRevision++
                        lastFeedbackMessage = null
                        showResetConfirmDialog = false
                    }
                ) {
                    Text("بله، صفر کن", color = CrimsonRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmDialog = false }) {
                    Text("انصراف", color = colors.textSecondary)
                }
            },
            containerColor = colors.cardBackground
        )
    }

    // دیالوگ انتقال دسته‌ای اقلام کاملاً شمرده‌شده به موقعیت دیگر (مثلاً انتقال از ویترین به گاوصندوق در پایان روز)
    if (showBatchMoveDialog) {
        val allowedMoveLocations = remember {
            GoldItemEntity.ALL_LOCATIONS.filter {
                it != GoldItemEntity.LOCATION_RETURNED && it != GoldItemEntity.LOCATION_MELTING
            }
        }
        val itemsToMove = movableItems.filter { it.location != batchDestinationLocation }
        AlertDialog(
            onDismissRequest = { if (!isBatchMoving) showBatchMoveDialog = false },
            title = { Text("انتقال گروهی اقلام شمرده‌شده", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "تعداد ${PersianFormatters.toPersianDigits(movableUnitsTotal.toString())} عدد کاملاً شمرده‌شده به وزن ${PersianFormatters.formatWeight(movableWeightTotal)} گرم به کدام موقعیت فیزیکی منتقل شوند؟",
                        color = colors.textSecondary,
                        fontSize = 12.5.sp
                    )
                    if (partialScannedCountForMove > 0) {
                        Text(
                            text = "⚠️ ${PersianFormatters.toPersianDigits(partialScannedCountForMove.toString())} پارت با شمارش ناقص به دلیل جلوگیری از انتقال واحدهای شمارش‌نشده در این انتقال لحاظ نمی‌شود.",
                            color = AmberWarn,
                            fontSize = 11.sp
                        )
                    }
                    if (inactiveExcludedCountForMove > 0) {
                        Text(
                            text = "⚠️ ${PersianFormatters.toPersianDigits(inactiveExcludedCountForMove.toString())} قلم «غیرفعال» از انتقال گروهی مستثنی شده است (تغییر موقعیت فقط برای قطعات فعال مجاز است).",
                            color = AmberWarn,
                            fontSize = 11.sp
                        )
                    }
                    if (returnedExcludedCountForMove > 0) {
                        Text(
                            text = "⚠️ ${PersianFormatters.toPersianDigits(returnedExcludedCountForMove.toString())} قلم «مرجوعی» از انتقال به موقعیت عادی مستثنی شده است.",
                            color = AmberWarn,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    allowedMoveLocations.forEach { loc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isBatchMoving) { batchDestinationLocation = loc }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            androidx.compose.material3.RadioButton(
                                selected = batchDestinationLocation == loc,
                                onClick = { batchDestinationLocation = loc },
                                enabled = !isBatchMoving,
                                colors = androidx.compose.material3.RadioButtonDefaults.colors(selectedColor = GoldPrimary)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = loc, color = colors.textPrimary, fontWeight = if (batchDestinationLocation == loc) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val moveTargetsSnapshot = itemsToMove.toList()
                        val ids = moveTargetsSnapshot.map { it.id }
                        if (ids.isNotEmpty() && !isBatchMoving) {
                            val requestSession = auditSessionVersion
                            val requestAuditLocation = selectedLocation
                            val requestDestLocation = batchDestinationLocation
                            isBatchMoving = true
                            viewModel.updateMultipleItemsLocation(ids, requestDestLocation) { result ->
                                applyStocktakingBatchMoveResult(
                                    isDialogActive = isDialogActive,
                                    requestSession = requestSession,
                                    currentSession = auditSessionVersion,
                                    requestAuditLocation = requestAuditLocation,
                                    requestDestLocation = requestDestLocation,
                                    moveTargetsSnapshot = moveTargetsSnapshot,
                                    result = result,
                                    scannedItemIds = scannedItemIds,
                                    scannedSerialKeys = scannedSerialKeys,
                                    scannedNonSerialCounts = scannedNonSerialCounts,
                                    scannedMap = scannedMap,
                                    onIncrementScanRevision = { scanRevision++ },
                                    onSetBatchMoving = { isBatchMoving = it },
                                    onSetFeedback = { msg, clr ->
                                        lastFeedbackMessage = msg
                                        lastFeedbackColor = clr
                                    },
                                    onCloseBatchMoveDialog = { showBatchMoveDialog = false }
                                )
                            }
                        }
                    },
                    enabled = !isBatchMoving && itemsToMove.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                    modifier = Modifier.testTag("stocktaking_batch_move_confirm_button")
                ) {
                    Text(
                        text = if (isBatchMoving) "در حال انتقال..." else "انتقال به $batchDestinationLocation",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!isBatchMoving) showBatchMoveDialog = false },
                    enabled = !isBatchMoving,
                    modifier = Modifier.testTag("stocktaking_batch_move_cancel_button")
                ) {
                    Text("انصراف", color = colors.textSecondary)
                }
            },
            containerColor = colors.cardBackground
        )
    }
}

/**
 * کارت نمایش خلاصه هر آیتم در لیست انبارگردانی
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AuditItemCard(
    item: GoldItemEntity,
    displayBarcode: String = item.barcode,
    expectedUnits: Int = 1,
    scannedUnits: Int = 0,
    missingSerials: List<String> = emptyList(),
    scannedSerials: List<String> = emptyList(),
    isMissing: Boolean,
    isCounted: Boolean,
    colors: com.example.ui.theme.AppColors,
    onQuickVerify: (() -> Unit)? = null,
    onVerifySerial: ((String) -> Unit)? = null,
    onVerifyAll: (() -> Unit)? = null,
    onUnverify: (() -> Unit)? = null
) {
    val isPartial = scannedUnits > 0 && !isCounted
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCounted || isPartial) colors.cardElevated else colors.cardBackground
        ),
        border = BorderStroke(
            1.dp,
            when {
                isCounted -> EmeraldGlow.copy(alpha = 0.5f)
                isPartial -> AmberWarn.copy(alpha = 0.6f)
                else -> CrimsonRed.copy(alpha = 0.35f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .background(colors.cardBorder.copy(alpha = 0.3f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = item.location,
                                fontSize = 10.sp,
                                color = colors.textSecondary
                            )
                        }
                        if (item.status == GoldItemEntity.STATUS_RETURNED) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .background(CrimsonRed.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "مرجوعی",
                                    fontSize = 9.5.sp,
                                    color = CrimsonRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "بارکد: $displayBarcode",
                            fontSize = 11.sp,
                            color = GoldPrimary,
                            fontWeight = FontWeight.Medium
                        )
                        val isBankCoin = InventoryStockChecker.isStandardBankCoin(item)
                        if (isBankCoin) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(ModernBlue.copy(alpha = 0.15f))
                                    .padding(horizontal = 6.dp, vertical = 1.5.dp)
                            ) {
                                Text(
                                    text = "عددی (سکه بانکی)",
                                    fontSize = 9.5.sp,
                                    color = ModernBlue,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "وزن خالص: ${PersianFormatters.formatWeight(item.netWeight)}g",
                                fontSize = 11.sp,
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "عیار: ${PersianFormatters.toPersianDigits(item.carat.toString())}",
                                fontSize = 10.5.sp,
                                color = colors.textSecondary
                            )
                        }
                    }

                    if (expectedUnits > 1) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "شمارش: ${PersianFormatters.toPersianDigits(scannedUnits.toString())} از ${PersianFormatters.toPersianDigits(expectedUnits.toString())} عدد",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isCounted -> EmeraldGlow
                                isPartial -> AmberWarn
                                else -> CrimsonRed
                            }
                        )
                    }
                }

                if (isCounted) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .background(EmeraldGlow.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("شمرده شد", color = EmeraldGlow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (onUnverify != null) {
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = onUnverify,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "لغو شمارش", tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (onQuickVerify != null) {
                            OutlinedButton(
                                onClick = onQuickVerify,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldPrimary),
                                border = BorderStroke(1.dp, GoldPrimary),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    text = if (expectedUnits > 1) "تایید ۱ عدد" else "تایید دستی",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (onVerifyAll != null) {
                            OutlinedButton(
                                onClick = onVerifyAll,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldGlow),
                                border = BorderStroke(1.dp, EmeraldGlow.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("تایید همه", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (isPartial && onUnverify != null) {
                            IconButton(
                                onClick = onUnverify,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "لغو شمارش", tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            if (isMissing && missingSerials.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "باقی‌مانده:",
                        fontSize = 9.5.sp,
                        color = CrimsonRed,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    missingSerials.take(10).forEach { serial ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(CrimsonRed.copy(alpha = 0.12f))
                                .border(0.6.dp, CrimsonRed.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                .clickable(enabled = onVerifySerial != null) { onVerifySerial?.invoke(serial) }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = serial,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CrimsonRed
                            )
                        }
                    }
                    if (missingSerials.size > 10) {
                        Text(
                            text = "+${PersianFormatters.toPersianDigits((missingSerials.size - 10).toString())} دیگر",
                            fontSize = 9.5.sp,
                            color = colors.textSecondary,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                    }
                }
            }

            if (scannedSerials.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "اسکن‌شده:",
                        fontSize = 9.5.sp,
                        color = EmeraldGlow,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    scannedSerials.take(10).forEach { serial ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(EmeraldGlow.copy(alpha = 0.14f))
                                .border(0.6.dp, EmeraldGlow.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = serial,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldGlow
                            )
                        }
                    }
                    if (scannedSerials.size > 10) {
                        Text(
                            text = "+${PersianFormatters.toPersianDigits((scannedSerials.size - 10).toString())} دیگر",
                            fontSize = 9.5.sp,
                            color = colors.textSecondary,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                    }
                }
            }
        }
    }
}
