package com.sidhant.wallet.util

import android.util.Base64
import com.sidhant.wallet.data.PassCard
import org.json.JSONArray
import org.json.JSONObject

object GoogleWalletJwtImporter {
    fun import(raw: String): PassCard? {
        return try {
            val token = extractJwt(raw) ?: return null
            val parts = token.split('.')
            if (parts.size < 2) return null

            val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val root = JSONObject(String(payloadBytes, Charsets.UTF_8))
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

    private fun extractJwt(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.contains("pay.google.com/gp/v/save/")) {
            return trimmed.substringAfter("pay.google.com/gp/v/save/")
                .substringBefore('?')
                .substringBefore('#')
                .trim('/')
                .takeIf { it.isNotBlank() }
        }
        val jwtMatch = Regex("""eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]*""").find(trimmed)
        return jwtMatch?.value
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
        header?.let { fields["header"] = it }
        subheader?.let { fields["subheader"] = it }

        obj.optString("accountId").takeIf { it.isNotBlank() }?.let { fields["accountId"] = it }
        obj.optString("accountName").takeIf { it.isNotBlank() }?.let { fields["passengerName"] = it }
        obj.optJSONObject("loyaltyPoints")?.optJSONObject("balance")?.let { bal ->
            val pts = bal.opt("int")?.toString() ?: bal.opt("double")?.toString() ?: bal.optString("string")
            if (!pts.isNullOrBlank()) fields["points"] = pts
        }
        obj.optString("cardNumber").takeIf { it.isNotBlank() }?.let { fields["cardNumber"] = it }
        obj.optString("pin").takeIf { it.isNotBlank() }?.let { fields["pin"] = it }
        obj.optJSONObject("balance")?.let { bal ->
            val micros = bal.optLong("micros", -1L)
            if (micros >= 0) fields["balance"] = String.format("%.2f", micros / 1_000_000.0)
            bal.optString("currencyCode").takeIf { it.isNotBlank() }?.let { fields["currencyCode"] = it }
        }
        obj.optJSONObject("seatInfo")?.let { seat ->
            localized(seat.optJSONObject("seat"))?.let { fields["seat"] = it }
            localized(seat.optJSONObject("row"))?.let { fields["row"] = it }
            localized(seat.optJSONObject("section"))?.let { fields["section"] = it }
            localized(seat.optJSONObject("gate"))?.let { fields["gate"] = it }
        }
        obj.optString("passengerName").takeIf { it.isNotBlank() }?.let { fields["passengerName"] = it }
        obj.optJSONObject("boardingAndSeatingInfo")?.let { b ->
            b.optString("seatNumber").takeIf { it.isNotBlank() }?.let { fields["seat"] = it }
            b.optString("boardingGroup").takeIf { it.isNotBlank() }?.let { fields["boardingGroup"] = it }
        }
        cls?.optJSONObject("origin")?.optString("airportIataCode")?.takeIf { it.isNotBlank() }?.let { fields["origin"] = it }
        cls?.optJSONObject("destination")?.optString("airportIataCode")?.takeIf { it.isNotBlank() }?.let { fields["destination"] = it }
        cls?.optJSONObject("flightHeader")?.let { fh ->
            fh.optString("flightNumber").takeIf { it.isNotBlank() }?.let { fields["flightNumber"] = it }
            fh.optJSONObject("carrier")?.optString("carrierIataCode")?.takeIf { it.isNotBlank() }?.let { fields["carrierCode"] = it }
        }
        extractTextModules(obj.optJSONArray("textModulesData"), fields)

        return PassCard(
            type = type,
            organizationName = orgName,
            description = subheader,
            logoText = header,
            backgroundColor = bgColor,
            barcodeValue = barcodeValue,
            barcodeFormat = barcodeFormat,
            barcodeAltText = barcodeAltText,
            fields = fields.takeIf { it.isNotEmpty() }
        )
    }

    private fun extractTextModules(array: JSONArray?, target: MutableMap<String, Any?>) {
        if (array == null) return
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val header = item.optString("header").takeIf { it.isNotBlank() }
                ?: item.optString("id").takeIf { it.isNotBlank() }
                ?: continue
            val body = item.optString("body").takeIf { it.isNotBlank() } ?: continue
            target[header] = body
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
