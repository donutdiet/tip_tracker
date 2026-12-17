package com.example.tiptracker.ui.tabs.rankings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tiptracker.data.repository.Credits
import com.example.tiptracker.data.repository.QuickMatchRepository
import com.example.tiptracker.ui.features.credits.collectCredits
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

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
    val covered = isCovered()
    var shown by remember { mutableStateOf(live) }
    // The round being played counts as unfinished, so this waits for the dialog to close too
    val unfinished by koinInject<QuickMatchRepository>().unfinished.collectAsStateWithLifecycle()
    var canResume by remember { mutableStateOf(unfinished != null) }
    var heldWhileCovered by remember { mutableStateOf(false) }
    LaunchedEffect(live, unfinished, covered) {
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
        canResume = unfinished != null
    }
    RankingsPage(
        uiState = shown,
        canResume = canResume,
        quickMatchCosts = collectCredits() is Credits.Limited,
        onLogClick = onLogClick,
        onRankUnranked = onRankUnranked,
        onOpenUnranked = onOpenUnranked,
        onQuickMatch = onQuickMatch
    )
}

// About as long as a dialog takes to close
private const val DIALOG_EXIT_MS = 250L
