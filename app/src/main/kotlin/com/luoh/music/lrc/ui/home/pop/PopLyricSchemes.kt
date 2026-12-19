package com.luoh.music.lrc.ui.home.pop

import android.content.Context
import com.luoh.music.lrc.R
import com.luoh.music.lrc.ui.home.HomeLyricAppearance
import com.luoh.music.lrc.ui.home.HomeLyricsPrefs
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class PopLyricScheme(val id: String, val name: String,
    val motion: PopLyricsStyle, val text: HomeLyricAppearance = HomeLyricAppearance(),
    val description: String? = null)

/** Named snapshots; applying or editing a scheme never mutates the saved snapshot. */
internal object PopLyricSchemes {
    private const val KEY = "pop_saved_schemes"
    const val LIMIT = 12
    const val RECOMMENDED_ID = "flow"
    fun builtIns(context: Context) = listOf(
        // Match fresh-install Flow baseline: stable classic typography and zero sustain jitter.
        PopLyricScheme(
            RECOMMENDED_ID,
            context.getString(R.string.preset_default),
            PopStageStyle.defaultStyle(),
            description = context.getString(R.string.preset_default_description),
        ),
        PopLyricScheme(
            "reading",
            context.getString(R.string.subtle),
            PopStageStyle.applyTo(PopLyricsStyle(), PopStageStyle.EDITORIAL).copy(
                entranceMs = 360,
                lookaheadMs = 40,
                travelPercent = 10,
                activeScalePercent = 104,
                passedOpacityPercent = 88,
                stagePaddingDp = 24,
                translationGapDp = 12,
            ),
            HomeLyricAppearance(fontSize = 30, translationSize = 18, lineSpacing = 12),
            context.getString(R.string.preset_subtle_description),
        ),
        PopLyricScheme(
            "calm",
            context.getString(R.string.slow),
            PopStageStyle.applyTo(PopLyricsStyle(), PopStageStyle.AMBIENT).copy(
                entranceMs = 640,
                activeScalePercent = 106,
                cameraPercent = 18,
            ),
            description = context.getString(R.string.preset_slow_description),
        ),
        PopLyricScheme(
            "wave",
            context.getString(R.string.wave),
            PopStageStyle.applyTo(PopLyricsStyle(), PopStageStyle.CINEMA).copy(
                layout = "wave",
                entranceMs = 500,
                lookaheadMs = 80,
                travelPercent = 30,
                activeScalePercent = 114,
                rotationDegrees = 3,
                camera = "drift",
                cameraPercent = 24,
                transition = "slide",
                pushDirection = "vertical",
                staggerPercent = 70,
                rowMotionPercent = 20,
                rowGapPercent = 100,
            ),
            HomeLyricAppearance(fontSize = 28, translationSize = 17, lineSpacing = 12),
            context.getString(R.string.preset_wave_description),
        ),
        PopLyricScheme(
            "orbit",
            context.getString(R.string.orbit),
            PopStageStyle.applyTo(PopLyricsStyle(), PopStageStyle.CINEMA).copy(
                layout = "staggered",
                entrance = "disperse",
                entranceMs = 540,
                lookaheadMs = 85,
                travelPercent = 40,
                activeScalePercent = 116,
                rotationDegrees = 4,
                camera = "orbit",
                cameraPercent = 32,
                cameraSpeedPercent = 85,
                transition = "zoom",
                rowMotionPercent = 20,
                staggerPercent = 75,
                stagePaddingDp = 24,
                translationGapDp = 12,
            ),
            HomeLyricAppearance(fontSize = 30, translationSize = 17, lineSpacing = 12),
            context.getString(R.string.preset_orbit_description),
        ),
        PopLyricScheme(
            "horizontal",
            context.getString(R.string.horizontal),
            PopStageStyle.applyTo(PopLyricsStyle(), PopStageStyle.EDITORIAL).copy(
                layout = "stairs",
                entranceMs = 380,
                lookaheadMs = 60,
                travelPercent = 32,
                activeScalePercent = 110,
                camera = "drift",
                cameraPercent = 18,
                transition = "slide",
                pushDirection = "horizontal",
                staggerPercent = 65,
                rowMotionPercent = 20,
            ),
            description = context.getString(R.string.preset_horizontal_description),
        ),
        PopLyricScheme(
            "converge",
            context.getString(R.string.converge),
            PopStageStyle.applyTo(PopLyricsStyle(), PopStageStyle.KINETIC).copy(
                layout = "centered",
                entrance = "converge",
                entranceMs = 460,
                lookaheadMs = 75,
                travelPercent = 55,
                activeScalePercent = 118,
                rotationDegrees = 3,
                camera = "off",
                cameraPercent = 0,
                breathing = false,
                transition = "disperse",
                rowMotionPercent = 20,
                staggerPercent = 0,
            ),
            HomeLyricAppearance(fontSize = 30, translationSize = 17, fontWeight = 600),
            context.getString(R.string.preset_converge_description),
        ),
        PopLyricScheme(
            "dynamic",
            context.getString(R.string.fast),
            PopStageStyle.applyTo(PopLyricsStyle(), PopStageStyle.KINETIC).copy(
                entranceMs = 300,
                lookaheadMs = 55,
                activeScalePercent = 132,
                rotationDegrees = 8,
                cameraPercent = 60,
                cameraSpeedPercent = 135,
                rowMotionPercent = 40,
                pageLength = 5,
                motionStrength = "strong",
            ),
            description = context.getString(R.string.preset_fast_description),
        ),
        PopLyricScheme(
            "random",
            context.getString(R.string.random),
            PopStageStyle.applyTo(PopLyricsStyle(), PopStageStyle.KINETIC).copy(
                layout = "random",
                entrance = "random",
                transition = "random",
                pushDirection = "random",
                entranceMs = 420,
                travelPercent = 60,
                activeScalePercent = 124,
                rotationDegrees = 6,
                cameraPercent = 45,
                cameraSpeedPercent = 105,
                staggerPercent = 85,
                rowMotionPercent = 25,
            ),
            description = context.getString(R.string.preset_random_description),
        ),
    )
    fun recommended(context: Context): PopLyricScheme = builtIns(context).first { it.id == RECOMMENDED_ID }

    fun saved(context: Context): List<PopLyricScheme> {
        val source = context.getSharedPreferences(HomeLyricsPrefs.PREFS, Context.MODE_PRIVATE).getString(KEY, "[]")
        val array = runCatching { JSONArray(source) }.getOrNull() ?: return emptyList()
        return (0 until minOf(array.length(), LIMIT)).mapNotNull { index ->
            runCatching {
                val item = array.getJSONObject(index)
                val id = item.getString("id")
                val name = item.getString("name").trim().take(32)
                require(id.isNotBlank() && name.isNotBlank())
                PopLyricScheme(id, name, readMotion(item.getJSONObject("motion")),
                    item.getJSONObject("text").let {
                        HomeLyricAppearance(it.getInt("fontSize"), it.getInt("translationSize"),
                            it.getInt("fontWeight"), it.getInt("lineSpacing")).normalized()
                    })
            }.getOrNull()
        }.distinctBy { it.id }
    }

    fun save(context: Context, name: String): Boolean {
        val normalized = name.trim().take(32)
        if (normalized.isBlank()) return false
        val items = saved(context).toMutableList()
        val index = items.indexOfFirst { it.name == normalized }
        if (index < 0 && items.size >= LIMIT) return false
        val item = PopLyricScheme(if (index >= 0) items[index].id else UUID.randomUUID().toString(),
            normalized, PopLyricsPrefs.style(context), HomeLyricsPrefs.appearance(context))
        if (index >= 0) items[index] = item else items.add(item)
        write(context, items)
        return true
    }

    fun delete(context: Context, id: String) = write(context, saved(context).filter { it.id != id })

    fun apply(context: Context, scheme: PopLyricScheme) {
        PopLyricsPrefs.save(context, scheme.motion)
        HomeLyricsPrefs.saveAppearance(context, scheme.text)
    }

    private fun write(context: Context, items: List<PopLyricScheme>) {
        val array = JSONArray()
        items.forEach { item -> array.put(JSONObject().put("id", item.id).put("name", item.name)
            .put("motion", motionJson(item.motion)).put("text", JSONObject()
                .put("fontSize", item.text.fontSize).put("translationSize", item.text.translationSize)
                .put("fontWeight", item.text.fontWeight).put("lineSpacing", item.text.lineSpacing))) }
        context.getSharedPreferences(HomeLyricsPrefs.PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, array.toString()).apply()
    }

    private fun motionJson(s: PopLyricsStyle) = JSONObject().apply {
        put("reveal", s.reveal); put("layout", s.layout); put("entrance", s.entrance)
        put("entranceMs", s.entranceMs); put("lookaheadMs", s.lookaheadMs); put("travelPercent", s.travelPercent)
        put("activeScalePercent", s.activeScalePercent); put("rotationDegrees", s.rotationDegrees)
        put("camera", s.camera); put("cameraPercent", s.cameraPercent); put("breathing", s.breathing)
        put("transition", s.transition); put("semanticGrouping", s.semanticGrouping); put("dynamicSpacing", s.dynamicSpacing)
        put("groupGapDp", s.groupGapDp); put("innerGapDp", s.innerGapDp); put("rowGapPercent", s.rowGapPercent)
        put("lineWidthPercent", s.lineWidthPercent); put("staggerPercent", s.staggerPercent)
        put("rowMotionPercent", s.rowMotionPercent); put("cameraSpeedPercent", s.cameraSpeedPercent)
        put("adaptiveTiming", s.adaptiveTiming); put("textHoldMs", s.textHoldMs)
        put("passedOpacityPercent", s.passedOpacityPercent); put("paginate", s.paginate)
        put("pageLength", s.pageLength); put("sustainShakePercent", s.sustainShakePercent)
        put("pushDirection", s.pushDirection)
        put("flowTransitions", s.flowTransitions)
        put("motionStrength", s.motionStrength)
        put("adaptiveEmphasis", s.adaptiveEmphasis)
        put("coordinateMotion", s.coordinateMotion)
        put("stageAnchorPercent", s.stageAnchorPercent)
        put("stagePaddingDp", s.stagePaddingDp)
        put("shortPhraseScalePercent", s.shortPhraseScalePercent)
        put("translationGapDp", s.translationGapDp)
        put("translationMaxLines", s.translationMaxLines)
        put("stageFillPercent", s.stageFillPercent)
        put("sizingMode", s.sizingMode)
        put("classicScalePercent", s.classicScalePercent)
        put("stageStyle", s.stageStyle)
    }

    private fun readMotion(j: JSONObject): PopLyricsStyle {
        val d = PopLyricsStyle()
        return d.copy(
            reveal = j.optString("reveal", d.reveal), layout = j.optString("layout", d.layout),
            entrance = j.optString("entrance", d.entrance), entranceMs = j.optInt("entranceMs", d.entranceMs),
            lookaheadMs = j.optInt("lookaheadMs", d.lookaheadMs), travelPercent = j.optInt("travelPercent", d.travelPercent),
            activeScalePercent = j.optInt("activeScalePercent", d.activeScalePercent),
            rotationDegrees = j.optInt("rotationDegrees", d.rotationDegrees), camera = j.optString("camera", d.camera),
            cameraPercent = j.optInt("cameraPercent", d.cameraPercent), breathing = j.optBoolean("breathing", d.breathing),
            transition = j.optString("transition", d.transition), semanticGrouping = j.optBoolean("semanticGrouping", d.semanticGrouping),
            dynamicSpacing = j.optBoolean("dynamicSpacing", d.dynamicSpacing), groupGapDp = j.optInt("groupGapDp", d.groupGapDp),
            innerGapDp = j.optInt("innerGapDp", d.innerGapDp), rowGapPercent = j.optInt("rowGapPercent", d.rowGapPercent),
            lineWidthPercent = j.optInt("lineWidthPercent", d.lineWidthPercent), staggerPercent = j.optInt("staggerPercent", d.staggerPercent),
            rowMotionPercent = j.optInt("rowMotionPercent", d.rowMotionPercent), cameraSpeedPercent = j.optInt("cameraSpeedPercent", d.cameraSpeedPercent),
            adaptiveTiming = j.optBoolean("adaptiveTiming", d.adaptiveTiming), textHoldMs = j.optInt("textHoldMs", d.textHoldMs),
            passedOpacityPercent = j.optInt("passedOpacityPercent", d.passedOpacityPercent), paginate = j.optBoolean("paginate", d.paginate),
            pageLength = j.optInt("pageLength", d.pageLength), sustainShakePercent = j.optInt("sustainShakePercent", d.sustainShakePercent),
            pushDirection = j.optString("pushDirection", d.pushDirection),
            flowTransitions = j.optBoolean("flowTransitions", d.flowTransitions),
            motionStrength = j.optString("motionStrength", d.motionStrength),
            adaptiveEmphasis = j.optBoolean("adaptiveEmphasis", d.adaptiveEmphasis),
            coordinateMotion = j.optBoolean("coordinateMotion", d.coordinateMotion),
            stageAnchorPercent = j.optInt("stageAnchorPercent", d.stageAnchorPercent),
            stagePaddingDp = j.optInt("stagePaddingDp", d.stagePaddingDp),
            shortPhraseScalePercent = j.optInt("shortPhraseScalePercent", d.shortPhraseScalePercent),
            translationGapDp = j.optInt("translationGapDp", d.translationGapDp),
            translationMaxLines = j.optInt("translationMaxLines", d.translationMaxLines),
            stageFillPercent = j.optInt("stageFillPercent", d.stageFillPercent),
            sizingMode = j.optString("sizingMode", d.sizingMode),
            classicScalePercent = j.optInt("classicScalePercent", d.classicScalePercent),
            stageStyle = j.optString("stageStyle", d.stageStyle),
        ).normalized()
    }
}
