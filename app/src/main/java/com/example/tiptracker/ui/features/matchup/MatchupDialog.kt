package com.example.tiptracker.ui.features.matchup

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.tiptracker.R
import com.example.tiptracker.ui.components.IconMessage
import com.example.tiptracker.ui.components.IconStat
import com.example.tiptracker.ui.components.LogPhoto
import com.example.tiptracker.ui.components.ScoreChange
import com.example.tiptracker.ui.theme.card
import com.example.tiptracker.data.repository.Credits
import com.example.tiptracker.ui.features.credits.cooldownRule
import com.example.tiptracker.ui.features.credits.CreditCost
import com.example.tiptracker.ui.theme.MedalGoldDeep
import com.example.tiptracker.ui.theme.scoreChange
import com.example.tiptracker.ui.theme.titleSmallMono
import com.example.tiptracker.utils.currentLocale
import com.example.tiptracker.utils.formatMoney
import com.example.tiptracker.utils.formatDateForDisplay
import com.example.tiptracker.utils.formatDaysAgo
import com.example.tiptracker.utils.formatScore
import com.example.tiptracker.utils.formatScoreChange
import com.example.tiptracker.utils.formatTipPercent

/**
 * The matchup dialog's content: the pair to choose between with the round's progress, then the
 * results; or a notice when there's nothing to compare. Shown as a dialog by navigation.
 */
@Composable
fun MatchupDialog(
    uiState: MatchupUiState,
    credits: Credits,
    cooldownDays: Int,
    rematchHours: Int,
    onPick: (MatchupPick) -> Unit,
    onNext: () -> Unit,
    onKeepGoing: () -> Unit,
    onRematch: () -> Unit,
    onUpgrade: () -> Unit,
    onClose: () -> Unit,
    onOpenLog: (Int) -> Unit
) {
    val top = uiState.top
    val bottom = uiState.bottom
    val summary = uiState.summary
    // With every pair on cooldown: rematches for premium users, or that premium has them
    val rematchOffer = when (credits) {
        Credits.Unlimited -> RematchOffer("Keep ranking", isUpgrade = false, onClick = onRematch)
        is Credits.Limited -> RematchOffer("Rematch with Premium", isUpgrade = true, onClick = onUpgrade)
        Credits.Loading -> null
    }
    val noPairs = uiState.noOpponents as? NoOpponents.NothingToMatch
    // Nothing to compare, or comparing can't go on: a notice in place of the matchup
    val notice: Pair<String, String>? = when {
        summary != null || (top != null && bottom != null) || uiState.isLoading -> null
        else -> when (val reason = uiState.noOpponents) {
            is NoOpponents.AllMatchedUpRecently -> "Nothing to compare" to
                "You've matched this visit with all your other logs. ${cooldownRule(reason.days)}."
            is NoOpponents.TooFewLogs -> "Nothing to compare" to
                "Ranking needs at least ${reason.minLogs} logs."
            is NoOpponents.NothingToRank -> "Nothing to rank" to if (reason.onCooldown) {
                "You've matched the visits left to rank with all your other logs. ${cooldownRule(cooldownDays)}."
            } else {
                "Every visit is ranked. New logs can be ranked once you save them."
            }
            is NoOpponents.NothingToMatch -> "You're all caught up" to
                noPairsText(credits, reason.canRematch, reason.days, rematchHours)
            null -> "Can't compare" to (uiState.errorMessage ?: "Something went wrong. Try again later.")
        }
    }
    Surface(
        // The same corners as the log list's cards
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        if (notice != null) {
            Notice(
                title = notice.first,
                text = notice.second,
                onClose = onClose,
                offer = rematchOffer.takeIf { noPairs?.canRematch == true }
            )
            return@Surface
        }
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (summary != null) "Results" else "Which was better?",
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (uiState.rounds > 0 && summary == null) {
                        Text(
                            text = "Matchup ${uiState.round} of ${uiState.rounds}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                // The results close with Done; one way out besides tapping outside
                if (summary == null) {
                    IconButton(onClick = onClose, modifier = Modifier.padding(start = 8.dp)) {
                        Icon(painter = painterResource(R.drawable.close), contentDescription = "Close")
                    }
                }
            }
            if (uiState.rounds > 0 && summary == null) {
                Spacer(modifier = Modifier.height(12.dp))
                RoundProgress(round = uiState.round, rounds = uiState.rounds)
                uiState.lastMatchedAt?.let { LastMatched(it) }
            }
            Spacer(modifier = Modifier.height(16.dp))

            when {
                summary != null && summary.isSession -> SessionSummary(
                    summary = summary,
                    credits = credits,
                    rematchOffer = rematchOffer.takeIf { summary.canRematch },
                    noPairsText = noPairsText(credits, summary.canRematch, cooldownDays, rematchHours),
                    onDone = onClose,
                    onKeepGoing = onKeepGoing
                )
                summary != null -> Summary(
                    summary = summary,
                    cooldownDays = cooldownDays,
                    onDone = onClose,
                    onNext = onNext
                )
                top != null && bottom != null -> Choices(
                    round = uiState.round,
                    rounds = uiState.rounds,
                    // Only from the log's own page is one card "This log"; elsewhere both link to their pages
                    rankingId = uiState.subjectId?.takeIf { uiState.fromLogPage } ?: -1,
                    top = top,
                    bottom = bottom,
                    picked = uiState.picked,
                    result = uiState.result,
                    errorMessage = uiState.errorMessage,
                    onPick = onPick,
                    onOpenLog = onOpenLog
                )
                else -> Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                ) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}

@Composable
private fun RoundProgress(round: Int, rounds: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        repeat(rounds) { index ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(
                        if (index < round) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    )
            )
        }
    }
}

/** The two visits, then "Too close to call"; the button saves the choice and moves on. */
@Composable
private fun Choices(
    round: Int,
    rounds: Int,
    // The log being ranked: already open beneath the dialog, so it has no Details link
    rankingId: Int,
    top: MatchupLog,
    bottom: MatchupLog,
    picked: MatchupPick?,
    result: MatchupResult?,
    errorMessage: String?,
    onPick: (MatchupPick) -> Unit,
    onOpenLog: (Int) -> Unit
) {
    val locale = currentLocale()
    // Per pair; kept while another visit's page is open on top
    var selected by rememberSaveable(round) { mutableStateOf<MatchupPick?>(null) }
    val choice = picked ?: selected
    val canChoose = picked == null

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .heightIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
    ) {
        for ((side, log) in listOf(MatchupPick.TOP to top, MatchupPick.BOTTOM to bottom)) {
            val sideResult = result?.let {
                if (side == MatchupPick.TOP) it.topScore to it.topChange else it.bottomScore to it.bottomChange
            }
            VisitOption(
                log = log,
                isRanking = log.id == rankingId,
                selected = choice == side,
                dimmed = picked != null && picked != side && picked != MatchupPick.DRAW,
                score = sideResult,
                enabled = canChoose,
                onSelect = { selected = side },
                onOpen = { onOpenLog(log.id) }
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DrawOption(
                selected = choice == MatchupPick.DRAW,
                enabled = canChoose,
                onSelect = { selected = MatchupPick.DRAW }
            )
            if (errorMessage != null) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Button(
                onClick = { selected?.let(onPick) },
                enabled = canChoose && selected != null,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = when {
                        picked != null && result == null -> "Saving…"
                        round < rounds -> "Next matchup"
                        else -> "See results"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun optionBorder(selected: Boolean) = BorderStroke(
    width = if (selected) 2.dp else 1.dp,
    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
)

@Composable
private fun optionColor(selected: Boolean): Color {
    val color by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.card,
        label = "optionColor"
    )
    return color
}

@Composable
private fun VisitOption(
    log: MatchupLog,
    isRanking: Boolean,
    selected: Boolean,
    dimmed: Boolean,
    // Its new Elo score and how it moved, once saved
    score: Pair<Int, Int>?,
    enabled: Boolean,
    onSelect: () -> Unit,
    onOpen: () -> Unit
) {
    val alpha by animateFloatAsState(if (dimmed) 0.45f else 1f, label = "optionAlpha")
    val background = optionColor(selected)
    Column(horizontalAlignment = Alignment.End, modifier = Modifier.alpha(alpha)) {
        Card(
            onClick = onSelect,
            enabled = enabled,
            shape = RoundedCornerShape(4.dp),
            colors = CardDefaults.cardColors(
                containerColor = background,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledContainerColor = background,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            border = optionBorder(selected),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { this.selected = selected }
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LogPhoto(photoPath = log.photoPath, size = PHOTO_SIZE)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = log.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Text(
                                text = formatMoney(log.total),
                                style = MaterialTheme.typography.titleSmallMono,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(text = formatDateForDisplay(log.date), style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconStat(R.drawable.person, "${log.partySize}")
                                IconStat(R.drawable.hand_meal, "${formatTipPercent(log.tipPercent)}%")
                            }
                            if (score != null) {
                                val (newScore, change) = score
                                val locale = currentLocale()
                                Text(
                                    text = buildAnnotatedString {
                                        append(formatScore(newScore, locale))
                                        append("  ")
                                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.scoreChange(change))) {
                                            append(formatScoreChange(change, locale))
                                        }
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                if (log.review.isNotBlank()) {
                    Text(
                        text = log.review,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
        // Same height either way, so the cards line up
        Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.height(FOOTER_HEIGHT)) {
            if (isRanking) {
                Text(
                    text = "This log",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            } else if (enabled) {
                Text(
                    text = "View details",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(role = Role.Button, onClickLabel = "Open ${log.name}", onClick = onOpen)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/** "Too close to call": a quiet text option under the visits, tinted when chosen. */
@Composable
private fun DrawOption(selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    val background by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent,
        label = "drawColor"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(background)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 6.dp)
    ) {
        Text(
            text = "Too close to call",
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Summary(summary: MatchupSummary, cooldownDays: Int, onDone: () -> Unit, onNext: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        ScoreRow(
            label = "This visit",
            name = summary.name,
            before = summary.startScore,
            after = summary.score,
            prominent = true,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        if (summary.recaps.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            summary.recaps.forEach { recap ->
                ScoreRow(
                    name = recap.opponentName,
                    before = recap.opponentScoreBefore,
                    after = recap.opponentScore,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
        if (summary.exhausted) {
            SummaryNote("You've matched this visit with all your other logs. ${cooldownRule(cooldownDays)}.")
        }
        if (summary.remaining > 0) {
            // Ranking several: on to the next, or stop here (what's been answered is kept)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
            ) {
                OutlinedButton(
                    onClick = onDone,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Done", style = MaterialTheme.typography.labelLarge)
                }
                Button(
                    onClick = onNext,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .weight(2f)
                        .height(48.dp)
                ) {
                    Text(
                        text = "Next visit (${summary.remaining} left)",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
        } else {
            Button(
                onClick = onDone,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .height(48.dp)
            ) {
                Text("Done", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * A Quick match session's results: every visit it moved, biggest moves first, then Keep going
 * for another round (with what it costs a free user), or a note when no pair is left.
 */
@Composable
private fun SessionSummary(
    summary: MatchupSummary,
    credits: Credits,
    rematchOffer: RematchOffer?,
    noPairsText: String,
    onDone: () -> Unit,
    onKeepGoing: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        summary.moves.forEachIndexed { index, move ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ScoreRow(
                name = move.name,
                before = move.before,
                after = move.after,
                modifier = Modifier.padding(vertical = 10.dp)
            )
        }
        if (summary.exhausted) {
            SummaryNote(noPairsText)
        }
        if (summary.canKeepGoing) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
            ) {
                OutlinedButton(
                    onClick = onDone,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Done", style = MaterialTheme.typography.labelLarge)
                }
                Button(
                    onClick = onKeepGoing,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .weight(2f)
                        .height(48.dp)
                ) {
                    Text("Keep going", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    if (credits is Credits.Limited) CreditCost(modifier = Modifier.padding(start = 8.dp))
                }
            }
            if (credits.isOut) {
                Text(
                    text = "You're out of credits.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 10.dp)
                )
            }
        } else if (rematchOffer != null) {
            RematchButtons(offer = rematchOffer, onDone = onDone, modifier = Modifier.padding(top = 16.dp))
        } else {
            Button(
                onClick = onDone,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .height(48.dp)
            ) {
                Text("Done", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Why there are no more matchups after these results. */
@Composable
private fun SummaryNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp)
    )
}

/** Why Quick match has no new pair, and what can be done about it. */
private fun noPairsText(credits: Credits, canRematch: Boolean, cooldownDays: Int, rematchHours: Int): String = when {
    credits == Credits.Unlimited && canRematch ->
        "You've matched every pair of visits in the last $cooldownDays days. " +
            "Keep going with rematches, which still count toward your scores."
    // Premium, so only the shorter wait applies
    credits == Credits.Unlimited ->
        "You've matched every pair of visits in the last $rematchHours hours. " +
            "Come back later to rematch them."
    canRematch && credits is Credits.Limited ->
        "You've matched every pair of visits. ${cooldownRule(cooldownDays)}, unless you have Premium."
    else -> "You've matched every pair of visits. ${cooldownRule(cooldownDays)}."
}

/** What to offer when only rematches are left; [isUpgrade] when it takes premium. */
private data class RematchOffer(val label: String, val isUpgrade: Boolean, val onClick: () -> Unit)

/** Done, then the [offer], gold like the app's other upgrade buttons if it's one. */
@Composable
private fun RematchButtons(offer: RematchOffer, onDone: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        OutlinedButton(
            onClick = onDone,
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
        ) {
            Text("Done", style = MaterialTheme.typography.labelLarge)
        }
        Button(
            onClick = offer.onClick,
            shape = RoundedCornerShape(4.dp),
            colors = if (offer.isUpgrade) {
                ButtonDefaults.buttonColors(containerColor = MedalGoldDeep, contentColor = Color.White)
            } else {
                ButtonDefaults.buttonColors()
            },
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier
                .weight(2f)
                .height(48.dp)
        ) {
            Text(offer.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** On a rematch, when the two were last compared. Not who won, which would sway the answer. */
@Composable
private fun LastMatched(at: Long) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 10.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.schedule),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "Last matched ${formatDaysAgo(at)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ScoreRow(
    name: String,
    before: Int,
    after: Int,
    modifier: Modifier = Modifier,
    label: String? = null,
    prominent: Boolean = false
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier
            .weight(1f)
            .padding(end = 12.dp)) {
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = name,
                style = if (prominent) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        ScoreChange(
            before = before,
            after = after,
            changeStyle = if (prominent) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleSmall
        )
    }
}
@Composable
private fun Notice(title: String, text: String, onClose: () -> Unit, offer: RematchOffer? = null) {
    IconMessage(
        icon = R.drawable.leaderboard,
        title = title,
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 20.dp),
        action = {
            if (offer != null) {
                RematchButtons(offer = offer, onDone = onClose)
            } else {
                Button(
                    onClick = onClose,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("OK")
                }
            }
        }
    )
}

private val PHOTO_SIZE = 56.dp
private val FOOTER_HEIGHT = 28.dp
