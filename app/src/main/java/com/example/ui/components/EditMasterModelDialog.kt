package com.example.ui.components

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.data.db.GoldItemEntity
import com.example.data.util.ImageCompressorUtil
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import java.io.File

private val ModernBlueBorder = Color(0xFF8AB4F8)

private fun createTempCameraUri(context: Context): Uri {
    val tempFile = File(context.cacheDir, "camera_model_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        tempFile
    )
}

/**
 * دیالوگ ویرایش مشخصات مدل اصلی طلا (Parent ID)
 * با استایل، چیدمان و ویجت‌های کامپوز دقیقاً منطبق با صفحه ثبت ورود قطعه طلا به انبار (GoldInputField، Dropdown Spinner سازنده و انتخاب دسته‌ها)
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun EditMasterModelDialog(
    item: GoldItemEntity,
    categories: List<String>,
    manufacturers: List<String>,
    hasInvoiceHistory: Boolean = false,
    familyId: Long = if (item.parentId > 0L) item.parentId else item.id,
    familyPartCount: Int = 1,
    initialIsActive: Boolean = item.isActive,
    isInActiveSaleCart: Boolean = false,
    onDismiss: () -> Unit,
    onOpenManageCategories: () -> Unit,
    onSave: (
        newTitle: String,
        newCategory: String,
        newManufacturer: String,
        newNotes: String,
        newImageUri: String,
        isActive: Boolean,
        newCarat: Int?,
        newUnitWeight: Double?
    ) -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current

    fun isCoinCat(cat: String): Boolean = cat.contains("سکه") || cat.contains("پارسیان")
    fun isIngotOrMeltedCat(cat: String): Boolean = cat.contains("شمش") || cat.contains("آبشده")
    fun isJewelryCat(cat: String): Boolean = !isCoinCat(cat) && !isIngotOrMeltedCat(cat)

    val initialCategory = remember(item.goldType, item.title, categories) {
        val raw = item.goldType.trim()
        val itemTitle = item.title.trim()
        when {
            categories.contains(raw) -> raw
            raw == "COIN" || itemTitle.contains("سکه") || itemTitle.contains("پارسیان") ->
                categories.firstOrNull { it.contains("سکه") } ?: "سکه"
            raw == "شمش" || raw.equals("GOLD_INGOT", ignoreCase = true) || raw.equals("INGOT", ignoreCase = true) || itemTitle.startsWith("شمش") ->
                categories.firstOrNull { it == "شمش" || it.contains("شمش") } ?: "شمش"
            raw == "GOLD_MELTED" || raw == "MELTED" || itemTitle.contains("آبشده") ->
                categories.firstOrNull { it.contains("آبشده") } ?: "آبشده"
            raw == "GOLD_18K" ->
                categories.firstOrNull { itemTitle.contains(it) }
                    ?: categories.firstOrNull { it.contains("مصنوع") || it.contains("طلا") }
                    ?: categories.firstOrNull { isJewelryCat(it) }
                    ?: "سرویس"
            else ->
                categories.firstOrNull { itemTitle.contains(it) }
                    ?: categories.firstOrNull { it.contains(raw) }
                    ?: raw.ifBlank { categories.firstOrNull() ?: "سرویس" }
        }
    }

    val coinTypesList = remember {
        listOf(
            "سکه تمام امامی",
            "سکه بهار آزادی",
            "نیم سکه بهار آزادی",
            "ربع سکه بهار آزادی",
            "سکه گرمی",
            "سکه پارسیان"
        )
    }
    val matchedInitialCoin = remember(item.title, coinTypesList) {
        when {
            item.title.contains("پارسیان") -> "سکه پارسیان"
            else -> coinTypesList
                .filter { it != "سکه پارسیان" }
                .sortedByDescending { it.length }
                .firstOrNull { item.title.contains(it) || it.contains(item.title) }
        }
    }

    var title by remember { mutableStateOf(item.title) }
    var selectedCategory by remember { mutableStateOf(initialCategory) }
    var selectedCoinTypeChip by remember { mutableStateOf(matchedInitialCoin ?: "") }
    var imageUri by remember { mutableStateOf(item.imageUri) }
    val unsavedImageProtectionToken = remember { "form_edit_master_${java.util.UUID.randomUUID()}" }
    androidx.compose.runtime.DisposableEffect(imageUri) {
        if (imageUri.isNotBlank()) {
            com.example.data.util.ProductImageStorage.protectImages(unsavedImageProtectionToken, listOf(imageUri))
        } else {
            com.example.data.util.ProductImageStorage.unprotectImages(unsavedImageProtectionToken)
        }
        onDispose {
            com.example.data.util.ProductImageStorage.unprotectImages(unsavedImageProtectionToken)
        }
    }
    var itemCarat by remember { mutableStateOf(item.carat.toString()) }
    val isIngotOrParsianInit = item.title.contains("پارسیان") || item.goldType.contains("پارسیان") ||
        item.title.trim().startsWith("شمش") || item.goldType.trim() == "شمش" ||
        item.goldType.trim().equals("GOLD_INGOT", ignoreCase = true)
    val resolvedUnitWeightInit = if (isIngotOrParsianInit && item.weight > 0.0 && item.quantity > 1) {
        val divided = item.weight / item.quantity.toDouble()
        val opts = if (item.title.contains("پارسیان") || item.goldType.contains("پارسیان")) {
            ParsianWeightOption.ALL_OPTIONS.map { it.weightGrams }
        } else {
            IngotWeightOption.ALL_OPTIONS.map { it.weightGrams }
        }
        val matchesDiv = opts.any { kotlin.math.abs(it - divided) < 0.001 }
        val matchesRaw = opts.any { kotlin.math.abs(it - item.weight) < 0.001 }
        if (matchesDiv) divided else if (matchesRaw) item.weight else divided
    } else {
        item.weight
    }
    var parsianWeight by remember { mutableStateOf(if (resolvedUnitWeightInit > 0) resolvedUnitWeightInit.toString() else "1.0") }
    val isParsianCoin = selectedCategory.contains("پارسیان") ||
        (selectedCategory == "سکه" && (
            selectedCoinTypeChip == "سکه پارسیان" ||
                (hasInvoiceHistory && (title.contains("پارسیان") || item.title.contains("پارسیان"))) ||
                (!hasInvoiceHistory && selectedCoinTypeChip.isBlank() && title.contains("پارسیان"))
            ))

    val isInitialJewelry = remember(initialCategory) { isJewelryCat(initialCategory) }
    val canChangeMainCategory = isInitialJewelry && !hasInvoiceHistory
    val displayedCategories = remember(categories, selectedCategory, isInitialJewelry, hasInvoiceHistory) {
        when {
            hasInvoiceHistory || !isInitialJewelry -> listOf(selectedCategory)
            else -> categories.filter { isJewelryCat(it) || it == selectedCategory }
                .ifEmpty { listOf(selectedCategory) }
        }
    }

    // تفکیک سازنده و یادداشت کاربر از فیلد notes
    val existingManufacturer = remember(item.notes) {
        if (item.notes.contains("سازنده:")) {
            item.notes.substringAfter("سازنده:").substringBefore("|").trim()
        } else ""
    }
    val existingUserNotes = remember(item.notes) {
        item.notes
            .split("|")
            .map { it.trim() }
            .filterNot { it.startsWith("سازنده:") || it.startsWith("اجرت خرید:") }
            .filter { it.isNotBlank() }
            .joinToString(" | ")
    }

    var selectedManufacturer by remember { mutableStateOf(existingManufacturer) }
    var notes by remember { mutableStateOf(existingUserNotes) }
    var isActive by remember(item.id, initialIsActive) { mutableStateOf(initialIsActive) }
    var showManageManufacturersDialog by remember { mutableStateOf(false) }
    var currentManufacturers by remember { mutableStateOf(manufacturers) }
    var showConfirmSaveDialog by remember { mutableStateOf(false) }

    val categorySuggestions = remember(selectedCategory, context) {
        com.example.data.preferences.InventorySuggestionPreferences.getSuggestionsForCategory(context, selectedCategory)
    }

    val imageScope = rememberCoroutineScope()
    var isCompressingImage by remember { mutableStateOf(false) }
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = tempCameraUri
        if (success && capturedUri != null) {
            isCompressingImage = true
            imageScope.launch {
                val savedInternalUri = ImageCompressorUtil.compressAndSaveImageAsync(
                    context = context,
                    sourceUri = capturedUri,
                    protectToken = unsavedImageProtectionToken
                )
                if (savedInternalUri != null) {
                    imageUri = savedInternalUri
                }
                isCompressingImage = false
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isCompressingImage = true
            imageScope.launch {
                val savedInternalUri = ImageCompressorUtil.compressAndSaveImageAsync(
                    context = context,
                    sourceUri = uri,
                    protectToken = unsavedImageProtectionToken
                )
                if (savedInternalUri != null) {
                    imageUri = savedInternalUri
                }
                isCompressingImage = false
            }
        }
    }

    val isImeVisible = WindowInsets.isImeVisible
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    BackHandler(enabled = isImeVisible) {
        keyboardController?.hide()
        focusManager.clearFocus()
    }

    Dialog(
        onDismissRequest = {
            if (!isImeVisible) {
                onDismiss()
            } else {
                keyboardController?.hide()
                focusManager.clearFocus()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !isImeVisible
        )
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (colors.isDark && colors.isGlass) colors.sheetBackground else if (colors.isDark) Color(0xFF0F1D28) else Color(0xFFFFFFFF)
            ),
            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // هدر دیالوگ دقیقا مطابق استایل ورود کالا
                Text(
                    text = "ویرایش قطعه طلا در انبار",
                    color = GoldPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "مشخصات سطح مدل (عکس، دسته‌بندی، عنوان، سازنده، وضعیت و یادداشت)",
                    color = colors.textSecondary,
                    fontSize = 10.5.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 3.dp),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                // کارت نمایش وضعیت مدل و دکمه فعال / غیرفعال‌سازی همزمان مدل و تمام پارت‌های زیرمجموعه
                val activeRed = Color(0xFFEF4444)
                val statusAccentColor = if (isActive) EmeraldGlow else activeRed
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(statusAccentColor.copy(alpha = 0.08f))
                        .border(1.dp, statusAccentColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "شناسه مدل: ${PersianFormatters.toPersianDigits(familyId.toString())} (${PersianFormatters.toPersianDigits(familyPartCount.coerceAtLeast(1).toString())} پارت)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(statusAccentColor.copy(alpha = 0.18f))
                                .border(1.dp, statusAccentColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .testTag("edit_model_status_badge")
                        ) {
                            Text(
                                text = if (isActive) "وضعیت: فعال" else "وضعیت: غیرفعال",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = statusAccentColor
                            )
                        }
                    }

                    Text(
                        text = if (isActive) {
                            "این مدل و تمام پارت‌های زیرمجموعه آن در انبار و بخش فروش فعال هستند."
                        } else {
                            "این مدل و تمام پارت‌های زیرمجموعه آن غیرفعال هستند و در بخش فروش با اسکن بارکد یا دستی پیدا نمی‌شوند."
                        },
                        fontSize = 10.5.sp,
                        lineHeight = 16.sp,
                        color = colors.textSecondary
                    )

                    if (isActive && isInActiveSaleCart) {
                        Text(
                            text = "⚠️ یکی از پارت‌های این مدل هم‌اکنون در سبد فاکتور فروش باز قرار دارد و تا نهایی یا لغو شدن فاکتور امکان غیرفعال کردن وجود ندارد.",
                            fontSize = 10.5.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFF59E0B)
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            if (isActive && isInActiveSaleCart) {
                                android.widget.Toast.makeText(
                                    context,
                                    "این مدل دارای پارت در سبد فاکتور فروش باز است؛ ابتدا فاکتور را نهایی یا لغو کنید.",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            } else {
                                isActive = !isActive
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (isActive) activeRed.copy(alpha = 0.7f) else EmeraldGlow.copy(alpha = 0.8f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isActive) activeRed.copy(alpha = 0.10f) else EmeraldGlow.copy(alpha = 0.12f),
                            contentColor = if (isActive) activeRed else EmeraldGlow
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("toggle_model_active_button")
                    ) {
                        Icon(
                            imageVector = if (isActive) Icons.Default.Block else Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isActive) "غیرفعال کردن مدل و تمام پارت‌ها" else "فعال کردن مدل و تمام پارت‌ها",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // دکمه انتخاب عکس محصول (گالری و دوربین با فشرده‌سازی WebP)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.cardElevated)
                                .border(1.5.dp, GoldPrimary.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isCompressingImage) {
                                CircularProgressIndicator(
                                    color = GoldPrimary,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(26.dp)
                                )
                            } else if (imageUri.isNotBlank()) {
                                ProductThumbnailImage(
                                    imageRef = imageUri,
                                    contentDescription = "عکس محصول",
                                    contentScale = ContentScale.Crop,
                                    preferThumbnail = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.AddAPhoto,
                                    contentDescription = null,
                                    tint = GoldPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.cardElevated),
                                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.8f)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("گالری", fontSize = 11.sp, color = GoldPrimary, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    try {
                                        val tempUri = createTempCameraUri(context)
                                        tempCameraUri = tempUri
                                        cameraLauncher.launch(tempUri)
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("دوربین 📷", fontSize = 11.sp, color = Color.Black, fontWeight = FontWeight.Bold)
                            }

                            if (imageUri.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { imageUri = "" },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("حذف عکس", fontSize = 10.5.sp)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // انتخاب دسته‌بندی با دکمه مدیریت دسته‌ها (فقط دسته‌بندی‌های مجاز نمایش داده می‌شوند)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("دسته‌بندی طلا:", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    if (canChangeMainCategory) {
                        TextButton(onClick = onOpenManageCategories) {
                            Icon(Icons.Default.Settings, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("مدیریت دسته‌ها", fontSize = 11.5.sp, color = GoldPrimary)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    displayedCategories.forEach { cat ->
                        val isSelected = selectedCategory == cat
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                if (canChangeMainCategory) {
                                    selectedCategory = cat
                                }
                            },
                            label = { Text(cat, fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldPrimary,
                                selectedLabelColor = Color.Black
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = if (isSelected) GoldPrimary else if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder,
                                borderWidth = 1.5.dp
                            )
                        )
                    }
                }

                // ۱. انتخاب نوع سکه (در صورت وجود سابقه فاکتور، سایر سکه‌ها مخفی می‌شوند)
                if (selectedCategory == "سکه") {
                    val displayedCoinList = remember(hasInvoiceHistory, matchedInitialCoin, coinTypesList) {
                        if (hasInvoiceHistory) {
                            if (matchedInitialCoin != null) listOf(matchedInitialCoin) else emptyList()
                        } else {
                            coinTypesList
                        }
                    }
                    if (displayedCoinList.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("نوع سکه:", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            displayedCoinList.forEach { coinName ->
                                val isSel = if (hasInvoiceHistory) true else selectedCoinTypeChip == coinName
                                FilterChip(
                                    selected = isSel,
                                    onClick = {
                                        if (!hasInvoiceHistory) {
                                            selectedCoinTypeChip = coinName
                                            title = coinName
                                            if (coinName == "سکه پارسیان") {
                                                itemCarat = "750"
                                                val parsedW = PersianFormatters.parseAmount(parsianWeight)
                                                val isValidParsianOpt = ParsianWeightOption.ALL_OPTIONS.any {
                                                    kotlin.math.abs(it.weightGrams - parsedW) < 0.001
                                                }
                                                if (parsedW <= 0.0 || !isValidParsianOpt) {
                                                    parsianWeight = "1.0"
                                                }
                                            } else {
                                                itemCarat = "900"
                                            }
                                        }
                                    },
                                    label = { Text(coinName, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GoldPrimary.copy(alpha = 0.25f),
                                        selectedLabelColor = GoldPrimary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSel,
                                        borderColor = if (isSel) GoldPrimary else if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder,
                                        borderWidth = 1.5.dp
                                    )
                                )
                            }
                        }
                    }
                }

                // ۲. انتخاب عیار شمش (فقط برای شمش؛ عیار و وزن آبشده در پارت‌های کارتکس نگهداری می‌شود)
                if (selectedCategory == "شمش") {
                    val caratOptions = listOf("۲۴ عیار (۹۹۹)" to "999", "۱۸ عیار (۷۵۰)" to "750")
                    val displayedCaratOptions = remember(hasInvoiceHistory, itemCarat) {
                        if (hasInvoiceHistory) {
                            caratOptions.filter { it.second == itemCarat }
                                .ifEmpty { listOf("عیار ${PersianFormatters.toPersianDigits(itemCarat)}" to itemCarat) }
                        } else {
                            caratOptions
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("عیار شمش / آبشده:", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        displayedCaratOptions.forEach { (label, cValue) ->
                            val isSel = itemCarat == cValue
                            FilterChip(
                                selected = isSel,
                                onClick = {
                                    if (!hasInvoiceHistory) {
                                        itemCarat = cValue
                                        val defaultIngotTitles = setOf("شمش", "شمش ۲۴ عیار (۹۹۹)", "شمش ۱۸ عیار (۷۵۰)")
                                        if (title.isBlank() || title.trim() in defaultIngotTitles) {
                                            title = "شمش $label"
                                        }
                                    }
                                },
                                label = { Text(label, fontSize = 11.5.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldPrimary.copy(alpha = 0.25f),
                                    selectedLabelColor = GoldPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSel,
                                    borderColor = if (isSel) GoldPrimary else if (colors.isDark && colors.isGlass) colors.cardBorder else ModernBlueBorder,
                                    borderWidth = 1.5.dp
                                )
                            )
                        }
                    }
                }

                // ۳. وزن سکه پارسیان (اگر پارسیان انتخاب شده باشد) یا وزن شمش (اگر شمش انتخاب شده باشد)
                if (isParsianCoin) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("وزن سکه پارسیان:", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    ParsianWeightSpinner(
                        selectedWeightInput = parsianWeight,
                        onWeightSelected = { parsianWeight = it },
                        readOnly = hasInvoiceHistory,
                        onReadOnlyClick = {
                            android.widget.Toast.makeText(
                                context,
                                "این کالا سابقه فاکتور دارد و تغییر وزن آن مجاز نیست.",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (selectedCategory == "شمش") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("وزن شمش:", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    IngotWeightSpinner(
                        selectedWeightInput = parsianWeight,
                        onWeightSelected = { parsianWeight = it },
                        readOnly = hasInvoiceHistory,
                        onReadOnlyClick = {
                            android.widget.Toast.makeText(
                                context,
                                "این کالا سابقه فاکتور دارد و تغییر وزن آن مجاز نیست.",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // عنوان / مدل قطعه با استفاده از کامپوننت GoldInputField و پیشنهادات هوشمند
                GoldInputField(
                    label = "عنوان / مدل قطعه (مثلاً النگو آینه‌ای، کارتیه)",
                    value = title,
                    onValueChange = { title = it },
                    trailingIcon = Icons.Default.Info,
                    iconTint = GoldLight,
                    keyboardType = KeyboardType.Text,
                    visualTransformation = VisualTransformation.None,
                    suggestion = categorySuggestions.title,
                    suggestions = categorySuggestions.titleList,
                    onApplySuggestion = { title = it },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                // سازنده طلا / برند با دکمه مدیریت سازندگان و منوی Spinner شکیل (دقیقاً مشابه صفحه ثبت ورود طلا)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("سازنده طلا / برند:", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { showManageManufacturersDialog = true }) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("مدیریت سازندگان", fontSize = 11.5.sp, color = GoldPrimary)
                    }
                }

                var expandedManufacturerDropdown by remember { mutableStateOf(false) }
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (colors.isDark && colors.isGlass) colors.inputBackground else if (colors.isDark) Color(0xFF132230) else Color(0xFFF8F5EE))
                            .border(
                                width = 1.dp,
                                color = if (expandedManufacturerDropdown) GoldPrimary.copy(alpha = 0.85f) else if (colors.isDark && colors.isGlass) colors.inputBorder else ModernBlueBorder.copy(alpha = 0.40f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { expandedManufacturerDropdown = !expandedManufacturerDropdown }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storefront,
                                contentDescription = null,
                                tint = if (selectedManufacturer.isNotBlank()) GoldPrimary else colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = selectedManufacturer.ifBlank { "انتخاب سازنده طلا..." },
                                color = if (selectedManufacturer.isNotBlank()) colors.textPrimary else colors.textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = if (selectedManufacturer.isNotBlank()) FontWeight.Bold else FontWeight.Normal
                            )
                        }

                        Icon(
                            imageVector = if (expandedManufacturerDropdown) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                            contentDescription = "باز کردن منوی سازندگان",
                            tint = GoldPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = expandedManufacturerDropdown,
                        onDismissRequest = { expandedManufacturerDropdown = false },
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .background(colors.cardElevated)
                    ) {
                        DropdownMenuItem(
                            text = { Text("--- بدون مشخص کردن سازنده ---", fontSize = 12.sp, color = colors.textSecondary) },
                            onClick = {
                                selectedManufacturer = ""
                                expandedManufacturerDropdown = false
                            }
                        )
                        currentManufacturers.forEach { mfg ->
                            DropdownMenuItem(
                                text = { Text(mfg, fontSize = 12.5.sp, color = colors.textPrimary, fontWeight = FontWeight.Bold) },
                                onClick = {
                                    selectedManufacturer = mfg
                                    expandedManufacturerDropdown = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // توضیحات و یادداشت با استایل GoldInputField
                GoldInputField(
                    label = "توضیحات و یادداشت تکمیلی مدل",
                    value = notes,
                    onValueChange = { notes = it },
                    trailingIcon = Icons.Default.Notes,
                    iconTint = GoldLight,
                    keyboardType = KeyboardType.Text,
                    visualTransformation = VisualTransformation.None,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                // دکمه‌های عملیاتی: انصراف و ذخیره تغییرات
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("انصراف", color = colors.textSecondary, fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            val isIngotCat = selectedCategory == "شمش" || selectedCategory.contains("شمش")
                            if (!hasInvoiceHistory && (isParsianCoin || isIngotCat)) {
                                val parsedUnitW = PersianFormatters.parseAmount(parsianWeight)
                                if (parsedUnitW <= 0.0) {
                                    android.widget.Toast.makeText(
                                        context,
                                        "لطفاً وزن معتبر برای قطعه انتخاب کنید.",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                    return@Button
                                }
                            }
                            showConfirmSaveDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("ذخیره تغییرات", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // دیالوگ تأیید ذخیره تغییرات مدل
        if (showConfirmSaveDialog) {
            AlertDialog(
                onDismissRequest = { showConfirmSaveDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = GoldPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Text(
                        text = "تأیید ذخیره تغییرات",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = colors.textPrimary
                    )
                },
                text = {
                    val statusLabel = if (isActive) "فعال" else "غیرفعال"
                    Text(
                        text = "آیا از ذخیره تغییرات اعمال‌شده در مشخصات این مدل طلا و تمام پارت‌های زیرمجموعه آن (وضعیت: $statusLabel) اطمینان دارید؟",
                        fontSize = 12.5.sp,
                        color = colors.textSecondary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showConfirmSaveDialog = false
                            val cleanTitle = title.trim().ifBlank { item.title }
                            val isCoinCat = selectedCategory == "سکه" || selectedCategory.contains("سکه") || selectedCategory.contains("پارسیان")
                            val isBankCoinNow = isCoinCat && !isParsianCoin
                            val isIngotCat = selectedCategory == "شمش" || selectedCategory.contains("شمش")
                            val canEditTechnicalSpecs = !hasInvoiceHistory && (isIngotCat || isCoinCat)
                            val resolvedNewCarat: Int? = if (canEditTechnicalSpecs) {
                                when {
                                    isParsianCoin -> 750
                                    isBankCoinNow -> 900
                                    isIngotCat -> itemCarat.toIntOrNull()?.takeIf { it > 0 } ?: item.carat
                                    else -> null
                                }
                            } else null
                            val resolvedNewUnitWeight: Double? = when {
                                !hasInvoiceHistory && (isParsianCoin || isIngotCat) ->
                                    PersianFormatters.parseAmount(parsianWeight).takeIf { it > 0.0 }
                                canEditTechnicalSpecs && isBankCoinNow -> 0.0
                                else -> null
                            }
                            onSave(
                                cleanTitle,
                                selectedCategory.trim().ifBlank { item.goldType },
                                selectedManufacturer.trim(),
                                notes.trim(),
                                imageUri.trim(),
                                isActive,
                                resolvedNewCarat,
                                resolvedNewUnitWeight
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("تأیید", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirmSaveDialog = false }) {
                        Text("انصراف", color = colors.textSecondary, fontSize = 12.sp)
                    }
                },
                containerColor = colors.cardElevated,
                shape = RoundedCornerShape(14.dp)
            )
        }

        if (showManageManufacturersDialog) {
            ManageManufacturersSimpleDialog(
                manufacturers = currentManufacturers,
                onAddManufacturer = { newMfg ->
                    if (newMfg.isNotBlank() && !currentManufacturers.contains(newMfg)) {
                        currentManufacturers = currentManufacturers + newMfg.trim()
                        selectedManufacturer = newMfg.trim()
                    }
                },
                onDeleteManufacturer = { mfg ->
                    currentManufacturers = currentManufacturers.filter { it != mfg }
                    if (selectedManufacturer == mfg) selectedManufacturer = ""
                },
                onDismiss = { showManageManufacturersDialog = false }
            )
        }
    }
}

@Composable
private fun ManageManufacturersSimpleDialog(
    manufacturers: List<String>,
    onAddManufacturer: (String) -> Unit,
    onDeleteManufacturer: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newManufacturerName by remember { mutableStateOf("") }
    val colors = LocalAppColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "مدیریت سازندگان طلا و برندها",
                color = GoldPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newManufacturerName,
                        onValueChange = { newManufacturerName = it },
                        label = { Text("نام سازنده جدید", fontSize = 11.5.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoldPrimary,
                            unfocusedBorderColor = colors.cardBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    Button(
                        onClick = {
                            if (newManufacturerName.isNotBlank()) {
                                onAddManufacturer(newManufacturerName.trim())
                                newManufacturerName = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("افزودن", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Text("لیست سازندگان موجود:", color = colors.textSecondary, fontSize = 11.sp)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(manufacturers) { mfg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.cardBackground)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = mfg, fontSize = 12.sp, color = colors.textPrimary)
                            IconButton(
                                onClick = { onDeleteManufacturer(mfg) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "حذف سازنده",
                                    tint = Color(0xFFEF4444),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("تأیید و بستن", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = colors.cardElevated,
        shape = RoundedCornerShape(14.dp)
    )
}
