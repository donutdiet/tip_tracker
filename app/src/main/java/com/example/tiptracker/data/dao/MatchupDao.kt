package com.example.tiptracker.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.example.tiptracker.data.entity.Matchup
import com.example.tiptracker.data.entity.MatchupSource
import com.example.tiptracker.data.entity.Log
import com.example.tiptracker.data.model.MatchupOutcome
import com.example.tiptracker.data.model.Elo
import com.example.tiptracker.data.model.EloRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface MatchupDao {
    @Insert
    suspend fun insert(matchup: Matchup): Long

    @Query("SELECT * FROM log WHERE id = :id")
    suspend fun findLog(id: Int): Log?

    @Query("UPDATE log SET elo = elo + :change WHERE id = :id")
    suspend fun applyChange(id: Int, change: Double)

    /** How many matchups [logId] has been in, including against logs since deleted. */
    @Query("SELECT COUNT(*) FROM matchup WHERE log_a_id = :logId OR log_b_id = :logId")
    suspend fun countFor(logId: Int): Int

    /** [logId]'s wins, losses and draws; the matchup stores which side won. */
    @Query("""
        SELECT
            TOTAL((log_a_id = :logId AND outcome = 'A_WINS') OR (log_b_id = :logId AND outcome = 'B_WINS')) AS wins,
            TOTAL((log_a_id = :logId AND outcome = 'B_WINS') OR (log_b_id = :logId AND outcome = 'A_WINS')) AS losses,
            TOTAL(outcome = 'DRAW') AS draws
        FROM matchup WHERE log_a_id = :logId OR log_b_id = :logId
    """)
    fun observeRecord(logId: Int): Flow<EloRecord>

    /** Every matchup, for the rankings. */
    @Query("SELECT * FROM matchup")
    fun observeAll(): Flow<List<Matchup>>

    /** A log's matchups, newest first. */
    @Query("SELECT * FROM matchup WHERE log_a_id = :logId OR log_b_id = :logId ORDER BY created_at DESC, id DESC")
    fun observeForLog(logId: Int): Flow<List<Matchup>>

    /** The logs [logId] has been compared with since [since] (epoch millis), for the pair cooldown. */
    @Query("""
        SELECT CASE WHEN log_a_id = :logId THEN log_b_id ELSE log_a_id END FROM matchup
        WHERE (log_a_id = :logId OR log_b_id = :logId) AND created_at >= :since
    """)
    suspend fun opponentsSince(logId: Int, since: Long): List<Int>

    /** Whether logs [a] and [b] have been compared with each other since [since] (epoch millis). */
    @Query("""
        SELECT EXISTS(
            SELECT 1 FROM matchup
            WHERE ((log_a_id = :a AND log_b_id = :b) OR (log_a_id = :b AND log_b_id = :a)) AND created_at >= :since
        )
    """)
    fun observeComparedSince(a: Int, b: Int, since: Long): Flow<Boolean>

    /**
     * Compares two seeded logs: both logs' Elo changes and the matchup is recorded, all or
     * nothing. Returns the recorded matchup.
     */
    @Transaction
    suspend fun recordMatchup(
        logAId: Int,
        logBId: Int,
        outcome: MatchupOutcome,
        source: MatchupSource,
        elo: Elo,
        now: Long
    ): Matchup {
        require(logAId != logBId) { "A log can't be compared with itself" }
        val a = checkNotNull(findLog(logAId)) { "No log $logAId" }
        val b = checkNotNull(findLog(logBId)) { "No log $logBId" }
        val eloA = checkNotNull(a.elo) { "Log $logAId isn't seeded" }
        val eloB = checkNotNull(b.elo) { "Log $logBId isn't seeded" }

        val change = elo.compare(eloA, countFor(logAId), eloB, countFor(logBId), outcome)
        applyChange(logAId, change.a)
        applyChange(logBId, change.b)
        val matchup = Matchup(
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
        return matchup.copy(id = insert(matchup).toInt())
    }
}
