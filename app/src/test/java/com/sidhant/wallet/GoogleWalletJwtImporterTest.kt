package com.sidhant.wallet

import com.sidhant.wallet.util.GoogleWalletJwtImporter
import org.bouncycastle.util.encoders.UrlBase64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.charset.StandardCharsets

class GoogleWalletJwtImporterTest {
    private fun makeJwt(payloadJson: String): String {
        val header = String(UrlBase64.encode("{\"alg\":\"none\"}".toByteArray(StandardCharsets.UTF_8)), StandardCharsets.UTF_8).trimEnd('.')
        val body = String(UrlBase64.encode(payloadJson.toByteArray(StandardCharsets.UTF_8)), StandardCharsets.UTF_8).trimEnd('.')
        return "$header.$body.sig"
    }

    @Test
    fun rejectsHttpAndSpoofedDomainUrls() {
        val jwt = makeJwt("{\"genericObjects\":[{\"id\":\"1\",\"cardTitle\":{\"defaultValue\":{\"value\":\"Test\"}}}]}")
        assertNull(GoogleWalletJwtImporter.import("http://pay.google.com/gp/v/save/$jwt"))
        assertNull(GoogleWalletJwtImporter.import("https://evil.com/pay.google.com/gp/v/save/$jwt"))
        assertNotNull(GoogleWalletJwtImporter.import("https://pay.google.com/gp/v/save/$jwt"))
    }

    @Test
    fun stripsReservedInternalKeysFromTextModules() {
        val payload = """
            {
              "genericObjects": [{
                "id": "obj-1",
                "cardTitle": {"defaultValue": {"value": "Coffee Club"}},
                "barcode": {"value": "123456", "type": "QR_CODE"},
                "textModulesData": [
                  {"header": "pdfPath", "body": "/data/data/com.sidhant.wallet/shared_prefs/wallet_settings.xml"},
                  {"header": "logoImagePath", "body": "/etc/passwd"},
                  {"header": "isRedeemed", "body": "true"},
                  {"header": "Member Tier", "body": "Gold"}
                ]
              }]
            }
        """.trimIndent()
        val pass = GoogleWalletJwtImporter.import("https://pay.google.com/gp/v/save/${makeJwt(payload)}")
        assertNotNull(pass)
        assertEquals("Gold", pass!!.fields?.get("Member Tier"))
        assertFalse(pass.fields!!.containsKey("pdfPath"))
        assertFalse(pass.fields!!.containsKey("logoImagePath"))
        assertFalse(pass.fields!!.containsKey("isRedeemed"))
    }
}
