package ca.huprinsystems.penbridge

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.huprinsystems.penbridge.ui.PenBridgeApp
import ca.huprinsystems.penbridge.ui.theme.PenBridgeTheme
import ca.huprinsystems.penbridge.vm.ConnectionViewModel

class MainActivity : ComponentActivity() {

    private val vm: ConnectionViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PenBridgeTheme {
                PenBridgeApp(vm)
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Let the ViewModel handle in-app back navigation before falling through to the system.
        if (!vm.onBack()) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }
}
