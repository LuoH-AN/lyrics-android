package com.luoh.music.lrc.data.lyrics

import android.os.SystemClock
import android.util.Log
import com.luoh.music.lrc.diagnostics.UsageAnalytics
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit

/**
 * Resolves lyrics directly from public music services. No request is routed through
 * a Lobsta/Tcrrry-owned server. MediaSession artwork remains the preferred cover;
 * QQ Music and NetEase artwork are only used when the player did not publish one.
 */
class DirectLyricsRepository(fetchBytes: ((String, Map<String, String>) -> ByteArray)? = null) {
    enum class SourceStatus { MATCH, NO_MATCH, HTTP_FAILURE, COOLDOWN, TIMEOUT, ERROR }

    data class SourceOutcome(val source: String, val status: SourceStatus, val httpStatus: Int? = null)

    data class Result(
        val lyrics: String = "",
        val translatedLyrics: String = "",
        val wordLyrics: String = "",
        val durationMs: Long = 0L,
        val cover: String = "",
        val source: String = "",
        val recordId: String = "",
        val title: String = "",
        val artist: String = "",
        val score: Int = 0,
        val alternatives: List<Result> = emptyList(),
        val sourceOutcomes: List<SourceOutcome> = emptyList()
    ) {
        private fun candidateJson(): JSONObject = JSONObject()
            .put("lyrics", lyrics)
            .put("translatedLyrics", translatedLyrics)
            .put("wordLyrics", wordLyrics)
            .put("duration", durationMs)
            .put("cover", cover)
            .put("source", source)
            .put("recordId", recordId)
            .put("title", title)
            .put("artist", artist)
            .put("matchScore", score)

        /** The matching engine needs the primary candidate in its list; persistent caches do not. */
        fun toJson(includePrimary: Boolean = true): JSONObject = candidateJson().put(
            "alternatives",
            JSONArray().apply {
                if (includePrimary) put(candidateJson())
                alternatives.forEach { put(it.candidateJson()) }
            }
        ).apply {
            if (includePrimary && sourceOutcomes.isNotEmpty()) put("sourceOutcomes", JSONArray().apply {
                sourceOutcomes.forEach { outcome ->
                    put(JSONObject().put("source", outcome.source).put("status", outcome.status.name)
                        .put("httpStatus", outcome.httpStatus))
                }
            })
        }
    }

    private data class SourceAttempt(val outcome: SourceOutcome, val candidate: Result? = null)

    private val http = LyricsProviderHttpClient(fetchBytes)
    private val lrcLib = LrcLibProvider(http)
    private val kuGou = KuGouLyricsProvider(http)
    private val qqMusic = QqMusicLyricsProvider(http)
    private val netEase = NetEaseLyricsProvider(http)
    private val localizedIdentity = LocalizedSongIdentity(http)

    fun rematch(
        source: String,
        track: String,
        artist: String,
        album: String,
        durationMs: Long,
        excluded: Set<String>
    ): Result? {
        val excludedRecords = excluded.toSet()
        fun query(title: String, singer: String): Result? = when (source) {
            QqMusicLyricsProvider.SOURCE -> qqMusic.query(title, singer, true, durationMs, excludedRecords = excludedRecords)
            NetEaseLyricsProvider.SOURCE -> netEase.query(title, singer, true, durationMs, excludedRecords = excludedRecords)
            LrcLibProvider.SOURCE -> lrcLib.query(title, singer, durationMs, album, excludedRecords)
            KuGouLyricsProvider.SOURCE -> kuGou.query(title, singer, durationMs, excludedRecords = excludedRecords)
            else -> null
        }

        val direct = query(track, artist)
        if (direct != null && direct.score >= MIN_ACCEPTABLE_SCORE) return direct
        val identity = localizedIdentity.resolve(track, artist, album, durationMs) ?: return null
        return query(identity.track, identity.artist)?.takeIf { it.score >= MIN_ACCEPTABLE_SCORE }
    }

    private val executor = Executors.newFixedThreadPool(8) { runnable ->
        Thread(runnable, "direct-lyrics").apply { isDaemon = true }
    }

    fun resolveLyrics(
        track: String,
        artist: String,
        album: String = "",
        expectedDurationMs: Long = 0L,
        onPartial: (Result) -> Unit = {}
    ): Result {
        val startedAt = SystemClock.elapsedRealtime()
        return try {
            val result = resolveLyricsFromProviders(track, artist, album, expectedDurationMs, onPartial)
            val status = when {
                isUsableLyrics(result.lyrics) -> UsageAnalytics.Result.SUCCESS
                result.sourceOutcomes.any { it.status != SourceStatus.NO_MATCH } -> UsageAnalytics.Result.ERROR
                else -> UsageAnalytics.Result.NOT_FOUND
            }
            UsageAnalytics.lyricsLookup(result.source, status, SystemClock.elapsedRealtime() - startedAt)
            result
        } catch (error: Exception) {
            UsageAnalytics.lyricsLookup("",
                if (error is InterruptedException || error is CancellationException || Thread.currentThread().isInterrupted)
                    UsageAnalytics.Result.CANCELLED else UsageAnalytics.Result.ERROR,
                SystemClock.elapsedRealtime() - startedAt, UsageAnalytics.failure(error))
            throw error
        }
    }

    private fun resolveLyricsFromProviders(
        track: String,
        artist: String,
        album: String,
        expectedDurationMs: Long,
        onPartial: (Result) -> Unit
    ): Result {
        val direct = resolveFromProviders(track, artist, expectedDurationMs, album = album, onPartial = onPartial)
        val current = (listOf(direct) + direct.alternatives).filter { isUsableLyrics(it.lyrics) }
        val best = current.maxByOrNull(::qualityRank)
        // Skip the external iTunes identity bridge when we already have a complete, high-confidence lyric.
        val needsIdentityFallback = best == null || best.score < EXACT_MATCH_SCORE || needsEnrichment(best)
        if (!needsIdentityFallback) return direct
        if (current.isNotEmpty()) onPartial(direct)

        val identity = try {
            localizedIdentity.resolve(track, artist, album, expectedDurationMs)
        } catch (error: Exception) {
            error.rethrowCancellation()
            Log.w(
                LOG_TAG,
                "Lyrics identity bridge failed for ${track.take(48)}: " +
                    "${error.javaClass.simpleName}: ${error.message.orEmpty().take(80)}"
            )
            null
        } ?: return direct
        if (normalize(identity.track) == normalize(track) &&
            normalize(identity.artist) == normalize(artist)
        ) return direct

        Log.i(
            LOG_TAG,
            "Lyrics identity bridge ${track.take(40)} / ${artist.take(32)} -> " +
                "${identity.track.take(40)} / ${identity.artist.take(32)}"
        )
        val retrySources = LYRIC_SOURCES.filter { source ->
            current.none { it.source == source } || current.any { it.source == source && needsEnrichment(it) }
        }.toSet()
        val retried = resolveFromProviders(identity.track, identity.artist, expectedDurationMs, retrySources, album)
        val combined = (current + retried + retried.alternatives)
            .filter { isUsableLyrics(it.lyrics) }
            .sortedByDescending(::qualityRank).distinctBy { it.source }
        val mergedOutcomes = LinkedHashMap<String, SourceOutcome>().apply {
            direct.sourceOutcomes.forEach { put(it.source, it) }
            retried.sourceOutcomes.forEach { put(it.source, it) }
        }.values.toList()
        return (combined.firstOrNull() ?: Result()).copy(
            alternatives = combined.drop(1).map { it.copy(alternatives = emptyList()) },
            sourceOutcomes = mergedOutcomes
        )
    }

    private fun resolveFromProviders(
        track: String,
        artist: String,
        expectedDurationMs: Long,
        sources: Set<String> = LYRIC_SOURCES,
        album: String = "",
        onPartial: (Result) -> Unit = {}
    ): Result {
        val available = ConcurrentHashMap<String, Result>()
        val remember: (Result) -> Unit = { result ->
            if (result.score >= MIN_ACCEPTABLE_SCORE && isUsableLyrics(result.lyrics)) {
                available.compute(result.source) { _, previous ->
                    if (previous == null || qualityRank(result) > qualityRank(previous)) result else previous
                }
            }
        }
        val queries = linkedMapOf<String, () -> Result?>(
            LrcLibProvider.SOURCE to { lrcLib.query(track, artist, expectedDurationMs, album) },
            QqMusicLyricsProvider.SOURCE to { qqMusic.query(track, artist, true, expectedDurationMs, remember) },
            NetEaseLyricsProvider.SOURCE to { netEase.query(track, artist, true, expectedDurationMs, remember) },
            KuGouLyricsProvider.SOURCE to { kuGou.query(track, artist, expectedDurationMs, remember) }
        ).filterKeys { it in sources }
        if (queries.isEmpty() || executor.isShutdown) return Result()
        val completion = ExecutorCompletionService<SourceAttempt>(executor)
        val futures = mutableListOf<Future<SourceAttempt>>()
        val candidates = mutableListOf<Result>()
        val outcomes = mutableMapOf<String, SourceOutcome>()
        var firstCandidateAt = 0L
        var completeCandidateAt = 0L
        var bestSoFar: Result? = null

        try {
            queries.forEach { (source, query) ->
                try {
                    futures += completion.submit(Callable { querySource(source, track, query) })
                } catch (_: RejectedExecutionException) {
                    outcomes[source] = SourceOutcome(source, SourceStatus.ERROR)
                }
            }
            if (futures.isEmpty()) {
                return Result(sourceOutcomes = queries.keys.map { source ->
                    outcomes[source] ?: SourceOutcome(source, SourceStatus.ERROR)
                })
            }
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(LYRICS_DEADLINE_MS)
            while (outcomes.size < futures.size) {
                val candidateDeadline = when {
                    completeCandidateAt != 0L -> minOf(
                        deadline,
                        completeCandidateAt + TimeUnit.MILLISECONDS.toNanos(COMPLETE_MATCH_GRACE_MS)
                    )
                    firstCandidateAt != 0L -> minOf(
                        deadline,
                        firstCandidateAt + TimeUnit.MILLISECONDS.toNanos(SOURCE_GRACE_MS)
                    )
                    else -> deadline
                }
                val remaining = candidateDeadline - System.nanoTime()
                if (remaining <= 0L) break
                val future = completion.poll(remaining, TimeUnit.NANOSECONDS) ?: break
                val attempt = future.awaitResult()
                outcomes[attempt.outcome.source] = attempt.outcome
                attempt.candidate?.let { candidate ->
                    candidates += candidate
                    val now = System.nanoTime()
                    if (firstCandidateAt == 0L) firstCandidateAt = now
                    if (bestSoFar == null || qualityRank(candidate) > qualityRank(bestSoFar!!)) {
                        bestSoFar = candidate
                        if (candidate.score >= EXACT_MATCH_SCORE && !needsEnrichment(candidate) && completeCandidateAt == 0L) {
                            completeCandidateAt = now
                        }
                        if (outcomes.size < futures.size) {
                            val rankedSoFar = candidates.sortedByDescending(::qualityRank).distinctBy { it.source }
                            onPartial(rankedSoFar.first().copy(alternatives = rankedSoFar.drop(1)))
                        }
                    }
                }
            }
        } finally {
            futures.forEach { it.cancel(true) }
        }
        val ranked = (candidates + available.values.toList())
            .sortedByDescending(::qualityRank)
            .distinctBy { it.source }
        val matchedSources = ranked.map { it.source }.toSet()
        return (ranked.firstOrNull() ?: Result()).copy(
            alternatives = ranked.drop(1),
            sourceOutcomes = queries.keys.map { source ->
                outcomes[source] ?: if (source in matchedSources) {
                    SourceOutcome(source, SourceStatus.MATCH)
                } else {
                    SourceOutcome(source, SourceStatus.TIMEOUT)
                }
            }
        )
    }

    fun resolveCover(track: String, artist: String): String {
        val completion = ExecutorCompletionService<Result?>(executor)
        val futures = listOfNotNull(
            runCatching {
                completion.submit(Callable { qqMusic.query(track, artist, includeLyrics = false) })
            }.getOrNull(),
            runCatching {
                completion.submit(Callable { netEase.query(track, artist, includeLyrics = false) })
            }.getOrNull()
        )
        if (futures.isEmpty()) return ""
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(COVER_DEADLINE_MS)
        var best: Result? = null

        try {
            repeat(futures.size) {
                val remaining = deadline - System.nanoTime()
                if (remaining <= 0L) return@repeat
                val future = completion.poll(remaining, TimeUnit.NANOSECONDS) ?: return@repeat
                val candidate = runCatching { future.awaitResult() }.onFailure { it.rethrowCancellation() }.getOrNull()
                    ?.takeIf { it.cover.isNotBlank() && it.score >= MIN_ACCEPTABLE_SCORE }
                if (candidate != null && (best == null || candidate.score > best!!.score)) {
                    best = candidate
                }
                if (candidate != null && candidate.score >= EXACT_MATCH_SCORE) {
                    return candidate.cover
                }
            }
        } finally {
            futures.forEach { it.cancel(true) }
        }
        return best?.cover.orEmpty()
    }

    fun close() {
        executor.shutdownNow()
    }

    private fun <T> Future<T>.awaitResult(): T = try {
        get()
    } catch (error: ExecutionException) {
        throw error.cause ?: error
    }

    private fun querySource(source: String, track: String, block: () -> Result?): SourceAttempt {
        val startedAt = SystemClock.elapsedRealtime()
        return try {
            val result = block()?.takeIf { isUsableLyrics(it.lyrics) && it.score >= MIN_ACCEPTABLE_SCORE }
            UsageAnalytics.lyricsResult(source,
                if (result != null) UsageAnalytics.Result.SUCCESS else UsageAnalytics.Result.NOT_FOUND,
                SystemClock.elapsedRealtime() - startedAt)
            Log.d(
                LOG_TAG,
                "Lyrics provider=$source track=${track.take(48)} " +
                    "candidate=${result != null} score=${result?.score ?: 0}"
            )
            SourceAttempt(SourceOutcome(source, if (result != null) SourceStatus.MATCH else SourceStatus.NO_MATCH), result)
        } catch (error: Exception) {
            error.rethrowCancellation()
            UsageAnalytics.lyricsResult(source, UsageAnalytics.Result.ERROR, SystemClock.elapsedRealtime() - startedAt,
                UsageAnalytics.failure(error))
            Log.w(
                LOG_TAG,
                "Lyrics provider=$source track=${track.take(48)} failed: " +
                    "${error.javaClass.simpleName}: ${error.message.orEmpty().take(80)}"
            )
            val outcome = when (error) {
                is LyricsHttpFailure -> SourceOutcome(source, SourceStatus.HTTP_FAILURE, error.status)
                is LyricsProviderCooldown -> SourceOutcome(source, SourceStatus.COOLDOWN)
                else -> SourceOutcome(source, SourceStatus.ERROR)
            }
            SourceAttempt(outcome)
        }
    }

    private companion object {
        val LYRIC_SOURCES = setOf(
            NetEaseLyricsProvider.SOURCE, QqMusicLyricsProvider.SOURCE, LrcLibProvider.SOURCE, KuGouLyricsProvider.SOURCE
        )
        const val LOG_TAG = "DesktopLyrics"
        const val LYRICS_DEADLINE_MS = 6_000L
        const val SOURCE_GRACE_MS = 1_500L
        const val COMPLETE_MATCH_GRACE_MS = 650L
        const val COVER_DEADLINE_MS = 4_500L
    }
}
