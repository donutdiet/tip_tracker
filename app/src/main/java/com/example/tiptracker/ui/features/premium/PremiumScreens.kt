package com.example.tiptracker.ui.features.premium

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.models.StoreTransaction
import com.revenuecat.purchases.ui.revenuecatui.Paywall
import com.revenuecat.purchases.ui.revenuecatui.PaywallListener
import com.revenuecat.purchases.ui.revenuecatui.PaywallOptions
import com.revenuecat.purchases.ui.revenuecatui.customercenter.CustomerCenter

/**
 * RevenueCat's paywall, designed in the RevenueCat dashboard (the current offering's paywall), so
 * its layout and wording can change without an app update. It has its own Restore button. Premium
 * status updates through PremiumRepository's listener, so this only has to close.
 */
@Composable
fun PaywallRoot(onClose: () -> Unit) {
    // The paywall may report a purchase and then ask to be dismissed; close only once
    val closeOnce = remember {
        var closed = false
        { if (!closed) { closed = true; onClose() } }
    }
    val options = remember {
        PaywallOptions.Builder(dismissRequest = closeOnce)
            .setListener(object : PaywallListener {
                override fun onPurchaseCompleted(customerInfo: CustomerInfo, storeTransaction: StoreTransaction) {
                    closeOnce()
                }

                override fun onRestoreCompleted(customerInfo: CustomerInfo) {
                    // Restoring found nothing: stay, so the user can still buy
                    if (customerInfo.entitlements.active.isNotEmpty()) closeOnce()
                }
            })
            .build()
    }
    Paywall(options)
}

/**
 * RevenueCat's Customer Center, for premium users: their plan, managing or cancelling the
 * subscription in Google Play, and restoring purchases.
 */
@Composable
fun CustomerCenterRoot(onClose: () -> Unit) {
    CustomerCenter(modifier = Modifier.fillMaxSize(), onDismiss = onClose)
}
