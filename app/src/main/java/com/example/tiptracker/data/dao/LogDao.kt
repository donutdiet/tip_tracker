package com.example.tiptracker.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.tiptracker.data.entity.Log
import com.example.tiptracker.data.model.Elo
import com.example.tiptracker.data.model.LogStats
import com.example.tiptracker.data.model.PlacedVisit
import com.example.tiptracker.data.model.RatingCount
import com.example.tiptracker.data.model.ReplayMatchup
import com.example.tiptracker.data.model.RestaurantVisit
import com.example.tiptracker.data.model.LogLabel
import com.example.tiptracker.data.model.LogRating
import com.example.tiptracker.data.model.replay
import kotlinx.coroutines.flow.Flow

@Dao
interface LogDao {
    @Query("SELECT * FROM log ORDER BY date DESC")
    fun getAllLogs(): Flow<List<Log>>

    @Query("SELECT * FROM log WHERE id = :id")
    fun getLogById(id: Int): Flow<Log?>

    @Insert
    suspend fun insertLog(log: Log): Long

    @Update
    suspend fun updateLog(log: Log)

    @Query("DELETE FROM log WHERE id = :id")
    suspend fun deleteLogRow(id: Int): Int

    // A removed rating shifts where every other rating stands (see settle)
    @Transaction
    suspend fun deleteLogById(id: Int, elo: Elo): Int {
        val deleted = deleteLogRow(id)
        if (deleted > 0) settle(elo, logCount = getLogCount())
        return deleted
    }

    // History suggestions; matching ignores punctuation in repository code.
    @Query("SELECT id, restaurant_name AS name, place_id AS placeId, date FROM log")
    fun getRestaurantVisits(): Flow<List<RestaurantVisit>>

    // One name per linked place: the names on a place's logs, leaving out the log being
    // edited (excludeId), and renaming them all
    @Query("SELECT restaurant_name FROM log WHERE place_id = :placeId AND id != :excludeId")
    fun observeNamesAtPlace(placeId: String, excludeId: Int): Flow<List<String>>

    @Query("UPDATE log SET restaurant_name = :name WHERE place_id = :placeId")
    suspend fun renamePlace(placeId: String, name: String): Int

    // Map: every log linked to a place, grouped into places in repository (groupMapPlaces)
    @Query("""
        SELECT id, place_id AS placeId, restaurant_name AS name, date, rating, tip_percent AS tipPercent,
            total, party_size AS partySize, bill_type AS billType, latitude, longitude,
            coordinates_fetched_at AS coordinatesFetchedAt
        FROM log WHERE place_id IS NOT NULL
    """)
    fun observePlacedVisits(): Flow<List<PlacedVisit>>

    @Query("SELECT * FROM log WHERE place_id = :placeId ORDER BY date DESC, id DESC")
    fun observeLogsAtPlace(placeId: String): Flow<List<Log>>

    // Visits with no Google Maps place, so not on the map
    @Query("SELECT * FROM log WHERE place_id IS NULL ORDER BY date DESC, id DESC")
    fun observeUnlinkedLogs(): Flow<List<Log>>

    // Gives every log at a place the coordinates, unless it already has newer ones (an edited
    // log's older lookup never replaces a fresh one)
    @Query("""
        UPDATE log SET latitude = :latitude, longitude = :longitude, coordinates_fetched_at = :fetchedAt
        WHERE place_id = :placeId AND (coordinates_fetched_at IS NULL OR coordinates_fetched_at < :fetchedAt)
    """)
    suspend fun setPlaceCoordinates(placeId: String, latitude: Double, longitude: Double, fetchedAt: Long)

    // Google's terms: coordinates may be kept 30 days. Also clears any without a fetch time.
    @Query("""
        UPDATE log SET latitude = NULL, longitude = NULL, coordinates_fetched_at = NULL
        WHERE coordinates_fetched_at < :cutoff OR (coordinates_fetched_at IS NULL AND latitude IS NOT NULL)
    """)
    suspend fun clearCoordinatesFetchedBefore(cutoff: Long)

    // Saves a log and gives every log at its place the log's name, all or nothing
    @Transaction
    suspend fun insertLogNamingPlace(log: Log): Long {
        val id = insertLog(log)
        renamePlace(checkNotNull(log.placeId), log.restaurantName)
        shareCoordinates(log)
        return id
    }

    @Transaction
    suspend fun updateLogNamingPlace(log: Log) {
        updateLog(log)
        renamePlace(checkNotNull(log.placeId), log.restaurantName)
        shareCoordinates(log)
    }

    // Elo replay: every log's rating, and every matchup oldest first
    @Query("SELECT id, rating, elo FROM log")
    suspend fun getRatings(): List<LogRating>

    // Logs that haven't been in a matchup, whose Elo is still only their seed
    @Query("""
        SELECT id, rating, elo FROM log
        WHERE id NOT IN (SELECT log_a_id FROM matchup UNION SELECT log_b_id FROM matchup)
    """)
    suspend fun getUnmatchedRatings(): List<LogRating>

    @Query("SELECT COUNT(*) FROM log")
    suspend fun getLogCount(): Int

    @Query("SELECT COUNT(*) FROM log WHERE place_id IS NOT NULL")
    suspend fun countLinkedLogs(): Int

    @Query("""
        SELECT id, log_a_id AS logAId, log_b_id AS logBId, outcome, elo_a_before AS eloABefore,
            elo_b_before AS eloBBefore, change_a AS changeA, change_b AS changeB
        FROM matchup ORDER BY created_at, id
    """)
    suspend fun getMatchupsInOrder(): List<ReplayMatchup>

    @Query("""
        UPDATE matchup SET elo_a_before = :eloABefore, elo_b_before = :eloBBefore,
            change_a = :changeA, change_b = :changeB
        WHERE id = :id
    """)
    suspend fun setMatchupElo(id: Int, eloABefore: Double, eloBBefore: Double, changeA: Double, changeB: Double)

    @Query("SELECT * FROM log WHERE id = :id")
    suspend fun findLog(id: Int): Log?

    @Query("SELECT * FROM log WHERE elo IS NULL")
    suspend fun getUnseededLogs(): List<Log>

    // Opponents for matchups
    @Query("SELECT * FROM log WHERE elo IS NOT NULL")
    suspend fun getSeededLogs(): List<Log>

    // The rankings: every log with an Elo
    @Query("SELECT * FROM log WHERE elo IS NOT NULL")
    fun observeSeededLogs(): Flow<List<Log>>

    @Query("SELECT COUNT(*) FROM log")
    fun observeLogCount(): Flow<Int>

    // The names and visit dates of the logs with these ids; ids with no log (deleted) are left out
    @Query("SELECT id, restaurant_name AS name, date FROM log WHERE id IN (:ids)")
    fun observeLabels(ids: List<Int>): Flow<List<LogLabel>>

    @Query("UPDATE log SET elo = :elo WHERE id = :id")
    suspend fun setElo(id: Int, elo: Double)

    /**
     * Rebuilds every log's Elo from all ratings now and every matchup in order (see [replay]),
     * rewriting each matchup's Elo going in and changes so history adds up to the result. Writes
     * only what changed.
     */
    @Transaction
    suspend fun replayAll(elo: Elo) {
        val logs = getRatings()
        val stored = getMatchupsInOrder()
        val replay = elo.replay(logs.associate { it.id to it.rating }, stored)
        logs.forEach { log ->
            val replayed = checkNotNull(replay.elos[log.id])
            if (log.elo != replayed) setElo(log.id, replayed)
        }
        stored.zip(replay.matchups).forEach { (before, after) ->
            if (after != before) {
                setMatchupElo(after.id, after.eloABefore, after.eloBBefore, after.changeA, after.changeB)
            }
        }
    }

    /**
     * Seeds again every log that hasn't been in a matchup, from all ratings now. Logs that have
     * keep their Elo: it moves only through their own matchups.
     */
    @Transaction
    suspend fun reseedUnmatched(elo: Elo) {
        val all = getRatings().map { it.rating }
        getUnmatchedRatings().forEach { log ->
            val seed = elo.seed(log.rating, all)
            if (log.elo != seed) setElo(log.id, seed)
        }
    }

    /**
     * Brings Elo in line after a rating is added, changed or removed. Seeds are relative to all
     * ratings, so one rating shifts the others. While the user is settling in (fewer than
     * [com.example.tiptracker.data.model.EloConfig.settlingLogs] logs, counting [logCount]) every
     * log is replayed, so early logs aren't stuck with seeds from a handful of ratings. After that,
     * only logs not yet compared are seeded again, and compared logs never move without a matchup.
     */
    private suspend fun settle(elo: Elo, logCount: Int) {
        if (logCount < elo.config.settlingLogs) replayAll(elo) else reseedUnmatched(elo)
    }

    // Saves a new log stamped with when it was saved, naming its place if it's linked to one, and
    // seeds it (see settle). Saving the last log of the settling period replays once more.
    @Transaction
    suspend fun insertSeededLog(log: Log, elo: Elo, now: Long = System.currentTimeMillis()): Long {
        val countBefore = getLogCount()
        val stamped = log.copy(elo = null, createdAt = now)
        val id = if (stamped.placeId != null) insertLogNamingPlace(stamped) else insertLog(stamped)
        settle(elo, logCount = countBefore)
        return id
    }

    // Saves an edited log, keeping its Elo and when it was saved (forms don't carry them). A changed
    // rating brings Elo in line (see settle); a compared log keeps its Elo once settled.
    @Transaction
    suspend fun updateKeepingElo(log: Log, elo: Elo) {
        val stored = findLog(log.id)
        val kept = if (stored == null) log else log.copy(elo = stored.elo, createdAt = stored.createdAt)
        if (kept.placeId != null) updateLogNamingPlace(kept) else updateLog(kept)
        if (stored != null && (stored.rating != log.rating || stored.elo == null)) {
            settle(elo, logCount = getLogCount())
        }
    }

    // Seeds logs without an Elo (all of them, the first time the app runs with Elo) from all
    // ratings at once, so logs with the same rating start tied. Returns how many were unseeded.
    @Transaction
    suspend fun seedUnseededLogs(elo: Elo): Int {
        val unseeded = getUnseededLogs().size
        if (unseeded > 0) settle(elo, logCount = getLogCount())
        return unseeded
    }

    // A log saved with a fresh lookup of its place's coordinates gives them to the place's logs
    private suspend fun shareCoordinates(log: Log) {
        val placeId = log.placeId ?: return
        val latitude = log.latitude ?: return
        val longitude = log.longitude ?: return
        val fetchedAt = log.coordinatesFetchedAt ?: return
        setPlaceCoordinates(placeId, latitude, longitude, fetchedAt)
    }

    // Stats profile section. Bill, total and tip are whole-party amounts, so a separate check
    // (the user's own check only) is extrapolated to the party by assuming everyone spent the
    // same, the same assumption a split bill makes in reverse. Per person uses the
    // Log.totalPerPerson rule.
    @Query("""
        SELECT
            COUNT(*) as totalLogs,
            ROUND(AVG(CASE WHEN bill_type = 'SEPARATE' THEN bill * party_size ELSE bill END), 2) as avgBill,
            ROUND(AVG(tip_percent), 2) as avgTipPercent,
            ROUND(AVG(CASE WHEN bill_type = 'SEPARATE' THEN total * party_size ELSE total END), 2) as avgTotal,
            ROUND(AVG(party_size), 2) as avgPartySize,
            ROUND(AVG(rating), 2) as avgRating,
            ROUND(AVG(CASE WHEN bill_type = 'SEPARATE' THEN (total - bill) * party_size ELSE total - bill END), 2) as avgTipAmount,
            ROUND(AVG(CASE WHEN bill_type = 'SEPARATE' THEN total ELSE total / party_size END), 2) as avgTotalPerPerson
        FROM log
    """)
    fun getLogStats(): Flow<LogStats>

    // Rating distribution graph
    @Query("SELECT rating, COUNT(*) as count from log GROUP BY rating ORDER BY rating")
    fun getRatingDistribution(): Flow<List<RatingCount>>

    // Awards. Ranks by the same per-person total the award displays (Log.totalPerPerson).
    @Query("""
        SELECT * FROM log
        ORDER BY CASE WHEN bill_type = 'SEPARATE' THEN total ELSE total / party_size END DESC
        LIMIT 1
    """)
    fun getHighestSpendPerPersonLog(): Flow<Log?>

    @Query("SELECT * FROM log ORDER BY tip_percent DESC LIMIT 1")
    fun getMostGenerousTipLog(): Flow<Log?>

    @Query("SELECT * FROM log ORDER BY party_size DESC LIMIT 1")
    fun getLargestPartySizeLog(): Flow<Log?>

    @Query("SELECT * FROM log ORDER BY rating DESC LIMIT 1")
    fun getTopRatedLog(): Flow<Log?>

    @Query("SELECT * FROM log ORDER BY LENGTH(review) DESC LIMIT 1")
    fun getLongestReview(): Flow<Log?>
}
