package com.luoh.music.lrc.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.luoh.music.lrc.R
import com.luoh.music.lrc.data.lyrics.WordLyricsCodec
import com.luoh.music.lrc.lyrics.LyricLine
import com.luoh.music.lrc.lyrics.LyricWord

private const val WORD_MODE_VISUAL = 0
private const val WORD_MODE_SOURCE = 1

private data class EditableWordDraft(
    val id: Int,
    val text: String,
    val startMs: String,
    val durationMs: String,
)

@Composable
internal fun WordLyricsEditorSection(
    wordLyrics: TextFieldValue,
    parsedLines: List<LyricLine>,
    enabled: Boolean,
    onWordLyricsChange: (TextFieldValue) -> Unit,
    onUpdateVisualLine: (lineIndex: Int, original: LyricLine, updated: LyricLine) -> Unit,
    onGenerateTemplate: () -> Unit,
    onSyncToLyrics: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    var mode by rememberSaveable { mutableIntStateOf(WORD_MODE_VISUAL) }
    var editingLineIndex by remember { mutableStateOf<Int?>(null) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = mode == WORD_MODE_VISUAL,
                onClick = { mode = WORD_MODE_VISUAL },
                enabled = enabled,
                label = { Text(context.getString(R.string.word_timing_visual_mode)) },
            )
            FilterChip(
                selected = mode == WORD_MODE_SOURCE,
                onClick = { mode = WORD_MODE_SOURCE },
                enabled = enabled,
                label = { Text(context.getString(R.string.word_timing_source_mode)) },
            )
            if (parsedLines.isNotEmpty()) {
                TextButton(enabled = enabled, onClick = onSyncToLyrics) {
                    Text(context.getString(R.string.sync_words_to_lyrics))
                }
            } else {
                TextButton(enabled = enabled, onClick = onGenerateTemplate) {
                    Text(context.getString(R.string.generate_word_template))
                }
            }
        }

        if (mode == WORD_MODE_SOURCE) {
            OutlinedTextField(
                value = wordLyrics,
                onValueChange = onWordLyricsChange,
                enabled = enabled,
                label = { Text(context.getString(R.string.word_timing_source_label)) },
                supportingText = { Text(context.getString(R.string.word_timing_source_hint)) },
                minLines = 10,
                maxLines = Int.MAX_VALUE,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth().onFocusChanged { onFocusChange(it.isFocused) },
            )
        } else if (parsedLines.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (wordLyrics.text.isBlank()) context.getString(R.string.word_timing_empty_hint)
                        else context.getString(R.string.word_timing_parse_invalid),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (wordLyrics.text.isBlank()) {
                            TextButton(enabled = enabled, onClick = onGenerateTemplate) {
                                Text(context.getString(R.string.generate_word_template))
                            }
                        } else {
                            TextButton(enabled = enabled, onClick = { mode = WORD_MODE_SOURCE }) {
                                Text(context.getString(R.string.word_timing_source_mode))
                            }
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                parsedLines.forEachIndexed { index, line ->
                    WordLineCard(
                        line = line,
                        enabled = enabled,
                        onClick = { editingLineIndex = index },
                    )
                }
            }
        }
    }

    val index = editingLineIndex
    val targetLine = index?.let(parsedLines::getOrNull)
    if (index != null && targetLine != null) {
        WordLineEditDialog(
            line = targetLine,
            onDismiss = { editingLineIndex = null },
            onSave = { updated ->
                editingLineIndex = null
                onUpdateVisualLine(index, targetLine, updated)
            },
        )
    }
}

@Composable
private fun WordLineCard(
    line: LyricLine,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val segmented = remember(line.words) {
        line.words.joinToString(" · ") { it.text.trim().ifEmpty { it.text } }
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = WordLyricsCodec.formatTime(line.startMs),
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "${context.getString(R.string.word_line_count_badge, line.words.size)} · ${context.getString(R.string.edit)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = segmented,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun WordLineEditDialog(
    line: LyricLine,
    onDismiss: () -> Unit,
    onSave: (LyricLine) -> Unit,
) {
    val context = LocalContext.current
    var nextId by remember(line) { mutableIntStateOf(line.words.size) }
    val drafts = remember(line) {
        mutableStateListOf<EditableWordDraft>().apply {
            line.words.forEachIndexed { index, word ->
                add(EditableWordDraft(index, word.text, word.startMs.toString(), word.durationMs.toString()))
            }
        }
    }

    val validWords = drafts.mapNotNull { draft ->
        val start = draft.startMs.trim().toLongOrNull()?.takeIf { it >= 0L } ?: return@mapNotNull null
        val duration = draft.durationMs.trim().toLongOrNull()?.takeIf { it >= 0L } ?: return@mapNotNull null
        if (draft.text.isEmpty()) return@mapNotNull null
        LyricWord(start, duration, draft.text)
    }
    val allValid = drafts.isNotEmpty() && validWords.size == drafts.size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("${context.getString(R.string.edit_word_line_title)} ${WordLyricsCodec.formatTime(line.startMs)}")
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                drafts.forEachIndexed { idx, draft ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = draft.text,
                                    onValueChange = { value -> drafts[idx] = draft.copy(text = value) },
                                    label = { Text(context.getString(R.string.word_text_label)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                if (drafts.size > 1) {
                                    TextButton(onClick = { drafts.removeAt(idx) }) {
                                        Text(context.getString(R.string.delete))
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = draft.startMs,
                                    onValueChange = { value -> drafts[idx] = draft.copy(startMs = value.filter(Char::isDigit)) },
                                    label = { Text(context.getString(R.string.word_start_ms_label)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = draft.durationMs,
                                    onValueChange = { value -> drafts[idx] = draft.copy(durationMs = value.filter(Char::isDigit)) },
                                    label = { Text(context.getString(R.string.word_duration_ms_label)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                TextButton(
                    onClick = {
                        val last = drafts.lastOrNull()
                        val lastStart = last?.startMs?.toLongOrNull() ?: line.startMs
                        val lastDur = last?.durationMs?.toLongOrNull() ?: 300L
                        val newStart = lastStart + lastDur
                        drafts.add(EditableWordDraft(nextId++, "", newStart.toString(), "300"))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("+ ${context.getString(R.string.add_word_item)}")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = allValid,
                onClick = {
                    val sorted = validWords.sortedBy { it.startMs }
                    val newStart = sorted.first().startMs
                    val newEnd = sorted.maxOf { it.startMs + it.durationMs }
                    val fullText = sorted.joinToString("") { it.text }.trim()
                    onSave(LyricLine(newStart, fullText, line.translation, endMs = newEnd, words = sorted))
                },
            ) { Text(context.getString(R.string.apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(context.getString(R.string.cancel)) }
        },
    )
}
