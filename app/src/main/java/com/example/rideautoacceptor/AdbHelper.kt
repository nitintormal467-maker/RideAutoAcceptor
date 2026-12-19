SSLHandshakeException: Read error: ... Failure in SSL library, usually a protocol error
error:04000044:RSA routines:OPENSSL_internal:internal error
```[span_0](start_span)[span_0](end_span)

**हे का होत आहे?**
आपण **`AdbHelper.kt`** मध्ये `AndroidKeyStore` वापरून RSA की तयार केली आहे. `AndroidKeyStore` मधून मिळालेली `PrivateKey` ही **hardware-backed** असते—ती TLS/SSL (BoringSSL/Conscrypt) हँडशेकमध्ये वापरताना `libadb-android` मध्ये `RSA routines: OPENSSL_internal:internal error` देते[span_1](start_span)[span_1](end_span).

**यावर अगदी सोपा आणि खात्रीशीर उपाय:**
`AndroidKeyStore` ऐवजी **साधा सॉफ्टवेअर RSA `KeyPairGenerator` (in-memory)** आणि एक साधे **स्वतः तयार केलेले X.509 Certificate** वापरावे लागेल—म्हणजे `OPENSSL_internal` एरर येणार नाही आणि पेअरिंग तसेच कनेक्शन दोन्ही व्यवस्थित चालतील.

तुम्ही **`app/src/main/java/com/example/rideautoacceptor/AdbHelper.kt`** उघडून खालीलप्रमाणे **`getOrCreateKeyAndCert()`** न वापरता **संपूर्ण फाईल** अपडेट करा (यासाठी कोणत्याही नवीन लायब्ररीची गरज नाही—आधीच असलेल्या `libadb-android` आणि Android मधील क्लास वापरले आहेत):

```kotlin
package com.example.rideautoacceptor

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.util.Date
import java.util.TimeZone

object AdbHelper {
    private var manager: AbsAdbConnectionManager? = null
    var isConnected: Boolean = false
        private set
    var lastError: String = ""
        private set

    private var cachedKeyPair: KeyPair? = null
    private var cachedCert: Certificate? = null

    private fun getOrCreateKeyAndCert(): Pair<PrivateKey, Certificate> {
        if (cachedKeyPair == null || cachedCert == null) {
            val kpg = KeyPairGenerator.getInstance("RSA")
            kpg.initialize(2048)
            val kp = kpg.generateKeyPair()
            cachedKeyPair = kp
            cachedCert = generateSelfSignedCert(kp)
        }
        return Pair(cachedKeyPair!!.private, cachedCert!!)
    }

    // साधे Self-Signed X.509 Certificate तयार करणारे फंक्शन (कोणतीही बाह्य लायब्ररी न वापरता)
    private fun generateSelfSignedCert(keyPair: KeyPair): Certificate {
        val now = System.currentTimeMillis()
        val notBefore = Date(now - 24L * 60 * 60 * 1000)
        val notAfter = Date(now + 10L * 365 * 24 * 60 * 60 * 1000)

        fun derLen(len: Int): ByteArray = when {
            len < 128 -> byteArrayOf(len.toByte())
            len < 256 -> byteArrayOf(0x81.toByte(), len.toByte())
            else -> byteArrayOf(0x82.toByte(), (len shr 8).toByte(), (len and 0xFF).toByte())
        }

        fun derTlv(tag: Int, content: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(tag)
            out.write(derLen(content.size))
            out.write(content)
            return out.toByteArray()
        }

        fun derSeq(vararg items: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            items.forEach { out.write(it) }
            return derTlv(0x30, out.toByteArray())
        }

        fun derSet(vararg items: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            items.forEach { out.write(it) }
            return derTlv(0x31, out.toByteArray())
        }

        fun derInt(value: BigInteger): ByteArray = derTlv(0x02, value.toByteArray())
        fun derOid(bytes: ByteArray): ByteArray = derTlv(0x06, bytes)
        fun derUtcTime(date: Date): ByteArray {
            val sdf = java.text.SimpleDateFormat("yyMMddHHmmss'Z'", java.util.Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            return derTlv(0x17, sdf.format(date).toByteArray(Charsets.US_ASCII))
        }

        // sha256WithRSAEncryption OID: 1.2.840.113549.1.1.11
        val sha256WithRsaAlgId = derSeq(
            derOid(byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B)),
            byteArrayOf(0x05, 0x00)
        )
        // CN=RideAutoAcceptor
        val cnAttr = derSeq(
            derOid(byteArrayOf(0x55, 0x04, 0x03)),
            derTlv(0x0C, "RideAutoAcceptor".toByteArray(Charsets.UTF_8))
        )
        val name = derSeq(derSet(cnAttr))
        val version = derTlv(0xA0, derInt(BigInteger.valueOf(2))) // v3
        val serial = derInt(BigInteger.valueOf(now))
        val validity = derSeq(derUtcTime(notBefore), derUtcTime(notAfter))
        val spki = keyPair.public.encoded

        val tbsCert = derSeq(version, serial, sha256WithRsaAlgId, name, validity, name, spki)

        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(keyPair.private)
        signer.update(tbsCert)
        val sigBytes = signer.sign()

        val bitStringOut = ByteArrayOutputStream()
        bitStringOut.write(0)
        bitStringOut.write(sigBytes)
        val sigBitString = derTlv(0x03, bitStringOut.toByteArray())

        val certDer = derSeq(tbsCert, sha256WithRsaAlgId, sigBitString)
        return CertificateFactory.getInstance("X.509").generateCertificate(certDer.inputStream())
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
