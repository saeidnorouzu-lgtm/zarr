package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.MarketIconType
import com.example.data.model.MarketItem
import com.example.data.model.MarketSymbols
import com.example.data.model.PriceStatus
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.BgCardElevated
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.InputBg
import com.example.ui.theme.InputBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.frostedGlassCard
import java.util.Locale

/**
 * Model representing a convertible asset item with its live pricing
 */
data class ConvertAssetItem(
    val key: String,
    val title: String,
    val categoryName: String,
    val unit: String,
    val iconType: MarketIconType,
    val rawLivePrice: Double, // Price in its native currency (USD/Toman)
    val priceInToman: Double  // Unified price converted to Toman
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyConvertBottomSheet(
    marketItems: List<MarketItem> = emptyList(),
    onDismiss: () -> Unit
) {
    // 1. Calculate live reference prices
    val liveDollarPrice = remember(marketItems) {
        marketItems.find {
            it.id == "dollar" || it.id == "usd" || it.symbolKey == "dollar" || it.symbolKey == "usd" || it.title.contains("دلار")
        }?.price ?: 89500.0
    }

    val liveTetherPrice = remember(marketItems, liveDollarPrice) {
        marketItems.find {
            it.id == "tether" || it.id == "usdt" || it.symbolKey == "tether" || it.symbolKey == "usdt" || it.title.contains("تتر")
        }?.price ?: (liveDollarPrice + 300.0)
    }

    // 2. Build complete list of convertible assets with unified Toman prices
    val allAssets = remember(marketItems, liveDollarPrice, liveTetherPrice) {
        val list = mutableListOf<ConvertAssetItem>()

        // Add Toman as base cash option
        list.add(
            ConvertAssetItem(
                key = "toman",
                title = "تومان (وجه نقد)",
                categoryName = "ارزهای بین‌المللی",
                unit = "تومان",
                iconType = MarketIconType.USD,
                rawLivePrice = 1.0,
                priceInToman = 1.0
            )
        )

        MarketSymbols.ALL_SYMBOLS.forEach { sym ->
            val liveItem = marketItems.find { it.symbolKey == sym.key || it.id == sym.key }
            val rawPrice = liveItem?.price ?: sym.defaultPrice

            // در صورتی که نماد مخفی باشد و هنوز قیمتی از API برای آن دریافت نشده باشد، در لیست تبدیل نمایش داده نمی‌شود
            if (sym.isHiddenUntilLive && (rawPrice <= 0.0 || (liveItem?.status != PriceStatus.VALID && liveItem?.status != PriceStatus.STALE))) {
                return@forEach
            }

            val tomanPrice = when {
                sym.key == "tether" -> rawPrice
                sym.unit.contains("دلار") -> rawPrice * liveDollarPrice
                sym.unit.contains("تتر") -> rawPrice * liveTetherPrice
                else -> rawPrice
            }

            list.add(
                ConvertAssetItem(
                    key = sym.key,
                    title = sym.title,
                    categoryName = sym.category.title,
                    unit = sym.unit,
                    iconType = sym.iconType,
                    rawLivePrice = rawPrice,
                    priceInToman = tomanPrice
                )
            )
        }
        list
    }

    // Selected Source and Target Asset Keys (preserved across live marketItems refreshes)
    var sourceAssetKey by remember { mutableStateOf("dollar") }
    var targetAssetKey by remember { mutableStateOf("toman") }

    val sourceAsset = allAssets.find { it.key == sourceAssetKey }
        ?: allAssets.find { it.key == "dollar" }
        ?: allAssets[0]
    val targetAsset = allAssets.find { it.key == targetAssetKey }
        ?: allAssets.find { it.key == "toman" }
        ?: allAssets.find { it.key == "coin" }
        ?: allAssets.getOrElse(1) { allAssets[0] }

    var amountInput by remember { mutableStateOf("1") }
    var selectingForSource by remember { mutableStateOf<Boolean?>(null) } // null = closed, true = source, false = target

    // Helper: Is this an indivisible official coin (i.e. cannot be split into fractions less than 1 coin)
    fun isIndivisibleCoin(asset: ConvertAssetItem): Boolean {
        val key = asset.key.lowercase()
        val isParsian = key.contains("parsian") || asset.title.contains("پارسیان")
        val isOfficialCoin = asset.iconType == MarketIconType.FULL_COIN ||
                asset.iconType == MarketIconType.HALF_COIN ||
                asset.iconType == MarketIconType.QUARTER_COIN ||
                key.contains("coin") ||
                key.contains("gerami") ||
                key.contains("bahar") ||
                key.contains("emami") ||
                asset.unit == "عدد" ||
                asset.unit == "قطعه"

        return isOfficialCoin && !isParsian
    }

    // Calculations
    val inputAmount = PersianFormatters.parseAmount(amountInput)
    val totalTomanValue = inputAmount * sourceAsset.priceInToman
    val rawTargetAmount = if (targetAsset.priceInToman > 0) {
        totalTomanValue / targetAsset.priceInToman
    } else 0.0

    val isTargetIndivisibleCoin = isIndivisibleCoin(targetAsset)
    // Check if insufficient funds to buy even 1 whole coin
    val isInsufficientForCoin = isTargetIndivisibleCoin && inputAmount > 0 && totalTomanValue < targetAsset.priceInToman
    val targetEquivalentAmount = if (isInsufficientForCoin) 0.0 else rawTargetAmount

    // Direct exchange rate (1 Unit of Source = X Units of Target)
    val unitExchangeRate = if (targetAsset.priceInToman > 0) {
        sourceAsset.priceInToman / targetAsset.priceInToman
    } else 0.0

    val reverseExchangeRate = if (sourceAsset.priceInToman > 0) {
        targetAsset.priceInToman / sourceAsset.priceInToman
    } else 0.0

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler {
            onDismiss()
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val colors = LocalAppColors.current
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .statusBarsPadding(),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.92f),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = colors.sheetBackground,
                    tonalElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        // Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(36.dp)
                            ) {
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
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "تبدیل هوشمند ارز و دارایی‌ها",
                                        color = colors.textPrimary,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val liveDotColor = if (colors.isDark) EmeraldGlow else Color(0xFF059669)
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(liveDotColor, CircleShape)
                                        )
                                        Text(
                                            text = "نرخ‌های زنده بازار",
                                            color = liveDotColor,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                val iconBoxBg = if (colors.isDark) CyanAccent.copy(alpha = 0.15f) else Color(0xFFE0F2FE)
                                val iconTint = if (colors.isDark) CyanAccent else Color(0xFF0284C7)
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(iconBoxBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CurrencyExchange,
                                        contentDescription = null,
                                        tint = iconTint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // 1. SECTION: SOURCE ASSET (از نماد مبدا)
                            CompactAssetCard(
                                label = "از نماد مبدا (ورودی):",
                                selectedAsset = sourceAsset,
                                amount = amountInput,
                                onAmountChange = { amountInput = it },
                                isInputEditable = true,
                                onClickSelect = { selectingForSource = true },
                                onQuickAssetSelect = { asset -> sourceAssetKey = asset.key },
                                quickAssetKeys = listOf("dollar", "gold18", "coin", "tether", "toman"),
                                allAssets = allAssets
                            )

                            // SWAP BUTTON (COMPACT)
                            val swapAccent = if (colors.isDark) CyanAccent else Color(0xFF0284C7)
                            val swapBg = if (colors.isDark) BgCardElevated else colors.cardElevated
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(1.dp)
                                        .background(colors.cardBorder)
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(swapBg)
                                        .border(1.2.dp, swapAccent, CircleShape)
                                        .clickable {
                                            val tempKey = sourceAsset.key
                                            sourceAssetKey = targetAsset.key
                                            targetAssetKey = tempKey
                                        }
                                        .padding(6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SwapVert,
                                        contentDescription = "جابجایی مبدا و مقصد",
                                        tint = swapAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(1.dp)
                                        .background(colors.cardBorder)
                                )
                            }

                            // 2. SECTION: TARGET ASSET (به نماد هدف)
                            CompactAssetCard(
                                label = "به نماد هدف (مقصد تبدیل):",
                                selectedAsset = targetAsset,
                                amount = if (isInsufficientForCoin) "۰" else formatAssetAmount(targetEquivalentAmount, targetAsset.key),
                                onAmountChange = { /* Read only */ },
                                isInputEditable = false,
                                onClickSelect = { selectingForSource = false },
                                onQuickAssetSelect = { asset -> targetAssetKey = asset.key },
                                quickAssetKeys = listOf("toman", "dollar", "gold18", "coin", "tether", "bitcoin"),
                                allAssets = allAssets
                            )

                            // 3. RESULT SHOWCASE CARD (COMPACT)
                            ConversionSummaryCard(
                                sourceAsset = sourceAsset,
                                targetAsset = targetAsset,
                                inputAmount = inputAmount,
                                targetEquivalentAmount = targetEquivalentAmount,
                                totalTomanValue = totalTomanValue,
                                unitExchangeRate = unitExchangeRate,
                                reverseExchangeRate = reverseExchangeRate,
                                isInsufficientForCoin = isInsufficientForCoin
                            )

                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }
            }
        }

        // Asset Selection Modal Dialog
        if (selectingForSource != null) {
            val isSource = selectingForSource == true
            AssetPickerModal(
                title = if (isSource) "انتخاب نماد مبدا" else "انتخاب نماد هدف (مقصد)",
                allAssets = allAssets,
                selectedKey = if (isSource) sourceAsset.key else targetAsset.key,
                onAssetSelected = { chosen ->
                    if (isSource) {
                        sourceAssetKey = chosen.key
                    } else {
                        targetAssetKey = chosen.key
                    }
                    selectingForSource = null
                },
                onDismiss = { selectingForSource = null }
            )
        }
    }
}

@Composable
private fun CompactAssetCard(
    label: String,
    selectedAsset: ConvertAssetItem,
    amount: String,
    onAmountChange: (String) -> Unit,
    isInputEditable: Boolean,
    onClickSelect: () -> Unit,
    onQuickAssetSelect: (ConvertAssetItem) -> Unit,
    quickAssetKeys: List<String>,
    allAssets: List<ConvertAssetItem>
) {
    val colors = LocalAppColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.cardElevated)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top Header: Label & Live Price Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )

            val priceText = if (selectedAsset.key == "toman") {
                "پایه: ۱ تومان"
            } else {
                "نرخ: ${PersianFormatters.formatCurrency(selectedAsset.priceInToman)} تومان"
            }
            val priceBadgeColor = if (!colors.isDark) Color(0xFF047857) else EmeraldGlow
            Text(
                text = priceText,
                color = priceBadgeColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Main interactive row: Asset Button (Right in RTL) + Amount Field (Left in RTL)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Asset Selector Button (Right side in RTL)
            val dropdownTint = if (!colors.isDark) Color(0xFF0284C7) else CyanAccent

            Box(
                modifier = Modifier
                    .weight(1.1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.inputBackground)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                    .clickable { onClickSelect() }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = getAssetEmoji(selectedAsset.iconType, selectedAsset.key),
                            fontSize = 15.sp
                        )
                        Text(
                            text = selectedAsset.title,
                            color = colors.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }

                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "انتخاب",
                        tint = dropdownTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Amount Input / Output Box (Left side in RTL)
            val amountBoxBg = if (isInputEditable) colors.inputBackground else colors.cardElevated
            val unitColor = if (!colors.isDark) Color(0xFFB45309) else GoldLight

            Box(
                modifier = Modifier
                    .weight(0.9f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(amountBoxBg)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (isInputEditable) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            BasicTextField(
                                value = amount,
                                onValueChange = onAmountChange,
                                visualTransformation = com.example.ui.components.ThousandsSeparatorVisualTransformation(),
                                textStyle = TextStyle(
                                    color = colors.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Start,
                                    textDirection = TextDirection.Ltr
                                ),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                cursorBrush = SolidColor(if (!colors.isDark) Color(0xFF0284C7) else EmeraldGlow),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = amount,
                                color = if (!colors.isDark) Color(0xFF047857) else EmeraldGlow,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = selectedAsset.unit,
                        color = unitColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Quick mini tags (Presets)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            quickAssetKeys.forEach { key ->
                val asset = allAssets.find { it.key == key }
                if (asset != null) {
                    val isSel = selectedAsset.key == key
                    val presetBg = if (isSel) {
                        if (!colors.isDark) Color(0xFFE0F2FE) else CyanAccent.copy(alpha = 0.2f)
                    } else colors.cardElevated
                    val presetBorder = if (isSel) {
                        if (!colors.isDark) Color(0xFF0284C7) else CyanAccent
                    } else colors.cardBorder
                    val presetText = if (isSel) {
                        if (!colors.isDark) Color(0xFF0369A1) else CyanAccent
                    } else colors.textSecondary

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(presetBg)
                            .border(1.dp, presetBorder, RoundedCornerShape(8.dp))
                            .clickable { onQuickAssetSelect(asset) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = asset.title,
                            color = presetText,
                            fontSize = 10.5.sp,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversionSummaryCard(
    sourceAsset: ConvertAssetItem,
    targetAsset: ConvertAssetItem,
    inputAmount: Double,
    targetEquivalentAmount: Double,
    totalTomanValue: Double,
    unitExchangeRate: Double,
    reverseExchangeRate: Double,
    isInsufficientForCoin: Boolean = false
) {
    val colors = LocalAppColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.cardElevated)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isInsufficientForCoin) {
            // Warning Box for insufficient amount to buy at least 1 whole coin
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFFF5252).copy(alpha = 0.12f))
                    .border(1.2.dp, Color(0xFFFF5252).copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = "هشدار",
                        tint = Color(0xFFD32F2F),
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "عدم امکان تبدیل به کسر سکه",
                            color = Color(0xFFD32F2F),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "سکه دارایی قطعه‌ای است و کمتر از ۱ قطعه وجود ندارد. مقدار ورودی برای خرید ۱ عدد ${targetAsset.title} کافی نیست.",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }

        // Result Primary Box
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "معادل دریافتی به ${targetAsset.title}:",
                color = colors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            val formattedTarget = if (isInsufficientForCoin) {
                "۰ ${targetAsset.unit} (غیرقابل تبدیل)"
            } else {
                "${formatAssetAmount(targetEquivalentAmount, targetAsset.key)} ${targetAsset.unit}"
            }
            val targetColor = if (isInsufficientForCoin) {
                Color(0xFFD32F2F)
            } else {
                if (!colors.isDark) Color(0xFF047857) else EmeraldGlow
            }
            Text(
                text = formattedTarget,
                color = targetColor,
                fontSize = 19.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center
            )
        }

        // Toman Equivalent (If neither source nor target is Toman)
        val tomanValueColor = if (!colors.isDark) Color(0xFFB45309) else GoldLight
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.inputBackground)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ارزش کل به تومان:",
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${PersianFormatters.formatCurrency(totalTomanValue)} تومان",
                    color = tomanValueColor,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }

        // Exchange Rate Details (Compact)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.inputBackground)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "نرخ برابری مستقیم:",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "۱ ${sourceAsset.title} = ${formatAssetAmount(unitExchangeRate, targetAsset.key)} ${targetAsset.unit}",
                    color = colors.textPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "نرخ برابری معکوس:",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "۱ ${targetAsset.title} = ${formatAssetAmount(reverseExchangeRate, sourceAsset.key)} ${sourceAsset.unit}",
                    color = colors.textPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Picker Modal for selecting any asset from categories
 */
@Composable
private fun AssetPickerModal(
    title: String,
    allAssets: List<ConvertAssetItem>,
    selectedKey: String,
    onAssetSelected: (ConvertAssetItem) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("همه") }

    val categories = listOf("همه", "طلا و سکه", "ارزهای بین‌المللی", "کالاها", "کریپتو")

    val filteredAssets = remember(searchQuery, selectedCategory, allAssets) {
        allAssets.filter { asset ->
            val matchCategory = selectedCategory == "همه" || asset.categoryName == selectedCategory || (selectedCategory == "ارزهای بین‌المللی" && asset.key == "toman")
            val matchSearch = searchQuery.isBlank() || asset.title.contains(searchQuery.trim(), ignoreCase = true) || asset.key.contains(searchQuery.trim(), ignoreCase = true)
            matchCategory && matchSearch
        }
    }

    val colors = LocalAppColors.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler { onDismiss() }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.75f))
                    .statusBarsPadding()
                    .padding(top = 40.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.85f),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = colors.sheetBackground,
                    tonalElevation = 10.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Title Bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = title,
                                color = colors.textPrimary,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = onDismiss,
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

                        // Search Field
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.inputBackground)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(16.dp))
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    textStyle = TextStyle(
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Start,
                                        textDirection = TextDirection.Rtl
                                    ),
                                    cursorBrush = SolidColor(if (!colors.isDark) Color(0xFF0284C7) else CyanAccent),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(18.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = "پاک کردن", tint = colors.textMuted, modifier = Modifier.size(13.dp))
                                    }
                                }
                            }
                        }

                        // Categories Horizontal Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            categories.forEach { cat ->
                                val isSel = selectedCategory == cat
                                val catBg = if (isSel) {
                                    if (!colors.isDark) Color(0xFFE0F2FE) else CyanAccent.copy(alpha = 0.2f)
                                } else colors.cardElevated
                                val catBorder = if (isSel) {
                                    if (!colors.isDark) Color(0xFF0284C7) else CyanAccent
                                } else colors.cardBorder
                                val catText = if (isSel) {
                                    if (!colors.isDark) Color(0xFF0369A1) else CyanAccent
                                } else colors.textSecondary

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(catBg)
                                        .border(1.dp, catBorder, RoundedCornerShape(8.dp))
                                        .clickable { selectedCategory = cat }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = cat,
                                        color = catText,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }

                        // Asset List
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredAssets, key = { it.key }) { asset ->
                                val isSelected = asset.key == selectedKey
                                val itemBg = if (isSelected) {
                                    if (!colors.isDark) Color(0xFFE0F2FE) else CyanAccent.copy(alpha = 0.15f)
                                } else colors.cardElevated
                                val itemBorder = if (isSelected) {
                                    if (!colors.isDark) Color(0xFF0284C7) else CyanAccent
                                } else colors.cardBorder
                                val checkTint = if (!colors.isDark) Color(0xFF0284C7) else CyanAccent
                                val itemPriceColor = if (!colors.isDark) Color(0xFF047857) else EmeraldGlow

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(itemBg)
                                        .border(
                                            1.dp,
                                            itemBorder,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { onAssetSelected(asset) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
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
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(GoldPrimary.copy(alpha = 0.15f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(getAssetEmoji(asset.iconType, asset.key), fontSize = 15.sp)
                                            }

                                            Column {
                                                Text(
                                                    text = asset.title,
                                                    color = colors.textPrimary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${PersianFormatters.formatCurrency(asset.priceInToman)} تومان",
                                                    color = itemPriceColor,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "انتخاب شده",
                                                tint = checkTint,
                                                modifier = Modifier.size(18.dp)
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

/**
 * Format asset amount cleanly without unnecessary decimal trailing zeros
 */
private fun formatAssetAmount(amount: Double, assetKey: String): String {
    if (amount == 0.0) return "۰"
    return if (assetKey == "toman" || assetKey == "bourse") {
        PersianFormatters.formatCurrency(amount)
    } else if (amount >= 100) {
        val formatted = String.format(Locale.US, "%.2f", amount).trimEnd('0').trimEnd('.')
        PersianFormatters.toPersianDigits(formatted)
    } else if (amount >= 1) {
        val formatted = String.format(Locale.US, "%.4f", amount).trimEnd('0').trimEnd('.')
        PersianFormatters.toPersianDigits(formatted)
    } else {
        val formatted = String.format(Locale.US, "%.6f", amount).trimEnd('0').trimEnd('.')
        PersianFormatters.toPersianDigits(formatted)
    }
}

private fun getAssetEmoji(iconType: MarketIconType, key: String): String {
    return when {
        key == "toman" -> "🇮🇷"
        key == "dollar" -> "💵"
        key == "eur" -> "💶"
        key == "aed" -> "🇦🇪"
        key == "try" -> "🇹🇷"
        key == "bitcoin" -> "₿"
        key == "ethereum" -> "Ξ"
        key == "tether" -> "₮"
        key == "oil" -> "🛢️"
        key == "bourse" -> "📈"
        key.contains("silver") -> "🥈"
        iconType == MarketIconType.FULL_COIN -> "🪙"
        iconType == MarketIconType.HALF_COIN -> "🪙"
        iconType == MarketIconType.QUARTER_COIN -> "🪙"
        else -> "🥇"
    }
}
