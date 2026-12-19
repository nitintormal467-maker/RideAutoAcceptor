package com.example.rideautoacceptor

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var tvHistory: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val prefs = getSharedPreferences("RidePrefs", Context.MODE_PRIVATE)

        val etMin = findViewById<EditText>(R.id.etMinFare)
        val etMax = findViewById<EditText>(R.id.etMaxFare)
        val etDest = findViewById<EditText>(R.id.etDestination)
        val switchGoDest = findViewById<Switch>(R.id.switchGoDest)
        val switchEnable = findViewById<Switch>(R.id.switchEnable)
        val btnSave = findViewById<Button>(R.id.btnSave)
        val btnAccessibility = findViewById<Button>(R.id.btnAccessibility)
        val btnClearHistory = findViewById<Button>(R.id.btnClearHistory)
        tvHistory = findViewById(R.id.tvHistory)

        // जुन्या सेटिंग्ज लोड करा
        etMin.setText(prefs.getInt("minFare", 0).toString())
        etMax.setText(prefs.getInt("maxFare", 9000).toString())
        etDest.setText(prefs.getString("targetAddress", ""))
        switchGoDest.isChecked = prefs.getBoolean("goDestEnabled", false)
        switchEnable.isChecked = prefs.getBoolean("isEnabled", false)

        btnSave.setOnClickListener {
            val min = etMin.text.toString().toIntOrNull() ?: 0
            val max = etMax.text.toString().toIntOrNull() ?: 9000
            val dest = etDest.text.toString().trim()

            prefs.edit()
                .putInt("minFare", min)
                .putInt("maxFare", max)
                .putString("targetAddress", dest)
                .apply()

            Toast.makeText(this, "सेटिंग्ज सेव्ह झाल्या!", Toast.LENGTH_SHORT).show()
        }

        switchGoDest.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("goDestEnabled", isChecked).apply()
            val msg = if (isChecked) "Go Destination मोड सुरू झाला" else "Normal मोड (₹0–₹9000) सुरू झाला"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        switchEnable.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("isEnabled", isChecked).apply()
            val msg = if (isChecked) "Auto-Accept सुरू झाले" else "Auto-Accept बंद झाले"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        btnAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        btnClearHistory.setOnClickListener {
            prefs.edit().putString("tripHistory", "").apply()
            loadHistory()
            Toast.makeText(this, "हिस्ट्री साफ झाली", Toast.LENGTH_SHORT).show()
        }

        loadHistory()
    }

    override fun onResume() {
        super.onResume()
        loadHistory()
    }

    private fun loadHistory() {
        val prefs = getSharedPreferences("RidePrefs", Context.MODE_PRIVATE)
        val history = prefs.getString("tripHistory", "") ?: ""
        tvHistory.text = if (history.isBlank()) "अजून कोणतीही ट्रिप ॲक्सेप्ट झालेली नाही." else history
    }
}
