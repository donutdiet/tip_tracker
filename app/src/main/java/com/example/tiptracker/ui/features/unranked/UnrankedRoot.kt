package com.example.tiptracker.ui.features.unranked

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tiptracker.R
import org.koin.androidx.compose.koinViewModel

/** The logs not ranked yet, opened from the Rankings tab, with Rank all. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnrankedRoot(
    onBack: () -> Unit,
    onOpenLog: (Int) -> Unit,
    onRankAll: () -> Unit,
    viewModel: UnrankedViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                expandedHeight = 56.dp,
                title = { Text(text = "Unranked Logs", style = MaterialTheme.typography.headlineSmall) },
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
        UnrankedPage(
            uiState = uiState,
            onOpenLog = onOpenLog,
            onRankAll = onRankAll,
            modifier = Modifier.padding(innerPadding)
        )
    }
}
