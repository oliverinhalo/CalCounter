package app.calcounter.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.ViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController

/**
 * Opens and closes screens, also for work that finishes while the phone is being turned. The old screens are gone by then
 * and the new ones aren't there yet, so the move waits for them.
 */
internal class Navigator : ViewModel() {
    private var controller: NavHostController? = null
    private val waiting = ArrayDeque<NavHostController.() -> Unit>()

    fun go(move: NavHostController.() -> Unit) {
        controller?.move() ?: waiting.add(move)
    }

    /** Belongs after the NavHost, because a controller can't go anywhere before that has been composed. */
    @Composable
    fun Use(controller: NavHostController) = DisposableEffect(controller) {
        this@Navigator.controller = controller
        while (waiting.isNotEmpty()) controller.(waiting.removeFirst())()
        onDispose { this@Navigator.controller = null }
    }
}

/** Closes [screen] and goes on from there, unless it has been left in the meantime. */
internal fun NavHostController.leave(screen: NavBackStackEntry, then: NavHostController.() -> Unit = {}) {
    if (popBackStack(screen.destination.id, inclusive = true)) then()
}
