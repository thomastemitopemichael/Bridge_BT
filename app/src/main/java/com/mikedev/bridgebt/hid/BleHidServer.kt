package com.mikedev.bridgebt.hid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import java.util.UUID
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/**
 * "Compatibility" connection mode: the phone acts as a Bluetooth LE keyboard/mouse
 * (HID over GATT). The computer connects to the phone; reports go out as GATT notifications.
 */
@SuppressLint("MissingPermission")
class BleHidServer(
    private val ctx: Context,
    private val adapter: BluetoothAdapter,
    private val onReady: () -> Unit,
    private val onError: (String) -> Unit,
    private val onHost: (BluetoothDevice?) -> Unit,
) {
    private val manager = ctx.getSystemService(BluetoothManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var server: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null

    @Volatile
    private var host: BluetoothDevice? = null

    private val reportChars = HashMap<Int, BluetoothGattCharacteristic>()
    private val pending = mutableListOf<BluetoothGattService>()
    private val notifyLock = Semaphore(1)

    private fun uuid(short: Int): UUID = UUID.fromString("%08x-0000-1000-8000-00805f9b34fb".format(short))

    fun start() {
        val s = manager?.openGattServer(ctx, gattCallback)
        if (s == null) {
            onError("Could not open the Bluetooth LE server")
            return
        }
        server = s
        pending.add(buildBattery())
        pending.add(buildDeviceInfo())
        pending.add(buildHid())
        addNextService()
    }

    fun stop() {
        try {
            advertiser?.stopAdvertising(advertiseCallback)
        } catch (e: Exception) {
        }
        try {
            server?.close()
        } catch (e: Exception) {
        }
        server = null
        host = null
    }

    fun connect(device: BluetoothDevice) {
        try {
            server?.connect(device, true)
        } catch (e: Exception) {
        }
    }

    fun disconnect() {
        val d = host ?: return
        try {
            server?.cancelConnection(d)
        } catch (e: Exception) {
        }
    }

    fun send(reportId: Int, data: ByteArray): Boolean {
        val d = host ?: return false
        val c = reportChars[reportId] ?: return false
        val s = server ?: return false
        val wait = if (reportId == HidDescriptor.ID_MOUSE) 15L else 300L
        try {
            if (!notifyLock.tryAcquire(wait, TimeUnit.MILLISECONDS)) return false
        } catch (e: InterruptedException) {
            return false
        }
        @Suppress("DEPRECATION")
        c.setValue(data)
        @Suppress("DEPRECATION")
        val ok = s.notifyCharacteristicChanged(d, c, false)
        if (!ok) releaseLock()
        return ok
    }

    private fun releaseLock() {
        if (notifyLock.availablePermits() < 1) notifyLock.release()
    }

    // ---- GATT table ----

    private fun addNextService() {
        if (pending.isEmpty()) {
            startAdvertising()
            return
        }
        val svc = pending.removeAt(0)
        val ok = try {
            server?.addService(svc) ?: false
        } catch (e: Exception) {
            false
        }
        if (!ok) onError("Could not add Bluetooth LE service")
    }

    private fun chr(short: Int, props: Int, perms: Int): BluetoothGattCharacteristic =
        BluetoothGattCharacteristic(uuid(short), props, perms)

    private fun cccDescriptor(): BluetoothGattDescriptor {
        val d = BluetoothGattDescriptor(
            uuid(0x2902),
            BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
        )
        @Suppress("DEPRECATION")
        d.setValue(BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE)
        return d
    }

    private fun buildBattery(): BluetoothGattService {
        val svc = BluetoothGattService(uuid(0x180F), BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val level = chr(
            0x2A19,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ
        )
        @Suppress("DEPRECATION")
        level.setValue(byteArrayOf(100))
        level.addDescriptor(cccDescriptor())
        svc.addCharacteristic(level)
        return svc
    }

    private fun buildDeviceInfo(): BluetoothGattService {
        val svc = BluetoothGattService(uuid(0x180A), BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val maker = chr(0x2A29, BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ)
        @Suppress("DEPRECATION")
        maker.setValue("Bridge_BT".toByteArray())
        val pnp = chr(0x2A50, BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ)
        @Suppress("DEPRECATION")
        pnp.setValue(byteArrayOf(0x02, 0x6B, 0x1D, 0x46, 0x02, 0x10, 0x00))
        svc.addCharacteristic(maker)
        svc.addCharacteristic(pnp)
        return svc
    }

    private fun buildHid(): BluetoothGattService {
        val svc = BluetoothGattService(uuid(0x1812), BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val readEnc = BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED

        val info = chr(0x2A4A, BluetoothGattCharacteristic.PROPERTY_READ, readEnc)
        @Suppress("DEPRECATION")
        info.setValue(byteArrayOf(0x11, 0x01, 0x00, 0x02))
        svc.addCharacteristic(info)

        val map = chr(0x2A4B, BluetoothGattCharacteristic.PROPERTY_READ, readEnc)
        @Suppress("DEPRECATION")
        map.setValue(HidDescriptor.BYTES)
        svc.addCharacteristic(map)

        val control = chr(
            0x2A4C, BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_WRITE
        )
        svc.addCharacteristic(control)

        val protocol = chr(
            0x2A4E,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_READ or BluetoothGattCharacteristic.PERMISSION_WRITE
        )
        @Suppress("DEPRECATION")
        protocol.setValue(byteArrayOf(1)) // report protocol
        svc.addCharacteristic(protocol)

        addReport(svc, HidDescriptor.ID_KEYBOARD, input = true, size = 8)
        addReport(svc, HidDescriptor.ID_KEYBOARD, input = false, size = 1) // LEDs
        addReport(svc, HidDescriptor.ID_MOUSE, input = true, size = 4)
        addReport(svc, HidDescriptor.ID_CONSUMER, input = true, size = 2)
        return svc
    }

    private fun addReport(svc: BluetoothGattService, id: Int, input: Boolean, size: Int) {
        val props = if (input) {
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_NOTIFY
        } else {
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_WRITE or
                BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE
        }
        val perms = if (input) {
            BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED
        } else {
            BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED or
                BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED
        }
        val c = chr(0x2A4D, props, perms)
        @Suppress("DEPRECATION")
        c.setValue(ByteArray(size))
        if (input) c.addDescriptor(cccDescriptor())
        val ref = BluetoothGattDescriptor(uuid(0x2908), BluetoothGattDescriptor.PERMISSION_READ)
        @Suppress("DEPRECATION")
        ref.setValue(byteArrayOf(id.toByte(), if (input) 1 else 2))
        c.addDescriptor(ref)
        svc.addCharacteristic(c)
        if (input) reportChars[id] = c
    }

    // ---- Advertising ----

    private fun startAdvertising() {
        val adv = adapter.bluetoothLeAdvertiser
        if (adv == null) {
            onError("This phone cannot advertise over Bluetooth LE")
            return
        }
        advertiser = adv
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addServiceUuid(ParcelUuid(uuid(0x1812)))
            .build()
        val scanResponse = AdvertiseData.Builder().setIncludeDeviceName(true).build()
        try {
            adv.stopAdvertising(advertiseCallback)
        } catch (e: Exception) {
        }
        try {
            adv.startAdvertising(settings, data, scanResponse, advertiseCallback)
        } catch (e: Exception) {
            onError("Bluetooth LE advertising failed")
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            onReady()
        }

        override fun onStartFailure(errorCode: Int) {
            if (errorCode != AdvertiseCallback.ADVERTISE_FAILED_ALREADY_STARTED) {
                onError("Bluetooth LE advertising failed (code $errorCode)")
            }
        }
    }

    // ---- GATT server callbacks ----

    private val gattCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                host = device
                onHost(device)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                if (host?.address == device.address) {
                    host = null
                    notifyLock.drainPermits()
                    releaseLock()
                    onHost(null)
                }
                handler.post { startAdvertising() }
            }
        }

        override fun onServiceAdded(status: Int, service: BluetoothGattService) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                addNextService()
            } else {
                onError("Could not add Bluetooth LE service (status $status)")
            }
        }

        override fun onCharacteristicReadRequest(
            device: BluetoothDevice, requestId: Int, offset: Int, characteristic: BluetoothGattCharacteristic,
        ) {
            @Suppress("DEPRECATION")
            val data = characteristic.value ?: ByteArray(0)
            reply(device, requestId, offset, data)
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray,
        ) {
            if (responseNeeded) {
                server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
            }
        }

        override fun onDescriptorReadRequest(
            device: BluetoothDevice, requestId: Int, offset: Int, descriptor: BluetoothGattDescriptor,
        ) {
            @Suppress("DEPRECATION")
            val data = descriptor.value ?: ByteArray(0)
            reply(device, requestId, offset, data)
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray,
        ) {
            @Suppress("DEPRECATION")
            descriptor.setValue(value)
            if (responseNeeded) {
                server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
            }
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) {
            releaseLock()
        }
    }

    private fun reply(device: BluetoothDevice, requestId: Int, offset: Int, data: ByteArray) {
        if (offset > data.size) {
            server?.sendResponse(device, requestId, BluetoothGatt.GATT_INVALID_OFFSET, offset, null)
        } else {
            server?.sendResponse(
                device, requestId, BluetoothGatt.GATT_SUCCESS, offset, data.copyOfRange(offset, data.size)
            )
        }
    }
}
