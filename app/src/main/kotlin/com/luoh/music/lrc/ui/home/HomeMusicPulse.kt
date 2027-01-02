package com.luoh.music.lrc.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.luoh.music.lrc.R
import com.luoh.music.lrc.ui.agora.LocalAgoraMotionPolicy
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.exp
import kotlin.math.sqrt

private class MusicPulseInput {
    @Volatile var level = 0f
    @Volatile var capturedAtNs = 0L
    fun clear() { level = 0f; capturedAtNs = 0L }
}

/** Bass energy and positive onsets, normalized against the recent signal rather than a timer. */
private class MusicPulseAnalyzer {
    private var peak = .10f
    private var average = 0f

    fun sample(fft: ByteArray, samplingRate: Int): Float {
        val rate = samplingRate / 1000f
        if (fft.size < 4 || rate <= 0f) return 0f
        val lastBin = fft.size / 2 - 1
        val first = (40f * fft.size / rate).toInt().coerceIn(1, lastBin)
        fun energy(untilHz: Float): Float {
            val last = (untilHz * fft.size / rate).toInt().coerceIn(first, lastBin)
            var sum = 0f
            for (bin in first..last) {
                val real = fft[bin * 2].toInt()
                val imaginary = fft[bin * 2 + 1].toInt()
                sum += real * real + imaginary * imaginary
            }
            return sqrt(sum / (last - first + 1)) / 128f
        }
        val strength = energy(220f) * .75f + energy(3000f) * .25f
        peak = maxOf(strength, peak * .992f, .035f)
        val onset = ((strength - average) * 3f / peak).coerceIn(0f, 1f)
        average += (strength - average) * .08f
        if (strength < .001f) return 0f
        return (.62f * (strength / peak).coerceIn(0f, 1f) + .38f * onset).coerceIn(0f, 1f)
    }
}

/** Output-mix visualization only: no microphone recording, audio files or network requests. */
@Composable
internal fun rememberHomeMusicPulse(enabled: Boolean, visible: Boolean, playing: Boolean): State<Float> {
    val context = LocalContext.current.applicationContext
    val allowMotion = LocalAgoraMotionPolicy.current.allowContinuousMotion
    val active = enabled && visible && playing && allowMotion
    val input = remember { MusicPulseInput() }
    val pulse = remember { mutableFloatStateOf(0f) }
    val failureReported = remember { booleanArrayOf(false) }
    val available = remember { mutableStateOf(false) }
    DisposableEffect(context, active, enabled) {
        input.clear()
        available.value = false
        val accepting = AtomicBoolean(active)
        var visualizer: Visualizer? = null
        if (!enabled) failureReported[0] = false
        if (active) {
            try {
                check(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                val source = Visualizer(0).also { visualizer = it }
                source.setEnabled(false)
                val range = Visualizer.getCaptureSizeRange()
                check(source.setCaptureSize(minOf(1024, range[1]).coerceAtLeast(range[0])) == Visualizer.SUCCESS)
                check(source.setScalingMode(Visualizer.SCALING_MODE_AS_PLAYED) == Visualizer.SUCCESS)
                val analyzer = MusicPulseAnalyzer()
                val listener = object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(source: Visualizer, waveform: ByteArray, samplingRate: Int) = Unit
                    override fun onFftDataCapture(source: Visualizer, fft: ByteArray, samplingRate: Int) {
                        if (!accepting.get()) return
                        input.level = analyzer.sample(fft, samplingRate)
                        input.capturedAtNs = System.nanoTime()
                    }
                }
                check(source.setDataCaptureListener(listener, minOf(20_000, Visualizer.getMaxCaptureRate()), false, true) == Visualizer.SUCCESS)
                check(source.setEnabled(true) == Visualizer.SUCCESS)
                available.value = true
                failureReported[0] = false
            } catch (_: RuntimeException) {
                accepting.set(false)
                input.clear()
                runCatching { visualizer?.release() }
                visualizer = null
                if (!failureReported[0]) {
                    failureReported[0] = true
                    Toast.makeText(context, R.string.music_reactive_unavailable, Toast.LENGTH_LONG).show()
                }
            }
        }
        onDispose {
            accepting.set(false)
            input.clear()
            available.value = false
            runCatching { visualizer?.setDataCaptureListener(null, 0, false, false) }
            runCatching { visualizer?.setEnabled(false) }
            runCatching { visualizer?.release() }
        }
    }
    LaunchedEffect(active, visible, allowMotion, available.value) {
        if (!visible || !allowMotion) {
            pulse.floatValue = 0f
            return@LaunchedEffect
        }
        var previousFrame = withFrameNanos { it }
        while ((active && available.value) || pulse.floatValue > .001f) {
            withFrameNanos { frame ->
                val dt = ((frame - previousFrame) / 1_000_000_000f).coerceIn(.001f, .25f)
                previousFrame = frame
                val target = if (active && available.value && input.capturedAtNs != 0L &&
                    System.nanoTime() - input.capturedAtNs < 350_000_000L) input.level else 0f
                val current = pulse.floatValue
                val time = if (target > current) .055f else .24f
                pulse.floatValue = (current + (target - current) * (1f - exp(-dt / time))).coerceIn(0f, 1f)
            }
        }
        pulse.floatValue = 0f
    }
    return pulse
}
