package com.example.tiptracker.ui.features.credits

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tiptracker.R
import com.example.tiptracker.data.model.CREDIT_TIERS
import com.example.tiptracker.data.repository.Credits
import com.example.tiptracker.data.repository.CreditsRepository
import com.example.tiptracker.data.repository.EloRepository
import com.example.tiptracker.ui.theme.MedalGold
import com.example.tiptracker.ui.theme.MedalGoldDeep
import com.example.tiptracker.ui.theme.TipTrackerTheme
import com.example.tiptracker.utils.currentLocale
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun collectCredits(): Credits {
    val credits by koinInject<CreditsRepository>().credits.collectAsStateWithLifecycle()
    return credits
}

fun creditCount(count: Int): String = if (count == 1) "1 credit" else "$count credits"

/**
 * Credits in the top bar: a bolt and the balance, or ∞ in Premium's gold. Opens the credits
 * dialog. Hidden until the balance loads.
 */
@Composable
fun CreditsChip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    // Adds a refill that came due while the app stayed open
    val repository = koinInject<CreditsRepository>()
    val scope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { scope.launch { repository.refresh() } }
    CreditsChipContent(collectCredits(), onClick, modifier)
}

@Composable
private fun CreditsChipContent(credits: Credits, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val (label, description) = when (credits) {
        Credits.Loading -> return
        Credits.Unlimited -> "∞" to "Unlimited Quick match"
        is Credits.Limited -> "${credits.balance}" to creditCount(credits.balance)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        // No background, like the top bar's icon buttons on the other side
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = "About credits", onClick = onClick)
            .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.bolt_filled),
            contentDescription = null,
            tint = when {
                credits == Credits.Unlimited -> MedalGold
                (credits as? Credits.Limited)?.balance == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.primary
            },
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { contentDescription = description }
        )
    }
}

/**
 * What a button costs, shown at the end of its label: a bolt and the number of credits. Only for
 * free users; a button without it is free.
 */
@Composable
fun CreditCost(modifier: Modifier = Modifier, amount: Int = 1) {
    val color = LocalContentColor.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.18f))
            .padding(start = 3.dp, end = 6.dp, top = 2.dp, bottom = 2.dp)
            .clearAndSetSemantics { contentDescription = "Uses ${creditCount(amount)}" }
    ) {
        Icon(
            painter = painterResource(R.drawable.bolt_filled),
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Text(text = "$amount", style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * How credits work: the balance, the next refill, and how more logs raise the weekly amount.
 * Also what opens instead of Quick match with no credits left.
 */
@Composable
fun CreditsRoot(onClose: () -> Unit, onUpgrade: () -> Unit) {
    val eloRepository = koinInject<EloRepository>()
    CreditsDialog(
        credits = collectCredits(),
        matchupsPerCredit = eloRepository.quickMatchRounds,
        cooldownDays = eloRepository.pairCooldownDays,
        onClose = onClose,
        onUpgrade = onUpgrade
    )
}

@Composable
private fun CreditsDialog(
    credits: Credits,
    matchupsPerCredit: Int,
    cooldownDays: Int,
    onClose: () -> Unit,
    onUpgrade: () -> Unit
) {
    // Looks like the matchup dialog
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)
        ) {
            when (credits) {
                Credits.Loading -> Header(title = "Credits", onClose = onClose)
                Credits.Unlimited -> UnlimitedCredits(matchupsPerCredit, onClose)
                is Credits.Limited -> LimitedCredits(credits, matchupsPerCredit, cooldownDays, onClose, onUpgrade)
            }
        }
    }
}

/** Laid out like [LimitedCredits], with nothing to count. */
@Composable
private fun UnlimitedCredits(matchupsPerCredit: Int, onClose: () -> Unit) {
    Header(title = "Credits", onClose = onClose)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            // As in CreditBolts
            .offset(x = (-4.5).dp)
            .heightIn(min = 48.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.bolt_filled),
            contentDescription = null,
            tint = MedalGold,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = "Unlimited",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 6.dp)
        )
    }
    Text(
        text = "Included with Premium",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    FactsDivider()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Fact(icon = R.drawable.swords, text = "Quick match any time ($matchupsPerCredit matchups each)")
        Fact(icon = R.drawable.schedule, text = "Out of new matchups? Keep going with rematches")
    }
}

@Composable
private fun LimitedCredits(
    credits: Credits.Limited,
    matchupsPerCredit: Int,
    cooldownDays: Int,
    onClose: () -> Unit,
    onUpgrade: () -> Unit
) {
    val locale = currentLocale()
    val refillDay = credits.nextRefill.format(DateTimeFormatter.ofPattern("EEEE, MMM d", locale))
    // A refill only fills up to the cap
    val refill = credits.weekly.coerceAtMost(credits.cap - credits.balance)
    var showLadder by rememberSaveable { mutableStateOf(false) }
    Header(title = if (credits.isOut) "Out of credits" else "Credits", onClose = onClose)
    CreditBolts(
        balance = credits.balance,
        cap = credits.cap,
        expanded = showLadder,
        onToggle = { showLadder = !showLadder }
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = if (refill > 0) "Next refill: $refillDay" else "Full. Next refill: $refillDay",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (refill > 0) {
            Spacer(modifier = Modifier.width(8.dp))
            RefillBadge(refill)
        }
    }
    AnimatedVisibility(visible = showLadder) {
        WeeklyLadder(logCount = credits.logCount, modifier = Modifier.padding(top = 12.dp))
    }
    FactsDivider()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Fact(icon = R.drawable.swords, text = "1 credit = 1 Quick match ($matchupsPerCredit matchups)")
        Fact(icon = R.drawable.leaderboard, text = "Ranking newly saved logs is free")
        Fact(icon = R.drawable.schedule, text = cooldownRule(cooldownDays))
    }
    Spacer(modifier = Modifier.height(20.dp))
    Button(
        onClick = onUpgrade,
        shape = RoundedCornerShape(4.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MedalGoldDeep, contentColor = Color.White),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.crown),
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Unlimited credits with Premium", style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
private fun Header(title: String, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onClose, modifier = Modifier.padding(start = 8.dp)) {
            Icon(painter = painterResource(R.drawable.close), contentDescription = "Close")
        }
    }
}

/**
 * A bolt for each credit that can be held, faded once used, like lives in a game. Opens and
 * closes the weekly amounts.
 */
@Composable
private fun CreditBolts(balance: Int, cap: Int, expanded: Boolean, onToggle: () -> Unit) {
    val arrowRotation by animateFloatAsState(if (expanded) 0f else 180f, label = "ladderArrow")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            // The icon has space around its shape; this lines the first bolt up with the text
            .offset(x = (-4.5).dp)
            .clip(RoundedCornerShape(4.dp))
            .clickable(
                role = Role.Button,
                onClickLabel = if (expanded) "Hide weekly credits" else "Show weekly credits",
                onClick = onToggle
            )
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$balance of $cap credits" }
    ) {
        // More than the cap only after deleting logs
        repeat(maxOf(balance, cap)) { index ->
            Icon(
                painter = painterResource(R.drawable.bolt_filled),
                contentDescription = null,
                tint = if (index < balance) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            text = "$balance/$cap",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(start = 6.dp)
                .clearAndSetSemantics {}
        )
        Icon(
            painter = painterResource(R.drawable.keyboard_arrow_up),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer { rotationZ = arrowRotation }
        )
    }
}

/** How many credits the next refill adds. */
@Composable
private fun RefillBadge(amount: Int) {
    Text(
        text = "+$amount",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .semantics { contentDescription = "Adds ${creditCount(amount)}" }
    )
}

/** How many credits a week each number of logs gives, with how far the next step is. */
@Composable
private fun WeeklyLadder(logCount: Int, modifier: Modifier = Modifier) {
    val current = CREDIT_TIERS.last { logCount >= it.minLogs }
    val next = CREDIT_TIERS.firstOrNull { logCount < it.minLogs }
    Column(modifier = modifier) {
        CREDIT_TIERS.forEach { tier ->
            TierRow(
                weekly = "${creditCount(tier.weekly)} a week",
                logs = when (tier) {
                    next -> "${tier.minLogs} logs (${tier.minLogs - logCount} to go)"
                    CREDIT_TIERS.first() -> "To start"
                    else -> "${tier.minLogs} logs"
                },
                isCurrent = tier == current
            )
        }
    }
}

/** One step of the weekly amount; the user's own is highlighted. */
@Composable
private fun TierRow(weekly: String, logs: String, isCurrent: Boolean) {
    val color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val style = if (isCurrent) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(if (isCurrent) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { if (isCurrent) stateDescription = "Your level" }
    ) {
        Row {
            Text(text = weekly, style = style, color = color, modifier = Modifier.weight(1f))
            Text(text = logs, style = style, color = color)
        }
    }
}

/** Between the balance and the facts under it. */
@Composable
private fun FactsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(vertical = 16.dp)
    )
}

/** The pair cooldown, worded the same wherever it comes up. */
fun cooldownRule(days: Int) = "The same two visits can't be matched again for $days days"

/** One thing to know about credits: an icon and a short line. */
@Composable
private fun Fact(@DrawableRes icon: Int, text: String) {
    Row {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Preview(widthDp = 360)
@Composable
private fun CreditsDialogPreview() {
    TipTrackerTheme {
        CreditsDialog(
            credits = Credits.Limited(balance = 2, nextRefill = LocalDate.of(2026, 12, 18), logCount = 14),
            matchupsPerCredit = 5,
            cooldownDays = 30,
            onClose = {},
            onUpgrade = {}
        )
    }
}

@Preview(widthDp = 360)
@Composable
private fun OutOfCreditsPreview() {
    TipTrackerTheme {
        CreditsDialog(
            credits = Credits.Limited(balance = 0, nextRefill = LocalDate.of(2026, 12, 18), logCount = 5),
            matchupsPerCredit = 5,
            cooldownDays = 30,
            onClose = {},
            onUpgrade = {}
        )
    }
}
