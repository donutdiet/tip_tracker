package com.example.tiptracker.ui.features.matchup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

/** Ranks one log, or every log not ranked yet ([mode]), in the matchup dialog. */
@Composable
fun MatchupRoot(
    mode: MatchupMode,
    onClose: () -> Unit,
    onOpenLog: (Int) -> Unit,
    viewModel: MatchupViewModel = koinViewModel(parameters = { parametersOf(mode) })
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    MatchupDialog(
        uiState = uiState,
        onPick = { viewModel.onAction(MatchupAction.Pick(it)) },
        onNext = { viewModel.onAction(MatchupAction.Next) },
        onClose = onClose,
        onOpenLog = onOpenLog
    )
}
