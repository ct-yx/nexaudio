package com.freebuds.controller.core.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import com.freebuds.controller.util.LogBuffer
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.resume

/**
 * Small BLE GATT transport used by vendor adapters.
 *
 * It owns Android GATT objects and exposes only byte packets to a protocol session. The transport
 * deliberately does not know QCY command ids or any other vendor protocol.
 */
class BleGattTransport(
    private val context: Context,
    private val device: BluetoothDevice,
    private val serviceUuid: UUID,
    private val commandUuid: UUID,
    private val notifyUuid: UUID,
    private val connectionAttemptId: String? = null,
) : EarbudTransport {
    override val id: String = "ble_gatt"

    @Volatile
    override var isConnected: Boolean = false
        private set

    val endpointDescription: String = "ble-service=" + serviceUuid + " command=" + commandUuid + " notify=" + notifyUuid

    private val lifecycleLock = Any()
    private val txLock = Mutex()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var gatt: BluetoothGatt? = null
    private var commandCharacteristic: BluetoothGattCharacteristic? = null
    private var notifyCharacteristic: BluetoothGattCharacteristic? = null
    private var connectContinuation: CancellableContinuation<Boolean>? = null
    private var packetListener: (suspend (ByteArray) -> Unit)? = null
    private var disconnectListener: (() -> Unit)? = null
    private var callbackGeneration = 0L

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val current = synchronized(lifecycleLock) { this@BleGattTransport.gatt === gatt }
            if (!current) return
            if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                LogBuffer.i("BLE", "GATT connected " + device.address + " attemptId=" + (connectionAttemptId ?: "unknown"))
                if (!gatt.discoverServices()) finishConnect(false)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                val wasConnected = isConnected
                isConnected = false
                finishConnect(false)
                if (wasConnected) disconnectListener?.invoke()
            } else if (status != BluetoothGatt.GATT_SUCCESS) {
                LogBuffer.w("BLE", "GATT connection failed status=" + status)
                finishConnect(false)
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                LogBuffer.w("BLE", "GATT service discovery failed status=" + status)
                finishConnect(false)
                return
            }
            val service = gatt.getService(serviceUuid)
            val command = service?.getCharacteristic(commandUuid)
            val notify = service?.getCharacteristic(notifyUuid)
            if (service == null || command == null || notify == null) {
                LogBuffer.w("BLE", "GATT required service or characteristics missing")
                finishConnect(false)
                return
            }
            commandCharacteristic = command
            notifyCharacteristic = notify
            if (!gatt.setCharacteristicNotification(notify, true)) {
                finishConnect(false)
                return
            }
            val cccd = notify.getDescriptor(CCCD_UUID)
            if (cccd != null) {
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                gatt.writeDescriptor(cccd)
            }
            isConnected = true
            finishConnect(true)
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (characteristic.uuid == notifyUuid) dispatchPacket(characteristic.value ?: return)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (characteristic.uuid == notifyUuid) dispatchPacket(value)
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun connect(): Boolean = withContext(Dispatchers.IO) {
        if (isConnected) return@withContext true
        val generation = synchronized(lifecycleLock) {
            callbackGeneration += 1
            callbackGeneration
        }
        val result = withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
            synchronized(lifecycleLock) {
                connectContinuation = continuation
                gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            }
            continuation.invokeOnCancellation {
                if (generation == synchronized(lifecycleLock) { callbackGeneration }) disconnect()
            }
            }
        }
        if (result == null) disconnect()
        result ?: false
    }

    @SuppressLint("MissingPermission")
    override fun disconnect() {
        val oldGatt = synchronized(lifecycleLock) {
            callbackGeneration += 1
            connectContinuation?.cancel()
            connectContinuation = null
            val value = gatt
            gatt = null
            commandCharacteristic = null
            notifyCharacteristic = null
            isConnected = false
            value
        }
        runCatching { oldGatt?.disconnect() }
        runCatching { oldGatt?.close() }
    }

    @SuppressLint("MissingPermission")
    override suspend fun send(raw: ByteArray) {
        txLock.withLock {
            val currentGatt = gatt ?: throw IOException("BLE GATT is not connected")
            val characteristic = commandCharacteristic ?: throw IOException("BLE command characteristic missing")
            if (!isConnected) throw IOException("BLE GATT is not connected")
            characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            characteristic.value = raw
            if (!currentGatt.writeCharacteristic(characteristic)) throw IOException("BLE GATT write rejected")
        }
    }

    override fun setPacketListener(listener: (suspend (ByteArray) -> Unit)?) {
        packetListener = listener
    }

    override fun setDisconnectListener(listener: (() -> Unit)?) {
        disconnectListener = listener
    }

    private fun dispatchPacket(value: ByteArray) {
        val listener = packetListener ?: return
        scope.launch {
            if (isActive) listener(value.copyOf())
        }
    }

    private fun finishConnect(result: Boolean) {
        val continuation = synchronized(lifecycleLock) {
            val value = connectContinuation
            connectContinuation = null
            value
        } ?: return
        if (continuation.isActive) continuation.resume(result)
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 25_000L
        private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
