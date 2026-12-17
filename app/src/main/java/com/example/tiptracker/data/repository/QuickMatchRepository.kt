package com.example.tiptracker.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.example.tiptracker.data.SettingsKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A round of Quick match that was started (and paid for) but not finished: how many of its
 * matchups are [answered], and the [pair] on screen, if one was. [rematching] is whether the
 * user had gone on to rematches, and [moves] is for the results.
 */
@Serializable
data class QuickMatchRound(
    val answered: Int,
    val pair: Pair? = null,
    val rematching: Boolean = false,
    val moves: List<Move> = emptyList()
) {
    /** [rematchOf] is when they were last compared (epoch millis), if it's a rematch. */
    @Serializable
    data class Pair(val logAId: Int, val logBId: Int, val rematchOf: Long? = null)

    @Serializable
    data class Move(val logId: Int, val name: String, val before: Int, val after: Int)
}

/**
 * Keeps an unfinished Quick match round, so closing it partway doesn't waste its credit: opening
 * Quick match again goes on from the same pair.
 */
class QuickMatchRepository(private val dataStore: DataStore<Preferences>, scope: CoroutineScope) {

    private val rounds = dataStore.data.map { prefs ->
        prefs[SettingsKeys.QUICK_MATCH_ROUND]?.let { saved ->
            // One saved by a version with other fields is dropped
            runCatching { json.decodeFromString<QuickMatchRound>(saved) }.getOrNull()
        }
    }

    val unfinished: StateFlow<QuickMatchRound?> = rounds.stateIn(scope, SharingStarted.Eagerly, null)

    suspend fun load(): QuickMatchRound? = rounds.first()

    suspend fun save(round: QuickMatchRound) {
        dataStore.edit { it[SettingsKeys.QUICK_MATCH_ROUND] = json.encodeToString(round) }
    }

    suspend fun clear() {
        dataStore.edit { it.remove(SettingsKeys.QUICK_MATCH_ROUND) }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
