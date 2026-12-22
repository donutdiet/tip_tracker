package com.example.tiptracker.data.repository

import com.example.tiptracker.data.dao.LogDao
import com.example.tiptracker.data.helper.ImageStorageHelper
import com.example.tiptracker.data.entity.Log
import com.example.tiptracker.data.helper.Coordinates
import com.example.tiptracker.data.model.COORDINATES_MAX_AGE_MS
import com.example.tiptracker.data.model.Elo
import com.example.tiptracker.data.model.LogStats
import com.example.tiptracker.data.model.MapPlace
import com.example.tiptracker.data.model.groupMapPlaces
import com.example.tiptracker.data.model.RatingCount
import com.example.tiptracker.data.model.RestaurantHistory
import com.example.tiptracker.data.model.groupRestaurantHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class LogRepository(
    private val logDao: LogDao,
    private val imageStorageHelper: ImageStorageHelper,
    private val elo: Elo
) {
    fun getAllLogs(): Flow<List<Log>> = logDao.getAllLogs()

    fun getLogById(id: Int): Flow<Log?> = logDao.getLogById(id)

    /** Logs linked to a place, from Google search or from history. */
    suspend fun countLinkedLogs(): Int = logDao.countLinkedLogs()

    /**
     * Saves [log], with a starting Elo from its rating. A linked place has one name across all
     * its logs, so a log linked to a place renames the place's other logs too. The forms require
     * a name on linked logs.
     */
    suspend fun insertLog(log: Log): Int = logDao.insertSeededLog(log, elo).toInt()

    /** Saves an edited [log], keeping its Elo (see [LogDao.updateKeepingElo]) and naming its place. */
    suspend fun updateLog(log: Log) = logDao.updateKeepingElo(log, elo)

    suspend fun getLogCount(): Int = logDao.getLogCount()

    fun observeLogCount(): Flow<Int> = logDao.observeLogCount()

    /**
     * The names on the user's logs at [placeId], except [editingLogId] (the log being edited),
     * so a form can say which of them saving will rename.
     */
    fun observeNamesAtPlace(placeId: String, editingLogId: Int? = null): Flow<List<String>> =
        logDao.observeNamesAtPlace(placeId, excludeId = editingLogId ?: -1)

    suspend fun deleteLogById(id: Int): Int {
        val deletedCount = logDao.deleteLogById(id, elo)
        if (deletedCount > 0) {
            check(imageStorageHelper.deleteImagesForLog(id)) {
                "Couldn't delete stored images for log $id."
            }
        }
        return deletedCount
    }

    /**
     * One row per restaurant the user has logged, for history suggestions. Leaves out
     * [editingLogId] (the log being edited), so its own old name isn't suggested back.
     */
    fun getRestaurantHistory(editingLogId: Int? = null): Flow<List<RestaurantHistory>> =
        logDao.getRestaurantVisits()
            .map { visits -> groupRestaurantHistory(visits.filter { it.id != editingLogId }) }
            .flowOn(Dispatchers.Default)

    /** The user's places with their visits, for the map (see groupMapPlaces). */
    fun observeMapPlaces(now: () -> Long = System::currentTimeMillis): Flow<List<MapPlace>> =
        logDao.observePlacedVisits()
            .map { groupMapPlaces(it, now()) }
            .flowOn(Dispatchers.Default)

    fun observeLogsAtPlace(placeId: String): Flow<List<Log>> = logDao.observeLogsAtPlace(placeId)

    /** Visits with no Google Maps place, newest first: the ones the map can't show. */
    fun observeUnlinkedLogs(): Flow<List<Log>> = logDao.observeUnlinkedLogs()

    /** Stores coordinates just looked up for [placeId] on all its logs. */
    suspend fun setPlaceCoordinates(placeId: String, coordinates: Coordinates, fetchedAt: Long) {
        logDao.setPlaceCoordinates(placeId, coordinates.latitude, coordinates.longitude, fetchedAt)
    }

    /** Clears coordinates older than Google's terms allow keeping them. */
    suspend fun clearExpiredCoordinates(now: Long = System.currentTimeMillis()) {
        logDao.clearCoordinatesFetchedBefore(now - COORDINATES_MAX_AGE_MS)
    }

    fun getLogStats(): Flow<LogStats> = logDao.getLogStats()

    fun getRatingDistribution(): Flow<List<RatingCount>> = logDao.getRatingDistribution()

    fun getHighestSpendPerPersonLog(): Flow<Log?> = logDao.getHighestSpendPerPersonLog()

    fun getMostGenerousTipLog(): Flow<Log?> = logDao.getMostGenerousTipLog()

    fun getLargestPartySizeLog(): Flow<Log?> = logDao.getLargestPartySizeLog()

    fun getTopRatedLog(): Flow<Log?> = logDao.getTopRatedLog()

    fun getLongestReviewLog(): Flow<Log?> = logDao.getLongestReview()
}