package com.example.desktop

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.net.InetAddress
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/**
 * Generates an ephemeral per-device self-signed X.509 v3 TLS certificate using
 * standard JDK EC P-256 + SHA256withECDSA and a minimal pure-Kotlin ASN.1 DER encoder.
 * Zero hardcoded keys, zero external dependencies, compatible with API 24+.
 */
object DesktopTlsGenerator {

    data class SslBundle(
        val sslContext: SSLContext,
        val certSha256Fingerprint: String,
        val certificate: X509Certificate,
    )

    fun createSslBundle(lanIp: String, extraIps: List<String> = emptyList()): SslBundle {
        val random = SecureRandom()
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), random)
        val keyPair = kpg.generateKeyPair()

        val nowMs = System.currentTimeMillis()
        val notBefore = Date(nowMs - 24L * 60L * 60L * 1000L) // tolerate clock skew
        val notAfter = Date(nowMs + 30L * 24L * 60L * 60L * 1000L)
        val serial = BigInteger(120, random).abs().max(BigInteger.ONE)

        val tbsBytes = buildTbsCertificate(
            serial = serial,
            notBefore = notBefore,
            notAfter = notAfter,
            subjectPublicKeyInfoDer = keyPair.public.encoded,
            lanIp = lanIp,
            extraIps = extraIps,
        )

        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(keyPair.private, random)
        signer.update(tbsBytes)
        val sigBytes = signer.sign()

        val certDer = derSequence(
            tbsBytes,
            ecdsaSha256AlgId(),
            derBitString(sigBytes),
        )

        val cf = CertificateFactory.getInstance("X.509")
        val cert = cf.generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate
        val fingerprint = MessageDigest.getInstance("SHA-256")
            .digest(cert.encoded)
            .take(8)
            .joinToString(":") { "%02X".format(it) }

        val ksPassword = CharArray(24) { ('a' + random.nextInt(26)) }
        val keyStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setKeyEntry("weanimate_local", keyPair.private, ksPassword, arrayOf(cert))
        }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(keyStore, ksPassword)
        }
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(kmf.keyManagers, null, random)
        }
        return SslBundle(
            sslContext = sslContext,
            certSha256Fingerprint = fingerprint,
            certificate = cert,
        )
    }

    private fun buildTbsCertificate(
        serial: BigInteger,
        notBefore: Date,
        notAfter: Date,
        subjectPublicKeyInfoDer: ByteArray,
        lanIp: String,
        extraIps: List<String>,
    ): ByteArray {
        val version = derContextExplicit(0, derInteger(BigInteger.valueOf(2))) // v3
        val name = buildCommonName("WeAnimate Local Studio")
        val validity = derSequence(derUtcTime(notBefore), derUtcTime(notAfter))
        val extensions = derContextExplicit(3, buildExtensions(lanIp, extraIps))

        return derSequence(
            version,
            derInteger(serial),
            ecdsaSha256AlgId(),
            name, // issuer
            validity,
            name, // subject (self-signed)
            subjectPublicKeyInfoDer,
            extensions,
        )
    }

    private fun buildExtensions(lanIp: String, extraIps: List<String>): ByteArray {
        // Basic Constraints: critical, CA=FALSE
        val basicConstraints = derSequence(
            derOid(intArrayOf(2, 5, 29, 19)),
            derBoolean(true),
            derOctetString(derSequence()),
        )
        // Key Usage: critical, digitalSignature (bit 0) + keyEncipherment (bit 2)
        val keyUsage = derSequence(
            derOid(intArrayOf(2, 5, 29, 15)),
            derBoolean(true),
            derOctetString(derBitString(byteArrayOf(0xA0.toByte()), unusedBits = 5)),
        )
        // Extended Key Usage: serverAuth (1.3.6.1.5.5.7.3.1)
        val eku = derSequence(
            derOid(intArrayOf(2, 5, 29, 37)),
            derOctetString(derSequence(derOid(intArrayOf(1, 3, 6, 1, 5, 5, 7, 3, 1)))),
        )
        // Subject Alternative Name (DNS:localhost, IP:127.0.0.1, plus all active non-wildcard IPs)
        val sanItems = mutableListOf<ByteArray>()
        sanItems += derContextPrimitive(2, "localhost".toByteArray(Charsets.US_ASCII))
        sanItems += derContextPrimitive(7, byteArrayOf(127, 0, 0, 1))
        val seenIpKeys = mutableSetOf("127.0.0.1")
        (listOf(lanIp) + extraIps).forEach { rawIp ->
            val clean = rawIp.trim()
            if (clean.isEmpty() || clean == "0.0.0.0" || clean == "::" || !seenIpKeys.add(clean)) return@forEach
            val parsedAddr = runCatching { InetAddress.getByName(clean) }.getOrNull() ?: return@forEach
            if (parsedAddr.isAnyLocalAddress || parsedAddr.isLoopbackAddress) return@forEach
            val bytes = parsedAddr.address
            if (bytes.size == 4 || bytes.size == 16) {
                sanItems += derContextPrimitive(7, bytes)
            }
        }
        val san = derSequence(
            derOid(intArrayOf(2, 5, 29, 17)),
            derOctetString(derSequence(*sanItems.toTypedArray())),
        )
        return derSequence(basicConstraints, keyUsage, eku, san)
    }

    private fun ecdsaSha256AlgId(): ByteArray =
        // ecdsa-with-SHA256: 1.2.840.10045.4.3.2
        derSequence(derOid(intArrayOf(1, 2, 840, 10045, 4, 3, 2)))

    private fun buildCommonName(cn: String): ByteArray {
        val attr = derSequence(
            derOid(intArrayOf(2, 5, 4, 3)),
            derUtf8String(cn),
        )
        return derSequence(derSet(attr))
    }

    private fun derTlv(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        writeDerLength(out, content.size)
        out.write(content)
        return out.toByteArray()
    }

    private fun writeDerLength(out: ByteArrayOutputStream, len: Int) {
        if (len < 128) {
            out.write(len)
            return
        }
        val bytes = mutableListOf<Int>()
        var rem = len
        while (rem > 0) {
            bytes.add(0, rem and 0xFF)
            rem = rem ushr 8
        }
        out.write(0x80 or bytes.size)
        bytes.forEach { out.write(it) }
    }

    private fun derSequence(vararg parts: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        parts.forEach { body.write(it) }
        return derTlv(0x30, body.toByteArray())
    }

    private fun derSet(vararg parts: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        parts.forEach { body.write(it) }
        return derTlv(0x31, body.toByteArray())
    }

    private fun derContextExplicit(tagNum: Int, inner: ByteArray): ByteArray =
        derTlv(0xA0 or (tagNum and 0x1F), inner)

    private fun derContextPrimitive(tagNum: Int, inner: ByteArray): ByteArray =
        derTlv(0x80 or (tagNum and 0x1F), inner)

    private fun derInteger(value: BigInteger): ByteArray = derTlv(0x02, value.toByteArray())

    private fun derBoolean(value: Boolean): ByteArray =
        derTlv(0x01, byteArrayOf(if (value) 0xFF.toByte() else 0x00))

    private fun derOctetString(bytes: ByteArray): ByteArray = derTlv(0x04, bytes)

    private fun derUtf8String(str: String): ByteArray =
        derTlv(0x0C, str.toByteArray(Charsets.UTF_8))

    private fun derBitString(bytes: ByteArray, unusedBits: Int = 0): ByteArray {
        val body = ByteArray(1 + bytes.size)
        body[0] = unusedBits.toByte()
        System.arraycopy(bytes, 0, body, 1, bytes.size)
        return derTlv(0x03, body)
    }

    private fun derUtcTime(date: Date): ByteArray {
        val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return derTlv(0x17, fmt.format(date).toByteArray(Charsets.US_ASCII))
    }

    private fun derOid(arcs: IntArray): ByteArray {
        require(arcs.size >= 2)
        val out = ByteArrayOutputStream()
        out.write(arcs[0] * 40 + arcs[1])
        for (i in 2 until arcs.size) {
            writeBase128(out, arcs[i])
        }
        return derTlv(0x06, out.toByteArray())
    }

    private fun writeBase128(out: ByteArrayOutputStream, value: Int) {
        if (value < 128) {
            out.write(value)
            return
        }
        val stack = IntArray(6)
        var n = 0
        var v = value
        while (v > 0) {
            stack[n++] = v and 0x7F
            v = v ushr 7
        }
        for (i in n - 1 downTo 0) {
            val b = stack[i] or (if (i > 0) 0x80 else 0)
            out.write(b)
        }
    }
}
