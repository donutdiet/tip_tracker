package com.example.tiptracker.data.repository

import com.example.tiptracker.data.dao.ComparisonDao
import com.example.tiptracker.data.dao.LogDao
import com.example.tiptracker.data.entity.Comparison
import com.example.tiptracker.data.entity.ComparisonSource
import com.example.tiptracker.data.model.ComparisonOutcome
import com.example.tiptracker.data.model.Elo
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.TimeUnit

/** Comparisons between logs and the Elo they move. Seeding on save is in [LogRepository]. */
class EloRepository(
    private val logDao: LogDao,
    private val comparisonDao: ComparisonDao,
    private val elo: Elo,
    private val now: () -> Long = System::currentTimeMillis
) {
    /** Seeds logs that don't have an Elo yet; returns how many. */
    suspend fun seedUnseededLogs(): Int = logDao.seedUnseededLogs(elo)

    /** Records a comparison between two logs and moves their Elo, all or nothing. */
    suspend fun recordComparison(
        logAId: Int,
        logBId: Int,
        outcome: ComparisonOutcome,
        source: ComparisonSource
    ): Comparison = comparisonDao.recordComparison(logAId, logBId, outcome, source, elo, now())

    /** How many comparisons [logId] has been in. */
    suspend fun comparisonCount(logId: Int): Int = comparisonDao.countFor(logId)

    /** [logId]'s comparisons, newest first; an opponent id with no log is a deleted log. */
    fun observeComparisons(logId: Int): Flow<List<Comparison>> = comparisonDao.observeForLog(logId)

    /** Logs [logId] was compared with too recently to be paired with again. */
    suspend fun opponentsOnCooldown(logId: Int): Set<Int> =
        comparisonDao.opponentsSince(
            logId,
            since = now() - TimeUnit.DAYS.toMillis(elo.config.pairCooldownDays.toLong())
        ).toSet()
}
