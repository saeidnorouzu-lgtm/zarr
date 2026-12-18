package com.example.ui.components

import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoveToInbox
import androidx.compose.material.icons.filled.PublishedWithChanges
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import com.example.data.util.GoldBarcodeUtil
import com.example.data.util.InventoryStockChecker
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import coil.compose.AsyncImage
import com.example.data.db.GoldItemEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceGoldItem
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors

private val AmberWarn = Color(0xFFF59E0B)
private val ModernBlue = Color(0xFF06B6D4)
private val PurchaseSkyBlue = Color(0xFF38BDF8)

/**
 * محاسبه بهای تمام‌شده خرید و برآورد فروش برای پارت جهت نمایش در کارتکس
 * با پشتیبانی دقیق از تبدیل وزن طلای آبشده به عیار ۷۵۰ و احتساب درصد اجرت خرید و اجرت فروش
 */
private fun resolveBatchTotalNetWeight(batch: GoldItemEntity, rawNetWeight: Double): Double {
    val qty = batch.quantity.coerceAtLeast(1)
    if (qty <= 1 || rawNetWeight <= 0.0) return rawNetWeight
    val isIngot = batch.goldType.trim() == "شمش" || batch.title.trim().startsWith("شمش")
    val isParsian = batch.goldType.contains("پارسیان") || batch.title.contains("پارسیان")
    if (!isIngot && !isParsian) return rawNetWeight
    val divided = rawNetWeight / qty.toDouble()
    val opts = if (isIngot) IngotWeightOption.ALL_OPTIONS.map { it.weightGrams } else ParsianWeightOption.ALL_OPTIONS.map { it.weightGrams }
    val matchesDivided = opts.any { kotlin.math.abs(it - divided) < 0.001 }
    val matchesRaw = opts.any { kotlin.math.abs(it - rawNetWeight) < 0.001 }
    return if (!matchesDivided && matchesRaw) rawNetWeight * qty else rawNetWeight
}

private fun calculateBatchPurchaseAndSale(batch: GoldItemEntity): Pair<Long, Long> {
    val isBankCoin = (batch.goldType.contains("سکه") || batch.title.contains("سکه") || batch.goldType == "COIN") &&
        !batch.goldType.contains("پارسیان") && !batch.title.contains("پارسیان")
    val isAbshodeh = batch.goldType.contains("آبشده") || batch.goldType.contains("شمش") || batch.title.contains("آبشده") || batch.title.contains("شمش")
    val qty = batch.quantity.coerceAtLeast(1)
    val rawNetWeight = if (batch.netWeight > 0) batch.netWeight else batch.weight
    val totalRawNetWeight = if (isBankCoin) 0.0 else resolveBatchTotalNetWeight(batch, rawNetWeight)
    val totalWeightBd = if (isAbshodeh && batch.carat > 0 && batch.carat != 750) {
        com.example.data.util.MoneyMath.weight750Equivalent(totalRawNetWeight, batch.carat)
    } else {
        com.example.data.util.MoneyMath.bdStrict(totalRawNetWeight, "وزن خالص کالا")
    }

    // استخراج اجرت خرید از توضیحات در صورت وجود
    val purchaseWageStr = if (batch.notes.contains("اجرت خرید:")) {
        batch.notes.substringAfter("اجرت خرید:").substringBefore("%").substringBefore("|").trim()
    } else ""
    val purchaseWagePercent = PersianFormatters.parseAmount(purchaseWageStr)

    val isPureAbshodeh = isAbshodeh && batch.goldType != "شمش" && !batch.title.startsWith("شمش")
    val isCoinAny = isBankCoin || batch.goldType.contains("پارسیان") || batch.title.contains("پارسیان")
    val accessoriesVal = if (!isAbshodeh && !isCoinAny) {
        PersianFormatters.parseToman(batch.accessories).coerceAtLeast(0L)
    } else 0L
    val abshodehExpenses = if (isPureAbshodeh) (batch.meltingFee + batch.burnedExpense) else 0L
    val netBasePurchaseCost = if (isBankCoin) {
        val baseCoinCost = com.example.data.util.MoneyMath.bd(batch.purchasePricePerGram)
            .multiply(com.example.data.util.MoneyMath.bd(qty))
        val coinWageCost = if (purchaseWagePercent > 0.0) {
            com.example.data.util.MoneyMath.percentOfDecimal(baseCoinCost, purchaseWagePercent)
        } else java.math.BigDecimal.ZERO
        com.example.data.util.MoneyMath.toToman(baseCoinCost.add(coinWageCost)).coerceAtLeast(0L)
    } else {
        if (batch.purchasePricePerGram > 0L) {
            val baseCost = totalWeightBd.multiply(com.example.data.util.MoneyMath.bd(batch.purchasePricePerGram))
            val wageCost = if (purchaseWagePercent > 0.0) {
                com.example.data.util.MoneyMath.percentOfDecimal(baseCost, purchaseWagePercent)
            } else java.math.BigDecimal.ZERO
            com.example.data.util.MoneyMath.toToman(
                baseCost.add(wageCost).add(com.example.data.util.MoneyMath.bd(accessoriesVal))
            ).coerceAtLeast(0L)
        } else {
            0L
        }
    }
    val finalPurchaseCost = if (netBasePurchaseCost > 0L) {
        (netBasePurchaseCost + abshodehExpenses).coerceAtLeast(0L)
    } else 0L

    val totalSalePrice = if (isBankCoin) {
        val basePricePerPiece = com.example.data.util.MoneyMath.bd(batch.purchasePricePerGram)
        val wagePerPiece = com.example.data.util.MoneyMath.percentOfDecimal(basePricePerPiece, batch.wagePercent)
            .add(com.example.data.util.MoneyMath.bd(batch.wageAmount))
        val subtotal = basePricePerPiece.add(wagePerPiece)
        val profit = com.example.data.util.MoneyMath.percentOfDecimal(subtotal, batch.profitPercent)
        com.example.data.util.MoneyMath.toToman(
            subtotal.add(profit).multiply(com.example.data.util.MoneyMath.bd(qty))
        )
    } else if (isPureAbshodeh) {
        if (batch.purchasePricePerGram > 0L) {
            val rawGoldValue = totalWeightBd.multiply(com.example.data.util.MoneyMath.bd(batch.purchasePricePerGram))
            com.example.data.util.MoneyMath.toToman(
                rawGoldValue.add(com.example.data.util.MoneyMath.percentOfDecimal(rawGoldValue, batch.profitPercent))
            )
        } else {
            0L
        }
    } else {
        val baseRate = if (batch.purchasePricePerGram > 0L) batch.purchasePricePerGram else 0L
        if (baseRate > 0L) {
            val baseRateBd = com.example.data.util.MoneyMath.bd(baseRate)
            val wagePerGram = com.example.data.util.MoneyMath.percentOfDecimal(baseRateBd, batch.wagePercent)
            val rawGoldVal = totalWeightBd.multiply(baseRateBd)
            val wageVal = totalWeightBd.multiply(wagePerGram)
                .add(com.example.data.util.MoneyMath.bd(batch.wageAmount).multiply(com.example.data.util.MoneyMath.bd(qty)))
            val subtotal = rawGoldVal.add(wageVal)
            val profitVal = com.example.data.util.MoneyMath.percentOfDecimal(subtotal, batch.profitPercent)
            com.example.data.util.MoneyMath.toToman(
                subtotal.add(profitVal).add(com.example.data.util.MoneyMath.bd(accessoriesVal))
            )
        } else {
            0L
        }
    }

    return Pair(finalPurchaseCost, totalSalePrice)
}

/**
 * دیالوگ کارتکس و شجره‌نامه کالای مادر (Model Kardex)
 * نمایش منظم و منسجم تمام پارت‌های ورودی، وزن‌ها، بارکدها و سوابق خرید و فروش یک مدل مشخص
 */
@Composable
fun ModelKardexDialog(
    modelTitle: String,
    allInventory: List<GoldItemEntity>,
    allSalesInvoices: List<SalesInvoiceEntity> = emptyList(),
    activeInvoiceCartItems: List<InvoiceGoldItem> = emptyList(),
    targetItem: GoldItemEntity? = null,
    systemBottomInset: Dp = 0.dp,
    onDismiss: () -> Unit,
    onRestockModel: (GoldItemEntity) -> Unit = {},
    onProcessReturnedBatch: (GoldItemEntity) -> Unit = {},
    onShowBarcode: (GoldItemEntity) -> Unit = {},
    onEditBatch: (GoldItemEntity) -> Unit = {},
    onEditBatchWithInitialLocation: ((updated: GoldItemEntity, initialLocation: String) -> Unit)? = null,
    onChangeBatchLocation: (GoldItemEntity, String) -> Unit = { _, _ -> },
    onCompleteRepair: (batch: GoldItemEntity, finalGrossWeight: Double, finalStoneWeight: Double, targetLocation: String, notes: String) -> Unit = { _, _, _, _, _ -> },
    onCompleteMelting: (GoldItemEntity) -> Unit = {},
    onCancelMelting: (GoldItemEntity) -> Unit = {},
    onDeleteBatch: (GoldItemEntity) -> Unit = {},
    onShowBatchHistory: ((GoldItemEntity, Int) -> Unit)? = null
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val density = LocalDensity.current

    var batchToEdit by remember { mutableStateOf<GoldItemEntity?>(null) }
    var blockedEditBatchInfo by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var batchToDelete by remember { mutableStateOf<GoldItemEntity?>(null) }
    var batchToCancelMelting by remember { mutableStateOf<GoldItemEntity?>(null) }
    var batchToCompleteRepair by remember { mutableStateOf<GoldItemEntity?>(null) }

    val realNavBarBottomDp = remember(density) {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
        val windowInsets = activity?.window?.decorView?.let { ViewCompat.getRootWindowInsets(it) }
        val bottomPx = windowInsets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
        if (bottomPx > 0) with(density) { bottomPx.toDp() } else 0.dp
    }
    val effectiveBottomInset = if (systemBottomInset > 0.dp) systemBottomInset else realNavBarBottomDp
    val bottomOffset = maxOf(effectiveBottomInset + 36.dp, 76.dp)

    var barcodeSearchQuery by remember { mutableStateOf("") }
    var showScanner by remember { mutableStateOf(false) }
    var fullScreenBatchImage by remember { mutableStateOf<Triple<String, String, String>?>(null) }

    // استخراج تمام پارت‌های مربوط به این خانواده کالایی بر اساس parentId / id
    val matchingBatches = remember(allInventory, modelTitle, targetItem) {
        val targetFamilyId = targetItem?.let { if (it.parentId > 0L) it.parentId else it.id } ?: 0L
        allInventory
            .filter { batch ->
                if (targetFamilyId > 0L) {
                    val batchFamilyId = if (batch.parentId > 0L) batch.parentId else batch.id
                    batchFamilyId == targetFamilyId
                } else {
                    batch.title.trim().equals(modelTitle.trim(), ignoreCase = true)
                }
            }
            .sortedBy { it.createdAt }
    }

    // محاسبه تعداد و وزن فروخته‌شده به تفکیک هر پارت از روی فاکتورهای فروش معتبر (بدون فاکتورهای ابطال‌شده یا مرجوعی)
    val batchSalesMap = remember(matchingBatches, allSalesInvoices) {
        val result = mutableMapOf<Long, Pair<Int, Double>>()
        if (matchingBatches.isEmpty() || allSalesInvoices.isEmpty()) return@remember result

        val validInvoices = allSalesInvoices.filter {
            !it.invoiceType.equals("BUY", ignoreCase = true) &&
                (!it.isVoided || (it.replacedByInvoiceNumber.isBlank() && it.returnedItemsJson.isNotBlank() && it.itemsJson.isNotBlank()))
        }
        for (inv in validInvoices) {
            if (inv.itemsJson.isNotBlank()) {
                val invItems = InvoiceGoldItem.listFromJson(inv.itemsJson)
                val activeSoldItems = if (inv.isVoided) {
                    val returnedItems = InvoiceGoldItem.listFromJson(inv.returnedItemsJson)
                    if (returnedItems.isEmpty()) emptyList()
                    else InvoiceGoldItem.computeRemainingItemsAfterReturn(invItems, returnedItems)
                } else {
                    invItems
                }
                activeSoldItems.forEach { invItem ->
                    val itemSerials = invItem.resolvedSerialList()
                    val isStdCoin = invItem.isStandardCoinItem()
                    if (itemSerials.size > 1) {
                        val unitWt = if (!isStdCoin && invItem.count > 0) {
                            (if (invItem.netWeight > 0.0) invItem.netWeight else invItem.grossWeight) / invItem.count.toDouble()
                        } else 0.0
                        for (ser in itemSerials) {
                            val matchedBatch = matchingBatches.firstOrNull { batch ->
                                GoldBarcodeUtil.matchesAnyBatchBarcode(batch, ser)
                            }
                            if (matchedBatch != null) {
                                val prev = result[matchedBatch.id] ?: Pair(0, 0.0)
                                result[matchedBatch.id] = Pair(prev.first + 1, prev.second + unitWt)
                            }
                        }
                    } else {
                        val invBarcode = PersianFormatters.normalizeToEnglishDigits(invItem.barcode.trim())
                        val invIdPrefix = PersianFormatters.normalizeToEnglishDigits(
                            if (invItem.id.contains("_")) invItem.id.substringBefore("_").trim() else invItem.id.trim()
                        )
                        val lookupBarcode = itemSerials.firstOrNull() ?: invBarcode.ifBlank { invIdPrefix }
                        val matchedBatch = if (lookupBarcode.isNotBlank()) {
                            matchingBatches.firstOrNull { batch ->
                                GoldBarcodeUtil.matchesAnyBatchBarcode(batch, lookupBarcode)
                            } ?: lookupBarcode.toLongOrNull()?.let { numId ->
                                matchingBatches.firstOrNull { it.id == numId }
                            }
                        } else null

                        if (matchedBatch != null) {
                            val soldQty = invItem.count.coerceAtLeast(1)
                            val soldWt = if (isStdCoin) 0.0 else if (invItem.netWeight > 0.0) invItem.netWeight else invItem.grossWeight
                            val prev = result[matchedBatch.id] ?: Pair(0, 0.0)
                            result[matchedBatch.id] = Pair(prev.first + soldQty, prev.second + soldWt)
                        }
                    }
                }
            } else {
                val matchedBatch = matchingBatches.firstOrNull { batch ->
                    batch.soldInvoiceNumber.isNotBlank() && batch.soldInvoiceNumber == inv.invoiceNumber
                }
                if (matchedBatch != null) {
                    val isStdCoin = com.example.data.util.InventoryStockChecker.isStandardBankCoin(matchedBatch)
                    val soldQty = if (isStdCoin && inv.grossWeight >= 1.0) inv.grossWeight.toInt().coerceAtLeast(1) else 1
                    val soldWt = if (isStdCoin) 0.0 else if (inv.netGoldWeight > 0.0) inv.netGoldWeight else inv.grossWeight
                    val prev = result[matchedBatch.id] ?: Pair(0, 0.0)
                    result[matchedBatch.id] = Pair(prev.first + soldQty, prev.second + soldWt)
                }
            }
        }
        result
    }

    // فیلتر بر اساس جستجوی بارکد (پشتیبانی از بارکد پایه و بارکدهای سریالی داخل پارت)
    val filteredBatches = remember(matchingBatches, barcodeSearchQuery) {
        val q = barcodeSearchQuery.trim()
        if (q.isBlank()) {
            matchingBatches
        } else {
            val normQ = GoldBarcodeUtil.normalizeBarcodeToken(q)
            matchingBatches.filter { batch ->
                batch.barcode.contains(q, ignoreCase = true) ||
                    GoldBarcodeUtil.resolveAllBatchBarcodes(batch).any { serial ->
                        serial.contains(normQ, ignoreCase = true)
                    }
            }
        }
    }

    val voidedOnlySoldBatchIds = remember(matchingBatches, allSalesInvoices, batchSalesMap) {
        val voidedSellInvoices = allSalesInvoices.filter {
            !it.invoiceType.equals("BUY", ignoreCase = true) && it.isVoided
        }
        matchingBatches
            .filter { batch ->
                val (invQty, invWt) = batchSalesMap[batch.id] ?: Pair(0, 0.0)
                batch.status == GoldItemEntity.STATUS_SOLD && invQty == 0 && invWt <= 0.001
            }
            .filter { batch ->
                val soldNo = batch.soldInvoiceNumber.trim()
                voidedSellInvoices.any { inv ->
                    (soldNo.isNotBlank() && inv.invoiceNumber.trim().equals(soldNo, ignoreCase = true)) ||
                        (inv.returnedItemsJson.isNotBlank() &&
                            InvoiceGoldItem.listFromJson(inv.returnedItemsJson).any { it.containsAnyBatchMatch(batch) }) ||
                        (inv.itemsJson.isNotBlank() &&
                            InvoiceGoldItem.listFromJson(inv.itemsJson).any { it.containsAnyBatchMatch(batch) })
                }
            }
            .map { it.id }
            .toSet()
    }

    // خلاصه‌های محاسباتی کارتکس مدل
    val totalBatchesCount = matchingBatches.size
    val totalNetWeightIn = remember(matchingBatches, batchSalesMap, voidedOnlySoldBatchIds) {
        matchingBatches.sumOf { batch ->
            val (fromInvQty, fromInvWt) = batchSalesMap[batch.id] ?: Pair(0, 0.0)
            if (batch.status == GoldItemEntity.STATUS_SOLD) {
                when {
                    fromInvQty > 0 || fromInvWt > 0.0 -> fromInvWt
                    batch.id in voidedOnlySoldBatchIds -> 0.0
                    else -> com.example.data.util.InventoryStockChecker.resolveEffectiveNetWeight(batch)
                }
            } else {
                com.example.data.util.InventoryStockChecker.resolveEffectiveNetWeight(batch) + fromInvWt
            }
        }
    }
    val totalQuantityIn = remember(matchingBatches, batchSalesMap, voidedOnlySoldBatchIds) {
        matchingBatches.sumOf { batch ->
            val fromInvoices = batchSalesMap[batch.id]?.first ?: 0
            if (batch.status == GoldItemEntity.STATUS_SOLD) {
                when {
                    fromInvoices > 0 -> fromInvoices
                    batch.id in voidedOnlySoldBatchIds -> 0
                    else -> com.example.data.util.InventoryStockChecker.resolveInventoryUnitCount(batch)
                }
            } else {
                com.example.data.util.InventoryStockChecker.resolveInventoryUnitCount(batch) + fromInvoices
            }
        }
    }

    val availableItems = remember(matchingBatches) {
        matchingBatches.filter { com.example.data.util.InventoryStockChecker.isPhysicallyPresent(it) }
    }
    val availableCount = availableItems.sumOf { com.example.data.util.InventoryStockChecker.resolveInventoryUnitCount(it) }
    val availableNetWeight = availableItems.sumOf { com.example.data.util.InventoryStockChecker.resolveEffectiveNetWeight(it) }

    val soldCount = remember(matchingBatches, batchSalesMap, voidedOnlySoldBatchIds) {
        matchingBatches.sumOf { batch ->
            val fromInvoices = batchSalesMap[batch.id]?.first ?: 0
            if (fromInvoices > 0) {
                fromInvoices
            } else if (batch.status == GoldItemEntity.STATUS_SOLD && batch.id !in voidedOnlySoldBatchIds) {
                com.example.data.util.InventoryStockChecker.resolveInventoryUnitCount(batch)
            } else {
                0
            }
        }
    }
    val soldNetWeight = remember(matchingBatches, batchSalesMap, voidedOnlySoldBatchIds) {
        matchingBatches.sumOf { batch ->
            val (fromInvQty, fromInvWt) = batchSalesMap[batch.id] ?: Pair(0, 0.0)
            if (fromInvQty > 0 || fromInvWt > 0.0) {
                fromInvWt
            } else if (batch.status == GoldItemEntity.STATUS_SOLD && batch.id !in voidedOnlySoldBatchIds) {
                com.example.data.util.InventoryStockChecker.resolveEffectiveNetWeight(batch)
            } else {
                0.0
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.70f))
                    .statusBarsPadding()
                    .padding(
                        start = 8.dp,
                        end = 8.dp,
                        top = 10.dp,
                        bottom = bottomOffset
                    ),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                    border = BorderStroke(1.2.dp, GoldPrimary.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        // سربرگ کارتکس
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
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(GoldPrimary.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.HistoryEdu,
                                        contentDescription = null,
                                        tint = GoldPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "کارتکس و تاریخچه مدل کالا",
                                        color = colors.textPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "مدل: «$modelTitle» (${PersianFormatters.toPersianDigits(totalBatchesCount.toString())} پارت ورودی)",
                                        color = GoldPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // کارت خلاصه شاخص‌های عملکردی و وزنی مدل (KPIs)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
                            border = BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // کل ورودی
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                    Text("کل پارت‌های ورودی", fontSize = 9.5.sp, color = colors.textSecondary)
                                    Text(
                                        "${PersianFormatters.toPersianDigits(totalQuantityIn.toString())} عدد",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        "${PersianFormatters.formatWeight(totalNetWeightIn)}g",
                                        fontSize = 10.sp,
                                        color = colors.textSecondary
                                    )
                                }

                                Box(modifier = Modifier.width(1.dp).height(26.dp).background(colors.cardBorder))

                                // موجودی فعلی
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                    Text("موجودی فعلی", fontSize = 9.5.sp, color = EmeraldGlow)
                                    Text(
                                        "${PersianFormatters.toPersianDigits(availableCount.toString())} عدد",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = EmeraldGlow
                                    )
                                    Text(
                                        "${PersianFormatters.formatWeight(availableNetWeight)}g",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EmeraldGlow
                                    )
                                }

                                Box(modifier = Modifier.width(1.dp).height(26.dp).background(colors.cardBorder))

                                // فروش رفته
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                    Text("فروخته شده", fontSize = 9.5.sp, color = AmberWarn)
                                    Text(
                                        "${PersianFormatters.toPersianDigits(soldCount.toString())} عدد",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AmberWarn
                                    )
                                    Text(
                                        "${PersianFormatters.formatWeight(soldNetWeight)}g",
                                        fontSize = 10.sp,
                                        color = AmberWarn
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // تکست‌باکس جستجوی بارکد همراه با آیکون اسکن بارکد
                        OutlinedTextField(
                            value = barcodeSearchQuery,
                            onValueChange = { barcodeSearchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text("جستجوی بارکد قطعه در پارت‌ها...", fontSize = 11.5.sp, color = colors.textMuted)
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "جستجو",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    if (barcodeSearchQuery.isNotBlank()) {
                                        IconButton(
                                            onClick = { barcodeSearchQuery = "" },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "پاک کردن",
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { showScanner = true },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.QrCodeScanner,
                                            contentDescription = "اسکن بارکد",
                                            tint = GoldPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = GoldPrimary,
                                unfocusedBorderColor = colors.cardBorder,
                                focusedContainerColor = colors.cardElevated,
                                unfocusedContainerColor = colors.cardElevated,
                                cursorColor = GoldPrimary
                            ),
                            textStyle = TextStyle(
                                fontSize = 12.sp,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ریز مشخصات پارت‌های ثبت‌شده:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            if (barcodeSearchQuery.isNotBlank()) {
                                Text(
                                    text = "یافت‌شده: ${PersianFormatters.toPersianDigits(filteredBatches.size.toString())} مورد",
                                    fontSize = 10.5.sp,
                                    color = GoldPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // لیست زمانی پارت‌های ورودی
                        if (filteredBatches.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (barcodeSearchQuery.isNotBlank()) "پارتی با این بارکد یافت نشد." else "هیچ سابقه ورودی برای این مدل یافت نشد.",
                                    fontSize = 12.sp,
                                    color = colors.textSecondary
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                itemsIndexed(filteredBatches, key = { _, itm -> itm.id }) { index, batch ->
                                    val isAvailable = batch.status == GoldItemEntity.STATUS_AVAILABLE
                                    val isSold = batch.status == GoldItemEntity.STATUS_SOLD

                                    val isAbshodehBatch = batch.goldType.contains("آبشده") || batch.goldType.contains("شمش") || batch.title.contains("آبشده") || batch.title.contains("شمش")
                                    val convertedWeight750 = if (isAbshodehBatch && batch.carat > 0) ((batch.netWeight * batch.carat) / 750.0) else null

                                    // استخراج سازنده، اجرت خرید و توضیحات خالص
                                    val manufacturer = if (batch.notes.contains("سازنده:")) {
                                        batch.notes.substringAfter("سازنده:").substringBefore("|").trim()
                                    } else {
                                        ""
                                    }
                                    val purchaseWageStr = if (batch.notes.contains("اجرت خرید:")) {
                                        batch.notes.substringAfter("اجرت خرید:").substringBefore("%").substringBefore("|").trim()
                                    } else {
                                        ""
                                    }
                                    val assayNumberStr = batch.assayNumber.trim().ifBlank {
                                        if (batch.notes.contains("انگ ری‌گیری:")) {
                                            batch.notes.substringAfter("انگ ری‌گیری:").substringBefore("|").trim()
                                        } else {
                                            ""
                                        }
                                    }
                                    val cleanNotes = batch.notes
                                        .split("|")
                                        .map { it.trim() }
                                        .filterNot {
                                            it.startsWith("سازنده:") ||
                                                it.startsWith("اجرت خرید:") ||
                                                it.startsWith("انگ ری‌گیری:")
                                        }
                                        .filter { it.isNotBlank() }
                                        .joinToString(" | ")

                                    val (soldQtyForBatch, soldWeightForBatch) = batchSalesMap[batch.id] ?: Pair(0, 0.0)
                                    val costBasisBatch = if (isSold && batch.netWeight <= 0.001 && (soldQtyForBatch > 0 || soldWeightForBatch > 0.0)) {
                                        batch.copy(
                                            quantity = soldQtyForBatch.coerceAtLeast(1),
                                            weight = soldWeightForBatch,
                                            netWeight = soldWeightForBatch
                                        )
                                    } else {
                                        batch
                                    }
                                    val (purchaseCost, salePrice) = calculateBatchPurchaseAndSale(costBasisBatch)

                                    val isReturned = batch.status == GoldItemEntity.STATUS_RETURNED
                                    val isInRepair = batch.status == GoldItemEntity.STATUS_IN_REPAIR
                                    val isInMelting = batch.status == GoldItemEntity.STATUS_IN_MELTING
                                    val meltOrange = Color(0xFFF97316)

                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isReturned) {
                                                if (colors.isDark) Color(0xFF2E1212) else Color(0xFFFEF2F2)
                                            } else if (isInMelting) {
                                                if (colors.isDark) Color(0xFF2D1908) else Color(0xFFFFF7ED)
                                            } else if (isInRepair) {
                                                if (colors.isDark) Color(0xFF29200E) else Color(0xFFFFFBEB)
                                            } else if (isAvailable) {
                                                if (colors.isDark) Color(0xFF0F2618) else Color(0xFFF0FDF4)
                                            } else {
                                                colors.cardElevated
                                            }
                                        ),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isReturned) Color(0xFFEF4444).copy(alpha = 0.6f)
                                            else if (isInMelting) meltOrange.copy(alpha = 0.7f)
                                            else if (isInRepair) AmberWarn.copy(alpha = 0.6f)
                                            else if (isAvailable) EmeraldGlow.copy(alpha = 0.5f)
                                            else colors.cardBorder
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(9.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            // سطر ۱: شماره پارت، تاریخ، و نشان وضعیت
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
                                                            .size(20.dp)
                                                            .clip(CircleShape)
                                                            .background(GoldPrimary.copy(alpha = 0.2f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = PersianFormatters.toPersianDigits((index + 1).toString()),
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = GoldPrimary
                                                        )
                                                    }
                                                    Text(
                                                        text = "پارت #${PersianFormatters.toPersianDigits((index + 1).toString())}",
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.textPrimary
                                                    )
                                                    Text(
                                                        text = "• ${PersianFormatters.formatPersianDate(batch.createdAt)}",
                                                        fontSize = 9.5.sp,
                                                        color = colors.textSecondary
                                                    )
                                                }

                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    if (!batch.isActive) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(5.dp))
                                                                .background(Color(0xFFEF4444).copy(alpha = 0.15f))
                                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                                        ) {
                                                            Text(
                                                                text = "غیرفعال",
                                                                fontSize = 9.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color(0xFFEF4444)
                                                            )
                                                        }
                                                    }

                                                    // نشان وضعیت
                                                    val isInactiveAvailable = !batch.isActive && isAvailable
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(5.dp))
                                                            .background(
                                                                if (isInactiveAvailable || isReturned) Color(0xFFEF4444).copy(alpha = 0.15f)
                                                                else if (isInMelting) meltOrange.copy(alpha = 0.18f)
                                                                else if (isAvailable) EmeraldGlow.copy(alpha = 0.15f)
                                                                else if (isSold || batch.status == GoldItemEntity.STATUS_MELTED) Color(0xFF374151).copy(alpha = 0.4f)
                                                                else AmberWarn.copy(alpha = 0.15f)
                                                            )
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Text(
                                                            text = when {
                                                                isInactiveAvailable -> "غیرفعال"
                                                                batch.status == GoldItemEntity.STATUS_AVAILABLE -> "موجود در انبار"
                                                                batch.status == GoldItemEntity.STATUS_SOLD -> if (batch.id in voidedOnlySoldBatchIds) "ابطال / مرجوع‌شده" else "فروخته شده"
                                                                batch.status == GoldItemEntity.STATUS_RETURNED -> "پارت مرجوعی"
                                                                batch.status == GoldItemEntity.STATUS_IN_MELTING -> "در حال ذوب"
                                                                batch.status == GoldItemEntity.STATUS_MELTED -> "ذوب شده"
                                                                else -> batch.status
                                                            },
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (isInactiveAvailable || isReturned) Color(0xFFEF4444)
                                                            else if (isInMelting) meltOrange
                                                            else if (isAvailable) EmeraldGlow
                                                            else if (isSold || batch.status == GoldItemEntity.STATUS_MELTED) {
                                                                if (colors.isDark) Color.LightGray else Color(0xFF374151)
                                                            }
                                                            else AmberWarn
                                                        )
                                                    }
                                                    if (!batch.isActive && !isInactiveAvailable &&
                                                        batch.status != GoldItemEntity.STATUS_SOLD &&
                                                        batch.status != GoldItemEntity.STATUS_MELTED &&
                                                        batch.status != "مسترد به سازنده"
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(5.dp))
                                                                .background(Color(0xFFEF4444).copy(alpha = 0.15f))
                                                                .padding(horizontal = 5.dp, vertical = 2.dp)
                                                        ) {
                                                            Text(
                                                                text = "غیرفعال",
                                                                fontSize = 9.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color(0xFFEF4444)
                                                            )
                                                        }
                                                    }
                                                    val isBatchInCart = remember(batch, activeInvoiceCartItems) {
                                                        activeInvoiceCartItems.any { it.containsAnyBatchMatch(batch) }
                                                    }
                                                    if (isBatchInCart && batch.status != GoldItemEntity.STATUS_IN_SALE) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(5.dp))
                                                                .background(AmberWarn.copy(alpha = 0.16f))
                                                                .padding(horizontal = 5.dp, vertical = 2.dp)
                                                        ) {
                                                            Text(
                                                                text = "در سبد فاکتور",
                                                                fontSize = 9.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = AmberWarn
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            // سطر ۲: کد بارکد، موقعیت فیزیکی، و تصویر (در صورت وجود)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(colors.cardBackground.copy(alpha = 0.65f))
                                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.QrCode,
                                                        contentDescription = null,
                                                        tint = GoldPrimary,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Text(
                                                        text = "بارکد: ${batch.barcode}",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = GoldPrimary
                                                    )
                                                }

                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.LocationOn,
                                                        contentDescription = null,
                                                        tint = ModernBlue,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Text(
                                                        text = batch.location,
                                                        fontSize = 10.sp,
                                                        color = ModernBlue,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    if (batch.imageUri.isNotBlank()) {
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        ProductThumbnailImage(
                                                            imageRef = batch.imageUri,
                                                            contentDescription = "عکس کالا",
                                                            contentScale = ContentScale.Crop,
                                                            preferThumbnail = true,
                                                            onClick = {
                                                                fullScreenBatchImage = Triple(batch.imageUri, batch.title, batch.barcode)
                                                            },
                                                            modifier = Modifier
                                                                .size(22.dp)
                                                                .clip(RoundedCornerShape(4.dp))
                                                                .border(0.5.dp, GoldPrimary, RoundedCornerShape(4.dp))
                                                        )
                                                    }
                                                }
                                            }

                                            val batchActiveSerials = GoldBarcodeUtil.resolveActiveSerialBarcodes(batch)
                                            val batchSoldSerials = GoldBarcodeUtil.parseSerialList(batch.soldSerialBarcodes)
                                            if (GoldBarcodeUtil.isPackagedSerialCategory(batch.goldType, batch.title, batch.barcode) &&
                                                (batchActiveSerials.size > 1 || batchSoldSerials.isNotEmpty())
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(GoldPrimary.copy(alpha = 0.08f))
                                                        .border(0.6.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    if (batchActiveSerials.isNotEmpty()) {
                                                        Text(
                                                            text = "بارکدهای سریالی فعال پارت (${PersianFormatters.toPersianDigits(batchActiveSerials.size.toString())} عدد):",
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = GoldPrimary
                                                        )
                                                        @OptIn(ExperimentalLayoutApi::class)
                                                        FlowRow(
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            batchActiveSerials.take(12).forEach { serial ->
                                                                Box(
                                                                    modifier = Modifier
                                                                        .clip(RoundedCornerShape(4.dp))
                                                                        .background(GoldPrimary.copy(alpha = 0.16f))
                                                                        .border(0.6.dp, GoldPrimary.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                                                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                                                                ) {
                                                                    Text(
                                                                        text = serial,
                                                                        fontSize = 9.5.sp,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        color = GoldPrimary
                                                                    )
                                                                }
                                                            }
                                                            if (batchActiveSerials.size > 12) {
                                                                Text(
                                                                    text = "+${PersianFormatters.toPersianDigits((batchActiveSerials.size - 12).toString())} مورد دیگر",
                                                                    fontSize = 9.sp,
                                                                    color = colors.textSecondary,
                                                                    modifier = Modifier.align(Alignment.CenterVertically)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    if (batchSoldSerials.isNotEmpty()) {
                                                        Text(
                                                            text = "فروخته‌شده: ${batchSoldSerials.joinToString(" ، ")}",
                                                            fontSize = 9.sp,
                                                            color = colors.textMuted
                                                        )
                                                    }
                                                }
                                            }

                                            // سطر جدید زیر بارکد: تعداد فروخته‌شده / وزن فروخته‌شده هر پارت
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(colors.cardBackground.copy(alpha = 0.45f))
                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text("تعداد فروخته‌شده: ", fontSize = 10.sp, color = colors.textMuted)
                                                    Text(
                                                        "${PersianFormatters.toPersianDigits(soldQtyForBatch.toString())} عدد",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (soldQtyForBatch > 0) AmberWarn else colors.textSecondary
                                                    )
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text("وزن فروخته‌شده: ", fontSize = 10.sp, color = colors.textMuted)
                                                    Text(
                                                        "${PersianFormatters.formatWeight(soldWeightForBatch)} گرم",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (soldWeightForBatch > 0.0) AmberWarn else colors.textSecondary
                                                    )
                                                }
                                            }

                                            // سطر ۳ (میکروگرید فشرده): عیار، سازنده، تعداد
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(modifier = Modifier.weight(1f)) {
                                                    Text("عیار: ", fontSize = 10.sp, color = colors.textMuted)
                                                    Text(
                                                        PersianFormatters.toPersianDigits(batch.carat.toString()),
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.textPrimary
                                                    )
                                                }
                                                Row(modifier = Modifier.weight(1.3f)) {
                                                    Text("سازنده: ", fontSize = 10.sp, color = colors.textMuted)
                                                    Text(
                                                        manufacturer.ifBlank { "نامشخص" },
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (manufacturer.isNotBlank()) colors.textPrimary else colors.textMuted
                                                    )
                                                }
                                                Row(modifier = Modifier.weight(0.9f), horizontalArrangement = Arrangement.End) {
                                                    Text("تعداد: ", fontSize = 10.sp, color = colors.textMuted)
                                                    Text(
                                                        "${PersianFormatters.toPersianDigits(batch.quantity.toString())} عدد",
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = GoldPrimary
                                                    )
                                                }
                                            }

                                            val isCoinBatch = batch.goldType == "COIN" ||
                                                batch.goldType.contains("سکه") ||
                                                batch.title.contains("سکه") ||
                                                batch.title.contains("پارسیان")
                                            val showStoneDeduction = !isAbshodehBatch && !isCoinBatch

                                            // سطر ۴ (میکروگرید اوزان): ناخالص، کسر سنگ (مخفی برای آبشده/شمش/سکه)، خالص
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(modifier = Modifier.weight(1f)) {
                                                    Text("وزن ناخالص: ", fontSize = 10.sp, color = colors.textMuted)
                                                    Text(
                                                        "${PersianFormatters.formatWeight(batch.weight)}g",
                                                        fontSize = 10.5.sp,
                                                        color = colors.textPrimary
                                                    )
                                                }
                                                if (showStoneDeduction) {
                                                    Row(modifier = Modifier.weight(1f)) {
                                                        Text("کسر سنگ: ", fontSize = 10.sp, color = colors.textMuted)
                                                        Text(
                                                            "${PersianFormatters.formatWeight(batch.stoneWeight)}g",
                                                            fontSize = 10.5.sp,
                                                            color = if (batch.stoneWeight > 0) AmberWarn else colors.textSecondary
                                                        )
                                                    }
                                                }
                                                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                                                    Text("وزن خالص: ", fontSize = 10.sp, color = colors.textMuted)
                                                    Text(
                                                        "${PersianFormatters.formatWeight(batch.netWeight)}g",
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = EmeraldGlow
                                                    )
                                                }
                                            }

                                            val isPureAbshodehBatch = isAbshodehBatch &&
                                                batch.goldType != "شمش" &&
                                                !batch.title.startsWith("شمش")

                                            // در صورت طلای آبشده: نمایش رسمی عیار و وزن تبدیل‌شده به عیار ۷۵۰ استاندارد
                                            if (isAbshodehBatch && convertedWeight750 != null) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(GoldPrimary.copy(alpha = 0.12f))
                                                        .border(0.5.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Text("عیار طلا:", fontSize = 9.5.sp, color = colors.textSecondary)
                                                        Text(
                                                            PersianFormatters.toPersianDigits(batch.carat.toString()),
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = colors.textPrimary
                                                        )
                                                    }
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Text("وزن تبدیل‌شده به عیار ۷۵۰:", fontSize = 9.5.sp, color = GoldPrimary, fontWeight = FontWeight.SemiBold)
                                                        Text(
                                                            "${PersianFormatters.formatWeight(convertedWeight750)} گرم",
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = GoldPrimary
                                                        )
                                                    }
                                                }
                                                if (!isPureAbshodehBatch && assayNumberStr.isNotBlank()) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text("شماره انگ / آزمایشگاه:", fontSize = 9.5.sp, color = colors.textMuted)
                                                        Text(
                                                            text = assayNumberStr,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = PurchaseSkyBlue
                                                        )
                                                    }
                                                }
                                            }

                                            // سطر ۵: در دسته طلای آبشده شماره انگ کنار قیمت خرید گرمی؛ در سایر دسته‌ها قیمت خرید گرمی کنار اجرت فروشگاه
                                            if (isPureAbshodehBatch) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    if (assayNumberStr.isNotBlank()) {
                                                        Row(
                                                            modifier = Modifier.weight(1f),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text("شماره انگ: ", fontSize = 10.sp, color = colors.textMuted)
                                                            Text(
                                                                text = assayNumberStr,
                                                                fontSize = 10.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = PurchaseSkyBlue
                                                            )
                                                        }
                                                    }
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text("قیمت خرید گرمی: ", fontSize = 10.sp, color = colors.textMuted)
                                                        Text(
                                                            if (batch.purchasePricePerGram > 0) "${PersianFormatters.formatCurrency(batch.purchasePricePerGram)} ت" else "ثبت‌نشده",
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = if (batch.purchasePricePerGram > 0) PurchaseSkyBlue else colors.textMuted
                                                        )
                                                    }
                                                }
                                            } else {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text("قیمت خرید گرمی: ", fontSize = 10.sp, color = colors.textMuted)
                                                        Text(
                                                            if (batch.purchasePricePerGram > 0) "${PersianFormatters.formatCurrency(batch.purchasePricePerGram)} ت" else "ثبت‌نشده",
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = if (batch.purchasePricePerGram > 0) PurchaseSkyBlue else colors.textMuted
                                                        )
                                                    }
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text("اجرت فروشگاه: ", fontSize = 10.sp, color = colors.textMuted)
                                                        Text(
                                                            PersianFormatters.formatPercent(batch.wagePercent),
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = EmeraldGlow
                                                        )
                                                    }
                                                }
                                            }

                                            // سطر ۶: اجرت خرید در کنار سود فروشگاه (%)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text("اجرت خرید: ", fontSize = 10.sp, color = colors.textMuted)
                                                    Text(
                                                        if (purchaseWageStr.isNotBlank()) "${PersianFormatters.toPersianDigits(purchaseWageStr)}%" else "۰%",
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (purchaseWageStr.isNotBlank()) PurchaseSkyBlue else colors.textSecondary
                                                    )
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text("سود فروشگاه (%): ", fontSize = 10.sp, color = colors.textMuted)
                                                    Text(
                                                        PersianFormatters.formatPercent(batch.profitPercent),
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = GoldPrimary
                                                    )
                                                }
                                            }

                                            // سطر ۷ (هزینه‌های ذوب/سوخت‌شده و اجرت خرید، بهای تمام‌شده خرید و ارزش برآوردی فروش): کادر جمع‌بندی مالی منظم
                                            val purchaseWagePct = PersianFormatters.parseAmount(purchaseWageStr)
                                            val isBankCoinForCost = (batch.goldType.contains("سکه") || batch.title.contains("سکه")) &&
                                                !batch.goldType.contains("پارسیان") && !batch.title.contains("پارسیان")
                                            val batchNetWt = if (batch.netWeight > 0) batch.netWeight else batch.weight
                                            val resolvedBatchRawWt = if (isBankCoinForCost) 0.0 else resolveBatchTotalNetWeight(batch, batchNetWt)
                                            val batchTotalWeightBd = if (isAbshodehBatch && batch.carat > 0 && batch.carat != 750) {
                                                com.example.data.util.MoneyMath.weight750Equivalent(resolvedBatchRawWt, batch.carat)
                                            } else {
                                                com.example.data.util.MoneyMath.bdStrict(resolvedBatchRawWt, "وزن خالص ردیف")
                                            }
                                            val purchaseWageToman = if (purchaseWagePct > 0.0 && batch.purchasePricePerGram > 0L) {
                                                val unitWage = com.example.data.util.MoneyMath.percentOfDecimal(
                                                    com.example.data.util.MoneyMath.bd(batch.purchasePricePerGram),
                                                    purchaseWagePct
                                                )
                                                val totalWageBd = if (isBankCoinForCost) {
                                                    unitWage.multiply(com.example.data.util.MoneyMath.bd(batch.quantity.coerceAtLeast(1)))
                                                } else {
                                                    batchTotalWeightBd.multiply(unitWage)
                                                }
                                                com.example.data.util.MoneyMath.toToman(totalWageBd)
                                            } else 0L
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (colors.isDark) Color(0xFF131D2A) else Color(0xFFF1F5F9))
                                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (purchaseWagePct > 0.0) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text("هزینه اجرت ساخت خرید (${PersianFormatters.formatPercent(purchaseWagePct)}): ", fontSize = 10.sp, color = colors.textMuted)
                                                        Text(
                                                            if (purchaseWageToman > 0L) "${PersianFormatters.formatCurrency(purchaseWageToman)} ت" else PersianFormatters.formatPercent(purchaseWagePct),
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = PurchaseSkyBlue
                                                        )
                                                    }
                                                }
                                                if (isPureAbshodehBatch && (batch.meltingFee > 0L || batch.burnedExpense > 0L)) {
                                                    if (batch.meltingFee > 0L) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text("هزینه ذوب و ری‌گیری: ", fontSize = 10.sp, color = colors.textMuted)
                                                            Text(
                                                                "${PersianFormatters.formatCurrency(batch.meltingFee)} ت",
                                                                fontSize = 10.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color(0xFFF97316)
                                                            )
                                                        }
                                                    }
                                                    if (batch.burnedExpense > 0L) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text("هزینه سوخت‌شده: ", fontSize = 10.sp, color = colors.textMuted)
                                                            Text(
                                                                "${PersianFormatters.formatCurrency(batch.burnedExpense)} ت",
                                                                fontSize = 10.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color(0xFFEF4444)
                                                            )
                                                        }
                                                    }
                                                }

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("بهای تمام‌شده خرید: ", fontSize = 10.sp, color = colors.textMuted)
                                                    Text(
                                                        if (purchaseCost > 0) "${PersianFormatters.formatCurrency(purchaseCost)} ت" else "—",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = PurchaseSkyBlue
                                                    )
                                                }

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("ارزش برآوردی فروش: ", fontSize = 10.sp, color = colors.textMuted)
                                                    Text(
                                                        if (salePrice > 0) "${PersianFormatters.formatCurrency(salePrice)} ت" else "—",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = EmeraldGlow
                                                    )
                                                }
                                            }

                                            // متعلقات و توضیحات (در صورت وجود)
                                            if (batch.accessories.isNotBlank() || cleanNotes.isNotBlank()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (batch.accessories.isNotBlank()) {
                                                        Text(
                                                            text = "متعلقات: ${batch.accessories}",
                                                            fontSize = 9.5.sp,
                                                            color = colors.textSecondary
                                                        )
                                                    }
                                                    if (batch.accessories.isNotBlank() && cleanNotes.isNotBlank()) {
                                                        Text("•", fontSize = 9.5.sp, color = colors.textMuted)
                                                    }
                                                    if (cleanNotes.isNotBlank()) {
                                                        Text(
                                                            text = "توضیحات: $cleanNotes",
                                                            fontSize = 9.5.sp,
                                                            color = colors.textSecondary
                                                        )
                                                    }
                                                }
                                            }

                                            // سوابق فاکتور فروش در صورت فروخته شدن
                                            if (isSold && batch.soldInvoiceNumber.isNotBlank()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(AmberWarn.copy(alpha = 0.12f))
                                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "سند فاکتور فروش: #${batch.soldInvoiceNumber}",
                                                        fontSize = 9.5.sp,
                                                        color = AmberWarn,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    if (batch.soldTimestamp > 0) {
                                                        Text(
                                                            text = "تاریخ فروش: ${PersianFormatters.formatPersianDate(batch.soldTimestamp)}",
                                                            fontSize = 9.sp,
                                                            color = AmberWarn
                                                        )
                                                    }
                                                }
                                            }

                                            // دکمه تعیین تکلیف کالای مرجوعی روی کارت همان پارت در کارتکس
                                            if (isReturned) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Button(
                                                    onClick = { onProcessReturnedBatch(batch) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.PublishedWithChanges,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                        tint = Color.White
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "تعیین تکلیف این پارت مرجوعی (سازنده / تعمیرات / ذوب)",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                }
                                            }

                                            // دکمه اتمام تعمیر و بازگشت به انبار روی پارت‌های در دست تعمیر
                                            if (isInRepair) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Button(
                                                    onClick = { batchToCompleteRepair = batch },
                                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGlow),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.CheckCircle,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                        tint = Color.White
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "اتمام تعمیر و بازگشت به انبار (موجود)",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                }
                                            }

                                            // دکمه اتمام ذوب و ثبت ری‌گیری یا لغو ذوب روی بوته در حال ذوب
                                            if (isInMelting) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Button(
                                                    onClick = {
                                                        onDismiss()
                                                        onCompleteMelting(batch)
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = meltOrange),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.CheckCircle,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                        tint = Color.White
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "اتمام ذوب، ثبت عیار ری‌گیری و آماده‌سازی شمش",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                OutlinedButton(
                                                    onClick = { batchToCancelMelting = batch },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                                                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.65f)),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(34.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.RestartAlt,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp),
                                                        tint = Color(0xFFEF4444)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "لغو ذوب و بازگشت اقلام",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFFEF4444)
                                                    )
                                                }
                                            }

                                            // دکمه‌های عملیات اختصاصی روی هر پارت (چاپ بارکد، تغییر موقعیت، ویرایش، حذف)
                                            val canChangeBatchLocation = InventoryStockChecker.isPhysicallyPresent(batch)

                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                // دکمه چاپ و پیش‌نمایش بارکد پارت
                                                OutlinedButton(
                                                    onClick = { onShowBarcode(batch) },
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.7f)),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldPrimary),
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(34.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.QrCode,
                                                        contentDescription = "چاپ بارکد",
                                                        modifier = Modifier.size(15.dp),
                                                        tint = GoldPrimary
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = "چاپ بارکد",
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }

                                                // دکمه تغییر موقعیت پارت (فقط برای پارت‌های فعال دارای موجودی تعداد/وزن)
                                                if (canChangeBatchLocation) {
                                                    var showBatchLocationMenu by remember(batch.id) { mutableStateOf(false) }
                                                    Box {
                                                        IconButton(
                                                            onClick = { showBatchLocationMenu = true },
                                                            modifier = Modifier.size(34.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.MoveToInbox,
                                                                contentDescription = "انتقال موقعیت",
                                                                tint = ModernBlue,
                                                                modifier = Modifier.size(17.dp)
                                                            )
                                                        }
                                                        DropdownMenu(
                                                            expanded = showBatchLocationMenu,
                                                            onDismissRequest = { showBatchLocationMenu = false },
                                                            containerColor = colors.cardElevated
                                                        ) {
                                                            GoldItemEntity.ALL_LOCATIONS.forEach { loc ->
                                                                DropdownMenuItem(
                                                                    text = {
                                                                        Text(
                                                                            text = loc,
                                                                            fontSize = 12.sp,
                                                                            fontWeight = if (batch.location == loc) FontWeight.Bold else FontWeight.Normal,
                                                                            color = if (batch.location == loc) GoldPrimary else colors.textPrimary
                                                                        )
                                                                    },
                                                                    onClick = {
                                                                        showBatchLocationMenu = false
                                                                        onChangeBatchLocation(batch, loc)
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }

                                                // دکمه آیکنی ویرایش مشخصات پارت (با بررسی وضعیت قفل‌شده پارت)
                                                val batchEditDecision = remember(batch) {
                                                    InventoryStockChecker.checkBatchPartEditPermission(batch)
                                                }
                                                val isBatchEditBlocked = batchEditDecision is InventoryStockChecker.EditDecision.Blocked
                                                IconButton(
                                                    onClick = {
                                                        if (batchEditDecision is InventoryStockChecker.EditDecision.Blocked) {
                                                            val bIdx = matchingBatches.indexOfFirst { it.id == batch.id }
                                                                .let { if (it >= 0) it + 1 else index + 1 }
                                                            blockedEditBatchInfo = bIdx to batchEditDecision.reason
                                                        } else {
                                                            batchToEdit = batch
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(
                                                            if (isBatchEditBlocked) colors.cardBorder.copy(alpha = 0.25f)
                                                            else PurchaseSkyBlue.copy(alpha = 0.14f)
                                                        )
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Edit,
                                                        contentDescription = "ویرایش پارت",
                                                        tint = if (isBatchEditBlocked) colors.textSecondary.copy(alpha = 0.6f) else PurchaseSkyBlue,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }

                                                // دکمه حذف پارت (با بررسی وضعیت حفاظت‌شده در دیالوگ)
                                                val batchDeleteDecision = remember(batch, activeInvoiceCartItems, allSalesInvoices) {
                                                    InventoryStockChecker.checkDeletePermission(
                                                        item = batch,
                                                        activeInvoiceCartItems = activeInvoiceCartItems,
                                                        allSalesInvoices = allSalesInvoices
                                                    )
                                                }
                                                val isBatchDeleteBlocked = batchDeleteDecision is InventoryStockChecker.DeleteDecision.Blocked
                                                IconButton(
                                                    onClick = { batchToDelete = batch },
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(
                                                            if (isBatchDeleteBlocked) colors.cardBorder.copy(alpha = 0.25f)
                                                            else Color(0xFFEF4444).copy(alpha = 0.12f)
                                                        )
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Delete,
                                                        contentDescription = "حذف پارت",
                                                        tint = if (isBatchDeleteBlocked) colors.textSecondary.copy(alpha = 0.6f) else Color(0xFFEF4444),
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }
                                            }

                                            if (onShowBatchHistory != null) {
                                                val partNum = matchingBatches.indexOfFirst { it.id == batch.id }
                                                    .let { if (it >= 0) it + 1 else index + 1 }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                OutlinedButton(
                                                    onClick = { onShowBatchHistory(batch, partNum) },
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(1.dp, ModernBlue.copy(alpha = 0.65f)),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        containerColor = ModernBlue.copy(alpha = 0.08f),
                                                        contentColor = ModernBlue
                                                    ),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .testTag("part_history_button_${batch.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.History,
                                                        contentDescription = "تاریخچه پارت",
                                                        tint = ModernBlue,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "تاریخچه پارت",
                                                        fontSize = 11.5.sp,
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
        }
    }

    // مودال اسکنر بارکد
    if (showScanner) {
        BarcodeScannerModal(
            title = "اسکن بارکد در کارتکس مدل",
            subtitle = "بارکد قطعه را در کادر دوربین قرار دهید",
            onBarcodeScanned = { barcode ->
                barcodeSearchQuery = barcode.trim()
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }

    if (fullScreenBatchImage != null) {
        val (imgRef, imgTitle, imgBarcode) = fullScreenBatchImage!!
        ProductImageViewerDialog(
            imageRef = imgRef,
            title = imgTitle,
            subtitle = imgBarcode,
            onDismiss = { fullScreenBatchImage = null }
        )
    }

    // دیالوگ ویرایش مشخصات پارت
    if (batchToEdit != null) {
        val b = batchToEdit!!
        val bIdx = matchingBatches.indexOfFirst { it.id == b.id }.let { if (it >= 0) it + 1 else 1 }
        val otherBarcodes = remember(allInventory, b.id) {
            allInventory
                .filter { it.id != b.id }
                .flatMap { GoldBarcodeUtil.resolveAllBatchBarcodes(it) }
                .toSet()
        }
        EditBatchPartDialog(
            batch = b,
            batchIndex = bIdx,
            existingOtherBarcodes = otherBarcodes,
            onDismiss = { batchToEdit = null },
            onSave = { updated ->
                batchToEdit = null
                onEditBatch(updated)
            },
            onSaveWithInitialLocation = if (onEditBatchWithInitialLocation != null) {
                { updated, initialLocation ->
                    batchToEdit = null
                    onEditBatchWithInitialLocation(updated, initialLocation)
                }
            } else null
        )
    }

    // دیالوگ اطلاع‌رسانی مسدود بودن ویرایش پارت در وضعیت‌های قفل‌شده
    if (blockedEditBatchInfo != null) {
        val (blockedIdx, blockedReason) = blockedEditBatchInfo!!
        AlertDialog(
            onDismissRequest = { blockedEditBatchInfo = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = Color(0xFFF59E0B),
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = "امکان ویرایش پارت #${PersianFormatters.toPersianDigits(blockedIdx.toString())} وجود ندارد",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = blockedReason,
                    fontSize = 12.5.sp,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = { blockedEditBatchInfo = null },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("متوجه شدم", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // دیالوگ تأیید یا مسدودسازی حذف پارت
    if (batchToDelete != null) {
        val b = batchToDelete!!
        val bIdx = matchingBatches.indexOfFirst { it.id == b.id }.let { if (it >= 0) it + 1 else 1 }
        val deleteDecision = remember(b, activeInvoiceCartItems, allSalesInvoices) {
            InventoryStockChecker.checkDeletePermission(
                item = b,
                activeInvoiceCartItems = activeInvoiceCartItems,
                allSalesInvoices = allSalesInvoices
            )
        }
        if (deleteDecision is InventoryStockChecker.DeleteDecision.Blocked) {
            AlertDialog(
                onDismissRequest = { batchToDelete = null },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Text(
                        text = "امکان حذف مستقیم پارت #${PersianFormatters.toPersianDigits(bIdx.toString())} وجود ندارد",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = colors.textPrimary
                    )
                },
                text = {
                    Text(
                        text = deleteDecision.reason,
                        fontSize = 12.5.sp,
                        color = colors.textSecondary
                    )
                },
                confirmButton = {
                    if (deleteDecision.canCancelMelting) {
                        Button(
                            onClick = {
                                val target = batchToDelete!!
                                batchToDelete = null
                                batchToCancelMelting = target
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("لغو ذوب و بازگشت اقلام", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = { batchToDelete = null },
                            colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("متوجه شدم", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                dismissButton = {
                    if (deleteDecision.canCancelMelting) {
                        TextButton(onClick = { batchToDelete = null }) {
                            Text("بستن", color = colors.textSecondary, fontSize = 12.sp)
                        }
                    }
                }
            )
        } else {
            val allowedWarning = (deleteDecision as? InventoryStockChecker.DeleteDecision.Allowed)?.warningMessage
            val confirmBody = buildString {
                append("آیا از حذف پارت #${PersianFormatters.toPersianDigits(bIdx.toString())} با بارکد «${b.barcode}»، وزن ${PersianFormatters.formatWeight(b.netWeight)} گرم و تعداد ${PersianFormatters.toPersianDigits(InventoryStockChecker.resolveInventoryUnitCount(b).toString())} عدد اطمینان دارید؟")
                if (!allowedWarning.isNullOrBlank()) {
                    append("\n\n$allowedWarning")
                } else {
                    append("\nاین عملیات غیرقابل بازگشت است.")
                }
            }
            AlertDialog(
                onDismissRequest = { batchToDelete = null },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Text(
                        text = "تأیید حذف پارت #${PersianFormatters.toPersianDigits(bIdx.toString())}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = colors.textPrimary
                    )
                },
                text = {
                    Text(
                        text = confirmBody,
                        fontSize = 12.5.sp,
                        color = colors.textSecondary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val target = batchToDelete!!
                            batchToDelete = null
                            onDeleteBatch(target)
                            if (matchingBatches.size <= 1) {
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("حذف قطعی", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { batchToDelete = null }) {
                        Text("انصراف", color = colors.textSecondary, fontSize = 12.sp)
                    }
                }
            )
        }
    }

    // دیالوگ تأیید لغو ذوب و بازگشت اقلام به وضعیت مرجوعی
    if (batchToCancelMelting != null) {
        val meltCrucible = batchToCancelMelting!!
        AlertDialog(
            onDismissRequest = { batchToCancelMelting = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = null,
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = "لغو عملیات ذوب",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = "آیا از لغو ذوب پارت «${meltCrucible.title}» با بارکد ${meltCrucible.barcode} اطمینان دارید؟ با تأیید، پارت داخل کوره و سند ذوب حذف شده و قطعات اولیه به وضعیت «مرجوعی» در انبار بازمی‌گردند.",
                    fontSize = 12.5.sp,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = batchToCancelMelting!!
                        batchToCancelMelting = null
                        onCancelMelting(target)
                        if (matchingBatches.size <= 1) {
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("لغو ذوب و بازگشت اقلام", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { batchToCancelMelting = null }) {
                    Text("انصراف", color = colors.textSecondary, fontSize = 12.sp)
                }
            }
        )
    }

    // دیالوگ اتمام تعمیر کارگاهی و ثبت مجدد به عنوان موجود
    if (batchToCompleteRepair != null) {
        val b = batchToCompleteRepair!!
        CompleteWorkshopRepairDialog(
            batch = b,
            onDismiss = { batchToCompleteRepair = null },
            onConfirm = { finalGross, finalStone, targetLoc, notes ->
                batchToCompleteRepair = null
                onCompleteRepair(b, finalGross, finalStone, targetLoc, notes)
            }
        )
    }
}

@Composable
private fun CompleteWorkshopRepairDialog(
    batch: GoldItemEntity,
    onDismiss: () -> Unit,
    onConfirm: (finalGrossWeight: Double, finalStoneWeight: Double, targetLocation: String, notes: String) -> Unit
) {
    val colors = LocalAppColors.current
    val isBankCoin = (batch.goldType.contains("سکه") || batch.title.contains("سکه")) &&
        !batch.goldType.contains("پارسیان") && !batch.title.contains("پارسیان")

    var grossWeightInput by remember(batch.id) { mutableStateOf(if (batch.weight > 0) batch.weight.toString() else "") }
    var stoneWeightInput by remember(batch.id) { mutableStateOf(if (batch.stoneWeight > 0) batch.stoneWeight.toString() else "0") }
    var targetLocation by remember(batch.id) { mutableStateOf(GoldItemEntity.LOCATION_SHOWCASE) }
    var repairNotesInput by remember(batch.id) { mutableStateOf("تعمیر و پرداخت تکمیل شد") }

    val parsedGross = PersianFormatters.parseAmount(grossWeightInput)
    val parsedStone = PersianFormatters.parseAmount(stoneWeightInput)
    val calculatedNet = (parsedGross - parsedStone).coerceAtLeast(0.0)
    val isValid = isBankCoin || parsedGross > 0.0

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                    border = BorderStroke(1.2.dp, EmeraldGlow.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldGlow.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = EmeraldGlow,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "اتمام تعمیر و بازگشت به انبار",
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "«${batch.title}» • بارکد: ${batch.barcode}",
                                        color = GoldPrimary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                            }
                        }

                        Text(
                            text = "💡 با تأیید این فرم، وضعیت قطعه از «در دست تعمیر» به «موجود» تغییر یافته و مجدداً در موجودی ویترین و فروش فعال می‌شود.",
                            fontSize = 11.sp,
                            color = EmeraldGlow,
                            lineHeight = 16.sp
                        )

                        if (!isBankCoin) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GoldInputField(
                                    label = "وزن ناخالص نهایی (گرم) *",
                                    value = grossWeightInput,
                                    onValueChange = { grossWeightInput = it },
                                    trailingIcon = Icons.Default.Scale,
                                    iconTint = GoldPrimary,
                                    keyboardType = KeyboardType.Decimal,
                                    visualTransformation = VisualTransformation.None,
                                    modifier = Modifier.weight(1.2f)
                                )
                                GoldInputField(
                                    label = "کسر سنگ (گرم)",
                                    value = stoneWeightInput,
                                    onValueChange = { stoneWeightInput = it },
                                    trailingIcon = Icons.Default.Scale,
                                    iconTint = Color(0xFFEF4444),
                                    keyboardType = KeyboardType.Decimal,
                                    visualTransformation = VisualTransformation.None,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            CalculatedNetWeightBanner(calculatedNetWeight = calculatedNet)
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text("موقعیت بازگشت به انبار:", fontSize = 11.5.sp, color = colors.textSecondary)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    GoldItemEntity.LOCATION_SHOWCASE,
                                    GoldItemEntity.LOCATION_SAFE,
                                    GoldItemEntity.LOCATION_BACKSTOCK
                                ).forEach { loc ->
                                    val isSel = targetLocation == loc
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { targetLocation = loc },
                                        label = {
                                            Text(
                                                text = loc,
                                                fontSize = 11.sp,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmeraldGlow.copy(alpha = 0.2f),
                                            selectedLabelColor = EmeraldGlow,
                                            containerColor = colors.cardElevated,
                                            labelColor = colors.textSecondary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isSel,
                                            borderColor = if (isSel) EmeraldGlow else colors.cardBorder
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        GoldInputField(
                            label = "توضیحات اتمام تعمیر (اختیاری)",
                            value = repairNotesInput,
                            onValueChange = { repairNotesInput = it },
                            trailingIcon = Icons.Default.Info,
                            iconTint = GoldPrimary,
                            keyboardType = KeyboardType.Text,
                            visualTransformation = VisualTransformation.None,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("انصراف", color = colors.textSecondary, fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    onConfirm(
                                        if (isBankCoin) batch.weight else parsedGross,
                                        if (isBankCoin) batch.stoneWeight else parsedStone,
                                        targetLocation,
                                        repairNotesInput
                                    )
                                },
                                enabled = isValid,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGlow),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1.6f)
                            ) {
                                Text(
                                    text = "تأیید و بازگشت به انبار",
                                    color = Color.White,
                                    fontSize = 12.sp,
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

/**
 * دیالوگ تخصصی ویرایش مشخصات اختصاصی یک پارت
 * شامل: بارکد، موقعیت، تعداد، وزن ناخالص، کسر سنگ، عیار، قیمت و اجرت خرید، اجرت و سود فروشگاه، و خلاصه برآورد مالکیتی
 */
@Composable
private fun OldEditBatchPartDialogUnused(
    batch: GoldItemEntity,
    batchIndex: Int,
    onDismiss: () -> Unit,
    onSave: (GoldItemEntity) -> Unit
) {
    val colors = LocalAppColors.current

    var barcodeInput by remember { mutableStateOf(batch.barcode) }
    var location by remember { mutableStateOf(batch.location) }
    var quantityInput by remember { mutableStateOf(batch.quantity.toString()) }
    var weightInput by remember { mutableStateOf(if (batch.weight > 0) batch.weight.toString() else "") }
    var stoneWeightInput by remember { mutableStateOf(if (batch.stoneWeight > 0) batch.stoneWeight.toString() else "0") }
    var caratInput by remember { mutableStateOf(batch.carat.toString()) }
    var purchasePriceInput by remember { mutableStateOf(if (batch.purchasePricePerGram > 0L) batch.purchasePricePerGram.toString() else "") }
    var purchaseWageInput by remember {
        val fromNotes = if (batch.notes.contains("اجرت خرید:")) {
            batch.notes.substringAfter("اجرت خرید:").substringBefore("%").substringBefore("|").trim()
        } else ""
        mutableStateOf(fromNotes)
    }
    var wagePercentInput by remember { mutableStateOf(if (batch.wagePercent > 0) batch.wagePercent.toString() else "") }
    var profitPercentInput by remember { mutableStateOf(if (batch.profitPercent > 0) batch.profitPercent.toString() else "7") }
    var accessoriesInput by remember { mutableStateOf(batch.accessories) }

    val parsedWeight = PersianFormatters.parseAmount(weightInput)
    val parsedStone = PersianFormatters.parseAmount(stoneWeightInput)
    val calculatedNetWeight = (parsedWeight - parsedStone).coerceAtLeast(0.0)
    val parsedQty = quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val parsedPurchasePrice = PersianFormatters.parseToman(purchasePriceInput)
    val parsedPurchaseWage = PersianFormatters.parseAmount(purchaseWageInput)
    val parsedWagePercent = PersianFormatters.parseAmount(wagePercentInput)
    val parsedProfitPercent = profitPercentInput.toDoubleOrNull() ?: 7.0

    // محاسبه برآورد مالکیتی و مالی پارت
    val totalCost = if (parsedPurchasePrice > 0L) {
        val base = com.example.data.util.MoneyMath.bdStrict(calculatedNetWeight, "وزن خالص")
            .multiply(com.example.data.util.MoneyMath.bd(parsedPurchasePrice))
            .multiply(com.example.data.util.MoneyMath.bd(parsedQty))
        val wCost = if (parsedPurchaseWage > 0.0) com.example.data.util.MoneyMath.percentOfDecimal(base, parsedPurchaseWage) else java.math.BigDecimal.ZERO
        com.example.data.util.MoneyMath.toToman(base.add(wCost))
    } else 0L

    val estSale = if (parsedPurchasePrice > 0L) {
        val baseW = com.example.data.util.MoneyMath.bdStrict(calculatedNetWeight, "وزن خالص")
            .multiply(com.example.data.util.MoneyMath.bd(parsedPurchasePrice))
        val wageVal = com.example.data.util.MoneyMath.percentOfDecimal(baseW, parsedWagePercent)
        val sub = baseW.add(wageVal).multiply(com.example.data.util.MoneyMath.bd(parsedQty))
        com.example.data.util.MoneyMath.toToman(sub.add(com.example.data.util.MoneyMath.percentOfDecimal(sub, parsedProfitPercent)))
    } else 0L

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.70f))
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 680.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                    border = BorderStroke(1.2.dp, GoldPrimary.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // سربرگ
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ویرایش مشخصات پارت #${PersianFormatters.toPersianDigits(batchIndex.toString())}",
                                color = colors.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                            }
                        }

                        HorizontalDivider(color = colors.cardBorder)

                        // ۱. بارکد پارت
                        OutlinedTextField(
                            value = barcodeInput,
                            onValueChange = { raw ->
                                val english = PersianFormatters.normalizeToEnglishDigits(raw)
                                barcodeInput = english.filter { (it in '0'..'9') || (it in 'a'..'z') || (it in 'A'..'Z') || it == '-' }.take(20)
                            },
                            label = { Text("کد بارکد این پارت", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = GoldPrimary,
                                unfocusedBorderColor = colors.cardBorder
                            )
                        )

                        // ۲. موقعیت فیزیکی
                        Text("موقعیت فیزیکی نگهداری طلا:", fontSize = 11.sp, color = colors.textSecondary, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GoldItemEntity.ALL_LOCATIONS.forEach { loc ->
                                val isSel = location == loc
                                FilterChip(
                                    selected = isSel,
                                    onClick = { location = loc },
                                    label = { Text(loc, fontSize = 10.5.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ModernBlue.copy(alpha = 0.25f),
                                        selectedLabelColor = ModernBlue,
                                        containerColor = colors.cardElevated,
                                        labelColor = colors.textSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSel,
                                        borderColor = if (isSel) ModernBlue else colors.cardBorder
                                    )
                                )
                            }
                        }

                        // ۳. تعداد، وزن ناخالص، کسر سنگ، عیار
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // تعداد
                            OutlinedTextField(
                                value = quantityInput,
                                onValueChange = { quantityInput = PersianFormatters.normalizeToEnglishDigits(it).filter { ch -> ch in '0'..'9' } },
                                label = { Text("تعداد", fontSize = 10.5.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = GoldPrimary,
                                    unfocusedBorderColor = colors.cardBorder
                                )
                            )

                            // وزن ناخالص
                            OutlinedTextField(
                                value = weightInput,
                                onValueChange = { weightInput = PersianFormatters.sanitizeDecimalInput(it) },
                                label = { Text("وزن ناخالص (g)", fontSize = 10.5.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = EmeraldGlow,
                                    unfocusedBorderColor = colors.cardBorder
                                )
                            )

                            // کسر سنگ
                            OutlinedTextField(
                                value = stoneWeightInput,
                                onValueChange = { stoneWeightInput = PersianFormatters.sanitizeDecimalInput(it) },
                                label = { Text("کسر سنگ", fontSize = 10.5.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1.0f),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AmberWarn,
                                    unfocusedBorderColor = colors.cardBorder
                                )
                            )

                            // عیار
                            OutlinedTextField(
                                value = caratInput,
                                onValueChange = { caratInput = PersianFormatters.normalizeToEnglishDigits(it).filter { ch -> ch in '0'..'9' }.take(4) },
                                label = { Text("عیار", fontSize = 10.5.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = GoldPrimary,
                                    unfocusedBorderColor = colors.cardBorder
                                )
                            )
                        }

                        // بنر وزن خالص
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(EmeraldGlow.copy(alpha = 0.12f))
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("وزن خالص محاسبه‌شده:", fontSize = 11.sp, color = colors.textSecondary)
                            Text(
                                "${PersianFormatters.formatWeight(calculatedNetWeight)} گرم",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldGlow
                            )
                        }

                        // ۴. قیمت خرید گرمی و اجرت ساخت خرید
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = purchasePriceInput,
                                onValueChange = { purchasePriceInput = PersianFormatters.sanitizeDecimalInput(it) },
                                label = { Text("قیمت خرید گرمی (ت)", fontSize = 10.5.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = GoldPrimary,
                                    unfocusedBorderColor = colors.cardBorder
                                )
                            )

                            OutlinedTextField(
                                value = purchaseWageInput,
                                onValueChange = { purchaseWageInput = PersianFormatters.sanitizeDecimalInput(it) },
                                label = { Text("اجرت ساخت خرید (%)", fontSize = 10.5.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1.0f),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = GoldPrimary,
                                    unfocusedBorderColor = colors.cardBorder
                                )
                            )
                        }

                        // ۵. اجرت فروشگاه و سود فروشگاه
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = wagePercentInput,
                                onValueChange = { wagePercentInput = PersianFormatters.sanitizeDecimalInput(it) },
                                label = { Text("اجرت فروشگاه (%)", fontSize = 10.5.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = EmeraldGlow,
                                    unfocusedBorderColor = colors.cardBorder
                                )
                            )

                            OutlinedTextField(
                                value = profitPercentInput,
                                onValueChange = { profitPercentInput = PersianFormatters.sanitizeDecimalInput(it) },
                                label = { Text("سود فروشگاه (%)", fontSize = 10.5.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = GoldPrimary,
                                    unfocusedBorderColor = colors.cardBorder
                                )
                            )
                        }

                        // ۶. متعلقات
                        OutlinedTextField(
                            value = accessoriesInput,
                            onValueChange = { accessoriesInput = it },
                            label = { Text("متعلقات و سنگ‌ها (اختیاری)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = GoldPrimary,
                                unfocusedBorderColor = colors.cardBorder
                            )
                        )

                        // خلاصه برآورد مالکیتی و مالی پارت
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = if (colors.isDark) Color(0xFF131D2A) else Color(0xFFF1F5F9)),
                            border = BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("بهای تمام‌شده خرید پارت:", fontSize = 10.5.sp, color = colors.textSecondary)
                                    Text(
                                        if (totalCost > 0) "${PersianFormatters.formatCurrency(totalCost)} تومان" else "—",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PurchaseSkyBlue
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("ارزش برآوردی فروش پارت:", fontSize = 10.5.sp, color = colors.textSecondary)
                                    Text(
                                        if (estSale > 0) "${PersianFormatters.formatCurrency(estSale)} تومان" else "—",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldGlow
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // دکمه‌های انصراف و ذخیره
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("انصراف", color = colors.textSecondary, fontSize = 12.sp)
                            }

                            Button(
                                onClick = {
                                    val cleanUserNotes = batch.notes
                                        .split("|")
                                        .map { it.trim() }
                                        .filterNot { it.startsWith("سازنده:") || it.startsWith("اجرت خرید:") }
                                        .filter { it.isNotBlank() }
                                        .joinToString(" | ")

                                    val existingMfg = if (batch.notes.contains("سازنده:")) {
                                        batch.notes.substringAfter("سازنده:").substringBefore("|").trim()
                                    } else ""

                                    val updatedNotes = buildString {
                                        if (existingMfg.isNotBlank()) append("سازنده: $existingMfg")
                                        if (purchaseWageInput.isNotBlank()) {
                                            if (isNotEmpty()) append(" | ")
                                            append("اجرت خرید: ${purchaseWageInput}%")
                                        }
                                        if (cleanUserNotes.isNotBlank()) {
                                            if (isNotEmpty()) append(" | ")
                                            append(cleanUserNotes)
                                        }
                                    }

                                    val updated = batch.copy(
                                        barcode = barcodeInput.trim().ifBlank { batch.barcode },
                                        location = location.trim().ifBlank { batch.location },
                                        quantity = parsedQty,
                                        weight = parsedWeight,
                                        stoneWeight = parsedStone,
                                        netWeight = calculatedNetWeight,
                                        carat = caratInput.toIntOrNull() ?: batch.carat,
                                        purchasePricePerGram = parsedPurchasePrice,
                                        wagePercent = parsedWagePercent,
                                        profitPercent = parsedProfitPercent,
                                        accessories = accessoriesInput.trim(),
                                        notes = updatedNotes
                                    )
                                    onSave(updated)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("ذخیره تغییرات پارت", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
