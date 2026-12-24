package ca.huprinsystems.penbridge.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.huprinsystems.penbridge.BuildConfig
import ca.huprinsystems.penbridge.update.UpdateCheck
import ca.huprinsystems.penbridge.update.UpdateInfo
import ca.huprinsystems.penbridge.vm.ConnectionViewModel
import kotlinx.coroutines.launch

/** App settings: connection, pen behaviour, and About with a manual update check. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: ConnectionViewModel) {
    val scope = rememberCoroutineScope()

    var reconnect by remember { mutableStateOf(vm.prefs.reconnectAutomatically) }
    var palm by remember { mutableStateOf(vm.prefs.palmRejection) }
    var curve by remember { mutableFloatStateOf(vm.prefs.pressureCurve) }

    // Update flow state.
    var checking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var available by remember { mutableStateOf<UpdateInfo?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = { vm.onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { inner ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ---- Connection ----
            SettingsSection("Connection") {
                LabeledValue("Paired PC", vm.prefs.lastPcName.ifBlank { "—" })
                LabeledValue("Address", vm.prefs.lastAddress.ifBlank { "—" })
                ToggleRow(
                    title = "Reconnect automatically",
                    checked = reconnect,
                    onChecked = { reconnect = it; vm.prefs.reconnectAutomatically = it }
                )
            }

            // ---- Pen ----
            SettingsSection("Pen") {
                Text(
                    "Pressure curve: ${"%.2f".format(curve)}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = curve,
                    onValueChange = { curve = it },
                    onValueChangeFinished = { vm.prefs.pressureCurve = curve },
                    valueRange = 0.5f..2.0f
                )
                ToggleRow(
                    title = "Palm rejection",
                    subtitle = "Ignore finger touches once the S Pen is in use",
                    checked = palm,
                    onChecked = { palm = it; vm.prefs.palmRejection = it }
                )
            }

            // ---- About ----
            SettingsSection("About") {
                LabeledValue("Version", BuildConfig.VERSION_NAME)
                LabeledValue("Package", BuildConfig.APPLICATION_ID)
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = {
                        checking = true
                        statusText = null
                        scope.launch {
                            when (val r = vm.updater.check()) {
                                is UpdateCheck.UpToDate -> statusText = "You're up to date."
                                is UpdateCheck.Available -> available = r.info
                                is UpdateCheck.Error -> statusText = "Check failed: ${r.message}"
                            }
                            checking = false
                        }
                    },
                    enabled = !checking,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (checking) {
                        CircularProgressIndicator(
                            Modifier.height(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Check for updates")
                    }
                }
                statusText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            OutlinedButton(onClick = { vm.disconnect() }, modifier = Modifier.fillMaxWidth()) {
                Text("Disconnect")
            }
        }
    }

    // Update-available dialog.
    val info = available
    if (info != null) {
        AlertDialog(
            onDismissRequest = { if (!downloading) available = null },
            title = { Text("Update available") },
            text = {
                Column {
                    Text("Version ${info.versionName} is available.")
                    if (info.notes.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(info.notes, style = MaterialTheme.typography.bodySmall)
                    }
                    if (downloading) {
                        Spacer(Modifier.height(12.dp))
                        if (progress >= 0f) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !downloading,
                    onClick = {
                        downloading = true
                        progress = 0f
                        scope.launch {
                            val result = runCatching {
                                val apk = vm.updater.download(info) { p -> progress = p }
                                vm.updater.install(apk)
                            }
                            downloading = false
                            if (result.isFailure) {
                                statusText = "Download failed: ${result.exceptionOrNull()?.message}"
                            }
                            available = null
                        }
                    }
                ) { Text("Download & install") }
            },
            dismissButton = {
                TextButton(enabled = !downloading, onClick = { available = null }) { Text("Later") }
            }
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun LabeledValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onChecked: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}
