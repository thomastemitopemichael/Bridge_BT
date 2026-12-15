package com.mikedev.bridgebt.hid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper

object ConnectionHelper {
    /**
     * Turns Bluetooth off and on again. Android 13+ no longer lets apps do this, so this
     * returns false there (the UI then sends the user to Bluetooth settings).
     * [onEnabled] runs a few seconds after Bluetooth was switched back on.
     */
    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    fun restartBluetooth(ctx: Context, onEnabled: () -> Unit): Boolean {
        if (Build.VERSION.SDK_INT >= 33) return false
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return false
        return try {
            if (!adapter.disable()) {
                false
            } else {
                val h = Handler(Looper.getMainLooper())
                h.postDelayed({
                    try {
                        adapter.enable()
                    } catch (e: SecurityException) {
                    }
                    h.postDelayed({ onEnabled() }, 3000)
                }, 2500)
                true
            }
        } catch (e: SecurityException) {
            false
        }
    }
}
