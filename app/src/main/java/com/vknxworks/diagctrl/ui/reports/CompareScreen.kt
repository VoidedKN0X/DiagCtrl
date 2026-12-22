package com.vknxworks.diagctrl.ui.reports

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.diagctrl.R
import com.vknxworks.diagctrl.container
import com.vknxworks.diagctrl.data.diag.Category
import com.vknxworks.diagctrl.data.diag.Outcome
import com.vknxworks.diagctrl.data.report.Change
import com.vknxworks.diagctrl.data.report.ReportCompare
import com.vknxworks.diagctrl.data.report.ReportExport
import com.vknxworks.diagctrl.ui.components.Group
import com.vknxworks.diagctrl.ui.components.GroupRow
import com.vknxworks.diagctrl.ui.components.ScreenTopBar
import com.vknxworks.diagctrl.ui.diag.Explain
import com.vknxworks.diagctrl.ui.diag.PageColumn
import com.vknxworks.diagctrl.ui.diag.PassColor
import com.vknxworks.diagctrl.ui.diag.icon
import com.vknxworks.diagctrl.ui.diag.outcomeLabel
import com.vknxworks.diagctrl.ui.theme.CtrlColors
import com.vknxworks.diagctrl.ui.theme.CtrlType

/**
 * Two saved reports side by side ("before and after the repair"). Opened from a report: first pick the other
 * report, then every test shows its result in both, with what got fixed and what got worse at the top.
 */
@Composable
fun CompareScreen(id: Long) {
    val context = LocalContext.current
    val reports by context.container.reports.reports.collectAsStateWithLifecycle()
    var otherId by rememberSaveable { mutableLongStateOf(-1L) }
    val mine = reports.firstOrNull { it.id == id }
    val other = reports.firstOrNull { it.id == otherId }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.compare_title))
        if (mine == null) return@Column
        PageColumn {
            if (other == null) {
                Explain(stringResource(R.string.compare_pick, mine.title))
                Group {
                    reports.filter { it.id != id }.forEach { r ->
                        GroupRow(
                            r.title,
                            ReportExport.date(r.createdAt) + " · " + ReportExport.counts(context, r),
                            icon = Icons.Outlined.Description,
                            showChevron = true,
                            onClick = { otherId = r.id },
                        )
                    }
                }
                return@PageColumn
            }
            val (before, after) = ReportCompare.inOrder(mine, other)
            val rows = ReportCompare.rows(before, after)
            Explain(
                stringResource(R.string.compare_before, before.title, ReportExport.date(before.createdAt)) + "\n" +
                    stringResource(R.string.compare_after, after.title, ReportExport.date(after.createdAt)),
            )
            if (!ReportCompare.samePhone(before, after)) Explain(stringResource(R.string.compare_other_phone))
            Explain(
                stringResource(
                    R.string.compare_counts,
                    rows.count { it.change == Change.FIXED }, rows.count { it.change == Change.WORSE }, rows.count { it.change == Change.SAME },
                ),
            )
            @Composable
            fun name(o: Outcome?) = stringResource(o?.let { outcomeLabel(it) } ?: R.string.compare_not_tested)
            Category.entries.forEach { cat ->
                val list = rows.filter { it.id.category == cat }
                if (list.isEmpty()) return@forEach
                Group(stringResource(cat.title)) {
                    list.forEach { row ->
                        val color = when (row.change) {
                            Change.FIXED -> PassColor
                            Change.WORSE -> CtrlColors.Error
                            Change.DIFFERENT -> CtrlColors.Text
                            Change.SAME -> CtrlColors.Muted
                        }
                        GroupRow(
                            stringResource(row.id.title),
                            if (row.change == Change.SAME) name(row.after) else stringResource(R.string.compare_from_to, name(row.before), name(row.after)),
                            icon = row.id.icon(),
                            trailing = {
                                val tag = when (row.change) {
                                    Change.FIXED -> R.string.compare_fixed
                                    Change.WORSE -> R.string.compare_worse
                                    Change.DIFFERENT -> R.string.compare_different
                                    Change.SAME -> R.string.compare_same
                                }
                                Text(stringResource(tag).uppercase(), style = CtrlType.Status, color = color, maxLines = 1)
                            },
                        )
                    }
                }
            }
        }
    }
}
