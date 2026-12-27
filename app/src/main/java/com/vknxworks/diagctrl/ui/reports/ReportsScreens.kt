package com.vknxworks.diagctrl.ui.reports

import androidx.compose.material.icons.outlined.CompareArrows
import com.vknxworks.diagctrl.ui.nav.ScrollToTopOnReselect
import com.vknxworks.diagctrl.ui.nav.ReportsRoute
import android.content.ClipData
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.automirrored.outlined.ShortText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.diagctrl.BuildConfig
import com.vknxworks.diagctrl.R
import com.vknxworks.diagctrl.container
import com.vknxworks.diagctrl.data.ReportRepository
import com.vknxworks.diagctrl.data.diag.Category
import com.vknxworks.diagctrl.data.diag.DeviceInfo
import com.vknxworks.diagctrl.data.diag.Outcome
import com.vknxworks.diagctrl.data.diag.Report
import com.vknxworks.diagctrl.data.report.ReportExport
import com.vknxworks.diagctrl.ui.components.ConfirmDialog
import com.vknxworks.diagctrl.ui.components.CtrlTextField
import com.vknxworks.diagctrl.ui.components.FieldHeading
import com.vknxworks.diagctrl.ui.components.Group
import com.vknxworks.diagctrl.ui.components.GroupRow
import com.vknxworks.diagctrl.ui.components.MessageView
import com.vknxworks.diagctrl.ui.components.ScreenTopBar
import com.vknxworks.diagctrl.ui.components.TabTitle
import com.vknxworks.diagctrl.ui.components.bottomClearance
import com.vknxworks.diagctrl.ui.diag.DetailGroup
import com.vknxworks.diagctrl.ui.diag.Explain
import com.vknxworks.diagctrl.ui.diag.OutcomeTag
import com.vknxworks.diagctrl.ui.diag.PageColumn
import com.vknxworks.diagctrl.ui.diag.PassColor
import com.vknxworks.diagctrl.ui.diag.WidePrimary
import com.vknxworks.diagctrl.ui.diag.icon
import com.vknxworks.diagctrl.ui.lock.AppLock
import com.vknxworks.diagctrl.ui.nav.LocalNavigator
import com.vknxworks.diagctrl.ui.nav.ReportRoute
import com.vknxworks.diagctrl.ui.nav.TestsRoute
import com.vknxworks.diagctrl.ui.theme.CtrlColors
import com.vknxworks.diagctrl.ui.theme.Gutter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The Reports tab: every saved report, newest first. */
@Composable
fun ReportsScreen() {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val reports by c.reports.reports.collectAsStateWithLifecycle()
    val aside by c.reports.setAside.collectAsStateWithLifecycle()
    val page = rememberScrollState()
    ScrollToTopOnReselect(ReportsRoute, page)
    Column(Modifier.fillMaxSize().verticalScroll(page).statusBarsPadding().bottomClearance()) {
        TabTitle(stringResource(R.string.tab_reports))
        if (aside) Explain(stringResource(R.string.reports_aside))
        if (reports.isEmpty()) {
            MessageView(
                Icons.Outlined.Description,
                stringResource(R.string.reports_empty),
                stringResource(R.string.reports_empty_body),
                modifier = Modifier.padding(top = 40.dp),
                actionLabel = stringResource(R.string.reports_empty_action),
                onAction = { nav.navigate(TestsRoute) },
            )
        } else {
            Group {
                reports.forEach { r ->
                    GroupRow(
                        r.title,
                        reportLine(r) + " · " + stringResource(R.string.report_short_counts, r.passed, r.failed),
                        icon = Icons.Outlined.Description,
                        iconTint = if (r.failed > 0) CtrlColors.Error else PassColor,
                        showChevron = true,
                        onClick = { nav.navigate(ReportRoute(r.id)) },
                    )
                }
            }
        }
    }
}

/** What tells two reports of one phone apart: the note's first line ("Before the repair"), if there is one, and the date. */
internal fun reportLine(r: Report): String {
    val note = r.note?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() }?.let { if (it.length > 60) it.take(59).trimEnd() + "…" else it }
    return listOfNotNull(note, ReportExport.date(r.createdAt)).joinToString(" · ")
}

/** Saving this session's results as a report: what it's for, and a note. */
@Composable
fun SaveReportScreen() {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val results by c.session.results.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    var title by rememberSaveable { mutableStateOf(DeviceInfo.name()) }
    var note by rememberSaveable { mutableStateOf("") }
    val passed = results.values.count { it.outcome == Outcome.PASS }
    val failed = results.values.count { it.outcome == Outcome.FAIL }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.save_report))
        PageColumn {
            Explain(stringResource(R.string.save_report_explain, results.size, passed, failed))
            Column(Modifier.fillMaxWidth().padding(horizontal = Gutter)) {
                FieldHeading(stringResource(R.string.report_title_field))
                CtrlTextField(
                    value = title,
                    onValueChange = { title = it.take(ReportRepository.TITLE_MAX) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.size(12.dp))
                FieldHeading(stringResource(R.string.report_note_field))
                CtrlTextField(
                    value = note,
                    onValueChange = { note = it.take(ReportRepository.NOTE_MAX) },
                    singleLine = false,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.size(16.dp))
            WidePrimary(stringResource(R.string.save_report), enabled = results.isNotEmpty() && title.isNotBlank(), onClick = {
                val now = System.currentTimeMillis()
                val report = Report(
                    id = now,
                    createdAt = now,
                    title = title.trim(),
                    note = note.trim().ifEmpty { null },
                    device = DeviceInfo.collect(context),
                    results = results.values.sortedBy { it.id.ordinal },
                    appVersion = BuildConfig.VERSION_NAME,
                    business = settings.business.ifBlank { null },
                    technician = settings.technician.ifBlank { null },
                    contact = settings.contact.ifBlank { null },
                )
                c.reports.add(report)
                nav.home()
                nav.navigate(ReportRoute(report.id))
            })
        }
    }
}

/** One saved report, with sharing as a PDF or as text, saving the PDF to a file, and deleting. */
@Composable
fun ReportScreen(id: Long) {
    val context = LocalContext.current
    val texts = LocalResources.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val reports by c.reports.reports.collectAsStateWithLifecycle()
    val report = reports.firstOrNull { it.id == id }
    var confirmDelete by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf(false) }
    if (report == null) {
        // Deleted, or the list is still loading after a restart.
        LaunchedEffect(gone) { if (gone) nav.back() }
        Column(Modifier.fillMaxSize()) { ScreenTopBar(stringResource(R.string.report)) }
        return
    }
    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        c.appScope.launch(Dispatchers.Main) {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    // Made before the chosen file is opened: opening it empties one that was there already.
                    val pdf = java.io.ByteArrayOutputStream().also { ReportExport.pdf(context, report, it) }
                    com.vknxworks.diagctrl.data.ChosenFile.write(context.contentResolver, uri) { pdf.writeTo(it) }
                }.isSuccess
            }
            // Nothing got as far as the file: a new one is still empty then.
            if (!ok) withContext(Dispatchers.IO) { com.vknxworks.diagctrl.data.ChosenFile.deleteIfEmpty(context.contentResolver, uri) }
            Toast.makeText(context, if (ok) R.string.pdf_saved else R.string.pdf_failed, Toast.LENGTH_SHORT).show()
        }
    }

    fun sharePdf() {
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching {
                    val f = c.sharedPdfs.newFile(ReportExport.fileName(report, "pdf"))
                    f.outputStream().use { ReportExport.pdf(context, report, it) }
                    f
                }.getOrNull()
            }
            if (file == null) {
                Toast.makeText(context, R.string.pdf_failed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType("application/pdf")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, report.title)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri(file.name, uri)
            AppLock.expectReturn()
            runCatching { context.startActivity(Intent.createChooser(send, texts.getString(R.string.share_pdf))) }
            // The plaintext copy is only needed while the other app picks it up.
            c.scheduleSharedPdfCleanup()
        }
    }

    fun shareText() {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, report.title)
            .putExtra(Intent.EXTRA_TEXT, ReportExport.text(context, report))
        AppLock.expectReturn()
        runCatching { context.startActivity(Intent.createChooser(send, texts.getString(R.string.share_text))) }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(report.title)
        PageColumn {
            Text(
                ReportExport.verdict(context, report),
                style = MaterialTheme.typography.headlineSmall,
                color = if (report.failed > 0) CtrlColors.Error else PassColor,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp),
            )
            Explain(ReportExport.date(report.createdAt) + "\n" + ReportExport.counts(context, report))
            report.note?.let { Explain(it) }
            Group(stringResource(R.string.report_actions)) {
                GroupRow(stringResource(R.string.share_pdf), stringResource(R.string.share_pdf_sub), icon = Icons.Outlined.Share, onClick = ::sharePdf)
                GroupRow(stringResource(R.string.save_pdf), stringResource(R.string.save_pdf_sub), icon = Icons.Outlined.Download, onClick = {
                    AppLock.expectReturn()
                    savePdf.launch(ReportExport.fileName(report, "pdf"))
                })
                GroupRow(stringResource(R.string.share_text), stringResource(R.string.share_text_sub), icon = Icons.AutoMirrored.Outlined.ShortText, onClick = ::shareText)
                if (reports.size > 1) {
                    GroupRow(stringResource(R.string.compare_row), stringResource(R.string.compare_row_sub), icon = Icons.Outlined.CompareArrows, showChevron = true, onClick = { nav.navigate(com.vknxworks.diagctrl.ui.nav.CompareRoute(report.id)) })
                }
            }
            // After saving the report the job on this phone is usually done: offer to hand the test access back.
            com.vknxworks.diagctrl.ui.tests.GivePermissionsBackGroup()
            DetailGroup(stringResource(R.string.report_device), report.device)
            Category.entries.forEach { cat ->
                val rows = report.results.filter { it.id.category == cat }
                if (rows.isEmpty()) return@forEach
                Group(stringResource(cat.title)) {
                    rows.forEach { r ->
                        GroupRow(
                            stringResource(r.id.title),
                            r.details.joinToString(" · ") { "${it.label}: ${it.value}" }.ifBlank { null },
                            icon = r.id.icon(),
                            trailing = { OutcomeTag(r.outcome) },
                        )
                    }
                }
            }
            Group {
                GroupRow(
                    stringResource(R.string.delete_report),
                    icon = Icons.Outlined.Delete,
                    iconTint = CtrlColors.Error,
                    titleColor = CtrlColors.Error,
                    onClick = { confirmDelete = true },
                )
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.delete_report_title),
            body = stringResource(R.string.delete_report_body),
            confirm = stringResource(R.string.delete),
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                gone = true
                c.reports.remove(report.id)
            },
        )
    }
}
