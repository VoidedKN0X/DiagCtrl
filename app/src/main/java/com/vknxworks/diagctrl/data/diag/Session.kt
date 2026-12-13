package com.vknxworks.diagctrl.data.diag

import android.content.Context
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The tests run since the app started (or since "Start over"): one result per test, the newest kept. Saving a
 * report copies them; nothing here is written to storage.
 */
class DiagSession {
    private val _results = MutableStateFlow<Map<TestId, TestResult>>(emptyMap())
    val results: StateFlow<Map<TestId, TestResult>> = _results.asStateFlow()

    fun record(result: TestResult) = _results.update { it + (result.id to result) }

    fun forget(id: TestId) = _results.update { it - id }

    fun clear() {
        _results.value = emptyMap()
    }

    /** The button test listens to hardware keys; the activity hands them here while [captureKeys] is on. */
    @Volatile
    var captureKeys = false

    private val _keys = MutableSharedFlow<Int>(extraBufferCapacity = 32)
    val keys: SharedFlow<Int> = _keys.asSharedFlow()

    fun key(code: Int) {
        _keys.tryEmit(code)
    }
}

/** The tests that need nobody, in the order the quick check runs them (quick ones first, GPS last). */
object QuickCheck {
    val order: List<TestId> = listOf(
        TestId.BATTERY,
        TestId.MEMORY,
        TestId.STORAGE,
        TestId.MOTION,
        TestId.VIBRATION,
        TestId.SPEAKER,
        TestId.EARPIECE,
        TestId.MICROPHONES,
        TestId.CAMERAS,
        TestId.CELLULAR,
        TestId.NFC,
        TestId.WIFI,
        TestId.BLUETOOTH,
        TestId.GPS,
    )

    /** Runs one automatic test. */
    suspend fun run(context: Context, id: TestId): TestResult = when (id) {
        TestId.BATTERY -> PowerProbe.battery(context)
        TestId.MEMORY -> MemoryProbe.run(context)
        TestId.STORAGE -> StorageProbe.run(context)
        TestId.MOTION -> SensorProbe.motion(context)
        TestId.VIBRATION -> VibrationProbe.run(context)
        TestId.SPEAKER -> AudioProbe.speaker(context, earpiece = false)
        TestId.EARPIECE -> AudioProbe.speaker(context, earpiece = true)
        TestId.MICROPHONES -> AudioProbe.microphones(context)
        TestId.CAMERAS -> CameraProbe.run(context)
        TestId.CELLULAR -> WirelessProbe.cellular(context)
        TestId.NFC -> WirelessProbe.nfc(context)
        TestId.WIFI -> WirelessProbe.wifi(context)
        TestId.BLUETOOTH -> WirelessProbe.bluetooth(context)
        TestId.GPS -> WirelessProbe.gps(context, maxMillis = 45_000)
        else -> TestResult(id, Outcome.SKIPPED)
    }
}
