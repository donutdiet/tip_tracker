package com.example.tiptracker.ui.features.matchup

import androidx.lifecycle.SavedStateHandle
import com.example.tiptracker.data.entity.Matchup
import com.example.tiptracker.data.entity.MatchupSource
import com.example.tiptracker.data.entity.Log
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
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class MatchupViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val elo = Elo()

    private fun log(id: Int, elo: Double = 1500.0) = Log(
        id = id, bill = 10.0, tipPercent = 20.0, total = 12.0, partySize = 1,
        restaurantName = "Log $id", review = "", rating = 7.0, date = "2026-11-01", elo = elo
    )

    private val subject = log(1)
    private val opponents = listOf(log(2), log(3), log(4))
    // Another unranked log, for ranking several
    private val second = log(5)

    private val logRepository = mockk<LogRepository> {
        every { getLogById(any()) } answers {
            val id = firstArg<Int>()
            flowOf((listOf(subject, second) + opponents).find { it.id == id })
        }
    }
    private val imageRepository = mockk<LogImageRepository> {
        every { getImages(any()) } returns flowOf(emptyList())
    }
    private val eloRepository = mockk<EloRepository> {
        coEvery { seedUnseededLogs() } returns 0
        coEvery { opponentsOnCooldown(any()) } returns emptySet()
        every { observeOnCooldown(any(), any()) } returns flowOf(false)
        every { pairCooldownDays } returns 30
        every { minLogsToCompare } returns 3
        coEvery { matchupsNeeded(any()) } returns 3
        every { quickMatchRounds } returns 2
        coEvery { rematchPair(any()) } returns null
        every { observeRematched(any()) } returns flowOf(false)
        coEvery { recordMatchup(any(), any(), any(), any()) } answers {
            Matchup(
                logAId = firstArg(), logBId = secondArg(), outcome = thirdArg(),
                eloABefore = 1500.0, eloBBefore = 1500.0, changeA = 24.0, changeB = -24.0,
                source = arg(3), createdAt = 0L
            )
        }
    }

    private val credits = MutableStateFlow<Credits>(Credits.Unlimited)
    private val creditsRepository = mockk<CreditsRepository>(relaxUnitFun = true) {
        every { credits } returns this@MatchupViewModelTest.credits
    }

    private var savedRound: QuickMatchRound? = null
    private val quickMatchRepository = mockk<QuickMatchRepository> {
        coEvery { load() } answers { savedRound }
        coEvery { save(any()) } answers { savedRound = firstArg() }
        coEvery { clear() } answers { savedRound = null }
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun opponentsInOrder(vararg logs: Log?) {
        coEvery { eloRepository.pickOpponent(1, any(), any()) } returnsMany logs.toList()
    }

    private fun viewModel(
        seed: Int,
        mode: MatchupMode = MatchupMode.Calibrate(1),
        saved: SavedStateHandle = SavedStateHandle()
    ) =
        MatchupViewModel(mode, logRepository, imageRepository, eloRepository, creditsRepository, quickMatchRepository, elo, saved, Random(seed))

    @Test
    fun `tapping the ranked log's card is a win for it, wherever it's shown`() = runTest(dispatcher) {
        // Different seeds put the ranked log on top or at the bottom
        repeat(6) { seed ->
            opponentsInOrder(opponents[0], null)
            val vm = viewModel(seed)
            runCurrent()
            val state = vm.uiState.value
            val pick = if (state.top?.id == 1) MatchupPick.TOP else MatchupPick.BOTTOM

            vm.onAction(MatchupAction.Pick(pick))
            runCurrent()

            coVerify { eloRepository.recordMatchup(1, 2, MatchupOutcome.A_WINS, MatchupSource.CALIBRATION) }
        }
    }

    @Test
    fun `tapping the other card is a loss, and too close to call is a draw`() = runTest(dispatcher) {
        opponentsInOrder(opponents[0], opponents[1], null)
        val vm = viewModel(seed = 3)
        runCurrent()
        val other = if (vm.uiState.value.top?.id == 1) MatchupPick.BOTTOM else MatchupPick.TOP
        vm.onAction(MatchupAction.Pick(other))
        advanceUntilIdle()
        coVerify { eloRepository.recordMatchup(1, 2, MatchupOutcome.B_WINS, MatchupSource.CALIBRATION) }

        vm.onAction(MatchupAction.Pick(MatchupPick.DRAW))
        advanceUntilIdle()
        coVerify { eloRepository.recordMatchup(1, 3, MatchupOutcome.DRAW, MatchupSource.CALIBRATION) }
    }

    @Test
    fun `shows each side's new score, then the next pair, then a summary`() = runTest(dispatcher) {
        opponentsInOrder(*opponents.toTypedArray())
        val vm = viewModel(seed = 1)
        runCurrent()
        assertEquals(1, vm.uiState.value.round)
        assertEquals(3, vm.uiState.value.rounds)

        vm.onAction(MatchupAction.Pick(MatchupPick.DRAW))
        runCurrent()
        val result = checkNotNull(vm.uiState.value.result)
        // One side up, the other down (by different amounts: the score curve isn't a straight line)
        assertTrue(result.topChange * result.bottomChange < 0)

        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.round)
        vm.onAction(MatchupAction.Pick(MatchupPick.TOP))
        advanceUntilIdle()
        vm.onAction(MatchupAction.Pick(MatchupPick.TOP))
        advanceUntilIdle()

        val summary = checkNotNull(vm.uiState.value.summary)
        assertEquals(
            listOf(MatchupOutcome.DRAW),
            summary.recaps.take(1).map { it.outcome }
        )
        assertEquals(3, summary.recaps.size)
        // Three rounds asked at most
        coVerify(exactly = 3) { eloRepository.pickOpponent(1, any(), any()) }
    }

    @Test
    fun `a pair compared elsewhere meanwhile is swapped for another opponent`() = runTest(dispatcher) {
        val comparedElsewhere = MutableStateFlow(false)
        every { eloRepository.observeOnCooldown(any(), any()) } answers {
            if (setOf(firstArg<Int>(), secondArg<Int>()) == setOf(1, 2)) comparedElsewhere else flowOf(false)
        }
        opponentsInOrder(opponents[0], opponents[1], null)
        val vm = viewModel(seed = 0)
        runCurrent()
        assertEquals(setOf(1, 2), setOfNotNull(vm.uiState.value.top?.id, vm.uiState.value.bottom?.id))

        comparedElsewhere.value = true
        runCurrent()

        val state = vm.uiState.value
        assertEquals(setOf(1, 3), setOfNotNull(state.top?.id, state.bottom?.id))
        assertEquals(1, state.round)
        coVerify(exactly = 0) { eloRepository.recordMatchup(any(), any(), any(), any()) }
    }

    @Test
    fun `with no one to compare with, says so instead of starting`() = runTest(dispatcher) {
        opponentsInOrder(null)
        val vm = viewModel(seed = 0)
        advanceUntilIdle()
        assertEquals(NoOpponents.TooFewLogs(3), vm.uiState.value.noOpponents)
        coVerify(exactly = 0) { eloRepository.recordMatchup(any(), any(), any(), any()) }
    }

    @Test
    fun `a second tap while saving is ignored`() = runTest(dispatcher) {
        opponentsInOrder(opponents[0], null)
        val vm = viewModel(seed = 2)
        runCurrent()
        vm.onAction(MatchupAction.Pick(MatchupPick.TOP))
        vm.onAction(MatchupAction.Pick(MatchupPick.BOTTOM))
        advanceUntilIdle()
        coVerify(exactly = 1) { eloRepository.recordMatchup(any(), any(), any(), any()) }
    }

    @Test
    fun `calibration asks only for the matchups the log still needs`() = runTest(dispatcher) {
        coEvery { eloRepository.matchupsNeeded(1) } returns 2
        opponentsInOrder(*opponents.toTypedArray())
        val vm = viewModel(seed = 1)
        runCurrent()
        assertEquals(2, vm.uiState.value.rounds)

        repeat(2) {
            vm.onAction(MatchupAction.Pick(MatchupPick.DRAW))
            advanceUntilIdle()
        }
        assertEquals(2, checkNotNull(vm.uiState.value.summary).recaps.size)
    }

    @Test
    fun `ranking several goes from one log's results to the next`() = runTest(dispatcher) {
        coEvery { eloRepository.unrankedIds() } returns listOf(1, 5)
        coEvery { eloRepository.matchupsNeeded(1) } returns 1
        opponentsInOrder(opponents[0])
        coEvery { eloRepository.pickOpponent(5, any(), any()) } returns opponents[1]
        val vm = viewModel(seed = 1, mode = MatchupMode.RankUnranked)
        runCurrent()
        assertEquals(1, vm.uiState.value.subjectId)

        vm.onAction(MatchupAction.Pick(MatchupPick.DRAW))
        advanceUntilIdle()
        assertEquals(1, checkNotNull(vm.uiState.value.summary).remaining)

        vm.onAction(MatchupAction.Next)
        runCurrent()
        assertEquals(5, vm.uiState.value.subjectId)
        assertEquals(null, vm.uiState.value.summary)
        assertEquals(1, vm.uiState.value.round)
    }

    @Test
    fun `ranking several skips a log with no one to face`() = runTest(dispatcher) {
        coEvery { eloRepository.unrankedIds() } returns listOf(5, 1)
        coEvery { eloRepository.pickOpponent(5, any(), any()) } returns null
        opponentsInOrder(opponents[0])
        val vm = viewModel(seed = 1, mode = MatchupMode.RankUnranked)
        runCurrent()
        assertEquals(1, vm.uiState.value.subjectId)
    }

    @Test
    fun `ranking several doesn't count logs ranked meanwhile as left`() = runTest(dispatcher) {
        coEvery { eloRepository.unrankedIds() } returns listOf(1, 5)
        coEvery { eloRepository.matchupsNeeded(1) } returns 1
        // 5 became ranked as 1's opponent
        coEvery { eloRepository.matchupsNeeded(5) } returns 0
        opponentsInOrder(second)
        val vm = viewModel(seed = 1, mode = MatchupMode.RankUnranked)
        runCurrent()
        vm.onAction(MatchupAction.Pick(MatchupPick.DRAW))
        advanceUntilIdle()
        assertEquals(0, checkNotNull(vm.uiState.value.summary).remaining)
    }

    @Test
    fun `ranking several with nothing rankable says so`() = runTest(dispatcher) {
        coEvery { eloRepository.unrankedIds() } returns emptyList()
        val vm = viewModel(seed = 0, mode = MatchupMode.RankUnranked)
        advanceUntilIdle()
        assertEquals(NoOpponents.NothingToRank(onCooldown = false), vm.uiState.value.noOpponents)
    }

    @Test
    fun `quick match plays its rounds, saves them as Quick match, and can keep going`() = runTest(dispatcher) {
        coEvery { eloRepository.quickMatchPair(any(), any()) } returnsMany listOf(
            subject to opponents[0],
            opponents[1] to opponents[2],
            second to opponents[0]
        )
        val vm = viewModel(seed = 1, mode = MatchupMode.QuickMatch)
        runCurrent()
        // Neither side is the log being ranked
        assertEquals(null, vm.uiState.value.subjectId)
        repeat(2) {
            vm.onAction(MatchupAction.Pick(MatchupPick.DRAW))
            advanceUntilIdle()
        }
        coVerify { eloRepository.recordMatchup(1, 2, MatchupOutcome.DRAW, MatchupSource.AUTO) }
        coVerify { eloRepository.recordMatchup(3, 4, MatchupOutcome.DRAW, MatchupSource.AUTO) }
        val summary = checkNotNull(vm.uiState.value.summary)
        assertTrue(summary.isSession)
        assertEquals(setOf("Log 1", "Log 2", "Log 3", "Log 4"), summary.moves.map { it.name }.toSet())
        assertTrue(summary.canKeepGoing)

        vm.onAction(MatchupAction.KeepGoing)
        runCurrent()
        assertEquals(null, vm.uiState.value.summary)
        assertEquals(1, vm.uiState.value.round)
    }

    @Test
    fun `quick match ends early when no pair is left, and says so with none at all`() = runTest(dispatcher) {
        coEvery { eloRepository.quickMatchPair(any(), any()) } returnsMany listOf(subject to opponents[0], null)
        val vm = viewModel(seed = 1, mode = MatchupMode.QuickMatch)
        runCurrent()
        vm.onAction(MatchupAction.Pick(MatchupPick.DRAW))
        advanceUntilIdle()
        val summary = checkNotNull(vm.uiState.value.summary)
        assertTrue(summary.exhausted)
        assertEquals(false, summary.canKeepGoing)

        coEvery { eloRepository.quickMatchPair(any(), any()) } returns null
        val none = viewModel(seed = 1, mode = MatchupMode.QuickMatch)
        advanceUntilIdle()
        assertEquals(NoOpponents.NothingToMatch(30, canRematch = false), none.uiState.value.noOpponents)
    }

    @Test
    fun `quick match costs a credit when its first pair opens, and another for each keep going`() = runTest(dispatcher) {
        coEvery { eloRepository.quickMatchPair(any(), any()) } returns (subject to opponents[0])
        val vm = viewModel(seed = 0, mode = MatchupMode.QuickMatch)
        advanceUntilIdle()
        coVerify(exactly = 1) { creditsRepository.spend() }

        // The rest of its pairs are included
        repeat(2) {
            vm.onAction(MatchupAction.Pick(MatchupPick.TOP))
            advanceUntilIdle()
        }
        assertEquals(true, vm.uiState.value.summary?.canKeepGoing)
        coVerify(exactly = 1) { creditsRepository.spend() }

        vm.onAction(MatchupAction.KeepGoing)
        advanceUntilIdle()
        coVerify(exactly = 2) { creditsRepository.spend() }
    }

    @Test
    fun `finding no pair costs nothing`() = runTest(dispatcher) {
        coEvery { eloRepository.quickMatchPair(any(), any()) } returns null
        viewModel(seed = 0, mode = MatchupMode.QuickMatch)
        advanceUntilIdle()
        coVerify(exactly = 0) { creditsRepository.spend() }
    }

    @Test
    fun `reopening quick match goes on from the same pair without another credit`() = runTest(dispatcher) {
        coEvery { eloRepository.quickMatchPair(any(), any()) } returnsMany listOf(
            subject to opponents[0], second to opponents[1], subject to opponents[2]
        )
        val closed = viewModel(seed = 0, mode = MatchupMode.QuickMatch)
        advanceUntilIdle()
        closed.onAction(MatchupAction.Pick(MatchupPick.TOP))
        advanceUntilIdle()
        assertEquals(2, closed.uiState.value.round)

        val reopened = viewModel(seed = 0, mode = MatchupMode.QuickMatch)
        advanceUntilIdle()
        val state = reopened.uiState.value
        assertEquals(setOf(5, 3), setOf(state.top?.id, state.bottom?.id))
        assertEquals(2, state.round)

        // The results still have the visits from before it was closed, and end the round
        reopened.onAction(MatchupAction.Pick(MatchupPick.TOP))
        advanceUntilIdle()
        assertEquals(4, reopened.uiState.value.summary?.moves?.size)
        assertEquals(null, savedRound)
        coVerify(exactly = 1) { creditsRepository.spend() }
    }

    @Test
    fun `a saved pair compared meanwhile is swapped for another`() = runTest(dispatcher) {
        savedRound = QuickMatchRound(answered = 1, pair = QuickMatchRound.Pair(1, 2))
        every { eloRepository.observeOnCooldown(1, 2) } returns flowOf(true)
        coEvery { eloRepository.quickMatchPair(any(), any()) } returns (second to opponents[1])
        val vm = viewModel(seed = 0, mode = MatchupMode.QuickMatch)
        advanceUntilIdle()
        assertEquals(setOf(5, 3), setOf(vm.uiState.value.top?.id, vm.uiState.value.bottom?.id))
        assertEquals(2, vm.uiState.value.round)
        coVerify(exactly = 0) { creditsRepository.spend() }
    }

    @Test
    fun `restoring the dialog after its round was finished closes it instead of starting another`() = runTest(dispatcher) {
        coEvery { eloRepository.quickMatchPair(any(), any()) } returns (subject to opponents[0])
        val saved = SavedStateHandle()
        viewModel(seed = 0, mode = MatchupMode.QuickMatch, saved = saved)
        advanceUntilIdle()
        savedRound = null

        val restored = viewModel(seed = 0, mode = MatchupMode.QuickMatch, saved = saved)
        advanceUntilIdle()
        assertTrue(restored.uiState.value.isOver)
        coVerify(exactly = 1) { creditsRepository.spend() }
    }

    @Test
    fun `ranking a log is free`() = runTest(dispatcher) {
        opponentsInOrder(opponents[0], null)
        val vm = viewModel(seed = 0)
        advanceUntilIdle()
        vm.onAction(MatchupAction.Pick(MatchupPick.TOP))
        advanceUntilIdle()
        coVerify(exactly = 0) { creditsRepository.spend() }
    }

    @Test
    fun `with every pair on cooldown, premium can go on with rematches`() = runTest(dispatcher) {
        coEvery { eloRepository.quickMatchPair(any(), any()) } returnsMany listOf(subject to opponents[0], null)
        coEvery { eloRepository.rematchPair(any()) } returns Rematch(3, 4, lastMatchedAt = 123)
        // A rematch is on cooldown by definition, which mustn't swap it for another
        every { eloRepository.observeOnCooldown(3, 4) } returns flowOf(true)
        every { eloRepository.observeOnCooldown(4, 3) } returns flowOf(true)
        val vm = viewModel(seed = 0, mode = MatchupMode.QuickMatch)
        advanceUntilIdle()
        assertEquals(null, vm.uiState.value.lastMatchedAt)
        vm.onAction(MatchupAction.Pick(MatchupPick.TOP))
        advanceUntilIdle()
        // Asked first, rather than going straight on
        assertEquals(true, vm.uiState.value.summary?.canRematch)

        vm.onAction(MatchupAction.Rematch)
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(setOf(3, 4), setOf(state.top?.id, state.bottom?.id))
        assertEquals(123L, state.lastMatchedAt)
        assertEquals(1, state.round)
    }

    @Test
    fun `free users see there are rematches but can't start them`() = runTest(dispatcher) {
        credits.value = Credits.Limited(balance = 2, nextRefill = java.time.LocalDate.of(2026, 12, 18), logCount = 5)
        coEvery { eloRepository.quickMatchPair(any(), any()) } returns null
        coEvery { eloRepository.rematchPair(any()) } returns Rematch(3, 4, lastMatchedAt = 123)
        val vm = viewModel(seed = 0, mode = MatchupMode.QuickMatch)
        advanceUntilIdle()
        val before = vm.uiState.value
        assertEquals(NoOpponents.NothingToMatch(days = 30, canRematch = true), before.noOpponents)

        vm.onAction(MatchupAction.Rematch)
        advanceUntilIdle()
        assertEquals(before, vm.uiState.value)
    }
}
