package com.example.tiptracker.ui.features.premium

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tiptracker.R
import org.koin.androidx.compose.koinViewModel

private const val PLAY_SUBSCRIPTIONS_URL = "https://play.google.com/store/account/subscriptions"

/** The premium user's plan: what it is, changing it, managing it in Google Play, and restoring. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanRoot(
    viewModel: PlanViewModel = koinViewModel(),
    onBack: () -> Unit,
    onChangePlan: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }
    // Also on coming back from Google Play, where the subscription may have been cancelled
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    // Premium ran out while this was open, so there's no plan to show
    LaunchedEffect(uiState.isPremium) {
        if (uiState.isPremium == false) onBack()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                expandedHeight = 56.dp,
                title = { Text(text = "Your plan", style = MaterialTheme.typography.headlineSmall) },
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
        }
    ) { innerPadding ->
        val plan = uiState.plan ?: return@Scaffold
        PlanPage(
            plan = plan,
            isRestoring = uiState.isRestoring,
            onChangePlan = onChangePlan,
            onManageInPlay = {
                // Throws if nothing on the phone can open links
                runCatching { uriHandler.openUri(plan.subscription?.manageUrl ?: PLAY_SUBSCRIPTIONS_URL) }
            },
            onRestore = viewModel::restore,
            modifier = Modifier.padding(innerPadding)
        )
    }
}
