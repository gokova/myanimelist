package com.gokova.myanimelist.feature.profile.domain.usecase

import com.gokova.myanimelist.feature.profile.domain.repository.AiSettingsRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ManageAiApiKeyUseCase
    @Inject
    constructor(
        private val aiSettingsRepository: AiSettingsRepository,
    ) {
        val apiKey: Flow<String?> = aiSettingsRepository.apiKey

        suspend fun saveKey(key: String) {
            aiSettingsRepository.saveKey(key)
        }

        suspend fun clearKey() {
            aiSettingsRepository.clearKey()
        }

        suspend fun testKey(key: String): Result<Unit> = aiSettingsRepository.testKey(key)
    }
