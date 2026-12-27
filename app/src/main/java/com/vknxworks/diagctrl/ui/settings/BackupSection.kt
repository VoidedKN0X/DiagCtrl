package com.vknxworks.diagctrl.ui.settings

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.vknxworks.diagctrl.BuildConfig
import com.vknxworks.diagctrl.R
import com.vknxworks.diagctrl.container
import com.vknxworks.diagctrl.data.settings.BackupFormatException
import com.vknxworks.diagctrl.data.settings.SettingsBackups
import com.vknxworks.diagctrl.ui.components.CtrlAlertDialog
import com.vknxworks.diagctrl.ui.components.Group
import com.vknxworks.diagctrl.ui.components.GroupRow
import com.vknxworks.diagctrl.ui.lock.AppLock
import com.vknxworks.diagctrl.ui.theme.CtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * Export and import of the settings as a JSON file in a place you pick, to set up a second phone the same way. The
 * file never holds the app lock, its PIN or any report, and importing one can't switch a privacy setting off. An
 * import says what it will change and asks first.
 */
@Composable
fun BackupGroup() {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    // The file's text, not what was read from it: the question stays open when the phone is turned.
    var pendingText by rememberSaveable { mutableStateOf<String?>(null) }
    val pending = remember(pendingText) { pendingText?.let { runCatching { SettingsBackups.parse(it) }.getOrNull() } }

    fun toast(id: Int) = Toast.makeText(context, id, Toast.LENGTH_LONG).show()

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        c.appScope.launch(Dispatchers.Main) {
            val settings = c.settings.known() ?: run {
                withContext(Dispatchers.IO) { com.vknxworks.diagctrl.data.ChosenFile.deleteIfEmpty(context.contentResolver, uri) }
                return@launch toast(R.string.backup_save_failed)
            }
            val ok = runCatching {
                val text = SettingsBackups.export(settings, BuildConfig.VERSION_NAME, OffsetDateTime.now().toString())
                withContext(Dispatchers.IO) {
                    com.vknxworks.diagctrl.data.ChosenFile.write(context.contentResolver, uri) { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }.isSuccess
            // Nothing got as far as the file: a new one is still empty then.
            if (!ok) withContext(Dispatchers.IO) { com.vknxworks.diagctrl.data.ChosenFile.deleteIfEmpty(context.contentResolver, uri) }
            toast(if (ok) R.string.backup_saved else R.string.backup_save_failed)
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = runCatching { withContext(Dispatchers.IO) { readSmall(context, uri) } }.getOrNull()
            runCatching { SettingsBackups.parse(text ?: throw BackupFormatException(newer = false)) }
                .onSuccess { pendingText = text }
                .onFailure { e -> toast(if (e is BackupFormatException && e.newer) R.string.backup_too_new else R.string.backup_not_valid) }
        }
    }

    Group(stringResource(R.string.backup_title), footer = stringResource(R.string.backup_footer)) {
        GroupRow(
            stringResource(R.string.backup_export_settings),
            stringResource(R.string.backup_export_settings_sub),
            icon = Icons.Outlined.FileUpload,
            onClick = { AppLock.expectReturn(); export.launch("diagctrl-settings-${LocalDate.now()}.json") },
        )
        GroupRow(
            stringResource(R.string.backup_import_settings),
            stringResource(R.string.backup_import_settings_sub),
            icon = Icons.Outlined.SettingsBackupRestore,
            onClick = { AppLock.expectReturn(); import.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
        )
    }

    pending?.let { b ->
        CtrlAlertDialog(
            onDismissRequest = { pendingText = null },
            title = { Text(stringResource(R.string.backup_import_settings_title), style = MaterialTheme.typography.titleLarge) },
            text = { Text(stringResource(R.string.backup_import_settings_body, b.createdAt?.take(10) ?: "?"), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    pendingText = null
                    scope.launch {
                        // When it can't, the notice about the settings says so, or the message that saving failed.
                        if (c.settings.update { cur -> SettingsBackups.apply(b, cur) }) toast(R.string.backup_restored)
                    }
                }) { Text(stringResource(R.string.backup_restore_confirm)) }
            },
            dismissButton = { TextButton(onClick = { pendingText = null }) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
        )
    }
}

/** The file's text, or null when it is far too big to be a settings file. */
private fun readSmall(context: Context, uri: Uri): String? =
    context.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > SettingsBackups.MAX_BYTES) return@use null
        }
        out.toString(Charsets.UTF_8.name())
    }
