package com.example.tiptracker.data.model

import java.util.concurrent.TimeUnit

/** A log as the rankings see it: its Elo now, and when it was saved. */
data class RankingLog(val id: Int, val elo: Double, val createdAt: Long)

/** What a matchup did: the two logs, who won, how far each moved, and when. */
data class RankingMatchup(
    val logAId: Int,
    val logBId: Int,
    val outcome: MatchupOutcome,
    val changeA: Double,
    val changeB: Double,
    val createdAt: Long
)

/** How a ranked log's place has moved over the trend window. */
sealed interface RankTrend {
    /** Ranked within the window, so there's nothing to compare with. */
    data object New : RankTrend

    /** Up this many places (down if negative); 0 when unchanged. */
    data class Moved(val places: Int) : RankTrend
}

data class RankedLog(val id: Int, val elo: Double, val rank: Int, val trend: RankTrend)

/**
 * Logs split into ranked (highest Elo first, ties sharing a rank) and not yet ranked, with each
 * log's record (counting matchups against logs since deleted) and how many matchups make a log
 * ranked.
 */
data class Rankings(
    val ranked: List<RankedLog>,
    val unrankedIds: List<Int>,
    val records: Map<Int, EloRecord>,
    val matchupsToRank: Int
) {
    /** How many more matchups [logId] needs to be ranked; 0 once it is. */
    fun matchupsNeeded(logId: Int): Int =
        (matchupsToRank - (records[logId]?.matchups ?: 0)).coerceAtLeast(0)
}

/**
 * Ranks [logs] by Elo and works out each ranked log's trend: its rank now against its rank
 * [EloConfig.trendDays] ago, rebuilt from [matchups]. Back then, a log was ranked if it had
 * enough matchups before the cutoff, and its Elo was its Elo now less its changes since. Only
 * matchups move a log's Elo after it's seeded, so that's exact (logs since deleted are left out
 * of both lists).
 */
fun rankLogs(logs: List<RankingLog>, matchups: List<RankingMatchup>, now: Long, elo: Elo): Rankings {
    val cutoff = now - TimeUnit.DAYS.toMillis(elo.config.trendDays.toLong())
    val records = mutableMapOf<Int, EloRecord>()
    val countsThen = mutableMapOf<Int, Int>()
    val changesSince = mutableMapOf<Int, Double>()
    for (m in matchups) {
        records.addResult(m.logAId, wonBy = m.outcome == MatchupOutcome.A_WINS, lostBy = m.outcome == MatchupOutcome.B_WINS)
        records.addResult(m.logBId, wonBy = m.outcome == MatchupOutcome.B_WINS, lostBy = m.outcome == MatchupOutcome.A_WINS)
        if (m.createdAt < cutoff) {
            countsThen.merge(m.logAId, 1, Int::plus)
            countsThen.merge(m.logBId, 1, Int::plus)
        } else {
            changesSince.merge(m.logAId, m.changeA, Double::plus)
            changesSince.merge(m.logBId, m.changeB, Double::plus)
        }
    }

    val toRank = elo.matchupsToRank(logs.size)
    val (ranked, unranked) = logs.partition { (records[it.id]?.matchups ?: 0) >= toRank }

    val logsThen = logs.filter { it.createdAt < cutoff }
    val toRankThen = elo.matchupsToRank(logsThen.size)
    val eloThen = logsThen
        .filter { (countsThen[it.id] ?: 0) >= toRankThen }
        .associate { it.id to it.elo - (changesSince[it.id] ?: 0.0) }

    val ranks = competitionRanks(ranked.associate { it.id to it.elo })
    val ranksThen = competitionRanks(eloThen)
    return Rankings(
        ranked = ranked
            .sortedWith(compareByDescending<RankingLog> { it.elo }.thenBy { it.id })
            .map { log ->
                val rank = checkNotNull(ranks[log.id])
                val rankThen = ranksThen[log.id]
                RankedLog(
                    id = log.id,
                    elo = log.elo,
                    rank = rank,
                    trend = if (rankThen == null) RankTrend.New else RankTrend.Moved(rankThen - rank)
                )
            },
        unrankedIds = unranked.map { it.id },
        records = records,
        matchupsToRank = toRank
    )
}

/** The highest Elo a log has reached, and which log. */
data class PeakElo(val logId: Int, val elo: Double)

/**
 * The highest Elo any of [logs] has reached while ranked (from its [matchupsToRank]th matchup
 * on), rebuilt from [matchups]: each log started at its Elo now less all its changes, and each
 * matchup, in order, added its change. Early swings while a log settles don't count. Logs since
 * deleted are left out; a tie goes to whichever got there first. Null until a log is ranked.
 */
fun peakElo(logs: List<RankingLog>, matchups: List<RankingMatchup>, matchupsToRank: Int): PeakElo? {
    val totalChanges = mutableMapOf<Int, Double>()
    for (m in matchups) {
        totalChanges.merge(m.logAId, m.changeA, Double::plus)
        totalChanges.merge(m.logBId, m.changeB, Double::plus)
    }
    val elos = logs.associate { it.id to it.elo - (totalChanges[it.id] ?: 0.0) }.toMutableMap()
    val counts = mutableMapOf<Int, Int>()
    var peak: PeakElo? = null
    fun apply(logId: Int, change: Double) {
        val before = elos[logId] ?: return
        val after = before + change
        elos[logId] = after
        val count = counts.merge(logId, 1, Int::plus) ?: 0
        if (count >= matchupsToRank && (peak == null || after > checkNotNull(peak).elo + ELO_TOLERANCE)) {
            peak = PeakElo(logId, after)
        }
    }
    for (m in matchups.sortedBy { it.createdAt }) {
        apply(m.logAId, m.changeA)
        apply(m.logBId, m.changeB)
    }
    return peak
}

private fun MutableMap<Int, EloRecord>.addResult(logId: Int, wonBy: Boolean, lostBy: Boolean) {
    val record = this[logId] ?: EloRecord()
    this[logId] = when {
        wonBy -> record.copy(wins = record.wins + 1)
        lostBy -> record.copy(losses = record.losses + 1)
        else -> record.copy(draws = record.draws + 1)
    }
}

// 1 + how many are higher, so ties share a rank (1, 2, 2, 4). Elo rebuilt by subtracting
// changes can differ from the original in the last few bits, hence the tolerance.
private fun competitionRanks(elos: Map<Int, Double>): Map<Int, Int> {
    val sorted = elos.values.sortedDescending()
    return elos.mapValues { (_, value) -> 1 + sorted.count { it > value + ELO_TOLERANCE } }
}

private const val ELO_TOLERANCE = 1e-6
