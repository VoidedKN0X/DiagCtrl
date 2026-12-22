package com.vknxworks.diagctrl.data.report

import com.vknxworks.diagctrl.data.diag.Outcome
import com.vknxworks.diagctrl.data.diag.Report
import com.vknxworks.diagctrl.data.diag.TestId

/** How one test's result differs between two reports. */
enum class Change {
    /** Failed before, passes now. */
    FIXED,

    /** Passed before, fails now. */
    WORSE,

    /** Another difference: tested in only one of the two, or skipped in one. */
    DIFFERENT,
    SAME,
}

data class CompareRow(val id: TestId, val before: Outcome?, val after: Outcome?, val change: Change)

/** Two saved reports side by side, for "before and after the repair". */
object ReportCompare {
    /** The two reports in the order they were made: the earlier one is "before". */
    fun inOrder(a: Report, b: Report): Pair<Report, Report> = if (a.createdAt <= b.createdAt) a to b else b to a

    fun change(before: Outcome?, after: Outcome?): Change = when {
        before == after -> Change.SAME
        before == Outcome.FAIL && after == Outcome.PASS -> Change.FIXED
        before == Outcome.PASS && after == Outcome.FAIL -> Change.WORSE
        else -> Change.DIFFERENT
    }

    /** Every test that is in at least one of the two reports, in the tests' usual order. */
    fun rows(before: Report, after: Report): List<CompareRow> = TestId.entries.mapNotNull { id ->
        val b = before.results.lastOrNull { it.id == id }?.outcome
        val a = after.results.lastOrNull { it.id == id }?.outcome
        if (b == null && a == null) null else CompareRow(id, b, a, change(b, a))
    }

    /**
     * Whether both reports are of the same phone, as far as the reports can tell: every device line that both have
     * under the same name says the same in the first [lines] lines (brand, model and the like come first; storage
     * left and Android version further down may differ on the same phone).
     */
    fun samePhone(a: Report, b: Report, lines: Int = 2): Boolean {
        val other = b.device.take(lines).associate { it.label to it.value }
        return a.device.take(lines).all { d -> other[d.label]?.let { it == d.value } ?: true }
    }
}
