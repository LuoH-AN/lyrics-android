package com.luoh.music.lrc.ui.home.pop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.drawText
import kotlin.math.PI
import kotlin.math.sin

internal fun popSmoothstep(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal fun popQuinticOut(value: Float): Float {
    val inv = 1f - value.coerceIn(0f, 1f)
    return 1f - inv * inv * inv * inv * inv
}

/** Subtle vertical drift for retiring sentences so transitions feel fluid without heavy blur passes. */
internal fun popSentenceRetireDriftPx(stageStyle: String, fraction: Float, density: Float, entering: Boolean): Float {
    if (entering) return 0f
    val eased = popSmoothstep(fraction)
    return when (stageStyle) {
        PopStageStyle.CINEMA -> -12f * density * eased
        PopStageStyle.AMBIENT -> -8f * density * eased
        PopStageStyle.EDITORIAL -> -14f * density * eased
        else -> 0f
    }
}

/** Smooth continuous vocal sweep progress (0..1) across a token's sung duration. */
internal fun popVocalSweep(token: PopLyricToken, now: Long, entranceMs: Long, animated: Boolean): Float {
    if (!animated || entranceMs == 0L) return 1f
    if (now <= token.startMs) return 0f
    if (now >= token.endMs) return 1f
    val duration = (token.endMs - token.startMs).coerceAtLeast(1L)
    val raw = ((now - token.startMs).toFloat() / duration).coerceIn(0f, 1f)
    return (raw * 0.85f + popSmoothstep(raw) * 0.15f).coerceIn(0f, 1f)
}

internal fun popSustainLuminance(token: PopLyricToken, now: Long, animated: Boolean): Float {
    if (!animated || now <= token.startMs || now >= token.endMs) return 0f
    val duration = (token.endMs - token.startMs).coerceAtLeast(1L)
    if (duration < 420L) return 0f
    val p = ((now - token.startMs).toFloat() / duration).coerceIn(0f, 1f)
    val envelope = sin(p * PI).toFloat().coerceIn(0f, 1f)
    val weight = ((duration - 420f) / 850f).coerceIn(0.28f, 1f)
    return envelope * weight
}

/**
 * Draw one styled glyph using a single lightweight GPU pass with constant-radius optional shadow
 * so HWUI caches glyph masks cleanly at 60/120 Hz without frame drops or stepped clipping artifacts.
 */
internal fun DrawScope.drawStyledPopGlyph(
    stageStyle: String,
    glyph: PopGlyph,
    token: PopLyricToken,
    now: Long,
    elapsed: Long,
    entranceMs: Long,
    passed: Float,
    wordAlpha: Float,
    phraseAlpha: Float,
    centerX: Float,
    centerY: Float,
    scale: Float,
    rotation: Float,
    pivotOffsetX: Float,
    pivotOffsetY: Float,
    foreground: Color,
    activeColor: Color,
    bloomTint: Color,
    darkBackground: Boolean,
    density: Float,
    animated: Boolean,
    mistOnly: Boolean = false,
    hadPreLitMist: Boolean = false,
    travelPercent: Int = 24,
    allowMotion: Boolean = animated,
) {
    val safePhraseAlpha = phraseAlpha.coerceIn(0f, 1f)
    if (safePhraseAlpha <= 0.003f) return

    if (mistOnly) {
        if (!PopStageStyle.showsPreLitMist(stageStyle)) return
        val mistAlpha = (when (stageStyle) {
            PopStageStyle.AMBIENT -> if (darkBackground) 0.26f else 0.20f
            else -> if (darkBackground) 0.28f else 0.22f
        } * safePhraseAlpha).coerceIn(0f, 1f)
        if (mistAlpha <= 0.004f) return
        withTransform({
            translate(centerX, centerY)
            scale(scale, scale, pivot = Offset.Zero)
            if (rotation != 0f) rotate(rotation, pivot = Offset.Zero)
            translate(-pivotOffsetX, -pivotOffsetY)
        }) {
            drawText(glyph.layout, color = foreground, alpha = mistAlpha, shadow = Shadow.None)
        }
        return
    }

    val safeWordAlpha = wordAlpha.coerceIn(0f, 1f)
    if (safeWordAlpha <= 0.003f && !hadPreLitMist) return
    val litColor = if (darkBackground) Color.White else activeColor

    if (!animated || entranceMs == 0L) {
        if (allowMotion && !animated && entranceMs > 0L) {
            // Line-by-line LRC or translation-only mode: give the whole sentence a restrained,
            // playback-clocked stage entrance without fabricating word timestamps.
            val lineElapsed = (now - token.startMs).coerceAtLeast(0L)
            val lineWindow = when (stageStyle) {
                PopStageStyle.KINETIC -> 280f
                PopStageStyle.AMBIENT -> 480f
                else -> 380f
            }
            val enterT = popSmoothstep((lineElapsed / lineWindow).coerceIn(0f, 1f))
            val liftDp = when (stageStyle) {
                PopStageStyle.KINETIC -> 8f
                PopStageStyle.EDITORIAL -> 7f
                PopStageStyle.AMBIENT -> 4.5f
                else -> 5.5f
            }
            val liftPx = (1f - enterT) * liftDp * density
            val lineScale = scale * (if (stageStyle == PopStageStyle.KINETIC) 0.97f + 0.03f * enterT else 0.988f + 0.012f * enterT)
            val lineAlpha = (safeWordAlpha * safePhraseAlpha * (0.80f + 0.20f * enterT)).coerceIn(0f, 1f)
            val lineColor = if (darkBackground) {
                Color.White
            } else {
                lerp(foreground, litColor, if (stageStyle == PopStageStyle.EDITORIAL) 0.12f * enterT else 0.22f * enterT)
            }
            val fixedGlowBlurPx = (if (stageStyle == PopStageStyle.AMBIENT) 10f else 8f) * density
            val glowAlpha = if (darkBackground && stageStyle != PopStageStyle.EDITORIAL) {
                ((if (stageStyle == PopStageStyle.AMBIENT) 0.22f else 0.24f) * enterT * safePhraseAlpha).coerceIn(0f, 1f)
            } else 0f
            val lineShadow = if (glowAlpha > 0.01f) {
                Shadow(bloomTint.copy(alpha = glowAlpha), Offset.Zero, fixedGlowBlurPx)
            } else Shadow.None

            withTransform({
                translate(centerX, centerY + liftPx)
                scale(lineScale, lineScale, pivot = Offset.Zero)
                if (rotation != 0f) rotate(rotation, pivot = Offset.Zero)
                translate(-pivotOffsetX, -pivotOffsetY)
            }) {
                drawText(glyph.layout, color = lineColor, alpha = lineAlpha, shadow = lineShadow)
            }
            return
        }
        withTransform({
            translate(centerX, centerY)
            scale(scale, scale, pivot = Offset.Zero)
            if (rotation != 0f) rotate(rotation, pivot = Offset.Zero)
            translate(-pivotOffsetX, -pivotOffsetY)
        }) {
            drawText(
                glyph.layout,
                color = foreground,
                alpha = (safeWordAlpha * safePhraseAlpha).coerceIn(0f, 1f),
                shadow = Shadow.None,
            )
        }
        return
    }

    when (stageStyle) {
        PopStageStyle.CINEMA, PopStageStyle.AMBIENT -> {
            val isAmbient = stageStyle == PopStageStyle.AMBIENT
            val sweep = popVocalSweep(token, now, entranceMs, animated)
            val sustain = popSustainLuminance(token, now, animated)
            val enterT = popSmoothstep((elapsed.toFloat() / entranceMs.coerceAtLeast(1L)).coerceIn(0f, 1f))
            val passedT = popSmoothstep(passed)
            val activeEnvelope = enterT * (1f - passedT)
            val travelBoostDp = if (hadPreLitMist) (travelPercent / 100f).coerceIn(0f, 2f) * 4.5f else 0f
            val buoyantLiftPx = -((if (isAmbient) 2.5f else 3.5f) + travelBoostDp) * density * activeEnvelope -
                (if (isAmbient) 0.8f else 1.2f) * density * sustain * (1f - passedT)
            // Keep blur radius strictly constant per style & density so HWUI never thrashes glyph mask cache.
            val fixedGlowBlurPx = (if (isAmbient) 10f else 8f) * density

            withTransform({
                translate(centerX, centerY + buoyantLiftPx)
                scale(scale, scale, pivot = Offset.Zero)
                if (rotation != 0f) rotate(rotation, pivot = Offset.Zero)
                translate(-pivotOffsetX, -pivotOffsetY)
            }) {
                if (passed >= 0.99f) {
                    drawText(
                        glyph.layout,
                        color = foreground,
                        alpha = (safeWordAlpha * safePhraseAlpha).coerceIn(0f, 1f),
                        shadow = Shadow.None,
                    )
                    return@withTransform
                }

                val mistFloor = if (isAmbient) {
                    if (darkBackground) 0.26f else 0.20f
                } else {
                    if (darkBackground) 0.28f else 0.22f
                }
                val fadeMs = minOf(120L, entranceMs / 3).coerceAtLeast(1L)
                val fadeT = popSmoothstep((elapsed.toFloat() / fadeMs).coerceIn(0f, 1f))
                val activeBaseTarget = if (darkBackground) 0.44f else 0.56f
                val baseBodyAlpha = if (hadPreLitMist) {
                    (mistFloor + (activeBaseTarget - mistFloor) * fadeT).coerceIn(0f, 1f)
                } else {
                    (safeWordAlpha * activeBaseTarget).coerceIn(0f, 1f)
                }
                val baseColor = lerp(foreground, litColor, 0.16f * (1f - passedT))

                if (passed > 0.01f || sweep >= 0.995f) {
                    val glowAlpha = if (darkBackground) {
                        ((if (isAmbient) 0.26f else 0.30f) * (1f - passedT) * (0.85f + 0.15f * sustain) * safePhraseAlpha)
                            .coerceIn(0f, 1f)
                    } else 0f
                    val glowShadow = if (glowAlpha > 0.01f) {
                        Shadow(bloomTint.copy(alpha = glowAlpha), Offset.Zero, fixedGlowBlurPx)
                    } else Shadow.None
                    drawText(
                        glyph.layout,
                        color = lerp(litColor, foreground, passedT),
                        alpha = (safeWordAlpha * safePhraseAlpha).coerceIn(0f, 1f),
                        shadow = glowShadow,
                    )
                } else if (sweep <= 0.004f) {
                    drawText(
                        glyph.layout,
                        color = baseColor,
                        alpha = (baseBodyAlpha * safePhraseAlpha).coerceIn(0f, 1f),
                        shadow = Shadow.None,
                    )
                } else {
                    // Single-pass hardware linear-gradient sweep: silky per-pixel feather with zero clip banding.
                    val inkLeft = glyph.ink.left
                    val inkRight = glyph.ink.right
                    val inkWidth = (inkRight - inkLeft).coerceAtLeast(1f)
                    val minFeather = ((if (isAmbient) 18f else 12f) * density).coerceAtLeast(1f)
                    val maxFeather = ((if (isAmbient) 52f else 36f) * density).coerceAtLeast(minFeather)
                    val feather = (inkWidth * if (isAmbient) 0.55f else 0.34f).coerceIn(minFeather, maxFeather)
                    val halfFeather = feather * 0.5f
                    val sweepCenter = (inkLeft - halfFeather) + (inkWidth + feather) * sweep
                    val litAlpha = maxOf(safeWordAlpha, baseBodyAlpha).coerceIn(0f, 1f)
                    val sweepBrush = Brush.horizontalGradient(
                        colors = listOf(
                            litColor.copy(alpha = litAlpha),
                            baseColor.copy(alpha = baseBodyAlpha),
                        ),
                        startX = sweepCenter - halfFeather,
                        endX = sweepCenter + halfFeather,
                    )
                    val glowAlpha = if (darkBackground) {
                        ((if (isAmbient) 0.24f else 0.28f) * popSmoothstep(sweep) * (0.85f + 0.15f * sustain) * safePhraseAlpha)
                            .coerceIn(0f, 1f)
                    } else 0f
                    val glowShadow = if (glowAlpha > 0.01f) {
                        Shadow(bloomTint.copy(alpha = glowAlpha), Offset.Zero, fixedGlowBlurPx)
                    } else Shadow.None
                    drawText(
                        glyph.layout,
                        brush = sweepBrush,
                        alpha = safePhraseAlpha,
                        shadow = glowShadow,
                    )
                }
            }
        }

        PopStageStyle.EDITORIAL -> {
            val enterT = popQuinticOut((elapsed.toFloat() / entranceMs.coerceAtLeast(1L)).coerceIn(0f, 1f))
            val passedT = popSmoothstep(passed)
            val riseScale = (travelPercent / 24f).coerceIn(0f, 3f)
            val riseOffsetPx = (1f - enterT) * 10f * riseScale * density
            val color = lerp(litColor, foreground, passedT)
            val drawAlpha = (safeWordAlpha * enterT * safePhraseAlpha).coerceIn(0f, 1f)

            withTransform({
                translate(centerX, centerY + riseOffsetPx)
                scale(scale, scale, pivot = Offset.Zero)
                if (rotation != 0f) rotate(rotation, pivot = Offset.Zero)
                translate(-pivotOffsetX, -pivotOffsetY)
            }) {
                drawText(glyph.layout, color = color, alpha = drawAlpha, shadow = Shadow.None)
            }
        }

        else -> {
            val passedT = popSmoothstep(passed)
            val isActive = now >= token.startMs && passed < 0.99f
            val color = lerp(litColor, foreground, passedT)
            val drawAlpha = (safeWordAlpha * safePhraseAlpha).coerceIn(0f, 1f)
            val fixedGlowBlurPx = 6f * density
            val glowAlpha = if (darkBackground && isActive) {
                (0.28f * (1f - passedT) * safePhraseAlpha).coerceIn(0f, 1f)
            } else 0f
            val glowShadow = if (glowAlpha > 0.01f) {
                Shadow(bloomTint.copy(alpha = glowAlpha), Offset.Zero, fixedGlowBlurPx)
            } else Shadow.None

            withTransform({
                translate(centerX, centerY)
                scale(scale, scale, pivot = Offset.Zero)
                if (rotation != 0f) rotate(rotation, pivot = Offset.Zero)
                translate(-pivotOffsetX, -pivotOffsetY)
            }) {
                drawText(glyph.layout, color = color, alpha = drawAlpha, shadow = glowShadow)
            }
        }
    }
}
