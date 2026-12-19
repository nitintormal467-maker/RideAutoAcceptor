package com.example.rideautoacceptor

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.Certificate

object AdbHelper {
    private const val KEY_ALIAS = "RideAutoAcceptorAdbKey"

    private var manager: AbsAdbConnectionManager? = null
    var isConnected: Boolean = false
        private set
    var lastError: String = ""
        private set

    private fun getOrCreateKeyAndCert(): Pair<PrivateKey, Certificate> {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!ks.containsAlias(KEY_ALIAS)) {
            val kpg = KeyPairGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_RSA,
                "AndroidKeyStore"
            )
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_SIGN or
                    KeyProperties.PURPOSE_VERIFY or
                    KeyProperties.PURPOSE_ENCRYPT or
                    KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(2048)
                .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1)
                .build()
            kpg.initialize(spec)
            kpg.generateKeyPair()
        }
        val privateKey = ks.getKey(KEY_ALIAS, null) as PrivateKey
        val certificate = ks.getCertificate(KEY_ALIAS)
        return Pair(privateKey, certificate)
    }

    private fun getManager(context: Context): AbsAdbConnectionManager {
        if (manager == null) {
            val (privKey, cert) = getOrCreateKeyAndCert()
            manager = object : AbsAdbConnectionManager() {
                override fun getPrivateKey(): PrivateKey = privKey
                override fun getCertificate(): Certificate = cert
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
        lastError = ""
        try {
            val mgr = getManager(context)
            val paired = mgr.pair(host, pairingPort, pairingCode)
            if (!paired) {
                lastError = "Pair झाले नाही (Code किंवा Pairing Port तपासा)"
                return@withContext false
            }
            isConnected = mgr.connect(host, connectPort)
            if (!isConnected) {
                lastError = "Pair झाले ✅, पण Connect झाले नाही (Connect Port तपासा)"
            }
            return@withContext isConnected
        } catch (e: Exception) {
            e.printStackTrace()
            lastError = "${e.javaClass.simpleName}: ${e.message ?: "अज्ञात एरर"}"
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
