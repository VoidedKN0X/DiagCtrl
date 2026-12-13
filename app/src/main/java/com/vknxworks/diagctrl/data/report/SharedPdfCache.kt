package com.vknxworks.diagctrl.data.report

import java.io.File

/**
 * The plaintext copy of a report PDF made only so another app can receive it through "Share PDF"
 * (`cacheDir/reports/`, handed out by the FileProvider). It holds the report's title, note and contact details, so it
 * lives as short as possible:
 * - emptied before each new share (only one copy at a time),
 * - emptied [AFTER_SHARE_MS] after a share was started (the receiving app has read it by then),
 * - emptied at every app start, and by "Delete all reports" and "Forgot PIN?".
 *
 * Plain java.io only, so it is unit tested without Android. Call from a background thread.
 */
class SharedPdfCache(private val dir: File) {
    @Volatile private var generation = 0L

    /** A fresh, empty file for the next share. Any earlier shared copy is deleted first. */
    @Synchronized
    fun newFile(name: String): File {
        generation++
        clear()
        dir.mkdirs()
        return File(dir, name)
    }

    /** Marks the current share; pass the value to [clearIfStill] later. */
    val current: Long get() = generation

    /** Deletes the shared copy, unless a newer share has started since [shareGeneration] (that one is still needed). */
    @Synchronized
    fun clearIfStill(shareGeneration: Long): Boolean {
        if (shareGeneration != generation) return false
        clear()
        return true
    }

    /** Deletes every shared copy. */
    @Synchronized
    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    companion object {
        /** Long enough for a mail or chat app to attach the file, short enough that it doesn't stay around. */
        const val AFTER_SHARE_MS = 10 * 60_000L

        fun dirIn(cacheDir: File): File = File(cacheDir, "reports")
    }
}
