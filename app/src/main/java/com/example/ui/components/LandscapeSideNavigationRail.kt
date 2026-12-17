package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.NavigationTab
import com.example.data.util.SubscriptionManager
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.frostedGlassCard

/**
 * پنجره‌های میانبر مستقیم در منوی عمودی Landscape حالت فروشنده که تب مجزا در NavigationTab ندارند.
 */
enum class LandscapeRailActiveOverlay {
    CHEQUES,
    GOLD_BALANCE,
    SALES_REPORT,
    NEWS,
    HELP_GUIDE
}

/**
 * منوی عمودی سمت راست برای حالت افقی (Landscape) در تبلت و گوشی (با اسکرول داخلی).
 * شامل لوگوی برند «زرنگر»، منوی همبرگری با عملکرد کامل قبلی، و تب‌های اصلی ناوبری.
 */
@Composable
fun LandscapeSideNavigationRail(
    selectedTab: NavigationTab,
    onTabSelected: (NavigationTab) -> Unit,
    isSellerMode: Boolean,
    onNotificationClick: () -> Unit,
    onAvatarClick: () -> Unit,
    onMenuClick: () -> Unit,
    onNewsClick: (() -> Unit)? = null,
    onEconomicCalendarClick: (() -> Unit)? = null,
    onLearningIdeasClick: (() -> Unit)? = null,
    onChatClick: (() -> Unit)? = null,
    onOpenProfile: (() -> Unit)? = null,
    onOpenAlerts: (() -> Unit)? = null,
    onOpenMarketStatus: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    onOpenBankCalc: (() -> Unit)? = null,
    onOpenWallet: (() -> Unit)? = null,
    onOpenHelpGuide: (() -> Unit)? = null,
    onOpenContactUs: (() -> Unit)? = null,
    onOpenRating: (() -> Unit)? = null,
    activeOverlay: LandscapeRailActiveOverlay? = null,
    onOpenCheques: (() -> Unit)? = null,
    onOpenGoldBalance: (() -> Unit)? = null,
    onOpenSalesReport: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val railShape = remember { RoundedCornerShape(22.dp) }
    val scrollState = rememberScrollState()
    val isInvoiceExpired = SubscriptionManager.isSubscriptionExpired()
    val context = LocalContext.current

    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .width(92.dp)
            .testTag("landscape_side_nav_rail")
            .frostedGlassCard(
                colors = colors,
                shape = railShape,
                showCornerGoldGlow = colors.isHomeGlassLuxury
            )
            .padding(horizontal = 6.dp, vertical = 10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // لوگوی برند زرنگر و دکمه منوی همبرگری با همان عملکرد کامل
            ZarnegarBrandedLogoBadge()

            AppHamburgerMenuButton(
                onNotificationClick = onNotificationClick,
                onAvatarClick = onAvatarClick,
                onMenuClick = onMenuClick,
                onNewsClick = onNewsClick,
                onEconomicCalendarClick = onEconomicCalendarClick,
                onLearningIdeasClick = onLearningIdeasClick,
                onChatClick = onChatClick,
                onOpenProfile = onOpenProfile,
                onOpenAlerts = onOpenAlerts,
                onOpenMarketStatus = onOpenMarketStatus,
                onOpenSettings = onOpenSettings,
                onOpenBankCalc = onOpenBankCalc,
                onOpenWallet = onOpenWallet,
                onOpenHelpGuide = onOpenHelpGuide,
                onOpenContactUs = onOpenContactUs,
                onOpenRating = onOpenRating
            )

            HorizontalDivider(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                color = colors.cardBorder.copy(alpha = 0.55f)
            )

            // آیتم‌های منوی ناوبری با اسکرول عمودی داخلی برای سازگاری کامل با تبلت و گوشی افقی
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("landscape_side_nav_scroll_list")
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isSellerMode) {
                    // ۱. خانه
                    SideRailNavItem(
                        title = "خانه",
                        icon = Icons.Filled.Home,
                        selected = activeOverlay == null && selectedTab == NavigationTab.HOME,
                        tag = "side_nav_home",
                        onClick = { onTabSelected(NavigationTab.HOME) }
                    )

                    // ۲. فاکتورها
                    SideRailNavItem(
                        title = "فاکتورها",
                        icon = if (isInvoiceExpired) Icons.Filled.Lock else Icons.Default.ReceiptLong,
                        selected = if (isInvoiceExpired) false else (activeOverlay == null && selectedTab == NavigationTab.INVOICES),
                        isLocked = isInvoiceExpired,
                        tag = "side_nav_invoices",
                        onClick = {
                            if (isInvoiceExpired) {
                                Toast.makeText(context, SubscriptionManager.EXPIRED_MESSAGE, Toast.LENGTH_LONG).show()
                            } else {
                                onTabSelected(NavigationTab.INVOICES)
                            }
                        }
                    )

                    // ۳. مشتریان
                    SideRailNavItem(
                        title = "مشتریان",
                        icon = Icons.Filled.Person,
                        selected = activeOverlay == null && selectedTab == NavigationTab.CUSTOMERS,
                        tag = "side_nav_customers",
                        onClick = { onTabSelected(NavigationTab.CUSTOMERS) }
                    )

                    // ۴. انبار طلا
                    SideRailNavItem(
                        title = "انبار طلا",
                        icon = Icons.Filled.Inventory2,
                        selected = activeOverlay == null && selectedTab == NavigationTab.INVENTORY,
                        tag = "side_nav_inventory",
                        onClick = { onTabSelected(NavigationTab.INVENTORY) }
                    )

                    // ۵. چک‌ها
                    SideRailNavItem(
                        title = "چک‌ها",
                        icon = Icons.Filled.Payments,
                        selected = activeOverlay == LandscapeRailActiveOverlay.CHEQUES,
                        tag = "side_nav_cheques",
                        onClick = { onOpenCheques?.invoke() }
                    )

                    // ۶. ترازنامه
                    SideRailNavItem(
                        title = "ترازنامه",
                        icon = if (isInvoiceExpired) Icons.Filled.Lock else Icons.Filled.Balance,
                        selected = if (isInvoiceExpired) false else (activeOverlay == LandscapeRailActiveOverlay.GOLD_BALANCE),
                        isLocked = isInvoiceExpired,
                        tag = "side_nav_gold_balance",
                        onClick = {
                            if (isInvoiceExpired) {
                                Toast.makeText(context, SubscriptionManager.EXPIRED_MESSAGE, Toast.LENGTH_LONG).show()
                            } else {
                                onOpenGoldBalance?.invoke()
                            }
                        }
                    )

                    // ۷. آمار فروش
                    SideRailNavItem(
                        title = "آمار فروش",
                        icon = if (isInvoiceExpired) Icons.Filled.Lock else Icons.Filled.BarChart,
                        selected = if (isInvoiceExpired) false else (activeOverlay == LandscapeRailActiveOverlay.SALES_REPORT),
                        isLocked = isInvoiceExpired,
                        tag = "side_nav_sales_report",
                        onClick = {
                            if (isInvoiceExpired) {
                                Toast.makeText(context, SubscriptionManager.EXPIRED_MESSAGE, Toast.LENGTH_LONG).show()
                            } else {
                                onOpenSalesReport?.invoke()
                            }
                        }
                    )

                    // ۸. وضعیت بازار
                    SideRailNavItem(
                        title = "وضعیت بازار",
                        icon = Icons.Filled.Timeline,
                        selected = activeOverlay == null && selectedTab == NavigationTab.MARKET,
                        tag = "side_nav_market",
                        onClick = { onTabSelected(NavigationTab.MARKET) }
                    )

                    // ۹. اخبار بازار
                    SideRailNavItem(
                        title = "اخبار بازار",
                        icon = Icons.Filled.Newspaper,
                        selected = activeOverlay == LandscapeRailActiveOverlay.NEWS,
                        tag = "side_nav_news",
                        onClick = { onNewsClick?.invoke() }
                    )

                    // ۱۰. راهنما
                    SideRailNavItem(
                        title = "راهنما",
                        icon = Icons.Filled.MenuBook,
                        selected = activeOverlay == LandscapeRailActiveOverlay.HELP_GUIDE,
                        tag = "side_nav_help_guide",
                        onClick = { onOpenHelpGuide?.invoke() }
                    )

                    // ۱۱. تنظیمات
                    SideRailNavItem(
                        title = "تنظیمات",
                        icon = Icons.Filled.Settings,
                        selected = activeOverlay == null && selectedTab == NavigationTab.SETTINGS,
                        tag = "side_nav_settings",
                        onClick = { onTabSelected(NavigationTab.SETTINGS) }
                    )
                } else {
                    SideRailNavItem(
                        title = "خانه",
                        icon = Icons.Filled.Home,
                        selected = selectedTab == NavigationTab.HOME,
                        tag = "side_nav_home",
                        onClick = { onTabSelected(NavigationTab.HOME) }
                    )

                    SideRailNavItem(
                        title = "وضعیت بازار",
                        icon = Icons.Filled.Timeline,
                        selected = selectedTab == NavigationTab.MARKET,
                        tag = "side_nav_market",
                        onClick = { onTabSelected(NavigationTab.MARKET) }
                    )

                    SideRailNavItem(
                        title = "محاسبه‌گر",
                        icon = Icons.Filled.Calculate,
                        selected = selectedTab == NavigationTab.CALCULATOR,
                        tag = "side_nav_calculator",
                        onClick = { onTabSelected(NavigationTab.CALCULATOR) }
                    )

                    SideRailNavItem(
                        title = "کیف پول",
                        icon = Icons.Filled.AccountBalanceWallet,
                        selected = selectedTab == NavigationTab.WALLET,
                        tag = "side_nav_wallet",
                        onClick = { onTabSelected(NavigationTab.WALLET) }
                    )

                    SideRailNavItem(
                        title = "تنظیمات",
                        icon = Icons.Filled.Settings,
                        selected = selectedTab == NavigationTab.SETTINGS,
                        tag = "side_nav_settings",
                        onClick = { onTabSelected(NavigationTab.SETTINGS) }
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun SideRailNavItem(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    tag: String,
    isLocked: Boolean = false,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val pillShape = remember { RoundedCornerShape(14.dp) }
    val isActive = selected && !isLocked

    if (isActive) {
        val pillBgBrush = remember(colors.isGlass, colors.isDark) {
            if (colors.isGlass) {
                Brush.verticalGradient(
                    listOf(
                        Color(0x3500E5B8),
                        Color(0x1500E5B8)
                    )
                )
            } else if (colors.isDark) {
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF00E5B8).copy(alpha = 0.25f),
                        Color(0xFF047857).copy(alpha = 0.4f)
                    )
                )
            } else {
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF10B981).copy(alpha = 0.2f),
                        Color(0xFF047857).copy(alpha = 0.15f)
                    )
                )
            }
        }
        val pillBorderBrush = remember(colors.isGlass, colors.isDark) {
            if (colors.isGlass) {
                Brush.verticalGradient(
                    listOf(
                        Color(0xB500E5B8),
                        Color(0x4000E5B8)
                    )
                )
            } else if (colors.isDark) {
                SolidColor(EmeraldGlow.copy(alpha = 0.6f))
            } else {
                SolidColor(EmeraldPrimary)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag(tag)
                .semantics { this.selected = true }
                .clip(pillShape)
                .background(pillBgBrush)
                .border(
                    if (colors.isGlass) 1.2.dp else 1.dp,
                    pillBorderBrush,
                    pillShape
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = title,
                    color = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag(tag)
                .semantics { this.selected = false }
                .clip(pillShape)
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (isLocked) Color(0xFF64748B).copy(alpha = 0.6f) else colors.textSecondary,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = title,
                    color = if (isLocked) Color(0xFF64748B).copy(alpha = 0.6f) else colors.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
