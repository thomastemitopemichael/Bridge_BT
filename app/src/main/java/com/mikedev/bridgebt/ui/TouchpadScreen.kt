package com.mikedev.bridgebt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import com.mikedev.bridgebt.hid.HidBridge
import kotlin.math.abs

@Composable
fun TouchpadScreen(modifier: Modifier = Modifier) {
    var sensitivity by remember { mutableFloatStateOf(1.8f) }
    var natural by remember { mutableStateOf(true) }
    val sens by rememberUpdatedState(sensitivity)
    val naturalNow by rememberUpdatedState(natural)

    Column(modifier = modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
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
                                    accX += dx * sens
                                    accY += dy * sens
                                    val ix = accX.toInt()
                                    val iy = accY.toInt()
                                    if (ix != 0 || iy != 0) {
                                        HidBridge.mouseMove(ix, iy)
                                        accX -= ix
                                        accY -= iy
                                    }
                                } else if (pressed.size >= 2) {
                                    scrollAcc += (if (naturalNow) dy else -dy) * 0.06f
                                    val steps = scrollAcc.toInt()
                                    if (steps != 0) {
                                        HidBridge.mouseScroll(steps)
                                        scrollAcc -= steps
                                    }
                                }
                            }
                            event.changes.forEach { lastTime = it.uptimeMillis; it.consume() }
                        } while (event.changes.any { it.pressed })

                        if (lastTime - startTime < 250 && travel < 24f) {
                            when (maxPointers) {
                                1 -> HidBridge.mouseClick(HidBridge.BTN_LEFT)
                                2 -> HidBridge.mouseClick(HidBridge.BTN_RIGHT)
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "Drag to move\nTap = click · Two-finger tap = right click\nTwo-finger drag = scroll",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MouseButton("Left", HidBridge.BTN_LEFT, Modifier.weight(2f))
            MouseButton("Middle", HidBridge.BTN_MIDDLE, Modifier.weight(1f))
            MouseButton("Right", HidBridge.BTN_RIGHT, Modifier.weight(2f))
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Speed", Modifier.padding(end = 8.dp))
            Slider(
                value = sensitivity,
                onValueChange = { sensitivity = it },
                valueRange = 0.5f..4f,
                modifier = Modifier.weight(1f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Natural scrolling", Modifier.weight(1f))
            Switch(checked = natural, onCheckedChange = { natural = it })
        }
    }
}

/** Holds the mouse button down while pressed, so drag-and-drop works. */
@Composable
private fun MouseButton(label: String, mask: Int, modifier: Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .pointerInput(mask) {
                detectTapGestures(onPress = {
                    HidBridge.mouseButton(mask, true)
                    try {
                        awaitRelease()
                    } finally {
                        HidBridge.mouseButton(mask, false)
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}
