package com.vknxworks.diagctrl.data.diag

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import com.vknxworks.diagctrl.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.random.Random

object StorageProbe {
    /**
     * Writes a test file of random data to the phone's storage (synced to the chip, so it's timed
     * honestly), reads it back and compares every byte, then deletes it. Reports the write speed and
     * whether the data came back intact. Read speed isn't shown: Android keeps a file this size in memory
     * right after writing it, so the figure would mean nothing.
     */
    suspend fun run(context: Context, onProgress: (Float) -> Unit = {}): TestResult = withContext(Dispatchers.IO) {
        val s = { id: Int -> context.getString(id) }
        val stat = StatFs(Environment.getDataDirectory().path)
        val free = stat.availableBytes
        val mb = when {
            free > 2_000_000_000L -> 256
            free > 600_000_000L -> 64
            free > 150_000_000L -> 16
            else -> 0
        }
        val d = mutableListOf<Detail>()
        DeviceInfo.storage(context)?.let { d += Detail(s(R.string.d_storage), it) }
        if (mb == 0) {
            d += Detail(s(R.string.v_note), s(R.string.v_storage_full))
            return@withContext TestResult(TestId.STORAGE, Outcome.SKIPPED, d)
        }
        val file = File(context.cacheDir, "diagctrl-storage-test.bin")
        val chunk = ByteArray(1 shl 20)
        val seed = SystemClock.elapsedRealtimeNanos()
        try {
            var rnd = Random(seed)
            val t0 = SystemClock.elapsedRealtimeNanos()
            FileOutputStream(file).use { out ->
                for (i in 0 until mb) {
                    ensureActive()
                    rnd.nextBytes(chunk)
                    out.write(chunk)
                    onProgress(0.7f * (i + 1) / mb)
                }
                out.fd.sync()
            }
            val writeSec = (SystemClock.elapsedRealtimeNanos() - t0) / 1e9
            rnd = Random(seed)
            val expect = ByteArray(chunk.size)
            var intact = true
            FileInputStream(file).use { input ->
                for (i in 0 until mb) {
                    ensureActive()
                    rnd.nextBytes(expect)
                    var read = 0
                    while (read < chunk.size) {
                        val n = input.read(chunk, read, chunk.size - read)
                        if (n < 0) break
                        read += n
                    }
                    if (read != chunk.size || !chunk.contentEquals(expect)) {
                        intact = false
                        break
                    }
                    onProgress(0.7f + 0.3f * (i + 1) / mb)
                }
            }
            d += Detail(s(R.string.v_write_speed), Fmt.mbps(mb / writeSec))
            d += Detail(s(R.string.v_test_size), "$mb MB")
            d += Detail(s(R.string.v_integrity), s(if (intact) R.string.v_intact else R.string.v_corrupt))
            TestResult(TestId.STORAGE, if (intact) Outcome.PASS else Outcome.FAIL, d)
        } catch (e: java.io.IOException) {
            d += Detail(s(R.string.v_note), s(R.string.v_storage_error))
            TestResult(TestId.STORAGE, Outcome.FAIL, d)
        } finally {
            file.delete()
        }
    }
}

object MemoryProbe {
    /**
     * The memory figures Android gives apps, plus a quick check: fills a block of memory with a pattern and
     * reads it back. An app can't test all of the phone's memory, so this only catches gross faults.
     */
    suspend fun run(context: Context): TestResult = withContext(Dispatchers.Default) {
        val s = { id: Int -> context.getString(id) }
        val d = mutableListOf<Detail>()
        val am = context.getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        DeviceInfo.ram(context)?.let { d += Detail(s(R.string.d_ram), it) }
        if (info.totalMem > 0) d += Detail(s(R.string.v_ram_free), Fmt.bytes(info.availMem))
        // A quarter of what the app may use, at most 96 MB, in 4 MB blocks.
        val budget = minOf(Runtime.getRuntime().maxMemory() / 4, 96L shl 20)
        val blocks = (budget / (4L shl 20)).toInt().coerceAtLeast(1)
        var ok = true
        try {
            val mem = Array(blocks) { LongArray(1 shl 19) }
            for ((b, block) in mem.withIndex()) {
                ensureActive()
                for (i in block.indices) block[i] = (b.toLong() shl 32) xor (i.toLong() * -7046029254386353131L)
            }
            for ((b, block) in mem.withIndex()) {
                ensureActive()
                for (i in block.indices) if (block[i] != (b.toLong() shl 32) xor (i.toLong() * -7046029254386353131L)) {
                    ok = false
                    break
                }
            }
            d += Detail(s(R.string.v_ram_checked), "${blocks * 4} MB")
        } catch (e: OutOfMemoryError) {
            d += Detail(s(R.string.v_note), s(R.string.v_ram_busy))
            return@withContext TestResult(TestId.MEMORY, Outcome.SKIPPED, d)
        }
        d += Detail(s(R.string.v_integrity), s(if (ok) R.string.v_intact else R.string.v_corrupt))
        TestResult(TestId.MEMORY, if (ok) Outcome.PASS else Outcome.FAIL, d)
    }
}
