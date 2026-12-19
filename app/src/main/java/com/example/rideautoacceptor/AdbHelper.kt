package com.example.rideautoacceptor

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.Certificate

object AdbHelper {
    private var manager: AbsAdbConnectionManager? = null
    var isConnected: Boolean = false
        private set

    private fun getManager(context: Context): AbsAdbConnectionManager {
        if (manager == null) {
            manager = object : AbsAdbConnectionManager() {
                private val keyPair: KeyPair by lazy {
                    val kpg = KeyPairGenerator.getInstance("RSA")
                    kpg.initialize(2048)
                    kpg.generateKeyPair()
                }
                override fun getPrivateKey(): PrivateKey = keyPair.private
                override fun getCertificate(): Certificate = throw UnsupportedOperationException("Use self-signed cert")
                override fun getDeviceName(): String = "RideAutoAcceptor"
                override fun getApi(): Int = Build.VERSION.SDK_INT
            }
        }
        return manager!!
    }

    suspend fun pairAndConnect(
        context: Context,
        host: String,
        pairingPort: Int,
        pairingCode: String,
        connectPort: Int
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val mgr = getManager(context)
            val paired = mgr.pair(host, pairingPort, pairingCode)
            if (paired) {
                isConnected = mgr.connect(host, connectPort)
                return@withContext isConnected
            }
            false
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun tapViaAdb(x: Int, y: Int) {
        if (!isConnected || manager == null) return
        Thread {
            try {
                val stream = manager!!.openStream("shell:input tap $x $y")
                stream.close()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()
    }
}
