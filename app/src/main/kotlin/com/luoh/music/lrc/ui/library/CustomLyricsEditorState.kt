package com.luoh.music.lrc.ui.library

import android.content.Context
import android.net.Uri
import com.luoh.music.lrc.LyricsOverlayService
import com.luoh.music.lrc.R
import com.luoh.music.lrc.data.lyrics.CustomLyricsStore
import com.luoh.music.lrc.data.lyrics.DirectLyricsRepository
import com.luoh.music.lrc.data.lyrics.LyricMatchMemory
import com.luoh.music.lrc.data.lyrics.SharedLyricsCache
import com.luoh.music.lrc.data.lyrics.SongSearchCorrections
import com.luoh.music.lrc.data.lyrics.correctedWordLyrics
import com.luoh.music.lrc.ui.navigation.ComposeRoute
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest

internal data class LoadedEditorLyrics(
    val existing: CustomLyricsStore.Entry?,
    val prefill: DirectLyricsRepository.Result?,
    val sourceKind: PrefillSource,
) {
    enum class PrefillSource { NONE, CACHED, MATCH_VERSION }
}

internal fun editorDraftDigest(
    title: String,
    artist: String,
    lyrics: String,
    translated: String,
    structured: Boolean,
    wordLyrics: String,
): String = MessageDigest.getInstance("SHA-256")
    .digest(
        listOf(title, artist, lyrics, if (structured) translated else "", wordLyrics)
            .joinToString("\u0000")
            .toByteArray(Charsets.UTF_8),
    )
    .joinToString("") { "%02x".format(it) }

/** Look up cached lyrics under both the original playback metadata and any saved search correction. */
internal fun readCachedLyricsForEditing(
    context: Context,
    title: String,
    artist: String,
): DirectLyricsRepository.Result? {
    if (title.isBlank()) return null
    val cache = SharedLyricsCache(context)
    cache.readForEditing(title, artist)?.let { return it }
    val corrected = SongSearchCorrections.resolve(context, title, artist)
    if (corrected.title != title || corrected.artist != artist) {
        return cache.readForEditing(corrected.title, corrected.artist)
    }
    return null
}

internal fun readSourceVersionForEditing(
    context: Context,
    entryKey: String,
    recordId: String,
): DirectLyricsRepository.Result? {
    if (entryKey.isBlank()) return null
    val prefs = context.getSharedPreferences(LyricsOverlayService.PREFS_NAME, Context.MODE_PRIVATE)
    val entry = LyricMatchMemory(prefs).entries().firstOrNull { it.optString("key") == entryKey } ?: return null
    val history = entry.optJSONArray("history")
    val candidate = (0 until (history?.length() ?: 0))
        .mapNotNull { history?.optJSONObject(it) }
        .firstOrNull { recordId.isNotBlank() && it.optString("recordId") == recordId }
        ?: entry.optJSONObject("candidate")
        ?: return null
    val lyrics = candidate.optString("lyrics")
    if (lyrics.isBlank()) return null
    return DirectLyricsRepository.Result(
        lyrics = lyrics,
        translatedLyrics = candidate.optString("translatedLyrics"),
        wordLyrics = candidate.optString("wordLyrics"),
        durationMs = candidate.optLong("duration", entry.optLong("duration")),
        cover = candidate.optString("cover"),
        source = candidate.optString("source", entry.optString("source")),
        recordId = candidate.optString("recordId"),
        title = candidate.optString("title").ifBlank { entry.optString("title") },
        artist = candidate.optString("artist").ifBlank { entry.optString("artist") },
        score = candidate.optInt("matchScore"),
    )
}

internal fun loadEditorLyrics(context: Context, route: ComposeRoute): LoadedEditorLyrics {
    if (route.kind == "source-editor") {
        val version = readSourceVersionForEditing(context, route.id, route.category)
        val existing = CustomLyricsStore.find(context, route.title, route.artist)
        return LoadedEditorLyrics(
            existing = existing,
            prefill = version,
            sourceKind = if (version != null) LoadedEditorLyrics.PrefillSource.MATCH_VERSION else LoadedEditorLyrics.PrefillSource.NONE,
        )
    }
    val custom = route.id.takeIf { route.kind == "editor" && it.isNotBlank() }
        ?.let { CustomLyricsStore.get(context, it) }
        ?: CustomLyricsStore.find(context, route.title, route.artist)
    if (custom != null) {
        return LoadedEditorLyrics(existing = custom, prefill = null, sourceKind = LoadedEditorLyrics.PrefillSource.NONE)
    }
    val shouldCheckCache = route.kind == "cached-editor" || (route.kind == "editor" && route.title.isNotBlank())
    val cached = if (shouldCheckCache) readCachedLyricsForEditing(context, route.title, route.artist) else null
    return LoadedEditorLyrics(
        existing = null,
        prefill = cached,
        sourceKind = if (cached != null) LoadedEditorLyrics.PrefillSource.CACHED else LoadedEditorLyrics.PrefillSource.NONE,
    )
}

internal fun formatEditorParseStatus(
    context: Context,
    parsed: CustomLyricsStore.Parsed,
    structured: Boolean,
    hasWordTiming: Boolean,
): String {
    if (parsed.lineCount == 0) {
        return if (structured) context.getString(R.string.no_lyrics_found_in_the_text)
        else context.getString(R.string.no_timed_lyric_lines_found)
    }
    return buildString {
        append(context.getString(R.string.lyrics_lines_found, parsed.lineCount))
        if (parsed.translationCount > 0) append(context.getString(R.string.translated_lines_count, parsed.translationCount))
        if (parsed.ignoredCount > 0) append(context.getString(R.string.untimed_lines_skipped, parsed.ignoredCount))
        if (hasWordTiming) append(context.getString(R.string.word_timing_loaded))
        if (!parsed.timed) append(context.getString(R.string.plain_text_lyrics_suffix))
    }
}

internal fun saveCustomLyricsDraft(
    context: Context,
    title: String,
    artist: String,
    lyrics: String,
    translated: String,
    structured: Boolean,
    replacingId: String?,
    original: DirectLyricsRepository.Result?,
    importedWordLyrics: String,
    importedDurationMs: Long,
): CustomLyricsStore.Parsed {
    val timingSource = if (importedWordLyrics.isNotBlank()) {
        DirectLyricsRepository.Result(
            lyrics = CustomLyricsStore.parseImport(importedWordLyrics).parsed.lyrics,
            wordLyrics = importedWordLyrics,
            durationMs = importedDurationMs,
        )
    } else {
        original
    }
    val parsed = if (structured) CustomLyricsStore.parse(lyrics, translated) else CustomLyricsStore.parse(lyrics)
    if (parsed.lineCount > 0) {
        CustomLyricsStore.save(
            context = context,
            title = title,
            artist = artist,
            lyrics = lyrics,
            replacingId = replacingId,
            structured = structured,
            translatedLyrics = if (structured) translated else "",
            wordLyrics = if (structured) correctedWordLyrics(timingSource, lyrics) else "",
            durationMs = timingSource?.durationMs ?: 0L,
        )
    }
    return parsed
}

/** Bounded read plus UTF-8/BOM/UTF-16/GB18030 fallback. */
internal fun readCustomLyricsFile(context: Context, uri: Uri): String {
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            require(output.size() <= 1_000_000) { "File too large" }
        }
        output.toByteArray()
    } ?: return ""
    val text = when {
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
            String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
            String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        else -> runCatching {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        }.getOrElse { String(bytes, Charset.forName("GB18030")) }
    }
    return text.removePrefix(0xFEFF.toChar().toString())
}
