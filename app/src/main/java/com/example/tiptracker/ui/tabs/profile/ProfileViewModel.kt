package com.example.tiptracker.ui.tabs.profile

import androidx.annotation.DrawableRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tiptracker.R
import com.example.tiptracker.data.entity.Log
import com.example.tiptracker.data.entity.totalPerPerson
import com.example.tiptracker.data.model.LogStats
import com.example.tiptracker.data.model.RatingCount
import com.example.tiptracker.data.repository.EloRepository
import com.example.tiptracker.data.repository.LogRepository
import com.example.tiptracker.utils.formatCurrency
import com.example.tiptracker.utils.formatScore
import com.example.tiptracker.utils.formatTipPercent
import com.example.tiptracker.utils.roundToTwoDecimals
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class Award(
    val title: String,
    val log: Log,
    val metric: String,
    @param:DrawableRes val iconRes: Int? = null
)

data class AwardsUiState(
    val highestSpendPerPerson: Log? = null,
    val mostGenerousTip: Log? = null,
    val largestPartySize: Log? = null,
    val topRated: Log? = null,
    // The highest Elo any log has reached while ranked, as a display score; none until one's ranked
    val peakElo: Log? = null,
    val peakEloScore: Int = 0,
    val lengthiestReview: Log? = null
) {
    val allAwards: List<Award> = listOfNotNull(
        highestSpendPerPerson?.let {
            Award(
                title = "Highest Spend Per Person",
                log = it,
                metric = "$${formatCurrency(it.totalPerPerson.roundToTwoDecimals())}/ea"
            )
        },
        mostGenerousTip?.let {
            Award(
                title = "Most Generous Tip",
                log = it,
                metric = "${formatTipPercent(it.tipPercent)}%"
            )
        },
        largestPartySize?.let {
            Award(
                title = "Largest Party",
                log = it,
                metric = it.partySize.toString(),
                iconRes = R.drawable.person
            )
        },
        topRated?.let {
            Award(
                title = "Top Rated",
                log = it,
                metric = it.rating.toString(),
                iconRes = R.drawable.star
            )
        },
        peakElo?.let {
            Award(
                title = "Peak Elo",
                log = it,
                metric = formatScore(peakEloScore)
            )
        },
        lengthiestReview?.let {
            Award(
                title = "Longest Review",
                log = it,
                metric = "${it.review.length} characters"
            )
        }
    )
}

data class ProfileUiState(
    val logStats: LogStats = LogStats(
        totalLogs = 0,
        avgBill = 0.0,
        avgTipPercent = 0.0,
        avgTotal = 0.0,
        avgPartySize = 1.0,
        avgRating = 5.0,
        avgTipAmount = 0.0,
        avgTotalPerPerson = 0.0
    ),
    val ratingDistribution: List<RatingCount> = emptyList(),
    val awards: AwardsUiState = AwardsUiState(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

class ProfileViewModel(
    logsRepository: LogRepository,
    eloRepository: EloRepository
) : ViewModel() {
    // The record holder, with its log
    private val peakEloFlow = combine(
        eloRepository.observePeakElo(),
        logsRepository.getAllLogs()
    ) { peak, logs ->
        peak?.let { (logId, score) -> logs.find { it.id == logId }?.let { it to score } }
    }

    private val logAwardsFlow = combine(
        logsRepository.getHighestSpendPerPersonLog(),
        logsRepository.getMostGenerousTipLog(),
        logsRepository.getLargestPartySizeLog(),
        logsRepository.getTopRatedLog(),
        logsRepository.getLongestReviewLog()
    ) { highestSpend, generousTip, largestParty, topRated, longestReview ->
        AwardsUiState(
            highestSpendPerPerson = highestSpend,
            mostGenerousTip = generousTip,
            largestPartySize = largestParty,
            topRated = topRated,
            lengthiestReview = longestReview
        )
    }

    private val awardsFlow = combine(logAwardsFlow, peakEloFlow) { awards, peak ->
        awards.copy(peakElo = peak?.first, peakEloScore = peak?.second ?: 0)
    }

    val uiState = combine(
        logsRepository.getLogStats(),
        logsRepository.getRatingDistribution(),
        awardsFlow
    ) { stats, ratingDistribution, awards ->
        ProfileUiState(
            logStats = stats,
            ratingDistribution = ratingDistribution,
            awards = awards,
            isLoading = false
        )
    }
        .catch { e ->
            emit(
                ProfileUiState(
                    isLoading = false,
                    errorMessage = "Couldn't load profile data. Please try again."
                )
            )
            android.util.Log.e("ProfileViewModel", "Error loading profile data", e)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ProfileUiState()
        )
}