package com.example.tiptracker.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class EloTest {

    private val elo = Elo()

    @Test
    fun `normal scores match a bell curve`() {
        assertEquals(0.0, normalScore(0.5), 1e-9)
        assertEquals(1.0, normalScore(0.8413447), 1e-6)
        assertEquals(-1.6448536, normalScore(0.05), 1e-6)
        assertEquals(2.3263479, normalScore(0.99), 1e-6)
    }

    @Test
    fun `percentiles count ties as half and never reach the ends`() {
        assertEquals(0.5, midPercentile(7.0, listOf(7.0)), 1e-9)
        assertEquals(0.95, midPercentile(9.0, listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 8.5, 9.0)), 1e-9)
        assertEquals(0.5, midPercentile(5.0, listOf(5.0, 5.0, 5.0, 5.0)), 1e-9)
        // Not in the list: counted as if it were
        assertEquals(0.75, midPercentile(9.0, listOf(1.0)), 1e-9)
    }

    @Test
    fun `seeds follow where a rating stands, not the number`() {
        val harsh = listOf(3.0, 4.0, 4.5, 5.0, 5.0, 5.5, 6.0, 6.0, 6.5, 7.0, 7.5, 8.0)
        val generous = harsh.map { it + 2 }
        // The same standing seeds the same, however generous the rater
        assertEquals(elo.seed(8.0, harsh), elo.seed(10.0, generous), 1e-9)
        assertTrue(elo.seed(8.0, harsh) > 1800)
        // A rater's middle rating seeds about average
        assertEquals(1500.0, elo.seed(5.5, harsh), 100.0)
    }

    @Test
    fun `seeds lean on a typical user's ratings until there are enough`() {
        // The first log has no history: a typical rater's 7 is average
        assertEquals(1500.0, elo.seed(7.0, listOf(7.0)), 1e-9)
        assertTrue(elo.seed(9.5, listOf(9.5)) > 1900)
        // Every log the same: all average
        assertEquals(1500.0, elo.seed(6.0, List(20) { 6.0 }), 1e-9)
    }

    @Test
    fun `seeds stay within bounds`() {
        val ratings = (0..100).map { it / 10.0 }
        val seeds = ratings.map { elo.seed(it, ratings) }
        assertTrue(seeds.all { it in 625.0..2375.0 })
    }

    @Test
    fun `an upset moves logs more than an expected result`() {
        val expected = elo.compare(1700.0, 10, 1300.0, 10, MatchupOutcome.A_WINS)
        val upset = elo.compare(1700.0, 10, 1300.0, 10, MatchupOutcome.B_WINS)
        assertTrue(expected.a > 0 && expected.a < 3)
        assertTrue(upset.b > 20)
    }

    @Test
    fun `with equal K, what one side gains the other loses`() {
        val change = elo.compare(1600.0, 10, 1450.0, 10, MatchupOutcome.B_WINS)
        assertEquals(0.0, change.a + change.b, 1e-9)
    }

    @Test
    fun `draws pull logs together and leave equal ones alone`() {
        val draw = elo.compare(1600.0, 10, 1400.0, 10, MatchupOutcome.DRAW)
        assertTrue(draw.a < 0 && draw.b > 0)
        val equal = elo.compare(1500.0, 10, 1500.0, 10, MatchupOutcome.DRAW)
        assertEquals(0.0, equal.a, 1e-9)
        assertEquals(0.0, equal.b, 1e-9)
    }

    @Test
    fun `new logs move more than settled ones`() {
        val change = elo.compare(1500.0, 0, 1500.0, 20, MatchupOutcome.A_WINS)
        assertEquals(24.0, change.a, 1e-9)
        assertEquals(-12.0, change.b, 1e-9)
    }

    @Test
    fun `opponents come from the closest candidates`() {
        val candidates = listOf(100.0, 900.0, 1480.0, 1490.0, 1510.0, 1520.0, 1530.0, 1550.0, 2400.0)
        repeat(50) { seed ->
            val picked = elo.pickOpponents(1500.0, candidates, { it }, count = 2, random = Random(seed))
            assertEquals(2, picked.size)
            assertEquals(2, picked.distinct().size)
            assertTrue(picked.all { it in 1480.0..1550.0 })
        }
        assertEquals(1, elo.pickOpponents(1500.0, listOf(2000.0), { it }, count = 3).size)
    }

    @Test
    fun `preferred opponents come first, but only among the closest`() {
        // Close ones; only 1510 is preferred. 3000 is preferred too, but far outside the pool
        val candidates = listOf(1490.0, 1500.0, 1505.0, 1510.0, 1520.0, 1530.0, 3000.0)
        repeat(10) { seed ->
            val picked = elo.pickOpponents(
                1500.0, candidates, { it }, count = 1, random = Random(seed),
                preferred = { it == 1510.0 || it == 3000.0 }
            )
            assertEquals(listOf(1510.0), picked)
        }
        // With none preferred close by, it falls back to the closest
        val fallback = elo.pickOpponents(1500.0, candidates, { it }, count = 1, preferred = { it == 3000.0 })
        assertTrue(fallback.single() in 1490.0..1530.0)
    }

    @Test
    fun `scores put an average log near 3,000 and the top tenth near 6,100`() {
        assertEquals(3000.0, elo.displayScore(1500.0).toDouble(), 5.0)
        // A log seeded at the 90th percentile of the user's ratings
        assertEquals(6100.0, elo.displayScore(1500 + 350 * normalScore(0.9)).toDouble(), 100.0)
    }

    @Test
    fun `only matchup wins reach a score of 9,000`() {
        // The highest possible seed stays below 9,000
        assertTrue(elo.displayScore(1500 + 350 * 2.5) < 9000)
        assertTrue(elo.displayScore(2600.0) > 9000)
    }

    @Test
    fun `scores rise with Elo and never reach the ceiling`() {
        val scores = (0..6000 step 100).map { elo.displayScore(it.toDouble()) }
        assertEquals(scores.sorted(), scores)
        assertTrue(scores.all { it in 0..9998 })
    }

    @Test
    fun `weekly credits scale with logs, within bounds`() {
        assertEquals(3, elo.weeklyCredits(0))
        assertEquals(3, elo.weeklyCredits(17))
        assertEquals(8, elo.weeklyCredits(40))
        assertEquals(20, elo.weeklyCredits(500))
    }
}
