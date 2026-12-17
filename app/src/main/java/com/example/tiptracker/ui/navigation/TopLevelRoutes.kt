package com.example.tiptracker.ui.navigation

import androidx.navigation3.runtime.NavKey
import com.example.tiptracker.R
import kotlinx.serialization.Serializable

@Serializable sealed interface RootKey : NavKey {
    @Serializable data object Root : RootKey  // Contains bottom nav bar tabs

    // Full screen pages
    @Serializable data object Settings : RootKey

    @Serializable data object Paywall : RootKey

    @Serializable data object ChangePlan : RootKey

    @Serializable data object CustomerCenter : RootKey

    @Serializable data class LogDetail(val id: Int) : RootKey

    @Serializable data class EditLog(val id: Int) : RootKey

    @Serializable data class LogImageManager(val id: Int) : RootKey

    @Serializable data object Map : RootKey

    @Serializable data class Matchup(val logId: Int) : RootKey

    @Serializable data object RankUnranked : RootKey

    @Serializable data object QuickMatch : RootKey

    @Serializable data object Credits : RootKey

    @Serializable data object Unranked : RootKey

    @Serializable data class MatchupHistory(val logId: Int) : RootKey
}

@Serializable sealed interface TabKey : NavKey {
    @Serializable data object Logs : TabKey
    @Serializable data object Home : TabKey
    @Serializable data object Rankings : TabKey
    @Serializable data object Profile : TabKey
}

data class NavBarItem(
    val iconRes: Int,
    val description: String,
    val position: Int
)

// In the order they appear: New first, where the starting screen is expected
val TOP_LEVEL_ROUTES = mapOf<NavKey, NavBarItem>(
    TabKey.Home to NavBarItem(iconRes = R.drawable.add, description = "New", 0),
    TabKey.Logs to NavBarItem(iconRes = R.drawable.list, description = "Logs", 1),
    TabKey.Rankings to NavBarItem(iconRes = R.drawable.leaderboard, description = "Rankings", 2),
    TabKey.Profile to NavBarItem(iconRes = R.drawable.person, description = "Profile", 3)
)