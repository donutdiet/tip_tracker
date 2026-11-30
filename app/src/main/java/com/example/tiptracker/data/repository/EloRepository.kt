package com.example.tiptracker.data.repository

import com.example.tiptracker.data.dao.MatchupDao
import com.example.tiptracker.data.dao.LogDao
import com.example.tiptracker.data.entity.Matchup
import com.example.tiptracker.data.entity.MatchupSource
import com.example.tiptracker.data.model.MatchupOutcome
import com.example.tiptracker.data.model.Elo
import com.example.tiptracker.data.model.EloRecord
import com.example.tiptracker.data.model.EloTrend
import com.example.tiptracker.data.entity.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** Matchups between logs and the Elo they move. Seeding on save is in [LogRepository]. */
class EloRepository(
    private val logDao: LogDao,
    private val matchupDao: MatchupDao,
    private val elo: Elo,
    private val now: () -> Long = System::currentTimeMillis
) {
    /** The Elo score shown for a log at [elo]: 0–9,999, never reaching the top. */
    fun displayScore(elo: Double): Int = this.elo.displayScore(elo)

    /** Seeds logs that don't have an Elo yet; returns how many. */
    suspend fun seedUnseededLogs(): Int = logDao.seedUnseededLogs(elo)

    /** Records a matchup between two logs and moves their Elo, all or nothing. */
    suspend fun recordMatchup(
        logAId: Int,
        logBId: Int,
        outcome: MatchupOutcome,
        source: MatchupSource
    ): Matchup = matchupDao.recordMatchup(logAId, logBId, outcome, source, elo, now())

    /** [logId]'s place among the user's logs by Elo (1 = highest), and how many logs there are. */
    fun observeRank(logId: Int): Flow<Pair<Int, Int>> =
        combine(logDao.observeEloRank(logId), logDao.observeSeededCount(), ::Pair)

    /**
     * How [logId]'s Elo score moved over its last few matchups: its score now minus its score
     * before the earliest of them (a log's Elo only moves when it's compared), and when that was.
     * Null before its first matchup.
     */
    fun observeTrend(logId: Int): Flow<EloTrend?> =
        combine(logDao.getLogById(logId), matchupDao.observeForLog(logId)) { log, matchups ->
            val now = log?.elo ?: return@combine null
            val recent = matchups.take(TREND_MATCHUPS)
            val earliest = recent.lastOrNull() ?: return@combine null
            val before = if (earliest.logAId == logId) earliest.eloABefore else earliest.eloBBefore
            EloTrend(
                change = elo.displayScore(now) - elo.displayScore(before),
                since = earliest.createdAt
            )
        }

    /** [logId]'s wins, losses and draws. */
    fun observeRecord(logId: Int): Flow<EloRecord> = matchupDao.observeRecord(logId)

    /** How many logs comparing needs: a log and enough others to pick opponents from. */
    val minLogsToCompare: Int get() = elo.config.minOtherLogsToCompare + 1

    /** Days before the same two logs can be compared again. */
    val pairCooldownDays: Int get() = elo.config.pairCooldownDays

    /** How many more logs the user needs before logs can be compared; 0 once they can. */
    fun observeLogsNeededToCompare(): Flow<Int> = logDao.observeLogCount().map { count ->
        (minLogsToCompare - count).coerceAtLeast(0)
    }

    /**
     * An opponent for [logId]: a log close to it in Elo, chosen at random among the closest, not
     * on cooldown with it and not in [exclude] (e.g. those already faced in this session). Null
     * when there's none.
     */
    suspend fun pickOpponent(logId: Int, exclude: Set<Int> = emptySet(), random: Random = Random): Log? {
        val subjectElo = logDao.findLog(logId)?.elo ?: return null
        val onCooldown = opponentsOnCooldown(logId)
        val candidates = logDao.getSeededLogs().filter {
            it.id != logId && it.id !in onCooldown && it.id !in exclude
        }
        return elo.pickOpponents(subjectElo, candidates, { checkNotNull(it.elo) }, count = 1, random).firstOrNull()
    }

    /** [logId]'s matchups, newest first; an opponent id with no log is a deleted log. */
    fun observeMatchups(logId: Int): Flow<List<Matchup>> = matchupDao.observeForLog(logId)

    /** Logs [logId] was compared with too recently to be paired with again. */
    suspend fun opponentsOnCooldown(logId: Int): Set<Int> =
        matchupDao.opponentsSince(
            logId,
            since = now() - TimeUnit.DAYS.toMillis(elo.config.pairCooldownDays.toLong())
        ).toSet()

    private companion object {
        const val TREND_MATCHUPS = 3
    }
}
