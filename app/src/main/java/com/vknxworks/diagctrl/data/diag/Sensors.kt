package com.vknxworks.diagctrl.data.diag

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.vknxworks.diagctrl.R
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.sqrt

/** Readings from one sensor over a short time. */
class Samples(val values: List<FloatArray>) {
    val count: Int get() = values.size

    /** Length of each reading's first three values (for 3-axis sensors). */
    fun magnitudes(): List<Double> = values.map { v ->
        val x = v.getOrElse(0) { 0f }.toDouble()
        val y = v.getOrElse(1) { 0f }.toDouble()
        val z = v.getOrElse(2) { 0f }.toDouble()
        sqrt(x * x + y * y + z * z)
    }

    fun first(): List<Double> = values.map { it.getOrElse(0) { 0f }.toDouble() }
}

fun List<Double>.mean(): Double = if (isEmpty()) 0.0 else average()

fun List<Double>.std(): Double {
    if (size < 2) return 0.0
    val m = mean()
    return sqrt(sumOf { (it - m) * (it - m) } / (size - 1))
}

object SensorProbe {
    fun manager(context: Context): SensorManager? = context.getSystemService(SensorManager::class.java)

    /** Every reading of [sensor], for as long as it's collected. */
    fun stream(sm: SensorManager, sensor: Sensor, delay: Int = SensorManager.SENSOR_DELAY_GAME): Flow<FloatArray> = callbackFlow {
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                trySend(event.values.copyOf())
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
        }
        sm.registerListener(listener, sensor, delay)
        awaitClose { sm.unregisterListener(listener) }
    }

    /** Collects [sensor] for [millis]. */
    suspend fun sample(sm: SensorManager, sensor: Sensor, millis: Long, delay: Int = SensorManager.SENSOR_DELAY_GAME): Samples {
        val out = mutableListOf<FloatArray>()
        withTimeoutOrNull(millis) { stream(sm, sensor, delay).collect { out += it } }
        return Samples(out)
    }

    private class Check(val type: Int, val name: Int, val unit: String, val ok: (Samples) -> Boolean, val shown: (Samples) -> String)

    /**
     * The motion and environment sensors, each read for a moment and checked for readings that make sense
     * for a phone lying still or held: gravity about 9.8 m/s², a magnetic field of the Earth's strength, air
     * pressure of the Earth's atmosphere.
     */
    suspend fun motion(context: Context): TestResult {
        val sm = manager(context) ?: return TestResult(TestId.MOTION, Outcome.NOT_PRESENT)
        val checks = listOf(
            Check(Sensor.TYPE_ACCELEROMETER, R.string.s_accelerometer, "m/s²", { s -> s.count > 3 && s.magnitudes().mean() in 6.5..13.0 }) { s -> Fmt.dec(s.magnitudes().mean(), 2) + " m/s²" },
            Check(Sensor.TYPE_GYROSCOPE, R.string.s_gyroscope, "rad/s", { s -> s.count > 3 && s.magnitudes().all { it.isFinite() && it < 35 } }) { s -> Fmt.dec(s.magnitudes().mean(), 3) + " rad/s" },
            Check(Sensor.TYPE_MAGNETIC_FIELD, R.string.s_compass, "µT", { s -> s.count > 3 && s.magnitudes().mean() in 5.0..600.0 }) { s -> Fmt.dec(s.magnitudes().mean(), 0) + " µT" },
            Check(Sensor.TYPE_PRESSURE, R.string.s_barometer, "hPa", { s -> s.count > 0 && s.first().mean() in 300.0..1100.0 }) { s -> Fmt.dec(s.first().mean(), 0) + " hPa" },
            Check(Sensor.TYPE_GRAVITY, R.string.s_gravity, "m/s²", { s -> s.count > 3 && s.magnitudes().mean() in 6.5..13.0 }) { s -> Fmt.dec(s.magnitudes().mean(), 2) + " m/s²" },
            Check(Sensor.TYPE_ROTATION_VECTOR, R.string.s_rotation, "", { s -> s.count > 3 }) { s -> context.getString(R.string.v_readings, s.count) },
        )
        val details = mutableListOf<Detail>()
        var failed = false
        var anyPresent = false
        for (c in checks) {
            val sensor = sm.getDefaultSensor(c.type)
            if (sensor == null) {
                details += Detail(context.getString(c.name), context.getString(R.string.v_not_present))
                continue
            }
            anyPresent = true
            // The barometer often reports only a few times a second.
            val s = sample(sm, sensor, if (c.type == Sensor.TYPE_PRESSURE) 2_500L else 1_200L)
            val ok = c.ok(s)
            if (!ok) failed = true
            details += Detail(
                context.getString(c.name),
                if (s.count == 0) context.getString(R.string.v_no_readings) else c.shown(s) + " · " + context.getString(if (ok) R.string.v_ok else R.string.v_odd),
            )
        }
        val outcome = when {
            !anyPresent -> Outcome.NOT_PRESENT
            failed -> Outcome.FAIL
            else -> Outcome.PASS
        }
        return TestResult(TestId.MOTION, outcome, details)
    }
}
