package com.example.tiptracker.ui.features.logdetail

import androidx.compose.material3.FabPosition
import com.example.tiptracker.ui.features.premium.collectGoogleAccess
import com.example.tiptracker.ui.features.premium.LocalOpenPaywall
import com.example.tiptracker.data.repository.GoogleAccess
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tiptracker.R
import com.example.tiptracker.ui.components.ConfirmationDialog
import com.example.tiptracker.data.helper.ImageStorageHelper
import com.example.tiptracker.utils.ObserveAsEvents
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogDetailRoot(
    logId: Int,
    onBack: () -> Unit,
    onEdit: (Int) -> Unit,
    onManageImages: (Int) -> Unit,
    onRank: (Int) -> Unit,
    onOpenMatchups: (Int) -> Unit,
    onLogDeleted: () -> Unit,
    snackbarHostState: SnackbarHostState,
    canStartMatchup: Boolean = true,
    viewModel: LogDetailViewModel = koinViewModel(parameters = { parametersOf(logId) })
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val addressLocked = collectGoogleAccess() == GoogleAccess.Locked
    val openPaywall = LocalOpenPaywall.current
    val imageFiles = remember(uiState.images, context) {
        uiState.images.map { image ->
            ImageStorageHelper.resolveStoredImageFile(context.filesDir, image.filePath)
        }
    }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is LogDetailEvent.LogDeleted -> {
                onLogDeleted()
            }
            is LogDetailEvent.ShowError -> {
                snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    val showTopBarTitle by remember {
        derivedStateOf { scrollBehavior.state.contentOffset < -85f }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                expandedHeight = 56.dp,
                title = {
                    AnimatedVisibility(
                        visible = showTopBarTitle,
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 }
                    ) {
                        Text(
                            text = uiState.restaurantName,
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = "Navigate back to log list"
                        )
                    }
                },
                actions = {
                    if(!uiState.isLoading && !uiState.isNotFound && uiState.errorMessage == null) {
                        IconButton(onClick = { onEdit(logId) }) {
                            Icon(
                                painter = painterResource(R.drawable.edit),
                                contentDescription = "Edit"
                            )
                        }
                        IconButton(
                            onClick = { showDeleteConfirmation = true },
                            enabled = !uiState.isDeleting
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.delete),
                                contentDescription = "Delete"
                            )
                        }
                    }
                }
            )
        },
        // The log's actions float over the page, always open
        floatingActionButton = {
            if (!uiState.isLoading && !uiState.isNotFound && uiState.errorMessage == null) {
                HorizontalFloatingToolbar(
                    expanded = true,
                    floatingActionButton = {
                        // The toolbar in Material's standard color; the button in primary, as before
                        FloatingToolbarDefaults.StandardFloatingActionButton(
                            onClick = { onManageImages(logId) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.image),
                                contentDescription = "Manage images"
                            )
                        }
                    }
                ) {
                    // Greyed out until the log's first matchup, but still tappable, to say why
                    val hasMatchups = uiState.record.matchups > 0
                    IconButton(
                        onClick = {
                            if (hasMatchups) {
                                onOpenMatchups(logId)
                            } else {
                                scope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(
                                        if (uiState.logsNeededToCompare == 0) {
                                            "No matchups yet. Rank this visit to start its history."
                                        } else {
                                            "No matchups yet. Ranking needs at least ${uiState.minLogsToCompare} logs."
                                        }
                                    )
                                }
                            }
                        },
                        colors = IconButtonDefaults.iconButtonColors(
                            contentColor = if (hasMatchups) {
                                LocalContentColor.current
                            } else {
                                LocalContentColor.current.copy(alpha = DISABLED_ALPHA)
                            }
                        )
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.swords),
                            contentDescription = if (hasMatchups) "Matchups" else "Matchups, none yet"
                        )
                    }
                }
            }
        },
        floatingActionButtonPosition = FabPosition.End
    ) { innerPadding ->
        LogDetailPage(
            uiState = uiState,
            imageFiles = imageFiles,
            modifier = Modifier.padding(innerPadding),
            onShowPlaceAddress = if (addressLocked) openPaywall else {
                { viewModel.onAction(LogDetailAction.ShowPlaceAddress) }
            },
            addressLocked = addressLocked,
            onRank = { onRank(logId) },
            canStartMatchup = canStartMatchup
        )
    }

    if (showDeleteConfirmation) {
        ConfirmationDialog(
            title = "Delete log?",
            message = "This log and its photos will be permanently deleted. This can't be undone.",
            confirmText = "Delete",
            dismissText = "Cancel",
            onConfirm = {
                showDeleteConfirmation = false
                viewModel.onAction(LogDetailAction.Delete)
            },
            onDismiss = { showDeleteConfirmation = false },
            icon = R.drawable.delete,
            destructive = true,
            enabled = !uiState.isDeleting
        )
    }
}

// Material's opacity for disabled content
private const val DISABLED_ALPHA = 0.38f
