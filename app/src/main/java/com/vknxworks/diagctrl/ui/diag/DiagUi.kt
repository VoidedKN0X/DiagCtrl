package com.vknxworks.diagctrl.ui.diag

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Battery5Bar
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.Sd
import androidx.compose.material.icons.outlined.SensorsOff
import androidx.compose.material.icons.outlined.SmartButton
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vknxworks.diagctrl.R
import com.vknxworks.diagctrl.data.diag.Detail
import com.vknxworks.diagctrl.data.diag.Outcome
import com.vknxworks.diagctrl.data.diag.TestId
import com.vknxworks.diagctrl.ui.components.CtrlButton
import com.vknxworks.diagctrl.ui.components.CtrlSecondaryButton
import com.vknxworks.diagctrl.ui.components.Group
import com.vknxworks.diagctrl.ui.components.GroupRow
import com.vknxworks.diagctrl.ui.theme.CtrlColors
import com.vknxworks.diagctrl.ui.theme.CtrlType
import com.vknxworks.diagctrl.ui.theme.Gutter
import com.vknxworks.diagctrl.ui.theme.LocalCtrlColors

/** The icon each test is shown with. */
fun TestId.icon(): ImageVector = when (this) {
    TestId.DISPLAY -> Icons.Outlined.Palette
    TestId.TOUCH -> Icons.Outlined.TouchApp
    TestId.MULTITOUCH -> Icons.Outlined.PanTool
    TestId.SPEAKER -> Icons.AutoMirrored.Outlined.VolumeUp
    TestId.EARPIECE -> Icons.Outlined.Hearing
    TestId.MICROPHONES -> Icons.Outlined.Mic
    TestId.CAMERAS -> Icons.Outlined.CameraAlt
    TestId.FLASH -> Icons.Outlined.FlashlightOn
    TestId.MOTION -> Icons.Outlined.Explore
    TestId.PROXIMITY -> Icons.Outlined.SensorsOff
    TestId.BIOMETRICS -> Icons.Outlined.Fingerprint
    TestId.BUTTONS -> Icons.Outlined.SmartButton
    TestId.VIBRATION -> Icons.Outlined.Vibration
    TestId.WIFI -> Icons.Outlined.Wifi
    TestId.BLUETOOTH -> Icons.Outlined.Bluetooth
    TestId.NFC -> Icons.Outlined.Nfc
    TestId.GPS -> Icons.Outlined.GpsFixed
    TestId.CELLULAR -> Icons.Outlined.CellTower
    TestId.BATTERY -> Icons.Outlined.Battery5Bar
    TestId.CHARGING -> Icons.Outlined.BatteryChargingFull
    TestId.PORTS -> Icons.Outlined.Usb
    TestId.STORAGE -> Icons.Outlined.Sd
    TestId.MEMORY -> Icons.Outlined.Memory
}

/** Green for a pass, in both themes. Separate from the app's accent on purpose: wallpaper colours can change that. */
val PassColor: Color
    @Composable get() = if (LocalCtrlColors.current.isDark) Color(0xFF4ADE80) else Color(0xFF15803D)

@Composable
fun outcomeColor(o: Outcome): Color = when (o) {
    Outcome.PASS -> PassColor
    Outcome.FAIL -> CtrlColors.Error
    Outcome.SKIPPED, Outcome.NOT_PRESENT -> CtrlColors.Muted
}

fun outcomeLabel(o: Outcome): Int = when (o) {
    Outcome.PASS -> R.string.o_pass
    Outcome.FAIL -> R.string.o_fail
    Outcome.SKIPPED -> R.string.o_skipped
    Outcome.NOT_PRESENT -> R.string.o_not_present
}

/** A small coloured pill with the outcome. */
@Composable
fun OutcomeTag(o: Outcome, modifier: Modifier = Modifier) {
    val color = outcomeColor(o)
    Box(
        modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(stringResource(outcomeLabel(o)).uppercase(), style = CtrlType.Status, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A list of measured values in a group card. */
@Composable
fun DetailGroup(title: String?, details: List<Detail>, footer: String? = null) {
    if (details.isEmpty()) return
    Group(title, footer = footer) {
        details.forEach { d -> GroupRow(d.label, value = null, trailing = { DetailValue(d.value) }) }
    }
}

@Composable
private fun DetailValue(v: String) {
    // A long value (a build number, "4 GB (3.8 GB usable)" in large text) wraps within about half of the
    // row instead of taking it all: the row lays the value out first, and the name beside it was left with a
    // letter's width, or none.
    val most = ((androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp - 72) * 0.5f).dp
    Text(
        v, style = CtrlType.Data, color = CtrlColors.Text, maxLines = 5, overflow = TextOverflow.Ellipsis,
        textAlign = androidx.compose.ui.text.style.TextAlign.End,
        modifier = Modifier.padding(start = 8.dp).widthIn(max = most),
    )
}

/** Plain explanation text under a test's title. */
@Composable
fun Explain(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = CtrlColors.Muted,
        modifier = modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp),
    )
}

/** A spinner with a line of text, while a test runs. */
@Composable
fun Running(text: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = CtrlColors.Accent)
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = CtrlColors.Text)
    }
}

/** The pass / fail choice for tests where a person judges the result. */
@Composable
fun JudgeButtons(onPass: () -> Unit, onFail: () -> Unit, passLabel: String = stringResource(R.string.it_works), failLabel: String = stringResource(R.string.it_doesnt)) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CtrlButton(passLabel, onPass, Modifier.weight(1f), container = PassColor, content = Color.Black)
        CtrlButton(failLabel, onFail, Modifier.weight(1f), container = CtrlColors.Error, content = CtrlColors.OnError)
    }
}

/** A secondary full-width button. */
@Composable
fun WideSecondary(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    CtrlSecondaryButton(onClick, Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 4.dp), enabled = enabled) {
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

/** A primary full-width button. */
@Composable
fun WidePrimary(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    CtrlButton(text, onClick, Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 4.dp), enabled = enabled)
}

/** A scrolling page body with room at the bottom. */
@Composable
fun PageColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp),
        content = content,
    )
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

fun Context.hasAll(perms: List<String>) = perms.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

/**
 * Asks for [perms] (only those not granted yet) and then runs the action given to the returned function,
 * whatever was answered: each test says itself what it couldn't do without a permission.
 */
@Composable
fun rememberPermissionRunner(perms: List<String>): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val p = pending
        pending = null
        p?.invoke()
    }
    return { action ->
        val missing = perms.filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) {
            action()
        } else {
            pending = action
            launcher.launch(missing.toTypedArray())
        }
    }
}
