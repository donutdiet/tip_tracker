package com.example.tiptracker.data.model

/**
 * A recorded matchup as the replay reads it. The stored Elo going in stands in for a side whose
 * log was deleted: with its rating gone it can't be seeded again.
 */
data class ReplayMatchup(
    val id: Int,
    val logAId: Int,
    val logBId: Int,
    val outcome: MatchupOutcome,
    val eloABefore: Double,
    val eloBBefore: Double,
    val changeA: Double,
    val changeB: Double
)

/** What a replay gives: each log's Elo, and each matchup's Elo going in and changes. */
data class EloReplay(val elos: Map<Int, Double>, val matchups: List<ReplayMatchup>)

/**
 * Every log's Elo rebuilt from scratch: seeded from where its rating stands among all of
 * [ratings] (log id to rating) now, then moved by each of [matchups] in the order given (oldest
 * first), each scored against the Elo the replay has reached. So a log's Elo never depends on
 * when it was saved, and stored history always adds up to it.
 *
 * A side whose log is gone keeps its stored values and isn't moved; the other side is scored
 * against that stored Elo. K counts every matchup a log has been in, deleted opponents included,
 * as recording a matchup does.
 */
fun Elo.replay(ratings: Map<Int, Double>, matchups: List<ReplayMatchup>): EloReplay {
    val all = ratings.values.toList()
    val elos = ratings.mapValuesTo(HashMap()) { (_, rating) -> seed(rating, all) }
    val counts = HashMap<Int, Int>()
    val replayed = matchups.map { m ->
        val eloA = elos[m.logAId] ?: m.eloABefore
        val eloB = elos[m.logBId] ?: m.eloBBefore
        val change = compare(eloA, counts[m.logAId] ?: 0, eloB, counts[m.logBId] ?: 0, m.outcome)
        counts.merge(m.logAId, 1, Int::plus)
        counts.merge(m.logBId, 1, Int::plus)
        val aLive = m.logAId in elos
        val bLive = m.logBId in elos
        if (aLive) elos[m.logAId] = eloA + change.a
        if (bLive) elos[m.logBId] = eloB + change.b
        m.copy(
            eloABefore = eloA,
            eloBBefore = eloB,
            changeA = if (aLive) change.a else m.changeA,
            changeB = if (bLive) change.b else m.changeB
        )
    }
    return EloReplay(elos, replayed)
}
