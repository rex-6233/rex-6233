package app.allinus.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationParserTest {
    @Test
    fun parsesPayMeSpend() {
        val parsed = NotificationParser.parse("PayMe", "你已付款 HK$48.50 給 7-Eleven")
        assertEquals(4_850L, parsed.amountCents)
        assertEquals(TxDirection.OUT, parsed.direction)
        assertTrue(parsed.confident)
    }

    @Test
    fun parsesCardLast4AndIncome() {
        val parsed = NotificationParser.parse("HSBC", "已收到 HKD 12,000.00 轉入 尾數 1234")
        assertEquals(1_200_000L, parsed.amountCents)
        assertEquals(TxDirection.IN, parsed.direction)
        assertEquals("1234", parsed.last4)
        assertTrue(parsed.looksLikeTransfer || parsed.direction == TxDirection.IN)
    }

    @Test
    fun unclearWhenAmountMissing() {
        val parsed = NotificationParser.parse("恒生", "你有一項信用卡交易")
        assertFalse(parsed.confident)
    }

    @Test
    fun parsesSmartOctopusAndIgnoresBalance() {
        val parsed = NotificationParser.parse("Smart Octopus", "HK$3.2 港鐵\n餘額 HK$59.4")
        assertEquals(320L, parsed.amountCents)
        assertEquals(TxDirection.OUT, parsed.direction)
        assertEquals("港鐵", parsed.merchant)
        assertTrue(parsed.confident)
    }

    @Test
    fun parsesSmartOctopusWhenPaymentIsInTitle() {
        val parsed = NotificationParser.parse("Smart Octopus HK$3.2 港鐵", "餘額 HK$59.4")
        assertEquals(320L, parsed.amountCents)
        assertEquals("港鐵", parsed.merchant)
        assertTrue(parsed.confident)
    }
}
