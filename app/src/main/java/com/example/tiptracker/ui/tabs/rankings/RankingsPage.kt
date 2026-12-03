package com.example.tiptracker.ui.tabs.rankings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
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
import com.example.tiptracker.data.model.UnrankedVisit
import com.example.tiptracker.ui.components.EloRecordText
import com.example.tiptracker.ui.components.IconMessage
import com.example.tiptracker.ui.components.ListCard
import com.example.tiptracker.ui.components.SectionHeader
import com.example.tiptracker.ui.components.rememberWidestTextWidth
import com.example.tiptracker.ui.theme.MedalBronze
import com.example.tiptracker.ui.theme.MedalGold
import com.example.tiptracker.ui.theme.MedalSilver
import com.example.tiptracker.ui.theme.AccentBlue
import com.example.tiptracker.ui.theme.card
import com.example.tiptracker.ui.theme.numberFontFamily
import com.example.tiptracker.utils.currentLocale
import com.example.tiptracker.utils.formatDateForDisplay
import com.example.tiptracker.utils.formatScore
import kotlin.math.abs

/**
 * Ranked visits by Elo score, the top three outlined in gold, silver and bronze, each with how
 * its rank moved this week. Then the visits not ranked yet, with a button to rank them. With too
 * few logs, what ranking is and what it needs.
 */
@Composable
fun RankingsPage(
    uiState: RankingsUiState,
    onLogClick: (Int) -> Unit,
    onRankUnranked: () -> Unit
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
            uiState.logsNeeded > 0 -> IconMessage(
                icon = R.drawable.leaderboard,
                title = "Rank your visits",
                text = "Pick the better of two visits, a few at a time, and your visits get ranked by " +
                    "an Elo score. Log ${uiState.logsNeeded} more " +
                    "${if (uiState.logsNeeded == 1) "visit" else "visits"} to start ranking.",
                modifier = Modifier.padding(horizontal = 32.dp)
            )
            else -> RankingsList(uiState = uiState, onLogClick = onLogClick, onRankUnranked = onRankUnranked)
        }
    }
}

@Composable
private fun RankingsList(
    uiState: RankingsUiState,
    onLogClick: (Int) -> Unit,
    onRankUnranked: () -> Unit
) {
    // Each row's rank sits over its trend in a narrow column, as wide as the widest of either
    val rankWidth = maxOf(
        rememberWidestTextWidth(uiState.ranked.map { "${it.rank}" }, rankStyle()),
        rememberWidestTextWidth(uiState.ranked.mapNotNull { trendText(it.trend) }, trendStyle())
    )
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Rows are keyed by log, so when ranks change they slide to their new places rather than
        // jump, and fade in or out as they join or leave a section
        items(uiState.ranked, key = { "ranked-${it.id}" }) { visit ->
            RankedRow(
                visit = visit,
                rankWidth = rankWidth,
                onClick = { onLogClick(visit.id) },
                modifier = Modifier.animateItem()
            )
        }
        if (uiState.unranked.isNotEmpty()) {
            item(key = "unranked-header") {
                UnrankedHeader(
                    topPadding = if (uiState.ranked.isEmpty()) 0.dp else 16.dp,
                    onRankUnranked = onRankUnranked,
                    modifier = Modifier.animateItem()
                )
            }
            items(uiState.unranked, key = { "unranked-${it.id}" }) { visit ->
                UnrankedRow(visit = visit, onClick = { onLogClick(visit.id) }, modifier = Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun RankedRow(visit: RankedVisit, rankWidth: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val locale = currentLocale()
    val medal = medalColor(visit.rank)
    TwoLineRow(
        onClick = onClick,
        modifier = modifier,
        // The top three outlined in their medal's color over a faint wash of it, their rank in it too
        border = medal?.let { BorderStroke(MEDAL_BORDER_WIDTH, it) },
        containerColor = medal?.copy(alpha = MEDAL_TINT)?.compositeOver(MaterialTheme.colorScheme.card)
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
 * trend, date and record. The rank stays put whether or not there's a trend. [leftWidth] null
 * leaves out the left column.
 */
@Composable
private fun TwoLineRow(
    onClick: () -> Unit,
    leftWidth: Dp?,
    topMiddle: @Composable () -> Unit,
    topRight: @Composable () -> Unit,
    bottomMiddle: @Composable () -> Unit,
    bottomRight: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    border: BorderStroke? = null,
    containerColor: Color = MaterialTheme.colorScheme.card,
    topLeft: @Composable () -> Unit = {},
    bottomLeft: @Composable () -> Unit = {}
) {
    @Composable
    fun Line(left: @Composable () -> Unit, middle: @Composable () -> Unit, right: @Composable () -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leftWidth != null) {
                // The measured width is a minimum: a row grows rather than wrap if fonts measure wider
                Box(contentAlignment = Alignment.Center, modifier = Modifier.widthIn(min = leftWidth)) { left() }
                Spacer(modifier = Modifier.width(12.dp))
            }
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
private fun UnrankedHeader(topPadding: Dp, onRankUnranked: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(top = topPadding)) {
        SectionHeader("Not ranked yet")
        Text(
            text = "Ranking a visit takes 3 quick matchups.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp)
        )
        FilledTonalButton(
            onClick = onRankUnranked,
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(48.dp)
        ) {
            Text("Rank these", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun UnrankedRow(visit: UnrankedVisit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TwoLineRow(
        onClick = onClick,
        modifier = modifier,
        leftWidth = null,
        topMiddle = { VisitName(visit.name) },
        topRight = {
            Text(
                text = "Unranked",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        bottomMiddle = { VisitDate(visit.date) },
        // Its matchups so far, as someone's opponent or partway through ranking
        bottomRight = {
            if (visit.record.matchups > 0) {
                EloRecordText(record = visit.record, style = MaterialTheme.typography.labelMedium)
            }
        }
    )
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
private val MEDAL_BORDER_WIDTH = 2.dp
// How much of the medal's color tints the top three rows
private const val MEDAL_TINT = 0.08f
private val NEW_DOT_SIZE = 8.dp
