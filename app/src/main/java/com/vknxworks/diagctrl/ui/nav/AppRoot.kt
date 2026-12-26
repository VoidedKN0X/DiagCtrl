package com.vknxworks.diagctrl.ui.nav
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import com.vknxworks.diagctrl.ui.theme.islandSource

import com.vknxworks.diagctrl.ui.theme.pulseBackground
import com.vknxworks.diagctrl.ui.theme.PulseStatusBar
import com.vknxworks.diagctrl.ui.theme.pulseGlow
import com.vknxworks.diagctrl.ui.theme.LocalCtrlColors
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.StringRes
import com.vknxworks.diagctrl.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.diagctrl.ui.components.CtrlAlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vknxworks.diagctrl.container
import com.vknxworks.diagctrl.ui.components.LocalBottomClearance
import com.vknxworks.diagctrl.ui.components.CtrlBottomBar
import com.vknxworks.diagctrl.ui.components.TabItem
import com.vknxworks.diagctrl.ui.theme.CtrlColors
import androidx.navigation.toRoute
import com.vknxworks.diagctrl.ui.device.DeviceScreen
import com.vknxworks.diagctrl.ui.reports.ReportScreen
import com.vknxworks.diagctrl.ui.reports.ReportsScreen
import com.vknxworks.diagctrl.ui.reports.SaveReportScreen
import com.vknxworks.diagctrl.ui.tests.QuickCheckScreen
import com.vknxworks.diagctrl.ui.tests.TestScreen
import com.vknxworks.diagctrl.ui.tests.TestsScreen
import com.vknxworks.diagctrl.ui.settings.SettingsScreen
import com.vknxworks.diagctrl.ui.settings.YouScreen

@Composable
fun AppRoot() {
    Surface(Modifier.fillMaxSize().pulseBackground(), color = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground) {
        MainScaffold()
        StorageWarning()
        if (com.vknxworks.diagctrl.ui.lock.AppLock.request == null) com.vknxworks.diagctrl.ui.components.SettingsNotice(LocalContext.current.container.settings.safe)
        com.vknxworks.diagctrl.ui.components.NotSavedNotice(LocalContext.current.container.settings.notSaved)
    }
}

/**
 * Shown once per start when a report can't be saved because the phone's key storage gives no key: DiagCtrl writes
 * nothing unencrypted, and keeps trying while it is open.
 */
@Composable
private fun StorageWarning() {
    val notSaved by LocalContext.current.container.notSaved.collectAsStateWithLifecycle()
    var seen by rememberSaveable { mutableStateOf(false) }
    if (!notSaved || seen) return
    CtrlAlertDialog(
        onDismissRequest = { seen = true },
        title = { Text(stringResource(R.string.storage_not_saved_title), style = MaterialTheme.typography.titleLarge) },
        text = { Text(stringResource(R.string.storage_not_saved_body), style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = { seen = true }) { Text(stringResource(R.string.storage_warning_ok), color = CtrlColors.Text) } },
    )
}

private data class TopDest(val route: Any, @StringRes val label: Int, val icon: ImageVector, val selectedIcon: ImageVector)

/** The tab's icon and its name in the phone's language. */
@Composable
private fun TopDest.item(): TabItem = TabItem(stringResource(label), icon, selectedIcon)

/** Only content tabs: Settings, Backup and About open from the profile picture. */
private val topDestinations = listOf(
    TopDest(TestsRoute, R.string.tab_tests, Icons.Outlined.Checklist, Icons.Filled.Checklist),
    TopDest(ReportsRoute, R.string.tab_reports, Icons.Outlined.Description, Icons.Filled.Description),
    TopDest(DeviceRoute, R.string.tab_device, Icons.Outlined.PhoneAndroid, Icons.Filled.PhoneAndroid),
)

@Composable
private fun MainScaffold() {
    val navController = rememberNavController()
    val navigator = remember(navController) { Navigator(navController) }
    val backStack by navController.currentBackStackEntryAsState()
    val dest = backStack?.destination
    val selectedIndex = topDestinations.indexOfFirst { top -> dest?.hierarchy?.any { it.hasRoute(top.route::class) } == true }

    fun selectTab(i: Int) {
        // The tab that's already showing: back to the top of its page.
        if (i == selectedIndex) { TabReselect.fire(topDestinations[i].route); return }
        navController.navigate(topDestinations[i].route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // One navigation host that moves between the phone layout and the side-rail layout: turning the phone (wide
    // enough for the rail when sideways) keeps every page as it was (open tab, scroll position, typed text).
    val host = remember(navController) { androidx.compose.runtime.movableContentOf { AppNavHost(navController) } }

    CompositionLocalProvider(LocalNavigator provides navigator) {
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pulseGlow(LocalCtrlColors.current.isDark).windowInsetsPadding(sideInsets())) {
            if (maxWidth >= 600.dp) {
                // Tablets and unfolded foldables: a side rail.
                Row(Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.fillMaxHeight().statusBarsPadding(),
                    ) {
                        // Centred while they fit; in a low window with large text they scroll instead of being squeezed
                        // into each other.
                        androidx.compose.foundation.layout.Column(
                            Modifier.fillMaxHeight().verticalScroll(androidx.compose.foundation.rememberScrollState()),
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            topDestinations.forEachIndexed { i, dest ->
                                val top = dest.item()
                                val selected = i == selectedIndex
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { selectTab(i) },
                                    icon = { Icon(if (selected) top.selectedIcon else top.icon, contentDescription = top.label) },
                                    label = { Text(top.label, Modifier.padding(horizontal = 8.dp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = CtrlColors.OnAccent,
                                        selectedTextColor = CtrlColors.Text,
                                        indicatorColor = CtrlColors.Accent,
                                        unselectedIconColor = CtrlColors.Muted,
                                        unselectedTextColor = CtrlColors.Muted,
                                    ),
                                )
                            }
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().navigationBarsPadding()) { host() }
                }
            } else {
                PhoneLayout(
                    host = host,
                    showTabs = selectedIndex >= 0,
                    selectedIndex = selectedIndex,
                    onSelect = ::selectTab,
                )
            }
            PulseStatusBar(LocalCtrlColors.current.isDark)
        }
    }
}

/**
 * Phones: content runs edge to edge and scrolls under the floating bottom bar (20dp from the sides, 12dp
 * above the navigation bar). The bar shows on the main tabs; the tools and other pushed screens get the
 * full height.
 */
@Composable
private fun PhoneLayout(
    host: @Composable () -> Unit,
    showTabs: Boolean,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val density = LocalDensity.current
    var overlayHeight by remember { mutableStateOf(0.dp) }

    CompositionLocalProvider(LocalBottomClearance provides if (showTabs) overlayHeight else 0.dp) {
        Box(Modifier.fillMaxSize()) {
            host()
            AnimatedVisibility(
                visible = showTabs,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { overlayHeight = with(density) { it.height.toDp() } },
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                ) {
                    CtrlBottomBar(
                        items = topDestinations.map { it.item() },
                        selectedIndex = selectedIndex,
                        onSelect = onSelect,
                    )
                }
            }
        }
    }
}

@Composable
private fun AppNavHost(navController: NavHostController) {
    NavHost(navController, startDestination = TestsRoute, modifier = Modifier.islandSource()) {
        composable<TestsRoute> { TestsScreen() }
        composable<ReportsRoute> { ReportsScreen() }
        composable<DeviceRoute> { DeviceScreen() }
        composable<YouRoute> { YouScreen() }
        composable<SettingsRoute> { SettingsScreen() }
        composable<QuickCheckRoute> { QuickCheckScreen() }
        composable<TestRoute> { val r = it.toRoute<TestRoute>(); TestScreen(r.test, r.guided) }
        composable<SaveReportRoute> { SaveReportScreen() }
        composable<ReportRoute> { ReportScreen(it.toRoute<ReportRoute>().id) }
        composable<CompareRoute> { com.vknxworks.diagctrl.ui.reports.CompareScreen(it.toRoute<CompareRoute>().id) }
    }
}

/**
 * Sideways, the navigation buttons and the camera cutout sit at the left or right edge: the screens keep clear of
 * them (the background still runs edge to edge).
 */
@Composable
private fun sideInsets(): androidx.compose.foundation.layout.WindowInsets =
    androidx.compose.foundation.layout.WindowInsets.navigationBars.union(androidx.compose.foundation.layout.WindowInsets.displayCutout)
        .only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal)
