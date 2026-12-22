package com.vknxworks.diagctrl.data.diag

import android.media.AudioDeviceInfo
import com.vknxworks.diagctrl.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PortsTest {
    private val phones = PortState(audio = listOf(R.string.port_headphones))
    private val pc = PortState(computer = true)

    @Test fun `headphones pass only when the tone was heard in them`() {
        assertEquals(Outcome.PASS, PortProbe.outcome(phones, heard = true))
        assertEquals(Outcome.FAIL, PortProbe.outcome(phones, heard = false))
        // Plugged in and recognised, but nobody listened yet: the data connection decides, or nothing does.
        assertEquals(Outcome.SKIPPED, PortProbe.outcome(phones, heard = null))
        assertEquals(Outcome.FAIL, PortProbe.outcome(phones + pc, heard = false))
    }

    @Test fun `a computer or a usb device proves the port`() {
        assertEquals(Outcome.PASS, PortProbe.outcome(pc, heard = null))
        assertEquals(Outcome.PASS, PortProbe.outcome(PortState(devices = listOf("Example Stick")), heard = null))
    }

    @Test fun `nothing recognised fails only when something was plugged in`() {
        assertEquals(Outcome.SKIPPED, PortProbe.outcome(PortState(), heard = null))
        assertEquals(Outcome.FAIL, PortProbe.outcome(PortState(), heard = false))
    }

    @Test fun `what was seen during the test adds up`() {
        val seen = PortState() + phones + pc + phones
        assertEquals(listOf(R.string.port_headphones), seen.audio)
        assertEquals(true, seen.computer)
    }

    @Test fun `only wired outputs count as headphones`() {
        assertEquals(R.string.port_headset, PortProbe.audioKind(AudioDeviceInfo.TYPE_WIRED_HEADSET))
        assertEquals(R.string.port_usb_audio, PortProbe.audioKind(AudioDeviceInfo.TYPE_USB_HEADSET))
        assertNull(PortProbe.audioKind(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertNull(PortProbe.audioKind(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
    }
}
