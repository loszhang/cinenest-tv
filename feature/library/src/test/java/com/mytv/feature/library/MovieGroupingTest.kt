package com.mytv.feature.library

import com.mytv.core.database.MediaEntity
import com.mytv.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MovieGroupingTest {

    private fun movie(
        path: String,
        tmdbId: Int = 123,
        title: String = "同一部电影",
        position: Long = 0,
        updatedAt: Long = 0,
    ) = MediaEntity(
        id = path,
        title = title,
        mediaType = MediaType.MOVIE,
        tmdbId = tmdbId,
        posterPath = "poster",
        playPath = path,
        lastPlayPositionMs = position,
        updatedAt = updatedAt,
    )

    @Test
    fun `同一 tmdb 电影的多个版本合并成一个条目`() {
        val grouped = groupMovies(
            listOf(
                movie("/电影/同一部电影/1080p.mkv"),
                movie("/电影/同一部电影/2160p.mkv"),
            ),
        )

        assertEquals(1, grouped.size)
        assertEquals(2, grouped.single().second.size)
    }

    @Test
    fun `不同 tmdb 电影不会合并`() {
        val grouped = groupMovies(
            listOf(movie("/a.mkv", tmdbId = 123), movie("/b.mkv", tmdbId = 456)),
        )

        assertEquals(2, grouped.size)
    }

    @Test
    fun `有观看进度的版本作为电影卡默认版本`() {
        val watched = movie("/watched.mkv", position = 60_000, updatedAt = 1)
        val fresh = movie("/fresh.mkv", updatedAt = 99)

        val representative = groupMovies(listOf(fresh, watched)).single().first

        assertEquals(watched.id, representative.id)
        assertTrue(representative.lastPlayPositionMs > 0)
    }

    @Test
    fun `未匹配电影按标题和年份合并`() {
        val grouped = groupMovies(
            listOf(
                movie("/a.mkv", tmdbId = 0, title = "流浪地球 2019", updatedAt = 1),
                movie("/b.mkv", tmdbId = 0, title = "流浪地球-2019", updatedAt = 2),
            ),
        )

        assertEquals(1, grouped.size)
    }
}
