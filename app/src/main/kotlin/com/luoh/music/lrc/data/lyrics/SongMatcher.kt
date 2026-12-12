package com.luoh.music.lrc.data.lyrics

import android.icu.text.Transliterator
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

internal const val MIN_ACCEPTABLE_SCORE = 50
internal const val EXACT_MATCH_SCORE = 95
private const val MAX_DURATION_DELTA_MS = 8_000L
private const val CLOSE_DURATION_DELTA_MS = 3_000L

// Providers run concurrently; ICU transliterators must not be shared across threads.
private val toSimplified = ThreadLocal.withInitial { Transliterator.getInstance("Hant-Hans") }
private val toTraditional = ThreadLocal.withInitial { Transliterator.getInstance("Hans-Hant") }

private fun simplifiedChinese(value: String): String = toSimplified.get()!!.transliterate(value)
private fun traditionalChinese(value: String): String = toTraditional.get()!!.transliterate(value)

private val latinTransliterator = ThreadLocal.withInitial {
    Transliterator.getInstance("Any-Latin; NFD; [:Nonspacing Mark:] Remove; NFC")
}

internal data class JsonMatch(val value: JSONObject, val score: Int)
internal data class SearchPlan(val track: String, val artist: String, val query: String, val includesArtist: Boolean)

internal fun firstJsonMatch(
    array: JSONArray,
    track: String,
    artist: String,
    expectedDurationMs: Long = 0L,
    candidateDurationMs: (JSONObject) -> Long = { 0L },
    isUsable: (JSONObject) -> Boolean = { true },
    fields: (JSONObject) -> Triple<String, String, JSONObject>
): JsonMatch? {
    var best: JSONObject? = null
    var bestScore = Int.MIN_VALUE
    for (index in 0 until array.length()) {
        val item = array.optJSONObject(index) ?: continue
        if (!isUsable(item)) continue
        val (title, singer, value) = fields(item)
        val score = platformMatchScore(track, artist, title, singer,
            expectedDurationMs, candidateDurationMs(item))
        if (score >= MIN_ACCEPTABLE_SCORE && score > bestScore) {
            best = value
            bestScore = score
        }
    }
    return best?.let { JsonMatch(it, bestScore) }
}

private val trailingBrackets = Regex("""(?:\s*(?:\([^()]+\)|\[[^\[\]]+\]|【[^【】]+】))+$""")
private val dashSeparator = Regex("""\s+[-–—]\s+""")
private val bareVersionSuffix = Regex(
    """\s+(?:live|remix|acoustic|instrumental|karaoke|demo|cover)(?:\s+(?:ver\.?|version))?$|(?:现场|演唱会|伴奏|纯音[乐楽]|翻唱)版$""",
    RegexOption.IGNORE_CASE
)
private val featuredArtists = Regex("""\s*(?:-|/)?\s*(?:feat\.?|ft\.?|with)\s+.+$""", RegexOption.IGNORE_CASE)

private fun searchTrackVariants(track: String): List<String> =
    listOf(track.trim(), coreTitle(track)).filter { it.isNotBlank() }.distinct()

internal fun searchPlans(track: String, artist: String): List<SearchPlan> {
    val variants = searchTrackVariants(track).flatMap { title ->
        listOf(
            title to artist.trim(),
            simplifiedChinese(title) to simplifiedChinese(artist).trim(),
            traditionalChinese(title) to traditionalChinese(artist).trim()
        )
    }.distinct()
    return buildList {
        variants.forEach { (title, singer) ->
            add(SearchPlan(title, singer, "$title $singer".trim(), includesArtist = singer.isNotBlank()))
        }
        if (artist.isNotBlank()) {
            variants.forEach { (title, _) ->
                add(SearchPlan(title, "", title, includesArtist = false))
            }
        }
        // Do not normalize here: simplified and traditional queries must both survive.
    }.distinctBy { it.query }
}

internal fun coreTitle(value: String): String {
    val title = Normalizer.normalize(value, Normalizer.Form.NFKC).trim()
    val withSuffixRemoved = stripVersionSuffix(title)
    return withSuffixRemoved.replace(trailingBrackets, "").replace(featuredArtists, "").trim()
        .ifBlank { title }
}

internal fun mainTitleIdentityKey(value: String): String = titleIdentityKey(coreTitle(value))

internal fun textSimilarity(first: String, second: String): Double {
    val left = normalize(first)
    val right = normalize(second)
    if (left.isBlank() || right.isBlank()) return 0.0
    if (left == right) return 1.0
    if (left in right || right in left) {
        return minOf(left.length, right.length).toDouble() / maxOf(left.length, right.length)
    }
    return latinSimilarity(first, second).coerceAtLeast(
        1.0 - editDistance(left, right).toDouble() / maxOf(left.length, right.length).toDouble()
    )
}

// These words identify versions in annotations, not in the main title (e.g. "Live and Let Die").
private val versionPatterns = mapOf(
    "live" to Regex("""(?<![a-z])live(?![a-z])|现场|演唱会|ライヴ|ライブ"""),
    "instrumental" to Regex("""instrumental|伴奏|纯音[乐楽]|off\s*vocal"""),
    "remix" to Regex("""(?<![a-z])(?:remix(?:ed)?|dj)(?![a-z])|リミックス|混音(?:版|版本)?"""),
    "acoustic" to Regex("""acoustic|不插电|アコースティック"""),
    "karaoke" to Regex("""karaoke|カラオケ"""),
    "demo" to Regex("""(?<![a-z])demo(?![a-z])|小样"""),
    "cover" to Regex("""(?<![a-z])cover(?![a-z])|翻唱""")
)

private fun normalizedVersionText(value: String) =
    simplifiedChinese(Normalizer.normalize(value, Normalizer.Form.NFKC)).lowercase(Locale.ROOT)

private fun stripVersionSuffix(title: String): String {
    val separator = dashSeparator.findAll(title).lastOrNull()
    if (separator != null) {
        val suffix = normalizedVersionText(title.substring(separator.range.last + 1))
        if (versionPatterns.values.any { it.containsMatchIn(suffix) }) return title.substring(0, separator.range.first)
    }
    val suffix = bareVersionSuffix.find(title) ?: return title
    return title.substring(0, suffix.range.first)
}

private fun versionAnnotations(value: String): List<String> {
    val title = normalizedVersionText(value).trim()
    val stem = stripVersionSuffix(title)
    val suffix = title.drop(stem.length).trim()
    return listOfNotNull(trailingBrackets.find(stem)?.value, suffix.takeIf(String::isNotBlank))
}

internal fun versionTags(value: String): Set<String> {
    val annotations = versionAnnotations(value)
    return versionPatterns.filterValues { pattern -> annotations.any(pattern::containsMatchIn) }.keys
}

private val liveDecoration = Regex(
    """(?<![a-z])(?:live|version|ver|at|from|in)(?![a-z])|现场|演唱会|巡演|ライヴ|ライブ|版本|版|站"""
)

private fun liveDetail(value: String): String {
    val text = versionAnnotations(value).joinToString(" ") { annotation ->
        bracketParts.findAll(annotation).map { it.value }.toList()
            .filter { versionPatterns.getValue("live").containsMatchIn(it) }
            .joinToString(" ").ifBlank { annotation }
    }
    return normalize(liveDecoration.replace(text, ""))
}

private val bracketParts = Regex("""\([^()]+\)|\[[^\[\]]+\]|【[^【】]+】""")
private val artistSeparator = Regex("""[/、,&;＆，；×]|(?:\s+(?:feat\.?|ft\.?)\s+)""", RegexOption.IGNORE_CASE)
private val topicSuffix = Regex("""\s+-\s+topic\s*$""", RegexOption.IGNORE_CASE)
private val cjkPattern = Regex("[\u3040-\u30FF\u3400-\u9FFF\uAC00-\uD7AF]")

private fun artistKeys(value: String): Set<String> = (value.split(artistSeparator) + value)
    .map { normalize(it.replace(topicSuffix, "")) }.filter(String::isNotBlank).toSet()

internal fun artistCreditsMatch(artist: String, candidateArtist: String): Boolean {
    val wanted = artistKeys(artist)
    return wanted.isNotEmpty() && artistKeys(candidateArtist).any { it in wanted }
}

internal fun artistIdentityMatches(artist: String, candidateArtist: String): Boolean =
    artistCreditsMatch(artist, candidateArtist) ||
        (containsCjk(artist) != containsCjk(candidateArtist) && latinSimilarity(artist, candidateArtist) >= 0.80)

internal fun versionsMatch(track: String, candidateTrack: String): Boolean {
    val requested = versionTags(track)
    if (requested != versionTags(candidateTrack)) return false
    if ("live" !in requested) return true
    val requestedDetail = liveDetail(track)
    return requestedDetail.isBlank() || requestedDetail in liveDetail(candidateTrack)
}

internal fun searchResultLimit(track: String): Int {
    val searchableLength = normalize(track).length
    return if (searchableLength <= 3) 30 else 12
}

internal fun matchScore(track: String, artist: String, candidateTrack: String, candidateArtist: String): Int {
    val wantedTrack = titleIdentityKey(track)
    val foundTrack = titleIdentityKey(candidateTrack)
    if (wantedTrack.isBlank() || foundTrack.isBlank()) return 0
    val artistScore = when {
        artist.isBlank() -> 12
        !artistCreditsMatch(artist, candidateArtist) -> return 0
        normalize(artist.replace(topicSuffix, "")) == normalize(candidateArtist.replace(topicSuffix, "")) -> 20
        else -> 19
    }
    val titleScore = when {
        wantedTrack == foundTrack -> 80
        mainTitleIdentityKey(track) == mainTitleIdentityKey(candidateTrack) -> 76
        else -> 0
    }
    return titleScore + artistScore
}

internal fun platformMatchScore(
    track: String,
    artist: String,
    candidateTrack: String,
    candidateArtist: String,
    expectedDurationMs: Long = 0L,
    candidateDurationMs: Long = 0L
): Int {
    val durationKnown = expectedDurationMs > 0L && candidateDurationMs > 0L
    val durationDelta = if (durationKnown) kotlin.math.abs(expectedDurationMs - candidateDurationMs) else 0L
    if (durationDelta > MAX_DURATION_DELTA_MS || !versionsMatch(track, candidateTrack)) return 0
    val strict = matchScore(track, artist, candidateTrack, candidateArtist)
    val durationBonus = when {
        !durationKnown -> 0
        durationDelta <= CLOSE_DURATION_DELTA_MS -> 12
        else -> 8
    }
    if (strict >= MIN_ACCEPTABLE_SCORE) return strict + durationBonus

    // Search order and a shared English subtitle are not identity evidence. A
    // transliteration can still match when it changes script and the duration agrees.
    if (!durationKnown || artist.isBlank()) return strict
    if (mainTitleIdentityKey(track) == mainTitleIdentityKey(candidateTrack) &&
        artistIdentityMatches(artist, candidateArtist)
    ) return 84 + durationBonus
    if (artistCreditsMatch(artist, candidateArtist) &&
        containsCjk(coreTitle(track)) != containsCjk(coreTitle(candidateTrack)) &&
        latinSimilarity(coreTitle(track), coreTitle(candidateTrack)) >= 0.85
    ) return 82 + durationBonus
    return strict
}

private fun containsCjk(value: String): Boolean = cjkPattern.containsMatchIn(value)

private fun latinSimilarity(first: String, second: String): Double {
    val left = normalize(latinTransliterator.get()!!.transliterate(first))
    val right = normalize(latinTransliterator.get()!!.transliterate(second))
    if (left.isBlank() || right.isBlank()) return 0.0
    if (left == right) return 1.0
    val distance = editDistance(left, right)
    return 1.0 - distance.toDouble() / maxOf(left.length, right.length).toDouble()
}

private fun editDistance(first: String, second: String): Int {
    var previous = IntArray(second.length + 1) { it }
    for (i in first.indices) {
        val current = IntArray(second.length + 1)
        current[0] = i + 1
        for (j in second.indices) {
            current[j + 1] = minOf(
                current[j] + 1,
                previous[j + 1] + 1,
                previous[j] + if (first[i] == second[j]) 0 else 1
            )
        }
        previous = current
    }
    return previous[second.length]
}

internal fun normalize(value: String): String = simplifiedChinese(Normalizer.normalize(value, Normalizer.Form.NFKC))
    .lowercase(Locale.ROOT)
    .replace(Regex("[（(\\[].*?(live|现场|ライヴ|ライブ|remaster|版|伴奏|纯音乐|翻唱).*?[）)\\]]", RegexOption.IGNORE_CASE), "")
    .replace(Regex("[^\\p{L}\\p{N}]"), "")

internal fun titleIdentityKey(value: String): String {
    val alphanumeric = normalize(value)
    if (alphanumeric.isNotBlank()) return alphanumeric
    return Normalizer.normalize(value, Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT)
        .replace(Regex("\\s+"), "")
}

internal fun sameRecording(title: String, otherTitle: String, artist: String, otherArtist: String,
                          duration: Long, otherDuration: Long): Boolean =
    titleIdentityKey(title) == titleIdentityKey(otherTitle) &&
        normalize(artist).isNotBlank() && normalize(artist) == normalize(otherArtist) &&
        versionTags(title) == versionTags(otherTitle) && duration > 0 && otherDuration > 0 &&
        kotlin.math.abs(duration - otherDuration) <= 3000L
