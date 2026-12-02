package com.gokova.myanimelist.feature.franchise.domain.usecase

import com.gokova.myanimelist.feature.franchise.domain.model.FranchiseGraph
import com.gokova.myanimelist.feature.franchise.domain.repository.FranchiseRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetFranchiseGraphUseCase
    @Inject
    constructor(
        private val repository: FranchiseRepository,
    ) {
        operator fun invoke(rootAnimeId: Long): Flow<FranchiseGraph> =
            repository.observeFranchiseGraph(rootAnimeId)
    }
