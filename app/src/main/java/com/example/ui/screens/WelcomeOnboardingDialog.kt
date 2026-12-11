package com.example.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.CyanBright
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldGleam
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors

private const val PREFS_ONBOARDING = "app_onboarding_prefs"
private const val KEY_HAS_SEEN_WELCOME = "has_seen_welcome_screen_v5"

object WelcomePreferences {
    fun hasSeenWelcome(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_ONBOARDING, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_HAS_SEEN_WELCOME, false)
    }

    fun markWelcomeAsSeen(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_ONBOARDING, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_HAS_SEEN_WELCOME, true).apply()
    }
}

/**
 * صفحه خوش‌آمدگویی و معرفی اپلیکیشن زرنگر برای کاربران جدید (نمایش فقط یک‌بار)
 */
@Composable
fun WelcomeOnboardingDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isVisible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isVisible = true
    }

    val alphaAnim by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(350),
        label = "welcome_fade"
    )

    val handleStart = {
        WelcomePreferences.markWelcomeAsSeen(context)
        onDismiss()
    }

    BackHandler(enabled = true) {
        handleStart()
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        val colors = LocalAppColors.current

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = alphaAnim },
            containerColor = colors.background,
            contentWindowInsets = WindowInsets.systemBars,
            bottomBar = {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.cardBackground,
                    shadowElevation = 14.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        HorizontalDivider(
                            color = colors.cardBorder.copy(alpha = 0.5f),
                            thickness = 0.8.dp,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )

                        Button(
                            onClick = handleStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .shadow(
                                    elevation = 6.dp,
                                    shape = RoundedCornerShape(14.dp),
                                    ambientColor = EmeraldGlow.copy(alpha = 0.35f),
                                    spotColor = EmeraldPrimary.copy(alpha = 0.55f)
                                ),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent
                            ),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(
                                                EmeraldDark,
                                                EmeraldPrimary,
                                                EmeraldGlow
                                            )
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "شروع کار با برنامه",
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "نسخه جامع و به‌روز  - همیشه پرسود و سبز باشید",
                            fontSize = 10.5.sp,
                            color = colors.textMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(10.dp))

                // Zarnegar Official App Icon with glowing gold border
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(56.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(16.dp),
                            ambientColor = GoldPrimary.copy(alpha = 0.35f),
                            spotColor = GoldLight.copy(alpha = 0.55f)
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardElevated)
                        .border(
                            width = 1.5.dp,
                            brush = Brush.linearGradient(
                                listOf(GoldGleam, GoldLight, GoldPrimary)
                            ),
                            shape = RoundedCornerShape(16.dp)
                        )
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.custom_app_icon),
                        contentDescription = "زرنگر",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(16.dp)),
                        contentScale = ContentScale.Crop
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Welcome Title
                Text(
                    text = "به دستیار هوشمند بازار طلا زرنگر خوش آمدید",
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    lineHeight = 24.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "دقیق‌ترین، جامع‌ترین و سریع‌ترین ابزار محاسبه، رصد قیمت و تحلیل و اخبار بازار طلا و سکه کشور در دستان شماست.",
                    fontSize = 12.sp,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Highlight features cards (Compact spacing)
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // --- بخش ویژگی‌ها و امکانات جدید ---
                    WelcomeFeatureItem(
                        icon = Icons.Default.Storefront,
                        iconColor = GoldPrimary,
                        title = "حالت اختصاصی طلافروشی و صدور فاکتور رسمی",
                        description = "امکان فعال‌سازی مشخصات و لوگوی گالری طلا، صدور فاکتور مشتری با محاسبه هوشمند سود و مالیات و بایگانی پیشرفته فاکتورها.",
                        colors = colors,
                        isNew = true
                    )

                    WelcomeFeatureItem(
                        icon = Icons.Default.Scale,
                        iconColor = EmeraldGlow,
                        title = "ترازنامه وزنی طلا و محاسبه سود و زیان",
                        description = "ترازنامه دقیق وزنی طلای آبشده و ۷۵۰، مقیاس‌بندی خودکار ارقام (Dynamic Scaling) و محاسبه لحظه‌ای سود و زیان وزنی و ریالی معاملات.",
                        colors = colors,
                        isNew = true
                    )

                    WelcomeFeatureItem(
                        icon = Icons.Default.PictureAsPdf,
                        iconColor = CyanBright,
                        title = "خروجی‌های حرفه‌ای PDF و چاپ فاکتور",
                        description = "تولید سند استاندارد و شکیل PDF از فاکتورها و محاسبات، ذخیره اسناد در حافظه دستگاه، اشتراک‌گذاری در پیام‌رسان‌ها و چاپ مستقیم فاکتور.",
                        colors = colors,
                        isNew = true
                    )

                    WelcomeFeatureItem(
                        icon = Icons.Default.Widgets,
                        iconColor = Color(0xFFF59E0B),
                        title = "ویجت‌های هوشمند و زنده صفحه اصلی (Widgets)",
                        description = "پایش آنی و سریع مظنه آبشده، طلای ۱۸ عیار، دلار و یورو بر روی صفحه اصلی گوشی بدون نیاز به ورود به برنامه با به‌روزرسانی منظم.",
                        colors = colors,
                        isNew = true
                    )

                    // --- سایر امکانات کاربردی ---
                    WelcomeFeatureItem(
                        icon = Icons.Default.Calculate,
                        iconColor = GoldPrimary,
                        title = "محاسبه‌گر دقیق و هوشمند خرید و فروش",
                        description = "محاسبه فوری قیمت نهایی طلا، اجرت ساخت، سود فروشگاه براساس فرمول استاندارد اتحادیه.",
                        colors = colors
                    )

                    WelcomeFeatureItem(
                        icon = Icons.Default.ShowChart,
                        iconColor = CyanBright,
                        title = "قیمت لحظه‌ای و تیکر زنده بازار",
                        description = "استعلام خودکار و بروز انواع طلای ۱۸ و ۲۴ عیار، آبشده، سکه امامی، بهار، نیم، ربع و ارزهای معتبر.",
                        colors = colors
                    )

                    WelcomeFeatureItem(
                        icon = Icons.Default.AccountBalance,
                        iconColor = GoldLight,
                        title = "شفافیت در منابع رسمی استعلام قیمت‌ها",
                        description = "منبع قیمت‌های دسته‌بندی طلا و سکه مستقیماً از «اتحادیه طلا و جواهر تهران» و نرخ تتر (USDT) به صورت لحظه‌ای از «صرافی نوبیتکس» دریافت می‌شود.",
                        colors = colors
                    )

                    WelcomeFeatureItem(
                        icon = Icons.Default.Newspaper,
                        iconColor = Color(0xFFF59E0B),
                        title = "اخبار اقتصادی و شخصیت‌های بازار",
                        description = "پوشش موثق و فوری رویدادهای اقتصادی، تحلیل اثرگذاری اخبار طلا و نظرات و مواضع چهره‌ها و شخصیت‌های کلیدی.",
                        colors = colors
                    )

                    WelcomeFeatureItem(
                        icon = Icons.Default.AutoAwesome,
                        iconColor = CyanBright,
                        title = "تحلیل‌های هوشمند بازار و یادگیری",
                        description = "بینش‌های هوش مصنوعی، ارزیابی روندهای صعودی/نزولی، سطوح حمایت و مقاومت و ایده‌های آموزشی بازار.",
                        colors = colors
                    )

                    WelcomeFeatureItem(
                        icon = Icons.Default.DateRange,
                        iconColor = EmeraldGlow,
                        title = "تقویم رویدادهای اقتصادی",
                        description = "گاه‌شمار جلسات فدرال رزرو، شاخص‌های تورم و نرخ بهره جهانی و رویدادهای تأثیرگذار بر انس طلا و بازار داخلی.",
                        colors = colors
                    )

                    WelcomeFeatureItem(
                        icon = Icons.Default.DarkMode,
                        iconColor = Color(0xFF818CF8),
                        title = "پوسته تاریک و روشن (Dark / Light)",
                        description = "طراحی لوکس ابسیدین و زرین در حالت شب (Dark) و تم شفاف و ملایم روز (Light) با قابلیت تغییر لحظه‌ای.",
                        colors = colors
                    )

                    WelcomeFeatureItem(
                        icon = Icons.Default.AccountBalanceWallet,
                        iconColor = EmeraldPrimary,
                        title = "کیف دارایی طلا و محاسبه حباب",
                        description = "ثبت دارایی‌ها، محاسبه سود/زیان لحظه‌ای سرمایه‌گذاری و تفکیک دقیق حباب انواع مسکوکات طلا.",
                        colors = colors
                    )

                    WelcomeFeatureItem(
                        icon = Icons.Default.VerifiedUser,
                        iconColor = GoldGleam,
                        title = "امن، آفلاین و بدون تبلیغات مزاحم",
                        description = "امکان استفاده کامل به صورت آفلاین بدون نیاز همیشگی به اینترنت با حداکثر حفظ حریم خصوصی.",
                        colors = colors
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun WelcomeFeatureItem(
    icon: ImageVector,
    iconColor: Color,
    title: String,
    description: String,
    colors: com.example.ui.theme.AppColors,
    isNew: Boolean = false
) {
    val borderColor = if (isNew) {
        GoldPrimary.copy(alpha = if (colors.isDark) 0.65f else 0.55f)
    } else {
        colors.cardBorder.copy(alpha = 0.5f)
    }

    val cardBg = if (isNew) {
        if (colors.isDark) {
            Color(0xFF1E1E24).copy(alpha = 0.85f)
        } else {
            Color(0xFFFFFDF7)
        }
    } else {
        colors.cardBackground.copy(alpha = 0.7f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .border(
                width = if (isNew) 1.2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconColor.copy(alpha = if (isNew) 0.16f else 0.12f))
                .border(
                    width = 1.dp,
                    color = iconColor.copy(alpha = if (isNew) 0.45f else 0.3f),
                    shape = RoundedCornerShape(8.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(17.dp)
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    lineHeight = 17.sp,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (isNew) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(GoldPrimary.copy(alpha = 0.18f))
                            .border(0.8.dp, GoldPrimary.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "جدید",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (colors.isDark) GoldLight else Color(0xFFB45309)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                fontSize = 11.sp,
                color = colors.textMuted,
                lineHeight = 16.sp
            )
        }
    }
}
