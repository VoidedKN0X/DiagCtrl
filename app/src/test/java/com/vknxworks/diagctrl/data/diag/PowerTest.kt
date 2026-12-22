package com.vknxworks.diagctrl.data.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PowerTest {
    /** Android reports 0 when the battery driver has no cycle counter (and nothing at all before Android 14). */
    @Test
    fun zeroOrMissingCyclesAreNotAReading() {
        assertNull(PowerProbe.reportedCycles(0))
        assertNull(PowerProbe.reportedCycles(-1))
        assertEquals(1, PowerProbe.reportedCycles(1))
        assertEquals(412, PowerProbe.reportedCycles(412))
    }

    /** A "tone" at -92 dBFS is rounding noise, however clean it looks: the earpiece test must not pass on it. */
    @Test
    fun aToneNextToSilenceIsNotHeard() {
        org.junit.Assert.assertFalse(AudioProbe.heard(Loop(prominence = 40.0, toneDb = -92.0, totalDb = -91.0, recorded = true), earpiece = true))
        org.junit.Assert.assertFalse(AudioProbe.heard(Loop(prominence = 400.0, toneDb = -120.0, totalDb = -120.0, recorded = true), earpiece = false))
        org.junit.Assert.assertTrue(AudioProbe.heard(Loop(prominence = 40.0, toneDb = -45.0, totalDb = -44.0, recorded = true), earpiece = true))
        org.junit.Assert.assertTrue(AudioProbe.heard(Loop(prominence = 400.0, toneDb = -11.0, totalDb = -11.0, recorded = true), earpiece = false))
        // Heard but drowned in noise: still not a pass.
        org.junit.Assert.assertFalse(AudioProbe.heard(Loop(prominence = 3.0, toneDb = -40.0, totalDb = -30.0, recorded = true), earpiece = true))
    }
}
