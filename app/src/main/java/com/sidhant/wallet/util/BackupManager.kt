package com.sidhant.wallet.util

import android.content.Context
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
import java.text.SimpleDateFormat
import java.util.Arrays
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupManager(
    private val context: Context,
    private val dbHelper: DatabaseHelper,
    private val crypto: CryptoManager
) {
    sealed class RestoreResult {
        data object Success : RestoreResult()
        data object WrongPasswordOrCorrupted : RestoreResult()
        data object LegacyUnauthenticatedNeedsConfirmation : RestoreResult()
        data object TooLargeOrMalformed : RestoreResult()
    }

    fun createBackup(password: String): ByteArray {
        val chars = password.toCharArray()
        return try {
            createBackup(chars)
        } finally {
            Arrays.fill(chars, '\u0000')
        }
    }

    fun createBackup(password: CharArray): ByteArray {
        val wallets = dbHelper.getAllWallets()
        val passes = dbHelper.getAllPasses()
        val identities = dbHelper.getAllIdentities()

        val attachmentsMap = linkedMapOf<String, String>()
        val usedNames = mutableSetOf<String>()

        fun registerAttachment(path: String?): String? {
            if (path.isNullOrEmpty()) return path
            attachmentsMap[path]?.let { return it }
            if (!PathSafety.isAllowedAttachmentFile(context, path, allowLegacyFlutter = true)) return null
            val file = File(path)
            if (!file.exists()) return null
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
            put("version", "4.1")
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
                    thumbnailImagePath = registerAttachment(p.thumbnailImagePath),
                    pdfPath = registerAttachment(p.pdfPath),
                    logoImagePath = registerAttachment(p.logoImagePath)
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
                try {
                    zos.putNextEntry(ZipEntry(zipPath))
                    zos.write(plainBytes)
                    zos.closeEntry()
                } finally {
                    Arrays.fill(plainBytes, 0.toByte())
                }
            }
        }
        val unencryptedZip = zipStream.toByteArray()
        return try {
            BackupCrypto.encryptV2(unencryptedZip, password)
        } finally {
            Arrays.fill(unencryptedZip, 0.toByte())
        }
    }

    fun restoreBackup(
        encryptedData: ByteArray,
        password: String,
        allowLegacyUnauthenticated: Boolean = false
    ): RestoreResult {
        val chars = password.toCharArray()
        return try {
            restoreBackup(encryptedData, chars, allowLegacyUnauthenticated)
        } finally {
            Arrays.fill(chars, '\u0000')
        }
    }

    fun restoreBackup(
        encryptedData: ByteArray,
        password: CharArray,
        allowLegacyUnauthenticated: Boolean = false
    ): RestoreResult {
        if (encryptedData.size.toLong() > ZipSafety.MAX_BACKUP_FILE_BYTES) {
            return RestoreResult.TooLargeOrMalformed
        }

        val outcome = BackupCrypto.decrypt(encryptedData, password, allowLegacyUnauthenticated)
        val zipBytes = when (outcome) {
            is BackupCrypto.DecryptOutcome.Success -> outcome.plaintext
            BackupCrypto.DecryptOutcome.LegacyUnauthenticatedRequired -> return RestoreResult.LegacyUnauthenticatedNeedsConfirmation
            BackupCrypto.DecryptOutcome.Failed -> return RestoreResult.WrongPasswordOrCorrupted
        }

        val createdFiles = mutableListOf<File>()
        try {
            val entries = ZipSafety.readZipEntriesBounded(
                input = ByteArrayInputStream(zipBytes),
                maxEntries = ZipSafety.MAX_BACKUP_ENTRIES,
                maxEntryBytes = ZipSafety.MAX_BACKUP_ENTRY_BYTES,
                maxTotalBytes = ZipSafety.MAX_BACKUP_TOTAL_BYTES
            ) { name ->
                name == "data.json" || name.startsWith("attachments/")
            }

            val jsonBytes = entries["data.json"] ?: return RestoreResult.TooLargeOrMalformed
            val root = JSONObject(String(jsonBytes, StandardCharsets.UTF_8))

            val attachmentsDir = PathSafety.attachmentsDir(context).apply { mkdirs() }
            val restoredPaths = mutableMapOf<String, String>()

            for ((entryName, plainBytes) in entries) {
                if (entryName == "data.json" || !entryName.startsWith("attachments/")) continue
                val safeName = File(entryName).name
                if (safeName.isEmpty() || safeName == "." || safeName == "..") continue
                val canonicalKey = "attachments/$safeName"
                val freshFile = File(attachmentsDir, "att_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}")
                try {
                    freshFile.writeBytes(crypto.encryptBytes(plainBytes))
                    createdFiles.add(freshFile)
                    restoredPaths[canonicalKey] = freshFile.absolutePath
                } finally {
                    Arrays.fill(plainBytes, 0.toByte())
                }
            }

            // Strict allowlist: never trust raw absolute paths from backup JSON.
            fun resolvePath(path: String?): String? {
                if (path.isNullOrEmpty()) return null
                return restoredPaths[path]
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
                            thumbnailImagePath = resolvePath(p.thumbnailImagePath),
                            pdfPath = resolvePath(p.pdfPath),
                            logoImagePath = resolvePath(p.logoImagePath)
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
            return RestoreResult.Success
        } catch (_: SizeLimitExceededException) {
            createdFiles.forEach { runCatching { it.delete() } }
            return RestoreResult.TooLargeOrMalformed
        } catch (_: Exception) {
            createdFiles.forEach { runCatching { it.delete() } }
            return RestoreResult.TooLargeOrMalformed
        } finally {
            Arrays.fill(zipBytes, 0.toByte())
        }
    }
}
