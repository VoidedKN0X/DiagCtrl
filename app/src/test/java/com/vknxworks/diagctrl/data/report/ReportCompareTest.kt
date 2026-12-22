package com.vknxworks.diagctrl.data.report

import com.vknxworks.diagctrl.data.diag.Detail
import com.vknxworks.diagctrl.data.diag.Outcome
import com.vknxworks.diagctrl.data.diag.Report
import com.vknxworks.diagctrl.data.diag.TestId
import com.vknxworks.diagctrl.data.diag.TestResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportCompareTest {
    private fun report(id: Long, at: Long, vararg r: Pair<TestId, Outcome>, model: String = "Example Phone") =
        Report(id, at, "R$id", device = listOf(Detail("Model", model), Detail("Code name", "ex"), Detail("Storage free", "$id GB")), results = r.map { TestResult(it.first, it.second, at = at) })

    @Test fun `the earlier report is before whichever way they are picked`() {
        val old = report(1, 100); val new = report(2, 200)
        assertEquals(old to new, ReportCompare.inOrder(new, old))
        assertEquals(old to new, ReportCompare.inOrder(old, new))
    }

    @Test fun `fixed worse same and different`() {
        val before = report(1, 100, TestId.SPEAKER to Outcome.FAIL, TestId.TOUCH to Outcome.PASS, TestId.WIFI to Outcome.PASS, TestId.NFC to Outcome.SKIPPED)
        val after = report(2, 200, TestId.SPEAKER to Outcome.PASS, TestId.TOUCH to Outcome.FAIL, TestId.WIFI to Outcome.PASS, TestId.NFC to Outcome.PASS, TestId.GPS to Outcome.PASS)
        val rows = ReportCompare.rows(before, after).associate { it.id to it.change }
        assertEquals(Change.FIXED, rows[TestId.SPEAKER])
        assertEquals(Change.WORSE, rows[TestId.TOUCH])
        assertEquals(Change.SAME, rows[TestId.WIFI])
        assertEquals(Change.DIFFERENT, rows[TestId.NFC])
        // Tested only afterwards.
        assertEquals(Change.DIFFERENT, rows[TestId.GPS])
        // In neither report: not listed.
        assertFalse(TestId.DISPLAY in rows)
        assertEquals(5, rows.size)
    }

    @Test fun `rows keep the usual order of the tests`() {
        val a = report(1, 100, TestId.MEMORY to Outcome.PASS, TestId.DISPLAY to Outcome.PASS)
        assertEquals(listOf(TestId.DISPLAY, TestId.MEMORY), ReportCompare.rows(a, a).map { it.id })
    }

    @Test fun `another model is another phone but less free storage is not`() {
        assertTrue(ReportCompare.samePhone(report(1, 100), report(2, 200)))
        assertFalse(ReportCompare.samePhone(report(1, 100), report(2, 200, model = "Other Phone")))
    }
}
