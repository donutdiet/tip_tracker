package com.example.tiptracker.data.model

/** Two logs to compare again, and when they last were (epoch millis). */
data class Rematch(val logAId: Int, val logBId: Int, val lastMatchedAt: Long)

/**
 * The pair compared longest ago, for when every pair is on cooldown: the longer it's been, the
 * likelier the answer has changed, while repeating a recent one only widens the gap between two
 * scores. Leaves out pairs compared after [before], and those with a log not in [logIds]
 * (deleted). Logs in [exclude] (already in this session) are left out while any other pair is
 * possible. Null when there's none.
 */
fun oldestRematch(
    matchups: List<RankingMatchup>,
    logIds: Set<Int>,
    before: Long,
    exclude: Set<Int> = emptySet()
): Rematch? {
    val lastMatched = mutableMapOf<Pair<Int, Int>, Long>()
    matchups.forEach { m ->
        // Either log can be the matchup's A
        val pair = minOf(m.logAId, m.logBId) to maxOf(m.logAId, m.logBId)
        lastMatched.merge(pair, m.createdAt, ::maxOf)
    }
    val oldestFirst = lastMatched
        .filter { (pair, at) -> at <= before && pair.first in logIds && pair.second in logIds }
        .map { (pair, at) -> Rematch(pair.first, pair.second, at) }
        .sortedBy { it.lastMatchedAt }
    return oldestFirst.firstOrNull { it.logAId !in exclude && it.logBId !in exclude }
        ?: oldestFirst.firstOrNull()
}
