package com.tomsovi.gyro_girl_android_controller2

import android.Manifest
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.RequiresPermission
import com.tomsovi.gyro_girl_android_controller2.MainActivity.Companion.PYBRICKS_COMMAND_EVENT_CHAR_UUID
import java.util.UUID

class MyBluetoothGattCallback: BluetoothGattCallback {

    companion object {
        private const val TAG = "MyBluetoothGattCallback"
    }

    private var mainActivity: MainActivity? = null

    private val extendedDebugEnabled: Boolean = false // Set to true for more detailed logging
    private var logMessage: (String) -> Unit
    private var characteristicSetter: (BluetoothGatt, BluetoothGattCharacteristic) -> Unit
    private val onReadyReceived: (BluetoothGatt, BluetoothGattCharacteristic) -> Unit
    var readyReceived = false
    private val mainHandler = Handler(Looper.getMainLooper())

    constructor(
        logger: (String) -> Unit,
        characteristicSetter: (BluetoothGatt, BluetoothGattCharacteristic) -> Unit,
        readyReceiver: (BluetoothGatt, BluetoothGattCharacteristic) -> Unit,
        mainActivity: MainActivity? = null
    ) {
        this.logMessage = logger
        this.characteristicSetter = characteristicSetter
        this.onReadyReceived = readyReceiver
        this.mainActivity = mainActivity
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun onConnectionStateChange(
        gatt: BluetoothGatt,
        status: Int,
        newState: Int
    ) {
        super.onConnectionStateChange(gatt, status, newState)
        try {
            Log.d(TAG, "onConnectionStateChange: status=$status, newState=$newState")

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    logMessage("Connected to GATT server (status: $status), discovering services...")
                    // Notify MainActivity of connection state change
                    mainHandler.post {
                        try {
                            mainActivity?.onConnectionStateChanged(true)
                            logMessage("Connection state updated: connected=true")
                        } catch (e: Exception) {
                            Log.e(TAG, "Error notifying connection state: ${e.message}", e)
                            logMessage("Error updating connection state: ${e.message}")
                        }
                    }

                    val discoverResult = gatt.discoverServices()
                    logMessage("Service discovery started: $discoverResult")
                    if (!discoverResult) {
                        logMessage("Failed to start service discovery!")
                        gatt.disconnect()
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    logMessage("Disconnected from GATT server (status: $status)")
                    readyReceived = false

                    // Notify MainActivity of connection state change
                    mainHandler.post {
                        try {
                            mainActivity?.onConnectionStateChanged(false)
                            logMessage("Connection state updated: connected=false")
                        } catch (e: Exception) {
                            Log.e(TAG, "Error notifying disconnection state: ${e.message}", e)
                            logMessage("Error updating disconnection state: ${e.message}")
                        }
                    }

                    // Always close GATT after disconnection
                    try {
                        gatt.close()
                        logMessage("GATT connection closed")
                    } catch (e: Exception) {
                        Log.e(TAG, "Error closing GATT: ${e.message}", e)
                        logMessage("Error closing GATT: ${e.message}")
                    }
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    logMessage("Connecting to GATT server...")
                }
                BluetoothProfile.STATE_DISCONNECTING -> {
                    logMessage("Disconnecting from GATT server...")
                }
                else -> {
                    logMessage("Unknown connection state: $newState")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onConnectionStateChange: ${e.message}", e)
            logMessage("Exception in onConnectionStateChange: ${e.message}")

            // Try to clean up on exception
            try {
                if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    gatt.close()
                }
            } catch (cleanupException: Exception) {
                Log.e(TAG, "Exception during cleanup: ${cleanupException.message}", cleanupException)
            }
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun onServicesDiscovered(
        gatt: BluetoothGatt,
        status: Int
    ) {
        super.onServicesDiscovered(gatt, status)
        try {
            Log.d(TAG, "onServicesDiscovered: status=$status")

            if (status == BluetoothGatt.GATT_SUCCESS) {
                logMessage("Services discovered successfully.")

                // Log all discovered services and characteristics for debugging
                logMessage("Discovered ${gatt.services.size} services:")
                gatt.services.forEach { service ->
                    logMessage("Service: ${service.uuid}")
                    service.characteristics.forEach { char ->
                        logMessage("  Characteristic: ${char.uuid}, properties: ${char.properties}")
                    }
                }

                val service = gatt.services.find { s ->
                    s.characteristics.any { c ->
                        c.uuid.toString().equals(PYBRICKS_COMMAND_EVENT_CHAR_UUID, ignoreCase = true)
                    }
                }

                if (service == null) {
                    logMessage("Service with characteristic $PYBRICKS_COMMAND_EVENT_CHAR_UUID not found.")
                    logMessage("Available services: ${gatt.services.map { it.uuid }}")
                    gatt.disconnect()
                    return
                }

                logMessage("Found target service: ${service.uuid}")

                // Service characteristic
                val characteristic = service.characteristics.find { c ->
                    c.uuid.toString().equals(PYBRICKS_COMMAND_EVENT_CHAR_UUID, ignoreCase = true)
                }

                if (characteristic == null) {
                    logMessage("Characteristic $PYBRICKS_COMMAND_EVENT_CHAR_UUID not found in service.")
                    logMessage("Available characteristics: ${service.characteristics.map { it.uuid }}")
                    gatt.disconnect()
                    return
                }

                logMessage("Found target characteristic: ${characteristic.uuid}")

                // Check if characteristic is writable and notifiable
                val props = characteristic.properties
                val canWrite = (props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
                val canWriteNoResponse = (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                val canNotify = (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                val canIndicate = (props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0

                logMessage("Characteristic properties: $props")
                logMessage("  WRITE: $canWrite")
                logMessage("  WRITE_NO_RESPONSE: $canWriteNoResponse")
                logMessage("  NOTIFY: $canNotify")
                logMessage("  INDICATE: $canIndicate")

                if (!canWrite && !canWriteNoResponse) {
                    logMessage("Characteristic is not writable!")
                    gatt.disconnect()
                    return
                }

                // Call callback to set characteristic
                characteristicSetter(gatt, characteristic)

                // Enable notifications if possible
                if (canNotify || canIndicate) {
                    val setNotify = gatt.setCharacteristicNotification(characteristic, true)
                    logMessage("Set notification enabled: $setNotify")

                    if (!setNotify) {
                        logMessage("Failed to enable notifications!")
                        gatt.disconnect()
                        return
                    }

                    // Descriptor for enabling notification (standard CCCD)
                    val cccdUuid = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
                    val cccd = characteristic.getDescriptor(cccdUuid)

                    if (cccd != null) {
                        logMessage("Found CCCD descriptor, enabling notifications...")
                        val descriptorValue = if (canNotify) {
                            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        } else {
                            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                        }
                        cccd.value = descriptorValue
                        val writeResult = gatt.writeDescriptor(cccd)
                        logMessage("Write CCCD descriptor result: $writeResult")

                        if (!writeResult) {
                            logMessage("Failed to write CCCD descriptor!")
                            gatt.disconnect()
                        }
                    } else {
                        logMessage("CCCD descriptor not found!")
                        logMessage("Available descriptors: ${characteristic.descriptors.map { it.uuid }}")
                        gatt.disconnect()
                    }
                } else {
                    logMessage("Characteristic does not support NOTIFY or INDICATE, cannot wait for 'rdy'.")
                    gatt.disconnect()
                }
            } else {
                logMessage("Service discovery failed with status $status")
                when (status) {
                    BluetoothGatt.GATT_FAILURE -> logMessage("GATT_FAILURE")
                    BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION -> logMessage("GATT_INSUFFICIENT_AUTHENTICATION")
                    BluetoothGatt.GATT_INSUFFICIENT_AUTHORIZATION -> logMessage("GATT_INSUFFICIENT_AUTHORIZATION")
                    BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION -> logMessage("GATT_INSUFFICIENT_ENCRYPTION")
                    BluetoothGatt.GATT_INVALID_ATTRIBUTE_LENGTH -> logMessage("GATT_INVALID_ATTRIBUTE_LENGTH")
                    BluetoothGatt.GATT_INVALID_OFFSET -> logMessage("GATT_INVALID_OFFSET")
                    BluetoothGatt.GATT_READ_NOT_PERMITTED -> logMessage("GATT_READ_NOT_PERMITTED")
                    BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED -> logMessage("GATT_REQUEST_NOT_SUPPORTED")
                    BluetoothGatt.GATT_WRITE_NOT_PERMITTED -> logMessage("GATT_WRITE_NOT_PERMITTED")
                    else -> logMessage("Unknown GATT status: $status")
                }
                gatt.disconnect()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onServicesDiscovered: ${e.message}", e)
            logMessage("Exception in onServicesDiscovered: ${e.message}")
            try {
                gatt.disconnect()
            } catch (disconnectException: Exception) {
                Log.e(TAG, "Exception during disconnect: ${disconnectException.message}", disconnectException)
            }
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun onDescriptorWrite(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        status: Int
    ) {
        super.onDescriptorWrite(gatt, descriptor, status)
        try {
            Log.d(TAG, "onDescriptorWrite: descriptor=${descriptor.uuid}, status=$status")

            if (status == BluetoothGatt.GATT_SUCCESS) {
                logMessage("Notification enabled successfully, waiting for 'rdy' from device...")
            } else {
                logMessage("Failed to enable notifications, status: $status")
                when (status) {
                    BluetoothGatt.GATT_FAILURE -> logMessage("GATT_FAILURE")
                    BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION -> logMessage("GATT_INSUFFICIENT_AUTHENTICATION")
                    BluetoothGatt.GATT_INSUFFICIENT_AUTHORIZATION -> logMessage("GATT_INSUFFICIENT_AUTHORIZATION")
                    BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION -> logMessage("GATT_INSUFFICIENT_ENCRYPTION")
                    else -> logMessage("Unknown descriptor write status: $status")
                }
                gatt.disconnect()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onDescriptorWrite: ${e.message}", e)
            logMessage("Exception in onDescriptorWrite: ${e.message}")
            try {
                gatt.disconnect()
            } catch (disconnectException: Exception) {
                Log.e(TAG, "Exception during disconnect: ${disconnectException.message}", disconnectException)
            }
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    @Deprecated("Deprecated in Java")
    override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic
    ) {
        super.onCharacteristicChanged(gatt, characteristic)
        try {
            val value = characteristic.value
            Log.d(TAG, "onCharacteristicChanged: received ${value?.size ?: 0} bytes")

            if (value == null) {
                logMessage("Received null value from device")
                return
            }

            // Log raw bytes for debugging
            if (extendedDebugEnabled) {
                val hexBytes = value.joinToString(" ") { "0x%02x".format(it) }
                logMessage("Raw bytes received: $hexBytes")
                Log.d(TAG, "Raw bytes received: $hexBytes")
            }

            // Try to decode as UTF-8 string
            val str = try {
                value.toString(Charsets.UTF_8)
            } catch (e: Exception) {
                Log.e(TAG, "Error decoding bytes as UTF-8: ${e.message}", e)
                // Try ISO-8859-1 as fallback
                try {
                    value.toString(Charsets.ISO_8859_1)
                } catch (e2: Exception) {
                    Log.e(TAG, "Error decoding bytes as ISO-8859-1: ${e2.message}", e2)
                    "Error decoding: ${e2.message}"
                }
            }

            logMessage("Received from device: '$str' (${str.length} chars)")

            if (!readyReceived && str.contains("rdy")) {
                logMessage("'rdy' detected in received data!")
                readyReceived = true
                onReadyReceived(gatt, characteristic)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onCharacteristicChanged: ${e.message}", e)
            logMessage("Exception in onCharacteristicChanged: ${e.message}")
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun onCharacteristicWrite(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        status: Int
    ) {
        super.onCharacteristicWrite(gatt, characteristic, status)
        try {
            Log.d(TAG, "onCharacteristicWrite: characteristic=${characteristic.uuid}, status=$status")

            if (status == BluetoothGatt.GATT_SUCCESS) {
                val value = characteristic.value
                val hexBytes = value?.joinToString(" ") { "0x%02x".format(it) } ?: "null"
                logMessage("Command sent successfully. Bytes: $hexBytes")
            } else {
                logMessage("Failed to send command, status: $status")
                when (status) {
                    BluetoothGatt.GATT_FAILURE -> logMessage("GATT_FAILURE")
                    BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION -> logMessage("GATT_INSUFFICIENT_AUTHENTICATION")
                    BluetoothGatt.GATT_INSUFFICIENT_AUTHORIZATION -> logMessage("GATT_INSUFFICIENT_AUTHORIZATION")
                    BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION -> logMessage("GATT_INSUFFICIENT_ENCRYPTION")
                    BluetoothGatt.GATT_INVALID_ATTRIBUTE_LENGTH -> logMessage("GATT_INVALID_ATTRIBUTE_LENGTH")
                    BluetoothGatt.GATT_WRITE_NOT_PERMITTED -> logMessage("GATT_WRITE_NOT_PERMITTED")
                    else -> logMessage("Unknown characteristic write status: $status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onCharacteristicWrite: ${e.message}", e)
            logMessage("Exception in onCharacteristicWrite: ${e.message}")
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun onCharacteristicRead(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        status: Int
    ) {
        super.onCharacteristicRead(gatt, characteristic, status)
        try {
            Log.d(TAG, "onCharacteristicRead: characteristic=${characteristic.uuid}, status=$status")

            if (status == BluetoothGatt.GATT_SUCCESS) {
                val value = characteristic.value
                val hexBytes = value?.joinToString(" ") { "0x%02x".format(it) } ?: "null"
                logMessage("Characteristic read successfully. Bytes: $hexBytes")
            } else {
                logMessage("Failed to read characteristic, status: $status")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onCharacteristicRead: ${e.message}", e)
            logMessage("Exception in onCharacteristicRead: ${e.message}")
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun onDescriptorRead(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        status: Int
    ) {
        super.onDescriptorRead(gatt, descriptor, status)
        try {
            Log.d(TAG, "onDescriptorRead: descriptor=${descriptor.uuid}, status=$status")
            logMessage("Descriptor read: ${descriptor.uuid}, status: $status")
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onDescriptorRead: ${e.message}", e)
            logMessage("Exception in onDescriptorRead: ${e.message}")
        }
    }

    override fun onReliableWriteCompleted(gatt: BluetoothGatt, status: Int) {
        super.onReliableWriteCompleted(gatt, status)
        try {
            Log.d(TAG, "onReliableWriteCompleted: status=$status")
            logMessage("Reliable write completed, status: $status")
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onReliableWriteCompleted: ${e.message}", e)
            logMessage("Exception in onReliableWriteCompleted: ${e.message}")
        }
    }

    override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
        super.onReadRemoteRssi(gatt, rssi, status)
        try {
            Log.d(TAG, "onReadRemoteRssi: rssi=$rssi, status=$status")
            logMessage("Remote RSSI: $rssi dBm, status: $status")
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onReadRemoteRssi: ${e.message}", e)
            logMessage("Exception in onReadRemoteRssi: ${e.message}")
        }
    }

    override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
        super.onMtuChanged(gatt, mtu, status)
        try {
            Log.d(TAG, "onMtuChanged: mtu=$mtu, status=$status")
            logMessage("MTU changed to: $mtu bytes, status: $status")
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onMtuChanged: ${e.message}", e)
            logMessage("Exception in onMtuChanged: ${e.message}")
        }
    }
}