package com.sidhant.wallet.util

import com.sidhant.wallet.data.PassCard
import com.sidhant.wallet.data.isReservedPassFieldKey
import org.bouncycastle.util.encoders.UrlBase64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.nio.charset.StandardCharsets

object GoogleWalletJwtImporter {
    private const val MAX_INPUT_CHARS = 256 * 1024
    private const val MAX_FIELDS = 50
    private const val MAX_FIELD_CHARS = 512

    private val STANDALONE_JWT_REGEX = Regex("""^eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]*$""")

    fun import(raw: String): PassCard? {
        if (raw.length > MAX_INPUT_CHARS) return null
        return try {
            val token = extractJwt(raw) ?: return null
            val parts = token.split('.')
            if (parts.size < 2) return null

            val payloadBytes = decodeBase64Url(parts[1]) ?: return null
            val root = JSONObject(String(payloadBytes, StandardCharsets.UTF_8))
            val payload = root.optJSONObject("payload") ?: root

            val mappings = listOf(
                Triple("flightObjects", "flightClasses", "boardingPass"),
                Triple("eventTicketObjects", "eventTicketClasses", "eventTicket"),
                Triple("loyaltyObjects", "loyaltyClasses", "storeCard"),
                Triple("giftCardObjects", "giftCardClasses", "giftCard"),
                Triple("offerObjects", "offerClasses", "coupon"),
                Triple("transitObjects", "transitClasses", "transit"),
                Triple("genericObjects", "genericClasses", "generic")
            )

            for ((objKey, classKey, passType) in mappings) {
                val obj = payload.optJSONArray(objKey)?.optJSONObject(0) ?: continue
                val cls = payload.optJSONArray(classKey)?.optJSONObject(0)
                return buildPassCard(passType, obj, cls)
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    internal fun extractJwt(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            val uri = try { URI(trimmed) } catch (_: Exception) { return null }
            if (!uri.scheme.equals("https", ignoreCase = true)) return null
            if (!uri.host.equals("pay.google.com", ignoreCase = true)) return null
            val path = uri.rawPath ?: return null
            if (!path.startsWith("/gp/v/save/")) return null
            val candidate = path.removePrefix("/gp/v/save/").trim('/')
            return candidate.takeIf { STANDALONE_JWT_REGEX.matches(it) }
        }
        return trimmed.takeIf { STANDALONE_JWT_REGEX.matches(it) }
    }

    private fun decodeBase64Url(segment: String): ByteArray? {
        if (segment.isEmpty()) return null
        return try {
            val padded = when (segment.length % 4) {
                2 -> "$segment.."
                3 -> "$segment."
                else -> segment
            }
            UrlBase64.decode(padded)
        } catch (_: Exception) {
            null
        }
    }

    private fun buildPassCard(type: String, obj: JSONObject, cls: JSONObject?): PassCard {
        val barcodeObj = obj.optJSONObject("barcode")
        val barcodeValue = barcodeObj?.optString("value")?.takeIf { it.isNotBlank() }
            ?: obj.optString("id").takeIf { it.isNotBlank() }
            ?: "WALLET-PASS"
        val barcodeFormat = mapBarcodeFormat(barcodeObj?.optString("type"))
        val barcodeAltText = barcodeObj?.optString("alternateText")?.takeIf { it.isNotBlank() }

        val orgName = localized(cls?.optJSONObject("issuerName"))
            ?: cls?.optString("issuerName")?.takeIf { it.isNotBlank() && !it.startsWith("{") }
            ?: localized(obj.optJSONObject("cardTitle"))
            ?: localized(cls?.optJSONObject("programName"))
            ?: cls?.optString("programName")?.takeIf { it.isNotBlank() && !it.startsWith("{") }
            ?: localized(cls?.optJSONObject("eventName"))
            ?: cls?.optString("merchantName")?.takeIf { it.isNotBlank() }
            ?: "Google Wallet Pass"

        val header = localized(obj.optJSONObject("header"))
            ?: localized(cls?.optJSONObject("eventName"))
            ?: localized(obj.optJSONObject("title"))
        val subheader = localized(obj.optJSONObject("subheader"))
        val bgColor = obj.optString("hexBackgroundColor").takeIf { it.isNotBlank() }
            ?: cls?.optString("hexBackgroundColor")?.takeIf { it.isNotBlank() }

        val fields = mutableMapOf<String, Any?>()
        header?.let { fields["header"] = it.take(MAX_FIELD_CHARS) }
        subheader?.let { fields["subheader"] = it.take(MAX_FIELD_CHARS) }

        obj.optString("accountId").takeIf { it.isNotBlank() }?.let { fields["accountId"] = it.take(MAX_FIELD_CHARS) }
        obj.optString("accountName").takeIf { it.isNotBlank() }?.let { fields["passengerName"] = it.take(MAX_FIELD_CHARS) }
        obj.optJSONObject("loyaltyPoints")?.optJSONObject("balance")?.let { bal ->
            val pts = bal.opt("int")?.toString() ?: bal.opt("double")?.toString() ?: bal.optString("string")
            if (!pts.isNullOrBlank()) fields["points"] = pts.take(MAX_FIELD_CHARS)
        }
        obj.optString("cardNumber").takeIf { it.isNotBlank() }?.let { fields["cardNumber"] = it.take(MAX_FIELD_CHARS) }
        obj.optString("pin").takeIf { it.isNotBlank() }?.let { fields["pin"] = it.take(MAX_FIELD_CHARS) }
        obj.optJSONObject("balance")?.let { bal ->
            val micros = bal.optLong("micros", -1L)
            if (micros >= 0) fields["balance"] = String.format("%.2f", micros / 1_000_000.0)
            bal.optString("currencyCode").takeIf { it.isNotBlank() }?.let { fields["currencyCode"] = it.take(MAX_FIELD_CHARS) }
        }
        obj.optJSONObject("seatInfo")?.let { seat ->
            localized(seat.optJSONObject("seat"))?.let { fields["seat"] = it.take(MAX_FIELD_CHARS) }
            localized(seat.optJSONObject("row"))?.let { fields["row"] = it.take(MAX_FIELD_CHARS) }
            localized(seat.optJSONObject("section"))?.let { fields["section"] = it.take(MAX_FIELD_CHARS) }
            localized(seat.optJSONObject("gate"))?.let { fields["gate"] = it.take(MAX_FIELD_CHARS) }
        }
        obj.optString("passengerName").takeIf { it.isNotBlank() }?.let { fields["passengerName"] = it.take(MAX_FIELD_CHARS) }
        obj.optJSONObject("boardingAndSeatingInfo")?.let { b ->
            b.optString("seatNumber").takeIf { it.isNotBlank() }?.let { fields["seat"] = it.take(MAX_FIELD_CHARS) }
            b.optString("boardingGroup").takeIf { it.isNotBlank() }?.let { fields["boardingGroup"] = it.take(MAX_FIELD_CHARS) }
        }
        cls?.optJSONObject("origin")?.optString("airportIataCode")?.takeIf { it.isNotBlank() }?.let { fields["origin"] = it.take(MAX_FIELD_CHARS) }
        cls?.optJSONObject("destination")?.optString("airportIataCode")?.takeIf { it.isNotBlank() }?.let { fields["destination"] = it.take(MAX_FIELD_CHARS) }
        cls?.optJSONObject("flightHeader")?.let { fh ->
            fh.optString("flightNumber").takeIf { it.isNotBlank() }?.let { fields["flightNumber"] = it.take(MAX_FIELD_CHARS) }
            fh.optJSONObject("carrier")?.optString("carrierIataCode")?.takeIf { it.isNotBlank() }?.let { fields["carrierCode"] = it.take(MAX_FIELD_CHARS) }
        }
        extractTextModules(obj.optJSONArray("textModulesData"), fields)

        return PassCard(
            type = type,
            organizationName = orgName.take(MAX_FIELD_CHARS),
            description = subheader?.take(MAX_FIELD_CHARS),
            logoText = header?.take(MAX_FIELD_CHARS),
            backgroundColor = bgColor?.take(32),
            barcodeValue = barcodeValue.take(4096),
            barcodeFormat = barcodeFormat,
            barcodeAltText = barcodeAltText?.take(MAX_FIELD_CHARS),
            fields = fields.takeIf { it.isNotEmpty() }
        )
    }

    private fun extractTextModules(array: JSONArray?, target: MutableMap<String, Any?>) {
        if (array == null) return
        for (i in 0 until array.length()) {
            if (target.size >= MAX_FIELDS) break
            val item = array.optJSONObject(i) ?: continue
            val header = item.optString("header").takeIf { it.isNotBlank() }
                ?: item.optString("id").takeIf { it.isNotBlank() }
                ?: continue
            val cleanKey = header.take(MAX_FIELD_CHARS)
            if (isReservedPassFieldKey(cleanKey)) continue
            val body = item.optString("body").takeIf { it.isNotBlank() }?.take(MAX_FIELD_CHARS) ?: continue
            target[cleanKey] = body
        }
    }

    private fun localized(obj: JSONObject?): String? {
        if (obj == null) return null
        return obj.optJSONObject("defaultValue")?.optString("value")?.takeIf { it.isNotBlank() }
    }

    private fun mapBarcodeFormat(type: String?): String = when (type) {
        "PDF_417" -> "PDF_417"
        "AZTEC" -> "AZTEC"
        "CODE_128" -> "CODE_128"
        "EAN_13" -> "EAN_13"
        else -> "QR_CODE"
    }
}
