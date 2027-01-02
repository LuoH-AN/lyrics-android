package com.luoh.music.lrc.ui.home

import android.content.Context

data class HomeLyricAppearance(
    val fontSize: Int = 28,
    val translationSize: Int = 17,
    val fontWeight: Int = 500,
    val lineSpacing: Int = 10,
) {
    fun normalized() = copy(fontSize = fontSize.coerceIn(16, 48),
        translationSize = translationSize.coerceIn(12, 32),
        fontWeight = fontWeight.coerceIn(300, 800) / 100 * 100,
        lineSpacing = lineSpacing.coerceIn(0, 28))
}

/** Direct reading defaults; saved appearance and mode choices take precedence. */
object HomeLyricsPrefs {
    const val PREFS = "home_lyrics_v1"
    const val KEY_ALIGNMENT = "alignment"
    const val KEY_ALBUM_BACKGROUND = "album_background"
    const val KEY_ALBUM_BACKGROUND_BLUR = "album_background_blur"
    const val KEY_FLOWING_BACKGROUND = "flowing_background"
    const val KEY_MUSIC_REACTIVE_BACKGROUND = "music_reactive_background"
    const val KEY_FOCUS_POSITION = "focus_position_percent"
    const val DEFAULT_FOCUS_POSITION = 50
    const val DEFAULT_ALBUM_BACKGROUND_BLUR = 50
    const val KEY_COVER_SHAPE = "cover_shape"
    const val COVER_SHAPE_CIRCLE = "circle"
    const val COVER_SHAPE_ROUNDED = "rounded"
    const val COVER_SHAPE_SQUARE = "square"
    const val COVER_SHAPE_PETAL = "petal"
    const val KEY_FONT_SIZE = "font_size"
    const val KEY_TRANSLATION_SIZE = "translation_size"
    const val KEY_FONT_WEIGHT = "font_weight"
    const val KEY_LINE_SPACING = "line_spacing"
    const val KEY_DISPLAY_MODE = "display_mode"
    const val KEY_IMMERSIVE_KEEP_AWAKE = "immersive_keep_awake"
    const val SCROLL = "scroll"
    const val POP = "pop"
    const val LEFT = "left"
    const val CENTER = "center"
    const val RIGHT = "right"

    fun immersiveKeepAwake(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_IMMERSIVE_KEEP_AWAKE, true)

    fun saveImmersiveKeepAwake(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_IMMERSIVE_KEEP_AWAKE, enabled).apply()
    }

    fun displayMode(context: Context): String =
        if (context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DISPLAY_MODE, POP) == POP) POP else SCROLL

    fun saveDisplayMode(context: Context, mode: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_DISPLAY_MODE, if (mode == POP) POP else SCROLL).apply()
    }

    fun appearance(context: Context): HomeLyricAppearance {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val defaults = HomeLyricAppearance()
        return HomeLyricAppearance(prefs.getInt(KEY_FONT_SIZE, defaults.fontSize),
            prefs.getInt(KEY_TRANSLATION_SIZE, defaults.translationSize),
            prefs.getInt(KEY_FONT_WEIGHT, defaults.fontWeight),
            prefs.getInt(KEY_LINE_SPACING, defaults.lineSpacing)).normalized()
    }

    fun saveAppearance(context: Context, value: HomeLyricAppearance) {
        val style = value.normalized()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_FONT_SIZE, style.fontSize).putInt(KEY_TRANSLATION_SIZE, style.translationSize)
            .putInt(KEY_FONT_WEIGHT, style.fontWeight).putInt(KEY_LINE_SPACING, style.lineSpacing).apply()
    }

    fun albumBackground(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getInt("background_revision", 0) < 1) {
            prefs.edit().putBoolean(KEY_ALBUM_BACKGROUND, false).putInt("background_revision", 1).apply()
            return false
        }
        return prefs.getBoolean(KEY_ALBUM_BACKGROUND, false)
    }

    fun saveAlbumBackground(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ALBUM_BACKGROUND, enabled).putInt("background_revision", 1).apply()
    }

    fun albumBackgroundBlur(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_ALBUM_BACKGROUND_BLUR, DEFAULT_ALBUM_BACKGROUND_BLUR)
            .coerceIn(0, 100)

    fun saveAlbumBackgroundBlur(context: Context, percent: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_ALBUM_BACKGROUND_BLUR, percent.coerceIn(0, 100)).apply()
    }

    fun flowingBackground(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_FLOWING_BACKGROUND, false)

    fun saveFlowingBackground(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_FLOWING_BACKGROUND, enabled).apply()
    }

    fun musicReactiveBackground(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_MUSIC_REACTIVE_BACKGROUND, false)

    fun saveMusicReactiveBackground(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_MUSIC_REACTIVE_BACKGROUND, enabled).apply()
    }

    fun focusPosition(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_FOCUS_POSITION, DEFAULT_FOCUS_POSITION).coerceIn(10, 90)

    fun saveFocusPosition(context: Context, percent: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_FOCUS_POSITION, percent.coerceIn(10, 90)).apply()
    }

    fun normalizeCoverShape(value: String?): String = when (value) {
        COVER_SHAPE_CIRCLE, COVER_SHAPE_ROUNDED, COVER_SHAPE_SQUARE, COVER_SHAPE_PETAL -> value
        else -> COVER_SHAPE_CIRCLE
    }

    fun coverShape(context: Context): String =
        normalizeCoverShape(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_COVER_SHAPE, COVER_SHAPE_CIRCLE))

    fun saveCoverShape(context: Context, shape: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_COVER_SHAPE, normalizeCoverShape(shape)).apply()
    }

    fun alignment(context: Context): String {
        val value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ALIGNMENT, CENTER)
        return when (value) {
            LEFT, CENTER, RIGHT -> value ?: CENTER
            else -> CENTER
        }
    }

    fun save(context: Context, value: String) {
        val normalized = when (value) {
            LEFT, CENTER, RIGHT -> value
            else -> CENTER
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_ALIGNMENT, normalized)
            .apply()
    }
}
