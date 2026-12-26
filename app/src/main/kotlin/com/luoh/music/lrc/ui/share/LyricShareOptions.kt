package com.luoh.music.lrc.ui.share

import android.content.Context
import com.luoh.music.lrc.R

internal enum class ShareBackground(val label: Int) {
    Album(R.string.share_background_album), Paper(R.string.share_background_paper),
    Midnight(R.string.share_background_midnight), Gradient(R.string.share_background_gradient),
}

internal enum class SharePlacement(val label: Int) {
    Top(R.string.share_position_top), Bottom(R.string.share_position_bottom), Hidden(R.string.share_position_hidden),
}

internal enum class ShareTextSize(val label: Int, val scale: Float) {
    Small(R.string.share_size_small, .8f), Medium(R.string.share_size_medium, 1f), Large(R.string.share_size_large, 1.2f),
}

internal enum class ShareAlignment(val label: Int) {
    Left(R.string.share_align_left), Center(R.string.share_align_center), Right(R.string.share_align_right),
}

internal data class LyricShareOptions(
    val background: ShareBackground = ShareBackground.Album,
    val cover: SharePlacement = SharePlacement.Hidden,
    val mark: SharePlacement = SharePlacement.Bottom,
    val textSize: ShareTextSize = ShareTextSize.Medium,
    val alignment: ShareAlignment = ShareAlignment.Center,
    val showSong: Boolean = true,
    val serif: Boolean = true,
) {
    fun save(context: Context) {
        context.getSharedPreferences("lyric_share_style", Context.MODE_PRIVATE).edit()
            .putString("background", background.name).putString("cover", cover.name)
            .putString("mark", mark.name).putString("text_size", textSize.name)
            .putString("alignment", alignment.name).putBoolean("show_song", showSong)
            .putBoolean("serif", serif).apply()
    }

    companion object {
        fun load(context: Context): LyricShareOptions {
            val prefs = context.getSharedPreferences("lyric_share_style", Context.MODE_PRIVATE)
            val defaults = LyricShareOptions()
            return defaults.copy(
                background = ShareBackground.entries.firstOrNull { it.name == prefs.getString("background", null) } ?: defaults.background,
                cover = SharePlacement.entries.firstOrNull { it.name == prefs.getString("cover", null) } ?: defaults.cover,
                mark = SharePlacement.entries.firstOrNull { it.name == prefs.getString("mark", null) } ?: defaults.mark,
                textSize = ShareTextSize.entries.firstOrNull { it.name == prefs.getString("text_size", null) } ?: defaults.textSize,
                alignment = ShareAlignment.entries.firstOrNull { it.name == prefs.getString("alignment", null) } ?: defaults.alignment,
                showSong = prefs.getBoolean("show_song", true), serif = prefs.getBoolean("serif", true),
            )
        }
    }
}
