package com.posepad.tv.adb

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Generates, encrypts at rest (via Android Keystore AES-256-GCM), and exposes
 * an RSA-2048 ADB keypair used to authenticate this phone with Android TV.
 *
 * Keys are stored in `noBackupFilesDir/adb_keys/` so they are excluded from
 * cloud backups and device-to-device transfers.
 */
class AdbKeyManager(context: Context) {

    private val keyDir = File(context.noBackupFilesDir, "adb_keys").apply { mkdirs() }
    private val encryptedPrivateFile = File(keyDir, "adbkey.enc")
    private val privateIvFile = File(keyDir, "adbkey.iv")
    private val publicKeyFile = File(keyDir, "adbkey.x509")

    @Volatile
    private var cachedKeyPair: KeyPair? = null

    fun getOrCreateKeyPair(): KeyPair {
        cachedKeyPair?.let { return it }
        synchronized(this) {
            cachedKeyPair?.let { return it }
            val loaded = loadExistingKeyPair()
            if (loaded != null) {
                cachedKeyPair = loaded
                return loaded
            }
            val generated = generateAndPersistKeyPair()
            cachedKeyPair = generated
            return generated
        }
    }

    /**
     * Revokes the current keypair and generates a fresh RSA-2048 keypair.
     * The TV will prompt for re-authorization on the next connection.
     */
    fun rotateKeyPair(): KeyPair = synchronized(this) {
        encryptedPrivateFile.delete()
        privateIvFile.delete()
        publicKeyFile.delete()
        val generated = generateAndPersistKeyPair()
        cachedKeyPair = generated
        generated
    }

    /**
     * Human-readable SHA-256 fingerprint of the ADB public key so the user can
     * confirm the identity shown on their phone matches the TV approval dialog.
     */
    fun getPublicKeyFingerprint(): String {
        val pub = getOrCreateKeyPair().public as RSAPublicKey
        val adbPub = encodeAdbPublicKeyBytes(pub)
        val digest = MessageDigest.getInstance("SHA-256").digest(adbPub)
        return digest.take(12).joinToString(":") { "%02X".format(it) }
    }

    /**
     * Encodes the RSA-2048 public key in Android's ADB `RSAPublicKey` binary struct,
     * Base64-encoded with a trailing identifier and NUL terminator.
     */
    fun getAdbPublicKeyPayload(userHost: String = "posepad@android-phone"): ByteArray {
        val pub = getOrCreateKeyPair().public as RSAPublicKey
        val raw = encodeAdbPublicKeyBytes(pub)
        val b64 = Base64.encodeToString(raw, Base64.NO_WRAP)
        return "$b64 $userHost\u0000".toByteArray(Charsets.UTF_8)
    }

    /**
     * Signs a 20-byte ADB AUTH_TOKEN using RFC 3447 RSASSA-PKCS1-v1_5 with SHA-1 DigestInfo.
     *
     * IMPORTANT: ADB's 20-byte token is already treated as a SHA-1 digest by `adbd`.
     * Using `Signature("SHA1withRSA")` would double-hash it and fail authentication.
     */
    fun signToken(token: ByteArray): ByteArray {
        val priv = getOrCreateKeyPair().private as RSAPrivateKey
        val padded = buildPkcs1v15Sha1Block(token)

        return try {
            val cipher = Cipher.getInstance("RSA/ECB/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, priv)
            val signed = cipher.doFinal(padded)
            normalizeLength(signed, KEY_BYTES)
        } catch (_: Exception) {
            // Provider-independent fallback for strict JCE providers
            val sigInt = BigInteger(1, padded).modPow(priv.privateExponent, priv.modulus)
            normalizeLength(sigInt.toByteArray(), KEY_BYTES)
        }
    }

    private fun buildPkcs1v15Sha1Block(token: ByteArray): ByteArray {
        val block = ByteArray(KEY_BYTES)
        block[0] = 0x00
        block[1] = 0x01
        val contentLength = SHA1_DIGEST_INFO_PREFIX.size + token.size
        val paddingEnd = KEY_BYTES - contentLength - 1
        require(paddingEnd >= 10) { "Token too large for RSA-2048 block" }
        for (i in 2 until paddingEnd) {
            block[i] = 0xFF.toByte()
        }
        block[paddingEnd] = 0x00
        System.arraycopy(SHA1_DIGEST_INFO_PREFIX, 0, block, paddingEnd + 1, SHA1_DIGEST_INFO_PREFIX.size)
        System.arraycopy(token, 0, block, paddingEnd + 1 + SHA1_DIGEST_INFO_PREFIX.size, token.size)
        return block
    }

    private fun encodeAdbPublicKeyBytes(pub: RSAPublicKey): ByteArray {
        val n = pub.modulus
        val e = pub.publicExponent
        val r32 = BigInteger.ONE.shiftLeft(32)
        val r = BigInteger.ONE.shiftLeft(KEY_BITS)
        val rr = r.modPow(BigInteger.valueOf(2), n)
        val n0Inv = r32.subtract(n.mod(r32).modInverse(r32)).toLong() and 0xFFFFFFFFL

        val out = ByteBuffer.allocate(4 + 4 + KEY_BYTES + KEY_BYTES + 4)
            .order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(MODULUS_WORDS)
        out.putInt(n0Inv.toInt())
        out.put(toLittleEndianFixed(n, KEY_BYTES))
        out.put(toLittleEndianFixed(rr, KEY_BYTES))
        out.putInt(e.toInt())
        return out.array()
    }

    private fun toLittleEndianFixed(value: BigInteger, size: Int): ByteArray {
        val be = normalizeLength(value.toByteArray(), size)
        return ByteArray(size) { i -> be[size - 1 - i] }
    }

    private fun normalizeLength(bytes: ByteArray, targetSize: Int): ByteArray {
        if (bytes.size == targetSize) return bytes
        val out = ByteArray(targetSize)
        if (bytes.size > targetSize) {
            System.arraycopy(bytes, bytes.size - targetSize, out, 0, targetSize)
        } else {
            System.arraycopy(bytes, 0, out, targetSize - bytes.size, bytes.size)
        }
        return out
    }

    private fun generateAndPersistKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(KEY_BITS)
        val pair = kpg.generateKeyPair()

        val masterKey = getOrCreateMasterKey()
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, masterKey)
        val encryptedPriv = cipher.doFinal(pair.private.encoded)

        encryptedPrivateFile.writeBytes(encryptedPriv)
        privateIvFile.writeBytes(cipher.iv)
        publicKeyFile.writeBytes(pair.public.encoded)
        return pair
    }

    private fun loadExistingKeyPair(): KeyPair? {
        if (!encryptedPrivateFile.exists() || !privateIvFile.exists() || !publicKeyFile.exists()) {
            return null
        }
        return try {
            val masterKey = getOrCreateMasterKey()
            val cipher = Cipher.getInstance(AES_GCM)
            val iv = privateIvFile.readBytes()
            cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val privBytes = cipher.doFinal(encryptedPrivateFile.readBytes())
            val pubBytes = publicKeyFile.readBytes()

            val kf = KeyFactory.getInstance("RSA")
            val priv = kf.generatePrivate(PKCS8EncodedKeySpec(privBytes))
            val pub = kf.generatePublic(X509EncodedKeySpec(pubBytes))
            KeyPair(pub, priv)
        } catch (_: Exception) {
            // If keystore key was invalidated (e.g., lockscreen reset), regenerate safely.
            null
        }
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        kg.init(spec)
        return kg.generateKey()
    }

    companion object {
        private const val KEY_BITS = 2048
        private const val KEY_BYTES = KEY_BITS / 8
        private const val MODULUS_WORDS = KEY_BYTES / 4 // 64
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val MASTER_KEY_ALIAS = "posepad_adb_master_aes256"
        private const val AES_GCM = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        // ASN.1 DER DigestInfo prefix for SHA-1 (RFC 3447 Section 9.2)
        private val SHA1_DIGEST_INFO_PREFIX = byteArrayOf(
            0x30, 0x21,
            0x30, 0x09,
            0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a,
            0x05, 0x00,
            0x04, 0x14
        )
    }
}
