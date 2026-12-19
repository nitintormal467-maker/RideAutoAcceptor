package com.example.rideautoacceptor

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

class RideAccessibilityService : AccessibilityService() {

    private var lastClickTime = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val rootNode = rootInActiveWindow ?: return
        val pkgName = event?.packageName?.toString() ?: return

        val prefs = getSharedPreferences("RidePrefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("isEnabled", false)) return

        val currentTime = System.currentTimeMillis()
        // एकाच ट्रिपवर डबल क्लिक होऊ नये म्हणून फक्त 800ms चा सुरक्षा गॅप
        if (currentTime - lastClickTime < 800) return

        val minFare = prefs.getInt("minFare", 0)
        val maxFare = prefs.getInt("maxFare", 9000)
        val goDestEnabled = prefs.getBoolean("goDestEnabled", false)
        val targetAreasRaw = prefs.getString("targetAddress", "")?.lowercase()?.trim() ?: ""

        val screenTexts = mutableListOf<String>()
        var acceptNode: AccessibilityNodeInfo? = null

        extractScreenData(rootNode, screenTexts) { node ->
            val text = node.text?.toString()?.lowercase() ?: ""
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""
            val combined = "$text $desc"

            if (combined.contains("accept") ||
                combined.contains("स्वीकार") ||
                combined.contains("match") ||
                combined.contains("take ride")
            ) {
                acceptNode = node
            }
        }

        val targetNode = acceptNode ?: return

        val fullText = screenTexts.joinToString(" ").lowercase()
        val fare = extractFare(fullText)

        // Normal Mode: ₹0 ते ₹9000 रेंज तपासणे
        val isFareValid = (fare == null && minFare == 0) || (fare != null && fare in minFare..maxFare)

        // Go Destination Mode: चालू असल्यास फक्त दिलेल्या एरियातील ट्रिपच ॲक्सेप्ट करणे
        val isAreaValid = if (!goDestEnabled || targetAreasRaw.isEmpty()) {
            true
        } else {
            val areas = targetAreasRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            areas.any { area -> fullText.contains(area) }
        }

        if (isFareValid && isAreaValid) {
            lastClickTime = currentTime
            performInstantClick(targetNode)
            saveTripHistory(prefs, pkgName, fare, if (goDestEnabled) "Go Dest" else "Normal")
        }
    }

    private fun performInstantClick(node: AccessibilityNodeInfo) {
        // 1. सर्वात वेगवान पद्धत (0 ms) - थेट Accessibility Click
        val clicked = node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (!clicked) {
            var parent = node.parent
            while (parent != null) {
                if (parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    break
                }
                parent = parent.parent
            }
        }

        // 2. बॅकअप पद्धत - जर बटण थेट क्लिक झाले नाही तर झटपट टॅप (10ms)
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.width() > 0 && rect.height() > 0) {
            val centerX = rect.exactCenterX()
            val centerY = rect.exactCenterY()
            val path = Path().apply { moveTo(centerX, centerY) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 10))
                .build()
            dispatchGesture(gesture, null, null)
        }
    }

    private fun saveTripHistory(
        prefs: android.content.SharedPreferences,
        pkgName: String,
        fare: Int?,
        mode: String
    ) {
        val time = SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(Date())
        val appName = when {
            pkgName.contains("ola") -> "Ola"
            pkgName.contains("uber") -> "Uber"
            pkgName.contains("rapido") -> "Rapido"
            else -> "Ride App"
        }
        val fareText = if (fare != null) "₹$fare" else "₹--"
        val newEntry = "[$time] $appName | $fareText | $mode"

        val oldHistory = prefs.getString("tripHistory", "") ?: ""
        val lines = oldHistory.split("\n").filter { it.isNotBlank() }.take(29)
        val updatedHistory = (listOf(newEntry) + lines).joinToString("\n")

        prefs.edit().putString("tripHistory", updatedHistory).apply()
    }

    private fun extractScreenData(
        node: AccessibilityNodeInfo?,
        texts: MutableList<String>,
        onButtonCheck: (AccessibilityNodeInfo) -> Unit
    ) {
        if (node == null) return
        node.text?.let { texts.add(it.toString()) }
        node.contentDescription?.let { texts.add(it.toString()) }
        onButtonCheck(node)

        for (i in 0 until node.childCount) {
            extractScreenData(node.getChild(i), texts, onButtonCheck)
        }
    }

    private fun extractFare(text: String): Int? {
        val pattern = Pattern.compile("(?:₹|rs\\.?|inr)\\s*(\\d{1,5}(?:,\\d{3})*)")
        val matcher = pattern.matcher(text)
        if (matcher.find()) {
            val numberStr = matcher.group(1)?.replace(",", "") ?: return null
            return numberStr.toIntOrNull()
        }
        return null
    }

    override fun onInterrupt() {}
}
