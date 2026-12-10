package com.example.tiptracker.ui.features.unranked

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tiptracker.R
import com.example.tiptracker.data.model.UnrankedVisit
import com.example.tiptracker.ui.components.IconMessage
import com.example.tiptracker.ui.components.ListCard
import com.example.tiptracker.ui.components.MatchupProgress
import com.example.tiptracker.utils.formatDateForDisplay

/**
 * The logs not ranked yet, newest first, each with how far it is toward being ranked and
 * opening its page; Rank all across the bottom. With none left, says everything's ranked.
 */
@Composable
fun UnrankedPage(
    uiState: UnrankedUiState,
    onOpenLog: (Int) -> Unit,
    onRankAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(contentAlignment = Alignment.Center, modifier = modifier.fillMaxSize()) {
        when {
            uiState.isLoading -> CircularProgressIndicator()
            uiState.errorMessage != null -> Text(
                text = uiState.errorMessage,
                style = MaterialTheme.typography.bodyMedium
            )
            uiState.visits.isEmpty() -> IconMessage(
                icon = R.drawable.leaderboard,
                title = "Everything's ranked",
                text = "New logs show up here until they've had their matchups.",
                modifier = Modifier.padding(horizontal = 32.dp)
            )
            else -> Column(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    // Logs leave as they get ranked
                    items(uiState.visits, key = { it.id }) { visit ->
                        UnrankedRow(
                            visit = visit,
                            matchupsToRank = uiState.matchupsToRank,
                            onClick = { onOpenLog(visit.id) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
                // The page's purpose, across the bottom
                Button(
                    onClick = onRankAll,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        .height(RANK_ALL_HEIGHT)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.swords),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Rank all ${uiState.visits.size}",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
        }
    }
}

/** An unranked log: its name and date, and how many of the matchups it needs it has had. */
@Composable
private fun UnrankedRow(
    visit: UnrankedVisit,
    matchupsToRank: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ListCard(onClick = onClick, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = visit.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatDateForDisplay(visit.date),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            MatchupProgress(done = visit.matchups, total = matchupsToRank)
        }
    }
}

private val RANK_ALL_HEIGHT = 52.dp
