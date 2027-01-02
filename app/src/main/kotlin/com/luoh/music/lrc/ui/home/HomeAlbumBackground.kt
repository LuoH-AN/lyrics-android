package com.luoh.music.lrc.ui.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import com.luoh.music.lrc.ui.agora.LocalAgoraMotionPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class HomeAlbumScrim(val top: Float, val middle: Float, val bottom: Float)

internal fun homeAlbumTargetMaxDim(blurPercent: Int): Float = when {
    blurPercent <= 0 -> 720f
    blurPercent <= 20 -> 360f
    else -> 240f
}

internal fun estimateAlbumLuminance(bitmap: Bitmap?): Float {
    if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return 0.5f
    if (bitmap.config == Bitmap.Config.HARDWARE) return 0.5f
    return try {
        val cols = min(12, bitmap.width)
        val rows = min(12, bitmap.height)
        var sum = 0.0
        var count = 0
        for (ry in 0 until rows) {
            val y = ((ry + 0.5f) * bitmap.height / rows).toInt().coerceIn(0, bitmap.height - 1)
            for (rx in 0 until cols) {
                val x = ((rx + 0.5f) * bitmap.width / cols).toInt().coerceIn(0, bitmap.width - 1)
                val pixel = bitmap.getPixel(x, y)
                val r = (pixel ushr 16) and 255
                val g = (pixel ushr 8) and 255
                val b = pixel and 255
                sum += (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
                count++
            }
        }
        if (count == 0) 0.5f else (sum / count).toFloat().coerceIn(0f, 1f)
    } catch (_: IllegalArgumentException) {
        0.5f
    } catch (_: IllegalStateException) {
        0.5f
    }
}

internal fun homeAlbumScrim(luminance: Float, blurPercent: Int): HomeAlbumScrim {
    val luma = luminance.coerceIn(0f, 1f)
    val crispRelief = if (blurPercent <= 0) 0.06f * (1f - luma * 0.65f) else 0f
    return HomeAlbumScrim(
        top = (0.24f + luma * 0.30f - crispRelief).coerceIn(0.18f, 0.56f),
        middle = (0.32f + luma * 0.30f - crispRelief).coerceIn(0.24f, 0.64f),
        bottom = (0.48f + luma * 0.24f - crispRelief * 0.5f).coerceIn(0.42f, 0.74f),
    )
}

/** A small, preblurred copy also works on Android 8–11, where Compose blur is unavailable. */
internal fun prepareHomeAlbumBackground(
    cover: Bitmap?,
    previous: Bitmap? = null,
    blurPercent: Int = HomeLyricsPrefs.DEFAULT_ALBUM_BACKGROUND_BLUR,
): Bitmap? {
    if (cover == null || cover.isRecycled) return null
    val clampedBlur = blurPercent.coerceIn(0, 100)
    var thumbnail: Bitmap? = null
    var software: Bitmap? = null
    return try {
        val targetMaxDim = homeAlbumTargetMaxDim(clampedBlur)
        val ratio = min(1f, targetMaxDim / max(cover.width, cover.height))
        val width = (cover.width * ratio).roundToInt().coerceAtLeast(1)
        val height = (cover.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(cover, width, height, true)
        thumbnail = scaled
        val readable = if (scaled.config == Bitmap.Config.HARDWARE) {
            scaled.copy(Bitmap.Config.ARGB_8888, false)?.also { software = it } ?: return null
        } else scaled
        val pixels = IntArray(width * height)
        readable.getPixels(pixels, 0, width, 0, 0, width, height)
        if (clampedBlur > 0) {
            val scratch = IntArray(pixels.size)
            val radius = ((min(width, height) / 14f) * (clampedBlur / 100f)).roundToInt().coerceIn(1, 24)
            // Three box passes approximate a Gaussian without filtering a full-screen bitmap every frame.
            repeat(3) {
                blurAlbumAxis(pixels, scratch, width, height, radius, horizontal = true)
                blurAlbumAxis(scratch, pixels, width, height, radius, horizontal = false)
            }
        }
        val result = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        // MediaSession can resend identical artwork in a different Bitmap on playback updates.
        // Keep the existing image identity so these updates cannot restart a full-page fade.
        if (previous != null && !previous.isRecycled && result.sameAs(previous)) {
            result.recycle()
            previous
        } else result
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: IllegalStateException) {
        null
    } finally {
        software?.takeIf { it !== cover }?.recycle()
        thumbnail?.takeIf { it !== cover && it !== software }?.recycle()
    }
}

private fun blurAlbumAxis(source: IntArray, target: IntArray, width: Int, height: Int,
    radius: Int, horizontal: Boolean) {
    val rows = if (horizontal) height else width
    val length = if (horizontal) width else height
    val stride = if (horizontal) 1 else width
    val count = radius * 2 + 1
    for (row in 0 until rows) {
        val base = if (horizontal) row * width else row
        fun pixel(index: Int) = source[base + index.coerceIn(0, length - 1) * stride]
        var alpha = 0
        var red = 0
        var green = 0
        var blue = 0
        for (index in -radius..radius) {
            val color = pixel(index)
            alpha += color ushr 24
            red += color ushr 16 and 255
            green += color ushr 8 and 255
            blue += color and 255
        }
        for (index in 0 until length) {
            target[base + index * stride] = ((alpha / count) shl 24) or ((red / count) shl 16) or
                ((green / count) shl 8) or (blue / count)
            val outgoing = pixel(index - radius)
            val incoming = pixel(index + radius + 1)
            alpha += (incoming ushr 24) - (outgoing ushr 24)
            red += (incoming ushr 16 and 255) - (outgoing ushr 16 and 255)
            green += (incoming ushr 8 and 255) - (outgoing ushr 8 and 255)
            blue += (incoming and 255) - (outgoing and 255)
        }
    }
}

private data class PreparedAlbumBackground(val bitmap: Bitmap?, val luminance: Float,
    val palette: List<Color> = emptyList())

@Composable
internal fun HomeAlbumBackground(
    state: HomePresentationState,
    modifier: Modifier = Modifier,
    continuousMotion: Boolean = true,
    blurPercent: Int = HomeLyricsPrefs.DEFAULT_ALBUM_BACKGROUND_BLUR,
    flowing: Boolean = false,
    musicPulse: State<Float>? = null,
) {
    val cover = state.snapshot.cover
    val hasCover = cover != null && !cover.isRecycled
    val prepared by produceState(PreparedAlbumBackground(null, 0.5f), cover, blurPercent) {
        val previous = value.bitmap
        value = withContext(Dispatchers.Default) {
            val bitmap = prepareHomeAlbumBackground(cover, previous, blurPercent)
            PreparedAlbumBackground(bitmap, estimateAlbumLuminance(bitmap),
                cover?.takeUnless { it.isRecycled }?.let(::albumFlowPalette) ?: emptyList())
        }
    }
    val motion = remember { Animatable(0f) }
    val animate = continuousMotion && hasCover && state.presentationActive && state.playing &&
        LocalAgoraMotionPolicy.current.allowContinuousMotion
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        val cycle = (2 * PI).toFloat()
        while (true) {
            motion.animateTo(cycle, tween(
                durationMillis = (60_000 * (1f - motion.value / cycle)).toInt().coerceAtLeast(1),
                easing = LinearEasing,
            ))
            motion.snapTo(0f)
        }
    }
    val allowFade = hasCover && state.presentationActive && LocalAgoraMotionPolicy.current.allowSpatialTransitions
    val targetScrim = remember(prepared.luminance, blurPercent, flowing) {
        val scrim = homeAlbumScrim(prepared.luminance, blurPercent)
        if (flowing) HomeAlbumScrim(scrim.top * .72f, scrim.middle * .72f, scrim.bottom * .82f) else scrim
    }
    val scrimDuration = if (allowFade) 600 else 0
    val topAlpha by animateFloatAsState(targetScrim.top, tween(scrimDuration, easing = FastOutSlowInEasing), label = "scrimTop")
    val middleAlpha by animateFloatAsState(targetScrim.middle, tween(scrimDuration, easing = FastOutSlowInEasing), label = "scrimMid")
    val bottomAlpha by animateFloatAsState(targetScrim.bottom, tween(scrimDuration, easing = FastOutSlowInEasing), label = "scrimBottom")
    Box(modifier.clipToBounds().background(if (hasCover) Color(0xFF101014) else MaterialTheme.colorScheme.background)) {
        HomeAlbumArtwork(
            bitmap = if (hasCover) prepared.bitmap else null,
            allowFade = allowFade,
            phase = { motion.value },
            modifier = Modifier.fillMaxSize(),
            blurPercent = blurPercent,
            flowing = flowing,
            sourcePalette = prepared.palette,
            musicPulse = musicPulse,
        )
        if (hasCover) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = topAlpha),
            .5f to Color.Black.copy(alpha = middleAlpha),
            1f to Color.Black.copy(alpha = bottomAlpha),
        )))
    }
}

/** Keep an opaque outgoing image underneath the incoming one throughout a cover change. */
internal fun blendHomeAlbumArtwork(
    previous: Bitmap,
    current: Bitmap,
    fraction: Float,
    blurPercent: Int = HomeLyricsPrefs.DEFAULT_ALBUM_BACKGROUND_BLUR,
): Bitmap {
    val targetMaxDim = homeAlbumTargetMaxDim(blurPercent.coerceIn(0, 100))
    val ratio = min(1f, targetMaxDim / max(current.width, current.height))
    val width = (current.width * ratio).roundToInt().coerceAtLeast(1)
    val height = (current.height * ratio).roundToInt().coerceAtLeast(1)
    val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(result)
    val destination = Rect(0, 0, width, height)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    fun draw(bitmap: Bitmap) {
        val cropWidth = min(bitmap.width, (bitmap.height * width.toFloat() / height).roundToInt()).coerceAtLeast(1)
        val cropHeight = min(bitmap.height, (bitmap.width * height.toFloat() / width).roundToInt()).coerceAtLeast(1)
        val x = (bitmap.width - cropWidth) / 2
        val y = (bitmap.height - cropHeight) / 2
        canvas.drawBitmap(bitmap, Rect(x, y, x + cropWidth, y + cropHeight), destination, paint)
    }
    draw(previous)
    paint.alpha = (fraction.coerceIn(0f, 1f) * 255f).roundToInt()
    draw(current)
    return result
}

private data class AlbumArtworkLayers(
    val current: Bitmap?,
    val previous: Bitmap? = null,
    val reveal: Animatable<Float, AnimationVector1D> = Animatable(1f),
    val palette: List<Color> = emptyList(),
    val previousPalette: List<Color> = emptyList(),
)

@Composable
internal fun HomeAlbumArtwork(
    bitmap: Bitmap?,
    allowFade: Boolean,
    phase: () -> Float,
    modifier: Modifier = Modifier,
    blurPercent: Int = HomeLyricsPrefs.DEFAULT_ALBUM_BACKGROUND_BLUR,
    flowing: Boolean = false,
    sourcePalette: List<Color> = emptyList(),
    musicPulse: State<Float>? = null,
) {
    var layers by remember { mutableStateOf(AlbumArtworkLayers(bitmap, palette = sourcePalette)) }
    val flowAmount = animateFloatAsState(if (flowing) 1f else 0f,
        tween(if (allowFade) 700 else 0, easing = FastOutSlowInEasing), label = "albumFlow")
    LaunchedEffect(bitmap, allowFade, sourcePalette) {
        val displayed = layers
        val next = if (bitmap !== displayed.current || sourcePalette != displayed.palette) {
            val outgoing = displayed.current
            val underlay = displayed.previous
            val fraction = displayed.reveal.value
            val visiblePalette = if (fraction < 1f && displayed.previousPalette.size == 4 && displayed.palette.size == 4)
                List(4) { lerp(displayed.previousPalette[it], displayed.palette[it], fraction) } else displayed.palette
            // Continue from the visible blend when another cover arrives during a fade.
            val visible = if (allowFade && outgoing != null && underlay != null &&
                !outgoing.isRecycled && !underlay.isRecycled && fraction < 1f)
                withContext(Dispatchers.Default) { blendHomeAlbumArtwork(underlay, outgoing, fraction, blurPercent) } else outgoing
            // Commit both images and their opacity together. Resetting a shared
            // Animatable can hide the outgoing layer before recomposition draws
            // the replacement underlay, exposing a dark frame.
            AlbumArtworkLayers(bitmap, visible,
                Animatable(if (allowFade && visible != null && bitmap != null) 0f else 1f),
                sourcePalette, visiblePalette)
                .also { layers = it }
        } else displayed
        if (allowFade && next.reveal.value < 1f)
            next.reveal.animateTo(1f, tween(1200, easing = FastOutSlowInEasing))
        else next.reveal.snapTo(1f)
        layers = next.copy(previous = null, previousPalette = emptyList())
    }
    val displayed = layers
    Box(modifier) {
        displayed.previous?.takeUnless { it.isRecycled }?.let {
            AlbumArtworkImage(it, phase, flowAmount, blurPercent, displayed.previousPalette, musicPulse) { 1f }
        }
        displayed.current?.takeUnless { it.isRecycled }?.let {
            AlbumArtworkImage(it, phase, flowAmount, blurPercent, displayed.palette, musicPulse) { displayed.reveal.value }
        }
    }
}

@Composable
private fun AlbumArtworkImage(bitmap: Bitmap, phase: () -> Float, flowAmount: State<Float>,
    blurPercent: Int, palette: List<Color>, musicPulse: State<Float>?, opacity: () -> Float) {
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = opacity() }) {
        Image(remember(bitmap) { bitmap.asImageBitmap() }, contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val position = phase()
                val flow = flowAmount.value
                val beat = (musicPulse?.value ?: 0f).coerceIn(0f, 1f)
                scaleX = 1.1f + .025f * sin(position) + flow * (.42f + .06f * sin(position * 2f) + .04f * beat)
                scaleY = scaleX
                translationX = size.width * (.015f * cos(position) + flow * (.055f * sin(position * 2f) + .006f * beat * cos(position * 5f)))
                translationY = size.height * (.015f * sin(position) + flow * (.055f * cos(position * 3f) + .004f * beat * sin(position * 4f)))
                rotationZ = flow * 7f * sin(position)
            })
        HomeFlowingBackground(bitmap, phase, blurPercent,
            Modifier.fillMaxSize().graphicsLayer {
                alpha = flowAmount.value * (.65f + .10f * (musicPulse?.value ?: 0f))
            }, palette, musicPulse)
    }
}
