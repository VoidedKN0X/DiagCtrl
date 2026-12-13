package com.vknxworks.diagctrl

import android.content.Context
import com.vknxworks.diagctrl.data.ReportRepository
import com.vknxworks.diagctrl.data.crypto.DataKeyStore
import com.vknxworks.diagctrl.data.crypto.KeystoreWrapper
import com.vknxworks.diagctrl.data.diag.DiagSession
import com.vknxworks.diagctrl.data.lock.LockVault
import com.vknxworks.diagctrl.data.report.SharedPdfCache
import com.vknxworks.diagctrl.data.settings.AppSettings
import com.vknxworks.diagctrl.data.settings.SettingsRepository
import com.vknxworks.diagctrl.ui.lock.AppLock
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Manual dependency container; one per process. */
class AppContainer(val context: Context) {
    /**
     * Background work that outlives a screen (saving reports and settings). A failure there (for example a
     * full disk) must never close the app, so it's dropped here instead of crashing.
     */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, _ -> })

    val settings = SettingsRepository(context, appScope)

    /**
     * The key the reports are encrypted with at rest. Nothing is asked of the phone's secure hardware here:
     * that happens on a background thread, the first time the reports are read or saved.
     */
    private val dataKeys = DataKeyStore(context.filesDir, KeystoreWrapper("diagctrl_data_at_rest"))
    val reports = ReportRepository(context, appScope, dataKeys)

    /** The plaintext copy of a shared PDF; deleted as soon as it isn't needed (see [SharedPdfCache]). */
    val sharedPdfs = SharedPdfCache(SharedPdfCache.dirIn(context.cacheDir))

    /** Deletes a shared PDF copy left from an earlier run (the app was closed before its timed cleanup). */
    fun clearSharedPdfs() {
        appScope.launch(Dispatchers.IO) { runCatching { sharedPdfs.clear() } }
    }

    /** After a share starts: the copy goes [SharedPdfCache.AFTER_SHARE_MS] later, unless a newer share replaced it. */
    fun scheduleSharedPdfCleanup() {
        val share = sharedPdfs.current
        appScope.launch(Dispatchers.IO) {
            delay(SharedPdfCache.AFTER_SHARE_MS)
            runCatching { sharedPdfs.clearIfStill(share) }
        }
    }

    /** The tests run in this session. Kept here so they survive switching tabs and rotating the phone. */
    val session = DiagSession()

    /** The app lock's PIN and fingerprint key (the shared Ctrl series lock). */
    val vault = LockVault(context, "diagctrl")

    /** Turns the app lock on with [pin]. */
    suspend fun enableLock(pin: String) {
        AppLock.markUnlocked()
        withContext(Dispatchers.Default) { vault.setUp(pin) }
    }

    /** Turns the app lock off (after the PIN was confirmed). */
    fun disableLock() {
        vault.disable()
    }

    /**
     * "Forgot PIN?": the PIN can't be recovered, and skipping it would make the lock pointless, so the saved
     * reports, this session's results and every setting are deleted and the lock turned off.
     */
    suspend fun forgetEverything() {
        reports.clear()
        withContext(Dispatchers.IO) { runCatching { sharedPdfs.clear() } }
        session.clear()
        settings.update { AppSettings() }
        vault.disable()
        AppLock.markUnlocked()
    }

    fun onLocked() {
        vault.close()
    }

    fun onUnlocked() {
        AppLock.markUnlocked()
    }

    init {
        AppLock.onLocked = { onLocked() }
    }
}

val Context.container: AppContainer
    get() = (applicationContext as DiagCtrlApp).container
