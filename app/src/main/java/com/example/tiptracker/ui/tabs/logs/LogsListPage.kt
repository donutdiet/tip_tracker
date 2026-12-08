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

@Composable
fun LogsListPage(
    uiState: LogsUiState,
    onLogClick: (Int) -> Unit,
    onOpenMap: () -> Unit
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

            uiState.logs.isEmpty() -> {
                Text(
                    text = "No logs saved",
                    style = MaterialTheme.typography.titleMedium
                )
            }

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
            onOpenMap = {}
        )
    }
}
