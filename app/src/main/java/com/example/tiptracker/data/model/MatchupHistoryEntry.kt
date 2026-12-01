package com.example.tiptracker.data.model

data class MatchupHistoryEntry(
    val id: Int,
    val opponentId: Int,
    val opponentName: String?,
    // yyyy-MM-dd; null when deleted, like the name
    val opponentVisitDate: String?,
    val opponentScore: Int,
    val result: Result,
    val scoreBefore: Int,
    val scoreAfter: Int,
    val createdAt: Long
) {
    val change: Int get() = scoreAfter - scoreBefore

    enum class Result { WIN, LOSS, DRAW }
}
