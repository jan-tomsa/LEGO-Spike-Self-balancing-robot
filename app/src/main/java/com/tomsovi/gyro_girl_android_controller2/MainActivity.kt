package com.tomsovi.gyro_girl_android_controller2

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import androidx.activity.ComponentActivity

class MainActivity : ComponentActivity() {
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
        }
    }
}