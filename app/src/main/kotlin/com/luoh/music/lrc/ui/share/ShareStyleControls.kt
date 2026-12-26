package com.luoh.music.lrc.ui.share

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.luoh.music.lrc.R

@Composable
internal fun ShareStyleControls(options: LyricShareOptions, hasCover: Boolean, enabled: Boolean,
                                onChange: (LyricShareOptions) -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            ShareChoices(R.string.share_background, ShareBackground.entries, options.background, { it.label }, enabled) {
                onChange(options.copy(background = it))
            }
            if (hasCover) ShareChoices(R.string.share_album_cover, SharePlacement.entries, options.cover, { it.label }, enabled) {
                onChange(options.copy(cover = it))
            }
            ShareChoices(R.string.share_app_mark, SharePlacement.entries, options.mark, { it.label }, enabled) {
                onChange(options.copy(mark = it))
            }
            ShareChoices(R.string.share_text_size, ShareTextSize.entries, options.textSize, { it.label }, enabled) {
                onChange(options.copy(textSize = it))
            }
            ShareChoices(R.string.share_alignment, ShareAlignment.entries, options.alignment, { it.label }, enabled) {
                onChange(options.copy(alignment = it))
            }
            ShareOption(stringResource(R.string.share_song_info), options.showSong, enabled) { onChange(options.copy(showSong = it)) }
            ShareOption(stringResource(R.string.share_serif_font), options.serif, enabled) { onChange(options.copy(serif = it)) }
        }
    }
}

@Composable
private fun <T> ShareChoices(title: Int, choices: List<T>, selected: T, label: (T) -> Int,
                            enabled: Boolean, onSelect: (T) -> Unit) {
    Text(stringResource(title), style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { choice ->
            FilterChip(selected = selected == choice, onClick = { onSelect(choice) }, enabled = enabled,
                label = { Text(stringResource(label(choice))) })
        }
    }
}
