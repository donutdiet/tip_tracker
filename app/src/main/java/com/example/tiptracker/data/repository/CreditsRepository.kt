package com.example.tiptracker.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.example.tiptracker.data.SettingsKeys
import com.example.tiptracker.data.model.CreditBalance
import com.example.tiptracker.data.model.creditCap
import com.example.tiptracker.data.model.weeklyCredits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** What the user can spend on Quick match. */
sealed interface Credits {
    /** A free user with nothing left to spend. */
    val isOut: Boolean get() = this is Limited && balance == 0

    /** Premium status or the balance hasn't loaded yet. */
    data object Loading : Credits

    /** Premium: nothing is counted. */
    data object Unlimited : Credits

    /** [weekly] and [cap] follow from [logCount], the number of logs now. */
    data class Limited(val balance: Int, val nextRefill: LocalDate, val logCount: Int) : Credits {
        val weekly: Int get() = weeklyCredits(logCount)
        val cap: Int get() = creditCap(logCount)
    }
}

/**
 * Free users' weekly credits (see docs/monetization-plan.md, "Ranking credits"). Nothing runs in
 * the background: refills that have come due are added when premium status loads at startup, on
 * [refresh], and before spending.
 */
class CreditsRepository(
    private val dataStore: DataStore<Preferences>,
    private val logRepository: LogRepository,
    private val premiumRepository: PremiumRepository,
    scope: CoroutineScope,
    private val today: () -> LocalDate = LocalDate::now
) {
    val credits: StateFlow<Credits> = combine(
        premiumRepository.isPremium,
        dataStore.data,
        logRepository.observeLogCount()
    ) { isPremium, prefs, logCount ->
        val balance = prefs.creditBalance()
        when {
            isPremium == true -> Credits.Unlimited
            isPremium == null || balance == null -> Credits.Loading
            else -> Credits.Limited(balance.credits, balance.nextRefill, logCount)
        }
    }.stateIn(scope, SharingStarted.Eagerly, Credits.Loading)

    init {
        // At startup, and whenever premium starts or ends
        scope.launch { premiumRepository.isPremium.collect { refresh() } }
    }

    /**
     * Adds any refills that have come due, or gives a free user without a balance their first
     * one. While the user is premium there's no balance, so if premium ends they start over with
     * one week's credits.
     */
    suspend fun refresh() = update { it }

    /**
     * Takes one credit, for any feature that costs one. Never charges premium users, or anyone
     * before their premium status is known, and never goes below 0: check [credits] before
     * starting something that costs a credit.
     */
    suspend fun spend() = update { it.copy(credits = (it.credits - 1).coerceAtLeast(0)) }

    // Brings the balance up to date, then applies [change]. A failure is only logged: it
    // shouldn't get in the way of ranking.
    private suspend fun update(change: (CreditBalance) -> CreditBalance) {
        try {
            when (premiumRepository.isPremium.value) {
                null -> Unit
                true -> dataStore.edit { prefs ->
                    prefs.remove(SettingsKeys.CREDIT_BALANCE)
                    prefs.remove(SettingsKeys.CREDITS_REFILLED_ON)
                }
                false -> {
                    val logCount = logRepository.getLogCount()
                    dataStore.edit { prefs ->
                        val current = prefs.creditBalance()?.refilled(today(), logCount)
                            ?: CreditBalance.starting(today(), logCount)
                        prefs.setCreditBalance(change(current))
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("CreditsRepository", "Couldn't update credits", e)
        }
    }

    private fun Preferences.creditBalance(): CreditBalance? {
        val credits = this[SettingsKeys.CREDIT_BALANCE] ?: return null
        val refilledOn = this[SettingsKeys.CREDITS_REFILLED_ON] ?: return null
        return CreditBalance(credits, LocalDate.ofEpochDay(refilledOn))
    }

    private fun MutablePreferences.setCreditBalance(balance: CreditBalance) {
        this[SettingsKeys.CREDIT_BALANCE] = balance.credits
        this[SettingsKeys.CREDITS_REFILLED_ON] = balance.refilledOn.toEpochDay()
    }
}
