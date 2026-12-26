package app.allinus.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class DomainMathTest {
    @Test
    fun paidHoursDeductMealWhenUnpaid() {
        assertEquals(9, WorkMath.spanHours(10, 19))
        assertEquals(9, WorkMath.paidHours(10, 19, mealPaid = true))
        assertEquals(8, WorkMath.paidHours(10, 19, mealPaid = false))
        assertEquals(1, WorkMath.paidHours(10, 11, mealPaid = false))
        assertEquals(7, WorkMath.paidHours(22, 6, mealPaid = false))
    }

    @Test
    fun shiftPayUsesHourlyRate() {
        assertEquals(80_000L, WorkMath.shiftPayCents(8, 10_000L))
        assertEquals(85_000L, WorkMath.shiftPayCents(8, 10_000L, 5_000L))
    }

    @Test
    fun mpfMonthlyRules() {
        assertEquals(0L, MpfCalculator.employeeContributionCents(709_999L, monthlyPaid = true, oneOffShortJob = false))
        assertEquals(35_500L, MpfCalculator.employeeContributionCents(710_000L, monthlyPaid = true, oneOffShortJob = false))
        assertEquals(50_000L, MpfCalculator.employeeContributionCents(1_000_000L, monthlyPaid = true, oneOffShortJob = false))
        assertEquals(150_000L, MpfCalculator.employeeContributionCents(3_000_100L, monthlyPaid = true, oneOffShortJob = false))
        assertEquals(0L, MpfCalculator.employeeContributionCents(1_000_000L, monthlyPaid = true, oneOffShortJob = true))
    }

    @Test
    fun installmentRemainingUsesLastPeriodRemainder() {
        val last = InstallmentMath.lastInstallmentCents(663_400L, 36, 18_427L)
        assertEquals(18_455L, last)
        val remaining = InstallmentMath.remainingAmountCents(
            principalCents = 663_400L,
            totalPeriods = 36,
            paidPeriods = 14,
            monthlyAmountCents = 18_427L,
            lastAmountCents = last,
        )
        assertEquals(21 * 18_427L + 18_455L, remaining)
    }

    @Test
    fun moneyFormatsWithoutHkdPrefix() {
        assertEquals("$277.20", Money.format(27_720L))
        assertEquals("USD $12.30", Money.format(1_230L, "USD"))
        assertEquals("-$3.20", Money.format(-320L))
        assertEquals(8_150L, Money.parseToCents("81.5"))
    }
}
