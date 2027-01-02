package com.luoh.music.lrc.ui.home

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.min
import kotlin.math.max
import kotlin.math.roundToInt

/** Extract coherent hue clusters from the original cover, including hardware-backed artwork. */
internal fun albumFlowPalette(bitmap: Bitmap): List<Color> {
    if (bitmap.isRecycled) return emptyList()
    var thumbnail: Bitmap? = null
    var readable: Bitmap? = null
    return try {
        val ratio = min(1f, 72f / max(bitmap.width, bitmap.height))
        val scaled = Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).roundToInt().coerceAtLeast(1),
            (bitmap.height * ratio).roundToInt().coerceAtLeast(1), true).also { thumbnail = it }
        val source = if (scaled.config == Bitmap.Config.HARDWARE)
            scaled.copy(Bitmap.Config.ARGB_8888, false)?.also { readable = it } ?: return emptyList()
        else scaled
        val weights = FloatArray(28)
        val counts = IntArray(28)
        val red = FloatArray(28)
        val green = FloatArray(28)
        val blue = FloatArray(28)
        val hsv = FloatArray(3)
        for (row in 0 until 24) for (column in 0 until 24) {
            val x = ((column + .5f) * source.width / 24f).toInt().coerceIn(0, source.width - 1)
            val y = ((row + .5f) * source.height / 24f).toInt().coerceIn(0, source.height - 1)
            val pixel = source.getPixel(x, y)
            val alpha = (pixel ushr 24) / 255f
            if (alpha < .05f) continue
            android.graphics.Color.colorToHSV(pixel, hsv)
            val colorful = hsv[1] >= .12f && hsv[2] >= .10f
            val bucket = if (colorful) (hsv[0] / 15f).toInt().coerceIn(0, 23)
                else 24 + (hsv[2] * 4f).toInt().coerceIn(0, 3)
            val weight = alpha * (if (colorful) .2f + .8f * hsv[1] else .04f)
            weights[bucket] += weight
            counts[bucket]++
            red[bucket] += (pixel ushr 16 and 255) * weight
            green[bucket] += (pixel ushr 8 and 255) * weight
            blue[bucket] += (pixel and 255) * weight
        }
        val vivid = (0 until 24).filter { counts[it] >= 2 && weights[it] > 0f }
        val candidates = if (vivid.isNotEmpty()) vivid else (0 until 28).filter { weights[it] > 0f }
        val colors = candidates.sortedByDescending { weights[it] }.take(4).map { bucket ->
            val rgb = android.graphics.Color.rgb((red[bucket] / weights[bucket]).roundToInt().coerceIn(0, 255),
                (green[bucket] / weights[bucket]).roundToInt().coerceIn(0, 255),
                (blue[bucket] / weights[bucket]).roundToInt().coerceIn(0, 255))
            android.graphics.Color.colorToHSV(rgb, hsv)
            hsv[1] = (hsv[1] * 1.10f).coerceAtMost(1f)
            hsv[2] = hsv[2].coerceIn(.18f, .94f)
            Color(android.graphics.Color.HSVToColor(hsv))
        }
        if (colors.isEmpty()) emptyList() else List(4) { index ->
            val color = colors[index % colors.size]
            if (index < colors.size) color else lerp(color, if (index % 2 == 0) Color.White else Color.Black, .10f)
        }
    } catch (_: IllegalArgumentException) {
        emptyList()
    } catch (_: IllegalStateException) {
        emptyList()
    } finally {
        readable?.takeIf { it !== bitmap }?.recycle()
        thumbnail?.takeIf { it !== bitmap && it !== readable }?.recycle()
    }
}

@Composable
internal fun HomeFlowingBackground(bitmap: Bitmap, phase: () -> Float, blurPercent: Int,
    modifier: Modifier = Modifier, sourcePalette: List<Color> = emptyList(), musicPulse: State<Float>? = null) {
    val accent = MaterialTheme.colorScheme.primary
    val palette = remember(bitmap, sourcePalette, accent) {
        val colors = sourcePalette.ifEmpty { albumFlowPalette(bitmap) }
        if (colors.isNotEmpty() && colors.all { maxOf(it.red, it.green, it.blue) - minOf(it.red, it.green, it.blue) < .06f })
            colors.mapIndexed { index, color -> lerp(color, accent, .35f + index * .10f) } else colors
    }
    if (palette.isEmpty()) return
    Box(modifier.fillMaxSize().drawWithCache {
        val radius = hypot(size.width, size.height) * (.48f + blurPercent.coerceIn(0, 100) * .0035f)
        val brushes = palette.map { color -> Brush.radialGradient(
            0f to color.copy(alpha = .90f),
            .45f to color.copy(alpha = .62f),
            1f to color.copy(alpha = 0f),
            center = Offset.Zero,
            radius = radius.coerceAtLeast(1f),
        ) }
        onDrawBehind {
            val now = phase()
            val beat = (musicPulse?.value ?: 0f).coerceIn(0f, 1f)
            brushes.forEachIndexed { index, brush ->
                val angle = now + index * (PI / 2).toFloat()
                val x = size.width * (.5f + .30f * sin(angle) + .14f * sin(2f * angle + index * .7f) + .012f * beat * cos(angle))
                val y = size.height * (.5f + .32f * cos(angle) + .12f * sin(3f * angle) + .008f * beat * sin(angle))
                translate(left = x, top = y) {
                    scale(1f + .20f * cos(2f * angle) + .07f * beat,
                        1f + .20f * sin(3f * angle) + .05f * beat, pivot = Offset.Zero) {
                        drawCircle(brush, radius = radius, center = Offset.Zero)
                    }
                }
            }
        }
    })
}
