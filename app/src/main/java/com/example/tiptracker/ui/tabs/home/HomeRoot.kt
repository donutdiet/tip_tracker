package com.example.tiptracker.ui.tabs.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.tiptracker.data.repository.GoogleAccess
import com.example.tiptracker.ui.components.PlaceNameDialog
import com.example.tiptracker.ui.features.premium.GoogleAccessNotice
import com.example.tiptracker.ui.features.premium.LocalOpenPaywall
import com.example.tiptracker.ui.features.premium.collectGoogleAccess
import com.example.tiptracker.ui.tabs.home.pages.ReviewPage
import com.example.tiptracker.ui.tabs.home.pages.TipCalculatorPage
import com.example.tiptracker.utils.ObserveAsEvents
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun HomeRoot(
    viewModel: HomeViewModel = koinViewModel(),
    snackbarHostState: SnackbarHostState,
    onLogSaved: (Int) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var currentPage by rememberSaveable { mutableIntStateOf(0) }
    var isResettingOnSave by remember { mutableStateOf(false) } // Scuffed, only used for transition management
    val snackbarScope = rememberCoroutineScope()
    val googleAccess = collectGoogleAccess()
    val openPaywall = LocalOpenPaywall.current

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is HomeEvent.ShowError -> {
                snackbarScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(event.message)
                }
            }

            is HomeEvent.LogSaved -> {
                isResettingOnSave = true
                currentPage = 0
                onLogSaved(event.logId)
            }
        }
    }

    BackHandler(enabled = currentPage > 0) {
        currentPage = 0
    }

    uiState.placeNamePrompt?.let { prompt ->
        PlaceNameDialog(
            prompt = prompt,
            onSave = { viewModel.onAction(HomeAction.onPlaceNameChosen(it)) },
            onCancel = { viewModel.onAction(HomeAction.onPlaceNameCancel) }
        )
    }

    AnimatedContent(
        targetState = currentPage,
        transitionSpec = {
            if (isResettingOnSave) {
                isResettingOnSave = false
                EnterTransition.None togetherWith ExitTransition.None
            } else if (targetState > initialState) {
                // Going forward through the form.
                slideInVertically { it } + fadeIn() togetherWith
                        slideOutVertically { -it } + fadeOut()
            } else {
                // Going backward through the form.
                slideInVertically { -it } + fadeIn() togetherWith
                        slideOutVertically { it } + fadeOut()
            }
        }
    ) { page ->
        when (page) {
            0 -> {
                TipCalculatorPage(
                    uiState = uiState,
                    onAction = viewModel::onAction,
                    onContinue = { currentPage = 1 }
                )
            }

            1 -> {
                ReviewPage(
                    uiState = uiState,
                    onAction = viewModel::onAction,
                    onBack = { currentPage = 0 },
                    googleLocked = googleAccess == GoogleAccess.Locked,
                    onUpgrade = openPaywall,
                    header = { GoogleAccessNotice(modifier = Modifier.padding(bottom = 12.dp)) }
                )
            }
        }
    }
}