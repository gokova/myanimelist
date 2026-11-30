package com.gokova.myanimelist.feature.details.data.repository

import com.gokova.myanimelist.core.database.dao.AnimeRelationshipDao
import com.gokova.myanimelist.core.database.dao.PendingUserAnimeMutationDao
import com.gokova.myanimelist.core.database.dao.UserAnimeListDao
import com.gokova.myanimelist.core.database.entity.AnimeEntity
import com.gokova.myanimelist.core.database.entity.AnimeRelationshipEntity
import com.gokova.myanimelist.core.database.entity.PendingUserAnimeMutationEntity
import com.gokova.myanimelist.core.database.entity.UserAnimeListEntity
import com.gokova.myanimelist.core.database.model.UserAnimeListItem
import com.gokova.myanimelist.core.network.api.MalApiService
import com.gokova.myanimelist.core.network.model.AnimeDetailsDto
import com.gokova.myanimelist.core.network.model.AnimeNodeDto
import com.gokova.myanimelist.core.network.model.AnimeRecommendationEdgeDto
import com.gokova.myanimelist.core.network.model.MyListStatusDto
import com.gokova.myanimelist.core.network.model.RelatedAnimeEdgeDto
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.sql.SQLException

@OptIn(ExperimentalCoroutinesApi::class)
class AnimeDetailsRepositoryImplTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeDao: FakeUserAnimeListDao
    private lateinit var fakeRelationshipDao: FakeAnimeRelationshipDao
    private lateinit var fakePendingMutationDao: FakePendingUserAnimeMutationDao
    private lateinit var fakeApi: FakeMalApiService
    private lateinit var repository: AnimeDetailsRepositoryImpl

    @Before
    fun setUp() {
        fakeDao = FakeUserAnimeListDao()
        fakeRelationshipDao = FakeAnimeRelationshipDao()
        fakePendingMutationDao = FakePendingUserAnimeMutationDao()
        fakeApi = FakeMalApiService()
        repository =
            AnimeDetailsRepositoryImpl(
                malApiService = fakeApi,
                userAnimeListDao = fakeDao,
                animeRelationshipDao = fakeRelationshipDao,
                pendingMutationDao = fakePendingMutationDao,
                ioDispatcher = testDispatcher,
            )
    }

    @Test
    fun `addAnimeToPlanToWatch delegates to atomic transaction and updates cache`() =
        runTest(testDispatcher) {
            val animeId = 874L
            fakeApi.updateStatusResult =
                MyListStatusDto(
                    status = "plan_to_watch",
                    score = 0,
                    numEpisodesWatched = 0,
                    updatedAt = "2026-09-29T10:00:00Z",
                )

            val result = repository.addAnimeToPlanToWatch(animeId)
            advanceUntilIdle()

            assertTrue(result.isSuccess)
            assertEquals(1, fakeDao.cleanedUserAnimes.size)
            assertEquals(animeId, fakeDao.cleanedUserAnimes.first().animeId)
            assertEquals("plan_to_watch", fakeDao.cleanedUserAnimes.first().status)
        }

    @Test
    fun `addAnimeToPlanToWatch failure in atomic transaction rolls back and returns failure`() =
        runTest(testDispatcher) {
            val animeId = 874L
            fakeApi.updateStatusResult =
                MyListStatusDto(
                    status = "plan_to_watch",
                    score = 0,
                    numEpisodesWatched = 0,
                )
            fakeDao.transactionException = SQLException("Disk I/O error or constraint violation")

            val result = repository.addAnimeToPlanToWatch(animeId)
            advanceUntilIdle()

            assertTrue(result.isFailure)
            assertTrue(fakeDao.cleanedUserAnimes.isEmpty())
        }

    @Test
    fun `fetchFreshAnimeDetails for untracked anime does not persist to Room`() =
        runTest(testDispatcher) {
            val untrackedId = 9999L
            fakeApi.detailsMap[untrackedId] =
                AnimeDetailsDto(id = untrackedId, title = "Untracked Anime")

            val result = repository.fetchFreshAnimeDetails(untrackedId)
            advanceUntilIdle()

            assertTrue(result.isSuccess)
            assertEquals("Untracked Anime", result.getOrNull()?.displayTitle)
            // Room should NOT contain this anime entity
            assertEquals(null, fakeDao.getAnimeEntityById(untrackedId))
        }

    @Test
    fun `addAnimeToPlanToWatch persists cached entity if not previously in Room`() =
        runTest(testDispatcher) {
            val untrackedId = 9999L
            fakeApi.detailsMap[untrackedId] =
                AnimeDetailsDto(id = untrackedId, title = "Untracked Anime")
            repository.fetchFreshAnimeDetails(untrackedId)
            advanceUntilIdle()

            // Confirm not in Room before add
            assertEquals(null, fakeDao.getAnimeEntityById(untrackedId))

            fakeApi.updateStatusResult =
                MyListStatusDto(
                    status = "plan_to_watch",
                    score = 0,
                    numEpisodesWatched = 0,
                    updatedAt = "2026-10-06T10:00:00Z",
                )

            val addResult = repository.addAnimeToPlanToWatch(untrackedId)
            advanceUntilIdle()

            assertTrue(addResult.isSuccess)
            // Anime entity must now be persisted to Room to satisfy foreign key
            val savedEntity = fakeDao.getAnimeEntityById(untrackedId)
            assertTrue(savedEntity != null)
            assertEquals("Untracked Anime", savedEntity?.title)
        }

    @Test
    fun `addAnimeToPlanToWatch fetches details when entity missing from Room and cache`() =
        runTest(testDispatcher) {
            val untrackedId = 10001L
            fakeApi.detailsMap[untrackedId] =
                AnimeDetailsDto(id = untrackedId, title = "Evicted Cache Anime")
            fakeApi.updateStatusResult =
                MyListStatusDto(
                    status = "plan_to_watch",
                    score = 0,
                    numEpisodesWatched = 0,
                    updatedAt = "2026-10-06T10:00:00Z",
                )

            val addResult = repository.addAnimeToPlanToWatch(untrackedId)
            advanceUntilIdle()

            assertTrue(addResult.isSuccess)
            val savedEntity = fakeDao.getAnimeEntityById(untrackedId)
            assertEquals("Evicted Cache Anime", savedEntity?.title)
            assertEquals(1, fakeDao.cleanedUserAnimes.size)
        }

    @Test
    fun `freshDetailsCache evicts oldest entries when exceeding max capacity`() =
        runTest(testDispatcher) {
            // Fetch 12 anime details (MAX_CACHE_SIZE is 10)
            (1L..12L).forEach { id ->
                fakeApi.detailsMap[id] =
                    AnimeDetailsDto(
                        id = id,
                        title = "Anime $id",
                        recommendations =
                            listOf(
                                AnimeRecommendationEdgeDto(
                                    node = AnimeNodeDto(id = id + 1000L, title = "Rec $id"),
                                    numRecommendations = 5,
                                ),
                            ),
                    )
                repository.fetchFreshAnimeDetails(id)
            }
            advanceUntilIdle()

            // Anime 12 should be in cache with rich recommendations
            val details12 = repository.observeAnimeDetails(12L).first()
            assertEquals(1, details12?.recommendations?.size)

            // Anime 1 should have been evicted from freshDetailsCache; Room has no entity so returns null
            val details1 = repository.observeAnimeDetails(1L).first()
            assertFalse(details1?.recommendations?.isNotEmpty() == true)
        }

    @Test
    fun `fetchFreshAnimeDetails does not overwrite newer local status with stale remote status`() =
        runTest(testDispatcher) {
            val animeId = 42L
            val localEntity =
                AnimeEntity(
                    id = animeId,
                    title = "Test Anime",
                    titleEnglish = null,
                    mainPictureMedium = null,
                    mainPictureLarge = null,
                    mediaType = null,
                    airingStatus = null,
                    numEpisodes = 24,
                    startSeasonYear = null,
                    startSeasonSeason = null,
                    meanScore = null,
                )
            fakeDao.upsertAnimes(listOf(localEntity))
            fakeDao.upsertUserAnimeList(
                listOf(
                    UserAnimeListEntity(
                        animeId = animeId,
                        status = "watching",
                        score = 8,
                        numEpisodesWatched = 15,
                        updatedAt = "2026-10-19T14:30:00Z",
                        isRewatching = false,
                    ),
                ),
            )

            fakeApi.detailsMap[animeId] =
                AnimeDetailsDto(
                    id = animeId,
                    title = "Test Anime",
                    numEpisodes = 24,
                    myListStatus =
                        MyListStatusDto(
                            status = "watching",
                            score = 7,
                            numEpisodesWatched = 10,
                            updatedAt = "2026-10-19T14:00:00Z",
                            isRewatching = false,
                        ),
                )

            val result = repository.fetchFreshAnimeDetails(animeId)
            advanceUntilIdle()

            assertTrue(result.isSuccess)
            val details = result.getOrNull()
            assertEquals(15, details?.numWatchedEpisodes)
            assertEquals(8, details?.userScore)

            val localInDb = fakeDao.getUserAnimeById(animeId)?.userAnime
            assertEquals(15, localInDb?.numEpisodesWatched)
            assertEquals(8, localInDb?.score)
            assertEquals("2026-10-19T14:30:00Z", localInDb?.updatedAt)
        }

    @Test
    fun `fetchFreshAnimeDetails updates local status when remote status is newer`() =
        runTest(testDispatcher) {
            val animeId = 43L
            val localEntity =
                AnimeEntity(
                    id = animeId,
                    title = "Test Anime 2",
                    titleEnglish = null,
                    mainPictureMedium = null,
                    mainPictureLarge = null,
                    mediaType = null,
                    airingStatus = null,
                    numEpisodes = 12,
                    startSeasonYear = null,
                    startSeasonSeason = null,
                    meanScore = null,
                )
            fakeDao.upsertAnimes(listOf(localEntity))
            fakeDao.upsertUserAnimeList(
                listOf(
                    UserAnimeListEntity(
                        animeId = animeId,
                        status = "watching",
                        score = 7,
                        numEpisodesWatched = 3,
                        updatedAt = "2026-10-19T12:00:00Z",
                        isRewatching = false,
                    ),
                ),
            )

            fakeApi.detailsMap[animeId] =
                AnimeDetailsDto(
                    id = animeId,
                    title = "Test Anime 2",
                    numEpisodes = 12,
                    myListStatus =
                        MyListStatusDto(
                            status = "watching",
                            score = 9,
                            numEpisodesWatched = 6,
                            updatedAt = "2026-10-19T13:00:00Z",
                            isRewatching = false,
                        ),
                )

            val result = repository.fetchFreshAnimeDetails(animeId)
            advanceUntilIdle()

            assertTrue(result.isSuccess)
            val details = result.getOrNull()
            assertEquals(6, details?.numWatchedEpisodes)
            assertEquals(9, details?.userScore)

            val localInDb = fakeDao.getUserAnimeById(animeId)?.userAnime
            assertEquals(6, localInDb?.numEpisodesWatched)
            assertEquals(9, localInDb?.score)
            assertEquals("2026-10-19T13:00:00Z", localInDb?.updatedAt)
        }

    @Test
    fun `fetchFreshAnimeDetails does not restore deleted anime when remote myListStatus is null`() =
        runTest(testDispatcher) {
            val animeId = 44L
            fakeApi.detailsMap[animeId] =
                AnimeDetailsDto(
                    id = animeId,
                    title = "Deleted Anime",
                    myListStatus = null,
                )

            val result = repository.fetchFreshAnimeDetails(animeId)
            advanceUntilIdle()

            assertTrue(result.isSuccess)
            val details = result.getOrNull()
            assertEquals(false, details?.isInUserList)
            assertEquals(null, fakeDao.getUserAnimeById(animeId))
        }

    @Test
    fun `fetchFreshAnimeDetails saves relationships and stubs when related_anime is returned`() =
        runTest(testDispatcher) {
            val animeId = 100L
            val relatedEdge =
                RelatedAnimeEdgeDto(
                    node = AnimeNodeDto(id = 200L, title = "Sequel 200"),
                    relationType = "sequel",
                    relationTypeFormatted = "Sequel",
                )
            fakeApi.detailsMap[animeId] =
                AnimeDetailsDto(
                    id = animeId,
                    title = "Season 1",
                    relatedAnime = listOf(relatedEdge),
                )

            val result = repository.fetchFreshAnimeDetails(animeId)
            advanceUntilIdle()

            assertTrue(result.isSuccess)
            assertTrue(
                fakeRelationshipDao.savedRelationships.any {
                    it.sourceAnimeId == animeId &&
                        it.targetAnimeId == 200L &&
                        it.relationType == "sequel"
                },
            )
            assertTrue(
                fakeRelationshipDao.savedAnimeStubs.any {
                    it.id == 200L && it.title == "Sequel 200"
                },
            )
        }

    @Test
    fun `observeHasFranchise returns true when relationships exist in dao`() =
        runTest(testDispatcher) {
            val animeId = 100L
            fakeRelationshipDao.savedRelationships.add(
                AnimeRelationshipEntity(
                    sourceAnimeId = animeId,
                    targetAnimeId = 200L,
                    relationType = "sequel",
                    relationTypeFormatted = "Sequel",
                ),
            )

            val hasFranchise = repository.observeHasFranchise(animeId).first()
            assertTrue(hasFranchise)
        }

    @Test
    fun `observeAnimeDetails ignores untracked relationship stub until fresh details fetched`() =
        runTest(testDispatcher) {
            val stubId = 200L
            val stubEntity =
                AnimeEntity(
                    id = stubId,
                    title = "Stub Sequel",
                    titleEnglish = null,
                    mainPictureMedium = null,
                    mainPictureLarge = null,
                    mediaType = null,
                    airingStatus = null,
                    numEpisodes = null,
                    startSeasonYear = null,
                    startSeasonSeason = null,
                    meanScore = null,
                )
            fakeDao.upsertAnimes(listOf(stubEntity))

            // Untracked stub should not be emitted as cached details
            val initialDetails = repository.observeAnimeDetails(stubId).first()
            assertEquals(null, initialDetails)
        }

    private class FakeUserAnimeListDao : UserAnimeListDao {
        val animeEntities = mutableMapOf<Long, MutableStateFlow<AnimeEntity?>>()
        val userAnimeItems = mutableMapOf<Long, MutableStateFlow<UserAnimeListItem?>>()
        val cleanedUserAnimes = mutableListOf<UserAnimeListEntity>()
        var transactionException: Exception? = null

        override fun observeAllUserAnime(): Flow<List<UserAnimeListItem>> = emptyFlow()

        override suspend fun getAllUserAnime(): List<UserAnimeListItem> = emptyList()

        override fun observeUserAnimeByStatus(status: String) = emptyFlow<List<UserAnimeListItem>>()

        override fun observeUserAnimeById(animeId: Long): Flow<UserAnimeListItem?> =
            userAnimeItems.getOrPut(animeId) { MutableStateFlow(null) }

        override suspend fun getUserAnimeById(animeId: Long) = userAnimeItems[animeId]?.value

        override fun observeAnimeEntityById(animeId: Long): Flow<AnimeEntity?> =
            animeEntities.getOrPut(animeId) { MutableStateFlow(null) }

        override suspend fun getAnimeEntityById(animeId: Long): AnimeEntity? =
            animeEntities[animeId]?.value

        override suspend fun upsertAnimes(animes: List<AnimeEntity>) {
            animes.forEach { anime ->
                animeEntities.getOrPut(anime.id) { MutableStateFlow(null) }.value = anime
            }
        }

        private fun dummyAnime(id: Long) =
            AnimeEntity(
                id = id,
                title = "Anime $id",
                titleEnglish = null,
                mainPictureMedium = null,
                mainPictureLarge = null,
                mediaType = null,
                airingStatus = null,
                numEpisodes = null,
                startSeasonYear = null,
                startSeasonSeason = null,
                meanScore = null,
            )

        override suspend fun upsertUserAnimeList(userAnimeList: List<UserAnimeListEntity>) {
            userAnimeList.forEach { userAnime ->
                val animeEntity =
                    animeEntities[userAnime.animeId]?.value ?: dummyAnime(userAnime.animeId)
                userAnimeItems
                    .getOrPut(userAnime.animeId) {
                        MutableStateFlow(null)
                    }.value = UserAnimeListItem(userAnime = userAnime, anime = animeEntity)
            }
        }

        override suspend fun clearUserAnimeList(): Int = 0

        override suspend fun deleteRecommendation(animeId: Long): Int = 1

        override suspend fun deleteNewSeasonAnime(animeId: Long): Int = 1

        override suspend fun deleteIgnoredAnime(animeId: Long): Int = 1

        override suspend fun addAnimeToUserListAndClean(userAnime: UserAnimeListEntity) {
            transactionException?.let { throw it }
            cleanedUserAnimes.add(userAnime)
            upsertUserAnimeList(listOf(userAnime))
        }

        override suspend fun deleteUserAnime(animeId: Long): Int {
            userAnimeItems.remove(animeId)
            return 1
        }

        override suspend fun getPendingMutationAnimeIds(): List<Long> = emptyList()

        override suspend fun deleteUserAnimeByIds(ids: List<Long>): Int {
            var count = 0
            ids.forEach { if (userAnimeItems.remove(it) != null) count++ }
            return count
        }
    }

    private class FakePendingUserAnimeMutationDao : PendingUserAnimeMutationDao {
        val pendingMap = mutableMapOf<Long, PendingUserAnimeMutationEntity>()

        override fun observeAllPendingMutations(): Flow<List<PendingUserAnimeMutationEntity>> =
            flowOf(pendingMap.values.toList())

        override suspend fun getAllPendingMutations(): List<PendingUserAnimeMutationEntity> =
            pendingMap.values.toList()

        override suspend fun getPendingMutationById(
            animeId: Long,
        ): PendingUserAnimeMutationEntity? = pendingMap[animeId]

        override fun observePendingMutationById(
            animeId: Long,
        ): Flow<PendingUserAnimeMutationEntity?> = flowOf(pendingMap[animeId])

        override suspend fun upsertPendingMutation(mutation: PendingUserAnimeMutationEntity) {
            pendingMap[mutation.animeId] = mutation
        }

        override suspend fun updateSyncState(
            animeId: Long,
            syncState: String,
            errorMessage: String?,
        ): Int {
            val existing = pendingMap[animeId] ?: return 0
            pendingMap[animeId] =
                existing.copy(syncState = syncState, syncErrorMessage = errorMessage)
            return 1
        }

        override suspend fun updateConflict(
            animeId: Long,
            remoteStatus: String?,
            remoteEpisodes: Int?,
            remoteScore: Int?,
            remoteIsRewatching: Boolean?,
            syncState: String,
        ): Int {
            val existing = pendingMap[animeId] ?: return 0
            pendingMap[animeId] =
                existing.copy(
                    remoteStatus = remoteStatus,
                    remoteEpisodes = remoteEpisodes,
                    remoteScore = remoteScore,
                    remoteIsRewatching = remoteIsRewatching,
                    syncState = syncState,
                )
            return 1
        }

        override suspend fun deletePendingMutation(animeId: Long): Int =
            if (pendingMap.remove(animeId) != null) 1 else 0

        override suspend fun clearAllPendingMutations(): Int {
            val size = pendingMap.size
            pendingMap.clear()
            return size
        }

        override suspend fun getPendingCount(): Int = pendingMap.size

        override suspend fun resetAuthRequiredMutations(): Int = 0
    }

    private class FakeMalApiService : MalApiService {
        val detailsMap = mutableMapOf<Long, AnimeDetailsDto>()
        var updateStatusResult: MyListStatusDto = MyListStatusDto(status = "plan_to_watch")

        override suspend fun getAnimeDetails(
            animeId: Long,
            fields: String,
        ) = detailsMap[animeId] ?: AnimeDetailsDto(id = animeId, title = "Anime $animeId")

        override suspend fun getUserAnimeList(
            fields: String,
            limit: Int,
            offset: Int,
            nsfw: Boolean,
        ) = throw UnsupportedOperationException()

        override suspend fun getAnimeListNextPage(url: String) =
            throw UnsupportedOperationException()

        override suspend fun searchAnime(
            query: String,
            limit: Int,
            offset: Int,
            fields: String,
            nsfw: Boolean,
        ) = throw UnsupportedOperationException()

        override suspend fun getAnimeRanking(
            rankingType: String,
            limit: Int,
            offset: Int,
            fields: String,
            nsfw: Boolean,
        ) = throw UnsupportedOperationException()

        override suspend fun getSeasonalAnime(
            year: Int,
            season: String,
            limit: Int,
            offset: Int,
            fields: String,
        ) = throw UnsupportedOperationException()

        override suspend fun updateMyListStatus(
            animeId: Long,
            status: String?,
            isRewatching: Boolean?,
            score: Int?,
            numWatchedEpisodes: Int?,
        ): MyListStatusDto = updateStatusResult

        override suspend fun deleteMyListStatus(animeId: Long): Response<Unit> =
            Response.success(Unit)

        override suspend fun getUserProfile(
            userId: String,
            fields: String,
        ) = throw UnsupportedOperationException()
    }

    private class FakeAnimeRelationshipDao : AnimeRelationshipDao {
        val savedRelationships = mutableListOf<AnimeRelationshipEntity>()
        val savedAnimeStubs = mutableListOf<AnimeEntity>()

        override suspend fun upsertRelationships(relationships: List<AnimeRelationshipEntity>) {
            savedRelationships.addAll(relationships)
        }

        override suspend fun insertAnimeStubs(animes: List<AnimeEntity>) {
            savedAnimeStubs.addAll(animes)
        }

        override fun observeHasRelationships(animeId: Long): Flow<Boolean> =
            flowOf(
                savedRelationships.any {
                    it.sourceAnimeId == animeId || it.targetAnimeId == animeId
                },
            )

        override suspend fun getRelationshipsForAnimeIds(
            animeIds: Set<Long>,
        ): List<AnimeRelationshipEntity> =
            savedRelationships.filter {
                it.sourceAnimeId in animeIds || it.targetAnimeId in animeIds
            }

        override suspend fun getExistingAnimeIds(animeIds: Set<Long>): List<Long> =
            savedAnimeStubs.map { it.id }.filter { it in animeIds }

        override fun observeAnimeEntitiesByIds(animeIds: Set<Long>): Flow<List<AnimeEntity>> =
            flowOf(savedAnimeStubs.filter { it.id in animeIds })

        override fun observeUserAnimeByIds(animeIds: Set<Long>): Flow<List<UserAnimeListItem>> =
            flowOf(emptyList())
    }
}
