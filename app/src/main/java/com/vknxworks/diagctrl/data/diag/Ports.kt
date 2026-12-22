package com.vknxworks.diagctrl.data.diag

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import com.vknxworks.diagctrl.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** What is plugged into the phone right now. */
data class PortState(
    /** Wired headphones or a headset, by kind ([PortProbe.audioKind] string resources). Empty: none. */
    val audio: List<Int> = emptyList(),
    /** The phone is connected to a computer that talks to it (not only charging from it). */
    val computer: Boolean = false,
    /** USB devices plugged into the phone (a stick, a keyboard, an adapter), by name. */
    val devices: List<String> = emptyList(),
) {
    val anything: Boolean get() = audio.isNotEmpty() || computer || devices.isNotEmpty()
    val data: Boolean get() = computer || devices.isNotEmpty()

    /** Everything seen in either state: what was plugged in at some point during the test. */
    operator fun plus(o: PortState) = PortState((audio + o.audio).distinct(), computer || o.computer, (devices + o.devices).distinct())
}

/**
 * The headphone jack and the USB port: what the phone itself notices when something is plugged in. Reading this
 * needs no permission; DiagCtrl never opens a USB device or reads from one.
 */
object PortProbe {
    /** The name for a wired sound output, or null for one that isn't wired (speaker, earpiece, Bluetooth). */
    fun audioKind(type: Int): Int? = when (type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> R.string.port_headset
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_LINE_ANALOG -> R.string.port_headphones
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY,
        AudioDeviceInfo.TYPE_LINE_DIGITAL, AudioDeviceInfo.TYPE_DOCK,
        -> R.string.port_usb_audio
        else -> null
    }

    private fun wiredOutputs(context: Context): List<AudioDeviceInfo> =
        runCatching { context.getSystemService(AudioManager::class.java)?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.filter { audioKind(it.type) != null } }
            .getOrNull().orEmpty()

    fun read(context: Context): PortState {
        val audio = wiredOutputs(context).mapNotNull { audioKind(it.type) }.distinct()
        // Android keeps the last "USB state" announcement around: connected and set up by a computer means data flows.
        val usb = runCatching { context.registerReceiver(null, IntentFilter("android.hardware.usb.action.USB_STATE")) }.getOrNull()
        val computer = usb != null && usb.getBooleanExtra("connected", false) && usb.getBooleanExtra("configured", false)
        val devices = runCatching {
            context.getSystemService(UsbManager::class.java)?.deviceList?.values?.map { d ->
                listOfNotNull(d.manufacturerName, d.productName).joinToString(" ").trim().take(60).ifBlank { "USB %04x:%04x".format(d.vendorId, d.productId) }
            }
        }.getOrNull().orEmpty().distinct()
        return PortState(audio, computer, devices)
    }

    /** A one-second tone on the wired headphones (not the loudspeaker). False when none are plugged in. */
    suspend fun playOnWired(context: Context): Boolean {
        val out = wiredOutputs(context).firstOrNull() ?: return false
        val tone = Tone.sine(1000.0, 1.0, RATE, amplitude = 0.25)
        withContext(Dispatchers.IO) {
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(tone.size * 2)
                .build()
            try {
                track.setPreferredDevice(out)
                track.write(tone, 0, tone.size)
                track.play()
                delay(1_200)
            } finally {
                runCatching { track.stop() }
                track.release()
            }
        }
        return true
    }

    private const val RATE = 44_100

    /**
     * The verdict. Headphones that were plugged in count only when the tone was heard in them ([heard]); a computer
     * or USB device that the phone recognised proves the data pins. Nothing recognised at all is a failed port when
     * something was plugged in ([heard] is then false: "nothing happens"), and no test otherwise.
     */
    fun outcome(seen: PortState, heard: Boolean?): Outcome = when {
        seen.audio.isNotEmpty() && heard == false -> Outcome.FAIL
        seen.audio.isNotEmpty() && heard == true -> Outcome.PASS
        seen.data -> Outcome.PASS
        heard == false -> Outcome.FAIL
        else -> Outcome.SKIPPED
    }

    fun details(context: Context, seen: PortState, heard: Boolean?): List<Detail> {
        val s = { id: Int -> context.getString(id) }
        val d = mutableListOf<Detail>()
        d += Detail(s(R.string.port_audio), if (seen.audio.isEmpty()) s(R.string.port_nothing) else seen.audio.joinToString(", ") { s(it) })
        if (seen.audio.isNotEmpty() && heard != null) d += Detail(s(R.string.port_tone), s(if (heard) R.string.port_tone_heard else R.string.port_tone_not_heard))
        d += Detail(
            s(R.string.port_usb),
            when {
                seen.devices.isNotEmpty() -> seen.devices.joinToString(", ")
                seen.computer -> s(R.string.port_computer)
                else -> s(R.string.port_nothing)
            },
        )
        if (!seen.anything && heard == false) d += Detail(s(R.string.v_note), s(R.string.port_not_recognised))
        return d
    }

    fun result(context: Context, seen: PortState, heard: Boolean?): TestResult =
        TestResult(TestId.PORTS, outcome(seen, heard), details(context, seen, heard), manual = seen.audio.isNotEmpty() || !seen.anything)
}
