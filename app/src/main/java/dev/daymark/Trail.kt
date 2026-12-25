package dev.daymark

import android.graphics.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.PathParser

// The same paths are scaled to the Compose card and the full-resolution share image.
private val hills =
    listOf(
            "M0 99 Q24 95 65 63 Q78 53 92 62 L117 81 L200 66 V100 H0 Z",
            "M14 100 Q46 84 72 80 C110 74 141 26 161 26 Q168 26 176 32 L200 47 V100 Z",
            "M50 100 Q83 90 101 85 C140 72 149 51 174 59 L200 69 V100 Z",
        )
        .map { PathParser.createPathFromPathData(it) }
private val routePath =
    PathParser.createPathFromPathData("M95 98 C97 82 130 90 130 70 S152 65 151 49 Q150 39 161 27")

internal fun Canvas.trail(x: Float, y: Float, w: Float, h: Float, fraction: Float, night: Boolean) {
    save()
    translate(x, y)
    scale(w / 200f, h / 100f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val colors =
        if (night) intArrayOf(0xff284763.toInt(), 0xff37688f.toInt(), 0xff4586ae.toInt())
        else intArrayOf(0xffd2e8fb.toInt(), 0xff8ec0e6.toInt(), 0xff5298c7.toInt())
    hills.forEachIndexed { i, path ->
        paint.shader =
            LinearGradient(
                0f,
                35f,
                0f,
                100f,
                colors[i],
                colors[i] and 0x00ffffff or 0x55000000,
                Shader.TileMode.CLAMP,
            )
        drawPath(path, paint)
    }
    paint.shader = null
    paint.color = 0xff264662.toInt()
    paint.strokeWidth = 1.4f
    drawLine(161f, 26f, 161f, 8f, paint)
    paint.color = 0xffff902e.toInt()
    drawPath(
        Path().apply {
            moveTo(161f, 8f)
            lineTo(177f, 13f)
            lineTo(161f, 18f)
            close()
        },
        paint,
    )
    val route = PathMeasure(routePath, false)
    val point = FloatArray(2)
    paint.color = android.graphics.Color.WHITE
    for (i in 0..14) {
        route.getPosTan(route.length * i / 14f, point, null)
        paint.alpha = if (i / 14f <= fraction) 255 else 90
        drawCircle(point[0], point[1], 1.35f, paint)
    }
    if (fraction > 0) {
        route.getPosTan(route.length * fraction, point, null)
        paint.alpha = 255
        drawCircle(point[0], point[1], 3.2f, paint)
    }
    restore()
}

internal const val leaf = "M5 19 Q1 6 21 3 Q22 22 7 18 M3 22 L15 10"
private const val tree = "M12 21 V12 M6 17 L11 11 H8 L12 4 L16 11 H13 L18 17 Z"
private const val sun =
    "M2 16 H22 M7 16 A5 5 0 0 1 17 16 M12 5 V7 M4 9 L6 10 M20 9 L18 10 M6 20 H18"
private const val peak = "M2 19 L10 5 L18 19 Z M7 11 L10 13 L13 11 M14 12 L17 8 L23 19 H18"

internal fun badgePath(goal: Int) =
    when (goal) {
        7 -> "M12 21 V13 Q3 13 3 5 Q12 5 12 13 Q12 3 21 3 Q21 13 12 13 M3 22 Q12 17 21 22"
        14 -> sun
        21 -> tree
        30 -> peak
        50 -> "M12 2 L15 9 L22 10 L17 15 L18 22 L12 18 L6 22 L7 15 L2 10 L9 9 Z"
        100 -> "M3 9 L8 3 H16 L21 9 L12 21 Z M3 9 H21 M8 3 L12 21 L16 3"
        else -> "M3 6 V7 L6 17 H18 L21 6 L15 11 L12 4 L9 11 Z M6 21 H18"
    }

internal fun habitPath(kind: String) =
    when (kind) {
        "👟",
        "🏃" ->
            "M3 16 Q7 15 10 6 L13 8 Q14 12 19 10 L22 15 Q14 17 9 20 H3 Z M3 18 Q8 19 13 16 L21 13 M9 9 L11 11 M7 12 L9 13"
        "🌱" -> leaf
        "📚" -> "M12 7 Q6 4 2 5 V18 Q6 17 12 20 Q18 17 22 18 V5 Q18 4 12 7 V20"
        "💊" -> "M4 13 L13 4 A5 5 0 0 1 20 11 L11 20 A5 5 0 0 1 4 13 Z M8 9 L15 16"
        "💧",
        "🧴" -> "M12 2 Q5 11 5 15 A7 7 0 0 0 19 15 Q19 11 12 2 M9 15 Q9 18 12 18"
        else -> "M4 12 L10 18 L20 6"
    }

@Composable
internal fun LineMark(data: String, ink: Color, modifier: Modifier) {
    val path = remember(data) { PathParser.createPathFromPathData(data) }
    val pen =
        remember(ink) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink.toArgb()
                style = Paint.Style.STROKE
                strokeWidth = 1.55f
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
        }
    Canvas(modifier) {
        with(drawContext.canvas.nativeCanvas) {
            save()
            scale(size.width / 24f, size.height / 24f)
            drawPath(path, pen)
            restore()
        }
    }
}
