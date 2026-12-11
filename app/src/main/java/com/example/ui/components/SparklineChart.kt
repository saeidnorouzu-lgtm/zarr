package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun SparklineChart(
    points: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier.height(38.dp).width(110.dp)
) {
    if (points.size < 2) return

    val min = remember(points) { points.minOrNull() ?: 0f }
    val max = remember(points) { points.maxOrNull() ?: 1f }
    val range = remember(min, max) { if (max - min == 0f) 1f else max - min }

    val normalizedY = remember(points, min, range) {
        points.map { 1f - ((it - min) / range) }
    }

    val gradient = remember(lineColor) {
        Brush.verticalGradient(
            colors = listOf(
                lineColor.copy(alpha = 0.30f),
                lineColor.copy(alpha = 0.04f),
                Color.Transparent
            )
        )
    }

    Canvas(
        modifier = modifier.drawWithCache {
            val width = size.width
            val height = size.height
            val stepX = width / (normalizedY.size - 1)

            val path = Path()
            val fillPath = Path()

            val p0Y = normalizedY[0] * (height * 0.75f) + (height * 0.12f)
            path.moveTo(0f, p0Y)

            var prevX = 0f
            var prevY = p0Y

            for (i in 1 until normalizedY.size) {
                val currX = i * stepX
                val currY = normalizedY[i] * (height * 0.75f) + (height * 0.12f)
                val midX = prevX + (currX - prevX) / 2f

                path.cubicTo(
                    midX, prevY,
                    midX, currY,
                    currX, currY
                )
                prevX = currX
                prevY = currY
            }

            fillPath.addPath(path)
            fillPath.lineTo(width, height)
            fillPath.lineTo(0f, height)
            fillPath.close()

            val glowStroke = Stroke(width = 4.2.dp.toPx(), cap = StrokeCap.Round)
            val lineStroke = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
            val glowColor = Color.White.copy(alpha = 0.65f)

            onDrawBehind {
                drawPath(path = fillPath, brush = gradient)
                drawPath(path = path, color = glowColor, style = glowStroke)
                drawPath(path = path, color = lineColor, style = lineStroke)
            }
        }
    ) {}
}
