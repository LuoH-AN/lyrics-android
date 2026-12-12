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

        fun drawPhrase(page: PopScene, pose: PopVisualPose, isCurrent: Boolean) {
            if (pose.alpha <= 0f) return
            val timeline = page.timeline
            val timing = page.timing
            val animated = timeline.wordTimed && allowMotion

            var focusX = width / 2f
            var focusY = height / 2f
            var activeEnergy = 0f
            var onsetFlash = 0f
            var phraseLeft = Float.POSITIVE_INFINITY
            var phraseRight = Float.NEGATIVE_INFINITY
            var phraseBottom = Float.NEGATIVE_INFINITY

            for (index in page.glyphs.indices) {
                val glyph = page.glyphs[index]
                val token = timeline.tokens[index]
                val halfW = glyph.layout.size.width * page.scale * glyph.baseScale * 0.5f
                val halfH = glyph.layout.size.height * page.scale * glyph.baseScale * 0.5f
                phraseLeft = minOf(phraseLeft, glyph.slot.x - halfW)
                phraseRight = maxOf(phraseRight, glyph.slot.x + halfW)
                phraseBottom = maxOf(phraseBottom, glyph.slot.y + halfH)
                if (animated && now >= token.startMs) {
                    val passed = if (timing.passMs[index] > 0L) {
                        PopLyricMotion.pass(now - timing.passStartMs[index], timing.passMs[index])
                    } else if (now >= timing.passStartMs[index]) 1f else 0f
                    if (passed < 0.99f) {
                        focusX = glyph.slot.x + pose.x
                        focusY = glyph.slot.y + pose.y
                        val sustain = popSustainLuminance(token, now, animated)
                        activeEnergy = maxOf(activeEnergy, (1f - passed) * (0.7f + 0.3f * sustain))
                        onsetFlash = maxOf(onsetFlash, popOnsetFlash(token, now, passed, animated))
                    }
                }
            }

            if (enteringSentence && isCurrent && allowMotion) {
                drawPopStageAtmosphere(
                    stageStyle = stageStyle,
                    now = now,
                    focusX = focusX,
                    focusY = focusY,
                    activeEnergy = activeEnergy,
                    onsetFlash = onsetFlash,
                    phraseAlpha = pose.alpha,
                    bloomTint = bloomTint,
                    darkBackground = darkBackground,
                )
            }

            withTransform({
                translate(pose.x, pose.y)
                scale(pose.scale, pose.scale, Offset(width / 2f, height / 2f))
            }) {
                for (row in page.rows) {
                    val enteredRow = if (animated && !isEditorial && row.entranceMs > 0L) {
                        PopLyricMotion.enter(now - row.startMs, row.entranceMs)
                    } else 1f
                    val passedRow = if (animated && !isEditorial && row.passMs > 0L) {
                        PopLyricMotion.pass(now - row.passStartMs, row.passMs)
                    } else 0f
                    val rowLife = if (animated && !isEditorial) {
                        (1f - passedRow) * PopVisualMotion.travel(
                            (now - row.startMs).toFloat() / row.entranceMs.coerceAtLeast(1L),
                        )
                    } else 0f
                    val sway = if (animated && !isEditorial) {
                        sin((now - row.startMs) / 650f) * row.travel * .12f * rowLife * rowGain
                    } else 0f
                    val rowY = if (animated && !isEditorial) row.travel * .55f * (1f - enteredRow) * rowGain + sway else 0f
                    val rowX = if (animated && !isEditorial) row.travelX * .55f * (1f - enteredRow) * rowGain else 0f
                    val rowScale = if (animated && !isEditorial && row.travel > 0f) 1f - .04f * (1f - enteredRow) * rowGain else 1f

                    withTransform({
                        translate(rowX, rowY)
                        if (rowScale != 1f) scale(rowScale, rowScale, row.center)
                    }) {
                        for (index in row.from until row.until) {
                            val token = timeline.tokens[index]
                            val glyph = page.glyphs[index]
                            val elapsed = now - (token.startMs - timing.lookaheadMs[index] + token.visualDelayMs)
                            if (animated && elapsed < 0L) {
                                // Pre-lit upcoming phrase mist for Cinema and Ambient styles.
                                if (PopStageStyle.showsPreLitMist(stageStyle) && token.text.isNotBlank()) {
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
                            val entered = if (animated && timing.entranceMs[index] > 0L) {
                                PopLyricMotion.enter(elapsed, timing.entranceMs[index])
                            } else 1f
                            val passed = if (animated && timing.passMs[index] > 0L) {
                                PopLyricMotion.pass(now - timing.passStartMs[index], timing.passMs[index])
                            } else if (animated && now >= timing.passStartMs[index]) 1f else 0f
                            val fadeMs = minOf(140L, timing.entranceMs[index] / 3).coerceAtLeast(1L)
                            val wordAlpha = if (animated) {
                                val fadeIn = if (timing.entranceMs[index] == 0L || isEditorial) 1f
                                else PopVisualMotion.travel(elapsed.toFloat() / fadeMs)
                                fadeIn * (1f - passed * (1f - style.passedOpacityPercent / 100f))
                            } else 1f
                            val targetScale = 1f + (glyph.dynamics.activeScale - 1f) * wordGain
                            val entranceScale = if (isEditorial) 1f else .84f + entered * (targetScale - .84f)
                            val scale = if (animated) {
                                (entranceScale + (1f - entranceScale) * passed).coerceIn(.5f, glyph.dynamics.maxScale)
                            } else 1f
                            val shake = if (isEditorial) PopSustainPose()
                            else PopSustainMotion.sample(if (animated) timing.sustain.getOrNull(index) else null, now)
                            val remaining = if (animated && !isEditorial) 1f - entered else 0f
                            val cx = glyph.slot.x + glyph.entranceOffset.x * remaining * wordGain +
                                shake.xDp * densityPx * wordGain
                            val cy = glyph.slot.y + glyph.entranceOffset.y * remaining * wordGain +
                                shake.yDp * densityPx * wordGain
                            val rot = if (animated && !isEditorial) {
                                (glyph.angle * (1f - passed * .65f) +
                                    style.rotationDegrees * glyph.dynamics.rotation * (1f - entered) +
                                    shake.degrees) * wordGain
                            } else 0f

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
                                hadPreLitMist = PopStageStyle.showsPreLitMist(stageStyle),
                            )
                        }
                    }
                }

                if (isCurrent && isEditorial && phraseLeft.isFinite()) {
                    drawEditorialProgressRule(
                        now = now,
                        timeline = timeline,
                        phraseCenterX = (phraseLeft + phraseRight) / 2f,
                        phraseWidth = (phraseRight - phraseLeft).coerceAtLeast(1f),
                        phraseBottom = phraseBottom,
                        phraseAlpha = pose.alpha,
                        foreground = foreground,
                        activeColor = activeColor,
                        darkBackground = darkBackground,
                        density = densityPx,
                    )
                }
            }
        }

        window.retiring?.let {
            drawPhrase(
                scenes.pages[it],
                PopMotionOrchestration.pose(phrasePlan, fraction, false, width, height),
                isCurrent = false,
            )
        }
        drawPhrase(current, PopMotionOrchestration.pose(phrasePlan, fraction, true, width, height), isCurrent = true)
    }
}
