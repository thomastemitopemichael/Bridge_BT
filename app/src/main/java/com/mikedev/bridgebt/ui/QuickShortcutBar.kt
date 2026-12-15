package com.mikedev.bridgebt.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mikedev.bridgebt.Shortcut
import com.mikedev.bridgebt.ShortcutsViewModel

internal const val MAX_QUICK_SHORTCUTS = 5
internal val QuickBarHeight = 36.dp

/**
 * Row of up to [MAX_QUICK_SHORTCUTS] user-chosen shortcuts shown above the keyboard.
 * Tap a button to run it; tap the pencil to choose which shortcuts are pinned
 * (or create a new one).
 */
@Composable
internal fun QuickShortcutBar(modifier: Modifier = Modifier, vm: ShortcutsViewModel = viewModel()) {
    val settings = LocalSettings.current
    val ctx = LocalContext.current
    val haptics by rememberUpdatedState(settings.haptics)
    val all by vm.shortcuts.collectAsStateWithLifecycle()

    // Resolve stored ids to live shortcuts (ids of deleted shortcuts drop out).
    val pinned = settings.quickShortcuts.split(",")
        .filter { it.isNotBlank() }
        .mapNotNull { id -> all.firstOrNull { it.id == id } }
        .distinctBy { it.id }
        .take(MAX_QUICK_SHORTCUTS)

    var picking by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf<Shortcut?>(null) }

    fun savePinned(ids: List<String>) {
        settings.quickShortcuts = ids.joinToString(",")
    }

    Row(
        modifier.fillMaxWidth().height(QuickBarHeight).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BridgeStyle.KeyGap + 2.dp),
    ) {
        pinned.forEach { s ->
            FilledTonalButton(
                onClick = {
                    Haptics.tap(ctx, haptics)
                    s.run()
                },
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
            ) {
                Text(
                    s.label.ifEmpty { s.describe() },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        if (pinned.isEmpty()) {
            Text(
                "Tap the pencil to pin up to $MAX_QUICK_SHORTCUTS shortcuts here",
                modifier = Modifier.weight(1f).padding(start = 6.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { picking = true }, modifier = Modifier.size(QuickBarHeight)) {
            Icon(Icons.Default.Edit, "Choose quick shortcuts")
        }
    }

    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Quick shortcuts (max $MAX_QUICK_SHORTCUTS)") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    all.forEach { s ->
                        val checked = pinned.any { it.id == s.id }
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                val ids = pinned.map { it.id }
                                when {
                                    checked -> savePinned(ids - s.id)
                                    ids.size >= MAX_QUICK_SHORTCUTS ->
                                        Toast.makeText(ctx, "Maximum $MAX_QUICK_SHORTCUTS shortcuts", Toast.LENGTH_SHORT).show()
                                    else -> savePinned(ids + s.id)
                                }
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                            Column {
                                Text(s.label.ifEmpty { "(unnamed)" }, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    s.describe(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = false }) { Text("Done") } },
            dismissButton = {
                TextButton(onClick = { creating = Shortcut.blank() }) { Text("New shortcut…") }
            },
        )
    }

    creating?.let { fresh ->
        ShortcutDialog(
            initial = fresh,
            exists = false,
            onSave = { saved ->
                vm.upsert(saved)
                val ids = pinned.map { it.id }
                if (ids.size < MAX_QUICK_SHORTCUTS) savePinned(ids + saved.id)
                creating = null
            },
            onDelete = {},
            onMove = {},
            onDismiss = { creating = null },
        )
    }
}
