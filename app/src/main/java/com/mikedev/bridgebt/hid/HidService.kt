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
import com.mikedev.bridgebt.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
    private var ble: BleHidServer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        HidBridge.service = this
        HidBridge.state.value = HidState(serviceRunning = true)
        startInForeground()
        scope.launch {
            HidBridge.state.map { Pair(it.hostName, it.registered) }.distinctUntilChanged().collect {
                updateNotification()
            }
        }
        adapter = getSystemService(BluetoothManager::class.java)?.adapter
        val a = adapter
        if (a == null || !a.isEnabled) {
            HidBridge.state.value = HidBridge.state.value.copy(error = "Bluetooth is off or unavailable")
            return
        }
        if (AppSettings.get(this).connectionMode == AppSettings.MODE_BLE) startBle(a) else startClassic(a)
        refreshBonded()
    }

    private fun startClassic(a: BluetoothAdapter) {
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
    }

    private fun startBle(a: BluetoothAdapter) {
        val server = BleHidServer(
            this, a,
            onReady = { HidBridge.state.update { it.copy(registered = true, error = null) } },
            onError = { msg -> HidBridge.state.update { it.copy(error = msg) } },
            onHost = { d ->
                HidBridge.state.update {
                    if (d == null) it.copy(hostName = null, hostAddress = null)
                    else it.copy(hostName = safeName(d), hostAddress = d.address)
                }
            },
        )
        ble = server
        server.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> disconnectHost()
            ACTION_QUIT -> stopSelf()
        }
        return START_NOT_STICKY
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
            else hid?.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID)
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
        val device = try {
            adapter?.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            null
        } ?: return
        val server = ble
        if (server != null) {
            server.connect(device)
            return
        }
        val h = hid ?: return
        try {
            h.connect(device)
        } catch (e: SecurityException) {
            HidBridge.state.value = HidBridge.state.value.copy(error = "Bluetooth permission denied")
        }
    }

    fun disconnectHost() {
        val server = ble
        if (server != null) {
            server.disconnect()
            return
        }
        val h = hid ?: return
        val d = host ?: return
        try {
            h.disconnect(d)
        } catch (e: SecurityException) {
        }
    }

    fun send(reportId: Int, data: ByteArray): Boolean {
        val server = ble
        if (server != null) return server.send(reportId, data)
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

    private fun buildNotification(): Notification {
        val st = HidBridge.state.value
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        fun action(name: String, code: Int) = PendingIntent.getService(
            this, code, Intent(this, HidService::class.java).setAction(name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val title = when {
            st.hostName != null -> "Connected to ${st.hostName}"
            st.registered -> "Ready - waiting for a computer"
            else -> "Bridge_BT is starting"
        }
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText("Your phone can act as a Bluetooth keyboard and mouse")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (st.hostName != null) b.addAction(R.drawable.ic_stat, "Disconnect", action(ACTION_DISCONNECT, 1))
        b.addAction(R.drawable.ic_stat, "Quit", action(ACTION_QUIT, 2))
        return b.build()
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification())
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Bluetooth keyboard & mouse", NotificationManager.IMPORTANCE_LOW)
        )
        ServiceCompat.startForeground(
            this, NOTIF_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        )
    }

    override fun onDestroy() {
        scope.cancel()
        ble?.stop()
        ble = null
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
        const val ACTION_DISCONNECT = "com.mikedev.bridgebt.action.DISCONNECT"
        const val ACTION_QUIT = "com.mikedev.bridgebt.action.QUIT"
    }
}
