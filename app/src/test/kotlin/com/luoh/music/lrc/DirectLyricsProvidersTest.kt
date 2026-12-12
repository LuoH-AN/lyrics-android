package com.luoh.music.lrc

import android.net.Uri
import android.util.Base64
import com.luoh.music.lrc.data.lyrics.DirectLyricsRepository
import com.luoh.music.lrc.data.lyrics.DirectLyricsRepository.SourceStatus
import com.luoh.music.lrc.data.lyrics.LyricsHttpFailure
import com.luoh.music.lrc.data.lyrics.LyricsProviderHttpClient
import com.luoh.music.lrc.data.lyrics.LocalizedSongIdentity
import com.luoh.music.lrc.lyrics.LyricParser
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class DirectLyricsProvidersTest {
    private val lyrics = "[00:01.25]Hello world\n[00:03.50]Stay with me"
    private fun song(hash: String, title: String = "Song", artist: String = "Artist", seconds: Int = 200) =
        JSONObject().put("hash", hash).put("songname", title).put("singername", artist).put("duration", seconds)
    private fun candidate(id: String, duration: Long = 200_000, swapped: Boolean = false) =
        JSONObject().put("id", id).put("accesskey", "public-key-$id").put("duration", duration)
            .put("song", if (swapped) "Artist" else "Song").put("singer", if (swapped) "Song" else "Artist")
    private fun songs(vararg items: JSONObject) = JSONObject().put("status", 1)
        .put("data", JSONObject().put("info", JSONArray(items.toList()))).toString()
    private fun candidates(vararg items: JSONObject) = JSONObject().put("status", 200)
        .put("candidates", JSONArray(items.toList())).toString()
    private fun content(text: String = lyrics) = JSONObject().put("content",
        Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP)).toString()
    private fun lrcRecord(title: String = "Song", artist: String = "Artist", seconds: Int = 200,
        synced: String = lyrics, plain: String = "") = JSONObject().put("id", 11).put("trackName", title)
        .put("artistName", artist).put("duration", seconds).put("syncedLyrics", synced).put("plainLyrics", plain)

    private fun emptyReply(host: String?) = if (host == "lrclib.net") "[]" else "{}"

    private fun catalogReply(title: String, artist: String): String = JSONObject().put("results",
        JSONArray().put(JSONObject().put("kind", "song").put("trackName", title).put("artistName", artist)
            .put("collectionName", "Album").put("trackTimeMillis", 200_000))).toString()

    @Test fun aggregationKeepsAMatchAndDistinguishesHttpFailureFromCooldownAndNoMatch() {
        val requests = AtomicInteger()
        val repository = DirectLyricsRepository { url, _ ->
            val host = Uri.parse(url).host
            when (host) {
                "music.163.com" -> { requests.incrementAndGet(); """{"code":429}""" }
                "lrclib.net" -> JSONArray().put(lrcRecord()).toString()
                else -> emptyReply(host)
            }.toByteArray()
        }
        try {
            val first = repository.resolveLyrics("Song", "Artist")
            assertEquals(lyrics, first.lyrics)
            assertEquals(SourceStatus.MATCH, first.sourceOutcomes.single { it.source == "LRCLIB" }.status)
            assertEquals(SourceStatus.NO_MATCH, first.sourceOutcomes.single { it.source == "QQ音乐" }.status)
            val failure = first.sourceOutcomes.single { it.source == "网易云音乐" }
            assertEquals(SourceStatus.HTTP_FAILURE, failure.status)
            assertEquals(429, failure.httpStatus)
            assertTrue(first.toJson().getJSONArray("sourceOutcomes").length() == 4)

            val second = repository.resolveLyrics("Song", "Artist")
            assertEquals(lyrics, second.lyrics)
            assertEquals(SourceStatus.COOLDOWN, second.sourceOutcomes.single { it.source == "网易云音乐" }.status)
            assertEquals(1, requests.get())
        } finally { repository.close() }
    }

    @Test fun emptyAggregationStillReturnsHttpFailureAndTrueMisses() {
        val repository = DirectLyricsRepository { url, _ ->
            val host = Uri.parse(url).host
            if (host == "c.y.qq.com") throw LyricsHttpFailure(502)
            emptyReply(host).toByteArray()
        }
        try {
            val result = repository.resolveLyrics("Song", "Artist")
            assertTrue(result.lyrics.isEmpty())
            assertEquals(SourceStatus.HTTP_FAILURE, result.sourceOutcomes.single { it.source == "QQ音乐" }.status)
            assertEquals(3, result.sourceOutcomes.count { it.status == SourceStatus.NO_MATCH })
        } finally { repository.close() }
    }

    @Test fun aggregationPropagatesCancellationFromAnOptionalProviderRequest() {
        for (cancelled in listOf(CancellationException(), InterruptedException())) {
            val repository = DirectLyricsRepository { url, _ ->
                val host = Uri.parse(url).host
                if (host == "krcs.kugou.com") throw cancelled
                emptyReply(host).toByteArray()
            }
            try {
                assertSame(cancelled, assertThrows(cancelled.javaClass) { repository.resolveLyrics("Song", "Artist") })
            } finally { repository.close() }
        }
    }

    @Test fun localizedRetryPreservesFirstRoundStatusAndUsesConfirmedAlternateTitle() {
        val repository = DirectLyricsRepository { url, _ ->
            val uri = Uri.parse(url)
            when (uri.host) {
                "music.163.com" -> """{"code":405}"""
                "itunes.apple.com" -> catalogReply("別名", "Artist")
                "lrclib.net" -> if (uri.getQueryParameter("track_name") == "別名")
                    JSONArray().put(lrcRecord(title = "別名")).toString() else "[]"
                else -> emptyReply(uri.host)
            }.toByteArray()
        }
        try {
            val result = repository.resolveLyrics("Song", "Artist", "Album", 200_000)
            assertEquals("別名", result.title)
            assertEquals(listOf(SourceStatus.HTTP_FAILURE, SourceStatus.COOLDOWN),
                result.sourceOutcomes.filter { it.source == "网易云音乐" }.map { it.status })
        } finally { repository.close() }
    }

    @Test fun catalogCannotSubstituteTheWrongArtistSubtitleOrUnspecifiedConcert() {
        val candidates = listOf(
            Triple("自愈", "自愈", "穆哲熙"),
            Triple("過家冢 (RPG)", "RPG", "门尼"),
            Triple("念念 (开门北京live版)", "念念 (Live)", "门尼")
        )
        for ((track, title, artist) in candidates) {
            val identity = LocalizedSongIdentity(LyricsProviderHttpClient { _, _ -> catalogReply(title, artist).toByteArray() })
            assertNull(identity.resolve(track, "门尼", "", 200_000))
        }
    }

    @Test fun plainLyricsRemainAvailableWithoutSynchronizedCoverage() {
        val repository = DirectLyricsRepository { url, _ ->
            val host = Uri.parse(url).host
            (if (host == "lrclib.net") JSONArray().put(lrcRecord(synced = "", plain = "Hello world")).toString()
            else emptyReply(host)).toByteArray()
        }
        try {
            val result = repository.resolveLyrics("Song", "Artist")
            assertEquals("Hello world", result.lyrics)
            val document = LyricParser.parse(result.lyrics, result.translatedLyrics, result.wordLyrics)
            assertFalse(document.timed)
            assertTrue(document.lines.all { it.words.isEmpty() })
        } finally { repository.close() }
    }

    @Test fun kugouMatchesRecordingBeforeHashLookupAndPreservesTheOriginalLrc() {
        val calls = mutableListOf<Uri>()
        val repository = DirectLyricsRepository { url, _ ->
            val uri = Uri.parse(url)
            if (uri.host == "krcs.kugou.com") return@DirectLyricsRepository candidates().toByteArray()
            calls.add(uri)
            val response = when (uri.path) {
                "/api/v3/search/song" -> songs(song("wrong", artist = "Someone else"),
                    song("live", title = "Song (Live)"), song("long", seconds = 240), song("right"))
                "/search" -> { assertEquals("right", uri.getQueryParameter("hash")); candidates(candidate("10")) }
                "/download" -> content()
                else -> error("Unexpected request: ${uri.host}${uri.path}")
            }
            response.toByteArray()
        }
        try {
            val result = requireNotNull(repository.rematch("酷狗音乐", "Song", "Artist", "", 200_000, emptySet()))
            assertEquals("酷狗音乐", result.source)
            assertEquals("10", result.recordId)
            assertEquals(lyrics, result.lyrics)
            assertEquals(200_000L, result.durationMs)
            assertEquals("Song", result.title)
            assertEquals("Artist", result.artist)
            assertEquals(listOf("/api/v3/search/song", "/search", "/download"), calls.map { it.path })
            assertTrue(result.wordLyrics.isEmpty())
        } finally { repository.close() }
    }

    @Test fun kugouFallsBackToKeywordAndAcceptsSwappedNamesAndSecondsDuration() {
        val calls = mutableListOf<Uri>()
        val repository = DirectLyricsRepository { url, _ ->
            val uri = Uri.parse(url)
            if (uri.host == "krcs.kugou.com") return@DirectLyricsRepository candidates().toByteArray()
            calls.add(uri)
            when (uri.path) {
                "/api/v3/search/song" -> songs()
                "/search" -> {
                    assertEquals("Song - Artist", uri.getQueryParameter("keyword"))
                    assertEquals("200000", uri.getQueryParameter("duration"))
                    candidates(candidate("swapped", 200, swapped = true))
                }
                "/download" -> content()
                else -> error("Unexpected request")
            }.toByteArray()
        }
        try {
            val result = requireNotNull(repository.rematch("酷狗音乐", "Song", "Artist", "", 200_000, emptySet()))
            assertEquals("Song", result.title)
            assertEquals("Artist", result.artist)
            assertEquals(200_000L, result.durationMs)
            assertEquals(3, calls.size)
        } finally { repository.close() }
    }

    @Test fun kugouRejectsCorruptPlaceholderAndExcludedLyricsAndFindsAnotherVersion() {
        val downloaded = mutableListOf<String>()
        val repository = DirectLyricsRepository { url, _ ->
            val uri = Uri.parse(url)
            if (uri.host == "krcs.kugou.com") return@DirectLyricsRepository candidates().toByteArray()
            when (uri.path) {
                "/api/v3/search/song" -> songs(song("right"))
                "/search" -> candidates(candidate("excluded"), candidate("base64"), candidate("utf8"),
                    candidate("placeholder"), candidate("good"))
                "/download" -> {
                    val id = requireNotNull(uri.getQueryParameter("id")); downloaded.add(id)
                    when (id) {
                        "base64" -> "{\"content\":\"%%%\"}"
                        "utf8" -> "{\"content\":\"/w==\"}"
                        "placeholder" -> content("[00:00.00]纯音乐，请欣赏")
                        "good" -> content()
                        else -> error("Excluded record downloaded")
                    }
                }
                else -> error("Unexpected request")
            }.toByteArray()
        }
        try {
            val result = requireNotNull(repository.rematch("酷狗音乐", "Song", "Artist", "", 200_000, setOf("excluded")))
            assertEquals("good", result.recordId)
            assertEquals(listOf("base64", "utf8", "placeholder", "good"), downloaded)
        } finally { repository.close() }
    }

    @Test fun kugouHashCanOmitNamesButKeywordCannotIdentifyAnUnknownRecording() {
        var hashMode = true
        val nameless = JSONObject().put("id", "nameless").put("accesskey", "public-key").put("duration", 200_000)
        val repository = DirectLyricsRepository { url, _ ->
            val uri = Uri.parse(url)
            if (uri.host == "krcs.kugou.com") return@DirectLyricsRepository candidates().toByteArray()
            when {
                uri.host == "itunes.apple.com" -> "{\"results\":[]}"
                uri.path == "/api/v3/search/song" -> if (hashMode) songs(song("right")) else songs()
                uri.path == "/search" -> candidates(nameless)
                uri.path == "/download" -> { assertTrue(hashMode); content() }
                else -> error("Unexpected request")
            }.toByteArray()
        }
        try {
            assertNotNull(repository.rematch("酷狗音乐", "Song", "Artist", "", 200_000, emptySet()))
            hashMode = false
            assertNull(repository.rematch("酷狗音乐", "Song", "Artist", "", 200_000, emptySet()))
        } finally { repository.close() }
    }

    @Test fun kugouRejectsLyricsFromADifferentDurationEvenWithAValidHash() {
        val repository = DirectLyricsRepository { url, _ ->
            val uri = Uri.parse(url)
            if (uri.host == "krcs.kugou.com") return@DirectLyricsRepository candidates().toByteArray()
            when {
                uri.host == "itunes.apple.com" -> "{\"results\":[]}"
                uri.path == "/api/v3/search/song" -> songs(song("right"))
                uri.path == "/search" -> candidates(candidate("too-long", 240_000))
                else -> error("Wrong-duration lyrics must not be downloaded")
            }.toByteArray()
        }
        try { assertNull(repository.rematch("酷狗音乐", "Song", "Artist", "", 200_000, emptySet())) }
        finally { repository.close() }
    }

    @Test fun lrcLibUsesAlbumFirstThenFallsBackWithoutItAndPrefersSyncedLyrics() {
        val calls = mutableListOf<Uri>()
        val repository = DirectLyricsRepository { url, headers ->
            assertTrue(headers.getValue("User-Agent").contains("lyrics-android"))
            val uri = Uri.parse(url)
            if (uri.host == "krcs.kugou.com") return@DirectLyricsRepository candidates().toByteArray()
            calls.add(uri)
            if (uri.getQueryParameter("album_name") != null) "[]".toByteArray() else
                JSONArray(listOf(lrcRecord(synced = "", plain = "Untimed text"), lrcRecord())).toString().toByteArray()
        }
        try {
            val result = requireNotNull(repository.rematch("LRCLIB", "Song", "Artist", "Album", 200_000, emptySet()))
            assertEquals(lyrics, result.lyrics)
            assertEquals(2, calls.size)
            assertEquals("Album", calls.first().getQueryParameter("album_name"))
            assertNull(calls.last().getQueryParameter("album_name"))
        } finally { repository.close() }
    }

    @Test fun lrcLibCombinedQueryFallbackStillChecksArtistVersionAndDuration() {
        val calls = mutableListOf<Uri>()
        val repository = DirectLyricsRepository { url, _ ->
            val uri = Uri.parse(url)
            if (uri.host == "krcs.kugou.com") return@DirectLyricsRepository candidates().toByteArray()
            calls.add(uri)
            if (uri.getQueryParameter("q") == "Artist Song") JSONArray(listOf(
                lrcRecord(artist = "Someone else"), lrcRecord(title = "Song (Live)"),
                lrcRecord(seconds = 240), lrcRecord())).toString().toByteArray() else "[]".toByteArray()
        }
        try {
            val result = requireNotNull(repository.rematch("LRCLIB", "Song", "Artist", "", 200_000, emptySet()))
            assertEquals(lyrics, result.lyrics)
            assertEquals("Artist", result.artist)
            assertEquals(200_000L, result.durationMs)
            assertEquals("Artist Song", calls.last().getQueryParameter("q"))
        } finally { repository.close() }
    }

    @Test fun providerInjectionCannotBypassTheResponseSizeLimit() {
        val repository = DirectLyricsRepository { _, _ -> ByteArray(2 * 1024 * 1024 + 1) }
        try {
            assertThrows(IllegalArgumentException::class.java) {
                repository.rematch("酷狗音乐", "Song", "Artist", "", 0, emptySet())
            }
        } finally { repository.close() }
    }

    @Test fun normalMultiProviderResolutionIncludesKugouWhenOtherServicesHaveNoLyrics() {
        val repository = DirectLyricsRepository { url, _ ->
            val uri = Uri.parse(url)
            if (uri.host == "krcs.kugou.com") return@DirectLyricsRepository candidates().toByteArray()
            when {
                uri.host == "lrclib.net" -> "[]"
                uri.path == "/api/v3/search/song" -> songs(song("right"))
                uri.host == "lyrics.kugou.com" && uri.path == "/search" -> candidates(candidate("10"))
                uri.host == "lyrics.kugou.com" && uri.path == "/download" -> content()
                else -> "{}"
            }.toByteArray()
        }
        try {
            val result = repository.resolveLyrics("Song", "Artist", expectedDurationMs = 200_000)
            assertEquals("酷狗音乐", result.source)
            assertEquals(lyrics, result.lyrics)
        } finally { repository.close() }
    }

    @Test fun kugouDoesNotDownloadTheSameBrokenCandidateAgainDuringSearchFallbacks() {
        var downloads = 0
        var hashes = 0
        val repository = DirectLyricsRepository { url, _ ->
            val uri = Uri.parse(url)
            if (uri.host == "krcs.kugou.com") return@DirectLyricsRepository candidates().toByteArray()
            when {
                uri.host == "itunes.apple.com" -> "{\"results\":[]}"
                uri.path == "/api/v3/search/song" -> songs(song("right"))
                uri.path == "/search" -> {
                    if (uri.getQueryParameter("hash") != null) hashes++
                    candidates(candidate("broken"))
                }
                uri.path == "/download" -> { downloads++; "{\"content\":\"%%%\"}" }
                else -> error("Unexpected request")
            }.toByteArray()
        }
        try {
            assertNull(repository.rematch("酷狗音乐", "Song", "Artist", "", 200_000, emptySet()))
            assertEquals(1, downloads)
            assertEquals(1, hashes)
        } finally { repository.close() }
    }

    @Test fun anInterruptedLookupStopsBeforeSendingAnotherRequest() {
        val repository = DirectLyricsRepository { _, _ -> error("Cancelled lookup sent a request") }
        try {
            Thread.currentThread().interrupt()
            assertThrows(InterruptedException::class.java) {
                repository.rematch("酷狗音乐", "Song", "Artist", "", 0, emptySet())
            }
        } finally {
            Thread.interrupted()
            repository.close()
        }
    }
}
