package com.mikedev.bridgebt.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.ImeAction
import com.mikedev.bridgebt.hid.HidBridge
import com.mikedev.bridgebt.hid.Keys
import com.mikedev.bridgebt.hid.Mod

// Invisible sentinel so the soft keyboard always has something to "backspace".
private const val SENTINEL = "​"

@Composable
private fun PhoneKeyboardPane(modifier: Modifier = Modifier) {
    var ctrl by remember { mutableStateOf(false) }
    var shift by remember { mutableStateOf(false) }
    var alt by remember { mutableStateOf(false) }
    var gui by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(SENTINEL) }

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
            label = { Text("Tap here and type") },
            modifier = Modifier.fillMaxWidth(),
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

        // Arrow cluster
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

/** Keyboard tab: full QWERTY by default, or the phone's own keyboard via a text field. */
@Composable
fun KeyboardScreen(modifier: Modifier = Modifier) {
    var phoneMode by remember { mutableStateOf(false) }
    val activity = LocalContext.current as? Activity

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !phoneMode, onClick = { phoneMode = false }, label = { Text("Full keys") })
                FilterChip(selected = phoneMode, onClick = { phoneMode = true }, label = { Text("Phone kbd") })
            }
            IconButton(onClick = {
                val landscape = activity?.resources?.configuration?.orientation ==
                    android.content.res.Configuration.ORIENTATION_LANDSCAPE
                activity?.requestedOrientation =
                    if (landscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }) { Icon(Icons.Default.ScreenRotation, contentDescription = "Rotate") }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (phoneMode) PhoneKeyboardPane(Modifier.fillMaxSize()) else QwertyKeyboard()
        }
    }
}
