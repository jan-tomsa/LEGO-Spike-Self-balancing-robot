package com.tomsovi.gyro_girl_android_controller2

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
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

        // Zkontrolovat a případně vyžádat oprávnění pro Bluetooth
        requestBluetoothPermissionsIfNeeded()

        val btTest = findViewById<Button>(R.id.btTest)
        val editTextText = findViewById<EditText>(R.id.editTextText)
        val seekBar = findViewById<SeekBar>(R.id.seekBar)
        val editTextText2 = findViewById<EditText>(R.id.editTextText2)
        val seekBar2 = findViewById<SeekBar>(R.id.seekBar2)
        val editTextTextMultiLine = findViewById<EditText>(R.id.editTextTextMultiLine)

        // Pomocná funkce pro logování do EditTextu
        fun logToEditText(msg: String) {
            editTextTextMultiLine.append(msg + "\n")
        }

        // Inicializace BLE scanneru
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val bluetoothAdapter = bluetoothManager.adapter
        bluetoothLeScanner = bluetoothAdapter.bluetoothLeScanner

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
        bluetoothLeScanner?.startScan(object : ScanCallback() {
            @RequiresPermission(Manifest.permission.BLUETOOTH_SCAN)
            override fun onScanResult(callbackType: Int, result: ScanResult?) {
                super.onScanResult(callbackType, result)
                logToEditText("Nalezeno zařízení: ${result?.device?.address}")
                result?.device?.let(scanForDevice(bluetoothLeScanner, logToEditText))
            }

            override fun onScanFailed(errorCode: Int) {
                super.onScanFailed(errorCode)
                val msg = "Scan selhal: $errorCode"
                Log.e("BLE", msg)
                logToEditText(msg)
            }
        })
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