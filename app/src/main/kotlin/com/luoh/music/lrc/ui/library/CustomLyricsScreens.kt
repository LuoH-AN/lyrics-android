package com.luoh.music.lrc.ui.library

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.luoh.music.lrc.LyricsOverlayService
import com.luoh.music.lrc.R
import com.luoh.music.lrc.data.lyrics.CustomLyricsStore
import com.luoh.music.lrc.data.lyrics.SharedLyricsCache
import com.luoh.music.lrc.playback.NowPlaying
import com.luoh.music.lrc.ui.agora.CollapsingSettingsLazyScaffold
import com.luoh.music.lrc.ui.agora.LocalSettingsScrollRetentionActive
import com.luoh.music.lrc.ui.agora.SettingsGroup
import com.luoh.music.lrc.ui.agora.SettingsItem
import com.luoh.music.lrc.ui.navigation.ComposeRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@Immutable
private data class ComposeCustomEntry(val id: String, val title: String, val artist: String, val summary: String)

@Composable
internal fun CachedLibraryComposeScreen(onNavigate: (ComposeRoute) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(SharedLyricsCache.PREFS, Context.MODE_PRIVATE) }
    val revision = preferenceRevision(prefs)
    val active = LocalSettingsScrollRetentionActive.current
    var entries by remember { mutableStateOf(emptyList<SharedLyricsCache.Entry>()) }
    var loaded by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(revision, active) {
        if (!active) return@LaunchedEffect
        entries = withContext(Dispatchers.IO) { SharedLyricsCache(context).all() }
        loaded = true
    }

    val filtered = remember(entries, query) {
        val term = query.trim()
        entries.filter { term.isBlank() || it.title.contains(term, true) || it.artist.contains(term, true) }
    }

    CollapsingSettingsLazyScaffold(title = context.getString(R.string.edit_cached_lyrics), onBack = onBack) {
        item(key = "intro") { LibraryStatus(context.getString(R.string.cached_lyrics_intro)) }
        item(key = "search") { LibraryField(context.getString(R.string.search_by_song_or_artist), query, { query = it }) }
        if (filtered.isEmpty()) item(key = "empty") {
            LibraryStatus(
                when {
                    !loaded -> context.getString(R.string.loading_cache)
                    entries.isEmpty() -> context.getString(R.string.no_cached_lyrics_play_a_song)
                    else -> context.getString(R.string.no_matching_cached_lyrics)
                },
            )
        }
        itemsIndexed(
            filtered,
            key = { index, entry -> "$index:${entry.title}\u0000${entry.artist}" },
            contentType = { _, _ -> "cached-lyric" },
        ) { index, entry ->
            LibraryLazyGroupItem(index, filtered.size) {
                SettingsItem(
                    modifier = Modifier.clickable {
                        onNavigate(ComposeRoute("cached-editor", title = entry.title, artist = entry.artist))
                    },
                    headlineContent = { Text(entry.title) },
                    supportingContent = {
                        Text(
                            listOf(entry.artist, context.lyricSourceLabel(entry.result.source))
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                        )
                    },
                    trailingContent = {
                        TextButton(onClick = {
                            onNavigate(ComposeRoute("cached-editor", title = entry.title, artist = entry.artist))
                        }) { Text(context.getString(R.string.edit_lyrics)) }
                    },
                )
            }
        }
    }
}

@Composable
internal fun CustomLibraryComposeScreen(onNavigate: (ComposeRoute) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("custom_lyrics_v1", Context.MODE_PRIVATE) }
    val revision = preferenceRevision(prefs)
    val scope = rememberLibraryScope()
    val active = LocalSettingsScrollRetentionActive.current
    var entries by remember { mutableStateOf(emptyList<ComposeCustomEntry>()) }
    var playing by remember { mutableStateOf<NowPlaying.Track?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var confirmation by remember { mutableStateOf<LibraryConfirmation?>(null) }

    LaunchedEffect(revision, active) {
        if (!active) return@LaunchedEffect
        val values = withContext(Dispatchers.IO) {
            val timeFormat = DateFormat.getDateTimeInstance(
                DateFormat.MEDIUM, DateFormat.SHORT, context.resources.configuration.locales[0],
            )
            CustomLyricsStore.all(context).map { entry ->
                val parsed = CustomLyricsStore.parse(entry)
                ComposeCustomEntry(
                    entry.id,
                    entry.title,
                    entry.artist,
                    context.getString(
                        R.string.custom_lyrics_summary,
                        parsed.lineCount,
                        if (parsed.translationCount > 0) context.getString(R.string.includes_translation_suffix) else "",
                        timeFormat.format(Date(entry.updatedAt)),
                    ),
                )
            } to NowPlaying.current(context)
        }
        entries = values.first
        playing = values.second
        loaded = true
    }

    val filtered = remember(entries, query) {
        val term = query.trim()
        entries.filter { term.isBlank() || it.title.contains(term, true) || it.artist.contains(term, true) }
    }

    CollapsingSettingsLazyScaffold(title = context.getString(R.string.custom_lyrics), onBack = onBack) {
        playing?.let { track ->
            item(key = "playing") {
                SettingsGroup(context.getString(R.string.now_playing), items = listOf({
                    SettingsItem(
                        headlineContent = { Text(track.title.ifBlank { context.getString(R.string.unknown_song) }) },
                        supportingContent = { Text(track.artist) },
                        trailingContent = {
                            TextButton(onClick = {
                                onNavigate(ComposeRoute("editor", title = track.title, artist = track.artist))
                            }) { Text(context.getString(R.string.add_or_edit)) }
                        },
                    )
                }))
            }
        }
        item(key = "actions") {
            SettingsGroup(context.getString(R.string.lyrics_library), items = listOf(
                {
                    SettingsItem(
                        modifier = Modifier.clickable { onNavigate(ComposeRoute("editor")) },
                        headlineContent = { Text(context.getString(R.string.new_custom_lyrics)) },
                        supportingContent = { Text(context.getString(R.string.custom_lyrics_saved_count, entries.size)) },
                        trailingContent = {
                            TextButton(onClick = { onNavigate(ComposeRoute("editor")) }) {
                                Text(context.getString(R.string.create_new))
                            }
                        },
                    )
                },
                {
                    SettingsItem(
                        modifier = Modifier.clickable { onNavigate(ComposeRoute("cached")) },
                        headlineContent = { Text(context.getString(R.string.edit_downloaded_lyrics)) },
                        supportingContent = { Text(context.getString(R.string.edit_cached_lyrics_description)) },
                        trailingContent = {
                            TextButton(onClick = { onNavigate(ComposeRoute("cached")) }) {
                                Text(context.getString(R.string.view_cache))
                            }
                        },
                    )
                },
            ))
        }
        if (entries.isNotEmpty()) {
            item(key = "search") { LibraryField(context.getString(R.string.search_by_song_or_artist), query, { query = it }) }
        }
        if (filtered.isEmpty()) item(key = "empty") {
            LibraryStatus(
                when {
                    !loaded -> context.getString(R.string.loading)
                    entries.isEmpty() -> context.getString(R.string.no_custom_lyrics_yet)
                    else -> context.getString(R.string.no_matching_songs)
                },
            )
        }
        itemsIndexed(filtered, key = { _, item -> item.id }, contentType = { _, _ -> "custom-lyric" }) { index, entry ->
            LibraryLazyGroupItem(index, filtered.size) {
                SettingsItem(
                    modifier = Modifier.clickable { onNavigate(ComposeRoute("editor", id = entry.id)) },
                    headlineContent = { Text(entry.title.ifBlank { context.getString(R.string.untitled) }) },
                    supportingContent = {
                        Text(entry.artist.ifBlank { context.getString(R.string.all_artists) } + "\n" + entry.summary)
                    },
                    trailingContent = {
                        Row {
                            TextButton(onClick = { onNavigate(ComposeRoute("editor", id = entry.id)) }) {
                                Text(context.getString(R.string.edit))
                            }
                            TextButton(onClick = {
                                confirmation = LibraryConfirmation(
                                    context.getString(R.string.delete_custom_lyrics),
                                    context.getString(
                                        R.string.delete_custom_lyrics_message,
                                        entry.title.ifBlank { context.getString(R.string.untitled) },
                                        if (entry.artist.isNotBlank()) " · ${entry.artist}" else "",
                                    ),
                                    context.getString(R.string.confirm_deletion),
                                ) {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { CustomLyricsStore.delete(context, entry.id) }
                                        LyricsOverlayService.instance?.reloadCustomLyrics()
                                    }
                                }
                            }) { Text(context.getString(R.string.delete)) }
                        }
                    },
                )
            }
        }
    }
    LibraryConfirmationDialog(confirmation) { confirmation = null }
}
