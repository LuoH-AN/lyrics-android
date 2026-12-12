package com.luoh.music.lrc.ui.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.luoh.music.lrc.LyricsOverlayService
import com.luoh.music.lrc.R
import com.luoh.music.lrc.overlay.LyricSyncText
import com.luoh.music.lrc.ui.agora.LocalSettingsScrollRetentionActive
import com.luoh.music.lrc.ui.agora.SettingsGroup
import com.luoh.music.lrc.ui.agora.SettingsItem
import com.luoh.music.lrc.ui.icons.filled.Link
import com.luoh.music.lrc.ui.icons.filled.Lyrics
import com.luoh.music.lrc.ui.icons.filled.Sync
import com.luoh.music.lrc.ui.icons.filled.Timeline
import com.luoh.music.lrc.ui.icons.filled.Translate
import com.luoh.music.lrc.ui.navigation.ComposeRoute

@Composable
internal fun LyricsSyncSettings(context: Context, prefs: SharedPreferences, revision: Int, onNavigate: (ComposeRoute) -> Unit) {
    val screenActive = LocalSettingsScrollRetentionActive.current
    val controller = rememberLyricOffsetController(context, prefs, revision, screenActive)
    var stepMs by rememberSaveable { mutableIntStateOf(100) }
    var showCustomInput by rememberSaveable { mutableStateOf(false) }

    SettingsGroup(title = context.getString(R.string.current_lyrics), items = listOf({
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsItem(
                headlineContent = { Text(LyricSyncText.format(context, controller.offsetMs)) },
                supportingContent = {
                    Text(
                        if (controller.available) context.getString(R.string.sync_step_unlimited_description)
                        else context.getString(R.string.sync_timing_unavailable),
                    )
                },
                leadingContent = { SettingsLeadingIcon(Icons.Default.Sync) },
                startPadding = 0.dp,
                endPadding = 0.dp,
            )
            LyricOffsetStepChips(
                selectedStepMs = stepMs,
                enabled = controller.available,
                onSelectStep = { stepMs = it },
            )
            LyricOffsetActionRow(
                offsetMs = controller.offsetMs,
                stepMs = stepMs,
                enabled = controller.available,
                onShift = controller::shift,
                onReset = { controller.apply(0) },
                onCustomInput = { showCustomInput = true },
            )
        }
    }))
    SettingsGroup(title = context.getString(R.string.saved_sync_offsets), items = listOf({
        SettingsNavigationItem(
            context.getString(R.string.manage_saved_sync_offsets),
            context.getString(R.string.manage_timing_adjustments_for_individual_songs),
            Icons.Default.Timeline,
        ) { onNavigate(ComposeRoute("offsets")) }
    }))

    if (showCustomInput && screenActive && controller.available) {
        LyricOffsetInputDialog(
            title = context.getString(R.string.custom_offset_title),
            hint = context.getString(R.string.custom_offset_hint),
            initialOffsetMs = controller.offsetMs,
            onDismiss = { showCustomInput = false },
            onConfirm = { value ->
                controller.apply(value)
                showCustomInput = false
            },
        )
    }
}

@Composable
internal fun LyricsContentSettings(context: Context, prefs: SharedPreferences, revision: Int, onNavigate: (ComposeRoute) -> Unit) {
    val translation = remember(revision) {
        prefs.getString(LyricsOverlayService.PREF_TRANSLATION_MODE, LyricsOverlayService.TRANSLATION_BILINGUAL).orEmpty()
    }
    SettingsGroup(title = context.getString(R.string.lyrics_display), items = listOf({
        SettingsChoiceItem(context.getString(R.string.translation_display), translation, listOf(
            LyricsOverlayService.TRANSLATION_ORIGINAL to context.getString(R.string.original),
            LyricsOverlayService.TRANSLATION_BILINGUAL to context.getString(R.string.original_and_translation),
            LyricsOverlayService.TRANSLATION_TRANSLATED to context.getString(R.string.translation),
        ), Icons.Default.Translate) { value ->
            prefs.edit().putString(LyricsOverlayService.PREF_TRANSLATION_MODE, value).apply()
            settingsOverlayAction(context, LyricsOverlayService.ACTION_SET_TRANSLATION_MODE) { putExtra(LyricsOverlayService.EXTRA_TRANSLATION_MODE, value) }
        }
    }))
    SettingsGroup(title = context.getString(R.string.manage_lyrics), items = listOf(
        { SettingsNavigationItem(context.getString(R.string.supplemental_translation), context.getString(R.string.translation_services_and_offline_language_packs), Icons.Default.Translate) { onNavigate(ComposeRoute("translation")) } },
        { SettingsNavigationItem(context.getString(R.string.custom_lyrics), context.getString(R.string.import_and_edit_local_lyrics), Icons.Default.Lyrics) { onNavigate(ComposeRoute("custom")) } },
        { SettingsNavigationItem(context.getString(R.string.edit_cached_lyrics), context.getString(R.string.correct_cached_lyrics_and_translations), Icons.Default.Edit) { onNavigate(ComposeRoute("cached")) } },
        { SettingsNavigationItem(context.getString(R.string.lyrics_sources), context.getString(R.string.match_history_and_lyrics_versions), Icons.Default.Link) { onNavigate(ComposeRoute("sources")) } },
    ))
}
