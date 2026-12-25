package com.vknxworks.diagctrl.ui.settings

import com.vknxworks.diagctrl.ui.theme.PulseAccent
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.ContactPhone
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.diagctrl.R
import com.vknxworks.diagctrl.container
import com.vknxworks.diagctrl.data.lock.LockVault
import com.vknxworks.diagctrl.data.settings.AppSettings
import com.vknxworks.diagctrl.data.settings.TEXT_MAX
import com.vknxworks.diagctrl.data.settings.LockTimeout
import com.vknxworks.diagctrl.ui.components.ConfirmDialog
import com.vknxworks.diagctrl.ui.components.Group
import com.vknxworks.diagctrl.ui.components.GroupChoice
import com.vknxworks.diagctrl.ui.components.GroupRow
import com.vknxworks.diagctrl.ui.components.GroupSwitch
import com.vknxworks.diagctrl.ui.components.NameDialog
import com.vknxworks.diagctrl.ui.components.ScreenTopBar
import com.vknxworks.diagctrl.ui.lock.AppLock
import com.vknxworks.diagctrl.ui.lock.PinRequest
import com.vknxworks.diagctrl.ui.lock.findActivity
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Settings, opened from the You page (tap the profile picture). DiagCtrl follows the phone's dark theme
 * setting (Ctrl / Signal), so there are no theme settings.
 */
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    fun set(transform: (AppSettings) -> AppSettings) {
        scope.launch { c.settings.update(transform) }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.settings))
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(top = 4.dp, bottom = 24.dp),
        ) {
            ReportGroup(settings) { t -> set(t) }

            PrivacyAndSecurityGroup(settings)

            BackupGroup()
        }
    }
}

/** What goes at the top and bottom of every report, and deleting the saved reports. */
@Composable
private fun ReportGroup(settings: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    val c = LocalContext.current.container
    val reports by c.reports.reports.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Int?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val none = stringResource(R.string.not_set)
    Group(stringResource(R.string.group_report), footer = stringResource(R.string.report_footer_note)) {
        GroupRow(stringResource(R.string.business), settings.business.ifBlank { none }, icon = Icons.Outlined.Storefront, showChevron = true, onClick = { editing = 0 })
        GroupRow(stringResource(R.string.technician), settings.technician.ifBlank { none }, icon = Icons.Outlined.Badge, showChevron = true, onClick = { editing = 1 })
        GroupRow(stringResource(R.string.contact), settings.contact.ifBlank { none }, icon = Icons.Outlined.ContactPhone, showChevron = true, onClick = { editing = 2 })
        GroupRow(
            stringResource(R.string.delete_all_reports),
            pluralStringResource(R.plurals.report_count, reports.size, reports.size),
            icon = Icons.Outlined.DeleteSweep,
            onClick = if (reports.isNotEmpty()) ({ confirmClear = true }) else null,
        )
    }
    editing?.let { which ->
        val (title, initial) = when (which) {
            0 -> stringResource(R.string.business) to settings.business
            1 -> stringResource(R.string.technician) to settings.technician
            else -> stringResource(R.string.contact) to settings.contact
        }
        // What the box started with, also when the saved name arrives while it is open.
        val shown = remember(which) { initial }
        NameDialog(title, shown, max = TEXT_MAX, allowBlank = true, onDismiss = { editing = null }) { v ->
            // Only what was changed here: an empty box may stand for a name that couldn't be read yet.
            if (v != shown) set { s -> when (which) { 0 -> s.copy(business = v); 1 -> s.copy(technician = v); else -> s.copy(contact = v) } }
            editing = null
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.delete_all_reports_title),
            body = stringResource(R.string.delete_all_reports_body),
            confirm = stringResource(R.string.delete),
            onDismiss = { confirmClear = false },
            onConfirm = {
                val app = context.applicationContext
                c.reports.clear { app.mainExecutor.execute { Toast.makeText(app, R.string.settings_unreadable_failed, Toast.LENGTH_LONG).show() } }
                c.clearSharedPdfs()
                confirmClear = false
            },
        )
    }
}

/** Privacy and security: the shared Ctrl series app lock, then hiding DiagCtrl in screenshots. */
@Composable
private fun PrivacyAndSecurityGroup(settings: AppSettings) {
    val context = LocalContext.current
    val c = context.container
    val bioAvailable = remember { AppLock.biometricAvailable(context) }
    val lockOn = c.vault.enabled
    Group(androidx.compose.ui.res.stringResource(R.string.pulse_appearance)) {
        GroupSwitch(
            androidx.compose.ui.res.stringResource(R.string.pulse_wallpaper),
            androidx.compose.ui.res.stringResource(R.string.pulse_wallpaper_subtitle),
            checked = PulseAccent.enabled,
            onChange = { PulseAccent.set(it) },
        )
        GroupSwitch(
            androidx.compose.ui.res.stringResource(R.string.island_reduce_transparency),
            androidx.compose.ui.res.stringResource(R.string.island_reduce_transparency_subtitle),
            checked = PulseAccent.reduceTransparency,
            onChange = { PulseAccent.changeReduceTransparency(it) },
        )
    }
    Group(stringResource(R.string.group_privacy), footer = stringResource(R.string.app_lock_footer)) {
        GroupSwitch(
            stringResource(R.string.app_lock),
            stringResource(R.string.app_lock_subtitle),
            checked = lockOn,
            icon = Icons.Outlined.Lock,
        ) { on -> AppLock.request = if (on) PinRequest.ENABLE else PinRequest.DISABLE }
        if (lockOn) {
            GroupRow(
                stringResource(R.string.lock_change_pin),
                stringResource(R.string.lock_change_pin_subtitle, LockVault.PIN_MIN),
                icon = Icons.Outlined.Password,
                showChevron = true,
                onClick = { AppLock.request = PinRequest.CHANGE },
            )
            GroupSwitch(
                stringResource(R.string.lock_fingerprint),
                stringResource(if (bioAvailable || c.vault.biometricEnabled) R.string.lock_fingerprint_subtitle else R.string.lock_fingerprint_unavailable),
                checked = c.vault.biometricEnabled,
                icon = Icons.Outlined.Fingerprint,
            ) { on ->
                if (!on) {
                    c.vault.disableBiometric()
                } else if (bioAvailable) {
                    val activity = context.findActivity()
                    val cipher = c.vault.biometricEnrolCipher()
                    if (activity == null || cipher == null) {
                        Toast.makeText(context, context.getString(R.string.lock_fingerprint_setup_failed), Toast.LENGTH_SHORT).show()
                    } else {
                        AppLock.biometricPrompt(
                            activity,
                            context.getString(R.string.lock_fingerprint_enable_title),
                            context.getString(R.string.lock_fingerprint_enable_subtitle),
                            cipher,
                        ) { unlocked ->
                            if (!c.vault.finishBiometricEnrol(unlocked)) {
                                Toast.makeText(context, context.getString(R.string.lock_fingerprint_setup_failed), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
            GroupChoice(
                stringResource(R.string.lock_again),
                LockTimeout.entries.map { it to stringResource(it.label) },
                settings.lockTimeout,
                icon = Icons.Outlined.Timer,
            ) { t -> c.appScope.launch { c.settings.update { it.copy(lockTimeout = t) } } }
        }
        GroupSwitch(
            stringResource(R.string.hide_screenshots),
            stringResource(R.string.hide_screenshots_subtitle),
            checked = settings.hideScreenshots,
            icon = Icons.Outlined.VisibilityOff,
        ) { on -> c.appScope.launch { c.settings.update { it.copy(hideScreenshots = on) } } }
        GroupSwitch(
            stringResource(R.string.hide_recents),
            stringResource(R.string.hide_recents_subtitle),
            checked = settings.hideRecents,
            icon = Icons.Outlined.Layers,
        ) { on -> c.appScope.launch { c.settings.update { it.copy(hideRecents = on) } } }
    }
}
