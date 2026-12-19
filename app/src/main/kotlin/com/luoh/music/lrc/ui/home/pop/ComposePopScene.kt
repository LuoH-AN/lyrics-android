package com.luoh.music.lrc.ui.home.pop

import android.graphics.Paint
import android.graphics.Rect as NativeRect
import android.graphics.Typeface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luoh.music.lrc.ui.home.HomeLyricAppearance
import kotlin.math.sin

internal data class PopGlyph(val layout: TextLayoutResult, val ink: Rect, val slot: PopLyricSlot, val angle: Float,
    val entranceOffset: Offset, val baseScale: Float, val glow: Shadow, val dynamics: PopWordDynamics)
internal data class PopRow(val from: Int, val until: Int, val startMs: Long, val entranceMs: Long,
    val passStartMs: Long, val passMs: Long, val travel: Float, val travelX: Float, val center: Offset)
internal data class PopScene(val timeline: PopLyricTimeline, val timing: PopLyricRenderTiming,
    val glyphs: List<PopGlyph>, val rows: List<PopRow>, val scale: Float, val bounds: PopCameraBounds, val bottom: Float)
internal data class PopMeasureKey(val timeline: PopLyricTimeline, val textStyle: androidx.compose.ui.text.TextStyle,
    val width: Int, val semantic: Boolean, val density: Float, val fontScale: Float, val typeface: Typeface)
internal data class PopMeasured(val layouts: List<TextLayoutResult>, val groups: PopLyricGroups,
    val timeline: PopLyricTimeline, val sourceIndices: List<Int>, val ink: List<Rect>)
internal data class PopScenes(val timeline: PopLyricTimeline, val ranges: List<PopLyricPage>, val pages: List<PopScene>,
    val handoffs: List<PopPhraseHandoff>, val cameraPath: PopCameraPath)
internal data class PopSceneKey(val measured: PopMeasured, val timeline: PopLyricTimeline, val timing: PopLyricRenderTiming,
    val width: Float, val height: Float, val gap: Float, val density: Float, val style: PopLyricsStyle, val accent: Color)
internal class PopRenderCache {
    val measured = PopLyricCache<PopMeasureKey, PopMeasured>()
    val scenes = PopLyricCache<PopSceneKey, PopScenes>()
}

@Composable
internal fun rememberPopSceneBuilder(cache: PopRenderCache, appearance: HomeLyricAppearance,
    style: PopLyricsStyle, foreground: Color, activeColor: Color, width: Float, height: Float): PopSceneBuilder {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val shapingWidth = with(density) {
        (minOf(configuration.screenWidthDp, configuration.screenHeightDp).coerceAtLeast(160) * .85f *
            (style.lineWidthPercent / 100f).coerceAtMost(1f)).dp.roundToPx()
    }.coerceIn(1, width.toInt().coerceAtLeast(1))
    val textStyle = MaterialTheme.typography.headlineLarge.copy(
        fontSize = (appearance.fontSize + 10).coerceIn(24, 64).sp,
        lineHeight = ((appearance.fontSize + 10).coerceIn(24, 64) * 1.15f).sp,
        fontWeight = FontWeight((appearance.fontWeight + 200).coerceAtMost(900)), color = foreground,
        textAlign = TextAlign.Center, lineBreak = LineBreak.Heading, hyphens = Hyphens.Auto)
    val typeface = LocalFontFamilyResolver.current.resolve(textStyle.fontFamily ?: FontFamily.Default,
        textStyle.fontWeight ?: FontWeight.Normal, textStyle.fontStyle ?: FontStyle.Normal,
        textStyle.fontSynthesis ?: FontSynthesis.All).value as Typeface
    val gap = with(density) { (appearance.lineSpacing / 3f + 4f).dp.toPx() }
    return remember(cache, measurer, density, textStyle, typeface, shapingWidth, width, height, gap, style, activeColor) {
        PopSceneBuilder(cache, measurer, density, textStyle, shapingWidth, width, height, gap, style, activeColor, typeface)
    }
}

internal class PopSceneBuilder(private val cache: PopRenderCache, private val measurer: TextMeasurer,
    private val density: Density, private val textStyle: TextStyle, private val shapingWidth: Int,
    val width: Float, val height: Float, private val gap: Float, private val style: PopLyricsStyle,
    private val activeColor: Color, private val typeface: Typeface) {
    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = this@PopSceneBuilder.typeface
        textSize = with(density) { textStyle.fontSize.toPx() }
    }

    /** Font line boxes contain leading and whitespace; fit and center the actual shaped ink. */
    private fun inkBounds(layout: TextLayoutResult): Rect {
        val source = layout.layoutInput.text.text
        // ICU keeps source spaces as timed tokens. They have advance, but no painted ink.
        if (source.isBlank()) return Rect.Zero
        val native = NativeRect()
        var result: Rect? = null
        for (line in 0 until layout.lineCount) {
            val start = layout.getLineStart(line)
            val end = layout.getLineEnd(line, visibleEnd = true)
            if (end <= start) continue
            inkPaint.getTextBounds(source, start, end, native)
            if (native.isEmpty) continue
            val left = layout.getLineLeft(line)
            val baseline = layout.getLineBaseline(line)
            val rect = Rect(left + native.left, baseline + native.top, left + native.right, baseline + native.bottom)
            result = result?.let { Rect(minOf(it.left, rect.left), minOf(it.top, rect.top),
                maxOf(it.right, rect.right), maxOf(it.bottom, rect.bottom)) } ?: rect
        }
        return result ?: Rect(0f, 0f, layout.size.width.toFloat().coerceAtLeast(1f), layout.size.height.toFloat().coerceAtLeast(1f))
    }

    private fun measure(candidate: PopLyricTimeline) = cache.measured.getOrPut(PopMeasureKey(candidate, textStyle, shapingWidth,
        style.semanticGrouping, density.density, density.fontScale, typeface)) {
        val expanded = popLayoutTokens(candidate)
        val renderTimeline = PopLyricTimeline(expanded.tokens, candidate.wordTimed, candidate.startMs, candidate.endMs)
        val layouts = expanded.tokens.map { token ->
            measurer.measure(AnnotatedString(popLyricPreview(token.text)), style = textStyle,
                constraints = Constraints(maxWidth = shapingWidth), maxLines = 8, overflow = TextOverflow.Ellipsis)
        }
        PopMeasured(layouts, groupPopLyrics(expanded.tokens, style.semanticGrouping), renderTimeline, expanded.sourceIndices,
            layouts.map(::inkBounds))
    }

    fun build(candidate: PopLyricTimeline, profile: PopLyricRenderTiming): PopScenes {
        val measured = measure(candidate)
        return cache.scenes.getOrPut(PopSceneKey(measured, candidate, profile, width, height, gap, density.density, style, activeColor)) {
            val renderTimeline = measured.timeline
            val classic = style.sizingMode == "classic"
            val layouts = measured.layouts
            // The old composition used complete font line boxes, including motion clearance.
            val glyphBounds = if (classic) layouts.map {
                Rect(0f, 0f, it.size.width.toFloat(), it.size.height.toFloat())
            } else measured.ink
            val sceneSeed = PopVisualMotion.seed(renderTimeline.startMs, renderTimeline.tokens.joinToString("") { it.text })
            val layoutMode = PopVisualMotion.layout(style.layout, sceneSeed)
            val entranceMode = PopVisualMotion.entrance(style.entrance, sceneSeed)
            val typicalGlyphHeight = glyphBounds.map { it.height }.sorted()
                .let { it.getOrElse(it.size / 2) { 1f } }
            val spatial = PopMotionOrchestration.spatial(style, typicalGlyphHeight, height)
            val sourceDynamics = PopMotionOrchestration.words(candidate, style)
                .map { PopMotionOrchestration.fitWord(it, spatial) }
            val dynamics = measured.sourceIndices.map { sourceDynamics[it] }
            val balance = PopMotionOrchestration.balance(style)
            val renderTiming = PopLyricRenderTiming(profile.transitionMs,
                measured.sourceIndices.map { profile.entranceMs[it] }.toLongArray(),
                measured.sourceIndices.map { profile.lookaheadMs[it] }.toLongArray(),
                measured.sourceIndices.map { profile.passStartMs[it] }.toLongArray(),
                measured.sourceIndices.map { profile.passMs[it] }.toLongArray(),
                measured.sourceIndices.mapIndexed { index, source -> profile.sustain.getOrNull(source)?.let {
                    it.copy(amount = it.amount * dynamics[index].sustain)
                } })
            val reservedScale = if (renderTimeline.wordTimed) style.maxWordScale else 1f
            val reservedRotation = if (renderTimeline.wordTimed) style.rotationDegrees else 0
            // Plan every glyph once. Phrase boundaries must not reseed its size or angle.
            val emphasis = FloatArray(layouts.size) { 1f }
            if (renderTimeline.wordTimed) for ((groupIndex, group) in measured.groups.units.withIndex()) {
                val seed = Math.floorMod(renderTimeline.startMs + groupIndex * 137L +
                    renderTimeline.tokens[group.from].text.hashCode(), 997L) / 997f
                val sustain = (group.from until group.until).maxOf {
                    renderTimeline.tokens[it].endMs - renderTimeline.tokens[it].startMs
                }.coerceIn(0L, 1000L) / 1000f
                val variation = if (layoutMode == "centered") .6f else 1f
                val hierarchy = (group.from until group.until).map { dynamics[it].hierarchy }.average().toFloat()
                val phraseScale = (1f + (-.06f + seed * .20f + sustain * .09f) * variation * spatial.hierarchy) * hierarchy
                for (index in group.from until group.until) emphasis[index] = phraseScale
            }
            val angles = FloatArray(layouts.size) { index ->
                val seed = Math.floorMod(renderTimeline.tokens[index].text.hashCode().toLong() + index * 17L, 997L).toFloat()
                if (renderTimeline.wordTimed) ((seed % 7f) - 3f) * style.rotationDegrees / 20f * dynamics[index].rotation else 0f
            }
            val extents = layouts.mapIndexed { index, layout ->
                val ink = glyphBounds[index]
                val shake = renderTiming.sustain[index]
                val rawWordScale = if (renderTimeline.wordTimed) dynamics[index].maxScale else 1f
                val rawWordRotation = if (renderTimeline.wordTimed) style.rotationDegrees * dynamics[index].rotation else 0f
                // Keep classic mode's overall text size steady when tuning single-word emphasis or rotation.
                val wordScale = if (classic) 1f + (rawWordScale - 1f) * 0.35f else rawWordScale
                val wordRotation = if (classic) rawWordRotation * 0.4f else rawWordRotation
                val glyphScale = wordScale * emphasis[index] * 1.015f
                val maxAngle = maxOf(kotlin.math.abs(angles[index]) + wordRotation * .1f,
                    kotlin.math.abs(angles[index] + wordRotation)) + (shake?.reachDegrees ?: 0f)
                val extent = if (style.dynamicSpacing) popGlyphExtent(ink.width,
                    ink.height, glyphScale, maxAngle) else {
                    val reach = (sin((wordRotation + (shake?.reachDegrees ?: 0f)) * 1.15 * Math.PI / 180) * wordScale).toFloat()
                    PopGlyphExtent((ink.width * wordScale + ink.height * reach) * emphasis[index] * 1.015f,
                        (ink.height * wordScale + ink.width * reach) * emphasis[index] * 1.015f)
                }
                PopGlyphExtent(extent.width + (shake?.reachXDp ?: 0f) * density.density * 2f * glyphScale,
                    extent.height + (shake?.reachYDp ?: 0f) * density.density * 2f * glyphScale)
            }
            val gaps = FloatArray(layouts.size + 1) { index ->
                (if (measured.groups.tightBoundaries[index]) style.innerGapDp else style.groupGapDp) * density.density
            }
            val rowTravel = if (renderTimeline.wordTimed && profile.transitionMs > 0)
                20f * density.density * style.rowMotionPercent / 100f *
                    PopMotionOrchestration.strength(style) * balance.row * spatial.row else 0f
            val rowTravelX = rowTravel * 1.6f
            val reservedRowTravel = if (classic) rowTravel * 0.4f else rowTravel
            val reservedRowTravelX = if (classic) rowTravelX * 0.4f else rowTravelX
            val fill = style.stageFillPercent / 100f
            val packingWidth = (width * (if (classic) .92f else fill)).coerceAtLeast(1f)
            val packingHeight = (height * (if (classic) .9f else fill)).coerceAtLeast(1f)
            val ranges = if (style.paginate && renderTimeline.wordTimed) {
                if (classic) {
                    val typicalHeight = extents.map { it.height + reservedRowTravel * 2f }.sorted()[extents.size / 2]
                    val rowLimit = popLyricRowLimit(packingWidth, typicalHeight, layoutMode, style.lineWidthPercent)
                    val availableRows = (packingHeight / (typicalHeight + gap * style.rowGapPercent / 100f)).coerceIn(1f, 2f)
                    paginatePopLyrics(renderTimeline.tokens, measured.groups.penalties,
                        FloatArray(extents.size) { extents[it].width + gaps[it] },
                        (rowLimit - reservedRowTravelX * 2f).coerceAtLeast(1f) * availableRows, style.pageLength)
                } else paginatePopLyrics(renderTimeline.tokens, measured.groups.penalties, style.pageLength)
            } else listOf(PopLyricPage(0, renderTimeline.tokens.size))
            fun buildPage(page: PopLyricPage): PopScene {
                val tokens = renderTimeline.tokens.subList(page.from, page.until)
                val timeline = PopLyricTimeline(tokens, renderTimeline.wordTimed,
                    if (page.from == 0) renderTimeline.startMs else tokens.first().startMs,
                    renderTimeline.tokens.getOrNull(page.until)?.startMs ?: renderTimeline.endMs)
                val timing = PopLyricRenderTiming(renderTiming.transitionMs,
                    renderTiming.entranceMs.copyOfRange(page.from, page.until),
                    renderTiming.lookaheadMs.copyOfRange(page.from, page.until),
                    renderTiming.passStartMs.copyOfRange(page.from, page.until),
                    renderTiming.passMs.copyOfRange(page.from, page.until),
                    renderTiming.sustain.subList(page.from, page.until))
                val pageLayouts = layouts.subList(page.from, page.until)
                val packing = packPopLyrics(FloatArray(tokens.size) { glyphBounds[page.from + it].width },
                    FloatArray(tokens.size) { glyphBounds[page.from + it].height }, packingWidth, packingHeight, gap,
                    layoutMode, reservedScale, reservedRotation, measured.groups.penalties.copyOfRange(page.from, page.until + 1),
                    extents.subList(page.from, page.until), gaps.copyOfRange(page.from, page.until + 1),
                    gap * style.rowGapPercent / 100f, style.staggerPercent, style.lineWidthPercent, if (classic) reservedRowTravel else 0f,
                    maxFitScale = if (classic) style.classicScalePercent / 100f else 16f,
                    horizontalMotionReach = if (classic) reservedRowTravelX else 0f,
                    layoutSeed = sceneSeed, fillViewport = !classic,
                    maxRows = if (style.paginate && renderTimeline.wordTimed) 2 else 4)
                val travelX = 72f * density.density * style.travelPercent / 100f
                val travelY = 48f * density.density * style.travelPercent / 100f
                val glyphs = pageLayouts.mapIndexed { index, layout ->
                    val source = page.from + index
                    val packed = packing.slots[index]
                    val slot = PopLyricSlot(packed.x + (width - packingWidth) / 2f,
                        packed.y + (height - packingHeight) / 2f)
                    val seed = PopVisualMotion.seed(renderTimeline.startMs, tokens[index].text, source)
                    val entry = PopVisualMotion.entranceOffset(entranceMode, seed, slot.x, slot.y,
                        width, height, travelX * dynamics[source].travel, travelY * dynamics[source].travel,
                        style.travelPercent / 100f * dynamics[source].travel)
                    val offset = if (classic) {
                        val halfWidth = (extents[source].width / 2f + rowTravelX) * packing.scale
                        val halfHeight = (extents[source].height / 2f + rowTravel) * packing.scale
                        Offset(entry.x.coerceIn((halfWidth - slot.x).coerceAtMost(0f),
                            (width - halfWidth - slot.x).coerceAtLeast(0f)),
                            entry.y.coerceIn((halfHeight - slot.y).coerceAtMost(0f),
                                (height - halfHeight - slot.y).coerceAtLeast(0f)))
                    } else Offset(entry.x, entry.y)
                    PopGlyph(layout, glyphBounds[source], slot, angles[source], offset, emphasis[source],
                        Shadow(activeColor.copy(alpha = .35f), Offset.Zero, 6f * density.density), dynamics[source])
                }
                val rows = packing.rowStarts.mapIndexed { row, from ->
                    val until = packing.rowStarts.getOrNull(row + 1) ?: glyphs.size
                    val last = (from until until).maxBy { timing.passStartMs[it] }
                    PopRow(from, until, tokens[from].startMs - timing.lookaheadMs[from],
                        timing.entranceMs[from].coerceAtMost(300L), timing.passStartMs[last],
                        timing.passMs[last], rowTravel * packing.scale,
                        rowTravelX * packing.scale * (if (row % 2 == 0) -1f else 1f),
                        Offset((from until until).map { glyphs[it].slot.x }.average().toFloat(), glyphs[from].slot.y))
                }
                fun halfWidth(index: Int) = (extents[page.from + index].width / 2f + rowTravelX) * packing.scale
                fun halfHeight(index: Int) = (extents[page.from + index].height / 2f + rowTravel) * packing.scale
                val left = glyphs.indices.minOfOrNull { glyphs[it].slot.x - halfWidth(it) } ?: 0f
                val right = glyphs.indices.maxOfOrNull { glyphs[it].slot.x + halfWidth(it) } ?: width
                val top = glyphs.indices.minOfOrNull { glyphs[it].slot.y - halfHeight(it) } ?: 0f
                val bottom = glyphs.indices.maxOfOrNull { glyphs[it].slot.y + halfHeight(it) } ?: height
                val bounds = PopCameraBounds(
                    minOf(0f, (width * .06f - left) / width.coerceAtLeast(1f)) * .8f,
                    maxOf(0f, (width * .94f - right) / width.coerceAtLeast(1f)) * .8f,
                    minOf(0f, (height * .06f - top) / height.coerceAtLeast(1f)) * .7f,
                    maxOf(0f, (height * .94f - bottom) / height.coerceAtLeast(1f)) * .7f)
                return PopScene(timeline, timing, glyphs, rows, packing.scale, bounds, bottom)
            }
            val pages = ranges.map(::buildPage)
            // One C2 trajectory spans all phrases; switching text never resets the camera.
            val bounds = PopCameraBounds(pages.maxOf { it.bounds.minX }, pages.minOf { it.bounds.maxX },
                pages.maxOf { it.bounds.minY }, pages.minOf { it.bounds.maxY })
            val camera = PopStageMotion.path(renderTimeline, pages.flatMap { page -> page.glyphs.map {
                PopCameraPoint(it.slot.x / width.coerceAtLeast(1f) - .5f, it.slot.y / height.coerceAtLeast(1f) - .5f)
            } }, PopMotionOrchestration.cameraStyle(style), bounds, renderTiming)
            PopScenes(renderTimeline, ranges, pages, popPhraseHandoffs(ranges, renderTimeline, profile.transitionMs), camera)
        }
    }
}
