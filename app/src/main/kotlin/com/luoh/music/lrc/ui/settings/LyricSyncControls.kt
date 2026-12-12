package com.luoh.music.lrc.ui.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luoh.music.lrc.LyricsOverlayService
import com.luoh.music.lrc.R
import com.luoh.music.lrc.data.lyrics.LyricOffsetMemory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToLong

internal val LYRIC_OFFSET_STEP_OPTIONS_MS = listOf(100, 500, 1_000, 5_000)

internal fun formatStepSecondsLabel(context: Context, stepMs: Int): String {
    val value = if (stepMs % 1000 == 0) (stepMs / 1000).toString() else String.format(Locale.US, "%.1f", stepMs / 1000.0)
    return context.getString(R.string.sync_step_seconds, value)
}

internal fun formatOffsetSecondsInput(offsetMs: Int): String {
    if (offsetMs == 0) return "0"
    val seconds = offsetMs / 1000.0
    val formatted = String.format(Locale.US, "%.3f", seconds).trimEnd('0').trimEnd('.')
    return if (formatted == "-0") "0" else formatted
}

internal fun parseOffsetSecondsToMs(input: String): Int? {
    val normalized = input.trim()
        .replace('－', '-')
        .replace('—', '-')
        .replace('＋', '+')
        .replace('。', '.')
        .replace('，', '.')
        .replace(',', '.')
    val seconds = normalized.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
    val millis = (seconds * 1000.0).roundToLong()
    if (millis < Int.MIN_VALUE || millis > Int.MAX_VALUE) return null
    return millis.toInt()
}

@Stable
internal class LyricOffsetController(
    private val context: Context,
    private val memory: LyricOffsetMemory,
    private val scope: CoroutineScope,
    initialSong: LyricOffsetMemory.Song?,
) {
    private val writes = Mutex()
    private var pendingWrites = 0
    var activeSong by mutableStateOf(initialSong)
        private set
    var offsetMs by mutableIntStateOf(initialSong?.let(memory::read) ?: 0)
        private set

    val available: Boolean get() = activeSong != null

    fun syncFromStorage(song: LyricOffsetMemory.Song?) {
        val songChanged = song?.key != activeSong?.key
        activeSong = song
        if (songChanged || pendingWrites == 0) {
            offsetMs = song?.let(memory::read) ?: 0
        }
    }

    fun resetPending() {
        pendingWrites = 0
    }

    fun shift(deltaMs: Int) {
        apply(LyricOffsetMemory.shift(offsetMs, deltaMs))
    }

    fun apply(value: Int) {
        val song = activeSong ?: return
        offsetMs = value
        pendingWrites++
        memory.writeImmediateOffset(song, value)
        scope.launch {
            try {
                writes.withLock {
                    if (value == offsetMs) {
                        withContext(Dispatchers.IO) {
                            memory.save(song, value, updateDisplayedOffset = true)
                        }
                        settingsOverlayAction(context, LyricsOverlayService.ACTION_SET_LYRIC_OFFSET) {
                            putExtra(LyricsOverlayService.EXTRA_LYRIC_OFFSET_MS, value)
                            putExtra(LyricsOverlayService.EXTRA_LYRIC_OFFSET_MEMORY_KEY, song.key)
                        }
                    }
                }
            } finally {
                pendingWrites = (pendingWrites - 1).coerceAtLeast(0)
            }
        }
    }
}

@Composable
internal fun rememberLyricOffsetController(
    context: Context,
    prefs: SharedPreferences,
    revision: Int,
    screenActive: Boolean,
): LyricOffsetController {
    val memory = remember(prefs) { LyricOffsetMemory(prefs) }
    val scope = rememberSettingsBusinessScope()
    val song = remember(revision) { memory.activeSong() }
    val controller = remember(context, memory, scope) {
        LyricOffsetController(context, memory, scope, song)
    }
    LaunchedEffect(screenActive) {
        if (!screenActive) controller.resetPending()
    }
    LaunchedEffect(revision, song?.key) {
        controller.syncFromStorage(song)
    }
    return controller
}

@Composable
internal fun LyricOffsetStepChips(
    selectedStepMs: Int,
    enabled: Boolean,
    onSelectStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val options = remember(context) {
        LYRIC_OFFSET_STEP_OPTIONS_MS.map { step -> step.toString() to formatStepSecondsLabel(context, step) }
    }
    SegmentedPillBar(
        selected = selectedStepMs.toString(),
        options = options,
        enabled = enabled,
        fillWidth = true,
        modifier = modifier,
        onSelect = { selected -> selected.toIntOrNull()?.let(onSelectStep) },
    )
}

@Composable
internal fun LyricOffsetActionRow(
    offsetMs: Int,
    stepMs: Int,
    enabled: Boolean,
    onShift: (Int) -> Unit,
    onReset: () -> Unit,
    onCustomInput: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = { onShift(-stepMs) },
                enabled = enabled,
                modifier = Modifier.weight(1f),
            ) { Text(context.getString(R.string.later)) }
            FilledTonalButton(
                onClick = { onShift(stepMs) },
                enabled = enabled,
                modifier = Modifier.weight(1f),
            ) { Text(context.getString(R.string.earlier)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onReset,
                enabled = enabled && offsetMs != 0,
                modifier = Modifier.weight(1f),
            ) { Text(context.getString(R.string.reset)) }
            if (onCustomInput != null) {
                OutlinedButton(
                    onClick = onCustomInput,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                ) { Text(context.getString(R.string.custom_offset)) }
            }
        }
    }
}

@Composable
internal fun LyricOffsetInputDialog(
    title: String,
    hint: String,
    initialOffsetMs: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val context = LocalContext.current
    var text by rememberSaveable(initialOffsetMs) { mutableStateOf(formatOffsetSecondsInput(initialOffsetMs)) }
    val parsed = parseOffsetSecondsToMs(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(context.getString(R.string.offset_seconds_label)) },
                    placeholder = { Text("1.5 / -2") },
                    singleLine = true,
                    isError = text.isNotBlank() && parsed == null,
                    supportingText = if (text.isNotBlank() && parsed == null) {
                        { Text(context.getString(R.string.invalid_offset_number)) }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsed != null,
                onClick = { parsed?.let(onConfirm) },
            ) { Text(context.getString(R.string.apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(context.getString(R.string.cancel)) }
        },
    )
}
