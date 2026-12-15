package com.vknxworks.diagctrl.ui.nav

import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavHostController

/** One place that knows where things open. */
class Navigator(val nav: NavHostController) {

    fun navigate(route: Any) = nav.navigate(route) { launchSingleTop = true }

    fun back() {
        if (shouldPop(nav.previousBackStackEntry != null, nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED)) nav.popBackStack()
    }

    companion object {
        /**
         * Whether Back may pop: there is a screen under this one, and this one has finished arriving. A second tap
         * while the previous screen still animates out popped the root and left an empty, blank tab.
         */
        fun shouldPop(hasPrevious: Boolean, currentResumed: Boolean): Boolean = hasPrevious && currentResumed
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
