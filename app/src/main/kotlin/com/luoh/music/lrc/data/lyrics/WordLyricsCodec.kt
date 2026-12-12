package com.luoh.music.lrc.data.lyrics

import com.luoh.music.lrc.lyrics.LyricLine
import com.luoh.music.lrc.lyrics.LyricParser
import com.luoh.music.lrc.lyrics.LyricTiming
import com.luoh.music.lrc.lyrics.LyricWord
import java.util.Locale

/**
 * Parses, edits, serializes, and synchronizes word-timed (YRC / decoded KRC) lyrics
 * alongside standard line-timed LRC lyrics.
 */
internal object WordLyricsCodec {
    private val TOKEN_PATTERN = Regex("""[A-Za-z0-9]+(?:['’][A-Za-z0-9]+)*\s*|[^\s]\s*""")
    private val LINE_TIME_TAG = Regex("""^(\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?])+""")

    fun parseLines(rawWordLyrics: String): List<LyricLine> {
        if (rawWordLyrics.isBlank()) return emptyList()
        val canonical = canonicalize(rawWordLyrics)
        if (canonical.isBlank()) return emptyList()
        return LyricParser.parse("", wordLrc = canonical).lines
    }

    /** Accepts canonical YRC `[start,dur](abs,dur)text` or relative decoded KRC `[start,dur]<rel,dur>text`. */
    fun canonicalize(rawWordLyrics: String): String {
        if (rawWordLyrics.isBlank()) return ""
        return runCatching {
            val imported = CustomLyricsStore.parseImport(rawWordLyrics)
            imported.wordLyrics
        }.getOrDefault("")
    }

    fun serialize(lines: List<LyricLine>): String = lines
        .filter { it.words.isNotEmpty() }
        .sortedBy { it.words.first().startMs }
        .joinToString("\n") { line ->
            val words = line.words.filter { it.text.isNotEmpty() }
            if (words.isEmpty()) return@joinToString ""
            val startMs = words.minOf { it.startMs }.coerceAtLeast(0L)
            val endMs = words.maxOf { it.startMs + it.durationMs.coerceAtLeast(0L) }
            val durationMs = (endMs - startMs).coerceAtLeast(0L)
            buildString {
                append('[').append(startMs).append(',').append(durationMs).append(']')
                words.forEach { word ->
                    append('(').append(word.startMs.coerceAtLeast(0L))
                        .append(',').append(word.durationMs.coerceAtLeast(0L))
                        .append(')').append(word.text)
                }
            }
        }
        .lines()
        .filter { it.isNotBlank() }
        .joinToString("\n")

    fun durationMs(lines: List<LyricLine>): Long = lines.maxOfOrNull { line ->
        line.endMs ?: line.words.maxOfOrNull { it.startMs + it.durationMs } ?: line.startMs
    } ?: 0L

    fun deriveLineLyrics(lines: List<LyricLine>): String = lines
        .filter { it.words.isNotEmpty() }
        .sortedBy { it.startMs }
        .joinToString("\n") { line ->
            val text = line.words.joinToString("") { it.text }.trim()
            formatTime(line.startMs) + text
        }

    /**
     * Updates a single edited word-timed line in the companion LRC text so the renderers'
     * exact timestamp+text attachment continues to match after editing words.
     */
    fun syncEditedLineIntoLrc(
        lrc: String,
        originalStartMs: Long,
        originalText: String,
        updatedLine: LyricLine,
    ): String {
        val updatedText = updatedLine.words.joinToString("") { it.text }.trim()
        val replacement = formatTime(updatedLine.startMs) + updatedText
        if (lrc.isBlank()) return replacement
        val rows = lrc.replace("\r\n", "\n").replace('\r', '\n').lines().toMutableList()
        var replaced = false
        for (index in rows.indices) {
            val row = rows[index].trim()
            val match = LINE_TIME_TAG.find(row) ?: continue
            val stampText = row.substring(match.range.last + 1).trim()
            val parsed = LyricParser.parse(row).lines.firstOrNull() ?: continue
            if (parsed.startMs == originalStartMs && stampText == originalText.trim()) {
                rows[index] = replacement
                replaced = true
                break
            }
        }
        return if (replaced) rows.joinToString("\n") else lrc
    }

    /** Builds an evenly timed word-by-word template from line-timed LRC so users can refine individual words. */
    fun generateTemplateFromLrc(rawLrc: String): String {
        val document = LyricParser.parse(CustomLyricsStore.parse(rawLrc, "").lyrics)
        if (!document.timed || document.lines.isEmpty()) return ""
        val generated = document.lines.mapIndexedNotNull { index, line ->
            val tokens = tokenizeLine(line.text)
            if (tokens.isEmpty()) return@mapIndexedNotNull null
            val nextStart = document.lines.getOrNull(index + 1)?.startMs
            val fallbackEnd = LyricTiming.lineEnd(line)
            val lineEnd = when {
                line.endMs != null && line.endMs > line.startMs -> line.endMs
                nextStart != null && nextStart > line.startMs -> minOf(nextStart, line.startMs + 10_000L)
                else -> fallbackEnd
            }
            val totalDuration = (lineEnd - line.startMs).coerceAtLeast(tokens.size * 120L)
            val totalWeight = tokens.sumOf { it.trim().length.coerceAtLeast(1) }.coerceAtLeast(1)
            var cursor = line.startMs
            val words = tokens.mapIndexed { tokenIndex, token ->
                val weight = token.trim().length.coerceAtLeast(1)
                val duration = if (tokenIndex == tokens.lastIndex) {
                    (line.startMs + totalDuration - cursor).coerceAtLeast(60L)
                } else {
                    (totalDuration * weight / totalWeight).coerceAtLeast(60L)
                }
                val word = LyricWord(cursor, duration, token)
                cursor += duration
                word
            }
            LyricLine(line.startMs, line.text, endMs = cursor, words = words)
        }
        return serialize(generated)
    }

    /**
     * Keeps [lineLrc] intact (preserving metadata and interlude timestamps) when every edited word
     * line already matches it; otherwise regenerates line LRC from [wordLines] so raw word edits apply.
     */
    fun reconcileLineLyrics(lineLrc: String, wordLines: List<LyricLine>): String {
        if (wordLines.isEmpty()) return lineLrc
        if (lineLrc.isBlank()) return deriveLineLyrics(wordLines)
        val parsed = LyricParser.parse(CustomLyricsStore.parse(lineLrc, "").lyrics)
        if (!parsed.timed) return deriveLineLyrics(wordLines)
        val existing = parsed.lines.map { it.startMs to it.text.trim() }.toSet()
        val allMatched = wordLines.all { (it.startMs to it.text.trim()) in existing }
        return if (allMatched) lineLrc else deriveLineLyrics(wordLines)
    }

    /** Retains every edited word line whose timestamp and text exist in [lineLrc]. */
    fun filterMatchingWordLines(lineLrc: String, rawWordLyrics: String): String {
        val wordLines = parseLines(rawWordLyrics)
        if (wordLines.isEmpty()) return ""
        val edited = LyricParser.parse(CustomLyricsStore.parse(lineLrc, "").lyrics)
        if (!edited.timed) return ""
        val targets = edited.lines.map { it.startMs to it.text.trim() }.toSet()
        val matched = wordLines.filter { (it.startMs to it.text.trim()) in targets }
        return serialize(matched)
    }

    fun formatTime(milliseconds: Long): String {
        val safe = milliseconds.coerceAtLeast(0L)
        return "[%02d:%02d.%03d]".format(
            Locale.US,
            safe / 60_000L,
            (safe / 1_000L) % 60L,
            safe % 1_000L,
        )
    }

    private fun tokenizeLine(text: String): List<String> =
        TOKEN_PATTERN.findAll(text.trim()).map { it.value }.filter { it.isNotEmpty() }.toList()
}
