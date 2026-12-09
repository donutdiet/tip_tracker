package com.example.tiptracker.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.tiptracker.data.dao.MatchupDao
import com.example.tiptracker.data.dao.LogDao
import com.example.tiptracker.data.entity.MatchupSource
import com.example.tiptracker.data.entity.Log
import com.example.tiptracker.data.model.MatchupOutcome
import com.example.tiptracker.data.model.Elo
import com.example.tiptracker.data.model.EloRecord
import com.example.tiptracker.data.model.MatchupHistoryEntry
import com.example.tiptracker.data.repository.EloRepository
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
 * Elo storage against a real (in-memory) database: replaying every log's Elo on save, edit,
 * delete and first launch, and recording matchups.
 * Instrumented: needs a device or emulator.
 */
@RunWith(AndroidJUnit4::class)
class EloDataTest {

    private lateinit var database: TipTrackerDatabase
    private lateinit var logDao: LogDao
    private lateinit var matchupDao: MatchupDao
    private val elo = Elo()

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            TipTrackerDatabase::class.java
        ).build()
        logDao = database.logDao()
        matchupDao = database.matchupDao()
    }

    @After
    fun tearDown() = database.close()

    private fun log(name: String, rating: Double, placeId: String? = null) = Log(
        bill = 50.0, tipPercent = 20.0, total = 60.0, partySize = 2,
        restaurantName = name, review = "", rating = rating, date = "2026-11-01", placeId = placeId
    )

    private suspend fun stored(id: Long): Log = checkNotNull(logDao.findLog(id.toInt()))

    @Test
    fun savingSeedsEveryLogFromWhereItsRatingStandsNow() = runBlocking {
        val first = logDao.insertSeededLog(log("A", 7.0), elo)
        assertEquals(elo.seed(7.0, listOf(7.0)), stored(first).elo!!, 1e-9)

        val second = logDao.insertSeededLog(log("B", 9.0), elo)
        assertEquals(elo.seed(9.0, listOf(7.0, 9.0)), stored(second).elo!!, 1e-9)
        // The first log is seeded again against both ratings
        assertEquals(elo.seed(7.0, listOf(7.0, 9.0)), stored(first).elo!!, 1e-9)
    }

    @Test
    fun savingEditingAndDeletingReplayTheOtherLogs() = runBlocking {
        val a = logDao.insertSeededLog(log("A", 8.0), elo).toInt()
        val b = logDao.insertSeededLog(log("B", 6.0), elo).toInt()
        val c = logDao.insertSeededLog(log("C", 8.0), elo).toInt()
        // Same rating, same Elo, whatever the save order
        assertEquals(stored(a.toLong()).elo!!, stored(c.toLong()).elo!!, 1e-9)

        matchupDao.recordMatchup(a, b, MatchupOutcome.DRAW, MatchupSource.CALIBRATION, elo, now = 1L)
        val afterDraw = stored(a.toLong()).elo!!

        // B's new rating moves A through the replayed matchup, and the history follows
        logDao.updateKeepingElo(log("B", 9.5).copy(id = b), elo)
        val edited = stored(a.toLong()).elo!!
        assertTrue(edited != afterDraw)
        val matchup = matchupDao.observeForLog(a).first().single()
        assertEquals(stored(b.toLong()).elo!!, matchup.eloBBefore + matchup.changeB, 1e-9)
        assertEquals(edited, matchup.eloABefore + matchup.changeA, 1e-9)

        // Removing C's rating shifts where A's stands
        logDao.deleteLogById(c, elo)
        assertTrue(stored(a.toLong()).elo!! != edited)
        val replayed = matchupDao.observeForLog(a).first().single()
        assertEquals(stored(a.toLong()).elo!!, replayed.eloABefore + replayed.changeA, 1e-9)
    }

    @Test
    fun savingALinkedLogSeedsAndNamesThePlace() = runBlocking {
        logDao.insertSeededLog(log("Pearl", 6.0, placeId = "p"), elo)
        val id = logDao.insertSeededLog(log("The Pearl", 8.0, placeId = "p"), elo)
        assertNotNull(stored(id).elo)
        assertEquals(listOf("The Pearl"), logDao.observeNamesAtPlace("p", excludeId = id.toInt()).first())
    }

    @Test
    fun onceSettledComparedLogsMoveOnlyThroughMatchups() = runBlocking {
        val ids = (1..elo.config.settlingLogs).map { logDao.insertSeededLog(log("L$it", 5.0 + it * 0.5), elo).toInt() }
        matchupDao.recordMatchup(ids[0], ids[1], MatchupOutcome.A_WINS, MatchupSource.CALIBRATION, elo, now = 1L)
        val compared = stored(ids[0].toLong()).elo!!
        val uncompared = stored(ids[5].toLong()).elo!!

        // A new rating: the compared log keeps its Elo, the uncompared one is seeded again
        val extra = logDao.insertSeededLog(log("New", 9.9), elo).toInt()
        assertEquals(compared, stored(ids[0].toLong()).elo!!, 1e-9)
        // Ratings 5.5 to 10.0 in halves, then 9.9; the sixth log is rated 8.0
        val ratings = (1..elo.config.settlingLogs).map { 5.0 + it * 0.5 } + 9.9
        assertEquals(elo.seed(8.0, ratings), stored(ids[5].toLong()).elo!!, 1e-9)
        assertTrue(stored(ids[5].toLong()).elo!! != uncompared)

        // Editing a compared log's rating keeps its Elo too
        logDao.updateKeepingElo(log("L1", 9.0).copy(id = ids[0]), elo)
        assertEquals(compared, stored(ids[0].toLong()).elo!!, 1e-9)

        // Dropping back under the settling count replays every log again
        logDao.deleteLogById(extra, elo)
        logDao.deleteLogById(ids[9], elo)
        assertTrue(stored(ids[0].toLong()).elo!! != compared)
    }

    @Test
    fun editsKeepEloAndCreationTimeEvenThoughFormsDontCarryThem() = runBlocking {
        val a = logDao.insertSeededLog(log("A", 7.0), elo, now = 1_000L)
        val b = logDao.insertSeededLog(log("B", 7.0), elo)
        matchupDao.recordMatchup(a.toInt(), b.toInt(), MatchupOutcome.A_WINS, MatchupSource.CALIBRATION, elo, now = 1L)
        val compared = stored(a)

        // As the edit form saves: a fresh Log with no Elo, and the same rating
        logDao.updateKeepingElo(log("A edited", 7.0).copy(id = a.toInt()), elo)

        assertEquals(compared.elo!!, stored(a).elo!!, 1e-9)
        assertEquals(1_000L, stored(a).createdAt)
        assertEquals("A edited", stored(a).restaurantName)
    }

    @Test
    fun editingTheRatingReseedsEvenAfterMatchups() = runBlocking {
        val low = logDao.insertSeededLog(log("Low", 5.0), elo).toInt()
        val id = logDao.insertSeededLog(log("A", 6.0), elo, now = 2_000L).toInt()
        matchupDao.recordMatchup(id, low, MatchupOutcome.A_WINS, MatchupSource.CALIBRATION, elo, now = 1L)
        val before = stored(id.toLong()).elo!!

        logDao.updateKeepingElo(log("A", 9.5).copy(id = id), elo)
        val seed = elo.seed(9.5, listOf(5.0, 9.5))
        val change = matchupDao.observeForLog(id).first().single().changeA
        assertEquals(seed, matchupDao.observeForLog(id).first().single().eloABefore, 1e-9)
        assertEquals(seed + change, stored(id.toLong()).elo!!, 1e-9)
        assertEquals(2_000L, stored(id.toLong()).createdAt)
        assertTrue(stored(id.toLong()).elo!! > before)

        // The same rating keeps the Elo
        val reseeded = stored(id.toLong()).elo!!
        logDao.updateKeepingElo(log("A renamed", 9.5).copy(id = id), elo)
        assertEquals(reseeded, stored(id.toLong()).elo!!, 1e-9)
    }

    @Test
    fun historyIsFromTheLogsSideAndKeepsDeletedOpponents() = runBlocking {
        val repository = EloRepository(logDao, matchupDao, elo)
        val a = logDao.insertSeededLog(log("A", 7.0), elo).toInt()
        val b = logDao.insertSeededLog(log("B", 7.0), elo).toInt()
        val c = logDao.insertSeededLog(log("C", 7.0), elo).toInt()
        val cScore = elo.displayScore(stored(c.toLong()).elo!!)
        // A stored first and winning, then second and losing
        matchupDao.recordMatchup(a, b, MatchupOutcome.A_WINS, MatchupSource.CALIBRATION, elo, now = 1L)
        matchupDao.recordMatchup(c, a, MatchupOutcome.A_WINS, MatchupSource.MANUAL, elo, now = 2L)
        logDao.deleteLogById(c, elo)

        val history = repository.observeHistory(a).first()

        // Newest first
        assertEquals(listOf(c, b), history.map { it.opponentId })
        assertEquals(
            listOf(MatchupHistoryEntry.Result.LOSS, MatchupHistoryEntry.Result.WIN),
            history.map { it.result }
        )
        assertNull(history[0].opponentName)
        assertNull(history[0].opponentVisitDate)
        assertEquals("B", history[1].opponentName)
        assertEquals("2026-11-01", history[1].opponentVisitDate)
        assertTrue(history[0].change < 0)
        assertTrue(history[1].change > 0)
        // The opponent's score going in, from whichever side it was on
        assertEquals(cScore, history[0].opponentScore)
        // Each picks up where the one before left off
        assertEquals(history[1].scoreAfter, history[0].scoreBefore)
    }

    @Test
    fun rankingsSplitRankedFromThoseStillNeedingMatchups() = runBlocking {
        val repository = EloRepository(logDao, matchupDao, elo)
        val a = logDao.insertSeededLog(log("A", 9.0), elo).toInt()
        val b = logDao.insertSeededLog(log("B", 7.0), elo).toInt()
        val c = logDao.insertSeededLog(log("C", 6.0), elo).toInt()
        val d = logDao.insertSeededLog(log("D", 5.0), elo).toInt()
        // A calibrated against the rest: 3 matchups for A, one each as its opponent
        listOf(b, c, d).forEach {
            matchupDao.recordMatchup(a, it, MatchupOutcome.A_WINS, MatchupSource.CALIBRATION, elo, now = 1L)
        }

        val list = repository.observeRankingsList().first()
        assertEquals(listOf(a), list.ranked.map { it.id })
        // Same visit date, so newest saved first
        assertEquals(listOf(d, c, b), list.unranked.map { it.id })

        val standing = repository.observeStanding(b).first()
        assertEquals(false, standing.isRanked)
        assertEquals(2, repository.matchupsNeeded(b))
        assertEquals(1, repository.observeStanding(a).first().rank)
    }

    @Test
    fun quickMatchStartsWithAnUnrankedLogAndPrefersRankedOpponents() = runBlocking {
        val repository = EloRepository(logDao, matchupDao, elo)
        val ids = (1..5).map { logDao.insertSeededLog(log("L$it", 7.0), elo).toInt() }
        // The first four play each other: 3 matchups each, all ranked; the fifth is new
        for (i in 0 until 4) for (j in i + 1 until 4) {
            matchupDao.recordMatchup(ids[i], ids[j], MatchupOutcome.DRAW, MatchupSource.CALIBRATION, elo, now = 1L)
        }
        val (first, opponent) = checkNotNull(repository.quickMatchPair(exclude = emptySet()))
        assertEquals(ids[4], first.id)
        assertTrue(opponent.id in ids.take(4))
    }

    @Test
    fun aMatchupMovesBothLogsAndIsRecorded() = runBlocking {
        val a = logDao.insertSeededLog(log("A", 7.0), elo).toInt()
        val b = logDao.insertSeededLog(log("B", 7.0), elo).toInt()
        val eloA = stored(a.toLong()).elo!!
        val eloB = stored(b.toLong()).elo!!

        val matchup = matchupDao.recordMatchup(a, b, MatchupOutcome.B_WINS, MatchupSource.AUTO, elo, now = 42L)

        val expected = elo.compare(eloA, 0, eloB, 0, MatchupOutcome.B_WINS)
        assertEquals(eloA + expected.a, stored(a.toLong()).elo!!, 1e-9)
        assertEquals(eloB + expected.b, stored(b.toLong()).elo!!, 1e-9)
        assertEquals(1, matchupDao.countFor(a))
        assertEquals(1, matchupDao.countFor(b))
        assertEquals(listOf(matchup), matchupDao.observeForLog(a).first())
        assertEquals(listOf(matchup), matchupDao.observeForLog(b).first())
        assertEquals(listOf(b), matchupDao.opponentsSince(a, since = 42L))
        assertEquals(emptyList<Int>(), matchupDao.opponentsSince(a, since = 43L))
    }

    @Test
    fun deletingALogKeepsItsMatchupsAndTheOtherLogsElo() = runBlocking {
        val a = logDao.insertSeededLog(log("A", 7.0), elo).toInt()
        val b = logDao.insertSeededLog(log("B", 7.0), elo).toInt()
        val matchup = matchupDao.recordMatchup(a, b, MatchupOutcome.A_WINS, MatchupSource.MANUAL, elo, now = 1L)
        val earned = stored(a.toLong()).elo!!

        logDao.deleteLogById(b, elo)

        // History still explains A's Elo; the opponent shows as deleted
        assertEquals(listOf(matchup), matchupDao.observeForLog(a).first())
        assertNull(logDao.findLog(b))
        assertEquals(1, matchupDao.countFor(a))
        assertEquals(earned, stored(a.toLong()).elo!!, 1e-9)
        // A new log never takes the deleted log's id
        val next = logDao.insertSeededLog(log("C", 7.0), elo).toInt()
        assertTrue(next != b)
    }

    @Test
    fun recordCountsWinsLossesAndDrawsFromEitherSide() = runBlocking {
        val a = logDao.insertSeededLog(log("A", 7.0), elo).toInt()
        val b = logDao.insertSeededLog(log("B", 7.0), elo).toInt()
        val c = logDao.insertSeededLog(log("C", 7.0), elo).toInt()
        assertEquals(EloRecord(), matchupDao.observeRecord(a).first())

        // A as side A wins, as side B wins, then draws and loses
        matchupDao.recordMatchup(a, b, MatchupOutcome.A_WINS, MatchupSource.CALIBRATION, elo, now = 1L)
        matchupDao.recordMatchup(c, a, MatchupOutcome.B_WINS, MatchupSource.CALIBRATION, elo, now = 2L)
        matchupDao.recordMatchup(a, c, MatchupOutcome.DRAW, MatchupSource.MANUAL, elo, now = 3L)
        matchupDao.recordMatchup(b, a, MatchupOutcome.A_WINS, MatchupSource.AUTO, elo, now = 4L)

        assertEquals(EloRecord(wins = 2, losses = 1, draws = 1), matchupDao.observeRecord(a).first())
        assertEquals(EloRecord(wins = 1, losses = 1, draws = 0), matchupDao.observeRecord(b).first())
        assertEquals(EloRecord(wins = 0, losses = 1, draws = 1), matchupDao.observeRecord(c).first())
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
