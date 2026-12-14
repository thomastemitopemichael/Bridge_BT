package com.mikedev.bridgebt.hid

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Process-wide entry point the UI uses to send input. All sends run on a single
 * thread so report order is preserved.
 */
object HidBridge {
    val state = MutableStateFlow(HidState())

    @Volatile
    var service: HidService? = null

    private val scope = CoroutineScope(
        SupervisorJob() + Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    )

    private var mouseButtons = 0

    fun refreshBonded() {
        service?.refreshBonded()
    }

    fun connect(address: String) {
        service?.connectTo(address)
    }

    fun disconnect() {
        service?.disconnectHost()
    }

    private fun send(id: Int, data: ByteArray) = service?.send(id, data) ?: false

    // ---- Keyboard ----

    /** Press and release one key with optional modifiers (e.g. Ctrl+C). */
    fun pressKey(mods: Int, usage: Int) {
        scope.launch { tap(mods, usage) }
    }

    /** Type text using a US layout. Unsupported characters are skipped. */
    fun typeText(text: String, extraMods: Int = 0) {
        scope.launch {
            for (c in text) {
                val (m, u) = Keys.charToKey(c) ?: continue
                tap(m or extraMods, u)
            }
        }
    }

    // Held-key state; only touched on the single sender thread.
    private val heldKeys = LinkedHashSet<Int>()
    private var heldMods = 0

    /** Key goes down and stays down until [keyUp] (the host handles auto-repeat). */
    fun keyDown(usage: Int, mods: Int = 0) {
        scope.launch {
            heldKeys.add(usage)
            heldMods = heldMods or mods
            sendHeld()
        }
    }

    fun keyUp(usage: Int) {
        scope.launch {
            heldKeys.remove(usage)
            if (heldKeys.isEmpty()) heldMods = 0
            sendHeld()
        }
    }

    /** Release everything (call when the keyboard leaves the screen). */
    fun releaseAll() {
        scope.launch {
            heldKeys.clear()
            heldMods = 0
            sendHeld()
        }
    }

    private fun sendHeld() {
        send(HidDescriptor.ID_KEYBOARD, HidDescriptor.keyboardReport(heldMods, heldKeys.toList()))
    }

    /** Press and release a media key (volume, play/pause, ...). */
    fun pressConsumer(usage: Int) {
        scope.launch {
            send(HidDescriptor.ID_CONSUMER, HidDescriptor.consumerReport(usage))
            delay(30)
            send(HidDescriptor.ID_CONSUMER, HidDescriptor.consumerReport(0))
        }
    }

    private suspend fun tap(mods: Int, usage: Int) {
        if (mods != 0) {
            send(HidDescriptor.ID_KEYBOARD, HidDescriptor.keyboardReport(mods, 0))
            delay(10)
        }
        send(HidDescriptor.ID_KEYBOARD, HidDescriptor.keyboardReport(mods, usage))
        delay(20)
        if (mods != 0) {
            send(HidDescriptor.ID_KEYBOARD, HidDescriptor.keyboardReport(mods, 0))
            delay(10)
        }
        send(HidDescriptor.ID_KEYBOARD, HidDescriptor.keyboardReport(0, 0))
        delay(10)
    }

    // ---- Mouse ----

    const val BTN_LEFT = 1
    const val BTN_RIGHT = 2
    const val BTN_MIDDLE = 4

    fun mouseMove(dx: Int, dy: Int) {
        scope.launch {
            var x = dx
            var y = dy
            while (x != 0 || y != 0) {
                val sx = x.coerceIn(-127, 127)
                val sy = y.coerceIn(-127, 127)
                send(HidDescriptor.ID_MOUSE, HidDescriptor.mouseReport(mouseButtons, sx, sy, 0))
                x -= sx
                y -= sy
            }
        }
    }

    fun mouseScroll(amount: Int) {
        scope.launch {
            send(HidDescriptor.ID_MOUSE, HidDescriptor.mouseReport(mouseButtons, 0, 0, amount))
        }
    }

    fun mouseButton(mask: Int, down: Boolean) {
        scope.launch {
            mouseButtons = if (down) mouseButtons or mask else mouseButtons and mask.inv()
            send(HidDescriptor.ID_MOUSE, HidDescriptor.mouseReport(mouseButtons, 0, 0, 0))
        }
    }

    fun mouseClick(mask: Int) {
        scope.launch {
            mouseButtons = mouseButtons or mask
            send(HidDescriptor.ID_MOUSE, HidDescriptor.mouseReport(mouseButtons, 0, 0, 0))
            delay(25)
            mouseButtons = mouseButtons and mask.inv()
            send(HidDescriptor.ID_MOUSE, HidDescriptor.mouseReport(mouseButtons, 0, 0, 0))
        }
    }
}
