package com.luoh.music.lrc.ui.home

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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

/** Sample broad cover regions once; animated washes reuse their shaders at every frame. */
private fun albumFlowPalette(bitmap: Bitmap): List<Color> {
    return try {
        List(4) { region ->
            var red = 0L
            var green = 0L
            var blue = 0L
            var weight = 0L
            for (row in 0 until 6) for (column in 0 until 6) {
                val x = ((region % 2 + (column + .5f) / 6f) * bitmap.width / 2f)
                    .toInt().coerceIn(0, bitmap.width - 1)
                val y = ((region / 2 + (row + .5f) / 6f) * bitmap.height / 2f)
                    .toInt().coerceIn(0, bitmap.height - 1)
                val pixel = bitmap.getPixel(x, y)
                val alpha = pixel ushr 24
                red += (pixel ushr 16 and 255).toLong() * alpha
                green += (pixel ushr 8 and 255).toLong() * alpha
                blue += (pixel and 255).toLong() * alpha
                weight += alpha
            }
            if (weight == 0L) Color(0xFF24242C) else {
                val rgb = android.graphics.Color.rgb((red / weight).toInt(),
                    (green / weight).toInt(), (blue / weight).toInt())
                val hsv = FloatArray(3)
                android.graphics.Color.colorToHSV(rgb, hsv)
                hsv[1] = (hsv[1] * 1.12f).coerceAtMost(1f)
                hsv[2] = hsv[2].coerceIn(.22f, .88f)
                Color(android.graphics.Color.HSVToColor(hsv))
            }
        }
    } catch (_: IllegalArgumentException) {
        List(4) { Color(0xFF24242C) }
    } catch (_: IllegalStateException) {
        List(4) { Color(0xFF24242C) }
    }
}

@Composable
internal fun HomeFlowingBackground(bitmap: Bitmap, phase: () -> Float, blurPercent: Int,
    modifier: Modifier = Modifier) {
    val palette = remember(bitmap) { albumFlowPalette(bitmap) }
    Box(modifier.fillMaxSize().drawWithCache {
        val radius = hypot(size.width, size.height) * (.48f + blurPercent.coerceIn(0, 100) * .0035f)
        val brushes = palette.map { color -> Brush.radialGradient(
            0f to color.copy(alpha = .90f),
            .45f to color.copy(alpha = .62f),
            1f to color.copy(alpha = 0f),
            center = Offset.Zero,
            radius = radius.coerceAtLeast(1f),
        ) }
        val base = lerp(palette[0], Color.Black, .28f)
        onDrawBehind {
            drawRect(base)
            val now = phase()
            brushes.forEachIndexed { index, brush ->
                val angle = now + index * (PI / 2).toFloat()
                val x = size.width * (.5f + .30f * sin(angle) + .14f * sin(2f * angle + index * .7f))
                val y = size.height * (.5f + .32f * cos(angle) + .12f * sin(3f * angle))
                translate(left = x, top = y) {
                    scale(1f + .20f * cos(2f * angle), 1f + .20f * sin(3f * angle), pivot = Offset.Zero) {
                        drawCircle(brush, radius = radius, center = Offset.Zero)
                    }
                }
            }
        }
    })
}
