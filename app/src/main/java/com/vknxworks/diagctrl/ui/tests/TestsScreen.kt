package com.vknxworks.diagctrl.ui.tests

import com.vknxworks.diagctrl.ui.nav.ScrollToTopOnReselect
import com.vknxworks.diagctrl.ui.nav.TestsRoute
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.diagctrl.R
import com.vknxworks.diagctrl.container
import com.vknxworks.diagctrl.data.diag.Category
import com.vknxworks.diagctrl.data.diag.Outcome
import com.vknxworks.diagctrl.data.diag.TestId
import com.vknxworks.diagctrl.ui.components.ConfirmDialog
import com.vknxworks.diagctrl.ui.components.CtrlButton
import com.vknxworks.diagctrl.ui.components.CtrlSecondaryButton
import com.vknxworks.diagctrl.ui.components.Group
import com.vknxworks.diagctrl.ui.components.GroupRow
import com.vknxworks.diagctrl.ui.components.TabTitle
import com.vknxworks.diagctrl.ui.components.bottomClearance
import com.vknxworks.diagctrl.ui.diag.OutcomeTag
import com.vknxworks.diagctrl.ui.diag.icon
import com.vknxworks.diagctrl.ui.nav.LocalNavigator
import com.vknxworks.diagctrl.ui.nav.QuickCheckRoute
import com.vknxworks.diagctrl.ui.nav.SaveReportRoute
import com.vknxworks.diagctrl.ui.nav.TestRoute
import com.vknxworks.diagctrl.ui.theme.CtrlColors
import com.vknxworks.diagctrl.ui.theme.CtrlHeroRing
import com.vknxworks.diagctrl.ui.theme.CtrlType
import com.vknxworks.diagctrl.ui.theme.EggKind
import com.vknxworks.diagctrl.ui.theme.Gutter
import com.vknxworks.diagctrl.ui.theme.rememberEgg
import com.vknxworks.diagctrl.ui.theme.secretTaps

/**
 * The Tests tab: how far this session got (the ring), the quick check and the full test, then every test by
 * category with its result so far. Any test can be run on its own by tapping it.
 */
@Composable
fun TestsScreen() {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val results by c.session.results.collectAsStateWithLifecycle()
    val total = TestId.entries.size
    val done = results.size
    val passed = results.values.count { it.outcome == Outcome.PASS }
    val failed = results.values.count { it.outcome == Outcome.FAIL }
    var confirmReset by remember { mutableStateOf(false) }
    val egg = rememberEgg()
    // Everything that this phone has, tested and passed: a small celebration, once per session.
    var celebrated by rememberSaveable { mutableStateOf(false) }
    val allGood = done == total && failed == 0 && results.values.none { it.outcome == Outcome.SKIPPED }
    val allGoodText = stringResource(R.string.egg_all_good)
    LaunchedEffect(allGood) {
        if (allGood && !celebrated) {
            celebrated = true
            egg.fire(allGoodText, EggKind.Confetti)
        }
    }
    val eggText = stringResource(R.string.egg_ring)

    val page = rememberScrollState()
    ScrollToTopOnReselect(TestsRoute, page)
    Column(Modifier.fillMaxSize().verticalScroll(page).statusBarsPadding().bottomClearance()) {
        TabTitle(stringResource(R.string.tab_tests))
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            CtrlHeroRing(
                fraction = done.toFloat() / total,
                modifier = Modifier.secretTaps { egg.fire(eggText, EggKind.Matrix) },
            ) {
                Text("$done/$total", style = CtrlType.Hero.copy(fontSize = CtrlType.Hero.fontSize * 0.8f), color = CtrlColors.Text)
                Text(stringResource(R.string.ring_tested), style = CtrlType.Label, color = CtrlColors.Muted)
            }
        }
        Text(
            if (done == 0) stringResource(R.string.ring_none) else stringResource(R.string.ring_summary, passed, failed),
            style = MaterialTheme.typography.bodyMedium,
            color = CtrlColors.Muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter),
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CtrlButton(stringResource(R.string.quick_check), { nav.navigate(QuickCheckRoute) }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Bolt)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CtrlSecondaryButton({ nav.navigate(TestRoute(TestId.entries.first().name, guided = true)) }, Modifier.weight(1f)) {
                    Text(stringResource(R.string.full_test), style = MaterialTheme.typography.titleSmall)
                }
                CtrlSecondaryButton({ nav.navigate(SaveReportRoute) }, Modifier.weight(1f), enabled = done > 0) {
                    Text(stringResource(R.string.save_report), style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        Category.entries.forEach { cat ->
            Group(stringResource(cat.title)) {
                TestId.entries.filter { it.category == cat }.forEach { t ->
                    val r = results[t]
                    GroupRow(
                        stringResource(t.title),
                        r?.headline(stringResource(R.string.v_note)) ?: stringResource(t.summary),
                        icon = t.icon(),
                        onClick = { nav.navigate(TestRoute(t.name)) },
                        trailing = r?.let { res -> @Composable { OutcomeTag(res.outcome) } },
                        showChevron = r == null,
                    )
                }
            }
        }
        if (done > 0) {
            Group {
                GroupRow(
                    stringResource(R.string.start_over),
                    stringResource(R.string.start_over_sub),
                    icon = Icons.Outlined.Restore,
                    onClick = { confirmReset = true },
                )
            }
        }
        // Done with this phone: hand back camera, microphone, location and nearby-devices access.
        if (done > 0) GivePermissionsBackGroup()
    }
    if (confirmReset) {
        ConfirmDialog(
            title = stringResource(R.string.start_over_title),
            body = stringResource(R.string.start_over_body),
            confirm = stringResource(R.string.start_over),
            onDismiss = { confirmReset = false },
            onConfirm = {
                c.session.clear()
                celebrated = false
                confirmReset = false
            },
        )
    }
}
