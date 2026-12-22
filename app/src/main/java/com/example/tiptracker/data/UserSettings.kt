package com.example.tiptracker.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

object SettingsKeys {
    val DARK_MODE = booleanPreferencesKey("dark_mode")
    val TIP_PERCENT_PRESET_1 = intPreferencesKey("tip_percent_preset_1")
    val TIP_PERCENT_PRESET_2 = intPreferencesKey("tip_percent_preset_2")
    val LOCATION_PERMISSION_ASKED = booleanPreferencesKey("location_permission_asked")
    // The last ELO_REPLAY_VERSION (TipTracker.kt) every log's Elo was replayed for
    val ELO_REPLAY_VERSION = intPreferencesKey("elo_replay_version")
    // Logs saved with a place picked from Google search (the free trial); never goes down
    val GOOGLE_PICKS_USED = intPreferencesKey("google_picks_used")
    // Whether GOOGLE_PICKS_USED was seeded from existing linked logs (once, see TrialRepository)
    val GOOGLE_PICKS_SEEDED = booleanPreferencesKey("google_picks_seeded")
    // When the post-trial "Search Google Maps with Premium" banner was last dismissed (epoch ms)
    val UPGRADE_BANNER_DISMISSED_AT = longPreferencesKey("upgrade_banner_dismissed_at")
    // A free user's credits and the last Friday refill they include (epoch day); both unset while
    // premium (see CreditsRepository). Stored under neutral names, as "credits" may be renamed.
    val CREDIT_BALANCE = intPreferencesKey("match_balance")
    val CREDITS_REFILLED_ON = longPreferencesKey("match_balance_refilled_on")
    // A Quick match round closed partway, as JSON (see QuickMatchRepository)
    val QUICK_MATCH_ROUND = stringPreferencesKey("quick_match_round")
    // Whether the map groups nearby pins into numbered bubbles; unset means it does
    val MAP_GROUP_PINS = booleanPreferencesKey("map_group_pins")
}