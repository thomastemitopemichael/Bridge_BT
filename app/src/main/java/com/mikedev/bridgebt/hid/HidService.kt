package com.mikedev.bridgebt.hid

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.mikedev.bridgebt.MainActivity
import com.mikedev.bridgebt.R

data class HidDeviceInfo(val name: String, val address: String)

data class HidState(
    val serviceRunning: Boolean = false,
    val registered: Boolean = false,
    val hostName: String? = null,
    val hostAddress: String? = null,
    val bonded: List<HidDeviceInfo> = emptyList(),
    val error: String? = null,
)

/**
 * Foreground service that registers this phone as a Bluetooth HID device
 * (keyboard + mouse + media keys) via the platform BluetoothHidDevice profile.
 */
@SuppressLint("MissingPermission")
class HidService : Service() {

    private var hid: BluetoothHidDevice? = null
    private var host: BluetoothDevice? = null
    private var adapter: BluetoothAdapter? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        HidBridge.service = this
        HidBridge.state.value = HidState(serviceRunning = true)
        startInForeground()
        adapter = getSystemService(BluetoothManager::class.java)?.adapter
        val a = adapter
        if (a == null || !a.isEnabled) {
            HidBridge.state.value = HidBridge.state.value.copy(error = "Bluetooth is off or unavailable")
            return
        }
        val ok = try {
            a.getProfileProxy(this, profileListener, BluetoothProfile.HID_DEVICE)
        } catch (e: SecurityException) {
            false
        }
        if (!ok) {
            HidBridge.state.value = HidBridge.state.value.copy(
                error = "This device does not support the Bluetooth HID device profile"
            )
        }
        refreshBonded()
    }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            val h = proxy as BluetoothHidDevice
            hid = h
            val sdp = BluetoothHidDeviceAppSdpSettings(
                "Bridge_BT",
                "Keyboard, mouse and media keys",
                "Bridge_BT",
                BluetoothHidDevice.SUBCLASS1_COMBO,
                HidDescriptor.BYTES,
            )
            val started = try {
                h.registerApp(sdp, null, null, ContextCompat.getMainExecutor(this@HidService), callback)
            } catch (e: SecurityException) {
                false
            }
            if (!started) {
                HidBridge.state.value = HidBridge.state.value.copy(error = "Could not register HID profile")
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            hid = null
            host = null
            HidBridge.state.value = HidBridge.state.value.copy(
                registered = false, hostName = null, hostAddress = null
            )
        }
    }

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            HidBridge.state.value = HidBridge.state.value.copy(registered = registered, error = null)
            if (registered) refreshBonded()
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    host = device
                    HidBridge.state.value = HidBridge.state.value.copy(
                        hostName = safeName(device), hostAddress = device.address
                    )
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (host?.address == device.address) {
                        host = null
                        HidBridge.state.value = HidBridge.state.value.copy(
                            hostName = null, hostAddress = null
                        )
                    }
                }
            }
        }

        override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            val data = when (id.toInt()) {
                HidDescriptor.ID_KEYBOARD -> HidDescriptor.keyboardReport(0, 0)
                HidDescriptor.ID_MOUSE -> HidDescriptor.mouseReport(0, 0, 0, 0)
                HidDescriptor.ID_CONSUMER -> HidDescriptor.consumerReport(0)
                else -> null
            }
            if (data != null) hid?.replyReport(device, type, id, data)
            else hid?.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_REPORT_ID)
        }

        override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray) {
            // Keyboard LED state from the host (caps lock etc.) - accepted and ignored.
            hid?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
        }
    }

    // ---- API used by HidBridge / UI ----

    fun refreshBonded() {
        val list = try {
            adapter?.bondedDevices.orEmpty().map { HidDeviceInfo(safeName(it), it.address) }
                .sortedBy { it.name.lowercase() }
        } catch (e: SecurityException) {
            emptyList()
        }
        HidBridge.state.value = HidBridge.state.value.copy(bonded = list)
    }

    fun connectTo(address: String) {
        val h = hid ?: return
        val device = try {
            adapter?.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            null
        } ?: return
        try {
            h.connect(device)
        } catch (e: SecurityException) {
            HidBridge.state.value = HidBridge.state.value.copy(error = "Bluetooth permission denied")
        }
    }

    fun disconnectHost() {
        val h = hid ?: return
        val d = host ?: return
        try {
            h.disconnect(d)
        } catch (e: SecurityException) {
        }
    }

    fun send(reportId: Int, data: ByteArray): Boolean {
        val h = hid ?: return false
        val d = host ?: return false
        return try {
            h.sendReport(d, reportId, data)
        } catch (e: SecurityException) {
            false
        }
    }

    private fun safeName(d: BluetoothDevice): String = try {
        d.name ?: d.address
    } catch (e: SecurityException) {
        d.address
    }

    // ---- Foreground notification ----

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Bluetooth keyboard & mouse", NotificationManager.IMPORTANCE_LOW)
        )
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Bridge_BT is running")
            .setContentText("Your phone can act as a Bluetooth keyboard and mouse")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        ServiceCompat.startForeground(
            this, NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        )
    }

    override fun onDestroy() {
        try {
            hid?.unregisterApp()
            adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid)
        } catch (e: Exception) {
        }
        hid = null
        host = null
        HidBridge.service = null
        HidBridge.state.value = HidState()
        super.onDestroy()
    }

    private companion object {
        const val CHANNEL = "hid"
        const val NOTIF_ID = 1
    }
}
