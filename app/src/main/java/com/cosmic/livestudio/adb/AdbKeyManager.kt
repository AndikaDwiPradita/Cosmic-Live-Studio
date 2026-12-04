package com.cosmic.livestudio.adb

import android.content.Context
import java.io.File
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Date
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.cert.X509v3CertificateBuilder
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.ContentSigner
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder

// ------------------------------------------------------------
// AdbKeyManager: ADB RSA key pair & X.509 cert management
// Stores adbkey / adbkey.pub in app private storage
// Mirrors: adbkey & adbkey.pub key pair storage
// ------------------------------------------------------------
object AdbKeyManager {
    private const val KEY_DIR_NAME = "adb_keys"

    private const val PRIVATE_KEY_FILE = "adbkey"
    private const val PUBLIC_KEY_FILE = "adbkey.pub"

    init {
        java.security.Security.addProvider(BouncyCastleProvider())
    }

    private fun keyDir(context: Context): File =
        File(context.filesDir, KEY_DIR_NAME).apply { mkdirs() }

    fun privateKeyFile(context: Context): File = File(keyDir(context), PRIVATE_KEY_FILE)
    fun publicKeyFile(context: Context): File = File(keyDir(context), PUBLIC_KEY_FILE)

    fun hasKeyPair(context: Context): Boolean =
        privateKeyFile(context).exists() && publicKeyFile(context).exists()

    fun loadOrGenerateKeyPair(context: Context): KeyPair {
        if (hasKeyPair(context)) {
            return loadKeyPair(context)
        }
        return generateAndStoreKeyPair(context)
    }

    private fun loadKeyPair(context: Context): KeyPair {
        val privBytes = privateKeyFile(context).readBytes()
        val pubBytes = publicKeyFile(context).readBytes()
        val ksf = java.security.KeyFactory.getInstance("RSA")
        val pubSpec = java.security.spec.X509EncodedKeySpec(pubBytes)
        val pubKey = ksf.generatePublic(pubSpec)
        val privSpec = java.security.spec.PKCS8EncodedKeySpec(privBytes)
        val privKey = ksf.generatePrivate(privSpec)
        return KeyPair(pubKey, privKey)
    }

    private fun generateAndStoreKeyPair(context: Context): KeyPair {
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val pair = kpg.generateKeyPair()

        val pubDer = pair.public.encoded
        val privDer = pair.private.encoded
        privateKeyFile(context).writeBytes(privDer)
        publicKeyFile(context).writeBytes(pubDer)

        return pair
    }

    // Build a self-signed X.509 certificate from the ADB RSA key pair (used for TLS pairing)
    fun buildAdbCertificate(context: Context, pair: KeyPair): X509Certificate {
        val notBefore = Date()
        val notAfter = Date(notBefore.time + 365L * 24 * 60 * 60 * 1000)
        val serial = BigInteger(64, SecureRandom())

        val issuer = X500Name("CN=Android ADB, O=Cosmic Live Studio")
        val subject = X500Name("CN=Android ADB, O=Cosmic Live Studio")

        val pubInfo = SubjectPublicKeyInfo.getInstance(pair.public.encoded)
        val builder = X509v3CertificateBuilder(
            issuer,
            serial,
            notBefore,
            notAfter,
            subject,
            pubInfo
        )

        val signerBuilder = JcaContentSignerBuilder("SHA256withRSA").setProvider(BouncyCastleProvider())
        val signer: ContentSigner = signerBuilder.build(pair.private)
        val bcCert = builder.build(signer)

        val converter = JcaX509CertificateConverter().setProvider(BouncyCastleProvider())
        return converter.getCertificate(bcCert)
    }
}
