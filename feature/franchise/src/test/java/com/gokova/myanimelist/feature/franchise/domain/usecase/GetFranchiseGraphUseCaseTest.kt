package com.gokova.myanimelist.feature.franchise.domain.usecase

import com.gokova.myanimelist.feature.franchise.domain.model.FranchiseGraph
import com.gokova.myanimelist.feature.franchise.domain.repository.FranchiseRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class GetFranchiseGraphUseCaseTest {
    @Test
    fun `invoke delegates to repository observeFranchiseGraph`() =
        runTest {
            val expectedGraph =
                FranchiseGraph(
                    originAnimeId = 42L,
                    nodes = emptyMap(),
                    edges = emptyList(),
                    mainlineSequence = emptyList(),
                    sideWorksByParent = emptyMap(),
                )
            val fakeRepo =
                object : FranchiseRepository {
                    override fun observeFranchiseGraph(rootAnimeId: Long): Flow<FranchiseGraph> =
                        flowOf(expectedGraph.copy(originAnimeId = rootAnimeId))

                    override suspend fun incrementWatchedEpisode(animeId: Long): Result<Unit> =
                        Result.success(Unit)

                    override suspend fun unmarkNotInterested(animeId: Long): Result<Unit> =
                        Result.success(Unit)
                }

            val result = GetFranchiseGraphUseCase(fakeRepo)(42L).first()

            assertEquals(expectedGraph, result)
        }
}
