package com.example.tiptracker.ui.features.matchuphistory

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.tiptracker.data.model.EloRecord
import com.example.tiptracker.data.model.MatchupHistoryEntry
import com.example.tiptracker.ui.components.EloRecordText
import com.example.tiptracker.ui.components.ScoreChange
import com.example.tiptracker.ui.components.SectionHeader
import com.example.tiptracker.ui.components.rememberWidestTextWidth
import com.example.tiptracker.utils.currentLocale
import com.example.tiptracker.utils.formatDateNumeric
import com.example.tiptracker.utils.formatDayLabel
import com.example.tiptracker.utils.formatScore
import java.time.Instant
import java.time.ZoneId
import com.example.tiptracker.ui.components.IconMessage
import com.example.tiptracker.R

/**
 * A log's matchups: its Elo score and record, then each matchup newest first under the day it
 * happened. Tapping a matchup opens the opponent's page, unless it has been deleted.
 */
@Composable
fun MatchupHistoryPage(
    uiState: MatchupHistoryUiState,
    onOpenLog: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val fill = modifier.fillMaxSize()
    when {
        uiState.isLoading -> Box(contentAlignment = Alignment.Center, modifier = fill) {
            CircularProgressIndicator()
        }
        uiState.errorMessage != null -> Message(checkNotNull(uiState.errorMessage), fill)
        uiState.entries.isEmpty() -> Box(contentAlignment = Alignment.Center, modifier = fill) {
            IconMessage(
                icon = R.drawable.swords,
                title = "No matchups yet",
                text = "This visit's matchups show up here, newest first.",
                modifier = Modifier.padding(horizontal = 32.dp)
            )
        }
        else -> {
            val resultWidth = resultColumnWidth()
            val locale = currentLocale()
            // Grouped by the day they happened; already newest first
            val days = remember(uiState.entries) {
                uiState.entries.groupBy {
                    Instant.ofEpochMilli(it.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
                }
            }
            LazyColumn(modifier = fill, contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "summary") { Summary(score = uiState.score, record = uiState.record) }
                days.forEach { (day, entries) ->
                    item(key = "day-$day") {
                        DayHeader(formatDayLabel(entries.first().createdAt, locale))
                    }
                    itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                        if (index > 0) {
                            // Lined up with the names
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(start = ROW_PADDING + resultWidth + RESULT_GAP, end = ROW_PADDING)
                            )
                        }
                        MatchupRow(
                            entry = entry,
                            resultWidth = resultWidth,
                            onClick = if (entry.opponentName != null) ({ onOpenLog(entry.opponentId) }) else null
                        )
                    }
                }
            }
        }
    }
}

/** The log's Elo score now and its record, above the list. */
@Composable
private fun Summary(score: Int?, record: EloRecord) {
    val locale = currentLocale()
    Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)) {
        Text(
            text = "Elo score",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row {
            Text(
                text = score?.let { formatScore(it, locale) } ?: "—",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .weight(1f)
                    .alignByBaseline()
            )
            EloRecordText(
                record = record,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.alignByBaseline()
            )
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}

@Composable
private fun MatchupRow(entry: MatchupHistoryEntry, resultWidth: Dp, onClick: (() -> Unit)?) {
    val locale = currentLocale()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClickLabel = "Open log", onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = ROW_PADDING, vertical = 12.dp)
    ) {
        // A fixed width, the widest result's, so the names and dates line up
        ResultText(entry.result, modifier = Modifier.widthIn(min = resultWidth))
        Spacer(modifier = Modifier.width(RESULT_GAP))
        Column(modifier = Modifier.weight(1f)) {
            if (entry.opponentName != null) {
                Text(
                    text = entry.opponentName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = "Deleted log",
                    style = MaterialTheme.typography.titleSmall,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                // The opponent's visit, to tell visits to the same place apart, and its score going in.
                // Wraps when it doesn't fit, only after the separator: each part has non-breaking spaces
                text = listOfNotNull(
                    entry.opponentVisitDate?.let { "Visited\u00A0${formatDateNumeric(it)}" },
                    "Elo\u00A0${formatScore(entry.opponentScore, locale)}"
                ).joinToString("\u00A0\u00B7 "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        ScoreChange(
            before = entry.scoreBefore,
            after = entry.scoreAfter,
            changeStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        )
    }
}

/** The day the matchups under it happened. */
@Composable
private fun DayHeader(text: String) {
    SectionHeader(
        text = text,
        modifier = Modifier.padding(start = ROW_PADDING, end = ROW_PADDING, top = 16.dp, bottom = 4.dp)
    )
}

/** "Win", "Loss" or "Draw", colored like the record. */
@Composable
private fun ResultText(result: MatchupHistoryEntry.Result, modifier: Modifier = Modifier) {
    Text(
        text = result.label,
        style = resultStyle(),
        color = when (result) {
            MatchupHistoryEntry.Result.WIN -> MaterialTheme.colorScheme.primary
            MatchupHistoryEntry.Result.LOSS -> MaterialTheme.colorScheme.error
            MatchupHistoryEntry.Result.DRAW -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        maxLines = 1,
        softWrap = false,
        modifier = modifier
    )
}

/** The width of the widest result label at the current font size. */
@Composable
private fun resultColumnWidth(): Dp =
    rememberWidestTextWidth(MatchupHistoryEntry.Result.entries.map { it.label }, resultStyle())

private val MatchupHistoryEntry.Result.label: String
    get() = when (this) {
        MatchupHistoryEntry.Result.WIN -> "Win"
        MatchupHistoryEntry.Result.LOSS -> "Loss"
        MatchupHistoryEntry.Result.DRAW -> "Draw"
    }

@Composable
private fun resultStyle(): TextStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)

@Composable
private fun Message(text: String, modifier: Modifier) {
    Box(contentAlignment = Alignment.Center, modifier = modifier.padding(32.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private val ROW_PADDING = 16.dp
private val RESULT_GAP = 12.dp
