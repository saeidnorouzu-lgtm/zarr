package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme =
    darkColorScheme(
        primary = EmeraldGlow,
        onPrimary = Color(0xFF022C22),
        primaryContainer = EmeraldDark,
        onPrimaryContainer = Color(0xFFD1FAE5),
        secondary = CyanAccent,
        onSecondary = Color(0xFF083344),
        secondaryContainer = Color(0xFF164E63),
        onSecondaryContainer = Color(0xFFCFFAFE),
        tertiary = GoldLight,
        onTertiary = Color(0xFF451A03),
        tertiaryContainer = GoldDark,
        onTertiaryContainer = Color(0xFFFEF3C7),
        background = BgDeepDark,
        onBackground = TextPrimary,
        surface = BgCardDark,
        onSurface = TextPrimary,
        surfaceVariant = BgCardElevated,
        onSurfaceVariant = TextSecondary,
        outline = CardBorder,
        outlineVariant = CardBorderHighlight
    )

private val LightColorScheme =
    lightColorScheme(
        primary = Color(0xFF059669),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD1FAE5),
        onPrimaryContainer = Color(0xFF022C22),
        secondary = Color(0xFF0284C7),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE0F2FE),
        onSecondaryContainer = Color(0xFF0C4A6E),
        tertiary = Color(0xFFD97706),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFEF3C7),
        onTertiaryContainer = Color(0xFF78350F),
        background = Color(0xFFFAF8F2),
        onBackground = Color(0xFF1E293B),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1E293B),
        surfaceVariant = Color(0xFFFDFBF7),
        onSurfaceVariant = Color(0xFF475569),
        outline = Color(0xFFBAE6FD),
        outlineVariant = Color(0xFF7DD3FC)
    )

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false,
    isGlass: Boolean = false,
    wallpaperPresetId: String = "default",
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val appColors = resolveAppColors(isDark = darkTheme, isGlass = isGlass)
    val colorScheme = when {
        darkTheme && isGlass -> DarkColorScheme.copy(
            surface = Color(0xFF121417),
            surfaceVariant = Color(0xFF16181C),
            outline = appColors.inputBorder,
            outlineVariant = appColors.cardBorder
        )
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val isTopLight = when (wallpaperPresetId) {
        "luminous_cyan_flow", "white_gold_silk", "golden_satin_bokeh" -> true
        "radiant_golden_waves", "deep_obsidian_gold", "cyan_cyber_glow", "emerald_night" -> false
        else -> !darkTheme
    }

    val isBottomLight = !darkTheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = isTopLight
                insetsController.isAppearanceLightNavigationBars = isBottomLight
            }
        }
    }

    CompositionLocalProvider(LocalAppColors provides appColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}


