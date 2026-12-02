package com.gokova.myanimelist.feature.recommendation.data.repository

import androidx.work.Constraints
import androidx.work.Data
import androidx.work.WorkInfo
import com.gokova.myanimelist.core.database.dao.RecommendationDao
import com.gokova.myanimelist.core.database.dao.UserAnimeListDao
import com.gokova.myanimelist.core.database.entity.AnimeEntity
import com.gokova.myanimelist.core.database.entity.GenreEntity
import com.gokova.myanimelist.core.database.entity.RecommendationCandidateEntity
import com.gokova.myanimelist.core.database.entity.RecommendationEntity
import com.gokova.myanimelist.core.database.entity.UserAnimeListEntity
import com.gokova.myanimelist.core.database.model.RecommendationItem
import com.gokova.myanimelist.core.database.model.UserAnimeListItem
import com.gokova.myanimelist.feature.recommendation.data.work.RecommendationScheduler
import com.gokova.myanimelist.feature.recommendation.domain.model.RecommendationEngineState
import com.gokova.myanimelist.feature.recommendation.domain.model.RecommendationLabConfig
import com.gokova.myanimelist.feature.recommendation.domain.model.RecommendationType
import com.gokova.myanimelist.feature.recommendation.domain.model.TimeCommitmentFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

class RecommendationRepositoryImplTest {
    private lateinit var fakeRecommendationDao: FakeRecommendationDao
    private lateinit var fakeUserAnimeListDao: FakeUserAnimeListDao
    private lateinit var fakeScheduler: FakeRecommendationScheduler
    private lateinit var repository: RecommendationRepositoryImpl

    private class FakeRecommendationDao : RecommendationDao {
        val genreFlow = MutableStateFlow<List<RecommendationItem>>(emptyList())
        val themeFlow = MutableStateFlow<List<RecommendationItem>>(emptyList())
        val countFlow = MutableStateFlow(0)

        override fun observeRecommendationsByGenre(limit: Int) = genreFlow

        override fun observeRecommendationsByTheme(limit: Int) = themeFlow

        override fun observeRecommendationCount(): Flow<Int> = countFlow

        override suspend fun getRecommendationCount(): Int = countFlow.value

        override suspend fun upsertAnimes(animes: List<AnimeEntity>) {
            // no-op
        }

        override suspend fun upsertCandidates(candidates: List<RecommendationCandidateEntity>) {
            // no-op
        }

        override suspend fun getUserAnimeIds(): List<Long> = emptyList()

        val candidateFlow = MutableStateFlow<List<AnimeEntity>>(emptyList())

        override fun observeCandidateAnimes(): Flow<List<AnimeEntity>> = candidateFlow

        override suspend fun getCandidateAnimes(): List<AnimeEntity> = emptyList()

        override suspend fun upsertRecommendations(recommendations: List<RecommendationEntity>) {
            // no-op
        }

        override suspend fun clearRecommendations(): Int = 0

        override suspend fun clearCandidates(): Int = 0

        override suspend fun getExcludedCandidateAnimeIds(): List<Long> = emptyList()

        override suspend fun deleteNonUserData(animeIds: List<Long>): Int = 0

        override suspend fun deleteRecommendation(animeId: Long): Int = 0
    }

    private class FakeUserAnimeListDao : UserAnimeListDao {
        val userAnimeFlow = MutableStateFlow<List<UserAnimeListItem>>(emptyList())

        override fun observeAllUserAnime(): Flow<List<UserAnimeListItem>> = userAnimeFlow

        override suspend fun getAllUserAnime(): List<UserAnimeListItem> = userAnimeFlow.value

        override fun observeUserAnimeByStatus(status: String) = userAnimeFlow

        override suspend fun upsertAnimes(animes: List<AnimeEntity>) {
            // no-op
        }

        override suspend fun upsertUserAnimeList(userAnimeList: List<UserAnimeListEntity>) {
            // no-op
        }

        override suspend fun clearUserAnimeList(): Int = 0

        override fun observeUserAnimeById(animeId: Long): Flow<UserAnimeListItem?> = flowOf(null)

        override suspend fun getUserAnimeById(animeId: Long): UserAnimeListItem? = null

        override fun observeAnimeEntityById(animeId: Long): Flow<AnimeEntity?> = flowOf(null)

        override suspend fun getAnimeEntityById(animeId: Long): AnimeEntity? = null

        override suspend fun deleteRecommendation(animeId: Long): Int = 0

        override suspend fun deleteNewSeasonAnime(animeId: Long): Int = 0

        override suspend fun deleteIgnoredAnime(animeId: Long): Int = 0

        override suspend fun deleteUserAnime(animeId: Long): Int = 0

        override suspend fun getPendingMutationAnimeIds(): List<Long> = emptyList()

        override suspend fun deleteUserAnimeByIds(ids: List<Long>): Int = 0
    }

    private class FakeRecommendationScheduler : RecommendationScheduler {
        val workInfosFlow = MutableStateFlow<List<WorkInfo>>(emptyList())
        var periodicScheduled = false
        var immediateTriggered = false
        var initialScheduled = false

        override fun observeFetchWorkInfo(): Flow<List<WorkInfo>> = workInfosFlow

        override fun schedulePeriodicWork() {
            periodicScheduled = true
        }

        override fun triggerImmediateCalculation() {
            immediateTriggered = true
        }

        override fun scheduleInitialCalculation() {
            initialScheduled = true
        }

        override fun enqueueFetchAndEvaluation(
            isManual: Boolean,
            replaceExisting: Boolean,
        ) = Unit
    }

    @Before
    fun setUp() {
        fakeRecommendationDao = FakeRecommendationDao()
        fakeUserAnimeListDao = FakeUserAnimeListDao()
        fakeScheduler = FakeRecommendationScheduler()

        repository =
            RecommendationRepositoryImpl(
                recommendationDao = fakeRecommendationDao,
                userAnimeListDao = fakeUserAnimeListDao,
                scheduler = fakeScheduler,
            )
    }

    private fun createRecommendationItem(
        id: Long,
        title: String,
        episodes: Int = 12,
        genres: List<GenreEntity>? = null,
    ) = RecommendationItem(
        recommendation =
            RecommendationEntity(
                animeId = id,
                genreScore = 4.5,
                genreRank = 1,
                themeScore = 4.0,
                themeRank = 2,
                genreMatchPercent = 95,
                themeMatchPercent = 90,
            ),
        anime =
            AnimeEntity(
                id = id,
                title = title,
                titleEnglish = title,
                mainPictureMedium = null,
                mainPictureLarge = null,
                mediaType = "tv",
                airingStatus = "finished_airing",
                numEpisodes = episodes,
                startSeasonYear = 2026,
                startSeasonSeason = "summer",
                meanScore = 8.5,
                genres = genres,
                numListUsers = 100000,
            ),
    )

    private fun createUserItem(
        id: Long,
        genres: List<GenreEntity>? = null,
    ) = UserAnimeListItem(
        userAnime =
            UserAnimeListEntity(
                animeId = id,
                status = "completed",
                score = 9,
                numEpisodesWatched = 12,
                updatedAt = "2026-09-19",
                isRewatching = false,
            ),
        anime =
            AnimeEntity(
                id = id,
                title = "User Anime $id",
                titleEnglish = null,
                mainPictureMedium = null,
                mainPictureLarge = null,
                mediaType = "tv",
                airingStatus = "finished_airing",
                numEpisodes = 12,
                startSeasonYear = 2026,
                startSeasonSeason = "winter",
                meanScore = 8.0,
                genres = genres,
            ),
    )

    @Test
    fun `observeRecommendations by genre maps database items to domain`() =
        runTest {
            val item = createRecommendationItem(1L, "Top Anime")
            fakeRecommendationDao.genreFlow.value = listOf(item)

            val result = repository.observeRecommendations(RecommendationType.GENRE).first()

            assertEquals(1, result.size)
            assertEquals(1L, result[0].animeId)
            assertEquals("Top Anime", result[0].title)
            assertEquals(95, result[0].genreMatchPercent)
            assertEquals(1, result[0].genreRank)
        }

    @Test
    fun `calculateLabMatchCount falls back to saved recommendations when candidates empty`() =
        runTest {
            val actionGenre = listOf(GenreEntity(1, "Action"))
            fakeUserAnimeListDao.userAnimeFlow.value = listOf(createUserItem(999L, actionGenre))
            val item12Ep = createRecommendationItem(100L, "Short Action", 12, actionGenre)
            fakeRecommendationDao.genreFlow.value = listOf(item12Ep)

            val countAll =
                repository.calculateLabMatchCount(
                    RecommendationType.GENRE,
                    RecommendationLabConfig(),
                )
            assertEquals(1, countAll)

            val countLong =
                repository.calculateLabMatchCount(
                    RecommendationType.GENRE,
                    RecommendationLabConfig(timeCommitment = TimeCommitmentFilter.LONG),
                )
            assertEquals(0, countLong)

            val countShort =
                repository.calculateLabMatchCount(
                    RecommendationType.GENRE,
                    RecommendationLabConfig(timeCommitment = TimeCommitmentFilter.SHORT),
                )
            assertEquals(1, countShort)
        }

    @Test
    fun `observeRecommendations filters saved recs with lab config when candidates empty`() =
        runTest {
            val actionGenre = listOf(GenreEntity(1, "Action"))
            fakeUserAnimeListDao.userAnimeFlow.value = listOf(createUserItem(999L, actionGenre))
            val shortAnime = createRecommendationItem(1L, "Short Anime", 12, actionGenre)
            val longAnime = createRecommendationItem(2L, "Long Anime", 50, actionGenre)
            fakeRecommendationDao.genreFlow.value = listOf(shortAnime, longAnime)

            val longResult =
                repository
                    .observeRecommendations(
                        RecommendationType.GENRE,
                        RecommendationLabConfig(timeCommitment = TimeCommitmentFilter.LONG),
                    ).first()

            assertEquals(1, longResult.size)
            assertEquals(2L, longResult[0].animeId)
            assertEquals("Long Anime", longResult[0].title)
            assertEquals(50, longResult[0].numEpisodes)
        }

    @Test
    fun `observeRecommendations with excludedTags in lab config filters out matching candidates`() =
        runTest {
            val actionGenre = listOf(GenreEntity(1, "Action"))
            val horrorGenre = listOf(GenreEntity(2, "Horror"))
            fakeUserAnimeListDao.userAnimeFlow.value = listOf(createUserItem(999L, actionGenre))
            val anime1 = createRecommendationItem(1L, "Action Show", 12, actionGenre)
            val anime2 = createRecommendationItem(2L, "Horror Show", 12, horrorGenre)
            fakeRecommendationDao.genreFlow.value = listOf(anime1, anime2)

            val result =
                repository
                    .observeRecommendations(
                        RecommendationType.GENRE,
                        RecommendationLabConfig(excludedTags = setOf("Horror")),
                    ).first()

            assertEquals(1, result.size)
            assertEquals(1L, result[0].animeId)
        }

    @Test
    fun `observeRecommendations ignores unrated plan_to_watch anime from taste profile`() =
        runTest {
            val userItem =
                UserAnimeListItem(
                    userAnime =
                        UserAnimeListEntity(
                            animeId = 999L,
                            status = "plan_to_watch",
                            score = 0,
                            numEpisodesWatched = 0,
                            updatedAt = "2026-09-19",
                            isRewatching = false,
                        ),
                    anime =
                        AnimeEntity(
                            id = 999L,
                            title = "Wishlist Anime",
                            titleEnglish = null,
                            mainPictureMedium = null,
                            mainPictureLarge = null,
                            mediaType = "tv",
                            airingStatus = "finished_airing",
                            numEpisodes = 12,
                            startSeasonYear = 2026,
                            startSeasonSeason = "winter",
                            meanScore = 8.0,
                            genres = listOf(GenreEntity(1, "Action")),
                            numListUsers = 100000,
                        ),
                )
            fakeUserAnimeListDao.userAnimeFlow.value = listOf(userItem)
            val recItem = createRecommendationItem(1L, "Saved Rec", 12)
            fakeRecommendationDao.genreFlow.value = listOf(recItem)

            val result = repository.observeRecommendations(RecommendationType.GENRE).first()
            assertEquals(1, result.size)
            assertEquals(1L, result[0].animeId)
        }

    @Test
    fun `observeEngineState returns EmptyInsufficientData when user has less than 5 anime`() =
        runTest {
            fakeUserAnimeListDao.userAnimeFlow.value = (1L..3L).map { createUserItem(it) }
            fakeRecommendationDao.countFlow.value = 10

            val state = repository.observeEngineState().first()

            assertEquals(RecommendationEngineState.EmptyInsufficientData, state)
        }

    @Test
    fun `observeEngineState returns Calculating when 5 anime but count is 0`() =
        runTest {
            fakeUserAnimeListDao.userAnimeFlow.value = (1L..5L).map { createUserItem(it) }
            fakeRecommendationDao.countFlow.value = 0

            val state = repository.observeEngineState().first()

            assertEquals(RecommendationEngineState.Calculating, state)
        }

    @Test
    fun `observeEngineState returns EmptyAllCaughtUp when count is 0 and worker succeeded`() =
        runTest {
            fakeUserAnimeListDao.userAnimeFlow.value = (1L..5L).map { createUserItem(it) }
            fakeRecommendationDao.countFlow.value = 0
            fakeScheduler.workInfosFlow.value =
                listOf(
                    WorkInfo(
                        id = UUID.randomUUID(),
                        state = WorkInfo.State.SUCCEEDED,
                        tags = emptySet(),
                        outputData = Data.EMPTY,
                        progress = Data.EMPTY,
                        runAttemptCount = 0,
                        generation = 0,
                        constraints = Constraints.NONE,
                        initialDelayMillis = 0L,
                        periodicityInfo = null,
                        nextScheduleTimeMillis = 0L,
                        stopReason = WorkInfo.STOP_REASON_NOT_STOPPED,
                    ),
                )

            val state = repository.observeEngineState().first()

            assertEquals(RecommendationEngineState.EmptyAllCaughtUp, state)
        }

    @Test
    fun `observeEngineState returns Ready when recommendations exist and list is ready`() =
        runTest {
            fakeUserAnimeListDao.userAnimeFlow.value = (1L..5L).map { createUserItem(it) }
            fakeRecommendationDao.countFlow.value = 50

            val state = repository.observeEngineState().first()

            assertTrue(state is RecommendationEngineState.Ready)
            assertEquals(50, (state as RecommendationEngineState.Ready).totalCount)
        }

    @Test
    fun `observeEngineState returns Ready with isRefreshing true when worker is running`() =
        runTest {
            fakeUserAnimeListDao.userAnimeFlow.value = (1L..5L).map { createUserItem(it) }
            fakeRecommendationDao.countFlow.value = 50
            fakeScheduler.workInfosFlow.value =
                listOf(
                    WorkInfo(
                        id = UUID.randomUUID(),
                        state = WorkInfo.State.RUNNING,
                        tags = emptySet(),
                        outputData = Data.EMPTY,
                        progress = Data.EMPTY,
                        runAttemptCount = 0,
                        generation = 0,
                        constraints = Constraints.NONE,
                        initialDelayMillis = 0L,
                        periodicityInfo = null,
                        nextScheduleTimeMillis = 0L,
                        stopReason = WorkInfo.STOP_REASON_NOT_STOPPED,
                    ),
                )

            val state = repository.observeEngineState().first()

            assertTrue(state is RecommendationEngineState.Ready)
            val ready = state as RecommendationEngineState.Ready
            assertEquals(50, ready.totalCount)
            assertTrue(ready.isRefreshing)
            assertFalse(ready.isQueued)
        }

    @Test
    fun `scheduleInitialOrPeriodicWork triggers initial work when 0 recs and 5 user anime`() =
        runTest {
            fakeUserAnimeListDao.userAnimeFlow.value = (1L..5L).map { createUserItem(it) }
            fakeRecommendationDao.countFlow.value = 0

            repository.scheduleInitialOrPeriodicWork()

            assertTrue(fakeScheduler.periodicScheduled)
            assertTrue(fakeScheduler.initialScheduled)
        }

    @Test
    fun `scheduleInitialOrPeriodicWork does not trigger initial work when recs exist`() =
        runTest {
            fakeUserAnimeListDao.userAnimeFlow.value = (1L..5L).map { createUserItem(it) }
            fakeRecommendationDao.countFlow.value = 50

            repository.scheduleInitialOrPeriodicWork()

            assertTrue(fakeScheduler.periodicScheduled)
            assertFalse(fakeScheduler.initialScheduled)
        }

    @Test
    fun `scheduleInitialOrPeriodicWork does not trigger initial work when less than 5 anime`() =
        runTest {
            fakeUserAnimeListDao.userAnimeFlow.value = (1L..3L).map { createUserItem(it) }
            fakeRecommendationDao.countFlow.value = 0

            repository.scheduleInitialOrPeriodicWork()

            assertTrue(fakeScheduler.periodicScheduled)
            assertFalse(fakeScheduler.initialScheduled)
        }

    @Test
    fun `scheduleInitialOrPeriodicWork replaces stalled retrying chain when 0 recs exist`() =
        runTest {
            fakeUserAnimeListDao.userAnimeFlow.value = (1L..5L).map { createUserItem(it) }
            fakeRecommendationDao.countFlow.value = 0
            fakeScheduler.workInfosFlow.value =
                listOf(
                    WorkInfo(
                        id = UUID.randomUUID(),
                        state = WorkInfo.State.ENQUEUED,
                        tags = emptySet(),
                        outputData = Data.EMPTY,
                        progress = Data.EMPTY,
                        runAttemptCount = 3,
                        generation = 0,
                        constraints = Constraints.NONE,
                        initialDelayMillis = 0L,
                        periodicityInfo = null,
                        nextScheduleTimeMillis = 0L,
                        stopReason = WorkInfo.STOP_REASON_NOT_STOPPED,
                    ),
                )

            repository.scheduleInitialOrPeriodicWork()

            assertTrue(fakeScheduler.immediateTriggered)
            assertFalse(fakeScheduler.initialScheduled)
        }

    @Test
    fun `scheduleInitialOrPeriodicWork replaces idle-blocked waiting chain when 0 recs exist`() =
        runTest {
            fakeUserAnimeListDao.userAnimeFlow.value = (1L..5L).map { createUserItem(it) }
            fakeRecommendationDao.countFlow.value = 0
            fakeScheduler.workInfosFlow.value =
                listOf(
                    WorkInfo(
                        id = UUID.randomUUID(),
                        state = WorkInfo.State.BLOCKED,
                        tags = emptySet(),
                        outputData = Data.EMPTY,
                        progress = Data.EMPTY,
                        runAttemptCount = 0,
                        generation = 0,
                        constraints = Constraints.Builder().setRequiresDeviceIdle(true).build(),
                        initialDelayMillis = 0L,
                        periodicityInfo = null,
                        nextScheduleTimeMillis = 0L,
                        stopReason = WorkInfo.STOP_REASON_NOT_STOPPED,
                    ),
                )

            repository.scheduleInitialOrPeriodicWork()

            assertTrue(fakeScheduler.immediateTriggered)
            assertFalse(fakeScheduler.initialScheduled)
        }
}
