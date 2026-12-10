package com.example.tiptracker.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class EloReplayTest {

    private val elo = Elo()

    private fun matchup(id: Int, a: Int, b: Int, outcome: MatchupOutcome) =
        ReplayMatchup(id, a, b, outcome, eloABefore = 0.0, eloBBefore = 0.0, changeA = 0.0, changeB = 0.0)

    @Test
    fun `logs with equal ratings start equal whatever order they were saved in`() {
        val ratings = mapOf(1 to 8.5, 2 to 9.0, 3 to 8.5, 4 to 8.0, 5 to 8.5)
        val elos = elo.replay(ratings, emptyList()).elos
        assertEquals(elos.getValue(1), elos.getValue(3), 1e-9)
        assertEquals(elos.getValue(1), elos.getValue(5), 1e-9)
        assertEquals(elo.seed(8.5, ratings.values.toList()), elos.getValue(1), 1e-9)
    }

    @Test
    fun `a draw between equal ratings moves neither`() {
        val ratings = mapOf(1 to 8.0, 2 to 8.0, 3 to 9.0)
        val replay = elo.replay(ratings, listOf(matchup(1, 1, 2, MatchupOutcome.DRAW)))
        val seed = elo.seed(8.0, ratings.values.toList())
        assertEquals(seed, replay.elos.getValue(1), 1e-9)
        assertEquals(seed, replay.elos.getValue(2), 1e-9)
        assertEquals(0.0, replay.matchups.single().changeA, 1e-9)
    }

    @Test
    fun `matchups are scored in order and history adds up to each log's Elo`() {
        val ratings = mapOf(1 to 7.0, 2 to 8.0, 3 to 6.0)
        val replay = elo.replay(
            ratings,
            listOf(
                matchup(1, 1, 2, MatchupOutcome.A_WINS),
                matchup(2, 3, 1, MatchupOutcome.B_WINS),
                matchup(3, 2, 3, MatchupOutcome.DRAW)
            )
        )
        val all = ratings.values.toList()
        val first = replay.matchups[0]
        assertEquals(elo.seed(7.0, all), first.eloABefore, 1e-9)
        assertEquals(elo.seed(8.0, all), first.eloBBefore, 1e-9)
        // Log 1's second matchup starts where its first left off, and K counts both
        val second = replay.matchups[1]
        assertEquals(first.eloABefore + first.changeA, second.eloBBefore, 1e-9)
        val expected = elo.compare(second.eloABefore, 0, second.eloBBefore, 1, MatchupOutcome.B_WINS)
        assertEquals(expected.b, second.changeB, 1e-9)
        assertEquals(second.eloBBefore + second.changeB, replay.elos.getValue(1), 1e-9)
    }

    @Test
    fun `replaying again with no rating change changes nothing`() {
        val ratings = mapOf(1 to 7.0, 2 to 8.0, 3 to 6.0, 4 to 9.5)
        val once = elo.replay(
            ratings,
            listOf(
                matchup(1, 1, 2, MatchupOutcome.B_WINS),
                matchup(2, 3, 4, MatchupOutcome.A_WINS),
                matchup(3, 1, 4, MatchupOutcome.DRAW)
            )
        )
        val twice = elo.replay(ratings, once.matchups)
        assertEquals(once, twice)
    }

    @Test
    fun `a deleted opponent keeps its stored values and the other side is scored against them`() {
        val stored = ReplayMatchup(1, 1, 99, MatchupOutcome.A_WINS, 1400.0, 1700.0, 30.0, -30.0)
        val replay = elo.replay(mapOf(1 to 7.0, 2 to 8.0), listOf(stored))
        val m = replay.matchups.single()
        assertEquals(1700.0, m.eloBBefore, 1e-9)
        assertEquals(-30.0, m.changeB, 1e-9)
        val seed = elo.seed(7.0, listOf(7.0, 8.0))
        val expected = elo.compare(seed, 0, 1700.0, 0, MatchupOutcome.A_WINS)
        assertEquals(seed + expected.a, replay.elos.getValue(1), 1e-9)
        assertEquals(setOf(1, 2), replay.elos.keys)
    }
}
