package com.luoh.music.lrc.data.lyrics

import java.util.Locale

/**
 * Shifts all LRC line timestamps and canonical word-timed markers by [offsetMs].
 * Follows the same sign convention as `[offset:]` and LyricSyncText:
 * positive values shift lyrics earlier (timestamps decrease), negative values shift later.
 */
internal object LyricTimestampShifter {
    private val TIME_TAG = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")
    private val WORD_LINE = Regex("^\\[(\\d+),(\\d+)](.*)$")
    private val WORD_MARKER = Regex("\\((\\d+),(\\d+)(?:,\\d+)?\\)")

    data class Result(val text: String, val shiftedCount: Int)

    fun shiftLrc(raw: String, offsetMs: Int): Result {
        if (offsetMs == 0 || raw.isEmpty()) return Result(raw, 0)
        var count = 0
        val shifted = TIME_TAG.replace(raw) { match ->
            count++
            val minutes = match.groupValues[1].toLong()
            val seconds = match.groupValues[2].toLong()
            val fraction = match.groupValues[3]
            val millis = if (fraction.isEmpty()) 0L else fraction.padEnd(3, '0').take(3).toLong()
            val total = minutes * 60_000L + seconds * 1_000L + millis
            val updated = (total - offsetMs.toLong()).coerceAtLeast(0L)
            formatTime(updated)
        }
        return Result(shifted, count)
    }

    fun shiftWordLyrics(raw: String, offsetMs: Int): String {
        if (offsetMs == 0 || raw.isBlank()) return raw
        return raw.lineSequence().joinToString("\n") { row ->
            val match = WORD_LINE.matchEntire(row.trim()) ?: return@joinToString row
            val start = match.groupValues[1].toLongOrNull() ?: return@joinToString row
            val duration = match.groupValues[2].toLongOrNull() ?: return@joinToString row
            val body = match.groupValues[3]
            val newStart = (start - offsetMs.toLong()).coerceAtLeast(0L)
            val shiftedBody = WORD_MARKER.replace(body) { wordMatch ->
                val wordStart = wordMatch.groupValues[1].toLongOrNull() ?: return@replace wordMatch.value
                val wordDuration = wordMatch.groupValues[2].toLongOrNull() ?: return@replace wordMatch.value
                val updatedWordStart = (wordStart - offsetMs.toLong()).coerceAtLeast(0L)
                "($updatedWordStart,$wordDuration)"
            }
            "[$newStart,$duration]$shiftedBody"
        }
    }

    private fun formatTime(milliseconds: Long): String = "[%02d:%02d.%03d]".format(
        Locale.US,
        milliseconds / 60_000L,
        (milliseconds / 1_000L) % 60L,
        milliseconds % 1_000L,
    )
}
