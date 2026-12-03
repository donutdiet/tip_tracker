package com.example.tiptracker.ui.features.matchup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tiptracker.data.entity.MatchupSource
import com.example.tiptracker.data.entity.Log
import com.example.tiptracker.data.entity.LogImage
import com.example.tiptracker.data.model.MatchupOutcome
import com.example.tiptracker.data.model.Elo
import com.example.tiptracker.data.repository.EloRepository
import com.example.tiptracker.data.repository.LogImageRepository
import com.example.tiptracker.data.repository.LogRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

/** A log as shown in a matchup: enough to remember the visit. */
data class MatchupLog(
    val id: Int,
    val name: String,
    val date: String,
    val total: Double,
    val partySize: Int,
    val tipPercent: Double,
    val review: String,
    // Stored path of its first photo, if any
    val photoPath: String?
)

enum class MatchupPick { TOP, BOTTOM, DRAW }

data class MatchupResult(
    val topScore: Int,
    val topChange: Int,
    val bottomScore: Int,
    val bottomChange: Int
)

/**
 * One matchup in the summary: the other visit, the [outcome] with the ranked log as A, and how
 * each side's Elo score moved.
 */
data class MatchupRecap(
    val opponentName: String,
    val outcome: MatchupOutcome,
    val scoreChange: Int,
    val opponentScoreBefore: Int,
    val opponentScore: Int
) {
    val opponentScoreChange: Int get() = opponentScore - opponentScoreBefore
}

/**
 * Where the log being ranked ended up, and the other visits it moved. When ranking several,
 * [remaining] is how many are left after it.
 */
data class MatchupSummary(
    val name: String,
    val startScore: Int,
    val score: Int,
    val recaps: List<MatchupRecap>,
    val remaining: Int = 0
) {
    val change: Int get() = score - startScore
}

data class MatchupUiState(
    val isLoading: Boolean = true,
    // The log being ranked
    val subjectId: Int? = null,
    // The pair being compared, kept up to date if either log is edited meanwhile. Which one is
    // the log being ranked varies, so position isn't a cue.
    val top: MatchupLog? = null,
    val bottom: MatchupLog? = null,
    val round: Int = 0,
    val rounds: Int = 0,
    // The user's answer for the current pair, then once saved, its result
    val picked: MatchupPick? = null,
    val result: MatchupResult? = null,
    // Set when all the matchups are over
    val summary: MatchupSummary? = null,
    // Set when there's no log to compare with from the start
    val noOpponents: NoOpponents? = null,
    val errorMessage: String? = null
)

sealed interface NoOpponents {
    data class AllMatchedUpRecently(val days: Int) : NoOpponents

    data class TooFewLogs(val minLogs: Int) : NoOpponents

    /** Ranking every unranked log, none could be ranked: there are none, or none have opponents now. */
    data object NothingToRank : NoOpponents
}

/** What the matchup dialog ranks: one log, or every log not ranked yet, one after another. */
sealed interface MatchupMode {
    data class Calibrate(val logId: Int) : MatchupMode

    data object RankUnranked : MatchupMode
}

sealed interface MatchupAction {
    data class Pick(val pick: MatchupPick) : MatchupAction

    /** From a log's results, on to the next log not ranked yet. */
    data object Next : MatchupAction
}

/**
 * Calibration: compares a log with others close to it in Elo, one pair at a time, for as many
 * matchups as it still needs to be ranked. Ranking every unranked log does the same for each in
 * turn. Each answer is saved as it's given, so leaving partway keeps it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MatchupViewModel(
    private val mode: MatchupMode,
    private val logRepository: LogRepository,
    private val imageRepository: LogImageRepository,
    private val eloRepository: EloRepository,
    private val elo: Elo,
    private val random: Random = Random
) : ViewModel() {

    private val _uiState = MutableStateFlow(MatchupUiState())
    val uiState: StateFlow<MatchupUiState> = _uiState.asStateFlow()

    // The log being ranked, and how many matchups it gets this time
    private var logId = -1
    private var rounds = 0
    // Logs still to rank after this one
    private val queue = ArrayDeque<Int>()
    private var rankedAny = false
    private var startScore = 0
    private val faced = mutableSetOf<Int>()
    private val recaps = mutableListOf<MatchupRecap>()

    // The pair on screen as (top, bottom) log ids; observed so edits made from a visit's page
    // (opened via Details) show on return
    private data class PairIds(val top: Int, val bottom: Int)
    private val pair = MutableStateFlow<PairIds?>(null)
    private val subjectOnTop get() = pair.value?.top == logId

    init {
        viewModelScope.launch {
            try {
                eloRepository.seedUnseededLogs()
                when (mode) {
                    is MatchupMode.Calibrate -> queue += mode.logId
                    MatchupMode.RankUnranked -> queue += eloRepository.unrankedIds()
                }
                startNextLog()
            } catch (e: Exception) {
                android.util.Log.e("MatchupViewModel", "Couldn't start comparing ($mode)", e)
                _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't start comparing. Please try again.") }
            }
        }

        viewModelScope.launch {
            pair.filterNotNull()
                .flatMapLatest { ids -> combine(observe(ids.top), observe(ids.bottom)) { top, bottom -> ids to (top to bottom) } }
                .collect { (ids, logs) ->
                    val (top, bottom) = logs
                    if (pair.value != ids) return@collect
                    if (top == null || bottom == null) {
                        onDeleted(if (top == null) ids.top else ids.bottom)
                    } else {
                        _uiState.update { it.copy(top = top, bottom = bottom) }
                    }
                }
        }
    }

    fun onAction(action: MatchupAction) {
        when (action) {
            is MatchupAction.Pick -> pick(action.pick)
            MatchupAction.Next -> if (_uiState.value.summary != null) {
                viewModelScope.launch { startNextLog() }
            }
        }
    }

    // Starts on the next log in the queue that still needs matchups. Ranking every unranked
    // log skips any ranked meanwhile (as another's opponent), deleted, or with no one to face.
    private suspend fun startNextLog() {
        while (true) {
            val id = queue.removeFirstOrNull()
            if (id == null) {
                _uiState.update {
                    MatchupUiState(isLoading = false, noOpponents = NoOpponents.NothingToRank.takeIf { !rankedAny })
                }
                return
            }
            val logElo = logRepository.getLogById(id).first()?.elo
            if (logElo == null) {
                if (mode == MatchupMode.RankUnranked) continue
                _uiState.update { MatchupUiState(isLoading = false, errorMessage = "Couldn't find this log.") }
                return
            }
            val needed = eloRepository.matchupsNeeded(id)
            if (mode == MatchupMode.RankUnranked && needed == 0) continue

            logId = id
            rounds = needed.coerceAtLeast(1)
            startScore = elo.displayScore(logElo)
            faced.clear()
            recaps.clear()
            pair.value = null
            _uiState.value = MatchupUiState(subjectId = id)
            if (nextPair()) return
        }
    }

    private fun observe(id: Int): Flow<MatchupLog?> =
        combine(logRepository.getLogById(id), imageRepository.getImages(id)) { log, images -> log?.toMatchupLog(images) }

    // A log in the pair was deleted from its page meanwhile: another opponent takes its place.
    // If it was the log being ranked, ranking several moves on; ranking one has nothing left.
    private suspend fun onDeleted(deletedId: Int) {
        if (deletedId == logId) {
            pair.value = null
            if (mode == MatchupMode.RankUnranked) {
                startNextLog()
            } else {
                _uiState.update { it.copy(top = null, bottom = null, errorMessage = "This log was deleted.") }
            }
        } else if (_uiState.value.picked == null) {
            nextPair(sameRound = true)
        }
    }

    /**
     * Shows the next pair, or the results once the rounds are done. False if the log being
     * ranked has no one to face from the start; ranking one log says why, ranking several
     * leaves the caller to skip it.
     */
    private suspend fun nextPair(sameRound: Boolean = false): Boolean {
        val round = _uiState.value.round
        val opponent = if (sameRound || round < rounds) eloRepository.pickOpponent(logId, exclude = faced, random) else null
        if (opponent == null) {
            if (round == 0) {
                if (mode == MatchupMode.RankUnranked) return false
                val reason = if (eloRepository.opponentsOnCooldown(logId).isNotEmpty()) {
                    NoOpponents.AllMatchedUpRecently(eloRepository.pairCooldownDays)
                } else {
                    NoOpponents.TooFewLogs(eloRepository.minLogsToCompare)
                }
                _uiState.update { it.copy(isLoading = false, noOpponents = reason) }
            } else {
                finish()
            }
            return true
        }
        faced += opponent.id
        val ids = if (random.nextBoolean()) PairIds(logId, opponent.id) else PairIds(opponent.id, logId)
        // Shown straight away; observing the pair then keeps it current
        val top = observe(ids.top).first()
        val bottom = observe(ids.bottom).first()
        if (top == null || bottom == null) {
            // Deleted in the moment since it was picked: the log being ranked ends it, another opponent doesn't
            if (top?.id != logId && bottom?.id != logId) onDeleted(logId) else return nextPair(sameRound)
            return true
        }
        _uiState.update {
            it.copy(
                isLoading = false,
                top = top,
                bottom = bottom,
                round = if (sameRound) round else round + 1,
                rounds = rounds,
                picked = null,
                result = null
            )
        }
        pair.value = ids
        return true
    }

    private fun pick(pick: MatchupPick) {
        val state = _uiState.value
        val ids = pair.value ?: return
        val top = state.top ?: return
        val bottom = state.bottom ?: return
        if (state.picked != null) return
        val onTop = subjectOnTop
        // The matchup is stored with the log being ranked as A
        val subjectPicked = if (onTop) MatchupPick.TOP else MatchupPick.BOTTOM
        val outcome = when (pick) {
            MatchupPick.DRAW -> MatchupOutcome.DRAW
            subjectPicked -> MatchupOutcome.A_WINS
            else -> MatchupOutcome.B_WINS
        }
        val opponent = if (onTop) bottom else top
        check(opponent.id == if (onTop) ids.bottom else ids.top)

        // Shown as picked straight away, while it saves
        _uiState.update { it.copy(picked = pick, errorMessage = null) }
        viewModelScope.launch {
            try {
                val matchup = eloRepository.recordMatchup(logId, opponent.id, outcome, MatchupSource.CALIBRATION)
                fun scoreAndChange(before: Double, change: Double): Pair<Int, Int> {
                    val after = elo.displayScore(before + change)
                    return after to after - elo.displayScore(before)
                }
                val (subjectScore, subjectChange) = scoreAndChange(matchup.eloABefore, matchup.changeA)
                val (opponentScore, opponentChange) = scoreAndChange(matchup.eloBBefore, matchup.changeB)
                rankedAny = true
                recaps += MatchupRecap(
                    opponentName = opponent.name,
                    outcome = outcome,
                    scoreChange = subjectChange,
                    opponentScoreBefore = opponentScore - opponentChange,
                    opponentScore = opponentScore
                )
                _uiState.update {
                    it.copy(
                        result = MatchupResult(
                            topScore = if (onTop) subjectScore else opponentScore,
                            topChange = if (onTop) subjectChange else opponentChange,
                            bottomScore = if (onTop) opponentScore else subjectScore,
                            bottomChange = if (onTop) opponentChange else subjectChange
                        )
                    )
                }
                delay(RESULT_SHOWN_MS.milliseconds)
                nextPair()
            } catch (e: Exception) {
                android.util.Log.e("MatchupViewModel", "Couldn't save matchup", e)
                _uiState.update { it.copy(picked = null, errorMessage = "Couldn't save that answer. Please try again.") }
            }
        }
    }

    private suspend fun finish() {
        pair.value = null
        val log = logRepository.getLogById(logId).first()
        val score = log?.elo?.let(elo::displayScore) ?: startScore
        // Those still needing matchups; ones ranked meanwhile as opponents don't count
        val remaining = queue.count { eloRepository.matchupsNeeded(it) > 0 }
        _uiState.update {
            it.copy(
                top = null,
                bottom = null,
                picked = null,
                result = null,
                summary = MatchupSummary(
                    name = log?.restaurantName.orEmpty(),
                    startScore = startScore,
                    score = score,
                    recaps = recaps.toList(),
                    remaining = remaining
                )
            )
        }
    }

    private fun Log.toMatchupLog(images: List<LogImage>) = MatchupLog(
        id = id,
        name = restaurantName,
        date = date,
        total = total,
        partySize = partySize,
        tipPercent = tipPercent,
        review = review,
        photoPath = images.minByOrNull { it.order }?.filePath
    )

    private companion object {
        // Long enough to see both scores move
        const val RESULT_SHOWN_MS = 1_400L
    }
}
