package app.allinus.domain

import java.math.BigDecimal
import java.math.RoundingMode

object WorkMath {
    fun spanHours(startHour: Int, endHour: Int): Int {
        require(startHour in 0..23 && endHour in 0..23)
        return if (endHour > startHour) endHour - startHour else endHour + 24 - startHour
    }

    fun paidHours(startHour: Int, endHour: Int, mealPaid: Boolean): Int {
        val span = spanHours(startHour, endHour)
        return if (!mealPaid && span > 1) span - 1 else span
    }

    fun shiftPayCents(paidHours: Int, hourlyRateCents: Long, allowanceCents: Long = 0): Long {
        val hourly = BigDecimal(hourlyRateCents).multiply(BigDecimal(paidHours))
        return hourly.setScale(0, RoundingMode.HALF_UP).longValueExact() + allowanceCents
    }
}
