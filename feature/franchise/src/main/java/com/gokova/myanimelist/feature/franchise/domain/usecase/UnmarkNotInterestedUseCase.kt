package com.gokova.myanimelist.feature.franchise.domain.usecase

import com.gokova.myanimelist.feature.franchise.domain.repository.FranchiseRepository
import javax.inject.Inject

class UnmarkNotInterestedUseCase
    @Inject
    constructor(
        private val repository: FranchiseRepository,
    ) {
        suspend operator fun invoke(animeId: Long): Result<Unit> =
            repository.unmarkNotInterested(animeId)
    }
