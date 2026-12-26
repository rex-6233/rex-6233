package app.allinus.domain

import java.math.BigDecimal
import java.math.RoundingMode

object MpfCalculator {
    const val MONTHLY_MIN_CENTS = 710_000L
    const val MONTHLY_MAX_CENTS = 3_000_000L
    const val MONTHLY_CAP_CENTS = 150_000L

    fun employeeContributionCents(
        relevantIncomeCents: Long,
        monthlyPaid: Boolean,
        oneOffShortJob: Boolean,
    ): Long {
        if (oneOffShortJob || relevantIncomeCents <= 0L) return 0L
        if (!monthlyPaid) {
            // Non-monthly wage periods are edited manually in v1 after auto estimate.
            return percentOf(relevantIncomeCents)
        }
        return when {
            relevantIncomeCents < MONTHLY_MIN_CENTS -> 0L
            relevantIncomeCents > MONTHLY_MAX_CENTS -> MONTHLY_CAP_CENTS
            else -> percentOf(relevantIncomeCents)
        }
    }

    private fun percentOf(incomeCents: Long): Long {
        val income = BigDecimal(incomeCents).movePointLeft(2)
        val contribution = income.multiply(BigDecimal("0.05")).setScale(2, RoundingMode.HALF_UP)
        return contribution.movePointRight(2).longValueExact()
    }
}
