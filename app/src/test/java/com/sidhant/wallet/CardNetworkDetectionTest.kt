package com.sidhant.wallet

import com.sidhant.wallet.ui.screens.detectCardNetwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardNetworkDetectionTest {
    @Test
    fun detectsUnionPayPrefix62() {
        assertEquals("unionpay", detectCardNetwork("6221260000000000"))
        assertEquals("unionpay", detectCardNetwork("6259 1234 5678 9012"))
    }

    @Test
    fun detectsDiscover6011BeforeRupay60() {
        assertEquals("discover", detectCardNetwork("6011123456789012"))
        assertEquals("discover", detectCardNetwork("6440123456789012"))
        assertEquals("rupay", detectCardNetwork("6070123456789012"))
    }

    @Test
    fun detectsMajorNetworksAndUnknown() {
        assertEquals("visa", detectCardNetwork("4111111111111111"))
        assertEquals("mastercard", detectCardNetwork("5123456789012345"))
        assertEquals("mastercard", detectCardNetwork("2221000000000000"))
        assertEquals("amex", detectCardNetwork("378282246310005"))
        assertNull(detectCardNetwork("99990000"))
    }
}
