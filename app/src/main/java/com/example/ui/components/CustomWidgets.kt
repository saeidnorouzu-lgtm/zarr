package com.example.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.data.util.StoreDetectionManager
import com.example.data.util.SubscriptionManager
import com.example.data.util.UserInitialsUtil
import androidx.compose.material.icons.filled.Lock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import com.example.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ContactMail
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarRate
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.MonetizationOn
import com.example.data.model.CoinType
import com.example.data.model.GoldType
import com.example.data.model.MarketIconType
import com.example.data.model.MarketItem
import com.example.data.model.NavigationTab
import com.example.ui.theme.BadgeGreenBg
import com.example.ui.theme.BadgeGreenBorder
import com.example.ui.theme.BadgeGreenText
import com.example.ui.theme.BadgePinkBg
import com.example.ui.theme.BadgePinkBorder
import com.example.ui.theme.BadgePinkText
import com.example.ui.theme.BadgePurpleBg
import com.example.ui.theme.BadgePurpleBorder
import com.example.ui.theme.BadgePurpleText
import com.example.ui.theme.BadgeTealBg
import com.example.ui.theme.BadgeTealBorder
import com.example.ui.theme.BadgeTealText
import com.example.ui.theme.BgCardDark
import com.example.ui.theme.BgCardElevated
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CardBorderHighlight
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldDark
import com.example.ui.theme.GoldGleam
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.InputBg
import com.example.ui.theme.InputBorder
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.frostedGlassCard
import com.example.ui.theme.glassBorderBrush
import com.example.ui.theme.glassCardBrush
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Modern Sleek Divider for Hamburger Menu Items
 */
@Composable
fun ModernMenuDivider(
    modifier: Modifier = Modifier,
    accentColor: Color = GoldLight
) {
    val lineBrush = remember(accentColor) {
        Brush.horizontalGradient(
            0.0f to Color.Transparent,
            0.12f to Color(0xFF1E3A52),
            0.5f to accentColor.copy(alpha = 0.65f),
            0.88f to Color(0xFF1E3A52),
            1.0f to Color.Transparent
        )
    }
    val glowBrush = remember(accentColor) {
        Brush.horizontalGradient(
            listOf(
                Color.Transparent,
                accentColor.copy(alpha = 0.95f),
                Color.Transparent
            )
        )
    }
    val glowShape = remember { RoundedCornerShape(1.dp) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.5.dp),
        contentAlignment = Alignment.Center
    ) {
        // Base sleek gradient line with soft glowing edges
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(lineBrush)
        )
        // Center luminous micro-glow accent bar
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(1.5.dp)
                .clip(glowShape)
                .background(glowBrush)
        )
    }
}

/**
 * Top Bar with User Avatar, Title, Notification Bell and Hamburger Menu
 */
@Composable
fun AppHamburgerMenuButton(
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
    userInitials: String? = null,
    modifier: Modifier = Modifier
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val resolvedInitials = if (userInitials != null) {
        userInitials
    } else {
        val prefs = remember { context.getSharedPreferences("prediction_user_prefs", Context.MODE_PRIVATE) }
        var localInitials by remember {
            val name = prefs.getString("pref_user_name", null)
            mutableStateOf(UserInitialsUtil.computeUserInitials(name))
        }
        DisposableEffect(prefs) {
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == "pref_user_name" || key == "pref_user_initials") {
                    val name = prefs.getString("pref_user_name", null)
                    localInitials = UserInitialsUtil.computeUserInitials(name)
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose {
                prefs.unregisterOnSharedPreferenceChangeListener(listener)
            }
        }
        localInitials
    }

    Box(modifier = modifier) {
        IconButton(
            onClick = { isMenuOpen = true },
            modifier = Modifier
                .size(36.dp)
                .testTag("hamburger_menu_button")
                .clip(CircleShape)
                .background(colors.cardElevated)
                .border(1.dp, colors.cardBorder, CircleShape)
        ) {
            Icon(
                imageVector = Icons.Default.Menu,
                contentDescription = "منوی اصلی",
                tint = colors.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }

        DropdownMenu(
            expanded = isMenuOpen,
            onDismissRequest = { isMenuOpen = false },
            modifier = Modifier
                .widthIn(min = 285.dp)
                .background(colors.cardBackground)
                .border(1.2.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                .padding(vertical = 4.dp)
        ) {
            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(EmeraldGlow.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AccountCircle, contentDescription = null, tint = if (colors.isDark) EmeraldGlow else Color(0xFF047857), modifier = Modifier.size(18.dp))
                        }
                        Text("پروفایل و اطلاعات کاربری ($resolvedInitials)", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                },
                onClick = {
                    isMenuOpen = false
                    onOpenProfile?.invoke() ?: onAvatarClick()
                }
            )

            ModernMenuDivider(accentColor = GoldLight)

            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(GoldLight.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.MenuBook, contentDescription = null, tint = GoldLight, modifier = Modifier.size(18.dp))
                        }
                        Text("راهنمای جامع و آموزش برنامه", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                },
                onClick = {
                    isMenuOpen = false
                    onOpenHelpGuide?.invoke()
                }
            )

            ModernMenuDivider(accentColor = EmeraldGlow)

            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(EmeraldGlow.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.DateRange, contentDescription = null, tint = if (colors.isDark) EmeraldGlow else Color(0xFF047857), modifier = Modifier.size(18.dp))
                        }
                        Text("تقویم رویدادهای اقتصادی", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                },
                onClick = {
                    isMenuOpen = false
                    onEconomicCalendarClick?.invoke()
                }
            )

            ModernMenuDivider(accentColor = GoldLight)

            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(GoldLight.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Lightbulb, contentDescription = null, tint = GoldLight, modifier = Modifier.size(18.dp))
                        }
                        Text("ایده‌های یادگیری و تحلیل بازار", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                },
                onClick = {
                    isMenuOpen = false
                    onLearningIdeasClick?.invoke()
                }
            )

            ModernMenuDivider(accentColor = GoldLight)

            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(GoldLight.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Newspaper, contentDescription = null, tint = GoldLight, modifier = Modifier.size(18.dp))
                        }
                        Text("اخبار و تحلیل‌های هوش مصنوعی بازار", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                },
                onClick = {
                    isMenuOpen = false
                    onNewsClick?.invoke()
                }
            )

            ModernMenuDivider(accentColor = CyanAccent)

            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(CyanAccent.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Forum, contentDescription = null, tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7), modifier = Modifier.size(18.dp))
                        }
                        Text("اتاق گفتگو و تبادل نظر بازار", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                },
                onClick = {
                    isMenuOpen = false
                    onChatClick?.invoke()
                }
            )

            ModernMenuDivider(accentColor = GoldLight)

            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(GoldLight.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = null, tint = GoldLight, modifier = Modifier.size(18.dp))
                        }
                        Text("مدیریت آلارم‌ها و هشدارهای قیمت", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                },
                onClick = {
                    isMenuOpen = false
                    onOpenAlerts?.invoke() ?: onNotificationClick()
                }
            )

            ModernMenuDivider(accentColor = EmeraldGlow)

            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(EmeraldGlow.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Timeline, contentDescription = null, tint = if (colors.isDark) EmeraldGlow else Color(0xFF047857), modifier = Modifier.size(18.dp))
                        }
                        Text("تحلیل وضعیت و داشبورد بازار", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                },
                onClick = {
                    isMenuOpen = false
                    onOpenMarketStatus?.invoke()
                }
            )

            ModernMenuDivider(accentColor = CyanAccent)

            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(CyanAccent.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Calculate, contentDescription = null, tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7), modifier = Modifier.size(18.dp))
                        }
                        Text("ماشین حساب وام و اقساط بانکی", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                },
                onClick = {
                    isMenuOpen = false
                    onOpenBankCalc?.invoke()
                }
            )

            ModernMenuDivider(accentColor = EmeraldGlow)

            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(EmeraldGlow.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = if (colors.isDark) EmeraldGlow else Color(0xFF047857), modifier = Modifier.size(18.dp))
                        }
                        Text("کیف دارایی و تاریخچه محاسبات", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                },
                onClick = {
                    isMenuOpen = false
                    onOpenWallet?.invoke()
                }
            )

            ModernMenuDivider(accentColor = EmeraldPrimary)

            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(EmeraldGlow.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.ContactMail, contentDescription = null, tint = if (colors.isDark) EmeraldGlow else EmeraldPrimary, modifier = Modifier.size(18.dp))
                        }
                        Text("ارتباط با ما", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                },
                onClick = {
                    isMenuOpen = false
                    onOpenContactUs?.invoke()
                }
            )

            val isInstalledFromStore = remember(context) {
                com.example.data.util.StoreDetectionManager.isInstalledFromBazaarOrMyket(context)
            }

            if (isInstalledFromStore) {
                ModernMenuDivider(accentColor = GoldLight)

                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(GoldLight.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = null,
                                    tint = GoldLight,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text("ثبت نظر و امتیاز (ستاره)", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    },
                    onClick = {
                        isMenuOpen = false
                        onOpenRating?.invoke()
                    }
                )
            }

            ModernMenuDivider(accentColor = Color(0xFF94A3B8))

            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF94A3B8).copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, tint = if (colors.isDark) Color(0xFFCBD5E1) else Color(0xFF475569), modifier = Modifier.size(18.dp))
                        }
                        Text("تنظیمات و سفارشی‌سازی", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                },
                onClick = {
                    isMenuOpen = false
                    onOpenSettings?.invoke() ?: onMenuClick()
                }
            )
        }
    }
}

@Composable
fun AppHeader(
    onNotificationClick: () -> Unit,
    onAvatarClick: () -> Unit,
    onMenuClick: () -> Unit,
    activeAlertsCount: Int = 0,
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
    showLeadingBranding: Boolean = true,
    leadingLandscapeContent: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null,
    onTrailingActionsWidthChanged: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("prediction_user_prefs", Context.MODE_PRIVATE) }
    var userInitials by remember {
        val name = prefs.getString("pref_user_name", null)
        mutableStateOf(UserInitialsUtil.computeUserInitials(name))
    }

    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "pref_user_name" || key == "pref_user_initials") {
                val name = prefs.getString("pref_user_name", null)
                userInitials = UserInitialsUtil.computeUserInitials(name)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (showLeadingBranding || leadingLandscapeContent != null) {
            Arrangement.SpaceBetween
        } else {
            Arrangement.End
        }
    ) {
        if (showLeadingBranding) {
            // Start side (Right in RTL): Hamburger Menu Button + App Title
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                    onOpenRating = onOpenRating,
                    userInitials = userInitials
                )

                // Title & Subtitle with Luxury Zarnegar Branded Badge (matching user image.png)
                Column(
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.Center
                ) {
                    ZarnegarBrandedLogoBadge()
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "اخبار اقتصادی و نبض بازار",
                        color = colors.textSecondary.copy(alpha = 0.85f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 2.dp)
                    )
                }
            }
        } else if (leadingLandscapeContent != null) {
            leadingLandscapeContent()
            Spacer(modifier = Modifier.width(8.dp))
        }

        // End side (Left in RTL): Action buttons (Notification, News, Chat, Avatar)
        Row(
            modifier = if (onTrailingActionsWidthChanged != null) {
                Modifier.onSizeChanged { onTrailingActionsWidthChanged(it.width) }
            } else {
                Modifier
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Notification Bell with active alerts indicator
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardElevated.copy(alpha = 0.85f))
                    .border(
                        1.dp,
                        if (activeAlertsCount > 0) (if (colors.isDark) EmeraldGlow else Color(0xFF059669)) else colors.cardBorder,
                        CircleShape
                    )
                    .clickable(onClick = onNotificationClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = "مدیریت هشدارها",
                    tint = if (activeAlertsCount > 0) (if (colors.isDark) GoldLight else GoldPrimary) else colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )

                if (activeAlertsCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .clip(CircleShape)
                            .background(if (colors.isDark) EmeraldGlow else Color(0xFF059669))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = PersianFormatters.toPersianDigits(activeAlertsCount.toString()),
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // News Button
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardElevated.copy(alpha = 0.85f))
                    .border(1.dp, if (colors.isDark) GoldLight.copy(alpha = 0.6f) else colors.cardBorder, CircleShape)
                    .clickable(onClick = { onNewsClick?.invoke() }),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Newspaper,
                    contentDescription = "اخبار و تحلیل‌های بازار",
                    tint = if (colors.isDark) GoldLight else GoldPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Chat / Discussion Button
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardElevated.copy(alpha = 0.85f))
                    .border(
                        1.dp,
                        if (colors.isHomeGlassLuxury || (colors.isDark && colors.isGlass)) colors.cardBorder else if (colors.isDark) CyanAccent.copy(alpha = 0.6f) else colors.cardBorder,
                        CircleShape
                    )
                    .clickable(onClick = { onChatClick?.invoke() }),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Forum,
                    contentDescription = "گفتگو و تبادل نظر",
                    tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                    modifier = Modifier.size(18.dp)
                )
            }

            // User Avatar (SN)
            val avatarBrush = remember(colors.isDark) {
                if (colors.isDark) {
                    Brush.radialGradient(
                        listOf(Color(0xFF1E3A52), Color(0xFF0F2231))
                    )
                } else {
                    Brush.radialGradient(
                        listOf(Color(0xFFD1FAE5), Color(0xFFA7F3D0))
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(avatarBrush)
                    .border(1.5.dp, if (colors.isDark) EmeraldGlow else Color(0xFF059669), CircleShape)
                    .clickable(onClick = onAvatarClick),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = userInitials.ifBlank { UserInitialsUtil.computeUserInitials(null) },
                    color = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Custom Input Container matching the screenshot layout
 */
internal fun computeAdaptiveFontSizeSp(
    availableWidthPx: Float,
    baseSp: Float = 14f,
    minSp: Float = 9.5f,
    stepSp: Float = 0.5f,
    fillThresholdFraction: Float = 0.95f,
    measureWidthAtSp: (Float) -> Float
): Float {
    if (availableWidthPx <= 0f || availableWidthPx.isInfinite() || availableWidthPx.isNaN()) {
        return baseSp
    }
    val thresholdPx = availableWidthPx * fillThresholdFraction
    val baseMeasured = measureWidthAtSp(baseSp)
    if (baseMeasured <= thresholdPx || baseMeasured <= 0f) {
        return baseSp
    }

    var candidateSp = (baseSp * (thresholdPx / baseMeasured)).coerceIn(minSp, baseSp)
    candidateSp = (kotlin.math.floor((candidateSp / stepSp).toDouble()) * stepSp)
        .toFloat()
        .coerceIn(minSp, baseSp)

    while (candidateSp > minSp) {
        if (measureWidthAtSp(candidateSp) <= thresholdPx) {
            break
        }
        candidateSp = (candidateSp - stepSp).coerceAtLeast(minSp)
    }

    while (candidateSp + stepSp <= baseSp) {
        val nextSp = candidateSp + stepSp
        if (measureWidthAtSp(nextSp) <= thresholdPx) {
            candidateSp = nextSp
        } else {
            break
        }
    }

    return candidateSp
}

@Composable
fun rememberAdaptiveFieldFontSize(
    rawText: String,
    availableWidthDp: Dp,
    baseStyle: TextStyle,
    baseFontSize: TextUnit = 14.sp,
    minFontSize: TextUnit = 9.5.sp,
    stepSp: Float = 0.5f,
    fillThresholdFraction: Float = 0.95f,
    visualTransformation: VisualTransformation = VisualTransformation.None
): TextUnit {
    val density = LocalDensity.current
    val isBoundedWidth = availableWidthDp != Dp.Unspecified && !availableWidthDp.value.isInfinite()
    val availableWidthPx = if (isBoundedWidth) with(density) { availableWidthDp.toPx() } else 0f
    return rememberAdaptiveFieldFontSizePx(
        rawText = rawText,
        availableWidthPx = availableWidthPx,
        baseStyle = baseStyle,
        baseFontSize = baseFontSize,
        minFontSize = minFontSize,
        stepSp = stepSp,
        fillThresholdFraction = fillThresholdFraction,
        visualTransformation = visualTransformation
    )
}

@Composable
fun rememberAdaptiveFieldFontSizePx(
    rawText: String,
    availableWidthPx: Float,
    baseStyle: TextStyle,
    baseFontSize: TextUnit = 14.sp,
    minFontSize: TextUnit = 9.5.sp,
    stepSp: Float = 0.5f,
    fillThresholdFraction: Float = 0.95f,
    visualTransformation: VisualTransformation = VisualTransformation.None
): TextUnit {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    val displayText = remember(rawText, visualTransformation) {
        if (rawText.isEmpty()) {
            ""
        } else {
            try {
                visualTransformation.filter(AnnotatedString(rawText)).text.text
            } catch (_: Exception) {
                rawText
            }
        }
    }

    val fontScale = density.fontScale

    return remember(
        displayText,
        availableWidthPx,
        fontScale,
        layoutDirection,
        baseStyle.fontFamily,
        baseStyle.fontWeight,
        baseStyle.letterSpacing,
        baseStyle.textDirection,
        baseFontSize,
        minFontSize,
        stepSp,
        fillThresholdFraction
    ) {
        if (displayText.isEmpty() || availableWidthPx <= 0f) {
            baseFontSize
        } else {
            val resolvedSp = computeAdaptiveFontSizeSp(
                availableWidthPx = availableWidthPx,
                baseSp = baseFontSize.value,
                minSp = minFontSize.value,
                stepSp = stepSp,
                fillThresholdFraction = fillThresholdFraction
            ) { candidateSp ->
                textMeasurer.measure(
                    text = AnnotatedString(displayText),
                    style = baseStyle.copy(fontSize = candidateSp.sp),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                ).size.width.toFloat()
            }
            resolvedSp.sp
        }
    }
}

fun Modifier.notchedFieldBorder(
    backgroundColor: Color,
    borderColor: Color,
    borderWidth: Dp,
    cornerRadius: Dp = 11.dp,
    labelWidthPx: Int,
    startMargin: Dp = 12.dp,
    showNotch: Boolean
): Modifier = this.drawWithCache {
    val crBase = cornerRadius.toPx()
    val strokePx = borderWidth.toPx()
    val marginPx = startMargin.toPx()
    val w = size.width
    val h = size.height
    val maxCr = (minOf(w, h) / 2f).coerceAtLeast(0f)
    val cr = crBase.coerceAtMost(maxCr)
    val halfStroke = strokePx / 2f
    val left = halfStroke
    val top = halfStroke
    val right = (w - halfStroke).coerceAtLeast(left)
    val bottom = (h - halfStroke).coerceAtLeast(top)
    val innerCr = (cr - halfStroke).coerceAtLeast(0f)

    val labelW = labelWidthPx.toFloat()
    val hasValidNotch = showNotch && labelW > 0f && w > (2f * cr + 8f)

    val borderPath = if (hasValidNotch) {
        val isRtl = layoutDirection == LayoutDirection.Rtl
        val minEdgeX = left + innerCr + 1f
        val maxEdgeX = right - innerCr - 1f
        val gapLeft: Float
        val gapRight: Float
        if (isRtl) {
            val rawRight = right - marginPx
            gapRight = rawRight.coerceIn(minEdgeX, maxEdgeX)
            gapLeft = (gapRight - labelW).coerceIn(minEdgeX, gapRight)
        } else {
            val rawLeft = left + marginPx
            gapLeft = rawLeft.coerceIn(minEdgeX, maxEdgeX)
            gapRight = (gapLeft + labelW).coerceIn(gapLeft, maxEdgeX)
        }

        if (gapRight > gapLeft + 2f) {
            Path().apply {
                moveTo(gapRight, top)
                lineTo(right - innerCr, top)
                if (innerCr > 0f) {
                    arcTo(
                        rect = androidx.compose.ui.geometry.Rect(
                            right - 2f * innerCr, top, right, top + 2f * innerCr
                        ),
                        startAngleDegrees = -90f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false
                    )
                }
                lineTo(right, bottom - innerCr)
                if (innerCr > 0f) {
                    arcTo(
                        rect = androidx.compose.ui.geometry.Rect(
                            right - 2f * innerCr, bottom - 2f * innerCr, right, bottom
                        ),
                        startAngleDegrees = 0f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false
                    )
                }
                lineTo(left + innerCr, bottom)
                if (innerCr > 0f) {
                    arcTo(
                        rect = androidx.compose.ui.geometry.Rect(
                            left, bottom - 2f * innerCr, left + 2f * innerCr, bottom
                        ),
                        startAngleDegrees = 90f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false
                    )
                }
                lineTo(left, top + innerCr)
                if (innerCr > 0f) {
                    arcTo(
                        rect = androidx.compose.ui.geometry.Rect(
                            left, top, left + 2f * innerCr, top + 2f * innerCr
                        ),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false
                    )
                }
                lineTo(gapLeft, top)
            }
        } else null
    } else null

    val strokeStyle = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val bgCornerRadius = CornerRadius(innerCr, innerCr)

    onDrawBehind {
        drawRoundRect(
            color = backgroundColor,
            topLeft = Offset(left, top),
            size = Size((right - left).coerceAtLeast(0f), (bottom - top).coerceAtLeast(0f)),
            cornerRadius = bgCornerRadius
        )
        if (borderPath != null) {
            drawPath(path = borderPath, color = borderColor, style = strokeStyle)
        } else {
            drawRoundRect(
                color = borderColor,
                topLeft = Offset(left, top),
                size = Size((right - left).coerceAtLeast(0f), (bottom - top).coerceAtLeast(0f)),
                cornerRadius = bgCornerRadius,
                style = strokeStyle
            )
        }
    }
}

@Composable
fun GoldInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    trailingIcon: ImageVector,
    iconTint: Color = GoldLight,
    keyboardType: KeyboardType = KeyboardType.Number,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = ThousandsSeparatorVisualTransformation(),
    onDone: () -> Unit = {},
    onLabelClick: (() -> Unit)? = null,
    animateIconPulse: Boolean = false,
    basePriceForDiscount: Long = 0L,
    onApplyDiscountPreset: ((String) -> Unit)? = null,
    isError: Boolean = false,
    errorMessage: String? = null,
    focusRequester: FocusRequester? = null,
    suggestion: String? = null,
    suggestions: List<String>? = null,
    onApplySuggestion: ((String) -> Unit)? = null,
    barcodeBadge: String? = null,
    onClearBarcode: (() -> Unit)? = null,
    readOnly: Boolean = false,
    onReadOnlyClick: (() -> Unit)? = null,
    isScrollingState: State<Boolean>? = null,
    hideLabelBackground: Boolean = false,
    fieldHeight: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val internalFocusRequester = remember { FocusRequester() }
    val effectiveFocusRequester = focusRequester ?: internalFocusRequester
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val colors = LocalAppColors.current

    val effectiveSuggestions = remember(suggestion, suggestions) {
        val list = mutableListOf<String>()
        if (!suggestions.isNullOrEmpty()) {
            list.addAll(suggestions)
        } else if (!suggestion.isNullOrBlank()) {
            val delimiter = if (suggestion.contains("|||")) "|||" else if (suggestion.contains("|")) "|" else ","
            list.addAll(suggestion.split(delimiter))
        }
        list.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(2)
    }

    var isDiscountMenuOpen by remember { mutableStateOf(false) }

    var textFieldValue by remember(value) {
        mutableStateOf(
            TextFieldValue(
                text = value,
                selection = TextRange(value.length)
            )
        )
    }

    var isFocused by remember { mutableStateOf(false) }
    var labelWidthPx by remember { mutableIntStateOf(0) }

    val isLifecycleStarted = rememberIsLifecycleStarted()
    val iconTransition = if (animateIconPulse && isLifecycleStarted) {
        rememberInfiniteTransition(label = "goldIconPulseAndScale")
    } else null

    val iconAlphaState: State<Float> = iconTransition?.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "goldIconAlpha"
    ) ?: remember { mutableFloatStateOf(1f) }

    val iconScaleState: State<Float> = iconTransition?.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "goldIconScale"
    ) ?: remember { mutableFloatStateOf(1f) }

    LaunchedEffect(value) {
        if (textFieldValue.text != value) {
            textFieldValue = TextFieldValue(text = value, selection = TextRange(value.length))
        }
    }

    LaunchedEffect(isFocused) {
        if (isFocused && textFieldValue.text.isNotEmpty()) {
            kotlinx.coroutines.delay(50L)
            textFieldValue = textFieldValue.copy(selection = TextRange(0, textFieldValue.text.length))
        }
    }

    val resolvedIconTint = if (colors.isDark) {
        iconTint
    } else {
        when (iconTint) {
            GoldLight -> Color(0xFFD97706)
            CyanAccent -> Color(0xFF0284C7)
            EmeraldGlow -> Color(0xFF059669)
            Color(0xFFA78BFA) -> Color(0xFF7C3AED)
            else -> iconTint
        }
    }

    val isText = keyboardType == KeyboardType.Text

    val labelBg = if (hideLabelBackground) {
        Color.Transparent
    } else if (colors.isGlass) {
        if (colors.isDark) Color(0xFF141619) else Color(0xFFF1F5F9)
    } else {
        if (colors.isDark) Color(0xFF0F1D28) else Color(0xFFFAF8F2)
    }

    val fieldShape = remember { RoundedCornerShape(11.dp) }
    val resolvedBorderColor = if (isError) {
        Color(0xFFEF4444)
    } else if (isFocused) {
        if (colors.isDark) GoldLight else GoldPrimary
    } else if (colors.isHomeGlassLuxury || (colors.isDark && colors.isGlass)) {
        colors.inputBorder
    } else if (colors.isGlass) {
        colors.cardBorder.copy(alpha = 0.50f)
    } else {
        colors.inputBorder
    }
    val resolvedBorderWidth = if (isFocused || isError) 1.5.dp else 1.dp

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_${label.take(6)}")
        ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(fieldHeight)
                .then(
                    if (hideLabelBackground) {
                        Modifier
                            .notchedFieldBorder(
                                backgroundColor = colors.inputBackground,
                                borderColor = resolvedBorderColor,
                                borderWidth = resolvedBorderWidth,
                                cornerRadius = 11.dp,
                                labelWidthPx = labelWidthPx,
                                startMargin = 12.dp,
                                showNotch = true
                            )
                            .clip(fieldShape)
                    } else {
                        Modifier
                            .clip(fieldShape)
                            .background(colors.inputBackground)
                            .border(
                                width = resolvedBorderWidth,
                                color = resolvedBorderColor,
                                shape = fieldShape
                            )
                    }
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (readOnly) {
                        onReadOnlyClick?.invoke()
                    } else {
                        effectiveFocusRequester.requestFocus()
                        keyboardController?.show()
                    }
                }
                .padding(horizontal = 10.dp),
            contentAlignment = if (isText && fieldHeight <= 44.dp) Alignment.BottomCenter else Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isText && fieldHeight <= 44.dp) Modifier.padding(bottom = 5.dp) else Modifier.padding(top = 3.dp)),
                verticalAlignment = if (isText && fieldHeight <= 44.dp) Alignment.Bottom else Alignment.CenterVertically
            ) {
                // فیلد ورود متن یا رقم: اعداد مرتب در سمت چپ، متن در سمت راست
                val customSelectionColors = remember(colors.isDark) {
                    androidx.compose.foundation.text.selection.TextSelectionColors(
                        handleColor = GoldPrimary,
                        backgroundColor = GoldPrimary.copy(alpha = if (colors.isDark) 0.28f else 0.22f)
                    )
                }
                val baseFieldTextStyle = TextStyle(
                    color = if (colors.isGlass) (if (colors.isDark) Color.White else Color(0xFF0F172A)) else colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = if (isText) TextAlign.Right else TextAlign.Left,
                    textDirection = if (isText) TextDirection.Rtl else TextDirection.Ltr
                )
                var availableWidthPx by remember { mutableIntStateOf(0) }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .onSizeChanged {
                            if (availableWidthPx != it.width) availableWidthPx = it.width
                        },
                    contentAlignment = if (isText) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    val dynamicFontSize = rememberAdaptiveFieldFontSizePx(
                        rawText = textFieldValue.text,
                        availableWidthPx = availableWidthPx.toFloat(),
                        baseStyle = baseFieldTextStyle,
                        baseFontSize = 14.sp,
                        minFontSize = 9.5.sp,
                        fillThresholdFraction = 0.95f,
                        visualTransformation = visualTransformation
                    )
                    CompositionLocalProvider(LocalTextSelectionColors provides customSelectionColors) {
                        BasicTextField(
                            value = textFieldValue,
                            onValueChange = { newTfv ->
                                if (!readOnly) {
                                    textFieldValue = newTfv
                                    if (newTfv.text != value) {
                                        onValueChange(newTfv.text)
                                    }
                                }
                            },
                            enabled = !readOnly,
                            readOnly = readOnly,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(effectiveFocusRequester)
                                .onFocusChanged { focusState ->
                                    isFocused = if (readOnly) false else focusState.isFocused
                                },
                            visualTransformation = visualTransformation,
                            textStyle = baseFieldTextStyle.copy(fontSize = dynamicFontSize),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = keyboardType,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    onDone()
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                }
                            ),
                            singleLine = true,
                            cursorBrush = SolidColor(if (colors.isDark) Color(0xFF03A9F3) else Color(0xFF0284C7))
                        )
                    }

                    // نمایش پیشنهادات سوابق ورودی در صورت خالی بودن و فوکوس بودن تکست‌باکس (حداکثر ۲ پیشنهاد)
                    if (isFocused && textFieldValue.text.isEmpty() && effectiveSuggestions.isNotEmpty()) {
                        Column(
                            modifier = Modifier.align(if (isText) Alignment.CenterStart else Alignment.CenterEnd),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            effectiveSuggestions.forEachIndexed { index, rawSug ->
                                val cleanDigits = rawSug.replace(",", "").replace("٬", "").trim()
                                val displaySuggestion = remember(rawSug, cleanDigits, keyboardType) {
                                    if (keyboardType == KeyboardType.Number && cleanDigits.length >= 4 && cleanDigits.all { it.isDigit() }) {
                                        PersianFormatters.toPersianDigits(
                                            try {
                                                java.text.NumberFormat.getNumberInstance(java.util.Locale.US).format(cleanDigits.toLong())
                                            } catch (_: Exception) {
                                                cleanDigits
                                            }
                                        )
                                    } else {
                                        PersianFormatters.toPersianDigits(rawSug)
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background((if (colors.isDark) GoldLight else GoldPrimary).copy(alpha = 0.16f))
                                        .border(0.8.dp, (if (colors.isDark) GoldLight else GoldPrimary).copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                        .clickable {
                                            val applyVal = if (keyboardType == KeyboardType.Number && cleanDigits.isNotEmpty()) cleanDigits else rawSug
                                            textFieldValue = TextFieldValue(text = applyVal, selection = TextRange(applyVal.length))
                                            onApplySuggestion?.invoke(applyVal) ?: onValueChange(applyVal)
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lightbulb,
                                            contentDescription = null,
                                            tint = if (colors.isDark) GoldLight else GoldPrimary,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = if (effectiveSuggestions.size > 1) "پیشنهاد ${PersianFormatters.toPersianDigits((index + 1).toString())}: $displaySuggestion" else "پیشنهاد: $displaySuggestion",
                                            fontSize = 9.sp,
                                            color = if (colors.isDark) GoldLight else GoldPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // نمایش بارکد محصول انبار در سمت چپ تکست‌باکس شرح طلا همراه با دکمه ضربدر برای پاک کردن و تبدیل به کالای بدون بارکد
                if (!barcodeBadge.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(
                                if (colors.isDark) CyanAccent.copy(alpha = 0.16f)
                                else Color(0xFFE0F2FE)
                            )
                            .border(
                                width = 0.8.dp,
                                color = if (colors.isDark) CyanAccent.copy(alpha = 0.45f) else Color(0xFF0284C7).copy(alpha = 0.35f),
                                shape = RoundedCornerShape(7.dp)
                            )
                            .padding(start = 5.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = PersianFormatters.toPersianDigits(barcodeBadge.trim()),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (colors.isDark) CyanAccent else Color(0xFF0369A1),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 88.dp)
                        )
                        if (onClearBarcode != null) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444).copy(alpha = if (colors.isDark) 0.22f else 0.14f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = ripple(bounded = false, radius = 14.dp)
                                    ) {
                                        onClearBarcode()
                                    }
                                    .testTag("clear_scanned_barcode_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "حذف بارکد و تبدیل به کالای بدون بارکد",
                                    tint = Color(0xFFEF4444),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }

                // دکمه عملیاتی سمت چپ (در چیدمان RTL): تیک لیست تخفیف‌ها / نرخ روز / دکمه پاک کردن (X)
                if (onApplyDiscountPreset != null) {
                    val context = LocalContext.current
                    val discountPresets = remember(context) {
                        com.example.data.preferences.SellerProfilePreferences.getDiscountPresets(context)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Box {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(EmeraldGlow.copy(alpha = if (colors.isDark) 0.22f else 0.16f))
                                .border(1.dp, EmeraldGlow.copy(alpha = if (colors.isDark) 0.60f else 0.40f), RoundedCornerShape(8.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(color = EmeraldGlow.copy(alpha = 0.3f))
                                ) {
                                    isDiscountMenuOpen = !isDiscountMenuOpen
                                }
                                .padding(horizontal = 6.dp, vertical = 2.5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "تیک و لیست تخفیف‌ها",
                                    tint = if (colors.isDark) EmeraldGlow else Color(0xFF059669),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "تخفیف",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (colors.isDark) EmeraldGlow else Color(0xFF059669)
                                )
                                Icon(
                                    imageVector = if (isDiscountMenuOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = if (colors.isDark) EmeraldGlow else Color(0xFF059669),
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            DropdownMenu(
                                expanded = isDiscountMenuOpen,
                                onDismissRequest = { isDiscountMenuOpen = false },
                                modifier = Modifier
                                    .widthIn(min = 230.dp)
                                    .heightIn(max = 280.dp)
                                    .background(if (colors.isDark && colors.isGlass) Color(0xFF121417) else if (colors.isDark) Color(0xFF0C1721) else Color(0xFFFFFFFF))
                                    .border(1.dp, EmeraldGlow.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                             ) {
                                discountPresets.forEach { pct ->
                                    val calcAmount = if (basePriceForDiscount > 0L) {
                                        com.example.data.util.MoneyMath.percentOf(basePriceForDiscount, pct)
                                    } else 0L

                                    val amountFormatted = if (calcAmount > 0L) {
                                        " (${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(calcAmount))} تومان)"
                                    } else ""

                                    val pctStr = if (pct % 1.0 == 0.0) {
                                        pct.toInt().toString()
                                    } else {
                                        java.text.DecimalFormat("#.##").format(pct)
                                    }

                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "تخفیف ${PersianFormatters.toPersianDigits(pctStr)}٪",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (colors.isDark) EmeraldGlow else Color(0xFF047857)
                                                )
                                                if (amountFormatted.isNotEmpty()) {
                                                    Text(
                                                        text = amountFormatted,
                                                        fontSize = 10.5.sp,
                                                        color = colors.textSecondary
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            isDiscountMenuOpen = false
                                            if (calcAmount > 0) {
                                                onApplyDiscountPreset(calcAmount.toString())
                                            } else {
                                                val estimated = (23100000.0 * (pct / 100.0)).toLong()
                                                onApplyDiscountPreset(estimated.toString())
                                            }
                                        }
                                    )
                                }

                                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f))

                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(14.dp))
                                            Text(
                                                text = "بدون تخفیف (پاک کردن)",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFEF4444)
                                            )
                                        }
                                    },
                                    onClick = {
                                        isDiscountMenuOpen = false
                                        onApplyDiscountPreset("")
                                    }
                                )
                            }
                        }
                    }

                } else if (onLabelClick != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(GoldPrimary.copy(alpha = if (colors.isDark) 0.20f else 0.14f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = GoldPrimary.copy(alpha = 0.3f))
                            ) {
                                onLabelClick()
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            }
                            .padding(horizontal = 7.dp, vertical = 2.5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "نرخ روز",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (colors.isDark) GoldLight else GoldPrimary
                        )
                    }
                }
            }
        }

        // ۲. لیبل و آیکون شناور روی خط کادر بالا (همیشه تک‌خطی تا روی متن داخل باکس نیفتد)
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(y = if (hideLabelBackground) 0.dp else (-5).dp)
                .padding(horizontal = if (hideLabelBackground) 12.dp else 8.dp)
                .onSizeChanged {
                    if (labelWidthPx != it.width) labelWidthPx = it.width
                }
                .then(
                    if (hideLabelBackground) Modifier
                    else Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(labelBg)
                )
                .padding(horizontal = 4.dp, vertical = 1.dp)
                .then(
                    if (onLabelClick != null) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            onLabelClick()
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        }
                    } else Modifier
                )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = if (isError) Color(0xFFEF4444) else if (isFocused) (if (colors.isDark) GoldLight else GoldPrimary) else resolvedIconTint,
                    modifier = Modifier
                        .size(12.dp)
                        .graphicsLayer {
                            if (animateIconPulse && isScrollingState?.value != true) {
                                val s = iconScaleState.value
                                scaleX = s
                                scaleY = s
                                alpha = iconAlphaState.value
                            } else {
                                scaleX = 1f
                                scaleY = 1f
                                alpha = 1f
                            }
                        }
                )
                Text(
                    text = label,
                    fontSize = 10.sp,
                    fontWeight = if (isFocused || onLabelClick != null) FontWeight.Bold else FontWeight.Medium,
                    color = if (isError) Color(0xFFEF4444) else if (isFocused) (if (colors.isDark) GoldLight else GoldPrimary) else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (onLabelClick != null) {
                    Text(
                        text = "⚡",
                        fontSize = 8.5.sp
                    )
                }
            }
        }
    }

    if (isError && !errorMessage.isNullOrBlank()) {
        Text(
            text = errorMessage,
            color = Color(0xFFEF4444),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 1.dp, start = 4.dp)
        )
    }
}
}

/**
 * Custom Input Container for Quantity with + / - steppers embedded inside
 */
@Composable
fun GoldQuantityInputField(
    label: String = "تعداد",
    value: String,
    onValueChange: (String) -> Unit,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    trailingIcon: ImageVector = Icons.Default.FormatListNumbered,
    iconTint: Color = GoldLight,
    onDone: () -> Unit = {},
    isError: Boolean = false,
    errorMessage: String? = null,
    focusRequester: FocusRequester? = null,
    readOnly: Boolean = false,
    onReadOnlyClick: (() -> Unit)? = null,
    hideLabelBackground: Boolean = false,
    modifier: Modifier = Modifier
) {
    val internalFocusRequester = remember { FocusRequester() }
    val effectiveFocusRequester = focusRequester ?: internalFocusRequester
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val colors = LocalAppColors.current

    var textFieldValue by remember(value) {
        mutableStateOf(
            TextFieldValue(
                text = value,
                selection = TextRange(value.length)
            )
        )
    }

    var isFocused by remember { mutableStateOf(false) }
    var labelWidthPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(value) {
        if (textFieldValue.text != value) {
            textFieldValue = TextFieldValue(text = value, selection = TextRange(value.length))
        }
    }

    LaunchedEffect(isFocused) {
        if (isFocused && textFieldValue.text.isNotEmpty()) {
            kotlinx.coroutines.delay(50L)
            textFieldValue = textFieldValue.copy(selection = TextRange(0, textFieldValue.text.length))
        }
    }

    val resolvedIconTint = if (colors.isDark) {
        iconTint
    } else {
        when (iconTint) {
            GoldLight -> Color(0xFFD97706)
            CyanAccent -> Color(0xFF0284C7)
            EmeraldGlow -> Color(0xFF059669)
            else -> iconTint
        }
    }

    val labelBg = if (hideLabelBackground) {
        Color.Transparent
    } else if (colors.isGlass) {
        if (colors.isDark) Color(0xFF141619) else Color(0xFFF1F5F9)
    } else {
        if (colors.isDark) Color(0xFF0F1D28) else Color(0xFFFAF8F2)
    }

    val fieldShape = remember { RoundedCornerShape(11.dp) }
    val resolvedBorderColor = if (isError) {
        Color(0xFFEF4444)
    } else if (isFocused) {
        if (colors.isDark) GoldLight else GoldPrimary
    } else if (colors.isHomeGlassLuxury || (colors.isDark && colors.isGlass)) {
        colors.inputBorder
    } else if (colors.isGlass) {
        colors.cardBorder.copy(alpha = 0.50f)
    } else {
        colors.inputBorder
    }
    val resolvedBorderWidth = if (isFocused || isError) 1.5.dp else 1.dp

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_quantity")
        ) {
            // ۱. کادر اصلی فیلد با ارتفاع کم‌تر (۴۲ دی‌پی)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 7.dp)
                    .height(42.dp)
                    .then(
                        if (hideLabelBackground) {
                            Modifier
                                .notchedFieldBorder(
                                    backgroundColor = colors.inputBackground,
                                    borderColor = resolvedBorderColor,
                                    borderWidth = resolvedBorderWidth,
                                    cornerRadius = 11.dp,
                                    labelWidthPx = labelWidthPx,
                                    startMargin = 12.dp,
                                    showNotch = true
                                )
                                .clip(fieldShape)
                        } else {
                            Modifier
                                .clip(fieldShape)
                                .background(colors.inputBackground)
                                .border(
                                    width = resolvedBorderWidth,
                                    color = resolvedBorderColor,
                                    shape = fieldShape
                                )
                        }
                    )
                    .then(
                        if (readOnly && onReadOnlyClick != null) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onReadOnlyClick() }
                        } else Modifier
                    )
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // دکمه + (سمت راست در RTL)
                        Box(
                            modifier = Modifier
                                .size(32.dp, 30.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(bounded = false, radius = 18.dp, color = GoldPrimary.copy(alpha = 0.3f))
                                ) {
                                    if (readOnly) {
                                        onReadOnlyClick?.invoke()
                                    } else {
                                        onIncrement()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "افزایش تعداد",
                                tint = if (colors.isDark) GoldLight else GoldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // ورودی عدد در مرکز
                        val quantityBaseStyle = TextStyle(
                            color = if (colors.isGlass) (if (colors.isDark) Color.White else Color(0xFF0F172A)) else colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        var availableWidthPx by remember { mutableIntStateOf(0) }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .onSizeChanged {
                                    if (availableWidthPx != it.width) availableWidthPx = it.width
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val dynamicQuantityFontSize = rememberAdaptiveFieldFontSizePx(
                                rawText = textFieldValue.text,
                                availableWidthPx = availableWidthPx.toFloat(),
                                baseStyle = quantityBaseStyle,
                                baseFontSize = 14.sp,
                                minFontSize = 9.5.sp,
                                fillThresholdFraction = 0.95f
                            )
                            BasicTextField(
                                value = textFieldValue,
                                onValueChange = { newTfv ->
                                    if (!readOnly) {
                                        val clean = newTfv.text.filter { it.isDigit() }
                                        textFieldValue = newTfv.copy(text = clean)
                                        if (clean != value) {
                                            onValueChange(clean)
                                        }
                                    }
                                },
                                enabled = !readOnly,
                                readOnly = readOnly,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(effectiveFocusRequester)
                                    .onFocusChanged { focusState ->
                                        isFocused = if (readOnly) false else focusState.isFocused
                                    },
                                textStyle = quantityBaseStyle.copy(fontSize = dynamicQuantityFontSize),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        onDone()
                                        keyboardController?.hide()
                                        focusManager.clearFocus()
                                    }
                                ),
                                singleLine = true,
                                cursorBrush = SolidColor(if (colors.isDark) Color(0xFF03A9F3) else Color(0xFF0284C7))
                            )
                        }

                        // دکمه - (سمت چپ در RTL)
                        Box(
                            modifier = Modifier
                                .size(32.dp, 30.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(bounded = false, radius = 18.dp, color = colors.textPrimary.copy(alpha = 0.2f))
                                ) {
                                    if (readOnly) {
                                        onReadOnlyClick?.invoke()
                                    } else {
                                        onDecrement()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = "کاهش تعداد",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // ۲. لیبل و آیکون شناور روی خط کادر بالا
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(y = if (hideLabelBackground) (-1).dp else (-5).dp)
                    .padding(horizontal = if (hideLabelBackground) 12.dp else 0.dp)
                    .then(if (hideLabelBackground) Modifier else Modifier.padding(start = 8.dp))
                    .onSizeChanged {
                        if (labelWidthPx != it.width) labelWidthPx = it.width
                    }
                    .then(
                        if (hideLabelBackground) Modifier
                        else Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(labelBg)
                    )
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = trailingIcon,
                        contentDescription = null,
                        tint = if (isError) Color(0xFFEF4444) else if (isFocused) (if (colors.isDark) GoldLight else GoldPrimary) else resolvedIconTint,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = label,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isError) Color(0xFFEF4444) else if (isFocused) (if (colors.isDark) GoldLight else GoldPrimary) else colors.textSecondary
                    )
                }
            }
        }

        if (isError && !errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                color = Color(0xFFEF4444),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 1.dp, start = 4.dp)
            )
        }
    }
}

@Composable
fun OverlappingCoinsIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    key(tint) {
        Spacer(
            modifier = modifier
                .size(16.dp)
                .drawWithCache {
                    val radius = size.minDimension * 0.32f
                    val strokeStyle = Stroke(width = 1.8.dp.toPx())
                    val center1 = Offset(size.width * 0.38f, size.height * 0.42f)
                    val center2 = Offset(size.width * 0.62f, size.height * 0.58f)
                    onDrawBehind {
                        drawCircle(
                            color = tint,
                            radius = radius,
                            center = center1,
                            style = strokeStyle
                        )
                        drawCircle(
                            color = tint,
                            radius = radius,
                            center = center2,
                            style = strokeStyle
                        )
                    }
                }
        )
    }
}

/**
 * Dropdown Gold Type Selector (طلا 18 عیار / طلا بدون اجرت / طلا آبشده / انواع سکه)
 */
@Composable
fun GoldTypeDropdownSelector(
    selectedGoldType: GoldType,
    isOpen: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onSelectGoldType: (GoldType) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val density = LocalDensity.current
    var boxWidthPx by remember { mutableIntStateOf(0) }
    val boxWidth = remember(boxWidthPx, density) { with(density) { boxWidthPx.toDp() } }
    val outerShape = remember { RoundedCornerShape(14.dp) }
    val iconShape = remember { RoundedCornerShape(8.dp) }
    val itemShape = remember { RoundedCornerShape(10.dp) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged {
                if (boxWidthPx != it.width) boxWidthPx = it.width
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(outerShape)
                .background(colors.inputBackground)
                .border(
                    width = 1.dp,
                    color = if (isOpen) CyanAccent.copy(alpha = 0.6f) else colors.inputBorder,
                    shape = outerShape
                )
                .clickable { onOpenChange(!isOpen) }
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // سمت راست: آیکون و عنوان نوع طلا
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(iconShape)
                            .background(if (colors.isGlass) (if (colors.isDark) Color(0x3500E5B8) else Color(0x250284C7)) else if (colors.isDark) Color(0xFF0E3836) else Color(0xFFE0F2FE))
                            .border(1.dp, if (colors.isGlass) (if (colors.isDark) Color(0x7000E5B8) else Color(0x600284C7)) else Color.Transparent, iconShape),
                        contentAlignment = Alignment.Center
                    ) {
                        OverlappingCoinsIcon(tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7))
                    }
                    Text(
                        text = "نوع طلا:",
                        color = if (colors.isGlass) (if (colors.isDark) Color(0xFFE2E8F0) else Color(0xFF1E293B)) else colors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // سمت چپ: گزینه انتخاب شده و فلش باز/بسته
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = selectedGoldType.title,
                        color = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = if (isOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Floating Spinner Popup (دقیقاً هم‌عرض کادر نوع طلا)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                DropdownMenu(
                    expanded = isOpen,
                    onDismissRequest = { onOpenChange(false) },
                    modifier = Modifier
                        .width(boxWidth)
                        .background(colors.cardBackground)
                        .border(1.dp, colors.cardBorder, outerShape)
                        .padding(4.dp)
                ) {
                    GoldType.values().forEach { type ->
                        val isSelected = selectedGoldType == type
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(itemShape)
                                .background(if (isSelected) (if (colors.isDark) Color(0xFF0A423D) else Color(0xFFE0F2FE)) else Color.Transparent)
                                .clickable {
                                    onSelectGoldType(type)
                                    onOpenChange(false)
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = type.title,
                                    color = if (isSelected) (if (colors.isDark) CyanAccent else Color(0xFF0284C7)) else colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )

                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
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

/**
 * Dropdown Coin Type Selector (سکه امامی، بهار آزادی، نیم سکه، ربع سکه، سکه گرمی، سکه پارسیان)
 */
@Composable
fun CoinTypeDropdownSelector(
    selectedCoinType: CoinType,
    isOpen: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onSelectCoinType: (CoinType) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val density = LocalDensity.current
    var boxWidthPx by remember { mutableIntStateOf(0) }
    val boxWidth = remember(boxWidthPx, density) { with(density) { boxWidthPx.toDp() } }
    val outerShape = remember { RoundedCornerShape(14.dp) }
    val iconShape = remember { RoundedCornerShape(8.dp) }
    val itemShape = remember { RoundedCornerShape(10.dp) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged {
                if (boxWidthPx != it.width) boxWidthPx = it.width
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(outerShape)
                .background(colors.inputBackground)
                .border(
                    width = 1.dp,
                    color = if (isOpen) GoldLight.copy(alpha = 0.6f) else colors.inputBorder,
                    shape = outerShape
                )
                .clickable { onOpenChange(!isOpen) }
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // سمت راست: آیکون و عنوان نوع سکه
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(iconShape)
                            .background(if (colors.isGlass) (if (colors.isDark) Color(0x35FBBF24) else Color(0x25F59E0B)) else if (colors.isDark) Color(0xFF382F12) else Color(0xFFFEF3C7))
                            .border(1.dp, if (colors.isGlass) (if (colors.isDark) Color(0x70FBBF24) else Color(0x70F59E0B)) else Color.Transparent, iconShape),
                        contentAlignment = Alignment.Center
                    ) {
                        OverlappingCoinsIcon(tint = if (colors.isDark) GoldLight else Color(0xFFD97706))
                    }
                    Text(
                        text = "نوع سکه:",
                        color = if (colors.isGlass) (if (colors.isDark) Color(0xFFE2E8F0) else Color(0xFF1E293B)) else colors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // سمت چپ: گزینه انتخاب شده و فلش باز/بسته
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val currentCoinVisual = when (selectedCoinType) {
                        CoinType.EMAMI -> AuthenticCoinVisualType.EMAMI
                        CoinType.BAHAR_AZADI -> AuthenticCoinVisualType.BAHAR_AZADI
                        CoinType.HALF_COIN -> AuthenticCoinVisualType.HALF_BAHAR
                        CoinType.QUARTER_COIN -> AuthenticCoinVisualType.QUARTER_BAHAR
                        else -> AuthenticCoinVisualType.BAHAR_AZADI
                    }
                    AuthenticGoldCoinView(
                        type = currentCoinVisual,
                        size = 24.dp
                    )
                    Text(
                        text = selectedCoinType.title,
                        color = if (colors.isDark) GoldLight else GoldPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = if (isOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = if (colors.isDark) GoldLight else GoldPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Floating Spinner Popup (دقیقاً هم‌عرض کادر نوع سکه)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                DropdownMenu(
                    expanded = isOpen,
                    onDismissRequest = { onOpenChange(false) },
                    modifier = Modifier
                        .width(boxWidth)
                        .background(colors.cardBackground)
                        .border(1.dp, colors.cardBorder, outerShape)
                        .padding(4.dp)
                ) {
                    CoinType.values().forEach { coin ->
                        val isSelected = selectedCoinType == coin
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(itemShape)
                                .background(if (isSelected) (if (colors.isDark) Color(0xFF382E14) else Color(0xFFFEF3C7)) else Color.Transparent)
                                .clickable {
                                    onSelectCoinType(coin)
                                    onOpenChange(false)
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val coinVisualType = when (coin) {
                                        CoinType.EMAMI -> AuthenticCoinVisualType.EMAMI
                                        CoinType.BAHAR_AZADI -> AuthenticCoinVisualType.BAHAR_AZADI
                                        CoinType.HALF_COIN -> AuthenticCoinVisualType.HALF_BAHAR
                                        CoinType.QUARTER_COIN -> AuthenticCoinVisualType.QUARTER_BAHAR
                                        else -> AuthenticCoinVisualType.BAHAR_AZADI
                                    }
                                    AuthenticGoldCoinView(
                                        type = coinVisualType,
                                        size = 22.dp
                                    )
                                    Text(
                                        text = coin.title,
                                        color = if (isSelected) (if (colors.isDark) GoldLight else GoldPrimary) else colors.textPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }

                                Text(
                                    text = "عیار ${PersianFormatters.toPersianDigits(coin.carat.toString())}",
                                    color = if (isSelected) (if (colors.isDark) GoldLight.copy(alpha = 0.85f) else GoldPrimary) else colors.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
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
 * Dropdown Carat Selector matching "(999, 900, 750) عیار"
 */
@Composable
fun CaratDropdownSelector(
    selectedCarat: Int,
    isOpen: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onSelectCarat: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.inputBackground)
            .border(1.dp, colors.inputBorder, RoundedCornerShape(12.dp))
            .clickable { onOpenChange(!isOpen) }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Selected carat + Down arrow
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = selectedCarat.toString(),
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Right: Helper badge + Label + Diamond Icon
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = "(999, 900, 750)",
                    color = if (colors.isDark) EmeraldGlow.copy(alpha = 0.85f) else Color(0xFF059669),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "عیار (یا لیست کشویی مدرن)",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .background(CyanAccent.copy(alpha = 0.15f), RoundedCornerShape(7.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Diamond,
                        contentDescription = null,
                        tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Dropdown Menu
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            DropdownMenu(
                expanded = isOpen,
                onDismissRequest = { onOpenChange(false) },
                offset = androidx.compose.ui.unit.DpOffset(x = 0.dp, y = 4.dp),
                modifier = Modifier
                    .background(colors.cardBackground)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    listOf(
                        750 to "۱۸ عیار (استاندارد ایران - 750)",
                        900 to "۲۱.۶ عیار (سکه و استاندارد - 900)",
                        999 to "۲۴ عیار (شمش خالص - 999)"
                    ).forEach { (caratVal, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label,
                                    color = if (selectedCarat == caratVal) (if (colors.isDark) EmeraldGlow else Color(0xFF047857)) else colors.textPrimary,
                                    fontWeight = if (selectedCarat == caratVal) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 14.sp
                                )
                            },
                            onClick = { onSelectCarat(caratVal) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Result Metric Box (for final sell price, buy price, profit, wage)
 */
@Composable
fun ResultMetricBox(
    title: String,
    value: String,
    badgeColor: Color,
    badgeBorder: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    minHeight: Dp = 68.dp
) {
    val colors = LocalAppColors.current
    val shape = remember { RoundedCornerShape(14.dp) }
    
    val resolvedIconTint = if (colors.isDark) {
        badgeBorder
    } else {
        when (badgeBorder) {
            BadgeGreenBorder -> Color(0xFF059669)
            BadgePurpleBorder -> Color(0xFF7C3AED)
            BadgeTealBorder -> Color(0xFF0D9488)
            BadgePinkBorder -> Color(0xFFE11D48)
            else -> badgeBorder
        }
    }

    val metricBorderWidth = if (!colors.isDark && colors.isGlass) 1.1.dp else 1.2.dp
    val metricBorderBrush = remember(colors.isDark, colors.isGlass) {
        if (!colors.isDark && colors.isGlass) {
            Brush.verticalGradient(
                listOf(
                    Color(0xE0BAE6FD),
                    Color(0x907DD3FC),
                    Color(0x5038BDF8)
                )
            )
        } else null
    }
    val badgeBgBrush = remember(colors.isGlass, colors.isDark, badgeColor, resolvedIconTint) {
        if (colors.isGlass) {
            if (colors.isDark) {
                Brush.verticalGradient(
                    listOf(
                        badgeColor.copy(alpha = 0.55f),
                        badgeColor.copy(alpha = 0.22f)
                    )
                )
            } else {
                SolidColor(resolvedIconTint.copy(alpha = 0.18f))
            }
        } else if (colors.isDark) {
            SolidColor(badgeColor)
        } else {
            SolidColor(resolvedIconTint.copy(alpha = 0.12f))
        }
    }
    val badgeBorderBrush = remember(colors.isGlass, colors.isDark, badgeBorder, resolvedIconTint) {
        if (colors.isGlass) {
            if (colors.isDark) {
                Brush.verticalGradient(
                    listOf(
                        badgeBorder,
                        badgeBorder.copy(alpha = 0.60f)
                    )
                )
            } else {
                SolidColor(resolvedIconTint.copy(alpha = 0.65f))
            }
        } else {
            SolidColor(resolvedIconTint.copy(alpha = 0.40f))
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .frostedGlassCard(
                colors = colors,
                shape = shape,
                borderWidth = metricBorderWidth,
                borderBrush = metricBorderBrush,
                isInnerCard = true
            )
            .padding(horizontal = 11.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Value & Title (Aligned to Right in RTL)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    color = if (colors.isGlass) (if (colors.isDark) Color(0xFFCBD5E1) else Color(0xFF334155)) else colors.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 16.sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                SelectionContainer {
                    val parts = value.trim().split(" ")
                    if (parts.size >= 2 && parts.last() == "تومان") {
                        val amountPart = parts.dropLast(1).joinToString(" ")
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = amountPart,
                                color = if (colors.isGlass) (if (colors.isDark) Color.White else Color(0xFF0F172A)) else colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                lineHeight = 20.sp
                            )
                            Text(
                                text = "تومان",
                                color = if (colors.isGlass) (if (colors.isDark) Color(0xFFA0B3C6) else Color(0xFF475569)) else colors.textSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Normal,
                                maxLines = 1,
                                lineHeight = 16.sp,
                                modifier = Modifier.padding(bottom = 1.dp)
                            )
                        }
                    } else {
                        Text(
                            text = value,
                            color = if (colors.isGlass) (if (colors.isDark) Color.White else Color(0xFF0F172A)) else colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            lineHeight = 20.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Styled Badge Icon
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(badgeBgBrush)
                    .border(
                        if (colors.isGlass) 1.5.dp else 1.dp,
                        badgeBorderBrush,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = resolvedIconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Live Market Dashboard Card with custom Sparkline Graph
 */
@Composable
fun MarketDashboardCard(
    item: MarketItem,
    onClick: () -> Unit,
    showIllustration: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isPositive = item.changePercent >= 0
    val cardShape = remember { RoundedCornerShape(16.dp) }
    val colors = LocalAppColors.current
    val trendColor = if (isPositive) {
        if (colors.isDark) EmeraldPrimary else Color(0xFF047857) // سبز زمردی پررنگ و عمیق در تم روشن برای وضوح و خوانایی عالی
    } else {
        if (colors.isDark) Color(0xFFEF4444) else Color(0xFFB91C1C) // قرمز یاقوتی پررنگ و پرکنتراست در تم روشن
    }

    // هایلایت بسیار ملایم و چشم‌نواز در پس‌زمینه کارت متناسب با وضعیت سود/زیان
    val subtleHighlightColor = if (isPositive) {
        if (colors.isDark) Color(0xFF10B981).copy(alpha = 0.07f) else Color(0xFF047857).copy(alpha = 0.08f)
    } else {
        if (colors.isDark) Color(0xFFEF4444).copy(alpha = 0.07f) else Color(0xFFB91C1C).copy(alpha = 0.08f)
    }
    val subtleBorderColor = if (isPositive) {
        if (colors.isDark) Color(0xFF10B981).copy(alpha = 0.30f) else Color(0xFF047857).copy(alpha = 0.28f)
    } else {
        if (colors.isDark) Color(0xFFEF4444).copy(alpha = 0.30f) else Color(0xFFB91C1C).copy(alpha = 0.28f)
    }

    val cardBorderWidth = if (!colors.isDark && colors.isGlass) 1.dp else 1.2.dp

    // انیمیشن فلش و پالس بزرگ‌نمایی در صورت تغییر لحظه‌ای قیمت
    // انیمیشن فلش و پالس در صورت تغییر لحظه‌ای قیمت واقعی همین نماد
    var currentItemId by remember { mutableStateOf(item.id) }
    var prevPrice by remember { mutableDoubleStateOf(item.price) }
    val flashAnim = remember { Animatable(0f) }
    var flashDirection by remember { mutableIntStateOf(0) } // +1 for up (green), -1 for down (red)

    LaunchedEffect(item.id, item.price) {
        if (item.id != currentItemId) {
            // نماد دیگری در جریان اسکرول وارد شد - بدون اجرای انیمیشن اشتباهی
            currentItemId = item.id
            prevPrice = item.price
            flashAnim.snapTo(0f)
        } else if (prevPrice > 0.0 && item.price != prevPrice) {
            // تغییر قیمت واقعی همین نماد در بازار
            flashDirection = if (item.price > prevPrice) 1 else -1
            prevPrice = item.price
            flashAnim.snapTo(1f)
            flashAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing)
            )
        } else {
            prevPrice = item.price
        }
    }

    val isFlashing = flashAnim.value > 0.01f
    val flashColor = when (flashDirection) {
        1 -> Color(0xFF10B981) // زمردی / سبز درخشان برای افزایش قیمت
        -1 -> Color(0xFFEF4444) // قرمز / رز درخشان برای کاهش قیمت
        else -> Color.Transparent
    }

    // مقیاس پالس بزرگ‌شدن نماد (18% بزرگ‌تر شدن نماد هنگام تغییر قیمت)
    val symbolScale = if (isFlashing) 1f + (0.18f * flashAnim.value) else 1f
    // مقیاس پالس متن قیمت
    val priceScale = if (isFlashing) 1f + (0.08f * flashAnim.value) else 1f

    val dynamicBorderBrush = if (isFlashing) {
        SolidColor(flashColor.copy(alpha = (0.35f + 0.60f * flashAnim.value).coerceIn(0f, 1f)))
    } else {
        SolidColor(subtleBorderColor)
    }

    val dynamicHighlightColor = if (isFlashing) {
        flashColor.copy(alpha = (subtleHighlightColor.alpha + 0.18f * flashAnim.value).coerceIn(0f, 1f))
    } else {
        subtleHighlightColor
    }

    // عرض ثابت حاشیه جهت جلوگیری از Re-measure و Re-layout مداوم در هر فریم
    val dynamicBorderWidth = cardBorderWidth

    // کش کردن نوع آیکون سکه برای بهینه‌سازی و اسکرول فوق‌العاده روان (60/120fps)
    val coinVisualType = remember(item.id, item.symbolKey, item.title) {
        val titleNormalized = item.title.lowercase()
        val idNormalized = item.id.lowercase()
        val symbolNormalized = item.symbolKey.lowercase()

        when {
            idNormalized.contains("emami") || 
            symbolNormalized.contains("emami") || 
            symbolNormalized == "coin" || 
            symbolNormalized == "full_coin" || 
            symbolNormalized == "sekkeh" || 
            titleNormalized.contains("امامی") || 
            (titleNormalized.contains("سکه تمام") && !titleNormalized.contains("بهار")) ||
            (titleNormalized.contains("سکه") && !titleNormalized.contains("بهار") && !titleNormalized.contains("نیم") && !titleNormalized.contains("ربع") && !titleNormalized.contains("گرمی")) -> AuthenticCoinVisualType.EMAMI

            (idNormalized.contains("bahar") || symbolNormalized.contains("bahar") || titleNormalized.contains("بهار")) &&
            !titleNormalized.contains("نیم") && !titleNormalized.contains("ربع") -> AuthenticCoinVisualType.BAHAR_AZADI

            idNormalized.contains("half") || idNormalized.contains("nim") || symbolNormalized.contains("nim") || symbolNormalized.contains("half") || titleNormalized.contains("نیم") -> AuthenticCoinVisualType.HALF_BAHAR

            idNormalized.contains("quarter") || idNormalized.contains("rob") || symbolNormalized.contains("rob") || symbolNormalized.contains("quarter") || titleNormalized.contains("ربع") -> AuthenticCoinVisualType.QUARTER_BAHAR

            idNormalized.contains("18") || symbolNormalized.contains("18") || symbolNormalized.contains("geram18") || titleNormalized.contains("18") || titleNormalized.contains("۱۸") -> AuthenticCoinVisualType.GOLD_18

            idNormalized.contains("24") || symbolNormalized.contains("24") || symbolNormalized.contains("geram24") || titleNormalized.contains("24") || titleNormalized.contains("۲۴") -> AuthenticCoinVisualType.GOLD_24

            idNormalized.contains("mesghal") || symbolNormalized.contains("mesghal") || symbolNormalized.contains("mithqal") || titleNormalized.contains("مثقال") -> AuthenticCoinVisualType.MESGHAL

            else -> null
        }
    }

    // تشخیص هوشمند و دقیق نوع آیکون دارایی (یورو، نفت، نقره، اتریوم، تتر، بیت‌کوین، دلار و...)
    val effectiveIconType = remember(item.iconType, item.symbolKey, item.id, item.title) {
        val key = item.symbolKey.ifEmpty { item.id }.lowercase()
        val title = item.title.lowercase()
        when {
            key == "eur" || key == "euro" || title.contains("یورو") -> MarketIconType.EUR
            key == "oil" || key.contains("crude") || title.contains("نفت") -> MarketIconType.OIL
            key.contains("silver") || title.contains("نقره") -> MarketIconType.SILVER
            key == "ethereum" || key == "eth" || title.contains("اتریوم") -> MarketIconType.ETHEREUM
            key == "tether" || key == "usdt" || (title.contains("تتر") && !title.contains("گلد")) -> MarketIconType.TETHER
            key == "bitcoin" || key == "btc" || title.contains("بیت کوین") -> MarketIconType.BITCOIN
            key == "dollar" || key == "usd" || title.contains("دلار") -> MarketIconType.USD
            else -> item.iconType
        }
    }

    // تصویر اختصاصی سمت چپ کارت بر اساس تصاویر اختصاصی آپلود شده کاربر برای هر نماد
    val itemSideIllustration = remember(item.id, item.symbolKey, item.title) {
        val key = item.symbolKey.ifEmpty { item.id }.lowercase()
        val title = item.title.lowercase()
        when {
            // طلای ۱۸ عیار
            key == "gold18" || (title.contains("طلا") && title.contains("۱۸")) -> R.drawable.img_item_gold18
            // طلای ۲۴ عیار
            key == "gold24" || (title.contains("طلا") && title.contains("۲۴")) -> R.drawable.img_item_gold24
            // مثقال طلا / آبشده
            key == "mesghal" || key == "abshodeh" || title.contains("مثقال") || title.contains("آبشده") || title.contains("مظنه") -> R.drawable.img_item_mesghal
            // سکه امامی
            key == "coin" || title.contains("امامی") || (title.contains("سکه") && !title.contains("بهار") && !title.contains("نیم") && !title.contains("ربع") && !title.contains("گرامی") && !title.contains("گرمی") && !title.contains("قدیم")) -> R.drawable.img_item_emami
            // سکه بهار آزادی
            key == "bahar" || title.contains("بهار") -> R.drawable.img_item_bahar
            // سکه طرح قدیم
            key.contains("old") || title.contains("قدیم") -> R.drawable.img_item_old
            // نیم سکه
            key == "nim" || title.contains("نیم") -> R.drawable.img_item_nim
            // ربع سکه
            key == "rob" || title.contains("ربع") -> R.drawable.img_item_rob
            // سکه گرمی
            key == "geram" || key == "gerami" || key == "gerami_coin" || title.contains("گرمی") || title.contains("گرامی") -> R.drawable.img_item_rob
            // تتر گلد / انس طلا
            key == "xaut" || key == "ons" || title.contains("تتر گلد") || title.contains("انس طلا") -> R.drawable.img_item_usdtgold
            // بیت کوین
            key == "bitcoin" || key == "btc" || title.contains("بیت کوین") -> R.drawable.img_item_bitcoin
            // اتریوم
            key == "ethereum" || key == "eth" || title.contains("اتریوم") -> R.drawable.img_item_ethereum
            // تتر
            key == "tether" || key == "usdt" || title.contains("تتر") -> R.drawable.img_item_usdt
            // انس نقره
            key == "silver_ons" || (title.contains("انس") && title.contains("نقره")) -> R.drawable.img_item_silver_ons
            // نقره ۹۹۹
            key == "silver999" || key == "silver" || title.contains("نقره") -> R.drawable.img_item_silver
            // بورس
            key.contains("bourse") || title.contains("بورس") || title.contains("شاخص") -> R.drawable.img_bourse
            // نفت
            key == "oil" || title.contains("نفت") -> R.drawable.img_item_oil
            // یورو
            key == "eur" || key == "euro" || title.contains("یورو") -> R.drawable.img_item_euro
            // پوند
            key == "pond" || key == "gbp" || title.contains("پوند") -> R.drawable.img_item_pond
            // یوان
            key == "yuan" || key == "cny" || title.contains("یوان") -> R.drawable.img_item_yuan
            // روبل
            key == "rubl" || key == "rub" || title.contains("روبل") -> R.drawable.img_item_rubl
            // دینار
            key == "dinar" || key == "iqd" || title.contains("دینار") -> R.drawable.img_item_dinar
            // درهم
            key == "aed" || key == "uae" || key.contains("derham") || key.contains("dirham") || title.contains("درهم") -> R.drawable.img_derham
            // دلار
            key == "usd" || key == "dollar" || title.contains("دلار") -> R.drawable.img_dollar
            // لیر
            key == "try" || key == "lir" || title.contains("لیر") -> R.drawable.img_lir
            else -> null
        }
    }

    val cardBgBaseColor = if (colors.isHomeGlassLuxury) {
        Color(0xFF111316)
    } else if (colors.isDark) {
        Color(0xFF0F1A24)
    } else {
        Color(0xFFFAF8F2)
    }

    Box(
        modifier = modifier
            .width(168.dp)
            .height(142.dp)
            .graphicsLayer {
                // کش سخت‌افزاری بوم کارت روی GPU جهت حرکت بی‌نهایت روان و ۶۰/۱۲۰ فریم رو تمام تبلت‌ها و گوشی‌ها
                clip = true
                shape = cardShape
            }
            .frostedGlassCard(
                colors = colors,
                shape = cardShape,
                borderWidth = dynamicBorderWidth,
                borderBrush = dynamicBorderBrush,
                isInnerCard = true
            )
            .background(dynamicHighlightColor, cardShape)
            .clip(cardShape)
            .clickable(onClick = onClick)
    ) {
        // ۱) تصویر تمام‌عرض در لایه زیرین با محوشوندگی نرم از چپ به راست (بدون هیچ خط مرزی یا لبه عمودی)
        if (showIllustration && itemSideIllustration != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                Image(
                    painter = painterResource(id = itemSideIllustration),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = 0.95f
                        },
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.CenterStart
                )

                // لایه محوکننده کامل: تصویر در سمت چپ کاملاً واضح و با حرکت به سمت راست، به صورت ۱۰۰٪ در رنگ کارت محو می‌شود
                key(cardBgBaseColor) {
                    Spacer(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithCache {
                                val w = size.width
                                val hBrush = Brush.horizontalGradient(
                                    colorStops = arrayOf(
                                        0.00f to Color.Transparent,
                                        0.22f to Color.Transparent,
                                        0.50f to cardBgBaseColor.copy(alpha = 0.70f),
                                        0.75f to cardBgBaseColor.copy(alpha = 0.95f),
                                        1.00f to cardBgBaseColor
                                    ),
                                    startX = 0f,
                                    endX = w
                                )
                                val vBrush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.00f to cardBgBaseColor.copy(alpha = 0.20f),
                                        0.50f to Color.Transparent,
                                        1.00f to cardBgBaseColor.copy(alpha = 0.50f)
                                    )
                                )
                                onDrawBehind {
                                    drawRect(brush = hBrush)
                                    drawRect(brush = vBrush)
                                }
                            }
                    )
                }
            }
        }

        // ۲) محتوای متنی، قیمت و نمودار نوسان (در همه کارت‌ها)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            // سطر بالا: عنوان دارایی + نشان دارایی
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = item.title,
                    color = colors.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )

                // Coin/Asset Badge (with dynamic pulse scaling on price change)
                Box(
                    modifier = Modifier.graphicsLayer {
                        scaleX = symbolScale
                        scaleY = symbolScale
                    }
                ) {
                    if (coinVisualType != null) {
                        AuthenticGoldCoinView(
                            type = coinVisualType,
                            size = 32.dp
                        )
                    } else {
                        val iconCircleBgBrush = remember(effectiveIconType) {
                            when (effectiveIconType) {
                                MarketIconType.EUR -> SolidColor(Color(0xFF2563EB).copy(alpha = 0.22f))
                                MarketIconType.OIL -> Brush.radialGradient(
                                    listOf(
                                        Color(0xFF374151),
                                        Color(0xFF1F2937),
                                        Color(0xFF111827)
                                    )
                                )
                                MarketIconType.SILVER -> Brush.radialGradient(
                                    listOf(
                                        Color(0xFFFFFFFF),
                                        Color(0xFFE2E8F0),
                                        Color(0xFF94A3B8)
                                    )
                                )
                                MarketIconType.ETHEREUM -> SolidColor(Color(0xFF627EEA).copy(alpha = 0.22f))
                                MarketIconType.TETHER -> SolidColor(Color(0xFF26A17B).copy(alpha = 0.22f))
                                MarketIconType.BITCOIN -> SolidColor(Color(0xFFF7931A).copy(alpha = 0.20f))
                                MarketIconType.USD -> SolidColor(Color(0xFF10B981).copy(alpha = 0.20f))
                                else -> Brush.radialGradient(
                                    listOf(
                                        GoldLight,
                                        GoldPrimary,
                                        GoldDark
                                    )
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(iconCircleBgBrush)
                                .border(
                                    1.dp,
                                    when (effectiveIconType) {
                                        MarketIconType.EUR -> Color(0xFF3B82F6)
                                        MarketIconType.OIL -> Color(0xFFF59E0B)
                                        MarketIconType.SILVER -> Color(0xFFCBD5E1)
                                        MarketIconType.ETHEREUM -> Color(0xFF818CF8)
                                        MarketIconType.TETHER -> Color(0xFF34D399)
                                        MarketIconType.BITCOIN -> Color(0xFFF7931A)
                                        MarketIconType.USD -> Color(0xFF10B981)
                                        else -> GoldLight
                                    },
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            when (effectiveIconType) {
                                MarketIconType.EUR -> {
                                    Text(
                                        text = "€",
                                        color = Color(0xFF60A5FA),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                MarketIconType.OIL -> {
                                    Spacer(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .drawWithCache {
                                                val w = size.width
                                                val h = size.height
                                                val dropPath = Path().apply {
                                                    moveTo(w * 0.5f, h * 0.05f)
                                                    cubicTo(w * 0.95f, h * 0.55f, w * 0.88f, h * 0.95f, w * 0.5f, h * 0.95f)
                                                    cubicTo(w * 0.12f, h * 0.95f, w * 0.05f, h * 0.55f, w * 0.5f, h * 0.05f)
                                                    close()
                                                }
                                                val dropBrush = Brush.verticalGradient(
                                                    listOf(Color(0xFFFBBF24), Color(0xFFD97706), Color(0xFF111827))
                                                )
                                                val highlightColor = Color.White.copy(alpha = 0.55f)
                                                val highlightRadius = w * 0.12f
                                                val highlightCenter = Offset(w * 0.38f, h * 0.46f)
                                                onDrawBehind {
                                                    drawPath(path = dropPath, brush = dropBrush)
                                                    drawCircle(
                                                        color = highlightColor,
                                                        radius = highlightRadius,
                                                        center = highlightCenter
                                                    )
                                                }
                                            }
                                    )
                                }
                                MarketIconType.SILVER -> {
                                    Text(
                                        text = "Ag",
                                        color = Color(0xFF1E293B),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = (-0.5).sp
                                    )
                                }
                                MarketIconType.ETHEREUM -> {
                                    Spacer(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .drawWithCache {
                                                val w = size.width
                                                val h = size.height
                                                val midX = w / 2f

                                                val topPathLeft = Path().apply {
                                                    moveTo(midX, 0f)
                                                    lineTo(w * 0.16f, h * 0.54f)
                                                    lineTo(midX, h * 0.42f)
                                                    close()
                                                }
                                                val topPathRight = Path().apply {
                                                    moveTo(midX, 0f)
                                                    lineTo(w * 0.84f, h * 0.54f)
                                                    lineTo(midX, h * 0.42f)
                                                    close()
                                                }
                                                val botPathLeft = Path().apply {
                                                    moveTo(midX, h * 0.50f)
                                                    lineTo(w * 0.16f, h * 0.60f)
                                                    lineTo(midX, h)
                                                    close()
                                                }
                                                val botPathRight = Path().apply {
                                                    moveTo(midX, h * 0.50f)
                                                    lineTo(w * 0.84f, h * 0.60f)
                                                    lineTo(midX, h)
                                                    close()
                                                }
                                                val c1 = Color(0xFF818CF8).copy(alpha = 0.75f)
                                                val c2 = Color(0xFFE0E7FF)
                                                val c3 = Color(0xFF4F46E5).copy(alpha = 0.80f)
                                                val c4 = Color(0xFFA5B4FC)

                                                onDrawBehind {
                                                    drawPath(topPathLeft, c1)
                                                    drawPath(topPathRight, c2)
                                                    drawPath(botPathLeft, c3)
                                                    drawPath(botPathRight, c4)
                                                }
                                            }
                                    )
                                }
                                MarketIconType.TETHER -> {
                                    Text(
                                        text = "₮",
                                        color = Color(0xFF34D399),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                MarketIconType.BITCOIN -> {
                                    Text("₿", color = Color(0xFFF7931A), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                }
                                MarketIconType.USD -> {
                                    Text("$", color = Color(0xFF10B981), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                }
                                else -> {
                                    if (item.symbolKey.contains("bourse") || item.id.contains("bourse") || item.title.contains("بورس")) {
                                        Icon(
                                            imageVector = Icons.Default.ShowChart,
                                            contentDescription = null,
                                            tint = GoldPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Spacer(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .drawWithCache {
                                                    val outerColor = Color.White.copy(alpha = 0.4f)
                                                    val outerRadius = size.minDimension / 2.8f
                                                    val innerRadius = size.minDimension / 4.5f
                                                    onDrawBehind {
                                                        drawCircle(color = outerColor, radius = outerRadius)
                                                        drawCircle(color = GoldGleam, radius = innerRadius)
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

            // سطر وسط: قیمت زنده بزرگ و بولد
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = item.priceFormatted,
                    color = if (isFlashing) flashColor else colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    modifier = Modifier.graphicsLayer {
                        scaleX = priceScale
                        scaleY = priceScale
                    }
                )

                if (isFlashing) {
                    Box(
                        modifier = Modifier
                            .graphicsLayer { alpha = flashAnim.value }
                            .clip(RoundedCornerShape(6.dp))
                            .background(flashColor.copy(alpha = 0.22f))
                            .border(1.dp, flashColor.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = if (flashDirection == 1) "▲ زنده" else "▼ زنده",
                            color = flashColor,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // سطر درصد تغییرات و مقدار نوسان
            val arrow = if (isPositive) "▲" else "▼"
            val changeAmountAbs = kotlin.math.abs(item.effectiveChangeAmount)
            val formattedChangeText = remember(changeAmountAbs, item.changePercent, item.symbolKey, item.currency) {
                val percentFormatted = PersianFormatters.toPersianDigits(
                    String.format(java.util.Locale.US, "%.2f%%", kotlin.math.abs(item.changePercent))
                )
                if (changeAmountAbs > 0.0) {
                    val amountStr = if (item.symbolKey == "usd" || item.symbolKey == "bitcoin" || item.currency == "دلار") {
                        if (changeAmountAbs < 10.0) {
                            PersianFormatters.toPersianDigits(String.format(java.util.Locale.US, "%.2f", changeAmountAbs))
                        } else {
                            PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(changeAmountAbs))
                        }
                    } else {
                        PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(changeAmountAbs))
                    }
                    "$amountStr ($percentFormatted)"
                } else {
                    percentFormatted
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                if (showIllustration) {
                    // در صورت نمایش عکس پس‌زمینه: کارت پس‌زمینه کوچک برای خوانایی روی تصویر
                    val badgeBgAlpha = if (colors.isDark) 0.14f else 0.16f
                    val badgeBorderAlpha = if (colors.isDark) 0.28f else 0.35f
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(trendColor.copy(alpha = badgeBgAlpha))
                            .border(0.8.dp, trendColor.copy(alpha = badgeBorderAlpha), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.5.dp)
                    ) {
                        Text(
                            text = arrow,
                            color = trendColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = formattedChangeText,
                            color = trendColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                } else {
                    // وقتی عکس پس‌زمینه مخفی است: تغییرات مانند قیمت ساده و بدون کارت/کادر سبز نمایش داده می‌شود
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(vertical = 1.dp)
                    ) {
                        Text(
                            text = arrow,
                            color = trendColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = formattedChangeText,
                            color = trendColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            // نمایش نمودار نوسان در همه کارت‌ها (Sparkline)
            SparklineChart(
                points = item.sparklinePoints,
                lineColor = trendColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
            )
        }
    }
}

/**
 * Quick Action Circle (e.g. تنظیمات, تاریخچه, اسکن فاکتور, تبدیل ارز, قیمت طلا)
 */
@Composable
fun QuickActionCircle(
    title: String,
    icon: ImageVector,
    isCenterGlowing: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (isCenterGlowing) {
            // Main Glowing Emerald Scanner Button (Center of action row)
            val centerBgBrush = remember {
                Brush.radialGradient(
                    listOf(
                        Color(0xFF00E5B8).copy(alpha = 0.4f),
                        Color(0xFF047857),
                        Color(0xFF064E3B)
                    )
                )
            }
            val centerBorderBrush = remember {
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF00E5B8),
                        Color(0x6000E5B8)
                    )
                )
            }
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .drawWithCache {
                        val glowCenter = Offset(size.width / 2f, size.height / 2f)
                        val glowRadius = (size.maxDimension / 2f) + 7.dp.toPx()
                        val glowBrush = Brush.radialGradient(
                            colors = listOf(
                                EmeraldGlow.copy(alpha = 0.28f),
                                EmeraldPrimary.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            center = glowCenter,
                            radius = glowRadius
                        )
                        onDrawBehind {
                            drawCircle(brush = glowBrush, radius = glowRadius, center = glowCenter)
                        }
                    }
                    .clip(CircleShape)
                    .background(centerBgBrush)
                    .border(2.dp, centerBorderBrush, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.QrCodeScanner,
                    contentDescription = title,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        } else {
            // Standard Quick Action Circle
            val colors = LocalAppColors.current
            val standardBgBrush = remember(colors.isGlass, colors.isDark, colors.isHomeGlassLuxury) {
                if (colors.isGlass) {
                    colors.glassCardBrush()
                } else if (colors.isDark) {
                    Brush.verticalGradient(
                        listOf(
                            Color(0xCC1B2E3D),
                            Color(0xCC11212D)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(
                            Color(0xCCFFFFFF),
                            Color(0xCCF3EDE2)
                        )
                    )
                }
            }
            val standardBorderBrush = remember(colors.isGlass, colors.isDark, colors.isHomeGlassLuxury, colors.cardBorder) {
                if (colors.isGlass) {
                    colors.glassBorderBrush()
                } else if (colors.isDark) {
                    SolidColor(CardBorder)
                } else {
                    SolidColor(colors.cardBorder)
                }
            }
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(standardBgBrush)
                    .border(1.dp, standardBorderBrush, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (colors.isDark) TextPrimary else if (colors.isGlass) Color(0xFF0284C7) else colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        val colors = LocalAppColors.current
        Text(
            text = title,
            color = if (isCenterGlowing) {
                if (colors.isDark) EmeraldGlow else Color(0xFF047857)
            } else if (colors.isGlass && !colors.isDark) {
                Color(0xFF334155)
            } else {
                colors.textSecondary
            },
            fontSize = 11.sp,
            fontWeight = if (isCenterGlowing) FontWeight.Bold else FontWeight.Medium
        )
    }
}

/**
 * Bottom Navigation Bar matching the screenshot
 */
@Composable
fun LuxuryBottomNavBar(
    selectedTab: NavigationTab,
    onTabSelected: (NavigationTab) -> Unit,
    isSellerMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val barShape = remember { RoundedCornerShape(24.dp) }
    val isInvoiceExpired = SubscriptionManager.isSubscriptionExpired()
    val context = androidx.compose.ui.platform.LocalContext.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .height(68.dp)
            .frostedGlassCard(
                colors = colors,
                shape = barShape,
                showCornerGoldGlow = colors.isHomeGlassLuxury
            )
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            if (isSellerMode) {
                // حالت فروشنده: خانه، فاکتورها، مشتریان، وضعیت بازار، تنظیمات (دکمه محاسبه‌گر مخفی است)
                BottomNavItem(
                    title = "خانه",
                    icon = Icons.Filled.Home,
                    selected = selectedTab == NavigationTab.HOME,
                    onClick = { onTabSelected(NavigationTab.HOME) }
                )

                BottomNavItem(
                    title = "فاکتورها",
                    icon = if (isInvoiceExpired) Icons.Filled.Lock else Icons.Default.ReceiptLong,
                    selected = if (isInvoiceExpired) false else (selectedTab == NavigationTab.INVOICES),
                    isLocked = isInvoiceExpired,
                    onClick = {
                        if (isInvoiceExpired) {
                            Toast.makeText(context, SubscriptionManager.EXPIRED_MESSAGE, Toast.LENGTH_LONG).show()
                        } else {
                            onTabSelected(NavigationTab.INVOICES)
                        }
                    }
                )

                BottomNavItem(
                    title = "مشتریان",
                    icon = Icons.Filled.Person,
                    selected = selectedTab == NavigationTab.CUSTOMERS,
                    onClick = { onTabSelected(NavigationTab.CUSTOMERS) }
                )

                BottomNavItem(
                    title = "انبار طلا",
                    icon = Icons.Filled.Inventory2,
                    selected = selectedTab == NavigationTab.INVENTORY,
                    onClick = { onTabSelected(NavigationTab.INVENTORY) }
                )

                BottomNavItem(
                    title = "وضعیت بازار",
                    icon = Icons.Filled.Timeline,
                    selected = selectedTab == NavigationTab.MARKET,
                    onClick = { onTabSelected(NavigationTab.MARKET) }
                )

                BottomNavItem(
                    title = "تنظیمات",
                    icon = Icons.Filled.Settings,
                    selected = selectedTab == NavigationTab.SETTINGS,
                    onClick = { onTabSelected(NavigationTab.SETTINGS) }
                )
            } else {
                // حالت عادی: ۵ تب پیش‌فرض
                BottomNavItem(
                    title = "خانه",
                    icon = Icons.Filled.Home,
                    selected = selectedTab == NavigationTab.HOME,
                    onClick = { onTabSelected(NavigationTab.HOME) }
                )

                BottomNavItem(
                    title = "وضعیت بازار",
                    icon = Icons.Filled.Timeline,
                    selected = selectedTab == NavigationTab.MARKET,
                    onClick = { onTabSelected(NavigationTab.MARKET) }
                )

                BottomNavItem(
                    title = "محاسبه‌گر",
                    icon = Icons.Filled.Calculate,
                    selected = selectedTab == NavigationTab.CALCULATOR,
                    onClick = { onTabSelected(NavigationTab.CALCULATOR) }
                )

                BottomNavItem(
                    title = "کیف پول",
                    icon = Icons.Filled.AccountBalanceWallet,
                    selected = selectedTab == NavigationTab.WALLET,
                    onClick = { onTabSelected(NavigationTab.WALLET) }
                )

                BottomNavItem(
                    title = "تنظیمات",
                    icon = Icons.Filled.Settings,
                    selected = selectedTab == NavigationTab.SETTINGS,
                    onClick = { onTabSelected(NavigationTab.SETTINGS) }
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    isLocked: Boolean = false,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    if (selected && !isLocked) {
        // Glowing pill container
        val pillShape = remember { RoundedCornerShape(16.dp) }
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
                .height(46.dp)
                .clip(pillShape)
                .background(pillBgBrush)
                .border(
                    if (colors.isGlass) 1.2.dp else 1.dp,
                    pillBorderBrush,
                    pillShape
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp),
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
                Text(
                    text = title,
                    color = if (colors.isDark) EmeraldGlow else Color(0xFF047857),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (isLocked) Color(0xFF64748B).copy(alpha = 0.6f) else colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = title,
                color = if (isLocked) Color(0xFF64748B).copy(alpha = 0.6f) else colors.textSecondary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/**
 * نشان و لوگوی برند اختصاصی «زرنگر» منطبق با تصویر ارسالی کاربر (image.png):
 * - کادر بیضی کپسولی شکیل با گوشه‌های گرد مایل مدرن
 * - کانتور و بردر دوبل متالیک گرادیان با چرخش رنگ از آبی/فیروزه‌ای نئونی (#38BDF8) در بالا-چپ به طلایی متالیک (#FBBF24 / #F59E0B) در پایین-راست
 * - تایپوگرافی خوشنویسی مدرن فارسی «زرنگر» به رنگ طلایی پررنگ و غنی با گرادیان درخشان
 * - آیکون زیگزاگ صعودی به رنگ آبی/فیروزه‌ای با سرپیکان مثلثی شارپ و دقیق
 */
@Composable
fun ZarnegarBrandedLogoBadge(
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    var clickCount by remember { mutableIntStateOf(0) }
    var lastClickTime by remember { mutableStateOf(0L) }
    val badgeShape = remember { RoundedCornerShape(10.dp) }

    // پس‌زمینه کپسول برند: در تم تیره مشکی عمیق شیشه‌ای، در تم روشن عاجی/سفید گرم شیک و هماهنگ با لایت
    val capsuleBackground = remember(colors.isDark) {
        if (colors.isDark) {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFF0D1824),
                    Color(0xFF070F17)
                ),
                start = Offset(0f, 0f),
                end = Offset(300f, 100f)
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFFFFFF),
                    Color(0xFFF6F9FC)
                ),
                start = Offset(0f, 0f),
                end = Offset(300f, 100f)
            )
        }
    }

    // گرادیان حاشیه: فیروزه‌ای/آبی در بالا-چپ به طلایی/کهربایی در پایین-راست عین تصویر
    val borderBrush = remember(colors.isDark) {
        if (colors.isDark) {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFF38BDF8), // Cyan / Sky Blue
                    Color(0xFF22D3EE),
                    Color(0xFF3B82F6),
                    Color(0xFFEAB308), // Amber / Gold
                    Color(0xFFF59E0B),
                    Color(0xFFFBBF24)
                ),
                start = Offset(0f, 0f),
                end = Offset(320f, 90f)
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFF0284C7), // Sky Blue مشخص در پس‌زمینه روشن
                    Color(0xFF06B6D4),
                    Color(0xFF2563EB),
                    Color(0xFFD97706), // Amber / Gold غنی
                    Color(0xFFB45309)
                ),
                start = Offset(0f, 0f),
                end = Offset(320f, 90f)
            )
        }
    }

    val logoTextStyle = remember(colors.isDark) {
        TextStyle(
            brush = if (colors.isDark) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFFAEB),
                        Color(0xFFFDC642),
                        Color(0xFFE7970C)
                    )
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFD97706),
                        Color(0xFFB45309),
                        Color(0xFF78350F)
                    )
                )
            },
            shadow = if (colors.isDark) {
                androidx.compose.ui.graphics.Shadow(
                    color = Color(0xFF000000).copy(alpha = 0.6f),
                    offset = Offset(0f, 1f),
                    blurRadius = 3f
                )
            } else {
                androidx.compose.ui.graphics.Shadow(
                    color = Color(0xFFFEF3C7),
                    offset = Offset(0f, 1f),
                    blurRadius = 1f
                )
            }
        )
    }

    Box(
        modifier = modifier
            .drawWithCache {
                val baseCorner = 10.dp.toPx()
                val pad = 2.dp.toPx()
                val glowTopLeft = Offset(-pad, -pad + 1.dp.toPx())
                val glowSize = Size(size.width + pad * 2f, size.height + pad * 2f)
                val glowCorner = CornerRadius(baseCorner + pad)
                val glowColor = if (colors.isDark) {
                    Color(0xFF38BDF8).copy(alpha = 0.14f)
                } else {
                    Color(0x140284C7)
                }
                onDrawBehind {
                    drawRoundRect(
                        color = glowColor,
                        topLeft = glowTopLeft,
                        size = glowSize,
                        cornerRadius = glowCorner
                    )
                }
            }
            .clip(badgeShape)
            .background(capsuleBackground)
            .border(
                width = 1.4.dp,
                brush = borderBrush,
                shape = badgeShape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                val now = System.currentTimeMillis()
                if (now - lastClickTime > 3500L) {
                    clickCount = 1
                } else {
                    clickCount++
                }
                lastClickTime = now

                if (clickCount >= 10) {
                    clickCount = 0
                    StoreDetectionManager.forceUnlockAllTwoDayFeatures(context)
                }
            }
            .padding(horizontal = 7.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // نوشته «زرنگر» با فونت بولد و گرادیان طلایی زرد متالیک مطابق تصویر
            Text(
                text = "زرنگر",
                color = if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFB45309),
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.3.sp,
                style = logoTextStyle
            )

            // آیکون پیکان نمودار زیگزاگ صعودی فیروزه‌ای
            ZarnegarTrendArrow(
                modifier = Modifier.size(width = 16.dp, height = 12.dp),
                isDark = colors.isDark
            )
        }
    }
}

/**
 * پیکان نمودار زیگزاگی صعودی فیروزه‌ای اختصاصی درون نشان زرنگر (عیناً مانند تصویر کاربری)
 */
@Composable
private fun ZarnegarTrendArrow(
    modifier: Modifier = Modifier,
    isDark: Boolean = true
) {
    key(isDark) {
        Spacer(
            modifier = modifier.drawWithCache {
                val w = size.width
                val h = size.height
                val strokeColor = if (isDark) Color(0xFF22D3EE) else Color(0xFF0284C7)
                val strokeStyle = Stroke(
                    width = w * 0.17f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
                val path = Path().apply {
                    moveTo(w * 0.06f, h * 0.88f)
                    lineTo(w * 0.42f, h * 0.32f)
                    lineTo(w * 0.58f, h * 0.54f)
                    lineTo(w * 0.86f, h * 0.18f)
                }
                val arrowHead = Path().apply {
                    moveTo(w * 0.52f, h * 0.16f)
                    lineTo(w * 0.96f, h * 0.12f)
                    lineTo(w * 0.92f, h * 0.54f)
                    lineTo(w * 0.78f, h * 0.34f)
                    close()
                }
                onDrawBehind {
                    drawPath(path = path, color = strokeColor, style = strokeStyle)
                    drawPath(path = arrowHead, color = strokeColor)
                }
            }
        )
    }
}

/**
 * سطر انتخاب سریع درصد تخفیف (پریست‌های ۰.۲۵٪ تا ۲٪ با رنگ آبی)
 * به نحوی که درصد انتخاب می‌شود اما مبلغ معادل آن به تومان در تکست‌باکس تخفیف نمایش داده می‌شود
 */
@Composable
fun DiscountPresetPercentageRow(
    currentDiscountAmount: String,
    basePrice: Double,
    onApplyDiscountAmount: (String) -> Unit,
    modifier: Modifier = Modifier,
    customPresets: List<Double>? = null
) {
    val context = LocalContext.current
    var presets by remember(customPresets) {
        mutableStateOf(customPresets ?: com.example.data.preferences.SellerProfilePreferences.getDiscountPresets(context))
    }
    androidx.compose.runtime.DisposableEffect(customPresets) {
        if (customPresets == null) {
            val prefs = context.getSharedPreferences("seller_profile_prefs", android.content.Context.MODE_PRIVATE)
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == null || key == "seller_discount_presets_json") {
                    presets = com.example.data.preferences.SellerProfilePreferences.getDiscountPresets(context)
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose {
                prefs.unregisterOnSharedPreferenceChangeListener(listener)
            }
        } else {
            presets = customPresets
            onDispose { }
        }
    }
    val colors = LocalAppColors.current
    val isDark = colors.isDark

    val primaryAccent = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val selectedBg = Color(0xFF10B981) // Modern Emerald Green
    val unselectedBg = if (isDark) Color(0xFF064E3B).copy(alpha = 0.55f) else Color(0xFFE0F2F1) // Lighter Green
    val unselectedBorder = if (isDark && colors.isGlass) colors.cardBorder else if (isDark) Color(0xFF0284C7).copy(alpha = 0.6f) else Color(0xFF7DD3FC)
    val unselectedText = if (isDark) Color(0xFFBAE6FD) else Color(0xFF0369A1)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(end = 2.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Percent,
                contentDescription = null,
                tint = primaryAccent,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = "درصد تخفیف:",
                fontSize = 11.5.sp,
                color = primaryAccent,
                fontWeight = FontWeight.Bold
            )
        }

        presets.forEach { percent ->
            val expectedAmount = if (basePrice > 0.0) kotlin.math.round(basePrice * (percent / 100.0)).toLong() else 0L
            val currentParsed = PersianFormatters.parseAmount(currentDiscountAmount).toLong()
            val isSelected = currentParsed > 0 && expectedAmount > 0 && kotlin.math.abs(currentParsed - expectedAmount) <= 100

            val label = when (percent) {
                0.25 -> "۰.۲۵٪"
                0.5 -> "۰.۵٪"
                0.75 -> "۰.۷۵٪"
                1.0 -> "۱٪"
                1.25 -> "۱.۲۵٪"
                1.5 -> "۱.۵٪"
                1.75 -> "۱.۷۵٪"
                2.0 -> "۲٪"
                else -> {
                    val formatted = if (percent % 1.0 == 0.0) {
                        percent.toInt().toString()
                    } else {
                        java.text.DecimalFormat("#.##").format(percent)
                    }
                    "${PersianFormatters.toPersianDigits(formatted)}٪"
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) selectedBg else unselectedBg)
                    .border(
                        1.dp,
                        if (isSelected) selectedBg else unselectedBorder,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable {
                        val calculated = if (basePrice > 0.0) kotlin.math.round(basePrice * (percent / 100.0)).toLong() else 0L
                        onApplyDiscountAmount(calculated.toString())
                    }
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) Color.White else unselectedText
                )
            }
        }

        if (PersianFormatters.parseAmount(currentDiscountAmount) > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x22EF4444))
                    .border(1.dp, Color(0x66EF4444), RoundedCornerShape(8.dp))
                    .clickable { onApplyDiscountAmount("0") }
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "حذف تخفیف",
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = "حذف",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFEF4444)
                    )
                }
            }
        }
    }
}

/**
 * تبدیل نمایشی شماره کارت به صورت ۴ رقم ۴ رقم با خط تیره (مثلاً 6037-9917-7115-2844)
 */
class CardNumberVisualTransformation(private val separator: String = "-") : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text.take(16)
        val out = StringBuilder()
        for (i in raw.indices) {
            out.append(raw[i])
            if (i % 4 == 3 && i < 15 && i != raw.lastIndex) {
                out.append(separator)
            }
        }
        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, raw.length)
                if (clamped <= 0) return 0
                val dashesBefore = (clamped - 1) / 4
                return (clamped + dashesBefore).coerceAtMost(out.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, out.length)
                if (clamped <= 0) return 0
                val dashesBefore = clamped / 5
                return (clamped - dashesBefore).coerceIn(0, raw.length)
            }
        }
        return TransformedText(AnnotatedString(out.toString()), offsetMapping)
    }
}

/**
 * تبدیل نمایشی شماره شبا به صورت گروه‌های ۴ تایی با خط تیره (مثلاً IR12-3456-7890-1234-5678-9012)
 */
class ShabaNumberVisualTransformation(private val separator: String = "-") : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text.take(26)
        val out = StringBuilder()
        for (i in raw.indices) {
            out.append(raw[i])
            if (i % 4 == 3 && i < 25 && i != raw.lastIndex) {
                out.append(separator)
            }
        }
        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, raw.length)
                if (clamped <= 0) return 0
                val dashesBefore = (clamped - 1) / 4
                return (clamped + dashesBefore).coerceAtMost(out.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, out.length)
                if (clamped <= 0) return 0
                val dashesBefore = clamped / 5
                return (clamped - dashesBefore).coerceIn(0, raw.length)
            }
        }
        return TransformedText(AnnotatedString(out.toString()), offsetMapping)
    }
}

/**
 * تبدیل نمایشی شماره حساب به صورت گروه‌های ۴ تایی با خط تیره (مثلاً 0102-3456-7890)
 */
class AccountNumberVisualTransformation(private val separator: String = "-") : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text.take(24)
        val out = StringBuilder()
        for (i in raw.indices) {
            out.append(raw[i])
            if (i % 4 == 3 && i < 23 && i != raw.lastIndex) {
                out.append(separator)
            }
        }
        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, raw.length)
                if (clamped <= 0) return 0
                val dashesBefore = (clamped - 1) / 4
                return (clamped + dashesBefore).coerceAtMost(out.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, out.length)
                if (clamped <= 0) return 0
                val dashesBefore = clamped / 5
                return (clamped - dashesBefore).coerceIn(0, raw.length)
            }
        }
        return TransformedText(AnnotatedString(out.toString()), offsetMapping)
    }
}

/**
 * اسپینر ۳ بخشی انتخاب تاریخ شمسی (روز، ماه، سال) با پیش‌فرض روی تاریخ امروز
 */
@Composable
fun PersianDateSpinnerRow(
    selectedDate: String,
    onDateChange: (String) -> Unit,
    label: String = "تاریخ پرداخت:",
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val todayJalali = remember { PersianFormatters.getShamsiDateDaysAgo(0) }

    // تجزیه تاریخ موجود یا استفاده از تاریخ امروز به عنوان پیش‌فرض
    val parsedDate = remember(selectedDate) {
        val clean = PersianFormatters.normalizeToEnglishDigits(selectedDate).trim()
        val parts = clean.split("/", "-")
        if (parts.size >= 3) {
            val y = parts[0].toIntOrNull() ?: todayJalali.year
            val m = parts[1].toIntOrNull() ?: todayJalali.month
            val d = parts[2].toIntOrNull() ?: todayJalali.day
            Triple(y.coerceIn(1390, 1420), m.coerceIn(1, 12), d.coerceIn(1, 31))
        } else {
            Triple(todayJalali.year, todayJalali.month, todayJalali.day)
        }
    }

    var currentYear by remember(parsedDate) { mutableIntStateOf(parsedDate.first) }
    var currentMonth by remember(parsedDate) { mutableIntStateOf(parsedDate.second) }
    var currentDay by remember(parsedDate) { mutableIntStateOf(parsedDate.third) }

    var isDayExpanded by remember { mutableStateOf(false) }
    var isMonthExpanded by remember { mutableStateOf(false) }
    var isYearExpanded by remember { mutableStateOf(false) }

    val daysList = (1..31).toList()
    val monthsList = (1..12).toList()
    val startYear = (todayJalali.year - 5).coerceAtLeast(1395)
    val endYear = (todayJalali.year + 5).coerceAtMost(1415)
    val yearsList = (startYear..endYear).toList()

    fun updateAndNotify(y: Int, m: Int, d: Int) {
        val formatted = "${y}/${m.toString().padStart(2, '0')}/${d.toString().padStart(2, '0')}"
        onDateChange(PersianFormatters.toPersianDigits(formatted))
    }

    LaunchedEffect(selectedDate) {
        if (selectedDate.isBlank()) {
            updateAndNotify(todayJalali.year, todayJalali.month, todayJalali.day)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (label.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DateRange,
                    contentDescription = null,
                    tint = EmeraldGlow,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textSecondary
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // ۱. اسپینر روز
            Box(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.inputBackground)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                        .clickable { isDayExpanded = true }
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = PersianFormatters.toPersianDigits(currentDay.toString()),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = isDayExpanded,
                    onDismissRequest = { isDayExpanded = false },
                    modifier = Modifier
                        .heightIn(max = 240.dp)
                        .background(colors.cardElevated)
                ) {
                    daysList.forEach { d ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = PersianFormatters.toPersianDigits(d.toString()),
                                    fontSize = 12.sp,
                                    fontWeight = if (d == currentDay) FontWeight.Bold else FontWeight.Normal,
                                    color = if (d == currentDay) EmeraldGlow else colors.textPrimary
                                )
                            },
                            onClick = {
                                currentDay = d
                                isDayExpanded = false
                                updateAndNotify(currentYear, currentMonth, d)
                            }
                        )
                    }
                }
            }

            // ۲. اسپینر ماه
            Box(modifier = Modifier.weight(1.3f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.inputBackground)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                        .clickable { isMonthExpanded = true }
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = PersianFormatters.getPersianMonthName(currentMonth),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = isMonthExpanded,
                    onDismissRequest = { isMonthExpanded = false },
                    modifier = Modifier
                        .heightIn(max = 240.dp)
                        .background(colors.cardElevated)
                ) {
                    monthsList.forEach { m ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = PersianFormatters.getPersianMonthName(m),
                                    fontSize = 12.sp,
                                    fontWeight = if (m == currentMonth) FontWeight.Bold else FontWeight.Normal,
                                    color = if (m == currentMonth) EmeraldGlow else colors.textPrimary
                                )
                            },
                            onClick = {
                                currentMonth = m
                                isMonthExpanded = false
                                updateAndNotify(currentYear, m, currentDay)
                            }
                        )
                    }
                }
            }

            // ۳. اسپینر سال
            Box(modifier = Modifier.weight(1.1f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.inputBackground)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                        .clickable { isYearExpanded = true }
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = PersianFormatters.toPersianDigits(currentYear.toString()),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = isYearExpanded,
                    onDismissRequest = { isYearExpanded = false },
                    modifier = Modifier
                        .heightIn(max = 240.dp)
                        .background(colors.cardElevated)
                ) {
                    yearsList.forEach { y ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = PersianFormatters.toPersianDigits(y.toString()),
                                    fontSize = 12.sp,
                                    fontWeight = if (y == currentYear) FontWeight.Bold else FontWeight.Normal,
                                    color = if (y == currentYear) EmeraldGlow else colors.textPrimary
                                )
                            },
                            onClick = {
                                currentYear = y
                                isYearExpanded = false
                                updateAndNotify(y, currentMonth, currentDay)
                            }
                        )
                    }
                }
            }
        }
    }
}


