package com.luoh.music.lrc.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luoh.music.lrc.R
import com.luoh.music.lrc.lyrics.LyricLine
import com.luoh.music.lrc.lyrics.LyricWord
import com.luoh.music.lrc.ui.agora.LocalAgoraMotionPolicy
import com.luoh.music.lrc.ui.agora.LocalSettingsScrollRetentionActive
import com.luoh.music.lrc.ui.agora.SettingsGroup
import com.luoh.music.lrc.ui.home.HomeLyricAppearance
import com.luoh.music.lrc.ui.home.HomeMotionPrefs
import com.luoh.music.lrc.ui.home.KaraokeLyricText
import com.luoh.music.lrc.ui.home.ScrollingCharacterMotion
import com.luoh.music.lrc.ui.icons.filled.Animation
import com.luoh.music.lrc.ui.icons.filled.BlurOn
import com.luoh.music.lrc.ui.icons.filled.Layers
import com.luoh.music.lrc.ui.icons.filled.Speed
import com.luoh.music.lrc.ui.icons.filled.TextFields
import com.luoh.music.lrc.ui.navigation.ComposeRoute

@Composable
internal fun ScrollingLyricSettings(
    context: Context,
    revision: Int,
    appearance: HomeLyricAppearance,
    onNavigate: (ComposeRoute) -> Unit = {},
) {
    val motion = remember(revision) { HomeMotionPrefs.style(context).characterMotion }
    fun save(transform: (ScrollingCharacterMotion) -> ScrollingCharacterMotion) {
        val style = HomeMotionPrefs.style(context)
        HomeMotionPrefs.save(context, style.copy(characterMotion = transform(style.characterMotion)))
    }
    SettingsGroup(
        title = context.getString(R.string.scrolling_mode),
        items = buildList<@Composable () -> Unit> {
            add {
                SettingsSwitchItem(
                    title = context.getString(R.string.floating_highlights),
                    summary = context.getString(R.string.applies_to_word_timed_lyrics),
                    icon = Icons.Default.TextFields,
                    checked = motion.enabled,
                ) { enabled -> save { it.copy(enabled = enabled) } }
            }
            if (motion.enabled) {
                add { ScrollingLyricPreview(motion, appearance) }
                add {
                    SettingsSwitchItem(
                        title = context.getString(R.string.hold_after_float),
                        icon = Icons.Default.Layers,
                        checked = motion.holdAfterFloat,
                    ) { enabled -> save { it.copy(holdAfterFloat = enabled) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.float_height),
                        value = motion.liftDp,
                        range = ScrollingCharacterMotion.LIFT_RANGE,
                        unit = "dp",
                        icon = Icons.Default.Layers,
                    ) { value -> save { it.copy(liftDp = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.glow_intensity),
                        value = motion.glowPercent,
                        range = ScrollingCharacterMotion.GLOW_RANGE,
                        step = 5,
                        icon = Icons.Default.BlurOn,
                    ) { value -> save { it.copy(glowPercent = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.rise_duration),
                        value = motion.durationMs,
                        range = ScrollingCharacterMotion.DURATION_RANGE,
                        step = 50,
                        unit = "ms",
                        icon = Icons.Default.Speed,
                    ) { value -> save { it.copy(durationMs = value) } }
                }
            }
            add {
                SettingsNavigationItem(
                    title = context.getString(R.string.scrolling_animation),
                    summary = context.getString(R.string.settings_motion_summary),
                    icon = Icons.Default.Animation,
                    showChevron = true,
                ) { onNavigate(ComposeRoute("category", category = "motion")) }
            }
        },
    )
}

@Composable
private fun ScrollingLyricPreview(motion: ScrollingCharacterMotion, appearance: HomeLyricAppearance) {
    val context = LocalContext.current
    val line = remember {
        LyricLine(
            0L,
            context.getString(R.string.scrolling_preview_line),
            words = listOf(
                LyricWord(0L, 380L, context.getString(R.string.scrolling_preview_word_one)),
                LyricWord(380L, 460L, context.getString(R.string.scrolling_preview_word_two)),
                LyricWord(840L, 600L, context.getString(R.string.scrolling_preview_word_three)),
                LyricWord(1440L, 1650L, context.getString(R.string.scrolling_preview_word_four)),
            ),
        )
    }
    val position = remember { mutableLongStateOf(3090L) }
    val previewActive = LocalSettingsScrollRetentionActive.current && LocalAgoraMotionPolicy.current.allowContinuousMotion
    LaunchedEffect(previewActive) {
        if (!previewActive) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) withFrameMillis { position.longValue = (it - start) % 3900L }
    }
    KaraokeLyricText(
        line.text,
        line,
        position,
        fullySung = !previewActive,
        active = previewActive,
        wordTiming = true,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        appearance = appearance,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
        characterMotion = motion.takeIf { previewActive },
    )
}
