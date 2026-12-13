package com.vknxworks.diagctrl.ui.tests

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.vknxworks.diagctrl.R
import com.vknxworks.diagctrl.data.diag.PermissionsBack
import com.vknxworks.diagctrl.ui.components.ConfirmDialog
import com.vknxworks.diagctrl.ui.components.Group
import com.vknxworks.diagctrl.ui.components.GroupRow

private fun grantedTestPermissions(context: Context): List<String> =
    PermissionsBack.toGiveBack(ALL_TEST_PERMISSIONS) {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

/**
 * "Give permissions back", for when the technician is done with this phone: shown while any test permission is
 * granted. Android takes them back once DiagCtrl leaves the screen (it closes then); the next test asks again.
 */
@Composable
fun GivePermissionsBackGroup() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(grantedTestPermissions(context)) }
    // Granted or taken away in Android's settings meanwhile: check again whenever the screen comes back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = grantedTestPermissions(context) }
    // Android still reports them as granted until DiagCtrl closes, so remember that they're on their way back.
    var givenBack by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    if (granted.isEmpty()) return
    Group {
        GroupRow(
            stringResource(R.string.give_permissions_back),
            stringResource(if (givenBack) R.string.give_permissions_back_pending else R.string.give_permissions_back_sub),
            icon = Icons.Outlined.PrivacyTip,
            onClick = if (givenBack) null else ({ confirm = true }),
        )
    }
    if (confirm) {
        ConfirmDialog(
            title = stringResource(R.string.give_permissions_back_title),
            body = stringResource(R.string.give_permissions_back_body),
            confirm = stringResource(R.string.give_permissions_back_confirm),
            onDismiss = { confirm = false },
            onConfirm = {
                confirm = false
                val now = grantedTestPermissions(context)
                if (now.isNotEmpty()) {
                    runCatching { context.revokeSelfPermissionsOnKill(now) }.onSuccess { givenBack = true }
                }
            },
        )
    }
}
