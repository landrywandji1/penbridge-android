package ca.huprinsystems.penbridge.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.huprinsystems.penbridge.ui.screens.ConnectScreen
import ca.huprinsystems.penbridge.ui.screens.GraphicsScreen
import ca.huprinsystems.penbridge.ui.screens.HomeScreen
import ca.huprinsystems.penbridge.ui.screens.MirrorScreen
import ca.huprinsystems.penbridge.ui.screens.SettingsScreen
import ca.huprinsystems.penbridge.ui.screens.WhiteboardScreen
import ca.huprinsystems.penbridge.vm.ConnectionViewModel

/**
 * Top-level composable. A single [Screen] state in the ViewModel decides which screen is shown;
 * this keeps the app dependency-free of navigation-compose while still giving proper back handling.
 */
@Composable
fun PenBridgeApp(vm: ConnectionViewModel) {
    val screen by vm.screen.collectAsStateWithLifecycle()

    // Intercept system back on the sub-screens so it pops to Home/Connect instead of exiting.
    BackHandler(enabled = screen != Screen.Connect && screen != Screen.Home) {
        vm.onBack()
    }

    when (screen) {
        Screen.Connect -> ConnectScreen(vm)
        Screen.Home -> HomeScreen(vm)
        Screen.Whiteboard -> WhiteboardScreen(vm)
        Screen.Graphics -> GraphicsScreen(vm)
        Screen.Mirror -> MirrorScreen(vm)
        Screen.Settings -> SettingsScreen(vm)
    }
}
