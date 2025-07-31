package com.tomsovi.gyro_girl_android_controller2

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.util.Log
import androidx.annotation.RequiresPermission
import com.tomsovi.gyro_girl_android_controller2.MainActivity.Companion.HUB_NAME

class MyScanCallback : ScanCallback {
    private lateinit var characteristic: BluetoothGattCharacteristic
    private lateinit var gatt: BluetoothGatt
    private val targetActivity: Context
    private var logMessage: (String) -> Unit = { _ -> }
    private var characteristicSetter: (BluetoothGatt, BluetoothGattCharacteristic) -> Unit
    private var readyReceiver: (BluetoothGatt, BluetoothGattCharacteristic) -> Unit
    private var bluetoothLeScanner: BluetoothLeScanner? = null

    constructor(
        logger: (String) -> Unit,
        bluetoothLeScanner: BluetoothLeScanner?,
        targetActivity: Context,
        characteristicSetter: (BluetoothGatt, BluetoothGattCharacteristic) -> Unit,
        readyReceiver: (BluetoothGatt, BluetoothGattCharacteristic) -> Unit
    ) {
        this.logMessage = logger
        this.bluetoothLeScanner = bluetoothLeScanner
        this.targetActivity = targetActivity
        this.characteristicSetter = characteristicSetter
        this.readyReceiver = readyReceiver
    }

    /** * Callback for Bluetooth LE scan results.
     * This class extends ScanCallback to handle scan results and scan failures.
     * It logs the results to an EditText view.
     * @param bluetoothLeScanner The Bluetooth LE scanner to use for scanning.
     * @param logMessage A lambda function to log messages to an EditText view.
     */

    @RequiresPermission(allOf = [Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT])
    override fun onScanResult(callbackType: Int, result: ScanResult?) {
        logMessage("onScanResult callback called!")
        super.onScanResult(callbackType, result)
        if (result == null) {
            logMessage("ScanResult is null!")
        } else {
            val name = result.device?.name ?: "(no name)"
            logMessage("Device found: ${result.device?.address} name: $name")
        }
        result?.device?.let(scanForDevice(this.bluetoothLeScanner, logMessage))
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun onBatchScanResults(results: List<ScanResult?>) {
        logMessage("onBatchScanResults callback called! Count: ${results.size}")
        for (result in results) {
            val name = result?.device?.name ?: "(no name)"
            logMessage("Batch: ${result?.device?.address} name: $name")
        }
    }

    override fun onScanFailed(errorCode: Int) {
        logMessage("onScanFailed callback called!")
        super.onScanFailed(errorCode)
        val msg = "Scan failed: $errorCode"
        Log.e("BLE", msg)
        logMessage(msg)
    }

    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    private fun scanForDevice(bluetoothLeScanner: BluetoothLeScanner?, logToEditText: (String) -> Unit): (android.bluetooth.BluetoothDevice) -> Unit {
        return { device ->
            if (device.name == HUB_NAME) {
                val msg = "Device found: ${device.name} - ${device.address}"
                Log.d("BLE", msg)
                logToEditText(msg)
                bluetoothLeScanner?.stopScan(this)

                val callback = MyBluetoothGattCallback(
                    logToEditText,
                    characteristicSetter,
                    readyReceiver)

                // Connect to the GATT server on the device
                device.connectGatt(this.targetActivity, false, callback)
            }
        }

    }
}