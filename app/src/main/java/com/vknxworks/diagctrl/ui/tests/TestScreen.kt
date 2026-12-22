package com.vknxworks.diagctrl.ui.tests

import android.Manifest
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vknxworks.diagctrl.R
import com.vknxworks.diagctrl.container
import com.vknxworks.diagctrl.data.diag.AudioProbe
import com.vknxworks.diagctrl.data.diag.MemoryProbe
import com.vknxworks.diagctrl.data.diag.Outcome
import com.vknxworks.diagctrl.data.diag.PowerProbe
import com.vknxworks.diagctrl.data.diag.SensorProbe
import com.vknxworks.diagctrl.data.diag.StorageProbe
import com.vknxworks.diagctrl.data.diag.TestId
import com.vknxworks.diagctrl.data.diag.TestResult
import com.vknxworks.diagctrl.data.diag.VibrationProbe
import com.vknxworks.diagctrl.data.diag.WirelessProbe
import com.vknxworks.diagctrl.ui.components.CtrlProgressBar
import com.vknxworks.diagctrl.ui.components.ScreenTopBar
import com.vknxworks.diagctrl.ui.diag.DetailGroup
import com.vknxworks.diagctrl.ui.diag.Explain
import com.vknxworks.diagctrl.ui.diag.JudgeButtons
import com.vknxworks.diagctrl.ui.diag.OutcomeTag
import com.vknxworks.diagctrl.ui.diag.PageColumn
import com.vknxworks.diagctrl.ui.diag.Running
import com.vknxworks.diagctrl.ui.diag.WidePrimary
import com.vknxworks.diagctrl.ui.diag.WideSecondary
import com.vknxworks.diagctrl.ui.diag.rememberPermissionRunner
import com.vknxworks.diagctrl.ui.nav.LocalNavigator
import com.vknxworks.diagctrl.ui.nav.SaveReportRoute
import com.vknxworks.diagctrl.ui.nav.TestRoute
import com.vknxworks.diagctrl.ui.theme.CtrlColors
import com.vknxworks.diagctrl.ui.theme.CtrlType
import com.vknxworks.diagctrl.ui.theme.Gutter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** What every test screen gets: whether it's part of the full test, and where its result goes. */
class TestHost(val id: TestId, val guided: Boolean, val finish: (TestResult) -> Unit) {
    fun pass(vararg details: com.vknxworks.diagctrl.data.diag.Detail) = finish(TestResult(id, Outcome.PASS, details.toList(), manual = true))
    fun fail(vararg details: com.vknxworks.diagctrl.data.diag.Detail) = finish(TestResult(id, Outcome.FAIL, details.toList(), manual = true))
}

/**
 * One test. Opened from the Tests tab it saves its result and goes back; as part of the full test
 * ([guided]) it saves and opens the next test, and after the last one the page to save the report.
 */
@Composable
fun TestScreen(test: String, guided: Boolean) {
    val nav = LocalNavigator.current
    val c = LocalContext.current.container
    val id = TestId.entries.firstOrNull { it.name == test }
    if (id == null) {
        LaunchedEffect(Unit) { nav.back() }
        return
    }
    val order = TestId.entries
    val index = order.indexOf(id)
    // The full test asks for every permission once, at its first test, instead of one by one.
    val askAll = rememberPermissionRunner(ALL_TEST_PERMISSIONS)
    var ready by remember { mutableStateOf(!guided || index > 0) }
    LaunchedEffect(Unit) { if (!ready) askAll { ready = true } }

    fun next() {
        if (!guided) {
            nav.back()
            return
        }
        val n = order.getOrNull(index + 1)
        if (n != null) nav.replace(TestRoute(n.name, guided = true)) else nav.replace(SaveReportRoute)
    }
    val host = remember(id, guided) {
        TestHost(id, guided) { r ->
            c.session.record(r)
            next()
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(
            stringResource(id.title),
            actions = { if (guided) Text("${index + 1}/${order.size}", style = CtrlType.Data, color = CtrlColors.Muted) },
        )
        if (guided) CtrlProgressBar((index + 1f) / order.size, Modifier.padding(horizontal = Gutter), color = CtrlColors.Accent)
        if (!ready) return@Column
        PageColumn {
            Explain(stringResource(id.summary))
            when (id) {
                TestId.DISPLAY -> DisplayTest(host)
                TestId.TOUCH -> TouchTest(host)
                TestId.MULTITOUCH -> MultiTouchTest(host)
                TestId.SPEAKER -> AutoTest(host, listOf(Manifest.permission.RECORD_AUDIO), R.string.ask_heard_beep, extra = { r -> BeepButton(earpiece = false, show = r?.outcome == Outcome.SKIPPED) }) { AudioProbe.speaker(it, earpiece = false) }
                TestId.EARPIECE -> AutoTest(host, listOf(Manifest.permission.RECORD_AUDIO), R.string.ask_heard_earpiece, extra = { r -> BeepButton(earpiece = true, show = r?.outcome == Outcome.SKIPPED) }) { AudioProbe.speaker(it, earpiece = true) }
                TestId.MICROPHONES -> AutoTest(host, listOf(Manifest.permission.RECORD_AUDIO), R.string.ask_heard_voice, extra = { _ -> RecordAndListen() }) { AudioProbe.microphones(it) }
                TestId.CAMERAS -> CamerasTest(host)
                TestId.FLASH -> FlashTest(host)
                TestId.MOTION -> AutoTest(host, emptyList(), null) { SensorProbe.motion(it) }
                TestId.PROXIMITY -> ProximityTest(host)
                TestId.BIOMETRICS -> BiometricTest(host)
                TestId.BUTTONS -> ButtonsTest(host)
                TestId.VIBRATION -> AutoTest(host, emptyList(), R.string.ask_felt_vibration, extra = { r -> if (r?.outcome == Outcome.SKIPPED) VibrateButton() }) { VibrationProbe.run(it) }
                TestId.WIFI -> AutoTest(host, listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.NEARBY_WIFI_DEVICES), null, extra = { r -> WirelessFixes(r) }) { WirelessProbe.wifi(it) }
                TestId.BLUETOOTH -> AutoTest(host, listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT), null, extra = { r -> WirelessFixes(r) }) { WirelessProbe.bluetooth(it) }
                TestId.NFC -> NfcTest(host)
                TestId.GPS -> GpsTest(host)
                TestId.CELLULAR -> AutoTest(host, emptyList(), null) { WirelessProbe.cellular(it) }
                TestId.BATTERY -> AutoTest(host, emptyList(), null) { PowerProbe.battery(it) }
                TestId.CHARGING -> ChargingTest(host)
                TestId.PORTS -> PortsTest(host)
                TestId.STORAGE -> StorageTest(host)
                TestId.MEMORY -> AutoTest(host, emptyList(), null) { MemoryProbe.run(it) }
            }
            Spacer(Modifier.size(12.dp))
            WideSecondary(stringResource(if (guided) R.string.skip_test else R.string.cancel), {
                if (guided) host.finish(TestResult(id, Outcome.SKIPPED, manual = true)) else nav.back()
            })
        }
    }
}

/** The outcome with its details, as a test shows it when it's done. */
@Composable
fun ResultView(r: TestResult) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.result), style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text)
        OutcomeTag(r.outcome)
    }
    DetailGroup(null, r.details)
}

/**
 * A test the phone runs by itself: it starts as soon as the screen opens. When it can't decide alone
 * ([Outcome.SKIPPED]) and [ask] is set, it asks the person instead (with [extra] to help them, such as a
 * button to play the tone again).
 */
@Composable
fun AutoTest(
    host: TestHost,
    perms: List<String>,
    ask: Int?,
    extra: @Composable (TestResult?) -> Unit = {},
    whileRunning: @Composable () -> Unit = {},
    run: suspend (Context) -> TestResult,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val askPerms = rememberPermissionRunner(perms)
    var result by remember { mutableStateOf<TestResult?>(null) }
    var running by remember { mutableStateOf(false) }

    fun go() {
        if (running) return
        askPerms {
            running = true
            result = null
            scope.launch {
                result = try {
                    run(context)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    TestResult(host.id, Outcome.SKIPPED)
                }
                running = false
            }
        }
    }
    LaunchedEffect(Unit) { go() }

    if (running) {
        Running(stringResource(R.string.testing))
        whileRunning()
    }
    val r = result
    if (r != null) {
        ResultView(r)
        if (r.outcome == Outcome.SKIPPED && ask != null) {
            Explain(stringResource(ask))
            extra(r)
            JudgeButtons(
                onPass = { host.finish(r.copy(outcome = Outcome.PASS, manual = true)) },
                onFail = { host.finish(r.copy(outcome = Outcome.FAIL, manual = true)) },
            )
        } else {
            extra(r)
            WidePrimary(stringResource(if (host.guided) R.string.next else R.string.save_result), { host.finish(r) })
        }
        WideSecondary(stringResource(R.string.run_again), { go() })
    } else if (!running) {
        extra(null)
        WidePrimary(stringResource(R.string.start_test), { go() })
    }
}

/** Storage writes a few hundred MB, so it shows how far it got. */
@Composable
private fun StorageTest(host: TestHost) {
    var progress by remember { mutableStateOf(0f) }
    AutoTest(
        host,
        emptyList(),
        null,
        whileRunning = { CtrlProgressBar(progress, Modifier.padding(horizontal = Gutter, vertical = 8.dp), color = CtrlColors.Accent) },
    ) { ctx ->
        progress = 0f
        StorageProbe.run(ctx) { p -> progress = p }
    }
}
