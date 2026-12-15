package com.example.tiptracker.data.repository

import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.Purchases
import com.revenuecat.purchases.awaitCustomerInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Whether the user has premium (a subscription or lifetime access). The rest of the app reads
 * premium only through this interface, never from RevenueCat directly, so that signing in to an
 * account later changes only the implementation (see docs/monetization-plan.md, "Accounts and
 * sync").
 */
interface PremiumRepository {
    /** Null until known: RevenueCat's cached status loads moments after startup. */
    val isPremium: StateFlow<Boolean?>
}

/** The RevenueCat entitlement every premium product (monthly, yearly, lifetime) grants. */
const val PREMIUM_ENTITLEMENT_ID = "tip_tracker_pro"

/**
 * Premium from RevenueCat, which must be configured first (see TipTracker.onCreate). Uses
 * RevenueCat's anonymous app user ID. RevenueCat caches the status on the device, so it's known
 * offline too, and pushes changes (a purchase, a renewal, a refund) to the listener.
 */
class RevenueCatPremiumRepository(scope: CoroutineScope) : PremiumRepository {
    private val _isPremium = MutableStateFlow<Boolean?>(null)
    override val isPremium: StateFlow<Boolean?> = _isPremium.asStateFlow()

    init {
        val purchases = Purchases.sharedInstance
        purchases.updatedCustomerInfoListener = { info -> _isPremium.value = info.hasPremium() }
        scope.launch {
            try {
                _isPremium.value = purchases.awaitCustomerInfo().hasPremium()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Offline with nothing cached yet (e.g. a fresh install). Treated as free until
                // RevenueCat reaches its servers and the listener reports the real status.
                android.util.Log.e("PremiumRepository", "Couldn't get premium status", e)
                if (_isPremium.value == null) _isPremium.value = false
            }
        }
    }

    private fun CustomerInfo.hasPremium(): Boolean =
        entitlements[PREMIUM_ENTITLEMENT_ID]?.isActive == true
}

/** For builds without a RevenueCat key in local.properties (debug only): never premium. */
class NoBillingPremiumRepository : PremiumRepository {
    override val isPremium: StateFlow<Boolean?> = MutableStateFlow(false)
}
