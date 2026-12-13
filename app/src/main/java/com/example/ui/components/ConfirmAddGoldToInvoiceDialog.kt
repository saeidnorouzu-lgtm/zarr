package com.example.ui.components

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.db.GoldItemEntity
import com.example.data.model.GoldType
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.viewmodel.CalculatorUiState

/**
 * مودال دیالوگ تأییدیه افزودن قطعه طلا به فاکتور
 * نمایش مشخصات، موجودی انبار، تعداد جهت فروش (پیش‌فرض ۰) و کنترل‌های اعتبارسنجی
 */
@Composable
fun ConfirmAddGoldToInvoiceDialog(
    uiState: CalculatorUiState,
    matchedInventoryItem: GoldItemEntity? = null,
    itemImageUri: String? = null,
    onConfirm: (saleCount: Int, customTitle: String?, itemDescription: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val result = uiState.result

    var showWeightWarningDialog by remember { mutableStateOf(false) }
    var showFullImageDialog by remember { mutableStateOf(false) }
    var imageScale by remember { mutableStateOf(1f) }
    var imageOffsetX by remember { mutableStateOf(0f) }
    var imageOffsetY by remember { mutableStateOf(0f) }

    val grossWeight = PersianFormatters.parseAmount(uiState.weightInput)
    val stoneDeduction = PersianFormatters.parseAmount(uiState.stoneDeductionInput)
    val netWeight = (grossWeight - stoneDeduction).coerceAtLeast(0.0)
    val wagePercent = PersianFormatters.parseAmount(uiState.wagePercentInput)
    val profitPercent = PersianFormatters.parseAmount(uiState.profitPercentInput)
    val isBuyMode = uiState.invoiceMode == com.example.ui.viewmodel.InvoiceMode.BUY
    val finalPrice: Long = if (isBuyMode) (result?.finalBuyPrice ?: 0L) else (result?.finalSellPrice ?: 0L)

    val isCoin = uiState.goldType == GoldType.COIN
    val isParsian = isCoin && uiState.selectedCoinType == com.example.data.model.CoinType.PARSIAN
    val isStandardCoin = isCoin && !isParsian
    val isIngot = uiState.goldType == GoldType.GOLD_INGOT

    val hasInventoryMatch = matchedInventoryItem != null
    val matchingCartItems = remember(uiState.invoiceGoldItems, matchedInventoryItem) {
        if (matchedInventoryItem == null) {
            emptyList()
        } else {
            uiState.invoiceGoldItems.filter { it.containsAnyBatchMatch(matchedInventoryItem) }
        }
    }
    val inCartCount = if (matchedInventoryItem == null) 0 else matchingCartItems.sumOf { cartItem ->
        val serials = cartItem.resolvedSerialList()
        val matchedForBatch = serials.count {
            com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(matchedInventoryItem, it)
        }
        if (matchedForBatch > 0 && serials.size >= cartItem.count.coerceAtLeast(1)) matchedForBatch
        else cartItem.count.coerceAtLeast(1)
    }
    val inCartWeight = if (matchedInventoryItem == null) 0.0 else matchingCartItems.sumOf { cartItem ->
        val serials = cartItem.resolvedSerialList()
        val matchedForBatch = serials.count {
            com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(matchedInventoryItem, it)
        }
        if (matchedForBatch > 0 && serials.size >= cartItem.count.coerceAtLeast(1) && cartItem.count > 0) {
            (cartItem.grossWeight.coerceAtLeast(0.0) / cartItem.count.toDouble()) * matchedForBatch
        } else {
            cartItem.grossWeight.coerceAtLeast(0.0)
        }
    }

    val remainingInventoryCount = ((matchedInventoryItem?.quantity ?: 0) - inCartCount).coerceAtLeast(0)
    val ingotUnitW = PersianFormatters.parseAmount(uiState.ingotUnitWeightInput).let { unit ->
        if (unit > 0.0) unit else matchedInventoryItem?.let {
            if (it.quantity > 1) it.weight / it.quantity else it.weight
        } ?: 0.0
    }
    val parsianUnitW = PersianFormatters.parseAmount(uiState.parsianUnitWeightInput).let { unit ->
        if (unit > 0.0) unit else matchedInventoryItem?.let {
            if (it.quantity > 1) it.weight / it.quantity else it.weight
        } ?: 0.0
    }
    val isLegacySingleIngotWeight = isIngot && matchedInventoryItem != null &&
        matchedInventoryItem.quantity > 1 &&
        IngotWeightOption.ALL_OPTIONS.any {
            kotlin.math.abs(it.weightGrams - matchedInventoryItem.weight) < 0.001
        } &&
        kotlin.math.abs(matchedInventoryItem.weight - ingotUnitW) < 0.001
    val isLegacySingleParsianWeight = isParsian && matchedInventoryItem != null &&
        matchedInventoryItem.quantity > 1 &&
        ParsianWeightOption.ALL_OPTIONS.any {
            kotlin.math.abs(it.weightGrams - matchedInventoryItem.weight) < 0.001
        } &&
        kotlin.math.abs(matchedInventoryItem.weight - parsianUnitW) < 0.001
    val remainingInventoryWeight = if (matchedInventoryItem == null) {
        0.0
    } else if (isLegacySingleIngotWeight) {
        (ingotUnitW * remainingInventoryCount).coerceAtLeast(0.0)
    } else if (isLegacySingleParsianWeight) {
        (parsianUnitW * remainingInventoryCount).coerceAtLeast(0.0)
    } else {
        (matchedInventoryItem.weight - inCartWeight).coerceAtLeast(0.0)
    }

    val stockStatus = remember(matchedInventoryItem) {
        matchedInventoryItem?.let { com.example.data.util.InventoryStockChecker.checkStock(it) }
    }
    val scannedSerialNorm = com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(uiState.scannedBarcode.orEmpty())
    val allCartUsedSerials = remember(uiState.invoiceGoldItems) {
        uiState.invoiceGoldItems
            .flatMap { it.resolvedSerialList() }
            .map { com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(it) }
            .filter { it.isNotBlank() }
            .toSet()
    }
    val isScannedSerialAlreadySoldOrUsed = matchedInventoryItem != null && scannedSerialNorm.isNotBlank() && (
        com.example.data.util.GoldBarcodeUtil.isSpecificSerialSold(matchedInventoryItem, scannedSerialNorm) ||
            (com.example.data.util.GoldBarcodeUtil.isPackagedSerialCategory(matchedInventoryItem.goldType, matchedInventoryItem.title, matchedInventoryItem.barcode) &&
                allCartUsedSerials.contains(scannedSerialNorm))
        )
    val isOutOfStock = (stockStatus?.isOutOfStock == true) ||
        isScannedSerialAlreadySoldOrUsed ||
        (hasInventoryMatch && remainingInventoryCount <= 0) ||
        (hasInventoryMatch && !isStandardCoin && remainingInventoryWeight <= 0.001)

    val isMelted = uiState.goldType == GoldType.GOLD_MELTED
    val isPackagedScannedQtyLocked = !isBuyMode && !uiState.scannedBarcode.isNullOrBlank() && (isCoin || isIngot)
    val saleCount = if (isMelted || isPackagedScannedQtyLocked) {
        1
    } else {
        PersianFormatters.normalizeToEnglishDigits(uiState.quantityInput)
            .filter { it.isDigit() }
            .toIntOrNull()
            ?.coerceAtLeast(1) ?: 1
    }
    val isAddEnabled = !isOutOfStock && saleCount > 0 && (if (isStandardCoin) true else grossWeight > 0.0)

    val isWeightExceeded = !isStandardCoin && hasInventoryMatch && !isOutOfStock && grossWeight > remainingInventoryWeight + 0.001
    val isCountExceeded = hasInventoryMatch && !isOutOfStock && saleCount > remainingInventoryCount

    val itemTitle = if (uiState.invoiceItemTitleInput.isNotBlank()) {
        uiState.invoiceItemTitleInput.trim()
    } else {
        when (uiState.goldType) {
            GoldType.COIN -> uiState.selectedCoinType.title
            GoldType.GOLD_MELTED -> "طلای آبشده"
            GoldType.GOLD_INGOT -> {
                val matchedIngotOpt = IngotWeightOption.ALL_OPTIONS.find {
                    kotlin.math.abs(it.weightGrams - ingotUnitW) < 0.001
                }
                if (matchedIngotOpt != null) "شمش ${matchedIngotOpt.label}" else "شمش طلا"
            }
            GoldType.GOLD_24K -> "طلای ۲۴ عیار"
            GoldType.GOLD_NO_WAGE -> "طلای بدون اجرت"
            else -> if (isBuyMode) "طلای ۱۸ عیار خریداری‌شده" else "مصنوع طلای ۱۸ عیار"
        }
    }
    var editableTitle by remember(itemTitle) { mutableStateOf(itemTitle) }
    var itemDescription by remember { mutableStateOf("") }

    val resolvedImageUri = itemImageUri?.ifBlank { null }
        ?: matchedInventoryItem?.imageUri?.ifBlank { null }
        ?: uiState.currentItemImageUri?.ifBlank { null }

    Dialog(
        onDismissRequest = {
            if (showFullImageDialog) {
                showFullImageDialog = false
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = !showFullImageDialog
        )
    ) {
        if (showFullImageDialog) {
            BackHandler {
                showFullImageDialog = false
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val configuration = LocalConfiguration.current
            val isLandscapeTablet = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE &&
                configuration.smallestScreenWidthDp >= 600
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.70f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!showFullImageDialog) onDismiss()
                        }
                        .systemBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(
                            start = if (isLandscapeTablet) 0.dp else 16.dp,
                            end = if (isLandscapeTablet) 0.dp else 16.dp,
                            top = 20.dp,
                            bottom = 75.dp
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val maxDialogHeight = (maxHeight - 20.dp).coerceAtLeast(220.dp)
                    Surface(
                        modifier = Modifier
                            .then(
                                if (isLandscapeTablet) {
                                    Modifier.fillMaxWidth(0.50f)
                                } else {
                                    Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 480.dp)
                                }
                            )
                            .heightIn(max = maxDialogHeight)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.5.dp, GoldPrimary, RoundedCornerShape(22.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { /* عدم بستن با لمس محتوای دیالوگ */ },
                        color = colors.cardElevated,
                        shape = RoundedCornerShape(22.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // تصویر کالا یا آیکون سبد خرید
                            if (!resolvedImageUri.isNullOrBlank()) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(colors.cardBackground)
                                        .border(2.dp, GoldPrimary, RoundedCornerShape(16.dp))
                                        .clickable {
                                            imageScale = 1f
                                            imageOffsetX = 0f
                                            imageOffsetY = 0f
                                            showFullImageDialog = true
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    ProductThumbnailImage(
                                        imageRef = resolvedImageUri,
                                        contentDescription = "عکس قطعه طلا",
                                        contentScale = ContentScale.Crop,
                                        preferThumbnail = true,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    // نشان ذره‌بین روی تصویر
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(3.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.80f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ZoomIn,
                                            contentDescription = "بزرگ‌نمایی عکس",
                                            tint = GoldPrimary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            } else {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(GoldPrimary.copy(alpha = 0.16f))
                                    .border(1.dp, GoldPrimary.copy(alpha = 0.4f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddShoppingCart,
                                    contentDescription = null,
                                    tint = GoldPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "تأیید افزودن طلا به فاکتور",
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "مشخصات و تنظیمات تعداد جهت درج در ${if (isBuyMode) "فاکتور خرید" else "فاکتور فروش"}:",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp,
                                textAlign = TextAlign.Center
                            )
                        }

                        // وضعیت موجودی انبار: فقط در صورت اسکن یا وارد کردن بارکد انبار نمایش داده می‌شود
                        if (hasInventoryMatch && matchedInventoryItem != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(GoldPrimary.copy(alpha = 0.08f))
                                    .border(1.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                    .padding(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "📦 وضعیت موجودی در انبار:",
                                        color = GoldPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    ConfirmRowItem(
                                        label = "عنوان محصول:",
                                        value = matchedInventoryItem.title.ifBlank { "کالای انبار" },
                                        colors = colors,
                                        isBold = true,
                                        valueColor = GoldPrimary,
                                        valueFontSize = 13.5.sp
                                    )
                                    ConfirmRowItem(
                                        label = "بارکد محصول:",
                                        value = matchedInventoryItem.barcode,
                                        colors = colors,
                                        isBold = true,
                                        valueFontSize = 14.sp
                                    )
                                    ConfirmRowItem(
                                        label = "تعداد باقی‌مانده در انبار:",
                                        value = "${PersianFormatters.toPersianDigits(remainingInventoryCount.toString())} عدد",
                                        colors = colors,
                                        isBold = true,
                                        valueFontSize = 15.sp
                                    )
                                    ConfirmRowItem(
                                        label = "وزن باقی‌مانده در انبار:",
                                        value = "${PersianFormatters.toPersianDigits(String.format("%.3f", remainingInventoryWeight))} گرم",
                                        colors = colors,
                                        isBold = true,
                                        valueFontSize = 15.sp
                                    )

                                    // پیام صریح اتمام موجودی در انبار
                                    if (isOutOfStock) {
                                        Card(
                                            shape = RoundedCornerShape(8.dp),
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFFEF4444).copy(alpha = 0.14f)),
                                            border = BorderStroke(1.dp, Color(0xFFEF4444)),
                                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Info,
                                                    contentDescription = null,
                                                    tint = Color(0xFFEF4444),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = stockStatus?.message ?: "⚠️ اتمام موجودی: موجودی این قطعه در انبار به پایان رسیده است.",
                                                    color = Color(0xFFEF4444),
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    lineHeight = 17.sp
                                                )
                                            }
                                        }
                                    }

                                    // هشدار مستقیم مغایرت وزن زیر وزن باقی‌مانده در انبار
                                    if (!isOutOfStock && isWeightExceeded) {
                                        Text(
                                            text = "⚠️ وزن فاکتور (${PersianFormatters.toPersianDigits(String.format("%.3f", grossWeight))} گرم) است و از وزن باقی‌مانده در انبار (${PersianFormatters.toPersianDigits(String.format("%.3f", remainingInventoryWeight))} گرم) بیشتر میباشد.",
                                            color = Color(0xFFEF4444),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        } else {
                            // در صورت عدم ارتباط با انبار (عدم اسکن یا وارد نکردن بارکد)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.cardBackground)
                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                    .padding(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(GoldPrimary.copy(alpha = 0.12f))
                                                .border(1.dp, GoldPrimary.copy(alpha = 0.35f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Info,
                                                contentDescription = null,
                                                tint = GoldPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "📦 وضعیت انبار: ثبت آزاد (فاقد بارکد)",
                                                color = colors.textPrimary,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "بارکدی اسکن یا وارد نشده است. این قلم بدون جستجو در انبار، با شرح عنوان و توضیح در فاکتور و گزارش‌ها ثبت می‌شود.",
                                                color = colors.textSecondary,
                                                fontSize = 11.sp,
                                                lineHeight = 16.sp
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = editableTitle,
                                        onValueChange = { editableTitle = it },
                                        label = { Text("شرح عنوان قلم", fontSize = 11.sp) },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("unbarcoded_item_title_input"),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = GoldPrimary,
                                            unfocusedBorderColor = colors.cardBorder,
                                            focusedTextColor = colors.textPrimary,
                                            unfocusedTextColor = colors.textPrimary
                                        )
                                    )

                                    OutlinedTextField(
                                        value = itemDescription,
                                        onValueChange = { itemDescription = it },
                                        label = { Text("توضیح قلم (اختیاری)", fontSize = 11.sp) },
                                        placeholder = { Text("مثلاً سفارش ساخت، بدون لیبل، توضیح فاکتور و گزارش...", fontSize = 11.sp) },
                                        maxLines = 2,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("unbarcoded_item_description_input"),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = GoldPrimary,
                                            unfocusedBorderColor = colors.cardBorder,
                                            focusedTextColor = colors.textPrimary,
                                            unfocusedTextColor = colors.textPrimary
                                        )
                                    )
                                }
                            }
                        }

                        // کارت پیش‌نمایش جزئیات محاسباتی قطعه طلا
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.cardBackground)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isStandardCoin) {
                                    ConfirmRowItem(
                                        label = "تعداد سکه:",
                                        value = "${PersianFormatters.toPersianDigits(saleCount.toString())} عدد",
                                        colors = colors,
                                        isBold = true,
                                        valueFontSize = 15.sp
                                    )
                                } else {
                                    if (isIngot || isParsian) {
                                        ConfirmRowItem(
                                            label = if (isIngot) "تعداد شمش:" else "تعداد سکه پارسیان:",
                                            value = "${PersianFormatters.toPersianDigits(saleCount.toString())} عدد",
                                            colors = colors,
                                            isBold = true,
                                            valueFontSize = 15.sp
                                        )
                                    }
                                    ConfirmRowItem(
                                        label = "وزن کل فاکتور:",
                                        value = "${PersianFormatters.toPersianDigits(String.format("%.3f", grossWeight))} گرم",
                                        colors = colors,
                                        isBold = true,
                                        valueFontSize = 15.sp
                                    )
                                    if (uiState.goldType == GoldType.GOLD_MELTED && uiState.assayNumberInput.isNotBlank()) {
                                        ConfirmRowItem(
                                            label = "شماره انگ:",
                                            value = PersianFormatters.toPersianDigits(uiState.assayNumberInput.trim()),
                                            colors = colors,
                                            isBold = true
                                        )
                                    }
                                }
                                if (stoneDeduction > 0) {
                                    ConfirmRowItem(
                                        label = "وزن خالص (کسر نگین):",
                                        value = "${PersianFormatters.toPersianDigits(String.format("%.3f", netWeight))} گرم",
                                        colors = colors,
                                        isBold = true,
                                        valueFontSize = 15.sp
                                    )
                                }
                                if (wagePercent > 0) {
                                    ConfirmRowItem(
                                        label = "اجرت ساخت:",
                                        value = "${PersianFormatters.toPersianDigits(String.format("%.1f", wagePercent))}٪",
                                        colors = colors,
                                        isBold = true,
                                        valueFontSize = 14.5.sp
                                    )
                                }
                                if (profitPercent > 0) {
                                    ConfirmRowItem(
                                        label = "سود فروشگاه:",
                                        value = "${PersianFormatters.toPersianDigits(String.format("%.1f", profitPercent))}٪",
                                        colors = colors,
                                        isBold = true,
                                        valueFontSize = 14.5.sp
                                    )
                                }
                                HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp)
                                ConfirmRowItem(
                                    label = "مبلغ تمام‌شده این قلم:",
                                    value = "${PersianFormatters.formatCurrency(finalPrice)} تومان",
                                    colors = colors,
                                    isBold = true,
                                    valueFontSize = 17.sp,
                                    valueColor = if (colors.isDark) EmeraldGlow else Color(0xFF047857)
                                )
                            }
                        }

                        // دکمه‌های اقدام: «اضافه کردن» و «انصراف»
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // دکمه اضافه کردن (در صورت تعداد ۰ یا وزن ۰ غیرفعال می‌شود)
                            Button(
                                onClick = {
                                    if (hasInventoryMatch && (isWeightExceeded || isCountExceeded)) {
                                        showWeightWarningDialog = true
                                    } else {
                                        onConfirm(
                                            saleCount,
                                            if (!hasInventoryMatch) editableTitle.trim().ifBlank { itemTitle } else null,
                                            if (!hasInventoryMatch) itemDescription.trim() else ""
                                        )
                                    }
                                },
                                enabled = isAddEnabled,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = Color.White,
                                    disabledContainerColor = if (isOutOfStock) Color(0xFFEF4444).copy(alpha = 0.25f) else colors.cardBorder,
                                    disabledContentColor = if (isOutOfStock) Color(0xFFEF4444) else colors.textSecondary.copy(alpha = 0.5f)
                                )
                            ) {
                                Text(
                                    text = if (isOutOfStock) "اتمام موجودی در انبار" else "اضافه کردن",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // دکمه انصراف
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = colors.textSecondary
                                ),
                                border = BorderStroke(1.dp, colors.cardBorder)
                            ) {
                                Text(
                                    text = "انصراف",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // لایه نمایش بزرگ و زوم تصویر کالا (روی دیالوگ اصلی)
                if (showFullImageDialog && !resolvedImageUri.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.94f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                showFullImageDialog = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .systemBarsPadding()
                                .navigationBarsPadding()
                                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { /* جلوگیری از بستن با لمس محتوا */ },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            // نوار بالای تصویر: اطلاعات کالا و دکمه ضربدر بستن
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = itemTitle,
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (matchedInventoryItem != null && matchedInventoryItem.barcode.isNotBlank()) {
                                        Text(
                                            text = "کد بارکد: ${PersianFormatters.toPersianDigits(matchedInventoryItem.barcode)}",
                                            color = GoldPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { showFullImageDialog = false },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.22f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "بستن تصویر",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            // کادر تصویر بزرگ با امکان زوم دو انگشتی، دابل‌تپ و جابجایی
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.5.dp, GoldPrimary.copy(alpha = 0.85f)),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF101010)),
                                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .padding(vertical = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(20.dp))
                                        .pointerInput(Unit) {
                                            detectTransformGestures { _, pan, zoom, _ ->
                                                val newScale = (imageScale * zoom).coerceIn(1f, 5f)
                                                imageScale = newScale
                                                if (newScale > 1f) {
                                                    imageOffsetX += pan.x
                                                    imageOffsetY += pan.y
                                                } else {
                                                    imageOffsetX = 0f
                                                    imageOffsetY = 0f
                                                }
                                            }
                                        }
                                        .pointerInput(Unit) {
                                            detectTapGestures(
                                                onDoubleTap = {
                                                    if (imageScale > 1.2f) {
                                                        imageScale = 1f
                                                        imageOffsetX = 0f
                                                        imageOffsetY = 0f
                                                    } else {
                                                        imageScale = 2.5f
                                                    }
                                                }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    val viewerContext = androidx.compose.ui.platform.LocalContext.current
                                    var resolvedOriginalModel by remember(resolvedImageUri) {
                                        mutableStateOf(
                                            com.example.data.util.ProductImageStorage.peekCachedDisplayModel(
                                                resolvedImageUri,
                                                preferThumbnail = false
                                            )
                                        )
                                    }
                                    LaunchedEffect(resolvedImageUri) {
                                        resolvedOriginalModel = com.example.data.util.ProductImageStorage
                                            .resolveOriginalModelAsync(viewerContext, resolvedImageUri)
                                    }
                                    val fullImageModel = remember(resolvedOriginalModel) {
                                        resolvedOriginalModel?.let { model ->
                                            val key = model.cacheKey
                                            coil.request.ImageRequest.Builder(viewerContext)
                                                .data(model.file)
                                                .memoryCacheKey(key)
                                                .diskCacheKey(key)
                                                .size(1280, 1280)
                                                .precision(coil.size.Precision.INEXACT)
                                                .crossfade(true)
                                                .build()
                                        }
                                    }
                                    AsyncImage(
                                        model = fullImageModel,
                                        contentDescription = "تصویر بزرگ قطعه طلا",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(8.dp)
                                            .graphicsLayer(
                                                scaleX = imageScale,
                                                scaleY = imageScale,
                                                translationX = imageOffsetX,
                                                translationY = imageOffsetY
                                            )
                                    )
                                }
                            }

                            // کنترل‌های زوم دستی (+ / -) در پایین صفحه بدون برش و با فاصله استاندارد
                            Row(
                                modifier = Modifier
                                    .padding(bottom = 20.dp)
                                    .clip(RoundedCornerShape(25.dp))
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(25.dp))
                                    .padding(horizontal = 14.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        imageScale = (imageScale + 0.5f).coerceAtMost(5f)
                                    },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "بزرگ‌نمایی بیشتر",
                                        tint = GoldPrimary
                                    )
                                }

                                Text(
                                    text = "بزرگ‌نمایی: ${PersianFormatters.toPersianDigits(String.format("%.1fx", imageScale))}",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                IconButton(
                                    onClick = {
                                        val newScale = (imageScale - 0.5f).coerceAtLeast(1f)
                                        imageScale = newScale
                                        if (newScale <= 1f) {
                                            imageOffsetX = 0f
                                            imageOffsetY = 0f
                                        }
                                    },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Remove,
                                        contentDescription = "کوچک‌نمایی",
                                        tint = GoldPrimary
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

    // دیالوگ هشدار مغایرت تعداد یا وزن واردشده با موجودی باقی‌مانده انبار (تنها در صورت ارتباط با انبار)
    if (showWeightWarningDialog && hasInventoryMatch) {

        val warningTitle = when {
            isWeightExceeded && isCountExceeded -> "⚠️ هشدار مغایرت تعداد و وزن با انبار"
            isCountExceeded -> "⚠️ هشدار مغایرت تعداد با انبار"
            else -> "⚠️ هشدار مغایرت وزن با انبار"
        }

        val warningMessage = when {
            isWeightExceeded && isCountExceeded ->
                "تعداد انتخابی برای فروش (${PersianFormatters.toPersianDigits(saleCount.toString())} عدد) بیشتر از تعداد باقی‌مانده در انبار (${PersianFormatters.toPersianDigits(remainingInventoryCount.toString())} عدد) و همچنین وزن وارد شده (${PersianFormatters.toPersianDigits(String.format("%.3f", grossWeight))} گرم) بیشتر از وزن باقی‌مانده در انبار (${PersianFormatters.toPersianDigits(String.format("%.3f", remainingInventoryWeight))} گرم) است.\n\nآیا می‌خواهید با وجود عدم تطابق تعداد و وزن ادامه دهید و این قطعه را به فاکتور اضافه فرمایید؟"

            isCountExceeded ->
                "تعداد انتخابی برای فروش (${PersianFormatters.toPersianDigits(saleCount.toString())} عدد) بیشتر از تعداد باقی‌مانده در انبار (${PersianFormatters.toPersianDigits(remainingInventoryCount.toString())} عدد) است.\n\nآیا می‌خواهید با وجود عدم تطابق تعداد ادامه دهید و این قطعه را به فاکتور اضافه فرمایید؟"

            else ->
                "وزن وارد شده برای فروش (${PersianFormatters.toPersianDigits(String.format("%.3f", grossWeight))} گرم) بیشتر از وزن باقی‌مانده در انبار (${PersianFormatters.toPersianDigits(String.format("%.3f", remainingInventoryWeight))} گرم) است.\n\nآیا می‌خواهید با وجود عدم تطابق وزن ادامه دهید و این قطعه را به فاکتور اضافه فرمایید؟"
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            AlertDialog(
                onDismissRequest = { showWeightWarningDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Default.AddShoppingCart,
                        contentDescription = null,
                        tint = GoldPrimary
                    )
                },
                title = {
                    Text(
                        text = warningTitle,
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                },
                text = {
                    Text(
                        text = warningMessage,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Start
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showWeightWarningDialog = false
                            onConfirm(saleCount, null, "")
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = Color.White
                        )
                    ) {
                        Text("تأیید و افزودن", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = { showWeightWarningDialog = false },
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        Text("انصراف / اصلاح مقادیر", fontSize = 12.sp, color = colors.textSecondary)
                    }
                },
                containerColor = colors.cardElevated,
                shape = RoundedCornerShape(18.dp)
            )
        }
    }
}

@Composable
private fun ConfirmRowItem(
    label: String,
    value: String,
    colors: com.example.ui.theme.AppColors,
    isBold: Boolean = false,
    valueColor: Color = colors.textPrimary,
    labelFontSize: androidx.compose.ui.unit.TextUnit = 12.5.sp,
    valueFontSize: androidx.compose.ui.unit.TextUnit = if (isBold) 14.5.sp else 13.5.sp
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = labelFontSize,
            textAlign = TextAlign.Start
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = valueFontSize,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.SemiBold,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

