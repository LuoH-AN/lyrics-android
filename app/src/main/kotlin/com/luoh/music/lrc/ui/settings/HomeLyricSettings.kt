package com.luoh.music.lrc.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luoh.music.lrc.R
import com.luoh.music.lrc.ui.agora.SettingsGroup
import com.luoh.music.lrc.ui.agora.SettingsItem
import com.luoh.music.lrc.ui.home.HomeLyricAppearance
import com.luoh.music.lrc.ui.home.HomeLyricsPrefs
import com.luoh.music.lrc.ui.home.pop.PopLyricPreview
import com.luoh.music.lrc.ui.home.pop.PopLyricSchemes
import com.luoh.music.lrc.ui.home.pop.PopLyricsPrefs
import com.luoh.music.lrc.ui.home.pop.PopLyricsStyle
import com.luoh.music.lrc.ui.home.pop.PopStageStyle
import com.luoh.music.lrc.ui.icons.filled.BlurOn
import com.luoh.music.lrc.ui.icons.filled.Contrast
import com.luoh.music.lrc.ui.icons.filled.FormatAlignLeft
import com.luoh.music.lrc.ui.icons.filled.FormatSize
import com.luoh.music.lrc.ui.icons.filled.Layers
import com.luoh.music.lrc.ui.icons.filled.Lyrics
import com.luoh.music.lrc.ui.icons.filled.MotionPhotosOff
import com.luoh.music.lrc.ui.icons.filled.MusicNote
import com.luoh.music.lrc.ui.icons.filled.SettingsBrightness
import com.luoh.music.lrc.ui.icons.filled.Speed
import com.luoh.music.lrc.ui.icons.filled.Style
import com.luoh.music.lrc.ui.icons.filled.Sync
import com.luoh.music.lrc.ui.icons.filled.TextFields
import com.luoh.music.lrc.ui.icons.filled.Timeline
import com.luoh.music.lrc.ui.icons.filled.Translate
import com.luoh.music.lrc.ui.navigation.ComposeRoute

@Composable
internal fun HomeAlignmentSettings(
    context: Context,
    revision: Int,
    onNavigate: (ComposeRoute) -> Unit = {},
) {
    val alignment = remember(revision) { HomeLyricsPrefs.alignment(context) }
    val albumBackground = remember(revision) { HomeLyricsPrefs.albumBackground(context) }
    val albumBackgroundBlur = remember(revision) { HomeLyricsPrefs.albumBackgroundBlur(context) }
    val flowingBackground = remember(revision) { HomeLyricsPrefs.flowingBackground(context) }
    val musicReactiveBackground = remember(revision) { HomeLyricsPrefs.musicReactiveBackground(context) }
    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) HomeLyricsPrefs.saveMusicReactiveBackground(context, true)
        else Toast.makeText(context, R.string.music_reactive_permission_required, Toast.LENGTH_SHORT).show()
    }
    val focusPosition = remember(revision) { HomeLyricsPrefs.focusPosition(context) }
    val coverShape = remember(revision) { HomeLyricsPrefs.coverShape(context) }
    val appearance = remember(revision) { HomeLyricsPrefs.appearance(context) }
    val displayMode = remember(revision) { HomeLyricsPrefs.displayMode(context) }
    val keepAwake = remember(revision) { HomeLyricsPrefs.immersiveKeepAwake(context) }
    fun saveStyle(change: (HomeLyricAppearance) -> HomeLyricAppearance) {
        HomeLyricsPrefs.saveAppearance(context, change(HomeLyricsPrefs.appearance(context)))
    }

    SettingsGroup(
        title = context.getString(R.string.display_mode),
        bottomPadding = 20.dp,
        items = listOf({
            SettingsChoiceItem(
                title = context.getString(R.string.lyrics_display_mode),
                selected = displayMode,
                options = listOf(
                    HomeLyricsPrefs.SCROLL to context.getString(R.string.scrolling),
                    HomeLyricsPrefs.POP to context.getString(R.string.animated),
                ),
                icon = Icons.Default.Lyrics,
            ) { HomeLyricsPrefs.saveDisplayMode(context, it) }
        }, {
            SettingsSliderItem(
                title = context.getString(R.string.current_line_position),
                value = focusPosition,
                range = 10..90,
                unit = "%",
                icon = Icons.Default.Layers,
            ) { HomeLyricsPrefs.saveFocusPosition(context, it) }
        }),
    )

    if (displayMode == HomeLyricsPrefs.POP) {
        PopLyricSettings(context, revision, appearance, albumBackground, ::saveStyle)
    } else {
        ScrollingLyricSettings(context, revision, appearance, onNavigate)
        HomeTypographySettings(
            context = context,
            appearance = appearance,
            alignment = alignment,
            showPreview = true,
            onAlignmentChange = { HomeLyricsPrefs.save(context, it) },
            onStyleChange = ::saveStyle,
        )
    }

    SettingsGroup(
        title = context.getString(R.string.display_and_screen),
        items = buildList<@Composable () -> Unit> {
            add {
                SettingsSwitchItem(
                    title = context.getString(R.string.album_art_background),
                    summary = context.getString(R.string.show_blurred_album_art),
                    icon = Icons.Default.BlurOn,
                    checked = albumBackground,
                ) { HomeLyricsPrefs.saveAlbumBackground(context, it) }
            }
            if (albumBackground) {
                add {
                    SettingsSwitchItem(
                        title = context.getString(R.string.flowing_background),
                        icon = Icons.Default.BlurOn,
                        checked = flowingBackground,
                    ) { HomeLyricsPrefs.saveFlowingBackground(context, it) }
                }
                if (flowingBackground) {
                    add {
                        SettingsSwitchItem(
                            title = context.getString(R.string.music_reactive_background),
                            icon = Icons.Default.MusicNote,
                            checked = musicReactiveBackground,
                        ) { enabled ->
                            if (!enabled || ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                                HomeLyricsPrefs.saveMusicReactiveBackground(context, enabled)
                            else {
                                Toast.makeText(context, R.string.music_reactive_permission_hint, Toast.LENGTH_LONG).show()
                                audioPermission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.album_background_blur),
                        value = albumBackgroundBlur,
                        range = 0..100,
                        step = 5,
                        unit = "%",
                        icon = Icons.Default.BlurOn,
                    ) { HomeLyricsPrefs.saveAlbumBackgroundBlur(context, it) }
                }
            }
            add {
                SettingsChoiceItem(
                    title = context.getString(R.string.cover_icon_shape),
                    selected = coverShape,
                    options = listOf(
                        HomeLyricsPrefs.COVER_SHAPE_CIRCLE to context.getString(R.string.cover_shape_circle),
                        HomeLyricsPrefs.COVER_SHAPE_ROUNDED to context.getString(R.string.cover_shape_rounded),
                        HomeLyricsPrefs.COVER_SHAPE_SQUARE to context.getString(R.string.cover_shape_square),
                        HomeLyricsPrefs.COVER_SHAPE_PETAL to context.getString(R.string.cover_shape_petal),
                    ),
                    icon = Icons.Default.Style,
                ) { HomeLyricsPrefs.saveCoverShape(context, it) }
            }
            add {
                SettingsSwitchItem(
                    title = context.getString(R.string.keep_screen_on_during_playback),
                    icon = Icons.Default.SettingsBrightness,
                    checked = keepAwake,
                ) { HomeLyricsPrefs.saveImmersiveKeepAwake(context, it) }
            }
        },
    )
}

@Composable
private fun rememberFontWeightOptions(context: Context) = remember(context) {
    listOf(
        "300" to context.getString(R.string.font_weight_light),
        "400" to context.getString(R.string.regular),
        "500" to context.getString(R.string.medium),
        "600" to context.getString(R.string.semi_bold),
        "700" to context.getString(R.string.bold),
        "800" to context.getString(R.string.extra_bold),
    )
}

@Composable
private fun HomeTypographySettings(
    context: Context,
    appearance: HomeLyricAppearance,
    alignment: String?,
    showPreview: Boolean,
    onAlignmentChange: (String) -> Unit,
    onStyleChange: ((HomeLyricAppearance) -> HomeLyricAppearance) -> Unit,
) {
    val weights = rememberFontWeightOptions(context)
    SettingsGroup(
        title = context.getString(R.string.lyrics_text),
        items = buildList<@Composable () -> Unit> {
            if (showPreview) {
                add {
                    val textAlign = when (alignment) {
                        HomeLyricsPrefs.LEFT -> TextAlign.Start
                        HomeLyricsPrefs.RIGHT -> TextAlign.End
                        else -> TextAlign.Center
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy((appearance.lineSpacing / 2).coerceAtLeast(4).dp),
                        ) {
                            Text(
                                text = context.getString(R.string.home_text_preview_line),
                                fontSize = appearance.fontSize.sp,
                                fontWeight = FontWeight(appearance.fontWeight),
                                textAlign = textAlign,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = "Let the music stay with you",
                                fontSize = appearance.translationSize.sp,
                                fontWeight = FontWeight(appearance.fontWeight),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = textAlign,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
            if (alignment != null) {
                add {
                    SettingsChoiceItem(
                        title = context.getString(R.string.alignment),
                        selected = alignment,
                        options = listOf(
                            HomeLyricsPrefs.LEFT to context.getString(R.string.left),
                            HomeLyricsPrefs.CENTER to context.getString(R.string.centered),
                            HomeLyricsPrefs.RIGHT to context.getString(R.string.right),
                        ),
                        icon = Icons.Default.FormatAlignLeft,
                        onSelect = onAlignmentChange,
                    )
                }
            }
            add {
                SettingsSliderItem(
                    title = context.getString(R.string.original_text_size),
                    value = appearance.fontSize,
                    range = 16..48,
                    unit = "sp",
                    icon = Icons.Default.FormatSize,
                ) { value -> onStyleChange { it.copy(fontSize = value) } }
            }
            add {
                SettingsSliderItem(
                    title = context.getString(R.string.translation_text_size),
                    value = appearance.translationSize,
                    range = 12..32,
                    unit = "sp",
                    icon = Icons.Default.Translate,
                ) { value -> onStyleChange { it.copy(translationSize = value) } }
            }
            add {
                SettingsChoiceItem(
                    title = context.getString(R.string.font_weight),
                    selected = appearance.fontWeight.toString(),
                    options = weights,
                    icon = Icons.Default.TextFields,
                ) { value -> onStyleChange { it.copy(fontWeight = value.toInt()) } }
            }
            add {
                SettingsSliderItem(
                    title = context.getString(R.string.line_spacing),
                    value = appearance.lineSpacing,
                    range = 0..28,
                    step = 2,
                    unit = "dp",
                    icon = Icons.Default.FormatAlignLeft,
                ) { value -> onStyleChange { it.copy(lineSpacing = value) } }
            }
        },
    )
}

@Composable
private fun PopLyricSettings(
    context: Context,
    revision: Int,
    appearance: HomeLyricAppearance,
    albumBackground: Boolean,
    onAppearanceChange: ((HomeLyricAppearance) -> HomeLyricAppearance) -> Unit,
) {
    val style = remember(revision) { PopLyricsPrefs.style(context) }
    val weights = rememberFontWeightOptions(context)
    var showAdvanced by rememberSaveable { mutableStateOf(false) }

    fun save(change: (PopLyricsStyle) -> PopLyricsStyle) {
        PopLyricsPrefs.save(context, change(PopLyricsPrefs.style(context)).copy(preset = "custom"))
    }

    SettingsGroup(
        title = context.getString(R.string.preview),
        bottomPadding = 20.dp,
        items = listOf({ PopLyricPreview(style, appearance, albumBackground) }),
    )

    PopStyleAndSchemeSettings(context, revision, style, appearance)

    // Everyday controls: clean, minimal, all choices via anchored capsule dropdowns.
    SettingsGroup(
        title = context.getString(R.string.pop_basics),
        items = listOf(
            {
                SettingsChoiceItem(
                    title = context.getString(R.string.motion_intensity),
                    selected = style.motionStrength,
                    options = listOf(
                        "gentle" to context.getString(R.string.low),
                        "balanced" to context.getString(R.string.motion_intensity_medium),
                        "strong" to context.getString(R.string.high),
                    ),
                    icon = Icons.Default.Speed,
                ) { value -> save { it.copy(motionStrength = value) } }
            },
            {
                SettingsChoiceItem(
                    title = context.getString(R.string.reveal_unit),
                    selected = style.reveal,
                    options = listOf(
                        "word" to context.getString(R.string.word_by_word),
                        "character" to context.getString(R.string.character_by_character),
                    ),
                    icon = Icons.Default.TextFields,
                ) { value -> save { it.copy(reveal = value) } }
            },
            {
                SettingsSliderItem(
                    title = context.getString(R.string.original_text_size),
                    value = appearance.fontSize,
                    range = 16..48,
                    unit = "sp",
                    icon = Icons.Default.FormatSize,
                ) { value -> onAppearanceChange { it.copy(fontSize = value) } }
            },
            {
                SettingsSliderItem(
                    title = context.getString(R.string.translation_text_size),
                    value = appearance.translationSize,
                    range = 12..32,
                    unit = "sp",
                    icon = Icons.Default.Translate,
                ) { value -> onAppearanceChange { it.copy(translationSize = value) } }
            },
            {
                SettingsChoiceItem(
                    title = context.getString(R.string.font_weight),
                    selected = appearance.fontWeight.toString(),
                    options = weights,
                    icon = Icons.Default.TextFields,
                ) { value -> onAppearanceChange { it.copy(fontWeight = value.toInt()) } }
            },
            {
                SettingsSliderItem(
                    title = context.getString(R.string.line_spacing),
                    value = appearance.lineSpacing,
                    range = 0..28,
                    step = 2,
                    unit = "dp",
                    icon = Icons.Default.FormatAlignLeft,
                ) { value -> onAppearanceChange { it.copy(lineSpacing = value) } }
            },
        ),
    )

    // Collapsible power-user section: keeps the page calm while preserving full control.
    SettingsGroup(
        title = context.getString(R.string.pop_advanced_tuning),
        items = buildList<@Composable () -> Unit> {
            add {
                SettingsItem(
                    headlineContent = { Text(context.getString(R.string.pop_advanced_tuning)) },
                    leadingContent = { SettingsLeadingIcon(Icons.Default.Layers) },
                    trailingContent = {
                        Icon(
                            imageVector = if (showAdvanced) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    modifier = Modifier.clickable { showAdvanced = !showAdvanced },
                )
            }
            if (showAdvanced) {
                if (style.sizingMode == "focus") {
                    add {
                        SettingsSliderItem(
                            title = context.getString(R.string.lyrics_area_size),
                            value = style.stageFillPercent,
                            range = 65..100,
                            unit = "%",
                            icon = Icons.Default.FormatSize,
                        ) { value -> save { it.copy(stageFillPercent = value) } }
                    }
                } else {
                    add {
                        SettingsSliderItem(
                            title = context.getString(R.string.text_size_multiplier),
                            value = style.classicScalePercent,
                            range = 80..200,
                            step = 5,
                            unit = "%",
                            icon = Icons.Default.FormatSize,
                        ) { value -> save { it.copy(classicScalePercent = value) } }
                    }
                }
                add {
                    SettingsChoiceItem(
                        title = context.getString(R.string.text_sizing),
                        selected = style.sizingMode,
                        options = listOf(
                            "classic" to context.getString(R.string.fixed),
                            "focus" to context.getString(R.string.adaptive),
                        ),
                        icon = Icons.Default.FormatSize,
                    ) { value -> save { it.copy(sizingMode = value) } }
                }
                add {
                    SettingsChoiceItem(
                        title = context.getString(R.string.layout),
                        selected = style.layout,
                        options = listOf(
                            "centered" to context.getString(R.string.centered),
                            "staggered" to context.getString(R.string.staggered),
                            "stairs" to context.getString(R.string.stepped),
                            "wave" to context.getString(R.string.wave),
                            "random" to context.getString(R.string.random),
                        ),
                        icon = Icons.Default.FormatAlignLeft,
                    ) { value -> save { it.copy(layout = value) } }
                }
                if (style.layout != "centered") {
                    add {
                        SettingsSliderItem(
                            title = context.getString(R.string.stagger_amount),
                            value = style.staggerPercent,
                            range = 0..200,
                            step = 10,
                            unit = "%",
                            icon = Icons.Default.Layers,
                        ) { value -> save { it.copy(staggerPercent = value) } }
                    }
                }
                add {
                    SettingsSwitchItem(
                        title = context.getString(R.string.split_lyrics_into_pages),
                        icon = Icons.Default.Lyrics,
                        checked = style.paginate,
                    ) { value -> save { it.copy(paginate = value) } }
                }
                if (style.paginate) {
                    add {
                        SettingsSliderItem(
                            title = context.getString(R.string.characters_per_page),
                            value = style.pageLength,
                            range = 4..24,
                            unit = context.getString(R.string.characters_unit),
                            icon = Icons.Default.TextFields,
                        ) { value -> save { it.copy(pageLength = value) } }
                    }
                }
                add {
                    SettingsChoiceItem(
                        title = context.getString(R.string.entrance_effect),
                        selected = style.entrance,
                        options = listOf(
                            "rise" to context.getString(R.string.rise),
                            "scatter" to context.getString(R.string.multi_directional),
                            "zoom" to context.getString(R.string.zoom),
                            "converge" to context.getString(R.string.converge),
                            "disperse" to context.getString(R.string.disperse),
                            "random" to context.getString(R.string.random),
                        ),
                        icon = Icons.Default.Layers,
                    ) { value -> save { it.copy(entrance = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.entrance_duration),
                        value = style.entranceMs,
                        range = 200..1000,
                        step = 50,
                        unit = "ms",
                        icon = Icons.Default.Speed,
                    ) { value -> save { it.copy(entranceMs = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.entrance_lead_time),
                        value = style.lookaheadMs,
                        range = 0..250,
                        step = 10,
                        unit = "ms",
                        icon = Icons.Default.Timeline,
                    ) { value -> save { it.copy(lookaheadMs = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.entrance_travel),
                        value = style.travelPercent,
                        range = 0..200,
                        step = 10,
                        unit = "%",
                        icon = Icons.Default.Layers,
                    ) { value -> save { it.copy(travelPercent = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.active_word_scale),
                        value = style.activeScalePercent,
                        range = 100..180,
                        step = 5,
                        unit = "%",
                        icon = Icons.Default.FormatSize,
                    ) { value -> save { it.copy(activeScalePercent = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.text_rotation),
                        value = style.rotationDegrees,
                        range = 0..30,
                        unit = "°",
                        icon = Icons.Default.Sync,
                    ) { value -> save { it.copy(rotationDegrees = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.sustained_note_movement),
                        value = style.sustainShakePercent,
                        range = 0..200,
                        step = 10,
                        unit = "%",
                        icon = Icons.Default.Sync,
                    ) { value -> save { it.copy(sustainShakePercent = value) } }
                }
                add {
                    SettingsChoiceItem(
                        title = context.getString(R.string.camera_motion),
                        selected = style.camera,
                        options = listOf(
                            "off" to context.getString(R.string.fixed),
                            "drift" to context.getString(R.string.drift),
                            "follow" to context.getString(R.string.follow),
                            "orbit" to context.getString(R.string.orbit),
                        ),
                        icon = Icons.Default.MotionPhotosOff,
                    ) { value -> save { it.copy(camera = value) } }
                }
                if (style.camera != "off") {
                    add {
                        SettingsSliderItem(
                            title = context.getString(R.string.camera_movement_amount),
                            value = style.cameraPercent,
                            range = 0..200,
                            step = 10,
                            unit = "%",
                            icon = Icons.Default.Speed,
                        ) { value -> save { it.copy(cameraPercent = value) } }
                    }
                }
                if (style.camera in listOf("follow", "orbit")) {
                    add {
                        SettingsSliderItem(
                            title = context.getString(R.string.follow_speed),
                            value = style.cameraSpeedPercent,
                            range = 50..180,
                            step = 5,
                            unit = "%",
                            icon = Icons.Default.Speed,
                        ) { value -> save { it.copy(cameraSpeedPercent = value) } }
                    }
                }
                add {
                    SettingsChoiceItem(
                        title = context.getString(R.string.line_transition),
                        selected = style.transition,
                        options = listOf(
                            "fade" to context.getString(R.string.fade),
                            "slide" to context.getString(R.string.slide),
                            "zoom" to context.getString(R.string.zoom),
                            "converge" to context.getString(R.string.converge),
                            "disperse" to context.getString(R.string.disperse),
                            "random" to context.getString(R.string.random),
                        ),
                        icon = Icons.Default.Layers,
                    ) { value -> save { it.copy(transition = value) } }
                }
                if (style.transition in listOf("slide", "random")) {
                    add {
                        SettingsChoiceItem(
                            title = context.getString(R.string.slide_direction),
                            selected = style.pushDirection,
                            options = listOf(
                                "left" to context.getString(R.string.direction_left),
                                "right" to context.getString(R.string.direction_right),
                                "up" to context.getString(R.string.up),
                                "down" to context.getString(R.string.down),
                                "horizontal" to context.getString(R.string.random_horizontal),
                                "vertical" to context.getString(R.string.random_vertical),
                                "random" to context.getString(R.string.random_direction),
                            ),
                            icon = Icons.Default.Layers,
                        ) { value -> save { it.copy(pushDirection = value) } }
                    }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.whole_line_movement),
                        value = style.rowMotionPercent,
                        range = 0..100,
                        step = 5,
                        unit = "%",
                        icon = Icons.Default.Layers,
                    ) { value -> save { it.copy(rowMotionPercent = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.highlight_delay),
                        value = style.textHoldMs,
                        range = 0..800,
                        step = 50,
                        unit = "ms",
                        icon = Icons.Default.Timeline,
                    ) { value -> save { it.copy(textHoldMs = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.sung_text_opacity),
                        value = style.passedOpacityPercent,
                        range = 0..100,
                        step = 5,
                        unit = "%",
                        icon = Icons.Default.Contrast,
                    ) { value -> save { it.copy(passedOpacityPercent = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.horizontal_padding),
                        value = style.stagePaddingDp,
                        range = 8..40,
                        step = 2,
                        unit = "dp",
                        icon = Icons.Default.FormatAlignLeft,
                    ) { value -> save { it.copy(stagePaddingDp = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.line_width),
                        value = style.lineWidthPercent,
                        range = 60..140,
                        step = 5,
                        unit = "%",
                        icon = Icons.Default.FormatAlignLeft,
                    ) { value -> save { it.copy(lineWidthPercent = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.spacing_within_phrases),
                        value = style.innerGapDp,
                        range = 0..12,
                        unit = "dp",
                        icon = Icons.Default.TextFields,
                    ) { value -> save { it.copy(innerGapDp = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.spacing_between_phrases),
                        value = style.groupGapDp,
                        range = 0..24,
                        unit = "dp",
                        icon = Icons.Default.TextFields,
                    ) { value -> save { it.copy(groupGapDp = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.line_spacing_multiplier),
                        value = style.rowGapPercent,
                        range = 0..250,
                        step = 10,
                        unit = "%",
                        icon = Icons.Default.FormatAlignLeft,
                    ) { value -> save { it.copy(rowGapPercent = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.translation_spacing),
                        value = style.translationGapDp,
                        range = 4..28,
                        step = 2,
                        unit = "dp",
                        icon = Icons.Default.Translate,
                    ) { value -> save { it.copy(translationGapDp = value) } }
                }
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.maximum_translation_lines),
                        value = style.translationMaxLines,
                        range = 1..4,
                        unit = context.getString(R.string.lines_unit),
                        icon = Icons.Default.Translate,
                    ) { value -> save { it.copy(translationMaxLines = value) } }
                }
                add {
                    SettingsSwitchItem(
                        title = context.getString(R.string.loop_zoom),
                        icon = Icons.Default.Sync,
                        checked = style.breathing,
                    ) { value -> save { it.copy(breathing = value) } }
                }
                add {
                    SettingsSwitchItem(
                        title = context.getString(R.string.group_phrases),
                        icon = Icons.Default.TextFields,
                        checked = style.semanticGrouping,
                    ) { value -> save { it.copy(semanticGrouping = value) } }
                }
                add {
                    SettingsSwitchItem(
                        title = context.getString(R.string.dynamic_spacing),
                        icon = Icons.Default.FormatSize,
                        checked = style.dynamicSpacing,
                    ) { value -> save { it.copy(dynamicSpacing = value) } }
                }
                add {
                    SettingsSwitchItem(
                        title = context.getString(R.string.adaptive_duration),
                        summary = context.getString(R.string.shorten_the_entrance_on_fast_lines),
                        icon = Icons.Default.Speed,
                        checked = style.adaptiveTiming,
                    ) { value -> save { it.copy(adaptiveTiming = value) } }
                }
                add {
                    SettingsSwitchItem(
                        title = context.getString(R.string.adaptive_intensity),
                        summary = context.getString(R.string.use_less_motion_on_fast_lines),
                        icon = Icons.Default.Timeline,
                        checked = style.adaptiveEmphasis,
                    ) { value -> save { it.copy(adaptiveEmphasis = value) } }
                }
                add {
                    SettingsSwitchItem(
                        title = context.getString(R.string.limit_combined_effects),
                        summary = context.getString(R.string.reduce_movement_when_effects_overlap),
                        icon = Icons.Default.Layers,
                        checked = style.coordinateMotion,
                    ) { value -> save { it.copy(coordinateMotion = value) } }
                }
                add {
                    SettingsSwitchItem(
                        title = context.getString(R.string.match_motion_direction),
                        summary = context.getString(R.string.use_the_camera_direction_for_transitions),
                        icon = Icons.Default.Sync,
                        checked = style.flowTransitions,
                    ) { value -> save { it.copy(flowTransitions = value) } }
                }
            }
        },
    )
}

@Composable
private fun PopStyleAndSchemeSettings(
    context: Context,
    revision: Int,
    style: PopLyricsStyle,
    appearance: HomeLyricAppearance,
) {
    val saved = remember(revision) { PopLyricSchemes.saved(context) }
    val builtIns = remember(context) { PopLyricSchemes.builtIns(context) }
    val allSchemes = remember(saved, builtIns) { builtIns + saved }
    val selectedScheme = allSchemes.firstOrNull {
        it.motion.copy(preset = "custom") == style.copy(preset = "custom") && it.text == appearance
    }
    val stageStyles = remember(context) {
        listOf(
            PopStageStyle.CINEMA to context.getString(R.string.pop_stage_cinema),
            PopStageStyle.KINETIC to context.getString(R.string.pop_stage_kinetic),
            PopStageStyle.EDITORIAL to context.getString(R.string.pop_stage_editorial),
            PopStageStyle.AMBIENT to context.getString(R.string.pop_stage_ambient),
        )
    }
    val schemeOptions = remember(allSchemes, selectedScheme, context) {
        buildList {
            if (selectedScheme == null) add("_custom" to context.getString(R.string.custom))
            allSchemes.forEach { add(it.id to it.name) }
        }
    }
    var naming by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }

    SettingsGroup(
        title = context.getString(R.string.pop_stage_style),
        bottomPadding = 20.dp,
        items = buildList<@Composable () -> Unit> {
            add {
                SettingsChoiceItem(
                    title = context.getString(R.string.pop_stage_style),
                    selected = style.stageStyle,
                    options = stageStyles,
                    icon = Icons.Default.Style,
                ) { chosen ->
                    PopLyricsPrefs.save(context, PopStageStyle.applyTo(style, chosen))
                }
            }
            add {
                SettingsChoiceItem(
                    title = context.getString(R.string.presets),
                    selected = selectedScheme?.id ?: "_custom",
                    options = schemeOptions,
                    icon = Icons.Default.Layers,
                ) { id ->
                    allSchemes.firstOrNull { it.id == id }?.let { PopLyricSchemes.apply(context, it) }
                }
            }
            add {
                SettingsNavigationItem(
                    title = context.getString(R.string.save_preset),
                    icon = Icons.Default.Add,
                ) {
                    name = ""
                    naming = true
                }
            }
            add {
                SettingsNavigationItem(
                    title = context.getString(R.string.restore_defaults),
                    icon = Icons.Default.Refresh,
                ) {
                    PopLyricSchemes.apply(context, PopLyricSchemes.recommended(context))
                }
            }
        },
    )

    if (saved.isNotEmpty()) {
        SettingsGroup(
            title = context.getString(R.string.pop_saved_presets),
            bottomPadding = 20.dp,
            items = saved.map { scheme ->
                {
                    SettingsItem(
                        headlineContent = { Text(scheme.name) },
                        leadingContent = { SettingsLeadingIcon(Icons.Default.Style) },
                        trailingContent = {
                            IconButton(onClick = { PopLyricSchemes.delete(context, scheme.id) }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = context.getString(R.string.delete),
                                )
                            }
                        },
                        modifier = Modifier.clickable { PopLyricSchemes.apply(context, scheme) },
                    )
                }
            },
        )
    }

    if (naming) {
        val normalized = name.trim()
        val replacing = saved.any { it.name == normalized }
        val full = !replacing && saved.size >= PopLyricSchemes.LIMIT
        AlertDialog(
            onDismissRequest = { naming = false },
            title = {
                Text(if (full) context.getString(R.string.preset_limit_reached) else context.getString(R.string.save_preset))
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(32) },
                        singleLine = true,
                        label = { Text(context.getString(R.string.preset_name)) },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = normalized.isNotBlank() && !full,
                    onClick = { if (PopLyricSchemes.save(context, normalized)) naming = false },
                ) {
                    Text(
                        when {
                            full -> context.getString(R.string.limit_reached)
                            replacing -> context.getString(R.string.replace)
                            else -> context.getString(R.string.save)
                        },
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { naming = false }) { Text(context.getString(R.string.cancel)) }
            },
        )
    }
}
