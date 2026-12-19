package com.luoh.music.lrc.ui.library

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.luoh.music.lrc.LyricsOverlayService
import com.luoh.music.lrc.R
import com.luoh.music.lrc.data.lyrics.CustomLyricsStore
import com.luoh.music.lrc.data.lyrics.DirectLyricsRepository
import com.luoh.music.lrc.data.lyrics.LyricTimestampShifter
import com.luoh.music.lrc.data.lyrics.WordLyricsCodec
import com.luoh.music.lrc.lyrics.LyricLine
import com.luoh.music.lrc.overlay.LyricSyncText
import com.luoh.music.lrc.ui.agora.CollapsingSettingsScaffold
import com.luoh.music.lrc.ui.agora.LocalSettingsScrollRetentionActive
import com.luoh.music.lrc.ui.agora.SettingsGroup
import com.luoh.music.lrc.ui.navigation.ComposeRoute
import com.luoh.music.lrc.ui.settings.LyricOffsetInputDialog
import com.luoh.music.lrc.ui.settings.SegmentedPillBar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val EDITOR_TAB_ORIGINAL = "original"
private const val EDITOR_TAB_TRANSLATION = "translation"
private const val EDITOR_TAB_WORDS = "words"

/** Full-height lyrics editor supporting line LRC, translations, and visual/raw word-by-word timing. */
@Composable
internal fun CustomEditorComposeScreen(route: ComposeRoute, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberLibraryScope()
    val active = LocalSettingsScrollRetentionActive.current

    var editingId by rememberSaveable(route) { mutableStateOf(route.id.takeIf { route.kind == "editor" && it.isNotBlank() }) }
    var title by rememberSaveable(route) { mutableStateOf(route.title) }
    var artist by rememberSaveable(route) { mutableStateOf(route.artist) }
    var lyrics by rememberSaveable(route, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    var translated by rememberSaveable(route, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    var wordLyrics by rememberSaveable(route, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    var structured by rememberSaveable(route) { mutableStateOf(route.kind == "cached-editor" || route.kind == "source-editor") }
    var activeTab by rememberSaveable(route) { mutableStateOf(EDITOR_TAB_ORIGINAL) }
    var savedSnapshot by rememberSaveable(route) { mutableStateOf("") }
    var loaded by rememberSaveable(route) { mutableStateOf(false) }
    var wordLyricsEdited by rememberSaveable(route) { mutableStateOf(false) }
    var lineLyricsEdited by rememberSaveable(route) { mutableStateOf(false) }
    var importedDurationMs by rememberSaveable(route) { mutableStateOf(0L) }

    var original by remember(route) { mutableStateOf<DirectLyricsRepository.Result?>(null) }
    var originalLoaded by remember(route) { mutableStateOf(false) }
    var parsedWordLines by remember(route) { mutableStateOf<List<LyricLine>>(emptyList()) }
    var saving by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    var editingTranslation by remember { mutableStateOf(false) }
    var editingWords by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var importJob by remember { mutableStateOf<Job?>(null) }
    var showShiftDialog by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf<LibraryConfirmation?>(null) }

    fun effectiveStructured() = structured || translated.text.isNotBlank() || wordLyrics.text.isNotBlank()

    fun snapshot() = editorDraftDigest(title, artist, lyrics.text, translated.text, effectiveStructured(), wordLyrics.text)

    fun fillTags(raw: String) {
        val tags = CustomLyricsStore.metadata(raw)
        if (title.isBlank()) title = tags["ti"].orEmpty()
        if (artist.isBlank()) artist = tags["ar"].orEmpty()
    }

    fun leave() {
        if (saving) return
        if (!loaded || snapshot() == savedSnapshot) onBack()
        else confirmation = LibraryConfirmation(
            context.getString(R.string.discard_unsaved_changes),
            context.getString(R.string.unsaved_edits_and_imports_will_be),
            context.getString(R.string.discard_changes),
            onBack,
        )
    }

    fun importFile(uri: Uri) {
        if (saving || !loaded) return
        importJob?.cancel()
        importing = true
        val before = snapshot()
        importJob = scope.launch {
            try {
                val text = withContext(Dispatchers.IO) { readCustomLyricsFile(context, uri) }
                if (snapshot() != before || saving) return@launch
                if (text.isBlank()) {
                    message = context.getString(R.string.lrc_read_failed)
                    return@launch
                }
                val imported = withContext(Dispatchers.IO) { CustomLyricsStore.parseImport(text) }
                if (snapshot() != before || saving) return@launch
                if (imported.wordLyrics.isNotBlank()) {
                    structured = true
                    lyrics = TextFieldValue(imported.parsed.lyrics)
                    translated = TextFieldValue(imported.parsed.translatedLyrics)
                    wordLyrics = TextFieldValue(imported.wordLyrics)
                    wordLyricsEdited = true
                    lineLyricsEdited = false
                    importedDurationMs = imported.durationMs
                    message = context.getString(R.string.timed_lyrics_imported, imported.parsed.lineCount, imported.wordLineCount)
                } else {
                    wordLyrics = TextFieldValue("")
                    wordLyricsEdited = true
                    lineLyricsEdited = true
                    importedDurationMs = 0L
                    val hasSeparateTranslation = imported.parsed.translatedLyrics.isNotBlank()
                    val separate = structured || hasSeparateTranslation
                    if (hasSeparateTranslation) structured = true
                    val separated = if (separate) imported.parsed else null
                    lyrics = TextFieldValue(if (separated != null && separated.lineCount > 0) separated.lyrics else text.trim())
                    if (separate) translated = TextFieldValue(separated?.translatedLyrics.orEmpty())
                    val raw = lyrics.text
                    val translation = translated.text
                    val parsed = withContext(Dispatchers.IO) {
                        if (separate) CustomLyricsStore.parse(raw, translation) else CustomLyricsStore.parse(raw)
                    }
                    message = if (parsed.lineCount > 0) context.getString(R.string.lyrics_imported, parsed.lineCount)
                    else context.getString(R.string.no_timed_lyric_lines_found)
                }
                fillTags(text)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message = context.getString(R.string.lrc_read_failed_size)
            } finally {
                importing = false
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importFile(uri)
    }

    fun pasteFromClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        if (text.isBlank()) {
            message = context.getString(R.string.no_text_on_the_clipboard)
            return
        }
        when (activeTab) {
            EDITOR_TAB_WORDS -> {
                structured = true
                wordLyricsEdited = true
                if (editingWords) {
                    val start = wordLyrics.selection.min.coerceIn(0, wordLyrics.text.length)
                    val end = wordLyrics.selection.max.coerceIn(0, wordLyrics.text.length)
                    wordLyrics = TextFieldValue(wordLyrics.text.replaceRange(start, end, text), TextRange(start + text.length))
                } else {
                    wordLyrics = TextFieldValue(text.trim())
                }
            }
            EDITOR_TAB_TRANSLATION -> {
                structured = true
                if (editingTranslation) {
                    val start = translated.selection.min.coerceIn(0, translated.text.length)
                    val end = translated.selection.max.coerceIn(0, translated.text.length)
                    translated = TextFieldValue(translated.text.replaceRange(start, end, text), TextRange(start + text.length))
                } else {
                    translated = TextFieldValue(text.trim())
                }
            }
            else -> {
                lineLyricsEdited = true
                if (focused) {
                    val start = lyrics.selection.min.coerceIn(0, lyrics.text.length)
                    val end = lyrics.selection.max.coerceIn(0, lyrics.text.length)
                    lyrics = TextFieldValue(lyrics.text.replaceRange(start, end, text), TextRange(start + text.length))
                } else {
                    lyrics = TextFieldValue(text.trim())
                }
            }
        }
        fillTags(text)
    }

    fun shiftAllTimestamps(offsetMs: Int) {
        if (offsetMs == 0) return
        val shiftedLyrics = LyricTimestampShifter.shiftLrc(lyrics.text, offsetMs)
        val hasTranslation = translated.text.isNotBlank()
        val shiftedTrans = if (hasTranslation) LyricTimestampShifter.shiftLrc(translated.text, offsetMs)
        else LyricTimestampShifter.Result(translated.text, 0)
        val hasWords = wordLyrics.text.isNotBlank()
        val total = shiftedLyrics.shiftedCount + shiftedTrans.shiftedCount
        if (total == 0 && !hasWords) {
            message = context.getString(R.string.no_timestamps_to_shift)
            return
        }
        if (shiftedLyrics.shiftedCount > 0) lyrics = TextFieldValue(shiftedLyrics.text)
        if (hasTranslation && shiftedTrans.shiftedCount > 0) translated = TextFieldValue(shiftedTrans.text)
        if (hasWords) {
            wordLyrics = TextFieldValue(LyricTimestampShifter.shiftWordLyrics(wordLyrics.text, offsetMs))
            wordLyricsEdited = true
        }
        original?.takeIf { it.wordLyrics.isNotBlank() }?.let { source ->
            original = source.copy(
                lyrics = LyricTimestampShifter.shiftLrc(source.lyrics, offsetMs).text,
                wordLyrics = LyricTimestampShifter.shiftWordLyrics(source.wordLyrics, offsetMs),
            )
        }
        message = context.getString(R.string.timestamps_shifted, LyricSyncText.format(context, offsetMs), total.coerceAtLeast(parsedWordLines.size))
    }

    fun generateWordTemplate() {
        val generated = WordLyricsCodec.generateTemplateFromLrc(lyrics.text)
        if (generated.isBlank()) {
            message = context.getString(R.string.word_template_requires_timed_lyrics)
            return
        }
        structured = true
        wordLyrics = TextFieldValue(generated)
        wordLyricsEdited = true
        val count = WordLyricsCodec.parseLines(generated).size
        message = context.getString(R.string.word_template_generated, count)
    }

    fun updateVisualWordLine(lineIndex: Int, originalLine: LyricLine, updatedLine: LyricLine) {
        if (lineIndex !in parsedWordLines.indices) return
        val updatedList = parsedWordLines.toMutableList().apply { set(lineIndex, updatedLine) }
        val serialized = WordLyricsCodec.serialize(updatedList)
        structured = true
        wordLyrics = TextFieldValue(serialized)
        wordLyricsEdited = true
        lyrics = TextFieldValue(
            WordLyricsCodec.syncEditedLineIntoLrc(lyrics.text, originalLine.startMs, originalLine.text, updatedLine),
        )
        message = context.getString(R.string.word_line_updated)
    }

    fun save() {
        val separate = effectiveStructured()
        if (saving || !loaded || (separate && !originalLoaded)) return
        val name = title.trim()
        val performer = artist.trim()
        val raw = lyrics.text.trim()
        val oldId = editingId
        val translation = if (separate) translated.text.trim() else ""
        val words = wordLyrics.text.trim()
        val source = original
        val wordsModified = wordLyricsEdited
        val linesModified = lineLyricsEdited
        val importedDuration = importedDurationMs
        if (name.isBlank()) {
            message = context.getString(R.string.enter_a_song_title)
            return
        }
        if (raw.length + translation.length > CustomLyricsStore.MAX_LENGTH || words.length > CustomLyricsStore.MAX_LENGTH) {
            message = context.getString(R.string.lyrics_too_long_to_save)
            return
        }
        saving = true
        importJob?.cancel()
        scope.launch {
            try {
                val parsed = withContext(Dispatchers.IO) {
                    saveCustomLyricsDraft(
                        context = context,
                        title = name,
                        artist = performer,
                        lyrics = raw,
                        translated = translation,
                        structured = separate,
                        replacingId = oldId,
                        original = source,
                        wordLyrics = words,
                        wordLyricsEdited = wordsModified,
                        lineLyricsEdited = linesModified,
                        importedDurationMs = importedDuration,
                    )
                }
                if (parsed.lineCount == 0) {
                    message = if (separate) context.getString(R.string.enter_lyrics_before_saving)
                    else context.getString(R.string.timed_lyrics_format_example)
                    return@launch
                }
                savedSnapshot = snapshot()
                LyricsOverlayService.instance?.reloadCustomLyrics()
                onBack()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message = context.getString(R.string.save_failed)
            } finally {
                saving = false
            }
        }
    }

    LaunchedEffect(route, active) {
        if (!active) return@LaunchedEffect
        originalLoaded = false
        try {
            val result = withContext(Dispatchers.IO) { loadEditorLyrics(context, route) }
            val existing = result.existing
            val prefill = result.prefill
            original = when {
                prefill != null -> prefill
                existing?.structured == true -> DirectLyricsRepository.Result(
                    lyrics = existing.lyrics,
                    translatedLyrics = existing.translatedLyrics,
                    wordLyrics = existing.wordLyrics,
                    durationMs = existing.durationMs,
                )
                else -> null
            }
            originalLoaded = true
            if (!loaded) {
                when {
                    prefill != null && route.kind == "source-editor" -> {
                        editingId = existing?.id
                        if (title.isBlank()) title = prefill.title
                        if (artist.isBlank()) artist = prefill.artist
                        structured = true
                        if (prefill.lyrics.length + prefill.translatedLyrics.length <= CustomLyricsStore.MAX_LENGTH) {
                            lyrics = TextFieldValue(prefill.lyrics)
                            translated = TextFieldValue(prefill.translatedLyrics)
                            wordLyrics = TextFieldValue(prefill.wordLyrics)
                            message = context.getString(R.string.loaded_source_version)
                        } else {
                            message = context.getString(R.string.cached_lyrics_too_long)
                        }
                    }
                    existing != null -> {
                        editingId = existing.id
                        title = existing.title
                        artist = existing.artist
                        lyrics = TextFieldValue(existing.lyrics)
                        translated = TextFieldValue(existing.translatedLyrics)
                        wordLyrics = TextFieldValue(existing.wordLyrics)
                        structured = existing.structured || existing.translatedLyrics.isNotBlank() || existing.wordLyrics.isNotBlank()
                        if (route.kind == "cached-editor") {
                            message = context.getString(R.string.opened_existing_custom_lyrics)
                        }
                    }
                    prefill != null -> {
                        structured = true
                        if (prefill.lyrics.length + prefill.translatedLyrics.length <= CustomLyricsStore.MAX_LENGTH) {
                            lyrics = TextFieldValue(prefill.lyrics)
                            translated = TextFieldValue(prefill.translatedLyrics)
                            wordLyrics = TextFieldValue(prefill.wordLyrics)
                            if (route.kind == "editor") {
                                message = context.getString(R.string.loaded_cached_lyrics)
                            }
                        } else {
                            message = context.getString(R.string.cached_lyrics_too_long)
                        }
                    }
                    route.kind == "cached-editor" -> {
                        message = context.getString(R.string.cache_cleared_find_lyrics_again)
                    }
                }
                savedSnapshot = snapshot()
                loaded = true
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            message = context.getString(R.string.saved_lyrics_load_failed)
        }
    }

    LaunchedEffect(wordLyrics.text, active) {
        if (!active) return@LaunchedEffect
        val rawWords = wordLyrics.text
        if (rawWords.isBlank()) {
            parsedWordLines = emptyList()
            return@LaunchedEffect
        }
        delay(80)
        parsedWordLines = withContext(Dispatchers.IO) { WordLyricsCodec.parseLines(rawWords) }
    }

    LaunchedEffect(lyrics.text, translated.text, structured, parsedWordLines, active) {
        if (!active) return@LaunchedEffect
        val raw = lyrics.text
        val separate = effectiveStructured()
        val translation = if (separate) translated.text else ""
        val length = raw.length + translation.length
        status = when {
            raw.isBlank() && parsedWordLines.isEmpty() -> if (separate) context.getString(R.string.edit_lyrics_then_save)
            else context.getString(R.string.paste_type_or_import_lrc_lyrics)
            length > CustomLyricsStore.MAX_LENGTH -> context.getString(R.string.lyrics_character_limit, CustomLyricsStore.MAX_LENGTH / 1000)
            else -> ""
        }
        if ((raw.isBlank() && parsedWordLines.isEmpty()) || length > CustomLyricsStore.MAX_LENGTH) return@LaunchedEffect
        delay(120)
        val parsed = withContext(Dispatchers.IO) {
            if (separate) CustomLyricsStore.parse(raw, translation) else CustomLyricsStore.parse(raw)
        }
        status = formatEditorParseStatus(context, parsed, separate, parsedWordLines.isNotEmpty())
    }

    BackHandler(enabled = active) { leave() }

    val screenTitle = when {
        editingId != null && route.kind != "source-editor" -> context.getString(R.string.edit_custom_lyrics)
        route.kind == "cached-editor" -> context.getString(R.string.edit_cached_version)
        else -> context.getString(R.string.add_custom_lyrics)
    }

    val translationTabLabel = if (translated.text.isNotBlank()) {
        "${context.getString(R.string.translation)} ·"
    } else {
        context.getString(R.string.translation)
    }
    val wordsTabLabel = if (parsedWordLines.isNotEmpty()) {
        context.getString(R.string.word_timing_tab_count, parsedWordLines.size)
    } else {
        context.getString(R.string.word_timing_tab)
    }

    CollapsingSettingsScaffold(
        title = screenTitle,
        onBack = ::leave,
        actions = {
            TextButton(
                enabled = loaded && !saving && (!effectiveStructured() || originalLoaded),
                onClick = ::save,
            ) {
                Text(if (saving) context.getString(R.string.saving) else context.getString(R.string.save))
            }
        },
    ) {
        SettingsGroup(context.getString(R.string.song_details), items = listOf({
            Column {
                LibraryField(context.getString(R.string.song_title_required), title, { title = it }, loaded && !saving)
                LibraryField(context.getString(R.string.artist_optional_match_any), artist, { artist = it }, loaded && !saving)
            }
        }))

        EditorStatusBanner(
            status = if (!loaded) context.getString(R.string.loading_lyrics) else status,
            message = message,
        )

        Spacer(Modifier.height(10.dp))

        SegmentedPillBar(
            selected = activeTab,
            options = listOf(
                EDITOR_TAB_ORIGINAL to context.getString(R.string.original),
                EDITOR_TAB_TRANSLATION to translationTabLabel,
                EDITOR_TAB_WORDS to wordsTabLabel,
            ),
            enabled = loaded && !saving,
            onSelect = { activeTab = it },
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TextButton(enabled = loaded && !saving && !importing, onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                Text(if (importing) context.getString(R.string.importing) else context.getString(R.string.import_lrc_yrc))
            }
            TextButton(enabled = loaded && !saving, onClick = ::pasteFromClipboard) {
                Text(context.getString(R.string.paste_lyrics))
            }
            TextButton(enabled = loaded && !saving, onClick = { showShiftDialog = true }) {
                Text(context.getString(R.string.shift_timestamps))
            }
        }

        Spacer(Modifier.height(4.dp))

        when (activeTab) {
            EDITOR_TAB_WORDS -> {
                WordLyricsEditorSection(
                    wordLyrics = wordLyrics,
                    parsedLines = parsedWordLines,
                    enabled = loaded && !saving,
                    onWordLyricsChange = {
                        wordLyrics = it
                        wordLyricsEdited = true
                        structured = true
                    },
                    onUpdateVisualLine = ::updateVisualWordLine,
                    onGenerateTemplate = ::generateWordTemplate,
                    onFocusChange = {
                        editingWords = it
                        if (it) {
                            focused = false
                            editingTranslation = false
                        }
                    },
                )
            }
            EDITOR_TAB_TRANSLATION -> {
                OutlinedTextField(
                    value = translated,
                    onValueChange = {
                        translated = it
                        if (it.text.isNotBlank()) structured = true
                    },
                    enabled = loaded && !saving,
                    label = { Text(context.getString(R.string.translation_optional)) },
                    minLines = 10,
                    maxLines = Int.MAX_VALUE,
                    supportingText = { Text(context.getString(R.string.translation_timestamp_hint)) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().onFocusChanged {
                        editingTranslation = it.isFocused
                        if (it.isFocused) {
                            focused = false
                            editingWords = false
                        }
                    },
                )
            }
            else -> {
                OutlinedTextField(
                    value = lyrics,
                    onValueChange = {
                        lyrics = it
                        lineLyricsEdited = true
                    },
                    enabled = loaded && !saving,
                    label = {
                        Text(
                            if (effectiveStructured()) context.getString(R.string.lyrics_lrc_or_plain_text)
                            else context.getString(R.string.timed_lrc_lyrics),
                        )
                    },
                    minLines = 10,
                    maxLines = Int.MAX_VALUE,
                    placeholder = {
                        Text(
                            if (effectiveStructured()) context.getString(R.string.lrc_example)
                            else context.getString(R.string.bilingual_lrc_example),
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) {
                            editingTranslation = false
                            editingWords = false
                        }
                    },
                )
            }
        }

        if (editingId != null) {
            Spacer(Modifier.height(16.dp))
            LibraryAction(context.getString(R.string.delete_custom_lyrics_action), loaded && !saving) {
                val id = editingId ?: return@LibraryAction
                confirmation = LibraryConfirmation(
                    context.getString(R.string.delete_custom_lyrics),
                    context.getString(R.string.resume_song_auto_match, title),
                    context.getString(R.string.confirm_deletion),
                ) {
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { CustomLyricsStore.delete(context, id) }
                            LyricsOverlayService.instance?.reloadCustomLyrics()
                            onBack()
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            message = context.getString(R.string.delete_failed)
                        }
                    }
                }
            }
        }
    }

    if (showShiftDialog && active) {
        LyricOffsetInputDialog(
            title = context.getString(R.string.shift_timestamps_title),
            hint = context.getString(R.string.shift_timestamps_hint),
            initialOffsetMs = 0,
            onDismiss = { showShiftDialog = false },
            onConfirm = { deltaMs ->
                showShiftDialog = false
                shiftAllTimestamps(deltaMs)
            },
        )
    }

    LibraryConfirmationDialog(confirmation) { confirmation = null }
}

@Composable
private fun EditorStatusBanner(status: String, message: String) {
    if (status.isBlank() && message.isBlank()) return
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (status.isNotBlank()) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (message.isNotBlank()) {
                Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
