package com.luoh.music.lrc.ui.home.pop

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import kotlin.math.sin

/**
 * Steady whole-phrase renderer: keeps a phrase's measured layout and type scale stable
 * throughout the line (zero accordion shrinking), layered with the active stage style kernel.
 */
@Composable
internal fun ClassicPopLyricCanvas(
    scenes: PopScenes,
    builder: PopSceneBuilder,
    position: State<Long>,
    style: PopLyricsStyle,
    allowMotion: Boolean,
    foreground: Color,
    activeColor: Color,
    bloomTint: Color,
    darkBackground: Boolean,
    modifier: Modifier,
    sentenceStartMs: Long = 0L,
    sentenceDurationMs: Int = 0,
    enteringSentence: Boolean = true,
) {
    val densityPx = LocalDensity.current.density
    val width = builder.width
    val height = builder.height
    val animateHandoff = allowMotion
    val window by remember(scenes, position, animateHandoff) {
        derivedStateOf {
            popPhraseWindow(scenes.ranges, scenes.timeline, scenes.handoffs, position.value, animateHandoff)
        }
    }
    val current = scenes.pages[window.current]
    val phraseSeed = remember(current) {
        PopVisualMotion.seed(current.timeline.startMs, current.timeline.tokens.joinToString("") { it.text })
    }
    val phrasePlan = remember(style, phraseSeed, scenes) {
        val flow = PopStageMotion.flow(
            scenes.cameraPath,
            scenes.cameraPath,
            current.timeline.startMs,
            PopMotionOrchestration.cameraStyle(style),
            width,
            height,
        )
        PopMotionOrchestration.transition(style, phraseSeed, flow)
    }
    Canvas(
        modifier.testTag(if (enteringSentence) "home_pop_canvas" else "home_pop_retiring_canvas").semantics {
            text = AnnotatedString(current.timeline.tokens.joinToString("") { it.text })
        },
    ) {
        val now = position.value
        val handoff = scenes.handoffs[window.current]
        val fraction = if (window.retiring != null && handoff.durationMs > 0L) {
            ((now - handoff.startMs).toFloat() / handoff.durationMs).coerceIn(0f, 1f)
        } else 1f
        val sentenceProgress = if (sentenceDurationMs > 0) {
            ((now - sentenceStartMs).toFloat() / sentenceDurationMs).coerceIn(0f, 1f)
        } else 1f
        val progress = minOf(fraction, sentenceProgress)
        val wordGain = PopMotionOrchestration.handoffGain(progress, style.coordinateMotion, false)
        val rowGain = PopMotionOrchestration.handoffGain(progress, style.coordinateMotion, true)
        val stageStyle = style.stageStyle
        val isEditorial = stageStyle == PopStageStyle.EDITORIAL
        val hasPreLitMist = PopStageStyle.showsPreLitMist(stageStyle)

        fun drawPhrase(page: PopScene, pose: PopVisualPose) {
            if (pose.alpha <= 0f) return
            val timeline = page.timeline
            val timing = page.timing
            val animated = timeline.wordTimed && allowMotion
            val animateRows = animated && style.rowMotionPercent > 0

            withTransform({
                translate(pose.x, pose.y)
                scale(pose.scale, pose.scale, Offset(width / 2f, height / 2f))
            }) {
                for (row in page.rows) {
                    val enteredRow = if (animateRows && row.entranceMs > 0L) {
                        PopLyricMotion.enter(now - row.startMs, row.entranceMs)
                    } else 1f
                    val passedRow = if (animateRows && row.passMs > 0L) {
                        PopLyricMotion.pass(now - row.passStartMs, row.passMs)
                    } else 0f
                    val rowLife = if (animateRows) {
                        (1f - passedRow) * PopVisualMotion.travel(
                            (now - row.startMs).toFloat() / row.entranceMs.coerceAtLeast(1L),
                        )
                    } else 0f
                    val sway = if (animateRows) {
                        sin((now - row.startMs) / 650f) * row.travel * .12f * rowLife * rowGain
                    } else 0f
                    val rowY = if (animateRows) row.travel * .55f * (1f - enteredRow) * rowGain + sway else 0f
                    val rowX = if (animateRows) row.travelX * .55f * (1f - enteredRow) * rowGain else 0f
                    val rowScale = if (animateRows && row.travel > 0f) 1f - .04f * (1f - enteredRow) * rowGain else 1f

                    withTransform({
                        translate(rowX, rowY)
                        if (rowScale != 1f) scale(rowScale, rowScale, row.center)
                    }) {
                        for (index in row.from until row.until) {
                            val token = timeline.tokens[index]
                            val glyph = page.glyphs[index]
                            val elapsed = now - (token.startMs - timing.lookaheadMs[index] + token.visualDelayMs)
                            if (animated && elapsed < 0L) {
                                if (hasPreLitMist && token.text.isNotBlank()) {
                                    drawStyledPopGlyph(
                                        stageStyle = stageStyle,
                                        glyph = glyph,
                                        token = token,
                                        now = now,
                                        elapsed = elapsed,
                                        entranceMs = timing.entranceMs[index],
                                        passed = 0f,
                                        wordAlpha = 0f,
                                        phraseAlpha = pose.alpha,
                                        centerX = glyph.slot.x,
                                        centerY = glyph.slot.y,
                                        scale = page.scale * glyph.baseScale,
                                        rotation = 0f,
                                        pivotOffsetX = glyph.layout.size.width / 2f,
                                        pivotOffsetY = glyph.layout.size.height / 2f,
                                        foreground = foreground,
                                        activeColor = activeColor,
                                        bloomTint = bloomTint,
                                        darkBackground = darkBackground,
                                        density = densityPx,
                                        animated = animated,
                                        mistOnly = true,
                                    )
                                }
                                continue
                            }
                            val passed = if (animated && timing.passMs[index] > 0L) {
                                PopLyricMotion.pass(now - timing.passStartMs[index], timing.passMs[index])
                            } else if (animated && now >= timing.passStartMs[index]) 1f else 0f
                            val targetScale = 1f + (glyph.dynamics.activeScale - 1f) * wordGain
                            val shake = PopSustainMotion.sample(if (animated) timing.sustain.getOrNull(index) else null, now)

                            val wordAlpha: Float
                            val scale: Float
                            val cx: Float
                            val cy: Float
                            val rot: Float

                            if (hasPreLitMist) {
                                // Pre-lit words rest cleanly at their exact slot and 1.0x scale:
                                // smoothly lift, expand, and tilt in place with zero onset jump.
                                val activeLift = if (animated && timing.entranceMs[index] > 0L) {
                                    popSmoothstep((elapsed.toFloat() / timing.entranceMs[index]).coerceIn(0f, 1f))
                                } else 1f
                                val passedT = popSmoothstep(passed)
                                wordAlpha = if (animated) {
                                    1f - passedT * (1f - style.passedOpacityPercent / 100f)
                                } else 1f
                                scale = if (animated) {
                                    (1f + (targetScale - 1f) * activeLift * (1f - passedT))
                                        .coerceIn(1f, glyph.dynamics.maxScale)
                                } else 1f
                                cx = glyph.slot.x + shake.xDp * densityPx * wordGain
                                cy = glyph.slot.y + shake.yDp * densityPx * wordGain
                                rot = if (animated) {
                                    (glyph.angle * activeLift * (1f - passedT) + shake.degrees) * wordGain
                                } else 0f
                            } else if (isEditorial) {
                                val enterT = if (animated && timing.entranceMs[index] > 0L) {
                                    popQuinticOut((elapsed.toFloat() / timing.entranceMs[index]).coerceIn(0f, 1f))
                                } else 1f
                                val passedT = popSmoothstep(passed)
                                wordAlpha = if (animated) {
                                    1f - passedT * (1f - style.passedOpacityPercent / 100f)
                                } else 1f
                                scale = if (animated) {
                                    (1f + (targetScale - 1f) * enterT * (1f - passedT))
                                        .coerceIn(1f, glyph.dynamics.maxScale)
                                } else 1f
                                cx = glyph.slot.x + shake.xDp * densityPx * wordGain
                                cy = glyph.slot.y + shake.yDp * densityPx * wordGain
                                rot = if (animated) {
                                    (glyph.angle * (1f - passedT * .65f) +
                                        style.rotationDegrees * glyph.dynamics.rotation * (1f - enterT) +
                                        shake.degrees) * wordGain
                                } else 0f
                            } else {
                                val entered = if (animated && timing.entranceMs[index] > 0L) {
                                    PopLyricMotion.enter(elapsed, timing.entranceMs[index])
                                } else 1f
                                val fadeMs = minOf(140L, timing.entranceMs[index] / 3).coerceAtLeast(1L)
                                wordAlpha = if (animated) {
                                    val fadeIn = if (timing.entranceMs[index] == 0L) 1f
                                    else PopVisualMotion.travel(elapsed.toFloat() / fadeMs)
                                    fadeIn * (1f - passed * (1f - style.passedOpacityPercent / 100f))
                                } else 1f
                                val entranceScale = .86f + entered * (targetScale - .86f)
                                scale = if (animated) {
                                    (entranceScale + (1f - entranceScale) * passed).coerceIn(.5f, glyph.dynamics.maxScale)
                                } else 1f
                                val remaining = if (animated) 1f - entered else 0f
                                cx = glyph.slot.x + glyph.entranceOffset.x * remaining * wordGain +
                                    shake.xDp * densityPx * wordGain
                                cy = glyph.slot.y + glyph.entranceOffset.y * remaining * wordGain +
                                    shake.yDp * densityPx * wordGain
                                rot = if (animated) {
                                    (glyph.angle * (1f - passed * .65f) +
                                        style.rotationDegrees * glyph.dynamics.rotation * (1f - entered) +
                                        shake.degrees) * wordGain
                                } else 0f
                            }

                            drawStyledPopGlyph(
                                stageStyle = stageStyle,
                                glyph = glyph,
                                token = token,
                                now = now,
                                elapsed = elapsed,
                                entranceMs = timing.entranceMs[index],
                                passed = passed,
                                wordAlpha = wordAlpha,
                                phraseAlpha = pose.alpha,
                                centerX = cx,
                                centerY = cy,
                                scale = page.scale * scale * glyph.baseScale,
                                rotation = rot,
                                pivotOffsetX = glyph.layout.size.width / 2f,
                                pivotOffsetY = glyph.layout.size.height / 2f,
                                foreground = foreground,
                                activeColor = activeColor,
                                bloomTint = bloomTint,
                                darkBackground = darkBackground,
                                density = densityPx,
                                animated = animated,
                                hadPreLitMist = hasPreLitMist,
                                travelPercent = style.travelPercent,
                                allowMotion = allowMotion,
                            )
                        }
                    }
                }
            }
        }

        window.retiring?.let {
            drawPhrase(
                scenes.pages[it],
                PopMotionOrchestration.pose(phrasePlan, fraction, false, width, height),
            )
        }
        drawPhrase(current, PopMotionOrchestration.pose(phrasePlan, fraction, true, width, height))
    }
}
