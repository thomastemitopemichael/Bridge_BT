package com.mikedev.bridgebt

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import com.mikedev.bridgebt.ui.BridgeTheme
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikedev.bridgebt.hid.HidBridge
import com.mikedev.bridgebt.hid.HidService
import com.mikedev.bridgebt.ui.ConnectScreen
import com.mikedev.bridgebt.ui.KeyboardScreen
import com.mikedev.bridgebt.ui.ShortcutsScreen
import com.mikedev.bridgebt.ui.TouchpadScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BridgeTheme { App() }
        }
    }
}

private fun hasBluetoothPermissions(ctx: android.content.Context): Boolean {
    if (Build.VERSION.SDK_INT < 31) return true
    return listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
        .all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    val state by HidBridge.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    var granted by remember { mutableStateOf(hasBluetoothPermissions(ctx)) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted = hasBluetoothPermissions(ctx) }

    val requestPermissions = {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= 31) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
            }
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        launcher.launch(perms.toTypedArray())
    }

    val startService = {
        ContextCompat.startForegroundService(ctx, Intent(ctx, HidService::class.java))
    }
    val stopService = { ctx.stopService(Intent(ctx, HidService::class.java)); Unit }

    var showConnect by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showConnect) { showConnect = false }

    if (showConnect) {
        // Connect lives on its own screen, reached from the Bluetooth icon on the main screen.
        Scaffold(
            topBar = {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { showConnect = false }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text("Connect", style = MaterialTheme.typography.titleLarge)
                }
            }
        ) { padding ->
            ConnectScreen(
                state = state,
                permissionsGranted = granted,
                onRequestPermissions = requestPermissions,
                onStart = startService,
                onStop = stopService,
                modifier = Modifier.padding(padding),
            )
        }
        return
    }

    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val tabs = listOf(
        Triple("Keyboard", Icons.Default.Keyboard, 0),
        Triple("Touchpad", Icons.Default.Mouse, 1),
        Triple("Shortcuts", Icons.Default.Apps, 2),
    )

    // Small navigator: Bluetooth icon, tinted by connection state.
    val connectedColor = Color(0xFF2E7D32)
    val navigator: @Composable () -> Unit = {
        IconButton(onClick = { showConnect = true }) {
            Icon(
                Icons.Default.Bluetooth,
                contentDescription = "Connect",
                tint = when {
                    state.hostName != null -> connectedColor
                    state.registered -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }

    Scaffold(
        bottomBar = {
            if (!landscape) NavigationBar {
                tabs.forEach { (label, icon, i) ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = { Icon(icon, null) }, label = { Text(label) },
                    )
                }
            }
        }
    ) { padding ->
        Row(Modifier.padding(padding).fillMaxSize()) {
            if (landscape) NavigationRail(header = { navigator() }) {
                tabs.forEach { (label, icon, i) ->
                    NavigationRailItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = { Icon(icon, null) }, label = { Text(label) },
                    )
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                if (!landscape) Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Bridge_BT", style = MaterialTheme.typography.titleMedium)
                        Text(
                            state.hostName?.let { "Connected to $it" } ?: "Not connected",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    navigator()
                }
                when (tab) {
                    0 -> KeyboardScreen(Modifier.weight(1f))
                    1 -> TouchpadScreen(Modifier.weight(1f))
                    else -> ShortcutsScreen(Modifier.weight(1f))
                }
            }
        }
    }
}
