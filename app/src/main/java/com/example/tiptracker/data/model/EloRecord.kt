package com.example.tiptracker.data.model

/** A log's matchup results: how many it won, lost and drew. */
data class EloRecord(val wins: Int = 0, val losses: Int = 0, val draws: Int = 0) {
    val matchups: Int get() = wins + losses + draws
}
