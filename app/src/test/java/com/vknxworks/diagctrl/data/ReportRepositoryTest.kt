package com.vknxworks.diagctrl.data

import com.vknxworks.diagctrl.data.crypto.DataKeyStore
import com.vknxworks.diagctrl.data.crypto.KeyWrapper
import com.vknxworks.diagctrl.data.diag.Report
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** The saved reports while the key works, is busy, is lost and comes back. */
class ReportRepositoryTest {
    private lateinit var dir: File
    private val file get() = File(dir, "reports.json")
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class Phone : KeyWrapper {
        var now = 0
        val dead = mutableSetOf<Int>()
        @Volatile var busy = false
        override fun wrap(plain: ByteArray) = if (busy) throw IOException("busy") else plain.reversedArray() + (++now).toByte()
        override fun unwrap(wrapped: ByteArray): ByteArray = when {
            busy -> throw IOException("busy")
            wrapped.last().toInt() in dead -> error("dead")
            else -> wrapped.dropLast(1).reversed().toByteArray()
        }
        override fun isBusy(error: Throwable) = error is IOException

        /** Opens what this phone's keys open, and uses none of its numbers. */
        fun reader(): KeyWrapper = object : KeyWrapper by this {
            override fun wrap(plain: ByteArray) = throw IOException("only reads")
        }
    }

    private val phone = Phone()

    @Before fun setUp() { dir = Files.createTempDirectory("reports").toFile() }
    @After fun tearDown() { scope.cancel(); dir.deleteRecursively() }

    /** The app starts (again). The one before is really gone: an ended app writes nothing any more. */
    private fun start(): ReportRepository {
        runBlocking { scope.coroutineContext[Job]!!.cancelAndJoin() }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        return ReportRepository(dir, scope, DataKeyStore(dir, phone))
    }

    private fun report(n: Long) = Report(id = n, createdAt = n, title = "Phone $n")
    private fun ReportRepository.shows(vararg ids: Long) = runBlocking { withTimeout(5_000) { reports.first { l -> l.map { it.id } == ids.toList() } } }
    private fun until(what: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (!what()) {
            if (System.nanoTime() > end) throw AssertionError("waited too long; the folder has ${dir.list()!!.sorted()}")
            Thread.sleep(5)
        }
    }
    /** Read from a copy of the folder: opening a file can also write it, and in the app only one store ever does. Without what is still being written.
     * To see whether a test lets two stores write at once: a Thread.sleep(20) before the rename in SealedFile.writeAtomic. */
    private fun saved(vararg ids: Long) = until {
        val copy = Files.createTempDirectory("copy").toFile()
        try {
            dir.listFiles()!!.filter { !it.name.endsWith(".tmp") }.forEach { f -> runCatching { f.copyTo(File(copy, f.name)) } }
            ReportRepository.file(copy, DataKeyStore(copy, phone.reader())).load()?.map { it.id } == ids.toList()
        } finally {
            copy.deleteRecursively()
        }
    }
    private fun asides() = dir.list()!!.filter { it.startsWith("reports.json.unreadable") }

    @Test fun reportsAreSealedAndComeBack() {
        val r = start()
        r.add(report(1)); r.shows(1); r.add(report(2))
        saved(2, 1)
        assertFalse(file.readText(Charsets.ISO_8859_1).contains("Phone"))
        start().shows(2, 1)
    }

    @Test fun whileTheStorageIsBusyNothingIsPutAside() {
        start().add(report(1)); saved(1)
        phone.busy = true
        val r = start()
        until { r.setAside.value }
        r.add(report(2)); r.shows(2)
        assertEquals(emptyList<String>(), asides())
        phone.busy = false
        r.shows(2, 1); saved(2, 1)
        until { !r.setAside.value }
    }

    @Test fun aLostKeyKeepsTheOldReportsAndTheyJoinWhenItWorksAgain() {
        start().add(report(1)); saved(1)
        phone.dead += 1..phone.now
        val lost = phone.dead.toSet()
        val r = start()
        until { r.setAside.value }
        assertTrue("nothing happens before something is saved", asides().isEmpty())
        r.add(report(2))
        until { asides().size == 1 }; saved(2)
        phone.dead -= lost
        val again = start()
        again.shows(2, 1); saved(2, 1)
        until { asides().isEmpty() && !again.setAside.value }
    }

    @Test fun whatAnEarlierVersionPutAsideJoins() {
        start().add(report(1)); saved(1)
        assertTrue(file.renameTo(File(dir, "reports.json.unreadable")))
        start().shows(1); saved(1)
        until { asides().isEmpty() }
    }

    @Test fun deleteAllAlsoDeletesWhatWasKeptAside() {
        start().add(report(1)); saved(1)
        phone.dead += 1..phone.now
        val r = start()
        r.add(report(2)); until { asides().size == 1 }; saved(2)
        r.clear()
        until { dir.list()!!.none { it.startsWith("reports.json") } }
        r.shows()
        until { !r.setAside.value }
    }
}
