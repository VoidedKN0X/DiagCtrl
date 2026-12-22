package com.vknxworks.diagctrl.ui.tests

import android.Manifest
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.diagctrl.R
import com.vknxworks.diagctrl.container
import com.vknxworks.diagctrl.data.diag.Outcome
import com.vknxworks.diagctrl.data.diag.TestResult
import com.vknxworks.diagctrl.data.diag.QuickCheck
import com.vknxworks.diagctrl.data.diag.TestId
import com.vknxworks.diagctrl.ui.components.CtrlProgressBar
import com.vknxworks.diagctrl.ui.components.Group
import com.vknxworks.diagctrl.ui.components.GroupRow
import com.vknxworks.diagctrl.ui.components.ScreenTopBar
import com.vknxworks.diagctrl.ui.diag.Explain
import com.vknxworks.diagctrl.ui.diag.OutcomeTag
import com.vknxworks.diagctrl.ui.diag.PageColumn
import com.vknxworks.diagctrl.ui.diag.WidePrimary
import com.vknxworks.diagctrl.ui.diag.WideSecondary
import com.vknxworks.diagctrl.ui.diag.icon
import com.vknxworks.diagctrl.ui.diag.rememberPermissionRunner
import com.vknxworks.diagctrl.ui.nav.LocalNavigator
import com.vknxworks.diagctrl.ui.nav.SaveReportRoute
import com.vknxworks.diagctrl.ui.nav.TestRoute
import com.vknxworks.diagctrl.ui.theme.CtrlColors
import com.vknxworks.diagctrl.ui.theme.Gutter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Every permission a test might need, asked for together before the quick check or full test starts. */
val ALL_TEST_PERMISSIONS = listOf(
    Manifest.permission.RECORD_AUDIO,
    Manifest.permission.CAMERA,
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
    Manifest.permission.BLUETOOTH_SCAN,
    Manifest.permission.BLUETOOTH_CONNECT,
    Manifest.permission.NEARBY_WIFI_DEVICES,
)

/**
 * The quick check: every test that needs nobody, one after the other, in about two minutes. The screen stays
 * on while it runs. Tests that couldn't decide alone (a tone nobody heard, a camera looking at the table) end
 * as "skipped" and can be opened from the list to finish by hand.
 */
@Composable
fun QuickCheckScreen() {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val results by c.session.results.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val askPermissions = rememberPermissionRunner(ALL_TEST_PERMISSIONS)
    var current by remember { mutableStateOf<TestId?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var finished by rememberSaveable { mutableStateOf(false) }
    // Only the results of this run count as done here; older ones from the session stay in the list.
    var doneThisRun by remember { mutableStateOf(setOf<TestId>()) }

    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            job?.cancel()
        }
    }

    fun start() {
        askPermissions {
            finished = false
            doneThisRun = emptySet()
            job = scope.launch {
                for (id in QuickCheck.order) {
                    current = id
                    val r = try {
                        QuickCheck.run(context, id)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // A test that broke off has no verdict: it ends as skipped (the same as on its own page), so
                        // its row doesn't stay on "Waiting" and it can be opened to finish by hand.
                        TestResult(id, Outcome.SKIPPED)
                    }
                    c.session.record(r)
                    doneThisRun = doneThisRun + id
                }
                current = null
                finished = true
            }
        }
    }

    LaunchedEffect(Unit) { if (!finished && job == null) start() }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.quick_check))
        PageColumn {
            Explain(stringResource(R.string.quick_check_explain))
            val progress = doneThisRun.size.toFloat() / QuickCheck.order.size
            CtrlProgressBar(progress, Modifier.padding(horizontal = Gutter, vertical = 8.dp), color = CtrlColors.Accent)
            Group {
                QuickCheck.order.forEach { id ->
                    val r = results[id]
                    val running = current == id
                    val trailing: (@Composable () -> Unit)? = when {
                        running -> { { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = CtrlColors.Accent) } }
                        r != null && id in doneThisRun -> { { OutcomeTag(r.outcome) } }
                        else -> null
                    }
                    GroupRow(
                        stringResource(id.title),
                        when {
                            running -> stringResource(R.string.running)
                            r != null && id in doneThisRun -> r.headline(stringResource(R.string.v_note))
                            else -> stringResource(R.string.waiting)
                        },
                        icon = id.icon(),
                        onClick = if (finished || id in doneThisRun) ({ nav.navigate(TestRoute(id.name)) }) else null,
                        trailing = trailing,
                    )
                }
            }
            if (finished) {
                val unsure = QuickCheck.order.count { results[it]?.outcome == Outcome.SKIPPED }
                if (unsure > 0) Explain(stringResource(R.string.quick_check_unsure, unsure))
                Spacer(Modifier.size(8.dp))
                WidePrimary(stringResource(R.string.save_report), { nav.navigate(SaveReportRoute) })
                WideSecondary(stringResource(R.string.run_again), { start() })
                WideSecondary(stringResource(R.string.done), { nav.back() })
            } else {
                WideSecondary(stringResource(R.string.stop), {
                    job?.cancel()
                    current = null
                    finished = true
                })
            }
            Spacer(Modifier.fillMaxWidth().size(8.dp))
        }
    }
}
