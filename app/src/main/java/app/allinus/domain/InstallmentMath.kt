package app.allinus.domain

object InstallmentMath {
    fun remainingPeriods(totalPeriods: Int, paidPeriods: Int): Int =
        (totalPeriods - paidPeriods).coerceAtLeast(0)

    fun remainingAmountCents(
        principalCents: Long,
        totalPeriods: Int,
        paidPeriods: Int,
        monthlyAmountCents: Long,
        lastAmountCents: Long,
    ): Long {
        val remaining = remainingPeriods(totalPeriods, paidPeriods)
        if (remaining == 0) return 0L
        val regularRemaining = (remaining - 1).coerceAtLeast(0)
        return regularRemaining * monthlyAmountCents + lastAmountCents
    }

    fun lastInstallmentCents(principalCents: Long, totalPeriods: Int, monthlyAmountCents: Long): Long {
        if (totalPeriods <= 1) return principalCents
        val prior = monthlyAmountCents * (totalPeriods - 1)
        return (principalCents - prior).coerceAtLeast(0)
    }
}
