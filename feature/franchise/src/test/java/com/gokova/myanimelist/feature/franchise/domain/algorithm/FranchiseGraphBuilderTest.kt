package com.gokova.myanimelist.feature.franchise.domain.algorithm

import com.gokova.myanimelist.feature.franchise.domain.model.FranchiseAnimeInfo
import com.gokova.myanimelist.feature.franchise.domain.model.FranchiseEdgeType
import com.gokova.myanimelist.feature.franchise.domain.model.FranchiseRelation
import com.gokova.myanimelist.feature.franchise.domain.model.FranchiseUserEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FranchiseGraphBuilderTest {
    private lateinit var builder: FranchiseGraphBuilder

    @Before
    fun setUp() {
        builder = FranchiseGraphBuilder()
    }

    @Test
    fun `buildGraph normalizes prequel relations into chronological sequel edges`() {
        val rel =
            FranchiseRelation(
                sourceAnimeId = 2L,
                targetAnimeId = 1L,
                relationType = "prequel",
                relationTypeFormatted = "Prequel",
            )
        val animes =
            listOf(
                createAnimeInfo(1L, "Season 1", 2020),
                createAnimeInfo(2L, "Season 2", 2022),
            )

        val graph =
            builder.buildGraph(
                rootAnimeId = 2L,
                relationships = listOf(rel),
                animeInfos = animes,
                userEntries = emptyList(),
                ignoredAnimeIds = emptySet(),
            )

        assertEquals(2, graph.nodes.size)
        assertEquals(1, graph.edges.size)
        val edge = graph.edges.first()
        assertEquals(1L, edge.sourceId)
        assertEquals(2L, edge.targetId)
        assertEquals(FranchiseEdgeType.SEQUEL, edge.edgeType)

        assertEquals(2, graph.mainlineSequence.size)
        assertEquals(1L, graph.mainlineSequence[0].animeId)
        assertEquals(2L, graph.mainlineSequence[1].animeId)
    }

    @Test
    fun `buildGraph deduplicates reciprocal sequel and prequel relations`() {
        val rel1 =
            FranchiseRelation(
                sourceAnimeId = 1L,
                targetAnimeId = 2L,
                relationType = "sequel",
                relationTypeFormatted = "Sequel",
            )
        val rel2 =
            FranchiseRelation(
                sourceAnimeId = 2L,
                targetAnimeId = 1L,
                relationType = "prequel",
                relationTypeFormatted = "Prequel",
            )
        val animes =
            listOf(
                createAnimeInfo(1L, "Season 1", 2020),
                createAnimeInfo(2L, "Season 2", 2022),
            )

        val graph =
            builder.buildGraph(
                rootAnimeId = 1L,
                relationships = listOf(rel1, rel2),
                animeInfos = animes,
                userEntries = emptyList(),
                ignoredAnimeIds = emptySet(),
            )

        assertEquals(1, graph.edges.size)
        assertEquals(1L, graph.edges.first().sourceId)
        assertEquals(2L, graph.edges.first().targetId)
    }

    @Test
    fun `buildGraph binds user anime list status and ignored flags`() {
        val animeInfo = createAnimeInfo(1L, "Solo Anime", 2023)
        val userEntry =
            FranchiseUserEntry(
                animeId = 1L,
                userStatus = "watching",
                episodesWatched = 5,
                isRewatching = false,
            )

        val graph =
            builder.buildGraph(
                rootAnimeId = 1L,
                relationships = emptyList(),
                animeInfos = listOf(animeInfo),
                userEntries = listOf(userEntry),
                ignoredAnimeIds = setOf(2L),
            )

        val node = graph.nodes[1L]
        assertTrue(node?.isInUserList == true)
        assertEquals("watching", node?.userStatus)
        assertEquals(5, node?.episodesWatched)
        assertTrue(node?.isOrigin == true)
        assertFalse(node?.isNotInterested == true)
    }

    @Test
    fun `buildGraph groups side works by parent anime`() {
        val rel =
            FranchiseRelation(
                sourceAnimeId = 1L,
                targetAnimeId = 10L,
                relationType = "side_story",
                relationTypeFormatted = "Side Story",
            )
        val animes =
            listOf(
                createAnimeInfo(1L, "Season 1", 2020),
                createAnimeInfo(10L, "OVA", 2021),
            )

        val graph =
            builder.buildGraph(
                rootAnimeId = 1L,
                relationships = listOf(rel),
                animeInfos = animes,
                userEntries = emptyList(),
                ignoredAnimeIds = emptySet(),
            )

        assertEquals(1, graph.sideWorksByParent[1L]?.size)
        assertEquals(10L, graph.sideWorksByParent[1L]?.first()?.animeId)
    }

    @Test
    fun `buildGraph preserves root anime as mainline when root has no sequels`() {
        val rels =
            listOf(
                FranchiseRelation(21L, 100L, "side_story", "Side story"),
                FranchiseRelation(1L, 2L, "sequel", "Sequel"),
                FranchiseRelation(1L, 100L, "side_story", "Side story"),
            )
        val animes =
            listOf(
                createAnimeInfo(21L, "One Piece", 1999),
                createAnimeInfo(100L, "Crossover Special", 2003),
                createAnimeInfo(1L, "DBZ", 1989),
                createAnimeInfo(2L, "DBGT", 1996),
            )

        val graph =
            builder.buildGraph(
                rootAnimeId = 21L,
                relationships = rels,
                animeInfos = animes,
                userEntries = emptyList(),
                ignoredAnimeIds = emptySet(),
            )

        assertEquals(1, graph.mainlineSequence.size)
        assertEquals(21L, graph.mainlineSequence.first().animeId)
        assertEquals(setOf(21L, 100L), graph.nodes.keys)
        assertFalse(graph.sideWorksByParent.containsKey(1L))
    }

    @Test
    fun `buildGraph blocks foreign franchise traversal from crossover works`() {
        val rels =
            listOf(
                FranchiseRelation(21L, 100L, "side_story", "Side story"),
                FranchiseRelation(100L, 1L, "parent_story", "Parent story"),
                FranchiseRelation(1L, 2L, "sequel", "Sequel"),
                FranchiseRelation(1L, 3L, "side_story", "DB Movie"),
            )
        val animes =
            listOf(
                createAnimeInfo(21L, "One Piece", 1999),
                createAnimeInfo(100L, "Crossover Special", 2003),
                createAnimeInfo(1L, "DBZ", 1989),
                createAnimeInfo(2L, "DBGT", 1996),
                createAnimeInfo(3L, "DBZ Movie", 1993),
            )

        val graph =
            builder.buildGraph(
                rootAnimeId = 21L,
                relationships = rels,
                animeInfos = animes,
                userEntries = emptyList(),
                ignoredAnimeIds = emptySet(),
            )

        assertEquals(1, graph.mainlineSequence.size)
        assertEquals(21L, graph.mainlineSequence.first().animeId)
        assertEquals(setOf(21L, 100L), graph.nodes.keys)
        assertEquals(1, graph.edges.size)
        assertEquals(21L, graph.edges.first().sourceId)
        assertEquals(100L, graph.edges.first().targetId)
        assertFalse(graph.sideWorksByParent.containsKey(1L))
    }

    @Test
    fun `buildGraph excludes side work nodes that have no anime entity metadata`() {
        val rels =
            listOf(
                FranchiseRelation(21L, 200L, "side_story", "Side story"),
            )
        val animes =
            listOf(
                createAnimeInfo(21L, "One Piece", 1999),
            )

        val graph =
            builder.buildGraph(
                rootAnimeId = 21L,
                relationships = rels,
                animeInfos = animes,
                userEntries = emptyList(),
                ignoredAnimeIds = emptySet(),
            )

        assertEquals(setOf(21L), graph.nodes.keys)
        assertTrue(graph.sideWorksByParent[21L].isNullOrEmpty())
    }

    @Test
    fun `buildGraph selects parent franchise mainline when opened from spin-off series`() {
        val rels =
            listOf(
                FranchiseRelation(1L, 2L, "sequel", "Sequel"),
                FranchiseRelation(2L, 3L, "sequel", "Sequel"),
                FranchiseRelation(1L, 501L, "spin_off", "Spin-off"),
                FranchiseRelation(501L, 502L, "sequel", "Sequel"),
                FranchiseRelation(1L, 61269L, "other", "Other"),
            )
        val animes =
            listOf(
                createAnimeInfo(1L, "Digimon Adventure", 1999),
                createAnimeInfo(2L, "Digimon Adventure 02", 2000),
                createAnimeInfo(3L, "Digimon Adventure tri.", 2015),
                createAnimeInfo(501L, "Digimon Tamers", 2001),
                createAnimeInfo(502L, "Digimon Tamers: Runaway Locomon", 2002),
                createAnimeInfo(61269L, "Digimon Beatbreak", 2025),
            )

        val graph =
            builder.buildGraph(
                rootAnimeId = 501L,
                relationships = rels,
                animeInfos = animes,
                userEntries = emptyList(),
                ignoredAnimeIds = emptySet(),
            )

        assertEquals(3, graph.mainlineSequence.size)
        assertEquals(1L, graph.mainlineSequence[0].animeId)
        assertEquals(2L, graph.mainlineSequence[1].animeId)
        assertEquals(3L, graph.mainlineSequence[2].animeId)

        assertTrue(graph.nodes[501L]?.isOrigin == true)
        assertFalse(graph.nodes[1L]?.isOrigin == true)

        val sideWorks =
            graph.sideWorksByParent[1L]
                ?.map { it.animeId }
                ?.toSet()
                .orEmpty()
        assertTrue(sideWorks.contains(501L))
        assertTrue(sideWorks.contains(502L))
        assertTrue(sideWorks.contains(61269L))
        assertEquals(setOf(1L, 2L, 3L, 501L, 502L, 61269L), graph.nodes.keys)
    }

    @Test
    fun `buildGraph ignores character cameos and does not link foreign franchise`() {
        val rels =
            listOf(
                FranchiseRelation(21L, 100L, "character", "Character"),
                FranchiseRelation(100L, 1L, "character", "Character"),
                FranchiseRelation(1L, 2L, "sequel", "Sequel"),
            )
        val animes =
            listOf(
                createAnimeInfo(21L, "One Piece", 1999),
                createAnimeInfo(100L, "Kyutai Panic Adventure!", 2003),
                createAnimeInfo(1L, "Dragon Ball Z", 1989),
                createAnimeInfo(2L, "Dragon Ball GT", 1996),
            )

        val graph =
            builder.buildGraph(
                rootAnimeId = 21L,
                relationships = rels,
                animeInfos = animes,
                userEntries = emptyList(),
                ignoredAnimeIds = emptySet(),
            )

        assertEquals(1, graph.mainlineSequence.size)
        assertEquals(21L, graph.mainlineSequence.first().animeId)
        assertEquals(setOf(21L), graph.nodes.keys)
        assertFalse(graph.nodes.containsKey(1L))
        assertFalse(graph.nodes.containsKey(2L))
    }

    @Test
    fun `buildGraph selects TV mainline over spin-off and summary chains for Attack on Titan`() {
        val rels =
            listOf(
                FranchiseRelation(101L, 102L, "sequel", "Sequel"),
                FranchiseRelation(102L, 103L, "sequel", "Sequel"),
                FranchiseRelation(101L, 201L, "spin_off", "Spin-off"),
                FranchiseRelation(201L, 202L, "sequel", "Sequel"),
                FranchiseRelation(101L, 301L, "summary", "Summary"),
                FranchiseRelation(301L, 302L, "sequel", "Sequel"),
                FranchiseRelation(302L, 303L, "sequel", "Sequel"),
                FranchiseRelation(102L, 303L, "summary", "Summary"),
            )
        val animes =
            listOf(
                createAnimeInfo(101L, "Attack on Titan Season 1", 2013),
                createAnimeInfo(102L, "Attack on Titan Season 2", 2017),
                createAnimeInfo(103L, "Attack on Titan Season 3", 2018),
                createAnimeInfo(201L, "AOT: Chibi Theater 1", 2013),
                createAnimeInfo(202L, "AOT: Chibi Theater 2", 2014),
                createAnimeInfo(301L, "AOT Movie: Crimson Bow", 2014),
                createAnimeInfo(302L, "AOT Movie: Wings of Freedom", 2015),
                createAnimeInfo(303L, "AOT Movie: Roar of Awakening", 2018),
            )

        val graphFromS1 =
            builder.buildGraph(
                rootAnimeId = 101L,
                relationships = rels,
                animeInfos = animes,
                userEntries = emptyList(),
                ignoredAnimeIds = emptySet(),
            )
        assertEquals(3, graphFromS1.mainlineSequence.size)
        assertEquals(101L, graphFromS1.mainlineSequence[0].animeId)
        assertEquals(102L, graphFromS1.mainlineSequence[1].animeId)
        assertEquals(103L, graphFromS1.mainlineSequence[2].animeId)

        val graphFromS2 =
            builder.buildGraph(
                rootAnimeId = 102L,
                relationships = rels,
                animeInfos = animes,
                userEntries = emptyList(),
                ignoredAnimeIds = emptySet(),
            )
        assertEquals(3, graphFromS2.mainlineSequence.size)
        assertEquals(101L, graphFromS2.mainlineSequence[0].animeId)
        assertEquals(102L, graphFromS2.mainlineSequence[1].animeId)
        assertEquals(103L, graphFromS2.mainlineSequence[2].animeId)
    }

    @Test
    fun `buildGraph preserves branching sequel paths as side paths without omitting nodes`() {
        val rels =
            listOf(
                FranchiseRelation(1L, 2L, "sequel", "Sequel"),
                FranchiseRelation(2L, 3L, "sequel", "Sequel"),
                FranchiseRelation(1L, 20L, "sequel", "Sequel"),
                FranchiseRelation(20L, 21L, "sequel", "Sequel"),
            )
        val animes =
            listOf(
                createAnimeInfo(1L, "Mainline 1", 2000),
                createAnimeInfo(2L, "Mainline 2", 2002),
                createAnimeInfo(3L, "Mainline 3", 2004),
                createAnimeInfo(20L, "Branch Sequel 1", 2005),
                createAnimeInfo(21L, "Branch Sequel 2", 2007),
            )

        val graph =
            builder.buildGraph(
                rootAnimeId = 1L,
                relationships = rels,
                animeInfos = animes,
                userEntries = emptyList(),
                ignoredAnimeIds = emptySet(),
            )

        assertEquals(3, graph.mainlineSequence.size)
        assertEquals(1L, graph.mainlineSequence[0].animeId)
        assertEquals(2L, graph.mainlineSequence[1].animeId)
        assertEquals(3L, graph.mainlineSequence[2].animeId)

        assertTrue(graph.nodes.containsKey(20L))
        assertTrue(graph.nodes.containsKey(21L))

        val sideWorksOf1 =
            graph.sideWorksByParent[1L]
                ?.map { it.animeId }
                ?.toSet()
                .orEmpty()
        assertTrue(sideWorksOf1.contains(20L))
        assertTrue(sideWorksOf1.contains(21L))

        val edge20To21 = graph.edges.find { it.sourceId == 20L && it.targetId == 21L }
        assertNotNull(edge20To21)
        assertEquals(FranchiseEdgeType.SEQUEL, edge20To21?.edgeType)
    }

    private fun createAnimeInfo(
        id: Long,
        title: String,
        year: Int,
    ) = FranchiseAnimeInfo(
        id = id,
        title = title,
        titleEnglish = null,
        posterMedium = null,
        posterLarge = null,
        mediaType = "tv",
        numEpisodes = 12,
        startSeasonYear = year,
    )
}
