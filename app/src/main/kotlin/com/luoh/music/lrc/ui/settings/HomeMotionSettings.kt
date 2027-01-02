package com.luoh.music.lrc.ui.settings

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luoh.music.lrc.R
import com.luoh.music.lrc.ui.agora.LocalAgoraMotionPolicy
import com.luoh.music.lrc.ui.agora.LocalSettingsScrollRetentionActive
import com.luoh.music.lrc.ui.agora.SettingsGroup
import com.luoh.music.lrc.ui.home.HomeMotionPrefs
import com.luoh.music.lrc.ui.home.MotionStyle
import com.luoh.music.lrc.ui.home.homeLyricDepthBlurDp
import com.luoh.music.lrc.ui.icons.filled.BlurOn
import com.luoh.music.lrc.ui.icons.filled.FormatSize
import com.luoh.music.lrc.ui.icons.filled.Layers
import com.luoh.music.lrc.ui.icons.filled.MotionPhotosOff
import com.luoh.music.lrc.ui.icons.filled.Speed
import com.luoh.music.lrc.ui.theme.ThemePrefs
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
internal fun HomeMotionSettings(context: Context, revision: Int) {
    val style = remember(revision) { HomeMotionPrefs.style(context) }
    val appPrefs = remember(context) { context.getSharedPreferences(ThemePrefs.PREFS, Context.MODE_PRIVATE) }
    val reduceMotion = remember(revision) { appPrefs.getBoolean("reduce_motion", false) }
    fun save(transform: (MotionStyle) -> MotionStyle) { HomeMotionPrefs.save(context, transform(HomeMotionPrefs.style(context))) }

    SettingsGroup(
        title = context.getString(R.string.preview),
        bottomPadding = 20.dp,
        items = listOf({ ComposeMotionPreview(style) }),
    )

    SettingsGroup(
        title = context.getString(R.string.scrolling_and_stagger),
        items = buildList<@Composable () -> Unit> {
            add {
                SettingsSwitchItem(
                    title = context.getString(R.string.smooth_scrolling),
                    icon = Icons.Default.Speed,
                    checked = style.easedScroll,
                ) { value -> save { it.copy(easedScroll = value) } }
            }
            if (style.easedScroll) {
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.scroll_duration),
                        value = style.scrollDurationMs,
                        range = MotionStyle.DURATION_MIN..MotionStyle.DURATION_MAX,
                        step = MotionStyle.DURATION_STEP,
                        unit = "ms",
                        icon = Icons.Default.Speed,
                    ) { value -> save { it.copy(scrollDurationMs = value) } }
                }
            }
            add {
                SettingsSwitchItem(
                    title = context.getString(R.string.stagger_lines),
                    icon = Icons.Default.Layers,
                    checked = style.stagger,
                ) { value -> save { it.copy(stagger = value) } }
            }
            if (style.stagger) {
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.stagger_delay),
                        value = style.staggerDelayMs,
                        range = MotionStyle.STAGGER_MIN..MotionStyle.STAGGER_MAX,
                        step = MotionStyle.STAGGER_STEP,
                        unit = "ms",
                        icon = Icons.Default.Layers,
                    ) { value -> save { it.copy(staggerDelayMs = value) } }
                }
            }
        },
    )

    SettingsGroup(
        title = context.getString(R.string.scaling_and_blur),
        items = buildList<@Composable () -> Unit> {
            add {
                SettingsSwitchItem(
                    title = context.getString(R.string.scale_inactive_lines),
                    icon = Icons.Default.FormatSize,
                    checked = style.scale,
                ) { value -> save { it.copy(scale = value) } }
            }
            if (style.scale) {
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.scale_amount),
                        value = style.scalePercent,
                        range = MotionStyle.PERCENT_MIN..MotionStyle.PERCENT_MAX,
                        step = MotionStyle.PERCENT_STEP,
                        unit = "%",
                        icon = Icons.Default.FormatSize,
                    ) { value -> save { it.copy(scalePercent = value) } }
                }
            }
            add {
                SettingsSwitchItem(
                    title = context.getString(R.string.blur_inactive_lines),
                    icon = Icons.Default.BlurOn,
                    checked = style.depthBlur,
                ) { value -> save { it.copy(depthBlur = value) } }
            }
            if (style.depthBlur) {
                add {
                    SettingsSliderItem(
                        title = context.getString(R.string.blur_amount),
                        value = style.blurPercent,
                        range = MotionStyle.PERCENT_MIN..MotionStyle.PERCENT_MAX,
                        step = MotionStyle.PERCENT_STEP,
                        unit = "%",
                        icon = Icons.Default.BlurOn,
                    ) { value -> save { it.copy(blurPercent = value) } }
                }
            }
        },
    )

    SettingsGroup(
        title = context.getString(R.string.page_animations),
        items = listOf({
            SettingsSwitchItem(
                title = context.getString(R.string.reduce_motion),
                summary = context.getString(R.string.reduce_motion_description),
                icon = Icons.Default.MotionPhotosOff,
                checked = reduceMotion,
            ) {
                appPrefs.edit().putBoolean("reduce_motion", it).apply()
            }
        }),
    )
}

@Composable
private fun ComposeMotionPreview(style: MotionStyle) {
    val lines = remember { listOf("City lights", "A quiet melody", "Stay with me", "One more song", "Until tomorrow") }
    var active by remember { mutableIntStateOf(2) }
    val screenActive = LocalSettingsScrollRetentionActive.current
    val allowContinuousMotion = LocalAgoraMotionPolicy.current.allowContinuousMotion
    LaunchedEffect(screenActive, allowContinuousMotion) {
        if (!screenActive || !allowContinuousMotion) return@LaunchedEffect
        while (true) { delay(2400); active = if (active == 2) 3 else 2 }
    }
    val baseColor = MaterialTheme.colorScheme.onSurfaceVariant
    val activeColor = MaterialTheme.colorScheme.primary
    val rowTravelPx = with(LocalDensity.current) { 30.dp.toPx() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        lines.forEachIndexed { index, line ->
            val distance = abs(index - active)
            val duration = if (style.easedScroll) style.scrollDurationMs else 0
            val stagger = if (style.stagger) distance * style.staggerDelayMs else 0
            val stiffness = (6000f / (duration + stagger).coerceAtLeast(180)).let { it * it }
            val spatialAnimation = if (duration > 0) spring<Float>(dampingRatio = .86f,
                stiffness = stiffness, visibilityThreshold = .001f) else tween<Float>(0)
            val scale by animateFloatAsState(
                if (style.scale) 1f - (distance * .045f * style.scalePercent / 100f).coerceAtMost(.2f) else 1f,
                spatialAnimation,
                label = "previewScale$index",
            )
            val translation by animateFloatAsState(
                (2 - active) * rowTravelPx,
                if (duration > 0) spring<Float>(dampingRatio = .82f, stiffness = stiffness)
                    else tween<Float>(0),
                label = "previewScroll$index",
            )
            val color by animateColorAsState(
                if (distance == 0) activeColor else baseColor,
                tween(duration),
                label = "previewColor$index",
            )
            val blur by animateFloatAsState(
                if (style.depthBlur) homeLyricDepthBlurDp(distance, style.blurPercent) else 0f,
                tween(duration, easing = FastOutSlowInEasing),
                label = "previewBlur$index",
            )
            Text(
                line,
                fontSize = 19.sp,
                color = color,
                fontWeight = if (distance == 0) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier.fillMaxWidth().graphicsLayer {
                    scaleX = scale; scaleY = scale; translationY = translation
                }.blur(blur.coerceAtLeast(0f).dp, edgeTreatment = BlurredEdgeTreatment.Unbounded),
            )
        }
    }
}
