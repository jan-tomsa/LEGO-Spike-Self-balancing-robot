package com.tomsovi.gyro_girl_android_controller2

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import androidx.activity.ComponentActivity

class MainActivity : ComponentActivity() {
    companion object {
        const val PYBRICKS_COMMAND_EVENT_CHAR_UUID = "c5f50002-8280-46da-89f4-6d8051e4aeef"
        const val HUB_NAME = "Spajk-brick"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.layout) // použije layout.xml

        val btTest = findViewById<Button>(R.id.btTest)
        val editTextText = findViewById<EditText>(R.id.editTextText)
        val seekBar = findViewById<SeekBar>(R.id.seekBar)
        val editTextText2 = findViewById<EditText>(R.id.editTextText2)
        val seekBar2 = findViewById<SeekBar>(R.id.seekBar2)

        // When the button is clicked, set the text of the first EditText to "Hello World!"
        btTest.setOnClickListener {
            editTextText.setText("Hello World!")
            editTextText2.setText(PYBRICKS_COMMAND_EVENT_CHAR_UUID)
        }
    }
}