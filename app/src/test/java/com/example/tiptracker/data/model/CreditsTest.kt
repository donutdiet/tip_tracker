package com.example.tiptracker.data.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CreditsTest {

    // A Friday
    private val friday = LocalDate.of(2026, 12, 18)
    private val thursday = friday.minusDays(1)

    @Test
    fun `more logs earn more credits a week`() {
        val expected = mapOf(0 to 1, 9 to 1, 10 to 2, 19 to 2, 20 to 3, 500 to 3)
        assertEquals(expected, expected.mapValues { weeklyCredits(it.key) })
    }

    @Test
    fun `a new balance is one week's credits, refilled the coming Friday`() {
        val onThursday = CreditBalance.starting(thursday, logCount = 10)
        assertEquals(2, onThursday.credits)
        assertEquals(friday, onThursday.nextRefill)
        // Starting on a Friday, that day's refill is the starting balance itself
        assertEquals(friday.plusWeeks(1), CreditBalance.starting(friday, logCount = 10).nextRefill)
    }

    @Test
    fun `a refill comes on Friday, once`() {
        val balance = CreditBalance(credits = 0, refilledOn = friday.minusWeeks(1))
        assertEquals(balance, balance.refilled(thursday, logCount = 20))

        val refilled = balance.refilled(friday, logCount = 20)
        assertEquals(CreditBalance(credits = 3, refilledOn = friday), refilled)
        assertEquals(refilled, refilled.refilled(friday, logCount = 20))
        assertEquals(refilled, refilled.refilled(friday.plusDays(6), logCount = 20))
    }

    @Test
    fun `missed weeks add up, to the cap`() {
        val balance = CreditBalance(credits = 0, refilledOn = friday)
        assertEquals(2, balance.refilled(friday.plusWeeks(2), logCount = 0).credits)
        // Opened midweek, the next refill is still a Friday
        assertEquals(
            CreditBalance(credits = 6, refilledOn = friday.plusWeeks(9)),
            balance.refilled(friday.plusWeeks(9).plusDays(3), logCount = 20)
        )
    }

    @Test
    fun `credits over the cap after deleting logs are kept, without adding more`() {
        val balance = CreditBalance(credits = 6, refilledOn = friday)
        assertEquals(6, balance.refilled(friday.plusWeeks(1), logCount = 3).credits)
    }

    @Test
    fun `going back over midnight on a Friday doesn't refill twice`() {
        val balance = CreditBalance(credits = 1, refilledOn = friday)
        assertEquals(balance, balance.refilled(thursday, logCount = 0))
        assertEquals(balance, balance.refilled(friday, logCount = 0))
    }

    @Test
    fun `after a clock set far ahead is corrected, refills carry on`() {
        val corrected = CreditBalance(credits = 1, refilledOn = friday.plusYears(4)).refilled(thursday, logCount = 0)
        assertEquals(CreditBalance(credits = 1, refilledOn = friday.minusWeeks(1)), corrected)
        assertEquals(2, corrected.refilled(friday, logCount = 0).credits)
    }
}
