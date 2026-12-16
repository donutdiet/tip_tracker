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
import com.example.tiptracker.data.model.LogLabel
import com.example.tiptracker.data.model.EloStanding
import com.example.tiptracker.data.model.MatchupHistoryEntry
import com.example.tiptracker.data.model.RankedVisit
import com.example.tiptracker.data.model.RankingLog
import com.example.tiptracker.data.model.RankingMatchup
import com.example.tiptracker.data.model.Rankings
import com.example.tiptracker.data.model.RankingsList
import com.example.tiptracker.data.model.UnrankedVisit
import com.example.tiptracker.data.model.peakElo
import com.example.tiptracker.data.model.Rematch
import com.example.tiptracker.data.model.oldestRematch
import com.example.tiptracker.data.model.rankLogs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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

    /** Rebuilds every log's Elo from all ratings and every matchup (see [LogDao.replayAll]). */
    suspend fun replayAll() = logDao.replayAll(elo)

    /** Records a matchup between two logs and moves their Elo, all or nothing. */
    suspend fun recordMatchup(
        logAId: Int,
        logBId: Int,
        outcome: MatchupOutcome,
        source: MatchupSource
    ): Matchup = matchupDao.recordMatchup(logAId, logBId, outcome, source, elo, now())

    fun observeRankings(): Flow<Rankings> =
        combine(logDao.observeSeededLogs(), matchupDao.observeAll()) { logs, matchups ->
            rankLogs(logs = logs.map(::rankingLog), matchups = matchups.map(::rankingMatchup), now = now(), elo = elo)
        }

    /** The highest Elo any log has reached while ranked: the log's id and that display score. */
    fun observePeakElo(): Flow<Pair<Int, Int>?> =
        combine(logDao.observeSeededLogs(), matchupDao.observeAll()) { logs, matchups ->
            peakElo(logs.map(::rankingLog), matchups.map(::rankingMatchup), elo.matchupsToRank(logs.size))
                ?.let { it.logId to elo.displayScore(it.elo) }
        }

    private fun rankingLog(log: Log) = RankingLog(log.id, checkNotNull(log.elo), log.createdAt)

    private fun rankingMatchup(m: Matchup) =
        RankingMatchup(m.logAId, m.logBId, m.outcome, m.changeA, m.changeB, m.createdAt)

    /** The Rankings tab's lists: ranked visits with their scores, then unranked ones, newest visit first. */
    fun observeRankingsList(): Flow<RankingsList> =
        combine(logDao.observeSeededLogs(), observeRankings()) { logs, rankings ->
            val byId = logs.associateBy { it.id }
            RankingsList(
                ranked = rankings.ranked.mapNotNull { ranked ->
                    val log = byId[ranked.id] ?: return@mapNotNull null
                    RankedVisit(
                        id = log.id,
                        name = log.restaurantName,
                        date = log.date,
                        score = elo.displayScore(ranked.elo),
                        rank = ranked.rank,
                        trend = ranked.trend,
                        record = rankings.records[log.id] ?: EloRecord()
                    )
                },
                unranked = rankings.unrankedIds
                    .mapNotNull { byId[it] }
                    .sortedWith(compareByDescending<Log> { it.date }.thenByDescending { it.id })
                    .map { UnrankedVisit(it.id, it.restaurantName, it.date, rankings.records[it.id]?.matchups ?: 0) },
                matchupsToRank = rankings.matchupsToRank
            )
        }

    /** Whether [logId] is ranked, and where among the ranked logs. */
    fun observeStanding(logId: Int): Flow<EloStanding> = observeRankings().map { rankings ->
        val ranked = rankings.ranked.firstOrNull { it.id == logId }
        EloStanding(
            isRanked = ranked != null,
            rank = ranked?.rank,
            rankedCount = rankings.ranked.size,
            matchupsToRank = rankings.matchupsToRank
        )
    }

    /** How many more matchups [logId] needs to be ranked; 0 once it is. */
    suspend fun matchupsNeeded(logId: Int): Int = observeRankings().first().matchupsNeeded(logId)

    /** The logs not ranked yet, in the order the Rankings tab lists them. */
    suspend fun unrankedIds(): List<Int> = observeRankingsList().first().unranked.map { it.id }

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

    /**
     * Until the user has this many logs, scores are still settling: every new, edited or deleted
     * rating replays every log's Elo (see LogDao.settle).
     */
    val settlingLogs: Int get() = elo.config.settlingLogs

    /** How many more logs until scores settle: until then every save can shift them; 0 after. */
    fun observeLogsToSettle(): Flow<Int> = logDao.observeLogCount().map { count ->
        (settlingLogs - count).coerceAtLeast(0)
    }

    /** How many logs comparing needs: a log and enough others to pick opponents from. */
    val minLogsToCompare: Int get() = elo.config.minOtherLogsToCompare + 1

    /** Days before the same two logs can be compared again. */
    val pairCooldownDays: Int get() = elo.config.pairCooldownDays

    /** Hours before premium users can rematch two logs. */
    val rematchCooldownHours: Int get() = elo.config.rematchCooldownHours

    /** How many more logs the user needs before logs can be compared; 0 once they can. */
    fun observeLogsNeededToCompare(): Flow<Int> = logDao.observeLogCount().map { count ->
        (minLogsToCompare - count).coerceAtLeast(0)
    }

    /**
     * An opponent for [logId]: a log close to it in Elo, chosen at random among the closest, not
     * on cooldown with it and not in [exclude] (e.g. those already faced in this session). Among
     * the closest, ranked logs come first: an unranked log's score is still a guess from its
     * rating. Null when there's none.
     */
    suspend fun pickOpponent(logId: Int, exclude: Set<Int> = emptySet(), random: Random = Random): Log? {
        val subjectElo = logDao.findLog(logId)?.elo ?: return null
        val onCooldown = opponentsOnCooldown(logId)
        val ranked = observeRankings().first().ranked.mapTo(HashSet()) { it.id }
        val candidates = logDao.getSeededLogs().filter {
            it.id != logId && it.id !in onCooldown && it.id !in exclude
        }
        return elo.pickOpponents(
            elo = subjectElo,
            candidates = candidates,
            eloOf = { checkNotNull(it.elo) },
            count = 1,
            random = random,
            preferred = { it.id in ranked }
        ).firstOrNull()
    }

    /**
     * A pair for Quick match: first the log that most needs a matchup (unranked first, then the
     * longest since its last matchup, then the fewest matchups), then an opponent for it as
     * [pickOpponent] picks. Logs in [exclude] (those already in this session) are left out while
     * any other pair is possible, so a session spreads across the list. Null when no pair is
     * allowed at all (every close pair matched within the cooldown).
     */
    suspend fun quickMatchPair(exclude: Set<Int>, random: Random = Random): Pair<Log, Log>? {
        val rankings = observeRankings().first()
        val ranked = rankings.ranked.mapTo(HashSet()) { it.id }
        val lastMatched = mutableMapOf<Int, Long>()
        matchupDao.observeAll().first().forEach { m ->
            lastMatched.merge(m.logAId, m.createdAt, ::maxOf)
            lastMatched.merge(m.logBId, m.createdAt, ::maxOf)
        }
        val byNeed = logDao.getSeededLogs().sortedWith(
            compareBy<Log>(
                { it.id in ranked },
                { lastMatched[it.id] ?: 0L },
                { rankings.records[it.id]?.matchups ?: 0 }
            )
        )
        for (left in listOf(exclude, emptySet())) {
            for (first in byNeed) {
                if (first.id in left) continue
                val opponent = pickOpponent(first.id, exclude = left, random = random) ?: continue
                return first to opponent
            }
        }
        return null
    }

    /**
     * A pair to compare again although it's on cooldown, for premium users once [quickMatchPair]
     * has none left: the one compared longest ago (see [oldestRematch]).
     */
    suspend fun rematchPair(exclude: Set<Int> = emptySet()): Rematch? = oldestRematch(
        matchups = matchupDao.observeAll().first().map(::rankingMatchup),
        logIds = logDao.getSeededLogs().mapTo(HashSet()) { it.id },
        before = now() - TimeUnit.HOURS.toMillis(elo.config.rematchCooldownHours.toLong()),
        exclude = exclude
    )

    /** How many matchups a Quick match session asks at a time. */
    val quickMatchRounds: Int get() = elo.config.quickMatchRounds

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeHistory(logId: Int): Flow<List<MatchupHistoryEntry>> =
        matchupDao.observeForLog(logId).flatMapLatest { matchups ->
            val opponentIds = matchups.map { if (it.logAId == logId) it.logBId else it.logAId }.distinct()
            logDao.observeLabels(opponentIds).map { labels ->
                val labelById = labels.associateBy { it.id }
                matchups.map { it.toHistoryEntry(logId, labelById) }
            }
        }

    private fun Matchup.toHistoryEntry(logId: Int, labelById: Map<Int, LogLabel>): MatchupHistoryEntry {
        val isA = logAId == logId
        val opponentId = if (isA) logBId else logAId
        val before = if (isA) eloABefore else eloBBefore
        val opponentBefore = if (isA) eloBBefore else eloABefore
        val change = if (isA) changeA else changeB
        val result = when (outcome) {
            MatchupOutcome.DRAW -> MatchupHistoryEntry.Result.DRAW
            MatchupOutcome.A_WINS -> if (isA) MatchupHistoryEntry.Result.WIN else MatchupHistoryEntry.Result.LOSS
            MatchupOutcome.B_WINS -> if (isA) MatchupHistoryEntry.Result.LOSS else MatchupHistoryEntry.Result.WIN
        }
        return MatchupHistoryEntry(
            id = id,
            opponentId = opponentId,
            opponentName = labelById[opponentId]?.name,
            opponentVisitDate = labelById[opponentId]?.date,
            opponentScore = elo.displayScore(opponentBefore),
            result = result,
            scoreBefore = elo.displayScore(before),
            scoreAfter = elo.displayScore(before + change),
            createdAt = createdAt
        )
    }

    /** Logs [logId] was compared with too recently to be paired with again. */
    suspend fun opponentsOnCooldown(logId: Int): Set<Int> =
        matchupDao.opponentsSince(logId, since = cooldownStart()).toSet()

    /**
     * Whether logs [a] and [b] are on the pair cooldown, kept up to date: a pair on screen turns
     * true once it's compared, including from another matchup dialog.
     */
    fun observeOnCooldown(a: Int, b: Int): Flow<Boolean> =
        matchupDao.observeComparedSince(a, b, since = cooldownStart())

    /** Whether [rematch]'s logs have been compared again since, kept up to date. */
    fun observeRematched(rematch: Rematch): Flow<Boolean> =
        matchupDao.observeComparedSince(rematch.logAId, rematch.logBId, since = rematch.lastMatchedAt + 1)

    // Pairs compared since then are on cooldown
    private fun cooldownStart(): Long = now() - TimeUnit.DAYS.toMillis(elo.config.pairCooldownDays.toLong())

    private companion object {
        const val TREND_MATCHUPS = 3
    }
}
