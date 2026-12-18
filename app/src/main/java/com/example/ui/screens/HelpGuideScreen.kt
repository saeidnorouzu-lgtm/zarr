package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.BgCardElevated
import com.example.ui.theme.BgDeepDark
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CardBorderHighlight
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.CyanBright
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.frostedGlassCard

/**
 * دسته بندی راهنما
 */
enum class GuideCategory(val title: String, val icon: ImageVector) {
    ALL("همه بخش‌ها", Icons.Default.MenuBook),
    GOLD_18K_TIPS("خرید طلا ۱۸ عیار", Icons.Default.Star),
    USED_GOLD_TIPS("طلای دست‌دوم", Icons.Default.Lightbulb),
    COIN_TIPS("نکات خرید انواع سکه", Icons.Default.AccountBalanceWallet),
    CALCULATOR("ماشین‌حساب طلا و سکه", Icons.Default.Calculate),
    WALLET_PDF("کیف دارایی و PDF", Icons.Default.PictureAsPdf),
    COMMUNITY_CHAT("اتاق گفتگو و جامعه", Icons.Default.Forum),
    MARKET_CHARTS("تحلیل بازار و نمودار", Icons.Default.ShowChart),
    ALERTS("آلارم و هشدار قیمت", Icons.Default.NotificationsActive),
    BANK_LOAN("ماشین‌حساب وام بانکی", Icons.Default.Calculate),
    SETTINGS("تنظیمات و فرمول‌ها", Icons.Default.Settings)
}

/**
 * آیتم محتوایی راهنما
 */
data class GuideTopicItem(
    val id: String,
    val category: GuideCategory,
    val title: String,
    val badge: String? = null,
    val summary: String,
    val icon: ImageVector,
    val accentColor: Color = GoldLight,
    val content: @Composable () -> Unit
)

/**
 * اسکرین تمام‌صفحه «راهنمای جامع و آموزش کار با برنامه»
 */
@Composable
fun HelpGuideBottomSheet(
    onDismiss: () -> Unit
) {
    BackHandler(enabled = true) {
        onDismiss()
    }

    Dialog(
        onDismissRequest = { onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
        com.example.ui.components.ExternalBarcodeDialogWindowHook(enabled = true)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val colors = LocalAppColors.current
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                color = colors.background
            ) {
                HelpGuideContent(onClose = onDismiss)
            }
        }
    }
}

@Composable
fun HelpGuideContent(
    onClose: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(GuideCategory.ALL) }
    var expandedTopicId by remember { mutableStateOf<String?>("gold_18k_full_guide") }

    val allTopics = remember { getGuideTopicsList() }

    val filteredTopics = remember(searchQuery, selectedCategory) {
        allTopics.filter { topic ->
            val matchesCategory = selectedCategory == GuideCategory.ALL || topic.category == selectedCategory
            val matchesSearch = if (searchQuery.isBlank()) true else {
                val q = searchQuery.trim().lowercase()
                topic.title.lowercase().contains(q) ||
                    topic.summary.lowercase().contains(q) ||
                    topic.category.title.lowercase().contains(q)
            }
            matchesCategory && matchesSearch
        }
    }

    val colors = LocalAppColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Top App Bar
        HelpGuideTopAppBar(onClose = onClose)

        // Search Bar
        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .testTag("help_guide_search_input"),
                placeholder = {
                    Text(
                        text = "جستجوی آموزش، اصطلاح، فرمول یا بخش مورد نظر...",
                        color = colors.textSecondary,
                        fontSize = 12.5.sp
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = GoldLight, modifier = Modifier.size(20.dp))
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "پاک کردن", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.cardElevated,
                    unfocusedContainerColor = colors.cardBackground,
                    focusedBorderColor = GoldLight,
                    unfocusedBorderColor = colors.cardBorder,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                singleLine = true
            )
        }

        // Category Filter Chips
        HelpGuideCategoryChips(
            selectedCategory = selectedCategory,
            onCategorySelected = { selectedCategory = it }
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Topic Cards List
        if (filteredTopics.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Help,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "موردی متناسب با جستجوی شما یافت نشد.",
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredTopics, key = { it.id }) { topic ->
                    val isExpanded = expandedTopicId == topic.id
                    GuideTopicCard(
                        topic = topic,
                        isExpanded = isExpanded,
                        onToggle = {
                            expandedTopicId = if (isExpanded) null else topic.id
                        }
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(48.dp))
                }
            }
        }
    }
}

/**
 * Top App Bar for Help Screen
 */
@Composable
private fun HelpGuideTopAppBar(
    onClose: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(GoldLight.copy(alpha = 0.25f), colors.cardElevated))
                    )
                    .border(1.5.dp, GoldLight, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MenuBook,
                    contentDescription = null,
                    tint = GoldLight,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column {
                Text(
                    text = "راهنمای جامع و آموزش برنامه",
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "آموزش گام‌به‌گام تمام بخش‌ها همراه با فرمول و مثال",
                    color = GoldLight,
                    fontSize = 11.sp
                )
            }
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(colors.cardElevated)
                .border(1.dp, colors.cardBorder, CircleShape)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "بازگشت",
                tint = colors.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Category Chips Horizontal Row
 */
@Composable
private fun HelpGuideCategoryChips(
    selectedCategory: GuideCategory,
    onCategorySelected: (GuideCategory) -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GuideCategory.entries.forEach { cat ->
            val isSelected = cat == selectedCategory
            val chipBg = if (isSelected) {
                Brush.horizontalGradient(listOf(GoldPrimary, GoldLight))
            } else {
                Brush.horizontalGradient(listOf(colors.cardElevated, colors.cardElevated))
            }
            val chipBorder = if (isSelected) GoldLight else colors.cardBorder
            val contentColor = if (isSelected) Color(0xFF0F172A) else colors.textPrimary

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(chipBg)
                    .border(1.dp, chipBorder, RoundedCornerShape(20.dp))
                    .clickable { onCategorySelected(cat) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = cat.icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = cat.title,
                    color = contentColor,
                    fontSize = 11.5.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

/**
 * Expandable Topic Card
 */
@Composable
private fun GuideTopicCard(
    topic: GuideTopicItem,
    isExpanded: Boolean,
    onToggle: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .frostedGlassCard(colors, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // Header row (clickable to expand/collapse)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle() },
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
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(topic.accentColor.copy(alpha = 0.16f))
                            .border(1.dp, topic.accentColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = topic.icon,
                            contentDescription = null,
                            tint = topic.accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = topic.title,
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            topic.badge?.let { b ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(topic.accentColor.copy(alpha = 0.22f))
                                        .border(0.8.dp, topic.accentColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = b,
                                        color = topic.accentColor,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Text(
                            text = topic.summary,
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            maxLines = if (isExpanded) 4 else 2
                        )
                    }
                }

                IconButton(
                    onClick = onToggle,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "بستن" else "باز کردن",
                        tint = topic.accentColor
                    )
                }
            }

            // Expanded Detailed Content
            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    HorizontalDivider(
                        color = colors.cardBorder,
                        thickness = 0.8.dp,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    topic.content()
                }
            }
        }
    }
}

/**
 * ایجاد تمام مباحث و توضیحات آموزشی برنامه
 */
private fun getGuideTopicsList(): List<GuideTopicItem> {
    return listOf(
        // Topic 1: آموزش ویژه و نکات کلیدی خرید طلا ۱۸ عیار نو
        GuideTopicItem(
            id = "gold_18k_full_guide",
            category = GuideCategory.GOLD_18K_TIPS,
            title = "نکات کلیدی و فرمول خرید طلا ۱۸ عیار نو",
            badge = "مهم و کاربردی",
            summary = "نکات استانداردسازی کد ۷۵۰، سقف سود ۷٪، معافیت اصل طلا از مالیات و مثال کامل خرید النگو و دستبند",
            icon = Icons.Default.Star,
            accentColor = GoldLight
        ) {
            Gold18KDetailedGuideSection()
        },

        // Topic 2: نکات طلایی خرید طلای دست‌دوم و بدون اجرت
        GuideTopicItem(
            id = "used_gold_tips_guide",
            category = GuideCategory.USED_GOLD_TIPS,
            title = "نکات مهم خرید طلای دست‌دوم و کم‌اجرت",
            badge = "سرمایه‌گذاری",
            summary = "عدم پرداخت اجرت ساخت، سقف سود منصفانه طلافروش، تست عیار ۷۵۰، سلامت قفل و الزام فاکتور رسمی",
            icon = Icons.Default.Lightbulb,
            accentColor = EmeraldGlow
        ) {
            UsedGoldGuideSection()
        },

        // Topic 3: نکات حیاتی خرید انواع مسکوکات طلا
        GuideTopicItem(
            id = "coins_buying_tips_guide",
            category = GuideCategory.COIN_TIPS,
            title = "نکات حیاتی خرید انواع سکه (بانکی، ضرب ۸۶ و حباب)",
            badge = "حفظ سرمایه",
            summary = "تفاوت سکه بانکی و غیربانکی، سال ضرب ۸۶، اصالت وکیوم و هولوگرام صرافی، اوزان رسمی و مدیریت حباب",
            icon = Icons.Default.AccountBalanceWallet,
            accentColor = CyanBright
        ) {
            CoinsBuyingGuideSection()
        },

        // Topic 4: ماشین‌حساب طلا و سکه (خرید و فروش)
        GuideTopicItem(
            id = "gold_calculator_types",
            category = GuideCategory.CALCULATOR,
            title = "آموزش ماشین‌حساب طلا، سکه و آبشده",
            summary = "آشنایی با انواع طلا (زینتی، بدون اجرت، آبشده و مسکوکات)، تبدیل مثقال به گرم و مفهوم حباب سکه",
            icon = Icons.Default.Calculate,
            accentColor = CyanBright
        ) {
            GoldCalculatorGuideSection()
        },

        // Topic 5: مفهوم پرداختی بابت خرید و دریافتی بابت فروش
        GuideTopicItem(
            id = "buy_vs_sell_guide",
            category = GuideCategory.CALCULATOR,
            title = "تفاوت «پرداختی بابت خرید» و «دریافتی بابت فروش»",
            summary = "چرا هنگام فروش طلا، اجرت، سود و مالیات کسر می‌شود و وجه دریافتی شما چگونه محاسبه می‌گردد؟",
            icon = Icons.Default.Info,
            accentColor = EmeraldGlow
        ) {
            BuyVsSellGuideSection()
        },

        // Topic 6: کیف دارایی و فاکتور PDF
        GuideTopicItem(
            id = "wallet_and_pdf_guide",
            category = GuideCategory.WALLET_PDF,
            title = "کیف دارایی طلا و خروجی رسمی PDF",
            summary = "نحوه ثبت دارایی‌ها، محاسبه سود/زیان لحظه‌ای بر اساس قیمت روز و صدور فاکتور حرفه‌ای PDF",
            icon = Icons.Default.PictureAsPdf,
            accentColor = GoldLight
        ) {
            WalletAndPdfGuideSection()
        },

        // Topic 7: اتاق گفتگو و تبادل نظر بازار
        GuideTopicItem(
            id = "community_chat_guide",
            category = GuideCategory.COMMUNITY_CHAT,
            title = "اتاق گفتگو و جامعه تعاملی فعالان طلا",
            summary = "ارسال نظرات، تحلیل‌های نمادهای بازار، ثبت لایک/دیس‌لایک، پاسخ به پیام‌ها و زمان‌بندی پیام‌ها",
            icon = Icons.Default.Forum,
            accentColor = EmeraldGlow
        ) {
            CommunityChatGuideSection()
        },

        // Topic 8: آلارم و هشدارهای قیمت
        GuideTopicItem(
            id = "price_alerts_guide",
            category = GuideCategory.ALERTS,
            title = "مدیریت آلارم‌ها و هشدارهای هوشمند قیمت",
            summary = "تنظیم اهداف قیمتی بالا/پایین برای طلا، سکه و ارز و دریافت اعلان‌های لحظه‌ای در پس‌زمینه",
            icon = Icons.Default.NotificationsActive,
            accentColor = GoldLight
        ) {
            PriceAlertsGuideSection()
        },

        // Topic 9: داشبورد بازار، تقویم و اخبار هوش مصنوعی
        GuideTopicItem(
            id = "market_news_calendar_guide",
            category = GuideCategory.MARKET_CHARTS,
            title = "داشبورد بازار، تقویم اقتصادی و اخبار AI",
            summary = "بررسی نبض بازار، شاخص‌های کلیدی جهانی (اونس طلا، دلار، تتر)، تقویم رویدادها و اخبار روز",
            icon = Icons.Default.ShowChart,
            accentColor = CyanBright
        ) {
            MarketNewsCalendarGuideSection()
        },

        // Topic 10: ماشین‌حساب وام بانکی
        GuideTopicItem(
            id = "bank_loan_guide",
            category = GuideCategory.BANK_LOAN,
            title = "ماشین‌حساب اقساط و بهره تسهیلات بانکی",
            summary = "محاسبه دقیق مبالغ اقساط ماهانه وام‌ها، سود کل و مقایسه هزینه تامین مالی با پس‌انداز طلا",
            icon = Icons.Default.Calculate,
            accentColor = EmeraldGlow
        ) {
            BankLoanGuideSection()
        },

        // Topic 11: تنظیمات فرمول‌ها و سفارشی‌سازی
        GuideTopicItem(
            id = "settings_formula_guide",
            category = GuideCategory.SETTINGS,
            title = "تنظیمات پیش‌فرض فرمول‌ها و عیار",
            summary = "سفارشی‌سازی درصدهای پیش‌فرض اجرت، سود طلافروش و مالیات مطابق سلیقه و عرف بازار شما",
            icon = Icons.Default.Settings,
            accentColor = GoldLight
        ) {
            SettingsFormulaGuideSection()
        }
    )
}

// -------------------------------------------------------------------------------------
// کامپوننت‌های مشروح و محتوای آموزشی برای هر بخش
// -------------------------------------------------------------------------------------

/**
 * بخش آموزش ویژه: محاسبه طلا ۱۸ عیار با مثال واقعی و کامل
 */
@Composable
private fun Gold18KDetailedGuideSection() {
    val colors = LocalAppColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // باکس تاکید بر عیار ۱۸
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(GoldPrimary.copy(alpha = 0.12f))
                .border(1.dp, GoldLight.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Info, contentDescription = null, tint = GoldLight, modifier = Modifier.size(20.dp))
                Column {
                    Text(
                        text = "عیار ۱۸ (استاندارد ۷۵۰) چیست؟",
                        color = GoldLight,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "طلای خالص ۲۴ عیار دارای خلوص ۹۹۹ در هزار است که بسیار نرم و شکننده است. برای ساخت زیورآلات در ایران، استاندارد رسمی عیار ۱۸ (خلوص ۷۵۰ در هزار یعنی ۷۵٪ طلای خالص و ۲۵٪ فلزات آلیاژی مثل مس و نقره) است تا استحکام و درخشندگی مناسب برای استفاده روزمره را داشته باشد.",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        }

        Text(
            text = "ارکان ۴ گانه فاکتور خرید طلای ۱۸ عیار:",
            color = colors.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )

        // ارکان فاکتور
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FormulaStepRow(
                stepNumber = "۱",
                title = "قیمت خام طلا",
                formula = "وزن طلا (گرم) × قیمت تابلوی هر گرم طلای ۱۸ عیار",
                desc = "ارزش ذاتی طلای به کار رفته بدون هیچ‌گونه هزینه اضافی."
            )
            FormulaStepRow(
                stepNumber = "۲",
                title = "اجرت ساخت کارگاه",
                formula = "درصد اجرت × قیمت خام طلا (یا مبلغ ثابت ریالی به ازای هر گرم)",
                desc = "دستمزد کارگاه طلاسازی بابت طراحی، تراش، نگین‌کاری و ساخت قطعه (معمولاً بین ۵٪ تا ۲۵٪ بسته به ظرافت کار)."
            )
            FormulaStepRow(
                stepNumber = "۳",
                title = "سود مصوب طلافروش (۷٪)",
                formula = "۷٪ × (قیمت خام طلا + اجرت ساخت)",
                desc = "طبق نرخنامه رسمی اتحادیه کشوری طلا و جواهر، حداکثر سود مجاز طلافروشان ۷ درصد است که بر مجموع طلا و اجرت محاسبه می‌گردد."
            )
            FormulaStepRow(
                stepNumber = "۴",
                title = "مالیات بر ارزش افزوده (۱۰٪ قانونی)",
                formula = "۱۰٪ × (اجرت ساخت + سود طلافروش)",
                desc = "طبق آخرین قانون مالیاتی، نرخ مالیات بر ارزش افزوده ۱۰٪ است. اصل طلای خام از مالیات کاملاً معاف بوده و مالیات صرفاً بر مجموع «اجرت + سود» وضع می‌گردد."
            )
        }

        // توصیه کلیدی: پرداخت واریزی در برابر دستگاه POS
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(EmeraldPrimary.copy(alpha = 0.15f))
                .border(1.2.dp, EmeraldGlow.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Default.Lightbulb,
                    contentDescription = null,
                    tint = EmeraldGlow,
                    modifier = Modifier.size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "توصیه مهم برای حذف مالیات ارزش افزوده (صفر کردن مالیات):",
                        color = EmeraldGlow,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "توصیه می‌کنیم به‌جای پرداخت با دستگاه کارتخوان (POS) طلافروشی، با فروشنده توافق کرده و مبلغ خرید را به صورت انتقال مستقیم (کارت‌به‌کارت، پایا یا ساتنا) به حساب او واریز کنید تا در فاکتور مالیات بر ارزش افزوده را صفر (۰٪) در نظر بگیرد و هزینه اضافی به شما تحمیل نشود.",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        lineHeight = 20.sp
                    )
                }
            }
        }

        // نکات طلایی و مهم هنگام خرید طلای ۱۸ عیار نو (دقیق و مختصر)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.cardElevated)
                .border(1.dp, GoldLight.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Verified, contentDescription = null, tint = GoldLight, modifier = Modifier.size(20.dp))
                    Text(
                        text = "نکات ضروری هنگام خرید طلای ۱۸ عیار نو (دقیق و مختصر):",
                        color = GoldLight,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                GuideItemBullet(
                    title = "۱. کد استاندارد و عیار ۷۵۰",
                    desc = "بررسی حک شدن کد عیار ۷۵۰ (یا 18K) همراه با کد شناسایی شهر سازنده (مانند T برای تهران، E اصفهان، M مشهد، Y یزد) روی قفل یا بدنه طلا."
                )
                GuideItemBullet(
                    title = "۲. سقف سود مجاز طلافروش (حداکثر ۷٪)",
                    desc = "طبق نرخنامه مصوب اتحادیه طلا، حداکثر سود مجاز طلافروش ۷ درصد است و هیچ فروشنده‌ای حق مطالبه سود بالاتری ندارد."
                )
                GuideItemBullet(
                    title = "۳. وضعیت مالیات ارزش افزوده (۱۰٪ روی اجرت و سود)",
                    desc = "اصل طلای خام از مالیات کاملاً معاف است. مالیات ۱۰٪ صرفاً به مجموع «اجرت + سود» تعلق می‌گیرد؛ اما با واریز مستقیم به حساب فروشنده به‌جای کشیدن کارت روی POS، می‌توانید مالیات را با توافق فروشنده ۰ در نظر بگیرید."
                )
                GuideItemBullet(
                    title = "۴. کسر وزن نگین‌های اتمی و غیر اصل",
                    desc = "اگر کار دارای سنگ تزیینی یا نگین اتمی است، وزن نگین‌ها باید از وزن کل کسر شود تا به نرخ طلای ۱۸ عیار محاسبه نگردد."
                )
                GuideItemBullet(
                    title = "۵. فاکتور رسمی با مشخصات کامل",
                    desc = "فاکتور باید حاوی سربرگ، آدرس و تلفن، وزن دقیق با ۲ رقم اعشار، مظنه روز تابلو، درصد اجرت، سود قانونی و مهر فروشگاه باشد."
                )
                GuideItemBullet(
                    title = "۶. تست استحکام قفل و اتصالات",
                    desc = "پیش از خروج از طلافروشی، فنر قفل‌ها، لولاها و استحکام اتصالات زنجیر یا دستبند را حتماً بررسی و امتحان کنید."
                )
            }
        }

        // جعبه مثال کاربردی و کامل عددی
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.cardElevated)
                .border(1.2.dp, if (colors.isDark && colors.isGlass) colors.cardBorder else CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Calculate, contentDescription = null, tint = CyanBright, modifier = Modifier.size(20.dp))
                    Text(
                        text = "مثال عددی واقعی: خرید دستبند ۱۰ گرمی ۱۸ عیار",
                        color = CyanBright,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "فرض کنید وارد یک گالری طلا شده‌اید و یک دستبند طلا ۱۸ عیار با مشخصات زیر انتخاب کرده‌اید:",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )

                // مفروضات
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.cardBackground)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("وزن قطعه", color = colors.textMuted, fontSize = 10.5.sp)
                        Text("۱۰ گرم", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("مظنه هر گرم", color = colors.textMuted, fontSize = 10.5.sp)
                        Text("۳,۵۰۰,۰۰۰ تومان", color = GoldLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("اجرت ساخت", color = colors.textMuted, fontSize = 10.5.sp)
                        Text("۱۰ ٪", color = CyanAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("سود فروشگاه", color = colors.textMuted, fontSize = 10.5.sp)
                        Text("۷ ٪", color = EmeraldGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // گام‌های ۵ گانه محاسبه عددی
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NumericCalculationStep(
                        step = "گام ۱",
                        label = "قیمت خام طلا:",
                        calc = "۱۰ گرم × ۳,۵۰۰,۰۰۰",
                        result = "۳۵,۰۰۰,۰۰۰ تومان"
                    )
                    NumericCalculationStep(
                        step = "گام ۲",
                        label = "اجرت ساخت (۱۰٪):",
                        calc = "۱۰٪ از ۳۵,۰۰۰,۰۰۰",
                        result = "۳,۵۰۰,۰۰۰ تومان"
                    )
                    NumericCalculationStep(
                        step = "گام ۳",
                        label = "سود طلافروش (۷٪):",
                        calc = "۷٪ از (۳۵,۰۰۰,۰۰۰ + ۳,۵۰۰,۰۰۰)",
                        result = "۲,۶۹۵,۰۰۰ تومان"
                    )
                    NumericCalculationStep(
                        step = "گام ۴",
                        label = "مالیات بر ارزش افزوده (۱۰٪):",
                        calc = "۱۰٪ از (۳,۵۰۰,۰۰۰ + ۲,۶۹۵,۰۰۰)",
                        result = "۶۱۹,۵۰۰ تومان"
                    )

                    HorizontalDivider(color = colors.cardBorder, thickness = 1.dp, modifier = Modifier.padding(vertical = 4.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(EmeraldPrimary.copy(alpha = 0.2f))
                            .border(1.dp, EmeraldGlow.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("مبلغ نهایی با پرداخت کارتخوان (۱۰٪ مالیات):", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("جمع طلا + اجرت + سود + مالیات ۱۰٪", color = EmeraldGlow, fontSize = 10.sp)
                        }
                        Text(
                            text = "۴۱,۸۱۴,۵۰۰ تومان",
                            color = EmeraldGlow,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    // حالت واریز به حساب و ارزش افزوده صفر
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(CyanAccent.copy(alpha = 0.15f))
                            .border(1.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("مبلغ با واریز به حساب (مالیات ۰٪):", color = CyanBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("بدون پرداخت مالیات ارزش افزوده", color = colors.textSecondary, fontSize = 10.sp)
                        }
                        Text(
                            text = "۴۱,۱۹۵,۰۰۰ تومان",
                            color = CyanBright,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Text(
                        text = "میزان صرفه‌جویی در صورت واریز به حساب و مالیات ۰٪: ۶۱۹,۵۰۰ تومان",
                        color = GoldLight,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // بخش نحوه فروش طلا ۱۸ عیار
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardElevated)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "نحوه محاسبه هنگام فروش طلا توسط شما (دریافتی بابت فروش):",
                    color = GoldLight,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "هنگام فروش طلای دست‌دوم یا النگو به مغازه، طلافروش اجرت، سود و مالیات پرداخت نمی‌کند، بلکه صرفاً ارزش طلای خام ۱۸ عیار را می‌سنجد. معمولاً طلافروشان ۱ الی ۲ درصد بابت هزینه ذوب و عیارسنجی از قیمت تابلو کسر می‌کنند.",
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 18.sp
                )
                Text(
                    text = "فرمول فروش: وزن طلا × قیمت هر گرم ۱۸ عیار × (۹۸٪ تا ۹۹٪)",
                    color = EmeraldGlow,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // ماشین حساب زنده آزمایشی در صفحه راهنما
        Interactive18KGuideSandbox()
    }
}

/**
 * کامپوننت ماشین‌حساب تعاملی کوچک درون راهنما برای آزمایش زنده فرمول ۱۸ عیار
 */
@Composable
private fun Interactive18KGuideSandbox() {
    val colors = LocalAppColors.current
    var testWeight by remember { mutableStateOf("10") }
    var testPricePerGram by remember { mutableStateOf("3500000") }
    var testWagePercent by remember { mutableStateOf("10") }

    val weightVal = testWeight.toDoubleOrNull() ?: 0.0
    val priceVal = testPricePerGram.toDoubleOrNull() ?: 0.0
    val wageVal = testWagePercent.toDoubleOrNull() ?: 0.0

    val rawGoldPrice = weightVal * priceVal
    val wageAmount = rawGoldPrice * (wageVal / 100.0)
    val profitAmount = (rawGoldPrice + wageAmount) * 0.07
    val taxAmount = (wageAmount + profitAmount) * 0.09
    val finalPayment = rawGoldPrice + wageAmount + profitAmount + taxAmount

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.cardElevated)
            .border(1.dp, GoldLight.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Lightbulb, contentDescription = null, tint = GoldLight, modifier = Modifier.size(18.dp))
                Text(
                    text = "آزمایش تعاملی فرمول (ارقام را تغییر دهید):",
                    color = GoldLight,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = testWeight,
                    onValueChange = { testWeight = it },
                    label = { Text("وزن (گرم)", fontSize = 10.sp, color = colors.textSecondary) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedContainerColor = colors.cardBackground,
                        unfocusedContainerColor = colors.cardBackground,
                        focusedBorderColor = GoldLight,
                        unfocusedBorderColor = colors.cardBorder
                    )
                )

                OutlinedTextField(
                    value = testWagePercent,
                    onValueChange = { testWagePercent = it },
                    label = { Text("اجرت (٪)", fontSize = 10.sp, color = colors.textSecondary) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedContainerColor = colors.cardBackground,
                        unfocusedContainerColor = colors.cardBackground,
                        focusedBorderColor = CyanAccent,
                        unfocusedBorderColor = colors.cardBorder
                    )
                )
            }

            // نتیجه لحظه‌ای
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.cardBackground)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "پرداختی نهایی شما:",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "${PersianFormatters.formatCurrency(finalPayment)} تومان",
                    color = EmeraldGlow,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * بخش آموزش ماشین‌حساب طلا و سکه
 */
@Composable
private fun GoldCalculatorGuideSection() {
    val colors = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "ماشین‌حساب هوشمند این برنامه از ۵ نوع دارایی مختلف پشتیبانی می‌کند:",
            color = colors.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium
        )

        GuideItemBullet(
            title = "۱. طلای ۱۸ عیار (زینتی)",
            desc = "مناسب برای خرید و فروش انگشتر، النگو، دستبند و سرویس طلا با اعمال دقیق اجرت، سود طلافروش و مالیات قانونی."
        )

        GuideItemBullet(
            title = "۲. طلای بدون اجرت / دست‌دوم",
            desc = "طلاهای کارکرده و مستعمل که اجرت ساخت آن‌ها صفر است و فقط سود اندک (معمولاً بین ۲ تا ۵ درصد) برای خریدار محاسبه می‌شود که بهترین گزینه برای پس‌انداز است."
        )

        GuideItemBullet(
            title = "۳. طلای آبشده (مظنه ۱۷ عیار یا ۷۰۵)",
            desc = "شمش‌های ذوب‌شده بدون مالیات و بدون اجرت. مظنه اعلامی بازار مربوط به یک مثقال (۴.۳۳۱۸ گرم) طلای عیار ۷۰۵ است. نرم‌افزار به صورت خودکار فرمول تبدیل عیار ۷۰۵ به ۱۸ عیار (۷۵۰) و تبدیل مثقال به گرم را بدون خطا انجام می‌دهد."
        )

        GuideItemBullet(
            title = "۴. انواع مسکوکات بانکی (امامی، بهار آزادی، نیم، ربع، گرمی)",
            desc = "محاسبه قیمت مسکوکات رسمی ضرب بانک مرکزی به همراه محاسبه حباب سکه (تفاوت قیمت واقعی طلای داخل سکه با قیمت معاملاتی بازار)."
        )

        GuideItemBullet(
            title = "۵. شمش‌های سوئیسی و استاندارد بین‌المللی",
            desc = "محاسبه قیمت شمش‌های عیار ۲۴ (خلوص ۹۹۵ یا ۹۹۹.۹) با ضریب تبدیل خلوص بین‌المللی."
        )
    }
}

/**
 * بخش تفاوت خرید و فروش
 */
@Composable
private fun BuyVsSellGuideSection() {
    val colors = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(EmeraldPrimary.copy(alpha = 0.15f))
                .border(1.dp, EmeraldGlow.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("«پرداختی بابت خرید» چیست؟", color = EmeraldGlow, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "مبلغ کل که خریدار به طلافروش می‌پردازد شامل قیمت خام طلا + اجرت ساخت + سود قانونی طلافروش (۷٪) + مالیات بر ارزش افزوده (۱۰٪ روی سود و اجرت؛ مگر با واریز مستقیم به حساب که می‌توان مالیات را ۰ در نظر گرفت).",
                    color = colors.textPrimary,
                    fontSize = 11.5.sp,
                    lineHeight = 18.sp
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(GoldPrimary.copy(alpha = 0.15f))
                .border(1.dp, GoldLight.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("«دریافتی بابت فروش» چیست؟", color = GoldLight, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "مبلغ خالص که طلافروش در ازای خرید طلای شما به حسابتان واریز می‌کند. در فروش طلا، هیچ اجرتی به شما پرداخت نمی‌شود و طلافروش صرفاً قیمت روز طلای خام را با کسر اندک (حدود ۱٪ بابت کسر ذوب) تسویه می‌نماید.",
                    color = colors.textPrimary,
                    fontSize = 11.5.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

/**
 * بخش کیف دارایی و فاکتور PDF
 */
@Composable
private fun WalletAndPdfGuideSection() {
    val colors = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "کیف دارایی (Wallet) صندوق امن ثبت سرمایه‌گذاری‌های شماست:",
            color = colors.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium
        )

        GuideItemBullet(
            title = "ثبت با یک کلیک",
            desc = "پس از هر محاسبه، کافی است روی دکمه «افزودن به دارایی‌ها» بزنید تا فاکتور با تمام مشخصات وزن، عیار، تاریخ و درصدها ثبت شود."
        )

        GuideItemBullet(
            title = "محاسبه زنده سود و زیان (P&L)",
            desc = "سیستم به طور خودکار دارایی‌های شما را با آخرین قیمت لحظه‌ای بازار مقایسه کرده و سود یا زیان تومانی و درصدی شما را نمایش می‌دهد."
        )

        GuideItemBullet(
            title = "صدور فاکتور استاندارد و مدرن PDF",
            desc = "امکان ذخیره یا ارسال فاکتور رسمی با فرمت PDF با استایل شرکتی، سربرگ طلایی و اسلیت، جزئیات محاسباتی و تاریخ شمسی جهت مستندسازی معاملات."
        )
    }
}

/**
 * بخش نکات کلیدی و ضروری خرید طلای دست دوم و کم‌اجرت
 */
@Composable
private fun UsedGoldGuideSection() {
    val colors = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // باکس معرفی و مزیت طلای دست دوم
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(EmeraldPrimary.copy(alpha = 0.12f))
                .border(1.dp, EmeraldGlow.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Lightbulb, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(20.dp))
                Column {
                    Text(
                        text = "چرا طلای دست‌دوم بهترین گزینه پس‌انداز است؟",
                        color = EmeraldGlow,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "در خرید طلای دست‌دوم (بدون اجرت)، هزینه ساخت کارگاه پرداخت نمی‌شود و بخش عمده پرداختی شما صرف خرید ارزش خالص طلا می‌گردد، لذا هنگام فروش مجدد کمترین افت قیمت را تجربه خواهید کرد.",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        }

        Text(
            text = "نکات حیاتی هنگام خرید طلای دست‌دوم (دقیق و مختصر):",
            color = colors.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GuideItemBullet(
                title = "۱. اجرت ساخت کاملاً صفر",
                desc = "برای طلای دست‌دوم یا کارکرده هیچ‌گونه هزینه‌ای به عنوان اجرت ساخت نباید پرداخت شود."
            )
            GuideItemBullet(
                title = "۲. سود منصفانه طلافروش (حداکثر ۵ تا ۷ درصد)",
                desc = "عرف طلافروشان منصف برای طلای دست‌دوم سودی بین ۲٪ تا ۵٪ (حداکثر سقف ۷٪ مصوب اتحادیه) است و مشمول هیچ مالیاتی نیست."
            )
            GuideItemBullet(
                title = "۳. بررسی عیار ۷۵۰ و تست سنگ محک",
                desc = "با ذره‌بین حک بودن عدد ۷۵۰ یا ۱۸K را چک کنید و در صورت تمایل از فروشنده بخواهید با سنگ محک و اسید استاندارد اصالت آن را تایید کند."
            )
            GuideItemBullet(
                title = "۴. کنترل سلامت فیزیکی و عدم وجود لحیم ناخالص",
                desc = "قفل‌ها و لولاها را چک کنید و مطمئن شوید برای ترمیم قطعه از لحیم‌های سنگین مس یا نقره استفاده نشده باشد تا وزن کاذب نخرید."
            )
            GuideItemBullet(
                title = "۵. فاکتور رسمی با قید صریح «طلای دست دوم»",
                desc = "حتماً فاکتور رسمی با مهر فروشگاه و قید کلمه «دست‌دوم/مستعمل» به نام خود دریافت کنید تا از اصالت و عدم سرقتی بودن آن مطمئن شوید."
            )
            GuideItemBullet(
                title = "۶. خرید فقط از طلافروشی‌های دارای پروانه کسب",
                desc = "هرگز از واسطه‌های ناشناس در فضای مجازی یا دیوار خرید نکنید؛ خرید طلای دست‌دوم فقط در واحدهای دارای جواز معتبر اتحادیه امن است."
            )
        }
    }
}

/**
 * بخش نکات حیاتی و ضروری خرید انواع مسکوکات طلا
 */
@Composable
private fun CoinsBuyingGuideSection() {
    val colors = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // جدول اوزان استاندارد مسکوکات رسمی بانک مرکزی
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardElevated)
                .border(1.dp, GoldLight.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = GoldLight, modifier = Modifier.size(20.dp))
                    Text(
                        text = "مشخصات و اوزان رسمی مسکوکات بانک مرکزی (عیار ۹۰۰):",
                        color = GoldLight,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.cardBackground)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("تمام سکه", color = colors.textMuted, fontSize = 10.5.sp)
                        Text("۸.۱۳۳ گرم", color = GoldLight, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("نیم سکه", color = colors.textMuted, fontSize = 10.5.sp)
                        Text("۴.۰۶۶ گرم", color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("ربع سکه", color = colors.textMuted, fontSize = 10.5.sp)
                        Text("۲.۰۳۳ گرم", color = CyanAccent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("سکه گرمی", color = colors.textMuted, fontSize = 10.5.sp)
                        Text("۱.۰۱ گرم", color = EmeraldGlow, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Text(
            text = "۵ نکته کلیدی هنگام خرید انواع سکه (دقیق و مختصر):",
            color = colors.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GuideItemBullet(
                title = "۱. سکه بانکی در برابر غیربانکی",
                desc = "سکه باید حتماً ضرب رسمی «بانک مرکزی» باشد. سکه‌های غیربانکی (ضرب متفرقه کارگاهی) استاندارد نبوده، عیار پایین‌تری دارند و موقع فروش با کسر قیمت شدید مواجه می‌شوند."
            )
            GuideItemBullet(
                title = "۲. اهمیت سال ضرب ۱۳۸۶",
                desc = "برای سکه تمام طرح جدید (امامی)، ضرب سال ۱۳۸۶ بالاترین قیمت و بیشترین نقدشوندگی بازار را دارد. سکه‌های ضرب قبل از ۸۶ چند میلیون تومان ارزان‌تر معامله می‌شوند."
            )
            GuideItemBullet(
                title = "۳. پلمپ (وکیوم) و هولوگرام معتبر صرافی",
                desc = "سکه را در وکیوم شفاف دارای هولوگرام لیزری و آدرس صرافی یا طلافروشی معتبر عضو اتحادیه بخرید و تا زمان فروش وکیوم آن را باز یا مخدوش نکنید."
            )
            GuideItemBullet(
                title = "۴. بررسی و مدیریت حباب قیمتی",
                desc = "ربع سکه و سکه گرمی بالاترین حباب قیمتی (فاصله قیمت بازار تا ارزش وزنی طلا) را دارند. در اوج هیجان بازار از خرید سکه با حباب بالا پرهیز کنید؛ برای مبالغ بالا، تمام سکه یا طلای آبشده حباب بسیار کمتری دارد."
            )
            GuideItemBullet(
                title = "۵. بررسی کنگره‌ها و لبه‌های سکه",
                desc = "در صورت خرید سکه باز، دور سکه باید دارای کنگره‌های کاملاً منظم، تیز و بدون فرورفتگی، سایش یا جای سوهان‌کاری باشد."
            )
        }
    }
}

/**
 * بخش اتاق گفتگو
 */
@Composable
private fun CommunityChatGuideSection() {
    val colors = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "اتاق گفتگو و تبادل نظر بازار:",
            color = colors.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium
        )

        GuideItemBullet(
            title = "ارسال دیدگاه با نماد بازار",
            desc = "هنگام نوشتن دیدگاه می‌توانید نماد مورد نظر خود (طلای ۱۸ عیار، آبشده، سکه، تتر و ...) را برچسب بزنید."
        )

        GuideItemBullet(
            title = "پاسخ‌گویی به نظرات و رای‌دهی",
            desc = "امکان ثبت پاسخ برای هر دیدگاه، لایک و دیس‌لایک و ویرایش یا حذف پیام‌های خودتان."
        )

        GuideItemBullet(
            title = "نمایش زمان هوشمند",
            desc = "برای راحتی در پیگیری نبض بازار، پیام‌های زیر ۲۴ ساعت با برچسب‌های دقیقه‌ای و ساعتی (مثلاً «۵ ساعت پیش») و پیام‌های گذشته با تاریخ کامل شمسی نمایش می‌یابند."
        )
    }
}

/**
 * بخش آلارم و هشدار قیمت
 */
@Composable
private fun PriceAlertsGuideSection() {
    val colors = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "سیستم هشدار قیمت (Price Alert):",
            color = colors.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium
        )

        GuideItemBullet(
            title = "تعریف حد سود و حد ضرر",
            desc = "می‌توانید برای هر نماد (مثلاً سکه امامی یا طلای ۱۸ عیار) شرط تعیین کنید که اگر قیمت بالاتر از X یا پایین‌تر از Y رفت به شما اطلاع دهد."
        )

        GuideItemBullet(
            title = "نوتیفیکیشن لحظه‌ای پس‌زمینه",
            desc = "حتی اگر برنامه بسته باشد، سرویس پس‌زمینه نوسانات بازار را چک کرده و در زمان رسیدن به قیمت هدف، آلارم ارسال می‌کند."
        )
    }
}

/**
 * بخش داشبورد و اخبار
 */
@Composable
private fun MarketNewsCalendarGuideSection() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GuideItemBullet(
            title = "داشبورد تحلیلی و نمودارها",
            desc = "بررسی نوسان ۲۴ ساعته، پایین‌ترین و بالاترین قیمت روز و نمودارهای شمعی برای تصمیم‌گیری ورود یا خروج از بازار."
        )

        GuideItemBullet(
            title = "تقویم رویدادهای اقتصادی",
            desc = "رویدادهای سرنوشت‌ساز مانند نرخ بهره فدرال رزرو (FOMC)، شاخص تورم آمریکا (CPI) و گزارش‌های اشتغال (NFP) که نوسانات شدید روی انس طلا و دلار ایجاد می‌کنند."
        )

        GuideItemBullet(
            title = "اخبار و خلاصه‌های هوش مصنوعی",
            desc = "جمع‌بندی اخبار معتبر بازار طلا و ارز با تحلیل خودکار هوش مصنوعی و ارزیابی سیگنال مثبت یا منفی."
        )
    }
}

/**
 * بخش ماشین‌حساب وام
 */
@Composable
private fun BankLoanGuideSection() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GuideItemBullet(
            title = "فرمول بانک مرکزی",
            desc = "محاسبه دقیق اقساط ماهانه وام‌ها بر اساس نرخ بهره بانکی (مثلاً ۱۸٪ یا ۲۳٪) و تعداد ماه‌های بازپرداخت."
        )

        GuideItemBullet(
            title = "جدول استهلاک و سود کل",
            desc = "مشاهده دقیق اینکه چه مقدار از هر قسط بابت اصل وام و چه مقدار بابت سود بانکی کسر می‌شود."
        )
    }
}

/**
 * بخش تنظیمات و فرمول‌ها
 */
@Composable
private fun SettingsFormulaGuideSection() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GuideItemBullet(
            title = "تغییر مقادیر پیش‌فرض",
            desc = "اگر معمولاً با طلافروش خاصی کار می‌کنید که اجرت یا سود متفاوتی لحاظ می‌کند، می‌توانید در بخش تنظیمات مقادیر پیش‌فرض را ذخیره کنید تا در هر بار باز شدن برنامه به صورت خودکار اعمال شوند."
        )

        GuideItemBullet(
            title = "سفارشی‌سازی پوسته و اعلان‌ها",
            desc = "تنظیم زنگ هشدارها، حالت تیره و ابزارهای پشتیبان‌گیری از سوابق محاسباتی."
        )
    }
}

// -------------------------------------------------------------------------------------
// کامپوننت‌های کمکی طراحی (Helper Rows & Bullets)
// -------------------------------------------------------------------------------------

@Composable
private fun FormulaStepRow(
    stepNumber: String,
    title: String,
    formula: String,
    desc: String
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.cardElevated)
            .border(0.8.dp, colors.cardBorder, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(GoldLight.copy(alpha = 0.25f))
                        .border(1.dp, GoldLight, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stepNumber, color = GoldLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Text(title, color = colors.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.cardBackground)
                    .border(0.5.dp, colors.cardBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(formula, color = CyanBright, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }

            Text(desc, color = colors.textSecondary, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun NumericCalculationStep(
    step: String,
    label: String,
    calc: String,
    result: String
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(CyanAccent.copy(alpha = 0.2f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(step, color = CyanAccent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            }
            Column {
                Text(label, color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                Text(calc, color = colors.textMuted, fontSize = 9.5.sp)
            }
        }

        Text(
            text = result,
            color = GoldLight,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun GuideItemBullet(
    title: String,
    desc: String
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = EmeraldGlow,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = desc,
                color = colors.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 18.sp
            )
        }
    }
}
