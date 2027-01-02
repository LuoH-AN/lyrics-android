package com.luoh.music.lrc.ui.home

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A gently elastic follower; fast lines damp more strongly and new targets retain momentum. */
internal class HomeLyricScrollFollower {
    var velocity: Float = 0f
        private set

    fun reset() { velocity = 0f }

    // Lazy-list offsets are whole pixels, so half-pixel errors cannot always be eliminated.
    fun settled(error: Float): Boolean = abs(error) < .75f && abs(velocity) < 1f

    fun advance(error: Float, elapsedSeconds: Float, durationMs: Int, lineIntervalMs: Long): Float {
        val duration = minOf(durationMs.toLong(), (lineIntervalMs * .85).toLong()).coerceIn(180L, 1500L)
        val omega = 6f / (duration / 1000f)
        // The closed-form spring remains stable after a missed frame; keep real elapsed time.
        val dt = elapsedSeconds.coerceIn(.001f, .25f)
        val damping = .82f + .12f * (1f - (lineIntervalMs / 850f).coerceIn(0f, 1f))
        val decayRate = damping * omega
        val frequency = omega * sqrt(1f - damping * damping)
        val decay = exp(-decayRate * dt)
        val cosine = cos(frequency * dt)
        val sine = sin(frequency * dt)
        val move = error + decay * (-error * cosine + (velocity - decayRate * error) / frequency * sine)
        velocity = decay * (velocity * cosine + (omega * omega * error - decayRate * velocity) / frequency * sine)
        return move
    }
}
