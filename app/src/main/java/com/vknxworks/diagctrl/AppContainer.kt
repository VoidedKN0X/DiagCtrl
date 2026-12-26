package com.vknxworks.diagctrl

import android.content.Context
import com.vknxworks.diagctrl.data.ReportRepository
import com.vknxworks.diagctrl.data.crypto.DataKeyStore
import com.vknxworks.diagctrl.data.crypto.KeystoreWrapper
import com.vknxworks.diagctrl.data.diag.DiagSession
import com.vknxworks.diagctrl.data.lock.LockReset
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
import kotlinx.coroutines.flow.MutableStateFlow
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

    /** Reports can't be saved for now: the phone's secure storage gives no key. */
    val notSaved = MutableStateFlow(false)
    val reports = ReportRepository(context.filesDir, appScope, dataKeys) { notSaved.value = true }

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

    /** After the PIN was confirmed. Nothing is sealed with the lock here. Throws, still on, when it can't or the app locked. */
    fun disableLock() = vault.turnOff()

    /**
     * The key behind the PIN can't be used any more and the fingerprint doesn't open the lock either. Unlike "Forgot
     * PIN?" everything stays: nothing is encrypted with that key. The old lock stays until [pin] is saved, so cut off
     * before that, this can be done again.
     */
    suspend fun replaceLostLock(pin: String): Unit = withContext(Dispatchers.Default) { vault.setUp(pin) }

    /**
     * "Forgot PIN?": the PIN can't be recovered, and skipping it would make the lock pointless, so everything the app
     * keeps in its own storage is erased with it (Android does that in one go and closes the app). Nothing outside
     * that storage is touched.
     * It is written down before anything goes and finished at the next start when it is cut off ([LockReset]).
     */
    fun resetLock() {
        appScope.launch { runReset() }
    }

    /** At the start, before anything is shown: finishes a reset that was cut off. */
    fun finishReset() {
        if (vault.unfinishedReset != null) appScope.launch { runReset() }
    }

    private suspend fun runReset() {
        val ok = LockReset.run(vault, LockReset.ERASE, eraseAll = { LockReset.eraseApp(context) }) { error("DiagCtrl erases everything") }
        if (!ok) LockReset.tellFailed(context)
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
