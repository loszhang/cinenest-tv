package com.mytv.feature.library

import com.mytv.core.database.MediaEntity
import com.mytv.core.model.MediaType
import com.mytv.library.scraper.FilenameParser
import com.mytv.library.scraper.TmdbSearchResult
import org.junit.Assert.assertEquals
import org.junit.Test

/** 同目录级联匹配（ui-ia-v1.md §4.9 绑定行为）单元测试。 */
class MediaCascadeMatcherTest {

    private val chosen = TmdbSearchResult(
        tmdbId = 123,
        title = "错位",
        originalTitle = "Wrong Place",
        posterPath = "https://p",
        backdropPath = "https://b",
        overview = "悬疑剧",
        rating = 8.5,
        releaseYear = "2024",
        isTvShow = true,
    )

    private fun entity(
        id: String,
        path: String,
        title: String,
        season: Int = 0,
        episode: Int = 0,
        tvTitle: String = "",
        tmdb: Int = 0,
    ) = MediaEntity(
        id = id,
        title = title,
        mediaType = if (season > 0) MediaType.EPISODE else MediaType.MOVIE,
        tvShowTitle = tvTitle,
        seasonNumber = season,
        episodeNumber = episode,
        tmdbId = tmdb,
        playPath = path,
    )

    @Test
    fun `同目录同剧未识别集批量更新`() {
        val current = entity("a", "/剧集/错位/错位.S01E01.mkv", "错位 S01E01", 1, 1, "错位")
        val sib = entity("b", "/剧集/错位/错位.S01E02.mkv", "错位 S01E02", 1, 2, "错位")
        val (updates, skipped) = MediaCascadeMatcher.buildUpdates(
            chosen, current, FilenameParser.parse("错位.S01E01.mkv"), listOf(sib),
        )
        assertEquals(1, updates.size)
        assertEquals(123, updates[0].tmdbId)
        assertEquals("错位 S01E02", updates[0].title)
        assertEquals(1, updates[0].seasonNumber)
        assertEquals(2, updates[0].episodeNumber)
        assertEquals("错位", updates[0].tvShowTitle)
        assertEquals(MediaType.EPISODE, updates[0].mediaType)
        assertEquals(0, skipped)
    }

    @Test
    fun `跨季同剧也能批量更新`() {
        val current = entity("a", "/剧集/错位/错位.S01E10.mkv", "错位 S01E10", 1, 10, "错位")
        val s2 = entity("b", "/剧集/错位/错位.S02E01.mkv", "错位 S02E01", 2, 1, "错位")
        val (updates, skipped) = MediaCascadeMatcher.buildUpdates(
            chosen, current, FilenameParser.parse("错位.S01E10.mkv"), listOf(s2),
        )
        assertEquals(1, updates.size)
        assertEquals(2, updates[0].seasonNumber)
        assertEquals(1, updates[0].episodeNumber)
        assertEquals(0, skipped)
    }

    @Test
    fun `同目录不同剧不触碰也不计入跳过`() {
        val current = entity("a", "/剧集/错位/错位.S01E01.mkv", "错位 S01E01", 1, 1, "错位")
        val other = entity("b", "/剧集/错位/另一部剧.S01E01.mkv", "另一部剧 S01E01", 1, 1, "另一部剧")
        val (updates, skipped) = MediaCascadeMatcher.buildUpdates(
            chosen, current, FilenameParser.parse("错位.S01E01.mkv"), listOf(other),
        )
        assertEquals(0, updates.size)
        assertEquals(0, skipped)
    }

    @Test
    fun `解析不出集序的同剧文件计入跳过`() {
        val current = entity("a", "/剧集/错位/错位.S01E01.mkv", "错位 S01E01", 1, 1, "错位")
        // 无法解析出 SxxExx 的文件入库为纯剧名（Movie 形态），归一化后与当前剧一致 → 计入跳过
        val weird = entity("b", "/剧集/错位/错位.mkv", "错位", 0, 0, "错位")
        val (updates, skipped) = MediaCascadeMatcher.buildUpdates(
            chosen, current, FilenameParser.parse("错位.S01E01.mkv"), listOf(weird),
        )
        assertEquals(0, updates.size)
        assertEquals(1, skipped)
    }

    @Test
    fun `电影结果不级联`() {
        val movieChosen = chosen.copy(isTvShow = false)
        val current = entity("a", "/电影/某片.mkv", "某片")
        val sib = entity("b", "/电影/某片2.mkv", "某片2")
        val (updates, skipped) = MediaCascadeMatcher.buildUpdates(
            movieChosen, current, FilenameParser.parse("某片.mkv"), listOf(sib),
        )
        assertEquals(0, updates.size)
        assertEquals(0, skipped)
    }

    @Test
    fun `不同目录不触碰`() {
        val current = entity("a", "/剧集/错位/错位.S01E01.mkv", "错位 S01E01", 1, 1, "错位")
        val otherDir = entity("b", "/剧集/别的剧/错位.S01E02.mkv", "错位 S01E02", 1, 2, "错位")
        val (updates, skipped) = MediaCascadeMatcher.buildUpdates(
            chosen, current, FilenameParser.parse("错位.S01E01.mkv"), listOf(otherDir),
        )
        assertEquals(0, updates.size)
        assertEquals(0, skipped)
    }

    @Test
    fun `当前文件本身不重复更新`() {
        val current = entity("a", "/剧集/错位/错位.S01E01.mkv", "错位 S01E01", 1, 1, "错位")
        val (updates, skipped) = MediaCascadeMatcher.buildUpdates(
            chosen, current, FilenameParser.parse("错位.S01E01.mkv"), listOf(current),
        )
        assertEquals(0, updates.size)
        assertEquals(0, skipped)
    }

    @Test
    fun `根目录文件不级联`() {
        val current = entity("a", "/错位.S01E01.mkv", "错位 S01E01", 1, 1, "错位")
        val sib = entity("b", "/错位.S01E02.mkv", "错位 S01E02", 1, 2, "错位")
        val (updates, skipped) = MediaCascadeMatcher.buildUpdates(
            chosen, current, FilenameParser.parse("错位.S01E01.mkv"), listOf(sib),
        )
        assertEquals(0, updates.size)
        assertEquals(0, skipped)
    }

    // ---- 改绑增强（buildUpdatesWithReassign）----

    private val chosen258 = chosen.copy(tmdbId = 258924, title = "错位 (2024)")

    @Test
    fun `改绑时未匹配集新绑、已绑错集改绑`() {
        val current = entity("a", "/剧集/错位/错位.S01E01.mkv", "错位 (2024) S01E01", 1, 1, "错位 (2024)", tmdb = 258924)
        val unmatched = entity("b", "/剧集/错位/错位.S01E05.mkv", "错位 S01E05", 1, 5, "错位")
        val wrongBound = entity("c", "/剧集/错位/错位.S01E07.mkv", "错位青春 (2011) S01E07", 1, 7, "错位青春 (2011)", tmdb = 37632)
        val already = entity("d", "/剧集/错位/错位.S01E02.mkv", "错位 (2024) S01E02", 1, 2, "错位 (2024)", tmdb = 258924)
        val (updates, stats) = MediaCascadeMatcher.buildUpdatesWithReassign(
            chosen258, current, FilenameParser.parse("错位.S01E01.mkv"), listOf(unmatched, wrongBound, already),
        )
        assertEquals(2, updates.size)
        assertEquals(1, stats.matched)
        assertEquals(1, stats.reassigned)
        assertEquals(0, stats.skipped)
        assertEquals(2, stats.total)
        // 未匹配集 → 绑定 258924
        val u0 = updates.first { it.id == "b" }
        assertEquals(258924, u0.tmdbId)
        assertEquals("错位 (2024) S01E05", u0.title)
        assertEquals(5, u0.episodeNumber)
        // 错绑集 → 改绑 258924，保留自己的集序
        val u1 = updates.first { it.id == "c" }
        assertEquals(258924, u1.tmdbId)
        assertEquals("错位 (2024) S01E07", u1.title)
        assertEquals(7, u1.episodeNumber)
        assertEquals("错位 (2024)", u1.tvShowTitle)
    }

    @Test
    fun `改绑时已正确绑定的同剧兄弟不动`() {
        val current = entity("a", "/剧集/错位/错位.S01E01.mkv", "错位 (2024) S01E01", 1, 1, "错位 (2024)", tmdb = 258924)
        val already = entity("d", "/剧集/错位/错位.S01E02.mkv", "错位 (2024) S01E02", 1, 2, "错位 (2024)", tmdb = 258924)
        val (updates, stats) = MediaCascadeMatcher.buildUpdatesWithReassign(
            chosen258, current, FilenameParser.parse("错位.S01E01.mkv"), listOf(already),
        )
        assertEquals(0, updates.size)
        assertEquals(0, stats.matched)
        assertEquals(0, stats.reassigned)
    }

    @Test
    fun `改绑电影结果不级联`() {
        val current = entity("a", "/剧集/错位/错位.S01E01.mkv", "错位 S01E01", 1, 1, "错位")
        val sib = entity("b", "/剧集/错位/错位.S01E02.mkv", "错位 S01E02", 1, 2, "错位")
        val (updates, stats) = MediaCascadeMatcher.buildUpdatesWithReassign(
            chosen258.copy(isTvShow = false), current, FilenameParser.parse("错位.S01E01.mkv"), listOf(sib),
        )
        assertEquals(0, updates.size)
        assertEquals(0, stats.total)
    }

    @Test
    fun `同 tmdbId 但集序缺失的兄弟修正集序不计跳过`() {
        // 旧解析入库的 EP 文件：已绑同剧但 S0E0（集序缺失），应修正为 S01E34 而不是跳过
        val current = entity("a", "/剧集/旗袍美探/旗袍美探.2020.S01E01.mp4", "旗袍美探 (2020) S01E01", 1, 1, "旗袍美探 (2020)", tmdb = 108467)
        val ep34 = entity("b", "/剧集/旗袍美探/旗袍美探.2020.EP34.HD1080P.X264.mp4", "旗袍美探 (2020) S00E00", 0, 0, "旗袍美探 (2020)", tmdb = 108467)
        val ep33 = entity("c", "/剧集/旗袍美探/旗袍美探.2020.EP33.HD1080P.X264.mp4", "旗袍美探 (2020) S00E00", 0, 0, "旗袍美探 (2020)", tmdb = 108467)
        val (updates, stats) = MediaCascadeMatcher.buildUpdatesWithReassign(
            chosen258.copy(tmdbId = 108467, title = "旗袍美探 (2020)"),
            current,
            FilenameParser.parse("旗袍美探.2020.S01E01.mp4"),
            listOf(ep34, ep33),
        )
        assertEquals(2, updates.size)
        assertEquals(0, stats.matched)
        assertEquals(0, stats.reassigned)
        assertEquals(2, stats.corrected)
        assertEquals(0, stats.skipped)
        val u34 = updates.first { it.id == "b" }
        assertEquals(1, u34.seasonNumber)
        assertEquals(34, u34.episodeNumber)
        assertEquals("旗袍美探 (2020) S01E34", u34.title)
    }
}
