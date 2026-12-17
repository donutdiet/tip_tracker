package com.example.tiptracker.ui.features.premium

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tiptracker.data.repository.PremiumPlan
import com.example.tiptracker.data.repository.PremiumRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PlanState(
    // Null until known
    val isPremium: Boolean? = null,
    val plan: PremiumPlan? = null,
    val isRestoring: Boolean = false
)

class PlanViewModel(private val premiumRepository: PremiumRepository) : ViewModel() {
    private val isRestoring = MutableStateFlow(false)

    val uiState = combine(
        premiumRepository.isPremium,
        premiumRepository.plan,
        isRestoring,
        ::PlanState
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlanState(premiumRepository.isPremium.value, premiumRepository.plan.value)
    )

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    /** Picks up changes made in Google Play, like cancelling. */
    fun refresh() {
        viewModelScope.launch { premiumRepository.refresh() }
    }

    fun restore() {
        if (isRestoring.value) return
        isRestoring.value = true
        viewModelScope.launch {
            try {
                premiumRepository.restorePurchases()
                _messages.send("Your purchases are up to date.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("PlanViewModel", "Couldn't restore purchases", e)
                _messages.send("Couldn't restore purchases. Check your connection and try again.")
            } finally {
                isRestoring.value = false
            }
        }
    }
}
