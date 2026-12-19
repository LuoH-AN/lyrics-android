package com.luoh.music.lrc.ui.home.pop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.luoh.music.lrc.LyricsOverlayService
import com.luoh.music.lrc.R
import com.luoh.music.lrc.lyrics.LyricDocument
import com.luoh.music.lrc.lyrics.LyricLine
import com.luoh.music.lrc.lyrics.LyricWord
import com.luoh.music.lrc.ui.agora.LocalAgoraMotionPolicy
import com.luoh.music.lrc.ui.agora.LocalSettingsScrollRetentionActive
import com.luoh.music.lrc.ui.home.HomeLyricAppearance
import com.luoh.music.lrc.ui.home.HomePresentationState
import kotlinx.coroutines.delay

/** A silent example using the home renderer and its playback clock. */
@Composable
internal fun PopLyricPreview(
    style: PopLyricsStyle,
    appearance: HomeLyricAppearance,
    albumBackground: Boolean = false,
) {
    val context = LocalContext.current
    val state = remember {
        fun line(start: Long, text: String, translation: String, step: Long, lastHold: Long): LyricLine {
            val tokens = if (' ' in text) {
                Regex("\\S+\\s*").findAll(text).map { it.value }.toList()
            } else {
                text.map { it.toString() }
            }
            val tokenStep = if (' ' in text) (step * 1.45f).toLong() else step
            val words = tokens.mapIndexed { index, piece ->
                LyricWord(start + index * tokenStep, if (index == tokens.lastIndex) lastHold else tokenStep, piece)
            }
            return LyricLine(
                startMs = start,
                text = text,
                translation = translation,
                endMs = words.last().let { it.startMs + it.durationMs },
                words = words,
            )
        }
        val first = line(
            0,
            context.getString(R.string.pop_preview_first_line),
            context.getString(R.string.pop_preview_first_translation),
            260,
            1700,
        )
        val quick = line(
            requireNotNull(first.endMs),
            context.getString(R.string.pop_preview_second_line),
            context.getString(R.string.pop_preview_second_translation),
            170,
            500,
        )
        val last = line(
            requireNotNull(quick.endMs),
            context.getString(R.string.pop_preview_last_line),
            context.getString(R.string.pop_preview_last_translation),
            320,
            1600,
        )
        HomePresentationState().apply {
            setSnapshot(
                HomePresentationState.Snapshot(
                    track = context.getString(R.string.lyrics_preview),
                    durationMs = requireNotNull(last.endMs) + 400,
                ),
            )
            setLyrics(LyricDocument(listOf(first, quick, last), true))
            setTranslationMode(LyricsOverlayService.TRANSLATION_BILINGUAL)
        }
    }
    var visible by remember { mutableStateOf(false) }
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ -> resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            state.setActive(false)
            state.setProgress(state.clock.positionMs(), false)
        }
    }
    val pageActive = LocalSettingsScrollRetentionActive.current
    val active = visible && resumed && pageActive
    LaunchedEffect(active) {
        state.setActive(active)
        state.setProgress(state.clock.positionMs(), active)
        while (active) {
            val remaining = (state.clock.durationMs - state.clock.positionMs()).coerceAtLeast(16L)
            delay(minOf(remaining, 120L))
            if (state.clock.positionMs() >= state.clock.durationMs) state.setProgress(0, true)
        }
    }
    val frame = rememberPopPlayback(state, style)
    val allowMotion = LocalAgoraMotionPolicy.current.allowSpatialTransitions
    val surfaceModifier = if (albumBackground) {
        Modifier.background(
            Brush.verticalGradient(
                listOf(Color(0xFF1D2230), Color(0xFF11141C)),
            ),
        )
    } else {
        Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .height(232.dp)
            .clip(RoundedCornerShape(20.dp))
            .then(surfaceModifier)
            .testTag("pop_lyric_preview")
            .onGloballyPositioned {
                val bounds = it.boundsInWindow()
                visible = bounds.width > 0f && bounds.height > 0f && bounds.bottom > 0f && bounds.top < view.height
            },
    ) {
        PopLyricsStage(
            state,
            Modifier.fillMaxSize().popStageCamera(frame, style, allowMotion),
            albumBackground,
            appearance,
            style,
            frame,
            interactive = false,
        )
    }
}
