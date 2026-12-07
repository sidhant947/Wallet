package com.sidhant.wallet

import com.sidhant.wallet.util.BackupCrypto
import org.bouncycastle.util.encoders.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class BackupCryptoTest {
    @Test
    fun encryptV2RoundtripAndTamperRejection() {
        val plain = "wallet-secret-zip-bytes".toByteArray(StandardCharsets.UTF_8)
        val pass = "StrongPass#2026!".toCharArray()
        val encrypted = BackupCrypto.encryptV2(plain, pass, memoryKb = 8192, iterations = 1, parallelism = 1)

        val ok = BackupCrypto.decrypt(encrypted, "StrongPass#2026!".toCharArray())
        assertTrue(ok is BackupCrypto.DecryptOutcome.Success)
        assertArrayEquals(plain, (ok as BackupCrypto.DecryptOutcome.Success).plaintext)

        val wrongPass = BackupCrypto.decrypt(encrypted, "WrongPass#2026!".toCharArray())
        assertTrue(wrongPass is BackupCrypto.DecryptOutcome.Failed)

        // Tamper with AAD-protected KDF header parameter (t=1 -> t=2)
        val tampered = String(encrypted, StandardCharsets.UTF_8)
            .replace("t=1,", "t=2,")
            .toByteArray(StandardCharsets.UTF_8)
        assertTrue(BackupCrypto.decrypt(tampered, "StrongPass#2026!".toCharArray()) is BackupCrypto.DecryptOutcome.Failed)
    }

    @Test
    fun legacyCbcBackupRequiresExplicitConfirmation() {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val pass = "LegacyPass123!".toCharArray()
        val spec = PBEKeySpec(pass, salt, 600000, 256)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(iv))
        val ct = cipher.doFinal("legacy-zip".toByteArray(StandardCharsets.UTF_8))

        val payload = "${Base64.toBase64String(salt)}:${Base64.toBase64String(iv)}:${Base64.toBase64String(ct)}"
            .toByteArray(StandardCharsets.UTF_8)

        val gated = BackupCrypto.decrypt(payload, pass, allowLegacyUnauthenticated = false)
        assertTrue(gated is BackupCrypto.DecryptOutcome.LegacyUnauthenticatedRequired)

        val allowed = BackupCrypto.decrypt(payload, pass, allowLegacyUnauthenticated = true)
        assertTrue(allowed is BackupCrypto.DecryptOutcome.Success)
        assertArrayEquals("legacy-zip".toByteArray(StandardCharsets.UTF_8), (allowed as BackupCrypto.DecryptOutcome.Success).plaintext)
    }
}
