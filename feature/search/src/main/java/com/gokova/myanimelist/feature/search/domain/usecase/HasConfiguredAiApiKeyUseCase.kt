package com.gokova.myanimelist.feature.search.domain.usecase

import com.gokova.myanimelist.feature.search.domain.repository.SearchRepository
import javax.inject.Inject

class HasConfiguredAiApiKeyUseCase
    @Inject
    constructor(
        private val repository: SearchRepository,
    ) {
        suspend operator fun invoke(): Boolean = repository.hasConfiguredAiApiKey()
    }
