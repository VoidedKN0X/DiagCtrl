package com.vknxworks.diagctrl.data

import android.content.Context
import com.vknxworks.diagctrl.data.crypto.DataKeyStore
import com.vknxworks.diagctrl.data.crypto.SealedFile
import com.vknxworks.diagctrl.data.diag.Report
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * The saved test reports, in a JSON file in DiagCtrl's private storage. Nothing leaves the phone unless you
 * share a report yourself; Android's backups are switched off for the app.
 *
 * The file is encrypted at rest with the app's data key ([DataKeyStore], [SealedFile]), exactly like the
 * history in the other Ctrl apps: an ordinary file is read and replaced by its encrypted copy, and without a
 * data key the ordinary file is used. An encrypted file that can't be opened is never overwritten or deleted
 * by a save: it is moved aside as `reports.json.unreadable`, a new list starts ([setAside] says so), and its
 * reports are put back if it opens at a later start. Only "Delete all reports" removes it.
 */
class ReportRepository(context: Context, private val scope: CoroutineScope, private val keys: DataKeyStore) {
    private val dir: File = context.filesDir
    private val file = File(dir, FILE)
    private val tmp = File(dir, TMP)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Report.serializer())
    private val lock = Mutex()

    /** Only touched with [lock] held. */
    private var loaded = false

    /** An unreadable file couldn't be moved aside: nothing is saved over it. Only touched with [lock] held. */
    private var blocked = false

    private val _reports = MutableStateFlow<List<Report>>(emptyList())

    /** Newest first. */
    val reports: StateFlow<List<Report>> = _reports.asStateFlow()

    private val _setAside = MutableStateFlow(false)

    /** Earlier, encrypted reports that can't be opened are being kept aside. */
    val setAside: StateFlow<Boolean> = _setAside.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) { lock.withLock { loadLocked() } }
    }

    fun add(report: Report) = save((listOf(report) + _reports.value.filterNot { it.id == report.id }).take(MAX))

    fun update(report: Report) = save(_reports.value.map { if (it.id == report.id) report else it })

    fun remove(id: Long) = save(_reports.value.filterNot { it.id == id })

    /** Deletes every report, and any reports kept aside because they couldn't be opened. */
    fun clear() = save(emptyList(), dropAside = true)

    private fun save(list: List<Report>, dropAside: Boolean = false) {
        _reports.value = list
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                if (dropAside) {
                    runCatching { asideFiles().forEach { it.delete() } }
                    _setAside.value = runCatching { asideFiles().isNotEmpty() }.getOrDefault(false)
                    blocked = false
                }
                // Always read before the first write, so a save can't replace reports not loaded yet.
                loadLocked()
                if (blocked) return@withLock
                write(_reports.value)
            }
        }
    }

    private fun loadLocked() {
        if (loaded) return
        loaded = true
        val recovered = runCatching { recoverAside() }.getOrDefault(emptyList())
        val fromFile = runCatching { readFile() }.getOrNull().orEmpty()
        val old = fromFile + recovered.flatMap { it.second }
        if (old.isNotEmpty()) {
            var merged = (_reports.value + old).distinctBy { it.id }
            if (recovered.isNotEmpty()) merged = merged.sortedByDescending { it.createdAt }
            _reports.value = merged.take(MAX)
        }
        if (recovered.isNotEmpty() && !blocked && write(_reports.value)) {
            recovered.forEach { runCatching { it.first.delete() } }
        }
        _setAside.value = runCatching { asideFiles().isNotEmpty() }.getOrDefault(false)
    }

    private fun readFile(): List<Report>? {
        if (!file.exists()) return null
        val bytes = file.readBytes()
        if (SealedFile.isSealed(bytes)) {
            val plain = open(bytes)
            if (plain == null) {
                if (!moveAside()) blocked = true
                return null
            }
            return decode(plain)
        }
        val list = decode(bytes) ?: return null
        try {
            val key = keys.get(create = true)
            if (key != null) SealedFile.sealInPlace(key, file, tmp)
        } catch (e: Throwable) {
            // The ordinary file stays in use.
        }
        return list
    }

    private fun open(sealed: ByteArray): ByteArray? {
        val key = keys.get(create = false) ?: return null
        return try {
            SealedFile.open(key, sealed)
        } catch (e: Exception) {
            null
        }
    }

    private fun decode(plain: ByteArray): List<Report>? =
        runCatching { json.decodeFromString(serializer, String(plain, Charsets.UTF_8)) }.getOrNull()

    private fun moveAside(): Boolean = try {
        var aside = File(dir, ASIDE)
        if (aside.exists()) aside = File(dir, "$ASIDE.${System.currentTimeMillis()}")
        file.renameTo(aside)
    } catch (e: Exception) {
        false
    }

    private fun asideFiles(): List<File> = dir.listFiles().orEmpty().filter { it.isFile && it.name.startsWith(ASIDE) }

    private fun recoverAside(): List<Pair<File, List<Report>>> = asideFiles().mapNotNull { f ->
        try {
            val bytes = f.readBytes()
            if (!SealedFile.isSealed(bytes)) return@mapNotNull null
            val list = open(bytes)?.let(::decode) ?: return@mapNotNull null
            f to list
        } catch (e: Exception) {
            null
        }
    }

    private fun write(list: List<Report>): Boolean = runCatching {
        if (list.isEmpty()) {
            file.delete()
        } else {
            val plain = json.encodeToString(serializer, list).toByteArray(Charsets.UTF_8)
            val sealed = keys.get(create = true)?.let { SealedFile.sealChecked(it, plain) }
            SealedFile.writeAtomic(file, tmp, sealed ?: plain)
        }
        true
    }.getOrDefault(false)

    companion object {
        const val MAX = 300
        const val TITLE_MAX = 80
        const val NOTE_MAX = 500
        private const val FILE = "reports.json"
        private const val TMP = "reports.json.tmp"
        private const val ASIDE = "reports.json.unreadable"
    }
}
