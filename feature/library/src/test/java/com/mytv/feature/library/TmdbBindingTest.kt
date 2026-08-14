package com.mytv.feature.library

import com.mytv.core.database.MediaEntity
import com.mytv.core.model.MediaType
import com.mytv.library.scraper.FilenameParser
import com.mytv.library.scraper.TmdbSearchResult
import org.junit.Assert.assertEquals
import org.junit.Test

/** TMDB 识别结果决定归库（ui-ia-v1.md §4.9：剧集→剧集库，电影→电影库）单元测试。 */
class TmdbBindingTest {

    private fun movieEntity() = MediaEntity(
        id = "/电影/某片.mkv",
        title = "某片",
        mediaType = MediaType.MOVIE,
        playPath = "/电影/某片.mkv",
    )

    private fun episodeEntity() = MediaEntity(
        id = "/剧集/错位/错位.S01E01.mkv",
        title = "错位 S01E01",
        mediaType = MediaType.EPISODE,
        tvShowTitle = "错位",
        seasonNumber = 1,
        episodeNumber = 1,
        playPath = "/剧集/错位/错位.S01E01.mkv",
    )

    private val tvChosen = TmdbSearchResult(
        tmdbId = 123,
        title = "错位",
        originalTitle = "Wrong Place",
        isTvShow = true,
        posterPath = "https://p",
        backdropPath = "https://b",
        overview = "悬疑剧",
        rating = 8.5,
        releaseYear = "2024",
    )

    private val movieChosen = tvChosen.copy(
        tmdbId = 456,
        title = "某部电影",
        isTvShow = false,
    )

    @Test
    fun `电影文件识别为剧集结果后迁移到剧集库`() {
        val parsed = FilenameParser.parse("某片.S01E01.mkv")
        val updated = movieEntity().withTmdbBinding(tvChosen, parsed)
        assertEquals(MediaType.EPISODE, updated.mediaType)
        assertEquals(123, updated.tmdbId)
        assertEquals("错位 S01E01", updated.title)
        assertEquals("错位", updated.tvShowTitle)
        assertEquals(1, updated.seasonNumber)
        assertEquals(1, updated.episodeNumber)
    }

    @Test
    fun `剧集文件识别为电影结果后迁移到电影库并清空剧集字段`() {
        val parsed = FilenameParser.parse("错位.S01E01.mkv")
        val updated = episodeEntity().withTmdbBinding(movieChosen, parsed)
        assertEquals(MediaType.MOVIE, updated.mediaType)
        assertEquals(456, updated.tmdbId)
        assertEquals("某部电影", updated.title)
        assertEquals("", updated.tvShowTitle)
        assertEquals(0, updated.seasonNumber)
        assertEquals(0, updated.episodeNumber)
    }

    @Test
    fun `剧集文件识别为剧集结果保持剧集库并更新元数据`() {
        val parsed = FilenameParser.parse("错位.S01E01.mkv")
        val updated = episodeEntity().withTmdbBinding(tvChosen, parsed)
        assertEquals(MediaType.EPISODE, updated.mediaType)
        assertEquals("错位 S01E01", updated.title)
        assertEquals("错位", updated.tvShowTitle)
        assertEquals(8.5, updated.rating, 0.001)
        assertEquals("https://p", updated.posterPath)
    }

    @Test
    fun `电影文件识别为电影结果保持电影库`() {
        val parsed = FilenameParser.parse("某片.mkv")
        val updated = movieEntity().withTmdbBinding(movieChosen, parsed)
        assertEquals(MediaType.MOVIE, updated.mediaType)
        assertEquals("某部电影", updated.title)
        assertEquals("", updated.tvShowTitle)
    }

    @Test
    fun `剧集结果但文件名无集序时仍归剧集库`() {
        val parsed = FilenameParser.parse("某片.mkv") // season=0, episode=0
        val updated = movieEntity().withTmdbBinding(tvChosen, parsed)
        assertEquals(MediaType.EPISODE, updated.mediaType)
        assertEquals("错位 S00E00", updated.title)
        assertEquals(0, updated.seasonNumber)
        assertEquals(0, updated.episodeNumber)
    }
}
