package com.gokova.myanimelist.feature.profile.domain.repository

import kotlinx.coroutines.flow.Flow

interface AiSettingsRepository {
    val apiKey: Flow<String?>

    suspend fun saveKey(key: String)

    suspend fun clearKey()

    suspend fun testKey(key: String): Result<Unit>
}
