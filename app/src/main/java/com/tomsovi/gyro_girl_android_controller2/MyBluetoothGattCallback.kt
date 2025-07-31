package com.tomsovi.gyro_girl_android_controller2

import android.Manifest
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import androidx.annotation.RequiresPermission
import com.tomsovi.gyro_girl_android_controller2.MainActivity.Companion.PYBRICKS_COMMAND_EVENT_CHAR_UUID
import java.util.UUID

class MyBluetoothGattCallback: BluetoothGattCallback {

    private lateinit var logToEditText: (String) -> Unit

    private  lateinit var characteristicSetter: (BluetoothGatt, BluetoothGattCharacteristic) -> Unit
    var readyReceived = false

    constructor(
        logToEditText: (String) -> Unit,
        characteristicSetter: (BluetoothGatt, BluetoothGattCharacteristic) -> Unit
    ) {
        this.logToEditText = logToEditText
        this.characteristicSetter = characteristicSetter
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun onConnectionStateChange(
        gatt: BluetoothGatt,
        status: Int,
        newState: Int
    ) {
        super.onConnectionStateChange(gatt, status, newState)
        if (newState == BluetoothProfile.STATE_CONNECTED) {
            logToEditText("Connected to GATT server, discovering services...")
            gatt.discoverServices()
        } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
            logToEditText("Disconnected from GATT server.")
            gatt.close()
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun onServicesDiscovered(
        gatt: BluetoothGatt,
        status: Int
    ) {
        super.onServicesDiscovered(gatt, status)
        if (status == BluetoothGatt.GATT_SUCCESS) {
            logToEditText("Services discovered.")
            val service = gatt.services.find { s ->
                s.characteristics.any { c ->
                    c.uuid.toString()
                        .equals(PYBRICKS_COMMAND_EVENT_CHAR_UUID, ignoreCase = true)
                }
            }
            if (service == null) {
                logToEditText("Service with characteristic $PYBRICKS_COMMAND_EVENT_CHAR_UUID not found.")
                gatt.disconnect()
                return
            }
            // Service characteristic
            val characteristic = service.characteristics.find { c ->
                c.uuid.toString()
                    .equals(PYBRICKS_COMMAND_EVENT_CHAR_UUID, ignoreCase = true)
            }
            if (characteristic == null) {
                logToEditText("Characteristic $PYBRICKS_COMMAND_EVENT_CHAR_UUID not found.")
                gatt.disconnect()
                return
            }
            // Check if characteristic is writable and notifiable
            val props = characteristic.properties
            val canWrite =
                (props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
            val canNotify =
                (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
            logToEditText("Characteristic properties: $props (WRITE=$canWrite, NOTIFY=$canNotify)")
            if (!canWrite) {
                logToEditText("Characteristic is not writable!")
                gatt.disconnect()
                return
            }
            // Enable notifications if possible
            if (canNotify) {
                // Call callback to set characteristic
                characteristicSetter(gatt, characteristic)
                val setNotify =
                    gatt.setCharacteristicNotification(characteristic, true)
                logToEditText("Set notification: $setNotify")
                // Descriptor for enabling notification (standard CCCD)
                val cccd =
                    characteristic.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
                if (cccd != null) {
                    cccd.value =
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    gatt.writeDescriptor(cccd)
                }
            } else {
                logToEditText("Characteristic does not support NOTIFY, cannot wait for 'rdy'.")
                gatt.disconnect()
            }
        } else {
            logToEditText("Service discovery failed with status $status")
            gatt.disconnect()
        }
    }


    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun onDescriptorWrite(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        status: Int
    ) {
        super.onDescriptorWrite(gatt, descriptor, status)
        if (status == BluetoothGatt.GATT_SUCCESS) {
            logToEditText("Notification enabled, waiting for 'rdy' from device...")
        } else {
            logToEditText("Failed to enable notifications, status: $status")
            gatt.disconnect()
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    @Deprecated("Deprecated in Java")
    override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic
    ) {
        super.onCharacteristicChanged(gatt, characteristic)
        val value = characteristic.value
        val str = value?.toString(Charsets.UTF_8) ?: ""
        logToEditText("Received from device: $str")
        if (!readyReceived && str.contains("rdy")) {
            readyReceived = true
            logToEditText("'rdy' received, sending test command...")
            // TODO: This should be pulled out to a separate function - in MainActivity probably
            // Send test command after receiving 'rdy'
            characteristic.writeType =
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            // Send bytes: char 0x06 + string "f050" - forward with power of 50
            val testCommand = byteArrayOf(
                0x06,
                'f'.code.toByte(),
                '0'.code.toByte(),
                '5'.code.toByte(),
                '0'.code.toByte()
            )
            characteristic.setValue(testCommand)
            val writeResult = gatt.writeCharacteristic(characteristic)
            logToEditText("Sent test command to device: $writeResult")
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun onCharacteristicWrite(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        status: Int
    ) {
        super.onCharacteristicWrite(gatt, characteristic, status)
        if (status == BluetoothGatt.GATT_SUCCESS) {
            logToEditText("Command sent successfully.")
            // TODO: some callback here?
        } else {
            logToEditText("Failed to send command, status: $status")
        }
//        gatt.disconnect()
    }

}
