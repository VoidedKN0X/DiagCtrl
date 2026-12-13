package com.vknxworks.diagctrl.data.diag

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ToneTest {
    private val rate = 48_000

    @Test
    fun aClearToneStandsOut() {
        val s = Tone.sine(1_000.0, 1.0, rate)
        assertTrue(Tone.prominence(s, 1_000.0, rate) > 100)
    }

    @Test
    fun noiseAloneDoesNot() {
        val r = Random(7)
        val s = ShortArray(rate) { (r.nextInt(-3000, 3000)).toShort() }
        assertTrue(Tone.prominence(s, 1_000.0, rate) < 5)
    }

    @Test
    fun aQuietToneInNoiseStillShows() {
        val r = Random(3)
        val tone = Tone.sine(1_000.0, 1.0, rate, amplitude = 0.05)
        val s = ShortArray(rate) { (tone[it] + r.nextInt(-800, 800)).coerceIn(-32768, 32767).toShort() }
        assertTrue(Tone.prominence(s, 1_000.0, rate) > 20)
    }

    @Test
    fun rmsOfAFullSineIsAbout0_7() {
        val s = Tone.sine(1_000.0, 1.0, rate, amplitude = 1.0)
        val v = Tone.rms(s)
        assertTrue(v in 0.68..0.72)
    }
}
