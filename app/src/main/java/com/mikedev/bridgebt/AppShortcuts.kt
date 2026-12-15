package com.mikedev.bridgebt

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

/** Long-press launcher-icon shortcuts. MainActivity reads the "target" extra. */
object AppShortcuts {
    private class Def(val id: String, val label: String, val target: String)

    private val defs = listOf(
        Def("keyboard", "Keyboard", "keyboard"),
        Def("touchpad", "Touchpad", "touchpad"),
        Def("connect", "Connect", "connect"),
    )

    fun publish(ctx: Context) {
        try {
            val icon = IconCompat.createWithResource(ctx, R.drawable.ic_stat)
            val list = defs.map { d ->
                ShortcutInfoCompat.Builder(ctx, d.id)
                    .setShortLabel(d.label)
                    .setLongLabel(d.label)
                    .setIcon(icon)
                    .setIntent(
                        Intent(ctx, MainActivity::class.java)
                            .setAction(Intent.ACTION_VIEW)
                            .putExtra("target", d.target)
                    )
                    .build()
            }
            ShortcutManagerCompat.setDynamicShortcuts(ctx, list)
        } catch (e: Exception) {
            // Shortcuts are a convenience only; never crash the app for them.
        }
    }
}
