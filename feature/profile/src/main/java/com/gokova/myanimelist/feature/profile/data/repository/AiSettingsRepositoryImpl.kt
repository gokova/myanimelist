package com.gokova.myanimelist.feature.profile.data.repository

import com.gokova.myanimelist.core.ai.client.AiSearchClient
import com.gokova.myanimelist.core.datastore.AiPreferences
import com.gokova.myanimelist.feature.profile.domain.repository.AiSettingsRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiSettingsRepositoryImpl
    @Inject
    constructor(
        private val aiPreferences: AiPreferences,
        private val aiSearchClient: AiSearchClient,
    ) : AiSettingsRepository {
        override val apiKey: Flow<String?> = aiPreferences.geminiApiKey

        override suspend fun saveKey(key: String) {
            aiPreferences.setGeminiApiKey(key)
        }

        override suspend fun clearKey() {
            aiPreferences.clearGeminiApiKey()
        }

        override suspend fun testKey(key: String): Result<Unit> = aiSearchClient.validateApiKey(key)
    }
