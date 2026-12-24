package ca.huprinsystems.penbridge.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
 * A non-blocking "Reconnecting…" banner is overlaid whenever an auto-reconnect loop is running.
 */
@Composable
fun PenBridgeApp(vm: ConnectionViewModel) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val reconnecting by vm.reconnecting.collectAsStateWithLifecycle()

    // When the app returns to the foreground, reconnect if the socket died while it was away.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.onAppResume()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Intercept system back on the sub-screens so it pops to Home/Connect instead of exiting.
    BackHandler(enabled = screen != Screen.Connect && screen != Screen.Home) {
        vm.onBack()
    }

    Box(Modifier.fillMaxSize()) {
        when (screen) {
            Screen.Connect -> ConnectScreen(vm)
            Screen.Home -> HomeScreen(vm)
            Screen.Whiteboard -> WhiteboardScreen(vm)
            Screen.Graphics -> GraphicsScreen(vm)
            Screen.Mirror -> MirrorScreen(vm)
            Screen.Settings -> SettingsScreen(vm)
        }

        if (reconnecting) {
            ReconnectingBanner(
                onStop = { vm.stopReconnecting() },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}

@Composable
private fun ReconnectingBanner(onStop: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .statusBarsPadding()
            .padding(top = 8.dp)
            .background(Color(0xE6B35309), RoundedCornerShape(50))
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = Color.White
        )
        Spacer(Modifier.width(10.dp))
        Text("Reconnecting…", color = Color.White, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.width(4.dp))
        TextButton(onClick = onStop) {
            Text("Stop", color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
    }
}
