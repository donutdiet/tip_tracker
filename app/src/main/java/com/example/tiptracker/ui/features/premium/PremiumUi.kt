package com.example.tiptracker.ui.features.premium

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tiptracker.R
import com.example.tiptracker.data.repository.GoogleAccess
import com.example.tiptracker.data.repository.GoogleAccessRepository
import com.example.tiptracker.data.repository.PremiumRepository
import com.example.tiptracker.data.repository.TRIAL_GOOGLE_PICKS
import com.example.tiptracker.data.repository.TrialRepository
import com.example.tiptracker.ui.components.MatchupProgress
import com.example.tiptracker.ui.theme.MedalGold
import com.example.tiptracker.ui.theme.TipTrackerTheme
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** Opens the paywall; provided by RootActivity so any screen can offer an upgrade. */
val LocalOpenPaywall = staticCompositionLocalOf<() -> Unit> { {} }

/** Whether Google search, "Show address" and the map can be used right now. */
@Composable
fun collectGoogleAccess(): GoogleAccess {
    val access by koinInject<GoogleAccessRepository>().access.collectAsStateWithLifecycle()
    return access
}

/**
 * The top bar's Premium button: an outlined crown that opens the paywall, or once premium, a
 * filled gold one that opens the plan (Customer Center). Hidden until premium status loads, so
 * it never shows the wrong one first.
 */
@Composable
fun PremiumTopBarButton(onOpenPaywall: () -> Unit, onOpenPlan: () -> Unit) {
    val isPremium by koinInject<PremiumRepository>().isPremium.collectAsStateWithLifecycle()
    when (isPremium) {
        true -> IconButton(onClick = onOpenPlan) {
            Icon(
                painter = painterResource(R.drawable.crown_filled),
                contentDescription = "Premium plan",
                tint = MedalGold
            )
        }
        false -> IconButton(onClick = onOpenPaywall) {
            Icon(
                painter = painterResource(R.drawable.crown),
                contentDescription = "Upgrade to Premium"
            )
        }
        null -> Unit
    }
}

/**
 * Above the restaurant field on the new-log form: during the trial, how many free Google picks
 * are used; after it, that Google search is Premium (dismissible for 30 days). Nothing for
 * premium users.
 */
@Composable
fun GoogleAccessNotice(modifier: Modifier = Modifier) {
    val access = collectGoogleAccess()
    val trial = koinInject<TrialRepository>()
    // Assume snoozed until it loads, so the banner doesn't flash in and out
    val snoozed by trial.isUpgradeBannerSnoozed.collectAsStateWithLifecycle(initialValue = true)
    val scope = rememberCoroutineScope()
    GoogleAccessNoticeContent(
        access = access,
        bannerSnoozed = snoozed,
        onUpgrade = LocalOpenPaywall.current,
        onDismiss = { scope.launch { trial.snoozeUpgradeBanner() } },
        modifier = modifier
    )
}

@Composable
private fun GoogleAccessNoticeContent(
    access: GoogleAccess,
    bannerSnoozed: Boolean,
    onUpgrade: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        access is GoogleAccess.Trial -> TrialNotice(access.picksUsed, modifier)
        access is GoogleAccess.Locked && !bannerSnoozed -> UpgradeBanner(onUpgrade, onDismiss, modifier)
        else -> Unit
    }
}

@Composable
private fun TrialNotice(picksUsed: Int, modifier: Modifier = Modifier) {
    NoticeSurface(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NoticeIcon()
            Text(
                text = "$picksUsed of $TRIAL_GOOGLE_PICKS free Google picks used",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = "Saving a log with a restaurant from Google suggestions uses one.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 8.dp)
        ) {
            MatchupProgress(
                done = picksUsed,
                total = TRIAL_GOOGLE_PICKS,
                unit = "free Google picks used",
                fill = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "$picksUsed/$TRIAL_GOOGLE_PICKS",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // The bar already says it to screen readers
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    }
}

@Composable
private fun UpgradeBanner(onUpgrade: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    NoticeSurface(modifier, endPadding = 0.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NoticeIcon()
            Text(
                text = "Search Google Maps with Premium",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(
                    painter = painterResource(R.drawable.close),
                    contentDescription = "Hide for 30 days",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(end = 12.dp)
        ) {
            Text(
                text = "Suggestions still come from your past logs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(onClick = onUpgrade) {
                Text("Upgrade", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun NoticeSurface(
    modifier: Modifier,
    endPadding: Dp = 12.dp,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 12.dp, end = endPadding, top = 8.dp, bottom = 10.dp)
    ) {
        content()
    }
}

@Composable
private fun NoticeIcon() {
    Icon(
        painter = painterResource(R.drawable.crown),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp)
    )
    Spacer(modifier = Modifier.width(8.dp))
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun TrialNoticePreview() {
    TipTrackerTheme {
        GoogleAccessNoticeContent(
            access = GoogleAccess.Trial(picksUsed = 3),
            bannerSnoozed = false,
            onUpgrade = {},
            onDismiss = {},
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun UpgradeBannerPreview() {
    TipTrackerTheme {
        GoogleAccessNoticeContent(
            access = GoogleAccess.Locked,
            bannerSnoozed = false,
            onUpgrade = {},
            onDismiss = {},
            modifier = Modifier.padding(16.dp)
        )
    }
}
