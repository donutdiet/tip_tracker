package com.example.tiptracker.ui.features.settings

import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tiptracker.R
import com.example.tiptracker.utils.rememberLocationPermissionController
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsRoot(
    viewModel: SettingsViewModel = koinViewModel(),
    onBack: () -> Unit,
    onOpenPaywall: () -> Unit,
    onOpenCustomerCenter: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val locationPermission = rememberLocationPermissionController(
        asked = uiState.locationPermissionAsked,
        onAsked = { viewModel.onAction(SettingsAction.markLocationPermissionAsked) }
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                expandedHeight = 56.dp,
                title = { Text(text = "Settings", style = MaterialTheme.typography.headlineSmall) },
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
        SettingsPage(
            uiState = uiState,
            onAction = viewModel::onAction,
            locationStatus = locationPermission.status,
            onLocationClick = locationPermission::onClick,
            onPremiumClick = { if (uiState.isPremium == true) onOpenCustomerCenter() else onOpenPaywall() },
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        )
    }
}