package com.example.tiptracker.ui.features.matchuphistory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tiptracker.data.model.EloRecord
import com.example.tiptracker.data.model.MatchupHistoryEntry
import com.example.tiptracker.data.repository.EloRepository
import com.example.tiptracker.data.repository.LogRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class MatchupHistoryUiState(
    val isLoading: Boolean = true,
    // The log whose matchups these are
    val name: String = "",
    val score: Int? = null,
    val record: EloRecord = EloRecord(),
    // Newest first
    val entries: List<MatchupHistoryEntry> = emptyList(),
    val errorMessage: String? = null
)

/** A log's matchups, kept current as matchups are added and opponents renamed or deleted. */
class MatchupHistoryViewModel(
    logId: Int,
    logRepository: LogRepository,
    eloRepository: EloRepository
) : ViewModel() {

    val uiState: StateFlow<MatchupHistoryUiState> = combine(
        logRepository.getLogById(logId),
        eloRepository.observeRecord(logId),
        eloRepository.observeHistory(logId)
    ) { log, record, entries ->
        MatchupHistoryUiState(
            isLoading = false,
            name = log?.restaurantName.orEmpty(),
            score = log?.elo?.let(eloRepository::displayScore),
            record = record,
            entries = entries,
            errorMessage = if (log == null) "This log was deleted." else null
        )
    }
        .catch { e ->
            android.util.Log.e("MatchupHistoryViewModel", "Error loading matchups for log $logId", e)
            emit(MatchupHistoryUiState(isLoading = false, errorMessage = "Couldn't load matchups."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MatchupHistoryUiState())
}
