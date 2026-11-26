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
 * inconsistent), and answer comparisons by true quality with some noise.
 *
 * Measures, for light and heavy users:
 * - **accuracy:** how well each user's Elo orders their logs by true quality (Spearman, -1 to 1),
 *   against how well the seeds alone did
 * - **comparability:** each user's Elo spread, and the Elo of their truly best 10% of logs. Light
 *   and heavy users should end up close on both.
 *
 * Run `tuning sweep` by hand to print a table for choosing values; the other tests check the
 * chosen defaults behave.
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
        val creditUse: Double
    )

    private class SimLog(val quality: Double, val rating: Double, var elo: Double) {
        val seedElo = elo
        var comparisons = 0
        var lastComparedWeek = -1
    }

    private data class UserResult(
        val type: UserType,
        val seedAccuracy: Double,
        val accuracy: Double,
        val spread: Double,
        val topTenthElo: Double,
        val meanElo: Double,
        val comparisonsPerLog: Double
    )

    private val light = UserType("light", backlog = 15, logsPerWeek = 0.5, calibrationRate = 0.4, creditUse = 0.25)
    private val heavy = UserType("heavy", backlog = 60, logsPerWeek = 3.0, calibrationRate = 0.8, creditUse = 1.0)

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
                        summary.spread, summary.topTenthElo, summary.meanElo, summary.comparisonsPerLog
                    )
                )
            }
        }
    }

    @Test
    fun `comparisons order logs better than seeds alone`() {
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

    private fun simulate(config: EloConfig, usersPerType: Int, weeks: Int = 52): List<UserResult> =
        listOf(light, heavy).flatMap { type ->
            (0 until usersPerType).map { index -> simulateUser(config, type, weeks, Random(index * 7919 + type.name.hashCode())) }
        }

    private fun simulateUser(config: EloConfig, type: UserType, weeks: Int, random: Random): UserResult {
        val elo = Elo(config)
        // The user's rating habits
        val ratingMean = random.nextDouble(5.5, 8.5)
        val ratingSd = random.nextDouble(0.7, 1.6)
        fun rate(quality: Double): Double {
            val rating = ratingMean + ratingSd * (quality + random.nextGaussian() * 0.6)
            return (round(rating * 2) / 2).coerceIn(0.0, 10.0) // People mostly use halves
        }

        val logs = mutableListOf<SimLog>()
        val ratings = mutableListOf<Double>()
        val pairsCompared = mutableMapOf<Pair<SimLog, SimLog>, Int>()

        fun compare(a: SimLog, b: SimLog, week: Int) {
            val perceived = a.quality - b.quality + random.nextGaussian() * 0.35
            val outcome = when {
                abs(perceived) < 0.1 -> ComparisonOutcome.DRAW
                perceived > 0 -> ComparisonOutcome.A_WINS
                else -> ComparisonOutcome.B_WINS
            }
            val change = elo.compare(a.elo, a.comparisons, b.elo, b.comparisons, outcome)
            a.elo += change.a
            b.elo += change.b
            for (log in listOf(a, b)) {
                log.comparisons++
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
            logs += SimLog(quality, rating, elo.seed(rating, ratings))
        }

        var logDebt = 0.0
        for (week in 0 until weeks) {
            // New logs, seeded from the ratings so far and maybe calibrated
            logDebt += type.logsPerWeek
            while (logDebt >= 1) {
                logDebt -= 1
                val quality = random.nextGaussian()
                val rating = rate(quality)
                ratings += rating
                val log = SimLog(quality, rating, elo.seed(rating, ratings))
                logs += log
                if (logs.size > 2 && random.nextDouble() < type.calibrationRate) {
                    opponents(log, CALIBRATION_OPPONENTS, week).forEach { compare(log, it, week) }
                }
            }

            // Quick match: favours logs compared least and longest ago
            val credits = (elo.weeklyCredits(logs.size) * type.creditUse).toInt()
            repeat(credits) {
                val first = logs
                    .sortedWith(compareBy<SimLog>({ it.comparisons }, { it.lastComparedWeek }))
                    .take(QUICK_MATCH_POOL)
                    .randomOrNull(random) ?: return@repeat
                opponents(first, 1, week).firstOrNull()?.let { compare(first, it, week) }
            }
        }

        val qualities = logs.map { it.quality }
        val topTenth = logs.sortedByDescending { it.quality }.take(maxOf(1, logs.size / 10))
        return UserResult(
            type = type,
            seedAccuracy = spearman(qualities, logs.map { it.seedElo }),
            accuracy = spearman(qualities, logs.map { it.elo }),
            spread = standardDeviation(logs.map { it.elo }),
            topTenthElo = topTenth.map { it.elo }.average(),
            meanElo = logs.map { it.elo }.average(),
            comparisonsPerLog = logs.sumOf { it.comparisons }.toDouble() / logs.size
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
                comparisonsPerLog = group.map { it.comparisonsPerLog }.average()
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
        const val PAIR_COOLDOWN_WEEKS = 13
    }
}
