package com.mikedev.bridgebt.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikedev.bridgebt.hid.HidBridge
import com.mikedev.bridgebt.hid.Keys
import com.mikedev.bridgebt.hid.Mod

private const val MODE_FULL = 0
private const val MODE_PHONE = 1
private const val MODE_TEXT = 2

/** Keyboard tab: full PC keyboard, the phone's own keyboard, or a compose-and-send text field. */
@Composable
fun KeyboardScreen(modifier: Modifier = Modifier) {
    val settings = LocalSettings.current
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val clipboard = LocalClipboardManager.current
    var mode by rememberSaveable { mutableStateOf(if (settings.showKeyboardOnStart) MODE_PHONE else MODE_FULL) }

    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val text = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (r.resultCode == Activity.RESULT_OK && !text.isNullOrEmpty()) HidBridge.typeText(text)
    }

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ModeButton(mode == MODE_FULL, Icons.Default.Keyboard, "Full keyboard") { mode = MODE_FULL }
                ModeButton(mode == MODE_PHONE, Icons.Default.PhoneAndroid, "Phone keyboard") { mode = MODE_PHONE }
                ModeButton(mode == MODE_TEXT, Icons.Default.TextFields, "Text field") { mode = MODE_TEXT }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                SmallIcon(Icons.Default.ContentPaste, "Paste clipboard text") {
                    val t = clipboard.getText()?.text
                    if (!t.isNullOrEmpty()) HidBridge.typeText(t)
                }
                SmallIcon(Icons.Default.Mic, "Voice typing") {
                    try {
                        speech.launch(
                            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                )
                        )
                    } catch (e: ActivityNotFoundException) {
                        Toast.makeText(ctx, "No speech recognition app found", Toast.LENGTH_SHORT).show()
                    }
                }
                SmallIcon(Icons.Default.ScreenRotation, "Rotate") {
                    val landscape = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    activity?.requestedOrientation =
                        if (landscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                }
                SmallIcon(
                    if (settings.fullScreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                    "Full screen",
                ) { settings.fullScreen = !settings.fullScreen }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            when (mode) {
                MODE_PHONE -> PhoneKeyboardPane(Modifier.fillMaxSize())
                MODE_TEXT -> TextInputPane(Modifier.fillMaxSize())
                else -> FullKeyboardPane(maxHeight)
            }
        }
    }
}

/**
 * Full keyboard with the pinned-shortcut bar on top. In portrait the keyboard keeps its natural
 * height and the spare space above it becomes a mouse area; in landscape the keyboard simply
 * takes whatever is left under the bar.
 */
@Composable
private fun FullKeyboardPane(availableHeight: Dp) {
    val portrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    Column(Modifier.fillMaxSize()) {
        if (portrait) {
            // Six key rows (the function row is 0.8 tall) plus gaps and padding.
            val keyboardHeight = BridgeStyle.KeyHeight * 5.8f + BridgeStyle.KeyGap * 5 +
                BridgeStyle.KeyboardPadding * 2
            val spare = availableHeight - keyboardHeight - QuickBarHeight
            if (spare >= 120.dp) {
                MouseArea(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp))
            } else {
                Spacer(Modifier.weight(1f))
            }
            QuickShortcutBar()
            QwertyKeyboard(Modifier.height(keyboardHeight))
        } else {
            QuickShortcutBar()
            QwertyKeyboard(Modifier.weight(1f))
        }
    }
}

@Composable
private fun ModeButton(selected: Boolean, icon: ImageVector, desc: String, onClick: () -> Unit) {
    IconToggleButton(checked = selected, onCheckedChange = { onClick() }, modifier = Modifier.size(40.dp)) {
        Icon(
            icon, desc,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SmallIcon(icon: ImageVector, desc: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) { Icon(icon, desc) }
}

// ---- Text field mode: compose, then send. Includes password mode. ----

@Composable
private fun TextInputPane(modifier: Modifier = Modifier) {
    var text by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf(false) }
    var reveal by remember { mutableStateOf(false) }
    val state by HidBridge.state.collectAsStateWithLifecycle()
    val connected = state.hostName != null

    fun send(withEnter: Boolean) {
        if (text.isEmpty()) return
        HidBridge.typeText(text)
        if (withEnter) HidBridge.pressKey(0, Keys.named.getValue("Enter"))
        if (password) text = ""
    }

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(if (password) "Password" else "Enter text and press send") },
            modifier = Modifier.fillMaxWidth(),
            minLines = if (password) 1 else 3,
            singleLine = password,
            visualTransformation = if (password && !reveal) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (password) KeyboardType.Password else KeyboardType.Text
            ),
            trailingIcon = {
                if (password) {
                    IconButton(onClick = { reveal = !reveal }) {
                        Icon(
                            if (reveal) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Show password",
                        )
                    }
                }
            },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Password mode", Modifier.weight(1f))
            Switch(checked = password, onCheckedChange = { password = it; reveal = false })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { send(false) }, enabled = text.isNotEmpty() && connected) { Text("Send") }
            OutlinedButton(onClick = { send(true) }, enabled = text.isNotEmpty() && connected) {
                Text("Send + Enter")
            }
            TextButton(onClick = { text = "" }, enabled = text.isNotEmpty()) { Text("Clear") }
        }
        if (!connected) {
            Text(
                "Waiting for device connection to send text",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

// ---- Phone keyboard mode: type on the phone's own keyboard, keys go straight to the computer. ----

// Invisible sentinel so the soft keyboard always has something to "backspace".
private const val SENTINEL = "​"

@Composable
private fun PhoneKeyboardPane(modifier: Modifier = Modifier) {
    var ctrl by remember { mutableStateOf(false) }
    var shift by remember { mutableStateOf(false) }
    var alt by remember { mutableStateOf(false) }
    var gui by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(SENTINEL) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
            keyboard?.show()
        } catch (e: IllegalStateException) {
        }
    }

    fun mods(): Int =
        (if (ctrl) Mod.CTRL else 0) or (if (shift) Mod.SHIFT else 0) or
            (if (alt) Mod.ALT else 0) or (if (gui) Mod.GUI else 0)

    fun clearMods() {
        ctrl = false; shift = false; alt = false; gui = false
    }

    fun sendKey(name: String) {
        val usage = Keys.named[name] ?: return
        HidBridge.pressKey(mods(), usage)
        clearMods()
    }

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = field,
            onValueChange = { new ->
                if (new.isEmpty()) {
                    sendKey("Backspace")
                } else {
                    val typed = new.replace(SENTINEL, "")
                    if (typed.isNotEmpty()) {
                        HidBridge.typeText(typed, mods())
                        clearMods()
                    }
                }
                field = SENTINEL
            },
            label = { Text("Type here") },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { sendKey("Enter") }),
        )

        Text("Modifiers (apply to the next key)", style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = ctrl, onClick = { ctrl = !ctrl }, label = { Text("Ctrl") })
            FilterChip(selected = shift, onClick = { shift = !shift }, label = { Text("Shift") })
            FilterChip(selected = alt, onClick = { alt = !alt }, label = { Text("Alt") })
            FilterChip(selected = gui, onClick = { gui = !gui }, label = { Text("Win/Cmd") })
        }

        KeyRow(listOf("Esc", "Tab", "Enter", "Backspace"), ::sendKey)
        KeyRow(listOf("Insert", "Delete", "Home", "End"), ::sendKey)
        KeyRow(listOf("PgUp", "PgDn", "PrtSc", "Menu"), ::sendKey)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            KeyButton("Up", Modifier.weight(0.34f), ::sendKey)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeyButton("Left", Modifier.weight(1f), ::sendKey)
            KeyButton("Down", Modifier.weight(1f), ::sendKey)
            KeyButton("Right", Modifier.weight(1f), ::sendKey)
        }

        Text("Function keys", style = MaterialTheme.typography.labelMedium)
        for (row in (1..12).map { "F$it" }.chunked(4)) KeyRow(row, ::sendKey)
    }
}

@Composable
private fun KeyRow(names: List<String>, onKey: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        names.forEach { KeyButton(it, Modifier.weight(1f), onKey) }
    }
}

@Composable
private fun KeyButton(name: String, modifier: Modifier, onKey: (String) -> Unit) {
    FilledTonalButton(
        onClick = { onKey(name) },
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
    ) { Text(name, maxLines = 1, style = MaterialTheme.typography.labelMedium) }
}
