package com.example.tiptracker.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.example.tiptracker.data.entity.Comparison
import com.example.tiptracker.data.entity.ComparisonSource
import com.example.tiptracker.data.entity.Log
import com.example.tiptracker.data.model.ComparisonOutcome
import com.example.tiptracker.data.model.Elo
import kotlinx.coroutines.flow.Flow

@Dao
interface ComparisonDao {
    @Insert
    suspend fun insert(comparison: Comparison): Long

    @Query("SELECT * FROM log WHERE id = :id")
    suspend fun findLog(id: Int): Log?

    @Query("UPDATE log SET elo = elo + :change WHERE id = :id")
    suspend fun applyChange(id: Int, change: Double)

    /** How many comparisons [logId] has been in, including against logs since deleted. */
    @Query("SELECT COUNT(*) FROM comparison WHERE log_a_id = :logId OR log_b_id = :logId")
    suspend fun countFor(logId: Int): Int

    /** A log's comparisons, newest first. */
    @Query("SELECT * FROM comparison WHERE log_a_id = :logId OR log_b_id = :logId ORDER BY created_at DESC, id DESC")
    fun observeForLog(logId: Int): Flow<List<Comparison>>

    /** The logs [logId] has been compared with since [since] (epoch millis), for the pair cooldown. */
    @Query("""
        SELECT CASE WHEN log_a_id = :logId THEN log_b_id ELSE log_a_id END FROM comparison
        WHERE (log_a_id = :logId OR log_b_id = :logId) AND created_at >= :since
    """)
    suspend fun opponentsSince(logId: Int, since: Long): List<Int>

    /**
     * Compares two seeded logs: both logs' Elo changes and the comparison is recorded, all or
     * nothing. Returns the recorded comparison.
     */
    @Transaction
    suspend fun recordComparison(
        logAId: Int,
        logBId: Int,
        outcome: ComparisonOutcome,
        source: ComparisonSource,
        elo: Elo,
        now: Long
    ): Comparison {
        require(logAId != logBId) { "A log can't be compared with itself" }
        val a = checkNotNull(findLog(logAId)) { "No log $logAId" }
        val b = checkNotNull(findLog(logBId)) { "No log $logBId" }
        val eloA = checkNotNull(a.elo) { "Log $logAId isn't seeded" }
        val eloB = checkNotNull(b.elo) { "Log $logBId isn't seeded" }

        val change = elo.compare(eloA, countFor(logAId), eloB, countFor(logBId), outcome)
        applyChange(logAId, change.a)
        applyChange(logBId, change.b)
        val comparison = Comparison(
            logAId = logAId,
            logBId = logBId,
            outcome = outcome,
            eloABefore = eloA,
            eloBBefore = eloB,
            changeA = change.a,
            changeB = change.b,
            source = source,
            createdAt = now
        )
        return comparison.copy(id = insert(comparison).toInt())
    }
}
