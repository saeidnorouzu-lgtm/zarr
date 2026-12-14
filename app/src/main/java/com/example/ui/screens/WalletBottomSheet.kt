package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.CalculationEntity
import com.example.data.model.MarketItem
import com.example.data.util.MoneyMath
import com.example.data.util.StoreDetectionManager
import com.example.ui.components.PdfExportHelper
import com.example.ui.components.PersianFormatters
import com.example.ui.components.WalletCloudBackupDialog
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.frostedGlassCard

/**
 * دسته‌بندی‌های سایر دارایی‌ها در کیف پول (بدون طلا و شمش)
 */
enum class ManualAssetCategory(val title: String, val icon: ImageVector) {
    COIN("مسکوکات بانکی", Icons.Default.MonetizationOn),
    CURRENCY("ارز و تتر", Icons.Default.AttachMoney),
    COMMODITY("نقره و سایر", Icons.Default.Category)
}

/**
 * الگوها و پیش‌فرض‌های انواع سایر دارایی‌ها
 */
data class ManualAssetPreset(
    val id: String,
    val title: String,
    val category: ManualAssetCategory,
    val defaultUnit: String,
    val defaultCarat: Int = 0,
    val marketSymbolKey: String = "",
    val goldTypeKey: String = "",
    val coinType: com.example.data.model.CoinType? = null
)

object ManualAssetPresets {
    val ALL = listOf(
        // مسکوکات بانکی
        ManualAssetPreset("coin_emami", "سکه تمام بهار آزادی (امامی)", ManualAssetCategory.COIN, "عدد", marketSymbolKey = "coin", goldTypeKey = "COIN_EMAMI", coinType = com.example.data.model.CoinType.EMAMI),
        ManualAssetPreset("coin_bahar", "سکه تمام بهار آزادی (طرح قدیم)", ManualAssetCategory.COIN, "عدد", marketSymbolKey = "bahar", goldTypeKey = "COIN_BAHAR", coinType = com.example.data.model.CoinType.BAHAR_AZADI),
        ManualAssetPreset("coin_nim", "نیم سکه بهار آزادی", ManualAssetCategory.COIN, "عدد", marketSymbolKey = "nim", goldTypeKey = "COIN_NIM", coinType = com.example.data.model.CoinType.HALF_COIN),
        ManualAssetPreset("coin_rob", "ربع سکه بهار آزادی", ManualAssetCategory.COIN, "عدد", marketSymbolKey = "rob", goldTypeKey = "COIN_ROB", coinType = com.example.data.model.CoinType.QUARTER_COIN),
        ManualAssetPreset("coin_gerami", "سکه یک گرمی بانکی", ManualAssetCategory.COIN, "عدد", marketSymbolKey = "geram", goldTypeKey = "COIN_GERAM", coinType = com.example.data.model.CoinType.GRAM_COIN),
        ManualAssetPreset("coin_parsian", "سکه پارسیان", ManualAssetCategory.COIN, "گرم", defaultCarat = 750, marketSymbolKey = "gold18", goldTypeKey = "COIN_PARSIAN", coinType = com.example.data.model.CoinType.PARSIAN),

        // ارز و تتر
        ManualAssetPreset("curr_usd", "دلار آمریکا (USD)", ManualAssetCategory.CURRENCY, "دلار", marketSymbolKey = "dollar", goldTypeKey = "CURRENCY_USD"),
        ManualAssetPreset("curr_usdt", "تتر دیجیتال (USDT)", ManualAssetCategory.CURRENCY, "تتر", marketSymbolKey = "tether", goldTypeKey = "CURRENCY_USDT"),
        ManualAssetPreset("curr_eur", "یورو اروپا (EUR)", ManualAssetCategory.CURRENCY, "یورو", marketSymbolKey = "eur", goldTypeKey = "CURRENCY_EUR"),
        ManualAssetPreset("curr_aed", "درهم امارات (AED)", ManualAssetCategory.CURRENCY, "درهم", marketSymbolKey = "aed", goldTypeKey = "CURRENCY_AED"),
        ManualAssetPreset("curr_try", "لیر ترکیه (TRY)", ManualAssetCategory.CURRENCY, "لیر", marketSymbolKey = "try", goldTypeKey = "CURRENCY_TRY"),

        // نقره و سایر دارایی‌ها
        ManualAssetPreset("silver_999", "نقره ۹۹۹ (ساچمه نقره)", ManualAssetCategory.COMMODITY, "گرم", marketSymbolKey = "silver999", goldTypeKey = "SILVER"),
        ManualAssetPreset("custom_asset", "سایر دارایی‌ها (متفرقه)", ManualAssetCategory.COMMODITY, "واحد", marketSymbolKey = "", goldTypeKey = "CUSTOM")
    )
}

/**
 * محاسبه دقیق مبلغ «الان بفروشید به نرخ روز» برای هر فاکتور یا قلم کالا بر اساس نوع و مظنه زنده بازار
 */
fun calculateItemLiveSellValue(
    item: CalculationEntity,
    marketItems: List<MarketItem>,
    live18kPrice: Long
): Long {
    val live18kToman = live18kPrice.coerceAtLeast(0L)
    val type = item.goldType.trim()
    val typeKey = item.goldTypeKey.trim().uppercase()
    val isCoin = type.contains("سکه")
    val isParsian = type.contains("پارسیان")

    fun qtyTimesMarketPrice(marketPrice: Double): Long {
        return MoneyMath.toToman(MoneyMath.bd(item.weight).multiply(MoneyMath.bd(marketPrice)))
    }

    // ۱. ارزها و رمزارزها (دلار، تتر، یورو، درهم، لیر)
    if (typeKey == "CURRENCY_USD" || type.contains("دلار")) {
        val usdPrice = marketItems.find { it.id == "dollar" || it.id == "usd" || it.symbolKey == "dollar" || it.symbolKey == "usd" || it.title.contains("دلار") }?.price ?: 89500.0
        return qtyTimesMarketPrice(usdPrice)
    }
    if (typeKey == "CURRENCY_USDT" || type.contains("تتر") || type.contains("USDT")) {
        val usdtPrice = marketItems.find { it.id == "tether" || it.id == "usdt" || it.symbolKey == "tether" || it.title.contains("تتر") }?.price ?: 89800.0
        return qtyTimesMarketPrice(usdtPrice)
    }
    if (typeKey == "CURRENCY_EUR" || type.contains("یورو")) {
        val eurPrice = marketItems.find { it.id == "eur" || it.symbolKey == "eur" || it.title.contains("یورو") }?.price ?: 96200.0
        return qtyTimesMarketPrice(eurPrice)
    }
    if (typeKey == "CURRENCY_AED" || type.contains("درهم")) {
        val aedPrice = marketItems.find { it.id == "aed" || it.symbolKey == "aed" || it.title.contains("درهم") }?.price ?: 24400.0
        return qtyTimesMarketPrice(aedPrice)
    }
    if (typeKey == "CURRENCY_TRY" || type.contains("لیر")) {
        val tryPrice = marketItems.find { it.id == "try" || it.symbolKey == "try" || it.title.contains("لیر") }?.price ?: 2480.0
        return qtyTimesMarketPrice(tryPrice)
    }

    // ۲. نقره
    if (typeKey == "SILVER" || type.contains("نقره")) {
        val silverPrice = marketItems.find { it.id == "silver999" || it.id == "silver" || it.symbolKey == "silver999" || it.title.contains("نقره") }?.price ?: 96500.0
        return qtyTimesMarketPrice(silverPrice)
    }

    // ۳. طلای ۲۴ عیار / شمش
    if (typeKey == "GOLD_24K" || type.contains("۲۴ عیار") || type.contains("24") || item.carat >= 995) {
        val gold24Market = marketItems.find { it.id == "gold24" || it.symbolKey == "gold24" || it.title.contains("۲۴") }?.price
        return if (gold24Market != null && gold24Market > 0.0) {
            qtyTimesMarketPrice(gold24Market)
        } else {
            MoneyMath.rawGoldValueToman(live18kToman, item.weight, 999)
        }
    }

    // ۴. دارایی سفارشی
    if (typeKey == "CUSTOM" || typeKey == "MANUAL_CUSTOM") {
        if (item.wageFixed > 0L) {
            return MoneyMath.toToman(MoneyMath.bd(item.weight).multiply(MoneyMath.bd(item.wageFixed)))
        }
        return item.finalSellPrice
    }

    // ۵ و ۶. سکه‌های بانکی و پارسیان (تشخیص قطعی از طریق شناسه coinTypeKey / goldTypeKey و مرجع واحد CoinType)
    val resolvedCoinType = if (isCoin || isParsian || typeKey.startsWith("COIN") || item.coinTypeKey.isNotBlank()) {
        com.example.data.model.CoinType.resolve(
            coinTypeKey = item.coinTypeKey,
            goldTypeKey = typeKey,
            title = type,
            carat = item.carat
        )
    } else null

    if (resolvedCoinType != null) {
        if (resolvedCoinType == com.example.data.model.CoinType.PARSIAN) {
            val effectiveCarat = if (item.carat > 0) item.carat else MoneyMath.CARAT_STANDARD
            val rawValue = MoneyMath.rawGoldValueToman(live18kToman, item.weight, effectiveCarat)
            val profitPercent = item.profitPercent
            return if (profitPercent > 0.0) {
                MoneyMath.subtractPercent(rawValue, profitPercent)
            } else {
                rawValue
            }
        }
        val coinMarketPrice = com.example.data.model.CoinType.findMarketItem(resolvedCoinType, marketItems)
            ?.price
            ?.takeIf { it > 0.0 }
        val coinPriceToman = if (coinMarketPrice != null) {
            MoneyMath.tomanFromDoubleOrZero(coinMarketPrice)
        } else {
            item.goldPricePerGram
        }
        val rawValue = MoneyMath.toToman(MoneyMath.bd(coinPriceToman).multiply(MoneyMath.bd(item.weight)))
        val profitPercent = item.profitPercent
        return if (profitPercent > 0.0) {
            MoneyMath.subtractPercent(rawValue, profitPercent)
        } else {
            rawValue
        }
    }

    // ۷. طلای آبشده (مظنه روز منهای سود فروشنده)
    if (type.contains("آبشده")) {
        val effectiveCarat = if (item.carat > 0) item.carat else MoneyMath.CARAT_STANDARD
        val rawValue = MoneyMath.rawGoldValueToman(live18kToman, item.weight, effectiveCarat)
        val profitPercent = item.profitPercent
        return if (profitPercent > 0.0) {
            MoneyMath.subtractPercent(rawValue, profitPercent)
        } else {
            rawValue
        }
    }

    // ۸. طلای ۱۸ عیار و سایر زیورآلات طلا (مظنه روز با کسر ۱.۳۳٪ عرف بازار)
    val effectiveCarat = if (item.carat > 0) item.carat else MoneyMath.CARAT_STANDARD
    val rawValue = MoneyMath.rawGoldValueToman(live18kToman, item.weight, effectiveCarat)
    return MoneyMath.applyMarketBuyDeduction(rawValue)
}

private data class WalletPortfolioSummary(
    val goldGrams: Double = 0.0,
    val coinsCount: Double = 0.0,
    val currencyTotal: Double = 0.0,
    val silverGrams: Double = 0.0,
    val totalSellValue: Long = 0L,
    val totalPurchaseCost: Long = 0L
)

private fun computeWalletPortfolioSummary(
    historyList: List<CalculationEntity>,
    marketItems: List<MarketItem>,
    currentLive18kPrice: Long
): WalletPortfolioSummary {
    if (historyList.isEmpty()) return WalletPortfolioSummary()
    val goldWeights = ArrayList<Double>(historyList.size)
    val coinWeights = ArrayList<Double>()
    val currencyWeights = ArrayList<Double>()
    val silverWeights = ArrayList<Double>()
    var totalSellValue = 0L
    var totalPurchaseCost = 0L

    for (item in historyList) {
        val key = item.goldTypeKey.uppercase()
        val coinKey = item.coinTypeKey.uppercase()
        val type = item.goldType
        val isParsianAsset = key == "COIN_PARSIAN" || coinKey == "PARSIAN" || type.contains("پارسیان")
        val isGoldAsset = key.contains("GOLD") || key == "" || key == "GOLD_18K" || key == "GOLD_24K" ||
            key == "GOLD_MELTED" || key == "GOLD_NO_WAGE" || key == "GOLD_INGOT" || key == "GOLD_CUSTOM"

        if ((isParsianAsset || (isGoldAsset && !type.contains("سکه"))) &&
            !type.contains("دلار") && !type.contains("یورو") && !type.contains("تتر") && !type.contains("درهم") && !type.contains("لیر") && !type.contains("نقره")
        ) {
            goldWeights.add(item.weight)
        }
        if ((key.contains("COIN") || type.contains("سکه")) && !isParsianAsset) {
            coinWeights.add(item.weight)
        }
        if (key.contains("CURRENCY") || type.contains("دلار") || type.contains("یورو") || type.contains("تتر") || type.contains("درهم") || type.contains("لیر")) {
            currencyWeights.add(item.weight)
        }
        if (key == "SILVER" || type.contains("نقره")) {
            silverWeights.add(item.weight)
        }
        totalSellValue += calculateItemLiveSellValue(item, marketItems, currentLive18kPrice)
        totalPurchaseCost += item.finalSellPrice
    }

    return WalletPortfolioSummary(
        goldGrams = MoneyMath.sumWeights(goldWeights),
        coinsCount = MoneyMath.sumWeights(coinWeights),
        currencyTotal = MoneyMath.sumWeights(currencyWeights),
        silverGrams = MoneyMath.sumWeights(silverWeights),
        totalSellValue = totalSellValue,
        totalPurchaseCost = totalPurchaseCost
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletBottomSheet(
    historyList: List<CalculationEntity>,
    marketItems: List<MarketItem>,
    currentLive18kPrice: Long,
    viewModel: GoldCalculatorViewModel? = null,
    onAddManualAsset: (CalculationEntity) -> Unit = {},
    onDeleteItem: (CalculationEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    var itemToDelete by remember { mutableStateOf<CalculationEntity?>(null) }
    var isAddManualAssetOpen by remember { mutableStateOf(false) }
    var isCloudBackupOpen by remember { mutableStateOf(false) }
    val walletExportController = com.example.data.util.rememberDocumentExportController()

    // تفکیک دقیق انواع دارایی‌ها برای نمایش در خلاصه سبد (برای لیست‌های بزرگ روی Dispatchers.Default)
    val hasItems = historyList.isNotEmpty()
    var portfolioSummary by remember {
        mutableStateOf(
            if (historyList.size <= 50) {
                computeWalletPortfolioSummary(historyList, marketItems, currentLive18kPrice)
            } else {
                WalletPortfolioSummary()
            }
        )
    }
    LaunchedEffect(historyList, marketItems, currentLive18kPrice) {
        portfolioSummary = if (historyList.size <= 50) {
            computeWalletPortfolioSummary(historyList, marketItems, currentLive18kPrice)
        } else {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                computeWalletPortfolioSummary(historyList, marketItems, currentLive18kPrice)
            }
        }
    }

    val goldGrams = portfolioSummary.goldGrams
    val coinsCount = portfolioSummary.coinsCount
    val currencyTotal = portfolioSummary.currencyTotal
    val silverGrams = portfolioSummary.silverGrams
    val totalSellValue = if (hasItems) portfolioSummary.totalSellValue else 0L
    val totalPurchaseCost = if (hasItems) portfolioSummary.totalPurchaseCost else 0L

    // سود یا زیان کل (ارزش روز الان بفروشید منهای اصل مبلغ خرید)
    val totalProfitOrLoss: Long = if (hasItems) {
        totalSellValue - totalPurchaseCost
    } else {
        0L
    }

    val isProfitPositive = totalProfitOrLoss >= 0L
    val totalReturnPercent = MoneyMath.ratioPercent(totalProfitOrLoss, totalPurchaseCost)

    // نشان‌های تفکیک تمیز انواع دارایی‌ها برای نمایش در خلاصه سبد
    data class PortfolioBreakdownBadge(
        val text: String,
        val icon: ImageVector,
        val tint: Color
    )

    val breakdownBadges = remember(goldGrams, coinsCount, currencyTotal, silverGrams, colors.isDark) {
        buildList {
            if (goldGrams > 0) {
                add(
                    PortfolioBreakdownBadge(
                        text = "${PersianFormatters.formatCurrency(goldGrams)} گرم طلا",
                        icon = Icons.Default.Diamond,
                        tint = if (colors.isDark) GoldLight else Color(0xFFD97706)
                    )
                )
            }
            if (coinsCount > 0) {
                add(
                    PortfolioBreakdownBadge(
                        text = "${PersianFormatters.formatCurrency(coinsCount)} عدد سکه",
                        icon = Icons.Default.MonetizationOn,
                        tint = if (colors.isDark) EmeraldGlow else EmeraldPrimary
                    )
                )
            }
            if (currencyTotal > 0) {
                add(
                    PortfolioBreakdownBadge(
                        text = "${PersianFormatters.formatCurrency(currencyTotal)} واحد ارز و تتر",
                        icon = Icons.Default.AttachMoney,
                        tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7)
                    )
                )
            }
            if (silverGrams > 0) {
                add(
                    PortfolioBreakdownBadge(
                        text = "${PersianFormatters.formatCurrency(silverGrams)} گرم نقره",
                        icon = Icons.Default.Category,
                        tint = if (colors.isDark) Color(0xFFCBD5E1) else Color(0xFF475569)
                    )
                )
            }
        }
    }

    // Dismiss on Back press
    BackHandler {
        if (isAddManualAssetOpen) {
            isAddManualAssetOpen = false
        } else if (itemToDelete != null) {
            itemToDelete = null
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = {
            if (itemToDelete != null) {
                itemToDelete = null
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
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
                        .fillMaxHeight(0.97f),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = colors.sheetBackground,
                    tonalElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp)
                    ) {
                        // Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "بستن",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                // دکمه کوچک و شیک پشتیبان‌گیری ابری در بالای صفحه (با شرط ۲ روز برای نصب‌های خارج از بازار و مایکت)
                                val showCloudBackup = remember { StoreDetectionManager.shouldShowCloudBackup(context) }
                                if (viewModel != null && showCloudBackup) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (colors.isDark) {
                                                    EmeraldPrimary.copy(alpha = 0.20f)
                                                } else {
                                                    Color(0xFFE0F2FE)
                                                }
                                            )
                                            .border(
                                                1.dp,
                                                if (colors.isDark) EmeraldGlow.copy(alpha = 0.45f) else Color(0xFF0284C7).copy(alpha = 0.45f),
                                                RoundedCornerShape(10.dp)
                                            )
                                            .clickable { isCloudBackupOpen = true }
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CloudSync,
                                            contentDescription = "پشتیبان‌گیری ابری",
                                            tint = if (colors.isDark) EmeraldGlow else Color(0xFF0284C7),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "پشتیبان‌گیری ابری",
                                            color = if (colors.isDark) EmeraldGlow else Color(0xFF0284C7),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "کیف پول و دارایی‌های من",
                                    color = colors.textPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = Icons.Default.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Main Portfolio Summary Card (بر مبنای الان بفروشید)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (colors.isDark) {
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color(0xFF132A22),
                                                Color(0xFF0F1B17)
                                            )
                                        )
                                    } else {
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color(0xFFECFDF5),
                                                Color(0xFFD1FAE5)
                                            )
                                        )
                                    }
                                )
                                .border(
                                    1.dp,
                                    if (colors.isDark) EmeraldGlow.copy(alpha = 0.4f) else EmeraldPrimary.copy(alpha = 0.5f),
                                    RoundedCornerShape(20.dp)
                                )
                                .padding(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "ارزش روز کل دارایی‌ها (دریافتی بابت فروش)",
                                    color = colors.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                )

                                Spacer(modifier = Modifier.height(4.dp))

                                Text(
                                    text = if (hasItems) {
                                        "${PersianFormatters.formatCurrency(totalSellValue)} تومان"
                                    } else {
                                        "۰ تومان"
                                    },
                                    color = if (colors.isDark) GoldLight else Color(0xFFB45309),
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                // نشان‌های تفکیک مرتب دارایی‌ها
                                if (hasItems && breakdownBadges.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                        contentPadding = PaddingValues(horizontal = 4.dp)
                                    ) {
                                        items(breakdownBadges) { badge ->
                                            Row(
                                                modifier = Modifier
                                                    .padding(horizontal = 3.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(badge.tint.copy(alpha = if (colors.isDark) 0.14f else 0.10f))
                                                    .border(0.8.dp, badge.tint.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                                    .padding(horizontal = 8.dp, vertical = 3.5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = badge.icon,
                                                    contentDescription = null,
                                                    tint = badge.tint,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = badge.text,
                                                    color = colors.textPrimary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                // 2 Metric Sub-Cards: مجموع خرید فاکتور & سود/زیان بر اساس الان بفروشید
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Right in RTL: مجموع بهای تمام‌شده خرید
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(colors.cardElevated)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                            .padding(vertical = 9.dp, horizontal = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "بهای تمام‌شده خرید",
                                                    color = colors.textSecondary,
                                                    fontSize = 10.5.sp
                                                )
                                                Icon(
                                                    imageVector = Icons.Default.MonetizationOn,
                                                    contentDescription = null,
                                                    tint = GoldPrimary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = if (hasItems) {
                                                    "${PersianFormatters.formatCurrency(totalPurchaseCost)} ت"
                                                } else {
                                                    "۰ تومان"
                                                },
                                                color = colors.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    // Left in RTL: سود / زیان کل دارایی بر مبنای الان بفروشید
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(colors.cardElevated)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                            .padding(vertical = 9.dp, horizontal = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = if (isProfitPositive) "سود کل دارایی" else "زیان کل دارایی",
                                                    color = colors.textSecondary,
                                                    fontSize = 10.5.sp
                                                )
                                                Icon(
                                                    imageVector = if (isProfitPositive) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                                                    contentDescription = null,
                                                    tint = if (isProfitPositive) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else Color(0xFFEF4444),
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = if (hasItems) {
                                                    "${if (isProfitPositive) "+" else ""}${PersianFormatters.formatCurrency(totalProfitOrLoss)} ت (${PersianFormatters.formatPercent(totalReturnPercent)})"
                                                } else {
                                                    "۰ تومان"
                                                },
                                                color = if (!hasItems) colors.textSecondary.copy(alpha = 0.6f) else if (isProfitPositive) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else Color(0xFFEF4444),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Action Bar: دکمه ثبت سایر دارایی‌ها + پشتیبان‌گیری ابری + دکمه ارسال PDF
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // دکمه ثبت سایر دارایی‌ها
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (colors.isDark) {
                                            Brush.horizontalGradient(listOf(EmeraldPrimary, Color(0xFF047857)))
                                        } else {
                                            Brush.horizontalGradient(listOf(EmeraldPrimary, EmeraldGlow))
                                        }
                                    )
                                    .clickable { isAddManualAssetOpen = true }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "ثبت سایر دارایی‌ها",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "ثبت سایر دارایی‌ها",
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (hasItems) {
                                // دکمه ارسال همه فاکتورها به صورت PDF
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (colors.isDark) EmeraldPrimary.copy(alpha = 0.18f) else Color(0xFFE0F2FE))
                                        .border(1.dp, if (colors.isDark) EmeraldGlow.copy(alpha = 0.45f) else Color(0xFF0284C7).copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                        .clickable(enabled = !walletExportController.isExporting) {
                                            val capturedHistory = historyList.toList()
                                            val capturedMarket = marketItems.toList()
                                            val capturedLive18k = currentLive18kPrice
                                            walletExportController.launchFileExport(
                                                key = "wallet_all_invoices_pdf",
                                                label = "در حال تولید گزارش PDF کیف پول...",
                                                producer = { isCancelled ->
                                                    PdfExportHelper.buildAllInvoicesPdfFileAsync(
                                                        context = context,
                                                        historyList = capturedHistory,
                                                        marketItems = capturedMarket,
                                                        live18kPrice = capturedLive18k,
                                                        isCancelled = isCancelled
                                                    )
                                                },
                                                onReady = { pdfFile ->
                                                    PdfExportHelper.sharePdfFile(context, pdfFile, "گزارش جامع فاکتورهای طلا")
                                                },
                                                onError = {
                                                    com.example.data.util.showExportToast(context, "خطا در ایجاد گزارش PDF", longDuration = true)
                                                }
                                            )
                                        }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PictureAsPdf,
                                        contentDescription = "ارسال PDF",
                                        tint = if (colors.isDark) EmeraldGlow else Color(0xFF0284C7),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "خروجی PDF",
                                        color = if (colors.isDark) EmeraldGlow else Color(0xFF0284C7),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (walletExportController.isExporting) {
                            Spacer(modifier = Modifier.height(6.dp))
                            com.example.data.util.DocumentExportProgressBanner(controller = walletExportController)
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Header سطر لیست دارایی‌ها
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "(${PersianFormatters.formatCurrency(historyList.size.toDouble())} قلم ثبت شده)",
                                color = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "فهرست اقلام و دارایی‌های ثبت‌شده",
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (historyList.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colors.cardElevated)
                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    modifier = Modifier.verticalScroll(rememberScrollState()),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(GoldPrimary.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Savings,
                                            contentDescription = null,
                                            tint = GoldPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "هنوز دارایی در کیف پول ثبت نشده است",
                                        color = colors.textPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "می‌توانید انواع مسکوکات، ارز، طلا و نقره را با دکمه بالا ثبت کنید یا پس از محاسبه طلا در صفحه اصلی فاکتور آن را ذخیره نمایید.",
                                        color = colors.textSecondary,
                                        fontSize = 11.5.sp,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 18.sp
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(top = 4.dp, bottom = 64.dp)
                            ) {
                                items(historyList, key = { it.id }) { item ->
                                    WalletItemCard(
                                        item = item,
                                        marketItems = marketItems,
                                        currentLive18kPrice = currentLive18kPrice,
                                        onExportPdfClick = { liveSellVal ->
                                            walletExportController.launchFileExport(
                                                key = "wallet_single_pdf_${item.id}",
                                                label = "در حال تولید PDF فاکتور...",
                                                producer = { isCancelled ->
                                                    PdfExportHelper.buildSingleWalletInvoicePdfFileAsync(
                                                        context = context,
                                                        item = item,
                                                        liveSellValue = liveSellVal,
                                                        isCancelled = isCancelled
                                                    )
                                                },
                                                onReady = { pdfFile ->
                                                    PdfExportHelper.sharePdfFile(context, pdfFile, "فاکتور خرید طلا - ${item.goldType}")
                                                },
                                                onError = {
                                                    com.example.data.util.showExportToast(context, "خطا در ایجاد فایل PDF", longDuration = true)
                                                }
                                            )
                                        },
                                        onDeleteClick = { itemToDelete = item }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }
        }
    }

    // پنجره مودال ثبت سایر دارایی‌ها در کیف پول
    if (isAddManualAssetOpen) {
        ManualAssetDialog(
            marketItems = marketItems,
            currentLive18kPrice = currentLive18kPrice,
            onSaveAsset = { newEntity ->
                onAddManualAsset(newEntity)
                isAddManualAssetOpen = false
            },
            onDismiss = { isAddManualAssetOpen = false }
        )
    }

    // پنجره مودال پشتیبان‌گیری و بازیابی ابری در سرور زرافزار
    if (isCloudBackupOpen && viewModel != null) {
        WalletCloudBackupDialog(
            viewModel = viewModel,
            localAssets = historyList,
            onDismiss = { isCloudBackupOpen = false }
        )
    }

    // دیالوگ تایید حذف فاکتور
    itemToDelete?.let { item ->
        val isCoin = item.goldType.contains("سکه") && !item.goldType.contains("پارسیان")
        val unitStr = when {
            isCoin -> "عدد"
            item.goldType.contains("دلار") -> "دلار"
            item.goldType.contains("یورو") -> "یورو"
            item.goldType.contains("تتر") -> "تتر"
            item.goldType.contains("درهم") -> "درهم"
            item.goldType.contains("لیر") -> "لیر"
            item.goldTypeKey == "CUSTOM" -> "واحد"
            else -> "گرم"
        }
        val countOrWeightTitle = if (isCoin) "تعداد" else "مقدار/وزن"

        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = "حذف قلم از دارایی‌ها",
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Text(
                    text = "آیا از حذف قلم «${item.goldType}» با $countOrWeightTitle ${PersianFormatters.formatWeight(item.weight, true)} $unitStr از کیف پول خود اطمینان دارید؟",
                    color = colors.textSecondary,
                    fontSize = 13.5.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteItem(item)
                        itemToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFEF4444))
                ) {
                    Text(
                        text = "بله، حذف شود",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { itemToDelete = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.textSecondary)
                ) {
                    Text(
                        text = "خیر، انصراف",
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    )
                }
            },
            containerColor = colors.cardBackground,
            tonalElevation = 6.dp,
            shape = RoundedCornerShape(18.dp)
        )
    }
}

/**
 * دیالوگ ثبت سایر دارایی‌ها با نرخ زنده بازار و عدم امکان تغییر نام نماد
 */
@Composable
private fun ManualAssetDialog(
    marketItems: List<MarketItem>,
    currentLive18kPrice: Long,
    onSaveAsset: (CalculationEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var selectedCategory by remember { mutableStateOf(ManualAssetCategory.COIN) }
    var selectedPreset by remember { mutableStateOf(ManualAssetPresets.ALL[0]) }

    var quantityInput by remember { mutableStateOf("1") }
    val unitStr = selectedPreset.defaultUnit

    // محاسبه قیمت واحد از نرخ زنده بازار
    val liveMarketRate: Long = remember(selectedPreset, currentLive18kPrice, marketItems) {
        when {
            selectedPreset.category == ManualAssetCategory.COIN -> {
                val targetCoin = selectedPreset.coinType
                    ?: com.example.data.model.CoinType.resolve(
                        coinTypeKey = selectedPreset.id,
                        goldTypeKey = selectedPreset.goldTypeKey,
                        title = selectedPreset.title
                    )
                if (targetCoin != null) {
                    com.example.data.model.CoinType.resolveMarketPrice(
                        coinType = targetCoin,
                        marketItems = marketItems,
                        fallback18kPrice = currentLive18kPrice
                    )
                } else {
                    currentLive18kPrice
                }
            }
            selectedPreset.category == ManualAssetCategory.CURRENCY -> {
                val matched = when (selectedPreset.id) {
                    "curr_usd" -> marketItems.find { it.id == "dollar" || it.symbolKey == "dollar" || it.title.contains("دلار") }
                    "curr_usdt" -> marketItems.find { it.id == "tether" || it.symbolKey == "tether" || it.title.contains("تتر") }
                    "curr_eur" -> marketItems.find { it.id == "eur" || it.symbolKey == "eur" || it.title.contains("یورو") }
                    "curr_aed" -> marketItems.find { it.id == "aed" || it.symbolKey == "aed" || it.title.contains("درهم") }
                    "curr_try" -> marketItems.find { it.id == "try" || it.symbolKey == "try" || it.title.contains("لیر") }
                    else -> null
                }
                matched?.price?.let { MoneyMath.tomanFromDoubleOrZero(it) }?.takeIf { it > 0L } ?: 89_500L
            }
            selectedPreset.id == "silver_999" -> {
                marketItems.find { it.id == "silver999" || it.symbolKey == "silver999" }
                    ?.price
                    ?.let { MoneyMath.tomanFromDoubleOrZero(it) }
                    ?.takeIf { it > 0L } ?: 96_500L
            }
            else -> 0L
        }
    }

    var unitPurchasePriceInput by remember(selectedPreset) {
        mutableStateOf(if (liveMarketRate > 0L) PersianFormatters.formatCurrency(liveMarketRate) else "0")
    }
    var hasUserEditedPurchasePrice by remember(selectedPreset) { mutableStateOf(false) }
    LaunchedEffect(selectedPreset, liveMarketRate) {
        if (!hasUserEditedPurchasePrice && liveMarketRate > 0L) {
            unitPurchasePriceInput = PersianFormatters.formatCurrency(liveMarketRate)
        }
    }
    var noteInput by remember { mutableStateOf("") }

    // مقادیر عددی برای محاسبه
    val parsedQty = PersianFormatters.parseAmount(quantityInput).coerceAtLeast(0.0)
    val parsedUnitPurchasePrice = PersianFormatters.parseToman(unitPurchasePriceInput)

    // نرخ زنده جاری
    val currentLiveUnitPrice = if (liveMarketRate > 0L) liveMarketRate else parsedUnitPurchasePrice

    val totalPurchaseCost = MoneyMath.toToman(MoneyMath.bd(parsedQty).multiply(MoneyMath.bd(parsedUnitPurchasePrice)))
    val totalEstimatedLiveValue = MoneyMath.toToman(MoneyMath.bd(parsedQty).multiply(MoneyMath.bd(currentLiveUnitPrice)))
    val profitOrLoss = totalEstimatedLiveValue - totalPurchaseCost
    val isProfitPositive = profitOrLoss >= 0L
    val returnPercent = MoneyMath.ratioPercent(profitOrLoss, totalPurchaseCost)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.75f))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    }
                    .padding(horizontal = 14.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.90f)
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        },
                    shape = RoundedCornerShape(22.dp),
                    color = colors.cardBackground,
                    tonalElevation = 10.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp)
                    ) {
                        // Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "بستن", tint = colors.textSecondary)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "ثبت سایر دارایی‌ها در کیف پول",
                                    color = colors.textPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = Icons.Default.AddCard,
                                    contentDescription = null,
                                    tint = GoldLight,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Scrollable Content
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() }
                                ) {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                },
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // ۱. انتخاب دسته‌بندی دارایی
                            Text(
                                text = "۱. انتخاب دسته‌بندی دارایی:",
                                color = colors.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ManualAssetCategory.values().forEach { cat ->
                                    val isSelected = selectedCategory == cat
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (isSelected) {
                                                    if (colors.isDark) EmeraldPrimary else Color(0xFF047857)
                                                } else {
                                                    colors.cardElevated
                                                }
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) (if (colors.isDark) EmeraldGlow else Color(0xFF059669)) else colors.cardBorder,
                                                RoundedCornerShape(10.dp)
                                            )
                                            .clickable {
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                                selectedCategory = cat
                                                val firstPreset = ManualAssetPresets.ALL.firstOrNull { it.category == cat }
                                                    ?: ManualAssetPresets.ALL[0]
                                                selectedPreset = firstPreset
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(
                                                imageVector = cat.icon,
                                                contentDescription = null,
                                                tint = if (isSelected) Color.White else colors.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = cat.title,
                                                color = if (isSelected) Color.White else colors.textSecondary,
                                                fontSize = 10.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }

                            // ۲. انتخاب نماد دارایی (Preset Chips)
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val categoryPresets = ManualAssetPresets.ALL.filter { it.category == selectedCategory }
                                items(categoryPresets) { preset ->
                                    val isSelected = selectedPreset.id == preset.id
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (isSelected) {
                                                    if (colors.isDark) Color(0xFFB45309).copy(alpha = 0.4f) else Color(0xFFFEF3C7)
                                                } else {
                                                    colors.cardElevated
                                                }
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) GoldLight else colors.cardBorder,
                                                RoundedCornerShape(10.dp)
                                            )
                                            .clickable {
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                                selectedPreset = preset
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = preset.title,
                                            color = if (isSelected) (if (colors.isDark) GoldLight else Color(0xFFB45309)) else colors.textPrimary,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp)

                            // ۳. نماد انتخاب شده (غیرقابل تغییر)
                            Column {
                                Text("نماد انتخاب‌شده:", color = colors.textSecondary, fontSize = 11.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.cardElevated)
                                        .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = selectedPreset.title,
                                            color = colors.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "واحد: $unitStr",
                                                color = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }

                            // ۴. مقدار / تعداد
                            Column {
                                Text("تعداد / مقدار ($unitStr):", color = colors.textSecondary, fontSize = 11.sp)
                                Spacer(modifier = Modifier.height(3.dp))
                                StyledInputField(
                                    value = quantityInput,
                                    onValueChange = { quantityInput = it },
                                    colors = colors,
                                    keyboardType = KeyboardType.Decimal,
                                    trailingText = unitStr
                                )
                            }

                            // ۵. قیمت واحد هنگام خرید
                            Column {
                                Text("قیمت خرید هر $unitStr هنگام تهیه (تومان):", color = colors.textSecondary, fontSize = 11.sp)
                                Spacer(modifier = Modifier.height(3.dp))
                                StyledInputField(
                                    value = unitPurchasePriceInput,
                                    onValueChange = {
                                        hasUserEditedPurchasePrice = true
                                        val clean = PersianFormatters.normalizeToEnglishDigits(it)
                                        val num = clean.toDoubleOrNull()
                                        unitPurchasePriceInput = if (num != null) PersianFormatters.formatCurrency(num) else it
                                    },
                                    colors = colors,
                                    keyboardType = KeyboardType.Number,
                                    trailingText = "تومان"
                                )
                            }

                            // ۶. نرخ روز زنده بازار (نمایش خودکار)
                            if (liveMarketRate > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (colors.isDark) EmeraldPrimary.copy(alpha = 0.12f) else Color(0xFFECFDF5))
                                        .border(1.dp, if (colors.isDark) EmeraldGlow.copy(alpha = 0.35f) else Color(0xFF059669).copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "مظنه زنده بازار (هر $unitStr):",
                                            color = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "${PersianFormatters.formatCurrency(liveMarketRate)} تومان",
                                            color = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            // ۷. یادداشت اختیاری
                            Column {
                                Text("یادداشت / توضیحات اختیاری:", color = colors.textSecondary, fontSize = 11.sp)
                                Spacer(modifier = Modifier.height(3.dp))
                                StyledInputField(
                                    value = noteInput,
                                    onValueChange = { noteInput = it },
                                    colors = colors,
                                    placeholder = "مثال: خرید برای پس‌انداز، هدیه، صرافی"
                                )
                            }

                            // پیش‌نمایش کارت محاسبه زنده
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (colors.isDark) BgCardDark else colors.cardElevated)
                                    .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                                    .padding(12.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("بهای تمام‌شده خرید کل:", color = colors.textSecondary, fontSize = 11.sp)
                                        Text("${PersianFormatters.formatCurrency(totalPurchaseCost)} تومان", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("ارزش روز کل بر مبنای مظنه زنده:", color = colors.textSecondary, fontSize = 11.sp)
                                        Text("${PersianFormatters.formatCurrency(totalEstimatedLiveValue)} تومان", color = if (colors.isDark) GoldLight else Color(0xFFB45309), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    HorizontalDivider(color = colors.cardBorder, thickness = 0.6.dp)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(if (isProfitPositive) "سود برآورد شده:" else "زیان برآورد شده:", color = colors.textSecondary, fontSize = 11.sp)
                                        Text(
                                            text = "${if (isProfitPositive) "+" else ""}${PersianFormatters.formatCurrency(profitOrLoss)} ت (${PersianFormatters.formatPercent(returnPercent)})",
                                            color = if (isProfitPositive) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else Color(0xFFEF4444),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // دکمه‌های تایید و ثبت
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.weight(0.8f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("انصراف", color = colors.textSecondary, fontSize = 13.sp)
                            }

                            Button(
                                onClick = {
                                    if (parsedQty <= 0) return@Button
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    val entity = CalculationEntity(
                                        goldType = selectedPreset.title,
                                        goldPricePerGram = parsedUnitPurchasePrice,
                                        weight = parsedQty,
                                        carat = selectedPreset.defaultCarat,
                                        wagePercent = 0.0,
                                        profitPercent = 0.0,
                                        taxPercent = 0.0,
                                        finalSellPrice = totalPurchaseCost,
                                        finalBuyPrice = totalEstimatedLiveValue,
                                        profitAmount = if (profitOrLoss > 0L) profitOrLoss else 0L,
                                        wageAmount = 0L,
                                        rawGoldValue = totalPurchaseCost,
                                        taxAmount = 0L,
                                        timestamp = System.currentTimeMillis(),
                                        note = noteInput,
                                        wageFixed = 0L,
                                        goldTypeKey = selectedPreset.goldTypeKey,
                                        coinTypeKey = selectedPreset.coinType?.name ?: selectedPreset.id
                                    )
                                    onSaveAsset(entity)
                                },
                                modifier = Modifier.weight(1.2f),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (colors.isDark) EmeraldPrimary else Color(0xFF047857)
                                )
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ثبت در دارایی‌ها", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * فیلد ورودی با استایل یکنواخت و شیک
 */
@Composable
private fun StyledInputField(
    value: String,
    onValueChange: (String) -> Unit,
    colors: com.example.ui.theme.AppColors,
    placeholder: String = "",
    trailingText: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.cardElevated)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        color = colors.textSecondary.copy(alpha = 0.5f),
                        fontSize = 12.5.sp
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = TextStyle(
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Start
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    cursorBrush = SolidColor(if (colors.isDark) EmeraldGlow else EmeraldPrimary),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (trailingText != null) {
                Text(
                    text = trailingText,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun WalletItemCard(
    item: CalculationEntity,
    marketItems: List<MarketItem>,
    currentLive18kPrice: Long,
    onExportPdfClick: (Long) -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    var isExpanded by remember { mutableStateOf(false) }

    val type = item.goldType.trim()
    val isCoin = type.contains("سکه") && !type.contains("پارسیان")
    val isCurr = type.contains("دلار") || type.contains("یورو") || type.contains("تتر") || type.contains("درهم") || type.contains("لیر")
    val isSilver = type.contains("نقره")

    val unitStr = when {
        isCoin -> "عدد"
        type.contains("دلار") -> "دلار"
        type.contains("یورو") -> "یورو"
        type.contains("تتر") -> "تتر"
        type.contains("درهم") -> "درهم"
        type.contains("لیر") -> "لیر"
        item.goldTypeKey == "CUSTOM" -> "واحد"
        else -> "گرم"
    }

    // آیکون و رنگ برچسب قلم
    val (badgeIcon, badgeColor) = when {
        isCurr -> Pair(Icons.Default.AttachMoney, if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7))
        isCoin -> Pair(Icons.Default.MonetizationOn, if (colors.isDark) GoldLight else Color(0xFFB45309))
        isSilver -> Pair(Icons.Default.Diamond, if (colors.isDark) Color(0xFFE2E8F0) else Color(0xFF475569))
        type.contains("۲۴") || item.carat >= 995 -> Pair(Icons.Default.Diamond, if (colors.isDark) GoldLight else Color(0xFFD97706))
        else -> Pair(Icons.Default.Diamond, if (colors.isDark) EmeraldGlow else EmeraldPrimary)
    }

    // مبلغ «الان بفروشید» به نرخ روز واقعی
    val liveSellValue: Long = calculateItemLiveSellValue(item, marketItems, currentLive18kPrice)

    // سود یا زیان نسبت به قیمت پرداختی فاکتور خرید
    val profitOrLoss: Long = liveSellValue - item.finalSellPrice
    val isProfitPositive = profitOrLoss >= 0L
    val returnPercent = MoneyMath.ratioPercent(profitOrLoss, item.finalSellPrice)
    val dateStr = PersianFormatters.formatPersianDateTime(item.timestamp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .frostedGlassCard(colors, RoundedCornerShape(16.dp))
            .animateContentSize()
            .padding(13.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // سطر اول: نوع طلا/سکه/ارز، وزن/تعداد و دکمه‌های عملیات
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // دکمه‌های عملیات (ارسال PDF تکی و حذف)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { onExportPdfClick(liveSellValue) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = "ارسال PDF فاکتور",
                            tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "حذف",
                            tint = Color(0xFFEF4444).copy(alpha = 0.8f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "(${PersianFormatters.formatWeight(item.weight, true)} $unitStr)",
                        color = badgeColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = item.goldType.ifEmpty { "طلای ${item.carat} عیار" },
                        color = colors.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(7.dp))

            // سطر دوم: بهای تمام‌شده خرید در برابر ارزش روز (دریافتی بابت فروش)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.Start) {
                    Text(
                        text = "دریافتی بابت فروش (ارزش روز):",
                        color = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${PersianFormatters.formatCurrency(liveSellValue)} ت",
                        color = if (colors.isDark) GoldLight else Color(0xFFB45309),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "بهای خرید پرداختی:",
                        color = colors.textSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${PersianFormatters.formatCurrency(item.finalSellPrice)} ت",
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(7.dp))

            // سطر سوم: سود/زیان معامله و دکمه بازکردن جزئیات
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // دکمه باز/بستن جزییات کامل
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (colors.isDark) BgCardDark else colors.cardBackground)
                        .clickable { isExpanded = !isExpanded }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isExpanded) "بستن جزئیات" else "جزئیات",
                        color = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // برچسب سود یا زیان
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isProfitPositive) "سود:" else "زیان:",
                        color = colors.textSecondary.copy(alpha = 0.7f),
                        fontSize = 10.5.sp
                    )
                    Text(
                        text = "${if (isProfitPositive) "+" else ""}${PersianFormatters.formatCurrency(profitOrLoss)} ت (${PersianFormatters.formatPercent(returnPercent)})",
                        color = if (isProfitPositive) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else Color(0xFFEF4444),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // بخش بازشونده: جزئیات کامل
            if (isExpanded) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp)
                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (colors.isDark) BgCardDark else colors.cardBackground)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val priceLabel = if (isCoin) "قیمت هر عدد هنگام خرید:" else "قیمت هر $unitStr هنگام خرید:"
                    InvoiceDetailRow(
                        title = priceLabel,
                        value = "${PersianFormatters.formatCurrency(item.goldPricePerGram)} تومان"
                    )
                    if (item.carat > 0 && !isCoin && !isCurr) {
                        InvoiceDetailRow(
                            title = "عیار:",
                            value = "${item.carat} (${if (item.carat == 750) "۱۸ عیار" else if (item.carat >= 995) "۲۴ عیار" else "${item.carat} عیار"})"
                        )
                    }
                    if (item.wageAmount > 0) {
                        InvoiceDetailRow(
                            title = "اجرت ساخت (${PersianFormatters.formatPercent(item.wagePercent)}):",
                            value = "${PersianFormatters.formatCurrency(item.wageAmount)} تومان"
                        )
                    }
                    if (item.profitAmount > 0) {
                        InvoiceDetailRow(
                            title = "سود فروشگاه (${PersianFormatters.formatPercent(item.profitPercent)}):",
                            value = "${PersianFormatters.formatCurrency(item.profitAmount)} تومان"
                        )
                    }
                    if (item.taxAmount > 0) {
                        InvoiceDetailRow(
                            title = "مالیات بر ارزش افزوده (${PersianFormatters.formatPercent(item.taxPercent)}):",
                            value = "${PersianFormatters.formatCurrency(item.taxAmount)} تومان"
                        )
                    }
                    if (item.note.isNotBlank()) {
                        InvoiceDetailRow(
                            title = "یادداشت:",
                            value = item.note,
                            valueColor = colors.textPrimary
                        )
                    }
                    InvoiceDetailRow(
                        title = "تاریخ و زمان ثبت:",
                        value = dateStr,
                        valueColor = colors.textSecondary.copy(alpha = 0.7f)
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // دکمه اختصاصی ارسال PDF درون بخش جزئیات
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (colors.isDark) EmeraldPrimary.copy(alpha = 0.18f) else Color(0xFFE0F2FE))
                            .border(1.dp, if (colors.isDark) EmeraldGlow.copy(alpha = 0.35f) else Color(0xFF0284C7).copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .clickable { onExportPdfClick(liveSellValue) }
                            .padding(vertical = 8.dp, horizontal = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = null,
                            tint = if (colors.isDark) EmeraldGlow else Color(0xFF0284C7),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ارسال و اشتراک‌گذاری این فاکتور (PDF)",
                            color = if (colors.isDark) EmeraldGlow else Color(0xFF0284C7),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InvoiceDetailRow(
    title: String,
    value: String,
    valueColor: Color = Color.Unspecified,
    isBold: Boolean = false
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = colors.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            color = if (valueColor != Color.Unspecified) valueColor else colors.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Medium
        )
    }
}
