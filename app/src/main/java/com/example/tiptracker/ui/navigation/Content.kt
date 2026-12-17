package com.example.tiptracker.ui.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.navigation3.runtime.EntryProviderScope
import androidx.compose.ui.window.DialogProperties
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.DialogSceneStrategy
import com.example.tiptracker.ui.features.matchup.MatchupMode
import com.example.tiptracker.ui.features.matchup.MatchupRoot
import com.example.tiptracker.ui.features.matchuphistory.MatchupHistoryRoot
import com.example.tiptracker.ui.features.credits.CreditsRoot
import com.example.tiptracker.ui.features.editlog.EditLogRoot
import com.example.tiptracker.ui.features.logdetail.LogDetailRoot
import com.example.tiptracker.ui.features.logimagemanager.LogImageManagerRoot
import com.example.tiptracker.ui.features.map.MapRoot
import com.example.tiptracker.ui.features.premium.CustomerCenterRoot
import com.example.tiptracker.ui.features.premium.PaywallRoot
import com.example.tiptracker.ui.features.settings.SettingsRoot
import com.example.tiptracker.ui.features.unranked.UnrankedRoot
import com.example.tiptracker.ui.tabs.home.HomeRoot
import com.example.tiptracker.ui.tabs.logs.LogsRoot
import com.example.tiptracker.ui.tabs.profile.ProfileRoot
import com.example.tiptracker.ui.tabs.rankings.RankingsRoot

fun EntryProviderScope<NavKey>.tabEntries(
    openLogDetail: (Int) -> Unit,
    openLogSaved: (Int) -> Unit,
    openMap: () -> Unit,
    openNewLog: () -> Unit,
    openRankUnranked: () -> Unit,
    openUnranked: () -> Unit,
    openQuickMatch: () -> Unit,
    isRankingsCovered: () -> Boolean,
    snackbarHostState: SnackbarHostState
) {
    entry<TabKey.Logs> {
        LogsRoot(
            onLogClick = openLogDetail,
            onOpenMap = openMap,
            onNewLog = openNewLog
        )
    }

    entry<TabKey.Home> {
        HomeRoot(
            snackbarHostState = snackbarHostState,
            onLogSaved = openLogSaved
        )
    }

    entry<TabKey.Rankings> {
        RankingsRoot(
            onLogClick = openLogDetail,
            onRankUnranked = openRankUnranked,
            onOpenUnranked = openUnranked,
            onQuickMatch = openQuickMatch,
            isCovered = isRankingsCovered
        )
    }

    entry<TabKey.Profile> {
        ProfileRoot(
            onLogClick = openLogDetail,
            onNewLog = openNewLog
        )
    }
}

fun EntryProviderScope<NavKey>.rootEntries(
    navigateBack: () -> Unit,
    onLogDeleted: () -> Unit,
    onLogUpdated: () -> Unit,
    openEditPage: (Int) -> Unit,
    openImageManager: (Int) -> Unit,
    openLogDetail: (Int) -> Unit,
    openMatchup: (Int) -> Unit,
    openMatchupHistory: (Int) -> Unit,
    openRankUnranked: () -> Unit,
    isMatchupOpen: () -> Boolean,
    openPaywall: () -> Unit,
    openCustomerCenter: () -> Unit,
    openChangePlan: () -> Unit,
    onPlanChanged: () -> Unit,
    openCredits: () -> Unit,
    upgradeFromCredits: () -> Unit,
    snackbarHostState: SnackbarHostState
) {
    entry<RootKey.Settings> {
        SettingsRoot(
            onBack = navigateBack,
            onOpenPaywall = openPaywall,
            onOpenCustomerCenter = openCustomerCenter
        )
    }

    entry<RootKey.Paywall> {
        PaywallRoot(onClose = navigateBack)
    }

    entry<RootKey.CustomerCenter> {
        CustomerCenterRoot(onClose = navigateBack, onChangePlan = openChangePlan)
    }

    entry<RootKey.ChangePlan> {
        PaywallRoot(onClose = navigateBack, changingPlan = true, onPurchased = onPlanChanged)
    }

    entry<RootKey.LogDetail> { key ->
        LogDetailRoot(
            logId = key.id,
            onBack = navigateBack,
            onEdit = openEditPage,
            onManageImages = openImageManager,
            onRank = openMatchup,
            onOpenMatchups = openMatchupHistory,
            // Ranking from here would start matchups over the ones already open
            canStartMatchup = !isMatchupOpen(),
            snackbarHostState = snackbarHostState,
            onLogDeleted = onLogDeleted
        )
    }

    entry<RootKey.EditLog> { key ->
        EditLogRoot(
            logId = key.id,
            onBack = navigateBack,
            snackbarHostState = snackbarHostState,
            onLogUpdated = onLogUpdated
        )
    }

    entry<RootKey.Map> {
        MapRoot(
            onBack = navigateBack,
            onLogClick = openLogDetail
        )
    }

    // A dialog over the log's page, rather than a page of its own
    entry<RootKey.Matchup>(
        metadata = DialogSceneStrategy.dialog(DialogProperties(usePlatformDefaultWidth = false))
    ) { key ->
        MatchupRoot(
            mode = MatchupMode.Calibrate(key.logId),
            onClose = navigateBack,
            onOpenLog = openLogDetail
        )
    }

    entry<RootKey.RankUnranked>(
        metadata = DialogSceneStrategy.dialog(DialogProperties(usePlatformDefaultWidth = false))
    ) {
        MatchupRoot(
            mode = MatchupMode.RankUnranked,
            onClose = navigateBack,
            onOpenLog = openLogDetail
        )
    }

    entry<RootKey.Unranked> {
        UnrankedRoot(
            onBack = navigateBack,
            onOpenLog = openLogDetail,
            onRankAll = openRankUnranked
        )
    }

    entry<RootKey.QuickMatch>(
        metadata = DialogSceneStrategy.dialog(DialogProperties(usePlatformDefaultWidth = false))
    ) {
        MatchupRoot(
            mode = MatchupMode.QuickMatch,
            onClose = navigateBack,
            onOpenLog = openLogDetail,
            onOutOfCredits = openCredits
        )
    }

    entry<RootKey.Credits>(
        metadata = DialogSceneStrategy.dialog(DialogProperties(usePlatformDefaultWidth = false))
    ) {
        CreditsRoot(onClose = navigateBack, onUpgrade = upgradeFromCredits)
    }

    entry<RootKey.MatchupHistory> { key ->
        MatchupHistoryRoot(
            logId = key.logId,
            onBack = navigateBack,
            onOpenLog = openLogDetail
        )
    }

    entry<RootKey.LogImageManager> { key ->
        LogImageManagerRoot(
            logId = key.id,
            navigateBack = navigateBack,
            snackbarHostState = snackbarHostState
        )
    }
}