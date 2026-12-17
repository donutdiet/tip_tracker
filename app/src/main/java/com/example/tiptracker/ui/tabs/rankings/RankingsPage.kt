package com.example.tiptracker.ui.tabs.rankings

import com.example.tiptracker.ui.components.FLOATING_BUTTON_BORDER
import com.example.tiptracker.ui.components.FLOATING_BUTTON_PADDING
import com.example.tiptracker.ui.components.FLOATING_BUTTON_ICON_SIZE
import com.example.tiptracker.ui.components.FLOATING_BUTTON_HEIGHT
import com.example.tiptracker.ui.components.FLOATING_BUTTON_ELEVATION
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateContentSize
import com.example.tiptracker.ui.theme.floating
import com.example.tiptracker.ui.components.FLOATING_PILL_CLEARANCE
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.border
import com.example.tiptracker.utils.formatDateAgeShort
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.example.tiptracker.R
import com.example.tiptracker.data.model.RankTrend
import com.example.tiptracker.data.model.RankedVisit
import com.example.tiptracker.ui.components.EloRecordText
import com.example.tiptracker.ui.components.ListCard
import com.example.tiptracker.ui.components.MatchupProgress
import com.example.tiptracker.ui.features.credits.CreditCost
import com.example.tiptracker.ui.components.SectionHeader
import com.example.tiptracker.ui.components.rememberWidestTextWidth
import com.example.tiptracker.ui.theme.MedalBronze
import com.example.tiptracker.ui.theme.MedalGold
import com.example.tiptracker.ui.theme.MedalTint
import com.example.tiptracker.ui.theme.MedalBorderWidth
import com.example.tiptracker.ui.theme.MedalSilver
import com.example.tiptracker.ui.theme.AccentBlue
import com.example.tiptracker.ui.theme.card
import com.example.tiptracker.ui.theme.numberFontFamily
import com.example.tiptracker.utils.currentLocale
import com.example.tiptracker.utils.formatDateForDisplay
import com.example.tiptracker.utils.formatScore
import kotlin.math.abs
import com.example.tiptracker.ui.components.EmptyState
import com.example.tiptracker.ui.components.EmptyStateSketchWidth
import com.example.tiptracker.ui.components.SketchBar

/**
 * The standings: ranked visits by Elo score, the top three outlined in gold, silver and bronze,
 * each with how its rank moved this week. Quick match floats at the bottom center, with a menu
 * beside it for the logs not ranked yet. With too few logs, or none ranked yet, an empty state instead.
 */
@Composable
fun RankingsPage(
    uiState: RankingsUiState,
    // Whether a Quick match round was closed partway, to go on with
    canResume: Boolean,
    // Whether Quick match costs a credit, shown on its button; not for premium users
    quickMatchCosts: Boolean,
    onLogClick: (Int) -> Unit,
    onRankUnranked: () -> Unit,
    onOpenUnranked: () -> Unit,
    onQuickMatch: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when {
            uiState.isLoading -> CircularProgressIndicator()
            uiState.errorMessage != null -> Text(
                text = uiState.errorMessage,
                style = MaterialTheme.typography.bodyMedium
            )
            uiState.logsNeeded > 0 -> RankingsEmptyState(
                title = "Rank your visits",
                text = "Pick the better of two visits to calculate an elo score. " +
                    "Initial elo scores are based on your ratings.",
                note = "Log ${uiState.logsNeeded} more ${if (uiState.logsNeeded == 1) "visit" else "visits"} to start ranking.",
                progress = {
                    MatchupProgress(
                        done = uiState.minLogsToCompare - uiState.logsNeeded,
                        total = uiState.minLogsToCompare,
                        unit = "visits",
                        fill = true,
                        modifier = Modifier.width(EMPTY_PROGRESS_WIDTH)
                    )
                }
            )
            uiState.ranked.isEmpty() -> RankingsEmptyState(
                title = "Nothing ranked yet",
                text = "Pick the better of two visits to calculate an elo score. " +
                    "Initial elo scores are based on your ratings. " +
                    "A visit is ranked after ${uiState.matchupsToRank} matchups.",
                note = "${uiState.unranked.size} ${if (uiState.unranked.size == 1) "visit" else "visits"} ready to rank",
                action = "Rank your visits",
                onAction = onRankUnranked
            )
            else -> {
                RankingsList(uiState = uiState, onLogClick = onLogClick)
                // The tab's main action floats over the list, always at the bottom center, like the
                // Logs tab's Map button; its menu has the rest
                QuickMatchButton(
                    unranked = uiState.unranked.size,
                    canResume = canResume,
                    showCost = quickMatchCosts && !canResume,
                    onQuickMatch = onQuickMatch,
                    onOpenUnranked = onOpenUnranked,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp)
                )
            }
        }
    }
}

/**
 * Quick match as a split button: the main part starts it; the white part beside it opens a menu
 * (upward, from the bottom of the screen) with the logs not ranked yet, and has room for more
 * later. A badge on it while any logs aren't ranked hints that there's something in there.
 */
@Composable
private fun QuickMatchButton(
    unranked: Int,
    canResume: Boolean,
    showCost: Boolean,
    onQuickMatch: () -> Unit,
    onOpenUnranked: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    // Sized like the app's other floating buttons (the Logs tab's Map pill)
    val height = FLOATING_BUTTON_HEIGHT
    val elevation = ButtonDefaults.buttonElevation(
        defaultElevation = FLOATING_BUTTON_ELEVATION,
        pressedElevation = FLOATING_BUTTON_ELEVATION
    )
    SplitButtonLayout(
        modifier = modifier,
        leadingButton = {
            SplitButtonDefaults.LeadingButton(
                onClick = onQuickMatch,
                shapes = SplitButtonDefaults.leadingButtonShapesFor(height),
                contentPadding = PaddingValues(start = FLOATING_BUTTON_PADDING, end = 16.dp),
                elevation = elevation,
                modifier = Modifier.heightIn(min = height)
            ) {
                Icon(
                    painter = painterResource(R.drawable.swords),
                    contentDescription = null,
                    modifier = Modifier.size(FLOATING_BUTTON_ICON_SIZE)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (canResume) "Resume match" else "Quick match",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
                if (showCost) CreditCost(modifier = Modifier.padding(start = 8.dp))
            }
        },
        trailingButton = {
            Box {
                SplitButtonDefaults.TrailingButton(
                    checked = menuOpen,
                    onCheckedChange = { menuOpen = it },
                    shapes = SplitButtonDefaults.trailingButtonShapesFor(height),
                    // White like the app's other floating buttons, so the dot stands out, outlined in
                    // the Quick match green so the two halves read as one button
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.floating,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    border = BorderStroke(FLOATING_BUTTON_BORDER, MaterialTheme.colorScheme.primary),
                    contentPadding = SplitButtonDefaults.trailingButtonContentPaddingFor(height),
                    elevation = elevation,
                    modifier = Modifier
                        .heightIn(min = height)
                        .semantics {
                            contentDescription = if (unranked > 0) "More, $unranked unranked logs" else "More"
                        }
                ) {
                    // Material's small badge on the icon's corner, clear of the arrow drawn in its middle
                    BadgedBox(badge = { if (unranked > 0) Badge() }) {
                        val rotation by animateFloatAsState(if (menuOpen) 180f else 0f, label = "menuArrow")
                        Icon(
                            painter = painterResource(R.drawable.keyboard_arrow_up),
                            contentDescription = null,
                            modifier = Modifier
                                .size(SplitButtonDefaults.trailingButtonIconSizeFor(height))
                                .graphicsLayer { rotationZ = rotation }
                        )
                    }
                }
                ButtonMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                    MenuItem(
                        title = "Unranked matchups",
                        count = unranked,
                        onClick = {
                            menuOpen = false
                            onOpenUnranked()
                        }
                    )
                }
            }
        }
    )
}

/**
 * A small menu just above the button it opens from, right-aligned with it: a rounded floating
 * card. Material's DropdownMenu has fixed padding above and below its items, too much for one
 * short row beside a small button.
 */
@Composable
private fun ButtonMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    // Kept on screen until it has finished closing
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = expanded
    if (!visible.currentState && !visible.targetState) return
    val gap = with(LocalDensity.current) { MENU_GAP.roundToPx() }
    val position = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ) = IntOffset(
                x = anchorBounds.right - popupContentSize.width,
                y = anchorBounds.top - popupContentSize.height - gap
            )
        }
    }
    Popup(
        popupPositionProvider = position,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        // Grows from, and shrinks back into, the corner nearest the button
        val origin = TransformOrigin(1f, 1f)
        androidx.compose.animation.AnimatedVisibility(
            visibleState = visible,
            enter = fadeIn(tween(MENU_ANIMATION_MS)) + scaleIn(tween(MENU_ANIMATION_MS), initialScale = 0.85f, transformOrigin = origin),
            exit = fadeOut(tween(MENU_ANIMATION_MS)) + scaleOut(tween(MENU_ANIMATION_MS), targetScale = 0.85f, transformOrigin = origin)
        ) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = MaterialTheme.colorScheme.floating,
                shadowElevation = 6.dp
            ) {
                content()
            }
        }
    }
}

/** A menu item in one line: its title, and a count in a badge when there's anything to do. */
@Composable
private fun MenuItem(title: String, count: Int, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        if (count > 0) {
            Spacer(modifier = Modifier.width(8.dp))
            Badge { Text("$count") }
        }
    }
}

/**
 * The standings: the top ten first, then a header for each band of ranks after them; past
 * twenty-five, in one-line rows. Room at the bottom so the last row can scroll clear of the floating actions.
 */
@Composable
private fun RankingsList(uiState: RankingsUiState, onLogClick: (Int) -> Unit) {
    // Each row's rank sits over its trend in a narrow column, as wide as the widest of either
    val rankWidth = maxOf(
        rememberWidestTextWidth(uiState.ranked.map { "${it.rank}" }, rankStyle()),
        rememberWidestTextWidth(uiState.ranked.mapNotNull { trendText(it.trend) }, trendStyle())
    )
    val trendWidth = rememberWidestTextWidth(uiState.ranked.mapNotNull { trendText(it.trend) }, trendStyle())
    val compact = uiState.ranked.size > FULL_ROWS
    // One-line rows' scores in a column as wide as the widest, so the dates and trends beside
    // them line up from row to row
    val locale = currentLocale()
    val compactRows = uiState.ranked.filter { it.rank > FULL_ROWS }
    val scoreWidth = rememberWidestTextWidth(compactRows.map { formatScore(it.score, locale) }, compactScoreStyle())
    // Their visits' ages too: "5d" and "10mo" differ in width
    val dateWidth = rememberWidestTextWidth(compactRows.map { formatDateAgeShort(it.date) }, compactDateStyle())
    // Each item sets its own gap below: one-line rows sit closer together than the cards
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = FLOATING_PILL_CLEARANCE),
        modifier = Modifier.fillMaxSize()
    ) {
        if (uiState.logsToSettle > 0) {
            item(key = "settling") {
                SettlingNotice(
                    logged = uiState.settlingLogs - uiState.logsToSettle,
                    settlingLogs = uiState.settlingLogs,
                    modifier = Modifier
                        .animateItem()
                        .padding(bottom = ROW_GAP)
                )
            }
        }
        // Rows are keyed by log, so when ranks change they slide to their new places rather than
        // jump, and fade in or out as they join or leave
        var band: String? = null
        uiState.ranked.forEach { visit ->
            val visitBand = rankBand(visit.rank)
            if (visitBand != null && visitBand != band) {
                band = visitBand
                item(key = "band-$visitBand") {
                    SectionHeader(
                        text = visitBand,
                        modifier = Modifier
                            .animateItem()
                            .padding(top = 8.dp, bottom = ROW_GAP)
                    )
                }
            }
            item(key = "ranked-${visit.id}") {
                if (compact && visit.rank > FULL_ROWS) {
                    CompactRankedRow(
                        visit = visit,
                        rankWidth = rankWidth,
                        trendWidth = trendWidth,
                        dateWidth = dateWidth,
                        scoreWidth = scoreWidth,
                        onClick = { onLogClick(visit.id) },
                        modifier = Modifier
                            .animateItem()
                            .padding(bottom = COMPACT_ROW_GAP)
                    )
                } else {
                    RankedRow(
                        visit = visit,
                        rankWidth = rankWidth,
                        onClick = { onLogClick(visit.id) },
                        modifier = Modifier
                            .animateItem()
                            .padding(bottom = ROW_GAP)
                    )
                }
            }
        }
    }
}

/**
 * Over the standings while scores are still settling: a one-line header and how far along the
 * user is, opening on tap to say why scores shift as visits are logged. Gone once they've logged
 * [settlingLogs] visits.
 */
@Composable
private fun SettlingNotice(logged: Int, settlingLogs: Int, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(if (expanded) 0f else 180f, label = "settlingArrow")
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .clickable(
                role = Role.Button,
                onClickLabel = if (expanded) "Hide details" else "Show details"
            ) { expanded = !expanded }
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)
            .animateContentSize()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.info),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Scores are still settling",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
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
        if (expanded) {
            Text(
                text = "Until you've logged $settlingLogs visits, existing scores will slightly shift " +
                    "with each new log to more accurately reflect your rating patterns.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, end = 4.dp)
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 8.dp, end = 4.dp)
        ) {
            MatchupProgress(
                done = logged,
                total = settlingLogs,
                unit = "visits",
                fill = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "$logged/$settlingLogs",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                // The bar already says it to screen readers
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    }
}

/** The tab with nothing to show yet, in the app's empty-state style, over a sketch of the standings. */
@Composable
private fun RankingsEmptyState(
    title: String,
    text: String,
    note: String? = null,
    progress: (@Composable () -> Unit)? = null,
    action: String? = null,
    onAction: () -> Unit = {}
) {
    EmptyState(
        sketch = { PodiumSketch() },
        title = title,
        text = text,
        note = note,
        progress = progress,
        action = action,
        actionIcon = R.drawable.swords,
        onAction = onAction
    )
}

/**
 * A sketch of the standings: three placeholder rows outlined in gold, silver and bronze, their
 * text drawn as soft bars, fading down the list.
 */
@Composable
private fun PodiumSketch() {
    val bar = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.width(EmptyStateSketchWidth)
    ) {
        listOf(1, 2, 3).forEach { rank ->
            val medal = checkNotNull(medalColor(rank))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(1f - (rank - 1) * 0.2f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(medal.copy(alpha = MedalTint).compositeOver(MaterialTheme.colorScheme.card))
                    .border(BorderStroke(1.5.dp, medal), RoundedCornerShape(4.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                Text(text = "$rank", style = rankStyle(), color = medal)
                Spacer(modifier = Modifier.width(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                    SketchBar(widthFraction = 0.75f - rank * 0.1f, color = bar)
                    SketchBar(widthFraction = 0.4f, color = bar, height = 6.dp)
                }
                Spacer(modifier = Modifier.width(10.dp))
                SketchBar(widthFraction = 1f, color = bar, modifier = Modifier.width(28.dp))
            }
        }
    }
}

/** A ranked visit past the top twenty-five, in one line: rank and trend, name, how long ago, and score. */
@Composable
private fun CompactRankedRow(
    visit: RankedVisit,
    rankWidth: Dp,
    trendWidth: Dp,
    dateWidth: Dp,
    scoreWidth: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = currentLocale()
    ListCard(onClick = onClick, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            // The rank in the same column as the two-line rows' above, so ranks line up down the list
            Box(contentAlignment = Alignment.Center, modifier = Modifier.widthIn(min = rankWidth)) {
                Text(
                    text = "${visit.rank}",
                    style = rankStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
            // Its trend right beside it, in its own narrow column, as in a chart: arrows from the
            // left, the new-entry dot in the middle
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                contentAlignment = if (visit.trend == RankTrend.New) Alignment.Center else Alignment.CenterStart,
                modifier = Modifier.widthIn(min = trendWidth)
            ) {
                Trend(visit.trend)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = visit.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            // How long ago the visit was ("3w"), to leave the name more room; the full date is a tap
            // away. In a column as wide as the widest, right-aligned like the numbers beside it
            Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.widthIn(min = dateWidth)) {
                Text(
                    text = formatDateAgeShort(visit.date),
                    style = compactDateStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.widthIn(min = scoreWidth)) {
                Text(
                    text = formatScore(visit.score, locale),
                    style = compactScoreStyle(),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun compactDateStyle(): TextStyle = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")

@Composable
private fun compactScoreStyle(): TextStyle =
    MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")

// The band of ranks a header covers: "11–25", "26–50", "51–100", "101+". The top ten have none:
// their ranks and medals already say it, and #1 stays at the top of the screen.
private fun rankBand(rank: Int): String? = when {
    rank <= 10 -> null
    rank <= 25 -> "11\u201325"
    rank <= 50 -> "26\u201350"
    rank <= 100 -> "51\u2013100"
    else -> "101+"
}

@Composable
private fun RankedRow(visit: RankedVisit, rankWidth: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val locale = currentLocale()
    val medal = medalColor(visit.rank)
    TwoLineRow(
        onClick = onClick,
        modifier = modifier,
        // The top three outlined in their medal's color over a faint wash of it, their rank in it too
        border = medal?.let { BorderStroke(MedalBorderWidth, it) },
        containerColor = medal?.copy(alpha = MedalTint)?.compositeOver(MaterialTheme.colorScheme.card)
            ?: MaterialTheme.colorScheme.card,
        leftWidth = rankWidth,
        topLeft = {
            Text(
                text = "${visit.rank}",
                style = rankStyle(),
                color = medal ?: MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        },
        topMiddle = { VisitName(visit.name) },
        topRight = {
            Text(
                text = formatScore(visit.score, locale),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        bottomLeft = { Trend(visit.trend) },
        bottomMiddle = { VisitDate(visit.date) },
        bottomRight = { EloRecordText(record = visit.record, style = MaterialTheme.typography.labelMedium) }
    )
}

/**
 * A row in two lines that line up across it: on top the rank, name and score; under them the
 * trend, date and record. The rank stays put whether or not there's a trend.
 */
@Composable
private fun TwoLineRow(
    onClick: () -> Unit,
    leftWidth: Dp,
    topMiddle: @Composable () -> Unit,
    topRight: @Composable () -> Unit,
    bottomMiddle: @Composable () -> Unit,
    bottomRight: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    border: BorderStroke? = null,
    containerColor: Color = MaterialTheme.colorScheme.card,
    topLeft: @Composable () -> Unit,
    bottomLeft: @Composable () -> Unit
) {
    @Composable
    fun Line(left: @Composable () -> Unit, middle: @Composable () -> Unit, right: @Composable () -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The measured width is a minimum: a row grows rather than wrap if fonts measure wider
            Box(contentAlignment = Alignment.Center, modifier = Modifier.widthIn(min = leftWidth)) { left() }
            Spacer(modifier = Modifier.width(12.dp))
            Box(modifier = Modifier.weight(1f)) { middle() }
            Spacer(modifier = Modifier.width(12.dp))
            right()
        }
    }
    ListCard(onClick = onClick, modifier = modifier, border = border, containerColor = containerColor) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
            Line(topLeft, topMiddle, topRight)
            Line(bottomLeft, bottomMiddle, bottomRight)
        }
    }
}

@Composable
private fun VisitName(name: String) {
    Text(
        text = name,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun VisitDate(date: String) {
    Text(
        text = formatDateForDisplay(date),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1
    )
}

/** This week's move as text, for measuring: an arrow and the places; null when new (a dot) or unchanged. */
private fun trendText(trend: RankTrend): String? = when (trend) {
    RankTrend.New -> null
    is RankTrend.Moved -> if (trend.places == 0) null else "$ARROW_UP$THIN_SPACE${abs(trend.places)}"
}

@Composable
private fun trendStyle(): TextStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)

/**
 * This week's move: a small arrow and the places, up in green and down in red; a blue dot when
 * newly ranked (like Spotify's charts); nothing when unchanged.
 */
@Composable
private fun Trend(trend: RankTrend) {
    when (trend) {
        RankTrend.New -> Box(
            modifier = Modifier
                .size(NEW_DOT_SIZE)
                .clip(CircleShape)
                .background(AccentBlue)
                .semantics { contentDescription = "Newly ranked this week" }
        )
        is RankTrend.Moved -> {
            val places = trend.places
            if (places == 0) return
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontSize = ARROW_SCALE.em)) { append(if (places > 0) ARROW_UP else ARROW_DOWN) }
                    append("$THIN_SPACE${abs(places)}")
                },
                style = trendStyle(),
                color = if (places > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.semantics {
                    contentDescription = if (places > 0) "Up $places this week" else "Down ${-places} this week"
                }
            )
        }
    }
}

private fun medalColor(rank: Int): Color? = when (rank) {
    1 -> MedalGold
    2 -> MedalSilver
    3 -> MedalBronze
    else -> null
}

// Rank numbers in the app's number font, as an accent (they never have commas)
@Composable
private fun rankStyle(): TextStyle =
    MaterialTheme.typography.labelLarge.copy(fontFamily = numberFontFamily, fontWeight = FontWeight.Bold)

private const val ARROW_UP = "▲"
private const val ARROW_DOWN = "▼"
private const val THIN_SPACE = " "
// The arrows a little smaller than the number beside them
private const val ARROW_SCALE = 0.8f
// Below each two-line row and header, and below each one-line row
private val ROW_GAP = 8.dp
// The progress toward comparing, under the too-few-logs empty state
private val EMPTY_PROGRESS_WIDTH = 140.dp
private val COMPACT_ROW_GAP = 1.dp
// Two-line rows down to this rank, once the list is longer; one-line rows after
private const val FULL_ROWS = 25
// How much of the medal's color tints the top three rows
private val NEW_DOT_SIZE = 8.dp
// Between the menu and the button it opens from
private val MENU_GAP = 8.dp
private const val MENU_ANIMATION_MS = 120
