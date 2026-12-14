package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GlowCalculateButton(
    text: String = "محاسبه کن",
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    isScrollingState: State<Boolean>? = null
) {
    val isLifecycleStarted = rememberIsLifecycleStarted()
    val effectiveAnimate = animate && isLifecycleStarted
    val infiniteTransition = if (effectiveAnimate) rememberInfiniteTransition(label = "calculateButtonAnim") else null

    // انیمیشن درخشش کلی و حاشیه دکمه (نگهداری به‌صورت State برای جلوگیری از Recomposition در هر فریم)
    val glowAlphaState: State<Float> = infiniteTransition?.animateFloat(
        initialValue = 0.65f,
        targetValue = 0.98f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    ) ?: remember { mutableFloatStateOf(0.82f) }

    // انیمیشن چرخش زاویه ماهواره مداری و ذرات اورب سمت چپ
    val orbitAngleState: State<Float> = infiniteTransition?.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbitAngle"
    ) ?: remember { mutableFloatStateOf(45f) }

    // انیمیشن ضربان تپنده حلقه‌های اورب سمت چپ
    val leftOrbPulseState: State<Float> = infiniteTransition?.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "leftOrbPulse"
    ) ?: remember { mutableFloatStateOf(1f) }

    // انیمیشن مقیاس و نوسان آیکون ستاره‌های سمت راست (AutoAwesome)
    val rightIconScaleState: State<Float> = infiniteTransition?.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rightIconScale"
    ) ?: remember { mutableFloatStateOf(1f) }

    val rightIconRotateState: State<Float> = infiniteTransition?.animateFloat(
        initialValue = -16f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rightIconRotate"
    ) ?: remember { mutableFloatStateOf(0f) }

    // انیمیشن چشمک‌زن متناوب ستاره‌های ریز کنار آیکون
    val sparkleAlpha1State: State<Float> = infiniteTransition?.animateFloat(
        initialValue = 0.30f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sparkleAlpha1"
    ) ?: remember { mutableFloatStateOf(0.7f) }

    val sparkleAlpha2State: State<Float> = infiniteTransition?.animateFloat(
        initialValue = 1f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sparkleAlpha2"
    ) ?: remember { mutableFloatStateOf(0.7f) }

    val buttonShape = remember { RoundedCornerShape(26.dp) }
    val bgBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(
                Color(0xFF047857),
                Color(0xFF059669),
                Color(0xFF10B981),
                Color(0xFF059669),
                Color(0xFF065F46)
            )
        )
    }
    val borderBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(
                Color(0xFF34D399).copy(alpha = 0.4f),
                EmeraldGlow,
                Color(0xFF34D399).copy(alpha = 0.4f)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .drawWithCache {
                val baseCorner = 26.dp.toPx()
                val padOuter = 5.dp.toPx()
                val padInner = 2.5.dp.toPx()
                val outerTopLeft = Offset(-padOuter, -padOuter + 1.5.dp.toPx())
                val outerSize = Size(size.width + padOuter * 2f, size.height + padOuter * 2f)
                val outerCorner = CornerRadius(baseCorner + padOuter)
                val innerTopLeft = Offset(-padInner, -padInner + 1.dp.toPx())
                val innerSize = Size(size.width + padInner * 2f, size.height + padInner * 2f)
                val innerCorner = CornerRadius(baseCorner + padInner)
                val outerGlowColor = EmeraldGlow.copy(alpha = 0.14f)
                val innerGlowColor = EmeraldPrimary.copy(alpha = 0.24f)
                onDrawBehind {
                    drawRoundRect(
                        color = outerGlowColor,
                        topLeft = outerTopLeft,
                        size = outerSize,
                        cornerRadius = outerCorner
                    )
                    drawRoundRect(
                        color = innerGlowColor,
                        topLeft = innerTopLeft,
                        size = innerSize,
                        cornerRadius = innerCorner
                    )
                }
            }
            .clip(buttonShape)
            .background(brush = bgBrush)
            .drawWithCache {
                val strokeWidth = 1.5.dp.toPx()
                val halfStroke = strokeWidth / 2f
                val cornerRadius = 26.dp.toPx() - halfStroke
                val rectTopLeft = Offset(halfStroke, halfStroke)
                val rectSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val rectCorner = CornerRadius(cornerRadius, cornerRadius)
                val strokeStyle = Stroke(width = strokeWidth)
                onDrawWithContent {
                    drawContent()
                    val borderAlpha = if (isScrollingState?.value == true) 0.82f else glowAlphaState.value
                    drawRoundRect(
                        brush = borderBrush,
                        topLeft = rectTopLeft,
                        size = rectSize,
                        cornerRadius = rectCorner,
                        alpha = borderAlpha,
                        style = strokeStyle
                    )
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = Color.White),
                onClick = onClick
            )
            .testTag("calculate_button"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // المان متحرک سمت چپ: حلقه‌های تپنده مداری و ذره چرخان ماهواره‌ای
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .drawWithCache {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val baseOuterRadius = size.minDimension / 2.2f
                        val baseInnerRadius = size.minDimension / 3.4f
                        val outerStroke = Stroke(width = 1.8.dp.toPx())
                        val innerStroke = Stroke(width = 2.dp.toPx())
                        val dotBaseRadius = 2.2.dp.toPx()
                        val satGlowRadius = 4.dp.toPx()
                        val satCoreRadius = 2.dp.toPx()
                        val outerRingBaseColor = Color(0xFF6EE7B7)
                        val satGlowColor = EmeraldGlow.copy(alpha = 0.65f)

                        onDrawBehind {
                            val paused = isScrollingState?.value == true
                            val glowAlpha = if (paused) 0.82f else glowAlphaState.value
                            val leftOrbPulse = if (paused) 1f else leftOrbPulseState.value
                            val orbitAngle = if (paused) 45f else orbitAngleState.value
                            val outerRadius = baseOuterRadius * leftOrbPulse
                            val innerRadius = baseInnerRadius * (2f - leftOrbPulse)

                            // حلقه بیرونی نورانی با ضربان شعاع
                            drawCircle(
                                color = outerRingBaseColor.copy(alpha = 0.45f * glowAlpha),
                                radius = outerRadius,
                                center = center,
                                style = outerStroke
                            )
                            // حلقه درونی نورانی
                            drawCircle(
                                color = EmeraldGlow.copy(alpha = 0.85f * glowAlpha),
                                radius = innerRadius,
                                center = center,
                                style = innerStroke
                            )
                            // نقطه درخشان مرکزی
                            drawCircle(
                                color = Color.White,
                                radius = dotBaseRadius * leftOrbPulse,
                                center = center
                            )

                            // ذره ماهواره‌ای در حال چرخش روی مدار بیرونی
                            val angleRad = Math.toRadians(orbitAngle.toDouble())
                            val satX = center.x + outerRadius * cos(angleRad).toFloat()
                            val satY = center.y + outerRadius * sin(angleRad).toFloat()
                            val satCenter = Offset(satX, satY)

                            // هاله و هسته ذره ماهواره‌ای متحرک
                            drawCircle(
                                color = satGlowColor,
                                radius = satGlowRadius,
                                center = satCenter
                            )
                            drawCircle(
                                color = Color.White,
                                radius = satCoreRadius,
                                center = satCenter
                            )
                        }
                    }
            )

            // عنوان دکمه "محاسبه کن"
            Text(
                text = text,
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )

            // المان‌های متحرک سمت راست: ستاره‌ها و آیکون AutoAwesome با انیمیشن چرخش و ضربان
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // نقطه ستاره‌ای کوچک اول با چشمک ملایم
                Box(
                    modifier = Modifier
                        .size(3.5.dp)
                        .graphicsLayer {
                            val a1 = if (isScrollingState?.value == true) 0.7f else sparkleAlpha1State.value
                            alpha = a1
                            scaleX = 0.8f + 0.4f * a1
                            scaleY = 0.8f + 0.4f * a1
                        }
                        .background(Color.White, CircleShape)
                )

                // نقطه ستاره‌ای کوچک دوم با چشمک معکوس
                Box(
                    modifier = Modifier
                        .size(2.5.dp)
                        .graphicsLayer {
                            val a2 = if (isScrollingState?.value == true) 0.7f else sparkleAlpha2State.value
                            alpha = a2
                            scaleX = 0.8f + 0.4f * a2
                            scaleY = 0.8f + 0.4f * a2
                        }
                        .background(EmeraldGlow, CircleShape)
                )

                // آیکون ستاره هوشمند با انیمیشن مقیاس و نوسان زاویه
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = EmeraldGlow,
                    modifier = Modifier
                        .size(19.dp)
                        .graphicsLayer {
                            val paused = isScrollingState?.value == true
                            val s = if (paused) 1f else rightIconScaleState.value
                            scaleX = s
                            scaleY = s
                            rotationZ = if (paused) 0f else rightIconRotateState.value
                        }
                )
            }
        }
    }
}

/**
 * طراحی دکمه لوکس «اضافه کردن طلا به فاکتور» دقیقاً منطبق بر تصویر ارسالی کاربر:
 * ۱. خط کادر نئونی طلایی ثابت با هاله نوری ملایم (بدون چرخش)
 * ۲. پس‌زمینه شیشه‌ای با ته‌رنگ طلایی ملایم و شفاف ۲۰٪
 * ۳. نشان شمش طلای سه‌بعدی سمت چپ با ستاره ۴پر و نقطه‌های نوری
 * ۴. خط جداکننده عمودی شکیل
 * ۵. عنوان درخشان «اضافه کردن طلا به فاکتور» همراه با خط افقی نورانی زیر آن
 * ۶. نشان دایره‌ای آیکون + سمت راست همراه با نقطه‌های نورانی و جرقه‌های شعاعی پیرامونی
 */
@Composable
fun LuxuryGoldAddToInvoiceButton(
    itemCount: Int = 0,
    customTitle: String? = null,
    onScanClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    enabled: Boolean = true,
    isScrollingState: State<Boolean>? = null
) {
    val isLifecycleStarted = rememberIsLifecycleStarted()
    val effectiveAnimate = animate && enabled && isLifecycleStarted
    val infiniteTransition = if (effectiveAnimate) rememberInfiniteTransition(label = "luxuryGoldButtonAnim") else null

    // ۱. انیمیشن حرکت نرم و باوقار پرتوهای الماس‌گونه در امتداد کادر دکمه
    val motionProgressState: State<Float> = infiniteTransition?.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(7200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "goldDiamondMotion"
    ) ?: remember { mutableFloatStateOf(0f) }

    // ۲. انیمیشن تلألؤ و محو و ظاهر شدن نرم الماس‌گونه
    val shimmerPhaseState: State<Float> = infiniteTransition?.animateFloat(
        initialValue = 0f,
        targetValue = 6.283185f,
        animationSpec = infiniteRepeatable(
            animation = tween(3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "goldDiamondShimmer"
    ) ?: remember { mutableFloatStateOf(0f) }

    // ۳. انیمیشن چشمک‌زن آهسته و نرم خط زیر نوشته (Slow Breathing/Blinking Line)
    val lineBlinkState: State<Float> = infiniteTransition?.animateFloat(
        initialValue = 0.22f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "goldLineSlowBlink"
    ) ?: remember { mutableFloatStateOf(0.85f) }

    // ۴. پالس جرقه‌های نشان شمش طلا
    val sparkleAnimState: State<Float> = infiniteTransition?.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "goldSparklePulse"
    ) ?: remember { mutableFloatStateOf(0.7f) }

    val buttonShape = CircleShape
    val highlightShape = remember { RoundedCornerShape(topStart = 27.dp, topEnd = 27.dp) }
    val metallicBorderBrush = remember {
        Brush.horizontalGradient(
            listOf(
                Color(0xFFB45309),
                Color(0xFFD97706),
                Color(0xFFF59E0B),
                Color(0xFFD97706),
                Color(0xFFB45309)
            )
        )
    }
    val lineBlinkBrush = remember {
        Brush.horizontalGradient(
            listOf(
                Color.Transparent,
                Color(0xFFF59E0B).copy(alpha = 0.30f),
                Color(0xFFFFDF78).copy(alpha = 0.88f),
                Color(0xFFFFFBEB).copy(alpha = 0.98f),
                Color(0xFFFFDF78).copy(alpha = 0.88f),
                Color(0xFFF59E0B).copy(alpha = 0.30f),
                Color.Transparent
            )
        )
    }
    val innerGlassBgBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF141926),
                Color(0xFF0C101B),
                Color(0xFF101524)
            )
        )
    }
    val glossHighlightBrush = remember {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.09f),
                Color.Transparent
            )
        )
    }
    val scanCircleBgBrush = remember {
        Brush.radialGradient(
            colors = listOf(
                Color(0xFFF59E0B).copy(alpha = 0.35f),
                Color(0xFF1E293B)
            )
        )
    }
    val scanCircleBorderBrush = remember {
        Brush.linearGradient(
            listOf(
                Color(0xFFFFFBEB),
                Color(0xFFFFDF78),
                Color(0xFFD97706)
            )
        )
    }
    val verticalDividerBrush = remember {
        Brush.verticalGradient(
            listOf(
                Color.Transparent,
                Color(0xFFF59E0B).copy(alpha = 0.50f),
                Color(0xFFFFDF78).copy(alpha = 0.85f),
                Color(0xFFF59E0B).copy(alpha = 0.50f),
                Color.Transparent
            )
        )
    }
    val activeCountBadgeBrush = remember {
        Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFFBEB),
                Color(0xFFFFDF78),
                Color(0xFFD97706)
            )
        )
    }
    val inactiveCountBadgeBrush = remember {
        Brush.radialGradient(
            colors = listOf(
                Color(0xFF243048),
                Color(0xFF141926)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp, horizontal = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        // الف) هاله نئونی بیرونی پیرامون کادر دکمه (Soft Neon Aura)
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val radius = h / 2f
                    val pad3 = 3.dp.toPx()
                    val pad1 = 1.dp.toPx()
                    val outerSize = Size(w + pad3 * 2f, h + pad3 * 2f)
                    val outerTopLeft = Offset(-pad3, -pad3)
                    val outerCorner = CornerRadius(radius + pad3)
                    val innerSize = Size(w + pad1 * 2f, h + pad1 * 2f)
                    val innerTopLeft = Offset(-pad1, -pad1)
                    val innerCorner = CornerRadius(radius + pad1)
                    val outerColor = Color(0xFFF59E0B).copy(alpha = 0.22f)
                    val innerColor = Color(0xFFFFDF78).copy(alpha = 0.18f)

                    onDrawBehind {
                        drawRoundRect(
                            color = outerColor,
                            size = outerSize,
                            topLeft = outerTopLeft,
                            cornerRadius = outerCorner
                        )
                        drawRoundRect(
                            color = innerColor,
                            size = innerSize,
                            topLeft = innerTopLeft,
                            cornerRadius = innerCorner
                        )
                    }
                }
        )

        // ب) بدنه کپسولی دکمه با خط دور نئونی
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(buttonShape)
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val radius = h / 2f
                    val outerSize = Size(w, h)
                    val outerCorner = CornerRadius(radius)
                    val borderStroke18 = Stroke(width = 1.8.dp.toPx())
                    val beamStroke18 = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                    val beamStroke32 = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                    val innerStroke = Stroke(width = 0.7.dp.toPx())
                    val inset1 = 1.dp.toPx()
                    val innerTopLeft = Offset(inset1, inset1)
                    val innerSize = Size(w - inset1 * 2f, h - inset1 * 2f)
                    val innerCorner = CornerRadius((h - inset1 * 2f) / 2f)
                    val innerColor = Color(0xFFFFDF78).copy(alpha = 0.18f)
                    val sparkleMaxRadius = 3.2.dp.toPx()

                    val capsulePath = Path().apply {
                        addRoundRect(
                            RoundRect(
                                rect = Rect(0f, 0f, w, h),
                                cornerRadius = CornerRadius(radius, radius)
                            )
                        )
                    }
                    val pathMeasure = PathMeasure().apply {
                        setPath(capsulePath, forceClosed = true)
                    }
                    val totalLen = pathMeasure.length
                    val segmentLen = totalLen * 0.12f
                    val segmentOffsets = floatArrayOf(0.0f, 0.35f, 0.70f)
                    val beamPath = Path()
                    val sparkleStarPath = Path()

                    onDrawBehind {
                        // ۱. خط پایه ثابت طلایی پررنگ و نئونی متالیک
                        drawRoundRect(
                            brush = metallicBorderBrush,
                            size = outerSize,
                            cornerRadius = outerCorner,
                            style = borderStroke18
                        )

                        // ۲. خطوط سه‌گانه با همان ضخامت کادر و تلألؤ الماس‌گونه ملایم و محو/ظاهر شونده در حال حرکت
                        if (effectiveAnimate && isScrollingState?.value != true && totalLen > 0f) {
                            val motionProgress = motionProgressState.value
                            val shimmerPhase = shimmerPhaseState.value

                            for (i in segmentOffsets.indices) {
                                val progress = (motionProgress + segmentOffsets[i]) % 1f
                                val headDist = progress * totalLen
                                val tailDist = headDist - segmentLen

                                // فاز محو و ظاهر شونده موجی و درخشان الماس‌گونه
                                val localPhase = shimmerPhase + (i * 2.1f)
                                val rawSin = sin(localPhase).toFloat()
                                val alpha = (0.22f + 0.76f * ((rawSin + 1f) / 2f)).coerceIn(0.12f, 0.98f)

                                beamPath.reset()
                                if (tailDist < 0f) {
                                    pathMeasure.getSegment(totalLen + tailDist, totalLen, beamPath, startWithMoveTo = true)
                                    pathMeasure.getSegment(0f, headDist, beamPath, startWithMoveTo = false)
                                } else {
                                    pathMeasure.getSegment(tailDist, headDist, beamPath, startWithMoveTo = true)
                                }

                                // خط الماس‌گونه با همان ضخامت کادر (1.8dp)
                                drawPath(
                                    path = beamPath,
                                    color = Color(0xFFFFFBEB).copy(alpha = alpha),
                                    style = beamStroke18
                                )

                                // درخشش ملایم اطراف خط هنگام اوج روشنایی
                                if (alpha > 0.55f) {
                                    drawPath(
                                        path = beamPath,
                                        color = Color(0xFFFFDF78).copy(alpha = (alpha - 0.55f) * 0.65f),
                                        style = beamStroke32
                                    )
                                }

                                // تلألؤ الماس‌گونه در مرکز خط در هنگام اوج درخشش
                                val midDist = if (tailDist < 0f) {
                                    (totalLen + tailDist + totalLen + headDist) / 2f % totalLen
                                } else {
                                    (tailDist + headDist) / 2f
                                }
                                val midPos = pathMeasure.getPosition(midDist)
                                if (midPos != Offset.Unspecified && alpha > 0.60f) {
                                    val sparkleFactor = (alpha - 0.60f) / 0.38f
                                    drawSparkleStar(
                                        center = midPos,
                                        radius = sparkleMaxRadius * sparkleFactor,
                                        color = Color.White.copy(alpha = 0.95f * sparkleFactor),
                                        reusablePath = sparkleStarPath
                                    )
                                }
                            }
                        }

                        // ۳. بازتاب باریک داخلی طلایی
                        drawRoundRect(
                            color = innerColor,
                            size = innerSize,
                            topLeft = innerTopLeft,
                            cornerRadius = innerCorner,
                            style = innerStroke
                        )
                    }
                }
                .testTag("luxury_add_to_invoice_button")
        ) {
            // ج) پس‌زمینه داخلی: شیشه‌ای تیره لوکس همراه با ته‌رنگ طلایی و شفاف ۲۰٪
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(1.8.dp)
                    .clip(buttonShape)
                    .background(innerGlassBgBrush)
                    .background(Color(0xFFF59E0B).copy(alpha = if (enabled) 0.20f else 0.08f)) // ۲۰٪ پس‌زمینه طلایی شفاف
                    .semantics {
                        if (!enabled) disabled()
                    }
                    .clickable(
                        enabled = enabled,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = Color(0xFFF59E0B).copy(alpha = 0.35f))
                    ) {
                        onClick()
                    }
            ) {
                // هایلایت شیشه‌ای فوقانی (Glossy Glass Highlight)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.50f)
                        .clip(highlightShape)
                        .background(glossHighlightBrush)
                )

                // چیدمان المان‌های داخل دکمه کاملاً مطابق با تصویر مرجع:
                // سمت چپ: شمش طلا | خط جداکننده | وسط: متن و خط نورانی زیر | سمت راست: آیکون + با نقطه‌های نوری
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // ۱. نشان دایره‌ای سمت چپ: اسکنر بارکد یا شمش طلا
                        if (onScanClick != null) {
                            Box(
                                modifier = Modifier
                                    .padding(start = 2.dp)
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(scanCircleBgBrush)
                                    .border(
                                        width = 1.2.dp,
                                        brush = scanCircleBorderBrush,
                                        shape = CircleShape
                                    )
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = ripple(bounded = true, color = Color(0xFFFFDF78))
                                    ) {
                                        onScanClick()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCodeScanner,
                                    contentDescription = "اسکن بارکد",
                                    tint = Color(0xFFFFDF78),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        } else {
                            GoldIngotBadge(
                                sparkleAnimState = sparkleAnimState,
                                isScrollingState = isScrollingState,
                                modifier = Modifier.padding(start = 2.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        // ۲. خط جداکننده عمودی طلایی
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(26.dp)
                                .background(verticalDividerBrush)
                        )

                        // ۳. بخش مرکزی: عنوان دکمه + خط نورانی زیر متن
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .alpha(if (enabled) 1f else 0.42f)
                                .padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = customTitle ?: "اضافه کردن طلا به فاکتور",
                                color = Color(0xFFFFDF78),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    shadow = Shadow(
                                        color = Color(0xFFF59E0B).copy(alpha = 0.55f),
                                        offset = Offset(0f, 1f),
                                        blurRadius = 4f
                                    )
                                )
                            )

                            Spacer(modifier = Modifier.height(3.dp))

                            // خط باریک افقی نورانی زیر متن با افکت چشمک‌زن ملایم و آهسته (فقط روی GPU بدون تغییر چیدمان)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.80f)
                                    .height(5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.2.dp)
                                        .graphicsLayer {
                                            val lb = if (isScrollingState?.value == true) 0.85f else lineBlinkState.value
                                            scaleX = (0.66f + 0.14f * lb) / 0.80f
                                            alpha = lb
                                        }
                                        .background(lineBlinkBrush)
                                )
                                // نقطه/شعله نورانی مرکزی خط افقی با چشمک همگام
                                Box(
                                    modifier = Modifier
                                        .size(3.4.dp)
                                        .graphicsLayer {
                                            val lb = if (isScrollingState?.value == true) 0.85f else lineBlinkState.value
                                            val s = (0.8f + 0.4f * lb) / 1.2f
                                            scaleX = s
                                            scaleY = s
                                            alpha = lb
                                        }
                                        .drawWithCache {
                                            val glowColor = Color(0xFFFFDF78).copy(alpha = 0.55f)
                                            val glowRadius = 4.dp.toPx()
                                            val coreRadius = size.minDimension / 2f
                                            onDrawBehind {
                                                drawCircle(
                                                    color = glowColor,
                                                    radius = glowRadius
                                                )
                                                drawCircle(
                                                    color = Color.White,
                                                    radius = coreRadius
                                                )
                                            }
                                        }
                                )
                            }
                        }

                        // ۴. آیکون + به همراه نمایش عدد تعداد اقلام فاکتور (فقط عدد بدون نوشته)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .alpha(if (enabled) 1f else 0.42f)
                        ) {
                            // نشان عدد تعداد اقلام فاکتور (همیشه در کنار آیکون + فقط عدد نمایش داده می‌شود)
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 24.dp, minHeight = 24.dp)
                                    .clip(CircleShape)
                                    .background(if (itemCount > 0) activeCountBadgeBrush else inactiveCountBadgeBrush)
                                    .border(
                                        width = 1.dp,
                                        color = if (itemCount > 0) Color(0xFFFFFBEB) else Color(0xFFFFDF78).copy(alpha = 0.45f),
                                        shape = CircleShape
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = PersianFormatters.toPersianDigits(itemCount.toString()),
                                    color = if (itemCount > 0) Color(0xFF0F172A) else Color(0xFFFFDF78).copy(alpha = 0.90f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center
                                )
                            }

                            PureGoldPlusIcon()
                        }
                    }
                }
            }
        }
    }
}

/**
 * نشان دایره‌ای طلایی سمت چپ دکمه شامل شمش طلای سه‌بعدی، ستاره و جرقه‌های نورانی (✨)
 */
@Composable
private fun GoldIngotBadge(
    sparkleAnimState: State<Float>,
    isScrollingState: State<Boolean>? = null,
    modifier: Modifier = Modifier
) {
    Spacer(
        modifier = modifier
            .size(44.dp)
            .drawWithCache {
                val center = Offset(size.width / 2f, size.height / 2f)
                val circleRadius = 18.dp.toPx()

                val bgBrush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1E283A),
                        Color(0xFF090E18)
                    ),
                    center = center,
                    radius = circleRadius
                )
                val goldTintColor = Color(0xFFF59E0B).copy(alpha = 0.16f)
                val ringBrush = Brush.sweepGradient(
                    listOf(
                        Color(0xFFF59E0B),
                        Color(0xFFFFDF78),
                        Color(0xFFB45309),
                        Color(0xFFFFDF78),
                        Color(0xFFFFFBEB),
                        Color(0xFFF59E0B)
                    ),
                    center = center
                )
                val outerRingStroke = Stroke(width = 1.4.dp.toPx())
                val innerRingRadius = circleRadius - 1.8.dp.toPx()
                val innerRingColor = Color(0xFFFFDF78).copy(alpha = 0.35f)
                val innerRingStroke = Stroke(width = 0.6.dp.toPx())

                val w = 22.dp.toPx()
                val h = 13.dp.toPx()
                val startX = center.x - w / 2f + 1.dp.toPx()
                val startY = center.y - h / 2f + 1.5.dp.toPx()

                val topFace = Path().apply {
                    moveTo(startX + w * 0.28f, startY + h * 0.05f)
                    lineTo(startX + w * 0.76f, startY + h * 0.05f)
                    lineTo(startX + w * 0.90f, startY + h * 0.44f)
                    lineTo(startX + w * 0.15f, startY + h * 0.44f)
                    close()
                }
                val topBrush = Brush.horizontalGradient(
                    listOf(
                        Color(0xFFFFFBEB),
                        Color(0xFFFFDF78),
                        Color(0xFFFDE047)
                    ),
                    startX = startX,
                    endX = startX + w
                )

                val frontFace = Path().apply {
                    moveTo(startX + w * 0.15f, startY + h * 0.44f)
                    lineTo(startX + w * 0.90f, startY + h * 0.44f)
                    lineTo(startX + w * 0.82f, startY + h * 0.95f)
                    lineTo(startX + w * 0.22f, startY + h * 0.95f)
                    close()
                }
                val frontBrush = Brush.verticalGradient(
                    listOf(
                        Color(0xFFFFDF78),
                        Color(0xFFF59E0B),
                        Color(0xFFD97706)
                    ),
                    startY = startY + h * 0.44f,
                    endY = startY + h
                )

                val rightBevel = Path().apply {
                    moveTo(startX + w * 0.76f, startY + h * 0.05f)
                    lineTo(startX + w * 0.90f, startY + h * 0.44f)
                    lineTo(startX + w * 0.82f, startY + h * 0.95f)
                    lineTo(startX + w * 0.72f, startY + h * 0.44f)
                    close()
                }
                val leftBevel = Path().apply {
                    moveTo(startX + w * 0.28f, startY + h * 0.05f)
                    lineTo(startX + w * 0.15f, startY + h * 0.44f)
                    lineTo(startX + w * 0.22f, startY + h * 0.95f)
                    lineTo(startX + w * 0.28f, startY + h * 0.44f)
                    close()
                }
                val rightBevelColor = Color(0xFF92400E)
                val leftBevelColor = Color(0xFFB45309)

                val highlightStart = Offset(startX + w * 0.18f, startY + h * 0.44f)
                val highlightEnd = Offset(startX + w * 0.88f, startY + h * 0.44f)
                val highlightStroke = 1.0.dp.toPx()
                val highlightColor = Color.White.copy(alpha = 0.90f)

                val starCenter = Offset(startX + w * 0.20f, startY - 2.5.dp.toPx())
                val baseStarRadius = 3.4.dp.toPx()
                val dot1Center = Offset(startX + 1.dp.toPx(), startY + 2.dp.toPx())
                val dot1Radius = 1.2.dp.toPx()
                val dot2Center = Offset(startX + w * 0.84f, startY + h + 2.dp.toPx())
                val dot2Radius = 1.1.dp.toPx()
                val dotGoldBase = Color(0xFFFFDF78)
                val starPath = Path()

                onDrawBehind {
                    val sparkleAnim = if (isScrollingState?.value == true) 0.7f else sparkleAnimState.value

                    drawCircle(brush = bgBrush, radius = circleRadius, center = center)
                    drawCircle(color = goldTintColor, radius = circleRadius, center = center)
                    drawCircle(brush = ringBrush, radius = circleRadius, center = center, style = outerRingStroke)
                    drawCircle(color = innerRingColor, radius = innerRingRadius, center = center, style = innerRingStroke)

                    drawPath(path = topFace, brush = topBrush)
                    drawPath(path = frontFace, brush = frontBrush)
                    drawPath(path = rightBevel, color = rightBevelColor)
                    drawPath(path = leftBevel, color = leftBevelColor)

                    drawLine(
                        color = highlightColor,
                        start = highlightStart,
                        end = highlightEnd,
                        strokeWidth = highlightStroke
                    )

                    val starRadius = baseStarRadius * (0.75f + 0.25f * sparkleAnim)
                    drawSparkleStar(starCenter, starRadius, Color.White.copy(alpha = 0.95f * sparkleAnim), starPath)

                    drawCircle(
                        color = dotGoldBase.copy(alpha = 0.85f * sparkleAnim),
                        radius = dot1Radius,
                        center = dot1Center
                    )
                    drawCircle(
                        color = dotGoldBase.copy(alpha = 0.80f * (1.6f - sparkleAnim)),
                        radius = dot2Radius,
                        center = dot2Center
                    )
                }
            }
    )
}

/**
 * آیکون + طلایی براق و شکیل بدون دایره احاطه‌کننده و بدون نقطه‌های نورانی
 */
@Composable
private fun PureGoldPlusIcon(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Spacer(
            modifier = Modifier
                .size(24.dp)
                .drawWithCache {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val plusLen = 8.dp.toPx()
                    val strokeWidth = 3.2.dp.toPx()
                    val hStart = Offset(center.x - plusLen, center.y)
                    val hEnd = Offset(center.x + plusLen, center.y)
                    val vStart = Offset(center.x, center.y - plusLen)
                    val vEnd = Offset(center.x, center.y + plusLen)
                    val goldStops = listOf(
                        Color(0xFFFFFBEB),
                        Color(0xFFFFDF78),
                        Color(0xFFF59E0B)
                    )
                    val hBrush = Brush.horizontalGradient(
                        goldStops,
                        startX = hStart.x,
                        endX = hEnd.x
                    )
                    val vBrush = Brush.verticalGradient(
                        goldStops,
                        startY = vStart.y,
                        endY = vEnd.y
                    )
                    onDrawBehind {
                        drawLine(
                            brush = hBrush,
                            start = hStart,
                            end = hEnd,
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            brush = vBrush,
                            start = vStart,
                            end = vEnd,
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round
                        )
                    }
                }
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSparkleStar(
    center: Offset,
    radius: Float,
    color: Color,
    reusablePath: Path = Path()
) {
    reusablePath.reset()
    reusablePath.moveTo(center.x, center.y - radius)
    reusablePath.quadraticTo(center.x, center.y, center.x + radius, center.y)
    reusablePath.quadraticTo(center.x, center.y, center.x, center.y + radius)
    reusablePath.quadraticTo(center.x, center.y, center.x - radius, center.y)
    reusablePath.quadraticTo(center.x, center.y, center.x, center.y - radius)
    reusablePath.close()
    drawPath(reusablePath, color)
    drawCircle(color, radius * 0.22f, center)
}
