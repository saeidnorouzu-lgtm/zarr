package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

enum class WallpaperPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val isLightFriendly: Boolean = true,
    val isDarkFriendly: Boolean = true
) {
    DEFAULT(
        id = "default",
        title = "ساده تم (استاندارد)",
        subtitle = "پس‌زمینه مینیمال متناسب با تم انتخابی"
    ),
    LUMINOUS_CYAN_FLOW(
        id = "luminous_cyan_flow",
        title = "خطوط درخشان روشن (بلورین)",
        subtitle = "پرتوها و امواج نورانی سفید و آبی روشن مشابه تصویر"
    ),
    GOLDEN_SATIN_BOKEH(
        id = "golden_satin_bokeh",
        title = "حریر زرین و بوکه طلایی (لوکس)",
        subtitle = "روبان‌های ابریشمی مورب طلایی با بوکه‌های درخشان و ذرات نورانی"
    ),
    RADIANT_GOLDEN_WAVES(
        id = "radiant_golden_waves",
        title = "خطوط طلای درخشان (تابناک)",
        subtitle = "امواج درخشان و خطوط پرتوهای طلایی خیره‌کننده"
    ),
    WHITE_GOLD_SILK(
        id = "white_gold_silk",
        title = "ابریشم سفید و طلای ملایم",
        subtitle = "سفید عاجی با موج‌های گرادیانت طلایی شامپاینی"
    ),
    DARK_GOLD_OBSIDIAN(
        id = "dark_gold_obsidian",
        title = "آبسیدین و طلای شب",
        subtitle = "مشکی مخملی عمیق با تلألو ذرات طلایی"
    ),
    ROYAL_AMBER_GOLD(
        id = "royal_amber_gold",
        title = "شمش طلای سلطنتی و کهربا",
        subtitle = "گرادیانت درخشان و گرم کهربایی و طلای خالص"
    ),
    PEARL_CHAMPAGNE(
        id = "pearl_champagne",
        title = "مروارید کریستال و طلا",
        subtitle = "سفید صدفی براق با پرتوهای طلایی روشن"
    ),
    EMERALD_GOLD_AURA(
        id = "emerald_gold_aura",
        title = "زمرد کیهانی و طلا",
        subtitle = "زمینه تیره با هاله‌های سبز زمردی و طلایی"
    ),
    CUSTOM_PHOTO(
        id = "custom_photo",
        title = "تصویر دلخواه گالری",
        subtitle = "عکس شخصی انتخابی از گوشی شما"
    );

    companion object {
        fun fromId(id: String): WallpaperPreset {
            return entries.find { it.id == id } ?: DEFAULT
        }
    }
}

private fun CacheDrawScope.cacheWallpaperBitmap(
    drawContent: DrawScope.() -> Unit
): DrawResult {
    val widthPx = size.width.toInt()
    val heightPx = size.height.toInt()
    if (widthPx <= 0 || heightPx <= 0) {
        return onDrawBehind { }
    }
    val cachedBitmap = try {
        val bitmap = ImageBitmap(widthPx, heightPx)
        val canvas = Canvas(bitmap)
        CanvasDrawScope().draw(
            density = this,
            layoutDirection = layoutDirection,
            canvas = canvas,
            size = size
        ) {
            drawContent()
        }
        bitmap
    } catch (_: Throwable) {
        null
    }
    return if (cachedBitmap != null) {
        onDrawBehind {
            drawImage(cachedBitmap)
        }
    } else {
        onDrawBehind {
            drawContent()
        }
    }
}

/**
 * High-performance hardware-accelerated background renderer
 * Cached Brushes & offscreen-cached vector wallpapers for smooth 90/120fps scrolling
 */
@Composable
fun HomeScreenBackgroundRenderer(
    presetId: String,
    customUri: String?,
    isDark: Boolean,
    isGlass: Boolean,
    modifier: Modifier = Modifier
) {
    val preset = WallpaperPreset.fromId(presetId)

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer()
    ) {
        when (preset) {
            WallpaperPreset.LUMINOUS_CYAN_FLOW -> {
                LuminousCyanFlowBackground(isGlass = isGlass)
            }

            WallpaperPreset.GOLDEN_SATIN_BOKEH -> {
                GoldenSatinBokehBackground(isGlass = isGlass)
            }

            WallpaperPreset.RADIANT_GOLDEN_WAVES -> {
                RadiantGoldenWavesBackground(isGlass = isGlass)
            }

            WallpaperPreset.CUSTOM_PHOTO -> {
                if (!customUri.isNullOrEmpty()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(Uri.parse(customUri))
                            .crossfade(true)
                            .build(),
                        contentDescription = "پس‌زمینه دلخواه",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Protective scrim for readability
                    val scrimColor = remember(isDark, isGlass) {
                        if (isDark) {
                            Color.Black.copy(alpha = if (isGlass) 0.55f else 0.72f)
                        } else {
                            Color.White.copy(alpha = if (isGlass) 0.55f else 0.72f)
                        }
                    }
                    Spacer(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(scrimColor)
                    )
                } else {
                    DefaultThemeBackground(isDark = isDark)
                }
            }

            WallpaperPreset.DARK_GOLD_OBSIDIAN -> {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val baseBrush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF060D13),
                                    Color(0xFF0C1924),
                                    Color(0xFF14221A),
                                    Color(0xFF1F1A0E),
                                    Color(0xFF091219)
                                )
                            )
                            val glowBrush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0x3DFBBF24),
                                    Color(0x15F59E0B),
                                    Color.Transparent
                                ),
                                radius = 950f
                            )
                            onDrawBehind {
                                drawRect(brush = baseBrush)
                                drawRect(brush = glowBrush)
                            }
                        }
                )
            }

            WallpaperPreset.WHITE_GOLD_SILK -> {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val baseBrush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFFFFFFFF),
                                    Color(0xFFFAF6ED),
                                    Color(0xFFF6F0E2),
                                    Color(0xFFFAF7F0),
                                    Color(0xFFFFFDF8)
                                )
                            )
                            val glowBrush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0x45FBBF24),
                                    Color(0x22F59E0B),
                                    Color.Transparent
                                ),
                                radius = 900f
                            )
                            onDrawBehind {
                                drawRect(brush = baseBrush)
                                drawRect(brush = glowBrush)
                            }
                        }
                )
            }

            WallpaperPreset.ROYAL_AMBER_GOLD -> {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val baseBrush = if (isDark) {
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFF090E14),
                                        Color(0xFF1C1A12),
                                        Color(0xFF2E2410),
                                        Color(0xFF15181D),
                                        Color(0xFF080C10)
                                    )
                                )
                            } else {
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFFFFFDF9),
                                        Color(0xFFF9F1E2),
                                        Color(0xFFF3E5CB),
                                        Color(0xFFFBF7EE),
                                        Color(0xFFFAF5EC)
                                    )
                                )
                            }
                            onDrawBehind {
                                drawRect(brush = baseBrush)
                            }
                        }
                )
            }

            WallpaperPreset.PEARL_CHAMPAGNE -> {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val baseBrush = Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFFFFFFFF),
                                    Color(0xFFFAF8F3),
                                    Color(0xFFF4EDE0),
                                    Color(0xFFFAF7F2),
                                    Color(0xFFFFFFFF)
                                )
                            )
                            val glowBrush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0x3BFBBF24),
                                    Color(0x18D97706),
                                    Color.Transparent
                                ),
                                radius = 800f
                            )
                            onDrawBehind {
                                drawRect(brush = baseBrush)
                                drawRect(brush = glowBrush)
                            }
                        }
                )
            }

            WallpaperPreset.EMERALD_GOLD_AURA -> {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val baseBrush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF050E13),
                                    Color(0xFF071C1B),
                                    Color(0xFF06231E),
                                    Color(0xFF132018),
                                    Color(0xFF071015)
                                )
                            )
                            val glowBrush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0x3300E5B8),
                                    Color(0x1DFBBF24),
                                    Color.Transparent
                                ),
                                radius = 850f
                            )
                            onDrawBehind {
                                drawRect(brush = baseBrush)
                                drawRect(brush = glowBrush)
                            }
                        }
                )
            }

            WallpaperPreset.DEFAULT -> {
                if (isGlass) {
                    GlassmorphismAtmosphereBackground(isDark = isDark)
                } else {
                    DefaultThemeBackground(isDark = isDark)
                }
            }
        }
    }
}

@Composable
private fun GlassmorphismAtmosphereBackground(isDark: Boolean) {
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                if (isDark) {
                    val baseBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF060E17),
                            Color(0xFF081422),
                            Color(0xFF0C1D2E),
                            Color(0xFF0A1826),
                            Color(0xFF050B12)
                        )
                    )
                    val bokeh1 = Brush.radialGradient(
                        colors = listOf(
                            Color(0x4238BDF8),
                            Color(0x2200E5B8),
                            Color.Transparent
                        ),
                        center = Offset(900f, 350f),
                        radius = 950f
                    )
                    val bokeh2 = Brush.radialGradient(
                        colors = listOf(
                            Color(0x30059669),
                            Color(0x150284C7),
                            Color.Transparent
                        ),
                        center = Offset(150f, 1100f),
                        radius = 850f
                    )
                    val bokeh3 = Brush.radialGradient(
                        colors = listOf(
                            Color(0x2AFBBF24),
                            Color(0x1038BDF8),
                            Color.Transparent
                        ),
                        center = Offset(800f, 1800f),
                        radius = 900f
                    )
                    onDrawBehind {
                        drawRect(brush = baseBrush)
                        drawRect(brush = bokeh1)
                        drawRect(brush = bokeh2)
                        drawRect(brush = bokeh3)
                    }
                } else {
                    val baseBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFE6F4FA),
                            Color(0xFFDEF0F8),
                            Color(0xFFD4EBF5),
                            Color(0xFFE2F2FA),
                            Color(0xFFEDF7FC)
                        )
                    )
                    val bokeh1 = Brush.radialGradient(
                        colors = listOf(
                            Color(0x4538BDF8),
                            Color(0x2534D399),
                            Color.Transparent
                        ),
                        center = Offset(850f, 350f),
                        radius = 850f
                    )
                    val bokeh2 = Brush.radialGradient(
                        colors = listOf(
                            Color(0x35FBBF24),
                            Color.Transparent
                        ),
                        center = Offset(250f, 1200f),
                        radius = 750f
                    )
                    onDrawBehind {
                        drawRect(brush = baseBrush)
                        drawRect(brush = bokeh1)
                        drawRect(brush = bokeh2)
                    }
                }
            }
    )
}

@Composable
private fun DefaultThemeBackground(isDark: Boolean) {
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val baseBrush = if (isDark) {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF091118),
                            Color(0xFF0C1721),
                            Color(0xFF0A131C)
                        )
                    )
                } else {
                    // سفید و کمی طلایی ملایم همانطور که کاربر درخواست داده است
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFAF8F2),
                            Color(0xFFF8F4EA),
                            Color(0xFFFAF7F0),
                            Color(0xFFFFFDF9)
                        )
                    )
                }
                onDrawBehind {
                    drawRect(brush = baseBrush)
                }
            }
    )
}

/**
 * Luminous Light Waves (Image 1 style):
 * Elegant bright sky-blue & ivory canvas with glowing curved ribbon arcs & layered translucent waves
 */
@Composable
private fun LuminousCyanFlowBackground(isGlass: Boolean) {
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                cacheWallpaperBitmap {
        val w = size.width
        val h = size.height

        // 1. Base luminous vertical gradient
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFE8F3FA),
                    Color(0xFFD6E9F6),
                    Color(0xFFB8DAEE),
                    Color(0xFF7FAFCF),
                    Color(0xFF4C87AE)
                )
            )
        )

        // 2. Soft top-left ambient light radiance
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.70f),
                    Color(0x35FFFFFF),
                    Color.Transparent
                ),
                center = Offset(w * 0.20f, h * 0.12f),
                radius = w * 0.95f
            )
        )

        // 3. Layered translucent curved ribbons
        // Ribbon A: Broad primary wave
        val ribbonA = Path().apply {
            moveTo(w * 0.45f, 0f)
            lineTo(w * 0.90f, 0f)
            cubicTo(w * 0.88f, h * 0.32f, w * 0.62f, h * 0.68f, w * 0.20f, h)
            lineTo(w * 0.05f, h)
            cubicTo(w * 0.40f, h * 0.65f, w * 0.58f, h * 0.28f, w * 0.45f, 0f)
            close()
        }
        drawPath(
            path = ribbonA,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x40FFFFFF),
                    Color(0x55FFFFFF),
                    Color(0x20BAE6FD),
                    Color(0x05FFFFFF)
                ),
                start = Offset(w * 0.9f, 0f),
                end = Offset(w * 0.1f, h)
            )
        )

        // Ribbon B: Intersecting light sail
        val ribbonB = Path().apply {
            moveTo(w * 0.72f, 0f)
            lineTo(w, 0f)
            lineTo(w, h * 0.45f)
            cubicTo(w * 0.78f, h * 0.62f, w * 0.45f, h * 0.82f, 0f, h * 0.98f)
            lineTo(0f, h * 0.85f)
            cubicTo(w * 0.38f, h * 0.72f, w * 0.68f, h * 0.45f, w * 0.72f, 0f)
            close()
        }
        drawPath(
            path = ribbonB,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x30FFFFFF),
                    Color(0x45FFFFFF),
                    Color(0x10E0F2FE),
                    Color.Transparent
                ),
                start = Offset(w, 0f),
                end = Offset(0f, h)
            )
        )

        // Ribbon C: Sharp luminous blade
        val ribbonC = Path().apply {
            moveTo(w * 0.85f, 0f)
            cubicTo(w * 0.80f, h * 0.35f, w * 0.50f, h * 0.70f, w * 0.12f, h)
            lineTo(w * 0.30f, h)
            cubicTo(w * 0.65f, h * 0.68f, w * 0.92f, h * 0.30f, w * 0.85f, 0f)
            close()
        }
        drawPath(
            path = ribbonC,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x38FFFFFF),
                    Color(0x20FFFFFF),
                    Color.Transparent
                )
            )
        )

        // 4. Brilliant Glowing Curved Light Filaments (Lines)
        // Primary Radiant Line 1 (matching reference photo)
        val line1 = Path().apply {
            moveTo(w * 0.96f, 0f)
            cubicTo(w * 0.82f, h * 0.30f, w * 0.52f, h * 0.65f, w * 0.16f, h * 0.99f)
        }
        drawPath(
            path = line1,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x40FFFFFF),
                    Color(0xFFFFFFFF),
                    Color(0xE0FFFFFF),
                    Color(0x50FFFFFF)
                ),
                start = Offset(w * 0.96f, 0f),
                end = Offset(w * 0.16f, h)
            ),
            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
        )

        // Secondary tight parallel glowing line
        val line2 = Path().apply {
            moveTo(w * 0.91f, 0f)
            cubicTo(w * 0.77f, h * 0.32f, w * 0.46f, h * 0.68f, w * 0.10f, h * 0.99f)
        }
        drawPath(
            path = line2,
            color = Color(0xCCFFFFFF),
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        )

        // Arching background filament 3
        val line3 = Path().apply {
            moveTo(w * 0.48f, 0f)
            cubicTo(w * 0.60f, h * 0.22f, w * 0.42f, h * 0.62f, w * 0.22f, h * 0.95f)
        }
        drawPath(
            path = line3,
            color = Color(0x80FFFFFF),
            style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
        )

        // Lower crossing filament 4
        val line4 = Path().apply {
            moveTo(w * 0.99f, h * 0.72f)
            cubicTo(w * 0.72f, h * 0.84f, w * 0.35f, h * 0.92f, 0f, h * 0.99f)
        }
        drawPath(
            path = line4,
            color = Color(0x95FFFFFF),
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
        )

        // Top subtle filament 5
        val line5 = Path().apply {
            moveTo(w * 0.98f, h * 0.22f)
            cubicTo(w * 0.78f, h * 0.48f, w * 0.48f, h * 0.76f, w * 0.18f, h * 0.99f)
        }
        drawPath(
            path = line5,
            color = Color(0x60FFFFFF),
            style = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round)
        )
                }
            }
    )
}

/**
 * Radiant Golden Waves (Image 2 style):
 * Luxurious amber/bronze dark canvas with intense glowing golden lines & radiant light ribbons
 */
@Composable
private fun RadiantGoldenWavesBackground(isGlass: Boolean) {
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                cacheWallpaperBitmap {
        val w = size.width
        val h = size.height

        // 1. Base deep bronze/amber obsidian gradient
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF261E17),
                    Color(0xFF453421),
                    Color(0xFF6E5026),
                    Color(0xFF91652C),
                    Color(0xFF483015),
                    Color(0xFF140E0A)
                )
            )
        )

        // 2. Central radiant golden warm orb
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x55FBBF24),
                    Color(0x25F59E0B),
                    Color.Transparent
                ),
                center = Offset(w * 0.78f, h * 0.45f),
                radius = w * 0.90f
            )
        )

        // 3. Layered translucent golden ribbons
        // Golden Ribbon A
        val ribbonA = Path().apply {
            moveTo(w * 0.45f, 0f)
            lineTo(w * 0.90f, 0f)
            cubicTo(w * 0.88f, h * 0.32f, w * 0.62f, h * 0.68f, w * 0.20f, h)
            lineTo(w * 0.05f, h)
            cubicTo(w * 0.40f, h * 0.65f, w * 0.58f, h * 0.28f, w * 0.45f, 0f)
            close()
        }
        drawPath(
            path = ribbonA,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x45FDE68A),
                    Color(0x30D97706),
                    Color(0x1092400E),
                    Color(0x05140E0A)
                ),
                start = Offset(w * 0.9f, 0f),
                end = Offset(w * 0.1f, h)
            )
        )

        // Golden Ribbon B: Sweeping amber sail
        val ribbonB = Path().apply {
            moveTo(w * 0.72f, 0f)
            lineTo(w, 0f)
            lineTo(w, h * 0.45f)
            cubicTo(w * 0.78f, h * 0.62f, w * 0.45f, h * 0.82f, 0f, h * 0.98f)
            lineTo(0f, h * 0.85f)
            cubicTo(w * 0.38f, h * 0.72f, w * 0.68f, h * 0.45f, w * 0.72f, 0f)
            close()
        }
        drawPath(
            path = ribbonB,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x35FBBF24),
                    Color(0x22F59E0B),
                    Color(0x10B45309),
                    Color.Transparent
                ),
                start = Offset(w, 0f),
                end = Offset(0f, h)
            )
        )

        // Golden Ribbon C: Sharp amber blade
        val ribbonC = Path().apply {
            moveTo(w * 0.85f, 0f)
            cubicTo(w * 0.80f, h * 0.35f, w * 0.50f, h * 0.70f, w * 0.12f, h)
            lineTo(w * 0.30f, h)
            cubicTo(w * 0.65f, h * 0.68f, w * 0.92f, h * 0.30f, w * 0.85f, 0f)
            close()
        }
        drawPath(
            path = ribbonC,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x28FDE047),
                    Color(0x15F59E0B),
                    Color.Transparent
                )
            )
        )

        // 4. Intense Radiant Glowing Golden Laser Curves (matching reference photo)
        // Primary Intense Gold Line 1
        val line1 = Path().apply {
            moveTo(w * 0.96f, 0f)
            cubicTo(w * 0.82f, h * 0.30f, w * 0.52f, h * 0.65f, w * 0.16f, h * 0.99f)
        }
        drawPath(
            path = line1,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x70FDE68A),
                    Color(0xFFFFFBEB),
                    Color(0xFFFBBF24),
                    Color(0x50D97706)
                ),
                start = Offset(w * 0.96f, 0f),
                end = Offset(w * 0.16f, h)
            ),
            style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
        )

        // Secondary parallel glowing gold line
        val line2 = Path().apply {
            moveTo(w * 0.91f, 0f)
            cubicTo(w * 0.77f, h * 0.32f, w * 0.46f, h * 0.68f, w * 0.10f, h * 0.99f)
        }
        drawPath(
            path = line2,
            color = Color(0xFFFDE047),
            style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round)
        )

        // Arching golden background filament 3
        val line3 = Path().apply {
            moveTo(w * 0.48f, 0f)
            cubicTo(w * 0.60f, h * 0.22f, w * 0.42f, h * 0.62f, w * 0.22f, h * 0.95f)
        }
        drawPath(
            path = line3,
            color = Color(0x95FDE68A),
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
        )

        // Lower crossing golden filament 4
        val line4 = Path().apply {
            moveTo(w * 0.99f, h * 0.72f)
            cubicTo(w * 0.72f, h * 0.84f, w * 0.35f, h * 0.92f, 0f, h * 0.99f)
        }
        drawPath(
            path = line4,
            color = Color(0xCCF59E0B),
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        )

        // Top subtle golden filament 5
        val line5 = Path().apply {
            moveTo(w * 0.98f, h * 0.22f)
            cubicTo(w * 0.78f, h * 0.48f, w * 0.48f, h * 0.76f, w * 0.18f, h * 0.99f)
        }
        drawPath(
            path = line5,
            color = Color(0x75FDE68A),
            style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round)
        )
                }
            }
    )
}

/**
 * Golden Satin & Bokeh (012.jpg image style):
 * Luxurious diagonally layered golden silk ribbons, ambient warm light flares,
 * luminous bokeh orbs, and radiant floating sparkle particles.
 */
@Composable
private fun GoldenSatinBokehBackground(isGlass: Boolean) {
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                cacheWallpaperBitmap {
        val w = size.width
        val h = size.height

        // 1. Rich Deep Golden Gradient Base (Champagne to Amber Gold)
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFE5B03B), // Top right warm gold
                    Color(0xFFCE9627), // Rich gold
                    Color(0xFFB57A18), // Deep amber gold
                    Color(0xFF9E650D), // Shadowed gold
                    Color(0xFF7A4B05)  // Bottom deep bronze-gold
                ),
                start = Offset(w * 0.8f, 0f),
                end = Offset(w * 0.2f, h)
            )
        )

        // 2. Diagonal Golden Satin Ribbons (Layered overlapping silk folds)
        // Ribbon 1: Top-right deep diagonal fold
        val ribbon1 = Path().apply {
            moveTo(w * 0.18f, 0f)
            lineTo(w, h * 0.62f)
            lineTo(w, h * 0.42f)
            lineTo(w * 0.60f, 0f)
            close()
        }
        drawPath(
            path = ribbon1,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x35FFE885),
                    Color(0x20D49B24),
                    Color(0x405C3802),
                    Color.Transparent
                ),
                start = Offset(w * 0.3f, 0f),
                end = Offset(w, h * 0.5f)
            )
        )

        // Ribbon 2: Middle prominent diagonal satin sash
        val ribbon2 = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, h * 0.82f)
            lineTo(w, h * 0.62f)
            lineTo(w * 0.18f, 0f)
            close()
        }
        drawPath(
            path = ribbon2,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x45FFF7B2),
                    Color(0x30E6AD2E),
                    Color(0x256B4204),
                    Color.Transparent
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h * 0.7f)
            )
        )

        // Ribbon 3: Lower broad golden silk band
        val ribbon3 = Path().apply {
            moveTo(0f, h * 0.28f)
            lineTo(w, h * 0.98f)
            lineTo(w, h * 0.82f)
            lineTo(0f, 0f)
            close()
        }
        drawPath(
            path = ribbon3,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x30FFF29E),
                    Color(0x20C78F1E),
                    Color(0x354A2D01),
                    Color.Transparent
                ),
                start = Offset(0f, h * 0.1f),
                end = Offset(w, h * 0.9f)
            )
        )

        // Ribbon 4: Bottom shadow silk fold
        val ribbon4 = Path().apply {
            moveTo(0f, h * 0.60f)
            lineTo(w * 0.75f, h)
            lineTo(0f, h * 0.90f)
            close()
        }
        drawPath(
            path = ribbon4,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x25FCE280),
                    Color(0x18B88114),
                    Color.Transparent
                ),
                start = Offset(0f, h * 0.6f),
                end = Offset(w * 0.75f, h)
            )
        )

        // 3. Central Ambient Light Flare (Glow burst at middle-left)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x85FFFDEB),
                    Color(0x55FFE875),
                    Color(0x25E0A72B),
                    Color.Transparent
                ),
                center = Offset(w * 0.32f, h * 0.48f),
                radius = w * 0.65f
            ),
            center = Offset(w * 0.32f, h * 0.48f),
            radius = w * 0.65f
        )

        // Subtle lower glow flare
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x60FFF6A5),
                    Color(0x30E6AA2B),
                    Color.Transparent
                ),
                center = Offset(w * 0.62f, h * 0.86f),
                radius = w * 0.50f
            ),
            center = Offset(w * 0.62f, h * 0.86f),
            radius = w * 0.50f
        )

        // 4. Luminous Translucent Bokeh Orbs (Matching 012.jpg)
        // Central Main Bokeh 1 (Prominent bright orb)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x55FFFEEA),
                    Color(0x40FFE566),
                    Color(0x15D49B24)
                ),
                center = Offset(w * 0.52f, h * 0.45f),
                radius = w * 0.12f
            ),
            center = Offset(w * 0.52f, h * 0.45f),
            radius = w * 0.12f
        )

        // Main Bokeh 2 (Below center, golden yellow)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x60FFF9B8),
                    Color(0x45F5D033),
                    Color(0x10C28A17)
                ),
                center = Offset(w * 0.60f, h * 0.58f),
                radius = w * 0.13f
            ),
            center = Offset(w * 0.60f, h * 0.58f),
            radius = w * 0.13f
        )

        // Bokeh 3 (Lower-right glowing warm orb)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x50FFF4A3),
                    Color(0x35E0A526),
                    Color(0x05B07910)
                ),
                center = Offset(w * 0.78f, h * 0.72f),
                radius = w * 0.14f
            ),
            center = Offset(w * 0.78f, h * 0.72f),
            radius = w * 0.14f
        )

        // Bokeh 4 (Lower-middle soft orb)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x45FFE885),
                    Color(0x28D49B24),
                    Color.Transparent
                ),
                center = Offset(w * 0.63f, h * 0.74f),
                radius = w * 0.10f
            ),
            center = Offset(w * 0.63f, h * 0.74f),
            radius = w * 0.10f
        )

        // Bokeh 5 (Top-middle subtle soft orb)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x35FFF8C4),
                    Color(0x18E0A526),
                    Color.Transparent
                ),
                center = Offset(w * 0.49f, h * 0.27f),
                radius = w * 0.09f
            ),
            center = Offset(w * 0.49f, h * 0.27f),
            radius = w * 0.09f
        )

        // Bokeh 6 (Far left soft floating orb)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x30FFFDE6),
                    Color(0x15F0B839),
                    Color.Transparent
                ),
                center = Offset(w * 0.12f, h * 0.48f),
                radius = w * 0.065f
            ),
            center = Offset(w * 0.12f, h * 0.48f),
            radius = w * 0.065f
        )

        // 5. Delicate Radiant Sparkling Dust & White Points (matching 012.jpg particle cloud)
        val sparklePoints = listOf(
            Triple(0.91f, 0.18f, 3.2f),
            Triple(0.78f, 0.09f, 2.0f),
            Triple(0.51f, 0.05f, 1.8f),
            Triple(0.17f, 0.18f, 2.2f),
            Triple(0.98f, 0.48f, 3.5f),
            Triple(0.82f, 0.42f, 2.0f),
            Triple(0.52f, 0.44f, 2.4f),
            Triple(0.36f, 0.44f, 1.8f),
            Triple(0.17f, 0.32f, 2.0f),
            Triple(0.09f, 0.50f, 2.2f),
            Triple(0.14f, 0.54f, 1.6f),
            Triple(0.09f, 0.60f, 2.5f),
            Triple(0.24f, 0.64f, 1.8f),
            Triple(0.34f, 0.65f, 2.0f),
            Triple(0.38f, 0.78f, 2.2f),
            Triple(0.51f, 0.71f, 2.0f),
            Triple(0.53f, 0.74f, 1.7f),
            Triple(0.43f, 0.83f, 1.9f),
            Triple(0.24f, 0.84f, 2.5f),
            Triple(0.52f, 0.90f, 2.2f),
            Triple(0.86f, 0.91f, 2.6f),
            Triple(0.92f, 0.93f, 2.2f),
            Triple(0.09f, 0.93f, 2.0f),
            Triple(0.76f, 0.97f, 2.0f)
        )

        for ((fx, fy, radius) in sparklePoints) {
            val cx = w * fx
            val cy = h * fy
            // Subtle glow around sparkle
            drawCircle(
                color = Color(0x60FFFFFF),
                center = Offset(cx, cy),
                radius = radius * 2.2f
            )
            // Crisp center spark
            drawCircle(
                color = Color(0xEEFFFFFF),
                center = Offset(cx, cy),
                radius = radius
            )
        }

        // 6. Protective subtle glass scrim for optimal text & card readability
        if (isGlass) {
            drawRect(color = Color.Black.copy(alpha = 0.12f))
        }
                }
            }
    )
}

