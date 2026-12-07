package com.sidhant.wallet.util

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.bouncycastle.util.encoders.Base64
import java.nio.CharBuffer
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-JVM testable authenticated backup encryption/decryption.
 *
 * v2 format: `v2:argon2id:m=<kb>,t=<iter>,p=<par>:<saltB64>:<ivB64>:<cipherB64>`
 * where the header `v2:argon2id:m=...,t=...,p=...:<saltB64>:<ivB64>` is passed as GCM AAD
 * so KDF parameters, version, and salt are integrity-protected against downgrade/tampering.
 */
object BackupCrypto {

    private val secureRandom = SecureRandom()

    sealed class DecryptOutcome {
        data class Success(val plaintext: ByteArray) : DecryptOutcome()
        data object LegacyUnauthenticatedRequired : DecryptOutcome()
        data object Failed : DecryptOutcome()
    }

    fun encryptV2(
        plaintext: ByteArray,
        password: CharArray,
        memoryKb: Int = 128 * 1024,
        iterations: Int = 3,
        parallelism: Int = 4
    ): ByteArray {
        val salt = ByteArray(16)
        secureRandom.nextBytes(salt)
        val iv = ByteArray(12)
        secureRandom.nextBytes(iv)

        val keyBytes = deriveArgon2id(password, salt, iterations, memoryKb, parallelism)
        return try {
            val key = SecretKeySpec(keyBytes, "AES")
            val saltB64 = Base64.toBase64String(salt)
            val ivB64 = Base64.toBase64String(iv)
            val header = "v2:argon2id:m=$memoryKb,t=$iterations,p=$parallelism:$saltB64:$ivB64"

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.updateAAD(header.toByteArray(StandardCharsets.UTF_8))
            val ciphertext = cipher.doFinal(plaintext)
            val cipherB64 = Base64.toBase64String(ciphertext)

            "$header:$cipherB64".toByteArray(StandardCharsets.UTF_8)
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
        }
    }

    fun decrypt(
        encryptedData: ByteArray,
        password: CharArray,
        allowLegacyUnauthenticated: Boolean = false
    ): DecryptOutcome {
        val content = String(encryptedData, StandardCharsets.UTF_8).trim()
        return when {
            content.startsWith("v2:argon2id:") -> decryptV2(content, password)
            content.startsWith("argon2:") -> decryptV1Argon2(content, password)
            content.contains(":") -> decryptLegacyPbkdf2(content, password, allowLegacyUnauthenticated)
            else -> DecryptOutcome.Failed
        }
    }

    private fun decryptV2(content: String, password: CharArray): DecryptOutcome {
        val parts = content.split(":")
        if (parts.size != 6) return DecryptOutcome.Failed
        val paramsPart = parts[2]
        val kv = paramsPart.split(",").mapNotNull { token ->
            val idx = token.indexOf('=')
            if (idx <= 0) null else token.substring(0, idx) to token.substring(idx + 1).toIntOrNull()
        }.toMap()
        val memoryKb = kv["m"] ?: return DecryptOutcome.Failed
        val iterations = kv["t"] ?: return DecryptOutcome.Failed
        val parallelism = kv["p"] ?: return DecryptOutcome.Failed
        if (memoryKb !in 8192..524288 || iterations !in 1..10 || parallelism !in 1..8) {
            return DecryptOutcome.Failed
        }

        val salt = try { Base64.decode(parts[3]) } catch (_: Exception) { return DecryptOutcome.Failed }
        val iv = try { Base64.decode(parts[4]) } catch (_: Exception) { return DecryptOutcome.Failed }
        val ciphertext = try { Base64.decode(parts[5]) } catch (_: Exception) { return DecryptOutcome.Failed }
        if (salt.size !in 8..64 || iv.size != 12 || ciphertext.size < 16) return DecryptOutcome.Failed

        val header = parts.subList(0, 5).joinToString(":")
        val keyBytes = deriveArgon2id(password, salt, iterations, memoryKb, parallelism)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            cipher.updateAAD(header.toByteArray(StandardCharsets.UTF_8))
            DecryptOutcome.Success(cipher.doFinal(ciphertext))
        } catch (_: Exception) {
            DecryptOutcome.Failed
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
        }
    }

    private fun decryptV1Argon2(content: String, password: CharArray): DecryptOutcome {
        val parts = content.substring(7).split(":")
        if (parts.size != 3) return DecryptOutcome.Failed
        val salt = try { Base64.decode(parts[0]) } catch (_: Exception) { return DecryptOutcome.Failed }
        val iv = try { Base64.decode(parts[1]) } catch (_: Exception) { return DecryptOutcome.Failed }
        val ciphertext = try { Base64.decode(parts[2]) } catch (_: Exception) { return DecryptOutcome.Failed }
        if (salt.size !in 8..64 || iv.size != 12) return DecryptOutcome.Failed

        val keyBytes = deriveArgon2id(password, salt, iterations = 3, memoryKb = 128 * 1024, parallelism = 4)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            DecryptOutcome.Success(cipher.doFinal(ciphertext))
        } catch (_: Exception) {
            DecryptOutcome.Failed
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
        }
    }

    private fun decryptLegacyPbkdf2(
        content: String,
        password: CharArray,
        allowLegacyUnauthenticated: Boolean
    ): DecryptOutcome {
        val parts = content.split(":")
        if (parts.size != 3) return DecryptOutcome.Failed
        val salt = try { Base64.decode(parts[0]) } catch (_: Exception) { return DecryptOutcome.Failed }
        val iv = try { Base64.decode(parts[1]) } catch (_: Exception) { return DecryptOutcome.Failed }
        val ciphertext = try { Base64.decode(parts[2]) } catch (_: Exception) { return DecryptOutcome.Failed }
        if (salt.isEmpty() || (iv.size != 12 && iv.size != 16)) return DecryptOutcome.Failed

        if (iv.size == 16 && !allowLegacyUnauthenticated) {
            return DecryptOutcome.LegacyUnauthenticatedRequired
        }

        val keyBytes = derivePbkdf2(password, salt)
        return try {
            val key = SecretKeySpec(keyBytes, "AES")
            val plain = if (iv.size == 12) {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                cipher.doFinal(ciphertext)
            } else {
                val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                cipher.init(Cipher.DECRYPT_MODE, key, IvParameterSpec(iv))
                cipher.doFinal(ciphertext)
            }
            DecryptOutcome.Success(plain)
        } catch (_: Exception) {
            DecryptOutcome.Failed
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
        }
    }

    private fun deriveArgon2id(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        memoryKb: Int,
        parallelism: Int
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

    private fun derivePbkdf2(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, 600000, 256)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
