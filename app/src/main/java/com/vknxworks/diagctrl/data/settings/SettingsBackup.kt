package com.vknxworks.diagctrl.data.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * DiagCtrl's settings as a file, to set up a second phone the same way: the business name, technician and contact
 * line of the report, and the privacy switches. Never the app lock or its PIN, and never a report.
 */
@Serializable
data class SettingsBackup(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val appVersion: String? = null,
    val createdAt: String? = null,
    val business: String? = null,
    val technician: String? = null,
    val contact: String? = null,
    /** Restoring can only turn these on, never off. */
    val hideScreenshots: Boolean? = null,
    val hideRecents: Boolean? = null,
) {
    companion object {
        const val FORMAT = "diagctrl-settings"
        const val VERSION = 1
    }
}

/** Thrown for a file that isn't a DiagCtrl settings file, or one from a newer, incompatible version. */
class BackupFormatException(val newer: Boolean) : Exception()

object SettingsBackups {
    /** A settings file is well under a kilobyte; anything far bigger isn't one. */
    const val MAX_BYTES = 64 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun export(s: AppSettings, appVersion: String, now: String): String = json.encodeToString(
        SettingsBackup.serializer(),
        SettingsBackup(
            appVersion = appVersion,
            createdAt = now,
            business = s.business,
            technician = s.technician,
            contact = s.contact,
            hideScreenshots = s.hideScreenshots,
            hideRecents = s.hideRecents,
        ),
    )

    fun parse(text: String): SettingsBackup {
        val b = runCatching { json.decodeFromString(SettingsBackup.serializer(), text) }.getOrNull()
            ?: throw BackupFormatException(newer = false)
        if (b.format != SettingsBackup.FORMAT) throw BackupFormatException(newer = false)
        if (b.version > SettingsBackup.VERSION) throw BackupFormatException(newer = true)
        return b
    }

    /**
     * The settings of [b] applied to [cur]. What the file doesn't hold stays; texts are cut to one line of
     * [TEXT_MAX] characters; a file can turn "Hide in screenshots" and "Hide in recent apps" on but never off. The app
     * lock (and how soon it asks again) is not in the file and is never changed.
     */
    fun apply(b: SettingsBackup, cur: AppSettings): AppSettings {
        fun line(v: String?, old: String) = v?.replace(Regex("[\\r\\n\\t]+"), " ")?.trim()?.take(TEXT_MAX) ?: old
        return cur.copy(
            business = line(b.business, cur.business),
            technician = line(b.technician, cur.technician),
            contact = line(b.contact, cur.contact),
            hideScreenshots = cur.hideScreenshots || b.hideScreenshots == true,
            hideRecents = cur.hideRecents || b.hideRecents == true,
        )
    }
}
