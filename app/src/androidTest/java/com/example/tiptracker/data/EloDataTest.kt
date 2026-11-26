package com.example.tiptracker.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.tiptracker.data.dao.ComparisonDao
import com.example.tiptracker.data.dao.LogDao
import com.example.tiptracker.data.entity.ComparisonSource
import com.example.tiptracker.data.entity.Log
import com.example.tiptracker.data.model.ComparisonOutcome
import com.example.tiptracker.data.model.Elo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Elo storage against a real (in-memory) database: seeding on save and on first launch, keeping
 * Elo through edits, and recording comparisons.
 * Instrumented: needs a device or emulator.
 */
@RunWith(AndroidJUnit4::class)
class EloDataTest {

    private lateinit var database: TipTrackerDatabase
    private lateinit var logDao: LogDao
    private lateinit var comparisonDao: ComparisonDao
    private val elo = Elo()

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            TipTrackerDatabase::class.java
        ).build()
        logDao = database.logDao()
        comparisonDao = database.comparisonDao()
    }

    @After
    fun tearDown() = database.close()

    private fun log(name: String, rating: Double, placeId: String? = null) = Log(
        bill = 50.0, tipPercent = 20.0, total = 60.0, partySize = 2,
        restaurantName = name, review = "", rating = rating, date = "2026-11-01", placeId = placeId
    )

    private suspend fun stored(id: Long): Log = checkNotNull(logDao.findLog(id.toInt()))

    @Test
    fun savingSeedsFromWhereTheRatingStands() = runBlocking {
        val first = logDao.insertSeededLog(log("A", 7.0), elo)
        assertEquals(elo.seed(7.0, listOf(7.0)), stored(first).elo!!, 1e-9)

        val second = logDao.insertSeededLog(log("B", 9.0), elo)
        assertEquals(elo.seed(9.0, listOf(7.0, 9.0)), stored(second).elo!!, 1e-9)
    }

    @Test
    fun savingALinkedLogSeedsAndNamesThePlace() = runBlocking {
        logDao.insertSeededLog(log("Pearl", 6.0, placeId = "p"), elo)
        val id = logDao.insertSeededLog(log("The Pearl", 8.0, placeId = "p"), elo)
        assertNotNull(stored(id).elo)
        assertEquals(listOf("The Pearl"), logDao.observeNamesAtPlace("p", excludeId = id.toInt()).first())
    }

    @Test
    fun editsKeepEloEvenThoughFormsDontCarryIt() = runBlocking {
        val a = logDao.insertSeededLog(log("A", 7.0), elo)
        val b = logDao.insertSeededLog(log("B", 7.0), elo)
        comparisonDao.recordComparison(a.toInt(), b.toInt(), ComparisonOutcome.A_WINS, ComparisonSource.CALIBRATION, elo, now = 1L)
        val compared = stored(a)

        // As the edit form saves: a fresh Log with no Elo, and a new rating
        logDao.updateKeepingElo(log("A edited", 3.0).copy(id = a.toInt()), elo)

        assertEquals(compared.elo!!, stored(a).elo!!, 1e-9)
        assertEquals("A edited", stored(a).restaurantName)
    }

    @Test
    fun editingTheRatingReseedsOnlyUncomparedLogs() = runBlocking {
        val low = logDao.insertSeededLog(log("Low", 5.0), elo)
        val id = logDao.insertSeededLog(log("A", 6.0), elo)
        val before = stored(id).elo!!

        logDao.updateKeepingElo(log("A", 9.5).copy(id = id.toInt()), elo)
        assertEquals(elo.seed(9.5, listOf(5.0, 9.5)), stored(id).elo!!, 1e-9)
        assertTrue(stored(id).elo!! > before)

        // The same rating keeps the Elo
        val reseeded = stored(id).elo!!
        logDao.updateKeepingElo(log("A renamed", 9.5).copy(id = id.toInt()), elo)
        assertEquals(reseeded, stored(id).elo!!, 1e-9)
        assertNotNull(stored(low).elo)
    }

    @Test
    fun aComparisonMovesBothLogsAndIsRecorded() = runBlocking {
        val a = logDao.insertSeededLog(log("A", 7.0), elo).toInt()
        val b = logDao.insertSeededLog(log("B", 7.0), elo).toInt()
        val eloA = stored(a.toLong()).elo!!
        val eloB = stored(b.toLong()).elo!!

        val comparison = comparisonDao.recordComparison(a, b, ComparisonOutcome.B_WINS, ComparisonSource.AUTO, elo, now = 42L)

        val expected = elo.compare(eloA, 0, eloB, 0, ComparisonOutcome.B_WINS)
        assertEquals(eloA + expected.a, stored(a.toLong()).elo!!, 1e-9)
        assertEquals(eloB + expected.b, stored(b.toLong()).elo!!, 1e-9)
        assertEquals(1, comparisonDao.countFor(a))
        assertEquals(1, comparisonDao.countFor(b))
        assertEquals(listOf(comparison), comparisonDao.observeForLog(a).first())
        assertEquals(listOf(comparison), comparisonDao.observeForLog(b).first())
        assertEquals(listOf(b), comparisonDao.opponentsSince(a, since = 42L))
        assertEquals(emptyList<Int>(), comparisonDao.opponentsSince(a, since = 43L))
    }

    @Test
    fun deletingALogKeepsItsComparisonsAndTheOtherLogsElo() = runBlocking {
        val a = logDao.insertSeededLog(log("A", 7.0), elo).toInt()
        val b = logDao.insertSeededLog(log("B", 7.0), elo).toInt()
        val comparison = comparisonDao.recordComparison(a, b, ComparisonOutcome.A_WINS, ComparisonSource.MANUAL, elo, now = 1L)
        val earned = stored(a.toLong()).elo!!

        logDao.deleteLogById(b)

        // History still explains A's Elo; the opponent shows as deleted
        assertEquals(listOf(comparison), comparisonDao.observeForLog(a).first())
        assertNull(logDao.findLog(b))
        assertEquals(1, comparisonDao.countFor(a))
        assertEquals(earned, stored(a.toLong()).elo!!, 1e-9)
        // A new log never takes the deleted log's id
        val next = logDao.insertSeededLog(log("C", 7.0), elo).toInt()
        assertTrue(next != b)
    }

    @Test
    fun firstLaunchSeedsExistingLogsTogether() = runBlocking {
        // Logs from before Elo: no Elo yet
        val ids = listOf(6.0, 8.0, 8.0, 4.0).map { logDao.insertLog(log("L", it)) }
        assertNull(stored(ids[0]).elo)

        assertEquals(4, logDao.seedUnseededLogs(elo))

        val ratings = listOf(6.0, 8.0, 8.0, 4.0)
        ids.zip(ratings).forEach { (id, rating) ->
            assertEquals(elo.seed(rating, ratings), stored(id).elo!!, 1e-9)
        }
        // Same rating, same start
        assertEquals(stored(ids[1]).elo!!, stored(ids[2]).elo!!, 1e-9)
        // Nothing left to do afterwards
        assertEquals(0, logDao.seedUnseededLogs(elo))
    }
}
