package com.example.tiptracker.data.model

/** A log's rating and its Elo now (null before it's seeded), for bringing Elo in line with ratings. */
data class LogRating(val id: Int, val rating: Double, val elo: Double?)
