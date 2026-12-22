package com.vknxworks.diagctrl.data.diag

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import com.vknxworks.diagctrl.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/** What one play-and-record round heard. */
data class Loop(
    /** How clearly the tone stood out from everything else the microphone picked up (see [Tone.prominence]). */
    val prominence: Double,
    /** The tone's level in the recording, dB below full scale. */
    val toneDb: Double,
    /** Everything recorded, dB below full scale. */
    val totalDb: Double,
    val recorded: Boolean,
    /** Where Android actually played the tone (an AudioDeviceInfo type), or null if it didn't say. */
    val routedTo: Int? = null,
)

/**
 * The speaker, earpiece and microphone tests. The phone plays a tone through a speaker while recording with a
 * microphone, then checks the recording for that tone, so both parts are tested without anyone listening.
 * The volume is raised for the test and put back afterwards.
 */
object AudioProbe {
    const val RATE = 48_000
    const val HZ = 1_000.0

    fun canRecord(context: Context) =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun am(context: Context) = context.getSystemService(AudioManager::class.java)

    fun builtInMics(context: Context): List<AudioDeviceInfo> =
        am(context)?.getDevices(AudioManager.GET_DEVICES_INPUTS)?.filter { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }.orEmpty()

    private fun output(context: Context, type: Int): AudioDeviceInfo? =
        am(context)?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.firstOrNull { it.type == type }

    fun hasEarpiece(context: Context): Boolean =
        output(context, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE) != null ||
            am(context)?.availableCommunicationDevices?.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE } == true

    /**
     * Plays the tone through the loudspeaker ([earpiece] false) or the earpiece, records with [mic] (or the
     * phone's choice) using [source], and measures the tone in the recording.
     */
    @SuppressLint("MissingPermission")
    suspend fun loop(
        context: Context,
        earpiece: Boolean,
        mic: AudioDeviceInfo? = null,
        source: Int = MediaRecorder.AudioSource.MIC,
        seconds: Double = 1.2,
    ): Loop = withContext(Dispatchers.IO) {
        val am = am(context) ?: return@withContext Loop(0.0, -120.0, -120.0, false)
        val stream = if (earpiece) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
        val oldVolume = am.getStreamVolume(stream)
        val oldMode = am.mode
        val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val total = ((seconds + 0.5) * RATE).toInt()
        val record = try {
            AudioRecord.Builder()
                .setAudioSource(source)
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(maxOf(minBuf * 4, RATE))
                .build()
        } catch (e: Exception) {
            return@withContext Loop(0.0, -120.0, -120.0, false)
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return@withContext Loop(0.0, -120.0, -120.0, false)
        }
        if (mic != null) record.setPreferredDevice(mic)
        val tone = Tone.sine(HZ, seconds, RATE, amplitude = if (earpiece) 0.9 else 0.6)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(if (earpiece) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(tone.size * 2)
            .build()
        val buffer = ShortArray(total)
        var routed: Int? = null
        try {
            if (earpiece) {
                am.mode = AudioManager.MODE_IN_COMMUNICATION
                am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }?.let { am.setCommunicationDevice(it) }
                output(context, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE)?.let { track.setPreferredDevice(it) }
            } else {
                // Not to headphones or a Bluetooth speaker that happens to be connected.
                output(context, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)?.let { track.setPreferredDevice(it) }
            }
            val max = am.getStreamMaxVolume(stream)
            runCatching { am.setStreamVolume(stream, (max * if (earpiece) 1.0 else 0.6).toInt().coerceAtLeast(1), 0) }
            track.write(tone, 0, tone.size)
            record.startRecording()
            coroutineScope {
                val reader = async {
                    var got = 0
                    while (got < total) {
                        val n = record.read(buffer, got, minOf(4096, total - got))
                        if (n <= 0) break
                        got += n
                    }
                    got
                }
                delay(250)
                track.play()
                delay(200)
                routed = runCatching { track.routedDevice?.type }.getOrNull()
                reader.await()
            }
        } finally {
            runCatching { track.stop() }
            track.release()
            runCatching { record.stop() }
            record.release()
            runCatching { am.setStreamVolume(stream, oldVolume, 0) }
            if (earpiece) {
                runCatching { am.clearCommunicationDevice() }
                am.mode = oldMode
            }
        }
        val prominence = Tone.prominence(buffer, HZ, RATE)
        val tonePower = Tone.power(buffer, RATE / 10, buffer.size, HZ, RATE)
        Loop(
            prominence = prominence,
            toneDb = Tone.dbfs(sqrt(2 * tonePower)),
            totalDb = Tone.dbfs(Tone.rms(buffer)),
            recorded = Tone.rms(buffer) > 0.0,
            routedTo = routed,
        )
    }

    /**
     * The loudspeaker plainly reached the microphone: the tone stands out from the noise and is really there. A
     * recording that is next to digital silence (below [MIN_TONE_DB], a few steps of the 16-bit scale) can show a
     * "clear" tone by accident of rounding; that is not a tone that was heard.
     */
    fun heard(loop: Loop, earpiece: Boolean): Boolean =
        loop.recorded && loop.toneDb >= MIN_TONE_DB && loop.prominence >= (if (earpiece) 12.0 else 30.0)

    /** The quietest tone level that counts as heard, in dBFS. */
    const val MIN_TONE_DB = -80.0

    fun details(context: Context, loop: Loop): List<Detail> = listOf(
        Detail(context.getString(R.string.v_tone_level), Fmt.db(loop.toneDb) + "FS"),
        // The tone's power over the noise around it, in dB (capped: past 60 dB it's simply clear).
        Detail(context.getString(R.string.v_clarity), Fmt.db((10 * kotlin.math.log10(loop.prominence.coerceAtLeast(1.0))).coerceAtMost(60.0))),
    )

    /** Loudspeaker or earpiece. A tone that wasn't heard needs a person to listen ([Outcome.SKIPPED]). */
    suspend fun speaker(context: Context, earpiece: Boolean): TestResult {
        val id = if (earpiece) TestId.EARPIECE else TestId.SPEAKER
        if (earpiece && !hasEarpiece(context)) return TestResult(id, Outcome.NOT_PRESENT)
        if (!canRecord(context)) {
            return TestResult(id, Outcome.SKIPPED, listOf(Detail(context.getString(R.string.v_note), context.getString(R.string.v_needs_mic_permission))))
        }
        val loop = loop(context, earpiece)
        val d = details(context, loop)
        // The phone may quietly play "earpiece" sound through the loudspeaker; then the earpiece wasn't tested.
        val wanted = if (earpiece) AudioDeviceInfo.TYPE_BUILTIN_EARPIECE else AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        if (loop.routedTo != null && loop.routedTo != wanted) {
            return TestResult(id, Outcome.SKIPPED, d + Detail(context.getString(R.string.v_note), context.getString(R.string.v_wrong_route)))
        }
        return if (heard(loop, earpiece)) TestResult(id, Outcome.PASS, d)
        else TestResult(id, Outcome.SKIPPED, d + Detail(context.getString(R.string.v_note), context.getString(R.string.v_not_heard)))
    }

    /**
     * Every built-in microphone Android lets apps choose, each recording the loudspeaker's tone. Some phones
     * only let apps use one microphone directly; the video microphone (often the top or back one) is then
     * tried as a second.
     */
    suspend fun microphones(context: Context): TestResult {
        if (!canRecord(context)) {
            return TestResult(TestId.MICROPHONES, Outcome.SKIPPED, listOf(Detail(context.getString(R.string.v_note), context.getString(R.string.v_needs_mic_permission))))
        }
        val mics = builtInMics(context)
        val tries: List<Pair<String, suspend () -> Loop>> = if (mics.size > 1) {
            mics.mapIndexed { i, m ->
                val name = m.address.takeIf { it.isNotBlank() }?.let { "${i + 1} ($it)" } ?: "${i + 1}"
                context.getString(R.string.v_mic_n, name) to suspend { loop(context, earpiece = false, mic = m) }
            }
        } else {
            listOf(
                context.getString(R.string.v_mic_main) to suspend { loop(context, earpiece = false, source = MediaRecorder.AudioSource.MIC) },
                context.getString(R.string.v_mic_video) to suspend { loop(context, earpiece = false, source = MediaRecorder.AudioSource.CAMCORDER) },
            )
        }
        val d = mutableListOf<Detail>()
        var allHeard = true
        var anyHeard = false
        for ((name, run) in tries) {
            val l = run()
            val ok = heard(l, earpiece = false)
            if (ok) anyHeard = true else allHeard = false
            d += Detail(name, (if (l.recorded) Fmt.db(l.toneDb) + "FS · " else "") + context.getString(if (ok) R.string.v_ok else R.string.v_not_heard_short))
            delay(200)
        }
        val described = runCatching { am(context)?.microphones?.size ?: 0 }.getOrDefault(0)
        if (described > 0) d += Detail(context.getString(R.string.v_mics_listed), described.toString())
        val outcome = when {
            allHeard -> Outcome.PASS
            // Nothing heard on any: the speaker may be the problem, not the microphones. Someone has to check.
            !anyHeard -> Outcome.SKIPPED
            else -> Outcome.FAIL
        }
        return TestResult(TestId.MICROPHONES, outcome, d)
    }

    /** Records [seconds] from the phone's main microphone and returns the samples (for the listen-back check). */
    @SuppressLint("MissingPermission")
    suspend fun recordClip(seconds: Double, onLevel: (Double) -> Unit): ShortArray = withContext(Dispatchers.IO) {
        val total = (seconds * RATE).toInt()
        val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf * 4, RATE))
        } catch (e: Exception) {
            return@withContext ShortArray(0)
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return@withContext ShortArray(0)
        }
        val buffer = ShortArray(total)
        try {
            record.startRecording()
            var got = 0
            while (got < total) {
                val n = record.read(buffer, got, minOf(2400, total - got))
                if (n <= 0) break
                onLevel(Tone.rms(buffer, got, got + n))
                got += n
            }
        } finally {
            runCatching { record.stop() }
            record.release()
        }
        buffer
    }

    /** Plays [samples] through the loudspeaker. */
    suspend fun play(context: Context, samples: ShortArray) = withContext(Dispatchers.IO) {
        if (samples.isEmpty()) return@withContext
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()
        try {
            output(context, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)?.let { track.setPreferredDevice(it) }
            track.write(samples, 0, samples.size)
            track.play()
            delay((samples.size * 1000L / RATE) + 200)
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }

    /** Plays the test tone through the loudspeaker or earpiece without recording, for someone to listen. */
    suspend fun beep(context: Context, earpiece: Boolean) {
        val am = am(context) ?: return
        val oldMode = am.mode
        val stream = if (earpiece) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
        val oldVolume = am.getStreamVolume(stream)
        val tone = Tone.sine(HZ, 1.0, RATE, amplitude = 0.6)
        withContext(Dispatchers.IO) {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(if (earpiece) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(tone.size * 2)
                .build()
            try {
                if (earpiece) {
                    am.mode = AudioManager.MODE_IN_COMMUNICATION
                    am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }?.let { am.setCommunicationDevice(it) }
                    output(context, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE)?.let { track.setPreferredDevice(it) }
                } else {
                    output(context, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)?.let { track.setPreferredDevice(it) }
                }
                val max = am.getStreamMaxVolume(stream)
                runCatching { am.setStreamVolume(stream, (max * 0.7).toInt().coerceAtLeast(1), 0) }
                track.write(tone, 0, tone.size)
                track.play()
                delay(1_200)
            } finally {
                runCatching { track.stop() }
                track.release()
                runCatching { am.setStreamVolume(stream, oldVolume, 0) }
                if (earpiece) {
                    runCatching { am.clearCommunicationDevice() }
                    am.mode = oldMode
                }
            }
        }
    }
}
