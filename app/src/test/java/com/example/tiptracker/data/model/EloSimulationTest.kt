package com.example.tiptracker.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Simulates a year of fake users to tune [EloConfig]. Each fake user has logs with a hidden true
 * quality; they rate them 0–10 with their own habits (generous or harsh, wide or narrow, a little
 * inconsistent), and answer matchups by true quality with some noise.
 *
 * Measures, for light and heavy users:
 * - **accuracy:** how well each user's Elo orders their logs by true quality (Spearman, -1 to 1),
 *   against how well the seeds alone did
 * - **comparability:** each user's Elo spread, and the Elo of their truly best 10% of logs. Light
 *   and heavy users should end up close on both.
 *
 * Run `tuning sweep` by hand to print a table for choosing values, and `seeding strategies` to
 * compare how Elo is rebuilt as ratings change; the other tests check the chosen defaults behave.
 */
class EloSimulationTest {

    private data class UserType(
        val name: String,
        // Logs from before the update, seeded all at once
        val backlog: Int,
        val logsPerWeek: Double,
        // Chance a new log gets calibrated from its details page
        val calibrationRate: Double,
        // Share of the weekly credits spent
        val creditUse: Double,
        // Fixed rating habits (mean and spread of ratings); null draws them at random per user
        val ratingMean: Double? = null,
        val ratingSd: Double? = null
    )

    /** How a user's Elo follows their ratings as they change. */
    private enum class Seeding {
        // Each log seeded once, against the ratings when it was saved (before the replay)
        AS_SAVED,
        // Seed from all current ratings plus each log's stored matchup changes
        ROLLING,
        // Seed from all current ratings, then every matchup scored again in order
        REPLAY,
        // REPLAY until the user has EloConfig.settlingLogs logs; from then on only logs without
        // matchups are re-seeded, and compared logs keep their Elo (the app's way)
        SETTLE
    }

    private class SimLog(val id: Int, val quality: Double, val rating: Double, var elo: Double) {
        val seedElo = elo
        var matchups = 0
        var lastComparedWeek = -1
    }

    private data class UserResult(
        val type: UserType,
        val seedAccuracy: Double,
        val accuracy: Double,
        val spread: Double,
        val topTenthElo: Double,
        val meanElo: Double,
        val matchupsPerLog: Double
    )

    private val light = UserType("light", backlog = 15, logsPerWeek = 0.5, calibrationRate = 0.4, creditUse = 0.25)
    private val heavy = UserType("heavy", backlog = 60, logsPerWeek = 3.0, calibrationRate = 0.8, creditUse = 1.0)

    // New installs: no backlog, about 40 logs in a year, every log calibrated
    private fun fresh(name: String, ratingMean: Double, ratingSd: Double) = UserType(
        name, backlog = 0, logsPerWeek = 0.77, calibrationRate = 1.0, creditUse = 0.5,
        ratingMean = ratingMean, ratingSd = ratingSd
    )
    private val freshGenerous = fresh("fresh generous", ratingMean = 8.8, ratingSd = 0.5)
    private val freshTypical = fresh("fresh typical", ratingMean = 7.0, ratingSd = 1.3)
    private val freshHarsh = fresh("fresh harsh", ratingMean = 5.7, ratingSd = 1.2)

    @Ignore("Prints a table for tuning; run by hand")
    @Test
    fun `tuning sweep`() {
        val configs = listOf(
            EloConfig(provisionalK = 32.0, normalK = 16.0),
            EloConfig(provisionalK = 48.0, normalK = 24.0),
            EloConfig(provisionalK = 64.0, normalK = 32.0),
            EloConfig(seedSpread = 250.0),
            EloConfig(seedSpread = 450.0),
            EloConfig(maxWeeklyCredits = 10)
        )
        println("config                         | type  | seed acc | acc   | spread | top 10% | mean | comps/log")
        for (config in configs) {
            val label = "K ${config.provisionalK.toInt()}/${config.normalK.toInt()} seed ${config.seedSpread.toInt()} max ${config.maxWeeklyCredits}"
            for (summary in summarize(simulate(config, usersPerType = 40))) {
                println(
                    "%-30s | %-5s | %8.3f | %.3f | %6.0f | %7.0f | %4.0f | %5.1f".format(
                        label, summary.type.name, summary.seedAccuracy, summary.accuracy,
                        summary.spread, summary.topTenthElo, summary.meanElo, summary.matchupsPerLog
                    )
                )
            }
        }
    }

    @Ignore("Prints a table comparing seeding strategies; run by hand")
    @Test
    fun `seeding strategies`() {
        val types = listOf(light, heavy, freshGenerous, freshTypical, freshHarsh)
        val strategies = listOf(Seeding.AS_SAVED to 0, Seeding.ROLLING to 0, Seeding.REPLAY to 0) +
            listOf(5, 10, 15, 20).map { Seeding.SETTLE to it }
        println("seeding    | type           | seed acc | acc   | mean")
        for ((seeding, settling) in strategies) {
            val config = EloConfig(settlingLogs = settling)
            val label = if (seeding == Seeding.SETTLE) "SETTLE $settling" else seeding.name
            for (summary in summarize(simulate(config, usersPerType = 40, types = types, seeding = seeding))) {
                println(
                    "%-10s | %-14s | %8.3f | %.3f | %4.0f".format(
                        label, summary.type.name, summary.seedAccuracy, summary.accuracy, summary.meanElo
                    )
                )
            }
        }
    }

    @Test
    fun `new installs stay centred and order better than seeding as saved`() {
        val types = listOf(freshGenerous, freshHarsh)
        val asSaved = summarize(simulate(EloConfig(), usersPerType = 30, types = types, seeding = Seeding.AS_SAVED))
        val replayed = summarize(simulate(EloConfig(), usersPerType = 30, types = types))
        for ((before, after) in asSaved.zip(replayed)) {
            // Seeding as saved ends 45-55 off; settling leaves about 10, from logs saved after it
            // that are seeded once and keep their Elo once compared
            assertEquals(after.type.name, 1500.0, after.meanElo, 20.0)
            assertTrue("${after.type.name}: ${after.accuracy} vs ${before.accuracy}", after.accuracy > before.accuracy)
        }
    }

    @Test
    fun `matchups order logs better than seeds alone`() {
        val results = summarize(simulate(EloConfig(), usersPerType = 30))
        for (result in results) {
            assertTrue("${result.type.name}: ${result.accuracy} vs ${result.seedAccuracy}", result.accuracy > result.seedAccuracy)
        }
    }

    @Test
    fun `scores stay centred and comparable between light and heavy users`() {
        val (lightResult, heavyResult) = summarize(simulate(EloConfig(), usersPerType = 30))
        assertEquals(1500.0, lightResult.meanElo, 60.0)
        assertEquals(1500.0, heavyResult.meanElo, 60.0)
        // Heavy comparers spread wider; keep it within a third
        assertTrue(heavyResult.spread / lightResult.spread < 1.33)
        assertEquals(lightResult.topTenthElo, heavyResult.topTenthElo, 150.0)
    }

    private fun simulate(
        config: EloConfig,
        usersPerType: Int,
        weeks: Int = 52,
        types: List<UserType> = listOf(light, heavy),
        seeding: Seeding = Seeding.SETTLE
    ): List<UserResult> =
        types.flatMap { type ->
            (0 until usersPerType).map { index ->
                simulateUser(config, type, weeks, seeding, Random(index * 7919 + type.name.hashCode()))
            }
        }

    private fun simulateUser(config: EloConfig, type: UserType, weeks: Int, seeding: Seeding, random: Random): UserResult {
        val elo = Elo(config)
        // The user's rating habits (drawn even when fixed, so the random sequence stays the same)
        val ratingMean = random.nextDouble(5.5, 8.5).let { type.ratingMean ?: it }
        val ratingSd = random.nextDouble(0.7, 1.6).let { type.ratingSd ?: it }
        fun rate(quality: Double): Double {
            val rating = ratingMean + ratingSd * (quality + random.nextGaussian() * 0.6)
            return (round(rating * 2) / 2).coerceIn(0.0, 10.0) // People mostly use halves
        }

        val logs = mutableListOf<SimLog>()
        val ratings = mutableListOf<Double>()
        val pairsCompared = mutableMapOf<Pair<SimLog, SimLog>, Int>()
        var history = listOf<ReplayMatchup>()

        fun replayAll(ratingById: Map<Int, Double>) {
            val replay = elo.replay(ratingById, history)
            history = replay.matchups
            logs.forEach { it.elo = checkNotNull(replay.elos[it.id]) }
        }

        // After the ratings change: bring Elo in line, as the app does on save
        fun refresh() {
            val ratingById = logs.associate { it.id to it.rating }
            when (seeding) {
                Seeding.AS_SAVED -> Unit
                Seeding.ROLLING -> {
                    val totals = HashMap<Int, Double>()
                    history.forEach {
                        totals.merge(it.logAId, it.changeA, Double::plus)
                        totals.merge(it.logBId, it.changeB, Double::plus)
                    }
                    logs.forEach { it.elo = elo.seed(it.rating, ratings) + (totals[it.id] ?: 0.0) }
                }
                Seeding.REPLAY -> replayAll(ratingById)
                Seeding.SETTLE ->
                    if (logs.size <= config.settlingLogs) {
                        replayAll(ratingById)
                    } else {
                        logs.filter { it.matchups == 0 }.forEach { it.elo = elo.seed(it.rating, ratings) }
                    }
            }
        }

        fun compare(a: SimLog, b: SimLog, week: Int) {
            val perceived = a.quality - b.quality + random.nextGaussian() * 0.35
            val outcome = when {
                abs(perceived) < 0.1 -> MatchupOutcome.DRAW
                perceived > 0 -> MatchupOutcome.A_WINS
                else -> MatchupOutcome.B_WINS
            }
            val change = elo.compare(a.elo, a.matchups, b.elo, b.matchups, outcome)
            history = history + ReplayMatchup(history.size, a.id, b.id, outcome, a.elo, b.elo, change.a, change.b)
            a.elo += change.a
            b.elo += change.b
            for (log in listOf(a, b)) {
                log.matchups++
                log.lastComparedWeek = week
            }
            pairsCompared[a to b] = week
            pairsCompared[b to a] = week
        }

        fun opponents(log: SimLog, count: Int, week: Int): List<SimLog> {
            val candidates = logs.filter { other ->
                other !== log && pairsCompared[log to other]?.let { week - it >= PAIR_COOLDOWN_WEEKS } ?: true
            }
            return elo.pickOpponents(log.elo, candidates, { it.elo }, count, random)
        }

        // Backfill: existing logs seeded together from all their ratings
        val backlogQualities = List(type.backlog) { random.nextGaussian() }
        val backlogRatings = backlogQualities.map(::rate)
        ratings += backlogRatings
        backlogQualities.zip(backlogRatings).forEach { (quality, rating) ->
            logs += SimLog(logs.size, quality, rating, elo.seed(rating, ratings))
        }
        refresh()

        var logDebt = 0.0
        for (week in 0 until weeks) {
            // New logs, seeded from the ratings so far and maybe calibrated
            logDebt += type.logsPerWeek
            while (logDebt >= 1) {
                logDebt -= 1
                val quality = random.nextGaussian()
                val rating = rate(quality)
                ratings += rating
                val log = SimLog(logs.size, quality, rating, elo.seed(rating, ratings))
                logs += log
                refresh()
                if (logs.size > 2 && random.nextDouble() < type.calibrationRate) {
                    opponents(log, CALIBRATION_OPPONENTS, week).forEach { compare(log, it, week) }
                }
            }

            // Quick match: favours logs compared least and longest ago
            val credits = (elo.weeklyCredits(logs.size) * type.creditUse).toInt()
            repeat(credits) {
                val first = logs
                    .sortedWith(compareBy<SimLog>({ it.matchups }, { it.lastComparedWeek }))
                    .take(QUICK_MATCH_POOL)
                    .randomOrNull(random) ?: return@repeat
                opponents(first, 1, week).firstOrNull()?.let { compare(first, it, week) }
            }
        }

        val qualities = logs.map { it.quality }
        val topTenth = logs.sortedByDescending { it.quality }.take(maxOf(1, logs.size / 10))
        return UserResult(
            type = type,
            // Seeds as the logs stand now: fixed when saved, or rebuilt from all ratings
            seedAccuracy = spearman(
                qualities,
                when (seeding) {
                    Seeding.AS_SAVED -> logs.map { it.seedElo }
                    else -> logs.map { elo.seed(it.rating, ratings) }
                }
            ),
            accuracy = spearman(qualities, logs.map { it.elo }),
            spread = standardDeviation(logs.map { it.elo }),
            topTenthElo = topTenth.map { it.elo }.average(),
            meanElo = logs.map { it.elo }.average(),
            matchupsPerLog = logs.sumOf { it.matchups }.toDouble() / logs.size
        )
    }

    private fun summarize(results: List<UserResult>): List<UserResult> =
        results.groupBy { it.type }.map { (type, group) ->
            UserResult(
                type = type,
                seedAccuracy = group.map { it.seedAccuracy }.average(),
                accuracy = group.map { it.accuracy }.average(),
                spread = group.map { it.spread }.average(),
                topTenthElo = group.map { it.topTenthElo }.average(),
                meanElo = group.map { it.meanElo }.average(),
                matchupsPerLog = group.map { it.matchupsPerLog }.average()
            )
        }

    private fun spearman(x: List<Double>, y: List<Double>): Double = pearson(ranks(x), ranks(y))

    // Average ranks, so ties share a rank
    private fun ranks(values: List<Double>): List<Double> {
        val sorted = values.withIndex().sortedBy { it.value }
        val ranks = DoubleArray(values.size)
        var i = 0
        while (i < sorted.size) {
            var j = i
            while (j + 1 < sorted.size && sorted[j + 1].value == sorted[i].value) j++
            val rank = (i + j) / 2.0
            for (k in i..j) ranks[sorted[k].index] = rank
            i = j + 1
        }
        return ranks.toList()
    }

    private fun pearson(x: List<Double>, y: List<Double>): Double {
        val meanX = x.average()
        val meanY = y.average()
        val covariance = x.indices.sumOf { (x[it] - meanX) * (y[it] - meanY) }
        val spread = sqrt(x.sumOf { (it - meanX) * (it - meanX) } * y.sumOf { (it - meanY) * (it - meanY) })
        return if (spread == 0.0) 0.0 else covariance / spread
    }

    private fun standardDeviation(values: List<Double>): Double {
        val mean = values.average()
        return sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
    }

    private fun Random.nextGaussian(): Double {
        // Box–Muller
        val u = nextDouble().coerceAtLeast(1e-12)
        val v = nextDouble()
        return sqrt(-2 * kotlin.math.ln(u)) * kotlin.math.cos(2 * Math.PI * v)
    }

    private companion object {
        const val CALIBRATION_OPPONENTS = 3
        const val QUICK_MATCH_POOL = 5
        const val PAIR_COOLDOWN_WEEKS = 4
    }
}
