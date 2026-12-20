package com.sidhant.wallet.util

import android.content.Context
import android.net.Uri
import com.sidhant.wallet.crypto.CryptoManager
import com.sidhant.wallet.data.PassCard
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

object PkpassImporter {
    private val passStyleKeys = listOf(
        "boardingPass",
        "eventTicket",
        "giftCard",
        "storeCard",
        "coupon",
        "generic"
    )

    fun import(context: Context, uri: Uri, crypto: CryptoManager): PassCard? {
        return try {
            var passJsonBytes: ByteArray? = null
            var stripBytes: ByteArray? = null
            var thumbnailBytes: ByteArray? = null
            var logoBytes: ByteArray? = null
            var iconBytes: ByteArray? = null

            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                ZipInputStream(inputStream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val name = entry.name.substringAfterLast('/')
                            when {
                                name.equals("pass.json", ignoreCase = true) -> {
                                    passJsonBytes = readEntryBytes(zip)
                                }
                                name.equals("strip@2x.png", ignoreCase = true) ||
                                    (stripBytes == null && name.equals("strip.png", ignoreCase = true)) -> {
                                    stripBytes = readEntryBytes(zip)
                                }
                                name.equals("thumbnail@2x.png", ignoreCase = true) ||
                                    (thumbnailBytes == null && name.equals("thumbnail.png", ignoreCase = true)) -> {
                                    thumbnailBytes = readEntryBytes(zip)
                                }
                                name.equals("logo@3x.png", ignoreCase = true) ||
                                    name.equals("logo@2x.png", ignoreCase = true) ||
                                    (logoBytes == null && name.equals("logo.png", ignoreCase = true)) -> {
                                    logoBytes = readEntryBytes(zip)
                                }
                                name.equals("icon@2x.png", ignoreCase = true) ||
                                    (iconBytes == null && name.equals("icon.png", ignoreCase = true)) -> {
                                    iconBytes = readEntryBytes(zip)
                                }
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }

            val jsonStr = passJsonBytes?.toString(Charsets.UTF_8) ?: return null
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
            val barcodeEncoding = barcodeObj?.optString("messageEncoding")?.takeIf { it.isNotBlank() }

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

            val stripPath = stripBytes?.let { AttachmentUtils.saveBytes(context, it, crypto) }
            val thumbnailPath = thumbnailBytes?.let { AttachmentUtils.saveBytes(context, it, crypto) }
            val logoPath = (logoBytes ?: iconBytes)?.let { AttachmentUtils.saveBytes(context, it, crypto) }
            if (logoPath != null) {
                fields["logoImagePath"] = logoPath
            }
            if (barcodeEncoding != null) {
                fields["barcodeEncoding"] = barcodeEncoding
            }

            PassCard(
                type = detectedType,
                organizationName = orgName,
                description = description,
                logoText = logoText,
                backgroundColor = parsePkpassColor(json.optString("backgroundColor")),
                foregroundColor = parsePkpassColor(json.optString("foregroundColor")),
                labelColor = parsePkpassColor(json.optString("labelColor")),
                barcodeValue = barcodeValue,
                barcodeFormat = barcodeFormat,
                barcodeAltText = barcodeAltText,
                transitType = transitType,
                relevantDate = relevantDate,
                stripImagePath = stripPath,
                thumbnailImagePath = thumbnailPath,
                fields = fields.takeIf { it.isNotEmpty() }
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun readEntryBytes(zip: ZipInputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        var read = zip.read(buffer)
        while (read != -1) {
            out.write(buffer, 0, read)
            read = zip.read(buffer)
        }
        return out.toByteArray()
    }

    private fun extractFields(array: JSONArray?, target: MutableMap<String, Any?>) {
        if (array == null) return
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val value = obj.opt("value")?.toString()?.takeIf { it.isNotBlank() } ?: continue
            val key = obj.optString("label").takeIf { it.isNotBlank() }
                ?: obj.optString("key").takeIf { it.isNotBlank() }
                ?: continue
            target[key] = value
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
        if (trimmed.startsWith("#")) return trimmed
        val match = Regex("""rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)""").find(trimmed) ?: return null
        val r = match.groupValues[1].toIntOrNull()?.coerceIn(0, 255) ?: return null
        val g = match.groupValues[2].toIntOrNull()?.coerceIn(0, 255) ?: return null
        val b = match.groupValues[3].toIntOrNull()?.coerceIn(0, 255) ?: return null
        return String.format("#%02X%02X%02X", r, g, b)
    }
}
