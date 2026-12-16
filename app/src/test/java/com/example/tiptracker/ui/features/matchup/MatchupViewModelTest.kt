package com.example.tiptracker.ui.features.matchup

import com.example.tiptracker.data.entity.Matchup
import com.example.tiptracker.data.entity.MatchupSource
import com.example.tiptracker.data.entity.Log
import com.example.tiptracker.data.model.MatchupOutcome
import com.example.tiptracker.data.model.Elo
import com.example.tiptracker.data.repository.CreditsRepository
import com.example.tiptracker.data.repository.EloRepository
import com.example.tiptracker.data.repository.LogImageRepository
import com.example.tiptracker.data.repository.LogRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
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
        coEvery { recordMatchup(any(), any(), any(), any()) } answers {
            Matchup(
                logAId = firstArg(), logBId = secondArg(), outcome = thirdArg(),
                eloABefore = 1500.0, eloBBefore = 1500.0, changeA = 24.0, changeB = -24.0,
                source = arg(3), createdAt = 0L
            )
        }
    }

    private val creditsRepository = mockk<CreditsRepository>(relaxUnitFun = true)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkStatic(android.util.Log::class)
    }

    private fun opponentsInOrder(vararg logs: Log?) {
        coEvery { eloRepository.pickOpponent(1, any(), any()) } returnsMany logs.toList()
    }

    private fun viewModel(seed: Int, mode: MatchupMode = MatchupMode.Calibrate(1)) =
        MatchupViewModel(mode, logRepository, imageRepository, eloRepository, creditsRepository, elo, Random(seed))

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
        assertEquals(NoOpponents.NothingToRank, vm.uiState.value.noOpponents)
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
        assertEquals(NoOpponents.NothingToMatch(30), none.uiState.value.noOpponents)
    }

    @Test
    fun `quick match costs a credit at its first answer, and another for each keep going`() = runTest(dispatcher) {
        coEvery { eloRepository.quickMatchPair(any(), any()) } returns (subject to opponents[0])
        val vm = viewModel(seed = 0, mode = MatchupMode.QuickMatch)
        advanceUntilIdle()
        coVerify(exactly = 0) { creditsRepository.spend() }

        // Both rounds together cost one
        repeat(2) {
            vm.onAction(MatchupAction.Pick(MatchupPick.TOP))
            advanceUntilIdle()
            coVerify(exactly = 1) { creditsRepository.spend() }
        }

        vm.onAction(MatchupAction.KeepGoing)
        advanceUntilIdle()
        coVerify(exactly = 1) { creditsRepository.spend() }
        vm.onAction(MatchupAction.Pick(MatchupPick.TOP))
        advanceUntilIdle()
        coVerify(exactly = 2) { creditsRepository.spend() }
    }

    @Test
    fun `an answer that couldn't be saved costs nothing`() = runTest(dispatcher) {
        mockkStatic(android.util.Log::class)
        every { android.util.Log.e(any(), any(), any()) } returns 0
        coEvery { eloRepository.quickMatchPair(any(), any()) } returns (subject to opponents[0])
        coEvery { eloRepository.recordMatchup(any(), any(), any(), any()) } throws IllegalStateException()
        val vm = viewModel(seed = 0, mode = MatchupMode.QuickMatch)
        advanceUntilIdle()
        vm.onAction(MatchupAction.Pick(MatchupPick.TOP))
        advanceUntilIdle()
        coVerify(exactly = 0) { creditsRepository.spend() }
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
}
