package com.tomsovi.gyro_girl_android_controller2

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    companion object {
        const val PYBRICKS_COMMAND_EVENT_CHAR_UUID = "c5f50002-8280-46da-89f4-6d8051e4aeef"
        const val HUB_NAME = "Spajk-brick"
        private const val REQUEST_BLUETOOTH_PERMISSIONS = 1
    }

    private var bluetoothLeScanner: BluetoothLeScanner? = null
    private var scanCallback: ScanCallback? = null

    // Added: launcher for requesting multiple permissions
    @SuppressLint("MissingPermission")
    private val permissionsLauncher =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val editTextTextMultiLine = findViewById<EditText>(R.id.editTextTextMultiLine)
            fun logToEditText(msg: String) {
                editTextTextMultiLine.append(msg + "\n")
            }
            if (permissions.all { it.value }) {
                // All permissions granted
                startBleConnection(::logToEditText)
            } else {
                val msg = "Required Bluetooth permission was not granted."
                Log.e("BLE", msg)
                logToEditText(msg)
            }
        }

    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout) // use layout.xml

        // Check if required permissions are in the manifest
        val manifestPerms = listOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        val pm = packageManager
        val manifestLog = manifestPerms.joinToString("\n") { perm ->
            "$perm in manifest: " +
            (pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.contains(perm) == true)
        }
        val editTextTextMultiLine = findViewById<EditText>(R.id.editTextTextMultiLine)
        editTextTextMultiLine.append("Manifest permissions check:\n$manifestLog\n")

        // Check if location is enabled
        val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val isLocationEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        editTextTextMultiLine.append("Location enabled: $isLocationEnabled\n")

        val btTest = findViewById<Button>(R.id.btConnect)
        val btScan = findViewById<Button>(R.id.btScan) // New Scan button
        val editTextText = findViewById<EditText>(R.id.editTextText)
        val seekBar = findViewById<SeekBar>(R.id.seekBar)
        val editTextText2 = findViewById<EditText>(R.id.editTextText2)
        val seekBar2 = findViewById<SeekBar>(R.id.seekBar2)
//        val editTextTextMultiLine = findViewById<EditText>(R.id.editTextTextMultiLine)

        // Helper function for logging to EditText
        fun logToEditText(msg: String) {
            editTextTextMultiLine.append(msg + "\n")
        }

        // Initialize BLE scanner after Bluetooth check
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val bluetoothAdapter = bluetoothManager.adapter
        if (bluetoothAdapter == null) {
            editTextTextMultiLine.append("bluetoothAdapter is null in onCreate!\n")
        } else if (!bluetoothAdapter.isEnabled) {
            editTextTextMultiLine.append("Bluetooth is not enabled in onCreate!\n")
        } else {
            bluetoothLeScanner = bluetoothAdapter.bluetoothLeScanner
            if (bluetoothLeScanner == null) {
                editTextTextMultiLine.append("bluetoothLeScanner is null in onCreate!\n")
            }
        }

        // Start scan at activity start
        // startBleScan(::logToEditText)

        // When the button is clicked, set the text of the first EditText to "Hello World!"
        btTest.setOnClickListener {
            // editTextText.setText("Hello World!")
            // editTextText2.setText(PYBRICKS_COMMAND_EVENT_CHAR_UUID)
            logToEditText("Connecting...")
            startBleConnection(::logToEditText)
        }

        // Scan button functionality: scan all BLE devices and display their names
        btScan.setOnClickListener {
            editTextTextMultiLine.append("Scanning for BLE devices...\n")
            scanAllBleDevices { name, address ->
                editTextTextMultiLine.append("Device: $name ($address)\n")
            }
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    private fun startBleConnection(logToEditText: (String) -> Unit) {
        logToEditText("Starting BLE scan...")
        if (bluetoothLeScanner == null) {
            val msg = "bluetoothLeScanner is null!"
            Log.e("BLE", msg)
            logToEditText(msg)
            return
        }
        // Stop any previous scan before starting a new one
        if (scanCallback != null) {
            bluetoothLeScanner?.stopScan(scanCallback)
            logToEditText("Previous scan stopped by stopScan.")
        }
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val bluetoothAdapter = bluetoothManager?.adapter
        if (bluetoothAdapter == null) {
            val msg = "bluetoothAdapter is null!"
            Log.e("BLE", msg)
            logToEditText(msg)
            return
        }
        if (!bluetoothAdapter.isEnabled) {
            val msg = "Bluetooth is not enabled!"
            Log.e("BLE", msg)
            logToEditText(msg)
            return
        }
        val hasScanPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        val hasConnectPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        logToEditText("BLUETOOTH_SCAN permission: $hasScanPerm, BLUETOOTH_CONNECT permission: $hasConnectPerm")
        if (!hasScanPerm || !hasConnectPerm) {
            val msg = "Insufficient permissions for BLE scan!"
            Log.e("BLE", msg)
            logToEditText(msg)
            return
        }
        logToEditText("Runtime permissions check:")
        val perms = listOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        perms.forEach {
            logToEditText("$it: " + (ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED))
        }
        logToEditText("Calling bluetoothLeScanner.startScan with settings...")
        try {
            val scanFilters = listOf<ScanFilter>()
            val scanSettings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            if (scanCallback == null) {
                scanCallback = object : ScanCallback() {
                    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
                    override fun onScanResult(callbackType: Int, result: ScanResult?) {
                        logToEditText("onScanResult callback called!")
                        super.onScanResult(callbackType, result)
                        if (result == null) {
                            logToEditText("ScanResult is null!")
                        } else {
                            val name = result.device?.name ?: "(no name)"
                            logToEditText("Device found: ${result.device?.address} name: $name")
                        }
                        result?.device?.let(scanForDevice(bluetoothLeScanner, logToEditText))
                    }
                    override fun onBatchScanResults(results: List<ScanResult?>) {
                        logToEditText("onBatchScanResults callback called! Count: ${results.size}")
                        for (result in results) {
                            val name = result?.device?.name ?: "(no name)"
                            logToEditText("Batch: ${result?.device?.address} name: $name")
                        }
                    }
                    override fun onScanFailed(errorCode: Int) {
                        logToEditText("onScanFailed callback called!")
                        super.onScanFailed(errorCode)
                        val msg = "Scan failed: $errorCode"
                        Log.e("BLE", msg)
                        logToEditText(msg)
                    }
                }
            }
            bluetoothLeScanner?.startScan(scanFilters, scanSettings, scanCallback!!)
            logToEditText("startScan (with settings) called.")
        } catch (e: Exception) {
            val msg = "Exception during startScan: ${e.message}"
            Log.e("BLE", msg, e)
            logToEditText(msg)
        }
    }

    @SuppressLint("MissingPermission")
    @androidx.annotation.RequiresPermission(android.Manifest.permission.BLUETOOTH_SCAN)
    private fun ScanCallback.scanForDevice(bluetoothLeScanner: BluetoothLeScanner?, logToEditText: (String) -> Unit): (BluetoothDevice) -> Unit =
    { device ->
        if (device.name == HUB_NAME) {
            val msg = "Device found: ${device.name} - ${device.address}"
            Log.d("BLE", msg)
            logToEditText(msg)
            bluetoothLeScanner?.stopScan(this)

            val callback = object : android.bluetooth.BluetoothGattCallback() {
                var readyReceived = false

                override fun onConnectionStateChange(
                    gatt: android.bluetooth.BluetoothGatt,
                    status: Int,
                    newState: Int
                ) {
                    super.onConnectionStateChange(gatt, status, newState)
                    if (newState == android.bluetooth.BluetoothProfile.STATE_CONNECTED) {
                        logToEditText("Connected to GATT server, discovering services...")
                        gatt.discoverServices()
                    } else if (newState == android.bluetooth.BluetoothProfile.STATE_DISCONNECTED) {
                        logToEditText("Disconnected from GATT server.")
                        gatt.close()
                    }
                }

                override fun onServicesDiscovered(
                    gatt: android.bluetooth.BluetoothGatt,
                    status: Int
                ) {
                    super.onServicesDiscovered(gatt, status)
                    if (status == android.bluetooth.BluetoothGatt.GATT_SUCCESS) {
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
                            (props and android.bluetooth.BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
                        val canNotify =
                            (props and android.bluetooth.BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                        logToEditText("Characteristic properties: $props (WRITE=$canWrite, NOTIFY=$canNotify)")
                        if (!canWrite) {
                            logToEditText("Characteristic is not writable!")
                            gatt.disconnect()
                            return
                        }
                        // Enable notifications if possible
                        if (canNotify) {
                            val setNotify = gatt.setCharacteristicNotification(characteristic, true)
                            logToEditText("Set notification: $setNotify")
                            // Descriptor for enabling notification (standard CCCD)
                            val cccd =
                                characteristic.getDescriptor(java.util.UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
                            if (cccd != null) {
                                cccd.value =
                                    android.bluetooth.BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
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

                override fun onDescriptorWrite(
                    gatt: android.bluetooth.BluetoothGatt,
                    descriptor: android.bluetooth.BluetoothGattDescriptor,
                    status: Int
                ) {
                    super.onDescriptorWrite(gatt, descriptor, status)
                    if (status == android.bluetooth.BluetoothGatt.GATT_SUCCESS) {
                        logToEditText("Notification enabled, waiting for 'rdy' from device...")
                    } else {
                        logToEditText("Failed to enable notifications, status: $status")
                        gatt.disconnect()
                    }
                }

                override fun onCharacteristicChanged(
                    gatt: android.bluetooth.BluetoothGatt,
                    characteristic: android.bluetooth.BluetoothGattCharacteristic
                ) {
                    super.onCharacteristicChanged(gatt, characteristic)
                    val value = characteristic.value
                    val str = value?.toString(Charsets.UTF_8) ?: ""
                    logToEditText("Received from device: $str")
                    if (!readyReceived && str.contains("rdy")) {
                        readyReceived = true
                        logToEditText("'rdy' received, sending test command...")
                        // Send test command after receiving 'rdy'
                        characteristic.writeType =
                            android.bluetooth.BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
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

                override fun onCharacteristicWrite(
                    gatt: android.bluetooth.BluetoothGatt,
                    characteristic: android.bluetooth.BluetoothGattCharacteristic,
                    status: Int
                ) {
                    super.onCharacteristicWrite(gatt, characteristic, status)
                    if (status == android.bluetooth.BluetoothGatt.GATT_SUCCESS) {
                        logToEditText("Command sent successfully.")
                    } else {
                        logToEditText("Failed to send command, status: $status")
                    }
                    gatt.disconnect()
                }
            }
            device.connectGatt(this@MainActivity, false, callback)
        }
    }

    //// END OF MAIN ACTIVITY CODE ////

    private fun requestBluetoothPermissionsIfNeeded() {
        val permissions = mutableListOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT
        )
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
            permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        val notGranted = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (notGranted.isNotEmpty()) {
            // Use the new launcher instead of ActivityCompat.requestPermissions
            permissionsLauncher.launch(notGranted.toTypedArray())
        }
    }

    // Scan all BLE devices and call onDeviceFound for each found device
    @SuppressLint("MissingPermission")
    private fun scanAllBleDevices(onDeviceFound: (name: String, address: String) -> Unit) {
        if (bluetoothLeScanner == null) {
            onDeviceFound("bluetoothLeScanner is null!", "")
            return
        }
        // Stop any previous scan
        if (scanCallback != null) {
            bluetoothLeScanner?.stopScan(scanCallback)
        }
        scanCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult?) {
                super.onScanResult(callbackType, result)
                val device = result?.device
                val name = device?.name ?: "(no name)"
                val address = device?.address ?: ""
                onDeviceFound(name, address)
            }
            override fun onBatchScanResults(results: List<ScanResult?>) {
                super.onBatchScanResults(results)
                for (result in results) {
                    val device = result?.device
                    val name = device?.name ?: "(no name)"
                    val address = device?.address ?: ""
                    onDeviceFound(name, address)
                }
            }
            override fun onScanFailed(errorCode: Int) {
                super.onScanFailed(errorCode)
                onDeviceFound("Scan failed: $errorCode", "")
            }
        }
        val scanSettings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        bluetoothLeScanner?.startScan(null, scanSettings, scanCallback!!)
    }

}