package com.vknxworks.diagctrl.data.diag

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Number formatting for test values, in the phone's locale. Units are SI symbols, the same in every language. */
object Fmt {
    private val locale: Locale get() = Locale.getDefault()

    fun dec(v: Double, places: Int = 1): String = String.format(locale, "%.${places}f", v)

    fun int(v: Number): String = String.format(locale, "%,d", v.toLong())

    /** Bytes as GB or MB with one decimal (decimal units, as phones are sold). */
    fun bytes(b: Long): String = when {
        b >= 1_000_000_000L -> "${dec(b / 1e9)} GB"
        b >= 1_000_000L -> "${dec(b / 1e6)} MB"
        else -> "${int(b / 1000)} kB"
    }

    /**
     * The memory size a phone is sold with, from the slightly smaller total Android reports (part is kept by
     * the system). Null when it doesn't come close to a usual size.
     */
    fun marketedRamGb(totalBytes: Long): Int? {
        val gb = totalBytes / 1e9
        // Up to 3 % over counts as that size: some phones report slightly more than they're sold with.
        return listOf(1, 2, 3, 4, 6, 8, 10, 12, 16, 18, 20, 24, 32, 64).firstOrNull { it * 1.03 >= gb && it - gb < it * 0.25 }
    }

    fun percent(v: Double): String = "${(v * 100).roundToInt()} %"

    fun mah(v: Double): String = "${int(v.roundToInt())} mAh"

    fun celsius(v: Double): String = "${dec(v)} °C"

    fun volts(v: Double): String = "${dec(v, 2)} V"

    fun watts(v: Double): String = "${dec(v)} W"

    fun milliamps(v: Double): String = "${int(abs(v).roundToInt())} mA"

    fun mbps(v: Double): String = "${int(v.roundToInt())} MB/s"

    fun hz(v: Double): String = "${v.roundToInt()} Hz"

    fun db(v: Double): String = "${dec(v, 0)} dB"

    fun seconds(v: Double): String = "${dec(v)} s"

    fun megapixels(w: Int, h: Int): String = "${dec(w.toDouble() * h / 1e6, if (w.toLong() * h >= 10_000_000) 0 else 1)} MP"
}
