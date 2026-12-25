package com.vknxworks.diagctrl.data

import com.vknxworks.diagctrl.data.crypto.DataKeyStore
import com.vknxworks.diagctrl.data.crypto.Kept
import com.vknxworks.diagctrl.data.crypto.KeptFile
import com.vknxworks.diagctrl.data.diag.Report
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** How long a change that can't be saved is tried again: for a day, as long as the app runs. */
internal val KEEP_TRYING: List<Long> = listOf(300L, 1_000L, 4_000L, 15_000L, 60_000L) + List(288) { 300_000L }

/**
 * The saved test reports, in a JSON file in DiagCtrl's private storage. Nothing leaves the phone unless you
 * share a report yourself; Android's backups are switched off for the app.
 *
 * The file is encrypted at rest with the app's data key and never written unencrypted ([KeptFile], [Kept]). Testing goes
 * on while it can't be opened: a new report waits in memory while the phone's secure storage is only busy, and when the
 * key is lost, the old file is kept aside and a new list starts ([setAside] says so). Both join again when the old file
 * opens at a later start. Only "Delete all reports" removes it.
 */
class ReportRepository(dir: File, private val scope: CoroutineScope, keys: DataKeyStore, onNotSaved: () -> Unit = {}) {
    private val _reports = MutableStateFlow<List<Report>>(emptyList())

    /** Newest first. */
    val reports: StateFlow<List<Report>> = _reports.asStateFlow()

    private val kept = Kept(file(dir, keys), emptyList(), keys, scope, onChange = { _reports.value = it }, goOn = true, onNotSaved = onNotSaved, retries = KEEP_TRYING)

    /** Earlier, encrypted reports that can't be opened are there still. */
    val setAside: StateFlow<Boolean> = kept.aside

    init {
        kept.start()
    }

    fun add(report: Report) = kept.post { list -> (listOf(report) + list.filterNot { it.id == report.id }).take(MAX) }

    fun update(report: Report) = kept.post { list -> list.map { if (it.id == report.id) report else it } }

    fun remove(id: Long) = kept.post { list -> list.filterNot { it.id == id } }

    /** Deletes every report, and any reports kept aside because they couldn't be opened. */
    fun clear(onFailed: () -> Unit = {}) {
        scope.launch { try { kept.wipe() } catch (_: java.io.IOException) { onFailed() } }
    }

    companion object {
        const val MAX = 300
        const val TITLE_MAX = 80
        const val NOTE_MAX = 500

        private val json = Json { ignoreUnknownKeys = true }
        private val serializer = ListSerializer(Report.serializer())

        internal fun file(dir: File, keys: DataKeyStore) = KeptFile(
            dir, "reports.json", keys, emptyList(),
            decode = { json.decodeFromString(serializer, it) },
            encode = { json.encodeToString(serializer, it) },
            merge = { now, older -> (now + older.filter { o -> now.none { it.id == o.id } }).sortedByDescending { it.createdAt } },
        )
    }
}
