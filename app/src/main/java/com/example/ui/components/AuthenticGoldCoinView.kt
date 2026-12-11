package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/**
 * انواع سکه طلای رسمی جهت نمایش طراحی وکتور اختصاصی مشابه سکه واقعی
 */
enum class AuthenticCoinVisualType {
    EMAMI,         // سکه امامی با پرتره و کنگره و سال ۱۳۸۶
    BAHAR_AZADI,   // سکه تمام بهار آزادی طرح قدیم با شش‌ضلعی هندسی و گل و بوته اسلیمی
    HALF_BAHAR,    // نیم سکه بهار آزادی
    QUARTER_BAHAR, // ربع سکه بهار آزادی
    GOLD_18,       // طلای ۱۸ عیار - شمش/مدال نفیس با حک 750 و عیار 18
    GOLD_24,       // طلای ۲۴ عیار - شمش طلای خالص شمش سوئیسی با حک 999.9 و عیار 24
    MESGHAL        // مثقال طلا - ترازوی زرگری سنتی و نماد رسمی مثقال
}

/**
 * کامپوننت تصویر سکه طلای واقعی با طراحی پرجزییات بر اساس تصاویر ارسالی کاربر (emami.jpg و bahar.jpg)
 */
@Composable
fun AuthenticGoldCoinView(
    type: AuthenticCoinVisualType,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp
) {
    // پالت طلایی واقعی سکه برگرفته از تصاویر
    val rimOuterColor = Color(0xFF8A6218)
    val goldHighlight = Color(0xFFFFF0A3)
    val goldSurfaceBase = Color(0xFFF1C748)
    val goldDeepShadow = Color(0xFF9E6D08)
    val reliefEngravingColor = Color(0xFF7A4E03)

    Box(
        modifier = modifier
            .size(size)
            .shadow(2.dp, CircleShape)
            .clip(CircleShape)
            .border(0.8.dp, rimOuterColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val radius = this.size.minDimension / 2f

            // ۱. زمینه مدال طلای صیقلی با گرادیان نوری زاویه‌دار
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        goldHighlight,
                        goldSurfaceBase,
                        Color(0xFFDC9E1A),
                        goldDeepShadow
                    ),
                    center = Offset(center.x - radius * 0.25f, center.y - radius * 0.25f),
                    radius = radius * 1.15f
                ),
                radius = radius,
                center = center
            )

            // ۲. حاشیه دانه‌تسبیحی دور سکه (Beaded Rim) مشابه سکه‌های واقعی بانک مرکزی
            val numBeads = 36
            val beadDistance = radius * 0.90f
            val beadRadius = radius * 0.032f
            for (i in 0 until numBeads) {
                val angle = Math.toRadians((i * (360.0 / numBeads)))
                val bx = center.x + beadDistance * cos(angle).toFloat()
                val by = center.y + beadDistance * sin(angle).toFloat()
                drawCircle(
                    color = Color(0xFFFFFDE8),
                    radius = beadRadius,
                    center = Offset(bx, by)
                )
                drawCircle(
                    color = reliefEngravingColor.copy(alpha = 0.5f),
                    radius = beadRadius * 0.6f,
                    center = Offset(bx + 0.5f, by + 0.5f)
                )
            }

            // ۳. حلقه داخلی برجسته سکه
            drawCircle(
                color = reliefEngravingColor.copy(alpha = 0.45f),
                radius = radius * 0.83f,
                center = center,
                style = Stroke(width = radius * 0.035f)
            )

            when (type) {
                AuthenticCoinVisualType.EMAMI -> {
                    // ==========================================
                    // نقش سکه امامی (emami.jpg):
                    // پرتره مشخص با کنتراست عمیق، خطوط برجسته، عمامه و محاسن و کتیبه سال ۱۳۸۶
                    // ==========================================
                    val headW = radius * 0.94f
                    val headH = radius * 0.98f
                    val headLeft = center.x - headW * 0.50f
                    val headTop = center.y - headH * 0.60f

                    val deepRelief = Color(0xFF5C3700)
                    val darkBronze = Color(0xFF4A2B00)
                    val brightGoldHighlight = Color(0xFFFFF7C2)

                    // نیم‌تنه و شانه لباس عبا (در زیر)
                    val bodyPath = Path().apply {
                        moveTo(headLeft + headW * 0.08f, headTop + headH * 0.96f)
                        cubicTo(
                            headLeft + headW * 0.22f, headTop + headH * 0.76f,
                            headLeft + headW * 0.78f, headTop + headH * 0.76f,
                            headLeft + headW * 0.92f, headTop + headH * 0.96f
                        )
                        lineTo(headLeft + headW * 0.08f, headTop + headH * 0.96f)
                        close()
                    }
                    drawPath(path = bodyPath, color = deepRelief)
                    drawPath(
                        path = bodyPath,
                        color = darkBronze,
                        style = Stroke(width = radius * 0.04f)
                    )

                    // عمامه (Turban) با حجم برجسته
                    val turbanPath = Path().apply {
                        moveTo(headLeft + headW * 0.24f, headTop + headH * 0.42f)
                        cubicTo(
                            headLeft + headW * 0.12f, headTop + headH * 0.16f,
                            headLeft + headW * 0.46f, headTop + headH * 0.02f,
                            headLeft + headW * 0.80f, headTop + headH * 0.16f
                        )
                        cubicTo(
                            headLeft + headW * 0.92f, headTop + headH * 0.28f,
                            headLeft + headW * 0.84f, headTop + headH * 0.44f,
                            headLeft + headW * 0.64f, headTop + headH * 0.46f
                        )
                        close()
                    }
                    drawPath(
                        path = turbanPath,
                        brush = Brush.linearGradient(
                            colors = listOf(brightGoldHighlight, goldSurfaceBase, deepRelief),
                            start = Offset(headLeft + headW * 0.2f, headTop),
                            end = Offset(headLeft + headW * 0.8f, headTop + headH * 0.45f)
                        )
                    )
                    drawPath(
                        path = turbanPath,
                        color = darkBronze,
                        style = Stroke(width = radius * 0.045f)
                    )
                    // خطوط پیچ و لایه‌های عمامه
                    drawArc(
                        color = darkBronze,
                        startAngle = 175f,
                        sweepAngle = 130f,
                        useCenter = false,
                        topLeft = Offset(headLeft + headW * 0.24f, headTop + headH * 0.11f),
                        size = Size(headW * 0.52f, headH * 0.28f),
                        style = Stroke(width = radius * 0.042f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = darkBronze,
                        startAngle = 180f,
                        sweepAngle = 120f,
                        useCenter = false,
                        topLeft = Offset(headLeft + headW * 0.28f, headTop + headH * 0.20f),
                        size = Size(headW * 0.46f, headH * 0.22f),
                        style = Stroke(width = radius * 0.038f, cap = StrokeCap.Round)
                    )

                    // صورت و پیشانی
                    val faceTopLeft = Offset(headLeft + headW * 0.32f, headTop + headH * 0.32f)
                    val faceSize = Size(headW * 0.40f, headH * 0.35f)
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFFFDFA), brightGoldHighlight, deepRelief),
                            center = Offset(headLeft + headW * 0.52f, headTop + headH * 0.42f),
                            radius = headW * 0.35f
                        ),
                        topLeft = faceTopLeft,
                        size = faceSize
                    )
                    drawOval(
                        color = darkBronze,
                        topLeft = faceTopLeft,
                        size = faceSize,
                        style = Stroke(width = radius * 0.035f)
                    )

                    // ابرو، چشم و بینی با خطوط کانتور برجسته
                    // ابرو
                    drawLine(
                        color = darkBronze,
                        start = Offset(headLeft + headW * 0.38f, headTop + headH * 0.41f),
                        end = Offset(headLeft + headW * 0.54f, headTop + headH * 0.40f),
                        strokeWidth = radius * 0.045f,
                        cap = StrokeCap.Round
                    )
                    // چشم
                    drawCircle(
                        color = darkBronze,
                        radius = radius * 0.032f,
                        center = Offset(headLeft + headW * 0.45f, headTop + headH * 0.46f)
                    )
                    // بینی
                    val nosePath = Path().apply {
                        moveTo(headLeft + headW * 0.44f, headTop + headH * 0.44f)
                        lineTo(headLeft + headW * 0.40f, headTop + headH * 0.54f)
                        lineTo(headLeft + headW * 0.48f, headTop + headH * 0.54f)
                    }
                    drawPath(path = nosePath, color = darkBronze, style = Stroke(width = radius * 0.035f, cap = StrokeCap.Round))

                    // محاسن و ریش پرپشت و مشخص
                    val beardPath = Path().apply {
                        moveTo(headLeft + headW * 0.28f, headTop + headH * 0.50f)
                        cubicTo(
                            headLeft + headW * 0.18f, headTop + headH * 0.72f,
                            headLeft + headW * 0.46f, headTop + headH * 0.94f,
                            headLeft + headW * 0.72f, headTop + headH * 0.84f
                        )
                        cubicTo(
                            headLeft + headW * 0.78f, headTop + headH * 0.68f,
                            headLeft + headW * 0.74f, headTop + headH * 0.52f,
                            headLeft + headW * 0.60f, headTop + headH * 0.48f
                        )
                        close()
                    }
                    drawPath(
                        path = beardPath,
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFFF8E1), goldSurfaceBase, deepRelief),
                            start = Offset(center.x, headTop + headH * 0.5f),
                            end = Offset(center.x, headTop + headH * 0.92f)
                        )
                    )
                    drawPath(
                        path = beardPath,
                        color = darkBronze,
                        style = Stroke(width = radius * 0.042f)
                    )

                    // شیارهای بافت ریش
                    for (step in 1..4) {
                        val fraction = step / 5f
                        val rx = headLeft + headW * (0.32f + fraction * 0.35f)
                        val ryStart = headTop + headH * (0.58f + fraction * 0.08f)
                        val ryEnd = headTop + headH * (0.80f + fraction * 0.04f)
                        drawLine(
                            color = deepRelief.copy(alpha = 0.85f),
                            start = Offset(rx, ryStart),
                            end = Offset(rx - radius * 0.03f, ryEnd),
                            strokeWidth = radius * 0.028f,
                            cap = StrokeCap.Round
                        )
                    }

                    // کتیبه سال ۱۳۸۶ در پایین سکه
                    val textArcY = center.y + radius * 0.75f
                    // خط کتیبه
                    drawLine(
                        color = darkBronze,
                        start = Offset(center.x - radius * 0.34f, textArcY),
                        end = Offset(center.x + radius * 0.34f, textArcY),
                        strokeWidth = radius * 0.045f,
                        cap = StrokeCap.Round
                    )
                    // نقطه/نشان‌های ظریف زیر کتیبه
                    drawCircle(color = darkBronze, radius = radius * 0.03f, center = Offset(center.x - radius * 0.16f, textArcY + radius * 0.07f))
                    drawCircle(color = darkBronze, radius = radius * 0.03f, center = Offset(center.x, textArcY + radius * 0.07f))
                    drawCircle(color = darkBronze, radius = radius * 0.03f, center = Offset(center.x + radius * 0.16f, textArcY + radius * 0.07f))
                }

                AuthenticCoinVisualType.BAHAR_AZADI,
                AuthenticCoinVisualType.HALF_BAHAR,
                AuthenticCoinVisualType.QUARTER_BAHAR -> {
                    // ==========================================
                    // نقش سکه بهار آزادی، نیم و ربع (bahar.jpg):
                    // الگوی هندسی مشبک گره شش‌ضلعی در مرکز + حاشیه اسلیمی + قوس متن «بانک ملی ایران»
                    // ==========================================
                    val hexRadius = radius * 0.52f
                    val hexPath = Path()
                    for (i in 0 until 6) {
                        val angle = Math.toRadians((i * 60.0 - 30.0))
                        val hx = center.x + hexRadius * cos(angle).toFloat()
                        val hy = (center.y - radius * 0.04f) + hexRadius * sin(angle).toFloat()
                        if (i == 0) hexPath.moveTo(hx, hy) else hexPath.lineTo(hx, hy)
                    }
                    hexPath.close()

                    // کادر شش‌ضلعی اسلیمی بهار آزادی
                    drawPath(
                        path = hexPath,
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFFF29A), Color(0xFFD69A1C), reliefEngravingColor),
                            center = center,
                            radius = hexRadius
                        ),
                        style = Fill
                    )
                    drawPath(
                        path = hexPath,
                        color = reliefEngravingColor,
                        style = Stroke(width = radius * 0.045f)
                    )

                    // نقوش گره هندسی چرخشی درون شش‌ضلعی (geometric maze arabesque)
                    val innerR = hexRadius * 0.65f
                    val innerHex = Path()
                    for (i in 0 until 6) {
                        val angle = Math.toRadians((i * 60.0))
                        val hx = center.x + innerR * cos(angle).toFloat()
                        val hy = (center.y - radius * 0.04f) + innerR * sin(angle).toFloat()
                        if (i == 0) innerHex.moveTo(hx, hy) else innerHex.lineTo(hx, hy)
                    }
                    innerHex.close()
                    drawPath(
                        path = innerHex,
                        color = reliefEngravingColor.copy(alpha = 0.8f),
                        style = Stroke(width = radius * 0.04f)
                    )

                    // گل و بوته اسلیمی دور شش‌ضلعی (Leaf Motifs around border)
                    val numLeaves = 12
                    val leafDist = radius * 0.70f
                    for (i in 0 until numLeaves) {
                        val angle = Math.toRadians((i * (360.0 / numLeaves)))
                        val lx = center.x + leafDist * cos(angle).toFloat()
                        val ly = (center.y - radius * 0.04f) + leafDist * sin(angle).toFloat()
                        drawCircle(
                            color = reliefEngravingColor.copy(alpha = 0.6f),
                            radius = radius * 0.045f,
                            center = Offset(lx, ly)
                        )
                    }

                    // خط منحنی پایین (مشابه متن حک‌شده بانک در bahar.jpg)
                    val bankTextY = center.y + radius * 0.68f
                    drawArc(
                        color = reliefEngravingColor,
                        startAngle = 20f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(center.x - radius * 0.40f, bankTextY - radius * 0.12f),
                        size = Size(radius * 0.80f, radius * 0.24f),
                        style = Stroke(width = radius * 0.04f, cap = StrokeCap.Round)
                    )
                }

                AuthenticCoinVisualType.GOLD_18 -> {
                    // ==========================================
                    // نماد طلای ۱۸ عیار:
                    // شمش لوکس طلا با عیار استاندارد ۷۵۰ و نماد خلوص ۱۸
                    // ==========================================
                    val barW = radius * 0.96f
                    val barH = radius * 1.15f
                    val barLeft = center.x - barW / 2f
                    val barTop = center.y - barH / 2f

                    // بدنه ذوزنقه‌ای شکل شمش طلا (Gold Ingot)
                    val ingotPath = Path().apply {
                        moveTo(barLeft + barW * 0.12f, barTop)
                        lineTo(barLeft + barW * 0.88f, barTop)
                        lineTo(barLeft + barW, barTop + barH)
                        lineTo(barLeft, barTop + barH)
                        close()
                    }
                    drawPath(
                        path = ingotPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFFFFFDE0), Color(0xFFF6C844), Color(0xFF8F5C04)),
                            startY = barTop,
                            endY = barTop + barH
                        )
                    )
                    drawPath(
                        path = ingotPath,
                        color = Color(0xFF5E3B00),
                        style = Stroke(width = radius * 0.045f)
                    )

                    // حاشیه فرورفته دور شمش
                    val innerIngot = Path().apply {
                        moveTo(barLeft + barW * 0.20f, barTop + barH * 0.08f)
                        lineTo(barLeft + barW * 0.80f, barTop + barH * 0.08f)
                        lineTo(barLeft + barW * 0.88f, barTop + barH * 0.92f)
                        lineTo(barLeft + barW * 0.12f, barTop + barH * 0.92f)
                        close()
                    }
                    drawPath(
                        path = innerIngot,
                        color = Color(0xFF5E3B00).copy(alpha = 0.6f),
                        style = Stroke(width = radius * 0.035f)
                    )

                    // لوگوی ریخته‌گری تاج/ستاره در بالا
                    drawCircle(
                        color = Color(0xFF5E3B00),
                        radius = radius * 0.08f,
                        center = Offset(center.x, barTop + barH * 0.24f)
                    )
                    drawCircle(
                        color = Color(0xFFFFF7C2),
                        radius = radius * 0.04f,
                        center = Offset(center.x, barTop + barH * 0.24f)
                    )

                    // عدد ۱۸ یا 18K در وسط
                    // خط مشخصه 18
                    drawLine(
                        color = Color(0xFF4A2E00),
                        start = Offset(center.x - radius * 0.18f, center.y - radius * 0.08f),
                        end = Offset(center.x - radius * 0.18f, center.y + radius * 0.12f),
                        strokeWidth = radius * 0.05f,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = Color(0xFF4A2E00),
                        radius = radius * 0.08f,
                        center = Offset(center.x + radius * 0.12f, center.y - radius * 0.02f)
                    )
                    drawCircle(
                        color = Color(0xFF4A2E00),
                        radius = radius * 0.09f,
                        center = Offset(center.x + radius * 0.12f, center.y + radius * 0.12f)
                    )

                    // حک استاندارد ۷۵۰ در پایین
                    drawLine(
                        color = Color(0xFF5E3B00),
                        start = Offset(center.x - radius * 0.25f, barTop + barH * 0.82f),
                        end = Offset(center.x + radius * 0.25f, barTop + barH * 0.82f),
                        strokeWidth = radius * 0.035f,
                        cap = StrokeCap.Round
                    )
                    // علامت اختصاری ۷۵۰
                    drawCircle(color = Color(0xFF5E3B00), radius = radius * 0.03f, center = Offset(center.x - radius * 0.14f, barTop + barH * 0.82f))
                    drawCircle(color = Color(0xFF5E3B00), radius = radius * 0.03f, center = Offset(center.x, barTop + barH * 0.82f))
                    drawCircle(color = Color(0xFF5E3B00), radius = radius * 0.03f, center = Offset(center.x + radius * 0.14f, barTop + barH * 0.82f))
                }

                AuthenticCoinVisualType.GOLD_24 -> {
                    // ==========================================
                    // نماد طلای ۲۴ عیار:
                    // شمش طلای سوئیسی ۹۹۹.۹ با جلای خالص و بالاترین عیار
                    // ==========================================
                    val barW = radius * 1.0f
                    val barH = radius * 1.18f
                    val barLeft = center.x - barW / 2f
                    val barTop = center.y - barH / 2f

                    // شمش طلای خالص ۲۴ عیار با براقیت ویژه
                    val ingotPath = Path().apply {
                        moveTo(barLeft + barW * 0.10f, barTop)
                        lineTo(barLeft + barW * 0.90f, barTop)
                        lineTo(barLeft + barW, barTop + barH)
                        lineTo(barLeft, barTop + barH)
                        close()
                    }
                    drawPath(
                        path = ingotPath,
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFFFFFF), Color(0xFFFFDF60), Color(0xFFD49B0E), Color(0xFF634100)),
                            start = Offset(barLeft, barTop),
                            end = Offset(barLeft + barW, barTop + barH)
                        )
                    )
                    drawPath(
                        path = ingotPath,
                        color = Color(0xFF4A2B00),
                        style = Stroke(width = radius * 0.048f)
                    )

                    // کادر برجسته داخلی شمش سوئیسی
                    val innerFrame = Path().apply {
                        moveTo(barLeft + barW * 0.18f, barTop + barH * 0.08f)
                        lineTo(barLeft + barW * 0.82f, barTop + barH * 0.08f)
                        lineTo(barLeft + barW * 0.88f, barTop + barH * 0.92f)
                        lineTo(barLeft + barW * 0.12f, barTop + barH * 0.92f)
                        close()
                    }
                    drawPath(
                        path = innerFrame,
                        color = Color(0xFF4A2B00).copy(alpha = 0.7f),
                        style = Stroke(width = radius * 0.038f)
                    )

                    // مهر خلوص 999.9 سوئیس در بالا
                    drawOval(
                        color = Color(0xFF4A2B00),
                        topLeft = Offset(center.x - radius * 0.28f, barTop + barH * 0.14f),
                        size = Size(radius * 0.56f, radius * 0.22f),
                        style = Stroke(width = radius * 0.035f)
                    )
                    // ستاره یا الماس در مرکز مهر
                    drawCircle(
                        color = Color(0xFFFFFDE0),
                        radius = radius * 0.055f,
                        center = Offset(center.x, barTop + barH * 0.25f)
                    )

                    // ۲۴ عیار حک شده در وسط
                    // عدد 2
                    val num2Path = Path().apply {
                        moveTo(center.x - radius * 0.26f, center.y - radius * 0.06f)
                        lineTo(center.x - radius * 0.10f, center.y - radius * 0.06f)
                        lineTo(center.x - radius * 0.26f, center.y + radius * 0.14f)
                        lineTo(center.x - radius * 0.08f, center.y + radius * 0.14f)
                    }
                    drawPath(path = num2Path, color = Color(0xFF4A2B00), style = Stroke(width = radius * 0.05f, cap = StrokeCap.Round))

                    // عدد 4
                    val num4Path = Path().apply {
                        moveTo(center.x + radius * 0.12f, center.y - radius * 0.06f)
                        lineTo(center.x + radius * 0.04f, center.y + radius * 0.06f)
                        lineTo(center.x + radius * 0.26f, center.y + radius * 0.06f)
                        moveTo(center.x + radius * 0.18f, center.y - radius * 0.06f)
                        lineTo(center.x + radius * 0.18f, center.y + radius * 0.14f)
                    }
                    drawPath(path = num4Path, color = Color(0xFF4A2B00), style = Stroke(width = radius * 0.05f, cap = StrokeCap.Round))

                    // نشان 999.9 در پایین
                    drawLine(
                        color = Color(0xFF4A2B00),
                        start = Offset(center.x - radius * 0.26f, barTop + barH * 0.80f),
                        end = Offset(center.x + radius * 0.26f, barTop + barH * 0.80f),
                        strokeWidth = radius * 0.042f,
                        cap = StrokeCap.Round
                    )
                    for (dot in -2..2) {
                        drawCircle(
                            color = Color(0xFF4A2B00),
                            radius = radius * 0.024f,
                            center = Offset(center.x + dot * radius * 0.11f, barTop + barH * 0.86f)
                        )
                    }
                }

                AuthenticCoinVisualType.MESGHAL -> {
                    // ==========================================
                    // نماد مثقال طلا:
                    // ترازوی شاهین‌دار زرگری سنتی و سنگ مثقال روی سکه طلایی
                    // ==========================================
                    val scaleTop = center.y - radius * 0.52f
                    val scaleBottom = center.y + radius * 0.58f

                    // ستون عمودی ترازو
                    drawLine(
                        color = Color(0xFF4A2B00),
                        start = Offset(center.x, scaleTop + radius * 0.12f),
                        end = Offset(center.x, scaleBottom),
                        strokeWidth = radius * 0.055f,
                        cap = StrokeCap.Round
                    )
                    // سرستون ترازو (حلقه زرگری)
                    drawCircle(
                        color = Color(0xFF4A2B00),
                        radius = radius * 0.08f,
                        center = Offset(center.x, scaleTop + radius * 0.08f),
                        style = Stroke(width = radius * 0.038f)
                    )

                    // پایه پهن ترازو
                    val baseW = radius * 0.44f
                    drawLine(
                        color = Color(0xFF4A2B00),
                        start = Offset(center.x - baseW / 2f, scaleBottom),
                        end = Offset(center.x + baseW / 2f, scaleBottom),
                        strokeWidth = radius * 0.06f,
                        cap = StrokeCap.Round
                    )

                    // شاهین افقی متوازن ترازو
                    val beamY = scaleTop + radius * 0.24f
                    val beamLen = radius * 0.65f
                    drawLine(
                        color = Color(0xFF4A2B00),
                        start = Offset(center.x - beamLen, beamY),
                        end = Offset(center.x + beamLen, beamY),
                        strokeWidth = radius * 0.048f,
                        cap = StrokeCap.Round
                    )
                    // مفصل مرکزی شاهین
                    drawCircle(
                        color = Color(0xFFFFF7C2),
                        radius = radius * 0.05f,
                        center = Offset(center.x, beamY)
                    )
                    drawCircle(
                        color = Color(0xFF4A2B00),
                        radius = radius * 0.05f,
                        center = Offset(center.x, beamY),
                        style = Stroke(width = radius * 0.03f)
                    )

                    // کفه چپ ترازو با زنجیر
                    val leftX = center.x - beamLen * 0.88f
                    val panY = beamY + radius * 0.40f
                    val panW = radius * 0.32f
                    drawLine(color = Color(0xFF5E3B00), start = Offset(leftX, beamY), end = Offset(leftX - panW * 0.35f, panY), strokeWidth = radius * 0.024f)
                    drawLine(color = Color(0xFF5E3B00), start = Offset(leftX, beamY), end = Offset(leftX + panW * 0.35f, panY), strokeWidth = radius * 0.024f)
                    drawArc(
                        color = Color(0xFF4A2B00),
                        startAngle = 0f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(leftX - panW / 2f, panY - radius * 0.04f),
                        size = Size(panW, radius * 0.16f)
                    )
                    // سنگ طلای درون کفه چپ
                    drawCircle(
                        color = Color(0xFFFFF7C2),
                        radius = radius * 0.055f,
                        center = Offset(leftX, panY - radius * 0.02f)
                    )

                    // کفه راست ترازو با زنجیر
                    val rightX = center.x + beamLen * 0.88f
                    drawLine(color = Color(0xFF5E3B00), start = Offset(rightX, beamY), end = Offset(rightX - panW * 0.35f, panY), strokeWidth = radius * 0.024f)
                    drawLine(color = Color(0xFF5E3B00), start = Offset(rightX, beamY), end = Offset(rightX + panW * 0.35f, panY), strokeWidth = radius * 0.024f)
                    drawArc(
                        color = Color(0xFF4A2B00),
                        startAngle = 0f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(rightX - panW / 2f, panY - radius * 0.04f),
                        size = Size(panW, radius * 0.16f)
                    )
                    // شمش کوچک درون کفه راست
                    drawCircle(
                        color = Color(0xFFFFF7C2),
                        radius = radius * 0.055f,
                        center = Offset(rightX, panY - radius * 0.02f)
                    )

                    // کتیبه هلال ظریف زیر ترازو
                    val ribbonY = center.y + radius * 0.74f
                    drawArc(
                        color = Color(0xFF4A2B00),
                        startAngle = 20f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(center.x - radius * 0.36f, ribbonY - radius * 0.08f),
                        size = Size(radius * 0.72f, radius * 0.18f),
                        style = Stroke(width = radius * 0.038f, cap = StrokeCap.Round)
                    )
                }
            }

            // ۴. درخشش خطی مورب متالیک روی کل سکه
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.0f),
                        Color.White.copy(alpha = 0.35f),
                        Color.White.copy(alpha = 0.0f)
                    ),
                    start = Offset(center.x - radius * 0.8f, center.y - radius * 0.8f),
                    end = Offset(center.x + radius * 0.8f, center.y + radius * 0.8f)
                ),
                start = Offset(center.x - radius * 0.9f, center.y - radius * 0.9f),
                end = Offset(center.x + radius * 0.9f, center.y + radius * 0.9f),
                strokeWidth = radius * 0.18f
            )
        }

        // برای نیم و ربع، یک نشان کوچک و ظریف (۱/۲ یا ۱/۴) برای وضوح بیشتر کاربر
        if (type == AuthenticCoinVisualType.HALF_BAHAR && size >= 32.dp) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-1).dp, y = (-1).dp)
                    .background(Color(0xDD3B2501), CircleShape)
                    .border(0.6.dp, Color(0xFFFFE082), CircleShape)
                    .size(if (size > 40.dp) 17.dp else 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "½",
                    color = Color(0xFFFFD54F),
                    fontSize = if (size > 40.dp) 10.sp else 8.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else if (type == AuthenticCoinVisualType.QUARTER_BAHAR && size >= 32.dp) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-1).dp, y = (-1).dp)
                    .background(Color(0xDD3B2501), CircleShape)
                    .border(0.6.dp, Color(0xFFFFE082), CircleShape)
                    .size(if (size > 40.dp) 17.dp else 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "¼",
                    color = Color(0xFFFFD54F),
                    fontSize = if (size > 40.dp) 10.sp else 8.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
