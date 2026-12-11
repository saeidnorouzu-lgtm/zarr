package com.example.ui.screens

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.GoldCalculationResult
import com.example.data.model.GoldType
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.*
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculationDetailsBottomSheet(
    goldType: GoldType,
    goldPriceStr: String,
    weightStr: String,
    wagePercentStr: String,
    profitPercentStr: String,
    taxPercentStr: String,
    result: GoldCalculationResult?,
    onDismiss: () -> Unit,
    onExportPdf: () -> Unit,
    onSaveToHistory: () -> Unit,
    isSellerMode: Boolean = false,
    systemBottomInset: Dp = 0.dp
) {
    val goldPrice = PersianFormatters.parseToman(goldPriceStr)
    val weight = PersianFormatters.parseAmount(weightStr)
    val wagePercent = PersianFormatters.parseAmount(wagePercentStr)
    val profitPercent = PersianFormatters.parseAmount(profitPercentStr)
    val taxPercent = PersianFormatters.parseAmount(taxPercentStr)

    // Ensure safe distance from Android 16 system navigation bar (3-button or gesture)
    val effectiveBottomInset = if (systemBottomInset > 0.dp) systemBottomInset else 60.dp
    val colors = LocalAppColors.current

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
            val configuration = LocalConfiguration.current
            val isLandscapeTablet = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE &&
                configuration.smallestScreenWidthDp >= 600
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onDismiss() }
                    .statusBarsPadding()
                    .padding(bottom = effectiveBottomInset),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(if (isLandscapeTablet) 0.70f else 1f)
                        .fillMaxHeight(0.92f)
                        .border(
                            width = if (colors.isGlass) 1.2.dp else 1.dp,
                            brush = if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder),
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* absorb clicks inside the sheet */ },
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = colors.sheetBackground,
                    tonalElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding()
                    ) {
                        // Header (RTL: Title & Icon on Right, Close button on Left)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FormatListNumbered,
                                    contentDescription = null,
                                    tint = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "جزئیات محاسبه (${goldType.title})",
                                    color = colors.textPrimary,
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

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
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        if (result != null) {
                            // Scrollable list of detail calculation items taking available space
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Section 1: قیمت طلا
                                DetailCalculationCard(
                                    title = "قیمت طلا",
                                    amount = PersianFormatters.formatCurrency(result.rawGoldValue),
                                    formulaName = "وزن × قیمت هر گرم طلا",
                                    calculationStep = "${PersianFormatters.formatCurrency(goldPrice)} تومان × ${PersianFormatters.toPersianDigits(weightStr)} گرم",
                                    accentColor = if (colors.isDark) GoldLight else GoldLight
                                )

                                // Section 2: اجرت
                                DetailCalculationCard(
                                    title = "اجرت ساخت",
                                    amount = PersianFormatters.formatCurrency(result.wageAmount),
                                    formulaName = "قیمت طلای خام × درصد اجرت ساخت",
                                    calculationStep = "${PersianFormatters.formatCurrency(result.rawGoldValue)} تومان × ${PersianFormatters.toPersianDigits(wagePercentStr)}٪",
                                    accentColor = Color(0xFFA78BFA)
                                )

                                // Section 3: سود فروشگاه
                                DetailCalculationCard(
                                    title = "سود فروشگاه",
                                    amount = PersianFormatters.formatCurrency(result.profitAmount),
                                    formulaName = "(قیمت طلا + اجرت ساخت) × درصد سود فروشگاه",
                                    calculationStep = "(${PersianFormatters.formatCurrency(result.rawGoldValue)} + ${PersianFormatters.formatCurrency(result.wageAmount)}) × ${PersianFormatters.toPersianDigits(profitPercentStr)}٪",
                                    accentColor = if (colors.isDark) EmeraldGlow else EmeraldPrimary
                                )

                                // Section 4: ارزش افزوده
                                DetailCalculationCard(
                                    title = "ارزش افزوده (مالیات)",
                                    amount = PersianFormatters.formatCurrency(result.taxAmount),
                                    formulaName = "(سود فروشگاه + اجرت ساخت) × درصد مالیات ارزش افزوده",
                                    calculationStep = "(${PersianFormatters.formatCurrency(result.profitAmount)} + ${PersianFormatters.formatCurrency(result.wageAmount)}) × ${PersianFormatters.toPersianDigits(taxPercentStr)}٪",
                                    accentColor = if (colors.isDark) CyanAccent else Color(0xFF0284C7)
                                )

                                // Summary Totals Card
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .frostedGlassCard(colors, RoundedCornerShape(16.dp))
                                        .padding(14.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        // پرداختی بابت خرید (Label on Right, Amount on Left in RTL)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "پرداختی بابت خرید (قیمت تمام‌شده):",
                                                color = colors.textPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            SelectionContainer {
                                                Text(
                                                    text = "${PersianFormatters.formatCurrency(result.finalSellPrice)} تومان",
                                                    color = if (colors.isDark) EmeraldGlow else EmeraldPrimary,
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }

                                        HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

                                        // دریافتی بابت فروش (Label on Right, Amount on Left in RTL)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "دریافتی بابت فروش (ارزش خام):",
                                                color = colors.textSecondary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            SelectionContainer {
                                                Text(
                                                    text = "${PersianFormatters.formatCurrency(result.finalBuyPrice)} تومان",
                                                    color = if (colors.isDark) GoldLight else Color(0xFFB45309),
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // Action Buttons (Inside Scrollable Column - fully responsive, never cut off)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = onExportPdf,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = EmeraldPrimary
                                        )
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PictureAsPdf,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "ارسال بصورت PDF",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp
                                            )
                                        }
                                    }

                                    if (!isSellerMode) {
                                        OutlinedButton(
                                            onClick = onSaveToHistory,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = EmeraldGlow
                                            ),
                                            border = BorderStroke(1.dp, EmeraldGlow.copy(alpha = 0.6f))
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.BookmarkBorder,
                                                    contentDescription = null,
                                                    tint = EmeraldGlow,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "اضافه به دارایی‌ها",
                                                    color = EmeraldGlow,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                    }
                                }

                                // Safe padding at the end of the scrollable content to ensure buttons are 100% visible and clear of system navigation bar
                                Spacer(modifier = Modifier.height(48.dp))
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "محاسبه‌ای جهت نمایش وجود ندارد",
                                    color = TextSecondary,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailCalculationCard(
    title: String,
    amount: String,
    formulaName: String,
    calculationStep: String,
    accentColor: Color
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .frostedGlassCard(colors, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Row 1: Title on Right (First child in RTL) & Main Amount on Left (Second child in RTL)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold
                )
                SelectionContainer {
                    Text(
                        text = "$amount تومان",
                        color = accentColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Thin underline
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(accentColor.copy(alpha = 0.35f))
            )

            // Formula label (Starts on Right in RTL)
            Text(
                text = formulaName,
                color = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                style = TextStyle(
                    textDirection = TextDirection.Rtl,
                    textAlign = TextAlign.Start
                )
            )

            // Step calculation numbers (centered with RTL direction)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (colors.isDark) Color(0xFF0F1E2A) else Color(0xFFF1F5F9))
                    .padding(vertical = 6.dp, horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = calculationStep,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(
                        textDirection = TextDirection.Rtl,
                        textAlign = TextAlign.Center
                    )
                )
            }
        }
    }
}
