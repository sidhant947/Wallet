package com.sidhant.wallet.util

import android.content.Context
import android.util.Base64
import com.sidhant.wallet.crypto.CryptoManager
import com.sidhant.wallet.data.DatabaseHelper
import com.sidhant.wallet.data.IdentityCard
import com.sidhant.wallet.data.PassCard
import com.sidhant.wallet.data.WalletCard
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class BackupManager(
    private val context: Context,
    private val dbHelper: DatabaseHelper,
    private val crypto: CryptoManager
) {
    private val secureRandom = SecureRandom()

    fun createBackup(password: String): ByteArray {
        val wallets = dbHelper.getAllWallets()
        val passes = dbHelper.getAllPasses()
        val identities = dbHelper.getAllIdentities()

        val attachmentsMap = linkedMapOf<String, String>()
        val usedNames = mutableSetOf<String>()

        fun registerAttachment(path: String?): String? {
            if (path.isNullOrEmpty()) return path
            attachmentsMap[path]?.let { return it }
            val file = File(path)
            if (!file.exists()) return path
            var candidate = file.name
            var suffix = 1
            while (!usedNames.add(candidate)) {
                candidate = "${suffix}_${file.name}"
                suffix++
            }
            val zipPath = "attachments/$candidate"
            attachmentsMap[path] = zipPath
            return zipPath
        }

        val rootJson = JSONObject().apply {
            put("version", "4.0")
            put("timestamp", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).format(Date()))

            val walletsArr = JSONArray()
            wallets.forEach { w ->
                val mapped = w.copy(
                    frontImagePath = registerAttachment(w.frontImagePath),
                    backImagePath = registerAttachment(w.backImagePath),
                    pdfPath = registerAttachment(w.pdfPath)
                )
                walletsArr.put(mapped.toJsonObject())
            }
            put("wallets", walletsArr)

            val passesArr = JSONArray()
            passes.forEach { p ->
                val mapped = p.copy(
                    frontImagePath = registerAttachment(p.frontImagePath),
                    backImagePath = registerAttachment(p.backImagePath),
                    stripImagePath = registerAttachment(p.stripImagePath),
                    thumbnailImagePath = registerAttachment(p.thumbnailImagePath)
                )
                passesArr.put(mapped.toJsonObject())
            }
            put("passes", passesArr)

            val idArr = JSONArray()
            identities.forEach { id ->
                val mapped = id.copy(
                    frontImagePath = registerAttachment(id.frontImagePath),
                    backImagePath = registerAttachment(id.backImagePath),
                    pdfPath = registerAttachment(id.pdfPath)
                )
                idArr.put(mapped.toJsonObject())
            }
            put("identities", idArr)

            val prefs = context.getSharedPreferences("wallet_settings", Context.MODE_PRIVATE)
            val settingsJson = JSONObject()
            prefs.all.forEach { (k, v) ->
                if (!k.startsWith("master_key") && !k.startsWith("flutter")) {
                    settingsJson.put(k, v)
                }
            }
            put("settings", settingsJson)
        }

        val jsonBytes = rootJson.toString().toByteArray(StandardCharsets.UTF_8)
        val zipStream = ByteArrayOutputStream()
        ZipOutputStream(zipStream).use { zos ->
            zos.putNextEntry(ZipEntry("data.json"))
            zos.write(jsonBytes)
            zos.closeEntry()

            for ((absPath, zipPath) in attachmentsMap) {
                val plainBytes = crypto.decryptFileToBytes(absPath) ?: continue
                zos.putNextEntry(ZipEntry(zipPath))
                zos.write(plainBytes)
                zos.closeEntry()
            }
        }
        val unencryptedZip = zipStream.toByteArray()

        val salt = ByteArray(16)
        secureRandom.nextBytes(salt)
        val keyBytes = crypto.deriveKeyArgon2id(password, salt)
        val key = SecretKeySpec(keyBytes, "AES")

        val iv = ByteArray(12)
        secureRandom.nextBytes(iv)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(unencryptedZip)

        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val cipherB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)

        return "argon2:$saltB64:$ivB64:$cipherB64".toByteArray(StandardCharsets.UTF_8)
    }

    fun restoreBackup(encryptedData: ByteArray, password: String): Boolean {
        return try {
            val content = String(encryptedData, StandardCharsets.UTF_8)
            val zipBytes: ByteArray

            if (content.contains(":")) {
                val isArgon2 = content.startsWith("argon2:")
                val payload = if (isArgon2) content.substring(7) else content
                val parts = payload.split(":")
                if (parts.size != 3) return false

                val salt = Base64.decode(parts[0], Base64.NO_WRAP)
                val iv = Base64.decode(parts[1], Base64.NO_WRAP)
                val ciphertext = Base64.decode(parts[2], Base64.NO_WRAP)

                val keyBytes = if (isArgon2) {
                    crypto.deriveKeyArgon2id(password, salt)
                } else {
                    crypto.deriveKeyPBKDF2(password, salt)
                }
                val key = SecretKeySpec(keyBytes, "AES")

                if (iv.size == 12) {
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                    zipBytes = cipher.doFinal(ciphertext)
                } else {
                    val cipher = Cipher.getInstance("AES/CBC/PKCS7Padding")
                    cipher.init(Cipher.DECRYPT_MODE, key, IvParameterSpec(iv))
                    zipBytes = cipher.doFinal(ciphertext)
                }
            } else {
                return false
            }

            var jsonString: String? = null
            val attachmentBlobs = mutableMapOf<String, ByteArray>()
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    if (entry.name == "data.json") {
                        val out = ByteArrayOutputStream()
                        zis.copyTo(out)
                        jsonString = out.toString(StandardCharsets.UTF_8.name())
                    } else if (!entry.isDirectory && entry.name.startsWith("attachments/")) {
                        val safeName = File(entry.name).name
                        if (safeName.isNotEmpty() && safeName != "." && safeName != "..") {
                            val out = ByteArrayOutputStream()
                            zis.copyTo(out)
                            attachmentBlobs["attachments/$safeName"] = out.toByteArray()
                        }
                    }
                    entry = zis.nextEntry
                }
            }

            if (jsonString == null) return false
            val root = JSONObject(jsonString!!)

            val attachmentsDir = File(context.filesDir, "attachments").apply { mkdirs() }
            val restoredPaths = mutableMapOf<String, String>()
            for ((zipPath, plainBytes) in attachmentBlobs) {
                val safeName = File(zipPath).name
                val targetFile = File(attachmentsDir, safeName)
                targetFile.writeBytes(crypto.encryptBytes(plainBytes))
                restoredPaths[zipPath] = targetFile.absolutePath
            }

            fun resolvePath(path: String?): String? {
                if (path.isNullOrEmpty()) return path
                return restoredPaths[path] ?: path
            }

            val wallets = mutableListOf<WalletCard>()
            if (root.has("wallets")) {
                val arr = root.getJSONArray("wallets")
                for (i in 0 until arr.length()) {
                    val w = WalletCard.fromJsonObject(arr.getJSONObject(i))
                    wallets.add(
                        w.copy(
                            frontImagePath = resolvePath(w.frontImagePath),
                            backImagePath = resolvePath(w.backImagePath),
                            pdfPath = resolvePath(w.pdfPath)
                        )
                    )
                }
            }

            val passes = mutableListOf<PassCard>()
            if (root.has("passes")) {
                val arr = root.getJSONArray("passes")
                for (i in 0 until arr.length()) {
                    val p = PassCard.fromJsonObject(arr.getJSONObject(i))
                    passes.add(
                        p.copy(
                            frontImagePath = resolvePath(p.frontImagePath),
                            backImagePath = resolvePath(p.backImagePath),
                            stripImagePath = resolvePath(p.stripImagePath),
                            thumbnailImagePath = resolvePath(p.thumbnailImagePath)
                        )
                    )
                }
            }

            val identities = mutableListOf<IdentityCard>()
            if (root.has("identities")) {
                val arr = root.getJSONArray("identities")
                for (i in 0 until arr.length()) {
                    val id = IdentityCard.fromJsonObject(arr.getJSONObject(i))
                    identities.add(
                        id.copy(
                            frontImagePath = resolvePath(id.frontImagePath),
                            backImagePath = resolvePath(id.backImagePath),
                            pdfPath = resolvePath(id.pdfPath)
                        )
                    )
                }
            }

            dbHelper.replaceAllData(wallets, passes, identities)
            true
        } catch (_: Exception) {
            false
        }
    }
}
