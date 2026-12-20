package com.example.tiptracker.data.model

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

enum class MatchupOutcome { A_WINS, B_WINS, DRAW }

data class EloChange(val a: Double, val b: Double)

/**
 * The numbers behind the Elo rating. The defaults are the tuned values (see EloSimulationTest);
 * the simulation passes others to compare them.
 */
data class EloConfig(
    val baseElo: Double = 1500.0,
    // How far apart seeds spread: a log at a normal score of 1 (about the 84th percentile of the
    // user's ratings) starts this far above average
    val seedSpread: Double = 350.0,
    // How much a log moves per matchup: more while it's new and its score is a guess
    val provisionalK: Double = 48.0,
    val normalK: Double = 24.0,
    val provisionalMatchups: Int = 5,
    // Below this many ratings, seeds lean on a typical user's ratings rather than the user's own
    val minRatingsForPercentile: Int = 10,
    // Until the user has this many logs, every log's Elo is replayed when a rating is added,
    // changed or removed; from then on, a log keeps its Elo once it has a matchup
    val settlingLogs: Int = 10,
    // Weekly matchups on demand: one per this many logs, within the bounds below
    val logsPerCredit: Int = 5,
    val minWeeklyCredits: Int = 3,
    val maxWeeklyCredits: Int = 20,
    // The same two logs aren't compared again within this long
    val pairCooldownDays: Int = 30,
    // Premium users can go past the cooldown once no other pair is left, but not within this long
    val rematchCooldownHours: Int = 24,
    // A log is ranked after this many matchups (calibration asks for what's missing), or after
    // one with each other log when there are fewer logs than that
    val calibrationMatchups: Int = 3,
    // The Rankings list's trend compares each log's rank with this long ago
    val trendDays: Int = 7,
    // A Quick match session asks this many matchups, then offers as many more
    val quickMatchRounds: Int = 5,
    // Comparing needs at least this many other logs to pick opponents from
    val minOtherLogsToCompare: Int = 2,
    // The score users see: an S-curve on the Elo that approaches but never reaches the ceiling.
    // The midpoint is the Elo that scores half the ceiling, and the spread is how gradually
    // scores rise: an average log (1500) scores about 3,000, the top 10% about 6,100, and 9,000+
    // is above any seed, so only a log that has won a lot reaches it.
    val scoreCeiling: Double = 9999.0,
    val scoreMidpointElo: Double = 1794.0,
    val scoreSpread: Double = 800.0
)

class Elo(val config: EloConfig = EloConfig()) {

    /**
     * A starting Elo for a log rated [rating], from where that rating stands among
     * [allRatings] (the user's ratings, including this one) rather than from the number itself,
     * so generous and harsh raters both average about [EloConfig.baseElo].
     */
    fun seed(rating: Double, allRatings: List<Double>): Double {
        val ownZ = if (allRatings.isEmpty()) 0.0 else normalScore(midPercentile(rating, allRatings))
        // With few ratings, percentiles jump around; lean on a typical user's ratings instead,
        // handing over gradually as ratings accumulate
        val weight = (allRatings.size.toDouble() / config.minRatingsForPercentile).coerceAtMost(1.0)
        val z = weight * ownZ + (1 - weight) * typicalZ(rating)
        return config.baseElo + config.seedSpread * z.coerceIn(-MAX_SEED_Z, MAX_SEED_Z)
    }

    /** The chance a log at [elo] beats one at [opponentElo], counting a draw as half. */
    fun expectedScore(elo: Double, opponentElo: Double): Double =
        1 / (1 + 10.0.pow((opponentElo - elo) / 400))

    /** How much a log that has been in [matchupCount] matchups moves in its next one. */
    fun kFactor(matchupCount: Int): Double =
        if (matchupCount < config.provisionalMatchups) config.provisionalK else config.normalK

    /** The change to each log's Elo after a matchup; each side uses its own K. */
    fun compare(
        eloA: Double,
        matchupsA: Int,
        eloB: Double,
        matchupsB: Int,
        outcome: MatchupOutcome
    ): EloChange {
        val scoreA = when (outcome) {
            MatchupOutcome.A_WINS -> 1.0
            MatchupOutcome.B_WINS -> 0.0
            MatchupOutcome.DRAW -> 0.5
        }
        val expectedA = expectedScore(eloA, eloB)
        return EloChange(
            a = kFactor(matchupsA) * (scoreA - expectedA),
            b = kFactor(matchupsB) * ((1 - scoreA) - (1 - expectedA))
        )
    }

    /**
     * Up to [count] opponents for a log at [elo], chosen at random among the candidates closest
     * to it: close enough that the result isn't a foregone conclusion, random enough that the
     * same few aren't always picked. Among those closest, any that are [preferred] come first.
     * The caller leaves out the log itself and pairs on cooldown.
     */
    fun <T> pickOpponents(
        elo: Double,
        candidates: List<T>,
        eloOf: (T) -> Double,
        count: Int,
        random: Random = Random,
        preferred: (T) -> Boolean = { false }
    ): List<T> {
        val poolSize = maxOf(count * OPPONENT_POOL_FACTOR, MIN_OPPONENT_POOL)
        val pool = candidates
            .sortedBy { abs(eloOf(it) - elo) }
            .take(poolSize)
        val (first, rest) = pool.partition(preferred)
        return (first.shuffled(random) + rest.shuffled(random)).take(count)
    }

    /**
     * How many matchups make a log ranked when there are [logCount] logs:
     * [EloConfig.calibrationMatchups], or one with each other log when there aren't that many
     * others. Matchups as an opponent count too, so no log is left needing opponents it's on
     * cooldown with.
     */
    fun matchupsToRank(logCount: Int): Int =
        config.calibrationMatchups.coerceAtMost((logCount - 1).coerceAtLeast(1))

    /**
     * The score shown for a log at [elo]. Stored and compared as Elo; only shown this way, so
     * the curve can change without touching saved data.
     */
    fun displayScore(elo: Double): Int =
        // Rounded down, so it never shows the ceiling itself
        (config.scoreCeiling / (1 + 10.0.pow((config.scoreMidpointElo - elo) / config.scoreSpread))).toInt()

    /** Matchups on demand per week, for a user with [logCount] logs. */
    fun weeklyCredits(logCount: Int): Int =
        (logCount / config.logsPerCredit).coerceIn(config.minWeeklyCredits, config.maxWeeklyCredits)

    // A typical user's ratings: centred a little above the middle of the scale
    private fun typicalZ(rating: Double) = (rating - TYPICAL_MEAN_RATING) / TYPICAL_RATING_SD

    private companion object {
        // Beyond this, seeds are guesses about extremes; matchups can take a log further
        const val MAX_SEED_Z = 2.5
        const val TYPICAL_MEAN_RATING = 7.0
        const val TYPICAL_RATING_SD = 1.5
        const val OPPONENT_POOL_FACTOR = 3
        const val MIN_OPPONENT_POOL = 6
    }
}

/**
 * Where [value] stands among [values], from 0 to 1, with ties counted as half below: the only
 * rating is at 0.5, and the top of ten at 0.95. Never exactly 0 or 1. [values] should include
 * [value]; if not, it's counted as if it did.
 */
internal fun midPercentile(value: Double, values: List<Double>): Double {
    val below = values.count { it < value }
    val equal = values.count { it == value }
    return if (equal == 0) {
        (below + 0.5) / (values.size + 1)
    } else {
        (below + equal / 2.0) / values.size
    }
}

/**
 * The normal score of percentile [p]: how many standard deviations from the mean that point of a
 * bell curve is. Acklam's approximation, accurate to about 1e-9.
 */
internal fun normalScore(p: Double): Double {
    require(p > 0 && p < 1) { "Percentile must be between 0 and 1, exclusive: $p" }
    val a = doubleArrayOf(-3.969683028665376e1, 2.209460984245205e2, -2.759285104469687e2, 1.383577518672690e2, -3.066479806614716e1, 2.506628277459239)
    val b = doubleArrayOf(-5.447609879822406e1, 1.615858368580409e2, -1.556989798598866e2, 6.680131188771972e1, -1.328068155288572e1)
    val c = doubleArrayOf(-7.784894002430293e-3, -3.223964580411365e-1, -2.400758277161838, -2.549732539343734, 4.374664141464968, 2.938163982698783)
    val d = doubleArrayOf(7.784695709041462e-3, 3.224671290700398e-1, 2.445134137142996, 3.754408661907416)
    val low = 0.02425
    return when {
        p < low -> {
            val q = sqrt(-2 * ln(p))
            (((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5]) /
                ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1)
        }
        p > 1 - low -> {
            val q = sqrt(-2 * ln(1 - p))
            -(((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5]) /
                ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1)
        }
        else -> {
            val q = p - 0.5
            val r = q * q
            (((((a[0] * r + a[1]) * r + a[2]) * r + a[3]) * r + a[4]) * r + a[5]) * q /
                (((((b[0] * r + b[1]) * r + b[2]) * r + b[3]) * r + b[4]) * r + 1)
        }
    }
}
