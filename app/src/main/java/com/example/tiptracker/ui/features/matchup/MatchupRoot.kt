package com.example.tiptracker.ui.features.matchup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tiptracker.ui.features.credits.collectCredits
import org.koin.androidx.compose.koinViewModel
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
    val credits = collectCredits()
    MatchupDialog(
        uiState = uiState,
        credits = credits,
        onPick = { viewModel.onAction(MatchupAction.Pick(it)) },
        onNext = { viewModel.onAction(MatchupAction.Next) },
        onKeepGoing = {
            if (credits.isOut) onOutOfCredits() else viewModel.onAction(MatchupAction.KeepGoing)
        },
        onClose = onClose,
        onOpenLog = onOpenLog
    )
}
