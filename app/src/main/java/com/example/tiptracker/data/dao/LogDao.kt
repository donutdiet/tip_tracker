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
import com.example.tiptracker.data.model.RestaurantVisit
import com.example.tiptracker.data.model.LogLabel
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
    suspend fun deleteLogById(id: Int): Int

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

    // Elo seeding: a log's starting Elo comes from where its rating stands among all ratings
    @Query("SELECT rating FROM log WHERE id != :excludeId")
    suspend fun getRatingsExcept(excludeId: Int): List<Double>

    @Query("SELECT * FROM log WHERE id = :id")
    suspend fun findLog(id: Int): Log?

    @Query("SELECT * FROM log WHERE elo IS NULL")
    suspend fun getUnseededLogs(): List<Log>

    // Opponents for matchups
    @Query("SELECT * FROM log WHERE elo IS NOT NULL")
    suspend fun getSeededLogs(): List<Log>

    @Query("SELECT COUNT(*) FROM log")
    fun observeLogCount(): Flow<Int>

    // A log's place among all logs with an Elo, highest first (1 = top), and how many there are
    @Query("SELECT COUNT(*) + 1 FROM log WHERE elo > (SELECT elo FROM log WHERE id = :logId)")
    fun observeEloRank(logId: Int): Flow<Int>

    @Query("SELECT COUNT(*) FROM log WHERE elo IS NOT NULL")
    fun observeSeededCount(): Flow<Int>

    // The names and visit dates of the logs with these ids; ids with no log (deleted) are left out
    @Query("SELECT id, restaurant_name AS name, date FROM log WHERE id IN (:ids)")
    fun observeLabels(ids: List<Int>): Flow<List<LogLabel>>

    @Query("UPDATE log SET elo = :elo WHERE id = :id")
    suspend fun setElo(id: Int, elo: Double)

    @Query("SELECT EXISTS(SELECT 1 FROM matchup WHERE log_a_id = :logId OR log_b_id = :logId)")
    suspend fun hasMatchups(logId: Int): Boolean

    // Saves a new log, seeded and stamped with when it was saved, naming its place if it's linked to one
    @Transaction
    suspend fun insertSeededLog(log: Log, elo: Elo, now: Long = System.currentTimeMillis()): Long {
        val seeded = log.copy(
            elo = elo.seed(log.rating, getRatingsExcept(excludeId = -1) + log.rating),
            createdAt = now
        )
        return if (seeded.placeId != null) insertLogNamingPlace(seeded) else insertLog(seeded)
    }

    // Saves an edited log, keeping its Elo and when it was saved (forms don't carry them). A log that
    // hasn't been compared yet is re-seeded if its rating changed; after its first matchup the two
    // are independent.
    @Transaction
    suspend fun updateKeepingElo(log: Log, elo: Elo) {
        val stored = findLog(log.id)
        val kept = when {
            stored == null -> log
            stored.elo != null && (stored.rating == log.rating || hasMatchups(log.id)) ->
                log.copy(elo = stored.elo, createdAt = stored.createdAt)
            else -> log.copy(
                elo = elo.seed(log.rating, getRatingsExcept(log.id) + log.rating),
                createdAt = stored.createdAt
            )
        }
        if (kept.placeId != null) updateLogNamingPlace(kept) else updateLog(kept)
    }

    // Seeds every log without an Elo (all of them, the first time the app runs with Elo) from
    // all ratings at once, so logs with the same rating start tied. Returns how many it seeded.
    @Transaction
    suspend fun seedUnseededLogs(elo: Elo): Int {
        val unseeded = getUnseededLogs()
        if (unseeded.isEmpty()) return 0
        val ratings = getRatingsExcept(excludeId = -1)
        unseeded.forEach { setElo(it.id, elo.seed(it.rating, ratings)) }
        return unseeded.size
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
