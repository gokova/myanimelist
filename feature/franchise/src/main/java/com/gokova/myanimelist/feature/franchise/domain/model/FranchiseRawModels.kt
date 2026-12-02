package com.gokova.myanimelist.feature.franchise.domain.model

data class FranchiseAnimeInfo(
    val id: Long,
    val title: String,
    val titleEnglish: String?,
    val posterMedium: String?,
    val posterLarge: String?,
    val mediaType: String?,
    val numEpisodes: Int?,
    val startSeasonYear: Int?,
)

data class FranchiseRelation(
    val sourceAnimeId: Long,
    val targetAnimeId: Long,
    val relationType: String,
    val relationTypeFormatted: String,
)

data class FranchiseUserEntry(
    val animeId: Long,
    val userStatus: String,
    val episodesWatched: Int,
    val isRewatching: Boolean,
)
