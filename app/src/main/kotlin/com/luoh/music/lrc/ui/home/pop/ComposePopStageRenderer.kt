package com.luoh.music.lrc.ui.home.pop

import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.drawText
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

private fun smoothstep(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun quinticOut(value: Float): Float {
    val inv = 1f - value.coerceIn(0f, 1f)
    return 1f - inv * inv * inv * inv * inv
}

/** Optical depth-of-field blur radius (dp) during sentence handoffs. */
internal fun popTransitionBlurDp(stageStyle: String, fraction: Float, entering: Boolean): Float {
    val f = fraction.coerceIn(0f, 1f)
    return when (stageStyle) {
        PopStageStyle.CINEMA -> if (entering) {
            3.5f * (1f - smoothstep((f * 2.2f).coerceAtMost(1f)))
        } else {
            9.5f * smoothstep(f)
        }
        PopStageStyle.AMBIENT -> if (entering) {
            5.0f * (1f - smoothstep((f * 1.85f).coerceAtMost(1f)))
        } else {
            12.0f * smoothstep(f)
        }
        PopStageStyle.KINETIC -> if (entering) 0f else 5.5f * smoothstep(f)
        else -> 0f
    }
}

/** Optional hardware RenderEffect blur on Android 12+, safe no-op on older versions. */
internal fun popOpticalBlurEffect(blurDp: Float, density: Float): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val radiusPx = blurDp * density
    if (radiusPx <= 0.5f) return null
    return BlurEffect(radiusPx, radiusPx, TileMode.Decal)
}

/** Subtle vertical drift for retiring sentences so they float cleanly into depth. */
internal fun popSentenceRetireDriftPx(stageStyle: String, fraction: Float, density: Float, entering: Boolean): Float {
    if (entering) return 0f
    val eased = smoothstep(fraction)
    return when (stageStyle) {
        PopStageStyle.CINEMA -> -16f * density * eased
        PopStageStyle.AMBIENT -> -10f * density * eased
        PopStageStyle.EDITORIAL -> -22f * density * eased
        else -> 0f
    }
}

/**
 * Ambient radial vocal light behind the active lyric focus.
 * Radius and center stay strictly inside the stage core so outer artwork corners are never altered.
 */
internal fun DrawScope.drawPopStageAtmosphere(
    stageStyle: String,
    now: Long,
    focusX: Float,
    focusY: Float,
    activeEnergy: Float,
    onsetFlash: Float,
    phraseAlpha: Float,
    bloomTint: Color,
    darkBackground: Boolean,
) {
    if (stageStyle == PopStageStyle.EDITORIAL || phraseAlpha <= 0.02f) return
    val minDim = min(size.width, size.height)
    if (minDim <= 8f) return
    val radius = (minDim * when (stageStyle) {
        PopStageStyle.AMBIENT -> 0.40f
        PopStageStyle.CINEMA -> 0.36f
        else -> 0.32f
    }).coerceAtLeast(16f)
    // Keep the entire radial falloff well inside the canvas edges so screen corners stay pixel-stable.
    val safeMargin = radius + 4f
    val cx = if (size.width > safeMargin * 2f) focusX.coerceIn(safeMargin, size.width - safeMargin) else size.width / 2f
    val cy = if (size.height > safeMargin * 2f) focusY.coerceIn(safeMargin, size.height - safeMargin) else size.height / 2f
    val effectiveRadius = min(radius, min(cx, size.width - cx).coerceAtMost(min(cy, size.height - cy))).coerceAtLeast(1f)

    val intensity = when (stageStyle) {
        PopStageStyle.CINEMA -> {
            val base = if (darkBackground) 0.12f else 0.045f
            val boost = if (darkBackground) 0.06f else 0.022f
            (base + boost * activeEnergy.coerceIn(0f, 1f)) * phraseAlpha
        }
        PopStageStyle.AMBIENT -> {
            val breath = 0.5f + 0.5f * sin(now / 1450.0).toFloat()
            val base = if (darkBackground) 0.11f else 0.04f
            val swing = if (darkBackground) 0.07f else 0.025f
            (base + swing * breath + 0.03f * activeEnergy.coerceIn(0f, 1f)) * phraseAlpha
        }
        PopStageStyle.KINETIC -> {
            val pulse = onsetFlash.coerceIn(0f, 1f)
            if (pulse <= 0.02f) return
            (if (darkBackground) 0.16f else 0.055f) * pulse * phraseAlpha
        }
        else -> return
    }
    val safeIntensity = intensity.coerceIn(0f, 1f)
    if (safeIntensity <= 0.004f) return
    val brush = Brush.radialGradient(
        0f to bloomTint.copy(alpha = safeIntensity),
        0.52f to bloomTint.copy(alpha = safeIntensity * 0.42f),
        1f to Color.Transparent,
        center = Offset(cx, cy),
        radius = effectiveRadius,
    )
    drawCircle(brush = brush, radius = effectiveRadius, center = Offset(cx, cy))
}

/** Minimalist architectural progress rule under the active phrase for the Editorial style. */
internal fun DrawScope.drawEditorialProgressRule(
    now: Long,
    timeline: PopLyricTimeline,
    phraseCenterX: Float,
    phraseWidth: Float,
    phraseBottom: Float,
    phraseAlpha: Float,
    foreground: Color,
    activeColor: Color,
    darkBackground: Boolean,
    density: Float,
) {
    if (phraseAlpha <= 0.02f) return
    val duration = (timeline.endMs - timeline.startMs).coerceAtLeast(1L)
    val progress = ((now - timeline.startMs).toFloat() / duration).coerceIn(0f, 1f)
    val trackWidth = (phraseWidth * 0.56f).coerceIn(48f * density, (size.width * 0.62f).coerceAtLeast(48f * density))
    val left = (phraseCenterX - trackWidth / 2f).coerceIn(8f * density, (size.width - trackWidth - 8f * density).coerceAtLeast(0f))
    val y = (phraseBottom + 5.5f * density).coerceIn(4f * density, (size.height - 3f * density).coerceAtLeast(4f * density))
    val stroke = 1.6f * density
    val trackAlpha = ((if (darkBackground) 0.18f else 0.10f) * phraseAlpha).coerceIn(0f, 1f)
    val fillAlpha = ((if (darkBackground) 0.64f else 0.30f) * phraseAlpha).coerceIn(0f, 1f)

    drawLine(
        color = foreground.copy(alpha = trackAlpha),
        start = Offset(left, y),
        end = Offset(left + trackWidth, y),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
    if (progress > 0.005f) {
        drawLine(
            color = activeColor.copy(alpha = fillAlpha),
            start = Offset(left, y),
            end = Offset(left + trackWidth * progress, y),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

/** Compute the vocal sweep progress (0..1) and warm sustain swell (0..1) for a token. */
internal fun popVocalSweep(token: PopLyricToken, now: Long, entranceMs: Long, animated: Boolean): Float {
    if (!animated || entranceMs == 0L) return 1f
    if (now <= token.startMs) return 0f
    if (now >= token.endMs) return 1f
    val duration = (token.endMs - token.startMs).coerceAtLeast(1L)
    val raw = ((now - token.startMs).toFloat() / duration).coerceIn(0f, 1f)
    return (raw * 0.82f + smoothstep(raw) * 0.18f).coerceIn(0f, 1f)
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

internal fun popOnsetFlash(token: PopLyricToken, now: Long, passed: Float, animated: Boolean): Float {
    if (!animated || now < token.startMs || passed >= 0.99f) return 0f
    val onsetMs = (now - token.startMs).coerceAtLeast(0L)
    return exp(-onsetMs / 105.0).toFloat() * (1f - passed)
}

/**
 * Draw one styled glyph using the active stage style's visual kernel.
 * Expects the DrawScope coordinate origin to be the glyph's centered canvas position (before local offset).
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
) {
    val safePhraseAlpha = phraseAlpha.coerceIn(0f, 1f)
    if (safePhraseAlpha <= 0.003f) return
    if (mistOnly) {
        if (!PopStageStyle.showsPreLitMist(stageStyle)) return
        val mistAlpha = (when (stageStyle) {
            PopStageStyle.AMBIENT -> if (darkBackground) 0.26f else 0.18f
            else -> if (darkBackground) 0.24f else 0.17f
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
        withTransform({
            translate(centerX, centerY)
            scale(scale, scale, pivot = Offset.Zero)
            if (rotation != 0f) rotate(rotation, pivot = Offset.Zero)
            translate(-pivotOffsetX, -pivotOffsetY)
        }) {
            val baseShadow = if (darkBackground && stageStyle != PopStageStyle.EDITORIAL) {
                Shadow(bloomTint.copy(alpha = (0.24f * safePhraseAlpha).coerceIn(0f, 1f)), Offset.Zero, 8f * density)
            } else Shadow.None
            drawText(glyph.layout, color = foreground, alpha = (safeWordAlpha * safePhraseAlpha).coerceIn(0f, 1f), shadow = baseShadow)
        }
        return
    }

    when (stageStyle) {
        PopStageStyle.CINEMA, PopStageStyle.AMBIENT -> {
            val isAmbient = stageStyle == PopStageStyle.AMBIENT
            val sweep = popVocalSweep(token, now, entranceMs, animated)
            val sustain = popSustainLuminance(token, now, animated)
            val enterT = smoothstep((elapsed.toFloat() / entranceMs.coerceAtLeast(1L)).coerceIn(0f, 1f))
            val activeEnvelope = enterT * (1f - passed)
            val buoyantLiftPx = -(if (isAmbient) 3.2f else 4.8f) * density * activeEnvelope -
                (if (isAmbient) 1.0f else 1.8f) * density * sustain
            val microBreath = if (isAmbient) 1f + 0.032f * sin(sweep * PI).toFloat() * (1f - passed) else 1f + 0.02f * sustain
            val finalScale = scale * microBreath

            withTransform({
                translate(centerX, centerY + buoyantLiftPx)
                scale(finalScale, finalScale, pivot = Offset.Zero)
                if (rotation != 0f) rotate(rotation, pivot = Offset.Zero)
                translate(-pivotOffsetX, -pivotOffsetY)
            }) {
                if (passed >= 0.99f) {
                    drawText(glyph.layout, color = foreground, alpha = (safeWordAlpha * safePhraseAlpha).coerceIn(0f, 1f), shadow = Shadow.None)
                    return@withTransform
                }

                // Active / sweeping state:
                // 1) Base body lifts quickly on vocal onset from mist into readable translucent ink without dipping.
                val mistFloor = if (isAmbient) {
                    if (darkBackground) 0.26f else 0.18f
                } else {
                    if (darkBackground) 0.24f else 0.17f
                }
                val fadeMs = minOf(120L, entranceMs / 3).coerceAtLeast(1L)
                val fadeT = smoothstep((elapsed.toFloat() / fadeMs).coerceIn(0f, 1f))
                val activeBaseTarget = if (darkBackground) 0.56f else 0.62f
                val baseBodyAlpha = if (hadPreLitMist) {
                    (mistFloor + (activeBaseTarget - mistFloor) * fadeT).coerceIn(0f, 1f)
                } else {
                    (safeWordAlpha * activeBaseTarget).coerceIn(0f, 1f)
                }
                val baseColor = lerp(foreground, litColor, 0.22f * (1f - passed))

                if (passed > 0.01f || sweep >= 0.995f) {
                    val glowStrength = (1f - passed) * (0.85f + 0.45f * sustain)
                    val outerAlpha = ((if (darkBackground) 0.30f else 0.18f) * glowStrength * safePhraseAlpha).coerceIn(0f, 1f)
                    val innerAlpha = ((if (darkBackground) 0.48f else 0.28f) * glowStrength * safePhraseAlpha).coerceIn(0f, 1f)
                    if (outerAlpha > 0.01f) {
                        val outerRadius = ((if (isAmbient) 20f else 16f) + 7f * sustain) * density
                        drawText(
                            glyph.layout,
                            color = litColor,
                            alpha = (safeWordAlpha * 0.18f * (1f - passed) * safePhraseAlpha).coerceIn(0f, 1f),
                            shadow = Shadow(bloomTint.copy(alpha = outerAlpha), Offset.Zero, outerRadius),
                        )
                    }
                    val innerShadow = if (innerAlpha > 0.01f) {
                        Shadow(bloomTint.copy(alpha = innerAlpha), Offset.Zero, (5.5f + 2.5f * sustain) * density)
                    } else Shadow.None
                    drawText(
                        glyph.layout,
                        color = lerp(litColor, foreground, passed),
                        alpha = (safeWordAlpha * safePhraseAlpha).coerceIn(0f, 1f),
                        shadow = innerShadow,
                    )
                } else {
                    // Liquid left-to-right vocal sweep with feathered bright wavefront!
                    drawText(glyph.layout, color = baseColor, alpha = (baseBodyAlpha * safePhraseAlpha).coerceIn(0f, 1f), shadow = Shadow.None)
                    if (sweep > 0.004f) {
                        val pad = 2f * density
                        val inkLeft = glyph.ink.left - pad
                        val inkRight = glyph.ink.right + pad
                        val inkWidth = (inkRight - inkLeft).coerceAtLeast(1f)
                        val sweepX = inkLeft + inkWidth * sweep
                        val feather = (inkWidth * if (isAmbient) 0.36f else 0.24f).coerceIn(8f * density, 28f * density)
                        val topBound = -28f * density
                        val bottomBound = glyph.layout.size.height + 28f * density
                        val leftBound = -28f * density
                        val coreRight = (sweepX - feather * 0.42f).coerceAtLeast(leftBound)
                        val midRight = (sweepX + feather * 0.28f).coerceAtLeast(coreRight)
                        val tipRight = (sweepX + feather * 0.92f).coerceAtLeast(midRight)
                        val glowStrength = 0.85f + 0.45f * sustain
                        val outerAlpha = ((if (darkBackground) 0.32f else 0.18f) * glowStrength * safePhraseAlpha).coerceIn(0f, 1f)
                        val innerAlpha = ((if (darkBackground) 0.52f else 0.30f) * glowStrength * safePhraseAlpha).coerceIn(0f, 1f)
                        val litAlpha = (maxOf(safeWordAlpha, baseBodyAlpha) * safePhraseAlpha).coerceIn(0f, 1f)

                        if (outerAlpha > 0.01f && midRight > leftBound) {
                            val outerRadius = ((if (isAmbient) 21f else 17f) + 8f * sustain) * density
                            clipRect(left = leftBound, top = topBound, right = midRight, bottom = bottomBound) {
                                drawText(
                                    glyph.layout,
                                    color = litColor,
                                    alpha = (0.20f * safePhraseAlpha).coerceIn(0f, 1f),
                                    shadow = Shadow(bloomTint.copy(alpha = outerAlpha), Offset.Zero, outerRadius),
                                )
                            }
                        }
                        if (coreRight > leftBound) {
                            clipRect(left = leftBound, top = topBound, right = coreRight, bottom = bottomBound) {
                                drawText(
                                    glyph.layout,
                                    color = litColor,
                                    alpha = litAlpha,
                                    shadow = Shadow(bloomTint.copy(alpha = innerAlpha), Offset.Zero, (5.5f + 2.5f * sustain) * density),
                                )
                            }
                        }
                        if (midRight > coreRight) {
                            clipRect(left = coreRight, top = topBound, right = midRight, bottom = bottomBound) {
                                drawText(
                                    glyph.layout,
                                    color = litColor,
                                    alpha = (litAlpha * 0.78f).coerceIn(0f, 1f),
                                    shadow = Shadow(bloomTint.copy(alpha = (innerAlpha * 0.7f).coerceIn(0f, 1f)), Offset.Zero, 4f * density),
                                )
                            }
                        }
                        if (tipRight > midRight) {
                            clipRect(left = midRight, top = topBound, right = tipRight, bottom = bottomBound) {
                                drawText(
                                    glyph.layout,
                                    color = litColor,
                                    alpha = (litAlpha * 0.38f).coerceIn(0f, 1f),
                                    shadow = Shadow.None,
                                )
                            }
                        }
                    }
                }
            }
        }

        PopStageStyle.EDITORIAL -> {
            val curtain = quinticOut((elapsed.toFloat() / entranceMs.coerceAtLeast(1L)).coerceIn(0f, 1f))
            val color = lerp(litColor, foreground, passed)
            val drawAlpha = (safeWordAlpha * safePhraseAlpha).coerceIn(0f, 1f)
            val subtleShadow = if (darkBackground && passed < 0.99f) {
                Shadow(Color.Black.copy(alpha = (0.22f * safePhraseAlpha).coerceIn(0f, 1f)), Offset(0f, 1.5f * density), 4f * density)
            } else Shadow.None

            withTransform({
                translate(centerX, centerY)
                scale(scale, scale, pivot = Offset.Zero)
                translate(-pivotOffsetX, -pivotOffsetY)
            }) {
                if (curtain < 0.998f) {
                    val padX = 4f * density
                    val padY = 4f * density
                    val maskLeft = glyph.ink.left - padX
                    val maskTop = glyph.ink.top - padY
                    val maskRight = glyph.ink.right + padX
                    val maskBottom = glyph.ink.bottom + 2f * density
                    val slideOffset = (1f - curtain) * (glyph.ink.height * 1.08f)
                    clipRect(left = maskLeft, top = maskTop, right = maskRight, bottom = maskBottom) {
                        translate(top = slideOffset) {
                            drawText(glyph.layout, color = color, alpha = drawAlpha, shadow = subtleShadow)
                        }
                    }
                } else {
                    drawText(glyph.layout, color = color, alpha = drawAlpha, shadow = subtleShadow)
                }
            }
        }

        else -> {
            val flash = popOnsetFlash(token, now, passed, animated)
            val isActive = now >= token.startMs && passed < 0.99f
            val color = lerp(litColor, foreground, passed)
            val drawAlpha = (safeWordAlpha * safePhraseAlpha).coerceIn(0f, 1f)
            withTransform({
                translate(centerX, centerY)
                scale(scale, scale, pivot = Offset.Zero)
                if (rotation != 0f) rotate(rotation, pivot = Offset.Zero)
                translate(-pivotOffsetX, -pivotOffsetY)
            }) {
                if (isActive && flash > 0.04f) {
                    val flashAlpha = ((if (darkBackground) 0.44f else 0.24f) * flash * safePhraseAlpha).coerceIn(0f, 1f)
                    drawText(
                        glyph.layout,
                        color = litColor,
                        alpha = (0.22f * flash * safePhraseAlpha).coerceIn(0f, 1f),
                        shadow = Shadow(bloomTint.copy(alpha = flashAlpha), Offset.Zero, (12f + 12f * flash) * density),
                    )
                }
                val glowShadow = if (isActive) {
                    val glowAlpha = (((if (darkBackground) 0.48f else 0.30f) + 0.24f * flash) * (1f - passed) * safePhraseAlpha).coerceIn(0f, 1f)
                    Shadow(bloomTint.copy(alpha = glowAlpha), Offset.Zero, (6f + 6f * flash) * density)
                } else Shadow.None
                drawText(glyph.layout, color = color, alpha = drawAlpha, shadow = glowShadow)
            }
        }
    }
}
