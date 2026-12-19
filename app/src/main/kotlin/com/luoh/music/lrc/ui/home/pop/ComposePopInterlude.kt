package com.luoh.music.lrc.ui.home.pop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luoh.music.lrc.R
import com.luoh.music.lrc.lyrics.LyricInterlude
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal enum class PopInterludeKind {
    INTRO,
    INTERLUDE,
    OUTRO,
}

internal data class PopInterludeVisualState(
    val progress: Float,
    val envelope: Float,
    val exitGather: Float,
    val visible: Boolean,
)

/** Pure playback-clock envelope so pausing freezes cleanly and seeking reproduces the exact frame. */
internal fun popInterludeVisualState(
    nowMs: Long,
    interlude: LyricInterlude?,
    firstLineStartMs: Long?,
    kind: PopInterludeKind,
    allowMotion: Boolean,
): PopInterludeVisualState {
    if (interlude != null) {
        val progress = interlude.progress(nowMs)
        if (!allowMotion) {
            return PopInterludeVisualState(progress = progress, envelope = 1f, exitGather = 0f, visible = true)
        }
        val elapsed = (nowMs - interlude.startMs).coerceAtLeast(0L)
        val remaining = (interlude.endMs - nowMs).coerceAtLeast(0L)
        val enterAlpha = popSmoothstep((elapsed / 420f).coerceIn(0f, 1f))
        val exitWindow = if (kind == PopInterludeKind.OUTRO) 900f else 520f
        val exitAlpha = popSmoothstep((remaining / exitWindow).coerceIn(0f, 1f))
        val outroFade = if (kind == PopInterludeKind.OUTRO) 1f - 0.48f * popSmoothstep(progress) else 1f
        val envelope = (minOf(enterAlpha, exitAlpha) * outroFade).coerceIn(0f, 1f)
        val exitGather = if (kind != PopInterludeKind.OUTRO) 1f - exitAlpha else 0f
        return PopInterludeVisualState(
            progress = progress,
            envelope = envelope,
            exitGather = exitGather,
            visible = envelope > 0.004f,
        )
    }

    // Short intro (<= 4s) before the first lyric starts: avoid flashing a stark label.
    if (kind == PopInterludeKind.INTRO && firstLineStartMs != null && firstLineStartMs > 1400L) {
        val remaining = (firstLineStartMs - nowMs).coerceAtLeast(0L)
        if (remaining <= 280L) {
            return PopInterludeVisualState(1f, 0f, 1f, false)
        }
        val progress = (nowMs.toFloat() / firstLineStartMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
        if (!allowMotion) {
            return PopInterludeVisualState(progress, 0.85f, 0f, true)
        }
        val enterAlpha = popSmoothstep((nowMs / 360f).coerceIn(0f, 1f))
        val exitAlpha = popSmoothstep(((remaining - 280f) / 480f).coerceIn(0f, 1f))
        val envelope = (minOf(enterAlpha, exitAlpha) * 0.88f).coerceIn(0f, 1f)
        return PopInterludeVisualState(
            progress = progress,
            envelope = envelope,
            exitGather = 1f - exitAlpha,
            visible = envelope > 0.004f,
        )
    }

    return PopInterludeVisualState(0f, 0f, 0f, false)
}

@Composable
internal fun PopInterludeStage(
    stageStyle: String,
    interlude: LyricInterlude?,
    kind: PopInterludeKind,
    firstLineStartMs: Long?,
    position: State<Long>,
    allowMotion: Boolean,
    foreground: Color,
    activeColor: Color,
    bloomTint: Color,
    darkBackground: Boolean,
    onLyricTap: (() -> Unit)?,
    interactive: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val label = when (kind) {
        PopInterludeKind.INTRO -> context.getString(R.string.intro)
        PopInterludeKind.OUTRO -> context.getString(R.string.outro)
        PopInterludeKind.INTERLUDE -> context.getString(R.string.instrumental)
    }
    val tapModifier = if (interactive && onLyricTap != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onLyricTap,
        )
    } else Modifier

    Box(modifier.fillMaxSize().then(tapModifier), contentAlignment = Alignment.Center) {
        if (interlude == null && (kind != PopInterludeKind.INTRO || firstLineStartMs == null || firstLineStartMs <= 1400L)) {
            return@Box
        }

        val tagModifier = if (interlude != null) Modifier.testTag("home_pop_interlude") else Modifier
        val semanticsModifier = Modifier.semantics {
            contentDescription = label
            if (interlude != null) {
                progressBarRangeInfo = ProgressBarRangeInfo(interlude.progress(position.value), 0f..1f)
            }
        }

        if (stageStyle == PopStageStyle.EDITORIAL) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = tagModifier
                    .then(semanticsModifier)
                    .graphicsLayer {
                        val state = popInterludeVisualState(position.value, interlude, firstLineStartMs, kind, allowMotion)
                        alpha = state.envelope
                        translationY = -5.dp.toPx() * state.exitGather
                    },
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 2.4.sp,
                    ),
                    color = foreground.copy(alpha = if (darkBackground) 0.56f else 0.52f),
                )
                Canvas(Modifier.width(116.dp).height(10.dp)) {
                    val now = position.value
                    val state = popInterludeVisualState(now, interlude, firstLineStartMs, kind, allowMotion)
                    drawEditorialInterlude(
                        progress = state.progress,
                        isOutro = kind == PopInterludeKind.OUTRO,
                        foreground = foreground,
                        activeColor = activeColor,
                        darkBackground = darkBackground,
                    )
                }
            }
        } else {
            val canvasWidth = when (stageStyle) {
                PopStageStyle.KINETIC -> 88.dp
                PopStageStyle.AMBIENT -> 104.dp
                else -> 88.dp
            }
            val canvasHeight = when (stageStyle) {
                PopStageStyle.KINETIC -> 40.dp
                PopStageStyle.AMBIENT -> 48.dp
                else -> 40.dp
            }
            Canvas(
                modifier = Modifier
                    .width(canvasWidth)
                    .height(canvasHeight)
                    .then(tagModifier)
                    .then(semanticsModifier)
                    .graphicsLayer {
                        val state = popInterludeVisualState(position.value, interlude, firstLineStartMs, kind, allowMotion)
                        val gatherScale = 1f - 0.12f * state.exitGather
                        scaleX = gatherScale
                        scaleY = gatherScale
                        translationY = -6.dp.toPx() * state.exitGather
                    },
            ) {
                val now = position.value
                val state = popInterludeVisualState(now, interlude, firstLineStartMs, kind, allowMotion)
                if (state.envelope <= 0.004f) return@Canvas
                when (stageStyle) {
                    PopStageStyle.KINETIC -> drawKineticInterlude(
                        nowMs = now,
                        progress = state.progress,
                        envelope = state.envelope,
                        isOutro = kind == PopInterludeKind.OUTRO,
                        allowMotion = allowMotion,
                        foreground = foreground,
                        activeColor = activeColor,
                        bloomTint = bloomTint,
                        darkBackground = darkBackground,
                    )
                    PopStageStyle.AMBIENT -> drawAmbientInterlude(
                        nowMs = now,
                        progress = state.progress,
                        envelope = state.envelope,
                        isOutro = kind == PopInterludeKind.OUTRO,
                        allowMotion = allowMotion,
                        foreground = foreground,
                        activeColor = activeColor,
                        bloomTint = bloomTint,
                        darkBackground = darkBackground,
                    )
                    else -> drawCinemaInterlude(
                        nowMs = now,
                        progress = state.progress,
                        envelope = state.envelope,
                        isOutro = kind == PopInterludeKind.OUTRO,
                        allowMotion = allowMotion,
                        foreground = foreground,
                        activeColor = activeColor,
                        bloomTint = bloomTint,
                        darkBackground = darkBackground,
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawCinemaInterlude(
    nowMs: Long,
    progress: Float,
    envelope: Float,
    isOutro: Boolean,
    allowMotion: Boolean,
    foreground: Color,
    activeColor: Color,
    bloomTint: Color,
    darkBackground: Boolean,
) {
    val count = 3
    val spacing = 20.dp.toPx()
    val baseRadius = 4.6.dp.toPx()
    val cy = size.height / 2f
    val startX = size.width / 2f - spacing
    val litColor = if (darkBackground) Color.White else activeColor
    val shimmer = if (allowMotion) ((nowMs % 2400L) / 2400f) else 0.5f

    for (i in 0 until count) {
        val cx = startX + i * spacing
        val activation = if (isOutro) {
            val restWave = if (allowMotion) 0.5f + 0.5f * sin(nowMs / 680.0 - i * 0.9).toFloat() else 0.5f
            (0.25f + 0.35f * restWave) * (1f - 0.45f * progress)
        } else {
            popSmoothstep(((progress * count) - i).coerceIn(0f, 1f))
        }
        val activeFocus = if (!isOutro && allowMotion) {
            val seg = progress * count - i
            if (seg in 0f..1f) sin(seg * PI).toFloat() else 0f
        } else 0f
        val shimmerBoost = if (allowMotion && activation > 0.2f) {
            val dist = kotlin.math.abs(shimmer * 1.4f - 0.2f - i / 2f)
            ((1f - dist * 2.2f).coerceIn(0f, 1f)) * 0.16f * activation
        } else 0f
        val breath = if (allowMotion) sin(nowMs / 540.0 - i * 0.85).toFloat() * 0.06f else 0f
        val radius = baseRadius * (0.84f + 0.22f * activation + 0.14f * activeFocus + breath)
        val dotAlpha = ((if (darkBackground) 0.22f else 0.20f) + 0.72f * activation + shimmerBoost)
            .coerceIn(0f, 1f) * envelope

        if (darkBackground && (activation > 0.15f || activeFocus > 0.1f)) {
            val haloRadius = radius * 2.9f
            val haloAlpha = (0.28f * activation + 0.14f * activeFocus) * envelope
            if (haloAlpha > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(bloomTint.copy(alpha = haloAlpha), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = haloRadius,
                    ),
                    radius = haloRadius,
                    center = Offset(cx, cy),
                )
            }
        }
        val dotColor = lerp(foreground, litColor, activation)
        drawCircle(
            color = dotColor.copy(alpha = dotAlpha),
            radius = radius,
            center = Offset(cx, cy),
        )
    }
}

private fun DrawScope.drawKineticInterlude(
    nowMs: Long,
    progress: Float,
    envelope: Float,
    isOutro: Boolean,
    allowMotion: Boolean,
    foreground: Color,
    activeColor: Color,
    bloomTint: Color,
    darkBackground: Boolean,
) {
    val count = 4
    val spacing = 15.dp.toPx()
    val barWidth = 6.dp.toPx()
    val minHeight = 6.dp.toPx()
    val maxHeight = 17.dp.toPx()
    val cy = size.height / 2f
    val startX = size.width / 2f - spacing * (count - 1) / 2f
    val litColor = if (darkBackground) Color.White else activeColor

    for (i in 0 until count) {
        val cx = startX + i * spacing
        val activation = if (isOutro) {
            (1f - progress * 0.7f).coerceIn(0.15f, 0.8f)
        } else {
            popSmoothstep(((progress * count) - i).coerceIn(0f, 1f))
        }
        val wave = if (allowMotion) {
            val phase = nowMs / 250.0 - i * 0.85
            ((sin(phase) + 1.0) * 0.5).toFloat()
        } else 0.35f
        val energy = if (isOutro) 0.25f * (1f - progress) else (0.28f + 0.72f * activation)
        val height = minHeight + (maxHeight - minHeight) * (0.22f + 0.78f * wave) * energy
        val barAlpha = ((if (darkBackground) 0.24f else 0.20f) + 0.76f * activation).coerceIn(0f, 1f) * envelope

        if (darkBackground && activation > 0.25f) {
            val haloRadius = height * 1.15f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(bloomTint.copy(alpha = 0.22f * activation * envelope), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = haloRadius,
                ),
                radius = haloRadius,
                center = Offset(cx, cy),
            )
        }
        val barColor = lerp(foreground, litColor, activation)
        drawRoundRect(
            color = barColor.copy(alpha = barAlpha),
            topLeft = Offset(cx - barWidth / 2f, cy - height / 2f),
            size = Size(barWidth, height),
            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
        )
    }
}

private fun DrawScope.drawAmbientInterlude(
    nowMs: Long,
    progress: Float,
    envelope: Float,
    isOutro: Boolean,
    allowMotion: Boolean,
    foreground: Color,
    activeColor: Color,
    bloomTint: Color,
    darkBackground: Boolean,
) {
    val count = 3
    val spacing = 24.dp.toPx()
    val baseRadius = 5.dp.toPx()
    val cy = size.height / 2f
    val startX = size.width / 2f - spacing
    val litColor = if (darkBackground) Color.White else activeColor

    for (i in 0 until count) {
        val cx = startX + i * spacing
        val activation = if (isOutro) {
            (0.45f * (1f - 0.65f * progress)).coerceIn(0.1f, 0.5f)
        } else {
            popSmoothstep(((progress * 2.5f) - i * 0.75f).coerceIn(0f, 1f))
        }
        val slowBreath = if (allowMotion) 0.5f + 0.5f * cos(nowMs / 920.0 - i * 1.1).toFloat() else 0.5f
        val radius = baseRadius * (0.86f + 0.16f * activation + 0.10f * slowBreath)
        val dotAlpha = ((if (darkBackground) 0.18f else 0.16f) + 0.68f * activation + 0.08f * slowBreath)
            .coerceIn(0f, 0.92f) * envelope

        val haloRadius = radius * 3.4f
        val haloBase = if (darkBackground) 0.30f else 0.14f
        val haloAlpha = (haloBase * (0.35f + 0.65f * activation) * (0.75f + 0.25f * slowBreath)) * envelope
        if (haloAlpha > 0.008f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(bloomTint.copy(alpha = haloAlpha), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = haloRadius,
                ),
                radius = haloRadius,
                center = Offset(cx, cy),
            )
        }
        val dotColor = lerp(foreground, litColor, activation * 0.85f)
        drawCircle(
            color = dotColor.copy(alpha = dotAlpha),
            radius = radius,
            center = Offset(cx, cy),
        )
    }
}

private fun DrawScope.drawEditorialInterlude(
    progress: Float,
    isOutro: Boolean,
    foreground: Color,
    activeColor: Color,
    darkBackground: Boolean,
) {
    val cy = size.height / 2f
    val pad = 3.dp.toPx()
    val trackLeft = pad
    val trackRight = (size.width - pad).coerceAtLeast(trackLeft + 1f)
    val stroke = 2.dp.toPx()
    val trackColor = foreground.copy(alpha = if (darkBackground) 0.18f else 0.15f)
    val fillColor = if (darkBackground) Color.White.copy(alpha = 0.88f) else activeColor

    drawLine(
        color = trackColor,
        start = Offset(trackLeft, cy),
        end = Offset(trackRight, cy),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
    val displayed = if (isOutro) (1f - progress).coerceIn(0f, 1f) else progress.coerceIn(0f, 1f)
    if (displayed > 0.002f) {
        val fillEnd = trackLeft + (trackRight - trackLeft) * displayed
        drawLine(
            color = fillColor,
            start = Offset(trackLeft, cy),
            end = Offset(fillEnd, cy),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = fillColor,
            radius = 2.6.dp.toPx(),
            center = Offset(fillEnd, cy),
        )
    }
}
