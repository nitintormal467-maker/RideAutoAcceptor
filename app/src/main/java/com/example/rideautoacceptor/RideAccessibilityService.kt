package com.example.rideautoacceptor

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.regex.Pattern

class RideAccessibilityService : AccessibilityService() {

    private var lastClickTime = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val rootNode = rootInActiveWindow ?: return
        val pkgName = event?.packageName?.toString() ?: return

        val prefs = getSharedPreferences("RidePrefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("isEnabled", false)) return

        val minFare = prefs.getInt("minFare", 0)
        val maxFare = prefs.getInt("maxFare", 10000)
        val targetAddress = prefs.getString("targetAddress", "")?.lowercase()?.trim() ?: ""

        val currentTime = System.currentTimeMillis()
        if (currentTime - lastClickTime < 1500) return

        val screenTexts = mutableListOf<String>()
        var acceptNode: AccessibilityNodeInfo? = null

        extractScreenData(rootNode, screenTexts) { node ->
            val text = node.text?.toString()?.lowercase() ?: ""
            if (text.contains("accept") || text.contains("स्वीकारा") || text.contains("match")) {
                acceptNode = node
            }
        }

        val fullText = screenTexts.joinToString(" ").lowercase()
        val fare = extractFare(fullText)
        val isFareValid = (fare != null && fare in minFare..maxFare)
        val isAddressValid = targetAddress.isEmpty() || fullText.contains(targetAddress)

        if (isFareValid && isAddressValid && acceptNode != null) {
            lastClickTime = currentTime
            val rect = Rect()
            acceptNode!!.getBoundsInScreen(rect)
            val centerX = rect.exactCenterX()
            val centerY = rect.exactCenterY()

            if (pkgName.contains("olacabs")) {
                ShizukuHelper.tapViaAdb(centerX.toInt(), centerY.toInt())
            } else {
                performFastTap(centerX, centerY)
            }
        }
    }

    private fun extractScreenData(
        node: AccessibilityNodeInfo?,
        texts: MutableList<String>,
        onButtonCheck: (AccessibilityNodeInfo) -> Unit
    ) {
        if (node == null) return
        node.text?.let { texts.add(it.toString()) }
        onButtonCheck(node)

        for (i in 0 until node.childCount) {
            extractScreenData(node.getChild(i), texts, onButtonCheck)
        }
    }

    private fun extractFare(text: String): Int? {
        val pattern = Pattern.compile("(?:₹|rs\\.?|inr)\\s*(\\d+)")
        val matcher = pattern.matcher(text)
        return if (matcher.find()) matcher.group(1)?.toIntOrNull() else null
    }

    private fun performFastTap(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 10))
            .build()
        dispatchGesture(gesture, null, null)
    }

    override fun onInterrupt() {}
}
