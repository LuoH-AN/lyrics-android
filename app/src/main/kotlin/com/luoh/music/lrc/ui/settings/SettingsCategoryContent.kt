package com.luoh.music.lrc.ui.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.luoh.music.lrc.LyricsOverlayService
import com.luoh.music.lrc.R
import com.luoh.music.lrc.ui.agora.CollapsingSettingsScaffold
import com.luoh.music.lrc.ui.agora.LocalSettingsScrollRetentionActive
import com.luoh.music.lrc.ui.home.HomeLyricsPrefs
import com.luoh.music.lrc.ui.home.HomeMotionPrefs
import com.luoh.music.lrc.ui.navigation.ComposeRoute
import com.luoh.music.lrc.ui.theme.ThemePrefs

@Composable
internal fun SettingsCategoryContent(
    category: String,
    onNavigate: (ComposeRoute) -> Unit,
    onBack: () -> Unit,
) {
    val normalizedCategory = category.uppercase(java.util.Locale.ROOT)
    val context = LocalContext.current
    val overlayPrefs = remember(context) {
        context.getSharedPreferences(LyricsOverlayService.PREFS_NAME, Context.MODE_PRIVATE)
    }
    val appPrefs = remember(context) {
        context.getSharedPreferences(ThemePrefs.PREFS, Context.MODE_PRIVATE)
    }
    val alignmentPrefs = remember(context) {
        context.getSharedPreferences(HomeLyricsPrefs.PREFS, Context.MODE_PRIVATE)
    }
    val motionPrefs = remember(context) {
        context.getSharedPreferences(HomeMotionPrefs.PREFS, Context.MODE_PRIVATE)
    }
    val revision = settingsPreferenceRevision(overlayPrefs, appPrefs, alignmentPrefs, motionPrefs)
    val title = remember(normalizedCategory) {
        when (normalizedCategory) {
            "ACCESS" -> context.getString(R.string.permissions_and_controls)
            "OVERLAY" -> context.getString(R.string.lyrics_overlay_appearance)
            "SYNC" -> context.getString(R.string.lyrics_sync)
            "LYRICS" -> context.getString(R.string.lyrics_and_translation)
            "APPEARANCE" -> context.getString(R.string.app_appearance)
            "HOME" -> context.getString(R.string.home_screen_lyrics)
            "MOTION" -> context.getString(R.string.scrolling_animation)
            "ABOUT" -> context.getString(R.string.about)
            else -> context.getString(R.string.settings)
        }
    }
    CollapsingSettingsScaffold(title = title, onBack = onBack) {
        when (normalizedCategory) {
            "ACCESS" -> DesktopAccessSettings(context)
            "OVERLAY" -> DesktopAppearanceSettings(context, overlayPrefs, revision)
            "SYNC" -> LyricsSyncSettings(context, overlayPrefs, revision, onNavigate)
            "LYRICS" -> LyricsContentSettings(context, overlayPrefs, revision, onNavigate)
            "APPEARANCE" -> AppAppearanceSettings(context, appPrefs, revision)
            "HOME" -> HomeAlignmentSettings(context, revision, onNavigate = onNavigate)
            "MOTION" -> HomeMotionSettings(context, revision)
            "ABOUT" -> AboutSettings(context, onNavigate)
        }
    }
}

@Composable
internal fun settingsPreferenceRevision(vararg prefs: SharedPreferences): Int {
    var revision by remember { mutableIntStateOf(0) }
    val active = LocalSettingsScrollRetentionActive.current
    DisposableEffect(prefs.toList(), active) {
        if (!active) return@DisposableEffect onDispose { }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        prefs.forEach { it.registerOnSharedPreferenceChangeListener(listener) }
        revision++
        onDispose { prefs.forEach { it.unregisterOnSharedPreferenceChangeListener(listener) } }
    }
    return revision
}
