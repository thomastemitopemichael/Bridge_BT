package com.mikedev.bridgebt.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mikedev.bridgebt.Shortcut
import com.mikedev.bridgebt.ShortcutsViewModel
import com.mikedev.bridgebt.hid.Keys
import com.mikedev.bridgebt.hid.Mod

@Composable
fun ShortcutsScreen(modifier: Modifier = Modifier, vm: ShortcutsViewModel = viewModel()) {
    val list by vm.shortcuts.collectAsStateWithLifecycle()
    var editMode by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Shortcut?>(null) }

    Column(modifier = modifier.fillMaxWidth().padding(12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Shortcuts", style = MaterialTheme.typography.headlineSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = editMode,
                    onClick = { editMode = !editMode },
                    label = { Text(if (editMode) "Editing" else "Edit") },
                )
                IconButton(onClick = { editing = Shortcut.blank() }) {
                    Icon(Icons.Default.Add, contentDescription = "Add shortcut")
                }
            }
        }
        if (editMode) {
            Text(
                "Tap a shortcut to change it.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(110.dp),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(list, key = { it.id }) { s ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .clickable { if (editMode) editing = s else s.run() },
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.Center) {
                        Text(s.label.ifEmpty { "(unnamed)" }, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text(s.describe(), style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    }
                }
            }
        }

        if (editMode) {
            TextButton(onClick = { vm.resetToDefaults() }) { Text("Reset to defaults") }
        }
    }

    editing?.let { current ->
        ShortcutDialog(
            initial = current,
            exists = list.any { it.id == current.id },
            onSave = { vm.upsert(it); editing = null },
            onDelete = { vm.delete(current.id); editing = null },
            onMove = { delta -> vm.move(current.id, delta) },
            onDismiss = { editing = null },
        )
    }
}

@Composable
internal fun ShortcutDialog(
    initial: Shortcut,
    exists: Boolean,
    onSave: (Shortcut) -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var label by remember { mutableStateOf(initial.label) }
    var mods by remember { mutableStateOf(initial.mods) }
    var key by remember { mutableStateOf(initial.key) }
    var text by remember { mutableStateOf(initial.text) }
    var menuOpen by remember { mutableStateOf(false) }

    fun toggle(bit: Int) {
        mods = mods xor bit
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Edit shortcut" else "New shortcut") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Modifiers", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(mods and Mod.CTRL != 0, { toggle(Mod.CTRL) }, { Text("Ctrl") })
                    FilterChip(mods and Mod.SHIFT != 0, { toggle(Mod.SHIFT) }, { Text("Shift") })
                    FilterChip(mods and Mod.ALT != 0, { toggle(Mod.ALT) }, { Text("Alt") })
                }
                FilterChip(mods and Mod.GUI != 0, { toggle(Mod.GUI) }, { Text("Win / Cmd") })

                Text("Key", style = MaterialTheme.typography.labelMedium)
                Column {
                    OutlinedButton(onClick = { menuOpen = true }) {
                        Text(key.ifEmpty { "Choose key" })
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("None") },
                            onClick = { key = ""; menuOpen = false },
                        )
                        Keys.allNames.forEach { name ->
                            DropdownMenuItem(
                                text = { Text(name) },
                                onClick = { key = name; menuOpen = false },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Or type this text (overrides key)") },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (exists) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onMove(-1) }) { Text("Move earlier") }
                        OutlinedButton(onClick = { onMove(1) }) { Text("Move later") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = label.isNotBlank() && (key.isNotEmpty() || text.isNotEmpty()),
                onClick = { onSave(initial.copy(label = label.trim(), mods = mods, key = key, text = text)) },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (exists) TextButton(onClick = onDelete) { Text("Delete") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
