package com.example.tiptracker.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RematchTest {

    private fun matchup(a: Int, b: Int, at: Long) =
        RankingMatchup(a, b, MatchupOutcome.A_WINS, changeA = 1.0, changeB = -1.0, createdAt = at)

    private val logs = setOf(1, 2, 3, 4)

    @Test
    fun `picks the pair compared longest ago, by its latest matchup either way round`() {
        val matchups = listOf(matchup(1, 2, at = 10), matchup(3, 4, at = 20), matchup(2, 1, at = 30))
        assertEquals(Rematch(3, 4, 20), oldestRematch(matchups, logs, before = 100))
    }

    @Test
    fun `leaves out pairs compared too recently, and deleted logs`() {
        val matchups = listOf(matchup(1, 9, at = 5), matchup(1, 2, at = 50), matchup(3, 4, at = 51))
        assertEquals(Rematch(1, 2, 50), oldestRematch(matchups, logs, before = 50))
        assertNull(oldestRematch(matchups, logs, before = 49))
    }

    @Test
    fun `logs already in the session come back only when no other pair is left`() {
        val matchups = listOf(matchup(1, 2, at = 10), matchup(3, 4, at = 20))
        assertEquals(Rematch(3, 4, 20), oldestRematch(matchups, logs, before = 100, exclude = setOf(1)))
        assertEquals(Rematch(1, 2, 10), oldestRematch(matchups, logs, before = 100, exclude = setOf(1, 3)))
    }
}
