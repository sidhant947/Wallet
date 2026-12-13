package com.sidhant.wallet.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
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
import java.security.spec.MGF1ParameterSpec

class CryptoManager(private val context: Context) {

    private val secureRandom = SecureRandom()
    private val gcmCipher = object : ThreadLocal<Cipher>() {
        override fun initialValue(): Cipher = Cipher.getInstance("AES/GCM/NoPadding")
    }
    private val cbcCipher = object : ThreadLocal<Cipher>() {
        override fun initialValue(): Cipher = Cipher.getInstance("AES/CBC/PKCS7Padding")
    }
    private val masterKey: SecretKey = loadOrCreateMasterKey()

    private fun loadOrCreateMasterKey(): SecretKey {
        val nativePrefs = context.getSharedPreferences("wallet_native_prefs", Context.MODE_PRIVATE)
        val savedKeyB64 = nativePrefs.getString("master_key_enc", null)
        if (savedKeyB64 != null) {
            val decrypted = try {
                decryptWithKeystore(savedKeyB64)
            } catch (e: Exception) {
                throw IllegalStateException("Failed to decrypt existing master key", e)
            }
            return SecretKeySpec(Base64.decode(decrypted, Base64.NO_WRAP), "AES")
        }

        val flutterKey = tryExtractFlutterKey()
        if (flutterKey != null) {
            saveMasterKeyToNative(flutterKey)
            return flutterKey
        }

        val keyBytes = ByteArray(32)
        secureRandom.nextBytes(keyBytes)
        val newKey = SecretKeySpec(keyBytes, "AES")
        saveMasterKeyToNative(newKey)
        return newKey
    }

    private fun saveMasterKeyToNative(key: SecretKey) {
        val keyB64 = Base64.encodeToString(key.encoded, Base64.NO_WRAP)
        val encrypted = encryptWithKeystore(keyB64)
        val committed = context.getSharedPreferences("wallet_native_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("master_key_enc", encrypted)
            .commit()
        if (!committed) {
            throw IllegalStateException("Failed to persist master key")
        }
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "wallet_native_master_key_v1"
        if (keyStore.containsAlias(alias)) {
            val entry = keyStore.getEntry(alias, null) as KeyStore.SecretKeyEntry
            return entry.secretKey
        }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptWithKeystore(data: String): String {
        val key = getOrCreateKeystoreKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(data.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptWithKeystore(dataB64: String): String {
        val key = getOrCreateKeystoreKey()
        val combined = Base64.decode(dataB64, Base64.NO_WRAP)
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

    fun encryptText(plainText: String?): String? {
        if (plainText.isNullOrEmpty()) return plainText
        val iv = ByteArray(12)
        secureRandom.nextBytes(iv)
        val cipher = gcmCipher.get()!!
        cipher.init(Cipher.ENCRYPT_MODE, masterKey, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val cipherB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$ivB64:$cipherB64"
    }

    fun decryptText(encryptedText: String?): String? {
        if (encryptedText.isNullOrEmpty() || !encryptedText.contains(":")) return encryptedText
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
                val cipher = gcmCipher.get()!!
                cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(128, iv))
                String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
            }
            16 -> {
                val cipher = cbcCipher.get()!!
                cipher.init(Cipher.DECRYPT_MODE, masterKey, IvParameterSpec(iv))
                String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
            }
            else -> encryptedText
        }
    }

    fun encryptBytes(data: ByteArray): ByteArray {
        val iv = ByteArray(12)
        secureRandom.nextBytes(iv)
        val cipher = gcmCipher.get()!!
        cipher.init(Cipher.ENCRYPT_MODE, masterKey, GCMParameterSpec(128, iv))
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
        val cipher = gcmCipher.get()!!
        cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    fun decryptFileToBytes(filePath: String?): ByteArray? {
        if (filePath.isNullOrEmpty()) return null
        val file = File(filePath)
        if (!file.exists()) return null
        val rawBytes = file.readBytes()
        if (rawBytes.isEmpty()) return rawBytes

        val legacyParsed = tryParseLegacyEncryptedFile(rawBytes)
        if (legacyParsed != null) {
            val (iv, encrypted) = legacyParsed
            return if (iv.size == 12) {
                val cipher = gcmCipher.get()!!
                cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(128, iv))
                cipher.doFinal(encrypted)
            } else {
                val cipher = cbcCipher.get()!!
                cipher.init(Cipher.DECRYPT_MODE, masterKey, IvParameterSpec(iv))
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

    fun deriveKeyArgon2id(password: String, salt: ByteArray): ByteArray {
        val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withIterations(3)
            .withMemoryAsKB(128 * 1024)
            .withParallelism(4)
            .withSalt(salt)
            .build()
        val generator = Argon2BytesGenerator()
        generator.init(params)
        val key = ByteArray(32)
        generator.generateBytes(password.toByteArray(StandardCharsets.UTF_8), key, 0, key.size)
        return key
    }

    fun deriveKeyPBKDF2(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 600000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }
}
