package com.vknxworks.diagctrl.data.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vknxworks.diagctrl.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "diagctrl")

/** How long DiagCtrl can be in the background before the app lock asks again (-1: only after a restart). */
enum class LockTimeout(@StringRes val label: Int, val millis: Long) {
    IMMEDIATELY(R.string.lock_again_immediately, 0L),
    MINUTE_1(R.string.lock_again_1m, 60_000L),
    MINUTES_5(R.string.lock_again_5m, 5 * 60_000L),
    MINUTES_15(R.string.lock_again_15m, 15 * 60_000L),
    HOUR_1(R.string.lock_again_1h, 60 * 60_000L),
    RESTART(R.string.lock_again_restart, -1L),
}

data class AppSettings(
    /** Shown at the top of every report: the shop or business the report comes from. Blank for none. */
    val business: String = "",
    /** Who ran the tests, on the report. Blank for none. */
    val technician: String = "",
    /** A phone number, e-mail or website at the bottom of the report. Blank for none. */
    val contact: String = "",
    /** App lock: when it asks again after DiagCtrl was in the background. */
    val lockTimeout: LockTimeout = LockTimeout.IMMEDIATELY,
    /** "Hide in screenshots": FLAG_SECURE on the app's windows (screenshots, recordings and the Recents preview). */
    val hideScreenshots: Boolean = false,
    /** "Hide in recent apps": the Recents view shows a blank card. Screenshots still work. */
    val hideRecents: Boolean = false,
)

class SettingsRepository(private val context: Context, scope: CoroutineScope) {
    private object K {
        val business = stringPreferencesKey("business")
        val technician = stringPreferencesKey("technician")
        val contact = stringPreferencesKey("contact")
        val lockTimeout = stringPreferencesKey("lock_timeout")
        val hideScreenshots = booleanPreferencesKey("hide_screenshots")
        val hideRecents = booleanPreferencesKey("hide_recents")
    }

    /** The settings file. While it can't be read, the standard settings count, with what hides something on. */
    val safe = SafePrefs(context.appDataStore, File(context.filesDir, "datastore/diagctrl.preferences_pb")) {
        it[K.lockTimeout] = LockTimeout.IMMEDIATELY.name
        it[K.hideScreenshots] = true
        it[K.hideRecents] = true
    }

    private val prefs: Flow<Preferences> = safe.dataOrCautious

    private val current = MutableStateFlow(safe.cautious.toSettings())
    private val read = MutableStateFlow(false)

    /** The settings; the cautious ones until the saved ones have been read (see [loaded]), or while they can't be. */
    val settings: StateFlow<AppSettings> = current

    /**
     * True once the saved settings have been read from storage. Always set after [settings] got its first
     * saved value, so whoever sees `true` here also sees the saved settings.
     */
    val loaded: StateFlow<Boolean> = read

    init {
        scope.launch {
            prefs.map { it.toSettings() }.collect { s ->
                current.value = s
                read.value = true
            }
        }
    }

    /** The user's own settings, or null while they can't be read. */
    suspend fun known(): AppSettings? = prefs.first().takeIf { it !== safe.cautious }?.toSettings()

    private fun Preferences.toSettings() = AppSettings(
        business = this[K.business] ?: "",
        technician = this[K.technician] ?: "",
        contact = this[K.contact] ?: "",
        lockTimeout = enumOr(this[K.lockTimeout], LockTimeout.IMMEDIATELY),
        hideScreenshots = this[K.hideScreenshots] ?: false,
        hideRecents = this[K.hideRecents] ?: false,
    )

    private val _notSaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** A change that couldn't be saved although the settings can be read: the app says so ([com.vknxworks.diagctrl.ui.components.NotSavedNotice]). */
    val notSaved: SharedFlow<Unit> = _notSaved

    /** Saves a change. False, with nothing changed, when that isn't possible (settings that can't be read, a full storage). */
    suspend fun update(transform: (AppSettings) -> AppSettings): Boolean {
        return try {
            safe.edit { p ->
                val s = transform(p.toSettings())
                p[K.business] = s.business.take(TEXT_MAX)
                p[K.technician] = s.technician.take(TEXT_MAX)
                p[K.contact] = s.contact.take(TEXT_MAX)
                p[K.lockTimeout] = s.lockTimeout.name
                p[K.hideScreenshots] = s.hideScreenshots
                p[K.hideRecents] = s.hideRecents
            }
            true
        } catch (e: IOException) {
            if (!safe.unreadable.value) _notSaved.tryEmit(Unit)
            false
        }
    }
}

/** Longest business name, technician or contact line kept. */
const val TEXT_MAX = 80

private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
    name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
