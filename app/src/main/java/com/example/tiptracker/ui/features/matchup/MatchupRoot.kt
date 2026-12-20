package com.example.tiptracker.ui.features.matchup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tiptracker.data.repository.EloRepository
import com.example.tiptracker.ui.features.credits.collectCredits
import com.example.tiptracker.ui.features.premium.LocalOpenPaywall
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf

/** Ranks one log, every log not ranked yet, or a Quick match session ([mode]), in the matchup dialog. */
@Composable
fun MatchupRoot(
    mode: MatchupMode,
    onClose: () -> Unit,
    onOpenLog: (Int) -> Unit,
    // Only Quick match costs credits
    onOutOfCredits: () -> Unit = {},
    viewModel: MatchupViewModel = koinViewModel(parameters = { parametersOf(mode) })
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.isOver) { if (uiState.isOver) onClose() }
    val credits = collectCredits()
    val eloRepository = koinInject<EloRepository>()
    MatchupDialog(
        uiState = uiState,
        credits = credits,
        cooldownDays = eloRepository.pairCooldownDays,
        rematchHours = eloRepository.rematchCooldownHours,
        onPick = { viewModel.onAction(MatchupAction.Pick(it)) },
        onNext = { viewModel.onAction(MatchupAction.Next) },
        onKeepGoing = {
            if (credits.isOut) onOutOfCredits() else viewModel.onAction(MatchupAction.KeepGoing)
        },
        onRematch = { viewModel.onAction(MatchupAction.Rematch) },
        onUpgrade = LocalOpenPaywall.current,
        onClose = onClose,
        onOpenLog = onOpenLog
    )
}
