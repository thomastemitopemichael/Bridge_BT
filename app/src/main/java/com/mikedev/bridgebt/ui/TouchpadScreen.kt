package com.mikedev.bridgebt.ui

import android.os.SystemClock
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mikedev.bridgebt.AppSettings
import com.mikedev.bridgebt.hid.HidBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun TouchpadScreen(modifier: Modifier = Modifier, onOpenSettings: () -> Unit = {}) {
    val settings = LocalSettings.current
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
            TouchSurface(Modifier.weight(1f).fillMaxHeight())
            if (settings.scrollBar) ScrollStrip(Modifier.width(44.dp).fillMaxHeight())
        }

        if (buttons == AppSettings.MOUSE_BTN_BOTTOM) MouseButtons()
        Box(Modifier.height(4.dp))
    }
}

/**
 * Compact mouse area (pad + optional scroll strip + buttons) for the free space above the
 * keyboard in portrait. Honours the same mouse settings as the Touchpad tab.
 */
@Composable
internal fun MouseArea(modifier: Modifier = Modifier) {
    val settings = LocalSettings.current
    val buttons = settings.mouseButtons
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (buttons == AppSettings.MOUSE_BTN_TOP) MouseButtons(48.dp)
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TouchSurface(Modifier.weight(1f).fillMaxHeight(), compact = true)
            if (settings.scrollBar) ScrollStrip(Modifier.width(40.dp).fillMaxHeight())
        }
        if (buttons == AppSettings.MOUSE_BTN_BOTTOM) MouseButtons(48.dp)
    }
}

/**
 * Turns finger travel into wheel notches the way a laptop touchpad feels:
 * the content follows the fingers, quick swipes travel farther than slow drags,
 * and a flick keeps coasting after release until it decays (touching stops it).
 * Direction is flipped by the "Invert scroll" setting.
 */
internal class ScrollEngine(private val scope: CoroutineScope) {
    private var acc = 0f
    private var job: Job? = null
    private var velocity = 0f      // px per ms, screen-space, smoothed
    private var lastMove = 0L

    /** A new touch: stop any coasting and start fresh. */
    fun begin() {
        job?.cancel()
        job = null
        acc = 0f
        velocity = 0f
    }

    /** [dy] px moved in [dtMs]; [eventTime] is the pointer event's uptime. */
    fun drag(dy: Float, eventTime: Long, dtMs: Long, speed: Float, invert: Boolean) {
        val dir = if (invert) -1f else 1f
        // Mild acceleration: fast movement per event scrolls up to 2.5x farther.
        val gain = 1f + (abs(dy) / 24f).coerceAtMost(1.5f)
        feed(dir * dy * NOTCH_PER_PX * speed * gain)
        if (dtMs > 0 && dtMs <= 100) velocity = velocity * 0.6f + (dy / dtMs) * 0.4f
        lastMove = eventTime
    }

    /** Fingers lifted at [upTime]: coast if the last movement was a flick. */
    fun end(upTime: Long, speed: Float, invert: Boolean) {
        val v = velocity
        velocity = 0f
        if (upTime - lastMove > 80 || abs(v) < 0.3f) return
        val dir = if (invert) -1f else 1f
        job?.cancel()
        job = scope.launch {
            var cur = v
            while (abs(cur) > 0.06f) {
                delay(16)
                feed(dir * cur * 16f * NOTCH_PER_PX * speed)
                cur *= 0.94f
            }
            acc = 0f
        }
    }

    private fun feed(notches: Float) {
        acc += notches
        val steps = acc.toInt()
        if (steps != 0) {
            HidBridge.mouseScroll(steps)
            acc -= steps.toFloat()
        }
    }

    private companion object {
        const val NOTCH_PER_PX = 0.06f
    }
}

/** The touch surface: drag = move, tap = click, two-finger tap = right click, two-finger drag = scroll. */
@Composable
internal fun TouchSurface(modifier: Modifier = Modifier, compact: Boolean = false) {
    val settings = LocalSettings.current
    val ctx = LocalContext.current
    val speed by rememberUpdatedState(settings.pointerSpeed)
    val scrollSpeed by rememberUpdatedState(settings.scrollSpeed)
    val invert by rememberUpdatedState(settings.invertScroll)
    val tapClicks by rememberUpdatedState(settings.tapClicks)
    val haptics by rememberUpdatedState(settings.haptics)
    val scope = rememberCoroutineScope()
    val engine = remember { ScrollEngine(scope) }

    val shape = RoundedCornerShape(if (compact) 18.dp else 24.dp)
    val border = BridgeStyle.border()
    Box(
        modifier = modifier
            .clip(shape)
            .background(BridgeStyle.surfaceFill())
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    engine.begin()
                    val startTime = down.uptimeMillis
                    var lastTime = startTime
                    var maxPointers = 1
                    var travel = 0f
                    var accX = 0f
                    var accY = 0f
                    var scrolled = false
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
                                val c = pressed[0]
                                scrolled = true
                                engine.drag(
                                    dy, c.uptimeMillis, c.uptimeMillis - c.previousUptimeMillis,
                                    scrollSpeed, invert,
                                )
                            }
                        }
                        event.changes.forEach { lastTime = it.uptimeMillis; it.consume() }
                    } while (event.changes.any { it.pressed })

                    if (scrolled) engine.end(lastTime, scrollSpeed, invert)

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
            when {
                compact && tapClicks -> "Drag = move · Tap = click\nTwo fingers = scroll / right click"
                compact -> "Drag = move\nTwo fingers = scroll"
                tapClicks -> "Drag to move\nTap = click · Two-finger tap = right click\nTwo-finger drag = scroll"
                else -> "Drag to move\nTwo-finger drag = scroll"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A dedicated vertical strip: drag up/down to scroll (with the same momentum as two fingers). */
@Composable
internal fun ScrollStrip(modifier: Modifier = Modifier) {
    val settings = LocalSettings.current
    val speedNow by rememberUpdatedState(settings.scrollSpeed)
    val invertNow by rememberUpdatedState(settings.invertScroll)
    val scope = rememberCoroutineScope()
    val engine = remember { ScrollEngine(scope) }
    val shape = RoundedCornerShape(16.dp)
    val border = BridgeStyle.border()
    Box(
        modifier = modifier
            .clip(shape)
            .background(BridgeStyle.surfaceFill())
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { engine.begin() },
                    onDragEnd = { engine.end(SystemClock.uptimeMillis(), speedNow, invertNow) },
                    onDragCancel = { engine.begin() },
                ) { change, dragY ->
                    change.consume()
                    engine.drag(
                        dragY, change.uptimeMillis, change.uptimeMillis - change.previousUptimeMillis,
                        speedNow, invertNow,
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text("▲\n\n⇅\n\n▼", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun MouseButtons(height: Dp = 56.dp) {
    Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
