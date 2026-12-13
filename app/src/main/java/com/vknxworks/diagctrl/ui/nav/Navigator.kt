package com.vknxworks.diagctrl.ui.nav

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavHostController

/** One place that knows where things open. */
class Navigator(val nav: NavHostController) {

    fun navigate(route: Any) = nav.navigate(route) { launchSingleTop = true }

    fun back() {
        nav.popBackStack()
    }

    /** Opens [route] in place of the current screen (the full test moving to its next test). */
    fun replace(route: Any) {
        val current = nav.currentBackStackEntry?.destination?.id
        nav.navigate(route) {
            if (current != null) popUpTo(current) { inclusive = true }
        }
    }

    /** Back to the Tests tab, closing everything opened on top of it. */
    fun home() {
        if (!nav.popBackStack(TestsRoute, inclusive = false)) nav.navigate(TestsRoute) { launchSingleTop = true }
    }
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No navigator") }
