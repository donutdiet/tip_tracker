package com.example.tiptracker.ui.features.premium

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.tiptracker.R
import com.example.tiptracker.data.repository.PremiumPlan
import com.example.tiptracker.data.repository.PremiumPlan.Period
import com.example.tiptracker.data.repository.PremiumPlan.Status
import com.example.tiptracker.ui.components.SettingsSection
import com.example.tiptracker.ui.theme.MedalBorderWidth
import com.example.tiptracker.ui.theme.MedalGold
import com.example.tiptracker.ui.theme.MedalTint
import com.example.tiptracker.ui.theme.TipTrackerTheme
import com.example.tiptracker.ui.theme.card
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun PlanPage(
    plan: PremiumPlan,
    isRestoring: Boolean,
    onChangePlan: () -> Unit,
    onManageInPlay: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp)
    ) {
        PlanCard(plan)

        SettingsSection(
            title = "Included with Premium",
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            Benefit(R.drawable.search, "Restaurant search", "Google Maps suggestions as you type")
            Benefit(R.drawable.map_outlined, "Your map", "Every visit, pinned where you ate")
            Benefit(R.drawable.trophy, "Unlimited matchups", "Rank your favorites as much as you like")
        }

        // No inner padding: the rows pad themselves so their tap ripples fill the box
        SettingsSection(title = "Manage", contentPadding = PaddingValues(0.dp)) {
            // There's nothing to change to from lifetime
            if (!plan.isLifetime) {
                PlanRow(
                    icon = R.drawable.swap_horiz,
                    title = "Change plan",
                    subtitle = "Compare monthly, yearly and lifetime",
                    onClick = onChangePlan
                ) { TrailingIcon(R.drawable.keyboard_arrow_up, Modifier.rotate(90f)) }
                RowDivider()
            }
            if (plan.showsSubscription) {
                val (title, subtitle) = manageLabels(plan)
                PlanRow(
                    icon = R.drawable.storefront,
                    title = title,
                    subtitle = subtitle,
                    onClick = onManageInPlay
                ) { TrailingIcon(R.drawable.open_in_new, Modifier.padding(2.dp)) }
                RowDivider()
            }
            PlanRow(
                icon = R.drawable.history,
                title = "Restore purchases",
                subtitle = "If something you bought is missing",
                onClick = onRestore,
                enabled = !isRestoring
            ) {
                if (isRestoring) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** A lifetime owner's subscription only matters while it can still charge them. */
private val PremiumPlan.showsSubscription: Boolean
    get() = if (isLifetime) renewing != null else subscription != null

/** The plan on the same gold card as Premium in Settings. */
@Composable
private fun PlanCard(plan: PremiumPlan) {
    val subscription = plan.subscription
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = MedalGold.copy(alpha = MedalTint).compositeOver(MaterialTheme.colorScheme.card),
        border = BorderStroke(MedalBorderWidth, MedalGold),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .background(MedalGold.copy(alpha = 0.2f), CircleShape)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.crown_filled),
                        contentDescription = null,
                        tint = MedalGold,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = planName(plan), style = MaterialTheme.typography.titleMedium)
                    planSummary(plan)?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusLabel(if (plan.isLifetime) Status.Renewing else subscription?.status)
            }

            if (plan.isLifetime) {
                if (plan.renewing != null) {
                    CardDivider()
                    CardNote(
                        "Your subscription is still renewing. Cancel it in Google Play so you " +
                            "aren't charged again."
                    )
                }
            } else {
                val ends = plan.ends?.let { formatDate(it) }
                val lastCharge = subscription?.lastCharge
                if (ends != null || lastCharge != null) CardDivider()
                if (ends != null) {
                    val renews = subscription?.status == Status.Renewing
                    DetailRow(
                        icon = if (renews) R.drawable.event_repeat else R.drawable.event,
                        label = if (renews) "Renews" else "Premium ends",
                        value = ends
                    )
                }
                if (lastCharge != null) DetailRow(R.drawable.receipt_long, "Last charge", lastCharge)
                if (subscription?.status == Status.PaymentProblem) {
                    CardNote("Google Play couldn't charge you. Update how you pay to keep Premium.")
                }
            }
        }
    }
}

private fun planName(plan: PremiumPlan) = when {
    plan.isLifetime -> "Premium Lifetime"
    plan.subscription?.period == Period.Monthly -> "Premium Monthly"
    plan.subscription?.period == Period.Yearly -> "Premium Yearly"
    else -> "Premium"
}

private fun planSummary(plan: PremiumPlan) = when {
    plan.isLifetime -> "Yours for good"
    plan.subscription?.status == Status.Cancelled -> "Won't renew"
    plan.subscription?.period == Period.Monthly -> "Billed every month"
    plan.subscription?.period == Period.Yearly -> "Billed every year"
    else -> null
}

/** The Google Play row's title and subtitle: what they'd most likely go there for. */
private fun manageLabels(plan: PremiumPlan) = when {
    plan.isLifetime -> "Cancel subscription" to "Opens Google Play"
    plan.subscription?.status == Status.PaymentProblem ->
        "Update payment method" to "Or cancel, in Google Play"
    plan.subscription?.status == Status.Cancelled ->
        "Manage subscription" to "Turn renewal back on in Google Play"
    else -> "Manage or cancel" to "Opens your subscription in Google Play"
}

@Composable
private fun StatusLabel(status: Status?) {
    val colors = MaterialTheme.colorScheme
    val (text, container, content) = when (status) {
        Status.Cancelled -> Triple("Cancelled", colors.surfaceContainerHighest, colors.onSurfaceVariant)
        Status.PaymentProblem -> Triple("Payment problem", colors.errorContainer, colors.onErrorContainer)
        else -> Triple("Active", colors.primaryContainer, colors.onPrimaryContainer)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = content,
        modifier = Modifier
            .background(container, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@Composable
private fun formatDate(instant: Instant): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(LocalConfiguration.current.locales[0])
        .format(instant.atZone(ZoneId.systemDefault()))

@Composable
private fun CardDivider() = HorizontalDivider(color = MedalGold.copy(alpha = 0.4f))

@Composable
private fun CardNote(text: String) = Text(text = text, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun DetailRow(@DrawableRes icon: Int, label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        // Read out together, like "Renews, Dec 17, 2027"
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f)
        )
        Text(text = value, style = MaterialTheme.typography.labelLarge)
    }
}

/** Like the rows in Settings, with [trailing] showing where a tap leads. */
@Composable
private fun PlanRow(
    @DrawableRes icon: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    trailing: @Composable () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(ROW_ICON)
        )
        RowText(title, subtitle, Modifier.weight(1f))
        trailing()
    }
}

/** Not tappable, so it's tighter than [PlanRow], and its icon is gold like the card. */
@Composable
private fun Benefit(@DrawableRes icon: Int, title: String, subtitle: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MedalGold,
            modifier = Modifier.size(ROW_ICON)
        )
        RowText(title, subtitle, Modifier.weight(1f))
    }
}

@Composable
private fun RowText(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(horizontal = ROW_ICON_GAP)) {
        Text(text = title, style = MaterialTheme.typography.labelLarge)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Starts at the text, so the icons read as one column. */
@Composable
private fun RowDivider() = HorizontalDivider(
    color = MaterialTheme.colorScheme.outlineVariant,
    modifier = Modifier.padding(start = 16.dp + ROW_ICON + ROW_ICON_GAP)
)

@Composable
private fun TrailingIcon(@DrawableRes icon: Int, modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(icon),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .size(24.dp)
            .then(modifier)
    )
}

private val ROW_ICON = 24.dp
private val ROW_ICON_GAP = 16.dp

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun PlanPagePreview() {
    TipTrackerTheme {
        PlanPage(
            plan = PremiumPlan(
                isLifetime = false,
                ends = Instant.parse("2027-12-17T12:00:00Z"),
                subscription = PremiumPlan.Subscription(Period.Yearly, Status.Renewing, "$9.99", null)
            ),
            isRestoring = false,
            onChangePlan = {},
            onManageInPlay = {},
            onRestore = {}
        )
    }
}
