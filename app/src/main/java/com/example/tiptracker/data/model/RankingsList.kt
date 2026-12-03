package com.example.tiptracker.data.model

/** The Rankings tab's two lists: ranked visits by score, then those not ranked yet. */
data class RankingsList(
    val ranked: List<RankedVisit>,
    // Newest visit first; also the order Rank these goes through them
    val unranked: List<UnrankedVisit>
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

data class UnrankedVisit(
    val id: Int,
    val name: String,
    val date: String,
    // Matchups so far, as someone's opponent or partway through ranking
    val record: EloRecord
)

/** Where one log stands: whether it's ranked, its rank among the ranked logs and how many there are. */
data class EloStanding(
    val isRanked: Boolean,
    val rank: Int?,
    val rankedCount: Int
)
