package com.example.tiptracker.ui.features.premium

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tiptracker.R
import com.example.tiptracker.data.repository.PremiumPlan
import com.example.tiptracker.data.repository.PremiumRepository
import com.example.tiptracker.ui.components.ConfirmationDialog
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.Package
import com.revenuecat.purchases.PackageType
import com.revenuecat.purchases.models.StoreTransaction
import com.revenuecat.purchases.ui.revenuecatui.CustomVariableValue
import com.revenuecat.purchases.ui.revenuecatui.Paywall
import com.revenuecat.purchases.ui.revenuecatui.PaywallListener
import com.revenuecat.purchases.ui.revenuecatui.PaywallOptions
import com.revenuecat.purchases.ui.revenuecatui.utils.Resumable
import org.koin.compose.koinInject

/**
 * RevenueCat's paywall, designed in the RevenueCat dashboard (the current offering's paywall), so
 * its layout and wording can change without an app update. It has its own Restore button. Premium
 * status updates through PremiumRepository's listener, so this only has to close.
 *
 * As a safety net it also closes as soon as premium turns on, in case the paywall's own completion
 * callback doesn't arrive (seen once in testing, not reproduced since).
 *
 * @param changingPlan for subscribers, who already have premium: stays open until they buy
 *   another plan or leave. Monthly and yearly are base plans of one Google Play subscription, so
 *   Google Play replaces one with the other; lifetime access is separate, hence the warning.
 *   The paywall's rules use the variables set here to show their current plan and only offer others.
 */
@Composable
fun PaywallRoot(
    onClose: () -> Unit,
    changingPlan: Boolean = false
) {
    val premium = koinInject<PremiumRepository>()
    // The paywall may report a purchase and then ask to be dismissed; close only once
    val closeOnce = remember {
        var closed = false
        { if (!closed) { closed = true; onClose() } }
    }
    // A lifetime purchase on hold until the user has read that their subscription goes on
    var heldPurchase by remember { mutableStateOf<Resumable?>(null) }
    fun answerHeldPurchase(buy: Boolean) {
        heldPurchase?.resume(buy)
        heldPurchase = null
    }
    // The paywall waits for an answer, also if the screen is recreated under the warning
    DisposableEffect(Unit) { onDispose { answerHeldPurchase(false) } }

    val options = remember {
        PaywallOptions.Builder(dismissRequest = { closeOnce() })
            .setCustomVariables(if (changingPlan) changePlanVariables(premium.plan.value) else emptyMap())
            .setListener(object : PaywallListener {
                override fun onPurchasePackageInitiated(rcPackage: Package, resume: Resumable) {
                    val keepsPaying = rcPackage.packageType == PackageType.LIFETIME &&
                        premium.plan.value?.renewing != null
                    if (keepsPaying) heldPurchase = resume else resume()
                }

                override fun onPurchaseCompleted(customerInfo: CustomerInfo, storeTransaction: StoreTransaction) {
                    closeOnce()
                }

                override fun onRestoreCompleted(customerInfo: CustomerInfo) {
                    // Restoring found nothing: stay, so the user can still buy
                    if (!changingPlan && customerInfo.entitlements.active.isNotEmpty()) closeOnce()
                }
            })
            .build()
    }
    val isPremium by premium.isPremium.collectAsStateWithLifecycle()
    LaunchedEffect(isPremium) {
        if (isPremium == true && !changingPlan) closeOnce()
    }
    Paywall(options)

    if (heldPurchase != null) {
        ConfirmationDialog(
            title = "Your subscription will keep renewing",
            message = "Lifetime access is a separate purchase. After buying it, cancel your " +
                "subscription in Google Play so you aren't charged again.",
            confirmText = "Continue",
            dismissText = "Go back",
            onConfirm = { answerHeldPurchase(true) },
            onDismiss = { answerHeldPurchase(false) },
            icon = R.drawable.info
        )
    }
}

/** Defined in the RevenueCat dashboard, where they default to false: the paywall for new buyers. */
private fun changePlanVariables(plan: PremiumPlan?) = mapOf(
    "changing_plan" to CustomVariableValue.Boolean(true),
    "on_monthly" to CustomVariableValue.Boolean(plan?.renewing?.period == PremiumPlan.Period.Monthly),
    "on_yearly" to CustomVariableValue.Boolean(plan?.renewing?.period == PremiumPlan.Period.Yearly)
)
