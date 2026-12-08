package com.mikedev.bridgebt

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import com.mikedev.bridgebt.hid.HidBridge
import com.mikedev.bridgebt.hid.Keys
import com.mikedev.bridgebt.hid.Mod
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * A user-editable shortcut. Either a key combo (mods + key), a media key,
 * or - when [text] is not empty - a snippet of text to type.
 */
@Serializable
data class Shortcut(
    val id: String,
    val label: String,
    val mods: Int = 0,
    val key: String = "",
    val text: String = "",
) {
    fun describe(): String {
        if (text.isNotEmpty()) return "Types \"" + text.take(24) + (if (text.length > 24) "…" else "") + "\""
        val parts = buildList {
            if (mods and Mod.CTRL != 0) add("Ctrl")
            if (mods and Mod.SHIFT != 0) add("Shift")
            if (mods and Mod.ALT != 0) add("Alt")
            if (mods and Mod.GUI != 0) add("Win/Cmd")
            if (key.isNotEmpty()) add(key)
        }
        return parts.joinToString(" + ").ifEmpty { "Not set" }
    }

    fun run() {
        when {
            text.isNotEmpty() -> HidBridge.typeText(text)
            key in Keys.consumer -> HidBridge.pressConsumer(Keys.consumer.getValue(key))
            key in Keys.named -> HidBridge.pressKey(mods, Keys.named.getValue(key))
        }
    }

    companion object {
        fun blank() = Shortcut(id = UUID.randomUUID().toString(), label = "")
    }
}

object DefaultShortcuts {
    private fun s(label: String, mods: Int, key: String) =
        Shortcut(UUID.randomUUID().toString(), label, mods, key)

    fun create(): List<Shortcut> = listOf(
        s("Copy", Mod.CTRL, "C"),
        s("Paste", Mod.CTRL, "V"),
        s("Cut", Mod.CTRL, "X"),
        s("Undo", Mod.CTRL, "Z"),
        s("Redo", Mod.CTRL or Mod.SHIFT, "Z"),
        s("Select all", Mod.CTRL, "A"),
        s("Save", Mod.CTRL, "S"),
        s("Find", Mod.CTRL, "F"),
        s("New tab", Mod.CTRL, "T"),
        s("Close tab", Mod.CTRL, "W"),
        s("Switch app", Mod.ALT, "Tab"),
        s("Close window", Mod.ALT, "F4"),
        s("Show desktop", Mod.GUI, "D"),
        s("Lock screen", Mod.GUI, "L"),
        s("Screenshot", Mod.GUI or Mod.SHIFT, "S"),
        s("Task manager", Mod.CTRL or Mod.SHIFT, "Esc"),
        s("Play / Pause", 0, "Play/Pause"),
        s("Next track", 0, "Next Track"),
        s("Previous track", 0, "Prev Track"),
        s("Volume up", 0, "Volume Up"),
        s("Volume down", 0, "Volume Down"),
        s("Mute", 0, "Mute"),
    )
}

class ShortcutStore(context: Context) {
    private val prefs = context.getSharedPreferences("shortcuts", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Shortcut.serializer())

    fun load(): List<Shortcut> {
        val raw = prefs.getString(KEY, null) ?: return DefaultShortcuts.create()
        return try {
            json.decodeFromString(serializer, raw)
        } catch (e: Exception) {
            DefaultShortcuts.create()
        }
    }

    fun save(list: List<Shortcut>) {
        prefs.edit().putString(KEY, json.encodeToString(serializer, list)).apply()
    }

    private companion object {
        const val KEY = "list_v1"
    }
}

class ShortcutsViewModel(app: Application) : AndroidViewModel(app) {
    private val store = ShortcutStore(app)
    private val _shortcuts = MutableStateFlow(store.load())
    val shortcuts: StateFlow<List<Shortcut>> = _shortcuts

    private fun commit(list: List<Shortcut>) {
        _shortcuts.value = list
        store.save(list)
    }

    fun upsert(s: Shortcut) {
        val cur = _shortcuts.value
        commit(if (cur.any { it.id == s.id }) cur.map { if (it.id == s.id) s else it } else cur + s)
    }

    fun delete(id: String) = commit(_shortcuts.value.filterNot { it.id == id })

    fun move(id: String, delta: Int) {
        val list = _shortcuts.value.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        list.add(j, list.removeAt(i))
        commit(list)
    }

    fun resetToDefaults() = commit(DefaultShortcuts.create())
}
