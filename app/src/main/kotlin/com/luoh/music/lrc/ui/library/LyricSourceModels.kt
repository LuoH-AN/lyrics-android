package com.luoh.music.lrc.ui.library

import android.content.Context
import androidx.compose.runtime.Immutable
import com.luoh.music.lrc.R
import com.luoh.music.lrc.lyrics.LyricParser
import org.json.JSONArray
import org.json.JSONObject

private const val COLLAPSED_PREVIEW_LINES = 12
private val LEADING_TIME_TAGS = Regex("^(\\[[^]]+])+")

@Immutable
internal data class ComposeSourceRow(
    val key: String,
    val title: String,
    val artist: String,
    val source: String,
)

internal data class ComposeSourceVersion(
    val id: String,
    val recordId: String,
    val title: String,
    val artist: String,
    val summary: String,
    val collapsedPreview: String,
    val fullLyrics: String,
    val lineCount: Int,
    val hasMore: Boolean,
    val candidate: JSONObject,
    val current: Boolean,
)

internal data class SourcePageSnapshot(
    val entries: List<JSONObject> = emptyList(),
    val selected: JSONObject? = null,
    val versions: List<ComposeSourceVersion> = emptyList(),
    val rows: List<ComposeSourceRow> = emptyList(),
    val songCount: Int = 0,
)

internal fun buildSourcePageSnapshot(
    context: Context,
    entries: List<JSONObject>,
    selectedKey: String?,
    query: String,
): SourcePageSnapshot {
    val selected = selectedKey?.let { key -> entries.find { it.optString("key") == key } }
    val term = query.trim()
    val rows = entries.asReversed().map {
        ComposeSourceRow(
            key = it.optString("key"),
            title = it.optString("title").ifBlank { context.getString(R.string.unknown_song) },
            artist = it.optString("artist"),
            source = it.optString("source"),
        )
    }.filter { term.isBlank() || (it.title + " " + it.artist).contains(term, true) }
    val songCount = entries.map { it.optString("title") + "\u0000" + it.optString("artist") }.distinct().size
    return SourcePageSnapshot(
        entries = entries,
        selected = selected,
        versions = selected?.let { buildSourceVersions(context, it) }.orEmpty(),
        rows = rows,
        songCount = songCount,
    )
}

internal fun buildSourceVersions(context: Context, entry: JSONObject): List<ComposeSourceVersion> {
    val history = entry.optJSONArray("history") ?: JSONArray().put(entry.optJSONObject("candidate"))
    val currentRecordId = entry.optJSONObject("candidate")?.optString("recordId")
    val needsReview = entry.optBoolean("needsReview")
    return (0 until history.length()).mapNotNull { index ->
        val candidate = history.optJSONObject(index) ?: return@mapNotNull null
        val recordId = candidate.optString("recordId")
        val seconds = candidate.optLong("duration") / 1000
        val current = !needsReview && recordId == currentRecordId
        val rawLyrics = candidate.optString("lyrics")
        val rawTranslation = candidate.optString("translatedLyrics")
        val displayLines = formatCandidateLyricsLines(rawLyrics, rawTranslation)
        val hasMore = displayLines.size > COLLAPSED_PREVIEW_LINES
        val collapsed = if (hasMore) displayLines.take(COLLAPSED_PREVIEW_LINES).joinToString("\n") else displayLines.joinToString("\n")
        val full = displayLines.joinToString("\n")
        ComposeSourceVersion(
            id = "$recordId:$index",
            recordId = recordId,
            title = candidate.optString("title").ifBlank { entry.optString("title") },
            artist = candidate.optString("artist").ifBlank { entry.optString("artist") } +
                " · " + context.lyricSourceLabel(candidate.optString("source")),
            summary = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')} · " +
                (if (candidate.optString("wordLyrics").isNotBlank()) context.getString(R.string.word_timed_lyrics)
                else context.getString(R.string.line_timed_lyrics)) +
                (if (rawTranslation.isNotBlank()) context.getString(R.string.includes_translation_suffix) else ""),
            collapsedPreview = collapsed,
            fullLyrics = full,
            lineCount = displayLines.size,
            hasMore = hasMore,
            candidate = candidate,
            current = current,
        )
    }
}

private fun formatCandidateLyricsLines(lyrics: String, translated: String): List<String> {
    val parsed = LyricParser.parse(lyrics, translated)
    if (parsed.lines.isNotEmpty()) {
        return parsed.lines.map { line ->
            if (line.translation.isNotBlank()) "${line.text}\n${line.translation}" else line.text
        }
    }
    return lyrics.lineSequence()
        .map { it.replace(LEADING_TIME_TAGS, "").trim() }
        .filter { it.isNotBlank() }
        .toList()
}
