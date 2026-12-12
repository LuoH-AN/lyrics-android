package com.luoh.music.lrc

import com.luoh.music.lrc.data.lyrics.MIN_ACCEPTABLE_SCORE
import com.luoh.music.lrc.data.lyrics.matchScore
import com.luoh.music.lrc.data.lyrics.platformMatchScore
import com.luoh.music.lrc.data.lyrics.searchPlans
import com.luoh.music.lrc.data.lyrics.versionTags
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class ChineseLyricsSearchTest {
    @Test fun broadenedSearchStillRejectsAnIsolatedSubtitleAndWrongArtist() {
        val track = "過家冢 (RPG)"
        assertTrue(searchPlans(track, "门尼").any { it.track == "過家冢" && !it.includesArtist })
        assertTrue(platformMatchScore(track, "", "RPG", "SEKAI NO OWARI") < MIN_ACCEPTABLE_SCORE)
        assertTrue(platformMatchScore(track, "门尼", "RPG", "门尼", 200_000, 200_000) < MIN_ACCEPTABLE_SCORE)
        assertTrue(platformMatchScore("自愈", "门尼", "自愈", "穆哲熙", 200_000, 200_000) < MIN_ACCEPTABLE_SCORE)
        assertTrue(platformMatchScore(track, "门尼", track, "", 200_000, 200_000) < MIN_ACCEPTABLE_SCORE)
        assertTrue(platformMatchScore(track, "门尼", "过家冢", "門尼 - Topic") >= MIN_ACCEPTABLE_SCORE)
    }

    @Test fun studioSearchRejectsExplicitLiveDjAndRemixEvenAtTheSameDuration() {
        for (title in listOf("六年 (Live)", "六年 (DJ Kaze岚版)", "六年 - Remix")) {
            assertEquals(title, 0, platformMatchScore("六年", "门尼", title, "门尼", 200_000, 200_000))
        }
    }

    @Test fun aSpecificConcertRequiresItsDetailsEvenAtTheSameDuration() {
        val track = "念念 (开门北京live版)"
        for (title in listOf("念念", "念念 (Live)", "念念 (2025「开门」巡演上海站live)")) {
            assertEquals(title, 0, platformMatchScore(track, "门尼", title, "门尼", 154_000, 154_000))
        }
        assertTrue(platformMatchScore(track, "门尼", "念念 (2025「开门」巡演北京站live)", "門尼",
            154_000, 154_000) >= MIN_ACCEPTABLE_SCORE)
    }

    private fun queries(track: String, artist: String): List<String> =
        searchPlans(track, artist).map { it.query }

    @Test fun traditionalAndSimplifiedTitlesAndArtistsAreQueriedBeforeTitleOnlyFallbacks() {
        for ((title, singer) in listOf("愛與夢" to "陳奕迅", "爱与梦" to "陈奕迅")) {
            val plans = queries(title, singer)
            assertEquals("$title $singer", plans.first())
            assertTrue(plans.containsAll(listOf("愛與夢 陳奕迅", "爱与梦 陈奕迅", "愛與夢", "爱与梦")))
            assertTrue(plans.indexOf("爱与梦 陈奕迅") < plans.indexOf("爱与梦"))
            assertTrue(plans.indexOf("愛與夢 陳奕迅") < plans.indexOf("愛與夢"))
            assertEquals(plans.size, plans.distinct().size)
        }
    }

    @Test fun bracketsMixedScriptsAndMissingArtistsRemainSearchableWithoutDuplicateRequests() {
        val plans = queries("愛與夢（现场版）", "陈奕迅")
        assertEquals("愛與夢（现场版） 陈奕迅", plans.first())
        assertTrue(plans.containsAll(listOf("爱与梦（现场版） 陈奕迅", "愛與夢（現場版） 陳奕迅",
            "爱与梦 陈奕迅", "愛與夢 陳奕迅")))
        assertEquals(listOf("爱与梦", "愛與夢"), queries("爱与梦", ""))
        assertEquals(listOf("Song Artist", "Song"), queries("Song", "Artist"))
        assertTrue(queries("", "Artist").isEmpty())
    }

    @Test fun shortTitlesAndArtistsMatchAcrossScriptsWithoutDurationAndStillRejectWrongSongs() {
        assertEquals(100, matchScore("愛夢", "陳奕迅", "爱梦", "陈奕迅"))
        assertEquals(100, matchScore("爱梦", "陈奕迅", "愛夢", "陳奕迅"))
        assertEquals(0, matchScore("愛夢", "陳奕迅", "爱梦", "王菲"))
        assertEquals(20, matchScore("愛夢", "陳奕迅", "晴天", "陈奕迅"))
        assertEquals(versionTags("歌（现场版）"), versionTags("歌（現場版）"))
        assertNotEquals(versionTags("歌"), versionTags("歌（現場版）"))
        assertEquals(setOf("instrumental"), versionTags("歌（純音楽）"))
        assertEquals(setOf("instrumental"), versionTags("歌（純音樂）"))
    }

    @Test fun concurrentProvidersKeepBothScriptQueriesStable() {
        val workers = Executors.newFixedThreadPool(6)
        try {
            val jobs = List(24) { Callable { queries("愛與夢", "陳奕迅") } }
            workers.invokeAll(jobs).forEach { result ->
                assertTrue(result.get().containsAll(listOf("愛與夢 陳奕迅", "爱与梦 陈奕迅")))
            }
        } finally { workers.shutdownNow() }
    }
}
