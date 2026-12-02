package com.gokova.myanimelist.feature.franchise.data.mapper

import com.gokova.myanimelist.core.database.entity.AnimeEntity
import com.gokova.myanimelist.core.database.entity.AnimeRelationshipEntity
import com.gokova.myanimelist.core.database.model.UserAnimeListItem
import com.gokova.myanimelist.feature.franchise.domain.model.FranchiseAnimeInfo
import com.gokova.myanimelist.feature.franchise.domain.model.FranchiseRelation
import com.gokova.myanimelist.feature.franchise.domain.model.FranchiseUserEntry

object FranchiseEntityMapper {
    fun toDomain(entity: AnimeEntity): FranchiseAnimeInfo =
        FranchiseAnimeInfo(
            id = entity.id,
            title = entity.title,
            titleEnglish = entity.titleEnglish,
            posterMedium = entity.mainPictureMedium,
            posterLarge = entity.mainPictureLarge,
            mediaType = entity.mediaType,
            numEpisodes = entity.numEpisodes,
            startSeasonYear = entity.startSeasonYear,
        )

    fun toDomain(entity: AnimeRelationshipEntity): FranchiseRelation =
        FranchiseRelation(
            sourceAnimeId = entity.sourceAnimeId,
            targetAnimeId = entity.targetAnimeId,
            relationType = entity.relationType,
            relationTypeFormatted = entity.relationTypeFormatted,
        )

    fun toDomain(item: UserAnimeListItem): FranchiseUserEntry =
        FranchiseUserEntry(
            animeId = item.anime.id,
            userStatus = item.userAnime.status,
            episodesWatched = item.userAnime.numEpisodesWatched,
            isRewatching = item.userAnime.isRewatching,
        )
}
