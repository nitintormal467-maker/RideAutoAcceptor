package com.example.rideautoacceptor

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val prefs = getSharedPreferences("RidePrefs", Context.MODE_PRIVATE)

        val etMin = findViewById<EditText>(R.id.etMinFare)
        val etMax = findViewById<EditText>(R.id.etMaxFare)
        val etDest = findViewById<EditText>(R.id.etDestination)
        val btnSave = findViewById<Button>(R.id.btnSave)
        val switchEnable = findViewById<Switch>(R.id.switchEnable)
        val btnAccessibility = findViewById<Button>(R.id.btnAccessibility)
        val btnShizuku = findViewById<Button>(R.id.btnShizuku)

        // जुन्या सेटिंग्ज लोड करा
        etMin.setText(prefs.getInt("minFare", 100).toString())
        etMax.setText(prefs.getInt("maxFare", 1000).toString())
        etDest.setText(prefs.getString("targetAddress", ""))
        switchEnable.isChecked = prefs.getBoolean("isEnabled", false)

        btnSave.setOnClickListener {
            val min = etMin.text.toString().toIntOrNull() ?: 0
            val max = etMax.text.toString().toIntOrNull() ?: 10000
            val dest = etDest.text.toString().trim()

            prefs.edit()
                .putInt("minFare", min)
                .putInt("maxFare", max)
                .putString("targetAddress", dest)
                .apply()

            Toast.makeText(this, "सेटिंग्ज सेव्ह झाल्या!", Toast.LENGTH_SHORT).show()
        }

        switchEnable.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("isEnabled", isChecked).apply()
            val msg = if (isChecked) "ऑटो-ॲक्सेप्ट सुरू झाले" else "ऑटो-ॲक्सेप्ट बंद झाले"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        btnAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        btnShizuku.setOnClickListener {
            try {
                if (Shizuku.pingBinder()) {
                    if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                        Shizuku.requestPermission(1001)
                    } else {
                        Toast.makeText(this, "Shizuku आधीच जोडलेले आहे!", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(this, "कृपया आधी Shizuku ॲप सुरू करा.", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Shizuku सापडले नाही: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
