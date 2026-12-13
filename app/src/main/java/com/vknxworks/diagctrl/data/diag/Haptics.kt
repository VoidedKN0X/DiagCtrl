package com.vknxworks.diagctrl.data.diag

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.biometrics.BiometricManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.vknxworks.diagctrl.R
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

object VibrationProbe {
    fun vibrator(context: Context): Vibrator? =
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator?.takeIf { it.hasVibrator() }

    fun buzz(context: Context, millis: Long = 600) {
        vibrator(context)?.vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    /**
     * Runs the motor while the accelerometer watches: a working motor makes the readings shake far more than
     * the phone does lying still. Best with the phone on a table. When the shaking can't be told apart (the
     * phone is held, or has no accelerometer), someone has to say whether they felt it ([Outcome.SKIPPED]).
     */
    suspend fun run(context: Context): TestResult {
        val vib = vibrator(context) ?: return TestResult(TestId.VIBRATION, Outcome.NOT_PRESENT)
        val s = { id: Int -> context.getString(id) }
        val d = mutableListOf<Detail>()
        d += Detail(s(R.string.v_amplitude_control), s(if (vib.hasAmplitudeControl()) R.string.v_yes else R.string.v_no))
        val sm = context.getSystemService(SensorManager::class.java)
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || accel == null) {
            vib.vibrate(VibrationEffect.createOneShot(800, VibrationEffect.DEFAULT_AMPLITUDE))
            return TestResult(TestId.VIBRATION, Outcome.SKIPPED, d)
        }
        val still = SensorProbe.sample(sm, accel, 700, SensorManager.SENSOR_DELAY_FASTEST).magnitudes().std()
        val shaking = coroutineScope {
            val sampling = async { SensorProbe.sample(sm, accel, 1_000, SensorManager.SENSOR_DELAY_FASTEST) }
            delay(100)
            vib.vibrate(VibrationEffect.createOneShot(800, VibrationEffect.DEFAULT_AMPLITUDE))
            sampling.await()
        }.magnitudes().std()
        val ratio = shaking / still.coerceAtLeast(0.005)
        d += Detail(s(R.string.v_shake), "× " + Fmt.dec(ratio))
        return if (ratio >= 3.0 && shaking >= 0.03) TestResult(TestId.VIBRATION, Outcome.PASS, d)
        else TestResult(TestId.VIBRATION, Outcome.SKIPPED, d + Detail(s(R.string.v_note), s(R.string.v_vibration_unclear)))
    }
}

object BiometricProbe {
    enum class State { NONE, NOT_ENROLLED, READY, UNAVAILABLE }

    fun state(context: Context): State {
        val pm = context.packageManager
        val hasHardware = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) || pm.hasSystemFeature(PackageManager.FEATURE_FACE) || pm.hasSystemFeature(PackageManager.FEATURE_IRIS)
        val bm = context.getSystemService(BiometricManager::class.java) ?: return if (hasHardware) State.UNAVAILABLE else State.NONE
        return when (bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)) {
            BiometricManager.BIOMETRIC_SUCCESS -> State.READY
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> State.NOT_ENROLLED
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> if (hasHardware) State.UNAVAILABLE else State.NONE
            else -> if (hasHardware) State.UNAVAILABLE else State.NONE
        }
    }

    fun kinds(context: Context): String {
        val pm = context.packageManager
        return buildList {
            if (pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)) add(context.getString(R.string.v_fingerprint))
            if (pm.hasSystemFeature(PackageManager.FEATURE_FACE)) add(context.getString(R.string.v_face))
            if (pm.hasSystemFeature(PackageManager.FEATURE_IRIS)) add(context.getString(R.string.v_iris))
        }.joinToString(" · ")
    }

    fun strong(context: Context): Boolean = runCatching {
        context.getSystemService(BiometricManager::class.java)?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)
}
