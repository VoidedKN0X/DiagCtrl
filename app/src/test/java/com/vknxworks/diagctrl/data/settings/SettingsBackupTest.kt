package com.vknxworks.diagctrl.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsBackupTest {
    private val mine = AppSettings("Example Repairs", "Alice", "alice@example.org", LockTimeout.MINUTES_5, hideScreenshots = true, hideRecents = false)

    @Test fun `a file gives the same settings back on a fresh phone, except the app lock`() {
        val text = SettingsBackups.export(mine, "0.2.0", "2026-12-22T10:00:00+01:00")
        assertFalse(text.contains("lock", ignoreCase = true))
        val got = SettingsBackups.apply(SettingsBackups.parse(text), AppSettings(lockTimeout = LockTimeout.RESTART))
        assertEquals(mine.copy(lockTimeout = LockTimeout.RESTART), got)
    }

    @Test fun `a file never switches a privacy setting off and never changes the app lock`() {
        val lax = AppSettings(lockTimeout = LockTimeout.HOUR_1, hideScreenshots = true, hideRecents = true)
        // A file from before the lock was left out, or a hand-edited one: the field is ignored.
        val got = SettingsBackups.apply(SettingsBackups.parse("""{"format":"diagctrl-settings","version":1,"lockTimeout":"IMMEDIATELY","hideScreenshots":false,"hideRecents":false}"""), lax)
        assertTrue(got.hideScreenshots); assertTrue(got.hideRecents)
        assertEquals(LockTimeout.HOUR_1, got.lockTimeout)
    }

    @Test fun `what a file leaves out stays and odd values are tidied`() {
        val got = SettingsBackups.apply(SettingsBackup(business = "  New\nName  ", contact = "x".repeat(500)), mine)
        assertEquals("New Name", got.business)
        assertEquals("Alice", got.technician)
        assertEquals(TEXT_MAX, got.contact.length)
        assertEquals(LockTimeout.MINUTES_5, got.lockTimeout)
        assertFalse(got.hideRecents)
    }

    @Test fun `other files and newer versions are refused`() {
        assertFalse(assertThrows(BackupFormatException::class.java) { SettingsBackups.parse("not json") }.newer)
        assertFalse(assertThrows(BackupFormatException::class.java) { SettingsBackups.parse("""{"format":"clockctrl-settings","version":1}""") }.newer)
        assertTrue(assertThrows(BackupFormatException::class.java) { SettingsBackups.parse("""{"format":"diagctrl-settings","version":2}""") }.newer)
        // Extra fields from a later version of the same format are ignored.
        assertEquals("A", SettingsBackups.parse("""{"format":"diagctrl-settings","version":1,"business":"A","later":true}""").business)
    }
}
