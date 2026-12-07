package com.sidhant.wallet.data

import org.json.JSONObject

data class WalletCard(
    val id: Long? = null,
    val name: String,
    val number: String,
    val expiry: String,
    val network: String? = null,
    val issuer: String? = null,
    val customFields: Map<String, String>? = null,
    val spends: String? = null,
    val rewards: String? = null,
    val annualFeeWaiver: String? = null,
    val maxlimit: String? = null,
    val cardtype: String? = null,
    val billdate: String? = null,
    val category: String? = null,
    val color: String? = null,
    val frontImagePath: String? = null,
    val backImagePath: String? = null,
    val pdfPath: String? = null,
    val pdfName: String? = null,
    val note: String? = null,
    val orderIndex: Int = 0
) {
    fun toJsonObject(): JSONObject {
        val json = JSONObject()
        json.put("id", id ?: JSONObject.NULL)
        json.put("name", name)
        json.put("number", number)
        json.put("expiry", expiry)
        json.put("network", network ?: JSONObject.NULL)
        json.put("issuer", issuer ?: JSONObject.NULL)
        if (customFields != null) {
            val cfJson = JSONObject()
            customFields.forEach { (k, v) -> cfJson.put(k, v) }
            json.put("customFields", cfJson.toString())
        } else {
            json.put("customFields", JSONObject.NULL)
        }
        json.put("spends", spends ?: JSONObject.NULL)
        json.put("rewards", rewards ?: JSONObject.NULL)
        json.put("annualFeeWaiver", annualFeeWaiver ?: JSONObject.NULL)
        json.put("maxlimit", maxlimit ?: JSONObject.NULL)
        json.put("cardtype", cardtype ?: JSONObject.NULL)
        json.put("billdate", billdate ?: JSONObject.NULL)
        json.put("category", category ?: JSONObject.NULL)
        json.put("color", color ?: JSONObject.NULL)
        json.put("frontImagePath", frontImagePath ?: JSONObject.NULL)
        json.put("backImagePath", backImagePath ?: JSONObject.NULL)
        json.put("pdfPath", pdfPath ?: JSONObject.NULL)
        json.put("pdfName", pdfName ?: JSONObject.NULL)
        json.put("note", note ?: JSONObject.NULL)
        json.put("orderIndex", orderIndex)
        return json
    }

    companion object {
        fun fromJsonObject(json: JSONObject): WalletCard {
            val customFieldsMap = if (json.has("customFields") && !json.isNull("customFields")) {
                val cfStr = json.optString("customFields")
                if (cfStr.startsWith("{")) {
                    val cfObj = JSONObject(cfStr)
                    val map = mutableMapOf<String, String>()
                    cfObj.keys().forEach { k -> map[k] = cfObj.optString(k) }
                    map
                } else null
            } else null

            return WalletCard(
                id = if (json.has("id") && !json.isNull("id")) json.optLong("id") else null,
                name = json.optString("name", ""),
                number = json.optString("number", ""),
                expiry = json.optString("expiry", ""),
                network = if (json.isNull("network")) null else json.optString("network"),
                issuer = if (json.isNull("issuer")) null else json.optString("issuer"),
                customFields = customFieldsMap,
                spends = if (json.isNull("spends")) null else json.optString("spends"),
                rewards = if (json.isNull("rewards")) null else json.optString("rewards"),
                annualFeeWaiver = if (json.isNull("annualFeeWaiver")) null else json.optString("annualFeeWaiver"),
                maxlimit = if (json.isNull("maxlimit")) null else json.optString("maxlimit"),
                cardtype = if (json.isNull("cardtype")) null else json.optString("cardtype"),
                billdate = if (json.isNull("billdate")) null else json.optString("billdate"),
                category = if (json.isNull("category")) null else json.optString("category"),
                color = if (json.isNull("color")) null else json.optString("color"),
                frontImagePath = if (json.isNull("frontImagePath")) null else json.optString("frontImagePath"),
                backImagePath = if (json.isNull("backImagePath")) null else json.optString("backImagePath"),
                pdfPath = if (json.isNull("pdfPath")) null else json.optString("pdfPath"),
                pdfName = if (json.isNull("pdfName")) null else json.optString("pdfName"),
                note = if (json.isNull("note")) null else json.optString("note"),
                orderIndex = json.optInt("orderIndex", 0)
            )
        }
    }
}

/** Keys that hold internal state and must never be taken from untrusted `fields` input. */
val RESERVED_PASS_FIELD_KEYS: Set<String> = setOf("pdfpath", "logoimagepath", "isredeemed")

fun isReservedPassFieldKey(key: String): Boolean = key.trim().lowercase() in RESERVED_PASS_FIELD_KEYS

data class PassCard(
    val id: Long? = null,
    val type: String = "generic",
    val organizationName: String,
    val description: String? = null,
    val logoText: String? = null,
    val backgroundColor: String? = null,
    val foregroundColor: String? = null,
    val labelColor: String? = null,
    val barcodeValue: String,
    val barcodeFormat: String? = null,
    val barcodeAltText: String? = null,
    val transitType: String? = null,
    val relevantDate: String? = null,
    val frontImagePath: String? = null,
    val backImagePath: String? = null,
    val stripImagePath: String? = null,
    val thumbnailImagePath: String? = null,
    val pdfPath: String? = null,
    val logoImagePath: String? = null,
    val isRedeemed: Boolean = false,
    val fields: Map<String, Any?>? = null,
    val note: String? = null,
    val orderIndex: Int = 0
) {
    fun toJsonObject(): JSONObject {
        val json = JSONObject()
        json.put("id", id ?: JSONObject.NULL)
        json.put("type", type)
        json.put("organizationName", organizationName)
        json.put("description", description ?: JSONObject.NULL)
        json.put("logoText", logoText ?: JSONObject.NULL)
        json.put("backgroundColor", backgroundColor ?: JSONObject.NULL)
        json.put("foregroundColor", foregroundColor ?: JSONObject.NULL)
        json.put("labelColor", labelColor ?: JSONObject.NULL)
        json.put("barcodeValue", barcodeValue)
        json.put("barcodeFormat", barcodeFormat ?: JSONObject.NULL)
        json.put("barcodeAltText", barcodeAltText ?: JSONObject.NULL)
        json.put("transitType", transitType ?: JSONObject.NULL)
        json.put("relevantDate", relevantDate ?: JSONObject.NULL)
        json.put("frontImagePath", frontImagePath ?: JSONObject.NULL)
        json.put("backImagePath", backImagePath ?: JSONObject.NULL)
        json.put("stripImagePath", stripImagePath ?: JSONObject.NULL)
        json.put("thumbnailImagePath", thumbnailImagePath ?: JSONObject.NULL)
        json.put("pdfPath", pdfPath ?: JSONObject.NULL)
        json.put("logoImagePath", logoImagePath ?: JSONObject.NULL)
        json.put("isRedeemed", isRedeemed)
        if (fields != null) {
            val fJson = JSONObject()
            fields.forEach { (k, v) -> if (!isReservedPassFieldKey(k)) fJson.put(k, v ?: JSONObject.NULL) }
            json.put("fields", fJson.toString())
        } else {
            json.put("fields", JSONObject.NULL)
        }
        json.put("note", note ?: JSONObject.NULL)
        json.put("orderIndex", orderIndex)
        return json
    }

    companion object {
        fun fromJsonObject(json: JSONObject): PassCard {
            val fieldsMap = if (json.has("fields") && !json.isNull("fields")) {
                val fStr = json.optString("fields")
                if (fStr.startsWith("{")) {
                    val fObj = JSONObject(fStr)
                    val map = mutableMapOf<String, Any?>()
                    fObj.keys().forEach { k -> map[k] = if (fObj.isNull(k)) null else fObj.get(k) }
                    map
                } else null
            } else null

            // Backups created before v2.0.2 stored internal state inside `fields`; lift it out.
            val legacyPdf = fieldsMap?.get("pdfPath") as? String
            val legacyLogo = fieldsMap?.get("logoImagePath") as? String
            val legacyRedeemed = fieldsMap?.get("isRedeemed") as? Boolean
            val cleanFields = fieldsMap?.filterKeys { !isReservedPassFieldKey(it) }?.takeIf { it.isNotEmpty() }

            return PassCard(
                id = if (json.has("id") && !json.isNull("id")) json.optLong("id") else null,
                type = json.optString("type", "generic"),
                organizationName = json.optString("organizationName", ""),
                description = if (json.isNull("description")) null else json.optString("description"),
                logoText = if (json.isNull("logoText")) null else json.optString("logoText"),
                backgroundColor = if (json.isNull("backgroundColor")) null else json.optString("backgroundColor"),
                foregroundColor = if (json.isNull("foregroundColor")) null else json.optString("foregroundColor"),
                labelColor = if (json.isNull("labelColor")) null else json.optString("labelColor"),
                barcodeValue = json.optString("barcodeValue", ""),
                barcodeFormat = if (json.isNull("barcodeFormat")) null else json.optString("barcodeFormat"),
                barcodeAltText = if (json.isNull("barcodeAltText")) null else json.optString("barcodeAltText"),
                transitType = if (json.isNull("transitType")) null else json.optString("transitType"),
                relevantDate = if (json.isNull("relevantDate")) null else json.optString("relevantDate"),
                frontImagePath = if (json.isNull("frontImagePath")) null else json.optString("frontImagePath"),
                backImagePath = if (json.isNull("backImagePath")) null else json.optString("backImagePath"),
                stripImagePath = if (json.isNull("stripImagePath")) null else json.optString("stripImagePath"),
                thumbnailImagePath = if (json.isNull("thumbnailImagePath")) null else json.optString("thumbnailImagePath"),
                pdfPath = if (!json.has("pdfPath") || json.isNull("pdfPath")) legacyPdf else json.optString("pdfPath"),
                logoImagePath = if (!json.has("logoImagePath") || json.isNull("logoImagePath")) legacyLogo else json.optString("logoImagePath"),
                isRedeemed = if (json.has("isRedeemed")) json.optBoolean("isRedeemed", false) else (legacyRedeemed ?: false),
                fields = cleanFields,
                note = if (json.isNull("note")) null else json.optString("note"),
                orderIndex = json.optInt("orderIndex", 0)
            )
        }
    }
}

data class IdentityCard(
    val id: Long? = null,
    val name: String,
    val value: String,
    val cardType: String = "Identity Card",
    val frontImagePath: String? = null,
    val backImagePath: String? = null,
    val pdfPath: String? = null,
    val pdfName: String? = null,
    val color: String? = null,
    val note: String? = null,
    val orderIndex: Int = 0
) {
    fun toJsonObject(): JSONObject {
        val json = JSONObject()
        json.put("id", id ?: JSONObject.NULL)
        json.put("name", name)
        json.put("value", value)
        json.put("cardType", cardType)
        json.put("frontImagePath", frontImagePath ?: JSONObject.NULL)
        json.put("backImagePath", backImagePath ?: JSONObject.NULL)
        json.put("pdfPath", pdfPath ?: JSONObject.NULL)
        json.put("pdfName", pdfName ?: JSONObject.NULL)
        json.put("color", color ?: JSONObject.NULL)
        json.put("note", note ?: JSONObject.NULL)
        json.put("orderIndex", orderIndex)
        return json
    }

    companion object {
        fun fromJsonObject(json: JSONObject): IdentityCard {
            return IdentityCard(
                id = if (json.has("id") && !json.isNull("id")) json.optLong("id") else null,
                name = json.optString("name", ""),
                value = json.optString("value", ""),
                cardType = json.optString("cardType", "Identity Card"),
                frontImagePath = if (json.isNull("frontImagePath")) null else json.optString("frontImagePath"),
                backImagePath = if (json.isNull("backImagePath")) null else json.optString("backImagePath"),
                pdfPath = if (json.isNull("pdfPath")) null else json.optString("pdfPath"),
                pdfName = if (json.isNull("pdfName")) null else json.optString("pdfName"),
                color = if (json.isNull("color")) null else json.optString("color"),
                note = if (json.isNull("note")) null else json.optString("note"),
                orderIndex = json.optInt("orderIndex", 0)
            )
        }
    }
}

data class AppSettings(
    val themeMode: String = "system",
    val requireBiometric: Boolean = false,
    val paymentsOnlyMode: Boolean = false,
    val defaultScreenIndex: Int = 0
)
