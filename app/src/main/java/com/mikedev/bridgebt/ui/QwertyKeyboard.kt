package com.mikedev.bridgebt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mikedev.bridgebt.hid.HidBridge
import com.mikedev.bridgebt.hid.Keys
import com.mikedev.bridgebt.hid.Mod

enum class KeyKind { CHAR, ACTION, MODIFIER, FUNCTION }

/** One physical key. [shifted] is the legend produced with Shift held. */
private class KeyDef(
    val label: String,
    val usage: Int,
    val weight: Float = 1f,
    val kind: KeyKind = KeyKind.CHAR,
    val shifted: String? = null,
    val mod: Int = 0,      // non-zero => modifier key (HID modifier bit)
    val textSp: Int = 14,
)

private fun k(label: String, shifted: String? = null, w: Float = 1f) =
    KeyDef(label, Keys.named.getValue(label.uppercase()), w, KeyKind.CHAR, shifted)

private fun raw(label: String, usage: Int, shifted: String?, w: Float = 1f) =
    KeyDef(label, usage, w, KeyKind.CHAR, shifted)

private fun fn(name: String, label: String = name, w: Float = 1f, sp: Int = 12, kind: KeyKind = KeyKind.FUNCTION) =
    KeyDef(label, Keys.named.getValue(name), w, kind, textSp = sp)

private fun md(label: String, mod: Int, w: Float = 1f) =
    KeyDef(label, 0, w, KeyKind.MODIFIER, mod = mod, textSp = 10)

private fun letters(s: String) = s.map { k(it.toString()) }

// ---- Layout (matches the reference app: 6 rows, no nav cluster) ----

private val rowFn: List<KeyDef> =
    listOf(fn("Esc", sp = 11)) + (1..12).map { fn("F$it", sp = 11) } + fn("Delete", "Del", sp = 11)

private val rowNum: List<KeyDef> = listOf(
    k("`", "~"), k("1", "!"), k("2", "@"), k("3", "#"), k("4", "$"), k("5", "%"),
    k("6", "^"), k("7", "&"), k("8", "*"), k("9", "("), k("0", ")"), k("-", "_"), k("=", "+"),
    fn("Backspace", "←", 1.7f, 16, KeyKind.ACTION),
)

private val rowQ: List<KeyDef> =
    listOf(fn("Tab", w = 1.5f)) + letters("qwertyuiop") +
        listOf(k("[", "{"), k("]", "}"), raw("\\", 49, "|"))

private val rowA: List<KeyDef> =
    listOf(fn("CapsLock", "Caps", 1.7f)) + letters("asdfghjkl") +
        listOf(k(";", ":"), k("'", "\""), raw("#", 50, "~"))

private val rowZ: List<KeyDef> =
    listOf(md("Shift", Mod.SHIFT, 1.7f), raw("\\", 100, "|")) + letters("zxcvbnm") +
        listOf(fn("Up", "↑", 1f, 16), k(",", "<"), k(".", ">"), k("/", "?"), md("Shift", Mod.SHIFT, 1.2f))

private val rowSpace: List<KeyDef> = listOf(
    md("Ctrl", Mod.CTRL), md("Win", Mod.GUI), md("Alt", Mod.ALT),
    KeyDef(" ", Keys.named.getValue("Space"), 3.5f, KeyKind.CHAR),
    md("Alt Gr", Mod.ALTGR),
    fn("Left", "←", 1f, 16), fn("Down", "↓", 1f, 16), fn("Right", "→", 1f, 16),
    fn("Enter", "Enter", 2.5f, 12, KeyKind.ACTION),
)

private val allRows = listOf(rowFn, rowNum, rowQ, rowA, rowZ, rowSpace)

private enum class Latch { OFF, ONCE, LOCKED }

/**
 * Full PC keyboard.
 *  - Normal keys: key-down on touch, key-up on release (host does auto-repeat, multi-touch works).
 *  - Shift/Ctrl/Alt/Alt Gr/Win: tap = next key only, long-press = lock, tap again = off.
 *  - Win: long-press sends Win alone (Start menu).
 */
@Composable
fun QwertyKeyboard(modifier: Modifier = Modifier) {
    val settings = LocalSettings.current
    val ctx = LocalContext.current
    val hapticsOn by rememberUpdatedState(settings.haptics)
    val latches = remember { mutableStateMapOf<Int, Latch>() }

    fun latchOf(m: Int): Latch = latches[m] ?: Latch.OFF
    fun mods(): Int {
        var r = 0
        for ((m, l) in latches) if (l != Latch.OFF) r = r or m
        return r
    }
    fun consumeOneShots() {
        val once = latches.filterValues { it == Latch.ONCE }.keys.toList()
        once.forEach { latches.remove(it) }
    }

    // Never leave a key stuck down on the host if we leave the screen mid-press.
    DisposableEffect(Unit) { onDispose { HidBridge.releaseAll() } }

    val shiftOn = latchOf(Mod.SHIFT) != Latch.OFF

    BoxWithConstraints(modifier.fillMaxSize().padding(BridgeStyle.KeyboardPadding)) {
        val gap = BridgeStyle.KeyGap
        val rowH = ((maxHeight - gap * (allRows.size - 1)) / allRows.size).coerceAtMost(BridgeStyle.KeyHeight)

        Column(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            allRows.forEachIndexed { idx, row ->
                Row(
                    Modifier.fillMaxWidth().height(if (idx == 0) rowH * 0.8f else rowH),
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
                            hint = if (!shiftOn && idx != 0) k.shifted else null,
                            kind = k.kind,
                            active = active,
                            textSp = k.textSp,
                            modifier = Modifier.weight(k.weight),
                            onDown = {
                                if (k.mod == 0) {
                                    Haptics.tap(ctx, hapticsOn)
                                    HidBridge.keyDown(k.usage, mods())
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
                                Haptics.tap(ctx, hapticsOn)
                                latches[k.mod] = if (latchOf(k.mod) == Latch.OFF) Latch.ONCE else Latch.OFF
                            },
                            onLongPress = {
                                Haptics.tap(ctx, hapticsOn, 25)
                                if (k.mod == Mod.GUI) {
                                    // Win alone: tap the modifier by itself.
                                    HidBridge.pressKey(Mod.GUI, 0)
                                    consumeOneShots()
                                } else {
                                    latches[k.mod] = Latch.LOCKED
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
    textSp: Int,
    modifier: Modifier,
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
    val shape = RoundedCornerShape(BridgeStyle.KeyRadius)
    val border = BridgeStyle.border(active)

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(BridgeStyle.keyColor(kind, pressed, active))
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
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
        if (hint != null) {
            Text(
                hint,
                fontSize = 9.sp,
                color = BridgeStyle.keyContentColor(kind, active).copy(alpha = 0.55f),
                modifier = Modifier.align(Alignment.TopStart).padding(start = 3.dp, top = 1.dp),
            )
        }
        Text(
            label,
            fontSize = textSp.sp,
            color = BridgeStyle.keyContentColor(kind, active),
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
        )
    }
}
