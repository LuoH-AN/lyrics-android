package com.luoh.music.lrc.ui.settings

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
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
import com.luoh.music.lrc.ui.icons.filled.BlurOn
import com.luoh.music.lrc.ui.icons.filled.Contrast
import com.luoh.music.lrc.ui.icons.filled.FormatAlignLeft
import com.luoh.music.lrc.ui.icons.filled.FormatSize
import com.luoh.music.lrc.ui.icons.filled.Layers
import com.luoh.music.lrc.ui.icons.filled.Lyrics
import com.luoh.music.lrc.ui.icons.filled.MotionPhotosOff
import com.luoh.music.lrc.ui.icons.filled.SettingsBrightness
import com.luoh.music.lrc.ui.icons.filled.Speed
import com.luoh.music.lrc.ui.icons.filled.Style
import com.luoh.music.lrc.ui.icons.filled.Sync
import com.luoh.music.lrc.ui.icons.filled.TextFields
import com.luoh.music.lrc.ui.icons.filled.Timeline
import com.luoh.music.lrc.ui.icons.filled.Translate
import com.luoh.music.lrc.ui.navigation.ComposeRoute

private const val POP_TAB_LAYOUT = "layout"
private const val POP_TAB_ENTRANCE = "entrance"
private const val POP_TAB_CAMERA = "camera"
private const val POP_TAB_TRANSITION = "transition"

@Composable
internal fun HomeAlignmentSettings(
    context: Context,
    revision: Int,
    previewPinned: Boolean = false,
    onPinPreview: () -> Unit = {},
    onNavigate: (ComposeRoute) -> Unit = {},
) {
    val alignment = remember(revision) { HomeLyricsPrefs.alignment(context) }
    val albumBackground = remember(revision) { HomeLyricsPrefs.albumBackground(context) }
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
            SettingsSegmentedItem(
                title = context.getString(R.string.lyrics_display_mode),
                selected = displayMode,
                options = listOf(
                    HomeLyricsPrefs.SCROLL to context.getString(R.string.scrolling),
                    HomeLyricsPrefs.POP to context.getString(R.string.animated),
                ),
                icon = Icons.Default.Lyrics,
                inline = true,
            ) { HomeLyricsPrefs.saveDisplayMode(context, it) }
        }),
    )

    if (displayMode == HomeLyricsPrefs.POP) {
        PopLyricSettings(context, revision, previewPinned, onPinPreview)
        HomeTypographySettings(
            context = context,
            appearance = appearance,
            alignment = null,
            showPreview = false,
            onAlignmentChange = {},
            onStyleChange = ::saveStyle,
        )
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
        items = listOf(
            {
                SettingsSwitchItem(
                    title = context.getString(R.string.album_art_background),
                    summary = context.getString(R.string.show_blurred_album_art),
                    icon = Icons.Default.BlurOn,
                    checked = albumBackground,
                ) { HomeLyricsPrefs.saveAlbumBackground(context, it) }
            },
            {
                SettingsSwitchItem(
                    title = context.getString(R.string.keep_screen_on_during_playback),
                    icon = Icons.Default.SettingsBrightness,
                    checked = keepAwake,
                ) { HomeLyricsPrefs.saveImmersiveKeepAwake(context, it) }
            },
        ),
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
    val weights = remember(context) {
        listOf(
            "300" to context.getString(R.string.font_weight_light),
            "400" to context.getString(R.string.regular),
            "500" to context.getString(R.string.medium),
            "600" to context.getString(R.string.semi_bold),
            "700" to context.getString(R.string.bold),
            "800" to context.getString(R.string.extra_bold),
        )
    }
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
                    SettingsSegmentedItem(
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
                SettingsChipGroupItem(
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
    previewPinned: Boolean = false,
    onPinPreview: () -> Unit = {},
) {
    val style = remember(revision) { PopLyricsPrefs.style(context) }
    val appearance = remember(revision) { HomeLyricsPrefs.appearance(context) }
    var activeTab by rememberSaveable { mutableStateOf(POP_TAB_LAYOUT) }
    var showSpacingDetails by rememberSaveable { mutableStateOf(false) }

    fun save(change: (PopLyricsStyle) -> PopLyricsStyle) {
        PopLyricsPrefs.save(context, change(PopLyricsPrefs.style(context)).copy(preset = "custom"))
    }

    if (!previewPinned) {
        SettingsGroup(
            title = context.getString(R.string.preview),
            bottomPadding = 20.dp,
            items = listOf({ PopLyricPreview(style, appearance, onPin = onPinPreview) }),
        )
    }

    PopSchemeSettings(context, revision, style, appearance)

    val tuningItems = buildList<@Composable () -> Unit> {
        add {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                SegmentedPillBar(
                    selected = activeTab,
                    options = listOf(
                        POP_TAB_LAYOUT to context.getString(R.string.layout),
                        POP_TAB_ENTRANCE to context.getString(R.string.pop_tab_entrance),
                        POP_TAB_CAMERA to context.getString(R.string.camera),
                        POP_TAB_TRANSITION to context.getString(R.string.pop_tab_transition),
                    ),
                    onSelect = { activeTab = it },
                )
            }
        }
        when (activeTab) {
            POP_TAB_LAYOUT -> {
                add {
                    SettingsChipGroupItem(
                        title = context.getString(R.string.layout),
                        selected = style.layout,
                        options = listOf(
                            "staggered" to context.getString(R.string.staggered),
                            "centered" to context.getString(R.string.centered),
                            "stairs" to context.getString(R.string.stepped),
                            "wave" to context.getString(R.string.wave),
                            "random" to context.getString(R.string.random),
                        ),
                        icon = Icons.Default.FormatAlignLeft,
                    ) { value -> save { it.copy(layout = value) } }
                }
                add {
                    SettingsSegmentedItem(
                        title = context.getString(R.string.reveal_unit),
                        selected = style.reveal,
                        options = listOf(
                            "word" to context.getString(R.string.word_by_word),
                            "character" to context.getString(R.string.character_by_character),
                        ),
                        icon = Icons.Default.TextFields,
                        inline = true,
                    ) { value -> save { it.copy(reveal = value) } }
                }
                add {
                    SettingsSegmentedItem(
                        title = context.getString(R.string.text_sizing),
                        selected = style.sizingMode,
                        options = listOf(
                            "focus" to context.getString(R.string.adaptive),
                            "classic" to context.getString(R.string.fixed),
                        ),
                        icon = Icons.Default.FormatSize,
                        inline = true,
                    ) { value -> save { it.copy(sizingMode = value) } }
                }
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
                    SettingsItem(
                        headlineContent = { Text(context.getString(R.string.spacing_and_translation_details)) },
                        leadingContent = { SettingsLeadingIcon(Icons.Default.Translate) },
                        trailingContent = {
                            Icon(
                                imageVector = if (showSpacingDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        modifier = Modifier.clickable { showSpacingDetails = !showSpacingDetails },
                    )
                }
                if (showSpacingDetails) {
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
                }
            }

            POP_TAB_ENTRANCE -> {
                add {
                    SettingsSegmentedItem(
                        title = context.getString(R.string.motion_intensity),
                        selected = style.motionStrength,
                        options = listOf(
                            "gentle" to context.getString(R.string.low),
                            "balanced" to context.getString(R.string.motion_intensity_medium),
                            "strong" to context.getString(R.string.high),
                        ),
                        icon = Icons.Default.Speed,
                    ) { value -> save { it.copy(motionStrength = value) } }
                }
                add {
                    SettingsChipGroupItem(
                        title = context.getString(R.string.entrance_effect),
                        selected = style.entrance,
                        options = listOf(
                            "scatter" to context.getString(R.string.multi_directional),
                            "rise" to context.getString(R.string.rise),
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
            }

            POP_TAB_CAMERA -> {
                add {
                    SettingsChipGroupItem(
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
                    SettingsSwitchItem(
                        title = context.getString(R.string.loop_zoom),
                        icon = Icons.Default.Sync,
                        checked = style.breathing,
                    ) { value -> save { it.copy(breathing = value) } }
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

            else -> {
                add {
                    SettingsChipGroupItem(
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
                        SettingsChipGroupItem(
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
                    SettingsSwitchItem(
                        title = context.getString(R.string.adaptive_duration),
                        summary = context.getString(R.string.shorten_the_entrance_on_fast_lines),
                        icon = Icons.Default.Speed,
                        checked = style.adaptiveTiming,
                    ) { value -> save { it.copy(adaptiveTiming = value) } }
                }
            }
        }
    }

    SettingsGroup(
        title = context.getString(R.string.pop_fine_tuning),
        items = tuningItems,
    )
}

@Composable
private fun PopSchemeSettings(
    context: Context,
    revision: Int,
    style: PopLyricsStyle,
    appearance: HomeLyricAppearance,
) {
    val saved = remember(revision) { PopLyricSchemes.saved(context) }
    val builtIns = remember(context) { PopLyricSchemes.builtIns(context) }
    val selectedScheme = (saved + builtIns).firstOrNull {
        it.motion.copy(preset = "custom") == style.copy(preset = "custom") && it.text == appearance
    }
    var naming by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }

    SettingsGroup(
        title = context.getString(R.string.presets),
        bottomPadding = 20.dp,
        items = listOf({
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsLeadingIcon(Icons.Default.Style)
                    Text(
                        text = selectedScheme?.description ?: context.getString(R.string.choose_a_preset),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (selectedScheme == null) {
                        SettingsStatusBadge(context.getString(R.string.custom))
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    builtIns.forEach { scheme ->
                        FilterChip(
                            selected = selectedScheme?.id == scheme.id,
                            onClick = { PopLyricSchemes.apply(context, scheme) },
                            label = { Text(scheme.name, maxLines = 1) },
                        )
                    }
                    saved.forEach { scheme ->
                        FilterChip(
                            selected = selectedScheme?.id == scheme.id,
                            onClick = { PopLyricSchemes.apply(context, scheme) },
                            label = { Text(scheme.name, maxLines = 1) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = context.getString(R.string.delete),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { PopLyricSchemes.delete(context, scheme.id) },
                                )
                            },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(onClick = { name = ""; naming = true }) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(context.getString(R.string.save_preset))
                    }
                    TextButton(onClick = { PopLyricSchemes.apply(context, PopLyricSchemes.recommended(context)) }) {
                        Text(context.getString(R.string.restore_defaults))
                    }
                }
            }
        }),
    )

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
