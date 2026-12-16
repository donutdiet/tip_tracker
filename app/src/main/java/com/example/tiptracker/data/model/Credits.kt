package com.example.tiptracker.data.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** From [minLogs] logs on, a free user gets [weekly] credits a week. */
data class CreditTier(val minLogs: Int, val weekly: Int)

/** Lowest first. The more logs, the more matchups it takes to keep them all ranked. */
val CREDIT_TIERS = listOf(
    CreditTier(minLogs = 0, weekly = 1),
    CreditTier(minLogs = 10, weekly = 2),
    CreditTier(minLogs = 20, weekly = 3)
)

fun weeklyCredits(logCount: Int): Int = CREDIT_TIERS.last { logCount >= it.minLogs }.weekly

/** The most credits that can be held: two weeks' worth. */
fun creditCap(logCount: Int): Int = 2 * weeklyCredits(logCount)

/**
 * A free user's credits. [refilledOn] is the last Friday whose refill is included. It's a
 * calendar date rather than a time, so a refill always comes at local midnight.
 */
data class CreditBalance(val credits: Int, val refilledOn: LocalDate) {

    val nextRefill: LocalDate get() = refilledOn.plusWeeks(1)

    /**
     * This balance with every Friday refill due by [today] added, up to the cap. Credits already
     * over the cap (the user deleted logs since) are kept.
     */
    fun refilled(today: LocalDate, logCount: Int): CreditBalance {
        val friday = latestRefillDay(today)
        val weeks = ChronoUnit.WEEKS.between(refilledOn, friday)
        return when {
            weeks > 0 -> CreditBalance(
                credits = (credits + weeks * weeklyCredits(logCount))
                    .coerceAtMost(creditCap(logCount).toLong())
                    .toInt()
                    .coerceAtLeast(credits),
                refilledOn = friday
            )
            // The clock was far ahead at the last refill and has been corrected. Without this,
            // there'd be no refills until that date came round.
            weeks < -1 -> copy(refilledOn = friday)
            // Up to date. One week ahead is normal after flying west on a Friday; that refill
            // isn't given twice.
            else -> this
        }
    }

    companion object {
        /** A new balance: one week's credits, with the next refill on the coming Friday. */
        fun starting(today: LocalDate, logCount: Int) =
            CreditBalance(credits = weeklyCredits(logCount), refilledOn = latestRefillDay(today))
    }
}

private fun latestRefillDay(today: LocalDate): LocalDate =
    today.with(TemporalAdjusters.previousOrSame(DayOfWeek.FRIDAY))
