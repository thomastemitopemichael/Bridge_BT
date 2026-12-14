package com.mikedev.bridgebt.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mikedev.bridgebt.hid.HidBridge
import com.mikedev.bridgebt.hid.Keys
import com.mikedev.bridgebt.hid.Mod

enum class KeyKind { CHAR, ACTION, MODIFIER, FUNCTION }

/** One physical key. [shifted] is the label/char produced with Shift held (for the legend). */
private class KeyDef(
    val label: String,
    val usage: Int,
    val weight: Float = 1f,
    val kind: KeyKind = KeyKind.CHAR,
    val shifted: String? = null,
    val mod: Int = 0, // non-zero => modifier key (HID modifier bit)
)

private fun named(name: String, weight: Float = 1f, kind: KeyKind = KeyKind.FUNCTION, label: String = name) =
    KeyDef(label, Keys.named.getValue(name), weight, kind)

private fun ch(label: String, shifted: String? = null, weight: Float = 1f) =
    KeyDef(label, Keys.named.getValue(label.uppercase()), weight, KeyKind.CHAR, shifted)

private fun modKey(label: String, mod: Int, weight: Float) =
    KeyDef(label, 0, weight, KeyKind.MODIFIER, mod = mod)

private val rowFn = listOf(named("Esc")) + (1..12).map { named("F$it") } + named("Delete", label = "Del")

private val rowNum = listOf(
    ch("`", "~"), ch("1", "!"), ch("2", "@"), ch("3", "#"), ch("4", "$"), ch("5", "%"),
    ch("6", "^"), ch("7", "&"), ch("8", "*"), ch("9", "("), ch("0", ")"), ch("-", "_"), ch("=", "+"),
    named("Backspace", 2f, KeyKind.ACTION, "⌫"),
)
private val rowQ = listOf(named("Tab", 1.5f, label = "Tab")) +
    "qwertyuiop".map { ch(it.toString()) } +
    listOf(ch("[", "{"), ch("]", "}"), ch("\\", "|", 1.5f))
private val rowA = listOf(named("CapsLock", 1.8f, label = "Caps")) +
    "asdfghjkl".map { ch(it.toString()) } +
    listOf(ch(";", ":"), ch("'", "\""), named("Enter", 2.2f, KeyKind.ACTION, "Enter ⏎"))
private val rowZ = listOf(modKey("Shift", Mod.SHIFT, 2.3f)) +
    "zxcvbnm".map { ch(it.toString()) } +
    listOf(ch(",", "<"), ch(".", ">"), ch("/", "?"), modKey("Shift", Mod.SHIFT, 2.7f))
private val rowSpace = listOf(
    modKey("Ctrl", Mod.CTRL, 1.4f), modKey("Win", Mod.GUI, 1.2f), modKey("Alt", Mod.ALT, 1.2f),
    named("Space", 6f, KeyKind.CHAR, " "),
    modKey("Alt", Mod.ALT, 1.2f), modKey("Ctrl", Mod.CTRL, 1.4f),
    named("Left", 1f, label = "◀"), named("Up", 1f, label = "▲"),
    named("Down", 1f, label = "▼"), named("Right", 1f, label = "▶"),
)
private val rowNav = listOf(
    named("Insert", label = "Ins"), named("Home"), named("PgUp"), named("PgDn"), named("End"),
    named("PrtSc"), named("ScrollLock", label = "ScrLk"), named("Pause"), named("Menu"),
)

private enum class Latch { OFF, ONCE, LOCKED }

/**
 * Full-size QWERTY keyboard.
 *  - Normal keys: key-down on touch, key-up on release (host does auto-repeat, multi-touch works).
 *  - Modifiers (Shift/Ctrl/Alt/Win): tap = applies to the next key, long-press = lock, tap again = off.
 *  - Win: long-press sends Win alone (Start menu / Spotlight-style launch).
 */
@Composable
fun QwertyKeyboard(modifier: Modifier = Modifier, showNavRow: Boolean = true) {
    // One latch per HID modifier bit; both Shift keys share state, etc.
    var shift by remember { mutableStateOf(Latch.OFF) }
    var ctrl by remember { mutableStateOf(Latch.OFF) }
    var alt by remember { mutableStateOf(Latch.OFF) }
    var gui by remember { mutableStateOf(Latch.OFF) }

    fun latchOf(mod: Int) = when (mod) {
        Mod.SHIFT -> shift; Mod.CTRL -> ctrl; Mod.ALT -> alt; else -> gui
    }
    fun setLatch(mod: Int, v: Latch) {
        when (mod) { Mod.SHIFT -> shift = v; Mod.CTRL -> ctrl = v; Mod.ALT -> alt = v; else -> gui = v }
    }
    fun mods(): Int =
        (if (shift != Latch.OFF) Mod.SHIFT else 0) or (if (ctrl != Latch.OFF) Mod.CTRL else 0) or
            (if (alt != Latch.OFF) Mod.ALT else 0) or (if (gui != Latch.OFF) Mod.GUI else 0)
    fun consumeOneShots() {
        if (shift == Latch.ONCE) shift = Latch.OFF
        if (ctrl == Latch.ONCE) ctrl = Latch.OFF
        if (alt == Latch.ONCE) alt = Latch.OFF
        if (gui == Latch.ONCE) gui = Latch.OFF
    }

    val view = LocalView.current
    val modsState by rememberUpdatedState(mods())

    // Never leave a key stuck down on the host if we leave the screen mid-press.
    DisposableEffect(Unit) { onDispose { HidBridge.releaseAll() } }

    val shiftOn = shift != Latch.OFF
    val rows = buildList {
        add(rowFn); add(rowNum); add(rowQ); add(rowA); add(rowZ); add(rowSpace)
        if (showNavRow) add(rowNav)
    }

    BoxWithConstraints(modifier.fillMaxSize().padding(BridgeStyle.KeyboardPadding)) {
        val gap = BridgeStyle.KeyGap
        // Shrink keys to fit short (landscape) screens: split available height across rows.
        val rowH = ((maxHeight - gap * (rows.size - 1)) / rows.size).coerceAtMost(BridgeStyle.KeyHeight)

        Column(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            rows.forEachIndexed { idx, row ->
                val isFnRow = idx == 0
                Row(
                    Modifier.fillMaxWidth().height(if (isFnRow) rowH * 0.8f else rowH),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    row.forEach { k ->
                        val active = k.mod != 0 && latchOf(k.mod) != Latch.OFF
                        val label = when {
                            k.mod != 0 && latchOf(k.mod) == Latch.LOCKED -> k.label + " ⚿"
                            k.kind == KeyKind.CHAR && k.label.length == 1 && k.label[0].isLetter() ->
                                if (shiftOn) k.label.uppercase() else k.label
                            k.kind == KeyKind.CHAR && shiftOn && k.shifted != null -> k.shifted
                            else -> k.label
                        }
                        KeyCap(
                            label = label,
                            hint = if (!shiftOn) k.shifted else null,
                            kind = k.kind,
                            active = active,
                            modifier = Modifier.weight(k.weight),
                            small = isFnRow || showNavRow && idx == rows.lastIndex,
                            onDown = {
                                if (k.mod == 0) {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    HidBridge.keyDown(k.usage, modsState)
                                }
                            },
                            onUp = {
                                if (k.mod == 0) {
                                    HidBridge.keyUp(k.usage)
                                    consumeOneShots()
                                }
                            },
                            onTap = {
                                // Modifier keys only.
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                setLatch(k.mod, if (latchOf(k.mod) == Latch.OFF) Latch.ONCE else Latch.OFF)
                            },
                            onLongPress = {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                if (k.mod == Mod.GUI) {
                                    // Win alone: tap the modifier by itself.
                                    HidBridge.pressKey(Mod.GUI, 0)
                                    consumeOneShots()
                                } else {
                                    setLatch(k.mod, Latch.LOCKED)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.KeyCap(
    label: String,
    hint: String?,
    kind: KeyKind,
    active: Boolean,
    modifier: Modifier,
    small: Boolean,
    onDown: () -> Unit,
    onUp: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val isMod = kind == KeyKind.MODIFIER
    val down by rememberUpdatedState(onDown)
    val up by rememberUpdatedState(onUp)
    val tap by rememberUpdatedState(onTap)
    val long by rememberUpdatedState(onLongPress)

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(BridgeStyle.KeyRadius))
            .background(BridgeStyle.keyColor(kind, pressed, active))
            .pointerInput(isMod) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        if (!isMod) down()
                        tryAwaitRelease()
                        pressed = false
                        if (!isMod) up()
                    },
                    onTap = { if (isMod) tap() },
                    onLongPress = { if (isMod) long() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (hint != null && !small) {
            Text(
                hint,
                fontSize = 9.sp,
                color = BridgeStyle.keyContentColor(kind, active).copy(alpha = 0.55f),
                modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 1.dp),
            )
        }
        Text(
            label,
            fontSize = if (small) 11.sp else BridgeStyle.KeyLabelSp.sp,
            color = BridgeStyle.keyContentColor(kind, active),
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
        )
    }
}
