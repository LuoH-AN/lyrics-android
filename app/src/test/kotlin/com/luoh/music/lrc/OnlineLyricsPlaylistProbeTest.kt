package com.luoh.music.lrc

import com.luoh.music.lrc.data.lyrics.DirectLyricsRepository.Result
import com.luoh.music.lrc.data.lyrics.KuGouLyricsProvider
import com.luoh.music.lrc.data.lyrics.LrcLibProvider
import com.luoh.music.lrc.data.lyrics.LyricsProviderHttpClient
import com.luoh.music.lrc.data.lyrics.MIN_ACCEPTABLE_SCORE
import com.luoh.music.lrc.data.lyrics.NetEaseLyricsProvider
import com.luoh.music.lrc.data.lyrics.QqMusicLyricsProvider
import com.luoh.music.lrc.data.lyrics.isUsableLyrics
import com.luoh.music.lrc.data.lyrics.qualityRank
import com.luoh.music.lrc.lyrics.LyricParser
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnlineLyricsPlaylistProbeTest {
    @Test fun queryEachPlatform() {
        val reportPath = System.getenv("LYRICS_PLAYLIST_REPORT")
        assumeTrue("Set LYRICS_PLAYLIST_REPORT to run the live playlist probe", !reportPath.isNullOrBlank())
        val playlist = requireNotNull(javaClass.getResourceAsStream("/lyrics-probe-playlist.txt"))
        val titles = playlist.bufferedReader(Charsets.UTF_8).use { it.readLines() }
        val artist = System.getenv("LYRICS_PLAYLIST_ARTIST").orEmpty()
        OnlineLyricsPlaylistProbe.run(titles, File(requireNotNull(reportPath)), artist)
    }
}

internal object OnlineLyricsPlaylistProbe {
    private class Source(val name: String, val query: (String, String, (Result) -> Unit) -> Result?)

    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size in 2..3) { "Pass the playlist text file, the report CSV path, and optionally an artist" }
        run(File(args[0]).readLines(Charsets.UTF_8), File(args[1]), args.getOrNull(2).orEmpty())
    }

    fun run(playlist: List<String>, report: File, artist: String) {
        val titles = playlist.map(String::trim).filter(String::isNotEmpty)
        require(titles.isNotEmpty()) { "Playlist is empty" }
        val searchArtist = artist.trim()
        val http = LyricsProviderHttpClient(null)
        val qq = QqMusicLyricsProvider(http)
        val netEase = NetEaseLyricsProvider(http)
        val kuGou = KuGouLyricsProvider(http)
        val lrcLib = LrcLibProvider(http)
        val sources = listOf(
            Source(QqMusicLyricsProvider.SOURCE) { title, singer, candidate ->
                qq.query(title, singer, includeLyrics = true, onCandidate = candidate)
            },
            Source(NetEaseLyricsProvider.SOURCE) { title, singer, candidate ->
                netEase.query(title, singer, includeLyrics = true, onCandidate = candidate)
            },
            Source(KuGouLyricsProvider.SOURCE) { title, singer, candidate -> kuGou.query(title, singer, 0L, candidate) },
            Source(LrcLibProvider.SOURCE) { title, singer, _ -> lrcLib.query(title, singer, 0L) },
        )

        val executor = Executors.newFixedThreadPool(sources.size)
        val results = try {
            executor.invokeAll(sources.map { source ->
                Callable {
                    titles.mapIndexed { index, title ->
                        val row = lookup(title, searchArtist, source)
                        if ((index + 1) % 6 == 0 || index == titles.lastIndex) {
                            println("${source.name} ${index + 1}/${titles.size}")
                        }
                        row
                    }
                }
            }).map { it.get() }
        } finally {
            executor.shutdownNow()
        }

        report.absoluteFile.parentFile?.mkdirs()
        report.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.appendLine("歌名,查询歌手,平台,状态,返回歌名,返回歌手,时长毫秒,歌词形式,歌词行数,逐字行数,译文行数,匹配分,耗时毫秒,查询错误")
            for (index in titles.indices) {
                results.forEach { rows -> writer.appendLine(rows[index].joinToString(",", transform = ::csvField)) }
            }
        }
    }

    private fun lookup(title: String, artist: String, source: Source): List<String> {
        val startedAt = System.nanoTime()
        val candidates = mutableListOf<Result>()
        fun collect(candidate: Result) {
            if (candidate.score >= MIN_ACCEPTABLE_SCORE && isUsableLyrics(candidate.lyrics)) candidates += candidate
        }
        val attempt = runCatching { source.query(title, artist, ::collect) }
        attempt.getOrNull()?.let(::collect)
        val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
        val error = attempt.exceptionOrNull()?.let(::describeError).orEmpty()
        val best = candidates.maxByOrNull(::qualityRank)
        if (best == null) {
            val status = if (error.isEmpty()) "未找到" else "请求失败"
            return listOf(title, artist, source.name, status, "", "", "", "", "", "", "", "", elapsed.toString(), error)
        }

        val document = LyricParser.parse(best.lyrics, best.translatedLyrics, best.wordLyrics)
        val wordLines = document.lines.count { it.words.isNotEmpty() }
        val translatedLines = document.lines.count { it.translation.isNotBlank() }
        val timing = when {
            document.lines.isEmpty() -> "无可解析正文"
            wordLines > 0 -> "逐字"
            document.timed -> "逐行"
            else -> "无时间轴"
        }
        return listOf(
            title, artist, source.name, "有候选", best.title, best.artist,
            best.durationMs.takeIf { it > 0 }?.toString().orEmpty(), timing,
            document.lines.size.toString(), wordLines.toString(), translatedLines.toString(),
            best.score.toString(), elapsed.toString(), error,
        )
    }

    private fun describeError(error: Throwable): String {
        val message = error.message.orEmpty()
        val detail = message.takeIf { error is IOException || it.startsWith("HTTP ") || it.startsWith("Provider ") }
        return listOfNotNull(error.javaClass.simpleName, detail?.lineSequence()?.firstOrNull()?.take(160)).joinToString(" ")
    }

    private fun csvField(value: String): String = "\"${value.replace("\"", "\"\"")}\""
}
