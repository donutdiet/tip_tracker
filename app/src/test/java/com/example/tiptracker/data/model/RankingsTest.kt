package com.example.tiptracker.data.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class RankingsTest {

    private val elo = Elo()
    private val now = TimeUnit.DAYS.toMillis(100)
    private val longAgo = now - TimeUnit.DAYS.toMillis(30)
    private val yesterday = now - TimeUnit.DAYS.toMillis(1)

    private fun log(id: Int, elo: Double, createdAt: Long = longAgo) = RankingLog(id, elo, createdAt)

    private fun matchup(a: Int, b: Int, at: Long, changeA: Double = 0.0, changeB: Double = 0.0) =
        RankingMatchup(a, b, MatchupOutcome.DRAW, changeA, changeB, at)

    // Each pair matched once, long ago, with no change: everyone has 3 matchups among 4 logs
    private fun roundRobin(vararg ids: Int, at: Long = longAgo) =
        ids.flatMapIndexed { i, a -> ids.drop(i + 1).map { b -> matchup(a, b, at) } }

    @Test
    fun `a log is ranked after 3 matchups, on either side`() {
        val logs = listOf(log(1, 1600.0), log(2, 1500.0), log(3, 1400.0), log(4, 1300.0), log(5, 1200.0))
        // 1 to 4 have played each other (3 matchups each); 5 only once
        val matchups = roundRobin(1, 2, 3, 4) + matchup(5, 1, longAgo)
        val rankings = rankLogs(logs, matchups, now, elo)

        assertEquals(listOf(1, 2, 3, 4), rankings.ranked.map { it.id })
        assertEquals(listOf(5), rankings.unrankedIds)
        assertEquals(2, rankings.matchupsNeeded(5))
        assertEquals(0, rankings.matchupsNeeded(1))
    }

    @Test
    fun `with 3 logs, a matchup with each other log is enough`() {
        val logs = listOf(log(1, 1600.0), log(2, 1500.0), log(3, 1400.0))
        val rankings = rankLogs(logs, roundRobin(1, 2, 3), now, elo)
        assertEquals(2, rankings.matchupsToRank)
        assertEquals(listOf(1, 2, 3), rankings.ranked.map { it.id })
    }

    @Test
    fun `ties share a rank`() {
        val logs = listOf(log(1, 1600.0), log(2, 1500.0), log(3, 1500.0), log(4, 1400.0))
        val rankings = rankLogs(logs, roundRobin(1, 2, 3, 4), now, elo)
        assertEquals(listOf(1, 2, 2, 4), rankings.ranked.map { it.rank })
    }

    @Test
    fun `the trend compares with the ranks a week ago, rebuilt from the changes since`() {
        // Now: 4 > 1 > 2 > 3. A week ago 4 was 160 lower, below the rest
        val logs = listOf(log(1, 1600.0), log(2, 1500.0), log(3, 1400.0), log(4, 1700.0))
        val matchups = roundRobin(1, 2, 3, 4) +
            matchup(4, 1, yesterday, changeA = 80.0, changeB = -80.0) +
            matchup(4, 2, yesterday, changeA = 80.0, changeB = -80.0)
        val trends = rankLogs(logs, matchups, now, elo).ranked.associate { it.id to it.trend }

        // A week ago: 1 (1680), 2 (1580), 4 (1540), 3 (1400); now 4, 1, 2, 3
        assertEquals(RankTrend.Moved(2), trends[4])
        assertEquals(RankTrend.Moved(-1), trends[1])
        assertEquals(RankTrend.Moved(-1), trends[2])
        assertEquals(RankTrend.Moved(0), trends[3])
    }

    @Test
    fun `an unchanged rank is no move, and a log ranked this week is new`() {
        val logs = listOf(log(1, 1600.0), log(2, 1500.0), log(3, 1400.0), log(4, 1300.0), log(5, 1350.0, yesterday))
        // 1 to 4 ranked long ago; 5 saved yesterday and ranked since
        val matchups = roundRobin(1, 2, 3, 4) +
            listOf(matchup(5, 1, yesterday), matchup(5, 2, yesterday), matchup(5, 3, yesterday))
        val trends = rankLogs(logs, matchups, now, elo).ranked.associate { it.id to it.trend }

        assertEquals(RankTrend.New, trends[5])
        assertEquals(RankTrend.Moved(0), trends[1])
        // 5 (1350) came in above 4
        assertEquals(RankTrend.Moved(-1), trends[4])
    }

    @Test
    fun `a log that was ranked a week ago keeps its trend after a log is deleted`() {
        // 3 was deleted: its matchups remain, but it's in neither list
        val logs = listOf(log(1, 1600.0), log(2, 1500.0), log(4, 1300.0), log(5, 1200.0))
        val matchups = roundRobin(1, 2, 3, 4) + roundRobin(1, 2, 5) + matchup(5, 4, longAgo)
        val rankings = rankLogs(logs, matchups, now, elo)
        assertEquals(listOf(1, 2, 4, 5), rankings.ranked.map { it.id })
        assertEquals(RankTrend.Moved(0), rankings.ranked.first { it.id == 4 }.trend)
    }

    @Test
    fun `peak Elo counts only scores reached once ranked, and keeps a record after a fall`() {
        // Log 1 leapt to 1700 on its first matchup, then settled; log 2 climbed to 1650 once
        // ranked and has since dropped to 1550
        val logs = listOf(log(1, 1560.0), log(2, 1550.0), log(3, 1500.0), log(4, 1400.0))
        val day = TimeUnit.DAYS.toMillis(1)
        val matchups = listOf(
            matchup(1, 3, longAgo, changeA = 200.0),
            matchup(1, 4, longAgo + day, changeA = -100.0),
            matchup(2, 3, longAgo + 2 * day, changeA = 50.0),
            matchup(2, 4, longAgo + 3 * day, changeA = 50.0),
            matchup(2, 1, longAgo + 4 * day, changeA = 50.0, changeB = -40.0),
            matchup(2, 3, longAgo + 5 * day, changeA = -100.0)
        )
        // Log 2 started at 1500: 1550, 1600, 1650 (its 3rd, so ranked), then 1550
        val peak = peakElo(logs, matchups, matchupsToRank = 3)

        assertEquals(2, peak?.logId)
        assertEquals(1650.0, checkNotNull(peak).elo, 1e-9)
    }

    @Test
    fun `no peak Elo until a log is ranked`() {
        val logs = listOf(log(1, 1600.0), log(2, 1400.0))
        assertEquals(null, peakElo(logs, listOf(matchup(1, 2, longAgo, 100.0, -100.0)), matchupsToRank = 3))
    }
}
