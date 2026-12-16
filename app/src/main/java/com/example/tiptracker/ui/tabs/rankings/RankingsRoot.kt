package com.example.tiptracker.ui.tabs.rankings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel

/**
 * The Rankings tab. While a matchup dialog is open over it ([isCovered]), the list stays as it
 * was; once the dialog has closed, it takes the new order, so its rows visibly slide to where the
 * answers put them rather than moving half hidden behind the dialog.
 */
@Composable
fun RankingsRoot(
    onLogClick: (Int) -> Unit,
    onRankUnranked: () -> Unit,
    onOpenUnranked: () -> Unit,
    onQuickMatch: () -> Unit,
    isCovered: () -> Boolean,
    viewModel: RankingsViewModel = koinViewModel()
) {
    val live by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onShown() }
    val covered = isCovered()
    var shown by remember { mutableStateOf(live) }
    var heldWhileCovered by remember { mutableStateOf(false) }
    LaunchedEffect(live, covered) {
        if (covered) {
            heldWhileCovered = true
            return@LaunchedEffect
        }
        if (heldWhileCovered) {
            // Let the dialog finish closing first
            delay(DIALOG_EXIT_MS)
            heldWhileCovered = false
        }
        shown = live
    }
    RankingsPage(
        uiState = shown,
        onLogClick = onLogClick,
        onRankUnranked = onRankUnranked,
        onOpenUnranked = onOpenUnranked,
        onQuickMatch = onQuickMatch
    )
}

// About as long as a dialog takes to close
private const val DIALOG_EXIT_MS = 250L
