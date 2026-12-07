package com.sidhant.wallet.crypto

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.sidhant.wallet.util.PathSafety
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.io.File
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.spec.MGF1ParameterSpec
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

class CryptoManager(private val context: Context) {

    companion object {
        const val PREFS_NATIVE = "wallet_native_prefs"
        const val KEY_MASTER_ENC = "master_key_enc"
        const val KEY_MASTER_ENC_AUTH = "master_key_enc_auth"
        const val ALIAS_STANDARD = "wallet_native_master_key_v1"
        const val ALIAS_AUTH_BOUND = "wallet_native_master_key_auth_v2"
        const val AUTH_VALIDITY_SECONDS = 15

        private const val TEXT_V2_PREFIX = "v2:"
        private val TEXT_V2_AAD = "v2".toByteArray(StandardCharsets.UTF_8)

        fun hasAuthBoundMasterKey(context: Context): Boolean {
            val prefs = context.getSharedPreferences(PREFS_NATIVE, Context.MODE_PRIVATE)
            return !prefs.getString(KEY_MASTER_ENC_AUTH, null).isNullOrEmpty()
        }
    }

    private val secureRandom = SecureRandom()

    @Volatile
    private var masterKeyBytes: ByteArray? = null

    fun isUnlocked(): Boolean = masterKeyBytes != null

    @Synchronized
    fun lock() {
        masterKeyBytes?.let { Arrays.fill(it, 0.toByte()) }
        masterKeyBytes = null
    }

    private fun requireMasterKey(): SecretKey {
        val bytes = masterKeyBytes ?: throw IllegalStateException("CryptoManager is locked")
        return SecretKeySpec(bytes, "AES")
    }

    @Synchronized
    fun unlock(authRequired: Boolean) {
        if (masterKeyBytes != null) return
        val nativePrefs = context.getSharedPreferences(PREFS_NATIVE, Context.MODE_PRIVATE)
        val authEncB64 = nativePrefs.getString(KEY_MASTER_ENC_AUTH, null)
        if (!authEncB64.isNullOrEmpty()) {
            val decrypted = decryptWithKeystore(authEncB64, ALIAS_AUTH_BOUND, requireAuth = true)
            masterKeyBytes = Base64.decode(decrypted, Base64.NO_WRAP)
            return
        }

        val stdEncB64 = nativePrefs.getString(KEY_MASTER_ENC, null)
        if (!stdEncB64.isNullOrEmpty()) {
            val decrypted = decryptWithKeystore(stdEncB64, ALIAS_STANDARD, requireAuth = false)
            masterKeyBytes = Base64.decode(decrypted, Base64.NO_WRAP)
            if (authRequired) {
                enableAuthBoundKey()
            }
            return
        }

        val flutterKey = tryExtractFlutterKey()
        if (flutterKey != null) {
            masterKeyBytes = flutterKey.encoded.copyOf()
            saveMasterKey(masterKeyBytes!!, authRequired)
            return
        }

        val keyBytes = ByteArray(32)
        secureRandom.nextBytes(keyBytes)
        masterKeyBytes = keyBytes
        saveMasterKey(keyBytes, authRequired)
    }

    @Synchronized
    fun enableAuthBoundKey() {
        val bytes = masterKeyBytes ?: throw IllegalStateException("CryptoManager must be unlocked first")
        saveMasterKey(bytes, authRequired = true)
        context.getSharedPreferences(PREFS_NATIVE, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_MASTER_ENC)
            .commit()
        deleteKeystoreAlias(ALIAS_STANDARD)
    }

    @Synchronized
    fun disableAuthBoundKey() {
        val bytes = masterKeyBytes ?: throw IllegalStateException("CryptoManager must be unlocked first")
        saveMasterKey(bytes, authRequired = false)
        context.getSharedPreferences(PREFS_NATIVE, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_MASTER_ENC_AUTH)
            .commit()
        deleteKeystoreAlias(ALIAS_AUTH_BOUND)
    }

    fun purgeLegacyFlutterKeys() {
        try {
            context.getSharedPreferences("FlutterSecureStorage", Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
            context.getSharedPreferences("FlutterSecureKeyStorage", Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
            deleteKeystoreAlias(context.packageName + ".FlutterSecureStoragePluginKeyOAEP")
            deleteKeystoreAlias(context.packageName + ".FlutterSecureStoragePluginKey")
        } catch (_: Exception) {
        }
    }

    private fun saveMasterKey(keyBytes: ByteArray, authRequired: Boolean) {
        val keyB64 = Base64.encodeToString(keyBytes, Base64.NO_WRAP)
        val alias = if (authRequired) ALIAS_AUTH_BOUND else ALIAS_STANDARD
        val prefKey = if (authRequired) KEY_MASTER_ENC_AUTH else KEY_MASTER_ENC
        val encrypted = encryptWithKeystore(keyB64, alias, authRequired)
        val committed = context.getSharedPreferences(PREFS_NATIVE, Context.MODE_PRIVATE)
            .edit()
            .putString(prefKey, encrypted)
            .commit()
        if (!committed) {
            throw IllegalStateException("Failed to persist master key")
        }
    }

    private fun deleteKeystoreAlias(alias: String) {
        try {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (keyStore.containsAlias(alias)) {
                keyStore.deleteEntry(alias)
            }
        } catch (_: Exception) {
        }
    }

    private fun getOrCreateKeystoreKey(alias: String, requireAuth: Boolean): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias(alias)) {
            val entry = keyStore.getEntry(alias, null) as KeyStore.SecretKeyEntry
            return entry.secretKey
        }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val builder = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.setUnlockedDeviceRequired(true)
        }
        if (requireAuth) {
            builder.setUserAuthenticationRequired(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                builder.setInvalidatedByBiometricEnrollment(false)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setUserAuthenticationParameters(
                    AUTH_VALIDITY_SECONDS,
                    KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setUserAuthenticationValidityDurationSeconds(AUTH_VALIDITY_SECONDS)
            }
        }

        keyGenerator.init(builder.build())
        return keyGenerator.generateKey()
    }

    private fun encryptWithKeystore(data: String, alias: String, requireAuth: Boolean): String {
        val key = getOrCreateKeystoreKey(alias, requireAuth)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(data.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptWithKeystore(dataB64: String, alias: String, requireAuth: Boolean): String {
        val key = getOrCreateKeystoreKey(alias, requireAuth)
        val combined = Base64.decode(dataB64, Base64.NO_WRAP)
        require(combined.size > 12) { "Invalid keystore ciphertext" }
        val iv = ByteArray(12)
        val ciphertext = ByteArray(combined.size - 12)
        System.arraycopy(combined, 0, iv, 0, 12)
        System.arraycopy(combined, 12, ciphertext, 0, ciphertext.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val decrypted = cipher.doFinal(ciphertext)
        return String(decrypted, StandardCharsets.UTF_8)
    }

    private fun tryExtractFlutterKey(): SecretKey? {
        try {
            val fssPrefs = context.getSharedPreferences("FlutterSecureStorage", Context.MODE_PRIVATE)
            val keyPrefKey = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBhIHNlY3VyZSBzdG9yYWdlCg_wallet_aes_256_master_key"
            val rawEncryptedValue = fssPrefs.getString(keyPrefKey, null) ?: return null

            val rawBytes = Base64.decode(rawEncryptedValue, Base64.DEFAULT)
            val keyStoragePrefs = context.getSharedPreferences("FlutterSecureKeyStorage", Context.MODE_PRIVATE)
            val wrappedAesKeyB64 = keyStoragePrefs.getString("AESVGhpcyBpcyB0aGUga2V5IGZvciBhIHNlY3VyZSBzdG9yYWdlIEFFUyBLZXkK", null)
                ?: keyStoragePrefs.getString("VGhpcyBpcyB0aGUga2V5IGZvciBhIHNlY3VyZSBzdG9yYWdlIEFFUyBLZXkK", null)

            var intermediateKey: SecretKey? = null
            if (wrappedAesKeyB64 != null) {
                val wrappedBytes = Base64.decode(wrappedAesKeyB64, Base64.DEFAULT)
                val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                val aliases = listOf(
                    context.packageName + ".FlutterSecureStoragePluginKeyOAEP",
                    context.packageName + ".FlutterSecureStoragePluginKey"
                )
                for (alias in aliases) {
                    if (keyStore.containsAlias(alias)) {
                        try {
                            val privKey = keyStore.getKey(alias, null) as? PrivateKey ?: continue
                            val rsaCipher = if (alias.endsWith("OAEP")) {
                                Cipher.getInstance("RSA/ECB/OAEPPadding").apply {
                                    val oaepSpec = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)
                                    init(Cipher.UNWRAP_MODE, privKey, oaepSpec)
                                }
                            } else {
                                Cipher.getInstance("RSA/ECB/PKCS1Padding").apply {
                                    init(Cipher.UNWRAP_MODE, privKey)
                                }
                            }
                            intermediateKey = rsaCipher.unwrap(wrappedBytes, "AES", Cipher.SECRET_KEY) as? SecretKey
                            if (intermediateKey != null) break
                        } catch (_: Exception) {}
                    }
                }
            }

            if (intermediateKey != null) {
                try {
                    val gcmCipher = Cipher.getInstance("AES/GCM/NoPadding")
                    val iv = ByteArray(12)
                    val payload = ByteArray(rawBytes.size - 12)
                    System.arraycopy(rawBytes, 0, iv, 0, 12)
                    System.arraycopy(rawBytes, 12, payload, 0, payload.size)
                    gcmCipher.init(Cipher.DECRYPT_MODE, intermediateKey, GCMParameterSpec(128, iv))
                    val decrypted = gcmCipher.doFinal(payload)
                    val keyBase64Str = String(decrypted, StandardCharsets.UTF_8).trim()
                    val keyBytes = Base64.decode(keyBase64Str, Base64.DEFAULT)
                    return SecretKeySpec(keyBytes, "AES")
                } catch (_: Exception) {}

                try {
                    val cbcCipher = Cipher.getInstance("AES/CBC/PKCS7Padding")
                    val iv = ByteArray(16)
                    val payload = ByteArray(rawBytes.size - 16)
                    System.arraycopy(rawBytes, 0, iv, 0, 16)
                    System.arraycopy(rawBytes, 16, payload, 0, payload.size)
                    cbcCipher.init(Cipher.DECRYPT_MODE, intermediateKey, IvParameterSpec(iv))
                    val decrypted = cbcCipher.doFinal(payload)
                    val keyBase64Str = String(decrypted, StandardCharsets.UTF_8).trim()
                    val keyBytes = Base64.decode(keyBase64Str, Base64.DEFAULT)
                    return SecretKeySpec(keyBytes, "AES")
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
        return null
    }

    fun isLegacyOrPlaintext(value: String?): Boolean {
        return !value.isNullOrEmpty() && !value.startsWith(TEXT_V2_PREFIX)
    }

    fun encryptText(plainText: String?): String? {
        if (plainText.isNullOrEmpty()) return plainText
        val iv = ByteArray(12)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, requireMasterKey(), GCMParameterSpec(128, iv))
        cipher.updateAAD(TEXT_V2_AAD)
        val ciphertext = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val cipherB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$TEXT_V2_PREFIX$ivB64:$cipherB64"
    }

    fun decryptText(encryptedText: String?): String? {
        if (encryptedText.isNullOrEmpty()) return encryptedText
        if (encryptedText.startsWith(TEXT_V2_PREFIX)) {
            val parts = encryptedText.split(":")
            require(parts.size == 3) { "Invalid v2 ciphertext format" }
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            require(iv.size == 12) { "Invalid v2 IV length" }
            val ciphertext = Base64.decode(parts[2], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, requireMasterKey(), GCMParameterSpec(128, iv))
            cipher.updateAAD(TEXT_V2_AAD)
            return String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        }

        if (!encryptedText.contains(":")) return encryptedText
        val parts = encryptedText.split(":")
        if (parts.size != 2) return encryptedText

        val iv: ByteArray
        val ciphertext: ByteArray
        try {
            iv = Base64.decode(parts[0], Base64.NO_WRAP)
            ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
        } catch (_: IllegalArgumentException) {
            return encryptedText
        }

        return when (iv.size) {
            12 -> {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, requireMasterKey(), GCMParameterSpec(128, iv))
                String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
            }
            16 -> {
                val cipher = Cipher.getInstance("AES/CBC/PKCS7Padding")
                cipher.init(Cipher.DECRYPT_MODE, requireMasterKey(), IvParameterSpec(iv))
                String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
            }
            else -> encryptedText
        }
    }

    fun encryptBytes(data: ByteArray): ByteArray {
        val iv = ByteArray(12)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, requireMasterKey(), GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(data)
        val out = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, out, 0, iv.size)
        System.arraycopy(ciphertext, 0, out, iv.size, ciphertext.size)
        return out
    }

    fun decryptBytes(data: ByteArray): ByteArray {
        require(data.size > 12) { "Encrypted payload too short" }
        val iv = ByteArray(12)
        val ciphertext = ByteArray(data.size - 12)
        System.arraycopy(data, 0, iv, 0, 12)
        System.arraycopy(data, 12, ciphertext, 0, ciphertext.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, requireMasterKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    fun decryptFileToBytes(filePath: String?): ByteArray? {
        if (!PathSafety.isAllowedAttachmentFile(context, filePath, allowLegacyFlutter = true)) {
            return null
        }
        val file = File(filePath!!)
        if (!file.exists()) return null
        val rawBytes = file.readBytes()
        if (rawBytes.isEmpty()) return rawBytes

        val legacyParsed = tryParseLegacyEncryptedFile(rawBytes)
        if (legacyParsed != null) {
            val (iv, encrypted) = legacyParsed
            return if (iv.size == 12) {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, requireMasterKey(), GCMParameterSpec(128, iv))
                cipher.doFinal(encrypted)
            } else {
                val cipher = Cipher.getInstance("AES/CBC/PKCS7Padding")
                cipher.init(Cipher.DECRYPT_MODE, requireMasterKey(), IvParameterSpec(iv))
                cipher.doFinal(encrypted)
            }
        }

        return decryptBytes(rawBytes)
    }

    private fun tryParseLegacyEncryptedFile(rawBytes: ByteArray): Pair<ByteArray, ByteArray>? {
        val colonIndex = rawBytes.indexOf(':'.code.toByte())
        if (colonIndex <= 0 || colonIndex >= rawBytes.size - 1) return null
        return try {
            val content = String(rawBytes, StandardCharsets.UTF_8).trim()
            val parts = content.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.DEFAULT)
            if (iv.size != 12 && iv.size != 16) return null
            val encrypted = Base64.decode(parts[1], Base64.DEFAULT)
            iv to encrypted
        } catch (_: Exception) {
            null
        }
    }

    fun deriveKeyArgon2id(
        password: CharArray,
        salt: ByteArray,
        iterations: Int = 3,
        memoryKb: Int = 128 * 1024,
        parallelism: Int = 4
    ): ByteArray {
        val byteBuf = StandardCharsets.UTF_8.encode(CharBuffer.wrap(password))
        val passBytes = ByteArray(byteBuf.remaining())
        byteBuf.get(passBytes)
        if (byteBuf.hasArray()) {
            Arrays.fill(byteBuf.array(), 0.toByte())
        }
        return try {
            val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withIterations(iterations)
                .withMemoryAsKB(memoryKb)
                .withParallelism(parallelism)
                .withSalt(salt)
                .build()
            val generator = Argon2BytesGenerator()
            generator.init(params)
            val key = ByteArray(32)
            generator.generateBytes(passBytes, key, 0, key.size)
            key
        } finally {
            Arrays.fill(passBytes, 0.toByte())
        }
    }

    fun deriveKeyArgon2id(password: String, salt: ByteArray): ByteArray {
        val chars = password.toCharArray()
        return try {
            deriveKeyArgon2id(chars, salt)
        } finally {
            Arrays.fill(chars, '\u0000')
        }
    }

    fun deriveKeyPBKDF2(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 600000, 256)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
