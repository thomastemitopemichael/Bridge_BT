package com.mikedev.bridgebt

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikedev.bridgebt.hid.HidBridge
import com.mikedev.bridgebt.hid.HidService
import com.mikedev.bridgebt.ui.BridgeTheme
import com.mikedev.bridgebt.ui.ConnectScreen
import com.mikedev.bridgebt.ui.KeyboardScreen
import com.mikedev.bridgebt.ui.SettingsScreen
import com.mikedev.bridgebt.ui.ShortcutsScreen
import com.mikedev.bridgebt.ui.TouchpadScreen

class MainActivity : ComponentActivity() {
    private val launchTarget = mutableStateOf<String?>(null)
    private val sharedText = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = AppSettings.get(this)
        AppShortcuts.publish(this)
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            BridgeTheme(settings) {
                FullScreenEffect(settings.fullScreen)
                App(
                    target = launchTarget.value,
                    onTargetHandled = { launchTarget.value = null },
                    sharedText = sharedText.value,
                    onSharedHandled = { sharedText.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i == null) return
        when (i.action) {
            Intent.ACTION_SEND ->
                if (i.type?.startsWith("text/") == true) {
                    sharedText.value = i.getStringExtra(Intent.EXTRA_TEXT)
                }
            Intent.ACTION_VIEW -> launchTarget.value = i.getStringExtra("target")
        }
    }
}

@Composable
private fun FullScreenEffect(full: Boolean) {
    val view = LocalView.current
    LaunchedEffect(full) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        val c = WindowCompat.getInsetsController(window, view)
        if (full) {
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            c.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

private fun hasBluetoothPermissions(ctx: Context): Boolean {
    if (Build.VERSION.SDK_INT < 31) return true
    return listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
        .all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
}

private const val SCREEN_MAIN = 0
private const val SCREEN_CONNECT = 1
private const val SCREEN_SETTINGS = 2

@Composable
fun App(
    target: String?,
    onTargetHandled: () -> Unit,
    sharedText: String?,
    onSharedHandled: () -> Unit,
) {
    val ctx = LocalContext.current
    val state by HidBridge.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    var screen by rememberSaveable { mutableStateOf(SCREEN_MAIN) }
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
    val restartService: () -> Unit = {
        ctx.stopService(Intent(ctx, HidService::class.java))
        ContextCompat.startForegroundService(ctx, Intent(ctx, HidService::class.java))
    }

    // Launcher-icon shortcuts and deep links.
    LaunchedEffect(target) {
        when (target) {
            "keyboard" -> { tab = 0; screen = SCREEN_MAIN }
            "touchpad" -> { tab = 1; screen = SCREEN_MAIN }
            "shortcuts" -> { tab = 2; screen = SCREEN_MAIN }
            "connect" -> screen = SCREEN_CONNECT
            "settings" -> screen = SCREEN_SETTINGS
        }
        if (target != null) onTargetHandled()
    }

    BackHandler(enabled = screen != SCREEN_MAIN) { screen = SCREEN_MAIN }

    // Text shared from another app: offer to type it on the connected computer.
    if (sharedText != null) {
        val connected = state.hostName != null
        AlertDialog(
            onDismissRequest = onSharedHandled,
            title = { Text("Send text to computer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(sharedText.take(300), maxLines = 6)
                    if (!connected) {
                        Text(
                            "Waiting for device connection to send text",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = connected,
                    onClick = { HidBridge.typeText(sharedText); onSharedHandled() },
                ) { Text("Send") }
            },
            dismissButton = { TextButton(onClick = onSharedHandled) { Text("Cancel") } },
        )
    }

    if (screen != SCREEN_MAIN) {
        // Connect and Settings are separate screens, reached from icons on the main screen.
        Scaffold(
            topBar = {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { screen = SCREEN_MAIN }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        if (screen == SCREEN_CONNECT) "Connect" else "Settings",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
        ) { padding ->
            if (screen == SCREEN_CONNECT) {
                ConnectScreen(
                    state = state,
                    permissionsGranted = granted,
                    onRequestPermissions = requestPermissions,
                    onStart = startService,
                    onStop = stopService,
                    onRestartService = restartService,
                    modifier = Modifier.padding(padding),
                )
            } else {
                SettingsScreen(Modifier.padding(padding))
            }
        }
        return
    }

    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val tabs = listOf(
        Triple("Keyboard", Icons.Default.Keyboard, 0),
        Triple("Touchpad", Icons.Default.Mouse, 1),
        Triple("Shortcuts", Icons.Default.Apps, 2),
    )

    // Top-corner actions: Settings and the Bluetooth "navigator" (tinted by connection state).
    val connectedColor = Color(0xFF2E7D32)
    val actions: @Composable () -> Unit = {
        IconButton(onClick = { screen = SCREEN_SETTINGS }) {
            Icon(Icons.Default.Settings, contentDescription = "Settings")
        }
        IconButton(onClick = { screen = SCREEN_CONNECT }) {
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
            if (landscape) NavigationRail(header = { actions() }) {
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
                    Row { actions() }
                }
                when (tab) {
                    0 -> KeyboardScreen(Modifier.weight(1f))
                    1 -> TouchpadScreen(Modifier.weight(1f), onOpenSettings = { screen = SCREEN_SETTINGS })
                    else -> ShortcutsScreen(Modifier.weight(1f))
                }
            }
        }
    }
}
