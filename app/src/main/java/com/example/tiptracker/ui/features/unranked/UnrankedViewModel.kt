package com.example.tiptracker.ui.features.unranked

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tiptracker.data.model.UnrankedVisit
import com.example.tiptracker.data.repository.EloRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class UnrankedUiState(
    val isLoading: Boolean = true,
    // Newest visit first, the order Rank all goes through them
    val visits: List<UnrankedVisit> = emptyList(),
    // How many matchups make a log ranked
    val matchupsToRank: Int = 0,
    val errorMessage: String? = null
)

/** The logs not ranked yet and how far along each is, kept current as they get ranked. */
class UnrankedViewModel(eloRepository: EloRepository) : ViewModel() {

    val uiState: StateFlow<UnrankedUiState> = eloRepository.observeRankingsList()
        .map { UnrankedUiState(isLoading = false, visits = it.unranked, matchupsToRank = it.matchupsToRank) }
        .catch { e ->
            android.util.Log.e("UnrankedViewModel", "Error loading unranked logs", e)
            emit(UnrankedUiState(isLoading = false, errorMessage = "Couldn't load unranked logs."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UnrankedUiState())
}
