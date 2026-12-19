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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var tvHistory: TextView
    private lateinit var tvAdbStatus: TextView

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
        val btnDevOptions = findViewById<Button>(R.id.btnDeveloperOptions)
        val btnClearHistory = findViewById<Button>(R.id.btnClearHistory)
        tvHistory = findViewById(R.id.tvHistory)

        // Wireless ADB UI
        val etAdbIp = findViewById<EditText>(R.id.etAdbIp)
        val etPairPort = findViewById<EditText>(R.id.etPairPort)
        val etPairCode = findViewById<EditText>(R.id.etPairCode)
        val etConnectPort = findViewById<EditText>(R.id.etConnectPort)
        val btnAdbConnect = findViewById<Button>(R.id.btnAdbConnect)
        tvAdbStatus = findViewById(R.id.tvAdbStatus)

        // जुन्या सेटिंग्ज लोड करा
        etMin.setText(prefs.getInt("minFare", 0).toString())
        etMax.setText(prefs.getInt("maxFare", 9000).toString())
        etDest.setText(prefs.getString("targetAddress", ""))
        switchGoDest.isChecked = prefs.getBoolean("goDestEnabled", false)
        switchEnable.isChecked = prefs.getBoolean("isEnabled", false)
        etAdbIp.setText(prefs.getString("adbIp", "127.0.0.1"))

        btnSave.setOnClickListener {
            val min = etMin.text.toString().toIntOrNull() ?: 0
            val max = etMax.text.toString().toIntOrNull() ?: 9000
            val dest = etDest.text.toString().trim()

            prefs.edit()
                .putInt("minFare", min)
                .putInt("maxFare", max)
                .putString("targetAddress", dest)
                .apply()

            Toast.makeText(this, "सेटिंग्ज सेव्ह झाल्या", Toast.LENGTH_SHORT).show()
        }

        switchGoDest.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("goDestEnabled", isChecked).apply()
            val msg = if (isChecked) "Go Destination मोड सुरू झाला" else "Normal मोड (₹0-₹9000) सुरू झाला"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        switchEnable.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("isEnabled", isChecked).apply()
            val msg = if (isChecked) "Auto Accept सुरू झाले" else "Auto Accept बंद झाले"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        btnAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        btnDevOptions.setOnClickListener {
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        }

        btnClearHistory.setOnClickListener {
            prefs.edit().remove("tripHistory").apply()
            loadHistory()
            Toast.makeText(this, "हिस्टरी साफ केली", Toast.LENGTH_SHORT).show()
        }

        btnAdbConnect.setOnClickListener {
            val host = etAdbIp.text.toString().trim()
            val pairPort = etPairPort.text.toString().toIntOrNull()
            val pairCode = etPairCode.text.toString().trim()
            val connectPort = etConnectPort.text.toString().toIntOrNull()

            if (host.isEmpty() || pairPort == null || pairCode.isEmpty() || connectPort == null) {
                Toast.makeText(this, "कृपया सर्व 4 रकाने अचूक भरा", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            prefs.edit().putString("adbIp", host).apply()
            tvAdbStatus.text = "ADB Status: कनेक्ट होत आहे... ⏳"

            CoroutineScope(Dispatchers.Main).launch {
                val success = withContext(Dispatchers.IO) {
                    AdbHelper.pairAndConnect(
                        this@MainActivity,
                        host,
                        pairPort,
                        pairCode,
                        connectPort
                    )
                }

                if (success) {
                    tvAdbStatus.text = "ADB Status: कनेक्ट झाले ✅ (Ola तयार)"
                    Toast.makeText(this@MainActivity, "Wireless ADB कनेक्ट झाले!", Toast.LENGTH_SHORT).show()
                } else {
                    tvAdbStatus.text = "ADB Status: अयशस्वी ❌\n${AdbHelper.lastError}"
                    Toast.makeText(this@MainActivity, AdbHelper.lastError, Toast.LENGTH_LONG).show()
                }
            }
        }

        loadHistory()
        updateAdbStatus()
    }

    override fun onResume() {
        super.onResume()
        loadHistory()
        updateAdbStatus()
    }

    private fun updateAdbStatus() {
        if (AdbHelper.isConnected) {
            tvAdbStatus.text = "ADB Status: कनेक्ट झाले ✅ (Ola तयार)"
        }
    }

    private fun loadHistory() {
        val prefs = getSharedPreferences("RidePrefs", Context.MODE_PRIVATE)
        val history = prefs.getString("tripHistory", "")
        tvHistory.text = if (history.isNullOrBlank()) {
            "अजून कोणतीही ट्रिप ॲक्सेप्ट झालेली नाही."
        } else {
            history
        }
    }
}
