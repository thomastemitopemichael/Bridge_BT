package com.mikedev.bridgebt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mikedev.bridgebt.AppSettings
import com.mikedev.bridgebt.hid.HidBridge
import kotlin.math.abs

@Composable
fun TouchpadScreen(modifier: Modifier = Modifier, onOpenSettings: () -> Unit = {}) {
    val settings = LocalSettings.current
    val ctx = LocalContext.current
    val speed by rememberUpdatedState(settings.pointerSpeed)
    val scrollSpeed by rememberUpdatedState(settings.scrollSpeed)
    val invert by rememberUpdatedState(settings.invertScroll)
    val tapClicks by rememberUpdatedState(settings.tapClicks)
    val haptics by rememberUpdatedState(settings.haptics)
    val buttons = settings.mouseButtons

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Touchpad", style = MaterialTheme.typography.titleSmall)
            IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, "Mouse settings") }
        }

        if (buttons == AppSettings.MOUSE_BTN_TOP) MouseButtons()

        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val shape = RoundedCornerShape(24.dp)
            val border = BridgeStyle.border()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(BridgeStyle.surfaceFill())
                    .then(if (border != null) Modifier.border(border, shape) else Modifier)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val startTime = down.uptimeMillis
                            var lastTime = startTime
                            var maxPointers = 1
                            var travel = 0f
                            var accX = 0f
                            var accY = 0f
                            var scrollAcc = 0f
                            do {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.size > maxPointers) maxPointers = pressed.size
                                if (pressed.isNotEmpty()) {
                                    var dx = 0f
                                    var dy = 0f
                                    pressed.forEach {
                                        val p = it.positionChange()
                                        dx += p.x
                                        dy += p.y
                                    }
                                    dx /= pressed.size
                                    dy /= pressed.size
                                    travel += abs(dx) + abs(dy)
                                    if (pressed.size == 1 && maxPointers == 1) {
                                        accX += dx * speed
                                        accY += dy * speed
                                        val ix = accX.toInt()
                                        val iy = accY.toInt()
                                        if (ix != 0 || iy != 0) {
                                            HidBridge.mouseMove(ix, iy)
                                            accX -= ix
                                            accY -= iy
                                        }
                                    } else if (pressed.size >= 2) {
                                        scrollAcc += (if (invert) -dy else dy) * 0.06f * scrollSpeed
                                        val steps = scrollAcc.toInt()
                                        if (steps != 0) {
                                            HidBridge.mouseScroll(steps)
                                            scrollAcc -= steps
                                        }
                                    }
                                }
                                event.changes.forEach { lastTime = it.uptimeMillis; it.consume() }
                            } while (event.changes.any { it.pressed })

                            if (tapClicks && lastTime - startTime < 250 && travel < 24f) {
                                when (maxPointers) {
                                    1 -> {
                                        Haptics.tap(ctx, haptics)
                                        HidBridge.mouseClick(HidBridge.BTN_LEFT)
                                    }
                                    2 -> {
                                        Haptics.tap(ctx, haptics)
                                        HidBridge.mouseClick(HidBridge.BTN_RIGHT)
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (tapClicks) "Drag to move\nTap = click · Two-finger tap = right click\nTwo-finger drag = scroll"
                    else "Drag to move\nTwo-finger drag = scroll",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (settings.scrollBar) ScrollStrip(Modifier.width(44.dp).fillMaxHeight(), scrollSpeed, invert)
        }

        if (buttons == AppSettings.MOUSE_BTN_BOTTOM) MouseButtons()
        Box(Modifier.height(4.dp))
    }
}

/** A dedicated vertical strip: drag up/down to scroll. */
@Composable
private fun ScrollStrip(modifier: Modifier, scrollSpeed: Float, invert: Boolean) {
    val acc = remember { FloatArray(1) }
    val speedNow by rememberUpdatedState(scrollSpeed)
    val invertNow by rememberUpdatedState(invert)
    val shape = RoundedCornerShape(16.dp)
    val border = BridgeStyle.border()
    Box(
        modifier = modifier
            .clip(shape)
            .background(BridgeStyle.surfaceFill())
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, dragY ->
                    change.consume()
                    acc[0] += (if (invertNow) -dragY else dragY) * 0.06f * speedNow
                    val steps = acc[0].toInt()
                    if (steps != 0) {
                        HidBridge.mouseScroll(steps)
                        acc[0] = acc[0] - steps.toFloat()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text("▲\n\n⇅\n\n▼", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MouseButtons() {
    Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MouseButton("Left", HidBridge.BTN_LEFT, Modifier.weight(2f))
        MouseButton("Middle", HidBridge.BTN_MIDDLE, Modifier.weight(1f))
        MouseButton("Right", HidBridge.BTN_RIGHT, Modifier.weight(2f))
    }
}

/** Holds the mouse button down while pressed, so drag-and-drop works. */
@Composable
private fun MouseButton(label: String, mask: Int, modifier: Modifier) {
    val settings = LocalSettings.current
    val ctx = LocalContext.current
    val haptics by rememberUpdatedState(settings.haptics)
    var pressed by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val border = BridgeStyle.border()
    val outline = settings.outlineStyle
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(
                when {
                    pressed -> MaterialTheme.colorScheme.primaryContainer
                    outline -> androidx.compose.ui.graphics.Color.Transparent
                    else -> MaterialTheme.colorScheme.secondaryContainer
                }
            )
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .pointerInput(mask) {
                detectTapGestures(onPress = {
                    pressed = true
                    Haptics.tap(ctx, haptics)
                    HidBridge.mouseButton(mask, true)
                    try {
                        awaitRelease()
                    } finally {
                        pressed = false
                        HidBridge.mouseButton(mask, false)
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (outline) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}
