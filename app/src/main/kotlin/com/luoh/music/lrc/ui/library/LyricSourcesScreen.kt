package com.luoh.music.lrc.ui.library

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.luoh.music.lrc.LyricsOverlayService
import com.luoh.music.lrc.R
import com.luoh.music.lrc.data.lyrics.DirectLyricsRepository
import com.luoh.music.lrc.data.lyrics.LyricMatchMemory
import com.luoh.music.lrc.data.lyrics.SharedLyricsCache
import com.luoh.music.lrc.ui.agora.CollapsingSettingsLazyScaffold
import com.luoh.music.lrc.ui.agora.LocalSettingsScrollRetentionActive
import com.luoh.music.lrc.ui.agora.SettingsGroup
import com.luoh.music.lrc.ui.agora.SettingsItem
import com.luoh.music.lrc.ui.navigation.ComposeRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private fun refreshOverlayMatches(context: Context) {
    if (LyricsOverlayService.isRunning) {
        context.startService(
            Intent(context, LyricsOverlayService::class.java)
                .setAction(LyricsOverlayService.ACTION_REFRESH_MATCHES),
        )
    }
}

@Composable
internal fun SourcesComposeScreen(route: ComposeRoute, onNavigate: (ComposeRoute) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(LyricsOverlayService.PREFS_NAME, Context.MODE_PRIVATE) }
    val memory = remember(prefs) { LyricMatchMemory(prefs) }
    val revision = preferenceRevision(prefs, setOf(LyricMatchMemory.PREF_KEY))
    val scope = rememberLibraryScope()
    val active = LocalSettingsScrollRetentionActive.current
    val selectedKey = route.id.takeIf { it.isNotBlank() }

    var query by rememberSaveable(route.id) { mutableStateOf(route.category) }
    var snapshot by remember { mutableStateOf(SourcePageSnapshot()) }
    var loaded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember(route.id) { mutableStateOf("") }
    var confirmation by remember { mutableStateOf<LibraryConfirmation?>(null) }

    LaunchedEffect(revision, route.id, query, active) {
        if (!active) return@LaunchedEffect
        if (query.isNotBlank() && selectedKey == null) delay(120)
        snapshot = withContext(Dispatchers.IO) {
            buildSourcePageSnapshot(context, memory.entries(), selectedKey, query)
        }
        loaded = true
    }

    fun update(key: String, change: (JSONObject) -> Unit) {
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (memory.update(key, change)) refreshOverlayMatches(context)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message = context.getString(R.string.source_selection_save_failed)
            } finally {
                busy = false
            }
        }
    }

    fun searchNext(item: JSONObject) {
        if (busy) return
        if (item.optString("title").isBlank()) {
            message = context.getString(R.string.old_match_missing_song_details)
            return
        }
        busy = true
        message = ""
        val key = item.optString("key")
        val history = item.optJSONArray("history") ?: JSONArray().put(item.optJSONObject("candidate"))
        val excluded = (0 until history.length())
            .mapNotNull { history.optJSONObject(it)?.optString("recordId") }
            .filter { it.isNotBlank() }
            .toSet()
        scope.launch {
            try {
                val candidate = withContext(Dispatchers.IO) {
                    val repository = DirectLyricsRepository()
                    try {
                        repository.rematch(
                            item.optString("source"),
                            item.optString("title"),
                            item.optString("artist"),
                            item.optString("album"),
                            item.optLong("duration"),
                            excluded,
                        )?.toJson()
                    } finally {
                        repository.close()
                    }
                }
                val stored = withContext(Dispatchers.IO) {
                    if (candidate == null) false
                    else memory.update(key) { latest ->
                        candidate.remove("alternatives")
                        val recent = latest.optJSONArray("history") ?: history
                        if ((0 until recent.length()).none {
                                recent.optJSONObject(it)?.optString("recordId") == candidate.optString("recordId")
                            }) {
                            recent.put(candidate)
                        }
                        latest.put("history", recent).put("at", System.currentTimeMillis())
                    }
                }
                message = if (stored) context.getString(R.string.new_versions_found)
                else context.getString(R.string.no_better_match)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message = context.getString(R.string.lyrics_source_request_failed)
            } finally {
                busy = false
            }
        }
    }

    val title = if (selectedKey == null) context.getString(R.string.lyrics_sources)
    else context.getString(R.string.versions_and_previews)

    CollapsingSettingsLazyScaffold(title = title, onBack = onBack) {
        if (message.isNotBlank()) item(key = "message") { LibraryStatus(message) }
        if (selectedKey == null) {
            sourcesListItems(
                context = context,
                snapshot = snapshot,
                loaded = loaded,
                busy = busy,
                query = query,
                onQueryChange = { query = it },
                onOpenSong = { key -> onNavigate(ComposeRoute("sources", id = key)) },
                onRequestClear = {
                    val count = snapshot.songCount
                    confirmation = LibraryConfirmation(
                        context.getString(R.string.clear_match_history_and_cache),
                        context.getString(R.string.clear_match_history_message, count),
                        context.getString(R.string.confirm_clearing),
                    ) {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                memory.clear()
                                refreshOverlayMatches(context)
                                SharedLyricsCache(context).clear()
                            }
                            message = context.getString(R.string.history_and_cache_cleared)
                        }
                    }
                },
            )
        } else {
            sourceDetailItems(
                context = context,
                entry = snapshot.selected,
                versions = snapshot.versions,
                loaded = loaded,
                busy = busy,
                onSearchNext = ::searchNext,
                onRestoreOriginal = { item ->
                    val original = item.optJSONObject("original") ?: return@sourceDetailItems
                    update(item.optString("key")) { it.put("candidate", original).put("needsReview", false) }
                },
                onUseVersion = { item, version ->
                    update(item.optString("key")) {
                        it.remove("auto")
                        it.put("candidate", version.candidate)
                            .put("needsReview", false)
                            .put("at", System.currentTimeMillis())
                    }
                },
                onEditVersion = { item, version ->
                    onNavigate(
                        ComposeRoute(
                            kind = "source-editor",
                            id = item.optString("key"),
                            title = item.optString("title").ifBlank { version.title },
                            artist = item.optString("artist"),
                            category = version.recordId,
                        ),
                    )
                },
                onRequestDelete = { item ->
                    confirmation = LibraryConfirmation(
                        context.getString(R.string.delete_saved_source_title),
                        context.getString(
                            R.string.delete_saved_source_message,
                            item.optString("title"),
                            context.lyricSourceLabel(item.optString("source")),
                        ),
                        context.getString(R.string.delete_saved_entry),
                    ) {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                memory.delete(item.optString("key"))
                                refreshOverlayMatches(context)
                            }
                            onBack()
                        }
                    }
                },
            )
        }
    }
    LibraryConfirmationDialog(confirmation) { confirmation = null }
}

private fun LazyListScope.sourcesListItems(
    context: Context,
    snapshot: SourcePageSnapshot,
    loaded: Boolean,
    busy: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenSong: (String) -> Unit,
    onRequestClear: () -> Unit,
) {
    item(key = "search") {
        LibraryField(context.getString(R.string.search_by_song_or_artist), query, onQueryChange)
    }
    if (snapshot.rows.isEmpty()) item(key = "empty") {
        LibraryStatus(
            when {
                !loaded -> context.getString(R.string.loading)
                snapshot.entries.isEmpty() -> context.getString(R.string.no_lyrics_match_history)
                else -> context.getString(R.string.no_matching_songs)
            },
        )
    }
    itemsIndexed(snapshot.rows, key = { _, item -> item.key }, contentType = { _, _ -> "source" }) { index, item ->
        LibraryLazyGroupItem(index, snapshot.rows.size) {
            SettingsItem(
                modifier = Modifier.clickable { onOpenSong(item.key) },
                headlineContent = { Text(item.title.ifBlank { context.getString(R.string.unknown_song) }) },
                supportingContent = { Text(item.artist + "\n" + context.lyricSourceLabel(item.source)) },
                trailingContent = {
                    TextButton(onClick = { onOpenSong(item.key) }) {
                        Text(context.getString(R.string.view_versions))
                    }
                },
            )
        }
    }
    item(key = "cache") {
        SettingsGroup(context.getString(R.string.match_history_and_cache), items = listOf({
            Column {
                SettingsItem(headlineContent = { Text(context.getString(R.string.saved_source_count, snapshot.entries.size)) })
                LibraryAction(context.getString(R.string.clear_history_and_cache), !busy, onRequestClear)
            }
        }))
    }
}

private fun LazyListScope.sourceDetailItems(
    context: Context,
    entry: JSONObject?,
    versions: List<ComposeSourceVersion>,
    loaded: Boolean,
    busy: Boolean,
    onSearchNext: (JSONObject) -> Unit,
    onRestoreOriginal: (JSONObject) -> Unit,
    onUseVersion: (JSONObject, ComposeSourceVersion) -> Unit,
    onEditVersion: (JSONObject, ComposeSourceVersion) -> Unit,
    onRequestDelete: (JSONObject) -> Unit,
) {
    if (entry == null) {
        item(key = "missing") {
            LibraryStatus(if (loaded) context.getString(R.string.song_source_deleted) else context.getString(R.string.loading))
        }
        return
    }
    item(key = "song") {
        SettingsGroup(context.getString(R.string.song), items = listOf({
            Column {
                SettingsItem(
                    headlineContent = { Text(entry.optString("title")) },
                    supportingContent = { Text(entry.optString("artist")) },
                )
                Row {
                    LibraryAction(
                        if (busy) context.getString(R.string.please_wait) else context.getString(R.string.find_other_versions),
                        !busy,
                    ) { onSearchNext(entry) }
                    if (entry.optJSONObject("original") != null) {
                        LibraryAction(context.getString(R.string.restore_original_version), !busy) {
                            onRestoreOriginal(entry)
                        }
                    }
                }
            }
        }))
    }
    items(versions, key = { it.id }, contentType = { "version" }) { version ->
        SourceVersionCard(
            version = version,
            busy = busy,
            onUse = { onUseVersion(entry, version) },
            onEdit = { onEditVersion(entry, version) },
        )
    }
    item(key = "delete") {
        SettingsGroup(context.getString(R.string.saved_source), items = listOf({
            LibraryAction(context.getString(R.string.delete_saved_source), !busy) { onRequestDelete(entry) }
        }))
    }
}

@Composable
private fun SourceVersionCard(
    version: ComposeSourceVersion,
    busy: Boolean,
    onUse: () -> Unit,
    onEdit: () -> Unit,
) {
    val context = LocalContext.current
    var expanded by rememberSaveable(version.id) { mutableStateOf(false) }
    SettingsGroup(
        title = if (version.current) context.getString(R.string.selected_version) else context.getString(R.string.other_versions),
        items = listOf({
            Column {
                SettingsItem(
                    headlineContent = { Text(version.title) },
                    supportingContent = { Text(version.artist + "\n" + version.summary) },
                )
                Text(
                    text = if (expanded || !version.hasMore) version.fullLyrics else version.collapsedPreview,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
                if (version.hasMore) {
                    LibraryAction(
                        label = if (expanded) context.getString(R.string.collapse_lyrics)
                        else context.getString(R.string.expand_full_lyrics, version.lineCount),
                    ) { expanded = !expanded }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.Start,
                ) {
                    LibraryAction(
                        label = if (version.current) context.getString(R.string.in_use) else context.getString(R.string.use_this_version),
                        enabled = !version.current && !busy,
                        action = onUse,
                    )
                    LibraryAction(
                        label = context.getString(R.string.edit_this_version),
                        enabled = !busy,
                        action = onEdit,
                    )
                }
            }
        }),
    )
}
