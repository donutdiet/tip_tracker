package com.example.tiptracker.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.example.tiptracker.data.SettingsKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Logs saved with a place picked from Google search before Google features need premium. */
const val TRIAL_GOOGLE_PICKS = 10

/** How long the post-trial upgrade banner stays hidden after it's dismissed. */
private const val UPGRADE_BANNER_SNOOZE_MS = 30L * 24 * 60 * 60 * 1000

/**
 * The free trial: Google search, "Show address" and the map stay unlocked until
 * [TRIAL_GOOGLE_PICKS] logs have been saved with a place picked from Google search. Picks from
 * past logs (which copy a place ID for free) and free-text logs don't count. The count never goes
 * down, so deleting logs doesn't free up trial picks.
 */
class TrialRepository(
    private val dataStore: DataStore<Preferences>,
    private val logRepository: LogRepository
) {
    /** Google picks saved so far; null until [seedIfNeeded] has run once. */
    val googlePicksUsed: Flow<Int?> = dataStore.data.map { prefs ->
        if (prefs[SettingsKeys.GOOGLE_PICKS_SEEDED] == true) prefs[SettingsKeys.GOOGLE_PICKS_USED] ?: 0
        else null
    }

    /**
     * Runs once, on the first launch of a version with the trial: starts the count at the number
     * of logs linked to a place. That overcounts (logs linked from history count too), but the
     * database can't tell those from Google picks. Fresh installs start at 0.
     */
    suspend fun seedIfNeeded() {
        if (dataStore.data.first()[SettingsKeys.GOOGLE_PICKS_SEEDED] == true) return
        val linkedLogs = logRepository.countLinkedLogs()
        dataStore.edit { prefs ->
            if (prefs[SettingsKeys.GOOGLE_PICKS_SEEDED] == true) return@edit
            prefs[SettingsKeys.GOOGLE_PICKS_USED] =
                maxOf(prefs[SettingsKeys.GOOGLE_PICKS_USED] ?: 0, linkedLogs)
            prefs[SettingsKeys.GOOGLE_PICKS_SEEDED] = true
        }
    }

    /**
     * Whether the post-trial upgrade banner should be hidden: it was dismissed less than
     * [UPGRADE_BANNER_SNOOZE_MS] ago. Checked when the value changes, so a banner dismissed 30
     * days ago comes back the next time the screen collects this.
     */
    val isUpgradeBannerSnoozed: Flow<Boolean> = dataStore.data.map { prefs ->
        val dismissedAt = prefs[SettingsKeys.UPGRADE_BANNER_DISMISSED_AT] ?: return@map false
        System.currentTimeMillis() - dismissedAt < UPGRADE_BANNER_SNOOZE_MS
    }

    suspend fun snoozeUpgradeBanner() {
        dataStore.edit { prefs ->
            prefs[SettingsKeys.UPGRADE_BANNER_DISMISSED_AT] = System.currentTimeMillis()
        }
    }

    /** Call after saving a log whose place was picked from Google search. */
    suspend fun recordGooglePick() {
        dataStore.edit { prefs ->
            prefs[SettingsKeys.GOOGLE_PICKS_USED] = (prefs[SettingsKeys.GOOGLE_PICKS_USED] ?: 0) + 1
        }
    }
}
