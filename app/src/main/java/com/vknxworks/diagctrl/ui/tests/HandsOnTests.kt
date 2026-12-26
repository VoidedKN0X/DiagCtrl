package com.vknxworks.diagctrl.ui.tests

import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.flowWithLifecycle
import com.vknxworks.diagctrl.ui.common.rememberOnScreen
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.vknxworks.diagctrl.data.diag.PortState
import com.vknxworks.diagctrl.data.diag.PortProbe
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vknxworks.diagctrl.R
import com.vknxworks.diagctrl.container
import com.vknxworks.diagctrl.data.diag.BiometricProbe
import com.vknxworks.diagctrl.data.diag.CameraProbe
import com.vknxworks.diagctrl.data.diag.Detail
import com.vknxworks.diagctrl.data.diag.Fmt
import com.vknxworks.diagctrl.data.diag.Outcome
import com.vknxworks.diagctrl.data.diag.PowerProbe
import com.vknxworks.diagctrl.data.diag.PowerState
import com.vknxworks.diagctrl.data.diag.SensorProbe
import com.vknxworks.diagctrl.data.diag.TestResult
import com.vknxworks.diagctrl.ui.components.Group
import com.vknxworks.diagctrl.ui.components.GroupRow
import com.vknxworks.diagctrl.ui.diag.DetailGroup
import com.vknxworks.diagctrl.ui.diag.Explain
import com.vknxworks.diagctrl.ui.diag.JudgeButtons
import com.vknxworks.diagctrl.ui.diag.PassColor
import com.vknxworks.diagctrl.ui.diag.Running
import com.vknxworks.diagctrl.ui.diag.WidePrimary
import com.vknxworks.diagctrl.ui.diag.WideSecondary
import com.vknxworks.diagctrl.ui.diag.findActivity
import com.vknxworks.diagctrl.ui.lock.AppLock
import com.vknxworks.diagctrl.ui.theme.CtrlColors
import kotlinx.coroutines.delay

/** A tick or an empty circle, for checklists. */
@Composable
private fun CheckRow(title: String, done: Boolean, value: String? = null) {
    GroupRow(
        title,
        value = value,
        icon = if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
        iconTint = if (done) PassColor else CtrlColors.Muted,
    )
}

/** Opens one of the phone's settings pages without the app lock treating it as leaving the app. */
fun openSettings(context: Context, action: String) {
    runCatching {
        AppLock.expectReturn()
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

// ---------- Proximity and light ----------

/**
 * Cover the top of the screen with a hand: the proximity sensor should say "near" and the light sensor
 * should see it go dark. Passes by itself once both have seen the hand come and go.
 */
@Composable
fun ProximityTest(host: TestHost) {
    val context = LocalContext.current
    val texts = androidx.compose.ui.platform.LocalResources.current
    val sm = remember { SensorProbe.manager(context) }
    val prox = remember { sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY) }
    val light = remember { sm?.getDefaultSensor(Sensor.TYPE_LIGHT) }
    if (sm == null || (prox == null && light == null)) {
        LaunchedEffect(Unit) { host.finish(TestResult(host.id, Outcome.NOT_PRESENT)) }
        return
    }
    // The sensors only run while the test is on screen.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var near by remember { mutableStateOf<Boolean?>(null) }
    var sawNear by remember { mutableStateOf(false) }
    var sawFarAgain by remember { mutableStateOf(false) }
    var lux by remember { mutableStateOf<Float?>(null) }
    var minLux by remember { mutableStateOf(Float.MAX_VALUE) }
    var maxLux by remember { mutableStateOf(0f) }
    var finished by remember { mutableStateOf(false) }
    if (prox != null) {
        LaunchedEffect(prox) {
            SensorProbe.stream(sm, prox).flowWithLifecycle(lifecycle).collect { v ->
                val isNear = v[0] < prox.maximumRange && v[0] < 5f
                near = isNear
                if (isNear) sawNear = true else if (sawNear) sawFarAgain = true
            }
        }
    }
    if (light != null) {
        LaunchedEffect(light) {
            SensorProbe.stream(sm, light).flowWithLifecycle(lifecycle).collect { v ->
                lux = v[0]
                if (v[0] < minLux) minLux = v[0]
                if (v[0] > maxLux) maxLux = v[0]
            }
        }
    }
    val lightChanged = light != null && maxLux > 0 && maxLux >= minLux * 2 + 5
    val proxDone = prox == null || sawFarAgain
    val lightDone = light == null || lightChanged
    fun details() = buildList {
        add(Detail(texts.getString(R.string.s_proximity), texts.getString(if (prox == null) R.string.v_not_present else if (sawFarAgain) R.string.v_ok else R.string.v_not_tried)))
        add(Detail(texts.getString(R.string.s_light), if (light == null) texts.getString(R.string.v_not_present) else "${Fmt.dec(minLux.coerceAtMost(maxLux).toDouble(), 0)}–${Fmt.dec(maxLux.toDouble(), 0)} lx"))
    }
    LaunchedEffect(proxDone, lightDone) {
        if (proxDone && lightDone && !finished) {
            finished = true
            delay(600)
            host.finish(TestResult(host.id, Outcome.PASS, details()))
        }
    }
    Explain(stringResource(R.string.proximity_how))
    Group {
        if (prox != null) CheckRow(stringResource(R.string.s_proximity), sawFarAgain, stringResource(if (near == true) R.string.v_near else R.string.v_far))
        if (light != null) CheckRow(stringResource(R.string.s_light), lightChanged, lux?.let { Fmt.dec(it.toDouble(), 0) + " lx" })
    }
    JudgeButtons(onPass = { host.pass(*details().toTypedArray()) }, onFail = { host.fail(*details().toTypedArray()) })
}

// ---------- Flash ----------

@Composable
fun FlashTest(host: TestHost) {
    val context = LocalContext.current
    val texts = LocalResources.current
    val ids = remember { CameraProbe.flashIds(context) }
    if (ids.isEmpty()) {
        LaunchedEffect(Unit) { host.finish(TestResult(host.id, Outcome.NOT_PRESENT)) }
        return
    }
    val on = remember { mutableStateListOf<String>() }
    DisposableEffect(Unit) {
        onDispose { ids.forEach { CameraProbe.torch(context, it, false) } }
    }
    Explain(stringResource(R.string.flash_how))
    Group {
        ids.forEachIndexed { i, id ->
            val lit = id in on
            GroupRow(
                stringResource(R.string.flash_n, i + 1),
                stringResource(if (lit) R.string.flash_on else R.string.flash_off),
                icon = if (lit) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                iconTint = if (lit) PassColor else CtrlColors.Muted,
                onClick = {
                    val turnOn = !lit
                    if (CameraProbe.torch(context, id, turnOn)) { if (turnOn) on += id else on -= id }
                },
            )
        }
    }
    val d = Detail(texts.getString(R.string.v_flashes), ids.size.toString())
    JudgeButtons(onPass = { host.pass(d) }, onFail = { host.fail(d) }, passLabel = stringResource(R.string.flash_lit), failLabel = stringResource(R.string.flash_dark))
}

// ---------- Fingerprint and face ----------

@Composable
fun BiometricTest(host: TestHost) {
    val context = LocalContext.current
    val texts = androidx.compose.ui.platform.LocalResources.current
    var state by remember { mutableStateOf(BiometricProbe.state(context)) }
    var misses by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    val kinds = remember { BiometricProbe.kinds(context) }
    fun details(recognised: Boolean? = null) = listOfNotNull(
        kinds.takeIf { it.isNotBlank() }?.let { Detail(texts.getString(R.string.v_kind), it) },
        Detail(texts.getString(R.string.v_strong_biometric), texts.getString(if (BiometricProbe.strong(context)) R.string.v_yes else R.string.v_no)),
        recognised?.let { Detail(texts.getString(R.string.v_recognised), texts.getString(if (it) R.string.v_yes else R.string.v_no)) },
        // Only worth a line when a scan actually missed.
        misses.takeIf { it > 0 }?.let { Detail(texts.getString(R.string.v_not_recognised), it.toString()) },
    )
    // Coming back from the phone's settings after adding a fingerprint.
    LaunchedEffect(AppLock.returns) { state = BiometricProbe.state(context) }
    when (state) {
        BiometricProbe.State.NONE -> LaunchedEffect(Unit) { host.finish(TestResult(host.id, Outcome.NOT_PRESENT)) }
        BiometricProbe.State.NOT_ENROLLED -> {
            Explain(stringResource(R.string.bio_enrol))
            WidePrimary(stringResource(R.string.bio_open_settings), { openSettings(context, Settings.ACTION_SECURITY_SETTINGS) })
        }
        BiometricProbe.State.UNAVAILABLE -> {
            Explain(stringResource(R.string.bio_unavailable))
            JudgeButtons(onPass = { host.pass(*details().toTypedArray()) }, onFail = { host.fail(*details().toTypedArray()) })
        }
        BiometricProbe.State.READY -> {
            Explain(stringResource(R.string.bio_how))
            message?.let { Explain(it) }
            WidePrimary(stringResource(R.string.bio_scan), {
                val activity = context.findActivity() ?: return@WidePrimary
                val prompt = BiometricPrompt.Builder(activity)
                    .setTitle(texts.getString(R.string.bio_prompt_title))
                    .setSubtitle(texts.getString(R.string.bio_prompt_sub))
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                    .setNegativeButton(texts.getString(R.string.cancel), activity.mainExecutor) { _, _ -> }
                    .build()
                prompt.authenticate(CancellationSignal(), activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        host.pass(*details(recognised = true).toTypedArray())
                    }

                    override fun onAuthenticationFailed() {
                        misses++
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                            message = errString.toString()
                        }
                    }
                })
            })
            if (misses > 0 || message != null) {
                Explain(stringResource(R.string.ask_bio))
                JudgeButtons(onPass = { host.pass(*details().toTypedArray()) }, onFail = { host.fail(*details().toTypedArray()) })
            }
        }
    }
}

// ---------- Buttons ----------

/**
 * Press each button. The volume keys are caught while this screen is open (they don't change the volume);
 * the power key never reaches apps, so the test watches the screen turn off and on again instead.
 */
@Composable
fun ButtonsTest(host: TestHost) {
    val context = LocalContext.current
    val texts = androidx.compose.ui.platform.LocalResources.current
    val session = context.container.session
    var up by remember { mutableStateOf(false) }
    var down by remember { mutableStateOf(false) }
    var screenOff by remember { mutableStateOf(false) }
    var power by remember { mutableStateOf(false) }
    val others = remember { mutableStateListOf<Int>() }
    DisposableEffect(Unit) {
        session.captureKeys = true
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    Intent.ACTION_SCREEN_OFF -> screenOff = true
                    Intent.ACTION_SCREEN_ON -> if (screenOff) power = true
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        onDispose {
            session.captureKeys = false
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
    LaunchedEffect(Unit) {
        session.keys.collect { k ->
            when (k) {
                KeyEvent.KEYCODE_VOLUME_UP -> up = true
                KeyEvent.KEYCODE_VOLUME_DOWN -> down = true
                else -> if (k !in others) others += k
            }
        }
    }
    val yes = stringResource(R.string.v_yes)
    val no = stringResource(R.string.v_not_tried)
    fun details() = buildList {
        add(Detail(texts.getString(R.string.key_volume_up), if (up) yes else no))
        add(Detail(texts.getString(R.string.key_volume_down), if (down) yes else no))
        add(Detail(texts.getString(R.string.key_power), if (power) yes else no))
        if (others.isNotEmpty()) add(Detail(texts.getString(R.string.key_other), others.joinToString(" · ") { KeyEvent.keyCodeToString(it).removePrefix("KEYCODE_") }))
    }
    LaunchedEffect(up, down, power) {
        if (up && down && power) {
            delay(500)
            host.finish(TestResult(host.id, Outcome.PASS, details()))
        }
    }
    Explain(stringResource(R.string.buttons_how))
    Group {
        CheckRow(stringResource(R.string.key_volume_up), up)
        CheckRow(stringResource(R.string.key_volume_down), down)
        CheckRow(stringResource(R.string.key_power), power)
        others.forEach { CheckRow(KeyEvent.keyCodeToString(it).removePrefix("KEYCODE_"), true) }
    }
    JudgeButtons(onPass = { host.pass(*details().toTypedArray()) }, onFail = { host.fail(*details().toTypedArray()) }, passLabel = stringResource(R.string.buttons_ok), failLabel = stringResource(R.string.buttons_problem))
}

// ---------- Charging ----------

/** Plug in a charger: the test reads the charging current and power for ten seconds. */
@Composable
fun ChargingTest(host: TestHost) {
    val context = LocalContext.current
    val texts = LocalResources.current
    var now by remember { mutableStateOf<PowerState?>(null) }
    val samples = remember { mutableStateListOf<PowerState>() }
    var result by remember { mutableStateOf<TestResult?>(null) }
    var round by remember { mutableIntStateOf(0) }
    LaunchedEffect(round) {
        while (result == null) {
            val p = PowerProbe.read(context)
            now = p
            if (p != null && p.pluggedIn) {
                samples += p
                if (samples.size >= 10) result = PowerProbe.chargingResult(context, samples.toList())
            } else {
                samples.clear()
            }
            delay(1_000)
        }
    }
    val r = result
    val p = now
    if (r == null) {
        if (p == null || !p.pluggedIn) {
            Explain(stringResource(R.string.charging_plug_in))
            Running(stringResource(R.string.charging_waiting))
        } else {
            Running(stringResource(R.string.charging_measuring, samples.size, 10))
            DetailGroup(null, listOfNotNull(
                Detail(texts.getString(R.string.v_source), PowerProbe.sourceLabel(context, p.plugged)),
                p.currentMa?.let { Detail(texts.getString(R.string.v_current), Fmt.milliamps(it)) },
                p.watts?.let { Detail(texts.getString(R.string.v_power), Fmt.watts(it)) },
            ))
        }
        WideSecondary(stringResource(R.string.charging_wont), { host.finish(TestResult(host.id, Outcome.FAIL, listOf(Detail(texts.getString(R.string.v_note), texts.getString(R.string.charging_wont_note))), manual = true)) })
    } else {
        ResultView(r)
        Spacer(Modifier.size(4.dp))
        WidePrimary(stringResource(if (host.guided) R.string.next else R.string.save_result), { host.finish(r) })
        WideSecondary(stringResource(R.string.run_again), {
            samples.clear()
            result = null
            round++
        })
    }
}

/**
 * Plug wired headphones, a computer or a USB device into the phone: the page shows what the phone notices. With
 * headphones a tone plays in them and you say whether you heard it; a computer or USB device the phone recognises
 * proves the port's data pins by itself.
 */
@Composable
fun PortsTest(host: TestHost) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var now by remember { mutableStateOf(PortState()) }
    var seen by remember { mutableStateOf(PortState()) }
    var playing by remember { mutableStateOf(false) }
    var played by remember { mutableStateOf(false) }
    val onScreen = rememberOnScreen()
    LaunchedEffect(Unit) {
        while (true) {
            val p = PortProbe.read(context)
            now = p
            seen += p
            delay(1_000)
            onScreen()
        }
    }
    if (!seen.anything) Running(stringResource(R.string.port_waiting))
    DetailGroup(null, PortProbe.details(context, now, heard = null))
    if (now.audio.isNotEmpty()) {
        WidePrimary(stringResource(R.string.port_play), enabled = !playing, onClick = {
            playing = true
            scope.launch {
                runCatching { PortProbe.playOnWired(context) }
                playing = false
                played = true
            }
        })
    }
    when {
        // Headphones were plugged in: the ear decides, once the tone has played.
        seen.audio.isNotEmpty() -> if (played) {
            Explain(stringResource(R.string.port_ask_heard))
            JudgeButtons(
                onPass = { host.finish(PortProbe.result(context, seen, heard = true)) },
                onFail = { host.finish(PortProbe.result(context, seen, heard = false)) },
                passLabel = stringResource(R.string.port_tone_heard), failLabel = stringResource(R.string.port_tone_not_heard),
            )
        }
        seen.data -> WidePrimary(stringResource(if (host.guided) R.string.next else R.string.save_result), { host.finish(PortProbe.result(context, seen, heard = null)) })
        else -> WideSecondary(stringResource(R.string.port_nothing_happens), { host.finish(PortProbe.result(context, seen, heard = false)) })
    }
}
