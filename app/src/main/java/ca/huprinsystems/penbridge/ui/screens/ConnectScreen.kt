package ca.huprinsystems.penbridge.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.huprinsystems.penbridge.net.ConnectionState
import ca.huprinsystems.penbridge.vm.ConnectionViewModel

/**
 * First screen: the user types the PC's IP address and the 6-digit pairing code that the
 * Windows app displays, then taps Connect to open the TCP socket and handshake.
 */
@Composable
fun ConnectScreen(vm: ConnectionViewModel) {
    val state by vm.connectionState.collectAsStateWithLifecycle()

    var address by rememberSaveable { mutableStateOf(vm.prefs.lastAddress) }
    var code by rememberSaveable { mutableStateOf(vm.prefs.lastCode) }

    val connecting = state is ConnectionState.Connecting
    val error = (state as? ConnectionState.Failed)?.reason

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(Modifier.height(48.dp))
        Icon(
            Icons.Filled.Wifi,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text("PenBridge", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Turn this tablet into a wireless pen for your PC",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(36.dp))

        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text("PC address (IP)") },
            placeholder = { Text("192.168.1.42") },
            singleLine = true,
            enabled = !connecting,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = code,
            onValueChange = { new -> code = new.filter { it.isDigit() }.take(6) },
            label = { Text("Pairing code") },
            placeholder = { Text("6 digits") },
            singleLine = true,
            enabled = !connecting,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(24.dp))

        Button(
            onClick = { vm.connect(address, code) },
            enabled = !connecting && address.isNotBlank() && code.length == 6,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            if (connecting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text("Connect")
            }
        }

        if (error != null && !connecting) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = friendlyError(error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Spacer(Modifier.height(28.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.size(8.dp))
            Text(
                "Keep the tablet and PC on the same Wi-Fi network.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(48.dp))
    }
}

private fun friendlyError(reason: String): String = when (reason) {
    "bad_code" -> "The pairing code was rejected. Check the 6 digits on the PC."
    "connection_lost" -> "Connection to the PC was lost."
    "unexpected_response" -> "Got an unexpected reply from the PC. Is it running PenBridge?"
    else -> "Couldn't connect: $reason"
}
