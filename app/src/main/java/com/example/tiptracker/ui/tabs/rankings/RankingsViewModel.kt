package com.example.tiptracker.ui.tabs.rankings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tiptracker.data.model.RankedVisit
import com.example.tiptracker.data.model.UnrankedVisit
import com.example.tiptracker.data.repository.CreditsRepository
import com.example.tiptracker.data.repository.EloRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RankingsUiState(
    val isLoading: Boolean = true,
    // Ranking needs a few logs (minLogsToCompare); until then, how many more
    val logsNeeded: Int = 0,
    val minLogsToCompare: Int = 0,
    val ranked: List<RankedVisit> = emptyList(),
    val unranked: List<UnrankedVisit> = emptyList(),
    // How many matchups make a log ranked
    val matchupsToRank: Int = 0,
    // Scores shift with each new rating until the user has settlingLogs logs; how many more
    val logsToSettle: Int = 0,
    val settlingLogs: Int = 0,
    val errorMessage: String? = null
)

/** The Rankings tab: ranked visits by Elo score with their weekly trend, then those not ranked yet. */
class RankingsViewModel(
    eloRepository: EloRepository,
    private val creditsRepository: CreditsRepository
) : ViewModel() {

    val uiState: StateFlow<RankingsUiState> = combine(
        eloRepository.observeRankingsList(),
        eloRepository.observeLogsNeededToCompare(),
        eloRepository.observeLogsToSettle()
    ) { list, logsNeeded, logsToSettle ->
        RankingsUiState(
            isLoading = false,
            logsNeeded = logsNeeded,
            minLogsToCompare = eloRepository.minLogsToCompare,
            ranked = list.ranked,
            unranked = list.unranked,
            matchupsToRank = list.matchupsToRank,
            logsToSettle = logsToSettle,
            settlingLogs = eloRepository.settlingLogs
        )
    }
        .catch { e ->
            android.util.Log.e("RankingsViewModel", "Error loading rankings", e)
            emit(RankingsUiState(isLoading = false, errorMessage = "Couldn't load rankings."))
        }
        // Collected afresh when the tab is shown again, which also moves the trend's cutoff on
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RankingsUiState())

    /** The tab is on screen: adds a credit refill that came due while the app stayed open. */
    fun onShown() {
        viewModelScope.launch { creditsRepository.refresh() }
    }
}
