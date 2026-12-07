package com.sidhant.wallet.util

import android.content.Context
import android.net.Uri
import com.sidhant.wallet.crypto.CryptoManager
import com.sidhant.wallet.data.PassCard
import com.sidhant.wallet.data.isReservedPassFieldKey
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

data class PkpassImportDraft(
    val passCard: PassCard,
    val stripBytes: ByteArray?,
    val thumbnailBytes: ByteArray?,
    val logoBytes: ByteArray?,
    val manifestVerified: Boolean
)

object PkpassImporter {
    private const val MAX_FIELDS = 50
    private const val MAX_FIELD_CHARS = 512

    private val passStyleKeys = listOf(
        "boardingPass",
        "eventTicket",
        "giftCard",
        "storeCard",
        "coupon",
        "generic"
    )

    fun parseDraft(context: Context, uri: Uri): PkpassImportDraft? {
        return try {
            val entries = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                ZipSafety.readZipEntriesBounded(
                    input = inputStream,
                    maxEntries = ZipSafety.MAX_PKPASS_ENTRIES,
                    maxEntryBytes = ZipSafety.MAX_PKPASS_ENTRY_BYTES,
                    maxTotalBytes = ZipSafety.MAX_PKPASS_TOTAL_BYTES
                )
            } ?: return null

            var passJsonBytes: ByteArray? = null
            var manifestBytes: ByteArray? = null
            var stripBytes: ByteArray? = null
            var thumbnailBytes: ByteArray? = null
            var logoBytes: ByteArray? = null
            var iconBytes: ByteArray? = null
            var passJsonEntryName: String? = null

            for ((rawName, bytes) in entries) {
                val name = rawName.substringAfterLast('/')
                when {
                    name.equals("pass.json", ignoreCase = true) -> {
                        passJsonBytes = bytes
                        passJsonEntryName = rawName
                    }
                    name.equals("manifest.json", ignoreCase = true) -> {
                        manifestBytes = bytes
                    }
                    name.equals("strip@2x.png", ignoreCase = true) ||
                        (stripBytes == null && name.equals("strip.png", ignoreCase = true)) -> {
                        stripBytes = bytes
                    }
                    name.equals("thumbnail@2x.png", ignoreCase = true) ||
                        (thumbnailBytes == null && name.equals("thumbnail.png", ignoreCase = true)) -> {
                        thumbnailBytes = bytes
                    }
                    name.equals("logo@3x.png", ignoreCase = true) ||
                        name.equals("logo@2x.png", ignoreCase = true) ||
                        (logoBytes == null && name.equals("logo.png", ignoreCase = true)) -> {
                        logoBytes = bytes
                    }
                    name.equals("icon@2x.png", ignoreCase = true) ||
                        (iconBytes == null && name.equals("icon.png", ignoreCase = true)) -> {
                        iconBytes = bytes
                    }
                }
            }

            val pJsonBytes = passJsonBytes ?: return null

            // Verify manifest.json digest for pass.json if manifest is present; reject tampered archives.
            var manifestVerified = false
            if (manifestBytes != null && passJsonEntryName != null) {
                val manifestObj = JSONObject(manifestBytes.toString(Charsets.UTF_8))
                val expectedHex = manifestObj.optString(passJsonEntryName).takeIf { it.isNotBlank() }
                    ?: manifestObj.optString("pass.json").takeIf { it.isNotBlank() }
                if (expectedHex != null) {
                    val alg = when (expectedHex.length) {
                        40 -> "SHA-1"
                        64 -> "SHA-256"
                        else -> return null
                    }
                    val actualHex = MessageDigest.getInstance(alg)
                        .digest(pJsonBytes)
                        .joinToString("") { "%02x".format(it) }
                    if (!actualHex.equals(expectedHex, ignoreCase = true)) {
                        return null
                    }
                    manifestVerified = true
                }
            }

            val jsonStr = pJsonBytes.toString(Charsets.UTF_8)
            val json = JSONObject(jsonStr)

            var detectedType = "generic"
            var styleObj: JSONObject? = null
            for (key in passStyleKeys) {
                if (json.has(key)) {
                    detectedType = key
                    styleObj = json.optJSONObject(key)
                    break
                }
            }

            val barcodeObj = json.optJSONArray("barcodes")?.optJSONObject(0) ?: json.optJSONObject("barcode")
            val barcodeValue = barcodeObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: json.optString("serialNumber").takeIf { it.isNotBlank() }
                ?: "PKPASS"
            val barcodeFormat = mapBarcodeFormat(barcodeObj?.optString("format"))
            val barcodeAltText = barcodeObj?.optString("altText")?.takeIf { it.isNotBlank() }

            val orgName = json.optString("organizationName").takeIf { it.isNotBlank() }
                ?: json.optString("description").takeIf { it.isNotBlank() }
                ?: "Imported Pass"
            val description = json.optString("description").takeIf { it.isNotBlank() && it != orgName }
            val logoText = json.optString("logoText").takeIf { it.isNotBlank() }
            val relevantDate = json.optString("relevantDate").takeIf { it.isNotBlank() }

            val fields = mutableMapOf<String, Any?>()
            if (styleObj != null) {
                extractFields(styleObj.optJSONArray("headerFields"), fields)
                extractFields(styleObj.optJSONArray("primaryFields"), fields)
                extractFields(styleObj.optJSONArray("secondaryFields"), fields)
                extractFields(styleObj.optJSONArray("auxiliaryFields"), fields)
                extractFields(styleObj.optJSONArray("backFields"), fields)
            }

            val transitType = styleObj?.optString("transitType")?.let {
                when {
                    it.contains("Air", ignoreCase = true) -> "AIR"
                    it.contains("Train", ignoreCase = true) || it.contains("Rail", ignoreCase = true) -> "RAIL"
                    it.contains("Bus", ignoreCase = true) -> "BUS"
                    it.contains("Boat", ignoreCase = true) -> "FERRY"
                    else -> null
                }
            }

            val passCard = PassCard(
                type = detectedType,
                organizationName = orgName.take(MAX_FIELD_CHARS),
                description = description?.take(MAX_FIELD_CHARS),
                logoText = logoText?.take(MAX_FIELD_CHARS),
                backgroundColor = parsePkpassColor(json.optString("backgroundColor")),
                foregroundColor = parsePkpassColor(json.optString("foregroundColor")),
                labelColor = parsePkpassColor(json.optString("labelColor")),
                barcodeValue = barcodeValue.take(4096),
                barcodeFormat = barcodeFormat,
                barcodeAltText = barcodeAltText?.take(MAX_FIELD_CHARS),
                transitType = transitType,
                relevantDate = relevantDate?.take(MAX_FIELD_CHARS),
                fields = fields.takeIf { it.isNotEmpty() }
            )

            PkpassImportDraft(
                passCard = passCard,
                stripBytes = stripBytes,
                thumbnailBytes = thumbnailBytes,
                logoBytes = logoBytes ?: iconBytes,
                manifestVerified = manifestVerified
            )
        } catch (_: Exception) {
            null
        }
    }

    fun commitDraft(context: Context, draft: PkpassImportDraft, crypto: CryptoManager): PassCard {
        val stripPath = draft.stripBytes?.let { AttachmentUtils.saveBytes(context, it, crypto) }
        val thumbnailPath = draft.thumbnailBytes?.let { AttachmentUtils.saveBytes(context, it, crypto) }
        val logoPath = draft.logoBytes?.let { AttachmentUtils.saveBytes(context, it, crypto) }
        return draft.passCard.copy(
            stripImagePath = stripPath,
            thumbnailImagePath = thumbnailPath,
            logoImagePath = logoPath
        )
    }

    fun import(context: Context, uri: Uri, crypto: CryptoManager): PassCard? {
        val draft = parseDraft(context, uri) ?: return null
        return commitDraft(context, draft, crypto)
    }

    private fun extractFields(array: JSONArray?, target: MutableMap<String, Any?>) {
        if (array == null) return
        for (i in 0 until array.length()) {
            if (target.size >= MAX_FIELDS) break
            val obj = array.optJSONObject(i) ?: continue
            val value = obj.opt("value")?.toString()?.takeIf { it.isNotBlank() }?.take(MAX_FIELD_CHARS) ?: continue
            val key = obj.optString("label").takeIf { it.isNotBlank() }
                ?: obj.optString("key").takeIf { it.isNotBlank() }
                ?: continue
            val cleanKey = key.take(MAX_FIELD_CHARS)
            if (isReservedPassFieldKey(cleanKey)) continue
            target[cleanKey] = value
        }
    }

    private fun mapBarcodeFormat(format: String?): String = when (format) {
        "PKBarcodeFormatPDF417" -> "PDF_417"
        "PKBarcodeFormatAztec" -> "AZTEC"
        "PKBarcodeFormatCode128" -> "CODE_128"
        else -> "QR_CODE"
    }

    private fun parsePkpassColor(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (trimmed.matches(Regex("""^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$"""))) return trimmed
        val match = Regex("""rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)""").find(trimmed) ?: return null
        val r = match.groupValues[1].toIntOrNull()?.coerceIn(0, 255) ?: return null
        val g = match.groupValues[2].toIntOrNull()?.coerceIn(0, 255) ?: return null
        val b = match.groupValues[3].toIntOrNull()?.coerceIn(0, 255) ?: return null
        return String.format("#%02X%02X%02X", r, g, b)
    }
}
