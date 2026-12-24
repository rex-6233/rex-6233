package app.allinus.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object Money {
    fun parseToCents(raw: String): Long? {
        val cleaned = raw.trim()
            .replace(",", "")
            .replace(" ", "")
            .removePrefix("HK$")
            .removePrefix("HKD")
            .removePrefix("$")
        if (cleaned.isEmpty()) return null
        return try {
            BigDecimal(cleaned)
                .movePointRight(2)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun centsToPlain(cents: Long): String {
        val df = DecimalFormat("0.00", DecimalFormatSymbols(Locale.US))
        return df.format(BigDecimal(cents).movePointLeft(2))
    }

    fun format(cents: Long, currency: String = "HKD"): String {
        val amount = centsToPlain(kotlin.math.abs(cents))
        val signed = if (cents < 0) "-$amount" else amount
        return if (currency.equals("HKD", ignoreCase = true)) signed else "$currency $signed"
    }

    fun roundHalfUpCents(value: BigDecimal): Long =
        value.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
}
