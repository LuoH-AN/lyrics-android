package com.luoh.music.lrc.ui.home

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val PETAL_LOBES = 8
private const val PETAL_AMPLITUDE = 0.082f
private const val PETAL_SAMPLES = 96

private val HomeCoverPetalShape: Shape = GenericShape { size, _ ->
    addPath(buildPetalPath(size.width, size.height, inset = 0f))
}

internal fun homeCoverClipShape(shape: String): Shape = when (HomeLyricsPrefs.normalizeCoverShape(shape)) {
    HomeLyricsPrefs.COVER_SHAPE_ROUNDED -> RoundedCornerShape(12.dp)
    HomeLyricsPrefs.COVER_SHAPE_SQUARE -> RoundedCornerShape(3.dp)
    HomeLyricsPrefs.COVER_SHAPE_PETAL -> HomeCoverPetalShape
    else -> CircleShape
}

internal fun buildPetalPath(width: Float, height: Float, inset: Float): Path {
    val path = Path()
    val cx = width / 2f
    val cy = height / 2f
    val maxRadius = (min(width, height) / 2f - inset).coerceAtLeast(1f)
    val baseRadius = maxRadius / (1f + PETAL_AMPLITUDE)
    for (step in 0..PETAL_SAMPLES) {
        val fraction = step.toFloat() / PETAL_SAMPLES
        val angle = -PI / 2.0 + fraction * 2.0 * PI
        val radius = baseRadius * (1f + PETAL_AMPLITUDE * cos(PETAL_LOBES * (angle + PI / 2.0)).toFloat())
        val x = cx + radius * cos(angle).toFloat()
        val y = cy + radius * sin(angle).toFloat()
        if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

internal fun buildRoundedRectClockwisePath(width: Float, height: Float, inset: Float, cornerRadius: Float): Path {
    val left = inset
    val top = inset
    val right = (width - inset).coerceAtLeast(left + 1f)
    val bottom = (height - inset).coerceAtLeast(top + 1f)
    val r = cornerRadius.coerceIn(0f, min(right - left, bottom - top) / 2f)
    val cx = (left + right) / 2f
    return Path().apply {
        moveTo(cx, top)
        lineTo(right - r, top)
        if (r > 0f) arcTo(Rect(right - 2f * r, top, right, top + 2f * r), -90f, 90f, false)
        lineTo(right, bottom - r)
        if (r > 0f) arcTo(Rect(right - 2f * r, bottom - 2f * r, right, bottom), 0f, 90f, false)
        lineTo(left + r, bottom)
        if (r > 0f) arcTo(Rect(left, bottom - 2f * r, left + 2f * r, bottom), 90f, 90f, false)
        lineTo(left, top + r)
        if (r > 0f) arcTo(Rect(left, top, left + 2f * r, top + 2f * r), 180f, 90f, false)
        lineTo(cx, top)
        close()
    }
}

internal fun DrawScope.drawHomeCoverProgressRing(
    shape: String,
    progress: Float,
    trackColor: Color,
    progressColor: Color,
    strokePx: Float,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val inset = strokePx / 2f
    val normalized = HomeLyricsPrefs.normalizeCoverShape(shape)
    if (normalized == HomeLyricsPrefs.COVER_SHAPE_CIRCLE) {
        val bounds = Size(size.width - strokePx, size.height - strokePx)
        val style = Stroke(strokePx, cap = StrokeCap.Round)
        drawArc(trackColor, -90f, 360f, false, Offset(inset, inset), bounds, style = style)
        if (clamped > 0f) {
            drawArc(progressColor, -90f, 360f * clamped, false, Offset(inset, inset), bounds, style = style)
        }
        return
    }

    val perimeter = when (normalized) {
        HomeLyricsPrefs.COVER_SHAPE_ROUNDED -> buildRoundedRectClockwisePath(size.width, size.height, inset, 15.5.dp.toPx())
        HomeLyricsPrefs.COVER_SHAPE_SQUARE -> buildRoundedRectClockwisePath(size.width, size.height, inset, 5.dp.toPx())
        else -> buildPetalPath(size.width, size.height, inset)
    }
    val strokeStyle = Stroke(strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(perimeter, color = trackColor, style = strokeStyle)
    if (clamped > 0f) {
        if (clamped >= 0.999f) {
            drawPath(perimeter, color = progressColor, style = strokeStyle)
        } else {
            val measure = PathMeasure().apply { setPath(perimeter, forceClosed = false) }
            val segment = Path()
            if (measure.getSegment(0f, measure.length * clamped, segment, startWithMoveTo = true)) {
                drawPath(segment, color = progressColor, style = strokeStyle)
            }
        }
    }
}
