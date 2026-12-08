package com.mikedev.bridgebt.ui

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mikedev.bridgebt.hid.HidBridge
import com.mikedev.bridgebt.hid.HidState

@Composable
fun ConnectScreen(
    state: HidState,
    permissionsGranted: Boolean,
    onRequestPermissions: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current

    LaunchedEffect(state.registered) { if (state.registered) HidBridge.refreshBonded() }

    LazyColumn(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Bridge_BT", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Use this phone as a Bluetooth keyboard, touchpad and shortcut pad.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val status = when {
                        state.hostName != null -> "Connected to ${state.hostName}"
                        state.registered -> "Ready - waiting for a computer to connect"
                        state.serviceRunning -> "Starting…"
                        else -> "Not running"
                    }
                    Text("Status", style = MaterialTheme.typography.labelLarge)
                    Text(status, style = MaterialTheme.typography.titleMedium)
                    state.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }

                    if (!permissionsGranted) {
                        Button(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth()) {
                            Text("Grant Bluetooth permissions")
                        }
                    } else if (!state.serviceRunning) {
                        Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
                            Text("Start")
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.hostName != null) {
                                OutlinedButton(onClick = { HidBridge.disconnect() }) { Text("Disconnect") }
                            }
                            OutlinedButton(onClick = onStop) { Text("Stop") }
                        }
                    }
                }
            }
        }

        if (state.serviceRunning) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pair a new computer", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Make this phone discoverable, then add it as a Bluetooth device " +
                                "from the computer's Bluetooth settings.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                ctx.startActivity(
                                    Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                                        .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
                                )
                            }) { Text("Discoverable") }
                            OutlinedButton(onClick = {
                                ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                            }) { Text("Bluetooth settings") }
                        }
                    }
                }
            }

            item {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Paired devices", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { HidBridge.refreshBonded() }) { Text("Refresh") }
                }
            }

            if (state.bonded.isEmpty()) {
                item { Text("No paired devices yet.", style = MaterialTheme.typography.bodyMedium) }
            }
            items(state.bonded, key = { it.address }) { d ->
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(d.name, style = MaterialTheme.typography.bodyLarge)
                            Text(d.address, style = MaterialTheme.typography.bodySmall)
                        }
                        val connected = state.hostAddress == d.address
                        Button(
                            enabled = state.registered && !connected,
                            onClick = { HidBridge.connect(d.address) },
                        ) { Text(if (connected) "Connected" else "Connect") }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}
