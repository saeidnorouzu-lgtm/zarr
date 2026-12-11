package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.WarningAmber
import com.example.ui.components.AuthenticCoinVisualType
import com.example.ui.components.AuthenticGoldCoinView
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MarketItem
import com.example.data.model.PriceStatus
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.frostedGlassCard
import com.example.ui.theme.glassCardBrush
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * دسته‌بندی توصیفی حباب بر مبنای آستانه‌های مدل تحلیلی نرم‌افزار
 * (صرفاً دسته‌بندی برنامه بر اساس آستانه‌های ۴٪، ۱۲٪ و ۲۵٪ - نه برچسب ریسک بازار یا سود تضمینی)
 */
enum class BubbleCategory(
    val title: String,
    val shortLabel: String,
    val thresholdNote: String,
    val color: Color,
    val bgColor: Color
) {
    DISCOUNT(
        title = "زیر ارزش طلای موجود (تخفیف نسبت به طلا)",
        shortLabel = "زیر ارزش طلا",
        thresholdNote = "قیمت بازار کمتر از ارزش طلای خام موجود است (حباب منفی)",
        color = Color(0xFF10B981),
        bgColor = Color(0xFF065F46).copy(alpha = 0.25f)
    ),
    LOW(
        title = "حباب اندک (۰ تا ۴٪)",
        shortLabel = "اندک (۰-۴٪)",
        thresholdNote = "دسته‌بندی برنامه: بین صفر تا ۴ درصد",
        color = EmeraldGlow,
        bgColor = Color(0xFF047857).copy(alpha = 0.25f)
    ),
    FAIR(
        title = "حباب کم (۴ تا ۱۲٪)",
        shortLabel = "کم (۴-۱۲٪)",
        thresholdNote = "دسته‌بندی برنامه: ۴ تا ۱۲ درصد",
        color = CyanAccent,
        bgColor = Color(0xFF0284C7).copy(alpha = 0.25f)
    ),
    MODERATE(
        title = "حباب متوسط (۱۲ تا ۲۵٪)",
        shortLabel = "متوسط (۱۲-۲۵٪)",
        thresholdNote = "دسته‌بندی برنامه: ۱۲ تا ۲۵ درصد",
        color = Color(0xFFFBBF24),
        bgColor = Color(0xFFB45309).copy(alpha = 0.25f)
    ),
    HIGH(
        title = "حباب بالا (بیش از ۲۵٪)",
        shortLabel = "بالا (>۲۵٪)",
        thresholdNote = "دسته‌بندی برنامه: بیش از ۲۵ درصد",
        color = Color(0xFFEF4444),
        bgColor = Color(0xFF991B1B).copy(alpha = 0.25f)
    ),
    UNAVAILABLE(
        title = "غیرقابل محاسبه",
        shortLabel = "نامشخص",
        thresholdNote = "عدم دسترسی به نرخ معتبر یا ورودی نامعتبر",
        color = Color(0xFF94A3B8),
        bgColor = Color(0xFF334155).copy(alpha = 0.25f)
    )
}

/**
 * مدل داده تحلیلی دقیق برای هر دارایی در بخش «وضعیت بازار و مدل چند دلار»
 */
data class MarketStatusAsset(
    val id: String,
    val title: String,
    val subtitle: String,
    val weightGrams: Double, // وزن فیزیکی بر حسب گرم
    val purity: Double, // خلوص / عیار (0.0 تا 1.0)
    val goldFactor: Double, // ضریب تبدیل اونس به طلای خالص دارایی: (وزن * خلوص) / 31.1034768
    val marketPrice: Double, // قیمت تابلوی بازار به تومان
    val priceUnit: String, // واحد قیمت دارایی (تومان)
    val implicitDollar: Double?, // «دلار ضمنی معامله»: MarketPrice / (OuncePrice * goldFactor)
    val intrinsicValue: Double?, // «ارزش طلای موجود با دلار آزاد»: OuncePrice * FreeDollar * goldFactor
    val bubbleAmount: Double?, // «اختلاف قیمت بازار با ارزش طلا»: MarketPrice - IntrinsicValue
    val bubblePercent: Double?, // «درصد حباب نسبت به ارزش طلا»: ((MarketPrice / IntrinsicValue) - 1) * 100
    val bubbleCategory: BubbleCategory,
    val isComputable: Boolean,
    val notComputableReason: String = "",
    val priceStatus: PriceStatus = PriceStatus.SAMPLE,
    val priceTimestamp: Long = 0L,
    val isSimulation: Boolean = false,
    val icon: ImageVector,
    val marketItem: MarketItem? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketStatusBottomSheet(
    marketItems: List<MarketItem> = emptyList(),
    currentLive18kPrice: Double = 23100000.0,
    isUpdating: Boolean = false,
    lastUpdateTime: String = "",
    lastUpdateDateLabel: String = "",
    isOnline: Boolean = true,
    onRefresh: (() -> Unit)? = null,
    onMarketItemClick: ((MarketItem) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    // استخراج نمادهای مرجع دلار آزاد و اونس جهانی
    val liveDollarItem = marketItems.find {
        it.id == "dollar" || it.id == "usd" || it.symbolKey == "dollar" || it.symbolKey == "usd" || it.title.contains("دلار")
    }
    val liveDollarPrice = liveDollarItem?.price ?: 89500.0

    val liveOnsItem = marketItems.find {
        it.id == "ons" || it.id == "ons_gold" || it.id == "gold_ons" || it.symbolKey == "ons" || it.symbolKey == "gold_ons" || it.title.contains("انس") || it.title.contains("اونس")
    }
    val liveOnsPrice = liveOnsItem?.price ?: 2912.50

    // متغیرهای شبیه‌ساز و حساسیت
    var isSimulationMode by remember { mutableStateOf(false) }

    // مقادیر متنی شبیه‌ساز - فقط یک‌بار هنگام ورود به کامپوننت مقداردهی اولیه می‌شوند تا ویرایش دستی کاربر با نرخ‌های زنده رونویسی نشود
    var freeDollarText by remember {
        mutableStateOf(if (liveDollarPrice > 0) liveDollarPrice.toLong().toString() else "")
    }
    var ozPriceText by remember {
        mutableStateOf(if (liveOnsPrice > 0) (if (liveOnsPrice % 1.0 == 0.0) liveOnsPrice.toLong().toString() else liveOnsPrice.toString()) else "")
    }

    // مقادیر عددی اعتبارسنجی‌شده (در صورت خالی‌شدن یا نامعتبر بودن مقدار null برمی‌گردد)
    val parsedSimDollar = PersianFormatters.parsePositiveFiniteDouble(freeDollarText)
    val parsedSimOns = PersianFormatters.parsePositiveFiniteDouble(ozPriceText)

    val activeDollarPrice: Double? = if (isSimulationMode) parsedSimDollar else (liveDollarItem?.price?.takeIf { it.isFinite() && it > 0 })
    val activeOnsPrice: Double? = if (isSimulationMode) parsedSimOns else (liveOnsItem?.price?.takeIf { it.isFinite() && it > 0 })

    var selectedFilter by remember { mutableStateOf("همه") } // همه, حباب اندک (<۴٪), سکه‌ها, طلا و آبشده
    var showSwapSection by remember { mutableStateOf(false) }

    // اگر کاربر در حالت شبیه‌ساز نباشد و مقادیر اولیه خالی مانده باشد، با نرخ زنده پر می‌شوند
    LaunchedEffect(liveDollarPrice, liveOnsPrice) {
        if (!isSimulationMode) {
            if (freeDollarText.isEmpty() && liveDollarPrice > 0) {
                freeDollarText = liveDollarPrice.toLong().toString()
            }
            if (ozPriceText.isEmpty() && liveOnsPrice > 0) {
                ozPriceText = if (liveOnsPrice % 1.0 == 0.0) liveOnsPrice.toLong().toString() else liveOnsPrice.toString()
            }
        }
    }

    // استخراج اقلام زنده از لیست داشبورد
    val item18k = marketItems.find { it.id == "gold_18k" || it.id == "gold18" || it.symbolKey == "gold18" || it.title.contains("۱۸") }
    val itemMesghal = marketItems.find { it.id == "mesghal_gold" || it.id == "mesghal" || it.symbolKey == "mesghal" || it.title.contains("مثقال") }
    val itemEmami = marketItems.find { it.id == "full_coin" || it.id == "coin" || it.symbolKey == "coin" || it.title.contains("امامی") }
    val itemBahar = marketItems.find { it.id == "bahar_coin" || it.id == "bahar" || it.symbolKey == "bahar" || it.title.contains("بهار") }
    val itemHalf = marketItems.find { it.id == "half_coin" || it.id == "nim" || it.symbolKey == "nim" || it.title.contains("نیم") }
    val itemQuarter = marketItems.find { it.id == "quarter_coin" || it.id == "rob" || it.symbolKey == "rob" || it.title.contains("ربع") }

    /**
     * متد دقیق ایجاد دارایی با اعتبارسنجی کامل داده‌ها و جلوگیری از ورود نرخ نمونه به تحلیل واقعی
     */
    fun createAsset(
        id: String,
        title: String,
        subtitle: String,
        weightGrams: Double,
        purity: Double,
        sourceMarketItem: MarketItem?,
        fallbackPrice: Double,
        icon: ImageVector
    ): MarketStatusAsset {
        val rawPrice = sourceMarketItem?.price ?: fallbackPrice
        val itemStatus = sourceMarketItem?.status ?: PriceStatus.SAMPLE
        val itemTs = sourceMarketItem?.sourceTimestamp ?: 0L

        // اعتبارسنجی فرمول
        val isWeightPurityValid = weightGrams.isFinite() && weightGrams > 0.0 && purity.isFinite() && purity > 0.0 && purity <= 1.0
        val isMarketPriceValid = rawPrice.isFinite() && rawPrice > 0.0
        val isDollarValid = activeDollarPrice != null && activeDollarPrice.isFinite() && activeDollarPrice > 0.0
        val isOnsValid = activeOnsPrice != null && activeOnsPrice.isFinite() && activeOnsPrice > 0.0

        // تفکیک تحلیل زنده از شبیه‌ساز: در تحلیل واقعی نرخ فرضی/نمونه نباید وارد شود
        val isDataStatusReliable = if (isSimulationMode) {
            // در حالت شبیه‌ساز، نرخ‌های دستی کاربر ملاک است و نیازی به وضعیت زنده سرور نیست
            true
        } else {
            // در حالت واقعی، هر سه نرخ (دارایی، دلار، اونس) باید معتبر (زنده) یا قدیمی (کش دیتابیس) باشند
            val itemOk = (itemStatus == PriceStatus.VALID || itemStatus == PriceStatus.STALE)
            val dollarOk = (liveDollarItem?.status == PriceStatus.VALID || liveDollarItem?.status == PriceStatus.STALE)
            val onsOk = (liveOnsItem?.status == PriceStatus.VALID || liveOnsItem?.status == PriceStatus.STALE)
            itemOk && dollarOk && onsOk
        }

        val canCompute = isWeightPurityValid && isMarketPriceValid && isDollarValid && isOnsValid && isDataStatusReliable

        val notComputableReason = when {
            !isDataStatusReliable -> "قیمت فرضی وارد تحلیل واقعی نمی‌شود (در انتظار نرخ معتبر بازار)"
            !isDollarValid -> "نرخ دلار آزاد نامعتبر یا خالی است"
            !isOnsValid -> "نرخ اونس جهانی نامعتبر یا خالی است"
            !isMarketPriceValid -> "نرخ بازار دارایی نامعتبر است"
            !isWeightPurityValid -> "مشخصات فیزیکی دارایی نامعتبر است"
            else -> ""
        }

        val factor = if (isWeightPurityValid) (weightGrams * purity) / 31.1034768 else 0.0

        val implicitD = if (canCompute && activeOnsPrice != null && factor > 0) {
            rawPrice / (activeOnsPrice * factor)
        } else null

        val intrinsic = if (canCompute && activeOnsPrice != null && activeDollarPrice != null && factor > 0) {
            activeOnsPrice * activeDollarPrice * factor
        } else null

        val bubbleAmt = if (canCompute && intrinsic != null) {
            rawPrice - intrinsic
        } else null

        val bubblePct = if (canCompute && intrinsic != null && intrinsic > 0) {
            ((rawPrice / intrinsic) - 1.0) * 100.0
        } else null

        val category = if (canCompute && bubblePct != null) {
            when {
                bubblePct < 0.0 -> BubbleCategory.DISCOUNT
                bubblePct < 4.0 -> BubbleCategory.LOW
                bubblePct <= 12.0 -> BubbleCategory.FAIR
                bubblePct <= 25.0 -> BubbleCategory.MODERATE
                else -> BubbleCategory.HIGH
            }
        } else {
            BubbleCategory.UNAVAILABLE
        }

        return MarketStatusAsset(
            id = id,
            title = title,
            subtitle = subtitle,
            weightGrams = weightGrams,
            purity = purity,
            goldFactor = factor,
            marketPrice = rawPrice,
            priceUnit = "تومان",
            implicitDollar = implicitD,
            intrinsicValue = intrinsic,
            bubbleAmount = bubbleAmt,
            bubblePercent = bubblePct,
            bubbleCategory = category,
            isComputable = canCompute,
            notComputableReason = notComputableReason,
            priceStatus = itemStatus,
            priceTimestamp = itemTs,
            isSimulation = isSimulationMode,
            icon = icon,
            marketItem = sourceMarketItem
        )
    }

    // تعریف دارایی‌ها بر اساس اوزان و خلوص رسمی
    // ۱۸ عیار: ۱ گرم با خلوص ۷۵٪ (0.75)
    val p18Fallback = if (currentLive18kPrice > 0) currentLive18kPrice else 23100000.0
    val asset18k = createAsset(
        id = "gold_18k",
        title = "طلای ۱۸ عیار (هر گرم)",
        subtitle = "خلوص ۷۵٪ (۷۵۰ از ۱۰۰۰)",
        weightGrams = 1.0,
        purity = 0.75,
        sourceMarketItem = item18k,
        fallbackPrice = p18Fallback,
        icon = Icons.Default.MonetizationOn
    )

    // مثقال طلا: ۴.۶۰۸۳ گرم با عیار ۱۷ (خلوص 705 از ۱۰۰۰)
    val pMesghalFallback = p18Fallback * 4.3318
    val assetMesghal = createAsset(
        id = "gold_mesghal",
        title = "طلای آبشده (مثقال)",
        subtitle = "وزن ۴.۶۰۸۳ گرم - عیار ۱۷ (خلوص ۷۰.۵٪)",
        weightGrams = 4.6083,
        purity = 0.705,
        sourceMarketItem = itemMesghal,
        fallbackPrice = pMesghalFallback,
        icon = Icons.Default.Scale
    )

    // سکه تمام بهار آزادی: ۸.۱۳۳ گرم با عیار ۹۰۰ (خلوص ۹۰٪)
    val assetBahar = createAsset(
        id = "coin_bahar",
        title = "سکه بهار آزادی (طرح قدیم)",
        subtitle = "۸.۱۳۳ گرم عیار ۹۰۰ (خلوص ۹۰٪)",
        weightGrams = 8.133,
        purity = 0.90,
        sourceMarketItem = itemBahar,
        fallbackPrice = 62200000.0,
        icon = Icons.Default.MonetizationOn
    )

    // سکه تمام امامی: ۸.۱۳۳ گرم با عیار ۹۰۰ (خلوص ۹۰٪)
    val assetEmami = createAsset(
        id = "coin_emami",
        title = "سکه امامی (تمام)",
        subtitle = "۸.۱۳۳ گرم عیار ۹۰۰ (خلوص ۹۰٪)",
        weightGrams = 8.133,
        purity = 0.90,
        sourceMarketItem = itemEmami,
        fallbackPrice = 68500000.0,
        icon = Icons.Default.MonetizationOn
    )

    // نیم سکه: ۴.۰۶۶۵ گرم با عیار ۹۰۰ (خلوص ۹۰٪)
    val assetHalf = createAsset(
        id = "coin_half",
        title = "نیم سکه بهار آزادی",
        subtitle = "۴.۰۶۶۵ گرم عیار ۹۰۰ (خلوص ۹۰٪)",
        weightGrams = 4.0665,
        purity = 0.90,
        sourceMarketItem = itemHalf,
        fallbackPrice = 36400000.0,
        icon = Icons.Default.MonetizationOn
    )

    // ربع سکه: ۲.۰۳۳۲۵ گرم با عیار ۹۰۰ (خلوص ۹۰٪)
    val assetQuarter = createAsset(
        id = "coin_quarter",
        title = "ربع سکه بهار آزادی",
        subtitle = "۲.۰۳۳ گرم عیار ۹۰۰ (خلوص ۹۰٪)",
        weightGrams = 2.03325,
        purity = 0.90,
        sourceMarketItem = itemQuarter,
        fallbackPrice = 24350000.0,
        icon = Icons.Default.MonetizationOn
    )

    val assetList = listOf(asset18k, assetMesghal, assetBahar, assetEmami, assetHalf, assetQuarter)

    // دارایی‌های انتخاب‌شده برای تعویض دارایی (Asset Swap)
    var swapSourceId by remember { mutableStateOf("coin_quarter") }
    var swapTargetId by remember { mutableStateOf("gold_mesghal") }

    val sourceAsset = assetList.find { it.id == swapSourceId } ?: assetList.last()
    val targetAsset = assetList.find { it.id == swapTargetId } ?: assetList[1]

    // محاسبه استاندارد و بدون ادعای غیرعلمی تعویض دارایی
    val canComputeSwap = sourceAsset.isComputable && targetAsset.isComputable &&
        sourceAsset.bubblePercent != null && targetAsset.bubblePercent != null

    // اختلاف حباب بر حسب واحد درصد (Percentage Points)
    val bubbleDiffPoints = if (canComputeSwap) {
        sourceAsset.bubblePercent!! - targetAsset.bubblePercent!!
    } else 0.0

    // افزایش نظری طلای خالص با تعویض:
    // goldGainPercent = ((1.0 + sourceBubble / 100) / (1.0 + targetBubble / 100) - 1.0) * 100
    val goldGainPercent = if (canComputeSwap && (1.0 + targetAsset.bubblePercent!! / 100.0) > 0) {
        (((1.0 + sourceAsset.bubblePercent!! / 100.0) / (1.0 + targetAsset.bubblePercent!! / 100.0)) - 1.0) * 100.0
    } else 0.0

    // اعمال فیلتر بر اساس دسته‌بندی
    val filteredAssets = when (selectedFilter) {
        "زیر ارزش طلا" -> assetList.filter { it.bubbleCategory == BubbleCategory.DISCOUNT }
        "حباب اندک (<۴٪)" -> assetList.filter { it.bubbleCategory == BubbleCategory.LOW }
        "سکه‌ها" -> assetList.filter { it.id.startsWith("coin_") }
        "طلا و آبشده" -> assetList.filter { it.id.startsWith("gold_") }
        else -> assetList
    }

    val colors = LocalAppColors.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler(enabled = true) { onDismiss() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.7f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() }
                .statusBarsPadding(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.96f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* جلوگیری از بسته‌شدن با کلیک داخل برگه */ },
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = colors.sheetBackground,
                tonalElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    // سربرگ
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
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "تحلیل وضعیت بازار و مدل چند دلار",
                                    color = colors.textPrimary,
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                val analysisStatusSubtitle = when {
                                    isSimulationMode -> "محاسبه بر مبنای مقادیر دستی شبیه‌ساز"
                                    assetList.all { it.priceStatus == PriceStatus.VALID } && (liveDollarItem?.status == PriceStatus.VALID) && (liveOnsItem?.status == PriceStatus.VALID) -> "تحلیل بر اساس آخرین نرخ‌های دریافتی"
                                    assetList.any { it.priceStatus == PriceStatus.STALE } || (liveDollarItem?.status == PriceStatus.STALE) || (liveOnsItem?.status == PriceStatus.STALE) -> "تحلیل بر مبنای نرخ‌های قدیمی (کش دیتابیس)"
                                    else -> "در انتظار دریافت کامل نرخ‌های معتبر بازار"
                                }
                                Text(
                                    text = analysisStatusSubtitle,
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                                val todayDateFormatted = remember { PersianFormatters.getTodayShamsiDayAndMonth() }
                                val effectiveDateLabel = lastUpdateDateLabel.ifBlank { todayDateFormatted }
                                val timeDisplay = if (lastUpdateTime.isNotEmpty()) {
                                    PersianFormatters.formatTimeWithoutSeconds(lastUpdateTime)
                                } else ""
                                val isShowingStaleOrCached = !isOnline && (
                                    assetList.any { it.priceStatus == PriceStatus.STALE } ||
                                        liveDollarItem?.status == PriceStatus.STALE ||
                                        liveOnsItem?.status == PriceStatus.STALE ||
                                        timeDisplay.isNotEmpty()
                                    )
                                val timestampDisplay = when {
                                    isShowingStaleOrCached && timeDisplay.isNotEmpty() -> "کش ذخیره‌شده: $effectiveDateLabel - $timeDisplay"
                                    isShowingStaleOrCached -> "کش ذخیره‌شده: $effectiveDateLabel"
                                    timeDisplay.isNotEmpty() -> "$effectiveDateLabel - $timeDisplay"
                                    else -> effectiveDateLabel
                                }
                                Text(
                                    text = timestampDisplay,
                                    color = if (isShowingStaleOrCached) Color(0xFFF59E0B) else if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldPrimary.copy(alpha = 0.2f))
                                    .border(1.dp, (if (colors.isDark) EmeraldGlow else EmeraldPrimary).copy(alpha = 0.5f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timeline,
                                    contentDescription = null,
                                    tint = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // کارت یادداشت و شفاف‌سازی استانداردهای مالی
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (colors.isDark) Color(0xFF1E293B).copy(alpha = 0.6f) else Color(0xFFF1F5F9))
                            .border(0.8.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "این ارزش فقط مربوط به طلای موجود در دارایی است و هزینهٔ ضرب، کارمزد و اختلاف نرخ خریدوفروش را شامل نمیشود.",
                                color = colors.textSecondary,
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // کارت‌های دوگانه شاخص‌ها: دلار آزاد (تومان) و اونس جهانی (دلار)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // کارت دلار آزاد
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .frostedGlassCard(colors, RoundedCornerShape(16.dp))
                                .padding(12.dp)
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CurrencyExchange,
                                            contentDescription = null,
                                            tint = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "دلار آزاد",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    val dStatus = liveDollarItem?.status ?: PriceStatus.SAMPLE
                                    val statusText = when {
                                        isSimulationMode -> "شبیه‌ساز"
                                        dStatus == PriceStatus.VALID -> "زنده"
                                        dStatus == PriceStatus.STALE -> "کش"
                                        else -> "نمونه"
                                    }
                                    val statusColor = when {
                                        isSimulationMode -> Color(0xFFF59E0B)
                                        dStatus == PriceStatus.VALID -> if (colors.isDark) EmeraldGlow else EmeraldPrimary
                                        dStatus == PriceStatus.STALE -> Color(0xFFFBBF24)
                                        else -> Color(0xFF94A3B8)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(statusColor.copy(alpha = 0.2f))
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Text(statusText, color = statusColor, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                val displayDollar = activeDollarPrice
                                Text(
                                    text = if (displayDollar != null) "${PersianFormatters.formatCurrency(displayDollar)} تومان" else "ورودی نامعتبر",
                                    color = if (displayDollar != null) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else Color(0xFFEF4444),
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                val dollarTimeStr = if (liveDollarItem != null && liveDollarItem.sourceTimestamp > 0) {
                                    val dateStr = PersianFormatters.formatTimestampToPersianDateTime(liveDollarItem.sourceTimestamp)
                                    "زمان نرخ: $dateStr"
                                } else {
                                    "واحد: تومان"
                                }
                                Text(
                                    text = if (isSimulationMode) "حالت تنظیم دستی" else dollarTimeStr,
                                    color = colors.textSecondary.copy(alpha = 0.7f),
                                    fontSize = 9.sp
                                )
                            }
                        }

                        // کارت اونس جهانی طلا
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .frostedGlassCard(colors, RoundedCornerShape(16.dp))
                                .padding(12.dp)
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Public,
                                            contentDescription = null,
                                            tint = if (colors.isDark) GoldLight else Color(0xFFB45309),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "اونس جهانی طلا",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    val onsStatus = liveOnsItem?.status ?: PriceStatus.SAMPLE
                                    val statusText = when {
                                        isSimulationMode -> "شبیه‌ساز"
                                        onsStatus == PriceStatus.VALID -> "زنده"
                                        onsStatus == PriceStatus.STALE -> "کش"
                                        else -> "نمونه"
                                    }
                                    val statusColor = when {
                                        isSimulationMode -> Color(0xFFF59E0B)
                                        onsStatus == PriceStatus.VALID -> if (colors.isDark) EmeraldGlow else EmeraldPrimary
                                        onsStatus == PriceStatus.STALE -> Color(0xFFFBBF24)
                                        else -> Color(0xFF94A3B8)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(statusColor.copy(alpha = 0.2f))
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Text(statusText, color = statusColor, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                val displayOns = activeOnsPrice
                                Text(
                                    text = if (displayOns != null) "$${PersianFormatters.formatCurrency(displayOns)}" else "ورودی نامعتبر",
                                    color = if (displayOns != null) (if (colors.isDark) GoldLight else Color(0xFFB45309)) else Color(0xFFEF4444),
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                val onsTimeStr = if (liveOnsItem != null && liveOnsItem.sourceTimestamp > 0) {
                                    val dateStr = PersianFormatters.formatTimestampToPersianDateTime(liveOnsItem.sourceTimestamp)
                                    "زمان نرخ: $dateStr"
                                } else {
                                    "واحد: دلار آمریکا"
                                }
                                Text(
                                    text = if (isSimulationMode) "حالت تنظیم دستی" else onsTimeStr,
                                    color = colors.textSecondary.copy(alpha = 0.7f),
                                    fontSize = 9.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // ردیف کلیدهای کنترل: تعویض دارایی + شبیه‌ساز حساسیت
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // دکمه تعویض دارایی (Asset Swap)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (showSwapSection) (if (colors.isDark) CyanAccent.copy(alpha = 0.2f) else Color(0xFFE0F2FE)) else colors.cardElevated)
                                .border(1.dp, if (showSwapSection) (if (colors.isDark) CyanAccent else Color(0xFF0284C7)) else colors.cardBorder, RoundedCornerShape(10.dp))
                                .clickable { showSwapSection = !showSwapSection }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = null,
                                tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "محاسبه تعویض دارایی",
                                color = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // دکمه فعال‌سازی مود شبیه‌سازی
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSimulationMode) (if (colors.isDark) EmeraldPrimary.copy(alpha = 0.25f) else Color(0xFFD1FAE5)) else colors.cardElevated)
                                .border(1.dp, if (isSimulationMode) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else colors.cardBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                isSimulationMode = !isSimulationMode
                                if (!isSimulationMode) {
                                    freeDollarText = if (liveDollarPrice > 0) liveDollarPrice.toLong().toString() else ""
                                    ozPriceText = if (liveOnsPrice > 0) (if (liveOnsPrice % 1.0 == 0.0) liveOnsPrice.toLong().toString() else liveOnsPrice.toString()) else ""
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = if (isSimulationMode) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isSimulationMode) "شبیه‌ساز (فعال)" else "شبیه‌ساز ورودی دستی",
                                color = if (isSimulationMode) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // جعبه تنظیمات شبیه‌ساز ورودی دستی
                    if (isSimulationMode) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.cardElevated)
                                .border(1.dp, (if (colors.isDark) EmeraldGlow else EmeraldPrimary).copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "ورودی دستی شبیه‌ساز (تحلیل حساسیت)",
                                        color = colors.textPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (colors.isDark) EmeraldGlow.copy(alpha = 0.15f) else Color(0xFFD1FAE5))
                                            .clickable {
                                                freeDollarText = if (liveDollarPrice > 0) liveDollarPrice.toLong().toString() else ""
                                                ozPriceText = if (liveOnsPrice > 0) (if (liveOnsPrice % 1.0 == 0.0) liveOnsPrice.toLong().toString() else liveOnsPrice.toString()) else ""
                                            }
                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = null,
                                            tint = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "بازنشانی به نرخ زنده",
                                            color = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // فیلد تغییر دلار
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "دلار آزاد (تومان)",
                                            color = colors.textSecondary,
                                            fontSize = 10.sp
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        BasicTextField(
                                            value = freeDollarText,
                                            onValueChange = { str ->
                                                freeDollarText = str
                                            },
                                            textStyle = TextStyle(
                                                color = if (parsedSimDollar != null) (if (colors.isDark) EmeraldGlow else Color(0xFF047857)) else Color(0xFFEF4444),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            ),
                                            cursorBrush = SolidColor(if (colors.isDark) EmeraldGlow else EmeraldPrimary),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(colors.inputBackground)
                                                .border(1.dp, if (parsedSimDollar != null) colors.inputBorder else Color(0xFFEF4444), RoundedCornerShape(8.dp))
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        )
                                        if (freeDollarText.isNotEmpty() && parsedSimDollar == null) {
                                            Text("عدد مثبت معتبر وارد کنید", color = Color(0xFFEF4444), fontSize = 8.5.sp)
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            listOf(-2.0, -1.0, 1.0, 2.0).forEach { pct ->
                                                val sign = if (pct > 0) "+${pct.toInt()}%" else "${pct.toInt()}%"
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(colors.cardBackground)
                                                        .border(0.8.dp, colors.cardBorder, RoundedCornerShape(4.dp))
                                                        .clickable {
                                                            val cur = parsedSimDollar ?: liveDollarPrice
                                                            if (cur > 0) {
                                                                val newVal = (cur * (1.0 + pct / 100.0)).toLong()
                                                                freeDollarText = newVal.toString()
                                                            }
                                                        }
                                                        .padding(vertical = 3.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = sign,
                                                        color = if (pct > 0) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else Color(0xFFEF4444),
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // فیلد تغییر اونس
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "اونس جهانی (دلار)",
                                            color = colors.textSecondary,
                                            fontSize = 10.sp
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        BasicTextField(
                                            value = ozPriceText,
                                            onValueChange = { str ->
                                                ozPriceText = str
                                            },
                                            textStyle = TextStyle(
                                                color = if (parsedSimOns != null) (if (colors.isDark) GoldLight else Color(0xFFB45309)) else Color(0xFFEF4444),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            ),
                                            cursorBrush = SolidColor(if (colors.isDark) GoldLight else GoldPrimary),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(colors.inputBackground)
                                                .border(1.dp, if (parsedSimOns != null) colors.inputBorder else Color(0xFFEF4444), RoundedCornerShape(8.dp))
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        )
                                        if (ozPriceText.isNotEmpty() && parsedSimOns == null) {
                                            Text("عدد مثبت معتبر وارد کنید", color = Color(0xFFEF4444), fontSize = 8.5.sp)
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            listOf(-2.0, -1.0, 1.0, 2.0).forEach { pct ->
                                                val sign = if (pct > 0) "+${pct.toInt()}%" else "${pct.toInt()}%"
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(colors.cardBackground)
                                                        .border(0.8.dp, colors.cardBorder, RoundedCornerShape(4.dp))
                                                        .clickable {
                                                            val cur = parsedSimOns ?: liveOnsPrice
                                                            if (cur > 0) {
                                                                val newVal = Math.round(cur * (1.0 + pct / 100.0) * 100.0) / 100.0
                                                                ozPriceText = newVal.toString()
                                                            }
                                                        }
                                                        .padding(vertical = 3.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = sign,
                                                        color = if (pct > 0) (if (colors.isDark) GoldLight else Color(0xFFB45309)) else Color(0xFFEF4444),
                                                        fontSize = 9.sp,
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

                    // بخش تعویض دارایی (Asset Swap) با فرمول‌های علمی و حذف عبارات فاقد پایه
                    if (showSwapSection) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (colors.isDark && colors.isGlass) {
                                        colors.glassCardBrush()
                                    } else if (colors.isDark) {
                                        Brush.verticalGradient(listOf(Color(0xFF0F2634), Color(0xFF0A1822)))
                                    } else {
                                        Brush.verticalGradient(listOf(Color(0xFFE0F2FE), Color(0xFFF0F9FF)))
                                    }
                                )
                                .border(1.dp, if (colors.isDark && colors.isGlass) colors.cardBorder else (if (colors.isDark) CyanAccent else Color(0xFF0284C7)).copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                                .padding(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "تحلیل نظری تعویض دارایی (Asset Swap)",
                                        color = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Icon(
                                        imageVector = Icons.Default.SwapHoriz,
                                        contentDescription = null,
                                        tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                Text(
                                    text = "مقایسه جابجایی سرمایه بین دو دارایی با درصد حباب متفاوت. این مدل فرض می‌کند معامله در قیمت‌های تابلوی بازار انجام گیرد.",
                                    color = colors.textSecondary,
                                    fontSize = 10.sp,
                                    lineHeight = 14.5.sp
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // مبدا (فروش)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("دارایی مبدأ (فروش):", color = Color(0xFFEF4444), fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                        val srcBubbleStr = if (sourceAsset.bubblePercent != null) "${PersianFormatters.formatPercent(sourceAsset.bubblePercent)} حباب" else "نامشخص"
                                        Text(
                                            text = "${sourceAsset.title} ($srcBubbleStr)",
                                            color = colors.textPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Icon(
                                        imageVector = Icons.Default.SwapHoriz,
                                        contentDescription = null,
                                        tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                                        modifier = Modifier.size(20.dp)
                                    )

                                    // مقصد (خرید)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("دارایی مقصد (خرید):", color = if (colors.isDark) EmeraldGlow else EmeraldPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                        val tgtBubbleStr = if (targetAsset.bubblePercent != null) "${PersianFormatters.formatPercent(targetAsset.bubblePercent)} حباب" else "نامشخص"
                                        Text(
                                            text = "${targetAsset.title} ($tgtBubbleStr)",
                                            color = colors.textPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                // نتایج مقایسه
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.cardBackground)
                                        .border(0.8.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                                        .padding(8.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "اختلاف حباب (واحد درصد):",
                                                color = colors.textSecondary,
                                                fontSize = 10.5.sp
                                            )
                                            Text(
                                                text = if (canComputeSwap) "${PersianFormatters.formatPercent(bubbleDiffPoints)} واحد درصد" else "غیرقابل محاسبه",
                                                color = colors.textPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "افزایش نظری طلای خالص با تعویض:",
                                                color = colors.textSecondary,
                                                fontSize = 10.5.sp
                                            )
                                            Text(
                                                text = if (canComputeSwap) "${if (goldGainPercent >= 0) "+" else ""}${PersianFormatters.formatPercent(goldGainPercent)}" else "غیرقابل محاسبه",
                                                color = if (goldGainPercent >= 0) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else Color(0xFFEF4444),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                // هشدار هزینه‌ها و عدم وجود سود تضمینی
                                Text(
                                    text = "⚠️ تذکر معاملاتی: برای نتیجهٔ واقعی و قابل معامله، نرخ خرید صرافی از شما (اسپرد)، کارمزد، هزینه ضرب و عدم امکان خرید کسری از واحد سکه باید لحاظ شوند و فاقد هرگونه تضمین سود است.",
                                    color = colors.textSecondary.copy(alpha = 0.85f),
                                    fontSize = 9.sp,
                                    lineHeight = 13.5.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // ردیف فیلترها (همه، زیر ارزش طلا، حباب اندک زیر ۴٪، سکه‌ها، طلا و آبشده)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("همه", "زیر ارزش طلا", "حباب اندک (<۴٪)", "سکه‌ها", "طلا و آبشده").forEach { filterTitle ->
                            val isSelected = selectedFilter == filterTitle
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) (if (colors.isDark) EmeraldPrimary.copy(alpha = 0.3f) else Color(0xFFD1FAE5)) else colors.cardElevated)
                                    .border(1.dp, if (isSelected) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else colors.cardBorder, RoundedCornerShape(8.dp))
                                    .clickable { selectedFilter = filterTitle },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = filterTitle,
                                    color = if (!colors.isDark) Color.Black else if (isSelected) (if (colors.isDark) EmeraldGlow else EmeraldPrimary) else colors.textSecondary,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // لیست دارایی‌های وضعیت بازار
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp)
                    ) {
                        items(filteredAssets, key = { it.id }) { asset ->
                            MarketStatusAssetCard(
                                asset = asset,
                                activeFreeDollar = activeDollarPrice,
                                onCardClick = {
                                    asset.marketItem?.let { item ->
                                        onMarketItemClick?.invoke(item)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * کارت تفصیلی هر دارایی در بخش وضعیت بازار با رعایت عناوین پیشنهادی و استانداردهای مالی
 */
@Composable
private fun MarketStatusAssetCard(
    asset: MarketStatusAsset,
    activeFreeDollar: Double?,
    onCardClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    var isExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .frostedGlassCard(colors, RoundedCornerShape(18.dp))
            .animateContentSize()
            .padding(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // سطر اول: عنوان نماد، وضعیت قیمت و بج توصیف حباب
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // بج توصیف حباب و دکمه نمودار
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(asset.bubbleCategory.bgColor)
                            .border(1.dp, asset.bubbleCategory.color.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        val bubbleText = if (asset.isComputable && asset.bubblePercent != null) {
                            "${asset.bubbleCategory.shortLabel} (${PersianFormatters.formatPercent(asset.bubblePercent)})"
                        } else {
                            "در انتظار نرخ معتبر"
                        }
                        Text(
                            text = bubbleText,
                            color = if (!colors.isDark) Color.Black else asset.bubbleCategory.color,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (asset.marketItem != null) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(colors.cardElevated)
                                .border(1.dp, colors.cardBorder, CircleShape)
                                .clickable(onClick = onCardClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ShowChart,
                                contentDescription = "نمودار",
                                tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                // عنوان دارایی و آیکون
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = asset.title,
                            color = colors.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = asset.subtitle,
                            color = colors.textSecondary,
                            fontSize = 9.5.sp
                        )
                    }
                    when (asset.id) {
                        "coin_emami" -> {
                            AuthenticGoldCoinView(
                                type = AuthenticCoinVisualType.EMAMI,
                                size = 38.dp
                            )
                        }
                        "coin_bahar" -> {
                            AuthenticGoldCoinView(
                                type = AuthenticCoinVisualType.BAHAR_AZADI,
                                size = 38.dp
                            )
                        }
                        "coin_half" -> {
                            AuthenticGoldCoinView(
                                type = AuthenticCoinVisualType.HALF_BAHAR,
                                size = 38.dp
                            )
                        }
                        "coin_quarter" -> {
                            AuthenticGoldCoinView(
                                type = AuthenticCoinVisualType.QUARTER_BAHAR,
                                size = 38.dp
                            )
                        }
                        "gold_18k" -> {
                            AuthenticGoldCoinView(
                                type = AuthenticCoinVisualType.GOLD_18,
                                size = 38.dp
                            )
                        }
                        "gold_mesghal" -> {
                            AuthenticGoldCoinView(
                                type = AuthenticCoinVisualType.MESGHAL,
                                size = 38.dp
                            )
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(colors.cardElevated)
                                    .border(1.dp, colors.cardBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = asset.icon,
                                    contentDescription = null,
                                    tint = if (asset.id.startsWith("coin_")) (if (colors.isDark) GoldLight else Color(0xFFB45309)) else (if (colors.isDark) EmeraldGlow else EmeraldPrimary),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // سطر دوم: قیمت تابلوی بازار و «دلار ضمنی معامله»
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // قیمت بازار دارایی
                Column(horizontalAlignment = Alignment.Start) {
                    Text(
                        text = "قیمت بازار:",
                        color = colors.textSecondary,
                        fontSize = 10.5.sp
                    )
                    Text(
                        text = "${PersianFormatters.formatCurrency(asset.marketPrice)} تومان",
                        color = if (colors.isDark) GoldLight else Color(0xFFB45309),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // «دلار ضمنی معامله»
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "دلار ضمنی معامله:",
                        color = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    val implicitDollarText = if (asset.isComputable && asset.implicitDollar != null) {
                        "${PersianFormatters.formatCurrency(asset.implicitDollar)} تومان"
                    } else {
                        "قابل محاسبه نیست"
                    }
                    val isHigherThanFree = asset.implicitDollar != null && activeFreeDollar != null && asset.implicitDollar > activeFreeDollar
                    Text(
                        text = implicitDollarText,
                        color = if (!asset.isComputable) colors.textSecondary else if (isHigherThanFree) Color(0xFFEF4444) else (if (colors.isDark) EmeraldGlow else EmeraldPrimary),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // سطر سوم: «ارزش طلای موجود با دلار آزاد»
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ارزش طلای موجود با دلار آزاد:",
                    color = colors.textSecondary,
                    fontSize = 10.5.sp
                )
                Text(
                    text = if (asset.isComputable && asset.intrinsicValue != null) "${PersianFormatters.formatCurrency(asset.intrinsicValue)} تومان" else "قابل محاسبه نیست",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // سطر چهارم: «اختلاف قیمت بازار با ارزش طلا»
            if (asset.isComputable && asset.bubbleAmount != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "اختلاف قیمت بازار با ارزش طلا:",
                        color = colors.textSecondary,
                        fontSize = 10.5.sp
                    )
                    Text(
                        text = "${PersianFormatters.formatCurrency(asset.bubbleAmount)} تومان",
                        color = if (!colors.isDark) Color.Black else asset.bubbleCategory.color,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // نوار نشانگر پیشرفت بصری حباب (Bubble Visual Bar)
            if (asset.isComputable && asset.bubblePercent != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (colors.isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0))
                ) {
                    val barFraction = (asset.bubblePercent.toFloat().coerceIn(0f, 50f)) / 50f
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(barFraction)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(if (colors.isDark) EmeraldGlow else EmeraldPrimary, asset.bubbleCategory.color)
                                )
                            )
                    )
                }
            } else if (!asset.isComputable) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = asset.notComputableReason,
                    color = Color(0xFFEF4444),
                    fontSize = 9.5.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // کلید بازکردن جزئیات محاسباتی و مشخصات فیزیکی دارایی
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.cardElevated)
                        .clickable { isExpanded = !isExpanded }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (isExpanded) "بستن مشخصات" else "مشخصات و فرمول",
                        color = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                        fontSize = 10.sp
                    )
                }

                // نمایش وضعیت داده
                val statusText = when (asset.priceStatus) {
                    PriceStatus.VALID -> {
                        if (asset.priceTimestamp > 0) {
                            val timeStr = PersianFormatters.formatTimestampToPersianDateTime(asset.priceTimestamp)
                            "نرخ دریافتی ($timeStr)"
                        } else "نرخ زنده دریافتی"
                    }
                    PriceStatus.STALE -> {
                        if (asset.priceTimestamp > 0) {
                            val timeStr = PersianFormatters.formatTimestampToPersianDateTime(asset.priceTimestamp)
                            "نرخ قدیمی ($timeStr)"
                        } else "نرخ قدیمی (کش دیتابیس)"
                    }
                    PriceStatus.SAMPLE -> "نرخ نمونه"
                    PriceStatus.UNAVAILABLE -> "ناموجود"
                }
                Text(
                    text = if (asset.isSimulation) "مود شبیه‌ساز دستی" else statusText,
                    color = colors.textSecondary.copy(alpha = 0.8f),
                    fontSize = 9.5.sp
                )
            }

            // بخش بازشونده مشخصات فیزیکی و مبانی ریاضی
            if (isExpanded) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = colors.cardBorder, thickness = 0.8.dp)
                Spacer(modifier = Modifier.height(6.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.cardElevated)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${asset.weightGrams} گرم",
                            color = colors.textPrimary,
                            fontSize = 10.5.sp
                        )
                        Text(
                            text = "وزن کل دارایی:",
                            color = colors.textSecondary,
                            fontSize = 10.sp
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${(asset.purity * 1000).toInt()} از ۱۰۰۰ (${PersianFormatters.formatPercent(asset.purity * 100.0)})",
                            color = colors.textPrimary,
                            fontSize = 10.5.sp
                        )
                        Text(
                            text = "عیار / خلوص طلای دارایی:",
                            color = colors.textSecondary,
                            fontSize = 10.sp
                        )
                    }

                    val pureGrams = Math.round(asset.weightGrams * asset.purity * 10000.0) / 10000.0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "$pureGrams گرم",
                            color = if (colors.isDark) GoldLight else Color(0xFFB45309),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "وزن طلای خالص معادل (۲۴ عیار):",
                            color = colors.textSecondary,
                            fontSize = 10.sp
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${Math.round(asset.goldFactor * 100000.0) / 100000.0}",
                            color = colors.textPrimary,
                            fontSize = 10.5.sp
                        )
                        Text(
                            text = "ضریب نسبت به اونس تروی (۳۱.۱۰۳۵ گرم):",
                            color = colors.textSecondary,
                            fontSize = 10.sp
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = asset.bubbleCategory.thresholdNote,
                            color = if (!colors.isDark) Color.Black else asset.bubbleCategory.color,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "معیار دسته‌بندی حباب:",
                            color = colors.textSecondary,
                            fontSize = 10.sp
                        )
                    }

                    if (asset.implicitDollar != null && activeFreeDollar != null) {
                        val diffD = asset.implicitDollar - activeFreeDollar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${if (diffD > 0) "+" else ""}${PersianFormatters.formatCurrency(diffD)} تومان",
                                color = if (diffD > 0) Color(0xFFEF4444) else (if (colors.isDark) EmeraldGlow else EmeraldPrimary),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "اختلاف دلار ضمنی با دلار آزاد:",
                                color = colors.textSecondary,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
