package com.example.tiptracker.data.model

/** The Rankings tab's two lists: ranked visits by score, then those not ranked yet. */
data class RankingsList(
    val ranked: List<RankedVisit>,
    // Newest visit first; also the order Rank all goes through them
    val unranked: List<UnrankedVisit>,
    // How many matchups make a log ranked
    val matchupsToRank: Int
)

data class RankedVisit(
    val id: Int,
    val name: String,
    // yyyy-MM-dd
    val date: String,
    val score: Int,
    val rank: Int,
    val trend: RankTrend,
    val record: EloRecord
)

/** A log not ranked yet, and how many matchups it has had toward being ranked. */
data class UnrankedVisit(val id: Int, val name: String, val date: String, val matchups: Int)

/**
 * Where one log stands: whether it's ranked, its rank among the ranked logs and how many there
 * are, and how many matchups make a log ranked.
 */
data class EloStanding(
    val isRanked: Boolean,
    val rank: Int?,
    val rankedCount: Int,
    val matchupsToRank: Int
)
