package com.example.tiptracker.data.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Whether the billed Google features (search and "Show address") can be used. The map always
 * opens, but its pins only come from Google picks, so it stops growing when this locks.
 */
sealed interface GoogleAccess {
    /** Premium status or the trial count hasn't loaded yet. Locked until it has. */
    data object Loading : GoogleAccess

    data object Premium : GoogleAccess

    /** Free, with trial picks left. */
    data class Trial(val picksUsed: Int) : GoogleAccess {
        val picksLeft: Int get() = TRIAL_GOOGLE_PICKS - picksUsed
    }

    /** Free, with the trial used up. */
    data object Locked : GoogleAccess

    val canUseGoogle: Boolean get() = this is Premium || this is Trial
}

/** Premium and the trial together decide [GoogleAccess]. */
class GoogleAccessRepository(
    premiumRepository: PremiumRepository,
    trialRepository: TrialRepository,
    scope: CoroutineScope
) {
    val access: StateFlow<GoogleAccess> = combine(
        premiumRepository.isPremium,
        trialRepository.googlePicksUsed
    ) { isPremium, picksUsed ->
        when {
            isPremium == true -> GoogleAccess.Premium
            isPremium == null || picksUsed == null -> GoogleAccess.Loading
            picksUsed < TRIAL_GOOGLE_PICKS -> GoogleAccess.Trial(picksUsed)
            else -> GoogleAccess.Locked
        }
    }.stateIn(scope, SharingStarted.Eagerly, GoogleAccess.Loading)

    val canUseGoogle: Boolean get() = access.value.canUseGoogle
}
