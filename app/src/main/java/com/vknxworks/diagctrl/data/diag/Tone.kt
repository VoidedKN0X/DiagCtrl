package com.vknxworks.diagctrl.data.diag

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Tone maths for the speaker and microphone tests: play a sine wave, record it, and measure how much of the
 * recording is that tone. Pure Kotlin, no Android, so it can be unit-tested.
 */
object Tone {
    /** [seconds] of a sine at [hz], 16-bit mono, with 20 ms fades so it doesn't click. */
    fun sine(hz: Double, seconds: Double, rate: Int, amplitude: Double = 0.7): ShortArray {
        val n = (seconds * rate).toInt()
        val fade = (0.02 * rate).toInt().coerceAtLeast(1)
        return ShortArray(n) { i ->
            val env = minOf(1.0, i / fade.toDouble(), (n - 1 - i) / fade.toDouble())
            (sin(2 * PI * hz * i / rate) * amplitude * env * Short.MAX_VALUE).toInt().toShort()
        }
    }

    /** The power of [hz] in [samples] (Goertzel), normalised so a full-scale sine gives about 0.25. */
    fun power(samples: ShortArray, from: Int, to: Int, hz: Double, rate: Int): Double {
        val n = to - from
        if (n <= 0) return 0.0
        val k = (0.5 + n * hz / rate).toInt()
        val w = 2 * PI * k / n
        val coeff = 2 * cos(w)
        var s1 = 0.0
        var s2 = 0.0
        for (i in from until to) {
            val s0 = samples[i] / 32768.0 + coeff * s1 - s2
            s2 = s1
            s1 = s0
        }
        val p = s1 * s1 + s2 * s2 - coeff * s1 * s2
        return p / (n.toDouble() * n)
    }

    /** Root mean square of [samples] between [from] and [to], 0 to 1. */
    fun rms(samples: ShortArray, from: Int = 0, to: Int = samples.size): Double {
        if (to <= from) return 0.0
        var sum = 0.0
        for (i in from until to) {
            val v = samples[i] / 32768.0
            sum += v * v
        }
        return sqrt(sum / (to - from))
    }

    /** A level in dB relative to full scale, never below -120. */
    fun dbfs(level: Double): Double = 20 * log10(max(level, 1e-6))

    /**
     * How clearly the tone at [hz] stands out in [samples]: its power over the average power of nearby
     * frequencies that are not the tone. Over about 20 means the tone is plainly there.
     */
    fun prominence(samples: ShortArray, hz: Double, rate: Int): Double {
        if (samples.size < rate / 10) return 0.0
        // Skip the first 100 ms: the recording starts before the tone reaches the microphone.
        val from = rate / 10
        val to = samples.size
        val tone = power(samples, from, to, hz, rate)
        val others = listOf(0.62, 0.71, 0.83, 1.21, 1.37, 1.53).map { power(samples, from, to, hz * it, rate) }
        val floor = others.average().coerceAtLeast(1e-12)
        return tone / floor
    }
}
