package com.vknxworks.diagctrl.ui.device

import com.vknxworks.diagctrl.ui.common.rememberOnScreen
import com.vknxworks.diagctrl.ui.nav.ScrollToTopOnReselect
import com.vknxworks.diagctrl.ui.nav.DeviceRoute
import android.hardware.Sensor
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.vknxworks.diagctrl.R
import com.vknxworks.diagctrl.data.diag.CameraProbe
import com.vknxworks.diagctrl.data.diag.Detail
import com.vknxworks.diagctrl.data.diag.DeviceInfo
import com.vknxworks.diagctrl.data.diag.Fmt
import com.vknxworks.diagctrl.data.diag.PowerProbe
import com.vknxworks.diagctrl.data.diag.SensorProbe
import com.vknxworks.diagctrl.ui.components.TabTitle
import com.vknxworks.diagctrl.ui.components.bottomClearance
import com.vknxworks.diagctrl.ui.diag.DetailGroup
import kotlinx.coroutines.delay

/** The Device tab: what this phone is, its battery right now, its cameras and its sensors. */
@Composable
fun DeviceScreen() {
    val context = LocalContext.current
    val texts = LocalResources.current
    val info = remember { DeviceInfo.collect(context) }
    val cameras = remember {
        val counts = HashMap<Int?, Int>()
        CameraProbe.list(context).map { cam ->
            val n = counts.getOrDefault(cam.facing, 0)
            counts[cam.facing] = n + 1
            val label = CameraProbe.label(context, cam, n)
            Detail(label, listOfNotNull(if (cam.flash) texts.getString(R.string.v_flash) else null, if (cam.ois) "OIS" else null, if (cam.physicalId != null) texts.getString(R.string.v_lens_of_multi) else null).joinToString(" · ").ifBlank { "–" })
        }
    }
    val sensors = remember {
        SensorProbe.manager(context)?.getSensorList(Sensor.TYPE_ALL).orEmpty()
            .sortedBy { it.type }
            .map { Detail(it.name, it.vendor) }
    }
    var power by remember { mutableStateOf(PowerProbe.read(context)) }
    val onScreen = rememberOnScreen()
    LaunchedEffect(Unit) {
        while (true) {
            delay(2_000)
            onScreen()
            power = PowerProbe.read(context)
        }
    }
    val p = power
    val battery = if (p == null) emptyList() else listOfNotNull(
        p.level?.let { Detail(texts.getString(R.string.v_level), Fmt.percent(it)) },
        Detail(texts.getString(R.string.v_health), PowerProbe.healthLabel(context, p.health)),
        p.tempC?.let { Detail(texts.getString(R.string.v_temperature), Fmt.celsius(it)) },
        p.volts?.let { Detail(texts.getString(R.string.v_voltage), Fmt.volts(it)) },
        p.currentMa?.let { Detail(texts.getString(if (p.charging) R.string.v_current_in else R.string.v_current_out), Fmt.milliamps(it)) },
        PowerProbe.cyclesDetail(context, p),
        Detail(texts.getString(R.string.v_source), PowerProbe.sourceLabel(context, p.plugged)),
    )
    val page = rememberScrollState()
    ScrollToTopOnReselect(DeviceRoute, page)
    Column(Modifier.fillMaxSize().verticalScroll(page).statusBarsPadding().bottomClearance()) {
        TabTitle(DeviceInfo.name(), label = stringResource(R.string.tab_device))
        DetailGroup(stringResource(R.string.device_about), info)
        DetailGroup(stringResource(R.string.device_battery), battery)
        DetailGroup(stringResource(R.string.device_cameras), cameras)
        DetailGroup(stringResource(R.string.device_sensors), sensors, footer = stringResource(R.string.device_sensors_footer, sensors.size))
    }
}
