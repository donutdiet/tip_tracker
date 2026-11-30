package com.example.tiptracker.data.model

/** How a log's Elo score moved over its last few matchups, the earliest at [since] (epoch millis). */
data class EloTrend(val change: Int, val since: Long)
