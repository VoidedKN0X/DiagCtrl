package com.vknxworks.diagctrl.ui.nav

import kotlinx.serialization.Serializable

// Tabs
@Serializable data object TestsRoute
@Serializable data object ReportsRoute
@Serializable data object DeviceRoute

// Opened from the profile picture: the You page, and Settings from there
@Serializable data object YouRoute
@Serializable data object SettingsRoute

// One test. [guided]: part of the full test, which moves on to the next test after this one.
@Serializable data class TestRoute(val test: String, val guided: Boolean = false)

// The quick check: every automatic test in a row.
@Serializable data object QuickCheckRoute

// Saving this session as a report, and one saved report.
@Serializable data object SaveReportRoute
@Serializable data class ReportRoute(val id: Long)
// A report next to another one (picked on that page).
@Serializable data class CompareRoute(val id: Long)
