package com.example.tiptracker.data.repository

import com.revenuecat.purchases.CacheFetchPolicy
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.Purchases
import com.revenuecat.purchases.SubscriptionInfo
import com.revenuecat.purchases.awaitCustomerInfo
import com.revenuecat.purchases.awaitRestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * Whether the user has premium (a subscription or lifetime access). The rest of the app reads
 * premium only through this interface, never from RevenueCat directly, so that signing in to an
 * account later changes only the implementation (see docs/monetization-plan.md, "Accounts and
 * sync").
 */
interface PremiumRepository {
    /** Null until known: RevenueCat's cached status loads moments after startup. */
    val isPremium: StateFlow<Boolean?>

    /** What premium comes from, for changing plans. Null until known. */
    val plan: StateFlow<PremiumPlan?>

    /** Asks for the latest status, for changes made in Google Play. Keeps the last one offline. */
    suspend fun refresh()

    /** Finds what this Google account has bought, e.g. on another phone. Throws if it can't. */
    suspend fun restorePurchases()
}

/**
 * What premium comes from. Someone can have both lifetime access and a subscription: buying
 * lifetime doesn't cancel it.
 *
 * @param ends when premium runs out or renews; null for lifetime.
 * @param subscription the active one, preferring one that will renew.
 */
data class PremiumPlan(
    val isLifetime: Boolean,
    val ends: Instant? = null,
    val subscription: Subscription? = null
) {
    /** The subscription, if it can still charge the user. */
    val renewing: Subscription? get() = subscription?.takeIf { it.status != Status.Cancelled }

    /** @param lastCharge the price paid, formatted with its currency. */
    data class Subscription(
        val period: Period,
        val status: Status,
        val lastCharge: String?,
        val manageUrl: String?
    )

    enum class Period { Monthly, Yearly, Other }

    /** PaymentProblem: Google Play couldn't charge them, and keeps trying for a while. */
    enum class Status { Renewing, Cancelled, PaymentProblem }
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
    private val _plan = MutableStateFlow<PremiumPlan?>(null)
    override val plan: StateFlow<PremiumPlan?> = _plan.asStateFlow()

    init {
        val purchases = Purchases.sharedInstance
        purchases.updatedCustomerInfoListener = { info -> update(info) }
        scope.launch {
            try {
                update(purchases.awaitCustomerInfo())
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

    override suspend fun refresh() {
        try {
            update(Purchases.sharedInstance.awaitCustomerInfo(CacheFetchPolicy.FETCH_CURRENT))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("PremiumRepository", "Couldn't refresh premium status", e)
        }
    }

    override suspend fun restorePurchases() = update(Purchases.sharedInstance.awaitRestore())

    private fun update(info: CustomerInfo) {
        val entitlement = info.entitlements[PREMIUM_ENTITLEMENT_ID]?.takeIf { it.isActive }
        _plan.value = PremiumPlan(
            // Only lifetime access never expires
            isLifetime = entitlement != null && entitlement.expirationDate == null,
            ends = entitlement?.expirationDate?.toInstant(),
            subscription = info.subscriptionsByProductIdentifier.values
                .filter { it.isActive }
                .maxWithOrNull(compareBy({ statusOf(it) != PremiumPlan.Status.Cancelled }, { it.purchaseDate }))
                ?.let {
                    PremiumPlan.Subscription(
                        // Google Play names the plan separately; RevenueCat's Test Store only has the product
                        period = periodOf(it.productPlanIdentifier ?: it.productIdentifier),
                        status = statusOf(it),
                        lastCharge = it.price?.takeIf { price -> price.amountMicros > 0 }?.formatted,
                        manageUrl = it.managementURL?.toString()
                    )
                }
        )
        _isPremium.value = entitlement != null
    }

    private fun statusOf(subscription: SubscriptionInfo) = when {
        subscription.willRenew -> PremiumPlan.Status.Renewing
        subscription.billingIssuesDetectedAt != null && subscription.unsubscribeDetectedAt == null ->
            PremiumPlan.Status.PaymentProblem
        else -> PremiumPlan.Status.Cancelled
    }

    private fun periodOf(planId: String) = when (planId) {
        "monthly" -> PremiumPlan.Period.Monthly
        "yearly" -> PremiumPlan.Period.Yearly
        else -> PremiumPlan.Period.Other
    }
}

/** For builds without a RevenueCat key in local.properties (debug only): never premium. */
class NoBillingPremiumRepository : PremiumRepository {
    override val isPremium: StateFlow<Boolean?> = MutableStateFlow(false)
    override val plan: StateFlow<PremiumPlan?> = MutableStateFlow(null)
    override suspend fun refresh() = Unit
    override suspend fun restorePurchases() = Unit
}
