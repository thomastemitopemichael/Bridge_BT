package com.mikedev.bridgebt.hid

/** HID modifier bitmask (byte 0 of the keyboard report). */
object Mod {
    const val CTRL = 0x01
    const val SHIFT = 0x02
    const val ALT = 0x04
    const val GUI = 0x08 // Windows / Command / Super
    const val ALTGR = 0x40 // right Alt
}

/** HID usage tables: keyboard page (0x07) and consumer page (0x0C). */
object Keys {

    /** Named keyboard keys -> HID usage id. Order is the order shown in the editor. */
    val named: LinkedHashMap<String, Int> = linkedMapOf<String, Int>().apply {
        for (c in 'A'..'Z') put(c.toString(), 0x04 + (c - 'A'))
        for (i in 1..9) put(i.toString(), 0x1D + i)
        put("0", 0x27)
        put("Enter", 0x28)
        put("Esc", 0x29)
        put("Backspace", 0x2A)
        put("Tab", 0x2B)
        put("Space", 0x2C)
        put("-", 0x2D)
        put("=", 0x2E)
        put("[", 0x2F)
        put("]", 0x30)
        put("\\", 0x31)
        put(";", 0x33)
        put("'", 0x34)
        put("`", 0x35)
        put(",", 0x36)
        put(".", 0x37)
        put("/", 0x38)
        put("CapsLock", 0x39)
        for (i in 1..12) put("F$i", 0x3A + (i - 1))
        put("PrtSc", 0x46)
        put("ScrollLock", 0x47)
        put("Pause", 0x48)
        put("Insert", 0x49)
        put("Home", 0x4A)
        put("PgUp", 0x4B)
        put("Delete", 0x4C)
        put("End", 0x4D)
        put("PgDn", 0x4E)
        put("Right", 0x4F)
        put("Left", 0x50)
        put("Down", 0x51)
        put("Up", 0x52)
        put("Menu", 0x65)
    }

    /** Media keys -> consumer-control usage id (sent on report id 3). */
    val consumer: LinkedHashMap<String, Int> = linkedMapOf(
        "Play/Pause" to 0xCD,
        "Next Track" to 0xB5,
        "Prev Track" to 0xB6,
        "Stop" to 0xB7,
        "Mute" to 0xE2,
        "Volume Up" to 0xE9,
        "Volume Down" to 0xEA,
        "Brightness Up" to 0x6F,
        "Brightness Down" to 0x70,
    )

    /** All key names selectable in the shortcut editor. */
    val allNames: List<String> get() = named.keys.toList() + consumer.keys.toList()

    private val symbols: Map<Char, Pair<Int, Int>> = mapOf(
        '-' to (0 to 0x2D), '=' to (0 to 0x2E), '[' to (0 to 0x2F), ']' to (0 to 0x30),
        '\\' to (0 to 0x31), ';' to (0 to 0x33), '\'' to (0 to 0x34), '`' to (0 to 0x35),
        ',' to (0 to 0x36), '.' to (0 to 0x37), '/' to (0 to 0x38),
        '!' to (Mod.SHIFT to 0x1E), '@' to (Mod.SHIFT to 0x1F), '#' to (Mod.SHIFT to 0x20),
        '$' to (Mod.SHIFT to 0x21), '%' to (Mod.SHIFT to 0x22), '^' to (Mod.SHIFT to 0x23),
        '&' to (Mod.SHIFT to 0x24), '*' to (Mod.SHIFT to 0x25), '(' to (Mod.SHIFT to 0x26),
        ')' to (Mod.SHIFT to 0x27), '_' to (Mod.SHIFT to 0x2D), '+' to (Mod.SHIFT to 0x2E),
        '{' to (Mod.SHIFT to 0x2F), '}' to (Mod.SHIFT to 0x30), '|' to (Mod.SHIFT to 0x31),
        ':' to (Mod.SHIFT to 0x33), '"' to (Mod.SHIFT to 0x34), '~' to (Mod.SHIFT to 0x35),
        '<' to (Mod.SHIFT to 0x36), '>' to (Mod.SHIFT to 0x37), '?' to (Mod.SHIFT to 0x38),
    )

    /** US-layout mapping of a character to (modifiers, usage), or null if unsupported. */
    fun charToKey(c: Char): Pair<Int, Int>? = when (c) {
        in 'a'..'z' -> 0 to (0x04 + (c - 'a'))
        in 'A'..'Z' -> Mod.SHIFT to (0x04 + (c - 'A'))
        in '1'..'9' -> 0 to (0x1E + (c - '1'))
        '0' -> 0 to 0x27
        '\n' -> 0 to 0x28
        '\t' -> 0 to 0x2B
        ' ' -> 0 to 0x2C
        else -> symbols[c]
    }
}
