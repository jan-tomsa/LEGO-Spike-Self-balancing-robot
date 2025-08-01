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
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Button
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresPermission
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.reflect.KFunction1

class MainActivity : ComponentActivity() {
    companion object {
        const val PYBRICKS_COMMAND_EVENT_CHAR_UUID = "c5f50002-8280-46da-89f4-6d8051e4aeef"
        const val HUB_NAME = "Pybricks Hub" // TODO: Change from hardcoded to dynamic scan
        private const val TAG = "MainActivity"
    }

    private lateinit var logMessage: KFunction1<String, Unit>
    private var gatt: BluetoothGatt? = null
    private var characteristic: BluetoothGattCharacteristic? = null
    private var bluetoothLeScanner: BluetoothLeScanner? = null
    private var scanCallback: ScanCallback? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var fwdBckwdPower = 0 // Power for forward/backward movement
    private var leftRightAngle = 0 // Angle for left/right steering

    // Track connection state to prevent operations on disconnected GATT
    private var isConnected = false
    private var isReady = false

    // Added: launcher for requesting multiple permissions
    @SuppressLint("MissingPermission")
    private val permissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            try {
                val editTextTextMultiLine = findViewById<EditText>(R.id.editTextTextMultiLine)
                fun logToEditText(msg: String) {
                    mainHandler.post {
                        try {
                            editTextTextMultiLine.append(msg + "\n")
                            Log.d(TAG, msg)
                        } catch (e: Exception) {
                            Log.e(TAG, "Error logging to EditText: ${e.message}", e)
                        }
                    }
                }
                if (permissions.all { it.value }) {
                    // All permissions granted
                    logToEditText("All permissions granted, starting BLE connection...")
                    startBleConnection(::logToEditText)
                } else {
                    val msg = "Required Bluetooth permission was not granted."
                    Log.e(TAG, msg)
                    logToEditText(msg)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Exception in permissions launcher: ${e.message}", e)
            }
        }

    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            setContentView(R.layout.layout) // use layout.xml

            // Widget references
            val btTest = findViewById<Button>(R.id.btConnect)
            val btScan = findViewById<Button>(R.id.btScan) // New Scan button
            val editTextText = findViewById<EditText>(R.id.editTextText)
            val editTextText2 = findViewById<EditText>(R.id.editTextText2)
            val editTextTextMultiLine = findViewById<EditText>(R.id.editTextTextMultiLine)
            val joystickView = findViewById<ComposeView>(R.id.joystickView)

            // Helper function for logging to EditText with error handling
            fun logToEditText(msg: String) {
                mainHandler.post {
                    try {
                        editTextTextMultiLine.append(msg + "\n")
                        Log.d(TAG, msg)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error logging to EditText: ${e.message}", e)
                    }
                }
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
                logMessage("Bluetooth is not enabled in onCreate!\n")
            } else {
                bluetoothLeScanner = bluetoothAdapter.bluetoothLeScanner
                if (bluetoothLeScanner == null) {
                    logMessage("bluetoothLeScanner is null in onCreate!\n")
                }
            }

            // When the button is clicked, set the text of the first EditText to "Hello World!"
            btTest.setOnClickListener {
                try {
                    if (selected_hub_id == null) {
                        logMessage("No hub selected! Please scan and select a hub first.")
                        return@setOnClickListener
                    }
                    logMessage("Connect button clicked - Connecting to ${selected_hub_id!!.first} (${selected_hub_id!!.second})...")
                    startBleConnectionToAddress(::logToEditText, selected_hub_id!!.second)
                } catch (e: Exception) {
                    logMessage("Exception in connect button click: ${e.message}")
                    Log.e(TAG, "Exception in connect button click", e)
                }
            }

            // Scan button functionality: scan all BLE devices and display their names
            btScan.setOnClickListener {
                try {
                    logMessage("Scan button clicked - Scanning for BLE devices...\n")
                    foundDevices.clear()
                    val scanDurationMs = 5000L // Default scan duration
                    var scanStopped = false
                    val namedHubFound = { foundDevices.any { it.first.contains("Pybricks Hub", ignoreCase = true) } }
                    // Custom scan callback
                    scanCallback = object : ScanCallback() {
                        override fun onScanResult(callbackType: Int, result: ScanResult?) {
                            super.onScanResult(callbackType, result)
                            val device = result?.device
                            val name = device?.name ?: "(no name)"
                            val address = device?.address ?: ""
                            if (address.isNotEmpty() && foundDevices.none { it.second == address }) {
                                foundDevices.add(Pair(name, address))
                                logMessage("Found device: $name ($address)")
                                // If named hub found, stop scan early
                                if (name.contains("Pybricks Hub", ignoreCase = true) && !scanStopped) {
                                    scanStopped = true
                                    bluetoothLeScanner?.stopScan(this)
                                    logMessage("Named hub found, stopping scan early.")
                                    mainHandler.post {
                                        showDeviceSelectionDialog(foundDevices) {
                                            selected_hub_id = it
                                            logMessage("Selected hub: ${it.first} (${it.second})")
                                        }
                                    }
                                }
                            }
                        }
                        override fun onBatchScanResults(results: List<ScanResult?>) {
                            super.onBatchScanResults(results)
                            for (result in results) {
                                val device = result?.device
                                val name = device?.name ?: "(no name)"
                                val address = device?.address ?: ""
                                if (address.isNotEmpty() && foundDevices.none { it.second == address }) {
                                    foundDevices.add(Pair(name, address))
                                    logMessage("Found device: $name ($address)")
                                }
                            }
                        }
                        override fun onScanFailed(errorCode: Int) {
                            super.onScanFailed(errorCode)
                            logMessage("Scan failed: $errorCode")
                        }
                    }
                    val scanSettings = ScanSettings.Builder()
                        .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                        .build()
                    bluetoothLeScanner?.startScan(null, scanSettings, scanCallback!!)
                    // Timer to stop scan after period if not stopped early
                    mainHandler.postDelayed({
                        if (!scanStopped) {
                            scanStopped = true
                            bluetoothLeScanner?.stopScan(scanCallback!!)
                            logMessage("Scan period ended, showing dialog.")
                            showDeviceSelectionDialog(foundDevices) {
                                selected_hub_id = it
                                logMessage("Selected hub: ${it.first} (${it.second})")
                            }
                        }
                    }, scanDurationMs)
                } catch (e: Exception) {
                    logMessage("Exception in scan button click: ${e.message}")
                    Log.e(TAG, "Exception in scan button click", e)
                }
            }

            // --- Joystick Compose integration ---
            joystickView.setContent {
                JoystickApp { dx, dy ->
                    // dx: left-right, dy: forward-backward
                    leftRightAngle = (dx * 0.9).toInt() // -100..100 -> -90..90
                    fwdBckwdPower = dy.toInt() // -100..100
                    editTextText2.setText(leftRightAngle.toString())
                    editTextText.setText(fwdBckwdPower.toString())
                    if (isConnected && isReady) {
                        sendMotorCommand()
                    }
                }
            }
            // --- End Joystick integration ---
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onCreate: ${e.message}", e)
        }
    }

    @SuppressLint("MissingPermission")
    override fun onDestroy() {
        super.onDestroy()
        try {
            // Clean up BLE resources
            scanCallback?.let { callback ->
                bluetoothLeScanner?.stopScan(callback)
            }
            gatt?.let { gattInstance ->
                if (isConnected) {
                    gattInstance.disconnect()
                }
                gattInstance.close()
            }
            logMessage("Resources cleaned up in onDestroy")
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onDestroy: ${e.message}", e)
        }
    }

    private fun characteristicSetter(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic
    ) {
        try {
            this.gatt = gatt
            this.characteristic = characteristic
            Log.d(TAG, "Characteristic set: ${characteristic.uuid}")
            logMessage("###### Characteristic set: ${characteristic.uuid}")
        } catch (e: Exception) {
            Log.e(TAG, "Exception in characteristicSetter: ${e.message}", e)
            logMessage("Exception in characteristicSetter: ${e.message}")
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun readyReceiver(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic
    ) {
        try {
            Log.d(TAG, "Ready received")
            logMessage("@@@@@@ Ready received @@@@@@")
            isReady = true

            logMessage("'rdy' received, sending initial test command...")
            sendMotorCommand()
        } catch (e: Exception) {
            Log.e(TAG, "Exception in readyReceiver: ${e.message}", e)
            logMessage("Exception in readyReceiver: ${e.message}")
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun sendMotorCommand() {
        try {
            val currentGatt = gatt
            val currentCharacteristic = characteristic

            if (currentGatt == null) {
                logMessage("Cannot send command: GATT is null")
                return
            }

            if (currentCharacteristic == null) {
                logMessage("Cannot send command: Characteristic is null")
                return
            }

            if (!isConnected) {
                logMessage("Cannot send command: Not connected")
                return
            }

            if (!isReady) {
                logMessage("Cannot send command: Device not ready")
                return
            }

            // Set write type
            currentCharacteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT

            // Generate and encode command
            val command = genCommand(fwdBckwdPower, leftRightAngle)
            logMessage("Generated command: $command (power: $fwdBckwdPower, angle: $leftRightAngle)")

            val encodedCommand = encodeCommand(command)
            logMessage("Encoded command bytes: ${encodedCommand.joinToString { "0x%02x".format(it) }}")

            // Set the value and write
            currentCharacteristic.setValue(encodedCommand)
            val writeResult = currentGatt.writeCharacteristic(currentCharacteristic)
            logMessage("Write command result: $writeResult")

            if (!writeResult) {
                logMessage("WARNING: writeCharacteristic returned false")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in sendMotorCommand: ${e.message}", e)
            logMessage("Exception in sendMotorCommand: ${e.message}")
        }
    }

    private fun genCommand(fwdBckwdPower: Int, leftRightAngle: Int): String {
        // Generate command based on fwdBckwdPower and leftRightAngle
        // fwdBckwdPower: -100 to +100 (forward/backward power)
        // leftRightAngle: -90 to +90 (left/right steering angle)
        // Command format: "f050+010" for forward with power 50 and angle 10,
        // "b050-045" for backward with power 50 and angle -45
        return try {
            val dir = if (fwdBckwdPower >= 0) 'f' else 'b'
            val power = kotlin.math.abs(fwdBckwdPower).toString().padStart(3, '0')
            val angleSign = if (leftRightAngle >= 0) "+" else "-"
            val angle = kotlin.math.abs(leftRightAngle).toString().padStart(3, '0')
            "$dir$power$angleSign$angle"
        } catch (e: Exception) {
            Log.e(TAG, "Exception in genCommand: ${e.message}", e)
            "f000+000" // Default safe command
        }
    }

    // Connection state change handler
    fun onConnectionStateChanged(connected: Boolean) {
        Log.d(TAG, "onConnectionStateChanged called: connected=$connected")
        isConnected = connected
        if (!connected) {
            isReady = false
        }
        logMessage("Connection state changed: connected=$connected, ready=$isReady")
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    private fun startBleConnection(logToEditText: (String) -> Unit) {
        try {
            logToEditText("Starting BLE scan...")
            if (bluetoothLeScanner == null) {
                val msg = "bluetoothLeScanner is null!"
                Log.e(TAG, msg)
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
                Log.e(TAG, msg)
                logToEditText(msg)
                return
            }

            if (!bluetoothAdapter.isEnabled) {
                val msg = "Bluetooth is not enabled!"
                Log.e(TAG, msg)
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
                Log.e(TAG, msg)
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

            // Start the scan with the provided filters, settings and callback
            bluetoothLeScanner?.startScan(scanFilters, scanSettings, scanCallback!!)
            logMessage("startScan (with settings) called.")
        } catch (e: Exception) {
            val msg = "Exception during startScan: ${e.message}"
            Log.e(TAG, msg, e)
            logMessage(msg)
        }
    }

    private fun requestBluetoothPermissionsIfNeeded() {
        try {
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
        } catch (e: Exception) {
            Log.e(TAG, "Exception in requestBluetoothPermissionsIfNeeded: ${e.message}", e)
        }
    }

    // List to store found BLE devices
    private val foundDevices = mutableListOf<Pair<String, String>>() // Pair(name, address)
    // Selected hub id (name/address)
    private var selected_hub_id: Pair<String, String>? = null

    // Scan all BLE devices and call onDeviceFound for each found device
    @SuppressLint("MissingPermission")
    private fun scanAllBleDevices(onDeviceFound: (name: String, address: String) -> Unit) {
        try {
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
                    try {
                        val device = result?.device
                        val name = device?.name ?: "(no name)"
                        val address = device?.address ?: ""
                        onDeviceFound(name, address)
                    } catch (e: Exception) {
                        Log.e(TAG, "Exception in scan onScanResult: ${e.message}", e)
                        onDeviceFound("Error: ${e.message}", "")
                    }
                }

                override fun onBatchScanResults(results: List<ScanResult?>) {
                    super.onBatchScanResults(results)
                    try {
                        for (result in results) {
                            val device = result?.device
                            val name = device?.name ?: "(no name)"
                            val address = device?.address ?: ""
                            onDeviceFound(name, address)
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Exception in scan onBatchScanResults: ${e.message}", e)
                        onDeviceFound("Error: ${e.message}", "")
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
        } catch (e: Exception) {
            Log.e(TAG, "Exception in scanAllBleDevices: ${e.message}", e)
            onDeviceFound("Exception: ${e.message}", "")
        }
    }

    // Show device selection dialog
    private fun showDeviceSelectionDialog(devices: List<Pair<String, String>>, onSelected: (Pair<String, String>) -> Unit) {
        val names = devices.map { "${it.first} (${it.second})" }.toTypedArray()
        android.app.AlertDialog.Builder(this)
            .setTitle("Select BLE Hub")
            .setItems(names) { dialog, which ->
                onSelected(devices[which])
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // New BLE connection function to connect to selected address
    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    private fun startBleConnectionToAddress(logToEditText: (String) -> Unit, address: String) {
        try {
            logToEditText("Starting BLE scan for address: $address ...")
            if (bluetoothLeScanner == null) {
                val msg = "bluetoothLeScanner is null!"
                Log.e(TAG, msg)
                logToEditText(msg)
                return
            }
            // Stop any previous scan before starting a new one
            if (scanCallback != null) {
                bluetoothLeScanner?.stopScan(scanCallback)
                logToEditText("Previous scan stopped by stopScan.")
            }
            val scanFilter = ScanFilter.Builder().setDeviceAddress(address).build()
            val scanFilters = listOf(scanFilter)
            val scanSettings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanCallback = MyScanCallback(
                logger = logToEditText,
                bluetoothLeScanner,
                this@MainActivity,
                characteristicSetter = this::characteristicSetter,
                readyReceiver = this::readyReceiver
            )
            bluetoothLeScanner?.startScan(scanFilters, scanSettings, scanCallback!!)
            logMessage("startScan (with address filter) called.")
        } catch (e: Exception) {
            val msg = "Exception during startBleConnectionToAddress: ${e.message}"
            Log.e(TAG, msg, e)
            logMessage(msg)
        }
    }
}

private fun encodeCommand(command: String): ByteArray {
    return try {
        // Compose byte array: 0x06 followed by bytes of the command string
        val commandBytes = command.toByteArray()
        byteArrayOf(0x06.toByte()) + commandBytes
    } catch (e: Exception) {
        Log.e("MainActivity", "Exception in encodeCommand: ${e.message}", e)
        byteArrayOf(0x06.toByte()) + "f000+000".toByteArray() // Safe default
    }
}

// --- JoystickApp Composable ---
@Composable
fun JoystickApp(onMove: (Float, Float) -> Unit) {
    val diameter = 600f
    val knobRadius = 30f
    val center = remember { Offset(diameter / 2, diameter / 2) }
    var knob by remember { mutableStateOf(center) }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(modifier = Modifier.size(diameter.dp, diameter.dp)) {
                Canvas(modifier = Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = {
                                knob = center
                                onMove(0f, 0f)
                            },
                            onDrag = { change: androidx.compose.ui.input.pointer.PointerInputChange, dragAmount: Offset ->
                                knob += dragAmount
                                val dx = (knob.x - center.x).coerceIn(-center.x + knobRadius, center.x - knobRadius)
                                val dy = (knob.y - center.y).coerceIn(-center.y + knobRadius, center.y - knobRadius)
                                knob = Offset(center.x + dx, center.y + dy)
                                onMove(dx / (center.x - knobRadius) * 100f, -dy / (center.y - knobRadius) * 100f)
                            }
                        )
                    }) {
                    drawCircle(Color.LightGray, radius = center.x - 2, center = center)
                    drawCircle(Color.DarkGray, radius = knobRadius, center = knob)
                }
            }
        }
    }
}
// --- End JoystickApp ---
