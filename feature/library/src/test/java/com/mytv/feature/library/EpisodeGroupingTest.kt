package com.mytv.feature.library

import com.mytv.core.database.MediaEntity
import com.mytv.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

/** 剧集库按剧聚合（同一部剧一张卡，跨季合并）单元测试。 */
class EpisodeGroupingTest {

    private fun episode(
        season: Int,
        episode: Int,
        title: String = "错位 S%02dE%02d".format(season, episode),
        tmdbId: Int = 0,
        posterPath: String = "",
        tvShowTitle: String = "错位",
    ) = MediaEntity(
        id = "/剧集/错位/$title.mkv",
        title = title,
        mediaType = MediaType.EPISODE,
        tmdbId = tmdbId,
        posterPath = posterPath,
        tvShowTitle = tvShowTitle,
        seasonNumber = season,
        episodeNumber = episode,
        playPath = "/剧集/错位/$title.mkv",
    )

    @Test
    fun `同剧多集聚合为一个条目且集数正确`() {
        val list = listOf(
            episode(1, 1), episode(1, 2), episode(1, 3), episode(1, 4), episode(1, 5),
        )
        val grouped = groupEpisodes(list)
        assertEquals(1, grouped.size)
        assertEquals(5, grouped[0].second)
    }

    @Test
    fun `跨季聚合为同一部剧`() {
        val list = listOf(episode(1, 1), episode(1, 2), episode(2, 1))
        val grouped = groupEpisodes(list)
        assertEquals(1, grouped.size)
        assertEquals(3, grouped[0].second)
    }

    @Test
    fun `不同剧不聚合`() {
        val other = episode(1, 1, title = "狂飙 S01E01", tvShowTitle = "狂飙")
        val grouped = groupEpisodes(listOf(episode(1, 1), other))
        assertEquals(2, grouped.size)
    }

    @Test
    fun `未匹配剧集按剧名聚合`() {
        val list = listOf(episode(1, 1), episode(1, 2)) // tmdbId=0
        val grouped = groupEpisodes(list)
        assertEquals(1, grouped.size)
        assertEquals(0, grouped[0].first.tmdbId)
    }

    @Test
    fun `部分匹配集与未匹配集同剧聚合一组并选已匹配为代表`() {
        val matched = episode(1, 2, tmdbId = 123, posterPath = "https://p")
        val unmatched = episode(1, 1)
        val grouped = groupEpisodes(listOf(unmatched, matched))
        assertEquals(1, grouped.size)
        assertEquals(123, grouped[0].first.tmdbId)
        assertEquals("https://p", grouped[0].first.posterPath)
        assertEquals(2, grouped[0].second)
    }

    @Test
    fun `代表条目标题为纯剧名`() {
        val grouped = groupEpisodes(listOf(episode(1, 1), episode(1, 2)))
        assertEquals("错位", grouped[0].first.title)
    }

    @Test
    fun `代表条目优先选集序最小的已匹配集`() {
        val list = listOf(
            episode(1, 3, tmdbId = 123, posterPath = "https://p"),
            episode(1, 1, tmdbId = 456, posterPath = "https://q"),
        )
        val grouped = groupEpisodes(list)
        assertEquals(1, grouped.size)
        assertEquals(456, grouped[0].first.tmdbId)
        assertEquals(1, grouped[0].first.seasonNumber)
        assertEquals(1, grouped[0].first.episodeNumber)
    }

    @Test
    fun `旧数据只有title带S后缀时按去后缀剧名聚合`() {
        val a = MediaEntity(
            id = "/a.mkv", title = "长夜难明 S01E01", mediaType = MediaType.EPISODE,
            seasonNumber = 1, episodeNumber = 1, playPath = "/a.mkv",
        )
        val b = MediaEntity(
            id = "/b.mkv", title = "长夜难明 S01E02", mediaType = MediaType.EPISODE,
            seasonNumber = 1, episodeNumber = 2, playPath = "/b.mkv",
        )
        val grouped = groupEpisodes(listOf(a, b))
        assertEquals(1, grouped.size)
        assertEquals("长夜难明", grouped[0].first.title)
        assertEquals(2, grouped[0].second)
    }
}
