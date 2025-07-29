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
import android.provider.Settings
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

    // Přidáno: launcher pro žádost o více oprávnění
    @SuppressLint("MissingPermission")
    private val permissionsLauncher =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val editTextTextMultiLine = findViewById<EditText>(R.id.editTextTextMultiLine)
            fun logToEditText(msg: String) {
                editTextTextMultiLine.append(msg + "\n")
            }
            if (permissions.all { it.value }) {
                // Všechna oprávnění udělena
                startBleScan(::logToEditText)
            } else {
                val msg = "Nebylo uděleno potřebné oprávnění pro Bluetooth."
                Log.e("BLE", msg)
                logToEditText(msg)
            }
        }

    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout) // použije layout.xml

        // Kontrola, zda jsou v manifestu potřebná oprávnění
        val manifestPerms = listOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        val pm = packageManager
        val manifestLog = manifestPerms.joinToString("\n") { perm ->
            "$perm v manifestu: " +
            (pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.contains(perm) == true)
        }
        val editTextTextMultiLine = findViewById<EditText>(R.id.editTextTextMultiLine)
        editTextTextMultiLine.append("Manifest permissions check:\n$manifestLog\n")

        // Kontrola, zda je zapnutá poloha
        val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val isLocationEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        editTextTextMultiLine.append("Location enabled: $isLocationEnabled\n")

        val btTest = findViewById<Button>(R.id.btTest)
        val editTextText = findViewById<EditText>(R.id.editTextText)
        val seekBar = findViewById<SeekBar>(R.id.seekBar)
        val editTextText2 = findViewById<EditText>(R.id.editTextText2)
        val seekBar2 = findViewById<SeekBar>(R.id.seekBar2)
//        val editTextTextMultiLine = findViewById<EditText>(R.id.editTextTextMultiLine)

        // Pomocná funkce pro logování do EditTextu
        fun logToEditText(msg: String) {
            editTextTextMultiLine.append(msg + "\n")
        }

        // Inicializace BLE scanneru až po kontrole Bluetooth
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val bluetoothAdapter = bluetoothManager.adapter
        if (bluetoothAdapter == null) {
            editTextTextMultiLine.append("bluetoothAdapter je null v onCreate!\n")
        } else if (!bluetoothAdapter.isEnabled) {
            editTextTextMultiLine.append("Bluetooth není povolen v onCreate!\n")
        } else {
            bluetoothLeScanner = bluetoothAdapter.bluetoothLeScanner
            if (bluetoothLeScanner == null) {
                editTextTextMultiLine.append("bluetoothLeScanner je null v onCreate!\n")
            }
        }

        // Spustit scan při startu aktivity
//        startBleScan(::logToEditText)

        // When the button is clicked, set the text of the first EditText to "Hello World!"
        btTest.setOnClickListener {
            editTextText.setText("Hello World!")
            editTextText2.setText(PYBRICKS_COMMAND_EVENT_CHAR_UUID)
            logToEditText("\nPokus2")
            startBleScan(::logToEditText)
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
    private fun startBleScan(logToEditText: (String) -> Unit) {
        logToEditText("Spouštím BLE scan...")
        if (bluetoothLeScanner == null) {
            val msg = "bluetoothLeScanner je null!"
            Log.e("BLE", msg)
            logToEditText(msg)
            return
        }
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val bluetoothAdapter = bluetoothManager?.adapter
        if (bluetoothAdapter == null) {
            val msg = "bluetoothAdapter je null!"
            Log.e("BLE", msg)
            logToEditText(msg)
            return
        }
        if (!bluetoothAdapter.isEnabled) {
            val msg = "Bluetooth není zapnutý!"
            Log.e("BLE", msg)
            logToEditText(msg)
            return
        }
        val hasScanPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        val hasConnectPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        logToEditText("BLUETOOTH_SCAN permission: $hasScanPerm, BLUETOOTH_CONNECT permission: $hasConnectPerm")
        if (!hasScanPerm || !hasConnectPerm) {
            val msg = "Nedostatečná oprávnění pro BLE scan!"
            Log.e("BLE", msg)
            logToEditText(msg)
            return
        }
        logToEditText("Kontrola runtime oprávnění:")
        val perms = listOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        perms.forEach {
            logToEditText("$it: " + (ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED))
        }
        logToEditText("Volám bluetoothLeScanner.startScan s nastavením...")
        try {
            val scanFilters = listOf<ScanFilter>()
            val scanSettings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            if (scanCallback == null) {
                scanCallback = object : ScanCallback() {
                    @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
                    override fun onScanResult(callbackType: Int, result: ScanResult?) {
                        logToEditText("onScanResult callback volán!")
                        super.onScanResult(callbackType, result)
                        if (result == null) {
                            logToEditText("ScanResult je null!")
                        } else {
                            val name = result.device?.name ?: "(žádné jméno)"
                            logToEditText("Nalezeno zařízení: ${result.device?.address} jméno: $name")
                        }
                        result?.device?.let(scanForDevice(bluetoothLeScanner, logToEditText))
                    }
                    override fun onBatchScanResults(results: List<ScanResult?>) {
                        logToEditText("onBatchScanResults callback volán! Počet: ${results.size}")
                        for (result in results) {
                            val name = result?.device?.name ?: "(žádné jméno)"
                            logToEditText("Batch: ${result?.device?.address} jméno: $name")
                        }
                    }
                    override fun onScanFailed(errorCode: Int) {
                        logToEditText("onScanFailed callback volán!")
                        super.onScanFailed(errorCode)
                        val msg = "Scan selhal: $errorCode"
                        Log.e("BLE", msg)
                        logToEditText(msg)
                    }
                }
            }
            bluetoothLeScanner?.startScan(scanFilters, scanSettings, scanCallback!!)
            logToEditText("startScan (s nastavením) zavolán.")
        } catch (e: Exception) {
            val msg = "Výjimka při startScan: ${e.message}"
            Log.e("BLE", msg, e)
            logToEditText(msg)
        }
    }

    @SuppressLint("MissingPermission")
    @androidx.annotation.RequiresPermission(android.Manifest.permission.BLUETOOTH_SCAN)
    private fun ScanCallback.scanForDevice(bluetoothLeScanner: BluetoothLeScanner?, logToEditText: (String) -> Unit): (BluetoothDevice) -> Unit =
         { device ->
            if (device.name == HUB_NAME) {
                val msg = "Zařízení nalezeno: ${device.name} - ${device.address}"
                Log.d("BLE", msg)
                logToEditText(msg)
                bluetoothLeScanner?.stopScan(this)
                // Zde můžete pokračovat s připojením k zařízení
            }
        }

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
            // Použijeme nový launcher místo ActivityCompat.requestPermissions
            permissionsLauncher.launch(notGranted.toTypedArray())
        }
    }
}