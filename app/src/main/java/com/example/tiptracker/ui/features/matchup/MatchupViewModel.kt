package com.example.tiptracker.ui.features.matchup

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tiptracker.data.entity.MatchupSource
import com.example.tiptracker.data.entity.Log
import com.example.tiptracker.data.entity.LogImage
import com.example.tiptracker.data.model.MatchupOutcome
import com.example.tiptracker.data.model.Elo
import com.example.tiptracker.data.model.Rematch
import com.example.tiptracker.data.repository.Credits
import com.example.tiptracker.data.repository.CreditsRepository
import com.example.tiptracker.data.repository.EloRepository
import com.example.tiptracker.data.repository.LogImageRepository
import com.example.tiptracker.data.repository.LogRepository
import com.example.tiptracker.data.repository.QuickMatchRepository
import com.example.tiptracker.data.repository.QuickMatchRound
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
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
import kotlinx.coroutines.withContext
import kotlin.math.abs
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
 * [remaining] is how many are left after it. For a Quick match session ([isSession]), instead
 * every visit it moved ([moves], biggest moves first), whether another round of matchups can
 * follow. Either kind is [exhausted] if it ended early for want of pairs off cooldown; for a
 * session, [canRematch] is then whether premium users can go on with rematches.
 */
data class MatchupSummary(
    val name: String = "",
    val startScore: Int = 0,
    val score: Int = 0,
    val recaps: List<MatchupRecap> = emptyList(),
    val remaining: Int = 0,
    val isSession: Boolean = false,
    val moves: List<VisitMove> = emptyList(),
    val canKeepGoing: Boolean = false,
    val exhausted: Boolean = false,
    val canRematch: Boolean = false
) {
    val change: Int get() = score - startScore
}

/** How one visit's Elo score moved over a Quick match session. */
data class VisitMove(val name: String, val before: Int, val after: Int) {
    val change: Int get() = after - before
}

data class MatchupUiState(
    val isLoading: Boolean = true,
    // The log being ranked
    val subjectId: Int? = null,
    // Opened from the log's own page, so its card says "This log" rather than linking to it
    val fromLogPage: Boolean = false,
    // The pair being compared, kept up to date if either log is edited meanwhile. Which one is
    // the log being ranked varies, so position isn't a cue.
    val top: MatchupLog? = null,
    val bottom: MatchupLog? = null,
    val round: Int = 0,
    val rounds: Int = 0,
    // For a rematch, when the pair was last compared (epoch millis)
    val lastMatchedAt: Long? = null,
    // The user's answer for the current pair, then once saved, its result
    val picked: MatchupPick? = null,
    val result: MatchupResult? = null,
    // Set when all the matchups are over
    val summary: MatchupSummary? = null,
    // Set when there's no log to compare with from the start
    val noOpponents: NoOpponents? = null,
    // Nothing left to show: the dialog closes
    val isOver: Boolean = false,
    val errorMessage: String? = null
)

sealed interface NoOpponents {
    data class AllMatchedUpRecently(val days: Int) : NoOpponents

    data class TooFewLogs(val minLogs: Int) : NoOpponents

    /**
     * Ranking every unranked log, none could be ranked: there are none, or those left have been
     * matched with every other log too recently ([onCooldown]).
     */
    data class NothingToRank(val onCooldown: Boolean) : NoOpponents

    /**
     * Quick match found no pair: every pair was matched within the last [days] days.
     * [canRematch] is whether premium users can go on with rematches.
     */
    data class NothingToMatch(val days: Int, val canRematch: Boolean) : NoOpponents
}

/**
 * What the matchup dialog does: rank one log, rank every log not ranked yet one after another, or
 * a Quick match session where it picks both sides.
 */
sealed interface MatchupMode {
    data class Calibrate(val logId: Int) : MatchupMode

    data object RankUnranked : MatchupMode

    data object QuickMatch : MatchupMode
}

sealed interface MatchupAction {
    data class Pick(val pick: MatchupPick) : MatchupAction

    /** From a log's results, on to the next log not ranked yet. */
    data object Next : MatchupAction

    /** From a Quick match session's results, another round of matchups. */
    data object KeepGoing : MatchupAction

    /** With every pair on cooldown, go on with rematches; premium only. */
    data object Rematch : MatchupAction
}

/**
 * Calibration: compares a log with others close to it in Elo, one pair at a time, for as many
 * matchups as it still needs to be ranked. Ranking every unranked log does the same for each in
 * turn. Quick match picks both sides of each pair, a few at a time. Each answer is saved as it's
 * given, so leaving partway keeps it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MatchupViewModel(
    private val mode: MatchupMode,
    private val logRepository: LogRepository,
    private val imageRepository: LogImageRepository,
    private val eloRepository: EloRepository,
    private val creditsRepository: CreditsRepository,
    private val quickMatchRepository: QuickMatchRepository,
    private val elo: Elo,
    private val savedStateHandle: SavedStateHandle,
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
    // Ranking several: one was skipped because its opponents are all on cooldown
    private var skippedOnCooldown = false
    private var startScore = 0
    private val faced = mutableSetOf<Int>()
    private val recaps = mutableListOf<MatchupRecap>()
    // Quick match: the logs in this session so far, and how each one's score moved
    private val inSession = mutableSetOf<Int>()
    private val moves = LinkedHashMap<Int, VisitMove>()
    // Whether the current few matchups have cost their credit yet
    private var creditSpent = false
    // Whether the user chose to go on with rematches
    private var rematching = false
    private val quickMatch get() = mode == MatchupMode.QuickMatch

    // The pair on screen as (top, bottom) log ids; observed so edits made from a visit's page
    // (opened via Details) show on return, and so a pair compared elsewhere meanwhile (say,
    // ranking the same log again from its page) isn't compared twice
    private data class PairIds(val top: Int, val bottom: Int, val rematch: Rematch? = null)
    private val pair = MutableStateFlow<PairIds?>(null)
    private val subjectOnTop get() = pair.value?.top == logId
    private data class ObservedPair(val ids: PairIds, val top: MatchupLog?, val bottom: MatchupLog?, val compared: Boolean)

    init {
        viewModelScope.launch {
            try {
                eloRepository.seedUnseededLogs()
                when (mode) {
                    is MatchupMode.Calibrate -> queue += mode.logId
                    MatchupMode.RankUnranked -> queue += eloRepository.unrankedIds()
                    MatchupMode.QuickMatch -> return@launch openQuickMatch()
                }
                startNextLog()
            } catch (e: Exception) {
                android.util.Log.e("MatchupViewModel", "Couldn't start comparing ($mode)", e)
                _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't start comparing. Please try again.") }
            }
        }

        viewModelScope.launch {
            pair.filterNotNull()
                .flatMapLatest { ids ->
                    combine(
                        observe(ids.top),
                        observe(ids.bottom),
                        // A rematch is on cooldown already; only a newer matchup counts
                        ids.rematch?.let(eloRepository::observeRematched)
                            ?: eloRepository.observeOnCooldown(ids.top, ids.bottom)
                    ) { top, bottom, compared -> ObservedPair(ids, top, bottom, compared) }
                }
                .collect { (ids, top, bottom, compared) ->
                    if (pair.value != ids) return@collect
                    if (top == null || bottom == null) {
                        onDeleted(if (top == null) ids.top else ids.bottom)
                    } else if (compared && _uiState.value.picked == null) {
                        // Answered elsewhere: another pair takes its place, as for a deleted log
                        nextPair(sameRound = true)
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
            MatchupAction.KeepGoing -> if (_uiState.value.summary?.canKeepGoing == true) {
                viewModelScope.launch { startQuickRounds() }
            }
            MatchupAction.Rematch -> if (canStartRematches()) {
                rematching = true
                viewModelScope.launch { startQuickRounds() }
            }
        }
    }

    private fun canStartRematches(): Boolean {
        val offered = with(_uiState.value) {
            summary?.canRematch == true || (noOpponents as? NoOpponents.NothingToMatch)?.canRematch == true
        }
        return offered && creditsRepository.credits.value == Credits.Unlimited
    }

    // Goes on with a round closed partway, or starts a new one
    private suspend fun openQuickMatch() {
        val reopened = savedStateHandle[OPENED] ?: false
        savedStateHandle[OPENED] = true
        val unfinished = quickMatchRepository.load()?.takeIf { it.answered < eloRepository.quickMatchRounds }
        when {
            unfinished != null -> resumeRound(unfinished)
            // Android closed the app in the background with this round's results open. Starting
            // another would cost a credit nobody asked to spend.
            reopened -> _uiState.update { it.copy(isOver = true) }
            else -> startQuickRounds()
        }
    }

    private suspend fun resumeRound(saved: QuickMatchRound) {
        rounds = eloRepository.quickMatchRounds
        creditSpent = true
        rematching = saved.rematching
        saved.moves.forEach {
            moves[it.logId] = VisitMove(it.name, it.before, it.after)
            inSession += it.logId
        }
        _uiState.value = MatchupUiState(round = saved.answered)
        val unanswered = saved.pair?.takeUnless { isCompared(it) }
        if (unanswered == null) {
            nextPair()
            return
        }
        logId = unanswered.logAId
        inSession += unanswered.logAId
        inSession += unanswered.logBId
        val rematch = unanswered.rematchOf?.let { Rematch(unanswered.logAId, unanswered.logBId, it) }
        showPair(unanswered.logBId, sameRound = false, rematch)
    }

    // Whether a saved pair was compared after all, e.g. while ranking a log
    private suspend fun isCompared(pair: QuickMatchRound.Pair): Boolean {
        val rematchOf = pair.rematchOf ?: return eloRepository.observeOnCooldown(pair.logAId, pair.logBId).first()
        return eloRepository.observeRematched(Rematch(pair.logAId, pair.logBId, rematchOf)).first()
    }

    // Keeps the round to go on with if it's closed; [pair] is the one on screen
    private suspend fun saveRound(answered: Int, pair: QuickMatchRound.Pair? = null) {
        quickMatchRepository.save(
            QuickMatchRound(
                answered = answered,
                pair = pair,
                rematching = rematching,
                moves = moves.map { (id, move) -> QuickMatchRound.Move(id, move.name, move.before, move.after) }
            )
        )
    }

    // A round of Quick match: the next few pairs, its results adding to the session's
    private suspend fun startQuickRounds() {
        rounds = eloRepository.quickMatchRounds
        creditSpent = false
        pair.value = null
        _uiState.value = MatchupUiState()
        nextPair()
    }

    // Starts on the next log in the queue that still needs matchups. Ranking every unranked
    // log skips any ranked meanwhile (as another's opponent), deleted, or with no one to face.
    private suspend fun startNextLog() {
        while (true) {
            val id = queue.removeFirstOrNull()
            if (id == null) {
                _uiState.update {
                    MatchupUiState(isLoading = false, noOpponents = NoOpponents.NothingToRank(skippedOnCooldown).takeIf { !rankedAny })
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
            _uiState.value = MatchupUiState(subjectId = id, fromLogPage = mode is MatchupMode.Calibrate)
            if (nextPair()) return
            if (eloRepository.opponentsOnCooldown(id).isNotEmpty()) skippedOnCooldown = true
        }
    }

    private fun observe(id: Int): Flow<MatchupLog?> =
        combine(logRepository.getLogById(id), imageRepository.getImages(id)) { log, images -> log?.toMatchupLog(images) }

    // A log in the pair was deleted from its page meanwhile: another opponent takes its place.
    // If it was the log being ranked, ranking several moves on; ranking one has nothing left.
    private suspend fun onDeleted(deletedId: Int) {
        if (quickMatch) {
            // Either side: another pair takes its place
            if (_uiState.value.picked == null) nextPair(sameRound = true)
            return
        }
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
        if (quickMatch) return nextQuickPair(sameRound)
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
                finish(exhausted = round < rounds)
            }
            return true
        }
        faced += opponent.id
        return showPair(opponent.id, sameRound)
    }

    // Quick match: the next pair the repository picks (a rematch if there's no other and the user
    // chose to go on with them), or the results once the rounds are done or no pair is left
    private suspend fun nextQuickPair(sameRound: Boolean): Boolean {
        val round = _uiState.value.round
        val wanted = sameRound || round < rounds
        val next = if (wanted) eloRepository.quickMatchPair(exclude = inSession, random = random) else null
        if (next == null) {
            val rematch = if (wanted) eloRepository.rematchPair(exclude = inSession) else null
            // Unless premium has ended since
            if (rematch != null && rematching && creditsRepository.credits.value !is Credits.Limited) {
                logId = rematch.logAId
                inSession += rematch.logAId
                inSession += rematch.logBId
                return showPair(rematch.logBId, sameRound, rematch)
            }
            quickMatchRepository.clear()
            if (round == 0 && moves.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        noOpponents = NoOpponents.NothingToMatch(eloRepository.pairCooldownDays, canRematch = rematch != null)
                    )
                }
            } else {
                finish(exhausted = wanted, canRematch = rematch != null)
            }
            return true
        }
        val (first, opponent) = next
        logId = first.id
        inSession += first.id
        inSession += opponent.id
        return showPair(opponent.id, sameRound)
    }

    // Shows [logId] against [opponentId], in random order so position isn't a cue
    private suspend fun showPair(opponentId: Int, sameRound: Boolean, rematch: Rematch? = null): Boolean {
        val round = _uiState.value.round
        val ids = if (random.nextBoolean()) PairIds(logId, opponentId, rematch) else PairIds(opponentId, logId, rematch)
        // Shown straight away; observing the pair then keeps it current
        val top = observe(ids.top).first()
        val bottom = observe(ids.bottom).first()
        if (top == null || bottom == null) {
            // Deleted in the moment since it was picked: the log being ranked ends it, another opponent doesn't
            if (!quickMatch && top?.id != logId && bottom?.id != logId) onDeleted(logId) else return nextPair(sameRound)
            return true
        }
        _uiState.update {
            it.copy(
                isLoading = false,
                top = top,
                bottom = bottom,
                round = if (sameRound) round else round + 1,
                rounds = rounds,
                lastMatchedAt = rematch?.lastMatchedAt,
                picked = null,
                result = null
            )
        }
        pair.value = ids
        // Closing the dialog right away doesn't stop these
        if (quickMatch) withContext(NonCancellable) {
            saveRound(
                answered = _uiState.value.round - 1,
                pair = QuickMatchRound.Pair(logId, opponentId, rematch?.lastMatchedAt)
            )
            // Seeing the first pair costs the credit; closing and reopening shows the same pair,
            // so there's no looking for a certain log
            if (!creditSpent) {
                creditSpent = true
                creditsRepository.spend()
            }
        }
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
                val source = if (quickMatch) MatchupSource.AUTO else MatchupSource.CALIBRATION
                val matchup = eloRepository.recordMatchup(logId, opponent.id, outcome, source)
                fun scoreAndChange(before: Double, change: Double): Pair<Int, Int> {
                    val after = elo.displayScore(before + change)
                    return after to after - elo.displayScore(before)
                }
                val (subjectScore, subjectChange) = scoreAndChange(matchup.eloABefore, matchup.changeA)
                val (opponentScore, opponentChange) = scoreAndChange(matchup.eloBBefore, matchup.changeB)
                rankedAny = true
                val subject = if (onTop) top else bottom
                addMove(subject.id, subject.name, subjectScore - subjectChange, subjectScore)
                addMove(opponent.id, opponent.name, opponentScore - opponentChange, opponentScore)
                if (quickMatch) {
                    if (state.round < rounds) saveRound(answered = state.round) else quickMatchRepository.clear()
                }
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

    // Over a session a visit keeps its score from before its first matchup, and takes its latest
    private fun addMove(id: Int, name: String, before: Int, after: Int) {
        moves[id] = moves[id]?.copy(name = name, after = after) ?: VisitMove(name, before, after)
    }

    private suspend fun finish(exhausted: Boolean = false, canRematch: Boolean = false) {
        pair.value = null
        if (quickMatch) {
            _uiState.update {
                it.copy(
                    top = null,
                    bottom = null,
                    picked = null,
                    result = null,
                    summary = MatchupSummary(
                        isSession = true,
                        moves = moves.values.sortedByDescending { move -> abs(move.change) },
                        canKeepGoing = !exhausted,
                        exhausted = exhausted,
                        canRematch = canRematch
                    )
                )
            }
            return
        }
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
                    remaining = remaining,
                    exhausted = exhausted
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
        const val OPENED = "opened"
        const val RESULT_SHOWN_MS = 1_400L
    }
}
