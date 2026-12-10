package com.example.tiptracker.ui.tabs.logs

import com.example.tiptracker.ui.components.FLOATING_PILL_CLEARANCE
import com.example.tiptracker.ui.components.FloatingPill
import com.example.tiptracker.ui.components.LogCard
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.tiptracker.R
import com.example.tiptracker.data.entity.Log
import com.example.tiptracker.ui.theme.TipTrackerTheme
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import com.example.tiptracker.ui.components.EmptyState
import com.example.tiptracker.ui.components.EmptyStateSketchWidth
import com.example.tiptracker.ui.components.SketchBar
import com.example.tiptracker.ui.theme.card

@Composable
fun LogsListPage(
    uiState: LogsUiState,
    onLogClick: (Int) -> Unit,
    onOpenMap: () -> Unit,
    onNewLog: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when {
            uiState.isLoading -> {
                CircularProgressIndicator()
            }

            uiState.errorMessage != null -> {
                Text(
                    text = uiState.errorMessage,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            uiState.logs.isEmpty() -> EmptyState(
                sketch = { LogsSketch() },
                title = "No logs yet",
                text = "Log a restaurant visit to keep track of what you spent, what you tipped and, " +
                    "what you thought of it.",
                action = "Log a visit",
                actionIcon = R.drawable.add,
                onAction = onNewLog
            )

            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    // Room below the last log so it can scroll clear of the Map button
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = FLOATING_PILL_CLEARANCE
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.logs, key = { it.id }) { log ->
                        LogCard(log = log, onClick = { onLogClick(log.id) })
                    }
                }
                FloatingPill(
                    text = "Map",
                    icon = R.drawable.map,
                    onClick = onOpenMap,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp)
                )
            }
        }
    }
}

/** A sketch of the list to come: three log cards, their text drawn as soft bars, fading down. */
@Composable
private fun LogsSketch() {
    val bar = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.width(EmptyStateSketchWidth)
    ) {
        listOf(0.55f, 0.7f, 0.45f).forEachIndexed { index, nameWidth ->
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(1f - index * 0.25f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.card)
                    .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(4.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                // Name and total, then the stats and date
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SketchBar(widthFraction = nameWidth, color = bar)
                    Spacer(modifier = Modifier.weight(1f))
                    SketchBar(widthFraction = 1f, color = bar, modifier = Modifier.width(36.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(3) { SketchBar(widthFraction = 1f, color = bar, height = 6.dp, modifier = Modifier.width(18.dp)) }
                    Spacer(modifier = Modifier.weight(1f))
                    SketchBar(widthFraction = 1f, color = bar, height = 6.dp, modifier = Modifier.width(48.dp))
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun LogsListPagePreview() {
    TipTrackerTheme {
        LogsListPage(
            uiState = LogsUiState(
                isLoading = false,
                logs = listOf(
                    Log(
                        id = 1,
                        bill = 132.19,
                        tipPercent = 15.0,
                        total = 152.02,
                        partySize = 2,
                        restaurantName = "The Pearl sd flsdkfj sdlkfj sldfkj sdlfksdj flksdj fdsl",
                        review = "goysters",
                        rating = 8.6,
                        date = "2023-07-09"
                    ),
                    Log(
                        id = 2,
                        bill = 45.50,
                        tipPercent = 20.0,
                        total = 54.60,
                        partySize = 1,
                        restaurantName = "Taco Bell",
                        review = "Fast",
                        rating = 5.0,
                        date = "2023-07-10"
                    )
                )
            ),
            onLogClick = {},
            onOpenMap = {},
            onNewLog = {}
        )
    }
}
