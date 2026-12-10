package com.example.tiptracker.ui.features.matchuphistory

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tiptracker.R
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * A log's matchups, newest first: each opponent, the result, and how the log's Elo score moved.
 * Tapping a matchup opens the opponent's page, unless it has been deleted.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchupHistoryRoot(
    logId: Int,
    onBack: () -> Unit,
    onOpenLog: (Int) -> Unit,
    viewModel: MatchupHistoryViewModel = koinViewModel(parameters = { parametersOf(logId) })
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "Matchups", style = MaterialTheme.typography.headlineSmall)
                        if (uiState.name.isNotEmpty()) {
                            Text(
                                text = uiState.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = "Back"
                        )
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        MatchupHistoryPage(
            uiState = uiState,
            onOpenLog = onOpenLog,
            modifier = Modifier.padding(innerPadding)
        )
    }
}
