package com.luoh.music.lrc.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

object UpdateChecker {
    const val REPO_URL = "https://github.com/LuoH-AN/lyrics-android"
    const val ISSUES_NEW_URL = "https://github.com/LuoH-AN/lyrics-android/issues/new"
    const val RELEASES_LATEST_URL = "https://github.com/LuoH-AN/lyrics-android/releases/latest"
    const val NIGHTLY_BUILDS_URL = "https://github.com/LuoH-AN/lyrics-android/releases/tag/nightly"
    private const val LATEST_API_URL =
        "https://api.github.com/repos/LuoH-AN/lyrics-android/releases/latest"
    private const val NIGHTLY_API_URL =
        "https://api.github.com/repos/LuoH-AN/lyrics-android/releases/tags/nightly"

    /** GitHub 返回 404 表示仓库还没有发布任何 Release。 */
    class NoReleaseException : Exception()

    data class Release(
        val tag: String,
        val version: String,
        val pageUrl: String,
        val summary: String,
        val nightly: Boolean = false,
        val publishedAtMs: Long = 0L,
    )

    suspend fun fetchLatest(currentVersion: String): Result<Release> = fetchRelease(LATEST_API_URL, currentVersion, nightly = false)

    suspend fun fetchLatestNightly(currentVersion: String): Result<Release> = fetchRelease(NIGHTLY_API_URL, currentVersion, nightly = true)

    suspend fun fetchLatestFor(currentVersion: String): Result<Release> =
        if (isNightly(currentVersion)) fetchLatestNightly(currentVersion) else fetchLatest(currentVersion)

    private suspend fun fetchRelease(apiUrl: String, currentVersion: String, nightly: Boolean): Result<Release> = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Desktop-Lyrics-Android/$currentVersion")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            }
            try {
                // 404 = 仓库还没有任何 Release，单独区分出来给用户友好提示
                if (connection.responseCode == 404) throw NoReleaseException()
                if (connection.responseCode !in 200..299) {
                    error("GitHub returned HTTP ${connection.responseCode}")
                }
                val payload = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseReleaseJson(payload, nightly)
            } finally {
                connection.disconnect()
            }
        }.onFailure { if (it is CancellationException) throw it }
    }

    internal fun parseReleaseJson(payload: String, nightly: Boolean): Release {
        val json = JSONObject(payload)
        val tag = json.optString("tag_name").trim()
        val htmlUrl = json.optString("html_url")
        val fallbackUrl = if (nightly) NIGHTLY_BUILDS_URL else RELEASES_LATEST_URL
        val pageUrl = htmlUrl.takeIf {
            it.startsWith("https://github.com/LuoH-AN/lyrics-android/releases/")
        } ?: fallbackUrl
        val publishedAtMs = parseIsoInstantMs(json.optString("published_at").ifBlank { json.optString("created_at") })
        val summary = summarize(json.optString("body"))
        if (nightly) {
            val assets = json.optJSONArray("assets") ?: JSONArray()
            val assetNames = (0 until assets.length()).mapNotNull { i ->
                assets.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }
            }
            val commit = extractNightlyCommit(
                targetCommitish = json.optString("target_commitish"),
                releaseName = json.optString("name"),
                assetNames = assetNames,
            ) ?: error("Nightly commit is missing")
            return Release(
                tag = tag.ifBlank { "nightly" },
                version = commit,
                pageUrl = pageUrl,
                summary = summary,
                nightly = true,
                publishedAtMs = publishedAtMs,
            )
        }
        val version = stableVersion(tag) ?: error("Release version is invalid")
        return Release(
            tag = tag.ifBlank { "v$version" },
            version = version,
            pageUrl = pageUrl,
            summary = summary,
            nightly = false,
            publishedAtMs = publishedAtMs,
        )
    }

    fun isUpdateAvailable(remote: Release, currentVersion: String, installedAtMs: Long = 0L): Boolean {
        if (!remote.nightly) {
            return isNewer(remote.version, currentVersion)
        }
        val currentCommit = nightlyCommit(currentVersion) ?: return false
        val remoteCommit = nightlyCommit(remote.version) ?: return false
        if (currentCommit == remoteCommit) return false
        // Avoid prompting users on a newer feature-branch Nightly to downgrade to an older main Nightly.
        if (remote.publishedAtMs > 0L && installedAtMs > 0L && remote.publishedAtMs <= installedAtMs) {
            return false
        }
        return true
    }

    fun isNewer(remote: String, current: String): Boolean {
        val left = comparisonParts(remote) ?: return false
        val right = comparisonParts(current) ?: return false
        val length = maxOf(left.size, right.size)
        repeat(length) { index ->
            val comparison = left.getOrElse(index) { 0 }.compareTo(right.getOrElse(index) { 0 })
            if (comparison != 0) return comparison > 0
        }
        return false
    }

    fun stableVersion(value: String): String? = versionParts(value)?.joinToString(".")

    fun nightlyCommit(value: String): String? {
        val trimmed = value.trim()
        if (!Regex("^[0-9a-fA-F]{7,40}$").matches(trimmed)) return null
        return trimmed.take(7).lowercase()
    }

    fun isNightly(value: String): Boolean = stableVersion(value) == null && nightlyCommit(value) != null

    internal fun extractNightlyCommit(
        targetCommitish: String,
        releaseName: String,
        assetNames: List<String>,
    ): String? {
        nightlyCommit(targetCommitish)?.let { return it }
        Regex("lyrics-android-nightly-([0-9a-fA-F]{7,40})").find(assetNames.joinToString(" "))
            ?.groupValues?.getOrNull(1)?.let { nightlyCommit(it) }?.let { return it }
        Regex("\\b([0-9a-fA-F]{7,40})\\b").find(releaseName)
            ?.groupValues?.getOrNull(1)?.let { nightlyCommit(it) }?.let { return it }
        return null
    }

    internal fun parseIsoInstantMs(iso: String): Long =
        runCatching { if (iso.isBlank()) 0L else Instant.parse(iso.trim()).toEpochMilli() }.getOrDefault(0L)

    private fun comparisonParts(value: String): List<Int>? {
        val parts = versionParts(value) ?: return null
        // 1.4.31 是 1.4.3 的补丁版，发布顺序介于 1.4.3 和 1.4.4 之间。
        return if (parts == listOf(1, 4, 31)) listOf(1, 4, 3, 1) else parts
    }

    private fun versionParts(value: String): List<Int>? {
        val match = Regex("^[vV]?(\\d+)\\.(\\d+)\\.(\\d+)(?:-[0-9A-Za-z.-]+)?$")
            .matchEntire(value.trim()) ?: return null
        return (1..3).map { match.groupValues[it].toIntOrNull() ?: return null }
    }

    private fun summarize(markdown: String): String {
        val text = markdown.lineSequence()
            .map { it.trim().replace(Regex("^[#>*+\\-\\s]+"), "") }
            .filter { it.isNotBlank() }
            .take(3)
            .joinToString(" · ")
            .replace(Regex("[`*_\\[\\]]"), "")
            .take(180)
        return text
    }
}
