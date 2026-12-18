package com.example.rideautoacceptor

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

object ShizukuHelper {

    fun isShizukuReady(): Boolean {
        return try {
            Shizuku.pingBinder() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (e: Exception) {
            false
        }
    }

    fun tapViaAdb(x: Int, y: Int) {
        if (!isShizukuReady()) return
        try {
            Shizuku.newProcess(arrayOf("input", "tap", x.toString(), y.toString()), null, null)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
