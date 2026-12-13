package com.vknxworks.diagctrl.data.diag

import kotlinx.serialization.Serializable

/** How a test ended. */
@Serializable
enum class Outcome {
    /** The part works. */
    PASS,

    /** The part doesn't work, or works badly. */
    FAIL,

    /** Not tested this time (skipped, or a permission or setting was missing). */
    SKIPPED,

    /** This phone doesn't have the part. */
    NOT_PRESENT,
}

/**
 * One measured or observed value, already written in the phone's language when the test ran, so a saved
 * report reads the same later whatever changes in the app.
 */
@Serializable
data class Detail(val label: String, val value: String)

/** The result of one test. */
@Serializable
data class TestResult(
    val id: TestId,
    val outcome: Outcome,
    val details: List<Detail> = emptyList(),
    /** When it finished (epoch millis). */
    val at: Long = System.currentTimeMillis(),
    /** The outcome was chosen by the person running the test, not measured by the app. */
    val manual: Boolean = false,
) {
    /**
     * One line for a list: for a test that didn't pass, its note (what to do) if it has one, since that's
     * what matters there; otherwise the first measured value.
     */
    fun headline(noteLabel: String): String? {
        val note = details.lastOrNull { it.label == noteLabel }
        val d = if (outcome != Outcome.PASS && note != null) note else details.firstOrNull()
        return d?.let { if (it.label == noteLabel) it.value else "${it.label}: ${it.value}" }
    }
}

/** A saved test report. */
@Serializable
data class Report(
    val id: Long,
    val createdAt: Long,
    /** What it's for: a customer name, a job number, or the phone's name. */
    val title: String,
    val note: String? = null,
    /** The phone that was tested: model, Android version, memory, and so on. */
    val device: List<Detail> = emptyList(),
    val results: List<TestResult> = emptyList(),
    val appVersion: String = "",
    /** From Settings when the report was saved: whose report it is. */
    val business: String? = null,
    val technician: String? = null,
    val contact: String? = null,
) {
    val passed: Int get() = results.count { it.outcome == Outcome.PASS }
    val failed: Int get() = results.count { it.outcome == Outcome.FAIL }
}
