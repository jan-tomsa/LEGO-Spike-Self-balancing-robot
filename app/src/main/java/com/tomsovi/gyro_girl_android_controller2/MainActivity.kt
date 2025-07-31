package com.tomsovi.gyro_girl_android_controller2

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat
import kotlin.reflect.KFunction1

class MainActivity : ComponentActivity() {
    companion object {
        const val PYBRICKS_COMMAND_EVENT_CHAR_UUID = "c5f50002-8280-46da-89f4-6d8051e4aeef"
        const val HUB_NAME = "Spajk-brick"
    }

    private lateinit var logMessage: KFunction1<String, Unit>
    private lateinit var gatt: BluetoothGatt
    private lateinit var characteristic: BluetoothGattCharacteristic
    private var bluetoothLeScanner: BluetoothLeScanner? = null
    private var scanCallback: ScanCallback? = null

    private var fwdBckwdPower = 0 // Power for forward/backward movement
    private var leftRightAngle = 0 // Angle for left/right steering

    // Added: launcher for requesting multiple permissions
    @SuppressLint("MissingPermission")
    private val permissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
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

        // Widget references
        val btTest = findViewById<Button>(R.id.btConnect)
        val btScan = findViewById<Button>(R.id.btScan) // New Scan button
        val editTextText = findViewById<EditText>(R.id.editTextText)
        val seekBar = findViewById<SeekBar>(R.id.seekBar)
        val editTextText2 = findViewById<EditText>(R.id.editTextText2)
        val seekBar2 = findViewById<SeekBar>(R.id.seekBar2)
        val editTextTextMultiLine = findViewById<EditText>(R.id.editTextTextMultiLine)

        // Helper function for logging to EditText
        fun logToEditText(msg: String) {
            editTextTextMultiLine.append(msg + "\n")
        }

        logMessage = ::logToEditText // Set the logger function

        // Check if required permissions are in the manifest
        val manifestPerms = listOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        val pm = packageManager
        val manifestLog = manifestPerms.joinToString("\n") { perm ->
            "$perm in manifest: " +
                    (pm.getPackageInfo(
                        packageName,
                        PackageManager.GET_PERMISSIONS
                    ).requestedPermissions?.contains(perm) == true)
        }
        logMessage("Manifest permissions check:\n$manifestLog\n")

        // Check if location is enabled
        val locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        val isLocationEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        logMessage("Location enabled: $isLocationEnabled\n")

        // Initialize BLE scanner after Bluetooth check
        val bluetoothManager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        val bluetoothAdapter = bluetoothManager.adapter
        if (bluetoothAdapter == null) {
            logMessage("bluetoothAdapter is null in onCreate!\n")
        } else if (!bluetoothAdapter.isEnabled) {
            logToEditText("Bluetooth is not enabled in onCreate!\n")
        } else {
            bluetoothLeScanner = bluetoothAdapter.bluetoothLeScanner
            if (bluetoothLeScanner == null) {
                logMessage("bluetoothLeScanner is null in onCreate!\n")
            }
        }

        // When the button is clicked, set the text of the first EditText to "Hello World!"
        btTest.setOnClickListener {
            logMessage("Connecting...")
            startBleConnection(::logToEditText)
        }

        // Scan button functionality: scan all BLE devices and display their names
        btScan.setOnClickListener {
            logMessage("Scanning for BLE devices...\n")
            scanAllBleDevices { name, address ->
                logMessage("Device: $name ($address)\n")
            }
        }

        // Set up seekBar listener to update fwdBckwdPower
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                fwdBckwdPower = (progress - 50) * 2
                editTextText.setText(fwdBckwdPower.toString())
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // Set up seekBar listener to update leftRightAngle
        seekBar2.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                leftRightAngle = ((progress - 50) * (90.0 / 50)).toInt() // Scale to -90 to +90
                editTextText2.setText(leftRightAngle.toString())
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun characteristicSetter(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic
    ) {
        this.gatt = gatt
        this.characteristic = characteristic
        Log.d("BLE", "Characteristic set: ${characteristic.uuid}")
        logMessage("###### Characteristic set: ${characteristic.uuid}")
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun readyReceiver(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic
    ) {
        Log.d("BLE", "Ready received")
        logMessage("@@@@@@ Ready received @@@@@@")
        logMessage("'rdy' received, sending test command...")
        // Send test command after receiving 'rdy'
        characteristic.writeType =
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        // Send bytes: char 0x06 + string "f050" - forward with power of 50
//        val command = "f050"
        val command = genCommand(fwdBckwdPower)
        logMessage("Generated command: $command")
        val testCommand = encodeCommand(command)
        characteristic.setValue(testCommand)
        val writeResult = gatt.writeCharacteristic(characteristic)
        logMessage("Sent test command to device: $writeResult")
    }

    private fun genCommand(fwdBckwdPower: Int): String {
        // Generate command based on fwdBckwdPower
        // Example: "f050" for forward with power 50, "b050" for backward with power 50
        // This is a placeholder implementation, adjust as needed
        if (fwdBckwdPower >= 0) {
            return "f${fwdBckwdPower.toString().padStart(3, '0')}"
        }
        return "b${(-fwdBckwdPower).toString().padStart(3, '0')}"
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
        val bluetoothManager = getSystemService(BLUETOOTH_SERVICE) as? BluetoothManager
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
        val hasScanPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.BLUETOOTH_SCAN
        ) == PackageManager.PERMISSION_GRANTED
        val hasConnectPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
        logMessage("BLUETOOTH_SCAN permission: $hasScanPerm, BLUETOOTH_CONNECT permission: $hasConnectPerm")
        if (!hasScanPerm || !hasConnectPerm) {
            val msg = "Insufficient permissions for BLE scan!"
            Log.e("BLE", msg)
            logToEditText(msg)
            return
        }
        logMessage("Runtime permissions check:")
        val perms = listOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        perms.forEach {
            logToEditText(
                "$it: " + (ContextCompat.checkSelfPermission(
                    this,
                    it
                ) == PackageManager.PERMISSION_GRANTED)
            )
        }
        logMessage("Calling bluetoothLeScanner.startScan with settings...")
        try {
            val scanFilters = listOf<ScanFilter>()
            val scanSettings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            if (scanCallback == null) {
                // SUPER IMPORTANT CALLBACK INITIALIZATION
                scanCallback = MyScanCallback(
                    logger = logToEditText,
                    bluetoothLeScanner,
                    this@MainActivity,
                    characteristicSetter = this::characteristicSetter,
                    readyReceiver = this::readyReceiver
                )
            }
            // Start the scan with the provided filters, settings and callback !!!!!!!!!!!!!!!!!!!!
            bluetoothLeScanner?.startScan(scanFilters, scanSettings, scanCallback!!)
            logMessage("startScan (with settings) called.")
        } catch (e: Exception) {
            val msg = "Exception during startScan: ${e.message}"
            Log.e("BLE", msg, e)
            logMessage(msg)
        }
    }

    //// END OF MAIN ACTIVITY CODE ////

    private fun requestBluetoothPermissionsIfNeeded() {
        val permissions = mutableListOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT
        )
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

private fun encodeCommand(command: String): ByteArray {
    // Compose byte array: 0x06 followed by bytes of the command string
    val commandBytes = command.toByteArray()
    return byteArrayOf(0x06) + commandBytes
}
