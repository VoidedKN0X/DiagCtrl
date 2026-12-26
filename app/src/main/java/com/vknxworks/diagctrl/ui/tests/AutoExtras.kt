package com.vknxworks.diagctrl.ui.tests

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.graphics.Bitmap
import android.nfc.NfcAdapter
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vknxworks.diagctrl.R
import com.vknxworks.diagctrl.data.diag.AudioProbe
import com.vknxworks.diagctrl.data.diag.CameraProbe
import com.vknxworks.diagctrl.data.diag.Detail
import com.vknxworks.diagctrl.data.diag.Outcome
import com.vknxworks.diagctrl.data.diag.Shot
import com.vknxworks.diagctrl.data.diag.TestResult
import com.vknxworks.diagctrl.data.diag.Tone
import com.vknxworks.diagctrl.data.diag.VibrationProbe
import com.vknxworks.diagctrl.data.diag.WirelessProbe
import com.vknxworks.diagctrl.ui.components.CtrlProgressBar
import com.vknxworks.diagctrl.ui.diag.DetailGroup
import com.vknxworks.diagctrl.ui.diag.Explain
import com.vknxworks.diagctrl.ui.diag.PassColor
import com.vknxworks.diagctrl.ui.diag.WidePrimary
import com.vknxworks.diagctrl.ui.diag.WideSecondary
import com.vknxworks.diagctrl.ui.diag.findActivity
import com.vknxworks.diagctrl.ui.diag.hasAll
import com.vknxworks.diagctrl.ui.lock.AppLock
import com.vknxworks.diagctrl.ui.theme.CtrlColors
import com.vknxworks.diagctrl.ui.theme.CtrlType
import com.vknxworks.diagctrl.ui.theme.Gutter
import kotlinx.coroutines.launch

/** Plays the test tone again so someone can listen. */
@Composable
fun BeepButton(earpiece: Boolean, show: Boolean) {
    if (!show) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var playing by remember { mutableStateOf(false) }
    if (earpiece) Explain(stringResource(R.string.earpiece_hold))
    WideSecondary(stringResource(R.string.play_tone), enabled = !playing, onClick = {
        playing = true
        scope.launch {
            runCatching { AudioProbe.beep(context, earpiece) }
            playing = false
        }
    })
}

@Composable
fun VibrateButton() {
    val context = LocalContext.current
    WideSecondary(stringResource(R.string.vibrate_again), { VibrationProbe.buzz(context, 800) })
}

/** Record three seconds, then hear it back through the loudspeaker. */
@Composable
fun RecordAndListen() {
    val context = LocalContext.current
    if (!context.hasAll(listOf(Manifest.permission.RECORD_AUDIO))) return
    val scope = rememberCoroutineScope()
    var level by remember { mutableStateOf(0.0) }
    var busy by remember { mutableStateOf(false) }
    Explain(stringResource(R.string.mic_listen_how))
    if (busy) CtrlProgressBar(((Tone.dbfs(level) + 60) / 60).toFloat().coerceIn(0f, 1f), Modifier.padding(horizontal = Gutter, vertical = 8.dp), color = CtrlColors.Accent)
    WideSecondary(stringResource(if (busy) R.string.mic_recording else R.string.mic_record), enabled = !busy, onClick = {
        busy = true
        scope.launch {
            val clip = runCatching { AudioProbe.recordClip(3.0) { level = it } }.getOrDefault(ShortArray(0))
            runCatching { AudioProbe.play(context, clip) }
            busy = false
            level = 0.0
        }
    })
}

/** When Wi-Fi, Bluetooth or location is off: a button to turn it on. */
@Composable
fun WirelessFixes(r: TestResult?) {
    if (r == null || r.outcome != Outcome.SKIPPED) return
    val context = LocalContext.current
    val texts = LocalResources.current
    val fixes = buildList<Pair<Int, () -> Unit>> {
        val notes = r.details.map { it.value }
        if (texts.getString(R.string.v_turn_on_wifi) in notes) add(R.string.fix_wifi to { openSettings(context, Settings.Panel.ACTION_WIFI) })
        if (texts.getString(R.string.v_turn_on_bluetooth) in notes) add(R.string.fix_bluetooth to {
            runCatching {
                AppLock.expectReturn()
                context.findActivity()?.startActivity(android.content.Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            }
            Unit
        })
        if (texts.getString(R.string.v_scan_needs_location) in notes || texts.getString(R.string.v_turn_on_location) in notes) {
            add(R.string.fix_location to { openSettings(context, Settings.ACTION_LOCATION_SOURCE_SETTINGS) })
        }
        if (texts.getString(R.string.v_turn_on_nfc) in notes) add(R.string.fix_nfc to { openSettings(context, Settings.ACTION_NFC_SETTINGS) })
    }
    fixes.forEach { (label, action) -> WideSecondary(stringResource(label), action) }
}

// ---------- Cameras ----------

/** Every camera in turn, with the black-and-white frame each one saw. */
@Composable
fun CamerasTest(host: TestHost) {
    val context = LocalContext.current
    val shots = remember { mutableStateListOf<Pair<String, Shot>>() }
    AutoTest(
        host,
        listOf(Manifest.permission.CAMERA),
        R.string.ask_cameras,
        extra = { ShotGrid(shots) },
        whileRunning = { ShotGrid(shots) },
    ) { ctx ->
        shots.clear()
        val counts = HashMap<Int?, Int>()
        CameraProbe.run(ctx) { _, _, shot ->
            val n = counts.getOrDefault(shot.cam.facing, 0)
            counts[shot.cam.facing] = n + 1
            shots += CameraProbe.label(context, shot.cam, n) to shot
        }
    }
}

@Composable
private fun ShotGrid(shots: List<Pair<String, Shot>>) {
    if (shots.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        shots.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (label, shot) -> ShotTile(label, shot, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ShotTile(label: String, shot: Shot, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val bmp: Bitmap? = shot.preview
        if (bmp != null) {
            Image(
                bmp.asImageBitmap(),
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(14.dp)),
            )
        } else {
            Spacer(Modifier.fillMaxWidth().aspectRatio(4f / 3f))
        }
        Text(label, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            stringResource(if (shot.ok) R.string.v_ok else if (shot.error) R.string.v_wont_open else R.string.v_too_dark),
            style = CtrlType.Status,
            color = if (shot.ok) PassColor else if (shot.error) CtrlColors.Error else CtrlColors.Muted,
        )
    }
}

// ---------- NFC ----------

/** NFC is on; holding a card or another phone to the back also proves the antenna reads. */
@Composable
fun NfcTest(host: TestHost) {
    val context = LocalContext.current
    val adapter = remember { NfcAdapter.getDefaultAdapter(context) }
    var tagRead by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf(WirelessProbe.nfc(context)) }
    LaunchedEffect(AppLock.returns, tagRead) { result = WirelessProbe.nfc(context, tagRead) }
    val activity = context.findActivity()
    val enabled = adapter?.isEnabled == true
    DisposableEffect(enabled) {
        if (enabled && activity != null) {
            val flags = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_F or
                NfcAdapter.FLAG_READER_NFC_V or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK or NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
            runCatching { adapter?.enableReaderMode(activity, { _ -> tagRead = true }, flags, null) }
        }
        onDispose { runCatching { if (activity != null) adapter?.disableReaderMode(activity) } }
    }
    ResultView(result)
    if (enabled && !tagRead) Explain(stringResource(R.string.nfc_hold_card))
    if (tagRead) Explain(stringResource(R.string.nfc_card_read))
    WirelessFixes(result)
    if (result.outcome != Outcome.SKIPPED) {
        WidePrimary(stringResource(if (host.guided) R.string.next else R.string.save_result), { host.finish(result) })
    }
}

// ---------- GPS ----------

/** Satellites as they're found, then the result. */
@Composable
fun GpsTest(host: TestHost) {
    val texts = LocalResources.current
    var live by remember { mutableStateOf(WirelessProbe.Gnss()) }
    AutoTest(
        host,
        listOf(Manifest.permission.ACCESS_FINE_LOCATION),
        null,
        extra = { r -> WirelessFixes(r) },
        whileRunning = {
            DetailGroup(
                null,
                listOf(
                    Detail(texts.getString(R.string.v_sats_in_view), live.inView.toString()),
                    Detail(texts.getString(R.string.v_sats_used), live.used.toString()),
                ),
                footer = stringResource(R.string.gps_how),
            )
        },
    ) { ctx ->
        live = WirelessProbe.Gnss()
        WirelessProbe.gps(ctx, 60_000) { live = it }
    }
}
