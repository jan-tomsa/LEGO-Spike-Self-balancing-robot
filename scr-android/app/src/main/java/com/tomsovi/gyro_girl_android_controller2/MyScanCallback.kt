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
    companion object {
        private const val TAG = "MyScanCallback"
    }

    private lateinit var characteristic: BluetoothGattCharacteristic
    private lateinit var gatt: BluetoothGatt
    private val targetActivity: Context
    private var logMessage: (String) -> Unit = { _ -> }
    private var characteristicSetter: (BluetoothGatt, BluetoothGattCharacteristic) -> Unit
    private var readyReceiver: (BluetoothGatt, BluetoothGattCharacteristic) -> Unit
    private var bluetoothLeScanner: BluetoothLeScanner? = null
    private var isConnecting = false // Prevent multiple connection attempts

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

    @RequiresPermission(allOf = [Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT])
    override fun onScanResult(callbackType: Int, result: ScanResult?) {
        try {
            Log.d(TAG, "onScanResult callback called! callbackType=$callbackType")
            logMessage("onScanResult callback called!")

            super.onScanResult(callbackType, result)

            if (result == null) {
                logMessage("ScanResult is null!")
                return
            }

            val device = result.device
            if (device == null) {
                logMessage("BluetoothDevice in result is null!")
                return
            }

            val name = device.name ?: "(no name)"
            val address = device.address ?: "(no address)"
            val rssi = result.rssi

            logMessage("Device found: $address name: '$name' RSSI: $rssi dBm")

            // Log scan record info if available
            result.scanRecord?.let { scanRecord ->
                val deviceName = scanRecord.deviceName
                val txPowerLevel = scanRecord.txPowerLevel
                logMessage("  ScanRecord - Name: '$deviceName', TxPower: $txPowerLevel")
            }

            // Process the device
            scanForDevice(this.bluetoothLeScanner, logMessage)(device)
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onScanResult: ${e.message}", e)
            logMessage("Exception in onScanResult: ${e.message}")
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun onBatchScanResults(results: List<ScanResult?>) {
        try {
            Log.d(TAG, "onBatchScanResults callback called! Count: ${results.size}")
            logMessage("onBatchScanResults callback called! Count: ${results.size}")

            super.onBatchScanResults(results)

            for ((index, result) in results.withIndex()) {
                try {
                    if (result == null) {
                        logMessage("Batch[$index]: ScanResult is null")
                        continue
                    }

                    val device = result.device
                    if (device == null) {
                        logMessage("Batch[$index]: BluetoothDevice is null")
                        continue
                    }

                    val name = device.name ?: "(no name)"
                    val address = device.address ?: "(no address)"
                    val rssi = result.rssi

                    logMessage("Batch[$index]: $address name: '$name' RSSI: $rssi dBm")

                    // Process each device
                    scanForDevice(this.bluetoothLeScanner, logMessage)(device)
                } catch (e: Exception) {
                    Log.e(TAG, "Exception processing batch result $index: ${e.message}", e)
                    logMessage("Exception processing batch result $index: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onBatchScanResults: ${e.message}", e)
            logMessage("Exception in onBatchScanResults: ${e.message}")
        }
    }

    override fun onScanFailed(errorCode: Int) {
        try {
            Log.e(TAG, "onScanFailed callback called! errorCode=$errorCode")
            logMessage("onScanFailed callback called!")

            super.onScanFailed(errorCode)

            val errorMsg = when (errorCode) {
                SCAN_FAILED_ALREADY_STARTED -> "SCAN_FAILED_ALREADY_STARTED"
                SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "SCAN_FAILED_APPLICATION_REGISTRATION_FAILED"
                SCAN_FAILED_FEATURE_UNSUPPORTED -> "SCAN_FAILED_FEATURE_UNSUPPORTED"
                SCAN_FAILED_INTERNAL_ERROR -> "SCAN_FAILED_INTERNAL_ERROR"
                else -> "Unknown error code: $errorCode"
            }

            val msg = "Scan failed: $errorCode ($errorMsg)"
            Log.e(TAG, msg)
            logMessage(msg)
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onScanFailed: ${e.message}", e)
            logMessage("Exception in onScanFailed: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    private fun scanForDevice(
        bluetoothLeScanner: BluetoothLeScanner?,
        logToEditText: (String) -> Unit
    ): (android.bluetooth.BluetoothDevice) -> Unit {
        return deviceProcessor@{ device ->
            try {
                val deviceName = device.name
                val deviceAddress = device.address

                logToEditText("Processing device: name='$deviceName', address='$deviceAddress'")

                if (deviceName == HUB_NAME) {
                    if (isConnecting) {
                        logToEditText("Already connecting to a device, ignoring duplicate...")
                        return@deviceProcessor
                    }

                    isConnecting = true
                    val msg = "Target device found: $deviceName - $deviceAddress"
                    Log.d(TAG, msg)
                    logToEditText(msg)

                    // Stop scanning immediately to prevent duplicate connections
                    try {
                        bluetoothLeScanner?.stopScan(this)
                        logToEditText("Scan stopped after finding target device")
                    } catch (e: Exception) {
                        Log.e(TAG, "Error stopping scan: ${e.message}", e)
                        logToEditText("Error stopping scan: ${e.message}")
                    }

                    try {
                        val callback = MyBluetoothGattCallback(
                            logToEditText,
                            characteristicSetter,
                            readyReceiver,
                            targetActivity as? MainActivity
                        )

                        logToEditText("Attempting to connect to GATT server...")

                        // Connect to the GATT server on the device
                        val gattResult = device.connectGatt(this.targetActivity, false, callback)

                        if (gattResult != null) {
                            logToEditText("GATT connection initiated successfully")
                            Log.d(TAG, "GATT connection initiated for device: $deviceAddress")
                        } else {
                            logToEditText("Failed to initiate GATT connection!")
                            Log.e(TAG, "connectGatt returned null for device: $deviceAddress")
                            isConnecting = false
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Exception during GATT connection: ${e.message}", e)
                        logToEditText("Exception during GATT connection: ${e.message}")
                        isConnecting = false
                    }
                } else {
                    // Not the target device, just log it
                    logToEditText("Device '$deviceName' is not the target device '$HUB_NAME'")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Exception in scanForDevice lambda: ${e.message}", e)
                logToEditText("Exception processing device: ${e.message}")
                isConnecting = false
            }
        }
    }

    // Reset connection state (call this if connection fails)
    fun resetConnectionState() {
        isConnecting = false
        Log.d(TAG, "Connection state reset")
    }
}