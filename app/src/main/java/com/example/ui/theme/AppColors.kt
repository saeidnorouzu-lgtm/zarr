package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Modern Design System Colors supporting Dark & Light themes,
 * Frosted matte glassmorphic cards, and distinctive input styling.
 */
data class AppColors(
    val isDark: Boolean,
    val isGlass: Boolean,
    val background: Color,
    val backgroundSecondary: Color,
    val cardBackground: Color,
    val cardElevated: Color,
    val cardBorder: Color,
    val cardBorderHighlight: Color,
    val inputBackground: Color,
    val inputBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val primaryAccent: Color,
    val goldAccent: Color,
    val cyanAccent: Color,
    val bottomNavBg: Color,
    val bottomNavBorder: Color,
    val headerSurface: Color,
    val chipSelectedBg: Color,
    val sheetBackground: Color,
    val isHomeGlassLuxury: Boolean = false
)

/**
 * Dark Luxury Palette (Obsidian, Emerald & Gold)
 */
val DarkAppColorsBase = AppColors(
    isDark = true,
    isGlass = false,
    background = Color(0xFF091118),
    backgroundSecondary = Color(0xFF0C1721),
    cardBackground = Color(0xCC0F1D28),
    cardElevated = Color(0xCC142432),
    cardBorder = Color(0xFF1E3547),
    cardBorderHighlight = Color(0xFF2E4D65),
    inputBackground = Color(0xFF0C1721),
    inputBorder = Color(0xFF1F384C),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    textMuted = Color(0xFF64748B),
    primaryAccent = Color(0xFF00E5B8),
    goldAccent = Color(0xFFFBBF24),
    cyanAccent = Color(0xFF06B6D4),
    bottomNavBg = Color(0xF20F1D28),
    bottomNavBorder = Color(0xFF1E3547),
    headerSurface = Color(0xFF142432),
    chipSelectedBg = Color(0x3300E5B8),
    sheetBackground = Color(0xFF0F1D28)
)

/**
 * Light Luxury Palette:
 * - Background: Soft warm ivory white with delicate champagne gold undertones (#FAF8F2)
 * - Text boxes: Clearly distinct from main background (#EDE4D3) with warm golden border (#D3C1A3)
 * - Typography: High-contrast deep slate (#1E293B) for crisp legibility
 */
val LightAppColorsBase = AppColors(
    isDark = false,
    isGlass = false,
    background = Color(0xFFFAF8F2),
    backgroundSecondary = Color(0xFFF4EFE6),
    cardBackground = Color(0xCCFFFFFF),
    cardElevated = Color(0xCCFFFFFF),
    cardBorder = Color(0xFFBAE6FD),
    cardBorderHighlight = Color(0xFF7DD3FC),
    inputBackground = Color(0xFFFFFFFF),
    inputBorder = Color(0xFFBAE6FD),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF334155),
    textMuted = Color(0xFF64748B),
    primaryAccent = Color(0xFF059669),
    goldAccent = Color(0xFFD97706),
    cyanAccent = Color(0xFF0284C7),
    bottomNavBg = Color(0xFFFFFFFF),
    bottomNavBorder = Color(0xFFBAE6FD),
    headerSurface = Color(0xFFFFFFFF),
    chipSelectedBg = Color(0x29059669),
    sheetBackground = Color(0xFFFFFFFF)
)

/**
 * Dynamic resolution taking frosted matte glassmorphism into account
 */
fun resolveAppColors(isDark: Boolean, isGlass: Boolean): AppColors {
    return if (isDark) {
        if (isGlass) {
            DarkAppColorsBase.copy(
                isGlass = true,
                cardBackground = Color(0xCC121417),
                cardElevated = Color(0xD416181C),
                cardBorder = Color(0x88C4A259),
                cardBorderHighlight = Color(0xB5D9B86C),
                inputBackground = Color(0xA6101215),
                inputBorder = Color(0x6BA68D58),
                bottomNavBg = Color(0xDE101215),
                bottomNavBorder = Color(0x88C4A259),
                headerSurface = Color(0xCC141619),
                sheetBackground = Color(0xF50E1013),
                textSecondary = Color(0xFFA0B3C6) // Clearer, more readable secondary label text
            )
        } else {
            DarkAppColorsBase.copy(isGlass = false)
        }
    } else {
        if (isGlass) {
            LightAppColorsBase.copy(
                isGlass = true,
                cardBackground = Color(0xB5FFFFFF),
                cardElevated = Color(0xC8FFFFFF),
                cardBorder = Color(0x60BAE6FD), // Soft subtle translucent glass border for Light Glass
                cardBorderHighlight = Color(0x907DD3FC),
                inputBackground = Color(0x95FFFFFF),
                inputBorder = Color(0x7038BDF8),
                textPrimary = Color(0xFF0F172A),
                textSecondary = Color(0xFF334155),
                textMuted = Color(0xFF64748B),
                bottomNavBg = Color(0xE8FFFFFF),
                bottomNavBorder = Color(0x6038BDF8),
                headerSurface = Color(0xF0FFFFFF),
                sheetBackground = Color(0xF8F8FAFC)
            )
        } else {
            LightAppColorsBase.copy(isGlass = false)
        }
    }
}

fun AppColors.forHomeDarkGlassLuxury(): AppColors {
    if (!isDark || !isGlass) return this
    return copy(
        isHomeGlassLuxury = true,
        cardBackground = Color(0xCC121417),
        cardElevated = Color(0xD416181C),
        cardBorder = Color(0x88C4A259),
        cardBorderHighlight = Color(0xB5D9B86C),
        inputBackground = Color(0xA6101215),
        inputBorder = Color(0x6BA68D58),
        bottomNavBg = Color(0xDE101215),
        bottomNavBorder = Color(0x88C4A259),
        headerSurface = Color(0xCC141619)
    )
}

/**
 * Pre-cached static brushes to eliminate runtime allocations during scrolling
 */
object GlassBrushes {
    val darkCardBrush = Brush.verticalGradient(
        listOf(
            Color(0xC916181C), // Top: deep obsidian charcoal (reduced transparency)
            Color(0xC2111316), // Middle: rich charcoal glass
            Color(0xD10B0C0E)  // Bottom: deep obsidian base
        )
    )

    val homeDarkCardBrush = Brush.verticalGradient(
        listOf(
            Color(0xC916181C), // Top: deep obsidian charcoal (reduced transparency)
            Color(0xC2111316), // Middle: rich charcoal glass
            Color(0xD10B0C0E)  // Bottom: deep obsidian base
        )
    )

    val homeDarkInnerCardBrush = Brush.verticalGradient(
        listOf(
            Color(0xCF131518),
            Color(0xD60D0F12)
        )
    )

    val lightCardBrush = Brush.verticalGradient(
        listOf(
            Color(0xD0FFFFFF),
            Color(0xA0FFFFFF),
            Color(0x80F0F9FF)
        )
    )

    val darkBorderBrush = Brush.verticalGradient(
        listOf(
            Color(0x8FC9A65C), // Top: soft matte warm gold
            Color(0x5CA48647), // Middle: muted antique gold
            Color(0x75B89652)  // Bottom: gentle matte gold
        )
    )

    val homeDarkBorderBrush = Brush.verticalGradient(
        listOf(
            Color(0x8FC9A65C), // Top: soft matte warm gold
            Color(0x5CA48647), // Middle: muted antique gold
            Color(0x75B89652)  // Bottom: gentle matte gold
        )
    )

    val homeDarkInnerBorderBrush = Brush.verticalGradient(
        listOf(
            Color(0x66B09356),
            Color(0x3E7D683D),
            Color(0x52967D49)
        )
    )

    val lightBorderBrush = Brush.verticalGradient(
        listOf(
            Color(0xD0FFFFFF),
            Color(0x60BAE6FD),
            Color(0x3594A3B8)
        )
    )
}

/**
 * Translucent dark oceanic frosted glass brush - cached
 */
fun AppColors.glassCardBrush(): Brush {
    return if (isGlass) {
        if (isDark) {
            if (isHomeGlassLuxury) GlassBrushes.homeDarkCardBrush else GlassBrushes.darkCardBrush
        } else {
            GlassBrushes.lightCardBrush
        }
    } else {
        Brush.verticalGradient(listOf(cardElevated, cardElevated))
    }
}

/**
 * Luminous cyan-blue or home matte-gold glass border brush - cached
 */
fun AppColors.glassBorderBrush(): Brush {
    return if (isGlass) {
        if (isDark) {
            if (isHomeGlassLuxury) GlassBrushes.homeDarkBorderBrush else GlassBrushes.darkBorderBrush
        } else {
            GlassBrushes.lightBorderBrush
        }
    } else {
        SolidColor(cardBorder)
    }
}

/**
 * High-performance hardware-accelerated card styling:
 * - Optimized for smooth 60/90/120 Hz list scrolling without GC churn or GPU overdraw.
 */
fun Modifier.frostedGlassCard(
    colors: AppColors,
    shape: Shape = RoundedCornerShape(18.dp),
    borderWidth: Dp = 1.2.dp,
    borderBrush: Brush? = null,
    showCornerGoldGlow: Boolean = false,
    isInnerCard: Boolean = false
): Modifier {
    val useHomeGoldGlass = colors.isGlass && colors.isDark && colors.isHomeGlassLuxury
    val outerGlowModifier = if (useHomeGoldGlass && showCornerGoldGlow) {
        Modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val inset = 16.dp.toPx()
            val glowRadius = 36.dp.toPx()
            val c1 = Offset(inset, inset)
            val c2 = Offset((w - inset).coerceAtLeast(0f), inset)
            val c3 = Offset(inset, (h - inset).coerceAtLeast(0f))
            val c4 = Offset((w - inset).coerceAtLeast(0f), (h - inset).coerceAtLeast(0f))
            val b1 = Brush.radialGradient(
                colors = listOf(Color(0x1CD4AF37), Color(0x0BC4A04E), Color.Transparent),
                center = c1,
                radius = glowRadius
            )
            val b2 = Brush.radialGradient(
                colors = listOf(Color(0x1CD4AF37), Color(0x0BC4A04E), Color.Transparent),
                center = c2,
                radius = glowRadius
            )
            val b3 = Brush.radialGradient(
                colors = listOf(Color(0x1CD4AF37), Color(0x0BC4A04E), Color.Transparent),
                center = c3,
                radius = glowRadius
            )
            val b4 = Brush.radialGradient(
                colors = listOf(Color(0x1CD4AF37), Color(0x0BC4A04E), Color.Transparent),
                center = c4,
                radius = glowRadius
            )
            onDrawBehind {
                drawCircle(brush = b1, radius = glowRadius, center = c1)
                drawCircle(brush = b2, radius = glowRadius, center = c2)
                drawCircle(brush = b3, radius = glowRadius, center = c3)
                drawCircle(brush = b4, radius = glowRadius, center = c4)
            }
        }
    } else Modifier

    val innerGlowModifier = if (useHomeGoldGlass && showCornerGoldGlow) {
        Modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val innerRadius = 110.dp.toPx()
            val cTopLeft = Offset.Zero
            val cTopRight = Offset(w, 0f)
            val cBottomLeft = Offset(0f, h)
            val cBottomRight = Offset(w, h)
            val gTL = Brush.radialGradient(
                colors = listOf(Color(0x17D4AF37), Color(0x07B89446), Color.Transparent),
                center = cTopLeft,
                radius = innerRadius
            )
            val gTR = Brush.radialGradient(
                colors = listOf(Color(0x17D4AF37), Color(0x07B89446), Color.Transparent),
                center = cTopRight,
                radius = innerRadius
            )
            val gBL = Brush.radialGradient(
                colors = listOf(Color(0x17D4AF37), Color(0x07B89446), Color.Transparent),
                center = cBottomLeft,
                radius = innerRadius
            )
            val gBR = Brush.radialGradient(
                colors = listOf(Color(0x17D4AF37), Color(0x07B89446), Color.Transparent),
                center = cBottomRight,
                radius = innerRadius
            )
            onDrawBehind {
                drawCircle(brush = gTL, radius = innerRadius, center = cTopLeft)
                drawCircle(brush = gTR, radius = innerRadius, center = cTopRight)
                drawCircle(brush = gBL, radius = innerRadius, center = cBottomLeft)
                drawCircle(brush = gBR, radius = innerRadius, center = cBottomRight)
            }
        }
    } else Modifier

    val resolvedCardBrush = if (colors.isGlass) {
        when {
            !colors.isDark -> GlassBrushes.lightCardBrush
            useHomeGoldGlass -> if (isInnerCard) GlassBrushes.homeDarkInnerCardBrush else GlassBrushes.homeDarkCardBrush
            else -> if (isInnerCard) GlassBrushes.homeDarkInnerCardBrush else GlassBrushes.darkCardBrush
        }
    } else null

    val resolvedBorderBrush = borderBrush ?: if (colors.isGlass) {
        when {
            !colors.isDark -> GlassBrushes.lightBorderBrush
            useHomeGoldGlass -> if (isInnerCard) GlassBrushes.homeDarkInnerBorderBrush else GlassBrushes.homeDarkBorderBrush
            else -> if (isInnerCard) GlassBrushes.homeDarkInnerBorderBrush else GlassBrushes.darkBorderBrush
        }
    } else {
        SolidColor(colors.cardBorder)
    }

    return this
        .then(outerGlowModifier)
        .clip(shape)
        .then(
            if (resolvedCardBrush != null) {
                Modifier
                    .background(resolvedCardBrush, shape)
                    .then(innerGlowModifier)
                    .border(borderWidth, resolvedBorderBrush, shape)
            } else {
                Modifier
                    .background(colors.cardBackground, shape)
                    .border(borderWidth, resolvedBorderBrush, shape)
            }
        )
}

@Composable
fun Modifier.frostedGlassCard(
    shape: Shape = RoundedCornerShape(18.dp),
    borderWidth: Dp = 1.2.dp,
    borderBrush: Brush? = null,
    showCornerGoldGlow: Boolean = false,
    isInnerCard: Boolean = false
): Modifier {
    val colors = LocalAppColors.current
    return this.frostedGlassCard(colors, shape, borderWidth, borderBrush, showCornerGoldGlow, isInnerCard)
}

val LocalAppColors = staticCompositionLocalOf { DarkAppColorsBase }

object AppTheme {
    val colors: AppColors
        @Composable
        get() = LocalAppColors.current
}
